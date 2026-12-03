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

function stripTrackSuffixes(title: string): string {
  return title
    .replace(/\((?:feat\.?|ft\.?|with|remaster(?:ed)?|from\s+"[^"]*"|deluxe|bonus|explicit|clean)[^)]*\)/gi, '')
    .replace(/\[(?:remaster(?:ed)?|explicit|clean|official)[^\]]*\]/gi, '')
    .replace(/\s+-\s+(?:remaster(?:ed)?\s*\d*|single\s*version|radio\s*edit).*$/i, '')
    .replace(/\s{2,}/g, ' ')
    .trim();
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

function normalizeTrack(raw: RawSaavnTrack) {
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
    language: raw.language,
    hasLyrics: raw.more_info?.has_lyrics === 'true',
    plays: raw.play_count,
  };
}

function normalizeItunesTrack(it: any) {
  const durationSec = Math.round((it.trackTimeMillis || 0) / 1000);
  return {
    id: `itunes-${it.trackId}`,
    title: cleanHtmlEntities(it.trackName),
    artist: cleanHtmlEntities(it.artistName),
    artistId: it.artistId ? `itunes-art-${it.artistId}` : undefined,
    album: cleanHtmlEntities(it.collectionName || it.trackName),
    albumId: it.collectionId ? `itunes-alb-${it.collectionId}` : undefined,
    duration: durationSec > 0 ? durationSec : 210,
    durationFormatted: formatDuration(durationSec > 0 ? durationSec : 210),
    coverUrl: getHighResImage(it.artworkUrl100),
    audioUrl: it.previewUrl || '',
    sourceType: 'itunes' as const,
    youtubeId: undefined as string | undefined,
    youtubeIds: undefined as string[] | undefined,
    releaseYear: it.releaseDate ? String(new Date(it.releaseDate).getFullYear()) : undefined,
    language: 'English',
    hasLyrics: true,
  };
}

// In-memory caches to speed up requests
const cacheTrending = { data: null as unknown, timestamp: 0 };
const cacheSearch = new Map<string, { data: unknown; timestamp: number }>();
const cacheYouTubeVideoIds = new Map<string, { ids: string[]; timestamp: number }>();
const cacheArtistImages = new Map<string, string>();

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
  return str
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((w) => w.length > 1);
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
  const sTitle = (title || '').toLowerCase().trim();
  const sTitleClean = stripTrackSuffixes(title || '').toLowerCase().trim();
  const sArtist = (artist || '').toLowerCase().trim();
  const sAlbum = (album || '').toLowerCase().trim();
  const tLower = targetTitle.toLowerCase().trim();
  const aLower = targetArtist.toLowerCase().trim();
  const qLower = rawQuery.toLowerCase().trim();

  // Exact title match gets big boost
  if (sTitle === tLower || sTitleClean === tLower) s += 180;
  else if (sTitle.startsWith(tLower) || sTitleClean.startsWith(tLower)) s += 90;
  else if (sTitle.includes(tLower)) s += 55;

  // Token overlap across combined query -> solves "espresso sabrina", "arijit singh", "kendrick lamar damn"
  const queryTokens = tokenize(rawQuery);
  if (queryTokens.length > 0) {
    const titleTokens = new Set(tokenize(sTitle));
    const artistTokens = new Set(tokenize(sArtist));
    const albumTokens = new Set(tokenize(sAlbum));

    let matchedAll = 0;
    let matchedArtist = 0;
    let matchedTitle = 0;

    for (const tok of queryTokens) {
      const inTitle = titleTokens.has(tok) || sTitle.includes(tok);
      const inArtist = artistTokens.has(tok) || sArtist.includes(tok);
      const inAlbum = albumTokens.has(tok) || sAlbum.includes(tok);
      if (inTitle) matchedTitle += 1;
      if (inArtist) matchedArtist += 1;
      if (inTitle || inArtist || inAlbum) matchedAll += 1;
    }

    const allRatio = matchedAll / queryTokens.length;
    s += Math.round(allRatio * 140);
    if (matchedTitle > 0 && matchedArtist > 0) {
      s += 85; // Query matched BOTH song title AND artist!
    } else if (matchedArtist === queryTokens.length) {
      s += 110; // User searched directly for an artist
    }
  }

  // Explicit artist match
  if (aLower && sArtist.includes(aLower)) s += 130;

  // Boost authentic studio releases from recognized chart artists
  const isChartArtist = Array.from(TOP_GLOBAL_CHART_ARTISTS).some((art) => sArtist.includes(art));
  if (isChartArtist) s += 95;

  // Slightly prefer direct 320kbps Saavn when artist is authentic & non-cover
  if (sourceType === 'saavn' && isChartArtist) {
    s += 25;
  }

  // Heavily penalize covers, karaoke, sped-up, slowed, 8-bit, 16-bit, tribute, instrumental remakes
  const lookingForVariant = /cover|remix|karaoke|sped up|slowed|8-bit|16-bit|tribute|lofi|piano|instrumental|nightcore|hardstyle/i.test(
    qLower
  );
  if (!lookingForVariant) {
    const combinedMeta = `${sTitle} ${sArtist} ${sAlbum}`;
    if (
      /\b(sped up|slowed|reverb|karaoke|originally performed by|tribute|instrumental|8-bit|16-bit|arcade player|backing business|zzang|melody karaoke|piano version|hardstyle|nightcore|stutter techno|lofi cover|covers unplugged|made famous by)\b/i.test(
        combinedMeta
      )
    ) {
      s -= 320;
    }
    if (/\b(cover|remix|acoustic version|live at|ringtone)\b/i.test(sTitle)) {
      s -= 90;
    }
  }

  return s;
}

async function resolveYouTubeVideoIds(query: string): Promise<string[]> {
  const normKey = query.toLowerCase().replace(/[^a-z0-9]/g, '');
  const cached = cacheYouTubeVideoIds.get(normKey);
  if (cached && Date.now() - cached.timestamp < 24 * 60 * 60 * 1000) {
    return cached.ids;
  }

  try {
    // Prefer "audio" / "lyrics" topic uploads which rarely block third-party embedding
    const ytUrl = `https://www.youtube.com/results?search_query=${encodeURIComponent(query + ' audio')}`;
    const res = await fetch(ytUrl, {
      headers: {
        'User-Agent': DEFAULT_UA,
        'Accept-Language': 'en-US,en;q=0.9',
      },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) return [];
    const html = await res.text();
    const ids = Array.from(
      new Set(Array.from(html.matchAll(/"videoId":"([a-zA-Z0-9_-]{11})"/g)).map((m) => m[1]))
    ).slice(0, 5);
    if (ids.length > 0) {
      cacheYouTubeVideoIds.set(normKey, { ids, timestamp: Date.now() });
    }
    return ids;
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

    // Pre-resolve YouTube IDs for featured global tracks
    await Promise.allSettled(
      itunesFeatured.map(async (t) => {
        const ids = await resolveYouTubeVideoIds(`${t.title} ${t.artist}`);
        if (ids.length > 0) {
          t.youtubeId = ids[0];
          t.youtubeIds = ids;
        }
      })
    );

    const saavnSongsRaw: RawSaavnTrack[] = [...(hindiRes.results || []), ...(punjabiRes.results || [])];
    const seenIds = new Set<string>();
    const saavnTrending = saavnSongsRaw
      .map(normalizeTrack)
      .filter((t) => {
        if (!t.audioUrl || seenIds.has(t.id)) return false;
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

    const candidateSongs: any[] = [];

    for (const it of itunesSongsRes.results || []) {
      if (!it.trackName) continue;
      candidateSongs.push(normalizeItunesTrack(it));
    }

    for (const s of saavnSongsRes.results || []) {
      const norm = normalizeTrack(s);
      if (norm.audioUrl) {
        candidateSongs.push(norm);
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

    // Filter out extreme low-scoring karaoke/spam covers if authentic hits scored high
    const bestScore = scoredSongs[0]?.score || 0;
    const qualityFiltered =
      bestScore >= 180
        ? scoredSongs.filter((song) => song.score >= 50)
        : scoredSongs;

    // Deduplicate by cleaned title + primary artist
    const seenSongKeys = new Set<string>();
    const deduplicatedSongs: any[] = [];
    for (const song of qualityFiltered) {
      const cleanT = stripTrackSuffixes(song.title).toLowerCase().replace(/[^a-z0-9]/g, '');
      const cleanA = song.artist.split(',')[0].toLowerCase().replace(/[^a-z0-9]/g, '');
      const key = `${cleanT}::${cleanA}`;
      if (!seenSongKeys.has(key)) {
        seenSongKeys.add(key);
        deduplicatedSongs.push(song);
      }
    }

    const songs = deduplicatedSongs.slice(0, 30);

    // Preemptively resolve YouTube videoIds for the top 3 iTunes tracks for instant playback
    const topItunesTracks = songs.filter((s) => s.sourceType === 'itunes').slice(0, 3);
    await Promise.allSettled(
      topItunesTracks.map(async (t) => {
        const ids = await resolveYouTubeVideoIds(`${t.title} ${t.artist}`);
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

// Resolve official YouTube audio stream IDs for any track
musicRouter.get('/resolve-stream', async (req: Request, res: Response) => {
  const title = String(req.query.title || '').trim();
  const artist = String(req.query.artist || '').trim();
  if (!title) return res.status(400).json({ error: 'Missing title' });

  const cleanTitle = stripTrackSuffixes(title);
  const query = `${cleanTitle} ${artist}`.trim();
  const ids = await resolveYouTubeVideoIds(query);
  if (ids.length === 0) {
    return res.json({ found: false, youtubeIds: [] });
  }

  res.json({
    found: true,
    youtubeId: ids[0],
    youtubeIds: ids,
    audioUrl: `https://www.youtube.com/embed/${ids[0]}`,
    title,
    artist,
  });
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

// 4. Album Details with Tracklist (Supports both iTunes & JioSaavn albums)
musicRouter.get('/album', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  if (!id) return res.status(400).json({ error: 'Missing album id' });

  try {
    if (id.startsWith('itunes-alb-')) {
      const numericId = id.replace('itunes-alb-', '');
      const itRes = await fetch(
        `https://itunes.apple.com/lookup?id=${encodeURIComponent(numericId)}&entity=song`
      ).then((r) => r.json());
      const results = itRes.results || [];
      const col = results.find((r: any) => r.wrapperType === 'collection') || results[0];
      if (!col) return res.status(404).json({ error: 'Album not found' });

      const tracks = results
        .filter((r: any) => r.wrapperType === 'track' && r.trackName)
        .map(normalizeItunesTrack);

      return res.json({
        id,
        title: cleanHtmlEntities(col.collectionName || 'Album'),
        artist: cleanHtmlEntities(col.artistName || 'Various Artists'),
        artistId: col.artistId ? `itunes-art-${col.artistId}` : undefined,
        coverUrl: getHighResImage(col.artworkUrl100),
        year: col.releaseDate ? String(new Date(col.releaseDate).getFullYear()) : undefined,
        songCount: tracks.length,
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
      .map(normalizeTrack)
      .filter((t: any) => Boolean(t.audioUrl));

    res.json({
      id: data.id || id,
      title: cleanHtmlEntities(data.title),
      artist: cleanHtmlEntities(data.subtitle || data.primary_artists || 'Various Artists'),
      artistId: data.primary_artists_id,
      coverUrl: getHighResImage(data.image),
      year: data.year,
      songCount: tracks.length,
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
