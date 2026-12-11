import { Router, Request, Response } from 'express';
import CryptoJS from 'crypto-js';
import * as cheerio from 'cheerio';

export const musicRouter = Router();
export const flixMusicRouter = Router();

const SAAVN_BASE = 'https://www.jiosaavn.com/api.php';
const AUDIUS_BASE = 'https://discoveryprovider.audius.co/v1';
const LASTFM_API_BASE = 'https://ws.audioscrobbler.com/2.0/';
const FLIX_MUSIC_UPSTREAM = (process.env.FLIX_MUSIC_URL || 'https://flix-music.vercel.app').replace(/\/+$/, '');
const DEFAULT_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36';
const SAAVN_HEADERS: Record<string, string> = {
  'User-Agent': DEFAULT_UA,
  Accept: 'application/json,text/plain,*/*',
  'Accept-Language': 'en-IN,en;q=0.9',
  'X-Forwarded-For': '49.36.0.1',
  Cookie: 'geo=49.36.0.1%2CIN%2CDL%2CNew%20Delhi',
};

async function saavnFetchJson(url: string, timeoutMs = 5000, fallback: any = null): Promise<any> {
  try {
    const res = await fetch(url, {
      headers: SAAVN_HEADERS,
      signal: AbortSignal.timeout(timeoutMs),
    });
    if (!res.ok) return fallback;
    return await res.json();
  } catch {
    return fallback;
  }
}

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
  /\b(sped\s*up|slowed|super\s+slowed|reverb|daycore|ambient\s+version|karaoke|originally\s+perfo?rmed|tribute\s+to|8-?bit|16-?bit|arcade\s+player|backing\s+business|zzang|melody\s+karaoke|piano\s+version|piano\s+chill|piano\s+instrumental|piano\s+lullaby|lullaby|hardstyle|nightcore|stutter\s+techno|techno|lofi\s+cover|lofi\s+flip|covers\s+unplugged|covers\s+culture|covers,?\s*vol\.?|cover\s+songs\s+collective|made\s+famous\s+by|chill\s+darling|atlantic\s+notes|fitness\s+remix|ringtone|8d\s+audio|8d\s+tunes|soundalike|instrumental\s+version|biography|interview|audiobook|\(ai\)|ai\s+cover|ai\s+version|masala|rework|reblend|unofficial|dj\s+mix|mixtape|bootleg|type\s+beat|fan\s*made|music\s+box|string\s+quartet|podcast|reaction|parody|ringtone\s+version|mainstream\s+overtures|lockdown\s+sessions|house\s+(?:extended\s+)?mix|chillout,?\s*set|living\s+strings|shut\s+your\s+copyright|richkid777|audiosparx|midnight\s+library|giacomo\s+bucci|beatburst|ravilz|taradu|kidz\s*bop|kids\s*bop)\b/i;

const VERIFIED_LABEL_RE =
  /\b(republic|universal|ume|sony\s*music|warner|wm\s+germany|wm\s+uk|rca|columbia|atlantic|interscope|def\s*jam|island|capitol|virgin|emi|epic|ultra|roton|ncs|t-?series|super\s+cassettes|zee\s+music|saregama|tips|yrf|yash\s+raj|aditya\s+music|speed\s+records|white\s+hill|amar\s+audio|sky\s+digital|bamboo\s+artists|armada|armind|positiva|spinnin|monstercat|geffen|elektra|parlophone|polydor|big\s+machine|xo\s*\/|cactus\s+jack|ovo|roc\s+nation|aftermath|shady|motown|bmg|concord|sub\s+pop|partisan|xl\s+recordings|matador|domino|ninja\s+tune|4ad|beggars|rhino|decca|verve|blue\s+note|mercury|hollywood\s+records|walt\s+disney|eros|shemaroo|pen\s+music|venus|ishtar|times\s+music|sony\/atv|lyric|big\s+hit|hybe|yg|sm\s+entertainment|jyp|star\s+music|revealed\s+recordings|volksmusic)\b/i;

function isSpamCoverOrKaraoke(title: string, artist: string, album: string, label = ''): boolean {
  return SPAM_COVER_PATTERN.test(`${title} ${artist} ${album} ${label}`);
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
  const metaText = `${titleL} ${artistL} ${albumL}`;
  const combined = `${metaText} ${rawGenreL}`;

  let genre = '';

  if (/\b(phonk|drift phonk|brazilian phonk|aggressive phonk|cowbell phonk|memphis phonk|kordhell|dvrst|interworld|moondeity|dxrk|playaphonk|pharmacist|hensonn|ghostface playa|lxst cxntury|sxmpra|grioten|shadxwbxrn)\b/.test(combined)) {
    genre = 'Phonk';
  } else if (/\b(lofi|lo-fi|chillhop|study beats)\b/.test(combined)) {
    genre = 'Lo-Fi';
  } else if (
    /\b(sufi|qawwali|devotional|bhajan|gurbani|spiritual|nusrat fateh|rahat fateh|kailash kher)\b/.test(metaText)
  ) {
    genre = 'Sufi & Soul';
  } else if (
    /\b(punjabi|bhangra|diljit dosanjh|diljit|ap dhillon|karan aujla|sidhu moose|shubh|guru randhawa|hardy sandhu|harrdy sandhu|amrinder gill)\b/.test(
      metaText
    ) ||
    langL === 'punjabi'
  ) {
    genre = 'Punjabi';
  } else if (
    /\b(bollywood|filmi|indian pop|hindi|arijit singh|pritam|shreya ghoshal|sonu nigam|a\.r\. rahman|ar rahman|mithoon|vishal-shekhar|sachin-jigar|jubin nautiyal|atif aslam|kk|darshan raval|arman malik|sachet|b praak|vishal mishra|tanishk bagchi|neha kakkar|sunidhi chauhan|mohit chauhan|alka yagnik|kumar sanu|udit narayan)\b/.test(
      metaText
    ) ||
    langL === 'hindi'
  ) {
    genre = 'Bollywood';
  } else if (
    /\b(k-?pop|bts|blackpink|newjeans|jung kook|jungkook|stray kids|twice|aespa|seventeen|enhypen|le sserafim)\b/.test(
      metaText
    ) ||
    langL === 'korean'
  ) {
    genre = 'K-Pop';
  } else if (
    /\b(latin|reggaeton|urbano|bad bunny|j balvin|karol g|shakira|feid|peso pluma|maluma|daddy yankee)\b/.test(
      metaText
    ) ||
    langL === 'spanish'
  ) {
    genre = 'Latin';
  } else if (
    /\b(hip-?hop|rap|trap|kendrick lamar|drake|kanye|travis scott|eminem|metro boomin|j\.?\s*cole|21 savage|snoop dogg|future|badshah|divine|raftaar|kr\$na|playboi carti|nicki minaj|cardi b|lil wayne|post malone|tyler,?\s*the creator)\b/.test(
      metaText
    )
  ) {
    genre = 'Hip-Hop';
  } else if (
    /(?:r&b|\bsoul\b|\bneo-soul\b|\bthe weeknd\b|\bsza\b|\bfrank ocean\b|\bkhalid\b|\bdaniel caesar\b|\bh\.e\.r\.|\busher\b|\bchris brown\b|\bbruno mars\b|\bgiveon\b|\bbrent faiyaz\b|\bsummer walker\b|\balicia keys\b)/.test(
      metaText
    )
  ) {
    genre = 'R&B / Soul';
  } else if (
    /\b(electronic|edm|dance|house|techno|trance|dubstep|synthwave|alan walker|david guetta|marshmello|chainsmokers|calvin harris|kygo|avicii|martin garrix|fred again|skrillex|tiesto|zedd|illenium|daft punk)\b/.test(
      metaText
    )
  ) {
    genre = 'Electronic';
  } else if (
    /\b(indie|folk|singer\/songwriter|anuv jain|prateek kuhad|tame impala|lana del rey|the 1975|cigarettes after sex|hozier|bon iver|mitski|clairo|laufey|beabadoobee|phoebe bridgers|arctic monkeys|mac demarco|lorde|billie eilish)\b/.test(
      metaText
    )
  ) {
    genre = 'Indie';
  } else if (
    /\b(rock|alt-rock|hard rock|metal|punk|grunge|cranberries|linkin park|coldplay|imagine dragons|nirvana|queen|radiohead|foo fighters|green day|one republic|onerepublic|ac\/dc|metallica|pink floyd|the beatles|oasis|red hot chili|muse|fall out boy|paramore)\b/.test(
      metaText
    )
  ) {
    genre = 'Rock';
  } else if (
    /\b(pop|taylor swift|sabrina carpenter|dua lipa|ariana grande|ed sheeran|justin bieber|olivia rodrigo|chappell roan|harry styles|katy perry|lady gaga|rihanna|shawn mendes|maroon 5|adele|charlie puth|selena gomez|miley cyrus|doja cat|benson boone|teddy swims)\b/.test(
      metaText
    )
  ) {
    genre = 'Pop';
  } else if (rawGenreL && rawGenreL !== 'music' && rawGenreL !== 'soundtrack') {
    if (/\bindian\b|\bbollywood\b/.test(rawGenreL)) genre = 'Bollywood';
    else if (/\bpunjabi\b/.test(rawGenreL)) genre = 'Punjabi';
    else if (/\b(hip-?hop|rap)\b/.test(rawGenreL)) genre = 'Hip-Hop';
    else if (/r&b|\bsoul\b/.test(rawGenreL)) genre = 'R&B / Soul';
    else if (/\b(electronic|dance|edm|house)\b/.test(rawGenreL)) genre = 'Electronic';
    else if (/\b(rock|metal|punk)\b/.test(rawGenreL)) genre = 'Rock';
    else if (/\b(indie|alternative|folk|singer\/songwriter)\b/.test(rawGenreL)) genre = 'Indie';
    else if (rawGenreL.includes('pop')) genre = 'Pop';
    else if (rawGenreL.includes('country')) genre = 'Country';
    else if (rawGenreL.includes('jazz')) genre = 'Jazz';
    else if (rawGenreL.includes('classical')) genre = 'Classical';
    else genre = input.rawGenre!.trim();
  }

  if (!genre) genre = 'Pop';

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
    (genre === 'Hip-Hop' && /\b(rage|hard|bass|gym|run)\b/.test(combined))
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
  explicit_content?: string;
  more_info?: {
    music?: string;
    album?: string;
    album_id?: string;
    label?: string;
    copyright_text?: string;
    duration?: string | number;
    encrypted_media_url?: string;
    is_explicit?: string;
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
  const label = cleanHtmlEntities(raw.more_info?.label || '');
  const copyright = cleanHtmlEntities(raw.more_info?.copyright_text || '');
  const playCount = Number(String(raw.play_count || '0').replace(/[^0-9]/g, '')) || 0;
  const isVerifiedLabel = VERIFIED_LABEL_RE.test(`${label} ${copyright}`);
  const language = inferLanguage(raw.language, artist, title, album);
  const { genre, mood } = detectGenreAndMood({ title, artist, album, language });

  return {
    id: raw.id,
    title,
    artist,
    artistId,
    album,
    albumId,
    label,
    isVerifiedLabel,
    playCount,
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
    discNumber: 1,
    explicit: raw.explicit_content === '1' || raw.more_info?.is_explicit === '1' || raw.more_info?.is_explicit === 'true',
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
    discNumber: typeof it.discNumber === 'number' && it.discNumber > 0 ? it.discNumber : 1,
    explicit: it.trackExplicitness === 'explicit',
  };
}

function normalizeAudiusTrack(raw: any, index?: number) {
  const durationSec = Number(raw.duration || 0);
  const title = cleanHtmlEntities(raw.title || 'Untitled');
  const artist = cleanHtmlEntities(raw.user?.name || raw.user?.handle || 'Audius Artist');
  const album = cleanHtmlEntities(raw.mood || raw.genre || 'Audius Direct');
  const language = inferLanguage(undefined, artist, title, album, raw.genre);
  const { genre, mood } = detectGenreAndMood({
    title,
    artist,
    album,
    language,
    rawGenre: raw.genre,
  });
  const coverUrl =
    raw.artwork?.['480x480'] ||
    raw.artwork?.['1000x1000'] ||
    raw.artwork?.['150x150'] ||
    raw.user?.profile_picture?.['480x480'] ||
    raw.user?.profile_picture?.['150x150'] ||
    '';

  return {
    id: `audius-${raw.id}`,
    title,
    artist,
    artistId: raw.user?.id ? `audius-art-${raw.user.id}` : undefined,
    album,
    albumId: undefined as string | undefined,
    duration: durationSec > 0 ? durationSec : 180,
    durationFormatted: formatDuration(durationSec > 0 ? durationSec : 180),
    coverUrl,
    audioUrl: `${AUDIUS_BASE}/tracks/${encodeURIComponent(String(raw.id))}/stream?app_name=Rhythm`,
    audioUrl160: undefined as string | undefined,
    audioUrl96: undefined as string | undefined,
    sourceType: 'audius' as const,
    releaseYear: raw.release_date ? String(new Date(raw.release_date).getFullYear()) : undefined,
    language,
    hasLyrics: false,
    plays: raw.play_count ? String(raw.play_count) : undefined,
    genre,
    mood: raw.mood && typeof raw.mood === 'string' && raw.mood.length <= 18 ? raw.mood : mood,
    trackNumber: typeof index === 'number' ? index + 1 : undefined,
  };
}

function normalizeAudiusCollection(pl: any) {
  const isAlbum = Boolean(pl.is_album);
  const id = `${isAlbum ? 'audius-alb-' : 'audius-pl-'}${pl.id}`;
  const title = cleanHtmlEntities(pl.playlist_name || pl.name || 'Audius Collection');
  const creator = cleanHtmlEntities(pl.user?.name || pl.user?.handle || 'Audius Curator');
  const coverUrl =
    pl.artwork?.['480x480'] ||
    pl.artwork?.['1000x1000'] ||
    pl.artwork?.['150x150'] ||
    pl.user?.profile_picture?.['480x480'] ||
    pl.user?.profile_picture?.['150x150'] ||
    '';
  const trackCount = Number(pl.track_count || pl.playlist_contents?.length || 0);
  return {
    id,
    title,
    creator,
    artist: creator,
    coverUrl,
    trackCount,
    songCount: trackCount,
    isAlbum,
    year: pl.release_date ? String(new Date(pl.release_date).getFullYear()) : undefined,
  };
}

async function fetchJsonWithRetry(url: string, timeoutMs = 5000, fallback: any = null): Promise<any> {
  for (let attempt = 0; attempt < 2; attempt += 1) {
    try {
      const res = await fetch(url, {
        headers: {
          'User-Agent': DEFAULT_UA,
          Accept: 'application/json,text/plain,*/*',
        },
        signal: AbortSignal.timeout(timeoutMs),
      });
      if (res.ok) {
        return await res.json();
      }
      if (res.status !== 429 && res.status < 500) {
        return fallback;
      }
    } catch {
      // retry once on transient timeout/reset
    }
    if (attempt === 0) {
      await new Promise((r) => setTimeout(r, 180));
    }
  }
  return fallback;
}

// In-memory caches to speed up requests
const cacheTrending = { data: null as unknown, timestamp: 0, dayKey: '' };
const cacheSearch = new Map<string, { data: unknown; timestamp: number }>();
const cacheYouTubeVideoIds = new Map<string, { ids: string[]; timestamp: number }>();
const cacheArtistImages = new Map<string, string>();
const cacheRadio = new Map<string, { tracks: any[]; timestamp: number }>();
const cacheAlbum = new Map<string, { data: any; timestamp: number }>();
const cachePlaylist = new Map<string, { data: any; timestamp: number }>();
const cacheArtist = new Map<string, { data: any; timestamp: number }>();
const cacheFlixMusic = new Map<string, { data: any; timestamp: number }>();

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


function extractFeaturedArtistTokens(title: string): string[] {
  const matches = Array.from((title || '').matchAll(/\b(?:feat\.?|ft\.?|with)\s+([^\)\]]+)/gi));
  return Array.from(new Set(matches.flatMap((match) => tokenize(match[1]))));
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
  sourceType?: string,
  durationSec = 0,
  queryMatchesArtist = false,
  opts?: { playCount?: number; label?: string; isVerifiedLabel?: boolean }
): number {
  let s = 100;
  const sTitle = normalizeForMatch(title);
  const sTitleClean = normalizeForMatch(stripTrackSuffixes(title));
  const sArtist = normalizeForMatch(artist);
  const sPrimaryArtist = normalizeForMatch(artist.split(/[,&]/)[0] || '');
  const sAlbum = normalizeForMatch(album);
  const tLower = normalizeForMatch(targetTitle);
  const tClean = normalizeForMatch(stripTrackSuffixes(targetTitle));
  const aLower = normalizeForMatch(targetArtist);
  const qLower = normalizeForMatch(rawQuery);
  const label = opts?.label || '';
  const playCount = opts?.playCount || 0;
  const isVerifiedLabel = Boolean(opts?.isVerifiedLabel);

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

  const primaryArtistExact =
    Boolean(qLower) && (sPrimaryArtist === qLower || sArtist === qLower);
  const allQueryTokensInArtist =
    queryTokens.length > 0 && matchedArtistTokens === queryTokens.length;

  const titleWordsInQuery =
    titleWordArr.length > 0
      ? titleWordArr.filter((tw) => queryTokenSet.has(tw)).length / titleWordArr.length
      : 0;

  if (durationSec > 0 && durationSec < 45) {
    s -= 280;
  }

  const isNameBaitByThirdParty =
    queryMatchesArtist &&
    !aLower &&
    !isVerifiedLabel &&
    playCount < 50_000 &&
    matchedArtistTokens === 0 &&
    !allQueryTokensInArtist &&
    (sTitle === qLower || sTitleClean === qLower || (qLower.length >= 4 && sTitle.includes(qLower)));

  if (isNameBaitByThirdParty) {
    s -= 260;
  } else if (sTitle === tLower || sTitleClean === tClean || sTitle === qLower) {
    // Exact full-title matches always lead over partial matches
    s += 360;
  } else if (titleWordsInQuery === 1 && titleWordArr.length > 0 && matchedArtistTokens > 0) {
    s += 320;
  } else if (tLower.length >= 4 && (sTitle.startsWith(tLower) || sTitleClean.startsWith(tLower))) {
    // Do not reward third-party uploads whose title embeds the queried artist while artist doesn't match
    if (matchedArtistTokens === 0 && !allQueryTokensInArtist && queryMatchesArtist) {
      s -= 180;
    } else {
      s += 155;
    }
  } else if (tLower.length >= 4 && (sTitle.includes(tLower) || sTitleClean.includes(tLower))) {
    if (matchedArtistTokens === 0 && !allQueryTokensInArtist && queryMatchesArtist) {
      s -= 140;
    } else {
      s += 110;
    }
  } else if (titleWordsInQuery >= 0.8 && titleWordArr.length >= 2) {
    s += 140;
  } else if (queryTokens.length >= 2 && matchedArtistTokens === 0 && matchedTitleTokens < queryTokens.length) {
    // Partial word overlap on a multi-word song query (e.g. "Love Me Like You Do" for "Show Me Love")
    s -= 170;
  }

  // Token overlap score across the whole query
  if (queryTokens.length > 0) {
    const allRatio = matchedAny / queryTokens.length;
    s += Math.round(allRatio * 150);

    if (matchedTitleTokens > 0 && matchedArtistTokens > 0) {
      s += 110;
    } else if (allQueryTokensInArtist) {
      // Official song by the searched artist ranks strongly on top
      s += primaryArtistExact ? 240 : 175;
    } else if (matchedTitleTokens === 0 && matchedAlbumTokens === 0 && querySigTokens.length > 1) {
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
    /\b(cover|remix|karaoke|sped\s*up|slowed|8-?bit|16-?bit|tribute|lofi|lo-fi|piano|instrumental|nightcore|hardstyle|live|acoustic|vacation|deluxe|8d|reverb|dj\s+mix|type\s+beat|daycore|ambient)\b/i.test(
      qLower
    );

  if (!lookingForVariant) {
    if (isSpamCoverOrKaraoke(sTitle, sArtist, sAlbum, label)) {
      s -= 600;
    } else if (
      /\b(vacation version|live at|\(live\)|acoustic version|remix|instrumental|karaoke|sped up|slowed|nightcore|lofi|8d|ringtone|lullaby|piano|demonstration|demo version|dj mix|mashup|house mix|extended mix|daycore|ambient)\b/i.test(
        sTitle
      )
    ) {
      s -= 210;
    } else if (sTitle === sTitleClean && (matchedTitleTokens > 0 || titleWordsInQuery === 1 || allQueryTokensInArtist)) {
      s += 75;
    }
  }

  // Official popularity & verified label authority (separates global hits from unknown knockoffs)
  if (playCount >= 10_000_000) s += 260;
  else if (playCount >= 1_000_000) s += 215;
  else if (playCount >= 100_000) s += 165;
  else if (playCount >= 10_000) s += 110;
  else if (playCount >= 1_000) s += 45;
  else if (playCount > 0) s -= 40;
  else s -= 160;

  if (isVerifiedLabel) {
    s += 80;
  }

  // Boost recognized authentic artists ONLY when title or explicit artist search matched
  const isChartArtist = Array.from(TOP_GLOBAL_CHART_ARTISTS).some((art) => sArtist.includes(art));
  if (isChartArtist && !isSpamCoverOrKaraoke(sTitle, sArtist, sAlbum, label)) {
    if (matchedTitleTokens > 0 || allQueryTokensInArtist) {
      s += 95;
    } else {
      s += 20;
    }
  }

  // Prefer official label catalog sources (iTunes / Saavn) over unverified Audius community uploads
  if (!isSpamCoverOrKaraoke(sTitle, sArtist, sAlbum, label)) {
    if (sourceType === 'audius' && !lookingForVariant && !primaryArtistExact) {
      s -= 120;
    } else if ((sourceType === 'saavn' || sourceType === 'itunes') && (matchedArtistTokens > 0 || matchedTitleTokens > 0)) {
      s += sourceType === 'saavn' ? 65 : 55;
    }
  }

  return s;
}

function scoreMusicAlbum(
  alb: { title: string; artist: string; songCount?: number; id?: string },
  rawQuery: string,
  targetArtist: string
): number {
  let s = 100;
  const titleL = normalizeForMatch(alb.title || '');
  const artistL = normalizeForMatch(alb.artist || '');
  const primaryArtistL = normalizeForMatch((alb.artist || '').split(/[,&]/)[0] || '');
  const qL = normalizeForMatch(rawQuery);
  const queryTokens = tokenizeAll(rawQuery);

  if (isSpamCoverOrKaraoke(alb.title || '', alb.artist || '', '')) {
    return -500;
  }

  if (titleL === qL) s += 240;
  else if (qL.length >= 4 && titleL.startsWith(qL)) s += 130;
  else if (qL.length >= 4 && titleL.includes(qL)) s += 70;

  if (primaryArtistL === qL || artistL === qL) s += 220;
  else if (targetArtist && artistL.includes(normalizeForMatch(targetArtist))) s += 180;

  const titleSet = new Set(tokenizeAll(titleL));
  const artSet = new Set(tokenizeAll(artistL));
  let matchedArt = 0;
  let matchedTitle = 0;
  for (const t of queryTokens) {
    if (artSet.has(t) || (t.length >= 4 && artistL.includes(t))) matchedArt += 1;
    if (titleSet.has(t) || (t.length >= 4 && titleL.includes(t))) matchedTitle += 1;
  }
  if (queryTokens.length > 0) {
    s += Math.round(((matchedArt + matchedTitle) / (queryTokens.length * 1.5)) * 120);
    if (matchedArt === queryTokens.length) s += 140;
    else if (matchedArt === 0 && matchedTitle === 0) s -= 180;
  }

  const isSingleOrEp = /\s-\s*(single|ep)$/i.test(alb.title || '');
  const isLiveEventAlb = /\b(live at|artist of the year|itunes session|apple music live)\b/i.test(alb.title || '');
  if (isSingleOrEp) s -= 110;
  if (isLiveEventAlb && qL !== titleL) s -= 90;

  const count = Number(alb.songCount || 0);
  if (count >= 9 && !isSingleOrEp && !isLiveEventAlb) s += 140;
  else if (count >= 6) s += 85;
  else if (count >= 4) s += 45;
  else if (count <= 2 && titleL !== qL) s -= 65;

  if (alb.id?.startsWith('audius-')) s -= 75;
  if (/various artists/i.test(artistL)) s -= 90;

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
  const featuredArtistTokens = extractFeaturedArtistTokens(title);
  const fullQuery = [cleanTitle, primaryArtist, ...featuredArtistTokens].filter(Boolean).join(' ').trim();
  const normKey = `${fullQuery.toLowerCase().replace(/[^a-z0-9]/g, '')}:${expectedDurationSec > 0 ? Math.round(expectedDurationSec / 10) : 0}`;

  const cached = cacheYouTubeVideoIds.get(normKey);
  if (cached && Date.now() - cached.timestamp < 24 * 60 * 60 * 1000) {
    return cached.ids;
  }

  const targetTitleTokens = tokenize(cleanTitle);
  const targetArtistTokens = tokenize(primaryArtist);
  const userWantsVariant = /\b(cover|remix|karaoke|slowed|sped up|live|acoustic|instrumental|lofi)\b/i.test(
    `${title} ${artist}`
  );

  const searchAndScoreYt = async (ytQuery: string): Promise<string[]> => {
    const ytUrl = `https://www.youtube.com/results?search_query=${encodeURIComponent(ytQuery)}`;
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
    if (parsedVideos.length === 0) return [];

    const scored = parsedVideos
      .map((v) => {
        if (v.durationSec > 0 && v.durationSec < 45) return { ...v, score: -999 };
        if (v.durationSec > Math.max(720, (expectedDurationSec || 240) * 2.2)) {
          return { ...v, score: -999 };
        }

        const vTitleL = normalizeForMatch(v.title);
        const vChannelL = normalizeForMatch(v.channel);
        const vTitleTokens = new Set(tokenizeAll(v.title));
        const vChannelTokens = new Set(tokenizeAll(v.channel));
        const candidateIdentityTokens = new Set([...vTitleTokens, ...vChannelTokens]);
        if (featuredArtistTokens.some((token) => !candidateIdentityTokens.has(token))) {
          return { ...v, score: -999 };
        }

        const titleHits = targetTitleTokens.filter(
          (t) => vTitleTokens.has(t) || (t.length >= 4 && vTitleL.includes(t))
        ).length;

        if (targetTitleTokens.length > 0 && titleHits === 0) {
          return { ...v, score: -999 };
        }

        let score = 0;
        if (targetTitleTokens.length > 0) {
          score += Math.round((titleHits / targetTitleTokens.length) * 200);
        }

        let artistHits = 0;
        if (targetArtistTokens.length > 0) {
          artistHits = targetArtistTokens.filter(
            (t) => vTitleTokens.has(t) || vChannelTokens.has(t) || (t.length >= 4 && (vTitleL.includes(t) || vChannelL.includes(t)))
          ).length;
          if (artistHits === 0 || artistHits / targetArtistTokens.length < 0.5) {
            return { ...v, score: -999 };
          }
          score += Math.round((artistHits / targetArtistTokens.length) * 140);
        }

        if (v.isOfficialArtist) score += 165;
        else if (/-\s*topic$/i.test(v.channel)) score += 150;
        else if (/vevo$/i.test(v.channel)) score += 135;
        else if (v.isVerified) score += 60;

        if (/\b(official audio|audio|topic)\b/i.test(v.title) || /-\s*topic$/i.test(v.channel)) {
          score += 45;
        } else if (/\b(official\s+(?:music\s+)?video|lyric|lyrics)\b/i.test(v.title)) {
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
      .filter((v) => v.score > 70)
      .sort((a, b) => b.score - a.score);

    return scored.map((v) => v.videoId).slice(0, 5);
  };

  try {
    let verifiedIds = await searchAndScoreYt(`${fullQuery} official audio`);
    if (verifiedIds.length === 0 && fullQuery) {
      verifiedIds = await searchAndScoreYt(fullQuery);
    }
    if (verifiedIds.length > 0) {
      cacheYouTubeVideoIds.set(normKey, { ids: verifiedIds, timestamp: Date.now() });
    }
    return verifiedIds;
  } catch {
    return [];
  }
}

async function resolveItunesArtistImage(artistName: string): Promise<string> {
  const cacheKey = artistName.toLowerCase().trim();
  if (cacheArtistImages.has(cacheKey)) {
    return cacheArtistImages.get(cacheKey)!;
  }
  const data = await fetchJsonWithRetry(
    `https://itunes.apple.com/search?term=${encodeURIComponent(artistName)}&entity=album&limit=3`,
    3500,
    null
  );
  const artwork = data?.results?.[0]?.artworkUrl100;
  const highRes = artwork ? getHighResImage(artwork) : '';
  if (highRes) cacheArtistImages.set(cacheKey, highRes);
  return highRes;
}

async function fetchAppleMarketingChart(
  country: string,
  kind: 'songs' | 'albums',
  limit = 20
): Promise<any[]> {
  const data = await fetchJsonWithRetry(
    `https://rss.marketingtools.apple.com/api/v2/${encodeURIComponent(country)}/music/most-played/${limit}/${kind}.json`,
    4500,
    null
  );
  const results = Array.isArray(data?.feed?.results) ? data.feed.results : [];
  if (kind === 'albums') {
    return results.map((item: any) => ({
      id: `itunes-alb-${item.id}`,
      title: cleanHtmlEntities(item.name || 'Album'),
      artist: cleanHtmlEntities(item.artistName || 'Various Artists'),
      artistId: item.artistId ? `itunes-art-${item.artistId}` : undefined,
      coverUrl: item.artworkUrl100 ? getHighResImage(item.artworkUrl100) : '',
      year: item.releaseDate ? String(item.releaseDate).slice(0, 4) : undefined,
      songCount: 10,
      genre: item.genres?.[0]?.name,
    }));
  }

  return results.map((item: any, idx: number) => {
    const title = cleanHtmlEntities(item.name || 'Untitled');
    const artist = cleanHtmlEntities(item.artistName || 'Various Artists');
    const rawGenre = item.genres?.[0]?.name || '';
    const language = inferLanguage(undefined, artist, title, title, rawGenre);
    const { genre, mood } = detectGenreAndMood({ title, artist, album: title, language, rawGenre });
    return {
      id: `itunes-${item.id}`,
      title,
      artist,
      artistId: item.artistId ? `itunes-art-${item.artistId}` : undefined,
      album: title,
      albumId: undefined as string | undefined,
      duration: 210,
      durationFormatted: '3:30',
      coverUrl: item.artworkUrl100 ? getHighResImage(item.artworkUrl100) : '',
      audioUrl: '',
      sourceType: 'itunes' as const,
      releaseYear: item.releaseDate ? String(item.releaseDate).slice(0, 4) : undefined,
      language,
      hasLyrics: true,
      genre,
      mood,
      trackNumber: idx + 1,
    };
  });
}

const DAILY_SAAVN_HINDI_QUERIES = [
  'Bollywood Top Trending Hits',
  'Arijit Singh Latest Hits',
  'Hindi Romantic Chartbusters',
  'Pritam Bollywood Hits',
  'Shreya Ghoshal Latest Hits',
  'Atif Aslam Bollywood Hits',
  'Hindi New Releases Hits',
];

const DAILY_SAAVN_PUNJABI_QUERIES = [
  'Diljit Dosanjh Trending Hits',
  'Karan Aujla Latest Hits',
  'AP Dhillon Hits',
  'Punjabi Chartbusters',
  'Shubh Punjabi Hits',
];

// 1. Trending Songs, Featured Albums, and Top Artists for Home Screen (Live Daily Charts + UTC Day Rotation)
musicRouter.get('/trending', async (_req: Request, res: Response) => {
  const now = Date.now();
  const dayKey = new Date(now).toISOString().slice(0, 10);
  const daySeed = Math.floor(now / 86400000);

  if (cacheTrending.data && cacheTrending.dayKey === dayKey && now - cacheTrending.timestamp < 20 * 60 * 1000) {
    return res.json(cacheTrending.data);
  }

  try {
    const hindiQuery = DAILY_SAAVN_HINDI_QUERIES[daySeed % DAILY_SAAVN_HINDI_QUERIES.length];
    const punjabiQuery = DAILY_SAAVN_PUNJABI_QUERIES[daySeed % DAILY_SAAVN_PUNJABI_QUERIES.length];

    const [
      usChartRes,
      inChartRes,
      usRssSongs,
      usAlbumsChart,
      inAlbumsChart,
      hindiRes,
      punjabiRes,
      albumRes,
    ] = await Promise.all([
      fetchAppleMarketingChart('us', 'songs', 20),
      fetchAppleMarketingChart('in', 'songs', 15),
      fetchAppleMusicTopSongs('us', 20),
      fetchAppleMarketingChart('us', 'albums', 10),
      fetchAppleMarketingChart('in', 'albums', 8),
      saavnFetchJson(
        `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(hindiQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=12`,
        4500,
        { results: [] }
      ),
      saavnFetchJson(
        `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(punjabiQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=8`,
        4500,
        { results: [] }
      ),
      saavnFetchJson(
        `${SAAVN_BASE}?__call=search.getAlbumResults&q=${encodeURIComponent(hindiQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=8`,
        4500,
        { results: [] }
      ),
    ]);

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

    // Combine Apple live daily charts (Marketing Tools + RSS fallback)
    const rawGlobalCharts = usChartRes.length > 0 ? usChartRes : usRssSongs;
    const combinedCharts: any[] = [];
    const seenChartKeys = new Set<string>();
    for (let i = 0; i < Math.max(rawGlobalCharts.length, inChartRes.length); i += 1) {
      for (const item of [rawGlobalCharts[i], inChartRes[i]]) {
        if (!item || isSpamCoverOrKaraoke(item.title, item.artist, item.album || '')) continue;
        const k = normalizeForMatch(`${item.title}::${item.artist}`).replace(/[^a-z0-9]/g, '');
        if (!k || seenChartKeys.has(k)) continue;
        seenChartKeys.add(k);
        // Cross-match with JioSaavn 320kbps native audio when available
        const svMatch = saavnTrending.find((sv) => {
          const svT = normalizeForMatch(stripTrackSuffixes(sv.title)).replace(/[^a-z0-9]/g, '');
          const itT = normalizeForMatch(stripTrackSuffixes(item.title)).replace(/[^a-z0-9]/g, '');
          if (!svT || svT !== itT) return false;
          const artToks = tokenize(item.artist.split(/[,&]/)[0]);
          const svArtSet = new Set(tokenize(sv.artist));
          return artToks.some((t) => svArtSet.has(t));
        });
        if (svMatch) {
          combinedCharts.push({
            ...item,
            id: svMatch.id,
            audioUrl: svMatch.audioUrl,
            audioUrl160: svMatch.audioUrl160,
            audioUrl96: svMatch.audioUrl96,
            sourceType: 'saavn' as const,
            duration: svMatch.duration || item.duration,
            durationFormatted: svMatch.durationFormatted || item.durationFormatted,
            coverUrl: item.coverUrl || svMatch.coverUrl,
            albumId: svMatch.albumId || item.albumId,
          });
        } else {
          combinedCharts.push(item);
        }
      }
    }

    // Rotate spotlight slice deterministically per UTC day so Home Hero Banner changes daily!
    const topPool = combinedCharts.slice(0, 12);
    const rotOffset = topPool.length > 1 ? (daySeed * 3) % topPool.length : 0;
    const rotatedTop = topPool.length > 0 ? [...topPool.slice(rotOffset), ...topPool.slice(0, rotOffset)] : [];
    const restCharts = combinedCharts.slice(12);

    // Pre-resolve YouTube IDs for top 5 daily hero candidates that lack native Saavn audio
    await Promise.allSettled(
      rotatedTop
        .filter((t) => t.sourceType !== 'saavn')
        .slice(0, 5)
        .map(async (t) => {
          const ids = await resolveYouTubeVideoIds(t.title, t.artist, t.duration);
          if (ids.length > 0) {
            t.youtubeId = ids[0];
            t.youtubeIds = ids;
          }
        })
    );

    const trendingSongs: any[] = [];
    const finalSeen = new Set<string>();
    for (const item of [...rotatedTop, ...saavnTrending, ...restCharts]) {
      const k = normalizeForMatch(`${stripTrackSuffixes(item.title)}::${item.artist.split(/[,&]/)[0]}`).replace(/[^a-z0-9]/g, '');
      if (!item.id || finalSeen.has(item.id) || (k && finalSeen.has(k))) continue;
      finalSeen.add(item.id);
      if (k) finalSeen.add(k);
      trendingSongs.push(item);
      if (trendingSongs.length >= 20) break;
    }

    const saavnAlbumsMapped = (albumRes.results || [])
      .filter((alb: any) => !isSpamCoverOrKaraoke(alb.title || '', alb.subtitle || alb.artist || '', ''))
      .map((alb: any) => ({
        id: alb.id,
        title: cleanHtmlEntities(alb.title),
        artist: cleanHtmlEntities(alb.subtitle || alb.artist || 'Various Artists'),
        artistId: String(alb.artist_id || '').split(',')[0].trim() || undefined,
        coverUrl: getHighResImage(alb.image),
        year: alb.year,
        songCount: alb.list_count ? Number(alb.list_count) : 8,
      }));

    const albumPool = [...usAlbumsChart, ...inAlbumsChart, ...saavnAlbumsMapped];
    const albRot = albumPool.length > 1 ? (daySeed * 2) % albumPool.length : 0;
    const rotatedAlbums = albumPool.length > 0 ? [...albumPool.slice(albRot), ...albumPool.slice(0, albRot)] : [];
    const seenAlb = new Set<string>();
    const featuredAlbums = rotatedAlbums
      .filter((a) => {
        const k = normalizeForMatch(`${a.title}::${a.artist}`).replace(/[^a-z0-9]/g, '');
        if (!a.id || !a.title || seenAlb.has(k)) return false;
        seenAlb.add(k);
        return true;
      })
      .slice(0, 8);

    const popularArtists = [
      {
        id: 'itunes-art-390647681',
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
      dayKey,
      trendingSongs,
      featuredAlbums,
      popularArtists,
      genres,
      recentlyPlayed: trendingSongs.slice(0, 8),
    };

    if (trendingSongs.length > 0) {
      cacheTrending.data = payload;
      cacheTrending.timestamp = now;
      cacheTrending.dayKey = dayKey;
    }

    res.json(payload);
  } catch (err) {
    console.error('[MusicRouter] Error fetching trending:', err);
    res.status(500).json({ error: 'Failed to fetch trending music' });
  }
});

// 2. Search Songs, Albums, Artists, Playlists (Verified JioSaavn-only catalog + geo-unblocked + popularity/label ranking)
musicRouter.get('/search', async (req: Request, res: Response) => {
  const q = String(req.query.q || '').trim();
  const type = String(req.query.type || 'all').toLowerCase();
  if (!q) {
    return res.status(400).json({ error: 'Missing search query q' });
  }

  const cacheKey = `saavn-v8:${q.toLowerCase()}:${type}`;
  const cached = cacheSearch.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < 10 * 60 * 1000) {
    return res.json(cached.data);
  }

  try {
    const { targetTitle, targetArtist, cleanedQuery } = parseNaturalQuery(q);

    const [
      saavnSongsRes,
      saavnAutocompleteRes,
      saavnAlbumsRes,
      saavnArtistsRes,
      saavnPlaylistsRes,
      appleAlbumsRes,
      appleArtistsRes,
    ] = await Promise.all([
      saavnFetchJson(
        `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(cleanedQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=30&cc=in`,
        5500,
        { results: [] }
      ),

      type === 'all' || type === 'songs'
        ? saavnFetchJson(
            `${SAAVN_BASE}?__call=autocomplete.get&_format=json&_marker=0&cc=in&includeMetaTags=1&query=${encodeURIComponent(cleanedQuery)}`,
            4000,
            {}
          )
        : Promise.resolve({}),

      type === 'all' || type === 'albums'
        ? saavnFetchJson(
            `${SAAVN_BASE}?__call=search.getAlbumResults&q=${encodeURIComponent(cleanedQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=25&cc=in`,
            5000,
            { results: [] }
          )
        : Promise.resolve({ results: [] }),

      type === 'all' || type === 'artists'
        ? saavnFetchJson(
            `${SAAVN_BASE}?__call=search.getArtistResults&q=${encodeURIComponent(cleanedQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=15&cc=in`,
            5000,
            { results: [] }
          )
        : Promise.resolve({ results: [] }),

      type === 'all' || type === 'playlists'
        ? saavnFetchJson(
            `${SAAVN_BASE}?__call=search.getPlaylistResults&q=${encodeURIComponent(cleanedQuery)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=20&cc=in`,
            5000,
            { results: [] }
          )
        : Promise.resolve({ results: [] }),
      type === 'all' || type === 'albums'
        ? fetchJsonWithRetry(
            'https://itunes.apple.com/search?term=' + encodeURIComponent(cleanedQuery) + '&entity=album&limit=20',
            4500,
            { results: [] }
          )
        : Promise.resolve({ results: [] }),

      type === 'all' || type === 'artists'
        ? fetchJsonWithRetry(
            'https://itunes.apple.com/search?term=' + encodeURIComponent(cleanedQuery) + '&entity=musicArtist&limit=15',
            4500,
            { results: [] }
          )
        : Promise.resolve({ results: [] }),
    ]);

    const rawSaavnSongs: RawSaavnTrack[] = [...(saavnSongsRes?.results || [])];
    const existingSaavnIds = new Set(rawSaavnSongs.map((s) => s.id).filter(Boolean));

    // Fetch full track details for canonical JioSaavn autocomplete song hits not already in search.getResults
    const autoSongIds: string[] = [];
    for (const item of [
      ...(saavnAutocompleteRes?.topquery?.data || []),
      ...(saavnAutocompleteRes?.songs?.data || []),
    ]) {
      if (item?.id && (item.type === 'song' || !item.type) && !existingSaavnIds.has(item.id)) {
        existingSaavnIds.add(item.id);
        autoSongIds.push(item.id);
      }
    }

    if (autoSongIds.length > 0) {
      const detailsData = await saavnFetchJson(
        `${SAAVN_BASE}?__call=song.getDetails&pids=${encodeURIComponent(autoSongIds.slice(0, 6).join(','))}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
        3500,
        null
      );
      if (detailsData && typeof detailsData === 'object') {
        for (const pid of autoSongIds) {
          if (detailsData[pid]?.id) {
            rawSaavnSongs.push(detailsData[pid]);
          }
        }
      }
    }

    const qLower = normalizeForMatch(q);
    const lookingForVariant =
      /\b(cover|remix|karaoke|sped\s*up|slowed|8-?bit|16-?bit|tribute|lofi|lo-fi|piano|instrumental|nightcore|hardstyle|live|acoustic|vacation|deluxe|8d|reverb|dj\s+mix|type\s+beat|daycore|ambient)\b/i.test(
        qLower
      );

    const candidateSongs: any[] = [];
    for (const s of rawSaavnSongs) {
      const norm = normalizeTrack(s);
      if (!norm.audioUrl || norm.duration < 45) continue;
      if (!lookingForVariant && isSpamCoverOrKaraoke(norm.title, norm.artist, norm.album, norm.label)) {
        continue;
      }
      if (
        !lookingForVariant &&
        /\b(live at|\(live\)|karaoke|sped up|slowed|nightcore|daycore|ambient version|ringtone|lullaby|piano version|house mix|extended mix)\b/i.test(
          norm.title
        )
      ) {
        continue;
      }
      candidateSongs.push(norm);
    }

    const qNormForArtist = normalizeForMatch(q);
    const queryMatchesArtist =
      !targetArtist &&
      (TOP_GLOBAL_CHART_ARTISTS.has(qNormForArtist) ||
        (saavnArtistsRes?.results || []).some(
          (a: any) => normalizeForMatch(a.name || a.title || '') === qNormForArtist
        ));

    const scoredSongs = candidateSongs.map((song) => ({
      ...song,
      score: scoreMusicTrack(
        song.title,
        song.artist,
        song.album,
        targetTitle,
        targetArtist,
        q,
        song.sourceType,
        song.duration,
        queryMatchesArtist,
        {
          playCount: song.playCount,
          label: song.label,
          isVerifiedLabel: song.isVerifiedLabel,
        }
      ),
    }));

    scoredSongs.sort((a, b) => b.score - a.score);

    // Verify authenticity using playCount + label authority: strip unverified knockoffs when official verified songs exist
    const maxPlayCount = scoredSongs.reduce((m, s) => Math.max(m, s.playCount || 0), 0);
    const hasVerifiedHits = scoredSongs.some((s) => (s.playCount || 0) >= 10_000 || s.isVerifiedLabel);
    const hasStrongVerifiedHit = scoredSongs.some((s) => s.isVerifiedLabel && (s.playCount || 0) >= 100_000);

    const verifiedFiltered = scoredSongs.filter((song) => {
      const plays = song.playCount || 0;
      const artistNorm = normalizeForMatch(song.artist || '');
      const exactSearchedArtist =
        queryMatchesArtist &&
        (artistNorm === qNormForArtist ||
          tokenizeAll(qNormForArtist).every((token) => tokenizeAll(artistNorm).includes(token)));

      // Exact artist matches are valid catalog hits even when the provider omits
      // play-count or label metadata for an otherwise official release.
      if (exactSearchedArtist) return true;

      if (hasStrongVerifiedHit && !song.isVerifiedLabel && plays < 25_000) return false;
      if (maxPlayCount >= 100_000) {
        if (plays < 1_000 && !song.isVerifiedLabel) return false;
        if (plays === 0) return false;
      } else if (maxPlayCount >= 5_000) {
        if (plays < 100 && !song.isVerifiedLabel) return false;
      } else if (hasVerifiedHits && plays === 0 && !song.isVerifiedLabel) {
        return false;
      }
      return true;
    });

    // Never fall back to the entire noisy provider response. If no trusted
    // candidate exists, retain only strong title/artist relevance matches.
    const relevantFallback = scoredSongs.filter((song) =>
      song.isVerifiedLabel || (song.playCount || 0) >= 1_000 || song.score >= 220
    );
    const activePool = verifiedFiltered.length > 0 ? verifiedFiltered : relevantFallback;
    const bestScore = activePool[0]?.score || 0;
    const qualityFiltered =
      bestScore >= 320
        ? activePool.filter((song) => song.score >= 160)
        : bestScore >= 220
        ? activePool.filter((song) => song.score >= 100)
        : activePool;

    // Deduplicate by cleaned title + overlapping artists/duration, keeping the highest-scored official upload
    const seenByTitle = new Map<string, Array<{ artistSet: Set<string>; duration: number }>>();
    const deduplicatedSongs: any[] = [];
    for (const song of qualityFiltered) {
      const cleanT = normalizeForMatch(stripTrackSuffixes(song.title)).replace(/[^a-z0-9]/g, '');
      const artistParts = song.artist
        .split(/[,&]/)
        .map((p: string) => normalizeForMatch(p).replace(/[^a-z0-9]/g, ''))
        .filter(Boolean);
      const artistSet = new Set<string>(artistParts);
      const prevEntries = seenByTitle.get(cleanT) || [];
      const isDup = prevEntries.some((prev) => {
        const sharesArtist = artistParts.some((a: string) => prev.artistSet.has(a));
        if (!sharesArtist) return false;
        return Math.abs((prev.duration || 0) - (song.duration || 0)) <= 4 || prev.artistSet.size === artistSet.size;
      });
      if (!isDup) {
        prevEntries.push({ artistSet, duration: song.duration || 0 });
        seenByTitle.set(cleanT, prevEntries);
        deduplicatedSongs.push(song);
      }
    }

    const songs = deduplicatedSongs.slice(0, 30);

    // JioSaavn-only verified Albums
    const saavnAlbums = (saavnAlbumsRes?.results || []).map((alb: any) => ({
      id: alb.id,
      title: cleanHtmlEntities(alb.title),
      artist: cleanHtmlEntities(alb.subtitle || alb.artist || ''),
      artistId: String(alb.artist_id || '').split(',')[0].trim() || undefined,
      coverUrl: getHighResImage(alb.image),
      year: alb.year,
      songCount: alb.list_count ? Number(alb.list_count) : 0,
    }));

    const appleAlbums = (appleAlbumsRes?.results || [])
      .filter((alb: any) => alb.collectionId && alb.collectionName)
      .map((alb: any) => ({
        id: 'itunes-alb-' + alb.collectionId,
        title: cleanHtmlEntities(alb.collectionName),
        artist: cleanHtmlEntities(alb.artistName || ''),
        coverUrl: getHighResImage(alb.artworkUrl100),
        year: alb.releaseDate ? String(alb.releaseDate).slice(0, 4) : '',
      }));

    const scoredAlbums = [...saavnAlbums, ...appleAlbums]
      .filter((alb: any) => alb.title && !isSpamCoverOrKaraoke(alb.title, alb.artist || '', ''))
      .map((alb: any) => ({
        alb,
        score: scoreMusicAlbum(alb, q, targetArtist),
      }))
      .sort((a: any, b: any) => b.score - a.score);

    const bestAlbScore = scoredAlbums[0]?.score || 0;
    const seenAlbKeys = new Set<string>();
    const albums = scoredAlbums
      .filter(({ score }: any) => (bestAlbScore >= 220 ? score >= 50 : true))
      .map(({ alb }: any) => alb)
      .filter((alb: any) => {
        const cleanAlbTitle = normalizeForMatch(alb.title).replace(/\s*\((?:explicit|clean|deluxe)\)/gi, '');
        const k = `${cleanAlbTitle}::${(alb.artist || '').toLowerCase()}`.replace(/[^a-z0-9]/g, '');
        if (!alb.title || seenAlbKeys.has(k)) return false;
        seenAlbKeys.add(k);
        return true;
      })
      .slice(0, 24);

    // JioSaavn-only verified Artists
    const qNorm = normalizeForMatch(q);
    const seenArtKeys = new Set<string>();
    const appleArtists = (appleArtistsRes?.results || [])
      .filter((art: any) => art.artistId && art.artistName)
      .map((art: any) => ({
        id: 'itunes-art-' + art.artistId,
        name: cleanHtmlEntities(art.artistName),
        imageUrl: '',
        followers: 'Artist',
      }));

    const artists = [
      ...(saavnArtistsRes?.results || []).map((art: any) => ({
        id: String(art.id || '').split(',')[0].trim(),
        name: cleanHtmlEntities(art.name || art.title),
        imageUrl: getHighResImage(art.image),
        followers: art.followers_count ? String(Number(art.followers_count).toLocaleString()) + ' Followers' : 'Verified Artist',
      })),
      ...appleArtists,
    ]
      .filter((art: any) => {
        const nm = art.name || art.title || '';
        return nm && !isSpamCoverOrKaraoke(nm, nm, '') && !/karaoke|arcade player|backing business|tribute/i.test(nm);
      })
      .filter((art: any) => {
        const k = art.name.toLowerCase().replace(/[^a-z0-9]/g, '');
        if (!k || seenArtKeys.has(k)) return false;
        seenArtKeys.add(k);
        return true;
      })
      .sort((a: any, b: any) => {
        const aL = normalizeForMatch(a.name);
        const bL = normalizeForMatch(b.name);
        const aScore = (aL === qNorm ? 300 : aL.startsWith(qNorm) ? 150 : 0) + (a.imageUrl ? 20 : 0);
        const bScore = (bL === qNorm ? 300 : bL.startsWith(qNorm) ? 150 : 0) + (b.imageUrl ? 20 : 0);
        return bScore - aScore;
      })
      .slice(0, 15);

    // JioSaavn-only verified Playlists
    const seenPlKeys = new Set<string>();
    const playlists = (saavnPlaylistsRes?.results || [])
      .map((pl: any) => ({
        id: pl.id,
        title: cleanHtmlEntities(pl.title),
        creator: cleanHtmlEntities(pl.subtitle || ''),
        coverUrl: getHighResImage(pl.image),
        trackCount: pl.list_count ? Number(pl.list_count) : 0,
      }))
      .filter((pl: any) => {
        if (!pl.id || !pl.title || !pl.creator || isSpamCoverOrKaraoke(pl.title, pl.creator, '')) return false;
        // Search results should not promote anonymous/user-made playlist uploads
        // as if they were official editorial collections.
        const officialCreator = /jiosaavn|\bsaavn\b|official|editorial|music\s*team|\bcharts?\b/i.test(pl.creator);
        if (!officialCreator && !VERIFIED_LABEL_RE.test(pl.creator)) return false;
        const k = `${pl.title.toLowerCase()}::${pl.creator.toLowerCase()}`.replace(/[^a-z0-9]/g, '');
        if (seenPlKeys.has(k)) return false;
        seenPlKeys.add(k);
        return true;
      })
      .sort((a: any, b: any) => (b.trackCount || 0) - (a.trackCount || 0))
      .slice(0, 20);

    const payload = {
      query: q,
      songs,
      albums,
      artists,
      playlists,
    };

    if (songs.length > 0 || albums.length > 0 || artists.length > 0 || playlists.length > 0) {
      cacheSearch.set(cacheKey, { data: payload, timestamp: Date.now() });
    }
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
  const requestedVideoId = String(req.query.videoId || '').trim();
  const duration = Number(req.query.duration || 0);
  if (!title && !requestedVideoId) return res.status(400).json({ error: 'Missing title' });

  // If caller already identified an exact YouTube videoId, resolve that video's audio directly first.
  if (/^[A-Za-z0-9_-]{11}$/.test(requestedVideoId)) {
    const directStream = await resolveYouTubeAudioStream(requestedVideoId, title, artist, duration, true);
    if (directStream) {
      return res.json({
        found: true,
        sourceType: 'youtube',
        youtubeId: requestedVideoId,
        directAudioUrl: directStream.url,
        audioMimeType: directStream.mimeType,
        audioBitrate: directStream.bitrate,
        duration: directStream.duration || duration || undefined,
        title,
        artist,
        matchVerified: true,
        resolvedTitle: title,
        resolvedArtist: artist,
        resolvedDuration: directStream.duration || duration || 0,
      });
    }
  }

  const cleanTitle = stripTrackSuffixes(title);
  const primaryArtist = artist.split(/[,&]/)[0].trim();
  const featuredArtistTokens = extractFeaturedArtistTokens(title);

  // Check if JioSaavn has an authentic studio release with matching artist & duration (enables direct <audio> background play)
  try {
    const svRes = await saavnFetchJson(
      `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent([cleanTitle, primaryArtist, ...featuredArtistTokens].filter(Boolean).join(' '))}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=10&cc=in`,
      3500,
      { results: [] }
    );

    const targetTitleKey = normalizeForMatch(cleanTitle).replace(/[^a-z0-9]/g, '');
    const targetArtTokens = tokenize(primaryArtist);

    const matches: any[] = [];
    for (const raw of svRes.results || []) {
      const sv = normalizeTrack(raw);
      if (!sv.audioUrl || isSpamCoverOrKaraoke(sv.title, sv.artist, sv.album, sv.label)) continue;
      const svTitleKey = normalizeForMatch(stripTrackSuffixes(sv.title)).replace(/[^a-z0-9]/g, '');
      if (svTitleKey !== targetTitleKey) continue;
      const svArtTokens = new Set(tokenize(sv.artist));
      const artistOverlap = targetArtTokens.filter((token) => svArtTokens.has(token)).length;
      if (targetArtTokens.length > 0 &&
        (artistOverlap === 0 || artistOverlap / targetArtTokens.length < 0.5)
      ) continue;
      const featuredNames = (raw.more_info?.artistMap?.featured_artists || []).map((a: any) => cleanHtmlEntities(a.name));
      const candidateIdentityTokens = new Set([
        ...tokenize(sv.title),
        ...tokenize(sv.artist),
        ...tokenize(featuredNames.join(' ')),
      ]);
      if (featuredArtistTokens.some((token) => !candidateIdentityTokens.has(token))) continue;
      if (duration > 30 && sv.duration > 30 && Math.abs(sv.duration - duration) > 15) continue;
      matches.push({ ...sv, resolvedFeaturedArtists: featuredNames });
    }

    matches.sort((a, b) => (b.playCount || 0) - (a.playCount || 0));
    if (matches.length > 0) {
      const best = matches[0];
      return res.json({
        found: true,
        sourceType: 'saavn',
        directAudioUrl: best.audioUrl,
        audioUrl160: best.audioUrl160,
        audioUrl96: best.audioUrl96,
        duration: best.duration,
        title,
        artist,
        matchVerified: true,
        resolvedTitle: best.title,
        resolvedArtist: [best.artist, ...(best.resolvedFeaturedArtists || [])].filter(Boolean).join(', '),
        resolvedDuration: best.duration,
      });
    }
  } catch {
    // Proceed to YouTube verification
  }

  // Exact-match Audius direct stream fallback. Never accept a same-title result by itself.
  try {
    const audQuery = [cleanTitle, primaryArtist, ...featuredArtistTokens].filter(Boolean).join(' ');
    const audRes = await fetch(
      `${AUDIUS_BASE}/tracks/search?query=${encodeURIComponent(audQuery)}&app_name=Rhythm&limit=8`,
      { signal: AbortSignal.timeout(4200) }
    ).then((r) => (r.ok ? r.json() : { data: [] })).catch(() => ({ data: [] }));

    const targetTitleKey = normalizeForMatch(cleanTitle).replace(/[^a-z0-9]/g, '');
    const targetArtistTokens = tokenize(primaryArtist);
    for (const raw of audRes?.data || []) {
      const aud = normalizeAudiusTrack(raw);
      if (!aud.audioUrl || isSpamCoverOrKaraoke(aud.title, aud.artist, aud.album)) continue;
      const audTitleKey = normalizeForMatch(stripTrackSuffixes(aud.title)).replace(/[^a-z0-9]/g, '');
      if (!targetTitleKey || audTitleKey !== targetTitleKey) continue;

      const candidateTokens = new Set([...tokenize(aud.title), ...tokenize(aud.artist)]);
      if (featuredArtistTokens.some((token) => !candidateTokens.has(token))) continue;

      const audArtistTokens = new Set(tokenize(aud.artist));
      const artistOverlap = targetArtistTokens.filter((token) => audArtistTokens.has(token)).length;
      if (targetArtistTokens.length > 0 &&
        (artistOverlap === 0 || artistOverlap / targetArtistTokens.length < 0.5)
      ) continue;
      if (duration > 30 && aud.duration > 30 && Math.abs(aud.duration - duration) > 15) continue;

      return res.json({
        found: true,
        sourceType: 'audius',
        directAudioUrl: aud.audioUrl,
        duration: aud.duration,
        title,
        artist,
        matchVerified: true,
        resolvedTitle: aud.title,
        resolvedArtist: aud.artist,
        resolvedDuration: aud.duration,
      });
    }
  } catch {
    // Continue to the non-direct YouTube lookup only when no verified direct stream exists.
  }

  const ids = await resolveYouTubeVideoIds(title, artist, duration);
  for (const videoId of ids.slice(0, 2)) {
    const stream = await resolveYouTubeAudioStream(videoId, title, artist, duration);
    if (!stream) continue;
    return res.json({
      found: true,
      sourceType: 'youtube',
      youtubeId: videoId,
      youtubeIds: ids,
      directAudioUrl: stream.url,
      audioMimeType: stream.mimeType,
      audioBitrate: stream.bitrate,
      duration: stream.duration || duration || undefined,
      title,
      artist,
      matchVerified: true,
      // The resolver has independently checked the actual YouTube title, channel and duration.
      // Echo the requested canonical identity so the Android client can apply the same strict match.
      resolvedTitle: title,
      resolvedArtist: artist,
      resolvedDuration: stream.duration || duration || 0,
    });
  }

  // Never return an embed/watch page as if it were an audio stream.
  return res.json({ found: false, youtubeIds: ids });
});


/**
 * Resolve a verified YouTube result to a direct audio-only CDN URL.
 * Search results are never treated as playable URLs: youtube.com/embed is not an audio stream.
 */
async function resolveYouTubeAudioStream(
  videoId: string,
  title: string,
  artist: string,
  expectedDurationSec: number,
  skipIdentityCheck = false
): Promise<{ url: string; mimeType: string; bitrate: number; duration: number } | null> {
  const titleTokens = tokenize(stripTrackSuffixes(title));
  const artistTokens = tokenize(artist.split(/[,&]/)[0] || '');
  const clients = [
    {
      name: 'ANDROID_VR',
      version: '1.61.48',
      headerName: '28',
      endpoint: 'https://music.youtube.com/youtubei/v1/player?prettyPrint=false',
      userAgent: 'com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)',
      client: {
        clientName: 'ANDROID_VR',
        clientVersion: '1.61.48',
        deviceMake: 'Oculus',
        deviceModel: 'Quest 3',
        androidSdkVersion: 32,
        osName: 'Android',
        osVersion: '12',
        hl: 'en',
        gl: 'US',
      },
    },
    {
      name: 'IOS',
      version: '21.26.4',
      headerName: '5',
      endpoint: 'https://www.youtube.com/youtubei/v1/player?prettyPrint=false',
      userAgent: 'com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)',
      client: {
        clientName: 'IOS',
        clientVersion: '21.26.4',
        deviceMake: 'Apple',
        deviceModel: 'iPhone16,2',
        osName: 'iPhone',
        osVersion: '18.3.2.22D82',
        hl: 'en',
        gl: 'US',
      },
    },
    {
      name: 'ANDROID',
      version: '20.10.38',
      headerName: '3',
      endpoint: 'https://www.youtube.com/youtubei/v1/player?prettyPrint=false',
      userAgent: 'com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip',
      client: {
        clientName: 'ANDROID',
        clientVersion: '20.10.38',
        androidSdkVersion: 35,
        osName: 'Android',
        osVersion: '15',
        hl: 'en',
        gl: 'US',
      },
    },
    {
      name: 'IOS_PRODUCER',
      version: '0.10',
      headerName: '92',
      endpoint: 'https://www.youtube.com/youtubei/v1/player?prettyPrint=false',
      userAgent: 'com.google.ios.youtubeproducer/0.10 (iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X;)',
      client: {
        clientName: 'IOS_PRODUCER',
        clientVersion: '0.10',
        deviceMake: 'Apple',
        deviceModel: 'iPhone16,2',
        osName: 'iPhone',
        osVersion: '18.6.2.22G100',
        hl: 'en',
        gl: 'US',
      },
    },
  ];

  for (const client of clients) {
    try {
      const response = await fetch(client.endpoint, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'User-Agent': client.userAgent,
          'X-YouTube-Client-Name': client.headerName,
          'X-YouTube-Client-Version': client.version,
          Origin: client.endpoint.includes('music.') ? 'https://music.youtube.com' : 'https://www.youtube.com',
          Referer: client.endpoint.includes('music.') ? 'https://music.youtube.com/' : 'https://www.youtube.com/',
        },
        body: JSON.stringify({
          videoId,
          context: { client: client.client },
          contentCheckOk: true,
          racyCheckOk: true,
        }),
        signal: AbortSignal.timeout(6500),
      });
      if (!response.ok) continue;
      const payload: any = await response.json();
      if (payload?.playabilityStatus?.status !== 'OK') continue;

      const details = payload.videoDetails || {};
      const actualTitle = String(details.title || '');
      const actualArtist = String(details.author || '');
      const actualDuration = Number(details.lengthSeconds || 0);
      if (!skipIdentityCheck) {
        const actualTitleTokens = new Set(tokenize(stripTrackSuffixes(actualTitle)));
        const identityTokens = new Set([...tokenize(actualArtist), ...tokenize(actualTitle)]);

        const titleHits = titleTokens.filter((token) => actualTitleTokens.has(token)).length;
        const artistHits = artistTokens.filter((token) => identityTokens.has(token)).length;
        if (titleTokens.length > 0 && titleHits / titleTokens.length < 0.7) continue;
        if (artistTokens.length > 0 && (artistHits === 0 || artistHits / artistTokens.length < 0.5)) continue;
        if (expectedDurationSec > 30 && actualDuration > 30 &&
          Math.abs(actualDuration - expectedDurationSec) > 15) continue;
      }

      const formats = (payload.streamingData?.adaptiveFormats || [])
        .filter((format: any) =>
          typeof format.url === 'string' &&
          format.url.startsWith('https://') &&
          String(format.mimeType || '').toLowerCase().startsWith('audio/') &&
          !format.signatureCipher && !format.cipher
        )
        .sort((a: any, b: any) => Number(b.bitrate || 0) - Number(a.bitrate || 0));

      const best = formats[0];
      if (best?.url) {
        return {
          url: best.url,
          mimeType: String(best.mimeType || 'audio/mp4').split(';')[0].trim(),
          bitrate: Number(best.bitrate || 0),
          duration: actualDuration,
        };
      }

      const hls = payload.streamingData?.hlsManifestUrl;
      if (typeof hls === 'string' && hls.startsWith('https://')) {
        return {
          url: hls,
          mimeType: 'application/x-mpegURL',
          bitrate: 128000,
          duration: actualDuration,
        };
      }
    } catch {
      // Try the next supported YouTube client.
    }
  }
  return null;
}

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
  Phonk: {
    Energetic: ['Kordhell', 'DVRST', 'INTERWORLD', 'MoonDeity', 'Dxrk ダーク', 'Playaphonk'],
    Party: ['Kordhell', 'DVRST', 'INTERWORLD', 'MoonDeity', 'Pharmacist'],
    Chill: ['DVRST', 'INTERWORLD', 'Kordhell'],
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
  const genre = detected.genre;
  const mood = detected.mood;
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
    // Always include the current artist so autoplay can continue with the same
    // artist when suitable, instead of relying only on broad genre seed searches.
    if (primaryArtist) pickedQueries.push(`${primaryArtist} best songs`);

    const useSaavnHeavy = /Hindi|Punjabi|Tamil|Telugu/i.test(language) || genre === 'Bollywood' || genre === 'Punjabi' || genre === 'Sufi & Soul';

    const fetches = pickedQueries.flatMap((qStr) => {
      const jobs: Promise<any[]>[] = [];
      if (useSaavnHeavy || /indian|hindi|punjabi|bollywood|lofi/i.test(qStr)) {
        jobs.push(
          saavnFetchJson(
            `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(qStr)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=8&cc=in`,
            4500,
            { results: [] }
          ).then((d) =>
            (d.results || [])
              .map((s: RawSaavnTrack) => normalizeTrack(s))
              .filter((t: any) => t.audioUrl && !isSpamCoverOrKaraoke(t.title, t.artist, t.album, t.label))
          )
        );
      }
      if (!useSaavnHeavy) {
        jobs.push(
          fetchJsonWithRetry(
            `https://itunes.apple.com/search?term=${encodeURIComponent(qStr)}&entity=song&limit=8`,
            4500,
            { results: [] }
          ).then((d) =>
            (d?.results || [])
              .filter((it: any) => it.trackName && !isSpamCoverOrKaraoke(it.trackName, it.artistName || '', it.collectionName || ''))
              .map(normalizeItunesTrack)
          )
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

        // Keep autoplay inside the current genre; mood and artist are secondary.
        const sameGenre = normalizeForMatch(t.genre) === normalizeForMatch(genre);
        if (!sameGenre) return { track: t, rScore: -999 };

        let rScore = 100;
        if (t.mood === mood) rScore += 130;
        if (t.language === language) rScore += 35;
        const candidateArtist = normalizeForMatch(t.artist.split(/[,&]/)[0]);
        const sourceArtist = normalizeForMatch(primaryArtist);
        if (candidateArtist && sourceArtist && candidateArtist === sourceArtist) rScore += 115;
        else if (candidateArtist && sourceArtist && (candidateArtist.includes(sourceArtist) || sourceArtist.includes(candidateArtist))) rScore += 65;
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

    const data = await saavnFetchJson(
      `${SAAVN_BASE}?__call=song.getDetails&pids=${encodeURIComponent(id)}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
      5000,
      null
    );
    const raw = data?.[id];
    if (!raw) return res.status(404).json({ error: 'Song not found' });

    res.json(normalizeTrack(raw));
  } catch (err) {
    console.error('[MusicRouter] Song details error:', err);
    res.status(500).json({ error: 'Failed to fetch song details' });
  }
});

// 4. Album Details with Tracklist (Supports iTunes, Audius & JioSaavn albums with caching + cross-fallback)
musicRouter.get('/album', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  const titleHint = String(req.query.title || '').trim();
  const artistHint = String(req.query.artist || '').trim();
  if (!id) return res.status(400).json({ error: 'Missing album id' });

  const cached = cacheAlbum.get(id);
  if (cached && Date.now() - cached.timestamp < 15 * 60 * 1000) {
    return res.json(cached.data);
  }

  try {
    if (id.startsWith('audius-alb-') || id.startsWith('audius-pl-')) {
      const rawId = id.replace(/^audius-(?:alb|pl)-/, '');
      const [plInfoRes, plTracksRes] = await Promise.all([
        fetch(`${AUDIUS_BASE}/playlists/${encodeURIComponent(rawId)}?app_name=Rhythm`, {
          signal: AbortSignal.timeout(5000),
        })
          .then((r) => r.json())
          .catch(() => ({ data: [] })),
        fetch(`${AUDIUS_BASE}/playlists/${encodeURIComponent(rawId)}/tracks?app_name=Rhythm`, {
          signal: AbortSignal.timeout(5000),
        })
          .then((r) => r.json())
          .catch(() => ({ data: [] })),
      ]);

      const pl = Array.isArray(plInfoRes?.data) ? plInfoRes.data[0] : plInfoRes?.data;
      const tracks = (plTracksRes?.data || []).map((t: any, idx: number) =>
        normalizeAudiusTrack(t, idx)
      );
      if (!pl && tracks.length === 0) return res.status(404).json({ error: 'Album not found' });

      const meta = pl ? normalizeAudiusCollection(pl) : null;
      const payload = {
        id,
        title: meta?.title || tracks[0]?.album || 'Audius Album',
        artist: meta?.creator || tracks[0]?.artist || 'Audius Artist',
        artistId: pl?.user?.id ? `audius-art-${pl.user.id}` : undefined,
        coverUrl: meta?.coverUrl || tracks[0]?.coverUrl || '',
        year: meta?.year,
        songCount: tracks.length,
        genre: tracks[0]?.genre,
        songs: tracks,
      };
      if (tracks.length > 0) cacheAlbum.set(id, { data: payload, timestamp: Date.now() });
      return res.json(payload);
    }

    if (id.startsWith('itunes-alb-')) {
      const numericId = id.replace('itunes-alb-', '');
      let itRes = await fetchJsonWithRetry(
        `https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=song&limit=100`,
        5500,
        { results: [] }
      );
      let results: any[] = itRes?.results || [];

      if (results.length === 0 && (titleHint || artistHint)) {
        const searchTerm = `${titleHint} ${artistHint}`.trim();
        const searchAlb = await fetchJsonWithRetry(
          `https://itunes.apple.com/search?term=${encodeURIComponent(searchTerm)}&entity=album&limit=3`,
          5000,
          { results: [] }
        );
        const colId = searchAlb?.results?.[0]?.collectionId;
        if (colId) {
          itRes = await fetchJsonWithRetry(
            `https://itunes.apple.com/lookup?id=${encodeURIComponent(String(colId))}&entity=song&limit=100`,
            5500,
            { results: [] }
          );
          results = itRes?.results || [];
        }
      }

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

      const payload = {
        id,
        title: cleanHtmlEntities(col.collectionName || titleHint || 'Album'),
        artist: cleanHtmlEntities(col.artistName || artistHint || 'Various Artists'),
        artistId: col.artistId ? `itunes-art-${col.artistId}` : undefined,
        coverUrl: getHighResImage(col.artworkUrl100),
        year: col.releaseDate ? String(new Date(col.releaseDate).getFullYear()) : undefined,
        releaseDate: col.releaseDate ? String(col.releaseDate).slice(0, 10) : undefined,
        albumType: /\s-\s*single$/i.test(col.collectionName || '') || tracks.length <= 2
          ? 'Single'
          : /\s-\s*ep$/i.test(col.collectionName || '') || tracks.length <= 5
            ? 'EP'
            : /various artists/i.test(col.artistName || '')
              ? 'Compilation'
              : 'Album',
        songCount: tracks.length,
        totalMinutes: Math.max(1, Math.round(tracks.reduce((acc: number, t: any) => acc + (t.duration || 0), 0) / 60)),
        genre: col.primaryGenreName,
        songs: tracks,
      };
      if (tracks.length > 0) cacheAlbum.set(id, { data: payload, timestamp: Date.now() });
      return res.json(payload);
    }

    const data = await saavnFetchJson(
      `${SAAVN_BASE}?__call=content.getAlbumDetails&albumid=${encodeURIComponent(id)}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
      5000,
      null
    );
    if (data && data.title) {
      const tracks = (data.list || data.songs || [])
        .map((raw: RawSaavnTrack, idx: number) => normalizeTrack(raw, idx))
        .filter((t: any) => Boolean(t.audioUrl));

      const albTitle = cleanHtmlEntities(data.title);
      const albArtist = cleanHtmlEntities(data.subtitle || data.primary_artists || 'Various Artists');
      const payload = {
        id: data.id || id,
        title: albTitle,
        artist: albArtist,
        artistId: String(data.primary_artists_id || '').split(',')[0].trim() || undefined,
        coverUrl: getHighResImage(data.image),
        year: data.year,
        releaseDate: data.release_date || data.year,
        albumType: tracks.length <= 2 ? 'Single' : tracks.length <= 5 ? 'EP' : /various artists/i.test(albArtist) ? 'Compilation' : 'Album',
        songCount: tracks.length,
        totalMinutes: Math.max(1, Math.round(tracks.reduce((acc: number, t: any) => acc + (t.duration || 0), 0) / 60)),
        genre: tracks[0]?.genre,
        songs: tracks,
      };
      if (tracks.length > 0) cacheAlbum.set(id, { data: payload, timestamp: Date.now() });
      return res.json(payload);
    }

    // Fallback: try JioSaavn playlist details in case a playlist ID was routed to /album
    const plRes = await saavnFetchJson(
      `${SAAVN_BASE}?__call=playlist.getDetails&listid=${encodeURIComponent(id)}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
      5000,
      null
    );
    if (plRes && plRes.title) {
      const tracks = (plRes.list || plRes.songs || [])
        .map((raw: RawSaavnTrack, idx: number) => normalizeTrack(raw, idx))
        .filter((t: any) => Boolean(t.audioUrl));
      const payload = {
        id: plRes.id || id,
        title: cleanHtmlEntities(plRes.title),
        artist: cleanHtmlEntities(plRes.subtitle || 'Rhythm Curated'),
        coverUrl: getHighResImage(plRes.image),
        songCount: tracks.length,
        genre: tracks[0]?.genre,
        songs: tracks,
      };
      if (tracks.length > 0) cacheAlbum.set(id, { data: payload, timestamp: Date.now() });
      return res.json(payload);
    }

    return res.status(404).json({ error: 'Album not found' });
  } catch (err) {
    console.error('[MusicRouter] Album details error:', err);
    res.status(500).json({ error: 'Failed to fetch album details' });
  }
});

// 5. Playlist Details with Tracklist (Supports JioSaavn, iTunes, and Audius playlists with caching + cross-fallback)
musicRouter.get('/playlist', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  if (!id) return res.status(400).json({ error: 'Missing playlist id' });

  const cached = cachePlaylist.get(id);
  if (cached && Date.now() - cached.timestamp < 15 * 60 * 1000) {
    return res.json(cached.data);
  }

  try {
    if (id.startsWith('audius-pl-') || id.startsWith('audius-alb-')) {
      const rawId = id.replace(/^audius-(?:pl|alb)-/, '');
      const [plInfoRes, plTracksRes] = await Promise.all([
        fetch(`${AUDIUS_BASE}/playlists/${encodeURIComponent(rawId)}?app_name=Rhythm`, {
          signal: AbortSignal.timeout(5000),
        })
          .then((r) => r.json())
          .catch(() => ({ data: [] })),
        fetch(`${AUDIUS_BASE}/playlists/${encodeURIComponent(rawId)}/tracks?app_name=Rhythm`, {
          signal: AbortSignal.timeout(5000),
        })
          .then((r) => r.json())
          .catch(() => ({ data: [] })),
      ]);

      const pl = Array.isArray(plInfoRes?.data) ? plInfoRes.data[0] : plInfoRes?.data;
      const tracks = (plTracksRes?.data || []).map((t: any, idx: number) =>
        normalizeAudiusTrack(t, idx)
      );
      if (!pl && tracks.length === 0) return res.status(404).json({ error: 'Playlist not found' });

      const meta = pl ? normalizeAudiusCollection(pl) : null;
      const totalSec = tracks.reduce((acc: number, t: any) => acc + (t.duration || 0), 0);
      const payload = {
        id,
        title: meta?.title || 'Audius Playlist',
        creator: meta?.creator || 'Audius Curator',
        description: cleanHtmlEntities(pl?.description || `${tracks.length} direct tracks via Audius`),
        coverUrl: meta?.coverUrl || tracks[0]?.coverUrl || '',
        trackCount: tracks.length,
        durationFormatted: formatDuration(totalSec),
        tracks,
        isAlbum: id.startsWith('audius-alb-'),
        year: meta?.year,
      };
      if (tracks.length > 0) cachePlaylist.set(id, { data: payload, timestamp: Date.now() });
      return res.json(payload);
    }

    if (id.startsWith('itunes-alb-')) {
      const numericId = id.replace('itunes-alb-', '');
      const itRes = await fetchJsonWithRetry(
        `https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=song&limit=100`,
        5500,
        { results: [] }
      );
      const results = itRes?.results || [];
      const col = results.find((r: any) => r.wrapperType === 'collection') || results[0];
      if (!col) return res.status(404).json({ error: 'Playlist not found' });

      const tracks = results
        .filter((r: any) => r.wrapperType === 'track' && r.trackName)
        .sort((a: any, b: any) => {
          const discDiff = (a.discNumber || 1) - (b.discNumber || 1);
          if (discDiff !== 0) return discDiff;
          return (a.trackNumber || 0) - (b.trackNumber || 0);
        })
        .map(normalizeItunesTrack);
      const totalSec = tracks.reduce((acc: number, t: any) => acc + (t.duration || 0), 0);

      const payload = {
        id,
        title: cleanHtmlEntities(col.collectionName || 'Album'),
        creator: cleanHtmlEntities(col.artistName || 'Artist'),
        description: `${col.primaryGenreName || 'Music'} · ${tracks.length} tracks`,
        coverUrl: getHighResImage(col.artworkUrl100),
        trackCount: tracks.length,
        durationFormatted: formatDuration(totalSec),
        tracks,
        isAlbum: true,
      };
      if (tracks.length > 0) cachePlaylist.set(id, { data: payload, timestamp: Date.now() });
      return res.json(payload);
    }

    const data = await saavnFetchJson(
      `${SAAVN_BASE}?__call=playlist.getDetails&listid=${encodeURIComponent(id)}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
      5000,
      null
    );
    if (data && data.title) {
      const tracks = (data.list || data.songs || [])
        .map(normalizeTrack)
        .filter((t: any) => Boolean(t.audioUrl));

      const totalSec = tracks.reduce((acc: number, t: any) => acc + (t.duration || 0), 0);

      const payload = {
        id: data.id || id,
        title: cleanHtmlEntities(data.title),
        creator: cleanHtmlEntities(data.subtitle || 'Rhythm Curated'),
        description: cleanHtmlEntities(data.header_desc || data.description || ''),
        coverUrl: getHighResImage(data.image),
        trackCount: tracks.length,
        durationFormatted: formatDuration(totalSec),
        tracks,
      };
      if (tracks.length > 0) cachePlaylist.set(id, { data: payload, timestamp: Date.now() });
      return res.json(payload);
    }

    // Fallback: try JioSaavn album details if an album ID was passed to /playlist
    const albRes = await saavnFetchJson(
      `${SAAVN_BASE}?__call=content.getAlbumDetails&albumid=${encodeURIComponent(id)}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
      5000,
      null
    );
    if (albRes && albRes.title) {
      const tracks = (albRes.list || albRes.songs || [])
        .map((raw: RawSaavnTrack, idx: number) => normalizeTrack(raw, idx))
        .filter((t: any) => Boolean(t.audioUrl));
      const totalSec = tracks.reduce((acc: number, t: any) => acc + (t.duration || 0), 0);
      const payload = {
        id: albRes.id || id,
        title: cleanHtmlEntities(albRes.title),
        creator: cleanHtmlEntities(albRes.subtitle || albRes.primary_artists || 'Various Artists'),
        description: cleanHtmlEntities(albRes.year ? `Album · ${albRes.year}` : 'Official Album'),
        coverUrl: getHighResImage(albRes.image),
        trackCount: tracks.length,
        durationFormatted: formatDuration(totalSec),
        tracks,
        isAlbum: true,
        year: albRes.year,
      };
      if (tracks.length > 0) cachePlaylist.set(id, { data: payload, timestamp: Date.now() });
      return res.json(payload);
    }

    return res.status(404).json({ error: 'Playlist not found' });
  } catch (err) {
    console.error('[MusicRouter] Playlist details error:', err);
    res.status(500).json({ error: 'Failed to fetch playlist details' });
  }
});

function sortArtistAlbumsOfficialFirst(albums: any[]) {
  return [...albums].sort((a, b) => {
    const aIsSingle = /\s-\s*(single|ep)$/i.test(a.title) || (a.songCount || 0) <= 3;
    const bIsSingle = /\s-\s*(single|ep)$/i.test(b.title) || (b.songCount || 0) <= 3;
    if (aIsSingle !== bIsSingle) return aIsSingle ? 1 : -1;
    const countDiff = (b.songCount || 0) - (a.songCount || 0);
    if (Math.abs(countDiff) >= 4) return countDiff;
    return Number(b.year || 0) - Number(a.year || 0);
  });
}

// 6. Artist Page Details (Supports iTunes, JioSaavn & Audius artists with robust name fallback & caching)
musicRouter.get('/artist', async (req: Request, res: Response) => {
  const rawId = String(req.query.id || '').trim();
  const id = rawId.split(',')[0].trim();
  const name = String(req.query.name || '').trim();
  if (!id && !name) return res.status(400).json({ error: 'Missing artist id or name' });

  const artistCacheKey = `${id}::${name.toLowerCase()}`;
  const cachedArtist = cacheArtist.get(artistCacheKey);
  if (cachedArtist && Date.now() - cachedArtist.timestamp < 15 * 60 * 1000) {
    return res.json(cachedArtist.data);
  }

  try {
    // Handle iTunes Artist IDs directly (and gracefully enrich/fall through if sparse/stale ID!)
    if (id.startsWith('itunes-art-')) {
      const numericId = id.replace('itunes-art-', '');
      const [songsLookup, albumsLookup] = await Promise.all([
        fetchJsonWithRetry(
          `https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=song&limit=30`,
          5500,
          { results: [] }
        ),
        fetchJsonWithRetry(
          `https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=album&limit=40`,
          5500,
          { results: [] }
        ),
      ]);

      const artistObj =
        (songsLookup?.results || []).find((r: any) => r.wrapperType === 'artist') ||
        (albumsLookup?.results || []).find((r: any) => r.wrapperType === 'artist');

      const resolvedName = cleanHtmlEntities(artistObj?.artistName || name || 'Artist');

      const seenTracks = new Set<string>();
      const popularTracks = (songsLookup?.results || [])
        .filter((r: any) => r.wrapperType === 'track' && r.trackName && (r.trackTimeMillis || 0) >= 45000)
        .map(normalizeItunesTrack)
        .filter((t: any) => {
          if (isSpamCoverOrKaraoke(t.title, t.artist, t.album)) return false;
          const k = normalizeForMatch(stripTrackSuffixes(t.title)).replace(/[^a-z0-9]/g, '');
          if (!k || seenTracks.has(k)) return false;
          seenTracks.add(k);
          return true;
        });

      const seenAlbTitles = new Set<string>();
      const albums = sortArtistAlbumsOfficialFirst(
        (albumsLookup?.results || [])
          .filter(
            (r: any) =>
              r.wrapperType === 'collection' &&
              r.collectionName &&
              !isSpamCoverOrKaraoke(r.collectionName, r.artistName || '', '')
          )
          .map((alb: any) => ({
            id: `itunes-alb-${alb.collectionId}`,
            title: cleanHtmlEntities(alb.collectionName),
            artist: cleanHtmlEntities(alb.artistName || resolvedName),
            coverUrl: getHighResImage(alb.artworkUrl100),
            year: alb.releaseDate ? String(new Date(alb.releaseDate).getFullYear()) : undefined,
            songCount: alb.trackCount || 10,
          }))
          .filter((alb: any) => {
            const cleanT = normalizeForMatch(alb.title).replace(/\s*\((?:explicit|clean|deluxe|edition)\)/gi, '');
            if (!cleanT || seenAlbTitles.has(cleanT)) return false;
            seenAlbTitles.add(cleanT);
            return true;
          })
      );

      // Only return immediately if we retrieved substantial official discography; otherwise continue to name-based enrichment
      if (popularTracks.length >= 3 && albums.length >= 1) {
        const svArtPhoto = resolvedName
          ? await saavnFetchJson(
              `${SAAVN_BASE}?__call=search.getArtistResults&q=${encodeURIComponent(resolvedName)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=2&cc=in`,
              2500,
              null
            )
              .then((d) => {
                const match = (d?.results || []).find(
                  (a: any) => normalizeForMatch(a.name || a.title || '') === normalizeForMatch(resolvedName)
                );
                return match?.image ? getHighResImage(match.image) : '';
              })
          : '';

        const heroImg = svArtPhoto || albums[0]?.coverUrl || popularTracks[0]?.coverUrl || '';
        const payload = {
          id,
          name: resolvedName,
          imageUrl: heroImg,
          monthlyListeners: 'Official Catalog',
          followers: artistObj?.primaryGenreName
            ? `${artistObj.primaryGenreName} Artist`
            : 'Verified Artist',
          bio: '',
          popularTracks: popularTracks.slice(0, 20),
          albums: albums.slice(0, 18),
        };
        cacheArtist.set(artistCacheKey, { data: payload, timestamp: Date.now() });
        return res.json(payload);
      }
    }

    // Handle Audius Artist IDs (including artist albums!)
    if (id.startsWith('audius-art-')) {
      const rawArtId = id.replace('audius-art-', '');
      const [userRes, tracksRes, albumsRes] = await Promise.all([
        fetch(`${AUDIUS_BASE}/users/${encodeURIComponent(rawArtId)}?app_name=Rhythm`, {
          signal: AbortSignal.timeout(5000),
        })
          .then((r) => r.json())
          .catch(() => ({ data: null })),
        fetch(`${AUDIUS_BASE}/users/${encodeURIComponent(rawArtId)}/tracks?app_name=Rhythm&limit=20`, {
          signal: AbortSignal.timeout(5000),
        })
          .then((r) => r.json())
          .catch(() => ({ data: [] })),
        fetch(`${AUDIUS_BASE}/users/${encodeURIComponent(rawArtId)}/albums?app_name=Rhythm&limit=20`, {
          signal: AbortSignal.timeout(5000),
        })
          .then((r) => r.json())
          .catch(() => ({ data: [] })),
      ]);
      const userObj = Array.isArray(userRes?.data) ? userRes.data[0] : userRes?.data;
      const popularTracks = (tracksRes?.data || []).map((t: any, idx: number) =>
        normalizeAudiusTrack(t, idx)
      );
      const albums = (albumsRes?.data || []).map(normalizeAudiusCollection);
      if (userObj || popularTracks.length > 0 || albums.length > 0) {
        const payload = {
          id,
          name: cleanHtmlEntities(userObj?.name || name || 'Audius Artist'),
          imageUrl:
            userObj?.profile_picture?.['480x480'] ||
            userObj?.profile_picture?.['150x150'] ||
            popularTracks[0]?.coverUrl ||
            '',
          monthlyListeners: userObj?.follower_count
            ? `${Number(userObj.follower_count).toLocaleString()} Followers`
            : 'Audius Verified',
          followers: `${popularTracks.length} Tracks`,
          bio: cleanHtmlEntities(userObj?.bio || ''),
          popularTracks,
          albums,
        };
        cacheArtist.set(artistCacheKey, { data: payload, timestamp: Date.now() });
        return res.json(payload);
      }
    }

    // Standard JioSaavn lookup (skip if ID was an iTunes/Audius prefix)
    let artistId = id.startsWith('itunes-art-') || id.startsWith('audius-art-') ? '' : id;
    if (!artistId && name) {
      const searchRes = await saavnFetchJson(
        `${SAAVN_BASE}?__call=search.getArtistResults&q=${encodeURIComponent(name)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=4&cc=in`,
        4500,
        { results: [] }
      );
      const nameL = normalizeForMatch(name);
      const cleanMatch =
        (searchRes.results || []).find(
          (a: any) =>
            normalizeForMatch(a.name || a.title || '') === nameL &&
            !/karaoke|arcade|tribute/i.test(a.name || a.title || '')
        ) ||
        (searchRes.results || []).find(
          (a: any) => !/karaoke|arcade|tribute/i.test(a.name || a.title || '')
        );
      artistId = String(cleanMatch?.id || '').split(',')[0].trim();
    }

    if (artistId) {
      const data = await saavnFetchJson(
        `${SAAVN_BASE}?__call=artist.getArtistPageDetails&artistId=${encodeURIComponent(artistId)}&_format=json&_marker=0&api_version=4&ctx=web6dot0`,
        5000,
        null
      );
      if (data && data.name) {
        const popularTracks = (data.topSongs || [])
          .map(normalizeTrack)
          .filter((t: any) => Boolean(t.audioUrl) && !isSpamCoverOrKaraoke(t.title, t.artist, t.album));

        const albums = sortArtistAlbumsOfficialFirst(
          (data.topAlbums || [])
            .filter((alb: any) => alb.title && !isSpamCoverOrKaraoke(alb.title, data.name || '', ''))
            .map((alb: any) => ({
              id: alb.id,
              title: cleanHtmlEntities(alb.title),
              artist: cleanHtmlEntities(data.name),
              coverUrl: getHighResImage(alb.image),
              year: alb.year,
              songCount: alb.list_count ? Number(alb.list_count) : 0,
            }))
        );

        if (popularTracks.length > 0 || albums.length > 0) {
          const payload = {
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
          };
          cacheArtist.set(artistCacheKey, { data: payload, timestamp: Date.now() });
          return res.json(payload);
        }
      }
    }

    // Comprehensive Fallback to iTunes Search + JioSaavn Song/Album Search by Artist Name
    const targetName = name || (id.startsWith('itunes-art-') ? '' : id);
    if (targetName) {
      const [itArtistRes, itSongs, itAlbums, svSongs, svAlbums] = await Promise.all([
        fetchJsonWithRetry(
          `https://itunes.apple.com/search?term=${encodeURIComponent(targetName)}&entity=musicArtist&limit=5`,
          5000,
          { results: [] }
        ),
        fetchJsonWithRetry(
          `https://itunes.apple.com/search?term=${encodeURIComponent(targetName)}&entity=song&limit=30`,
          5000,
          { results: [] }
        ),
        fetchJsonWithRetry(
          `https://itunes.apple.com/search?term=${encodeURIComponent(targetName)}&entity=album&limit=25`,
          5000,
          { results: [] }
        ),
        saavnFetchJson(
          `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(targetName)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=16&cc=in`,
          4500,
          { results: [] }
        ),
        saavnFetchJson(
          `${SAAVN_BASE}?__call=search.getAlbumResults&q=${encodeURIComponent(targetName)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=12&cc=in`,
          4500,
          { results: [] }
        ),
      ]);

      const nameL = normalizeForMatch(targetName);
      const itSongsList = (itSongs?.results || [])
        .filter(
          (t: any) =>
            normalizeForMatch(t.artistName || '').includes(nameL) &&
            !isSpamCoverOrKaraoke(t.trackName || '', t.artistName || '', t.collectionName || '') &&
            (t.trackTimeMillis || 0) >= 45000
        )
        .map(normalizeItunesTrack);

      const svSongsList = (svSongs?.results || [])
        .map(normalizeTrack)
        .filter(
          (t: any) =>
            Boolean(t.audioUrl) &&
            normalizeForMatch(t.artist).includes(nameL) &&
            !isSpamCoverOrKaraoke(t.title, t.artist, t.album)
        );

      const seenTrackKeys = new Set<string>();
      const popularTracks: any[] = [];
      for (const t of [...svSongsList, ...itSongsList]) {
        const k = normalizeForMatch(stripTrackSuffixes(t.title)).replace(/[^a-z0-9]/g, '');
        if (!k || seenTrackKeys.has(k)) continue;
        seenTrackKeys.add(k);
        popularTracks.push(t);
      }

      const itAlbList = (itAlbums?.results || [])
        .filter(
          (alb: any) =>
            normalizeForMatch(alb.artistName || '').includes(nameL) &&
            !isSpamCoverOrKaraoke(alb.collectionName || '', alb.artistName || '', '')
        )
        .map((alb: any) => ({
          id: `itunes-alb-${alb.collectionId}`,
          title: cleanHtmlEntities(alb.collectionName),
          artist: cleanHtmlEntities(alb.artistName || targetName),
          coverUrl: getHighResImage(alb.artworkUrl100),
          year: alb.releaseDate ? String(new Date(alb.releaseDate).getFullYear()) : undefined,
          songCount: alb.trackCount || 10,
        }));

      const svAlbList = (svAlbums?.results || [])
        .filter(
          (alb: any) =>
            alb.title &&
            normalizeForMatch(alb.subtitle || alb.artist || '').includes(nameL) &&
            !isSpamCoverOrKaraoke(alb.title, alb.subtitle || alb.artist || '', '')
        )
        .map((alb: any) => ({
          id: alb.id,
          title: cleanHtmlEntities(alb.title),
          artist: cleanHtmlEntities(alb.subtitle || alb.artist || targetName),
          coverUrl: getHighResImage(alb.image),
          year: alb.year,
          songCount: alb.list_count ? Number(alb.list_count) : 6,
        }));

      const seenAlbKeys = new Set<string>();
      const albums = sortArtistAlbumsOfficialFirst([...itAlbList, ...svAlbList]).filter((alb: any) => {
        const k = normalizeForMatch(alb.title).replace(/\s*\((?:explicit|clean|deluxe|edition)\)/gi, '');
        if (!k || seenAlbKeys.has(k)) return false;
        seenAlbKeys.add(k);
        return true;
      });

      const matchedArtistObj =
        (itArtistRes?.results || []).find(
          (a: any) => normalizeForMatch(a.artistName || '') === nameL
        ) || itArtistRes?.results?.[0];

      if (popularTracks.length > 0 || albums.length > 0) {
        const payload = {
          id: matchedArtistObj?.artistId
            ? `itunes-art-${matchedArtistObj.artistId}`
            : `itunes-art-${itSongs?.results?.[0]?.artistId || targetName}`,
          name: cleanHtmlEntities(matchedArtistObj?.artistName || targetName),
          imageUrl: albums[0]?.coverUrl || popularTracks[0]?.coverUrl || '',
          monthlyListeners: 'Official Catalog',
          followers: matchedArtistObj?.primaryGenreName
            ? `${matchedArtistObj.primaryGenreName} Artist`
            : 'Verified Artist',
          bio: '',
          popularTracks: popularTracks.slice(0, 20),
          albums: albums.slice(0, 18),
        };
        cacheArtist.set(artistCacheKey, { data: payload, timestamp: Date.now() });
        return res.json(payload);
      }
    }

    return res.status(404).json({ error: 'Artist not found' });
  } catch (err) {
    console.error('[MusicRouter] Artist details error:', err);
    res.status(500).json({ error: 'Failed to fetch artist details' });
  }
});


type ParsedLyricWord = { text: string; startMs: number; endMs: number; isBackground?: boolean };
type ParsedLyricLine = { time: number; endTime: number; text: string; words: ParsedLyricWord[] };

function parseLyricTimeMs(value: string | undefined): number {
  if (!value) return 0;
  const parts = value.trim().split(':');
  let seconds = 0;
  if (parts.length === 3) seconds = Number(parts[0]) * 3600 + Number(parts[1]) * 60 + Number(parts[2]);
  else if (parts.length === 2) seconds = Number(parts[0]) * 60 + Number(parts[1]);
  else seconds = Number(parts[0]);
  return Number.isFinite(seconds) ? Math.max(0, Math.round(seconds * 1000)) : 0;
}

function parseBetterLyricsTtml(ttml: string): ParsedLyricLine[] {
  if (!ttml || ttml.length > 2_000_000) return [];
  const $ = cheerio.load(ttml, { xmlMode: true });
  const lines: ParsedLyricLine[] = [];
  $('p').each((_, paragraph) => {
    const p = $(paragraph);
    const words: ParsedLyricWord[] = [];
    const collect = (element: any, background = false) => {
      $(element).contents().each((__, node: any) => {
        if (node.type === 'text') {
          const rawText = String(node.data || '');
          if (rawText && words.length) words[words.length - 1].text += rawText;
          return;
        }
        if (node.type !== 'tag') return;
        const child = $(node);
        if (node.name?.toLowerCase() !== 'span') {
          collect(node, background);
          return;
        }
        const role = child.attr('ttm:role') || child.attr('role') || '';
        const isBackground = background || role === 'x-bg';
        const begin = child.attr('begin');
        const end = child.attr('end');
        if (begin) {
          const text = child.text();
          const startMs = parseLyricTimeMs(begin);
          const endMs = Math.max(startMs, parseLyricTimeMs(end));
          if (text.trim()) words.push({ text, startMs, endMs, isBackground });
        } else {
          collect(node, isBackground);
        }
      });
    };
    collect(paragraph);
    const text = words.map((word) => word.text).join('').trim();
    if (!text || words.length === 0) return;
    const startMs = parseLyricTimeMs(p.attr('begin')) || words[0].startMs;
    const endMs = parseLyricTimeMs(p.attr('end')) || words[words.length - 1].endMs;
    lines.push({ time: startMs / 1000, endTime: endMs / 1000, text, words });
  });
  return lines.sort((a, b) => a.time - b.time);
}

function parseBetterLyricsQrc(xml: string): ParsedLyricLine[] {
  if (!xml || xml.length > 2_000_000) return [];
  const match = xml.match(/LyricContent="([\s\S]*?)"\s*(?:\/?>|[a-zA-Z]+=)/i);
  const body = (match?.[1] || xml).replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/&#39;|&#039;/g, "'");
  const lines: ParsedLyricLine[] = [];
  for (const raw of body.split(/\r?\n/)) {
    const line = raw.trim();
    const header = line.match(/^\[(\d+),(\d+)\]/);
    if (!header) continue;
    const rest = line.slice(header[0].length);
    const words: ParsedLyricWord[] = [];
    const token = /\((\d+),(\d+)\)/g;
    let cursor = 0;
    for (const found of rest.matchAll(token)) {
      const index = found.index ?? 0;
      const wordText = rest.slice(cursor, index);
      if (wordText.trim()) {
        const startMs = Number(found[1]);
        words.push({ text: wordText, startMs, endMs: startMs + Number(found[2]) });
      }
      cursor = index + found[0].length;
    }
    const text = words.map((word) => word.text).join('').trim();
    if (!text || !words.length) continue;
    const startMs = Number(header[1]);
    lines.push({ time: startMs / 1000, endTime: (startMs + Number(header[2])) / 1000, text, words });
  }
  return lines.sort((a, b) => a.time - b.time);
}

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

// 7. Synchronized lyrics: syllable/word timing first, authentic LRC fallback second.
musicRouter.get('/lyrics', async (req: Request, res: Response) => {
  const rawTrack = String(req.query.track || '').trim();
  const rawArtist = String(req.query.artist || '').trim();
  const songId = String(req.query.id || '').trim();
  const durationSec = Number(req.query.duration || 0);
  const album = String(req.query.album || '').trim();
  if (!rawTrack) return res.status(400).json({ error: 'Missing track parameter' });

  const cleanTrack = stripTrackSuffixes(rawTrack);
  const primaryArtist = rawArtist.split(',')[0].trim();
  const duration = Math.round(durationSec > 0 ? durationSec : 0);

  try {
    if (primaryArtist && duration > 0) {
      const params = new URLSearchParams({ s: cleanTrack, a: primaryArtist, al: album || cleanTrack, d: String(duration) });
      const ttmlRes = await fetch('https://api.betterlyrics.org/getLyrics?' + params.toString(), {
        headers: { 'User-Agent': 'AVOPLAY/1.0', Accept: 'application/json' },
        signal: AbortSignal.timeout(4500),
      }).catch(() => null);
      if (ttmlRes?.ok) {
        const data: any = await ttmlRes.json().catch(() => null);
        const lines = parseBetterLyricsTtml(String(data?.ttml || ''));
        const score = typeof data?.score === 'number' ? data.score : null;
        if (lines.length && (score === null || score >= 0.65)) {
          return res.json({
            synced: true, syncLevel: 'syllable', provider: 'betterlyrics-ttml',
            lines, plainLyrics: lines.map((line) => line.text).join('\n'), matchScore: score,
          });
        }
      }

      const qrcRes = await fetch('https://api.betterlyrics.org/qq/getLyrics?' + params.toString(), {
        headers: { 'User-Agent': 'AVOPLAY/1.0', Accept: 'application/json' },
        signal: AbortSignal.timeout(4000),
      }).catch(() => null);
      if (qrcRes?.ok) {
        const data: any = await qrcRes.json().catch(() => null);
        const lines = parseBetterLyricsQrc(String(data?.lyrics || ''));
        if (lines.length) {
          return res.json({
            synced: true, syncLevel: 'word', provider: 'betterlyrics-qq',
            lines, plainLyrics: lines.map((line) => line.text).join('\n'),
          });
        }
      }
    }

    const lrclibUrl = 'https://lrclib.net/api/get?track_name=' + encodeURIComponent(cleanTrack) +
      '&artist_name=' + encodeURIComponent(primaryArtist);
    const lrcRes = await fetch(lrclibUrl, {
      headers: { 'User-Agent': 'AVOPLAY/1.0' },
      signal: AbortSignal.timeout(4000),
    }).catch(() => null);
    if (lrcRes?.ok) {
      const lrcData: any = await lrcRes.json().catch(() => null);
      if (lrcData?.syncedLyrics) {
        const lines = parseLrcLines(lrcData.syncedLyrics);
        if (lines.length) {
          return res.json({
            synced: true, syncLevel: 'line', provider: 'lrclib',
            lines: lines.map((line, index) => ({
              ...line, endTime: lines[index + 1]?.time ?? (duration || line.time + 8), words: [],
            })),
            plainLyrics: lrcData.plainLyrics || lines.map((line) => line.text).join('\n'),
          });
        }
      }
    }

    const searchUrl = 'https://lrclib.net/api/search?q=' + encodeURIComponent(cleanTrack + ' ' + primaryArtist);
    const searchRes = await fetch(searchUrl, {
      headers: { 'User-Agent': 'AVOPLAY/1.0' },
      signal: AbortSignal.timeout(4500),
    }).catch(() => null);
    if (searchRes?.ok) {
      const hits: any[] = await searchRes.json().catch(() => []);
      const withSynced = hits.find((hit) => hit?.syncedLyrics);
      if (withSynced) {
        const parsed = parseLrcLines(withSynced.syncedLyrics);
        if (parsed.length) {
          return res.json({
            synced: true, syncLevel: 'line', provider: 'lrclib',
            lines: parsed.map((line, index) => ({
              ...line, endTime: parsed[index + 1]?.time ?? (duration || line.time + 8), words: [],
            })),
            plainLyrics: withSynced.plainLyrics || parsed.map((line) => line.text).join('\n'),
          });
        }
      }
      const plainHit = hits.find((hit) => hit?.plainLyrics);
      if (plainHit?.plainLyrics) {
        return res.json({ synced: false, syncLevel: 'plain', provider: 'lrclib', lines: [], plainLyrics: String(plainHit.plainLyrics) });
      }
    }

    if (songId && !songId.startsWith('itunes-')) {
      const jioData = await saavnFetchJson(
        SAAVN_BASE + '?__call=lyrics.getLyrics&lyrics_id=' + encodeURIComponent(songId) + '&_format=json&_marker=0&api_version=4&ctx=web6dot0',
        3500, null
      );
      if (jioData?.lyrics) {
        const plain = cleanHtmlEntities(String(jioData.lyrics)).replace(/<br\s*\/?>/gi, '\n');
        return res.json({ synced: false, syncLevel: 'plain', provider: 'jiosaavn', lines: [], plainLyrics: plain });
      }
    }

    res.json({ synced: false, syncLevel: 'none', lines: [], plainLyrics: null });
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

// ============================================================================
// 9. Flix-Music Engine (Thsandorh/Flix-music Architecture + Self-Healing Streams)
// ============================================================================

interface FlixMusicConfig {
  lastfmUsername?: string;
  lastfmApiKey?: string;
}

function parseFlixMusicConfig(rawConfig?: string): FlixMusicConfig {
  if (!rawConfig) return {};
  const trimmed = rawConfig.trim();
  if (!trimmed || trimmed === '{}' || trimmed === '%7B%7D') return {};

  try {
    const decoded = decodeURIComponent(trimmed);
    if (decoded.startsWith('{')) {
      const obj = JSON.parse(decoded);
      return {
        lastfmUsername: obj.lastfm_username || obj.username || obj.lastfmUsername || undefined,
        lastfmApiKey: obj.lastfm_api_key || obj.apiKey || obj.lastfmApiKey || undefined,
      };
    }
    const b64 = Buffer.from(trimmed.replace(/-/g, '+').replace(/_/g, '/'), 'base64').toString('utf8');
    if (b64.startsWith('{')) {
      const obj = JSON.parse(b64);
      return {
        lastfmUsername: obj.lastfm_username || obj.username || obj.lastfmUsername || undefined,
        lastfmApiKey: obj.lastfm_api_key || obj.apiKey || obj.lastfmApiKey || undefined,
      };
    }
    if (decoded.includes('=')) {
      const sp = new URLSearchParams(decoded);
      return {
        lastfmUsername: sp.get('lastfm_username') || sp.get('username') || undefined,
        lastfmApiKey: sp.get('lastfm_api_key') || sp.get('api_key') || undefined,
      };
    }
  } catch {
    // Ignore malformed optional config
  }
  return {};
}

function parseAppleRssEntryToTrack(entry: any, country: string, idx: number) {
  const title = cleanHtmlEntities(entry?.['im:name']?.label || entry?.title?.label || 'Untitled');
  const artist = cleanHtmlEntities(entry?.['im:artist']?.label || 'Various Artists');
  const album = cleanHtmlEntities(entry?.['im:collection']?.['im:name']?.label || title);
  const trackId = String(entry?.id?.attributes?.['im:id'] || `${country}-${idx}`);
  const artistHref = String(entry?.['im:artist']?.attributes?.href || '');
  const artistIdMatch = artistHref.match(/id(\d+)/);
  const albumHref = String(entry?.['im:collection']?.link?.attributes?.href || '');
  const albumIdMatch = albumHref.match(/id(\d+)/);
  const imgs: any[] = Array.isArray(entry?.['im:image']) ? entry['im:image'] : [];
  const rawImg = imgs[imgs.length - 1]?.label || '';
  const coverUrl = rawImg ? rawImg.replace(/\/\d+x\d+bb\./i, '/600x600bb.') : '';
  const links: any[] = Array.isArray(entry?.link) ? entry.link : [];
  const audioLink = links.find(
    (l) => l?.attributes?.rel === 'enclosure' || /audio/i.test(l?.attributes?.type || '')
  );
  const durationMs = Number(audioLink?.['im:duration']?.label || 0);
  const durationSec = durationMs > 1000 ? Math.round(durationMs / 1000) : durationMs > 0 ? durationMs : 210;
  const rawGenre = entry?.category?.attributes?.label || '';
  const releaseStr = entry?.['im:releaseDate']?.label;
  const releaseYear = releaseStr ? String(new Date(releaseStr).getFullYear()) : undefined;
  const language = inferLanguage(
    country === 'in' ? undefined : undefined,
    artist,
    title,
    album,
    rawGenre
  );
  const { genre, mood } = detectGenreAndMood({ title, artist, album, language, rawGenre });

  return {
    id: `itunes-${trackId}`,
    title,
    artist,
    artistId: artistIdMatch?.[1] ? `itunes-art-${artistIdMatch[1]}` : undefined,
    album,
    albumId: albumIdMatch?.[1] ? `itunes-alb-${albumIdMatch[1]}` : undefined,
    duration: durationSec > 45 ? durationSec : 210,
    durationFormatted: formatDuration(durationSec > 45 ? durationSec : 210),
    coverUrl,
    audioUrl: audioLink?.attributes?.href || '',
    sourceType: 'flix-music' as const,
    releaseYear,
    language,
    hasLyrics: true,
    genre,
    mood,
    trackNumber: idx + 1,
  };
}

async function fetchAppleMusicTopSongs(country = 'us', limit = 25): Promise<any[]> {
  try {
    const res = await fetch(
      `https://itunes.apple.com/${encodeURIComponent(country)}/rss/topsongs/limit=${limit}/json`,
      { headers: { 'User-Agent': DEFAULT_UA }, signal: AbortSignal.timeout(5000) }
    );
    if (!res.ok) return [];
    const data = await res.json();
    const entries = Array.isArray(data?.feed?.entry) ? data.feed.entry : [];
    return entries.map((entry: any, idx: number) => parseAppleRssEntryToTrack(entry, country, idx));
  } catch {
    return [];
  }
}

async function fetchAppleMusicTopAlbums(country = 'us', limit = 15): Promise<any[]> {
  try {
    const res = await fetch(
      `https://itunes.apple.com/${encodeURIComponent(country)}/rss/topalbums/limit=${limit}/json`,
      { headers: { 'User-Agent': DEFAULT_UA }, signal: AbortSignal.timeout(5000) }
    );
    if (!res.ok) return [];
    const data = await res.json();
    const entries = Array.isArray(data?.feed?.entry) ? data.feed.entry : [];
    return entries.map((entry: any, idx: number) => {
      const colId = String(entry?.id?.attributes?.['im:id'] || `rss-${idx}`);
      const imgs: any[] = Array.isArray(entry?.['im:image']) ? entry['im:image'] : [];
      const rawImg = imgs[imgs.length - 1]?.label || '';
      const coverUrl = rawImg ? rawImg.replace(/\/\d+x\d+bb\./i, '/600x600bb.') : '';
      const artistHref = String(entry?.['im:artist']?.attributes?.href || '');
      const artistIdMatch = artistHref.match(/id(\d+)/);
      const releaseStr = entry?.['im:releaseDate']?.label;
      return {
        id: `itunes-alb-${colId}`,
        title: cleanHtmlEntities(entry?.['im:name']?.label || 'Top Album'),
        artist: cleanHtmlEntities(entry?.['im:artist']?.label || 'Various Artists'),
        artistId: artistIdMatch?.[1] ? `itunes-art-${artistIdMatch[1]}` : undefined,
        coverUrl,
        year: releaseStr ? String(new Date(releaseStr).getFullYear()) : undefined,
        songCount: Number(entry?.['im:itemCount']?.label || 10),
        genre: entry?.category?.attributes?.label,
      };
    });
  } catch {
    return [];
  }
}

async function fetchAudiusTrendingTracks(limit = 20): Promise<any[]> {
  try {
    const res = await fetch(
      `${AUDIUS_BASE}/tracks/trending?app_name=Rhythm&limit=${limit}`,
      { signal: AbortSignal.timeout(5000) }
    );
    if (!res.ok) return [];
    const json = await res.json();
    return (json?.data || [])
      .filter((t: any) => t?.id && t?.title)
      .map((t: any, idx: number) => normalizeAudiusTrack(t, idx));
  } catch {
    return [];
  }
}

async function fetchAudiusTrendingPlaylists(limit = 12): Promise<any[]> {
  try {
    const res = await fetch(
      `${AUDIUS_BASE}/playlists/trending?app_name=Rhythm&limit=${limit}`,
      { signal: AbortSignal.timeout(5000) }
    );
    if (!res.ok) return [];
    const json = await res.json();
    return (json?.data || []).map(normalizeAudiusCollection);
  } catch {
    return [];
  }
}

async function fetchLastFmApiTracks(
  method: string,
  params: Record<string, string>,
  overrideKey?: string
): Promise<any[]> {
  const apiKey = (overrideKey || process.env.LASTFM_API_KEY || '').trim();
  if (!apiKey) return [];

  try {
    const sp = new URLSearchParams({
      method,
      api_key: apiKey,
      format: 'json',
      limit: '25',
      ...params,
    });
    const res = await fetch(`${LASTFM_API_BASE}?${sp.toString()}`, {
      headers: { 'User-Agent': 'RhythmFlixMusic/1.0' },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) return [];
    const data = await res.json();
    const list: any[] =
      data?.tracks?.track ||
      data?.lovedtracks?.track ||
      data?.recenttracks?.track ||
      data?.toptracks?.track ||
      data?.results?.trackmatches?.track ||
      [];

    if (!Array.isArray(list)) return [];

    return list
      .filter((t: any) => t?.name)
      .map((t: any, idx: number) => {
        const title = cleanHtmlEntities(t.name);
        const artist = cleanHtmlEntities(
          typeof t.artist === 'string' ? t.artist : t.artist?.name || t.artist?.['#text'] || 'Unknown Artist'
        );
        const album = cleanHtmlEntities(t.album?.['#text'] || t.album?.title || title);
        const images: any[] = Array.isArray(t.image) ? t.image : [];
        const rawCover =
          images[images.length - 1]?.['#text'] || images[images.length - 2]?.['#text'] || '';
        const coverUrl =
          rawCover && !rawCover.includes('2a96cbd8b46e442fc41c2b86b821562f') ? rawCover : '';
        const durationSec = Number(t.duration || 0);
        const language = inferLanguage(undefined, artist, title, album);
        const { genre, mood } = detectGenreAndMood({ title, artist, album, language });
        return {
          id: `lfm:${encodeURIComponent(artist)}::${encodeURIComponent(title)}`,
          title,
          artist,
          album,
          duration: durationSec > 30 ? durationSec : 210,
          durationFormatted: formatDuration(durationSec > 30 ? durationSec : 210),
          coverUrl,
          audioUrl: '',
          sourceType: 'flix-music' as const,
          language,
          hasLyrics: true,
          plays: t.playcount ? String(t.playcount) : undefined,
          genre,
          mood,
          trackNumber: idx + 1,
        };
      });
  } catch {
    return [];
  }
}

async function fetchFlixMusicUpstreamCatalog(
  catalogId: string,
  extraPath = ''
): Promise<{ metas: any[] } | null> {
  if (!FLIX_MUSIC_UPSTREAM) return null;
  try {
    const suffix = extraPath ? `/${extraPath}` : '';
    const url = `${FLIX_MUSIC_UPSTREAM}/catalog/movie/${encodeURIComponent(catalogId)}${suffix}.json`;
    const res = await fetch(url, {
      headers: { 'User-Agent': DEFAULT_UA },
      signal: AbortSignal.timeout(2500),
    });
    if (!res.ok) return null;
    const json = await res.json();
    if (Array.isArray(json?.metas) && json.metas.length > 0) {
      return json;
    }
    return null;
  } catch {
    return null;
  }
}

function trackToStremioMeta(track: any) {
  const metaId =
    track.id?.startsWith('lfm:') || track.id?.startsWith('flixmusic:')
      ? track.id
      : `lfm:${encodeURIComponent(track.artist || 'Artist')}::${encodeURIComponent(track.title || 'Track')}`;

  return {
    id: metaId,
    type: 'movie',
    name: `${track.title} — ${track.artist}`,
    poster: track.coverUrl || undefined,
    background: track.coverUrl || undefined,
    posterShape: 'square',
    releaseInfo: track.releaseYear || track.genre || 'Music',
    genres: [track.genre, track.mood, track.language].filter(Boolean),
    description: `${track.title} by ${track.artist}${track.album ? ` · Album: ${track.album}` : ''} (${track.durationFormatted || '3:30'})`,
  };
}

function parseFlixMusicTrackId(rawId: string): {
  title: string;
  artist: string;
  audiusId?: string;
  itunesId?: string;
} {
  const decoded = decodeURIComponent(rawId);
  if (decoded.startsWith('lfm:')) {
    const body = decoded.slice(4);
    const parts = body.split('::');
    if (parts.length >= 2) {
      return {
        artist: decodeURIComponent(parts[0]).trim(),
        title: decodeURIComponent(parts.slice(1).join('::')).trim(),
      };
    }
    const colonParts = body.split(':');
    if (colonParts.length >= 2) {
      return {
        artist: decodeURIComponent(colonParts[0]).trim(),
        title: decodeURIComponent(colonParts.slice(1).join(':')).trim(),
      };
    }
    return { artist: '', title: body };
  }
  if (decoded.startsWith('audius-')) {
    return { title: '', artist: '', audiusId: decoded.replace('audius-', '') };
  }
  if (decoded.startsWith('itunes-')) {
    return { title: '', artist: '', itunesId: decoded.replace('itunes-', '') };
  }
  if (decoded.startsWith('flixmusic:')) {
    const rest = decoded.slice('flixmusic:'.length);
    const [artist, title] = rest.split('::');
    return { artist: artist || '', title: title || rest };
  }
  return { artist: '', title: decoded };
}

async function buildFlixMusicDiscoverData(username = '', country = 'us') {
  const normUser = username.trim().toLowerCase();
  const normCountry = country.trim().toLowerCase() || 'us';
  const cacheKey = `discover:${normCountry}:${normUser}`;
  const cached = cacheFlixMusic.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < 10 * 60 * 1000) {
    return cached.data;
  }

  const [
    usTopSongs,
    inTopSongs,
    audiusTracks,
    audiusCollections,
    topAlbums,
    saavnPlaylistsRes,
    lastfmUserTracks,
    lastfmGlobalTop,
  ] = await Promise.all([
    fetchAppleMusicTopSongs(normCountry === 'in' ? 'in' : 'us', 25),
    normCountry === 'in' ? Promise.resolve([]) : fetchAppleMusicTopSongs('in', 15),
    fetchAudiusTrendingTracks(20),
    fetchAudiusTrendingPlaylists(12),
    fetchAppleMusicTopAlbums(normCountry === 'in' ? 'in' : 'us', 15),
    saavnFetchJson(
      `${SAAVN_BASE}?__call=search.getPlaylistResults&q=Top+Hits+2025&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=10&cc=in`,
      4500,
      { results: [] }
    ),
    username.trim()
      ? fetchLastFmApiTracks('user.getrecenttracks', { user: username.trim() })
      : Promise.resolve([]),
    fetchLastFmApiTracks('chart.gettoptracks', {}),
  ]);

  // Interleave global US + India Hindi hits for trendingTracks so diverse regions appear cleanly
  const trendingMix: any[] = [];
  const seenMix = new Set<string>();
  const maxLen = Math.max(usTopSongs.length, inTopSongs.length);
  for (let i = 0; i < maxLen; i += 1) {
    for (const candidate of [usTopSongs[i], inTopSongs[i]]) {
      if (!candidate) continue;
      const k = normalizeForMatch(`${candidate.title}::${candidate.artist}`).replace(/[^a-z0-9]/g, '');
      if (!seenMix.has(k)) {
        seenMix.add(k);
        trendingMix.push(candidate);
      }
    }
  }

  const topTracks = lastfmGlobalTop.length > 0 ? lastfmGlobalTop.slice(0, 25) : usTopSongs.slice(0, 25);

  const saavnPlaylists = (saavnPlaylistsRes?.results || []).map((pl: any) => ({
    id: pl.id,
    title: cleanHtmlEntities(pl.title),
    creator: cleanHtmlEntities(pl.subtitle || 'Rhythm Charts'),
    coverUrl: getHighResImage(pl.image),
    trackCount: pl.list_count ? Number(pl.list_count) : 12,
  }));

  const playlists = [
    ...audiusCollections.filter((c: any) => !c.isAlbum),
    ...saavnPlaylists,
  ].slice(0, 16);

  const payload = {
    providerName: 'Flix-Music',
    country: normCountry.toUpperCase(),
    lastfmUsername: username.trim() || undefined,
    lastfmConnected: Boolean(username.trim() && lastfmUserTracks.length > 0),
    topTracks,
    trendingTracks: trendingMix.slice(0, 25),
    audiusTracks: audiusTracks.slice(0, 20),
    topAlbums: topAlbums.slice(0, 15),
    playlists,
    lastfmTracks: lastfmUserTracks.slice(0, 20),
  };

  cacheFlixMusic.set(cacheKey, { data: payload, timestamp: Date.now() });
  return payload;
}

// Rhythm UI endpoint for Flix-Music Discovery (Global Charts, Trending, Audius Direct MP3 & Last.fm Sync)
musicRouter.get('/flix-music/discover', async (req: Request, res: Response) => {
  try {
    const username = String(req.query.username || '').trim();
    const country = String(req.query.country || 'us').trim();
    const payload = await buildFlixMusicDiscoverData(username, country);
    res.json(payload);
  } catch (err) {
    console.error('[FlixMusic] Discover error:', err);
    res.status(500).json({ error: 'Failed to load Flix-Music catalog' });
  }
});

// Enable CORS on Stremio-compatible Flix-Music router
flixMusicRouter.use((_req, res, next) => {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Headers', '*');
  next();
});

function buildFlixMusicManifest(config: FlixMusicConfig) {
  const catalogs: any[] = [
    {
      type: 'movie',
      id: 'lastfm-top',
      name: 'Flix-Music · Global Top Charts',
      extra: [
        {
          name: 'genre',
          isRequired: false,
          options: ['All', 'Pop', 'Bollywood', 'Hip-Hop', 'Electronic', 'R&B / Soul', 'Rock', 'Indie', 'Punjabi'],
        },
        { name: 'skip', isRequired: false },
      ],
    },
    {
      type: 'movie',
      id: 'lastfm-trending',
      name: 'Flix-Music · Trending & Audius Direct',
      extra: [{ name: 'skip', isRequired: false }],
    },
    {
      type: 'movie',
      id: 'lastfm-search',
      name: 'Flix-Music Search',
      extra: [{ name: 'search', isRequired: true }],
    },
  ];

  if (config.lastfmUsername) {
    catalogs.push(
      {
        type: 'movie',
        id: 'lastfm-recent',
        name: `Flix-Music · ${config.lastfmUsername} Recent`,
      },
      {
        type: 'movie',
        id: 'lastfm-loved',
        name: `Flix-Music · ${config.lastfmUsername} Loved`,
      }
    );
  }

  return {
    id: 'community.lastfm.telegram',
    version: '1.1.0',
    name: 'Flix-Music',
    description:
      'Music discovery & direct audio streaming addon (Global Charts, Trending, Search, Audius MP3, JioSaavn 320kbps & Last.fm scrobble sync).',
    logo: 'https://raw.githubusercontent.com/Thsandorh/Flix-music/main/icon.png',
    resources: ['catalog', 'meta', 'stream'],
    types: ['movie'],
    idPrefixes: ['lfm:', 'flixmusic:', 'audius-', 'itunes-'],
    catalogs,
    behaviorHints: {
      configurable: true,
      configurationRequired: false,
    },
  };
}

flixMusicRouter.get('/manifest.json', (_req: Request, res: Response) => {
  res.json(buildFlixMusicManifest({}));
});

flixMusicRouter.get('/:config/manifest.json', (req: Request, res: Response) => {
  const cfg = parseFlixMusicConfig(req.params.config);
  res.json(buildFlixMusicManifest(cfg));
});

async function handleFlixMusicCatalog(req: Request, res: Response, rawConfig?: string) {
  const type = String(req.params.type || 'movie');
  if (type !== 'movie') return res.json({ metas: [] });

  const cfg = parseFlixMusicConfig(rawConfig);
  const catalogId = String(req.params.id || 'lastfm-top').replace(/\.json$/i, '');
  const extraRaw = String(req.params.extra || '').replace(/\.json$/i, '');
  const extraParams = new URLSearchParams(extraRaw);
  const searchQuery = String(extraParams.get('search') || req.query.search || '').trim();
  const genreFilter = String(extraParams.get('genre') || req.query.genre || '').trim();
  const skip = Math.max(0, Number(extraParams.get('skip') || req.query.skip || 0) || 0);

  try {
    // 1. Try Last.fm user catalog if configured
    if (catalogId === 'lastfm-recent' && cfg.lastfmUsername) {
      const tracks = await fetchLastFmApiTracks(
        'user.getrecenttracks',
        { user: cfg.lastfmUsername },
        cfg.lastfmApiKey
      );
      if (tracks.length > 0) {
        return res.json({ metas: tracks.slice(skip, skip + 25).map(trackToStremioMeta) });
      }
    }
    if (catalogId === 'lastfm-loved' && cfg.lastfmUsername) {
      const tracks = await fetchLastFmApiTracks(
        'user.getlovedtracks',
        { user: cfg.lastfmUsername },
        cfg.lastfmApiKey
      );
      if (tracks.length > 0) {
        return res.json({ metas: tracks.slice(skip, skip + 25).map(trackToStremioMeta) });
      }
    }

    // 2. Search catalog
    if (catalogId === 'lastfm-search' || searchQuery) {
      const q = searchQuery || 'Top Hits';
      const [saavnRes, itunesRes, audiusRes] = await Promise.all([
        saavnFetchJson(
          `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(q)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=12&cc=in`,
          4500,
          { results: [] }
        ),
        fetch(`https://itunes.apple.com/search?term=${encodeURIComponent(q)}&entity=song&limit=12`, {
          signal: AbortSignal.timeout(4500),
        })
          .then((r) => r.json())
          .catch(() => ({ results: [] })),
        fetch(`${AUDIUS_BASE}/tracks/search?query=${encodeURIComponent(q)}&app_name=Rhythm&limit=10`, {
          signal: AbortSignal.timeout(4500),
        })
          .then((r) => r.json())
          .catch(() => ({ data: [] })),
      ]);

      const merged = [
        ...(saavnRes.results || []).map(normalizeTrack),
        ...(itunesRes.results || []).filter((x: any) => x?.trackName).map(normalizeItunesTrack),
        ...(audiusRes.data || []).filter((x: any) => x?.id).map(normalizeAudiusTrack),
      ].filter((t) => !isSpamCoverOrKaraoke(t.title, t.artist, t.album));

      return res.json({ metas: merged.slice(skip, skip + 25).map(trackToStremioMeta) });
    }

    // 3. Optional upstream Flix-Music bridge if healthy (non-403)
    const upstream = await fetchFlixMusicUpstreamCatalog(catalogId, extraRaw);
    if (upstream?.metas?.length) {
      return res.json({ metas: upstream.metas.slice(skip, skip + 25) });
    }

    // 4. Native self-healing Flix-Music Charts / Trending / Audius Direct
    const discover = await buildFlixMusicDiscoverData(cfg.lastfmUsername || '', 'us');
    let pool: any[] =
      catalogId === 'lastfm-trending'
        ? [...discover.audiusTracks, ...discover.trendingTracks]
        : discover.topTracks;

    if (genreFilter && genreFilter.toLowerCase() !== 'all') {
      const gf = genreFilter.toLowerCase();
      const filtered = pool.filter(
        (t) =>
          t.genre?.toLowerCase().includes(gf) ||
          t.mood?.toLowerCase().includes(gf) ||
          t.language?.toLowerCase().includes(gf)
      );
      if (filtered.length > 0) pool = filtered;
    }

    return res.json({ metas: pool.slice(skip, skip + 25).map(trackToStremioMeta) });
  } catch (err) {
    console.error('[FlixMusic] Catalog error:', err);
    res.json({ metas: [] });
  }
}

flixMusicRouter.get('/catalog/:type/:id/:extra.json', (req: Request, res: Response) =>
  handleFlixMusicCatalog(req, res)
);
flixMusicRouter.get('/catalog/:type/:id.json', (req: Request, res: Response) =>
  handleFlixMusicCatalog(req, res)
);
flixMusicRouter.get('/:config/catalog/:type/:id/:extra.json', (req: Request, res: Response) =>
  handleFlixMusicCatalog(req, res, req.params.config)
);
flixMusicRouter.get('/:config/catalog/:type/:id.json', (req: Request, res: Response) =>
  handleFlixMusicCatalog(req, res, req.params.config)
);

async function handleFlixMusicMeta(req: Request, res: Response) {
  const rawId = String(req.params.id || '').replace(/\.json$/i, '');
  const parsed = parseFlixMusicTrackId(rawId);

  try {
    if (parsed.audiusId) {
      const audRes = await fetch(
        `${AUDIUS_BASE}/tracks/${encodeURIComponent(parsed.audiusId)}?app_name=Rhythm`,
        { signal: AbortSignal.timeout(4500) }
      )
        .then((r) => r.json())
        .catch(() => null);
      if (audRes?.data) {
        return res.json({ meta: trackToStremioMeta(normalizeAudiusTrack(audRes.data)) });
      }
    }

    const q = parsed.itunesId
      ? null
      : `${parsed.title} ${parsed.artist}`.trim();
    const itRes = parsed.itunesId
      ? await fetch(`https://itunes.apple.com/lookup?id=${encodeURIComponent(parsed.itunesId)}`, {
          signal: AbortSignal.timeout(4500),
        })
          .then((r) => r.json())
          .catch(() => ({ results: [] }))
      : await fetch(`https://itunes.apple.com/search?term=${encodeURIComponent(q!)}&entity=song&limit=1`, {
          signal: AbortSignal.timeout(4500),
        })
          .then((r) => r.json())
          .catch(() => ({ results: [] }));

    if (itRes?.results?.[0]) {
      const track = normalizeItunesTrack(itRes.results[0]);
      return res.json({
        meta: {
          ...trackToStremioMeta(track),
          id: rawId,
        },
      });
    }

    return res.json({
      meta: {
        id: rawId,
        type: 'movie',
        name: parsed.title ? `${parsed.title} — ${parsed.artist}` : rawId,
        posterShape: 'square',
        description: `Flix-Music track ${parsed.title} by ${parsed.artist}`,
      },
    });
  } catch {
    res.json({ meta: { id: rawId, type: 'movie', name: rawId } });
  }
}

flixMusicRouter.get('/meta/:type/:id.json', (req: Request, res: Response) =>
  handleFlixMusicMeta(req, res)
);
flixMusicRouter.get('/:config/meta/:type/:id.json', (req: Request, res: Response) =>
  handleFlixMusicMeta(req, res)
);

async function handleFlixMusicStream(req: Request, res: Response) {
  const rawId = String(req.params.id || '').replace(/\.json$/i, '');
  const parsed = parseFlixMusicTrackId(rawId);

  try {
    const streams: any[] = [];

    if (parsed.audiusId) {
      streams.push({
        name: 'Flix-Music',
        title: 'Audius Direct MP3 Audio Stream',
        url: `${AUDIUS_BASE}/tracks/${encodeURIComponent(parsed.audiusId)}/stream?app_name=Rhythm`,
      });
      return res.json({ streams });
    }

    let targetTitle = parsed.title;
    let targetArtist = parsed.artist;
    let targetDuration = 0;

    if (parsed.itunesId && !targetTitle) {
      const itRes = await fetch(`https://itunes.apple.com/lookup?id=${encodeURIComponent(parsed.itunesId)}`, {
        signal: AbortSignal.timeout(4000),
      })
        .then((r) => r.json())
        .catch(() => ({ results: [] }));
      const raw = itRes?.results?.[0];
      if (raw) {
        targetTitle = cleanHtmlEntities(raw.trackName || '');
        targetArtist = cleanHtmlEntities(raw.artistName || '');
        targetDuration = Math.round((raw.trackTimeMillis || 0) / 1000);
      }
    }

    if (targetTitle) {
      const cleanTitle = stripTrackSuffixes(targetTitle);
      const primaryArtist = targetArtist.split(/[,&]/)[0].trim();
      const [svRes, ytIds, audRes] = await Promise.all([
        saavnFetchJson(
          `${SAAVN_BASE}?__call=search.getResults&q=${encodeURIComponent(`${cleanTitle} ${primaryArtist}`)}&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=6&cc=in`,
          3500,
          { results: [] }
        ),
        resolveYouTubeVideoIds(targetTitle, targetArtist, targetDuration),
        fetch(
          `${AUDIUS_BASE}/tracks/search?query=${encodeURIComponent(`${cleanTitle} ${primaryArtist}`)}&app_name=Rhythm&limit=2`,
          { signal: AbortSignal.timeout(3500) }
        )
          .then((r) => r.json())
          .catch(() => ({ data: [] })),
      ]);

      const targetTitleKey = normalizeForMatch(cleanTitle).replace(/[^a-z0-9]/g, '');
      const targetArtTokens = tokenize(primaryArtist);
      for (const raw of svRes.results || []) {
        const sv = normalizeTrack(raw);
        if (!sv.audioUrl || isSpamCoverOrKaraoke(sv.title, sv.artist, sv.album)) continue;
        const svTitleKey = normalizeForMatch(stripTrackSuffixes(sv.title)).replace(/[^a-z0-9]/g, '');
        if (svTitleKey !== targetTitleKey) continue;
        const svArtTokens = new Set(tokenize(sv.artist));
        if (targetArtTokens.length > 0 && !targetArtTokens.some((t) => svArtTokens.has(t))) continue;
        streams.push({
          name: 'Flix-Music',
          title: `Direct 320kbps Studio Audio · ${sv.title} (${sv.artist})`,
          url: sv.audioUrl,
        });
        break;
      }

      for (const aud of audRes?.data || []) {
        if (!aud?.id) continue;
        const normAud = normalizeAudiusTrack(aud);
        if (isSpamCoverOrKaraoke(normAud.title, normAud.artist, normAud.album)) continue;
        const audTitleKey = normalizeForMatch(stripTrackSuffixes(normAud.title)).replace(/[^a-z0-9]/g, '');
        if (audTitleKey !== targetTitleKey) continue;
        const audArtTokens = new Set(tokenize(normAud.artist));
        if (targetArtTokens.length > 0 && !targetArtTokens.some((t) => audArtTokens.has(t))) continue;
        streams.push({
          name: 'Flix-Music',
          title: `Audius Direct MP3 · ${normAud.title} (${normAud.artist})`,
          url: normAud.audioUrl,
        });
        break;
      }

      for (const ytId of ytIds.slice(0, 2)) {
        streams.push({
          name: 'Flix-Music',
          title: `Official Audio Topic · ${targetTitle} (${targetArtist})`,
          ytId,
        });
      }
    }

    return res.json({ streams });
  } catch (err) {
    console.error('[FlixMusic] Stream resolution error:', err);
    res.json({ streams: [] });
  }
}

flixMusicRouter.get('/stream/:type/:id.json', (req: Request, res: Response) =>
  handleFlixMusicStream(req, res)
);
flixMusicRouter.get('/:config/stream/:type/:id.json', (req: Request, res: Response) =>
  handleFlixMusicStream(req, res)
);
