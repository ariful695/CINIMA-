export interface EpisodePair {
  season: number;
  episode: number;
}

export interface EpisodeMappingResult {
  tmdbId: number;
  imdbId?: string;
  showTitle?: string;
  tmdbSeason: number;
  tmdbEpisode: number;
  absoluteEpisode: number;
  episodeTitle?: string;
  episodeAirDate?: string;
  imdbSeason: number;
  imdbEpisode: number;
  differsFromTmdb: boolean;
  alternatePairs: EpisodePair[];
  conflictingEpisodeTitles: string[];
}

export function normalizeEpisodeTitleForMatch(raw?: string): string {
  return (raw || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/['’`]/g, '')
    .replace(/[^a-z0-9\s]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function extractNormalizedConflictingTitle(
  candidateText: string,
  conflictingTitles: string[],
  targetEpisodeTitle?: string
): string | null {
  if (!conflictingTitles || conflictingTitles.length === 0) return null;
  const normCandidate = normalizeEpisodeTitleForMatch(candidateText);
  if (!normCandidate || normCandidate.length < 10) return null;

  const normTarget = normalizeEpisodeTitleForMatch(targetEpisodeTitle);
  if (normTarget && normTarget.length >= 6 && normCandidate.includes(normTarget)) {
    return null;
  }

  for (const conflictTitle of conflictingTitles) {
    if (!conflictTitle || conflictTitle.length < 10) continue;
    if (normTarget && (conflictTitle.includes(normTarget) || normTarget.includes(conflictTitle))) {
      continue;
    }
    if (normCandidate.includes(conflictTitle)) {
      return conflictTitle;
    }
  }
  return null;
}

export const IMDb_SEASON_INDEXED_SCRAPERS = new Set([
  'netmirror',
  'cb-netmirror',
  'castle',
  'cb-castle',
  'desiflix',
  'cb-desiflix',
  'anizen',
  'cb-anizen',
  'anikage',
  'cb-anikage',
  'reanime',
  'cb-reanime',
  'animesalt',
  'cb-animesalt',
  'animeworld',
  'cb-animeworld',
  'hdhub4u',
  'cb-hdhub4u',
  '4khdhub',
  'cb-4khdhub',
  'moviesdrive',
  'cb-moviesdrive',
  'moviesmod',
  'cb-moviesmod',
  'vegamovies',
  'cb-vegamovies',
  'nuvio-vegamovies',
  'multimovies',
  'cb-multimovies',
  'hindmoviez',
  'cb-hindmoviez',
  'toonstream',
  'cb-toonstream',
  'puretoons',
  'cb-puretoons',
]);

export function shouldUseImdbNumberingForStremioAddon(manifestUrlOrName: string): boolean {
  const low = (manifestUrlOrName || '').toLowerCase();
  return /torrentio|meteor|torrentsdb|stremthru|filtorrent|pipe|torrentclaw|peerflix|bollywood|icv|ilcorsaro|hdhub|plavio|comet|mediafusion|knightcrawler|annatar|jackett/i.test(
    low
  );
}

const clientMappingCache = new Map<string, Promise<EpisodeMappingResult | null>>();

export function fetchClientEpisodeMapping(params: {
  tmdbId?: number;
  imdbId?: string;
  season?: number;
  episode?: number;
}): Promise<EpisodeMappingResult | null> {
  const { tmdbId, imdbId, season, episode } = params;
  if (!tmdbId || !season || !episode || season <= 0 || episode <= 0) {
    return Promise.resolve(null);
  }
  const key = `${tmdbId}:${imdbId || ''}:${season}:${episode}`;
  const existing = clientMappingCache.get(key);
  if (existing) return existing;

  const promise = (async () => {
    try {
      const controller = new AbortController();
      const timerFn = typeof window !== 'undefined' ? window.setTimeout : setTimeout;
      const clearTimerFn = typeof window !== 'undefined' ? window.clearTimeout : clearTimeout;
      const timer = timerFn(() => controller.abort(), 3000);
      try {
        const q = new URLSearchParams({
          tmdbId: String(tmdbId),
          season: String(season),
          episode: String(episode),
        });
        if (imdbId) q.set('imdbId', imdbId);
        const res = await fetch(`/api/episode-mapping?${q.toString()}`, {
          signal: controller.signal,
        });
        if (!res.ok) return null;
        return (await res.json()) as EpisodeMappingResult;
      } finally {
        clearTimerFn(timer);
      }
    } catch {
      return null;
    }
  })();

  clientMappingCache.set(key, promise);
  if (clientMappingCache.size > 40) {
    const firstKey = clientMappingCache.keys().next().value;
    if (firstKey) clientMappingCache.delete(firstKey);
  }
  return promise;
}
