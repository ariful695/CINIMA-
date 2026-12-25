import React, { useState } from 'react';
import {
  ArrowLeft,
  Bookmark,
  Check,
  Code2,
  Copy,
  Gauge,
  Globe,
  History,
  Palette,
  RefreshCw,
  ShieldCheck,
  SlidersHorizontal,
  Smartphone,
  Trash2,
  Wifi,
  LogOut,
  User as UserIcon,
} from 'lucide-react';
import { motion } from 'motion/react';
import { storageService } from '../services/storageService';
import { streamProviderService } from '../services/streamProviderService';
import { useAppState } from '../state/AppContext';
import { resolveApiUrl } from '../utils/apiBase';
import {
  auth,
  signOut,
  onAuthStateChanged,
  sendEmailVerification,
  reload,
  db,
  doc,
  getDoc,
  OperationType,
  handleFirestoreError,
  User,
} from '../lib/firebase';
import {
  MediaItem,
  THEME_ACCENTS,
  ThemeColor,
} from '../types/media';
import { MediaCard } from './MediaCard';
import { PWAInstallButton } from './PWAInstallButton';
import {
  HiddenVaultPasswordModal,
  HiddenVaultSection,
} from './HiddenVaultModal';

export const SettingsScreen: React.FC = React.memo(() => {
  const {
    watchlist,
    openServerPicker,
    clearWatchHistory,
    continueWatching,
    librarySubTab: subTab,
    setLibrarySubTab: setSubTab,
    setActiveTab,
    themeColor,
    setThemeColor,
    isUpdatingAddons,
    updateAllAddonsAndRepos,
    openLogin,
  } = useAppState();

  const [preferredQuality, setPreferredQuality] = useState(() =>
    storageService.getPreferredQuality()
  );
  const [playerBufferMb, setPlayerBufferMb] = useState<25 | 50 | 75 | 100>(() =>
    storageService.getPlayerBufferMb()
  );
  const [p2pEnabled, setP2pEnabled] = useState(() => storageService.getP2PTorrentEnabled());
  const [p2pPrebuffer, setP2pPrebuffer] = useState(() => storageService.getP2PPrebufferSizeMb());
  const [catalogStatus, setCatalogStatus] = useState<string | null>(null);
  const [cacheCleared, setCacheCleared] = useState(false);
  const [historyCleared, setHistoryCleared] = useState(false);
  const [copiedGradleCmd, setCopiedGradleCmd] = useState(false);
  const [dnsProfile, setDnsProfile] = useState(() => storageService.getDnsProfile());
  const [dnsTesting, setDnsTesting] = useState(false);
  const [dnsTestResult, setDnsTestResult] = useState<{
    cloudflareLatencyMs: number;
    googleLatencyMs: number;
    status: string;
  } | null>(null);
  const [vaultUnlocked, setVaultUnlocked] = useState(false);
  const [vaultModalOpen, setVaultModalOpen] = useState(false);
  const secretTapRef = React.useRef<{ count: number; lastAt: number }>({
    count: 0,
    lastAt: 0,
  });

  const openSecretPromptOrVault = () => {
    if (!vaultUnlocked) {
      setVaultModalOpen(true);
    }
  };

  const handleSecretTap = () => {
    const now = Date.now();
    const prev = secretTapRef.current;
    const count = now - prev.lastAt <= 2500 ? prev.count + 1 : 1;
    secretTapRef.current = { count, lastAt: now };
    if (count >= 5) {
      secretTapRef.current = { count: 0, lastAt: 0 };
      openSecretPromptOrVault();
    }
  };

  const handleTestDns = async () => {
    setDnsTesting(true);
    try {
      const res = await fetch('/api/dns/test');
      if (res.ok) {
        const data = await res.json();
        setDnsTestResult({
          cloudflareLatencyMs: data.cloudflareLatencyMs ?? -1,
          googleLatencyMs: data.googleLatencyMs ?? -1,
          status: data.status || 'online',
        });
      } else {
        setDnsTestResult({
          cloudflareLatencyMs: -1,
          googleLatencyMs: -1,
          status: 'error',
        });
      }
    } catch {
      setDnsTestResult({
        cloudflareLatencyMs: -1,
        googleLatencyMs: -1,
        status: 'error',
      });
    } finally {
      setDnsTesting(false);
    }
  };

  const accentHex = THEME_ACCENTS[themeColor]?.hex || '#E50914';

  const [currentUser, setCurrentUser] = useState<User | null>(() => auth.currentUser);
  const [userProfile, setUserProfile] = useState<{ displayName: string; photoURL: string; email: string } | null>(null);
  const [verificationNotice, setVerificationNotice] = useState<string | null>(null);
  const [verificationBusy, setVerificationBusy] = useState(false);

  const loadUserProfile = React.useCallback((user: User | null) => {
    setCurrentUser(user);
    if (!user) {
      setUserProfile(null);
      return;
    }
    const fallbackName = user.displayName?.trim() || user.email?.split('@')[0] || 'AVO User';
    const fallbackPhoto = user.photoURL?.trim() || '/avoplay-logo.png';
    setUserProfile({
      displayName: fallbackName,
      photoURL: fallbackPhoto,
      email: user.email || '',
    });

    if (!user.emailVerified) return;

    const userPath = `users/${user.uid}`;
    const userRef = doc(db, 'users', user.uid);
    void getDoc(userRef)
      .then((snap) => {
        if (snap.exists()) {
          const d = snap.data();
          setUserProfile({
            displayName: (user.displayName && user.displayName.trim()) || d.displayName || fallbackName,
            photoURL: (user.photoURL && user.photoURL.trim()) || d.photoURL || fallbackPhoto,
            email: user.email || '',
          });
        }
      })
      .catch((err) => {
        try {
          handleFirestoreError(err, OperationType.GET, userPath);
        } catch {
          // Keep Firebase Auth fallback already loaded into state
        }
      });
  }, []);

  React.useEffect(() => {
    const unsubscribe = onAuthStateChanged(auth, (user) => {
      loadUserProfile(user);
    });
    return () => unsubscribe();
  }, [loadUserProfile]);

  const handleResendVerification = async () => {
    if (!auth.currentUser) return;
    setVerificationBusy(true);
    setVerificationNotice(null);
    try {
      await sendEmailVerification(auth.currentUser);
      setVerificationNotice('Verification email sent. Check your inbox and spam folder.');
    } catch {
      setVerificationNotice('Could not send email right now. Please wait a minute and try again.');
    } finally {
      setVerificationBusy(false);
    }
  };

  const handleRefreshVerification = async () => {
    if (!auth.currentUser) return;
    setVerificationBusy(true);
    setVerificationNotice(null);
    try {
      await reload(auth.currentUser);
      const refreshed = auth.currentUser;
      loadUserProfile(refreshed);
      setVerificationNotice(
        refreshed?.emailVerified
          ? 'Email verified! Your Firebase profile sync is active.'
          : 'Not verified yet — click the link sent to your email first.'
      );
    } catch {
      setVerificationNotice('Could not refresh account status right now.');
    } finally {
      setVerificationBusy(false);
    }
  };

  const handleSignOut = async () => {
    try {
      await signOut(auth);
      setCurrentUser(null);
      setUserProfile(null);
    } catch {}
  };

  const handleCopyGradleCmd = () => {
    const cmd = 'npm run android:sync && cd android && ./gradlew assembleDebug';
    void navigator.clipboard?.writeText(cmd).catch(() => {});
    setCopiedGradleCmd(true);
    setTimeout(() => setCopiedGradleCmd(false), 2000);
  };

  const handleRefreshCatalog = async () => {
    setCatalogStatus(null);
    try {
      await updateAllAddonsAndRepos();
      streamProviderService.clearCache();
      setCatalogStatus('Stream catalog synced and optimized.');
    } catch {
      setCatalogStatus('Could not sync stream catalog right now.');
    }
  };

  const handleClearStreamCache = () => {
    streamProviderService.clearCache();
    setCacheCleared(true);
    setTimeout(() => setCacheCleared(false), 2200);
  };

  const handleClearHistory = () => {
    clearWatchHistory();
    setHistoryCleared(true);
    setTimeout(() => setHistoryCleared(false), 2200);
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

  return (
    <div className="max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-6">
      {/* Header & Sub-tab Switch */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => setActiveTab('home')}
            aria-label="Back to Home"
            className="lg:hidden h-10 w-10 rounded-full bg-white/[0.06] hover:bg-white/[0.12] border border-white/[0.12] flex items-center justify-center text-white shrink-0 ui-tactile"
          >
            <ArrowLeft className="h-4.5 w-4.5" />
          </button>
          <h1
            onClick={handleSecretTap}
            onDoubleClick={openSecretPromptOrVault}
            className="font-display text-2xl sm:text-3xl font-bold tracking-tight text-white select-none"
          >
            Profile &amp; Settings
          </h1>
        </div>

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
              <p className="text-xs text-slate-400">
                Save movies, series, and anime to access them quickly here.
              </p>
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
                onClick={handleClearHistory}
                className="min-h-[40px] px-4 py-2 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] border border-white/15 text-xs font-medium text-slate-100 ui-tactile whitespace-nowrap shrink-0"
              >
                {historyCleared ? 'Cleared' : 'Clear Watch History'}
              </button>
            </div>
          )}
        </div>
      )}

      {/* Sub-tab 2: Clean Streamlined Settings */}
      {subTab === 'settings' && (
        <div className="space-y-5 ui-enter">
          {currentUser ? (
            <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-4">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                <div className="flex items-center gap-4">
                  <div className="h-14 w-14 rounded-2xl overflow-hidden border-2 border-purple-500/40 bg-purple-600/20 flex items-center justify-center shrink-0 shadow-lg">
                    {userProfile?.photoURL ? (
                      <img
                        src={userProfile.photoURL}
                        alt={userProfile.displayName || 'Profile'}
                        referrerPolicy="no-referrer"
                        onError={(e) => {
                          e.currentTarget.src = '/avoplay-logo.png';
                        }}
                        className="h-full w-full object-cover"
                      />
                    ) : (
                      <UserIcon className="h-7 w-7 text-purple-300" />
                    )}
                  </div>
                  <div>
                    <h2 className="font-display text-lg font-bold text-white">
                      {userProfile?.displayName || currentUser.email?.split('@')[0] || 'AVO User'}
                    </h2>
                    <p className="text-xs text-slate-400 mt-0.5 flex flex-wrap items-center gap-1.5">
                      <span>{userProfile?.email || currentUser.email}</span>
                      <span aria-hidden="true">·</span>
                      <span className={currentUser.emailVerified ? 'text-emerald-300' : 'text-amber-300'}>
                        {currentUser.emailVerified ? 'Verified' : 'Email not verified'}
                      </span>
                    </p>
                  </div>
                </div>

                <button
                  type="button"
                  onClick={handleSignOut}
                  className="min-h-[40px] px-4 rounded-xl bg-red-500/20 hover:bg-red-500/30 border border-red-500/40 text-xs font-bold text-red-200 inline-flex items-center justify-center gap-2 transition-colors whitespace-nowrap shrink-0"
                >
                  <LogOut className="h-4 w-4" />
                  <span>Sign Out</span>
                </button>
              </div>

              {!currentUser.emailVerified && (
                <div className="rounded-xl bg-amber-500/10 border border-amber-500/30 p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div className="space-y-0.5">
                    <p className="text-xs font-semibold text-amber-200">
                      Verify your email to enable Firestore cloud profile sync
                    </p>
                    {verificationNotice && (
                      <p className="text-[11px] text-amber-100/80">{verificationNotice}</p>
                    )}
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    <button
                      type="button"
                      disabled={verificationBusy}
                      onClick={() => void handleResendVerification()}
                      className="min-h-[34px] px-3 rounded-lg bg-amber-500/20 hover:bg-amber-500/30 border border-amber-400/30 text-[11px] font-semibold text-amber-100 disabled:opacity-50"
                    >
                      Resend Link
                    </button>
                    <button
                      type="button"
                      disabled={verificationBusy}
                      onClick={() => void handleRefreshVerification()}
                      className="min-h-[34px] px-3 rounded-lg bg-white/10 hover:bg-white/20 border border-white/15 text-[11px] font-semibold text-white disabled:opacity-50"
                    >
                      I&apos;ve Verified
                    </button>
                  </div>
                </div>
              )}
            </section>
          ) : (
            <section className="rounded-2xl liquid-glass p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div className="flex items-center gap-3.5">
                <div className="h-12 w-12 rounded-2xl bg-purple-600/20 border border-purple-500/40 flex items-center justify-center shrink-0">
                  <UserIcon className="h-6 w-6 text-purple-300" />
                </div>
                <div>
                  <h2 className="font-display text-base sm:text-lg font-bold text-white">
                    AVOPLAY Account
                  </h2>
                  <p className="text-xs text-slate-400 mt-0.5">
                    Sign in with Google or Email to fetch your profile name &amp; avatar
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={openLogin}
                className="ui-tactile min-h-[42px] px-5 rounded-xl bg-gradient-to-r from-indigo-600 via-purple-600 to-pink-600 hover:opacity-95 text-xs font-bold text-white shadow-lg shadow-purple-600/25 whitespace-nowrap shrink-0"
              >
                Sign In / Create Account
              </button>
            </section>
          )}

          {/* Install as Android / Mobile App */}
          <PWAInstallButton variant="card" />

          {/* Appearance & Accent Theme */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-4">
            <div className="flex items-center gap-3">
              <div
                className="h-10 w-10 rounded-xl border border-white/[0.14] flex items-center justify-center shrink-0"
                style={{ backgroundColor: `${accentHex}22` }}
              >
                <Palette className="h-5 w-5" style={{ color: accentHex }} />
              </div>
              <div>
                <h2 className="font-display text-base sm:text-lg font-semibold text-white">
                  Appearance &amp; Accent
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Choose your primary highlight color across buttons and player controls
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
                        ? 'bg-white/[0.10] border-white/35 shadow-lg shadow-black/30'
                        : 'bg-black/30 border-white/[0.08] hover:bg-white/[0.06] text-slate-300'
                    }`}
                  >
                    <span
                      className="h-4 w-4 rounded-full shrink-0 shadow-sm"
                      style={{ backgroundColor: conf.hex }}
                    />
                    <span className={`text-xs sm:text-sm font-bold tracking-wide ${active ? 'text-white' : 'text-slate-300'}`}>
                      {col.toUpperCase()}
                    </span>
                    {active && (
                      <motion.span
                        layoutId="theme-active-liquid"
                        transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                        className="absolute inset-0 rounded-xl border-2 pointer-events-none"
                        style={{ borderColor: conf.hex }}
                      />
                    )}
                  </button>
                );
              })}
            </div>
          </section>

          {/* Playback & Video Quality */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-5">
            <div className="flex items-center gap-3">
              <div className="h-10 w-10 rounded-xl bg-white/[0.06] border border-white/[0.12] flex items-center justify-center shrink-0">
                <SlidersHorizontal className="h-5 w-5 text-sky-400" />
              </div>
              <div>
                <h2 className="font-display text-base sm:text-lg font-semibold text-white">
                  Playback &amp; Quality
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Configure default resolution and player memory buffer limits
                </p>
              </div>
            </div>

            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pt-1">
              <div>
                <p className="text-sm font-semibold text-white">Preferred Stream Quality</p>
                <p className="text-xs text-slate-400 mt-0.5">
                  Automatically selects your preferred resolution when available
                </p>
              </div>

              <select
                aria-label="Preferred Stream Quality"
                value={preferredQuality}
                onChange={(e) => {
                  setPreferredQuality(e.target.value);
                  storageService.setPreferredQuality(e.target.value);
                }}
                className="min-h-[42px] px-4 rounded-xl bg-[#0D111C] border border-white/[0.14] text-sm text-white focus:outline-none focus:ring-2 focus:ring-[#3B82F6]"
              >
                <option value="Auto">Auto (Adaptive Bitrate)</option>
                <option value="1080p">1080p Full HD</option>
                <option value="720p">720p HD</option>
                <option value="480p">480p Data Saver</option>
              </select>
            </div>

            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pt-4 border-t border-white/[0.08]">
              <div>
                <p className="text-sm font-semibold text-white">Player Buffer Cap</p>
                <p className="text-xs text-slate-400 mt-0.5">
                  Maximum in-memory pre-buffer size for smooth playback
                </p>
              </div>

              <div className="inline-flex items-center gap-1.5 p-1 rounded-xl bg-black/40 border border-white/[0.10] w-fit">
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
                      className={`ui-tactile min-h-[36px] px-3.5 rounded-lg text-xs font-mono-tabular font-semibold ${
                        active
                          ? 'text-white shadow-sm'
                          : 'text-slate-300 hover:text-white hover:bg-white/[0.06]'
                      }`}
                      style={active ? { backgroundColor: accentHex } : undefined}
                    >
                      {mb}M
                    </button>
                  );
                })}
              </div>
            </div>
          </section>

          {/* Streaming Engine & Cache */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-4">
            <div className="flex items-center gap-3">
              <div className="h-10 w-10 rounded-xl bg-white/[0.06] border border-white/[0.12] flex items-center justify-center shrink-0">
                <Gauge className="h-5 w-5 text-emerald-400" />
              </div>
              <div>
                <h2 className="font-display text-base sm:text-lg font-semibold text-white">
                  Streaming Engine &amp; Cache
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Manage adaptive streaming acceleration, pre-buffering, and cached stream links
                </p>
              </div>
            </div>

            <div className="flex items-center justify-between gap-4 pt-1">
              <div>
                <p className="text-sm font-semibold text-white">Adaptive Peer Streaming</p>
                <p className="text-xs text-slate-400 mt-0.5">
                  Pre-buffer high-bitrate streams sequentially with fast seek optimization
                </p>
              </div>

              <label className="relative inline-flex items-center cursor-pointer shrink-0">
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
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pt-4 border-t border-white/[0.08]">
                <span className="text-xs sm:text-sm text-slate-200 font-medium">
                  Pre-buffer Size (2–30 MB)
                </span>
                <select
                  aria-label="Stream Prebuffer Size"
                  value={p2pPrebuffer}
                  onChange={(e) => {
                    const val = Number(e.target.value);
                    setP2pPrebuffer(val);
                    storageService.setP2PPrebufferSizeMb(val);
                  }}
                  className="min-h-[42px] px-4 rounded-xl bg-[#0D111C] border border-white/[0.14] text-sm text-white focus:outline-none focus:ring-2 focus:ring-[#3B82F6]"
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

            {/* Secure DNS Engine (DoH) */}
            <div className="pt-4 border-t border-white/[0.08] space-y-3">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div className="flex items-center gap-2.5">
                  <Globe className="h-4 w-4 text-sky-400 shrink-0" />
                  <div>
                    <div className="flex items-center gap-2">
                      <p className="text-sm font-semibold text-white">Secure DNS Engine (DoH)</p>
                      <span className="px-1.5 py-0.5 rounded text-[10px] font-semibold bg-sky-500/15 text-sky-300 border border-sky-500/25">
                        Anti-Block Active
                      </span>
                    </div>
                    <p className="text-xs text-slate-400 mt-0.5">
                      Encrypted DNS-over-HTTPS bypasses ISP stream blocking &amp; resolves CDN hostnames
                    </p>
                  </div>
                </div>

                <div className="flex items-center gap-2">
                  <select
                    aria-label="Secure DNS Engine Mode"
                    value={dnsProfile}
                    onChange={(e) => {
                      const mode = e.target.value as 'auto' | 'cloudflare' | 'google' | 'quad9';
                      setDnsProfile(mode);
                      storageService.setDnsProfile(mode);
                    }}
                    className="min-h-[38px] px-3.5 rounded-xl bg-[#0D111C] border border-white/[0.14] text-xs font-medium text-white focus:outline-none focus:ring-2 focus:ring-[#3B82F6]"
                  >
                    <option value="auto">Auto (Cloudflare + Google DoH)</option>
                    <option value="cloudflare">Cloudflare DoH (1.1.1.1 Fast)</option>
                    <option value="google">Google Public DNS (8.8.8.8)</option>
                    <option value="quad9">Quad9 DoH (9.9.9.9 Filtered)</option>
                  </select>

                  <button
                    type="button"
                    onClick={() => void handleTestDns()}
                    disabled={dnsTesting}
                    className="ui-tactile min-h-[38px] px-3.5 rounded-xl bg-white/[0.08] hover:bg-white/[0.14] disabled:opacity-50 border border-white/15 text-xs font-semibold text-white inline-flex items-center gap-1.5 shrink-0"
                    title="Ping secure DNS servers"
                  >
                    <Wifi className={`h-3.5 w-3.5 ${dnsTesting ? 'animate-pulse text-sky-400' : 'text-slate-300'}`} />
                    <span>{dnsTesting ? 'Testing...' : 'Test DNS'}</span>
                  </button>
                </div>
              </div>

              {dnsTestResult && (
                <div className="flex flex-wrap items-center gap-3 p-2.5 rounded-xl bg-white/[0.03] border border-white/[0.08] text-xs">
                  <div className="flex items-center gap-1.5 text-slate-300">
                    <ShieldCheck className="h-3.5 w-3.5 text-emerald-400" />
                    <span>DNS Status:</span>
                    <span className={dnsTestResult.status === 'online' ? 'font-semibold text-emerald-400' : 'font-semibold text-amber-400'}>
                      {dnsTestResult.status === 'online' ? 'Operational & Protected' : 'Degraded'}
                    </span>
                  </div>
                  {dnsTestResult.cloudflareLatencyMs >= 0 && (
                    <span className="text-slate-400">
                      Cloudflare DoH:{' '}
                      <strong className="text-white font-mono">{dnsTestResult.cloudflareLatencyMs}ms</strong>
                    </span>
                  )}
                  {dnsTestResult.googleLatencyMs >= 0 && (
                    <span className="text-slate-400">
                      Google DoH:{' '}
                      <strong className="text-white font-mono">{dnsTestResult.googleLatencyMs}ms</strong>
                    </span>
                  )}
                </div>
              )}
            </div>

            <div className="pt-4 border-t border-white/[0.08] flex flex-wrap items-center justify-between gap-3">
              <div className="flex flex-wrap items-center gap-2.5">
                <button
                  type="button"
                  onClick={() => void handleRefreshCatalog()}
                  disabled={isUpdatingAddons}
                  className="ui-tactile min-h-[40px] px-4 rounded-xl bg-white/[0.08] hover:bg-white/[0.14] disabled:opacity-50 border border-white/15 text-xs font-semibold text-white inline-flex items-center gap-2"
                >
                  <RefreshCw className={`h-3.5 w-3.5 ${isUpdatingAddons ? 'animate-spin' : ''}`} />
                  <span>{isUpdatingAddons ? 'Syncing...' : 'Refresh Stream Catalog'}</span>
                </button>

                <button
                  type="button"
                  onClick={handleClearStreamCache}
                  className="ui-tactile min-h-[40px] px-4 rounded-xl bg-white/[0.06] hover:bg-white/[0.12] border border-white/12 text-xs font-semibold text-slate-200 inline-flex items-center gap-2"
                >
                  {cacheCleared ? (
                    <>
                      <Check className="h-3.5 w-3.5 text-emerald-400" />
                      <span className="text-emerald-300">Cache Cleared</span>
                    </>
                  ) : (
                    <>
                      <Trash2 className="h-3.5 w-3.5 text-slate-400" />
                      <span>Clear Stream Cache</span>
                    </>
                  )}
                </button>
              </div>

              {catalogStatus && (
                <p className="text-xs font-medium text-emerald-300">{catalogStatus}</p>
              )}
            </div>
          </section>

          {/* Storage & Watch History */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div className="flex items-center gap-3">
              <div className="h-10 w-10 rounded-xl bg-white/[0.06] border border-white/[0.12] flex items-center justify-center shrink-0">
                <History className="h-5 w-5 text-amber-400" />
              </div>
              <div>
                <h2 className="font-display text-base font-semibold text-white">
                  Watch History &amp; Resume Data
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  {continueWatching.length > 0
                    ? `${continueWatching.length} saved playback ${continueWatching.length === 1 ? 'position' : 'positions'}`
                    : 'No saved playback history'}
                </p>
              </div>
            </div>

            <button
              type="button"
              onClick={handleClearHistory}
              disabled={continueWatching.length === 0 && !historyCleared}
              className="ui-tactile min-h-[40px] px-4 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] disabled:opacity-45 border border-white/15 text-xs font-semibold text-white inline-flex items-center justify-center gap-2 whitespace-nowrap shrink-0"
            >
              {historyCleared ? (
                <>
                  <Check className="h-3.5 w-3.5 text-emerald-400" />
                  <span className="text-emerald-300">History Cleared</span>
                </>
              ) : (
                <>
                  <Trash2 className="h-3.5 w-3.5 text-slate-300" />
                  <span>Clear Watch History</span>
                </>
              )}
            </button>
          </section>

          {/* Native Android Project Export */}
          <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div className="flex items-start gap-3">
                <div className="h-10 w-10 rounded-xl bg-emerald-500/15 border border-emerald-500/35 flex items-center justify-center shrink-0">
                  <Smartphone className="h-5 w-5 text-emerald-400" />
                </div>
                <div>
                  <h2 className="font-display text-base sm:text-lg font-semibold text-white">
                    Native Android Build (Kotlin &amp; ExoPlayer)
                  </h2>
                  <p className="text-xs text-slate-400 mt-0.5">
                    AVOPLAY Android &bull; Media3 ExoPlayer &amp; Picture-in-Picture
                  </p>
                </div>
              </div>

              <a
                href={resolveApiUrl('/api/android/archive')}
                download="avoplay-android-studio-project.tar.gz"
                className="min-h-[40px] px-4 rounded-xl bg-emerald-500/20 hover:bg-emerald-500/30 border border-emerald-500/40 text-xs font-bold text-emerald-200 inline-flex items-center justify-center gap-2 transition-colors whitespace-nowrap shrink-0"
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

          {vaultUnlocked && (
            <HiddenVaultSection
              accentHex={accentHex}
              onLock={() => setVaultUnlocked(false)}
            />
          )}

          <div className="pt-2 text-center">
            <button
              type="button"
              onClick={handleSecretTap}
              onDoubleClick={openSecretPromptOrVault}
              className="text-[11px] font-medium text-slate-500/80 hover:text-slate-400 transition-colors select-none"
            >
              AVOPLAY Settings
            </button>
          </div>
        </div>
      )}

      <HiddenVaultPasswordModal
        open={vaultModalOpen}
        accentHex={accentHex}
        onClose={() => setVaultModalOpen(false)}
        onUnlocked={() => {
          setVaultModalOpen(false);
          setVaultUnlocked(true);
        }}
      />
    </div>
  );
});
