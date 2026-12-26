import { StreamSource } from '../types/media';

export type SourceTypeFilter = 'all' | 'direct' | 'nuvio' | 'stremio' | 'cloudstream' | 'p2p';
export type QualityFilter = 'all' | '4k' | '1080p' | '720p' | '480p';
export type SortMode = 'recommended' | 'quality' | 'seeders';

export function extractLanguageTags(audioLanguage?: string): string[] {
  const raw = (audioLanguage || 'Original').trim();
  const lower = raw.toLowerCase();
  const tags: string[] = [];

  if (/(?<![a-z0-9])(hindi|hin|bolly|bollywood|hindustani)(?![a-z0-9])|(?<![a-z0-9])hi(?![a-z0-9]|[\s-]?(?:fi|res|speed|def|end|hat|tech)\b)|\[hin(?:di)?\]|\(hin(?:di)?\)|\{hindi|hin[\s._+-]+eng|eng[\s._+-]+hin|🇮🇳/i.test(lower)) tags.push('Hindi');
  if (/(?<![a-z0-9])(bengali|bangla|ben)(?![a-z0-9])/.test(lower)) tags.push('Bengali');
  if (/(?<![a-z0-9])(tamil|tam)(?![a-z0-9])/.test(lower)) tags.push('Tamil');
  if (/(?<![a-z0-9])(telugu|tel)(?![a-z0-9])/.test(lower)) tags.push('Telugu');
  if (/(?<![a-z0-9])(malayalam|mal)(?![a-z0-9])/.test(lower)) tags.push('Malayalam');
  if (/(?<![a-z0-9])(kannada|kan)(?![a-z0-9])/.test(lower)) tags.push('Kannada');
  if (/(?<![a-z0-9])(marathi|mar)(?![a-z0-9])/.test(lower)) tags.push('Marathi');
  if (/(?<![a-z0-9])(punjabi|pan)(?![a-z0-9])/.test(lower)) tags.push('Punjabi');
  if (/(?<![a-z0-9])(english|eng)(?![a-z0-9])/.test(lower)) tags.push('English');
  if (/(?<![a-z0-9])(french|français|francais|vostfr)(?![a-z0-9])/.test(lower)) tags.push('French');
  if (/(?<![a-z0-9])(japanese|jpn)(?![a-z0-9])/.test(lower)) tags.push('Japanese');
  if (/(?<![a-z0-9])(korean|kor)(?![a-z0-9])/.test(lower)) tags.push('Korean');
  if (/(?<![a-z0-9])(spanish|spa|esp)(?![a-z0-9])/.test(lower)) tags.push('Spanish');
  if (/(?<![a-z0-9])(italian|ita)(?![a-z0-9])/.test(lower)) tags.push('Italian');
  if (/(?<![a-z0-9])(portuguese|por)(?![a-z0-9])/.test(lower)) tags.push('Portuguese');
  if (/(?<![a-z0-9])(german|deu|ger)(?![a-z0-9])/.test(lower)) tags.push('German');
  if (/(?<![a-z0-9])(russian|rus)(?![a-z0-9])/.test(lower)) tags.push('Russian');
  if (/(?<![a-z0-9])(ukrainian|ukr)(?![a-z0-9])/.test(lower)) tags.push('Ukrainian');
  if (/(?<![a-z0-9])(arabic|ara)(?![a-z0-9])/.test(lower)) tags.push('Arabic');
  if (/(?<![a-z0-9])(turkish|tur)(?![a-z0-9])/.test(lower)) tags.push('Turkish');
  if (/(?<![a-z0-9])(indonesian|indo)(?![a-z0-9])/.test(lower)) tags.push('Indonesian');
  if (/(?<![a-z0-9])(thai)(?![a-z0-9])/.test(lower)) tags.push('Thai');
  if (/(?<![a-z0-9])(chinese|mandarin|cantonese)(?![a-z0-9])/.test(lower)) tags.push('Chinese');

  if (tags.length === 0) {
    const cleaned = raw.replace(/\s*\(?(multi[\s_-]?audio|dual[\s_-]?audio)\)?/gi, '').trim();
    tags.push(cleaned || 'Original');
  }
  return tags;
}

const DISALLOWED_STREAM_LANGS = new Set([
  'tamil',
  'telugu',
  'malayalam',
  'kannada',
  'marathi',
  'punjabi',
  'french',
  'japanese',
  'korean',
  'spanish',
  'italian',
  'portuguese',
  'german',
  'russian',
  'ukrainian',
  'arabic',
  'turkish',
  'indonesian',
  'thai',
  'chinese',
]);

/**
 * Allows Hindi, Bengali, Dual/Multi containing Hindi or Bengali, pure English,
 * or untagged Original streams from allowed Hindi/Bengali/English providers.
 * When allowJapanese is true (anime titles), also permits Japanese subbed and
 * Japanese+English dual-audio streams.
 */
export function isAllowedStreamLanguage(
  audioLanguage?: string,
  label?: string,
  allowJapanese = false
): boolean {
  const combined = `${audioLanguage || ''} ${label || ''}`.trim();
  const tags = extractLanguageTags(audioLanguage).map((t) => t.toLowerCase());
  const labelTags = label ? extractLanguageTags(label).map((t) => t.toLowerCase()) : [];
  const allTags = Array.from(new Set([...tags, ...labelTags]));

  const hasHindi = allTags.includes('hindi');
  const hasBengali = allTags.includes('bengali');
  const hasJapanese = allTags.includes('japanese');
  const hasEnglish = allTags.includes('english');

  const hasDisallowed = allTags.some((t) => {
    if (!DISALLOWED_STREAM_LANGS.has(t)) return false;
    if (allowJapanese && t === 'japanese') return false;
    return true;
  });
  if (hasDisallowed) {
    return false;
  }

  if (hasHindi || hasBengali) {
    return true;
  }
  if (allowJapanese && hasJapanese) {
    return true;
  }

  // Dual / Multi audio MUST include Hindi/Bengali (or Japanese/English when anime)
  if (/(?<![a-z0-9])(dual|multi)[\s_-]?(audio)?(?![a-z0-9])|\+/i.test(combined)) {
    return allowJapanese && (hasJapanese || hasEnglish);
  }

  // Pure English or untagged Original without disallowed markers
  return true;
}

export function getCanonicalProviderName(source: StreamSource): string {
  if (source.extensionName?.trim()) {
    return source.extensionName.trim();
  }
  const raw = (source.providerName || 'Server').trim();
  return (
    raw
      .replace(/\s*\(Nuvio\)\s*$/i, '')
      .replace(/\s*\(Direct HTTP\)\s*$/i, '')
      .replace(/\s*\(Hindi\s*&\s*Multi(?:-Audio)?\)\s*$/i, '')
      .replace(/\s*\(Public Stream Addon\)\s*$/i, '')
      .replace(/\s*\(Direct HD Movies\s*&\s*Series\)\s*$/i, '')
      .trim() || raw
  );
}

export function isPlavioHdSource(source: StreamSource): boolean {
  const hay = `${source.providerName || ''} ${source.extensionName || ''} ${source.id || ''} ${source.label || ''} ${source.url || ''}`;
  return /\bplavio(?:\s*hd)?\b|plavio\.site|plaviohd/i.test(hay);
}

const PROVIDER_BRAND_STRIP_REGEX =
  /\b(?:playfy(?:\s*provider)?|cricify|cricfy|playztv|plavio(?:\s*hd)?|nuvio(?:\s*plugin)?(?:\.com)?|stremio(?:-addons)?(?:\.net)?|cloudstream(?:\s*repo)?|torrentio|torrentsdb|stremthru(?:\s*torz)?|filtorrent|ytztvio|torrentclaw|meteor|knightcrawler|mediafusion|comet|jackettio|(?:the)?piratebay|tpb|il\s*corsaro\s*viola|ilcorsaroviola|peerflix|4khdhub|hdhub(?:4u)?|hdplay4u|cncverse|uhdmovies|hdmovie2|vegamovies|moviesdrive|moviesmod|multimovies|bollyflix|desiflix|desicinemas|hindmoviez|netmirror|castle|moviebox|showbox|superstream|redflix|allmovieland|vidrock|vidlink|vixsrc|movix|pikashow|cinefreak|raghav(?:\s*sources)?|ls2allanimes|animesalt|animelok|animedekho|anikototv|anikoto|anilight|anisu[ge]*|toonhub|kurage|reanime|goated|cinemeta|opensubtitles|daddylive|crichd)\b/gi;

export function sanitizeSourceDisplayName(
  rawName?: string | null,
  fallback = 'Live Broadcast'
): string {
  const raw = (rawName || '').trim();
  if (!raw) return fallback;

  if (/playfy\s*highlights?/i.test(raw)) return 'Match Highlights';
  if (/cric(?:fy|ify)\s*cricket\s*highlights?/i.test(raw)) return 'Cricket Highlights';
  if (/cric(?:fy|ify)\s*highlights?/i.test(raw)) return 'Tournament Highlights';
  if (/cric(?:fy|ify)\s*(?:sports|live)?$/i.test(raw)) return 'Live Sports';
  if (/playfy\s*(?:live(?:\s*tv)?)?$/i.test(raw)) return 'Live Broadcast';

  const cleaned = raw
    .replace(PROVIDER_BRAND_STRIP_REGEX, '')
    .replace(/\(\s*\)/g, '')
    .replace(/^\s*[·|:•\-–—]+\s*|\s*[·|:•\-–—]+\s*$/g, '')
    .replace(/\s{2,}/g, ' ')
    .replace(/\s*·\s*·\s*/g, ' · ')
    .trim();

  if (!cleaned || /^live$/i.test(cleaned)) {
    return fallback;
  }
  if (/^live\s*·\s*/i.test(cleaned)) {
    return cleaned.replace(/^live\s*·\s*/i, `${fallback} · `);
  }
  return cleaned;
}

export function cleanStreamDisplayLabel(label?: string | null, fallback = 'HD Stream'): string {
  const raw = (label || '').trim();
  if (!raw) return fallback;
  const cleaned = raw
    .replace(PROVIDER_BRAND_STRIP_REGEX, '')
    .replace(/\[\s*\]|\(\s*\)/g, '')
    .replace(/^[\s·|:-]+|[\s·|:-]+$/g, '')
    .replace(/\s{2,}/g, ' ')
    .trim();
  return cleaned || fallback;
}

const PROVIDER_SHORT_CODE_RULES: Array<{ test: RegExp; code: string }> = [
  { test: /\bplavio(?:\s*hd)?\b|plaviohd|plavio\.site/i, code: 'PV' },
  { test: /\btorrentio\b/i, code: 'TR' },
  { test: /\btorrentsdb\b/i, code: 'TDB' },
  { test: /\bmeteor\b/i, code: 'MT' },
  { test: /\bstremthru\b/i, code: 'STZ' },
  { test: /\bfiltorrent\b/i, code: 'FT' },
  { test: /\btorrentclaw\b/i, code: 'TCL' },
  { test: /\bytztvio\b|\byts\b/i, code: 'YTS' },
  { test: /\bil\s*corsaro\s*viola\b|\bilcorsaroviola\b/i, code: 'ICV' },
  { test: /\bbollywood\b/i, code: 'BW' },
  { test: /\bcncverse\b/i, code: 'CNC' },
  { test: /\b4khdhub\b/i, code: '4KH' },
  { test: /\bhdhub(?:4u)?\b/i, code: 'HH' },
  { test: /\bhdplay4u\b/i, code: 'HP4' },
  { test: /\buhdmovies\b/i, code: 'UHD' },
  { test: /\bhdmovie2\b/i, code: 'HM2' },
  { test: /\bbollyflix\b/i, code: 'BF' },
  { test: /\bnetmirror\b/i, code: 'NM' },
  { test: /\bvegamovies\b/i, code: 'VM' },
  { test: /\bmoviesdrive\b/i, code: 'MD' },
  { test: /\bmoviesmod\b/i, code: 'MM' },
  { test: /\bmovies4u\b/i, code: 'M4U' },
  { test: /\bmovieshunt\b/i, code: 'MH' },
  { test: /\bmultimovies\b/i, code: 'MLT' },
  { test: /\bdesiflix\b/i, code: 'DF' },
  { test: /\bdesicinemas\b/i, code: 'DC' },
  { test: /\bhindmoviez\b/i, code: 'HMZ' },
  { test: /\braghav\b/i, code: 'RGV' },
  { test: /\beinthusan\b/i, code: 'EIN' },
  { test: /\bcastle\b/i, code: 'CS' },
  { test: /\bmoviebox\b/i, code: 'MB' },
  { test: /\bmovieblast\b/i, code: 'MBZ' },
  { test: /\bstreamflix\b/i, code: 'SF' },
  { test: /\ballmovieland\b/i, code: 'AML' },
  { test: /\bredflix\b/i, code: 'RF' },
  { test: /\bshowbox\b/i, code: 'SB' },
  { test: /\bsuperstream\b/i, code: 'SS' },
  { test: /\bvidrock\b/i, code: 'VR' },
  { test: /\bvidlink\b/i, code: 'VL' },
  { test: /\bvixsrc\b/i, code: 'VX' },
  { test: /\bvidfast\b/i, code: 'VF' },
  { test: /\bvideasy\b/i, code: 'VE' },
  { test: /\bvidsrc\b/i, code: 'VS' },
  { test: /\bvidnest\b/i, code: 'VN' },
  { test: /\byflix\b/i, code: 'YF' },
  { test: /\bmovix\b/i, code: 'MX' },
  { test: /\bpurstream\b/i, code: 'PS' },
  { test: /\bpeerflix\b/i, code: 'PF' },
  { test: /\bmediafusion\b/i, code: 'MF' },
  { test: /\b(?:the)?piratebay\b|\btpb\b/i, code: 'TPB' },
  { test: /\bknightcrawler\b/i, code: 'KC' },
  { test: /\bcomet\b/i, code: 'CM' },
  { test: /\bjackettio\b/i, code: 'JK' },
  { test: /\bls2allanimes\b/i, code: 'LS2' },
  { test: /\banimesalt\b/i, code: 'AS' },
  { test: /\banimeworld\b/i, code: 'AW' },
  { test: /\banimelok\b/i, code: 'AL' },
  { test: /\banimedekho\b/i, code: 'AD' },
  { test: /\banikage\b/i, code: 'AKG' },
  { test: /\banikototv\b|\banikoto\b/i, code: 'AK' },
  { test: /\banimekai\b/i, code: 'AKI' },
  { test: /\banimepahe\b/i, code: 'AP' },
  { test: /\banizone\b/i, code: 'AZ' },
  { test: /\banizen\b/i, code: 'AZN' },
  { test: /\bhianime\b/i, code: 'HA' },
  { test: /\ballanime\b/i, code: 'AA' },
  { test: /\ballwish\b/i, code: 'AWI' },
  { test: /\banidb\b/i, code: 'ADB' },
  { test: /\banimetsu\b/i, code: 'AMT' },
  { test: /\btoonstream\b/i, code: 'TS' },
  { test: /\bpuretoons\b/i, code: 'PT' },
  { test: /\btoonhub\b/i, code: 'TH' },
  { test: /\btopcartoons\b/i, code: 'TC' },
  { test: /\bkurage\b/i, code: 'KR' },
  { test: /\breanime\b/i, code: 'RA' },
  { test: /\bdahmermovies\b/i, code: 'DM' },
  { test: /\bplayimdb\b/i, code: 'PIM' },
  { test: /\bcinemacity\b/i, code: 'CC' },
  { test: /\bcinestream\b/i, code: 'CST' },
  { test: /\bflixindia\b/i, code: 'FI' },
  { test: /\bzinkmovies\b/i, code: 'ZM' },
  { test: /\bxdmovies\b/i, code: 'XD' },
  { test: /\bdooflix\b/i, code: 'DX' },
  { test: /\bctgmovies\b/i, code: 'CTG' },
  { test: /\bmoonflix\b/i, code: 'MNF' },
  { test: /\bpeachify\b/i, code: 'PCH' },
  { test: /\bgramcinema\b/i, code: 'GC' },
  { test: /\bhdghartv\b/i, code: 'HG' },
  { test: /\bfibwatch\b/i, code: 'FW' },
  { test: /\bcinefreak\b/i, code: 'CF' },
  { test: /\bgoated\b/i, code: 'GT' },
  { test: /\b1shows\b/i, code: '1SH' },
  { test: /\bxpass\b/i, code: 'XP' },
  { test: /\bdvdplay\b/i, code: 'DVD' },
  { test: /\bmallumv\b/i, code: 'MMV' },
  { test: /\bcric(?:fy|ify)\b/i, code: 'CFY' },
  { test: /\bplayfy\b/i, code: 'PFY' },
  { test: /\bbengali\b/i, code: 'BNG' },
  { test: /\binternet\s*archive\b|archive\.org/i, code: 'IA' },
  { test: /\bdejavu\b/i, code: 'DJV' },
  { test: /\bofficial\s*trailer\b/i, code: 'TRL' },
  { test: /\btmdb\b|\byoutube\b/i, code: 'YT' },
  { test: /\bpipe\b/i, code: 'PP' },
  { test: /\bnuvio\b/i, code: 'NV' },
  { test: /\bstremio\b/i, code: 'STR' },
];

export function getShortProviderName(sourceOrName: StreamSource | string): string {
  if (typeof sourceOrName !== 'string' && isPlavioHdSource(sourceOrName)) {
    return 'PV';
  }
  const canonical =
    typeof sourceOrName === 'string'
      ? sourceOrName.trim()
      : getCanonicalProviderName(sourceOrName);
  if (!canonical) return 'SV';

  for (const rule of PROVIDER_SHORT_CODE_RULES) {
    if (rule.test.test(canonical)) {
      return rule.code;
    }
  }

  const parts = canonical
    .replace(/([a-z])([A-Z])/g, '$1 $2')
    .replace(/[^a-zA-Z0-9\s]/g, ' ')
    .trim()
    .split(/\s+/)
    .filter(Boolean);

  if (parts.length >= 2) {
    return parts
      .slice(0, 3)
      .map((p) => p[0].toUpperCase())
      .join('');
  }
  const single = (parts[0] || canonical.replace(/[^a-zA-Z0-9]/g, '')).toUpperCase();
  return single.slice(0, 3) || 'SV';
}

export function getSourceFlags(source: StreamSource) {
  const isP2P = source.url.includes('/api/torrent/stream');
  const isCS = Boolean(source.extensionName) || source.id.startsWith('cs-');
  const isNuvio = source.id.startsWith('nuvio-') && !isCS;
  const isStremio = source.id.startsWith('stremio-') && !isCS;
  const isDirectInstant =
    !isP2P &&
    !source.url.includes('remux=1') &&
    source.format !== 'embed' &&
    source.format !== 'youtube' &&
    !isCS;

  return { isP2P, isCS, isNuvio, isStremio, isDirectInstant };
}

export function matchesSourceTypeFilter(
  source: StreamSource,
  filter: SourceTypeFilter
): boolean {
  if (filter === 'all') return true;
  const flags = getSourceFlags(source);
  if (filter === 'direct') return flags.isDirectInstant;
  if (filter === 'nuvio') return flags.isNuvio;
  if (filter === 'stremio') return flags.isStremio;
  if (filter === 'cloudstream') return flags.isCS;
  if (filter === 'p2p') return flags.isP2P;
  return true;
}

export function matchesQualityFilter(source: StreamSource, filter: QualityFilter): boolean {
  if (filter === 'all') return true;
  const qualUpper = (source.quality || '').toUpperCase();
  if (filter === '4k') return qualUpper.includes('4K') || qualUpper.includes('2160');
  if (filter === '1080p') return qualUpper.includes('1080') || qualUpper.includes('FHD');
  if (filter === '720p') return qualUpper.includes('720');
  if (filter === '480p') return qualUpper.includes('480') || qualUpper.includes('SD');
  return true;
}

export function getAvailableProviders(sources: StreamSource[]): Array<{ name: string; count: number }> {
  const counts = new Map<string, number>();
  for (const s of sources) {
    const name = getCanonicalProviderName(s);
    counts.set(name, (counts.get(name) || 0) + 1);
  }
  return Array.from(counts.entries())
    .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))
    .map(([name, count]) => ({ name, count }));
}

export function getAvailableLanguages(sources: StreamSource[]): Array<{ lang: string; count: number }> {
  const counts: Record<string, number> = {
    Hindi: 0,
    Bengali: 0,
    English: 0,
  };
  for (const s of sources) {
    const tags = extractLanguageTags(s.audioLanguage);
    for (const tag of tags) {
      const lower = tag.toLowerCase();
      if (lower.includes('hindi') || lower.includes('hin') || lower.includes('bolly')) {
        counts['Hindi'] += 1;
      } else if (lower.includes('bengali') || lower.includes('bangla')) {
        counts['Bengali'] += 1;
      } else if (lower.includes('english') || lower.includes('eng')) {
        counts['English'] += 1;
      }
    }
  }
  return [
    { lang: 'Hindi', count: counts['Hindi'] },
    { lang: 'Bengali', count: counts['Bengali'] },
    { lang: 'English', count: counts['English'] },
  ].filter((item) => item.count > 0);
}

const PURE_VOD_SAFE_REGEX =
  /\b(torrentio|torrentsdb|peerflix|thepiratebay|cinemeta|opensubtitles|subhero|subsource|hdhub4u|cncverse|meteor|knightcrawler|plaviohd|plavio|nuvio|superstream|showbox|moviebox|vegamovies|multimovies|moviesmod|4khdhub|uhdmovies|hdmovie2)\b/i;

const LIVE_TV_PROVIDER_REGEX =
  /\b(cricify|cricfy|playfy|playztv|pikashow|iptv|live\s*tv|livetv|live\s*events?|live\s*sports?|livestream|fancode|crichd|tapmad|daddylive|pluto\s*tv|plex\s*live|samsung\s*tv|jiohotstar|jiotv|sonyliv|sliv|distro\s*tv|starsports|sportzx|tennistream|udptv|moveonjoy|tv\s*pass|thetvapp|fayatv|stiptv|tvvio|stremverse|meufutebol|esportes?\s*ao\s*vivo|tv\s*ao\s*vivo|canais\s*de\s*tv|radioindia|livxow)\b/i;

export function isLiveTvProviderMetadata(meta: {
  id?: string;
  name?: string;
  description?: string;
  manifestUrl?: string;
  url?: string;
  type?: string;
}): boolean {
  if (meta.type === 'Livestream') return true;
  const haystack = `${meta.id || ''} ${meta.name || ''} ${meta.description || ''} ${meta.manifestUrl || ''} ${meta.url || ''}`;
  if (!haystack.trim()) return false;
  if (LIVE_TV_PROVIDER_REGEX.test(haystack)) return true;
  if (PURE_VOD_SAFE_REGEX.test(haystack)) return false;
  return /\b(usa\s*tv|uk\s*tv|india\s*tv|argentina\s*tv|m3u8?\s*playlist|epg\s*tv)\b/i.test(haystack);
}

export function getCanonicalStreamTargetUrl(rawUrl: string): string {
  const trimmed = (rawUrl || '').trim();
  if (!trimmed) return '';
  try {
    let parsed = new URL(trimmed, 'http://localhost');
    if (parsed.pathname === '/api/stream-proxy') {
      const inner = parsed.searchParams.get('url');
      if (inner) {
        parsed = new URL(inner.trim(), 'http://localhost');
      }
    }
    if (/\/extract\/?$/i.test(parsed.pathname) && parsed.searchParams.get('url')) {
      const nested = parsed.searchParams.get('url');
      if (nested && /^https?:\/\//i.test(nested.trim())) {
        parsed = new URL(nested.trim());
      }
    }
    if (parsed.pathname === '/api/torrent/stream') {
      const hash = (parsed.searchParams.get('infoHash') || '').trim().toLowerCase();
      const fileIdx = parsed.searchParams.get('fileIdx') || '';
      if (hash) return `torrent://${hash}/${fileIdx}`;
    }
    parsed.searchParams.delete('remux');
    parsed.searchParams.delete('hevc');
    parsed.searchParams.delete('ss');
    parsed.searchParams.delete('quality');
    parsed.searchParams.delete('lang');
    parsed.searchParams.delete('audioLang');
    return parsed.toString().toLowerCase();
  } catch {
    return trimmed.toLowerCase();
  }
}

