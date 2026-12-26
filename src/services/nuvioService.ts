import { NUVIO_PLUGIN_REPOS, NuvioDirectoryRepo } from '../data/nuvioAndStremioCatalog';
import { MediaType, StreamResolutionResult, StreamSource, SubtitleTrack } from '../types/media';
import { storageService } from './storageService';
import { doesTextMatchTargetEpisode } from '../utils/episodeMatcher';

export const DEFAULT_NUVIO_REPO_URL =
  'https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json';

const STORAGE_KEYS = {
  REPO_URL: 'kinostream_nuvio_repo_url',
  INSTALLED_REPOS: 'kinostream_nuvio_installed_repos_v1',
  DISABLED_IDS: 'kinostream_nuvio_disabled_ids',
  LAST_HEALTH: 'kinostream_nuvio_last_health',
} as const;

export interface NuvioScraperInfo {
  id: string;
  name: string;
  description?: string;
  version?: string;
  author?: string;
  supportedTypes?: string[];
  filename: string;
  enabled?: boolean;
  formats?: string[];
  logo?: string;
  contentLanguage?: string[];
}

export interface NuvioManifestPayload {
  manifestUrl: string;
  baseUrl: string;
  name: string;
  version: string;
  scrapers: NuvioScraperInfo[];
}

export interface NuvioScraperRunResult {
  id: string;
  name: string;
  status: 'ok' | 'empty' | 'error';
  count: number;
}

export interface InstalledNuvioRepo {
  id: string;
  name: string;
  author: string;
  description: string;
  manifestUrl: string;
  enabled: boolean;
  tags: string[];
  languages: string[];
  plugins: NuvioDirectoryRepo['plugins'];
  addedAt: number;
}

function normalizeRepoUrlKey(raw: string): string {
  return (raw || '').trim().replace(/\/+$/, '').toLowerCase();
}

function extractAuthorFromUrl(url: string): string {
  const gh = url.match(/raw\.githubusercontent\.com\/([^/]+)/i) || url.match(/github\.com\/([^/]+)/i);
  if (gh?.[1]) return gh[1];
  try {
    return new URL(url).hostname.replace(/^www\./, '');
  } catch {
    return 'Community';
  }
}

function toInstalledRepo(repo: NuvioDirectoryRepo, enabled = true): InstalledNuvioRepo {
  return {
    id: repo.id,
    name: repo.name,
    author: repo.author,
    description: repo.description,
    manifestUrl: repo.manifestUrl,
    enabled,
    tags: repo.tags,
    languages: repo.languages,
    plugins: repo.plugins,
    addedAt: Date.now(),
  };
}

function mapManifestToPlugins(scrapers: NuvioScraperInfo[]): NuvioDirectoryRepo['plugins'] {
  return scrapers.map((s, idx) => ({
    id: `${s.id || 'scraper'}-${idx}`,
    name: s.name || s.id || `Scraper ${idx + 1}`,
    description: s.description || `${s.name || s.id} scraper`,
    types: s.supportedTypes && s.supportedTypes.length > 0 ? s.supportedTypes : ['movie', 'tv'],
    languages: s.contentLanguage && s.contentLanguage.length > 0 ? s.contentLanguage : ['en'],
    icon: s.logo,
  }));
}

function getDefaultInstalledRepos(): InstalledNuvioRepo[] {
  const cbProviders = NUVIO_PLUGIN_REPOS.find((r) => r.id === 'nuvio-cb-providers');
  const animeNuvio = NUVIO_PLUGIN_REPOS.find((r) => r.id === 'nuvio-anime-d3adlyrocket');
  const hindiNuvio = NUVIO_PLUGIN_REPOS.find((r) => r.id === 'nuvio-hindi-d3adlyrocket');
  const tapframe = NUVIO_PLUGIN_REPOS.find((r) => r.id === 'nuvio-tapframe');
  const michat = NUVIO_PLUGIN_REPOS.find((r) => r.id === 'nuvio-michat88-3');
  const d3adly = NUVIO_PLUGIN_REPOS.find((r) => r.manifestUrl === DEFAULT_NUVIO_REPO_URL) || NUVIO_PLUGIN_REPOS.find((r) => r.id === 'nuvio-d3adlyrocket-1');
  const phisher = NUVIO_PLUGIN_REPOS.find((r) => r.id === 'nuvio-phisher98-2');
  const yoru = NUVIO_PLUGIN_REPOS.find((r) => r.author.toLowerCase() === 'yoruix');
  const defaults: InstalledNuvioRepo[] = [];
  if (cbProviders) defaults.push(toInstalledRepo(cbProviders, true));
  if (animeNuvio) defaults.push(toInstalledRepo(animeNuvio, true));
  if (hindiNuvio) defaults.push(toInstalledRepo(hindiNuvio, true));
  if (tapframe) defaults.push(toInstalledRepo(tapframe, true));
  if (michat) defaults.push(toInstalledRepo(michat, true));
  if (d3adly) defaults.push(toInstalledRepo(d3adly, true));
  if (phisher) defaults.push(toInstalledRepo(phisher, true));
  if (yoru && yoru.manifestUrl !== d3adly?.manifestUrl) {
    defaults.push(toInstalledRepo(yoru, true));
  }
  return defaults;
}

export const nuvioService = {
  getRepositoryUrl(): string {
    const raw = localStorage.getItem(STORAGE_KEYS.REPO_URL) || DEFAULT_NUVIO_REPO_URL;
    if (
      raw.includes('phisher98/phisher-nuvio-providers') ||
      raw.includes('realbestia1/nuvio-providers-it') ||
      raw.includes('nvmindl/nuvio-providers') ||
      raw.includes('D3adlyRocket/All-in-One-Nuvio')
    ) {
      localStorage.setItem(STORAGE_KEYS.REPO_URL, DEFAULT_NUVIO_REPO_URL);
      return DEFAULT_NUVIO_REPO_URL;
    }
    return raw;
  },

  setRepositoryUrl(url: string): void {
    const clean = url.trim() || DEFAULT_NUVIO_REPO_URL;
    localStorage.setItem(STORAGE_KEYS.REPO_URL, clean);
  },

  async clearServerCache(): Promise<void> {
    try {
      await fetch('/api/nuvio/cache/clear', { method: 'POST' });
    } catch {
      // Ignore offline/unavailable cache clear
    }
  },

  getInstalledRepos(): InstalledNuvioRepo[] {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.INSTALLED_REPOS);
      const hindiMigrationKey = 'kinostream_nuvio_hindi_migrated_v5';
      if (raw) {
        const parsed = JSON.parse(raw) as InstalledNuvioRepo[];
        if (Array.isArray(parsed) && parsed.length > 0) {
          let changed = false;
          const byId = new Map(NUVIO_PLUGIN_REPOS.map((d) => [d.id, d]));
          const foreignRepoRegex =
            /nvmindl\/nuvio-providers|realbestia1\/nuvio-providers-it|abinanthankv|saimuelbr|gowaru|mooncrown04|kennethjys|ilcorsaro|italian|turkish|french|latino|portuguese|3rabi|indostream/i;
          let migrated = parsed
            .filter((r) => {
              const hay = `${r?.id || ''} ${r?.name || ''} ${r?.author || ''} ${r?.manifestUrl || ''}`;
              if (foreignRepoRegex.test(hay)) {
                changed = true;
                return false;
              }
              return true;
            })
            .map((r) => {
              const dirMatch = byId.get(r.id);
              if (dirMatch) {
                let nextRepo = r;
                if (dirMatch.manifestUrl && r.manifestUrl !== dirMatch.manifestUrl) {
                  changed = true;
                  nextRepo = { ...nextRepo, manifestUrl: dirMatch.manifestUrl };
                }
                if (nextRepo.plugins.length !== dirMatch.plugins.length) {
                  changed = true;
                  nextRepo = { ...nextRepo, plugins: dirMatch.plugins, languages: dirMatch.languages };
                }
                return nextRepo;
              }
              if (r.manifestUrl.includes('phisher98/phisher-nuvio-providers')) {
                changed = true;
                return {
                  ...r,
                  manifestUrl:
                    'https://raw.githubusercontent.com/phisher98/nuvio-providers/refs/heads/main/manifest.json',
                };
              }
              if (r.manifestUrl.includes('D3adlyRocket/All-in-One-Nuvio')) {
                changed = true;
                return {
                  ...r,
                  manifestUrl: DEFAULT_NUVIO_REPO_URL,
                };
              }
              return r;
            });

          const langOnlyMigrationKey = 'kinostream_nuvio_hindi_bn_eng_only_v1';
          if (localStorage.getItem(hindiMigrationKey) !== '1' || localStorage.getItem(langOnlyMigrationKey) !== '1') {
            localStorage.setItem(hindiMigrationKey, '1');
            localStorage.setItem(langOnlyMigrationKey, '1');
            localStorage.setItem('kinostream_nuvio_hindi_migrated_v3', '1');
            localStorage.setItem('kinostream_nuvio_hindi_migrated_v4', '1');
            const existingIds = new Set(migrated.map((m) => m.id));
            const existingUrls = new Set(migrated.map((m) => normalizeRepoUrlKey(m.manifestUrl)));
            const requiredHindiRepos = [
              'nuvio-yoruix-0',
              'nuvio-phisher98-2',
              'nuvio-michat88-3',
              'nuvio-d3adlyrocket-1',
              'nuvio-hindi-d3adlyrocket',
              'nuvio-cb-providers',
            ];
            for (const reqId of requiredHindiRepos) {
              const dirRepo = byId.get(reqId);
              if (
                dirRepo &&
                !existingIds.has(dirRepo.id) &&
                !existingUrls.has(normalizeRepoUrlKey(dirRepo.manifestUrl))
              ) {
                migrated = [toInstalledRepo(dirRepo, true), ...migrated];
                changed = true;
              }
            }
          }

          const animeMigrationKey = 'kinostream_nuvio_anime_migrated_v1';
          if (localStorage.getItem(animeMigrationKey) !== '1') {
            localStorage.setItem(animeMigrationKey, '1');
            const existingIds = new Set(migrated.map((m) => m.id));
            const existingUrls = new Set(migrated.map((m) => normalizeRepoUrlKey(m.manifestUrl)));
            for (const reqId of ['nuvio-tapframe', 'nuvio-anime-d3adlyrocket']) {
              const dirRepo = byId.get(reqId);
              if (
                dirRepo &&
                !existingIds.has(dirRepo.id) &&
                !existingUrls.has(normalizeRepoUrlKey(dirRepo.manifestUrl))
              ) {
                migrated = [toInstalledRepo(dirRepo, true), ...migrated];
                existingIds.add(dirRepo.id);
                existingUrls.add(normalizeRepoUrlKey(dirRepo.manifestUrl));
                changed = true;
              }
            }
          }

          if (changed) this.saveInstalledRepos(migrated);
          return migrated;
        }
      }
    } catch {}
    localStorage.setItem('kinostream_nuvio_hindi_migrated_v3', '1');
    localStorage.setItem('kinostream_nuvio_hindi_migrated_v4', '1');
    localStorage.setItem('kinostream_nuvio_hindi_migrated_v5', '1');
    localStorage.setItem('kinostream_nuvio_hindi_bn_eng_only_v1', '1');
    localStorage.setItem('kinostream_nuvio_anime_migrated_v1', '1');
    const defaults = getDefaultInstalledRepos();
    this.saveInstalledRepos(defaults);
    return defaults;
  },

  saveInstalledRepos(repos: InstalledNuvioRepo[]): void {
    try {
      localStorage.setItem(STORAGE_KEYS.INSTALLED_REPOS, JSON.stringify(repos));
    } catch {}
  },

  installDirectoryRepo(repo: NuvioDirectoryRepo, enabled = true): InstalledNuvioRepo[] {
    const key = normalizeRepoUrlKey(repo.manifestUrl);
    const current = this.getInstalledRepos().filter(
      (r) => r.id !== repo.id && normalizeRepoUrlKey(r.manifestUrl) !== key
    );
    const nextItem = toInstalledRepo(repo, enabled);
    const updated = [nextItem, ...current];
    this.saveInstalledRepos(updated);
    void this.clearServerCache();
    return updated;
  },

  async installCustomRepoUrl(rawUrl: string): Promise<InstalledNuvioRepo> {
    const trimmed = rawUrl.trim();
    const key = normalizeRepoUrlKey(trimmed);
    const dirMatch = NUVIO_PLUGIN_REPOS.find(
      (r) =>
        normalizeRepoUrlKey(r.manifestUrl) === key ||
        r.name.toLowerCase() === trimmed.toLowerCase() ||
        r.author.toLowerCase() === trimmed.toLowerCase()
    );

    const targetUrl = dirMatch ? dirMatch.manifestUrl : trimmed;
    const manifest = await this.fetchRepositoryManifest(targetUrl, true);
    const plugins = manifest?.scrapers?.length
      ? mapManifestToPlugins(manifest.scrapers)
      : dirMatch?.plugins || [];

    const customRepo: InstalledNuvioRepo = dirMatch
      ? {
          ...toInstalledRepo(dirMatch, true),
          name: manifest?.name || dirMatch.name,
          plugins,
        }
      : {
          id: `nuvio-custom-${Date.now()}`,
          name: manifest?.name || `${extractAuthorFromUrl(targetUrl)} Nuvio Repo`,
          author: extractAuthorFromUrl(targetUrl),
          description: `Nuvio manifest (${plugins.length} scrapers)`,
          manifestUrl: targetUrl,
          enabled: true,
          tags: ['Custom'],
          languages: Array.from(
            new Set(plugins.flatMap((p) => p.languages).filter(Boolean))
          ).slice(0, 6),
          plugins,
          addedAt: Date.now(),
        };

    const current = this.getInstalledRepos();
    const filtered = current.filter(
      (r) =>
        normalizeRepoUrlKey(r.manifestUrl) !== normalizeRepoUrlKey(targetUrl) &&
        r.id !== customRepo.id
    );
    this.saveInstalledRepos([customRepo, ...filtered]);
    void this.clearServerCache();
    return customRepo;
  },

  installAllDirectoryRepos(): InstalledNuvioRepo[] {
    const current = this.getInstalledRepos();
    const byUrl = new Map<string, InstalledNuvioRepo>();
    for (const r of current) {
      byUrl.set(normalizeRepoUrlKey(r.manifestUrl), r);
    }
    for (const dirRepo of NUVIO_PLUGIN_REPOS) {
      const k = normalizeRepoUrlKey(dirRepo.manifestUrl);
      const existing = byUrl.get(k);
      byUrl.set(
        k,
        existing ? { ...existing, enabled: true } : toInstalledRepo(dirRepo, true)
      );
    }
    const all = Array.from(byUrl.values());
    this.saveInstalledRepos(all);
    void this.clearServerCache();
    return all;
  },

  async refreshInstalledRepos(): Promise<InstalledNuvioRepo[]> {
    await this.clearServerCache();
    const current = this.getInstalledRepos();
    const refreshed = await Promise.all(
      current.map(async (repo) => {
        const manifest = await this.fetchRepositoryManifest(repo.manifestUrl, true);
        if (manifest && Array.isArray(manifest.scrapers) && manifest.scrapers.length > 0) {
          const plugins = mapManifestToPlugins(manifest.scrapers);
          return {
            ...repo,
            name: manifest.name || repo.name,
            description:
              repo.tags?.includes('Custom')
                ? `Nuvio manifest (${plugins.length} live scrapers)`
                : repo.description,
            plugins,
          };
        }
        return repo;
      })
    );
    this.saveInstalledRepos(refreshed);
    return refreshed;
  },

  toggleRepoEnabled(repoId: string, enabled: boolean): InstalledNuvioRepo[] {
    const updated = this.getInstalledRepos().map((r) =>
      r.id === repoId ? { ...r, enabled } : r
    );
    this.saveInstalledRepos(updated);
    void this.clearServerCache();
    return updated;
  },

  removeRepo(repoId: string): InstalledNuvioRepo[] {
    const updated = this.getInstalledRepos().filter((r) => r.id !== repoId);
    this.saveInstalledRepos(updated);
    void this.clearServerCache();
    return updated;
  },

  getDisabledScraperIds(): Set<string> {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.DISABLED_IDS);
      if (!raw) return new Set();
      return new Set(JSON.parse(raw) as string[]);
    } catch {
      return new Set();
    }
  },

  setScraperEnabled(scraperId: string, enabled: boolean): void {
    const disabled = this.getDisabledScraperIds();
    if (enabled) {
      disabled.delete(scraperId);
    } else {
      disabled.add(scraperId);
    }
    localStorage.setItem(STORAGE_KEYS.DISABLED_IDS, JSON.stringify([...disabled]));
  },

  enableAllScrapers(): void {
    localStorage.setItem(STORAGE_KEYS.DISABLED_IDS, JSON.stringify([]));
  },

  async fetchRepositoryManifest(repoUrl?: string, forceRefresh = false): Promise<NuvioManifestPayload | null> {
    const url = repoUrl || this.getRepositoryUrl();
    try {
      const res = await fetch(
        `/api/nuvio/manifest?url=${encodeURIComponent(url)}${forceRefresh ? '&refresh=1' : ''}`
      );
      if (!res.ok) return null;
      return (await res.json()) as NuvioManifestPayload;
    } catch {
      return null;
    }
  },

  async resolveStreams(
    params: {
      tmdbId: number;
      mediaType: MediaType;
      title?: string;
      releaseYear?: number;
      seasonNumber?: number;
      episodeNumber?: number;
      genreIds?: number[];
      originalLanguage?: string;
      runtimeMinutes?: number;
      episodeMappingPromise?: Promise<import('../utils/episodeMapping').EpisodeMappingResult | null>;
      isArchiveItem?: boolean;
    },
    onBatch?: (batch: StreamResolutionResult) => void
  ): Promise<StreamResolutionResult & { scraperResults?: NuvioScraperRunResult[] }> {
    if (!params.tmdbId || params.isArchiveItem || !storageService.isProviderToggleEnabled('nuvio')) {
      return { sources: [], subtitles: [] };
    }

    try {
      const installedRepos = this.getInstalledRepos().filter((r) => r.enabled);
      const orderedRepos = [...installedRepos].sort((a, b) => (b.addedAt || 0) - (a.addedAt || 0));
      const manifestUrls = Array.from(
        new Set(
          orderedRepos.length > 0
            ? orderedRepos.map((r) => r.manifestUrl)
            : [this.getRepositoryUrl()]
        )
      );

      const disabled = this.getDisabledScraperIds();
      const season = params.seasonNumber || 1;
      const episode = params.episodeNumber || 1;
      const isAnime = Boolean(
        params.genreIds?.includes(16) ||
          params.originalLanguage === 'ja' ||
          /\b(anime|doraemon|shinchan|naruto|boruto|one\s*piece|bleach|dragon\s*ball|jujutsu|demon\s*slayer|solo\s*leveling)\b/i.test(
            params.title || ''
          )
      );

      const allSources: StreamSource[] = [];
      const seenSourceKeys = new Set<string>();
      const seenSourceIds = new Set<string>();
      const allSubtitles: SubtitleTrack[] = [];
      const seenSubIds = new Set<string>();
      const allScraperResults: NuvioScraperRunResult[] = [];

      const disabledIdsParam =
        disabled.size > 0 ? `&disabledIds=${encodeURIComponent(Array.from(disabled).join(','))}` : '';
      const titleParam = params.title ? `&title=${encodeURIComponent(params.title)}` : '';
      const yearParam = params.releaseYear ? `&year=${params.releaseYear}` : '';
      const animeParam = isAnime ? '&anime=1' : '';
      const runtimeParam =
        params.runtimeMinutes && params.runtimeMinutes > 0 ? `&runtime=${params.runtimeMinutes}` : '';

      const matchesNuvioEpisode = (
        src: StreamSource,
        epMap: import('../utils/episodeMapping').EpisodeMappingResult | null
      ): boolean => {
        if (params.mediaType !== 'tv' || !params.seasonNumber || !params.episodeNumber) return true;
        return doesTextMatchTargetEpisode({
          primaryText: src.label,
          fullText: `${src.label || ''} ${src.note || ''}`,
          season: params.seasonNumber,
          episode: params.episodeNumber,
          absoluteEpisode: epMap?.absoluteEpisode,
          alternatePairs: epMap?.alternatePairs,
          episodeTitle: epMap?.episodeTitle,
          conflictingEpisodeTitles: epMap?.conflictingEpisodeTitles,
          hasFileIdx: false,
        });
      };

      const timerFn = typeof window !== 'undefined' ? window.setTimeout : setTimeout;
      const clearTimerFn = typeof window !== 'undefined' ? window.clearTimeout : clearTimeout;

      const processEndpoint = async (
        endpoint: string,
        repoIdx: number,
        timeoutMs: number
      ) => {
        const controller = new AbortController();
        const timeout = timerFn(() => controller.abort(), timeoutMs);
        try {
          const res = await fetch(endpoint, { signal: controller.signal });
          if (!res.ok) return;

          const data = (await res.json()) as {
            sources?: StreamSource[];
            subtitles?: SubtitleTrack[];
            scraperResults?: NuvioScraperRunResult[];
          };

          const resolvedMapping = params.episodeMappingPromise
            ? await params.episodeMappingPromise.catch(() => null)
            : null;

          const batchSources: StreamSource[] = [];
          const batchSubtitles: SubtitleTrack[] = [];

          for (const src of data.sources || []) {
            if (!matchesNuvioEpisode(src, resolvedMapping)) continue;
            const dedupeKey = `${src.url}::${src.audioLanguage || ''}`;
            if (src.url && !seenSourceKeys.has(dedupeKey)) {
              seenSourceKeys.add(dedupeKey);
              let safeId = src.id;
              if (seenSourceIds.has(safeId)) {
                safeId = `${src.id}-r${repoIdx}`;
              }
              while (seenSourceIds.has(safeId)) {
                safeId = `${safeId}-${seenSourceIds.size}`;
              }
              seenSourceIds.add(safeId);
              const cleanSrc = { ...src, id: safeId };
              allSources.push(cleanSrc);
              batchSources.push(cleanSrc);
            }
          }
          for (const sub of data.subtitles || []) {
            let safeSubId = sub.id;
            if (seenSubIds.has(safeSubId)) {
              safeSubId = `${sub.id}-r${repoIdx}`;
            }
            while (seenSubIds.has(safeSubId)) {
              safeSubId = `${safeSubId}-${seenSubIds.size}`;
            }
            seenSubIds.add(safeSubId);
            const cleanSub = { ...sub, id: safeSubId };
            allSubtitles.push(cleanSub);
            batchSubtitles.push(cleanSub);
          }
          for (const sr of data.scraperResults || []) {
            allScraperResults.push(sr);
          }

          if ((batchSources.length > 0 || batchSubtitles.length > 0) && onBatch) {
            onBatch({ sources: batchSources, subtitles: batchSubtitles });
          }
        } catch {
          // Skip unreachable Nuvio repo
        } finally {
          clearTimerFn(timeout);
        }
      };

      // Order repos so anime queries put anime-rich repos (Anime-Nuvio, Tapframe, Yoru, All-in-One, CB, Phisher) at front, otherwise Hindi-priority repos first
      const repoPriority = (url: string): number => {
        if (isAnime) {
          if (/anime-nuvio/i.test(url)) return 1;
          if (/tapframe\/nuvio-providers/i.test(url)) return 2;
          if (/yoruix/i.test(url)) return 3;
          if (/all-in-one-nuvio/i.test(url)) return 4;
          if (/cb-providers/i.test(url)) return 5;
          if (/phisher98/i.test(url)) return 6;
          if (/hindi-nuvio/i.test(url)) return 7;
          if (/michat88/i.test(url)) return 8;
          return 0;
        }
        if (/cb-providers/i.test(url)) return 1;
        if (/hindi-nuvio/i.test(url)) return 2;
        if (/michat88/i.test(url)) return 3;
        if (/all-in-one-nuvio/i.test(url)) return 4;
        if (/tapframe\/nuvio-providers/i.test(url)) return 5;
        if (/phisher98/i.test(url)) return 6;
        if (/yoruix/i.test(url)) return 7;
        if (/anime-nuvio/i.test(url)) return 8;
        return 0; // User-added custom repos run first
      };
      const prioritizedUrls = [...manifestUrls].sort((a, b) => repoPriority(a) - repoPriority(b));

      const isPriorityFastRepo = (u: string) =>
        isAnime ? repoPriority(u) <= 5 : repoPriority(u) <= 3;

      const hindiFastGroup = prioritizedUrls.filter(isPriorityFastRepo);
      const generalFastGroup = prioritizedUrls.filter((u) => !isPriorityFastRepo(u));

      const jobs: Promise<void>[] = [];

      // Wave 0 (Instant Lane): top priority repos running instant scrapers (~0.5s–1.9s)
      const instantGroup = hindiFastGroup.slice(0, 3);
      if (instantGroup.length > 0) {
        const ep0 = `/api/nuvio/streams?tmdbId=${params.tmdbId}&mediaType=${params.mediaType}&season=${season}&episode=${episode}&lane=instant&manifestUrls=${encodeURIComponent(instantGroup.join(','))}${disabledIdsParam}${titleParam}${yearParam}${animeParam}${runtimeParam}`;
        jobs.push(processEndpoint(ep0, 0, 4200));
      }

      // Wave 1A (Priority Fast-Lane)
      if (hindiFastGroup.length > 0) {
        const ep1A = `/api/nuvio/streams?tmdbId=${params.tmdbId}&mediaType=${params.mediaType}&season=${season}&episode=${episode}&lane=fast&manifestUrls=${encodeURIComponent(hindiFastGroup.join(','))}${disabledIdsParam}${titleParam}${yearParam}${animeParam}${runtimeParam}`;
        jobs.push(processEndpoint(ep1A, 1, 6800));
      }

      // Wave 1B (Remaining Fast-Lane): skips scrapers already claimed by Wave 1A so no scraper executes twice
      if (generalFastGroup.length > 0) {
        const claimedParam =
          hindiFastGroup.length > 0
            ? `&claimedRepos=${encodeURIComponent(hindiFastGroup.join(','))}`
            : '';
        const ep1B = `/api/nuvio/streams?tmdbId=${params.tmdbId}&mediaType=${params.mediaType}&season=${season}&episode=${episode}&lane=fast&manifestUrls=${encodeURIComponent(generalFastGroup.join(','))}${claimedParam}${disabledIdsParam}${titleParam}${yearParam}${animeParam}${runtimeParam}`;
        jobs.push(processEndpoint(ep1B, 2, 7000));
      }

      // Wave 2 (Deep / Multi-hop Scrapers): runs moviesdrive, moviebox, toonstream, moviesmod, uhdmovies, hianime, animekai, etc.
      if (prioritizedUrls.length > 0) {
        const ep2 = `/api/nuvio/streams?tmdbId=${params.tmdbId}&mediaType=${params.mediaType}&season=${season}&episode=${episode}&excludeFast=1&manifestUrls=${encodeURIComponent(prioritizedUrls.join(','))}${disabledIdsParam}${titleParam}${yearParam}${animeParam}${runtimeParam}`;
        jobs.push(processEndpoint(ep2, 3, 10500));
      }

      await Promise.allSettled(jobs);

      return {
        sources: allSources,
        subtitles: allSubtitles,
        scraperResults: allScraperResults,
      };
    } catch {
      return { sources: [], subtitles: [] };
    }
  },

  async runHealthCheck(repoUrl?: string): Promise<Record<string, 'ok' | 'error'>> {
    const url = repoUrl || this.getRepositoryUrl();
    try {
      const res = await fetch(`/api/nuvio/health?manifestUrl=${encodeURIComponent(url)}`);
      if (!res.ok) return {};
      const data = (await res.json()) as { statusMap?: Record<string, 'ok' | 'error'> };
      return data.statusMap || {};
    } catch {
      return {};
    }
  },

  async runStremioHealthCheck(manifestUrls: string[]): Promise<Record<string, 'ok' | 'error'>> {
    if (!manifestUrls.length) return {};
    try {
      const res = await fetch(`/api/stremio/health?urls=${encodeURIComponent(manifestUrls.join(','))}`);
      if (!res.ok) return {};
      const data = (await res.json()) as { statusMap?: Record<string, 'ok' | 'error'> };
      return data.statusMap || {};
    } catch {
      return {};
    }
  },

  async checkAllProvidersHealth(
    targets: Array<{
      key: string;
      kind: 'stremio' | 'nuvio' | 'cloudstream' | 'core';
      url: string;
      name?: string;
    }>,
    onProgress?: (chunkResults: Record<string, { status: 'online' | 'degraded' | 'offline'; latency: number; detail?: string }>) => void
  ): Promise<{
    results: Record<string, { status: 'online' | 'degraded' | 'offline'; latency: number; detail?: string }>;
    summary: { total: number; online: number; degraded: number; offline: number };
    checkedAt: number;
    transportFailed?: boolean;
    errorMessage?: string;
  }> {
    if (targets.length === 0) {
      return {
        results: {},
        summary: { total: 0, online: 0, degraded: 0, offline: 0 },
        checkedAt: Date.now(),
      };
    }

    if (typeof navigator !== 'undefined' && navigator.onLine === false) {
      return {
        results: {},
        summary: { total: 0, online: 0, degraded: 0, offline: 0 },
        checkedAt: Date.now(),
        transportFailed: true,
        errorMessage: 'You are currently offline. Connect to the internet and retry health check.',
      };
    }

    type ProbeOutcome = { status: 'online' | 'degraded' | 'offline'; latency: number; detail?: string };

    const probeChunkViaServer = async (
      chunk: Array<{ key: string; kind: 'stremio' | 'nuvio' | 'cloudstream' | 'core'; url: string; name?: string }>
    ): Promise<Record<string, ProbeOutcome> | null> => {
      for (let attempt = 0; attempt < 2; attempt++) {
        const controller = new AbortController();
        const timer = window.setTimeout(() => controller.abort(), 25000);
        try {
          const res = await fetch('/api/providers/health', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
            body: JSON.stringify({ targets: chunk }),
            signal: controller.signal,
          });
          const ctype = (res.headers.get('content-type') || '').toLowerCase();
          if (res.ok && ctype.includes('application/json')) {
            const data = (await res.json()) as {
              ok?: boolean;
              results?: Record<string, ProbeOutcome>;
            };
            if (data && data.results && typeof data.results === 'object' && Object.keys(data.results).length > 0) {
              return data.results;
            }
          }
        } catch {
          // Retry once after brief backoff
        } finally {
          window.clearTimeout(timer);
        }
        if (attempt === 0) {
          await new Promise((r) => window.setTimeout(r, 350));
        }
      }
      return null;
    };

    const probeChunkDirectBrowser = async (
      chunk: Array<{ key: string; kind: 'stremio' | 'nuvio' | 'cloudstream' | 'core'; url: string; name?: string }>
    ): Promise<{ results: Record<string, ProbeOutcome>; anySuccess: boolean }> => {
      const out: Record<string, ProbeOutcome> = {};
      let anySuccess = false;
      const BATCH = 6;
      for (let i = 0; i < chunk.length; i += BATCH) {
        await Promise.allSettled(
          chunk.slice(i, i + BATCH).map(async (item) => {
            const normalizedUrl = item.url.trim().replace(/^stremio:\/\//i, 'https://');
            const start = Date.now();
            const controller = new AbortController();
            const timer = window.setTimeout(() => controller.abort(), 4500);
            try {
              const r = await fetch(normalizedUrl, { signal: controller.signal });
              const latency = Date.now() - start;
              if (r.ok) {
                anySuccess = true;
                out[item.key] = {
                  status: latency >= 2500 ? 'degraded' : 'online',
                  latency,
                  detail: 'Direct OK',
                };
              } else if (r.status === 429) {
                anySuccess = true;
                out[item.key] = { status: 'degraded', latency, detail: 'Rate limited' };
              } else {
                out[item.key] = { status: 'offline', latency, detail: `HTTP ${r.status}` };
              }
            } catch {
              out[item.key] = { status: 'offline', latency: Date.now() - start, detail: 'Unreachable' };
            } finally {
              window.clearTimeout(timer);
            }
          })
        );
      }
      return { results: out, anySuccess };
    };

    const CHUNK_SIZE = 12;
    const allResults: Record<string, ProbeOutcome> = {};
    let serverFailedChunks = 0;
    let totalChunks = 0;
    let directAnySuccess = false;

    for (let i = 0; i < targets.length; i += CHUNK_SIZE) {
      totalChunks++;
      const chunk = targets.slice(i, i + CHUNK_SIZE);
      const serverChunk = await probeChunkViaServer(chunk);

      if (serverChunk) {
        for (const [k, v] of Object.entries(serverChunk)) {
          allResults[k] = v;
        }
        if (onProgress) onProgress(serverChunk);
        continue;
      }

      serverFailedChunks++;
      const direct = await probeChunkDirectBrowser(chunk);
      if (direct.anySuccess) directAnySuccess = true;
      for (const [k, v] of Object.entries(direct.results)) {
        allResults[k] = v;
      }
      if (onProgress) onProgress(direct.results);
    }

    const values = Object.values(allResults);
    const online = values.filter((v) => v.status === 'online').length;
    const degraded = values.filter((v) => v.status === 'degraded').length;
    const offline = values.filter((v) => v.status === 'offline').length;

    const completeTransportFailure =
      serverFailedChunks === totalChunks && !directAnySuccess && online === 0 && degraded === 0;

    return {
      results: allResults,
      summary: { total: values.length, online, degraded, offline },
      checkedAt: Date.now(),
      transportFailed: completeTransportFailure,
      errorMessage: completeTransportFailure
        ? 'Provider health check failed to connect. Verify server/network connectivity and retry.'
        : undefined,
    };
  },
};
