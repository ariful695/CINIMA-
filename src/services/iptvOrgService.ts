import { LiveChannel } from '../types/media';
import { resolveApiUrl } from '../utils/apiBase';
import { clearIptvParserCache } from './iptvParser';

interface CuratedApiChannel {
  id: string;
  name: string;
  group: string;
  logo?: string;
  thumbnail?: string;
  streamUrl: string;
  playlistId: string;
  playlistName: string;
  country?: string;
  language?: string;
  headers?: Record<string, string>;
  needsRemux?: boolean;
  fallbackFeeds?: Array<{ url: string; label?: string; headers?: Record<string, string> }>;
}

let curatedCache: { channels: LiveChannel[]; expiresAt: number } | null = null;

export const iptvOrgService = {
  async fetchRegionChannels(
    _regionCode?: string,
    forceRefresh = false
  ): Promise<{ channels: LiveChannel[]; error?: string }> {
    if (!forceRefresh && curatedCache && Date.now() < curatedCache.expiresAt) {
      return { channels: curatedCache.channels };
    }

    try {
      const url = resolveApiUrl(`/api/live-tv/curated${forceRefresh ? '?refresh=1' : ''}`);
      const res = await fetch(url, { signal: AbortSignal.timeout(12000) });
      if (!res.ok) {
        return { channels: curatedCache?.channels || [], error: `HTTP ${res.status}` };
      }
      const data = (await res.json()) as { ok?: boolean; channels?: CuratedApiChannel[]; error?: string };
      const raw = Array.isArray(data?.channels) ? data.channels : [];
      const mapped: LiveChannel[] = raw
        .filter((ch) => Boolean(ch?.streamUrl && /^https?:\/\//i.test(ch.streamUrl)))
        .map((ch) => ({
          id: ch.id,
          name: ch.name,
          group: ch.group || 'Live TV',
          logo: ch.logo,
          thumbnail: ch.thumbnail || ch.logo,
          streamUrl: ch.streamUrl,
          playlistId: ch.playlistId || 'curated',
          playlistName: ch.playlistName || 'Verified IPTV',
          isLive: true,
          country: ch.country,
          language: ch.language,
          headers: ch.headers,
          needsRemux: ch.needsRemux,
          fallbackFeeds: ch.fallbackFeeds,
        }));

      if (mapped.length > 0) {
        curatedCache = { channels: mapped, expiresAt: Date.now() + 5 * 60 * 1000 };
      }
      return { channels: mapped, error: data?.error };
    } catch (err) {
      return {
        channels: curatedCache?.channels || [],
        error: err instanceof Error ? err.message : 'Unable to fetch curated channels',
      };
    }
  },

  clearCache(): void {
    curatedCache = null;
    clearIptvParserCache();
  },
};

