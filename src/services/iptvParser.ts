import { LiveChannel } from '../types/media';

const streamProbeCache = new Map<string, { ok: boolean; expiresAt: number }>();
const PROBE_OK_TTL_MS = 5 * 60_000;
const PROBE_FAIL_TTL_MS = 45_000;

function getCachedProbe(url: string): boolean | undefined {
  const entry = streamProbeCache.get(url);
  if (!entry) return undefined;
  if (entry.expiresAt <= Date.now()) {
    streamProbeCache.delete(url);
    return undefined;
  }
  return entry.ok;
}

function setCachedProbe(url: string, ok: boolean): void {
  streamProbeCache.set(url, {
    ok,
    expiresAt: Date.now() + (ok ? PROBE_OK_TTL_MS : PROBE_FAIL_TTL_MS),
  });
}

/**
 * Deep browser CORS HLS check: verifies master #EXTM3U, first variant playlist if adaptive,
 * and confirms the first media segment (.ts / .m4s) responds with HTTP 200 or 206 via Range probe.
 */
function encodeProbeHeadersParam(headers?: Record<string, string>): string {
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

export async function probeChannelPlayableInBrowser(
  streamUrl: string,
  timeoutMs = 9000,
  headers?: Record<string, string>
): Promise<boolean> {
  if (!/^https?:\/\//i.test(streamUrl)) return false;

  const hParam = encodeProbeHeadersParam(headers);
  const proxyUrl = `/api/stream-proxy?url=${encodeURIComponent(streamUrl)}${hParam ? `&h=${encodeURIComponent(hParam)}` : ''}`;

  const tryProbe = async (target: string, isProxy: boolean): Promise<boolean> => {
    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), timeoutMs);
    const probeLiveSegment = async (mediaPlaylistText: string, playlistBaseUrl: string): Promise<boolean> => {
      const segLines = mediaPlaylistText
        .split(/\r?\n/)
        .map((l) => l.trim())
        .filter((l) => l && !l.startsWith('#'));
      if (segLines.length === 0) return false;

      // Probe newest segment first so live sliding-window playlists don't fail if the oldest segment just rolled off edge
      const candidates =
        segLines.length > 1
          ? [segLines[segLines.length - 1], segLines[0]]
          : [segLines[0]];

      for (const segmentLine of candidates) {
        const segmentUrl = new URL(segmentLine, playlistBaseUrl).toString();
        const segRes = await fetch(segmentUrl, {
          method: 'GET',
          mode: 'cors',
          headers: { Range: 'bytes=0-1023' },
          signal: controller.signal,
        });
        const segCt = (segRes.headers.get('content-type') || '').toLowerCase();
        if (segRes.status === 200 || segRes.status === 206) {
          void segRes.body?.cancel();
          if (!segCt.includes('text/html') && !segCt.includes('application/json')) {
            return true;
          }
          continue;
        }
        // Some live IPTV CDNs reject Range requests (403/405/416/501) on live segments even when plain GET works
        if ([403, 405, 416, 501].includes(segRes.status)) {
          void segRes.body?.cancel();
          const plainRes = await fetch(segmentUrl, {
            method: 'GET',
            mode: 'cors',
            signal: controller.signal,
          });
          const ok = plainRes.ok;
          const ct = (plainRes.headers.get('content-type') || '').toLowerCase();
          void plainRes.body?.cancel();
          if (ok && !ct.includes('text/html') && !ct.includes('application/json')) {
            return true;
          }
          continue;
        }
        void segRes.body?.cancel();
      }
      return false;
    };

    try {
      const response = await fetch(target, {
        method: 'GET',
        mode: 'cors',
        signal: controller.signal,
      });
      if (!response.ok) return false;
      const contentType = (response.headers.get('content-type') || '').toLowerCase();
      if (contentType.includes('text/html') || contentType.includes('application/json')) {
        return false;
      }

      if (
        contentType.startsWith('video/') ||
        contentType.includes('mp2t') ||
        contentType.includes('octet-stream')
      ) {
        void response.body?.cancel();
        return true;
      }

      const bodyText = (await response.text()).replace(/^\uFEFF/, '');
      if (!bodyText.includes('#EXTM3U')) {
        return false;
      }

      const base = isProxy ? window.location.origin + target : response.url || target;
      if (bodyText.includes('#EXT-X-STREAM-INF')) {
        const lines = bodyText
          .split(/\r?\n/)
          .map((l) => l.trim())
          .filter((l) => l && !l.startsWith('#'));
        const firstVariant = lines[0];
        if (!firstVariant) return false;

        const resolvedVariantUrl = new URL(firstVariant, base).toString();
        const variantRes = await fetch(resolvedVariantUrl, {
          method: 'GET',
          mode: 'cors',
          signal: controller.signal,
        });
        if (!variantRes.ok) return false;
        const variantText = (await variantRes.text()).replace(/^\uFEFF/, '');
        if (!variantText.includes('#EXTM3U') || !variantText.includes('#EXTINF')) return false;
        return probeLiveSegment(variantText, variantRes.url || resolvedVariantUrl);
      }

      if (!bodyText.includes('#EXTINF')) return false;
      return probeLiveSegment(bodyText, base);
    } catch {
      return false;
    } finally {
      window.clearTimeout(timer);
    }
  };

  if (await tryProbe(proxyUrl, true)) return true;
  if (streamUrl.startsWith('https://') && (!headers || Object.keys(headers).length === 0)) {
    return tryProbe(streamUrl, false);
  }
  return false;
}

export async function probeChannelsBatch(
  channels: LiveChannel[],
  onBatchComplete: (results: Record<string, boolean>) => void,
  concurrency = 5
): Promise<void> {
  const { liveTvAddonService } = await import('./liveTvAddonService');
  for (let i = 0; i < channels.length; i += concurrency) {
    const slice = channels.slice(i, i + concurrency);
    const settled = await Promise.all(
      slice.map(async (ch) => {
        const cached = getCachedProbe(ch.streamUrl);
        if (cached !== undefined && !ch.stremioMeta && !ch.streamUrl.startsWith('stremio-lazy://')) {
          return { id: ch.id, playable: cached };
        }

        let candidates: Array<{ streamUrl: string; headers?: Record<string, string> }> = [
          { streamUrl: ch.streamUrl, headers: ch.headers },
        ];
        if (ch.stremioMeta || ch.streamUrl.startsWith('stremio-lazy://')) {
          const resolved = await liveTvAddonService.resolveLiveChannelStreams(ch);
          if (resolved.length === 0) {
            return { id: ch.id, playable: false };
          }
          candidates = resolved.slice(0, 3).map((r) => ({
            streamUrl: r.streamUrl,
            headers: r.headers,
          }));
        }

        let ok = false;
        for (const candidate of candidates) {
          const prev = getCachedProbe(candidate.streamUrl);
          if (prev === true) {
            ok = true;
            break;
          }
          if (await probeChannelPlayableInBrowser(candidate.streamUrl, 9000, candidate.headers)) {
            setCachedProbe(candidate.streamUrl, true);
            ok = true;
            break;
          }
          setCachedProbe(candidate.streamUrl, false);
        }

        return {
          id: ch.id,
          playable: ok,
        };
      })
    );

    const map: Record<string, boolean> = {};
    for (const item of settled) {
      map[item.id] = item.playable;
    }
    onBatchComplete(map);
  }
}

export function clearIptvParserCache(): void {
  streamProbeCache.clear();
}

export const iptvParser = {
  probeChannelPlayableInBrowser,
  probeChannelsBatch,
  clearCache: clearIptvParserCache,
};
