import React, { useState } from 'react';
import {
  Bookmark,
  Check,
  Code2,
  Copy,
  Download,
  ExternalLink,
  Layers,
  Plus,
  RefreshCw,
  Smartphone,
  Trash2,
  Tv,
  Zap,
} from 'lucide-react';
import {
  NUVIO_PLUGIN_REPOS,
  STREMIO_ADDONS_NET_DIRECTORY,
} from '../data/nuvioAndStremioCatalog';
import { storageService } from '../services/storageService';
import { streamProviderService } from '../services/streamProviderService';
import { normalizeStremioUrlKey, stremioAddonService } from '../services/stremioAddonService';
import { ProviderHealthEntry, useAppState } from '../state/AppContext';
import {
  MediaItem,
  THEME_ACCENTS,
  ThemeColor,
} from '../types/media';
import { motion } from 'motion/react';
import { MediaCard } from './MediaCard';
import { PWAInstallButton } from './PWAInstallButton';
import { TokenCreditStatusBadge } from './TokenCreditStatusBadge';

export const SettingsScreen: React.FC = React.memo(() => {
  const {
    watchlist,
    openServerPicker,
    clearWatchHistory,
    continueWatching,
    librarySubTab: subTab,
    setLibrarySubTab: setSubTab,
    openLibrarySection,
    themeColor,
    setThemeColor,
    stremioAddons,
    addStremioAddon,
    removeStremioAddon,
    toggleStremioAddon,
    installPopularStremioPack,
    nuvioRepos,
    installAllNuvioRepos,
    toggleNuvioRepo,
    removeNuvioRepo,
    cloudStreamRepos,
    installAllCloudStreamRepos,
    installByInput,
    isUpdatingAddons,
    updateAllAddonsAndRepos,
    providerHealthMap,
    isCheckingProviders,
    providerCheckError,
    providerHealthSummary,
    checkAllProvidersHealth,
  } = useAppState();

  const [preferredQuality, setPreferredQuality] = useState(() =>
    storageService.getPreferredQuality()
  );
  const [playerBufferMb, setPlayerBufferMb] = useState<25 | 50 | 75 | 100>(() =>
    storageService.getPlayerBufferMb()
  );
  const [p2pEnabled, setP2pEnabled] = useState(() => storageService.getP2PTorrentEnabled());
  const [p2pPrebuffer, setP2pPrebuffer] = useState(() => storageService.getP2PPrebufferSizeMb());

  // CloudStream / Nuvio / Stremio Repo install state
  const [newRepoUrl, setNewRepoUrl] = useState('');
  const [isInstallingRepo, setIsInstallingRepo] = useState(false);
  const [repoError, setRepoError] = useState<string | null>(null);
  const [repoSuccess, setRepoSuccess] = useState<string | null>(null);

  const [providerToggles, setProviderToggles] = useState(() =>
    storageService.getProviderToggles()
  );
  const [copiedGradleCmd, setCopiedGradleCmd] = useState(false);

  const handleCopyGradleCmd = () => {
    const cmd = 'npm run android:sync && cd android && ./gradlew assembleDebug';
    void navigator.clipboard?.writeText(cmd).catch(() => {});
    setCopiedGradleCmd(true);
    setTimeout(() => setCopiedGradleCmd(false), 2000);
  };

  const toggleProvider = (key: string) => {
    const updated = { ...providerToggles, [key]: !(providerToggles[key] ?? true) };
    setProviderToggles(updated);
    storageService.setProviderToggles(updated);
    streamProviderService.clearCache();
  };

  const renderStatusBadge = (statusInfo?: ProviderHealthEntry) => {
    if (!statusInfo) return null;
    if (statusInfo.status === 'checking') {
      return (
        <span className="px-2 py-0.5 rounded-full text-[10px] font-medium inline-flex items-center gap-1 shrink-0 bg-amber-500/15 text-amber-300 border border-amber-500/30">
          <span className="h-1.5 w-1.5 rounded-full bg-amber-400 animate-ping" />
          Checking...
        </span>
      );
    }
    const isDegraded =
      statusInfo.status === 'degraded' ||
      (statusInfo.status === 'online' &&
        typeof statusInfo.latency === 'number' &&
        statusInfo.latency >= 2500);
    if (statusInfo.status === 'online' || isDegraded) {
      return (
        <span
          title={statusInfo.detail || (isDegraded ? 'Degraded' : 'Healthy')}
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
          {typeof statusInfo.latency === 'number' && statusInfo.latency > 0
            ? ` (${statusInfo.latency}ms)`
            : ''}
        </span>
      );
    }
    return (
      <span
        title={statusInfo.detail || 'Endpoint unreachable'}
        className="px-2 py-0.5 rounded-full text-[10px] font-semibold inline-flex items-center gap-1 shrink-0 bg-red-500/15 text-red-300 border border-red-500/30"
      >
        <span className="h-1.5 w-1.5 rounded-full bg-red-400" />
        Offline{statusInfo.detail ? ` · ${statusInfo.detail}` : ''}
      </span>
    );
  };

  const checkAllProviderStatuses = async () => {
    await checkAllProvidersHealth({ includeDirectory: false, force: true });
  };

  const handleInstallRepository = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    const rawInput = newRepoUrl.trim();
    if (!rawInput) return;

    setIsInstallingRepo(true);
    setRepoError(null);
    setRepoSuccess(null);

    try {
      const res = await installByInput(rawInput);
      setRepoSuccess(res.message);
      setNewRepoUrl('');
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : 'Failed to fetch manifest or repository URL.';
      setRepoError(msg);
    } finally {
      setIsInstallingRepo(false);
    }
  };

  const handleUpdateAllAddons = async () => {
    setRepoError(null);
    setRepoSuccess(null);
    try {
      const counts = await updateAllAddonsAndRepos();
      setRepoSuccess(
        `Updated live manifests: ${counts.nuvioCount} Nuvio repos, ${counts.stremioCount} Stremio add-ons & ${counts.cloudStreamCount} CloudStream repos.`
      );
    } catch (err: unknown) {
      setRepoError(err instanceof Error ? err.message : 'Update check encountered a network error.');
    }
  };

  const handleInstallAllNuvioRepos = () => {
    setIsInstallingRepo(true);
    setRepoError(null);
    const updated = installAllNuvioRepos();
    const pluginTotal = updated.reduce((sum, r) => sum + r.plugins.length, 0);
    setRepoSuccess(`Installed all ${updated.length} NuvioPlugin.com repos (${pluginTotal} plugins).`);
    setIsInstallingRepo(false);
  };

  const handleInstallStremioDirectoryPack = async () => {
    setIsInstallingRepo(true);
    setRepoError(null);
    try {
      const count = await installPopularStremioPack();
      setRepoSuccess(`Installed ${count} live stream add-ons from Stremio-Addons.net!`);
    } catch {
      setRepoError('Failed to install Stremio directory pack.');
    } finally {
      setIsInstallingRepo(false);
    }
  };

  const handleInstallAllCloudStream = async () => {
    setIsInstallingRepo(true);
    setRepoError(null);
    try {
      const all = await installAllCloudStreamRepos();
      const total = all.reduce((sum, r) => sum + r.totalCount, 0);
      setRepoSuccess(`Installed all ${all.length} CloudStream repos (${total} plugins)!`);
    } catch {
      setRepoError('Failed to install CloudStream repos.');
    } finally {
      setIsInstallingRepo(false);
    }
  };

  const handleQuickInstallPreset = async (url: string, name: string) => {
    setIsInstallingRepo(true);
    setRepoError(null);
    setRepoSuccess(null);
    try {
      const addon = await stremioAddonService.fetchManifest(url, name);
      addStremioAddon(addon);
      setRepoSuccess(`Successfully installed ${addon.name}!`);
    } catch (err: unknown) {
      setRepoError(
        err instanceof Error
          ? err.message
          : `Failed to fetch valid Stremio manifest for ${name}.`
      );
    } finally {
      setIsInstallingRepo(false);
    }
  };

  const handleQuickPlay = (item: MediaItem) => {
    openServerPicker({
      mediaId: item.id,
      mediaType: item.mediaType,
      title: item.title,
      subtitle: item.mediaType === 'tv' ? 'Season 1 · Episode 1' : undefined,
      posterPath: item.posterPath,
      backdropPath: item.backdropPath,
      fallbackPoster: item.fallbackPoster,
      fallbackBackdrop: item.fallbackBackdrop,
      imdbId: item.imdbId,
      dejavuId: item.dejavuId,
      archiveIdentifier: item.archiveIdentifier,
      genreIds: item.genreIds,
      originalLanguage: item.originalLanguage,
      releaseYear: item.releaseDate ? parseInt(item.releaseDate.slice(0, 4), 10) || undefined : undefined,
      seasonNumber: item.mediaType === 'tv' ? 1 : undefined,
      episodeNumber: item.mediaType === 'tv' ? 1 : undefined,
      bengaliSerialSlug: item.bengaliSerialSlug,
    });
  };

  const totalNuvioPlugins = nuvioRepos.reduce((sum, r) => sum + r.plugins.length, 0);
  const totalCloudStreamDownloaded = cloudStreamRepos.reduce((sum, r) => sum + r.downloadedCount, 0);

  return (
    <div className="max-w-6xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-6">
      <TokenCreditStatusBadge />
      {/* Header & Sub-tab Switch */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <h1 className="font-display text-2xl sm:text-3xl font-bold tracking-tight text-white">
          My List &amp; Settings
        </h1>

        <div className="flex items-center gap-1.5 p-1 rounded-xl liquid-glass w-fit">
          <button
            type="button"
            onClick={() => setSubTab('mylist')}
            className={`relative min-h-[38px] px-4 py-1.5 rounded-lg text-xs sm:text-sm font-medium transition-colors whitespace-nowrap shrink-0 ${
              subTab === 'mylist'
                ? 'text-white'
                : 'text-slate-300 hover:text-white'
            }`}
          >
            {subTab === 'mylist' && (
              <motion.span
                layoutId="settings-tab-liquid"
                transition={{ type: 'spring', stiffness: 330, damping: 24, mass: 0.85 }}
                className="absolute inset-0 rounded-lg bg-white/[0.18] border border-white/30 shadow-[inset_0_1px_0_rgba(255,255,255,0.4)]"
              />
            )}
            <span className="relative z-10">My List ({watchlist.length})</span>
          </button>
          <button
            type="button"
            onClick={() => setSubTab('settings')}
            className={`relative min-h-[38px] px-4 py-1.5 rounded-lg text-xs sm:text-sm font-medium transition-colors whitespace-nowrap shrink-0 ${
              subTab === 'settings'
                ? 'text-white'
                : 'text-slate-300 hover:text-white'
            }`}
          >
            {subTab === 'settings' && (
              <motion.span
                layoutId="settings-tab-liquid"
                transition={{ type: 'spring', stiffness: 330, damping: 24, mass: 0.85 }}
                className="absolute inset-0 rounded-lg bg-white/[0.18] border border-white/30 shadow-[inset_0_1px_0_rgba(255,255,255,0.4)]"
              />
            )}
            <span className="relative z-10">Settings</span>
          </button>
        </div>
      </div>

      {/* Sub-tab 1: My List */}
      {subTab === 'mylist' && (
        <div className="space-y-8 ui-enter">
          {watchlist.length > 0 ? (
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6 gap-4 pt-1">
              {watchlist.map((item) => (
                <MediaCard
                  key={`watchlist-${item.mediaType}-${item.id}`}
                  item={item}
                  onQuickPlay={handleQuickPlay}
                  glassHover
                />
              ))}
            </div>
          ) : (
            <div className="rounded-2xl liquid-glass p-10 text-center space-y-2.5">
              <Bookmark className="h-9 w-9 text-slate-400 mx-auto" />
              <p className="text-base font-semibold text-white">Your list is empty</p>
            </div>
          )}

          {continueWatching.length > 0 && (
            <div className="rounded-2xl liquid-glass p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div>
                <h2 className="text-sm font-semibold text-white">
                  Watch History
                </h2>
                <p className="text-xs text-slate-300 mt-0.5">
                  {continueWatching.length} saved titles
                </p>
              </div>
              <button
                type="button"
                onClick={clearWatchHistory}
                className="min-h-[40px] px-4 py-2 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] border border-white/15 text-xs font-medium text-slate-100 ui-tactile whitespace-nowrap shrink-0"
              >
                Clear Watch History
              </button>
            </div>
          )}
        </div>
      )}

      {/* Sub-tab 2: App Settings */}
      {subTab === 'settings' && (
        <div className="space-y-8 ui-enter">
          {/* Install as Android / Mobile App */}
          <PWAInstallButton variant="card" />

          {/* Native Android Studio & Kotlin Codebase */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div className="flex items-start gap-3">
                <div className="h-10 w-10 rounded-xl bg-emerald-500/15 border border-emerald-500/35 flex items-center justify-center shrink-0">
                  <Smartphone className="h-5 w-5 text-emerald-400" />
                </div>
                <div>
                  <h2 className="font-display text-lg font-semibold text-white">
                    Native Android Studio Project (Kotlin &amp; ExoPlayer)
                  </h2>
                  <p className="text-xs sm:text-sm text-slate-400 mt-0.5">
                    Package <code className="text-slate-200">com.euthopiar.app</code> &bull; Native{' '}
                    <code className="text-slate-200">Media3 ExoPlayer</code>, OkHttp custom stream headers, Picture-in-Picture, <code className="text-slate-200">DownloadManager</code>, hardware back navigation, and deep links (<code className="text-slate-200">euthopiar://</code>).
                  </p>
                </div>
              </div>

              <a
                href="/api/android/archive"
                download="euthopiar-android-studio-project.tar.gz"
                className="min-h-[42px] px-4 rounded-xl bg-emerald-500/20 hover:bg-emerald-500/30 border border-emerald-500/40 text-xs sm:text-sm font-bold text-emerald-200 inline-flex items-center justify-center gap-2 transition-colors whitespace-nowrap shrink-0"
              >
                <Code2 className="h-4 w-4" />
                <span>Download /android Source</span>
              </a>
            </div>

            <div className="rounded-xl bg-black/40 border border-white/[0.10] p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <code className="text-xs font-mono-tabular text-slate-300 overflow-x-auto whitespace-nowrap">
                npm run android:sync &amp;&amp; cd android &amp;&amp; ./gradlew assembleDebug
              </code>
              <button
                type="button"
                onClick={handleCopyGradleCmd}
                className="min-h-[34px] px-3 rounded-lg bg-white/10 hover:bg-white/15 text-xs font-semibold text-white inline-flex items-center gap-1.5 whitespace-nowrap shrink-0"
              >
                {copiedGradleCmd ? (
                  <>
                    <Check className="h-3.5 w-3.5 text-emerald-400" />
                    <span>Copied</span>
                  </>
                ) : (
                  <>
                    <Copy className="h-3.5 w-3.5" />
                    <span>Copy Build Cmd</span>
                  </>
                )}
              </button>
            </div>
          </section>

          {/* Install Repository / CloudStream / Nuvio / Stremio Extension Manager */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="flex items-start gap-3">
                <div className="h-10 w-10 rounded-xl bg-black/35 border border-white/[0.12] flex items-center justify-center shrink-0">
                  <Download className="h-5 w-5 text-[#3B82F6]" />
                </div>
                <div>
                  <h2 className="font-display text-lg font-semibold text-white">
                    Install Repositories &amp; Extensions
                  </h2>
                  <p className="text-xs sm:text-sm text-slate-400 mt-0.5">
                    Paste URLs or shortcodes from CloudStream ({cloudStreamRepos.length} repos · {totalCloudStreamDownloaded} active), NuvioPlugin.com ({NUVIO_PLUGIN_REPOS.length} repos), or Stremio-Addons.net ({STREMIO_ADDONS_NET_DIRECTORY.length} add-ons).
                  </p>
                </div>
              </div>

              <div className="flex items-center gap-2 shrink-0 flex-wrap">
                <button
                  type="button"
                  onClick={() => void handleUpdateAllAddons()}
                  disabled={isUpdatingAddons}
                  className="min-h-[40px] px-3.5 rounded-xl bg-white/[0.08] hover:bg-white/[0.14] disabled:opacity-50 border border-white/15 text-xs font-semibold text-slate-100 inline-flex items-center gap-2 whitespace-nowrap transition-colors"
                >
                  <RefreshCw className={`h-3.5 w-3.5 ${isUpdatingAddons ? 'animate-spin' : ''}`} />
                  <span>{isUpdatingAddons ? 'Updating...' : 'Update Add-ons'}</span>
                </button>

                <button
                  type="button"
                  onClick={() => openLibrarySection('extensions')}
                  className="min-h-[40px] px-4 rounded-xl bg-[#3B82F6]/20 hover:bg-[#3B82F6]/30 border border-[#3B82F6]/40 text-xs font-semibold text-blue-200 inline-flex items-center gap-2 whitespace-nowrap transition-colors"
                >
                  <Layers className="h-3.5 w-3.5" />
                  <span>Open Extensions Hub</span>
                  <ExternalLink className="h-3 w-3" />
                </button>
              </div>
            </div>

            {/* Active Nuvio Repositories Summary */}
            {nuvioRepos.length > 0 && (
              <div className="space-y-2">
                <p className="text-xs font-semibold text-slate-400 uppercase tracking-wider">
                  NuvioPlugin Repositories ({nuvioRepos.filter((r) => r.enabled).length}/{nuvioRepos.length} Active · {totalNuvioPlugins} plugins)
                </p>
                <div className="divide-y divide-white/[0.06] rounded-xl bg-black/35 border border-white/[0.10]">
                  {nuvioRepos.map((repo) => (
                    <div
                      key={repo.id}
                      className="p-3.5 sm:p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                    >
                      <div className="min-w-0">
                        <div className="flex items-center gap-2 flex-wrap">
                          <p className="text-sm font-semibold text-white truncate">{repo.name}</p>
                          {renderStatusBadge(
                            providerHealthMap[`nuvio:${normalizeStremioUrlKey(repo.manifestUrl)}`]
                          )}
                          <span className="px-2 py-0.5 rounded-full bg-blue-500/15 text-[10px] text-blue-300 font-mono">
                            {repo.plugins.length} plugins
                          </span>
                        </div>
                        <p className="text-xs text-slate-400 truncate mt-0.5">
                          by {repo.author} &bull; {repo.description}
                        </p>
                      </div>

                      <div className="flex items-center gap-2 shrink-0">
                        <button
                          type="button"
                          onClick={() => toggleNuvioRepo(repo.id, !repo.enabled)}
                          className={`min-h-[36px] px-3 rounded-lg text-xs font-medium transition-colors ${
                            repo.enabled
                              ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                              : 'bg-white/5 text-slate-400 border border-white/10'
                          }`}
                        >
                          {repo.enabled ? 'Active' : 'Paused'}
                        </button>
                        <button
                          type="button"
                          onClick={() => removeNuvioRepo(repo.id)}
                          aria-label={`Remove ${repo.name}`}
                          className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300 transition-colors"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {/* Installed Stremio Addons List */}
            {stremioAddons.length > 0 && (
              <div className="space-y-2">
                <p className="text-xs font-semibold text-slate-400 uppercase tracking-wider">
                  Stremio Add-ons ({stremioAddons.filter((a) => a.enabled).length}/{stremioAddons.length} Active)
                </p>
                <div className="divide-y divide-white/[0.06] rounded-xl bg-black/35 border border-white/[0.10]">
                  {stremioAddons.map((addon) => (
                    <div
                      key={addon.id}
                      className="p-3.5 sm:p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                    >
                      <div className="min-w-0">
                        <div className="flex items-center gap-2 flex-wrap">
                          <p className="text-sm font-semibold text-white truncate">{addon.name}</p>
                          {renderStatusBadge(
                            providerHealthMap[`stremio:${normalizeStremioUrlKey(addon.manifestUrl)}`]
                          )}
                          <span className="px-2 py-0.5 rounded-full bg-white/[0.08] text-[10px] text-slate-300 font-mono">
                            v{addon.version || '1.0'}
                          </span>
                        </div>
                        <p className="text-xs text-slate-400 truncate mt-0.5">
                          {addon.description || addon.manifestUrl}
                        </p>
                      </div>

                      <div className="flex items-center gap-2 shrink-0">
                        <button
                          type="button"
                          onClick={() => toggleStremioAddon(addon.id, !addon.enabled)}
                          className={`min-h-[36px] px-3 rounded-lg text-xs font-medium transition-colors ${
                            addon.enabled
                              ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                              : 'bg-white/5 text-slate-400 border border-white/10'
                          }`}
                        >
                          {addon.enabled ? 'Active' : 'Paused'}
                        </button>
                        <button
                          type="button"
                          onClick={() => removeStremioAddon(addon.id)}
                          aria-label={`Remove ${addon.name}`}
                          className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg bg-white/5 hover:bg-red-500/20 text-slate-400 hover:text-red-300 transition-colors"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {/* Install form */}
            <form onSubmit={handleInstallRepository} className="space-y-3">
              <div className="flex flex-col sm:flex-row gap-3">
                <input
                  type="text"
                  value={newRepoUrl}
                  onChange={(e) => setNewRepoUrl(e.target.value)}
                  placeholder="nuvioplugin.com, stremio-addons.net/addons/..., cloudstreamrepo.com, or manifest.json"
                  className="flex-1 min-h-[44px] px-3.5 rounded-xl bg-black/35 border border-white/[0.12] text-sm text-white placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-[#3B82F6] font-mono-tabular"
                />
                <button
                  type="submit"
                  disabled={isInstallingRepo}
                  className="min-h-[44px] px-5 rounded-xl bg-[#3B82F6] hover:bg-blue-500 disabled:opacity-50 text-white text-sm font-semibold inline-flex items-center justify-center gap-2 transition-colors whitespace-nowrap"
                >
                  {isInstallingRepo ? (
                    <RefreshCw className="h-4 w-4 animate-spin" />
                  ) : (
                    <Plus className="h-4 w-4" />
                  )}
                  <span>Install Repository</span>
                </button>
              </div>

              {repoError && (
                <div className="flex items-center justify-between gap-3 rounded-xl bg-red-500/10 border border-red-500/25 px-3 py-2">
                  <p className="text-xs text-red-300">{repoError}</p>
                  <button
                    type="button"
                    onClick={() => void handleInstallRepository()}
                    className="px-3 py-1 rounded-lg bg-red-500/20 hover:bg-red-500/30 text-xs font-semibold text-white whitespace-nowrap shrink-0"
                  >
                    Retry
                  </button>
                </div>
              )}
              {repoSuccess && (
                <p className="text-xs text-emerald-400 px-1">{repoSuccess}</p>
              )}
            </form>

            {/* Quick Presets for NuvioPlugin / Stremio-Addons / CloudStream */}
            <div className="pt-2 space-y-2.5">
              <p className="text-xs font-semibold text-slate-400 uppercase tracking-wider">
                1-Click Directory Packs &amp; Popular Add-ons
              </p>
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
                <button
                  type="button"
                  onClick={handleInstallAllNuvioRepos}
                  className="p-3 rounded-xl bg-black/30 hover:bg-white/[0.08] border border-white/[0.08] text-left transition-colors flex items-center justify-between group"
                >
                  <div>
                    <p className="text-xs font-semibold text-white group-hover:text-[#3B82F6]">
                      NuvioPlugin.com Pack
                    </p>
                    <p className="text-[11px] text-slate-400 mt-0.5">All {NUVIO_PLUGIN_REPOS.length} repos &bull; 162 plugins</p>
                  </div>
                  <Zap className="h-4 w-4 text-slate-400 group-hover:text-[#3B82F6] shrink-0" />
                </button>
                <button
                  type="button"
                  onClick={() => void handleInstallStremioDirectoryPack()}
                  className="p-3 rounded-xl bg-black/30 hover:bg-white/[0.08] border border-white/[0.08] text-left transition-colors flex items-center justify-between group"
                >
                  <div>
                    <p className="text-xs font-semibold text-white group-hover:text-[#3B82F6]">
                      Stremio-Addons.net Pack
                    </p>
                    <p className="text-[11px] text-slate-400 mt-0.5">Live Torrentio, Peerflix &amp; Torz</p>
                  </div>
                  <Zap className="h-4 w-4 text-slate-400 group-hover:text-[#3B82F6] shrink-0" />
                </button>
                <button
                  type="button"
                  onClick={() => void handleInstallAllCloudStream()}
                  className="p-3 rounded-xl bg-black/30 hover:bg-white/[0.08] border border-white/[0.08] text-left transition-colors flex items-center justify-between group"
                >
                  <div>
                    <p className="text-xs font-semibold text-white group-hover:text-[#3B82F6]">
                      CloudStream 500+ Repos
                    </p>
                    <p className="text-[11px] text-slate-400 mt-0.5">27 repos &bull; 502 plugins</p>
                  </div>
                  <Zap className="h-4 w-4 text-slate-400 group-hover:text-[#3B82F6] shrink-0" />
                </button>
                <button
                  type="button"
                  onClick={() => void handleQuickInstallPreset('https://peerflix.mov/manifest.json', 'Peerflix')}
                  className="p-3 rounded-xl bg-black/30 hover:bg-white/[0.08] border border-white/[0.08] text-left transition-colors flex items-center justify-between group"
                >
                  <div>
                    <p className="text-xs font-semibold text-white group-hover:text-[#3B82F6]">Peerflix Streams</p>
                    <p className="text-[11px] text-slate-400 mt-0.5">Multi-language movie &amp; TV streams</p>
                  </div>
                  <Zap className="h-4 w-4 text-slate-400 group-hover:text-[#3B82F6] shrink-0" />
                </button>
                <button
                  type="button"
                  onClick={() => void handleQuickInstallPreset('https://torrentio.strem.fun/manifest.json', 'Torrentio')}
                  className="p-3 rounded-xl bg-black/30 hover:bg-white/[0.08] border border-white/[0.08] text-left transition-colors flex items-center justify-between group"
                >
                  <div>
                    <p className="text-xs font-semibold text-white group-hover:text-[#3B82F6]">Torrentio Streams</p>
                    <p className="text-[11px] text-slate-400 mt-0.5">High speed P2P sources</p>
                  </div>
                  <Zap className="h-4 w-4 text-slate-400 group-hover:text-[#3B82F6] shrink-0" />
                </button>
                <button
                  type="button"
                  onClick={() =>
                    void handleQuickInstallPreset(
                      'https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==/manifest.json',
                      'StremThru Torz (P2P)'
                    )
                  }
                  className="p-3 rounded-xl bg-black/30 hover:bg-white/[0.08] border border-white/[0.08] text-left transition-colors flex items-center justify-between group"
                >
                  <div>
                    <p className="text-xs font-semibold text-white group-hover:text-[#3B82F6]">StremThru Torz (P2P)</p>
                    <p className="text-[11px] text-slate-400 mt-0.5">Live crowdsourced P2P torrent links</p>
                  </div>
                  <Zap className="h-4 w-4 text-slate-400 group-hover:text-[#3B82F6] shrink-0" />
                </button>
              </div>
            </div>
          </section>

          {/* API & Stream Providers Configuration */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="flex items-start gap-3">
                <div className="h-10 w-10 rounded-xl bg-black/35 border border-white/[0.12] flex items-center justify-center shrink-0">
                  <Tv className="h-5 w-5 text-[#3B82F6]" />
                </div>
                <div>
                  <h2 className="font-display text-lg font-semibold text-white">
                    API &amp; Stream Providers Manager
                  </h2>
                  <p className="text-xs sm:text-sm text-slate-400 mt-0.5">
                    Configure, toggle, and run health status checks on all stream scrapers and API endpoints.
                  </p>
                </div>
              </div>

              <button
                type="button"
                onClick={() => void checkAllProviderStatuses()}
                disabled={isCheckingProviders}
                className="min-h-[40px] px-4 rounded-xl bg-emerald-500/15 hover:bg-emerald-500/25 disabled:opacity-50 border border-emerald-500/35 text-xs font-semibold text-emerald-200 inline-flex items-center gap-2 whitespace-nowrap shrink-0"
              >
                <RefreshCw className={`h-3.5 w-3.5 ${isCheckingProviders ? 'animate-spin' : ''}`} />
                <span>{isCheckingProviders ? 'Checking Providers...' : 'Check All Providers'}</span>
              </button>
            </div>

            {(providerHealthSummary || providerCheckError) && (
              <div className="rounded-xl bg-black/35 border border-white/[0.10] px-3.5 py-2.5 flex items-center justify-between gap-3 flex-wrap text-xs">
                {providerCheckError ? (
                  <>
                    <span className="text-red-300">{providerCheckError}</span>
                    <button
                      type="button"
                      onClick={() => void checkAllProviderStatuses()}
                      className="px-3 py-1 rounded-lg bg-red-500/25 hover:bg-red-500/40 text-white font-semibold"
                    >
                      Retry Check
                    </button>
                  </>
                ) : (
                  providerHealthSummary && (
                    <div className="flex items-center gap-2.5 flex-wrap">
                      <span className="text-slate-300 font-medium">All Providers Summary:</span>
                      <span className="px-2.5 py-0.5 rounded-full bg-emerald-500/15 text-emerald-300 border border-emerald-500/30 font-semibold">
                        {providerHealthSummary.online} Online
                      </span>
                      <span className="px-2.5 py-0.5 rounded-full bg-amber-500/15 text-amber-300 border border-amber-500/30 font-semibold">
                        {providerHealthSummary.degraded} Degraded
                      </span>
                      <span className="px-2.5 py-0.5 rounded-full bg-red-500/15 text-red-300 border border-red-500/30 font-semibold">
                        {providerHealthSummary.offline} Offline
                      </span>
                    </div>
                  )
                )}
              </div>
            )}

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {[
                { key: 'plaviohd', name: 'PlavioHD (Direct HD Movies & Series)', desc: 'Direct HTTPS 1080p/4K movies, series & multi-audio streams' },
                { key: 'hdhub', name: 'HdHub Hindi & Multi-Audio', desc: 'Hindi, dual-audio & English streams' },
                { key: 'cncverse', name: 'CNCVerse Bridge (Hindi & Multi)', desc: 'High-availability Hindi & dual-audio direct streams' },
                { key: 'nuvio', name: 'Nuvio & Hindi-Nuvio Scrapers', desc: 'HLS/MP4 scrapers including DesiFlix, NetMirror & Castle' },
                { key: 'cloudstream', name: 'CloudStream Hindi & Multi Plugins', desc: 'HDHub4u, MultiMovies, HindMoviez, 4KHDHub & more' },
                { key: 'torrentio', name: 'Torrentio P2P Scraper', desc: 'High speed torrent & seeders index' },
                { key: 'meteor', name: 'Meteor P2P Add-on', desc: 'Movies, series & anime P2P index' },
                { key: 'torrentsdb', name: 'TorrentsDB Indexer', desc: 'Multi-quality torrent mirrors' },
                { key: 'stremthru', name: 'StremThru Torz P2P', desc: 'Crowdsourced Torz P2P swarm links' },
                { key: 'filtorrent', name: 'Filtorrent P2P', desc: 'Multi-indexer P2P torrent aggregator' },
                { key: 'pipe', name: 'Pipe P2P Streams', desc: 'Fast workers-backed torrent stream index' },
                { key: 'ytztvio', name: 'Ytztvio Fast YTS P2P', desc: 'Lightweight high-seeder YTS P2P streams' },
                { key: 'torrentclaw', name: 'TorrentClaw P2P', desc: 'Verified P2P torrent index for movies & TV' },
                { key: 'bollywood', name: 'Bollywood Streams (Hindi P2P)', desc: 'Hindi, Punjabi & South dubbed P2P torrents' },
                { key: 'peerflix', name: 'Peerflix P2P Add-on', desc: 'Community multi-resolution P2P streams' },
                { key: 'icv', name: 'IlCorsaroViola P2P', desc: 'European & English P2P torrent index' },
                { key: 'cinemeta', name: 'Cinemeta Catalog', desc: 'Official metadata database' },
                { key: 'opensubtitles', name: 'OpenSubtitles v3', desc: 'Multi-language subtitle engine' },
                { key: 'bengali_serials', name: 'Zee Bangla & Bengali Serials', desc: 'Daily Zee Bangla serials (Kusum, Parineeta) & Sony AATH (Gopal Bhar)' },
              ].map((prov) => {
                const active = providerToggles[prov.key] ?? true;
                const statusInfo = providerHealthMap[`core:${prov.key}`];
                return (
                  <div
                    key={prov.key}
                    className="perf-row live-glass-card p-3.5 rounded-xl bg-black/35 border border-white/[0.10] flex items-center justify-between gap-3"
                  >
                    <div className="min-w-0 space-y-1">
                      <div className="flex items-center gap-2 flex-wrap">
                        <p className="text-sm font-semibold text-white truncate">{prov.name}</p>
                        {renderStatusBadge(statusInfo)}
                      </div>
                      <p className="text-xs text-slate-400 truncate">{prov.desc}</p>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        onClick={() => toggleProvider(prov.key)}
                        className={`ui-tactile min-h-[36px] px-3 rounded-lg text-xs font-medium ${
                          active
                            ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                            : 'bg-white/5 text-slate-400 border border-white/10'
                        }`}
                      >
                        {active ? 'Active' : 'Disabled'}
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          </section>

          {/* Theme Color Selection (PURPLE, RED, BLUE) */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-4">
            <div className="flex items-start gap-3">
              <div className="h-10 w-10 rounded-xl bg-black/35 border border-white/[0.12] flex items-center justify-center shrink-0">
                <div
                  className="h-5 w-5 rounded-full"
                  style={{ backgroundColor: THEME_ACCENTS[themeColor].hex }}
                />
              </div>
              <div>
                <h2 className="font-display text-lg font-semibold text-white">
                  App Theme Color
                </h2>
                <p className="text-xs sm:text-sm text-slate-400 mt-0.5">
                  Choose your preferred color accent for KinoStream.
                </p>
              </div>
            </div>

            <div className="grid grid-cols-3 gap-3">
              {(['red', 'purple', 'blue'] as ThemeColor[]).map((col) => {
                const conf = THEME_ACCENTS[col];
                const active = themeColor === col;
                return (
                  <button
                    key={col}
                    type="button"
                    onClick={() => setThemeColor(col)}
                    className={`ui-tactile relative min-h-[52px] px-4 py-3 rounded-xl border flex items-center justify-center gap-2.5 ${
                      active
                        ? 'bg-white/[0.12] border-white/40 shadow-[0_4px_20px_rgba(0,0,0,0.4)]'
                        : 'bg-black/30 border-white/[0.08] hover:bg-white/[0.06] text-slate-300'
                    }`}
                  >
                    <span
                      className="h-4 w-4 rounded-full shrink-0 shadow-sm"
                      style={{ backgroundColor: conf.hex }}
                    />
                    <span className={`text-sm font-bold ${active ? 'text-white' : 'text-slate-300'}`}>
                      {col.toUpperCase()}
                    </span>
                    {active && (
                      <motion.span
                        layoutId="theme-active-liquid"
                        transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                        className="absolute inset-0 rounded-xl border-2 pointer-events-none shadow-md"
                        style={{ borderColor: conf.hex }}
                      />
                    )}
                  </button>
                );
              })}
            </div>
          </section>

          {/* Playback Preferences */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div>
                <h2 className="text-sm font-semibold text-white">
                  Preferred Quality
                </h2>
              </div>

              <select
                aria-label="Preferred Stream Quality"
                value={preferredQuality}
                onChange={(e) => {
                  setPreferredQuality(e.target.value);
                  storageService.setPreferredQuality(e.target.value);
                }}
                className="min-h-[42px] px-4 rounded-xl bg-black/35 border border-white/[0.12] text-sm text-white focus:outline-none focus:ring-2 focus:ring-[#3B82F6]"
              >
                <option value="Auto">Auto (Adaptive Bitrate)</option>
                <option value="1080p">1080p Full HD</option>
                <option value="720p">720p HD</option>
                <option value="480p">480p Data Saver</option>
              </select>
            </div>

            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pt-3 border-t border-white/[0.08]">
              <div>
                <h2 className="text-sm font-semibold text-white">
                  Player Buffer Cap
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Max in-memory video pre-buffer cap for HLS and native ExoPlayer.
                </p>
              </div>

              <div className="inline-flex items-center gap-1.5 p-1 rounded-xl bg-black/40 border border-white/[0.10]">
                {([25, 50, 75, 100] as const).map((mb) => {
                  const active = playerBufferMb === mb;
                  return (
                    <button
                      key={mb}
                      type="button"
                      onClick={() => {
                        setPlayerBufferMb(mb);
                        storageService.setPlayerBufferMb(mb);
                      }}
                      className={`ui-tactile min-h-[36px] px-3 rounded-lg text-xs font-mono-tabular font-semibold ${
                        active
                          ? 'bg-[#3B82F6] text-white shadow-sm'
                          : 'text-slate-300 hover:text-white hover:bg-white/[0.06]'
                      }`}
                    >
                      {mb}M
                    </button>
                  );
                })}
              </div>
            </div>
          </section>

          {/* P2P Torrent Streaming Preferences */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 flex flex-col gap-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div>
                <h2 className="text-sm font-semibold text-white">
                  P2P Torrent Streaming (Torrentio & Peers)
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Find seeders and peers, pre-buffer sequentially, stream via HTTP 206, and re-prioritize on seek.
                </p>
              </div>

              <label className="relative inline-flex items-center cursor-pointer">
                <input
                  type="checkbox"
                  checked={p2pEnabled}
                  onChange={(e) => {
                    const val = e.target.checked;
                    setP2pEnabled(val);
                    storageService.setP2PTorrentEnabled(val);
                  }}
                  className="sr-only peer"
                />
                <div className="w-11 h-6 bg-black/50 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-gray-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-transform after:duration-150 transition-colors duration-150 peer-checked:bg-[#3B82F6]" />
              </label>
            </div>

            {p2pEnabled && (
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pt-3 border-t border-white/[0.08]">
                <span className="text-xs text-slate-300 font-medium">
                  Pre-buffer Size Selector (2–30 MB)
                </span>
                <select
                  aria-label="P2P Prebuffer Size"
                  value={p2pPrebuffer}
                  onChange={(e) => {
                    const val = Number(e.target.value);
                    setP2pPrebuffer(val);
                    storageService.setP2PPrebufferSizeMb(val);
                  }}
                  className="min-h-[42px] px-4 rounded-xl bg-black/35 border border-white/[0.12] text-sm text-white focus:outline-none focus:ring-2 focus:ring-[#3B82F6]"
                >
                  <option value={2}>2 MB (Recommended · Ultra fast)</option>
                  <option value={5}>5 MB (Balanced)</option>
                  <option value={10}>10 MB</option>
                  <option value={15}>15 MB</option>
                  <option value={20}>20 MB</option>
                  <option value={25}>25 MB</option>
                  <option value={30}>30 MB (Ultra stable)</option>
                </select>
              </div>
            )}
          </section>
        </div>
      )}
    </div>
  );
});
