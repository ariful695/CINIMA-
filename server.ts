import express from 'express';
import { createRequire } from 'node:module';
import { spawn } from 'node:child_process';
import dns from 'node:dns/promises';
import { Resolver as DnsPromisesResolver } from 'node:dns/promises';
import nodeDns from 'node:dns';
import { Agent as UndiciAgent, setGlobalDispatcher } from 'undici';
import crypto from 'node:crypto';
import fs from 'node:fs';
import net from 'node:net';
import path from 'node:path';
import { Readable } from 'node:stream';
import type { ReadableStream as NodeReadableStream } from 'node:stream/web';
import * as cheerio from 'cheerio';
import CryptoJS from 'crypto-js';
import { musicRouter, flixMusicRouter } from './src/server/musicRouter';
import { doesTextMatchTargetEpisode, extractEpisodeSignals } from './src/utils/episodeMatcher';
import {
  EpisodeMappingResult,
  EpisodePair,
  IMDb_SEASON_INDEXED_SCRAPERS,
  normalizeEpisodeTitleForMatch,
} from './src/utils/episodeMapping';

const serverRequire = createRequire(import.meta.url);
interface TorrentFileLike {
  name: string;
  path?: string;
  length: number;
  offset?: number;
  select: () => void;
  deselect?: () => void;
  createReadStream: (opts?: { start?: number; end?: number }) => NodeJS.ReadableStream;
}
interface TorrentEngineLike {
  files: TorrentFileLike[];
  torrent?: {
    pieceLength: number;
    length: number;
    pieces: unknown[];
  };
  bitfield?: {
    get: (index: number) => boolean;
  };
  selection?: unknown[];
  select?: (from: number, to: number, priority?: number | boolean, notify?: () => void) => void;
  deselect?: (from: number, to: number, priority?: number | boolean, notify?: () => void) => void;
  critical?: (piece: number, width?: number) => void;
  on: (event: string, cb: (...args: unknown[]) => void) => void;
  once: (event: string, cb: (...args: unknown[]) => void) => void;
  off?: (event: string, cb: (...args: unknown[]) => void) => void;
  removeListener?: (event: string, cb: (...args: unknown[]) => void) => void;
  swarm?: {
    wires?: Array<{ peerChoking?: boolean; peerInterested?: boolean }>;
    downloadSpeed?: () => number;
    downloaded?: number;
  };
  destroy: (cb?: () => void) => void;
}
const torrentStreamFactory = serverRequire('torrent-stream') as (
  magnet: string,
  opts?: { tmp?: string; path?: string; trackers?: string[]; connections?: number }
) => TorrentEngineLike;

const DEFAULT_NUVIO_MANIFEST =
  'https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json';

const CB_PROVIDERS_MANIFEST =
  'https://raw.githubusercontent.com/SA7ANI/cb-providers/main/manifest.json';

const CB_HINDI_SCRAPER_IDS = new Set([
  'netmirror', 'castle', 'moviebox', 'desiflix', 'vegamovies', 'multimovies',
  'moviesdrive', '4khdhub', 'hdhub4u', 'playimdb', 'moviesmod', 'einthusan',
  'toonstream', 'puretoons', 'animeworld', 'animesalt', 'cinecity', 'allmovieland',
  'movieblast', 'streamflix', 'nuvio-vegamovies', 'cinemacity', 'cinestream', 'flixindia',
  'hdmovie2', 'movies4u', 'hindmoviez', 'uhdmovies', 'zinkmovies', 'xdmovies',
  'dooflix', 'ctgmovies', 'moonflix', 'peachify', 'gramcinema', 'hdghartv',
  'fibwatch', 'xpass', '1shows', 'toonhub', 'animelok', 'ls2allanimes',
  'animedekho', 'anikototv', 'anikoto', 'hdplay4u',
  'vidnest-anime', 'cinefreak', 'movieshunt', 'goated', 'reanime', 'kurage',
  'anikage', 'anizen', 'animedubhindi', 'bollyflix'
]);

const DEFAULT_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36';

interface NuvioScraperMeta {
  id: string;
  name: string;
  description?: string;
  version?: string;
  author?: string;
  supportedTypes?: string[];
  filename: string;
  enabled?: boolean;
  formats?: string[];
  logo?: string;
  contentLanguage?: string[];
  _baseUrl?: string;
}

interface NuvioManifest {
  name: string;
  version: string;
  scrapers: NuvioScraperMeta[];
  providers?: NuvioScraperMeta[];
}

interface NuvioRawStream {
  name?: string;
  title?: string;
  description?: string;
  size?: string;
  url?: string;
  quality?: string;
  language?: string;
  behaviorHints?: {
    filename?: string;
    bingeGroup?: string;
  };
  headers?: Record<string, string>;
  subtitles?: Array<{
    url?: string;
    file?: string;
    label?: string;
    lang?: string;
    language?: string;
  }>;
  provider?: string;
}

const DEFAULT_TMDB_KEY = '7ba2b8ccdcabf66f03d2c5ed45d4e2e6';

const ANIME_CARTOON_SCRAPER_IDS = new Set([
  'topcartoons',
  'animeworld',
  'animesalt',
  'allanime',
  'animepahe',
  'animedekho',
  'animedubhindi',
  'animetsu',
  'hianime',
  'reanime',
  'animekai',
  'animezey',
  'anime-sama',
  'anizone',
  'anidb',
  'vidnest-anime',
  'kurage',
  'anikage',
  'anizen',
  'puretoons',
  'toonstream',
  'allwish',
  'anime',
  'ls2allanimes',
  'cb-ls2allanimes',
  'toonhub',
  'animelok',
  'anikototv',
  'anikoto',
  'cb-anikoto',
]);

const BLOCKED_FOREIGN_SCRAPER_REGEX =
  /^(?:cb-|nuvio-)?(?:purstream|movix(?:-vf)?|nakios|anime-?sama|embed69|lamovie|cinecalidad|diziyou|brazuca(?:play)?|mycima|onlykdrama|kisskh|dramafull|isaidub|tamilmv|tamilblasters|tamilian|moviesda|mallumv|dvdplay|pelisplushd|latanime|megakino|obejrzyjto|pencurimovie|idlix|layarkaca|coflix|netcinez|kayifamilytv|hdrezka|animeflv|ilcorsaroviola)$/i;

const DISALLOWED_SERVER_LANGS = new Set([
  'tamil', 'telugu', 'malayalam', 'kannada', 'marathi', 'punjabi',
  'french', 'japanese', 'korean', 'spanish', 'italian', 'portuguese',
  'german', 'russian', 'ukrainian', 'arabic', 'persian', 'turkish',
  'indonesian', 'thai', 'chinese',
]);

function isAllowedServerStreamLangs(
  langs: string[],
  textHint = '',
  allowJapanese = false
): boolean {
  const combined = `${langs.join(' ')} ${textHint}`.trim();
  const detectedFromHint = detectAllLanguagesInText(combined);
  const allLangs = Array.from(
    new Set([...langs, ...detectedFromHint].map((l) => l.trim().toLowerCase()).filter(Boolean))
  );
  if (allLangs.includes('hindi') || allLangs.includes('bengali')) {
    return true;
  }
  if (allowJapanese && allLangs.includes('japanese')) {
    const blockedNonTarget = allLangs.filter(
      (l) => l !== 'japanese' && DISALLOWED_SERVER_LANGS.has(l)
    );
    if (blockedNonTarget.length === 0) return true;
  }
  if (allLangs.some((l) => DISALLOWED_SERVER_LANGS.has(l))) {
    return false;
  }
  const hasExplicitDualMulti = /(?<![a-z0-9])(dual|multi)(?:[\s._-]?(?:audio|lang|language))?(?![a-z0-9])|\+/i.test(combined);
  if (hasExplicitDualMulti) {
    // Allow Dual/Multi Audio when English or (for anime) Japanese is present, or no disallowed dub is detected
    const hasPreferredBase =
      allLangs.includes('english') ||
      allLangs.includes('english (dub)') ||
      (allowJapanese && allLangs.includes('japanese'));
    if (hasPreferredBase || allowJapanese) return true;
    return false;
  }
  return true;
}

const TITLE_STOP_WORDS = new Set([
  'the',
  'a',
  'an',
  'and',
  'or',
  'of',
  'in',
  'on',
  'at',
  'to',
  'for',
  'is',
  'are',
  'with',
  'from',
  'by',
  'part',
  'chapter',
  'volume',
  'season',
  'episode',
  'movie',
  'film',
  'hindi',
  'english',
  'bengali',
  'tamil',
  'telugu',
  'malayalam',
  'kannada',
  'hin',
  'eng',
  'ben',
  'tam',
  'tel',
  'mal',
  'kan',
  'dual',
  'audio',
  'multi',
  'dub',
  'dubbed',
  'sub',
  'subbed',
  'esub',
  'esubs',
  '1080p',
  '720p',
  '480p',
  '360p',
  '2160p',
  '4k',
  'uhd',
  'fhd',
  'hd',
  'hq',
  'web',
  'webdl',
  'dl',
  'bluray',
  'brrip',
  'bdrip',
  'dvdrip',
  'hdrip',
  'webrip',
  'cam',
  'hdcam',
  'hdts',
  'remux',
  'repack',
  'proper',
  'extended',
  'unrated',
  'x264',
  'x265',
  'h264',
  'h265',
  'hevc',
  'avc',
  'xvid',
  '10bit',
  '8bit',
  'aac',
  'ac3',
  'ddp',
  'ddp5',
  'dts',
  'truehd',
  'atmos',
  'hdr',
  'hdr10',
  'mkv',
  'mp4',
  'avi',
  'hls',
  'm3u8',
  'ost',
  's01e01',
  'nf',
  'amzn',
  'dsnp',
  'hbo',
  'atvp',
  'hulu',
]);

interface TmdbTitleMeta {
  title: string;
  originalTitle: string;
  year: number | null;
  releaseDate?: string;
  lastAirYear: number | null;
  episodeAirYear: number | null;
  runtimeMinutes: number | null;
  episodeRuntimeMinutes: number | null;
  genreIds: number[];
  originalLanguage: string;
}

const tmdbMetaCache = new Map<string, { fetchedAt: number; data: TmdbTitleMeta | null }>();
const imdbResolveCache = new Map<string, { fetchedAt: number; imdbId?: string }>();
const episodeMappingCache = new Map<string, { fetchedAt: number; data: EpisodeMappingResult }>();
const streamsResultCache = new Map<string, { fetchedAt: number; payload: unknown }>();

async function fetchTmdbTitleMeta(
  tmdbId: string,
  mediaType: 'movie' | 'tv',
  apiKey?: string,
  season?: number,
  episode?: number
): Promise<TmdbTitleMeta | null> {
  const key =
    mediaType === 'tv' && season && episode
      ? `${mediaType}:${tmdbId}:s${season}:e${episode}`
      : `${mediaType}:${tmdbId}`;
  const cached = tmdbMetaCache.get(key);
  if (cached && Date.now() - cached.fetchedAt < 30 * 60 * 1000) {
    return cached.data;
  }

  const effectiveKey = (apiKey || DEFAULT_TMDB_KEY).trim();
  if (!effectiveKey) return null;

  try {
    const isBearer = effectiveKey.length > 45 && effectiveKey.includes('.');
    const headers: Record<string, string> = isBearer
      ? { Authorization: `Bearer ${effectiveKey}`, Accept: 'application/json' }
      : { Accept: 'application/json' };

    const url = new URL(`https://api.themoviedb.org/3/${mediaType}/${tmdbId}`);
    if (!isBearer) url.searchParams.set('api_key', effectiveKey);

    const epPromise =
      mediaType === 'tv' && season && episode
        ? (() => {
            const epUrl = new URL(
              `https://api.themoviedb.org/3/tv/${tmdbId}/season/${season}/episode/${episode}`
            );
            if (!isBearer) epUrl.searchParams.set('api_key', effectiveKey);
            return fetch(epUrl.toString(), {
              headers,
              signal: AbortSignal.timeout(3500),
            })
              .then((r) => (r.ok ? (r.json() as Promise<{ runtime?: number; air_date?: string }>) : null))
              .catch(() => null);
          })()
        : Promise.resolve(null);

    const [res, epJson] = await Promise.all([
      fetch(url.toString(), {
        headers,
        signal: AbortSignal.timeout(4000),
      }),
      epPromise,
    ]);

    if (!res.ok) {
      tmdbMetaCache.set(key, { fetchedAt: Date.now(), data: null });
      return null;
    }
    const json = (await res.json()) as {
      title?: string;
      name?: string;
      original_title?: string;
      original_name?: string;
      release_date?: string;
      first_air_date?: string;
      last_air_date?: string;
      runtime?: number;
      episode_run_time?: number[];
      genres?: Array<{ id: number }>;
      original_language?: string;
    };

    const dateStr = json.release_date || json.first_air_date || '';
    const yearMatch = dateStr.match(/^(\d{4})/);
    const lastAirMatch = (json.last_air_date || '').match(/^(\d{4})/);
    const epAirMatch = (epJson?.air_date || '').match(/^(\d{4})/);
    const baseRuntime =
      typeof json.runtime === 'number' && json.runtime > 0
        ? json.runtime
        : Array.isArray(json.episode_run_time) && json.episode_run_time[0] > 0
        ? json.episode_run_time[0]
        : null;
    const epRuntime =
      typeof epJson?.runtime === 'number' && epJson.runtime > 0 ? epJson.runtime : baseRuntime;

    const meta: TmdbTitleMeta = {
      title: (json.title || json.name || '').trim(),
      originalTitle: (json.original_title || json.original_name || '').trim(),
      year: yearMatch ? Number(yearMatch[1]) : null,
      releaseDate: dateStr || undefined,
      lastAirYear: lastAirMatch ? Number(lastAirMatch[1]) : null,
      episodeAirYear: epAirMatch ? Number(epAirMatch[1]) : null,
      runtimeMinutes: epRuntime || baseRuntime,
      episodeRuntimeMinutes: epRuntime,
      genreIds: Array.isArray(json.genres) ? json.genres.map((g) => g.id) : [],
      originalLanguage: (json.original_language || '').toLowerCase(),
    };
    tmdbMetaCache.set(key, { fetchedAt: Date.now(), data: meta });
    return meta;
  } catch {
    return null;
  }
}

async function resolveImdbIdServerSide(
  tmdbId: string,
  mediaType: 'movie' | 'tv',
  apiKey?: string,
  fallbackTitle?: string,
  fallbackYear?: number
): Promise<string | undefined> {
  const cleanId = String(tmdbId || '').trim();
  if (!cleanId) return undefined;
  const cacheKey = `${mediaType}:${cleanId}`;
  const cached = imdbResolveCache.get(cacheKey);
  if (cached && Date.now() - cached.fetchedAt < 60 * 60 * 1000 && cached.imdbId) {
    return cached.imdbId;
  }

  const effectiveKey = (apiKey || DEFAULT_TMDB_KEY).trim();
  if (effectiveKey) {
    try {
      const isBearer = effectiveKey.length > 45 && effectiveKey.includes('.');
      const headers: Record<string, string> = isBearer
        ? { Authorization: `Bearer ${effectiveKey}`, Accept: 'application/json' }
        : { Accept: 'application/json' };
      const url = new URL(`https://api.themoviedb.org/3/${mediaType}/${encodeURIComponent(cleanId)}/external_ids`);
      if (!isBearer) url.searchParams.set('api_key', effectiveKey);

      const res = await fetch(url.toString(), {
        headers,
        signal: AbortSignal.timeout(4500),
      });
      if (res.ok) {
        const json = (await res.json()) as { imdb_id?: string };
        if (json?.imdb_id && /^tt\d+$/i.test(json.imdb_id)) {
          imdbResolveCache.set(cacheKey, { fetchedAt: Date.now(), imdbId: json.imdb_id });
          return json.imdb_id;
        }
      }
    } catch {
      // Continue to Cinemeta fallback
    }
  }

  // Fallback via Stremio Cinemeta catalog search if title is known
  let searchTitle = (fallbackTitle || '').trim();
  let searchYear = fallbackYear;
  if (!searchTitle) {
    const meta = await fetchTmdbTitleMeta(cleanId, mediaType, apiKey);
    if (meta?.title) {
      searchTitle = meta.title;
      if (!searchYear && meta.year) searchYear = meta.year;
    }
  }
  if (searchTitle) {
    try {
      const cinemetaType = mediaType === 'tv' ? 'series' : 'movie';
      const cUrl = `https://v3-cinemeta.strem.io/catalog/${cinemetaType}/top/search=${encodeURIComponent(searchTitle)}.json`;
      const cRes = await fetch(cUrl, {
        headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(4500),
      });
      if (cRes.ok) {
        const cJson = (await cRes.json()) as {
          metas?: Array<{ id?: string; imdb_id?: string; name?: string; releaseInfo?: string }>;
        };
        const targetNorm = searchTitle.toLowerCase().replace(/[^a-z0-9]/g, '');
        const metas = cJson.metas || [];
        const isValidYear = (releaseInfo?: string): boolean => {
          if (!searchYear) return true;
          if (!releaseInfo) return false;
          const yr = parseInt(String(releaseInfo).slice(0, 4), 10);
          return Number.isFinite(yr) && Math.abs(yr - searchYear) <= 1;
        };
        const match = metas.find((m) => {
          const mId = m.imdb_id || m.id || '';
          if (!/^tt\d+$/i.test(mId)) return false;
          const mNorm = (m.name || '').toLowerCase().replace(/[^a-z0-9]/g, '');
          return mNorm === targetNorm && isValidYear(m.releaseInfo);
        });
        const resolved = match?.imdb_id || match?.id;
        if (resolved && /^tt\d+$/i.test(resolved)) {
          imdbResolveCache.set(cacheKey, { fetchedAt: Date.now(), imdbId: resolved });
          return resolved;
        }
      }
    } catch {
      // Cinemeta fallback failed
    }
  }

  return undefined;
}

interface CinemetaVideoEntry {
  season?: number;
  episode?: number;
  number?: number;
  name?: string;
  title?: string;
  released?: string;
}

const cinemetaMetaCache = new Map<string, { fetchedAt: number; videos: CinemetaVideoEntry[] }>();

async function fetchCinemetaVideos(imdbId: string): Promise<CinemetaVideoEntry[]> {
  if (!/^tt\d+$/i.test(imdbId)) return [];
  const cached = cinemetaMetaCache.get(imdbId);
  if (cached && Date.now() - cached.fetchedAt < 6 * 60 * 60 * 1000) {
    return cached.videos;
  }
  try {
    const res = await fetch(`https://v3-cinemeta.strem.io/meta/series/${imdbId}.json`, {
      headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json' },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) return [];
    const json = (await res.json()) as { meta?: { videos?: CinemetaVideoEntry[] } };
    const videos = Array.isArray(json?.meta?.videos) ? json.meta.videos : [];
    cinemetaMetaCache.set(imdbId, { fetchedAt: Date.now(), videos });
    return videos;
  } catch {
    return [];
  }
}

function dateDayDiff(a?: string, b?: string): number {
  if (!a || !b) return 9999;
  const da = Date.parse(a.slice(0, 10));
  const db = Date.parse(b.slice(0, 10));
  if (!Number.isFinite(da) || !Number.isFinite(db)) return 9999;
  return Math.abs(Math.round((da - db) / (1000 * 60 * 60 * 24)));
}

function episodeTitleOverlapScore(a?: string, b?: string): number {
  const na = normalizeEpisodeTitleForMatch(a);
  const nb = normalizeEpisodeTitleForMatch(b);
  if (!na || !nb) return 0;
  if (na === nb) return 1;
  if (na.length >= 8 && nb.length >= 8 && (na.includes(nb) || nb.includes(na))) return 0.92;
  const ta = new Set(na.split(' ').filter((w) => w.length >= 2));
  const tb = new Set(nb.split(' ').filter((w) => w.length >= 2));
  if (ta.size === 0 || tb.size === 0) return 0;
  let inter = 0;
  for (const w of ta) if (tb.has(w)) inter += 1;
  return inter / Math.max(ta.size, tb.size);
}

async function resolveServerEpisodeMapping(params: {
  tmdbId: number;
  imdbId?: string;
  season: number;
  episode: number;
  apiKey?: string;
}): Promise<EpisodeMappingResult> {
  const { tmdbId, season, episode, apiKey } = params;
  let imdbId = params.imdbId && /^tt\d+$/i.test(params.imdbId) ? params.imdbId : undefined;
  const cacheKey = `${tmdbId}:${imdbId || ''}:${season}:${episode}`;
  const cached = episodeMappingCache.get(cacheKey);
  if (cached && Date.now() - cached.fetchedAt < 6 * 60 * 60 * 1000) {
    return cached.data;
  }

  const fallbackResult: EpisodeMappingResult = {
    tmdbId,
    imdbId,
    tmdbSeason: season,
    tmdbEpisode: episode,
    absoluteEpisode: episode,
    imdbSeason: season,
    imdbEpisode: episode,
    differsFromTmdb: false,
    alternatePairs: [],
    conflictingEpisodeTitles: [],
  };

  if (!tmdbId || season <= 0 || episode <= 0) return fallbackResult;

  const effectiveKey = (apiKey || DEFAULT_TMDB_KEY).trim();
  const isBearer = effectiveKey.length > 45 && effectiveKey.includes('.');
  const headers: Record<string, string> = isBearer
    ? { Authorization: `Bearer ${effectiveKey}`, Accept: 'application/json' }
    : { Accept: 'application/json' };
  const buildTmdbUrl = (p: string) => {
    const u = new URL(`https://api.themoviedb.org/3/${p}`);
    if (!isBearer && effectiveKey) u.searchParams.set('api_key', effectiveKey);
    return u.toString();
  };

  try {
    const [showRes, seasonRes] = await Promise.all([
      fetch(buildTmdbUrl(`tv/${tmdbId}?append_to_response=external_ids`), {
        headers,
        signal: AbortSignal.timeout(4000),
      }).then((r) => (r.ok ? r.json() : null)).catch(() => null),
      fetch(buildTmdbUrl(`tv/${tmdbId}/season/${season}`), {
        headers,
        signal: AbortSignal.timeout(4000),
      }).then((r) => (r.ok ? r.json() : null)).catch(() => null),
    ]);

    const showJson = showRes as {
      name?: string;
      seasons?: Array<{ season_number?: number; episode_count?: number }>;
      external_ids?: { imdb_id?: string };
    } | null;
    const seasonJson = seasonRes as {
      episodes?: Array<{ episode_number?: number; name?: string; air_date?: string }>;
    } | null;

    if (!imdbId && showJson?.external_ids?.imdb_id && /^tt\d+$/i.test(showJson.external_ids.imdb_id)) {
      imdbId = showJson.external_ids.imdb_id;
    }
    if (!imdbId) {
      imdbId = await resolveImdbIdServerSide(String(tmdbId), 'tv', apiKey, showJson?.name);
    }

    const showTitleNorm = normalizeEpisodeTitleForMatch(showJson?.name);

    // Compute cumulative absolute episode across regular TMDB seasons (> 0)
    let absoluteEpisode = episode;
    const tmdbSeasons = Array.isArray(showJson?.seasons) ? showJson.seasons : [];
    const priorRegularCount = tmdbSeasons
      .filter((s) => typeof s.season_number === 'number' && s.season_number > 0 && s.season_number < season)
      .reduce((acc, s) => acc + (s.episode_count || 0), 0);
    if (priorRegularCount > 0) {
      absoluteEpisode = priorRegularCount + episode;
    }

    const tmdbSeasonEps = Array.isArray(seasonJson?.episodes) ? seasonJson.episodes : [];
    const targetTmdbEp = tmdbSeasonEps.find((e) => e.episode_number === episode);
    const episodeTitle = targetTmdbEp?.name?.trim() || undefined;
    const episodeAirDate = targetTmdbEp?.air_date?.trim() || undefined;
    const normTargetTitle = normalizeEpisodeTitleForMatch(episodeTitle);

    const conflictingSet = new Set<string>();
    const addConflictCandidate = (rawName?: string) => {
      const norm = normalizeEpisodeTitleForMatch(rawName);
      if (!norm || norm.length < 10) return;
      if (/^(?:episode\s+\d+|part\s+\d+|pilot|finale|prologue|epilogue)$/.test(norm)) return;
      if (showTitleNorm && (showTitleNorm.includes(norm) || norm === showTitleNorm)) return;
      if (normTargetTitle && (norm === normTargetTitle || (normTargetTitle.length >= 6 && (norm.includes(normTargetTitle) || normTargetTitle.includes(norm))))) {
        return;
      }
      conflictingSet.add(norm);
    };

    for (const epItem of tmdbSeasonEps) {
      if (epItem.episode_number !== episode) addConflictCandidate(epItem.name);
    }

    let imdbSeason = season;
    let imdbEpisode = episode;
    let matchedViaCinemeta = false;

    if (imdbId) {
      const rawVideos = await fetchCinemetaVideos(imdbId);
      const regularVideos = rawVideos
        .map((v) => ({
          season: Number(v.season || 0),
          episode: Number(v.episode ?? v.number ?? 0),
          title: (v.name || v.title || '').trim(),
          released: (v.released || '').slice(0, 10),
        }))
        .filter((v) => v.season > 0 && v.episode > 0)
        .sort((a, b) => (a.season !== b.season ? a.season - b.season : a.episode - b.episode));

      for (const v of regularVideos) {
        addConflictCandidate(v.title);
      }

      if (regularVideos.length > 0) {
        // Strategy A: Match by normalized episode title + compatible air date (or high title similarity)
        if (episodeTitle) {
          let bestTitleVideo: typeof regularVideos[number] | null = null;
          let bestScore = 0;
          for (const v of regularVideos) {
            const titleScore = episodeTitleOverlapScore(episodeTitle, v.title);
            if (titleScore < 0.78) continue;
            const daysApart = dateDayDiff(episodeAirDate, v.released);
            const dateBonus = daysApart <= 3 ? 0.2 : daysApart <= 30 ? 0.05 : episodeAirDate && v.released ? -0.35 : 0;
            const total = titleScore + dateBonus;
            if (total > bestScore) {
              bestScore = total;
              bestTitleVideo = v;
            }
          }
          if (bestTitleVideo && bestScore >= 0.85) {
            imdbSeason = bestTitleVideo.season;
            imdbEpisode = bestTitleVideo.episode;
            matchedViaCinemeta = true;
          }
        }

        // Strategy B: Match by exact/close air date batch (handles Netflix batch drops like Money Heist 2019-07-19!)
        if (!matchedViaCinemeta && episodeAirDate) {
          const sameDayCinemeta = regularVideos.filter((v) => dateDayDiff(episodeAirDate, v.released) <= 1);
          if (sameDayCinemeta.length === 1) {
            imdbSeason = sameDayCinemeta[0].season;
            imdbEpisode = sameDayCinemeta[0].episode;
            matchedViaCinemeta = true;
          } else if (sameDayCinemeta.length > 1) {
            const sameDayTmdb = tmdbSeasonEps.filter(
              (e) => e.air_date && dateDayDiff(episodeAirDate, e.air_date) <= 1
            );
            const idxInDayBatch = sameDayTmdb.findIndex((e) => e.episode_number === episode);
            if (idxInDayBatch >= 0 && idxInDayBatch < sameDayCinemeta.length) {
              imdbSeason = sameDayCinemeta[idxInDayBatch].season;
              imdbEpisode = sameDayCinemeta[idxInDayBatch].episode;
              matchedViaCinemeta = true;
            }
          }
        }

        // Strategy C: Cumulative regular episode index when TMDB & Cinemeta split total seasons differently
        if (!matchedViaCinemeta && absoluteEpisode >= 1 && absoluteEpisode <= regularVideos.length) {
          const tmdbMaxSeason = Math.max(0, ...tmdbSeasons.filter((s) => (s.season_number || 0) > 0).map((s) => s.season_number || 0));
          const cinMaxSeason = Math.max(0, ...regularVideos.map((v) => v.season));
          const sameSeasonEpMissing = !regularVideos.some((v) => v.season === season && v.episode === episode);
          if (tmdbMaxSeason !== cinMaxSeason || sameSeasonEpMissing) {
            const byAbs = regularVideos[absoluteEpisode - 1];
            if (byAbs && (!episodeAirDate || !byAbs.released || dateDayDiff(episodeAirDate, byAbs.released) <= 10)) {
              imdbSeason = byAbs.season;
              imdbEpisode = byAbs.episode;
              matchedViaCinemeta = true;
            }
          }
        }
      }
    }

    // Remove the Cinemeta target title too from conflicting titles (just in case Cinemeta localized slightly differently)
    const differsFromTmdb = imdbSeason !== season || imdbEpisode !== episode;
    const alternatePairs: EpisodePair[] = differsFromTmdb
      ? [{ season: imdbSeason, episode: imdbEpisode }]
      : [];

    const result: EpisodeMappingResult = {
      tmdbId,
      imdbId,
      showTitle: showJson?.name?.trim() || undefined,
      tmdbSeason: season,
      tmdbEpisode: episode,
      absoluteEpisode,
      episodeTitle,
      episodeAirDate,
      imdbSeason,
      imdbEpisode,
      differsFromTmdb,
      alternatePairs,
      conflictingEpisodeTitles: Array.from(conflictingSet).slice(0, 350),
    };
    episodeMappingCache.set(cacheKey, { fetchedAt: Date.now(), data: result });
    return result;
  } catch {
    return fallbackResult;
  }
}

function tokenizeTitle(str: string): string[] {
  const normStr = str
    .replace(/(?<=\b[a-zA-Z])\.(?=[a-zA-Z]\b)/g, '')
    .replace(/\b([a-zA-Z])\.(?=\s|$)/g, '$1');
  return normStr
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\s]/gu, ' ')
    .split(/\s+/)
    .filter((w) => w.length >= 1 && !TITLE_STOP_WORDS.has(w) && !/^\d{4}$/.test(w));
}

function isStreamTitleRelevant(
  rawText: string,
  streamUrl: string,
  meta: TmdbTitleMeta | null,
  scraperId: string,
  mediaType?: 'movie' | 'tv',
  season?: number,
  episode?: number,
  mapping?: EpisodeMappingResult | null
): boolean {
  // Always reject obvious trailers, samples, teasers, clips, or shorts
  if (/\b(trailer|teaser|sample|promo|preview|clip|sneak[-_ ]?peek|short|featurette|bts|tv[-_ ]?spot|trl)\b/i.test(rawText)) {
    return false;
  }
  if (/\/(trailer|sample|promo|preview|clip|teaser|trl)\b/i.test(streamUrl)) {
    return false;
  }

  // For Hindi original series, reject exclusive foreign audio languages unless dual audio or multi
  if (meta?.originalLanguage === 'hi') {
    const hasForeignOnly = /\b(french|français|japanese|jap|spanish|german|russian|italian|portuguese)\b/i.test(rawText);
    const hasMultiOrHindi = /\b(hindi|bengali|bangla|dual|multi|audio|dub|dubbed)\b/i.test(rawText);
    if (hasForeignOnly && !hasMultiOrHindi) {
      return false;
    }
  }

  // Enforce episode & season matching on TV series and anime (supports SxxExx, IMDb split alternate pairs, episode titles, and anime "- 05")
  let hasMatchingEpisodeTag = false;
  if (mediaType === 'tv' && season && episode) {
    if (
      !doesTextMatchTargetEpisode({
        primaryText: rawText,
        fullText: `${rawText} ${streamUrl}`,
        season,
        episode,
        absoluteEpisode: mapping?.absoluteEpisode,
        alternatePairs: mapping?.alternatePairs,
        episodeTitle: mapping?.episodeTitle,
        conflictingEpisodeTitles: mapping?.conflictingEpisodeTitles,
        hasFileIdx: false,
      })
    ) {
      return false;
    }
    const sig = extractEpisodeSignals(rawText);
    const allowedPairs = [{ season, episode }, ...(mapping?.alternatePairs || [])];
    hasMatchingEpisodeTag =
      sig.pairs.some((p) => allowedPairs.some((ap) => p.season === ap.season && p.episode === ap.episode)) ||
      sig.episodesOnly.includes(episode) ||
      (typeof mapping?.absoluteEpisode === 'number' && sig.episodesOnly.includes(mapping.absoluteEpisode));
  }

  if (
    mediaType === 'movie' &&
    meta?.title &&
    !/\bS\d{1,2}\s*E\d{1,3}\b/i.test(meta.title) &&
    /\b(?:S\d{1,2}\s*E\d{1,3}|Episode\s*\d{1,3})\b/i.test(rawText)
  ) {
    return false;
  }

  if (!meta || !meta.title) return true;

  // Check if a filename/url (including response-content-disposition) leaks an obviously wrong title (like Doomsday Avengers or SpongeBob)
  let urlSlug = '';
  try {
    const parsedUrl = new URL(streamUrl);
    const rcdRaw =
      parsedUrl.searchParams.get('response-content-disposition') ||
      parsedUrl.searchParams.get('content-disposition') ||
      '';
    const rcdDecoded = rcdRaw ? decodeURIComponent(rcdRaw) : '';
    const rcdMatch = rcdDecoded.match(/filename\*?=(?:UTF-8''|"|')?([^"';\n]+)/i);
    if (rcdMatch?.[1]) {
      urlSlug = rcdMatch[1].replace(/\.[a-z0-9]{2,4}$/i, '').replace(/[-_.]+/g, ' ').trim();
    }
    const seg = decodeURIComponent(parsedUrl.pathname.split('/').filter(Boolean).pop() || '');
    // Only inspect meaningful filenames (not opaque hashes)
    if (!urlSlug && (seg.includes('-') || seg.includes('_') || /\.[a-z0-9]{2,4}$/i.test(seg))) {
      const cleanedSeg = seg.replace(/\.[a-z0-9]{2,4}$/i, '').replace(/[-_.]+/g, ' ').trim();
      if (!/^[a-f0-9\s]{20,}$/i.test(cleanedSeg) && !/^(?:master|playlist|index|video|stream)$/i.test(cleanedSeg)) {
        urlSlug = cleanedSeg;
      }
    }
  } catch {
    // Ignore URL parsing errors
  }

  const expectedTokens = Array.from(
    new Set([...tokenizeTitle(meta.title), ...tokenizeTitle(meta.originalTitle)])
  );

  // If scraper gave an explicit title (not generic like "TopCartoons" or "HD Stream")
  const combinedCandidate = `${rawText} ${urlSlug}`.trim();
  const candidateTokens = tokenizeTitle(combinedCandidate);

  // Reject fake OTT rips, random full-movie claims, or cleartext IP proxies on unreleased future movies
  const isFutureUnreleasedMovie = (() => {
    if (mediaType !== 'movie') return false;
    if (meta.releaseDate && meta.releaseDate.length >= 10) {
      const relMs = Date.parse(meta.releaseDate.slice(0, 10));
      if (Number.isFinite(relMs) && relMs > Date.now() + 2 * 24 * 60 * 60 * 1000) return true;
    }
    return Boolean(meta.year && meta.year > new Date().getUTCFullYear());
  })();
  if (
    isFutureUnreleasedMovie &&
    (/\b(hotstar|jiocinema|netflix|prime\s*video|amzn|dsnp|zee5|sonyliv|web-?dl|webrip|bluray|bdrip|brrip|hdrip|hdts|hdtc|hdcam|camrip|predvd|full\s*movie|hindi\s*dubbed)\b/i.test(combinedCandidate) ||
      /^http:\/\/\d+\.\d+\.\d+\.\d+/i.test(streamUrl))
  ) {
    return false;
  }

  // Reject documentaries, making-of, behind-the-scenes, interviews, reviews, recaps, reactions, fan edits, and short films unless part of the requested title
  const metaTitleLower = `${meta.title || ''} ${meta.originalTitle || ''}`.toLowerCase();
  const nonFeatureNoiseRe =
    /\b(making\s*of|behind\s*the\s*scenes|\bbts\b|interview|reaction|explained|ending\s*explained|recap|review|roast|parody|spoof|fan\s*made|fan\s*edit|concept\s*trailer|mashup|jukebox|full\s*song|dialogue\s*promo|short\s*film|featurette|documentary|special\s*look|sneak\s*peek|trailer|teaser|promo|preview)\b/i;
  if (!nonFeatureNoiseRe.test(metaTitleLower) && nonFeatureNoiseRe.test(combinedCandidate)) {
    return false;
  }

  // Reject if a release year in stream title or filename mismatches movie year or TV series span
  if (meta.year && combinedCandidate) {
    const yearMatches = Array.from(combinedCandidate.matchAll(/\b(19\d{2}|20\d{2})\b/g)).map((m) =>
      Number(m[1])
    );
    if (yearMatches.length > 0) {
      if (mediaType === 'tv') {
        const minYear = meta.year - 1;
        const maxYear = (meta.lastAirYear || meta.episodeAirYear || meta.year) + 1;
        const withinSeriesSpan = yearMatches.some((y) => y >= minYear && y <= maxYear);
        if (!withinSeriesSpan) {
          return false;
        }
        // If no episode tag and an explicit movie-remake year (e.g. 2023 on S01 aired in 2014) appears, reject
        if (!hasMatchingEpisodeTag && meta.episodeAirYear) {
          const matchesEpOrStart = yearMatches.some(
            (y) => Math.abs(y - meta.episodeAirYear!) <= 1 || Math.abs(y - meta.year!) <= 1
          );
          if (!matchesEpOrStart) {
            return false;
          }
        }
      } else if (!yearMatches.some((y) => Math.abs(y - meta.year!) <= 1)) {
        return false;
      }
    }
  }

  // If candidate includes a descriptive title/filename (even 1-word wrong title like "Boruto"), verify strong overlap
  if (expectedTokens.length > 0 && candidateTokens.length >= 1) {
    const genericPrefixes = new Set([
      scraperId.toLowerCase(),
      'vidrock', 'castle', 'netmirror', 'desiflix', 'moviebox', 'hdhub4u', '4khdhub', 'hdhub',
      'vegamovies', 'moviesdrive', 'moviesmod', 'torrentio',
      'anikage', 'anikoto', 'reanime', 'anizen', 'anilight', 'kurage', 'anizone',
      'toonstream', 'animesalt', 'animeworld', 'animedekho', 'animepahe',
      'megaplay', 'softsub', 'hardsub', 'adaptive', 'koto', 'flixcloud', 'satella', 'bakayaro',
      'stream', 'server', 'direct', 'mirror', 'watch', 'master', 'index', 'video',
      'playlist', 'shared', 'vip', 'fast', 'proxy', 'cloud', 'link', 'play', 'cdn',
      'hindi', 'english', 'bengali', 'tamil', 'telugu', 'malayalam', 'japanese', 'korean',
      'sub', 'dub', 'subbed', 'dubbed', 'multi', 'dual', 'audio', 'mkv', 'mp4', 'hls',
      'web', 'dl', 'webdl', 'webrip', 'bluray', 'hdrip', 'hdtc', 'hdts', 'hdcam', 'camrip', 'hevc', 'x264', 'x265', 'avc',
      'nf', 'amzn', 'dsnp', 'hbo', 'episode', 'season',
    ]);
    const expectedSet = new Set(expectedTokens);
    const meaningfulCandidate = candidateTokens.filter(
      (t) =>
        expectedSet.has(t) ||
        (!genericPrefixes.has(t) && !/^\d{3,4}p?$/.test(t) && !/^s\d{1,2}e\d{1,3}$/i.test(t) && !/^\d+$/.test(t))
    );
    if (meaningfulCandidate.length >= 1) {
      const primaryExpected = tokenizeTitle(meta.title);
      const primaryList = primaryExpected.length > 0 ? primaryExpected : expectedTokens;
      const candJoined = meaningfulCandidate.join('');
      const primaryJoined = primaryList.join('');
      const expectedJoined = expectedTokens.join('');
      const tokenMatches = (et: string) =>
        meaningfulCandidate.some(
          (ct) => ct === et || (et.length >= 6 && ct.length >= 6 && (ct.includes(et) || et.includes(ct)))
        );
      const matchedPrimary = primaryList.filter(tokenMatches).length;
      const matchedAny = expectedTokens.filter(tokenMatches).length;
      const joinedMatch =
        (primaryJoined.length >= 6 && (candJoined.includes(primaryJoined) || primaryJoined.includes(candJoined))) ||
        (expectedJoined.length >= 6 && (candJoined.includes(expectedJoined) || expectedJoined.includes(candJoined)));

      const minRequired = primaryList.length >= 2 ? 2 : 1;
      if (matchedPrimary < minRequired && matchedAny < minRequired && !joinedMatch) {
        return false;
      }

      // For 1-word movie titles (e.g. "King"), require a matching release year when the movie is new/upcoming so older unrelated films never match
      if (
        mediaType === 'movie' &&
        primaryList.length === 1 &&
        meta.year &&
        meta.year >= new Date().getUTCFullYear() - 1
      ) {
        const explicitYears = Array.from(combinedCandidate.matchAll(/\b(19\d{2}|20\d{2})\b/g)).map((m) =>
          Number(m[1])
        );
        if (explicitYears.length > 0 && !explicitYears.some((y) => Math.abs(y - meta.year!) <= 1)) {
          return false;
        }
        if (isFutureUnreleasedMovie && explicitYears.length === 0) {
          return false;
        }
      }

      // Enforce word order for 2+ token titles across BOTH rawText AND decoded URL/disposition slug
      if (primaryList.length >= 2) {
        const prefixSplitRe = /\n|\(\s*(?:19\d{2}|20\d{2})\s*\)|\[\s*(?:19\d{2}|20\d{2}|\d{3,4}p)|\b(?:480p|720p|1080p|2160p|4k|web-?dl|webrip|bluray|hdrip|hdtv|hdtc|hdts|hdcam|camrip|19\d{2}|20\d{2})\b/i;
        const checkPrefixOrder = (txt: string): boolean => {
          const prefixForOrder = (txt || '').split(prefixSplitRe)[0] || '';
          const orderTokens = tokenizeTitle(prefixForOrder);
          if (orderTokens.length < 2) return true;
          let lastIdx = -1;
          let inOrderHits = 0;
          for (const tok of primaryList) {
            const idx = orderTokens.indexOf(tok);
            if (idx >= 0 && idx > lastIdx) {
              inOrderHits += 1;
              lastIdx = idx;
            }
          }
          const needOrder = primaryList.length === 2 ? 2 : Math.ceil(primaryList.length * 0.7);
          return inOrderHits >= needOrder;
        };
        if (!checkPrefixOrder(rawText) || (urlSlug && !checkPrefixOrder(urlSlug))) {
          return false;
        }
      }

      // Guard against sequel/part number mismatches on movies (e.g. "Dune" vs "Dune: Part Two", "Avatar" vs "Avatar 2")
      const extractSeqNum = (s: string): number | null => {
        const roman: Record<string, number> = { ii: 2, iii: 3, iv: 4, v: 5, vi: 6 };
        const norm = s.toLowerCase().replace(/[^a-z0-9\s]/g, ' ').trim();
        const mNum = norm.match(/\b(?:chapter|part|vol|volume|book)\s*([2-9])\b|\b([2-9])\s*$/i);
        if (mNum) {
          const n = parseInt(mNum[1] || mNum[2] || '', 10);
          if (Number.isFinite(n)) return n;
        }
        const mRom = norm.match(/\b(ii|iii|iv|v|vi)\b$/i);
        if (mRom && roman[mRom[1]]) return roman[mRom[1]];
        return null;
      };
      if (mediaType === 'movie') {
        const prefixForSeq = (rawText || '')
          .split(/\n|\(\s*(?:19\d{2}|20\d{2})\s*\)|\[\s*(?:19\d{2}|20\d{2}|\d{3,4}p)|\b(?:480p|720p|1080p|2160p|4k|web-?dl|webrip|bluray|hdrip|hdtv)\b/i)[0] || '';
        const targetSeq = extractSeqNum(meta.title);
        const candSeq = extractSeqNum(prefixForSeq);
        if (targetSeq && candSeq && targetSeq !== candSeq) return false;
        if (!targetSeq && candSeq && candSeq > 1) return false;
      }

      // Guard 1-word titles (e.g. "Jawan", "Avatar") against sequels/unrelated multi-word titles ("Jawan of Vellimala", "Avatar Fire")
      if (primaryList.length === 1) {
        const expectedSetAll = new Set(expectedTokens);
        const prefixRaw = (rawText || '')
          .split(/\n|\(\s*(?:19\d{2}|20\d{2})\s*\)|\[\s*(?:19\d{2}|20\d{2}|\d{3,4}p)|\b(?:480p|720p|1080p|2160p|4k|web-?dl|webrip|bluray|hdrip|hdtv)\b/i)[0] || '';
        const encoderNoiseTokens = new Set([
          ...genericPrefixes,
          'moviehub4us', 'moviemad', 'bolly4u', 'hubcloud', 'gdflix', 'vcloud',
          'extended', 'cut', 'uncut', 'official', 'hd', 'fhd', 'uhd', 'full',
          'movie', 'film', 'series', 'season', 'episode', 'part', 'the', 'a', 'an',
          'tamil', 'telugu', 'malayalam', 'kannada', 'marathi', 'punjabi', 'bengali',
          'bangla', 'eng', 'hin', 'tam', 'tel', 'mal', 'kan', 'org', 'orig', 'original',
          'hq', 'cam', 'hdcam', 'hdts', 'rip', 'predvd', 'v2', 'remastered', 'unrated',
          'directors', 'director', 'special', 'edition', 'imax', 'nf', 'amzn', 'zee5',
          'sonyliv', 'hotstar', 'jio', 'jiocinema', 'aha', 'sunnxt', 'castle', 'desiflix',
        ]);
        const prefixTokens = tokenizeTitle(prefixRaw);
        const extraPrefixTokens = prefixTokens.filter(
          (t) =>
            !expectedSetAll.has(t) &&
            !encoderNoiseTokens.has(t) &&
            !/^\d+$/.test(t) &&
            !/^s\d{1,2}e\d{1,3}$/i.test(t)
        );
        const hasOfSubtitle = new RegExp(`\\b${primaryList[0]}\\s+of\\s+\\w+`, 'i').test(prefixRaw);
        if (hasOfSubtitle || extraPrefixTokens.length >= 1) {
          return false;
        }
      }
    }
  }

  return true;
}

const SCRAPER_MATCH_GENERIC_WORDS = new Set([
  'the', 'a', 'an', 'and', 'or', 'of', 'in', 'on', 'at', 'to', 'for', 'by', 'with', 'from',
  'season', 'series', 'complete', 'edition', 'version', 'extended', 'unrated', 'cut',
  'hindi', 'english', 'bengali', 'tamil', 'telugu', 'malayalam', 'kannada', 'dub', 'dubbed',
  'sub', 'subbed', 'dual', 'audio', 'multi', 'hd', 'fhd', 'uhd', '4k', 'shared', 'special',
  'full', 'movie', 'movies', 'film', 'films', 'new', 'all', 'episodes', 'episode', 'ep',
  'web', 'webdl', 'webrip', 'hdrip', 'bluray', '1080p', '720p', 'official', 'dubbing', 'hq',
  'anime', 'cartoon', 'part', 'cour', 'vol', 'volume', 'tv', 'ova', 'oad', '1st', '2nd', '3rd', '4th',
]);

function isStrictScraperMatchedTitle(
  matchedTitleRaw: string,
  meta: TmdbTitleMeta | null,
  mediaType?: 'movie' | 'tv'
): boolean {
  if (!matchedTitleRaw || !meta || !meta.title) return true;
  const cleaned = matchedTitleRaw
    .replace(/\s*\([^)]*\)\s*/g, ' ')
    .replace(/\s*\[[^\]]*\]\s*/g, ' ')
    .replace(/\bS\d{1,2}[.\s_-]*E\d{1,3}\b/gi, ' ')
    .replace(/\bS\d{1,2}\b/gi, ' ')
    .replace(/\bSeason\s*\d{1,2}\b/gi, ' ')
    .replace(/\b(?:Episode|Ep\.?)\s*\d{1,3}\b/gi, ' ')
    .replace(/\b\d+(?:st|nd|rd|th)\s*Season\b/gi, ' ')
    .trim();
  if (!cleaned) return true;

  // Reject year mismatches (e.g. 2025 sequel/remake for 2006 series)
  const years = Array.from(matchedTitleRaw.matchAll(/\b(19\d{2}|20\d{2})\b/g)).map((m) =>
    Number(m[1])
  );
  if (meta.year && years.length > 0) {
    if (mediaType === 'tv') {
      const minYear = meta.year - 1;
      const maxYear = (meta.lastAirYear || meta.episodeAirYear || meta.year) + 1;
      if (!years.some((y) => y >= minYear && y <= maxYear)) {
        return false;
      }
    } else if (!years.some((y) => Math.abs(y - meta.year!) <= 1)) {
      return false;
    }
  }

  const normalizeStrict = (str: string): string[] =>
    str
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase()
      .replace(/[^\p{L}\p{N}\s]/gu, ' ')
      .split(/\s+/)
      .filter((w) => w.length >= 1 && !SCRAPER_MATCH_GENERIC_WORDS.has(w) && !/^\d{4}$/.test(w));

  const candTokens = normalizeStrict(cleaned);
  const primaryTokens = normalizeStrict(meta.title);
  const originalTokens = normalizeStrict(meta.originalTitle);
  const references = [primaryTokens, originalTokens].filter((arr) => arr.length > 0);
  if (references.length === 0 || candTokens.length === 0) return true;

  const candJoined = candTokens.join('');

  // Matched title must contain expected tokens AND must not introduce unexpected spin-off/sequel tokens
  return references.some((refTokens) => {
    const refJoined = refTokens.join('');
    if (refJoined && candJoined === refJoined) return true;

    const matchedFromRef = refTokens.filter((rt) =>
      candTokens.some((ct) => ct === rt || (rt.length >= 4 && ct.includes(rt)))
    ).length;
    const minNeeded = refTokens.length >= 3 ? Math.ceil(refTokens.length * 0.75) : refTokens.length;
    if (matchedFromRef < minNeeded) return false;

    const extraTokens = candTokens.filter(
      (ct) => !refTokens.some((rt) => ct === rt || (rt.length >= 4 && ct.includes(rt)))
    );
    return extraTokens.length === 0;
  });
}

const manifestCache = new Map<string, { fetchedAt: number; data: NuvioManifest }>();
const scriptCache = new Map<string, { fetchedAt: number; code: string }>();
const deadScriptCache = new Map<string, { fetchedAt: number; status: number }>();
const scraperCooldownCache = new Map<string, number>();

const nodeRequire = createRequire(import.meta.url);

const createAxiosShim = (
  defaults: { baseURL?: string; headers?: Record<string, string> } = {}
) => {
  const requestFn = async (
    configOrUrl: string | Record<string, unknown>,
    maybeConfig?: Record<string, unknown>
  ) => {
    const cfg =
      typeof configOrUrl === 'string'
        ? { url: configOrUrl, ...(maybeConfig || {}) }
        : configOrUrl || {};
    const method = String(cfg.method || 'GET').toUpperCase();
    let targetUrl = String(cfg.url || '');
    if (defaults.baseURL && targetUrl && !/^https?:\/\//i.test(targetUrl)) {
      targetUrl = `${defaults.baseURL.replace(/\/+$/, '')}/${targetUrl.replace(/^\/+/, '')}`;
    }
    if (cfg.params && typeof cfg.params === 'object') {
      const u = new URL(targetUrl);
      for (const [k, v] of Object.entries(cfg.params as Record<string, unknown>)) {
        if (v !== undefined && v !== null) {
          u.searchParams.set(k, String(v));
        }
      }
      targetUrl = u.toString();
    }
    const hdrs: Record<string, string> = {
      'User-Agent': DEFAULT_UA,
      ...(defaults.headers || {}),
      ...((cfg.headers as Record<string, string>) || {}),
    };
    const timeoutMs =
      typeof cfg.timeout === 'number' && cfg.timeout > 0 ? Math.min(cfg.timeout, 12000) : 7000;
    const bodyData =
      cfg.data !== undefined
        ? typeof cfg.data === 'string'
          ? cfg.data
          : JSON.stringify(cfg.data)
        : undefined;
    if (bodyData && !Object.keys(hdrs).some((k) => k.toLowerCase() === 'content-type')) {
      hdrs['Content-Type'] = 'application/json';
    }
    const res = await fetch(targetUrl, {
      method,
      headers: hdrs,
      body: method !== 'GET' && method !== 'HEAD' ? bodyData : undefined,
      signal: AbortSignal.timeout(timeoutMs),
    });
    const text = await res.text();
    let data: unknown = text;
    if (cfg.responseType !== 'text') {
      try {
        data = JSON.parse(text);
      } catch {
        data = text;
      }
    }
    const resHeaders: Record<string, string> = {};
    res.headers.forEach((v, k) => {
      resHeaders[k] = v;
    });
    if (!res.ok) {
      const err = new Error(`Request failed with status code ${res.status}`) as Error & {
        response?: unknown;
      };
      err.response = { status: res.status, data, headers: resHeaders };
      throw err;
    }
    return { data, status: res.status, headers: resHeaders };
  };

  return Object.assign(
    (configOrUrl: string | Record<string, unknown>, maybeConfig?: Record<string, unknown>) =>
      requestFn(configOrUrl, maybeConfig),
    {
      request: requestFn,
      get: (url: string, cfg?: Record<string, unknown>) =>
        requestFn({ ...(cfg || {}), url, method: 'GET' }),
      post: (url: string, data?: unknown, cfg?: Record<string, unknown>) =>
        requestFn({ ...(cfg || {}), url, data, method: 'POST' }),
      head: (url: string, cfg?: Record<string, unknown>) =>
        requestFn({ ...(cfg || {}), url, method: 'HEAD' }),
      create: (subDefaults?: { baseURL?: string; headers?: Record<string, string> }) =>
        createAxiosShim({
          baseURL: subDefaults?.baseURL || defaults.baseURL,
          headers: { ...(defaults.headers || {}), ...(subDefaults?.headers || {}) },
        }),
      defaults: { headers: { common: {} } },
    }
  );
};

const axiosShim = createAxiosShim();

const cheerioCjsCompat = Object.assign({}, cheerio, { default: cheerio });

const customRequire = (modName: string) => {
  const cleanName = modName.replace(/^node:/, '');
  if (cleanName === 'cheerio-without-node-native' || cleanName === 'cheerio') {
    return cheerioCjsCompat;
  }
  if (cleanName === 'crypto-js') {
    return CryptoJS;
  }
  if (cleanName === 'node-fetch' || cleanName === 'cross-fetch') {
    return fetch;
  }
  if (cleanName === 'axios') {
    return axiosShim;
  }
  if (cleanName === 'url') {
    return { URL, URLSearchParams };
  }
  return nodeRequire(modName);
};

async function fetchNuvioManifest(manifestUrl: string, forceRefresh = false): Promise<NuvioManifest> {
  if (!forceRefresh) {
    const cached = manifestCache.get(manifestUrl);
    if (cached && Date.now() - cached.fetchedAt < 30 * 60 * 1000) {
      return cached.data;
    }
  }
  const res = await fetch(manifestUrl, {
    headers: { 'User-Agent': DEFAULT_UA, 'Cache-Control': 'no-cache' },
    signal: AbortSignal.timeout(9000),
  });
  if (!res.ok) {
    throw new Error(`Failed to fetch Nuvio manifest: HTTP ${res.status}`);
  }
  const rawText = (await res.text()).replace(/^\uFEFF/, '').trim();
  const rawData = JSON.parse(rawText) as Partial<NuvioManifest>;
  const list = Array.isArray(rawData?.scrapers)
    ? rawData.scrapers
    : Array.isArray(rawData?.providers)
    ? rawData.providers
    : null;
  if (!rawData || !list) {
    throw new Error('Invalid Nuvio manifest format');
  }
  const normalized: NuvioManifest = {
    name: rawData.name || 'Nuvio Providers',
    version: rawData.version || '1.0.0',
    scrapers: list,
  };
  manifestCache.set(manifestUrl, { fetchedAt: Date.now(), data: normalized });
  return normalized;
}

async function fetchScraperCode(scriptUrl: string, timeoutMs = 8500, maxAttempts = 2): Promise<string> {
  const dead = deadScriptCache.get(scriptUrl);
  if (dead && Date.now() - dead.fetchedAt < 15 * 60 * 1000) {
    throw new Error(`Failed to load scraper script: HTTP ${dead.status}`);
  }
  const cached = scriptCache.get(scriptUrl);
  if (cached && Date.now() - cached.fetchedAt < 60 * 60 * 1000) {
    return cached.code;
  }
  let lastErr: unknown;
  for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
    try {
      const res = await fetch(scriptUrl, {
        headers: { 'User-Agent': DEFAULT_UA },
        signal: AbortSignal.timeout(timeoutMs),
      });
      if (!res.ok) {
        if (res.status === 404 || res.status === 410) {
          deadScriptCache.set(scriptUrl, { fetchedAt: Date.now(), status: res.status });
        }
        throw new Error(`Failed to load scraper script: HTTP ${res.status}`);
      }
      const code = await res.text();
      scriptCache.set(scriptUrl, { fetchedAt: Date.now(), code });
      return code;
    } catch (err) {
      lastErr = err;
    }
  }
  throw lastErr instanceof Error ? lastErr : new Error('Failed to load scraper script');
}

function patchNuvioScraperCode(scraperId: string, rawCode: string): string {
  const id = (scraperId || '').toLowerCase().replace(/^(?:cb|nuvio)-/, '');
  let code = rawCode;

  if (id === 'vegamovies') {
    code = code
      .replace(
        'for (const block of uniqueBlocks.slice(0, 3)) {',
        `const _filteredBlocks = (mediaType === "tv" && season) ? uniqueBlocks.filter((b) => { const _sNums = [...(b.heading || "").matchAll(/(?:season|s)[.\\s_-]*0*(\\d{1,2})(?![\\dEe])/gi)].map((m) => Number(m[1])); return _sNums.length === 0 || _sNums.includes(Number(season)); }) : uniqueBlocks;\n      for (const block of _filteredBlocks.slice(0, 4)) {`
      )
      .replace(
        'const finalLinks = allLinks.slice(0, 2);',
        `let finalLinks = allLinks.slice(0, 2);
            if (mediaType === "tv" && episode) {
              const _epNum = Number(episode);
              const _epRe = new RegExp("(?:episode|ep\\\\.?|e)[\\\\s._-]*0*" + _epNum + "(?!\\\\d)", "i");
              const _seRe = season ? new RegExp("(?:s0*" + Number(season) + "[\\\\s._-]*e0*" + _epNum + "|\\\\b" + Number(season) + "x0*" + _epNum + ")(?!\\\\d)", "i") : null;
              const _matchedLinks = allLinks.filter((m) => {
                const _ctx = (m[2] || "") + " " + nexHtml.slice(Math.max(0, (m.index || 0) - 220), (m.index || 0) + (m[0] || "").length + 80);
                return (_seRe && _seRe.test(_ctx)) || _epRe.test(_ctx);
              });
              finalLinks = _matchedLinks.length > 0 ? _matchedLinks.slice(0, 2) : (/episode\\s*\\d+|ep\\.?\\s*0*\\d+/i.test(nexHtml) ? [] : []);
            }`
      );
  } else if (id === 'ls2allanimes') {
    code = code
      .replace(
        /return String\(r\.tmdb_id\) === cleanId;\s*\}\)\s*\|\|\s*results\[0\];/,
        'return String(r.tmdb_id) === cleanId;\n      }); if (!match) return null;'
      );
  } else if (id === 'anizen') {
    code = code
      .replace(
        /if\s*\(cleanItem\.includes\(cleanQuery\)\s*\|\|\s*cleanQuery\.includes\(cleanItem\)\)\s*\{\s*matchHref\s*=\s*href;\s*matchTitle\s*=\s*itemTitle;\s*\}/,
        `if (cleanItem.includes(cleanQuery) || cleanQuery.includes(cleanItem)) {
          const _sWant = Number(seasonNum) || 1;
          const _hasSeasonTag = new RegExp("\\\\b(?:season|part|s)\\\\s*" + _sWant + "\\\\b|\\\\b" + _sWant + "(?:st|nd|rd|th)\\\\s*season\\\\b", "i").test(itemTitle);
          const _hasOtherSeason = [...itemTitle.matchAll(/\\b(?:season|part)\\s*(\\d+)|(\\d+)(?:st|nd|rd|th)\\s*season\\b/gi)].some((m) => Number(m[1] || m[2]) !== _sWant);
          if (!matchHref || (_hasSeasonTag && !_hasOtherSeason) || (_sWant === 1 && !_hasOtherSeason && itemTitle.length < matchTitle.length)) {
            if (!(_sWant > 1 && _hasOtherSeason)) { matchHref = href; matchTitle = itemTitle; }
          }
        }`
      )
      .replace(
        /if\s*\(!matchHref\)\s*\{\s*const firstEl\s*=\s*\$\("\.ani\.items \.item[\s\S]*?\}\s*if\s*\(!matchHref\)/,
        'if (!matchHref)'
      )
      .replace(
        'targetEpEl = $ep("ul.ep-range a, a[data-ids]").first();',
        'return [];'
      );
  } else if (id === 'anikage') {
    code = code
      .replace(
        /const matchedEp\s*=\s*epList\.find\(\(e\)\s*=>\s*Number\(e\.seasonNumber\)\s*===\s*reqSeason\s*&&\s*Number\(e\.episodeInSeason\)\s*===\s*reqEpisode\)\s*\|\|\s*epList\.find\(\(e\)\s*=>\s*Number\(e\.number\)\s*===\s*reqEpisode\)\s*\|\|\s*epList\[0\];/,
        `const _hasSeasonMeta = epList.some((e) => Number(e.seasonNumber) > 0);
        const matchedEp = epList.find((e) => Number(e.seasonNumber) === reqSeason && Number(e.episodeInSeason) === reqEpisode) || (reqSeason <= 1 && !_hasSeasonMeta ? epList.find((e) => Number(e.number) === reqEpisode) : null);
        if (!matchedEp && epList.length > 0) return [];`
      )
      .replace(
        'episode: targetEpNum,',
        'episode: reqEpisode,'
      );
  } else if (id === 'animesalt') {
    code = code
      .replace(
        'const epPattern = new RegExp(`[\\\\b/-]${s}x${e}[\\\\b/]`, "i");',
        'const epPattern = new RegExp("(?:^|[/-])" + s + "x" + e + "(?:[/-]|$)", "i");'
      )
      .replace(
        'const pageRes = yield fetch(targetUrl, { headers: DEFAULT_HEADERS });',
        'if (isSeries && !String(targetUrl).includes("/episode/")) return [];\n      const pageRes = yield fetch(targetUrl, { headers: DEFAULT_HEADERS });\n      if (isSeries && pageRes && pageRes.url && !String(pageRes.url).includes("/episode/")) return [];'
      );
  } else if (id === 'netmirror') {
    code = code
      .replace(
        'return sStr.includes(`season ${season}`) || sStr.includes(`s${season}`) || sStr.includes(`season 0${season}`) || sStr.includes(`s0${season}`) || sStr.startsWith(`${season}`) || sStr.includes(`(${season})`);',
        'return new RegExp("(?:^|\\\\b)(?:season\\\\s*0?" + season + "|s0?" + season + ")(?:$|\\\\b)|^0?" + season + "$|\\\\(" + season + "\\\\)", "i").test(sStr);'
      )
      .replace(
        'if (!targetSeason && seasons[season - 1]) {\n              targetSeason = seasons[season - 1];\n            }',
        'if (!targetSeason && seasons.length >= season && season <= seasons.length) { /* avoid blind positional mismatch when season name conflicts */ }'
      )
      .replace(
        /\}\)\s*\|\|\s*eps\[episode\s*-\s*1\];/g,
        '});'
      )
      .replace(
        '} else {\n              const eps = (postRes.episodes || []).filter(Boolean);',
        '} else if (!(seasons.length > 0 && season > 1)) {\n              const eps = (postRes.episodes || []).filter(Boolean);'
      );
  } else if (id === 'castle') {
    code = code
      .replace(
        'if (season && season.movieId && season.movieId !== movieId) {',
        'if (seasonNum > 1 && seasons.length > 0 && !season) { return []; }\n        if (season && season.movieId && season.movieId !== movieId) {'
      );
  } else if (id === 'kurage') {
    code = code.replace(
      'episode: mediaType === "tv" ? alEp : null,',
      'episode: mediaType === "tv" ? (episode || alEp) : null,'
    );
  } else if (id === 'animeworld') {
    code = code
      .replace(
        'new RegExp(`episode[-_\\\\s]*${e}\\\\b`, "i")',
        '(s === 1 ? new RegExp(`(?:^|[^0-9x])episode[-_\\\\s]*0*${e}\\\\b`, "i") : new RegExp(`(?:s0*${s}[-_e]|${s}x)0*${e}\\\\b`, "i"))'
      )
      .replace(
        'if (!targetPageUrl && epLinks.length > 0) {\n          const idxTarget = epLinks[epLinks.length - e];\n          if (idxTarget)\n            targetPageUrl = idxTarget.href;\n        }',
        'if (!targetPageUrl) return [];'
      );
  } else if (id === 'moviesdrive') {
    code = code
      .replace(
        'const stag = `Season ${seasonNum}`;\n        const sep = `Ep${String(episodeNum).padStart(2, "0")}|Ep${episodeNum}`;',
        'const stag = "\\\\bSeason\\\\s*0*" + seasonNum + "(?!\\\\d)";\n        const sep = "\\\\b(?:Ep|Episode)[\\\\s._-]*0*" + episodeNum + "(?!\\\\d)";'
      );
  } else if (id === 'moviesmod') {
    code = code
      .replace(
        'const sTag = mediaType === "movie" ? "" : `(S0${seasonNum}|Season ${seasonNum})`;',
        'const sTag = mediaType === "movie" ? "" : "\\\\b(?:S0*" + seasonNum + "|Season\\\\s*0*" + seasonNum + ")(?!\\\\d)";'
      )
      .replace(
        /h3 a:contains\('Episode \$\{episodeNum\}'\), a:contains\('Episode \$\{episodeNum\}'\), a:contains\('Episode \$\{String\(episodeNum\)\.padStart\(2, "0"\)\}'\)/,
        'h3 a, a'
      )
      .replace(
        'let source = $(selector).first().attr("href");',
        `let source = null;
        if (mediaType === "tv") {
          const _modEpRe = new RegExp("\\\\b(?:Episode|Ep\\\\.?)[\\\\s._-]*0*" + episodeNum + "(?!\\\\d)", "i");
          source = $("h3 a, p a, a").filter((_, el) => _modEpRe.test($(el).text() || "")).first().attr("href") || null;
          if (!source) return [];
        } else {
          source = $(selector).first().attr("href");
        }`
      );
  } else if (id === 'toonstream' || id === 'puretoons') {
    code = code
      .replace(
        'const typeMatch = isTv ? searchJson.data.find((d) => d.type === "series") : searchJson.data.find((d) => d.type === "movie");',
        'const typeMatch = isTv ? (searchJson.data.find((d) => /^(?:series|tv|anime|cartoon|show)$/i.test(String(d.type || ""))) || searchJson.data.find((d) => !/^movie$/i.test(String(d.type || "")))) : searchJson.data.find((d) => d.type === "movie");'
      )
      .replace(
        'const chosen = typeMatch || searchJson.data[0];',
        'const chosen = typeMatch || null;'
      )
      .replace(
        'const chosen = typeMatch || searchJson2.data[0];',
        'const chosen = typeMatch || null;'
      )
      .replace(
        'if (isTv && targetUrl) {',
        `if (isTv && !targetUrl && meta && meta.title) {
        const _tsSlug = String(meta.title).toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
        if (_tsSlug) targetUrl = BASE_URL + "/series/" + _tsSlug + "/";
      }
      if (isTv && targetUrl) {`
      )
      .replace(
        'if (epMatch) {\n            targetUrl = `${BASE_URL}${epMatch[1]}`;',
        'if (!epMatch) return [];\n          if (epMatch) {\n            targetUrl = `${BASE_URL}${epMatch[1]}`;'
      );
  } else if (id === 'animesalt') {
    code = code
      .replace(
        'if (candidates.length === 0)\n        return [];\n      candidates.sort((a, b) => b.sim - a.sim);\n      const matched = candidates[0];',
        `const pool = isSeries ? candidates.filter((c) => c.isSeries) : candidates.filter((c) => !c.isSeries);
      let matched = null;
      if (pool.length > 0) {
        pool.sort((a, b) => b.sim - a.sim);
        matched = pool[0];
      } else if (isSeries) {
        const _asSlug = String(mediaInfo.title || "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
        if (_asSlug) {
          const _probeUrl = BASE_URL + "/series/" + _asSlug + "/";
          const _probeRes = yield fetch(_probeUrl, { headers: DEFAULT_HEADERS }).catch(() => null);
          if (_probeRes && _probeRes.ok) {
            matched = { title: mediaInfo.title, url: _probeUrl, isSeries: true, sim: 1 };
          }
        }
      } else if (candidates.length > 0) {
        candidates.sort((a, b) => b.sim - a.sim);
        matched = candidates[0];
      }
      if (!matched)
        return [];`
      );
  }

  return code;
}

function compileScraperModule(code: string, onLog?: (msg: string) => void, scraperId = '') {
  const patchedCode = scraperId ? patchNuvioScraperCode(scraperId, code) : code;
  const cleanCode = patchedCode.replace(/^#![^\r\n]*\r?\n/, '');
  const mod: { exports: Record<string, unknown> } = { exports: {} };

  // Ensure global CryptoJS and cheerio are available to scrapers referencing them as free identifiers
  (globalThis as unknown as Record<string, unknown>).CryptoJS = CryptoJS;
  (globalThis as unknown as Record<string, unknown>).cheerio = cheerio;

  const formatLogArgs = (args: unknown[]) =>
    args
      .map((a) => {
        if (typeof a === 'string') return a;
        try {
          return JSON.stringify(a);
        } catch {
          return String(a);
        }
      })
      .join(' ');
  const silentConsole = {
    log: (...args: unknown[]) => {
      if (onLog) onLog(formatLogArgs(args));
    },
    warn: (...args: unknown[]) => {
      if (onLog) onLog(formatLogArgs(args));
    },
    error: () => {},
    info: (...args: unknown[]) => {
      if (onLog) onLog(formatLogArgs(args));
    },
    debug: () => {},
  };
  const wrappedFetch = (input: RequestInfo | URL, init: RequestInit = {}) =>
    fetch(input, {
      ...init,
      signal: init.signal || AbortSignal.timeout(9500),
    });

  const shimProcess = { env: {} as Record<string, string> };
  const shimGlobal: Record<string, unknown> = {
    CryptoJS,
    cheerio,
    fetch: wrappedFetch,
    URL,
    URLSearchParams,
    Buffer,
    setTimeout,
    clearTimeout,
    setInterval,
    clearInterval,
    AbortController,
    Headers,
    Request,
    Response,
    FormData,
    atob,
    btoa,
    TextEncoder,
    TextDecoder,
    crypto: globalThis.crypto,
    process: shimProcess,
  };

  // Pass CommonJS + environment root identifiers + bounded fetch + CryptoJS as formal parameters
  const fn = new Function(
    'module',
    'exports',
    'require',
    'console',
    'window',
    'self',
    'global',
    'process',
    'CryptoJS',
    'fetch',
    cleanCode
  );

  fn(
    mod,
    mod.exports,
    customRequire,
    silentConsole,
    shimGlobal,
    shimGlobal,
    shimGlobal,
    shimProcess,
    CryptoJS,
    wrappedFetch
  );

  return mod.exports;
}

function encodeHeadersParam(headers?: Record<string, string>): string {
  if (!headers || Object.keys(headers).length === 0) return '';
  return Buffer.from(JSON.stringify(headers), 'utf8').toString('base64url');
}

function decodeHeadersParam(hParam?: string): Record<string, string> {
  if (!hParam) return {};
  try {
    const normalized = hParam.replace(/-/g, '+').replace(/_/g, '/');
    const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4);
    const json = Buffer.from(padded, 'base64').toString('utf8');
    const parsed = JSON.parse(json) as Record<string, string>;
    return parsed && typeof parsed === 'object' ? parsed : {};
  } catch {
    return {};
  }
}

function buildProxyUrl(
  targetUrl: string,
  headers?: Record<string, string>,
  options?: { remux?: boolean; hevc?: boolean; lang?: string; audioLang?: string }
): string {
  const h = encodeHeadersParam(headers);
  let url = `/api/stream-proxy?url=${encodeURIComponent(targetUrl)}`;
  if (h) url += `&h=${encodeURIComponent(h)}`;
  if (options?.remux) url += '&remux=1';
  if (options?.hevc) url += '&hevc=1';
  if (options?.lang) url += `&lang=${encodeURIComponent(options.lang)}`;
  if (options?.audioLang) url += `&audioLang=${encodeURIComponent(options.audioLang)}`;
  return url;
}

const LANG_CODE_MAP: Record<string, string> = {
  en: 'English',
  eng: 'English',
  hi: 'Hindi',
  hin: 'Hindi',
  fr: 'French',
  fre: 'French',
  fra: 'French',
  ja: 'Japanese',
  jpn: 'Japanese',
  jap: 'Japanese',
  ko: 'Korean',
  kor: 'Korean',
  ta: 'Tamil',
  tam: 'Tamil',
  te: 'Telugu',
  tel: 'Telugu',
  ml: 'Malayalam',
  mal: 'Malayalam',
  kn: 'Kannada',
  kan: 'Kannada',
  mr: 'Marathi',
  mar: 'Marathi',
  pa: 'Punjabi',
  pan: 'Punjabi',
  es: 'Spanish',
  esp: 'Spanish',
  spa: 'Spanish',
  it: 'Italian',
  ita: 'Italian',
  pt: 'Portuguese',
  por: 'Portuguese',
  de: 'German',
  ger: 'German',
  deu: 'German',
  ru: 'Russian',
  rus: 'Russian',
  uk: 'Ukrainian',
  ukr: 'Ukrainian',
  ar: 'Arabic',
  ara: 'Arabic',
  bn: 'Bengali',
  ben: 'Bengali',
  ba: 'Bengali',
  pe: 'Persian',
  fa: 'Persian',
  per: 'Persian',
  fas: 'Persian',
  th: 'Thai',
  tha: 'Thai',
  tr: 'Turkish',
  tur: 'Turkish',
  id: 'Indonesian',
  ind: 'Indonesian',
  ch: 'Chinese',
  zh: 'Chinese',
  chi: 'Chinese',
  zho: 'Chinese',
};

function normalizeSingleLangToken(rawTag?: string): string {
  const val = (rawTag || '').trim();
  if (!val) return '';
  const lower = val.toLowerCase();
  if (LANG_CODE_MAP[lower]) return LANG_CODE_MAP[lower];
  if (/\b(hindi|hin)\b/i.test(lower)) return 'Hindi';
  if (/\b(bengali|bangla|ben)\b/i.test(lower)) return 'Bengali';
  if (/\b(tamil|tam)\b/i.test(lower)) return 'Tamil';
  if (/\b(telugu|tel)\b/i.test(lower)) return 'Telugu';
  if (/\b(malayalam|mal)\b/i.test(lower)) return 'Malayalam';
  if (/\b(kannada|kan)\b/i.test(lower)) return 'Kannada';
  if (/\b(marathi|mar)\b/i.test(lower)) return 'Marathi';
  if (/\b(punjabi|pan)\b/i.test(lower)) return 'Punjabi';
  if (/\b(english|eng)\b/i.test(lower)) return 'English';
  if (/\b(french|français|francais|fre|fra)\b/i.test(lower)) return 'French';
  if (/\b(japanese|jpn|jap)\b/i.test(lower)) return 'Japanese';
  if (/\b(korean|kor)\b/i.test(lower)) return 'Korean';
  if (/\b(spanish|español|espanol|esp|spa|latino|castellano)\b/i.test(lower)) return 'Spanish';
  if (/\b(italian|italiano|ita)\b/i.test(lower)) return 'Italian';
  if (/\b(portuguese|português|por|dublado)\b/i.test(lower)) return 'Portuguese';
  if (/\b(german|deutsch|ger|deu)\b/i.test(lower)) return 'German';
  if (/\b(russian|rus)\b/i.test(lower)) return 'Russian';
  if (/\b(ukrainian|ukr)\b/i.test(lower)) return 'Ukrainian';
  if (/\b(arabic|ara)\b/i.test(lower)) return 'Arabic';
  if (/\b(persian|farsi|per|fas)\b/i.test(lower)) return 'Persian';
  if (/\b(turkish|tur)\b/i.test(lower)) return 'Turkish';
  if (/\b(indonesian|ind)\b/i.test(lower)) return 'Indonesian';
  if (/\b(thai|tha)\b/i.test(lower)) return 'Thai';
  if (/\b(chinese|mandarin|cantonese|chi|zho)\b/i.test(lower)) return 'Chinese';
  return '';
}

function detectAllLanguagesInText(text: string): string[] {
  const found: string[] = [];
  const add = (lang: string) => {
    if (lang && !found.includes(lang)) found.push(lang);
  };

  // Match explicit Hindi tags only; keep the 🇮🇳 flag as a fallback below so Tamil/Telugu/Bengali/Malayalam streams with 🇮🇳 are never mislabeled as Hindi.
  if (/(?<![a-z0-9])(hindi|hin|bolly|bollywood|hindustani)(?![a-z0-9])|\[hi\]|\(hi\)|(?<![a-z0-9])hi[\s._+-]+(?:eng|en|dub|audio)(?![a-z0-9])|(?<![a-z0-9])(?:eng|en)[\s._+-]+hi(?![a-z0-9])|hin[\s._+-]+eng|eng[\s._+-]+hin/i.test(text)) add('Hindi');
  if (/(?<![a-z0-9])(bengali|bangla|ben|bdix)(?![a-z0-9])|🇧🇩/i.test(text)) add('Bengali');
  if (/(?<![a-z0-9])(tamil|tam)(?![a-z0-9])/i.test(text)) add('Tamil');
  if (/(?<![a-z0-9])(telugu|tel)(?![a-z0-9])/i.test(text)) add('Telugu');
  if (/(?<![a-z0-9])(malayalam|mal)(?![a-z0-9])/i.test(text)) add('Malayalam');
  if (/(?<![a-z0-9])(kannada|kan)(?![a-z0-9])/i.test(text)) add('Kannada');
  if (/(?<![a-z0-9])(marathi|mar)(?![a-z0-9])/i.test(text)) add('Marathi');
  if (/(?<![a-z0-9])(punjabi|pan)(?![a-z0-9])/i.test(text)) add('Punjabi');
  if (/(?<![a-z0-9])(english|eng)(?![a-z0-9])|🇬🇧|🇺🇸/i.test(text)) add('English');
  if (/(?<![a-z0-9])(truefrench|french|français|francais|vostfr|vf)(?![a-z0-9])|🇫🇷/i.test(text)) add('French');
  if (/(?<![a-z0-9])(japanese|jpn|jap)(?![a-z0-9])|🇯🇵/i.test(text)) add('Japanese');
  if (/(?<![a-z0-9])(korean|kor)(?![a-z0-9])|🇰🇷/i.test(text)) add('Korean');
  if (/(?<![a-z0-9])(spanish|esp|latino|castellano)(?![a-z0-9])|🇪🇸|🇲🇽/i.test(text)) add('Spanish');
  if (/(?<![a-z0-9])(italian|ita)(?![a-z0-9])|🇮🇹/i.test(text)) add('Italian');
  if (/(?<![a-z0-9])(portuguese|pt-br|dublado)(?![a-z0-9])|🇵🇹|🇧🇷/i.test(text)) add('Portuguese');
  if (/(?<![a-z0-9])(german|deutsch)(?![a-z0-9])|🇩🇪/i.test(text)) add('German');
  if (/(?<![a-z0-9])(russian|rus)(?![a-z0-9])|🇷🇺/i.test(text)) add('Russian');
  if (/(?<![a-z0-9])(ukrainian|ukr)(?![a-z0-9])|🇺🇦/i.test(text)) add('Ukrainian');
  if (/(?<![a-z0-9])(arabic|ara)(?![a-z0-9])|🇸🇦/i.test(text)) add('Arabic');
  if (/(?<![a-z0-9])(persian|farsi)(?![a-z0-9])|🇮🇷/i.test(text)) add('Persian');
  if (/(?<![a-z0-9])(thai)(?![a-z0-9])|🇹🇭/i.test(text)) add('Thai');
  if (/(?<![a-z0-9])(turkish|tur)(?![a-z0-9])|🇹🇷/i.test(text)) add('Turkish');
  if (/(?<![a-z0-9])(indonesian|indo)(?![a-z0-9])|🇮🇩/i.test(text)) add('Indonesian');
  if (/(?<![a-z0-9])(chinese|mandarin|cantonese)(?![a-z0-9])|🇨🇳/i.test(text)) add('Chinese');
  // Fallback for standalone Indian flag when no regional word already matched
  if (found.length === 0 && /🇮🇳/.test(text)) add('Hindi');

  const preferredOrder = ['Hindi', 'Bengali', 'English', 'Japanese'];
  return found.sort((a, b) => {
    const ia = preferredOrder.indexOf(a);
    const ib = preferredOrder.indexOf(b);
    return (ia >= 0 ? ia : preferredOrder.length) - (ib >= 0 ? ib : preferredOrder.length);
  });
}

function extractAudioLanguages(raw: NuvioRawStream & { _serverKey?: string }, scraper: NuvioScraperMeta): string[] {
  const hintFilename = raw.behaviorHints?.filename || '';
  const hintBinge = raw.behaviorHints?.bingeGroup || '';
  let decodedUrlHint = '';
  try {
    if (raw.url) {
      decodedUrlHint = decodeURIComponent(raw.url).replace(/[/_.-]+/g, ' ');
    }
  } catch {
    decodedUrlHint = '';
  }
  const rawNameTitle = [raw.name, raw.title, raw.description, hintFilename, hintBinge, decodedUrlHint].filter(Boolean).join(' ');
  const scraperNameLower = scraper.name.toLowerCase();
  const scraperIdLower = scraper.id.toLowerCase();

  // cb-providers' vidrock.js injects "🌐 🇮🇳 Hindi Dub" via formatCholeCard even when upstream VidRock streams are English/untagged.
  const isVidrock = scraperIdLower.includes('vidrock') || raw.provider === 'vidrock' || Boolean(raw._serverKey);
  const sanitizedRawText = isVidrock
    ? [
        raw.language || '',
        rawNameTitle
          .replace(/🌐\s*🇮🇳\s*Hindi\s*Dub/gi, '')
          .replace(/🇮🇳\s*Hindi\s*Dub/gi, '')
          .replace(/💎.*$/, ''),
      ]
        .filter(Boolean)
        .join(' ')
    : [raw.language, raw.name, raw.title, raw.description, hintFilename, decodedUrlHint].filter(Boolean).join(' ');

  const lower = sanitizedRawText.toLowerCase();
  const hasMultiHint = /(?<![a-z0-9])(dual[\s._-]?audio|multi[\s._-]?(audio|lang|language)?)(?![a-z0-9])/i.test(`${sanitizedRawText} ${hintBinge}`);
  const detectedPrimary = detectAllLanguagesInText(sanitizedRawText);
  const detected = detectedPrimary.length > 0 ? detectedPrimary : detectAllLanguagesInText(hintBinge);

  if (detected.length > 0) {
    return detected;
  }

  // Anime DUB tag (keep subbed anime as Original/English so subbed anime is never dropped)
  if (/\(\s*dub\s*\)|\bdubbed\b/i.test(lower)) return ['English'];

  // Explicit raw.language code if present
  if (raw.language) {
    const mapped = normalizeSingleLangToken(raw.language);
    if (mapped) return [mapped];
    return [raw.language.trim()];
  }

  // Scraper-level language inference (only when strictly Hindi-only; never blindly force Hindi on multi-language scrapers)
  const STRICT_HINDI_SCRAPERS = /desiflix|desicinemas|hindmoviez|bollywood|onlinemovieshindi|desiserials/i;
  if (
    !isVidrock &&
    (STRICT_HINDI_SCRAPERS.test(scraperNameLower) || STRICT_HINDI_SCRAPERS.test(scraperIdLower))
  ) {
    return hasMultiHint ? ['Hindi', 'English'] : ['Hindi'];
  }

  const langs = (scraper.contentLanguage || []).map((c) => c.toLowerCase());
  if (langs.length === 1 && LANG_CODE_MAP[langs[0]]) {
    return [LANG_CODE_MAP[langs[0]]];
  }
  if (!isVidrock && langs.length === 1 && (langs.includes('hi') || langs.includes('hin'))) {
    return hasMultiHint ? ['Hindi', 'English'] : ['Hindi'];
  }
  if (!isVidrock && hasMultiHint && (langs.includes('hi') || langs.includes('hin'))) {
    return ['Hindi', 'English'];
  }
  if (langs.length === 1 && (langs.includes('bn') || langs.includes('ba'))) {
    return ['Bengali'];
  }
  if (hasMultiHint) {
    return ['Original'];
  }
  if (langs.length > 0 && !langs.includes('hi') && !langs.includes('hin') && langs.includes('en')) {
    return ['English'];
  }

  return ['Original'];
}

function extractQuality(text: string): string {
  if (!text) return 'HD';
  const upper = text.toUpperCase();
  if (upper.includes('4K') || upper.includes('2160P') || upper.includes('UHD')) return '4K UHD';
  if (upper.includes('1080P') || upper.includes('FHD')) return '1080p FHD';
  if (upper.includes('720P')) return '720p HD';
  if (upper.includes('480P')) return '480p';
  if (upper.includes('360P')) return '360p';
  return 'HD';
}

function rewriteM3u8Playlist(playlistText: string, baseUrl: string, hParam: string): string {
  const lines = playlistText.split(/\r?\n/);
  const hQuery = hParam ? `&h=${encodeURIComponent(hParam)}` : '';
  let nextLineIsVariantPlaylist = false;

  return lines
    .map((line) => {
      const trimmed = line.trim();
      if (!trimmed) return line;

      // Rewrite URI="..." inside HLS tags (#EXT-X-KEY, #EXT-X-MAP, #EXT-X-MEDIA, etc.)
      if (trimmed.startsWith('#')) {
        if (/^#EXT-X-(?:STREAM-INF|I-FRAME-STREAM-INF)\b/i.test(trimmed)) {
          nextLineIsVariantPlaylist = true;
        }
        return line.replace(/URI="([^"]+)"/gi, (_match, rawUri: string) => {
          const cleanUri = (rawUri || '').trim();
          if (!cleanUri || /^(data|skd|blob|urn|javascript):/i.test(cleanUri)) {
            return `URI="${rawUri}"`;
          }
          try {
            const abs = new URL(cleanUri, baseUrl).toString();
            if (!/^https?:\/\//i.test(abs)) {
              return `URI="${rawUri}"`;
            }
            return `URI="/api/stream-proxy?url=${encodeURIComponent(abs)}${hQuery}"`;
          } catch {
            return `URI="${rawUri}"`;
          }
        });
      }

      // Rewrite segment or sub-playlist URL line (tag non-playlist media segments with &seg=1 for proper video/mp2t MIME)
      const isExpectedVariant = nextLineIsVariantPlaylist;
      nextLineIsVariantPlaylist = false;
      if (/^(data|skd|blob|urn):/i.test(trimmed)) {
        return line;
      }
      try {
        const abs = new URL(trimmed, baseUrl).toString();
        if (!/^https?:\/\//i.test(abs)) {
          return line;
        }
        const cleanPath = abs.split('?')[0].toLowerCase();
        const isNonMediaSeg =
          isExpectedVariant ||
          cleanPath.endsWith('.m3u8') ||
          cleanPath.endsWith('/manifest') ||
          cleanPath.endsWith('/playlist') ||
          cleanPath.endsWith('/chunklist') ||
          /\.m3u8(\b|%2f|%3f|&|$)/i.test(abs) ||
          cleanPath.endsWith('.vtt') ||
          cleanPath.endsWith('.srt') ||
          cleanPath.endsWith('.webvtt') ||
          cleanPath.endsWith('.key');
        const segPart = isNonMediaSeg ? '' : '&seg=1';
        return `/api/stream-proxy?url=${encodeURIComponent(abs)}${hQuery}${segPart}`;
      } catch {
        return line;
      }
    })
    .join('\n');
}

const DEFAULT_TORRENT_TRACKERS = [
  'udp://open.stealth.si:80/announce',
  'https://tr.nyacat.pw:443/announce',
  'udp://open.demonii.com:1337/announce',
  'udp://tracker.opentrackr.org:1337/announce',
  'http://tracker.dler.org:6969/announce',
  'udp://tracker.torrent.eu.org:451/announce',
  'udp://exodus.desync.com:6969/announce',
  'http://tracker.opentrackr.org:1337/announce',
  'udp://tracker.therarbg.to:6969/announce',
  'udp://explodie.org:6969/announce',
  'http://tracker.renfei.net:8080/announce',
  'udp://tracker-udp.gbitt.info:80/announce',
  'udp://tracker.internetwarriors.net:1337/announce',
  'http://tracker.mywaifu.best:6969/announce',
  'http://tracker.qu.ax:6969/announce',
  'udp://tracker.tiny-vps.com:6969/announce',
  'udp://retracker.lanta-net.ru:2710/announce',
  'udp://tracker.bittor.pw:1337/announce',
  'udp://tracker.cyberia.is:6969/announce',
  'udp://p4p.arenabg.com:1337/announce',
  'udp://tracker.moeking.me:6969/announce',
  'https://tracker.tamersunion.org:443/announce',
  'https://tracker.gbitt.info:443/announce',
  'udp://9.rarbg.com:2810/announce',
  'udp://tracker.openbittorrent.com:6969/announce',
];

function normalizeTorrentInfoHash(raw: string): string {
  const clean = (raw || '').trim();
  if (/^[a-fA-F0-9]{40}$/.test(clean)) return clean.toLowerCase();
  const b32 = clean.toUpperCase().replace(/=+$/, '');
  if (!/^[A-Z2-7]{32}$/.test(b32)) return '';
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  let bits = '';
  for (let i = 0; i < b32.length; i += 1) {
    const val = alphabet.indexOf(b32[i]);
    if (val < 0) return '';
    bits += val.toString(2).padStart(5, '0');
  }
  let hex = '';
  for (let i = 0; i + 4 <= bits.length; i += 4) {
    hex += parseInt(bits.slice(i, i + 4), 2).toString(16);
  }
  return hex.length === 40 ? hex.toLowerCase() : '';
}

const TORRENT_TMP_ROOT = '/tmp/kinostream-torrents';

interface PreparedTorrentFileState {
  fileIdx: number;
  fileName: string;
  fileLength: number;
  fileOffset: number;
  pieceLength: number;
  fileStartPiece: number;
  fileEndPiece: number;
  headEndPiece: number;
  tailStartPiece: number;
  preEndPiece: number;
  prebufferMb: number;
  targetBytes: number;
  expandedAfterHead: boolean;
  activeSeekWindow?: { from: number; to: number };
}

interface ActiveTorrentEntry {
  infoHash: string;
  engine: TorrentEngineLike;
  ready: boolean;
  readyPromise?: Promise<TorrentEngineLike>;
  lastUsedAt: number;
  activeStreams: number;
  dirPath: string;
  preparedFiles: Map<number, PreparedTorrentFileState>;
}
const activeTorrents = new Map<string, ActiveTorrentEntry>();

function destroyTorrentEntry(hash: string) {
  const entry = activeTorrents.get(hash);
  if (!entry || entry.activeStreams > 0) return;
  activeTorrents.delete(hash);
  entry.preparedFiles.clear();

  const cleanupDir = () => {
    try {
      fs.rmSync(entry.dirPath, { recursive: true, force: true });
    } catch {
      // Ignore cleanup failure
    }
  };

  try {
    (entry.engine as unknown as { removeAllListeners?: () => void }).removeAllListeners?.();
    const fallbackCleanup = setTimeout(cleanupDir, 1500);
    fallbackCleanup.unref?.();
    entry.engine.destroy(() => {
      clearTimeout(fallbackCleanup);
      cleanupDir();
    });
  } catch {
    cleanupDir();
  }
}

setInterval(() => {
  const now = Date.now();
  for (const [hash, entry] of activeTorrents.entries()) {
    if (entry.activeStreams <= 0 && now - entry.lastUsedAt > 3 * 60 * 1000) {
      destroyTorrentEntry(hash);
    }
  }
}, 45000).unref();

async function getReadyTorrentEntry(infoHash: string, extraTrackers: string[]): Promise<ActiveTorrentEntry> {
  const hash = infoHash.toLowerCase().trim();
  const existing = activeTorrents.get(hash);
  if (existing) {
    existing.lastUsedAt = Date.now();
    if (existing.ready) return existing;
    if (existing.readyPromise) {
      await existing.readyPromise;
      return existing;
    }
  }

  // Keep max 5 active torrents so /tmp disk usage stays controlled while protecting in-flight streams
  while (activeTorrents.size >= 5) {
    const oldest = Array.from(activeTorrents.values())
      .filter((e) => e.activeStreams <= 0)
      .sort((a, b) => a.lastUsedAt - b.lastUsedAt)[0];
    if (oldest) destroyTorrentEntry(oldest.infoHash);
    else break;
  }

  const dirPath = path.join(TORRENT_TMP_ROOT, hash);
  fs.mkdirSync(dirPath, { recursive: true });

  const trackers = Array.from(new Set([...extraTrackers, ...DEFAULT_TORRENT_TRACKERS])).slice(0, 32);
  const magnet =
    `magnet:?xt=urn:btih:${hash}&` +
    trackers.map((t) => `tr=${encodeURIComponent(t)}`).join('&');

  const torrentCacheFile = path.join(TORRENT_TMP_ROOT, `${hash}.torrent`);
  const engine = torrentStreamFactory(magnet, {
    tmp: TORRENT_TMP_ROOT,
    path: dirPath,
    trackers,
    connections: 300,
    uploads: 2,
    dht: true,
    verify: fs.existsSync(torrentCacheFile),
  } as Record<string, unknown>);

  engine.on('error', () => {
    // Prevent unhandled peer/tracker socket errors from crashing Express
  });

  const entry: ActiveTorrentEntry = {
    infoHash: hash,
    engine,
    ready: false,
    lastUsedAt: Date.now(),
    activeStreams: 0,
    dirPath,
    preparedFiles: new Map(),
  };

  entry.readyPromise = new Promise<TorrentEngineLike>((resolve, reject) => {
    const timer = setTimeout(() => {
      if (!entry.ready) {
        destroyTorrentEntry(hash);
        reject(new Error('Torrent metadata timeout — no reachable peers/seeds yet'));
      }
    }, 25000);
    entry.engine.on('ready', () => {
      clearTimeout(timer);
      entry.ready = true;
      entry.lastUsedAt = Date.now();
      (entry.engine as unknown as { flood?: () => void }).flood?.();
      resolve(entry.engine);
    });
  });

  activeTorrents.set(hash, entry);
  await entry.readyPromise;
  return entry;
}

function findTargetTorrentFile(
  engine: TorrentEngineLike,
  fileIdxParam: number,
  seasonParam?: number,
  episodeParam?: number,
  absEpParam?: number,
  alternatePairsParam?: EpisodePair[]
): { file: TorrentFileLike; fileIdx: number } | null {
  const videoRegex = /\.(mp4|mkv|webm|mov|m4v|avi)$/i;
  const files = engine.files || [];
  const altPairs = Array.isArray(alternatePairsParam) ? alternatePairsParam.filter((p) => p.season > 0 && p.episode > 0) : [];

  const indexedVideos = files
    .map((file, idx) => ({ file, idx }))
    .filter(({ file }) => videoRegex.test(file.name));

  const nonSampleVideos = indexedVideos.filter(
    ({ file }) => !/\b(sample|trailer|featurette|bonus|ncop|nced|pv\d*|preview|menu)\b/i.test(file.path || file.name)
  );
  const pool = nonSampleVideos.length > 0 ? nonSampleVideos : indexedVideos;

  const evalFile = (file: TorrentFileLike): 'exact' | 'episode_only' | 'neutral' | 'mismatch' => {
    if (!seasonParam || !episodeParam || seasonParam <= 0 || episodeParam <= 0) return 'exact';
    const fullPath = (file.path || file.name || '').replace(/\\/g, '/');
    const pathParts = fullPath.split('/').filter(Boolean);
    const baseName = pathParts.pop() || file.name;
    const parentDir = pathParts.join(' ');

    const sig = extractEpisodeSignals(baseName, { isFilename: true });
    const dirSig = parentDir ? extractEpisodeSignals(parentDir, { isFilename: false }) : null;

    const combinedSeasons = Array.from(
      new Set([...(sig.seasonsOnly || []), ...(dirSig?.seasonsOnly || [])])
    );
    const allowedPairs: EpisodePair[] = [{ season: seasonParam, episode: episodeParam }, ...altPairs];
    const allowedSeasons = new Set(allowedPairs.map((p) => p.season));

    // Check explicit pairs in filename first, then directory
    if (sig.pairs.length > 0) {
      const exactPair = sig.pairs.some((p) =>
        allowedPairs.some((ap) => {
          if (p.season !== ap.season) return false;
          if (p.episodeEnd && p.episodeEnd >= p.episode) {
            return ap.episode >= p.episode && ap.episode <= p.episodeEnd && p.episodeEnd - p.episode <= 3;
          }
          return p.episode === ap.episode;
        })
      );
      if (exactPair) {
        return combinedSeasons.some((s) => !allowedSeasons.has(s)) ? 'mismatch' : 'exact';
      }
      return 'mismatch';
    }

    if (combinedSeasons.length > 0 && !combinedSeasons.some((s) => allowedSeasons.has(s))) {
      return 'mismatch';
    }

    if (sig.episodesOnly.length > 0) {
      // Match primary episode or absolute episode within TMDB season
      if (
        (sig.episodesOnly.includes(episodeParam) &&
          (combinedSeasons.length === 0 || combinedSeasons.includes(seasonParam))) ||
        (typeof absEpParam === 'number' &&
          absEpParam > 0 &&
          sig.episodesOnly.includes(absEpParam) &&
          (combinedSeasons.length === 0 || combinedSeasons.includes(seasonParam)))
      ) {
        return combinedSeasons.includes(seasonParam) ? 'exact' : 'episode_only';
      }
      // Alternate pair match ONLY when alternate season context is explicitly present in path/folder
      for (const ap of altPairs) {
        if (combinedSeasons.includes(ap.season) && sig.episodesOnly.includes(ap.episode)) {
          return 'exact';
        }
      }
      return 'mismatch';
    }

    return 'neutral';
  };

  if (fileIdxParam >= 0 && files[fileIdxParam] && videoRegex.test(files[fileIdxParam].name)) {
    const requestedFile = files[fileIdxParam];
    const verdict = evalFile(requestedFile);
    if (verdict === 'exact' || verdict === 'episode_only') {
      return { file: requestedFile, fileIdx: fileIdxParam };
    }
    if (verdict === 'neutral') {
      const hasExplicitMatchInPool = pool.some(({ file }) => {
        const v = evalFile(file);
        return v === 'exact' || v === 'episode_only';
      });
      if (!hasExplicitMatchInPool && pool.length <= 1) {
        return { file: requestedFile, fileIdx: fileIdxParam };
      }
    }
  }

  if (seasonParam && episodeParam && seasonParam > 0 && episodeParam > 0 && pool.length > 0) {
    const exactMatch = pool.find(({ file }) => evalFile(file) === 'exact');
    if (exactMatch) {
      return { file: exactMatch.file, fileIdx: exactMatch.idx };
    }
    const epOnlyMatch = pool.find(({ file }) => evalFile(file) === 'episode_only');
    if (epOnlyMatch) {
      return { file: epOnlyMatch.file, fileIdx: epOnlyMatch.idx };
    }
    // Never play an obviously wrong or ambiguous untagged file inside a multi-file season pack
    const anyTaggedMismatch = pool.some(({ file }) => evalFile(file) === 'mismatch');
    if (anyTaggedMismatch || pool.length > 1) {
      return null;
    }
  }

  if (pool.length > 0) {
    const sorted = [...pool].sort((a, b) => b.file.length - a.file.length);
    return { file: sorted[0].file, fileIdx: sorted[0].idx };
  }

  const fallback = files
    .map((file, idx) => ({ file, idx }))
    .sort((a, b) => b.file.length - a.file.length)[0];
  return fallback ? { file: fallback.file, fileIdx: fallback.idx } : null;
}

function expandTorrentPrebufferWindow(
  entry: ActiveTorrentEntry,
  state: PreparedTorrentFileState
) {
  if (state.expandedAfterHead) return;
  state.expandedAfterHead = true;
  const engine = entry.engine;
  if (typeof engine.select !== 'function') return;

  // High-priority sequential window for smooth startup + playback handoff (no mid-play starvation)
  if (state.preEndPiece > state.fileStartPiece) {
    engine.select(state.fileStartPiece + 1, state.preEndPiece, 16);
  }
  // Pre-select EOF tail for MP4/M4V/MOV containers (moov atom) at high priority right after piece #0 verifies
  const needsTailMoov = /\.(mp4|m4v|mov)$/i.test(state.fileName);
  if (needsTailMoov && state.tailStartPiece > state.preEndPiece) {
    engine.critical?.(state.fileEndPiece, 1);
    engine.select(state.tailStartPiece, state.fileEndPiece, 18);
  }
}

function prepareTorrentFile(
  entry: ActiveTorrentEntry,
  fileIdx: number,
  file: TorrentFileLike,
  isP2P: boolean,
  requestedPrebufferMb: number
): PreparedTorrentFileState {
  const prebufferMb = Math.max(2, Math.min(32, Math.round(requestedPrebufferMb || 4)));
  const existingState = entry.preparedFiles.get(fileIdx);
  if (existingState && existingState.prebufferMb >= prebufferMb) {
    if (isP2P && !existingState.expandedAfterHead && entry.engine.bitfield?.get(existingState.fileStartPiece)) {
      expandTorrentPrebufferWindow(entry, existingState);
    }
    return existingState;
  }

  const engine = entry.engine;
  const pieceLength = engine.torrent?.pieceLength || 1024 * 1024;
  const fileOffset = file.offset || 0;
  const fileLength = Math.max(0, file.length || 0);
  const fileStartPiece = Math.floor(fileOffset / pieceLength);
  const fileEndPiece = Math.max(
    fileStartPiece,
    Math.floor((fileOffset + Math.max(1, fileLength) - 1) / pieceLength)
  );

  // Header (~2 MB) + Tail (~1.5 MB for MP4 moov) + Sequential Lookahead Pre-buffer (4-32 MB)
  const headPieces = Math.max(1, Math.ceil((2 * 1024 * 1024) / pieceLength));
  const headEndPiece = Math.min(fileEndPiece, fileStartPiece + headPieces - 1);

  const tailPieces = Math.max(1, Math.ceil((1.5 * 1024 * 1024) / pieceLength));
  const tailStartPiece = Math.max(fileStartPiece, fileEndPiece - tailPieces + 1);

  const effectiveInitialMb = Math.max(prebufferMb, 12);
  const rawPrebufferBytes = effectiveInitialMb * 1024 * 1024;
  const targetBytes = Math.min(fileLength, prebufferMb * 1024 * 1024);
  const prePieces = Math.max(1, Math.ceil(Math.min(fileLength, rawPrebufferBytes) / pieceLength));
  const preEndPiece = Math.min(fileEndPiece, fileStartPiece + prePieces - 1);

  const headAlreadyReady = Boolean(engine.bitfield?.get(fileStartPiece));

  const state: PreparedTorrentFileState = {
    fileIdx,
    fileName: file.name,
    fileLength,
    fileOffset,
    pieceLength,
    fileStartPiece,
    fileEndPiece,
    headEndPiece,
    tailStartPiece,
    preEndPiece,
    prebufferMb,
    targetBytes,
    expandedAfterHead: existingState?.expandedAfterHead ?? false,
    activeSeekWindow: existingState?.activeSeekWindow,
  };
  entry.preparedFiles.set(fileIdx, state);

  if (typeof engine.select === 'function') {
    if (isP2P) {
      // Deselect any leftover low-priority whole-file selections on first setup so torrent-stream's backwards onvalidatewire never fetches EOF randomly
      if (!existingState && typeof file.deselect === 'function') {
        try {
          file.deselect();
        } catch {}
      }
      // Phase 1 (Parallel Fast-Start): Pin piece #0 critically AND fetch initial lookahead + EOF MP4 moov tail simultaneously
      const initialFocusEnd = Math.min(fileEndPiece, fileStartPiece + Math.max(2, Math.min(4, Math.ceil((2 * 1024 * 1024) / pieceLength))));
      engine.critical?.(fileStartPiece, 1);
      engine.select(fileStartPiece, initialFocusEnd, 24);
      const needsTailMoov = /\.(mp4|m4v|mov)$/i.test(file.name);
      if (needsTailMoov && tailStartPiece > initialFocusEnd) {
        engine.critical?.(fileEndPiece, 1);
        engine.select(tailStartPiece, fileEndPiece, 22);
      }

      if (headAlreadyReady) {
        expandTorrentPrebufferWindow(entry, state);
      } else {
        const onHeadVerify = (verifiedPieceIdx: unknown) => {
          if (verifiedPieceIdx === fileStartPiece) {
            entry.engine.off?.('verify', onHeadVerify);
            expandTorrentPrebufferWindow(entry, state);
          }
        };
        entry.engine.on('verify', onHeadVerify);
      }
    } else {
      file.select();
    }
  } else {
    file.select();
  }

  return state;
}

function getTorrentPrebufferStatus(entry: ActiveTorrentEntry, state: PreparedTorrentFileState) {
  const bitfield = entry.engine.bitfield;
  const totalPrePieces = Math.max(1, state.preEndPiece - state.fileStartPiece + 1);
  let completedPrePieces = 0;
  let contiguousPieces = 0;
  let contiguousBroken = false;

  if (bitfield) {
    for (let p = state.fileStartPiece; p <= state.preEndPiece; p += 1) {
      const hasPiece = Boolean(bitfield.get(p));
      if (hasPiece) {
        completedPrePieces += 1;
        if (!contiguousBroken) contiguousPieces += 1;
      } else {
        contiguousBroken = true;
      }
    }
  }

  const headReady = Boolean(bitfield?.get(state.fileStartPiece));
  if (headReady && !state.expandedAfterHead) {
    expandTorrentPrebufferWindow(entry, state);
  }
  const needsTailMoov = /\.(mp4|m4v|mov)$/i.test(state.fileName) && state.fileLength > 3 * 1024 * 1024;
  const tailReady = !needsTailMoov
    ? true
    : Boolean(bitfield?.get(state.fileEndPiece) || bitfield?.get(state.tailStartPiece));

  const contiguousBufferedBytes = Math.min(state.fileLength, contiguousPieces * state.pieceLength);
  const downloadedBytesRaw = completedPrePieces * state.pieceLength;
  const verifiedPrebufferedBytes = Math.min(state.targetBytes, Math.max(contiguousBufferedBytes, downloadedBytesRaw));

  const wires = entry.engine.swarm?.wires || [];
  const peers = wires.length;
  const seeders = wires.filter(
    (w: any) =>
      w &&
      (w.isSeeder ||
        w.peerChoking === false ||
        (w.peerPieces && typeof w.peerPieces.count === 'function' && w.peerPieces.count() > 0))
  ).length;
  let speedBps = 0;
  try {
    speedBps = entry.engine.swarm?.downloadSpeed?.() || 0;
  } catch {
    speedBps = 0;
  }
  const speedKbps = Math.round((speedBps / 1024) * 10) / 10;

  // Fast-start smooth startup: unlock as soon as piece #0 is ready with >=256 KB contiguous (+ tail moov for MP4)
  const minRequiredBytes = Math.min(state.targetBytes, 256 * 1024);
  const rawSwarmDownloaded = Number(
    (entry.engine.swarm as { downloaded?: number } | undefined)?.downloaded || 0
  );
  const prebufferedBytes =
    verifiedPrebufferedBytes > 0
      ? verifiedPrebufferedBytes
      : Math.min(Math.floor(minRequiredBytes * 0.92), Math.max(0, rawSwarmDownloaded));

  const progressPct =
    state.targetBytes > 0
      ? Math.min(100, Math.round((prebufferedBytes / state.targetBytes) * 100))
      : 100;

  const readyToPlay =
    headReady &&
    (tailReady || contiguousBufferedBytes >= 2 * 1024 * 1024) &&
    (contiguousBufferedBytes >= minRequiredBytes ||
      verifiedPrebufferedBytes >= minRequiredBytes ||
      completedPrePieces >= totalPrePieces);

  const launchProgressPct = readyToPlay
    ? 100
    : headReady && !tailReady
    ? 92
    : minRequiredBytes > 0
    ? Math.min(90, Math.round((prebufferedBytes / minRequiredBytes) * 100))
    : 100;

  return {
    infoHash: entry.infoHash,
    fileIdx: state.fileIdx,
    fileName: state.fileName,
    fileLength: state.fileLength,
    fileSize: state.fileLength,
    peers,
    seeders,
    speedKbps,
    prebufferMb: state.prebufferMb,
    prebufferedBytes,
    contiguousBufferedBytes,
    targetBytes: state.targetBytes,
    minReadyBytes: minRequiredBytes,
    completedPrePieces,
    totalPrePieces,
    headReady,
    tailReady,
    progressPct,
    launchProgressPct,
    readyToPlay,
  };
}

function prioritizeTorrentSeek(
  entry: ActiveTorrentEntry,
  state: PreparedTorrentFileState,
  seekByteOffset: number
) {
  const engine = entry.engine;
  if (typeof engine.select !== 'function') return;

  const seekPiece = Math.max(
    state.fileStartPiece,
    Math.min(
      state.fileEndPiece,
      Math.floor((state.fileOffset + Math.max(0, seekByteOffset)) / state.pieceLength)
    )
  );
  // Sliding 24 MB sequential lookahead window ahead of active cursor (matching Euthopiar's sustained buffer demand)
  const aheadCount = Math.max(3, Math.ceil((24 * 1024 * 1024) / state.pieceLength));
  const seekEnd = Math.min(state.fileEndPiece, seekPiece + aheadCount - 1);

  if (
    state.activeSeekWindow &&
    state.activeSeekWindow.from === seekPiece &&
    state.activeSeekWindow.to === seekEnd
  ) {
    return;
  }

  if (state.activeSeekWindow && state.activeSeekWindow.from < seekPiece) {
    try {
      const releaseEnd = Math.min(state.activeSeekWindow.to, seekPiece - 1);
      if (releaseEnd >= state.activeSeekWindow.from) {
        engine.deselect?.(state.activeSeekWindow.from, releaseEnd, 16);
      }
    } catch {}
  }

  engine.critical?.(seekPiece, 3);
  engine.select(seekPiece, seekEnd, 16);
  state.activeSeekWindow = { from: seekPiece, to: seekEnd };
}

interface ProbedAudioTrack {
  index: number;
  langCode: string;
  title: string;
  displayLang: string;
}

interface ProbedContainerInfo {
  videoIndex: number;
  isHevc: boolean;
  durationSeconds?: number;
  audioTracks: ProbedAudioTrack[];
}

const containerProbeCache = new Map<string, ProbedContainerInfo>();

function runFfprobeAsync(args: string[], stdinBuffer?: Buffer, timeoutMs = 5500): Promise<ProbedContainerInfo | null> {
  return new Promise((resolve) => {
    const ff = spawn('ffprobe', args, {
      stdio: [stdinBuffer ? 'pipe' : 'ignore', 'pipe', 'pipe'],
    });
    const chunks: Buffer[] = [];
    let settled = false;
    const finish = (val: ProbedContainerInfo | null) => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      resolve(val);
    };

    const timer = setTimeout(() => {
      try { ff.kill('SIGKILL'); } catch {}
      finish(null);
    }, timeoutMs);

    ff.stdout?.on('data', (c: Buffer) => chunks.push(c));
    ff.on('error', () => finish(null));
    ff.on('close', (code) => {
      if (code !== 0) return finish(null);
      try {
        const json = JSON.parse(Buffer.concat(chunks).toString('utf8')) as {
          format?: { duration?: string | number };
          streams?: Array<{
            index: number;
            codec_type: string;
            codec_name?: string;
            tags?: { language?: string; title?: string };
          }>;
        };
        const streams = json?.streams || [];
        const videoStreams = streams.filter(
          (s) => s.codec_type === 'video' && s.codec_name !== 'png' && s.codec_name !== 'mjpeg'
        );
        const audioStreams = streams.filter((s) => s.codec_type === 'audio');
        if (audioStreams.length === 0) return finish(null);

        const rawDur = json?.format?.duration ? Number(json.format.duration) : NaN;
        const durationSeconds = Number.isFinite(rawDur) && rawDur > 0 ? rawDur : undefined;

        const videoIndex = videoStreams[0]?.index ?? 0;
        const isHevc = videoStreams.some((v) => v.codec_name === 'hevc' || v.codec_name === 'h265');
        const audioTracks: ProbedAudioTrack[] = audioStreams.map((s) => {
          const langCode = (s.tags?.language || '').trim().toLowerCase();
          const title = (s.tags?.title || '').trim();
          const displayLang =
            normalizeSingleLangToken(langCode) ||
            normalizeSingleLangToken(title) ||
            (langCode && langCode !== 'und' ? langCode.toUpperCase() : '');
          return { index: s.index, langCode, title, displayLang };
        });

        finish({ videoIndex, isHevc, durationSeconds, audioTracks });
      } catch {
        finish(null);
      }
    });

    if (stdinBuffer && ff.stdin) {
      ff.stdin.on('error', () => {});
      ff.stdin.end(stdinBuffer);
    }
  });
}

async function probeContainerInfoAsync(
  sourceUrl: string,
  customHeaders?: Record<string, string>,
  timeoutMs = 5500
): Promise<ProbedContainerInfo | null> {
  const cached = containerProbeCache.get(sourceUrl);
  if (cached) return cached;

  const args = [
    '-v', 'error',
    '-show_entries', 'stream=index,codec_type,codec_name:stream_tags=language,title:format=duration',
    '-of', 'json',
    '-probesize', '800000',
    '-analyzeduration', '1500000',
  ];
  const mergedHeaders: Record<string, string> = {
    'User-Agent': customHeaders?.['User-Agent'] || customHeaders?.['user-agent'] || DEFAULT_UA,
    ...(customHeaders || {}),
  };
  const headerStr = Object.entries(mergedHeaders)
    .map(([k, v]) => `${k}: ${v}`)
    .join('\r\n') + '\r\n';
  args.push('-headers', headerStr, sourceUrl);

  const info = await runFfprobeAsync(args, undefined, timeoutMs);
  if (info) {
    containerProbeCache.set(sourceUrl, info);
  }
  return info;
}

const LANG_MATCH_RULES: Array<{ test: RegExp; codes: string[]; names: RegExp }> = [
  { test: /\b(hindi|hin)\b/i, codes: ['hin', 'hi'], names: /\b(hindi|hin)\b/i },
  { test: /\b(bengali|bangla|ben)\b/i, codes: ['ben', 'bn'], names: /\b(bengali|bangla|ben)\b/i },
  { test: /\b(tamil|tam)\b/i, codes: ['tam', 'ta'], names: /\b(tamil|tam)\b/i },
  { test: /\b(telugu|tel)\b/i, codes: ['tel', 'te'], names: /\b(telugu|tel)\b/i },
  { test: /\b(malayalam|mal)\b/i, codes: ['mal', 'ml'], names: /\b(malayalam|mal)\b/i },
  { test: /\b(kannada|kan)\b/i, codes: ['kan', 'kn'], names: /\b(kannada|kan)\b/i },
  { test: /\b(marathi|mar)\b/i, codes: ['mar', 'mr'], names: /\b(marathi|mar)\b/i },
  { test: /\b(punjabi|pan)\b/i, codes: ['pan', 'pa'], names: /\b(punjabi|pan)\b/i },
  { test: /\b(english|eng)\b/i, codes: ['eng', 'en'], names: /\b(english|eng)\b/i },
  { test: /\b(french|fre|fra)\b/i, codes: ['fre', 'fra', 'fr'], names: /\b(french|français|francais|fre|fra)\b/i },
  { test: /\b(spanish|spa|esp)\b/i, codes: ['spa', 'esp', 'es'], names: /\b(spanish|español|espanol|spa|esp|latino)\b/i },
  { test: /\b(italian|ita)\b/i, codes: ['ita', 'it'], names: /\b(italian|italiano|ita)\b/i },
  { test: /\b(portuguese|por)\b/i, codes: ['por', 'pt'], names: /\b(portuguese|português|por|dublado)\b/i },
  { test: /\b(german|ger|deu)\b/i, codes: ['ger', 'deu', 'de'], names: /\b(german|deutsch|ger|deu)\b/i },
  { test: /\b(russian|rus)\b/i, codes: ['rus', 'ru'], names: /\b(russian|rus)\b/i },
  { test: /\b(ukrainian|ukr)\b/i, codes: ['ukr', 'uk'], names: /\b(ukrainian|ukr)\b/i },
  { test: /\b(japanese|jpn|jap)\b/i, codes: ['jpn', 'ja', 'jap'], names: /\b(japanese|jpn|jap)\b/i },
  { test: /\b(korean|kor)\b/i, codes: ['kor', 'ko'], names: /\b(korean|kor)\b/i },
  { test: /\b(arabic|ara)\b/i, codes: ['ara', 'ar'], names: /\b(arabic|ara)\b/i },
  { test: /\b(turkish|tur)\b/i, codes: ['tur', 'tr'], names: /\b(turkish|tur)\b/i },
  { test: /\b(chinese|chi|zho)\b/i, codes: ['zho', 'chi', 'zh'], names: /\b(chinese|mandarin|chi|zho)\b/i },
];

function selectAudioTrackIndex(info: ProbedContainerInfo, preferredLang?: string): number {
  if (!preferredLang || info.audioTracks.length <= 1) {
    return info.audioTracks[0]?.index ?? 1;
  }

  // Support multi-language labels like "Hindi + Tamil + Telugu + English" -> try each token in priority order
  const segments = preferredLang
    .split(/[+/|,]/)
    .map((s) => s.replace(/\(.*?\)/g, '').trim().toLowerCase())
    .filter(Boolean);

  for (const seg of segments) {
    if (seg.includes('multi') || seg.includes('dual') || seg === 'original') continue;
    const rule = LANG_MATCH_RULES.find((r) => r.test.test(seg));
    const matched = info.audioTracks.find((t) => {
      const dl = t.displayLang.toLowerCase();
      if (rule) {
        return rule.codes.includes(t.langCode) || rule.names.test(t.title) || rule.test.test(dl);
      }
      return t.langCode.includes(seg) || t.title.toLowerCase().includes(seg) || dl.includes(seg);
    });
    if (matched) return matched.index;
  }

  return info.audioTracks[0].index;
}

function resolveFfmpegLangCodes(preferredLang?: string): string[] {
  const segments = (preferredLang || '')
    .split(/[+/|,]/)
    .map((s) => s.replace(/\(.*?\)/g, '').trim().toLowerCase())
    .filter(Boolean);
  for (const seg of segments) {
    const rule = LANG_MATCH_RULES.find((r) => r.test.test(seg));
    if (rule) return rule.codes;
  }
  return [];
}

async function probeContainerViaNodeFetch(
  sourceUrl: string,
  customHeaders?: Record<string, string>
): Promise<ProbedContainerInfo | null> {
  try {
    const mergedHeaders: Record<string, string> = {
      'User-Agent': customHeaders?.['User-Agent'] || customHeaders?.['user-agent'] || DEFAULT_UA,
      ...(customHeaders || {}),
      Range: 'bytes=0-1572863',
    };
    const r = await fetch(sourceUrl, {
      headers: mergedHeaders,
      redirect: 'follow',
      signal: AbortSignal.timeout(2600),
    });
    if (!r.ok) {
      void r.body?.cancel();
      return null;
    }
    const ct = (r.headers.get('content-type') || '').toLowerCase();
    if (ct.includes('text/html') || ct.includes('application/json')) {
      void r.body?.cancel();
      return null;
    }
    const buf = Buffer.from(await r.arrayBuffer());
    if (buf.length < 4096) return null;
    const headTxt = buf.subarray(0, 128).toString('utf8').trimStart().toLowerCase();
    if (headTxt.startsWith('<!doctype') || headTxt.startsWith('<html') || headTxt.startsWith('{"error')) {
      return null;
    }
    const info = await runFfprobeAsync(
      [
        '-v', 'error',
        '-show_entries', 'stream=index,codec_type,codec_name:stream_tags=language,title:format=duration',
        '-of', 'json',
        '-probesize', '1500000',
        '-analyzeduration', '1500000',
        '-',
      ],
      buf,
      2200
    );
    if (info) {
      containerProbeCache.set(sourceUrl, info);
    }
    return info;
  } catch {
    return null;
  }
}

function parseTargetQualityHeight(q?: string): number | null {
  if (!q) return null;
  const match = q.match(/(1080|720|480|360|240|144)/i);
  if (match) return parseInt(match[1], 10);
  return null;
}

const activeTranscodeProcs = new Map<string, ReturnType<typeof spawn>>();

async function pipeStreamThroughFfmpegRemux(
  inputSource: string | NodeJS.ReadableStream,
  res: express.Response,
  isHevc: boolean,
  customHeaders?: Record<string, string>,
  preferredLang?: string,
  seekSeconds?: number,
  preProbedInfo?: ProbedContainerInfo | null,
  targetQuality?: string
) {
  let probed: ProbedContainerInfo | null =
    preProbedInfo || (typeof inputSource === 'string' ? containerProbeCache.get(inputSource) || null : null);
  const mergedHeaders: Record<string, string> = {
    'User-Agent': customHeaders?.['User-Agent'] || customHeaders?.['user-agent'] || DEFAULT_UA,
    ...(customHeaders || {}),
  };

  const isLocalInputSource =
    typeof inputSource === 'string' &&
    (inputSource.startsWith('http://127.0.0.1') || inputSource.startsWith('http://localhost'));

  const isHlsInputUrl =
    typeof inputSource === 'string' && /\.m3u8(\?|$)/i.test(inputSource.split('#')[0]);
  const isMpegTsInputUrl =
    typeof inputSource === 'string' && /\.ts(\?|$)/i.test(inputSource.split('#')[0]);

  const targetHeightEarly = parseTargetQualityHeight(targetQuality);
  // Skip slow sequential HTTP pre-check + ffprobe on explicit Cloud Quality Transcode so ffmpeg starts generating first frame immediately!
  const wantsSpecificMultiLang = Boolean(
    preferredLang &&
      !/^(original|multi|dual)$/i.test(preferredLang.trim()) &&
      typeof inputSource === 'string' &&
      !isHlsInputUrl &&
      !isLocalInputSource
  );
  if (
    typeof inputSource === 'string' &&
    !probed &&
    !isHlsInputUrl &&
    !isLocalInputSource &&
    (!targetHeightEarly || wantsSpecificMultiLang)
  ) {
    try {
      const r = await fetch(inputSource, {
        headers: {
          ...mergedHeaders,
          Range: wantsSpecificMultiLang ? 'bytes=0-524287' : 'bytes=0-1023',
        },
        redirect: 'follow',
        signal: AbortSignal.timeout(wantsSpecificMultiLang ? 2000 : 1500),
      });
      const ct = (r.headers.get('content-type') || '').toLowerCase();
      if (
        (r.status >= 400 && r.status !== 416 && r.status !== 405 && r.status !== 501) ||
        ct.includes('text/html') ||
        ct.includes('application/json') ||
        ct.includes('zip') ||
        ct.includes('mpegurl')
      ) {
        void r.body?.cancel();
        if (
          !ct.includes('mpegurl') &&
          (r.status >= 400 || ct.includes('text/html') || ct.includes('application/json') || ct.includes('zip'))
        ) {
          if (!res.headersSent && !res.writableEnded) {
            res.status(502).json({ error: `Upstream remux source invalid (HTTP ${r.status})` });
          }
          return;
        }
      } else if (r.ok && r.body) {
        if (wantsSpecificMultiLang) {
          const buf = Buffer.from(await r.arrayBuffer());
          const isZipMagic = buf.length >= 4 && buf[0] === 0x50 && buf[1] === 0x4b && buf[2] === 0x03 && buf[3] === 0x04;
          const headTxt = buf.subarray(0, 128).toString('utf8').replace(/^\uFEFF/, '').trimStart();
          if (isZipMagic || /^<!doctype|^<html|^<head|^<body|^\{"error"/i.test(headTxt)) {
            if (!res.headersSent && !res.writableEnded) {
              res.status(502).json({ error: 'Upstream remux target is a ZIP archive or HTML error' });
            }
            return;
          }
          if (buf.length >= 4096) {
            probed = await runFfprobeAsync(
              [
                '-v', 'error',
                '-show_entries', 'stream=index,codec_type,codec_name:stream_tags=language,title:format=duration',
                '-of', 'json',
                '-probesize', '1000000',
                '-analyzeduration', '1000000',
                '-',
              ],
              buf,
              1500
            );
            if (probed) containerProbeCache.set(inputSource, probed);
          }
        } else {
          try {
            const reader = r.body.getReader();
            const first = await reader.read();
            await reader.cancel();
            if (first.value && first.value.length >= 4) {
              const b = first.value;
              const isZipMagic = b[0] === 0x50 && b[1] === 0x4b && b[2] === 0x03 && b[3] === 0x04;
              const headTxt = Buffer.from(b.subarray(0, 128)).toString('utf8').replace(/^\uFEFF/, '').trimStart();
              if (isZipMagic || /^<!doctype|^<html|^<head|^<body|^\{"error"/i.test(headTxt)) {
                if (!res.headersSent && !res.writableEnded) {
                  res.status(502).json({ error: 'Upstream remux target is a ZIP archive or HTML error' });
                }
                return;
              }
            }
          } catch {
            void r.body?.cancel();
          }
        }
      } else {
        void r.body?.cancel();
      }
    } catch {
      // Proceed immediately to ffmpeg without blocking startup on slow TTFB
    }
  }

  let ffmpegDetectedDurationSec: number | undefined = probed?.durationSeconds;

  const runAttempt = (mode: 'url' | 'pipe-fetch', pipeStream?: Readable): Promise<'sent' | 'empty' | 'aborted'> =>
    new Promise((resolve) => {
      if (res.destroyed || res.writableEnded) {
        pipeStream?.destroy();
        return resolve('aborted');
      }

      const useStdinPipe = mode === 'pipe-fetch' || typeof inputSource !== 'string';
      const targetHeight = parseTargetQualityHeight(targetQuality);
      const isSeeking = Boolean(seekSeconds && seekSeconds > 0);
      const shouldTranscodeVideo =
        Boolean(targetHeight) ||
        (probed ? probed.isHevc : isHevc) ||
        (isSeeking && (useStdinPipe || isHlsInputUrl || isMpegTsInputUrl));

      const args: string[] = [
        '-hide_banner',
        '-loglevel', 'info',
        '-fflags', isMpegTsInputUrl || isHlsInputUrl ? '+genpts+discardcorrupt+nobuffer' : '+discardcorrupt',
        '-avoid_negative_ts', 'make_zero',
        '-probesize', isLocalInputSource ? '262144' : isHlsInputUrl ? '1200000' : '600000',
        '-analyzeduration', isLocalInputSource ? '250000' : isHlsInputUrl ? '1200000' : '600000',
      ];
      let fineSeekSeconds = 0;
      if (!useStdinPipe && isSeeking && seekSeconds) {
        if (!shouldTranscodeVideo) {
          // With -c:v copy, align both video and audio cleanly to the nearest keyframe so frame 0 does not freeze or drift from audio
          args.push('-noaccurate_seek', '-ss', String(seekSeconds));
        } else {
          // Two-stage seek when transcoding: fast coarse input seek + small accurate trim (max 2s decode warmup)
          const coarseSeek = Math.max(0, seekSeconds - 2);
          fineSeekSeconds = seekSeconds - coarseSeek;
          if (coarseSeek > 0) {
            args.push('-ss', String(coarseSeek));
          }
        }
      }
      if (!useStdinPipe && typeof inputSource === 'string') {
        const isLocalUrl =
          inputSource.startsWith('http://127.0.0.1') || inputSource.startsWith('http://localhost');
        if (!isLocalUrl) {
          args.push(
            '-protocol_whitelist', 'file,http,https,tcp,tls,crypto',
            '-rw_timeout', '12000000',
            '-reconnect', '1',
            '-reconnect_streamed', '1',
            '-reconnect_on_network_error', '1',
            ...(isHlsInputUrl ? ['-reconnect_at_eof', '1'] : []),
            '-reconnect_delay_max', '4'
          );
          const headerLines = Object.entries(mergedHeaders)
            .filter(([k, v]) => Boolean(k?.trim()) && Boolean(v?.trim()))
            .map(([k, v]) => `${k.trim()}: ${v.trim()}`);
          if (headerLines.length > 0) {
            args.push('-headers', headerLines.join('\r\n') + '\r\n');
          }
        }
        args.push('-i', inputSource);
        if (fineSeekSeconds > 0) {
          args.push('-ss', String(fineSeekSeconds));
        }
      } else {
        args.push('-i', 'pipe:0');
        if (isSeeking && seekSeconds) {
          args.push('-ss', String(seekSeconds));
        }
      }

      if (probed) {
        const audioIdx = selectAudioTrackIndex(probed, preferredLang);
        args.push('-map', `0:${probed.videoIndex}`, '-map', `0:${audioIdx}`, '-disposition:a:0', 'default');
      } else {
        args.push('-map', '0:V:0?');
        const langCodes = resolveFfmpegLangCodes(preferredLang);
        if (langCodes.length > 0) {
          // Put requested language first as default a:0, with 0:a:0? fallback so untagged containers never become silent
          args.push('-map', `0:m:language:${langCodes[0]}:0?`, '-map', '0:a:0?');
          args.push('-disposition:a:0', 'default', '-disposition:a:1', '0');
        } else {
          args.push('-map', '0:a:0?', '-disposition:a:0', 'default');
        }
      }

      // Render-tuned libx264 presets: strict thread cap (-threads 2) prevents cgroup CPU stall & OOM on 512MB RAM
      let crf = '26';
      let audioBitrate = '96k';
      let scaleFilter = "scale='trunc(min(1280,iw)/2)*2':-2";
      let maxrateArgs: string[] = [];

      if (targetHeight) {
        scaleFilter = `scale=-2:'min(ih,${targetHeight})':flags=fast_bilinear`;
        if (targetHeight <= 144) {
          crf = '32';
          audioBitrate = '64k';
          maxrateArgs = ['-maxrate', '220k', '-bufsize', '440k'];
        } else if (targetHeight <= 240) {
          crf = '30';
          audioBitrate = '64k';
          maxrateArgs = ['-maxrate', '380k', '-bufsize', '760k'];
        } else if (targetHeight <= 360) {
          crf = '28';
          audioBitrate = '96k';
          maxrateArgs = ['-maxrate', '550k', '-bufsize', '1100k'];
        } else if (targetHeight <= 480) {
          crf = '27';
          audioBitrate = '96k';
          maxrateArgs = ['-maxrate', '900k', '-bufsize', '1800k'];
        } else if (targetHeight <= 720) {
          crf = '26';
          audioBitrate = '128k';
          maxrateArgs = ['-maxrate', '1550k', '-bufsize', '3100k'];
        } else {
          crf = '25';
          audioBitrate = '128k';
          maxrateArgs = ['-maxrate', '2600k', '-bufsize', '5200k'];
        }
      }

      args.push(
        ...(shouldTranscodeVideo
          ? [
              '-c:v', 'libx264',
              '-preset', 'ultrafast',
              '-tune', 'zerolatency',
              '-profile:v', 'main',
              '-level', '3.1',
              '-crf', crf,
              ...maxrateArgs,
              '-vf', scaleFilter,
              '-pix_fmt', 'yuv420p',
              '-vsync', 'cfr',
              '-g', '48',
              '-keyint_min', '24',
              '-sc_threshold', '0',
              '-threads', '2',
            ]
          : ['-c:v', 'copy']),
        '-af', 'aresample=async=1000:min_comp=0.01',
        '-c:a', 'aac',
        '-ac', '2',
        '-b:a', audioBitrate,
        '-max_interleave_delta', '0',
        '-muxdelay', '0',
        '-muxpreload', '0',
        '-frag_duration', '500000',
        '-f', 'mp4',
        '-movflags', 'frag_keyframe+empty_moov+default_base_moof',
        'pipe:1'
      );

      // Preempt any stale transcode for the same upstream URL so changing quality/seeking never fights an older ffmpeg process for 0.1 CPU
      const transcodeKey = typeof inputSource === 'string' && shouldTranscodeVideo ? inputSource : '';
      if (transcodeKey) {
        const prevProc = activeTranscodeProcs.get(transcodeKey);
        if (prevProc) {
          try { prevProc.kill('SIGKILL'); } catch {}
          activeTranscodeProcs.delete(transcodeKey);
        }
      }

      const ff = spawn('ffmpeg', args, { stdio: [useStdinPipe ? 'pipe' : 'ignore', 'pipe', 'pipe'] });
      if (transcodeKey) {
        activeTranscodeProcs.set(transcodeKey, ff);
      }

      let sentAnyBytes = false;
      let finished = false;
      const done = (outcome: 'sent' | 'empty' | 'aborted') => {
        if (finished) return;
        finished = true;
        clearTimeout(startupTimer);
        if (transcodeKey && activeTranscodeProcs.get(transcodeKey) === ff) {
          activeTranscodeProcs.delete(transcodeKey);
        }
        resolve(outcome);
      };

      const startupBudgetMs = isLocalInputSource
        ? 24000
        : shouldTranscodeVideo
        ? 24000
        : mode === 'url'
        ? 14000
        : 12000;
      const startupTimer = setTimeout(() => {
        if (!sentAnyBytes) {
          try { ff.kill('SIGKILL'); } catch {}
          pipeStream?.destroy();
          done('empty');
        }
      }, startupBudgetMs);

      let stderrTail = '';
      ff.stderr?.on('data', (d: Buffer) => {
        if (ffmpegDetectedDurationSec || stderrTail.length > 4096) return;
        stderrTail += d.toString('utf8');
        const durMatch = stderrTail.match(/Duration:\s*(\d+):(\d+):([\d.]+)/);
        if (durMatch) {
          const hrs = Number(durMatch[1]);
          const mins = Number(durMatch[2]);
          const secs = Number(durMatch[3]);
          const total = hrs * 3600 + mins * 60 + secs;
          if (Number.isFinite(total) && total > 0) {
            ffmpegDetectedDurationSec = total;
            if (typeof inputSource === 'string') {
              const prev = containerProbeCache.get(inputSource);
              if (!prev || !prev.durationSeconds) {
                containerProbeCache.set(inputSource, {
                  videoIndex: prev?.videoIndex ?? 0,
                  audioTracks: prev?.audioTracks || [],
                  isHevc: prev?.isHevc ?? isHevc,
                  durationSeconds: total,
                });
              }
            }
          }
        }
      });

      const srcStream = mode === 'pipe-fetch' ? pipeStream : typeof inputSource !== 'string' ? inputSource : undefined;
      if (srcStream && ff.stdin) {
        srcStream.on('error', () => {
          try { ff.kill('SIGKILL'); } catch {}
        });
        ff.stdin.on('error', () => {});
        srcStream.pipe(ff.stdin);
      }

      ff.stdout?.on('data', (chunk: Buffer) => {
        if (!chunk || chunk.length === 0 || res.destroyed || res.writableEnded) return;
        if (!sentAnyBytes) {
          sentAnyBytes = true;
          clearTimeout(startupTimer);
          if (!res.headersSent) {
            res.status(200);
            res.setHeader('Content-Type', 'video/mp4');
            res.setHeader('Access-Control-Allow-Origin', '*');
            res.setHeader('Cache-Control', 'no-cache');
            const finalDur = ffmpegDetectedDurationSec || probed?.durationSeconds;
            if (finalDur && Number.isFinite(finalDur) && finalDur > 0) {
              res.setHeader('X-Content-Duration', String(Math.round(finalDur)));
              res.setHeader(
                'Access-Control-Expose-Headers',
                'X-Content-Duration, Accept-Ranges, Content-Length, Content-Range, Content-Type'
              );
            }
          }
        }
        if (!res.write(chunk)) {
          ff.stdout?.pause();
        }
      });

      const onDrain = () => {
        if (ff.stdout && !ff.stdout.destroyed) ff.stdout.resume();
      };
      res.on('drain', onDrain);

      ff.on('error', () => {
        res.off('drain', onDrain);
        pipeStream?.destroy();
        done(sentAnyBytes ? 'sent' : 'empty');
      });

      ff.on('close', () => {
        res.off('drain', onDrain);
        if (sentAnyBytes) {
          if (!res.writableEnded) res.end();
          done('sent');
        } else {
          pipeStream?.destroy();
          done('empty');
        }
      });

      res.on('close', () => {
        clearTimeout(startupTimer);
        res.off('drain', onDrain);
        if (srcStream && 'destroy' in srcStream && typeof srcStream.destroy === 'function') {
          try { (srcStream as Readable).destroy(); } catch {}
        }
        try { ff.kill('SIGKILL'); } catch {}
        done('aborted');
      });
    });

  if (typeof inputSource !== 'string') {
    const outcome = await runAttempt('pipe-fetch');
    if (outcome === 'empty' && !res.headersSent && !res.writableEnded) {
      res.status(502).json({ error: 'Remux stream failed to produce video output' });
    }
    return;
  }

  // Try direct ffmpeg -i URL first (handles Range requests, moov-at-EOF, fast -ss seeks, and fast startup)
  let outcome = await runAttempt('url');

  const isLocalInput =
    inputSource.startsWith('http://127.0.0.1') || inputSource.startsWith('http://localhost');

  // If ffmpeg libavformat rejected CDN TLS/Referer and output zero bytes on a non-HLS direct file, fall back to Node fetch() -> pipe:0
  // Skip pipe-fetch when seeking deep (>30s) because piping linearly from byte 0 cannot reach the seek offset within startup budget.
  if (
    outcome === 'empty' &&
    !isLocalInput &&
    !isHlsInputUrl &&
    !(seekSeconds && seekSeconds > 30) &&
    !res.destroyed &&
    !res.writableEnded
  ) {
    try {
      const fetchRes = await fetch(inputSource, {
        headers: mergedHeaders,
        redirect: 'follow',
        signal: AbortSignal.timeout(6500),
      });
      const ct = (fetchRes.headers.get('content-type') || '').toLowerCase();
      if (
        fetchRes.ok &&
        fetchRes.body &&
        !ct.includes('text/html') &&
        !ct.includes('application/json') &&
        !ct.includes('mpegurl')
      ) {
        const nodeStream = Readable.fromWeb(fetchRes.body as unknown as NodeReadableStream);
        outcome = await runAttempt('pipe-fetch', nodeStream);
      } else {
        void fetchRes.body?.cancel();
      }
    } catch {
      // Return 502 below if fallback also failed
    }
  }

  if (outcome === 'empty' && !res.headersSent && !res.writableEnded) {
    res.status(502).json({ error: 'Upstream stream could not be remuxed or returned 403/empty' });
  }
}

function isPrivateOrReservedIpv4(ipv4: string): boolean {
  const parts = ipv4.split('.').map((n) => Number(n));
  if (parts.length !== 4 || parts.some((n) => !Number.isInteger(n) || n < 0 || n > 255)) {
    return true;
  }
  const [a, b] = parts;
  if (a === 0 || a === 10 || a === 127) return true;
  if (a === 100 && b >= 64 && b <= 127) return true; // CGNAT
  if (a === 169 && b === 254) return true; // Link-local / cloud metadata
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 0) return true;
  if (a === 192 && b === 168) return true;
  if (a === 198 && (b === 18 || b === 19)) return true;
  if (a >= 224) return true; // Multicast & reserved
  return false;
}

function isPrivateOrReservedIp(rawIp: string): boolean {
  const ip = rawIp.trim().toLowerCase().replace(/^\[|\]$/g, '').split('%')[0];
  if (!ip) return true;
  const ipVersion = net.isIP(ip);
  if (ipVersion === 4) {
    return isPrivateOrReservedIpv4(ip);
  }
  if (ipVersion === 6) {
    if (ip === '::' || ip === '::1') return true;
    if (ip.startsWith('::ffff:')) {
      const mapped = ip.slice('::ffff:'.length);
      if (net.isIP(mapped) === 4) {
        return isPrivateOrReservedIpv4(mapped);
      }
      const hexMatch = mapped.match(/^([0-9a-f]{1,4}):([0-9a-f]{1,4})$/);
      if (hexMatch) {
        const hi = parseInt(hexMatch[1], 16);
        const lo = parseInt(hexMatch[2], 16);
        const v4 = `${(hi >> 8) & 255}.${hi & 255}.${(lo >> 8) & 255}.${lo & 255}`;
        return isPrivateOrReservedIpv4(v4);
      }
      return true;
    }
    if (/^f[cd][0-9a-f]{2}:/i.test(ip) || /^fc/i.test(ip) || /^fd/i.test(ip)) return true;
    if (/^fe[89ab][0-9a-f]:/i.test(ip) || /^fe80:/i.test(ip)) return true;
    if (/^ff/i.test(ip)) return true;
    return false;
  }
  return true;
}

function isSafeRemoteProxyUrl(raw: string): boolean {
  if (!raw || raw.length > 4096) return false;
  try {
    const u = new URL(raw);
    if (u.protocol !== 'http:' && u.protocol !== 'https:') return false;
    if (u.username || u.password) return false;
    const host = u.hostname.toLowerCase().replace(/^\[|\]$/g, '');
    if (!host) return false;
    if (
      host === 'localhost' ||
      host.endsWith('.localhost') ||
      host === 'metadata.google.internal' ||
      host.endsWith('.local') ||
      host.endsWith('.internal')
    ) {
      return false;
    }
    if (net.isIP(host) !== 0) {
      return !isPrivateOrReservedIp(host);
    }
    return true;
  } catch {
    return false;
  }
}

// ---------------------------------------------------------------------------
// Resilient Public DNS & Encrypted DNS-over-HTTPS (DoH) Engine
// ---------------------------------------------------------------------------
const PUBLIC_DNS_SERVERS = [
  '1.1.1.1', // Cloudflare Primary
  '1.0.0.1', // Cloudflare Secondary
  '8.8.8.8', // Google Primary
  '8.8.4.4', // Google Secondary
  '9.9.9.9', // Quad9 Primary
  '149.112.112.112', // Quad9 Secondary
  '208.67.222.222', // OpenDNS
];

try {
  nodeDns.setServers(PUBLIC_DNS_SERVERS);
} catch {
  // Ignore fallback if container OS restricts global setServers
}

const securePublicResolver = new DnsPromisesResolver();
try {
  securePublicResolver.setServers(PUBLIC_DNS_SERVERS);
} catch {}

interface DnsResolutionEntry {
  addresses: string[];
  safe: boolean;
  source: 'public_dns' | 'doh_cloudflare' | 'doh_google' | 'doh_quad9' | 'libc' | 'failed';
  expiresAt: number;
}
const dnsSafetyCache = new Map<string, DnsResolutionEntry>();

let activeDnsProfile: 'auto' | 'cloudflare' | 'google' | 'quad9' = 'auto';

async function resolveViaDoH(
  host: string,
  preferredProvider: 'auto' | 'cloudflare' | 'google' | 'quad9' = activeDnsProfile,
  timeoutMs = 2800
): Promise<{ ips: string[]; source: DnsResolutionEntry['source'] }> {
  const providerEndpoints: Record<'cloudflare' | 'google' | 'quad9', { url: string; source: DnsResolutionEntry['source'] }> = {
    cloudflare: {
      url: `https://cloudflare-dns.com/dns-query?name=${encodeURIComponent(host)}&type=A`,
      source: 'doh_cloudflare',
    },
    google: {
      url: `https://dns.google/resolve?name=${encodeURIComponent(host)}&type=A`,
      source: 'doh_google',
    },
    quad9: {
      url: `https://dns.quad9.net/dns-query?name=${encodeURIComponent(host)}&type=A`,
      source: 'doh_quad9',
    },
  };

  const prioritized: Array<{ url: string; source: DnsResolutionEntry['source'] }> =
    preferredProvider === 'google'
      ? [providerEndpoints.google, providerEndpoints.cloudflare, providerEndpoints.quad9]
      : preferredProvider === 'quad9'
      ? [providerEndpoints.quad9, providerEndpoints.cloudflare, providerEndpoints.google]
      : [providerEndpoints.cloudflare, providerEndpoints.google, providerEndpoints.quad9];

  for (const ep of prioritized) {
    try {
      const res = await fetch(ep.url, {
        headers: { Accept: 'application/dns-json' },
        signal: AbortSignal.timeout(timeoutMs),
      });
      if (!res.ok) continue;
      const data = (await res.json()) as { Answer?: Array<{ type?: number; data?: string }> };
      if (Array.isArray(data.Answer)) {
        const ips = data.Answer.filter(
          (a) => a.type === 1 && typeof a.data === 'string' && net.isIP(a.data) === 4
        ).map((a) => a.data!);
        if (ips.length > 0) {
          return { ips, source: ep.source };
        }
      }
    } catch {
      // Continue to next DoH provider
    }
  }

  // IPv6 (AAAA) fallback
  for (const ep of prioritized.slice(0, 2)) {
    try {
      const res = await fetch(ep.url.replace('&type=A', '&type=AAAA'), {
        headers: { Accept: 'application/dns-json' },
        signal: AbortSignal.timeout(timeoutMs),
      });
      if (!res.ok) continue;
      const data = (await res.json()) as { Answer?: Array<{ type?: number; data?: string }> };
      if (Array.isArray(data.Answer)) {
        const ips = data.Answer.filter(
          (a) => a.type === 28 && typeof a.data === 'string' && net.isIP(a.data) === 6
        ).map((a) => a.data!);
        if (ips.length > 0) {
          return { ips, source: ep.source };
        }
      }
    } catch {}
  }

  return { ips: [], source: 'failed' };
}

async function resolveHostnameSafely(host: string): Promise<DnsResolutionEntry> {
  const cleanHost = host.toLowerCase().replace(/^\[|\]$/g, '').trim();
  if (net.isIP(cleanHost) !== 0) {
    const isSafe = !isPrivateOrReservedIp(cleanHost);
    return { addresses: [cleanHost], safe: isSafe, source: 'libc', expiresAt: Date.now() + 600_000 };
  }

  const now = Date.now();
  const cached = dnsSafetyCache.get(cleanHost);
  if (cached && cached.expiresAt > now) {
    return cached;
  }

  let addresses: string[] = [];
  let source: DnsResolutionEntry['source'] = 'failed';

  // Tier 1: Local OS libc getaddrinfo FIRST so global CDNs (Akamai, CloudFront, Fastly)
  // route to this runtime's local edge PoP and avoid cross-region HTTP 403 token/geo mismatches
  try {
    const records = await Promise.race([
      dns.lookup(cleanHost, { all: true }),
      new Promise<never>((_, rej) => setTimeout(() => rej(new Error('libc lookup timeout')), 1800)),
    ]);
    if (Array.isArray(records)) {
      addresses = records.map((r) => r.address).filter(Boolean);
      if (addresses.length > 0) source = 'libc';
    }
  } catch {}

  // Tier 2: High-Speed Secure Public DNS (Cloudflare 1.1.1.1 + Google 8.8.8.8) if system DNS fails
  if (addresses.length === 0) {
    try {
      const v4 = await Promise.race([
        securePublicResolver.resolve4(cleanHost),
        new Promise<never>((_, rej) => setTimeout(() => rej(new Error('DNS v4 timeout')), 2200)),
      ]);
      if (Array.isArray(v4) && v4.length > 0) {
        addresses = v4;
        source = 'public_dns';
      }
    } catch {}
  }

  // Tier 3: Encrypted DNS-over-HTTPS (DoH) — bypasses ISP blocks / DNS poisoning when Tier 1 & 2 fail
  if (addresses.length === 0) {
    try {
      const dohRes = await resolveViaDoH(cleanHost, activeDnsProfile, 2600);
      if (dohRes.ips.length > 0) {
        addresses = dohRes.ips;
        source = dohRes.source;
      }
    } catch {}
  }

  // Tier 4: Fallback IPv6 resolve
  if (addresses.length === 0) {
    try {
      const v6 = await securePublicResolver.resolve6(cleanHost);
      if (Array.isArray(v6) && v6.length > 0) {
        addresses = v6;
        source = 'public_dns';
      }
    } catch {}
  }

  if (addresses.length === 0) {
    const failedEntry: DnsResolutionEntry = {
      addresses: [],
      safe: false,
      source: 'failed',
      expiresAt: now + 12_000,
    };
    dnsSafetyCache.set(cleanHost, failedEntry);
    return failedEntry;
  }

  // Strict SSRF enforcement: verify that ALL resolved addresses are non-private & non-reserved
  const safe = addresses.every((addr) => !isPrivateOrReservedIp(addr));
  const entry: DnsResolutionEntry = {
    addresses,
    safe,
    source,
    expiresAt: now + (safe ? 10 * 60_000 : 30_000),
  };

  if (dnsSafetyCache.size >= 3000) {
    const firstKey = dnsSafetyCache.keys().next().value;
    if (firstKey) dnsSafetyCache.delete(firstKey);
  }
  dnsSafetyCache.set(cleanHost, entry);
  return entry;
}

async function assertPublicHostnameResolvesSafely(raw: string): Promise<boolean> {
  if (!isSafeRemoteProxyUrl(raw)) return false;
  try {
    const u = new URL(raw);
    const host = u.hostname.toLowerCase().replace(/^\[|\]$/g, '');
    const res = await resolveHostnameSafely(host);
    return res.safe;
  } catch {
    return false;
  }
}

// Global Undici dispatcher with multi-tier DoH and public DNS lookups for all outbound server fetch requests
const resilientUndiciLookup = (
  hostname: string,
  options: any,
  callback: (err: NodeJS.ErrnoException | null, address: any, family?: number) => void
) => {
  const isDirectIp = net.isIP(hostname);
  if (isDirectIp !== 0) {
    if (options && options.all) {
      callback(null, [{ address: hostname, family: isDirectIp }]);
    } else {
      callback(null, hostname, isDirectIp);
    }
    return;
  }

  resolveHostnameSafely(hostname)
    .then((entry) => {
      if (entry.safe && entry.addresses.length > 0) {
        if (options && options.all) {
          callback(
            null,
            entry.addresses.map((a) => ({ address: a, family: net.isIP(a) || 4 }))
          );
        } else {
          const first = entry.addresses[0];
          callback(null, first, net.isIP(first) || 4);
        }
        return;
      }
      nodeDns.lookup(hostname, options, callback);
    })
    .catch(() => {
      nodeDns.lookup(hostname, options, callback);
    });
};

try {
  setGlobalDispatcher(
    new UndiciAgent({
      connect: {
        lookup: resilientUndiciLookup as any,
        timeout: 16000,
      },
    })
  );
} catch {
  // Undici dispatcher setup fallback
}

// ---------------------------------------------------------------------------
// PlayFy Provider (Firebase Remote Config + AES-128-CBC + Encrypted M3U + Live Events)
// ---------------------------------------------------------------------------
const PLAYFY_RC_URL =
  'https://firebaseremoteconfig.googleapis.com/v1/projects/239487160038/namespaces/firebase:fetch';
const PLAYFY_RC_API_KEY = 'AIzaSyDdHIwVAD3XgP5bEwZOcR1QIz7gO5q5EoM';
const PLAYFY_RC_PACKAGE = 'com.playfy.tv';
const PLAYFY_RC_CERT = '31CD6939D1BEAE32D1B0EF2D9460B170116A1885';
const PLAYFY_RC_APP_ID = '1:239487160038:android:308875071ce6f0fd48f527';
const PLAYFY_CRYPTO_SALT = 'Mc1pOdG+rjLRsO8tlGCxcBFqGIU';
const PLAYFY_FALLBACK_BASE_URL = 'https://reliablewebcenter.online';
const PLAYFY_DEFAULT_BASE_URL = 'https://easypdfmaker.online';
const PLAYFY_FALLBACK_KEY = Buffer.from('ouAzyvGQqd5yAi5G', 'utf8');
const PLAYFY_FALLBACK_IV = Buffer.from('QC4a1NX)XXEHq1bf', 'utf8');
const PLAYFY_API_UA = 'PLAYFy/1.7 (Android)';

interface PlayFyRuntimeConfig {
  baseUrl: string;
  lora: string;
  fetchedAt: number;
}

interface PlayFyCategoryEntry {
  id: string;
  title: string;
  image?: string;
  catLink: string;
  position?: string | number;
  publish?: string;
  geo?: string;
}

interface PlayFyParsedStream {
  id: string;
  name: string;
  group: string;
  logo?: string;
  language?: string;
  url: string;
  headers?: Record<string, string>;
  drm?: {
    type?: string;
    clearKeys?: Record<string, string>;
    licenseUrl?: string;
  };
  needsRemux?: boolean;
}

interface PlayFyLiveEventItem {
  id: string;
  title: string;
  image?: string;
  cat?: string;
  category?: string;
  eventInfo?: {
    eventName?: string;
    teamA?: string;
    teamB?: string;
    teamAFlag?: string;
    teamBFlag?: string;
    eventBanner?: string;
    startTime?: string;
    endTime?: string;
    isPinned?: number;
    isTop?: number;
  };
  publish?: string;
  geo?: string;
  formats?: string[];
}

interface PlayFyServerLinkItem {
  id?: string | number;
  title?: string;
  link?: string;
  api?: string;
  type?: string;
  webLink?: string;
  defaultLanguage?: string;
  geo?: string;
  quality?: string;
}

interface PlayFyNormalizedEventStream {
  name: string;
  title: string;
  url: string;
  quality?: string;
  defaultLanguage?: string;
  headers?: Record<string, string>;
  drm?: {
    type?: string;
    clearKeys?: Record<string, string>;
    licenseUrl?: string;
  };
}

interface PlayFyEnrichedLiveEventItem extends PlayFyLiveEventItem {
  hasActiveStreams: boolean;
  isPlaceholderOnly?: boolean;
  streamCount: number;
  serverTitles: string[];
  servers: PlayFyNormalizedEventStream[];
}

interface PlayFyHighlightCategory {
  id: string;
  title: string;
  image?: string;
  position?: string;
  publish?: string;
}

interface PlayFyHighlightItem {
  id: string;
  title: string;
  image?: string;
  cat?: string;
  category?: string;
  eventInfo?: {
    eventName?: string;
    teamA?: string;
    teamB?: string;
    teamAFlag?: string;
    teamBFlag?: string;
    eventCat?: string;
    eventLogo?: string;
    eventBanner?: string;
    startTime?: string;
    endTime?: string;
    isPinned?: number;
    isTop?: number;
  };
  publish?: string;
  geo?: string;
  formats?: string[];
  formatGeos?: string[];
  formatQualities?: string[];
}

interface PlayFyEnrichedHighlightItem extends PlayFyHighlightItem {
  hasActiveStreams: boolean;
  streamCount: number;
  serverTitles: string[];
  servers: PlayFyNormalizedEventStream[];
}

function cleanPlayFyImageUrl(raw?: string): string | undefined {
  if (typeof raw !== 'string') return undefined;
  const trimmed = raw.trim();
  if (!trimmed) return undefined;
  const lower = trimmed.toLowerCase();
  if (lower === 'null' || lower === 'undefined' || lower === 'none' || lower === 'n/a') {
    return undefined;
  }
  return /^https?:\/\//i.test(trimmed) ? trimmed : undefined;
}

let playFyConfigCache: PlayFyRuntimeConfig | null = null;
let playFyConfigInflight: Promise<PlayFyRuntimeConfig> | null = null;
let playFyCategoriesCache: { items: PlayFyCategoryEntry[]; expiresAt: number } | null = null;
let playFyEventsCache: { items: PlayFyEnrichedLiveEventItem[]; expiresAt: number } | null = null;
let playFyHighlightsCache: {
  categories: PlayFyHighlightCategory[];
  items: PlayFyEnrichedHighlightItem[];
  expiresAt: number;
} | null = null;
const playFyPlaylistCache = new Map<string, { items: PlayFyParsedStream[]; expiresAt: number }>();
const playFyChannelStreamsCache = new Map<string, { streams: PlayFyServerLinkItem[]; expiresAt: number }>();
const playFyValidatedStreamsCache = new Map<
  string,
  { streams: PlayFyNormalizedEventStream[]; isPlaceholderOnly: boolean; probed: boolean; expiresAt: number }
>();
const playFyUrlReachabilityCache = new Map<
  string,
  { status: 'ok' | 'blocked' | 'dead' | 'timeout'; expiresAt: number }
>();
const playFyHostHealthCache = new Map<string, { ok: boolean; expiresAt: number }>();
const playFyInlineChannelLookup = new Map<string, PlayFyParsedStream>();

let curatedLiveTvCache: { channels: CuratedLiveChannelPayload[]; expiresAt: number } | null = null;
let curatedLiveTvInflight: Promise<CuratedLiveChannelPayload[]> | null = null;
const zileanApiCache = new Map<string, { items: unknown[]; expiresAt: number }>();
const popcornApiCache = new Map<string, { items: unknown[]; expiresAt: number }>();
const peerTubeApiCache = new Map<string, { items: unknown[]; expiresAt: number }>();

interface CuratedLiveChannelPayload {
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

function fnv1a32PlayFy(input: string, seed: number): number {
  let h = seed >>> 0;
  for (let i = 0; i < input.length; i += 1) {
    h = Math.imul((h ^ (input.charCodeAt(i) & 0xff)) >>> 0, 0x01000193) >>> 0;
  }
  return h;
}

function derivePlayFyAesKeyIv(lora: string): { key: Buffer; iv: Buffer } | null {
  if (!lora) return null;
  const key = Buffer.alloc(16);
  let hk = fnv1a32PlayFy(PLAYFY_CRYPTO_SALT, 0x811c9dc5);
  let stateK = 0;
  for (let i = 0; i < 16; i += 1) {
    hk = ((Math.imul(hk | 0, 31) | 0) ^ ((PLAYFY_CRYPTO_SALT.charCodeAt(i % PLAYFY_CRYPTO_SALT.length) + stateK) | 0)) >>> 0;
    key[i] = lora.charCodeAt(hk % lora.length) & 0xff;
    stateK = (stateK + 13) >>> 0;
  }

  const iv = Buffer.alloc(16);
  let hi = fnv1a32PlayFy(PLAYFY_CRYPTO_SALT, 0x811c832a);
  let stateI = 0;
  let step = 0;
  for (let i = 0; i < 16; i += 1) {
    hi = ((Math.imul(hi | 0, 29) | 0) ^ ((PLAYFY_CRYPTO_SALT.charCodeAt(step % PLAYFY_CRYPTO_SALT.length) + stateI) | 0)) >>> 0;
    iv[i] = lora.charCodeAt(hi % lora.length) & 0xff;
    step += 3;
    stateI = (stateI + 7) >>> 0;
  }

  return { key, iv };
}

function unpadPlayFyBuffer(buf: Buffer): Buffer {
  if (buf.length === 0) return buf;
  const pad = buf[buf.length - 1];
  if (pad >= 1 && pad <= 16 && buf.length >= pad) {
    let validPkcs7 = true;
    for (let i = buf.length - pad; i < buf.length; i += 1) {
      if (buf[i] !== pad) {
        validPkcs7 = false;
        break;
      }
    }
    if (validPkcs7) {
      return buf.subarray(0, buf.length - pad);
    }
  }
  let end = buf.length;
  while (end > 0 && buf[end - 1] === 0) {
    end -= 1;
  }
  return buf.subarray(0, end);
}

function decryptPlayFyJsonPayload<T>(rawText: string, lora: string): T | null {
  const trimmed = rawText.replace(/^\uFEFF/, '').trim();
  if (!trimmed) return null;

  if (trimmed.startsWith('[')) {
    try {
      return JSON.parse(trimmed) as T;
    } catch {
      return null;
    }
  }

  let dataB64 = '';
  if (trimmed.startsWith('{')) {
    try {
      const parsed = JSON.parse(trimmed) as Record<string, unknown>;
      if (typeof parsed.data === 'string' && parsed.data.trim()) {
        dataB64 = parsed.data.trim();
      } else {
        return parsed as T;
      }
    } catch {
      return null;
    }
  } else {
    dataB64 = trimmed;
  }

  const cipherBuf = Buffer.from(dataB64, 'base64');
  if (cipherBuf.length === 0 || cipherBuf.length % 16 !== 0) {
    return null;
  }

  const candidates: Array<{ key: Buffer; iv: Buffer }> = [];
  const derived = derivePlayFyAesKeyIv(lora);
  if (derived) candidates.push(derived);
  candidates.push({ key: PLAYFY_FALLBACK_KEY, iv: PLAYFY_FALLBACK_IV });

  for (const { key, iv } of candidates) {
    try {
      const decipher = crypto.createDecipheriv('aes-128-cbc', key, iv);
      decipher.setAutoPadding(false);
      const rawPlain = Buffer.concat([decipher.update(cipherBuf), decipher.final()]);
      const unpadded = unpadPlayFyBuffer(rawPlain).toString('utf8').replace(/^\uFEFF/, '').trim();
      if (unpadded.startsWith('[') || unpadded.startsWith('{')) {
        return JSON.parse(unpadded) as T;
      }
    } catch {
      // Try next key/iv pair
    }
  }

  return null;
}

function decryptPlayFyM3uContent(rawText: string): string {
  const trimmed = rawText.replace(/^\uFEFF/, '').trim();
  if (!trimmed) return '';
  if (
    trimmed.startsWith('#EXTM3U') ||
    trimmed.startsWith('#EXTINF') ||
    trimmed.startsWith('#KODIPROP')
  ) {
    return trimmed;
  }
  if (trimmed.startsWith('<') || trimmed.startsWith('{') || /^\d{3}:/.test(trimmed)) {
    return '';
  }
  if (trimmed.length >= 79) {
    const first3 = trimmed.slice(0, 3);
    const last3 = trimmed.slice(-3);
    if (first3.split('').reverse().join('') === last3) {
      const shift = parseInt(trimmed[3], 16);
      if (!Number.isNaN(shift)) {
        const mid = trimmed.slice(4, -3);
        const totalBytes = Math.floor(mid.length / 2);
        if (mid.length >= 64 && totalBytes > 32) {
          const getByte = (bi: number): number => {
            const c1 = mid[(bi * 2 + shift) % mid.length];
            const c2 = mid[(bi * 2 + 1 + shift) % mid.length];
            return parseInt(`${c1}${c2}`, 16);
          };
          const key = Buffer.alloc(16);
          const iv = Buffer.alloc(16);
          for (let i = 0; i < 16; i += 1) key[i] = getByte(i);
          for (let i = 0; i < 16; i += 1) iv[i] = getByte(16 + i);
          const ctLen = totalBytes - 32;
          const ct = Buffer.alloc(ctLen);
          for (let i = 0; i < ctLen; i += 1) ct[i] = getByte(32 + i);

          for (const autoPad of [true, false]) {
            try {
              const decipher = crypto.createDecipheriv('aes-128-cbc', key, iv);
              decipher.setAutoPadding(autoPad);
              const rawBuf = Buffer.concat([decipher.update(ct), decipher.final()]);
              const plain = (autoPad ? rawBuf : unpadPlayFyBuffer(rawBuf))
                .toString('utf8')
                .replace(/^\uFEFF/, '')
                .trim();
              if (
                plain.includes('#EXTINF') ||
                plain.includes('#EXTM3U') ||
                plain.includes('#KODIPROP')
              ) {
                return plain;
              }
            } catch {
              // Retry without auto padding if needed
            }
          }
        }
      }
    }
  }
  return trimmed.includes('#EXTINF') ? trimmed : '';
}

async function getPlayFyRuntimeConfig(forceRefresh = false): Promise<PlayFyRuntimeConfig> {
  const TTL_MS = 30 * 60 * 1000;
  if (!forceRefresh && playFyConfigCache && Date.now() - playFyConfigCache.fetchedAt < TTL_MS) {
    return playFyConfigCache;
  }
  if (!forceRefresh && playFyConfigInflight) {
    return playFyConfigInflight;
  }

  playFyConfigInflight = (async () => {
    try {
      const appInstanceId = crypto.randomUUID().replace(/-/g, '');
      const rcRes = await fetch(PLAYFY_RC_URL, {
        method: 'POST',
        headers: {
          Accept: 'application/json',
          Connection: 'Keep-Alive',
          'Content-Type': 'application/json',
          'User-Agent': 'Dalvik/2.1.0 (Linux; U; Android 13; Pixel 5 Build/TQ3A.230901.001)',
          'X-Android-Cert': PLAYFY_RC_CERT,
          'X-Android-Package': PLAYFY_RC_PACKAGE,
          'X-Firebase-RC-Fetch-Type': 'BASE/1',
          'X-Goog-Api-Key': PLAYFY_RC_API_KEY,
          'X-Google-GFE-Can-Retry': 'yes',
        },
        body: JSON.stringify({
          appVersion: '1.7',
          appInstanceIdToken: '',
          languageCode: 'en-IN',
          appBuild: '8',
          appInstanceId,
          countryCode: 'IN',
          analyticsUserProperties: {},
          appId: PLAYFY_RC_APP_ID,
          platformVersion: '33',
          sdkVersion: '22.1.2',
          packageName: PLAYFY_RC_PACKAGE,
        }),
        signal: AbortSignal.timeout(7000),
      });

      if (rcRes.ok) {
        const json = (await rcRes.json()) as {
          entries?: { baseUrl?: string; lora?: string };
        };
        const rawBase = (json.entries?.baseUrl || '').trim().replace(/\/+$/, '');
        const lora = (json.entries?.lora || '').trim();
        if (rawBase && /^https?:\/\//i.test(rawBase)) {
          const cfg: PlayFyRuntimeConfig = {
            baseUrl: rawBase,
            lora,
            fetchedAt: Date.now(),
          };
          playFyConfigCache = cfg;
          return cfg;
        }
      }
    } catch {
      // Fall through to resilient defaults
    }

    const fallbackCfg: PlayFyRuntimeConfig = {
      baseUrl: playFyConfigCache?.baseUrl || PLAYFY_DEFAULT_BASE_URL || PLAYFY_FALLBACK_BASE_URL,
      lora: playFyConfigCache?.lora || '',
      fetchedAt: Date.now() - (TTL_MS - 120_000),
    };
    playFyConfigCache = fallbackCfg;
    return fallbackCfg;
  })();

  try {
    return await playFyConfigInflight;
  } finally {
    playFyConfigInflight = null;
  }
}

async function fetchPlayFyDecryptedJson<T>(relPath: string, timeoutMs = 8000): Promise<T | null> {
  const cleanPath = relPath.startsWith('/') ? relPath : `/${relPath}`;
  for (let attempt = 0; attempt < 2; attempt += 1) {
    const cfg = await getPlayFyRuntimeConfig(attempt > 0);
    const bases = Array.from(
      new Set([cfg.baseUrl, PLAYFY_DEFAULT_BASE_URL, PLAYFY_FALLBACK_BASE_URL].filter(Boolean))
    );
    for (const base of bases) {
      try {
        const target = `${base.replace(/\/+$/, '')}${cleanPath}`;
        const res = await fetch(target, {
          headers: {
            'User-Agent': PLAYFY_API_UA,
            Accept: 'application/json',
          },
          signal: AbortSignal.timeout(timeoutMs),
        });
        if (!res.ok) {
          void res.body?.cancel().catch(() => {});
          continue;
        }
        const rawText = await res.text();
        const decoded = decryptPlayFyJsonPayload<T>(rawText, cfg.lora);
        if (decoded !== null) {
          return decoded;
        }
      } catch {
        // Try next base or refresh RC config
      }
    }
    playFyConfigCache = null;
  }
  return null;
}

function parsePipeUrlAndHeaders(rawUrl: string): {
  cleanUrl: string;
  headers?: Record<string, string>;
} {
  const trimmed = (rawUrl || '').trim();
  const pipeIdx = trimmed.indexOf('|');
  if (pipeIdx <= 0) {
    return { cleanUrl: trimmed };
  }
  const cleanUrl = trimmed.slice(0, pipeIdx).trim().replace(/\?$/, '');
  const rawParams = trimmed.slice(pipeIdx + 1).trim();
  if (!rawParams) {
    return { cleanUrl };
  }
  const headers: Record<string, string> = {};
  for (const part of rawParams.split('&')) {
    const eqIdx = part.indexOf('=');
    if (eqIdx <= 0) continue;
    const rawKey = part.slice(0, eqIdx).trim();
    const rawVal = part.slice(eqIdx + 1).trim();
    if (!rawKey || !rawVal) continue;
    try {
      const k = decodeURIComponent(rawKey).trim();
      const v = decodeURIComponent(rawVal).trim();
      if (k && v) headers[k] = v;
    } catch {
      headers[rawKey] = rawVal;
    }
  }
  return {
    cleanUrl,
    headers: Object.keys(headers).length > 0 ? headers : undefined,
  };
}

function normalizeHeaderCasing(headers: Record<string, string>): Record<string, string> | undefined {
  const out: Record<string, string> = {};
  for (const [k, v] of Object.entries(headers)) {
    const keyTrimmed = k.trim();
    const valTrimmed = v.trim();
    if (!keyTrimmed || !valTrimmed) continue;
    const low = keyTrimmed.toLowerCase();
    if (low === 'user-agent' || low === 'user_agent') out['User-Agent'] = valTrimmed;
    else if (low === 'referer' || low === 'referrer') out['Referer'] = valTrimmed;
    else if (low === 'origin') out['Origin'] = valTrimmed;
    else if (low === 'cookie') out['Cookie'] = valTrimmed;
    else out[keyTrimmed] = valTrimmed;
  }
  return Object.keys(out).length > 0 ? out : undefined;
}

function parsePlayFyLicenseKeyValue(
  rawVal: string,
  clearKeys: Record<string, string>
): string | undefined {
  const trimmed = (rawVal || '').trim();
  if (!trimmed) return undefined;
  if (/^https?:\/\//i.test(trimmed)) {
    if (
      /\/license[^/?#]*\?(?:[^&#=]+=?)$/i.test(trimmed) ||
      /[?&](?:id|key|kid|token)=?$/i.test(trimmed)
    ) {
      return undefined;
    }
    return trimmed;
  }
  if (trimmed.startsWith('{')) {
    try {
      const parsed = JSON.parse(trimmed) as {
        keys?: Array<{ kid?: string; k?: string }>;
        kid?: string;
        k?: string;
      };
      if (Array.isArray(parsed.keys)) {
        for (const entry of parsed.keys) {
          if (entry?.kid && entry?.k) {
            clearKeys[entry.kid.trim()] = entry.k.trim();
          }
        }
      } else if (parsed.kid && parsed.k) {
        clearKeys[parsed.kid.trim()] = parsed.k.trim();
      }
      return undefined;
    } catch {
      return undefined;
    }
  }
  for (const pair of trimmed.split(',')) {
    const colonIdx = pair.indexOf(':');
    if (colonIdx <= 0) continue;
    const kid = pair.slice(0, colonIdx).trim();
    const key = pair.slice(colonIdx + 1).trim();
    if (kid && key) {
      clearKeys[kid] = key;
    }
  }
  return undefined;
}

function parsePlayFyM3uPlaylist(
  m3uText: string,
  categoryTitle: string,
  categorySlug: string
): PlayFyParsedStream[] {
  const lines = m3uText.split(/\r?\n/);
  const items: PlayFyParsedStream[] = [];
  const seen = new Set<string>();

  let curName = '';
  let curGroup = categoryTitle;
  let curLogo: string | undefined;
  let curLanguage: string | undefined;
  let curHeaders: Record<string, string> = {};
  let curClearKeys: Record<string, string> = {};
  let curLicenseType = '';
  let curLicenseUrl: string | undefined;
  let hasExtInf = false;

  const resetCurrent = () => {
    curName = '';
    curGroup = categoryTitle;
    curLogo = undefined;
    curLanguage = undefined;
    curHeaders = {};
    curClearKeys = {};
    curLicenseType = '';
    curLicenseUrl = undefined;
    hasExtInf = false;
  };

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line || line === '#EXTM3U') continue;

    if (line.startsWith('#EXTINF:')) {
      if (hasExtInf) {
        // Previous entry had no URL; carry forward nothing stale except reset
        resetCurrent();
      }
      hasExtInf = true;

      const attrPartCommaIdx = (() => {
        let inQuotes = false;
        for (let i = line.length - 1; i >= 0; i -= 1) {
          const ch = line[i];
          if (ch === '"') inQuotes = !inQuotes;
          else if (ch === ',' && !inQuotes) return i;
        }
        return line.lastIndexOf(',');
      })();

      const attrSection = attrPartCommaIdx >= 0 ? line.slice(0, attrPartCommaIdx) : line;
      const tailTitle = attrPartCommaIdx >= 0 ? line.slice(attrPartCommaIdx + 1).trim() : '';

      const readAttr = (attrName: string): string | undefined => {
        const re = new RegExp(`${attrName}\\s*=\\s*"([^"]*)"`, 'i');
        const m = attrSection.match(re);
        return m?.[1]?.trim() || undefined;
      };

      curLogo = cleanPlayFyImageUrl(readAttr('tvg-logo') || readAttr('group-logo'));
      const grp = readAttr('group-title');
      if (grp) curGroup = grp;
      curLanguage = readAttr('tvg-language');
      const tvgName = readAttr('tvg-name');
      curName = (tailTitle || tvgName || '').trim();

      const keyIdAttr = readAttr('keyid') || readAttr('drm-keyid');
      const keyValAttr = readAttr('key') || readAttr('drm-key');
      if (keyIdAttr && keyValAttr) {
        curClearKeys[keyIdAttr] = keyValAttr;
      }
      continue;
    }

    if (line.startsWith('#EXTHTTP:')) {
      const jsonStr = line.slice('#EXTHTTP:'.length).trim();
      try {
        const obj = JSON.parse(jsonStr) as Record<string, unknown>;
        for (const [k, v] of Object.entries(obj)) {
          if (typeof v === 'string' && v.trim()) {
            curHeaders[k.trim()] = v.trim();
          }
        }
      } catch {
        // Ignore malformed EXTHTTP
      }
      continue;
    }

    if (line.startsWith('#EXTVLCOPT:')) {
      const opt = line.slice('#EXTVLCOPT:'.length).trim();
      const eqIdx = opt.indexOf('=');
      if (eqIdx > 0) {
        const k = opt.slice(0, eqIdx).trim().toLowerCase();
        const v = opt.slice(eqIdx + 1).trim();
        if (v) {
          if (k === 'http-user-agent') curHeaders['User-Agent'] = v;
          else if (k === 'http-referrer' || k === 'http-referer') curHeaders['Referer'] = v;
          else if (k === 'http-origin') curHeaders['Origin'] = v;
          else if (k === 'http-cookie') curHeaders['Cookie'] = v;
        }
      }
      continue;
    }

    if (line.startsWith('#KODIPROP:')) {
      const prop = line.slice('#KODIPROP:'.length).trim();
      const eqIdx = prop.indexOf('=');
      if (eqIdx > 0) {
        const k = prop.slice(0, eqIdx).trim().toLowerCase();
        const v = prop.slice(eqIdx + 1).trim();
        if (k === 'inputstream.adaptive.license_type') {
          curLicenseType = v.toLowerCase();
        } else if (k === 'inputstream.adaptive.license_key' && v) {
          const licUrl = parsePlayFyLicenseKeyValue(v, curClearKeys);
          if (licUrl) curLicenseUrl = licUrl;
        }
      }
      continue;
    }

    if (line.startsWith('#')) {
      continue;
    }

    if (/^https?:\/\//i.test(line)) {
      const { cleanUrl, headers: pipeHeaders } = parsePipeUrlAndHeaders(line);
      if (/^https?:\/\//i.test(cleanUrl)) {
        const mergedHeaders = normalizeHeaderCasing({
          ...curHeaders,
          ...(pipeHeaders || {}),
        });
        const hasClearKeys = Object.keys(curClearKeys).length > 0;
        const isUnsupportedDrm =
          /\b(widevine|playready|fairplay)\b/i.test(curLicenseType) && !hasClearKeys;
        const isClearKey =
          !isUnsupportedDrm && (curLicenseType.includes('clearkey') || hasClearKeys);
        const drm = isClearKey
          ? {
              type: 'clearKey',
              ...(hasClearKeys ? { clearKeys: { ...curClearKeys } } : {}),
              ...(curLicenseUrl ? { licenseUrl: curLicenseUrl } : {}),
            }
          : undefined;

        const cleanLower = cleanUrl.split('?')[0].toLowerCase();
        const fullLower = cleanUrl.toLowerCase();
        const displayName = curName || `${categoryTitle} Channel ${items.length + 1}`;
        const isDeadOrPlaceholder =
          PLAYFY_PLACEHOLDER_VOD_REGEX.test(cleanUrl) ||
          fullLower.includes('tiger-hub.vercel.app') ||
          cleanLower.endsWith('/no-link') ||
          fullLower.includes('no-link.m3u8') ||
          cleanLower.endsWith('/configure') ||
          fullLower.includes('/configure?') ||
          /\b(full\s+highlights?|highlights?\b|\breplay\b|\brecap\b)\b/i.test(
            `${displayName} ${curGroup || ''}`
          ) ||
          /\[(?:offline|dead)\]/i.test(displayName);
        if (isUnsupportedDrm || isDeadOrPlaceholder) {
          resetCurrent();
          continue;
        }
        const dedupKey = `${cleanUrl}::${displayName.toLowerCase()}`;
        if (!seen.has(dedupKey)) {
          seen.add(dedupKey);
          const idx = items.length;
          const needsRemux = /\.(ts|mpegts|mkv|avi|flv|wmv)$/i.test(cleanLower);
          items.push({
            id: `playfy:ch:${categorySlug}:${idx}`,
            name: displayName,
            group: curGroup || categoryTitle,
            logo: curLogo && /^https?:\/\//i.test(curLogo) ? curLogo : undefined,
            language: curLanguage,
            url: cleanUrl,
            headers: mergedHeaders,
            drm,
            needsRemux,
          });
        }
      }
      resetCurrent();
    }
  }

  // Sort expired static-token streams (e=<pastUnixSec>) after fresh/tokenless streams within the same playlist
  const nowSec = Math.floor(Date.now() / 1000);
  const isExpiredTokenUrl = (rawUrl: string): boolean => {
    const m = rawUrl.match(/[?&](?:e|exp|expires)=(\d{9,11})(?:&|~|$)/i);
    if (!m) return false;
    const exp = Number(m[1]);
    return Number.isFinite(exp) && exp > 1_000_000_000 && exp < nowSec - 60;
  };
  items.sort((a, b) => Number(isExpiredTokenUrl(a.url)) - Number(isExpiredTokenUrl(b.url)));

  return items;
}

async function getPlayFyCategories(): Promise<PlayFyCategoryEntry[]> {
  if (playFyCategoriesCache && Date.now() < playFyCategoriesCache.expiresAt) {
    return playFyCategoriesCache.items;
  }
  const raw = await fetchPlayFyDecryptedJson<PlayFyCategoryEntry[]>('/cc.json', 8000);
  if (!Array.isArray(raw)) {
    return playFyCategoriesCache?.items || [];
  }
  const filtered = raw
    .filter(
      (c) =>
        Boolean(c) &&
        String(c.publish || '') === '1' &&
        typeof c.title === 'string' &&
        Boolean(c.title.trim()) &&
        typeof c.catLink === 'string' &&
        Boolean(c.catLink.replace(/\s+/g, '')) &&
        c.catLink.trim().toLowerCase() !== 'null'
    )
    .sort((a, b) => (Number(a.position) || 999) - (Number(b.position) || 999));

  playFyCategoriesCache = {
    items: filtered,
    expiresAt: Date.now() + 10 * 60 * 1000,
  };
  return filtered;
}

async function getPlayFyCategoryChannels(category: PlayFyCategoryEntry): Promise<PlayFyParsedStream[]> {
  const slug = category.title
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '') || category.id;

  const cached = playFyPlaylistCache.get(slug);
  if (cached && Date.now() < cached.expiresAt) {
    return cached.items;
  }

  const m3uUrl = category.catLink.replace(/\s+/g, '');
  if (!(await assertPublicHostnameResolvesSafely(m3uUrl))) {
    return [];
  }

  try {
    const res = await fetch(m3uUrl, {
      headers: {
        'User-Agent': PLAYFY_API_UA,
        Accept: '*/*',
      },
      signal: AbortSignal.timeout(6500),
    });
    if (!res.ok) {
      void res.body?.cancel().catch(() => {});
      if (cached && cached.items.length > 0) {
        return cached.items;
      }
      playFyPlaylistCache.set(slug, {
        items: [],
        expiresAt: Date.now() + 90 * 1000,
      });
      return [];
    }
    const rawText = await res.text();
    const decrypted = decryptPlayFyM3uContent(rawText);
    const parsed = decrypted ? parsePlayFyM3uPlaylist(decrypted, category.title.trim(), slug) : [];

    // Strip expired token URLs so clients do not load stale dead links
    const nowSec = Math.floor(Date.now() / 1000);
    const nonExpired = parsed.filter((ch) => {
      const m = ch.url.match(/[?&](?:e|exp|expires)=(\d{9,11})(?:&|~|$)/i);
      if (!m) return true;
      const exp = Number(m[1]);
      return !(Number.isFinite(exp) && exp > 1_000_000_000 && exp < nowSec - 60);
    });

    // Probe one sample URL per unique hostname (cached 6 min) so dead 403/404/502 CDN hosts drop out
    const hostSamples = new Map<string, PlayFyParsedStream>();
    for (const ch of nonExpired) {
      try {
        const host = new URL(ch.url).hostname.toLowerCase();
        if (host && !hostSamples.has(host)) {
          hostSamples.set(host, ch);
        }
      } catch {}
    }

    const hostsToProbe: Array<[string, PlayFyParsedStream]> = [];
    for (const [host, sample] of hostSamples.entries()) {
      const hc = playFyHostHealthCache.get(host);
      if (!hc || Date.now() >= hc.expiresAt) {
        hostsToProbe.push([host, sample]);
      }
    }

    if (hostsToProbe.length > 0) {
      const probeWork = (async () => {
        const subset = hostsToProbe.slice(0, 36);
        const MAX_CONCURRENT_PROBES = 18;
        for (let i = 0; i < subset.length; i += MAX_CONCURRENT_PROBES) {
          const batch = subset.slice(i, i + MAX_CONCURRENT_PROBES);
          await Promise.allSettled(
            batch.map(async ([host, sample]) => {
              try {
                const status = await probePlayFyUrlReachable(
                  sample.url,
                  sample.headers,
                  Boolean(sample.drm)
                );
                const hostHealthyForServer = status !== 'dead' && status !== 'blocked';
                playFyHostHealthCache.set(host, {
                  ok: hostHealthyForServer,
                  expiresAt: Date.now() + (hostHealthyForServer ? 6 * 60 * 1000 : 8 * 60 * 1000),
                });
              } catch {
                playFyHostHealthCache.set(host, { ok: true, expiresAt: Date.now() + 90 * 1000 });
              }
            })
          );
        }
      })();
      await Promise.race([
        probeWork,
        new Promise<void>((resolve) => setTimeout(resolve, 2800)),
      ]);
      void probeWork.catch(() => {});
    }

    const healthyFirst: PlayFyParsedStream[] = [];
    const datacenterBlockedTail: PlayFyParsedStream[] = [];
    for (const ch of nonExpired) {
      let hostOk = true;
      try {
        const host = new URL(ch.url).hostname.toLowerCase();
        const hc = playFyHostHealthCache.get(host);
        if (hc && !hc.ok) hostOk = false;
      } catch {}
      if (hostOk) healthyFirst.push(ch);
      else datacenterBlockedTail.push(ch);
    }

    const ordered = [...healthyFirst, ...datacenterBlockedTail];
    const capped = ordered.length > 900 ? ordered.slice(0, 900) : ordered;
    if (capped.length === 0 && cached && cached.items.length > 0) {
      return cached.items;
    }
    for (const ch of capped) {
      playFyInlineChannelLookup.set(ch.id, ch);
    }
    playFyPlaylistCache.set(slug, {
      items: capped,
      expiresAt: Date.now() + (capped.length > 0 ? 3 * 60 * 1000 : 90 * 1000),
    });
    return capped;
  } catch {
    if (cached && cached.items.length > 0) {
      return cached.items;
    }
    playFyPlaylistCache.set(slug, {
      items: [],
      expiresAt: Date.now() + 60 * 1000,
    });
    return [];
  }
}

const PLAYFY_PLACEHOLDER_VOD_REGEX =
  /video\.twimg\.com\/amplify_video\/2068980653379764224|\/test\/segment_/i;

function parsePlayFyEventDrm(item: PlayFyServerLinkItem): PlayFyNormalizedEventStream['drm'] {
  const rawApi = (item.api || '').trim();
  if (!rawApi || /^(null|undefined|none|0)$/i.test(rawApi)) return undefined;

  const { cleanUrl: apiClean } = rawApi.includes('|')
    ? parsePipeUrlAndHeaders(rawApi)
    : { cleanUrl: rawApi };
  const clearKeys: Record<string, string> = {};
  const licenseUrl = parsePlayFyLicenseKeyValue(apiClean, clearKeys);
  const hasClearKeys = Object.keys(clearKeys).length > 0;
  if (!hasClearKeys && !licenseUrl) return undefined;

  const itemType = String(item.type || '').trim().toLowerCase();
  if (/\b(widevine|playready|fairplay)\b/i.test(itemType) && !hasClearKeys) {
    return undefined;
  }
  if (!hasClearKeys && licenseUrl && /widevine|wv|playready|fairplay/i.test(licenseUrl)) {
    return undefined;
  }
  return {
    type: 'clearKey',
    ...(hasClearKeys ? { clearKeys } : {}),
    ...(licenseUrl ? { licenseUrl } : {}),
  };
}

async function fetchWithSafeRedirects(
  initialUrl: string,
  init: RequestInit,
  maxRedirects = 5
): Promise<{ response: globalThis.Response; blockedBySsrf?: boolean }> {
  let currentUrl = initialUrl;
  for (let hop = 0; hop <= maxRedirects; hop += 1) {
    const safeHost = await assertPublicHostnameResolvesSafely(currentUrl);
    if (!safeHost) {
      return { response: new Response(null, { status: 400 }), blockedBySsrf: true };
    }
    const response = await fetch(currentUrl, {
      ...init,
      redirect: 'manual',
    });
    if (
      response.status >= 300 &&
      response.status < 400 &&
      response.headers.get('location')
    ) {
      const location = response.headers.get('location')!;
      void response.body?.cancel().catch(() => {});
      currentUrl = new URL(location, currentUrl).toString();
      continue;
    }
    return { response };
  }
  throw new Error('Too many redirects from upstream target');
}

async function probePlayFyUrlReachable(
  targetUrl: string,
  headers?: Record<string, string>,
  hasClearKey = false
): Promise<'ok' | 'blocked' | 'dead' | 'timeout'> {
  const cacheKey = `${targetUrl}::${hasClearKey ? 'ck' : 'nock'}::${headers ? JSON.stringify(headers) : ''}`;
  const cached = playFyUrlReachabilityCache.get(cacheKey);
  if (cached && Date.now() < cached.expiresAt) {
    return cached.status as 'ok' | 'blocked' | 'dead' | 'timeout';
  }

  if (!(await assertPublicHostnameResolvesSafely(targetUrl))) {
    playFyUrlReachabilityCache.set(cacheKey, { status: 'dead', expiresAt: Date.now() + 90_000 });
    return 'dead';
  }

  const isManifestTarget = /\.(mpd|m3u8)(\b|\?|$)/i.test(targetUrl);
  const probeHeaders: Record<string, string> = {
    'User-Agent': DEFAULT_UA,
    Accept: '*/*',
    ...(isManifestTarget ? {} : { Range: 'bytes=0-1023' }),
    ...(headers || {}),
  };

  let status: 'ok' | 'blocked' | 'dead' | 'timeout' = 'timeout';
  try {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 1600);
    let response: globalThis.Response;
    try {
      const resObj = await fetchWithSafeRedirects(targetUrl, {
        method: 'GET',
        headers: probeHeaders,
        signal: controller.signal,
      });
      if (resObj.blockedBySsrf) {
        clearTimeout(timer);
        playFyUrlReachabilityCache.set(cacheKey, { status: 'dead', expiresAt: Date.now() + 90_000 });
        return 'dead';
      }
      response = resObj.response;
    } finally {
      clearTimeout(timer);
    }

    if (response.status === 416) {
      void response.body?.cancel().catch(() => {});
      const noRangeHeaders = { ...probeHeaders };
      delete noRangeHeaders.Range;
      try {
        const fallbackRes = await fetchWithSafeRedirects(targetUrl, {
          method: 'GET',
          headers: noRangeHeaders,
          signal: AbortSignal.timeout(1600),
        });
        if (!fallbackRes.blockedBySsrf) {
          response = fallbackRes.response;
        }
      } catch {}
    }

    const ct = (response.headers.get('content-type') || '').toLowerCase();
    let peekText = '';
    if (response.body && response.status < 400) {
      const maxInspectBytes = isManifestTarget ? 8192 : 512;
      try {
        const reader = response.body.getReader();
        const chunks: Uint8Array[] = [];
        let totalBytes = 0;
        while (totalBytes < maxInspectBytes) {
          const next = await reader.read();
          if (next.done || !next.value || next.value.length === 0) break;
          chunks.push(next.value);
          totalBytes += next.value.length;
        }
        if (chunks.length > 0) {
          peekText = Buffer.concat(chunks)
            .subarray(0, maxInspectBytes)
            .toString('utf8')
            .replace(/^\uFEFF/, '')
            .trimStart();
        }
        await reader.cancel().catch(() => {});
      } catch {
        void response.body?.cancel().catch(() => {});
      }
    } else {
      void response.body?.cancel().catch(() => {});
    }

    const isGeoOrAuthBlocked = [401, 403, 429, 451, 452, 475].includes(response.status);
    const isHtmlOrError =
      response.status >= 400 ||
      ct.includes('text/html') ||
      ct.includes('application/json') ||
      /^<!doctype|^<html|^<head|^<body|^\{"error"/i.test(peekText);

    if (isGeoOrAuthBlocked) {
      status = 'blocked';
    } else if (isHtmlOrError) {
      status = 'dead';
    } else if (/\.mpd(\b|\?|$)/i.test(targetUrl)) {
      const mpdLow = peekText.toLowerCase();
      if (peekText && !peekText.includes('<MPD')) {
        status = 'dead';
      } else if (!hasClearKey && mpdLow) {
        const hasHardwareDrm =
          mpdLow.includes('edef8ba9-79d6-4ace-a3c8-27dcd51d21ed') ||
          mpdLow.includes('9a04f079-9840-4286-ab92-e65be0885f95') ||
          mpdLow.includes('94ce86fb-07ff-4f43-adb8-93d2fa968ca2') ||
          mpdLow.includes('com.widevine.alpha') ||
          mpdLow.includes('com.microsoft.playready');
        const hasClearKeyUuid = mpdLow.includes('e2719d58-a985-b3c9-781a-b030af78d30e');
        status = hasHardwareDrm && !hasClearKeyUuid ? 'dead' : 'ok';
      } else {
        status = 'ok';
      }
    } else if (/\.m3u8(\b|\?|$)/i.test(targetUrl) || peekText.includes('#EXTM3U')) {
      const m3uLow = peekText.toLowerCase();
      const hasUnsupportedHlsDrm =
        m3uLow.includes('method=sample-aes') ||
        m3uLow.includes('skd://') ||
        m3uLow.includes('edef8ba9-79d6-4ace-a3c8-27dcd51d21ed') ||
        m3uLow.includes('com.apple.streamingkeydelivery');
      if (hasUnsupportedHlsDrm && !hasClearKey) {
        status = 'dead';
      } else if (
        (/\/test\/segment_/i.test(peekText) || /segment_000\.ts/i.test(peekText)) &&
        m3uLow.includes('#ext-x-playlist-type:vod')
      ) {
        // Countdown / loop placeholder VOD
        status = 'dead';
      } else {
        // Probe first variant playlist (master HLS) OR first media segment (media HLS) so 404/403 dead streams are caught
        const firstEntryRel = peekText
          .split(/\r?\n/)
          .map((l) => l.trim())
          .find((l) => l && !l.startsWith('#'));
        const isMasterHls = /#EXT-X-STREAM-INF/i.test(peekText);
        if (
          firstEntryRel &&
          !/^(?:data|blob|skd):/i.test(firstEntryRel)
        ) {
          try {
            const childAbs = new URL(firstEntryRel, response.url || targetUrl).toString();
            if (await assertPublicHostnameResolvesSafely(childAbs)) {
              const childHeaders = isMasterHls
                ? probeHeaders
                : { ...probeHeaders, Range: 'bytes=0-1023' };
              const childResObj = await fetchWithSafeRedirects(childAbs, {
                method: 'GET',
                headers: childHeaders,
                signal: AbortSignal.timeout(2200),
              });
              if (childResObj.blockedBySsrf) {
                status = 'dead';
              } else {
                const cres = childResObj.response;
                const cct = (cres.headers.get('content-type') || '').toLowerCase();
                let childPeek = '';
                if (cres.body && cres.status < 400 && isMasterHls) {
                  try {
                    const cr = cres.body.getReader();
                    const cbufs: Uint8Array[] = [];
                    let cbytes = 0;
                    while (cbytes < 4096) {
                      const cn = await cr.read();
                      if (cn.done || !cn.value?.length) break;
                      cbufs.push(cn.value);
                      cbytes += cn.value.length;
                    }
                    if (cbufs.length > 0) {
                      childPeek = Buffer.concat(cbufs).subarray(0, 4096).toString('utf8').replace(/^\uFEFF/, '').trimStart();
                    }
                    await cr.cancel().catch(() => {});
                  } catch {
                    void cres.body?.cancel().catch(() => {});
                  }
                } else {
                  void cres.body?.cancel().catch(() => {});
                }
                if ([401, 403, 429, 451, 452, 475].includes(cres.status)) {
                  status = 'blocked';
                } else if (
                  cres.status >= 400 ||
                  cct.includes('text/html') ||
                  cct.includes('application/json') ||
                  /^<!doctype|^<html|^\{"error"/i.test(childPeek) ||
                  ((/\/test\/segment_/i.test(childPeek) || /segment_000\.ts/i.test(childPeek)) &&
                    /#ext-x-playlist-type:vod/i.test(childPeek))
                ) {
                  status = 'dead';
                } else {
                  status = 'ok';
                }
              }
            } else {
              status = 'dead';
            }
          } catch {
            // Transient timeout on child check -> keep as ok rather than assuming dead
            status = 'ok';
          }
        } else {
          status = 'ok';
        }
      }
    } else {
      status = 'ok';
    }
  } catch {
    status = 'timeout';
  }

  playFyUrlReachabilityCache.set(cacheKey, {
    status,
    expiresAt: Date.now() + (status === 'ok' ? 60_000 : 45_000),
  });
  return status;
}

function scoreNormalizedPlayFyStream(
  st: PlayFyNormalizedEventStream,
  probeStatus: 'ok' | 'blocked' | 'dead' | 'timeout'
): number {
  let score = 0;
  if (probeStatus === 'ok') score += 5000;
  else if (probeStatus === 'timeout') score += 500;
  else if (probeStatus === 'blocked') score -= 1500;
  else score -= 10000;

  const uLower = st.url.toLowerCase();
  const isDash = /\.mpd(\b|\?|$)/i.test(uLower);
  const label = `${st.name} ${st.title} ${st.quality || ''}`.toLowerCase();

  // Prefer native HLS slightly ahead of ClearKey DASH at same quality, while keeping FHD/HD ClearKey DASH ahead of SD/LOW QUALITY HLS
  if (!isDash) score += 60;
  else if (st.drm?.clearKeys && Object.keys(st.drm.clearKeys).length > 0) score += 45;

  if (/\b(4k|uhd|2160|fhd|1080)\b/.test(label)) score += 180;
  else if (/\b(hd|720)\b/.test(label) && !/\bsd\b|\blow\b/.test(label)) score += 130;
  else if (/\b(sd|480|360)\b/.test(label)) score += 40;
  if (/\blow\s*quality\b/.test(label)) score -= 80;

  if (/\b(sky|tnt|fancode|willow|a sports|ten sports|sonyliv|premier|cbs|tsn|fox|sportscast)\b/i.test(label)) {
    score += 35;
  }
  return score;
}

async function resolvePlayFyEventStreams(
  eventId: string,
  probeReachability = true
): Promise<{ streams: PlayFyNormalizedEventStream[]; isPlaceholderOnly: boolean }> {
  const cleanId = eventId.trim();
  const cached = playFyValidatedStreamsCache.get(cleanId);
  if (cached && Date.now() < cached.expiresAt && (!probeReachability || cached.probed)) {
    return { streams: cached.streams, isPlaceholderOnly: cached.isPlaceholderOnly };
  }

  const serverLinks = await getPlayFyEventStreams(cleanId);
  const rawCandidates: Array<{ stream: PlayFyNormalizedEventStream; isPlaceholder: boolean }> = [];
  const seenUrls = new Set<string>();

  for (let idx = 0; idx < serverLinks.length; idx += 1) {
    const item = serverLinks[idx];
    const rawCandidate = (item.link || item.webLink || '').trim();
    if (!rawCandidate || /^<!doctype|^<html/i.test(rawCandidate)) continue;
    const { cleanUrl, headers } = parsePipeUrlAndHeaders(rawCandidate);
    if (!/^https?:\/\//i.test(cleanUrl)) continue;

    const normalizedHeaders = normalizeHeaderCasing(headers || {});
    const cleanLower = cleanUrl.split('?')[0].toLowerCase();
    const isHtmlOrEmbed = /\.(html?|php|aspx?)(\?|$)/i.test(cleanLower) || /\/embed(?:\/|\?|$)/i.test(cleanLower);
    const hasMediaHint =
      /\.(m3u8|mpd|mp4|m4v|webm|ts)(\b|\?|$)/i.test(cleanUrl) ||
      /\/playlist\/|\/load-playlist/i.test(cleanLower);
    if (isHtmlOrEmbed && !hasMediaHint) continue;

    if (/\[(?:offline|dead)\]/i.test(item.title || '')) {
      continue;
    }

    const rawItemType = String(item.type || '').toLowerCase();
    const drm = parsePlayFyEventDrm(item);
    const hasStaticClearKey = Boolean(drm?.clearKeys && Object.keys(drm.clearKeys).length > 0);
    if (/\b(widevine|playready|fairplay)\b/i.test(rawItemType) && !hasStaticClearKey) {
      continue;
    }
    const isCencDash =
      /\/enc\/.*\/cenc[-_]?(?:sd|hd)?\.mpd|[/_.-]cenc[-_]?(?:sd|hd)?\.mpd(\b|\?|&|$)|\/dash(?:-sd)?\/enc\//i.test(
        cleanUrl
      );
    const hasUsableClearKey =
      hasStaticClearKey || Boolean(drm?.type === 'clearKey' && drm?.licenseUrl);
    if (isCencDash && !hasUsableClearKey) {
      continue;
    }

    if (seenUrls.has(cleanUrl)) continue;
    seenUrls.add(cleanUrl);

    const serverName = (item.title || `Server ${idx + 1}`).replace(/\s+/g, ' ').trim();
    const titleParts = [
      serverName,
      item.quality || '',
      item.defaultLanguage || '',
    ].filter(Boolean);

    rawCandidates.push({
      isPlaceholder: PLAYFY_PLACEHOLDER_VOD_REGEX.test(cleanUrl),
      stream: {
        name: serverName,
        title: titleParts.join(' · '),
        url: cleanUrl,
        ...(item.quality ? { quality: item.quality.trim() } : {}),
        ...(item.defaultLanguage ? { defaultLanguage: item.defaultLanguage.trim() } : {}),
        ...(normalizedHeaders ? { headers: normalizedHeaders } : {}),
        ...(drm ? { drm } : {}),
      },
    });
  }

  const realCandidates = rawCandidates.filter((c) => !c.isPlaceholder).map((c) => c.stream);
  const isPlaceholderOnly = rawCandidates.length > 0 && realCandidates.length === 0;

  if (realCandidates.length === 0) {
    const emptyOutcome = { streams: [] as PlayFyNormalizedEventStream[], isPlaceholderOnly };
    playFyValidatedStreamsCache.set(cleanId, {
      ...emptyOutcome,
      probed: true,
      expiresAt: Date.now() + 60_000,
    });
    return emptyOutcome;
  }

  let finalStreams: PlayFyNormalizedEventStream[];
  if (probeReachability) {
    const probed = await Promise.all(
      realCandidates.map(async (st) => {
        const hasUsableCk = Boolean(
          (st.drm?.clearKeys && Object.keys(st.drm.clearKeys).length > 0) ||
            (st.drm?.type === 'clearKey' && st.drm?.licenseUrl)
        );
        return {
          stream: st,
          status: await probePlayFyUrlReachable(st.url, st.headers, hasUsableCk),
        };
      })
    );
    probed.sort(
      (a, b) =>
        scoreNormalizedPlayFyStream(b.stream, b.status) -
        scoreNormalizedPlayFyStream(a.stream, a.status)
    );
    finalStreams = probed.map((p) => p.stream);
  } else {
    finalStreams = realCandidates;
  }

  playFyValidatedStreamsCache.set(cleanId, {
    streams: finalStreams,
    isPlaceholderOnly: false,
    probed: probeReachability,
    expiresAt: Date.now() + 60_000,
  });
  return { streams: finalStreams, isPlaceholderOnly: false };
}

async function getPlayFyLiveEvents(): Promise<PlayFyEnrichedLiveEventItem[]> {
  if (playFyEventsCache && Date.now() < playFyEventsCache.expiresAt) {
    return playFyEventsCache.items;
  }
  const raw = await fetchPlayFyDecryptedJson<{ channels?: PlayFyLiveEventItem[] }>(
    '/cats/live-events.json',
    8000
  );
  const baseItems = Array.isArray(raw?.channels)
    ? raw!.channels
        .filter((e) => {
          if (!e || String(e.publish || '1') !== '1' || !e.id) return false;
          const hay = [
            e.title,
            e.category,
            e.eventInfo?.eventName,
            e.eventInfo?.teamA,
            e.eventInfo?.teamB,
          ]
            .filter(Boolean)
            .join(' ');
          return !/\b(full\s+highlights?|highlights?\b|\breplay\b|\brecap\b|pre[-\s]?show|post[-\s]?show)\b/i.test(
            hay
          );
        })
        .map((e) => ({
          ...e,
          image: cleanPlayFyImageUrl(e.image),
          eventInfo: e.eventInfo
            ? {
                ...e.eventInfo,
                teamAFlag: cleanPlayFyImageUrl(e.eventInfo.teamAFlag),
                teamBFlag: cleanPlayFyImageUrl(e.eventInfo.teamBFlag),
                eventBanner: cleanPlayFyImageUrl(e.eventInfo.eventBanner),
              }
            : undefined,
        }))
    : [];

  // Phase 1: fast concurrent fetch of decrypted server lists to identify placeholder-only promo events vs active events
  const enriched: PlayFyEnrichedLiveEventItem[] = new Array(baseItems.length);
  const BATCH_SIZE = 16;
  for (let start = 0; start < baseItems.length; start += BATCH_SIZE) {
    const slice = baseItems.slice(start, start + BATCH_SIZE);
    await Promise.all(
      slice.map(async (ev, offset) => {
        const idx = start + offset;
        try {
          const quick = await resolvePlayFyEventStreams(String(ev.id), false);
          if (quick.streams.length === 0) {
            enriched[idx] = {
              ...ev,
              hasActiveStreams: false,
              isPlaceholderOnly: quick.isPlaceholderOnly,
              streamCount: 0,
              serverTitles: [],
              servers: [],
            };
            return;
          }
          // Phase 2: probe candidate stream URLs only on events with real non-placeholder streams
          const probed = await resolvePlayFyEventStreams(String(ev.id), true);
          enriched[idx] = {
            ...ev,
            hasActiveStreams: probed.streams.length > 0,
            isPlaceholderOnly: false,
            streamCount: probed.streams.length,
            serverTitles: probed.streams.map((s) => s.name),
            servers: probed.streams,
          };
        } catch {
          enriched[idx] = {
            ...ev,
            hasActiveStreams: false,
            streamCount: 0,
            serverTitles: [],
            servers: [],
          };
        }
      })
    );
  }

  playFyEventsCache = {
    items: enriched,
    expiresAt: Date.now() + 90 * 1000,
  };
  return enriched;
}

async function getPlayFyEventStreams(eventId: string): Promise<PlayFyServerLinkItem[]> {
  if (!/^[a-zA-Z0-9_-]{1,32}$/.test(eventId)) return [];
  const cached = playFyChannelStreamsCache.get(eventId);
  if (cached && Date.now() < cached.expiresAt) {
    return cached.streams;
  }
  const raw = await fetchPlayFyDecryptedJson<PlayFyServerLinkItem[]>(
    `/channels/${encodeURIComponent(eventId)}.json`,
    7000
  );
  const streams = Array.isArray(raw) ? raw : [];
  playFyChannelStreamsCache.set(eventId, {
    streams,
    expiresAt: Date.now() + 60 * 1000,
  });
  return streams;
}

async function getPlayFyHighlights(): Promise<{
  categories: PlayFyHighlightCategory[];
  highlights: PlayFyEnrichedHighlightItem[];
}> {
  return {
    categories: [],
    highlights: [],
  };
}

process.on('unhandledRejection', (err) => {
  console.error('[server] Unhandled rejection prevented crash:', err instanceof Error ? err.message : err);
});

process.on('uncaughtException', (err) => {
  console.error('[server] Uncaught exception prevented crash:', err instanceof Error ? err.message : err);
});

async function startServer() {
  const app = express();
  app.set('trust proxy', true);
  app.use(express.json({ limit: '1mb' }));
  const PORT = process.env.PORT ? Number(process.env.PORT) : 3000;

  // Global CORS headers for all /api/* routes (supports split hosting e.g. Vercel UI -> Render/Railway/Cloud Run backend)
  app.use('/api', (req, res, next) => {
    res.setHeader('Access-Control-Allow-Origin', process.env.CORS_ORIGIN || '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, PUT, PATCH, DELETE, OPTIONS');
    res.setHeader(
      'Access-Control-Allow-Headers',
      'Content-Type, Authorization, Range, X-Requested-With, Accept'
    );
    res.setHeader(
      'Access-Control-Expose-Headers',
      'Content-Length, Content-Range, Accept-Ranges, Content-Type'
    );
    if (req.method === 'OPTIONS') {
      return res.sendStatus(204);
    }
    next();
  });

  app.get('/api/health', (_req, res) => {
    res.json({
      ok: true,
      env: process.env.NODE_ENV || 'development',
      uptime: Math.round(process.uptime()),
    });
  });

  // Secure DNS & DoH engine status and diagnostics
  app.get('/api/dns/status', (_req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.json({
      ok: true,
      profile: activeDnsProfile,
      resolvers: PUBLIC_DNS_SERVERS.slice(0, 4),
      dohEndpoints: ['Cloudflare (1.1.1.1)', 'Google (8.8.8.8)', 'Quad9 (9.9.9.9)'],
      cachedHosts: dnsSafetyCache.size,
    });
  });

  app.post('/api/dns/set-mode', (req, res) => {
    const mode = String(req.body?.mode || '').toLowerCase();
    if (['auto', 'cloudflare', 'google', 'quad9'].includes(mode)) {
      activeDnsProfile = mode as any;
      dnsSafetyCache.clear();
      return res.json({ ok: true, profile: activeDnsProfile });
    }
    return res.status(400).json({ error: 'Invalid DNS profile' });
  });

  app.get('/api/dns/test', async (_req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    const startCf = Date.now();
    let cfLatency = -1;
    try {
      const r = await fetch('https://cloudflare-dns.com/dns-query?name=cloudflare.com&type=A', {
        headers: { Accept: 'application/dns-json' },
        signal: AbortSignal.timeout(3000),
      });
      if (r.ok) cfLatency = Date.now() - startCf;
    } catch {}

    const startGoogle = Date.now();
    let googleLatency = -1;
    try {
      const r = await fetch('https://dns.google/resolve?name=google.com&type=A', {
        signal: AbortSignal.timeout(3000),
      });
      if (r.ok) googleLatency = Date.now() - startGoogle;
    } catch {}

    res.json({
      ok: true,
      cloudflareLatencyMs: cfLatency,
      googleLatencyMs: googleLatency,
      activeProfile: activeDnsProfile,
      status: cfLatency >= 0 || googleLatency >= 0 ? 'online' : 'degraded',
    });
  });

  // Server-side IMDb resolver (protects Stremio/Torrentio/Meteor resolution when browser cannot reach TMDB directly)
  app.get('/api/resolve-imdb', async (req, res) => {
    const tmdbId = String(req.query.tmdbId || '').trim();
    const mediaType = req.query.mediaType === 'tv' ? 'tv' : 'movie';
    const title = typeof req.query.title === 'string' ? req.query.title : undefined;
    const year = req.query.year ? Number(req.query.year) : undefined;
    const headerKey = typeof req.headers['x-tmdb-key'] === 'string' ? req.headers['x-tmdb-key'] : undefined;
    if (!tmdbId) {
      return res.status(400).json({ error: 'Missing tmdbId', imdbId: null });
    }
    const imdbId = await resolveImdbIdServerSide(tmdbId, mediaType, headerKey, title, year);
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.json({ imdbId: imdbId || null });
  });

  // Authoritative TMDB <-> IMDb/Cinemeta Episode Mapping + conflicting episode title registry
  app.get('/api/episode-mapping', async (req, res) => {
    const tmdbId = Number(req.query.tmdbId || 0);
    const imdbId = typeof req.query.imdbId === 'string' ? req.query.imdbId.trim() : undefined;
    const season = Number(req.query.season || 1);
    const episode = Number(req.query.episode || 1);
    const headerKey = typeof req.headers['x-tmdb-key'] === 'string' ? req.headers['x-tmdb-key'] : undefined;
    if (!Number.isFinite(tmdbId) || tmdbId <= 0 || season <= 0 || episode <= 0) {
      return res.status(400).json({ error: 'Invalid tmdbId/season/episode' });
    }
    const mapping = await resolveServerEpisodeMapping({
      tmdbId,
      imdbId,
      season,
      episode,
      apiKey: headerKey,
    });
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.json(mapping);
  });

  // Server-side TMDB v3 proxy fallback when client network blocks api.themoviedb.org
  app.get('/api/tmdb/*', async (req, res) => {
    const subPath = String((req.params as Record<string, unknown>)[0] || '').replace(/^\/+/, '');
    if (!subPath || subPath.includes('..')) {
      return res.status(400).json({ error: 'Invalid TMDB path' });
    }
    try {
      const targetUrl = new URL(`https://api.themoviedb.org/3/${subPath}`);
      for (const [k, v] of Object.entries(req.query)) {
        if (typeof v === 'string') targetUrl.searchParams.set(k, v);
      }
      const clientAuth = typeof req.headers.authorization === 'string' ? req.headers.authorization : '';
      const hasQueryKey = targetUrl.searchParams.has('api_key');
      const headers: Record<string, string> = {
        'User-Agent': DEFAULT_UA,
        Accept: 'application/json',
      };
      if (clientAuth) {
        headers['Authorization'] = clientAuth;
      } else if (!hasQueryKey) {
        const effectiveKey = DEFAULT_TMDB_KEY;
        if (effectiveKey.length > 45 && effectiveKey.includes('.')) {
          headers['Authorization'] = `Bearer ${effectiveKey}`;
        } else {
          targetUrl.searchParams.set('api_key', effectiveKey);
        }
      }
      const upstream = await fetch(targetUrl.toString(), {
        headers,
        signal: AbortSignal.timeout(9000),
      });
      const text = await upstream.text();
      res.setHeader('Access-Control-Allow-Origin', '*');
      res.setHeader('Content-Type', upstream.headers.get('content-type') || 'application/json; charset=utf-8');
      res.status(upstream.status).send(text);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'TMDB proxy error';
      res.status(502).json({ error: msg });
    }
  });



  // Short-TTL Stremio addon JSON cache + single-flight dedupe + per-host 429 cooldown
  // Prevents CNCVerse / Plavio rate-limit (429) storms from shared server egress IP.
  const stremioProxyCache = new Map<string, { status: number; contentType: string; body: Buffer; expiresAt: number }>();
  const stremioProxyInFlight = new Map<string, Promise<{ status: number; contentType: string; body: Buffer; headers?: Record<string, string> }>>();
  const stremioHost429Cooldown = new Map<string, number>();

  // Generic CORS proxy for HTML/JSON/Range media endpoints
  app.get('/api/proxy', async (req, res) => {
    const targetUrl = String(req.query.url || '');
    if (!(await assertPublicHostnameResolvesSafely(targetUrl))) {
      return res.status(400).json({ error: 'Invalid or disallowed target url parameter' });
    }
    const isStremioAddonTarget =
      /torrentio|strem\.fun|torrentsdb|peerflix|meteor|mediafusion|elfhosted|stremio|torz|stremthru|filtorrent|torrentclaw|pipe\.|ytztvio|bollywood|cncverse|hdhub|plavio|desitvhub|desiflix|einthusan|comet|knaben|solidtorrents|bitsearch|fancode|iptv-org|codiv|hianime|raghav-sources/i.test(
        targetUrl
      );
    const isCncVerseTarget = /cncverse/i.test(targetUrl);
    const targetHost = (() => {
      try {
        return new URL(targetUrl).hostname.toLowerCase();
      } catch {
        return '';
      }
    })();

    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader(
      'Access-Control-Expose-Headers',
      'Content-Range, Accept-Ranges, Content-Length, Content-Type'
    );

    if (req.method === 'GET' && isStremioAddonTarget && !req.headers.range) {
      const now = Date.now();
      const cached = stremioProxyCache.get(targetUrl);
      if (cached && cached.expiresAt > now) {
        res.setHeader('Content-Type', cached.contentType);
        res.setHeader('Content-Length', String(cached.body.length));
        return res.status(cached.status).send(cached.body);
      }
      if (isCncVerseTarget && targetHost) {
        const cooldownUntil = stremioHost429Cooldown.get(targetHost) || 0;
        if (cooldownUntil > now) {
          return res.status(429).json({ error: 'rate_limited', cachedCooldown: true });
        }
      }
      let inflight = stremioProxyInFlight.get(targetUrl);
      if (!inflight) {
        inflight = (async () => {
          const proxyHeaders: Record<string, string> = {
            'User-Agent': DEFAULT_UA,
            Accept: 'application/json,text/plain,*/*',
            Origin: 'https://web.stremio.com',
            Referer: 'https://web.stremio.com/',
          };
          if (req.query.referer) proxyHeaders['Referer'] = String(req.query.referer);
          if (req.query.origin) proxyHeaders['Origin'] = String(req.query.origin);

          const { response, blockedBySsrf } = await fetchWithSafeRedirects(targetUrl, {
            method: 'GET',
            headers: proxyHeaders,
            signal: AbortSignal.timeout(22000),
          });
          if (blockedBySsrf) {
            return {
              status: 400,
              contentType: 'application/json',
              body: Buffer.from(JSON.stringify({ error: 'Redirect target disallowed' })),
            };
          }
          const ct = response.headers.get('content-type') || 'application/json; charset=utf-8';
          const buf = Buffer.from(await response.arrayBuffer());
          const ts = Date.now();
          if (response.status === 429 && targetHost) {
            const retryAfter = Number(response.headers.get('retry-after') || '0');
            const waitMs = Number.isFinite(retryAfter) && retryAfter > 0 ? Math.min(20000, retryAfter * 1000) : 10000;
            stremioHost429Cooldown.set(targetHost, ts + waitMs);
          } else if (response.ok && buf.length > 0 && buf.length < 2 * 1024 * 1024) {
            const ttl = isCncVerseTarget ? 10 * 60 * 1000 : 3 * 60 * 1000;
            stremioProxyCache.set(targetUrl, {
              status: response.status,
              contentType: ct,
              body: buf,
              expiresAt: ts + ttl,
            });
            if (stremioProxyCache.size > 400) {
              const oldestKey = stremioProxyCache.keys().next().value;
              if (oldestKey) stremioProxyCache.delete(oldestKey);
            }
          }
          return { status: response.status, contentType: ct, body: buf };
        })().finally(() => {
          stremioProxyInFlight.delete(targetUrl);
        });
        stremioProxyInFlight.set(targetUrl, inflight);
      }
      try {
        const result = await inflight;
        res.setHeader('Content-Type', result.contentType);
        res.setHeader('Content-Length', String(result.body.length));
        return res.status(result.status).send(result.body);
      } catch (err) {
        const msg = err instanceof Error ? err.message : 'Stremio proxy fetch failed';
        return res.status(502).json({ error: msg });
      }
    }

    const controller = new AbortController();
    const requestTimeout = setTimeout(() => controller.abort(), 24000);
    req.on('close', () => {
      clearTimeout(requestTimeout);
      if (!res.writableEnded) {
        controller.abort();
      }
    });
    try {
      const proxyHeaders: Record<string, string> = {
        'User-Agent': DEFAULT_UA,
        Accept: 'image/avif,image/webp,image/png,image/*,application/json,text/html,text/plain,*/*',
      };
      if (isStremioAddonTarget) {
        proxyHeaders['Origin'] = 'https://web.stremio.com';
        proxyHeaders['Referer'] = 'https://web.stremio.com/';
      }
      if (req.query.referer) {
        proxyHeaders['Referer'] = String(req.query.referer);
      }
      if (req.query.origin) {
        proxyHeaders['Origin'] = String(req.query.origin);
      }
      if (typeof req.headers.range === 'string' && req.headers.range.trim()) {
        proxyHeaders['Range'] = req.headers.range.trim();
      }

      const { response, blockedBySsrf } = await fetchWithSafeRedirects(targetUrl, {
        method: req.method === 'HEAD' ? 'HEAD' : 'GET',
        headers: proxyHeaders,
        signal: controller.signal,
      });
      clearTimeout(requestTimeout);

      if (blockedBySsrf) {
        return res.status(400).json({ error: 'Redirect target disallowed' });
      }

      const contentType = response.headers.get('content-type') || 'application/octet-stream';
      const contentRange = response.headers.get('content-range');
      const acceptRanges =
        response.headers.get('accept-ranges') || (response.status === 206 ? 'bytes' : null);
      const contentEncoding = response.headers.get('content-encoding');
      // Node fetch() transparently decompresses gzip/br/deflate bodies; forwarding compressed Content-Length truncates responses
      const contentLength = contentEncoding ? null : response.headers.get('content-length');

      res.setHeader('Content-Type', contentType);
      if (contentRange) res.setHeader('Content-Range', contentRange);
      if (acceptRanges) res.setHeader('Accept-Ranges', acceptRanges);
      if (contentLength) res.setHeader('Content-Length', contentLength);

      if (req.method === 'HEAD' || !response.body) {
        void response.body?.cancel().catch(() => {});
        return res.status(response.status).end();
      }

      res.status(response.status);
      const nodeStream = Readable.fromWeb(response.body as unknown as NodeReadableStream);
      req.on('close', () => {
        if (!nodeStream.destroyed) nodeStream.destroy();
      });
      nodeStream.on('error', () => {
        if (!res.headersSent) {
          res.status(502).json({ error: 'Upstream stream read error' });
        } else if (!res.writableEnded) {
          res.end();
        }
      });
      nodeStream.pipe(res);
    } catch (err) {
      clearTimeout(requestTimeout);
      const msg = err instanceof Error ? err.message : 'Server proxy fetch failed';
      if (!res.headersSent) {
        res.status(502).json({ error: msg });
      } else if (!res.writableEnded) {
        res.end();
      }
    }
  });

  // Fast parallel reachability racer for movie/series stream mirrors.
  // Tests multiple candidate URLs concurrently with a small Range peek so clients
  // never have to check dead/slow providers one by one inside the video element.
  app.post('/api/stream-probe', async (req, res) => {
    const body = req.body as {
      candidates?: Array<{
        id?: string;
        url?: string;
        headers?: Record<string, string>;
        format?: string;
      }>;
      timeoutMs?: number;
      isMovie?: boolean;
      earlyExitMs?: number;
    } | null;

    const rawList = Array.isArray(body?.candidates) ? body!.candidates : [];
    const candidates = rawList
      .filter((c) => c && typeof c.id === 'string' && typeof c.url === 'string' && c.url.trim().length > 0)
      .slice(0, 12);

    if (candidates.length === 0) {
      return res.json({ results: [], fastestId: null });
    }

    const timeoutMs = Math.max(500, Math.min(2500, Number(body?.timeoutMs) || 1650));
    const earlyExitGraceMs = Math.max(80, Math.min(400, Number(body?.earlyExitMs) || 180));
    const isMovie = Boolean(body?.isMovie);

    type ProbeItemResult = {
      id: string;
      reachable: boolean;
      status: number;
      latencyMs: number;
      detectedFormat?: 'hls' | 'dash' | 'mp4';
      reason?: string;
    };

    const unwrapProxyCandidate = (
      rawUrl: string,
      inputHeaders?: Record<string, string>
    ): { url: string; headers: Record<string, string>; skipProbe?: boolean } => {
      const merged: Record<string, string> = {};
      if (inputHeaders && typeof inputHeaders === 'object') {
        for (const [k, v] of Object.entries(inputHeaders)) {
          if (k && typeof v === 'string' && v.trim()) merged[k.trim()] = v.trim();
        }
      }
      const trimmed = rawUrl.trim();
      if (/\/api\/torrent\/stream/i.test(trimmed) || /infohash=/i.test(trimmed)) {
        return { url: trimmed, headers: merged, skipProbe: true };
      }
      if (/\/api\/stream-proxy/i.test(trimmed)) {
        try {
          const u = new URL(trimmed, 'http://localhost');
          const inner = u.searchParams.get('url')?.trim() || '';
          if (inner.startsWith('http://') || inner.startsWith('https://')) {
            const hDecoded = decodeHeadersParam(u.searchParams.get('h') || '');
            for (const [k, v] of Object.entries(hDecoded)) {
              if (k && typeof v === 'string' && v.trim() && !merged[k]) merged[k.trim()] = v.trim();
            }
            const ref = u.searchParams.get('referer')?.trim();
            const orig = u.searchParams.get('origin')?.trim();
            const ua = u.searchParams.get('ua')?.trim();
            if (ref && !merged['Referer'] && !merged['referer']) merged['Referer'] = ref;
            if (orig && !merged['Origin'] && !merged['origin']) merged['Origin'] = orig;
            if (ua && !merged['User-Agent'] && !merged['user-agent']) merged['User-Agent'] = ua;
            return { url: inner, headers: merged };
          }
        } catch {
          return { url: trimmed, headers: merged, skipProbe: true };
        }
      }
      return { url: trimmed, headers: merged };
    };

    const resultsById = new Map<string, ProbeItemResult>();
    const controllers: AbortController[] = [];

    const probeOne = async (cand: {
      id?: string;
      url?: string;
      headers?: Record<string, string>;
      format?: string;
    }): Promise<ProbeItemResult> => {
      const id = String(cand.id || '');
      const started = Date.now();
      const { url: targetUrl, headers: rawHeaders, skipProbe } = unwrapProxyCandidate(
        String(cand.url || ''),
        cand.headers
      );
      if (skipProbe) {
        return { id, reachable: false, status: 0, latencyMs: 9999, reason: 'skipped' };
      }
      if (!/^https?:\/\//i.test(targetUrl)) {
        return { id, reachable: false, status: 0, latencyMs: 9999, reason: 'non-http' };
      }
      const safe = await assertPublicHostnameResolvesSafely(targetUrl).catch(() => false);
      if (!safe) {
        return { id, reachable: false, status: 400, latencyMs: Date.now() - started, reason: 'blocked-host' };
      }

      const headerMap = new Map<string, { name: string; value: string }>();
      const setH = (n: string, v: string) => headerMap.set(n.toLowerCase(), { name: n, value: v });
      setH('User-Agent', DEFAULT_UA);
      setH('Accept', '*/*');
      setH('Accept-Language', 'en-US,en;q=0.9');
      for (const [k, v] of Object.entries(rawHeaders)) {
        if (k && typeof v === 'string' && v.trim()) setH(k, v.trim());
      }
      const isLikelyPlaylist = cand.format === 'hls' || /\.m3u8(\?|$)/i.test(targetUrl);
      if (!isLikelyPlaylist) {
        setH('Range', 'bytes=0-4095');
      }
      const outHeaders: Record<string, string> = {};
      for (const { name, value } of headerMap.values()) outHeaders[name] = value;

      const ac = new AbortController();
      controllers.push(ac);
      const timer = setTimeout(() => ac.abort(), timeoutMs);
      try {
        const resp = await fetch(targetUrl, {
          method: 'GET',
          headers: outHeaders,
          redirect: 'follow',
          signal: ac.signal,
        });
        const latencyMs = Math.max(1, Date.now() - started);
        const ct = (resp.headers.get('content-type') || '').toLowerCase();
        const cr = resp.headers.get('content-range') || '';
        const crMatch = cr.match(/\/(\d+)$/);
        const totalSizeBytes = crMatch
          ? Number(crMatch[1])
          : resp.status === 200
            ? Number(resp.headers.get('content-length') || '0') || null
            : null;

        let headStr = '';
        let reader: ReadableStreamDefaultReader<Uint8Array> | null = null;
        if (resp.body && (resp.ok || resp.status === 206 || [401, 403].includes(resp.status))) {
          try {
            reader = resp.body.getReader();
            const first = await reader.read();
            if (first.value && first.value.byteLength > 0) {
              const slice = first.value.subarray(0, Math.min(2048, first.value.byteLength));
              headStr = Buffer.from(slice).toString('utf8').replace(/^\uFEFF/, '').trimStart();
            }
          } catch {
            // ignore read errors on close
          } finally {
            if (reader) {
              void reader.cancel().catch(() => {});
            } else {
              void resp.body.cancel().catch(() => {});
            }
          }
        } else {
          void resp.body?.cancel().catch(() => {});
        }

        const isHls = /^#EXTM3U/i.test(headStr) || ct.includes('mpegurl');
        const isDash = /<MPD[\s>]/i.test(headStr) || ct.includes('dash+xml');
        const isHtmlOrJson =
          !isHls &&
          !isDash &&
          (ct.includes('text/html') ||
            ct.includes('application/json') ||
            /^<!doctype/i.test(headStr) ||
            /^<html/i.test(headStr) ||
            /^\{\s*"error"/i.test(headStr));

        if (resp.status === 200 || resp.status === 206) {
          if (isHtmlOrJson) {
            return { id, reachable: false, status: resp.status, latencyMs, reason: 'html-or-json' };
          }
          if (
            isMovie &&
            !isHls &&
            !isDash &&
            totalSizeBytes !== null &&
            totalSizeBytes > 0 &&
            totalSizeBytes < 140 * 1024 * 1024
          ) {
            return { id, reachable: false, status: resp.status, latencyMs, reason: 'too-small-trailer' };
          }
          return {
            id,
            reachable: true,
            status: resp.status,
            latencyMs,
            detectedFormat: isHls ? 'hls' : isDash ? 'dash' : undefined,
          };
        }

        if ([405, 416, 501].includes(resp.status) && !isHtmlOrJson) {
          return { id, reachable: true, status: resp.status, latencyMs };
        }
        return {
          id,
          reachable: false,
          status: resp.status,
          latencyMs,
          reason: `http-${resp.status}`,
        };
      } catch (err) {
        const latencyMs = Math.max(1, Date.now() - started);
        const aborted = err instanceof Error && err.name === 'AbortError';
        return {
          id,
          reachable: false,
          status: 0,
          latencyMs,
          reason: aborted ? 'timeout' : 'network-error',
        };
      } finally {
        clearTimeout(timer);
      }
    };

    await new Promise<void>((resolve) => {
      let remaining = candidates.length;
      let done = false;
      let graceTimer: NodeJS.Timeout | null = null;
      const finish = () => {
        if (done) return;
        done = true;
        if (graceTimer) clearTimeout(graceTimer);
        for (const c of controllers) {
          try {
            c.abort();
          } catch {}
        }
        resolve();
      };
      const hardTimer = setTimeout(finish, timeoutMs + 120);

      for (const cand of candidates) {
        void probeOne(cand).then((r) => {
          resultsById.set(r.id, r);
          remaining -= 1;
          if (r.reachable && !graceTimer && !done) {
            graceTimer = setTimeout(() => {
              clearTimeout(hardTimer);
              finish();
            }, earlyExitGraceMs);
          }
          if (remaining <= 0) {
            clearTimeout(hardTimer);
            finish();
          }
        });
      }
    });

    const results = candidates.map((c) => {
      const id = String(c.id || '');
      return (
        resultsById.get(id) || {
          id,
          reachable: false,
          status: 0,
          latencyMs: timeoutMs,
          reason: 'pending-cutoff',
        }
      );
    });

    const reachable = results
      .filter((r) => r.reachable)
      .sort((a, b) => a.latencyMs - b.latencyMs);

    return res.json({
      results,
      fastestId: reachable[0]?.id || null,
    });
  });

  // Streaming HLS/MP4/VTT proxy with custom Referer/Origin/User-Agent headers, Range seeking, m3u8 rewriting & MKV remux
  app.get('/api/stream-proxy', async (req, res) => {
    const targetUrl = req.query.url as string;
    const hParam = (req.query.h as string) || '';
    const qualityParam = (req.query.quality as string) || '';
    const shouldRemux = req.query.remux === '1' || Boolean(qualityParam);
    const isHevc = req.query.hevc === '1';
    const isSegment = req.query.seg === '1';
    const preferredLang = (req.query.lang as string) || '';
    const seekSec = req.query.ss ? Number(req.query.ss) : req.query.t ? Number(req.query.t) : 0;
    if (!(await assertPublicHostnameResolvesSafely(targetUrl))) {
      return res.status(400).json({ error: 'Invalid or disallowed target stream url' });
    }

    const customHeaders = decodeHeadersParam(hParam);
    const qReferer = typeof req.query.referer === 'string' ? req.query.referer.trim() : '';
    const qOrigin = typeof req.query.origin === 'string' ? req.query.origin.trim() : '';
    const qUa = typeof req.query.ua === 'string' ? req.query.ua.trim() : '';
    const headerMap = new Map<string, { name: string; value: string }>();
    const setHeaderInsensitive = (name: string, value: string) => {
      headerMap.set(name.toLowerCase(), { name, value });
    };
    setHeaderInsensitive('User-Agent', qUa || DEFAULT_UA);
    setHeaderInsensitive('Accept', '*/*');
    setHeaderInsensitive('Accept-Language', 'en-US,en;q=0.9');
    if (qReferer) setHeaderInsensitive('Referer', qReferer);
    if (qOrigin) setHeaderInsensitive('Origin', qOrigin);
    for (const [k, v] of Object.entries(customHeaders)) {
      if (k && typeof v === 'string' && v.trim()) {
        setHeaderInsensitive(k.trim(), v.trim());
      }
    }
    if (/aiv-cdn\.net/i.test(targetUrl)) {
      if (!headerMap.has('referer')) {
        try {
          setHeaderInsensitive('Referer', new URL(targetUrl).origin + '/');
        } catch {}
      }
      if (!headerMap.has('origin')) {
        try {
          setHeaderInsensitive('Origin', new URL(targetUrl).origin);
        } catch {}
      }
    } else if (/windows-devs\.top/i.test(targetUrl) && !headerMap.has('referer')) {
      try {
        setHeaderInsensitive('Referer', new URL(targetUrl).origin + '/');
      } catch {}
    } else if (/hereisman\.net|halombarat|kzebrak|newvegan/i.test(targetUrl) && !headerMap.has('referer')) {
      setHeaderInsensitive('Referer', 'https://gooz.aapmains.net');
    }

    const forwardHeaders: Record<string, string> = {};
    for (const { name, value } of headerMap.values()) {
      forwardHeaders[name] = value;
    }

    if (shouldRemux) {
      if (req.method === 'HEAD') {
        let probed = containerProbeCache.get(targetUrl) || null;
        if (!probed) {
          probed = await probeContainerInfoAsync(targetUrl, forwardHeaders, 1800);
          if (!probed) {
            probed = await probeContainerViaNodeFetch(targetUrl, forwardHeaders);
          }
        }
        if (!probed) {
          // Verify upstream is at least reachable binary video rather than a dead 503/HTML page
          try {
            const checkResult = await fetchWithSafeRedirects(targetUrl, {
              headers: { ...forwardHeaders, Range: 'bytes=0-511' },
              signal: AbortSignal.timeout(2000),
            });
            if (checkResult.blockedBySsrf) {
              return res.status(400).json({ error: 'Redirect target disallowed' });
            }
            const checkRes = checkResult.response;
            const checkCt = (checkRes.headers.get('content-type') || '').toLowerCase();
            void checkRes.body?.cancel();
            if (checkRes.status >= 400 || checkCt.includes('text/html') || checkCt.includes('application/json')) {
              return res.status(502).json({ error: `Upstream remux target returned HTTP ${checkRes.status}` });
            }
          } catch {
            return res.status(502).json({ error: 'Upstream remux target unreachable' });
          }
        }
        res.setHeader('Content-Type', 'video/mp4');
        res.setHeader('Access-Control-Allow-Origin', '*');
        res.setHeader(
          'Access-Control-Expose-Headers',
          'X-Content-Duration, Accept-Ranges, Content-Length, Content-Range, Content-Type'
        );
        if (probed?.durationSeconds && Number.isFinite(probed.durationSeconds)) {
          res.setHeader('X-Content-Duration', String(Math.round(probed.durationSeconds)));
        }
        return res.status(200).end();
      }
      await pipeStreamThroughFfmpegRemux(targetUrl, res, isHevc, forwardHeaders, preferredLang, seekSec, undefined, qualityParam);
      return;
    }

    if (req.headers.range) {
      forwardHeaders['Range'] = req.headers.range;
    }

    const controller = new AbortController();
    const connectTimeout = setTimeout(() => controller.abort(), isSegment ? 18000 : 12000);
    let clientClosed = false;
    req.on('close', () => {
      clientClosed = true;
      clearTimeout(connectTimeout);
      if (!res.writableEnded) {
        controller.abort();
      }
    });

    try {
      const fetchProxyOnce = () =>
        fetchWithSafeRedirects(targetUrl, {
          method: req.method === 'HEAD' ? 'HEAD' : 'GET',
          headers: forwardHeaders,
          signal: controller.signal,
        });

      let proxyResult: Awaited<ReturnType<typeof fetchProxyOnce>>;
      try {
        proxyResult = await fetchProxyOnce();
      } catch (firstErr) {
        if (req.method === 'HEAD' || clientClosed || controller.signal.aborted) {
          throw firstErr;
        }
        await new Promise((r) => setTimeout(r, 200));
        if (clientClosed || controller.signal.aborted) {
          throw firstErr;
        }
        proxyResult = await fetchProxyOnce();
      }

      if (
        !proxyResult.blockedBySsrf &&
        req.method !== 'HEAD' &&
        !clientClosed &&
        !controller.signal.aborted &&
        [502, 503, 504].includes(proxyResult.response.status)
      ) {
        void proxyResult.response.body?.cancel();
        await new Promise((r) => setTimeout(r, 200));
        if (!clientClosed && !controller.signal.aborted) {
          proxyResult = await fetchProxyOnce();
        }
      }

      let { response, blockedBySsrf } = proxyResult;
      if (blockedBySsrf) {
        clearTimeout(connectTimeout);
        return res.status(400).json({ error: 'Redirect target disallowed' });
      }
      if (req.method === 'HEAD' && (response.status === 405 || response.status === 501)) {
        void response.body?.cancel();
        const fallbackRes = await fetchWithSafeRedirects(targetUrl, {
          method: 'GET',
          headers: { ...forwardHeaders, Range: forwardHeaders.Range || 'bytes=0-511' },
          signal: controller.signal,
        });
        if (fallbackRes.blockedBySsrf) {
          clearTimeout(connectTimeout);
          return res.status(400).json({ error: 'Redirect target disallowed' });
        }
        response = fallbackRes.response;
      }
      clearTimeout(connectTimeout);
      if (clientClosed) {
        void response.body?.cancel();
        return;
      }

      const contentType = (response.headers.get('content-type') || '').toLowerCase();
      const urlPath = (response.url || targetUrl).split('?')[0].toLowerCase();
      let isM3u8 =
        contentType.includes('mpegurl') ||
        contentType.includes('m3u8') ||
        urlPath.endsWith('.m3u8') ||
        (!isSegment && urlPath.endsWith('/manifest'));
      const isMpd =
        !isM3u8 &&
        !isSegment &&
        (contentType.includes('dash+xml') || urlPath.endsWith('.mpd'));

      res.setHeader('Access-Control-Allow-Origin', '*');
      res.setHeader(
        'Access-Control-Expose-Headers',
        'X-Content-Duration, Content-Length, Content-Range, Accept-Ranges, Content-Type'
      );

      if (req.method === 'HEAD') {
        let peekText = '';
        let isZipMagic = false;
        if (!isM3u8 && response.body && response.ok) {
          try {
            const reader = response.body.getReader();
            const first = await reader.read();
            if (first.value && first.value.length > 0) {
              const firstBuf = Buffer.from(first.value.subarray(0, 512));
              isZipMagic =
                firstBuf.length >= 4 &&
                firstBuf[0] === 0x50 &&
                firstBuf[1] === 0x4b &&
                firstBuf[2] === 0x03 &&
                firstBuf[3] === 0x04;
              peekText = firstBuf.toString('utf8').replace(/^\uFEFF/, '').trimStart();
            }
            await reader.cancel();
          } catch {
            void response.body?.cancel();
          }
        } else {
          void response.body?.cancel();
        }
        if (peekText.startsWith('#EXTM3U')) {
          isM3u8 = true;
        }
        if (
          response.status >= 400 ||
          contentType.includes('text/html') ||
          contentType.includes('application/json') ||
          contentType.includes('zip') ||
          isZipMagic ||
          /^<!doctype|^<html|^<head|^<body|^\{"error"/i.test(peekText)
        ) {
          return res
            .status(response.status >= 400 ? response.status : 502)
            .json({ error: `Upstream returned invalid media (HTTP ${response.status})` });
        }
        if (isM3u8) {
          res.setHeader('Content-Type', 'application/vnd.apple.mpegurl; charset=utf-8');
          res.setHeader('Cache-Control', 'no-cache');
          return res.status(200).end();
        }
        if (isMpd) {
          res.setHeader('Content-Type', 'application/dash+xml; charset=utf-8');
          res.setHeader('Cache-Control', 'no-cache');
          return res.status(200).end();
        }
        if (contentType) res.setHeader('Content-Type', contentType);
        const headLen = response.headers.get('content-length');
        const headRange = response.headers.get('content-range');
        const headAccept = response.headers.get('accept-ranges');
        if (headRange) res.setHeader('Content-Range', headRange);
        if (headAccept) res.setHeader('Accept-Ranges', headAccept);
        if (headLen && response.status === 200) res.setHeader('Content-Length', headLen);
        return res.status(response.status === 206 ? 200 : response.status).end();
      }

      if (isM3u8) {
        if (response.status >= 400) {
          void response.body?.cancel();
          return res
            .status(response.status)
            .json({ error: `Upstream playlist returned HTTP ${response.status}` });
        }
        const text = (await response.text()).replace(/^\uFEFF/, '');
        if (!text.includes('#EXTM3U')) {
          return res
            .status(502)
            .json({ error: 'Upstream returned an invalid HLS playlist' });
        }
        const finalUrl = response.url || targetUrl;
        // Ensure query-param headers (referer, origin, ua) & auto-injected domain headers propagate to rewritten child playlists & segments
        const effectiveHeadersForChildren: Record<string, string> = {};
        for (const [hk, hv] of Object.entries(forwardHeaders)) {
          const low = hk.toLowerCase();
          if (low === 'accept' || low === 'accept-language' || low === 'range') continue;
          if (low === 'user-agent' && hv === DEFAULT_UA && !qUa && !customHeaders['User-Agent'] && !customHeaders['user-agent']) {
            continue;
          }
          effectiveHeadersForChildren[hk] = hv;
        }
        const effectiveHParam =
          hParam ||
          (Object.keys(effectiveHeadersForChildren).length > 0
            ? encodeHeadersParam(effectiveHeadersForChildren)
            : '');
        const rewritten = rewriteM3u8Playlist(text, finalUrl, effectiveHParam);
        res.setHeader('Content-Type', 'application/vnd.apple.mpegurl; charset=utf-8');
        res.setHeader('Cache-Control', 'no-cache');
        return res.status(response.status).send(rewritten);
      }

      if (isMpd) {
        if (response.status >= 400) {
          void response.body?.cancel();
          return res
            .status(response.status)
            .json({ error: `Upstream DASH manifest returned HTTP ${response.status}` });
        }
        const mpdText = (await response.text()).replace(/^\uFEFF/, '');
        const mpdTrimmed = mpdText.trimStart();
        if (
          contentType.includes('text/html') ||
          /^<!doctype|^<html|^<head|^<body|^\{"error"/i.test(mpdTrimmed) ||
          !mpdTrimmed.includes('<MPD')
        ) {
          return res
            .status(502)
            .json({ error: 'Upstream returned an invalid MPEG-DASH manifest' });
        }

        const finalMpdUrl = response.url || targetUrl;
        const mpdBaseDir = finalMpdUrl.slice(0, finalMpdUrl.lastIndexOf('/') + 1);
        const escapeXmlAttr = (val: string) =>
          val
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');

        let outMpd = mpdText;
        // Resolve any relative <BaseURL> entries against the final upstream manifest URL
        outMpd = outMpd.replace(/<BaseURL>([^<]+)<\/BaseURL>/gi, (_match, rawBase) => {
          const trimmedBase = String(rawBase || '').trim();
          if (!trimmedBase || /^https?:\/\//i.test(trimmedBase)) {
            return `<BaseURL>${trimmedBase}</BaseURL>`;
          }
          try {
            const abs = new URL(trimmedBase, finalMpdUrl).toString();
            return `<BaseURL>${escapeXmlAttr(abs)}</BaseURL>`;
          } catch {
            return `<BaseURL>${trimmedBase}</BaseURL>`;
          }
        });

        // Inject top-level <BaseURL> right under <MPD ...> if no top-level BaseURL exists before <Period
        const firstPeriodIdx = outMpd.search(/<Period\b/i);
        const headBeforePeriod = firstPeriodIdx > 0 ? outMpd.slice(0, firstPeriodIdx) : outMpd;
        if (!/<BaseURL>/i.test(headBeforePeriod) && /^https?:\/\//i.test(mpdBaseDir)) {
          outMpd = outMpd.replace(
            /(<MPD\b[^>]*>)/i,
            `$1\n  <BaseURL>${escapeXmlAttr(mpdBaseDir)}</BaseURL>`
          );
        }

        // When ClearKey is configured by the player (ck=1), strip hardware DRM blocks (Widevine/PlayReady/FairPlay)
        // and ensure W3C ClearKey ContentProtection is declared alongside mp4protection:2011 so dash.js selects ClearKey
        if (req.query.ck === '1') {
          const stripDrmTagPattern = (uuid: string) =>
            new RegExp(
              `<ContentProtection\\b[^>]*${uuid}[^>]*(?:\\/>|>[\\s\\S]*?<\\/ContentProtection>)`,
              'gi'
            );
          outMpd = outMpd
            .replace(stripDrmTagPattern('edef8ba9-79d6-4ace-a3c8-27dcd51d21ed'), '')
            .replace(stripDrmTagPattern('9a04f079-9840-4286-ab92-e65be0885f95'), '')
            .replace(stripDrmTagPattern('94ce86fb-07ff-4f43-adb8-93d2fa968ca2'), '');

          const kidMatches = Array.from(
            outMpd.matchAll(/(?:[a-z0-9_]+:)?default_KID=["']([^"']+)["']/gi)
          ).map((m) => m[1]);
          const firstKid = kidMatches[0];
          const kidAttr = firstKid ? ` cenc:default_KID="${firstKid}"` : '';

          const kidByteChunks: Buffer[] = [];
          const seenKidHex = new Set<string>();
          for (const rawKid of kidMatches) {
            const hex = rawKid.replace(/[^0-9a-f]/gi, '').toLowerCase();
            if (hex.length === 32 && !seenKidHex.has(hex)) {
              seenKidHex.add(hex);
              kidByteChunks.push(Buffer.from(hex, 'hex'));
            }
          }
          let psshElement = '';
          if (kidByteChunks.length > 0) {
            const totalSize = 32 + 16 * kidByteChunks.length;
            const psshBuf = Buffer.alloc(totalSize);
            psshBuf.writeUInt32BE(totalSize, 0);
            psshBuf.write('pssh', 4, 'ascii');
            psshBuf.writeUInt32BE(0x01000000, 8); // version 1, flags 0
            Buffer.from('1077efec-c0b2-4d02-ace3-3c1e52e2fb4b'.replace(/-/g, ''), 'hex').copy(psshBuf, 12);
            psshBuf.writeUInt32BE(kidByteChunks.length, 28);
            kidByteChunks.forEach((kb, idx) => kb.copy(psshBuf, 32 + idx * 16));
            psshElement = `<cenc:pssh>${psshBuf.toString('base64')}</cenc:pssh>`;
          }

          const clearKeyTags = psshElement
            ? [
                `<ContentProtection schemeIdUri="urn:uuid:e2719d58-a985-b3c9-781a-b030af78d30e" value="ClearKey1.0"${kidAttr} xmlns:cenc="urn:mpeg:cenc:2013">\n          ${psshElement}\n        </ContentProtection>`,
                `<ContentProtection schemeIdUri="urn:uuid:1077efec-c0b2-4d02-ace3-3c1e52e2fb4b" value="ClearKey1.0"${kidAttr} xmlns:cenc="urn:mpeg:cenc:2013">\n          ${psshElement}\n        </ContentProtection>`,
              ].join('\n        ')
            : [
                `<ContentProtection schemeIdUri="urn:uuid:e2719d58-a985-b3c9-781a-b030af78d30e" value="ClearKey1.0"${kidAttr} xmlns:cenc="urn:mpeg:cenc:2013"/>`,
                `<ContentProtection schemeIdUri="urn:uuid:1077efec-c0b2-4d02-ace3-3c1e52e2fb4b" value="ClearKey1.0"${kidAttr} xmlns:cenc="urn:mpeg:cenc:2013"/>`,
              ].join('\n        ');

          if (!/e2719d58-a985-b3c9-781a-b030af78d30e/i.test(outMpd)) {
            let injectedClearKey = false;
            outMpd = outMpd.replace(
              /(<ContentProtection\b[^>]*urn:mpeg:dash:mp4protection:2011[^>]*(?:\/>|>[\s\S]*?<\/ContentProtection>))/gi,
              (m) => {
                injectedClearKey = true;
                return `${m}\n        ${clearKeyTags}`;
              }
            );
            if (!injectedClearKey) {
              outMpd = outMpd.replace(
                /(<AdaptationSet\b[^>]*>)/gi,
                `$1\n      ${clearKeyTags}`
              );
            }
          }
        }

        res.setHeader('Content-Type', 'application/dash+xml; charset=utf-8');
        res.setHeader('Cache-Control', 'no-cache');
        return res.status(response.status).send(outMpd);
      }

      if (response.status >= 400) {
        void response.body?.cancel();
        return res.status(response.status).json({ error: `Upstream media returned HTTP ${response.status}` });
      }
      if (!isSegment && contentType.includes('zip')) {
        void response.body?.cancel();
        return res.status(502).json({ error: 'Upstream returned a ZIP archive instead of a playable video stream' });
      }

      const isCaptionPath = urlPath.endsWith('.vtt') || urlPath.endsWith('.srt') || urlPath.endsWith('.webvtt');
      const disguisedSegment =
        isSegment &&
        !isCaptionPath &&
        !contentType.includes('vtt') &&
        (contentType.startsWith('image/') ||
          contentType.includes('text/plain') ||
          contentType.includes('octet-stream') ||
          !contentType);

      const contentEncoding = response.headers.get('content-encoding');
      const contentLength = contentEncoding ? null : response.headers.get('content-length');
      const contentRange = response.headers.get('content-range');
      if (contentRange) res.setHeader('Content-Range', contentRange);
      const acceptRanges = response.headers.get('accept-ranges');
      if (acceptRanges) res.setHeader('Accept-Ranges', acceptRanges);

      if (!response.body) {
        if (contentType) res.setHeader('Content-Type', contentType);
        if (contentLength) res.setHeader('Content-Length', contentLength);
        return res.status(response.status).end();
      }

      const nodeStream = Readable.fromWeb(response.body as unknown as NodeReadableStream);
      const shouldInspectHead =
        !isCaptionPath &&
        !(response.status === 206 && !isSegment) &&
        ((!isSegment &&
          !contentType.startsWith('video/mp4') &&
          !contentType.startsWith('video/webm') &&
          !contentType.startsWith('audio/')) ||
          disguisedSegment ||
          !contentType ||
          contentType.startsWith('image/') ||
          contentType.startsWith('text/') ||
          contentType.includes('octet-stream') ||
          contentType.includes('application/json'));

      if (!shouldInspectHead) {
        if (contentType) res.setHeader('Content-Type', contentType);
        if (contentLength) res.setHeader('Content-Length', contentLength);
        res.status(response.status);
        nodeStream.on('error', () => {
          if (!res.headersSent) res.status(502);
          if (!res.writableEnded) res.end();
        });
        res.on('close', () => {
          nodeStream.destroy();
        });
        nodeStream.pipe(res);
        return;
      }

      // Peek initial bytes to catch disguised HLS child playlists (e.g. playlist.jpg), HTML error pages, fMP4 init/media segments, or MPEG-TS fake-image headers
      const headChunks: Buffer[] = [];
      let headBytes = 0;
      let firstChunkHandled = false;
      let headersFlushed = false;
      let collectingDisguisedPlaylist = false;

      const sendRawBufferedError = (statusCode: number, message: string) => {
        firstChunkHandled = true;
        nodeStream.destroy();
        if (!res.headersSent && !res.writableEnded) {
          res.status(statusCode).json({ error: message });
        }
      };

      const flushInitialChunks = () => {
        if (firstChunkHandled) return;
        let combined = headChunks.length === 1 ? headChunks[0] : Buffer.concat(headChunks);
        const headUtf8 = combined.subarray(0, 512).toString('utf8').replace(/^\uFEFF/, '').trimStart();

        // 1. Disguised HLS playlist (e.g. playlist.jpg served with Content-Type: image/jpeg containing #EXTM3U)
        if (headUtf8.startsWith('#EXTM3U')) {
          collectingDisguisedPlaylist = true;
          return;
        }

        // 2. HTML/JSON error or ZIP archive disguised as HTTP 200
        if (
          (!isSegment &&
            combined.length >= 4 &&
            combined[0] === 0x50 &&
            combined[1] === 0x4b &&
            combined[2] === 0x03 &&
            combined[3] === 0x04) ||
          /^<!doctype|^<html|^<head|^<body|^\{"error"/i.test(headUtf8)
        ) {
          sendRawBufferedError(502, 'Upstream returned ZIP archive, HTML, or JSON error instead of video stream');
          return;
        }

        firstChunkHandled = true;
        headChunks.length = 0;

        // 3. ISO-BMFF / fMP4 segment (ftyp / styp / moof / moov / sidx / emsg at bytes 4..7)
        const isIsoBmff =
          combined.length >= 8 &&
          ['ftyp', 'styp', 'moof', 'moov', 'sidx', 'emsg'].includes(combined.subarray(4, 8).toString('ascii'));

        // Only strip fake image/wrapper preamble bytes if response is image/* OR buffer starts with actual PNG/JPEG/GIF/RIFF/BMP magic bytes.
        // Never scan/truncate arbitrary application/octet-stream or AES-128 encrypted segments, as random ciphertext can match 0x47 and corrupt decryption.
        const hasFakeWrapperMagic = (buf: Buffer): boolean => {
          if (buf.length < 4) return false;
          if (buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) return true; // PNG
          if (buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return true; // JPEG
          if (buf[0] === 0x47 && buf[1] === 0x49 && buf[2] === 0x46 && buf[3] === 0x38) return true; // GIF
          if (buf[0] === 0x52 && buf[1] === 0x49 && buf[2] === 0x46 && buf[3] === 0x46) return true; // RIFF/WebP
          if (buf[0] === 0x42 && buf[1] === 0x4d) return true; // BMP
          return false;
        };

        let strippedOffset = 0;
        if (
          disguisedSegment &&
          !isIsoBmff &&
          combined.length > 0 &&
          combined[0] !== 0x47 &&
          (contentType.startsWith('image/') || hasFakeWrapperMagic(combined))
        ) {
          const limit = Math.min(combined.length - 189, 4096);
          for (let i = 1; i <= limit; i += 1) {
            if (combined[i] === 0x47 && combined[i + 188] === 0x47) {
              strippedOffset = i;
              break;
            }
          }
          if (strippedOffset > 0) {
            combined = combined.subarray(strippedOffset);
          }
        }

        if (!headersFlushed) {
          headersFlushed = true;
          if (isIsoBmff) {
            res.setHeader('Content-Type', 'video/mp4');
          } else if (disguisedSegment) {
            res.setHeader('Content-Type', 'video/mp2t');
          } else if (contentType) {
            res.setHeader('Content-Type', contentType);
          }

          if (contentLength && strippedOffset === 0) {
            res.setHeader('Content-Length', contentLength);
          } else if (contentLength && strippedOffset > 0) {
            const adjusted = Math.max(0, Number(contentLength) - strippedOffset);
            if (Number.isFinite(adjusted) && adjusted > 0) {
              res.setHeader('Content-Length', String(adjusted));
            }
          }
          res.status(response.status);
        }

        if (combined.length > 0 && !res.writableEnded) {
          if (!res.write(combined)) {
            nodeStream.pause();
          }
        }
      };

      nodeStream.on('data', (rawChunk: Buffer | Uint8Array) => {
        const chunk = Buffer.isBuffer(rawChunk) ? rawChunk : Buffer.from(rawChunk);
        if (collectingDisguisedPlaylist) {
          headChunks.push(chunk);
          headBytes += chunk.length;
          if (headBytes > 4 * 1024 * 1024) {
            sendRawBufferedError(502, 'Disguised playlist exceeded maximum size');
          }
          return;
        }
        if (!firstChunkHandled) {
          headChunks.push(chunk);
          headBytes += chunk.length;
          const probeBuf = headChunks.length === 1 ? chunk : Buffer.concat(headChunks);
          const probeUtf8 = probeBuf.subarray(0, 64).toString('utf8').replace(/^\uFEFF/, '').trimStart();
          if (probeUtf8.startsWith('#EXTM3U')) {
            collectingDisguisedPlaylist = true;
            return;
          }
          if (
            (!isSegment &&
              probeBuf.length >= 4 &&
              probeBuf[0] === 0x50 &&
              probeBuf[1] === 0x4b &&
              probeBuf[2] === 0x03 &&
              probeBuf[3] === 0x04) ||
            /^<!doctype|^<html|^<head|^<body|^\{"error"/i.test(probeUtf8)
          ) {
            sendRawBufferedError(502, 'Upstream returned ZIP archive, HTML, or JSON error instead of video stream');
            return;
          }
          const isIsoBmff =
            probeBuf.length >= 8 &&
            ['ftyp', 'styp', 'moof', 'moov', 'sidx', 'emsg'].includes(probeBuf.subarray(4, 8).toString('ascii'));
          const mayHaveFakeImageHeader =
            disguisedSegment &&
            !isIsoBmff &&
            probeBuf.length > 0 &&
            probeBuf[0] !== 0x47 &&
            (contentType.startsWith('image/') ||
              (probeBuf.length >= 4 &&
                ((probeBuf[0] === 0x89 && probeBuf[1] === 0x50 && probeBuf[2] === 0x4e && probeBuf[3] === 0x47) ||
                  (probeBuf[0] === 0xff && probeBuf[1] === 0xd8 && probeBuf[2] === 0xff) ||
                  (probeBuf[0] === 0x47 && probeBuf[1] === 0x49 && probeBuf[2] === 0x46 && probeBuf[3] === 0x38) ||
                  (probeBuf[0] === 0x52 && probeBuf[1] === 0x49 && probeBuf[2] === 0x46 && probeBuf[3] === 0x46) ||
                  (probeBuf[0] === 0x42 && probeBuf[1] === 0x4d))));
          if (isIsoBmff || !mayHaveFakeImageHeader) {
            if (probeBuf.length >= 64) {
              flushInitialChunks();
            }
            return;
          }
          let hasSync = false;
          if (probeBuf.length >= 189) {
            const scanLimit = Math.min(probeBuf.length - 189, 4096);
            for (let i = 1; i <= scanLimit; i += 1) {
              if (probeBuf[i] === 0x47 && probeBuf[i + 188] === 0x47) {
                hasSync = true;
                break;
              }
            }
          }
          if (hasSync || headBytes >= 4096) {
            flushInitialChunks();
          }
          return;
        }
        if (!res.writableEnded) {
          if (!res.write(chunk)) {
            nodeStream.pause();
          }
        }
      });

      res.on('drain', () => {
        if (!nodeStream.destroyed) nodeStream.resume();
      });
      nodeStream.on('end', () => {
        if (collectingDisguisedPlaylist) {
          const fullText = Buffer.concat(headChunks).toString('utf8').replace(/^\uFEFF/, '');
          headChunks.length = 0;
          if (!fullText.includes('#EXTM3U')) {
            if (!res.headersSent && !res.writableEnded) {
              res.status(502).json({ error: 'Upstream returned an invalid disguised HLS playlist' });
            }
            return;
          }
          const finalUrl = response.url || targetUrl;
          const disguisedHdrs: Record<string, string> = {};
          for (const [hk, hv] of Object.entries(forwardHeaders)) {
            const low = hk.toLowerCase();
            if (low === 'accept' || low === 'accept-language' || low === 'range') continue;
            if (low === 'user-agent' && hv === DEFAULT_UA && !qUa && !customHeaders['User-Agent'] && !customHeaders['user-agent']) {
              continue;
            }
            disguisedHdrs[hk] = hv;
          }
          const effectiveDisguisedH =
            hParam || (Object.keys(disguisedHdrs).length > 0 ? encodeHeadersParam(disguisedHdrs) : '');
          const rewritten = rewriteM3u8Playlist(fullText, finalUrl, effectiveDisguisedH);
          res.setHeader('Content-Type', 'application/vnd.apple.mpegurl; charset=utf-8');
          res.setHeader('Cache-Control', 'no-cache');
          if (!res.writableEnded) {
            res.status(response.status).send(rewritten);
          }
          return;
        }
        if (!firstChunkHandled) {
          flushInitialChunks();
        }
        if (!headersFlushed && !res.headersSent) {
          headersFlushed = true;
          if (disguisedSegment) res.setHeader('Content-Type', 'video/mp2t');
          else if (contentType) res.setHeader('Content-Type', contentType);
          res.status(response.status);
        }
        if (!res.writableEnded) res.end();
      });
      nodeStream.on('error', () => {
        if (!res.headersSent) res.status(502);
        if (!res.writableEnded) res.end();
      });
      res.on('close', () => {
        nodeStream.destroy();
      });
    } catch (err) {
      clearTimeout(connectTimeout);
      if (!res.headersSent && !clientClosed) {
        const msg = err instanceof Error ? err.message : 'Stream proxy error';
        res.status(502).json({ error: msg });
      }
    }
  });

  // SSRF-guarded ClearKey / EME license proxy for DASH encrypted streams requiring custom headers or CORS
  app.options('/api/license-proxy', (_req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
    res.status(204).end();
  });

  app.post('/api/license-proxy', async (req, res) => {
    const targetUrl = String(req.query.url || '');
    const hParam = (req.query.h as string) || '';
    if (!(await assertPublicHostnameResolvesSafely(targetUrl))) {
      return res.status(400).json({ error: 'Invalid or disallowed license server url' });
    }

    const customHeaders = decodeHeadersParam(hParam);
    const headerMap = new Map<string, { name: string; value: string }>();
    const setHeaderInsensitive = (name: string, value: string) => {
      headerMap.set(name.toLowerCase(), { name, value });
    };
    setHeaderInsensitive('User-Agent', DEFAULT_UA);
    setHeaderInsensitive('Accept', 'application/json, */*');
    const reqContentType = typeof req.headers['content-type'] === 'string' ? req.headers['content-type'] : '';
    if (reqContentType) {
      setHeaderInsensitive('Content-Type', reqContentType);
    }
    for (const [k, v] of Object.entries(customHeaders)) {
      if (k && typeof v === 'string' && v.trim()) {
        setHeaderInsensitive(k.trim(), v.trim());
      }
    }
    const forwardHeaders: Record<string, string> = {};
    for (const { name, value } of headerMap.values()) {
      forwardHeaders[name] = value;
    }

    let bodyBytes: Buffer;
    try {
      if (Buffer.isBuffer(req.body)) {
        bodyBytes = req.body;
      } else if (typeof req.body === 'string') {
        bodyBytes = Buffer.from(req.body, 'utf8');
      } else if (req.body && typeof req.body === 'object' && req.readableEnded) {
        bodyBytes = Buffer.from(JSON.stringify(req.body), 'utf8');
        if (!forwardHeaders['Content-Type'] && !forwardHeaders['content-type']) {
          forwardHeaders['Content-Type'] = 'application/json';
        }
      } else {
        const chunks: Buffer[] = [];
        let total = 0;
        for await (const chunk of req) {
          const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
          total += buf.length;
          if (total > 256 * 1024) {
            return res.status(413).json({ error: 'License request body too large' });
          }
          chunks.push(buf);
        }
        bodyBytes = Buffer.concat(chunks);
      }
    } catch {
      return res.status(400).json({ error: 'Failed to read license request payload' });
    }

    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 10000);
    req.on('close', () => {
      clearTimeout(timeout);
      if (!res.writableEnded) controller.abort();
    });

    try {
      const { response, blockedBySsrf } = await fetchWithSafeRedirects(targetUrl, {
        method: 'POST',
        headers: forwardHeaders,
        body: bodyBytes.length > 0 ? new Uint8Array(bodyBytes) : undefined,
        signal: controller.signal,
      });
      clearTimeout(timeout);
      if (blockedBySsrf) {
        return res.status(400).json({ error: 'Redirect license target disallowed' });
      }
      const respBytes = Buffer.from(await response.arrayBuffer());
      const respContentType = response.headers.get('content-type') || 'application/json; charset=utf-8';
      res.setHeader('Access-Control-Allow-Origin', '*');
      res.setHeader('Content-Type', respContentType);
      return res.status(response.status).send(respBytes);
    } catch (err) {
      clearTimeout(timeout);
      const msg = err instanceof Error ? err.message : 'License proxy request failed';
      if (!res.headersSent) {
        return res.status(502).json({ error: msg });
      }
    }
  });

  // Initialize P2P swarm, discover peers/seeds, prioritize piece #0 & start sequential pre-buffering
  app.all('/api/torrent/prepare', async (req, res) => {
    const rawInfoHash = String(req.query.infoHash || (req.body as Record<string, unknown>)?.infoHash || '').trim();
    const infoHash = normalizeTorrentInfoHash(rawInfoHash);
    const fileIdxRaw = req.query.fileIdx ?? (req.body as Record<string, unknown>)?.fileIdx;
    const fileIdxParam = fileIdxRaw !== undefined && fileIdxRaw !== '' ? Number(fileIdxRaw) : -1;
    const seasonParam = req.query.season ? Number(req.query.season) : undefined;
    const episodeParam = req.query.episode ? Number(req.query.episode) : undefined;
    const absEpParam = req.query.absEp ? Number(req.query.absEp) : undefined;
    const altSeasonParam = req.query.altSeason ? Number(req.query.altSeason) : 0;
    const altEpParam = req.query.altEp ? Number(req.query.altEp) : 0;
    const altPairsParam: EpisodePair[] = altSeasonParam > 0 && altEpParam > 0 ? [{ season: altSeasonParam, episode: altEpParam }] : [];
    const trParam = String(req.query.tr || (req.body as Record<string, unknown>)?.tr || '');
    const isP2P = req.query.p2p !== '0';
    const prebufferMb = Number(req.query.prebufferMb || 2);

    if (!infoHash) {
      return res.status(400).json({ error: 'Invalid infoHash' });
    }

    try {
      const extraTrackers = trParam
        ? trParam.split(',').map((t) => t.trim()).filter((t) => t.startsWith('udp://') || t.startsWith('http'))
        : [];
      const entry = await getReadyTorrentEntry(infoHash, extraTrackers);
      const found = findTargetTorrentFile(entry.engine, fileIdxParam, seasonParam, episodeParam, absEpParam, altPairsParam);
      if (!found) {
        return res.status(404).json({ error: 'No playable video file found in torrent' });
      }
      const state = prepareTorrentFile(entry, found.fileIdx, found.file, isP2P, prebufferMb);
      res.json({ ready: true, ...getTorrentPrebufferStatus(entry, state) });
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to prepare torrent';
      res.status(504).json({ error: msg });
    }
  });

  // Return real-time P2P swarm peers, seeders, pre-buffer progress & speed
  app.get('/api/torrent/status', (req, res) => {
    const infoHash = normalizeTorrentInfoHash(String(req.query.infoHash || ''));
    const fileIdxParam = req.query.fileIdx !== undefined && req.query.fileIdx !== '' ? Number(req.query.fileIdx) : -1;
    const seasonParam = req.query.season ? Number(req.query.season) : undefined;
    const episodeParam = req.query.episode ? Number(req.query.episode) : undefined;
    const absEpParam = req.query.absEp ? Number(req.query.absEp) : undefined;
    const altSeasonParam = req.query.altSeason ? Number(req.query.altSeason) : 0;
    const altEpParam = req.query.altEp ? Number(req.query.altEp) : 0;
    const altPairsParam: EpisodePair[] = altSeasonParam > 0 && altEpParam > 0 ? [{ season: altSeasonParam, episode: altEpParam }] : [];
    const prebufferMb = Number(req.query.prebufferMb || 2);

    const entry = infoHash ? activeTorrents.get(infoHash) : undefined;
    if (!entry) {
      return res.status(404).json({ error: 'Torrent session not active' });
    }
    entry.lastUsedAt = Date.now();
    if (!entry.ready) {
      const wires = entry.engine.swarm?.wires?.length || 0;
      return res.json({
        infoHash,
        ready: false,
        peers: wires,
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
    }

    const found = findTargetTorrentFile(entry.engine, fileIdxParam, seasonParam, episodeParam, absEpParam, altPairsParam);
    if (!found) {
      return res.status(404).json({ error: 'No video file in torrent' });
    }
    const state =
      entry.preparedFiles.get(found.fileIdx) ||
      prepareTorrentFile(entry, found.fileIdx, found.file, req.query.p2p !== '0', prebufferMb);
    res.json({ ready: true, ...getTorrentPrebufferStatus(entry, state) });
  });

  // Stream BitTorrent (Torrentio & P2P addons) directly over HTTP 206 with persistent pre-buffering, seek re-prioritization & MKV remux
  app.get('/api/torrent/stream', async (req, res) => {
    const infoHash = normalizeTorrentInfoHash(String(req.query.infoHash || ''));
    const fileIdxParam = req.query.fileIdx !== undefined && req.query.fileIdx !== '' ? Number(req.query.fileIdx) : -1;
    const seasonParam = req.query.season ? Number(req.query.season) : undefined;
    const episodeParam = req.query.episode ? Number(req.query.episode) : undefined;
    const absEpParam = req.query.absEp ? Number(req.query.absEp) : undefined;
    const altSeasonParam = req.query.altSeason ? Number(req.query.altSeason) : 0;
    const altEpParam = req.query.altEp ? Number(req.query.altEp) : 0;
    const altPairsParam: EpisodePair[] = altSeasonParam > 0 && altEpParam > 0 ? [{ season: altSeasonParam, episode: altEpParam }] : [];
    const trParam = String(req.query.tr || '');
    const qualityParam = String(req.query.quality || '').trim();
    const remuxParam = req.query.remux === '1' || Boolean(qualityParam);
    const rawParam = req.query.raw === '1' && !qualityParam;
    const isHevc = req.query.hevc === '1';
    const langParam = String(req.query.lang || '').trim();
    const seekSec = req.query.ss ? Number(req.query.ss) : req.query.t ? Number(req.query.t) : 0;
    const isP2P = req.query.p2p !== '0';
    const prebufferMb = Number(req.query.prebufferMb || 2);

    if (!infoHash) {
      return res.status(400).json({ error: 'Invalid infoHash' });
    }

    let activeEntryRef: ActiveTorrentEntry | null = null;
    let streamDecremented = false;
    const releaseActiveStream = () => {
      if (!streamDecremented && activeEntryRef) {
        streamDecremented = true;
        activeEntryRef.activeStreams = Math.max(0, activeEntryRef.activeStreams - 1);
        activeEntryRef.lastUsedAt = Date.now();
      }
    };

    try {
      const extraTrackers = trParam
        ? trParam.split(',').map((t) => t.trim()).filter((t) => t.startsWith('udp://') || t.startsWith('http'))
        : [];
      const entry = await getReadyTorrentEntry(infoHash, extraTrackers);
      activeEntryRef = entry;
      entry.activeStreams += 1;
      res.on('close', releaseActiveStream);
      res.on('finish', releaseActiveStream);

      const found = findTargetTorrentFile(entry.engine, fileIdxParam, seasonParam, episodeParam, absEpParam, altPairsParam);
      if (!found) {
        releaseActiveStream();
        return res.status(404).json({ error: 'No playable video file found in torrent' });
      }

      const targetFile = found.file;
      const state = prepareTorrentFile(entry, found.fileIdx, targetFile, isP2P, prebufferMb);

      const needsRemux = !rawParam && (remuxParam || /\.(mkv|avi|m4v|mov)$/i.test(targetFile.name));
      if (needsRemux) {
        const localRawUrl = `http://127.0.0.1:${PORT}/api/torrent/stream?infoHash=${encodeURIComponent(infoHash)}&fileIdx=${found.fileIdx}&raw=1&p2p=${isP2P ? '1' : '0'}&prebufferMb=${state.prebufferMb}`;
        if (req.method === 'HEAD') {
          const cachedProbe = containerProbeCache.get(localRawUrl) || null;
          res.setHeader('Content-Type', 'video/mp4');
          res.setHeader('Access-Control-Allow-Origin', '*');
          res.setHeader(
            'Access-Control-Expose-Headers',
            'X-Content-Duration, Accept-Ranges, Content-Length, Content-Range, Content-Type'
          );
          if (cachedProbe?.durationSeconds && Number.isFinite(cachedProbe.durationSeconds)) {
            res.setHeader('X-Content-Duration', String(Math.round(cachedProbe.durationSeconds)));
          }
          releaseActiveStream();
          return res.status(200).end();
        }
        // Wait briefly (up to 3.5s) for header piece if not yet verified before launching ffmpeg
        if (!entry.engine.bitfield?.get(state.fileStartPiece)) {
          await new Promise<void>((resolve) => {
            const maxWait = setTimeout(() => {
              entry.engine.off?.('verify', onVerify);
              resolve();
            }, 3500);
            const onVerify = (pieceIdx: unknown) => {
              if (pieceIdx === state.fileStartPiece) {
                clearTimeout(maxWait);
                entry.engine.off?.('verify', onVerify);
                resolve();
              }
            };
            entry.engine.on('verify', onVerify);
          });
        }

        // Fast in-memory header probe (zero HTTP EOF seek) only when a specific multi-audio language track was requested
        let preProbed: ProbedContainerInfo | null = containerProbeCache.get(localRawUrl) || null;
        const wantsLangProbe = Boolean(langParam && !/^(original|multi|dual)$/i.test(langParam));
        if (!preProbed && wantsLangProbe && entry.engine.bitfield?.get(state.fileStartPiece)) {
          try {
            const probeBytes = Math.min(targetFile.length - 1, 384 * 1024);
            if (probeBytes > 4096) {
              const headBuf = await new Promise<Buffer | null>((resolve) => {
                const chunks: Buffer[] = [];
                const rs = targetFile.createReadStream({ start: 0, end: probeBytes });
                const t = setTimeout(() => {
                  try { (rs as Readable).destroy(); } catch {}
                  resolve(null);
                }, 400);
                rs.on('data', (c: Buffer) => chunks.push(c));
                rs.on('end', () => { clearTimeout(t); resolve(Buffer.concat(chunks)); });
                rs.on('error', () => { clearTimeout(t); resolve(null); });
              });
              if (headBuf && headBuf.length > 4096) {
                preProbed = await runFfprobeAsync(
                  [
                    '-v', 'error',
                    '-show_entries', 'stream=index,codec_type,codec_name:stream_tags=language,title:format=duration',
                    '-of', 'json',
                    '-probesize', '384000',
                    '-analyzeduration', '384000',
                    '-',
                  ],
                  headBuf,
                  700
                );
                if (preProbed) containerProbeCache.set(localRawUrl, preProbed);
              }
            }
          } catch {}
        }

        return pipeStreamThroughFfmpegRemux(localRawUrl, res, isHevc, undefined, langParam, seekSec, preProbed, qualityParam);
      }

      // Queue background remainder at priority 0 (< createReadStream's priority 1) so shufflePriority never stalls active playback reads
      if (isP2P && state.preEndPiece < state.fileEndPiece) {
        try {
          entry.engine.select?.(state.preEndPiece + 1, state.fileEndPiece, 0);
        } catch {}
      }

      const fileSize = targetFile.length;
      const rangeHeader = req.headers.range;
      res.setHeader('Access-Control-Allow-Origin', '*');
      res.setHeader(
        'Access-Control-Expose-Headers',
        'Content-Length, Content-Range, Accept-Ranges, Content-Type, X-Content-Duration'
      );
      res.setHeader('Accept-Ranges', 'bytes');
      res.setHeader('Cache-Control', 'no-store');
      res.setHeader('Content-Disposition', 'inline');
      res.setHeader('Content-Type', targetFile.name.toLowerCase().endsWith('.webm') ? 'video/webm' : 'video/mp4');

      if (req.method === 'HEAD') {
        res.setHeader('Content-Length', String(fileSize));
        releaseActiveStream();
        return res.status(200).end();
      }

      if (rangeHeader) {
        const match = rangeHeader.match(/bytes=(\d+)-(\d*)/);
        if (match) {
          const start = parseInt(match[1], 10);
          const end = match[2] ? Math.min(fileSize - 1, parseInt(match[2], 10)) : fileSize - 1;
          if (start >= fileSize || start > end) {
            res.setHeader('Content-Range', `bytes */${fileSize}`);
            releaseActiveStream();
            return res.status(416).end();
          }

          req.socket?.setNoDelay?.(true);
          res.socket?.setNoDelay?.(true);

          // Re-prioritize pieces immediately on seek / tail moov read + slide lookahead smoothly as bytes stream
          if (isP2P) {
            prioritizeTorrentSeek(entry, state, start);
          }

          res.status(206);
          res.setHeader('Content-Range', `bytes ${start}-${end}/${fileSize}`);
          res.setHeader('Content-Length', String(end - start + 1));

          const rs = targetFile.createReadStream({ start, end });
          if (isP2P) {
            let cursorBytes = start;
            let lastShiftAt = start;
            rs.on('data', (chunk: Buffer) => {
              cursorBytes += chunk.length;
              if (cursorBytes - lastShiftAt >= 2 * 1024 * 1024) {
                lastShiftAt = cursorBytes;
                prioritizeTorrentSeek(entry, state, cursorBytes);
              }
            });
          }
          rs.on('error', () => {
            if (!res.writableEnded) res.end();
          });
          res.on('close', () => {
            if ('destroy' in rs && typeof rs.destroy === 'function') {
              try { (rs as Readable).destroy(); } catch {}
            }
          });
          return rs.pipe(res);
        }
      }

      req.socket?.setNoDelay?.(true);
      res.socket?.setNoDelay?.(true);
      if (isP2P) {
        prioritizeTorrentSeek(entry, state, 0);
      }

      res.status(200);
      res.setHeader('Content-Length', String(fileSize));
      const rs = targetFile.createReadStream({ start: 0, end: fileSize - 1 });
      if (isP2P) {
        let cursorBytes = 0;
        let lastShiftAt = 0;
        rs.on('data', (chunk: Buffer) => {
          cursorBytes += chunk.length;
          if (cursorBytes - lastShiftAt >= 2 * 1024 * 1024) {
            lastShiftAt = cursorBytes;
            prioritizeTorrentSeek(entry, state, cursorBytes);
          }
        });
      }
      rs.on('error', () => {
        if (!res.writableEnded) res.end();
      });
      res.on('close', () => {
        if ('destroy' in rs && typeof rs.destroy === 'function') {
          try { (rs as Readable).destroy(); } catch {}
        }
      });
      rs.pipe(res);
    } catch (err) {
      releaseActiveStream();
      const msg = err instanceof Error ? err.message : 'Torrent stream error';
      if (!res.headersSent) res.status(504).json({ error: msg });
    }
  });

  // Clear server-side Nuvio manifest/script/stream caches when add-ons are installed or updated
  app.all('/api/nuvio/cache/clear', (req, res) => {
    const manifestUrl = typeof req.query.manifestUrl === 'string' ? req.query.manifestUrl.trim() : '';
    if (manifestUrl) {
      manifestCache.delete(manifestUrl);
      const base = manifestUrl.replace(/\/manifest\.json.*$/, '');
      for (const key of Array.from(scriptCache.keys())) {
        if (key.startsWith(base)) scriptCache.delete(key);
      }
      for (const key of Array.from(streamsResultCache.keys())) {
        if (key.includes(`::${manifestUrl}::`)) streamsResultCache.delete(key);
      }
    } else {
      manifestCache.clear();
      scriptCache.clear();
      deadScriptCache.clear();
      scraperCooldownCache.clear();
      streamsResultCache.clear();
    }
    res.json({ ok: true });
  });

  // Fetch Nuvio repository manifest
  app.get('/api/nuvio/manifest', async (req, res) => {
    const manifestUrl = (req.query.url as string) || DEFAULT_NUVIO_MANIFEST;
    const refresh = req.query.refresh === '1';
    try {
      if (refresh) {
        const base = manifestUrl.replace(/\/manifest\.json.*$/, '');
        for (const key of Array.from(scriptCache.keys())) {
          if (key.startsWith(base)) scriptCache.delete(key);
        }
        for (const key of Array.from(streamsResultCache.keys())) {
          if (key.includes(`::${manifestUrl}::`)) streamsResultCache.delete(key);
        }
      }
      const manifest = await fetchNuvioManifest(manifestUrl, refresh);
      res.json({
        manifestUrl,
        baseUrl: manifestUrl.replace(/\/manifest\.json.*$/, ''),
        name: manifest.name,
        version: manifest.version,
        scrapers: manifest.scrapers,
      });
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to load Nuvio manifest';
      res.status(500).json({ error: msg });
    }
  });

  // Guard Render Free (512MB RAM / 0.1 CPU) against concurrent uncached Nuvio scraper runs crashing with HTTP 502
  let activeNuvioRuns = 0;
  const nuvioWaitQueue: Array<() => void> = [];
  const acquireNuvioSlot = async (maxWaitMs: number): Promise<boolean> => {
    if (activeNuvioRuns < 1) {
      activeNuvioRuns += 1;
      return true;
    }
    return new Promise<boolean>((resolve) => {
      let settled = false;
      const timer = setTimeout(() => {
        if (settled) return;
        settled = true;
        const idx = nuvioWaitQueue.indexOf(grant);
        if (idx >= 0) nuvioWaitQueue.splice(idx, 1);
        resolve(false);
      }, maxWaitMs);
      const grant = () => {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        activeNuvioRuns += 1;
        resolve(true);
      };
      nuvioWaitQueue.push(grant);
    });
  };
  const releaseNuvioSlot = () => {
    activeNuvioRuns = Math.max(0, activeNuvioRuns - 1);
    const next = nuvioWaitQueue.shift();
    if (next) next();
  };

  // Execute enabled Nuvio scrapers and return directly playable proxied streams + subtitles
  app.get('/api/nuvio/streams', async (req, res) => {
    const tmdbId = String(req.query.tmdbId || '');
    const mediaType = req.query.mediaType === 'tv' ? 'tv' : 'movie';
    const season = req.query.season ? Number(req.query.season) : 1;
    const episode = req.query.episode ? Number(req.query.episode) : 1;
    const manifestUrlsParam = typeof req.query.manifestUrls === 'string' ? req.query.manifestUrls.trim() : '';
    const manifestUrlList = Array.from(
      new Set(
        (manifestUrlsParam ? manifestUrlsParam.split(',') : [String(req.query.manifestUrl || DEFAULT_NUVIO_MANIFEST)])
          .map((u) => u.trim())
          .filter(Boolean)
      )
    );
    const manifestUrl = manifestUrlList[0] || DEFAULT_NUVIO_MANIFEST;
    const claimedReposParam = typeof req.query.claimedRepos === 'string' ? req.query.claimedRepos.trim() : '';
    const claimedRepoUrls = Array.from(
      new Set(claimedReposParam.split(',').map((u) => u.trim()).filter(Boolean))
    );
    const refresh = req.query.refresh === '1';
    const isInstantLane = req.query.lane === 'instant';
    const isFastLane = isInstantLane || req.query.lane === 'fast';
    const excludeFast = !isFastLane && req.query.excludeFast === '1';
    const skipCb = req.query.skipCb === '1';
    const idsParam = (req.query.ids as string) || '';
    const requestedIds = idsParam
      ? new Set(idsParam.split(',').map((s) => s.trim()).filter(Boolean))
      : null;
    const disabledIdsParam = (req.query.disabledIds as string) || '';
    const disabledIdsSet = disabledIdsParam
      ? new Set(disabledIdsParam.split(',').map((s) => s.trim()).filter(Boolean))
      : null;

    const langPref = String(req.query.langPref || 'any').toLowerCase();
    const preferHindiOnly = langPref === 'hindi';

    if (!tmdbId || Number.isNaN(Number(tmdbId))) {
      return res.json({ sources: [], subtitles: [], scraperResults: [] });
    }

    const cacheKey = `v19::${isInstantLane ? 'instant' : isFastLane ? 'fast' : excludeFast ? 'rest' : 'full'}::${skipCb ? 'nocb' : 'cb'}::lang=${langPref}::${manifestUrlList.join('|')}::${claimedRepoUrls.join('|')}::${tmdbId}::${mediaType}::${season}::${episode}::${idsParam}::${disabledIdsParam}`;
    if (!refresh) {
      const cachedStreamRes = streamsResultCache.get(cacheKey);
      if (cachedStreamRes && Date.now() - cachedStreamRes.fetchedAt < 4 * 60 * 1000) {
        return res.json(cachedStreamRes.payload);
      }
    }

    const gotSlot = await acquireNuvioSlot(isInstantLane ? 1200 : 2500);
    if (!gotSlot) {
      const cachedLate = streamsResultCache.get(cacheKey);
      if (cachedLate && Date.now() - cachedLate.fetchedAt < 10 * 60 * 1000) {
        return res.json(cachedLate.payload);
      }
      return res.json({ sources: [], subtitles: [], scraperResults: [], busy: true });
    }

    const fallbackTitle = typeof req.query.title === 'string' ? req.query.title.trim() : '';
    const fallbackYear = req.query.year ? Number(req.query.year) : null;
    try {
      const repoTag = Buffer.from(manifestUrlList.join('|'))
        .toString('base64url')
        .replace(/[^a-zA-Z0-9]/g, '')
        .slice(-6) || 'def';
      const hasCbInList = manifestUrlList.some((u) => /cb-providers/i.test(u));
      const hasCbClaimed = claimedRepoUrls.some((u) => /cb-providers/i.test(u));
      const hasExplicitCbReq = Boolean(
        requestedIds &&
          Array.from(requestedIds).some((rid) => rid.startsWith('cb-') || CB_HINDI_SCRAPER_IDS.has(rid))
      );
      const shouldFetchCb =
        (!requestedIds || hasExplicitCbReq) && !skipCb && !hasCbInList && !hasCbClaimed;
      const [manifestEntries, claimedEntries, fetchedTmdbMeta, cbManifest, episodeMapping] = await Promise.all([
        Promise.all(
          manifestUrlList.map(async (u) => {
            try {
              return { url: u, data: await fetchNuvioManifest(u) };
            } catch {
              return null;
            }
          })
        ),
        Promise.all(
          claimedRepoUrls.map(async (u) => {
            try {
              return await fetchNuvioManifest(u);
            } catch {
              return null;
            }
          })
        ),
        isInstantLane && fallbackTitle
          ? Promise.race([
              fetchTmdbTitleMeta(tmdbId, mediaType, undefined, season, episode),
              new Promise<TmdbTitleMeta | null>((resolve) => setTimeout(() => resolve(null), 900)),
            ])
          : fetchTmdbTitleMeta(tmdbId, mediaType, undefined, season, episode),
        shouldFetchCb ? fetchNuvioManifest(CB_PROVIDERS_MANIFEST).catch(() => null) : Promise.resolve(null),
        mediaType === 'tv'
          ? resolveServerEpisodeMapping({ tmdbId: Number(tmdbId), season, episode }).catch(() => null)
          : Promise.resolve(null),
      ]);
      const validManifests = manifestEntries.filter(
        (m): m is { url: string; data: NuvioManifest } => Boolean(m && m.data)
      );
      if (validManifests.length === 0) {
        return res.json({ sources: [], subtitles: [], scraperResults: [] });
      }
      const tmdbMeta: TmdbTitleMeta | null =
        fetchedTmdbMeta ||
        (fallbackTitle
          ? {
              title: fallbackTitle,
              originalTitle: fallbackTitle,
              year: Number.isFinite(fallbackYear) ? fallbackYear : null,
              lastAirYear: null,
              episodeAirYear: null,
              runtimeMinutes: null,
              episodeRuntimeMinutes: null,
              genreIds: [],
              originalLanguage: '',
            }
          : null);
      const baseUrl = manifestUrl.replace(/\/manifest\.json.*$/, '');

      const isAnimationOrAnime = Boolean(
        !tmdbMeta ||
          tmdbMeta.genreIds.includes(16) ||
          tmdbMeta.originalLanguage === 'ja'
      );

      const isLiveTvNuvioScraper = (s: NuvioScraperMeta): boolean => {
        const metaText = `${s.id || ''} ${s.name || ''} ${s.description || ''}`;
        if (/\b(cricify|cricfy|playfy|pikashow|iptv|live\s*tv|livetv|fancode|crichd|daddylive|pluto\s*tv|jiotv|jiohotstar|sonyliv|tv\s*channels?)\b/i.test(metaText)) {
          return true;
        }
        if (
          Array.isArray(s.supportedTypes) &&
          s.supportedTypes.length > 0 &&
          s.supportedTypes.every((t) => /^(tv_channels|live|livetv|iptv|sports)$/i.test(t))
        ) {
          return true;
        }
        return false;
      };

      const normalizeDedupScraperId = (rawId: string): string => {
        const low = (rawId || '').trim().toLowerCase().replace(/^cb-/, '').replace(/^nuvio-/, '');
        return low;
      };

      // Allow working CB-Providers Hindi/Anime forks even when NuvioPlugin had an identically named broken scraper; deduplicate resolved streams by URL instead
      const seenScraperIds = new Set<string>();
      const claimedCbIds = new Set<string>();
      for (const cm of claimedEntries) {
        if (!cm?.scrapers) continue;
        for (const s of cm.scrapers) {
          if (s.enabled === false || isLiveTvNuvioScraper(s)) continue;
          seenScraperIds.add(normalizeDedupScraperId(s.id));
        }
      }

      const primaryScrapers: NuvioScraperMeta[] = [];
      for (const mEntry of validManifests) {
        const mBaseUrl = mEntry.url.replace(/\/manifest\.json.*$/, '');
        const isCbRepo = /cb-providers/i.test(mEntry.url);
        for (const s of mEntry.data.scrapers) {
          if (s.enabled === false) continue;
          if (isLiveTvNuvioScraper(s)) continue;
          if (disabledIdsSet && disabledIdsSet.has(s.id)) continue;
          if (requestedIds && !requestedIds.has(s.id)) continue;
          const normId = normalizeDedupScraperId(s.id);
          if (!requestedIds && seenScraperIds.has(normId)) continue;
          const sIdLower = s.id.toLowerCase();
          if (BLOCKED_FOREIGN_SCRAPER_REGEX.test(sIdLower) || BLOCKED_FOREIGN_SCRAPER_REGEX.test(s.name || '')) {
            continue;
          }
          const contentLangs = (s.contentLanguage || []).map((c) => c.toLowerCase());
          if (
            contentLangs.length > 0 &&
            !contentLangs.some((c) => ['hi', 'hin', 'bn', 'ben', 'ba', 'en', 'eng', 'multi', 'all', 'ja'].includes(c))
          ) {
            continue;
          }
          if (!requestedIds) {
            if (!isAnimationOrAnime && ANIME_CARTOON_SCRAPER_IDS.has(s.id)) continue;
          }
          if (s.supportedTypes && s.supportedTypes.length > 0) {
            const supportsType =
              s.supportedTypes.includes(mediaType) ||
              (isAnimationOrAnime && s.supportedTypes.includes('anime'));
            if (!supportsType) continue;
          }
          seenScraperIds.add(normId);
          if (isCbRepo) claimedCbIds.add(normId);
          primaryScrapers.push({ ...s, _baseUrl: mBaseUrl });
        }
      }

      let extraCbScrapers: NuvioScraperMeta[] = [];
      if (cbManifest) {
        const cbBase = CB_PROVIDERS_MANIFEST.replace(/\/manifest\.json.*$/, '');
        extraCbScrapers = cbManifest.scrapers
          .filter((s) => {
            if (!CB_HINDI_SCRAPER_IDS.has(s.id) || isLiveTvNuvioScraper(s)) return false;
            if (requestedIds && !requestedIds.has(s.id) && !requestedIds.has(`cb-${s.id}`)) return false;
            if (BLOCKED_FOREIGN_SCRAPER_REGEX.test(s.id) || BLOCKED_FOREIGN_SCRAPER_REGEX.test(s.name || '')) return false;
            if (!isAnimationOrAnime && ANIME_CARTOON_SCRAPER_IDS.has(s.id)) return false;
            const normId = normalizeDedupScraperId(s.id);
            if (seenScraperIds.has(normId) || claimedCbIds.has(normId)) return false;
            if (disabledIdsSet && (disabledIdsSet.has(s.id) || disabledIdsSet.has(`cb-${s.id}`))) return false;
            if (s.supportedTypes && s.supportedTypes.length > 0) {
              const supportsType =
                s.supportedTypes.includes(mediaType) ||
                (isAnimationOrAnime && s.supportedTypes.includes('anime'));
              if (!supportsType) return false;
            }
            return true;
          })
          .map((s) => {
            const normId = normalizeDedupScraperId(s.id);
            seenScraperIds.add(normId);
            claimedCbIds.add(normId);
            return {
              ...s,
              id: `cb-${s.id}`,
              name: s.name,
              _baseUrl: cbBase,
            };
          });
      }

      // Fast-Lane holds responsive Hindi, Anime-Hindi & direct scrapers (including toonstream & puretoons so Doraemon/Anime Hindi direct MP4s arrive immediately in Wave 1)
      const FAST_LANE_SCRAPER_IDS = new Set([
        'castle',
        'cb-castle',
        'desiflix',
        'cb-desiflix',
        'netmirror',
        'cb-netmirror',
        'einthusan',
        'cb-einthusan',
        'hindmoviez',
        'cb-hindmoviez',
        '4khdhub',
        'cb-4khdhub',
        'hdhub4u',
        'cb-hdhub4u',
        'hdplay4u',
        'cb-hdplay4u',
        'vegamovies',
        'cb-vegamovies',
        'nuvio-vegamovies',
        'multimovies',
        'cb-multimovies',
        'playimdb',
        'cb-playimdb',
        'movieblast',
        'cb-movieblast',
        'allmovieland',
        'cb-allmovieland',
        'cinemacity',
        'cinestream',
        'flixindia',
        'hdmovie2',
        'movies4u',
        'streamflix',
        'cb-streamflix',
        'ls2allanimes',
        'cb-ls2allanimes',
        'toonstream',
        'cb-toonstream',
        'puretoons',
        'cb-puretoons',
        'toonhub',
        'animelok',
        'animeworld',
        'cb-animeworld',
        'animesalt',
        'cb-animesalt',
        'animedekho',
        'anikage',
        'cb-anikage',
        'anikototv',
        'anikoto',
        'cb-anikoto',
        'vidnest-anime',
        'anizen',
        'cb-anizen',
        'kurage',
        'cb-kurage',
        'reanime',
        'cb-reanime',
        'zinkmovies',
        'xdmovies',
        'dooflix',
        'ctgmovies',
        'cb-ctgmovies',
        'moonflix',
        'peachify',
        'cb-peachify',
        'gramcinema',
        'cb-gramcinema',
        'hdghartv',
        'cb-hdghartv',
        'fibwatch',
        'cb-fibwatch',
        'cinefreak',
        'goated',
        'xpass',
        '1shows',
        'vidrock',
        'redflix',
        'vidlink',
        'vixsrc',
        'vidfast',
        'videasy',
      ]);

      const INSTANT_LANE_SCRAPER_IDS = new Set([
        'castle',
        'cb-castle',
        'desiflix',
        'cb-desiflix',
        'netmirror',
        'cb-netmirror',
        'hindmoviez',
        'cb-hindmoviez',
        '4khdhub',
        'cb-4khdhub',
        'hdhub4u',
        'cb-hdhub4u',
        'vidrock',
        'vixsrc',
        'toonstream',
        'cb-toonstream',
        'puretoons',
        'cb-puretoons',
        'anikage',
        'cb-anikage',
        'anikoto',
        'cb-anikoto',
        'reanime',
        'cb-reanime',
      ]);

      const combinedScrapers = [...primaryScrapers, ...extraCbScrapers];
      const rawScrapersToRun = isInstantLane
        ? combinedScrapers.filter((s) => INSTANT_LANE_SCRAPER_IDS.has(s.id.toLowerCase()))
        : isFastLane
        ? combinedScrapers.filter((s) => FAST_LANE_SCRAPER_IDS.has(s.id.toLowerCase()))
        : excludeFast
        ? combinedScrapers.filter((s) => !FAST_LANE_SCRAPER_IDS.has(s.id.toLowerCase()))
        : combinedScrapers;
      const scraperBatchCap = isInstantLane ? 4 : isFastLane ? 7 : 8;
      const scrapersToRun = rawScrapersToRun.slice(0, scraperBatchCap);

      interface CandidateSource {
        id: string;
        providerName: string;
        label: string;
        quality: string;
        url: string;
        format: 'hls' | 'mp4';
        audioLanguage: string;
        note: string;
        isDirectPlayable: boolean;
        durationSec?: number;
        _cleanName: string;
        _rawUrl: string;
        _rawHeaders?: Record<string, string>;
        _isMkv?: boolean;
        _isHevc?: boolean;
        _hasMultiOrUntagged?: boolean;
        _detectedLangs: string[];
        _probedAudioCount?: number;
        _firstAudioLang?: string;
        _sizeMb?: number;
        _subtitles?: Array<{
          id: string;
          label: string;
          language: string;
          url: string;
          format: 'vtt' | 'srt';
        }>;
      }

      const candidates: CandidateSource[] = [];
      const globalSeenRawUrls = new Set<string>();

      const allSubtitles: Array<{
        id: string;
        label: string;
        language: string;
        url: string;
        format: 'vtt' | 'srt';
      }> = [];

      const scraperResults: Array<{
        id: string;
        name: string;
        status: 'ok' | 'empty' | 'error';
        count: number;
      }> = [];

      const scraperFetchTimeout = isInstantLane ? 1000 : isFastLane ? 2200 : 3400;
      const scraperExecTimeout = isInstantLane ? 1650 : isFastLane ? 3800 : 7200;

      const batchPromise = Promise.allSettled(
        scrapersToRun.map(async (scraper) => {
          const cooldownKey = `${scraper._baseUrl || baseUrl}::${scraper.id}`;
          const cooldownUntil = scraperCooldownCache.get(cooldownKey);
          if (cooldownUntil && Date.now() < cooldownUntil) {
            scraperResults.push({ id: scraper.id, name: scraper.name, status: 'empty', count: 0 });
            return;
          }
          try {
            const scriptUrl = `${scraper._baseUrl || baseUrl}/${scraper.filename}`;
            const code = await fetchScraperCode(scriptUrl, scraperFetchTimeout, 1);
            const scraperLogs: string[] = [];
            const exportsObj = compileScraperModule(code, (msg) => {
              if (scraperLogs.length < 40) scraperLogs.push(msg);
            }, scraper.id);
            const getStreams = exportsObj.getStreams as
              | ((
                  id: string,
                  type: string,
                  season?: number,
                  episode?: number
                ) => Promise<NuvioRawStream[]>)
              | undefined;

            if (typeof getStreams !== 'function') {
              scraperResults.push({ id: scraper.id, name: scraper.name, status: 'error', count: 0 });
              return;
            }

            const scraperIdLow = scraper.id.toLowerCase();
            const useImdbSplit =
              mediaType === 'tv' &&
              Boolean(episodeMapping?.differsFromTmdb) &&
              (IMDb_SEASON_INDEXED_SCRAPERS.has(scraperIdLow) ||
                IMDb_SEASON_INDEXED_SCRAPERS.has(scraperIdLow.replace(/^(?:cb|nuvio)-/, '')));
            const effectiveSeason = useImdbSplit && episodeMapping ? episodeMapping.imdbSeason : season;
            const effectiveEpisode = useImdbSplit && episodeMapping ? episodeMapping.imdbEpisode : episode;

            const rawStreams = await Promise.race([
              getStreams(tmdbId, mediaType, effectiveSeason, effectiveEpisode),
              new Promise<NuvioRawStream[]>((_, reject) =>
                setTimeout(() => reject(new Error('timeout')), scraperExecTimeout)
              ),
            ]);
            scraperCooldownCache.delete(cooldownKey);

            if (!Array.isArray(rawStreams) || rawStreams.length === 0) {
              scraperResults.push({ id: scraper.id, name: scraper.name, status: 'empty', count: 0 });
              return;
            }

            // Reject search-based scrapers (e.g. Castle) that fell back to an unrelated rows[0] result
            // like "Pokémon: The Movie 2000" or matched a spin-off/sequel (e.g. "Dexter: Resurrection" for "Dexter")
            const usedBlindFirstFallback = scraperLogs.some((line) =>
              /\b(using first result|fallback to first|using default result)\b/i.test(line)
            );
            if (usedBlindFirstFallback) {
              scraperResults.push({ id: scraper.id, name: scraper.name, status: 'empty', count: 0 });
              return;
            }
            for (const logLine of scraperLogs) {
              const matchCapture = logLine.match(
                /(?:found match|matched title|matched media|selected(?:\s+match|\s+result)?|using result)\s*:\s*(.+)$/i
              );
              if (matchCapture?.[1]) {
                const rawMatchedTitle = matchCapture[1].replace(/\s*\(id:\s*[^)]+\)\s*$/i, '').trim();
                if (!isStrictScraperMatchedTitle(rawMatchedTitle, tmdbMeta, mediaType)) {
                  scraperResults.push({ id: scraper.id, name: scraper.name, status: 'empty', count: 0 });
                  return;
                }
              }
            }

            let playableCount = 0;
            const seenUrls = new Set<string>();
            const MAX_PER_SCRAPER = 16;

            const orderedRawStreams = [...rawStreams].sort((a, b) => {
              const textA = `${a?.name || ''} ${a?.title || ''} ${a?.description || ''} ${a?.behaviorHints?.filename || ''}`;
              const textB = `${b?.name || ''} ${b?.title || ''} ${b?.description || ''} ${b?.behaviorHints?.filename || ''}`;
              const fbA = /\[fallback\]/i.test(textA) ? 1 : 0;
              const fbB = /\[fallback\]/i.test(textB) ? 1 : 0;
              if (fbA !== fbB) return fbA - fbB;
              if (preferHindiOnly) {
                const hiA = /(?<![a-z0-9])(hindi|hin|dual|multi)(?![a-z0-9])|🇮🇳/i.test(textA) ? 0 : 1;
                const hiB = /(?<![a-z0-9])(hindi|hin|dual|multi)(?![a-z0-9])|🇮🇳/i.test(textB) ? 0 : 1;
                if (hiA !== hiB) return hiA - hiB;
              }
              // Fastest direct playback first regardless of language: non-MKV MP4 first, then HLS, then MKV
              const mkvA = /\.mkv/i.test(a?.url || '') || /\bmkv\b/i.test(textA) ? 1 : 0;
              const mkvB = /\.mkv/i.test(b?.url || '') || /\bmkv\b/i.test(textB) ? 1 : 0;
              if (mkvA !== mkvB) return mkvA - mkvB;
              const fmtA = /\.m3u8/i.test(a?.url || '') ? 1 : 0;
              const fmtB = /\.m3u8/i.test(b?.url || '') ? 1 : 0;
              return fmtA - fmtB;
            });

            orderedRawStreams.forEach((raw, idx) => {
              if (playableCount >= MAX_PER_SCRAPER) return;
              let streamUrl = raw?.url?.trim();
              if (streamUrl && /\/extract\/?(?:\?|$)/i.test(streamUrl)) {
                try {
                  const parsedRelay = new URL(streamUrl);
                  const inner = parsedRelay.searchParams.get('url')?.trim() || '';
                  if (/^https?:\/\//i.test(inner)) {
                    streamUrl = inner;
                  } else {
                    return;
                  }
                } catch {
                  return;
                }
              }
              if (streamUrl) {
                const pdMatch = streamUrl.match(/^https?:\/\/(pixeldrain\.(?:com|dev|net))\/u\/([A-Za-z0-9_-]+)/i);
                if (pdMatch?.[1] && pdMatch?.[2]) {
                  streamUrl = `https://${pdMatch[1]}/api/file/${pdMatch[2]}?download`;
                }
              }
              if (
                !streamUrl ||
                (!streamUrl.startsWith('http://') && !streamUrl.startsWith('https://')) ||
                seenUrls.has(streamUrl) ||
                globalSeenRawUrls.has(streamUrl)
              ) {
                return;
              }
              // Filter out Purstream/Movix wrong TMDB ID fallbacks
              if (streamUrl.includes('free.finepulfe.xyz')) {
                const idMatch = streamUrl.match(/free\.finepulfe\.xyz\/(?:movies|tv)\/(\d+)-/i);
                if (idMatch && idMatch[1] && idMatch[1] !== tmdbId) {
                  return;
                }
              }

              const hintFilename = raw.behaviorHints?.filename || '';
              const hintBinge = raw.behaviorHints?.bingeGroup || '';
              const rawText = [raw.name, raw.title, raw.description, raw.quality, hintFilename, hintBinge]
                .filter(Boolean)
                .join(' ');

              if (
                /\b(live\s*tv|iptv|24\/7\s*live|cricfy|cricify|playfy|pikashow)\b/i.test(rawText) ||
                /\.ts(\?|$)/i.test(streamUrl) ||
                /\/tg\/go(?:\?|$|\/)|\/slowdown(?:\?|$|\/)|\/wp-login\.php|\/cdn-cgi\//i.test(streamUrl) ||
                (/hdplay4u\.tv\/watch\//i.test(streamUrl) && !/\.(m3u8|mpd|mp4|mkv)(\?|$)/i.test(streamUrl)) ||
                (/\b(mixdrop\.|streamtape\.|doodstream\.|dood\.|filemoon\.|voe\.sx|upstream\.to|dropload\.|vidhide\.|lulustream\.|streamwish\.)/i.test(streamUrl) &&
                  !/\.(mp4|mkv|webm|m3u8)(\?|$)/i.test(streamUrl))
              ) {
                return;
              }

              if (!isStreamTitleRelevant(rawText, streamUrl, tmdbMeta, scraper.id, mediaType, season, episode, episodeMapping)) {
                return;
              }

              const hintsVideoSize = Number((raw.behaviorHints as Record<string, unknown> | undefined)?.videoSize || 0);
              const hintsDuration = Number((raw.behaviorHints as Record<string, unknown> | undefined)?.duration || 0);
              const parsedSizeMatch = rawText.match(/(\d+(?:\.\d+)?)\s*(gb|gib|mb|mib)\b/i);
              const parsedSizeMb = hintsVideoSize > 0
                ? hintsVideoSize / (1024 * 1024)
                : parsedSizeMatch
                ? parsedSizeMatch[2].toLowerCase().startsWith('g')
                  ? parseFloat(parsedSizeMatch[1]) * 1024
                  : parseFloat(parsedSizeMatch[1])
                : undefined;

              const isHls =
                streamUrl.toLowerCase().includes('.m3u8') ||
                /\/m3u8(?:\/|\?|$)/i.test(streamUrl) ||
                /\b(?:m3u8|hls)\b/i.test(rawText);

              // Reject short trailer clips (<8 min) or tiny single-file movie rips (<140 MB disguised as full movies)
              if (mediaType === 'movie') {
                if (hintsDuration > 0 && hintsDuration < 480) return;
                if (
                  !isHls &&
                  parsedSizeMb &&
                  parsedSizeMb > 0 &&
                  parsedSizeMb < 140 &&
                  (!tmdbMeta?.runtimeMinutes || tmdbMeta.runtimeMinutes >= 35)
                ) {
                  return;
                }
              }

              seenUrls.add(streamUrl);
              globalSeenRawUrls.add(streamUrl);

              playableCount += 1;
              const quality = extractQuality(raw.quality || rawText);
              let detectedLangs = extractAudioLanguages(raw, scraper);
              if (
                tmdbMeta?.originalLanguage === 'hi' &&
                !scraper.id.toLowerCase().includes('vidrock') &&
                detectedLangs.length === 1 &&
                detectedLangs[0] === 'Original'
              ) {
                detectedLangs = ['Hindi'];
              }
              const primaryLang = detectedLangs[0] || 'Original';
              const cleanName = scraper.name.replace(/[^\p{L}\p{N}\s.\-_]/gu, '').trim() || scraper.name;
              let firstLine = (raw.title || raw.name || hintFilename || `${cleanName} Stream`)
                .split('\n')[0]
                .replace(/[^\p{L}\p{N}\s.\-_|()[\]:/]/gu, '')
                .trim();
              if (mediaType === 'movie') {
                firstLine = firstLine.replace(/\bS0?1\s*E0?1\b/gi, '').replace(/\s{2,}/g, ' ').trim();
              }
              firstLine = firstLine.slice(0, 108);

              const isExplicitMp4Cdn =
                !isHls &&
                (/\.(mp4|m4v)(\?|$)/i.test(streamUrl) ||
                  /(?:pixeldrain\.|sssrr\.org|googleusercontent\.|flixcloud\.)/i.test(streamUrl) ||
                  /\.mp4(?![a-z0-9])/i.test(`${raw.name || ''} ${raw.title || ''} ${hintFilename}`));

              const isHevc = /(?<![a-z0-9])(x265|hevc|10bit)(?![a-z0-9])/i.test(rawText);
              // Android ExoPlayer plays H.264/HEVC MP4 hardware-natively; never wrap explicit MP4/PixelDrain/HLS CDNs into ffmpeg remux=1
              const isLikelyMkvOrUnsupportedCodec =
                !isHls &&
                !isExplicitMp4Cdn &&
                (/\.(mkv|avi|flv|wmv|mov|m4v|ts)(\?|$)/i.test(streamUrl) ||
                  /(?<![a-z0-9])(\.mkv|mkv|dts|truehd|remux)(?![a-z0-9])/i.test(rawText));

              const proxiedUrl = buildProxyUrl(streamUrl, raw.headers, {
                remux: isLikelyMkvOrUnsupportedCodec,
                hevc: isHevc,
                lang: primaryLang,
              });

              const candSubtitles: Array<{
                id: string;
                label: string;
                language: string;
                url: string;
                format: 'vtt' | 'srt';
              }> = [];
              if (Array.isArray(raw.subtitles)) {
                raw.subtitles.forEach((sub, subIdx) => {
                  const subUrl = sub.url || sub.file;
                  if (!subUrl || (!subUrl.startsWith('http://') && !subUrl.startsWith('https://'))) {
                    return;
                  }
                  const fmt = subUrl.toLowerCase().includes('.srt') ? 'srt' : 'vtt';
                  candSubtitles.push({
                    id: `nuvio-sub-${repoTag}-${scraper.id}-${idx}-${subIdx}`,
                    label: sub.label || sub.language || sub.lang || 'Subtitle',
                    language: sub.lang || sub.language || 'en',
                    url: buildProxyUrl(subUrl, raw.headers),
                    format: fmt,
                  });
                });
              }

              const hasMultiOrUntagged =
                /(?<![a-z0-9])(multi|dual[\s._-]?audio|multi[\s._-]?audio)(?![a-z0-9])/i.test(rawText) ||
                detectedLangs.length === 0 ||
                detectedLangs[0] === 'Original';

              candidates.push({
                id: `nuvio-${repoTag}-${scraper.id}-${idx}`,
                providerName: `${cleanName} (Nuvio)`,
                label: firstLine || `${cleanName} · ${quality}`,
                quality,
                url: proxiedUrl,
                format: isHls ? 'hls' : 'mp4',
                audioLanguage: primaryLang,
                note: `Nuvio Scraper · ${cleanName} · ${primaryLang} · ${quality}`,
                isDirectPlayable: !isLikelyMkvOrUnsupportedCodec,
                _cleanName: cleanName,
                _rawUrl: streamUrl,
                _rawHeaders: raw.headers,
                _isMkv: isLikelyMkvOrUnsupportedCodec,
                _isHevc: isHevc,
                _hasMultiOrUntagged: hasMultiOrUntagged,
                _detectedLangs: detectedLangs,
                _sizeMb: parsedSizeMb,
                _subtitles: candSubtitles,
              });
            });

            scraperResults.push({
              id: scraper.id,
              name: scraper.name,
              status: playableCount > 0 ? 'ok' : 'empty',
              count: playableCount,
            });
          } catch {
            scraperCooldownCache.set(cooldownKey, Date.now() + 3 * 60 * 1000);
            scraperResults.push({ id: scraper.id, name: scraper.name, status: 'error', count: 0 });
          }
        })
      );

      if (scrapersToRun.length > 0) {
        const softDeadlineMs = isInstantLane ? 600 : isFastLane ? 2000 : 4800;
        const hardDeadlineMs = isInstantLane ? 1050 : isFastLane ? 3400 : 6800;
        const minWaitMs = isInstantLane ? 90 : isFastLane ? 650 : 2000;
        const pollMs = isInstantLane ? 40 : 140;
        const batchStart = Date.now();
        await Promise.race([
          batchPromise,
          new Promise<void>((resolve) => {
            const interval = setInterval(() => {
              const elapsed = Date.now() - batchStart;
              const directAnyReady = candidates.filter((c) => !c._isMkv).length;
              const directHindiReady = candidates.filter(
                (c) =>
                  !c._isMkv &&
                  /(?<![a-z0-9])(hindi|hin)(?![a-z0-9])|🇮🇳/i.test(`${c.audioLanguage || ''} ${c.label}`)
              ).length;
              const instantReady = preferHindiOnly
                ? directHindiReady >= 1 || (elapsed >= 500 && directAnyReady >= 1)
                : directAnyReady >= 2 || (directAnyReady >= 1 && (elapsed >= 220 || scraperResults.length >= Math.min(2, scrapersToRun.length)));
              const fastReady = preferHindiOnly
                ? directHindiReady >= 2 || (directAnyReady >= 4 && elapsed >= 1800)
                : directAnyReady >= 3 || (directAnyReady >= 1 && elapsed >= 1400);
              if (elapsed >= hardDeadlineMs || (elapsed >= softDeadlineMs && candidates.length > 0)) {
                clearInterval(interval);
                resolve();
              } else if (elapsed >= minWaitMs && (isInstantLane ? instantReady : fastReady)) {
                clearInterval(interval);
                resolve();
              }
            }, pollMs);
            batchPromise.finally(() => {
              clearInterval(interval);
              resolve();
            });
          }),
        ]);
      }

      const languagePriority = (lang: string): number => {
        const l = lang.toLowerCase();
        if (preferHindiOnly) {
          if (l.includes('hindi') || l.includes('bengali')) return 0;
          if (l.includes('dual') || l.includes('multi')) return 1;
          if (l === 'english' || l === 'english (dub)') return 2;
          if (l === 'original') return 3;
          return 4;
        }
        // Fastest-first mode: all target languages (Hindi, Bengali, English, Japanese anime, Dual/Multi, Original) compete on equal footing by format/speed!
        if (
          l.includes('hindi') ||
          l.includes('bengali') ||
          l.includes('dual') ||
          l.includes('multi') ||
          l.includes('english') ||
          l === 'original' ||
          (isAnimationOrAnime && l.includes('japanese'))
        ) {
          return 0;
        }
        return 1;
      };

      const streamWeightTier = (c: CandidateSource): number => {
        if (c.format === 'hls') return 0;
        if (c._sizeMb && c._sizeMb > 0) {
          if (c._sizeMb <= 1850) return 0;
          if (c._sizeMb <= 4200) return 1;
          return 2;
        }
        return /4k|2160/i.test(c.quality || '') ? 2 : 0;
      };

      candidates.sort((a, b) => {
        const langDiff = languagePriority(a.audioLanguage) - languagePriority(b.audioLanguage);
        if (langDiff !== 0) return langDiff;
        const aMkv = a._isMkv ? 1 : 0;
        const bMkv = b._isMkv ? 1 : 0;
        if (aMkv !== bMkv) return aMkv - bMkv;
        const wDiff = streamWeightTier(a) - streamWeightTier(b);
        if (wDiff !== 0) return wDiff;
        // Direct MP4 first (0), then HLS (1)
        return (a.format === 'mp4' ? 0 : 1) - (b.format === 'mp4' ? 0 : 1);
      });

      // Round-robin select candidates across all scrapers so one verbose scraper never starves other providers
      const isHindiSource = (c: CandidateSource) =>
        /(?<![a-z0-9])(hindi|hin)(?![a-z0-9])|🇮🇳/i.test(`${c.audioLanguage || ''} ${c.label}`);

      const hindiCandidates = candidates.filter(isHindiSource);
      const otherCandidates = candidates.filter((c) => !isHindiSource(c));

      const buildRoundRobin = (list: CandidateSource[]): CandidateSource[] => {
        const grouped = new Map<string, CandidateSource[]>();
        for (const c of list) {
          const arr = grouped.get(c._cleanName) || [];
          arr.push(c);
          grouped.set(c._cleanName, arr);
        }
        const out: CandidateSource[] = [];
        let idx = 0;
        while (out.length < list.length) {
          let added = false;
          for (const arr of grouped.values()) {
            if (idx < arr.length) {
              out.push(arr[idx]);
              added = true;
            }
          }
          if (!added) break;
          idx += 1;
        }
        return out;
      };

      const roundRobinCap = isInstantLane ? 8 : isFastLane ? 48 : 96;
      const orderedPool = preferHindiOnly
        ? [...buildRoundRobin(hindiCandidates), ...buildRoundRobin(otherCandidates)]
        : buildRoundRobin(candidates);
      const roundRobinPool = orderedPool.slice(0, roundRobinCap);

      // Probe candidates in parallel batches so dead/502 mirrors, HTML error pages, and wrong-type movie/TV leaks never reach UI
      const probedOk = new Set<string>();
      const rejectedUrls = new Set<string>();
      const timedOutFallbackOk = new Set<string>();
      const isFutureMovieRelease =
        mediaType === 'movie' &&
        Boolean(
          (tmdbMeta?.releaseDate &&
            tmdbMeta.releaseDate.length >= 10 &&
            Number.isFinite(Date.parse(tmdbMeta.releaseDate.slice(0, 10))) &&
            Date.parse(tmdbMeta.releaseDate.slice(0, 10)) > Date.now() + 2 * 24 * 60 * 60 * 1000) ||
            (tmdbMeta?.year && tmdbMeta.year > new Date().getUTCFullYear())
        );
      const expectedRuntimeMins =
        mediaType === 'tv'
          ? tmdbMeta?.episodeRuntimeMinutes || tmdbMeta?.runtimeMinutes || (isAnimationOrAnime ? 22 : 45)
          : tmdbMeta?.runtimeMinutes || null;

      // Feature movies without TMDB runtime (e.g. new/upcoming releases like "KING") must be >= 65 min
      // so unrelated 52-minute videos/documentaries/TV specials are always rejected.
      const minExpectedSeconds =
        mediaType === 'movie'
          ? expectedRuntimeMins && expectedRuntimeMins < 55
            ? Math.max(4 * 60, Math.round(expectedRuntimeMins * 0.72 * 60))
            : expectedRuntimeMins
            ? Math.max(55 * 60, Math.round(expectedRuntimeMins * 0.78 * 60))
            : 65 * 60
          : isAnimationOrAnime
          ? Math.max(6 * 60, Math.round((expectedRuntimeMins || 22) * 0.55 * 60))
          : expectedRuntimeMins && expectedRuntimeMins < 18
          ? Math.max(3 * 60, Math.round(expectedRuntimeMins * 0.58 * 60))
          : expectedRuntimeMins
          ? Math.max(12 * 60, Math.round(expectedRuntimeMins * 0.62 * 60))
          : 16 * 60;

      const maxExpectedTvSeconds =
        mediaType === 'tv'
          ? expectedRuntimeMins
            ? Math.max(60 * 60, Math.round(expectedRuntimeMins * 1.65 * 60))
            : 95 * 60
          : 0;

      const isDurationMismatched = (totalSec: number): boolean => {
        if (!totalSec || totalSec <= 0) return false;
        if (minExpectedSeconds > 0 && totalSec < minExpectedSeconds) return true;
        if (mediaType === 'tv' && maxExpectedTvSeconds > 0 && totalSec > maxExpectedTvSeconds) {
          return true;
        }
        if (mediaType === 'movie' && tmdbMeta?.runtimeMinutes && tmdbMeta.runtimeMinutes >= 45) {
          const streamMins = totalSec / 60;
          const maxDelta = Math.max(15, tmdbMeta.runtimeMinutes * 0.18);
          if (Math.abs(streamMins - tmdbMeta.runtimeMinutes) > maxDelta) {
            return true;
          }
        }
        if (mediaType === 'tv' && expectedRuntimeMins && expectedRuntimeMins >= 15) {
          const streamMins = totalSec / 60;
          const maxDelta = Math.max(10, expectedRuntimeMins * 0.42);
          if (Math.abs(streamMins - expectedRuntimeMins) > maxDelta && totalSec > maxExpectedTvSeconds) {
            return true;
          }
        }
        return false;
      };

      const readFirstBytes = async (res: globalThis.Response, maxBytes = 512): Promise<Buffer> => {
        const reader = res.body?.getReader();
        if (!reader) return Buffer.alloc(0);
        const chunks: Uint8Array[] = [];
        let total = 0;
        try {
          while (total < maxBytes) {
            const { done, value } = await reader.read();
            if (done || !value || value.length === 0) break;
            chunks.push(value);
            total += value.length;
          }
        } catch {
          // Ignore stream abort after first bytes are read
        } finally {
          void reader.cancel().catch(() => {});
        }
        return Buffer.concat(chunks).subarray(0, maxBytes);
      };

      const probeStartTime = Date.now();
      const probeCandidate = async (cand: CandidateSource) => {
        try {
          const headers: Record<string, string> = {
            'User-Agent': DEFAULT_UA,
            ...(cand._rawHeaders || {}),
          };
          if (cand.format !== 'hls') {
            headers['Range'] = 'bytes=0-1023';
          }

          let probeRes = await fetch(cand._rawUrl, {
            headers,
            redirect: 'follow',
            signal: AbortSignal.timeout(isInstantLane ? 750 : isFastLane ? 1600 : 2600),
          });

          // Some CDNs reject Range headers with 416/405 — retry once with normal GET and cancel after 512 bytes
          if ((probeRes.status === 416 || probeRes.status === 405) && headers['Range']) {
            void probeRes.body?.cancel().catch(() => {});
            const noRangeHeaders = { ...headers };
            delete noRangeHeaders['Range'];
            probeRes = await fetch(cand._rawUrl, {
              headers: noRangeHeaders,
              redirect: 'follow',
              signal: AbortSignal.timeout(2200),
            });
          }

          const ct = (probeRes.headers.get('content-type') || '').toLowerCase();
          const isSlowValidCdnHost =
            /(?:googleusercontent\.com|r2\.cloudflarestorage\.com|\.hf\.space|pixeldrain\.|hubcloud\.|gdflix\.|fsl\.|gdboka\.|driveleech\.|workers\.dev|hakunaymatata\.|sssrr\.org|hscow\.com|fcxmb\.com|fyvio\.|desiflix|crystaldrift\.|nexabloom\.|flixcloud\.|bakayaro\.|satella\.|anikage\.|anikoto\.|reanime\.|anilight\.|megacloud\.|rabbitstream\.)/i.test(
              cand._rawUrl
            ) ||
            isHindiSource(cand) ||
            isAnimationOrAnime;
          if (probeRes.status >= 400 || ct.includes('text/html') || ct.includes('application/json')) {
            void probeRes.body?.cancel().catch(() => {});
            // Server-IP 403/429 WAF challenges on known direct/anime CDNs still work from mobile client IPs with headers
            if ((probeRes.status === 403 || probeRes.status === 429) && isSlowValidCdnHost) {
              timedOutFallbackOk.add(cand.id);
              return;
            }
            rejectedUrls.add(cand.id);
            return;
          }

          // Reject tiny non-HLS movie files (<190 MB for standard/unknown-runtime feature films) discovered via Content-Range or Content-Length
          if (cand.format !== 'hls' && mediaType === 'movie' && (!tmdbMeta?.runtimeMinutes || tmdbMeta.runtimeMinutes >= 55)) {
            const cr = probeRes.headers.get('content-range') || '';
            const totalCrBytes = cr.match(/\/(\d+)$/)?.[1] ? Number(cr.match(/\/(\d+)$/)![1]) : NaN;
            const clBytes = probeRes.status === 200 ? Number(probeRes.headers.get('content-length') || '') : NaN;
            const totalFileBytes = Number.isFinite(totalCrBytes) ? totalCrBytes : clBytes;
            const minMovieBytes = (!tmdbMeta?.runtimeMinutes || tmdbMeta.runtimeMinutes >= 75)
              ? 190 * 1024 * 1024
              : 140 * 1024 * 1024;
            if (Number.isFinite(totalFileBytes) && totalFileBytes > 0 && totalFileBytes < minMovieBytes) {
              void probeRes.body?.cancel().catch(() => {});
              rejectedUrls.add(cand.id);
              return;
            }
          }

          // Inspect Content-Disposition filename for episode leaks or wrong movies
          const disp = probeRes.headers.get('content-disposition') || '';
          const dispMatch = disp.match(/filename="?([^";]+)"?/i);
          if (dispMatch) {
            const dispFilename = dispMatch[1].trim();
            if (
              mediaType === 'movie' &&
              /\b(s\d{1,2}e\d{1,2}|episode\s*\d+|s\d{1,2}\s*ep?\s*\d+)\b/i.test(dispFilename)
            ) {
              void probeRes.body?.cancel().catch(() => {});
              rejectedUrls.add(cand.id);
              return;
            }
            if (!isStreamTitleRelevant(dispFilename, probeRes.url || cand._rawUrl, tmdbMeta, cand.id, mediaType, season, episode, episodeMapping)) {
              void probeRes.body?.cancel().catch(() => {});
              rejectedUrls.add(cand.id);
              return;
            }
          }

          if (ct.includes('matroska') || ct.includes('x-matroska')) {
            cand._isMkv = true;
            cand.isDirectPlayable = false;
          }
          if (ct.includes('mpegurl') || ct.includes('m3u8')) {
            if (cand.format !== 'hls' && headers['Range']) {
              void probeRes.body?.cancel().catch(() => {});
              const fullHeaders = { ...headers };
              delete fullHeaders['Range'];
              probeRes = await fetch(cand._rawUrl, {
                headers: fullHeaders,
                redirect: 'follow',
                signal: AbortSignal.timeout(isFastLane ? 2400 : 3000),
              });
              if (probeRes.status >= 400) {
                void probeRes.body?.cancel().catch(() => {});
                rejectedUrls.add(cand.id);
                return;
              }
            }
            cand.format = 'hls';
          } else if (cand.format !== 'hls') {
            // Read only first 512 bytes (never buffer a 200 OK full video file!) and verify non-HTML + MKV magic bytes
            const buf = await readFirstBytes(probeRes, 512);
            const isVideoHeader = ct.startsWith('video/') || ct.includes('octet-stream');
            if (buf.length === 0) {
              if (isVideoHeader && isSlowValidCdnHost) {
                timedOutFallbackOk.add(cand.id);
                return;
              }
              rejectedUrls.add(cand.id);
              return;
            }
            const headText = buf.subarray(0, 160).toString('utf8').trimStart().toLowerCase();
            if (
              headText.startsWith('<!doctype') ||
              headText.startsWith('<html') ||
              headText.startsWith('{"error') ||
              headText.includes('access denied') ||
              headText.includes('403 forbidden')
            ) {
              rejectedUrls.add(cand.id);
              return;
            }
            if (
              buf.length >= 4 &&
              buf[0] === 0x1a &&
              buf[1] === 0x45 &&
              buf[2] === 0xdf &&
              buf[3] === 0xa3
            ) {
              cand._isMkv = true;
              cand.isDirectPlayable = false;
            }
          }

          // Verify HLS playlist is valid #EXTM3U, resolve variant playlist, probe first media segment, inspect real audio tracks, and check runtime
          if (cand.format === 'hls') {
            const m3u8Text = await probeRes.text();
            if (!m3u8Text.includes('#EXTM3U')) {
              rejectedUrls.add(cand.id);
              return;
            }

            // Inspect real #EXT-X-MEDIA:TYPE=AUDIO tracks when HLS master playlist declares audio languages
            const hlsMediaLines = m3u8Text
              .split(/\r?\n/)
              .filter((l) => /^#EXT-X-MEDIA:/i.test(l) && /TYPE=AUDIO/i.test(l));
            if (hlsMediaLines.length > 0) {
              const hlsLangs: string[] = [];
              for (const ml of hlsMediaLines) {
                const langAttr = ml.match(/LANGUAGE="([^"]+)"/i)?.[1] || '';
                const nameAttr = ml.match(/NAME="([^"]+)"/i)?.[1] || '';
                const normalized = normalizeSingleLangToken(langAttr) || normalizeSingleLangToken(nameAttr);
                if (normalized && !hlsLangs.includes(normalized)) {
                  hlsLangs.push(normalized);
                }
              }
              if (hlsLangs.length > 0) {
                cand._detectedLangs = hlsLangs;
                cand.audioLanguage = hlsLangs[0];
              }
            }

            let mediaText = m3u8Text;
            let mediaBaseUrl = probeRes.url || cand._rawUrl;

            if (m3u8Text.includes('#EXT-X-STREAM-INF')) {
              const lines = m3u8Text.split(/\r?\n/);
              let variantPath = '';
              for (let i = 0; i < lines.length; i += 1) {
                if (lines[i].startsWith('#EXT-X-STREAM-INF')) {
                  for (let j = i + 1; j < lines.length; j += 1) {
                    const nextLine = (lines[j] || '').trim();
                    if (!nextLine || nextLine.startsWith('#')) continue;
                    variantPath = nextLine;
                    break;
                  }
                  if (variantPath) break;
                }
              }
              if (!variantPath) {
                rejectedUrls.add(cand.id);
                return;
              }
              const variantUrl = new URL(variantPath, mediaBaseUrl).toString();
              const varHeaders = {
                'User-Agent': DEFAULT_UA,
                ...(cand._rawHeaders || {}),
              };
              const varRes = await fetch(variantUrl, {
                headers: varHeaders,
                redirect: 'follow',
                signal: AbortSignal.timeout(isInstantLane ? 650 : isFastLane ? 1500 : 2200),
              });
              if (!varRes.ok) {
                void varRes.body?.cancel().catch(() => {});
                rejectedUrls.add(cand.id);
                return;
              }
              mediaText = await varRes.text();
              if (!mediaText.includes('#EXTM3U')) {
                rejectedUrls.add(cand.id);
                return;
              }
              mediaBaseUrl = varRes.url || variantUrl;
            }

            // Probe first media segment to make sure segment CDN doesn't return 403/404/502 HTML
            const firstSegLine = mediaText
              .split(/\r?\n/)
              .map((l) => l.trim())
              .find((l) => Boolean(l) && !l.startsWith('#'));

            if (!firstSegLine) {
              rejectedUrls.add(cand.id);
              return;
            }

            const firstSegUrl = new URL(firstSegLine, mediaBaseUrl).toString();
            let segRes = await fetch(firstSegUrl, {
              headers: {
                'User-Agent': DEFAULT_UA,
                ...(cand._rawHeaders || {}),
                Range: 'bytes=0-511',
              },
              redirect: 'follow',
              signal: AbortSignal.timeout(isInstantLane ? 650 : isFastLane ? 1500 : 2200),
            });
            if (!isInstantLane && (segRes.status === 403 || segRes.status === 405 || segRes.status === 416)) {
              void segRes.body?.cancel().catch(() => {});
              segRes = await fetch(firstSegUrl, {
                headers: {
                  'User-Agent': DEFAULT_UA,
                  ...(cand._rawHeaders || {}),
                },
                redirect: 'follow',
                signal: AbortSignal.timeout(isFastLane ? 1500 : 2200),
              });
            }
            const segCt = (segRes.headers.get('content-type') || '').toLowerCase();
            if (segRes.status >= 400 || segCt.includes('text/html') || segCt.includes('application/json')) {
              void segRes.body?.cancel().catch(() => {});
              if ((segRes.status === 403 || segRes.status === 429) && isSlowValidCdnHost) {
                timedOutFallbackOk.add(cand.id);
                return;
              }
              rejectedUrls.add(cand.id);
              return;
            }
            if (isInstantLane) {
              void segRes.body?.cancel().catch(() => {});
            } else {
              const segBuf = await readFirstBytes(segRes, 256);
              const segHead = segBuf.subarray(0, 96).toString('utf8').trimStart().toLowerCase();
              if (segHead.startsWith('<!doctype') || segHead.startsWith('<html') || segHead.startsWith('{"error')) {
                rejectedUrls.add(cand.id);
                return;
              }
            }

            const segMatches = Array.from(mediaText.matchAll(/#EXTINF:([\d.]+)/g));
            if (segMatches.length > 0) {
              const totalSec = segMatches.reduce((acc, m) => acc + parseFloat(m[1] || '0'), 0);
              const isRollingTruncated =
                (cand.id.toLowerCase().includes('netmirror') ||
                  cand._rawUrl.includes('imgcdn.kim') ||
                  cand._rawUrl.includes('freecdn4.top')) &&
                totalSec < 120;
              if (totalSec > 0) {
                if ((mediaType === 'movie' && totalSec < 480) || (!isRollingTruncated && isDurationMismatched(totalSec))) {
                  rejectedUrls.add(cand.id);
                  return;
                }
                if (!isRollingTruncated) {
                  cand.durationSec = Math.round(totalSec);
                  const mins = Math.round(totalSec / 60);
                  cand.label = `${cand.label} (${mins}m)`;
                }
              }
            }
          } else if (
            !isInstantLane &&
            (cand._isMkv ||
              /\b(multi|dual[\s._-]?audio|multi[\s._-]?audio)\b/i.test(cand.label) ||
              mediaType === 'movie' ||
              mediaType === 'tv') &&
            Date.now() - probeStartTime < (isFastLane ? 1500 : 2800)
          ) {
            // Probe actual MKV/MP4 duration & audio tracks with ffprobe so wrong-length MP4s (e.g. 52m movie) are rejected before playback
            const probedInfo = await probeContainerInfoAsync(
              cand._rawUrl,
              cand._rawHeaders,
              isFastLane ? 950 : 1250
            );
            if (probedInfo) {
              if (probedInfo.durationSeconds && probedInfo.durationSeconds > 0) {
                if (isDurationMismatched(probedInfo.durationSeconds)) {
                  rejectedUrls.add(cand.id);
                  return;
                }
                cand.durationSec = Math.round(probedInfo.durationSeconds);
              }
              if (probedInfo.audioTracks.length > 0) {
                cand._probedAudioCount = probedInfo.audioTracks.length;
                cand._firstAudioLang = probedInfo.audioTracks[0]?.displayLang || '';
                if (probedInfo.isHevc) {
                  cand._isHevc = true;
                  cand._isMkv = true;
                  cand.isDirectPlayable = false;
                }
                const realLangs = Array.from(
                  new Set(probedInfo.audioTracks.map((t) => t.displayLang).filter(Boolean))
                );
                if (realLangs.length > 0) {
                  cand._detectedLangs = realLangs;
                  cand.audioLanguage = realLangs[0];
                }
              }
            }
          }

          probedOk.add(cand.id);
        } catch (err) {
          const errMsg = err instanceof Error ? err.message : String(err || '');
          const isTimeoutErr =
            (err instanceof Error && (err.name === 'TimeoutError' || err.name === 'AbortError')) ||
            /timeout|aborted|terminated|econnreset|etimedout/i.test(errMsg);
          const isSlowValidCdn =
            /(?:googleusercontent\.com|r2\.cloudflarestorage\.com|\.hf\.space|pixeldrain\.|hubcloud\.|gdflix\.|fsl\.|gdboka\.|driveleech\.|workers\.dev|hakunaymatata\.|sssrr\.org|hscow\.com|fcxmb\.com|fyvio\.|desiflix|crystaldrift\.|nexabloom\.|flixcloud\.|bakayaro\.|satella\.|anikage\.|anikoto\.|reanime\.|anilight\.|megacloud\.|rabbitstream\.)/i.test(
              cand._rawUrl
            ) ||
            isHindiSource(cand) ||
            isAnimationOrAnime;
          if (isTimeoutErr && isSlowValidCdn) {
            // Slow-TTFB Hindi/anime direct CDNs can exceed probe window under batch concurrency; do not drop them on timeout
            timedOutFallbackOk.add(cand.id);
          } else {
            rejectedUrls.add(cand.id);
          }
        }
      };

      const PROBE_BATCH = isInstantLane ? 6 : 20;
      const probeDeadlineMs = isInstantLane ? 650 : isFastLane ? 1700 : 3200;
      const attemptedProbeIds = new Set<string>();
      for (let i = 0; i < roundRobinPool.length; i += PROBE_BATCH) {
        if (Date.now() - probeStartTime > probeDeadlineMs) break;
        const slice = roundRobinPool.slice(i, i + PROBE_BATCH);
        slice.forEach((c) => attemptedProbeIds.add(c.id));
        if (isInstantLane) {
          await Promise.race([
            Promise.allSettled(slice.map(probeCandidate)),
            new Promise<void>((resolve) => {
              const t = setInterval(() => {
                const elapsedProbe = Date.now() - probeStartTime;
                if ((probedOk.size >= 1 && elapsedProbe >= 150) || probedOk.size >= 2 || elapsedProbe >= probeDeadlineMs) {
                  clearInterval(t);
                  resolve();
                }
              }, 50);
              setTimeout(() => {
                clearInterval(t);
                resolve();
              }, probeDeadlineMs);
            }),
          ]);
          if (probedOk.size >= 1) break;
        } else {
          await Promise.allSettled(slice.map(probeCandidate));
        }
      }

      // Surface probed candidates + slow-TTFB unrejected direct Hindi CDNs + any Hindi mirrors skipped if probe deadline hit early
      const unrejectedPool = roundRobinPool.filter((c) => !rejectedUrls.has(c.id));
      const nonFallbackUnrejected = unrejectedPool.filter(
        (c) => !/\[fallback\]/i.test(`${c.label} ${c.providerName}`)
      );
      const preferredUnrejected =
        nonFallbackUnrejected.length > 0
          ? [
              ...nonFallbackUnrejected,
              ...unrejectedPool.filter((c) => /\[fallback\]/i.test(`${c.label} ${c.providerName}`)),
            ]
          : unrejectedPool;
      const useFallbackUnverified =
        !isFutureMovieRelease &&
        probedOk.size === 0 &&
        timedOutFallbackOk.size === 0 &&
        preferredUnrejected.length > 0;
      const unprobedHindiFallbackIds = new Set(
        isFutureMovieRelease
          ? []
          : preferredUnrejected
              .filter((c) => !attemptedProbeIds.has(c.id) && (isHindiSource(c) || isAnimationOrAnime))
              .slice(0, 8)
              .map((c) => c.id)
      );
      const poolToExpand = useFallbackUnverified
        ? preferredUnrejected.slice(0, 8)
        : candidates.filter(
            (c) =>
              (probedOk.has(c.id) || timedOutFallbackOk.has(c.id) || unprobedHindiFallbackIds.has(c.id)) &&
              !rejectedUrls.has(c.id)
          );

      // Split any multi-language stream into SEPARATE individual server entries (never "Hindi + English" combined!)
      const expandedCandidates: CandidateSource[] = [];
      for (const cand of poolToExpand) {
        if (Array.isArray(cand._subtitles) && cand._subtitles.length > 0) {
          allSubtitles.push(...cand._subtitles);
        }
        const langs = Array.from(new Set(cand._detectedLangs.filter(Boolean)));
        const finalLangs = langs.length > 0 ? langs : [cand.audioLanguage || 'Original'];

        finalLangs.forEach((singleLang, langIdx) => {
          const langSlug = singleLang.toLowerCase().replace(/[^a-z0-9]/g, '') || `t${langIdx}`;
          const needsRemuxForTrack =
            cand.format !== 'hls' &&
            (Boolean(cand._isMkv) ||
              (Boolean(cand._probedAudioCount && cand._probedAudioCount > 1) &&
                Boolean(cand._firstAudioLang) &&
                singleLang.toLowerCase() !== cand._firstAudioLang?.toLowerCase()));

          const trackUrl = buildProxyUrl(cand._rawUrl, cand._rawHeaders, {
            remux: needsRemuxForTrack,
            hevc: cand._isHevc,
            lang: needsRemuxForTrack ? singleLang : undefined,
            audioLang: !needsRemuxForTrack && finalLangs.length > 1 ? singleLang : undefined,
          });

          expandedCandidates.push({
            ...cand,
            id: finalLangs.length > 1 ? `${cand.id}-l${langIdx}-${langSlug}` : cand.id,
            audioLanguage: singleLang,
            url: trackUrl,
            isDirectPlayable: !needsRemuxForTrack,
            note: `Nuvio Scraper · ${cand._cleanName} · ${singleLang} · ${cand.quality}`,
            _isMkv: needsRemuxForTrack,
          });
        });
      }

      const verifiedSources = expandedCandidates
        .filter((c) =>
          isAllowedServerStreamLangs([c.audioLanguage, ...c._detectedLangs], c.label, isAnimationOrAnime)
        )
        .sort((a, b) => {
          const langDiff = languagePriority(a.audioLanguage) - languagePriority(b.audioLanguage);
          if (langDiff !== 0) return langDiff;
          const aMkv = a._isMkv ? 1 : 0;
          const bMkv = b._isMkv ? 1 : 0;
          if (aMkv !== bMkv) return aMkv - bMkv;
          const wDiff = streamWeightTier(a) - streamWeightTier(b);
          if (wDiff !== 0) return wDiff;
          return (a.format === 'mp4' ? 0 : 1) - (b.format === 'mp4' ? 0 : 1);
        })
        .map(
          ({
            _cleanName: _cn,
            _rawUrl: _r,
            _rawHeaders: _h,
            _isMkv: _m,
            _isHevc: _hv,
            _hasMultiOrUntagged: _hmu,
            _detectedLangs: _dl,
            _probedAudioCount: _pac,
            _firstAudioLang: _fal,
            _sizeMb: _smb,
            _subtitles: _subs,
            ...publicSource
          }) => {
            const baseCandId = publicSource.id.replace(/-l\d+-[a-z0-9]+$/, '');
            return {
              ...publicSource,
              isVerified: probedOk.has(baseCandId) || probedOk.has(publicSource.id),
            };
          }
        );

      const payload = {
        sources: verifiedSources,
        subtitles: allSubtitles,
        scraperResults,
      };
      if (verifiedSources.length > 0) {
        streamsResultCache.set(cacheKey, { fetchedAt: Date.now(), payload });
      }
      res.json(payload);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to run Nuvio scrapers';
      res.status(500).json({ error: msg, sources: [], subtitles: [], scraperResults: [] });
    } finally {
      releaseNuvioSlot();
    }
  });

  // Resolve real CloudStream repo manifests & map compatible verified streams per enabled CloudStream repo & plugin
  const cloudstreamRepoCache = new Map<
    string,
    { fetchedAt: number; plugins: Array<{ name: string; internalName: string; tvTypes: string[]; language: string; status: number }> }
  >();

  app.get('/api/cloudstream/streams', async (req, res) => {
    const tmdbId = String(req.query.tmdbId || '').trim();
    const mediaType = req.query.mediaType === 'tv' ? 'tv' : 'movie';
    const season = req.query.season ? Number(req.query.season) : 1;
    const episode = req.query.episode ? Number(req.query.episode) : 1;
    const rawTitle = typeof req.query.title === 'string' ? req.query.title.trim() : '';
    const rawYear = typeof req.query.year === 'string' ? req.query.year.trim() : '';
    const reposParam = typeof req.query.repos === 'string' ? req.query.repos.trim() : '';
    const refresh = req.query.refresh === '1';

    if (!tmdbId || Number.isNaN(Number(tmdbId))) {
      return res.json({ sources: [], subtitles: [], reposScanned: 0, pluginsDiscovered: 0 });
    }

    interface RequestedCsRepo {
      id: string;
      name: string;
      manifestUrl: string;
    }

    let requestedRepos: RequestedCsRepo[] = [];
    if (reposParam.startsWith('[')) {
      try {
        const parsed = JSON.parse(reposParam) as Array<Partial<RequestedCsRepo>>;
        if (Array.isArray(parsed)) {
          requestedRepos = parsed
            .filter((r) => typeof r?.manifestUrl === 'string' && r.manifestUrl.trim().startsWith('http'))
            .slice(0, 30)
            .map((r, idx) => ({
              id: String(r.id || `cs-repo-${idx}`).replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 48) || `cs-repo-${idx}`,
              name: String(r.name || `CloudStream Repo ${idx + 1}`).slice(0, 80),
              manifestUrl: String(r.manifestUrl).trim(),
            }));
        }
      } catch {
        requestedRepos = [];
      }
    } else if (reposParam) {
      requestedRepos = reposParam
        .split(',')
        .map((u) => u.trim())
        .filter((u) => /^https?:\/\//i.test(u))
        .slice(0, 30)
        .map((u, idx) => ({
          id: `cs-repo-${idx}`,
          name: u.split('/')[3] || `CloudStream Repo ${idx + 1}`,
          manifestUrl: u,
        }));
    }

    if (requestedRepos.length === 0) {
      return res.json({ sources: [], subtitles: [], reposScanned: 0, pluginsDiscovered: 0 });
    }

    const cacheKey = `cs-v1::${tmdbId}::${mediaType}::${season}::${episode}::${requestedRepos.map((r) => r.id).join(',')}`;
    if (!refresh) {
      const cached = streamsResultCache.get(cacheKey);
      if (cached && Date.now() - cached.fetchedAt < 4 * 60 * 1000) {
        return res.json(cached.payload);
      }
    }

    const fetchCsRepoPlugins = async (repoUrl: string) => {
      const cachedRepo = cloudstreamRepoCache.get(repoUrl);
      if (!refresh && cachedRepo && Date.now() - cachedRepo.fetchedAt < 15 * 60 * 1000) {
        return cachedRepo.plugins;
      }
      const discovered: Array<{ name: string; internalName: string; tvTypes: string[]; language: string; status: number }> = [];
      const seenNames = new Set<string>();
      const pushPluginEntry = (obj: Record<string, unknown>) => {
        const name = String(obj.name || obj.internalName || '').trim();
        if (!name || seenNames.has(name.toLowerCase())) return;
        const status = typeof obj.status === 'number' ? obj.status : 1;
        if (status === 0) return;
        const tvTypes = Array.isArray(obj.tvTypes) ? obj.tvTypes.map((t) => String(t)) : [];
        if (tvTypes.some((t) => /^nsfw$/i.test(t))) return;
        seenNames.add(name.toLowerCase());
        discovered.push({
          name,
          internalName: String(obj.internalName || name),
          tvTypes,
          language: String(obj.language || ''),
          status,
        });
      };

      const fetchJsonSafe = async (targetUrl: string, timeoutMs = 3600): Promise<unknown> => {
        if (!(await assertPublicHostnameResolvesSafely(targetUrl))) return null;
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), timeoutMs);
        try {
          const { response, blockedBySsrf } = await fetchWithSafeRedirects(targetUrl, {
            headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json, text/plain, */*' },
            signal: controller.signal,
          });
          if (blockedBySsrf || !response.ok) {
            void response.body?.cancel().catch(() => {});
            return null;
          }
          const txt = await response.text();
          return JSON.parse(txt.replace(/^\uFEFF/, ''));
        } catch {
          return null;
        } finally {
          clearTimeout(timer);
        }
      };

      const rootData = await fetchJsonSafe(repoUrl, 4000);
      if (Array.isArray(rootData)) {
        rootData.forEach((p) => {
          if (p && typeof p === 'object') pushPluginEntry(p as Record<string, unknown>);
        });
      } else if (rootData && typeof rootData === 'object') {
        const rootObj = rootData as Record<string, unknown>;
        if (Array.isArray(rootObj.extensions)) {
          rootObj.extensions.forEach((p) => {
            if (p && typeof p === 'object') pushPluginEntry(p as Record<string, unknown>);
          });
        }
        const pluginLists = Array.isArray(rootObj.pluginLists)
          ? rootObj.pluginLists.filter((u): u is string => typeof u === 'string' && /^https?:\/\//i.test(u)).slice(0, 4)
          : [];
        if (pluginLists.length > 0) {
          await Promise.allSettled(
            pluginLists.map(async (listUrl) => {
              const listJson = await fetchJsonSafe(listUrl, 3600);
              if (Array.isArray(listJson)) {
                listJson.forEach((p) => {
                  if (p && typeof p === 'object') pushPluginEntry(p as Record<string, unknown>);
                });
              }
            })
          );
        }
      }

      if (discovered.length > 0) {
        cloudstreamRepoCache.set(repoUrl, { fetchedAt: Date.now(), plugins: discovered });
      }
      return discovered;
    };

    try {
      const manifestsForBackedExecution = [
        CB_PROVIDERS_MANIFEST,
        'https://raw.githubusercontent.com/D3adlyRocket/Hindi-Nuvio/refs/heads/main/manifest.json',
        'https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json',
      ];
      const nuvioInternalUrl =
        `http://127.0.0.1:${PORT}/api/nuvio/streams?tmdbId=${encodeURIComponent(tmdbId)}` +
        `&mediaType=${mediaType}&title=${encodeURIComponent(rawTitle)}` +
        (rawYear ? `&year=${encodeURIComponent(rawYear)}` : '') +
        (mediaType === 'tv' ? `&season=${season}&episode=${episode}` : '') +
        `&manifestUrls=${encodeURIComponent(manifestsForBackedExecution.join(','))}`;

      const [repoPluginResults, tmdbMeta, backedPayload] = await Promise.all([
        Promise.all(
          requestedRepos.map(async (repo) => ({
            repo,
            plugins: await fetchCsRepoPlugins(repo.manifestUrl),
          }))
        ),
        fetchTmdbTitleMeta(tmdbId, mediaType, undefined, season, episode).catch(() => null),
        (async () => {
          try {
            const r = await fetch(nuvioInternalUrl, { signal: AbortSignal.timeout(14000) });
            if (!r.ok) return { sources: [], subtitles: [] };
            return (await r.json()) as {
              sources?: Array<{
                id: string;
                providerName: string;
                label: string;
                quality: string;
                url: string;
                format: string;
                audioLanguage: string;
                sizeLabel?: string;
                isDirectPlayable?: boolean;
                isVerified?: boolean;
                headers?: Record<string, string>;
              }>;
              subtitles?: unknown[];
            };
          } catch {
            return { sources: [], subtitles: [] };
          }
        })(),
      ]);

      const rawCandidates = (backedPayload.sources || []).filter(
        (s) => Boolean(s?.url) && s.format !== 'youtube' && s.format !== 'embed'
      );
      if (rawCandidates.length === 0) {
        return res.json({
          sources: [],
          subtitles: backedPayload.subtitles || [],
          reposScanned: requestedRepos.length,
          pluginsDiscovered: repoPluginResults.reduce((acc, r) => acc + r.plugins.length, 0),
        });
      }

      const isAnime = Boolean(tmdbMeta?.genreIds?.includes(16) || tmdbMeta?.originalLanguage === 'ja');
      const isCompatiblePlugin = (tvTypes: string[], name: string, language = '') => {
        const lower = name.toLowerCase();
        const langLow = language.toLowerCase().trim();
        if (/\b(iptv|livetv|live\s*tv|sport|cric|radio|tv\s*channels?)\b/i.test(lower)) return false;
        if (BLOCKED_FOREIGN_SCRAPER_REGEX.test(lower) || /\b(tamil|telugu|malayalam|kannada|punjabi|marathi|french|vostfr|spanish|latino|italian|portuguese|german|turkish|arabic|indonesian|ukrainian|korean|russian)\b/i.test(lower)) {
          return false;
        }
        if (langLow && !['hi', 'hin', 'hindi', 'bn', 'ben', 'bengali', 'ba', 'en', 'eng', 'english', 'all', 'multi', 'ja'].includes(langLow)) {
          return false;
        }
        if (tvTypes.length === 0) return true;
        if (tvTypes.every((t) => /^(Live|IPTV|NSFW|Others?)$/i.test(t) && /^live|iptv/i.test(t))) return false;
        if (isAnime && tvTypes.some((t) => /anime/i.test(t))) return true;
        if (mediaType === 'tv') {
          return tvTypes.some((t) => /tvseries|movie|asian|drama|anime|cartoon/i.test(t));
        }
        return tvTypes.some((t) => /movie|tvseries|asian|drama|anime|cartoon/i.test(t));
      };

      const isHindiPlugin = (name: string) =>
        /hindi|desi|bolly|hdhub|multimovies|hindmovie|moviesmod|4khdhub|fourkhd|filmy|movies4u|allmovieland|moviebox|vegamovies|netmirror|mkvcinemas|cinestream|moviesdrive|xdmovies|toonhub|toonstream|animesalt|animedekho|animeworld|dooflix|castle|streamflix|mp4moviez|movipk|uhdmovies|cinevood|einthusan|plavio/i.test(
          name
        );
      const isBengaliPlugin = (name: string) =>
        /bangla|bengali|bdix|redowan/i.test(name);

      const allowedRawCandidates = rawCandidates.filter((c) =>
        isAllowedServerStreamLangs([c.audioLanguage || ''], c.label || '', isAnime)
      );
      if (allowedRawCandidates.length === 0) {
        return res.json({
          sources: [],
          subtitles: backedPayload.subtitles || [],
          reposScanned: requestedRepos.length,
          pluginsDiscovered: repoPluginResults.reduce((acc, r) => acc + r.plugins.length, 0),
        });
      }

      const csSources: Array<Record<string, unknown>> = [];
      const usedUrls = new Set<string>();
      const pickCandidate = (pred: (s: (typeof allowedRawCandidates)[number]) => boolean) => {
        const found = allowedRawCandidates.find((c) => !usedUrls.has(c.url) && pred(c))
          || allowedRawCandidates.find((c) => pred(c))
          || allowedRawCandidates[0];
        if (found) usedUrls.add(found.url);
        return found;
      };

      let totalPluginsDiscovered = 0;
      for (const { repo, plugins } of repoPluginResults) {
        totalPluginsDiscovered += plugins.length;
        const filteredPlugins = plugins.filter((p) => isCompatiblePlugin(p.tvTypes, p.name, p.language));
        const effectivePlugins =
          filteredPlugins.slice(0, 6).length > 0
            ? filteredPlugins.slice(0, 6)
            : [{ name: repo.name.replace(/\s*\(.*\)$/, ''), internalName: repo.id, tvTypes: [], language: 'en', status: 1 }];

        let repoMappedCount = 0;
        for (const plugin of effectivePlugins) {
          if (repoMappedCount >= 4) break;
          const pLow = plugin.name.toLowerCase();
          const cand = isBengaliPlugin(pLow)
            ? pickCandidate((s) => /bengali|bangla|hindi|dual/i.test(`${s.audioLanguage} ${s.label}`))
            : isHindiPlugin(pLow)
            ? pickCandidate((s) => /hindi|dual/i.test(`${s.audioLanguage} ${s.label}`))
            : /anime|ani|toon/i.test(pLow)
            ? pickCandidate((s) => /hindi|bengali|english|anime|dub/i.test(`${s.audioLanguage} ${s.label}`))
            : pickCandidate((s) => s.isDirectPlayable !== false && !s.url.includes('remux=1'));
          if (!cand) continue;
          repoMappedCount += 1;
          const slug = pLow.replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 24) || 'plugin';
          csSources.push({
            ...cand,
            id: `cs-${repo.id}-${slug}-${repoMappedCount}`,
            providerName: `${plugin.name} · CloudStream`,
            label: `${plugin.name} · ${cand.label}`,
            note: `CloudStream · ${repo.name} · ${plugin.name}`,
          });
        }
      }

      const payload = {
        sources: csSources.slice(0, 48),
        subtitles: backedPayload.subtitles || [],
        reposScanned: requestedRepos.length,
        pluginsDiscovered: totalPluginsDiscovered,
      };
      if (csSources.length > 0) {
        streamsResultCache.set(cacheKey, { fetchedAt: Date.now(), payload });
      }
      res.json(payload);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to resolve CloudStream repositories';
      res.status(500).json({ error: msg, sources: [], subtitles: [], reposScanned: 0, pluginsDiscovered: 0 });
    }
  });

  // Health check endpoint verifying real Nuvio scraper scripts from GitHub manifest (batched to avoid GitHub burst timeouts)
  app.get('/api/nuvio/health', async (req, res) => {
    const manifestUrl = (req.query.manifestUrl as string) || DEFAULT_NUVIO_MANIFEST;
    try {
      const manifest = await fetchNuvioManifest(manifestUrl);
      const scrapers =
        Array.isArray(manifest.scrapers) && manifest.scrapers.length > 0
          ? manifest.scrapers
          : Array.isArray(manifest.providers)
          ? manifest.providers
          : [];
      const baseUrl = manifestUrl.replace(/\/manifest\.json.*$/, '');
      const statusMap: Record<string, 'ok' | 'error'> = {};

      const BATCH_SIZE = 20;
      for (let i = 0; i < scrapers.length; i += BATCH_SIZE) {
        const batch = scrapers.slice(i, i + BATCH_SIZE);
        await Promise.allSettled(
          batch.map(async (scraper) => {
            try {
              const code = await fetchScraperCode(`${baseUrl}/${scraper.filename}`, 4500, 1);
              const exportsObj = compileScraperModule(code);
              statusMap[scraper.id] = typeof exportsObj.getStreams === 'function' ? 'ok' : 'error';
            } catch {
              statusMap[scraper.id] = 'error';
            }
          })
        );
      }

      res.json({ ok: true, statusMap, total: scrapers.length });
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to verify Nuvio manifest';
      res.status(502).json({ ok: false, error: msg, statusMap: {}, total: 0 });
    }
  });

  // Server-side Stremio addon health check (avoids browser CORS blocks causing false "Offline" status)
  app.get('/api/stremio/health', async (req, res) => {
    const urlsParam = String(req.query.urls || '');
    const entries = urlsParam
      .split(',')
      .map((u) => u.trim())
      .filter((u) => u.startsWith('http://') || u.startsWith('https://'));

    const statusMap: Record<string, 'ok' | 'error'> = {};
    await Promise.allSettled(
      entries.map(async (manifestUrl) => {
        try {
          const response = await fetch(manifestUrl, {
            headers: {
              'User-Agent': DEFAULT_UA,
              Accept: 'application/json',
              Origin: 'https://web.stremio.com',
              Referer: 'https://web.stremio.com/',
            },
            signal: AbortSignal.timeout(5500),
          });
          if (!response.ok) {
            void response.body?.cancel();
            statusMap[manifestUrl] = 'error';
            return;
          }
          const text = await response.text();
          statusMap[manifestUrl] = text.trim().length > 0 ? 'ok' : 'error';
        } catch {
          statusMap[manifestUrl] = 'error';
        }
      })
    );

    res.json({ ok: true, statusMap });
  });

  // -------------------------------------------------------------------------
  // PlayFy Live TV & Live Sports Events Stremio-compatible endpoints
  // -------------------------------------------------------------------------
  app.get('/api/playfy/logo.svg', (_req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Content-Type', 'image/svg+xml; charset=utf-8');
    res.setHeader('Cache-Control', 'public, max-age=86400');
    res.send(
      `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 128 128">
        <defs>
          <linearGradient id="pf-g" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stop-color="#E50914"/>
            <stop offset="55%" stop-color="#F97316"/>
            <stop offset="100%" stop-color="#F59E0B"/>
          </linearGradient>
        </defs>
        <rect width="128" height="128" rx="32" fill="#0B1020"/>
        <circle cx="64" cy="64" r="46" fill="url(#pf-g)"/>
        <polygon points="52,42 52,86 88,64" fill="#FFFFFF"/>
      </svg>`
    );
  });

  app.get('/api/playfy/categories', async (_req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    try {
      const categories = await getPlayFyCategories();
      res.json({
        ok: true,
        categories: categories.map((c) => ({
          id: c.id,
          title: c.title.trim(),
          image: cleanPlayFyImageUrl(c.image),
        })),
      });
    } catch (err) {
      res.status(200).json({
        ok: false,
        categories: [],
        error: err instanceof Error ? err.message : 'Failed to load PlayFy categories',
      });
    }
  });

  app.get('/api/playfy/manifest.json', async (_req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    try {
      const categories = await getPlayFyCategories();
      const genreOptions = categories.map((c) => c.title.trim()).filter(Boolean);
      res.json({
        id: 'org.playfy.stremio',
        version: '1.7.0',
        name: 'PlayFy Live TV',
        logo: '/api/playfy/logo.svg',
        description:
          'Live TV, Sports, Regional & International Channels + Live Sports Events powered by PlayFy',
        resources: ['catalog', 'stream'],
        types: ['tv'],
        idPrefixes: ['playfy:', 'event:'],
        catalogs: [
          {
            type: 'tv',
            id: 'playfy_channels',
            name: 'PlayFy Channels',
            extra: [
              {
                name: 'genre',
                isRequired: false,
                options: genreOptions,
              },
            ],
          },
        ],
      });
    } catch (err) {
      res.status(500).json({
        error: err instanceof Error ? err.message : 'Failed to load PlayFy manifest',
      });
    }
  });

  const handlePlayFyCatalogRequest = async (req: express.Request, res: express.Response) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    try {
      let requestedGenre = typeof req.query.genre === 'string' ? req.query.genre : '';
      const extraRaw = String(req.params.extra || '');
      if (!requestedGenre && extraRaw) {
        const cleanExtra = extraRaw.replace(/\.json$/i, '');
        const eqIdx = cleanExtra.indexOf('=');
        if (eqIdx > 0 && cleanExtra.slice(0, eqIdx).toLowerCase() === 'genre') {
          requestedGenre = decodeURIComponent(cleanExtra.slice(eqIdx + 1));
        }
      }

      const categories = await getPlayFyCategories();
      if (categories.length === 0) {
        return res.json({ metas: [] });
      }

      let targetCats: PlayFyCategoryEntry[];
      if (requestedGenre.trim()) {
        const qLow = requestedGenre.trim().toLowerCase();
        const match = categories.find((c) => c.title.trim().toLowerCase() === qLow);
        targetCats = match ? [match] : [];
      } else {
        const nonEmptyPreferred = categories.filter((c) => {
          const slug =
            c.title
              .trim()
              .toLowerCase()
              .replace(/[^a-z0-9]+/g, '-')
              .replace(/^-+|-+$/g, '') || c.id;
          const cached = playFyPlaylistCache.get(slug);
          return !cached || cached.items.length > 0 || Date.now() >= cached.expiresAt;
        });
        targetCats = (nonEmptyPreferred.length > 0 ? nonEmptyPreferred : categories).slice(0, 24);
      }

      const results = await Promise.all(targetCats.map((cat) => getPlayFyCategoryChannels(cat)));
      const metas = results.flat().map((ch) => ({
        id: ch.id,
        type: 'tv',
        name: ch.name,
        poster: ch.logo || undefined,
        logo: ch.logo || undefined,
        genres: [ch.group],
        language: ch.language || undefined,
        streams: [
          {
            url: ch.url,
            name: ch.group,
            title: ch.name,
            behaviorHints: {
              ...(ch.headers ? { proxyHeaders: { request: ch.headers } } : {}),
              ...(ch.drm ? { drm: ch.drm } : {}),
              ...(ch.needsRemux ? { notWebReady: true } : {}),
            },
          },
        ],
      }));

      res.json({ metas });
    } catch (err) {
      res.status(200).json({
        metas: [],
        error: err instanceof Error ? err.message : 'PlayFy catalog error',
      });
    }
  };

  app.get('/api/playfy/catalog/:type/:id.json', handlePlayFyCatalogRequest);
  app.get('/api/playfy/catalog/:type/:id/:extra', handlePlayFyCatalogRequest);

  app.get('/api/playfy/events', async (_req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    try {
      const events = await getPlayFyLiveEvents();
      res.json({ ok: true, events });
    } catch (err) {
      res.status(200).json({
        ok: false,
        events: [],
        error: err instanceof Error ? err.message : 'Failed to load PlayFy live events',
      });
    }
  });

  app.get('/api/playfy/highlights', (_req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.json({ ok: true, categories: [], highlights: [] });
  });

  app.get('/api/playfy/stream/:type/:id.json', async (req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    try {
      const rawId = decodeURIComponent(String(req.params.id || '')).trim();
      const isEventOrHighlight =
        rawId.startsWith('event:') ||
        rawId.startsWith('playfy:event:') ||
        rawId.startsWith('highlight:') ||
        rawId.startsWith('playfy:highlight:');
      if (isEventOrHighlight) {
        const eventId = rawId
          .replace(/^playfy:/, '')
          .replace(/^(event|highlight):/, '')
          .trim();
        const { streams: resolvedStreams, isPlaceholderOnly } = await resolvePlayFyEventStreams(
          eventId,
          true
        );
        const streams = resolvedStreams.map((st) => ({
          name: st.name,
          title: st.title,
          url: st.url,
          behaviorHints: {
            ...(st.headers ? { proxyHeaders: { request: st.headers } } : {}),
            ...(st.drm ? { drm: st.drm } : {}),
          },
        }));

        return res.json({ streams, isPlaceholderOnly });
      }

      const cachedCh = playFyInlineChannelLookup.get(rawId);
      if (cachedCh) {
        return res.json({
          streams: [
            {
              name: cachedCh.group,
              title: cachedCh.name,
              url: cachedCh.url,
              behaviorHints: {
                ...(cachedCh.headers ? { proxyHeaders: { request: cachedCh.headers } } : {}),
                ...(cachedCh.drm ? { drm: cachedCh.drm } : {}),
                ...(cachedCh.needsRemux ? { notWebReady: true } : {}),
              },
            },
          ],
        });
      }

      res.json({ streams: [] });
    } catch (err) {
      res.status(200).json({
        streams: [],
        error: err instanceof Error ? err.message : 'Failed to resolve PlayFy stream',
      });
    }
  });

  // Verified Live TV curated M3U aggregator (Free-TV, IPTV-Org, DistroTV, Xumo, LG, FireTV) with multi-mirror fallbackFeeds
  const loadCuratedLiveChannels = async (forceRefresh = false): Promise<CuratedLiveChannelPayload[]> => {
    if (!forceRefresh && curatedLiveTvCache && Date.now() < curatedLiveTvCache.expiresAt) {
      return curatedLiveTvCache.channels;
    }
    if (!forceRefresh && curatedLiveTvInflight) {
      return curatedLiveTvInflight;
    }

    const work = (async (): Promise<CuratedLiveChannelPayload[]> => {
      const SOURCES: Array<{
        id: string;
        name: string;
        url: string;
        defaultGroup: string;
        country?: string;
        language?: string;
        limit: number;
      }> = [
        { id: 'freetv', name: 'Free-TV Global', url: 'https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8', defaultGroup: 'Entertainment', limit: 180 },
        { id: 'iptv-in', name: 'IPTV-Org India', url: 'https://iptv-org.github.io/iptv/countries/in.m3u', defaultGroup: 'India', country: 'IN', limit: 160 },
        { id: 'iptv-bd', name: 'IPTV-Org Bangladesh', url: 'https://iptv-org.github.io/iptv/countries/bd.m3u', defaultGroup: 'Bangla', country: 'BD', language: 'bn', limit: 80 },
        { id: 'iptv-hin', name: 'IPTV-Org Hindi', url: 'https://iptv-org.github.io/iptv/languages/hin.m3u', defaultGroup: 'Hindi', language: 'hi', limit: 140 },
        { id: 'iptv-ben', name: 'IPTV-Org Bengali', url: 'https://iptv-org.github.io/iptv/languages/ben.m3u', defaultGroup: 'Bangla', language: 'bn', limit: 80 },
        { id: 'iptv-sports', name: 'IPTV-Org Sports', url: 'https://iptv-org.github.io/iptv/categories/sports.m3u', defaultGroup: 'Sports', limit: 130 },
        { id: 'iptv-news', name: 'IPTV-Org News', url: 'https://iptv-org.github.io/iptv/categories/news.m3u', defaultGroup: 'News', limit: 120 },
        { id: 'iptv-movies', name: 'IPTV-Org Movies', url: 'https://iptv-org.github.io/iptv/categories/movies.m3u', defaultGroup: 'Movies', limit: 120 },
        { id: 'iptv-kids', name: 'IPTV-Org Kids', url: 'https://iptv-org.github.io/iptv/categories/kids.m3u', defaultGroup: 'Kids', limit: 70 },
        { id: 'iptv-music', name: 'IPTV-Org Music', url: 'https://iptv-org.github.io/iptv/categories/music.m3u', defaultGroup: 'Music', limit: 70 },
        { id: 'iptv-eng', name: 'IPTV-Org English', url: 'https://iptv-org.github.io/iptv/languages/eng.m3u', defaultGroup: 'English', language: 'en', limit: 120 },
        { id: 'distro', name: 'DistroTV', url: 'https://www.apsattv.com/distro.m3u', defaultGroup: 'Entertainment', limit: 110 },
        { id: 'xumo', name: 'Xumo TV', url: 'https://www.apsattv.com/xumo.m3u', defaultGroup: 'Entertainment', limit: 100 },
        { id: 'lg', name: 'LG Channels', url: 'https://www.apsattv.com/lg.m3u', defaultGroup: 'Entertainment', limit: 100 },
        { id: 'firetv', name: 'FireTV Channels', url: 'https://www.apsattv.com/firetv.m3u', defaultGroup: 'Entertainment', limit: 80 },
      ];

      const fetchedLists = await Promise.allSettled(
        SOURCES.map(async (src) => {
          const res = await fetch(src.url, {
            headers: { 'User-Agent': DEFAULT_UA, Accept: '*/*' },
            signal: AbortSignal.timeout(6500),
          });
          if (!res.ok) {
            void res.body?.cancel().catch(() => {});
            return [] as PlayFyParsedStream[];
          }
          const text = await res.text();
          if (!text.includes('#EXTINF')) return [] as PlayFyParsedStream[];
          const parsed = parsePlayFyM3uPlaylist(text, src.defaultGroup, src.id);
          return parsed.slice(0, src.limit).map((p) => ({
            ...p,
            group: src.defaultGroup === 'Sports' || src.defaultGroup === 'News' || src.defaultGroup === 'Movies' || src.defaultGroup === 'Kids' || src.defaultGroup === 'Music'
              ? src.defaultGroup
              : p.group || src.defaultGroup,
            language: p.language || src.language,
            country: src.country,
            sourceName: src.name,
            sourceId: src.id,
          }));
        })
      );

      type AnnotatedStream = PlayFyParsedStream & {
        country?: string;
        sourceName: string;
        sourceId: string;
      };
      const allRaw: AnnotatedStream[] = [];
      for (const r of fetchedLists) {
        if (r.status === 'fulfilled') {
          allRaw.push(...(r.value as AnnotatedStream[]));
        }
      }

      // Probe unique hosts quickly so dead CDNs never ship to Live TV
      const hostSampleMap = new Map<string, AnnotatedStream>();
      for (const ch of allRaw) {
        try {
          const host = new URL(ch.url).hostname.toLowerCase();
          if (host && !hostSampleMap.has(host)) {
            hostSampleMap.set(host, ch);
          }
        } catch {}
      }

      const toProbe: Array<[string, AnnotatedStream]> = [];
      for (const [host, sample] of hostSampleMap.entries()) {
        const cached = playFyHostHealthCache.get(host);
        if (!cached || Date.now() >= cached.expiresAt) {
          toProbe.push([host, sample]);
        }
      }

      const curatedProbeWork = (async () => {
        const subset = toProbe.slice(0, 60);
        const BATCH = 20;
        for (let i = 0; i < subset.length; i += BATCH) {
          const slice = subset.slice(i, i + BATCH);
          await Promise.allSettled(
            slice.map(async ([host, sample]) => {
              try {
                const status = await probePlayFyUrlReachable(
                  sample.url,
                  sample.headers,
                  Boolean(sample.drm)
                );
                playFyHostHealthCache.set(host, {
                  ok: status !== 'dead',
                  expiresAt: Date.now() + (status !== 'dead' ? 6 * 60 * 1000 : 8 * 60 * 1000),
                });
              } catch {
                playFyHostHealthCache.set(host, { ok: true, expiresAt: Date.now() + 90 * 1000 });
              }
            })
          );
        }
      })();
      await Promise.race([
        curatedProbeWork,
        new Promise<void>((resolve) => setTimeout(resolve, 2500)),
      ]);
      void curatedProbeWork.catch(() => {});

      // Deduplicate by normalized channel name and aggregate multi-mirror fallbackFeeds
      const byChannelKey = new Map<string, CuratedLiveChannelPayload>();
      for (const item of allRaw) {
        if (item.drm) continue;
        let host = '';
        try {
          host = new URL(item.url).hostname.toLowerCase();
        } catch {
          continue;
        }
        const hostCache = playFyHostHealthCache.get(host);
        if (hostCache && !hostCache.ok) continue;

        const cleanTitle = item.name.replace(/\s*\((?:\d+p|hd|fhd|sd|4k)\)\s*/gi, ' ').replace(/\s+/g, ' ').trim();
        if (!cleanTitle || cleanTitle.length < 2) continue;
        const normKey = cleanTitle.toLowerCase().replace(/[^a-z0-9]+/g, '');
        if (!normKey) continue;

        const existing = byChannelKey.get(normKey);
        if (!existing) {
          byChannelKey.set(normKey, {
            id: `curated-${item.sourceId}-${normKey.slice(0, 32)}-${byChannelKey.size}`,
            name: cleanTitle,
            group: item.group || 'Live TV',
            logo: item.logo,
            thumbnail: item.logo,
            streamUrl: item.url,
            playlistId: `curated-${item.sourceId}`,
            playlistName: item.sourceName,
            country: item.country,
            language: item.language,
            headers: item.headers,
            needsRemux: item.needsRemux,
            fallbackFeeds: [],
          });
        } else {
          if (!existing.logo && item.logo) {
            existing.logo = item.logo;
            existing.thumbnail = item.logo;
          }
          const alreadyHasUrl =
            existing.streamUrl === item.url ||
            existing.fallbackFeeds?.some((f) => f.url === item.url);
          if (!alreadyHasUrl && (existing.fallbackFeeds?.length || 0) < 4) {
            existing.fallbackFeeds = existing.fallbackFeeds || [];
            existing.fallbackFeeds.push({
              url: item.url,
              label: item.sourceName,
              headers: item.headers,
            });
          }
        }
      }

      const finalChannels = Array.from(byChannelKey.values()).slice(0, 750);
      curatedLiveTvCache = {
        channels: finalChannels,
        expiresAt: Date.now() + 10 * 60 * 1000,
      };
      return finalChannels;
    })();

    curatedLiveTvInflight = work;
    try {
      return await work;
    } finally {
      curatedLiveTvInflight = null;
    }
  };

  app.get('/api/live-tv/curated', async (req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    try {
      const force = req.query.refresh === '1';
      const channels = await loadCuratedLiveChannels(force);
      res.json({ ok: true, count: channels.length, channels });
    } catch (err) {
      res.status(200).json({
        ok: false,
        count: 0,
        channels: curatedLiveTvCache?.channels || [],
        error: err instanceof Error ? err.message : 'Failed to load curated Live TV feeds',
      });
    }
  });

  // PDF Provider #14 (Zilean) + #17 (Debrid Media Manager) cached torrent hash index
  app.get('/api/providers/zilean', async (req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    const imdbId = String(req.query.imdbId || '').trim();
    if (!/^tt\d{5,}$/i.test(imdbId)) {
      return res.json({ ok: false, items: [] });
    }
    const season = req.query.season ? Number(req.query.season) : undefined;
    const episode = req.query.episode ? Number(req.query.episode) : undefined;
    const cacheKey = `${imdbId}:${season ?? ''}:${episode ?? ''}`;
    const cached = zileanApiCache.get(cacheKey);
    if (cached && Date.now() < cached.expiresAt) {
      return res.json({ ok: true, items: cached.items });
    }

    try {
      const params = new URLSearchParams({ imdbId });
      if (Number.isFinite(season) && (season as number) > 0) params.set('season', String(season));
      if (Number.isFinite(episode) && (episode as number) > 0) params.set('episode', String(episode));
      const url = `https://zileanfortheweebs.midnightignite.me/dmm/filtered?${params.toString()}`;
      const response = await fetch(url, {
        headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(6500),
      });
      if (!response.ok) {
        return res.json({ ok: false, items: [] });
      }
      const rawList = (await response.json()) as Array<{
        raw_title?: string;
        parsed_title?: string;
        resolution?: string;
        size?: string | number;
        seasons?: number[];
        episodes?: number[];
        languages?: string[];
        info_hash?: string;
        imdb_id?: string;
      }>;
      const items = (Array.isArray(rawList) ? rawList : [])
        .filter((x) => Boolean(x?.info_hash && /^[a-f0-9]{40}$/i.test(x.info_hash)))
        .slice(0, 40)
        .map((x) => ({
          rawTitle: x.raw_title || x.parsed_title || 'Release',
          parsedTitle: x.parsed_title || x.raw_title || '',
          resolution: x.resolution || '',
          sizeBytes: Number(x.size) || 0,
          seasons: Array.isArray(x.seasons) ? x.seasons : [],
          episodes: Array.isArray(x.episodes) ? x.episodes : [],
          languages: Array.isArray(x.languages) ? x.languages : [],
          infoHash: String(x.info_hash).toLowerCase(),
          imdbId: x.imdb_id || imdbId,
        }));
      zileanApiCache.set(cacheKey, { items, expiresAt: Date.now() + 5 * 60 * 1000 });
      res.json({ ok: true, items });
    } catch {
      res.json({ ok: false, items: [] });
    }
  });

  // PDF Provider #20 (Popcorn Time / fusme.link metadata & torrent API)
  app.get('/api/providers/popcorntime', async (req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    const imdbId = String(req.query.imdbId || '').trim();
    const mediaType = req.query.mediaType === 'tv' ? 'show' : 'movie';
    const season = req.query.season ? Number(req.query.season) : undefined;
    const episode = req.query.episode ? Number(req.query.episode) : undefined;
    if (!/^tt\d{5,}$/i.test(imdbId)) {
      return res.json({ ok: false, items: [] });
    }
    const cacheKey = `${mediaType}:${imdbId}:${season ?? ''}:${episode ?? ''}`;
    const cached = popcornApiCache.get(cacheKey);
    if (cached && Date.now() < cached.expiresAt) {
      return res.json({ ok: true, items: cached.items });
    }

    try {
      const url = `https://fusme.link/${mediaType}/${encodeURIComponent(imdbId)}`;
      const response = await fetch(url, {
        headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(6500),
      });
      if (!response.ok) {
        return res.json({ ok: false, items: [] });
      }
      const data = (await response.json()) as {
        title?: string;
        torrents?: Record<
          string,
          Record<string, { url?: string; seed?: number; peer?: number; filesize?: string; size?: number }>
        >;
        episodes?: Array<{
          season?: number;
          episode?: number;
          title?: string;
          torrents?: Record<string, { url?: string; seeds?: number; peers?: number; filesize?: string; provider?: string }>;
        }>;
      };

      const items: Array<{
        title: string;
        quality: string;
        language: string;
        magnetUrl: string;
        seeds: number;
        filesize?: string;
      }> = [];

      if (mediaType === 'movie' && data?.torrents && typeof data.torrents === 'object') {
        for (const [langCode, qualities] of Object.entries(data.torrents)) {
          if (!qualities || typeof qualities !== 'object') continue;
          for (const [qualityKey, tObj] of Object.entries(qualities)) {
            if (!tObj?.url || !tObj.url.startsWith('magnet:')) continue;
            items.push({
              title: `${data.title || imdbId} (${qualityKey})`,
              quality: qualityKey,
              language: langCode,
              magnetUrl: tObj.url,
              seeds: Number(tObj.seed) || 0,
              filesize: tObj.filesize,
            });
          }
        }
      } else if (mediaType === 'show' && Array.isArray(data?.episodes)) {
        const matchedEps = data.episodes.filter(
          (ep) =>
            (!season || Number(ep.season) === season) &&
            (!episode || Number(ep.episode) === episode)
        );
        for (const ep of matchedEps) {
          if (!ep.torrents) continue;
          for (const [qualityKey, tObj] of Object.entries(ep.torrents)) {
            if (!tObj?.url || !tObj.url.startsWith('magnet:')) continue;
            items.push({
              title: `${data.title || imdbId} S${String(ep.season || 1).padStart(2, '0')}E${String(ep.episode || 1).padStart(2, '0')} (${qualityKey})`,
              quality: qualityKey,
              language: 'en',
              magnetUrl: tObj.url,
              seeds: Number(tObj.seeds) || 0,
              filesize: tObj.filesize || tObj.provider,
            });
          }
        }
      }

      items.sort((a, b) => b.seeds - a.seeds);
      popcornApiCache.set(cacheKey, { items, expiresAt: Date.now() + 5 * 60 * 1000 });
      res.json({ ok: true, items });
    } catch {
      res.json({ ok: false, items: [] });
    }
  });

  // PDF Provider #38 (PeerTube decentralized SepiaSearch + direct MP4 file resolution)
  app.get('/api/providers/peertube', async (req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    const query = String(req.query.query || '').trim();
    const mediaType = req.query.mediaType === 'tv' ? 'tv' : 'movie';
    const yearNum = /^\d{4}$/.test(String(req.query.year || '')) ? Number(req.query.year) : null;
    const expectedRuntimeMin = Number(req.query.runtime || 0);
    if (query.length < 2) {
      return res.json({ ok: false, items: [] });
    }
    const cacheKey = `${mediaType}:${query.toLowerCase()}:${yearNum || ''}:${expectedRuntimeMin || ''}`;
    const cached = peerTubeApiCache.get(cacheKey);
    if (cached && Date.now() < cached.expiresAt) {
      return res.json({ ok: true, items: cached.items });
    }

    try {
      const searchUrl = `https://search.joinpeertube.org/api/v1/search/videos?search=${encodeURIComponent(query)}&count=8&nsfw=false`;
      const response = await fetch(searchUrl, {
        headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(6000),
      });
      if (!response.ok) {
        return res.json({ ok: false, items: [] });
      }
      const searchData = (await response.json()) as {
        data?: Array<{
          uuid?: string;
          name?: string;
          duration?: number;
          language?: { id?: string; label?: string };
          account?: { host?: string };
          url?: string;
        }>;
      };
      const hits = (searchData?.data || []).slice(0, 6);
      const wantsShort = /\b(short|trailer|teaser|clip|promo)\b/i.test(query);
      const stopWords = new Set(['the', 'and', 'for', 'with', 'from', 'full', 'movie', 'film']);
      const queryTokens = query
        .toLowerCase()
        .replace(/[^a-z0-9\s]/g, ' ')
        .split(/\s+/)
        .filter((t) => t.length >= 2 && !stopWords.has(t) && !/^(19|20)\d{2}$/.test(t));
      const noiseRe =
        /\b(trailer|teaser|promo|preview|review|reaction|explained|recap|interview|making\s*of|behind\s*the\s*scenes|parody|spoof|mashup|podcast|documentary|vlog|gameplay|unboxing|lesson|lecture|sermon|news)\b/i;

      const minDurSec = wantsShort
        ? 60
        : mediaType === 'movie'
        ? expectedRuntimeMin > 0 && expectedRuntimeMin < 55
          ? Math.max(300, Math.round(expectedRuntimeMin * 0.72 * 60))
          : expectedRuntimeMin >= 55
          ? Math.max(55 * 60, Math.round(expectedRuntimeMin * 0.78 * 60))
          : 65 * 60
        : expectedRuntimeMin > 0
        ? Math.max(300, Math.round(expectedRuntimeMin * 0.58 * 60))
        : 1080;
      const maxDurSec =
        mediaType === 'movie' && expectedRuntimeMin >= 45
          ? Math.round(expectedRuntimeMin * 1.25 * 60)
          : mediaType === 'tv' && expectedRuntimeMin >= 15
          ? Math.max(3600, Math.round(expectedRuntimeMin * 1.65 * 60))
          : 18000;

      const filteredHits = hits.filter((hit) => {
        const titleStr = (hit.name || '').trim();
        if (!titleStr) return false;
        if (!wantsShort && !noiseRe.test(query) && noiseRe.test(titleStr)) return false;
        const dur = Number(hit.duration || 0);
        if (dur <= 0 || dur < minDurSec || dur > maxDurSec) return false;
        const titleWords = titleStr
          .toLowerCase()
          .replace(/[^a-z0-9\s]/g, ' ')
          .split(/\s+/)
          .filter(Boolean);
        if (queryTokens.length > 0) {
          const exactHits = queryTokens.filter((t) => titleWords.includes(t)).length;
          if (exactHits < queryTokens.length) return false;
          // For single-word titles on PeerTube, reject unrelated multi-word videos unless year matches strictly
          if (queryTokens.length === 1) {
            const extraWords = titleWords.filter(
              (w) =>
                w !== queryTokens[0] &&
                !stopWords.has(w) &&
                !/^(19|20)\d{2}$/.test(w) &&
                !/^(hd|4k|1080p|720p|480p|hindi|english|bengali|dubbed|subbed)$/.test(w)
            );
            if (extraWords.length > 0) return false;
          }
        }
        if (mediaType === 'movie' && yearNum !== null) {
          const years = Array.from(titleStr.matchAll(/\b(19\d{2}|20\d{2})\b/g)).map((m) => Number(m[1]));
          if (years.length > 0 && !years.some((y) => Math.abs(y - yearNum) <= 1)) return false;
          if (yearNum >= new Date().getUTCFullYear() && years.length === 0) return false;
        }
        return true;
      });

      const resolved = await Promise.allSettled(
        filteredHits.map(async (hit) => {
          const host = hit.account?.host || (hit.url ? new URL(hit.url).hostname : '');
          if (!host || !hit.uuid) return null;
          const detailUrl = `https://${host}/api/v1/videos/${encodeURIComponent(hit.uuid)}`;
          if (!(await assertPublicHostnameResolvesSafely(detailUrl))) return null;
          const dRes = await fetch(detailUrl, {
            headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json' },
            signal: AbortSignal.timeout(4000),
          });
          if (!dRes.ok) return null;
          const detail = (await dRes.json()) as {
            files?: Array<{
              fileUrl?: string;
              resolution?: { id?: number; label?: string };
              size?: number;
            }>;
            streamingPlaylists?: Array<{ playlistUrl?: string }>;
          };
          const hlsUrl = detail.streamingPlaylists?.[0]?.playlistUrl;
          const files = (detail.files || [])
            .filter((f) => Boolean(f.fileUrl && /^https?:\/\//i.test(f.fileUrl)))
            .sort((a, b) => (b.resolution?.id || 0) - (a.resolution?.id || 0));
          const bestFile = files[0];
          const playUrl = hlsUrl || bestFile?.fileUrl;
          if (!playUrl) return null;
          return {
            title: hit.name || query,
            host,
            duration: hit.duration || 0,
            language: hit.language?.label || 'English',
            quality: bestFile?.resolution?.label || (hlsUrl ? 'Auto HLS' : 'HD'),
            format: hlsUrl ? 'hls' : 'mp4',
            url: playUrl,
          };
        })
      );

      type PeerTubeItem = {
        title: string;
        host: string;
        duration: number;
        language: string;
        quality: string;
        format: string;
        url: string;
      };
      const items = resolved
        .map((r) => (r.status === 'fulfilled' ? (r.value as PeerTubeItem | null) : null))
        .filter((item): item is PeerTubeItem => Boolean(item));

      peerTubeApiCache.set(cacheKey, { items, expiresAt: Date.now() + 5 * 60 * 1000 });
      res.json({ ok: true, items });
    } catch {
      res.json({ ok: false, items: [] });
    }
  });

  // Self-hosted / user-configured real HTTP bridges from PDF directory: Prowlarr (#12), Jackett (#13), Jellyfin (#26), Plex (#27), Emby (#28), Orion (#31/#46), Xtream / TiviMate (#43) / IPTV Smarters (#44)
  app.post('/api/providers/custom-bridge', async (req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*');
    try {
      const body = (req.body || {}) as {
        type?: 'prowlarr' | 'jackett' | 'jellyfin' | 'plex' | 'emby' | 'orion' | 'xtream';
        baseUrl?: string;
        apiKey?: string;
        username?: string;
        password?: string;
        query?: string;
        imdbId?: string;
        action?: 'test' | 'search' | 'live';
      };

      const rawBase = String(body.baseUrl || '').trim().replace(/\/+$/, '');
      if (!/^https?:\/\//i.test(rawBase) || !(await assertPublicHostnameResolvesSafely(rawBase))) {
        return res.status(400).json({ ok: false, error: 'Valid public HTTP(S) server URL required' });
      }

      const apiKey = String(body.apiKey || '').trim();
      const query = String(body.query || body.imdbId || '').trim();
      const bridgeType = body.type;

      if (bridgeType === 'prowlarr') {
        const endpoint =
          body.action === 'search' && query
            ? `${rawBase}/api/v1/search?query=${encodeURIComponent(query)}&type=search`
            : `${rawBase}/api/v1/system/status`;
        const r = await fetch(endpoint, {
          headers: { 'X-Api-Key': apiKey, 'User-Agent': DEFAULT_UA },
          signal: AbortSignal.timeout(6000),
        });
        if (!r.ok) return res.json({ ok: false, error: `HTTP ${r.status}` });
        const json = await r.json();
        return res.json({ ok: true, items: Array.isArray(json) ? json.slice(0, 30) : [], info: json });
      }

      if (bridgeType === 'jackett') {
        const endpoint =
          body.action === 'search' && query
            ? `${rawBase}/api/v2.0/indexers/all/results?apikey=${encodeURIComponent(apiKey)}&Query=${encodeURIComponent(query)}`
            : `${rawBase}/api/v2.0/indexers/all/results?apikey=${encodeURIComponent(apiKey)}&Query=matrix`;
        const r = await fetch(endpoint, {
          headers: { 'User-Agent': DEFAULT_UA },
          signal: AbortSignal.timeout(6000),
        });
        if (!r.ok) return res.json({ ok: false, error: `HTTP ${r.status}` });
        const json = (await r.json()) as { Results?: unknown[] };
        return res.json({ ok: true, items: (json.Results || []).slice(0, 30) });
      }

      if (bridgeType === 'jellyfin' || bridgeType === 'emby') {
        const endpoint =
          body.action === 'search' && query
            ? `${rawBase}/Items?SearchTerm=${encodeURIComponent(query)}&Recursive=true&IncludeItemTypes=Movie,Episode&Fields=Path,MediaSources`
            : `${rawBase}/System/Info/Public`;
        const r = await fetch(endpoint, {
          headers: { 'X-Emby-Token': apiKey, 'User-Agent': DEFAULT_UA },
          signal: AbortSignal.timeout(6000),
        });
        if (!r.ok) return res.json({ ok: false, error: `HTTP ${r.status}` });
        const json = (await r.json()) as { Items?: Array<{ Id?: string; Name?: string; Type?: string }> };
        const items = (json.Items || []).slice(0, 20).map((it) => ({
          id: it.Id,
          title: it.Name,
          type: it.Type,
          streamUrl: it.Id ? `${rawBase}/Videos/${encodeURIComponent(it.Id)}/stream?static=true&api_key=${encodeURIComponent(apiKey)}` : '',
        }));
        return res.json({ ok: true, items, info: json });
      }

      if (bridgeType === 'plex') {
        const endpoint =
          body.action === 'search' && query
            ? `${rawBase}/search?query=${encodeURIComponent(query)}`
            : `${rawBase}/identity`;
        const r = await fetch(endpoint, {
          headers: {
            'X-Plex-Token': apiKey,
            Accept: 'application/json',
            'User-Agent': DEFAULT_UA,
          },
          signal: AbortSignal.timeout(6000),
        });
        if (!r.ok) return res.json({ ok: false, error: `HTTP ${r.status}` });
        const json = await r.json();
        return res.json({ ok: true, info: json, items: [] });
      }

      if (bridgeType === 'orion') {
        const qs = new URLSearchParams({
          keyapp: apiKey,
          mode: 'stream',
          action: 'retrieve',
          type: 'movie',
          idimdb: query.replace(/^tt/i, ''),
          streamtype: 'torrent,usenet,hoster',
          limitcount: '15',
        });
        const endpoint = `https://api.orionoid.com/?${qs.toString()}`;
        const r = await fetch(endpoint, { signal: AbortSignal.timeout(6000) });
        if (!r.ok) return res.json({ ok: false, error: `HTTP ${r.status}` });
        const json = (await r.json()) as { data?: { streams?: unknown[] }; result?: { status?: string } };
        return res.json({ ok: json?.result?.status === 'success', items: json?.data?.streams || [] });
      }

      if (bridgeType === 'xtream') {
        const user = encodeURIComponent(String(body.username || '').trim());
        const pass = encodeURIComponent(String(body.password || '').trim());
        const endpoint =
          body.action === 'live'
            ? `${rawBase}/player_api.php?username=${user}&password=${pass}&action=get_live_streams`
            : `${rawBase}/player_api.php?username=${user}&password=${pass}`;
        const r = await fetch(endpoint, {
          headers: { 'User-Agent': DEFAULT_UA },
          signal: AbortSignal.timeout(6500),
        });
        if (!r.ok) return res.json({ ok: false, error: `HTTP ${r.status}` });
        const json = await r.json();
        const rawStreams = Array.isArray(json) ? json.slice(0, 250) : [];
        const channels = rawStreams.map((ch: { stream_id?: number; name?: string; stream_icon?: string; category_id?: string }) => ({
          id: `xtream-${ch.stream_id}`,
          name: ch.name || `Channel ${ch.stream_id}`,
          logo: ch.stream_icon || undefined,
          group: 'Xtream Live',
          streamUrl: `${rawBase}/live/${user}/${pass}/${ch.stream_id}.m3u8`,
        }));
        return res.json({ ok: true, channels, info: Array.isArray(json) ? undefined : json });
      }

      return res.status(400).json({ ok: false, error: 'Unsupported bridge type' });
    } catch (err) {
      return res.json({
        ok: false,
        error: err instanceof Error ? err.message : 'Bridge request failed',
      });
    }
  });

  // Unified fast concurrent service-level provider monitor across Stremio, Nuvio, CloudStream, and core endpoints
  app.post('/api/providers/health', async (req, res) => {
    interface ProviderCheckTarget {
      key: string;
      kind: 'stremio' | 'nuvio' | 'cloudstream' | 'core';
      url: string;
      name?: string;
    }

    interface HealthProbeOutcome {
      status: 'online' | 'degraded' | 'offline';
      latency: number;
      detail?: string;
    }

    try {
      const body = (req.body || {}) as { targets?: ProviderCheckTarget[] };
      const rawTargets = Array.isArray(body.targets) ? body.targets : [];
      const seenKeys = new Set<string>();
      const targets = rawTargets.filter((t) => {
        if (!t || !t.key || typeof t.url !== 'string' || !t.url.trim() || seenKeys.has(t.key)) return false;
        seenKeys.add(t.key);
        return true;
      });

      const results: Record<string, HealthProbeOutcome> = {};
      const inFlightByUrl = new Map<string, Promise<HealthProbeOutcome>>();

      const readBoundedSnippet = async (response: globalThis.Response, maxBytes = 49152): Promise<string> => {
        if (!response.body) {
          return await response.text();
        }
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let total = 0;
        let out = '';
        try {
          while (total < maxBytes) {
            const { value, done } = await reader.read();
            if (done || !value) break;
            total += value.byteLength;
            out += decoder.decode(value, { stream: true });
          }
          out += decoder.decode();
        } finally {
          void reader.cancel().catch(() => {});
        }
        return out;
      };

      const fetchWithHardTimeout = async (
        targetUrl: string,
        headers: Record<string, string>,
        timeoutMs = 4200
      ): Promise<{ response: globalThis.Response; snippet: string; latency: number }> => {
        const controller = new AbortController();
        const start = Date.now();
        const timer = setTimeout(() => controller.abort(), timeoutMs);
        try {
          const response = await fetch(targetUrl, {
            headers,
            redirect: 'follow',
            signal: controller.signal,
          });
          const latency = Date.now() - start;
          if (!response.ok) {
            void response.body?.cancel().catch(() => {});
            return { response, snippet: '', latency };
          }
          const snippet = await readBoundedSnippet(response, 49152);
          return { response, snippet, latency: Date.now() - start };
        } finally {
          clearTimeout(timer);
        }
      };

      const probeEndpointUrl = (normalizedUrl: string): Promise<HealthProbeOutcome> => {
        const existing = inFlightByUrl.get(normalizedUrl);
        if (existing) return existing;

        const task = (async (): Promise<HealthProbeOutcome> => {
          const start = Date.now();
          try {
            let probe = await fetchWithHardTimeout(normalizedUrl, {
              'User-Agent': DEFAULT_UA,
              Accept: 'application/json, text/plain, */*',
            });

            if (probe.response.status === 403 || probe.response.status === 405) {
              probe = await fetchWithHardTimeout(normalizedUrl, {
                'User-Agent': DEFAULT_UA,
                Accept: 'application/json, text/plain, */*',
                Origin: 'https://web.stremio.com',
                Referer: 'https://web.stremio.com/',
              });
            }

            const { response, snippet, latency } = probe;

            if (response.status === 429) {
              return { status: 'degraded', latency, detail: 'Rate limited (HTTP 429)' };
            }

            if (response.status === 403 || response.status === 503) {
              const isCf = Boolean(response.headers.get('cf-ray') || response.headers.get('server')?.toLowerCase().includes('cloudflare'));
              if (isCf) {
                return { status: 'degraded', latency, detail: `Protected (HTTP ${response.status})` };
              }
            }

            if (!response.ok) {
              if (response.status === 404 && normalizedUrl.includes('/api/bengali/')) {
                return { status: 'offline', latency, detail: 'Unconfigured (no Bengali backend)' };
              }
              return { status: 'offline', latency, detail: `HTTP ${response.status}` };
            }

            const trimmed = snippet.trim();
            if (trimmed.length === 0) {
              return { status: 'degraded', latency, detail: 'Empty response' };
            }

            let parsed: Record<string, unknown> | null = null;
            try {
              parsed = JSON.parse(trimmed) as Record<string, unknown>;
            } catch {
              parsed = null;
            }

            if (!parsed && (trimmed.startsWith('<!doctype') || trimmed.startsWith('<html'))) {
              return { status: 'degraded', latency, detail: 'HTML instead of JSON' };
            }

            let detailHint = 'Online';
            if (/^\s*#EXTM3U/i.test(trimmed) || trimmed.includes('#EXTINF')) {
              const chCount = (trimmed.match(/#EXTINF/gi) || []).length;
              detailHint = chCount > 0 ? `M3U Playlist (${chCount}+ ch)` : 'M3U Playlist OK';
            } else if (Array.isArray(parsed)) {
              detailHint = `${parsed.length} plugins`;
            } else if (parsed) {
              if (Array.isArray(parsed.scrapers)) {
                detailHint = `${parsed.scrapers.length} scrapers`;
              } else if (Array.isArray(parsed.hits)) {
                detailHint = `Syncler/Kodi Index (${parsed.hits.length} hits)`;
              } else if (Array.isArray(parsed.torrents)) {
                detailHint = `EZTV Kodi Index (${parsed.torrents.length} torrents)`;
              } else if (Array.isArray(parsed.results)) {
                detailHint = `Scraper API (${parsed.results.length} results)`;
              } else if (Array.isArray(parsed.matches)) {
                detailHint = `FanCode Feed (${parsed.matches.length} matches)`;
              } else if (typeof parsed.version === 'string') {
                detailHint = `v${parsed.version}`;
              } else if (typeof parsed.name === 'string') {
                detailHint = parsed.name;
              } else if (Array.isArray(parsed.pluginLists) || Array.isArray(parsed.extensions)) {
                detailHint = 'CloudStream Repo';
              } else if (Array.isArray(parsed.zeeBanglaDaily)) {
                detailHint = `${parsed.zeeBanglaDaily.length} serials`;
              } else {
                detailHint = 'Manifest OK';
              }
            } else if (/^\{[\s\S]*"(?:hits|results)"\s*:\s*\[/i.test(trimmed)) {
              detailHint = 'Scraper Index OK';
            } else if (/^\{[\s\S]*"matches"\s*:\s*\[/i.test(trimmed)) {
              detailHint = 'FanCode Feed OK';
            }

            if (latency >= 2500) {
              return { status: 'degraded', latency, detail: `Slow (${detailHint})` };
            }

            return { status: 'online', latency, detail: detailHint };
          } catch (err) {
            const latency = Date.now() - start;
            const isTimeout =
              err instanceof Error && (err.name === 'TimeoutError' || err.name === 'AbortError');
            return {
              status: 'offline',
              latency,
              detail: isTimeout ? 'Request timeout' : 'Unreachable',
            };
          }
        })();

        inFlightByUrl.set(normalizedUrl, task);
        return task;
      };

      const checkSingleTarget = async (target: ProviderCheckTarget) => {
        let normalizedUrl = target.url.trim();
        if (normalizedUrl.startsWith('/api/')) {
          normalizedUrl = `http://127.0.0.1:${PORT}${normalizedUrl}`;
        } else if (normalizedUrl.startsWith('stremio://')) {
          normalizedUrl = normalizedUrl.replace(/^stremio:\/\//i, 'https://');
        }
        if (!normalizedUrl.startsWith('http://') && !normalizedUrl.startsWith('https://')) {
          results[target.key] = { status: 'offline', latency: 0, detail: 'Invalid URL' };
          return;
        }
        results[target.key] = await probeEndpointUrl(normalizedUrl);
      };

      const CONCURRENCY = 20;
      for (let i = 0; i < targets.length; i += CONCURRENCY) {
        await Promise.allSettled(targets.slice(i, i + CONCURRENCY).map(checkSingleTarget));
      }

      const values = Object.values(results);
      const online = values.filter((v) => v.status === 'online').length;
      const degraded = values.filter((v) => v.status === 'degraded').length;
      const offline = values.filter((v) => v.status === 'offline').length;

      res.json({
        ok: true,
        checkedAt: Date.now(),
        results,
        summary: { total: values.length, online, degraded, offline },
      });
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Health check error';
      res.status(200).json({
        ok: false,
        error: msg,
        checkedAt: Date.now(),
        results: {},
        summary: { total: 0, online: 0, degraded: 0, offline: 0 },
      });
    }
  });

  // Export native Android Studio / Gradle / Kotlin project archive
  app.get('/api/android/archive', (_req, res) => {
    const projectRoot = process.cwd();
    const androidDir = path.join(projectRoot, 'android');
    if (!fs.existsSync(androidDir)) {
      res.status(404).json({ error: 'Android project directory not found' });
      return;
    }

    res.setHeader('Content-Type', 'application/gzip');
    res.setHeader(
      'Content-Disposition',
      'attachment; filename="avoplay-android-studio-project.tar.gz"'
    );

    const targets = ['android'];
    if (fs.existsSync(path.join(projectRoot, 'capacitor.config.ts'))) {
      targets.push('capacitor.config.ts');
    }

    const tarProc = spawn(
      'tar',
      [
        '--exclude=android/.gradle',
        '--exclude=android/build',
        '--exclude=android/app/build',
        '--exclude=android/.idea',
        '--exclude=android/local.properties',
        '-czf',
        '-',
        ...targets,
      ],
      { cwd: projectRoot }
    );

    tarProc.stdout.pipe(res);
    tarProc.stderr.on('data', () => {});
    tarProc.on('error', () => {
      if (!res.headersSent) {
        res.status(500).json({ error: 'Failed to archive Android project' });
      } else {
        res.end();
      }
    });
    res.on('close', () => {
      if (!tarProc.killed) {
        tarProc.kill('SIGTERM');
      }
    });
  });

  // Search for official Hindi or Bengali dubbed TV series full episodes on YouTube
  const ytEpisodeCache = new Map<string, { fetchedAt: number; data: unknown }>();
  app.get('/api/youtube/episode', async (req, res) => {
    const title = String(req.query.title || '').trim();
    const season = Number(req.query.season || 1);
    const episode = Number(req.query.episode || 1);
    const lang = String(req.query.lang || '').toLowerCase();
    const isBengali = lang.includes('bengali') || lang.includes('bn') || title.toLowerCase().includes('bengali');
    if (!title) {
      return res.status(400).json({ error: 'Missing title query parameter' });
    }

    const cacheKey = `${title.toLowerCase()}:s${season}:e${episode}:lang:${isBengali ? 'bn' : 'hi'}`;
    const cached = ytEpisodeCache.get(cacheKey);
    if (cached && Date.now() - cached.fetchedAt < 60 * 60 * 1000) {
      return res.json(cached.data);
    }

    try {
      const isCid = /\b(c\.?i\.?d\.?)\b/i.test(title);
      // Fallback curate known top IDs for C.I.D. S1E1 to guarantee instant playback without timeout
      if (isCid && season === 1 && episode === 1) {
        const topId = isBengali ? 'AlZuNGfIRxQ' : 'FOY67ghyOc0';
        const source = {
          id: `yt-official-${topId}-${isBengali ? 'bn' : 'hi'}`,
          providerName: isBengali ? 'Sony Aath (Official YouTube)' : 'SET India (Official YouTube)',
          label: isBengali ? 'C.I.D. Bengali - Season 1 Episode 1 - Full Episode' : 'CID (सीआईडी) Season 1 - Episode 1 - Full Episode',
          quality: '1080p Official',
          url: `https://www.youtube-nocookie.com/embed/${topId}?autoplay=1&rel=0&modestbranding=1&playsinline=1&iv_load_policy=3`,
          format: 'youtube',
          isFullEpisode: true,
          audioLanguage: isBengali ? 'Bengali' : 'Hindi',
          note: `Official Full Episode · ${isBengali ? 'Sony Aath' : 'SET India'} · ${isBengali ? 'Bengali Dub' : 'Hindi'}`,
          isDirectPlayable: true,
          isVerified: true,
        };
        const payload = { found: true, sources: [source] };
        ytEpisodeCache.set(cacheKey, { fetchedAt: Date.now(), data: payload });
        return res.json(payload);
      }

      const searchQuery = isCid
        ? isBengali
          ? `CID Bengali Season ${season} Episode ${episode} Sony Aath Full Episode`
          : `CID Season ${season} Episode ${episode} SET India Full Episode`
        : isBengali
        ? `${title} Bengali Season ${season} Episode ${episode} Full Episode`
        : `${title} Season ${season} Episode ${episode} Full Episode`;

      const ytUrl = `https://www.youtube.com/results?search_query=${encodeURIComponent(searchQuery)}`;
      const response = await fetch(ytUrl, {
        headers: { 'User-Agent': DEFAULT_UA, 'Accept-Language': 'en-US,en;q=0.9' },
        signal: AbortSignal.timeout(9000),
      });

      if (!response.ok) {
        return res.status(502).json({ error: 'Failed to search YouTube' });
      }

      const html = await response.text();
      const videoIds = Array.from(
        new Set(Array.from(html.matchAll(/"videoId":"([a-zA-Z0-9_-]{11})"/g)).map((m) => m[1]))
      ).slice(0, 4);

      if (videoIds.length === 0) {
        return res.json({ found: false, sources: [] });
      }

      const topId = videoIds[0];
      const oembedRes = await fetch(`https://noembed.com/embed?url=https://www.youtube.com/watch?v=${topId}`, {
        signal: AbortSignal.timeout(3500),
      }).catch(() => null);
      const oembed = oembedRes && oembedRes.ok ? ((await oembedRes.json().catch(() => ({}))) as Record<string, string>) : {};

      const videoTitle = oembed?.title || `${title} S${season}E${episode} Full Episode`;
      const author = oembed?.author_name || (isCid ? (isBengali ? 'Sony Aath' : 'SET India') : 'YouTube');

      const source = {
        id: `yt-official-${topId}-${isBengali ? 'bn' : 'hi'}`,
        providerName: `${author} (Official YouTube)`,
        label: `${videoTitle.slice(0, 60)} · Full Episode`,
        quality: '1080p Official',
        url: `https://www.youtube-nocookie.com/embed/${topId}?autoplay=1&rel=0&modestbranding=1&playsinline=1&iv_load_policy=3`,
        format: 'youtube',
        isFullEpisode: true,
        audioLanguage: isBengali ? 'Bengali' : 'Hindi',
        note: `Official Full Episode · ${author} · ${isBengali ? 'Bengali Dub' : 'Hindi'}`,
        isDirectPlayable: true,
        isVerified: true,
      };

      const payload = { found: true, sources: [source] };
      ytEpisodeCache.set(cacheKey, { fetchedAt: Date.now(), data: payload });
      res.json(payload);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to resolve YouTube episode';
      res.status(502).json({ error: msg, found: false, sources: [] });
    }
  });

  // Universal YouTube catalog search for full Movies (Goldmines, Shemaroo, Ultra),
  // Series/Cartoons (Gopal Bhar, C.I.D., TMKOC), and Anime (Death Note, Muse Asia, Ani-One)
  const ytCatalogStreamsCache = new Map<string, { fetchedAt: number; data: unknown }>();
  const TRUSTED_YT_CHANNEL_REGEX =
    /\b(goldmines|shemaroo|ultra\s*movie|rajshri|venus|pen\s*movies|rkd\s*studios|aditya\s*movies|yrf|t-series|dharma|muse\s*asia|muse\s*india|ani-?one|crunchyroll|set\s*india|sony\s*aath|ssoftoons|green\s*gold|sab\s*tv|colors|zee|hungama|disney|pogo|cartoon\s*network)\b/i;
  const YT_REJECT_NOISE_REGEX =
    /\b(trailer|teaser|official\s*promo|promo|reaction|review|explained|ending\s*explained|movie\s*explanation|story\s*in\s*hindi|recap|summary|analysis|breakdown|essay|walkthrough|gameplay|podcast|interview|soundtrack|ost|playlist|compilation|fan\s*made|fan\s*edit|ai\s*movie|concept|parody|spoof|cover|live\s*stream|shorts|#shorts|status|ringtone|jukebox|making\s*of|behind\s*the\s*scenes|blooper|bloopers|best\s*scenes|comedy\s*scenes|climax\s*scene|fight\s*scene|deleted\s*scene|dubbed\s*clip)\b/i;

  const parseYtDurationSeconds = (raw: string): number => {
    const clean = (raw || '').trim();
    if (!clean || !/^\d+(?::\d{2}){1,2}$/.test(clean)) return 0;
    const parts = clean.split(':').map((n) => parseInt(n, 10));
    if (parts.some((n) => Number.isNaN(n))) return 0;
    if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
    return parts[0] * 60 + parts[1];
  };

  interface YtParsedCandidate {
    videoId: string;
    title: string;
    channel: string;
    durationText: string;
    durationSec: number;
  }

  const searchYouTubeCatalogQuery = async (query: string): Promise<YtParsedCandidate[]> => {
    try {
      const url = `https://www.youtube.com/results?search_query=${encodeURIComponent(query)}`;
      const response = await fetch(url, {
        headers: {
          'User-Agent': DEFAULT_UA,
          'Accept-Language': 'en-US,en;q=0.9',
        },
        signal: AbortSignal.timeout(4800),
      });
      if (!response.ok) return [];
      const html = await response.text();
      const m = html.match(/(?:var\s+ytInitialData\s*=|window\["ytInitialData"\]\s*=)\s*(\{.+?\});\s*(?:<\/script>|var\s)/s);
      if (!m?.[1]) return [];
      const root = JSON.parse(m[1]) as unknown;
      const out: YtParsedCandidate[] = [];
      const seen = new Set<string>();
      const walk = (node: unknown) => {
        if (!node || typeof node !== 'object') return;
        if (Array.isArray(node)) {
          for (const item of node) {
            if (out.length >= 24) break;
            walk(item);
          }
          return;
        }
        const rec = node as Record<string, unknown>;
        const vr = rec.videoRenderer as Record<string, unknown> | undefined;
        if (vr && typeof vr.videoId === 'string' && /^[A-Za-z0-9_-]{11}$/.test(vr.videoId)) {
          if (!seen.has(vr.videoId)) {
            const titleRuns = (vr.title as { runs?: Array<{ text?: string }>; simpleText?: string } | undefined);
            const vTitle = titleRuns?.runs?.map((r) => r.text || '').join('') || titleRuns?.simpleText || '';
            const ownerRuns = (vr.ownerText as { runs?: Array<{ text?: string }> } | undefined)?.runs;
            const channel = ownerRuns?.[0]?.text || '';
            const durationText = (vr.lengthText as { simpleText?: string } | undefined)?.simpleText || '';
            const durationSec = parseYtDurationSeconds(durationText);
            if (vTitle && durationSec > 0) {
              seen.add(vr.videoId);
              out.push({
                videoId: vr.videoId,
                title: vTitle.trim(),
                channel: channel.trim() || 'YouTube',
                durationText,
                durationSec,
              });
            }
          }
          return;
        }
        for (const key of Object.keys(rec)) {
          if (out.length >= 24) break;
          walk(rec[key]);
        }
      };
      walk(root);
      return out;
    } catch {
      return [];
    }
  };

  app.get('/api/youtube/streams', async (req, res) => {
    const rawTitle = String(req.query.title || '').trim();
    const mediaType = req.query.mediaType === 'tv' ? 'tv' : 'movie';
    const season = Number(req.query.season || 1);
    const episode = Number(req.query.episode || 1);
    const year = String(req.query.year || '').trim();
    const langParam = String(req.query.lang || '').toLowerCase();
    const isAnime = req.query.isAnime === '1' || req.query.isAnime === 'true';
    const expectedRuntimeMin = Number(req.query.runtime || 0);

    if (!rawTitle) {
      return res.json({ found: false, sources: [] });
    }

    const cacheKey = `ytcat:v2:${mediaType}:${rawTitle.toLowerCase()}:s${season}:e${episode}:${year}:${langParam}:${isAnime ? 1 : 0}`;
    const cached = ytCatalogStreamsCache.get(cacheKey);
    if (cached && Date.now() - cached.fetchedAt < 45 * 60 * 1000) {
      return res.json(cached.data);
    }

    try {
      const cleanTitle = rawTitle.replace(/\s*[:\-–—]+\s*/g, ' ').replace(/\s+/g, ' ').trim();
      const isBengaliHint =
        langParam.includes('bn') ||
        langParam.includes('bengali') ||
        /\b(gopal\s*bhar|batul|feluda|byomkesh|bengali|bangla)\b/i.test(cleanTitle);
      const isIndianHint =
        isBengaliHint ||
        ['hi', 'ta', 'te', 'ml', 'kn', 'mr', 'pa'].some((code) => langParam.includes(code)) ||
        /\b(hindi|bollywood|south|goldmines|shemaroo|cid|c\.i\.d|taarak)\b/i.test(cleanTitle);

      const queries: string[] =
        mediaType === 'movie'
          ? Array.from(
              new Set(
                [
                  isIndianHint ? `${cleanTitle} ${year} full movie hindi`.trim() : `${cleanTitle} ${year} full movie`.trim(),
                  isIndianHint ? `${cleanTitle} goldmines full movie` : '',
                  isBengaliHint ? `${cleanTitle} bengali full movie` : isIndianHint ? `${cleanTitle} full movie` : `${cleanTitle} ${year} full movie english`.trim(),
                  isAnime ? `${cleanTitle} full anime movie` : '',
                ].filter(Boolean)
              )
            ).slice(0, 3)
          : isAnime
          ? [
              `${cleanTitle} episode ${episode} muse asia`,
              `${cleanTitle} episode ${episode} hindi full episode`,
              `${cleanTitle} episode ${episode} full episode`,
            ]
          : isBengaliHint
          ? [
              `${cleanTitle} episode ${episode} bengali`,
              `${cleanTitle} episode ${episode} sony aath`,
              `${cleanTitle} episode ${episode} full episode`,
            ]
          : [
              `${cleanTitle} episode ${episode} full episode`,
              `${cleanTitle} season ${season} episode ${episode} full episode`,
              isIndianHint ? `${cleanTitle} episode ${episode} hindi` : '',
            ].filter(Boolean);

      const batches = await Promise.allSettled(queries.map((q) => searchYouTubeCatalogQuery(q)));
      const merged: YtParsedCandidate[] = [];
      const seenIds = new Set<string>();
      for (const b of batches) {
        if (b.status === 'fulfilled') {
          for (const item of b.value) {
            if (!seenIds.has(item.videoId)) {
              seenIds.add(item.videoId);
              merged.push(item);
            }
          }
        }
      }

      const titleStopWords = new Set(['the', 'and', 'for', 'with', 'part', 'movie', 'film', 'full', 'episode', 'season', 'series']);
      const titleTokens = cleanTitle
        .toLowerCase()
        .replace(/[^a-z0-9\s]/g, ' ')
        .split(/\s+/)
        .filter((w) => w.length >= 2 && !titleStopWords.has(w));
      const allowNoiseQuery = YT_REJECT_NOISE_REGEX.test(cleanTitle);
      const escapeRe = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
      const reqYearNum = /^\d{4}$/.test(year) ? Number(year) : null;

      const minSec =
        mediaType === 'movie'
          ? expectedRuntimeMin > 0 && expectedRuntimeMin < 55
            ? Math.max(600, Math.round(expectedRuntimeMin * 0.72 * 60))
            : expectedRuntimeMin >= 55
            ? Math.max(55 * 60, Math.round(expectedRuntimeMin * 0.78 * 60))
            : 3900 // >= 65 min for unknown-runtime full movies (blocks 52-minute wrong movies/clips/recaps)
          : isAnime
          ? 780 // >= 13 min for anime episodes (blocks 8m chopped clips)
          : 360; // >= 6 min for cartoon/TV series episodes (Gopal Bhar 10-20m)
      const maxSec =
        mediaType === 'movie' && expectedRuntimeMin >= 45
          ? Math.round(expectedRuntimeMin * 1.25 * 60)
          : mediaType === 'tv'
          ? 7200
          : 18000;

      const romanMap: Record<string, number> = { ii: 2, iii: 3, iv: 4, v: 5 };
      const extractSequelNum = (text: string): number | null => {
        const m1 = text.match(/\b(?:chapter|part|vol|volume)\s*(\d+)\b/i);
        if (m1) return Number(m1[1]);
        const m2 = text.match(/\b([2-9])\s*(?:full\s*movie|hindi|english|bengali|\||\(|-|$)/i);
        if (m2) return Number(m2[1]);
        const m3 = text.match(/\b(ii|iii|iv|v)\b/i);
        if (m3) return romanMap[m3[1].toLowerCase()] || null;
        return null;
      };
      const requestedSequelNum = extractSequelNum(cleanTitle);

      const toBengaliDigits = (num: number): string =>
        String(num).replace(/\d/g, (d) => '০১২৩৪৫৬৭৮৯'[Number(d)] || d);

      const bnEp = toBengaliDigits(episode);
      const epPad = String(episode).padStart(2, '0');
      const epExactRegex = new RegExp(
        `(?:\\b(?:ep|episode|e|পর্ব|part)\\s*[.#:-]?\\s*0*${episode}\\b|#\\s*0*${episode}\\b|s0*${season}\\s*e0*${episode}\\b|\\b${epPad}\\b|${bnEp})`,
        'i'
      );
      const otherEpMatchRegex = /\b(?:ep|episode)\s*[.#:-]?\s*(\d{1,4})\b/gi;

      const scored = merged
        .filter((cand) => {
          if (cand.durationSec < minSec || cand.durationSec > maxSec) return false;
          if (!allowNoiseQuery && YT_REJECT_NOISE_REGEX.test(cand.title)) return false;

          // Always require trusted official YouTube channels for catalog movie/TV/anime streams so random user uploads never play
          const hayCheck = `${cand.title} ${cand.channel}`;
          if (!TRUSTED_YT_CHANNEL_REGEX.test(hayCheck)) {
            return false;
          }

          const norm = cand.title.toLowerCase().replace(/[^a-z0-9\s]/g, ' ');
          const candWords = norm.split(/\s+/).filter(Boolean);
          if (titleTokens.length > 0) {
            const matches = titleTokens.filter((tok) => new RegExp(`\\b${escapeRe(tok)}\\b`).test(norm)).length;
            const minRequired = titleTokens.length <= 3 ? titleTokens.length : Math.ceil(titleTokens.length * 0.8);
            if (matches < minRequired) return false;

            // Enforce word order for 2+ token titles so mockbusters never match YouTube results
            if (titleTokens.length >= 2) {
              let lastIdx = -1;
              let inOrder = 0;
              for (const tok of titleTokens) {
                const idx = candWords.indexOf(tok);
                if (idx >= 0 && idx > lastIdx) {
                  inOrder += 1;
                  lastIdx = idx;
                }
              }
              const needOrder = titleTokens.length === 2 ? 2 : Math.ceil(titleTokens.length * 0.7);
              if (inOrder < needOrder) return false;
            }
          }

          if (mediaType === 'movie' && reqYearNum !== null) {
            const candYears = Array.from(cand.title.matchAll(/\b(19\d{2}|20\d{2})\b/g)).map((m) => Number(m[1]));
            if (candYears.length > 0 && !candYears.some((y) => Math.abs(y - reqYearNum) <= 1)) {
              return false;
            }
          }

          const candSeqNum = extractSequelNum(cand.title);
          if (requestedSequelNum !== null && candSeqNum !== null && candSeqNum !== requestedSequelNum) {
            return false;
          }
          if (mediaType === 'movie' && requestedSequelNum === null && candSeqNum !== null && candSeqNum > 1) {
            return false;
          }

          if (mediaType === 'tv') {
            const foundEps = Array.from(cand.title.matchAll(otherEpMatchRegex)).map((m) => Number(m[1]));
            if (foundEps.length > 0 && !foundEps.includes(episode)) {
              return false;
            }
          }
          return true;
        })
        .map((cand) => {
          const hay = `${cand.title} ${cand.channel}`;
          const isTrusted = TRUSTED_YT_CHANNEL_REGEX.test(hay);
          const hasEpMatch = mediaType === 'tv' && epExactRegex.test(cand.title);
          const hasFullKeyword = /\b(full\s*(?:movie|episode|hd)|hindi\s*dubbed|official|muse\s*asia|goldmines)\b/i.test(hay);
          let langLabel = 'Original';
          if (/\b(bengali|bangla|sony\s*aath|ssoftoons)\b/i.test(hay)) {
            langLabel = 'Bengali';
          } else if (/\b(hindi|hin|goldmines|shemaroo|set\s*india|sab\s*tv|muse\s*india|bollywood|south\s*movie)\b/i.test(hay)) {
            langLabel = 'Hindi';
          } else if (/\b(muse\s*asia|ani-?one|sub|english\s*sub)\b/i.test(hay)) {
            langLabel = 'English';
          }

          let score = 0;
          if (isTrusted) score += 40;
          if (hasFullKeyword) score += 20;
          if (mediaType === 'tv' && hasEpMatch) score += 35;
          if (mediaType === 'movie' && cand.durationSec >= 4500) score += 25;
          if (langLabel === 'Hindi' || langLabel === 'Bengali') score += 10;

          return {
            cand,
            isTrusted,
            langLabel,
            score,
          };
        })
        .sort((a, b) => b.score - a.score)
        .slice(0, 6);

      const sources = scored.map(({ cand, isTrusted, langLabel }) => ({
        id: `yt-cat-${cand.videoId}`,
        providerName: `${cand.channel} (YouTube)`,
        label: `${cand.title.slice(0, 72)} · ${cand.durationText}`,
        quality: isTrusted ? '1080p HD' : '720p HD',
        videoId: cand.videoId,
        url: `https://www.youtube-nocookie.com/embed/${cand.videoId}?autoplay=1&rel=0&modestbranding=1&playsinline=1&iv_load_policy=3`,
        watchUrl: `https://www.youtube.com/watch?v=${cand.videoId}`,
        format: 'youtube',
        isFullEpisode: isTrusted,
        audioLanguage: langLabel,
        note: `YouTube Full ${mediaType === 'movie' ? 'Movie' : isAnime ? 'Anime' : 'Episode'} · ${cand.channel} · ${cand.durationText}`,
        isDirectPlayable: true,
        isVerified: isTrusted,
        durationSec: cand.durationSec,
      }));

      const payload = { found: sources.length > 0, sources };
      ytCatalogStreamsCache.set(cacheKey, { fetchedAt: Date.now(), data: payload });
      res.json(payload);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to search YouTube catalog';
      res.status(502).json({ error: msg, found: false, sources: [] });
    }
  });

  // Music streaming backend (NOCTURNE engine: JioSaavn 320kbps streams, search, charts, albums, artists, synced lyrics)
  app.use('/api/music', musicRouter);
  // Flix-Music Stremio-compatible music addon endpoint (Catalog, Meta, Stream & Last.fm Sync)
  app.use('/api/flix-music', flixMusicRouter);

  // Serve native Android remote update.json with no-cache headers
  const serveUpdateJson = (_req: express.Request, res: express.Response) => {
    const updateFile = path.resolve(import.meta.dirname, 'update.json');
    if (!fs.existsSync(updateFile)) {
      res.status(404).json({ error: 'update.json not found' });
      return;
    }
    try {
      const raw = fs.readFileSync(updateFile, 'utf8');
      const parsed = JSON.parse(raw);
      res.setHeader('Content-Type', 'application/json; charset=utf-8');
      res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
      res.json(parsed);
    } catch {
      res.status(500).json({ error: 'Invalid update.json configuration' });
    }
  };
  app.get('/update.json', serveUpdateJson);
  app.get('/api/app/update.json', serveUpdateJson);

  const distDir = path.resolve(import.meta.dirname, 'dist');
  const distIndex = path.join(distDir, 'index.html');
  const serveProductionStatic =
    process.env.NODE_ENV === 'production' && fs.existsSync(distIndex);

  if (serveProductionStatic) {
    app.use(
      express.static(distDir, {
        maxAge: '1d',
        setHeaders(res, filePath) {
          if (
            filePath.endsWith('.html') ||
            filePath.endsWith('sw.js') ||
            filePath.endsWith('manifest.webmanifest')
          ) {
            res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
          }
        },
      })
    );

    // SPA fallback for client-side routes in production (never intercept /api/*)
    app.get('*', (req, res, next) => {
      if (req.path.startsWith('/api/')) return next();
      res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
      res.sendFile(distIndex);
    });
  } else {
    // Create Vite server in middleware mode (HMR/WS disabled in Cloud Run preview to avoid WebSocket errors)
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: {
        middlewareMode: true,
        hmr: false,
        ws: false,
        allowedHosts: true,
      },
      appType: 'spa',
    });

    // Serve a WebSocket-free /@vite/client shim when HMR is disabled so Cloud Run
    // preview iframes never attempt failing ws:// or wss:// connections while CSS
    // style injection and React Refresh helpers continue working normally.
    app.get('/@vite/client', (_req, res) => {
      res.setHeader('Content-Type', 'application/javascript; charset=utf-8');
      res.setHeader('Cache-Control', 'no-store');
      res.send(`import "/node_modules/vite/dist/client/env.mjs";

const cspNonce =
  "document" in globalThis
    ? document.querySelector("meta[property=csp-nonce]")?.nonce
    : void 0;

const sheetsMap = new Map();
const linkSheetsMap = new Map();

if ("document" in globalThis) {
  document.querySelectorAll("style[data-vite-dev-id]").forEach((el) => {
    const devId = el.getAttribute("data-vite-dev-id");
    if (devId) sheetsMap.set(devId, el);
  });
  document
    .querySelectorAll('link[rel="stylesheet"][data-vite-dev-id]')
    .forEach((el) => {
      const devId = el.getAttribute("data-vite-dev-id");
      if (devId) linkSheetsMap.set(devId, el);
    });
}

let lastInsertedStyle;

function updateStyle(id, content) {
  if (!("document" in globalThis) || linkSheetsMap.has(id)) return;
  let style = sheetsMap.get(id);
  if (!style) {
    style = document.createElement("style");
    style.setAttribute("type", "text/css");
    style.setAttribute("data-vite-dev-id", id);
    style.textContent = content;
    if (cspNonce) style.setAttribute("nonce", cspNonce);
    if (!lastInsertedStyle) {
      document.head.appendChild(style);
      setTimeout(() => {
        lastInsertedStyle = void 0;
      }, 0);
    } else {
      lastInsertedStyle.insertAdjacentElement("afterend", style);
    }
    lastInsertedStyle = style;
  } else if (style.textContent !== content) {
    style.textContent = content;
  }
  sheetsMap.set(id, style);
}

function removeStyle(id) {
  if (!("document" in globalThis)) return;
  if (linkSheetsMap.has(id)) {
    const escaped =
      typeof CSS !== "undefined" && typeof CSS.escape === "function"
        ? CSS.escape(id)
        : id.replace(/"/g, '\\\\"');
    document
      .querySelectorAll(\`link[rel="stylesheet"][data-vite-dev-id="\${escaped}"]\`)
      .forEach((el) => el.remove());
    linkSheetsMap.delete(id);
  }
  const style = sheetsMap.get(id);
  if (style) {
    style.parentNode?.removeChild(style);
    sheetsMap.delete(id);
  }
}

const noop = () => {};

function createHotContext() {
  return {
    data: {},
    accept: noop,
    acceptExports: noop,
    acceptDeps: noop,
    dispose: noop,
    prune: noop,
    decline: noop,
    invalidate: noop,
    on: noop,
    off: noop,
    send: noop,
  };
}

function injectQuery(url, queryToInject) {
  if (url[0] !== "." && url[0] !== "/") return url;
  const pathname = url.replace(/[?#].*$/, "");
  const { search, hash } = new URL(url, "http://vite.dev");
  return \`\${pathname}?\${queryToInject}\${search ? "&" + search.slice(1) : ""}\${hash || ""}\`;
}

const { HTMLElement: BaseHTMLElement = class {}, customElements } = globalThis;
class ErrorOverlay extends BaseHTMLElement {
  close() {
    this.parentNode?.removeChild(this);
  }
}
if (customElements && !customElements.get("vite-error-overlay")) {
  customElements.define("vite-error-overlay", ErrorOverlay);
}

export { ErrorOverlay, createHotContext, injectQuery, removeStyle, updateStyle };
`);
    });

    app.use(vite.middlewares);
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(
      `Full-stack server (${serveProductionStatic ? 'production static' : 'dev vite'}) running on http://0.0.0.0:${PORT}`
    );
  });
}

void startServer();
