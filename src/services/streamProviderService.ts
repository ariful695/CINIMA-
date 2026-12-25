import {
  MediaType,
  StreamResolutionResult,
  StreamSource,
  SubtitleTrack,
} from '../types/media';
import { archiveMovieService } from './archiveMovieService';
import { bengaliSerialService } from './bengaliSerialService';
import { dejavuApiService } from './dejavuApiService';
import { nuvioService } from './nuvioService';
import { storageService } from './storageService';
import { stremioAddonService } from './stremioAddonService';
import { tmdbService } from './tmdbService';
import { cloudStreamProviderResolver } from './cloudStreamProviderResolver';
import {
  getCanonicalStreamTargetUrl,
  isAllowedStreamLanguage,
  isLiveTvProviderMetadata,
  isPlavioHdSource,
} from '../utils/streamFilters';
import { doesTextMatchTargetEpisode, extractEpisodeSignals } from '../utils/episodeMatcher';
import { EpisodeMappingResult, fetchClientEpisodeMapping } from '../utils/episodeMapping';

export interface StreamQueryParams {
  tmdbId: number;
  imdbId?: string;
  dejavuId?: string;
  archiveIdentifier?: string;
  mediaType: MediaType;
  title: string;
  genreIds?: number[];
  originalLanguage?: string;
  releaseYear?: number;
  seasonNumber?: number;
  episodeNumber?: number;
  episodeTitle?: string;
  bengaliSerialSlug?: string;
  preferredVideoId?: string;
  runtimeMinutes?: number;
}

export interface StreamResolveOptions {
  onProgress?: (result: StreamResolutionResult) => void;
}

export interface IStreamProviderService {
  resolveMovieStreams(
    params: StreamQueryParams,
    options?: StreamResolveOptions
  ): Promise<StreamResolutionResult>;
  resolveEpisodeStreams(
    params: StreamQueryParams,
    options?: StreamResolveOptions
  ): Promise<StreamResolutionResult>;
}

export interface IFullStreamProviderService extends IStreamProviderService {
  prefetchStreams(params: StreamQueryParams): void;
  subscribeAndResolveStreams(
    params: StreamQueryParams,
    onUpdate: (result: StreamResolutionResult, isDone: boolean) => void
  ): () => void;
  clearCache(): void;
}

function createTextBlobUrl(content: string, mime = 'text/vtt'): string {
  const blob = new Blob([content], { type: mime });
  return URL.createObjectURL(blob);
}

/**
 * Converts standard .srt subtitle text into browser-compatible WebVTT Blob URL.
 */
export function convertSrtToVttBlobUrl(srtText: string): string {
  const cleanText = srtText.replace(/^\uFEFF/, '');
  const vttBody = cleanText
    .replace(/\r+/g, '')
    .replace(/(\d{2}:\d{2}:\d{2}),(\d{3})/g, '$1.$2');
  const fullVtt = vttBody.trim().startsWith('WEBVTT')
    ? vttBody
    : `WEBVTT\n\n${vttBody}`;
  return createTextBlobUrl(fullVtt, 'text/vtt');
}

export async function resolveSubtitleTrackUrl(track: SubtitleTrack): Promise<string> {
  if (track.url.startsWith('blob:')) {
    return track.url;
  }
  try {
    const fetchUrl = track.url.startsWith('/api/')
      ? track.url
      : `/api/proxy?url=${encodeURIComponent(track.url)}`;
    let res = await fetch(fetchUrl);
    if (!res.ok && !track.url.startsWith('/api/')) {
      res = await fetch(`/api/stream-proxy?url=${encodeURIComponent(track.url)}`);
    }
    if (!res.ok) return track.url;
    const text = (await res.text()).replace(/^\uFEFF/, '');
    if (track.format === 'srt' || !text.trim().startsWith('WEBVTT')) {
      return convertSrtToVttBlobUrl(text);
    }
    return createTextBlobUrl(text, 'text/vtt');
  } catch {
    return track.url;
  }
}

function interpolateTemplate(template: string, params: StreamQueryParams): string {
  return template
    .replace(/\{tmdbId\}/g, String(params.tmdbId))
    .replace(/\{imdbId\}/g, params.imdbId || `tmdb-${params.tmdbId}`)
    .replace(/\{mediaType\}/g, params.mediaType)
    .replace(/\{title\}/g, encodeURIComponent(params.title))
    .replace(/\{season\}/g, String(params.seasonNumber ?? 1))
    .replace(/\{episode\}/g, String(params.episodeNumber ?? 1));
}

export const ISO_TO_LANG_NAME: Record<string, string> = {
  en: 'English',
  hi: 'Hindi',
  bn: 'Bengali',
  ja: 'Japanese',
  ko: 'Korean',
  zh: 'Chinese',
  es: 'Spanish',
  fr: 'French',
  de: 'German',
  it: 'Italian',
  pt: 'Portuguese',
  ru: 'Russian',
  ta: 'Tamil',
  te: 'Telugu',
  ml: 'Malayalam',
  kn: 'Kannada',
  mr: 'Marathi',
  pa: 'Punjabi',
  ar: 'Arabic',
  tr: 'Turkish',
  th: 'Thai',
  id: 'Indonesian',
};

function getDefaultAudioLanguage(originalLanguage?: string): string {
  if (!originalLanguage) return 'Original';
  return ISO_TO_LANG_NAME[originalLanguage.trim().toLowerCase()] || 'Original';
}

function getOriginalLanguageRegex(originalLanguage?: string): RegExp {
  const langName = getDefaultAudioLanguage(originalLanguage);
  if (langName === 'Original') return /\boriginal\b/i;
  const code = (originalLanguage || '').trim().toLowerCase();
  const extraCode = code && code.length === 2 ? `|${code}` : '';
  return new RegExp(`\\b(${langName.toLowerCase()}${extraCode})\\b`, 'i');
}

function getPreferredAudioRegex(): RegExp | null {
  try {
    const pref = localStorage.getItem('kinostream_preferred_audio')?.trim();
    if (!pref) return null;
    const escaped = pref.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    return new RegExp(`\\b${escaped}\\b`, 'i');
  } catch {
    return null;
  }
}

async function resolveFromCustomEndpoints(
  params: StreamQueryParams
): Promise<{ sources: StreamSource[]; subtitles: SubtitleTrack[] }> {
  const endpoints = storageService.getJsonEndpoints().filter((e) => e.enabled);
  const sources: StreamSource[] = [];
  const subtitles: SubtitleTrack[] = [];
  const fallbackLang = getDefaultAudioLanguage(params.originalLanguage);

  for (const endpoint of endpoints) {
    const resolvedUrl = interpolateTemplate(endpoint.urlTemplate, params);

    if (endpoint.format === 'hls' || resolvedUrl.includes('.m3u8')) {
      sources.push({
        id: `${endpoint.id}-hls`,
        providerName: endpoint.name,
        label: `${endpoint.name} · Adaptive HLS`,
        quality: 'Auto (HLS)',
        url: resolvedUrl,
        format: 'hls',
        audioLanguage: fallbackLang,
        note: 'Custom configured stream feed',
        isDirectPlayable: true,
      });
      continue;
    }

    if (endpoint.format === 'embed' || resolvedUrl.includes('/embed')) {
      sources.push({
        id: `${endpoint.id}-embed`,
        providerName: endpoint.name,
        label: `${endpoint.name} · Web Stream`,
        quality: '1080p Web',
        url: resolvedUrl,
        format: 'embed',
        audioLanguage: fallbackLang,
        note: 'Custom configured embed stream provider',
        isDirectPlayable: true,
      });
      continue;
    }

    if (endpoint.format === 'mp4' || resolvedUrl.endsWith('.mp4')) {
      sources.push({
        id: `${endpoint.id}-mp4`,
        providerName: endpoint.name,
        label: `${endpoint.name} · Direct MP4`,
        quality: '1080p',
        url: resolvedUrl,
        format: 'mp4',
        audioLanguage: fallbackLang,
        note: 'Custom direct video mirror',
        isDirectPlayable: true,
      });
      continue;
    }

    const controller = new AbortController();
    const timerFn = typeof window !== 'undefined' ? window.setTimeout : setTimeout;
    const clearTimerFn = typeof window !== 'undefined' ? window.clearTimeout : clearTimeout;
    const timeout = timerFn(() => controller.abort(), 6000);
    try {
      const response = await fetch(`/api/proxy?url=${encodeURIComponent(resolvedUrl)}`, {
        signal: controller.signal,
      });
      if (!response.ok) continue;
      const payload = (await response.json()) as {
        streams?: Array<{
          url: string;
          quality?: string;
          format?: 'hls' | 'mp4';
          label?: string;
          language?: string;
        }>;
        subtitles?: Array<{
          url: string;
          label?: string;
          language?: string;
          format?: 'vtt' | 'srt';
        }>;
      };

      (payload.streams || []).forEach((s, idx) => {
        if (!s.url) return;
        sources.push({
          id: `${endpoint.id}-json-${idx}`,
          providerName: endpoint.name,
          label: s.label || `${endpoint.name} · ${s.quality || 'HD'}`,
          quality: s.quality || '1080p',
          url: s.url,
          format: s.format || (s.url.includes('.m3u8') ? 'hls' : 'mp4'),
          audioLanguage: s.language || fallbackLang,
          isDirectPlayable: true,
        });
      });

      (payload.subtitles || []).forEach((sub, idx) => {
        if (!sub.url) return;
        subtitles.push({
          id: `${endpoint.id}-sub-${idx}`,
          label: sub.label || sub.language || `Subtitle ${idx + 1}`,
          language: sub.language || 'en',
          url: sub.url,
          format: sub.format || (sub.url.endsWith('.srt') ? 'srt' : 'vtt'),
        });
      });
    } catch {
      // Skip unreachable custom endpoint
    } finally {
      clearTimerFn(timeout);
    }
  }

  return { sources, subtitles };
}

async function resolvePdfDirectoryProviders(
  params: StreamQueryParams,
  effectiveType: MediaType
): Promise<StreamSource[]> {
  const results: StreamSource[] = [];
  const p2pEnabled = storageService.getP2PTorrentEnabled();
  const bridges = storageService.getCustomBridgeServers().filter((b) => b.enabled && b.type !== 'xtream');

  const tasks: Promise<void>[] = [];

  // PDF #38: PeerTube decentralized direct MP4/HLS streams (strictly filtered by title/year/duration on server)
  if (params.title && params.title.trim().length >= 2) {
    const q =
      effectiveType === 'tv' && params.seasonNumber && params.episodeNumber
        ? `${params.title} S${String(params.seasonNumber).padStart(2, '0')}E${String(params.episodeNumber).padStart(2, '0')}`
        : params.title;
    const ptParams = new URLSearchParams({
      query: q,
      mediaType: effectiveType,
      ...(params.releaseYear ? { year: String(params.releaseYear) } : {}),
      ...(params.runtimeMinutes && params.runtimeMinutes > 0
        ? { runtime: String(Math.round(params.runtimeMinutes)) }
        : {}),
    });
    tasks.push(
      fetch(`/api/providers/peertube?${ptParams.toString()}`)
        .then((r) => (r.ok ? r.json() : null))
        .then((data: { ok?: boolean; items?: Array<{ title: string; quality: string; language: string; format: 'hls' | 'mp4'; url: string; duration?: number }> } | null) => {
          if (!data?.ok || !Array.isArray(data.items)) return;
          data.items.forEach((it, idx) => {
            if (!it.url) return;
            results.push({
              id: `peertube-${params.tmdbId}-${idx}`,
              providerName: 'PeerTube',
              label: `${it.title.slice(0, 56)} · ${it.quality}`,
              quality: it.quality || 'HD',
              url: it.url,
              format: it.format === 'hls' ? 'hls' : 'mp4',
              audioLanguage: it.language || 'English',
              isDirectPlayable: true,
              durationSec: it.duration && it.duration > 0 ? Math.round(it.duration) : undefined,
            });
          });
        })
        .catch(() => {})
    );
  }

  // PDF #14 (Zilean) + #17 (Debrid Media Manager) & PDF #20 (Popcorn Time) when P2P is active
  if (p2pEnabled && params.imdbId && /^tt\d{5,}$/i.test(params.imdbId)) {
    const zParams = new URLSearchParams({ imdbId: params.imdbId });
    if (effectiveType === 'tv' && params.seasonNumber && params.episodeNumber) {
      zParams.set('season', String(params.seasonNumber));
      zParams.set('episode', String(params.episodeNumber));
    }
    tasks.push(
      fetch(`/api/providers/zilean?${zParams.toString()}`)
        .then((r) => (r.ok ? r.json() : null))
        .then((data: { ok?: boolean; items?: Array<{ rawTitle: string; resolution: string; sizeBytes: number; languages: string[]; infoHash: string }> } | null) => {
          if (!data?.ok || !Array.isArray(data.items)) return;
          data.items.slice(0, 12).forEach((it, idx) => {
            const sizeGb = it.sizeBytes > 0 ? `${(it.sizeBytes / (1024 * 1024 * 1024)).toFixed(2)} GB` : undefined;
            const streamUrl = `/api/torrent/stream?infoHash=${encodeURIComponent(it.infoHash)}&title=${encodeURIComponent(it.rawTitle)}`;
            results.push({
              id: `zilean-dmm-${params.tmdbId}-${idx}`,
              providerName: 'Zilean · DMM',
              label: it.rawTitle.slice(0, 62),
              quality: it.resolution || '1080p',
              url: streamUrl,
              format: 'mp4',
              audioLanguage: it.languages?.[0] || 'English',
              sizeLabel: sizeGb,
              isDirectPlayable: false,
            });
          });
        })
        .catch(() => {})
    );

    const pParams = new URLSearchParams({
      imdbId: params.imdbId,
      mediaType: effectiveType,
      ...(effectiveType === 'tv' && params.seasonNumber && params.episodeNumber
        ? { season: String(params.seasonNumber), episode: String(params.episodeNumber) }
        : {}),
    });
    tasks.push(
      fetch(`/api/providers/popcorntime?${pParams.toString()}`)
        .then((r) => (r.ok ? r.json() : null))
        .then((data: { ok?: boolean; items?: Array<{ title: string; quality: string; language: string; magnetUrl: string; seeds: number; filesize?: string }> } | null) => {
          if (!data?.ok || !Array.isArray(data.items)) return;
          data.items.slice(0, 8).forEach((it, idx) => {
            const hashMatch = it.magnetUrl.match(/btih:([a-fA-F0-9]{40}|[A-Za-z2-7]{32})/i);
            const infoHash = hashMatch?.[1] || '';
            if (!infoHash) return;
            const streamUrl = `/api/torrent/stream?infoHash=${encodeURIComponent(infoHash)}&magnet=${encodeURIComponent(it.magnetUrl)}&title=${encodeURIComponent(it.title)}`;
            results.push({
              id: `popcorntime-${params.tmdbId}-${idx}`,
              providerName: 'Popcorn Time',
              label: it.title.slice(0, 62),
              quality: it.quality || '1080p',
              url: streamUrl,
              format: 'mp4',
              audioLanguage: ISO_TO_LANG_NAME[it.language] || it.language || 'English',
              seeders: it.seeds,
              sizeLabel: it.filesize,
              isDirectPlayable: false,
            });
          });
        })
        .catch(() => {})
    );
  }

  // Self-hosted bridges: Jellyfin (#26), Emby (#28), Prowlarr (#12), Jackett (#13), Orion (#31/#46)
  for (const bridge of bridges) {
    tasks.push(
      fetch('/api/providers/custom-bridge', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          type: bridge.type,
          baseUrl: bridge.baseUrl,
          apiKey: bridge.apiKey,
          action: 'search',
          query: params.title,
          imdbId: params.imdbId,
        }),
      })
        .then((r) => (r.ok ? r.json() : null))
        .then((data: { ok?: boolean; items?: Array<{ title?: string; Title?: string; streamUrl?: string; MagnetUri?: string; magnetUrl?: string; InfoHash?: string; Link?: string; Seeders?: number }> } | null) => {
          if (!data?.ok || !Array.isArray(data.items)) return;
          data.items.slice(0, 6).forEach((it, idx) => {
            if (it.streamUrl) {
              results.push({
                id: `bridge-${bridge.id}-${idx}`,
                providerName: bridge.name,
                label: (it.title || params.title).slice(0, 60),
                quality: '1080p',
                url: it.streamUrl,
                format: 'mp4',
                audioLanguage: getDefaultAudioLanguage(params.originalLanguage),
                isDirectPlayable: true,
              });
            } else if (p2pEnabled && (it.MagnetUri || it.magnetUrl || it.InfoHash)) {
              const mag = it.MagnetUri || it.magnetUrl || '';
              const hashMatch = mag.match(/btih:([a-fA-F0-9]{40})/i);
              const ih = it.InfoHash || hashMatch?.[1] || '';
              if (!ih) return;
              results.push({
                id: `bridge-${bridge.id}-${idx}`,
                providerName: bridge.name,
                label: (it.Title || it.title || params.title).slice(0, 60),
                quality: '1080p',
                url: `/api/torrent/stream?infoHash=${encodeURIComponent(ih)}${mag ? `&magnet=${encodeURIComponent(mag)}` : ''}`,
                format: 'mp4',
                audioLanguage: 'English',
                seeders: it.Seeders,
                isDirectPlayable: false,
              });
            }
          });
        })
        .catch(() => {})
    );
  }

  await Promise.allSettled(tasks);
  return results;
}

async function resolveArchiveStreams(params: StreamQueryParams): Promise<StreamSource[]> {
  if (!params.archiveIdentifier) {
    return [];
  }
  try {
    return await archiveMovieService.resolveStreamsForIdentifier(
      params.archiveIdentifier,
      params.originalLanguage
    );
  } catch {
    return [];
  }
}

async function resolveTmdbTrailers(params: StreamQueryParams): Promise<StreamSource[]> {
  if (!params.tmdbId || params.archiveIdentifier || params.dejavuId) return [];

  try {
    const videos = await tmdbService.getMediaVideos(params.tmdbId, params.mediaType);
    const trailers = videos.filter(
      (v) => v.site === 'YouTube' && (v.type === 'Trailer' || v.type === 'Teaser' || v.official)
    );

    return trailers.slice(0, 2).map((v) => ({
      id: `tmdb-trailer-${v.key}`,
      providerName: 'TMDB & YouTube',
      label: `${v.name || 'Official Trailer'} · HD`,
      quality: '1080p Official',
      url: `https://www.youtube-nocookie.com/embed/${v.key}?autoplay=1&rel=0`,
      format: 'youtube',
      note: 'Official HD studio trailer',
      isDefault: false,
      isDirectPlayable: true,
    }));
  } catch {
    return [];
  }
}

function matchesEpisodeFilter(
  source: StreamSource,
  params: StreamQueryParams,
  mapping?: EpisodeMappingResult | null
): boolean {
  if (source.id.startsWith('bengali-') || source.isFullEpisode) return true;
  if (params.mediaType !== 'tv' || !params.seasonNumber || !params.episodeNumber) return true;
  if (source.format === 'youtube' && !source.isFullEpisode) return true;

  // Reject oversized untagged TV sources (>6GB) that lack explicit episode identifiers
  if (source.sizeLabel) {
    const gbMatch = source.sizeLabel.match(/^([\d.]+)GB$/i);
    const sizeGb = gbMatch ? parseFloat(gbMatch[1]) : 0;
    if (sizeGb > 6 && !source.isVerified) {
      const sig = extractEpisodeSignals(`${source.label || ''} ${source.note || ''}`);
      if (sig.pairs.length === 0 && sig.episodesOnly.length === 0) {
        return false;
      }
    }
  }

  return doesTextMatchTargetEpisode({
    primaryText: source.label,
    fullText: `${source.label || ''} ${source.note || ''}`,
    season: params.seasonNumber,
    episode: params.episodeNumber,
    absoluteEpisode: mapping?.absoluteEpisode,
    alternatePairs: mapping?.alternatePairs,
    episodeTitle: mapping?.episodeTitle || params.episodeTitle,
    conflictingEpisodeTitles: mapping?.conflictingEpisodeTitles,
    hasFileIdx: false,
  });
}

function getQualityMatchDelta(qualityStr: string, preferredQuality: string): number {
  const pref = (preferredQuality || '720p').toLowerCase().trim();
  const q = (qualityStr || '').toLowerCase();
  // Always prioritize fast 720p HD when Auto or 720p is preferred
  if (!pref || pref === 'auto' || pref.includes('720')) {
    if (q.includes('720')) return -4.2;
    if (q === 'hd') return -2.2;
    if (q.includes('1080') || q.includes('fhd')) return -1.2;
    if (q.includes('480')) return -0.8;
    if (q.includes('2160') || q.includes('4k')) return 0.8;
    return 0;
  }
  if ((pref.includes('4k') || pref.includes('2160')) && (q.includes('4k') || q.includes('2160'))) return -4.2;
  if (pref.includes('1080') && q.includes('1080')) return -4.2;
  if (pref.includes('480') && q.includes('480')) return -4.2;
  if (pref.includes('360') && q.includes('360')) return -4.2;
  if (q.includes('720')) return -1.0;
  return 0.6;
}

function rankSource(
  s: StreamSource,
  preferredRegex: RegExp | null,
  originalRegex: RegExp,
  mediaType?: MediaType,
  preferredQuality = '720p'
): number {
  if (s.format === 'youtube' && !s.isFullEpisode) return 80;
  if (s.format === 'youtube' && s.isFullEpisode) return 35;
  if (s.format === 'embed') return 20;
  const meta = `${s.audioLanguage || ''} ${s.label} ${s.note || ''}`;
  const audioOnly = `${s.audioLanguage || ''} ${s.label || ''}`;
  const isP2P = s.url.includes('/api/torrent/stream');
  const isRemux = s.url.includes('remux=1');
  const isDirectInstant = !isP2P && !isRemux && s.isDirectPlayable !== false;

  // Instant direct HTTP/HLS/MP4 streams from ANY fast provider outrank remux=1 and P2P torrents so playback starts immediately.
  // Keep community PeerTube uploads below verified catalog scrapers (still above P2P).
  let score = isDirectInstant
    ? s.providerName === 'PeerTube'
      ? 0.5
      : s.isVerified
      ? -12
      : -9.5
    : !isP2P
    ? 2
    : 14;
  if (mediaType === 'tv') {
    const epSig = extractEpisodeSignals(s.label || '');
    const hasExplicitEpTag = Boolean(s.isVerified || epSig.pairs.length > 0 || epSig.episodesOnly.length > 0);
    if (hasExplicitEpTag) {
      score -= 4.5;
    } else if (/^\s*(?:1080p|720p|480p|2160p|4k)\b/i.test(s.label || '') && !isP2P) {
      score += 5.0;
    }
  }
  if (isDirectInstant && s.format === 'mp4') {
    score -= 3.2;
  } else if (isDirectInstant && (s.format === 'hls' || s.url.includes('.m3u8'))) {
    score -= 2.4;
  }

  // Only detect Hindi from actual audio language / title tags — never blindly assume a provider's stream is Hindi!
  const hasExplicitHindi =
    /(?<![a-z0-9])(hindi|hin|bollywood|hindustani)(?![a-z0-9])|🇮🇳/i.test(audioOnly);
  const matchesUserPref = Boolean(preferredRegex && preferredRegex.test(audioOnly));
  if (matchesUserPref) {
    score -= isP2P ? 7.0 : 16.0;
  } else if (hasExplicitHindi && !preferredRegex) {
    score -= isP2P ? 6.0 : 14.0;
  } else if (hasExplicitHindi) {
    score -= 4.0;
  } else if (/(dual|multi)|\+/i.test(audioOnly)) {
    score -= 1.0;
  } else if (originalRegex.test(audioOnly)) {
    score += 0.2;
  } else if (/(english|eng)/i.test(audioOnly)) {
    score += 0.6;
  } else if (/(bengali|tamil|telugu|malayalam|kannada|french|russian|spanish|german)/i.test(audioOnly)) {
    score += 3.5;
  } else {
    score += 1.0;
  }

  score += getQualityMatchDelta(s.quality, preferredQuality);
  if (/(cam|hdcam|ts|telesync|hdts)/i.test(meta)) score += 6;
  if (/(hevc|x265|h265|\.mkv)/i.test(meta) && isRemux) score += 1.5;
  return score;
}

function mergeResults(
  lists: StreamSource[][],
  params: StreamQueryParams,
  mapping?: EpisodeMappingResult | null
): StreamSource[] {
  const deduplicated = new Map<string, StreamSource>();
  const seenIds = new Set<string>();
  const p2pEnabled = storageService.getP2PTorrentEnabled();
  const preferredQuality = storageService.getPreferredQuality();

  for (const list of lists) {
    for (const s of list) {
      if (!s.url || !matchesEpisodeFilter(s, params, mapping)) continue;
      if (!p2pEnabled && s.url.includes('/api/torrent/stream')) continue;
      if (!isAllowedStreamLanguage(s.audioLanguage, s.label)) continue;
      if (
        isLiveTvProviderMetadata({
          id: s.id,
          name: `${s.providerName || ''} ${s.extensionName || ''} ${s.label || ''}`,
          url: s.url,
        })
      ) {
        continue;
      }
      const langKey = (s.audioLanguage || '').trim().toLowerCase();
      const canonicalUrl = getCanonicalStreamTargetUrl(s.url) || s.url.trim().toLowerCase();
      const key = `${canonicalUrl}::${langKey}`;
      const existing = deduplicated.get(key);
      if (!existing) {
        let uniqueId = s.id;
        let suffix = 2;
        while (seenIds.has(uniqueId)) {
          uniqueId = `${s.id}-${suffix++}`;
        }
        seenIds.add(uniqueId);
        deduplicated.set(key, { ...s, id: uniqueId, isDefault: false });
      } else {
        if (s.extensionName && !existing.extensionName) {
          existing.extensionName = s.extensionName;
        }
        if (s.isVerified && !existing.isVerified) {
          existing.isVerified = true;
        }
      }
    }
  }

  const preferredRegex = getPreferredAudioRegex();
  const originalRegex = getOriginalLanguageRegex(params.originalLanguage);

  const allSources = Array.from(deduplicated.values()).sort((a, b) => {
    const aIsP2P = a.url.includes('/api/torrent/stream');
    const bIsP2P = b.url.includes('/api/torrent/stream');
    const aIsDirect = !aIsP2P && a.isDirectPlayable !== false && !a.url.includes('remux=1');
    const bIsDirect = !bIsP2P && b.isDirectPlayable !== false && !b.url.includes('remux=1');
    if (aIsDirect !== bIsDirect) {
      // Any fast direct non-remux HTTP/HLS/MP4 provider beats remux and P2P
      return aIsDirect ? -1 : 1;
    }
    const diff =
      rankSource(a, preferredRegex, originalRegex, params.mediaType, preferredQuality) -
      rankSource(b, preferredRegex, originalRegex, params.mediaType, preferredQuality);
    if (Math.abs(diff) > 0.01) return diff;
    if (a.format !== b.format) {
      if (a.format === 'mp4') return -1;
      if (b.format === 'mp4') return 1;
      return a.format === 'hls' ? -1 : 1;
    }
    return (b.seeders || 0) - (a.seeders || 0);
  });

  if (allSources.length > 0) {
    allSources[0].isDefault = true;
  }
  return allSources;
}

function deduplicateSubtitles(tracks: SubtitleTrack[]): SubtitleTrack[] {
  const seen = new Set<string>();
  const result: SubtitleTrack[] = [];
  for (const sub of tracks) {
    if (!sub?.url) continue;
    const key = `${(sub.language || '').trim().toLowerCase()}::${sub.url}`;
    if (seen.has(key)) continue;
    seen.add(key);
    result.push(sub);
  }
  return result;
}

function isLikelyAnimeTitle(params: StreamQueryParams): boolean {
  if (params.genreIds?.includes(16)) return true;
  if (['ja', 'zh', 'ko'].includes(params.originalLanguage || '')) return true;
  return false;
}

class DecoupledStreamProviderService implements IFullStreamProviderService {
  private async resolveStreamsInternal(
    params: StreamQueryParams,
    effectiveType: MediaType,
    options?: StreamResolveOptions
  ): Promise<StreamResolutionResult> {
    const emptyRes: StreamResolutionResult = { sources: [], subtitles: [] };
    const toggles = storageService.getProviderToggles();
    const isBengaliCandidate = bengaliSerialService.isBengaliSerialOrCartoon({
      title: params.title,
      originalLanguage: params.originalLanguage,
      bengaliSerialSlug: params.bengaliSerialSlug,
    });
    const isCustomBengaliOnly = Boolean(
      params.bengaliSerialSlug || (params.tmdbId >= 895000 && params.tmdbId <= 899999)
    );

    const nuvioSources: StreamSource[] = [];
    const nuvioSubtitles: SubtitleTrack[] = [];
    let archiveSources: StreamSource[] = [];
    const stremioSources: StreamSource[] = [];
    let customRes: StreamResolutionResult = { sources: [], subtitles: [] };
    let dejavuRes: StreamResolutionResult = { sources: [], subtitles: [] };
    let bengaliSources: StreamSource[] = [];
    let officialEpisodeSources: StreamSource[] = [];
    let pdfDirectorySources: StreamSource[] = [];
    let settled = false;

    let episodeMapping: EpisodeMappingResult | null = null;
    const episodeMappingPromise: Promise<EpisodeMappingResult | null> =
      effectiveType === 'tv' && params.tmdbId && params.seasonNumber && params.episodeNumber && !isCustomBengaliOnly
        ? fetchClientEpisodeMapping({
            tmdbId: params.tmdbId,
            imdbId: params.imdbId,
            season: params.seasonNumber,
            episode: params.episodeNumber,
          })
            .then((res) => {
              episodeMapping = res;
              return res;
            })
            .catch(() => null)
        : Promise.resolve(null);

    const buildSnapshot = (): StreamResolutionResult => {
      const isBengaliRestricted = isBengaliCandidate || isCustomBengaliOnly;
      const stripDisallowed = (list: StreamSource[]) =>
        isBengaliRestricted ? list.filter((s) => s.format !== 'youtube') : list;

      const verifiedArchive = archiveSources.map((s) => ({ ...s, isVerified: true }));
      const rawCandidates = mergeResults(
        [
          stripDisallowed(verifiedArchive),
          stripDisallowed(bengaliSources),
          stripDisallowed(nuvioSources),
          stripDisallowed(stremioSources),
          stripDisallowed(pdfDirectorySources),
          stripDisallowed(officialEpisodeSources),
          stripDisallowed(dejavuRes.sources),
          stripDisallowed(customRes.sources),
        ],
        params,
        episodeMapping
      );

      let cloudStreamSources: StreamSource[] = [];
      if (toggles.cloudstream !== false && rawCandidates.length > 0) {
        try {
          cloudStreamSources = stripDisallowed(
            cloudStreamProviderResolver.resolveStreams(params, rawCandidates)
          );
        } catch {
          cloudStreamSources = [];
        }
      }

      const allSources = mergeResults([rawCandidates, cloudStreamSources], params, episodeMapping);
      return {
        sources: allSources,
        subtitles: deduplicateSubtitles([
          ...nuvioSubtitles,
          ...customRes.subtitles,
          ...dejavuRes.subtitles,
        ]),
      };
    };

    const emitProgress = () => {
      if (settled || !options?.onProgress) return;
      try {
        const snap = buildSnapshot();
        if (snap.sources.length > 0 || snap.subtitles.length > 0) {
          options.onProgress(snap);
        }
      } catch {
        // Ignore progress listener failure
      }
    };

    await Promise.allSettled([
      toggles.nuvio !== false && !isCustomBengaliOnly
        ? nuvioService
            .resolveStreams(
              {
                tmdbId: params.tmdbId,
                mediaType: effectiveType,
                title: params.title,
                releaseYear: params.releaseYear,
                seasonNumber: params.seasonNumber,
                episodeNumber: params.episodeNumber,
                isArchiveItem: Boolean(params.archiveIdentifier || params.dejavuId),
              },
              (batch) => {
                if (batch.sources.length > 0) nuvioSources.push(...batch.sources);
                if (batch.subtitles.length > 0) nuvioSubtitles.push(...batch.subtitles);
                emitProgress();
              }
            )
            .catch(() => emptyRes)
        : Promise.resolve(emptyRes),

      resolveArchiveStreams(params)
        .then((res) => {
          archiveSources = res;
          if (res.length > 0) emitProgress();
        })
        .catch(() => []),

      toggles.stremio !== false && !isCustomBengaliOnly
        ? stremioAddonService
            .resolveStreams(
              {
                tmdbId: params.tmdbId,
                imdbId: params.imdbId,
                mediaType: effectiveType,
                title: params.title,
                releaseYear: params.releaseYear,
                seasonNumber: params.seasonNumber,
                episodeNumber: params.episodeNumber,
              },
              (batch) => {
                if (batch.length > 0) {
                  stremioSources.push(...batch);
                  emitProgress();
                }
              }
            )
            .catch(() => [] as StreamSource[])
        : Promise.resolve([] as StreamSource[]),

      resolveFromCustomEndpoints(params)
        .then((res) => {
          customRes = res;
          if (res.sources.length > 0 || res.subtitles.length > 0) emitProgress();
        })
        .catch(() => emptyRes),

      toggles.dejavu !== false && !isCustomBengaliOnly
        ? dejavuApiService
            .resolveStreamsForTitle({
              dejavuId: params.dejavuId,
              title: params.title,
              mediaType: effectiveType,
            })
            .then((res) => {
              dejavuRes = res;
              if (res.sources.length > 0 || res.subtitles.length > 0) emitProgress();
            })
            .catch(() => emptyRes)
        : Promise.resolve(emptyRes),

      toggles.bengali_serials !== false && isBengaliCandidate
        ? bengaliSerialService
            .resolveStreams({
              title: params.title,
              seasonNumber: params.seasonNumber,
              episodeNumber: params.episodeNumber,
              episodeTitle: params.episodeTitle,
              preferredVideoId: params.preferredVideoId,
            })
            .then((res) => {
              bengaliSources = res;
              if (res.length > 0) emitProgress();
            })
            .catch(() => [] as StreamSource[])
        : Promise.resolve([] as StreamSource[]),

      !isCustomBengaliOnly
        ? (() => {
            const ytQs = new URLSearchParams({
              title: params.title,
              mediaType: effectiveType,
              year: String(params.releaseYear || ''),
              lang: String(params.originalLanguage || ''),
              isAnime: isLikelyAnimeTitle(params) ? '1' : '0',
              ...(params.runtimeMinutes && params.runtimeMinutes > 0
                ? { runtime: String(Math.round(params.runtimeMinutes)) }
                : {}),
              ...(effectiveType === 'tv'
                ? {
                    season: String(params.seasonNumber || 1),
                    episode: String(params.episodeNumber || 1),
                  }
                : {}),
            });
            return fetch(`/api/youtube/streams?${ytQs.toString()}`)
              .then((r) => (r.ok ? r.json() : null))
              .then((ytData) => {
                if (Array.isArray(ytData?.sources) && ytData.sources.length > 0) {
                  const verifiedOnly = (ytData.sources as StreamSource[]).filter(
                    (s) => Boolean(s?.isVerified)
                  );
                  if (verifiedOnly.length > 0) {
                    officialEpisodeSources = verifiedOnly;
                    emitProgress();
                  }
                }
              })
              .catch(() => {});
          })()
        : Promise.resolve(),

      !isCustomBengaliOnly
        ? resolvePdfDirectoryProviders(params, effectiveType)
            .then((res) => {
              if (res.length > 0) {
                pdfDirectorySources = res;
                emitProgress();
              }
            })
            .catch(() => {})
        : Promise.resolve(),
    ]);

    await episodeMappingPromise;
    settled = true;
    const finalResult = buildSnapshot();

    if (finalResult.sources.length === 0) {
      // Never auto-play a YouTube trailer when no real movie/series streams were found
      return finalResult;
    }

    return finalResult;
  }

  private sharedJobs = new Map<
    string,
    {
      createdAt: number;
      latest: StreamResolutionResult;
      done: boolean;
      listeners: Set<(result: StreamResolutionResult, isDone: boolean) => void>;
      promise: Promise<StreamResolutionResult>;
    }
  >();

  private getJobKey(params: StreamQueryParams): string {
    const ep = params.mediaType === 'tv' ? `s${params.seasonNumber || 1}e${params.episodeNumber || 1}` : 'm';
    return `${params.mediaType}:${params.tmdbId}:${ep}:${params.archiveIdentifier || ''}:${params.dejavuId || ''}:${params.preferredVideoId || ''}`;
  }

  private getOrStartSharedJob(params: StreamQueryParams) {
    const key = this.getJobKey(params);
    const existing = this.sharedJobs.get(key);
    const ttlMs = existing?.done ? 3 * 60 * 1000 : 45 * 1000;
    if (existing && Date.now() - existing.createdAt < ttlMs) {
      return existing;
    }

    const job = {
      createdAt: Date.now(),
      latest: { sources: [], subtitles: [] } as StreamResolutionResult,
      done: false,
      listeners: new Set<(result: StreamResolutionResult, isDone: boolean) => void>(),
      promise: Promise.resolve({ sources: [], subtitles: [] } as StreamResolutionResult),
    };

    const notify = (res: StreamResolutionResult, isDone: boolean) => {
      job.latest = res;
      if (isDone) job.done = true;
      job.listeners.forEach((cb) => {
        try {
          cb(res, isDone);
        } catch {}
      });
    };

    const effectiveType: MediaType = params.mediaType === 'tv' ? 'tv' : 'movie';
    job.promise = this.resolveStreamsInternal(params, effectiveType, {
      onProgress: (partial) => notify(partial, false),
    })
      .then((finalRes) => {
        notify(finalRes, true);
        return finalRes;
      })
      .catch(() => {
        const empty: StreamResolutionResult = { sources: [], subtitles: [] };
        notify(empty, true);
        return empty;
      });

    this.sharedJobs.set(key, job);
    // Prune stale jobs
    if (this.sharedJobs.size > 16) {
      const oldestKey = this.sharedJobs.keys().next().value;
      if (oldestKey && oldestKey !== key) this.sharedJobs.delete(oldestKey);
    }
    return job;
  }

  clearCache(): void {
    this.sharedJobs.clear();
    void nuvioService.clearServerCache();
  }

  prefetchStreams(params: StreamQueryParams): void {
    this.getOrStartSharedJob(params);
  }

  subscribeAndResolveStreams(
    params: StreamQueryParams,
    onUpdate: (result: StreamResolutionResult, isDone: boolean) => void
  ): () => void {
    const job = this.getOrStartSharedJob(params);
    job.listeners.add(onUpdate);
    if (job.latest.sources.length > 0 || job.latest.subtitles.length > 0 || job.done) {
      onUpdate(job.latest, job.done);
    }
    return () => {
      job.listeners.delete(onUpdate);
    };
  }

  async resolveMovieStreams(
    params: StreamQueryParams,
    options?: StreamResolveOptions
  ): Promise<StreamResolutionResult> {
    if (!options?.onProgress) {
      return this.getOrStartSharedJob(params).promise;
    }
    return this.resolveStreamsInternal(params, params.mediaType, options);
  }

  async resolveEpisodeStreams(
    params: StreamQueryParams,
    options?: StreamResolveOptions
  ): Promise<StreamResolutionResult> {
    const normalized = { ...params, mediaType: 'tv' as MediaType };
    if (!options?.onProgress) {
      return this.getOrStartSharedJob(normalized).promise;
    }
    return this.resolveStreamsInternal(normalized, 'tv', options);
  }
}

export const streamProviderService: IFullStreamProviderService =
  new DecoupledStreamProviderService();
