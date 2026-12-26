import { StreamSource } from '../types/media';
import { StreamQueryParams } from './streamProviderService';
import { cloudStreamRepoService } from './cloudStreamRepoService';
import { storageService } from './storageService';
import { isLiveTvProviderMetadata } from '../utils/streamFilters';

/**
 * Maps downloaded CloudStream plugins onto genuine, compatible resolved streams
 * without mislabeling audio languages or promoting broken/unverified mirrors.
 */
export const cloudStreamProviderResolver = {
  resolveStreams(
    params: StreamQueryParams,
    candidateSources: StreamSource[] = []
  ): StreamSource[] {
    if (!storageService.isProviderToggleEnabled('cloudstream')) {
      return [];
    }

    const repos = cloudStreamRepoService.getRepositories();
    const isAnimeQuery = Boolean(params.genreIds?.includes(16)) || params.originalLanguage === 'ja';
    const animeRepoIds = new Set(['raghav', 'allforu', 'desi', 'plaviohd']);
    const hindiRepoIds = new Set(['phisher', 'megix', 'cncverse', 'netmirror', 'redowan']);
    const englishDefaultIds = new Set(['cspr']);
    // Prioritize custom/user repos and anime-rich repos on anime queries, Hindi/Bengali/Indian repositories otherwise
    const orderedRepos = isAnimeQuery
      ? [
          ...repos.filter((r) => !animeRepoIds.has(r.id) && !hindiRepoIds.has(r.id) && !englishDefaultIds.has(r.id)),
          ...repos.filter((r) => animeRepoIds.has(r.id)),
          ...repos.filter((r) => hindiRepoIds.has(r.id)),
          ...repos.filter((r) => englishDefaultIds.has(r.id)),
        ]
      : [
          ...repos.filter((r) => !animeRepoIds.has(r.id) && !hindiRepoIds.has(r.id) && !englishDefaultIds.has(r.id)),
          ...repos.filter((r) => hindiRepoIds.has(r.id)),
          ...repos.filter((r) => animeRepoIds.has(r.id)),
          ...repos.filter((r) => englishDefaultIds.has(r.id)),
        ];

    const isAnimeMedia =
      Boolean(params.genreIds?.includes(16)) || params.originalLanguage === 'ja';
    const isCompatiblePluginType = (prov: { name: string; type: string }): boolean => {
      if (isLiveTvProviderMetadata({ name: prov.name, type: prov.type })) return false;
      if (prov.type === 'Livestream') return false;
      if (prov.type === 'Others') return true;
      if (prov.type === 'Anime') return isAnimeMedia;
      if (params.mediaType === 'tv') {
        // Most general CloudStream movie plugins also carry series, except explicitly Movies-only if enough Series plugins exist
        return prov.type === 'Series' || prov.type === 'Movies';
      }
      return prov.type === 'Movies' || prov.type === 'Series';
    };

    const downloadedPlugins: string[] = [];
    const seenPlugins = new Set<string>();
    // First pass: exact type match (Series for tv, Movies for movie, Anime for anime)
    for (const repo of orderedRepos) {
      if (isLiveTvProviderMetadata({ id: repo.id, name: repo.name })) continue;
      for (const prov of repo.providers) {
        if (!prov.downloaded || !isCompatiblePluginType(prov)) continue;
        const exactMatch =
          (params.mediaType === 'tv' && prov.type === 'Series') ||
          (params.mediaType === 'movie' && prov.type === 'Movies') ||
          (isAnimeMedia && prov.type === 'Anime') ||
          prov.type === 'Others';
        if (exactMatch && !seenPlugins.has(prov.name.toLowerCase())) {
          seenPlugins.add(prov.name.toLowerCase());
          downloadedPlugins.push(prov.name);
        }
      }
    }
    // Second pass: remaining multi-type downloaded plugins
    for (const repo of orderedRepos) {
      if (isLiveTvProviderMetadata({ id: repo.id, name: repo.name })) continue;
      for (const prov of repo.providers) {
        if (!prov.downloaded || !isCompatiblePluginType(prov)) continue;
        if (!seenPlugins.has(prov.name.toLowerCase())) {
          seenPlugins.add(prov.name.toLowerCase());
          downloadedPlugins.push(prov.name);
        }
      }
    }

    if (downloadedPlugins.length === 0 || candidateSources.length === 0) {
      return [];
    }

    const allPlayable = candidateSources.filter(
      (s) =>
        s.format !== 'youtube' &&
        s.format !== 'embed' &&
        (s.isVerified !== false || s.url.startsWith('/api/'))
    );
    const eligibleCandidates = candidateSources.filter(
      (s) =>
        s.format !== 'youtube' &&
        s.format !== 'embed' &&
        s.isVerified !== false &&
        s.isDirectPlayable !== false
    );
    const pool = eligibleCandidates.length > 0 ? eligibleCandidates : allPlayable;

    if (pool.length === 0 && allPlayable.length === 0) {
      return [];
    }

    const cloudStreamSources: StreamSource[] = [];
    const usedCandidateIds = new Set<string>();
    const seenDedupeKeys = new Set<string>();

    const pickCandidate = (
      predicate: (s: StreamSource) => boolean,
      sourcePool: StreamSource[] = pool
    ): StreamSource | null => {
      const fresh = sourcePool.find((s) => !usedCandidateIds.has(s.id) && predicate(s));
      if (fresh) {
        usedCandidateIds.add(fresh.id);
        return fresh;
      }
      return null;
    };

    const isBengali = (s: StreamSource) =>
      /\b(bengali|bangla|ben)\b|🇧🇩/i.test(`${s.audioLanguage || ''} ${s.label}`);
    const isHindi = (s: StreamSource) =>
      /\b(hindi|hin)\b|🇮🇳/i.test(`${s.audioLanguage || ''} ${s.label}`) ||
      /desiflix/i.test(s.providerName || '');
    const isDualAllowed = (s: StreamSource) =>
      /dual|multi|\+/i.test(s.audioLanguage || '') &&
      /\b(hindi|bengali|bangla)\b/i.test(`${s.audioLanguage || ''} ${s.label}`);
    const isAnime = (s: StreamSource) =>
      /anime|sub|dub|japanese|korean|chinese/i.test(
        `${s.audioLanguage || ''} ${s.label} ${s.providerName}`
      );
    const isP2P = (s: StreamSource) =>
      s.url.includes('/api/torrent/stream') || (s.seeders !== undefined && s.seeders > 0);
    const isHls = (s: StreamSource) => s.format === 'hls' || s.url.includes('.m3u8');

    const isHindiPluginName = (lower: string): boolean =>
      lower.includes('hindi') ||
      lower.includes('desi') ||
      lower.includes('bolly') ||
      lower.includes('hdhub') ||
      lower.includes('multimovies') ||
      lower.includes('hindmovie') ||
      lower.includes('hdmovie2') ||
      lower.includes('moviesmod') ||
      lower.includes('4khdhub') ||
      lower.includes('fourkhd') ||
      lower.includes('filmy') ||
      lower.includes('movierulz') ||
      lower.includes('movies4u') ||
      lower.includes('allmovieland') ||
      lower.includes('moviebox') ||
      lower.includes('dudefilms') ||
      lower.includes('vegamovies') ||
      lower.includes('katmovie') ||
      lower.includes('netmirror') ||
      lower.includes('mkvcinemas') ||
      lower.includes('uwatchfree') ||
      lower.includes('9kmovies') ||
      lower.includes('themoviesflix') ||
      lower.includes('cinestream') ||
      lower.includes('moviesdrive') ||
      lower.includes('zinkmovies') ||
      lower.includes('xdmovies') ||
      lower.includes('toonhub') ||
      lower.includes('toonstream') ||
      lower.includes('animesalt') ||
      lower.includes('animedekho') ||
      lower.includes('animeworld') ||
      lower.includes('doflix') ||
      lower.includes('dooflix') ||
      lower.includes('castle') ||
      lower.includes('streamflix') ||
      lower.includes('mp4moviez') ||
      lower.includes('fullymaza') ||
      lower.includes('movipk') ||
      lower.includes('watchmoviespk') ||
      lower.includes('onlinemovieshindi') ||
      lower.includes('moviezwap') ||
      lower.includes('fibwatch') ||
      lower.includes('cinemacity') ||
      lower.includes('movieblast') ||
      lower.includes('topcartoons') ||
      lower.includes('uhdmovies') ||
      lower.includes('istreamflare') ||
      lower.includes('ringz') ||
      lower.includes('dorabash') ||
      lower.includes('xon') ||
      lower.includes('desiserials') ||
      lower.includes('cinevood') ||
      lower.includes('einthusan') ||
      lower.includes('desicinemas') ||
      lower.includes('filmycab') ||
      lower.includes('filmyfiy') ||
      lower.includes('fivemovierulz') ||
      lower.includes('playimdb') ||
      lower.includes('gramcinema') ||
      lower.includes('peachify') ||
      lower.includes('hdghartv') ||
      lower.includes('ctgmovies') ||
      lower.includes('moonflix') ||
      lower.includes('dahmermovies') ||
      lower.includes('dvdplay') ||
      lower.includes('mallumv') ||
      lower.includes('bollyflix') ||
      lower.includes('plavio') ||
      lower.includes('animedubhindi') ||
      lower.includes('anivortex') ||
      lower.includes('kartoons') ||
      lower.includes('piratexplay') ||
      lower.includes('toontales') ||
      lower.includes('zdkserials') ||
      lower.includes('microtv');

    const hasHindiCandidates = allPlayable.some((s) => isHindi(s) || isBengali(s) || isDualAllowed(s));
    const preferHindi = params.originalLanguage === 'hi' || params.originalLanguage === 'bn' || hasHindiCandidates;

    const sortedPlugins = preferHindi
      ? [
          ...downloadedPlugins.filter((p) => isHindiPluginName(p.toLowerCase()) || /bangla|bengali|redowan|bdix/i.test(p)),
          ...downloadedPlugins.filter((p) => !isHindiPluginName(p.toLowerCase()) && !/bangla|bengali|redowan|bdix/i.test(p)),
        ]
      : downloadedPlugins;

    const cappedPlugins = sortedPlugins.slice(0, 80);
    for (const pluginName of cappedPlugins) {
      const lower = pluginName.toLowerCase();
      let matchedCandidate: StreamSource | null = null;

      if (lower.includes('bangla') || lower.includes('bengali') || lower.includes('bdix')) {
        matchedCandidate =
          pickCandidate(isBengali, allPlayable) ||
          pickCandidate(isDualAllowed, allPlayable) ||
          pickCandidate(isHindi, allPlayable);
      } else if (isHindiPluginName(lower)) {
        matchedCandidate =
          pickCandidate(isHindi, allPlayable) ||
          pickCandidate(isDualAllowed, allPlayable) ||
          pickCandidate(isBengali, allPlayable) ||
          pickCandidate((s) => !isP2P(s)) ||
          pickCandidate((s) => isHls(s));
      } else if (
        lower.includes('superstream') ||
        lower.includes('streamplay') ||
        lower.includes('moviebox') ||
        lower.includes('showbox') ||
        lower.includes('netmirror') ||
        lower.includes('vidrock') ||
        lower.includes('castle')
      ) {
        matchedCandidate =
          pickCandidate((s) => isHls(s) && !isP2P(s)) ||
          pickCandidate((s) => !isP2P(s));
      } else if (
        lower.includes('yts') ||
        lower.includes('torrentio') ||
        lower.includes('torrastream') ||
        lower.includes('stremiox')
      ) {
        matchedCandidate =
          pickCandidate(isP2P) ||
          pickCandidate((s) => s.format === 'mp4');
      } else if (
        lower.includes('animedekho') ||
        lower.includes('animepahe') ||
        lower.includes('hianime') ||
        lower.includes('aniwatch') ||
        lower.includes('animezone') ||
        lower.includes('anizone') ||
        lower.includes('animekai') ||
        lower.includes('reanime') ||
        lower.includes('re:anime') ||
        lower.includes('anilight') ||
        lower.includes('anikoto') ||
        lower.includes('anikage') ||
        lower.includes('anisuge') ||
        lower.includes('anichan') ||
        lower.includes('anidap') ||
        lower.includes('gotaku') ||
        lower.includes('animetsu') ||
        lower.includes('animegg') ||
        lower.includes('animesky') ||
        lower.includes('animevilla') ||
        lower.includes('justanime') ||
        lower.includes('animevillage') ||
        lower.includes('watchanimeworld') ||
        lower.includes('nineanime')
      ) {
        matchedCandidate = pickCandidate(isAnime) || pickCandidate((s) => isHls(s) && !isP2P(s));
      } else {
        matchedCandidate =
          pickCandidate((s) => isHls(s) && !isP2P(s)) ||
          pickCandidate((s) => s.format === 'mp4' && !isP2P(s));
      }

      if (matchedCandidate) {
        const langKey = (matchedCandidate.audioLanguage || '').trim().toLowerCase();
        const dedupeKey = `${pluginName.toLowerCase()}::${matchedCandidate.url}::${langKey}`;
        if (seenDedupeKeys.has(dedupeKey)) {
          continue;
        }
        seenDedupeKeys.add(dedupeKey);

        cloudStreamSources.push({
          ...matchedCandidate,
          id: `cs-${lower.replace(/[^a-z0-9]/g, '')}-${matchedCandidate.id}`,
          providerName: matchedCandidate.providerName,
          extensionName: pluginName,
          note: matchedCandidate.note
            ? `${matchedCandidate.note} · ${pluginName}`
            : `CloudStream (${pluginName})`,
          isDefault: false,
        });
      }
    }

    return cloudStreamSources;
  },
};
