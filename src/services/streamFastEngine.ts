import { StreamSource } from '../types/media';

export type StreamClass =
  | 'fast_mp4'
  | 'adaptive_hls'
  | 'adaptive_dash'
  | 'heavy_progressive'
  | 'remux_proxy'
  | 'p2p_torrent';

interface HostHealthEntry {
  ewmaLatencyMs: number;
  successes: number;
  failures: number;
  consecutiveFailures: number;
  cooldownUntilMs: number;
  lastUpdatedMs: number;
}

const STORAGE_KEY = 'avoplay_stream_fast_engine_v1';
const MAX_HOSTS = 120;
const STALE_MAX_MS = 14 * 24 * 60 * 60 * 1000;
const HEAVY_MEDIA_REGEX = /(?<![a-z0-9])(remux|truehd|dts-?hd|atmos|flac|bdremux|2160p|4k|uhd)(?![a-z0-9])/i;
const SIZE_REGEX = /(\d+(?:\.\d+)?)\s*(tb|tib|gb|gib|mb|mib)/i;

const hostHealth = new Map<string, HostHealthEntry>();
const preconnectedOrigins = new Set<string>();
let loaded = false;
let persistTimer: number | null = null;

function ensureLoaded(): void {
  if (loaded) return;
  loaded = true;
  if (typeof window === 'undefined' || !window.localStorage) return;
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return;
    const parsed = JSON.parse(raw) as Record<string, HostHealthEntry>;
    const now = Date.now();
    for (const [host, entry] of Object.entries(parsed)) {
      if (!entry || typeof entry !== 'object') continue;
      if (entry.lastUpdatedMs && now - entry.lastUpdatedMs > STALE_MAX_MS) continue;
      hostHealth.set(host, {
        ewmaLatencyMs: Math.max(0, Number(entry.ewmaLatencyMs) || 0),
        successes: Math.max(0, Number(entry.successes) || 0),
        failures: Math.max(0, Number(entry.failures) || 0),
        consecutiveFailures: Math.max(0, Number(entry.consecutiveFailures) || 0),
        cooldownUntilMs: Math.max(0, Number(entry.cooldownUntilMs) || 0),
        lastUpdatedMs: Number(entry.lastUpdatedMs) || now,
      });
    }
  } catch {
    // Ignore storage parse errors
  }
}

function schedulePersist(): void {
  if (typeof window === 'undefined' || !window.localStorage) return;
  if (persistTimer !== null) return;
  persistTimer = window.setTimeout(() => {
    persistTimer = null;
    try {
      const entries = Array.from(hostHealth.entries())
        .sort((a, b) => b[1].lastUpdatedMs - a[1].lastUpdatedMs)
        .slice(0, MAX_HOSTS);
      const obj: Record<string, HostHealthEntry> = {};
      for (const [k, v] of entries) obj[k] = v;
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(obj));
    } catch {
      // Ignore quota errors
    }
  }, 4000);
}

function extractTargetHost(rawUrl: string): string {
  const clean = (rawUrl || '').trim();
  if (!clean) return '';
  try {
    if (clean.startsWith('/api/stream-proxy')) {
      const u = new URL(clean, window.location.origin);
      const inner = u.searchParams.get('url') || '';
      if (inner) return new URL(inner).hostname.toLowerCase();
    }
    const parsed = new URL(clean, typeof window !== 'undefined' ? window.location.origin : 'https://localhost');
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return '';
    return parsed.hostname.toLowerCase();
  } catch {
    return '';
  }
}

function parseSizeGb(raw?: string | null): number | null {
  if (!raw) return null;
  const m = raw.match(SIZE_REGEX);
  if (!m) return null;
  const num = parseFloat(m[1]);
  if (!Number.isFinite(num)) return null;
  const unit = m[2].toLowerCase();
  if (unit.startsWith('t')) return num * 1024;
  if (unit.startsWith('g')) return num;
  return num / 1024;
}

export function classifyStream(source: StreamSource): StreamClass {
  const urlLow = (source.url || '').toLowerCase();
  const fmtLow = (source.format || '').toLowerCase();
  if (urlLow.includes('/api/torrent/stream') || urlLow.startsWith('magnet:') || urlLow.startsWith('inbuilt-torrent://')) {
    return 'p2p_torrent';
  }
  if (urlLow.includes('remux=1')) {
    return 'remux_proxy';
  }
  if (fmtLow === 'hls' || urlLow.includes('.m3u8') || urlLow.includes('chunklist')) {
    return 'adaptive_hls';
  }
  if (fmtLow === 'dash' || urlLow.includes('.mpd')) {
    return 'adaptive_dash';
  }
  const sizeGb = parseSizeGb(source.sizeLabel) ?? parseSizeGb(source.label);
  const hay = `${source.label || ''} ${source.quality || ''} ${source.note || ''} ${urlLow}`;
  if (fmtLow === 'mkv' || urlLow.includes('.mkv') || HEAVY_MEDIA_REGEX.test(hay) || (sizeGb !== null && sizeGb >= 2.2)) {
    return 'heavy_progressive';
  }
  return 'fast_mp4';
}

export function getFastStartScoreDelta(source: StreamSource): number {
  ensureLoaded();
  const cls = classifyStream(source);
  if (cls === 'p2p_torrent') return 18;

  let delta = 0;
  const host = extractTargetHost(source.url);
  const now = Date.now();
  const snap = host ? hostHealth.get(host) : undefined;
  if (snap) {
    if (snap.cooldownUntilMs > now) {
      delta += 14;
    } else {
      const total = Math.max(1, snap.successes + snap.failures);
      const failRate = snap.failures / total;
      delta += failRate * 6 + Math.min(6, snap.consecutiveFailures * 1.5);
      if (snap.ewmaLatencyMs > 0) {
        delta += Math.max(0, Math.min(4, (snap.ewmaLatencyMs - 350) / 800));
      }
      if (snap.successes >= 2 && snap.consecutiveFailures === 0 && snap.ewmaLatencyMs > 0 && snap.ewmaLatencyMs < 1000) {
        delta -= 2.2;
      }
    }
  }

  const sizeGb = parseSizeGb(source.sizeLabel) ?? parseSizeGb(source.label);
  if (cls === 'heavy_progressive') delta += 3.5;
  else if (cls === 'remux_proxy') delta += 6.5;
  else if (cls === 'adaptive_dash') delta += 1.0;

  if (cls !== 'adaptive_hls' && cls !== 'adaptive_dash' && sizeGb !== null) {
    if (sizeGb > 5) delta += 4.0;
    else if (sizeGb > 2.5) delta += 1.8;
  }

  return delta;
}

export function recordStreamHostOutcome(rawUrl: string, success: boolean, latencyMs = 0): void {
  ensureLoaded();
  const host = extractTargetHost(rawUrl);
  if (!host) return;
  const now = Date.now();
  const prev = hostHealth.get(host) ?? {
    ewmaLatencyMs: 0,
    successes: 0,
    failures: 0,
    consecutiveFailures: 0,
    cooldownUntilMs: 0,
    lastUpdatedMs: now,
  };

  if (success) {
    const clamped = Math.max(40, Math.min(15000, latencyMs || 500));
    prev.ewmaLatencyMs = prev.ewmaLatencyMs <= 0 ? clamped : Math.round(prev.ewmaLatencyMs * 0.65 + clamped * 0.35);
    prev.successes = Math.min(500, prev.successes + 1);
    prev.consecutiveFailures = 0;
    prev.cooldownUntilMs = 0;
  } else {
    prev.failures = Math.min(500, prev.failures + 1);
    prev.consecutiveFailures = Math.min(8, prev.consecutiveFailures + 1);
    if (prev.consecutiveFailures >= 4) prev.cooldownUntilMs = now + 180_000;
    else if (prev.consecutiveFailures === 3) prev.cooldownUntilMs = now + 60_000;
    else if (prev.consecutiveFailures === 2) prev.cooldownUntilMs = now + 20_000;
  }
  prev.lastUpdatedMs = now;
  hostHealth.set(host, prev);
  schedulePersist();
}

export function preconnectStreamOrigins(sources: StreamSource[], limit = 3): void {
  if (typeof document === 'undefined' || !document.head) return;
  let count = 0;
  for (const s of sources) {
    if (count >= limit) break;
    const host = extractTargetHost(s.url);
    if (!host || preconnectedOrigins.has(host)) continue;
    if (classifyStream(s) === 'p2p_torrent') continue;
    preconnectedOrigins.add(host);
    try {
      const link = document.createElement('link');
      link.rel = 'preconnect';
      link.href = `https://${host}`;
      link.crossOrigin = 'anonymous';
      document.head.appendChild(link);
      count++;
    } catch {
      // Ignore DOM preconnect issues
    }
  }
}

export const streamFastEngine = {
  classifyStream,
  getFastStartScoreDelta,
  recordStreamHostOutcome,
  preconnectStreamOrigins,
};
