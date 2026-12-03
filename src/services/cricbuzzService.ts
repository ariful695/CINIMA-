import {
  LiveChannel,
  SportCategory,
  SportsBroadcastChannel,
  SportsEvent,
  SportsEventStatus,
} from '../types/media';
import { probeChannelPlayableInBrowser } from './iptvParser';
import { liveTvAddonService } from './liveTvAddonService';
import { sanitizeSourceDisplayName } from '../utils/streamFilters';

interface CricbuzzInningsScore {
  runs?: number;
  wickets?: number;
  overs?: number;
  isDeclared?: boolean;
}

interface CricbuzzRawMatch {
  matchInfo?: {
    matchId?: number;
    seriesId?: number;
    seriesName?: string;
    matchDesc?: string;
    matchFormat?: string;
    startDate?: string;
    endDate?: string;
    state?: string;
    status?: string;
    team1?: {
      teamId?: number;
      teamName?: string;
      teamSName?: string;
    };
    team2?: {
      teamId?: number;
      teamName?: string;
      teamSName?: string;
    };
    venueInfo?: {
      ground?: string;
      city?: string;
      country?: string;
    };
  };
  matchScore?: {
    team1Score?: {
      inngs1?: CricbuzzInningsScore;
      inngs2?: CricbuzzInningsScore;
    };
    team2Score?: {
      inngs1?: CricbuzzInningsScore;
      inngs2?: CricbuzzInningsScore;
    };
  };
}

interface CricbuzzSeriesWrapper {
  seriesAdWrapper?: {
    seriesId?: number;
    seriesName?: string;
    matches?: CricbuzzRawMatch[];
  };
}

interface CricbuzzTypeMatch {
  matchType?: string;
  seriesMatches?: CricbuzzSeriesWrapper[];
}

interface CricbuzzResponse {
  typeMatches?: CricbuzzTypeMatch[];
}

const CUSTOM_SPORTS_CHANNELS_KEY = 'kinostream_custom_sports_channels';
const CRICBUZZ_API_KEY_OVERRIDE_KEY = 'kinostream_cricbuzz_api_key';
const CRICBUZZ_FIXTURES_CACHE_KEY = 'kinostream_cricbuzz_fixtures_v4';

const COUNTRY_ISO_MAP: Array<[RegExp, string]> = [
  [/\bindia\b/i, 'in'],
  [/\bpakistan\b/i, 'pk'],
  [/\baustralia\b/i, 'au'],
  [/\bengland\b/i, 'gb-eng'],
  [/\bnew zealand\b/i, 'nz'],
  [/\bsouth africa\b/i, 'za'],
  [/\bsri lanka\b/i, 'lk'],
  [/\bbangladesh\b/i, 'bd'],
  [/\bafghanistan\b/i, 'af'],
  [/\bzimbabwe\b/i, 'zw'],
  [/\bireland\b/i, 'ie'],
  [/\bscotland\b/i, 'gb-sct'],
  [/\bnetherlands\b/i, 'nl'],
  [/\bnepal\b/i, 'np'],
  [/\bunited arab emirates|\buae\b/i, 'ae'],
  [/\bunited states|\busa\b/i, 'us'],
  [/\bcanada\b/i, 'ca'],
  [/\boman\b/i, 'om'],
  [/\bnamibia\b/i, 'na'],
  [/\bpapua new guinea|\bpng\b/i, 'pg'],
  [/\bthailand\b/i, 'th'],
  [/\bkenya\b/i, 'ke'],
  [/\buganda\b/i, 'ug'],
  [/\bhong kong\b/i, 'hk'],
  [/\bmalaysia\b/i, 'my'],
  [/\bsingapore\b/i, 'sg'],
  [/\bitaly\b/i, 'it'],
  [/\bbermuda\b/i, 'bm'],
  [/\btanzania\b/i, 'tz'],
  [/\bnigeria\b/i, 'ng'],
  [/\brwanda\b/i, 'rw'],
  [/\bjersey\b/i, 'je'],
  [/\bbhutan\b/i, 'bt'],
  [/\bkuwait\b/i, 'kw'],
  [/\bqatar\b/i, 'qa'],
  [/\bsaudi\b/i, 'sa'],
  [/\bmaldives\b/i, 'mv'],
  [/\bjapan\b/i, 'jp'],
  [/\bindonesia\b/i, 'id'],
  [/\bchina\b/i, 'cn'],
  [/\bwest indies\b/i, 'bb'],
];

const TEAM_COLORS = [
  '#2563EB',
  '#0891B2',
  '#E11D48',
  '#7C3AED',
  '#059669',
  '#D97706',
  '#4F46E5',
];

function getTeamFlagUrl(teamName: string): string | undefined {
  for (const [pattern, iso] of COUNTRY_ISO_MAP) {
    if (pattern.test(teamName)) {
      return `https://flagcdn.com/w80/${iso}.png`;
    }
  }
  return undefined;
}

function getTeamColor(name: string): string {
  let hash = 0;
  for (let i = 0; i < name.length; i += 1) {
    hash = (hash * 31 + name.charCodeAt(i)) | 0;
  }
  return TEAM_COLORS[Math.abs(hash) % TEAM_COLORS.length];
}

function formatTeamScore(scoreObj?: {
  inngs1?: CricbuzzInningsScore;
  inngs2?: CricbuzzInningsScore;
}): string | undefined {
  if (!scoreObj) return undefined;
  const parts: string[] = [];
  for (const inngs of [scoreObj.inngs1, scoreObj.inngs2]) {
    if (!inngs || typeof inngs.runs !== 'number') continue;
    const wickets = typeof inngs.wickets === 'number' ? `/${inngs.wickets}` : '';
    const overs = typeof inngs.overs === 'number' ? ` (${inngs.overs})` : '';
    parts.push(`${inngs.runs}${wickets}${overs}`);
  }
  return parts.length > 0 ? parts.join(' & ') : undefined;
}

function getStoredApiKeyOverride(): string {
  try {
    return (localStorage.getItem(CRICBUZZ_API_KEY_OVERRIDE_KEY) || '').trim();
  } catch {
    return '';
  }
}

function getCricbuzzConfig() {
  const cfg = window.__KINO_API_CONFIG__?.cricbuzzApi;
  const overrideKey = getStoredApiKeyOverride();
  return {
    baseUrl: (cfg?.baseUrl || 'https://cricbuzz-cricket.p.rapidapi.com').replace(/\/+$/, ''),
    rapidApiHost: cfg?.rapidApiHost || 'cricbuzz-cricket.p.rapidapi.com',
    rapidApiKey: overrideKey || (cfg?.rapidApiKey || '').trim(),
    routes: {
      live: cfg?.routes?.live || '/matches/v1/live',
      upcoming: cfg?.routes?.upcoming || '/matches/v1/upcoming',
      recent: cfg?.routes?.recent || '/matches/v1/recent',
    },
  };
}

function detectQualityTag(name: string): SportsBroadcastChannel['quality'] {
  const lower = name.toLowerCase();
  if (lower.includes('4k') || lower.includes('2160')) return '4K';
  if (lower.includes('1080') || lower.includes('fhd')) return 'FHD';
  if (lower.includes('720') || /\bhd\b/.test(lower)) return 'HD';
  if (lower.includes('576') || lower.includes('480') || lower.includes('360')) return 'SD';
  return undefined;
}

function cleanChannelTitle(rawName: string): string {
  return cleanMatchChannelName(rawName)
    .replace(/\s*\((?:1080p|720p|576p|576i|480p|360p|240p)\)/gi, '')
    .replace(/\s*\[(?:Geo-blocked|Not 24\/7)\]/gi, '')
    .trim();
}

export function cleanMatchChannelName(rawName: string): string {
  let s = (rawName || '').trim();
  const lastQuoteComma = s.lastIndexOf('",');
  if (lastQuoteComma !== -1) {
    s = s.slice(lastQuoteComma + 2).trim();
  }
  const afterAttrComma = s.match(
    /^.*?(?:group-title|tvg-logo|tvg-id|tvg-name|tvg-country|tvg-language|radio|aspect-ratio)\s*=\s*"[^"]*"[^,]*,\s*(.+)$/i
  );
  if (afterAttrComma?.[1]?.trim()) {
    s = afterAttrComma[1].trim();
  }
  return s
    .replace(/^(?:\[DRM\]\s*|ENG\s*\|\s*|HIN\s*\|\s*|TAM\s*\|\s*|TEL\s*\|\s*|UK\s*\|\s*)+/gi, '')
    .replace(/^[☰═─•|\s\d_%]+(?=[A-Za-z])/u, '')
    .replace(/\s+/g, ' ')
    .trim();
}

export function isMatchLikeChannel(name: string): boolean {
  const clean = cleanMatchChannelName(name);
  return /\b(?:vs\.?|Vs\.?| v )\b/i.test(clean);
}

const UNKEYED_DRM_URL_PATTERN =
  /\/enc\/.*\/cenc[-_]?(?:sd|hd)?\.mpd|[/_.-]cenc[-_]?(?:sd|hd)?\.mpd(\b|\?|&|$)|\/dash(?:-sd)?\/enc\//i;

const PENALIZED_STREAM_PATTERN =
  /video\.twimg\.com\/amplify_video\/2068980653379764224|\/embed(?:\/|\?|$)|baila-lentoo|tivi-one|toffeelive\.com|103\.114\.11\.37|livetv\.hotstar\.com|alex4528\.site\/jtv\/|amagi\.tv/i;

const PENALIZED_PLAYLIST_NAMES = [
  'sky sports',
  'free sports',
  'voot bd',
  'toffee bd',
  'jiohotstar',
  'jio cinema',
  'jiotv+',
];

const RELIABLE_CDN_PATTERN =
  /aynaott\.com|ranapkbd\.site|jmp2\.uk|streamlock\.net|wurl\.com|d3qs3d2rkhfqrt\.cloudfront\.net|rabta\.stream|cloudfront\.net|fastly\.net|mux\.dev|akamaized\.net|sofast\.tv|nellaiiptv\.com|amml\.in|live\.msnetworks\.net|bl\.rutube\.ru|live\.kinescopecdn\.net|sonymtmnew-akamaized\.pages\.dev/i;

function isFootballChannelText(text: string): boolean {
  return /\b(football|soccer|futebol|laliga|la liga|serie a|bundesliga|ligue 1|premier league|uefa|champions ?league|europa|conference league|golazo|fifa\+?|tnt ?sport|fox ?sports|cbs ?sports|bahrain ?sports|t ?sports|tsports|sony ?ten ?[25]|sony ?sports ?ten ?[25]|espn|bein|dazn|eurosport|super ?sport|tapmad|pishow)\b/i.test(
    text
  );
}

function isCricketChannelText(text: string): boolean {
  return /\b(cricket|t ?sports|tsports|ptv ?sports|a ?sports|dd ?sports|willow|fancode|sonyliv|sony ?ten ?[135]|sony ?sports ?ten ?[135]|cricket gold|crichd|star ?sports|ten ?cricket|fox ?cricket|sky ?sports ?cricket|super ?sport ?cricket|tnt ?sport|tapmad|ipl|bbl|psl|t20|odi)\b/i.test(
    text
  );
}

function isPenalizedChannel(ch: {
  name?: string;
  playlistName?: string;
  streamUrl?: string;
  drm?: { clearKeys?: Record<string, string>; licenseUrl?: string };
}): boolean {
  const lowerUrl = (ch.streamUrl || '').toLowerCase();
  const lowerPlaylist = (ch.playlistName || '').toLowerCase();
  const lowerName = (ch.name || '').toLowerCase();
  const hasDrmKey = Boolean(
    (ch.drm?.clearKeys && Object.keys(ch.drm.clearKeys).length > 0) || ch.drm?.licenseUrl
  );
  if (lowerName.includes('[geo-blocked]') || lowerName.includes('🔒')) return true;
  if (PENALIZED_STREAM_PATTERN.test(lowerUrl)) return true;
  if (!hasDrmKey && UNKEYED_DRM_URL_PATTERN.test(lowerUrl)) return true;
  if (ch.drm && !hasDrmKey) return true;
  if (!isMatchLikeChannel(ch.name || '') && PENALIZED_PLAYLIST_NAMES.some((p) => lowerPlaylist.includes(p))) {
    return true;
  }
  return false;
}

function isSportsChannel(ch: LiveChannel): boolean {
  if (isMatchLikeChannel(ch.name)) return true;
  const text = `${ch.name} ${ch.group || ''} ${ch.playlistName || ''}`;
  if (
    /adult|porn|xxx|lottery|shopping|horoscope|fishing|boating|poker|cowboy|test my ride|absinthe|fuel tv|ring tv|billboard|nhra|pbr|rodeo|equestrian|hunting|outdoor channel/i.test(
      text
    )
  ) {
    return false;
  }
  return /cricket|willow|star ?sports|sony ?sports|sony ?ten|sonyliv|fancode|crichd|tapmad|ptv ?sports|a ?sports|t ?sports|tsports|dd ?sports|m ?sports|ten ?cricket|ten ?sports|fox ?cricket|fox ?sports|cbs ?sports|bahrain ?sports|sky ?sports|free ?sports|super ?sport|football|soccer|premier league|la ?liga|serie a|bundesliga|ligue 1|uefa|champions ?league|golazo|fifa\+?|eurosport|tnt ?sport|dazn|bein|espn|tsn|talk ?sport|cricket gold|sports?/i.test(
    text
  );
}

function scoreSportsCandidate(ch: LiveChannel): number {
  const lowerName = ch.name.toLowerCase();
  const lowerPlaylist = (ch.playlistName || '').toLowerCase();
  const lowerUrl = (ch.streamUrl || '').toLowerCase();
  let score = 0;

  if (!/^https?:\/\//i.test(lowerUrl) && !ch.stremioMeta) return -1000;
  if (isPenalizedChannel(ch)) {
    score -= 350;
  }

  if (isMatchLikeChannel(ch.name) && !isPenalizedChannel(ch)) score += 500;

  if (
    lowerPlaylist.includes('ayna') ||
    lowerPlaylist.includes('sony bd') ||
    lowerPlaylist.includes('pluto tv') ||
    lowerPlaylist.includes('waves ott') ||
    lowerPlaylist.includes('samsung tv')
  ) {
    score += 175;
  } else if (lowerPlaylist.includes('fancode')) {
    score += 150;
  } else if (lowerPlaylist.includes('sonyliv') || lowerPlaylist.includes('crichd')) {
    score += 145;
  } else if (lowerPlaylist.includes('prime live') || lowerPlaylist.includes('tapmad')) {
    score += 140;
  }

  if (
    /\b(t sports|tsports|sony ten [1235]|sony sports ten [1235]|ptv sports|a sports|dd sports|cricket gold|tnt sport|uefa|champions league|golazo|fifa\+?|fox sports|cbs sports|bahrain sports)\b/i.test(
      lowerName
    )
  ) {
    score += 140;
  } else if (/\b(willow|star sports|ten sports|fancode|sonyliv|cricket|football|premier|liga)\b/i.test(lowerName)) {
    score += 95;
  }

  if (RELIABLE_CDN_PATTERN.test(lowerUrl)) {
    score += 220;
  }
  if (lowerUrl.includes('.m3u8')) score += 40;
  else if (lowerUrl.includes('.mpd')) score += 10;
  return score;
}

export function getCustomSportsChannels(): SportsBroadcastChannel[] {
  try {
    const raw = localStorage.getItem(CUSTOM_SPORTS_CHANNELS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as SportsBroadcastChannel[];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function saveCustomSportsChannel(input: {
  name: string;
  streamUrl: string;
}): SportsBroadcastChannel {
  const existing = getCustomSportsChannels();
  const cleanUrl = input.streamUrl.trim();
  const cleanName = input.name.trim() || 'Custom Sports Stream';
  const entry: SportsBroadcastChannel = {
    id: `custom-sport-${Date.now()}`,
    name: cleanName,
    quality: detectQualityTag(cleanName) || 'HD',
    streamUrl: cleanUrl,
    playlistName: 'Saved Custom Stream',
    isVerifiedPlayable: true,
  };
  const next = [entry, ...existing.filter((c) => c.streamUrl !== cleanUrl)];
  localStorage.setItem(CUSTOM_SPORTS_CHANNELS_KEY, JSON.stringify(next));
  cachedSportsResult = null;
  return entry;
}

export function removeCustomSportsChannel(id: string): SportsBroadcastChannel[] {
  const next = getCustomSportsChannels().filter((c) => c.id !== id);
  localStorage.setItem(CUSTOM_SPORTS_CHANNELS_KEY, JSON.stringify(next));
  cachedSportsResult = null;
  return next;
}

export function getPendingSportsChannelSlots(
  _customSaved: SportsBroadcastChannel[]
): Array<{ id: string; name: string; quality?: '4K' | 'FHD' | 'HD' | 'SD'; country?: string }> {
  return [];
}

let cachedVerifiedSportsChannels: SportsBroadcastChannel[] | null = null;
let verifiedCacheTimestamp = 0;
const VERIFIED_CHANNELS_TTL_MS = 10 * 60_000;
const VERIFIED_CHANNELS_SESSION_KEY = 'kinostream_verified_sports_channels_v4';
const failedMatchChannelIds = new Set<string>();
const resolvedMatchFeedsByChannelId = new Map<string, LiveChannel[]>();

function readVerifiedSessionCache(): SportsBroadcastChannel[] | null {
  try {
    const raw = sessionStorage.getItem(VERIFIED_CHANNELS_SESSION_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as { timestamp?: number; channels?: SportsBroadcastChannel[] };
    if (
      parsed &&
      typeof parsed.timestamp === 'number' &&
      Date.now() - parsed.timestamp < VERIFIED_CHANNELS_TTL_MS &&
      Array.isArray(parsed.channels) &&
      parsed.channels.length > 0
    ) {
      return parsed.channels;
    }
  } catch {
    // Ignore storage read failure
  }
  return null;
}

function writeVerifiedSessionCache(channels: SportsBroadcastChannel[]): void {
  try {
    sessionStorage.setItem(
      VERIFIED_CHANNELS_SESSION_KEY,
      JSON.stringify({ timestamp: Date.now(), channels })
    );
  } catch {
    // Ignore storage write failure
  }
}

function toSportsBroadcastChannel(ch: LiveChannel, overrideName?: string): SportsBroadcastChannel {
  const displayName = overrideName || cleanChannelTitle(ch.name);
  return {
    id: ch.id,
    name: displayName,
    quality: detectQualityTag(ch.name) || 'HD',
    streamUrl: ch.streamUrl,
    logo: ch.logo,
    country: ch.country,
    playlistName: ch.playlistName,
    isVerifiedPlayable: !isPenalizedChannel(ch),
    headers: ch.headers,
    needsRemux: ch.needsRemux,
    streamFormat: ch.streamFormat,
    drm: ch.drm,
    stremioMeta: ch.stremioMeta,
  };
}

async function getVerifiedPlayableSportsChannels(
  appLiveChannels: LiveChannel[],
  forceRefresh = false
): Promise<SportsBroadcastChannel[]> {
  const customSaved = getCustomSportsChannels();

  if (!forceRefresh) {
    if (
      cachedVerifiedSportsChannels &&
      cachedVerifiedSportsChannels.length > 0 &&
      Date.now() - verifiedCacheTimestamp < VERIFIED_CHANNELS_TTL_MS
    ) {
      const customUrls = new Set(customSaved.map((c) => c.streamUrl));
      return [
        ...customSaved,
        ...cachedVerifiedSportsChannels.filter((c) => !customUrls.has(c.streamUrl)),
      ];
    }
    const sessionHit = readVerifiedSessionCache();
    if (sessionHit) {
      cachedVerifiedSportsChannels = sessionHit;
      verifiedCacheTimestamp = Date.now();
      const customUrls = new Set(customSaved.map((c) => c.streamUrl));
      return [...customSaved, ...sessionHit.filter((c) => !customUrls.has(c.streamUrl))];
    }
  }

  const seen = new Set<string>();
  const candidates: LiveChannel[] = [];

  const appSports = appLiveChannels.filter(
    (c) =>
      (/^https?:\/\//i.test(c.streamUrl || '') || Boolean(c.stremioMeta)) &&
      isSportsChannel(c)
  );

  for (const ch of appSports) {
    const dedupKey = ch.stremioMeta
      ? `${ch.stremioMeta.addonBaseUrl}:${ch.stremioMeta.metaType}:${ch.stremioMeta.metaId}`
      : ch.streamUrl;
    if (!dedupKey || seen.has(dedupKey)) continue;
    seen.add(dedupKey);
    candidates.push(ch);
  }

  candidates.sort((a, b) => scoreSportsCandidate(b) - scoreSportsCandidate(a));

  const rawMatchChannels = candidates.filter((c) => isMatchLikeChannel(c.name));
  const resolvedMatchChannels: LiveChannel[] = [];

  // Pre-resolve lazy match-specific channels (up to 8) to drop unplayable hardware-DRM / offline stubs early
  const lazyToProbe = rawMatchChannels
    .filter((c) => Boolean(c.stremioMeta) || c.streamUrl.startsWith('stremio-lazy://'))
    .slice(0, 8);
  const directMatchChannels = rawMatchChannels.filter(
    (c) => !c.stremioMeta && !c.streamUrl.startsWith('stremio-lazy://') && !isPenalizedChannel(c)
  );
  resolvedMatchChannels.push(...directMatchChannels);

  if (lazyToProbe.length > 0) {
    const settled = await Promise.allSettled(
      lazyToProbe.map(async (ch) => {
        const res = await liveTvAddonService.resolveLiveChannelStreamsDetailed(ch);
        return { ch, res };
      })
    );
    for (const entry of settled) {
      if (entry.status !== 'fulfilled') continue;
      const { ch, res } = entry.value;
      const validFeeds = res.channels.filter(
        (feed) =>
          Boolean(feed.streamUrl) &&
          !feed.streamUrl.startsWith('stremio-lazy://') &&
          !isPenalizedChannel(feed)
      );
      if (validFeeds.length > 0) {
        failedMatchChannelIds.delete(ch.id);
        resolvedMatchFeedsByChannelId.set(ch.id, validFeeds);
        resolvedMatchChannels.push(...validFeeds);
      } else {
        failedMatchChannelIds.add(ch.id);
        resolvedMatchFeedsByChannelId.delete(ch.id);
      }
    }
  }

  const generalPool = candidates.filter((c) => !isMatchLikeChannel(c.name) && !isPenalizedChannel(c));
  const healthyPool = generalPool.length > 0 ? generalPool : candidates.filter((c) => !isMatchLikeChannel(c.name));

  const footballGeneral = healthyPool
    .filter((c) => isFootballChannelText(`${c.name} ${c.group || ''} ${c.playlistName || ''}`))
    .slice(0, 35);
  const cricketGeneral = healthyPool
    .filter((c) => isCricketChannelText(`${c.name} ${c.group || ''} ${c.playlistName || ''}`))
    .slice(0, 35);
  const fallbackGeneral = healthyPool.slice(0, 24);

  const selectedGeneralMap = new Map<string, LiveChannel>();
  for (const ch of [...footballGeneral, ...cricketGeneral, ...fallbackGeneral]) {
    if (!selectedGeneralMap.has(ch.id)) {
      selectedGeneralMap.set(ch.id, ch);
    }
  }

  // Pre-resolve top Football and Cricket general channels in parallel so Watch starts instantaneously
  const topGeneralList = Array.from(selectedGeneralMap.values());
  const topToProbe = [
    ...footballGeneral.slice(0, 8),
    ...cricketGeneral.filter((c) => !footballGeneral.slice(0, 8).some((f) => f.id === c.id)).slice(0, 8),
  ].filter((c) => Boolean(c.stremioMeta) || c.streamUrl.startsWith('stremio-lazy://'));

  const resolvedGeneralById = new Map<string, LiveChannel>();
  const failedGeneralIds = new Set<string>();
  if (topToProbe.length > 0) {
    const settledGeneral = await Promise.allSettled(
      topToProbe.map(async (ch) => {
        const res = await liveTvAddonService.resolveLiveChannelStreamsDetailed(ch);
        return { ch, res };
      })
    );
    for (const entry of settledGeneral) {
      if (entry.status !== 'fulfilled') continue;
      const { ch, res } = entry.value;
      const validFeed = res.channels.find(
        (feed) =>
          Boolean(feed.streamUrl) &&
          !feed.streamUrl.startsWith('stremio-lazy://') &&
          !isPenalizedChannel(feed)
      );
      if (validFeed) {
        resolvedGeneralById.set(ch.id, {
          ...validFeed,
          id: ch.id,
          name: ch.name,
          playlistName: ch.playlistName,
          logo: validFeed.logo || ch.logo,
          stremioMeta: undefined,
        });
      } else if (res.channels.length === 0 && res.reason) {
        failedGeneralIds.add(ch.id);
      }
    }
  }

  const finalGeneralList = topGeneralList
    .filter((c) => !failedGeneralIds.has(c.id))
    .map((c) => resolvedGeneralById.get(c.id) || c);

  const selectedCandidates = [...resolvedMatchChannels, ...finalGeneralList];
  const verified: SportsBroadcastChannel[] = selectedCandidates.map((ch) =>
    toSportsBroadcastChannel(ch)
  );

  cachedVerifiedSportsChannels = verified;
  verifiedCacheTimestamp = Date.now();
  if (verified.length > 0) {
    writeVerifiedSessionCache(verified);
  }

  const customUrls = new Set(customSaved.map((c) => c.streamUrl));
  return [...customSaved, ...verified.filter((c) => !customUrls.has(c.streamUrl))];
}

const MAJOR_FOOTBALL_COMPETITION_REGEX =
  /\b(laliga|la liga|serie a|serie b|premier league|championship|fa cup|efl|champions league|europa|conference league|bundesliga|ligue 1|primeira liga|super lig|eredivisie|scottish|world cup|fifa|copa|international|friendly|mls|nwsl|wsl|afcon|nations league|afc|concacaf|conmebol|club world|saudi pro|liga mx|brasileir)\b/i;

const MINOR_FOOTBALL_EXCLUSION_REGEX =
  /\b(u-?1[456789]|youth|reserves|academy|amateur)\b/i;

const MINOR_CRICKET_EXCLUSION_REGEX =
  /\b(plunket shield|quaid[- ]e[- ]azam|syed mushtaq ali|ranji|vijay hazare|duleep|deodhar|county championship|sheffield shield|ford trophy|super smash)\b/i;

const MAJOR_CRICKET_COMPETITION_REGEX =
  /\b(international|tour of|world cup|champions trophy|asia cup|t20i|odi|test|ipl|bbl|wbbl|psl|cpl|ilt20|sa20|bpl|lpl|mlc|npl|hundred|big bash|ashes|tri-series|women|t20 league|super league|premier league)\b/i;

function scoreChannelReliability(ch: SportsBroadcastChannel): number {
  const url = (ch.streamUrl || '').toLowerCase();
  const name = ch.name.toLowerCase();
  const pName = (ch.playlistName || '').toLowerCase();
  let bonus = 0;
  if (isPenalizedChannel(ch)) bonus -= 900;
  if (RELIABLE_CDN_PATTERN.test(url)) bonus += 350;
  if (url.includes('.m3u8')) bonus += 120;
  if (
    pName.includes('ayna') ||
    pName.includes('sony bd') ||
    pName.includes('pluto tv') ||
    pName.includes('waves ott') ||
    pName.includes('samsung tv')
  ) {
    bonus += 200;
  }
  if (/\bhd\b|\bfhd\b|\b4k\b/.test(name)) bonus += 25;
  return bonus;
}

function pickChannelsForMatch(
  matchInfo: NonNullable<CricbuzzRawMatch['matchInfo']>,
  matchType: string,
  verifiedChannels: SportsBroadcastChannel[]
): SportsBroadcastChannel[] {
  if (verifiedChannels.length === 0) return [];

  const team1Name = (matchInfo.team1?.teamName || matchInfo.team1?.teamSName || '').toLowerCase().trim();
  const team2Name = (matchInfo.team2?.teamName || matchInfo.team2?.teamSName || '').toLowerCase().trim();
  const team1Short = (matchInfo.team1?.teamSName || '').toLowerCase().trim();
  const team2Short = (matchInfo.team2?.teamSName || '').toLowerCase().trim();
  const series = (matchInfo.seriesName || '').toLowerCase();
  const combinedMatchText = `${series} ${team1Name} ${team2Name} ${matchType}`;
  const isFootballMatch =
    matchType === 'Football' ||
    /football|soccer|laliga|la liga|serie a|bundesliga|ligue 1|premier league|primeira liga|super lig|champions league|fifa|uefa|celtic|barcelona|deportivo|mallorca|castell[oó]n|madrid|toulouse|rennes/i.test(
      combinedMatchText
    );
  const isSingleEntityMatch = Boolean(team1Name) && team1Name === team2Name;

  const NOISE_WORDS = new Set([
    'the', 'and', 'men', 'women', 'wmn', 'club', 'city', 'region', 'state', 'national', 'team',
    'fc', 'sc', 'cf', 'afc', 'ac', 'as', 'ss', 'us', 'real', 'united', 'athletic', 'atletico',
    'sporting', 'town', 'rovers', 'wanderers', 'albion', 'dynamo', 'spartak', 'olympic', 'sport',
    'sports', 'live', 'stream', 'hd', 'fhd', 'sd', '4k', 'tv',
  ]);

  const tokenize = (s: string) =>
    s
      .toLowerCase()
      .replace(/[^a-z0-9\s]/g, ' ')
      .split(/\s+/)
      .filter((w) => w.length > 2 && !NOISE_WORDS.has(w));

  const t1Tokens = tokenize(team1Name);
  const t2Tokens = tokenize(team2Name);

  const matchesWordToken = (text: string, tok: string) => {
    if (!tok || tok.length < 2) return false;
    const escaped = tok.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    return new RegExp(`(?:^|[^a-z0-9])${escaped}(?:$|[^a-z0-9])`, 'i').test(text);
  };

  const healthyChannels = verifiedChannels.filter((ch) => !isPenalizedChannel(ch));
  const candidatePool = healthyChannels.length > 0 ? healthyChannels : verifiedChannels;

  const exactScored = candidatePool.map((ch) => {
    const name = ch.name.toLowerCase();
    const pName = (ch.playlistName || '').toLowerCase();
    const artwork = (ch.logo || '').toLowerCase();
    const searchable = `${name} ${artwork}`;
    let rel = 0;

    // Only match channels that are actually match/event specific (or custom user streams) — never generic 24/7 channels
    if (!isMatchLikeChannel(ch.name) && pName !== 'saved custom stream') {
      return { ch, rel: 0 };
    }

    const matchesT1 =
      (t1Tokens.length > 0 && t1Tokens.some((tok) => matchesWordToken(searchable, tok))) ||
      (team1Short.length >= 2 && !NOISE_WORDS.has(team1Short) && matchesWordToken(searchable, team1Short));
    const matchesT2 =
      (t2Tokens.length > 0 && t2Tokens.some((tok) => matchesWordToken(searchable, tok))) ||
      (team2Short.length >= 2 && !NOISE_WORDS.has(team2Short) && matchesWordToken(searchable, team2Short));

    if (isSingleEntityMatch) {
      if (t1Tokens.length >= 2 && t1Tokens.every((tok) => matchesWordToken(searchable, tok))) {
        rel += 5000;
      }
    } else if (matchesT1 && matchesT2) {
      rel += 6000;
    }

    if (rel <= 0) {
      return { ch, rel: 0 };
    }

    const isChannelFootball = isFootballChannelText(`${name} ${pName}`);
    const isChannelCricket = isCricketChannelText(`${name} ${pName}`);

    if (isFootballMatch && isChannelCricket && !isChannelFootball) rel -= 7000;
    if (!isFootballMatch && isChannelFootball && !isChannelCricket) rel -= 7000;

    rel += scoreChannelReliability(ch);
    return { ch, rel };
  });

  exactScored.sort((a, b) => b.rel - a.rel);
  return exactScored
    .filter((item) => item.rel > 0)
    .slice(0, 6)
    .map((item) => item.ch);
}

const NON_SPORTS_PLAYLIST_REGEX =
  /\b(pluto tv|samsung tv|distro tv|movies|kids|news|musics|discovery|bigboss|entertainment|world tv)\b/i;

const SPORTS_PLAYLIST_OR_TITLE_REGEX =
  /\b(sport|sports|cricket|football|soccer|fancode|sonyliv|sony ?liv|crichd|tapmad|willow|sky sports|free sports|prime live|prime x|icc tv|jiohotstar|jio cinema|laliga|la liga|premier league|serie a|bundesliga|ligue 1|t20|odi|test match|ipl|bbl|wbbl|psl|ilt20|sa20|cpl|bpl|asia cup|world cup|trophy|shield)\b/i;

function isMatchEndedText(stateText?: string, statusSummary?: string): boolean {
  const combined = `${stateText || ''} ${statusSummary || ''}`.toLowerCase();
  if (!combined.trim()) return false;

  // Explicit active chase / in-progress wording should not be mistaken for ended unless final result is also present
  const explicitEnded =
    /\b(complete|completed|result|final|finished|ended|abandon|abandoned|no result|cancelled|canceled|full time|full-time|after extra time|match drawn|match tied|walkover|forfeit)\b/i.test(
      combined
    ) ||
    /\b(won by|beat\s+.+\s+by|defeated)\b/i.test(combined) ||
    /^(ft|aet)$/i.test((statusSummary || '').trim()) ||
    /^(ft|aet)$/i.test((stateText || '').trim());

  if (explicitEnded) return true;
  if (/\b(drawn|tied)\b/i.test(combined) && !/\bto win\b/i.test(combined)) {
    return true;
  }
  return false;
}

function parseDateHintFromTitle(text: string): number | null {
  const m = text.match(/\b(\d{1,2})\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\s+(20\d{2})\b/i);
  if (!m) return null;
  const parsed = Date.parse(`${m[1]} ${m[2]} ${m[3]} 12:00:00 GMT`);
  return Number.isFinite(parsed) ? parsed : null;
}

function reconcileEventStatus(
  ev: SportsEvent,
  referenceNowMs = Date.now(),
  cachedAtMs?: number
): SportsEvent {
  if (isMatchEndedText(ev.stateText, ev.statusSummary)) {
    return {
      ...ev,
      status: 'recent',
      stateText: ev.stateText && !/live/i.test(ev.stateText) ? ev.stateText : 'Ended',
    };
  }

  if (ev.status === 'live') {
    const multiDayDuration = Boolean(
      ev.endTimeMs && ev.startTimeMs && ev.endTimeMs - ev.startTimeMs > 24 * 60 * 60 * 1000
    );
    const isMultiDay =
      multiDayDuration ||
      /\b(test|shield|ranji|quaid|county|four[- ]day|4[- ]day|stumps|day\s*[1-5]|require\s+\d+\s+runs|trail\s+by|lead\s+by)\b/i.test(
        `${ev.formatLabel || ''} ${ev.leagueName} ${ev.matchDesc} ${ev.stateText} ${ev.statusSummary}`
      );
    if (ev.endTimeMs && referenceNowMs > ev.endTimeMs + 3 * 60 * 60 * 1000) {
      return { ...ev, status: 'recent', stateText: 'Ended' };
    }
    if (cachedAtMs && referenceNowMs - cachedAtMs > 5 * 60 * 60 * 1000) {
      return { ...ev, status: 'recent', stateText: 'Ended' };
    }
    if (!isMultiDay && ev.startTimeMs && referenceNowMs - ev.startTimeMs > 9 * 60 * 60 * 1000) {
      return { ...ev, status: 'recent', stateText: 'Ended' };
    }
  }

  return ev;
}

function buildTeamPairKeys(team1: string, team2: string): string[] {
  const normalize = (s: string) =>
    s
      .toLowerCase()
      .replace(/^(?:fancode|crichd|sonyliv|sony|tapmad|stream)\s*\d*\s*[:|-]\s*/i, '')
      .replace(/\b(?:fc|sc|cf|afc|club|men)\b/g, '')
      .replace(/[^a-z0-9]/g, '');

  const n1 = normalize(team1);
  const n2 = normalize(team2);
  const keys: string[] = [];
  if (n1 && n2) {
    keys.push([n1, n2].sort().join('-vs-'));
  }
  const raw1 = team1.toLowerCase().replace(/[^a-z0-9]/g, '');
  const raw2 = team2.toLowerCase().replace(/[^a-z0-9]/g, '');
  if (raw1 && raw2) {
    const rawKey = [raw1, raw2].sort().join('-vs-');
    if (!keys.includes(rawKey)) keys.push(rawKey);
  }
  return keys;
}

function getSportBucket(matchType?: string): string {
  if (
    matchType === 'Football' ||
    matchType === 'Combat' ||
    matchType === 'Motorsport' ||
    matchType === 'Basketball'
  ) {
    return matchType;
  }
  return 'Cricket';
}

function areSameMatchTeams(a: SportsEvent, b: SportsEvent): boolean {
  if (getSportBucket(a.matchType) !== getSportBucket(b.matchType)) {
    return false;
  }

  const extractQualifiers = (ev: SportsEvent) => {
    const teamText = `${ev.team1.name} ${ev.team2.name}`.toLowerCase();
    const fullText = `${teamText} ${ev.leagueName}`.toLowerCase();
    return {
      women: /\bwomen\b|\bwmn\b/.test(fullText),
      u19: /\bu-?19s?\b|\bunder[- ]?19s?\b/.test(fullText),
      aTeam: /\b[a-z]+\s+a\b/.test(teamText),
    };
  };

  const qa = extractQualifiers(a);
  const qb = extractQualifiers(b);
  if (qa.women !== qb.women || qa.u19 !== qb.u19 || qa.aTeam !== qb.aTeam) {
    return false;
  }

  const aKeys = new Set(buildTeamPairKeys(a.team1.name, a.team2.name));
  const bKeys = buildTeamPairKeys(b.team1.name, b.team2.name);
  if (bKeys.some((k) => aKeys.has(k))) return true;

  const TEAM_NOISE_TOKENS = new Set([
    'the', 'and', 'club', 'city', 'region', 'state', 'national', 'team',
    'fc', 'sc', 'cf', 'afc', 'ac', 'as', 'ss', 'us', 'real', 'united',
    'sporting', 'athletic', 'atletico', 'town', 'rovers', 'wanderers',
    'albion', 'dynamo', 'spartak', 'olympic', 'men', 'women', 'wmn',
  ]);

  const tokenize = (s: string) =>
    s
      .toLowerCase()
      .replace(/[^a-z0-9\s]/g, ' ')
      .split(/\s+/)
      .filter((w) => w.length >= 3 && !TEAM_NOISE_TOKENS.has(w));

  const matchOne = (x: string, y: string, xShort?: string, yShort?: string) => {
    const xLow = xShort?.toLowerCase().trim() || '';
    const yLow = yShort?.toLowerCase().trim() || '';
    if (
      xLow &&
      yLow &&
      xLow === yLow &&
      xLow.length >= 3 &&
      !TEAM_NOISE_TOKENS.has(xLow)
    ) {
      return true;
    }
    const xt = tokenize(x);
    const yt = tokenize(y);
    if (xt.length === 0 || yt.length === 0) return false;
    const ytSet = new Set(yt);
    const overlap = xt.filter((t) => ytSet.has(t));
    if (overlap.length === 0) return false;
    return overlap.length === Math.min(xt.length, yt.length);
  };

  return (
    (matchOne(a.team1.name, b.team1.name, a.team1.shortName, b.team1.shortName) &&
      matchOne(a.team2.name, b.team2.name, a.team2.shortName, b.team2.shortName)) ||
    (matchOne(a.team1.name, b.team2.name, a.team1.shortName, b.team2.shortName) &&
      matchOne(a.team2.name, b.team1.name, a.team2.shortName, b.team1.shortName))
  );
}

const cricfySessionStartMap = new Map<string, number>();

export function extractCricfyMatchEvents(liveChannels: LiveChannel[]): SportsEvent[] {
  const matchChannels: Array<{
    channel: LiveChannel;
    team1: string;
    team2: string;
    league: string;
    matchDesc: string;
    lang: string;
    sportCategory: SportCategory;
    isExplicitEnded: boolean;
  }> = [];

  for (const ch of liveChannels) {
    const playlistAndGroup = `${ch.playlistName || ''} ${ch.group || ''}`;
    const raw = ch.name || '';

    // Exclude non-sports entertainment/movie channels (e.g., "Chef vs Chef", "Seagal vs Lundgren" on Pluto TV)
    if (
      NON_SPORTS_PLAYLIST_REGEX.test(playlistAndGroup) &&
      !SPORTS_PLAYLIST_OR_TITLE_REGEX.test(`${playlistAndGroup} ${raw}`)
    ) {
      continue;
    }

    let s = raw.trim();
    const lastQuoteComma = s.lastIndexOf('",');
    if (lastQuoteComma !== -1) s = s.slice(lastQuoteComma + 2).trim();

    let lang = '';
    const langMatch = s.match(/^(ENG|HIN|TAM|TEL|BNG|SPA|POR|ITA|KAN|UK)\s*\|\s*/i);
    if (langMatch) {
      lang = langMatch[1].toUpperCase();
      s = s.slice(langMatch[0].length).trim();
    }

    const vsMatch = s.match(/(.*?)\s+(?:vs\.?|Vs\.?| v )\s+(.*)/i);
    let left = '';
    let right = '';
    if (vsMatch) {
      left = vsMatch[1].trim();
      right = vsMatch[2].trim();
    } else {
      // Fallback: check poster/thumbnail URL or description for encoded match pairs like "NZ_vs_IND"
      const metaHint = `${ch.thumbnail || ''} ${ch.logo || ''} ${ch.description || ''}`;
      const metaVs = metaHint.match(/(?:^|[^a-z0-9])([A-Za-z]{2,14})_vs_([A-Za-z]{2,14})(?:[^a-z0-9]|$)/i);
      if (!metaVs) continue;
      left = metaVs[1].trim();
      right = metaVs[2].trim();
    }
    let league = ch.playlistName || ch.group || 'Live Sports';
    let matchDesc = '';

    if (left.includes(' - ')) {
      const parts = left.split(' - ').map((p) => p.trim());
      if (parts.length >= 2) {
        league = parts[0];
        if (parts.length > 2) matchDesc = parts.slice(1, -1).join(' · ');
        left = parts[parts.length - 1];
      }
    }

    // Strip channel prefix like "FanCode 1: Sydney Sixers"
    left = left.replace(/^(?:fancode|crichd|sonyliv|sony|tapmad|stream)\s*\d*\s*[:|-]\s*/i, '').trim();

    if (right.includes(' - ')) {
      const parts = right.split(' - ').map((p) => p.trim());
      right = parts[0];
      const descParts = parts.slice(1);
      const leagueCandidate = descParts.find((p) =>
        /league|cup|trophy|championship|laliga|serie|premier|ligue/i.test(p)
      );
      if (leagueCandidate) league = leagueCandidate;
      matchDesc = descParts.filter((p) => p !== leagueCandidate).join(' · ');
    }

    left = left.replace(/^[\s☰═─•|*_~-]+/u, '').trim();
    right = right.replace(/[\s☰═─•|*_~-]+$/u, '').trim();
    if (!left || !right) continue;

    const hay = `${league} ${left} ${right} ${ch.group || ''} ${ch.playlistName || ''}`.toLowerCase();
    let sportCategory: SportCategory = 'League';
    if (
      /cricket|t20|odi|test match|ipl|bbl|wbbl|psl|cpl|ilt20|vipers|giants|shaheens|titans|sixers|scorchers|asia cup|sri lanka a|pakistan a|willow/i.test(
        hay
      )
    ) {
      if (/women/i.test(hay)) sportCategory = 'Women';
      else if (/international|asia cup|world cup/i.test(hay)) sportCategory = 'International';
      else sportCategory = 'League';
    } else if (
      /football|soccer|laliga|la liga|serie a|bundesliga|ligue 1|premier league|celtic|barcelona|deportivo|mallorca|castell[oó]n|madrid|toulouse|rennes/i.test(
        hay
      )
    ) {
      sportCategory = 'Football';
    }

    const titleDateMs = parseDateHintFromTitle(`${raw} ${ch.description || ''}`);
    const isMultiDay = /\b(test|day\s*\d+)\b/i.test(raw);
    const isPastNonTestDate =
      titleDateMs !== null && !isMultiDay && Date.now() - titleDateMs > 28 * 60 * 60 * 1000;
    const isExplicitEnded =
      isPastNonTestDate ||
      /\b(highlights?|replay|full match)\b/i.test(`${raw} ${ch.description || ''}`) ||
      isMatchEndedText(raw, ch.description);

    matchChannels.push({
      channel: ch,
      team1: left,
      team2: right,
      league,
      matchDesc,
      lang,
      sportCategory,
      isExplicitEnded,
    });
  }

  const matchMap = new Map<
    string,
    {
      team1: string;
      team2: string;
      league: string;
      matchDesc: string;
      sportCategory: SportCategory;
      isExplicitEnded: boolean;
      channels: SportsBroadcastChannel[];
    }
  >();

  for (const m of matchChannels) {
    const key = buildTeamPairKeys(m.team1, m.team2)[0] || `${m.team1}-vs-${m.team2}`.toLowerCase();

    if (!matchMap.has(key)) {
      matchMap.set(key, {
        team1: m.team1,
        team2: m.team2,
        league: m.league,
        matchDesc: m.matchDesc,
        sportCategory: m.sportCategory,
        isExplicitEnded: m.isExplicitEnded,
        channels: [],
      });
    }

    const group = matchMap.get(key)!;
    if (m.isExplicitEnded) group.isExplicitEnded = true;
    if (m.league && m.league !== 'Live Sports' && group.league === 'Live Sports') {
      group.league = m.league;
    }
    if (m.matchDesc && !group.matchDesc) {
      group.matchDesc = m.matchDesc;
    }

    const resolvedFeeds = resolvedMatchFeedsByChannelId.get(m.channel.id);
    if (failedMatchChannelIds.has(m.channel.id) && (!resolvedFeeds || resolvedFeeds.length === 0)) {
      continue;
    }

    const effectiveFeeds = resolvedFeeds && resolvedFeeds.length > 0 ? resolvedFeeds : [m.channel];
    for (const feed of effectiveFeeds) {
      if (isPenalizedChannel(feed)) continue;
      const pName = sanitizeSourceDisplayName(
        feed.playlistName || m.channel.playlistName,
        'Live Sports'
      );
      const langLabel = m.lang ? ` [${m.lang}]` : '';
      const feedLabel = `${pName}${langLabel}`;

      const broadcastFeed: SportsBroadcastChannel = {
        id: feed.id,
        name: `${feedLabel} · ${cleanMatchChannelName(feed.name || m.channel.name)}`,
        quality: detectQualityTag(feed.name || m.channel.name) || 'HD',
        streamUrl: feed.streamUrl,
        logo: feed.logo || m.channel.logo,
        country: feed.country || m.channel.country,
        playlistName: pName,
        isVerifiedPlayable: true,
        headers: feed.headers,
        needsRemux: feed.needsRemux,
        streamFormat: feed.streamFormat,
        drm: feed.drm,
        stremioMeta: feed.stremioMeta,
      };

      if (!group.channels.some((c) => c.streamUrl === broadcastFeed.streamUrl && c.id === broadcastFeed.id)) {
        group.channels.push(broadcastFeed);
      }
    }
  }

  for (const [key, grp] of Array.from(matchMap.entries())) {
    if (grp.channels.length === 0) {
      matchMap.delete(key);
    }
  }

  const events: SportsEvent[] = [];
  const now = Date.now();

  for (const [key, grp] of matchMap.entries()) {
    const hash = Math.abs(key.split('').reduce((acc, c) => (acc * 31 + c.charCodeAt(0)) | 0, 0));
    const eventId = `cricfy-match-${hash}`;
    if (!cricfySessionStartMap.has(eventId)) {
      cricfySessionStartMap.set(eventId, now - 35 * 60 * 1000);
    }
    const stableStartMs = cricfySessionStartMap.get(eventId)!;
    const providerList = Array.from(
      new Set(grp.channels.map((c) => sanitizeSourceDisplayName(c.playlistName, 'Live Sports')))
    );
    const summaryText = `Broadcasting on ${providerList.join(', ')} (${grp.channels.length} ${grp.channels.length === 1 ? 'feed' : 'feeds'})`;

    events.push({
      id: eventId,
      matchId: hash,
      matchType: grp.sportCategory,
      leagueName: grp.league,
      matchDesc: grp.matchDesc || (grp.isExplicitEnded ? 'Completed Stream' : 'Live Match Stream'),
      formatLabel: grp.sportCategory === 'Football' ? 'Football' : 'Live Cricket',
      status: grp.isExplicitEnded ? 'recent' : 'live',
      stateText: grp.isExplicitEnded ? 'Ended' : 'Live',
      statusSummary: summaryText,
      startTimeMs: stableStartMs,
      team1: {
        name: grp.team1,
        shortName: grp.team1.slice(0, 4).toUpperCase(),
        flagUrl: getTeamFlagUrl(grp.team1) || grp.channels[0]?.logo,
        accentColor: getTeamColor(grp.team1),
      },
      team2: {
        name: grp.team2,
        shortName: grp.team2.slice(0, 4).toUpperCase(),
        flagUrl: getTeamFlagUrl(grp.team2),
        accentColor: getTeamColor(grp.team2),
      },
      channels: grp.channels,
    });
  }

  return events;
}

function classifyMatchStatus(
  endpointType: SportsEventStatus,
  state?: string,
  startTimeMs?: number,
  endTimeMs?: number,
  statusSummary?: string,
  formatLabel?: string
): SportsEventStatus {
  if (isMatchEndedText(state, statusSummary)) {
    return 'recent';
  }
  const s = (state || '').toLowerCase();
  if (/\b(preview|upcoming|scheduled|not started|tbd)\b/i.test(s)) {
    return 'upcoming';
  }
  const now = Date.now();
  if (endTimeMs && now > endTimeMs + 3 * 60 * 60 * 1000) {
    return 'recent';
  }
  if (endpointType === 'live') {
    const isMultiDay = /\b(test|shield|ranji|quaid|county|first[- ]class|stumps|day\s*[1-5])\b/i.test(
      `${formatLabel || ''} ${state || ''} ${statusSummary || ''}`
    );
    if (!isMultiDay && startTimeMs && now - startTimeMs > 9 * 60 * 60 * 1000) {
      return 'recent';
    }
    return 'live';
  }
  if (endpointType === 'upcoming' && startTimeMs && startTimeMs > now) {
    return 'upcoming';
  }
  return endpointType;
}

function parseCricbuzzPayload(
  payload: CricbuzzResponse,
  endpointType: SportsEventStatus,
  verifiedChannels: SportsBroadcastChannel[]
): SportsEvent[] {
  const events: SportsEvent[] = [];
  const typeMatches = Array.isArray(payload?.typeMatches) ? payload.typeMatches : [];

  for (const tm of typeMatches) {
    const matchType = tm.matchType || 'International';
    const seriesMatches = Array.isArray(tm.seriesMatches) ? tm.seriesMatches : [];
    for (const sm of seriesMatches) {
      const wrapper = sm.seriesAdWrapper;
      if (!wrapper || !Array.isArray(wrapper.matches)) continue;
      for (const m of wrapper.matches) {
        const info = m.matchInfo;
        if (!info || !info.team1 || !info.team2) continue;

        const matchId = info.matchId || Math.floor(Math.random() * 1_000_000);
        const startTimeMs = Number(info.startDate) || Date.now();
        const endTimeMs = Number(info.endDate) || undefined;
        const status = classifyMatchStatus(
          endpointType,
          info.state,
          startTimeMs,
          endTimeMs,
          info.status,
          info.matchFormat
        );

        const team1Name = info.team1.teamName || info.team1.teamSName || 'Team 1';
        const team2Name = info.team2.teamName || info.team2.teamSName || 'Team 2';
        const team1Short = info.team1.teamSName || team1Name.slice(0, 4).toUpperCase();
        const team2Short = info.team2.teamSName || team2Name.slice(0, 4).toUpperCase();

        const seriesName = info.seriesName || wrapper.seriesName || matchType;
        const venueParts = [info.venueInfo?.ground, info.venueInfo?.city].filter(Boolean);

        events.push({
          id: `cricket-${matchId}`,
          matchId,
          matchType,
          leagueName: seriesName,
          matchDesc: info.matchDesc || info.matchFormat || 'Match',
          formatLabel: info.matchFormat,
          status,
          stateText:
            info.state ||
            (status === 'live' ? 'Live' : status === 'upcoming' ? 'Upcoming' : 'Ended'),
          statusSummary: info.status || info.state || '',
          startTimeMs,
          endTimeMs,
          venue: venueParts.length > 0 ? venueParts.join(', ') : undefined,
          team1: {
            id: info.team1.teamId,
            name: team1Name,
            shortName: team1Short,
            flagUrl: getTeamFlagUrl(team1Name),
            score: formatTeamScore(m.matchScore?.team1Score),
            accentColor: getTeamColor(team1Name),
          },
          team2: {
            id: info.team2.teamId,
            name: team2Name,
            shortName: team2Short,
            flagUrl: getTeamFlagUrl(team2Name),
            score: formatTeamScore(m.matchScore?.team2Score),
            accentColor: getTeamColor(team2Name),
          },
          channels: pickChannelsForMatch(info, matchType, verifiedChannels),
        });
      }
    }
  }

  return events;
}

interface EspnCompetitor {
  homeAway?: string;
  score?: string;
  team?: {
    id?: string;
    displayName?: string;
    shortDisplayName?: string;
    abbreviation?: string;
    logo?: string;
    color?: string;
  };
}

interface EspnEventRaw {
  id?: string;
  name?: string;
  date?: string;
  endDate?: string;
  season?: {
    slug?: string;
    year?: number;
  };
  league?: {
    name?: string;
    abbreviation?: string;
  };
  status?: {
    summary?: string;
    type?: {
      state?: 'in' | 'pre' | 'post' | string;
      completed?: boolean;
      description?: string;
      detail?: string;
      shortDetail?: string;
    };
  };
  competitions?: Array<{
    date?: string;
    endDate?: string;
    status?: {
      summary?: string;
      type?: {
        state?: string;
        completed?: boolean;
        description?: string;
        detail?: string;
        shortDetail?: string;
      };
    };
    venue?: {
      fullName?: string;
      address?: { city?: string; country?: string };
    };
    competitors?: EspnCompetitor[];
  }>;
}

function formatEspnSeasonSlug(slug?: string): string | null {
  if (!slug || typeof slug !== 'string') return null;
  const cleaned = slug.replace(/^20\d{2}(?:-\d{2})?-/, '').trim();
  if (!cleaned) return null;
  const UPPER_TOKENS = new Set(['uefa', 'fifa', 'mls', 'efl', 'fa', 'afc', 'caf', 'concacaf', 'conmebol', 'wsl', 'nwsl', 'nwfl']);
  const words = cleaned.split(/[-_]+/).filter(Boolean);
  if (words.length === 0) return null;
  return words
    .map((w) => {
      const lower = w.toLowerCase();
      if (lower === 'laliga') return 'LaLiga';
      if (lower === 'womens') return "Women's";
      if (lower === 'mens') return "Men's";
      if (UPPER_TOKENS.has(lower)) return lower.toUpperCase();
      return lower.charAt(0).toUpperCase() + lower.slice(1);
    })
    .join(' ');
}

function formatYyyymmdd(d: Date): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}${m}${day}`;
}

function inferCricketCategoryFromLeague(leagueName: string, eventName: string): SportCategory {
  const hay = `${leagueName} ${eventName}`.toLowerCase();
  if (/\bwomen\b/i.test(hay)) return 'Women';
  if (/\b(tour of|world cup|t20i|odi|test|asia cup|champions trophy|icc)\b/i.test(hay)) {
    return 'International';
  }
  if (/\b(shield|trophy|ranji|quaid|county|list a)\b/i.test(hay)) {
    return 'Domestic';
  }
  return 'League';
}

function parseEspnEvents(
  rawEvents: EspnEventRaw[],
  leagueNameFallback: string,
  isSoccer: boolean,
  verifiedChannels: SportsBroadcastChannel[]
): SportsEvent[] {
  const out: SportsEvent[] = [];

  for (const ev of rawEvents) {
    const comp = ev.competitions?.[0];
    const competitors = comp?.competitors || [];
    if (competitors.length < 2) continue;

    const c1 = competitors[0];
    const c2 = competitors[1];
    const team1Name = c1.team?.displayName || c1.team?.shortDisplayName || 'Team 1';
    const team2Name = c2.team?.displayName || c2.team?.shortDisplayName || 'Team 2';
    const team1Short = c1.team?.abbreviation || team1Name.slice(0, 4).toUpperCase();
    const team2Short = c2.team?.abbreviation || team2Name.slice(0, 4).toUpperCase();
    const resolvedLeagueName =
      ev.league?.name || formatEspnSeasonSlug(ev.season?.slug) || leagueNameFallback;

    const statusType = ev.status?.type || comp?.status?.type;
    const rawState = (statusType?.state || '').toLowerCase();
    const desc = statusType?.description || statusType?.shortDetail || '';
    const summary =
      ev.status?.summary || comp?.status?.summary || statusType?.detail || statusType?.shortDetail || desc;

    let status: SportsEventStatus = 'upcoming';
    if (statusType?.completed || rawState === 'post' || isMatchEndedText(desc, summary)) {
      status = 'recent';
    } else if (rawState === 'in') {
      status = 'live';
    } else if (rawState === 'pre') {
      status = 'upcoming';
    }

    const startTimeMs = Date.parse(ev.date || comp?.date || '') || Date.now();
    const parsedEndMs = Date.parse(ev.endDate || comp?.endDate || '');
    const endTimeMs = Number.isFinite(parsedEndMs) ? parsedEndMs : undefined;
    const matchType: SportCategory = isSoccer
      ? 'Football'
      : inferCricketCategoryFromLeague(resolvedLeagueName, ev.name || '');

    // Soccer scores of "0" before kickoff shouldn't clutter upcoming cards
    const s1 = c1.score && !(status === 'upcoming' && c1.score === '0') ? c1.score : undefined;
    const s2 = c2.score && !(status === 'upcoming' && c2.score === '0') ? c2.score : undefined;

    const venueParts = [comp?.venue?.fullName, comp?.venue?.address?.city].filter(Boolean);
    const numericId = Number(ev.id) || Math.abs((ev.id || `${team1Name}-${team2Name}`).split('').reduce((a, c) => (a * 31 + c.charCodeAt(0)) | 0, 0));

    const matchedChannels = pickChannelsForMatch(
      {
        seriesName: resolvedLeagueName,
        venueInfo: { country: comp?.venue?.address?.country },
        team1: { teamName: team1Name, teamSName: team1Short },
        team2: { teamName: team2Name, teamSName: team2Short },
      },
      matchType,
      verifiedChannels
    );

    const reconciled = reconcileEventStatus({
      id: `espn-${isSoccer ? 'soccer' : 'cricket'}-${ev.id || numericId}`,
      matchId: numericId,
      matchType,
      leagueName: resolvedLeagueName,
      matchDesc: status === 'recent' ? 'Final' : status === 'upcoming' ? 'Scheduled' : desc || 'Live',
      formatLabel: isSoccer ? resolvedLeagueName : leagueNameFallback,
      status,
      stateText:
        status === 'recent'
          ? 'Ended'
          : status === 'upcoming'
          ? 'Upcoming'
          : desc || 'Live',
      statusSummary: summary,
      startTimeMs,
      endTimeMs,
      venue: venueParts.length > 0 ? venueParts.join(', ') : undefined,
      team1: {
        name: team1Name,
        shortName: team1Short,
        flagUrl: c1.team?.logo || getTeamFlagUrl(team1Name),
        score: s1,
        accentColor: c1.team?.color ? `#${c1.team.color.replace('#', '')}` : getTeamColor(team1Name),
      },
      team2: {
        name: team2Name,
        shortName: team2Short,
        flagUrl: c2.team?.logo || getTeamFlagUrl(team2Name),
        score: s2,
        accentColor: c2.team?.color ? `#${c2.team.color.replace('#', '')}` : getTeamColor(team2Name),
      },
      channels: matchedChannels,
    });

    out.push(reconciled);
  }

  return out;
}

let cachedEspnResult: { timestamp: number; verifiedCount: number; events: SportsEvent[] } | null = null;
const ESPN_CACHE_TTL_MS = 60_000;

async function fetchEspnScoreboards(
  verifiedChannels: SportsBroadcastChannel[],
  forceRefresh = false
): Promise<SportsEvent[]> {
  if (
    !forceRefresh &&
    cachedEspnResult &&
    cachedEspnResult.verifiedCount === verifiedChannels.length &&
    Date.now() - cachedEspnResult.timestamp < ESPN_CACHE_TTL_MS
  ) {
    return cachedEspnResult.events;
  }

  const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
  const twoDaysAgo = new Date(Date.now() - 48 * 60 * 60 * 1000);
  const yesterdayStr = formatYyyymmdd(yesterday);
  const twoDaysAgoStr = formatYyyymmdd(twoDaysAgo);

  const fetchJsonWithTimeout = async <T,>(url: string, timeoutMs = 5500): Promise<T | null> => {
    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), timeoutMs);
    try {
      const res = await fetch(url, { signal: controller.signal });
      if (!res.ok) return null;
      return (await res.json()) as T;
    } catch {
      return null;
    } finally {
      window.clearTimeout(timer);
    }
  };

  type CricketScorepanelResp = {
    scores?: Array<{
      leagues?: Array<{ name?: string; abbreviation?: string }>;
      events?: EspnEventRaw[];
    }>;
  };
  type SoccerScoreboardResp = {
    leagues?: Array<{ name?: string; abbreviation?: string }>;
    events?: EspnEventRaw[];
  };

  const [cricketToday, cricketYesterday, cricketTwoDaysAgo, soccerToday, soccerYesterday] =
    await Promise.all([
      fetchJsonWithTimeout<CricketScorepanelResp>(
        'https://site.web.api.espn.com/apis/site/v2/sports/cricket/scorepanel'
      ),
      fetchJsonWithTimeout<CricketScorepanelResp>(
        `https://site.web.api.espn.com/apis/site/v2/sports/cricket/scorepanel?dates=${yesterdayStr}`
      ),
      fetchJsonWithTimeout<CricketScorepanelResp>(
        `https://site.web.api.espn.com/apis/site/v2/sports/cricket/scorepanel?dates=${twoDaysAgoStr}`
      ),
      fetchJsonWithTimeout<SoccerScoreboardResp>(
        'https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard'
      ),
      fetchJsonWithTimeout<SoccerScoreboardResp>(
        `https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard?dates=${yesterdayStr}`
      ),
    ]);

  const dedup = new Map<string, SportsEvent>();

  const ingestCricket = (resp: CricketScorepanelResp | null) => {
    for (const block of resp?.scores || []) {
      const lName = block.leagues?.[0]?.name || block.leagues?.[0]?.abbreviation || 'Cricket';
      const parsed = parseEspnEvents(block.events || [], lName, false, verifiedChannels);
      for (const ev of parsed) {
        if (!dedup.has(ev.id)) {
          dedup.set(ev.id, ev);
        }
      }
    }
  };

  // Ingest today first so current match state always takes precedence over older snapshots
  ingestCricket(cricketToday);
  ingestCricket(cricketYesterday);
  ingestCricket(cricketTwoDaysAgo);

  const ingestSoccer = (resp: SoccerScoreboardResp | null, maxRecent: number) => {
    if (!resp?.events || resp.events.length === 0) return;
    const soccerLeague = resp.leagues?.[0]?.name || 'Football';
    const parsedSoccer = parseEspnEvents(resp.events, soccerLeague, true, verifiedChannels);
    const liveSoccer = parsedSoccer.filter((e) => e.status === 'live');
    const upcomingSoccer = parsedSoccer
      .filter((e) => e.status === 'upcoming')
      .sort((a, b) => a.startTimeMs - b.startTimeMs);
    const recentSoccer = parsedSoccer.filter((e) => e.status === 'recent').slice(0, maxRecent);
    const prioritizedSoccer = [...liveSoccer, ...upcomingSoccer, ...recentSoccer].slice(0, 26);

    for (const ev of prioritizedSoccer) {
      if (!dedup.has(ev.id)) {
        dedup.set(ev.id, ev);
      }
    }
  };

  ingestSoccer(soccerToday, 8);
  ingestSoccer(soccerYesterday, 6);

  const events = Array.from(dedup.values());
  if (events.length > 0) {
    cachedEspnResult = {
      timestamp: Date.now(),
      verifiedCount: verifiedChannels.length,
      events,
    };
  }
  return events;
}

function saveCachedFixtures(events: SportsEvent[]): void {
  if (events.length === 0) return;
  try {
    localStorage.setItem(
      CRICBUZZ_FIXTURES_CACHE_KEY,
      JSON.stringify({ savedAt: Date.now(), events: events.slice(0, 24) })
    );
  } catch {
    // Ignore storage write failure
  }
}

function getCachedOrPublicFixtures(
  verifiedChannels: SportsBroadcastChannel[]
): { events: SportsEvent[]; fromCache: boolean } {
  try {
    const raw = localStorage.getItem(CRICBUZZ_FIXTURES_CACHE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as { savedAt?: number; events?: SportsEvent[] };
      if (parsed && Array.isArray(parsed.events) && parsed.events.length > 0) {
        const now = Date.now();
        const refreshed = parsed.events.map((ev) =>
          reconcileEventStatus(
            {
              ...ev,
              channels:
                verifiedChannels.length > 0
                  ? pickChannelsForMatch(
                      {
                        seriesName: ev.leagueName,
                        venueInfo: { country: ev.venue },
                        team1: { teamName: ev.team1.name },
                        team2: { teamName: ev.team2.name },
                      },
                      ev.matchType,
                      verifiedChannels
                    )
                  : ev.channels,
            },
            now,
            parsed.savedAt
          )
        );
        return { events: refreshed, fromCache: true };
      }
    }
  } catch {
    // Fall through to public fixture schedule
  }

  const now = Date.now();
  const publicFixtures: Array<{
    id: string;
    matchType: string;
    leagueName: string;
    matchDesc: string;
    formatLabel: string;
    status: SportsEventStatus;
    stateText: string;
    statusSummary: string;
    startTimeMs: number;
    venue: string;
    team1Name: string;
    team1Short: string;
    team2Name: string;
    team2Short: string;
  }> = [
    {
      id: 'public-fixture-ind-aus',
      matchType: 'International',
      leagueName: 'ICC International Schedule',
      matchDesc: 'T20 International Showcase',
      formatLabel: 'T20I',
      status: 'upcoming',
      stateText: 'Public Schedule',
      statusSummary: 'Fixture metadata preview — add RapidAPI key for live scores',
      startTimeMs: now + 3 * 60 * 60 * 1000,
      venue: 'Wankhede Stadium, India',
      team1Name: 'India',
      team1Short: 'IND',
      team2Name: 'Australia',
      team2Short: 'AUS',
    },
    {
      id: 'public-fixture-eng-sa',
      matchType: 'International',
      leagueName: 'ICC ODI Series',
      matchDesc: 'ODI International',
      formatLabel: 'ODI',
      status: 'upcoming',
      stateText: 'Public Schedule',
      statusSummary: 'Fixture metadata preview — verified sports broadcasts attached',
      startTimeMs: now + 18 * 60 * 60 * 1000,
      venue: "Lord's, England",
      team1Name: 'England',
      team1Short: 'ENG',
      team2Name: 'South Africa',
      team2Short: 'RSA',
    },
    {
      id: 'public-fixture-pak-ban',
      matchType: 'International',
      leagueName: 'Asian Cricket Trophy',
      matchDesc: 'T20 International',
      formatLabel: 'T20I',
      status: 'upcoming',
      stateText: 'Public Schedule',
      statusSummary: 'Public broadcast channels available below',
      startTimeMs: now + 26 * 60 * 60 * 1000,
      venue: 'Gaddafi Stadium, Pakistan',
      team1Name: 'Pakistan',
      team1Short: 'PAK',
      team2Name: 'Bangladesh',
      team2Short: 'BAN',
    },
  ];

  const events: SportsEvent[] = publicFixtures.map((f) => ({
    id: f.id,
    matchType: f.matchType,
    leagueName: f.leagueName,
    matchDesc: f.matchDesc,
    formatLabel: f.formatLabel,
    status: f.status,
    stateText: f.stateText,
    statusSummary: f.statusSummary,
    startTimeMs: f.startTimeMs,
    venue: f.venue,
    team1: {
      name: f.team1Name,
      shortName: f.team1Short,
      flagUrl: getTeamFlagUrl(f.team1Name),
      accentColor: getTeamColor(f.team1Name),
    },
    team2: {
      name: f.team2Name,
      shortName: f.team2Short,
      flagUrl: getTeamFlagUrl(f.team2Name),
      accentColor: getTeamColor(f.team2Name),
    },
    channels: pickChannelsForMatch(
      {
        seriesName: f.leagueName,
        venueInfo: { country: f.venue },
        team1: { teamName: f.team1Name },
        team2: { teamName: f.team2Name },
      },
      f.matchType,
      verifiedChannels
    ),
  }));

  return { events, fromCache: false };
}

interface PlayFyApiEventServer {
  name?: string;
  title?: string;
  url?: string;
  quality?: string;
  defaultLanguage?: string;
  headers?: Record<string, string>;
  drm?: {
    type?: string;
    clearKeys?: Record<string, string>;
    licenseUrl?: string;
  };
}

interface PlayFyApiEvent {
  id: string;
  title?: string;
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
  hasActiveStreams?: boolean;
  isPlaceholderOnly?: boolean;
  streamCount?: number;
  serverTitles?: string[];
  servers?: PlayFyApiEventServer[];
}

function parsePlayFyDateUtc(raw?: string): number | undefined {
  if (!raw || typeof raw !== 'string') return undefined;
  const normalized = raw.trim().replace(/\//g, '-');
  const parsed = Date.parse(normalized);
  return Number.isFinite(parsed) ? parsed : undefined;
}

function mapPlayFyCategory(cat?: string, title?: string): SportCategory {
  const hay = `${cat || ''} ${title || ''}`.toLowerCase();
  if (/\b(boxing|ufc|mma|wwe|aew|wrestl|fight|combat)\b/i.test(hay)) return 'Combat';
  if (/\b(motorsport|formula|f1|motogp|nascar|racing|indy)\b/i.test(hay)) return 'Motorsport';
  if (/\b(basketball|nba|wnba|euroleague)\b/i.test(hay)) return 'Basketball';
  if (
    /\b(football|soccer|laliga|la liga|premier league|ucl|champions league|serie a|bundesliga|ligue 1)\b/i.test(
      hay
    )
  ) {
    return 'Football';
  }
  if (/\bwomen\b/i.test(hay)) return 'Women';
  if (/\b(international|world cup|t20i|odi|test|asia cup|icc|tour)\b/i.test(hay)) {
    return 'International';
  }
  return 'League';
}

let cachedPlayFyEvents: { timestamp: number; events: SportsEvent[] } | null = null;
const PLAYFY_EVENTS_CACHE_TTL_MS = 90_000;

async function fetchPlayFyLiveEvents(forceRefresh = false): Promise<SportsEvent[]> {
  if (
    !forceRefresh &&
    cachedPlayFyEvents &&
    Date.now() - cachedPlayFyEvents.timestamp < PLAYFY_EVENTS_CACHE_TTL_MS
  ) {
    return cachedPlayFyEvents.events;
  }

  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), 11000);
  try {
    const res = await fetch('/api/playfy/events', { signal: controller.signal });
    if (!res.ok) return cachedPlayFyEvents?.events || [];
    const payload = (await res.json()) as { ok?: boolean; events?: PlayFyApiEvent[] };
    const rawList = Array.isArray(payload?.events) ? payload.events : [];
    const now = Date.now();

    const mapped: SportsEvent[] = [];
    for (const item of rawList) {
      if (!item || !item.id || String(item.publish || '1') !== '1') continue;
      // Hide events that only return placeholder countdown clips or zero reachable streams
      if (item.hasActiveStreams === false || item.isPlaceholderOnly === true) continue;

      const rawTitle = (item.title || item.eventInfo?.eventName || 'Live Event').trim();
      let team1Name = (item.eventInfo?.teamA || '').trim();
      let team2Name = (item.eventInfo?.teamB || '').trim();

      if (!team1Name || !team2Name) {
        const vsMatch = rawTitle.match(/(.*?)\s+(?:vs\.?|Vs\.?| v )\s+(.*)/i);
        if (vsMatch) {
          team1Name = team1Name || vsMatch[1].trim();
          team2Name = team2Name || vsMatch[2].trim();
        } else {
          team1Name = team1Name || rawTitle;
          team2Name = team2Name || rawTitle;
        }
      }

      const startTimeMs = parsePlayFyDateUtc(item.eventInfo?.startTime) || now - 15 * 60 * 1000;
      const endTimeMs = parsePlayFyDateUtc(item.eventInfo?.endTime);

      let status: SportsEventStatus = 'live';
      let stateText = 'Live';
      if (endTimeMs && now > endTimeMs + 30 * 60 * 1000) {
        status = 'recent';
        stateText = 'Ended';
      } else if (startTimeMs > now + 5 * 60 * 1000) {
        status = 'upcoming';
        stateText = 'Upcoming';
      }

      const cleanImg = (u?: string): string | undefined => {
        if (typeof u !== 'string') return undefined;
        const t = u.trim();
        if (!t || /^(null|undefined|none|n\/a)$/i.test(t)) return undefined;
        return /^https?:\/\//i.test(t) ? t : undefined;
      };

      const categoryLabel = (item.cat || item.category || '').trim();
      const eventImg = cleanImg(item.image);
      const eventBanner = cleanImg(item.eventInfo?.eventBanner) || eventImg;
      const flagA = cleanImg(item.eventInfo?.teamAFlag) || getTeamFlagUrl(team1Name) || eventImg || eventBanner;
      const flagB = cleanImg(item.eventInfo?.teamBFlag) || getTeamFlagUrl(team2Name) || eventImg || eventBanner;
      const sportCategory = mapPlayFyCategory(
        categoryLabel,
        `${item.eventInfo?.eventName || ''} ${rawTitle}`
      );
      const leagueName = (item.eventInfo?.eventName || categoryLabel || 'Live Sports').trim();
      const numericId = Math.abs(
        String(item.id)
          .split('')
          .reduce((acc, ch) => (acc * 31 + ch.charCodeAt(0)) | 0, 0)
      );

      const resolvedChannels: SportsBroadcastChannel[] = Array.isArray(item.servers)
        ? item.servers
            .filter((srv) => Boolean(srv?.url && /^https?:\/\//i.test(srv.url)))
            .map((srv, sIdx) => {
              const sUrl = srv.url!.trim();
              const isDash = /\.mpd(\b|\?|$)/i.test(sUrl);
              const labelName = (srv.name || srv.title || `Stream ${sIdx + 1}`).trim();
              return {
                id: `playfy-event-${item.id}-srv-${sIdx}`,
                name: labelName,
                quality:
                  detectQualityTag(`${labelName} ${srv.quality || ''}`) ||
                  (/sd|low/i.test(labelName) ? 'SD' : 'FHD'),
                streamUrl: sUrl,
                logo: eventBanner || flagA,
                playlistName: srv.defaultLanguage
                  ? `Live Sports · ${srv.defaultLanguage}`
                  : 'Live Sports',
                isVerifiedPlayable: true,
                headers: srv.headers,
                streamFormat: isDash ? 'dash' : /\.mp4(\b|\?|$)/i.test(sUrl) ? 'mp4' : undefined,
                drm: srv.drm,
              };
            })
        : [];

      const eventChannels: SportsBroadcastChannel[] =
        resolvedChannels.length > 0
          ? resolvedChannels
          : [
              {
                id: `playfy-event-ch-${item.id}`,
                name: rawTitle,
                quality: 'HD',
                streamUrl: `stremio-lazy://builtin-playfy-tv/tv/${encodeURIComponent(`event:${item.id}`)}`,
                logo: eventBanner || flagA,
                playlistName: 'Live Sports',
                isVerifiedPlayable: true,
                stremioMeta: {
                  addonId: 'builtin-playfy-tv',
                  addonName: 'Live Sports',
                  addonBaseUrl: '/api/playfy',
                  metaType: 'tv',
                  metaId: `event:${item.id}`,
                },
              },
            ];

      mapped.push({
        id: `playfy-event-${item.id}`,
        matchId: numericId,
        matchType: sportCategory,
        leagueName,
        matchDesc: categoryLabel || (status === 'upcoming' ? 'Scheduled Event' : 'Live Broadcast'),
        formatLabel: categoryLabel || 'Live Sports',
        status,
        stateText,
        statusSummary:
          eventChannels.length > 1
            ? `${eventChannels.length} Verified Channels${categoryLabel ? ` · ${categoryLabel}` : ''}`
            : `Streaming on ${eventChannels[0]?.name || 'Live Broadcast'}${categoryLabel ? ` · ${categoryLabel}` : ''}`,
        startTimeMs,
        endTimeMs,
        team1: {
          name: team1Name,
          shortName: team1Name.slice(0, 4).toUpperCase(),
          flagUrl: flagA,
          accentColor: getTeamColor(team1Name),
        },
        team2: {
          name: team2Name,
          shortName: team2Name.slice(0, 4).toUpperCase(),
          flagUrl: flagB,
          accentColor: getTeamColor(team2Name),
        },
        channels: eventChannels,
      });
    }

    cachedPlayFyEvents = {
      timestamp: Date.now(),
      events: mapped,
    };
    return mapped;
  } catch {
    return cachedPlayFyEvents?.events || [];
  } finally {
    window.clearTimeout(timer);
  }
}

let cachedPlayFyHighlights: { timestamp: number; events: SportsEvent[] } | null = null;

async function fetchPlayFyHighlights(forceRefresh = false): Promise<SportsEvent[]> {
  if (
    !forceRefresh &&
    cachedPlayFyHighlights &&
    Date.now() - cachedPlayFyHighlights.timestamp < 120_000
  ) {
    return cachedPlayFyHighlights.events;
  }

  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), 7500);
  try {
    const res = await fetch('/api/playfy/highlights', { signal: controller.signal });
    if (!res.ok) throw new Error('Failed to fetch PlayFy highlights');
    const data = await res.json();
    const rawHighlights = Array.isArray(data.highlights) ? data.highlights : [];

    const mapped: SportsEvent[] = [];
    for (const item of rawHighlights) {
      if (item.hasActiveStreams === false && (!item.servers || item.servers.length === 0)) {
        continue;
      }
      const rawTitle = String(item.title || '').trim();
      if (!rawTitle) continue;

      const rawCat = String(item.category || item.cat || '').trim();
      const sportCategory =
        rawCat === 'Boxing' || rawCat === 'WWE'
          ? 'Combat'
          : rawCat === 'Cricket'
          ? 'Cricket'
          : 'Football';

      const info = item.eventInfo;
      const vsMatch = rawTitle.match(/(.*?)\s+(?:vs\.?|Vs\.?| v )\s+(.*)/i);
      const team1Name = (info?.teamA || (vsMatch ? vsMatch[1].trim() : rawTitle)).trim();
      const team2Name = (info?.teamB || (vsMatch ? vsMatch[2].trim() : rawTitle)).trim();
      const flagA = info?.teamAFlag || item.image;
      const flagB = info?.teamBFlag || item.image;
      const leagueName =
        info?.eventName ||
        (sportCategory === 'Football' ? 'UEFA & League Highlights' : 'Sports Replay');

      const numericId =
        Number.parseInt(String(item.id), 10) ||
        Math.abs(
          String(item.id)
            .split('')
            .reduce((acc: number, ch: string) => acc + ch.charCodeAt(0), 0)
        );

      const formatsList: string[] = Array.isArray(item.formats) ? item.formats : [];
      const resolvedChannels: SportsBroadcastChannel[] =
        Array.isArray(item.servers) && item.servers.length > 0
          ? item.servers
              .filter((srv: { url?: string }) => Boolean(srv?.url))
              .map((srv: any, sIdx: number) => {
                const sUrl = String(srv.url || '').trim();
                const isDash = /\.mpd(\b|\?|$)/i.test(sUrl);
                const labelName =
                  srv.name || srv.title || formatsList[sIdx] || `Replay Part ${sIdx + 1}`;
                return {
                  id: `playfy-hl-${item.id}-srv-${sIdx}`,
                  name: labelName,
                  quality:
                    detectQualityTag(`${labelName} ${srv.quality || ''}`) ||
                    (/sd|low/i.test(labelName) ? 'SD' : 'FHD'),
                  streamUrl: sUrl,
                  logo: item.image || flagA,
                  playlistName: 'Match Highlights',
                  isVerifiedPlayable: true,
                  headers: srv.headers,
                  streamFormat: isDash ? 'dash' : /\.mp4(\b|\?|$)/i.test(sUrl) ? 'mp4' : undefined,
                  drm: srv.drm,
                };
              })
          : [];

      if (resolvedChannels.length === 0) continue;

      mapped.push({
        id: `playfy-highlight-${item.id}`,
        matchId: numericId,
        matchType: sportCategory,
        leagueName,
        matchDesc: 'Match Highlights & Full Replay',
        formatLabel: 'Highlights / Replay',
        status: 'highlights',
        stateText: 'HIGHLIGHTS',
        statusSummary: `${resolvedChannels.length} Replay Feeds (${resolvedChannels.map((c) => c.name).slice(0, 3).join(', ')}${resolvedChannels.length > 3 ? '...' : ''})`,
        startTimeMs: Date.now() - 3600_000,
        team1: {
          name: team1Name,
          shortName: team1Name.slice(0, 4).toUpperCase(),
          flagUrl: flagA,
          accentColor: getTeamColor(team1Name),
        },
        team2: {
          name: team2Name,
          shortName: team2Name.slice(0, 4).toUpperCase(),
          flagUrl: flagB,
          accentColor: getTeamColor(team2Name),
        },
        channels: resolvedChannels,
      });
    }

    // Curated Cricket Highlights & Recaps:
    mapped.push({
      id: 'cricfy-highlight-cricket-gold',
      matchId: 99101,
      matchType: 'Cricket',
      leagueName: 'Cricket Highlights & Classic Replays',
      matchDesc: 'Historic Matches, Iconic Innings & ICC Tournament Recaps',
      formatLabel: '24/7 Cricket Highlights',
      status: 'highlights',
      stateText: 'HIGHLIGHTS',
      statusSummary: '2 Verified Classic Feeds (India & Global Recaps)',
      startTimeMs: Date.now() - 7200_000,
      team1: {
        name: 'Cricket Gold Classic',
        shortName: 'C-GLD',
        flagUrl: 'https://m.media-amazon.com/images/I/31F7ropt9OL.png',
        accentColor: '#D97706',
      },
      team2: {
        name: 'World Cup Recaps',
        shortName: 'WC-HL',
        flagUrl: 'https://m.media-amazon.com/images/I/31F7ropt9OL.png',
        accentColor: '#059669',
      },
      channels: [
        {
          id: 'cricket-gold-hd',
          name: 'Cricket Gold HD (Classic Recaps)',
          quality: 'HD',
          streamUrl:
            'https://vglivessai.akamaized.net/ptnr-lg/title-CricketGold-LGIndia/sg/v1/master/611d79b11b77e2f571934fd80ca1413453772ac7/2d588e31-21da-4f74-9fc8-a1313ce2b053/manifest.m3u8',
          logo: 'https://m.media-amazon.com/images/I/31F7ropt9OL.png',
          playlistName: 'Cricket Highlights',
          isVerifiedPlayable: true,
          streamFormat: 'hls',
        },
        {
          id: 'cricket-gold-alt',
          name: 'Cricket Gold Alt Stream',
          quality: 'HD',
          streamUrl: 'https://jmp2.uk/stvp-IN1300001NN',
          logo: 'https://m.media-amazon.com/images/I/31F7ropt9OL.png',
          playlistName: 'Cricket Highlights',
          isVerifiedPlayable: true,
          streamFormat: 'hls',
        },
      ],
    });

    mapped.push({
      id: 'cricfy-highlight-wc-recap',
      matchId: 99102,
      matchType: 'Football',
      leagueName: 'FIFA World Cup Tournament Recaps',
      matchDesc: 'World Cup Historic Match Replays & Final Highlights',
      formatLabel: 'Tournament Highlights',
      status: 'highlights',
      stateText: 'HIGHLIGHTS',
      statusSummary: 'World Cup Recaps Stream',
      startTimeMs: Date.now() - 5400_000,
      team1: {
        name: 'World Cup Highlights',
        shortName: 'WC-HL',
        flagUrl: 'https://img.sofascore.com/api/v1/unique-tournament/16/image',
        accentColor: '#4338CA',
      },
      team2: {
        name: 'Matchday Replays',
        shortName: 'REPLAY',
        flagUrl: 'https://img.sofascore.com/api/v1/unique-tournament/16/image',
        accentColor: '#BE185D',
      },
      channels: [
        {
          id: 'wc-recap-feed',
          name: 'WC Match Recap HD',
          quality: 'HD',
          streamUrl:
            'https://prod-linear-media.toffeelive.com/cdn/live/fifa_world_cup/playlist.m3u8?e',
          logo: 'https://img.sofascore.com/api/v1/unique-tournament/16/image',
          playlistName: 'Tournament Highlights',
          isVerifiedPlayable: true,
          streamFormat: 'hls',
        },
      ],
    });

    cachedPlayFyHighlights = {
      timestamp: Date.now(),
      events: mapped,
    };
    return mapped;
  } catch {
    return cachedPlayFyHighlights?.events || [];
  } finally {
    window.clearTimeout(timer);
  }
}

function mergeCricfyAndFixtures(
  cricfyLiveEvents: SportsEvent[],
  fixtures: SportsEvent[]
): SportsEvent[] {
  const result: SportsEvent[] = cricfyLiveEvents.map((ev) => ({
    ...ev,
    team1: { ...ev.team1 },
    team2: { ...ev.team2 },
    channels: [...ev.channels],
  }));

  const statusRank: Record<SportsEventStatus, number> = {
    recent: 0, // Authoritative finished status overrides stale stream-only 'live'
    upcoming: 1,
    live: 2,
    highlights: 3,
  };

  for (const rawFix of fixtures) {
    const fix = reconcileEventStatus(rawFix);
    const matchedCricfy = result.find((ev) => {
      if (ev.id === fix.id) return true;
      if (!areSameMatchTeams(ev, fix)) return false;
      if (ev.id.startsWith('cricfy-match-') || ev.id.startsWith('playfy-event-')) return true;
      return Math.abs((ev.startTimeMs || 0) - (fix.startTimeMs || 0)) <= 12 * 60 * 60 * 1000;
    });

    if (matchedCricfy) {
      // Always sync authoritative match status (e.g. if match already ended -> 'recent')
      if (fix.status === 'recent' || fix.status === 'upcoming' || statusRank[fix.status] <= statusRank[matchedCricfy.status]) {
        matchedCricfy.status = fix.status;
        matchedCricfy.stateText = fix.stateText;
      }
      // Prefer full team names if CricFy entry came from short codes like "NZ" / "IND"
      if (fix.team1.name.length > matchedCricfy.team1.name.length && matchedCricfy.team1.name.length <= 4) {
        matchedCricfy.team1.name = fix.team1.name;
        matchedCricfy.team1.shortName = fix.team1.shortName;
      }
      if (fix.team2.name.length > matchedCricfy.team2.name.length && matchedCricfy.team2.name.length <= 4) {
        matchedCricfy.team2.name = fix.team2.name;
        matchedCricfy.team2.shortName = fix.team2.shortName;
      }
      if (fix.startTimeMs) {
        matchedCricfy.startTimeMs = fix.startTimeMs;
      }
      if (fix.endTimeMs) {
        matchedCricfy.endTimeMs = fix.endTimeMs;
      }
      if (fix.team1.score && !matchedCricfy.team1.score) {
        matchedCricfy.team1.score = fix.team1.score;
      }
      if (fix.team2.score && !matchedCricfy.team2.score) {
        matchedCricfy.team2.score = fix.team2.score;
      }
      if (fix.team1.flagUrl && (!matchedCricfy.team1.flagUrl || matchedCricfy.team1.flagUrl === matchedCricfy.channels[0]?.logo)) {
        matchedCricfy.team1.flagUrl = fix.team1.flagUrl;
      }
      if (fix.team2.flagUrl) {
        matchedCricfy.team2.flagUrl = fix.team2.flagUrl;
      }
      if (fix.statusSummary) {
        matchedCricfy.statusSummary = fix.statusSummary;
      }
      if (fix.channels && fix.channels.length > 0) {
        for (const ch of fix.channels) {
          if (!matchedCricfy.channels.some((c) => c.streamUrl === ch.streamUrl)) {
            matchedCricfy.channels.push(ch);
          }
        }
      }
    } else if (fix.channels && fix.channels.length > 0) {
      // Only include external fixtures if CricFy actually has a matching stream channel for them
      result.push(fix);
    }
  }

  const priority: Record<SportsEventStatus, number> = {
    live: 0,
    highlights: 1,
    upcoming: 2,
    recent: 3,
  };

  return result.sort((a, b) => {
    if (priority[a.status] !== priority[b.status]) {
      return priority[a.status] - priority[b.status];
    }
    if (a.status === 'upcoming') {
      return a.startTimeMs - b.startTimeMs;
    }
    return b.startTimeMs - a.startTimeMs;
  });
}

let cachedSportsResult: {
  timestamp: number;
  channelCount: number;
  events: SportsEvent[];
  error?: string;
} | null = null;
let rapidApiRateLimitedUntil = 0;
const CACHE_TTL_MS = 90_000;

export const cricbuzzService = {
  hasApiKeyOverride(): boolean {
    return Boolean(getStoredApiKeyOverride());
  },

  saveApiKeyOverride(apiKey: string): void {
    const clean = apiKey.trim();
    try {
      if (clean) {
        localStorage.setItem(CRICBUZZ_API_KEY_OVERRIDE_KEY, clean);
      } else {
        localStorage.removeItem(CRICBUZZ_API_KEY_OVERRIDE_KEY);
      }
    } catch {
      // Ignore storage write failure
    }
    rapidApiRateLimitedUntil = 0;
    this.clearCache();
  },

  clearApiKeyOverride(): void {
    try {
      localStorage.removeItem(CRICBUZZ_API_KEY_OVERRIDE_KEY);
    } catch {
      // Ignore storage clear failure
    }
    rapidApiRateLimitedUntil = 0;
    this.clearCache();
  },

  extractCricfyMatchEvents,

  async fetchSportsEvents(
    appLiveChannels: LiveChannel[] = [],
    forceRefresh = false
  ): Promise<{
    events: SportsEvent[];
    verifiedChannels: SportsBroadcastChannel[];
    error?: string;
    apiConfigured: boolean;
    usingFallback: boolean;
    authError?: boolean;
  }> {
    const cfg = getCricbuzzConfig();
    const verifiedChannels = await getVerifiedPlayableSportsChannels(
      appLiveChannels,
      forceRefresh
    );
    const cricfyLiveEvents = extractCricfyMatchEvents(appLiveChannels);

    if (
      !forceRefresh &&
      cachedSportsResult &&
      cachedSportsResult.channelCount === appLiveChannels.length &&
      Date.now() - cachedSportsResult.timestamp < CACHE_TTL_MS &&
      cachedSportsResult.events.length > 0
    ) {
      return {
        events: cachedSportsResult.events,
        verifiedChannels,
        error: cachedSportsResult.error,
        apiConfigured: Boolean(cfg.rapidApiKey),
        usingFallback: false,
      };
    }

    const canCallRapidApi = Boolean(cfg.rapidApiKey) && Date.now() > rapidApiRateLimitedUntil;

    const headers: Record<string, string> = {
      'x-rapidapi-host': cfg.rapidApiHost,
      'x-rapidapi-key': cfg.rapidApiKey,
    };

    const fetchEndpoint = async (
      path: string,
      endpointType: SportsEventStatus
    ): Promise<{ items: SportsEvent[]; error?: string; status?: number }> => {
      if (!canCallRapidApi) {
        return { items: [] };
      }
      try {
        const res = await fetch(`${cfg.baseUrl}${path}`, { headers });
        if (!res.ok) {
          return {
            items: [],
            status: res.status,
            error: `Cricbuzz API ${path} returned HTTP ${res.status}`,
          };
        }
        const json = (await res.json()) as CricbuzzResponse;
        return { items: parseCricbuzzPayload(json, endpointType, verifiedChannels) };
      } catch (err) {
        return {
          items: [],
          error: err instanceof Error ? err.message : 'Network error calling Cricbuzz API',
        };
      }
    };

    const [liveRes, upcomingRes, recentRes, espnEvents, playfyLiveEvents, playfyHighlights] =
      await Promise.all([
        fetchEndpoint(cfg.routes.live, 'live'),
        fetchEndpoint(cfg.routes.upcoming, 'upcoming'),
        fetchEndpoint(cfg.routes.recent, 'recent'),
        fetchEspnScoreboards(verifiedChannels, forceRefresh),
        fetchPlayFyLiveEvents(forceRefresh),
        fetchPlayFyHighlights(forceRefresh),
      ]);

    const streamLiveEvents: SportsEvent[] = cricfyLiveEvents.map((ev) => ({
      ...ev,
      team1: { ...ev.team1 },
      team2: { ...ev.team2 },
      channels: [...ev.channels],
    }));

    for (const pfEv of playfyLiveEvents) {
      const pfIsSingle =
        pfEv.team1.name.trim().toLowerCase() === pfEv.team2.name.trim().toLowerCase();
      const existingMatch = streamLiveEvents.find((ev) => {
        const evIsSingle =
          ev.team1.name.trim().toLowerCase() === ev.team2.name.trim().toLowerCase();
        if (pfIsSingle !== evIsSingle) return false;
        if (pfIsSingle) {
          return ev.team1.name.trim().toLowerCase() === pfEv.team1.name.trim().toLowerCase();
        }
        return areSameMatchTeams(ev, pfEv);
      });

      if (existingMatch) {
        for (const ch of pfEv.channels) {
          if (!existingMatch.channels.some((c) => c.streamUrl === ch.streamUrl)) {
            existingMatch.channels.push(ch);
          }
        }
        if (pfEv.endTimeMs && !existingMatch.endTimeMs) {
          existingMatch.endTimeMs = pfEv.endTimeMs;
        }
        if (pfEv.startTimeMs && pfEv.status === 'upcoming') {
          existingMatch.startTimeMs = pfEv.startTimeMs;
          existingMatch.status = 'upcoming';
          existingMatch.stateText = 'Upcoming';
        }
        if (pfEv.team1.flagUrl && !existingMatch.team1.flagUrl) {
          existingMatch.team1.flagUrl = pfEv.team1.flagUrl;
        }
        if (pfEv.team2.flagUrl && !existingMatch.team2.flagUrl) {
          existingMatch.team2.flagUrl = pfEv.team2.flagUrl;
        }
      } else {
        streamLiveEvents.push(pfEv);
      }
    }

    for (const hl of playfyHighlights) {
      if (!streamLiveEvents.some((e) => e.id === hl.id)) {
        streamLiveEvents.push(hl);
      }
    }

    const hitRateLimit = [liveRes.status, upcomingRes.status, recentRes.status].some(
      (s) => s === 429
    );
    if (hitRateLimit) {
      rapidApiRateLimitedUntil = Date.now() + 15 * 60_000;
    }

    const priority: Record<SportsEventStatus, number> = {
      live: 0,
      highlights: 1,
      upcoming: 2,
      recent: 3,
    };

    // Deduplicate Cricbuzz items first (recent overrides stale live if present in both)
    const dedupedCricbuzz = new Map<string, SportsEvent>();
    for (const item of [...recentRes.items, ...upcomingRes.items, ...liveRes.items]) {
      const existing = dedupedCricbuzz.get(item.id);
      if (!existing || item.status === 'recent' || priority[item.status] < priority[existing.status]) {
        dedupedCricbuzz.set(item.id, item);
      }
    }

    const cricbuzzEvents = Array.from(dedupedCricbuzz.values());
    const combinedFixtures = [...cricbuzzEvents, ...espnEvents];

    const isAuthFailure = [liveRes.status, upcomingRes.status, recentRes.status].some(
      (s) => s === 401 || s === 403
    );

    if (combinedFixtures.length > 0) {
      const combined = mergeCricfyAndFixtures(streamLiveEvents, combinedFixtures);
      saveCachedFixtures(combined);
      cachedSportsResult = {
        timestamp: Date.now(),
        channelCount: appLiveChannels.length,
        events: combined,
      };
      return {
        events: combined,
        verifiedChannels,
        apiConfigured: !isAuthFailure,
        usingFallback: false,
        authError: isAuthFailure,
      };
    }

    const firstError = liveRes.error || upcomingRes.error || recentRes.error;
    const fallback = getCachedOrPublicFixtures(verifiedChannels);
    const combined = mergeCricfyAndFixtures(streamLiveEvents, fallback.events);

    return {
      events: combined,
      verifiedChannels,
      error: !cfg.rapidApiKey
        ? streamLiveEvents.length > 0
          ? undefined
          : fallback.fromCache
          ? 'Cricbuzz RapidAPI key is not configured. Showing cached cricket fixtures.'
          : 'Showing live match streams and verified sports channels.'
        : isAuthFailure
        ? 'Cricbuzz RapidAPI key was rejected (HTTP 401/403). Live match streams remain directly playable.'
        : firstError || 'Unable to load live Cricbuzz fixtures right now. Showing live match streams & cached schedule.',
      apiConfigured: Boolean(cfg.rapidApiKey) && !isAuthFailure,
      usingFallback: streamLiveEvents.length === 0,
      authError: isAuthFailure,
    };
  },

  clearCache(): void {
    cachedSportsResult = null;
    cachedEspnResult = null;
    cachedPlayFyEvents = null;
    cachedVerifiedSportsChannels = null;
    verifiedCacheTimestamp = 0;
    failedMatchChannelIds.clear();
    resolvedMatchFeedsByChannelId.clear();
    try {
      sessionStorage.removeItem(VERIFIED_CHANNELS_SESSION_KEY);
    } catch {
      // Ignore storage clear failure
    }
  },
};
