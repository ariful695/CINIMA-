import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import {
  NUVIO_PLUGIN_REPOS,
  NuvioDirectoryRepo,
  STREMIO_ADDONS_NET_DIRECTORY,
  StremioNetDirectoryAddon,
} from '../data/nuvioAndStremioCatalog';
import { cloudStreamRepoService } from '../services/cloudStreamRepoService';
import { liveTvAddonService } from '../services/liveTvAddonService';
import { InstalledNuvioRepo, nuvioService } from '../services/nuvioService';
import { storageService } from '../services/storageService';
import { stremioAddonService } from '../services/stremioAddonService';
import { offlineDownloadService } from '../services/offlineDownloadService';
import { tmdbService } from '../services/tmdbService';
import { streamProviderService } from '../services/streamProviderService';
import {
  CloudStreamRepository,
  JsonStreamEndpoint,
  LiveChannel,
  MediaItem,
  MediaType,
  NavTab,
  OfflineDownloadItem,
  PlayerSession,
  ServerPickerTarget,
  StremioAddonConfig,
  ThemeColor,
  WatchProgressItem,
} from '../types/media';

interface SelectedMediaTarget {
  id: number;
  mediaType: MediaType;
  seedItem?: MediaItem;
}

export type LibrarySubTab = 'mylist' | 'settings' | 'extensions' | 'downloads';

export interface UnifiedInstallResult {
  kind: 'nuvio' | 'stremio' | 'cloudstream';
  message: string;
}

export interface ProviderHealthEntry {
  status: 'online' | 'degraded' | 'offline' | 'checking';
  latency?: number;
  detail?: string;
}

export interface ProviderHealthSummary {
  total: number;
  online: number;
  degraded: number;
  offline: number;
  checkedAt: number;
}

interface CardActionsContextValue {
  openMediaDetails: (id: number, mediaType: MediaType, seedItem?: MediaItem) => void;
  openServerPicker: (target: ServerPickerTarget) => void;
  toggleWatchlist: (item: MediaItem) => void;
  watchlistKeys: Set<string>;
  themeColor: ThemeColor;
}

const CardActionsContext = createContext<CardActionsContextValue | null>(null);

interface AppContextValue {
  activeTab: NavTab;
  setActiveTab: (tab: NavTab) => void;
  librarySubTab: LibrarySubTab;
  setLibrarySubTab: (tab: LibrarySubTab) => void;
  openLibrarySection: (subTab: LibrarySubTab) => void;
  selectedMedia: SelectedMediaTarget | null;
  openMediaDetails: (id: number, mediaType: MediaType, seedItem?: MediaItem) => void;
  closeMediaDetails: () => void;
  playerSession: PlayerSession | null;
  startPlayback: (session: PlayerSession) => void;
  closePlayback: () => void;
  serverPickerTarget: ServerPickerTarget | null;
  openServerPicker: (target: ServerPickerTarget) => void;
  closeServerPicker: () => void;
  showLogin: boolean;
  openLogin: () => void;
  closeLogin: () => void;

  tmdbApiKey: string;
  updateTmdbApiKey: (key: string) => void;
  dejavuApiUrl: string;
  updateDejavuApiUrl: (url: string) => void;
  catalogRefreshTick: number;
  triggerCatalogRefresh: () => void;

  watchlist: MediaItem[];
  isInWatchlist: (id: number, mediaType: MediaType) => boolean;
  toggleWatchlist: (item: MediaItem) => void;

  continueWatching: WatchProgressItem[];
  saveWatchProgress: (item: WatchProgressItem) => void;
  removeWatchProgress: (key: string) => void;
  clearWatchHistory: () => void;

  jsonEndpoints: JsonStreamEndpoint[];
  saveJsonEndpoints: (endpoints: JsonStreamEndpoint[]) => void;

  // Shared Stremio Addons State
  stremioAddons: StremioAddonConfig[];
  saveStremioAddons: (addons: StremioAddonConfig[]) => void;
  addStremioAddon: (addon: StremioAddonConfig) => void;
  removeStremioAddon: (id: string) => void;
  toggleStremioAddon: (id: string, enabled: boolean) => void;
  installStremioDirectoryItem: (item: StremioNetDirectoryAddon) => Promise<StremioAddonConfig>;
  installPopularStremioPack: () => Promise<number>;

  // Shared Nuvio Repos State
  nuvioRepos: InstalledNuvioRepo[];
  installNuvioDirectoryRepo: (repo: NuvioDirectoryRepo, enabled?: boolean) => InstalledNuvioRepo[];
  installCustomNuvioRepo: (url: string) => Promise<InstalledNuvioRepo>;
  installAllNuvioRepos: () => InstalledNuvioRepo[];
  toggleNuvioRepo: (repoId: string, enabled: boolean) => void;
  removeNuvioRepo: (repoId: string) => void;

  // Shared CloudStream Repos State
  cloudStreamRepos: CloudStreamRepository[];
  addCloudStreamRepo: (urlOrShortcode: string) => Promise<CloudStreamRepository>;
  installAllCloudStreamRepos: () => Promise<CloudStreamRepository[]>;
  removeCloudStreamRepo: (repoId: string) => void;
  toggleCloudStreamProvider: (repoId: string, providerId: string) => void;
  downloadAllInCloudStreamRepo: (repoId: string) => void;
  removeAllInCloudStreamRepo: (repoId: string) => void;

  // Unified auto-detecting installer, live updater & online/offline checker
  installByInput: (rawInput: string) => Promise<UnifiedInstallResult>;
  isUpdatingAddons: boolean;
  updateAllAddonsAndRepos: () => Promise<{
    nuvioCount: number;
    stremioCount: number;
    cloudStreamCount: number;
  }>;
  providerHealthMap: Record<string, ProviderHealthEntry>;
  isCheckingProviders: boolean;
  providerCheckError: string | null;
  providerHealthSummary: ProviderHealthSummary | null;
  checkAllProvidersHealth: (options?: { includeDirectory?: boolean; force?: boolean }) => Promise<ProviderHealthSummary | null>;

  liveChannels: LiveChannel[];
  liveErrors: Record<string, string>;
  liveLoading: boolean;
  refreshLiveChannels: (forceRefresh?: boolean) => Promise<void>;
  favoriteChannelIds: string[];
  toggleFavoriteChannel: (channelId: string) => void;
  channelHealthMap: Record<string, boolean>;
  markChannelHealth: (channelId: string, playable: boolean) => void;
  mergeChannelHealth: (batch: Record<string, boolean>) => void;
  themeColor: ThemeColor;
  setThemeColor: (color: ThemeColor) => void;
  offlineDownloads: OfflineDownloadItem[];
  cinematicIntroTarget: {
    id: number;
    title: string;
    logoCandidates: string[];
    posterPath?: string;
    backdropPath?: string;
  } | null;
  cancelCinematicIntro: () => void;
}

const AppContext = createContext<AppContextValue | null>(null);

const ESSENTIAL_STREMIO_SLUGS = [
  'plaviohd',
  'desiflix',
  'hdhub',
  'cncverse-bridge',
  'bollywood-streams',
  'raghav-sources',
  'bharat-binge',
  'torrentio',
  'meteor-midnightignite',
  'torrentsdb',
  'stremthru-torz',
  'filtorrent-p2p',
  'pipe',
  'ytztvio',
  'torrentclaw-addon',
  'peerflix',
  'ilcorsaroviola',
];

export const AppProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [activeTab, setActiveTab] = useState<NavTab>(() => {
    if (typeof window !== 'undefined') {
      const param = new URLSearchParams(window.location.search).get('tab');
      if (param === 'home' || param === 'search' || param === 'movies' || param === 'anime' || param === 'music' || param === 'live' || param === 'library') {
        return param;
      }
    }
    return 'home';
  });
  const [librarySubTab, setLibrarySubTab] = useState<LibrarySubTab>('settings');
  const [selectedMedia, setSelectedMedia] = useState<SelectedMediaTarget | null>(null);
  const [playerSession, setPlayerSession] = useState<PlayerSession | null>(null);
  const [serverPickerTarget, setServerPickerTarget] = useState<ServerPickerTarget | null>(null);
  const [cinematicIntroTarget, setCinematicIntroTarget] = useState<{
    id: number;
    title: string;
    logoCandidates: string[];
    posterPath?: string;
    backdropPath?: string;
  } | null>(null);

  const introTimerRef = React.useRef<number | null>(null);
  const introRunIdRef = React.useRef(0);

  const cancelCinematicIntro = useCallback(() => {
    introRunIdRef.current += 1;
    if (introTimerRef.current !== null) {
      window.clearTimeout(introTimerRef.current);
      introTimerRef.current = null;
    }
    setCinematicIntroTarget(null);
  }, []);

  React.useEffect(() => {
    return () => {
      if (introTimerRef.current !== null) {
        window.clearTimeout(introTimerRef.current);
      }
    };
  }, []);

  const openServerPicker = useCallback((target: ServerPickerTarget) => {
    introRunIdRef.current += 1;
    if (introTimerRef.current !== null) {
      window.clearTimeout(introTimerRef.current);
      introTimerRef.current = null;
    }
    setCinematicIntroTarget(null);
    setServerPickerTarget(target);

    streamProviderService.prefetchStreams({
      tmdbId: target.mediaId,
      imdbId: target.imdbId,
      dejavuId: target.dejavuId,
      archiveIdentifier: target.archiveIdentifier,
      mediaType: target.mediaType,
      title: target.title,
      genreIds: target.genreIds,
      seasonNumber: target.mediaType === 'tv' ? target.seasonNumber || 1 : undefined,
      episodeNumber: target.mediaType === 'tv' ? target.episodeNumber || 1 : undefined,
      originalLanguage: target.originalLanguage,
      releaseYear: target.releaseYear,
      bengaliSerialSlug: target.bengaliSerialSlug,
      preferredVideoId: target.preferredVideoId,
    });
  }, []);

  const closeServerPicker = useCallback(() => {
    setServerPickerTarget(null);
  }, []);

  const [showLogin, setShowLogin] = useState(false);
  const openLogin = useCallback(() => setShowLogin(true), []);
  const closeLogin = useCallback(() => setShowLogin(false), []);

  const [tmdbApiKey, setTmdbApiKey] = useState<string>(() => storageService.getTmdbApiKey());
  const [dejavuApiUrl, setDejavuApiUrl] = useState<string>(() =>
    storageService.getDejavuApiUrl()
  );
  const [catalogRefreshTick, setCatalogRefreshTick] = useState(0);

  const [watchlist, setWatchlist] = useState<MediaItem[]>(() => storageService.getWatchlist());
  const [continueWatching, setContinueWatching] = useState<WatchProgressItem[]>(() =>
    storageService.getContinueWatching()
  );
  const [jsonEndpoints, setJsonEndpoints] = useState<JsonStreamEndpoint[]>(() =>
    storageService.getJsonEndpoints()
  );
  const [stremioAddons, setStremioAddons] = useState<StremioAddonConfig[]>(() =>
    storageService.getStremioAddons()
  );
  const [nuvioRepos, setNuvioRepos] = useState<InstalledNuvioRepo[]>(() =>
    nuvioService.getInstalledRepos()
  );
  const [cloudStreamRepos, setCloudStreamRepos] = useState<CloudStreamRepository[]>(() =>
    cloudStreamRepoService.getRepositories()
  );
  const [isUpdatingAddons, setIsUpdatingAddons] = useState(false);
  const [providerHealthMap, setProviderHealthMap] = useState<Record<string, ProviderHealthEntry>>({});
  const [isCheckingProviders, setIsCheckingProviders] = useState(false);
  const [providerCheckError, setProviderCheckError] = useState<string | null>(null);
  const [providerHealthSummary, setProviderHealthSummary] = useState<ProviderHealthSummary | null>(null);

  // Stremio actions
  const saveStremioAddons = useCallback((addons: StremioAddonConfig[]) => {
    storageService.saveStremioAddons(addons);
    setStremioAddons(storageService.getStremioAddons());
    streamProviderService.clearCache();
  }, []);

  const addStremioAddon = useCallback((addon: StremioAddonConfig) => {
    const updated = storageService.addStremioAddon(addon);
    setStremioAddons(updated);
    streamProviderService.clearCache();
  }, []);

  const removeStremioAddon = useCallback((id: string) => {
    const updated = storageService.removeStremioAddon(id);
    setStremioAddons(updated);
    streamProviderService.clearCache();
  }, []);

  const toggleStremioAddon = useCallback((id: string, enabled: boolean) => {
    const updated = storageService.toggleStremioAddon(id, enabled);
    setStremioAddons(updated);
    streamProviderService.clearCache();
  }, []);

  const installStremioDirectoryItem = useCallback(
    async (item: StremioNetDirectoryAddon): Promise<StremioAddonConfig> => {
      const { baseUrl } = stremioAddonService.normalizeUrl(item.manifestUrl);
      let addon: StremioAddonConfig = {
        id: item.id,
        name: item.name,
        manifestUrl: item.manifestUrl,
        baseUrl,
        enabled: true,
        description: item.description,
        logo: item.logo,
        version: '1.0.0',
        addedAt: Date.now(),
      };
      try {
        const fetched = await stremioAddonService.fetchManifest(item.manifestUrl, item.name);
        addon = {
          ...addon,
          id: fetched.id || addon.id,
          name: fetched.name || addon.name,
          description: fetched.description || addon.description,
          version: fetched.version || addon.version,
          logo: fetched.logo || addon.logo,
          addedAt: Date.now(),
        };
      } catch {
        // Keep directory metadata fallback
      }
      addStremioAddon(addon);
      return addon;
    },
    [addStremioAddon]
  );

  const installPopularStremioPack = useCallback(async (): Promise<number> => {
    let addedCount = 0;
    for (const slug of ESSENTIAL_STREMIO_SLUGS) {
      const found = STREMIO_ADDONS_NET_DIRECTORY.find((a) => a.slug === slug);
      if (found) {
        await installStremioDirectoryItem(found);
        addedCount += 1;
      }
    }
    return addedCount;
  }, [installStremioDirectoryItem]);

  // Nuvio actions
  const installNuvioDirectoryRepo = useCallback(
    (repo: NuvioDirectoryRepo, enabled = true): InstalledNuvioRepo[] => {
      const updated = nuvioService.installDirectoryRepo(repo, enabled);
      setNuvioRepos(updated);
      streamProviderService.clearCache();
      return updated;
    },
    []
  );

  const installCustomNuvioRepo = useCallback(async (url: string): Promise<InstalledNuvioRepo> => {
    const added = await nuvioService.installCustomRepoUrl(url);
    setNuvioRepos(nuvioService.getInstalledRepos());
    streamProviderService.clearCache();
    return added;
  }, []);

  const installAllNuvioRepos = useCallback((): InstalledNuvioRepo[] => {
    const all = nuvioService.installAllDirectoryRepos();
    setNuvioRepos(all);
    streamProviderService.clearCache();
    return all;
  }, []);

  const toggleNuvioRepo = useCallback((repoId: string, enabled: boolean) => {
    const updated = nuvioService.toggleRepoEnabled(repoId, enabled);
    setNuvioRepos(updated);
    streamProviderService.clearCache();
  }, []);

  const removeNuvioRepo = useCallback((repoId: string) => {
    const updated = nuvioService.removeRepo(repoId);
    setNuvioRepos(updated);
    streamProviderService.clearCache();
  }, []);

  // CloudStream actions
  const addCloudStreamRepo = useCallback(async (urlOrShortcode: string): Promise<CloudStreamRepository> => {
    const added = await cloudStreamRepoService.addRepository(urlOrShortcode);
    setCloudStreamRepos(cloudStreamRepoService.getRepositories());
    streamProviderService.clearCache();
    return added;
  }, []);

  const installAllCloudStreamRepos = useCallback(async (): Promise<CloudStreamRepository[]> => {
    const all = await cloudStreamRepoService.installAllDirectoryRepos();
    setCloudStreamRepos(cloudStreamRepoService.getRepositories());
    streamProviderService.clearCache();
    return all;
  }, []);

  const removeCloudStreamRepo = useCallback((repoId: string) => {
    cloudStreamRepoService.removeRepository(repoId);
    setCloudStreamRepos(cloudStreamRepoService.getRepositories());
    streamProviderService.clearCache();
  }, []);

  const toggleCloudStreamProvider = useCallback((repoId: string, providerId: string) => {
    cloudStreamRepoService.toggleProviderDownload(repoId, providerId);
    setCloudStreamRepos(cloudStreamRepoService.getRepositories());
    streamProviderService.clearCache();
  }, []);

  const downloadAllInCloudStreamRepo = useCallback((repoId: string) => {
    cloudStreamRepoService.downloadAllInRepo(repoId);
    setCloudStreamRepos(cloudStreamRepoService.getRepositories());
    streamProviderService.clearCache();
  }, []);

  const removeAllInCloudStreamRepo = useCallback((repoId: string) => {
    cloudStreamRepoService.removeAllInRepo(repoId);
    setCloudStreamRepos(cloudStreamRepoService.getRepositories());
    streamProviderService.clearCache();
  }, []);

  // Smart auto-detecting installer for Nuvio, Stremio, and CloudStream URLs / shortcodes
  const installByInput = useCallback(
    async (rawInput: string): Promise<UnifiedInstallResult> => {
      const raw = rawInput.trim();
      const lower = raw.toLowerCase();

      // 1. Directory website / bulk keywords
      if (lower.includes('nuvioplugin.com') || lower === 'nuvio-all' || lower === 'nuvio') {
        const allNuvio = installAllNuvioRepos();
        return {
          kind: 'nuvio',
          message: `Installed all ${allNuvio.length} Nuvio repositories from nuvioplugin.com!`,
        };
      }

      if (
        lower === 'https://stremio-addons.net' ||
        lower === 'https://stremio-addons.net/' ||
        lower === 'http://stremio-addons.net/' ||
        lower === 'stremio-addons.net'
      ) {
        const count = await installPopularStremioPack();
        return {
          kind: 'stremio',
          message: `Installed ${count} live stream add-ons from stremio-addons.net!`,
        };
      }

      if (lower === 'all' || lower === '500' || lower.includes('cloudstreamrepo.com')) {
        const allCs = await installAllCloudStreamRepos();
        const total = allCs.reduce((sum, r) => sum + r.totalCount, 0);
        return {
          kind: 'cloudstream',
          message: `Installed all ${allCs.length} CloudStream repositories (${total} plugins)!`,
        };
      }

      // 2. Exact directory matches
      const matchedNuvio = NUVIO_PLUGIN_REPOS.find(
        (r) =>
          r.manifestUrl.toLowerCase() === lower ||
          r.name.toLowerCase() === lower ||
          r.author.toLowerCase() === lower
      );
      if (matchedNuvio) {
        const installedRepo = await installCustomNuvioRepo(matchedNuvio.manifestUrl);
        return {
          kind: 'nuvio',
          message: `Installed Nuvio repository: ${installedRepo.name} (${installedRepo.plugins.length} plugins)`,
        };
      }

      const matchedStremioDir = STREMIO_ADDONS_NET_DIRECTORY.find(
        (a) =>
          lower.includes(`/addons/${a.slug.toLowerCase()}`) ||
          a.manifestUrl.toLowerCase() === lower ||
          a.slug.toLowerCase() === lower
      );
      if (matchedStremioDir || lower.startsWith('stremio://')) {
        const addon = await stremioAddonService.fetchManifest(
          matchedStremioDir ? matchedStremioDir.manifestUrl : raw,
          matchedStremioDir?.name
        );
        addStremioAddon(addon);
        return {
          kind: 'stremio',
          message: `Installed Stremio Add-on: ${addon.name}`,
        };
      }

      const matchedCloudStreamDir = cloudStreamRepoService
        .getAllDirectoryRepos()
        .find(
          (r) =>
            r.id.toLowerCase() === lower ||
            r.directInstall.toLowerCase() === lower ||
            r.shortcodes?.some((sc) => sc.toLowerCase() === lower)
        );
      if (matchedCloudStreamDir) {
        const addedRepo = await addCloudStreamRepo(raw);
        return {
          kind: 'cloudstream',
          message: `Installed CloudStream repo: ${addedRepo.name} (${addedRepo.totalCount} plugins)`,
        };
      }

      // 3. True JSON payload inspection for arbitrary URLs
      if (lower.startsWith('http://') || lower.startsWith('https://')) {
        const candidateUrl =
          lower.endsWith('.json') || lower.includes('manifest.json')
            ? raw
            : `${raw.replace(/\/+$/, '')}/manifest.json`;

        const inspectJson = async (target: string): Promise<Record<string, unknown> | null> => {
          try {
            const controller = new AbortController();
            const timer = window.setTimeout(() => controller.abort(), 7000);
            const res = await fetch(`/api/proxy?url=${encodeURIComponent(target)}`, {
              signal: controller.signal,
            });
            window.clearTimeout(timer);
            if (!res.ok) return null;
            const txt = await res.text();
            if (!txt.trim().startsWith('{')) return null;
            return JSON.parse(txt) as Record<string, unknown>;
          } catch {
            return null;
          }
        };

        const payload = (await inspectJson(raw)) || (candidateUrl !== raw ? await inspectJson(candidateUrl) : null);
        if (payload) {
          // Nuvio manifest has `scrapers` array (or `providers` with filename/script URL)
          if (Array.isArray(payload.scrapers)) {
            const installedRepo = await installCustomNuvioRepo(raw);
            return {
              kind: 'nuvio',
              message: `Installed Nuvio repository: ${installedRepo.name} (${installedRepo.plugins.length} scrapers)`,
            };
          }
          // Stremio manifest has `id` + (`resources` or `types` or `catalogs`)
          if (
            typeof payload.id === 'string' &&
            (Array.isArray(payload.resources) ||
              Array.isArray(payload.types) ||
              Array.isArray(payload.catalogs))
          ) {
            const addon = await stremioAddonService.fetchManifest(raw);
            addStremioAddon(addon);
            return {
              kind: 'stremio',
              message: `Installed Stremio Add-on: ${addon.name}`,
            };
          }
          // CloudStream repo has `pluginLists` or `extensions`
          if (Array.isArray(payload.pluginLists) || Array.isArray(payload.extensions)) {
            const addedRepo = await addCloudStreamRepo(raw);
            return {
              kind: 'cloudstream',
              message: `Installed CloudStream repo: ${addedRepo.name} (${addedRepo.totalCount} plugins)`,
            };
          }
        }

        // URL pattern fallback if JSON inspection didn't match an explicit schema
        if (/manifest\.json(\?.*)?$/i.test(lower)) {
          const addon = await stremioAddonService.fetchManifest(raw);
          addStremioAddon(addon);
          return {
            kind: 'stremio',
            message: `Installed Stremio Add-on: ${addon.name}`,
          };
        }
      }

      // 4. Default CloudStream repository / shortcode fallback
      const added = await addCloudStreamRepo(raw);
      return {
        kind: 'cloudstream',
        message: `Installed: ${added.name} (${added.providers.length} plugins)`,
      };
    },
    [
      installAllNuvioRepos,
      installPopularStremioPack,
      installAllCloudStreamRepos,
      installCustomNuvioRepo,
      addStremioAddon,
      addCloudStreamRepo,
    ]
  );

  // Unified live updater for Nuvio repos, Stremio add-ons, and CloudStream repos
  const updateAllAddonsAndRepos = useCallback(async () => {
    setIsUpdatingAddons(true);
    try {
      const [refreshedNuvio, refreshedStremio, refreshedCloudStream] = await Promise.all([
        nuvioService.refreshInstalledRepos(),
        stremioAddonService.refreshAllAddons(storageService.getStremioAddons()),
        cloudStreamRepoService.refreshAllRepositories(),
      ]);
      storageService.saveStremioAddons(refreshedStremio);
      setNuvioRepos(refreshedNuvio);
      setStremioAddons(refreshedStremio);
      setCloudStreamRepos(refreshedCloudStream);
      streamProviderService.clearCache();
      setCatalogRefreshTick((t) => t + 1);
      return {
        nuvioCount: refreshedNuvio.length,
        stremioCount: refreshedStremio.length,
        cloudStreamCount: refreshedCloudStream.length,
      };
    } finally {
      setIsUpdatingAddons(false);
    }
  }, []);

  const [favoriteChannelIds, setFavoriteChannelIds] = useState<string[]>(() => {
    try {
      const raw = localStorage.getItem('kinostream_favorite_channels');
      return raw ? (JSON.parse(raw) as string[]) : [];
    } catch {
      return [];
    }
  });

  const [liveChannels, setLiveChannels] = useState<LiveChannel[]>([]);
  const [liveErrors, setLiveErrors] = useState<Record<string, string>>({});
  const [liveLoading, setLiveLoading] = useState(false);
  const [liveLoadedOnce, setLiveLoadedOnce] = useState(false);
  const [channelHealthMap, setChannelHealthMap] = useState<Record<string, boolean>>({});
  const [themeColor, setThemeColorState] = useState<ThemeColor>(() => storageService.getThemeColor());
  const [offlineDownloads, setOfflineDownloads] = useState<OfflineDownloadItem[]>([]);

  useEffect(() => {
    void offlineDownloadService.reconcileInterruptedDownloads().then(setOfflineDownloads);
    return offlineDownloadService.subscribe(setOfflineDownloads);
  }, []);

  const healthCheckRunIdRef = React.useRef(0);

  const checkAllProvidersHealth = useCallback(
    async (options?: { includeDirectory?: boolean; force?: boolean }): Promise<ProviderHealthSummary | null> => {
      if (isCheckingProviders && !options?.force) {
        return null;
      }
      const runId = ++healthCheckRunIdRef.current;
      setIsCheckingProviders(true);
      setProviderCheckError(null);

      const normalizeUrl = (raw: string) =>
        (raw || '').trim().replace(/^stremio:\/\//i, 'https://').replace(/\/+$/, '').toLowerCase();

      const targets: Array<{
        key: string;
        kind: 'stremio' | 'nuvio' | 'cloudstream' | 'core';
        url: string;
        name: string;
      }> = [];

      // 1. Core built-in providers (Hindi & Indian prioritized first)
      const coreProviders = [
        { key: 'core:plaviohd', url: 'https://hd.plavio.site/%7B%22hi%22%3A%22on%22%2C%22multi%22%3A%22on%22%2C%22en%22%3A%22on%22%7D/manifest.json', name: 'PlavioHD (Hindi)' },
        { key: 'core:desiflix', url: 'https://manifest.desitvhub.eu.org/manifest.json', name: 'DesiFlix (Hindi Direct MP4)' },
        { key: 'core:hdhub', url: 'https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json', name: 'HdHub Multi-Audio (Hindi)' },
        { key: 'core:cncverse', url: 'https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json', name: 'CNCVerse Bridge (Hindi OTT)' },
        { key: 'core:bollywood', url: 'https://bollywood-streams.onrender.com/manifest.json', name: 'Bollywood Streams (Hindi)' },
        { key: 'core:raghav', url: 'https://raghav-sources.freedomgamingyt-c35.workers.dev/manifest.json', name: 'Raghav Sources (Anime & Series)' },
        { key: 'core:nuvio', url: 'https://raw.githubusercontent.com/SA7ANI/cb-providers/refs/heads/main/manifest.json', name: 'Nuvio Hindi & Direct Scraper' },
        { key: 'core:cloudstream', url: 'https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/refs/heads/builds/repo.json', name: 'CloudStream Plugins (Hindi)' },
        { key: 'core:bengali_serials', url: '/api/bengali/catalog', name: 'Zee Bangla & Bengali Serials' },
        { key: 'core:torrentio', url: 'https://torrentio.strem.fun/providers=yts,eztv,rarbg,1337x,thepiratebay,kickasstorrents,torrentgalaxy,magnetdl|language=hindi|sort=seeders/manifest.json', name: 'Torrentio (Hindi & Multi P2P)' },
        { key: 'core:meteor', url: 'https://meteorfortheweebs.midnightignite.me/stremio/manifest.json', name: 'Meteor P2P Add-on' },
        { key: 'core:torrentsdb', url: 'https://torrentsdb.com/manifest.json', name: 'TorrentsDB Indexer' },
        { key: 'core:pipe', url: 'https://pipe.boringways.workers.dev/manifest.json', name: 'Pipe Streams Add-on' },
        { key: 'core:peerflix', url: 'https://peerflix.mov/manifest.json', name: 'Peerflix Add-on' },
        { key: 'core:cinemeta', url: 'https://v3-cinemeta.strem.io/manifest.json', name: 'Cinemeta Catalog' },
        { key: 'core:opensubtitles', url: 'https://opensubtitles-v3.strem.io/manifest.json', name: 'OpenSubtitles v3' },
      ];
      for (const cp of coreProviders) {
        targets.push({ key: cp.key, kind: 'core', url: cp.url, name: cp.name });
      }

      // 2. Nuvio repositories (installed + directory)
      const seenNuvio = new Set<string>();
      for (const repo of nuvioRepos) {
        const k = `nuvio:${normalizeUrl(repo.manifestUrl)}`;
        if (!seenNuvio.has(k)) {
          seenNuvio.add(k);
          targets.push({ key: k, kind: 'nuvio', url: repo.manifestUrl, name: repo.name });
        }
      }
      for (const dirRepo of NUVIO_PLUGIN_REPOS) {
        const k = `nuvio:${normalizeUrl(dirRepo.manifestUrl)}`;
        if (!seenNuvio.has(k)) {
          seenNuvio.add(k);
          targets.push({ key: k, kind: 'nuvio', url: dirRepo.manifestUrl, name: dirRepo.name });
        }
      }

      // 3. Stremio add-ons (all installed + optional directory add-ons)
      const seenStremio = new Set<string>();
      for (const addon of stremioAddons) {
        const k = `stremio:${normalizeUrl(addon.manifestUrl)}`;
        if (!seenStremio.has(k)) {
          seenStremio.add(k);
          targets.push({ key: k, kind: 'stremio', url: addon.manifestUrl, name: addon.name });
        }
      }
      if (options?.includeDirectory) {
        for (const dirAddon of STREMIO_ADDONS_NET_DIRECTORY) {
          const k = `stremio:${normalizeUrl(dirAddon.manifestUrl)}`;
          if (!seenStremio.has(k)) {
            seenStremio.add(k);
            targets.push({ key: k, kind: 'stremio', url: dirAddon.manifestUrl, name: dirAddon.name });
          }
        }
      }

      // 4. CloudStream repositories (with remote repoUrl)
      for (const csRepo of cloudStreamRepos) {
        if (csRepo.url && (csRepo.url.startsWith('http://') || csRepo.url.startsWith('https://'))) {
          targets.push({
            key: `cloudstream:${csRepo.id}`,
            kind: 'cloudstream',
            url: csRepo.url,
            name: csRepo.name,
          });
        }
      }

      const previousSnapshot = { ...providerHealthMap };

      // Mark all targets checking in UI immediately
      setProviderHealthMap((prev) => {
        const next = { ...prev };
        for (const t of targets) {
          next[t.key] = { status: 'checking' };
        }
        return next;
      });

      try {
        const res = await nuvioService.checkAllProvidersHealth(targets, (chunkResults) => {
          if (healthCheckRunIdRef.current !== runId) return;
          setProviderHealthMap((prev) => ({
            ...prev,
            ...chunkResults,
          }));
        });
        if (healthCheckRunIdRef.current !== runId) return null;

        if (res.transportFailed && res.summary.online === 0 && res.summary.degraded === 0) {
          setProviderCheckError(
            res.errorMessage || 'Health check service could not be reached. Please retry in a moment.'
          );
          setProviderHealthMap(previousSnapshot);
          return null;
        }

        setProviderHealthMap((prev) => {
          const next = { ...prev };
          for (const [k, v] of Object.entries(res.results)) {
            next[k] = v;
          }
          return next;
        });
        const summary: ProviderHealthSummary = {
          total: res.summary.total,
          online: res.summary.online,
          degraded: res.summary.degraded,
          offline: res.summary.offline,
          checkedAt: res.checkedAt,
        };
        setProviderHealthSummary(summary);
        return summary;
      } catch (err) {
        if (healthCheckRunIdRef.current !== runId) return null;
        const msg = err instanceof Error ? err.message : 'Unable to complete provider health check.';
        setProviderCheckError(msg);
        setProviderHealthMap(previousSnapshot);
        return null;
      } finally {
        if (healthCheckRunIdRef.current === runId) {
          setIsCheckingProviders(false);
        }
      }
    },
    [nuvioRepos, stremioAddons, cloudStreamRepos, isCheckingProviders, providerHealthMap]
  );

  const setThemeColor = useCallback((color: ThemeColor) => {
    storageService.setThemeColor(color);
    setThemeColorState(color);
  }, []);

  const markChannelHealth = useCallback((channelId: string, playable: boolean) => {
    setChannelHealthMap((prev) =>
      prev[channelId] === playable ? prev : { ...prev, [channelId]: playable }
    );
  }, []);

  const mergeChannelHealth = useCallback((batch: Record<string, boolean>) => {
    setChannelHealthMap((prev) => ({ ...prev, ...batch }));
  }, []);

  const lastLoadedLiveAddonsSigRef = useRef<string | null>(null);
  const liveChannelsCountRef = useRef<number>(0);
  useEffect(() => {
    liveChannelsCountRef.current = liveChannels.length;
  }, [liveChannels.length]);

  const loadLiveChannels = useCallback(async (addonsToLoad: StremioAddonConfig[]) => {
    setLiveLoading(true);
    try {
      const res = await liveTvAddonService.loadChannelsFromBuiltInAndStremio(addonsToLoad);

      const seenCompositeKeys = new Set<string>();
      const combined: LiveChannel[] = [];
      for (const ch of res.channels) {
        const compositeKey = `${(ch.name || '').toLowerCase().trim()}::${(ch.streamUrl || '').trim()}`;
        if (!seenCompositeKeys.has(compositeKey)) {
          seenCompositeKeys.add(compositeKey);
          combined.push(ch);
        }
      }

      setLiveChannels(combined);
      setLiveErrors(res.errors);
      setLiveLoadedOnce(true);
    } finally {
      setLiveLoading(false);
    }
  }, []);

  const enabledLiveAddonsSig = useMemo(
    () =>
      stremioAddons
        .filter((a) => a.enabled && liveTvAddonService.buildUnifiedLiveSources([a]).length > 0 && a.manifestUrl)
        .map((a) => `${a.id}|${a.manifestUrl}`)
        .sort()
        .join(';;'),
    [stremioAddons]
  );

  useEffect(() => {
    const alreadyLoadedThisSig =
      lastLoadedLiveAddonsSigRef.current === enabledLiveAddonsSig && liveChannelsCountRef.current > 0;
    if (alreadyLoadedThisSig) {
      return;
    }

    const runLoad = () => {
      lastLoadedLiveAddonsSigRef.current = enabledLiveAddonsSig;
      void loadLiveChannels(stremioAddons);
    };

    if (activeTab === 'live' || lastLoadedLiveAddonsSigRef.current !== null) {
      runLoad();
      return;
    }

    // Lazy defer: never block initial home screen interactions with heavy M3U parsing
    const idleWindow = window as Window & {
      requestIdleCallback?: (cb: () => void, opts?: { timeout: number }) => number;
      cancelIdleCallback?: (id: number) => void;
    };

    if (typeof idleWindow.requestIdleCallback === 'function') {
      const handle = idleWindow.requestIdleCallback(runLoad, { timeout: 8000 });
      return () => idleWindow.cancelIdleCallback?.(handle);
    }

    const timer = window.setTimeout(runLoad, 6000);
    return () => window.clearTimeout(timer);
  }, [activeTab, enabledLiveAddonsSig, stremioAddons, loadLiveChannels]);

  const refreshLiveChannels = useCallback(
    async (_forceRefresh = true) => {
      const latestAddons = storageService.getStremioAddons();
      lastLoadedLiveAddonsSigRef.current = latestAddons
        .filter((a) => a.enabled && liveTvAddonService.buildUnifiedLiveSources([a]).length > 0 && a.manifestUrl)
        .map((a) => `${a.id}|${a.manifestUrl}`)
        .sort()
        .join(';;');
      await loadLiveChannels(latestAddons);
    },
    [loadLiveChannels]
  );

  const openLibrarySection = useCallback((subTab: LibrarySubTab) => {
    setLibrarySubTab(subTab);
    setActiveTab('library');
  }, []);

  const openMediaDetails = useCallback(
    (id: number, mediaType: MediaType, seedItem?: MediaItem) => {
      setSelectedMedia({ id, mediaType, seedItem });
    },
    []
  );

  const closeMediaDetails = useCallback(() => {
    setSelectedMedia(null);
  }, []);

  const startPlayback = useCallback((session: PlayerSession) => {
    setPlayerSession(session);
  }, []);

  const closePlayback = useCallback(() => {
    setPlayerSession(null);
  }, []);

  const updateTmdbApiKey = useCallback((key: string) => {
    storageService.setTmdbApiKey(key);
    setTmdbApiKey(key.trim());
    setCatalogRefreshTick((t) => t + 1);
  }, []);

  const updateDejavuApiUrl = useCallback((url: string) => {
    storageService.setDejavuApiUrl(url);
    setDejavuApiUrl(url.trim().replace(/\/+$/, ''));
    setCatalogRefreshTick((t) => t + 1);
  }, []);

  const triggerCatalogRefresh = useCallback(() => {
    setCatalogRefreshTick((t) => t + 1);
  }, []);

  const isInWatchlist = useCallback(
    (id: number, mediaType: MediaType) =>
      watchlist.some((item) => item.id === id && item.mediaType === mediaType),
    [watchlist]
  );

  const toggleWatchlist = useCallback((item: MediaItem) => {
    setWatchlist((prev) => {
      const exists = prev.some(
        (existing) => existing.id === item.id && existing.mediaType === item.mediaType
      );
      const next = exists
        ? prev.filter(
            (existing) => !(existing.id === item.id && existing.mediaType === item.mediaType)
          )
        : [item, ...prev];
      storageService.saveWatchlist(next);
      return next;
    });
  }, []);

  const toggleFavoriteChannel = useCallback((channelId: string) => {
    setFavoriteChannelIds((prev) => {
      const next = prev.includes(channelId)
        ? prev.filter((id) => id !== channelId)
        : [...prev, channelId];
      localStorage.setItem('kinostream_favorite_channels', JSON.stringify(next));
      return next;
    });
  }, []);

  const saveWatchProgress = useCallback((item: WatchProgressItem) => {
    const next = storageService.upsertContinueWatching(item);
    setContinueWatching(next);
  }, []);

  const removeWatchProgress = useCallback((key: string) => {
    const next = storageService.removeContinueWatching(key);
    setContinueWatching(next);
  }, []);

  const clearWatchHistory = useCallback(() => {
    storageService.clearContinueWatching();
    setContinueWatching([]);
  }, []);

  const saveJsonEndpoints = useCallback((endpoints: JsonStreamEndpoint[]) => {
    storageService.saveJsonEndpoints(endpoints);
    setJsonEndpoints(endpoints);
  }, []);

  const contextValue = useMemo<AppContextValue>(
    () => ({
      activeTab,
      setActiveTab,
      librarySubTab,
      setLibrarySubTab,
      openLibrarySection,
      selectedMedia,
      openMediaDetails,
      closeMediaDetails,
      playerSession,
      startPlayback,
      closePlayback,
      serverPickerTarget,
      openServerPicker,
      closeServerPicker,
      showLogin,
      openLogin,
      closeLogin,
      tmdbApiKey,
      updateTmdbApiKey,
      dejavuApiUrl,
      updateDejavuApiUrl,
      catalogRefreshTick,
      triggerCatalogRefresh,
      watchlist,
      isInWatchlist,
      toggleWatchlist,
      continueWatching,
      saveWatchProgress,
      removeWatchProgress,
      clearWatchHistory,
      jsonEndpoints,
      saveJsonEndpoints,
      stremioAddons,
      saveStremioAddons,
      addStremioAddon,
      removeStremioAddon,
      toggleStremioAddon,
      installStremioDirectoryItem,
      installPopularStremioPack,
      nuvioRepos,
      installNuvioDirectoryRepo,
      installCustomNuvioRepo,
      installAllNuvioRepos,
      toggleNuvioRepo,
      removeNuvioRepo,
      cloudStreamRepos,
      addCloudStreamRepo,
      installAllCloudStreamRepos,
      removeCloudStreamRepo,
      toggleCloudStreamProvider,
      downloadAllInCloudStreamRepo,
      removeAllInCloudStreamRepo,
      installByInput,
      isUpdatingAddons,
      updateAllAddonsAndRepos,
      providerHealthMap,
      isCheckingProviders,
      providerCheckError,
      providerHealthSummary,
      checkAllProvidersHealth,
      liveChannels,
      liveErrors,
      liveLoading,
      refreshLiveChannels,
      favoriteChannelIds,
      toggleFavoriteChannel,
      channelHealthMap,
      markChannelHealth,
      mergeChannelHealth,
      themeColor,
      setThemeColor,
      offlineDownloads,
      cinematicIntroTarget,
      cancelCinematicIntro,
    }),
    [
      activeTab,
      librarySubTab,
      openLibrarySection,
      selectedMedia,
      openMediaDetails,
      closeMediaDetails,
      playerSession,
      startPlayback,
      closePlayback,
      serverPickerTarget,
      openServerPicker,
      closeServerPicker,
      showLogin,
      openLogin,
      closeLogin,
      tmdbApiKey,
      updateTmdbApiKey,
      dejavuApiUrl,
      updateDejavuApiUrl,
      catalogRefreshTick,
      triggerCatalogRefresh,
      watchlist,
      isInWatchlist,
      toggleWatchlist,
      continueWatching,
      saveWatchProgress,
      removeWatchProgress,
      clearWatchHistory,
      jsonEndpoints,
      saveJsonEndpoints,
      stremioAddons,
      saveStremioAddons,
      addStremioAddon,
      removeStremioAddon,
      toggleStremioAddon,
      installStremioDirectoryItem,
      installPopularStremioPack,
      nuvioRepos,
      installNuvioDirectoryRepo,
      installCustomNuvioRepo,
      installAllNuvioRepos,
      toggleNuvioRepo,
      removeNuvioRepo,
      cloudStreamRepos,
      addCloudStreamRepo,
      installAllCloudStreamRepos,
      removeCloudStreamRepo,
      toggleCloudStreamProvider,
      downloadAllInCloudStreamRepo,
      removeAllInCloudStreamRepo,
      installByInput,
      isUpdatingAddons,
      updateAllAddonsAndRepos,
      providerHealthMap,
      isCheckingProviders,
      providerCheckError,
      providerHealthSummary,
      checkAllProvidersHealth,
      liveChannels,
      liveErrors,
      liveLoading,
      refreshLiveChannels,
      favoriteChannelIds,
      toggleFavoriteChannel,
      channelHealthMap,
      markChannelHealth,
      mergeChannelHealth,
      themeColor,
      setThemeColor,
      offlineDownloads,
      cinematicIntroTarget,
      cancelCinematicIntro,
    ]
  );

  const watchlistKeys = useMemo(
    () => new Set(watchlist.map((w) => `${w.mediaType}:${w.id}`)),
    [watchlist]
  );

  const cardActionsValue = useMemo<CardActionsContextValue>(
    () => ({
      openMediaDetails,
      openServerPicker,
      toggleWatchlist,
      watchlistKeys,
      themeColor,
    }),
    [openMediaDetails, openServerPicker, toggleWatchlist, watchlistKeys, themeColor]
  );

  return (
    <AppContext.Provider value={contextValue}>
      <CardActionsContext.Provider value={cardActionsValue}>
        {children}
      </CardActionsContext.Provider>
    </AppContext.Provider>
  );
};

export function useAppState(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) {
    throw new Error('useAppState must be used within AppProvider');
  }
  return ctx;
}

export function useCardActions(): CardActionsContextValue {
  const ctx = useContext(CardActionsContext);
  if (!ctx) {
    throw new Error('useCardActions must be used within AppProvider');
  }
  return ctx;
}
