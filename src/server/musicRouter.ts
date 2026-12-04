import { Router, Request, Response } from 'express';
import CryptoJS from 'crypto-js';

export const musicRouter = Router();

const SAAVN_BASE = 'https://www.jiosaavn.com/api.php';
const DEFAULT_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36';

// Decrypt JioSaavn encrypted_media_url using standard DES-ECB with key '38346591'
function decryptMediaUrl(encUrl: string | undefined): { url320: string; url160: string; url96: string } | null {
  if (!encUrl) return null;
  try {
    const key = CryptoJS.enc.Utf8.parse('38346591');
    const decrypted = CryptoJS.DES.decrypt(encUrl, key, {
      mode: CryptoJS.mode.ECB,
      padding: CryptoJS.pad.Pkcs7,
    });
    const rawUrl = decrypted.toString(CryptoJS.enc.Utf8);
    if (!rawUrl || !rawUrl.startsWith('http')) return null;

    const url320 = rawUrl.replace(/_96\.mp4|_160\.mp4/, '_320.mp4');
    const url160 = rawUrl.replace(/_96\.mp4|_320\.mp4/, '_160.mp4');
    const url96 = rawUrl.replace(/_160\.mp4|_320\.mp4/, '_96.mp4');

    return { url320, url160, url96 };
  } catch (err) {
    console.warn('[MusicRouter] Decryption error:', err);
    return null;
  }
}

function cleanHtmlEntities(str: string | undefined): string {
  if (!str) return '';
  return str
    .replace(/&quot;/g, '"')
    .replace(/&amp;/g, '&')
    .replace(/&#039;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .trim();
}

function getHighResImage(url: string | undefined): string {
  if (!url) return '';
  return url
    .replace(/50x50\.jpg|150x150\.jpg/, '500x500.jpg')
    .replace('100x100bb.jpg', '600x600bb.jpg');
}

function formatDuration(sec: number): string {
  if (!sec || isNaN(sec)) return '0:00';
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${s < 10 ? '0' : ''}${s}`;
}

function normalizeForMatch(str: string): string {
  return (str || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[\u2018\u2019\u02BC`]/g, "'")
    .replace(/[\u201C\u201D]/g, '"')
    .toLowerCase()
    .trim();
}

const EDITION_TAG_RE =
  /\((?:feat\.?|ft\.?|with|remaster(?:ed)?|from\s+"[^"]*"|from\s+'[^']*'|deluxe|bonus|explicit|clean|single\s+version|album\s+version|radio\s+edit|on\s+vacation\s+version|sped\s+up|slowed(?:\s*\+\s*reverb|\s+and\s+reverb)?|reverb|lofi(?:\s+flip)?|nightcore|8d(?:\s+audio)?|acoustic(?:\s+version)?|live(?:\s+at[^)]*)?|instrumental|karaoke|melody\s+karaoke(?:\s+version)?|originally\s+perfo?rmed\s+by[^)]*|dance\s+mix|remix|piano\s+version)[^)]*\)/gi;

const EDITION_BRACKET_RE =
  /\[(?:remaster(?:ed)?|explicit|clean|official(?:\s+(?:audio|video|music\s+video|lyric\s+video))?|lyric(?:s|\s+video)?|audio|hd|4k|feat\.?[^\]]*|slowed[^\]]*|sped\s+up[^\]]*)[^\]]*\]/gi;

function stripTrackSuffixes(title: string): string {
  return title
    .replace(EDITION_TAG_RE, '')
    .replace(EDITION_BRACKET_RE, '')
    .replace(
      /\s+-\s+(?:remaster(?:ed)?\s*\d*|single\s*version|radio\s*edit|from\s+"[^"]*"|live.*|acoustic.*)$/i,
      ''
    )
    .replace(/\s{2,}/g, ' ')
    .trim();
}

const SPAM_COVER_PATTERN =
  /\b(sped\s*up|slowed|reverb|karaoke|originally\s+perfo?rmed|tribute\s+to|8-?bit|16-?bit|arcade\s+player|backing\s+business|zzang|melody\s+karaoke|piano\s+version|piano\s+instrumental|piano\s+lullaby|hardstyle|nightcore|stutter\s+techno|techno|lofi\s+cover|lofi\s+flip|covers\s+unplugged|covers\s+culture|cover\s+songs\s+collective|made\s+famous\s+by|chill\s+darling|atlantic\s+notes|fitness\s+remix|ringtone|8d\s+audio|8d\s+tunes|soundalike|instrumental\s+version)\b/i;

function isSpamCoverOrKaraoke(title: string, artist: string, album: string): boolean {
  return SPAM_COVER_PATTERN.test(`${title} ${artist} ${album}`);
}

function inferLanguage(rawLang: string | undefined, artist: string, title: string, album: string, rawGenre?: string): string {
  if (rawLang && rawLang.trim()) {
    const l = rawLang.trim();
    return l.charAt(0).toUpperCase() + l.slice(1).toLowerCase();
  }
  const meta = `${artist} ${title} ${album} ${rawGenre || ''}`.toLowerCase();
  if (/bollywood|indian|hindi|filmi|arijit|pritam|shreya|jubin|mithoon|atif|vishal|neha kakkar|t-series|aashiqui|brahmastra/.test(meta)) {
    return 'Hindi';
  }
  if (/punjabi|bhangra|diljit|ap dhillon|karan aujla|sidhu|shubh/.test(meta)) {
    return 'Punjabi';
  }
  if (/tamil|kollywood|anirudh|ilayaraja|yuvan/.test(meta)) {
    return 'Tamil';
  }
  if (/telugu|tollywood|thaman|devi sri/.test(meta)) {
    return 'Telugu';
  }
  if (/k-?pop|korean|bts|blackpink|newjeans|stray kids|seventeen|jung kook/.test(meta)) {
    return 'Korean';
  }
  if (/latin|reggaeton|bad bunny|karol g|shakira|peso pluma/.test(meta)) {
    return 'Spanish';
  }
  return 'English';
}

function detectGenreAndMood(input: {
  title: string;
  artist: string;
  album: string;
  language?: string;
  rawGenre?: string;
}): { genre: string; mood: string } {
  const titleL = normalizeForMatch(input.title);
  const artistL = normalizeForMatch(input.artist);
  const albumL = normalizeForMatch(input.album);
  const langL = normalizeForMatch(input.language || '');
  const rawGenreL = normalizeForMatch(input.rawGenre || '');
  const combined = `${titleL} ${artistL} ${albumL} ${rawGenreL}`;

  let genre = 'Pop';

  if (/lofi|lo-fi|chillhop|study beats/.test(combined)) {
    genre = 'Lo-Fi';
  } else if (/sufi|qawwali|devotional|bhajan|gurbani|spiritual/.test(combined)) {
    genre = 'Sufi & Soul';
  } else if (/punjabi|bhangra|diljit|ap dhillon|karan aujla|sidhu moose|shubh|guru randhawa|hardy sandhu/.test(combined) || langL === 'punjabi') {
    genre = 'Punjabi';
  } else if (
    /bollywood|filmi|indian pop|hindi|arijit singh|pritam|shreya ghoshal|sonu nigam|a\.r\. rahman|ar rahman|mithoon|vishal-shekhar|sachin-jigar|jubin nautiyal|atif aslam|kk\b|darshan raval|arman malik|sachet/.test(
      combined
    ) ||
    langL === 'hindi'
  ) {
    genre = 'Bollywood';
  } else if (/k-?pop|bts|blackpink|newjeans|jung kook|stray kids|twice|aespa/.test(combined)) {
    genre = 'K-Pop';
  } else if (/latin|reggaeton|urbano|bad bunny|j balvin|karol g|shakira|feid/.test(combined)) {
    genre = 'Latin';
  } else if (
    /hip-?hop|rap|trap|kendrick lamar|drake|kanye|travis scott|eminem|metro boomin|j\. cole|21 savage|snoop dogg|future|badshah|divine|raftaar|kr\$na/.test(
      combined
    )
  ) {
    genre = 'Hip-Hop';
  } else if (/r&b|soul|the weeknd|sza|frank ocean|khalid|daniel caesar|h\.e\.r\.|usher|chris brown|bruno mars|giveon/.test(combined)) {
    genre = 'R&B / Soul';
  } else if (/rock|alternative|alt|metal|punk|grunge|cranberries|linkin park|coldplay|imagine dragons|arctic monkeys|nirvana|queen|radiohead|foo fighters|green day|one republic|onerepublic/.test(combined)) {
    genre = 'Rock';
  } else if (/electronic|edm|dance|house|techno|trance|alan walker|david guetta|marshmello|chainsmokers|calvin harris|kygo|avicii|martin garrix|fred again/.test(combined)) {
    genre = 'Electronic';
  } else if (/indie|folk|singer\/songwriter|anuv jain|prateek kuhad|tame impala|lana del rey|the 1975|cigarettes after sex|hozier|bon iver|mitski|clairo|laufey/.test(combined)) {
    genre = 'Indie';
  } else if (rawGenreL && rawGenreL !== 'music' && rawGenreL !== 'soundtrack') {
    if (rawGenreL.includes('pop')) genre = 'Pop';
    else if (rawGenreL.includes('country')) genre = 'Country';
    else if (rawGenreL.includes('jazz')) genre = 'Jazz';
    else if (rawGenreL.includes('classical')) genre = 'Classical';
    else genre = input.rawGenre!.trim();
  }

  // Mood detection across lyrical / sonic / artist cues
  let mood = 'Feel Good';
  if (
    /\b(sufi|kun faya|maula|khuda|tajdar|piya haji|noor|qawwali|arziyan|bhar do jholi)\b/.test(combined)
  ) {
    mood = 'Soulful';
  } else if (
    /\b(sad|broken|tears|cry|hurt|pain|lonely|goodbye|someone you loved|all too well|glimpse of us|drivers license|channa mereya|agar tum saath ho|hamari adhuri|khairiyat|bekhayali|tujhe kitna|judai|tanhai|bewafa|aashiqui|heartbreak|dusk till dawn|lovely)\b/.test(
      combined
    )
  ) {
    mood = 'Melancholic';
  } else if (
    /\b(love|romantic|pyaar|ishq|mohabbat|tum hi|kesariya|raataan|hawayein|apna bana le|zaalima|shayad|tera ban jaunga|pehle bhi main|perfect|lover|adore|forever|kiss me|die with a smile|birds of a feather|satranga|o maahi|ve kamleya)\b/.test(
      combined
    )
  ) {
    mood = 'Romantic';
  } else if (
    /\b(party|club|dance|dj|disco|kala chashma|kar gayi chull|badtameez|nashe|bom diggy|levitating|espresso|dance the night|uptown funk|one kiss|blinding lights|starboy|party rock|swag|patola)\b/.test(
      combined
    )
  ) {
    mood = 'Party';
  } else if (
    /\b(believer|thunder|unstoppable|lose yourself|till i collapse|eye of the tiger|power|hype|sicko mode|humble|dna|not like us|apna time|zinda|bhaag|kar har maidaan|workout|beast|warrior|faint|numb)\b/.test(
      combined
    ) ||
    genre === 'Hip-Hop' && /\b(rage|hard|bass|gym|run)\b/.test(combined)
  ) {
    mood = 'Energetic';
  } else if (
    /\b(lofi|lo-fi|chill|midnight|late night|night|rain|ocean|coffee|sunset|breeze|linger|slow|acoustic|sleep|focus|study|dream|fade into|apocalypse|skyfall)\b/.test(
      combined
    ) ||
    genre === 'Lo-Fi' ||
    genre === 'Indie'
  ) {
    mood = 'Chill';
  } else if (genre === 'Bollywood') {
    mood = 'Romantic';
  } else if (genre === 'Punjabi') {
    mood = 'Party';
  } else if (genre === 'Rock') {
    mood = 'Energetic';
  } else if (genre === 'R&B / Soul') {
    mood = 'Chill';
  } else if (genre === 'Electronic') {
    mood = 'Party';
  }

  return { genre, mood };
}

interface RawSaavnTrack {
  id: string;
  title?: string;
  song?: string;
  subtitle?: string;
  header_desc?: string;
  image?: string;
  perma_url?: string;
  language?: string;
  year?: string;
  play_count?: string;
  more_info?: {
    music?: string;
    album?: string;
    album_id?: string;
    duration?: string | number;
    encrypted_media_url?: string;
    artistMap?: {
      primary_artists?: Array<{ id: string; name: string }>;
      featured_artists?: Array<{ id: string; name: string }>;
      artists?: Array<{ id: string; name: string }>;
    };
    has_lyrics?: string;
  };
  encrypted_media_url?: string;
}

function normalizeTrack(raw: RawSaavnTrack, index?: number) {
  const encUrl = raw.more_info?.encrypted_media_url || raw.encrypted_media_url;
  const decrypted = decryptMediaUrl(encUrl);
  const durationSec = Number(raw.more_info?.duration || 0);

  const title = cleanHtmlEntities(raw.title || raw.song || 'Untitled');
  let artist = '';
  let artistId: string | undefined;

  if (raw.more_info?.artistMap?.primary_artists && raw.more_info.artistMap.primary_artists.length > 0) {
    artist = raw.more_info.artistMap.primary_artists.map((a) => cleanHtmlEntities(a.name)).join(', ');
    artistId = raw.more_info.artistMap.primary_artists[0]?.id;
  } else if (raw.subtitle) {
    artist = cleanHtmlEntities(raw.subtitle);
  } else if (raw.header_desc) {
    artist = cleanHtmlEntities(raw.header_desc);
  } else {
    artist = 'Various Artists';
  }

  const album = cleanHtmlEntities(raw.more_info?.album || raw.title || '');
  const albumId = raw.more_info?.album_id;
  const language = inferLanguage(raw.language, artist, title, album);
  const { genre, mood } = detectGenreAndMood({ title, artist, album, language });

  return {
    id: raw.id,
    title,
    artist,
    artistId,
    album,
    albumId,
    duration: durationSec,
    durationFormatted: formatDuration(durationSec),
    coverUrl: getHighResImage(raw.image),
    audioUrl: decrypted?.url320 || '',
    audioUrl160: decrypted?.url160 || '',
    audioUrl96: decrypted?.url96 || '',
    sourceType: 'saavn' as const,
    releaseYear: raw.year,
    language,
    hasLyrics: raw.more_info?.has_lyrics === 'true',
    plays: raw.play_count,
    genre,
    mood,
    trackNumber: typeof index === 'number' ? index + 1 : undefined,
  };
}

function normalizeItunesTrack(it: any) {
  const durationSec = Math.round((it.trackTimeMillis || 0) / 1000);
  const title = cleanHtmlEntities(it.trackName);
  const artist = cleanHtmlEntities(it.artistName);
  const album = cleanHtmlEntities(it.collectionName || it.trackName);
  const language = inferLanguage(undefined, artist, title, album, it.primaryGenreName);
  const { genre, mood } = detectGenreAndMood({
    title,
    artist,
    album,
    language,
    rawGenre: it.primaryGenreName,
  });

  return {
    id: `itunes-${it.trackId}`,
    title,
    artist,
    artistId: it.artistId ? `itunes-art-${it.artistId}` : undefined,
    album,
    albumId: it.collectionId ? `itunes-alb-${it.collectionId}` : undefined,
    duration: durationSec > 0 ? durationSec : 210,
    durationFormatted: formatDuration(durationSec > 0 ? durationSec : 210),
    coverUrl: getHighResImage(it.artworkUrl100),
    audioUrl: it.previewUrl || '',
    audioUrl160: undefined as string | undefined,
    audioUrl96: undefined as string | undefined,
    sourceType: 'itunes' as const,
    youtubeId: undefined as string | undefined,
    youtubeIds: undefined as string[] | undefined,
    releaseYear: it.releaseDate ? String(new Date(it.releaseDate).getFullYear()) : undefined,
    language,
    hasLyrics: true,
    genre,
    mood,
    trackNumber: typeof it.trackNumber === 'number' ? it.trackNumber : undefined,
  };
}

// In-memory caches to speed up requests
const cacheTrending = { data: null as unknown, timestamp: 0 };
const cacheSearch = new Map<string, { data: unknown; timestamp: number }>();
const cacheYouTubeVideoIds = new Map<string, { ids: string[]; timestamp: number }>();
const cacheArtistImages = new Map<string, string>();
const cacheRadio = new Map<string, { tracks: any[]; timestamp: number }>();

const TOP_GLOBAL_CHART_ARTISTS = new Set([
  'ed sheeran', 'sabrina carpenter', 'taylor swift', 'the weeknd', 'drake',
  'billie eilish', 'arijit singh', 'pritam', 'shreya ghoshal', 'diljit dosanjh',
  'eminem', 'dua lipa', 'post malone', 'bruno mars', 'ariana grande', 'justin bieber',
  'coldplay', 'imagine dragons', 'alan walker', 'bts', 'olivia rodrigo', 'charlie puth',
  'kendrick lamar', 'sza', 'bad bunny', 'neha kakkar', 'badshah', 'sidhu moose wala',
  'anirudh ravichander', 'a.r. rahman', 'ar rahman', 'sachin-jigar', 'atif aslam',
  'lady gaga', 'rihanna', 'katy perry', 'shawn mendes', 'maroon 5', 'adele',
  'david guetta', 'marshmello', 'the chainsmokers', 'bebe rexha', 'halsey',
  'sam smith', 'the cranberries', 'the 1975', 'lana del rey', 'linkin park',
  'chappell roan', 'tame impala', 'arctic monkeys', 'harry styles', 'kanye west',
  'travis scott', 'snoop dogg', 'metro boomin', 'sonu nigam', 'kk', 'vishal-shekhar',
]);

function tokenize(str: string): string[] {
  return normalizeForMatch(str)
    .replace(/'/g, '')
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((w) => w.length > 0 && !/^(the|a|an|of|and|for|with|from)$/.test(w));
}

function tokenizeAll(str: string): string[] {
  return normalizeForMatch(str)
    .replace(/'/g, '')
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((w) => w.length > 0);
}

function parseNaturalQuery(raw: string): { targetTitle: string; targetArtist: string; cleanedQuery: string } {
  const q = raw.trim();
  const byMatch = q.match(/^(.+?)\s+(?:by|-)\s+(.+)$/i);
  if (byMatch) {
    const t = byMatch[1].trim();
    const a = byMatch[2].trim();
    return { targetTitle: t, targetArtist: a, cleanedQuery: `${t} ${a}` };
  }
  const ftMatch = q.match(/^(.+?)\s+(?:feat\.?|ft\.?)\s+(.+)$/i);
  if (ftMatch) {
    const t = ftMatch[1].trim();
    const a = ftMatch[2].trim();
    return { targetTitle: t, targetArtist: a, cleanedQuery: `${t} ${a}` };
  }
  return { targetTitle: q, targetArtist: '', cleanedQuery: q };
}

function scoreMusicTrack(
  title: string,
  artist: string,
  album: string,
  targetTitle: string,
  targetArtist: string,
  rawQuery: string,
  sourceType?: string
): number {
  let s = 100;
  const sTitle = normalizeForMatch(title);
  const sTitleClean = normalizeForMatch(stripTrackSuffixes(title));
  const sArtist = normalizeForMatch(artist);
  const sAlbum = normalizeForMatch(album);
  const tLower = normalizeForMatch(targetTitle);
  const tClean = normalizeForMatch(stripTrackSuffixes(targetTitle));
  const aLower = normalizeForMatch(targetArtist);
  const qLower = normalizeForMatch(rawQuery);

  const queryTokens = tokenizeAll(rawQuery);
  const querySigTokens = tokenize(rawQuery);
  const titleTokens = new Set(tokenizeAll(sTitleClean || sTitle));
  const fullTitleTokens = new Set(tokenizeAll(sTitle));
  const artistTokens = new Set(tokenizeAll(sArtist));
  const albumTokens = new Set(tokenizeAll(sAlbum));

  const titleWordArr = Array.from(titleTokens);
  const queryTokenSet = new Set(queryTokens);

  let matchedTitleTokens = 0;
  let matchedArtistTokens = 0;
  let matchedAlbumTokens = 0;
  let matchedAny = 0;

  for (const tok of queryTokens) {
    const inTitle = fullTitleTokens.has(tok) || (tok.length >= 4 && sTitle.includes(tok));
    const inArtist = artistTokens.has(tok) || (tok.length >= 4 && sArtist.includes(tok));
    const inAlbum = albumTokens.has(tok);
    if (inTitle) matchedTitleTokens += 1;
    if (inArtist) matchedArtistTokens += 1;
    if (inAlbum) matchedAlbumTokens += 1;
    if (inTitle || inArtist || inAlbum) matchedAny += 1;
  }

  // How completely did the song's title match inside the query?
  // Solves "espresso sabrina carpenter" where title="Espresso" (100% of title is in query!)
  const titleWordsInQuery =
    titleWordArr.length > 0
      ? titleWordArr.filter((tw) => queryTokenSet.has(tw)).length / titleWordArr.length
      : 0;

  // Exact full-title matches
  if (sTitle === tLower || sTitleClean === tClean || sTitle === qLower) {
    s += 250;
  } else if (titleWordsInQuery === 1 && titleWordArr.length > 0 && matchedArtistTokens > 0) {
    // e.g. Query "espresso sabrina carpenter" -> Title "Espresso" + Artist "Sabrina Carpenter"
    s += 260;
  } else if (tLower.length >= 4 && (sTitle.startsWith(tLower) || sTitleClean.startsWith(tLower))) {
    s += 130;
  } else if (tLower.length >= 4 && (sTitle.includes(tLower) || sTitleClean.includes(tLower))) {
    s += 85;
  } else if (titleWordsInQuery >= 0.8 && titleWordArr.length >= 2) {
    s += 140;
  }

  // Token overlap score across the whole query
  if (queryTokens.length > 0) {
    const allRatio = matchedAny / queryTokens.length;
    s += Math.round(allRatio * 150);

    if (matchedTitleTokens > 0 && matchedArtistTokens > 0) {
      s += 110;
    } else if (matchedArtistTokens === queryTokens.length && queryTokens.length > 0) {
      s += 105; // User searched purely by artist name
    } else if (matchedTitleTokens === 0 && matchedAlbumTokens === 0 && querySigTokens.length > 1) {
      // Query matched artist ONLY while having extra unmatched words (likely a different song title!)
      s -= 140;
    }
  }

  // Explicit "Title by Artist" artist verification
  if (aLower) {
    if (sArtist.includes(aLower)) s += 160;
    else {
      const targetArtTokens = tokenizeAll(aLower);
      const artHits = targetArtTokens.filter((t) => artistTokens.has(t)).length;
      if (targetArtTokens.length > 0 && artHits === 0) s -= 150;
      else if (targetArtTokens.length > 0) s += Math.round((artHits / targetArtTokens.length) * 120);
    }
  }

  // Authentic studio track vs alternate/EP/vacation/remix versions
  const lookingForVariant =
    /\b(cover|remix|karaoke|sped\s*up|slowed|8-?bit|16-?bit|tribute|lofi|lo-fi|piano|instrumental|nightcore|hardstyle|live|acoustic|vacation|deluxe|8d|reverb)\b/i.test(
      qLower
    );

  if (!lookingForVariant) {
    if (isSpamCoverOrKaraoke(sTitle, sArtist, sAlbum)) {
      s -= 520;
    } else if (
      /\b(vacation version|live at|acoustic version|remix|instrumental|karaoke|sped up|slowed|nightcore|lofi|8d|ringtone|lullaby|piano|demonstration|demo version)\b/i.test(
        sTitle
      )
    ) {
      s -= 120;
    } else if (sTitle === sTitleClean && (matchedTitleTokens > 0 || titleWordsInQuery === 1)) {
      // Clean original studio track bonus over parenthetical EP variants
      s += 55;
    }
  }

  // Boost recognized authentic artists ONLY when title or explicit artist search matched
  const isChartArtist = Array.from(TOP_GLOBAL_CHART_ARTISTS).some((art) => sArtist.includes(art));
  if (isChartArtist && !isSpamCoverOrKaraoke(sTitle, sArtist, sAlbum)) {
    if (matchedTitleTokens > 0 || matchedArtistTokens === queryTokens.length) {
      s += 70;
    } else {
      s += 20;
    }
  }

  // Prefer native 320kbps Saavn stream for equally-scored authentic tracks (no covers)
  if (sourceType === 'saavn' && !isSpamCoverOrKaraoke(sTitle, sArtist, sAlbum)) {
    s += 15;
  }

  return s;
}

function parseDurationTextToSec(lenText: string | undefined): number {
  if (!lenText) return 0;
  const parts = lenText.trim().split(':').map(Number);
  if (parts.some((n) => isNaN(n))) return 0;
  if (parts.length === 2) return parts[0] * 60 + parts[1];
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
  return 0;
}

function extractYtInitialDataVideos(html: string): Array<{
  videoId: string;
  title: string;
  channel: string;
  durationSec: number;
  isOfficialArtist: boolean;
  isVerified: boolean;
}> {
  const results: Array<{
    videoId: string;
    title: string;
    channel: string;
    durationSec: number;
    isOfficialArtist: boolean;
    isVerified: boolean;
  }> = [];

  try {
    const marker = 'var ytInitialData = ';
    const startIdx = html.indexOf(marker);
    if (startIdx < 0) return results;
    const jsonStart = startIdx + marker.length;
    const endIdx = html.indexOf(';</script>', jsonStart);
    if (endIdx < 0) return results;

    const data = JSON.parse(html.slice(jsonStart, endIdx));
    const sections =
      data?.contents?.twoColumnSearchResultsRenderer?.primaryContents?.sectionListRenderer?.contents || [];

    for (const sec of sections) {
      const items = sec?.itemSectionRenderer?.contents || [];
      for (const item of items) {
        const v = item?.videoRenderer;
        if (!v?.videoId) continue;
        const title = (v.title?.runs || []).map((r: any) => r.text || '').join('');
        const channel = v.ownerText?.runs?.[0]?.text || '';
        const durationSec = parseDurationTextToSec(v.lengthText?.simpleText);
        const badges: string[] = (v.ownerBadges || []).map(
          (b: any) => b?.metadataBadgeRenderer?.tooltip || ''
        );
        const isOfficialArtist = badges.some((b) => /official artist/i.test(b));
        const isVerified = badges.some((b) => /verified|official/i.test(b));

        results.push({
          videoId: v.videoId,
          title,
          channel,
          durationSec,
          isOfficialArtist,
          isVerified,
        });
      }
    }
  } catch {
    // Fallback handled by caller
  }

  return results;
}

async function resolveYouTubeVideoIds(
  title: string,
  artist = '',
  expectedDurationSec = 0
): Promise<string[]> {
  const cleanTitle = stripTrackSuffixes(title);
  const primaryArtist = artist.split(',')[0].trim();
  const fullQuery = `${cleanTitle} ${primaryArtist}`.trim();
  const normKey = `${fullQuery.toLowerCase().replace(/[^a-z0-9]/g, '')}:${expectedDurationSec > 0 ? Math.round(expectedDurationSec / 10) : 0}`;

  const cached = cacheYouTubeVideoIds.get(normKey);
  if (cached && Date.now() - cached.timestamp < 24 * 60 * 60 * 1000) {
    return cached.ids;
  }

  try {
    const ytUrl = `https://www.youtube.com/results?search_query=${encodeURIComponent(`${fullQuery} official audio`)}`;
    const res = await fetch(ytUrl, {
      headers: {
        'User-Agent': DEFAULT_UA,
        'Accept-Language': 'en-US,en;q=0.9',
      },
      signal: AbortSignal.timeout(4800),
    });
    if (!res.ok) return [];
    const html = await res.text();

    const parsedVideos = extractYtInitialDataVideos(html);
    if (parsedVideos.length > 0) {
      const targetTitleTokens = tokenize(cleanTitle);
      const targetArtistTokens = tokenize(primaryArtist);
      const userWantsVariant = /\b(cover|remix|karaoke|slowed|sped up|live|acoustic|instrumental|lofi)\b/i.test(
        `${title} ${artist}`
      );

      const scored = parsedVideos
        .map((v) => {
          // Reject Shorts (<45s) and long DJ mixes (>12 min unless song is >10 min)
          if (v.durationSec > 0 && v.durationSec < 45) return { ...v, score: -999 };
          if (v.durationSec > Math.max(720, (expectedDurationSec || 240) * 2.2)) {
            return { ...v, score: -999 };
          }

          const vTitleL = normalizeForMatch(v.title);
          const vChannelL = normalizeForMatch(v.channel);
          const vTitleTokens = new Set(tokenizeAll(v.title));
          const vChannelTokens = new Set(tokenizeAll(v.channel));

          const titleHits = targetTitleTokens.filter(
            (t) => vTitleTokens.has(t) || (t.length >= 4 && vTitleL.includes(t))
          ).length;

          // Must match at least some part of the requested song title
          if (targetTitleTokens.length > 0 && titleHits === 0) {
            return { ...v, score: -999 };
          }

          let score = 0;
          if (targetTitleTokens.length > 0) {
            score += Math.round((titleHits / targetTitleTokens.length) * 200);
          }

          if (targetArtistTokens.length > 0) {
            const artistHits = targetArtistTokens.filter(
              (t) => vTitleTokens.has(t) || vChannelTokens.has(t) || (t.length >= 4 && (vTitleL.includes(t) || vChannelL.includes(t)))
            ).length;
            score += Math.round((artistHits / targetArtistTokens.length) * 140);
          }

          if (v.isOfficialArtist) score += 150;
          else if (/-\s*topic$/i.test(v.channel)) score += 135;
          else if (v.isVerified) score += 60;

          if (/\b(official audio|audio|topic)\b/i.test(v.title) || /-\s*topic$/i.test(v.channel)) {
            score += 45;
          } else if (/\b(lyric|lyrics)\b/i.test(v.title)) {
            score += 25;
          }

          if (expectedDurationSec > 30 && v.durationSec > 30) {
            const diff = Math.abs(v.durationSec - expectedDurationSec);
            if (diff <= 6) score += 130;
            else if (diff <= 15) score += 80;
            else if (diff <= 30) score += 25;
            else if (diff > 60) score -= 120;
          }

          if (!userWantsVariant) {
            if (
              /\b(cover|karaoke|slowed|sped up|nightcore|8d audio|tutorial|piano cover|guitar lesson|reaction|review|live at|concert|fancam|instrumental|remix|mashup)\b/i.test(
                `${v.title} ${v.channel}`
              )
            ) {
              score -= 260;
            }
          }

          return { ...v, score };
        })
        .filter((v) => v.score > 40)
        .sort((a, b) => b.score - a.score);

      const verifiedIds = scored.map((v) => v.videoId).slice(0, 5);
      if (verifiedIds.length > 0) {
        cacheYouTubeVideoIds.set(normKey, { ids: verifiedIds, timestamp: Date.now() });
        return verifiedIds;
      }
    }

    // Fallback regex only if ytInitialData structure changed
    const fallbackIds = Array.from(
      new Set(Array.from(html.matchAll(/"videoId":"([a-zA-Z0-9_-]{11})"/g)).map((m) => m[1]))
    ).slice(0, 4);
    if (fallbackIds.length > 0) {
      cacheYouTubeVideoIds.set(normKey, { ids: fallbackIds, timestamp: Date.now() });
    }
    return fallbackIds;
  } catch {
    return [];
  }
}

async function resolveItunesArtistImage(artistName: string): Promise<string> {
  const cacheKey = artistName.toLowerCase().trim();
  if (cacheArtistImages.has(cacheKey)) {
    return cacheArtistImages.get(cacheKey)!;
  }
  try {
    const res = await fetch(
      `https://itunes.apple.com/search?term=${encodeURIComponent(artistName)}&entity=album&limit=3`,
      { signal: AbortSignal.timeout(3000) }
    );
    const data = await res.json();
    const artwork = data?.results?.[0]?.artworkUrl100;
    const highRes = artwork ? getHighResImage(artwork) : '';
    if (highRes) cacheArtistImages.set(cacheKey, highRes);
    return highRes;
  } catch {
    return '';
  }
}

// 1. Trending Songs, Featured Albums, and Top Artists for Home Screen
musicRouter.get('/trending', async (_req: Request, res: Response) => {
  const now = Date.now();
  if (cacheTrending.data && now - cacheTrending.timestamp < 15 * 60 * 1000) {
    return res.json(cacheTrending.data);
  }

  try {
    const [hindiRes, punjabiRes, albumRes, globalItunesRes] = await Promise.all([
      fetch(
        `${SAAVN_BASE}?__call=search.getResults&q=Arijit+Singh+2024+Hits&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=10`,
        { headers: { 'User-Agent': DEFAULT_UA } }
      )
        .then((r) => r.json())
        .catch(() => ({ results: [] })),
      fetch(
        `${SAAVN_BASE}?__call=search.getResults&q=Diljit+Dosanjh+Hits&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=6`,
        { headers: { 'User-Agent': DEFAULT_UA } }
      )
        .then((r) => r.json())
        .catch(() => ({ results: [] })),
      fetch(
        `${SAAVN_BASE}?__call=search.getAlbumResults&q=Bollywood+Hits+2024&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=6`,
        { headers: { 'User-Agent': DEFAULT_UA } }
      )
        .then((r) => r.json())
        .catch(() => ({ results: [] })),
      Promise.all([
        fetch('https://itunes.apple.com/search?term=Sabrina+Carpenter+Espresso&entity=song&limit=2')
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
        fetch('https://itunes.apple.com/search?term=The+Cranberries+Linger&entity=song&limit=1')
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
        fetch('https://itunes.apple.com/search?term=The+Weeknd+Blinding+Lights&entity=song&limit=2')
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
        fetch('https://itunes.apple.com/search?term=Ed+Sheeran+Shape+of+You&entity=song&limit=2')
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
        fetch('https://itunes.apple.com/search?term=Billie+Eilish+Birds+of+a+Feather&entity=song&limit=2')
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
      ]),
    ]);

    const itunesFeatured = globalItunesRes
      .flatMap((block) => (block?.results ? [block.results[0]] : []))
      .filter(Boolean)
      .map(normalizeItunesTrack);

    // Pre-resolve YouTube IDs with title+artist+duration verification for featured global tracks
    await Promise.allSettled(
      itunesFeatured.map(async (t) => {
        const ids = await resolveYouTubeVideoIds(t.title, t.artist, t.duration);
        if (ids.length > 0) {
          t.youtubeId = ids[0];
          t.youtubeIds = ids;
        }
      })
    );

    const saavnSongsRaw: RawSaavnTrack[] = [...(hindiRes.results || []), ...(punjabiRes.results || [])];
    const seenIds = new Set<string>();
    const saavnTrending = saavnSongsRaw
      .map((s) => normalizeTrack(s))
      .filter((t) => {
        if (!t.audioUrl || seenIds.has(t.id) || isSpamCoverOrKaraoke(t.title, t.artist, t.album)) return false;
        seenIds.add(t.id);
        return true;
      })
      .slice(0, 14);

    // Interleave global hits + JioSaavn 320kbps hits for rich hero & chart diversity
    const trendingSongs = [...itunesFeatured, ...saavnTrending].slice(0, 20);

    const featuredAlbums = [
      {
        id: 'itunes-alb-1752214909',
        title: "Short n' Sweet",
        artist: 'Sabrina Carpenter',
        artistId: 'itunes-art-355651581',
        coverUrl:
          'https://is1-ssl.mzstatic.com/image/thumb/Music221/v4/a1/1c/ca/a11ccab6-7d4c-e041-d028-998bcebeb709/24UMGIM61704.rgb.jpg/600x600bb.jpg',
        year: '2024',
        songCount: 12,
      },
      ...(albumRes.results || []).map((alb: any) => ({
        id: alb.id,
        title: cleanHtmlEntities(alb.title),
        artist: cleanHtmlEntities(alb.subtitle || alb.artist || 'Various Artists'),
        artistId: alb.artist_id,
        coverUrl: getHighResImage(alb.image),
        year: alb.year,
        songCount: alb.list_count ? Number(alb.list_count) : 8,
      })),
    ];

    const popularArtists = [
      {
        id: 'itunes-art-355651581',
        name: 'Sabrina Carpenter',
        imageUrl:
          'https://is1-ssl.mzstatic.com/image/thumb/Music221/v4/a1/1c/ca/a11ccab6-7d4c-e041-d028-998bcebeb709/24UMGIM61704.rgb.jpg/600x600bb.jpg',
        followers: '42.1M Followers',
        monthlyListeners: '64.8M Monthly',
      },
      {
        id: '459320',
        name: 'Arijit Singh',
        imageUrl: 'https://c.saavncdn.com/artists/Arijit_Singh_004_20241118063717_500x500.jpg',
        followers: '38.4M Followers',
        monthlyListeners: '22.8M Monthly',
      },
      {
        id: 'itunes-art-479756766',
        name: 'The Weeknd',
        imageUrl: 'https://c.saavncdn.com/artists/The_Weeknd_500x500.jpg',
        followers: '62.0M Followers',
        monthlyListeners: '109.5M Monthly',
      },
      {
        id: 'itunes-art-183313439',
        name: 'Ed Sheeran',
        imageUrl: 'https://c.saavncdn.com/artists/Ed_Sheeran_500x500.jpg',
        followers: '54.7M Followers',
        monthlyListeners: '78.0M Monthly',
      },
      {
        id: 'itunes-art-159260351',
        name: 'Taylor Swift',
        imageUrl: 'https://c.saavncdn.com/artists/Taylor_Swift_004_20230623063529_500x500.jpg',
        followers: '85.2M Followers',
        monthlyListeners: '94.1M Monthly',
      },
      {
        id: 'itunes-art-1065981054',
        name: 'Billie Eilish',
        imageUrl: 'https://c.saavncdn.com/artists/Billie_Eilish_500x500.jpg',
        followers: '48.9M Followers',
        monthlyListeners: '89.3M Monthly',
      },
      {
        id: '455130',
        name: 'Shreya Ghoshal',
        imageUrl: 'https://c.saavncdn.com/artists/Shreya_Ghoshal_004_20240909110029_500x500.jpg',
        followers: '24.1M Followers',
        monthlyListeners: '18.4M Monthly',
      },
      {
        id: '468245',
        name: 'Diljit Dosanjh',
        imageUrl: 'https://c.saavncdn.com/artists/Diljit_Dosanjh_005_20240416075932_500x500.jpg',
        followers: '19.8M Followers',
        monthlyListeners: '15.2M Monthly',
      },
    ];

    const genres = [
      { id: 'pop', name: 'Pop Hits', color: 'from-violet-600 to-indigo-800', query: 'Sabrina Carpenter Espresso' },
      { id: 'bollywood', name: 'Bollywood', color: 'from-rose-600 to-amber-700', query: 'Arijit Singh' },
      { id: 'hiphop', name: 'Hip-Hop', color: 'from-emerald-600 to-teal-800', query: 'Kendrick Lamar' },
      { id: 'lofi', name: 'Lo-Fi Chill', color: 'from-indigo-600 to-purple-900', query: 'Lofi Chill Beats' },
      { id: 'punjabi', name: 'Punjabi', color: 'from-amber-600 to-orange-800', query: 'Diljit Dosanjh' },
      { id: 'rock', name: 'Alt & Rock', color: 'from-fuchsia-700 to-purple-900', query: 'The Cranberries Linger' },
      { id: 'rnb', name: 'R&B / Soul', color: 'from-cyan-600 to-blue-800', query: 'The Weeknd' },
      { id: 'indie', name: 'Indie', color: 'from-teal-600 to-emerald-900', query: 'The 1975' },
    ];

    const payload = {
      trendingSongs,
      featuredAlbums,
      popularArtists,
      genres,
      recentlyPlayed: trendingSongs.slice(0, 8),
    };

    cacheTrending.data = payload;
    cacheTrending.timestamp = now;

    res.json(payload);
  } catch (err) {
    console.error('[MusicRouter] Error fetching trending:', err);
    res.status(500).json({ error: 'Failed to fetch trending music' });
  }
});

// 2. Search Songs, Albums, Artists, Playlists (Multi-Source + Smart Token Re-Ranking)
musicRouter.get('/search', async (req: Request, res: Response) => {
  const q = String(req.query.q || '').trim();
  const type = String(req.query.type || 'all').toLowerCase();
  if (!q) {
    return res.status(400).json({ error: 'Missing search query q' });
  }

  const cacheKey = `${q.toLowerCase()}:${type}`;
  const cached = cacheSearch.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < 10 * 60 * 1000) {
    return res.json(cached.data);
  }

  try {
    const { targetTitle, targetArtist, cleanedQuery } = parseNaturalQuery(q);

    const [
      saavnSongsRes,
      itunesSongsRes,
      saavnAlbumsRes,
      itunesAlbumsRes,
      saavnArtistsRes,
      itunesArtistsRes,
      saavnPlaylistsRes,
    ] = await Promise.all([
      fetch(
        `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(cleanedQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=25`,
        { headers: { 'User-Agent': DEFAULT_UA } }
      )
        .then((r) => r.json())
        .catch(() => ({ results: [] })),

      fetch(
        `https://itunes.apple.com/search?term=${encodeURIComponent(cleanedQuery)}&entity=song&limit=25`
      )
        .then((r) => r.json())
        .catch(() => ({ results: [] })),

      type === 'all' || type === 'albums'
        ? fetch(
            `${SAAVN_BASE}?__call=search.getAlbumResults&q=${encodeURIComponent(cleanedQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=10`,
            { headers: { 'User-Agent': DEFAULT_UA } }
          )
            .then((r) => r.json())
            .catch(() => ({ results: [] }))
        : Promise.resolve({ results: [] }),

      type === 'all' || type === 'albums'
        ? fetch(
            `https://itunes.apple.com/search?term=${encodeURIComponent(cleanedQuery)}&entity=album&limit=10`
          )
            .then((r) => r.json())
            .catch(() => ({ results: [] }))
        : Promise.resolve({ results: [] }),

      type === 'all' || type === 'artists'
        ? fetch(
            `${SAAVN_BASE}?__call=search.getArtistResults&q=${encodeURIComponent(cleanedQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=8`,
            { headers: { 'User-Agent': DEFAULT_UA } }
          )
            .then((r) => r.json())
            .catch(() => ({ results: [] }))
        : Promise.resolve({ results: [] }),

      type === 'all' || type === 'artists'
        ? fetch(
            `https://itunes.apple.com/search?term=${encodeURIComponent(cleanedQuery)}&entity=musicArtist&limit=6`
          )
            .then((r) => r.json())
            .catch(() => ({ results: [] }))
        : Promise.resolve({ results: [] }),

      type === 'all' || type === 'playlists'
        ? fetch(
            `${SAAVN_BASE}?__call=search.getPlaylistResults&q=${encodeURIComponent(cleanedQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=10`,
            { headers: { 'User-Agent': DEFAULT_UA } }
          )
            .then((r) => r.json())
            .catch(() => ({ results: [] }))
        : Promise.resolve({ results: [] }),
    ]);

    const saavnAuthenticList: any[] = [];
    const candidateSongs: any[] = [];

    for (const s of saavnSongsRes.results || []) {
      const norm = normalizeTrack(s);
      if (norm.audioUrl) {
        candidateSongs.push(norm);
        if (!isSpamCoverOrKaraoke(norm.title, norm.artist, norm.album)) {
          saavnAuthenticList.push(norm);
        }
      }
    }

    for (const it of itunesSongsRes.results || []) {
      if (!it.trackName) continue;
      const normIt = normalizeItunesTrack(it);
      // Cross-match genuine JioSaavn 320kbps studio audio onto matching iTunes entries so background <audio> works natively!
      const itTitleClean = normalizeForMatch(stripTrackSuffixes(normIt.title)).replace(/[^a-z0-9]/g, '');
      const itArtTokens = tokenize(normIt.artist.split(',')[0]);
      const matchingSaavn = saavnAuthenticList.find((sv) => {
        const svTitleClean = normalizeForMatch(stripTrackSuffixes(sv.title)).replace(/[^a-z0-9]/g, '');
        if (!svTitleClean || svTitleClean !== itTitleClean) return false;
        const svArtTokens = new Set(tokenize(sv.artist));
        const artistOverlap = itArtTokens.some((t) => svArtTokens.has(t));
        if (!artistOverlap) return false;
        if (normIt.duration > 30 && sv.duration > 30 && Math.abs(normIt.duration - sv.duration) > 15) {
          return false;
        }
        return true;
      });

      if (matchingSaavn) {
        candidateSongs.push({
          ...normIt,
          id: matchingSaavn.id,
          audioUrl: matchingSaavn.audioUrl,
          audioUrl160: matchingSaavn.audioUrl160,
          audioUrl96: matchingSaavn.audioUrl96,
          sourceType: 'saavn' as const,
          duration: matchingSaavn.duration || normIt.duration,
          durationFormatted: matchingSaavn.durationFormatted || normIt.durationFormatted,
          coverUrl: normIt.coverUrl || matchingSaavn.coverUrl,
        });
      } else {
        candidateSongs.push(normIt);
      }
    }

    const scoredSongs = candidateSongs.map((song) => ({
      ...song,
      score: scoreMusicTrack(
        song.title,
        song.artist,
        song.album,
        targetTitle,
        targetArtist,
        q,
        song.sourceType
      ),
    }));

    scoredSongs.sort((a, b) => b.score - a.score);

    // Filter out extreme low-scoring karaoke/spam covers if authentic hits scored well
    const bestScore = scoredSongs[0]?.score || 0;
    const qualityFiltered =
      bestScore >= 240
        ? scoredSongs.filter((song) => song.score >= 120)
        : bestScore >= 160
        ? scoredSongs.filter((song) => song.score >= 50)
        : scoredSongs;

    // Deduplicate by cleaned title + primary artist, keeping the highest-scored studio version
    const seenSongKeys = new Set<string>();
    const deduplicatedSongs: any[] = [];
    for (const song of qualityFiltered) {
      const cleanT = normalizeForMatch(stripTrackSuffixes(song.title)).replace(/[^a-z0-9]/g, '');
      const cleanA = normalizeForMatch(song.artist.split(/[,&]/)[0]).replace(/[^a-z0-9]/g, '');
      const key = `${cleanT}::${cleanA}`;
      if (!seenSongKeys.has(key)) {
        seenSongKeys.add(key);
        deduplicatedSongs.push(song);
      }
    }

    const songs = deduplicatedSongs.slice(0, 30);

    // Preemptively resolve verified YouTube videoIds for the top 3 iTunes tracks
    const topItunesTracks = songs.filter((s) => s.sourceType === 'itunes').slice(0, 3);
    await Promise.allSettled(
      topItunesTracks.map(async (t) => {
        const ids = await resolveYouTubeVideoIds(t.title, t.artist, t.duration);
        if (ids.length > 0) {
          t.youtubeId = ids[0];
          t.youtubeIds = ids;
        }
      })
    );

    // Merge Albums (iTunes global albums + JioSaavn albums, deduplicated)
    const itunesAlbums = (itunesAlbumsRes.results || []).map((alb: any) => ({
      id: `itunes-alb-${alb.collectionId}`,
      title: cleanHtmlEntities(alb.collectionName),
      artist: cleanHtmlEntities(alb.artistName),
      artistId: alb.artistId ? `itunes-art-${alb.artistId}` : undefined,
      coverUrl: getHighResImage(alb.artworkUrl100),
      year: alb.releaseDate ? String(new Date(alb.releaseDate).getFullYear()) : undefined,
      songCount: alb.trackCount || 10,
    }));

    const saavnAlbums = (saavnAlbumsRes.results || []).map((alb: any) => ({
      id: alb.id,
      title: cleanHtmlEntities(alb.title),
      artist: cleanHtmlEntities(alb.subtitle || alb.artist || ''),
      artistId: alb.artist_id,
      coverUrl: getHighResImage(alb.image),
      year: alb.year,
      songCount: alb.list_count ? Number(alb.list_count) : 0,
    }));

    const seenAlbKeys = new Set<string>();
    const albums = [...itunesAlbums, ...saavnAlbums]
      .filter((alb) => {
        const k = `${alb.title.toLowerCase()}::${alb.artist.toLowerCase()}`.replace(/[^a-z0-9]/g, '');
        if (!alb.title || seenAlbKeys.has(k)) return false;
        seenAlbKeys.add(k);
        return true;
      })
      .slice(0, 12);

    // Merge Artists (Saavn + iTunes with artwork resolution from top album/song)
    const saavnArtists = (saavnArtistsRes.results || [])
      .filter((art: any) => {
        const nm = (art.name || art.title || '').toLowerCase();
        return !/karaoke|arcade player|backing business|tribute/i.test(nm);
      })
      .map((art: any) => ({
        id: art.id,
        name: cleanHtmlEntities(art.name || art.title),
        imageUrl: getHighResImage(art.image),
        followers: art.followers_count
          ? `${Number(art.followers_count).toLocaleString()} Followers`
          : 'Verified Artist',
      }));

    const itunesArtistsRaw = (itunesArtistsRes.results || []).slice(0, 5);
    const itunesArtists = await Promise.all(
      itunesArtistsRaw.map(async (art: any) => {
        const name = cleanHtmlEntities(art.artistName);
        const matchingSongCover = songs.find(
          (s) => s.artist.toLowerCase().includes(name.toLowerCase()) && s.coverUrl
        )?.coverUrl;
        const imageUrl = matchingSongCover || (await resolveItunesArtistImage(name));
        return {
          id: `itunes-art-${art.artistId}`,
          name,
          imageUrl,
          followers: `${art.primaryGenreName || 'Music'} Artist`,
        };
      })
    );

    const seenArtKeys = new Set<string>();
    const artists = [...itunesArtists, ...saavnArtists]
      .filter((art) => {
        const k = art.name.toLowerCase().replace(/[^a-z0-9]/g, '');
        if (!k || seenArtKeys.has(k)) return false;
        seenArtKeys.add(k);
        return true;
      })
      .slice(0, 10);

    const playlists = (saavnPlaylistsRes.results || []).map((pl: any) => ({
      id: pl.id,
      title: cleanHtmlEntities(pl.title),
      creator: cleanHtmlEntities(pl.subtitle || 'Curated Playlist'),
      coverUrl: getHighResImage(pl.image),
      trackCount: pl.list_count ? Number(pl.list_count) : 0,
    }));

    const payload = {
      query: q,
      songs,
      albums,
      artists,
      playlists,
    };

    cacheSearch.set(cacheKey, { data: payload, timestamp: Date.now() });
    res.json(payload);
  } catch (err) {
    console.error('[MusicRouter] Search error:', err);
    res.status(500).json({ error: 'Search query failed' });
  }
});

// Resolve official stream (checks authentic 320kbps JioSaavn studio match first, then verified YouTube audio)
musicRouter.get('/resolve-stream', async (req: Request, res: Response) => {
  const title = String(req.query.title || '').trim();
  const artist = String(req.query.artist || '').trim();
  const duration = Number(req.query.duration || 0);
  if (!title) return res.status(400).json({ error: 'Missing title' });

  const cleanTitle = stripTrackSuffixes(title);
  const primaryArtist = artist.split(/[,&]/)[0].trim();

  // Check if JioSaavn has an authentic studio release with matching artist & duration (enables direct <audio> background play)
  try {
    const svRes = await fetch(
      `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(`${cleanTitle} ${primaryArtist}`)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=6`,
      { headers: { 'User-Agent': DEFAULT_UA }, signal: AbortSignal.timeout(3000) }
    )
      .then((r) => r.json())
      .catch(() => ({ results: [] }));

    const targetTitleKey = normalizeForMatch(cleanTitle).replace(/[^a-z0-9]/g, '');
    const targetArtTokens = tokenize(primaryArtist);

    for (const raw of svRes.results || []) {
      const sv = normalizeTrack(raw);
      if (!sv.audioUrl || isSpamCoverOrKaraoke(sv.title, sv.artist, sv.album)) continue;
      const svTitleKey = normalizeForMatch(stripTrackSuffixes(sv.title)).replace(/[^a-z0-9]/g, '');
      if (svTitleKey !== targetTitleKey) continue;
      const svArtTokens = new Set(tokenize(sv.artist));
      if (!targetArtTokens.some((t) => svArtTokens.has(t))) continue;
      if (duration > 30 && sv.duration > 30 && Math.abs(sv.duration - duration) > 15) continue;

      return res.json({
        found: true,
        sourceType: 'saavn',
        directAudioUrl: sv.audioUrl,
        audioUrl160: sv.audioUrl160,
        audioUrl96: sv.audioUrl96,
        duration: sv.duration,
        title,
        artist,
      });
    }
  } catch {
    // Proceed to YouTube verification
  }

  const ids = await resolveYouTubeVideoIds(cleanTitle, primaryArtist, duration);
  if (ids.length === 0) {
    return res.json({ found: false, youtubeIds: [] });
  }

  res.json({
    found: true,
    sourceType: 'youtube',
    youtubeId: ids[0],
    youtubeIds: ids,
    audioUrl: `https://www.youtube.com/embed/${ids[0]}`,
    duration: duration || undefined,
    title,
    artist,
  });
});

// 2b. Smart Spotify-style Genre & Mood Autoplay Radio Recommendations
const GENRE_MOOD_SEEDS: Record<string, Record<string, string[]>> = {
  Bollywood: {
    Romantic: ['Arijit Singh Romantic', 'Atif Aslam Love Songs', 'Mithoon Romantic Hits', 'Vishal Mishra Hits', 'Pritam Love Songs'],
    Melancholic: ['Arijit Singh Sad Songs', 'Jubin Nautiyal Sad', 'B Praak Sad Hits', 'Darshan Raval Emotional'],
    Party: ['Badshah Party Hits', 'Pritam Dance Hits', 'Vishal-Shekhar Party', 'Diljit Dosanjh Dance'],
    Soulful: ['A.R. Rahman Sufi', 'Atif Aslam Sufi', 'Shafqat Amanat Ali', 'Rahat Fateh Ali Khan'],
    Energetic: ['Vishal-Shekhar Workout', 'Arijit Singh Rock', 'Salim-Sulaiman Hits', 'Amit Trivedi'],
  },
  Punjabi: {
    Party: ['Diljit Dosanjh Hits', 'Karan Aujla Hits', 'AP Dhillon Hits', 'Guru Randhawa', 'Hardy Sandhu'],
    Romantic: ['Diljit Dosanjh Lover', 'AP Dhillon Insane', 'Amrinder Gill', 'Harrdy Sandhu Romantic'],
    Energetic: ['Sidhu Moose Wala', 'Shubh Hits', 'Karan Aujla', 'Diljit Dosanjh'],
  },
  Pop: {
    'Feel Good': ['Sabrina Carpenter', 'Dua Lipa', 'Harry Styles', 'Olivia Rodrigo', 'Chappell Roan'],
    Party: ['Dua Lipa Dance', 'Sabrina Carpenter Espresso', 'Katy Perry Hits', 'Bruno Mars Hits'],
    Romantic: ['Taylor Swift Lover', 'Ed Sheeran Perfect', 'Shawn Mendes', 'Ariana Grande'],
    Melancholic: ['Billie Eilish', 'Olivia Rodrigo', 'Lewis Capaldi', 'Adele'],
    Chill: ['Billie Eilish Birds of a Feather', 'Charlie Puth', 'Lauv', 'Troye Sivan'],
  },
  'R&B / Soul': {
    Chill: ['The Weeknd', 'SZA', 'Khalid', 'Frank Ocean', 'Giveon'],
    Romantic: ['The Weeknd Die For You', 'Bruno Mars', 'Daniel Caesar', 'H.E.R.'],
    Party: ['The Weeknd Blinding Lights', 'Bruno Mars 24K Magic', 'Usher', 'Chris Brown'],
  },
  'Hip-Hop': {
    Energetic: ['Kendrick Lamar', 'Travis Scott', 'Metro Boomin', 'Drake', 'Kanye West'],
    Party: ['Drake Hits', 'Post Malone', 'Badshah', 'Divine'],
    Chill: ['Post Malone Circles', 'Mac Miller', 'J. Cole', 'Swae Lee'],
  },
  Rock: {
    Energetic: ['Imagine Dragons', 'Linkin Park', 'OneRepublic', 'Arctic Monkeys', 'Foo Fighters'],
    Chill: ['Coldplay', 'The Cranberries', 'Radiohead', 'Keane'],
    Melancholic: ['Coldplay Fix You', 'Linkin Park Numb', 'Radiohead Creep', 'Snow Patrol'],
  },
  Electronic: {
    Party: ['Alan Walker', 'Calvin Harris', 'David Guetta', 'The Chainsmokers', 'Marshmello'],
    Chill: ['Kygo', 'Fred again', 'ODESZA', 'RUFUS DU SOL'],
  },
  Indie: {
    Chill: ['Prateek Kuhad', 'Anuv Jain', 'Cigarettes After Sex', 'Tame Impala', 'The 1975'],
    Romantic: ['Anuv Jain Husn', 'Lana Del Rey', 'Mitski', 'Laufey', 'Stephen Sanchez'],
  },
  'Lo-Fi': {
    Chill: ['Lofi Chill Beats', 'Bollywood Lofi Chill', 'Nujabes', 'Jinsang'],
  },
  'Sufi & Soul': {
    Soulful: ['A.R. Rahman Kun Faya Kun', 'Nusrat Fateh Ali Khan', 'Rahat Fateh Ali Khan', 'Kailash Kher'],
  },
};

musicRouter.get('/radio', async (req: Request, res: Response) => {
  const title = String(req.query.title || '').trim();
  const artist = String(req.query.artist || '').trim();
  const trackId = String(req.query.trackId || '').trim();
  const excludeRaw = String(req.query.excludeIds || '');
  const languageParam = String(req.query.language || '').trim();

  if (!title && !artist) {
    return res.status(400).json({ error: 'Missing track title or artist for radio' });
  }

  const detected = detectGenreAndMood({
    title,
    artist,
    album: String(req.query.album || ''),
    language: languageParam,
    rawGenre: String(req.query.genre || ''),
  });
  const genre = String(req.query.genre || detected.genre);
  const mood = String(req.query.mood || detected.mood);
  const language = inferLanguage(languageParam, artist, title, '', genre);

  const excludeIds = new Set(
    [trackId, ...excludeRaw.split(',').map((s) => s.trim())].filter(Boolean)
  );

  const cacheKey = `${genre}:${mood}:${language}:${normalizeForMatch(artist.split(',')[0])}`;
  const cached = cacheRadio.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < 10 * 60 * 1000) {
    const filtered = cached.tracks.filter((t) => !excludeIds.has(t.id));
    if (filtered.length >= 6) {
      return res.json({ genre, mood, language, tracks: filtered.slice(0, 15) });
    }
  }

  try {
    const primaryArtist = artist.split(/[,&]/)[0].trim();
    const genreSeeds = GENRE_MOOD_SEEDS[genre];
    let seedQueries: string[] = [];
    if (genreSeeds) {
      seedQueries = genreSeeds[mood] || Object.values(genreSeeds)[0] || [];
    }
    if (seedQueries.length === 0) {
      seedQueries = [`${genre} ${mood} hits`, `${primaryArtist} hits`, `${language} ${mood} songs`];
    }

    // Pick 3 distinct peer queries + current artist's top songs so Radio stays cohesive yet varied
    const pickedQueries = seedQueries
      .filter((q) => !normalizeForMatch(q).startsWith(normalizeForMatch(primaryArtist)))
      .slice(0, 3);
    if (pickedQueries.length < 2 && primaryArtist) {
      pickedQueries.push(`${primaryArtist} best songs`);
    }

    const useSaavnHeavy = /Hindi|Punjabi|Tamil|Telugu/i.test(language) || genre === 'Bollywood' || genre === 'Punjabi' || genre === 'Sufi & Soul';

    const fetches = pickedQueries.flatMap((qStr) => {
      const jobs: Promise<any[]>[] = [];
      if (useSaavnHeavy || /indian|hindi|punjabi|bollywood|lofi/i.test(qStr)) {
        jobs.push(
          fetch(
            `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(qStr)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=8`,
            { headers: { 'User-Agent': DEFAULT_UA }, signal: AbortSignal.timeout(4500) }
          )
            .then((r) => r.json())
            .then((d) =>
              (d.results || [])
                .map((s: RawSaavnTrack) => normalizeTrack(s))
                .filter((t: any) => t.audioUrl && !isSpamCoverOrKaraoke(t.title, t.artist, t.album))
            )
            .catch(() => [])
        );
      }
      if (!useSaavnHeavy) {
        jobs.push(
          fetch(`https://itunes.apple.com/search?term=${encodeURIComponent(qStr)}&entity=song&limit=8`, {
            signal: AbortSignal.timeout(4500),
          })
            .then((r) => r.json())
            .then((d) =>
              (d.results || [])
                .filter((it: any) => it.trackName && !isSpamCoverOrKaraoke(it.trackName, it.artistName || '', it.collectionName || ''))
                .map(normalizeItunesTrack)
            )
            .catch(() => [])
        );
      }
      return jobs;
    });

    const batches = await Promise.all(fetches);
    const pool = batches.flat();

    const seedTitleKey = normalizeForMatch(stripTrackSuffixes(title)).replace(/[^a-z0-9]/g, '');
    const seenKeys = new Set<string>();
    const artistCounts = new Map<string, number>();

    const scored = pool
      .map((t) => {
        const tClean = normalizeForMatch(stripTrackSuffixes(t.title)).replace(/[^a-z0-9]/g, '');
        const aClean = normalizeForMatch(t.artist.split(/[,&]/)[0]).replace(/[^a-z0-9]/g, '');
        if (!tClean || tClean === seedTitleKey || excludeIds.has(t.id)) {
          return { track: t, rScore: -999 };
        }
        const key = `${tClean}::${aClean}`;
        if (seenKeys.has(key)) return { track: t, rScore: -999 };
        seenKeys.add(key);

        let rScore = 100;
        if (t.mood === mood) rScore += 130;
        if (t.genre === genre) rScore += 100;
        if (t.language === language) rScore += 70;
        if (t.sourceType === 'saavn') rScore += 25;

        // Avoid spamming 6 tracks from the exact same artist in Radio
        const prevCount = artistCounts.get(aClean) || 0;
        artistCounts.set(aClean, prevCount + 1);
        rScore -= prevCount * 40;

        // Light shuffle jitter so Radio stays fresh
        rScore += Math.floor(Math.random() * 25);

        return { track: t, rScore };
      })
      .filter((x) => x.rScore > 0)
      .sort((a, b) => b.rScore - a.rScore)
      .map((x) => x.track)
      .slice(0, 15);

    // Pre-resolve YouTube IDs for top 4 iTunes radio tracks so Autoplay Next is instant
    await Promise.allSettled(
      scored
        .filter((t) => t.sourceType === 'itunes')
        .slice(0, 4)
        .map(async (t) => {
          const ids = await resolveYouTubeVideoIds(t.title, t.artist, t.duration);
          if (ids.length > 0) {
            t.youtubeId = ids[0];
            t.youtubeIds = ids;
          }
        })
    );

    cacheRadio.set(cacheKey, { tracks: scored, timestamp: Date.now() });
    res.json({ genre, mood, language, tracks: scored });
  } catch (err) {
    console.error('[MusicRouter] Radio recommendation error:', err);
    res.status(500).json({ error: 'Failed to generate radio recommendations' });
  }
});

// 3. Song Details
musicRouter.get('/details', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  if (!id) return res.status(400).json({ error: 'Missing song id' });

  try {
    if (id.startsWith('itunes-')) {
      const numericId = id.replace('itunes-', '');
      const itRes = await fetch(`https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}`).then((r) =>
        r.json()
      );
      const rawIt = itRes.results?.[0];
      if (!rawIt) return res.status(404).json({ error: 'Song not found' });
      return res.json(normalizeItunesTrack(rawIt));
    }

    const apiRes = await fetch(
      `${SAAVN_BASE}?__call=song.getDetails&pids=${id}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
      { headers: { 'User-Agent': DEFAULT_UA } }
    );
    const data = await apiRes.json();
    const raw = data[id];
    if (!raw) return res.status(404).json({ error: 'Song not found' });

    res.json(normalizeTrack(raw));
  } catch (err) {
    console.error('[MusicRouter] Song details error:', err);
    res.status(500).json({ error: 'Failed to fetch song details' });
  }
});

// 4. Album Details with Tracklist (Supports both iTunes & JioSaavn albums in exact track order)
musicRouter.get('/album', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  if (!id) return res.status(400).json({ error: 'Missing album id' });

  try {
    if (id.startsWith('itunes-alb-')) {
      const numericId = id.replace('itunes-alb-', '');
      const itRes = await fetch(
        `https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=song&limit=100`
      ).then((r) => r.json());
      const results = itRes.results || [];
      const col = results.find((r: any) => r.wrapperType === 'collection') || results[0];
      if (!col) return res.status(404).json({ error: 'Album not found' });

      const tracks = results
        .filter((r: any) => r.wrapperType === 'track' && r.trackName)
        .sort((a: any, b: any) => {
          const discDiff = (a.discNumber || 1) - (b.discNumber || 1);
          if (discDiff !== 0) return discDiff;
          return (a.trackNumber || 0) - (b.trackNumber || 0);
        })
        .map(normalizeItunesTrack);

      return res.json({
        id,
        title: cleanHtmlEntities(col.collectionName || 'Album'),
        artist: cleanHtmlEntities(col.artistName || 'Various Artists'),
        artistId: col.artistId ? `itunes-art-${col.artistId}` : undefined,
        coverUrl: getHighResImage(col.artworkUrl100),
        year: col.releaseDate ? String(new Date(col.releaseDate).getFullYear()) : undefined,
        songCount: tracks.length,
        genre: col.primaryGenreName,
        songs: tracks,
      });
    }

    const apiRes = await fetch(
      `${SAAVN_BASE}?__call=content.getAlbumDetails&albumid=${id}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
      { headers: { 'User-Agent': DEFAULT_UA } }
    );
    const data = await apiRes.json();
    if (!data || !data.title) return res.status(404).json({ error: 'Album not found' });

    const tracks = (data.list || data.songs || [])
      .map((raw: RawSaavnTrack, idx: number) => normalizeTrack(raw, idx))
      .filter((t: any) => Boolean(t.audioUrl));

    res.json({
      id: data.id || id,
      title: cleanHtmlEntities(data.title),
      artist: cleanHtmlEntities(data.subtitle || data.primary_artists || 'Various Artists'),
      artistId: data.primary_artists_id,
      coverUrl: getHighResImage(data.image),
      year: data.year,
      songCount: tracks.length,
      genre: tracks[0]?.genre,
      songs: tracks,
    });
  } catch (err) {
    console.error('[MusicRouter] Album details error:', err);
    res.status(500).json({ error: 'Failed to fetch album details' });
  }
});

// 5. Playlist Details with Tracklist
musicRouter.get('/playlist', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  if (!id) return res.status(400).json({ error: 'Missing playlist id' });

  try {
    if (id.startsWith('itunes-alb-')) {
      const numericId = id.replace('itunes-alb-', '');
      const itRes = await fetch(
        `https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=song`
      ).then((r) => r.json());
      const results = itRes.results || [];
      const col = results.find((r: any) => r.wrapperType === 'collection') || results[0];
      if (!col) return res.status(404).json({ error: 'Playlist not found' });

      const tracks = results
        .filter((r: any) => r.wrapperType === 'track' && r.trackName)
        .map(normalizeItunesTrack);
      const totalSec = tracks.reduce((acc: number, t: any) => acc + (t.duration || 0), 0);

      return res.json({
        id,
        title: cleanHtmlEntities(col.collectionName || 'Album'),
        creator: cleanHtmlEntities(col.artistName || 'Artist'),
        description: `${col.primaryGenreName || 'Music'} · ${tracks.length} tracks`,
        coverUrl: getHighResImage(col.artworkUrl100),
        trackCount: tracks.length,
        durationFormatted: formatDuration(totalSec),
        tracks,
      });
    }

    const apiRes = await fetch(
      `${SAAVN_BASE}?__call=playlist.getDetails&listid=${id}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
      { headers: { 'User-Agent': DEFAULT_UA } }
    );
    const data = await apiRes.json();
    if (!data || !data.title) return res.status(404).json({ error: 'Playlist not found' });

    const tracks = (data.list || data.songs || [])
      .map(normalizeTrack)
      .filter((t: any) => Boolean(t.audioUrl));

    const totalSec = tracks.reduce((acc: number, t: any) => acc + (t.duration || 0), 0);

    res.json({
      id: data.id || id,
      title: cleanHtmlEntities(data.title),
      creator: cleanHtmlEntities(data.subtitle || 'Rhythm Curated'),
      description: cleanHtmlEntities(data.header_desc || data.description || ''),
      coverUrl: getHighResImage(data.image),
      trackCount: tracks.length,
      durationFormatted: formatDuration(totalSec),
      tracks,
    });
  } catch (err) {
    console.error('[MusicRouter] Playlist details error:', err);
    res.status(500).json({ error: 'Failed to fetch playlist details' });
  }
});

// 6. Artist Page Details (Supports both iTunes & JioSaavn artists cleanly)
musicRouter.get('/artist', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  const name = String(req.query.name || '').trim();
  if (!id && !name) return res.status(400).json({ error: 'Missing artist id or name' });

  try {
    // Handle iTunes Artist IDs directly
    if (id.startsWith('itunes-art-')) {
      const numericId = id.replace('itunes-art-', '');
      const [songsLookup, albumsLookup] = await Promise.all([
        fetch(`https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=song&limit=20`)
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
        fetch(`https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=album&limit=12`)
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
      ]);

      const artistObj =
        (songsLookup.results || []).find((r: any) => r.wrapperType === 'artist') ||
        (albumsLookup.results || []).find((r: any) => r.wrapperType === 'artist');

      const popularTracks = (songsLookup.results || [])
        .filter((r: any) => r.wrapperType === 'track' && r.trackName)
        .map(normalizeItunesTrack);

      const albums = (albumsLookup.results || [])
        .filter((r: any) => r.wrapperType === 'collection' && r.collectionName)
        .map((alb: any) => ({
          id: `itunes-alb-${alb.collectionId}`,
          title: cleanHtmlEntities(alb.collectionName),
          artist: cleanHtmlEntities(alb.artistName || artistObj?.artistName || name),
          coverUrl: getHighResImage(alb.artworkUrl100),
          year: alb.releaseDate ? String(new Date(alb.releaseDate).getFullYear()) : undefined,
          songCount: alb.trackCount || 10,
        }));

      const resolvedName = cleanHtmlEntities(artistObj?.artistName || name || 'Artist');
      const heroImg = albums[0]?.coverUrl || popularTracks[0]?.coverUrl || '';

      return res.json({
        id,
        name: resolvedName,
        imageUrl: heroImg,
        monthlyListeners: 'Monthly Listeners',
        followers: artistObj?.primaryGenreName ? `${artistObj.primaryGenreName} Artist` : 'Verified Artist',
        bio: '',
        popularTracks,
        albums,
      });
    }

    // Standard JioSaavn lookup, with iTunes fallback if Saavn has no official artist
    let artistId = id;
    if (!artistId && name) {
      const searchRes = await fetch(
        `${SAAVN_BASE}?__call=search.getArtistResults&q=${encodeURIComponent(name)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=3`,
        { headers: { 'User-Agent': DEFAULT_UA } }
      )
        .then((r) => r.json())
        .catch(() => ({ results: [] }));
      const cleanMatch = (searchRes.results || []).find(
        (a: any) => !/karaoke|arcade|tribute/i.test(a.name || a.title || '')
      );
      artistId = cleanMatch?.id || '';
    }

    if (artistId) {
      const apiRes = await fetch(
        `${SAAVN_BASE}?__call=artist.getArtistPageDetails&artistId=${artistId}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
        { headers: { 'User-Agent': DEFAULT_UA } }
      );
      const data = await apiRes.json();
      if (data && data.name) {
        const popularTracks = (data.topSongs || [])
          .map(normalizeTrack)
          .filter((t: any) => Boolean(t.audioUrl));

        const albums = (data.topAlbums || []).map((alb: any) => ({
          id: alb.id,
          title: cleanHtmlEntities(alb.title),
          artist: data.name,
          coverUrl: getHighResImage(alb.image),
          year: alb.year,
          songCount: alb.list_count ? Number(alb.list_count) : 0,
        }));

        if (popularTracks.length > 0 || albums.length > 0) {
          return res.json({
            id: data.artistId || artistId,
            name: cleanHtmlEntities(data.name),
            imageUrl: getHighResImage(data.image),
            monthlyListeners: data.follower_count
              ? `${Math.round(Number(data.follower_count) * 0.8).toLocaleString()} Monthly`
              : 'Popular Artist',
            followers: data.follower_count
              ? `${Number(data.follower_count).toLocaleString()} Followers`
              : 'Verified Artist',
            bio: cleanHtmlEntities(data.bio || data.subtitle || ''),
            popularTracks,
            albums,
          });
        }
      }
    }

    // Fallback to iTunes Search by Artist Name
    if (name) {
      const [itSongs, itAlbums] = await Promise.all([
        fetch(`https://itunes.apple.com/search?term=${encodeURIComponent(name)}&entity=song&limit=18`)
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
        fetch(`https://itunes.apple.com/search?term=${encodeURIComponent(name)}&entity=album&limit=10`)
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
      ]);

      const popularTracks = (itSongs.results || [])
        .filter((t: any) => t.artistName?.toLowerCase().includes(name.toLowerCase()))
        .map(normalizeItunesTrack);
      const albums = (itAlbums.results || []).map((alb: any) => ({
        id: `itunes-alb-${alb.collectionId}`,
        title: cleanHtmlEntities(alb.collectionName),
        artist: cleanHtmlEntities(alb.artistName || name),
        coverUrl: getHighResImage(alb.artworkUrl100),
        year: alb.releaseDate ? String(new Date(alb.releaseDate).getFullYear()) : undefined,
        songCount: alb.trackCount || 10,
      }));

      if (popularTracks.length > 0 || albums.length > 0) {
        return res.json({
          id: `itunes-art-${itSongs.results?.[0]?.artistId || name}`,
          name,
          imageUrl: albums[0]?.coverUrl || popularTracks[0]?.coverUrl || '',
          monthlyListeners: 'Global Artist',
          followers: 'Verified Artist',
          bio: '',
          popularTracks,
          albums,
        });
      }
    }

    return res.status(404).json({ error: 'Artist not found' });
  } catch (err) {
    console.error('[MusicRouter] Artist details error:', err);
    res.status(500).json({ error: 'Failed to fetch artist details' });
  }
});

function parseLrcLines(syncedLyrics: string): Array<{ time: number; text: string }> {
  const lines: Array<{ time: number; text: string }> = [];
  for (const line of syncedLyrics.split('\n')) {
    const match = line.match(/\[(\d{1,3}):(\d{2})(?:\.(\d{2,3}))?\](.*)/);
    if (match) {
      const min = parseInt(match[1], 10);
      const sec = parseInt(match[2], 10);
      const ms = match[3] ? parseFloat('0.' + match[3]) : 0;
      const time = min * 60 + sec + ms;
      const text = match[4].trim();
      if (text) lines.push({ time, text });
    }
  }
  return lines;
}

// 7. Synced Karaoke Lyrics (Enhanced LRCLib exact + search fallback + JioSaavn fallback)
musicRouter.get('/lyrics', async (req: Request, res: Response) => {
  const rawTrack = String(req.query.track || '').trim();
  const rawArtist = String(req.query.artist || '').trim();
  const songId = String(req.query.id || '').trim();
  const durationSec = Number(req.query.duration || 0);

  if (!rawTrack) return res.status(400).json({ error: 'Missing track parameter' });

  const cleanTrack = stripTrackSuffixes(rawTrack);
  const primaryArtist = rawArtist.split(',')[0].trim();

  try {
    // 1. Try LRCLib exact lookup with cleaned title
    const lrclibUrl = `https://lrclib.net/api/get?track_name=${encodeURIComponent(cleanTrack)}&artist_name=${encodeURIComponent(primaryArtist)}`;
    const lrcRes = await fetch(lrclibUrl, {
      headers: { 'User-Agent': 'RhythmMusicPlayer/1.0' },
      signal: AbortSignal.timeout(4000),
    }).catch(() => null);

    if (lrcRes && lrcRes.ok) {
      const lrcData = await lrcRes.json().catch(() => null);
      if (lrcData?.syncedLyrics) {
        const lines = parseLrcLines(lrcData.syncedLyrics);
        if (lines.length > 0) {
          return res.json({
            synced: true,
            lines,
            plainLyrics: lrcData.plainLyrics || lines.map((l) => l.text).join('\n'),
          });
        }
      }
    }

    // 2. Fallback to LRCLib search endpoint (handles slight title/artist formatting differences!)
    const lrcSearchUrl = `https://lrclib.net/api/search?q=${encodeURIComponent(`${cleanTrack} ${primaryArtist}`)}`;
    const lrcSearchRes = await fetch(lrcSearchUrl, {
      headers: { 'User-Agent': 'RhythmMusicPlayer/1.0' },
      signal: AbortSignal.timeout(4500),
    }).catch(() => null);

    if (lrcSearchRes && lrcSearchRes.ok) {
      const hits: any[] = await lrcSearchRes.json().catch(() => []);
      const withSynced = hits.find((h) => h?.syncedLyrics);
      if (withSynced) {
        const lines = parseLrcLines(withSynced.syncedLyrics);
        if (lines.length > 0) {
          return res.json({
            synced: true,
            lines,
            plainLyrics: withSynced.plainLyrics || lines.map((l) => l.text).join('\n'),
          });
        }
      }
      const withPlain = hits.find((h) => h?.plainLyrics);
      if (withPlain) {
        const rawLines = String(withPlain.plainLyrics)
          .split('\n')
          .map((l) => l.trim())
          .filter(Boolean);
        const songDur = durationSec > 30 ? durationSec : 200;
        const interval = (songDur - 15) / Math.max(1, rawLines.length);
        return res.json({
          synced: true,
          lines: rawLines.map((text, idx) => ({
            time: Math.round((6 + idx * interval) * 10) / 10,
            text,
          })),
          plainLyrics: withPlain.plainLyrics,
        });
      }
    }

    // 3. Try JioSaavn plain lyrics if Saavn ID provided
    if (songId && !songId.startsWith('itunes-')) {
      const jioRes = await fetch(
        `${SAAVN_BASE}?__call=lyrics.getLyrics&lyrics_id=${songId}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
        {
          headers: { 'User-Agent': DEFAULT_UA },
          signal: AbortSignal.timeout(3500),
        }
      ).catch(() => null);

      if (jioRes && jioRes.ok) {
        const jioData = await jioRes.json().catch(() => null);
        if (jioData?.lyrics) {
          const cleanPlain = cleanHtmlEntities(jioData.lyrics).replace(/<br\s*\/?>/gi, '\n');
          const rawLines = cleanPlain
            .split('\n')
            .map((l) => l.trim())
            .filter(Boolean);

          const songDur = durationSec > 30 ? durationSec : 180;
          const interval = (songDur - 15) / Math.max(1, rawLines.length);

          return res.json({
            synced: true,
            lines: rawLines.map((text, idx) => ({
              time: Math.round((8 + idx * interval) * 10) / 10,
              text,
            })),
            plainLyrics: cleanPlain,
          });
        }
      }
    }

    res.json({
      synced: false,
      lines: [],
      plainLyrics: `Lyrics unavailable for "${rawTrack}".`,
    });
  } catch (err) {
    console.error('[MusicRouter] Lyrics error:', err);
    res.status(500).json({ error: 'Failed to resolve lyrics' });
  }
});

// 8. Audio Stream Proxy with Range Request support
musicRouter.get('/stream-proxy', async (req: Request, res: Response) => {
  const streamUrl = String(req.query.url || '').trim();
  if (!streamUrl || !streamUrl.startsWith('http')) {
    return res.status(400).json({ error: 'Invalid or missing audio URL' });
  }

  try {
    const rangeHeader = req.headers.range;
    const fetchHeaders: Record<string, string> = {
      'User-Agent': DEFAULT_UA,
      Referer: 'https://www.jiosaavn.com/',
    };

    if (rangeHeader) {
      fetchHeaders['Range'] = rangeHeader;
    }

    const audioRes = await fetch(streamUrl, {
      headers: fetchHeaders,
    });

    if (!audioRes.ok && audioRes.status !== 206) {
      return res.status(audioRes.status).send('Audio stream error');
    }

    res.status(audioRes.status);
    const contentType = audioRes.headers.get('content-type') || 'audio/mp4';
    const contentLength = audioRes.headers.get('content-length');
    const contentRange = audioRes.headers.get('content-range');
    const acceptRanges = audioRes.headers.get('accept-ranges') || 'bytes';

    res.setHeader('Content-Type', contentType);
    res.setHeader('Accept-Ranges', acceptRanges);
    res.setHeader('Access-Control-Allow-Origin', '*');

    if (contentLength) res.setHeader('Content-Length', contentLength);
    if (contentRange) res.setHeader('Content-Range', contentRange);

    if (!audioRes.body) {
      return res.end();
    }

    const reader = audioRes.body.getReader();
    const pump = async () => {
      while (true) {
        const { done, value } = await reader.read();
        if (done) {
          res.end();
          break;
        }
        res.write(value);
      }
    };

    pump().catch((err) => {
      console.warn('[MusicRouter] Stream pipe aborted:', err.message);
      res.end();
    });
  } catch (err) {
    console.error('[MusicRouter] Proxy error:', err);
    res.status(502).send('Failed to stream audio');
  }
});
