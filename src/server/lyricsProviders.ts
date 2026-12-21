/**
 * Multi-Provider Word/Syllable-Synced Lyrics Engine
 * Independent implementation of a concurrent multi-provider lyrics aggregator:
 *  - Paxsenix (Apple Music syllable-level JSON via scored iTunes trackId lookup)
 *  - BetterLyrics (TTML XML word/syllable sync)
 *  - Unison (unison.boidu.dev TTML XML word/syllable sync)
 *  - LyricsPlus (KpoeTools JSON across rotating mirrors)
 *  - SimpMusic (YouTube videoId adapter)
 *  - LrcLib (duration-scored synced LRC / plain fallback)
 *  - KuGou (Base64-decoded synced LRC)
 *  - YouTube Music (native InnerTube plain fallback)
 *
 * Ranks results strictly by granularity (syllable > word > line > plain),
 * preserves exact `hasTrailingSpace` tokens for CJK/multi-syllable spacing,
 * and persists provider identifier + granularity in cache entries.
 */

export type LyricsGranularity = 'syllable' | 'word' | 'line' | 'plain';

export type LyricsProviderName =
  | 'Paxsenix'
  | 'BetterLyrics'
  | 'LyricsPlus'
  | 'Unison'
  | 'SimpMusic'
  | 'LrcLib'
  | 'KuGou'
  | 'YouTube Music';

export interface WordTiming {
  text: string;
  time: number; // seconds
  endTime?: number;
  spaceBefore?: boolean;
  hasTrailingSpace: boolean;
}

export interface SyncedLyricLine {
  time: number; // seconds
  endTime?: number;
  text: string;
  words?: WordTiming[];
  singer?: string;
  isBackground?: boolean;
  transliteration?: string;
}

export interface MultiProviderLyricsResult {
  synced: boolean;
  hasWordSync: boolean;
  granularity: LyricsGranularity;
  provider: LyricsProviderName;
  language?: string;
  lines: SyncedLyricLine[];
  plainLyrics: string;
  sourceUrl?: string;
}

const LYRICS_CACHE = new Map<string, { result: MultiProviderLyricsResult; timestamp: number }>();
const CACHE_TTL_MS = 1000 * 60 * 30; // 30 minutes
const CACHE_MAX_ENTRIES = 500;

const CLIENT_UA = 'AVOPLAY/2.0 (Linux; Android 14; Mobile)';

const LYRICSPLUS_MIRRORS = [
  'https://lyricsplus.binimum.org',
  'https://lyricsplus.atomix.one',
  'https://lyricsplus-seven.vercel.app',
  'https://lyricsplus.prjktla.workers.dev',
  'https://lyrics-plus-backend.vercel.app',
];

function setCache(key: string, result: MultiProviderLyricsResult): void {
  if (LYRICS_CACHE.size >= CACHE_MAX_ENTRIES) {
    const oldestKey = LYRICS_CACHE.keys().next().value;
    if (oldestKey) LYRICS_CACHE.delete(oldestKey);
  }
  LYRICS_CACHE.set(key, { result, timestamp: Date.now() });
}

export function cleanTrackTitle(title: string): string {
  return (title || '')
    .replace(
      /\s*\([^)]*(?:feat|ft|official|lyric|video|audio|remix|version|live|remaster|from|soundtrack|explicit|clean|slowed|reverb)[^)]*\)/gi,
      ''
    )
    .replace(
      /\s*\[[^\]]*(?:feat|ft|official|lyric|video|audio|remix|version|live|remaster|explicit|clean|slowed|reverb)[^\]]*\]/gi,
      ''
    )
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
  if (typeof val === 'number') return Number.isFinite(val) ? val : 0;
  const str = String(val).trim();
  if (str.includes(':')) {
    const parts = str.split(':').map((s) => parseFloat(s) || 0);
    if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
    if (parts.length === 2) return parts[0] * 60 + parts[1];
  }
  const n = parseFloat(str);
  return Number.isFinite(n) ? n : 0;
}

function buildLineFromWords(words: WordTiming[]): string {
  return words
    .map((w, idx) => w.text + (idx < words.length - 1 && w.hasTrailingSpace ? ' ' : ''))
    .join('')
    .replace(/\s+/g, ' ')
    .trim();
}

function finalizeTrailingSpaces(words: WordTiming[]): WordTiming[] {
  for (let i = 0; i < words.length; i++) {
    if (i === words.length - 1) {
      words[i].hasTrailingSpace = false;
    } else if (words[i].hasTrailingSpace === undefined) {
      words[i].hasTrailingSpace = Boolean(words[i + 1].spaceBefore);
    }
    if (i > 0) {
      words[i].spaceBefore = words[i - 1].hasTrailingSpace;
    } else {
      words[i].spaceBefore = false;
    }
  }
  return words;
}

function detectSyllableGranularity(lines: SyncedLyricLine[], declaredType?: string): LyricsGranularity {
  const typeLow = (declaredType || '').toLowerCase();
  const withWords = lines.filter((l) => l.words && l.words.length > 0);
  if (withWords.length === 0) return lines.length > 0 ? 'line' : 'plain';
  if (typeLow.includes('syllable')) return 'syllable';

  // Detect joined sub-word tokens (hasTrailingSpace === false on mid-line tokens without CJK)
  let nonCjkJoinedCount = 0;
  let totalTokens = 0;
  for (const l of withWords) {
    const ws = l.words || [];
    for (let i = 0; i < ws.length - 1; i++) {
      totalTokens++;
      if (!ws[i].hasTrailingSpace && /[a-zA-Z]/.test(ws[i].text) && /[a-zA-Z]/.test(ws[i + 1].text)) {
        nonCjkJoinedCount++;
      }
    }
  }
  if (nonCjkJoinedCount >= 2 || (totalTokens > 0 && nonCjkJoinedCount / totalTokens >= 0.08)) {
    return 'syllable';
  }
  return 'word';
}

function decodeXmlEntities(raw: string): string {
  return raw
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'");
}

/**
 * Parses Apple-style TTML (XML) word/syllable-synced lyrics:
 * preserves exact `hasTrailingSpace` between tokens (CJK-safe).
 */
export function parseTtmlLyrics(ttml: string): {
  lines: SyncedLyricLine[];
  hasWordSync: boolean;
  granularity: LyricsGranularity;
  language?: string;
} {
  const lines: SyncedLyricLine[] = [];
  let hasWordSync = false;

  const langMatch = ttml.match(/xml:lang=["']([^"']+)["']/i);
  const timingMatch = ttml.match(/itunes:timing=["']([^"']+)["']/i);
  const language = langMatch ? langMatch[1] : undefined;
  const declaredTiming = timingMatch ? timingMatch[1] : undefined;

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
    const rawTokens: Array<{ text: string; time: number; endTime?: number; spaceBefore: boolean; rawTrailing: boolean }> = [];
    let sMatch: RegExpExecArray | null;
    let prevEndIdx = 0;

    while ((sMatch = spanRegex.exec(pBody)) !== null) {
      const sAttrs = sMatch[1];
      if (/ttm:role=["']x-bg["']/i.test(sAttrs)) {
        prevEndIdx = sMatch.index + sMatch[0].length;
        continue;
      }
      const rawInner = decodeXmlEntities(sMatch[2].replace(/<[^>]+>/g, ''));
      const sText = rawInner.trim();
      const sBegin = sAttrs.match(/begin=["']([^"']+)["']/i);
      const sEnd = sAttrs.match(/end=["']([^"']+)["']/i);
      const between = pBody.slice(prevEndIdx, sMatch.index).replace(/<[^>]+>/g, '');
      const hasSpaceBefore =
        rawTokens.length > 0 &&
        (/\s/.test(between) || /^\s/.test(rawInner) || rawTokens[rawTokens.length - 1].rawTrailing);
      prevEndIdx = sMatch.index + sMatch[0].length;
      if (sText) {
        const startT = parseSeconds(sBegin ? sBegin[1] : lineStart);
        const endT = sEnd ? parseSeconds(sEnd[1]) : undefined;
        rawTokens.push({
          text: sText,
          time: startT,
          endTime: endT && endT > startT ? endT : undefined,
          spaceBefore: hasSpaceBefore,
          rawTrailing: /\s$/.test(rawInner),
        });
      }
    }

    const words: WordTiming[] = rawTokens.map((tok, idx) => ({
      text: tok.text,
      time: tok.time,
      endTime: tok.endTime,
      spaceBefore: idx === 0 ? false : tok.spaceBefore,
      hasTrailingSpace: idx < rawTokens.length - 1 ? rawTokens[idx + 1].spaceBefore : false,
    }));

    const cleanText =
      words.length > 0
        ? buildLineFromWords(words)
        : decodeXmlEntities(pBody.replace(/<[^>]+>/g, '')).replace(/\s+/g, ' ').trim();

    if (cleanText) {
      if (words.length > 0) hasWordSync = true;
      lines.push({
        time: lineStart,
        endTime: lineEnd > lineStart ? lineEnd : undefined,
        text: cleanText,
        words: words.length > 0 ? words : undefined,
        singer,
        isBackground:
          pAttrs.includes('role="background"') ||
          pAttrs.includes('role="x-bg"') ||
          pAttrs.includes('itunes:key="x"'),
      });
    }
  }

  lines.sort((a, b) => a.time - b.time);
  const granularity = detectSyllableGranularity(lines, declaredTiming);
  return { lines, hasWordSync, granularity, language };
}

/**
 * Parses Enhanced LRC (including Paxsenix `[00:55.456]v1: <00:55.456>word<00:55.796>...`)
 * and standard `[mm:ss.xx]` LRC with exact `hasTrailingSpace` computation for CJK safety.
 */
export function parseLrcLyrics(lrcText: string): {
  lines: SyncedLyricLine[];
  hasWordSync: boolean;
  granularity: LyricsGranularity;
} {
  const lines: SyncedLyricLine[] = [];
  let hasWordSync = false;

  for (const rawLine of lrcText.split(/\r?\n/)) {
    const trimmed = rawLine.trim();
    if (!trimmed) continue;

    // Support multiple timestamps on one line: [00:12.30][01:02.10]Lyric text
    const tsRegex = /\[(\d{1,3}):(\d{2})(?:\.(\d{2,3}))?\]/g;
    const matches = Array.from(trimmed.matchAll(tsRegex));
    if (matches.length === 0) continue;

    const lastMatch = matches[matches.length - 1];
    const bodyStart = (lastMatch.index ?? 0) + lastMatch[0].length;
    let body = trimmed.slice(bodyStart).trim();
    if (!body) continue;

    // Detect & strip leading voice marker like `v1:` / `v2:` (Paxsenix ELRC)
    let singer: string | undefined;
    const voiceMatch = body.match(/^(v\d+|bg):\s*/i);
    if (voiceMatch) {
      singer = voiceMatch[1].toLowerCase();
      body = body.slice(voiceMatch[0].length);
    }
    const isBackground = singer === 'bg';

    for (const match of matches) {
      const min = parseInt(match[1], 10);
      const sec = parseInt(match[2], 10);
      const ms = match[3] ? parseFloat('0.' + match[3]) : 0;
      const lineTime = Math.round((min * 60 + sec + ms) * 1000) / 1000;

      const wordMatches = Array.from(body.matchAll(/<(\d{1,3}):(\d{2})(?:\.(\d{2,3}))?>([^<]*)/g));
      if (wordMatches.length > 0 && matches.length === 1) {
        hasWordSync = true;
        const words: WordTiming[] = [];
        let prevTrailingSpace = false;

        for (let i = 0; i < wordMatches.length; i++) {
          const m = wordMatches[i];
          const wMin = parseInt(m[1], 10);
          const wSec = parseInt(m[2], 10);
          const wMs = m[3] ? parseFloat('0.' + m[3]) : 0;
          const wTime = Math.round((wMin * 60 + wSec + wMs) * 1000) / 1000;
          const rawText = m[4];
          const trimmedWord = rawText.trim();

          if (!trimmedWord) {
            if (/\s/.test(rawText) && words.length > 0) {
              words[words.length - 1].hasTrailingSpace = true;
            }
            if (/\s/.test(rawText)) prevTrailingSpace = true;
            continue;
          }

          const spaceBefore = words.length > 0 && (prevTrailingSpace || /^\s/.test(rawText));
          if (words.length > 0 && spaceBefore) {
            words[words.length - 1].hasTrailingSpace = true;
          }
          const trailingSpace = /\s$/.test(rawText);
          words.push({
            text: trimmedWord,
            time: wTime,
            spaceBefore,
            hasTrailingSpace: trailingSpace,
          });
          prevTrailingSpace = trailingSpace;
        }

        // Fill word endTime from next word's start timestamp
        for (let i = 0; i < words.length - 1; i++) {
          if (words[i + 1].time > words[i].time) {
            words[i].endTime = words[i + 1].time;
          }
        }
        finalizeTrailingSpaces(words);

        const cleanText =
          words.length > 0
            ? buildLineFromWords(words)
            : body.replace(/<\d{1,3}:\d{2}(?:\.\d{2,3})?>/g, '').replace(/\s+/g, ' ').trim();
        if (cleanText) {
          lines.push({
            time: lineTime,
            text: cleanText,
            words: words.length > 0 ? words : undefined,
            singer,
            isBackground,
          });
        }
      } else {
        const cleanText = body.replace(/<\d{1,3}:\d{2}(?:\.\d{2,3})?>/g, '').replace(/\s+/g, ' ').trim();
        if (cleanText) {
          lines.push({
            time: lineTime,
            text: cleanText,
            singer,
            isBackground,
          });
        }
      }
    }
  }

  lines.sort((a, b) => a.time - b.time);
  const granularity = detectSyllableGranularity(lines);
  return { lines, hasWordSync, granularity };
}

/**
 * 1. Paxsenix Provider (Apple Music syllable-level sync via scored iTunes trackId lookup)
 */
async function lookupAppleTrackId(title: string, artist: string, durationSec: number): Promise<number | null> {
  const clean = cleanTrackTitle(title) || title;
  const primaryArtist = artist.split(/[,&]/)[0].trim() || artist.trim();
  const term = `${clean} ${primaryArtist}`.trim();
  if (!term) return null;

  try {
    const res = await fetch(
      `https://itunes.apple.com/search?term=${encodeURIComponent(term)}&entity=song&limit=6`,
      {
        headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(3500),
      }
    );
    if (!res.ok) return null;
    const data: any = await res.json().catch(() => null);
    const results: any[] = Array.isArray(data?.results) ? data.results : [];
    if (results.length === 0) return null;

    const normTitle = normalizeMatchText(clean);
    const normArtist = normalizeMatchText(primaryArtist);
    let bestId: number | null = null;
    let bestScore = -999;

    for (const r of results) {
      if (!r?.trackId) continue;
      let score = 0;
      const rt = normalizeMatchText(r.trackName || '');
      const ra = normalizeMatchText(r.artistName || '');
      if (normTitle && rt === normTitle) score += 50;
      else if (normTitle && (rt.includes(normTitle) || normTitle.includes(rt))) score += 22;
      else score -= 30;

      if (normArtist && (ra.includes(normArtist) || normArtist.includes(ra))) score += 35;
      else score -= 20;

      if (durationSec > 10 && r.trackTimeMillis) {
        const diff = Math.abs(r.trackTimeMillis / 1000 - durationSec);
        if (diff <= 3) score += 45;
        else if (diff <= 8) score += 22;
        else if (diff > 20) score -= 50;
      }

      if (score > bestScore) {
        bestScore = score;
        bestId = Number(r.trackId);
      }
    }
    return bestScore >= 25 ? bestId : null;
  } catch {
    return null;
  }
}

async function fetchPaxsenix(
  title: string,
  artist: string,
  durationSec: number
): Promise<MultiProviderLyricsResult | null> {
  const trackId = await lookupAppleTrackId(title, artist, durationSec);
  if (!trackId) return null;

  try {
    const url = `https://lyrics.paxsenix.org/apple-music/lyrics?id=${encodeURIComponent(String(trackId))}`;
    const res = await fetch(url, {
      headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
      signal: AbortSignal.timeout(4500),
    });
    if (!res.ok) return null;
    const data: any = await res.json().catch(() => null);
    if (!data) return null;

    // Prefer structured syllable JSON `content[]`
    if (Array.isArray(data.content) && data.content.length > 0) {
      const lines: SyncedLyricLine[] = [];
      let hasWordSync = false;

      for (const item of data.content) {
        if (!item) continue;
        const startMs = Number(item.timestamp ?? 0);
        const endMs = Number(item.endtime ?? (startMs + Number(item.duration ?? 0)));
        const lineStart = Math.round((startMs / 1000) * 1000) / 1000;
        const lineEnd = endMs > startMs ? Math.round((endMs / 1000) * 1000) / 1000 : undefined;
        const rawParts: any[] = Array.isArray(item.text) ? item.text : [];

        const words: WordTiming[] = [];
        for (let i = 0; i < rawParts.length; i++) {
          const p = rawParts[i];
          const wText = String(p?.text ?? '').trim();
          if (!wText) continue;
          const wStartMs = Number(p.timestamp ?? startMs);
          const wEndMs = Number(p.endtime ?? (wStartMs + Number(p.duration ?? 0)));
          // Paxsenix `part: true` indicates syllable attaches directly to next token without space
          const isPart = Boolean(p.part);
          words.push({
            text: wText,
            time: Math.round((wStartMs / 1000) * 1000) / 1000,
            endTime: wEndMs > wStartMs ? Math.round((wEndMs / 1000) * 1000) / 1000 : undefined,
            hasTrailingSpace: !isPart && i < rawParts.length - 1,
          });
        }
        finalizeTrailingSpaces(words);

        if (words.length > 0) hasWordSync = true;
        const lineText =
          words.length > 0
            ? buildLineFromWords(words)
            : typeof item.text === 'string'
              ? item.text.trim()
              : '';
        if (!lineText) continue;

        lines.push({
          time: lineStart,
          endTime: lineEnd,
          text: lineText,
          words: words.length > 0 ? words : undefined,
          singer: item.agent ? String(item.agent) : undefined,
          isBackground: Boolean(item.background),
        });
      }

      if (lines.length > 0) {
        lines.sort((a, b) => a.time - b.time);
        return {
          synced: true,
          hasWordSync,
          granularity: detectSyllableGranularity(lines, data.type),
          provider: 'Paxsenix',
          language: data.metadata?.language || undefined,
          lines,
          plainLyrics: data.plain || lines.map((l) => l.text).join('\n'),
          sourceUrl: 'https://lyrics.paxsenix.org',
        };
      }
    }

    // Fallback to TTML XML payload if present
    if (typeof data.ttmlContent === 'string' && data.ttmlContent.includes('<p')) {
      const parsed = parseTtmlLyrics(data.ttmlContent);
      if (parsed.lines.length > 0) {
        return {
          synced: true,
          hasWordSync: parsed.hasWordSync,
          granularity: parsed.granularity,
          provider: 'Paxsenix',
          language: parsed.language,
          lines: parsed.lines,
          plainLyrics: data.plain || parsed.lines.map((l) => l.text).join('\n'),
          sourceUrl: 'https://lyrics.paxsenix.org',
        };
      }
    }

    // Fallback to ELRC payload
    if (typeof data.elrc === 'string' && data.elrc.includes('[')) {
      const parsed = parseLrcLyrics(data.elrc);
      if (parsed.lines.length > 0) {
        return {
          synced: true,
          hasWordSync: parsed.hasWordSync,
          granularity: parsed.granularity,
          provider: 'Paxsenix',
          lines: parsed.lines,
          plainLyrics: data.plain || parsed.lines.map((l) => l.text).join('\n'),
          sourceUrl: 'https://lyrics.paxsenix.org',
        };
      }
    }
  } catch {
    // ignore
  }
  return null;
}

// 2. BetterLyrics Provider (Word/Syllable TTML)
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
  ];

  for (const url of endpoints) {
    try {
      const res = await fetch(url, {
        headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(4000),
      });
      if (!res.ok) continue;
      const data: any = await res.json().catch(() => null);
      if (!data) continue;

      if (typeof data.ttml === 'string' && data.ttml.includes('<p')) {
        const parsed = parseTtmlLyrics(data.ttml);
        if (parsed.lines.length > 0) {
          return {
            synced: true,
            hasWordSync: parsed.hasWordSync,
            granularity: parsed.granularity,
            provider: 'BetterLyrics',
            language: parsed.language,
            lines: parsed.lines,
            plainLyrics: parsed.lines.map((l) => l.text).join('\n'),
            sourceUrl: 'https://lyrics-api.boidu.dev',
          };
        }
      }

      if (typeof data.lyrics === 'string' && data.lyrics.includes('[')) {
        const parsed = parseLrcLyrics(data.lyrics);
        if (parsed.lines.length > 0) {
          return {
            synced: true,
            hasWordSync: parsed.hasWordSync,
            granularity: parsed.granularity,
            provider: 'BetterLyrics',
            lines: parsed.lines,
            plainLyrics: parsed.lines.map((l) => l.text).join('\n'),
            sourceUrl: 'https://lyrics-api.boidu.dev',
          };
        }
      }
    } catch {
      // try next endpoint
    }
  }
  return null;
}

// 3. Unison Provider (unison.boidu.dev — TTML XML returned under `{ lyrics }`)
async function fetchUnison(
  title: string,
  artist: string,
  durationSec: number,
  album = ''
): Promise<MultiProviderLyricsResult | null> {
  const cleanTitle = cleanTrackTitle(title) || title;
  const primaryArtist = artist.split(/[,&]/)[0].trim() || artist.trim();
  const durParam = durationSec > 0 ? `&d=${Math.round(durationSec)}` : '';
  const albumParam = album ? `&al=${encodeURIComponent(album)}` : '';
  const url = `https://unison.boidu.dev/getLyrics?s=${encodeURIComponent(cleanTitle)}&a=${encodeURIComponent(primaryArtist)}${durParam}${albumParam}`;

  try {
    const res = await fetch(url, {
      headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
      signal: AbortSignal.timeout(4000),
    });
    if (!res.ok) return null;
    const data: any = await res.json().catch(() => null);
    const body = typeof data?.ttml === 'string' ? data.ttml : typeof data?.lyrics === 'string' ? data.lyrics : '';
    if (!body) return null;

    if (body.includes('<p')) {
      const parsed = parseTtmlLyrics(body);
      if (parsed.lines.length > 0) {
        return {
          synced: true,
          hasWordSync: parsed.hasWordSync,
          granularity: parsed.granularity,
          provider: 'Unison',
          language: parsed.language,
          lines: parsed.lines,
          plainLyrics: parsed.lines.map((l) => l.text).join('\n'),
          sourceUrl: 'https://unison.boidu.dev',
        };
      }
    } else if (body.includes('[')) {
      const parsed = parseLrcLyrics(body);
      if (parsed.lines.length > 0) {
        return {
          synced: true,
          hasWordSync: parsed.hasWordSync,
          granularity: parsed.granularity,
          provider: 'Unison',
          lines: parsed.lines,
          plainLyrics: parsed.lines.map((l) => l.text).join('\n'),
          sourceUrl: 'https://unison.boidu.dev',
        };
      }
    }
  } catch {
    // ignore
  }
  return null;
}

// 4. LyricsPlus Provider (KpoeTools JSON across rotating mirrors)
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
  const query = `/v2/lyrics/get?title=${encodeURIComponent(cleanTitle)}&artist=${encodeURIComponent(primaryArtist)}${albumParam}${durParam}&source=apple,lyricsplus,musixmatch,spotify,musixmatch-word`;

  for (const mirror of LYRICSPLUS_MIRRORS) {
    try {
      const res = await fetch(`${mirror}${query}`, {
        headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(4000),
      });
      if (!res.ok) continue;
      const data: any = await res.json().catch(() => null);
      if (!data || !Array.isArray(data.lyrics) || data.lyrics.length === 0) continue;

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
              if (/\s/.test(rawW) && words.length > 0) {
                words[words.length - 1].hasTrailingSpace = true;
              }
              if (/\s/.test(rawW)) prevTrailingSpace = true;
              continue;
            }
            const wStartMs = Number(s.time ?? startMs);
            const wDurMs = Number(s.duration ?? 0);
            const wTime = Math.round((wStartMs / 1000) * 1000) / 1000;
            const wEnd = wDurMs > 0 ? Math.round(((wStartMs + wDurMs) / 1000) * 1000) / 1000 : undefined;
            const spaceBefore = words.length > 0 && (prevTrailingSpace || /^\s/.test(rawW));
            if (words.length > 0 && spaceBefore) {
              words[words.length - 1].hasTrailingSpace = true;
            }
            const trailingSpace = /\s$/.test(rawW);
            words.push({
              text: trimmedW,
              time: wTime,
              endTime: wEnd,
              spaceBefore,
              hasTrailingSpace: trailingSpace,
            });
            prevTrailingSpace = trailingSpace;
          }
          finalizeTrailingSpaces(words);
        }

        if (words.length > 0) hasWordSync = true;
        const builtText = rawLineText || buildLineFromWords(words);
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

      if (lines.length === 0) continue;
      lines.sort((a, b) => a.time - b.time);

      return {
        synced: true,
        hasWordSync,
        granularity: detectSyllableGranularity(lines, data.type),
        provider: 'LyricsPlus',
        language: data.metadata?.language || undefined,
        lines,
        plainLyrics: lines.map((l) => l.text).join('\n'),
        sourceUrl: mirror,
      };
    } catch {
      // rotate to next mirror
    }
  }
  return null;
}

// 5. SimpMusic Adapter (YouTube videoId lookup; gracefully returns null when gated)
async function fetchSimpMusic(videoId: string): Promise<MultiProviderLyricsResult | null> {
  if (!videoId || !/^[a-zA-Z0-9_-]{8,15}$/.test(videoId)) return null;
  try {
    const res = await fetch(`https://api-lyrics.simpmusic.org/v1/${encodeURIComponent(videoId)}`, {
      headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
      signal: AbortSignal.timeout(2500),
    });
    if (!res.ok) return null;
    const json: any = await res.json().catch(() => null);
    const items = Array.isArray(json?.data) ? json.data : [];
    const hit = items[0];
    if (!hit) return null;

    const syncedText = typeof hit.syncedLyrics === 'string' ? hit.syncedLyrics : '';
    if (syncedText.includes('[')) {
      const parsed = parseLrcLyrics(syncedText);
      if (parsed.lines.length > 0) {
        return {
          synced: true,
          hasWordSync: parsed.hasWordSync,
          granularity: parsed.granularity,
          provider: 'SimpMusic',
          lines: parsed.lines,
          plainLyrics: hit.plainLyrics || parsed.lines.map((l) => l.text).join('\n'),
          sourceUrl: 'https://api-lyrics.simpmusic.org',
        };
      }
    }
    if (typeof hit.plainLyrics === 'string' && hit.plainLyrics.trim()) {
      return {
        synced: false,
        hasWordSync: false,
        granularity: 'plain',
        provider: 'SimpMusic',
        lines: [],
        plainLyrics: hit.plainLyrics.trim(),
        sourceUrl: 'https://api-lyrics.simpmusic.org',
      };
    }
  } catch {
    // ignore
  }
  return null;
}

// 6. LrcLib Provider (Duration & metadata scored community database)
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
    else return -500;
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

  try {
    const durParam = durationSec > 0 ? `&duration=${Math.round(durationSec)}` : '';
    const albumParam = album ? `&album_name=${encodeURIComponent(album)}` : '';
    const directUrl = `https://lrclib.net/api/get?track_name=${encodeURIComponent(clean)}&artist_name=${encodeURIComponent(primaryArtist)}${albumParam}${durParam}`;
    const res = await fetch(directUrl, {
      headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
      signal: AbortSignal.timeout(4000),
    });
    if (res.ok) {
      const data: any = await res.json().catch(() => null);
      if (data && !data.instrumental) {
        if (data.syncedLyrics) {
          const parsed = parseLrcLyrics(data.syncedLyrics);
          if (parsed.lines.length > 0) {
            return {
              synced: true,
              hasWordSync: parsed.hasWordSync,
              granularity: parsed.granularity,
              provider: 'LrcLib',
              lines: parsed.lines,
              plainLyrics: data.plainLyrics || parsed.lines.map((l) => l.text).join('\n'),
              sourceUrl: 'https://lrclib.net',
            };
          }
        }
        if (data.plainLyrics) {
          return {
            synced: false,
            hasWordSync: false,
            granularity: 'plain',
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

  try {
    const searchUrl = `https://lrclib.net/api/search?track_name=${encodeURIComponent(clean)}&artist_name=${encodeURIComponent(primaryArtist)}`;
    const fallbackQ = `https://lrclib.net/api/search?q=${encodeURIComponent(`${clean} ${primaryArtist}`.trim())}`;
    let hits: any[] = [];
    const searchRes = await fetch(searchUrl, {
      headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
      signal: AbortSignal.timeout(4000),
    }).catch(() => null);
    if (searchRes?.ok) hits = await searchRes.json().catch(() => []);
    if (!Array.isArray(hits) || hits.length === 0) {
      const qRes = await fetch(fallbackQ, {
        headers: { 'User-Agent': CLIENT_UA, Accept: 'application/json' },
        signal: AbortSignal.timeout(4000),
      }).catch(() => null);
      if (qRes?.ok) hits = await qRes.json().catch(() => []);
    }

    if (Array.isArray(hits) && hits.length > 0) {
      const rankedSynced = hits
        .filter((h) => h?.syncedLyrics && !h?.instrumental)
        .map((h) => ({ h, score: scoreLrcLibHit(h, clean, primaryArtist, durationSec) }))
        .filter((entry) => entry.score > 0)
        .sort((a, b) => b.score - a.score);

      for (const entry of rankedSynced) {
        const parsed = parseLrcLyrics(entry.h.syncedLyrics);
        if (parsed.lines.length > 0) {
          return {
            synced: true,
            hasWordSync: parsed.hasWordSync,
            granularity: parsed.granularity,
            provider: 'LrcLib',
            lines: parsed.lines,
            plainLyrics: entry.h.plainLyrics || parsed.lines.map((l) => l.text).join('\n'),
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
          granularity: 'plain',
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

// 7. KuGou Provider (Base64-decoded LRC)
async function fetchKuGou(title: string, artist: string, durationSec: number): Promise<MultiProviderLyricsResult | null> {
  const clean = cleanTrackTitle(title) || title;
  const primaryArtist = artist.split(/[,&]/)[0].trim() || artist.trim();
  const keyword = encodeURIComponent(`${clean} ${primaryArtist}`.trim());
  const durMs = Math.round(durationSec * 1000);

  try {
    const searchUrl = `http://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=${keyword}${durMs > 0 ? `&duration=${durMs}` : ''}`;
    const searchRes = await fetch(searchUrl, {
      headers: { 'User-Agent': CLIENT_UA },
      signal: AbortSignal.timeout(3500),
    });
    if (!searchRes.ok) return null;
    const searchJson: any = await searchRes.json().catch(() => null);
    const candidate = searchJson?.candidates?.[0];
    if (!candidate?.id || !candidate?.accesskey) return null;

    const downloadUrl = `http://lyrics.kugou.com/download?ver=1&client=pc&id=${candidate.id}&accesskey=${candidate.accesskey}&fmt=lrc&charset=utf8`;
    const dlRes = await fetch(downloadUrl, {
      headers: { 'User-Agent': CLIENT_UA },
      signal: AbortSignal.timeout(3500),
    });
    if (!dlRes.ok) return null;
    const dlJson: any = await dlRes.json().catch(() => null);
    if (!dlJson?.content) return null;

    const decodedLrc = Buffer.from(dlJson.content, 'base64').toString('utf-8');
    if (!decodedLrc || !decodedLrc.includes('[')) return null;

    const parsed = parseLrcLyrics(decodedLrc);
    if (parsed.lines.length > 0) {
      return {
        synced: true,
        hasWordSync: parsed.hasWordSync,
        granularity: parsed.granularity,
        provider: 'KuGou',
        lines: parsed.lines,
        plainLyrics: parsed.lines.map((l) => l.text).join('\n'),
        sourceUrl: 'http://kugou.com',
      };
    }
  } catch {
    // ignore
  }
  return null;
}

const GRANULARITY_SCORE: Record<LyricsGranularity, number> = {
  syllable: 400,
  word: 300,
  line: 200,
  plain: 100,
};

function providerTierBonus(res: MultiProviderLyricsResult): number {
  const { granularity, provider } = res;
  if (granularity === 'syllable') {
    const order: LyricsProviderName[] = ['Paxsenix', 'BetterLyrics', 'Unison', 'LyricsPlus'];
    const idx = order.indexOf(provider);
    return idx >= 0 ? 40 - idx * 5 : 10;
  }
  if (granularity === 'word') {
    const order: LyricsProviderName[] = ['LyricsPlus', 'Paxsenix', 'BetterLyrics', 'Unison'];
    const idx = order.indexOf(provider);
    return idx >= 0 ? 40 - idx * 5 : 10;
  }
  if (granularity === 'line') {
    const order: LyricsProviderName[] = ['LrcLib', 'BetterLyrics', 'Paxsenix', 'Unison', 'KuGou', 'LyricsPlus', 'SimpMusic'];
    const idx = order.indexOf(provider);
    return idx >= 0 ? 40 - idx * 4 : 5;
  }
  return 0;
}

/**
 * Main Concurrent Multi-Provider Lyrics Aggregator:
 * Races Paxsenix, BetterLyrics, Unison, and LyricsPlus in parallel,
 * ranks strictly by granularity (syllable > word > line > plain),
 * then falls back to LrcLib, KuGou, SimpMusic, and YouTube Music.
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
      case 'Paxsenix':
        specific = await fetchPaxsenix(title, artist, durationSec);
        break;
      case 'BetterLyrics':
        specific = await fetchBetterLyrics(title, artist, durationSec, album);
        break;
      case 'Unison':
        specific = await fetchUnison(title, artist, durationSec, album);
        break;
      case 'LyricsPlus':
        specific = await fetchLyricsPlus(title, artist, durationSec, album);
        break;
      case 'SimpMusic':
        specific = await fetchSimpMusic(videoId);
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
              granularity: 'plain',
              provider: 'YouTube Music',
              lines: [],
              plainLyrics: ytmText,
            };
          }
        }
        break;
    }
    if (specific && (specific.lines.length > 0 || specific.plainLyrics.trim().length > 0)) {
      setCache(cacheKey, specific);
      return specific;
    }
  }

  // 1. Concurrent race of top word/syllable providers
  const [paxSettled, betterSettled, unisonSettled, plusSettled] = await Promise.allSettled([
    fetchPaxsenix(title, artist, durationSec),
    fetchBetterLyrics(title, artist, durationSec, album),
    fetchUnison(title, artist, durationSec, album),
    fetchLyricsPlus(title, artist, durationSec, album),
  ]);

  const primaryCandidates = [paxSettled, betterSettled, unisonSettled, plusSettled]
    .filter((r): r is PromiseFulfilledResult<MultiProviderLyricsResult> =>
      r.status === 'fulfilled' && Boolean(r.value && r.value.lines.length > 0)
    )
    .map((r) => r.value);

  const wordOrSyllable = primaryCandidates
    .filter((c) => c.granularity === 'syllable' || c.granularity === 'word')
    .sort((a, b) => (GRANULARITY_SCORE[b.granularity] + providerTierBonus(b)) - (GRANULARITY_SCORE[a.granularity] + providerTierBonus(a)));

  if (wordOrSyllable.length > 0) {
    setCache(cacheKey, wordOrSyllable[0]);
    return wordOrSyllable[0];
  }

  // 2. Concurrent line-synced fallback: LrcLib, KuGou, SimpMusic
  const [lrcSettled, kuSettled, simpSettled] = await Promise.allSettled([
    fetchLrcLib(title, artist, durationSec, album),
    fetchKuGou(title, artist, durationSec),
    videoId ? fetchSimpMusic(videoId) : Promise.resolve(null),
  ]);

  const lineCandidates = [
    ...primaryCandidates,
    ...[lrcSettled, kuSettled, simpSettled]
      .filter((r): r is PromiseFulfilledResult<MultiProviderLyricsResult> =>
        r.status === 'fulfilled' && Boolean(r.value && r.value.lines.length > 0)
      )
      .map((r) => r.value),
  ].sort((a, b) => (GRANULARITY_SCORE[b.granularity] + providerTierBonus(b)) - (GRANULARITY_SCORE[a.granularity] + providerTierBonus(a)));

  if (lineCandidates.length > 0) {
    setCache(cacheKey, lineCandidates[0]);
    return lineCandidates[0];
  }

  // 3. Plain fallback: LrcLib / SimpMusic / YouTube Music
  const lrcPlain = lrcSettled.status === 'fulfilled' ? lrcSettled.value : null;
  if (lrcPlain && lrcPlain.plainLyrics.trim()) {
    setCache(cacheKey, lrcPlain);
    return lrcPlain;
  }

  const simpPlain = simpSettled.status === 'fulfilled' ? simpSettled.value : null;
  if (simpPlain && simpPlain.plainLyrics.trim()) {
    setCache(cacheKey, simpPlain);
    return simpPlain;
  }

  if (videoId && ytmFallbackFetcher) {
    try {
      const ytmText = await ytmFallbackFetcher(videoId);
      if (ytmText) {
        const result: MultiProviderLyricsResult = {
          synced: false,
          hasWordSync: false,
          granularity: 'plain',
          provider: 'YouTube Music',
          lines: [],
          plainLyrics: ytmText,
        };
        setCache(cacheKey, result);
        return result;
      }
    } catch {
      // ignore
    }
  }

  const emptyFallback: MultiProviderLyricsResult = {
    synced: false,
    hasWordSync: false,
    granularity: 'plain',
    provider: 'LrcLib',
    lines: [],
    plainLyrics: `Lyrics unavailable for "${title}".`,
  };
  setCache(cacheKey, emptyFallback);
  return emptyFallback;
}
