import * as dashjs from 'dashjs';
import Hls from 'hls.js';
import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Captions,
  Check,
  Copy,
  Download,
  ExternalLink,
  Filter,
  Gauge,
  Languages,
  Loader2,
  Lock,
  Maximize,
  Maximize2,
  Megaphone,
  Minimize,
  Pause,
  PictureInPicture2,
  Play,
  RefreshCw,
  RotateCcw,
  RotateCw,
  Server,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Smartphone,
  Sun,
  Unlock,
  Users,
  Volume2,
  VolumeX,
  X,
  Zap,
} from 'lucide-react';
import { bengaliSerialService } from '../services/bengaliSerialService';
import { cricbuzzService } from '../services/cricbuzzService';
import { liveTvAddonService } from '../services/liveTvAddonService';
import {
  resolveSubtitleTrackUrl,
  streamProviderService,
} from '../services/streamProviderService';
import { getTmdbImageUrl, tmdbService } from '../services/tmdbService';
import { storageService } from '../services/storageService';
import { resumeMomentCache } from '../services/resumeMomentCache';
import { resolveApiUrl } from '../utils/apiBase';
import { nativeAndroidBridge } from '../services/nativeAndroidBridge';
import { Material3Loader } from './Material3Loader';
import { useAppState } from '../state/AppContext';
import {
  LiveChannel,
  PlayerSession,
  SportsEvent,
  StreamSource,
  SubtitleTrack,
  THEME_ACCENTS,
} from '../types/media';
import {
  cleanStreamDisplayLabel,
  extractLanguageTags,
  getAvailableLanguages,
  getCanonicalProviderName,
  getCanonicalStreamTargetUrl,
  getShortProviderName,
  getSourceFlags,
  isPlavioHdSource,
  matchesQualityFilter,
  matchesSourceTypeFilter,
  QualityFilter,
  sanitizeSourceDisplayName,
  SourceTypeFilter,
} from '../utils/streamFilters';

export const QUALITY_PRESETS = [
  { id: 'auto', label: 'Auto (Original)', badge: 'Adaptive' },
  { id: '1080p', label: '1080p', badge: 'FHD' },
  { id: '720p', label: '720p', badge: 'Fast · Default' },
  { id: '480p', label: '480p', badge: 'SD' },
  { id: '360p', label: '360p', badge: 'Data Saver' },
  { id: '240p', label: '240p', badge: 'Low' },
  { id: '144p', label: '144p', badge: 'Ultra Low' },
] as const;

function normalizeQualityPresetId(raw?: string | null): string {
  const s = (raw || '').toLowerCase().trim();
  if (!s || s.includes('720')) return '720p';
  if (s === 'auto') return 'auto';
  if (s.includes('1080')) return '1080p';
  if (s.includes('480')) return '480p';
  if (s.includes('360')) return '360p';
  if (s.includes('240')) return '240p';
  if (s.includes('144')) return '144p';
  return '720p';
}

function cleanStreamTitle(label: string): string {
  return cleanStreamDisplayLabel(label, 'High Quality Stream');
}

function isServerRemuxUrl(url?: string | null): boolean {
  if (!url) return false;
  if (url.includes('remux=1')) return true;
  if (
    /[?&]quality=/.test(url) &&
    (url.includes('/api/stream-proxy') || url.includes('/api/torrent/stream'))
  ) {
    return true;
  }
  return false;
}

function stripSeekParam(url: string): string {
  return url
    .replace(/([?&])ss=\d+(?=&|$)/gi, '$1')
    .replace(/\?&/, '?')
    .replace(/[?&]$/, '');
}

function buildUrlWithSeekParam(url: string, seekSec: number): string {
  const clean = stripSeekParam(url);
  if (seekSec <= 3) return clean;
  const sep = clean.includes('?') ? '&' : '?';
  return `${clean}${sep}ss=${Math.floor(seekSec)}`;
}

function encodeProxyHeadersParam(headers?: Record<string, string>): string {
  if (!headers || Object.keys(headers).length === 0) return '';
  try {
    const json = JSON.stringify(headers);
    const bytes = new TextEncoder().encode(json);
    let bin = '';
    for (let i = 0; i < bytes.length; i += 1) {
      bin += String.fromCharCode(bytes[i]);
    }
    return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  } catch {
    return '';
  }
}

function hexOrKeyToBase64Url(input: string): string {
  const trimmed = (input || '').trim();
  if (!trimmed) return '';
  const cleanHex = trimmed.replace(/-/g, '');
  if (cleanHex.length === 32 && /^[0-9a-fA-F]{32}$/.test(cleanHex)) {
    let bin = '';
    for (let i = 0; i < 32; i += 2) {
      bin += String.fromCharCode(parseInt(cleanHex.slice(i, i + 2), 16));
    }
    return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  }
  return trimmed.replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function isLikelyDashChannel(ch: LiveChannel): boolean {
  if (ch.streamFormat === 'dash') return true;
  const url = (ch.streamUrl || '').trim();
  const cleanPath = url.split('?')[0].toLowerCase();
  if (cleanPath.endsWith('.mpd') || /\.mpd(\b|\?|&|$)/i.test(url)) return true;
  if (ch.drm && !cleanPath.endsWith('.m3u8') && !/\.m3u8(\b|\?|&|$)/i.test(url)) return true;
  return false;
}

function buildLivePlayUrl(
  ch: LiveChannel,
  opts?: { remux?: boolean; direct?: boolean }
): string {
  const raw = (ch.streamUrl || '').trim();
  if (!raw) return '';
  if (opts?.direct && raw.startsWith('https://') && (!ch.headers || Object.keys(ch.headers).length === 0)) {
    return raw;
  }
  if (raw.startsWith('/api/')) {
    return opts?.remux && !raw.includes('remux=1')
      ? `${raw}${raw.includes('?') ? '&' : '?'}remux=1`
      : raw;
  }
  if (raw.startsWith('http://') || raw.startsWith('https://')) {
    const hParam = encodeProxyHeadersParam(ch.headers);
    return `/api/stream-proxy?url=${encodeURIComponent(raw)}${hParam ? `&h=${encodeURIComponent(hParam)}` : ''}${opts?.remux ? '&remux=1' : ''}`;
  }
  return raw;
}

function getWatchProgressKeyForSession(session: PlayerSession): string {
  return session.mediaType === 'tv'
    ? `tv-${session.mediaId}-s${session.seasonNumber || 1}e${session.episodeNumber || 1}`
    : `movie-${session.mediaId}`;
}

function resolveSessionInitialResumeTime(session: PlayerSession): number {
  if (session.initialTime && session.initialTime > 3) {
    return session.initialTime;
  }
  if (session.mediaType === 'live' || !session.mediaId || session.mediaId <= 0) {
    return 0;
  }
  const key = getWatchProgressKeyForSession(session);
  const saved = storageService.getContinueWatching().find((item) => item.key === key);
  if (!saved || !Number.isFinite(saved.currentTime) || saved.currentTime <= 3) {
    return 0;
  }
  if (saved.duration >= 300 && saved.currentTime >= saved.duration - 15) {
    return 0;
  }
  return saved.currentTime;
}

function createMomentCachedHlsLoader(): typeof Hls.DefaultConfig.loader {
  const DefaultLoader = Hls.DefaultConfig.loader;
  return class MomentCachedHlsLoader {
    private inner: InstanceType<typeof DefaultLoader>;
    private cacheTimer: number | null = null;
    context: Parameters<InstanceType<typeof DefaultLoader>['load']>[0] | null = null;
    stats: InstanceType<typeof DefaultLoader>['stats'];

    constructor(config: ConstructorParameters<typeof DefaultLoader>[0]) {
      this.inner = new DefaultLoader(config);
      this.stats = this.inner.stats;
    }

    getCacheAge(): number | null {
      return this.inner.getCacheAge ? this.inner.getCacheAge() : null;
    }

    getResponseHeader(name: string): string | null {
      return this.inner.getResponseHeader ? this.inner.getResponseHeader(name) : null;
    }

    load(
      context: Parameters<InstanceType<typeof DefaultLoader>['load']>[0],
      config: Parameters<InstanceType<typeof DefaultLoader>['load']>[1],
      callbacks: Parameters<InstanceType<typeof DefaultLoader>['load']>[2]
    ): void {
      this.context = context;
      const hit =
        !context.rangeStart &&
        !context.rangeEnd &&
        resumeMomentCache.getCachedEntry(context.url);
      if (hit) {
        const expectsText =
          context.responseType === 'text' ||
          context.type === 'manifest' ||
          context.type === 'level' ||
          context.type === 'audioTrack';
        const payloadMatches =
          (expectsText && typeof hit.data === 'string') ||
          (!expectsText && hit.data instanceof ArrayBuffer);
        if (payloadMatches) {
          const byteLen =
            typeof hit.data === 'string' ? hit.data.length : hit.data.byteLength;
          const now = performance.now();
          this.stats.aborted = false;
          this.stats.loaded = byteLen;
          this.stats.total = byteLen;
          this.stats.chunkCount = 1;
          this.stats.loading = { start: now, first: now, end: now };
          this.cacheTimer = window.setTimeout(() => {
            this.cacheTimer = null;
            if (this.stats.aborted) return;
            callbacks.onSuccess(
              { url: hit.url, data: hit.data },
              this.stats,
              context,
              null
            );
          }, 0);
          return;
        }
      }
      this.inner.load(context, config, callbacks);
      this.stats = this.inner.stats;
    }

    abort(): void {
      if (this.cacheTimer !== null) {
        window.clearTimeout(this.cacheTimer);
        this.cacheTimer = null;
        this.stats.aborted = true;
      }
      this.inner.abort();
    }

    destroy(): void {
      if (this.cacheTimer !== null) {
        window.clearTimeout(this.cacheTimer);
        this.cacheTimer = null;
      }
      this.inner.destroy();
    }
  };
}

interface P2PPrebufferStatus {
  ready: boolean;
  infoHash: string;
  fileIdx?: number;
  fileName?: string;
  fileLength?: number;
  fileSize?: number;
  peers: number;
  seeders: number;
  speedKbps: number;
  prebufferMb: number;
  prebufferedBytes: number;
  targetBytes: number;
  minReadyBytes?: number;
  headReady: boolean;
  tailReady: boolean;
  progressPct: number;
  launchProgressPct?: number;
  readyToPlay: boolean;
  error?: string;
}

interface VideoPlayerScreenProps {
  session: PlayerSession;
}

interface HlsQualityLevel {
  index: number;
  label: string;
}

interface AudioTrackOption {
  index: number;
  label: string;
  lang?: string;
}

const SPEED_OPTIONS = [0.5, 0.75, 1, 1.25, 1.5, 2];

function formatClock(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds < 0) return '00:00';
  const total = Math.floor(seconds);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const pad = (n: number) => String(n).padStart(2, '0');
  return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`;
}

function extractLangTokens(label?: string): string[] {
  if (!label) return [];
  return label
    .toLowerCase()
    .replace(/[()]/g, ' ')
    .split(/[+/|,&]/)
    .map((part) => part.trim())
    .filter(
      (t) =>
        Boolean(t) &&
        t !== 'dual' &&
        t !== 'multi' &&
        t !== 'audio' &&
        t !== 'multi-audio' &&
        t !== 'original' &&
        t !== 'dub' &&
        t !== 'sub' &&
        t !== 'track' &&
        !/^\d+\s*more$/.test(t)
    );
}

/**
 * Automatically chooses the most compatible server stream for the user's browser,
 * prioritizing direct playable HLS, direct MP4, HTTPS streams, and matching audio language.
 */
function selectMostCompatibleSource(
  sourcesList: StreamSource[],
  failedSet?: Set<string>,
  targetLanguage?: string,
  directPlayOnly = false,
  failedUrlsSet?: Set<string>
): StreamSource | null {
  if (!sourcesList || sourcesList.length === 0) return null;
  let pool = sourcesList.filter((s) => {
    if (failedSet?.has(s.id)) return false;
    if (/\/extract\/?(?:\?|$)/i.test(s.url || '') && !/[?&]url=https?(?:%3A|:)/i.test(s.url || '')) {
      return false;
    }
    if (/(?:\.(?:zip|rar|7z)(?:\b|$|%22|%27|&)|:\/\/ddl2\.[^/]*\.workers\.dev\/)/i.test(s.url || '')) {
      return false;
    }
    if (failedUrlsSet && failedUrlsSet.size > 0) {
      const canon = getCanonicalStreamTargetUrl(s.url);
      if (canon && failedUrlsSet.has(canon)) return false;
    }
    return true;
  });
  if (directPlayOnly) {
    pool = pool.filter((s) => s.format === 'hls' || s.format === 'dash' || s.format === 'mp4');
  }
  const candidatePool = pool.length > 0 ? pool : (directPlayOnly ? [] : sourcesList.filter((s) => !failedSet?.has(s.id)));
  if (candidatePool.length === 0) return null;

  const parseSizeGb = (sizeLabel?: string): number | null => {
    if (!sizeLabel) return null;
    const m = sizeLabel.match(/([\d.]+)\s*(gb|mb)/i);
    if (!m) return null;
    const val = Number(m[1]);
    if (!Number.isFinite(val)) return null;
    return m[2].toLowerCase() === 'gb' ? val : val / 1024;
  };

  const target = (targetLanguage || '').toLowerCase().trim();
  const targetTokens = extractLangTokens(targetLanguage);

  const scored = candidatePool.map((s) => {
    let score = 0;
    const url = (s.url || '').toLowerCase();
    const lang = (s.audioLanguage || '').toLowerCase().trim();
    const sourceTokens = extractLangTokens(s.audioLanguage);

    // 1. Language matching: strict token-aware matching so Hindi never falls back to English-only
    if (target) {
      if (lang === target) {
        score += 1500;
      } else if (
        targetTokens.length > 0 &&
        sourceTokens.length > 0 &&
        targetTokens.some((tt) => sourceTokens.includes(tt))
      ) {
        // Check if primary requested language (e.g. Hindi in "Hindi + English") is present in source
        const primaryTarget = targetTokens[0];
        score += sourceTokens.includes(primaryTarget) ? 1300 : 900;
      } else {
        score -= 2000;
      }
    }

    // 1.5 Verified & PlavioHD priority bonus (never boost YouTube videos!)
    if (s.isVerified && s.format !== 'youtube') {
      score += 600;
    }
    if (isPlavioHdSource(s)) {
      score += isServerRemuxUrl(s.url) ? 700 : 950;
    }

    // 2. Browser playable format hierarchy (HLS > DASH > MP4 > embed; YouTube strictly disqualified from auto-pick)
    if (s.format === 'hls' || url.includes('.m3u8')) {
      score += 300;
    } else if (s.format === 'dash' || url.includes('.mpd')) {
      score += 280;
    } else if (s.format === 'mp4' || url.includes('.mp4')) {
      score += 250;
    } else if (s.format === 'embed') {
      score += 50;
    } else if (s.format === 'youtube') {
      score -= 4000;
    }

    // 3. Direct HTTPS or same-origin proxy protocol (prefer instant CDN streams over slower P2P swarm startup, without excluding P2P fallbacks)
    if (url.includes('/api/torrent/stream')) {
      score -= 320;
    } else if (url.startsWith('/api/') || url.startsWith('https://')) {
      score += 180;
    }

    // 4. Penalize slow FFmpeg remux compared to native direct HLS/MP4, heavily penalize unplayable MKV,
    // and strongly favor lighter mirrors over oversized 12+ GB remux files that stall on seeks
    if (url.includes('/extract/')) {
      score -= 60;
    }
    if (url.includes('remux=1') || url.includes('/api/torrent/stream')) {
      if (url.includes('remux=1')) {
        score -= 120;
      }
      const sizeGb = parseSizeGb(s.sizeLabel);
      if (sizeGb !== null) {
        if (sizeGb > 12) {
          score -= 90;
        } else if (sizeGb > 0 && sizeGb <= 6) {
          score += 30;
        }
      }
    } else if (s.isDirectPlayable === false && !url.includes('/api/')) {
      score -= 500;
    }

    // 5. Reliability bonus for CDN / direct archive streams, and penalty for throttled hosts
    if (url.includes('archive.org') || url.includes('fastly') || url.includes('akamai') || url.includes('cloudflare')) {
      score += 40;
    }
    if (url.includes('googleusercontent.com') || url.includes('dd2stliwt0bc.')) {
      score -= 55;
    }

    // 6. Fast-first quality hint (never force heavy 4K/2160p over smooth 720p/1080p streams)
    const qual = (s.quality || '').toLowerCase();
    const is4k = qual.includes('4k') || qual.includes('2160') || qual.includes('uhd');
    const sizeGbHint = parseSizeGb(s.sizeLabel);
    if (is4k && (sizeGbHint === null || sizeGbHint > 2.5)) {
      score -= 140;
    } else if (qual.includes('1080') || qual.includes('720') || qual.includes('master') || qual.includes('hd')) {
      score += 15;
    }

    return { source: s, score };
  });

  scored.sort((a, b) => b.score - a.score);
  if (!scored[0]) return null;
  if (targetLanguage && scored[0].score <= -1000) {
    return null;
  }
  return scored[0].source;
}

function selectBestPlayableSource(
  sourcesList: StreamSource[],
  failedSet?: Set<string>,
  preferredSourceId?: string,
  allowHeavyFallback = true,
  failedUrlsSet?: Set<string>
): StreamSource | null {
  if (!sourcesList || sourcesList.length === 0) return null;
  const isNotFailed = (s: StreamSource) => {
    if (failedSet?.has(s.id)) return false;
    if (failedUrlsSet && failedUrlsSet.size > 0) {
      const canon = getCanonicalStreamTargetUrl(s.url);
      if (canon && failedUrlsSet.has(canon)) return false;
    }
    return true;
  };
  const nonP2pPool = sourcesList.filter(
    (s) =>
      isNotFailed(s) &&
      !s.url.includes('/api/torrent/stream') &&
      s.format !== 'youtube' &&
      s.format !== 'embed'
  );
  if (nonP2pPool.length > 0) {
    // A remembered/preferred P2P source must never bypass the direct-stream tier.
    // Only honor a preferred source after the direct pool has been exhausted.
    if (preferredSourceId) {
      const preferredDirect = nonP2pPool.find((s) => s.id === preferredSourceId);
      if (preferredDirect) return preferredDirect;
    }
    return (
      selectMostCompatibleSource(nonP2pPool, failedSet, 'Hindi', true, failedUrlsSet) ||
      selectMostCompatibleSource(nonP2pPool, failedSet, 'Hindi', false, failedUrlsSet) ||
      selectMostCompatibleSource(nonP2pPool, failedSet, undefined, true, failedUrlsSet) ||
      selectMostCompatibleSource(nonP2pPool, failedSet, undefined, false, failedUrlsSet) ||
      nonP2pPool[0]
    );
  }
  if (!allowHeavyFallback) {
    return null;
  }
  const nonYtFallback = sourcesList.filter((s) => isNotFailed(s) && s.format !== 'youtube');
  if (nonYtFallback.length === 0) {
    return null;
  }
  if (preferredSourceId) {
    const exact = nonYtFallback.find((s) => s.id === preferredSourceId);
    if (exact) return exact;
  }
  return (
    selectMostCompatibleSource(nonYtFallback, failedSet, 'Hindi', true, failedUrlsSet) ||
    selectMostCompatibleSource(nonYtFallback, failedSet, 'Hindi', false, failedUrlsSet) ||
    selectMostCompatibleSource(nonYtFallback, failedSet, undefined, true, failedUrlsSet) ||
    selectMostCompatibleSource(nonYtFallback, failedSet, undefined, false, failedUrlsSet) ||
    nonYtFallback[0] ||
    null
  );
}

const CinemaPrebufferHUD: React.FC<{
  mode: 'resolving' | 'p2p';
  session: PlayerSession;
  status: P2PPrebufferStatus | null;
  activeSource: StreamSource | null;
  accentHex: string;
  onCancel: () => void;
  onSwitchServer?: () => void;
  onContinueAnyway?: () => void;
  hasAlternativeSources: boolean;
}> = ({
  mode,
  session,
  status,
  activeSource,
  accentHex,
  onCancel,
  onSwitchServer,
  onContinueAnyway,
  hasAlternativeSources,
}) => {
  const [displayPct, setDisplayPct] = useState(0);
  const rawLaunchPct =
    mode === 'p2p'
      ? status?.launchProgressPct ??
        (status?.minReadyBytes && status.minReadyBytes > 0
          ? Math.min(100, Math.round(((status.prebufferedBytes || 0) / status.minReadyBytes) * 100))
          : status?.progressPct ?? 0)
      : 0;
  const currentPctRef = useRef(0);

  useEffect(() => {
    if (mode !== 'p2p') {
      currentPctRef.current = 0;
      setDisplayPct(0);
      return;
    }
    let animId: number;
    const update = () => {
      const diff = rawLaunchPct - currentPctRef.current;
      if (Math.abs(diff) > 0.15) {
        currentPctRef.current += diff * 0.28;
        const rounded = Math.round(Math.min(100, Math.max(0, currentPctRef.current)));
        setDisplayPct((prev) => (prev !== rounded ? rounded : prev));
        animId = requestAnimationFrame(update);
      } else {
        currentPctRef.current = rawLaunchPct;
        const rounded = Math.round(rawLaunchPct);
        setDisplayPct((prev) => (prev !== rounded ? rounded : prev));
      }
    };
    animId = requestAnimationFrame(update);
    return () => cancelAnimationFrame(animId);
  }, [rawLaunchPct, mode]);

  const backdropSrc =
    getTmdbImageUrl(session.backdropPath, 'w1280') ||
    session.fallbackBackdrop ||
    getTmdbImageUrl(session.posterPath, 'w780') ||
    session.fallbackPoster ||
    null;

  const launchTargetBytes = status?.minReadyBytes || 256 * 1024;
  const prebufferedBytes = status?.prebufferedBytes || 0;
  const remainingBytes = Math.max(0, launchTargetBytes - prebufferedBytes);
  const bytesPerSec = Math.max(1, (status?.speedKbps || 0) * 1024);
  const etaSec =
    status?.speedKbps && status.speedKbps > 15 ? Math.ceil(remainingBytes / bytesPerSec) : null;

  const mbPre = (prebufferedBytes / (1024 * 1024)).toFixed(1);
  const mbLaunch = (launchTargetBytes / (1024 * 1024)).toFixed(1);
  const speedStr =
    status && status.speedKbps >= 1024
      ? `${(status.speedKbps / 1024).toFixed(1)} MB/s`
      : `${Math.round(status?.speedKbps || 0)} KB/s`;

  const clampedPct = Math.min(100, Math.max(0, displayPct));
  const ringCircumference = 201.06; // 2 * pi * 32
  const strokeDashoffset = ringCircumference * (1 - clampedPct / 100);

  const audioTag = activeSource?.audioLanguage
    ? extractLanguageTags(activeSource.audioLanguage)[0]
    : undefined;
  const episodeContext =
    session.mediaType === 'tv' && session.seasonNumber && session.episodeNumber
      ? `S${session.seasonNumber} · E${session.episodeNumber}${session.episodeTitle ? ` · ${session.episodeTitle}` : ''}`
      : session.subtitle || '';

  const metadataParts = [
    activeSource ? getShortProviderName(activeSource) : null,
    audioTag ? `${audioTag} Audio` : activeSource ? 'Original Audio' : null,
    activeSource?.quality || null,
    activeSource?.format ? activeSource.format.toUpperCase() : null,
  ].filter(Boolean) as string[];

  const stageLabel =
    mode === 'resolving'
      ? 'Matching fastest audio & video server'
      : !status?.ready
      ? 'Connecting to peer swarm'
      : !status.headReady
      ? 'Fast-buffering media header'
      : 'Launching playback';

  return (
    <div
      onClick={(e) => e.stopPropagation()}
      className="player-interactive absolute inset-0 z-[25] flex items-center justify-center p-3 sm:p-6 overflow-hidden"
    >
      {/* Full-bleed Cinema Backdrop Scrim */}
      <div className="pointer-events-none absolute inset-0 bg-[#05070C]">
        {backdropSrc && (
          <img
            src={backdropSrc}
            alt=""
            referrerPolicy="no-referrer"
            className="h-full w-full object-cover opacity-20 scale-105"
          />
        )}
        <div
          className="absolute inset-0"
          style={{
            background:
              'radial-gradient(circle at 50% 42%, rgba(8, 11, 18, 0.58) 0%, rgba(5, 7, 12, 0.94) 76%)',
          }}
        />
        <div
          className="absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2 h-80 w-80 rounded-full opacity-25 pointer-events-none"
          style={{
            background: `radial-gradient(circle, ${accentHex}66 0%, transparent 70%)`,
          }}
        />
      </div>

      {/* Compact Landscape-Safe Cinema Prebuffer Surface */}
      <div
        className="ui-enter relative w-full max-w-lg max-h-[92vh] overflow-y-auto rounded-2xl sm:rounded-3xl border border-white/15 p-4 sm:p-6 space-y-4 shadow-[0_24px_80px_rgba(0,0,0,0.85)]"
        style={{
          background:
            'linear-gradient(180deg, rgba(16, 20, 32, 0.94) 0%, rgba(10, 13, 22, 0.97) 100%)',
          boxShadow:
            'inset 0 1px 0 rgba(255, 255, 255, 0.16), 0 24px 80px rgba(0, 0, 0, 0.85)',
        }}
      >
        {/* Top Focal Row: Progress Dial + Title & Audio Metadata */}
        <div className="flex items-center gap-4">
          <div className="relative h-16 w-16 sm:h-20 sm:w-20 shrink-0 flex items-center justify-center">
            {mode === 'p2p' ? (
              <>
                <svg className="h-full w-full -rotate-90" viewBox="0 0 76 76" aria-hidden="true">
                  <defs>
                    <linearGradient id="cinemaPrebufferGrad" x1="0%" y1="0%" x2="100%" y2="100%">
                      <stop offset="0%" stopColor={accentHex} />
                      <stop offset="100%" stopColor="#38BDF8" />
                    </linearGradient>
                  </defs>
                  <circle
                    cx="38"
                    cy="38"
                    r="32"
                    fill="none"
                    stroke="rgba(255, 255, 255, 0.1)"
                    strokeWidth="5"
                  />
                  <circle
                    cx="38"
                    cy="38"
                    r="32"
                    fill="none"
                    stroke="url(#cinemaPrebufferGrad)"
                    strokeWidth="5"
                    strokeDasharray={ringCircumference}
                    strokeDashoffset={strokeDashoffset}
                    strokeLinecap="round"
                  />
                </svg>
                <div className="absolute inset-0 flex flex-col items-center justify-center text-center">
                  <span className="text-sm sm:text-base font-bold font-mono-tabular text-white leading-none">
                    {clampedPct}%
                  </span>
                </div>
              </>
            ) : (
              <>
                <svg className="h-full w-full" viewBox="0 0 76 76" aria-hidden="true">
                  <circle
                    cx="38"
                    cy="38"
                    r="32"
                    fill="none"
                    stroke="rgba(255, 255, 255, 0.1)"
                    strokeWidth="4.5"
                  />
                </svg>
                <svg
                  className="ks-spin-arc absolute inset-0 h-full w-full"
                  viewBox="0 0 76 76"
                  aria-hidden="true"
                >
                  <defs>
                    <linearGradient id="cinemaSpinGrad" x1="0%" y1="0%" x2="100%" y2="100%">
                      <stop offset="0%" stopColor={accentHex} />
                      <stop offset="100%" stopColor="#38BDF8" stopOpacity="0.15" />
                    </linearGradient>
                  </defs>
                  <circle
                    cx="38"
                    cy="38"
                    r="32"
                    fill="none"
                    stroke="url(#cinemaSpinGrad)"
                    strokeWidth="4.5"
                    strokeDasharray="68 140"
                    strokeLinecap="round"
                  />
                </svg>
                <div className="absolute inset-0 flex items-center justify-center">
                  <Zap className="h-5 w-5 sm:h-6 sm:w-6 text-white/90" />
                </div>
              </>
            )}
          </div>

          <div className="min-w-0 flex-1 space-y-1">
            <p className="text-[11px] font-medium tracking-wide text-slate-300 truncate">
              {stageLabel}
            </p>
            <h3 className="font-display text-base sm:text-xl font-bold text-white truncate leading-tight">
              {session.title}
            </h3>
            {episodeContext && (
              <p className="text-xs text-slate-300 truncate">{episodeContext}</p>
            )}
            <p className="text-xs text-slate-300 font-mono-tabular truncate">
              {metadataParts.length > 0
                ? metadataParts.join(' · ')
                : 'Selecting Hindi & English audio'}
            </p>
          </div>
        </div>

        {/* Sleek Cinema Progress Track + Clean Unboxed Telemetry */}
        <div className="space-y-2">
          <div className="h-1.5 w-full rounded-full bg-white/10 overflow-hidden relative">
            {mode === 'p2p' ? (
              <div
                className="h-full w-full origin-left rounded-full transition-transform duration-200 ease-out"
                style={{
                  transform: `scaleX(${Math.max(0.04, clampedPct / 100)})`,
                  background: `linear-gradient(90deg, ${accentHex}, #38BDF8)`,
                }}
              />
            ) : (
              <div
                className="ks-buffer-sweep h-full w-2/5 rounded-full"
                style={{
                  background: `linear-gradient(90deg, transparent, ${accentHex}, #38BDF8, transparent)`,
                }}
              />
            )}
          </div>

          <div className="flex items-center justify-between gap-3 text-xs font-mono-tabular text-slate-300">
            {mode === 'p2p' ? (
              <>
                <div className="flex items-center gap-2 truncate">
                  <span className="text-white font-semibold">{speedStr}</span>
                  <span className="text-white/25">·</span>
                  <span>
                    {mbPre} / {mbLaunch} MB
                  </span>
                  <span className="text-white/25">·</span>
                  <span>{status?.peers ?? 0} peers</span>
                  <span className="text-white/25 hidden sm:inline">·</span>
                  <span className="hidden sm:inline text-emerald-300">
                    {status?.seeders ?? 0} seeds
                  </span>
                </div>
                <span className="shrink-0 font-semibold text-emerald-300">
                  {etaSec !== null
                    ? `~${etaSec}s`
                    : status?.headReady
                    ? 'Launching'
                    : 'Syncing'}
                </span>
              </>
            ) : (
              <>
                <span className="truncate text-slate-300">
                  {activeSource
                    ? 'Preparing instant stream startup'
                    : 'Checking verified fast streams'}
                </span>
                <span className="shrink-0 text-white font-semibold">
                  {activeSource?.quality || 'HD'}
                </span>
              </>
            )}
          </div>
        </div>

        {/* Action Row (44px+ Touch Targets) */}
        <div className="flex items-center justify-between gap-2.5 pt-1">
          <button
            type="button"
            onClick={onCancel}
            className="min-h-[44px] px-4 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] text-xs font-semibold text-slate-200 transition-colors"
          >
            Cancel
          </button>

          <div className="flex items-center gap-2 justify-end">
            {hasAlternativeSources && onSwitchServer && (
              <button
                type="button"
                onClick={onSwitchServer}
                className="min-h-[44px] px-4 rounded-xl bg-white/12 hover:bg-white/20 border border-white/15 text-xs font-semibold text-white inline-flex items-center justify-center gap-1.5 transition-colors"
              >
                <Server className="h-4 w-4" />
                <span>Switch Server</span>
              </button>
            )}
            {mode === 'p2p' && onContinueAnyway && (
              <button
                type="button"
                onClick={onContinueAnyway}
                className="min-h-[44px] px-5 rounded-xl text-xs font-semibold text-white inline-flex items-center justify-center gap-1.5 shadow-lg active:scale-95 transition-transform"
                style={{ backgroundColor: accentHex }}
              >
                <Play className="h-4 w-4 fill-current" />
                <span>Play Now</span>
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export const VideoPlayerScreen: React.FC<VideoPlayerScreenProps> = ({ session }) => {
  const {
    closePlayback,
    saveWatchProgress,
    liveChannels,
    startPlayback,
    channelHealthMap,
    markChannelHealth,
    themeColor,
  } = useAppState();
  const accent = THEME_ACCENTS[themeColor || 'red'];
  const [copiedUrl, setCopiedUrl] = useState(false);
  const [reloadTick, setReloadTick] = useState(0);

  const containerRef = useRef<HTMLDivElement>(null);
  const videoRef = useRef<HTMLVideoElement>(null);
  const hlsRef = useRef<Hls | null>(null);
  const hlsActiveRef = useRef(false);
  const dashRef = useRef<dashjs.MediaPlayerClass | null>(null);
  const dashActiveRef = useRef(false);
  const controlsTimerRef = useRef<number | null>(null);
  const playPromiseRef = useRef<Promise<void> | null>(null);
  const failedSourceIdsRef = useRef<Set<string>>(new Set());
  const failedUrlsRef = useRef<Set<string>>(new Set());
  const probedHealthMapRef = useRef<
    Map<
      string,
      {
        reachable: boolean;
        latencyMs: number;
        detectedFormat?: 'hls' | 'dash' | 'mp4';
        reason?: string;
      }
    >
  >(new Map());
  const probeSessionGenRef = useRef<number>(0);
  const parallelProbeInFlightRef = useRef<boolean>(false);
  const autoRemuxAttemptedIdsRef = useRef<Set<string>>(new Set());
  const userLockedLanguageRef = useRef<boolean>(false);
  const userSelectedSourceRef = useRef<boolean>(false);
  const hasPlayedFramesRef = useRef<boolean>(false);
  const p2pBypassForSourceRef = useRef<string | null>(null);
  const readyTorrentHashesRef = useRef<Set<string>>(new Set());
  const qualityBaseSourceRef = useRef<{
    id: string;
    url: string;
    format: StreamSource['format'];
    quality: string;
  } | null>(null);
  const pendingQualityFallbackRef = useRef<{
    sourceId: string;
    qualId: string;
  } | null>(null);
  const playerToastTimerRef = useRef<number | null>(null);
  const mountGenRef = useRef<number>(0);
  const initialResolvedResume = resolveSessionInitialResumeTime(session);
  const resumePositionRef = useRef<number>(initialResolvedResume);
  const pendingResumeTargetRef = useRef<number>(initialResolvedResume);
  const initialResumeToastTargetRef = useRef<number>(initialResolvedResume);
  const resumedToastShownRef = useRef<boolean>(false);
  const lastResumeAttemptAtRef = useRef<number>(0);
  const resumeSeekAttemptsRef = useRef<number>(0);
  const prematureReconnectCountRef = useRef<number>(0);
  const leftSeekTimerRef = useRef<number | null>(null);
  const rightSeekTimerRef = useRef<number | null>(null);
  const lastUiTimeUpdateRef = useRef<number>(0);
  const lastTimeAdvancementMsRef = useRef<number>(Date.now());
  const lastKnownVideoCurTimeRef = useRef<number>(-1);
  const liveFeedsCountRef = useRef<number>(0);
  const inPlaceStallRecoveredRef = useRef<boolean>(false);
  const movieInPlaceRecoveryMapRef = useRef<Map<string, number>>(new Map());
  const movieErrorRecoveryCountRef = useRef<number>(0);
  const lastHealthyPlaybackResetMsRef = useRef<number>(Date.now());
  const capturedProviderUsedRef = useRef<boolean>(false);
  const capturedSourceUrlRef = useRef<string>('');

  const [sources, setSources] = useState<StreamSource[]>([]);
  const [activeSource, setActiveSource] = useState<StreamSource | null>(null);
  const activeSourceRef = useRef<StreamSource | null>(null);
  useEffect(() => {
    activeSourceRef.current = activeSource;
  }, [activeSource]);

  const [subtitles, setSubtitles] = useState<SubtitleTrack[]>([]);
  const [resolvedSubUrls, setResolvedSubUrls] = useState<Record<string, string>>({});
  const [activeSubtitleId, setActiveSubtitleId] = useState<string>('off');
  const [activeCueText, setActiveCueText] = useState<string>('');

  const [p2pStatus, setP2pStatus] = useState<P2PPrebufferStatus | null>(null);
  const [p2pAttachUrl, setP2pAttachUrl] = useState<string | null>(null);
  const [p2pBypassTick, setP2pBypassTick] = useState(0);

  const [hlsLevels, setHlsLevels] = useState<HlsQualityLevel[]>([]);
  const [selectedHlsLevel, setSelectedHlsLevel] = useState<number>(-1); // -1 = Auto
  const [hlsAudioTracks, setHlsAudioTracks] = useState<AudioTrackOption[]>([]);
  const [selectedAudioTrack, setSelectedAudioTrack] = useState<number>(0);

  const [isPlaying, setIsPlaying] = useState(true);
  const [isBuffering, setIsBuffering] = useState(false);
  const [hasFirstFrame, setHasFirstFrame] = useState(false);
  const [isResolvingStreams, setIsResolvingStreams] = useState(session.mediaType !== 'live');
  const [showUnmutePrompt, setShowUnmutePrompt] = useState(false);
  const [streamError, setStreamError] = useState<string | null>(null);
  const [liveSwitchToast, setLiveSwitchToast] = useState<string | null>(null);
  const [resumedNoticeTime, setResumedNoticeTime] = useState<number | null>(null);
  const [leftSeekFeedback, setLeftSeekFeedback] = useState<{
    amount: number;
    key: number;
  } | null>(null);
  const [rightSeekFeedback, setRightSeekFeedback] = useState<{
    amount: number;
    key: number;
  } | null>(null);
  const [showRemainingTime, setShowRemainingTime] = useState(false);
  const failedLiveUrlsRef = useRef<Set<string>>(new Set());
  const liveRecoveryAttemptMapRef = useRef<
    Map<
      string,
      {
        mode: 'proxy' | 'remux' | 'direct';
        triedInPlaceReload?: boolean;
        triedRemux?: boolean;
        triedDirect?: boolean;
      }
    >
  >(new Map());
  const [liveFeedModeTick, setLiveFeedModeTick] = useState(0);
  const [liveResolveTick, setLiveResolveTick] = useState(0);
  const [currentTime, setCurrentTime] = useState(initialResolvedResume);
  const [seekPreviewTime, setSeekPreviewTime] = useState<number | null>(null);
  const seekPreviewTimeRef = useRef<number | null>(null);
  const isScrubActiveRef = useRef(false);
  const pendingUserSeekRef = useRef<{ target: number; startedAt: number } | null>(null);
  const [duration, setDuration] = useState(0);
  const [bufferedEnd, setBufferedEnd] = useState(0);

  const [volume, setVolume] = useState(1);
  const [isMuted, setIsMuted] = useState(false);
  const [brightness, setBrightness] = useState(1);
  const [playbackRate, setPlaybackRate] = useState(1);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [isLocked, setIsLocked] = useState(false);
  const [videoFit, setVideoFit] = useState<'contain' | 'cover'>('contain');

  const [showControls, setShowControls] = useState(true);
  const [openMenu, setOpenMenu] = useState<'none' | 'language' | 'quality' | 'subtitles' | 'speed' | 'sources' | 'feeds'>('none');

  // In-player Sources drawer filters
  const [drawerTypeFilter, setDrawerTypeFilter] = useState<SourceTypeFilter>('all');
  const [drawerLanguageFilter, setDrawerLanguageFilter] = useState<string>('All');
  const [drawerQualityFilter, setDrawerQualityFilter] = useState<QualityFilter>('all');
  const [selectedQualityOption, setSelectedQualityOption] = useState<string>(() =>
    normalizeQualityPresetId(storageService.getPreferredQuality())
  );

  const sourcesRef = useRef<StreamSource[]>([]);
  useEffect(() => {
    sourcesRef.current = sources;
  }, [sources]);

  // Touch/Pointer swipe gesture HUD state
  const [gestureHud, setGestureHud] = useState<{
    type: 'brightness' | 'volume';
    value: number;
  } | null>(null);
  const gestureStartRef = useRef<{
    y: number;
    side: 'left' | 'right';
    startVal: number;
  } | null>(null);

  const isLive = session.mediaType === 'live';
  const sessionKey = `${session.mediaType}-${session.mediaId}-${session.seasonNumber || 0}-${session.episodeNumber || 0}-${session.liveChannel?.id || ''}`;

  const [liveFeedIdxState, setLiveFeedIdxState] = useState<{ key: string; idx: number }>({
    key: sessionKey,
    idx: 0,
  });
  const activeLiveFeedIdx = liveFeedIdxState.key === sessionKey ? liveFeedIdxState.idx : 0;
  const setActiveLiveFeedIdx = useCallback(
    (next: number | ((prev: number) => number)) => {
      setLiveFeedIdxState((prev) => {
        const current = prev.key === sessionKey ? prev.idx : 0;
        const resolved = typeof next === 'function' ? next(current) : next;
        return { key: sessionKey, idx: resolved };
      });
    },
    [sessionKey]
  );

  const primaryLiveHasDirectReady = Boolean(
    isLive &&
      session.liveChannel &&
      [session.liveChannel, ...(session.fallbackFeeds || [])].some(
        (ch) =>
          Boolean(ch?.streamUrl) &&
          !ch.stremioMeta &&
          !ch.streamUrl.startsWith('stremio-lazy://') &&
          (/^https?:\/\//i.test(ch.streamUrl) || ch.streamUrl.startsWith('/api/'))
      )
  );
  const primaryLiveHasLazy = Boolean(
    isLive &&
      session.liveChannel &&
      [session.liveChannel, ...(session.fallbackFeeds || [])].some(
        (ch) => Boolean(ch?.stremioMeta) || Boolean(ch?.streamUrl?.startsWith('stremio-lazy://'))
      )
  );

  const [liveResolveState, setLiveResolveState] = useState<{
    key: string;
    feeds: LiveChannel[];
    resolving: boolean;
  }>({ key: '', feeds: [], resolving: false });

  const resolvedLiveFeeds = liveResolveState.key === sessionKey ? liveResolveState.feeds : [];
  const isResolvingLiveFeed =
    liveResolveState.key === sessionKey
      ? liveResolveState.resolving
      : primaryLiveHasLazy && !primaryLiveHasDirectReady;

  useEffect(() => {
    if (!isLive || !session.liveChannel) {
      setLiveResolveState({ key: sessionKey, feeds: [], resolving: false });
      return;
    }

    const rawList = [session.liveChannel, ...(session.fallbackFeeds || [])];
    const baseList: LiveChannel[] = [];
    const seenBaseUrls = new Set<string>();
    for (const ch of rawList) {
      if (!ch) continue;
      if (ch.streamUrl && !seenBaseUrls.has(ch.streamUrl)) {
        seenBaseUrls.add(ch.streamUrl);
        baseList.push(ch);
      } else if (!ch.streamUrl) {
        baseList.push(ch);
      }
      if (Array.isArray(ch.fallbackFeeds)) {
        ch.fallbackFeeds.forEach((fb, fbIdx) => {
          const fbUrl = (fb?.url || '').trim();
          if (!fbUrl || seenBaseUrls.has(fbUrl)) return;
          seenBaseUrls.add(fbUrl);
          baseList.push({
            ...ch,
            id: `${ch.id}-mirror-${fbIdx}`,
            streamUrl: fbUrl,
            playlistName: fb.label || ch.playlistName,
            headers: fb.headers || ch.headers,
            streamFormat: /\.mpd(\?|$)/i.test(fbUrl)
              ? 'dash'
              : /\.(mp4|mkv|webm)(\?|$)/i.test(fbUrl)
              ? 'mp4'
              : 'hls',
            stremioMeta: undefined,
            fallbackFeeds: undefined,
          });
        });
      }
    }
    const directReady = baseList.filter(
      (ch) =>
        Boolean(ch?.streamUrl) &&
        !ch.stremioMeta &&
        !ch.streamUrl.startsWith('stremio-lazy://') &&
        (/^https?:\/\//i.test(ch.streamUrl) || ch.streamUrl.startsWith('/api/'))
    );
    const lazyList = baseList.filter(
      (ch) => Boolean(ch?.stremioMeta) || Boolean(ch?.streamUrl?.startsWith('stremio-lazy://'))
    );

    if (lazyList.length === 0) {
      setLiveResolveState({
        key: sessionKey,
        feeds: directReady.length > 0 ? directReady : baseList,
        resolving: false,
      });
      return;
    }

    let cancelled = false;
    const resolvedPerIdx: LiveChannel[][] = lazyList.map(() => []);
    const rebuildCollected = () => {
      const seenUrls = new Set<string>();
      const ordered: LiveChannel[] = [];
      for (const item of [...directReady, ...resolvedPerIdx.flat()]) {
        const u = (item.streamUrl || '').trim();
        if (!u || !(/^https?:\/\//i.test(u) || u.startsWith('/api/'))) continue;
        if (seenUrls.has(u)) continue;
        seenUrls.add(u);
        ordered.push(item);
      }
      return ordered;
    };

    let playbackUnlocked = directReady.length > 0;
    let firstReason: string | undefined;

    setLiveResolveState({
      key: sessionKey,
      feeds: [...directReady],
      resolving: !playbackUnlocked,
    });
    setStreamError(null);
    setIsBuffering(true);

    (async () => {
      try {
        await Promise.allSettled(
          lazyList.map(async (ch, idx) => {
            const res = await liveTvAddonService.resolveLiveChannelStreamsDetailed(ch);
            if (cancelled) return;
            if (res.channels.length > 0) {
              const valid = res.channels.filter((item) => {
                const u = (item.streamUrl || '').trim();
                return Boolean(u) && (/^https?:\/\//i.test(u) || u.startsWith('/api/'));
              });
              if (valid.length > 0) {
                resolvedPerIdx[idx] = valid;
                if (!playbackUnlocked) {
                  playbackUnlocked = true;
                }
                setLiveResolveState({
                  key: sessionKey,
                  feeds: rebuildCollected(),
                  resolving: false,
                });
              }
            } else if (!firstReason && res.reason) {
              firstReason = res.reason;
            }
          })
        );

        if (cancelled) return;
        const collected = rebuildCollected();
        setLiveResolveState({
          key: sessionKey,
          feeds: collected,
          resolving: false,
        });
        if (collected.length === 0) {
          if (session.liveChannel?.id) {
            markChannelHealth(session.liveChannel.id, false);
          }
          const isDrmBlocked = Boolean(firstReason && /widevine|playready|drm/i.test(firstReason));
          if (isDrmBlocked && session.liveChannel && liveChannels.length > 1) {
            const normName = session.liveChannel.name
              .toLowerCase()
              .replace(/^(?:eng|hin|tam|tel|bng|uk|us)\s*\|\s*/i, '')
              .replace(/\b(4k|uhd|fhd|hd|sd|1080p|720p|480p|live)\b/gi, '')
              .replace(/[^a-z0-9]+/g, ' ')
              .trim();
            const mirror = normName
              ? liveChannels.find((cand) => {
                  if (cand.id === session.liveChannel?.id) return false;
                  if (cand.playlistId === session.liveChannel?.playlistId) return false;
                  if (channelHealthMap[cand.id] === false) return false;
                  const candNorm = cand.name
                    .toLowerCase()
                    .replace(/^(?:eng|hin|tam|tel|bng|uk|us)\s*\|\s*/i, '')
                    .replace(/\b(4k|uhd|fhd|hd|sd|1080p|720p|480p|live)\b/gi, '')
                    .replace(/[^a-z0-9]+/g, ' ')
                    .trim();
                  return candNorm === normName;
                })
              : undefined;
            if (mirror) {
              const cleanMirrorSource = sanitizeSourceDisplayName(mirror.playlistName, 'backup feed');
              setLiveSwitchToast(`DRM protected source skipped — switched to ${cleanMirrorSource}`);
              startPlayback({
                mediaId: 0,
                mediaType: 'live',
                title: mirror.name,
                subtitle: `${mirror.group} · ${cleanMirrorSource}`,
                liveChannel: mirror,
              });
              return;
            }
          }
          setIsBuffering(false);
          setStreamError(
            firstReason ||
              'This add-on channel did not return a playable stream right now. Click Retry or Next Channel.'
          );
        }
      } catch {
        if (cancelled) return;
        if (rebuildCollected().length === 0) {
          setLiveResolveState({ key: sessionKey, feeds: [], resolving: false });
          setIsBuffering(false);
          setStreamError('Unable to resolve stream from this Live TV add-on. Click Retry or Next Channel.');
        }
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [isLive, sessionKey, session.liveChannel, session.fallbackFeeds, liveResolveTick, markChannelHealth]);

  const liveFeedsList = useMemo(() => {
    if (!isLive || !session.liveChannel) return [];
    const expandedFallback: LiveChannel[] = [];
    for (const ch of [session.liveChannel, ...(session.fallbackFeeds || [])]) {
      if (!ch) continue;
      expandedFallback.push(ch);
      if (Array.isArray(ch.fallbackFeeds)) {
        ch.fallbackFeeds.forEach((fb, fbIdx) => {
          const fbUrl = (fb?.url || '').trim();
          if (!fbUrl) return;
          expandedFallback.push({
            ...ch,
            id: `${ch.id}-mirror-${fbIdx}`,
            streamUrl: fbUrl,
            playlistName: fb.label || ch.playlistName,
            headers: fb.headers || ch.headers,
            streamFormat: /\.mpd(\?|$)/i.test(fbUrl)
              ? 'dash'
              : /\.(mp4|mkv|webm)(\?|$)/i.test(fbUrl)
              ? 'mp4'
              : 'hls',
            stremioMeta: undefined,
            fallbackFeeds: undefined,
          });
        });
      }
    }
    const sourcePool =
      resolvedLiveFeeds.length > 0
        ? resolvedLiveFeeds
        : expandedFallback;
    const seen = new Set<string>();
    const list = sourcePool.filter((ch) => {
      if (!ch?.streamUrl || ch.streamUrl.startsWith('stremio-lazy://')) return false;
      const isUnsupportedDrm =
        /\b(widevine|playready|fairplay)\b/i.test(ch.drm?.type || '') &&
        !(ch.drm?.clearKeys && Object.keys(ch.drm.clearKeys).length > 0);
      if (isUnsupportedDrm) return false;
      const key = ch.streamUrl.trim();
      if (seen.has(key)) return false;
      seen.add(key);
      return true;
    });
    liveFeedsCountRef.current = list.length;
    return list;
  }, [isLive, session.liveChannel, session.fallbackFeeds, resolvedLiveFeeds]);

  const [fetchedLiveEventsFeed, setFetchedLiveEventsFeed] = useState<SportsEvent[]>([]);
  const liveEventsFeed = useMemo<SportsEvent[]>(() => {
    if (!isLive) return [];
    if (session.liveEventsFeed && session.liveEventsFeed.length > 0) {
      return session.liveEventsFeed;
    }
    if (fetchedLiveEventsFeed.length > 0) return fetchedLiveEventsFeed;
    const cached = cricbuzzService.getCachedSportsEvents();
    if (cached.length > 0) return cached;
    return session.liveEvent ? [session.liveEvent] : [];
  }, [isLive, session.liveEventsFeed, session.liveEvent, fetchedLiveEventsFeed]);

  useEffect(() => {
    if (!isLive || (session.liveEventsFeed && session.liveEventsFeed.length > 0)) return;
    if (cricbuzzService.getCachedSportsEvents().length > 0) return;
    let cancelled = false;
    void cricbuzzService
      .fetchSportsEvents(liveChannels)
      .then((res) => {
        if (!cancelled && res.events.length > 0) {
          setFetchedLiveEventsFeed(res.events);
        }
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [isLive, session.liveEventsFeed, liveChannels]);

  const [liveClockNowMs, setLiveClockNowMs] = useState<number>(() => Date.now());
  useEffect(() => {
    if (!isLive || isFullscreen) return;
    setLiveClockNowMs(Date.now());
    const id = window.setInterval(() => {
      setLiveClockNowMs(Date.now());
    }, 1000);
    return () => window.clearInterval(id);
  }, [isLive, isFullscreen]);

  const activeLiveEvent = useMemo<SportsEvent | null>(() => {
    if (!isLive) return null;
    if (session.liveEvent) return session.liveEvent;
    const chTitle = (session.liveChannel?.name || session.title || '').toLowerCase();
    return (
      liveEventsFeed.find(
        (ev) =>
          ev.channels.some((c) => c.streamUrl === session.liveChannel?.streamUrl) ||
          (chTitle &&
            (chTitle.includes(ev.team1.name.toLowerCase()) ||
              chTitle.includes(ev.team2.name.toLowerCase())))
      ) || null
    );
  }, [isLive, session.liveEvent, session.liveChannel, session.title, liveEventsFeed]);

  const playbackRateRef = useRef(playbackRate);
  const isMutedRef = useRef(isMuted);
  const volumeRef = useRef(volume);
  const seekOffsetSecondsRef = useRef<number>(0);
  const [probedDurationSeconds, setProbedDurationSeconds] = useState<number>(0);
  const [tmdbRuntimeSeconds, setTmdbRuntimeSeconds] = useState<number>(
    session.runtimeMinutes && session.runtimeMinutes > 0 ? session.runtimeMinutes * 60 : 0
  );

  const durationRef = useRef(duration);
  const knownRuntimeRef = useRef(0);
  const expectedTmdbRuntimeRef = useRef(
    session.runtimeMinutes && session.runtimeMinutes > 0 ? session.runtimeMinutes * 60 : 0
  );
  const activeSourceUrlRef = useRef(activeSource?.url || '');

  useEffect(() => {
    playbackRateRef.current = playbackRate;
    isMutedRef.current = isMuted;
    volumeRef.current = volume;
  }, [playbackRate, isMuted, volume]);

  useEffect(() => {
    durationRef.current = duration;
  }, [duration]);

  useEffect(() => {
    activeSourceUrlRef.current = activeSource?.url || '';
  }, [activeSource?.url]);

  const initialRuntimeSeconds =
    session.runtimeMinutes && session.runtimeMinutes > 0 ? session.runtimeMinutes * 60 : 0;
  const knownRuntimeSeconds = Math.max(
    initialRuntimeSeconds,
    probedDurationSeconds,
    tmdbRuntimeSeconds
  );

  useEffect(() => {
    knownRuntimeRef.current = knownRuntimeSeconds;
    expectedTmdbRuntimeRef.current = Math.max(initialRuntimeSeconds, tmdbRuntimeSeconds);
  }, [knownRuntimeSeconds, initialRuntimeSeconds, tmdbRuntimeSeconds]);

  // Ensure TMDB runtime is resolved even when launched from Home / Continue Watching / Catalog without runtimeMinutes
  useEffect(() => {
    if (initialRuntimeSeconds > 0) {
      setTmdbRuntimeSeconds(initialRuntimeSeconds);
      return;
    }
    const isSyntheticLive = session.mediaId >= 880001 && session.mediaId <= 899999;
    if (isLive || isSyntheticLive || !session.mediaId || session.mediaId <= 0) {
      setTmdbRuntimeSeconds(0);
      return;
    }

    let cancelled = false;
    (async () => {
      try {
        let runtimeMin = 0;
        if (session.mediaType === 'tv') {
          if (session.seasonNumber && session.episodeNumber) {
            const season = await tmdbService.getSeasonDetails(
              session.mediaId,
              session.seasonNumber
            );
            const ep = season.episodes?.find(
              (item) => item.episodeNumber === session.episodeNumber
            );
            if (ep?.runtime && ep.runtime > 0) {
              runtimeMin = ep.runtime;
            }
          }
          if (!runtimeMin) {
            const details = await tmdbService.getMediaDetails(session.mediaId, 'tv');
            if (details?.runtime && details.runtime > 0) {
              runtimeMin = details.runtime;
            }
          }
        } else {
          const details = await tmdbService.getMediaDetails(session.mediaId, 'movie');
          if (details?.runtime && details.runtime > 0) {
            runtimeMin = details.runtime;
          }
        }
        if (!cancelled && runtimeMin > 0) {
          setTmdbRuntimeSeconds(runtimeMin * 60);
        }
      } catch {
        // Ignore non-fatal runtime metadata lookup failure
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [
    isLive,
    initialRuntimeSeconds,
    session.mediaId,
    session.mediaType,
    session.seasonNumber,
    session.episodeNumber,
  ]);

  const isAnimeSession = Boolean(
    session.genreIds?.includes(16) || session.originalLanguage === 'ja'
  );

  const isStreamDurationMismatch = useCallback(
    (rawDurSec: number, expectedSec: number): boolean => {
      if (isLive || !Number.isFinite(rawDurSec) || rawDurSec < 90) return false;
      const isMovie = session.mediaType !== 'tv';
      if (isMovie) {
        if (expectedSec >= 45 * 60) {
          return Math.abs(rawDurSec - expectedSec) > Math.max(15 * 60, expectedSec * 0.18);
        }
        if (expectedSec > 0 && expectedSec < 45 * 60) {
          return rawDurSec < expectedSec * 0.7 || rawDurSec > expectedSec * 1.4;
        }
        return rawDurSec < 65 * 60;
      }
      if (expectedSec >= 10 * 60) {
        const minEpSec = Math.max(4 * 60, expectedSec * 0.5);
        const maxEpSec = Math.max(isAnimeSession ? 42 * 60 : 52 * 60, expectedSec * 1.7);
        return rawDurSec < minEpSec || rawDurSec > maxEpSec;
      }
      return rawDurSec < 5 * 60 || rawDurSec > 90 * 60;
    },
    [isLive, session.mediaType, isAnimeSession]
  );

  const applyReportedDuration = useCallback(
    (rawDur: number, opts?: { isAbsoluteFullDuration?: boolean; isSeekableRange?: boolean }) => {
      if (!Number.isFinite(rawDur) || rawDur <= 0) return;
      const isRemux = isServerRemuxUrl(activeSourceUrlRef.current);
      // On server remux (fragmented MP4) streams, browser seekable.end / non-absolute video.duration only reflect the
      // currently buffered window since `ss`, never the total movie/episode length.
      if (isRemux && !opts?.isAbsoluteFullDuration) {
        return;
      }
      if (opts?.isSeekableRange && rawDur < 90) {
        return;
      }
      const totalCandidate = rawDur;
      const curPos =
        seekOffsetSecondsRef.current + (videoRef.current?.currentTime || 0);
      const knownRuntime = knownRuntimeRef.current;
      const currentDur = durationRef.current;

      // Never accept a partial duration shorter than what has already played
      if (totalCandidate + 0.5 < curPos) return;

      // Ignore tiny chunk/init-fragment durations (e.g. 9s-18s) when full runtime metadata is known or likely
      if (knownRuntime >= 180 && totalCandidate < Math.min(180, knownRuntime * 0.35)) {
        return;
      }

      // Never shrink a valid existing duration down to a short progressive window
      if (currentDur >= 180 && totalCandidate < Math.min(120, currentDur * 0.35)) {
        return;
      }

      if (
        currentDur === 0 ||
        totalCandidate > currentDur ||
        Math.abs(totalCandidate - currentDur) >= 1
      ) {
        durationRef.current = totalCandidate;
        setDuration(totalCandidate);
      }
    },
    []
  );

  useEffect(() => {
    let parsedSs = 0;
    if (activeSource?.url) {
      try {
        const u = new URL(activeSource.url, window.location.origin);
        const ssVal = Number(u.searchParams.get('ss') || '0');
        if (Number.isFinite(ssVal) && ssVal > 0) {
          parsedSs = Math.floor(ssVal);
        }
      } catch {
        // Ignore relative/malformed URL parsing
      }
    }
    seekOffsetSecondsRef.current = parsedSs;

    const initialDur =
      session.runtimeMinutes && session.runtimeMinutes > 0 ? session.runtimeMinutes * 60 : 0;
    const preservedDur =
      parsedSs > 0
        ? Math.max(initialDur, knownRuntimeRef.current, durationRef.current)
        : Math.max(initialDur, knownRuntimeRef.current);
    setProbedDurationSeconds(initialDur);
    durationRef.current = preservedDur;
    setDuration(preservedDur);

    const srcUrl = activeSource?.url || '';
    const isRemux = isServerRemuxUrl(srcUrl);
    const isExplicitDirectFile = /\.(mp4|webm|m4v)(\?|$)/i.test(srcUrl);
    if (
      srcUrl &&
      !isLive &&
      activeSource?.format !== 'youtube' &&
      activeSource?.format !== 'embed' &&
      (isRemux || (activeSource?.format !== 'hls' && !isExplicitDirectFile))
    ) {
      let probeActive = true;
      const headProbeUrl = isRemux ? stripSeekParam(srcUrl) : srcUrl;
      fetch(headProbeUrl, { method: 'HEAD' })
        .then((res) => {
          if (!probeActive) return;
          const ct = (res.headers.get('content-type') || '').toLowerCase();
          if (!isRemux && (ct.includes('mpegurl') || ct.includes('m3u8'))) {
            setActiveSource((prev) =>
              prev && prev.id === activeSource?.id && prev.format !== 'hls'
                ? { ...prev, format: 'hls' }
                : prev
            );
            return;
          }
          const hdr = res.headers.get('x-content-duration');
          if (hdr) {
            const parsed = parseFloat(hdr);
            if (Number.isFinite(parsed) && parsed > 0) {
              setProbedDurationSeconds(parsed);
              applyReportedDuration(parsed, { isAbsoluteFullDuration: true });
            }
          }
        })
        .catch(() => {});
      return () => {
        probeActive = false;
      };
    }
  }, [
    activeSource?.id,
    activeSource?.url,
    activeSource?.format,
    isLive,
    session.runtimeMinutes,
    applyReportedDuration,
  ]);

  const rawReportedDuration =
    Number.isFinite(duration) &&
    duration > 0 &&
    (knownRuntimeSeconds <= 0 || duration >= knownRuntimeSeconds * 0.4)
      ? duration
      : knownRuntimeSeconds > 0
      ? knownRuntimeSeconds
      : Number.isFinite(duration) && duration > 0
      ? duration
      : 0;
  const effectiveDuration =
    rawReportedDuration > 0 && rawReportedDuration + 0.5 >= currentTime
      ? rawReportedDuration
      : knownRuntimeSeconds > 0 && knownRuntimeSeconds + 0.5 >= currentTime
      ? knownRuntimeSeconds
      : 0;

  const switchLiveChannel = useCallback(
    (direction: 1 | -1) => {
      if (!isLive || liveChannels.length <= 1 || !session.liveChannel) return;
      const validPool = liveChannels.filter(
        (c) =>
          c.streamUrl.startsWith('https://') ||
          c.streamUrl.startsWith('http://') ||
          c.streamUrl.startsWith('/api/') ||
          c.streamUrl.startsWith('stremio-lazy://')
      );
      const pool = validPool.length > 0 ? validPool : liveChannels;
      const normName = (n: string) =>
        n.replace(/\[[^\]]*\]|\([^)]*\)/g, '').replace(/\s+/g, ' ').trim().toLowerCase();

      // Deduplicate by normalized channel name so Next Channel always moves to a distinct channel
      const uniqueGroups: Array<{ key: string; primary: LiveChannel; feeds: LiveChannel[] }> = [];
      const groupIdxByKey = new Map<string, number>();
      for (const item of pool) {
        const key = normName(item.name) || item.id;
        const existingIdx = groupIdxByKey.get(key);
        if (existingIdx === undefined) {
          groupIdxByKey.set(key, uniqueGroups.length);
          uniqueGroups.push({ key, primary: item, feeds: [item] });
        } else {
          const grp = uniqueGroups[existingIdx];
          if (!grp.feeds.some((f) => f.streamUrl.trim() === item.streamUrl.trim())) {
            grp.feeds.push(item);
          }
          // Prefer healthy / direct / non-geo-blocked primary feed
          const curScore =
            (channelHealthMap[grp.primary.id] === true ? 10 : channelHealthMap[grp.primary.id] === false ? -10 : 0) +
            (!grp.primary.streamUrl.startsWith('stremio-lazy://') ? 3 : 0);
          const itemScore =
            (channelHealthMap[item.id] === true ? 10 : channelHealthMap[item.id] === false ? -10 : 0) +
            (!item.streamUrl.startsWith('stremio-lazy://') ? 3 : 0);
          if (itemScore > curScore) {
            grp.primary = item;
          }
        }
      }

      if (uniqueGroups.length === 0) return;
      const currentKey = normName(session.liveChannel.name) || session.liveChannel.id;
      const currentGroupIdx = uniqueGroups.findIndex(
        (g) => g.key === currentKey || g.feeds.some((f) => f.id === session.liveChannel?.id)
      );
      const startIdx = currentGroupIdx >= 0 ? currentGroupIdx : 0;
      const currentPlaylistId = session.liveChannel.playlistId;
      const currentFailed =
        Boolean(streamError) ||
        failedLiveUrlsRef.current.size > 0 ||
        (!isResolvingLiveFeed && liveFeedsList.length === 0);

      if (currentFailed && session.liveChannel.id) {
        markChannelHealth(session.liveChannel.id, false);
      }

      let chosenGroup: { key: string; primary: LiveChannel; feeds: LiveChannel[] } | null = null;
      const isHealthyGroup = (g: { primary: LiveChannel; feeds: LiveChannel[] }) =>
        g.feeds.some((f) => channelHealthMap[f.id] !== false);
      const isGeoBlocked = (ch: LiveChannel) => /geo-?blocked/i.test(ch.name);

      // Pass 1: if current channel failed, prioritize next healthy non-geo-blocked channel from a DIFFERENT working source or verified healthy/direct stream
      if (currentFailed) {
        for (let step = 1; step < uniqueGroups.length; step += 1) {
          const idx = (startIdx + step * direction + uniqueGroups.length) % uniqueGroups.length;
          const grp = uniqueGroups[idx];
          if (!isHealthyGroup(grp) || isGeoBlocked(grp.primary)) continue;
          const isVerifiedOrDirect =
            channelHealthMap[grp.primary.id] === true ||
            !grp.primary.streamUrl.startsWith('stremio-lazy://');
          if (grp.primary.playlistId !== currentPlaylistId || isVerifiedOrDirect) {
            chosenGroup = grp;
            break;
          }
        }
      }

      // Pass 2: any healthy non-geo-blocked distinct channel
      if (!chosenGroup) {
        for (let step = 1; step < uniqueGroups.length; step += 1) {
          const idx = (startIdx + step * direction + uniqueGroups.length) % uniqueGroups.length;
          const grp = uniqueGroups[idx];
          if (isHealthyGroup(grp) && !isGeoBlocked(grp.primary)) {
            chosenGroup = grp;
            break;
          }
        }
      }

      // Pass 3: any distinct channel
      if (!chosenGroup) {
        const idx = (startIdx + direction + uniqueGroups.length) % uniqueGroups.length;
        chosenGroup = uniqueGroups[idx];
      }

      if (chosenGroup) {
        const healthyFeeds = chosenGroup.feeds.filter((f) => channelHealthMap[f.id] !== false);
        const orderedFeeds = healthyFeeds.length > 0 ? healthyFeeds : chosenGroup.feeds;
        const chosen = orderedFeeds[0];
        const matchingFallbacks = orderedFeeds.slice(1);
        setStreamError(null);
        setActiveSource(null);
        startPlayback({
          mediaId: 0,
          mediaType: 'live',
          title: chosen.name,
          subtitle: `${chosen.group} · ${sanitizeSourceDisplayName(chosen.playlistName, 'Live Broadcast')}${matchingFallbacks.length > 0 ? ` · ${matchingFallbacks.length + 1} Feeds` : ''}`,
          liveChannel: chosen,
          fallbackFeeds: matchingFallbacks,
          liveEventsFeed: liveEventsFeed.length > 0 ? liveEventsFeed : undefined,
        });
      }
    },
    [
      isLive,
      liveChannels,
      session.liveChannel,
      channelHealthMap,
      streamError,
      isResolvingLiveFeed,
      liveFeedsList.length,
      markChannelHealth,
      startPlayback,
      liveEventsFeed,
    ]
  );

  // Reset live backup tracking & resume position only when session identity changes
  useEffect(() => {
    const initialResume = resolveSessionInitialResumeTime(session);
    resumePositionRef.current = initialResume;
    pendingResumeTargetRef.current = initialResume;
    initialResumeToastTargetRef.current = initialResume;
    resumedToastShownRef.current = false;
    prematureReconnectCountRef.current = 0;
    movieErrorRecoveryCountRef.current = 0;
    movieInPlaceRecoveryMapRef.current.clear();
    lastHealthyPlaybackResetMsRef.current = Date.now();
    resumeSeekAttemptsRef.current = 0;
    setResumedNoticeTime(null);
    setCurrentTime(initialResume);
    setLiveFeedIdxState({ key: sessionKey, idx: 0 });
    hasPlayedFramesRef.current = false;
    lastTimeAdvancementMsRef.current = Date.now();
    lastKnownVideoCurTimeRef.current = -1;
    failedLiveUrlsRef.current.clear();
    liveRecoveryAttemptMapRef.current.clear();
    setLiveFeedModeTick(0);
    setLiveResolveTick(0);
    setLiveSwitchToast(null);
    qualityBaseSourceRef.current = null;
    pendingQualityFallbackRef.current = null;
    setSelectedQualityOption(normalizeQualityPresetId(storageService.getPreferredQuality()));
    capturedProviderUsedRef.current = false;
    capturedSourceUrlRef.current = '';
    activeSourceRef.current = null;
    setActiveSource(null);
  }, [sessionKey, session.initialTime, isLive]);

  useEffect(() => {
    hasPlayedFramesRef.current = false;
    movieErrorRecoveryCountRef.current = 0;
    prematureReconnectCountRef.current = 0;
    inPlaceStallRecoveredRef.current = false;
    lastTimeAdvancementMsRef.current = Date.now();
    lastKnownVideoCurTimeRef.current = -1;
  }, [activeSource?.id, sessionKey]);

  useEffect(() => {
    setHasFirstFrame(false);
  }, [activeSource?.id, reloadTick, sessionKey]);

  // Activate selected Live TV channel or backup feed cleanly
  useEffect(() => {
    if (!isLive || !session.liveChannel) return;
    if (isResolvingLiveFeed) {
      if (activeSourceRef.current) {
        setSources([]);
        setActiveSource(null);
      }
      return;
    }
    const ch =
      liveFeedsList[activeLiveFeedIdx] ||
      (session.liveChannel.streamUrl.startsWith('stremio-lazy://') ? null : session.liveChannel);
    if (!ch || !ch.streamUrl || ch.streamUrl.startsWith('stremio-lazy://')) return;

    const attempt = liveRecoveryAttemptMapRef.current.get(ch.streamUrl);
    const isDash = isLikelyDashChannel(ch);
    const shouldDirect = attempt?.mode === 'direct';
    const shouldRemux =
      !isDash &&
      (attempt?.mode === 'remux' ||
        (attempt?.mode !== 'direct' && Boolean(ch.needsRemux || /\.(ts|mpegts|mkv|avi|flv|wmv)(\?|$)/i.test(ch.streamUrl))));
    // Keep upstream .mpd URL intact so dash.js resolves relative BaseURL & SegmentTemplate paths; dash.js RequestInterceptor proxies requests
    const playUrl = isDash ? ch.streamUrl.trim() : buildLivePlayUrl(ch, { remux: shouldRemux, direct: shouldDirect });
    const nextFormat: StreamSource['format'] = isDash
      ? 'dash'
      : shouldRemux || /\.mp4(\?|$)/i.test(ch.streamUrl)
      ? 'mp4'
      : 'hls';

    const liveSrc: StreamSource = {
      id: `${ch.id}-feed-${activeLiveFeedIdx}-${attempt?.mode || 'default'}`,
      providerName: ch.playlistName,
      label: `${ch.name} · ${
        isDash
          ? ch.drm?.clearKeys
            ? 'Live DASH (ClearKey)'
            : ch.drm?.licenseUrl
            ? 'Live DASH (Protected)'
            : 'Live DASH'
          : shouldRemux
          ? 'Live Transcode'
          : shouldDirect
          ? 'Direct Live'
          : 'Live HLS'
      }${liveFeedsList.length > 1 ? ` (Feed ${activeLiveFeedIdx + 1}/${liveFeedsList.length})` : ''}`,
      quality: 'Auto (Live)',
      url: playUrl,
      format: nextFormat,
      headers: ch.headers,
      drm: ch.drm,
      bypassProxy: shouldDirect,
      isVerified: true,
    };
    setSources([liveSrc]);

    // Keep active playing stream completely stable when backup feeds resolve in background
    const currentActive = activeSourceRef.current;
    if (
      currentActive &&
      currentActive.url === playUrl &&
      currentActive.format === nextFormat &&
      Boolean(currentActive.bypassProxy) === shouldDirect
    ) {
      return;
    }

    hasPlayedFramesRef.current = false;
    inPlaceStallRecoveredRef.current = false;
    lastTimeAdvancementMsRef.current = Date.now();
    lastKnownVideoCurTimeRef.current = -1;
    setIsBuffering(true);
    setActiveSource(liveSrc);
    setSubtitles([]);
  }, [isLive, session.liveChannel, liveFeedsList, activeLiveFeedIdx, isResolvingLiveFeed, liveFeedModeTick]);

  const isBengaliSession = useMemo(
    () =>
      bengaliSerialService.isBengaliSerialOrCartoon({
        title: session.title,
        originalLanguage: session.originalLanguage,
        bengaliSerialSlug: session.bengaliSerialSlug,
      }) || (session.mediaId >= 895000 && session.mediaId <= 899999),
    [session.title, session.originalLanguage, session.bengaliSerialSlug, session.mediaId]
  );

  // Resolve stream sources & subtitles progressively via shared subscription
  useEffect(() => {
    failedSourceIdsRef.current.clear();
    failedUrlsRef.current.clear();
    probedHealthMapRef.current.clear();
    probeSessionGenRef.current += 1;
    parallelProbeInFlightRef.current = false;
    autoRemuxAttemptedIdsRef.current.clear();
    userLockedLanguageRef.current = false;
    userSelectedSourceRef.current = Boolean(session.preferredSourceId);
    hasPlayedFramesRef.current = false;
    p2pBypassForSourceRef.current = null;
    capturedProviderUsedRef.current = false;
    capturedSourceUrlRef.current = '';
    setIsResolvingStreams(!isLive);
    setShowUnmutePrompt(false);
    setStreamError(null);
    if (!isLive || !session.liveChannel) {
      setIsBuffering(false);
    }

    const watchKey = getWatchProgressKeyForSession(session);
    const capturedEntry =
      !isLive && !session.preferredSourceId
        ? storageService.getCapturedProvider(watchKey)
        : null;

    if (!isLive) {
      activeSourceRef.current = null;
      setActiveSource(null);
      setSources([]);
      setSubtitles([]);
      setResolvedSubUrls({});
      setHasFirstFrame(false);

      if (capturedEntry?.source?.url) {
        const capSrc = capturedEntry.source;
        const capTarget = Math.floor(
          Math.max(
            resolveSessionInitialResumeTime(session),
            capturedEntry.resumeTime || 0,
            resumePositionRef.current
          )
        );
        let preparedCap = capSrc;
        if (capTarget > 3) {
          resumePositionRef.current = capTarget;
          initialResumeToastTargetRef.current = capTarget;
          setCurrentTime(capTarget);
          if (isServerRemuxUrl(capSrc.url)) {
            seekOffsetSecondsRef.current = capTarget;
            pendingResumeTargetRef.current = 0;
            preparedCap = { ...capSrc, url: buildUrlWithSeekParam(capSrc.url, capTarget) };
          } else {
            seekOffsetSecondsRef.current = 0;
            pendingResumeTargetRef.current = capTarget;
          }
        } else {
          seekOffsetSecondsRef.current = 0;
          pendingResumeTargetRef.current = 0;
        }
        if (capturedEntry.duration > 5 && knownRuntimeRef.current <= 0) {
          setProbedDurationSeconds(capturedEntry.duration);
        }
        capturedProviderUsedRef.current = true;
        capturedSourceUrlRef.current = capSrc.url;
        void resumeMomentCache.hydrateFromCacheStorage(capSrc.url);
        activeSourceRef.current = preparedCap;
        setSources([capSrc]);
        setActiveSource(preparedCap);
        setIsBuffering(true);
      }
    }
    setDrawerTypeFilter('all');
    setSelectedQualityOption('auto');
    setDrawerLanguageFilter('All');
    setDrawerQualityFilter('all');

    let active = true;
    const resolvedSubIdsSeen = new Set<string>();

    const syncSubtitles = async (subs: SubtitleTrack[]) => {
      setSubtitles(subs);
      const missing = subs.filter((s) => !resolvedSubIdsSeen.has(s.id));
      if (missing.length === 0) return;
      missing.forEach((s) => resolvedSubIdsSeen.add(s.id));
      const urlMap: Record<string, string> = {};
      await Promise.allSettled(
        missing.map(async (sub) => {
          urlMap[sub.id] = await resolveSubtitleTrackUrl(sub);
        })
      );
      if (active && Object.keys(urlMap).length > 0) {
        setResolvedSubUrls((prev) => ({ ...prev, ...urlMap }));
      }
    };

    if (isLive && session.liveChannel) {
      return () => {
        active = false;
      };
    }

    const applySnapshot = (
      nextSources: StreamSource[],
      nextSubs: SubtitleTrack[],
      isDone: boolean
    ) => {
      if (!active) return;
      if (isDone) {
        setIsResolvingStreams(false);
      }
      const preferredOverride = session.preferredSourceId
        ? session.initialSources?.find((s) => s.id === session.preferredSourceId)
        : undefined;
      const mergedIncoming = preferredOverride
        ? nextSources.map((s) => (s.id === preferredOverride.id ? preferredOverride : s))
        : nextSources;

      const baseAllowed = mergedIncoming.filter((s) => {
        if (
          s.format === 'youtube' ||
          /(?:youtube\.com|youtu\.be|youtube-nocookie\.com|peertube|joinpeertube)/i.test(
            `${s.providerName || ''} ${s.id || ''} ${s.url || ''}`
          )
        ) {
          return false;
        }
        if (
          !isLive &&
          typeof s.durationSec === 'number' &&
          s.durationSec >= 90 &&
          isStreamDurationMismatch(s.durationSec, expectedTmdbRuntimeRef.current)
        ) {
          return false;
        }
        return true;
      });

      const allowedSources =
        capturedEntry?.source?.url &&
        !failedSourceIdsRef.current.has(capturedEntry.source.id) &&
        !baseAllowed.some(
          (s) =>
            (getCanonicalStreamTargetUrl(s.url) || s.url) ===
            (getCanonicalStreamTargetUrl(capturedEntry.source.url) || capturedEntry.source.url)
        )
          ? [capturedEntry.source, ...baseAllowed]
          : baseAllowed;

      if (allowedSources.length > 0) {
        setSources(allowedSources);
      } else if (isDone && isBengaliSession) {
        setSources([]);
      }
      if (nextSubs.length > 0) {
        void syncSubtitles(nextSubs);
      }

      const getActiveResumeSeconds = () => {
        const videoCur = videoRef.current?.currentTime || 0;
        const absCur = seekOffsetSecondsRef.current + videoCur;
        if (pendingResumeTargetRef.current > 3 && seekOffsetSecondsRef.current === 0 && videoCur < 3) {
          return Math.max(resumePositionRef.current, pendingResumeTargetRef.current);
        }
        return Math.max(absCur, resumePositionRef.current, pendingResumeTargetRef.current);
      };

      const prepareWithResume = (src: StreamSource): StreamSource => {
        if (isLive) return src;
        const target = Math.floor(getActiveResumeSeconds());
        if (target <= 3) {
          seekOffsetSecondsRef.current = 0;
          pendingResumeTargetRef.current = 0;
          return src;
        }
        resumePositionRef.current = target;
        if (isServerRemuxUrl(src.url)) {
          seekOffsetSecondsRef.current = target;
          pendingResumeTargetRef.current = 0;
          return { ...src, url: buildUrlWithSeekParam(src.url, target) };
        }
        seekOffsetSecondsRef.current = 0;
        pendingResumeTargetRef.current = target;
        return src;
      };

      const pickDiverseProbeBatch = (pool: StreamSource[], limit = 8): StreamSource[] => {
        const directPool = pool.filter((s) => {
          if (failedSourceIdsRef.current.has(s.id)) return false;
          if (s.format === 'youtube' || s.format === 'embed') return false;
          if (s.url.includes('/api/torrent/stream')) return false;
          const canon = getCanonicalStreamTargetUrl(s.url);
          if (canon && failedUrlsRef.current.has(canon)) return false;
          if (probedHealthMapRef.current.has(canon || s.url)) return false;
          return true;
        });
        if (directPool.length === 0) return [];
        const picked: StreamSource[] = [];
        const seenProviders = new Set<string>();
        const seenUrls = new Set<string>();
        const tryPush = (s: StreamSource) => {
          const key = getCanonicalStreamTargetUrl(s.url) || s.url;
          if (seenUrls.has(key) || picked.length >= limit) return;
          seenUrls.add(key);
          picked.push(s);
        };
        // Prioritize non-remux direct mirrors across distinct providers first for fastest start
        const sortedForRace = [...directPool].sort((a, b) => {
          const aRemux = isServerRemuxUrl(a.url) ? 1 : 0;
          const bRemux = isServerRemuxUrl(b.url) ? 1 : 0;
          if (aRemux !== bRemux) return aRemux - bRemux;
          const aHls = a.format === 'hls' || a.format === 'mp4' ? 0 : 1;
          const bHls = b.format === 'hls' || b.format === 'mp4' ? 0 : 1;
          return aHls - bHls;
        });
        for (const s of sortedForRace) {
          const pKey = (getShortProviderName(s) || '').toLowerCase();
          if (pKey && !seenProviders.has(pKey)) {
            seenProviders.add(pKey);
            tryPush(s);
          }
        }
        for (const s of sortedForRace) {
          tryPush(s);
        }
        return picked;
      };

      const runParallelStartupRace = async (pool: StreamSource[], doneFlag: boolean) => {
        const myProbeGen = probeSessionGenRef.current;
        const batch = pickDiverseProbeBatch(pool, 8);
        if (batch.length === 0) {
          const fallbackPick = selectBestPlayableSource(
            pool,
            failedSourceIdsRef.current,
            session.preferredSourceId,
            doneFlag,
            failedUrlsRef.current
          );
          if (active && myProbeGen === probeSessionGenRef.current && !activeSourceRef.current && fallbackPick) {
            setActiveSource(prepareWithResume(fallbackPick));
          }
          return;
        }
        parallelProbeInFlightRef.current = true;
        const probeAbort = new AbortController();
        const probeTimer = window.setTimeout(() => probeAbort.abort(), 2400);
        try {
          const resp = await fetch(resolveApiUrl('/api/stream-probe'), {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            signal: probeAbort.signal,
            body: JSON.stringify({
              candidates: batch.map((s) => ({
                id: s.id,
                url: s.url,
                headers: s.headers,
                format: s.format,
              })),
              timeoutMs: 1850,
              earlyExitMs: 140,
              isMovie: session.mediaType === 'movie',
            }),
          });
          window.clearTimeout(probeTimer);
          if (!active || myProbeGen !== probeSessionGenRef.current || activeSourceRef.current) {
            return;
          }
          if (resp.ok) {
            const data = (await resp.json()) as {
              results?: Array<{
                id: string;
                reachable: boolean;
                latencyMs: number;
                detectedFormat?: 'hls' | 'dash' | 'mp4';
                reason?: string;
              }>;
              fastestId?: string | null;
            };
            const map = new Map<string, StreamSource>();
            batch.forEach((s) => map.set(s.id, s));
            const deterministicDeadReasons = new Set([
              'html-or-json',
              'too-small-trailer',
              'http-404',
              'http-410',
              'http-451',
              'http-401',
              'http-403',
              'blocked-host',
              'network-error',
            ]);
            for (const r of data.results || []) {
              const src = map.get(r.id);
              if (!src) continue;
              const canon = getCanonicalStreamTargetUrl(src.url) || src.url;
              probedHealthMapRef.current.set(canon, {
                reachable: r.reachable,
                latencyMs: r.latencyMs,
                detectedFormat: r.detectedFormat,
                reason: r.reason,
              });
              if (!r.reachable && r.reason && deterministicDeadReasons.has(r.reason)) {
                failedSourceIdsRef.current.add(src.id);
                if (canon) failedUrlsRef.current.add(canon);
              }
            }
            const winners = (data.results || [])
              .filter((r) => r.reachable && map.has(r.id))
              .sort((a, b) => a.latencyMs - b.latencyMs);
            if (winners.length > 0) {
              const bestResult = winners[0];
              const baseWinner = map.get(bestResult.id)!;
              const upgradedWinner: StreamSource =
                bestResult.detectedFormat && baseWinner.format !== bestResult.detectedFormat
                  ? { ...baseWinner, format: bestResult.detectedFormat }
                  : baseWinner;
              setIsBuffering(true);
              setActiveSource(prepareWithResume(upgradedWinner));
              return;
            }
          }
        } catch {
          // Probe unavailable — fall back immediately to best static candidate below
        } finally {
          window.clearTimeout(probeTimer);
          if (myProbeGen === probeSessionGenRef.current) {
            parallelProbeInFlightRef.current = false;
          }
        }
        if (!active || myProbeGen !== probeSessionGenRef.current || activeSourceRef.current) {
          return;
        }
        const fallbackPick = selectBestPlayableSource(
          sourcesRef.current.length > 0 ? sourcesRef.current : pool,
          failedSourceIdsRef.current,
          session.preferredSourceId,
          doneFlag,
          failedUrlsRef.current
        );
        if (fallbackPick) {
          setActiveSource(prepareWithResume(fallbackPick));
        } else if (doneFlag) {
          setIsBuffering(false);
          setStreamError('No playable stream servers were found for this title.');
        }
      };

      const currentActive = activeSourceRef.current;
      const bestNow = selectBestPlayableSource(
        allowedSources,
        failedSourceIdsRef.current,
        session.preferredSourceId,
        isDone,
        failedUrlsRef.current
      );

      if (!currentActive || (isBengaliSession && currentActive.format === 'youtube')) {
        const directUnprobedCount = allowedSources.filter(
          (s) =>
            !failedSourceIdsRef.current.has(s.id) &&
            s.format !== 'youtube' &&
            s.format !== 'embed' &&
            !s.url.includes('/api/torrent/stream') &&
            !probedHealthMapRef.current.has(getCanonicalStreamTargetUrl(s.url) || s.url)
        ).length;
        const shouldParallelRace =
          !session.preferredSourceId && !isLive && directUnprobedCount >= 2;
        if (shouldParallelRace) {
          if (!parallelProbeInFlightRef.current) {
            setIsBuffering(true);
            void runParallelStartupRace(allowedSources, isDone);
          }
        } else if (bestNow) {
          if (!parallelProbeInFlightRef.current) {
            setActiveSource(prepareWithResume(bestNow));
          }
        } else if (isDone) {
          if (isBengaliSession) {
            setActiveSource(null);
          }
          setIsBuffering(false);
          setStreamError(
            isBengaliSession
              ? 'No Bengali serial stream provider is available (YouTube playback disabled).'
              : 'No playable stream servers were found for this title.'
          );
        }
      } else if (
        !userSelectedSourceRef.current &&
        !hasPlayedFramesRef.current &&
        !qualityBaseSourceRef.current &&
        !pendingQualityFallbackRef.current &&
        bestNow &&
        bestNow.id !== currentActive.id
      ) {
        const curIsP2POrEmbed =
          currentActive.url.includes('/api/torrent/stream') ||
          currentActive.format === 'embed' ||
          currentActive.format === 'youtube';
        const bestIsDirect =
          !bestNow.url.includes('/api/torrent/stream') &&
          bestNow.format !== 'embed' &&
          bestNow.format !== 'youtube';

        // Only swap if current source is a slow P2P/embed placeholder and a true direct HTTP/HLS stream has arrived.
        // Never abort an in-flight connecting direct stream just because a subsequent scraper finishes milliseconds later.
        if (curIsP2POrEmbed && bestIsDirect) {
          setActiveSource(prepareWithResume(bestNow));
        }
      }
    };

    if (session.initialSources && session.initialSources.length > 0) {
      applySnapshot(session.initialSources, session.initialSubtitles || [], false);
    }

    const unsubscribe = streamProviderService.subscribeAndResolveStreams(
      {
        tmdbId: session.mediaId,
        imdbId: session.imdbId,
        dejavuId: session.dejavuId,
        archiveIdentifier: session.archiveIdentifier,
        mediaType: session.mediaType === 'tv' ? 'tv' : 'movie',
        title: session.title,
        genreIds: session.genreIds,
        originalLanguage: session.originalLanguage,
        releaseYear: session.releaseYear,
        seasonNumber: session.seasonNumber,
        episodeNumber: session.episodeNumber,
        bengaliSerialSlug: session.bengaliSerialSlug,
        preferredVideoId: session.preferredVideoId,
        runtimeMinutes: session.runtimeMinutes,
      },
      (result, isDone) => {
        applySnapshot(result.sources, result.subtitles, isDone);
      }
    );

    return () => {
      active = false;
      unsubscribe();
    };
  }, [session, isLive, isBengaliSession]);

  const getAbsolutePlaybackPosition = useCallback((): number => {
    const rawTime = videoRef.current?.currentTime || 0;
    const absCur = seekOffsetSecondsRef.current + rawTime;
    const pendingUser = pendingUserSeekRef.current;
    if (
      pendingUser &&
      Date.now() - pendingUser.startedAt < 4500 &&
      (videoRef.current?.seeking || Math.abs(absCur - pendingUser.target) > 4)
    ) {
      return pendingUser.target;
    }
    if (
      pendingResumeTargetRef.current > 3 &&
      seekOffsetSecondsRef.current === 0 &&
      rawTime < 3
    ) {
      return Math.max(resumePositionRef.current, pendingResumeTargetRef.current);
    }
    return Math.max(absCur, resumePositionRef.current);
  }, []);

  const prepareSourceWithResume = useCallback(
    (src: StreamSource, explicitSeconds?: number): StreamSource => {
      if (isLive || src.format === 'youtube' || src.format === 'embed') {
        seekOffsetSecondsRef.current = 0;
        pendingResumeTargetRef.current = 0;
        return src;
      }
      const target = Math.floor(
        explicitSeconds !== undefined ? explicitSeconds : getAbsolutePlaybackPosition()
      );
      if (target <= 3) {
        seekOffsetSecondsRef.current = 0;
        pendingResumeTargetRef.current = 0;
        return isServerRemuxUrl(src.url)
          ? { ...src, url: stripSeekParam(src.url) }
          : src;
      }
      resumePositionRef.current = target;
      if (isServerRemuxUrl(src.url)) {
        seekOffsetSecondsRef.current = target;
        pendingResumeTargetRef.current = 0;
        resumeSeekAttemptsRef.current = 0;
        return {
          ...src,
          url: buildUrlWithSeekParam(src.url, target),
        };
      }
      seekOffsetSecondsRef.current = 0;
      pendingResumeTargetRef.current = target;
      resumeSeekAttemptsRef.current = 0;
      return src;
    },
    [isLive, getAbsolutePlaybackPosition]
  );

  const tryApplyResumeSeek = useCallback(
    (video: HTMLVideoElement | null): boolean => {
      if (!video || isLive) return false;
      if (seekOffsetSecondsRef.current > 0) {
        pendingResumeTargetRef.current = 0;
        return false;
      }
      const target = pendingResumeTargetRef.current;
      if (!Number.isFinite(target) || target <= 3) return false;
      if (video.readyState < 1) return false;

      if (Number.isFinite(video.duration) && video.duration >= 10 && target >= video.duration - 2) {
        pendingResumeTargetRef.current = 0;
        return false;
      }

      const cur = video.currentTime || 0;
      if (Math.abs(cur - target) <= 4) {
        pendingResumeTargetRef.current = 0;
        resumeSeekAttemptsRef.current = 0;
        return false;
      }

      const now = performance.now();
      if (now - lastResumeAttemptAtRef.current < 300) {
        return false;
      }
      if (resumeSeekAttemptsRef.current >= 30) {
        if (video.seeking || video.readyState < 2) {
          return false;
        }
        pendingResumeTargetRef.current = 0;
        return false;
      }

      lastResumeAttemptAtRef.current = now;
      resumeSeekAttemptsRef.current += 1;
      try {
        video.currentTime = target;
        setCurrentTime(target);
        return true;
      } catch {
        return false;
      }
    },
    [isLive]
  );

  const captureWorkingProviderAndMoment = useCallback(
    (src: StreamSource | null, timeVal: number, durVal: number) => {
      if (isLive || !src?.url) return;
      if (src.format === 'youtube' || src.format === 'embed') return;
      if (failedSourceIdsRef.current.has(src.id)) return;
      const safeDuration =
        Number.isFinite(durVal) && durVal > 5
          ? durVal
          : knownRuntimeRef.current > 5
          ? knownRuntimeRef.current
          : 0;
      const cleanSrc: StreamSource = isServerRemuxUrl(src.url)
        ? { ...src, url: stripSeekParam(src.url) }
        : src;
      const key = getWatchProgressKeyForSession(session);
      storageService.saveCapturedProvider(key, cleanSrc, timeVal, safeDuration);
      void resumeMomentCache.prefetchResumeMoment(cleanSrc, timeVal, safeDuration);
    },
    [isLive, session]
  );

  // Persist watch progress helper (never drops progress when stream duration isn't reported yet)
  const persistProgress = useCallback(
    (timeVal: number, durVal: number) => {
      if (isLive || timeVal < 3) return;
      const safeDuration =
        Number.isFinite(durVal) && durVal > 5
          ? durVal
          : knownRuntimeRef.current > 5
          ? knownRuntimeRef.current
          : Math.max(timeVal + 300, 600);
      const key = getWatchProgressKeyForSession(session);

      saveWatchProgress({
        key,
        mediaId: session.mediaId,
        mediaType: session.mediaType === 'tv' ? 'tv' : 'movie',
        title: session.title,
        posterPath: session.posterPath || null,
        backdropPath: session.backdropPath || null,
        fallbackPoster: session.fallbackPoster,
        fallbackBackdrop: session.fallbackBackdrop,
        seasonNumber: session.seasonNumber,
        episodeNumber: session.episodeNumber,
        episodeTitle: session.episodeTitle,
        currentTime: timeVal,
        duration: safeDuration,
        updatedAt: Date.now(),
      });

      const curSrc = activeSourceRef.current;
      if (curSrc && hasPlayedFramesRef.current) {
        captureWorkingProviderAndMoment(curSrc, timeVal, safeDuration);
      }
    },
    [isLive, session, saveWatchProgress, captureWorkingProviderAndMoment]
  );

  const safePlay = useCallback(
    async (video: HTMLVideoElement) => {
      try {
        tryApplyResumeSeek(video);
        const promise = video.play();
        playPromiseRef.current = promise;
        await promise;
        tryApplyResumeSeek(video);
        setIsPlaying(true);
        setIsBuffering(false);
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') {
          return;
        }
        if (err instanceof DOMException && (err.name === 'NotAllowedError' || err.name === 'NotSupportedError')) {
          try {
            video.muted = true;
            isMutedRef.current = true;
            setIsMuted(true);
            setShowUnmutePrompt(true);
            tryApplyResumeSeek(video);
            const mutedPromise = video.play();
            playPromiseRef.current = mutedPromise;
            await mutedPromise;
            tryApplyResumeSeek(video);
            setIsPlaying(true);
            setIsBuffering(false);
            return;
          } catch {
            // Fall through if even muted playback is disallowed
          }
        }
        setIsPlaying(false);
        setIsBuffering(false);
      } finally {
        playPromiseRef.current = null;
      }
    },
    [tryApplyResumeSeek]
  );

  const safePause = useCallback(
    async (video: HTMLVideoElement) => {
      if (playPromiseRef.current) {
        try {
          await playPromiseRef.current;
        } catch {
          // Ignore aborted in-flight play request
        }
      }
      video.pause();
      setIsPlaying(false);
      const cur = getAbsolutePlaybackPosition();
      const dur = effectiveDuration > 0 ? effectiveDuration : video.duration;
      if (cur > 3) resumePositionRef.current = cur;
      persistProgress(cur, dur);
    },
    [effectiveDuration, persistProgress, getAbsolutePlaybackPosition]
  );

  const isActiveP2PTorrent = Boolean(
    activeSource &&
      activeSource.format !== 'youtube' &&
      activeSource.format !== 'embed' &&
      activeSource.url.includes('/api/torrent/stream') &&
      !activeSource.url.includes('p2p=0')
  );

  const tryAutoRemuxUpgrade = useCallback(
    (source: StreamSource | null): boolean => {
      if (!source || isLive) return false;
      if (
        source.format === 'youtube' ||
        source.format === 'embed' ||
        source.format === 'hls' ||
        source.format === 'dash'
      ) {
        return false;
      }
      if (isServerRemuxUrl(source.url) || autoRemuxAttemptedIdsRef.current.has(source.id)) {
        return false;
      }
      const resumeAt = Math.floor(getAbsolutePlaybackPosition());
      let upgradedUrl = '';
      if (source.url.includes('/api/torrent/stream') || source.url.includes('/api/stream-proxy')) {
        const sep = source.url.includes('?') ? '&' : '?';
        upgradedUrl = `${source.url}${sep}remux=1`;
      } else if (source.url.startsWith('http://') || source.url.startsWith('https://')) {
        upgradedUrl = `/api/stream-proxy?url=${encodeURIComponent(source.url)}&remux=1`;
      } else {
        return false;
      }

      if (resumeAt > 3) {
        upgradedUrl = buildUrlWithSeekParam(upgradedUrl, resumeAt);
        resumePositionRef.current = resumeAt;
        seekOffsetSecondsRef.current = resumeAt;
        pendingResumeTargetRef.current = 0;
      }

      autoRemuxAttemptedIdsRef.current.add(source.id);
      if (upgradedUrl.includes('/api/torrent/stream')) {
        p2pBypassForSourceRef.current = source.id;
      }
      const upgradedSource: StreamSource = {
        ...source,
        url: upgradedUrl,
        format: 'mp4',
      };
      setSources((prev) => prev.map((s) => (s.id === source.id ? upgradedSource : s)));
      setActiveSource(upgradedSource);
      return true;
    },
    [isLive, getAbsolutePlaybackPosition]
  );

  const showPlayerToast = useCallback((message: string, durationMs = 3200) => {
    if (playerToastTimerRef.current !== null) {
      window.clearTimeout(playerToastTimerRef.current);
    }
    setLiveSwitchToast(message);
    playerToastTimerRef.current = window.setTimeout(() => {
      setLiveSwitchToast(null);
      playerToastTimerRef.current = null;
    }, durationMs);
  }, []);

  const handleSwitchLiveEvent = useCallback(
    (ev: SportsEvent) => {
      if (!isLive) return;
      if (!ev.channels || ev.channels.length === 0) {
        showPlayerToast('Streams open near kick-off', 2400);
        return;
      }
      const primary = ev.channels[0];
      const toLiveCh = (c: SportsEvent['channels'][number]): LiveChannel => ({
        id: `${ev.id}-${c.id}`,
        name: c.name,
        group: ev.matchType || 'Sports',
        logo: c.logo || ev.team1.flagUrl || ev.team2.flagUrl,
        streamUrl: c.streamUrl,
        playlistId: 'sports-events',
        playlistName: sanitizeSourceDisplayName(c.playlistName, ev.leagueName),
        isLive: true,
        country: c.country,
        headers: c.headers,
        needsRemux: c.needsRemux,
        streamFormat: c.streamFormat,
        drm: c.drm,
        stremioMeta: c.stremioMeta,
      });
      const isSingleEntity =
        ev.team1.name.trim().toLowerCase() === ev.team2.name.trim().toLowerCase();
      failedLiveUrlsRef.current.clear();
      liveRecoveryAttemptMapRef.current.clear();
      setActiveLiveFeedIdx(0);
      setStreamError(null);
      startPlayback({
        mediaId:
          ev.matchId ||
          Math.abs(ev.id.split('').reduce((acc, ch) => acc + ch.charCodeAt(0), 0)),
        mediaType: 'live',
        title: isSingleEntity
          ? ev.team1.name
          : `${ev.team1.shortName || ev.team1.name} vs ${ev.team2.shortName || ev.team2.name}`,
        subtitle: `${ev.leagueName}${ev.matchDesc ? ` · ${ev.matchDesc}` : ''}`,
        liveEvent: ev,
        liveEventsFeed: liveEventsFeed.length > 0 ? liveEventsFeed : session.liveEventsFeed,
        liveChannel: toLiveCh(primary),
        fallbackFeeds: ev.channels.slice(1).map(toLiveCh),
      });
    },
    [isLive, liveEventsFeed, session.liveEventsFeed, startPlayback, showPlayerToast, setActiveLiveFeedIdx]
  );

  const handlePlaybackFailure = useCallback(
    (source: StreamSource | null, errorMsg: string) => {
      if (isLive && session.liveChannel) {
        const currentCh = liveFeedsList[activeLiveFeedIdx] || session.liveChannel;
        const attempt = liveRecoveryAttemptMapRef.current.get(currentCh.streamUrl) || {
          mode: 'proxy' as const,
        };
        const isLikelyDash = isLikelyDashChannel(currentCh);
        const isLikelyHls =
          !isLikelyDash &&
          /\.m3u8(\b|$)|\/(load-playlist|playlist|manifest)(\b|\/|\?|$)/i.test(currentCh.streamUrl);
        const isLikelyRawStream =
          !isLikelyDash &&
          (Boolean(currentCh.needsRemux) ||
            /\.(ts|mpegts|mkv|avi|flv|wmv)(\?|$)/i.test(currentCh.streamUrl));
        const untouchedBackupIdx =
          liveFeedsList.length > 1
            ? liveFeedsList.findIndex(
                (feed, idx) => idx !== activeLiveFeedIdx && !failedLiveUrlsRef.current.has(feed.streamUrl)
              )
            : -1;

        // If stream was already playing smoothly and hit a mid-stream drop, reconnect in-place at live edge once before changing feeds
        if (hasPlayedFramesRef.current && !attempt.triedInPlaceReload) {
          liveRecoveryAttemptMapRef.current.set(currentCh.streamUrl, {
            ...attempt,
            triedInPlaceReload: true,
          });
          inPlaceStallRecoveredRef.current = false;
          showPlayerToast('Reconnecting live stream...', 2000);
          setStreamError(null);
          setIsBuffering(true);
          setReloadTick((t) => t + 1);
          return;
        }

        const isHardAccessOrDrmErr =
          /geo-?restrict|401|403|451|widevine|playready|hardware drm|license validation|drm decryption/i.test(
            errorMsg
          );
        const isManifestParseFailure = !isHardAccessOrDrmErr && /manifest|parsing|non-hls/i.test(errorMsg);
        // If raw or extensionless non-HLS/non-DASH stream failed manifest parsing or needs remux, try live transcode before switching/failing
        if (
          !isHardAccessOrDrmErr &&
          !isLikelyHls &&
          !isLikelyDash &&
          (isLikelyRawStream || isManifestParseFailure) &&
          !attempt.triedRemux &&
          !isServerRemuxUrl(source?.url)
        ) {
          liveRecoveryAttemptMapRef.current.set(currentCh.streamUrl, {
            ...attempt,
            mode: 'remux',
            triedRemux: true,
          });
          showPlayerToast('Switching stream to live transcode mode...', 2200);
          setStreamError(null);
          setIsBuffering(true);
          setLiveFeedModeTick((t) => t + 1);
          return;
        }

        // Switch immediately to an untouched backup feed if current feed cannot start or hit geo/DRM block
        if (untouchedBackupIdx >= 0) {
          failedLiveUrlsRef.current.add(currentCh.streamUrl);
          hasPlayedFramesRef.current = false;
          inPlaceStallRecoveredRef.current = false;
          lastTimeAdvancementMsRef.current = Date.now();
          lastKnownVideoCurTimeRef.current = -1;
          showPlayerToast(
            `Feed ${activeLiveFeedIdx + 1} unavailable · Switching to backup feed ${untouchedBackupIdx + 1}...`,
            2400
          );
          setActiveLiveFeedIdx(untouchedBackupIdx);
          return;
        }

        const isUnconfiguredHardwareDrm =
          isHardAccessOrDrmErr ||
          (isLikelyDash &&
            !currentCh.drm?.clearKeys &&
            !currentCh.drm?.licenseUrl &&
            /widevine|playready|hardware drm|cenc/i.test(`${errorMsg} ${currentCh.streamUrl}`));

        if (
          !isUnconfiguredHardwareDrm &&
          !attempt.triedDirect &&
          currentCh.streamUrl.startsWith('https://') &&
          (!currentCh.headers || Object.keys(currentCh.headers).length === 0)
        ) {
          liveRecoveryAttemptMapRef.current.set(currentCh.streamUrl, {
            ...attempt,
            mode: 'direct',
            triedDirect: true,
          });
          showPlayerToast('Trying direct broadcast connection...', 2200);
          setStreamError(null);
          setIsBuffering(true);
          setLiveFeedModeTick((t) => t + 1);
          return;
        }

        // Never spawn FFmpeg transcode for .m3u8 HLS playlists, .mpd MPEG-DASH feeds, or geo/DRM errors
        if (
          !isUnconfiguredHardwareDrm &&
          !isLikelyHls &&
          !isLikelyDash &&
          !attempt.triedRemux &&
          !isServerRemuxUrl(source?.url)
        ) {
          liveRecoveryAttemptMapRef.current.set(currentCh.streamUrl, {
            ...attempt,
            mode: 'remux',
            triedRemux: true,
          });
          showPlayerToast('Switching stream to live transcode mode...', 2200);
          setStreamError(null);
          setIsBuffering(true);
          setLiveFeedModeTick((t) => t + 1);
          return;
        }

        markChannelHealth(currentCh.id, false);
        failedLiveUrlsRef.current.add(currentCh.streamUrl);
      }
      if (source && !isLive) {
        const curPos = getAbsolutePlaybackPosition();
        if (curPos > 3) {
          resumePositionRef.current = curPos;
        }

        // If a user-requested quality transcode failed, revert cleanly to original quality on the SAME server
        if (
          pendingQualityFallbackRef.current &&
          pendingQualityFallbackRef.current.sourceId === source.id
        ) {
          const failedQual = pendingQualityFallbackRef.current.qualId;
          pendingQualityFallbackRef.current = null;
          const base = qualityBaseSourceRef.current;
          qualityBaseSourceRef.current = null;
          setSelectedQualityOption('auto');
          const restoredSource: StreamSource =
            base && base.id === source.id
              ? {
                  ...source,
                  url: base.url,
                  format: base.format,
                  quality: base.quality,
                }
              : {
                  ...source,
                  url: source.url
                    .replace(/([?&])quality=[^&]*/g, '$1')
                    .replace(/\?&/, '?')
                    .replace(/[?&]$/, ''),
                };
          if (restoredSource.url.includes('/api/torrent/stream')) {
            p2pBypassForSourceRef.current = restoredSource.id;
          }
          setStreamError(null);
          setIsBuffering(true);
          setActiveSource(prepareSourceWithResume(restoredSource, curPos));
          showPlayerToast(`${failedQual.toUpperCase()} unavailable · Playing original quality`);
          return;
        }

        // IN-PLACE RECOVERY FOR MOVIE PLAYBACK:
        // If stream was already playing smoothly and encounters a transient drop/stall, reconnect the SAME provider in-place first!
        const existingInPlaceAttempts = movieInPlaceRecoveryMapRef.current.get(source.id) || 0;
        if (hasPlayedFramesRef.current && existingInPlaceAttempts < 2 && curPos > 3) {
          movieInPlaceRecoveryMapRef.current.set(source.id, existingInPlaceAttempts + 1);
          setIsBuffering(true);
          setStreamError(null);
          showPlayerToast('Connection blip · Reconnecting current stream...', 2200);
          if (isServerRemuxUrl(source.url)) {
            setActiveSource(prepareSourceWithResume(source, curPos));
          } else {
            pendingResumeTargetRef.current = curPos;
            resumeSeekAttemptsRef.current = 0;
            setReloadTick((t) => t + 1);
          }
          return;
        }

        if (
          !hasPlayedFramesRef.current &&
          capturedProviderUsedRef.current &&
          capturedSourceUrlRef.current &&
          stripSeekParam(capturedSourceUrlRef.current) === stripSeekParam(source.url)
        ) {
          storageService.removeCapturedProvider(getWatchProgressKeyForSession(session));
          capturedProviderUsedRef.current = false;
          capturedSourceUrlRef.current = '';
        }

        failedSourceIdsRef.current.add(source.id);
        const failedCanonical = getCanonicalStreamTargetUrl(source.url);
        if (failedCanonical) {
          failedUrlsRef.current.add(failedCanonical);
        }
        const pool = sourcesRef.current.filter((s) => s.format !== 'youtube');
        const maxAttempts = Math.min(24, Math.max(1, pool.length));
        if (failedSourceIdsRef.current.size < maxAttempts && pool.length > 0) {
          const untriedDirect = pool.filter((s) => {
            if (failedSourceIdsRef.current.has(s.id) || s.id === source.id) return false;
            if (s.format === 'youtube' || s.format === 'embed') return false;
            if (s.url.includes('/api/torrent/stream')) return false;
            const c = getCanonicalStreamTargetUrl(s.url);
            return !c || !failedUrlsRef.current.has(c);
          });
          const unprobedUntried = untriedDirect.filter(
            (s) => !probedHealthMapRef.current.has(getCanonicalStreamTargetUrl(s.url) || s.url)
          );
          const pickNextFallback = (): StreamSource | null => {
            const activeLang =
              source.audioLanguage && source.audioLanguage !== 'Original'
                ? source.audioLanguage
                : userLockedLanguageRef.current
                ? source.audioLanguage
                : session.originalLanguage === 'hi'
                ? 'Hindi'
                : source.audioLanguage || undefined;
            const sameLangFallback = activeLang
              ? selectMostCompatibleSource(pool, failedSourceIdsRef.current, activeLang, true, failedUrlsRef.current) ||
                selectMostCompatibleSource(pool, failedSourceIdsRef.current, activeLang, false, failedUrlsRef.current)
              : null;
            return (
              sameLangFallback ||
              (!userLockedLanguageRef.current
                ? selectMostCompatibleSource(pool, failedSourceIdsRef.current, undefined, true, failedUrlsRef.current) ||
                  selectMostCompatibleSource(pool, failedSourceIdsRef.current, undefined, false, failedUrlsRef.current) ||
                  pool.find((s) => {
                    if (failedSourceIdsRef.current.has(s.id) || s.id === source.id) return false;
                    const c = getCanonicalStreamTargetUrl(s.url);
                    return !c || !failedUrlsRef.current.has(c);
                  }) ||
                  null
                : null)
            );
          };
          const switchToSource = (targetSrc: StreamSource) => {
            const wasPlaying = hasPlayedFramesRef.current;
            qualityBaseSourceRef.current = null;
            pendingQualityFallbackRef.current = null;
            hasPlayedFramesRef.current = false;
            movieErrorRecoveryCountRef.current = 0;
            prematureReconnectCountRef.current = 0;
            inPlaceStallRecoveredRef.current = false;
            setSelectedQualityOption('auto');
            setIsBuffering(true);
            showPlayerToast(
              wasPlaying
                ? 'Provider disconnected · Switching to alternative server...'
                : 'Connecting to fastest working server...',
              2200
            );
            setActiveSource(prepareSourceWithResume(targetSrc, curPos));
          };

          // Parallel-probe untried mirrors on failover so dead servers are skipped in bulk instead of one by one
          if (unprobedUntried.length >= 2 && !parallelProbeInFlightRef.current) {
            const myProbeGen = probeSessionGenRef.current;
            const batch = unprobedUntried.slice(0, 8);
            parallelProbeInFlightRef.current = true;
            setIsBuffering(true);
            setStreamError(null);
            showPlayerToast('Finding fastest live server...', 1800);
            void (async () => {
              let winner: StreamSource | null = null;
              try {
                const resp = await fetch(resolveApiUrl('/api/stream-probe'), {
                  method: 'POST',
                  headers: { 'Content-Type': 'application/json' },
                  body: JSON.stringify({
                    candidates: batch.map((s) => ({
                      id: s.id,
                      url: s.url,
                      headers: s.headers,
                      format: s.format,
                    })),
                    timeoutMs: 1200,
                    earlyExitMs: 120,
                    isMovie: session.mediaType === 'movie',
                  }),
                });
                if (resp.ok) {
                  const data = (await resp.json()) as {
                    results?: Array<{
                      id: string;
                      reachable: boolean;
                      latencyMs: number;
                      detectedFormat?: 'hls' | 'dash' | 'mp4';
                      reason?: string;
                    }>;
                  };
                  const byId = new Map<string, StreamSource>();
                  batch.forEach((s) => byId.set(s.id, s));
                  const deadReasons = new Set([
                    'html-or-json',
                    'too-small-trailer',
                    'http-404',
                    'http-410',
                    'http-451',
                    'http-401',
                    'http-403',
                    'blocked-host',
                    'network-error',
                  ]);
                  for (const r of data.results || []) {
                    const src = byId.get(r.id);
                    if (!src) continue;
                    const canon = getCanonicalStreamTargetUrl(src.url) || src.url;
                    probedHealthMapRef.current.set(canon, {
                      reachable: r.reachable,
                      latencyMs: r.latencyMs,
                      detectedFormat: r.detectedFormat,
                      reason: r.reason,
                    });
                    if (!r.reachable && r.reason && deadReasons.has(r.reason)) {
                      failedSourceIdsRef.current.add(src.id);
                      if (canon) failedUrlsRef.current.add(canon);
                    }
                  }
                  const alive = (data.results || [])
                    .filter((r) => r.reachable && byId.has(r.id))
                    .sort((a, b) => a.latencyMs - b.latencyMs);
                  if (alive.length > 0) {
                    const base = byId.get(alive[0].id)!;
                    winner =
                      alive[0].detectedFormat && base.format !== alive[0].detectedFormat
                        ? { ...base, format: alive[0].detectedFormat }
                        : base;
                  }
                }
              } catch {
                // Fall back to regular picker
              } finally {
                if (myProbeGen === probeSessionGenRef.current) {
                  parallelProbeInFlightRef.current = false;
                }
              }
              if (myProbeGen !== probeSessionGenRef.current) return;
              const nextSrc = winner || pickNextFallback();
              if (nextSrc && nextSrc.id !== source.id) {
                switchToSource(nextSrc);
              } else {
                setStreamError(errorMsg);
                setIsBuffering(false);
              }
            })();
            return;
          }

          const anyLangFallback = pickNextFallback();
          if (anyLangFallback && anyLangFallback.id !== source.id) {
            switchToSource(anyLangFallback);
            return;
          }
        }
      }
      const terminalErrorMsg =
        isLive &&
        /switching to (?:another channel|an open feed)\.\.\./i.test(errorMsg)
          ? 'No reachable broadcast feed is currently available for this channel. Click Retry or Next Channel.'
          : errorMsg;
      setStreamError(
        isBengaliSession
          ? 'No Bengali serial stream provider is available (YouTube playback disabled).'
          : terminalErrorMsg
      );
      setIsBuffering(false);
    },
    [
      isLive,
      isBengaliSession,
      session,
      liveFeedsList,
      activeLiveFeedIdx,
      markChannelHealth,
      getAbsolutePlaybackPosition,
      prepareSourceWithResume,
      showPlayerToast,
    ]
  );

  // Re-verify already-loaded duration when async TMDB runtime finishes resolving
  useEffect(() => {
    const video = videoRef.current;
    const curSrc = activeSourceRef.current;
    if (
      isLive ||
      !video ||
      !curSrc ||
      isServerRemuxUrl(curSrc.url) ||
      curSrc.format === 'youtube' ||
      curSrc.format === 'embed'
    ) {
      return;
    }
    const rawDurSec = video.duration;
    const expectedSec = expectedTmdbRuntimeRef.current;
    if (!Number.isFinite(rawDurSec) || rawDurSec < 90 || expectedSec <= 0) return;
    if (!isStreamDurationMismatch(rawDurSec, expectedSec)) return;

    const mins = Math.round(rawDurSec / 60);
    const hasOtherMirror = sourcesRef.current.some(
      (s) => s.id !== curSrc.id && !failedSourceIdsRef.current.has(s.id)
    );
    if (hasOtherMirror) {
      handlePlaybackFailure(
        curSrc,
        `Skipped wrong duration video (${mins}m). Switching server...`
      );
    } else {
      try {
        video.pause();
      } catch {
        // Ignore pause error
      }
      setIsBuffering(false);
      setStreamError(
        `Returned video is ${mins} min (expected ~${Math.round(expectedSec / 60)} min). No matching mirror available yet.`
      );
    }
  }, [tmdbRuntimeSeconds, activeSource?.id, isLive, isStreamDurationMismatch, handlePlaybackFailure]);

  // P2P Torrent preparation + sequential pre-buffering status polling before attaching <video>
  useEffect(() => {
    if (!activeSource || !isActiveP2PTorrent) {
      setP2pStatus(null);
      setP2pAttachUrl(null);
      return;
    }

    let parsedUrl: URL;
    try {
      parsedUrl = new URL(activeSource.url, window.location.origin);
    } catch {
      setP2pAttachUrl(activeSource.url);
      return;
    }

    const infoHash = (parsedUrl.searchParams.get('infoHash') || '').toLowerCase();
    const fileIdx = parsedUrl.searchParams.get('fileIdx');
    const season = parsedUrl.searchParams.get('season');
    const episode = parsedUrl.searchParams.get('episode');
    const tr = parsedUrl.searchParams.get('tr');
    const prebufferMb = Number(parsedUrl.searchParams.get('prebufferMb') || 2);

    if (!infoHash) {
      setP2pAttachUrl(activeSource.url);
      return;
    }

    if (
      p2pBypassForSourceRef.current === activeSource.id ||
      readyTorrentHashesRef.current.has(infoHash)
    ) {
      setP2pAttachUrl(activeSource.url);
      return;
    }

    let cancelled = false;
    setP2pAttachUrl(null);
    setStreamError(null);
    setIsBuffering(true);

    const baseParams = new URLSearchParams({
      infoHash,
      p2p: '1',
      prebufferMb: String(prebufferMb),
    });
    if (fileIdx !== null && fileIdx !== '') baseParams.set('fileIdx', fileIdx);
    if (season) baseParams.set('season', season);
    if (episode) baseParams.set('episode', episode);

    const prepareParams = new URLSearchParams(baseParams);
    if (tr) prepareParams.set('tr', tr);

    setP2pStatus({
      ready: false,
      infoHash,
      peers: 0,
      seeders: 0,
      speedKbps: 0,
      prebufferMb,
      prebufferedBytes: 0,
      targetBytes: Math.max(2, Math.min(30, prebufferMb)) * 1024 * 1024,
      minReadyBytes: 256 * 1024,
      headReady: false,
      tailReady: false,
      progressPct: 0,
      launchProgressPct: 0,
      readyToPlay: false,
    });

    const controller = new AbortController();
    const startTimeMs = Date.now();
    let pollTimer: number | null = null;
    let initialPollTimer: number | null = null;
    let maxWaitTimer: number | null = null;
    let pollInFlight = false;

    const stopTimers = () => {
      if (initialPollTimer !== null) {
        window.clearTimeout(initialPollTimer);
        initialPollTimer = null;
      }
      if (pollTimer !== null) {
        window.clearInterval(pollTimer);
        pollTimer = null;
      }
      if (maxWaitTimer !== null) {
        window.clearTimeout(maxWaitTimer);
        maxWaitTimer = null;
      }
    };

    const pollStatus = async () => {
      if (cancelled || pollInFlight) return;
      pollInFlight = true;
      try {
        const res = await fetch(`/api/torrent/status?${baseParams.toString()}`, {
          signal: controller.signal,
        });
        if (!res.ok) return;
        const data = (await res.json()) as P2PPrebufferStatus;
        if (cancelled) return;
        setP2pStatus(data);
        const elapsedMs = Date.now() - startTimeMs;
        const hasDirectMirrors = sourcesRef.current.some(
          (s) => !s.url.includes('/api/torrent/stream') && !failedSourceIdsRef.current.has(s.id)
        );
        if (
          data.readyToPlay ||
          (data.headReady && (data.tailReady !== false || elapsedMs >= 3000)) ||
          (data.ready && data.prebufferedBytes >= 128 * 1024 && (data.peers > 0 || elapsedMs >= 2500))
        ) {
          readyTorrentHashesRef.current.add(infoHash);
          stopTimers();
          setP2pAttachUrl(activeSource.url);
          return;
        }
        // Fail fast after tracker discovery window if swarm has zero reachable peers and direct mirrors exist
        if (elapsedMs >= 9000 && !data.ready && data.peers === 0 && hasDirectMirrors) {
          stopTimers();
          controller.abort();
          handlePlaybackFailure(
            activeSource,
            'No P2P peers found. Switching to instant direct server.'
          );
        }
      } catch {
        // Ignore transient status poll aborts
      } finally {
        pollInFlight = false;
      }
    };

    initialPollTimer = window.setTimeout(() => {
      void pollStatus();
    }, 50);

    pollTimer = window.setInterval(() => {
      void pollStatus();
    }, 120);

    maxWaitTimer = window.setTimeout(() => {
      if (cancelled) return;
      stopTimers();
      controller.abort();
      handlePlaybackFailure(
        activeSource,
        'P2P torrent swarm has too few peers or timed out while pre-buffering. Click Play Now or switch to a direct server.'
      );
    }, 32000);

    const runPrepare = async () => {
      try {
        const prepareTimer = window.setTimeout(() => controller.abort(), 32000);
        const res = await fetch(`/api/torrent/prepare?${prepareParams.toString()}`, {
          method: 'POST',
          signal: controller.signal,
        });
        window.clearTimeout(prepareTimer);
        if (cancelled) return;
        if (!res.ok) {
          stopTimers();
          const errPayload = (await res.json().catch(() => ({}))) as { error?: string };
          handlePlaybackFailure(
            activeSource,
            errPayload.error || 'Unable to connect to torrent peers for this source.'
          );
          return;
        }
        const data = (await res.json()) as P2PPrebufferStatus;
        if (cancelled) return;
        setP2pStatus(data);
        const elapsedMs = Date.now() - startTimeMs;
        if (
          data.readyToPlay ||
          (data.headReady && (data.tailReady !== false || elapsedMs >= 3000)) ||
          (data.ready && (data.prebufferedBytes >= 128 * 1024 || elapsedMs >= 1500))
        ) {
          readyTorrentHashesRef.current.add(infoHash);
          stopTimers();
          setP2pAttachUrl(activeSource.url);
        }
      } catch (err) {
        if (cancelled || (err instanceof DOMException && err.name === 'AbortError')) return;
        stopTimers();
        handlePlaybackFailure(
          activeSource,
          'P2P torrent swarm connection failed. Click Continue to try the next server.'
        );
      }
    };

    void runPrepare();

    return () => {
      cancelled = true;
      stopTimers();
      controller.abort();
    };
  }, [activeSource, isActiveP2PTorrent, reloadTick, p2pBypassTick, handlePlaybackFailure]);

  // Attach HLS.js or direct MP4 source when activeSource (and P2P pre-buffer if needed) is ready
  useEffect(() => {
    const video = videoRef.current;
    if (!video || !activeSource) return;

    // Clear adaptive tracks from the previous source so the quality menu never
    // displays stale HLS/DASH resolutions after switching servers.
    setHlsLevels([]);
    setSelectedHlsLevel(-1);
    setHlsAudioTracks([]);
    setSelectedAudioTrack(0);

    if (activeSource.format === 'youtube' || activeSource.format === 'embed') {
      setIsBuffering(false);
      setIsPlaying(true);
      return;
    }

    if (isActiveP2PTorrent && p2pAttachUrl !== activeSource.url) {
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
      if (dashRef.current) {
        try {
          dashRef.current.reset();
        } catch {}
        dashRef.current = null;
      }
      hlsActiveRef.current = false;
      dashActiveRef.current = false;
      video.pause();
      video.removeAttribute('src');
      video.load();
      return;
    }

    let cancelled = false;
    const myGen = ++mountGenRef.current;
    let startupStallTimer: number | null = null;
    setStreamError(null);
    // Show buffering indicator for P2P pre-buffering or Live TV startup until first video frame arrives
    setIsBuffering(isActiveP2PTorrent || (isLive && !hasPlayedFramesRef.current));
    setHlsLevels([]);
    setSelectedHlsLevel(-1);
    setHlsAudioTracks([]);
    setSelectedAudioTrack(0);

    if (hlsRef.current) {
      hlsRef.current.destroy();
      hlsRef.current = null;
    }
    if (dashRef.current) {
      try {
        dashRef.current.reset();
      } catch {}
      dashRef.current = null;
    }
    hlsActiveRef.current = false;
    dashActiveRef.current = false;

    let parsedSs = 0;
    try {
      const parsedActive = new URL(activeSource.url, window.location.origin);
      const ssVal = Number(parsedActive.searchParams.get('ss') || '0');
      if (Number.isFinite(ssVal) && ssVal > 0) parsedSs = Math.floor(ssVal);
    } catch {
      // Ignore malformed URL
    }
    seekOffsetSecondsRef.current = parsedSs;

    const candidateResume = Math.max(
      resumePositionRef.current,
      pendingResumeTargetRef.current
    );
    const startTime =
      parsedSs === 0 && candidateResume > 3 ? candidateResume : 0;
    pendingResumeTargetRef.current = startTime > 3 ? startTime : 0;
    resumeSeekAttemptsRef.current = 0;

    const clearStallTimer = () => {
      if (startupStallTimer !== null) {
        window.clearTimeout(startupStallTimer);
        startupStallTimer = null;
      }
    };

    const syncNativeAudioTracks = () => {
      const nativeTracks = (
        video as HTMLVideoElement & {
          audioTracks?: ArrayLike<{ label?: string; language?: string; enabled: boolean }>;
        }
      ).audioTracks;
      if (nativeTracks && nativeTracks.length > 1) {
        const mapped: AudioTrackOption[] = [];
        let activeIdx = 0;
        for (let i = 0; i < nativeTracks.length; i += 1) {
          const t = nativeTracks[i];
          if (t.enabled) activeIdx = i;
          mapped.push({
            index: i,
            label: t.label || t.language?.toUpperCase() || `Audio Track ${i + 1}`,
            lang: t.language,
          });
        }
        setHlsAudioTracks(mapped);
        setSelectedAudioTrack(activeIdx);
      }
    };

    const checkWrongDurationAndSkip = (rawDurSec: number): boolean => {
      if (isLive || isServerRemuxUrl(activeSource.url) || !Number.isFinite(rawDurSec) || rawDurSec <= 0) {
        return false;
      }
      // Ignore tiny rolling/init segments (< 90s)
      if (rawDurSec < 90) return false;
      const expectedSec = expectedTmdbRuntimeRef.current;
      const isWrong = isStreamDurationMismatch(rawDurSec, expectedSec);
      if (!isWrong) return false;

      const mins = Math.round(rawDurSec / 60);
      const hasOtherMirror = sourcesRef.current.some(
        (s) => s.id !== activeSource.id && !failedSourceIdsRef.current.has(s.id)
      );
      if (hasOtherMirror) {
        clearStallTimer();
        handlePlaybackFailure(
          activeSource,
          `Skipped wrong duration video (${mins}m). Switching server...`
        );
        return true;
      }
      clearStallTimer();
      try {
        video.pause();
      } catch {
        // Ignore pause error
      }
      setIsBuffering(false);
      setStreamError(
        expectedSec > 0
          ? `Returned video is ${mins} min (expected ~${Math.round(expectedSec / 60)} min). No matching mirror available.`
          : `Returned video is only ${mins} min (likely wrong title/clip). No matching mirror available.`
      );
      return true;
    };

    let initialMetaHandled = false;
    const handleLoadedMetadata = () => {
      if (cancelled) return;
      clearStallTimer();
      if (Number.isFinite(video.duration) && video.duration > 0) {
        if (checkWrongDurationAndSkip(video.duration)) {
          return;
        }
        applyReportedDuration(video.duration, {
          isAbsoluteFullDuration: !isServerRemuxUrl(activeSource.url),
        });
      }
      if (initialMetaHandled) return;
      initialMetaHandled = true;
      tryApplyResumeSeek(video);
      video.playbackRate = playbackRateRef.current;
      video.muted = isMutedRef.current;
      video.volume = isMutedRef.current ? 0 : volumeRef.current;
      if (!hlsActiveRef.current && !dashActiveRef.current) {
        syncNativeAudioTracks();
      }
      void safePlay(video);
    };

    const hasAltLiveFeeds = isLive && liveFeedsCountRef.current > 1;
    const hasAltVodMirrors =
      !isLive &&
      sourcesRef.current.some((s) => {
        if (s.id === activeSource.id || failedSourceIdsRef.current.has(s.id)) return false;
        const c = getCanonicalStreamTargetUrl(s.url);
        if (c && failedUrlsRef.current.has(c)) return false;
        return !s.url.includes('/api/torrent/stream');
      });
    const isRemuxSrc = isServerRemuxUrl(activeSource.url);
    const isQualitySwitching =
      pendingQualityFallbackRef.current?.sourceId === activeSource.id;
    const isResumingSeek =
      !isLive &&
      (pendingResumeTargetRef.current > 3 ||
        seekOffsetSecondsRef.current > 3 ||
        parsedSs > 3);
    const stallBudgetMs = isLive
      ? hasAltLiveFeeds
        ? 9500
        : 15000
      : isQualitySwitching
      ? 26000
      : isActiveP2PTorrent
      ? isRemuxSrc
        ? 34000
        : 24000
      : hasAltVodMirrors
      ? isRemuxSrc
        ? 18000
        : isResumingSeek
        ? 14000
        : 8500
      : isRemuxSrc
      ? 24000
      : isResumingSeek
      ? 16000
      : 12000;

    startupStallTimer = window.setTimeout(() => {
      if (cancelled) return;
      if (video.readyState < 2) {
        if (
          (!hasAltVodMirrors || /\.(mkv|avi|mov|m4v|flv|wmv)(\?|$)/i.test(activeSource.url)) &&
          tryAutoRemuxUpgrade(activeSource)
        ) {
          return;
        }
        handlePlaybackFailure(
          activeSource,
          isLive
            ? 'This live channel did not respond in time. Click Continue/Retry or switch channels.'
            : 'Stream startup timed out without receiving video frames. Click Continue to switch to another server.'
        );
      }
    }, stallBudgetMs);

    let retryCount = 0;
    let triedNativeFallback = false;

    const onDirectVideoError = () => {
      if (cancelled || hlsActiveRef.current || dashActiveRef.current) return;
      if (!video.getAttribute('src')) return;
      clearStallTimer();
      const mediaErrCode = video.error?.code;
      // Network/host errors (code 2) shouldn't waste time spawning FFmpeg remux if alternative servers exist
      const canTryRemux =
        mediaErrCode !== 2 ||
        !hasAltVodMirrors ||
        /\.(mkv|avi|mov|m4v|flv|wmv)(\?|$)/i.test(activeSource.url);
      if (canTryRemux && tryAutoRemuxUpgrade(activeSource)) {
        return;
      }
      handlePlaybackFailure(
        activeSource,
        isLive
          ? 'Playback error loading this live stream. Click Continue to retry or switch channels.'
          : 'Unable to play this stream directly in the browser.'
      );
    };

    const tryNativeFallback = () => {
      if (cancelled || triedNativeFallback) return false;
      const canPlayNative =
        activeSource.format === 'mp4' ||
        Boolean(video.canPlayType('application/vnd.apple.mpegurl')) ||
        Boolean(video.canPlayType('application/x-mpegURL'));
      if (!canPlayNative) return false;

      triedNativeFallback = true;
      hlsActiveRef.current = false;
      dashActiveRef.current = false;
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
      if (dashRef.current) {
        try {
          dashRef.current.reset();
        } catch {}
        dashRef.current = null;
      }
      video.src = resolveApiUrl(activeSource.url);
      video.addEventListener('loadedmetadata', handleLoadedMetadata, { once: true });
      video.addEventListener('canplay', handleLoadedMetadata, { once: true });
      video.addEventListener('error', onDirectVideoError, { once: true });
      video.load();
      return true;
    };

    const bufferMb = storageService.getPlayerBufferMb();
    const hlsMaxLen = bufferMb === 25 ? 25 : bufferMb === 50 ? 45 : bufferMb === 75 ? 65 : 90;
    const hlsMaxMaxLen = bufferMb === 25 ? 45 : bufferMb === 50 ? 90 : bufferMb === 75 ? 120 : 150;
    let localHls: Hls | null = null;
    let localDash: dashjs.MediaPlayerClass | null = null;

    if (activeSource.format === 'hls' && Hls.isSupported()) {
      hlsActiveRef.current = true;
      const hls = new Hls({
        loader: createMomentCachedHlsLoader(),
        enableWorker: true,
        lowLatencyMode: false,
        liveSyncDurationCount: isLive ? 2 : undefined,
        liveMaxLatencyDurationCount: isLive ? 6 : undefined,
        startFragPrefetch: true,
        progressive: true,
        startPosition: !isLive && startTime > 3 ? startTime : -1,
        backBufferLength: isLive ? 12 : 60,
        maxBufferSize: isLive ? 16 * 1024 * 1024 : bufferMb * 1024 * 1024,
        maxBufferLength: isLive ? 10 : Math.max(hlsMaxLen, 35),
        maxMaxBufferLength: isLive ? 20 : Math.max(hlsMaxMaxLen, 75),
        maxBufferHole: 0.5,
        highBufferWatchdogPeriod: 2,
        maxAudioFramesDrift: 1,
        nudgeOffset: 0.1,
        nudgeMaxRetry: 5,
        maxFragLookUpTolerance: 0.15,
        manifestLoadingTimeOut: isLive ? 10000 : hasAltVodMirrors ? 8000 : 12000,
        levelLoadingTimeOut: isLive ? 10000 : hasAltVodMirrors ? 9500 : 14000,
        fragLoadingTimeOut: isLive ? 14000 : 20000,
        manifestLoadingMaxRetry: isLive ? 2 : 2,
        levelLoadingMaxRetry: isLive ? 2 : 2,
        fragLoadingMaxRetry: isLive ? 3 : 5,
        fragLoadingRetryDelay: 350,
      });
      hlsRef.current = hls;
      localHls = hls;

      let didAutoPickAudio = false;
      const syncHlsAudioTracks = () => {
        if (cancelled) return;
        const tracks = (hls.audioTracks || []).map((t, idx) => ({
          index: idx,
          label: t.name || (t.lang ? t.lang.toUpperCase() : `Audio ${idx + 1}`),
          lang: t.lang,
        }));
        if (tracks.length > 0) {
          if (!didAutoPickAudio && tracks.length > 1) {
            didAutoPickAudio = true;
            let urlAudioLang = '';
            try {
              const u = new URL(activeSource.url, window.location.origin);
              urlAudioLang = u.searchParams.get('audioLang') || u.searchParams.get('lang') || '';
            } catch {}
            const explicitLang = (urlAudioLang || activeSource.audioLanguage || '').trim();
            const wantedTokens = extractLangTokens(explicitLang);
            if (wantedTokens.length === 0 && !userLockedLanguageRef.current) {
              wantedTokens.push('hindi');
            }
            const hlsLangMatchers: Array<{ key: string; regex: RegExp }> = [
              { key: 'hindi', regex: /\b(hi|hin|hindi)\b/i },
              { key: 'bengali', regex: /\b(bn|ben|bengali|bangla)\b/i },
              { key: 'tamil', regex: /\b(ta|tam|tamil)\b/i },
              { key: 'telugu', regex: /\b(te|tel|telugu)\b/i },
              { key: 'english', regex: /\b(en|eng|english)\b/i },
              { key: 'french', regex: /\b(fr|fre|fra|french|français|francais)\b/i },
              { key: 'japanese', regex: /\b(ja|jpn|jap|japanese)\b/i },
              { key: 'korean', regex: /\b(ko|kor|korean)\b/i },
              { key: 'spanish', regex: /\b(es|esp|spa|spanish|español)\b/i },
              { key: 'italian', regex: /\b(it|ita|italian)\b/i },
              { key: 'portuguese', regex: /\b(pt|por|portuguese)\b/i },
              { key: 'russian', regex: /\b(ru|rus|russian)\b/i },
              { key: 'german', regex: /\b(de|ger|deu|german)\b/i },
            ];
            for (const token of wantedTokens) {
              const matcher = hlsLangMatchers.find((m) => m.key === token)?.regex;
              if (!matcher) continue;
              const matched = tracks.find(
                (t) => matcher.test(t.lang || '') || matcher.test(t.label)
              );
              if (matched) {
                if (hls.audioTrack !== matched.index) {
                  hls.audioTrack = matched.index;
                }
                break;
              }
            }
          }
          setHlsAudioTracks(tracks);
          setSelectedAudioTrack(hls.audioTrack >= 0 ? hls.audioTrack : 0);
        }
      };

      hls.loadSource(resolveApiUrl(activeSource.url));
      hls.attachMedia(video);

      hls.on(Hls.Events.MANIFEST_PARSED, (_evt, data) => {
        if (cancelled) return;
        const levels: HlsQualityLevel[] = data.levels
          .map((lvl, idx) => ({
            index: idx,
            label: lvl.height ? `${lvl.height}p` : `Level ${idx + 1}`,
          }))
          .reverse();
        setHlsLevels(levels);
        const prefQualId = normalizeQualityPresetId(storageService.getPreferredQuality());
        if (prefQualId !== 'auto' && levels.length > 1) {
          const matchedLevel = levels.find((l) => l.label.toLowerCase() === prefQualId);
          if (matchedLevel) {
            hls.currentLevel = matchedLevel.index;
            hls.nextLevel = matchedLevel.index;
            hls.loadLevel = matchedLevel.index;
            setSelectedHlsLevel(matchedLevel.index);
            setSelectedQualityOption(prefQualId);
          } else {
            const prefHeight = parseInt(prefQualId, 10);
            const closest = Number.isFinite(prefHeight)
              ? levels
                  .map((l) => ({ ...l, h: parseInt(l.label, 10) || 0 }))
                  .filter((l) => l.h > 0 && l.h <= prefHeight)
                  .sort((a, b) => b.h - a.h)[0]
              : undefined;
            if (closest) {
              hls.currentLevel = closest.index;
              hls.nextLevel = closest.index;
              hls.loadLevel = closest.index;
              setSelectedHlsLevel(closest.index);
              setSelectedQualityOption(`${closest.h}p`);
            }
          }
        }
        syncHlsAudioTracks();
        handleLoadedMetadata();
      });

      hls.on(Hls.Events.LEVEL_LOADED, (_evt, data) => {
        if (cancelled || isLive) return;
        const totalDur = data.details?.totalduration;
        if (totalDur && Number.isFinite(totalDur) && totalDur > 0 && !data.details?.live) {
          if (checkWrongDurationAndSkip(totalDur)) {
            return;
          }
          applyReportedDuration(totalDur, { isAbsoluteFullDuration: true });
        }
      });

      hls.on(Hls.Events.AUDIO_TRACKS_UPDATED, () => {
        syncHlsAudioTracks();
      });

      hls.on(Hls.Events.AUDIO_TRACK_SWITCHED, (_evt, data) => {
        if (cancelled) return;
        setSelectedAudioTrack(data.id);
      });

      hls.on(Hls.Events.FRAG_BUFFERED, () => {
        if (cancelled) return;
        retryCount = 0;
      });

      hls.on(Hls.Events.ERROR, (_evt, data) => {
        if (cancelled) return;
        if (data.fatal) {
          if (
            (data.details === Hls.ErrorDetails.AUDIO_TRACK_LOAD_ERROR ||
              data.details === Hls.ErrorDetails.AUDIO_TRACK_LOAD_TIMEOUT) &&
            (hls.audioTracks || []).length > 1 &&
            hls.audioTrack !== 0
          ) {
            hls.audioTrack = 0;
            hls.startLoad(isLive ? -1 : undefined);
            return;
          }
          const httpCode = data.response?.code ?? 0;
          const retryAfterHdr =
            data.networkDetails && 'getResponseHeader' in data.networkDetails && typeof data.networkDetails.getResponseHeader === 'function'
              ? data.networkDetails.getResponseHeader('Retry-After')
              : data.networkDetails && 'headers' in data.networkDetails && data.networkDetails.headers
              ? data.networkDetails.headers.get('Retry-After')
              : null;
          const isManifestParseErr =
            isLive &&
            data.details === Hls.ErrorDetails.MANIFEST_PARSING_ERROR &&
            retryCount >= 2;
          const isGeoOrAuthBlocked =
            isLive &&
            !hasPlayedFramesRef.current &&
            [401, 403, 451, 452, 453, 455, 456, 458, 462, 463, 475].includes(httpCode);
          const isHardHttpReject =
            !hasPlayedFramesRef.current &&
            (isLive || hasAltVodMirrors) &&
            [401, 403, 404, 410, 451, 452, 453, 455, 456, 458, 462, 463, 475].includes(httpCode);
          const isRateLimited = httpCode === 429 || httpCode === 503;
          const isUnsupportedHlsDrm =
            isLive &&
            (data.details === Hls.ErrorDetails.MANIFEST_INCOMPATIBLE_CODECS_ERROR ||
              /sample-aes|skd:\/\/|edef8ba9|widevine|fairplay|keysystem|drm/i.test(
                `${data.reason || ''} ${data.details || ''}`
              ));
          const maxRetries = isLive ? 3 : hasPlayedFramesRef.current ? 5 : hasAltVodMirrors ? 1 : 2;
          if (
            data.details === Hls.ErrorDetails.MANIFEST_PARSING_ERROR &&
            !(hasAltVodMirrors && !hasPlayedFramesRef.current) &&
            retryCount < 2
          ) {
            retryCount += 1;
            window.setTimeout(() => {
              if (!cancelled) {
                hls.loadSource(resolveApiUrl(activeSource.url));
              }
            }, 450);
            return;
          }
          if (!isManifestParseErr && !isHardHttpReject && !isUnsupportedHlsDrm && data.type === Hls.ErrorTypes.NETWORK_ERROR && retryCount < maxRetries) {
            retryCount += 1;
            const parsedRa = retryAfterHdr ? parseInt(String(retryAfterHdr).trim(), 10) : NaN;
            const retryDelayMs = isRateLimited
              ? Math.min(
                  12000,
                  Number.isFinite(parsedRa) && parsedRa > 0
                    ? parsedRa * 1000
                    : 900 * Math.pow(2, retryCount - 1)
                ) + Math.floor(Math.random() * 350)
              : Math.min(2400, 450 * retryCount + Math.floor(Math.random() * 200));
            window.setTimeout(() => {
              if (!cancelled) {
                hls.startLoad(isLive ? -1 : undefined);
              }
            }, retryDelayMs);
            return;
          }
          if (!isManifestParseErr && !isHardHttpReject && !isUnsupportedHlsDrm && data.type === Hls.ErrorTypes.MEDIA_ERROR && retryCount < maxRetries) {
            retryCount += 1;
            hls.recoverMediaError();
            return;
          }
          if (!isLive && !isHardHttpReject && tryNativeFallback()) {
            return;
          }

          clearStallTimer();
          const msg = isGeoOrAuthBlocked
            ? httpCode === 458
              ? 'IPTV provider concurrent stream limit reached (HTTP 458). Close other devices or switch channels.'
              : httpCode >= 451 && httpCode <= 453
              ? `IPTV account/token rejected by provider (HTTP ${httpCode}). Switching to an open feed...`
              : 'This broadcast feed is geo-restricted or blocked by the upstream CDN. Switching to an open feed...'
            : isRateLimited
            ? 'Upstream CDN rate limited requests (HTTP 429). Switching to an alternate feed...'
            : isUnsupportedHlsDrm
            ? 'This live feed uses hardware DRM encryption that is not open in browsers. Switching to an open feed...'
            : isManifestParseErr
            ? 'Manifest parsing failed on non-HLS live feed.'
            : data.type === Hls.ErrorTypes.NETWORK_ERROR
            ? isLive
              ? 'This broadcast feed is currently unreachable, geo-restricted, or protected by broadcast DRM. Click Retry or switch to another channel.'
              : 'Network or CORS block prevented loading this stream in the browser.'
            : isLive
            ? 'Playback decoder encountered an issue on this live broadcast stream. Click Continue/Retry or switch channels.'
            : 'Playback decoder encountered an error on this feed.';
          handlePlaybackFailure(activeSource, msg);
        }
      });
    } else if (activeSource.format === 'dash' && dashjs.supportsMediaSource()) {
      dashActiveRef.current = true;
      const player = dashjs.MediaPlayer().create();
      dashRef.current = player;
      localDash = player;

      player.updateSettings({
        debug: {
          logLevel: 0,
        },
        streaming: {
          delay: isLive
            ? {
                liveDelayFragmentCount: 2,
                useSuggestedPresentationDelay: true,
              }
            : undefined,
          buffer: {
            fastSwitchEnabled: true,
            bufferTimeAtTopQuality: isLive ? 10 : 20,
            bufferTimeAtTopQualityLongForm: isLive ? 12 : 30,
          },
          gaps: {
            jumpGaps: true,
            jumpLargeGaps: true,
            enableSeekFix: true,
            enableStallFix: true,
          },
          retryAttempts: {
            MPD: 1,
            MediaSegment: 2,
            InitializationSegment: 2,
          },
          retryIntervals: {
            MPD: 500,
            MediaSegment: 500,
            InitializationSegment: 500,
          },
        },
      });

      let fallbackHParam = '';
      try {
        fallbackHParam = new URL(activeSource.url, window.location.origin).searchParams.get('h') || '';
      } catch {}
      const hParam = encodeProxyHeadersParam(activeSource.headers) || fallbackHParam;
      const hasStaticClearKey = Boolean(
        activeSource.drm?.clearKeys && Object.keys(activeSource.drm.clearKeys).length > 0
      );
      const hasClearKeyMode =
        hasStaticClearKey ||
        Boolean(
          activeSource.drm?.licenseUrl &&
            (!activeSource.drm?.type || /clearkey|clear_key/i.test(activeSource.drm.type))
        );
      player.addRequestInterceptor(async (request) => {
        if (!activeSource.bypassProxy && request.url && /^https?:\/\//i.test(request.url)) {
          if (
            request.url.includes('/api/stream-proxy') ||
            request.url.includes('/api/license-proxy')
          ) {
            return request;
          }
          const isLicense =
            request.method?.toUpperCase() === 'POST' ||
            /\/license(\b|\?|\/|$)/i.test(request.url);
          if (isLicense) {
            request.url = resolveApiUrl(
              `/api/license-proxy?url=${encodeURIComponent(request.url)}${hParam ? `&h=${encodeURIComponent(hParam)}` : ''}`
            );
          } else {
            const reqPathLower = request.url.split('?')[0].toLowerCase();
            const isManifestReq = reqPathLower.endsWith('.mpd') || /\.mpd(\b|\?|&|$)/i.test(request.url);
            const extraFlags = isManifestReq
              ? hasClearKeyMode
                ? '&ck=1'
                : ''
              : '&seg=1';
            request.url = resolveApiUrl(
              `/api/stream-proxy?url=${encodeURIComponent(request.url)}${hParam ? `&h=${encodeURIComponent(hParam)}` : ''}${extraFlags}`
            );
          }
        }
        return request;
      });

      const drmCfg = activeSource.drm;
      if (drmCfg?.clearKeys && Object.keys(drmCfg.clearKeys).length > 0) {
        const mappedClearKeys: Record<string, string> = {};
        for (const [kid, keyVal] of Object.entries(drmCfg.clearKeys)) {
          const b64Kid = hexOrKeyToBase64Url(kid);
          const b64Key = hexOrKeyToBase64Url(keyVal);
          if (b64Kid && b64Key) {
            mappedClearKeys[b64Kid] = b64Key;
          }
        }
        if (Object.keys(mappedClearKeys).length > 0) {
          player.setProtectionData({
            'org.w3.clearkey': {
              clearkeys: mappedClearKeys,
            },
          });
        }
      } else if (drmCfg?.licenseUrl) {
        const rawLicenseUrl = drmCfg.licenseUrl.trim();
        const resolvedLicenseUrl = activeSource.bypassProxy
          ? rawLicenseUrl
          : resolveApiUrl(
              `/api/license-proxy?url=${encodeURIComponent(rawLicenseUrl)}${hParam ? `&h=${encodeURIComponent(hParam)}` : ''}`
            );
        player.setProtectionData({
          'org.w3.clearkey': {
            serverURL: resolvedLicenseUrl,
          },
        });
      }

      const syncDashLevelsAndTracks = () => {
        if (cancelled) return;
        try {
          const reps = player.getRepresentationsByType('video') || [];
          const levels: HlsQualityLevel[] = reps
            .map((rep, idx) => ({
              index: idx,
              label: rep.height
                ? `${rep.height}p`
                : rep.bandwidth
                ? `${Math.round(rep.bandwidth / 1000)} kbps`
                : `Quality ${idx + 1}`,
            }))
            .reverse();
          setHlsLevels(levels);

          const audioInfos = player.getTracksFor('audio') || [];
          if (audioInfos.length > 0) {
            const curAudio = player.getCurrentTrackFor('audio');
            const mappedAudio: AudioTrackOption[] = audioInfos.map((info, idx) => ({
              index: idx,
              label:
                info.labels?.[0]?.text ||
                (info.lang ? info.lang.toUpperCase() : `Audio ${idx + 1}`),
              lang: info.lang || undefined,
            }));
            setHlsAudioTracks(mappedAudio);
            const curIdx = curAudio
              ? audioInfos.findIndex((a) => a.id === curAudio.id && a.lang === curAudio.lang)
              : 0;
            setSelectedAudioTrack(curIdx >= 0 ? curIdx : 0);
          }
        } catch {
          // Ignore non-fatal metadata sync errors
        }
      };

      let dashFailureDispatched = false;
      const failDash = (msg: string) => {
        if (cancelled || dashFailureDispatched) return;
        dashFailureDispatched = true;
        clearStallTimer();
        handlePlaybackFailure(activeSource, msg);
      };

      player.on(dashjs.MediaPlayer.events.MANIFEST_LOADED, (evt) => {
        if (cancelled) return;
        if (!drmCfg?.clearKeys && !drmCfg?.licenseUrl) {
          try {
            const manifestStr = JSON.stringify((evt as unknown as { data?: unknown })?.data || '').toLowerCase();
            const hasWidevineOrPlayready =
              manifestStr.includes('edef8ba9-79d6-4ace-a3c8-27dcd51d21ed') ||
              manifestStr.includes('9a04f079-9840-4286-ab92-e65be0885f95') ||
              manifestStr.includes('com.widevine.alpha') ||
              manifestStr.includes('com.microsoft.playready');
            const hasClearKeyUuid = manifestStr.includes('e2719d58-a985-b3c9-781a-b030af78d30e');
            if (hasWidevineOrPlayready && !hasClearKeyUuid) {
              failDash(
                'This broadcast stream requires Widevine hardware DRM without a license key. Switching to an open feed...'
              );
            }
          } catch {
            // Ignore circular manifest serialization errors
          }
        }
      });

      player.on(dashjs.MediaPlayer.events.STREAM_INITIALIZED, () => {
        if (cancelled) return;
        syncDashLevelsAndTracks();
        handleLoadedMetadata();
      });

      player.on(dashjs.MediaPlayer.events.CAN_PLAY, () => {
        if (cancelled) return;
        handleLoadedMetadata();
      });

      player.on(dashjs.MediaPlayer.events.TRACK_CHANGE_RENDERED, () => {
        syncDashLevelsAndTracks();
      });

      player.on(dashjs.MediaPlayer.events.ERROR, (evt) => {
        if (cancelled) return;
        const errPayload = evt as unknown as {
          error?: {
            code?: number;
            message?: string;
            data?: { response?: { status?: number }; status?: number };
          } | string;
          event?: {
            request?: { status?: number };
            message?: string;
          };
        };
        const errCode = typeof errPayload.error === 'object' ? errPayload.error?.code : undefined;
        const errMsgText =
          (typeof errPayload.error === 'object' ? errPayload.error?.message : undefined) ||
          errPayload.event?.message ||
          '';
        const httpStatus =
          errPayload.event?.request?.status ||
          (typeof errPayload.error === 'object'
            ? errPayload.error?.data?.response?.status || errPayload.error?.data?.status
            : undefined) ||
          0;
        const errType = typeof errPayload.error === 'string' ? errPayload.error : '';

        if ([401, 403, 451, 452, 475].includes(httpStatus)) {
          failDash(
            isLive
              ? 'This broadcast feed is geo-restricted or blocked by the upstream CDN. Switching to another channel...'
              : 'Access to this DASH stream was restricted upstream.'
          );
          return;
        }
        if (
          httpStatus >= 400 ||
          errCode !== undefined ||
          Boolean(errType) ||
          Boolean(errMsgText)
        ) {
          const isDrmErr =
            errCode === 24 ||
            errCode === 107 ||
            errCode === 112 ||
            errCode === 114 ||
            errType === 'key_session' ||
            errType === 'key_message' ||
            errType === 'protection' ||
            /drm|clearkey|widevine|key/i.test(errMsgText);
          failDash(
            isDrmErr
              ? 'DRM decryption or license validation failed for this broadcast feed.'
              : 'This MPEG-DASH broadcast feed is currently unreachable or unsupported. Try another channel.'
          );
        }
      });

      player.on(dashjs.MediaPlayer.events.PLAYBACK_ERROR, () => {
        if (cancelled) return;
        failDash(
          isLive
            ? 'Playback decoder encountered an error on this MPEG-DASH live stream. Click Retry or switch channels.'
            : 'Playback decoder encountered an error on this MPEG-DASH stream.'
        );
      });

      player.initialize(video, resolveApiUrl(activeSource.url), false);
    } else {
      hlsActiveRef.current = false;
      dashActiveRef.current = false;
      video.src = resolveApiUrl(activeSource.url);
      video.addEventListener('loadedmetadata', handleLoadedMetadata, { once: true });
      video.addEventListener('canplay', handleLoadedMetadata, { once: true });
      video.addEventListener('error', onDirectVideoError, { once: true });
      video.load();
      // Immediately trigger play() (with muted fallback inside safePlay) so handoff after P2P prebuffering never stalls paused
      void safePlay(video);
      if (video.readyState >= 1) {
        handleLoadedMetadata();
      }
    }

    return () => {
      cancelled = true;
      clearStallTimer();
      hlsActiveRef.current = false;
      dashActiveRef.current = false;
      video.removeEventListener('loadedmetadata', handleLoadedMetadata);
      video.removeEventListener('canplay', handleLoadedMetadata);
      video.removeEventListener('error', onDirectVideoError);
      const pendingPlay = playPromiseRef.current;
      const cleanupMedia = () => {
        if (localHls) {
          localHls.destroy();
          if (hlsRef.current === localHls) {
            hlsRef.current = null;
          }
        }
        if (localDash) {
          try {
            localDash.reset();
          } catch {}
          if (dashRef.current === localDash) {
            dashRef.current = null;
          }
        }
        // Only tear down the shared <video> element if no newer source mount superseded us
        if (myGen === mountGenRef.current) {
          video.pause();
          video.removeAttribute('src');
          video.load();
        }
      };
      if (pendingPlay) {
        void pendingPlay.catch(() => {}).finally(cleanupMedia);
      } else {
        cleanupMedia();
      }
    };
  }, [activeSource, p2pAttachUrl, isActiveP2PTorrent, isLive, safePlay, reloadTick, handlePlaybackFailure, tryAutoRemuxUpgrade]);

  // Helper to resolve shifted subtitle cues cleanly (supports remux ?ss=N offset)
  const syncOffsetCueText = useCallback(
    (track: TextTrack, offsetSec: number, videoTime: number) => {
      if (offsetSec <= 0) return;
      const cues = track.cues;
      if (!cues || cues.length === 0) return;
      const absTime = offsetSec + videoTime;
      const matched: string[] = [];
      for (let i = 0; i < cues.length; i += 1) {
        const cue = cues[i] as VTTCue;
        if (cue.startTime <= absTime && cue.endTime >= absTime && cue.text) {
          matched.push(cue.text);
        }
      }
      setActiveCueText(matched.join('\n'));
    },
    []
  );

  // Sync subtitle track cues to custom caption overlay (match by track ID / label, not brittle index)
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    const tracks = Array.from(video.textTracks);
    tracks.forEach((track) => {
      track.mode = 'disabled';
    });

    if (activeSubtitleId === 'off') {
      setActiveCueText('');
      return;
    }

    const activeSubMeta = subtitles.find((s) => s.id === activeSubtitleId);
    const targetTrack =
      tracks.find((t) => t.id === activeSubtitleId) ||
      (activeSubMeta
        ? tracks.find(
            (t) =>
              t.label === activeSubMeta.label &&
              (!t.language || t.language === activeSubMeta.language)
          )
        : undefined) ||
      null;

    if (!targetTrack) {
      setActiveCueText('');
      return;
    }

    targetTrack.mode = 'hidden';

    const onCueChange = () => {
      if (seekOffsetSecondsRef.current > 0) {
        syncOffsetCueText(
          targetTrack,
          seekOffsetSecondsRef.current,
          videoRef.current?.currentTime || 0
        );
        return;
      }
      const cues = targetTrack.activeCues;
      if (cues && cues.length > 0) {
        const lines = Array.from(cues)
          .map((c) => (c as VTTCue).text)
          .filter(Boolean);
        setActiveCueText(lines.join('\n'));
      } else {
        setActiveCueText('');
      }
    };

    targetTrack.addEventListener('cuechange', onCueChange);
    onCueChange();

    return () => {
      targetTrack.removeEventListener('cuechange', onCueChange);
    };
  }, [activeSubtitleId, subtitles, resolvedSubUrls, syncOffsetCueText]);

  // Auto-save playback progress every 4 seconds + immediately on tab hide/page leave/unmount
  useEffect(() => {
    if (isLive) return;
    const flushProgress = () => {
      const video = videoRef.current;
      const cur = getAbsolutePlaybackPosition();
      const dur = effectiveDuration > 0 ? effectiveDuration : (video?.duration || 0);
      if (cur >= 3) {
        persistProgress(cur, dur);
      }
    };
    const interval = window.setInterval(() => {
      const video = videoRef.current;
      if (video && !video.paused) {
        flushProgress();
      }
    }, 4000);
    const handleVisibilityOrHide = () => {
      if (document.visibilityState === 'hidden') {
        flushProgress();
      }
    };
    document.addEventListener('visibilitychange', handleVisibilityOrHide);
    window.addEventListener('pagehide', flushProgress);
    return () => {
      window.clearInterval(interval);
      document.removeEventListener('visibilitychange', handleVisibilityOrHide);
      window.removeEventListener('pagehide', flushProgress);
      flushProgress();
    };
  }, [isLive, effectiveDuration, persistProgress, getAbsolutePlaybackPosition]);

  // Ongoing playback stall detector: try in-place live-edge recovery BEFORE switching feeds, and never switch immediately
  useEffect(() => {
    if (!isBuffering || !isPlaying || streamError || (isActiveP2PTorrent && p2pAttachUrl !== activeSource?.url)) {
      return;
    }
    const canFailover = isLive
      ? liveFeedsCountRef.current > 1 || hasPlayedFramesRef.current
      : sourcesRef.current.some(
          (s) =>
            s.id !== activeSource?.id &&
            !failedSourceIdsRef.current.has(s.id) &&
            !s.url.includes('/api/torrent/stream')
        );
    if (!canFailover || !activeSource) return;

    const timeoutMs = isLive
      ? hasPlayedFramesRef.current
        ? 10000
        : 12000
      : isServerRemuxUrl(activeSource.url)
      ? 35000
      : 25000;
    const timer = window.setTimeout(() => {
      const video = videoRef.current;
      if (!video || video.paused) return;
      // If video position advanced in the last 7 seconds, stream is NOT stalled
      if (Date.now() - lastTimeAdvancementMsRef.current < 7000) {
        setIsBuffering(false);
        return;
      }
      if (isLive && hasPlayedFramesRef.current && !inPlaceStallRecoveredRef.current) {
        inPlaceStallRecoveredRef.current = true;
        if (hlsRef.current) {
          try {
            hlsRef.current.startLoad(-1);
          } catch {}
        } else if (dashRef.current) {
          try {
            dashRef.current.seekToOriginalLive();
          } catch {}
        } else if (video.src) {
          try {
            video.load();
            void video.play().catch(() => {});
          } catch {}
        }
        // Re-arm stall countdown by briefly toggling buffering flag only if needed on next stall check
        setIsBuffering(false);
        window.setTimeout(() => {
          const v = videoRef.current;
          if (v && !v.paused && Date.now() - lastTimeAdvancementMsRef.current >= 5000) {
            setIsBuffering(true);
          }
        }, 400);
        return;
      }
      if (!isLive && hasPlayedFramesRef.current && !inPlaceStallRecoveredRef.current) {
        inPlaceStallRecoveredRef.current = true;
        const cur = getAbsolutePlaybackPosition();
        if (cur > 3) {
          resumePositionRef.current = cur;
        }
        if (hlsRef.current) {
          try {
            hlsRef.current.startLoad(cur > 3 ? cur : undefined);
          } catch {}
        } else if (dashRef.current) {
          try {
            void video.play().catch(() => {});
          } catch {}
        } else if (isServerRemuxUrl(activeSource?.url) && activeSource) {
          // Always re-anchor remux stream with updated ?ss=<cur> so it never restarts from 0:00 or stale ss
          setActiveSource(prepareSourceWithResume(activeSource, cur));
        } else if (video.src) {
          // Never call video.load() directly mid-movie (it resets currentTime to 0 and skips initialMetaHandled).
          // Trigger clean remount via reloadTick so loadedmetadata seeks right back to `cur`.
          if (cur > 3) {
            pendingResumeTargetRef.current = cur;
            resumeSeekAttemptsRef.current = 0;
          }
          setReloadTick((t) => t + 1);
        }
        showPlayerToast('Resuming playback...', 1800);
        setIsBuffering(false);
        window.setTimeout(() => {
          const v = videoRef.current;
          if (v && !v.paused && Date.now() - lastTimeAdvancementMsRef.current >= 6000) {
            setIsBuffering(true);
          }
        }, 500);
        return;
      }
      handlePlaybackFailure(
        activeSource,
        isLive ? 'Live feed stalled. Switching backup feed...' : 'Stream stalled.'
      );
    }, timeoutMs);

    return () => window.clearTimeout(timer);
  }, [
    isBuffering,
    isPlaying,
    streamError,
    isLive,
    isActiveP2PTorrent,
    p2pAttachUrl,
    activeSource,
    handlePlaybackFailure,
    getAbsolutePlaybackPosition,
    showPlayerToast,
  ]);

  // Auto-hide controls timer (keep visible while resolving first source or prebuffering P2P)
  const wakeControls = useCallback(() => {
    setShowControls(true);
    if (controlsTimerRef.current) {
      window.clearTimeout(controlsTimerRef.current);
    }
    const stillStarting =
      !hasPlayedFramesRef.current &&
      (isActiveP2PTorrent || (isResolvingStreams && !activeSource) || sources.length === 0);
    if (stillStarting) {
      return;
    }
    controlsTimerRef.current = window.setTimeout(() => {
      if (isPlaying && openMenu === 'none') {
        setShowControls(false);
      }
    }, 3500);
  }, [isPlaying, openMenu, isBuffering, isResolvingStreams, sources.length]);

  useEffect(() => {
    wakeControls();
    return () => {
      if (controlsTimerRef.current) window.clearTimeout(controlsTimerRef.current);
    };
  }, [wakeControls]);

  const togglePlayPause = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;
    if (video.paused) {
      if (
        !isLive &&
        (video.ended ||
          (seekOffsetSecondsRef.current === 0 &&
            (video.currentTime || 0) < 1 &&
            resumePositionRef.current > 5))
      ) {
        pendingResumeTargetRef.current = resumePositionRef.current;
        resumeSeekAttemptsRef.current = 0;
        tryApplyResumeSeek(video);
      }
      void safePlay(video);
    } else {
      void safePause(video);
    }
    wakeControls();
  }, [isLive, safePlay, safePause, tryApplyResumeSeek, wakeControls]);

  const seekToSeconds = useCallback(
    (rawTarget: number) => {
      const video = videoRef.current;
      if (!video || isLive) return;
      const maxDuration = effectiveDuration > 0 ? effectiveDuration : Infinity;
      const target = Math.min(maxDuration, Math.max(0, rawTarget));
      resumePositionRef.current = target;
      pendingResumeTargetRef.current = 0;
      resumeSeekAttemptsRef.current = 0;
      pendingUserSeekRef.current = { target, startedAt: Date.now() };
      setResumedNoticeTime(null);

      if (isServerRemuxUrl(activeSource?.url) && activeSource) {
        const seekUrl = buildUrlWithSeekParam(activeSource.url, target);
        seekOffsetSecondsRef.current = target > 3 ? Math.floor(target) : 0;
        setCurrentTime(target);
        setIsBuffering(true);
        const updatedSource: StreamSource = { ...activeSource, url: seekUrl };
        setSources((prev) => prev.map((s) => (s.id === activeSource.id ? updatedSource : s)));
        setActiveSource(updatedSource);
      } else {
        video.currentTime = target;
        setCurrentTime(target);
      }
      wakeControls();
    },
    [isLive, effectiveDuration, activeSource, wakeControls]
  );

  const seekBy = useCallback(
    (delta: number) => {
      const current = getAbsolutePlaybackPosition();
      seekToSeconds(current + delta);
      const stepAbs = Math.abs(delta);
      if (delta < 0) {
        if (leftSeekTimerRef.current !== null) {
          window.clearTimeout(leftSeekTimerRef.current);
        }
        setRightSeekFeedback(null);
        setLeftSeekFeedback((prev) => ({
          amount: (prev ? prev.amount : 0) + stepAbs,
          key: Date.now(),
        }));
        leftSeekTimerRef.current = window.setTimeout(() => {
          setLeftSeekFeedback(null);
        }, 680);
      } else {
        if (rightSeekTimerRef.current !== null) {
          window.clearTimeout(rightSeekTimerRef.current);
        }
        setLeftSeekFeedback(null);
        setRightSeekFeedback((prev) => ({
          amount: (prev ? prev.amount : 0) + stepAbs,
          key: Date.now(),
        }));
        rightSeekTimerRef.current = window.setTimeout(() => {
          setRightSeekFeedback(null);
        }, 680);
      }
    },
    [getAbsolutePlaybackPosition, seekToSeconds]
  );

  const toggleMute = useCallback(() => {
    const video = videoRef.current;
    if (!video) return;
    const nextMuted = !isMuted;
    video.muted = nextMuted;
    setIsMuted(nextMuted);
    wakeControls();
  }, [isMuted, wakeControls]);

  const toggleFullscreen = useCallback(async () => {
    const el = containerRef.current;
    const isNative = nativeAndroidBridge.isNativeAndroid();
    const nextFullscreen = isNative || isLive ? !isFullscreen : !document.fullscreenElement;

    if (isLive) {
      setIsFullscreen(nextFullscreen);
      try {
        if (typeof window !== 'undefined' && window.screen && window.screen.orientation) {
          if (nextFullscreen && typeof window.screen.orientation.lock === 'function') {
            void window.screen.orientation.lock('landscape').catch(() => {});
          } else if (!nextFullscreen && typeof window.screen.orientation.unlock === 'function') {
            window.screen.orientation.unlock();
          }
        }
      } catch {
        // Ignore orientation lock restrictions
      }
      if (isNative) {
        await nativeAndroidBridge.setPlayerFullscreen(nextFullscreen, nextFullscreen);
      }
    } else if (isNative) {
      await nativeAndroidBridge.setPlayerFullscreen(nextFullscreen, nextFullscreen);
      setIsFullscreen(nextFullscreen);
    }

    if (!el) return;
    try {
      if (nextFullscreen && !document.fullscreenElement) {
        await el.requestFullscreen();
        setIsFullscreen(true);
      } else if (!nextFullscreen && document.fullscreenElement) {
        await document.exitFullscreen();
        setIsFullscreen(false);
      }
    } catch {
      if (isNative || isLive) {
        setIsFullscreen(nextFullscreen);
      }
    }
  }, [isFullscreen, isLive]);

  const handleClose = useCallback(() => {
    const video = videoRef.current;
    const cur = getAbsolutePlaybackPosition();
    const dur = effectiveDuration > 0 ? effectiveDuration : (video?.duration || 0);
    if (cur >= 3) {
      persistProgress(cur, dur);
    }
    if (document.fullscreenElement) {
      void document.exitFullscreen().catch(() => {});
    }
    void nativeAndroidBridge.setPlayerFullscreen(false, false);
    closePlayback();
  }, [closePlayback, effectiveDuration, persistProgress, getAbsolutePlaybackPosition]);

  // Keep Live TV in portrait split layout on entry; keep Movie/Series player auto-landscape & fullscreen untouched
  useEffect(() => {
    if (isLive) {
      setIsFullscreen(false);
      try {
        if (typeof window !== 'undefined' && window.screen && window.screen.orientation && typeof window.screen.orientation.unlock === 'function') {
          window.screen.orientation.unlock();
        }
        if (document.fullscreenElement) {
          void document.exitFullscreen().catch(() => {});
        }
        void nativeAndroidBridge.setPlayerFullscreen(false, false);
      } catch {
        // Ignore
      }
      const onFsChange = () => {
        const fsActive = Boolean(document.fullscreenElement);
        setIsFullscreen(fsActive);
        if (!fsActive) {
          try {
            window.screen?.orientation?.unlock?.();
          } catch {}
        }
      };
      document.addEventListener('fullscreenchange', onFsChange);
      return () => {
        document.removeEventListener('fullscreenchange', onFsChange);
        try {
          window.screen?.orientation?.unlock?.();
          if (document.fullscreenElement) {
            void document.exitFullscreen().catch(() => {});
          }
          void nativeAndroidBridge.setPlayerFullscreen(false, false);
        } catch {}
      };
    }

    try {
      if (typeof window !== 'undefined' && window.screen && window.screen.orientation && typeof window.screen.orientation.lock === 'function') {
        void window.screen.orientation.lock('landscape').catch(() => {});
      }
      void nativeAndroidBridge.setPlayerFullscreen(true, true);
      const el = containerRef.current;
      if (el && !document.fullscreenElement) {
        void el.requestFullscreen().catch(() => {});
      }
    } catch {
      // Ignore orientation lock restrictions
    }

    return () => {
      try {
        if (typeof window !== 'undefined' && window.screen && window.screen.orientation && typeof window.screen.orientation.unlock === 'function') {
          window.screen.orientation.unlock();
        }
        if (document.fullscreenElement) {
          void document.exitFullscreen().catch(() => {});
        }
        void nativeAndroidBridge.setPlayerFullscreen(false, false);
      } catch {
        // Ignore
      }
    };
  }, [isLive]);

  // Keyboard shortcuts
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        if (openMenu !== 'none') setOpenMenu('none');
        else handleClose();
      } else if (e.key === ' ' || e.key.toLowerCase() === 'k') {
        e.preventDefault();
        togglePlayPause();
      } else if (e.key === 'ArrowLeft' || e.key.toLowerCase() === 'j') {
        e.preventDefault();
        seekBy(-10);
      } else if (e.key === 'ArrowRight' || e.key.toLowerCase() === 'l') {
        e.preventDefault();
        seekBy(10);
      } else if (e.key.toLowerCase() === 'm') {
        toggleMute();
      } else if (e.key.toLowerCase() === 'f') {
        void toggleFullscreen();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [openMenu, handleClose, togglePlayPause, seekBy, toggleMute, toggleFullscreen]);

  // Brightness (left half) & Volume (right half) vertical swipe gestures
  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (isLocked) return;
    if ((e.target as HTMLElement).closest('button, input, select, .player-interactive')) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const isLeft = e.clientX - rect.left < rect.width / 2;
    gestureStartRef.current = {
      y: e.clientY,
      side: isLeft ? 'left' : 'right',
      startVal: isLeft ? brightness : volume,
    };
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    wakeControls();
    if (isLocked) return;
    const start = gestureStartRef.current;
    if (!start || e.buttons === 0) return;
    const deltaY = start.y - e.clientY;
    if (Math.abs(deltaY) < 8) return;

    const deltaRatio = deltaY / 220;
    if (start.side === 'left') {
      const next = Math.min(1.5, Math.max(0.25, start.startVal + deltaRatio));
      setBrightness(next);
      setGestureHud({ type: 'brightness', value: Math.round((next / 1.5) * 100) });
    } else {
      const next = Math.min(1, Math.max(0, start.startVal + deltaRatio));
      setVolume(next);
      setIsMuted(next === 0);
      if (videoRef.current) {
        videoRef.current.volume = next;
        videoRef.current.muted = next === 0;
      }
      setGestureHud({ type: 'volume', value: Math.round(next * 100) });
    }
  };

  const handlePointerUp = () => {
    gestureStartRef.current = null;
    if (gestureHud) {
      window.setTimeout(() => setGestureHud(null), 700);
    }
  };

  const handleSelectQuality = (qualId: string) => {
    setSelectedQualityOption(qualId);
    storageService.setPreferredQuality(qualId === 'auto' ? 'Auto' : qualId);
    setOpenMenu('none');

    if (!activeSource) return;

    const curPos = getAbsolutePlaybackPosition();
    if (curPos > 3) resumePositionRef.current = curPos;

    // Remember the original unmodified stream (including its native 'hls' or 'mp4' format)
    if (!qualityBaseSourceRef.current || qualityBaseSourceRef.current.id !== activeSource.id) {
      qualityBaseSourceRef.current = {
        id: activeSource.id,
        url: stripSeekParam(activeSource.url),
        format: activeSource.format,
        quality: activeSource.quality,
      };
    }

    const base = qualityBaseSourceRef.current;

    if (qualId === 'auto') {
      pendingQualityFallbackRef.current = null;
      qualityBaseSourceRef.current = null;
      if (base.url.includes('/api/torrent/stream')) {
        p2pBypassForSourceRef.current = activeSource.id;
      }
      const prepared = prepareSourceWithResume(
        {
          ...activeSource,
          url: base.url,
          format: base.format,
          quality: base.quality || 'Auto',
        },
        curPos
      );
      setStreamError(null);
      setIsBuffering(true);
      setActiveSource(prepared);
      showPlayerToast('Quality: Auto (Original)', 2200);
      return;
    }

    // 1. Prefer instant switch to another direct non-P2P mirror matching the requested quality
    const currentAudioNorm = (activeSource.audioLanguage || '').toLowerCase().trim();
    const matchesRequestedQual = (s: StreamSource) => {
      const hay = `${s.quality || ''} ${s.label || ''} ${s.url || ''}`.toLowerCase();
      return hay.includes(qualId.toLowerCase());
    };
    const directMirrors = sourcesRef.current.filter(
      (s) =>
        s.id !== activeSource.id &&
        s.format !== 'embed' &&
        s.format !== 'youtube' &&
        !s.url.includes('/api/torrent/stream') &&
        !s.url.includes('infoHash=') &&
        matchesRequestedQual(s)
    );
    const mirrorMatch =
      (currentAudioNorm
        ? directMirrors.find((s) => (s.audioLanguage || '').toLowerCase().trim() === currentAudioNorm)
        : undefined) || directMirrors[0];

    if (mirrorMatch) {
      pendingQualityFallbackRef.current = null;
      qualityBaseSourceRef.current = null;
      const prepared = prepareSourceWithResume(mirrorMatch, curPos);
      setStreamError(null);
      setIsBuffering(true);
      setActiveSource(prepared);
      showPlayerToast(`Switched to ${qualId.toUpperCase()}`, 2200);
      return;
    }

    // 2. Otherwise transcode via server proxy while preserving the active audio language
    const activeLang = (activeSource.audioLanguage || '').trim();
    const shouldPassLang = Boolean(activeLang && !/^(original|multi|dual)$/i.test(activeLang));
    let targetUrl = base.url;
    if (!targetUrl.includes('/api/stream-proxy') && !targetUrl.includes('/api/torrent/stream')) {
      targetUrl = `/api/stream-proxy?url=${encodeURIComponent(targetUrl)}&remux=1&quality=${qualId}`;
    } else {
      if (targetUrl.includes('/api/stream-proxy') && !/[?&]remux=/.test(targetUrl)) {
        const sep = targetUrl.includes('?') ? '&' : '?';
        targetUrl = `${targetUrl}${sep}remux=1`;
      }
      if (/[?&]quality=/.test(targetUrl)) {
        targetUrl = targetUrl.replace(/([?&]quality=)[^&]*/, `$1${qualId}`);
      } else {
        const sep = targetUrl.includes('?') ? '&' : '?';
        targetUrl = `${targetUrl}${sep}quality=${qualId}`;
      }
    }
    if (shouldPassLang) {
      if (/[?&]lang=/.test(targetUrl)) {
        targetUrl = targetUrl.replace(/([?&]lang=)[^&]*/, `$1${encodeURIComponent(activeLang)}`);
      } else {
        const sep = targetUrl.includes('?') ? '&' : '?';
        targetUrl = `${targetUrl}${sep}lang=${encodeURIComponent(activeLang)}`;
      }
    }
    // Append cache-buster so <video> always reloads immediately on quality change
    const qtSep = targetUrl.includes('?') ? '&' : '?';
    targetUrl = `${targetUrl.replace(/([?&])qt=\d+(?=&|$)/g, '$1').replace(/[?&]$/, '')}${qtSep}qt=${Date.now()}`;

    if (targetUrl.includes('/api/torrent/stream')) {
      try {
        const parsed = new URL(targetUrl, window.location.origin);
        const hash = (parsed.searchParams.get('infoHash') || '').toLowerCase();
        if (
          p2pStatus?.ready ||
          p2pStatus?.headReady ||
          (hash && readyTorrentHashesRef.current.has(hash))
        ) {
          p2pBypassForSourceRef.current = activeSource.id;
        }
      } catch {
        // Ignore URL parse issues
      }
    }

    // Server quality transcoding always outputs fragmented MP4, so update format from 'hls' -> 'mp4'
    // and mark pending fallback so scaling errors revert to Auto on the SAME server instead of jumping providers.
    pendingQualityFallbackRef.current = { sourceId: activeSource.id, qualId };
    const prepared = prepareSourceWithResume(
      {
        ...activeSource,
        url: targetUrl,
        format: 'mp4',
        quality: qualId.toUpperCase(),
      },
      curPos
    );
    setStreamError(null);
    setIsBuffering(true);
    setActiveSource(prepared);
    showPlayerToast(`Switching to ${qualId.toUpperCase()}...`, 2400);
  };

  const selectQualityLevel = (levelIndex: number) => {
    setSelectedHlsLevel(levelIndex);
    const chosenLabel =
      levelIndex === -1
        ? 'Auto'
        : hlsLevels.find((l) => l.index === levelIndex)?.label || '720p';
    storageService.setPreferredQuality(chosenLabel);
    setSelectedQualityOption(levelIndex === -1 ? 'auto' : normalizeQualityPresetId(chosenLabel));
    if (hlsRef.current) {
      hlsRef.current.nextLevel = levelIndex;
      hlsRef.current.loadLevel = levelIndex;
      hlsRef.current.currentLevel = levelIndex;
      showPlayerToast(levelIndex === -1 ? 'Quality: Auto (Adaptive)' : `Quality: ${chosenLabel}`, 2000);
    } else if (dashRef.current) {
      try {
        dashRef.current.updateSettings({
          streaming: {
            abr: {
              autoSwitchBitrate: {
                video: levelIndex === -1,
              },
            },
          },
        });
        if (levelIndex >= 0) {
          dashRef.current.setRepresentationForTypeByIndex('video', levelIndex, true);
        }
        showPlayerToast(levelIndex === -1 ? 'Quality: Auto (Adaptive)' : `Quality: ${chosenLabel}`, 2000);
      } catch {}
    }
    setOpenMenu('none');
  };

  const selectAudioTrack = (trackIndex: number) => {
    setSelectedAudioTrack(trackIndex);
    if (hlsRef.current) {
      hlsRef.current.audioTrack = trackIndex;
    } else if (dashRef.current) {
      try {
        const audioInfos = dashRef.current.getTracksFor('audio') || [];
        if (audioInfos[trackIndex]) {
          dashRef.current.setCurrentTrack(audioInfos[trackIndex]);
        }
      } catch {}
    } else if (videoRef.current) {
      const nativeTracks = (
        videoRef.current as HTMLVideoElement & {
          audioTracks?: ArrayLike<{ enabled: boolean }>;
        }
      ).audioTracks;
      if (nativeTracks) {
        for (let i = 0; i < nativeTracks.length; i += 1) {
          nativeTracks[i].enabled = i === trackIndex;
        }
      }
    }
    setOpenMenu('none');
  };

  const changeSpeed = (rate: number) => {
    setPlaybackRate(rate);
    if (videoRef.current) {
      videoRef.current.playbackRate = rate;
    }
    setOpenMenu('none');
  };

  const displayTime = seekPreviewTime ?? currentTime;
  const timelineDuration =
    effectiveDuration > 0 && effectiveDuration + 0.5 >= displayTime
      ? effectiveDuration
      : knownRuntimeSeconds > 0 && knownRuntimeSeconds + 0.5 >= displayTime
      ? knownRuntimeSeconds
      : 0;
  const sliderMax = timelineDuration > 0 ? timelineDuration : Math.max(displayTime, bufferedEnd, 1);
  const progressPct = sliderMax > 0 ? Math.min(100, (displayTime / sliderMax) * 100) : 0;
  const bufferedPct = sliderMax > 0 ? Math.min(100, (bufferedEnd / sliderMax) * 100) : 0;
  const displayEndClock = timelineDuration > 0 ? formatClock(timelineDuration) : '--:--';

  // Unified available audio languages (embedded HLS tracks, remux multi-audio tracks, and multi-language streams)
  const unifiedLanguageOptions = useMemo(() => {
    const list: {
      id: string;
      label: string;
      type: 'hls-track' | 'remux-lang' | 'source-lang';
      trackIndex?: number;
      targetLang?: string;
      isActive: boolean;
    }[] = [];

    const seenLabels = new Set<string>();

    // 1. Embedded HLS tracks on current stream (if multiple tracks exist)
    if (hlsAudioTracks.length > 1) {
      hlsAudioTracks.forEach((t) => {
        const cleanLabel = t.label.trim();
        seenLabels.add(cleanLabel.toLowerCase());
        list.push({
          id: `hls-${t.index}`,
          label: cleanLabel,
          type: 'hls-track',
          trackIndex: t.index,
          isActive: selectedAudioTrack === t.index,
        });
      });
    }

    // 2. Individual selectable tracks inside a remuxed multi-audio stream (e.g. 4KHDHub Hindi + Tamil + Telugu + English)
    const isRemuxStream = Boolean(
      activeSource?.url.includes('remux=1') &&
        (activeSource.url.includes('/api/stream-proxy') || activeSource.url.includes('/api/torrent/stream'))
    );
    if (isRemuxStream && hlsAudioTracks.length <= 1 && activeSource?.audioLanguage) {
      const remuxParts = activeSource.audioLanguage
        .split(/[+/|,]/)
        .map((p) => p.replace(/\(.*?\)/g, '').trim())
        .filter((p) => Boolean(p) && !/multi|dual|original|\d+\s*more/i.test(p));

      if (remuxParts.length > 1) {
        let currentRemuxLang = '';
        try {
          const parsedUrl = new URL(activeSource.url, window.location.origin);
          currentRemuxLang = (parsedUrl.searchParams.get('lang') || '').toLowerCase();
        } catch {}

        remuxParts.forEach((part, idx) => {
          const lower = part.toLowerCase();
          const isMatched =
            currentRemuxLang === lower ||
            (idx === 0 && (!currentRemuxLang || currentRemuxLang.includes('+') || currentRemuxLang.includes('multi')));
          seenLabels.add(lower);
          list.push({
            id: `remux-${lower}`,
            label: `${part} (Track)`,
            type: 'remux-lang',
            targetLang: part,
            isActive: isMatched,
          });
        });
      }
    }

    // 3. Multi-language stream variants across other available servers
    const availableLangs = Array.from(
      new Set(
        sources
          .map((s) => (s.audioLanguage || '').trim())
          .filter((l) => Boolean(l) && l.toLowerCase() !== 'original')
      )
    );

    availableLangs.forEach((lang) => {
      const lower = lang.toLowerCase();
      if (!seenLabels.has(lower)) {
        seenLabels.add(lower);
        const isCurrent =
          (activeSource?.audioLanguage || '').toLowerCase() === lower;
        list.push({
          id: `src-lang-${lower}`,
          label: lang,
          type: 'source-lang',
          targetLang: lang,
          isActive: isCurrent && hlsAudioTracks.length <= 1 && !list.some((item) => item.type === 'remux-lang' && item.isActive),
        });
      }
    });

    // 4. Fallback if no specific language tag was parsed
    if (list.length === 0) {
      const cur = activeSource?.audioLanguage || 'Original';
      list.push({
        id: 'cur-lang',
        label: cur,
        type: 'source-lang',
        targetLang: cur,
        isActive: true,
      });
    }

    return list;
  }, [hlsAudioTracks, sources, selectedAudioTrack, activeSource]);

  const currentLanguageDisplay = useMemo(() => {
    const active = unifiedLanguageOptions.find((opt) => opt.isActive);
    if (active) return active.label.replace(/\s*\(Track\)$/, '');
    if (hlsAudioTracks.length > 1 && hlsAudioTracks[selectedAudioTrack]) {
      return hlsAudioTracks[selectedAudioTrack].label;
    }
    return activeSource?.audioLanguage || 'Language';
  }, [unifiedLanguageOptions, hlsAudioTracks, selectedAudioTrack, activeSource]);

  const handleSelectLanguage = (opt: (typeof unifiedLanguageOptions)[number]) => {
    userLockedLanguageRef.current = true;
    const curAbsTime = getAbsolutePlaybackPosition();
    if (curAbsTime > 3) {
      resumePositionRef.current = curAbsTime;
    }

    if (opt.type === 'hls-track' && typeof opt.trackIndex === 'number') {
      selectAudioTrack(opt.trackIndex);
    } else if (opt.type === 'remux-lang' && opt.targetLang && activeSource) {
      const nextUrl = activeSource.url.includes('lang=')
        ? activeSource.url.replace(/([?&]lang=)[^&]*/i, `$1${encodeURIComponent(opt.targetLang)}`)
        : `${activeSource.url}&lang=${encodeURIComponent(opt.targetLang)}`;
      const updatedSource = prepareSourceWithResume(
        { ...activeSource, url: nextUrl },
        curAbsTime
      );
      setSources((prev) => prev.map((s) => (s.id === activeSource.id ? updatedSource : s)));
      setActiveSource(updatedSource);
    } else if (opt.targetLang) {
      const best =
        selectMostCompatibleSource(sources, failedSourceIdsRef.current, opt.targetLang) ||
        sources.find(
          (s) => (s.audioLanguage || '').toLowerCase() === opt.targetLang?.toLowerCase()
        );
      if (best && best.id !== activeSource?.id) {
        qualityBaseSourceRef.current = null;
        pendingQualityFallbackRef.current = null;
        setSelectedQualityOption('auto');
        setActiveSource(prepareSourceWithResume(best, curAbsTime));
      }
    }
    setOpenMenu('none');
  };

  // Filtered Sources Drawer datasets
  const nonTrailerSources = useMemo(
    () => sources.filter((s) => s.format !== 'youtube'),
    [sources]
  );
  const drawerLanguages = useMemo(
    () => getAvailableLanguages(nonTrailerSources),
    [nonTrailerSources]
  );
  const filteredDrawerSources = useMemo(() => {
    return sources
      .filter((s) => {
        if (!matchesSourceTypeFilter(s, drawerTypeFilter)) return false;
        if (drawerLanguageFilter !== 'All') {
          const tags = extractLanguageTags(s.audioLanguage);
          if (!tags.includes(drawerLanguageFilter)) return false;
        }
        if (!matchesQualityFilter(s, drawerQualityFilter)) return false;
        return true;
      })
      .sort((a, b) => {
        const aPlavio = isPlavioHdSource(a);
        const bPlavio = isPlavioHdSource(b);
        if (aPlavio !== bPlavio) return aPlavio ? -1 : 1;
        return 0;
      });
  }, [sources, drawerTypeFilter, drawerLanguageFilter, drawerQualityFilter]);

  const hasDrawerFilter =
    drawerTypeFilter !== 'all' ||
    drawerLanguageFilter !== 'All' ||
    drawerQualityFilter !== 'all';

  const resetDrawerFilters = () => {
    setDrawerTypeFilter('all');
    setDrawerLanguageFilter('All');
    setDrawerQualityFilter('all');
  };

  const isPlayFySplit = isLive && !isFullscreen;

  const formatPlayFyDate = (ms?: number) => {
    if (!ms || !Number.isFinite(ms)) return { timeStr: 'LIVE', dateStr: 'Today' };
    const d = new Date(ms);
    const hours24 = d.getHours();
    const ampm = hours24 >= 12 ? 'pm' : 'am';
    const h12 = String(hours24 % 12 || 12).padStart(2, '0');
    const mins = String(d.getMinutes()).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const yyyy = d.getFullYear();
    return { timeStr: `${h12}:${mins} ${ampm}`, dateStr: `${dd}/${mm}/${yyyy}` };
  };

  const matchTimerMeta = (() => {
    const startMs = activeLiveEvent?.startTimeMs;
    if (!startMs || !Number.isFinite(startMs)) {
      return { label: 'Match Started', value: 'LIVE' };
    }
    const diffSec = Math.floor(Math.abs(liveClockNowMs - startMs) / 1000);
    const hrs = Math.floor(diffSec / 3600);
    const mins = Math.floor((diffSec % 3600) / 60);
    const secs = diffSec % 60;
    const formatted =
      hrs > 0
        ? `${String(hrs).padStart(2, '0')}:${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`
        : `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
    return {
      label: liveClockNowMs >= startMs ? 'Match Started' : 'Starts In',
      value: formatted,
    };
  })();

  return (
    <div
      ref={containerRef}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onClick={wakeControls}
      style={
        {
          '--player-accent': accent.hex,
          '--player-accent-glow': `rgba(${accent.glowRgb}, 0.36)`,
        } as React.CSSProperties
      }
      className={
        isPlayFySplit
          ? 'fixed inset-0 z-50 bg-[#09111E] select-none flex flex-col items-center overflow-hidden'
          : 'fixed inset-0 z-50 bg-black select-none flex items-center justify-center overflow-hidden'
      }
    >
      {(activeSource?.format === 'youtube' && !isBengaliSession) || activeSource?.format === 'embed' ? (
        <div className="relative h-full w-full flex flex-col bg-black">
          {/* Top Bar */}
          <div className="absolute top-0 inset-x-0 z-30 bg-gradient-to-b from-black/90 via-black/50 to-transparent px-4 sm:px-6 pt-4 pb-8 flex items-center justify-between gap-4">
            <div className="flex items-center gap-3 min-w-0">
              <button
                type="button"
                onClick={handleClose}
                aria-label="Close player"
                className="ui-tactile min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl bg-black/55 hover:bg-white/20 border border-white/25 text-white shrink-0"
              >
                <ArrowLeft className="h-5 w-5" />
              </button>
              <div className="min-w-0">
                <h2 className="font-display text-base sm:text-lg font-semibold text-white truncate">
                  {session.title}
                </h2>
                <p className="text-xs text-slate-300 truncate">
                  {activeSource.audioLanguage ? `Audio: ${activeSource.audioLanguage}` : (session.subtitle || 'HD Stream')}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              {!isLive && (
                <button
                  type="button"
                  onClick={() => setOpenMenu(openMenu === 'sources' ? 'none' : 'sources')}
                  aria-label="Open stream sources"
                  className={`min-h-[40px] px-3 rounded-xl border text-xs font-semibold inline-flex items-center gap-1.5 transition-colors ${
                    openMenu === 'sources'
                      ? 'text-white border-transparent shadow-md'
                      : 'bg-white/10 hover:bg-white/20 border-white/20 text-white'
                  }`}
                  style={openMenu === 'sources' ? { backgroundColor: accent.hex } : undefined}
                >
                  {sources.length === 0 && isResolvingStreams ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" />
                      <span>Finding...</span>
                    </>
                  ) : (
                    <>
                      <Server className="h-4 w-4" />
                      <span>
                        {activeSource
                          ? `${getShortProviderName(activeSource)} · ${sources.length}`
                          : `Sources (${sources.length})`}
                      </span>
                    </>
                  )}
                </button>
              )}

              {unifiedLanguageOptions.length > 1 && (
                <div className="relative">
                  <button
                    type="button"
                    onClick={() => setOpenMenu(openMenu === 'language' ? 'none' : 'language')}
                    className="min-h-[40px] px-3.5 rounded-xl bg-white/10 hover:bg-white/20 border border-white/20 text-xs font-semibold text-white flex items-center gap-2"
                  >
                    <Languages className="h-4 w-4" />
                    <span>{currentLanguageDisplay}</span>
                  </button>

                  {openMenu === 'language' && (
                    <div className="ui-pop absolute right-0 top-12 w-64 rounded-2xl liquid-glass-strong p-2 space-y-1 shadow-2xl z-40 max-h-80 overflow-y-auto">
                      <p className="px-3 py-1.5 text-[11px] font-semibold text-slate-400 uppercase tracking-wider">
                        Audio Language
                      </p>
                      {unifiedLanguageOptions.map((opt) => (
                        <button
                          key={opt.id}
                          type="button"
                          onClick={() => handleSelectLanguage(opt)}
                          className={`w-full text-left px-3.5 py-2.5 rounded-xl text-xs font-medium flex items-center justify-between transition-colors ${
                            opt.isActive
                              ? 'text-white font-semibold shadow-md'
                              : 'text-slate-200 hover:bg-white/10'
                          }`}
                          style={opt.isActive ? { backgroundColor: accent.hex } : undefined}
                        >
                          <span>{opt.label}</span>
                          {opt.isActive && <Check className="h-4 w-4 text-white" />}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>

          {activeSource.format === 'youtube' && !isBengaliSession ? (
            <iframe
              src={activeSource.url}
              title={session.title}
              allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen"
              allowFullScreen
              className="w-full h-full border-0 bg-black"
            />
          ) : (
            <div className="relative flex-1 flex items-center justify-center p-6 bg-zinc-950 overflow-hidden">
              {(session.backdropPath || session.fallbackBackdrop || session.posterPath || session.fallbackPoster) && (
                <img
                  src={
                    session.backdropPath
                      ? `https://image.tmdb.org/t/p/w1280${session.backdropPath}`
                      : session.fallbackBackdrop ||
                        (session.posterPath ? `https://image.tmdb.org/t/p/w780${session.posterPath}` : session.fallbackPoster)
                  }
                  alt=""
                  className="absolute inset-0 h-full w-full object-cover opacity-18 scale-105 pointer-events-none"
                />
              )}
              <div className="ui-enter relative z-10 max-w-md w-full rounded-3xl liquid-glass-strong border border-white/15 p-6 text-center space-y-4 shadow-2xl">
                <div className="mx-auto h-12 w-12 rounded-2xl bg-white/10 border border-white/15 flex items-center justify-center text-white">
                  <ExternalLink className="h-5 w-5" />
                </div>
                <div className="space-y-1.5">
                  <h3 className="text-base sm:text-lg font-semibold text-white">
                    External Site Blocks In-App Frame
                  </h3>
                  <p className="text-xs sm:text-sm text-slate-300 leading-relaxed">
                    <span className="font-medium text-white">This server</span> sets browser security headers (<code className="text-slate-200">X-Frame-Options</code>) that prevent playback inside an embedded frame. Open it directly in your browser or switch to a direct HLS/MP4 server.
                  </p>
                </div>

                <div className="flex flex-wrap items-center justify-center gap-2.5 pt-1">
                  <a
                    href={activeSource.url}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="min-h-[44px] px-5 py-2.5 rounded-xl text-white text-xs sm:text-sm font-semibold shadow-xl inline-flex items-center gap-2 transition-transform active:scale-95"
                    style={{ backgroundColor: accent.hex }}
                  >
                    <span>Open in External Tab</span>
                    <ExternalLink className="h-4 w-4" />
                  </a>

                  {sources.some((s) => s.id !== activeSource.id) && (
                    <button
                      type="button"
                      onClick={() => {
                        const curPos = getAbsolutePlaybackPosition();
                        const nextDirect =
                          sources.find((s) => s.id !== activeSource.id && (s.format === 'hls' || s.format === 'mp4')) ||
                          sources.find((s) => s.id !== activeSource.id);
                        if (nextDirect) setActiveSource(prepareSourceWithResume(nextDirect, curPos));
                      }}
                      className="min-h-[44px] px-4 py-2.5 rounded-xl bg-white/10 hover:bg-white/20 border border-white/20 text-white text-xs sm:text-sm font-medium inline-flex items-center gap-2 transition-colors"
                    >
                      <Play className="h-4 w-4" />
                      <span>Continue</span>
                    </button>
                  )}

                  {!isLive && (
                    <button
                      type="button"
                      onClick={() => setOpenMenu('sources')}
                      className="min-h-[44px] px-4 py-2.5 rounded-xl bg-white/10 hover:bg-white/20 border border-white/20 text-white text-xs sm:text-sm font-medium inline-flex items-center gap-2 transition-colors"
                    >
                      <Server className="h-4 w-4" />
                      <span>Switch Server ({sources.length})</span>
                    </button>
                  )}
                </div>
              </div>
            </div>
          )}
        </div>
      ) : (
        <>
          <div
            className={
              isPlayFySplit
                ? 'relative w-full max-w-4xl aspect-video shrink-0 bg-black flex items-center justify-center overflow-hidden'
                : 'relative h-full w-full flex items-center justify-center overflow-hidden'
            }
          >
            {/* Video Element with Brightness filter */}
            <video
              ref={videoRef}
              playsInline
              preload="auto"
              crossOrigin={
              !isLive &&
              subtitles.length > 0 &&
              Boolean(activeSource?.url.startsWith('/api/') || activeSource?.url.startsWith('blob:'))
                ? 'anonymous'
                : undefined
            }
            style={{ filter: `brightness(${brightness})` }}
            className={`h-full w-full touch-none ${videoFit === 'cover' ? 'object-cover' : 'object-contain'}`}
            onClick={(e) => {
              e.stopPropagation();
              if (isLocked) {
                wakeControls();
                return;
              }
              if (openMenu !== 'none') {
                setOpenMenu('none');
                return;
              }
              if (!showControls) {
                wakeControls();
              } else {
                togglePlayPause();
              }
            }}
            onLoadedData={(e) => {
              if (e.currentTarget.readyState >= 3) {
                setIsBuffering(false);
              }
              tryApplyResumeSeek(e.currentTarget);
            }}
            onCanPlay={(e) => {
              setIsBuffering(false);
              tryApplyResumeSeek(e.currentTarget);
            }}
            onCanPlayThrough={(e) => {
              setIsBuffering(false);
              tryApplyResumeSeek(e.currentTarget);
            }}
            onSeeked={(e) => {
              const absCur = seekOffsetSecondsRef.current + (e.currentTarget.currentTime || 0);
              const pendingUser = pendingUserSeekRef.current;
              if (pendingUser) {
                if (Math.abs(absCur - pendingUser.target) <= 4) {
                  pendingUserSeekRef.current = null;
                } else if (
                  !isLive &&
                  pendingUser.target > 12 &&
                  absCur <= 12 &&
                  !isServerRemuxUrl(activeSource?.url) &&
                  activeSource &&
                  activeSource.format !== 'hls' &&
                  activeSource.format !== 'dash'
                ) {
                  const rescueTarget = pendingUser.target;
                  pendingUserSeekRef.current = { target: rescueTarget, startedAt: Date.now() };
                  resumePositionRef.current = rescueTarget;
                  if (tryAutoRemuxUpgrade(activeSource)) {
                    return;
                  }
                }
              }
              if (
                pendingResumeTargetRef.current > 3 &&
                Math.abs(absCur - pendingResumeTargetRef.current) <= 4
              ) {
                pendingResumeTargetRef.current = 0;
                resumeSeekAttemptsRef.current = 0;
              }
            }}
            onError={(e) => {
              if (hlsActiveRef.current || dashActiveRef.current) return;
              const video = e.currentTarget;
              if (!video.getAttribute('src')) return;
              if (tryAutoRemuxUpgrade(activeSource)) return;

              // If movie was already playing, attempt in-place reload before failing over
              if (!isLive && hasPlayedFramesRef.current && movieErrorRecoveryCountRef.current < 2) {
                movieErrorRecoveryCountRef.current += 1;
                const cur = getAbsolutePlaybackPosition();
                if (cur > 3) {
                  resumePositionRef.current = cur;
                }
                setIsBuffering(true);
                showPlayerToast('Connection dropped · Reconnecting stream...', 2000);
                if (activeSource && isServerRemuxUrl(activeSource.url)) {
                  setActiveSource(prepareSourceWithResume(activeSource, cur));
                } else {
                  pendingResumeTargetRef.current = cur;
                  resumeSeekAttemptsRef.current = 0;
                  setReloadTick((t) => t + 1);
                }
                return;
              }

              handlePlaybackFailure(
                activeSource,
                isLive
                  ? 'Playback error loading this live stream. Click Continue to retry or switch channels.'
                  : 'Unable to play this stream directly in the browser.'
              );
            }}
            onWaiting={() => {
              setIsBuffering(true);
            }}
            onPlaying={(e) => {
              const video = e.currentTarget;
              tryApplyResumeSeek(video);
              hasPlayedFramesRef.current = true;
              pendingQualityFallbackRef.current = null;
              setHasFirstFrame(true);
              setIsBuffering(false);
              setIsPlaying(true);
              wakeControls();
              if (isLive && session.liveChannel) {
                const playingCh = liveFeedsList[activeLiveFeedIdx] || session.liveChannel;
                if (playingCh?.id) {
                  markChannelHealth(playingCh.id, true);
                }
              }
              const absCur = seekOffsetSecondsRef.current + (video.currentTime || 0);
              if (!isLive && activeSource) {
                const dur = effectiveDuration > 0 ? effectiveDuration : video.duration;
                captureWorkingProviderAndMoment(activeSource, absCur, dur);
              }
              if (
                !isLive &&
                initialResumeToastTargetRef.current > 5 &&
                !resumedToastShownRef.current &&
                (absCur > 5 || seekOffsetSecondsRef.current > 5)
              ) {
                resumedToastShownRef.current = true;
                const noticeSec = Math.floor(initialResumeToastTargetRef.current);
                setResumedNoticeTime(noticeSec);
                window.setTimeout(() => {
                  setResumedNoticeTime((cur) => (cur === noticeSec ? null : cur));
                }, 6000);
              }
            }}
            onPause={(e) => {
              setIsPlaying(false);
              const cur = getAbsolutePlaybackPosition();
              const dur = effectiveDuration > 0 ? effectiveDuration : e.currentTarget.duration;
              if (cur >= 3) {
                resumePositionRef.current = cur;
                persistProgress(cur, dur);
              }
            }}
            onEnded={(e) => {
              if (isLive) return;
              const video = e.currentTarget;
              const cur = Math.max(
                seekOffsetSecondsRef.current + (video.currentTime || 0),
                resumePositionRef.current
              );
              const dur = effectiveDuration > 0 ? effectiveDuration : knownRuntimeRef.current;
              // A movie/episode doesn't legitimately finish if it stopped early or if duration was unknown but playback was well underway
              const isLegitimateEnd = dur > 60 && cur >= dur - 20;
              const isPremature = cur > 15 && !isLegitimateEnd;

              if (isPremature) {
                // Stream connection dropped mid-video; auto-recover from exact stopped timestamp
                resumePositionRef.current = cur;
                persistProgress(cur, dur > 0 ? dur : 0);
                if (activeSource && prematureReconnectCountRef.current < 4) {
                  prematureReconnectCountRef.current += 1;
                  setIsBuffering(true);
                  showPlayerToast('Stream interrupted · Reconnecting...', 2000);
                  if (isServerRemuxUrl(activeSource.url)) {
                    setActiveSource(prepareSourceWithResume(activeSource, cur));
                  } else {
                    pendingResumeTargetRef.current = cur;
                    resumeSeekAttemptsRef.current = 0;
                    setReloadTick((t) => t + 1);
                  }
                  return;
                }
                if (activeSource) {
                  handlePlaybackFailure(activeSource, 'Stream disconnected mid-playback.');
                  return;
                }
              }
              setIsPlaying(false);
            }}
            onTimeUpdate={() => {
              const video = videoRef.current;
              if (!video) return;
              const rawTime = video.currentTime || 0;
              const computedCurrent = seekOffsetSecondsRef.current + rawTime;
              if (Math.abs(rawTime - lastKnownVideoCurTimeRef.current) >= 0.04) {
                lastKnownVideoCurTimeRef.current = rawTime;
                lastTimeAdvancementMsRef.current = Date.now();
                inPlaceStallRecoveredRef.current = false;
                setIsBuffering(false);
                if (Date.now() - lastHealthyPlaybackResetMsRef.current >= 15000) {
                  lastHealthyPlaybackResetMsRef.current = Date.now();
                  prematureReconnectCountRef.current = 0;
                  movieErrorRecoveryCountRef.current = 0;
                  if (activeSource) {
                    movieInPlaceRecoveryMapRef.current.delete(activeSource.id);
                  }
                }
              }

              const pendingUser = pendingUserSeekRef.current;
              const waitingForUserSeek =
                !isLive &&
                pendingUser !== null &&
                Date.now() - pendingUser.startedAt < 4500 &&
                (video.seeking || Math.abs(computedCurrent - pendingUser.target) > 4);

              if (pendingUser && !waitingForUserSeek && Math.abs(computedCurrent - pendingUser.target) <= 4) {
                pendingUserSeekRef.current = null;
              }

              // Protect saved resume or explicit user scrub timestamp against stale 0:00 / 0:10 timeupdate events before seek completes
              if (waitingForUserSeek) {
                resumePositionRef.current = pendingUser.target;
              } else if (
                !isLive &&
                pendingResumeTargetRef.current > 3 &&
                seekOffsetSecondsRef.current === 0
              ) {
                if (Math.abs(rawTime - pendingResumeTargetRef.current) <= 4) {
                  pendingResumeTargetRef.current = 0;
                  resumeSeekAttemptsRef.current = 0;
                  resumePositionRef.current = computedCurrent;
                } else if (rawTime < 3) {
                  tryApplyResumeSeek(video);
                  return;
                } else {
                  resumePositionRef.current = computedCurrent;
                }
              } else if (
                !isLive &&
                !pendingUser &&
                resumePositionRef.current > 15 &&
                computedCurrent < 3 &&
                rawTime < 3
              ) {
                // Unexpected jump back to 0:00 mid-movie without a user seek — restore saved timestamp immediately
                pendingResumeTargetRef.current = resumePositionRef.current;
                resumeSeekAttemptsRef.current = 0;
                tryApplyResumeSeek(video);
                return;
              } else {
                resumePositionRef.current = computedCurrent;
              }

              if (activeSubtitleId !== 'off' && seekOffsetSecondsRef.current > 0) {
                const tracks = Array.from(video.textTracks);
                const tTrack = tracks.find((t) => t.id === activeSubtitleId);
                if (tTrack) {
                  syncOffsetCueText(tTrack, seekOffsetSecondsRef.current, rawTime);
                }
              }

              const now = performance.now();
              if (now - lastUiTimeUpdateRef.current >= 250) {
                lastUiTimeUpdateRef.current = now;
                setIsBuffering(false);
                if (seekPreviewTimeRef.current === null && !waitingForUserSeek) {
                  setCurrentTime(computedCurrent);
                }
                if (video.buffered.length > 0) {
                  setBufferedEnd(
                    seekOffsetSecondsRef.current + video.buffered.end(video.buffered.length - 1)
                  );
                }
                // Pick up late-growing finite stream duration when durationchange does not fire
                const finiteVideoDur =
                  Number.isFinite(video.duration) && video.duration > 0 ? video.duration : 0;
                if (finiteVideoDur > 0) {
                  applyReportedDuration(finiteVideoDur, {
                    isAbsoluteFullDuration: !isServerRemuxUrl(activeSourceUrlRef.current),
                  });
                } else {
                  const seekableEnd =
                    video.seekable && video.seekable.length > 0
                      ? video.seekable.end(video.seekable.length - 1)
                      : 0;
                  if (Number.isFinite(seekableEnd) && seekableEnd >= 90) {
                    applyReportedDuration(seekableEnd, { isSeekableRange: true });
                  }
                }
              }
            }}
            onDurationChange={() => {
              const video = videoRef.current;
              if (video && Number.isFinite(video.duration) && video.duration > 0) {
                applyReportedDuration(video.duration, {
                  isAbsoluteFullDuration: !isServerRemuxUrl(activeSourceUrlRef.current),
                });
              }
              tryApplyResumeSeek(video);
            }}
          >
        {subtitles.map((sub, idx) => {
          const srcUrl = resolvedSubUrls[sub.id];
          if (!srcUrl) return null;
          return (
            <track
              key={`${sub.id}-${idx}`}
              id={sub.id}
              kind="subtitles"
              src={resolveApiUrl(srcUrl)}
              srcLang={sub.language}
              label={sub.label}
            />
          );
        })}
      </video>

      {/* Custom Crisp Cinema Subtitle Overlay */}
      {activeCueText && (
        <div className="pointer-events-none absolute bottom-24 sm:bottom-28 inset-x-4 flex justify-center z-20">
          <p className="px-4 py-1.5 rounded-lg bg-black/80 text-white text-sm sm:text-lg font-medium text-center max-w-2xl whitespace-pre-line shadow-lg">
            {activeCueText}
          </p>
        </div>
      )}

      {/* Keep the player visible while providers are discovered. Only P2P prebuffering
          needs a blocking HUD because it has a measurable swarm wait. */}
      {!hasFirstFrame &&
        !streamError &&
        !isLive &&
        openMenu === 'none' &&
        isActiveP2PTorrent &&
        p2pAttachUrl !== activeSource?.url && (
          <CinemaPrebufferHUD
            mode={isActiveP2PTorrent ? 'p2p' : 'resolving'}
            session={session}
            status={p2pStatus}
            activeSource={activeSource}
            accentHex={accent.hex}
            onCancel={handleClose}
            onSwitchServer={
              sources.length > 1
                ? () => {
                    wakeControls();
                    setOpenMenu('sources');
                  }
                : undefined
            }
            onContinueAnyway={
              isActiveP2PTorrent && activeSource
                ? () => {
                    p2pBypassForSourceRef.current = activeSource.id;
                    setP2pBypassTick((t) => t + 1);
                  }
                : undefined
            }
            hasAlternativeSources={sources.length > 1}
          />
        )}

      {/* Tap-to-Unmute prompt if browser/WebView enforced muted autoplay */}
      {showUnmutePrompt && isMuted && !streamError && (
        <button
          type="button"
          onClick={(e) => {
            e.stopPropagation();
            const v = videoRef.current;
            if (v) {
              v.muted = false;
              v.volume = volumeRef.current || 1;
            }
            isMutedRef.current = false;
            setIsMuted(false);
            setShowUnmutePrompt(false);
          }}
          className="ui-pop ui-tactile player-interactive absolute top-20 left-1/2 -translate-x-1/2 z-30 px-4 py-2 rounded-full bg-black/85 hover:bg-black/95 border border-white/25 text-xs font-semibold text-white flex items-center gap-2 shadow-2xl"
        >
          <VolumeX className="h-4 w-4 text-amber-400" />
          <span>Audio Muted · Tap to Unmute</span>
        </button>
      )}

      {/* Live Backup Feed Auto-Failover Toast */}
      {liveSwitchToast && !streamError && (
        <div className="ui-pop pointer-events-none absolute top-16 left-1/2 -translate-x-1/2 z-30 px-4 py-1.5 rounded-full bg-[#0E121C]/95 border border-white/15 text-xs font-semibold text-amber-300 shadow-xl">
          {liveSwitchToast}
        </div>
      )}

      {/* Resumed Playback Position Toast */}
      {resumedNoticeTime !== null && !streamError && !isLive && (
        <div
          onClick={(e) => e.stopPropagation()}
          className="ui-pop player-interactive absolute top-20 left-1/2 -translate-x-1/2 z-30 flex items-center gap-3 px-4 py-2 rounded-2xl bg-[#0E121C]/95 border border-white/15 shadow-2xl max-w-[92vw]"
        >
          <span className="text-xs font-medium text-slate-200 whitespace-nowrap">
            Resumed from{' '}
            <span className="font-mono-tabular font-bold text-white">
              {formatClock(resumedNoticeTime)}
            </span>
          </span>
          <button
            type="button"
            onClick={() => seekToSeconds(0)}
            className="ui-tactile px-2.5 py-1 rounded-lg bg-white/15 hover:bg-white/25 text-[11px] font-semibold text-white whitespace-nowrap"
          >
            Start Over
          </button>
          <button
            type="button"
            onClick={() => setResumedNoticeTime(null)}
            aria-label="Dismiss resume notice"
            className="ui-tactile p-1 rounded-lg text-slate-400 hover:text-white"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      )}

      {/* Isolated Left Rewind Seek Feedback (-Xs) */}
      {leftSeekFeedback && !streamError && (
        <div
          key={`left-${leftSeekFeedback.key}`}
          className="ui-seek-left pointer-events-none absolute top-1/2 left-[8%] sm:left-[14%] -translate-y-1/2 z-30 px-4 py-2.5 rounded-2xl bg-[#0E121C]/92 border border-white/15 flex items-center gap-2 text-xs font-mono-tabular font-bold text-white shadow-2xl"
        >
          <RotateCcw className="h-4 w-4 text-white" />
          <span>-{leftSeekFeedback.amount}s</span>
        </div>
      )}

      {/* Isolated Right Forward Seek Feedback (+Xs) */}
      {rightSeekFeedback && !streamError && (
        <div
          key={`right-${rightSeekFeedback.key}`}
          className="ui-seek-right pointer-events-none absolute top-1/2 right-[8%] sm:right-[14%] -translate-y-1/2 z-30 px-4 py-2.5 rounded-2xl bg-[#0E121C]/92 border border-white/15 flex items-center gap-2 text-xs font-mono-tabular font-bold text-white shadow-2xl"
        >
          <span>+{rightSeekFeedback.amount}s</span>
          <RotateCw className="h-4 w-4 text-white" />
        </div>
      )}

      {/* Compact Rebuffering Indicator (P2P & Live TV only — non-P2P providers stream directly without buffering spinner) */}
      {(isActiveP2PTorrent || isLive) &&
        ((hasFirstFrame && isBuffering) || (isLive && !hasFirstFrame && (isResolvingLiveFeed || isBuffering))) &&
        !streamError &&
        (!isActiveP2PTorrent || p2pAttachUrl === activeSource?.url) && (
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center z-20">
            <Material3Loader size={48} color={accent.hex} showContainer />
          </div>
        )}

      {/* Swipe Gesture HUD (Brightness / Volume) */}
      {gestureHud && (
        <div className="ui-pop pointer-events-none absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 z-30 px-5 py-3.5 rounded-2xl bg-[#0E121C]/92 border border-white/15 flex items-center gap-3 shadow-2xl">
          {gestureHud.type === 'brightness' ? (
            <Sun className="h-5 w-5 text-amber-400" />
          ) : (
            <Volume2 className="h-5 w-5 text-[#3B82F6]" />
          )}
          <div className="w-28 h-1.5 rounded-full bg-white/20 overflow-hidden">
            <div
              className="h-full bg-white rounded-full"
              style={{ width: `${gestureHud.value}%` }}
            />
          </div>
          <span className="text-xs font-mono-tabular text-white w-9 text-right">
            {gestureHud.value}%
          </span>
        </div>
      )}

      {/* Stream Error Overlay with recovery, Next Channel, Copy URL, and Exit */}
      {streamError && (
        <div className="absolute inset-0 z-30 flex items-center justify-center bg-black/85 p-5">
          <div
            className="ui-enter max-w-md w-full rounded-3xl border border-white/15 p-6 text-center space-y-4 shadow-[0_24px_80px_rgba(0,0,0,0.85)]"
            style={{
              background:
                'linear-gradient(180deg, rgba(22, 26, 38, 0.9) 0%, rgba(10, 13, 22, 0.95) 100%)',
            }}
          >
            <div className="mx-auto h-12 w-12 rounded-2xl bg-white/[0.08] border border-white/15 flex items-center justify-center">
              <Server className="h-5 w-5 text-slate-200" />
            </div>
            <div className="space-y-1.5">
              <p className="font-display text-lg font-bold text-white">Stream Unavailable</p>
              <p className="text-xs sm:text-sm text-slate-300 leading-relaxed">
                {streamError}
              </p>
            </div>
            <div className="flex flex-wrap items-center justify-center gap-2.5 pt-1">
              <button
                type="button"
                onClick={() => {
                  p2pBypassForSourceRef.current = null;
                  if (isLive) {
                    const currentFeedUrl = liveFeedsList[activeLiveFeedIdx]?.streamUrl;
                    if (currentFeedUrl) {
                      failedLiveUrlsRef.current.add(currentFeedUrl);
                    }
                    const nextUntriedFeedIdx = liveFeedsList.findIndex(
                      (feed, idx) =>
                        idx !== activeLiveFeedIdx && !failedLiveUrlsRef.current.has(feed.streamUrl)
                    );
                    if (nextUntriedFeedIdx >= 0) {
                      setStreamError(null);
                      setIsBuffering(true);
                      setActiveLiveFeedIdx(nextUntriedFeedIdx);
                      setLiveFeedModeTick((t) => t + 1);
                      return;
                    }
                    if (liveChannels.length > 1 && session.liveChannel) {
                      switchLiveChannel(1);
                      return;
                    }
                    failedLiveUrlsRef.current.clear();
                    liveRecoveryAttemptMapRef.current.clear();
                    setActiveLiveFeedIdx(0);
                    setStreamError(null);
                    setIsBuffering(true);
                    setLiveResolveTick((t) => t + 1);
                    setLiveFeedModeTick((t) => t + 1);
                    setReloadTick((t) => t + 1);
                    return;
                  }
                  const curPos = getAbsolutePlaybackPosition();
                  const wantedLang = activeSource?.audioLanguage;
                  const nextAlt =
                    (wantedLang
                      ? selectMostCompatibleSource(
                          sources,
                          failedSourceIdsRef.current,
                          wantedLang,
                          true,
                          failedUrlsRef.current
                        )
                      : null) ||
                    (wantedLang
                      ? sources.find(
                          (s) =>
                            s.id !== activeSource?.id &&
                            s.audioLanguage === wantedLang &&
                            !failedUrlsRef.current.has(getCanonicalStreamTargetUrl(s.url))
                        )
                      : null) ||
                    selectMostCompatibleSource(
                      sources,
                      failedSourceIdsRef.current,
                      undefined,
                      true,
                      failedUrlsRef.current
                    ) ||
                    sources.find((s) => s.id !== activeSource?.id);
                  if (nextAlt) {
                    setStreamError(null);
                    setActiveSource(prepareSourceWithResume(nextAlt, curPos));
                  } else {
                    setStreamError(null);
                    if (curPos > 3 && activeSource && !isServerRemuxUrl(activeSource.url)) {
                      pendingResumeTargetRef.current = curPos;
                    }
                    setReloadTick((t) => t + 1);
                  }
                }}
                className="min-h-[42px] px-4 py-2 rounded-xl text-white text-xs font-semibold inline-flex items-center gap-1.5 shadow-lg transition-transform active:scale-95"
                style={{ backgroundColor: accent.hex }}
              >
                <Play className="h-3.5 w-3.5 fill-current" />
                <span>Continue</span>
              </button>

              {sources.length > 1 && (
                <button
                  type="button"
                  onClick={() => {
                    setStreamError(null);
                    setOpenMenu('sources');
                  }}
                  className="min-h-[40px] px-4 py-2 rounded-xl bg-white/15 hover:bg-white/25 border border-white/20 text-slate-100 text-xs font-medium inline-flex items-center gap-1.5 transition-colors"
                >
                  <Server className="h-3.5 w-3.5" />
                  <span>Switch Server</span>
                </button>
              )}

              <button
                type="button"
                onClick={() => {
                  p2pBypassForSourceRef.current = null;
                  if (isLive) {
                    failedLiveUrlsRef.current.clear();
                    liveRecoveryAttemptMapRef.current.clear();
                    setActiveLiveFeedIdx(0);
                    setIsBuffering(true);
                    setLiveResolveTick((t) => t + 1);
                    setLiveFeedModeTick((t) => t + 1);
                  } else {
                    failedSourceIdsRef.current.clear();
                    failedUrlsRef.current.clear();
                    autoRemuxAttemptedIdsRef.current.clear();
                    movieInPlaceRecoveryMapRef.current.clear();
                    hasPlayedFramesRef.current = false;
                    movieErrorRecoveryCountRef.current = 0;
                    prematureReconnectCountRef.current = 0;
                    inPlaceStallRecoveredRef.current = false;
                    lastTimeAdvancementMsRef.current = Date.now();
                    lastKnownVideoCurTimeRef.current = -1;
                    setIsBuffering(true);
                  }
                  setStreamError(null);
                  setReloadTick((t) => t + 1);
                }}
                className="min-h-[40px] px-4 py-2 rounded-xl bg-white/10 hover:bg-white/20 border border-white/20 text-slate-100 text-xs font-medium inline-flex items-center gap-1.5 transition-colors"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                <span>Retry</span>
              </button>

              {isLive && liveChannels.length > 1 && session.liveChannel && (
                <button
                  type="button"
                  onClick={() => switchLiveChannel(1)}
                  className="min-h-[40px] px-4 py-2 rounded-xl text-white text-xs font-semibold inline-flex items-center gap-1.5 transition-colors shadow-lg"
                  style={{ backgroundColor: accent.hex }}
                >
                  <SkipForward className="h-3.5 w-3.5" />
                  <span>Next Channel</span>
                </button>
              )}

              {activeSource?.url && (
                <>
                  <button
                    type="button"
                    onClick={() => {
                      videoRef.current?.pause();
                      void nativeAndroidBridge.openNativeExoPlayer({
                        url: activeSource.url,
                        title: session.title,
                        subtitle: session.subtitle,
                        isLive,
                      });
                    }}
                    className="min-h-[40px] px-4 py-2 rounded-xl bg-gradient-to-r from-emerald-600 to-teal-600 hover:brightness-110 text-white text-xs font-semibold inline-flex items-center gap-1.5 shadow-lg shadow-emerald-950/40"
                    aria-label="Open in ExoPlayer or external video player"
                  >
                    <Smartphone className="h-3.5 w-3.5" />
                    <span>Open in ExoPlayer / App</span>
                  </button>

                  <button
                    type="button"
                    onClick={async () => {
                      try {
                        await navigator.clipboard.writeText(activeSource.url);
                        setCopiedUrl(true);
                        window.setTimeout(() => setCopiedUrl(false), 2000);
                      } catch {}
                    }}
                    className="min-h-[40px] px-4 py-2 rounded-xl bg-white/10 hover:bg-white/15 text-slate-100 text-xs font-medium inline-flex items-center gap-1.5"
                  >
                    {copiedUrl ? (
                      <>
                        <Check className="h-3.5 w-3.5 text-emerald-400" />
                        <span>Copied URL</span>
                      </>
                    ) : (
                      <>
                        <Copy className="h-3.5 w-3.5" />
                        <span>Copy Stream URL</span>
                      </>
                    )}
                  </button>
                </>
              )}

              <button
                type="button"
                onClick={handleClose}
                className="min-h-[40px] px-4 py-2 rounded-lg bg-white/10 hover:bg-white/15 text-slate-200 text-xs font-medium"
              >
                Exit Player
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Custom Cinema Player Controls Overlay */}
      <div
        className={`absolute inset-0 z-20 flex flex-col justify-between transition-opacity duration-200 ${
          showControls ? 'opacity-100 bg-black/25' : 'opacity-0 pointer-events-none'
        }`}
      >
        {/* Top Ambient Scrim & Sleek Header Bar */}
        <div className="bg-gradient-to-b from-black/90 via-black/45 to-transparent px-4 sm:px-7 pt-4 pb-10 flex items-center justify-between gap-3">
          {!isLocked ? (
            <div className="flex items-center gap-3 min-w-0">
              <button
                type="button"
                onClick={handleClose}
                aria-label="Close player"
                className="rust-glass-orb h-11 w-11 flex items-center justify-center rounded-2xl text-white shrink-0"
              >
                <ArrowLeft className="h-5 w-5" />
              </button>
              <div className="min-w-0">
                <h2 className="font-display text-base sm:text-xl font-bold tracking-tight text-white truncate">
                  {session.title}
                </h2>
                <p className="text-xs text-slate-300 truncate font-medium">
                  {(() => {
                    const parts: string[] = [];
                    if (session.mediaType === 'tv' && session.seasonNumber && session.episodeNumber) {
                      parts.push(
                        `S${session.seasonNumber} · E${session.episodeNumber}${
                          session.episodeTitle ? ` · ${session.episodeTitle}` : ''
                        }`
                      );
                    }
                    if (activeSource?.audioLanguage) {
                      parts.push(`${activeSource.audioLanguage} Audio`);
                    }
                    const qDisplay =
                      selectedHlsLevel !== -1
                        ? hlsLevels.find((l) => l.index === selectedHlsLevel)?.label
                        : selectedQualityOption !== 'auto'
                        ? selectedQualityOption.toUpperCase()
                        : activeSource?.quality;
                    if (qDisplay) parts.push(qDisplay);
                    if (activeSource?.seeders !== undefined) {
                      parts.push(`${activeSource.seeders} seeders`);
                    }
                    return parts.length > 0 ? parts.join(' · ') : session.subtitle || 'Cinema Stream';
                  })()}
                </p>
              </div>
            </div>
          ) : (
            <div />
          )}

          <div className="flex items-center gap-2 shrink-0">
            {!isLocked && (
              <>
                <button
                  type="button"
                  onClick={() => setVideoFit((prev) => (prev === 'contain' ? 'cover' : 'contain'))}
                  aria-label="Toggle video fit"
                  className="rust-glass-pill h-10 px-3 rounded-xl text-xs font-medium text-white inline-flex items-center gap-1.5"
                >
                  <Maximize2 className="h-4 w-4" />
                  <span className="hidden sm:inline">{videoFit === 'cover' ? 'Fill' : 'Fit'}</span>
                </button>
                {!isLive && (
                  <button
                    type="button"
                    onClick={() => setOpenMenu(openMenu === 'sources' ? 'none' : 'sources')}
                    aria-label="Open stream sources"
                    className={`h-10 px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 ${
                      openMenu === 'sources'
                        ? 'text-white border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.55),0_10px_24px_rgba(0,0,0,0.5)]'
                        : 'rust-glass-pill text-white'
                    }`}
                    style={openMenu === 'sources' ? { backgroundColor: accent.hex } : undefined}
                  >
                    {sources.length === 0 && isResolvingStreams ? (
                      <>
                        <Loader2 className="h-4 w-4 animate-spin" />
                        <span>Finding...</span>
                      </>
                    ) : (
                      <>
                        <Server className="h-4 w-4" />
                        <span>
                          {activeSource
                            ? `${getShortProviderName(activeSource)} · ${sources.length}`
                            : `Sources (${sources.length})`}
                        </span>
                      </>
                    )}
                  </button>
                )}
              </>
            )}

            <button
              type="button"
              onClick={() => {
                setIsLocked((prev) => !prev);
                setOpenMenu('none');
              }}
              aria-label={isLocked ? 'Unlock controls' : 'Lock controls'}
              className={`h-10 px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 ${
                isLocked
                  ? 'text-white border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.55),0_10px_24px_rgba(0,0,0,0.5)]'
                  : 'rust-glass-pill text-white'
              }`}
              style={isLocked ? { backgroundColor: accent.hex } : undefined}
            >
              {isLocked ? <Unlock className="h-4 w-4" /> : <Lock className="h-4 w-4" />}
              <span className="hidden sm:inline">{isLocked ? 'Unlock' : 'Lock'}</span>
            </button>
          </div>
        </div>

        {/* Center Hero Transport Controls */}
        {!isLocked && (
          <div className="flex items-center justify-center gap-7 sm:gap-12 px-4">
            {isLive ? (
              <button
                type="button"
                onClick={() => switchLiveChannel(-1)}
                aria-label="Previous live channel"
                className="rust-glass-orb h-14 w-14 sm:h-16 sm:w-16 flex flex-col items-center justify-center rounded-full text-white"
              >
                <SkipBack className="h-5 w-5" />
                <span className="text-[10px] font-mono-tabular font-semibold mt-0.5">Prev</span>
              </button>
            ) : (
              <button
                type="button"
                onClick={() => seekBy(-10)}
                aria-label="Rewind 10 seconds"
                className="rust-glass-orb h-14 w-14 sm:h-16 sm:w-16 flex flex-col items-center justify-center rounded-full text-white"
              >
                <RotateCcw className="h-5 w-5" />
                <span className="text-[10px] font-mono-tabular font-semibold mt-0.5">10s</span>
              </button>
            )}

            <button
              type="button"
              onClick={togglePlayPause}
              aria-label={isPlaying ? 'Pause' : 'Play'}
              className="ui-tactile h-[76px] w-[76px] sm:h-[86px] sm:w-[86px] flex items-center justify-center rounded-full border border-white/50 text-white hover:scale-105 backdrop-blur-xl"
              style={{
                background: `radial-gradient(circle at 30% 24%, rgba(255,255,255,0.42) 0%, ${accent.hex}D9 52%, ${accent.hex}F2 100%)`,
                boxShadow: `0 0 46px rgba(${accent.glowRgb}, 0.52), inset 0 1.5px 1px rgba(255,255,255,0.72), inset 0 -2px 6px rgba(0,0,0,0.28)`,
              }}
            >
              {isPlaying ? (
                <Pause className="h-8 w-8 sm:h-9 sm:w-9 fill-current drop-shadow-sm" />
              ) : (
                <Play className="h-8 w-8 sm:h-9 sm:w-9 fill-current ml-1 drop-shadow-sm" />
              )}
            </button>

            {isLive ? (
              <button
                type="button"
                onClick={() => switchLiveChannel(1)}
                aria-label="Next live channel"
                className="rust-glass-orb h-14 w-14 sm:h-16 sm:w-16 flex flex-col items-center justify-center rounded-full text-white"
              >
                <SkipForward className="h-5 w-5" />
                <span className="text-[10px] font-mono-tabular font-semibold mt-0.5">Next</span>
              </button>
            ) : (
              <button
                type="button"
                onClick={() => seekBy(10)}
                aria-label="Forward 10 seconds"
                className="rust-glass-orb h-14 w-14 sm:h-16 sm:w-16 flex flex-col items-center justify-center rounded-full text-white"
              >
                <RotateCw className="h-5 w-5" />
                <span className="text-[10px] font-mono-tabular font-semibold mt-0.5">10s</span>
              </button>
            )}
          </div>
        )}

        {/* Bottom Scrubber & Sleek Single-Row Action Dock */}
        {!isLocked ? (
          <div className="bg-gradient-to-t from-black/95 via-black/70 to-transparent px-4 sm:px-7 pt-12 pb-5 space-y-3">
            {/* Seek Bar with Floating Scrub Tooltip */}
            {!isLive ? (
              <div className="flex items-center gap-3">
                <span className="text-xs font-mono-tabular font-semibold text-white w-14 text-right shrink-0">
                  {formatClock(displayTime)}
                </span>

                <div className="group relative flex-1 flex items-center h-7">
                  {seekPreviewTime !== null && (
                    <div
                      className="rust-glass-menu pointer-events-none absolute -top-9 -translate-x-1/2 px-2.5 py-1 rounded-lg text-[11px] font-mono-tabular font-bold text-white whitespace-nowrap"
                      style={{
                        left: `${Math.min(92, Math.max(8, progressPct))}%`,
                      }}
                    >
                      {formatClock(seekPreviewTime)}
                    </div>
                  )}
                  <div className="absolute inset-x-0 h-1.5 rounded-full bg-white/15 overflow-hidden pointer-events-none">
                    <div
                      className="h-full bg-white/30 transition-[width] duration-150"
                      style={{ width: `${Math.min(100, bufferedPct)}%` }}
                    />
                  </div>
                  <div
                    className="absolute left-0 h-1.5 rounded-full pointer-events-none"
                    style={{
                      backgroundColor: accent.hex,
                      width: `${Math.min(100, progressPct)}%`,
                      boxShadow: `0 0 12px rgba(${accent.glowRgb}, 0.7)`,
                    }}
                  />
                  <input
                    type="range"
                    min={0}
                    max={sliderMax}
                    step={0.5}
                    value={Math.min(displayTime, sliderMax)}
                    aria-label="Seek timeline"
                    onPointerDown={() => {
                      isScrubActiveRef.current = true;
                    }}
                    onTouchStart={() => {
                      isScrubActiveRef.current = true;
                    }}
                    onMouseDown={() => {
                      isScrubActiveRef.current = true;
                    }}
                    onChange={(e) => {
                      isScrubActiveRef.current = true;
                      const next = Number(e.target.value);
                      seekPreviewTimeRef.current = next;
                      setSeekPreviewTime(next);
                      setCurrentTime(next);
                    }}
                    onPointerUp={(e) => {
                      if (!isScrubActiveRef.current && seekPreviewTimeRef.current === null) return;
                      isScrubActiveRef.current = false;
                      const target = seekPreviewTimeRef.current ?? Number(e.currentTarget.value);
                      seekPreviewTimeRef.current = null;
                      setSeekPreviewTime(null);
                      if (Number.isFinite(target)) {
                        seekToSeconds(target);
                      }
                      wakeControls();
                    }}
                    onPointerCancel={() => {
                      if (!isScrubActiveRef.current && seekPreviewTimeRef.current === null) return;
                      isScrubActiveRef.current = false;
                      const target = seekPreviewTimeRef.current;
                      seekPreviewTimeRef.current = null;
                      setSeekPreviewTime(null);
                      if (target !== null && Number.isFinite(target)) {
                        seekToSeconds(target);
                      }
                    }}
                    onTouchEnd={(e) => {
                      if (!isScrubActiveRef.current && seekPreviewTimeRef.current === null) return;
                      isScrubActiveRef.current = false;
                      const target = seekPreviewTimeRef.current ?? Number(e.currentTarget.value);
                      seekPreviewTimeRef.current = null;
                      setSeekPreviewTime(null);
                      if (Number.isFinite(target)) {
                        seekToSeconds(target);
                      }
                      wakeControls();
                    }}
                    onTouchCancel={() => {
                      if (!isScrubActiveRef.current && seekPreviewTimeRef.current === null) return;
                      isScrubActiveRef.current = false;
                      const target = seekPreviewTimeRef.current;
                      seekPreviewTimeRef.current = null;
                      setSeekPreviewTime(null);
                      if (target !== null && Number.isFinite(target)) {
                        seekToSeconds(target);
                      }
                    }}
                    onMouseUp={(e) => {
                      if (!isScrubActiveRef.current && seekPreviewTimeRef.current === null) return;
                      isScrubActiveRef.current = false;
                      const target = seekPreviewTimeRef.current ?? Number(e.currentTarget.value);
                      seekPreviewTimeRef.current = null;
                      setSeekPreviewTime(null);
                      if (Number.isFinite(target)) {
                        seekToSeconds(target);
                      }
                      wakeControls();
                    }}
                    onKeyUp={(e) => {
                      const target = seekPreviewTimeRef.current ?? Number(e.currentTarget.value);
                      isScrubActiveRef.current = false;
                      seekPreviewTimeRef.current = null;
                      setSeekPreviewTime(null);
                      if (Number.isFinite(target)) {
                        seekToSeconds(target);
                      }
                      wakeControls();
                    }}
                    className="cinema-range relative z-10 w-full"
                  />
                </div>

                <button
                  type="button"
                  onClick={() => setShowRemainingTime((prev) => !prev)}
                  title="Toggle remaining / total duration"
                  className="text-xs font-mono-tabular text-slate-300 hover:text-white w-14 text-left shrink-0 transition-colors"
                >
                  {showRemainingTime && timelineDuration > displayTime
                    ? `-${formatClock(timelineDuration - displayTime)}`
                    : displayEndClock}
                </button>
              </div>
            ) : (
              <div className="flex items-center gap-2 text-xs font-semibold text-white">
                <span
                  className="h-2 w-2 rounded-full animate-pulse"
                  style={{ backgroundColor: accent.hex }}
                />
                <span>LIVE</span>
              </div>
            )}

            {/* Unified Single-Row Control Actions Dock */}
            <div className="flex items-center justify-between gap-2 relative">
              <div className="flex items-center gap-2 shrink-0">
                <button
                  type="button"
                  onClick={toggleMute}
                  aria-label={isMuted ? 'Unmute' : 'Mute'}
                  className="rust-glass-pill h-10 w-10 flex items-center justify-center rounded-xl text-white"
                >
                  {isMuted || volume === 0 ? (
                    <VolumeX className="h-4.5 w-4.5" />
                  ) : (
                    <Volume2 className="h-4.5 w-4.5" />
                  )}
                </button>

                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.05}
                  value={isMuted ? 0 : volume}
                  aria-label="Volume"
                  onChange={(e) => {
                    const val = Number(e.target.value);
                    setVolume(val);
                    setIsMuted(val === 0);
                    if (videoRef.current) {
                      videoRef.current.volume = val;
                      videoRef.current.muted = val === 0;
                    }
                  }}
                  className="hidden md:block w-24 cursor-pointer"
                  style={{ accentColor: accent.hex }}
                />
              </div>

              <div className="flex items-center gap-1.5 sm:gap-2 overflow-x-auto no-scrollbar max-w-full py-0.5">
                {!isLive && (
                  <button
                    type="button"
                    onClick={() =>
                      setOpenMenu(openMenu === 'speed' ? 'none' : 'speed')
                    }
                    className={`h-10 px-3 rounded-xl text-xs font-mono-tabular font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 ${
                      openMenu === 'speed'
                        ? 'text-white border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.55),0_10px_24px_rgba(0,0,0,0.5)]'
                        : 'rust-glass-pill text-white'
                    }`}
                    style={openMenu === 'speed' ? { backgroundColor: accent.hex } : undefined}
                  >
                    <Gauge className="h-4 w-4" />
                    <span>{playbackRate}x</span>
                  </button>
                )}

                {(!isLive || hlsAudioTracks.length > 1) && (sources.length > 1 || hlsAudioTracks.length > 1) && (
                  <button
                    type="button"
                    onClick={() =>
                      setOpenMenu(openMenu === 'language' ? 'none' : 'language')
                    }
                    className={`h-10 px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 ${
                      openMenu === 'language'
                        ? 'text-white border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.55),0_10px_24px_rgba(0,0,0,0.5)]'
                        : 'rust-glass-pill text-white'
                    }`}
                    style={openMenu === 'language' ? { backgroundColor: accent.hex } : undefined}
                  >
                    <Languages className="h-4 w-4" />
                    <span className="max-w-[84px] truncate">{currentLanguageDisplay}</span>
                  </button>
                )}

                {subtitles.length > 0 && (
                  <button
                    type="button"
                    onClick={() =>
                      setOpenMenu(openMenu === 'subtitles' ? 'none' : 'subtitles')
                    }
                    className={`h-10 px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 ${
                      activeSubtitleId !== 'off'
                        ? 'bg-[#3B82F6] border border-white/45 text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.55),0_10px_24px_rgba(0,0,0,0.5)]'
                        : 'rust-glass-pill text-white'
                    }`}
                  >
                    <Captions className="h-4 w-4" />
                    <span className="hidden sm:inline">Subtitles</span>
                  </button>
                )}

                {isLive && liveFeedsList.length > 1 && (
                  <button
                    type="button"
                    onClick={() =>
                      setOpenMenu(openMenu === 'feeds' ? 'none' : 'feeds')
                    }
                    className={`h-10 px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 ${
                      openMenu === 'feeds'
                        ? 'text-white border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.55),0_10px_24px_rgba(0,0,0,0.5)]'
                        : 'rust-glass-pill text-white'
                    }`}
                    style={openMenu === 'feeds' ? { backgroundColor: accent.hex } : undefined}
                  >
                    <Server className="h-4 w-4" />
                    <span>Feed {activeLiveFeedIdx + 1}/{liveFeedsList.length}</span>
                  </button>
                )}

                {!isLive && (
                  <button
                    type="button"
                    onClick={() =>
                      setOpenMenu(openMenu === 'sources' ? 'none' : 'sources')
                    }
                    className={`h-10 px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 ${
                      openMenu === 'sources'
                        ? 'text-white border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.55),0_10px_24px_rgba(0,0,0,0.5)]'
                        : 'rust-glass-pill text-white'
                    }`}
                    style={openMenu === 'sources' ? { backgroundColor: accent.hex } : undefined}
                  >
                    {sources.length === 0 && isResolvingStreams ? (
                      <>
                        <Loader2 className="h-4 w-4 animate-spin" />
                        <span>Finding...</span>
                      </>
                    ) : (
                      <>
                        <Server className="h-4 w-4" />
                        <span>
                          {activeSource
                            ? `${getShortProviderName(activeSource)} · ${sources.length}`
                            : `Sources (${sources.length})`}
                        </span>
                      </>
                    )}
                  </button>
                )}

                <button
                  type="button"
                  onClick={() =>
                    setOpenMenu(openMenu === 'quality' ? 'none' : 'quality')
                  }
                  className={`h-10 px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 ${
                    openMenu === 'quality'
                      ? 'text-white border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.55),0_10px_24px_rgba(0,0,0,0.5)]'
                      : 'rust-glass-pill text-white'
                  }`}
                  style={openMenu === 'quality' ? { backgroundColor: accent.hex } : undefined}
                >
                  <SlidersHorizontal className="h-4 w-4" />
                  <span>
                    {selectedHlsLevel !== -1
                      ? hlsLevels.find((l) => l.index === selectedHlsLevel)?.label || 'Quality'
                      : selectedQualityOption !== 'auto'
                      ? selectedQualityOption.toUpperCase()
                      : activeSource?.quality || 'Auto'}
                  </span>
                </button>

                {nativeAndroidBridge.isNativeAndroid() &&
                  activeSource?.url && (
                    <>
                      <button
                        type="button"
                        onClick={() => {
                          videoRef.current?.pause();
                          void nativeAndroidBridge.openNativeExoPlayer({
                            url: activeSource.url,
                            title: session.title,
                            subtitle:
                              session.mediaType === 'tv' &&
                              session.seasonNumber &&
                              session.episodeNumber
                                ? `S${session.seasonNumber} E${session.episodeNumber}`
                                : activeSource.audioLanguage
                                ? `${activeSource.audioLanguage} Audio`
                                : activeSource.quality || 'Direct Stream',
                            isLive,
                            bufferMb: storageService.getPlayerBufferMb(),
                            fallbackUrls: isLive
                              ? liveFeedsList
                                  .filter((f) => f.streamUrl !== liveFeedsList[activeLiveFeedIdx]?.streamUrl)
                                  .map((f) => f.streamUrl)
                              : sources
                                  .filter(
                                    (s) =>
                                      s.id !== activeSource.id &&
                                      (s.format === 'hls' || s.format === 'mp4')
                                  )
                                  .slice(0, 5)
                                  .map((s) => s.url),
                          });
                        }}
                        aria-label="Open in Native Android ExoPlayer"
                        title="Open in Native Android ExoPlayer"
                        className="ui-tactile h-10 px-2.5 rounded-xl bg-[#E50914]/90 hover:bg-[#E50914] text-xs font-semibold text-white inline-flex items-center gap-1.5 whitespace-nowrap shrink-0"
                      >
                        <Smartphone className="h-4 w-4" />
                        <span className="hidden sm:inline">ExoPlayer</span>
                      </button>

                      {!isLive && activeSource.format === 'mp4' && (
                        <button
                          type="button"
                          onClick={() =>
                            void nativeAndroidBridge.downloadWithAndroidManager({
                              url: activeSource.url,
                              fileName: `${session.title.replace(/[^a-zA-Z0-9._-]+/g, '_')}.mp4`,
                              title: session.title,
                            })
                          }
                          aria-label="Download with Android DownloadManager"
                          title="Download with Android DownloadManager"
                          className="rust-glass-pill h-10 w-10 flex items-center justify-center rounded-xl text-white shrink-0"
                        >
                          <Download className="h-4 w-4" />
                        </button>
                      )}

                      <button
                        type="button"
                        onClick={() => void nativeAndroidBridge.enterPictureInPicture()}
                        aria-label="Picture in Picture"
                        title="Picture in Picture"
                        className="rust-glass-pill h-10 w-10 flex items-center justify-center rounded-xl text-white shrink-0"
                      >
                        <PictureInPicture2 className="h-4 w-4" />
                      </button>
                    </>
                  )}

                <button
                  type="button"
                  onClick={() => void toggleFullscreen()}
                  aria-label={isFullscreen ? 'Exit fullscreen' : 'Enter fullscreen'}
                  className="rust-glass-pill h-10 w-10 flex items-center justify-center rounded-xl text-white shrink-0"
                >
                  {isFullscreen ? (
                    <Minimize className="h-4 w-4" />
                  ) : (
                    <Maximize className="h-4 w-4" />
                  )}
                </button>
              </div>

              {/* Bounded Frosted Popover Menus */}
              {openMenu === 'feeds' && isLive && liveFeedsList.length > 1 && (
                <div className="ui-pop player-interactive absolute right-0 bottom-12 w-72 max-w-[calc(100vw-2rem)] rounded-2xl rust-glass-menu p-2 space-y-1 shadow-2xl z-40 max-h-80 overflow-y-auto touch-auto">
                  <p className="px-3 py-1.5 text-xs font-semibold text-slate-300 border-b border-white/10">
                    Live Feeds ({liveFeedsList.length})
                  </p>
                  {liveFeedsList.map((feed, idx) => {
                    const isActive = idx === activeLiveFeedIdx;
                    return (
                      <button
                        key={`${feed.id}-${idx}`}
                        type="button"
                        onClick={() => {
                          failedLiveUrlsRef.current.delete(feed.streamUrl);
                          liveRecoveryAttemptMapRef.current.delete(feed.streamUrl);
                          inPlaceStallRecoveredRef.current = false;
                          setStreamError(null);
                          setActiveLiveFeedIdx(idx);
                          setOpenMenu('none');
                        }}
                        className={`w-full text-left px-3 py-2.5 rounded-xl text-xs flex items-center justify-between gap-2 transition-colors ${
                          isActive
                            ? 'text-white font-semibold shadow-md'
                            : 'text-slate-200 hover:bg-white/10'
                        }`}
                        style={isActive ? { backgroundColor: accent.hex } : undefined}
                      >
                        <div className="min-w-0">
                          <div className="truncate font-medium">
                            Feed {idx + 1} · {feed.name}
                          </div>
                          <div className="text-[11px] opacity-75 truncate">
                            {sanitizeSourceDisplayName(feed.playlistName, 'Live Broadcast')}
                          </div>
                        </div>
                        {isActive && <Check className="h-4 w-4 text-white shrink-0" />}
                      </button>
                    );
                  })}
                </div>
              )}

              {openMenu === 'language' && (
                <div className="ui-pop player-interactive absolute right-0 bottom-12 w-72 max-w-[calc(100vw-2rem)] rounded-2xl rust-glass-menu p-2 space-y-1 shadow-2xl z-40 max-h-80 overflow-y-auto touch-auto">
                  <p className="px-3 py-1.5 text-xs font-semibold text-slate-300 border-b border-white/10">
                    Audio Language
                  </p>
                  {unifiedLanguageOptions.map((opt) => (
                    <button
                      key={opt.id}
                      type="button"
                      onClick={() => handleSelectLanguage(opt)}
                      className={`w-full text-left px-3.5 py-2.5 rounded-xl text-xs font-medium flex items-center justify-between transition-colors ${
                        opt.isActive
                          ? 'text-white font-semibold shadow-md'
                          : 'text-slate-200 hover:bg-white/10'
                      }`}
                      style={opt.isActive ? { backgroundColor: accent.hex } : undefined}
                    >
                      <span>{opt.label}</span>
                      {opt.isActive && <Check className="h-4 w-4 text-white" />}
                    </button>
                  ))}
                </div>
              )}

              {openMenu === 'speed' && (
                <div className="ui-pop player-interactive absolute right-0 bottom-12 w-44 max-w-[calc(100vw-2rem)] rounded-2xl rust-glass-menu p-2 space-y-1 shadow-2xl z-40 touch-auto">
                  <p className="px-3 py-1.5 text-xs font-semibold text-slate-300 border-b border-white/10">
                    Playback Speed
                  </p>
                  {SPEED_OPTIONS.map((rate) => (
                    <button
                      key={rate}
                      type="button"
                      onClick={() => changeSpeed(rate)}
                      className={`w-full text-left px-3 py-2 rounded-xl text-xs font-mono-tabular flex items-center justify-between transition-colors ${
                        playbackRate === rate
                          ? 'text-white font-semibold shadow-md'
                          : 'text-slate-200 hover:bg-white/10'
                      }`}
                      style={
                        playbackRate === rate
                          ? { backgroundColor: accent.hex }
                          : undefined
                      }
                    >
                      <span>
                        {rate}x {rate === 1 ? '(Normal)' : ''}
                      </span>
                      {playbackRate === rate && <Check className="h-3.5 w-3.5 text-white" />}
                    </button>
                  ))}
                </div>
              )}

              {openMenu === 'subtitles' && (
                <div className="ui-pop player-interactive absolute right-0 bottom-12 w-60 max-w-[calc(100vw-2rem)] rounded-2xl rust-glass-menu p-2 space-y-1 max-h-72 overflow-y-auto shadow-2xl z-40 touch-auto">
                  <p className="px-3 py-1.5 text-xs font-semibold text-slate-300 border-b border-white/10">
                    Subtitles
                  </p>
                  <button
                    type="button"
                    onClick={() => {
                      setActiveSubtitleId('off');
                      setOpenMenu('none');
                    }}
                    className={`w-full text-left px-3 py-2 rounded-xl text-xs flex items-center justify-between transition-colors ${
                      activeSubtitleId === 'off'
                        ? 'text-white font-semibold shadow-md'
                        : 'text-slate-200 hover:bg-white/10'
                    }`}
                    style={
                      activeSubtitleId === 'off'
                        ? { backgroundColor: accent.hex }
                        : undefined
                    }
                  >
                    <span>Off</span>
                    {activeSubtitleId === 'off' && <Check className="h-3.5 w-3.5 text-white" />}
                  </button>
                  {subtitles.map((sub, idx) => (
                    <button
                      key={`${sub.id}-${idx}`}
                      type="button"
                      onClick={() => {
                        setActiveSubtitleId(sub.id);
                        setOpenMenu('none');
                      }}
                      className={`w-full text-left px-3 py-2 rounded-xl text-xs flex items-center justify-between transition-colors ${
                        activeSubtitleId === sub.id
                          ? 'text-white font-semibold shadow-md'
                          : 'text-slate-200 hover:bg-white/10'
                      }`}
                      style={
                        activeSubtitleId === sub.id
                          ? { backgroundColor: accent.hex }
                          : undefined
                      }
                    >
                      <span className="truncate">{sub.label}</span>
                      {activeSubtitleId === sub.id && <Check className="h-3.5 w-3.5 text-white shrink-0" />}
                    </button>
                  ))}
                </div>
              )}

              {openMenu === 'quality' && (
                <div className="ui-pop player-interactive absolute right-0 bottom-12 w-72 max-w-[calc(100vw-2rem)] rounded-2xl rust-glass-menu p-2 space-y-1 max-h-80 overflow-y-auto touch-auto shadow-2xl z-40">
                  <div className="px-3 py-1.5 border-b border-white/10 flex items-center justify-between">
                    <span className="text-xs font-semibold text-slate-300">
                      Video Quality
                    </span>
                    {hlsLevels.length > 0 && (
                      <span className="text-[11px] text-emerald-400 font-mono-tabular">Adaptive</span>
                    )}
                  </div>

                  {hlsLevels.length > 0 ? (
                    <div className="space-y-1 pt-1">
                      <button
                        type="button"
                        onClick={() => {
                          selectQualityLevel(-1);
                          setSelectedQualityOption('auto');
                        }}
                        className={`w-full text-left px-3.5 py-2.5 rounded-xl text-xs font-medium flex items-center justify-between transition-colors ${
                          selectedHlsLevel === -1
                            ? 'text-white font-semibold shadow-md'
                            : 'text-slate-200 hover:bg-white/10'
                        }`}
                        style={selectedHlsLevel === -1 ? { backgroundColor: accent.hex } : undefined}
                      >
                        <span>Auto (Adaptive)</span>
                        {selectedHlsLevel === -1 && <Check className="h-4 w-4 text-white" />}
                      </button>
                      {hlsLevels.map((lvl) => {
                        const isActive = selectedHlsLevel === lvl.index;
                        return (
                          <button
                            key={lvl.index}
                            type="button"
                            onClick={() => {
                              selectQualityLevel(lvl.index);
                              setSelectedQualityOption(lvl.label);
                            }}
                            className={`w-full text-left px-3.5 py-2.5 rounded-xl text-xs font-medium flex items-center justify-between font-mono-tabular transition-colors ${
                              isActive
                                ? 'text-white font-semibold shadow-md'
                                : 'text-slate-200 hover:bg-white/10'
                            }`}
                            style={isActive ? { backgroundColor: accent.hex } : undefined}
                          >
                            <span>{lvl.label}</span>
                            {isActive && <Check className="h-4 w-4 text-white" />}
                          </button>
                        );
                      })}
                    </div>
                  ) : (
                    <div className="space-y-1 pt-1">
                      {QUALITY_PRESETS.map((q) => {
                        const isActive = selectedQualityOption === q.id;
                        return (
                          <button
                            key={q.id}
                            type="button"
                            onClick={() => handleSelectQuality(q.id)}
                            className={`w-full text-left px-3.5 py-2.5 rounded-xl text-xs font-medium flex items-center justify-between transition-colors ${
                              isActive
                                ? 'text-white font-semibold shadow-md'
                                : 'text-slate-200 hover:bg-white/10'
                            }`}
                            style={isActive ? { backgroundColor: accent.hex } : undefined}
                          >
                            <div className="flex items-center gap-2">
                              <span>{q.label}</span>
                              <span className="text-[11px] text-slate-300 opacity-80">
                                {q.badge}
                              </span>
                            </div>
                            {isActive && <Check className="h-4 w-4 text-white" />}
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>
        ) : (
          <div className="pb-7 flex justify-center">
            <button
              type="button"
              onClick={() => setIsLocked(false)}
              className="ui-tactile min-h-[44px] px-5 rounded-full bg-black/75 border border-white/25 text-xs font-semibold text-white inline-flex items-center gap-2 shadow-2xl"
            >
              <Unlock className="h-4 w-4" />
              <span>Screen Locked · Tap to Unlock</span>
            </button>
          </div>
        )}
      </div>

      {isPlayFySplit && !showControls && !streamError && !isLocked && (
        <button
          type="button"
          onClick={(e) => {
            e.stopPropagation();
            void toggleFullscreen();
          }}
          aria-label="Enter fullscreen"
          className="player-interactive absolute bottom-2.5 right-2.5 z-30 h-9 w-9 rounded-lg bg-black/55 hover:bg-black/80 border border-white/20 text-white flex items-center justify-center shadow-lg transition-colors"
        >
          <Maximize2 className="h-4 w-4" />
        </button>
      )}
    </div>

    {isPlayFySplit && (
      <div
        onPointerDown={(e) => e.stopPropagation()}
        onPointerMove={(e) => e.stopPropagation()}
        onPointerUp={(e) => e.stopPropagation()}
        onClick={(e) => e.stopPropagation()}
        className="player-interactive w-full max-w-4xl flex-1 min-h-0 flex flex-col bg-[#09111E] overflow-hidden"
      >
        {/* PlayFy Horizontal Server Selector Strip */}
        <div className="px-3 pt-2.5 pb-1.5 flex items-center gap-2.5 overflow-x-auto no-scrollbar shrink-0">
          {(liveFeedsList.length > 0
            ? liveFeedsList
            : session.liveChannel
            ? [session.liveChannel]
            : []
          ).map((feed, idx) => {
            const isActive = idx === activeLiveFeedIdx;
            const label = (feed.name || feed.playlistName || `SERVER ${idx + 1}`)
              .trim()
              .toUpperCase();
            return (
              <button
                key={`${feed.id}-${idx}`}
                type="button"
                onClick={() => {
                  failedLiveUrlsRef.current.delete(feed.streamUrl);
                  liveRecoveryAttemptMapRef.current.delete(feed.streamUrl);
                  inPlaceStallRecoveredRef.current = false;
                  setStreamError(null);
                  setIsBuffering(true);
                  setActiveLiveFeedIdx(idx);
                }}
                className={`px-4 py-2 rounded-xl border text-xs sm:text-sm font-bold tracking-wide whitespace-nowrap shrink-0 transition-all active:scale-95 ${
                  isActive
                    ? 'bg-[#14243D] border-[#38BDF8] text-white shadow-[0_0_16px_rgba(56,189,248,0.22)]'
                    : 'bg-[#101A2C] hover:bg-[#15233B] border-[#263856] text-slate-200'
                }`}
              >
                {label}
              </button>
            );
          })}
        </div>

        {/* Active Match VS + Live Timer Header */}
        <div className="px-4 py-2.5 flex items-center shrink-0">
          {activeLiveEvent ? (
            <div className="flex-1 flex items-center justify-around gap-3 min-w-0">
              {activeLiveEvent.team1.flagUrl ? (
                <img
                  src={activeLiveEvent.team1.flagUrl}
                  alt={activeLiveEvent.team1.name}
                  className="h-11 w-11 rounded-full object-cover border border-white/15 bg-[#132035] shrink-0"
                />
              ) : (
                <div
                  className="h-11 w-11 rounded-full flex items-center justify-center text-xs font-bold text-white border border-white/15 shrink-0"
                  style={{ backgroundColor: activeLiveEvent.team1.accentColor || '#1D3557' }}
                >
                  {(activeLiveEvent.team1.shortName || activeLiveEvent.team1.name).slice(0, 3).toUpperCase()}
                </div>
              )}

              <span className="text-sm sm:text-base font-bold text-white tracking-wider shrink-0">
                VS
              </span>

              {activeLiveEvent.team2.flagUrl ? (
                <img
                  src={activeLiveEvent.team2.flagUrl}
                  alt={activeLiveEvent.team2.name}
                  className="h-11 w-11 rounded-full object-cover border border-white/15 bg-[#132035] shrink-0"
                />
              ) : (
                <div
                  className="h-11 w-11 rounded-full flex items-center justify-center text-xs font-bold text-white border border-white/15 shrink-0"
                  style={{ backgroundColor: activeLiveEvent.team2.accentColor || '#1D3557' }}
                >
                  {(activeLiveEvent.team2.shortName || activeLiveEvent.team2.name).slice(0, 3).toUpperCase()}
                </div>
              )}
            </div>
          ) : (
            <div className="flex-1 flex items-center gap-3 min-w-0 pr-2">
              {session.liveChannel?.logo && (
                <img
                  src={session.liveChannel.logo}
                  alt=""
                  className="h-10 w-10 rounded-full object-contain bg-[#132035] p-1 border border-white/15 shrink-0"
                />
              )}
              <div className="min-w-0">
                <p className="text-sm font-bold text-white truncate">{session.title}</p>
                <p className="text-xs text-slate-400 truncate">
                  {session.liveChannel?.group || session.subtitle || 'Live TV'}
                </p>
              </div>
            </div>
          )}

          <div className="h-10 w-px bg-white/15 mx-3 shrink-0" />

          <div className="text-center shrink-0 min-w-[96px]">
            <p className="text-[11px] font-medium text-slate-200">{matchTimerMeta.label}</p>
            <p className="text-xs font-mono-tabular font-bold text-[#38BDF8] mt-0.5">
              {matchTimerMeta.value}
            </p>
          </div>
        </div>

        {/* AVOPLAY Marquee / Announcement Pill */}
        <div className="mx-3 mb-2.5 px-3.5 py-2 rounded-xl bg-[#101B2E] border border-[#22334D] flex items-center gap-3 shrink-0">
          <Megaphone className="h-4 w-4 text-[#38BDF8] shrink-0" />
          <p className="text-xs sm:text-sm font-medium text-slate-100 truncate">
            Thank you for watching AVOPLAY Live TV
          </p>
        </div>

        {/* Scrollable Live Sports Matches List */}
        <div className="flex-1 min-h-0 overflow-y-auto px-3 pb-4 space-y-2.5 touch-auto">
          {liveEventsFeed.map((ev) => {
            const isSelectedMatch = activeLiveEvent?.id === ev.id;
            const { timeStr, dateStr } = formatPlayFyDate(ev.startTimeMs);
            const hasStreams = ev.channels && ev.channels.length > 0;
            return (
              <button
                key={ev.id}
                type="button"
                onClick={() => handleSwitchLiveEvent(ev)}
                className={`w-full text-left rounded-2xl border p-3 transition-colors ${
                  isSelectedMatch
                    ? 'bg-[#13223A] border-[#38BDF8]/80 shadow-lg'
                    : 'bg-[#101A2C] hover:bg-[#152238] border-[#22334D]'
                } ${!hasStreams ? 'opacity-75' : ''}`}
              >
                <div className="flex items-center justify-between gap-2 text-[11px] mb-2.5">
                  <div className="flex items-center gap-1.5 min-w-0">
                    <span className="inline-flex h-4 w-4 rounded bg-white/10 items-center justify-center text-[9px] font-bold text-[#38BDF8] shrink-0">
                      {(ev.matchType || 'TV').slice(0, 1).toUpperCase()}
                    </span>
                    <span className="text-slate-300 font-medium truncate">
                      {ev.matchType} | {ev.leagueName}
                    </span>
                  </div>
                  <div className="flex items-center gap-2 shrink-0 font-mono-tabular">
                    <span className="text-[#38BDF8] font-semibold">{timeStr}</span>
                    <span className="text-white font-semibold">{dateStr}</span>
                  </div>
                </div>

                <div className="grid grid-cols-[1fr_auto_1fr] items-center gap-2">
                  <div className="flex items-center gap-2 min-w-0">
                    {ev.team1.flagUrl ? (
                      <img
                        src={ev.team1.flagUrl}
                        alt=""
                        className="h-9 w-9 rounded-full object-cover border border-white/15 bg-[#132035] shrink-0"
                      />
                    ) : (
                      <div
                        className="h-9 w-9 rounded-full flex items-center justify-center text-[10px] font-bold text-white border border-white/15 shrink-0"
                        style={{ backgroundColor: ev.team1.accentColor || '#1D3557' }}
                      >
                        {(ev.team1.shortName || ev.team1.name).slice(0, 3).toUpperCase()}
                      </div>
                    )}
                    <span className="text-xs font-medium text-white line-clamp-2">
                      {ev.team1.name}
                    </span>
                  </div>

                  <span className="text-xs font-bold text-slate-200 px-1">VS</span>

                  <div className="flex items-center justify-end gap-2 min-w-0">
                    <span className="text-xs font-medium text-white line-clamp-2 text-right">
                      {ev.team2.name}
                    </span>
                    {ev.team2.flagUrl ? (
                      <img
                        src={ev.team2.flagUrl}
                        alt=""
                        className="h-9 w-9 rounded-full object-cover border border-white/15 bg-[#132035] shrink-0"
                      />
                    ) : (
                      <div
                        className="h-9 w-9 rounded-full flex items-center justify-center text-[10px] font-bold text-white border border-white/15 shrink-0"
                        style={{ backgroundColor: ev.team2.accentColor || '#1D3557' }}
                      >
                        {(ev.team2.shortName || ev.team2.name).slice(0, 3).toUpperCase()}
                      </div>
                    )}
                  </div>
                </div>
              </button>
            );
          })}
        </div>
      </div>
    )}
    </>
  )}

  {/* In-Player Slide-Over Sources Drawer (available across video, embed, and loading states) */}
  {openMenu === 'sources' && !isLocked && (
    <div
      onClick={(e) => e.stopPropagation()}
      className="ui-enter player-interactive absolute inset-y-0 right-0 z-40 w-80 sm:w-96 max-w-[92vw] bg-[#0B0E18]/97 border-l border-white/15 flex flex-col shadow-2xl"
    >
      <div className="px-4 py-3.5 border-b border-white/10 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <Server className="h-5 w-5 text-white" />
          <div>
            <h3 className="font-display text-base font-bold text-white leading-tight">Sources</h3>
            <p className="text-[10px] font-mono-tabular text-slate-400">
              {isResolvingStreams
                ? `Searching streams · ${sources.length} ready`
                : `${filteredDrawerSources.length} of ${sources.length} streams`}
            </p>
          </div>
        </div>

        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => setVideoFit((prev) => (prev === 'contain' ? 'cover' : 'contain'))}
            aria-label="Toggle Fit/Fill"
            className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg bg-white/10 hover:bg-white/20 text-white"
          >
            <Maximize2 className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={() => {
              setIsLocked(true);
              setOpenMenu('none');
            }}
            aria-label="Lock player"
            className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg bg-white/10 hover:bg-white/20 text-white"
          >
            <Lock className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={() => setOpenMenu('none')}
            aria-label="Close sources"
            className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg bg-white/15 hover:bg-white/25 text-white"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      </div>

      {/* Drawer Filters: Type, Language & Quality */}
      {sources.length > 1 && (
        <div className="px-3 py-2.5 border-b border-white/10 bg-black/30 space-y-2">
          <div className="flex items-center gap-1.5 overflow-x-auto pb-0.5">
            <Filter className="h-3.5 w-3.5 text-emerald-400 shrink-0" />
            {(
              [
                { id: 'all', label: 'All Streams', show: true },
                { id: 'direct', label: 'Direct Stream', show: sources.some((s) => getSourceFlags(s).isDirectInstant) },
                { id: 'p2p', label: 'P2P Torrent', show: sources.some((s) => getSourceFlags(s).isP2P) },
              ] as const
            )
              .filter((t) => t.show)
              .map((t) => (
                <button
                  key={t.id}
                  type="button"
                  onClick={() => setDrawerTypeFilter(t.id)}
                  className={`px-2.5 py-1 rounded-lg text-[10px] font-semibold shrink-0 border transition-colors ${
                    drawerTypeFilter === t.id
                      ? 'bg-white text-slate-900 border-white shadow-sm'
                      : 'bg-white/[0.06] text-slate-300 border-white/10 hover:bg-white/10'
                  }`}
                >
                  {t.label}
                </button>
              ))}
          </div>

          <div className="flex items-center gap-1.5 overflow-x-auto">
            {drawerLanguages.length > 1 && (
              <>
                <button
                  type="button"
                  onClick={() => setDrawerLanguageFilter('All')}
                  className={`px-2.5 py-1 rounded-lg text-[10px] font-semibold shrink-0 border transition-colors ${
                    drawerLanguageFilter === 'All'
                      ? 'text-white border-transparent'
                      : 'bg-white/[0.05] text-slate-300 border-white/10 hover:bg-white/10'
                  }`}
                  style={drawerLanguageFilter === 'All' ? { backgroundColor: accent.hex } : undefined}
                >
                  All Audio
                </button>
                {drawerLanguages.map(({ lang }) => (
                  <button
                    key={lang}
                    type="button"
                    onClick={() => setDrawerLanguageFilter(lang)}
                    className={`px-2.5 py-1 rounded-lg text-[10px] font-semibold shrink-0 border transition-colors ${
                      drawerLanguageFilter === lang
                        ? 'text-white border-transparent'
                        : 'bg-white/[0.05] text-slate-300 border-white/10 hover:bg-white/10'
                    }`}
                    style={drawerLanguageFilter === lang ? { backgroundColor: accent.hex } : undefined}
                  >
                    {lang}
                  </button>
                ))}
                <span className="h-3.5 w-px bg-white/10 shrink-0" />
              </>
            )}

            {(['all', '4k', '1080p', '720p', '480p'] as const).map((qOpt) => (
              <button
                key={qOpt}
                type="button"
                onClick={() => setDrawerQualityFilter(qOpt)}
                className={`px-2 py-0.5 rounded-md text-[10px] font-semibold shrink-0 border transition-colors ${
                  drawerQualityFilter === qOpt
                    ? 'bg-sky-500/25 text-sky-200 border-sky-400/50'
                    : 'bg-white/[0.04] text-slate-400 border-white/10 hover:text-slate-200'
                }`}
              >
                {qOpt === 'all' ? 'Any Qual' : qOpt.toUpperCase()}
              </button>
            ))}
          </div>
        </div>
      )}

      <div className="flex-1 overflow-y-auto p-3 space-y-2.5 touch-auto">
        {sources.length === 0 && isResolvingStreams ? (
          <div className="p-6 rounded-2xl bg-black/40 border border-white/10 text-center space-y-3 flex flex-col items-center">
            <Material3Loader size={36} color={accent.hex} />
            <p className="text-xs text-slate-300">
              Searching live video streams...
            </p>
          </div>
        ) : filteredDrawerSources.length === 0 ? (
          <div className="p-5 rounded-2xl bg-black/40 border border-white/10 text-center space-y-3">
            <p className="text-xs text-slate-300">No streams match the selected filters.</p>
            {hasDrawerFilter && (
              <button
                type="button"
                onClick={resetDrawerFilters}
                className="px-3.5 py-1.5 rounded-xl bg-white/15 hover:bg-white/25 text-xs font-semibold text-white inline-flex items-center gap-1.5"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                <span>Reset Filters</span>
              </button>
            )}
          </div>
        ) : (
          filteredDrawerSources.map((src, idx) => {
            const isActive = activeSource?.id === src.id;
            const { isP2P } = getSourceFlags(src);
            return (
              <button
                key={`${src.id}-${idx}`}
                type="button"
                onClick={() => {
                  const curPos = getAbsolutePlaybackPosition();
                  if (curPos > 3) resumePositionRef.current = curPos;
                  userSelectedSourceRef.current = true;
                  p2pBypassForSourceRef.current = null;
                  qualityBaseSourceRef.current = null;
                  pendingQualityFallbackRef.current = null;
                  hasPlayedFramesRef.current = false;
                  movieErrorRecoveryCountRef.current = 0;
                  prematureReconnectCountRef.current = 0;
                  inPlaceStallRecoveredRef.current = false;
                  lastTimeAdvancementMsRef.current = Date.now();
                  lastKnownVideoCurTimeRef.current = -1;
                  setSelectedQualityOption('auto');
                  setStreamError(null);
                  setIsBuffering(isP2P);
                  setActiveSource(prepareSourceWithResume(src, curPos));
                  setOpenMenu('none');
                }}
                className={`perf-row ui-row-hover relative overflow-hidden w-full text-left px-3 pt-7 pb-3 rounded-2xl border space-y-2 ${
                  isActive
                    ? 'bg-white/[0.14] border-white/40 shadow-lg'
                    : 'bg-black/40 hover:bg-white/[0.08] border-white/10'
                }`}
              >
                <span
                  title={getCanonicalProviderName(src)}
                  className="absolute top-0 right-0 max-w-[160px] px-2.5 py-0.5 rounded-bl-xl bg-white/[0.09] border-b border-l border-white/15 text-[10px] font-bold tracking-wider text-slate-200 inline-flex items-center gap-1"
                >
                  <Server className="h-2.5 w-2.5 shrink-0 text-emerald-400" />
                  <span className="truncate">{getShortProviderName(src)} · #{idx + 1}</span>
                </span>

                {idx === 0 && (
                  <span className="inline-block px-2 py-0.5 rounded bg-white/10 border border-white/20 text-[10px] font-bold tracking-wider text-slate-200 uppercase">
                    Recommended
                  </span>
                )}

                <div className="flex items-center justify-between gap-2">
                  <p className="font-display text-xs sm:text-sm font-semibold text-white truncate">
                    {src.audioLanguage ? `${src.audioLanguage} Audio` : 'Original Audio'} · {src.quality || 'HD'}{src.seeders !== undefined ? ` · ${src.seeders} seeders` : ''}
                  </p>
                  {isActive && (
                    <Check className="h-4 w-4 shrink-0 text-emerald-400" />
                  )}
                </div>

                <p className="text-[11px] text-slate-300 truncate">{cleanStreamTitle(src.label)}</p>

                <div className="flex items-center gap-1.5 flex-wrap">
                  <span className="px-2 py-0.5 rounded-md bg-white/10 text-[10px] font-semibold text-white">
                    {src.quality}
                  </span>
                  {src.audioLanguage && (
                    <span className="px-2 py-0.5 rounded-md bg-white/10 text-[10px] font-semibold text-slate-200">
                      [{src.audioLanguage}]
                    </span>
                  )}
                  {src.sizeLabel && (
                    <span className="px-2 py-0.5 rounded-md bg-white/10 text-[10px] font-mono-tabular text-slate-200">
                      {src.sizeLabel}
                    </span>
                  )}
                  {src.seeders !== undefined && (
                    <span className="px-2 py-0.5 rounded-md bg-blue-500/20 border border-blue-500/30 text-[10px] font-mono-tabular text-blue-300 inline-flex items-center gap-1">
                      <Users className="h-3 w-3" />
                      <span>{src.seeders}</span>
                    </span>
                  )}
                  {isP2P && (
                    <span className="px-2 py-0.5 rounded-md bg-purple-500/25 border border-purple-500/35 text-[10px] font-semibold text-purple-200">
                      P2P Torrent
                    </span>
                  )}
                </div>
              </button>
            );
          })
        )}
      </div>
    </div>
  )}
</div>
  );
};
