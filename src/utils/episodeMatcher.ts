import {
  EpisodePair,
  extractNormalizedConflictingTitle,
  normalizeEpisodeTitleForMatch,
} from './episodeMapping';

export interface EpisodePairMatch {
  season: number;
  episode: number;
  episodeEnd?: number;
}

export interface EpisodeSignals {
  pairs: EpisodePairMatch[];
  seasonsOnly: number[];
  episodesOnly: number[];
  ranges: Array<{ from: number; to: number }>;
  hasBatchPackKeyword: boolean;
}

function stripTechnicalNoise(raw: string): string {
  return (raw || '')
    // Strip CRC32 hashes in brackets like [E9E1EB85] or [5E136318]
    .replace(/\[[0-9a-fA-F]{6,10}\]/g, ' ')
    // Strip 4-digit years like 1999, 2022, 2025
    .replace(/\b(?:19|20)\d{2}\b/g, ' ')
    // Strip resolutions & video/audio codec tokens that contain digits
    .replace(/\b\d{3,4}p\b/gi, ' ')
    .replace(/\b(?:3840|1920|1280|720|640)x(?:2160|1080|720|480|360)\b/gi, ' ')
    .replace(/\b(?:x|h)\.?26[45]\b/gi, ' ')
    .replace(/\b(?:hevc|avc|av1|xvid|divx)\b/gi, ' ')
    .replace(/\b(?:10|8|12)\s*-?\s*bits?\b/gi, ' ')
    .replace(/\b\d\.\d(?:\.\d)?\b/g, ' ')
    .replace(/\b(?:ddp?|aac|ac3|eac3|flac|opus|mp3|dts)\s*\d(?:\.\d)?\b/gi, ' ')
    .replace(/\b\d+(?:\.\d+)?\s*(?:gb|mb|kb|tb|gib|mib|kib|kbps|mbps|gbps|fps|hz)\b/gi, ' ')
    .replace(/\b\d+(?:st|nd|rd|th)\b/gi, (m) => (/season|part|cour/i.test(raw) ? m : ' '))
    .replace(/\b10gbps\b/gi, ' ');
}

export function extractEpisodeSignals(
  rawText: string,
  options?: { isFilename?: boolean }
): EpisodeSignals {
  const cleaned = stripTechnicalNoise(rawText);
  const pairs: EpisodePairMatch[] = [];
  const seasonsOnlySet = new Set<number>();
  const episodesOnlySet = new Set<number>();
  const ranges: Array<{ from: number; to: number }> = [];

  const matchedPairSpans: Array<{ start: number; end: number }> = [];
  const recordSpan = (start: number, length: number) => {
    matchedPairSpans.push({ start, end: start + length });
  };
  const insidePairSpan = (index: number) =>
    matchedPairSpans.some((s) => index >= s.start && index < s.end);

  // 1. Pair patterns with explicit Season + Episode (e.g. S01E05, S01.E05, S01E05-E06, S01 Ep 05, S2 - 05, 1x05, Season 1 Episode 5)
  const seRangeRegex = /\bS0*(\d{1,2})[.\s_-]*E(?:p)?0*(\d{1,3})\s*[-~]\s*E?(?:p)?0*(\d{1,3})(?:v\d)?\b/gi;
  for (const m of cleaned.matchAll(seRangeRegex)) {
    const season = parseInt(m[1], 10);
    const episode = parseInt(m[2], 10);
    const episodeEnd = parseInt(m[3], 10);
    if (season > 0 && episode > 0) {
      pairs.push({ season, episode, episodeEnd: episodeEnd >= episode ? episodeEnd : undefined });
      if (episodeEnd > episode) ranges.push({ from: episode, to: episodeEnd });
      recordSpan(m.index ?? 0, m[0].length);
    }
  }

  const seRegex = /\bS0*(\d{1,2})[.\s_-]*E(?:p)?0*(\d{1,3})(?:v\d)?\b/gi;
  for (const m of cleaned.matchAll(seRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const season = parseInt(m[1], 10);
    const episode = parseInt(m[2], 10);
    if (season > 0 && episode > 0) {
      pairs.push({ season, episode });
      recordSpan(idx, m[0].length);
    }
  }

  // Anime season-dash-episode like "[EMBER] Blue Lock S2 - 05.mkv" or "Show S01 - 05"
  const sDashEpRegex = /\bS0*(\d{1,2})\s*[-–_]+\s*0*(\d{1,3})(?:v\d)?(?=$|[\s._\-\[\]()])/gi;
  for (const m of cleaned.matchAll(sDashEpRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const season = parseInt(m[1], 10);
    const episode = parseInt(m[2], 10);
    if (season > 0 && episode > 0) {
      pairs.push({ season, episode });
      recordSpan(idx, m[0].length);
    }
  }

  const seasonEpisodeRegex =
    /\bSeason[.\s_-]*0*(\d{1,2})[.\s_-]*(?:Episode|Ep\.?)[.\s_-]*0*(\d{1,3})\b/gi;
  for (const m of cleaned.matchAll(seasonEpisodeRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const season = parseInt(m[1], 10);
    const episode = parseInt(m[2], 10);
    if (season > 0 && episode > 0) {
      pairs.push({ season, episode });
      recordSpan(idx, m[0].length);
    }
  }

  const xFormatRegex = /\b0*(\d{1,2})x0*(\d{2,3})\b/gi;
  for (const m of cleaned.matchAll(xFormatRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const season = parseInt(m[1], 10);
    const episode = parseInt(m[2], 10);
    if (season > 0 && episode > 0 && season <= 50 && episode <= 999) {
      pairs.push({ season, episode });
      recordSpan(idx, m[0].length);
    }
  }

  // 2. Episode ranges like E01-E24, Ep 01-12, [01-24]
  const epRangeRegex = /\b(?:E(?:p(?:isode)?)?|Episodes)[.\s_-]*0*(\d{1,3})\s*[-~to]+\s*E?(?:p)?0*(\d{1,3})\b/gi;
  for (const m of cleaned.matchAll(epRangeRegex)) {
    const from = parseInt(m[1], 10);
    const to = parseInt(m[2], 10);
    if (from > 0 && to > from && to <= 2000) {
      ranges.push({ from, to });
    }
  }

  // 3. Season-only indicators (when not already covered by a pair tag at that position)
  const seasonOnlyRegex = /\b(?:Season[.\s_-]*0*(\d{1,2})|S0*(\d{1,2})(?![.\s_-]*E\d))\b/gi;
  for (const m of cleaned.matchAll(seasonOnlyRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const season = parseInt(m[1] || m[2], 10);
    if (season > 0 && season <= 50) {
      seasonsOnlySet.add(season);
    }
  }
  const ordinalSeasonRegex = /\b(\d)(?:st|nd|rd|th)[.\s_-]+Season\b/gi;
  for (const m of cleaned.matchAll(ordinalSeasonRegex)) {
    const season = parseInt(m[1], 10);
    if (season > 0 && season <= 20) {
      seasonsOnlySet.add(season);
    }
  }

  // 4. Episode-only indicators (Episode 05, Ep 05, Ep.05, - 05, _-_05_, [05])
  const epWordRegex = /\b(?:Episode|Ep\.?)[.\s_-]*0*(\d{1,3})(?:v\d)?\b/gi;
  for (const m of cleaned.matchAll(epWordRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const ep = parseInt(m[1], 10);
    if (ep > 0 && ep <= 1500) episodesOnlySet.add(ep);
  }

  const standaloneECodeRegex = /(?:^|[\s._\-\[\](])E0*(\d{2,3})(?:v\d)?(?=$|[\s._\-\[\])])/gi;
  for (const m of cleaned.matchAll(standaloneECodeRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const ep = parseInt(m[1], 10);
    if (ep > 0 && ep <= 1500) episodesOnlySet.add(ep);
  }

  // Anime dash/bracket format: "Blue Lock - 05 [1080p]", "[DB]Blue Lock_-_05_(Dual)", "[05].mkv"
  const dashEpRegex = /(?:^|[\s._\[])(?:_|-\s*|_-\s*)0*(\d{1,3})(?:v\d)?(?=$|[\s._\-\[\]()])/g;
  for (const m of cleaned.matchAll(dashEpRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const rawNum = m[1];
    const fullTok = m[0];
    if (rawNum.length === 1 && !/\s-\s/.test(fullTok)) continue;
    const ep = parseInt(rawNum, 10);
    if (ep > 0 && ep <= 1500) {
      if (![360, 480, 540, 720, 1080, 1440, 2160].includes(ep)) {
        episodesOnlySet.add(ep);
      }
    }
  }

  // Bracketed bare episode numbers like "[05].mkv" or "(05).mkv"
  const bracketEpRegex = /[\[(]0*(\d{2,3})(?:v\d)?[\])]/g;
  for (const m of cleaned.matchAll(bracketEpRegex)) {
    const idx = m.index ?? 0;
    if (insidePairSpan(idx)) continue;
    const ep = parseInt(m[1], 10);
    if (ep > 0 && ep <= 1500 && ![360, 480, 540, 720, 1080, 1440, 2160].includes(ep)) {
      episodesOnlySet.add(ep);
    }
  }

  // Bare numeric filenames common in torrent season packs (e.g. "05.mkv", "05 - Title.mkv", "BL_05.mkv", "Show.27.mkv")
  if (options?.isFilename) {
    const baseNameOnly = cleaned.split('/').pop() || cleaned;
    const stem = baseNameOnly.replace(/\.(?:mkv|mp4|webm|avi|m4v|mov)$/i, '').trim();
    const leadingNumMatch = stem.match(/^[\[(\s]*0*(\d{1,3})(?:v\d)?(?:$|[\s._\-\])])/i);
    if (leadingNumMatch && episodesOnlySet.size === 0 && pairs.length === 0) {
      const ep = parseInt(leadingNumMatch[1], 10);
      if (ep > 0 && ep <= 1500 && ![360, 480, 540, 720, 1080, 1440, 2160].includes(ep)) {
        episodesOnlySet.add(ep);
      }
    } else if (episodesOnlySet.size === 0 && pairs.length === 0) {
      const trailingNumMatch = stem.match(/(?:^|[\s._\-\[(])0*(\d{2,3})(?:v\d)?$/i);
      if (trailingNumMatch) {
        const ep = parseInt(trailingNumMatch[1], 10);
        if (ep > 0 && ep <= 1500 && ![360, 480, 540, 720, 1080, 1440, 2160].includes(ep)) {
          episodesOnlySet.add(ep);
        }
      }
    }
  }

  const hasBatchPackKeyword =
    /\b(complete\s*(?:series|season)|all\s*episodes?|season\s*\d+\s*(?:pack|complete|batch)|s\d{1,2}\s*(?:pack|complete|batch)|full\s*season|\bbatch\b)\b/i.test(
      cleaned
    );

  return {
    pairs,
    seasonsOnly: Array.from(seasonsOnlySet),
    episodesOnly: Array.from(episodesOnlySet),
    ranges,
    hasBatchPackKeyword,
  };
}

export function doesTextMatchTargetEpisode(params: {
  filename?: string;
  primaryText?: string;
  fullText?: string;
  season: number;
  episode: number;
  absoluteEpisode?: number;
  alternatePairs?: EpisodePair[];
  episodeTitle?: string;
  conflictingEpisodeTitles?: string[];
  hasFileIdx?: boolean;
}): boolean {
  const {
    filename,
    primaryText,
    fullText,
    season,
    episode,
    absoluteEpisode,
    alternatePairs = [],
    episodeTitle,
    conflictingEpisodeTitles = [],
    hasFileIdx = false,
  } = params;
  if (!season || !episode || season <= 0 || episode <= 0) return true;

  // Strip addon-injected metadata line suffixes (TorrentsDB appends "📅 S01E05 ..." even for S02 torrents!)
  const stripAddonSuffix = (txt: string) => txt.split('📅')[0].trim();

  const cleanFilename = filename?.trim() || '';
  const cleanPrimary = primaryText ? stripAddonSuffix(primaryText) : '';
  const cleanFull = fullText ? stripAddonSuffix(fullText) : '';

  const segmentsToInspect = [cleanFilename, cleanPrimary, cleanFull].filter(Boolean);
  if (segmentsToInspect.length === 0) return true;

  // 0. Check for conflicting episode titles (e.g. file tagged "S04E02 Water Hashira Giyu Tomioka's Pain" when target is "Yoriichi Type Zero")
  if (conflictingEpisodeTitles.length > 0) {
    for (const seg of [cleanFilename, cleanPrimary].filter(Boolean)) {
      if (extractNormalizedConflictingTitle(seg, conflictingEpisodeTitles, episodeTitle)) {
        return false;
      }
    }
  }

  const allowedPairs: EpisodePair[] = [{ season, episode }];
  for (const ap of alternatePairs) {
    if (
      ap &&
      ap.season > 0 &&
      ap.episode > 0 &&
      !allowedPairs.some((p) => p.season === ap.season && p.episode === ap.episode)
    ) {
      allowedPairs.push(ap);
    }
  }
  const allowedSeasons = new Set(allowedPairs.map((p) => p.season));
  const normTargetTitle = normalizeEpisodeTitleForMatch(episodeTitle);

  const doesPairMatchTarget = (p: EpisodePairMatch, textNorm: string): boolean => {
    for (const target of allowedPairs) {
      if (p.season === target.season) {
        if (p.episodeEnd && p.episodeEnd >= p.episode) {
          if (target.episode >= p.episode && target.episode <= p.episodeEnd && p.episodeEnd - p.episode <= 3) {
            return true;
          }
        } else if (p.episode === target.episode) {
          return true;
        }
      }
    }
    // Anime fansub season-numbering variance (e.g. Mugen Train skipped -> Swordsmith labeled S03E02 instead of S04E02):
    // ONLY allow +-1 season variance if episode number is identical AND filename explicitly proves target episode title
    if (
      p.episode === episode &&
      Math.abs(p.season - season) === 1 &&
      normTargetTitle.length >= 7 &&
      textNorm.includes(normTargetTitle)
    ) {
      return true;
    }
    return false;
  };

  const evalSegment = (
    text: string,
    isFilename = false,
    contextSeasons: number[] = []
  ): 'match' | 'mismatch' | 'neutral' => {
    const sig = extractEpisodeSignals(text, { isFilename });
    const textNorm = normalizeEpisodeTitleForMatch(text);
    const effectiveSeasons =
      sig.seasonsOnly.length > 0
        ? sig.seasonsOnly
        : contextSeasons;

    // 1. Check explicit Season+Episode pairs first
    if (sig.pairs.length > 0) {
      const hasExactPair = sig.pairs.some((p) => doesPairMatchTarget(p, textNorm));
      const hasConflictingPair = sig.pairs.some((p) => !doesPairMatchTarget(p, textNorm));
      if (hasConflictingPair && !hasExactPair) return 'mismatch';
      if (hasExactPair) {
        if (effectiveSeasons.some((s) => !allowedSeasons.has(s))) return 'mismatch';
        return 'match';
      }
      return 'mismatch';
    }

    // 2. Explicit Season-only tag mismatch (e.g. "[EMBER] Blue Lock S2 - 05.mkv" or "Season 2" when allowedSeasons = {1})
    if (effectiveSeasons.length > 0 && !effectiveSeasons.some((s) => allowedSeasons.has(s))) {
      return 'mismatch';
    }

    // 3. Large multi-episode range / batch pack without explicit fileIdx
    if (sig.ranges.some((r) => r.to - r.from >= 3)) {
      if (!hasFileIdx) return 'mismatch';
    }

    // 4. Episode-only markers (e.g. "Episode 05", "Ep 05", "- 05", "05.mkv")
    if (sig.episodesOnly.length > 0) {
      const matchesPrimaryOrAbs =
        (sig.episodesOnly.includes(episode) &&
          (effectiveSeasons.length === 0 || effectiveSeasons.includes(season))) ||
        (typeof absoluteEpisode === 'number' &&
          absoluteEpisode > 0 &&
          sig.episodesOnly.includes(absoluteEpisode) &&
          (effectiveSeasons.length === 0 || effectiveSeasons.includes(season)));

      // Alternate IMDb/Cinemeta pair MUST have its explicit alternate season tag present (in filename or parent folder/title)
      const matchesAltWithSeason = alternatePairs.some(
        (ap) =>
          effectiveSeasons.includes(ap.season) && sig.episodesOnly.includes(ap.episode)
      );

      if (matchesPrimaryOrAbs || matchesAltWithSeason) {
        return 'match';
      }
      return 'mismatch';
    }

    if (sig.hasBatchPackKeyword && !hasFileIdx) {
      return 'mismatch';
    }

    if (
      effectiveSeasons.length > 0 &&
      effectiveSeasons.some((s) => allowedSeasons.has(s)) &&
      !hasFileIdx &&
      /\b(complete|pack|batch|all\s*episodes)\b/i.test(text)
    ) {
      return 'mismatch';
    }

    return 'neutral';
  };

  // Filename (when available) is the most authoritative signal — reject immediately on filename mismatch
  if (cleanFilename) {
    const primarySeasonsContext = cleanPrimary ? extractEpisodeSignals(cleanPrimary).seasonsOnly : [];
    const fnVerdict = evalSegment(cleanFilename, true, primarySeasonsContext);
    if (fnVerdict === 'mismatch') return false;
    if (fnVerdict === 'match') {
      // Double check primaryText doesn't specify a different season (e.g. folder title "Blue Lock S2" while file is "05.mkv")
      if (cleanPrimary) {
        const ptSig = extractEpisodeSignals(cleanPrimary);
        const ptNorm = normalizeEpisodeTitleForMatch(cleanPrimary);
        if (
          (ptSig.pairs.length > 0 && ptSig.pairs.every((p) => !doesPairMatchTarget(p, ptNorm))) ||
          (ptSig.seasonsOnly.length > 0 && !ptSig.seasonsOnly.some((s) => allowedSeasons.has(s)))
        ) {
          return false;
        }
      }
      return true;
    }
  }

  for (const seg of segmentsToInspect) {
    const verdict = evalSegment(seg, seg === cleanFilename);
    if (verdict === 'mismatch') return false;
    if (verdict === 'match') return true;
  }

  return true;
}
