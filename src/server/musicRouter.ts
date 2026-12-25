import { Router, Request, Response } from 'express';
import CryptoJS from 'crypto-js';
import {
  searchYtm,
  getYtmSuggestions,
  getYtmHomeFeed,
  getYtmAlbumDetails,
  getYtmPlaylistDetails,
  getYtmArtistDetails,
  getYtmAutomixRadio,
  getYtmLyricsText,
  getVisitorData,
  upgradeYtmImageUrl,
  inferYtmGenreMood,
  formatDurationSec,
  YtmTrack,
} from './ytmProvider';

export const musicRouter = Router();
export const flixMusicRouter = Router();

const DEFAULT_UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36';
const VIDEO_ID_RE = /^[A-Za-z0-9_-]{11}$/;

const CACHE_TTL_MS = 1000 * 60 * 12;
const trendingCache: { data: any; timestamp: number } = { data: null, timestamp: 0 };
const searchCache = new Map<string, { data: any; timestamp: number }>();
const albumCache = new Map<string, { data: any; timestamp: number }>();
const playlistCache = new Map<string, { data: any; timestamp: number }>();
const artistCache = new Map<string, { data: any; timestamp: number }>();
const streamCache = new Map<string, { data: any; timestamp: number }>();

function stripTrackSuffixes(title: string): string {
  return (title || '')
    .replace(/\s*\([^)]*(?:feat|ft|official|lyric|video|audio|remix|version|live|remaster|from|soundtrack|explicit|clean)[^)]*\)/gi, '')
    .replace(/\s*\[[^\]]*(?:feat|ft|official|lyric|video|audio|remix|version|live|remaster|explicit|clean)[^\]]*\]/gi, '')
    .replace(/\s+[-–—]\s+(?:official|lyric|audio|video|from|remaster).*$/gi, '')
    .trim();
}

function isAllowedAudioStreamUrl(rawUrl: string): boolean {
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') return false;
    const host = parsed.hostname.toLowerCase();
    if (
      host === 'localhost' ||
      host === '127.0.0.1' ||
      host === '::1' ||
      host.startsWith('10.') ||
      host.startsWith('192.168.') ||
      /^172\.(1[6-9]|2\d|3[01])\./.test(host) ||
      host.endsWith('.local') ||
      host.endsWith('.internal')
    ) {
      return false;
    }
    return true;
  } catch {
    return false;
  }
}

interface InnerTubeStreamResult {
  directAudioUrl?: string;
  duration?: number;
  mimeType?: string;
}

async function resolveInnerTubeDirectAudio(videoId: string): Promise<InnerTubeStreamResult> {
  if (!VIDEO_ID_RE.test(videoId)) return {};
  const visitorData = await getVisitorData();

  const clients = [
    {
      clientName: 'VISIONOS',
      clientVersion: '0.1',
      headerName: '101',
      osName: 'VISION_OS',
      osVersion: '1.3',
      deviceMake: 'Apple',
      deviceModel: 'RealityDevice14,1',
      platform: 'MOBILE',
      userAgent:
        'Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15',
    },
    {
      clientName: 'ANDROID_VR',
      clientVersion: '1.61.48',
      headerName: '28',
      osName: 'Android',
      osVersion: '12',
      deviceMake: 'Oculus',
      deviceModel: 'Quest 3',
      androidSdkVersion: 32,
      userAgent:
        'com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)',
    },
  ];

  const clientJobs = clients.map(async (c): Promise<InnerTubeStreamResult> => {
    const clientPayload: Record<string, any> = {
      clientName: c.clientName,
      clientVersion: c.clientVersion,
      hl: 'en',
      gl: 'US',
      osName: c.osName,
      osVersion: c.osVersion,
      deviceMake: c.deviceMake,
      deviceModel: c.deviceModel,
    };
    if (c.platform) clientPayload.platform = c.platform;
    if (c.androidSdkVersion) clientPayload.androidSdkVersion = c.androidSdkVersion;
    if (visitorData) clientPayload.visitorData = visitorData;

    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
      Accept: 'application/json',
      Origin: 'https://music.youtube.com',
      Referer: 'https://music.youtube.com/',
      'User-Agent': c.userAgent,
      'X-YouTube-Client-Name': c.headerName,
      'X-YouTube-Client-Version': c.clientVersion,
    };
    if (visitorData) headers['X-Goog-Visitor-Id'] = visitorData;

    const res = await fetch('https://music.youtube.com/youtubei/v1/player?prettyPrint=false', {
      method: 'POST',
      headers,
      body: JSON.stringify({
        context: { client: clientPayload },
        videoId,
        contentCheckOk: true,
        racyCheckOk: true,
      }),
      signal: AbortSignal.timeout(3200),
    });

    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const json: any = await res.json();
    if (json?.playabilityStatus?.status !== 'OK') throw new Error('Unplayable');

    const formats: any[] = [
      ...(json?.streamingData?.adaptiveFormats || []),
      ...(json?.streamingData?.formats || []),
    ];

    const audioOnly = formats
      .filter((f) => typeof f?.url === 'string' && String(f?.mimeType || '').startsWith('audio/'))
      .sort((a, b) => Number(b.bitrate || 0) - Number(a.bitrate || 0));

    const best = audioOnly[0];
    if (!best?.url) throw new Error('No audio format');
    const dur = Number(json?.videoDetails?.lengthSeconds || 0);
    return {
      directAudioUrl: String(best.url),
      duration: dur > 0 ? dur : undefined,
      mimeType: String(best.mimeType || 'audio/mp4'),
    };
  });

  try {
    return await Promise.any(clientJobs);
  } catch {
    return {};
  }
}

interface ExternalAudioResult {
  url: string;
  mimeType: string;
  duration?: number;
  sourceType: 'jiosaavn' | 'audius';
  headers?: Record<string, string>;
}

const SAAVN_DES_KEY = CryptoJS.enc.Utf8.parse('38346591');
const BAD_VERSION_TERMS = [
  'karaoke',
  'instrumental',
  'nightcore',
  'slowed',
  'reverb',
  '8d',
  'ringtone',
  'tribute',
  'originally performed',
  'cover',
  'lofi',
  'lo-fi',
  'bass boosted',
  'sped up',
  'mashup',
  'dj mix',
];

function decodeHtmlEntities(input: string): string {
  return (input || '')
    .replace(/&quot;/g, '"')
    .replace(/&#039;|&apos;/g, "'")
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>');
}

function normalizeMatchText(input: string): string {
  return decodeHtmlEntities(input)
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function decryptSaavnMediaUrl(encryptedUrl: string): string {
  try {
    const decrypted = CryptoJS.DES.decrypt(
      { ciphertext: CryptoJS.enc.Base64.parse(encryptedUrl) } as any,
      SAAVN_DES_KEY,
      {
        mode: CryptoJS.mode.ECB,
        padding: CryptoJS.pad.Pkcs7,
      }
    );
    const url = decrypted.toString(CryptoJS.enc.Utf8).trim();
    return url.startsWith('http') ? url : '';
  } catch {
    return '';
  }
}

async function probeAudioUrlPlayable(url: string, headers: Record<string, string> = {}): Promise<boolean> {
  try {
    const res = await fetch(url, {
      headers: {
        'User-Agent': DEFAULT_UA,
        Range: 'bytes=0-1023',
        ...headers,
      },
      signal: AbortSignal.timeout(2200),
    });
    if (res.status !== 200 && res.status !== 206) return false;
    const ct = (res.headers.get('content-type') || '').toLowerCase();
    return !ct.includes('text/html');
  } catch {
    return false;
  }
}

function scoreTrackCandidate(
  wantTitle: string,
  wantArtist: string,
  wantDurationSec: number,
  candTitleRaw: string,
  candArtistRaw: string,
  candDurationSec: number
): number {
  const wt = normalizeMatchText(stripTrackSuffixes(wantTitle));
  const wa = normalizeMatchText(wantArtist.split(',')[0] || wantArtist);
  const ct = normalizeMatchText(candTitleRaw);
  const ca = normalizeMatchText(candArtistRaw);
  const fullWant = `${wantTitle} ${wantArtist}`.toLowerCase();
  const fullCand = `${candTitleRaw} ${candArtistRaw}`.toLowerCase();

  let score = 0;

  // Title matching
  if (wt && ct === wt) score += 100;
  else if (wt && ct.startsWith(wt)) score += 75;
  else if (wt && ct.includes(wt)) score += 55;
  else {
    const wantTokens = wt.split(' ').filter((t) => t.length > 1);
    const candTokens = new Set(ct.split(' '));
    const overlap = wantTokens.filter((t) => candTokens.has(t)).length;
    if (wantTokens.length > 0) {
      score += Math.round((overlap / wantTokens.length) * 50);
    }
  }

  // Artist matching
  if (wa) {
    if (ca.includes(wa)) score += 45;
    else {
      const aTokens = wa.split(' ').filter((t) => t.length > 1);
      const overlap = aTokens.filter((t) => ca.includes(t)).length;
      if (aTokens.length > 0) score += Math.round((overlap / aTokens.length) * 30);
    }
  }

  // Duration closeness
  if (wantDurationSec > 20 && candDurationSec > 20) {
    const diff = Math.abs(wantDurationSec - candDurationSec);
    if (diff <= 4) score += 30;
    else if (diff <= 12) score += 18;
    else if (diff <= 25) score += 6;
    else if (diff > 60) score -= 35;
  }

  // Penalize undesired variants unless user explicitly searched for them
  for (const bad of BAD_VERSION_TERMS) {
    if (fullCand.includes(bad) && !fullWant.includes(bad)) {
      score -= 80;
    }
  }

  return score;
}

async function resolveJioSaavnAudio(
  title: string,
  artist: string,
  durationHint: number,
  quality: string
): Promise<ExternalAudioResult | null> {
  const cleanTitle = stripTrackSuffixes(title) || title;
  const primaryArtist = artist.split(/[,&]/)[0]?.trim() || '';
  const queries = Array.from(
    new Set([`${cleanTitle} ${primaryArtist}`.trim(), cleanTitle.trim()].filter(Boolean))
  );

  const candidates: Array<{ item: any; score: number }> = [];
  const seenIds = new Set<string>();

  for (const q of queries) {
    try {
      const res = await fetch(
        `https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=10&q=${encodeURIComponent(q)}`,
        {
          headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json' },
          signal: AbortSignal.timeout(3000),
        }
      );
      if (!res.ok) continue;
      const json: any = await res.json();
      const results: any[] = Array.isArray(json?.results) ? json.results : [];
      for (const item of results) {
        const id = String(item?.id || '');
        const enc = item?.more_info?.encrypted_media_url;
        if (!id || !enc || seenIds.has(id)) continue;
        seenIds.add(id);

        const candTitle = decodeHtmlEntities(String(item?.title || ''));
        const candArtist = decodeHtmlEntities(
          String(
            item?.more_info?.artistMap?.primary_artists?.map((a: any) => a?.name).filter(Boolean).join(', ') ||
              item?.subtitle ||
              ''
          )
        );
        const candDur = Number(item?.more_info?.duration || 0);
        const score = scoreTrackCandidate(title, artist, durationHint, candTitle, candArtist, candDur);
        candidates.push({ item, score });
      }
      if (candidates.some((c) => c.score >= 120)) break;
    } catch {
      // try next query
    }
  }

  candidates.sort((a, b) => b.score - a.score);
  const topCandidates = candidates.filter((c) => c.score >= 30).slice(0, 3);
  if (topCandidates.length === 0) return null;

  const qUpper = (quality || 'MAX').toUpperCase();
  const bitrates =
    qUpper === 'LOW'
      ? ['_96.mp4', '_160.mp4']
      : qUpper === 'MED'
        ? ['_160.mp4', '_96.mp4', '_320.mp4']
        : ['_320.mp4', '_160.mp4', '_96.mp4'];

  for (const { item } of topCandidates) {
    const base = decryptSaavnMediaUrl(String(item?.more_info?.encrypted_media_url || ''));
    if (!base) continue;

    const urlsToTry = Array.from(
      new Set(bitrates.map((br) => base.replace(/_(96|160|320)\.mp4/i, br)).concat(base))
    );
    const probeResults = await Promise.all(
      urlsToTry.map(async (candidateUrl) => ({
        url: candidateUrl,
        ok: await probeAudioUrlPlayable(candidateUrl),
      }))
    );
    const firstOk = probeResults.find((p) => p.ok);
    if (firstOk) {
      const dur = Number(item?.more_info?.duration || 0);
      return {
        url: firstOk.url,
        mimeType: 'audio/mp4',
        duration: dur > 0 ? dur : undefined,
        sourceType: 'jiosaavn',
        headers: { 'User-Agent': DEFAULT_UA },
      };
    }
  }

  return null;
}

async function resolveAudiusAudio(
  title: string,
  artist: string,
  durationHint: number
): Promise<ExternalAudioResult | null> {
  const cleanTitle = stripTrackSuffixes(title) || title;
  const query = `${cleanTitle} ${artist.split(/[,&]/)[0] || ''}`.trim();
  if (!query) return null;
  try {
    const res = await fetch(
      `https://discoveryprovider.audius.co/v1/tracks/search?query=${encodeURIComponent(query)}&app_name=AVOPLAY`,
      {
        headers: { 'User-Agent': DEFAULT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(4500),
      }
    );
    if (!res.ok) return null;
    const json: any = await res.json();
    const list: any[] = Array.isArray(json?.data) ? json.data : [];
    const scored = list
      .filter((t) => t?.id && !t?.is_stream_gated)
      .map((t) => ({
        t,
        score: scoreTrackCandidate(
          title,
          artist,
          durationHint,
          String(t?.title || ''),
          String(t?.user?.name || ''),
          Number(t?.duration || 0)
        ),
      }))
      .filter((x) => x.score >= 45)
      .sort((a, b) => b.score - a.score);

    const best = scored[0]?.t;
    if (!best?.id) return null;

    const streamUrl = `https://discoveryprovider.audius.co/v1/tracks/${encodeURIComponent(best.id)}/stream?app_name=AVOPLAY`;
    const ok = await probeAudioUrlPlayable(streamUrl);
    if (!ok) return null;

    const dur = Number(best?.duration || 0);
    return {
      url: streamUrl,
      mimeType: 'audio/mpeg',
      duration: dur > 0 ? dur : undefined,
      sourceType: 'audius',
      headers: { 'User-Agent': DEFAULT_UA },
    };
  } catch {
    return null;
  }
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

// 1. Trending & Home Discovery (Pure YouTube Music Home + Charts + Explore)
musicRouter.get('/trending', async (_req: Request, res: Response) => {
  try {
    if (trendingCache.data && Date.now() - trendingCache.timestamp < CACHE_TTL_MS) {
      return res.json(trendingCache.data);
    }

    const payload = await getYtmHomeFeed();
    trendingCache.data = payload;
    trendingCache.timestamp = Date.now();
    res.json(payload);
  } catch (err) {
    console.error('[MusicRouter] YTM trending error:', err);
    res.status(500).json({ error: 'Failed to load YouTube Music home feed' });
  }
});

// 2. Search (Pure YouTube Music: All, Songs, Videos, Albums, Artists, Playlists)
musicRouter.get('/search', async (req: Request, res: Response) => {
  const query = String(req.query.q || '').trim();
  const type = String(req.query.type || 'all').toLowerCase();

  if (!query) {
    return res.json({ query: '', songs: [], videos: [], albums: [], artists: [], playlists: [] });
  }

  const cacheKey = `${query.toLowerCase()}::${type}`;
  const cached = searchCache.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < CACHE_TTL_MS) {
    return res.json(cached.data);
  }

  try {
    const result = await searchYtm(query);
    searchCache.set(cacheKey, { data: result, timestamp: Date.now() });
    res.json(result);
  } catch (err) {
    console.error('[MusicRouter] YTM search error:', err);
    res.status(500).json({ error: 'YouTube Music search failed' });
  }
});

// 2b. Live Search Suggestions (Pure YouTube Music InnerTube)
musicRouter.get('/suggestions', async (req: Request, res: Response) => {
  const query = String(req.query.q || '').trim();
  if (query.length < 2) {
    return res.json({ queries: [], recommendedTracks: [] });
  }
  try {
    const result = await getYtmSuggestions(query);
    res.json(result);
  } catch {
    res.json({ queries: [], recommendedTracks: [] });
  }
});

// 3. Track Details
musicRouter.get('/details', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  if (!id) return res.status(400).json({ error: 'Missing track id' });

  try {
    if (VIDEO_ID_RE.test(id)) {
      const radio = await getYtmAutomixRadio({ videoId: id });
      const title = radio.tracks[0]?.title ? `Mix · ${radio.tracks[0].title}` : 'YouTube Music Track';
      const fallback: YtmTrack = {
        id,
        title,
        artist: 'YouTube Music',
        album: 'YouTube Music',
        duration: 200,
        durationFormatted: formatDurationSec(200),
        coverUrl: upgradeYtmImageUrl(`https://i.ytimg.com/vi/${id}/maxresdefault.jpg`),
        audioUrl: '',
        sourceType: 'youtube',
        youtubeId: id,
        youtubeIds: [id],
        hasLyrics: true,
        ...inferYtmGenreMood(title, 'YouTube Music'),
      };
      return res.json(fallback);
    }

    const searchRes = await searchYtm(id);
    if (searchRes.songs[0]) return res.json(searchRes.songs[0]);
    res.status(404).json({ error: 'Track not found' });
  } catch (err) {
    console.error('[MusicRouter] Details error:', err);
    res.status(500).json({ error: 'Failed to load track details' });
  }
});

// 4. Resolve Stream (YouTube Music InnerTube -> JioSaavn 320kbps AAC -> Audius fallback)
musicRouter.get('/resolve-stream', async (req: Request, res: Response) => {
  const title = String(req.query.title || '').trim();
  const artist = String(req.query.artist || '').trim();
  const requestedId = String(req.query.videoId || req.query.id || '').trim();
  const durationHint = Number(req.query.duration || 0);
  const quality = String(req.query.quality || 'MAX').trim().toUpperCase();
  const forceRefresh = req.query.forceRefresh === '1' || req.query.forceRefresh === 'true';
  const skipYoutube = req.query.skipYoutube === '1' || req.query.skipYoutube === 'true';

  if (!requestedId && !title) {
    return res.status(400).json({ error: 'Missing title or videoId' });
  }

  const cacheKey = `${requestedId || `${title.toLowerCase()}::${artist.toLowerCase()}`}::${quality}::${skipYoutube ? 'noyt' : 'yt'}`;
  const cached = !forceRefresh ? streamCache.get(cacheKey) : undefined;
  if (cached && Date.now() - cached.timestamp < 1000 * 60 * 15) {
    return res.json(cached.data);
  }

  try {
    let youtubeId = VIDEO_ID_RE.test(requestedId) ? requestedId : '';
    let youtubeIds: string[] = youtubeId ? [youtubeId] : [];
    let resolvedDuration = durationHint > 0 ? durationHint : undefined;
    let resolvedTitle = title;
    let resolvedArtist = artist;

    if (!youtubeId && title) {
      const q = `${stripTrackSuffixes(title)} ${artist}`.trim();
      try {
        const found = await searchYtm(q);
        const candidates = [...found.songs, ...found.videos];
        youtubeIds = candidates.map((c) => c.youtubeId).filter((v): v is string => Boolean(v)).slice(0, 5);
        youtubeId = youtubeIds[0] || '';
        if (!resolvedDuration && candidates[0]?.duration) {
          resolvedDuration = candidates[0].duration;
        }
      } catch {
        // continue to external audio providers
      }
    }

    let directAudioUrl: string | undefined;
    let mimeType = 'audio/mp4';
    let sourceType = 'youtube';
    let headers: Record<string, string> | undefined;

    // 1. Race YouTube InnerTube direct audio and JioSaavn 320kbps AAC in parallel so stalled YouTube never blocks playback
    const innerPromise =
      !skipYoutube && youtubeId
        ? resolveInnerTubeDirectAudio(youtubeId).catch(() => ({} as InnerTubeStreamResult))
        : Promise.resolve({} as InnerTubeStreamResult);
    const saavnPromise = resolvedTitle
      ? resolveJioSaavnAudio(resolvedTitle, resolvedArtist, resolvedDuration || durationHint, quality).catch(() => null)
      : Promise.resolve(null);

    const inner = await innerPromise;
    if (inner.directAudioUrl) {
      directAudioUrl = `/api/music/stream-proxy?url=${encodeURIComponent(inner.directAudioUrl)}`;
      mimeType = inner.mimeType || 'audio/mp4';
      sourceType = 'youtube';
    }
    if (inner.duration) {
      resolvedDuration = inner.duration;
    }

    // 2. Fallback to already-racing JioSaavn 320kbps AAC/M4A (zero extra wait if InnerTube failed)
    if (!directAudioUrl && resolvedTitle) {
      const saavn = await saavnPromise;
      if (saavn?.url) {
        directAudioUrl = saavn.url;
        mimeType = saavn.mimeType;
        sourceType = saavn.sourceType;
        headers = saavn.headers;
        if (!resolvedDuration && saavn.duration) resolvedDuration = saavn.duration;
      }
    }

    // 3. Fallback to Audius API
    if (!directAudioUrl && resolvedTitle) {
      const audius = await resolveAudiusAudio(
        resolvedTitle,
        resolvedArtist,
        resolvedDuration || durationHint
      );
      if (audius?.url) {
        directAudioUrl = audius.url;
        mimeType = audius.mimeType;
        sourceType = audius.sourceType;
        headers = audius.headers;
        if (!resolvedDuration && audius.duration) resolvedDuration = audius.duration;
      }
    }

    const payload = {
      sourceType,
      youtubeId: youtubeId || undefined,
      youtubeIds,
      directAudioUrl,
      audioUrl: directAudioUrl,
      audioUrl320: sourceType === 'jiosaavn' ? directAudioUrl : undefined,
      mimeType: directAudioUrl ? mimeType : undefined,
      headers,
      duration: resolvedDuration,
    };

    if (directAudioUrl) {
      streamCache.set(cacheKey, { data: payload, timestamp: Date.now() });
    }
    res.json(payload);
  } catch (err) {
    console.error('[MusicRouter] Resolve stream error:', err);
    res.json({ sourceType: 'youtube', youtubeIds: [] });
  }
});

// 5. Metrolist Automix Auto-Next Radio (/next RDAMVM<videoId> + automix)
musicRouter.get('/radio', async (req: Request, res: Response) => {
  const trackId = String(req.query.trackId || '').trim();
  const title = String(req.query.title || '').trim();
  const artist = String(req.query.artist || '').trim();
  const excludeIdsRaw = String(req.query.excludeIds || '');
  const excludeIds = excludeIdsRaw
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

  try {
    const result = await getYtmAutomixRadio({
      videoId: VIDEO_ID_RE.test(trackId) ? trackId : undefined,
      title,
      artist,
      excludeIds,
    });
    res.json(result);
  } catch (err) {
    console.error('[MusicRouter] Automix radio error:', err);
    res.json({ genre: 'Pop', mood: 'Feel Good', language: 'English', tracks: [] });
  }
});

// 6. Album Details (Pure YouTube Music MPRE / OLAK)
musicRouter.get('/album', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  const title = String(req.query.title || '').trim();
  const artist = String(req.query.artist || '').trim();
  if (!id && !title) return res.status(400).json({ error: 'Missing album id or title' });

  const key = `${id}::${title}`.toLowerCase();
  const cached = albumCache.get(key);
  if (cached && Date.now() - cached.timestamp < CACHE_TTL_MS) {
    return res.json(cached.data);
  }

  try {
    const album = await getYtmAlbumDetails(id, title, artist);
    if (!album) return res.status(404).json({ error: 'Album not found' });
    albumCache.set(key, { data: album, timestamp: Date.now() });
    res.json(album);
  } catch (err) {
    console.error('[MusicRouter] Album details error:', err);
    res.status(500).json({ error: 'Failed to load album' });
  }
});

// 7. Playlist Details (Pure YouTube Music VL / PL / RDCLAK)
musicRouter.get('/playlist', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  if (!id) return res.status(400).json({ error: 'Missing playlist id' });

  const cached = playlistCache.get(id);
  if (cached && Date.now() - cached.timestamp < CACHE_TTL_MS) {
    return res.json(cached.data);
  }

  try {
    const playlist = await getYtmPlaylistDetails(id);
    if (!playlist) return res.status(404).json({ error: 'Playlist not found' });
    playlistCache.set(id, { data: playlist, timestamp: Date.now() });
    res.json(playlist);
  } catch (err) {
    console.error('[MusicRouter] Playlist details error:', err);
    res.status(500).json({ error: 'Failed to load playlist' });
  }
});

// 8. Artist Details (Pure YouTube Music UC... channel browse)
musicRouter.get('/artist', async (req: Request, res: Response) => {
  const id = String(req.query.id || '').trim();
  const name = String(req.query.name || '').trim();
  if (!id && !name) return res.status(400).json({ error: 'Missing artist id or name' });

  const key = `${id}::${name}`.toLowerCase();
  const cached = artistCache.get(key);
  if (cached && Date.now() - cached.timestamp < CACHE_TTL_MS) {
    return res.json(cached.data);
  }

  try {
    const artist = await getYtmArtistDetails(id, name);
    if (!artist) return res.status(404).json({ error: 'Artist not found' });
    artistCache.set(key, { data: artist, timestamp: Date.now() });
    res.json(artist);
  } catch (err) {
    console.error('[MusicRouter] Artist details error:', err);
    res.status(500).json({ error: 'Failed to load artist' });
  }
});

// 9. Multi-Provider Lyrics (Paxsenix, BetterLyrics, Unison, LyricsPlus, SimpMusic, LrcLib, KuGou, YouTube Music)
musicRouter.get('/lyrics/providers', (_req: Request, res: Response) => {
  res.json([
    {
      id: 'Paxsenix',
      name: 'Paxsenix',
      description: 'Apple Music syllable-level sync with background vocals & singer roles',
      hasWordSync: true,
      defaultPriority: 1,
    },
    {
      id: 'BetterLyrics',
      name: 'BetterLyrics',
      description: 'Word-synced TTML XML with singer roles and syllable timing',
      hasWordSync: true,
      defaultPriority: 2,
    },
    {
      id: 'Unison',
      name: 'Unison',
      description: 'Word-synced TTML XML mirror',
      hasWordSync: true,
      defaultPriority: 3,
    },
    {
      id: 'LyricsPlus',
      name: 'LyricsPlus',
      description: 'Apple Music, Musixmatch & Spotify word/syllable JSON across rotating mirrors',
      hasWordSync: true,
      defaultPriority: 4,
    },
    {
      id: 'SimpMusic',
      name: 'SimpMusic',
      description: 'YouTube videoId lyrics lookup',
      hasWordSync: false,
      defaultPriority: 5,
    },
    {
      id: 'LrcLib',
      name: 'LrcLib',
      description: 'Duration-scored community LRC database',
      hasWordSync: false,
      defaultPriority: 6,
    },
    {
      id: 'KuGou',
      name: 'KuGou',
      description: 'Base64-decoded line-synced LRC database',
      hasWordSync: false,
      defaultPriority: 7,
    },
    {
      id: 'YouTube Music',
      name: 'YouTube Music',
      description: 'Native captions fallback',
      hasWordSync: false,
      defaultPriority: 8,
    },
  ]);
});

musicRouter.get('/lyrics', async (req: Request, res: Response) => {
  const rawTrack = String(req.query.track || '').trim();
  const rawArtist = String(req.query.artist || '').trim();
  const rawAlbum = String(req.query.album || '').trim();
  const songId = String(req.query.id || req.query.videoId || '').trim();
  const durationSec = Number(req.query.duration || 0);
  const preferredProvider = (req.query.provider as any) || undefined;

  if (!rawTrack) return res.status(400).json({ error: 'Missing track parameter' });

  try {
    const { resolveMultiProviderLyrics } = await import('./lyricsProviders');
    const result = await resolveMultiProviderLyrics({
      title: rawTrack,
      artist: rawArtist,
      album: rawAlbum,
      videoId: VIDEO_ID_RE.test(songId) ? songId : undefined,
      durationSec,
      preferredProvider,
      ytmFallbackFetcher: getYtmLyricsText,
    });
    res.json(result);
  } catch (err) {
    console.error('[MusicRouter] Lyrics error:', err);
    res.status(500).json({ error: 'Failed to resolve lyrics' });
  }
});

// 10. SSRF-safe Stream Proxy for adaptive & CDN audio URLs
musicRouter.get('/stream-proxy', async (req: Request, res: Response) => {
  const streamUrl = String(req.query.url || '').trim();
  if (!streamUrl || !isAllowedAudioStreamUrl(streamUrl)) {
    return res.status(400).send('Invalid or disallowed audio URL');
  }

  const controller = new AbortController();
  const onClose = () => controller.abort();
  req.on('close', onClose);

  try {
    let host = '';
    try {
      host = new URL(streamUrl).hostname.toLowerCase();
    } catch {
      host = '';
    }
    const isYouTubeCdn = host.includes('googlevideo.com') || host.includes('youtube.com');

    const fetchHeaders: Record<string, string> = {
      'User-Agent': DEFAULT_UA,
    };
    if (isYouTubeCdn) {
      fetchHeaders.Referer = 'https://music.youtube.com/';
      fetchHeaders.Origin = 'https://music.youtube.com';
    }
    if (typeof req.headers.range === 'string' && req.headers.range.trim()) {
      fetchHeaders.Range = req.headers.range.trim();
    }

    const audioRes = await fetch(streamUrl, {
      headers: fetchHeaders,
      signal: AbortSignal.any
        ? AbortSignal.any([controller.signal, AbortSignal.timeout(20000)])
        : controller.signal,
    });

    if (!audioRes.ok && audioRes.status !== 206) {
      return res.status(audioRes.status).send('Audio stream error');
    }

    res.status(audioRes.status);
    res.setHeader('Content-Type', audioRes.headers.get('content-type') || 'audio/mp4');
    res.setHeader('Accept-Ranges', audioRes.headers.get('accept-ranges') || 'bytes');
    res.setHeader('Access-Control-Allow-Origin', '*');

    const contentLength = audioRes.headers.get('content-length');
    const contentRange = audioRes.headers.get('content-range');
    if (contentLength) res.setHeader('Content-Length', contentLength);
    if (contentRange) res.setHeader('Content-Range', contentRange);

    if (!audioRes.body) return res.end();
    const reader = audioRes.body.getReader();
    const pump = async () => {
      while (!res.destroyed && !controller.signal.aborted) {
        const { done, value } = await reader.read();
        if (done) {
          if (!res.writableEnded) res.end();
          break;
        }
        if (value) {
          res.write(value);
        }
      }
    };
    pump().catch(() => {
      if (!res.writableEnded) res.end();
    });
  } catch (err) {
    if (!controller.signal.aborted && !res.headersSent) {
      console.error('[MusicRouter] Stream proxy error:', err);
      res.status(502).send('Failed to stream audio');
    } else if (!res.writableEnded) {
      res.end();
    }
  } finally {
    req.off('close', onClose);
  }
});

// Legacy route compatibility (backed purely by YouTube Music — no JioSaavn/Audius/iTunes/Lastfm)
musicRouter.get('/flix-music/discover', async (_req: Request, res: Response) => {
  try {
    const home = trendingCache.data || (await getYtmHomeFeed());
    res.json({
      providerName: 'YouTube Music',
      country: 'us',
      lastfmConnected: false,
      topTracks: home.trendingSongs || [],
      trendingTracks: home.trendingSongs?.slice(6, 20) || [],
      audiusTracks: [],
      topAlbums: home.featuredAlbums || [],
      playlists: home.playlists || [],
      lastfmTracks: [],
    });
  } catch {
    res.json({
      providerName: 'YouTube Music',
      country: 'us',
      lastfmConnected: false,
      topTracks: [],
      trendingTracks: [],
      audiusTracks: [],
      topAlbums: [],
      playlists: [],
      lastfmTracks: [],
    });
  }
});

flixMusicRouter.get('/manifest.json', (_req: Request, res: Response) => {
  res.json({
    id: 'com.avostream.ytmusic',
    version: '2.0.0',
    name: 'YouTube Music',
    description: 'Pure YouTube Music streaming provider',
    resources: [],
    types: ['music'],
    catalogs: [],
  });
});

flixMusicRouter.use((_req: Request, res: Response) => {
  res.json({ metas: [], streams: [] });
});
