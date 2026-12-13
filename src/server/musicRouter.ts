import { Router, Request, Response } from 'express';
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

  for (const c of clients) {
    try {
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
        signal: AbortSignal.timeout(4500),
      });

      if (!res.ok) continue;
      const json: any = await res.json();
      if (json?.playabilityStatus?.status !== 'OK') continue;

      const formats: any[] = [
        ...(json?.streamingData?.adaptiveFormats || []),
        ...(json?.streamingData?.formats || []),
      ];

      const audioOnly = formats
        .filter((f) => typeof f?.url === 'string' && String(f?.mimeType || '').startsWith('audio/'))
        .sort((a, b) => Number(b.bitrate || 0) - Number(a.bitrate || 0));

      const best = audioOnly[0];
      if (best?.url) {
        const dur = Number(json?.videoDetails?.lengthSeconds || 0);
        return {
          directAudioUrl: String(best.url),
          duration: dur > 0 ? dur : undefined,
          mimeType: String(best.mimeType || 'audio/mp4'),
        };
      }
    } catch {
      // try next InnerTube client
    }
  }

  return {};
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

// 4. Resolve Stream (Pure YouTube Music videoId + optional InnerTube direct audio)
musicRouter.get('/resolve-stream', async (req: Request, res: Response) => {
  const title = String(req.query.title || '').trim();
  const artist = String(req.query.artist || '').trim();
  const requestedId = String(req.query.videoId || req.query.id || '').trim();
  const durationHint = Number(req.query.duration || 0);

  if (!requestedId && !title) {
    return res.status(400).json({ error: 'Missing title or videoId' });
  }

  const cacheKey = requestedId || `${title.toLowerCase()}::${artist.toLowerCase()}`;
  const cached = streamCache.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < 1000 * 60 * 5) {
    return res.json(cached.data);
  }

  try {
    let youtubeId = VIDEO_ID_RE.test(requestedId) ? requestedId : '';
    let youtubeIds: string[] = youtubeId ? [youtubeId] : [];
    let resolvedDuration = durationHint > 0 ? durationHint : undefined;

    if (!youtubeId && title) {
      const q = `${stripTrackSuffixes(title)} ${artist}`.trim();
      const found = await searchYtm(q);
      const candidates = [...found.songs, ...found.videos];
      youtubeIds = candidates.map((c) => c.youtubeId).filter((v): v is string => Boolean(v)).slice(0, 5);
      youtubeId = youtubeIds[0] || '';
      if (!resolvedDuration && candidates[0]?.duration) {
        resolvedDuration = candidates[0].duration;
      }
    }

    let directAudioUrl: string | undefined;
    if (youtubeId) {
      const inner = await resolveInnerTubeDirectAudio(youtubeId);
      if (inner.directAudioUrl) {
        directAudioUrl = `/api/music/stream-proxy?url=${encodeURIComponent(inner.directAudioUrl)}`;
      }
      if (inner.duration) {
        resolvedDuration = inner.duration;
      }
    }

    const payload = {
      sourceType: 'youtube' as const,
      youtubeId: youtubeId || undefined,
      youtubeIds,
      directAudioUrl,
      audioUrl: directAudioUrl,
      duration: resolvedDuration,
    };

    if (youtubeId) {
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

// 9. Lyrics (Synced LRCLib + YouTube Music /next Lyrics tab fallback)
musicRouter.get('/lyrics', async (req: Request, res: Response) => {
  const rawTrack = String(req.query.track || '').trim();
  const rawArtist = String(req.query.artist || '').trim();
  const songId = String(req.query.id || '').trim();
  const durationSec = Number(req.query.duration || 0);

  if (!rawTrack) return res.status(400).json({ error: 'Missing track parameter' });

  const cleanTrack = stripTrackSuffixes(rawTrack);
  const primaryArtist = rawArtist.split(',')[0].trim();

  try {
    // 1. LRCLib synced match
    const lrcRes = await fetch(
      `https://lrclib.net/api/get?track_name=${encodeURIComponent(cleanTrack)}&artist_name=${encodeURIComponent(primaryArtist)}`,
      { headers: { 'User-Agent': 'YouTubeMusicPlayer/1.0' }, signal: AbortSignal.timeout(4000) }
    ).catch(() => null);

    if (lrcRes?.ok) {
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

    // 2. LRCLib search fallback
    const lrcSearchRes = await fetch(
      `https://lrclib.net/api/search?q=${encodeURIComponent(`${cleanTrack} ${primaryArtist}`.trim())}`,
      { headers: { 'User-Agent': 'YouTubeMusicPlayer/1.0' }, signal: AbortSignal.timeout(4500) }
    ).catch(() => null);

    if (lrcSearchRes?.ok) {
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

    // 3. Pure YouTube Music /next lyrics tab fallback
    const videoId = VIDEO_ID_RE.test(songId) ? songId : '';
    if (videoId) {
      const ytmText = await getYtmLyricsText(videoId);
      if (ytmText) {
        const rawLines = ytmText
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
          plainLyrics: ytmText,
        });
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

// 10. SSRF-safe Stream Proxy for YouTube CDN adaptive audio URLs
musicRouter.get('/stream-proxy', async (req: Request, res: Response) => {
  const streamUrl = String(req.query.url || '').trim();
  if (!streamUrl || !isAllowedAudioStreamUrl(streamUrl)) {
    return res.status(400).json({ error: 'Invalid or disallowed audio URL' });
  }

  try {
    const fetchHeaders: Record<string, string> = {
      'User-Agent': DEFAULT_UA,
      Referer: 'https://music.youtube.com/',
      Origin: 'https://music.youtube.com',
    };
    if (typeof req.headers.range === 'string' && req.headers.range.trim()) {
      fetchHeaders.Range = req.headers.range.trim();
    }

    const audioRes = await fetch(streamUrl, {
      headers: fetchHeaders,
      signal: AbortSignal.timeout(15000),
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
      while (true) {
        const { done, value } = await reader.read();
        if (done) {
          res.end();
          break;
        }
        res.write(value);
      }
    };
    pump().catch(() => res.end());
  } catch (err) {
    console.error('[MusicRouter] Stream proxy error:', err);
    res.status(502).send('Failed to stream audio');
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
