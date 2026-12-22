import {
  STREMIO_ADDONS_NET_DIRECTORY,
  StremioNetDirectoryAddon,
} from '../data/nuvioAndStremioCatalog';
import {
  LiveChannel,
  LiveDrmConfig,
  StremioAddonConfig,
  StremioManifest,
} from '../types/media';
import { normalizeStremioUrlKey, stremioAddonService } from './stremioAddonService';
import { iptvOrgService } from './iptvOrgService';
import { sanitizeSourceDisplayName } from '../utils/streamFilters';

export type UnifiedLiveSourceKind = 'stremio-live';
export type LiveProbeStatus = 'idle' | 'checking' | 'online' | 'degraded' | 'offline';
export type LiveInputMode = 'stremio';

export interface UnifiedLiveSource {
  key: string;
  id: string;
  kind: UnifiedLiveSourceKind;
  name: string;
  url: string;
  enabled: boolean;
  isBuiltIn: boolean;
  description?: string;
  channelCount?: number;
  lastSyncedAt?: string;
  version?: string;
  logo?: string;
  stremioAddon?: StremioAddonConfig;
}

export interface LiveSourceProbeResult {
  sourceKey: string;
  status: LiveProbeStatus;
  latencyMs?: number;
  channelCount?: number;
  detail: string;
  checkedAt: number;
}

const LIVE_TV_DIRECTORY_MANIFESTS = new Set(
  STREMIO_ADDONS_NET_DIRECTORY.filter((a) => a.category === 'Live TV & Sports').map((a) =>
    normalizeStremioUrlKey(a.manifestUrl)
  )
);

const LIVE_TV_DIRECTORY_IDS = new Set(
  STREMIO_ADDONS_NET_DIRECTORY.filter((a) => a.category === 'Live TV & Sports').map((a) => a.id)
);

const LEGACY_LIVE_TV_MANIFEST_PATTERNS = [
  'fun.lnpx.workers.dev',
  'nebulawp.org/stremio/pluto-tv-addon',
  'fayatv.stravo.site',
  'stremverse1.alwaysdata.net',
  'stiptv.ddns.me',
];

const LEGACY_LIVE_TV_IDS = new Set([
  'stremionet-all-iptv',
  'stremionet-pluto-tv',
  'stremionet-fayatv',
  'stremionet-stremverse',
  'stremionet-m3uepg-tv-addon',
]);

interface RawStremioStream {
  name?: string;
  title?: string;
  description?: string;
  url?: string;
  externalUrl?: string;
  headers?: Record<string, string>;
  behaviorHints?: {
    notWebReady?: boolean;
    headers?: Record<string, string>;
    drm?: {
      type?: string;
      clearKeys?: Record<string, string>;
      licenseUrl?: string;
    };
    proxyHeaders?: {
      request?: Record<string, string>;
    };
  };
}

export interface LiveStreamResolutionOutcome {
  channels: LiveChannel[];
  reason?: string;
}

function resolveAddonAbsoluteUrl(rawUrl: string, addonBaseUrl?: string): string {
  const trimmed = (rawUrl || '').trim();
  if (!trimmed) return '';
  if (/^https?:\/\//i.test(trimmed)) return trimmed;
  if (trimmed.startsWith('//')) return `https:${trimmed}`;
  if (trimmed.startsWith('/') && addonBaseUrl) {
    if (addonBaseUrl.startsWith('/')) {
      return trimmed.startsWith('/api/')
        ? trimmed
        : `${addonBaseUrl.replace(/\/+$/, '')}${trimmed}`;
    }
    try {
      return new URL(trimmed, `${addonBaseUrl.replace(/\/+$/, '')}/`).toString();
    } catch {
      return '';
    }
  }
  return '';
}

function parseInlinePipeHeaders(rawUrl: string): {
  cleanUrl: string;
  inlineHeaders?: Record<string, string>;
} {
  const pipeIdx = rawUrl.indexOf('|');
  if (pipeIdx <= 0) {
    return { cleanUrl: rawUrl.trim() };
  }
  const cleanUrl = rawUrl.slice(0, pipeIdx).trim();
  const headerPart = rawUrl.slice(pipeIdx + 1).trim();
  if (!headerPart) {
    return { cleanUrl };
  }
  const parsed: Record<string, string> = {};
  for (const pair of headerPart.split('&')) {
    const eqIdx = pair.indexOf('=');
    if (eqIdx <= 0) continue;
    const rawKey = pair.slice(0, eqIdx).trim();
    const rawVal = pair.slice(eqIdx + 1).trim();
    if (!rawKey || !rawVal) continue;
    try {
      const k = decodeURIComponent(rawKey);
      const v = decodeURIComponent(rawVal);
      if (k && v) parsed[k] = v;
    } catch {
      parsed[rawKey] = rawVal;
    }
  }
  return {
    cleanUrl,
    inlineHeaders: Object.keys(parsed).length > 0 ? parsed : undefined,
  };
}

function extractClearKeyDrmConfig(
  streamObj?: RawStremioStream | null,
  addonBaseUrl?: string,
  rawUrl?: string
): LiveDrmConfig | undefined {
  const drm = streamObj?.behaviorHints?.drm;
  const clearKeys: Record<string, string> = {};

  const ingestPair = (k: unknown, v: unknown) => {
    const kid = typeof k === 'string' ? k.trim().replace(/^0x/i, '') : '';
    const key = typeof v === 'string' ? v.trim().replace(/^0x/i, '') : '';
    if (kid && key) {
      clearKeys[kid] = key;
    }
  };

  if (drm?.clearKeys) {
    if (Array.isArray(drm.clearKeys)) {
      for (const item of drm.clearKeys) {
        if (typeof item === 'string') {
          const splitIdx = item.includes(':') ? item.indexOf(':') : item.indexOf('=');
          if (splitIdx > 0) {
            ingestPair(item.slice(0, splitIdx), item.slice(splitIdx + 1));
          }
        } else if (item && typeof item === 'object') {
          const rawItem = item as Record<string, unknown>;
          const kid = rawItem.keyId || rawItem.kid || rawItem.id;
          const key = rawItem.key || rawItem.k || rawItem.value;
          ingestPair(kid, key);
        }
      }
    } else if (typeof drm.clearKeys === 'object') {
      for (const [k, v] of Object.entries(drm.clearKeys)) {
        ingestPair(k, v);
      }
    } else if (typeof drm.clearKeys === 'string') {
      const parts = (drm.clearKeys as string).split(/[,;&]/);
      for (const part of parts) {
        const splitIdx = part.includes(':') ? part.indexOf(':') : part.indexOf('=');
        if (splitIdx > 0) {
          ingestPair(part.slice(0, splitIdx), part.slice(splitIdx + 1));
        }
      }
    }
  }

  // Also check URL parameters or pipe headers for inline ClearKeys
  const urlToCheck = rawUrl || streamObj?.url || '';
  if (urlToCheck && Object.keys(clearKeys).length === 0) {
    try {
      const cleanTarget = urlToCheck.split('|')[0].trim();
      const parsedUrl = new URL(cleanTarget);
      const ckParam = parsedUrl.searchParams.get('clearkey') || parsedUrl.searchParams.get('ck');
      const kidParam = parsedUrl.searchParams.get('key_id') || parsedUrl.searchParams.get('kid');
      const keyParam = parsedUrl.searchParams.get('key') || parsedUrl.searchParams.get('k');
      if (ckParam && (ckParam.includes(':') || ckParam.includes('='))) {
        const splitIdx = ckParam.includes(':') ? ckParam.indexOf(':') : ckParam.indexOf('=');
        ingestPair(ckParam.slice(0, splitIdx), ckParam.slice(splitIdx + 1));
      } else if (kidParam && keyParam) {
        ingestPair(kidParam, keyParam);
      }
    } catch {}
  }

  const rawType = (drm?.type || '').trim();
  const rawLic = (drm?.licenseUrl || '').trim();
  const sanitizedRawLic =
    rawLic &&
    (/\/license[^/?#]*\?(?:[^&#=]+=?)$/i.test(rawLic) || /[?&](?:id|key|kid|token)=?$/i.test(rawLic))
      ? ''
      : rawLic;
  const licenseUrl = sanitizedRawLic
    ? resolveAddonAbsoluteUrl(sanitizedRawLic, addonBaseUrl) || sanitizedRawLic
    : undefined;
  const hasClearKeys = Object.keys(clearKeys).length > 0;
  const isUnsupportedDrm =
    /\b(widevine|playready|fairplay|nagra|verimatrix)\b/i.test(rawType) && !hasClearKeys;
  if (isUnsupportedDrm) return undefined;
  if (!hasClearKeys && !licenseUrl && !rawType) return undefined;
  return {
    type: hasClearKeys ? 'clearKey' : rawType || undefined,
    clearKeys: hasClearKeys ? clearKeys : undefined,
    licenseUrl,
  };
}

function isDashStreamUrl(url: string, streamObj?: RawStremioStream | null): boolean {
  const cleanUrl = (url || '').split('?')[0].toLowerCase();
  if (cleanUrl.endsWith('.mpd') || /\.mpd(\b|\?|&|$)/i.test(url)) return true;
  if (
    streamObj?.behaviorHints?.drm &&
    !cleanUrl.endsWith('.m3u8') &&
    !/\.m3u8(\b|\?|&|$)/i.test(url)
  ) {
    return true;
  }
  return false;
}

function classifyNonPlayableAddonStream(
  streamObj: RawStremioStream,
  resolvedUrl: string
): 'configure' | 'premium' | 'external' | 'drm' | null {
  const labelText = `${streamObj.name || ''} ${streamObj.title || ''} ${streamObj.description || ''}`.toLowerCase();
  const rawUrlTrimmed = (streamObj.url || streamObj.externalUrl || '').trim();
  if (/^<!doctype|^<html/i.test(rawUrlTrimmed)) {
    return 'external';
  }
  const urlLower = resolvedUrl.toLowerCase();

  if (
    /\/configure(\b|\/|\?|#|$)/i.test(urlLower) ||
    /token-required/i.test(urlLower) ||
    /video\.twimg\.com\/amplify_video\/2068980653379764224/i.test(urlLower) ||
    /\/no[-_]?link(\b|\.|\?|\/|$)|placeholder\.(m3u8|mp4)|example\.com\/|offline\.(m3u8|mp4)|stream[-_]?not[-_]?found/i.test(
      urlLower
    ) ||
    /token\s*required|subscription\s*token|valid\s+[\w\s]*subscription|visit\s+our\s+site\s+to\s+subscribe|use\s+mediaflow\s+proxy|xtra\s+subscription|please\s+reinstall|reinstall\s+the\s+addon|visit\s+\S+\/configure|configure\s+the\s+addon|activare\s+obligatorie/i.test(
      labelText
    )
  ) {
    return 'configure';
  }
  if (
    /payments\./i.test(urlLower) ||
    /🔒|go\s+premium|\/packages\/|\$\d+\s*\/\s*mo|xtra\s+subscription/i.test(`${labelText} ${urlLower}`)
  ) {
    return 'premium';
  }

  const drmCfg = extractClearKeyDrmConfig(streamObj, undefined, resolvedUrl);
  const drmTypeLower = (drmCfg?.type || streamObj.behaviorHints?.drm?.type || '').trim().toLowerCase();
  const hasStaticClearKeys = Boolean(
    drmCfg?.clearKeys && Object.keys(drmCfg.clearKeys).length > 0
  );
  const hasClearKeyLicense = Boolean(
    drmCfg?.licenseUrl &&
      (!drmTypeLower || drmTypeLower.includes('clearkey') || drmTypeLower.includes('clear_key'))
  );
  const isHardwareDrm = Boolean(
    drmTypeLower &&
      /(widevine|playready|fairplay|nagra|verimatrix)/i.test(drmTypeLower) &&
      !hasStaticClearKeys &&
      !hasClearKeyLicense
  );
  const hasUnsupportedDrmObject = Boolean(
    streamObj.behaviorHints?.drm && !hasStaticClearKeys && !hasClearKeyLicense
  );
  const isUnconfiguredCencDash =
    !hasStaticClearKeys &&
    !hasClearKeyLicense &&
    (/\/enc\/.*\/cenc[-_]?(?:sd|hd)?\.mpd|[/_.-]cenc[-_]?(?:sd|hd)?\.mpd(\b|\?|&|$)|\/dash(?:-sd)?\/enc\//i.test(
      urlLower
    ) ||
      /(widevine|playready|fairplay)/i.test(labelText));

  if (isHardwareDrm || hasUnsupportedDrmObject || isUnconfiguredCencDash) {
    return 'drm';
  }
  // Reject any stream explicitly labeled with DRM, Widevine, or Protected when no ClearKeys or ClearKey license exist
  if (
    /\[\s*(?:drm|widevine|protected|token)\s*\]/i.test(labelText) &&
    !hasStaticClearKeys &&
    !hasClearKeyLicense
  ) {
    return 'drm';
  }

  if (
    /\/donate(\b|\/|\?|#|$)|ko-fi\.com|patreon\.com|buymeacoffee\.com|paypal\.me|livepix\.gg|discord\.gg|t\.me\/|youtube\.com\/watch|youtu\.be\//i.test(
      urlLower
    )
  ) {
    return 'external';
  }
  if (!streamObj.url && streamObj.externalUrl) {
    return 'external';
  }
  const hasMediaHintInUrl = /\.(m3u8|mpd|mp4|m4v|webm|ts)(\b|\?|&|$)/i.test(urlLower);
  if (
    !hasMediaHintInUrl &&
    /\/watch\/[0-9a-f-]{8,}|\/player\/|\/embed(?:\/|\?|$)|\.(html?|xhtml|php|aspx?)(\?|$)/i.test(urlLower)
  ) {
    return 'external';
  }
  return null;
}

function extractStremioStreamHeaders(
  streamObj?: RawStremioStream | null,
  inlineHeaders?: Record<string, string>
): Record<string, string> | undefined {
  const merged: Record<string, string> = {};
  const isValidHeaderKey = (k: string) =>
    /^[!#$%&'*+\-.^_`|~0-9A-Za-z]+$/.test(k) && !k.includes('%') && !k.includes('|');

  const ingestHeaderMap = (map?: Record<string, string>) => {
    if (!map || typeof map !== 'object') return;
    for (const [rawKey, rawVal] of Object.entries(map)) {
      const k = rawKey.trim();
      if (!k || !isValidHeaderKey(k) || typeof rawVal !== 'string' || !rawVal.trim()) {
        continue;
      }
      merged[k] = rawVal.trim();
    }
  };

  ingestHeaderMap(inlineHeaders);
  if (streamObj) {
    ingestHeaderMap(streamObj.behaviorHints?.headers);
    ingestHeaderMap(streamObj.behaviorHints?.proxyHeaders?.request);
    ingestHeaderMap(streamObj.headers);
  }
  return Object.keys(merged).length > 0 ? merged : undefined;
}

function detectNeedsStreamRemux(
  url: string,
  streamObj?: RawStremioStream | null,
  metaHints?: { notWebReady?: boolean } | null
): boolean {
  const cleanUrl = (url || '').split('?')[0].toLowerCase();
  // HLS playlists (.m3u8), MPEG-DASH (.mpd), and native MP4/WebM play directly via Hls.js / dash.js / <video>
  if (
    cleanUrl.endsWith('.m3u8') ||
    /\.m3u8(\b|$)/i.test(url) ||
    cleanUrl.endsWith('.mpd') ||
    /\.mpd(\b|$)/i.test(url) ||
    Boolean(streamObj?.behaviorHints?.drm) ||
    /\/(load-playlist|playlist|manifest)(\b|\/|\?|$)/i.test(cleanUrl)
  ) {
    return false;
  }
  if (/\.(ts|mpegts|mkv|avi|flv|wmv)(\?|$)/i.test(url)) return true;
  if (/\.(mp4|m4v|webm)(\?|$)/i.test(cleanUrl)) return false;
  return Boolean(streamObj?.behaviorHints?.notWebReady || metaHints?.notWebReady);
}

function inferLiveCategoryGroup(rawGroup: string, channelName: string): string {
  const cleanRaw = (rawGroup || '').trim();
  const hay = `${cleanRaw} ${channelName}`.toLowerCase();

  // Strict Cricket Detection (checked first so cricket leagues like "International League T20" / "ILT20" are never miscategorized as Football)
  if (
    /\b(cricket|t20|t10|odi|test match|ipl|bbl|wbbl|psl|cpl|ilt20|il\s*t20|international league|sa20|bpl|lpl|mlc|wpl|vitality blast|super smash|caribbean premier league|pakistan super league|bangladesh premier league|lanka premier league|major league cricket|abu dhabi t10|ashes|ranji|hundred|willow|cric|pcb|bcci|icc|asia cup|world cup|ptv sports|a sports|ten cricket|star sports|sky sports cricket|fox cricket|super\s*sport\s*cricket|scorchers|hurricanes|warriorz|giants|vipers|mi emirates|knight riders|super kings|sunrisers|royals)\b/i.test(
      hay
    )
  ) {
    return 'Cricket';
  }

  // Strict Football Detection
  if (
    /\b(football|soccer|futebol|premiere|epl|efl|premier league|championship|fa cup|carabao|ucl|champions league|europa|conference league|la liga|laliga|serie a|serie b|bundesliga|ligue 1|mls|saudi pro|scottish|celtic|rangers|juventus|inter milan|ac milan|napoli|bayern|dortmund|psg|arsenal|chelsea|liverpool|man city|man utd|manchester united|tottenham|newcastle|aston villa|fifa|uefa|mutv|lfctv|chelsea tv|real madrid|barca|barcelona|sportv|tnt ?sports?|sky sports (?:premier|football)|bein sports|copa)\b/i.test(
      hay
    )
  ) {
    return 'Football';
  }
  if (/\b(esportes?|sports?)\b/i.test(cleanRaw)) return 'Sports';
  if (/\b(not[ií]cias?|news)\b/i.test(cleanRaw)) return 'News';
  if (/\b(filmes?|movies?|cinema)\b/i.test(cleanRaw)) return 'Movies';
  if (/\b(infantil|kids?|crian[cç]as?)\b/i.test(cleanRaw)) return 'Kids';
  if (/\b(variedades?|abertos?|entertainment|geral|general)\b/i.test(cleanRaw)) return 'Entertainment';
  if (/^all$/i.test(cleanRaw)) return 'Live TV';
  return cleanRaw || 'Live TV';
}

function scoreCatalogPriority(cat: { type?: string; id?: string; name?: string; extra?: Array<{ name?: string; isRequired?: boolean }> }): number {
  const id = (cat.id || '').toLowerCase();
  const name = (cat.name || '').toLowerCase();
  const type = (cat.type || '').toLowerCase();
  const hay = `${type} ${id} ${name}`;

  if (/\b(nsfw|xxx|adult|porn|erotic)\b/i.test(hay)) return -100;
  if (
    id.includes('country_filter') ||
    id.endsWith('_filter') ||
    id.includes('replays') ||
    id.includes('highlights') ||
    id.includes('undefined') ||
    id.includes('token-required')
  ) {
    return -50;
  }
  if (Array.isArray(cat.extra) && cat.extra.some((e) => e.isRequired && e.name === 'skip')) {
    return -20;
  }

  let score = 0;
  if (
    /\b(live|sports_live|live-and-upcoming|live_networks|abc_live|tvvio|meufutebol|stremverse_live|dlstreams|iptv_channels|watchio-tv|pluto_popular|pluto|cat_all|cat_sports)\b/i.test(
      hay
    )
  ) {
    score += 65;
  }
  if (/\b(cricket|football|soccer|futebol|esportes?|sports?)\b/i.test(hay)) score += 50;
  if (/\b(news|hindi|bengali|english|movies|entertainment|kids)\b/i.test(hay)) score += 35;
  if (type === 'tv' || type === 'sports' || type === 'sport' || type === 'channel') score += 15;
  return score;
}

function isCricfyAddonConfig(addon: Pick<StremioAddonConfig, 'id' | 'name' | 'manifestUrl'>): boolean {
  const norm = normalizeStremioUrlKey(addon.manifestUrl || '');
  return (
    addon.id === 'stremionet-cricfy-sports' ||
    addon.id === 'org.cricfy.stremio' ||
    norm.includes('cricfy-stremio-addon.vercel.app') ||
    /\bcricfy\b/i.test(`${addon.id || ''} ${addon.name || ''}`)
  );
}

function isPlayfyAddonConfig(addon: Pick<StremioAddonConfig, 'id' | 'name' | 'manifestUrl'>): boolean {
  const norm = normalizeStremioUrlKey(addon.manifestUrl || '');
  return (
    addon.id === 'builtin-playfy-tv' ||
    addon.id === 'org.playfy.stremio' ||
    norm.startsWith('/api/playfy') ||
    /\bplayfy\b/i.test(`${addon.id || ''} ${addon.name || ''}`)
  );
}

function scoreCricfyGenrePriority(genre: string): number {
  const g = genre.trim().toUpperCase();
  if (g === 'FANCODE IND' || g === 'FANCODE' || g === 'FANCODE (IND)') return 120;
  if (g === 'SONYLIV') return 115;
  if (g === 'CRICHD' || g.includes('CRICKET')) return 112;
  if (g === 'AYNA 2' || g === 'SONY BD' || g === 'AKASH GO') return 110;
  if (g === 'WAVES OTT' || g === 'PLUTO TV' || g === 'SAMSUNG TV' || g === 'TUBI TV') return 106;
  if (g === 'TAPMAD LIVE' || g === 'TAPMAD PK' || g === 'PRIME LIVE') return 102;
  if (g === 'PRIME X SONYLIV') return 10;
  if (g === 'SKY SPORTS') return 98;
  if (g === 'FREE SPORTS') return 94;
  if (g === 'JIOHOTSTAR' || g === 'JIO CINEMA IND' || g === 'JIOTV+') return 92;
  if (g === 'INDIA TV' || g === 'INDIA TV 2' || g === 'INDIA' || g === 'INDIA 2') return 90;
  if (g === 'BANGLA' || g === 'PAKISTAN' || g === 'UK' || g === 'UNITED STATES') return 88;
  if (g === 'TOFFEE BD' || g === 'VOOT BD') return 86;
  if (g === 'SUN DIRECT' || g === 'DISH TV' || g === 'DANGAL TV' || g === 'SUN NXT' || g === 'SUN NXT 2' || g === 'ZEE5 HD' || g === 'WATCHO') return 80;
  if (g === 'SOFAST' || g === 'DISTRO TV' || g === 'FREE TV' || g === 'PISHOW') return 72;
  if (g === 'WORLD TV 2') return 68;
  if (g.includes('SPORT') || g.includes('CRIC')) return 96;
  if (g.includes('LIVE')) return 75;
  return 50;
}

function sanitizeLiveChannelMeta(params: {
  rawName: string;
  rawGroup?: string;
  rawLogo?: string;
  rawBackdrop?: string;
}): {
  name: string;
  groupHint: string;
  logo?: string;
  thumbnail?: string;
} | null {
  let name = (params.rawName || '').trim();
  if (!name) return null;

  let extractedGroup = (params.rawGroup || '').trim();
  let extractedLogo = (params.rawLogo || '').trim();

  // Fix leaked M3U quote attributes in catalog titles (e.g. `q_90... " group-title="Entertainment", Star Suvarna`)
  if (/(?:group-title|tvg-logo|tvg-id|tvg-name|tvg-country|tvg-language)\s*=/i.test(name)) {
    const grpMatch = name.match(/group-title\s*=\s*"([^"]+)"/i);
    if (grpMatch?.[1]?.trim()) {
      extractedGroup = grpMatch[1].trim();
    }
    const logoMatch = name.match(/tvg-logo\s*=\s*"(https?:\/\/[^"]+)"/i);
    if (logoMatch?.[1]?.trim()) {
      extractedLogo = logoMatch[1].trim();
    }
    const afterAttrComma = name.match(
      /^.*?(?:group-title|tvg-logo|tvg-id|tvg-name|tvg-country|tvg-language|radio|aspect-ratio)\s*=\s*"[^"]*"[^,]*,\s*(.+)$/i
    );
    if (afterAttrComma?.[1]?.trim()) {
      name = afterAttrComma[1].trim();
    } else {
      const lastQuoteComma = name.lastIndexOf('",');
      if (lastQuoteComma !== -1) {
        name = name.slice(lastQuoteComma + 2).trim();
      }
    }
  }

  // Handle any remaining leaked attribute quotes or metadata headers
  if (name.includes('",')) {
    const lastQuoteComma = name.lastIndexOf('",');
    if (lastQuoteComma !== -1) {
      const candidate = name.slice(lastQuoteComma + 2).trim();
      if (candidate.length > 2) {
        name = candidate;
      }
    }
  }

  name = name
    .replace(/[☰═─]+/gu, ' ')
    .replace(/^[┃│|•\s]+/u, '')
    .replace(/[┃│]+\s*$/u, '')
    .replace(/[┃│]+/gu, ' · ')
    .replace(/\s*·\s*(?:·\s*)+/g, ' · ')
    .replace(/^\s*·\s*|\s*·\s*$/g, '')
    .replace(/\s+/g, ' ')
    .trim();
  if (!name || !/[\p{L}\p{N}]/u.test(name)) return null;

  // Drop decorative divider rows, highlights/replays stubs, DRM-only stubs, geo-blocked/token-gated placeholders
  if (
    /^[\s☰═─•|*_~-]+$/u.test(name) ||
    name.includes('🔒') ||
    /\[\s*(?:offline|dead|drm|widevine|protected|token-?required)\s*\]/i.test(name) ||
    /\b(full\s+highlights?|highlights?\b|\breplay\b|\brecap\b|upgrade\s+to\s+premium|go\s+premium|donate|support\s+us|reinstall\s+addon|configure\s+addon|activare\s+obligatorie)\b/i.test(
      `${name} ${extractedGroup}`
    )
  ) {
    return null;
  }

  const validHttpUrl = (u?: string) => {
    const s = (u || '').trim();
    return /^https?:\/\//i.test(s) ? s : undefined;
  };
  const cleanLogo = validHttpUrl(extractedLogo);
  const cleanThumb = validHttpUrl(params.rawBackdrop) || cleanLogo;

  return {
    name,
    groupHint: extractedGroup,
    logo: cleanLogo,
    thumbnail: cleanThumb,
  };
}

function inferCricfyGenreCategory(genre: string, channelName: string): string {
  const g = genre.trim().toUpperCase();
  const nameLower = (channelName || '').toLowerCase();

  // 1. Strict Cricket Detection First
  if (
    /\b(cricket|t20|t10|odi|test match|ipl|bbl|wbbl|psl|cpl|ilt20|il\s*t20|international league|sa20|bpl|lpl|mlc|wpl|vitality blast|super smash|caribbean premier league|pakistan super league|bangladesh premier league|lanka premier league|major league cricket|abu dhabi t10|ashes|ranji|hundred|willow|cric|pcb|bcci|icc|asia cup|world cup|ptv sports|a sports|ten cricket|star sports|sky sports cricket|fox cricket|super\s*sport\s*cricket|scorchers|hurricanes|warriorz|giants|vipers|mi emirates|knight riders|super kings|sunrisers|royals)\b/i.test(
      nameLower
    )
  ) {
    return 'Cricket';
  }

  // 2. Strict Football Detection (avoid bare \b(fc|sc|cf)\b matching cricket team abbreviations)
  if (
    /\b(football|soccer|futebol|premiere|epl|efl|premier league|championship|fa cup|carabao|ucl|champions league|europa|conference league|la liga|laliga|serie a|serie b|bundesliga|ligue 1|mls|saudi pro|scottish|celtic|rangers|juventus|inter milan|ac milan|napoli|bayern|dortmund|psg|arsenal|chelsea|liverpool|man city|man utd|manchester united|tottenham|newcastle|aston villa|fifa|uefa|mutv|lfctv|chelsea tv|real madrid|barca|barcelona|sportv|tnt ?sports?|sky sports (?:premier|football)|bein sports|copa)\b/i.test(
      nameLower
    )
  ) {
    return 'Football';
  }

  const inferred = inferLiveCategoryGroup(genre, channelName);
  if (inferred !== genre && inferred !== 'Live TV') {
    return inferred;
  }
  if (g === 'CRICHD' || g.includes('CRICKET')) {
    return 'Cricket';
  }
  if (
    g === 'FANCODE IND' ||
    g === 'FANCODE (IND)' ||
    g === 'SONYLIV' ||
    g === 'TAPMAD LIVE' ||
    g === 'TAPMAD PK' ||
    g === 'PRIME X SONYLIV' ||
    g === 'SKY SPORTS' ||
    g === 'FREE SPORTS'
  ) {
    return 'Sports';
  }
  if (g === 'DANGAL TV' || g === 'JIOHOTSTAR' || g === 'JIO CINEMA IND' || g === 'SONY BD' || g === 'SUN NXT' || g === 'SUN NXT 2' || g === 'ZEE5 HD' || g === 'PISHOW') {
    return 'Entertainment';
  }
  if (g === 'BANGLA' || g === 'AKASH GO') {
    return 'Entertainment';
  }
  return inferred;
}

const PURE_VOD_ADDON_REGEX =
  /\b(torrentio|torrentsdb|peerflix|thepiratebay|cinemeta|opensubtitles|subhero|subsource|hdhub4u|cncverse|meteor|knightcrawler|plaviohd|plavio)\b/i;

export function isLiveTvStremioAddon(
  addon: Pick<StremioAddonConfig, 'id' | 'name' | 'manifestUrl' | 'description'>
): boolean {
  if (isCricfyAddonConfig(addon) || isPlayfyAddonConfig(addon)) {
    return true;
  }
  const haystack = `${addon.id || ''} ${addon.name || ''} ${addon.description || ''} ${addon.manifestUrl || ''}`;
  if (/plavio\.site|plaviohd/i.test(haystack)) {
    return false;
  }
  const norm = normalizeStremioUrlKey(addon.manifestUrl || '');
  if (
    LIVE_TV_DIRECTORY_MANIFESTS.has(norm) ||
    LIVE_TV_DIRECTORY_IDS.has(addon.id) ||
    LEGACY_LIVE_TV_IDS.has(addon.id) ||
    LEGACY_LIVE_TV_MANIFEST_PATTERNS.some((p) => norm.includes(p))
  ) {
    return true;
  }
  if (!/\b(live\s*tv|live\s*sports?|iptv|tv\s*ao\s*vivo|esportes?\s*ao\s*vivo)\b/i.test(haystack) && (PURE_VOD_ADDON_REGEX.test(haystack) || /\bnuvio\s*streams\b/i.test(haystack))) {
    return false;
  }
  return /\b(live\s*tv|live\s*events|iptv|sports?|cricket|football|soccer|futebol|esportes?|ao\s*vivo|canais\s*de\s*tv|tvvio|stremverse|meufutebol|channels?|usa\s*tv|uk\s*tv|india\s*tv|argentina\s*tv|daddylive|pluto\s*tv|plex\s*live|samsung\s*tv|udptv|moveonjoy|tv\s*pass|thetvapp|cricfy|playfy)\b/i.test(
    haystack
  );
}

const LIVE_STREAM_CACHE_TTL_MS = 3 * 60 * 1000;
const resolvedLiveStreamCache = new Map<
  string,
  { outcome: LiveStreamResolutionOutcome; expiresAt: number }
>();
const inflightLiveStreamResolutions = new Map<string, Promise<LiveStreamResolutionOutcome>>();

async function fetchLiveAddonJson<T>(url: string, timeoutMs = 8500): Promise<T | null> {
  const tryOnce = async (
    target: string,
    ms: number
  ): Promise<{ data: T | null; shouldFallback: boolean }> => {
    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), ms);
    try {
      const res = await fetch(target, { signal: controller.signal });
      if (!res.ok) {
        return {
          data: null,
          shouldFallback: res.status >= 500 || [403, 451, 452, 475].includes(res.status),
        };
      }
      const text = await res.text();
      return {
        data: text.trim().startsWith('{') ? (JSON.parse(text) as T) : null,
        shouldFallback: !text.trim().startsWith('{'),
      };
    } catch (err) {
      const timedOut = err instanceof DOMException && err.name === 'AbortError';
      return { data: null, shouldFallback: !timedOut };
    } finally {
      window.clearTimeout(timer);
    }
  };

  if (url.startsWith('/')) {
    const direct = await tryOnce(url, timeoutMs);
    return direct.data;
  }

  const proxied = await tryOnce(`/api/proxy?url=${encodeURIComponent(url)}`, timeoutMs);
  if (proxied.data) return proxied.data;
  if (proxied.shouldFallback) {
    const direct = await tryOnce(url, Math.min(timeoutMs, 4500));
    return direct.data;
  }
  return null;
}

function normalizeResolvedStreams(
  rawStreams: RawStremioStream[],
  channel: LiveChannel,
  addonBaseUrl?: string
): LiveStreamResolutionOutcome {
  const seenFeedUrls = new Set<string>();
  const resolved: LiveChannel[] = [];
  let sawConfigure = false;
  let sawPremium = false;
  let sawExternal = false;
  let sawDrm = false;

  for (const s of rawStreams) {
    const rawCandidate = s.url || s.externalUrl || '';
    if (/^<!doctype|^<html/i.test(rawCandidate.trim())) {
      sawExternal = true;
      continue;
    }
    const { cleanUrl, inlineHeaders } = parseInlinePipeHeaders(rawCandidate);
    const feedUrl = resolveAddonAbsoluteUrl(cleanUrl, addonBaseUrl);
    if (!feedUrl) continue;

    const stubKind = classifyNonPlayableAddonStream(s, feedUrl);
    if (stubKind === 'configure') {
      sawConfigure = true;
      continue;
    }
    if (stubKind === 'premium') {
      sawPremium = true;
      continue;
    }
    if (stubKind === 'drm') {
      sawDrm = true;
      continue;
    }
    if (stubKind === 'external') {
      sawExternal = true;
      continue;
    }

    if (seenFeedUrls.has(feedUrl)) continue;
    seenFeedUrls.add(feedUrl);

    const labelTag = `${s.name || ''} ${s.title || ''}`;
    if (/\[(?:offline|dead)\]/i.test(labelTag)) {
      continue;
    }

    const headers = extractStremioStreamHeaders(s, inlineHeaders);
    const drm = extractClearKeyDrmConfig(s, addonBaseUrl);
    if (/\b(widevine|playready|fairplay)\b/i.test(s.behaviorHints?.drm?.type || '') && !drm) {
      sawDrm = true;
      continue;
    }
    const isDash = isDashStreamUrl(feedUrl, s);
    const needsRemux = detectNeedsStreamRemux(feedUrl, s);
    const streamTag = (s.title || s.name || '').replace(/\s+/g, ' ').trim();
    const isPlayFyChannelOrEvent =
      channel.id.startsWith('playfy-event-') ||
      /playfy/i.test(`${channel.playlistId || ''} ${channel.playlistName || ''} ${channel.stremioMeta?.addonId || ''} ${channel.stremioMeta?.addonName || ''}`) ||
      Boolean(channel.stremioMeta?.metaId?.startsWith('event:'));
    const idx = resolved.length;
    const safePlaylistLabel = sanitizeSourceDisplayName(
      channel.playlistName || channel.stremioMeta?.addonName,
      'Live Broadcast'
    );
    resolved.push({
      ...channel,
      id: idx === 0 ? channel.id : `${channel.id}-feed-${idx}`,
      name: isPlayFyChannelOrEvent
        ? (s.name || streamTag || channel.name).trim()
        : streamTag && idx > 0
        ? `${channel.name} (${streamTag})`
        : channel.name,
      streamUrl: feedUrl,
      playlistId: channel.playlistId || channel.stremioMeta?.addonId || '',
      playlistName: safePlaylistLabel,
      headers,
      needsRemux,
      streamFormat: isDash ? 'dash' : /\.mp4(\?|$)/i.test(feedUrl) ? 'mp4' : 'hls',
      drm,
      stremioMeta: undefined,
    });
  }

  const safeErrSource = sanitizeSourceDisplayName(channel.playlistName, 'This broadcast source');
  if (resolved.length > 0) {
    return { channels: resolved };
  }
  if (sawConfigure) {
    return {
      channels: [],
      reason: `${safeErrSource} requires reconfiguring its source link to return live streams.`,
    };
  }
  if (sawPremium && !sawExternal) {
    return {
      channels: [],
      reason: `${safeErrSource} only returned restricted streams for this channel.`,
    };
  }
  if (sawDrm && !sawExternal) {
    return {
      channels: [],
      reason: `${safeErrSource} uses protected broadcast DRM on this channel.`,
    };
  }
  if (sawExternal) {
    return {
      channels: [],
      reason: `${safeErrSource} only provided an external web link instead of a playable stream.`,
    };
  }
  return { channels: [] };
}

export const liveTvAddonService = {
  getDirectoryLiveStremioAddons(): StremioNetDirectoryAddon[] {
    return STREMIO_ADDONS_NET_DIRECTORY.filter((item) => item.category === 'Live TV & Sports');
  },

  buildUnifiedLiveSources(stremioAddons: StremioAddonConfig[]): UnifiedLiveSource[] {
    return stremioAddons
      .filter((a) => isLiveTvStremioAddon(a))
      .map((addon) => ({
        key: `stremio-live:${addon.id}`,
        id: addon.id,
        kind: 'stremio-live',
        name: addon.name,
        url: addon.manifestUrl,
        enabled: addon.enabled,
        isBuiltIn: false,
        description: addon.description || addon.manifestUrl,
        version: addon.version,
        logo: addon.logo,
        stremioAddon: addon,
      }));
  },

  clearLiveStreamCache(): void {
    resolvedLiveStreamCache.clear();
  },

  prefetchLiveChannelStreams(channel: LiveChannel): void {
    if (!channel.stremioMeta) return;
    void this.resolveLiveChannelStreamsDetailed(channel).catch(() => {});
  },

  async resolveLiveChannelStreamsDetailed(
    channel: LiveChannel
  ): Promise<LiveStreamResolutionOutcome> {
    if (!channel.stremioMeta) {
      return { channels: [channel] };
    }

    const { addonBaseUrl, querySuffix = '', metaType, metaId } = channel.stremioMeta;
    const cacheKey = `${addonBaseUrl}:${metaType}:${metaId}${querySuffix}`;
    const cached = resolvedLiveStreamCache.get(cacheKey);
    if (cached && cached.expiresAt > Date.now()) {
      return cached.outcome;
    }
    const existingInflight = inflightLiveStreamResolutions.get(cacheKey);
    if (existingInflight) {
      return existingInflight;
    }

    const workPromise = (async (): Promise<LiveStreamResolutionOutcome> => {
      const encodedType = encodeURIComponent(metaType);
      const encodedId = encodeURIComponent(metaId);
      const streamEndpoints = [
        `${addonBaseUrl}/stream/${encodedType}/${encodedId}.json${querySuffix}`,
      ];
      if (encodedId !== metaId) {
        streamEndpoints.push(`${addonBaseUrl}/stream/${metaType}/${metaId}.json${querySuffix}`);
      }

      let lastReason: string | undefined;

      for (const endpoint of streamEndpoints) {
        const streamData = await fetchLiveAddonJson<{ streams?: RawStremioStream[] }>(
          endpoint,
          6000
        );
        if (streamData?.streams && streamData.streams.length > 0) {
          const outcome = normalizeResolvedStreams(streamData.streams, channel, addonBaseUrl);
          if (outcome.channels.length > 0) {
            resolvedLiveStreamCache.set(cacheKey, {
              outcome,
              expiresAt: Date.now() + LIVE_STREAM_CACHE_TTL_MS,
            });
            return outcome;
          }
          if (outcome.reason) lastReason = outcome.reason;
        }
      }

      // Skip slow /meta fallback if /stream already gave a clear configure/premium/external stub reason
      if (!lastReason) {
        const metaEndpoint = `${addonBaseUrl}/meta/${encodedType}/${encodedId}.json${querySuffix}`;
        const metaData = await fetchLiveAddonJson<{
          meta?: {
            streams?: RawStremioStream[];
            behaviorHints?: { defaultVideoId?: string };
            videos?: Array<{ id?: string; streams?: RawStremioStream[] }>;
          };
        }>(metaEndpoint, 4500);

        const detail = metaData?.meta;
        if (detail) {
          const inlineMetaStreams = [
            ...(detail.streams || []),
            ...((detail.videos || []).flatMap((v) => v.streams || [])),
          ];
          if (inlineMetaStreams.length > 0) {
            const outcome = normalizeResolvedStreams(inlineMetaStreams, channel, addonBaseUrl);
            if (outcome.channels.length > 0) {
              resolvedLiveStreamCache.set(cacheKey, {
                outcome,
                expiresAt: Date.now() + LIVE_STREAM_CACHE_TTL_MS,
              });
              return outcome;
            }
            if (outcome.reason) lastReason = outcome.reason;
          }

          const altVideoId =
            detail.behaviorHints?.defaultVideoId || detail.videos?.[0]?.id || '';
          if (altVideoId && altVideoId !== metaId) {
            const vidEndpoint = `${addonBaseUrl}/stream/${encodedType}/${encodeURIComponent(altVideoId)}.json${querySuffix}`;
            const vidData = await fetchLiveAddonJson<{ streams?: RawStremioStream[] }>(
              vidEndpoint,
              5000
            );
            if (vidData?.streams && vidData.streams.length > 0) {
              const outcome = normalizeResolvedStreams(vidData.streams, channel, addonBaseUrl);
              if (outcome.channels.length > 0) {
                resolvedLiveStreamCache.set(cacheKey, {
                  outcome,
                  expiresAt: Date.now() + LIVE_STREAM_CACHE_TTL_MS,
                });
                return outcome;
              }
              if (outcome.reason) lastReason = outcome.reason;
            }
          }
        }
      }

      const failOutcome: LiveStreamResolutionOutcome = {
        channels: [],
        reason:
          lastReason ||
          `${sanitizeSourceDisplayName(channel.playlistName, 'This broadcast source')} did not return a playable stream for "${channel.name}" right now.`,
      };
      resolvedLiveStreamCache.set(cacheKey, {
        outcome: failOutcome,
        expiresAt: Date.now() + 20 * 1000,
      });
      return failOutcome;
    })();

    inflightLiveStreamResolutions.set(cacheKey, workPromise);
    try {
      return await workPromise;
    } finally {
      inflightLiveStreamResolutions.delete(cacheKey);
    }
  },

  async resolveLiveChannelStreams(channel: LiveChannel): Promise<LiveChannel[]> {
    const outcome = await this.resolveLiveChannelStreamsDetailed(channel);
    return outcome.channels;
  },

  async loadChannelsFromBuiltInAndStremio(
    stremioAddons: StremioAddonConfig[]
  ): Promise<{ channels: LiveChannel[]; errors: Record<string, string> }> {
    const channels: LiveChannel[] = [];
    const seenUrls = new Set<string>();
    const seenMetaKeys = new Set<string>();
    const errors: Record<string, string> = {};

    const addonPriorityScore = (a: StremioAddonConfig): number => {
      if (isCricfyAddonConfig(a)) return 200;
      if (isPlayfyAddonConfig(a)) return 195;
      return 50;
    };

    const enabledLiveAddons = stremioAddons
      .filter((a) => a.enabled && isLiveTvStremioAddon(a) && a.manifestUrl)
      .sort((a, b) => addonPriorityScore(b) - addonPriorityScore(a));

    const perAddonChannels: LiveChannel[][] = new Array(enabledLiveAddons.length)
      .fill(null)
      .map(() => []);

    type RawCatalogMeta = {
      id?: string;
      type?: string;
      name?: string;
      poster?: string;
      background?: string;
      logo?: string;
      description?: string;
      genres?: string[];
      country?: string;
      behaviorHints?: {
        videoOriginalUrl?: string;
        notWebReady?: boolean;
        headers?: Record<string, string>;
        proxyHeaders?: { request?: Record<string, string> };
      };
      streamUrl?: string;
      url?: string;
      streams?: RawStremioStream[];
    };

    const curatedPromise = iptvOrgService
      .fetchRegionChannels(undefined, false)
      .catch(() => ({ channels: [] as LiveChannel[] }));

    await Promise.allSettled([
      curatedPromise,
      ...enabledLiveAddons.map(async (addon, addonIdx) => {
        try {
          const rawCleanLabel = addon.name.replace(/^[^\p{L}\p{N}]+/u, '').trim() || addon.name;
          const cleanAddonLabel = sanitizeSourceDisplayName(rawCleanLabel, 'Broadcast Source');
          const isCricfy = isCricfyAddonConfig(addon);
          const isPlayfy = isPlayfyAddonConfig(addon);
          const isGenreFanoutProvider = isCricfy || isPlayfy;
          const manifest = await fetchLiveAddonJson<StremioManifest>(addon.manifestUrl, 9000);
          if (!manifest) {
            errors[cleanAddonLabel] = `Could not reach ${cleanAddonLabel}.`;
            return;
          }
          const [rawBase, queryPart] = addon.manifestUrl.split('?');
          const cleanBase = rawBase.replace(/\/manifest\.json$/i, '').replace(/\/+$/, '');
          const qSuffix = queryPart ? `?${queryPart}` : '';

          const rawCatalogs = manifest.catalogs || [];
          const onlyTokenRequiredCatalog =
            rawCatalogs.length > 0 &&
            rawCatalogs.every((c) => /token-required/i.test(c.id || ''));
          if (onlyTokenRequiredCatalog) {
            errors[cleanAddonLabel] = `${cleanAddonLabel} requires token activation/configuration on its website.`;
            return;
          }

          const tvCatalogs = rawCatalogs.filter((c) =>
            ['tv', 'channel', 'channels', 'other', 'live', 'sports', 'sport', 'iptv'].includes(
              (c.type || '').toLowerCase()
            )
          );
          const candidateCatalogs = tvCatalogs.length > 0 ? tvCatalogs : rawCatalogs;
          const targetCatalogs = [...candidateCatalogs]
            .sort((a, b) => scoreCatalogPriority(b) - scoreCatalogPriority(a))
            .filter((c) => scoreCatalogPriority(c) > -40)
            .slice(0, 12);

          const addonChannels: LiveChannel[] = [];
          const catalogFailReasons: string[] = [];

          const ingestMetas = (
            metas: RawCatalogMeta[],
            catType: string,
            catName: string,
            sourceId: string,
            sourceName: string,
            cap: number,
            isGenreFanout = false
          ): LiveChannel[] => {
            const out: LiveChannel[] = [];
            for (const meta of metas.slice(0, cap)) {
              if (!meta.id || !meta.name) continue;
              if (/token-required/i.test(meta.id)) continue;

              const sanitized = sanitizeLiveChannelMeta({
                rawName: meta.name,
                rawGroup: meta.genres?.[0] || catName || 'Live TV',
                rawLogo: meta.logo || meta.poster,
                rawBackdrop: meta.background,
              });
              if (!sanitized) continue;

              const metaType = meta.type || catType;
              const metaKey = `${addon.id}:${metaType}:${meta.id}`;
              if (seenMetaKeys.has(metaKey)) continue;
              seenMetaKeys.add(metaKey);

              const inlineStreamObj = meta.streams?.find((s) => {
                const candidate = (s.url || '').trim();
                return (
                  /^https?:\/\//i.test(candidate) &&
                  !classifyNonPlayableAddonStream(s, candidate)
                );
              });
              const rawInlineUrl = (
                meta.behaviorHints?.videoOriginalUrl ||
                meta.streamUrl ||
                meta.url ||
                inlineStreamObj?.url ||
                ''
              ).trim();
              const { cleanUrl: parsedInlineClean, inlineHeaders } =
                parseInlinePipeHeaders(rawInlineUrl);
              const inlineUrl = resolveAddonAbsoluteUrl(parsedInlineClean, cleanBase);

              const groupName = isGenreFanout
                ? inferCricfyGenreCategory(sourceName, sanitized.name)
                : inferLiveCategoryGroup(sanitized.groupHint || catName || 'Live TV', sanitized.name);

              const cleanSourceLabel = sanitizeSourceDisplayName(sourceName, 'Live Broadcast');
              if (inlineUrl && /^https?:\/\//i.test(inlineUrl)) {
                if (seenUrls.has(inlineUrl)) continue;
                seenUrls.add(inlineUrl);
                const headers =
                  extractStremioStreamHeaders(inlineStreamObj, inlineHeaders) ||
                  extractStremioStreamHeaders({ behaviorHints: meta.behaviorHints });
                const drm = extractClearKeyDrmConfig(inlineStreamObj, cleanBase);
                const isDash = isDashStreamUrl(inlineUrl, inlineStreamObj);
                const needsRemux = detectNeedsStreamRemux(
                  inlineUrl,
                  inlineStreamObj,
                  meta.behaviorHints
                );
                out.push({
                  id: `stremio-${addon.id}-${meta.id}`,
                  name: sanitized.name,
                  group: groupName,
                  logo: sanitized.logo,
                  thumbnail: sanitized.thumbnail,
                  description: meta.description,
                  streamUrl: inlineUrl,
                  playlistId: sourceId,
                  playlistName: cleanSourceLabel,
                  isLive: true,
                  country: meta.country,
                  headers,
                  needsRemux,
                  streamFormat: isDash ? 'dash' : /\.mp4(\?|$)/i.test(inlineUrl) ? 'mp4' : undefined,
                  drm,
                });
              } else {
                out.push({
                  id: `stremio-${addon.id}-${meta.id}`,
                  name: sanitized.name,
                  group: groupName,
                  logo: sanitized.logo,
                  thumbnail: sanitized.thumbnail,
                  description: meta.description,
                  streamUrl: `stremio-lazy://${encodeURIComponent(addon.id)}/${encodeURIComponent(metaType)}/${encodeURIComponent(meta.id)}`,
                  playlistId: sourceId,
                  playlistName: cleanSourceLabel,
                  isLive: true,
                  country: meta.country,
                  stremioMeta: {
                    addonId: addon.id,
                    addonName: cleanSourceLabel,
                    addonBaseUrl: cleanBase,
                    querySuffix: qSuffix,
                    metaType,
                    metaId: meta.id,
                  },
                });
              }
            }
            return out;
          };

          for (const cat of targetCatalogs) {
            const catType = cat.type || 'tv';
            const genreExtra = Array.isArray(cat.extra)
              ? cat.extra.find(
                  (e) => e.name === 'genre' && Array.isArray(e.options) && e.options.length > 0
                )
              : undefined;

            // Fan-out across genre sub-providers (used by CricFy & PlayFy catalogs)
            if (genreExtra && genreExtra.options && (isGenreFanoutProvider || genreExtra.options.length > 1)) {
              const sortedGenres = [...genreExtra.options]
                .filter((g) => Boolean(g?.trim()) && !/\b(nsfw|xxx|adult|porn|18\+)\b/i.test(g))
                .sort((a, b) => scoreCricfyGenrePriority(b) - scoreCricfyGenrePriority(a));

              const GENRE_BATCH_SIZE = 14;
              const genreBuckets: LiveChannel[][] = new Array(sortedGenres.length)
                .fill(null)
                .map(() => []);

              for (let i = 0; i < sortedGenres.length; i += GENRE_BATCH_SIZE) {
                const batch = sortedGenres.slice(i, i + GENRE_BATCH_SIZE);
                await Promise.allSettled(
                  batch.map(async (genre, batchOffset) => {
                    const idx = i + batchOffset;
                    const genreUrl = `${cleanBase}/catalog/${encodeURIComponent(catType)}/${encodeURIComponent(cat.id)}/genre=${encodeURIComponent(genre)}.json${qSuffix}`;
                    const catData = await fetchLiveAddonJson<{ metas?: RawCatalogMeta[] }>(
                      genreUrl,
                      6500
                    );
                    const metas = catData?.metas || [];
                    if (metas.length === 0) return;

                    // Keep massive global genres sensibly capped for fast UI/search while keeping all sports/regional lists intact
                    const perGenreCap = metas.length > 1000 ? 450 : 400;
                    const parsed = ingestMetas(
                      metas,
                      catType,
                      genre,
                      `${addon.id}:${genre}`,
                      genre,
                      perGenreCap,
                      true
                    );
                    let finalParsed = parsed;
                    if (
                      finalParsed.length > 0 &&
                      (finalParsed.length <= 12 || /prime x/i.test(genre))
                    ) {
                      const checked = await Promise.all(
                        finalParsed.map(async (ch) => {
                          if (!ch.stremioMeta) return ch;
                          try {
                            const res = await liveTvAddonService.resolveLiveChannelStreamsDetailed(ch);
                            if (res.channels.length === 0) return null;
                            return res.channels.length === 1 ? res.channels[0] : ch;
                          } catch {
                            return ch;
                          }
                        })
                      );
                      finalParsed = checked.filter((c): c is LiveChannel => Boolean(c));
                    }
                    genreBuckets[idx] = finalParsed;
                  })
                );
              }

              for (const bucket of genreBuckets) {
                if (bucket.length > 0) {
                  addonChannels.push(...bucket);
                }
              }

              // Fallback to base catalog if genre endpoints yielded nothing
              if (addonChannels.length > 0) {
                continue;
              }
            }

            const catUrl = `${cleanBase}/catalog/${encodeURIComponent(catType)}/${encodeURIComponent(cat.id)}.json${qSuffix}`;
            const catData = await fetchLiveAddonJson<{ metas?: RawCatalogMeta[] }>(catUrl, 7500);
            const metaCap = targetCatalogs.length <= 2 ? 400 : 180;
            const catChannels = ingestMetas(
              catData?.metas || [],
              catType,
              cat.name || 'Live TV',
              addon.id,
              addon.name,
              metaCap,
              false
            );

            // Validate lazy non-CricFy/PlayFy catalogs independently so dead/token-gated catalogs drop cleanly
            const lazyInCat = catChannels.filter((c) => Boolean(c.stremioMeta));
            if (!isGenreFanoutProvider && lazyInCat.length > 0 && lazyInCat.length === catChannels.length) {
              const catSampleIndices = Array.from(
                new Set([0, Math.floor(lazyInCat.length / 2), lazyInCat.length - 1])
              );
              const catSamples = await Promise.all(
                catSampleIndices.map(async (idx) => {
                  const sampleCh = lazyInCat[idx];
                  const sampleMeta = sampleCh?.stremioMeta;
                  if (!sampleMeta) {
                    return { playable: true, stubReason: undefined as string | undefined };
                  }
                  const probeUrl = `${sampleMeta.addonBaseUrl}/stream/${encodeURIComponent(sampleMeta.metaType)}/${encodeURIComponent(sampleMeta.metaId)}.json${sampleMeta.querySuffix || ''}`;
                  const probeData = await fetchLiveAddonJson<{ streams?: RawStremioStream[] }>(
                    probeUrl,
                    4000
                  );
                  if (!probeData || !Array.isArray(probeData.streams)) {
                    return { playable: true, stubReason: undefined as string | undefined };
                  }
                  if (probeData.streams.length === 0) {
                    return {
                      playable: false,
                      stubReason: `${cleanAddonLabel} returned no playable streams right now.`,
                    };
                  }
                  const quickOutcome = normalizeResolvedStreams(
                    probeData.streams,
                    sampleCh,
                    sampleMeta.addonBaseUrl
                  );
                  return {
                    playable: quickOutcome.channels.length > 0,
                    stubReason: quickOutcome.reason,
                  };
                })
              );

              const playableCount = catSamples.filter((r) => r.playable).length;
              if (playableCount === 0) {
                const firstReason = catSamples.find((r) => r.stubReason)?.stubReason;
                if (firstReason) catalogFailReasons.push(firstReason);
                continue;
              }
            }

            addonChannels.push(...catChannels);
          }

          if (addonChannels.length === 0 && targetCatalogs.length > 0) {
            if (!isCricfy) {
              errors[cleanAddonLabel] =
                catalogFailReasons[0] || `${cleanAddonLabel} returned 0 playable channels.`;
            }
            return;
          }

          perAddonChannels[addonIdx] = addonChannels;
        } catch (err) {
          const rawCleanLabel = addon.name.replace(/^[^\p{L}\p{N}]+/u, '').trim() || addon.name;
          const cleanAddonLabel = sanitizeSourceDisplayName(rawCleanLabel, 'Broadcast Source');
          if (!isCricfyAddonConfig(addon)) {
            errors[cleanAddonLabel] =
              err instanceof Error ? err.message : `Failed to load ${cleanAddonLabel}`;
          }
        }
      }),
    ]);

    for (const batch of perAddonChannels) {
      if (batch.length > 0) {
        channels.push(...batch);
      }
    }

    const curatedOutcome = await curatedPromise;
    if (curatedOutcome.channels.length > 0) {
      for (const ch of curatedOutcome.channels) {
        channels.push(ch);
        if (ch.fallbackFeeds && ch.fallbackFeeds.length > 0) {
          for (let fIdx = 0; fIdx < ch.fallbackFeeds.length; fIdx++) {
            const fb = ch.fallbackFeeds[fIdx];
            if (!fb?.url || fb.url === ch.streamUrl) continue;
            channels.push({
              ...ch,
              id: `${ch.id}-fb${fIdx}`,
              streamUrl: fb.url,
              playlistName: fb.label || ch.playlistName,
              headers: fb.headers || ch.headers,
              fallbackFeeds: undefined,
            });
          }
        }
      }
    }

    return { channels, errors };
  },

  async addLiveSource(params: {
    name?: string;
    input: string;
    mode?: LiveInputMode;
  }): Promise<{
    kind: UnifiedLiveSourceKind;
    message: string;
    stremioAddons: StremioAddonConfig[];
  }> {
    const trimmedInput = params.input.trim();
    if (!trimmedInput) {
      throw new Error('Enter a Stremio Live TV manifest.json or stremio:// URL.');
    }

    const addon = await stremioAddonService.fetchManifest(trimmedInput, params.name?.trim());
    const { storageService } = await import('./storageService');
    const updated = storageService.addStremioAddon(addon);
    return {
      kind: 'stremio-live',
      message: `Added Live TV add-on "${addon.name}".`,
      stremioAddons: updated,
    };
  },

  async probeLiveSource(source: UnifiedLiveSource): Promise<LiveSourceProbeResult> {
    const start = Date.now();
    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), 6500);
    try {
      const target = source.url.startsWith('/')
        ? source.url
        : `/api/proxy?url=${encodeURIComponent(source.url)}`;
      const res = await fetch(target, { signal: controller.signal });
      const latencyMs = Date.now() - start;
      if (!res.ok) {
        return {
          sourceKey: source.key,
          status: 'offline',
          latencyMs,
          detail: `HTTP ${res.status}`,
          checkedAt: Date.now(),
        };
      }
      const text = await res.text();
      if (!text.trim().startsWith('{')) {
        return {
          sourceKey: source.key,
          status: 'degraded',
          latencyMs,
          detail: 'Unexpected manifest response',
          checkedAt: Date.now(),
        };
      }
      const manifest = JSON.parse(text) as StremioManifest;
      if (!manifest?.id || !manifest?.name) {
        return {
          sourceKey: source.key,
          status: 'degraded',
          latencyMs,
          detail: 'Incomplete manifest',
          checkedAt: Date.now(),
        };
      }
      const catalogCount = Array.isArray(manifest.catalogs) ? manifest.catalogs.length : 0;
      return {
        sourceKey: source.key,
        status: latencyMs >= 3000 ? 'degraded' : 'online',
        latencyMs,
        detail: `${catalogCount > 0 ? `${catalogCount} catalogs` : `v${manifest.version || '1.0.0'}`} · ${latencyMs}ms`,
        checkedAt: Date.now(),
      };
    } catch {
      return {
        sourceKey: source.key,
        status: 'offline',
        latencyMs: Date.now() - start,
        detail: 'Unreachable or timed out',
        checkedAt: Date.now(),
      };
    } finally {
      window.clearTimeout(timer);
    }
  },

  async probeAllLiveSources(
    sources: UnifiedLiveSource[],
    onProgress?: (result: LiveSourceProbeResult) => void
  ): Promise<Record<string, LiveSourceProbeResult>> {
    const out: Record<string, LiveSourceProbeResult> = {};
    const CONCURRENCY = 5;
    for (let i = 0; i < sources.length; i += CONCURRENCY) {
      const batch = sources.slice(i, i + CONCURRENCY);
      await Promise.all(
        batch.map(async (src) => {
          const result = await this.probeLiveSource(src);
          out[src.key] = result;
          onProgress?.(result);
        })
      );
    }
    return out;
  },
};
