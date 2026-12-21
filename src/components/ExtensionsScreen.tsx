import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  Activity,
  ArrowLeft,
  Boxes,
  CheckCircle2,
  Download,
  Film,
  Folder,
  Globe,
  Plus,
  Power,
  Radio,
  RefreshCw,
  Search,
  Sparkles,
  Trash2,
  Tv,
  Zap,
} from 'lucide-react';
import { motion, AnimatePresence } from 'motion/react';
import {
  NUVIO_PLUGIN_REPOS,
  NuvioDirectoryRepo,
  PdfAlternativeEntry,
  STREMIO_ADDONS_NET_DIRECTORY,
  STREAMING_ALTERNATIVES_DIRECTORY,
  StremioNetDirectoryAddon,
} from '../data/nuvioAndStremioCatalog';
import {
  LiveSourceProbeResult,
  liveTvAddonService,
  UnifiedLiveSource,
} from '../services/liveTvAddonService';
import { InstalledNuvioRepo, nuvioService } from '../services/nuvioService';
import { storageService } from '../services/storageService';
import { normalizeStremioUrlKey } from '../services/stremioAddonService';
import { ProviderHealthEntry, useAppState } from '../state/AppContext';
import {
  CloudStreamRepository,
  CustomBridgeServer,
  CustomBridgeType,
  StremioAddonConfig,
} from '../types/media';
import { resolveApiUrl } from '../utils/apiBase';

type DirectoryTab = 'cloudstream' | 'nuvio' | 'stremio' | 'live' | 'directory';
type StremioCategoryTab =
  | 'All'
  | 'Streams'
  | 'Hindi & Regional'
  | 'Anime'
  | 'Live TV & Sports'
  | 'Music'
  | 'Subtitles'
  | 'Catalogs';

export const ExtensionsScreen: React.FC = React.memo(() => {
  const {
    stremioAddons,
    addStremioAddon,
    removeStremioAddon,
    toggleStremioAddon,
    installStremioDirectoryItem,
    installPopularStremioPack,
    nuvioRepos: installedNuvioRepos,
    installNuvioDirectoryRepo,
    installAllNuvioRepos,
    toggleNuvioRepo,
    removeNuvioRepo,
    cloudStreamRepos: repositories,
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
  } = useAppState();

  const [directoryTab, setDirectoryTab] = useState<DirectoryTab>('cloudstream');

  // Unified Live TV Sources tab state
  const [liveProbeMap, setLiveProbeMap] = useState<Record<string, LiveSourceProbeResult>>({});
  const [isProbingAllLive, setIsProbingAllLive] = useState(false);
  const [showLiveAddForm, setShowLiveAddForm] = useState(false);
  const [liveSourceName, setLiveSourceName] = useState('');
  const [liveSourceInput, setLiveSourceInput] = useState('');
  const [isAddingLiveSource, setIsAddingLiveSource] = useState(false);
  const [liveFormError, setLiveFormError] = useState<string | null>(null);

  const [selectedRepoId, setSelectedRepoId] = useState<string | null>(null);
  const [categoryTab, setCategoryTab] = useState<
    'All' | 'Hindi' | 'Series' | 'Movies' | 'Anime' | 'Livestream' | 'Others'
  >('All');

  const [selectedNuvioRepoId, setSelectedNuvioRepoId] = useState<string | null>(null);

  const [stremioCategory, setStremioCategory] = useState<StremioCategoryTab>('All');
  const [installingAddonSlug, setInstallingAddonSlug] = useState<string | null>(null);

  const [searchQuery, setSearchQuery] = useState('');
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [repoInputUrl, setRepoInputUrl] = useState('');
  const [isAddingRepo, setIsAddingRepo] = useState(false);
  const [addError, setAddError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);
  const [nuvioPluginHealth, setNuvioPluginHealth] = useState<Record<string, 'ok' | 'error'>>({});
  const [checkingNuvioScrapers, setCheckingNuvioScrapers] = useState(false);
  const [nuvioScraperError, setNuvioScraperError] = useState<string | null>(null);

  // Providers (46) & Self-Hosted Bridge state
  const [directoryCategory, setDirectoryCategory] = useState<
    'All' | PdfAlternativeEntry['category']
  >('All');
  const [customBridges, setCustomBridges] = useState<CustomBridgeServer[]>(() =>
    storageService.getCustomBridgeServers()
  );
  const [bridgeType, setBridgeType] = useState<CustomBridgeType>('prowlarr');
  const [bridgeName, setBridgeName] = useState('');
  const [bridgeBaseUrl, setBridgeBaseUrl] = useState('');
  const [bridgeApiKey, setBridgeApiKey] = useState('');
  const [bridgeUsername, setBridgeUsername] = useState('');
  const [bridgePassword, setBridgePassword] = useState('');
  const [bridgeBusy, setBridgeBusy] = useState(false);
  const [bridgeStatus, setBridgeStatus] = useState<{ ok: boolean; msg: string } | null>(null);

  const hasAutoPingedRef = useRef(false);

  useEffect(() => {
    if (
      !hasAutoPingedRef.current &&
      !providerHealthSummary &&
      Object.keys(providerHealthMap).length < 30 &&
      !isCheckingProviders
    ) {
      hasAutoPingedRef.current = true;
      void checkAllProvidersHealth({ includeDirectory: true });
    }
  }, [providerHealthMap, providerHealthSummary, isCheckingProviders, checkAllProvidersHealth]);

  const notify = (msg: string) => {
    setSuccessMsg(msg);
    setTimeout(() => setSuccessMsg(null), 5000);
  };

  const renderProviderStatusPill = (entry?: ProviderHealthEntry) => {
    if (!entry) return null;
    if (entry.status === 'checking') {
      return (
        <span className="px-2 py-0.5 rounded-full bg-amber-500/15 text-amber-300 border border-amber-500/30 text-[10px] font-medium inline-flex items-center gap-1 shrink-0">
          <span className="h-1.5 w-1.5 rounded-full bg-amber-400 animate-pulse" />
          Checking...
        </span>
      );
    }
    const isDegraded =
      entry.status === 'degraded' ||
      (entry.status === 'online' && typeof entry.latency === 'number' && entry.latency >= 2500);
    if (entry.status === 'online' || isDegraded) {
      return (
        <span
          title={entry.detail || (isDegraded ? 'Degraded response' : 'Endpoint healthy')}
          className={`px-2 py-0.5 rounded-full text-[10px] font-semibold inline-flex items-center gap-1 shrink-0 border ${
            isDegraded
              ? 'bg-amber-500/15 text-amber-300 border-amber-500/30'
              : 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30'
          }`}
        >
          <span
            className={`h-1.5 w-1.5 rounded-full ${isDegraded ? 'bg-amber-400' : 'bg-emerald-400'}`}
          />
          {isDegraded ? 'Degraded' : 'Online'}
          {typeof entry.latency === 'number' && entry.latency > 0 ? ` (${entry.latency}ms)` : ''}
        </span>
      );
    }
    return (
      <span
        title={entry.detail || 'Endpoint unreachable'}
        className="px-2 py-0.5 rounded-full bg-red-500/15 text-red-300 border border-red-500/30 text-[10px] font-semibold inline-flex items-center gap-1 shrink-0"
      >
        <span className="h-1.5 w-1.5 rounded-full bg-red-400" />
        Offline{entry.detail ? ` · ${entry.detail}` : ''}
      </span>
    );
  };

  const handleCheckAllProviders = async () => {
    const summary = await checkAllProvidersHealth({ includeDirectory: true, force: true });
    if (summary) {
      notify(
        `Monitor complete: ${summary.online} online, ${summary.degraded} degraded, ${summary.offline} offline.`
      );
    }
  };

  const handleCheckNuvioScrapers = async (manifestUrl: string) => {
    setCheckingNuvioScrapers(true);
    setNuvioScraperError(null);
    try {
      const map = await nuvioService.runHealthCheck(manifestUrl);
      const entries = Object.values(map);
      if (entries.length === 0) {
        setNuvioScraperError('Could not check scrapers for this repository right now.');
      } else {
        setNuvioPluginHealth((prev) => ({ ...prev, ...map }));
        const workingCount = entries.filter((s) => s === 'ok').length;
        notify(`Checked ${entries.length} scrapers: ${workingCount} working, ${entries.length - workingCount} offline.`);
      }
    } catch {
      setNuvioScraperError('Network timeout while testing individual scrapers.');
    } finally {
      setCheckingNuvioScrapers(false);
    }
  };

  const selectedRepo: CloudStreamRepository | null = useMemo(
    () => (selectedRepoId ? repositories.find((r) => r.id === selectedRepoId) || null : null),
    [selectedRepoId, repositories]
  );

  // Universal Add Repository / Addon handler using AppContext JSON auto-detection
  const handleAddRepoSubmit = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    const raw = repoInputUrl.trim();
    if (!raw) return;
    setIsAddingRepo(true);
    setAddError(null);
    setSuccessMsg(null);

    try {
      const result = await installByInput(raw);
      setDirectoryTab(result.kind);
      setRepoInputUrl('');
      setIsAddModalOpen(false);
      notify(result.message);
      void checkAllProvidersHealth({ includeDirectory: true });
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Failed to add repository or addon.';
      setAddError(msg);
    } finally {
      setIsAddingRepo(false);
    }
  };

  const handleUpdateAll = async () => {
    setAddError(null);
    try {
      const counts = await updateAllAddonsAndRepos();
      notify(
        `Updated live manifests: ${counts.nuvioCount} Nuvio repos, ${counts.stremioCount} Stremio add-ons & ${counts.cloudStreamCount} CloudStream repos.`
      );
    } catch {
      notify('Refreshed available repositories and cleared stream caches.');
    }
  };

  // CloudStream actions
  const handleInstallAllCloudStreamRepos = async () => {
    setIsAddingRepo(true);
    try {
      const all = await installAllCloudStreamRepos();
      const total = all.reduce((acc, r) => acc + r.totalCount, 0);
      notify(`Installed all ${all.length} CloudStream repositories (${total} plugins)!`);
    } catch {
      setAddError('Failed to install all repositories');
    } finally {
      setIsAddingRepo(false);
    }
  };

  const handleRemoveRepo = (repoId: string, e: React.MouseEvent) => {
    e.stopPropagation();
    removeCloudStreamRepo(repoId);
    if (selectedRepoId === repoId) setSelectedRepoId(null);
  };

  // Nuvio actions
  const handleInstallAllNuvio = () => {
    const all = installAllNuvioRepos();
    const totalPlugins = all.reduce((sum, r) => sum + r.plugins.length, 0);
    notify(`Installed & enabled all ${all.length} Nuvio repositories (${totalPlugins} plugins)!`);
  };

  const handleInstallOrToggleNuvioRepo = (dirRepo: NuvioDirectoryRepo, e?: React.MouseEvent) => {
    if (e) e.stopPropagation();
    const normUrl = normalizeStremioUrlKey(dirRepo.manifestUrl);
    const existing = installedNuvioRepos.find(
      (r) => normalizeStremioUrlKey(r.manifestUrl) === normUrl || r.id === dirRepo.id
    );
    if (existing) {
      toggleNuvioRepo(existing.id, !existing.enabled);
    } else {
      installNuvioDirectoryRepo(dirRepo, true);
      notify(`Installed Nuvio repo: ${dirRepo.name} (${dirRepo.plugins.length} plugins)`);
    }
  };

  const handleRemoveNuvioRepo = (repoId: string, e: React.MouseEvent) => {
    e.stopPropagation();
    removeNuvioRepo(repoId);
    if (selectedNuvioRepoId === repoId) setSelectedNuvioRepoId(null);
  };

  // Stremio actions
  const handleInstallStremioFromDir = async (item: StremioNetDirectoryAddon) => {
    setInstallingAddonSlug(item.slug);
    try {
      const addon = await installStremioDirectoryItem(item);
      notify(`Installed Stremio add-on: ${addon.name}`);
    } finally {
      setInstallingAddonSlug(null);
    }
  };

  const handleInstallEssentialStremio = async () => {
    setInstallingAddonSlug('__pack__');
    try {
      const addedCount = await installPopularStremioPack();
      notify(`Installed ${addedCount} live stream add-ons from stremio-addons.net!`);
    } finally {
      setInstallingAddonSlug(null);
    }
  };

  // Totals & filters
  const totalDownloaded = repositories.reduce((acc, r) => acc + r.downloadedCount, 0);
  const totalProviders = repositories.reduce((acc, r) => acc + r.totalCount, 0);
  const notDownloaded = Math.max(0, totalProviders - totalDownloaded);

  const filteredRepos = useMemo(() => {
    const q = searchQuery.toLowerCase().trim();
    const seen = new Set<string>();
    return repositories.filter((r) => {
      if (!r?.id || seen.has(r.id)) return false;
      seen.add(r.id);
      if (!q) return true;
      return (
        r.name.toLowerCase().includes(q) ||
        (r.author && r.author.toLowerCase().includes(q)) ||
        (r.description && r.description.toLowerCase().includes(q)) ||
        (r.tags && r.tags.some((t) => t.toLowerCase().includes(q))) ||
        (r.providers &&
          r.providers.some(
            (p) =>
              p.name.toLowerCase().includes(q) ||
              (p.lang && p.lang.toLowerCase().includes(q)) ||
              (q === 'hindi' && p.lang === 'Hindi')
          ))
      );
    });
  }, [repositories, searchQuery]);

  const filteredProviders = useMemo(() => {
    if (!selectedRepo) return [];
    const seen = new Set<string>();
    const q = searchQuery.toLowerCase().trim();
    return selectedRepo.providers.filter((p) => {
      if (!p?.id || seen.has(p.id)) return false;
      seen.add(p.id);
      const matchesSearch =
        !q ||
        p.name.toLowerCase().includes(q) ||
        p.description.toLowerCase().includes(q) ||
        (p.lang && p.lang.toLowerCase().includes(q)) ||
        (q === 'hindi' && p.lang === 'Hindi');
      const matchesCat =
        categoryTab === 'All' ||
        (categoryTab === 'Hindi' ? p.lang === 'Hindi' : p.type === categoryTab);
      return matchesSearch && matchesCat;
    });
  }, [selectedRepo, searchQuery, categoryTab]);

  // Merge custom installed Nuvio repos FIRST + directory Nuvio repos (reflecting live refreshed plugins)
  const combinedNuvioRepos = useMemo(() => {
    const customList: Array<{ dir: NuvioDirectoryRepo; installed?: InstalledNuvioRepo }> = [];
    const dirList: Array<{ dir: NuvioDirectoryRepo; installed?: InstalledNuvioRepo }> = [];
    const seenUrls = new Set<string>();
    const seenIds = new Set<string>();

    for (const dir of NUVIO_PLUGIN_REPOS) {
      const normUrl = normalizeStremioUrlKey(dir.manifestUrl);
      seenUrls.add(normUrl);
      seenIds.add(dir.id);
      const inst = installedNuvioRepos.find(
        (r) => normalizeStremioUrlKey(r.manifestUrl) === normUrl || r.id === dir.id
      );
      const liveDir = inst && inst.plugins.length > 0 ? { ...dir, plugins: inst.plugins, name: inst.name || dir.name } : dir;
      dirList.push({ dir: liveDir, installed: inst });
    }

    for (const inst of installedNuvioRepos) {
      const normUrl = normalizeStremioUrlKey(inst.manifestUrl);
      if (!seenUrls.has(normUrl) && !seenIds.has(inst.id)) {
        seenUrls.add(normUrl);
        seenIds.add(inst.id);
        customList.push({
          dir: {
            id: inst.id,
            name: inst.name,
            author: inst.author,
            description: inst.description,
            tags: inst.tags,
            types: ['movie', 'tv'],
            languages: inst.languages,
            manifestUrl: inst.manifestUrl,
            plugins: inst.plugins,
          },
          installed: inst,
        });
      }
    }

    const list = [...customList, ...dirList];
    const q = searchQuery.toLowerCase().trim();
    if (!q) return list;
    return list.filter(
      ({ dir }) =>
        dir.name.toLowerCase().includes(q) ||
        dir.author.toLowerCase().includes(q) ||
        dir.description.toLowerCase().includes(q) ||
        (dir.tags && dir.tags.some((t) => t.toLowerCase().includes(q))) ||
        (dir.languages &&
          dir.languages.some(
            (l) => l.toLowerCase().includes(q) || (q === 'hindi' && l.toLowerCase() === 'hi')
          )) ||
        dir.plugins.some(
          (p) =>
            p.name.toLowerCase().includes(q) ||
            p.languages?.some(
              (l) => l.toLowerCase().includes(q) || (q === 'hindi' && l.toLowerCase() === 'hi')
            )
        )
    );
  }, [installedNuvioRepos, searchQuery]);

  const selectedNuvioRepo = useMemo(() => {
    if (!selectedNuvioRepoId) return null;
    const match = combinedNuvioRepos.find(({ dir, installed }) => dir.id === selectedNuvioRepoId || installed?.id === selectedNuvioRepoId);
    return match ? match.dir : null;
  }, [selectedNuvioRepoId, combinedNuvioRepos]);

  const totalNuvioPluginCount = useMemo(
    () => combinedNuvioRepos.reduce((sum, entry) => sum + entry.dir.plugins.length, 0),
    [combinedNuvioRepos]
  );

  // Separate pure Stremio addons (exclude CS repo.json entries) and deduplicate IDs so React keys never collide
  const pureStremioAddons = useMemo(() => {
    const seenIds = new Set<string>();
    return stremioAddons.filter((a) => {
      const m = (a.manifestUrl || '').toLowerCase();
      if (m.endsWith('/repo.json') || m.endsWith('/cs.json')) return false;
      if (!a.id || seenIds.has(a.id)) return false;
      seenIds.add(a.id);
      return true;
    });
  }, [stremioAddons]);

  const installedByManifest = useMemo(() => {
    const map = new Map<string, StremioAddonConfig>();
    for (const a of pureStremioAddons) {
      map.set(normalizeStremioUrlKey(a.manifestUrl), a);
    }
    return map;
  }, [pureStremioAddons]);

  const filteredStremioCatalog = useMemo(() => {
    const q = searchQuery.toLowerCase().trim();
    return STREMIO_ADDONS_NET_DIRECTORY.filter((item) => {
      const matchesCat = stremioCategory === 'All' || item.category === stremioCategory;
      const matchesSearch =
        !q ||
        item.name.toLowerCase().includes(q) ||
        item.description.toLowerCase().includes(q) ||
        item.category.toLowerCase().includes(q);
      return matchesCat && matchesSearch;
    });
  }, [stremioCategory, searchQuery]);

  const filteredInstalledStremio = useMemo(() => {
    const q = searchQuery.toLowerCase().trim();
    if (!q) return pureStremioAddons;
    return pureStremioAddons.filter(
      (a) =>
        a.name.toLowerCase().includes(q) ||
        (a.description || '').toLowerCase().includes(q) ||
        a.manifestUrl.toLowerCase().includes(q)
    );
  }, [pureStremioAddons, searchQuery]);

  const unifiedLiveSources = useMemo(
    () => liveTvAddonService.buildUnifiedLiveSources(pureStremioAddons),
    [pureStremioAddons]
  );

  const filteredLiveSources = useMemo(() => {
    const q = searchQuery.toLowerCase().trim();
    if (!q) return unifiedLiveSources;
    return unifiedLiveSources.filter(
      (src) =>
        src.name.toLowerCase().includes(q) ||
        src.url.toLowerCase().includes(q) ||
        (src.description || '').toLowerCase().includes(q)
    );
  }, [unifiedLiveSources, searchQuery]);

  const directoryLiveStremioAddons = useMemo(() => {
    const q = searchQuery.toLowerCase().trim();
    const list = liveTvAddonService.getDirectoryLiveStremioAddons();
    if (!q) return list;
    return list.filter(
      (item) =>
        item.name.toLowerCase().includes(q) ||
        item.description.toLowerCase().includes(q)
    );
  }, [searchQuery]);

  const filteredDirectoryEntries = useMemo(() => {
    const q = searchQuery.toLowerCase().trim();
    return STREAMING_ALTERNATIVES_DIRECTORY.filter((entry) => {
      const catOk = directoryCategory === 'All' || entry.category === directoryCategory;
      const qOk =
        !q ||
        entry.name.toLowerCase().includes(q) ||
        entry.category.toLowerCase().includes(q) ||
        entry.url.toLowerCase().includes(q) ||
        String(entry.num) === q;
      return catOk && qOk;
    });
  }, [directoryCategory, searchQuery]);

  const handleSaveBridge = async (e: React.FormEvent) => {
    e.preventDefault();
    const rawUrl = bridgeBaseUrl.trim().replace(/\/+$/, '');
    if (!/^https?:\/\//i.test(rawUrl)) {
      setBridgeStatus({ ok: false, msg: 'Enter a valid http:// or https:// server URL.' });
      return;
    }
    setBridgeBusy(true);
    setBridgeStatus(null);
    try {
      const res = await fetch(resolveApiUrl('/api/providers/custom-bridge'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          type: bridgeType,
          baseUrl: rawUrl,
          apiKey: bridgeApiKey.trim() || undefined,
          username: bridgeUsername.trim() || undefined,
          password: bridgePassword.trim() || undefined,
          action: 'test',
        }),
      });
      const data = (await res.json().catch(() => ({}))) as { ok?: boolean; error?: string };
      if (!data.ok) {
        setBridgeStatus({ ok: false, msg: data.error || 'Could not reach server.' });
        return;
      }
      const label = bridgeName.trim() || `${bridgeType.toUpperCase()} Server`;
      const server: CustomBridgeServer = {
        id: `${bridgeType}-${Date.now()}`,
        type: bridgeType,
        name: label,
        baseUrl: rawUrl,
        apiKey: bridgeApiKey.trim() || undefined,
        username: bridgeUsername.trim() || undefined,
        password: bridgePassword.trim() || undefined,
        enabled: true,
      };
      const updated = storageService.addCustomBridgeServer(server);
      setCustomBridges(updated);
      setBridgeName('');
      setBridgeBaseUrl('');
      setBridgeApiKey('');
      setBridgeUsername('');
      setBridgePassword('');
      setBridgeStatus({ ok: true, msg: `Connected & saved ${label}.` });
      notify(`Connected ${label}`);
    } catch {
      setBridgeStatus({ ok: false, msg: 'Connection failed. Check server URL & CORS.' });
    } finally {
      setBridgeBusy(false);
    }
  };

  const handleProbeSingleLive = async (source: UnifiedLiveSource) => {
    setLiveProbeMap((prev) => ({
      ...prev,
      [source.key]: {
        sourceKey: source.key,
        status: 'checking',
        detail: 'Probing...',
        checkedAt: Date.now(),
      },
    }));
    const result = await liveTvAddonService.probeLiveSource(source);
    setLiveProbeMap((prev) => ({ ...prev, [source.key]: result }));
  };

  const handleProbeAllLive = async () => {
    if (isProbingAllLive || unifiedLiveSources.length === 0) return;
    setIsProbingAllLive(true);
    setLiveProbeMap((prev) => {
      const next = { ...prev };
      for (const src of unifiedLiveSources) {
        next[src.key] = {
          sourceKey: src.key,
          status: 'checking',
          detail: 'Probing...',
          checkedAt: Date.now(),
        };
      }
      return next;
    });
    try {
      const results = await liveTvAddonService.probeAllLiveSources(unifiedLiveSources, (res) => {
        setLiveProbeMap((prev) => ({ ...prev, [res.sourceKey]: res }));
      });
      const vals = Object.values(results);
      const online = vals.filter((r) => r.status === 'online').length;
      const offline = vals.filter((r) => r.status === 'offline').length;
      notify(`Probed ${vals.length} Live TV sources: ${online} online, ${offline} offline.`);
    } finally {
      setIsProbingAllLive(false);
    }
  };

  const handleToggleLiveSource = (source: UnifiedLiveSource) => {
    const nextEnabled = !source.enabled;
    toggleStremioAddon(source.id, nextEnabled);
    notify(`${nextEnabled ? 'Enabled' : 'Paused'} Live add-on "${source.name}".`);
  };

  const handleDeleteLiveSource = (source: UnifiedLiveSource) => {
    if (source.isBuiltIn) return;
    removeStremioAddon(source.id);
    notify(`Removed Live TV add-on "${source.name}".`);
  };

  const handleAddLiveSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLiveFormError(null);
    setIsAddingLiveSource(true);
    try {
      const res = await liveTvAddonService.addLiveSource({
        name: liveSourceName,
        input: liveSourceInput,
        mode: 'stremio',
      });
      if (res.stremioAddons) {
        const newest = res.stremioAddons[0];
        if (newest) addStremioAddon(newest);
      }
      setLiveSourceName('');
      setLiveSourceInput('');
      setShowLiveAddForm(false);
      notify(res.message);
    } catch (err) {
      setLiveFormError(err instanceof Error ? err.message : 'Unable to add Live TV source.');
    } finally {
      setIsAddingLiveSource(false);
    }
  };

  const isInsideDetail =
    (directoryTab === 'cloudstream' && Boolean(selectedRepo)) ||
    (directoryTab === 'nuvio' && Boolean(selectedNuvioRepo));

  return (
    <div className="max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-6">
      {/* Notifications */}
      <AnimatePresence>
        {successMsg && (
          <motion.div
            key="extensions-success-msg"
            initial={{ opacity: 0, y: -10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -10 }}
            transition={{ duration: 0.2 }}
            className="p-3.5 rounded-xl bg-emerald-500/20 border border-emerald-500/40 text-emerald-300 text-xs font-medium flex items-center justify-between"
          >
            <span>{successMsg}</span>
            <button
              type="button"
              onClick={() => setSuccessMsg(null)}
              className="text-emerald-400 font-bold ml-2"
            >
              ✕
            </button>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          {isInsideDetail ? (
            <button
              type="button"
              onClick={() => {
                setSelectedRepoId(null);
                setSelectedNuvioRepoId(null);
              }}
              className="h-10 w-10 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] border border-white/15 flex items-center justify-center text-white transition-colors"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
          ) : (
            <div className="h-10 w-10 rounded-xl bg-blue-500/20 border border-blue-500/30 flex items-center justify-center text-blue-400">
              <Download className="h-5 w-5" />
            </div>
          )}
          <div>
            <h1 className="font-display text-2xl font-bold tracking-tight text-white">
              {directoryTab === 'cloudstream' && selectedRepo
                ? selectedRepo.name
                : directoryTab === 'nuvio' && selectedNuvioRepo
                ? selectedNuvioRepo.name
                : 'Extensions & Add-ons'}
            </h1>
            <p className="text-xs text-slate-400 mt-0.5">
              {directoryTab === 'cloudstream' && selectedRepo
                ? `${selectedRepo.providers.length} providers • ${selectedRepo.downloadedCount} installed`
                : directoryTab === 'nuvio' && selectedNuvioRepo
                ? `${selectedNuvioRepo.plugins.length} plugins by ${selectedNuvioRepo.author}`
                : directoryTab === 'cloudstream'
                ? `${repositories.length} repos • ${totalProviders} plugins`
                : directoryTab === 'nuvio'
                ? `${combinedNuvioRepos.length} repos • ${totalNuvioPluginCount} scrapers`
                : directoryTab === 'live'
                ? `${unifiedLiveSources.filter((s) => s.enabled).length} active Live TV sources`
                : directoryTab === 'directory'
                ? `${STREAMING_ALTERNATIVES_DIRECTORY.length} providers & ${customBridges.length} connected bridges`
                : `${pureStremioAddons.filter((a) => a.enabled).length} active • ${STREMIO_ADDONS_NET_DIRECTORY.length} add-ons`}
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2.5 flex-wrap">
          {!isInsideDetail && (
            <button
              type="button"
              onClick={() => void handleCheckAllProviders()}
              disabled={isCheckingProviders}
              className="min-h-[44px] px-3.5 rounded-xl bg-emerald-500/15 hover:bg-emerald-500/25 disabled:opacity-50 border border-emerald-500/35 text-emerald-200 text-xs font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap"
            >
              <Activity className={`h-3.5 w-3.5 ${isCheckingProviders ? 'animate-pulse' : ''}`} />
              <span>{isCheckingProviders ? 'Checking...' : 'Check Providers'}</span>
            </button>
          )}

          {directoryTab === 'nuvio' && selectedNuvioRepo && (
            <button
              type="button"
              onClick={() => void handleCheckNuvioScrapers(selectedNuvioRepo.manifestUrl)}
              disabled={checkingNuvioScrapers}
              className="min-h-[44px] px-3.5 rounded-xl bg-emerald-500/15 hover:bg-emerald-500/25 disabled:opacity-50 border border-emerald-500/35 text-emerald-200 text-xs font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap"
            >
              <Activity className={`h-3.5 w-3.5 ${checkingNuvioScrapers ? 'animate-pulse' : ''}`} />
              <span>{checkingNuvioScrapers ? 'Testing Scrapers...' : 'Check Scrapers'}</span>
            </button>
          )}

          {!isInsideDetail && (
            <button
              type="button"
              onClick={() => void handleUpdateAll()}
              disabled={isUpdatingAddons}
              className="min-h-[44px] px-3.5 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] disabled:opacity-50 border border-white/15 text-slate-100 text-xs font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${isUpdatingAddons ? 'animate-spin' : ''}`} />
              <span>{isUpdatingAddons ? 'Updating...' : 'Update Add-ons'}</span>
            </button>
          )}

          {!isInsideDetail && directoryTab === 'cloudstream' && (
            <button
              type="button"
              onClick={() => void handleInstallAllCloudStreamRepos()}
              disabled={isAddingRepo}
              className="min-h-[44px] px-4 rounded-xl bg-gradient-to-r from-purple-600 to-indigo-600 hover:from-purple-500 hover:to-indigo-500 text-white text-xs font-semibold inline-flex items-center gap-1.5 shadow-lg transition-transform active:scale-95 whitespace-nowrap"
            >
              <Sparkles className="h-4 w-4" />
              <span>Install All (500+ Plugins)</span>
            </button>
          )}
          {!isInsideDetail && directoryTab === 'nuvio' && (
            <button
              type="button"
              onClick={handleInstallAllNuvio}
              className="min-h-[44px] px-4 rounded-xl bg-gradient-to-r from-emerald-600 to-teal-600 hover:from-emerald-500 hover:to-teal-500 text-white text-xs font-semibold inline-flex items-center gap-1.5 shadow-lg transition-transform active:scale-95 whitespace-nowrap"
            >
              <Sparkles className="h-4 w-4" />
              <span>Install All Nuvio ({totalNuvioPluginCount} Plugins)</span>
            </button>
          )}
          {!isInsideDetail && directoryTab === 'stremio' && (
            <button
              type="button"
              onClick={() => void handleInstallEssentialStremio()}
              disabled={installingAddonSlug === '__pack__'}
              className="min-h-[44px] px-4 rounded-xl bg-gradient-to-r from-purple-600 to-fuchsia-600 hover:from-purple-500 hover:to-fuchsia-500 disabled:opacity-60 text-white text-xs font-semibold inline-flex items-center gap-1.5 shadow-lg transition-transform active:scale-95 whitespace-nowrap"
            >
              <Sparkles className="h-4 w-4" />
              <span>
                {installingAddonSlug === '__pack__'
                  ? 'Installing...'
                  : 'Install Popular Stream Add-ons'}
              </span>
            </button>
          )}

          <button
            type="button"
            onClick={() => {
              setAddError(null);
              setIsAddModalOpen(true);
            }}
            className="min-h-[44px] px-4 rounded-xl bg-[#3B82F6] hover:bg-blue-500 text-white text-xs font-semibold inline-flex items-center gap-1.5 shadow-lg transition-transform active:scale-95 whitespace-nowrap"
          >
            <Plus className="h-4 w-4" />
            <span>Add repo / addon</span>
          </button>
        </div>
      </div>

      {/* Provider Service-Level Online / Degraded / Offline Status Summary */}
      {!isInsideDetail && (providerHealthSummary || providerCheckError) && (
        <div className="rounded-xl bg-white/[0.04] border border-white/10 px-4 py-2.5 flex items-center justify-between gap-3 flex-wrap text-xs">
          {providerCheckError ? (
            <>
              <span className="text-red-300 font-medium">{providerCheckError}</span>
              <button
                type="button"
                onClick={() => void handleCheckAllProviders()}
                className="px-3 py-1 rounded-lg bg-red-500/20 hover:bg-red-500/35 text-white font-semibold transition-colors"
              >
                Retry Check
              </button>
            </>
          ) : (
            providerHealthSummary && (
              <div className="flex items-center gap-2.5 flex-wrap">
                <span className="text-slate-300 font-semibold">Service Monitor:</span>
                <span className="px-2.5 py-0.5 rounded-full bg-emerald-500/15 text-emerald-300 border border-emerald-500/30 font-semibold inline-flex items-center gap-1.5">
                  <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />
                  {providerHealthSummary.online} Online
                </span>
                <span className="px-2.5 py-0.5 rounded-full bg-amber-500/15 text-amber-300 border border-amber-500/30 font-semibold inline-flex items-center gap-1.5">
                  <span className="h-1.5 w-1.5 rounded-full bg-amber-400" />
                  {providerHealthSummary.degraded} Degraded
                </span>
                <span className="px-2.5 py-0.5 rounded-full bg-red-500/15 text-red-300 border border-red-500/30 font-semibold inline-flex items-center gap-1.5">
                  <span className="h-1.5 w-1.5 rounded-full bg-red-400" />
                  {providerHealthSummary.offline} Offline
                </span>
              </div>
            )
          )}
        </div>
      )}

      {directoryTab === 'nuvio' && selectedNuvioRepo && nuvioScraperError && (
        <div className="rounded-xl bg-red-500/10 border border-red-500/25 px-4 py-2.5 flex items-center justify-between gap-3 text-xs">
          <span className="text-red-300">{nuvioScraperError}</span>
          <button
            type="button"
            onClick={() => void handleCheckNuvioScrapers(selectedNuvioRepo.manifestUrl)}
            className="px-3 py-1 rounded-lg bg-red-500/25 hover:bg-red-500/40 text-white font-semibold"
          >
            Retry
          </button>
        </div>
      )}

      {/* Directory Source Switcher (CloudStream / Nuvio / Stremio) */}
      {!isInsideDetail && (
        <div className="flex items-center gap-2 overflow-x-auto pb-1">
          <button
            type="button"
            onClick={() => {
              setDirectoryTab('cloudstream');
              setSearchQuery('');
            }}
            className={`relative min-h-[40px] px-4 rounded-xl text-xs font-semibold inline-flex items-center gap-2 border transition-colors shrink-0 ui-tactile ${
              directoryTab === 'cloudstream'
                ? 'border-blue-500 text-white shadow-md'
                : 'bg-white/[0.04] text-slate-300 border-white/10 hover:bg-white/[0.08]'
            }`}
          >
            {directoryTab === 'cloudstream' && (
              <motion.span
                layoutId="ext-directory-liquid"
                transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                className="absolute inset-0 rounded-xl bg-blue-600 shadow-md shadow-blue-600/30"
              />
            )}
            <Download className="relative z-10 h-3.5 w-3.5" />
            <span className="relative z-10">CloudStream ({repositories.length})</span>
          </button>
          <button
            type="button"
            onClick={() => {
              setDirectoryTab('nuvio');
              setSearchQuery('');
            }}
            className={`relative min-h-[40px] px-4 rounded-xl text-xs font-semibold inline-flex items-center gap-2 border transition-colors shrink-0 ui-tactile ${
              directoryTab === 'nuvio'
                ? 'border-emerald-500 text-white shadow-md'
                : 'bg-white/[0.04] text-slate-300 border-white/10 hover:bg-white/[0.08]'
            }`}
          >
            {directoryTab === 'nuvio' && (
              <motion.span
                layoutId="ext-directory-liquid"
                transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                className="absolute inset-0 rounded-xl bg-emerald-600 shadow-md shadow-emerald-600/30"
              />
            )}
            <Globe className="relative z-10 h-3.5 w-3.5" />
            <span className="relative z-10">Nuvio Plugins ({combinedNuvioRepos.length} Repos · {totalNuvioPluginCount})</span>
          </button>
          <button
            type="button"
            onClick={() => {
              setDirectoryTab('stremio');
              setSearchQuery('');
            }}
            className={`relative min-h-[44px] px-4 rounded-xl text-xs font-semibold inline-flex items-center gap-2 border transition-colors shrink-0 ui-tactile ${
              directoryTab === 'stremio'
                ? 'border-purple-500 text-white shadow-md'
                : 'bg-white/[0.04] text-slate-300 border-white/10 hover:bg-white/[0.08]'
            }`}
          >
            {directoryTab === 'stremio' && (
              <motion.span
                layoutId="ext-directory-liquid"
                transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                className="absolute inset-0 rounded-xl bg-purple-600 shadow-md shadow-purple-600/30"
              />
            )}
            <Boxes className="relative z-10 h-3.5 w-3.5" />
            <span className="relative z-10">Stremio Add-ons ({pureStremioAddons.length} Installed · {STREMIO_ADDONS_NET_DIRECTORY.length})</span>
          </button>
          <button
            type="button"
            onClick={() => {
              setDirectoryTab('live');
              setSearchQuery('');
            }}
            className={`relative min-h-[44px] px-4 rounded-xl text-xs font-semibold inline-flex items-center gap-2 border transition-colors shrink-0 ui-tactile ${
              directoryTab === 'live'
                ? 'border-sky-500 text-white shadow-md'
                : 'bg-white/[0.04] text-slate-300 border-white/10 hover:bg-white/[0.08]'
            }`}
          >
            {directoryTab === 'live' && (
              <motion.span
                layoutId="ext-directory-liquid"
                transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                className="absolute inset-0 rounded-xl bg-sky-600 shadow-md shadow-sky-600/30"
              />
            )}
            <Tv className="relative z-10 h-3.5 w-3.5" />
            <span className="relative z-10">Live TV ({unifiedLiveSources.length})</span>
          </button>
          <button
            type="button"
            onClick={() => {
              setDirectoryTab('directory');
              setSearchQuery('');
            }}
            className={`relative min-h-[44px] px-4 rounded-xl text-xs font-semibold inline-flex items-center gap-2 border transition-colors shrink-0 ui-tactile ${
              directoryTab === 'directory'
                ? 'border-amber-500 text-white shadow-md'
                : 'bg-white/[0.04] text-slate-300 border-white/10 hover:bg-white/[0.08]'
            }`}
          >
            {directoryTab === 'directory' && (
              <motion.span
                layoutId="ext-directory-liquid"
                transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                className="absolute inset-0 rounded-xl bg-amber-600 shadow-md shadow-amber-600/30"
              />
            )}
            <Sparkles className="relative z-10 h-3.5 w-3.5" />
            <span className="relative z-10">Providers ({STREAMING_ALTERNATIVES_DIRECTORY.length})</span>
          </button>
        </div>
      )}

      {/* Search Bar */}
      <div className="relative">
        <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-slate-400" />
        <input
          type="text"
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          placeholder={
            directoryTab === 'nuvio'
              ? 'Search Nuvio repos or plugins...'
              : directoryTab === 'stremio'
              ? 'Search Stremio add-ons...'
              : directoryTab === 'live'
              ? 'Search Live TV sources...'
              : directoryTab === 'directory'
              ? 'Search 46 providers (Zilean, Popcorn Time, PeerTube, Jellyfin, Orion...)...'
              : selectedRepo
              ? `Search within ${selectedRepo.name}...`
              : 'Search CloudStream repositories...'
          }
          className="w-full min-h-[44px] pl-10 pr-4 rounded-xl bg-black/40 border border-white/[0.12] text-sm text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-[#3B82F6]"
        />
      </div>

      {/* TAB 1: CLOUDSTREAM DIRECTORY */}
      {directoryTab === 'cloudstream' && (
        <>
          {selectedRepo && (
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pt-1">
              <div className="flex items-center gap-2 overflow-x-auto pb-1 scrollbar-none">
                {(['All', 'Hindi', 'Series', 'Movies', 'Anime', 'Livestream', 'Others'] as const).map((cat) => (
                  <button
                    key={cat}
                    type="button"
                    onClick={() => setCategoryTab(cat)}
                    className={`min-h-[38px] px-4 rounded-xl text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                      categoryTab === cat
                        ? 'bg-blue-600 text-white shadow-md'
                        : 'bg-black/30 hover:bg-white/[0.08] text-slate-300 border border-white/[0.08]'
                    }`}
                  >
                    {cat}
                  </button>
                ))}
              </div>

              <div className="flex items-center gap-2 shrink-0">
                <button
                  type="button"
                  onClick={() => downloadAllInCloudStreamRepo(selectedRepo.id)}
                  className="min-h-[36px] px-3.5 rounded-lg bg-emerald-500/20 hover:bg-emerald-500/30 text-emerald-300 border border-emerald-500/30 text-xs font-semibold inline-flex items-center gap-1.5 transition-colors"
                >
                  <Download className="h-3.5 w-3.5" />
                  <span>Download All</span>
                </button>
                <button
                  type="button"
                  onClick={() => removeAllInCloudStreamRepo(selectedRepo.id)}
                  className="min-h-[36px] px-3.5 rounded-lg bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300 border border-white/10 text-xs font-medium inline-flex items-center gap-1.5 transition-colors"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  <span>Remove All</span>
                </button>
              </div>
            </div>
          )}

          {!selectedRepo ? (
            <div className="space-y-3 ui-enter">
              {filteredRepos.map((repo) => (
                <div
                  key={repo.id}
                  onClick={() => setSelectedRepoId(repo.id)}
                  className="perf-row ui-row-hover p-4 rounded-2xl liquid-glass hover:bg-white/[0.08] border border-white/[0.10] flex items-center justify-between gap-4 cursor-pointer group"
                >
                  <div className="flex items-center gap-3.5 min-w-0">
                    <div className="h-11 w-11 rounded-xl bg-white/[0.08] border border-white/[0.12] flex items-center justify-center shrink-0 group-hover:border-blue-500/50 transition-colors text-xl">
                      {repo.icon || '☁️'}
                    </div>
                    <div className="min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <h2 className="text-sm font-semibold text-white truncate group-hover:text-blue-400 transition-colors">
                          {repo.name}
                        </h2>
                        {renderProviderStatusPill(providerHealthMap[`cloudstream:${repo.id}`])}
                        {repo.author && (
                          <span className="px-2 py-0.5 rounded-full bg-white/[0.08] text-[10px] text-slate-300">
                            {repo.author}
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-slate-400 font-mono-tabular mt-0.5">
                        Downloaded: {repo.downloadedCount}/{repo.totalCount}
                      </p>
                      <p className="text-xs text-slate-400 truncate mt-0.5">{repo.description}</p>
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={(e) => handleRemoveRepo(repo.id, e)}
                    aria-label={`Remove repository ${repo.name}`}
                    className="h-10 w-10 rounded-xl bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300 flex items-center justify-center transition-colors shrink-0"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              ))}

              {filteredRepos.length === 0 && (
                <div className="rounded-2xl liquid-glass p-12 text-center space-y-3">
                  <Folder className="h-10 w-10 text-slate-400 mx-auto" />
                  <p className="text-sm font-semibold text-white">No repositories match your search</p>
                  <p className="text-xs text-slate-400">
                    Click &quot;Install All&quot; or add by shortcode to get started.
                  </p>
                </div>
              )}
            </div>
          ) : (
            <div className="space-y-3 ui-enter">
              {filteredProviders.map((prov) => (
                <div
                  key={prov.id}
                  className="perf-row ui-row-hover p-4 rounded-2xl liquid-glass border border-white/[0.10] flex items-center justify-between gap-4"
                >
                  <div className="flex items-center gap-3.5 min-w-0">
                    <div className="h-11 w-11 rounded-xl bg-black/40 border border-white/[0.12] flex items-center justify-center shrink-0 text-blue-400">
                      {prov.type === 'Livestream' ? (
                        <Radio className="h-5 w-5" />
                      ) : prov.type === 'Series' ? (
                        <Tv className="h-5 w-5" />
                      ) : prov.type === 'Anime' ? (
                        <Zap className="h-5 w-5 text-amber-400" />
                      ) : (
                        <Film className="h-5 w-5" />
                      )}
                    </div>
                    <div className="min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <h3 className="text-sm font-semibold text-white truncate">{prov.name}</h3>
                        {renderProviderStatusPill(providerHealthMap[`cloudstream:${selectedRepo.id}`])}
                        <span className="px-2 py-0.5 rounded-md bg-white/[0.08] text-[10px] font-mono text-slate-300">
                          {prov.version} • {prov.size}
                        </span>
                        {prov.lang && (
                          <span className="px-2 py-0.5 rounded-md bg-emerald-500/15 text-emerald-300 text-[10px] font-medium">
                            {prov.lang}
                          </span>
                        )}
                        <span className="px-1.5 py-0.5 rounded-md bg-blue-500/10 text-blue-300 text-[10px]">
                          {prov.type}
                        </span>
                      </div>
                      <p className="text-xs text-slate-400 truncate mt-0.5">{prov.description}</p>
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={() => toggleCloudStreamProvider(selectedRepo.id, prov.id)}
                    aria-label={prov.downloaded ? `Remove ${prov.name}` : `Download ${prov.name}`}
                    className={`h-10 w-10 rounded-xl flex items-center justify-center transition-colors shrink-0 ${
                      prov.downloaded
                        ? 'bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300'
                        : 'bg-blue-600 hover:bg-blue-500 text-white'
                    }`}
                  >
                    {prov.downloaded ? <Trash2 className="h-4 w-4" /> : <Download className="h-4 w-4" />}
                  </button>
                </div>
              ))}
            </div>
          )}

          {/* Bottom CloudStream Status Bar */}
          <div className="rounded-2xl liquid-glass p-4 space-y-2.5">
            <div className="flex items-center justify-between text-xs font-medium text-slate-300 flex-wrap gap-2">
              <span className="flex items-center gap-2">
                <span className="h-2 w-2 rounded-full bg-emerald-400 inline-block" />
                Downloaded: {totalDownloaded}
              </span>
              <span className="flex items-center gap-2">
                <span className="h-2 w-2 rounded-full bg-slate-500 inline-block" />
                Not downloaded: {notDownloaded}
              </span>
            </div>
            <div className="h-2 w-full rounded-full bg-black/50 overflow-hidden flex">
              <div
                className="bg-emerald-500 h-full transition-[width] duration-300 ease-out"
                style={{ width: `${totalProviders ? (totalDownloaded / totalProviders) * 100 : 0}%` }}
              />
            </div>
          </div>
        </>
      )}

      {/* TAB 2: NUVIOPLUGIN.COM REPOS & PLUGINS */}
      {directoryTab === 'nuvio' && (
        <>
          {!selectedNuvioRepo ? (
            <div className="space-y-3 ui-enter">
              {combinedNuvioRepos.map(({ dir, installed }) => {
                const isInstalled = Boolean(installed);
                const isActive = Boolean(installed?.enabled);
                return (
                  <div
                    key={dir.id}
                    onClick={() => setSelectedNuvioRepoId(dir.id)}
                    className="perf-row ui-row-hover p-4 rounded-2xl liquid-glass hover:bg-white/[0.08] border border-white/[0.10] flex items-center justify-between gap-4 cursor-pointer group"
                  >
                    <div className="flex items-center gap-3.5 min-w-0">
                      <div className="h-11 w-11 rounded-xl bg-emerald-500/15 border border-emerald-500/30 flex items-center justify-center shrink-0 text-emerald-300 font-bold text-sm">
                        {dir.name.slice(0, 2).toUpperCase()}
                      </div>
                      <div className="min-w-0">
                        <div className="flex items-center gap-2 flex-wrap">
                          <h2 className="text-sm font-semibold text-white truncate group-hover:text-emerald-400 transition-colors">
                            {dir.name}
                          </h2>
                          {renderProviderStatusPill(
                            providerHealthMap[`nuvio:${normalizeStremioUrlKey(dir.manifestUrl)}`]
                          )}
                          <span className="px-2 py-0.5 rounded-full bg-white/[0.08] text-[10px] text-slate-300">
                            @{dir.author}
                          </span>
                          <span className="px-2 py-0.5 rounded-full bg-emerald-500/15 text-emerald-300 text-[10px] font-mono-tabular">
                            {dir.plugins.length} plugins
                          </span>
                          {dir.languages.slice(0, 3).map((l) => (
                            <span
                              key={l}
                              className="px-1.5 py-0.5 rounded bg-white/5 text-[9px] text-slate-300 uppercase"
                            >
                              {l}
                            </span>
                          ))}
                        </div>
                        <p className="text-xs text-slate-400 truncate mt-0.5">{dir.description}</p>
                      </div>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        onClick={(e) => handleInstallOrToggleNuvioRepo(dir, e)}
                        className={`min-h-[36px] px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 border transition-colors ${
                          isActive
                            ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40'
                            : isInstalled
                            ? 'bg-white/10 text-slate-300 border-white/15'
                            : 'bg-blue-600 hover:bg-blue-500 text-white border-transparent'
                        }`}
                      >
                        <Power className="h-3.5 w-3.5" />
                        <span>{isActive ? 'Active' : isInstalled ? 'Paused' : 'Install'}</span>
                      </button>
                      {installed && (
                        <button
                          type="button"
                          onClick={(e) => handleRemoveNuvioRepo(installed.id, e)}
                          aria-label={`Remove ${dir.name}`}
                          className="h-9 w-9 rounded-xl bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300 flex items-center justify-center transition-colors"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          ) : (
            <div className="space-y-3 ui-enter">
              {selectedNuvioRepo.plugins
                .filter(
                  (p) =>
                    !searchQuery.trim() ||
                    p.name.toLowerCase().includes(searchQuery.toLowerCase()) ||
                    p.description.toLowerCase().includes(searchQuery.toLowerCase())
                )
                .map((plug) => (
                  <div
                    key={plug.id}
                    className="perf-row ui-row-hover p-4 rounded-2xl liquid-glass border border-white/[0.10] flex items-center justify-between gap-4"
                  >
                    <div className="flex items-center gap-3.5 min-w-0">
                      <div className="h-10 w-10 rounded-xl bg-black/40 border border-white/[0.12] flex items-center justify-center shrink-0 overflow-hidden">
                        {plug.icon ? (
                          <img src={plug.icon} alt="" className="h-6 w-6 object-contain" />
                        ) : (
                          <Globe className="h-4 w-4 text-emerald-400" />
                        )}
                      </div>
                      <div className="min-w-0">
                        <div className="flex items-center gap-2 flex-wrap">
                          <h3 className="text-sm font-semibold text-white truncate">{plug.name}</h3>
                          {plug.languages.slice(0, 4).map((l) => (
                            <span
                              key={l}
                              className="px-1.5 py-0.5 rounded bg-emerald-500/15 text-emerald-300 text-[9px] uppercase font-medium"
                            >
                              {l}
                            </span>
                          ))}
                          {plug.types.map((t) => (
                            <span
                              key={t}
                              className="px-1.5 py-0.5 rounded bg-blue-500/10 text-blue-300 text-[9px] uppercase"
                            >
                              {t}
                            </span>
                          ))}
                        </div>
                        <p className="text-xs text-slate-400 truncate mt-0.5">{plug.description}</p>
                      </div>
                    </div>
                    {(() => {
                      const scraperIdKey = plug.id.replace(/-\d+$/, '');
                      const scraperState = nuvioPluginHealth[plug.id] || nuvioPluginHealth[scraperIdKey];
                      if (scraperState === 'ok') {
                        return (
                          <span className="px-2.5 py-1 rounded-lg bg-emerald-500/15 text-emerald-300 border border-emerald-500/30 text-[10px] font-semibold shrink-0">
                            Working
                          </span>
                        );
                      }
                      if (scraperState === 'error') {
                        return (
                          <span className="px-2.5 py-1 rounded-lg bg-red-500/15 text-red-300 border border-red-500/30 text-[10px] font-semibold shrink-0">
                            Offline
                          </span>
                        );
                      }
                      return (
                        <span className="px-2.5 py-1 rounded-lg bg-emerald-500/15 text-emerald-300 border border-emerald-500/25 text-[10px] font-semibold shrink-0">
                          Nuvio Live
                        </span>
                      );
                    })()}
                  </div>
                ))}
            </div>
          )}
        </>
      )}

      {/* TAB 3: STREMIO-ADDONS.NET DIRECTORY & INSTALLED CUSTOM ADD-ONS */}
      {directoryTab === 'stremio' && (
        <div className="space-y-5 ui-enter">
          {/* Installed Add-ons Section (Includes custom URLs & directory add-ons) */}
          {filteredInstalledStremio.length > 0 && (
            <div className="space-y-2.5">
              <div className="flex items-center justify-between">
                <h2 className="text-xs font-semibold uppercase tracking-wider text-purple-300">
                  Installed Stremio Add-ons ({filteredInstalledStremio.filter((a) => a.enabled).length}/{filteredInstalledStremio.length} Active)
                </h2>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                {filteredInstalledStremio.map((addon, idx) => (
                  <div
                    key={`inst-${addon.id}-${idx}`}
                    className="perf-row live-glass-card p-4 rounded-2xl liquid-glass border border-purple-500/25 flex items-center justify-between gap-3"
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <div className="h-11 w-11 rounded-xl bg-black/40 border border-purple-500/30 flex items-center justify-center shrink-0 overflow-hidden">
                        {addon.logo ? (
                          <img
                            src={addon.logo}
                            alt=""
                            className="h-8 w-8 object-contain"
                            loading="lazy"
                          />
                        ) : (
                          <Boxes className="h-5 w-5 text-purple-400" />
                        )}
                      </div>
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5 flex-wrap">
                          <h3 className="text-sm font-semibold text-white truncate">{addon.name}</h3>
                          {renderProviderStatusPill(
                            providerHealthMap[`stremio:${normalizeStremioUrlKey(addon.manifestUrl)}`]
                          )}
                          <span className="px-1.5 py-0.5 rounded bg-white/[0.08] text-slate-300 text-[9px] font-mono">
                            v{addon.version || '1.0.0'}
                          </span>
                        </div>
                        <p className="text-xs text-slate-400 line-clamp-1 mt-0.5">
                          {addon.description || addon.manifestUrl}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-1.5 shrink-0">
                      <button
                        type="button"
                        onClick={() => toggleStremioAddon(addon.id, !addon.enabled)}
                        className={`min-h-[36px] px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1 border transition-colors ${
                          addon.enabled
                            ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/35'
                            : 'bg-white/5 text-slate-400 border-white/15'
                        }`}
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" />
                        <span>{addon.enabled ? 'Active' : 'Paused'}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => removeStremioAddon(addon.id)}
                        aria-label={`Remove ${addon.name}`}
                        className="h-9 w-9 rounded-xl bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300 flex items-center justify-center transition-colors"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Category Filter Bar for Directory */}
          <div className="space-y-3">
            <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
              Browse stremio-addons.net Directory
            </h2>
            <div className="flex items-center gap-2 overflow-x-auto pb-1">
              {(
                [
                  'All',
                  'Streams',
                  'Hindi & Regional',
                  'Anime',
                  'Live TV & Sports',
                  'Music',
                  'Subtitles',
                  'Catalogs',
                ] as const
              ).map((cat) => (
                <button
                  key={cat}
                  type="button"
                  onClick={() => setStremioCategory(cat)}
                  className={`min-h-[36px] px-3.5 rounded-xl text-xs font-medium whitespace-nowrap shrink-0 transition-colors ${
                    stremioCategory === cat
                      ? 'bg-purple-600 text-white shadow-md'
                      : 'bg-black/30 hover:bg-white/[0.08] text-slate-300 border border-white/[0.08]'
                  }`}
                >
                  {cat}
                </button>
              ))}
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {filteredStremioCatalog.map((item) => {
                const installed = installedByManifest.get(normalizeStremioUrlKey(item.manifestUrl));
                return (
                  <div
                    key={item.id}
                    className="perf-row live-glass-card p-4 rounded-2xl liquid-glass border border-white/[0.10] flex items-center justify-between gap-3"
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <div className="h-11 w-11 rounded-xl bg-black/40 border border-white/[0.12] flex items-center justify-center shrink-0 overflow-hidden">
                        {item.logo ? (
                          <img
                            src={item.logo}
                            alt=""
                            className="h-8 w-8 object-contain"
                            loading="lazy"
                          />
                        ) : (
                          <Boxes className="h-5 w-5 text-purple-400" />
                        )}
                      </div>
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5 flex-wrap">
                          <h3 className="text-sm font-semibold text-white truncate">{item.name}</h3>
                          {renderProviderStatusPill(
                            providerHealthMap[`stremio:${normalizeStremioUrlKey(item.manifestUrl)}`]
                          )}
                          <span className="px-1.5 py-0.5 rounded bg-purple-500/15 text-purple-300 border border-purple-500/25 text-[9px] font-medium">
                            {item.category}
                          </span>
                        </div>
                        <p className="text-xs text-slate-400 line-clamp-2 mt-0.5">
                          {item.description}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-1.5 shrink-0">
                      {installed ? (
                        <>
                          <button
                            type="button"
                            onClick={() => toggleStremioAddon(installed.id, !installed.enabled)}
                            className={`min-h-[36px] px-3 rounded-xl text-xs font-semibold inline-flex items-center gap-1 border transition-colors ${
                              installed.enabled
                                ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/35'
                                : 'bg-white/5 text-slate-400 border-white/15'
                            }`}
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" />
                            <span>{installed.enabled ? 'Active' : 'Paused'}</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => removeStremioAddon(installed.id)}
                            aria-label={`Remove ${item.name}`}
                            className="h-9 w-9 rounded-xl bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300 flex items-center justify-center transition-colors"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          disabled={installingAddonSlug === item.slug}
                          onClick={() => void handleInstallStremioFromDir(item)}
                          className="min-h-[36px] px-3.5 rounded-xl bg-purple-600 hover:bg-purple-500 disabled:opacity-60 text-white text-xs font-semibold inline-flex items-center gap-1.5 transition-colors"
                        >
                          <Download className="h-3.5 w-3.5" />
                          <span>{installingAddonSlug === item.slug ? 'Adding...' : 'Install'}</span>
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* TAB 4: UNIFIED LIVE TV (STREMIO LIVE TV & SPORTS ADD-ONS) */}
      {directoryTab === 'live' && (
        <div className="space-y-5">
          {/* Action Toolbar */}
          <div className="rounded-2xl liquid-glass border border-white/[0.10] p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="space-y-0.5 min-w-0">
              <h2 className="text-sm font-semibold text-white">Live TV &amp; Sports Sources</h2>
              <p className="text-xs text-slate-400">
                Manage Live TV Stremio add-ons and sports broadcast providers in one workspace
              </p>
            </div>
            <div className="flex items-center gap-2 flex-wrap shrink-0">
              <button
                type="button"
                onClick={() => void handleProbeAllLive()}
                disabled={isProbingAllLive || unifiedLiveSources.length === 0}
                className="min-h-[44px] px-3.5 rounded-xl bg-emerald-500/15 hover:bg-emerald-500/25 disabled:opacity-50 border border-emerald-500/35 text-emerald-200 text-xs font-semibold inline-flex items-center gap-1.5 transition-colors"
              >
                <Activity className="h-4 w-4" />
                <span>{isProbingAllLive ? 'Probing Sources...' : 'Probe All Sources'}</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  setLiveFormError(null);
                  setShowLiveAddForm((v) => !v);
                }}
                className="min-h-[44px] px-4 rounded-xl bg-sky-600 hover:bg-sky-500 text-white text-xs font-semibold inline-flex items-center gap-1.5 transition-colors"
              >
                <Plus className="h-4 w-4" />
                <span>{showLiveAddForm ? 'Close Form' : 'Add Live Add-on'}</span>
              </button>
            </div>
          </div>

          {/* Inline Add Stremio Live Form */}
          {showLiveAddForm && (
            <form
              onSubmit={handleAddLiveSubmit}
              className="rounded-2xl liquid-glass border border-sky-500/30 p-4 sm:p-5 space-y-3.5"
            >
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <h3 className="text-sm font-semibold text-white">
                  Add Stremio Live TV Add-on
                </h3>
              </div>

              <input
                type="text"
                value={liveSourceName}
                onChange={(e) => setLiveSourceName(e.target.value)}
                placeholder="Add-on name (optional, e.g. Live Sports)"
                className="w-full min-h-[44px] px-3.5 rounded-xl bg-black/45 border border-white/[0.12] text-sm text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-sky-500"
              />

              <input
                type="text"
                value={liveSourceInput}
                onChange={(e) => setLiveSourceInput(e.target.value)}
                placeholder="Paste Stremio Live manifest.json or stremio:// URL"
                className="w-full min-h-[44px] px-3.5 rounded-xl bg-black/45 border border-white/[0.12] text-sm text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-sky-500 font-mono-tabular"
              />

              {liveFormError && (
                <div className="rounded-xl bg-red-500/10 border border-red-500/30 px-3.5 py-2 text-xs text-red-300 flex items-center gap-2">
                  <AlertTriangle className="h-4 w-4 shrink-0" />
                  <span>{liveFormError}</span>
                </div>
              )}

              <div className="flex items-center justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setShowLiveAddForm(false)}
                  className="min-h-[44px] px-4 rounded-xl bg-white/5 hover:bg-white/10 text-xs font-medium text-slate-300 transition-colors"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={isAddingLiveSource}
                  className="min-h-[44px] px-5 rounded-xl bg-sky-600 hover:bg-sky-500 disabled:opacity-50 text-xs font-semibold text-white inline-flex items-center gap-2 transition-colors"
                >
                  <Plus className="h-4 w-4" />
                  <span>{isAddingLiveSource ? 'Validating...' : 'Save Live Source'}</span>
                </button>
              </div>
            </form>
          )}

          {/* Installed Live Add-ons */}
          <div className="space-y-2.5">
            <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
              Installed Live TV Add-ons ({filteredLiveSources.length})
            </h2>

            {filteredLiveSources.length === 0 ? (
              <div className="rounded-2xl liquid-glass p-10 text-center space-y-2">
                <Tv className="h-8 w-8 text-slate-500 mx-auto" />
                <p className="text-sm font-semibold text-white">No Live TV add-ons installed</p>
                <p className="text-xs text-slate-400">
                  Install a Live TV &amp; Sports Stremio add-on below.
                </p>
              </div>
            ) : (
              <div className="space-y-2.5">
                {filteredLiveSources.map((src) => {
                  const probe = liveProbeMap[src.key];
                  const kindLabel = 'Stremio Live';
                  const channelLabel =
                    typeof (probe?.channelCount ?? src.channelCount) === 'number'
                      ? `${probe?.channelCount ?? src.channelCount} channels`
                      : src.version
                      ? `v${src.version}`
                      : '';
                  const metaLine = [
                    kindLabel,
                    channelLabel,
                    src.enabled ? 'Active' : 'Paused',
                    probe && probe.status !== 'idle' ? probe.detail : '',
                  ]
                    .filter(Boolean)
                    .join(' · ');

                  return (
                    <div
                      key={src.key}
                      className="perf-row ui-row-hover p-4 rounded-2xl liquid-glass border border-white/[0.10] flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                    >
                      <div className="flex items-center gap-3.5 min-w-0">
                        <div className="h-11 w-11 rounded-xl bg-sky-500/15 border border-sky-500/30 flex items-center justify-center shrink-0 overflow-hidden text-sky-300">
                          {src.logo ? (
                            <img
                              src={src.logo}
                              alt=""
                              className="h-8 w-8 object-contain"
                              loading="lazy"
                            />
                          ) : (
                            <Tv className="h-5 w-5" />
                          )}
                        </div>
                        <div className="min-w-0">
                          <h3 className="text-sm font-semibold text-white truncate">
                            {src.name}
                          </h3>
                          <p
                            className={`text-xs mt-0.5 truncate ${
                              probe?.status === 'online'
                                ? 'text-emerald-300'
                                : probe?.status === 'offline'
                                ? 'text-red-300'
                                : probe?.status === 'degraded'
                                ? 'text-amber-300'
                                : 'text-slate-400'
                            }`}
                          >
                            {metaLine}
                          </p>
                          <p className="text-[11px] text-slate-500 truncate mt-0.5 font-mono-tabular">
                            {src.description || src.url}
                          </p>
                        </div>
                      </div>

                      <div className="flex items-center gap-2 shrink-0 flex-wrap">
                        <button
                          type="button"
                          onClick={() => void handleProbeSingleLive(src)}
                          disabled={probe?.status === 'checking'}
                          className="min-h-[44px] px-3.5 rounded-xl bg-white/[0.06] hover:bg-white/[0.12] border border-white/15 text-xs font-semibold text-slate-200 inline-flex items-center gap-1.5 transition-colors disabled:opacity-50"
                        >
                          <Activity className="h-3.5 w-3.5 text-sky-400" />
                          <span>{probe?.status === 'checking' ? 'Probing...' : 'Probe'}</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => handleToggleLiveSource(src)}
                          className={`min-h-[44px] px-3.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 border transition-colors ${
                            src.enabled
                              ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/35'
                              : 'bg-white/5 text-slate-400 border-white/15'
                          }`}
                        >
                          <Power className="h-3.5 w-3.5" />
                          <span>{src.enabled ? 'Active' : 'Paused'}</span>
                        </button>
                        <button
                          type="button"
                          disabled={src.isBuiltIn}
                          onClick={() => handleDeleteLiveSource(src)}
                          title={src.isBuiltIn ? 'Built-in channel list cannot be deleted' : `Remove ${src.name}`}
                          aria-label={`Remove ${src.name}`}
                          className="min-h-[44px] min-w-[44px] rounded-xl bg-white/5 hover:bg-red-500/20 disabled:opacity-35 disabled:hover:bg-white/5 text-slate-400 hover:text-red-300 flex items-center justify-center transition-colors"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Recommended Live TV & Sports Stremio Add-ons */}
          <div className="space-y-2.5">
            <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
              Recommended Live TV &amp; Sports Add-ons ({directoryLiveStremioAddons.length})
            </h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {directoryLiveStremioAddons.map((item) => {
                const installed = installedByManifest.get(normalizeStremioUrlKey(item.manifestUrl));
                return (
                  <div
                    key={`live-dir-${item.id}`}
                    className="perf-row live-glass-card p-4 rounded-2xl liquid-glass border border-white/[0.10] flex items-center justify-between gap-3"
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <div className="h-11 w-11 rounded-xl bg-black/40 border border-white/[0.12] flex items-center justify-center shrink-0 overflow-hidden">
                        {item.logo ? (
                          <img
                            src={item.logo}
                            alt=""
                            className="h-8 w-8 object-contain"
                            loading="lazy"
                          />
                        ) : (
                          <Tv className="h-5 w-5 text-sky-400" />
                        )}
                      </div>
                      <div className="min-w-0">
                        <h3 className="text-sm font-semibold text-white truncate">{item.name}</h3>
                        <p className="text-xs text-slate-400 line-clamp-2 mt-0.5">
                          {item.description}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-1.5 shrink-0">
                      {installed ? (
                        <button
                          type="button"
                          onClick={() => toggleStremioAddon(installed.id, !installed.enabled)}
                          className={`min-h-[44px] px-3.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 border transition-colors ${
                            installed.enabled
                              ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/35'
                              : 'bg-white/5 text-slate-400 border-white/15'
                          }`}
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" />
                          <span>{installed.enabled ? 'Active' : 'Paused'}</span>
                        </button>
                      ) : (
                        <button
                          type="button"
                          disabled={installingAddonSlug === item.slug}
                          onClick={() => void handleInstallStremioFromDir(item)}
                          className="min-h-[44px] px-3.5 rounded-xl bg-sky-600 hover:bg-sky-500 disabled:opacity-60 text-white text-xs font-semibold inline-flex items-center gap-1.5 transition-colors"
                        >
                          <Download className="h-3.5 w-3.5" />
                          <span>{installingAddonSlug === item.slug ? 'Adding...' : 'Install'}</span>
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* TAB 5: STREAMING ALTERNATIVES DIRECTORY (46) & SELF-HOSTED BRIDGES */}
      {directoryTab === 'directory' && (
        <div className="space-y-6 ui-enter">
          {/* Self-Hosted Server Bridge Connector */}
          <form
            onSubmit={(e) => void handleSaveBridge(e)}
            className="rounded-2xl liquid-glass border border-amber-500/25 p-4 sm:p-5 space-y-4"
          >
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div>
                <h2 className="text-sm font-semibold text-white">Self-Hosted Bridge Connector</h2>
                <p className="text-xs text-slate-400">
                  Connect Prowlarr, Jackett, Jellyfin, Plex, Emby, Orion, or Xtream IPTV
                </p>
              </div>
              <span className="px-2.5 py-0.5 rounded-full bg-amber-500/15 text-amber-300 border border-amber-500/30 text-[10px] font-semibold w-fit">
                {customBridges.length} connected
              </span>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
              <select
                aria-label="Bridge Type"
                value={bridgeType}
                onChange={(e) => setBridgeType(e.target.value as CustomBridgeType)}
                className="min-h-[42px] px-3.5 rounded-xl bg-[#0D111C] border border-white/[0.12] text-xs font-medium text-white focus:outline-none focus:ring-2 focus:ring-amber-500"
              >
                <option value="prowlarr">Prowlarr (#12)</option>
                <option value="jackett">Jackett (#13)</option>
                <option value="jellyfin">Jellyfin (#26)</option>
                <option value="plex">Plex (#27)</option>
                <option value="emby">Emby (#28)</option>
                <option value="orion">Orionoid (#31/#46)</option>
                <option value="xtream">Xtream IPTV (#43/#44)</option>
              </select>
              <input
                type="text"
                value={bridgeName}
                onChange={(e) => setBridgeName(e.target.value)}
                placeholder="Label (optional)"
                className="min-h-[42px] px-3.5 rounded-xl bg-black/40 border border-white/[0.12] text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-amber-500"
              />
              <input
                type="url"
                value={bridgeBaseUrl}
                onChange={(e) => setBridgeBaseUrl(e.target.value)}
                placeholder="https://server.example.com"
                className="min-h-[42px] px-3.5 rounded-xl bg-black/40 border border-white/[0.12] text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-amber-500 font-mono-tabular sm:col-span-2"
              />
              {bridgeType === 'xtream' ? (
                <>
                  <input
                    type="text"
                    value={bridgeUsername}
                    onChange={(e) => setBridgeUsername(e.target.value)}
                    placeholder="Username"
                    className="min-h-[42px] px-3.5 rounded-xl bg-black/40 border border-white/[0.12] text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-amber-500"
                  />
                  <input
                    type="password"
                    value={bridgePassword}
                    onChange={(e) => setBridgePassword(e.target.value)}
                    placeholder="Password"
                    className="min-h-[42px] px-3.5 rounded-xl bg-black/40 border border-white/[0.12] text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-amber-500"
                  />
                </>
              ) : (
                <input
                  type="password"
                  value={bridgeApiKey}
                  onChange={(e) => setBridgeApiKey(e.target.value)}
                  placeholder="API Key / Token"
                  className="min-h-[42px] px-3.5 rounded-xl bg-black/40 border border-white/[0.12] text-xs text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-amber-500 sm:col-span-2"
                />
              )}
              <button
                type="submit"
                disabled={bridgeBusy}
                className="ui-tactile min-h-[42px] px-4 rounded-xl bg-amber-600 hover:bg-amber-500 disabled:opacity-50 text-xs font-semibold text-white inline-flex items-center justify-center gap-2 sm:col-span-2"
              >
                <Plus className="h-4 w-4" />
                <span>{bridgeBusy ? 'Testing...' : 'Test & Connect Server'}</span>
              </button>
            </div>

            {bridgeStatus && (
              <p className={`text-xs font-medium ${bridgeStatus.ok ? 'text-emerald-300' : 'text-red-300'}`}>
                {bridgeStatus.msg}
              </p>
            )}

            {customBridges.length > 0 && (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 pt-2 border-t border-white/[0.08]">
                {customBridges.map((srv) => (
                  <div
                    key={srv.id}
                    className="rounded-xl bg-black/35 border border-white/[0.08] px-3.5 py-2.5 flex items-center justify-between gap-2"
                  >
                    <div className="min-w-0">
                      <p className="text-xs font-semibold text-white truncate">
                        {srv.name}{' '}
                        <span className="text-[10px] uppercase text-amber-300">{srv.type}</span>
                      </p>
                      <p className="text-[11px] text-slate-400 truncate font-mono-tabular">{srv.baseUrl}</p>
                    </div>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <button
                        type="button"
                        onClick={() => setCustomBridges(storageService.toggleCustomBridgeServer(srv.id, !srv.enabled))}
                        className={`px-2.5 py-1 rounded-lg text-[10px] font-semibold border ${
                          srv.enabled
                            ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/35'
                            : 'bg-white/5 text-slate-400 border-white/15'
                        }`}
                      >
                        {srv.enabled ? 'On' : 'Off'}
                      </button>
                      <button
                        type="button"
                        onClick={() => setCustomBridges(storageService.removeCustomBridgeServer(srv.id))}
                        aria-label={`Remove ${srv.name}`}
                        className="h-7 w-7 rounded-lg bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300 flex items-center justify-center"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </form>

          {/* Category Filter Chips */}
          <div className="flex items-center gap-2 overflow-x-auto pb-1">
            {(
              [
                'All',
                'Streaming App',
                'Scraper & Indexer',
                'Debrid & P2P',
                'Media Server',
                'Live TV & IPTV',
              ] as const
            ).map((cat) => (
              <button
                key={cat}
                type="button"
                onClick={() => setDirectoryCategory(cat)}
                className={`min-h-[36px] px-3.5 rounded-xl text-xs font-medium whitespace-nowrap shrink-0 transition-colors ${
                  directoryCategory === cat
                    ? 'bg-amber-600 text-white shadow-md'
                    : 'bg-black/30 hover:bg-white/[0.08] text-slate-300 border border-white/[0.08]'
                }`}
              >
                {cat}
              </button>
            ))}
          </div>

          {/* 46-Entry Directory Grid */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            {filteredDirectoryEntries.map((entry) => {
              const manifestKey = entry.manifestUrl ? normalizeStremioUrlKey(entry.manifestUrl) : '';
              const installed = manifestKey ? installedByManifest.get(manifestKey) : undefined;
              return (
                <div
                  key={`pdf-alt-${entry.num}`}
                  className="perf-row live-glass-card rounded-2xl liquid-glass border border-white/[0.10] p-4 flex flex-col justify-between gap-3"
                >
                  <div className="space-y-1.5">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-[11px] font-mono-tabular text-slate-400">#{entry.num}</span>
                      <span
                        className={`px-2 py-0.5 rounded-full text-[10px] font-semibold border ${
                          entry.kind === 'builtin'
                            ? 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30'
                            : entry.kind === 'stremio'
                            ? 'bg-purple-500/15 text-purple-300 border-purple-500/30'
                            : entry.kind === 'bridge'
                            ? 'bg-amber-500/15 text-amber-300 border-amber-500/30'
                            : 'bg-white/[0.06] text-slate-300 border-white/10'
                        }`}
                      >
                        {entry.kind === 'builtin'
                          ? 'Built-in Live'
                          : entry.kind === 'stremio'
                          ? 'Stremio Ready'
                          : entry.kind === 'bridge'
                          ? 'Server Bridge'
                          : entry.category}
                      </span>
                    </div>
                    <h3 className="text-sm font-semibold text-white truncate">{entry.name}</h3>
                    <p className="text-[11px] text-slate-400 truncate font-mono-tabular">{entry.url}</p>
                  </div>

                  <div className="flex items-center gap-2">
                    {entry.manifestUrl && (
                      installed ? (
                        <button
                          type="button"
                          onClick={() => toggleStremioAddon(installed.id, !installed.enabled)}
                          className={`min-h-[34px] px-3 rounded-lg text-[11px] font-semibold border transition-colors ${
                            installed.enabled
                              ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/35'
                              : 'bg-white/5 text-slate-400 border-white/15'
                          }`}
                        >
                          {installed.enabled ? 'Active' : 'Paused'}
                        </button>
                      ) : (
                        <button
                          type="button"
                          disabled={installingAddonSlug === `pdf-${entry.num}`}
                          onClick={() =>
                            void handleInstallStremioFromDir({
                              id: `pdf-stremio-${entry.num}`,
                              slug: `pdf-${entry.num}`,
                              name: entry.name,
                              manifestUrl: entry.manifestUrl as string,
                              description: entry.category,
                              logo: '',
                              category: 'Streams',
                            })
                          }
                          className="min-h-[34px] px-3 rounded-lg bg-purple-600 hover:bg-purple-500 disabled:opacity-60 text-[11px] font-semibold text-white transition-colors"
                        >
                          {installingAddonSlug === `pdf-${entry.num}` ? 'Adding...' : 'Install Add-on'}
                        </button>
                      )
                    )}
                    {entry.bridgeType && (
                      <button
                        type="button"
                        onClick={() => {
                          setBridgeType(entry.bridgeType as CustomBridgeType);
                          setBridgeName(entry.name);
                          window.scrollTo({ top: 0, behavior: 'smooth' });
                        }}
                        className="min-h-[34px] px-3 rounded-lg bg-amber-500/20 hover:bg-amber-500/35 border border-amber-500/35 text-[11px] font-semibold text-amber-200 transition-colors"
                      >
                        Configure
                      </button>
                    )}
                    <a
                      href={entry.url}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="min-h-[34px] px-3 rounded-lg bg-white/[0.06] hover:bg-white/[0.12] border border-white/10 text-[11px] font-medium text-slate-200 inline-flex items-center transition-colors ml-auto"
                    >
                      Site
                    </a>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Add Repository / Addon Modal */}
      <AnimatePresence>
        {isAddModalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/85">
            <motion.div
              initial={{ opacity: 0, scale: 0.96, y: 10 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.96, y: 10 }}
              transition={{ duration: 0.18, ease: [0.16, 1, 0.3, 1] }}
              className="w-full max-w-lg rounded-2xl bg-[#101522]/95 p-6 space-y-5 border border-white/20 shadow-2xl"
            >
              <div className="flex items-start justify-between">
                <div>
                  <h2 className="text-lg font-bold text-white">Add Repository or Add-on</h2>
                  <p className="text-xs text-slate-400 mt-0.5">
                    Paste any CloudStream repo link/shortcode, <span className="text-emerald-400 font-mono">nuvioplugin.com</span> repo, or <span className="text-purple-400 font-mono">stremio-addons.net</span> manifest URL.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setIsAddModalOpen(false)}
                  className="h-8 w-8 rounded-lg bg-white/5 hover:bg-white/10 text-slate-400 hover:text-white flex items-center justify-center"
                >
                  ✕
                </button>
              </div>

              <form onSubmit={handleAddRepoSubmit} className="space-y-4">
                <div>
                  <label className="block text-xs font-semibold text-slate-300 mb-1.5">
                    Repository URL, Manifest URL, or Shortcode
                  </label>
                  <input
                    type="text"
                    value={repoInputUrl}
                    onChange={(e) => setRepoInputUrl(e.target.value)}
                    placeholder="https://nuvioplugin.com/ or https://stremio-addons.net/ or 864..."
                    className="w-full min-h-[44px] px-3.5 rounded-xl bg-black/40 border border-white/[0.12] text-sm text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-[#3B82F6] font-mono-tabular"
                  />
                </div>

                {/* Quick Shortcodes & Website Directory Installs */}
                <div className="space-y-1.5">
                  <p className="text-[11px] font-semibold text-slate-400 uppercase tracking-wider">
                    Quick Directory &amp; Shortcode Presets
                  </p>
                  <div className="flex items-center gap-2 flex-wrap">
                    {[
                      { code: 'https://nuvioplugin.com/', name: 'NuvioPlugin (11 Repos)' },
                      { code: 'https://stremio-addons.net/', name: 'Stremio Add-ons' },
                      { code: 'yoru', name: 'Yoru Nuvio' },
                      { code: '864', name: 'Phisher CS (89)' },
                      { code: 'csx', name: 'Megix CS (8)' },
                      { code: 'all', name: 'All CloudStream (500+)' },
                    ].map((item) => (
                      <button
                        key={item.code}
                        type="button"
                        onClick={() => setRepoInputUrl(item.code)}
                        className="px-2.5 py-1 rounded-lg bg-white/5 hover:bg-blue-600/30 border border-white/10 text-[11px] text-slate-300 hover:text-white transition-colors"
                      >
                        <span>{item.name}</span>
                      </button>
                    ))}
                  </div>
                </div>

                {addError && (
                  <div className="flex items-center justify-between gap-3 rounded-xl bg-red-500/10 border border-red-500/25 px-3 py-2">
                    <p className="text-xs text-red-300">{addError}</p>
                    <button
                      type="button"
                      onClick={() => void handleAddRepoSubmit()}
                      className="px-3 py-1 rounded-lg bg-red-500/25 hover:bg-red-500/40 text-xs font-semibold text-white whitespace-nowrap shrink-0"
                    >
                      Continue
                    </button>
                  </div>
                )}

                <div className="flex items-center justify-end gap-3 pt-2">
                  <button
                    type="button"
                    onClick={() => setIsAddModalOpen(false)}
                    className="min-h-[40px] px-4 rounded-xl bg-white/5 hover:bg-white/10 text-xs font-medium text-slate-300 transition-colors"
                  >
                    Cancel
                  </button>
                  <button
                    type="submit"
                    disabled={isAddingRepo}
                    className="min-h-[40px] px-5 rounded-xl bg-[#3B82F6] hover:bg-blue-500 disabled:opacity-50 text-xs font-semibold text-white inline-flex items-center gap-2 transition-colors"
                  >
                    {isAddingRepo && (
                      <div className="h-3 w-3 rounded-full border-2 border-white border-t-transparent animate-spin" />
                    )}
                    <span>Install Repository</span>
                  </button>
                </div>
              </form>
            </motion.div>
          </div>
        )}
      </AnimatePresence>
    </div>
  );
});
