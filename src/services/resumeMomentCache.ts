import { StreamSource } from '../types/media';
import { resolveApiUrl } from '../utils/apiBase';

const CACHE_NAME = 'avoplay-resume-moments-v1';
const MAX_MEMORY_BYTES = 24 * 1024 * 1024;
const PREFETCH_COOLDOWN_MS = 18_000;

interface CachedMomentEntry {
  url: string;
  data: ArrayBuffer | string;
  sizeBytes: number;
  cachedAt: number;
}

class ResumeMomentCacheService {
  private memoryMap = new Map<string, CachedMomentEntry>();
  private totalMemoryBytes = 0;
  private recentPrefetches = new Map<string, { resumeSec: number; at: number }>();

  private normalizeUrl(rawUrl: string): string {
    try {
      return new URL(resolveApiUrl(rawUrl), window.location.origin).toString().split('#')[0];
    } catch {
      return rawUrl.split('#')[0].trim();
    }
  }

  private setMemoryEntry(url: string, data: ArrayBuffer | string): void {
    const norm = this.normalizeUrl(url);
    const sizeBytes = typeof data === 'string' ? data.length * 2 : data.byteLength;
    if (sizeBytes <= 0 || sizeBytes > 12 * 1024 * 1024) return;

    const existing = this.memoryMap.get(norm);
    if (existing) {
      this.totalMemoryBytes -= existing.sizeBytes;
      this.memoryMap.delete(norm);
    }

    while (this.totalMemoryBytes + sizeBytes > MAX_MEMORY_BYTES && this.memoryMap.size > 0) {
      const oldestKey = this.memoryMap.keys().next().value;
      if (!oldestKey) break;
      const oldest = this.memoryMap.get(oldestKey);
      if (oldest) this.totalMemoryBytes -= oldest.sizeBytes;
      this.memoryMap.delete(oldestKey);
    }

    this.memoryMap.set(norm, {
      url: norm,
      data,
      sizeBytes,
      cachedAt: Date.now(),
    });
    this.totalMemoryBytes += sizeBytes;
  }

  getCachedEntry(url: string): { url: string; data: ArrayBuffer | string } | null {
    const norm = this.normalizeUrl(url);
    const hit = this.memoryMap.get(norm);
    if (!hit) return null;
    // Refresh LRU order
    this.memoryMap.delete(norm);
    this.memoryMap.set(norm, hit);
    return { url: hit.url, data: hit.data };
  }

  private async putIntoBrowserCache(url: string, resp: Response): Promise<void> {
    if (typeof caches === 'undefined') return;
    try {
      const cache = await caches.open(CACHE_NAME);
      await cache.put(this.normalizeUrl(url), resp);
      const keys = await cache.keys();
      if (keys.length > 36) {
        for (const req of keys.slice(0, keys.length - 36)) {
          await cache.delete(req);
        }
      }
    } catch {
      // Ignore CacheStorage quota / private browsing errors
    }
  }

  async hydrateFromCacheStorage(playlistOrMediaUrl: string): Promise<void> {
    if (typeof caches === 'undefined') return;
    try {
      const cache = await caches.open(CACHE_NAME);
      const normTarget = this.normalizeUrl(playlistOrMediaUrl);
      const exactResp = await cache.match(normTarget);
      if (exactResp) {
        const ct = (exactResp.headers.get('content-type') || '').toLowerCase();
        if (ct.includes('mpegurl') || ct.includes('text') || normTarget.includes('.m3u8')) {
          const text = await exactResp.clone().text();
          this.setMemoryEntry(normTarget, text);
        } else {
          const buf = await exactResp.clone().arrayBuffer();
          this.setMemoryEntry(normTarget, buf);
        }
      }
      // Also hydrate all stored cached segment/variant entries for fast HLS resume
      const requests = await cache.keys();
      await Promise.all(
        requests.slice(-16).map(async (req) => {
          const rUrl = req.url;
          if (this.memoryMap.has(rUrl)) return;
          const cached = await cache.match(req);
          if (!cached) return;
          const ct = (cached.headers.get('content-type') || '').toLowerCase();
          if (ct.includes('mpegurl') || ct.includes('text') || rUrl.includes('.m3u8')) {
            this.setMemoryEntry(rUrl, await cached.text());
          } else {
            this.setMemoryEntry(rUrl, await cached.arrayBuffer());
          }
        })
      );
    } catch {
      // Ignore CacheStorage errors
    }
  }

  private resolveRelativeUrl(rel: string, base: string): string | null {
    try {
      return new URL(rel, base).toString();
    } catch {
      return null;
    }
  }

  private extractMasterVariantUrl(playlistText: string, baseUrl: string): string | null {
    const lines = playlistText
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    let sawStreamInf = false;
    for (const line of lines) {
      if (line.startsWith('#EXT-X-STREAM-INF')) {
        sawStreamInf = true;
        continue;
      }
      if (sawStreamInf && !line.startsWith('#')) {
        return this.resolveRelativeUrl(line, baseUrl);
      }
    }
    return null;
  }

  private parseHlsMediaSegments(
    playlistText: string,
    baseUrl: string
  ): { initUrl: string | null; segments: Array<{ duration: number; url: string }> } {
    const lines = playlistText
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    let initUrl: string | null = null;
    const segments: Array<{ duration: number; url: string }> = [];
    let nextDur = 6;

    for (const line of lines) {
      if (line.startsWith('#EXT-X-MAP:')) {
        const m = /URI="([^"]+)"/.exec(line);
        if (m?.[1]) {
          initUrl = this.resolveRelativeUrl(m[1], baseUrl);
        }
      } else if (line.startsWith('#EXTINF:')) {
        const durStr = line.slice('#EXTINF:'.length).split(',')[0].trim();
        const parsed = parseFloat(durStr);
        if (Number.isFinite(parsed) && parsed > 0) nextDur = parsed;
      } else if (!line.startsWith('#')) {
        const resolved = this.resolveRelativeUrl(line, baseUrl);
        if (resolved) segments.push({ duration: nextDur, url: resolved });
      }
    }

    return { initUrl, segments };
  }

  async prefetchResumeMoment(
    source: StreamSource,
    resumeSec: number,
    durationSec: number
  ): Promise<void> {
    if (!source?.url) return;
    if (source.format === 'youtube' || source.format === 'embed') return;
    if (source.url.includes('/api/torrent/stream') || source.url.includes('remux=1')) return;

    const normUrl = this.normalizeUrl(source.url);
    const now = Date.now();
    const prev = this.recentPrefetches.get(normUrl);
    if (
      prev &&
      now - prev.at < PREFETCH_COOLDOWN_MS &&
      Math.abs(resumeSec - prev.resumeSec) < 12
    ) {
      return;
    }
    this.recentPrefetches.set(normUrl, { resumeSec, at: now });

    try {
      if (source.format === 'hls' || /\.m3u8(\b|\?|&|$)/i.test(normUrl)) {
        const res = await fetch(normUrl, { credentials: 'omit' });
        if (!res.ok) return;
        const text = await res.clone().text();
        if (!text.includes('#EXTM3U')) return;
        this.setMemoryEntry(normUrl, text);
        void this.putIntoBrowserCache(normUrl, res);

        let mediaUrl = normUrl;
        let mediaText = text;
        const variantUrl = this.extractMasterVariantUrl(text, normUrl);
        if (variantUrl) {
          const vRes = await fetch(variantUrl, { credentials: 'omit' });
          if (vRes.ok) {
            mediaUrl = this.normalizeUrl(variantUrl);
            mediaText = await vRes.clone().text();
            this.setMemoryEntry(mediaUrl, mediaText);
            void this.putIntoBrowserCache(mediaUrl, vRes);
          }
        }

        const { initUrl, segments } = this.parseHlsMediaSegments(mediaText, mediaUrl);
        if (initUrl) {
          const initRes = await fetch(initUrl, { credentials: 'omit' });
          if (initRes.ok) {
            const buf = await initRes.clone().arrayBuffer();
            this.setMemoryEntry(initUrl, buf);
            void this.putIntoBrowserCache(initUrl, initRes);
          }
        }
        if (segments.length === 0) return;

        let accum = 0;
        let startIdx = 0;
        if (resumeSec > 2) {
          for (let i = 0; i < segments.length; i += 1) {
            accum += segments[i].duration;
            startIdx = i;
            if (accum >= resumeSec) break;
          }
        }
        const slice = segments.slice(startIdx, Math.min(segments.length, startIdx + 3));
        await Promise.allSettled(
          slice.map(async (seg) => {
            const sRes = await fetch(seg.url, { credentials: 'omit' });
            if (!sRes.ok) return;
            const buf = await sRes.clone().arrayBuffer();
            this.setMemoryEntry(seg.url, buf);
            await this.putIntoBrowserCache(seg.url, sRes);
          })
        );
        return;
      }

      // Progressive MP4/MKV: warm 512KB head + EOF 512KB index atom (MP4 moov / MKV Cues) + resume byte slice
      const headRes = await fetch(normUrl, {
        headers: { Range: 'bytes=0-524287' },
        credentials: 'omit',
      });
      if (!headRes.ok && headRes.status !== 206) return;
      const cr = headRes.headers.get('content-range') || '';
      const totalMatch = /\/(\d+)$/.exec(cr);
      const totalBytes = totalMatch ? parseInt(totalMatch[1], 10) : 0;
      void headRes.arrayBuffer();

      const tasks: Promise<unknown>[] = [];
      if (totalBytes > 2 * 1024 * 1024) {
        const tailStart = Math.max(524_288, totalBytes - 524_288);
        tasks.push(
          fetch(normUrl, {
            headers: { Range: `bytes=${tailStart}-${totalBytes - 1}` },
            credentials: 'omit',
          }).then((r) => r.arrayBuffer()).catch(() => {})
        );
      }

      if (resumeSec >= 3 && durationSec >= 10 && totalBytes > 1_000_000) {
        const ratio = Math.min(0.98, Math.max(0, resumeSec / durationSec));
        const estStart = Math.max(524_288, Math.floor(totalBytes * ratio) - 256 * 1024);
        const estEnd = Math.min(totalBytes - 1, estStart + 2 * 1024 * 1024 - 1);
        tasks.push(
          fetch(normUrl, {
            headers: { Range: `bytes=${estStart}-${estEnd}` },
            credentials: 'omit',
          }).then((r) => r.arrayBuffer()).catch(() => {})
        );
      }
      if (tasks.length > 0) {
        await Promise.allSettled(tasks);
      }
    } catch {
      // Non-fatal background warmup
    }
  }
}

export const resumeMomentCache = new ResumeMomentCacheService();
