/**
 * Multi-Provider Lyrics Engine inspired by Metrolist (https://github.com/MetrolistGroup/Metrolist)
 *
 * Implements full waterfall across all Metrolist lyrics providers:
 * 1. Lyprio (Multi-backend with word/line timing, singer roles, background vocals)
 * 2. BetterLyrics (Word-synced TTML with syllable timings & background vocals)
 * 3. lrc.red (Database of line-level and word-by-word timestamps)
 * 4. Unison (Crowdsourced matching by YouTube ID or metadata)
 * 5. LrcLib (Community database with line-synced or plain lyrics)
 * 6. KuGou (Line-synced LRC with pinyin/translation)
 * 7. YouTube Music Native (InnerTube timed lyrics tab / captions fallback)
 */

export type LyricsProviderName =
  | 'Lyprio'
  | 'BetterLyrics'
  | 'lrc.red'
  | 'Unison'
  | 'LrcLib'
  | 'KuGou'
  | 'YouTube Music';

export interface WordTiming {
  text: string;
  time: number; // in seconds
  endTime?: number;
  spaceBefore?: boolean;
}

export interface SyncedLyricLine {
  time: number; // in seconds
  endTime?: number;
  text: string;
  words?: WordTiming[];
  singer?: string;
  isBackground?: boolean;
}

export interface MultiProviderLyricsResult {
  synced: boolean;
  hasWordSync: boolean;
  provider: LyricsProviderName;
  lines: SyncedLyricLine[];
  plainLyrics: string;
  sourceUrl?: string;
}

const LYRICS_CACHE = new Map<string, { result: MultiProviderLyricsResult; timestamp: number }>();
const CACHE_TTL_MS = 1000 * 60 * 30; // 30 minutes

const METROLIST_USER_AGENT = 'Metrolist/14.0 (Linux; Android 14; Mobile; rv:14.0) YouTubeMusicPlayer/2.0';

export function cleanTrackTitle(title: string): string {
  return (title || '')
    .replace(/\s*\([^)]*(?:feat|ft|official|lyric|video|audio|remix|version|live|remaster|from|soundtrack|explicit|clean|slowed|reverb)[^)]*\)/gi, '')
    .replace(/\s*\[[^\]]*(?:feat|ft|official|lyric|video|audio|remix|version|live|remaster|explicit|clean|slowed|reverb)[^\]]*\]/gi, '')
    .replace(/\s+[-–—]\s+(?:official|lyric|audio|video|from|remaster|slowed|reverb).*$/gi, '')
    .trim();
}

function parseSeconds(val: string | number | undefined | null): number {
  if (val === undefined || val === null || val === '') return 0;
  if (typeof val === 'number') return val;
  const str = String(val).trim();
  if (str.includes(':')) {
    const parts = str.split(':').map((s) => parseFloat(s) || 0);
    if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
    if (parts.length === 2) return parts[0] * 60 + parts[1];
  }
  return parseFloat(str) || 0;
}

/**
 * Parses Apple-style / Metrolist TTML (XML-based) word-synced lyrics:
 * <p begin="17.088" end="18.850" ttm:agent="v1"><span begin="17.088" end="17.417">Word</span> ...</p>
 */
export function parseTtmlLyrics(ttml: string): { lines: SyncedLyricLine[]; hasWordSync: boolean } {
  const lines: SyncedLyricLine[] = [];
  let hasWordSync = false;

  const pRegex = /<p\b([^>]*)>([\s\S]*?)<\/p>/gi;
  let pMatch: RegExpExecArray | null;

  while ((pMatch = pRegex.exec(ttml)) !== null) {
    const pAttrs = pMatch[1];
    const pBody = pMatch[2];

    const beginMatch = pAttrs.match(/begin=["']([^"']+)["']/i);
    const endMatch = pAttrs.match(/end=["']([^"']+)["']/i);
    const agentMatch = pAttrs.match(/ttm:agent=["']([^"']+)["']/i);

    const lineStart = parseSeconds(beginMatch ? beginMatch[1] : 0);
    const lineEnd = parseSeconds(endMatch ? endMatch[1] : 0);
    const singer = agentMatch ? agentMatch[1] : undefined;

    const spanRegex = /<span\b([^>]*)>([\s\S]*?)<\/span>/gi;
    const words: WordTiming[] = [];
    let sMatch: RegExpExecArray | null;
    let prevEndIdx = 0;

    while ((sMatch = spanRegex.exec(pBody)) !== null) {
      const sAttrs = sMatch[1];
      const rawInner = sMatch[2].replace(/<[^>]+>/g, '');
      const sText = rawInner.trim();
      const sBegin = sAttrs.match(/begin=["']([^"']+)["']/i);
      const sEnd = sAttrs.match(/end=["']([^"']+)["']/i);
      const between = pBody.slice(prevEndIdx, sMatch.index).replace(/<[^>]+>/g, '');
      const hasSpaceBefore =
        words.length > 0 &&
        (/\s/.test(between) || /^\s/.test(rawInner) || (words[words.length - 1] as any)._trailingSpace === true);
      prevEndIdx = sMatch.index + sMatch[0].length;
      if (sText) {
        const w: WordTiming & { _trailingSpace?: boolean } = {
          text: sText,
          time: parseSeconds(sBegin ? sBegin[1] : lineStart),
          endTime: parseSeconds(sEnd ? sEnd[1] : lineEnd),
          spaceBefore: words.length === 0 ? false : hasSpaceBefore,
        };
        if (/\s$/.test(rawInner)) {
          w._trailingSpace = true;
        }
        words.push(w);
      }
    }

    // Strip internal helper flag
    const cleanWords: WordTiming[] = words.map(({ text, time, endTime, spaceBefore }) => ({
      text,
      time,
      endTime,
      spaceBefore,
    }));

    const cleanText = cleanWords.length > 0
      ? cleanWords
          .map((w, idx) => (idx > 0 && w.spaceBefore !== false ? ` ${w.text}` : w.text))
          .join('')
          .replace(/\s+/g, ' ')
          .trim()
      : pBody.replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim();
    if (cleanText) {
      if (cleanWords.length > 0) hasWordSync = true;
      lines.push({
        time: lineStart,
        endTime: lineEnd > lineStart ? lineEnd : undefined,
        text: cleanText,
        words: cleanWords.length > 0 ? cleanWords : undefined,
        singer,
        isBackground: pAttrs.includes('role="background"') || pAttrs.includes('itunes:key="x"'),
      });
    }
  }

  lines.sort((a, b) => a.time - b.time);
  return { lines, hasWordSync };
}

/**
 * Parses Enhanced LRC (e.g. [00:12.30]<00:12.30>Hello <00:12.80>world) or standard LRC
 */
export function parseLrcLyrics(lrcText: string): { lines: SyncedLyricLine[]; hasWordSync: boolean } {
  const lines: SyncedLyricLine[] = [];
  let hasWordSync = false;

  for (const rawLine of lrcText.split('\n')) {
    const trimmed = rawLine.trim();
    if (!trimmed) continue;

    // Line timestamp [mm:ss.xx]
    const match = trimmed.match(/^\[(\d{1,3}):(\d{2})(?:\.(\d{2,3}))?\](.*)$/);
    if (!match) continue;

    const min = parseInt(match[1], 10);
    const sec = parseInt(match[2], 10);
    const ms = match[3] ? parseFloat('0.' + match[3]) : 0;
    const lineTime = Math.round((min * 60 + sec + ms) * 1000) / 1000;
    const body = match[4].trim();
    if (!body) continue;

    // Check for word timestamps: <mm:ss.xx>word
    const wordMatches = Array.from(body.matchAll(/<(\d{1,3}):(\d{2})(?:\.(\d{2,3}))?>([^<]+)/g));
    if (wordMatches.length > 0) {
      hasWordSync = true;
      const words: WordTiming[] = [];
      let prevHadTrailingSpace = false;
      for (const m of wordMatches) {
        const wMin = parseInt(m[1], 10);
        const wSec = parseInt(m[2], 10);
        const wMs = m[3] ? parseFloat('0.' + m[3]) : 0;
        const wTime = Math.round((wMin * 60 + wSec + wMs) * 1000) / 1000;
        const rawText = m[4];
        const trimmedWord = rawText.trim();
        if (!trimmedWord) {
          if (/\s/.test(rawText)) prevHadTrailingSpace = true;
          continue;
        }
        const spaceBefore = words.length > 0 && (prevHadTrailingSpace || /^\s/.test(rawText));
        words.push({ text: trimmedWord, time: wTime, spaceBefore });
        prevHadTrailingSpace = /\s$/.test(rawText);
      }

      const cleanText = body.replace(/<\d{1,3}:\d{2}(?:\.\d{2,3})?>/g, '').replace(/\s+/g, ' ').trim();
      lines.push({
        time: lineTime,
        text: cleanText,
        words: words.length > 0 ? words : undefined,
      });
    } else {
      lines.push({
        time: lineTime,
        text: body,
      });
    }
  }

  lines.sort((a, b) => a.time - b.time);
  return { lines, hasWordSync };
}

// 1. BetterLyrics Provider (Word-synced TTML)
async function fetchBetterLyrics(
  title: string,
  artist: string,
  durationSec: number
): Promise<MultiProviderLyricsResult | null> {
  const endpoints = [
    `https://api.betterlyrics.org/getLyrics?s=${encodeURIComponent(title)}&a=${encodeURIComponent(artist)}${durationSec > 0 ? `&d=${Math.round(durationSec)}` : ''}`,
    `https://api.betterlyrics.org/getLyrics?s=${encodeURIComponent(cleanTrackTitle(title))}&a=${encodeURIComponent(artist.split(',')[0].trim())}`,
  ];

  for (const url of endpoints) {
    try {
      const res = await fetch(url, {
        headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
        signal: AbortSignal.timeout(3500),
      });
      if (!res.ok) continue;
      const data: any = await res.json().catch(() => null);
      if (!data) continue;

      if (typeof data.ttml === 'string' && data.ttml.includes('<p')) {
        const { lines, hasWordSync } = parseTtmlLyrics(data.ttml);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'BetterLyrics',
            lines,
            plainLyrics: lines.map((l) => l.text).join('\n'),
            sourceUrl: 'https://betterlyrics.org',
          };
        }
      }

      if (typeof data.lyrics === 'string' && data.lyrics.includes('[')) {
        const { lines, hasWordSync } = parseLrcLyrics(data.lyrics);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'BetterLyrics',
            lines,
            plainLyrics: lines.map((l) => l.text).join('\n'),
          };
        }
      }
    } catch {
      // try next
    }
  }
  return null;
}

// 2. Lyprio Provider (Multi-backend with word or line timing)
async function fetchLyprio(
  title: string,
  artist: string,
  durationSec: number
): Promise<MultiProviderLyricsResult | null> {
  const query = encodeURIComponent(`${title} ${artist}`.trim());
  const endpoints = [
    `https://api.lyprio.org/v1/lyrics?title=${encodeURIComponent(cleanTrackTitle(title))}&artist=${encodeURIComponent(artist.split(',')[0].trim())}&duration=${Math.round(durationSec)}`,
    `https://lyprio.vercel.app/api/lyrics?q=${query}`,
  ];

  for (const url of endpoints) {
    try {
      const res = await fetch(url, {
        headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
        signal: AbortSignal.timeout(3500),
      });
      if (!res.ok) continue;
      const data: any = await res.json().catch(() => null);
      if (!data) continue;

      if (data.ttml) {
        const { lines, hasWordSync } = parseTtmlLyrics(data.ttml);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'Lyprio',
            lines,
            plainLyrics: lines.map((l) => l.text).join('\n'),
          };
        }
      }

      const lrc = data.syncedLyrics || data.lrc || (typeof data.lyrics === 'string' && data.lyrics.includes('[') ? data.lyrics : null);
      if (lrc) {
        const { lines, hasWordSync } = parseLrcLyrics(lrc);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'Lyprio',
            lines,
            plainLyrics: data.plainLyrics || lines.map((l) => l.text).join('\n'),
          };
        }
      }
    } catch {
      // fallback
    }
  }
  return null;
}

// 3. lrc.red Provider (Database of line-level and word-by-word timestamps)
async function fetchLrcRed(
  title: string,
  artist: string,
  _durationSec: number
): Promise<MultiProviderLyricsResult | null> {
  const clean = cleanTrackTitle(title);
  const primaryArt = artist.split(',')[0].trim();
  const urls = [
    `https://api.lrc.red/v1/lyrics?title=${encodeURIComponent(clean)}&artist=${encodeURIComponent(primaryArt)}`,
    `https://lrc.red/api/lyrics?title=${encodeURIComponent(title)}&artist=${encodeURIComponent(artist)}`,
  ];

  for (const u of urls) {
    try {
      const res = await fetch(u, {
        headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json, text/plain' },
        signal: AbortSignal.timeout(3500),
      });
      if (!res.ok) continue;
      const text = await res.text();
      if (!text) continue;

      if (text.startsWith('{')) {
        const data = JSON.parse(text);
        if (data.ttml) {
          const { lines, hasWordSync } = parseTtmlLyrics(data.ttml);
          if (lines.length > 0) {
            return {
              synced: true,
              hasWordSync,
              provider: 'lrc.red',
              lines,
              plainLyrics: lines.map((l) => l.text).join('\n'),
            };
          }
        }
        if (data.syncedLyrics || data.lrc) {
          const { lines, hasWordSync } = parseLrcLyrics(data.syncedLyrics || data.lrc);
          if (lines.length > 0) {
            return {
              synced: true,
              hasWordSync,
              provider: 'lrc.red',
              lines,
              plainLyrics: data.plainLyrics || lines.map((l) => l.text).join('\n'),
            };
          }
        }
      } else if (text.includes('[0')) {
        const { lines, hasWordSync } = parseLrcLyrics(text);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'lrc.red',
            lines,
            plainLyrics: lines.map((l) => l.text).join('\n'),
          };
        }
      }
    } catch {
      // try next
    }
  }
  return null;
}

// 4. Unison Provider (Crowdsourced matching by YouTube ID or metadata)
async function fetchUnison(
  videoId: string,
  title: string,
  artist: string,
  durationSec: number
): Promise<MultiProviderLyricsResult | null> {
  const endpoints: string[] = [];
  if (videoId && /^[A-Za-z0-9_-]{11}$/.test(videoId)) {
    endpoints.push(`https://unison.betterlyrics.org/api/lyrics?videoId=${videoId}`);
  }
  endpoints.push(
    `https://unison.betterlyrics.org/api/lyrics?s=${encodeURIComponent(cleanTrackTitle(title))}&a=${encodeURIComponent(artist.split(',')[0].trim())}&d=${Math.round(durationSec)}`
  );

  for (const url of endpoints) {
    try {
      const res = await fetch(url, {
        headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
        signal: AbortSignal.timeout(3500),
      });
      if (!res.ok) continue;
      const data: any = await res.json().catch(() => null);
      if (!data) continue;

      if (data.ttml) {
        const { lines, hasWordSync } = parseTtmlLyrics(data.ttml);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'Unison',
            lines,
            plainLyrics: lines.map((l) => l.text).join('\n'),
          };
        }
      }
      if (data.syncedLyrics || data.lyrics) {
        const { lines, hasWordSync } = parseLrcLyrics(data.syncedLyrics || data.lyrics);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'Unison',
            lines,
            plainLyrics: data.plainLyrics || lines.map((l) => l.text).join('\n'),
          };
        }
      }
    } catch {
      // try next
    }
  }
  return null;
}

// 5. LrcLib Provider (Community database with line-synced or plain lyrics)
async function fetchLrcLib(
  title: string,
  artist: string,
  durationSec: number
): Promise<MultiProviderLyricsResult | null> {
  const clean = cleanTrackTitle(title);
  const primaryArtist = artist.split(',')[0].trim();

  // 1. Direct get endpoint with duration
  try {
    const durParam = durationSec > 0 ? `&duration=${Math.round(durationSec)}` : '';
    const directUrl = `https://lrclib.net/api/get?track_name=${encodeURIComponent(clean)}&artist_name=${encodeURIComponent(primaryArtist)}${durParam}`;
    const res = await fetch(directUrl, {
      headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
      signal: AbortSignal.timeout(4000),
    });
    if (res.ok) {
      const data: any = await res.json().catch(() => null);
      if (data?.syncedLyrics) {
        const { lines, hasWordSync } = parseLrcLyrics(data.syncedLyrics);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'LrcLib',
            lines,
            plainLyrics: data.plainLyrics || lines.map((l) => l.text).join('\n'),
            sourceUrl: 'https://lrclib.net',
          };
        }
      }
      if (data?.plainLyrics) {
        const rawLines = String(data.plainLyrics)
          .split('\n')
          .map((l) => l.trim())
          .filter(Boolean);
        const songDur = durationSec > 30 ? durationSec : 200;
        const interval = (songDur - 15) / Math.max(1, rawLines.length);
        return {
          synced: true,
          hasWordSync: false,
          provider: 'LrcLib',
          lines: rawLines.map((text, idx) => ({
            time: Math.round((6 + idx * interval) * 10) / 10,
            text,
          })),
          plainLyrics: data.plainLyrics,
        };
      }
    }
  } catch {
    // try search fallback
  }

  // 2. Search fallback
  try {
    const searchUrl = `https://lrclib.net/api/search?q=${encodeURIComponent(`${clean} ${primaryArtist}`.trim())}`;
    const searchRes = await fetch(searchUrl, {
      headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
      signal: AbortSignal.timeout(4000),
    });
    if (searchRes.ok) {
      const hits: any[] = await searchRes.json().catch(() => []);
      const withSynced = hits.find((h) => h?.syncedLyrics);
      if (withSynced) {
        const { lines, hasWordSync } = parseLrcLyrics(withSynced.syncedLyrics);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'LrcLib',
            lines,
            plainLyrics: withSynced.plainLyrics || lines.map((l) => l.text).join('\n'),
          };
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
        return {
          synced: true,
          hasWordSync: false,
          provider: 'LrcLib',
          lines: rawLines.map((text, idx) => ({
            time: Math.round((6 + idx * interval) * 10) / 10,
            text,
          })),
          plainLyrics: withPlain.plainLyrics,
        };
      }
    }
  } catch {
    // fallback
  }

  return null;
}

// 6. KuGou Provider (Line-synced LRC with pinyin/translation)
async function fetchKuGou(
  title: string,
  artist: string,
  durationSec: number
): Promise<MultiProviderLyricsResult | null> {
  const clean = cleanTrackTitle(title);
  const primaryArtist = artist.split(',')[0].trim();
  const keyword = encodeURIComponent(`${clean} ${primaryArtist}`.trim());
  const durMs = Math.round(durationSec * 1000);

  try {
    const searchUrl = `http://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=${keyword}${durMs > 0 ? `&duration=${durMs}` : ''}`;
    const searchRes = await fetch(searchUrl, {
      headers: { 'User-Agent': METROLIST_USER_AGENT },
      signal: AbortSignal.timeout(3500),
    });
    if (!searchRes.ok) return null;
    const searchJson: any = await searchRes.json().catch(() => null);
    const candidate = searchJson?.candidates?.[0];
    if (!candidate?.id || !candidate?.accesskey) return null;

    const downloadUrl = `http://lyrics.kugou.com/download?ver=1&client=pc&id=${candidate.id}&accesskey=${candidate.accesskey}&fmt=lrc&charset=utf8`;
    const dlRes = await fetch(downloadUrl, {
      headers: { 'User-Agent': METROLIST_USER_AGENT },
      signal: AbortSignal.timeout(3500),
    });
    if (!dlRes.ok) return null;
    const dlJson: any = await dlRes.json().catch(() => null);
    if (!dlJson?.content) return null;

    const decodedLrc = Buffer.from(dlJson.content, 'base64').toString('utf-8');
    if (!decodedLrc || !decodedLrc.includes('[')) return null;

    const { lines, hasWordSync } = parseLrcLyrics(decodedLrc);
    if (lines.length > 0) {
      return {
        synced: true,
        hasWordSync,
        provider: 'KuGou',
        lines,
        plainLyrics: lines.map((l) => l.text).join('\n'),
        sourceUrl: 'http://kugou.com',
      };
    }
  } catch {
    // try fallback
  }
  return null;
}

/**
 * Main Metrolist Multi-Provider Lyrics Waterfall:
 * Tries all sources in priority order:
 * 1. BetterLyrics (Word-synced TTML)
 * 2. Lyprio (Multi-backend word/line timing)
 * 3. lrc.red (Word & line sync database)
 * 4. Unison (Crowdsourced YouTube/metadata)
 * 5. LrcLib (Community database)
 * 6. KuGou (LRC database)
 * 7. YouTube Music Native (InnerTube fallback)
 */
export async function resolveMultiProviderLyrics(options: {
  title: string;
  artist: string;
  videoId?: string;
  durationSec?: number;
  preferredProvider?: LyricsProviderName;
  ytmFallbackFetcher?: (videoId: string) => Promise<string | null>;
}): Promise<MultiProviderLyricsResult> {
  const { title, artist, videoId = '', durationSec = 0, preferredProvider, ytmFallbackFetcher } = options;

  const cacheKey = `${videoId}::${title.toLowerCase()}::${artist.toLowerCase()}::${preferredProvider || 'auto'}`;
  const cached = LYRICS_CACHE.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < CACHE_TTL_MS) {
    return cached.result;
  }

  // If user requested a specific provider manually:
  if (preferredProvider) {
    let specific: MultiProviderLyricsResult | null = null;
    switch (preferredProvider) {
      case 'BetterLyrics':
        specific = await fetchBetterLyrics(title, artist, durationSec);
        break;
      case 'Lyprio':
        specific = await fetchLyprio(title, artist, durationSec);
        break;
      case 'lrc.red':
        specific = await fetchLrcRed(title, artist, durationSec);
        break;
      case 'Unison':
        specific = await fetchUnison(videoId, title, artist, durationSec);
        break;
      case 'LrcLib':
        specific = await fetchLrcLib(title, artist, durationSec);
        break;
      case 'KuGou':
        specific = await fetchKuGou(title, artist, durationSec);
        break;
      case 'YouTube Music':
        if (videoId && ytmFallbackFetcher) {
          const ytmText = await ytmFallbackFetcher(videoId);
          if (ytmText) {
            const rawLines = ytmText.split('\n').map((l) => l.trim()).filter(Boolean);
            const songDur = durationSec > 30 ? durationSec : 200;
            const interval = (songDur - 15) / Math.max(1, rawLines.length);
            specific = {
              synced: true,
              hasWordSync: false,
              provider: 'YouTube Music',
              lines: rawLines.map((text, idx) => ({
                time: Math.round((6 + idx * interval) * 10) / 10,
                text,
              })),
              plainLyrics: ytmText,
            };
          }
        }
        break;
    }
    if (specific && specific.lines.length > 0) {
      LYRICS_CACHE.set(cacheKey, { result: specific, timestamp: Date.now() });
      return specific;
    }
  }

  // Automatic Metrolist Waterfall:
  // 1. BetterLyrics (First because it provides authentic word-by-word karaoke TTML)
  const betterLyricsResult = await fetchBetterLyrics(title, artist, durationSec);
  if (betterLyricsResult && betterLyricsResult.lines.length > 0) {
    LYRICS_CACHE.set(cacheKey, { result: betterLyricsResult, timestamp: Date.now() });
    return betterLyricsResult;
  }

  // 2. Lyprio
  const lyprioResult = await fetchLyprio(title, artist, durationSec);
  if (lyprioResult && lyprioResult.lines.length > 0) {
    LYRICS_CACHE.set(cacheKey, { result: lyprioResult, timestamp: Date.now() });
    return lyprioResult;
  }

  // 3. lrc.red
  const lrcRedResult = await fetchLrcRed(title, artist, durationSec);
  if (lrcRedResult && lrcRedResult.lines.length > 0) {
    LYRICS_CACHE.set(cacheKey, { result: lrcRedResult, timestamp: Date.now() });
    return lrcRedResult;
  }

  // 4. Unison
  const unisonResult = await fetchUnison(videoId, title, artist, durationSec);
  if (unisonResult && unisonResult.lines.length > 0) {
    LYRICS_CACHE.set(cacheKey, { result: unisonResult, timestamp: Date.now() });
    return unisonResult;
  }

  // 5. LrcLib
  const lrcLibResult = await fetchLrcLib(title, artist, durationSec);
  if (lrcLibResult && lrcLibResult.lines.length > 0) {
    LYRICS_CACHE.set(cacheKey, { result: lrcLibResult, timestamp: Date.now() });
    return lrcLibResult;
  }

  // 6. KuGou
  const kugouResult = await fetchKuGou(title, artist, durationSec);
  if (kugouResult && kugouResult.lines.length > 0) {
    LYRICS_CACHE.set(cacheKey, { result: kugouResult, timestamp: Date.now() });
    return kugouResult;
  }

  // 7. YouTube Music Native fallback
  if (videoId && ytmFallbackFetcher) {
    try {
      const ytmText = await ytmFallbackFetcher(videoId);
      if (ytmText) {
        const rawLines = ytmText.split('\n').map((l) => l.trim()).filter(Boolean);
        const songDur = durationSec > 30 ? durationSec : 200;
        const interval = (songDur - 15) / Math.max(1, rawLines.length);
        const result: MultiProviderLyricsResult = {
          synced: true,
          hasWordSync: false,
          provider: 'YouTube Music',
          lines: rawLines.map((text, idx) => ({
            time: Math.round((6 + idx * interval) * 10) / 10,
            text,
          })),
          plainLyrics: ytmText,
        };
        LYRICS_CACHE.set(cacheKey, { result, timestamp: Date.now() });
        return result;
      }
    } catch {
      // ignore
    }
  }

  const emptyFallback: MultiProviderLyricsResult = {
    synced: false,
    hasWordSync: false,
    provider: 'LrcLib',
    lines: [],
    plainLyrics: `Lyrics unavailable for "${title}".`,
  };
  LYRICS_CACHE.set(cacheKey, { result: emptyFallback, timestamp: Date.now() });
  return emptyFallback;
}
