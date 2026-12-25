/**
 * Metrolist-inspired YouTube Music InnerTube Provider
 * Pure YouTube Music backend (WEB_REMIX + IOS/ANDROID_VR/VISIONOS stream/next/browse).
 */

const YTM_WEB_REMIX_VERSION = '1.20250616.01.00';
const YTM_ORIGIN = 'https://music.youtube.com';
const YT_ORIGIN = 'https://www.youtube.com';
const MOBILE_UA =
  'Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36';
const DESKTOP_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36';

export const YTM_PARAMS = {
  SONGS: 'Eg-KAQwIARAAGAAgACgAMABqChAEEAUQAxAKEAk=',
  VIDEOS: 'EgWKAQIQAWoKEAMQBBAJEAoQBQ==',
  ALBUMS: 'Eg-KAQwIARAAGAEgACgAMABqChAEEAUQAxAKEAk=',
  ARTISTS: 'Eg-KAQwIARAAGAAgASgAMABqChAEEAUQAxAKEAk=',
  PLAYLISTS: 'Eg-KAQwIARAAGAAgACgBMABqChAEEAUQAxAKEAk=',
} as const;

export interface YtmTrack {
  id: string;
  title: string;
  artist: string;
  artistId?: string;
  album: string;
  albumId?: string;
  duration: number;
  durationFormatted: string;
  coverUrl: string;
  audioUrl: string;
  sourceType: 'youtube';
  youtubeId: string;
  youtubeIds: string[];
  releaseYear?: string;
  language?: string;
  hasLyrics: boolean;
  plays?: string;
  genre: string;
  mood: string;
  isVideo?: boolean;
  explicit?: boolean;
  trackNumber?: number;
}

export interface YtmAlbum {
  id: string;
  title: string;
  artist: string;
  artistId?: string;
  coverUrl: string;
  year?: string;
  songCount?: number;
  albumType?: string;
  songs?: YtmTrack[];
  genre?: string;
}

export interface YtmArtist {
  id: string;
  name: string;
  imageUrl: string;
  followers?: string;
  monthlyListeners?: string;
  bio?: string;
  popularTracks?: YtmTrack[];
  albums?: YtmAlbum[];
}

export interface YtmPlaylist {
  id: string;
  title: string;
  creator: string;
  description?: string;
  coverUrl: string;
  trackCount: number;
  durationFormatted?: string;
  tracks: YtmTrack[];
  isAlbum?: boolean;
  year?: string;
}

let cachedVisitorData = '';
let visitorFetchedAt = 0;

const VIDEO_ID_RE = /^[A-Za-z0-9_-]{11}$/;
const DURATION_RE = /(?<!\d)(\d{1,2}:\d{2}(?::\d{2})?)(?!\d)/;
const YEAR_RE = /\b((?:19|20)\d{2})\b/;
const NON_ARTIST_TOKENS = new Set([
  'song',
  'video',
  'single',
  'ep',
  'album',
  'playlist',
  'artist',
  'profile',
  'podcast',
  'episode',
  'radio',
  'track',
]);

export function upgradeYtmImageUrl(rawUrl: string | undefined): string {
  const clean = (rawUrl || '').trim();
  if (!clean) return '';
  if (clean.startsWith('//')) return upgradeYtmImageUrl(`https:${clean}`);

  if (clean.includes('googleusercontent.com') || clean.includes('ggpht.com')) {
    if (/=w\d+-h\d+/i.test(clean)) {
      return clean.replace(/=w\d+-h\d+[^&\s]*/i, '=w720-h720-l90-rj');
    }
    if (/=s\d+/i.test(clean)) {
      return clean.replace(/=s\d+[^&\s]*/i, '=s720-c-k-c0x00ffffff-no-rj');
    }
    if (!clean.includes('=')) {
      return `${clean}=w720-h720-l90-rj`;
    }
    return clean;
  }

  if (clean.includes('ytimg.com/vi/')) {
    return clean.replace(/\/(?:default|mqdefault|hqdefault)\.jpg(\?.*)?$/i, '/maxresdefault.jpg$1');
  }

  return clean;
}

export function formatDurationSec(sec: number): string {
  if (!sec || !Number.isFinite(sec) || sec <= 0) return '';
  const total = Math.floor(sec);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (h > 0) return `${h}:${m < 10 ? '0' : ''}${m}:${s < 10 ? '0' : ''}${s}`;
  return `${m}:${s < 10 ? '0' : ''}${s}`;
}

export function parseDurationText(str: string | undefined): number {
  if (!str) return 0;
  const match = str.match(DURATION_RE);
  if (!match) return 0;
  const parts = match[1].split(':').map((n) => Number(n));
  if (parts.some((n) => Number.isNaN(n))) return 0;
  if (parts.length === 2) return parts[0] * 60 + parts[1];
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
  return 0;
}

function normalizeText(str: string): string {
  return (str || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim();
}

export function inferYtmGenreMood(title: string, artist: string, album = ''): { genre: string; mood: string; language: string } {
  const combined = normalizeText(`${title} ${artist} ${album}`);
  let language = 'English';
  if (/arijit|pritam|shreya|jubin|mithoon|atif|vishal|neha kakkar|bollywood|t-series|hind/.test(combined)) {
    language = 'Hindi';
  } else if (/diljit|ap dhillon|karan aujla|sidhu|shubh|punjabi/.test(combined)) {
    language = 'Punjabi';
  } else if (/anirudh|tamil/.test(combined)) {
    language = 'Tamil';
  } else if (/bts|blackpink|newjeans|jung kook|stray kids|aespa|twice/.test(combined)) {
    language = 'Korean';
  } else if (/bad bunny|karol g|shakira|peso pluma|feid/.test(combined)) {
    language = 'Spanish';
  }

  let genre = 'Pop';
  if (/phonk|kordhell|dvrst|interworld|moondeity|dxrk/.test(combined)) genre = 'Phonk';
  else if (/lofi|lo-fi|chillhop/.test(combined)) genre = 'Lo-Fi';
  else if (language === 'Hindi') genre = 'Bollywood';
  else if (language === 'Punjabi') genre = 'Punjabi';
  else if (language === 'Korean') genre = 'K-Pop';
  else if (/hip-?hop|rap|kendrick|drake|travis scott|eminem|metro boomin|21 savage|snoop/.test(combined)) genre = 'Hip-Hop';
  else if (/r&b|soul|the weeknd|sza|frank ocean|bruno mars|daniel caesar/.test(combined)) genre = 'R&B / Soul';
  else if (/electronic|edm|alan walker|david guetta|calvin harris|marshmello|fred again|kygo/.test(combined)) genre = 'Electronic';
  else if (/rock|coldplay|imagine dragons|linkin park|arctic monkeys|cranberries|queen/.test(combined)) genre = 'Rock';
  else if (/indie|anuv jain|prateek kuhad|tame impala|lana del rey|billie eilish|cigarettes after sex/.test(combined)) genre = 'Indie';

  let mood = 'Feel Good';
  if (/sad|cry|lonely|heartbreak|goodbye|someone you loved|channa mereya|khairiyat/.test(combined)) mood = 'Melancholic';
  else if (/love|romantic|kesariya|perfect|lover|die with a smile|birds of a feather/.test(combined)) mood = 'Romantic';
  else if (/party|dance|club|espresso|blinding lights|levitating/.test(combined)) mood = 'Party';
  else if (/workout|phonk|humble|not like us|believer|lose yourself/.test(combined)) mood = 'Energetic';
  else if (/chill|lofi|night|rain|acoustic|linger|focus/.test(combined)) mood = 'Chill';

  return { genre, mood, language };
}

function getRunsText(obj: any): string {
  if (!obj) return '';
  if (typeof obj === 'string') return obj;
  if (typeof obj.simpleText === 'string' && obj.simpleText) return obj.simpleText;
  if (Array.isArray(obj.runs)) {
    return obj.runs.map((r: any) => String(r?.text || '')).join('');
  }
  return '';
}

function bestThumbnail(root: any): string {
  const candidates: Array<{ url: string; area: number }> = [];

  const scan = (node: any) => {
    if (!node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const item of node) scan(item);
      return;
    }
    if (Array.isArray(node.thumbnails)) {
      for (const th of node.thumbnails) {
        if (th?.url) {
          const area = Number(th.width || 0) * Number(th.height || 0);
          candidates.push({ url: String(th.url), area });
        }
      }
    }
    for (const k of Object.keys(node)) {
      if (k !== 'thumbnails') scan(node[k]);
    }
  };

  scan(root?.thumbnail ?? root);
  if (candidates.length === 0) return '';
  candidates.sort((a, b) => b.area - a.area);
  return upgradeYtmImageUrl(candidates[0].url);
}

function findFirstString(root: any, targetKey: string): string {
  if (!root || typeof root !== 'object') return '';
  if (Array.isArray(root)) {
    for (const item of root) {
      const found = findFirstString(item, targetKey);
      if (found) return found;
    }
    return '';
  }
  if (typeof root[targetKey] === 'string' && root[targetKey].trim()) {
    return root[targetKey].trim();
  }
  for (const k of Object.keys(root)) {
    const found = findFirstString(root[k], targetKey);
    if (found) return found;
  }
  return '';
}

function collectObjects(root: any, keyName: string): any[] {
  const out: any[] = [];
  const walk = (node: any) => {
    if (!node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const item of node) walk(item);
      return;
    }
    for (const k of Object.keys(node)) {
      const val = node[k];
      if (k === keyName && val && typeof val === 'object') {
        out.push(val);
      }
      walk(val);
    }
  };
  walk(root);
  return out;
}

function extractRunsMeta(runs: any[]): {
  artist: string;
  artistId?: string;
  album: string;
  albumId?: string;
  year?: string;
  durationSec: number;
  plays?: string;
} {
  const artistNames: string[] = [];
  let artistId: string | undefined;
  let album = '';
  let albumId: string | undefined;
  let year: string | undefined;
  let durationSec = 0;
  let plays: string | undefined;

  for (const run of runs || []) {
    const txt = String(run?.text || '').trim();
    if (!txt || txt === '•' || txt === '·' || txt === ',' || txt === '&') continue;
    const browseEp = run?.navigationEndpoint?.browseEndpoint;
    const browseId = String(browseEp?.browseId || '');
    const pageType = String(
      browseEp?.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType || ''
    );

    if (browseId.startsWith('UC') || pageType.includes('ARTIST')) {
      artistNames.push(txt);
      if (!artistId && browseId) artistId = browseId;
    } else if (browseId.startsWith('MPRE') || browseId.startsWith('OLAK') || pageType.includes('ALBUM')) {
      if (!album) {
        album = txt;
        albumId = browseId || undefined;
      }
    } else if (YEAR_RE.test(txt) && txt.length === 4) {
      year = txt;
    } else if (DURATION_RE.test(txt)) {
      const d = parseDurationText(txt);
      if (d > 0) durationSec = d;
    } else if (/\b(?:plays?|views?|listeners?)\b/i.test(txt)) {
      plays = txt;
    }
  }

  return {
    artist: artistNames.filter((v, i, a) => a.indexOf(v) === i).join(', '),
    artistId,
    album,
    albumId,
    year,
    durationSec,
    plays,
  };
}

function extractArtistFromSubtitle(sub: string): string {
  const parts = sub
    .split(/\s*[•·]\s*/)
    .map((p) => p.trim())
    .filter(Boolean);
  for (const part of parts) {
    const low = part.toLowerCase();
    if (NON_ARTIST_TOKENS.has(low)) continue;
    if (DURATION_RE.test(part)) continue;
    if (/^(?:19|20)\d{2}$/.test(part)) continue;
    if (/\b(?:plays?|views?|listeners?|songs?|tracks?|subscribers?)\b/i.test(part)) continue;
    return part;
  }
  return '';
}

function findDurationInRenderer(renderer: any): number {
  const directFixed = renderer?.fixedColumns?.[0]?.musicResponsiveListItemFixedColumnRenderer?.text;
  const directLen = parseDurationText(getRunsText(directFixed));
  if (directLen > 0) return directLen;

  const lengthText = parseDurationText(getRunsText(renderer?.lengthText));
  if (lengthText > 0) return lengthText;

  let found = 0;
  const walk = (node: any) => {
    if (found > 0 || !node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const item of node) walk(item);
      return;
    }
    if (typeof node.lengthSeconds === 'string' || typeof node.lengthSeconds === 'number') {
      const n = Number(node.lengthSeconds);
      if (n > 0 && n < 86400) {
        found = n;
        return;
      }
    }
    if (typeof node.simpleText === 'string') {
      const d = parseDurationText(node.simpleText);
      if (d > 0) {
        found = d;
        return;
      }
    }
    if (typeof node.text === 'string') {
      const d = parseDurationText(node.text);
      if (d > 0) {
        found = d;
        return;
      }
    }
    for (const k of Object.keys(node)) walk(node[k]);
  };
  walk(renderer);
  return found;
}

export async function getVisitorData(): Promise<string> {
  if (cachedVisitorData && Date.now() - visitorFetchedAt < 25 * 60 * 1000) {
    return cachedVisitorData;
  }
  try {
    const res = await fetch(`${YT_ORIGIN}/sw.js_data`, {
      headers: { 'User-Agent': DESKTOP_UA, Accept: '*/*' },
      signal: AbortSignal.timeout(4000),
    });
    if (res.ok) {
      const text = await res.text();
      const match = text.match(/"(Cg[a-zA-Z0-9_%-]{10,})"/);
      if (match?.[1]) {
        cachedVisitorData = match[1];
        visitorFetchedAt = Date.now();
        return cachedVisitorData;
      }
    }
  } catch {
    // non-fatal
  }
  return cachedVisitorData;
}

function webRemixBody(extra: Record<string, any>, visitorData?: string) {
  const client: Record<string, any> = {
    clientName: 'WEB_REMIX',
    clientVersion: YTM_WEB_REMIX_VERSION,
    hl: 'en',
    gl: 'US',
  };
  if (visitorData) client.visitorData = visitorData;
  return {
    context: { client },
    ...extra,
  };
}

export async function callWebRemix(
  endpoint: 'browse' | 'search' | 'next' | 'music/get_search_suggestions',
  payload: Record<string, any>,
  timeoutMs = 7000
): Promise<any | null> {
  try {
    const visitorData = await getVisitorData();
    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
      Accept: 'application/json',
      Origin: YTM_ORIGIN,
      Referer: `${YTM_ORIGIN}/`,
      'X-Goog-Api-Format-Version': '2',
      'X-YouTube-Client-Name': '67',
      'X-YouTube-Client-Version': YTM_WEB_REMIX_VERSION,
      'User-Agent': MOBILE_UA,
    };
    if (visitorData) headers['X-Goog-Visitor-Id'] = visitorData;

    const res = await fetch(`${YTM_ORIGIN}/youtubei/v1/${endpoint}?prettyPrint=false`, {
      method: 'POST',
      headers,
      body: JSON.stringify(webRemixBody(payload, visitorData)),
      signal: AbortSignal.timeout(timeoutMs),
    });
    if (!res.ok) return null;
    return await res.json();
  } catch {
    return null;
  }
}

type ParsedItem =
  | { kind: 'track'; item: YtmTrack }
  | { kind: 'album'; item: YtmAlbum }
  | { kind: 'artist'; item: YtmArtist }
  | { kind: 'playlist'; item: YtmPlaylist };

function parseResponsiveItem(
  renderer: any,
  opts?: {
    forceVideo?: boolean;
    fallbackAlbum?: string;
    fallbackAlbumId?: string;
    fallbackArtist?: string;
    fallbackArtistId?: string;
    fallbackCover?: string;
    index?: number;
  }
): ParsedItem | null {
  const cols = Array.isArray(renderer?.flexColumns) ? renderer.flexColumns : [];
  const col0Text = getRunsText(cols[0]?.musicResponsiveListItemFlexColumnRenderer?.text);
  const title = (col0Text || getRunsText(renderer?.title)).trim();
  const subObj = cols[1]?.musicResponsiveListItemFlexColumnRenderer?.text;
  const subText = getRunsText(subObj);
  const col2Text = getRunsText(cols[2]?.musicResponsiveListItemFlexColumnRenderer?.text);
  const combinedSub = [subText, col2Text].filter(Boolean).join(' • ');

  const videoId =
    renderer?.playlistItemData?.videoId ||
    findFirstString(renderer?.overlay, 'videoId') ||
    findFirstString(renderer, 'videoId');
  const browseId =
    renderer?.navigationEndpoint?.browseEndpoint?.browseId ||
    findFirstString(renderer, 'browseId');

  const coverUrl = bestThumbnail(renderer) || opts?.fallbackCover || '';
  const runsMeta = extractRunsMeta(subObj?.runs || []);
  const col2Meta = extractRunsMeta(cols[2]?.musicResponsiveListItemFlexColumnRenderer?.text?.runs || []);
  const artist =
    runsMeta.artist ||
    extractArtistFromSubtitle(combinedSub) ||
    opts?.fallbackArtist ||
    '';
  const artistId = runsMeta.artistId || opts?.fallbackArtistId;
  const album = runsMeta.album || col2Meta.album || opts?.fallbackAlbum || title;
  const albumId = runsMeta.albumId || col2Meta.albumId || opts?.fallbackAlbumId;
  const duration = findDurationInRenderer(renderer) || runsMeta.durationSec || col2Meta.durationSec;
  const year = runsMeta.year || combinedSub.match(YEAR_RE)?.[1];
  const explicit = JSON.stringify(renderer?.badges || '').includes('MUSIC_EXPLICIT_BADGE');

  if (videoId && VIDEO_ID_RE.test(videoId)) {
    const cleanTitle = title || 'Untitled';
    const cleanArtist = artist || 'YouTube Music';
    const isVideo =
      typeof opts?.forceVideo === 'boolean'
        ? opts.forceVideo
        : /^video$/i.test(subText.split(/[•·]/)[0]?.trim() || '') || /\bviews?\b/i.test(combinedSub);
    const { genre, mood, language } = inferYtmGenreMood(cleanTitle, cleanArtist, album);

    return {
      kind: 'track',
      item: {
        id: videoId,
        title: cleanTitle,
        artist: cleanArtist,
        artistId,
        album,
        albumId,
        duration: duration > 0 ? duration : 200,
        durationFormatted: formatDurationSec(duration > 0 ? duration : 200),
        coverUrl: coverUrl || upgradeYtmImageUrl(`https://i.ytimg.com/vi/${videoId}/maxresdefault.jpg`),
        audioUrl: '',
        sourceType: 'youtube',
        youtubeId: videoId,
        youtubeIds: [videoId],
        releaseYear: year,
        language,
        hasLyrics: true,
        plays: runsMeta.plays || col2Meta.plays,
        genre,
        mood,
        isVideo,
        explicit,
        trackNumber: typeof opts?.index === 'number' ? opts.index + 1 : undefined,
      },
    };
  }

  if (!browseId || !title) return null;
  const lowType = combinedSub.toLowerCase();

  if (browseId.startsWith('UC') || lowType.includes('artist') || lowType.includes('subscriber')) {
    return {
      kind: 'artist',
      item: {
        id: browseId,
        name: title,
        imageUrl: coverUrl,
        followers: runsMeta.plays || extractArtistFromSubtitle(combinedSub) || 'Artist',
      },
    };
  }

  if (browseId.startsWith('VL') || browseId.startsWith('PL') || browseId.startsWith('RDCLAK') || lowType.includes('playlist')) {
    const countMatch = combinedSub.match(/(\d+)\s+(?:songs?|tracks?)/i);
    return {
      kind: 'playlist',
      item: {
        id: browseId,
        title,
        creator: artist || 'YouTube Music',
        coverUrl,
        trackCount: countMatch ? Number(countMatch[1]) : 0,
        tracks: [],
      },
    };
  }

  if (
    browseId.startsWith('MPRE') ||
    browseId.startsWith('OLAK') ||
    lowType.includes('album') ||
    lowType.includes('single') ||
    lowType.includes('ep')
  ) {
    return {
      kind: 'album',
      item: {
        id: browseId,
        title,
        artist: artist || 'Various Artists',
        artistId,
        coverUrl,
        year,
        albumType: /\bsingle\b/i.test(lowType) ? 'Single' : /\bep\b/i.test(lowType) ? 'EP' : 'Album',
      },
    };
  }

  return null;
}

function parseTwoRowItem(renderer: any): ParsedItem | null {
  const title = getRunsText(renderer?.title).trim();
  if (!title) return null;
  const subObj = renderer?.subtitle;
  const subText = getRunsText(subObj);
  const runsMeta = extractRunsMeta(subObj?.runs || []);
  const coverUrl = bestThumbnail(renderer);
  const videoId =
    renderer?.navigationEndpoint?.watchEndpoint?.videoId ||
    findFirstString(renderer, 'videoId');
  const browseId =
    renderer?.navigationEndpoint?.browseEndpoint?.browseId ||
    findFirstString(renderer, 'browseId');

  if (videoId && VIDEO_ID_RE.test(videoId)) {
    const artist = runsMeta.artist || extractArtistFromSubtitle(subText) || 'YouTube Music';
    const { genre, mood, language } = inferYtmGenreMood(title, artist);
    const isVideo = /\bvideo\b|\bviews?\b/i.test(subText);
    return {
      kind: 'track',
      item: {
        id: videoId,
        title,
        artist,
        artistId: runsMeta.artistId,
        album: runsMeta.album || title,
        albumId: runsMeta.albumId,
        duration: runsMeta.durationSec || 200,
        durationFormatted: formatDurationSec(runsMeta.durationSec || 200),
        coverUrl: coverUrl || upgradeYtmImageUrl(`https://i.ytimg.com/vi/${videoId}/maxresdefault.jpg`),
        audioUrl: '',
        sourceType: 'youtube',
        youtubeId: videoId,
        youtubeIds: [videoId],
        language,
        hasLyrics: true,
        genre,
        mood,
        isVideo,
      },
    };
  }

  if (!browseId) return null;
  const artist = runsMeta.artist || extractArtistFromSubtitle(subText);
  const lowSub = subText.toLowerCase();

  if (browseId.startsWith('UC') || lowSub.includes('artist') || lowSub.includes('subscriber')) {
    return {
      kind: 'artist',
      item: {
        id: browseId,
        name: title,
        imageUrl: coverUrl,
        followers: subText || 'Artist',
      },
    };
  }

  if (browseId.startsWith('VL') || browseId.startsWith('PL') || browseId.startsWith('RDCLAK') || lowSub.includes('playlist')) {
    return {
      kind: 'playlist',
      item: {
        id: browseId,
        title,
        creator: artist || 'YouTube Music',
        coverUrl,
        trackCount: 0,
        tracks: [],
      },
    };
  }

  if (browseId.startsWith('MPRE') || browseId.startsWith('OLAK') || lowSub.includes('album') || lowSub.includes('single') || lowSub.includes('ep')) {
    return {
      kind: 'album',
      item: {
        id: browseId,
        title,
        artist: artist || subText || 'Various Artists',
        artistId: runsMeta.artistId,
        coverUrl,
        year: subText.match(YEAR_RE)?.[1],
        albumType: /\bsingle\b/i.test(lowSub) ? 'Single' : /\bep\b/i.test(lowSub) ? 'EP' : 'Album',
      },
    };
  }

  return null;
}

function parseCardShelf(card: any): ParsedItem | null {
  const title = getRunsText(card?.title).trim();
  if (!title) return null;
  const subObj = card?.subtitle;
  const subText = getRunsText(subObj);
  const runsMeta = extractRunsMeta(subObj?.runs || []);
  const coverUrl = bestThumbnail(card);
  const videoId =
    card?.onTap?.watchEndpoint?.videoId ||
    findFirstString(card, 'videoId');
  const browseId =
    card?.onTap?.browseEndpoint?.browseId ||
    findFirstString(card, 'browseId');

  if (videoId && VIDEO_ID_RE.test(videoId)) {
    const artist = runsMeta.artist || extractArtistFromSubtitle(subText) || 'YouTube Music';
    const { genre, mood, language } = inferYtmGenreMood(title, artist, runsMeta.album);
    const dur = findDurationInRenderer(card) || runsMeta.durationSec;
    return {
      kind: 'track',
      item: {
        id: videoId,
        title,
        artist,
        artistId: runsMeta.artistId,
        album: runsMeta.album || title,
        albumId: runsMeta.albumId,
        duration: dur > 0 ? dur : 200,
        durationFormatted: formatDurationSec(dur > 0 ? dur : 200),
        coverUrl: coverUrl || upgradeYtmImageUrl(`https://i.ytimg.com/vi/${videoId}/maxresdefault.jpg`),
        audioUrl: '',
        sourceType: 'youtube',
        youtubeId: videoId,
        youtubeIds: [videoId],
        releaseYear: runsMeta.year,
        language,
        hasLyrics: true,
        genre,
        mood,
        isVideo: /^video$/i.test(subText.split(/[•·]/)[0]?.trim() || ''),
      },
    };
  }

  if (!browseId) return null;
  const artist = runsMeta.artist || extractArtistFromSubtitle(subText);
  if (browseId.startsWith('UC') || /\bartist\b/i.test(subText)) {
    return {
      kind: 'artist',
      item: { id: browseId, name: title, imageUrl: coverUrl, followers: subText || 'Artist' },
    };
  }
  if (browseId.startsWith('VL') || browseId.startsWith('PL') || browseId.startsWith('RDCLAK') || /\bplaylist\b/i.test(subText)) {
    return {
      kind: 'playlist',
      item: { id: browseId, title, creator: artist || 'YouTube Music', coverUrl, trackCount: 0, tracks: [] },
    };
  }
  return {
    kind: 'album',
    item: {
      id: browseId,
      title,
      artist: artist || 'Various Artists',
      artistId: runsMeta.artistId,
      coverUrl,
      year: runsMeta.year,
    },
  };
}

function mergeTracks(existing: YtmTrack, incoming: YtmTrack): YtmTrack {
  const dur = existing.duration > 0 && existing.duration !== 200 ? existing.duration : incoming.duration;
  return {
    ...existing,
    artist: existing.artist && existing.artist !== 'YouTube Music' ? existing.artist : incoming.artist,
    artistId: existing.artistId || incoming.artistId,
    album: existing.album && existing.album !== existing.title ? existing.album : incoming.album,
    albumId: existing.albumId || incoming.albumId,
    duration: dur,
    durationFormatted: formatDurationSec(dur),
    coverUrl: existing.coverUrl || incoming.coverUrl,
    releaseYear: existing.releaseYear || incoming.releaseYear,
    explicit: existing.explicit || incoming.explicit,
    isVideo: existing.isVideo || incoming.isVideo,
  };
}

export async function searchYtm(query: string): Promise<{
  query: string;
  songs: YtmTrack[];
  videos: YtmTrack[];
  albums: YtmAlbum[];
  artists: YtmArtist[];
  playlists: YtmPlaylist[];
}> {
  const clean = query.trim();
  if (!clean) {
    return { query: clean, songs: [], videos: [], albums: [], artists: [], playlists: [] };
  }

  const [allRoot, songsRoot, videosRoot, albumsRoot, artistsRoot, playlistsRoot] = await Promise.all([
    callWebRemix('search', { query: clean }),
    callWebRemix('search', { query: clean, params: YTM_PARAMS.SONGS }),
    callWebRemix('search', { query: clean, params: YTM_PARAMS.VIDEOS }),
    callWebRemix('search', { query: clean, params: YTM_PARAMS.ALBUMS }),
    callWebRemix('search', { query: clean, params: YTM_PARAMS.ARTISTS }),
    callWebRemix('search', { query: clean, params: YTM_PARAMS.PLAYLISTS }),
  ]);

  const songsMap = new Map<string, YtmTrack>();
  const videosMap = new Map<string, YtmTrack>();
  const albumsMap = new Map<string, YtmAlbum>();
  const artistsMap = new Map<string, YtmArtist>();
  const playlistsMap = new Map<string, YtmPlaylist>();

  const upsertTrack = (map: Map<string, YtmTrack>, tr: YtmTrack) => {
    const prev = map.get(tr.id);
    map.set(tr.id, prev ? mergeTracks(prev, tr) : tr);
  };

  if (songsRoot) {
    for (const r of collectObjects(songsRoot, 'musicResponsiveListItemRenderer')) {
      const p = parseResponsiveItem(r, { forceVideo: false });
      if (p?.kind === 'track') upsertTrack(songsMap, p.item);
    }
  }

  if (videosRoot) {
    for (const r of collectObjects(videosRoot, 'musicResponsiveListItemRenderer')) {
      const p = parseResponsiveItem(r, { forceVideo: true });
      if (p?.kind === 'track') upsertTrack(videosMap, p.item);
    }
  }

  if (albumsRoot) {
    for (const r of collectObjects(albumsRoot, 'musicResponsiveListItemRenderer')) {
      const p = parseResponsiveItem(r);
      if (p?.kind === 'album' && !albumsMap.has(p.item.id)) albumsMap.set(p.item.id, p.item);
    }
  }

  if (artistsRoot) {
    for (const r of collectObjects(artistsRoot, 'musicResponsiveListItemRenderer')) {
      const p = parseResponsiveItem(r);
      if (p?.kind === 'artist' && !artistsMap.has(p.item.id)) artistsMap.set(p.item.id, p.item);
    }
  }

  if (playlistsRoot) {
    for (const r of collectObjects(playlistsRoot, 'musicResponsiveListItemRenderer')) {
      const p = parseResponsiveItem(r);
      if (p?.kind === 'playlist' && !playlistsMap.has(p.item.id)) playlistsMap.set(p.item.id, p.item);
    }
  }

  if (allRoot) {
    for (const card of collectObjects(allRoot, 'musicCardShelfRenderer')) {
      const p = parseCardShelf(card);
      if (!p) continue;
      if (p.kind === 'track') {
        if (p.item.isVideo) upsertTrack(videosMap, p.item);
        else upsertTrack(songsMap, p.item);
      } else if (p.kind === 'album' && !albumsMap.has(p.item.id)) {
        albumsMap.set(p.item.id, p.item);
      } else if (p.kind === 'artist' && !artistsMap.has(p.item.id)) {
        artistsMap.set(p.item.id, p.item);
      } else if (p.kind === 'playlist' && !playlistsMap.has(p.item.id)) {
        playlistsMap.set(p.item.id, p.item);
      }
    }

    for (const r of collectObjects(allRoot, 'musicResponsiveListItemRenderer')) {
      const p = parseResponsiveItem(r);
      if (!p) continue;
      if (p.kind === 'track') {
        if (p.item.isVideo) upsertTrack(videosMap, p.item);
        else upsertTrack(songsMap, p.item);
      } else if (p.kind === 'album' && !albumsMap.has(p.item.id)) {
        albumsMap.set(p.item.id, p.item);
      } else if (p.kind === 'artist' && !artistsMap.has(p.item.id)) {
        artistsMap.set(p.item.id, p.item);
      } else if (p.kind === 'playlist' && !playlistsMap.has(p.item.id)) {
        playlistsMap.set(p.item.id, p.item);
      }
    }
  }

  return {
    query: clean,
    songs: Array.from(songsMap.values()).slice(0, 30),
    videos: Array.from(videosMap.values()).slice(0, 24),
    albums: Array.from(albumsMap.values()).slice(0, 24),
    artists: Array.from(artistsMap.values()).slice(0, 16),
    playlists: Array.from(playlistsMap.values()).slice(0, 20),
  };
}

export async function getYtmSuggestions(query: string): Promise<{
  queries: string[];
  recommendedTracks: YtmTrack[];
}> {
  const clean = query.trim();
  if (clean.length < 2) return { queries: [], recommendedTracks: [] };
  const root = await callWebRemix('music/get_search_suggestions', { input: clean }, 4500);
  if (!root) return { queries: [], recommendedTracks: [] };

  const queries: string[] = [];
  const recommendedTracks: YtmTrack[] = [];

  for (const s of collectObjects(root, 'searchSuggestionRenderer')) {
    const val = getRunsText(s?.suggestion).trim();
    if (val && !queries.includes(val)) queries.push(val);
  }
  for (const r of collectObjects(root, 'musicResponsiveListItemRenderer')) {
    const p = parseResponsiveItem(r);
    if (p?.kind === 'track') recommendedTracks.push(p.item);
  }

  return { queries: queries.slice(0, 10), recommendedTracks: recommendedTracks.slice(0, 8) };
}

export async function getYtmHomeFeed(): Promise<{
  trendingSongs: YtmTrack[];
  featuredAlbums: YtmAlbum[];
  popularArtists: YtmArtist[];
  playlists: YtmPlaylist[];
  genres: Array<{ id: string; name: string; color: string; query: string }>;
  recentlyPlayed: YtmTrack[];
}> {
  const [homeRoot, chartsRoot, exploreRoot, seedHits] = await Promise.all([
    callWebRemix('browse', { browseId: 'FEmusic_home' }),
    callWebRemix('browse', { browseId: 'FEmusic_charts' }),
    callWebRemix('browse', { browseId: 'FEmusic_explore' }),
    searchYtm('top hits global trending songs'),
  ]);

  const songsMap = new Map<string, YtmTrack>();
  const albumsMap = new Map<string, YtmAlbum>();
  const artistsMap = new Map<string, YtmArtist>();
  const playlistsMap = new Map<string, YtmPlaylist>();

  const ingestRoot = (root: any) => {
    if (!root) return;
    for (const r of collectObjects(root, 'musicResponsiveListItemRenderer')) {
      const p = parseResponsiveItem(r);
      if (!p) continue;
      if (p.kind === 'track' && !songsMap.has(p.item.id)) songsMap.set(p.item.id, p.item);
      else if (p.kind === 'album' && !albumsMap.has(p.item.id)) albumsMap.set(p.item.id, p.item);
      else if (p.kind === 'artist' && !artistsMap.has(p.item.id)) artistsMap.set(p.item.id, p.item);
      else if (p.kind === 'playlist' && !playlistsMap.has(p.item.id)) playlistsMap.set(p.item.id, p.item);
    }
    for (const r of collectObjects(root, 'musicTwoRowItemRenderer')) {
      const p = parseTwoRowItem(r);
      if (!p) continue;
      if (p.kind === 'track' && !songsMap.has(p.item.id)) songsMap.set(p.item.id, p.item);
      else if (p.kind === 'album' && !albumsMap.has(p.item.id)) albumsMap.set(p.item.id, p.item);
      else if (p.kind === 'artist' && !artistsMap.has(p.item.id)) artistsMap.set(p.item.id, p.item);
      else if (p.kind === 'playlist' && !playlistsMap.has(p.item.id)) playlistsMap.set(p.item.id, p.item);
    }
  };

  ingestRoot(homeRoot);
  ingestRoot(chartsRoot);
  ingestRoot(exploreRoot);

  for (const s of seedHits.songs) if (!songsMap.has(s.id)) songsMap.set(s.id, s);
  for (const a of seedHits.albums) if (!albumsMap.has(a.id)) albumsMap.set(a.id, a);
  for (const ar of seedHits.artists) if (!artistsMap.has(ar.id)) artistsMap.set(ar.id, ar);
  for (const pl of seedHits.playlists) if (!playlistsMap.has(pl.id)) playlistsMap.set(pl.id, pl);

  // If few albums or artists came back from home shelves, fetch dedicated YTM popular artists & albums
  if (artistsMap.size < 6 || albumsMap.size < 6) {
    const [artSearch, albSearch] = await Promise.all([
      artistsMap.size < 6 ? searchYtm('The Weeknd Arijit Singh Taylor Swift Sabrina Carpenter Billie Eilish') : Promise.resolve(null),
      albumsMap.size < 6 ? searchYtm('Popular Music Albums 2025') : Promise.resolve(null),
    ]);
    if (artSearch) {
      for (const ar of artSearch.artists) if (!artistsMap.has(ar.id)) artistsMap.set(ar.id, ar);
    }
    if (albSearch) {
      for (const al of albSearch.albums) if (!albumsMap.has(al.id)) albumsMap.set(al.id, al);
    }
  }

  const trendingSongs = Array.from(songsMap.values()).slice(0, 24);
  const featuredAlbums = Array.from(albumsMap.values()).slice(0, 12);
  const popularArtists = Array.from(artistsMap.values()).slice(0, 12);
  const playlists = Array.from(playlistsMap.values()).slice(0, 14);

  return {
    trendingSongs,
    featuredAlbums,
    popularArtists,
    playlists,
    genres: [
      { id: 'pop', name: 'Pop', color: 'from-violet-600 to-indigo-800', query: 'pop hits' },
      { id: 'bollywood', name: 'Hindi', color: 'from-rose-600 to-amber-700', query: 'hindi top songs' },
      { id: 'hiphop', name: 'Hip-Hop', color: 'from-emerald-600 to-teal-800', query: 'hip hop hits' },
      { id: 'lofi', name: 'Chill & Lo-Fi', color: 'from-indigo-600 to-purple-900', query: 'lofi chill beats' },
      { id: 'punjabi', name: 'Punjabi', color: 'from-amber-600 to-orange-800', query: 'punjabi hits' },
      { id: 'rock', name: 'Rock', color: 'from-fuchsia-700 to-purple-900', query: 'rock classics' },
      { id: 'rnb', name: 'R&B', color: 'from-cyan-600 to-blue-800', query: 'r&b soul hits' },
      { id: 'phonk', name: 'Phonk', color: 'from-zinc-700 to-neutral-900', query: 'phonk hits' },
    ],
    recentlyPlayed: trendingSongs.slice(0, 10),
  };
}

export async function getYtmAlbumDetails(id: string, titleHint = '', artistHint = ''): Promise<YtmAlbum | null> {
  let browseId = id.trim();
  if (!browseId.startsWith('MPRE') && !browseId.startsWith('OLAK') && (titleHint || artistHint)) {
    const found = await searchYtm(`${titleHint} ${artistHint}`.trim());
    if (found.albums[0]?.id) browseId = found.albums[0].id;
  }

  const root = await callWebRemix('browse', { browseId });
  if (!root) {
    if (titleHint || artistHint) {
      const found = await searchYtm(`${titleHint} ${artistHint}`.trim());
      return {
        id: browseId,
        title: titleHint || 'Album',
        artist: artistHint || 'Artist',
        coverUrl: found.songs[0]?.coverUrl || '',
        songCount: found.songs.length,
        songs: found.songs,
      };
    }
    return null;
  }

  const header =
    collectObjects(root, 'musicResponsiveHeaderRenderer')[0] ||
    collectObjects(root, 'musicDetailHeaderRenderer')[0];
  const title = getRunsText(header?.title).trim() || titleHint || 'Album';
  const strapMeta = extractRunsMeta(header?.straplineTextOne?.runs || header?.subtitle?.runs || []);
  const artist =
    strapMeta.artist ||
    getRunsText(header?.straplineTextOne).trim() ||
    extractArtistFromSubtitle(getRunsText(header?.subtitle)) ||
    artistHint ||
    'Artist';
  const coverUrl = bestThumbnail(header) || bestThumbnail(root);
  const year = getRunsText(header?.subtitle).match(YEAR_RE)?.[1];

  const tracks: YtmTrack[] = [];
  const seenIds = new Set<string>();
  const rows = collectObjects(root, 'musicResponsiveListItemRenderer');
  rows.forEach((r, idx) => {
    const parsed = parseResponsiveItem(r, {
      forceVideo: false,
      fallbackAlbum: title,
      fallbackAlbumId: browseId,
      fallbackArtist: artist,
      fallbackArtistId: strapMeta.artistId,
      fallbackCover: coverUrl,
      index: idx,
    });
    if (parsed?.kind === 'track' && !seenIds.has(parsed.item.id)) {
      seenIds.add(parsed.item.id);
      tracks.push(parsed.item);
    }
  });

  return {
    id: browseId,
    title,
    artist,
    artistId: strapMeta.artistId,
    coverUrl: coverUrl || tracks[0]?.coverUrl || '',
    year,
    songCount: tracks.length,
    genre: tracks[0]?.genre,
    songs: tracks,
  };
}

export async function getYtmPlaylistDetails(id: string): Promise<YtmPlaylist | null> {
  const cleanId = id.trim();
  const browseId =
    cleanId.startsWith('VL') || cleanId.startsWith('MPRE') || cleanId.startsWith('FEmusic')
      ? cleanId
      : cleanId.startsWith('PL') || cleanId.startsWith('RD') || cleanId.startsWith('OLAK')
      ? `VL${cleanId}`
      : cleanId;

  const root = await callWebRemix('browse', { browseId });
  if (!root) return null;

  const header =
    collectObjects(root, 'musicResponsiveHeaderRenderer')[0] ||
    collectObjects(root, 'musicDetailHeaderRenderer')[0];
  const title = getRunsText(header?.title).trim() || 'Playlist';
  const creator =
    getRunsText(header?.straplineTextOne).trim() ||
    extractArtistFromSubtitle(getRunsText(header?.subtitle)) ||
    'YouTube Music';
  const description = getRunsText(header?.description?.musicDescriptionShelfRenderer?.description).trim();
  const coverUrl = bestThumbnail(header) || bestThumbnail(root);

  const tracks: YtmTrack[] = [];
  const seenIds = new Set<string>();
  collectObjects(root, 'musicResponsiveListItemRenderer').forEach((r, idx) => {
    const parsed = parseResponsiveItem(r, {
      fallbackCover: coverUrl,
      index: idx,
    });
    if (parsed?.kind === 'track' && !seenIds.has(parsed.item.id)) {
      seenIds.add(parsed.item.id);
      tracks.push(parsed.item);
    }
  });

  const totalSec = tracks.reduce((sum, t) => sum + (t.duration || 0), 0);

  return {
    id: cleanId,
    title,
    creator,
    description,
    coverUrl: coverUrl || tracks[0]?.coverUrl || '',
    trackCount: tracks.length,
    durationFormatted: formatDurationSec(totalSec),
    tracks,
    isAlbum: cleanId.startsWith('MPRE') || cleanId.startsWith('OLAK'),
  };
}

export async function getYtmArtistDetails(id: string, nameHint = ''): Promise<YtmArtist | null> {
  let browseId = id.trim().replace(/^name:/, '');
  if (!browseId.startsWith('UC') && (nameHint || browseId)) {
    const q = nameHint || browseId;
    const found = await searchYtm(q);
    const matched =
      found.artists.find((a) => normalizeText(a.name) === normalizeText(q)) || found.artists[0];
    if (matched?.id) browseId = matched.id;
  }

  if (!browseId.startsWith('UC')) {
    const q = nameHint || browseId;
    const found = await searchYtm(q);
    return {
      id: browseId || q,
      name: q,
      imageUrl: found.artists[0]?.imageUrl || found.songs[0]?.coverUrl || '',
      followers: 'YouTube Music Artist',
      popularTracks: found.songs.slice(0, 20),
      albums: found.albums.slice(0, 16),
    };
  }

  const root = await callWebRemix('browse', { browseId });
  if (!root) return null;

  const header =
    collectObjects(root, 'musicImmersiveHeaderRenderer')[0] ||
    collectObjects(root, 'musicVisualHeaderRenderer')[0] ||
    collectObjects(root, 'musicHeaderRenderer')[0];
  const name = getRunsText(header?.title).trim() || nameHint || 'Artist';
  const imageUrl = bestThumbnail(header) || bestThumbnail(root);
  const followers =
    getRunsText(header?.subscriptionButton?.subscribeButtonRenderer?.longSubscriberCountText).trim() ||
    getRunsText(header?.subscriptionButton?.subscribeButtonRenderer?.subscriberCountText).trim() ||
    'Artist';
  const bio = getRunsText(header?.description).trim();

  const popularTracks: YtmTrack[] = [];
  const seenTracks = new Set<string>();
  for (const r of collectObjects(root, 'musicResponsiveListItemRenderer')) {
    const p = parseResponsiveItem(r, { fallbackArtist: name, fallbackArtistId: browseId });
    if (p?.kind === 'track' && !seenTracks.has(p.item.id)) {
      seenTracks.add(p.item.id);
      popularTracks.push(p.item);
    }
  }

  const albums: YtmAlbum[] = [];
  const seenAlbums = new Set<string>();
  for (const r of collectObjects(root, 'musicTwoRowItemRenderer')) {
    const p = parseTwoRowItem(r);
    if (p?.kind === 'album' && !seenAlbums.has(p.item.id)) {
      seenAlbums.add(p.item.id);
      albums.push({ ...p.item, artist: p.item.artist || name, artistId: browseId });
    }
  }

  return {
    id: browseId,
    name,
    imageUrl: imageUrl || popularTracks[0]?.coverUrl || '',
    followers,
    monthlyListeners: followers,
    bio,
    popularTracks: popularTracks.slice(0, 25),
    albums: albums.slice(0, 20),
  };
}

function normalizeYtmSongKey(title?: string, artist?: string): string {
  const cleanTitle = (title || '')
    .toLowerCase()
    .replace(/\s*[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?|visualizer|mv)|lyric(?:s)?\s*(?:video)?|full\s*(?:song|video|audio)|hd|4k|8k|remaster(?:ed)?|feat\.?|ft\.?|from\s+["']?[^)\]]*)[^)\]]*[\)\]]/gi, '')
    .replace(/\s*(?:[-–—|]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?)|lyric(?:s)?\s*video|full\s*(?:song|video|audio)|from\s+.+|remaster(?:ed)?|radio\s*edit|single\s*version|live\s*version|acoustic\s*version).*)$/gi, '')
    .replace(/\s+(?:feat\.?|ft\.?)\s+.+$/gi, '')
    .replace(/[^a-z0-9]/g, '');
  const primaryArtist = (artist || '')
    .toLowerCase()
    .split(/[,&|/]|feat\.?|ft\.?/i)[0]
    ?.replace(/[^a-z0-9]/g, '') || '';
  if (!cleanTitle) return '';
  return `${cleanTitle}::${primaryArtist}`;
}

export async function getYtmAutomixRadio(params: {
  videoId?: string;
  title?: string;
  artist?: string;
  excludeIds?: string[];
  excludeKeys?: string[];
}): Promise<{ genre: string; mood: string; language: string; tracks: YtmTrack[] }> {
  const excludeSet = new Set(params.excludeIds || []);
  const excludeKeySet = new Set((params.excludeKeys || []).filter(Boolean));
  const seedKey = normalizeYtmSongKey(params.title, params.artist);
  if (seedKey) excludeKeySet.add(seedKey);
  let seedVideoId = params.videoId && VIDEO_ID_RE.test(params.videoId) ? params.videoId : '';

  if (!seedVideoId && (params.title || params.artist)) {
    const found = await searchYtm(`${params.title || ''} ${params.artist || ''}`.trim());
    seedVideoId = found.songs[0]?.youtubeId || found.videos[0]?.youtubeId || '';
  }

  const genreInfo = inferYtmGenreMood(params.title || '', params.artist || '');
  if (!seedVideoId) {
    return { ...genreInfo, tracks: [] };
  }
  excludeSet.add(seedVideoId);

  const initial = await callWebRemix('next', {
    videoId: seedVideoId,
    playlistId: `RDAMVM${seedVideoId}`,
    params: 'wAEB',
    enablePersistentPlaylistPanel: true,
    isAudioOnly: true,
  });

  const tracks: YtmTrack[] = [];
  const seen = new Set<string>();
  const seenKeys = new Set<string>(excludeKeySet);

  const parsePanelRoot = (root: any) => {
    for (const r of collectObjects(root, 'playlistPanelVideoRenderer')) {
      const vid = String(r?.videoId || '').trim();
      if (!VIDEO_ID_RE.test(vid) || excludeSet.has(vid) || seen.has(vid)) continue;
      const title = getRunsText(r?.title).trim();
      if (!title) continue;
      const byline = r?.longBylineText || r?.shortBylineText;
      const meta = extractRunsMeta(byline?.runs || []);
      const artist = meta.artist || extractArtistFromSubtitle(getRunsText(byline)) || 'YouTube Music';
      const songKey = normalizeYtmSongKey(title, artist);
      if (songKey && seenKeys.has(songKey)) continue;
      seen.add(vid);
      if (songKey) seenKeys.add(songKey);
      const dur = parseDurationText(getRunsText(r?.lengthText)) || 200;
      const { genre, mood, language } = inferYtmGenreMood(title, artist, meta.album);
      tracks.push({
        id: vid,
        title,
        artist,
        artistId: meta.artistId,
        album: meta.album || title,
        albumId: meta.albumId,
        duration: dur,
        durationFormatted: formatDurationSec(dur),
        coverUrl: bestThumbnail(r) || upgradeYtmImageUrl(`https://i.ytimg.com/vi/${vid}/maxresdefault.jpg`),
        audioUrl: '',
        sourceType: 'youtube',
        youtubeId: vid,
        youtubeIds: [vid],
        releaseYear: meta.year,
        language,
        hasLyrics: true,
        genre,
        mood,
      });
    }
  };

  if (initial) {
    parsePanelRoot(initial);
    if (tracks.length < 4) {
      const automixEp = collectObjects(initial, 'automixPreviewVideoRenderer')[0]?.content?.automixPlaylistVideoRenderer?.navigationEndpoint?.watchEndpoint;
      if (automixEp?.playlistId || automixEp?.videoId) {
        const autoRoot = await callWebRemix('next', {
          videoId: automixEp.videoId || seedVideoId,
          playlistId: automixEp.playlistId,
          params: automixEp.params,
          enablePersistentPlaylistPanel: true,
          isAudioOnly: true,
        });
        if (autoRoot) parsePanelRoot(autoRoot);
      }
    }
  }

  return {
    ...genreInfo,
    tracks: tracks.slice(0, 18),
  };
}

export async function getYtmLyricsText(videoId: string): Promise<string | null> {
  if (!VIDEO_ID_RE.test(videoId)) return null;
  const nextRoot = await callWebRemix('next', { videoId, isAudioOnly: true }, 5000);
  if (!nextRoot) return null;

  let lyricsBrowseId = '';
  for (const tab of collectObjects(nextRoot, 'tabRenderer')) {
    const title = String(tab?.title || '').toLowerCase();
    const bid = tab?.endpoint?.browseEndpoint?.browseId;
    if (title.includes('lyric') && bid) {
      lyricsBrowseId = bid;
      break;
    }
  }
  if (!lyricsBrowseId) return null;

  const browseRoot = await callWebRemix('browse', { browseId: lyricsBrowseId }, 5000);
  if (!browseRoot) return null;
  const shelf = collectObjects(browseRoot, 'musicDescriptionShelfRenderer')[0];
  const txt = getRunsText(shelf?.description).trim();
  return txt || null;
}
