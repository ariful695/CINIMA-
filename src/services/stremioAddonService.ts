import {
  MediaType,
  StreamSource,
  StremioAddonConfig,
  StremioManifest,
  StremioStream,
  StremioStreamResponse,
} from '../types/media';
import { STREMIO_ADDONS_NET_DIRECTORY } from '../data/nuvioAndStremioCatalog';
import { storageService } from './storageService';
import { tmdbService } from './tmdbService';
import {
  isAllowedStreamLanguage,
  isLiveTvProviderMetadata,
  isPlavioHdSource,
} from '../utils/streamFilters';
import { doesTextMatchTargetEpisode, extractEpisodeSignals } from '../utils/episodeMatcher';
import {
  EpisodeMappingResult,
  fetchClientEpisodeMapping,
  shouldUseImdbNumberingForStremioAddon,
} from '../utils/episodeMapping';

const LIVE_TV_CATALOG_MANIFESTS = new Set(
  STREMIO_ADDONS_NET_DIRECTORY.filter((a) => a.category === 'Live TV & Sports').map((a) =>
    normalizeStremioUrlKey(a.manifestUrl)
  )
);
const LIVE_TV_CATALOG_IDS = new Set(
  STREMIO_ADDONS_NET_DIRECTORY.filter((a) => a.category === 'Live TV & Sports').map((a) => a.id)
);

export const POPULAR_STREMIO_PRESETS: Array<{
  name: string;
  manifestUrl: string;
  description: string;
}> = [
  {
    name: 'Torrentio (Public Stream Addon)',
    manifestUrl: 'https://torrentio.strem.fun/manifest.json',
    description: 'Scrapes popular multi-resolution streams with multi-language audio & subs',
  },
  {
    name: 'Meteor P2P (Movies, Series & Anime)',
    manifestUrl: 'https://meteorfortheweebs.midnightignite.me/stremio/manifest.json',
    description: 'Fast P2P stream index across movies, series, and anime',
  },
  {
    name: 'TorrentsDB',
    manifestUrl: 'https://torrentsdb.com/manifest.json',
    description: 'Multi-quality torrent & direct mirror streams for movies and TV shows',
  },
  {
    name: 'StremThru Torz (P2P)',
    manifestUrl:
      'https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==/manifest.json',
    description: 'Crowdsourced P2P torrent streams across movies, series & anime',
  },
  {
    name: 'Filtorrent P2P',
    manifestUrl: 'https://ce8c71dcef3b-filtorrent.baby-beamup.club/manifest.json',
    description: 'High-volume multi-indexer P2P torrent stream aggregator',
  },
  {
    name: 'Pipe Streams',
    manifestUrl: 'https://pipe.boringways.workers.dev/manifest.json',
    description: 'Ultra-fast workers-backed torrent stream index for movies & series',
  },
  {
    name: 'Ytztvio (Fast YTS P2P)',
    manifestUrl: 'https://ytztvio.galacticcapsule.workers.dev/manifest.json',
    description: 'Lightweight high-seeder YTS P2P MP4/MKV movie streams',
  },
  {
    name: 'TorrentClaw',
    manifestUrl: 'https://torrentclaw.com/api/stremio/manifest.json',
    description: 'Web-DL & P2P mirrors for latest movies and series',
  },
  {
    name: 'Peerflix (Streams & Torrents)',
    manifestUrl: 'https://peerflix.mov/manifest.json',
    description: 'Fast P2P and multi-language community movie & series streams',
  },
  {
    name: 'Bollywood Streams (Hindi P2P)',
    manifestUrl: 'https://bollywood-streams.onrender.com/manifest.json',
    description: 'Hindi & Dual-Audio Bollywood movie and series P2P streams',
  },
  {
    name: 'CNCVerse Bridge (Hindi & Multi)',
    manifestUrl: 'https://cncverse.dpdns.org/manifest.json',
    description: 'High-availability Hindi, Bollywood & Dual-Audio direct streams',
  },
  {
    name: 'HdHub (Hindi & Multi-Audio)',
    manifestUrl:
      'https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json',
    description: 'Hindi, Dual-Audio & English movie and TV series streams',
  },
  {
    name: 'PlavioHD (Hindi, Multi & HD Streams)',
    manifestUrl:
      'https://hd.plavio.site/%7B%22hi%22%3A%22on%22%2C%22multi%22%3A%22on%22%2C%22en%22%3A%22on%22%7D/manifest.json',
    description: 'Direct HTTPS HD Hindi, Multi-Audio & English movies, series and anime streams',
  },
  {
    name: 'Flix-Music (Charts, Audius & Last.fm)',
    manifestUrl: '/api/flix-music/manifest.json',
    description: 'Music discovery & direct audio streams (Global Charts, Trending, Audius MP3 & Last.fm sync)',
  },
];

export interface StremioResolveParams {
  tmdbId?: number;
  imdbId?: string;
  mediaType: MediaType;
  title: string;
  releaseYear?: number;
  seasonNumber?: number;
  episodeNumber?: number;
  genreIds?: number[];
  originalLanguage?: string;
}

const kitsuIdCache = new Map<string, string>();

function isLikelyAnimeRequest(params: StremioResolveParams): boolean {
  if (params.genreIds?.includes(16)) return true;
  if ((params.originalLanguage || '').toLowerCase() === 'ja') return true;
  return /\b(?:anime|doraemon|shinchan|naruto|boruto|one\s*piece|bleach|dragon\s*ball|jujutsu|demon\s*slayer|kimetsu|attack\s*on\s*titan|solo\s*leveling|chainsaw\s*man|spy\s*x\s*family|death\s*note|overflow)\b/i.test(
    params.title || ''
  );
}

async function fetchJsonWithProxyFallback<T>(url: string, timeoutMs = 5500): Promise<T | null> {
  const tryFetch = async (target: string, ms: number): Promise<T | null> => {
    const controller = new AbortController();
    const timerFn = typeof window !== 'undefined' ? window.setTimeout : setTimeout;
    const clearTimerFn = typeof window !== 'undefined' ? window.clearTimeout : clearTimeout;
    const timer = timerFn(() => controller.abort(), ms);
    try {
      const res = await fetch(target, { signal: controller.signal });
      if (!res.ok) return null;
      const text = await res.text();
      return text.trim().startsWith('{') ? (JSON.parse(text) as T) : null;
    } catch {
      return null;
    } finally {
      clearTimerFn(timer);
    }
  };
  const proxied = await tryFetch(`/api/proxy?url=${encodeURIComponent(url)}`, timeoutMs);
  if (proxied) return proxied;
  return tryFetch(url, timeoutMs);
}

async function resolveAnimeKitsuId(
  params: StremioResolveParams,
  imdbId?: string
): Promise<string | undefined> {
  const cacheKey = `${params.mediaType}:${params.tmdbId || params.title.toLowerCase()}`;
  const cached = kitsuIdCache.get(cacheKey);
  if (cached) return cached;

  const cleanTitle = (params.title || '')
    .replace(/[:\-–—/]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  if (!cleanTitle) return undefined;

  const targetTokens = cleanTitle
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((t) => t.length >= 2 && !new Set(['the', 'and', 'no', 'wa', 'ni', 'wo']).has(t));

  const matchesEntry = (name?: string, metaImdb?: string, yearStr?: string): boolean => {
    if (imdbId && metaImdb && imdbId.toLowerCase() === metaImdb.toLowerCase()) return true;
    const n = (name || '').toLowerCase().replace(/[^a-z0-9\s]/g, ' ').trim();
    if (!n || targetTokens.length === 0) return false;
    const hitCount = targetTokens.filter((tok) => n.includes(tok)).length;
    if (hitCount < Math.max(1, Math.floor((targetTokens.length * 2) / 3))) return false;
    if (params.releaseYear && yearStr) {
      const mYear = parseInt(String(yearStr).slice(0, 4), 10);
      if (Number.isFinite(mYear) && Math.abs(mYear - params.releaseYear) > 2) return false;
    }
    return true;
  };

  type KitsuCatalogResp = {
    metas?: Array<{
      id?: string;
      kitsu_id?: string;
      imdb_id?: string;
      name?: string;
      aliases?: string[];
      releaseInfo?: string;
    }>;
  };
  type KitsuEdgeResp = {
    data?: Array<{
      id?: string;
      attributes?: {
        canonicalTitle?: string;
        startDate?: string;
        titles?: { en?: string; en_jp?: string; ja_jp?: string };
      };
    }>;
  };

  const [catalogListJson, edgeJson] = await Promise.all([
    fetchJsonWithProxyFallback<KitsuCatalogResp>(
      `https://anime-kitsu.strem.fun/catalog/anime/kitsu-anime-list/search=${encodeURIComponent(cleanTitle)}.json`,
      5000
    ),
    fetchJsonWithProxyFallback<KitsuEdgeResp>(
      `https://kitsu.io/api/edge/anime?filter[text]=${encodeURIComponent(cleanTitle)}&page[limit]=5`,
      5000
    ),
  ]);

  for (const m of catalogListJson?.metas || []) {
    const rawId = String(m.kitsu_id || m.id || '').replace(/^kitsu:/i, '').trim();
    if (!/^\d+$/.test(rawId)) continue;
    const aliasHit = (m.aliases || []).some((al) => matchesEntry(al, m.imdb_id, m.releaseInfo));
    if (aliasHit || matchesEntry(m.name, m.imdb_id, m.releaseInfo)) {
      kitsuIdCache.set(cacheKey, rawId);
      return rawId;
    }
  }

  for (const d of edgeJson?.data || []) {
    const rawId = String(d.id || '').trim();
    if (!/^\d+$/.test(rawId)) continue;
    const attrs = d.attributes;
    if (!attrs) continue;
    if (
      matchesEntry(attrs.canonicalTitle, undefined, attrs.startDate) ||
      matchesEntry(attrs.titles?.en, undefined, attrs.startDate) ||
      matchesEntry(attrs.titles?.en_jp, undefined, attrs.startDate)
    ) {
      kitsuIdCache.set(cacheKey, rawId);
      return rawId;
    }
  }

  return undefined;
}

export function normalizeStremioUrlKey(rawUrl: string): string {
  let u = (rawUrl || '').trim();
  if (u.startsWith('stremio://')) {
    u = 'https://' + u.slice('stremio://'.length);
  }
  u = u.split('#')[0].replace(/\/+$/, '');
  return u.toLowerCase();
}

function encodeBase64UrlUtf8(obj: Record<string, string>): string {
  try {
    const json = JSON.stringify(obj);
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

function extractQuality(text: string): string {
  if (!text) return 'HD';
  const upper = text.toUpperCase();
  if (upper.includes('4K') || upper.includes('2160P') || upper.includes('UHD')) return '4K UHD';
  if (upper.includes('1080P') || upper.includes('FHD')) return '1080p FHD';
  if (upper.includes('720P')) return '720p HD';
  if (upper.includes('480P') || upper.includes('SD')) return '480p';
  return 'HD';
}

function base32ToHex(base32: string): string {
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  const cleaned = base32.toUpperCase().replace(/=+$/, '');
  if (!/^[A-Z2-7]{32}$/.test(cleaned)) return '';
  let bits = '';
  for (let i = 0; i < cleaned.length; i += 1) {
    const val = alphabet.indexOf(cleaned[i]);
    if (val < 0) return '';
    bits += val.toString(2).padStart(5, '0');
  }
  let hex = '';
  for (let i = 0; i + 4 <= bits.length; i += 4) {
    hex += parseInt(bits.slice(i, i + 4), 2).toString(16);
  }
  return hex.length === 40 ? hex.toLowerCase() : '';
}

function normalizeBtihToHex(raw?: string): string {
  const clean = (raw || '').trim();
  if (!clean) return '';
  if (/^[a-fA-F0-9]{40}$/.test(clean)) return clean.toLowerCase();
  if (/^[A-Za-z2-7]{32}$/.test(clean)) return base32ToHex(clean);
  return '';
}

function extractSeeders(text: string, numericSeed?: number): number | undefined {
  if (typeof numericSeed === 'number' && Number.isFinite(numericSeed) && numericSeed >= 0) {
    return numericSeed;
  }
  const m =
    text.match(/(?:👤|👥|🌱)\s*(\d+)/) ||
    text.match(/\b(\d+)\s*(?:seeds?|seeders?)\b/i) ||
    text.match(/seeders?:?\s*(\d+)/i);
  if (!m) return undefined;
  const val = parseInt(m[1], 10);
  return Number.isFinite(val) ? val : undefined;
}

function extractSizeInfo(
  text: string,
  sizeBytes?: number
): { sizeLabel?: string; sizeGb?: number } {
  if (typeof sizeBytes === 'number' && Number.isFinite(sizeBytes) && sizeBytes > 0) {
    const sizeGb = sizeBytes / (1024 * 1024 * 1024);
    const sizeLabel =
      sizeGb >= 1
        ? `${sizeGb.toFixed(2)}GB`
        : `${Math.max(1, Math.round(sizeBytes / (1024 * 1024)))}MB`;
    return { sizeLabel, sizeGb };
  }
  const m =
    text.match(/(?:💾|📦)\s*([\d.]+\s*[GMK]i?B)/i) ||
    text.match(/\b([\d.]+\s*(?:Gi?B|Mi?B))\b/i);
  if (!m) return {};
  const sizeLabel = m[1].replace(/\s+/g, '').replace(/iB$/i, 'B').toUpperCase();
  const num = parseFloat(sizeLabel);
  if (!Number.isFinite(num)) return { sizeLabel };
  if (sizeLabel.endsWith('GB')) return { sizeLabel, sizeGb: num };
  if (sizeLabel.endsWith('MB')) return { sizeLabel, sizeGb: num / 1024 };
  if (sizeLabel.endsWith('KB')) return { sizeLabel, sizeGb: num / (1024 * 1024) };
  return { sizeLabel };
}

/**
 * Extracts individual clean language names (never joined with '+' or 'Dual Audio').
 */
export function extractAudioLanguages(text: string): string[] {
  const found: string[] = [];
  const add = (lang: string) => {
    if (lang && !found.includes(lang)) found.push(lang);
  };

  if (/\b(hindi|hin|bolly|bollywood|hindustani)\b|\bhi\b(?![\s-]?(?:fi|res|speed|def|end|hat|tech)\b)|\[hin(?:di)?\]|\(hin(?:di)?\)|hin[\s._+-]+eng|eng[\s._+-]+hin|dual[-\s+_/]audio.*hin|hin.*dual|🇮🇳/i.test(text)) add('Hindi');
  if (/\b(bengali|bangla)\b|\[ben\]|\(ben\)|🇧🇩/i.test(text)) add('Bengali');
  if (/\btamil\b|\[tam\]|\(tam\)/i.test(text)) add('Tamil');
  if (/\btelugu\b|\[tel\]|\(tel\)/i.test(text)) add('Telugu');
  if (/\bmalayalam\b|\[mal\]|\(mal\)/i.test(text)) add('Malayalam');
  if (/\bkannada\b|\[kan\]|\(kan\)/i.test(text)) add('Kannada');
  if (/\bmarathi\b|\[mar\]|\(mar\)/i.test(text)) add('Marathi');
  if (/\bpunjabi\b|\[pan\]|\(pan\)/i.test(text)) add('Punjabi');
  if (/\benglish\b|\[eng\]|\(eng\)|🇬🇧|🇺🇸/i.test(text)) add('English');
  if (/\b(truefrench|french|français|francais|vostfr|vf)\b|🇫🇷/i.test(text)) add('French');
  if (/\bjapanese\b|\[(?:jpn|jap)\]|\((?:jpn|jap)\)|🇯🇵/i.test(text)) add('Japanese');
  if (/\bkorean\b|\[kor\]|\(kor\)|🇰🇷/i.test(text)) add('Korean');
  if (/\b(spanish|latino|castellano)\b|\[esp\]|\(esp\)|🇪🇸|🇲🇽/i.test(text)) add('Spanish');
  if (/\bitalian\b|\[ita\]|\(ita\)|🇮🇹/i.test(text)) add('Italian');
  if (/\b(portuguese|pt-br|dublado)\b|🇵🇹|🇧🇷/i.test(text)) add('Portuguese');
  if (/\b(german|deutsch)\b|\[(?:ger|deu)\]|\((?:ger|deu)\)|🇩🇪/i.test(text)) add('German');
  if (/\brussian\b|\[rus\]|\(rus\)|🇷🇺/i.test(text)) add('Russian');
  if (/\bukrainian\b|\[ukr\]|\(ukr\)|🇺🇦/i.test(text)) add('Ukrainian');
  if (/\barabic\b|\[ara\]|\(ara\)|🇸🇦/i.test(text)) add('Arabic');
  if (/\bturkish\b|\[tur\]|\(tur\)|🇹🇷/i.test(text)) add('Turkish');
  if (/\bthai\b|🇹🇭/i.test(text)) add('Thai');
  if (/\b(indonesian|indo)\b|🇮🇩/i.test(text)) add('Indonesian');
  if (/\b(chinese|mandarin|cantonese)\b|🇨🇳/i.test(text)) add('Chinese');

  if (found.length === 0 && /🇮🇳/.test(text)) add('Hindi');
  if (
    !found.includes('Hindi') &&
    /🇮🇳/.test(text) &&
    !found.some((l) =>
      ['Tamil', 'Telugu', 'Malayalam', 'Kannada', 'Bengali', 'Marathi', 'Punjabi'].includes(l)
    )
  ) {
    found.unshift('Hindi');
  }

  return found.length > 0 ? found : ['Original'];
}

const STREMIO_NOISE_WORDS = new Set([
  'the', 'a', 'an', 'and', 'or', 'of', 'in', 'on', 'at', 'to', 'for', 'with', 'from', 'by',
  '1080p', '720p', '480p', '2160p', '4k', 'uhd', 'fhd', 'hd', 'sd', 'web', 'webdl', 'webrip',
  'bluray', 'brrip', 'bdrip', 'dvdrip', 'hdrip', 'cam', 'hdcam', 'hdts', 'ts', 'remux',
  'repack', 'proper', 'extended', 'unrated', 'x264', 'x265', 'h264', 'h265', 'hevc', 'avc', '10bit', '8bit',
  'aac', 'aac5', 'ac3', 'eac3', 'dd', 'dd5', 'ddp', 'ddp5', 'dts', 'truehd', 'atmos', 'flac', 'opus',
  'hindi', 'hin', 'english', 'eng', 'bengali', 'ben', 'tamil', 'tam', 'telugu', 'tel', 'malayalam', 'mal',
  'kannada', 'kan', 'marathi', 'mar', 'punjabi', 'pan', 'japanese', 'jpn', 'jap', 'korean', 'kor',
  'dual', 'audio', 'multi', 'dub', 'dubbed', 'sub', 'subbed', 'esub', 'esubs', 'msub', 'hdtv', 'dl', 'rip',
  'mkv', 'mp4', 'avi', 'yts', 'yify', 'rarbg', 'ettv', 'eztv', 'tgx', 'ember', 'subsplease', 'erai', 'raws',
  'judas', 'dkb', 'toonshub', 'deadfish', 'asw', 'kametsu', 'horriblesubs',
  'torrentio', 'mediafusion', 'comet', 'bollystreams', 'cncverse', 'bridge', 'stremify', 'webstreamr',
  'plavio', 'plaviohd', 'hdhub', 'hdhub4u', '4khdhub', 'vegamovies', 'moviesdrive', 'moviesmod', 'desiflix',
  'hindmoviez', 'netmirror', 'cinefreak', 'animelok', 'animesalt', 'animeworld', 'toonhub', 'katmoviehd',
  'bollyflix', 'mkvcinemas', 'filmyzilla', 'raghav', 'anikoto', 'anilight', 'anisu',
  'nf', 'amzn', 'dsnp', 'hbo', 'atvp', 'hulu', 'hdr', 'hdr10', 'dv', 'sdr', 'seeds', 'seed', 'seeders',
  'peers', 'server', 'fast', 'direct', 'stream', 'streams', 'mirror', 'source', 'hubcloud', 'fsl', 'gpdl',
  'gdflix', 'vcloud', 'hubdrive', 'pixeldrain', 'pixel', 'workers', 'cloudflare', 'cdn', 'fourkhdhub',
  'mbps', 'kbps', 'gb', 'mb', 'kb', 'no', 'included', 'subtitles', 'season', 'episode', 'ep', 'vol',
  'part', 'cour', 'complete', 'pack', 'batch', 'vostfr', 'nyaa', '1337x', 'tpb', 'rar', 'org', 'com', 'net',
]);

function tokenizeForMatch(text: string): string[] {
  const withoutTech = (text || '')
    .replace(/\[[0-9a-fA-F]{6,10}\]/g, ' ')
    .replace(/\bS0*\d{1,2}(?:[.\s_-]*E0*\d{1,3}(?:[-~]E?\d{1,3})?)?\b/gi, ' ')
    .replace(/\b0*\d{1,2}x0*\d{2,3}\b/gi, ' ')
    .replace(/\b(?:Season|Episode|Ep\.?)[.\s_-]*0*\d{1,3}\b/gi, ' ')
    .replace(/\b\d{3,4}p\b/gi, ' ')
    .replace(/\b\d+(?:\.\d+)?\s*(?:gb|mb|kb|gib|mib|kib)\b/gi, ' ')
    .replace(/\b\d\.\d(?:\.\d)?\b/g, ' ');
  const normalized = withoutTech
    .replace(/(?<=\b[a-zA-Z])\.(?=[a-zA-Z]\b)/g, '')
    .replace(/\b([a-zA-Z])\.(?=\s|$)/g, '$1');
  return normalized
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((w) => {
      if (!w || STREMIO_NOISE_WORDS.has(w)) return false;
      // Preserve single/two-digit sequel numbers (e.g. "2", "3", "ii") so Dune 2 != Dune
      if (/^[1-9]$|^1\d$/.test(w)) return true;
      return w.length >= 2 && !/^\d+$/.test(w);
    });
}

function isStremioStreamRelevant(
  rawText: string,
  params: StremioResolveParams,
  _hasExplicitFilenameOrYear: boolean,
  hasFileIdx = false,
  filename?: string,
  primaryTitleLine?: string,
  mapping?: EpisodeMappingResult | null
): boolean {
  if (!rawText) return true;
  if (
    /\b(sample|trailer|teaser|promo|preview|camrip|making\s*of|behind\s*the\s*scenes|\bbts\b|interview|reaction|explained|recap|review|roast|parody|spoof|fan\s*made|fan\s*edit|short\s*film|featurette|documentary|mashup|jukebox|full\s*song)\b/i.test(
      rawText
    )
  ) {
    return false;
  }
  if (params.mediaType === 'tv' && /\b(?:ncop|nced)\d*\b/i.test(rawText)) {
    return false;
  }
  if (
    /please configure|configure the addon|kindly configure|not configured|nothing here\?|hunt it down|pro can launch|upgrade to|go premium|need more sources|donate to|donation needed|join the discord|support the project|november goal|black friday|is retired|\$\s*\/\s*month|❌/i.test(
      rawText
    )
  ) {
    return false;
  }

  const beforeCalendar = rawText.split('📅')[0] || rawText;
  const firstLine = beforeCalendar.split('\n')[0] || beforeCalendar;
  const primaryText = primaryTitleLine || firstLine;
  const currentYear = new Date().getUTCFullYear();
  const isFutureMovie =
    params.mediaType === 'movie' && Boolean(params.releaseYear && params.releaseYear > currentYear);

  if (params.mediaType === 'movie') {
    if (
      /\b(s\d{1,2}[.\s_-]*e\d{1,3}|\d{1,2}x\d{2,3}|complete\s+series|season\s+\d+\s+complete)\b/i.test(
        primaryText
      )
    ) {
      return false;
    }
    if (
      isFutureMovie &&
      /\b(hotstar|jiocinema|netflix|prime\s*video|amzn|dsnp|zee5|sonyliv|web-?dl|webrip|bluray|bdrip|brrip|hdrip|hdts|hdtc|hdcam|camrip|predvd|full\s*movie|hindi\s*dubbed)\b/i.test(
        beforeCalendar
      )
    ) {
      return false;
    }
    // Reject movies with a mismatched release year (prevents remakes & wrong movies sharing title words)
    if (params.releaseYear && params.releaseYear > 1900) {
      const movieYearSource = filename ? `${filename} ${primaryText}` : primaryText;
      const movieYears = Array.from(movieYearSource.matchAll(/\b(19\d{2}|20\d{2})\b/g)).map((m) =>
        Number(m[1])
      );
      if (movieYears.length > 0 && !movieYears.some((y) => Math.abs(y - params.releaseYear!) <= 1)) {
        return false;
      }
      if (isFutureMovie && movieYears.length === 0) {
        return false;
      }
    }
  } else if (params.mediaType === 'tv' && params.seasonNumber && params.episodeNumber) {
    if (
      !doesTextMatchTargetEpisode({
        filename,
        primaryText,
        fullText: beforeCalendar,
        season: params.seasonNumber,
        episode: params.episodeNumber,
        absoluteEpisode: mapping?.absoluteEpisode,
        alternatePairs: mapping?.alternatePairs,
        episodeTitle: mapping?.episodeTitle,
        conflictingEpisodeTitles: mapping?.conflictingEpisodeTitles,
        hasFileIdx,
      })
    ) {
      return false;
    }

    // Reject untagged movie release year mismatches across ALL seasons (>= 1)
    const years = Array.from(primaryText.matchAll(/\b(19\d{2}|20\d{2})\b/g)).map((m) =>
      Number(m[1])
    );
    const hasAnySeriesHint = /\b(season|episode|ep\.?\s*\d+|s\d{1,2}|complete|pack|batch)\b/i.test(
      beforeCalendar
    );
    if (years.length > 0 && !hasAnySeriesHint) {
      if (!params.releaseYear || !years.some((y) => Math.abs(y - params.releaseYear!) <= 1)) {
        return false;
      }
    }
  }

  // Strictly enforce title token overlap when stream or filename carries descriptive title tokens
  if (params.title) {
    const expectedTokens = tokenizeForMatch(params.title);
    const addonTokens = new Set([
      'torrentio',
      'meteor',
      'torrentsdb',
      'torrentclaw',
      'peerflix',
      'pipe',
      'hdhub',
      'hdhub4u',
      '4khdhub',
      'plavio',
      'plaviohd',
      'notorrent',
      'ilcorsaroviola',
      'icv',
      'knaben',
      'truespec',
      'verified',
      'original',
      'stremthru',
      'torz',
      'filtorrent',
      'ytztvio',
      'cncverse',
      'bollywood',
      'raghav',
      'anilight',
      'reanime',
      'anikoto',
      'aniscraper',
      'nyaa',
      'animetosho',
    ]);
    const titleInspectionLine = filename ? `${filename} ${primaryText}` : primaryText;
    const candidateTokens = tokenizeForMatch(titleInspectionLine).filter((t) => !addonTokens.has(t));
    const hasDescriptiveCandidateWord = candidateTokens.some((t) => /[a-z]{3,}/.test(t));

    if (expectedTokens.length >= 1 && !hasDescriptiveCandidateWord && isFutureMovie) {
      return false;
    }
    if (expectedTokens.length >= 1 && hasDescriptiveCandidateWord) {
      const expectedJoined = expectedTokens.join('');
      const candidateJoined = candidateTokens.join('');
      const matchedCount = expectedTokens.filter(
        (et) =>
          candidateTokens.some(
            (ct) => ct === et || (et.length >= 5 && ct.length >= 5 && (ct.includes(et) || et.includes(ct)))
          ) || (et.length >= 5 && candidateJoined.includes(et))
      ).length;
      const joinedMatch =
        expectedJoined.length >= 6 &&
        (candidateJoined.includes(expectedJoined) || expectedJoined.includes(candidateJoined));
      const minNeeded = expectedTokens.length >= 2 ? 2 : 1;
      if (matchedCount < minNeeded && !joinedMatch) {
        return false;
      }
      // Guard 1-word titles (e.g. "King") against unrelated multi-word movies ("Lion King", "Scorpion King", "King Arthur")
      if (params.mediaType === 'movie' && expectedTokens.length === 1) {
        const prefixOnly = (filename || primaryText)
          .split(/\n|\(\s*(?:19\d{2}|20\d{2})\s*\)|\[\s*(?:19\d{2}|20\d{2}|\d{3,4}p)|\b(?:480p|720p|1080p|2160p|4k|web-?dl|webrip|bluray|hdrip|hdtv|hdtc|hdts|hdcam|camrip|19\d{2}|20\d{2})\b/i)[0] || '';
        const prefixToks = tokenizeForMatch(prefixOnly).filter((t) => !addonTokens.has(t));
        const extraToks = prefixToks.filter((t) => t !== expectedTokens[0] && !/^\d+$/.test(t));
        if (extraToks.length >= 1) {
          return false;
        }
      }
    }
  }

  return true;
}

export const stremioAddonService = {
  /**
   * Normalizes a Stremio addon input URL into base and manifest URLs (preserving query params like ?config=...).
   */
  normalizeUrl(rawInput: string): { baseUrl: string; manifestUrl: string } {
    let url = rawInput.trim();
    if (url.startsWith('stremio://')) {
      url = 'https://' + url.slice('stremio://'.length);
    }

    // Match stremio-addons.net/addons/<slug> or slug directly
    const dirSlugMatch = url.match(/stremio-addons\.net\/addons\/([a-z0-9-]+)/i);
    if (dirSlugMatch?.[1]) {
      const entry = STREMIO_ADDONS_NET_DIRECTORY.find(
        (a) => a.slug.toLowerCase() === dirSlugMatch[1].toLowerCase()
      );
      if (entry) {
        url = entry.manifestUrl;
      }
    }

    const isLocalRelative = url.startsWith('/');
    if (!isLocalRelative && !url.startsWith('http://') && !url.startsWith('https://')) {
      url = 'https://' + url;
    }

    const [pathOnly, queryPart] = url.split('?');
    const cleanPath = pathOnly.replace(/\/+$/, '');
    let baseUrl: string;
    let manifestUrl: string;

    if (/\/manifest\.json$/i.test(cleanPath)) {
      baseUrl = cleanPath.replace(/\/manifest\.json$/i, '');
      manifestUrl = queryPart ? `${cleanPath}?${queryPart}` : cleanPath;
    } else {
      baseUrl = cleanPath;
      manifestUrl = queryPart ? `${cleanPath}/manifest.json?${queryPart}` : `${cleanPath}/manifest.json`;
    }

    return { baseUrl, manifestUrl };
  },

  /**
   * Fetches and validates a Stremio Addon manifest with /api/proxy fallback.
   */
  async fetchManifest(rawUrl: string, presetName?: string): Promise<StremioAddonConfig> {
    const { baseUrl, manifestUrl } = this.normalizeUrl(rawUrl);
    const normKey = normalizeStremioUrlKey(manifestUrl);
    const dirEntry = STREMIO_ADDONS_NET_DIRECTORY.find(
      (a) => normalizeStremioUrlKey(a.manifestUrl) === normKey
    );

    const tryFetchManifestJson = async (target: string): Promise<StremioManifest | null> => {
      try {
        const controller = new AbortController();
        const timeout = window.setTimeout(() => controller.abort(), 7000);
        const res = await fetch(target, { signal: controller.signal });
        window.clearTimeout(timeout);
        if (!res.ok) return null;
        const text = await res.text();
        if (!text.trim().startsWith('{')) return null;
        return JSON.parse(text) as StremioManifest;
      } catch {
        return null;
      }
    };

    const manifest = manifestUrl.startsWith('/')
      ? await tryFetchManifestJson(manifestUrl)
      : (await tryFetchManifestJson(`/api/proxy?url=${encodeURIComponent(manifestUrl)}`)) ||
        (await tryFetchManifestJson(manifestUrl));

    if (!manifest || !manifest.id || !manifest.name) {
      throw new Error(
        `Invalid or unreachable Stremio manifest at ${manifestUrl} (missing manifest.id or manifest.name).`
      );
    }

    return {
      id: manifest.id,
      name: manifest.name || presetName || dirEntry?.name || 'Stremio Add-on',
      manifestUrl,
      baseUrl,
      enabled: true,
      description: manifest.description || dirEntry?.description || 'Community stream add-on',
      version: manifest.version || '1.0.0',
      logo: manifest.logo || dirEntry?.logo,
      addedAt: Date.now(),
    };
  },

  /**
   * Refreshes manifests/versions for all installed Stremio add-ons and returns updated configs.
   */
  async refreshAllAddons(addons: StremioAddonConfig[]): Promise<StremioAddonConfig[]> {
    const updated = await Promise.all(
      addons.map(async (addon) => {
        const m = (addon.manifestUrl || '').toLowerCase();
        if (m.endsWith('/repo.json') || m.endsWith('/cs.json')) {
          return addon;
        }
        try {
          const controller = new AbortController();
          const timeout = window.setTimeout(() => controller.abort(), 6500);
          const fetchTarget = addon.manifestUrl.startsWith('/')
            ? addon.manifestUrl
            : `/api/proxy?url=${encodeURIComponent(addon.manifestUrl)}`;
          const res = await fetch(fetchTarget, { signal: controller.signal });
          window.clearTimeout(timeout);
          if (!res.ok) return addon;
          const text = await res.text();
          if (!text.trim().startsWith('{')) return addon;
          const manifest = JSON.parse(text) as StremioManifest;
          if (manifest && manifest.id && manifest.name) {
            return {
              ...addon,
              name: manifest.name || addon.name,
              description: manifest.description || addon.description,
              version: manifest.version || addon.version,
              logo: manifest.logo || addon.logo,
            };
          }
        } catch {
          // Keep existing addon if temporarily offline
        }
        return addon;
      })
    );
    return updated;
  },

  /**
   * Resolves playable HTTP, HLS & BitTorrent P2P streams across all enabled Stremio Addons.
   * Splits multi-language streams into separate single-language entries.
   */
  async resolveStreams(
    params: StremioResolveParams,
    onBatch?: (batch: StreamSource[]) => void
  ): Promise<StreamSource[]> {
    const toggles = storageService.getProviderToggles();
    const p2pEnabled = storageService.getP2PTorrentEnabled();
    const isTorrentOnlyAddonUrl = (manifestLower: string, addonId = '', addonName = '') => {
      if (
        manifestLower.includes('plavio.site') ||
        manifestLower.includes('desitvhub') ||
        manifestLower.includes('hdhub.') ||
        manifestLower.includes('cncverse') ||
        manifestLower.includes('raghav-sources') ||
        manifestLower.includes('showbox') ||
        manifestLower.includes('hianime')
      ) {
        return false;
      }
      return (
        manifestLower.includes('torrentio.strem.fun') ||
        manifestLower.includes('meteorfortheweebs') ||
        manifestLower.includes('torrentsdb.com') ||
        manifestLower.includes('stremthru') ||
        manifestLower.includes('filtorrent') ||
        manifestLower.includes('pipe.boringways') ||
        manifestLower.includes('ytztvio') ||
        manifestLower.includes('torrentclaw') ||
        manifestLower.includes('peerflix.mov') ||
        manifestLower.includes('bollywood-streams') ||
        manifestLower.includes('aniscraper') ||
        /\bp2p\b|\btorrent\b/i.test(`${addonId} ${addonName}`)
      );
    };
    const addons = storageService
      .getStremioAddons()
      .filter((a) => {
        if (!a.enabled || !a.baseUrl) return false;
        const m = (a.manifestUrl || '').toLowerCase();
        // Skip CloudStream repo.json entries and metadata/subtitle-only endpoints
        if (m.endsWith('/repo.json') || m.endsWith('/cs.json')) return false;
        if (m.includes('cinemeta.strem.io') || m.includes('opensubtitles')) return false;
        if (m.includes('nuviostreams.hayd.uk') || m.includes('webstreamr.hayd.uk') || m.includes('webstreamrmbg.baby-beamup.club')) return false;
        if (m.includes('stravo.site') || m.includes('starvo.site') || /stremio-stravo|stremio-hyper|stremionet-stravo|stremionet-hyper/i.test(a.id || '')) return false;
        if (!p2pEnabled && isTorrentOnlyAddonUrl(m, a.id, a.name)) return false;
        // Respect core provider toggles from SettingsScreen
        if (m.includes('torrentio.strem.fun') && toggles.torrentio === false) return false;
        if (m.includes('meteorfortheweebs') && toggles.meteor === false) return false;
        if (m.includes('torrentsdb.com') && toggles.torrentsdb === false) return false;
        if (m.includes('stremthru') && toggles.stremthru === false) return false;
        if (m.includes('filtorrent') && toggles.filtorrent === false) return false;
        if (m.includes('hdhub.thevolecitor') && toggles.hdhub === false) return false;
        if (m.includes('cncverse') && toggles.cncverse === false) return false;
        if (
          (m.includes('notorrent2.workers.dev') || m.includes('nuviostreams.hayd.uk')) &&
          toggles.notorrent === false
        ) {
          return false;
        }
        if (m.includes('torrentclaw') && toggles.torrentclaw === false) return false;
        if (m.includes('peerflix.mov') && toggles.peerflix === false) return false;
        if (m.includes('pipe.boringways') && toggles.pipe === false) return false;
        if (m.includes('ytztvio') && toggles.ytztvio === false) return false;
        if (m.includes('bollywood-streams') && toggles.bollywood === false) return false;
        if ((m.includes('icv.stremio-italia') || m.includes('ilcorsaroviola')) && toggles.icv === false) return false;
        if (m.includes('plavio.site') && toggles.plaviohd === false) return false;
        // Exclude Live TV / IPTV / Sports addons so they never appear on Movie, Series, or Anime VOD playback
        const normManifest = normalizeStremioUrlKey(a.manifestUrl || '');
        if (
          LIVE_TV_CATALOG_IDS.has(a.id) ||
          LIVE_TV_CATALOG_MANIFESTS.has(normManifest) ||
          isLiveTvProviderMetadata({
            id: a.id,
            name: a.name,
            description: a.description,
            manifestUrl: a.manifestUrl,
          })
        ) {
          return false;
        }
        return a.baseUrl.startsWith('http://') || a.baseUrl.startsWith('https://');
      });
    if (addons.length === 0) return [];

    // Query direct Hindi/Indian & fast HTTP addons first, without serial blocking
    const getAddonLanguagePriority = (addon: { id?: string; manifestUrl?: string; name?: string }) => {
      const hay = `${addon.id || ''} ${addon.manifestUrl || ''} ${addon.name || ''}`.toLowerCase();
      if (hay.includes('desiflix') || hay.includes('desitvhub')) return 0;
      if (hay.includes('plavio')) return 0;
      if (hay.includes('hdhub')) return 1;
      if (hay.includes('cncverse')) return 2;
      if (hay.includes('raghav')) return 3;
      if (hay.includes('showbox')) return 4;
      if (hay.includes('bollywood')) return 5;
      return 6;
    };
    const orderedAddons = [...addons].sort((a, b) => {
      const langDiff = getAddonLanguagePriority(a) - getAddonLanguagePriority(b);
      if (langDiff !== 0) return langDiff;
      return (b.addedAt || 0) - (a.addedAt || 0);
    });

    let targetImdbId = params.imdbId;
    if (!targetImdbId && params.tmdbId) {
      const yearQ = params.releaseYear ? `&year=${params.releaseYear}` : '';
      const titleQ = params.title ? `&title=${encodeURIComponent(params.title)}` : '';
      const cinemetaType = params.mediaType === 'tv' ? 'series' : 'movie';
      const resolveFastFirst = <T,>(promises: Array<Promise<T | null | undefined>>): Promise<T | undefined> =>
        new Promise((resolve) => {
          let pending = promises.length;
          let resolved = false;
          if (pending === 0) {
            resolve(undefined);
            return;
          }
          promises.forEach((p) => {
            Promise.resolve(p)
              .then((val) => {
                if (!resolved && val) {
                  resolved = true;
                  resolve(val);
                }
              })
              .catch(() => {})
              .finally(() => {
                pending -= 1;
                if (!resolved && pending === 0) {
                  resolve(undefined);
                }
              });
          });
        });

      const racedImdb = await resolveFastFirst<string>([
        tmdbService.getImdbId(params.tmdbId, params.mediaType).then((id) => (id && /^tt\d+$/i.test(id) ? id : undefined)),
        fetch(`/api/resolve-imdb?tmdbId=${params.tmdbId}&mediaType=${params.mediaType}${titleQ}${yearQ}`)
          .then((r) => (r.ok ? r.json() : null))
          .then((j: { imdbId?: string | null } | null) => (j?.imdbId && /^tt\d+$/i.test(j.imdbId) ? j.imdbId : undefined)),
      ]);
      if (racedImdb) {
        targetImdbId = racedImdb;
      } else if (params.title) {
        try {
          const cRes = await fetch(
            `https://v3-cinemeta.strem.io/catalog/${cinemetaType}/top/search=${encodeURIComponent(params.title)}.json`
          );
          if (cRes.ok) {
            const cJson = (await cRes.json()) as {
              metas?: Array<{ id?: string; imdb_id?: string; name?: string; releaseInfo?: string }>;
            };
            const targetNorm = params.title.toLowerCase().replace(/[^a-z0-9]/g, '');
            const isValidYear = (releaseInfo?: string): boolean => {
              if (!params.releaseYear) return true;
              if (!releaseInfo) return false;
              const yr = parseInt(String(releaseInfo).slice(0, 4), 10);
              return Number.isFinite(yr) && Math.abs(yr - params.releaseYear) <= 1;
            };
            const matchedMeta = (cJson?.metas || []).find((m) => {
              const mId = m.imdb_id || m.id || '';
              if (!/^tt\d+$/i.test(mId)) return false;
              const mNorm = (m.name || '').toLowerCase().replace(/[^a-z0-9]/g, '');
              return mNorm === targetNorm && isValidYear(m.releaseInfo);
            });
            const foundId = matchedMeta?.imdb_id || matchedMeta?.id;
            if (foundId && /^tt\d+$/i.test(foundId)) {
              targetImdbId = foundId;
            }
          }
        } catch {
          // Ignore Cinemeta fallback error
        }
      }
    }

    const isAnimeMedia = isLikelyAnimeRequest(params);
    const kitsuPromise = isAnimeMedia
      ? resolveAnimeKitsuId(params, targetImdbId).catch(() => undefined)
      : Promise.resolve(undefined);

    const episodeMappingPromise =
      params.mediaType === 'tv' && params.tmdbId && params.seasonNumber && params.episodeNumber
        ? fetchClientEpisodeMapping({
            tmdbId: params.tmdbId,
            imdbId: targetImdbId,
            season: params.seasonNumber,
            episode: params.episodeNumber,
          })
        : Promise.resolve(null);

    const [episodeMapping, resolvedKitsuId] = await Promise.all([episodeMappingPromise, kitsuPromise]);

    if (!targetImdbId && episodeMapping?.imdbId) {
      targetImdbId = episodeMapping.imdbId;
    }

    const baseId =
      targetImdbId && targetImdbId.startsWith('tt')
        ? targetImdbId
        : params.tmdbId
        ? `tmdb:${params.tmdbId}`
        : '';

    const sources: StreamSource[] = [];

    const fetchAddonJson = async (endpointUrl: string, isSlowAddon = false): Promise<StremioStreamResponse | null> => {
      const tryUrl = async (
        target: string,
        timeoutMs: number
      ): Promise<{ data: StremioStreamResponse | null; fatalStatus: boolean; status: number }> => {
        const controller = new AbortController();
        const timerFn = typeof window !== 'undefined' ? window.setTimeout : setTimeout;
        const clearTimerFn = typeof window !== 'undefined' ? window.clearTimeout : clearTimeout;
        const timeout = timerFn(() => controller.abort(), timeoutMs);
        try {
          const res = await fetch(target, { signal: controller.signal });
          if (!res.ok) {
            return {
              data: null,
              status: res.status,
              fatalStatus: res.status === 401 || res.status === 403 || res.status === 404 || res.status === 410,
            };
          }
          const text = await res.text();
          return {
            data: text.trim().startsWith('{') ? (JSON.parse(text) as StremioStreamResponse) : null,
            status: res.status,
            fatalStatus: false,
          };
        } catch {
          return { data: null, status: 0, fatalStatus: false };
        } finally {
          clearTimerFn(timeout);
        }
      };

      const isDirectCorsFriendly = /cncverse|plavio|desitvhub|raghav-sources/i.test(endpointUrl);
      const timeoutMs = isSlowAddon ? 8500 : 6000;
      if (isDirectCorsFriendly) {
        // PlavioHD, CNCVerse, DesiFlix & Raghav support direct CORS (*): bypass Render proxy latency & 429 limits first
        const direct = await tryUrl(endpointUrl, timeoutMs);
        if (direct.data) return direct.data;
        if (direct.fatalStatus) return null;
        const proxied = await tryUrl(`/api/proxy?url=${encodeURIComponent(endpointUrl)}`, isSlowAddon ? 7000 : 5000);
        return proxied.data;
      }

      const proxied = await tryUrl(`/api/proxy?url=${encodeURIComponent(endpointUrl)}`, timeoutMs);
      if (proxied.data) return proxied.data;
      if (proxied.fatalStatus) return null;
      const direct = await tryUrl(endpointUrl, isSlowAddon ? 7000 : 5000);
      return direct.data;
    };

    const queryCatalogSearchStremioAddon = async (cleanBase: string, manifestQuery?: string): Promise<StremioStream[]> => {
      const qTitle = (params.title || '').trim();
      if (!qTitle) return [];
      const catUrl = `${cleanBase}/catalog/${stremioType}/raghav-search/search=${encodeURIComponent(qTitle)}.json${manifestQuery ? `?${manifestQuery}` : ''}`;
      type CatResp = { metas?: Array<{ id?: string; name?: string; releaseInfo?: string }> };
      const catJson = (await fetchAddonJson(catUrl, false)) as unknown as CatResp | null;
      const metas = catJson?.metas || [];
      if (metas.length === 0) return [];

      const qTokens = tokenizeForMatch(qTitle);
      const qJoined = qTokens.join('');
      const hasSequelHint = /\b(2|3|4|5|ii|iii|iv|part|season|shippuden|brotherhood|next)\b/i.test(qTitle);

      let bestMeta: { id: string; score: number } | null = null;
      for (const meta of metas) {
        const metaId = String(meta.id || '').trim();
        const metaName = String(meta.name || '').trim();
        if (!metaId || !metaName) continue;
        const mTokens = tokenizeForMatch(metaName);
        const mJoined = mTokens.join('');
        let score = 0;
        if (mJoined && mJoined === qJoined) {
          score += 500;
        } else if (qTokens.length > 0) {
          const hits = qTokens.filter((t) => mTokens.includes(t)).length;
          if (hits < Math.max(1, Math.ceil((qTokens.length * 2) / 3))) continue;
          score += hits * 40 - Math.abs(mTokens.length - qTokens.length) * 15;
          if (!hasSequelHint && /\b(2|3|ii|iii|season\s*2|part\s*2|shippuden)\b/i.test(metaName)) {
            score -= 220;
          }
        }
        if (params.releaseYear && meta.releaseInfo) {
          const my = parseInt(String(meta.releaseInfo).slice(0, 4), 10);
          if (Number.isFinite(my) && Math.abs(my - params.releaseYear) > 2) {
            score -= 180;
          } else if (Number.isFinite(my)) {
            score += 40;
          }
        }
        if (!bestMeta || score > bestMeta.score) {
          bestMeta = { id: metaId, score };
        }
      }
      if (!bestMeta || bestMeta.score < 20) return [];

      let targetVideoId = bestMeta.id;
      if (params.mediaType === 'tv') {
        const metaUrl = `${cleanBase}/meta/${stremioType}/${encodeURIComponent(bestMeta.id)}.json${manifestQuery ? `?${manifestQuery}` : ''}`;
        type MetaResp = {
          meta?: {
            videos?: Array<{ id?: string; season?: number; episode?: number }>;
          };
        };
        const metaJson = (await fetchAddonJson(metaUrl, false)) as unknown as MetaResp | null;
        const videos = metaJson?.meta?.videos || [];
        const targetSeason = params.seasonNumber || 1;
        const targetEp = params.episodeNumber || 1;
        const absEp = episodeMapping?.absoluteEpisode;
        const matchedVideo =
          videos.find((v) => v.season === targetSeason && v.episode === targetEp) ||
          (absEp ? videos.find((v) => v.episode === absEp) : undefined) ||
          videos.find((v) => (v.season == null || v.season <= 1) && v.episode === targetEp);
        if (!matchedVideo?.id) return [];
        targetVideoId = matchedVideo.id;
      }

      const streamUrl = `${cleanBase}/stream/${stremioType}/${encodeURIComponent(targetVideoId)}.json${manifestQuery ? `?${manifestQuery}` : ''}`;
      const streamData = await fetchAddonJson(streamUrl, false);
      return streamData?.streams || [];
    };

    const stremioType = params.mediaType === 'tv' ? 'series' : 'movie';
    const tmdbSegment =
      baseId && params.mediaType === 'tv'
        ? `${baseId}:${params.seasonNumber || 1}:${params.episodeNumber || 1}`
        : baseId;
    const imdbSegment =
      baseId && params.mediaType === 'tv' && episodeMapping?.differsFromTmdb
        ? `${baseId}:${episodeMapping.imdbSeason}:${episodeMapping.imdbEpisode}`
        : tmdbSegment;

    await Promise.allSettled(
      orderedAddons.map(async (addon) => {
        try {
          const [, manifestQuery] = (addon.manifestUrl || '').split('?');
          const cleanBase = addon.baseUrl.replace(/\/manifest\.json(\?.*)?$/i, '').replace(/\/+$/, '');
          const addonHint = `${addon.manifestUrl || ''} ${addon.name || ''}`;
          const isRaghavAddon = /raghav-sources/i.test(addonHint);
          const isAniscraperAddon = /aniscraper/i.test(addonHint);
          const supportsKitsuAnime =
            isAnimeMedia &&
            Boolean(resolvedKitsuId) &&
            /torrentio|meteor|stremthru|torrentclaw|aniscraper/i.test(addonHint) &&
            !/torrentsdb\.com/i.test(addonHint);

          let streams: StremioStream[] = [];
          const seenUrls = new Set<string>();

          if (isRaghavAddon) {
            const raghavStreams = await queryCatalogSearchStremioAddon(cleanBase, manifestQuery);
            for (const st of raghavStreams) {
              if (st.url && seenUrls.has(st.url)) continue;
              if (st.url) seenUrls.add(st.url);
              streams.push(st);
            }
          } else if (isAniscraperAddon) {
            if (!resolvedKitsuId) return;
            const kEp = episodeMapping?.absoluteEpisode || params.episodeNumber || 1;
            const kitsuSeg =
              params.mediaType === 'tv' ? `kitsu:${resolvedKitsuId}:${kEp}` : `kitsu:${resolvedKitsuId}`;
            const kitsuUrl = `${cleanBase}/stream/anime/${kitsuSeg}.json${manifestQuery ? `?${manifestQuery}` : ''}`;
            const kData = await fetchAddonJson(kitsuUrl, true);
            for (const st of kData?.streams || []) {
              if (st.url && seenUrls.has(st.url)) continue;
              if (st.url) seenUrls.add(st.url);
              streams.push(st);
            }
          } else {
            if (!baseId) return;
            const isPlavio = /plavio/i.test(addonHint);
            const isPlavioOrCnc = isPlavio || /cncverse/i.test(addonHint);
            const usesImdb = isPlavio || shouldUseImdbNumberingForStremioAddon(addonHint);
            const tmdbFallbackSeg =
              params.mediaType === 'tv' && params.tmdbId
                ? `tmdb:${params.tmdbId}:${params.seasonNumber || 1}:${params.episodeNumber || 1}`
                : params.tmdbId
                ? `tmdb:${params.tmdbId}`
                : tmdbSegment;
            const primarySegment =
              params.mediaType === 'tv' && episodeMapping?.differsFromTmdb && usesImdb
                ? imdbSegment
                : tmdbSegment;
            const buildEndpoint = (seg: string) =>
              `${cleanBase}/stream/${stremioType}/${seg}.json${manifestQuery ? `?${manifestQuery}` : ''}`;

            const altSeg = isPlavioOrCnc
              ? primarySegment.startsWith('tt') && tmdbFallbackSeg && primarySegment !== tmdbFallbackSeg
                ? tmdbFallbackSeg
                : baseId.startsWith('tt') && primarySegment !== baseId
                ? (params.mediaType === 'tv' ? imdbSegment : baseId)
                : ''
              : '';

            const kitsuAnimeUrl =
              supportsKitsuAnime && resolvedKitsuId
                ? `${cleanBase}/stream/anime/kitsu:${resolvedKitsuId}${
                    params.mediaType === 'tv'
                      ? `:${episodeMapping?.absoluteEpisode || params.episodeNumber || 1}`
                      : ''
                  }.json${manifestQuery ? `?${manifestQuery}` : ''}`
                : '';

            const [primaryData, altData, kitsuData] = await Promise.all([
              fetchAddonJson(buildEndpoint(primarySegment), isPlavioOrCnc),
              altSeg ? fetchAddonJson(buildEndpoint(altSeg), true) : Promise.resolve(null),
              kitsuAnimeUrl ? fetchAddonJson(kitsuAnimeUrl, false) : Promise.resolve(null),
            ]);

            for (const st of [...(primaryData?.streams || []), ...(altData?.streams || []), ...(kitsuData?.streams || [])]) {
              if (st.url && seenUrls.has(st.url)) continue;
              if (st.url) seenUrls.add(st.url);
              streams.push(st);
            }

            // Hybrid addons (PlavioHD / HdHub / CNCVerse) mix IMDb-indexed BluRay sources with TMDB mirrors:
            // if IMDb segment yielded fewer than 2 explicit episode-verified streams and TMDB wasn't already queried, fetch it
            if (
              params.mediaType === 'tv' &&
              episodeMapping?.differsFromTmdb &&
              /plavio|hdhub|cncverse/i.test(addonHint) &&
              altSeg !== tmdbSegment &&
              primarySegment !== tmdbSegment
            ) {
              const explicitImdbCount = streams.filter((st) => {
                const fn = st.behaviorHints?.filename || '';
                const tt = (st.title || st.name || '').split('📅')[0];
                const sig = extractEpisodeSignals(`${fn} ${tt}`);
                return sig.pairs.length > 0 || sig.episodesOnly.length > 0;
              }).length;
              if (explicitImdbCount < 2) {
                const tmdbFallbackData = await fetchAddonJson(buildEndpoint(tmdbSegment), isPlavioOrCnc);
                if (tmdbFallbackData?.streams?.length) {
                  for (const st of tmdbFallbackData.streams) {
                    if (st.url && seenUrls.has(st.url)) continue;
                    if (st.url) seenUrls.add(st.url);
                    streams.push(st);
                  }
                }
              }
            }
          }

          const addonCollected: StreamSource[] = [];

          streams.forEach((s, idx) => {
            const rawText = [
              s.name,
              s.title,
              s.description,
              s.quality,
              s.language,
              ...(s.languages || []),
              s.size,
              s.behaviorHints?.filename,
            ]
              .filter(Boolean)
              .join(' ');
            const quality = extractQuality(rawText);
            const languages = extractAudioLanguages(rawText);
            const seeders = extractSeeders(rawText, s.seed);
            const { sizeLabel, sizeGb } = extractSizeInfo(rawText, s.sizebytes);
            const hasExplicitFilenameOrYear = Boolean(
              s.behaviorHints?.filename || /\b(19\d{2}|20\d{2})\b/.test(rawText)
            );

            const rawTitleLine = (s.title || s.name || '').split('📅')[0].split('\n')[0].trim();
            const hasFileIdx = typeof s.fileIdx === 'number';

            // Reject untagged >6GB streams on TV shows/anime (blocks giant season-pack blobs like MoviesHunt 38.9GB / 6.2GB)
            const sigCheck = extractEpisodeSignals(
              [s.behaviorHints?.filename, rawTitleLine, s.name].filter(Boolean).join(' ')
            );
            const hasExplicitEpisodeTag = sigCheck.pairs.length > 0 || sigCheck.episodesOnly.length > 0;
            const hasExplicitFilename = Boolean(s.behaviorHints?.filename?.trim());
            if (
              params.mediaType === 'tv' &&
              sizeGb !== undefined &&
              sizeGb > 6 &&
              !hasExplicitEpisodeTag &&
              !hasExplicitFilename
            ) {
              return;
            }

            if (
              !isStremioStreamRelevant(
                rawText,
                params,
                hasExplicitFilenameOrYear,
                hasFileIdx,
                s.behaviorHints?.filename,
                rawTitleLine,
                episodeMapping
              )
            ) {
              return;
            }

            if (s.ytId && /^[a-zA-Z0-9_-]{6,}$/.test(s.ytId)) {
              // Ignore raw YouTube addon entries (frequently trailers/clips/wrong uploads)
              return;
            }

            const reqHeaders = s.behaviorHints?.proxyHeaders?.request;
            const encodedHeaders =
              reqHeaders && Object.keys(reqHeaders).length > 0
                ? encodeBase64UrlUtf8(reqHeaders)
                : '';

            // Only treat externalUrl as playable when it points directly to a media file, not a donation/config page
            const directMediaExtUrl =
              s.externalUrl && /\.(mp4|m3u8|webm)(\?|$)/i.test(s.externalUrl) ? s.externalUrl : undefined;
            let streamUrl = s.url || directMediaExtUrl;
            // Reject or unwrap /extract/ relay URLs (e.g. hd.plavio.site/.../extract/?index=0)
            if (streamUrl && /\/extract\/?(?:\?|$)/i.test(streamUrl)) {
              try {
                const parsedExtract = new URL(streamUrl);
                const innerTarget = (parsedExtract.searchParams.get('url') || '').trim();
                if (!innerTarget || !/^https?:\/\//i.test(innerTarget)) {
                  return;
                }
                streamUrl = innerTarget;
              } catch {
                return;
              }
            }
            // Reject HTML redirect/captcha/file-host landing pages masquerading as direct stream URLs (allow direct CDN endpoints like pixel.hubcloud.mov/?id= or gpdl.hubcloud.mov/?id=)
            const isDirectHubCloudCdn = /^https?:\/\/(?:pixel|gpdl|fsl|cdn)\.[^/]*\/\?id=/i.test(streamUrl || '');
            if (
              streamUrl &&
              !isDirectHubCloudCdn &&
              (/\/redirect\?p=/i.test(streamUrl) ||
                (/\b(hubdrive\.|gdflix\.|vcloud\.|filepress\.|photolinx\.|hubcloud\.mov\/(?:drive|file)\b|mixdrop\.|streamtape\.|doodstream\.|dood\.|filemoon\.|voe\.sx|upstream\.to|dropload\.|vidhide\.|lulustream\.|streamwish\.)/i.test(
                  streamUrl
                ) &&
                  !/\.(mp4|mkv|webm|m3u8)(\?|$)/i.test(streamUrl)))
            ) {
              return;
            }
            if (streamUrl && (streamUrl.startsWith('http://') || streamUrl.startsWith('https://'))) {
              const pdPageMatch = streamUrl.match(/^https?:\/\/pixeldrain\.(?:com|dev|net)\/u\/([a-zA-Z0-9_-]+)(?:[?#].*)?$/i);
              const resolvedHttpUrl = pdPageMatch?.[1]
                ? `https://pixeldrain.com/api/file/${pdPageMatch[1]}?download`
                : streamUrl;
              const title = s.title || s.name || s.description || `${addon.name} Stream ${idx + 1}`;
              if (
                /\b(live\s*tv|iptv|24\/7\s*live|channel\s*\d+)\b/i.test(`${title} ${s.name || ''}`) ||
                /\.ts(\?|$)/i.test(resolvedHttpUrl) ||
                /(?:\.(?:zip|rar|7z)(?:\b|$|%22|%27|&)|:\/\/ddl2\.[^/]*\.workers\.dev\/)/i.test(resolvedHttpUrl)
              ) {
                return;
              }
              // Reject wrong episodes/seasons OR wrong movies encoded inside signed download filenames
              let decodedUrlName = '';
              try {
                decodedUrlName = decodeURIComponent(resolvedHttpUrl);
              } catch {
                decodedUrlName = resolvedHttpUrl;
              }
              if (params.mediaType === 'tv' && params.seasonNumber && params.episodeNumber) {
                if (
                  !doesTextMatchTargetEpisode({
                    filename: s.behaviorHints?.filename,
                    primaryText: decodedUrlName,
                    season: params.seasonNumber,
                    episode: params.episodeNumber,
                    absoluteEpisode: episodeMapping?.absoluteEpisode,
                    alternatePairs: episodeMapping?.alternatePairs,
                    episodeTitle: episodeMapping?.episodeTitle,
                    conflictingEpisodeTitles: episodeMapping?.conflictingEpisodeTitles,
                    hasFileIdx: false,
                  })
                ) {
                  return;
                }
              } else if (params.mediaType === 'movie' && params.releaseYear && params.releaseYear > 1900) {
                const urlTail = decodedUrlName.split('?')[0].split('/').pop() || '';
                const urlYears = Array.from(urlTail.matchAll(/\b(19\d{2}|20\d{2})\b/g)).map((m) =>
                  Number(m[1])
                );
                if (urlYears.length > 0 && !urlYears.some((y) => Math.abs(y - params.releaseYear!) <= 1)) {
                  return;
                }
              }

              const lowerUrl = resolvedHttpUrl.toLowerCase();
              const urlWithoutQuery = lowerUrl.split('?')[0];
              const isHls =
                lowerUrl.includes('.m3u8') ||
                /\.(?:txt|list)$/i.test(urlWithoutQuery) ||
                /master\.txt|playlist\.txt|ferb\.st\//i.test(lowerUrl) ||
                rawText.toUpperCase().includes('HLS') ||
                rawText.toUpperCase().includes('M3U8') ||
                /nxstreamhub\.workers\.dev\/stream\//i.test(lowerUrl);
              const isDash =
                !isHls &&
                (/\.mpd(\?|$)/i.test(lowerUrl) || /\/manifest\.mpd\b/i.test(lowerUrl));
              const filenameHint = s.behaviorHints?.filename || '';
              let innerQueryUrl = '';
              try {
                innerQueryUrl = (new URL(resolvedHttpUrl).searchParams.get('url') || '').toLowerCase();
              } catch {}
              const isExplicitBrowserMp4 =
                (/\.(mp4|webm)(\?|$)/i.test(urlWithoutQuery) && !innerQueryUrl) ||
                /\.(mp4|webm)(\?|$)/i.test(innerQueryUrl) ||
                /\.(mp4|webm)$/i.test(filenameHint);
              const hasHeavyAudioOrContainerHint = /(?<![a-z0-9])(\.mkv|mkv|dts|truehd|ddp|eac3|ac3|remux|x265|hevc|10bit)(?![a-z0-9])/i.test(
                `${rawText} ${filenameHint}`
              );
              const isKnownMkvHost =
                !isExplicitBrowserMp4 &&
                !isHls &&
                hasHeavyAudioOrContainerHint &&
                /(?:\.r2\.cloudflarestorage\.com\/|pixeldrain\.(?:com|dev)\/api\/file\/|video-downloads\.googleusercontent\.com\/|googleusercontent\.com\/|workers\.dev\/)/i.test(
                  lowerUrl
                );
              const isMkvOrUnsupported =
                !isHls &&
                !isDash &&
                !isExplicitBrowserMp4 &&
                (/\.(mkv|avi|flv|wmv|mov|m4v|ts)(\?|$)/i.test(lowerUrl) ||
                  /\.(mkv|avi|flv|wmv|mov|m4v|ts)$/i.test(filenameHint) ||
                  isKnownMkvHost ||
                  s.behaviorHints?.notWebReady === true ||
                  /(?<![a-z0-9])(\.mkv|dts|truehd|ddp|eac3|remux)(?![a-z0-9])/i.test(rawText));
              const isHevc = /(?<![a-z0-9])(x265|hevc|10bit|av1)(?![a-z0-9])/i.test(rawText);

              const maxAllowedGb = /(?<![a-z0-9])(hindi|hin|hi|dual|multi)(?![a-z0-9])|🇮🇳/i.test(rawText) ? 35 : 12;
              if (isMkvOrUnsupported && sizeGb !== undefined && sizeGb > maxAllowedGb) {
                return;
              }

              // BUG-11: Keep HLS/DASH dual-audio as one single Dual item; remux non-HLS multi-audio per track consistently
              if ((isHls || isDash) && languages.length > 1) {
                const dualLabel = `Dual (${languages.join(' / ')})`;
                const finalUrl = resolvedHttpUrl.startsWith('/api/')
                  ? resolvedHttpUrl
                  : `/api/stream-proxy?url=${encodeURIComponent(resolvedHttpUrl)}${
                      encodedHeaders ? `&h=${encodeURIComponent(encodedHeaders)}` : ''
                    }`;
                addonCollected.push({
                  id: `stremio-${addon.id}-${idx}-dual`,
                  providerName: addon.name,
                  label: title.split('\n')[0].slice(0, 64),
                  quality,
                  url: finalUrl,
                  format: isDash ? 'dash' : 'hls',
                  headers: reqHeaders,
                  audioLanguage: dualLabel,
                  sizeLabel,
                  seeders,
                  note: `Stremio · ${addon.name} · ${quality}`,
                  isDefault: false,
                  isDirectPlayable: !s.behaviorHints?.notWebReady,
                  isVerified: hasExplicitEpisodeTag,
                });
              } else {
                const isMultiLang = languages.length > 1;
                languages.forEach((singleLang, langIdx) => {
                  const needsRemuxForTrack = isMkvOrUnsupported || (!isHls && !isDash && isMultiLang);
                  const needsProxy =
                    needsRemuxForTrack || Boolean(encodedHeaders) || !resolvedHttpUrl.startsWith('/api/');
                  const remuxLangQuery =
                    isMultiLang && singleLang && !/^(original|multi|dual)$/i.test(singleLang)
                      ? `&lang=${encodeURIComponent(singleLang)}`
                      : '';
                  const finalUrl = needsProxy
                    ? `/api/stream-proxy?url=${encodeURIComponent(resolvedHttpUrl)}${
                        encodedHeaders ? `&h=${encodeURIComponent(encodedHeaders)}` : ''
                      }${needsRemuxForTrack ? `&remux=1${isHevc ? '&hevc=1' : ''}${remuxLangQuery}` : ''}`
                    : resolvedHttpUrl;

                  addonCollected.push({
                    id: `stremio-${addon.id}-${idx}-l${langIdx}`,
                    providerName: addon.name,
                    label: title.split('\n')[0].slice(0, 64),
                    quality,
                    url: finalUrl,
                    format: isDash ? 'dash' : isHls ? 'hls' : 'mp4',
                    headers: isDash ? reqHeaders : undefined,
                    audioLanguage: singleLang,
                    sizeLabel,
                    seeders,
                    note: `Stremio · ${addon.name} · ${quality}`,
                    isDefault: false,
                    isDirectPlayable: !needsRemuxForTrack && !s.behaviorHints?.notWebReady,
                    isVerified: hasExplicitEpisodeTag,
                  });
                });
              }
              return;
            }

            let resolvedInfoHash = normalizeBtihToHex(s.infoHash);
            let magnetTrackers: string[] = [];

            const rawMagnetCandidate =
              (s.magnet && s.magnet.startsWith('magnet:') ? s.magnet : '') ||
              (s.url && s.url.startsWith('magnet:') ? s.url : '') ||
              (s.externalUrl && s.externalUrl.startsWith('magnet:') ? s.externalUrl : '');
            if (rawMagnetCandidate) {
              if (!resolvedInfoHash) {
                const hashMatch = rawMagnetCandidate.match(/xt=urn:btih:([a-fA-F0-9]{40}|[A-Za-z2-7]{32})/i);
                if (hashMatch?.[1]) {
                  resolvedInfoHash = normalizeBtihToHex(hashMatch[1]);
                }
              }
              try {
                const magUrl = new URL(rawMagnetCandidate);
                magnetTrackers = magUrl.searchParams
                  .getAll('tr')
                  .map((t) => t.trim())
                  .filter((t) => t.startsWith('udp://') || t.startsWith('http'));
              } catch {}
            }

            if (resolvedInfoHash) {
              if (!p2pEnabled) {
                return;
              }
              const filename = s.behaviorHints?.filename || s.title || '';
              const isMp4 = /\.mp4\b/i.test(filename);
              const isHevc = /\b(x265|hevc|10bit)\b/i.test(rawText);
              const baseNeedsRemux =
                !isMp4 || /\b(\.mkv|\.avi|\.m4v|\.mov|x265|hevc|10bit|dts|truehd|ddp|eac3|ac3)\b/i.test(rawText);
              const sourceTrackers = (s.sources || [])
                .map((src) => (src.startsWith('tracker:') ? src.slice('tracker:'.length) : src))
                .filter((src) => src.startsWith('udp://') || src.startsWith('http'));
              const trackers = Array.from(new Set([...sourceTrackers, ...magnetTrackers]))
                .slice(0, 12)
                .join(',');

              const displayLabel =
                (s.title || filename || `${addon.name} ${quality}`).split('\n')[0].slice(0, 64);

              const seasonEpQuery =
                params.mediaType === 'tv' && params.seasonNumber && params.episodeNumber
                  ? `&season=${params.seasonNumber}&episode=${params.episodeNumber}${
                      episodeMapping?.absoluteEpisode ? `&absEp=${episodeMapping.absoluteEpisode}` : ''
                    }${
                      episodeMapping?.differsFromTmdb
                        ? `&altSeason=${episodeMapping.imdbSeason}&altEp=${episodeMapping.imdbEpisode}`
                        : ''
                    }`
                  : '';

              const isMultiLang = languages.length > 1;
              languages.forEach((singleLang, langIdx) => {
                const needsRemux = baseNeedsRemux || isMultiLang;
                const p2pEnabled = storageService.getP2PTorrentEnabled();
                const prebufferMb = storageService.getP2PPrebufferSizeMb();
                // Only pass &lang= when the torrent actually carries multiple audio tracks, avoiding redundant ffprobe startup probes on single-audio files
                const langQuery =
                  isMultiLang && singleLang && !/^(original|multi|dual)$/i.test(singleLang)
                    ? `&lang=${encodeURIComponent(singleLang)}`
                    : '';
                const torrentUrl = `/api/torrent/stream?infoHash=${encodeURIComponent(resolvedInfoHash)}${
                  typeof s.fileIdx === 'number' ? `&fileIdx=${s.fileIdx}` : ''
                }${seasonEpQuery}${trackers ? `&tr=${encodeURIComponent(trackers)}` : ''}${needsRemux ? '&remux=1' : ''}${
                  isHevc ? '&hevc=1' : ''
                }${langQuery}&p2p=${p2pEnabled ? '1' : '0'}&prebufferMb=${prebufferMb}`;

                addonCollected.push({
                  id: `stremio-${addon.id}-p2p-${idx}-l${langIdx}`,
                  providerName: addon.name,
                  label: displayLabel,
                  quality,
                  url: torrentUrl,
                  format: 'mp4',
                  audioLanguage: singleLang,
                  sizeLabel,
                  seeders,
                  note: `P2P${sizeLabel ? ` · ${sizeLabel}` : ''}${seeders !== undefined ? ` · ${seeders} seeders` : ''}`,
                  isDefault: false,
                  isDirectPlayable: false,
                });
              });
            }
          });

          const isHindiOrDual = (item: StreamSource) =>
            /(?<![a-z0-9])(hindi|hin|hi)(?![a-z0-9])|🇮🇳/i.test(`${item.audioLanguage || ''} ${item.label}`);

          const getItemGb = (item: StreamSource): number | null => {
            const gbMatch = item.sizeLabel?.match(/^([\d.]+)GB$/i);
            return gbMatch ? parseFloat(gbMatch[1]) : null;
          };

          const filteredByLang = addonCollected.filter((item) =>
            isAllowedStreamLanguage(item.audioLanguage, item.label, isAnimeMedia)
          );

          const hasLighter = filteredByLang.some((item) => {
            const gb = getItemGb(item);
            return gb === null || gb <= 8;
          });
          const hasLighterHindi = filteredByLang.some((item) => {
            if (!isHindiOrDual(item)) return false;
            const gb = getItemGb(item);
            return gb === null || gb <= 10;
          });
          const filtered = hasLighter
            ? filteredByLang.filter((item) => {
                const gb = getItemGb(item);
                if (gb === null) return true;
                if (isHindiOrDual(item)) {
                  // Only keep >12GB Hindi files when no lighter <=10GB Hindi mirror is available
                  return !hasLighterHindi || gb <= 12;
                }
                return gb <= 8;
              })
            : filteredByLang;

          const getSortTier = (item: StreamSource): number => {
            if (isPlavioHdSource(item)) return item.isVerified ? -2 : 0.25;
            const u = (item.url || '').toLowerCase();
            if (u.includes('/api/torrent/stream')) return 4;
            if (item.format === 'mp4' && item.isDirectPlayable !== false && !u.includes('remux=1')) {
              return item.isVerified ? -1.5 : -0.5;
            }
            if (item.format === 'hls') return item.isVerified ? -1 : 0;
            if (item.format === 'dash' || (item.isDirectPlayable !== false && !u.includes('remux=1'))) {
              return item.isVerified ? 0 : 1;
            }
            if (u.includes('googleusercontent.com')) return 3;
            return 2;
          };

          filtered.sort((a, b) => {
            const tierDiff = getSortTier(a) - getSortTier(b);
            if (tierDiff !== 0) return tierDiff;
            const aGb = getItemGb(a);
            const bGb = getItemGb(b);
            if (aGb !== null && bGb !== null && Math.abs(aGb - bGb) > 0.5) {
              return aGb - bGb;
            }
            return (b.seeders || 0) - (a.seeders || 0);
          });

          // Prioritize PlavioHD on top, then Hindi streams so other languages never crowd out Hindi or PlavioHD at the 60-item cap
          const perLangCount = new Map<string, number>();
          const balanced: StreamSource[] = [];
          const plavioHindi = filtered.filter((item) => isPlavioHdSource(item) && isHindiOrDual(item));
          const plavioOther = filtered.filter((item) => isPlavioHdSource(item) && !isHindiOrDual(item));
          const otherHindi = filtered.filter((item) => !isPlavioHdSource(item) && isHindiOrDual(item));
          const otherRest = filtered.filter((item) => !isPlavioHdSource(item) && !isHindiOrDual(item));
          const hindiFirstPool = [...plavioHindi, ...plavioOther, ...otherHindi, ...otherRest];
          for (const item of hindiFirstPool) {
            const langKey = (item.audioLanguage || 'Original').toLowerCase();
            const count = perLangCount.get(langKey) || 0;
            if (count < 12 && balanced.length < 60) {
              perLangCount.set(langKey, count + 1);
              balanced.push(item);
            }
          }

          sources.push(...balanced);
          if (balanced.length > 0 && onBatch) {
            onBatch(balanced);
          }
        } catch {
          // Skip addon on timeout or network block
        }
      })
    );

    return sources;
  },
};
