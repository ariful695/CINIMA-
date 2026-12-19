/**
 * Multi-Provider Lyrics Engine inspired by Metrolist (https://github.com/MetrolistGroup/Metrolist)
 *
 * Waterfall:
 * 1. BetterLyrics (lyrics-api.boidu.dev + api.betterlyrics.org — Word-synced TTML)
 * 2. LyricsPlus (lyricsplus.binimum.org — Apple Music, Musixmatch & Spotify word/syllable sync)
 * 3. LrcLib (Duration-matched synced LRC, or plain lyrics fallback)
 * 4. KuGou (Line-synced LRC)
 * 5. YouTube Music Native (InnerTube plain lyrics fallback)
 */

export type LyricsProviderName =
  | 'BetterLyrics'
  | 'LyricsPlus'
  | 'Lyprio'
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

function normalizeMatchText(raw: string): string {
  return (raw || '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}\s]/gu, ' ')
    .replace(/\s+/g, ' ')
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
      if (/ttm:role=["']x-bg["']/i.test(sAttrs)) {
        prevEndIdx = sMatch.index + sMatch[0].length;
        continue;
      }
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
        isBackground:
          pAttrs.includes('role="background"') ||
          pAttrs.includes('role="x-bg"') ||
          pAttrs.includes('itunes:key="x"'),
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

    // Support multiple timestamps on one line: [00:12.30][01:02.10]Lyric text
    const tsRegex = /\[(\d{1,3}):(\d{2})(?:\.(\d{2,3}))?\]/g;
    const matches = Array.from(trimmed.matchAll(tsRegex));
    if (matches.length === 0) continue;

    const lastMatch = matches[matches.length - 1];
    const bodyStart = (lastMatch.index ?? 0) + lastMatch[0].length;
    const body = trimmed.slice(bodyStart).trim();
    if (!body) continue;

    for (const match of matches) {
      const min = parseInt(match[1], 10);
      const sec = parseInt(match[2], 10);
      const ms = match[3] ? parseFloat('0.' + match[3]) : 0;
      const lineTime = Math.round((min * 60 + sec + ms) * 1000) / 1000;

      const wordMatches = Array.from(body.matchAll(/<(\d{1,3}):(\d{2})(?:\.(\d{2,3}))?>([^<]+)/g));
      if (wordMatches.length > 0 && matches.length === 1) {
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
        const cleanText = body.replace(/<\d{1,3}:\d{2}(?:\.\d{2,3})?>/g, '').replace(/\s+/g, ' ').trim();
        if (cleanText) {
          lines.push({
            time: lineTime,
            text: cleanText,
          });
        }
      }
    }
  }

  lines.sort((a, b) => a.time - b.time);
  return { lines, hasWordSync };
}

// 1. BetterLyrics Provider (Word-synced TTML from Metrolist's live BetterLyrics backend)
async function fetchBetterLyrics(
  title: string,
  artist: string,
  durationSec: number,
  album = ''
): Promise<MultiProviderLyricsResult | null> {
  const cleanTitle = cleanTrackTitle(title);
  const primaryArtist = artist.split(/[,&]/)[0].trim() || artist.trim();
  const durParam = durationSec > 0 ? `&d=${Math.round(durationSec)}` : '';
  const albumParam = album ? `&al=${encodeURIComponent(album)}` : '';

  const endpoints = [
    `https://lyrics-api.boidu.dev/getLyrics?s=${encodeURIComponent(cleanTitle || title)}&a=${encodeURIComponent(primaryArtist)}${durParam}${albumParam}`,
    ...(cleanTitle !== title
      ? [`https://lyrics-api.boidu.dev/getLyrics?s=${encodeURIComponent(title)}&a=${encodeURIComponent(artist)}${durParam}`]
      : []),
    `https://api.betterlyrics.org/getLyrics?s=${encodeURIComponent(cleanTitle || title)}&a=${encodeURIComponent(primaryArtist)}${durParam}`,
  ];

  for (const url of endpoints) {
    try {
      const res = await fetch(url, {
        headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
        signal: AbortSignal.timeout(4000),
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
            sourceUrl: 'https://lyrics-api.boidu.dev',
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
      // try next endpoint
    }
  }
  return null;
}

// 2. LyricsPlus Provider (Metrolist Kpoe / lyricsplus.binimum.org — Apple Music, Musixmatch, Spotify)
async function fetchLyricsPlus(
  title: string,
  artist: string,
  durationSec: number,
  album = ''
): Promise<MultiProviderLyricsResult | null> {
  const cleanTitle = cleanTrackTitle(title) || title;
  const primaryArtist = artist.split(/[,&]/)[0].trim() || artist.trim();
  const durParam = durationSec > 0 ? `&duration=${Math.round(durationSec)}` : '';
  const albumParam = album ? `&album=${encodeURIComponent(album)}` : '';
  const url = `https://lyricsplus.binimum.org/v2/lyrics/get?title=${encodeURIComponent(cleanTitle)}&artist=${encodeURIComponent(primaryArtist)}${albumParam}${durParam}&source=apple,lyricsplus,musixmatch,spotify,musixmatch-word`;

  try {
    const res = await fetch(url, {
      headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) return null;
    const data: any = await res.json().catch(() => null);
    if (!data || !Array.isArray(data.lyrics) || data.lyrics.length === 0) return null;

    const lines: SyncedLyricLine[] = [];
    let hasWordSync = false;

    for (const item of data.lyrics) {
      if (!item) continue;
      const startMs = Number(item.time ?? 0);
      const durMs = Number(item.duration ?? 0);
      const lineStart = Math.round((startMs / 1000) * 1000) / 1000;
      const lineEnd = durMs > 0 ? Math.round(((startMs + durMs) / 1000) * 1000) / 1000 : undefined;
      const rawLineText = String(item.text || '').trim();

      const words: WordTiming[] = [];
      let prevTrailingSpace = false;
      if (Array.isArray(item.syllabus) && item.syllabus.length > 0) {
        for (const s of item.syllabus) {
          const rawW = String(s?.text ?? '');
          const trimmedW = rawW.trim();
          if (!trimmedW) {
            if (/\s/.test(rawW)) prevTrailingSpace = true;
            continue;
          }
          const wStartMs = Number(s.time ?? startMs);
          const wDurMs = Number(s.duration ?? 0);
          const wTime = Math.round((wStartMs / 1000) * 1000) / 1000;
          const wEnd = wDurMs > 0 ? Math.round(((wStartMs + wDurMs) / 1000) * 1000) / 1000 : undefined;
          const spaceBefore = words.length > 0 && (prevTrailingSpace || /^\s/.test(rawW));
          words.push({
            text: trimmedW,
            time: wTime,
            endTime: wEnd,
            spaceBefore,
          });
          prevTrailingSpace = /\s$/.test(rawW);
        }
      }

      if (words.length > 0) hasWordSync = true;
      const builtText =
        rawLineText ||
        words.map((w, idx) => (idx > 0 && w.spaceBefore !== false ? ` ${w.text}` : w.text)).join('').trim();
      if (!builtText) continue;

      const singer = item.element?.singer ? String(item.element.singer) : undefined;
      lines.push({
        time: lineStart,
        endTime: lineEnd,
        text: builtText,
        words: words.length > 0 ? words : undefined,
        singer,
        isBackground: Boolean(item.element?.isBackground),
      });
    }

    if (lines.length === 0) return null;
    lines.sort((a, b) => a.time - b.time);

    return {
      synced: true,
      hasWordSync,
      provider: 'LyricsPlus',
      lines,
      plainLyrics: lines.map((l) => l.text).join('\n'),
      sourceUrl: 'https://lyricsplus.binimum.org',
    };
  } catch {
    return null;
  }
}

// 3. LrcLib Provider (Duration & metadata scored community database)
function scoreLrcLibHit(hit: any, cleanTitle: string, primaryArtist: string, durationSec: number): number {
  if (!hit || hit.instrumental) return -999;
  const normHitTitle = normalizeMatchText(hit.trackName || hit.name || '');
  const normTargetTitle = normalizeMatchText(cleanTitle);
  const normHitArtist = normalizeMatchText(hit.artistName || '');
  const normTargetArtist = normalizeMatchText(primaryArtist);

  let score = 0;
  if (hit.syncedLyrics) score += 60;
  else if (hit.plainLyrics) score += 10;
  else return -999;

  if (normTargetTitle && normHitTitle === normTargetTitle) score += 45;
  else if (normTargetTitle && (normHitTitle.includes(normTargetTitle) || normTargetTitle.includes(normHitTitle))) score += 20;
  else score -= 35;

  if (normTargetArtist && (normHitArtist.includes(normTargetArtist) || normTargetArtist.includes(normHitArtist))) {
    score += 35;
  } else {
    score -= 25;
  }

  const hitDur = Number(hit.duration || 0);
  if (durationSec > 10 && hitDur > 10) {
    const diff = Math.abs(hitDur - durationSec);
    if (diff <= 3) score += 55;
    else if (diff <= 8) score += 30;
    else if (diff <= 15) score += 5;
    else if (diff <= 30) score -= 35;
    else return -500; // Wrong version / edit / mashup
  }

  return score;
}

async function fetchLrcLib(
  title: string,
  artist: string,
  durationSec: number,
  album = ''
): Promise<MultiProviderLyricsResult | null> {
  const clean = cleanTrackTitle(title) || title;
  const primaryArtist = artist.split(/[,&]/)[0].trim() || artist.trim();

  // 1. Direct get endpoint with exact track, artist, optional album, and duration
  try {
    const durParam = durationSec > 0 ? `&duration=${Math.round(durationSec)}` : '';
    const albumParam = album ? `&album_name=${encodeURIComponent(album)}` : '';
    const directUrl = `https://lrclib.net/api/get?track_name=${encodeURIComponent(clean)}&artist_name=${encodeURIComponent(primaryArtist)}${albumParam}${durParam}`;
    const res = await fetch(directUrl, {
      headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
      signal: AbortSignal.timeout(4000),
    });
    if (res.ok) {
      const data: any = await res.json().catch(() => null);
      if (data && !data.instrumental) {
        if (data.syncedLyrics) {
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
        if (data.plainLyrics) {
          return {
            synced: false,
            hasWordSync: false,
            provider: 'LrcLib',
            lines: [],
            plainLyrics: String(data.plainLyrics).trim(),
            sourceUrl: 'https://lrclib.net',
          };
        }
      }
    }
  } catch {
    // try search fallback
  }

  // 2. Scored search fallback (checks duration, instrumental flag, and title/artist match)
  try {
    const searchUrl = `https://lrclib.net/api/search?track_name=${encodeURIComponent(clean)}&artist_name=${encodeURIComponent(primaryArtist)}`;
    const fallbackQ = `https://lrclib.net/api/search?q=${encodeURIComponent(`${clean} ${primaryArtist}`.trim())}`;
    let hits: any[] = [];
    const searchRes = await fetch(searchUrl, {
      headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
      signal: AbortSignal.timeout(4000),
    }).catch(() => null);
    if (searchRes?.ok) {
      hits = await searchRes.json().catch(() => []);
    }
    if (!Array.isArray(hits) || hits.length === 0) {
      const qRes = await fetch(fallbackQ, {
        headers: { 'User-Agent': METROLIST_USER_AGENT, Accept: 'application/json' },
        signal: AbortSignal.timeout(4000),
      }).catch(() => null);
      if (qRes?.ok) {
        hits = await qRes.json().catch(() => []);
      }
    }

    if (Array.isArray(hits) && hits.length > 0) {
      const rankedSynced = hits
        .filter((h) => h?.syncedLyrics && !h?.instrumental)
        .map((h) => ({ h, score: scoreLrcLibHit(h, clean, primaryArtist, durationSec) }))
        .filter((entry) => entry.score > 0)
        .sort((a, b) => b.score - a.score);

      for (const entry of rankedSynced) {
        const { lines, hasWordSync } = parseLrcLyrics(entry.h.syncedLyrics);
        if (lines.length > 0) {
          return {
            synced: true,
            hasWordSync,
            provider: 'LrcLib',
            lines,
            plainLyrics: entry.h.plainLyrics || lines.map((l) => l.text).join('\n'),
            sourceUrl: 'https://lrclib.net',
          };
        }
      }

      const rankedPlain = hits
        .filter((h) => h?.plainLyrics && !h?.instrumental)
        .map((h) => ({ h, score: scoreLrcLibHit(h, clean, primaryArtist, durationSec) }))
        .filter((entry) => entry.score > -100)
        .sort((a, b) => b.score - a.score);

      if (rankedPlain.length > 0) {
        return {
          synced: false,
          hasWordSync: false,
          provider: 'LrcLib',
          lines: [],
          plainLyrics: String(rankedPlain[0].h.plainLyrics).trim(),
          sourceUrl: 'https://lrclib.net',
        };
      }
    }
  } catch {
    // fallback
  }

  return null;
}

// 4. KuGou Provider (Line-synced LRC)
async function fetchKuGou(
  title: string,
  artist: string,
  durationSec: number
): Promise<MultiProviderLyricsResult | null> {
  const clean = cleanTrackTitle(title) || title;
  const primaryArtist = artist.split(/[,&]/)[0].trim() || artist.trim();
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
 * 1. BetterLyrics + LyricsPlus (raced in parallel — real word-by-word & syllable sync!)
 * 2. LrcLib (duration-scored line-synced LRC)
 * 3. KuGou (line-synced LRC)
 * 4. Plain lyrics fallback (LrcLib plain or YouTube Music InnerTube plain, never fake timestamps)
 */
export async function resolveMultiProviderLyrics(options: {
  title: string;
  artist: string;
  album?: string;
  videoId?: string;
  durationSec?: number;
  preferredProvider?: LyricsProviderName;
  ytmFallbackFetcher?: (videoId: string) => Promise<string | null>;
}): Promise<MultiProviderLyricsResult> {
  const { title, artist, album = '', videoId = '', durationSec = 0, preferredProvider, ytmFallbackFetcher } = options;

  const cacheKey = `${videoId}::${title.toLowerCase()}::${artist.toLowerCase()}::${album.toLowerCase()}::${preferredProvider || 'auto'}`;
  const cached = LYRICS_CACHE.get(cacheKey);
  if (cached && Date.now() - cached.timestamp < CACHE_TTL_MS) {
    return cached.result;
  }

  if (preferredProvider) {
    let specific: MultiProviderLyricsResult | null = null;
    switch (preferredProvider) {
      case 'BetterLyrics':
        specific = await fetchBetterLyrics(title, artist, durationSec, album);
        break;
      case 'LyricsPlus':
      case 'Lyprio':
      case 'lrc.red':
      case 'Unison':
        specific = await fetchLyricsPlus(title, artist, durationSec, album);
        break;
      case 'LrcLib':
        specific = await fetchLrcLib(title, artist, durationSec, album);
        break;
      case 'KuGou':
        specific = await fetchKuGou(title, artist, durationSec);
        break;
      case 'YouTube Music':
        if (videoId && ytmFallbackFetcher) {
          const ytmText = await ytmFallbackFetcher(videoId);
          if (ytmText) {
            specific = {
              synced: false,
              hasWordSync: false,
              provider: 'YouTube Music',
              lines: [],
              plainLyrics: ytmText,
            };
          }
        }
        break;
    }
    if (specific && (specific.lines.length > 0 || specific.plainLyrics.trim().length > 0)) {
      LYRICS_CACHE.set(cacheKey, { result: specific, timestamp: Date.now() });
      return specific;
    }
  }

  // 1. Race BetterLyrics & LyricsPlus in parallel for sub-second word/syllable sync!
  const [betterSettled, plusSettled] = await Promise.allSettled([
    fetchBetterLyrics(title, artist, durationSec, album),
    fetchLyricsPlus(title, artist, durationSec, album),
  ]);
  const betterResult = betterSettled.status === 'fulfilled' ? betterSettled.value : null;
  const plusResult = plusSettled.status === 'fulfilled' ? plusSettled.value : null;

  const chosenWordSync =
    (betterResult && betterResult.lines.length > 0 && betterResult.hasWordSync ? betterResult : null) ||
    (plusResult && plusResult.lines.length > 0 && plusResult.hasWordSync ? plusResult : null) ||
    (betterResult && betterResult.lines.length > 0 ? betterResult : null) ||
    (plusResult && plusResult.lines.length > 0 ? plusResult : null);

  if (chosenWordSync) {
    LYRICS_CACHE.set(cacheKey, { result: chosenWordSync, timestamp: Date.now() });
    return chosenWordSync;
  }

  // 2. Duration-scored LrcLib (return immediately only if genuinely synced)
  const lrcLibResult = await fetchLrcLib(title, artist, durationSec, album);
  if (lrcLibResult && lrcLibResult.synced && lrcLibResult.lines.length > 0) {
    LYRICS_CACHE.set(cacheKey, { result: lrcLibResult, timestamp: Date.now() });
    return lrcLibResult;
  }

  // 3. KuGou synced LRC
  const kugouResult = await fetchKuGou(title, artist, durationSec);
  if (kugouResult && kugouResult.lines.length > 0) {
    LYRICS_CACHE.set(cacheKey, { result: kugouResult, timestamp: Date.now() });
    return kugouResult;
  }

  // 4. Plain lyrics fallback (preserve LrcLib plain lyrics if present, else YouTube Music native)
  if (lrcLibResult && lrcLibResult.plainLyrics.trim()) {
    LYRICS_CACHE.set(cacheKey, { result: lrcLibResult, timestamp: Date.now() });
    return lrcLibResult;
  }

  if (videoId && ytmFallbackFetcher) {
    try {
      const ytmText = await ytmFallbackFetcher(videoId);
      if (ytmText) {
        const result: MultiProviderLyricsResult = {
          synced: false,
          hasWordSync: false,
          provider: 'YouTube Music',
          lines: [],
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
