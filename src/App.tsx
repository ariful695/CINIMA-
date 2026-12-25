import React from 'react';
import {
  Bookmark,
  HardDriveDownload,
  Home,
  Layers,
  PlayCircle,
  Search,
  Settings,
  Sparkles,
  Tv,
  Music2,
  Flame,
} from 'lucide-react';
import { AnimatePresence, MotionConfig, motion } from 'motion/react';
import { HomeScreen } from './components/HomeScreen';
import { PWAInstallButton } from './components/PWAInstallButton';
import { OfflineIndicator } from './components/OfflineIndicator';
import { AppProvider, useAppState } from './state/AppContext';
import { MusicProvider, useMusic } from './state/MusicContext';
import { nativeAndroidBridge } from './services/nativeAndroidBridge';
import { NavTab, THEME_ACCENTS } from './types/media';

const AnimeCatalogScreen = React.lazy(() =>
  import('./components/AnimeCatalogScreen').then((m) => ({ default: m.AnimeCatalogScreen }))
);
const CatalogGridScreen = React.lazy(() =>
  import('./components/CatalogGridScreen').then((m) => ({ default: m.CatalogGridScreen }))
);
const ExtensionsScreen = React.lazy(() =>
  import('./components/ExtensionsScreen').then((m) => ({ default: m.ExtensionsScreen }))
);
const LiveTvScreen = React.lazy(() =>
  import('./components/LiveTvScreen').then((m) => ({ default: m.LiveTvScreen }))
);
const MediaDetailsScreen = React.lazy(() =>
  import('./components/MediaDetailsScreen').then((m) => ({ default: m.MediaDetailsScreen }))
);
const SearchScreen = React.lazy(() =>
  import('./components/SearchScreen').then((m) => ({ default: m.SearchScreen }))
);
const ServerPickerModal = React.lazy(() =>
  import('./components/ServerPickerModal').then((m) => ({ default: m.ServerPickerModal }))
);
const SettingsScreen = React.lazy(() =>
  import('./components/SettingsScreen').then((m) => ({ default: m.SettingsScreen }))
);
const VideoPlayerScreen = React.lazy(() =>
  import('./components/VideoPlayerScreen').then((m) => ({ default: m.VideoPlayerScreen }))
);
const LoginScreen = React.lazy(() =>
  import('./components/LoginScreen').then((m) => ({ default: m.LoginScreen }))
);
const MusicScreen = React.lazy(() =>
  import('./components/music/MusicScreen').then((m) => ({ default: m.MusicScreen }))
);
const MusicMiniPlayer = React.lazy(() =>
  import('./components/music/MusicMiniPlayer').then((m) => ({ default: m.MusicMiniPlayer }))
);
const MusicPlayerModal = React.lazy(() =>
  import('./components/music/MusicPlayerModal').then((m) => ({ default: m.MusicPlayerModal }))
);
const MusicQueueModal = React.lazy(() =>
  import('./components/music/MusicQueueModal').then((m) => ({ default: m.MusicQueueModal }))
);
const MusicLyricsModal = React.lazy(() =>
  import('./components/music/MusicLyricsModal').then((m) => ({ default: m.MusicLyricsModal }))
);
const MusicQualityModal = React.lazy(() =>
  import('./components/music/MusicQualityModal').then((m) => ({ default: m.MusicQualityModal }))
);
import {
  auth,
  onAuthStateChanged,
  User,
  db,
  doc,
  getDoc,
  setDoc,
  updateDoc,
  serverTimestamp,
  OperationType,
  handleFirestoreError,
} from './lib/firebase';
import { User as UserIcon } from 'lucide-react';

const DOCK_ITEMS: Array<{
  id: NavTab;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}> = [
  { id: 'home', label: 'Home', icon: Home },
  { id: 'search', label: 'Search', icon: Search },
  { id: 'anime', label: 'Anime', icon: Flame },
  { id: 'music', label: 'Music', icon: Music2 },
  { id: 'live', label: 'Live TV', icon: Tv },
  { id: 'library', label: 'Profile & Settings', icon: Settings },
];

const LIQUID_SPRING = {
  type: 'spring' as const,
  stiffness: 320,
  damping: 22,
  mass: 0.85,
};

const AppShell: React.FC = () => {
  const {
    activeTab,
    setActiveTab,
    librarySubTab,
    openLibrarySection,
    selectedMedia,
    closeMediaDetails,
    playerSession,
    closePlayback,
    serverPickerTarget,
    closeServerPicker,
    themeColor,
    offlineDownloads,
    cinematicIntroTarget,
    cancelCinematicIntro,
    showLogin,
    openLogin,
    closeLogin,
  } = useAppState();

  const {
    currentTrack,
    isPlayerOpen,
    isLyricsOpen,
    isQueueOpen,
    isQualityModalOpen,
    activeMusicView,
    setActiveMusicView,
    closePlayer,
    closeLyrics,
    closeQueue,
    closeQualityModal,
  } = useMusic();

  const [visitedTabs, setVisitedTabs] = React.useState<Set<string>>(() => new Set(['home']));
  React.useEffect(() => {
    const viewKey = activeTab === 'library' ? `library:${librarySubTab}` : activeTab;
    setVisitedTabs((prev) => {
      if (prev.has(viewKey)) return prev;
      const next = new Set(prev);
      next.add(viewKey);
      return next;
    });
  }, [activeTab, librarySubTab]);

  const isMusicModalOpen = isPlayerOpen || isLyricsOpen || isQueueOpen || isQualityModalOpen;

  const accent = THEME_ACCENTS[themeColor || 'red'];

  const [navVisible, setNavVisible] = React.useState(true);
  const [scrolledDown, setScrolledDown] = React.useState(false);
  const lastScrollYRef = React.useRef(0);
  const [currentUser, setCurrentUser] = React.useState<User | null>(null);
  const [userProfile, setUserProfile] = React.useState<{
    displayName: string;
    photoURL: string;
    email: string;
  } | null>(null);

  React.useEffect(() => {
    let active = true;
    const unsubscribe = onAuthStateChanged(auth, (user) => {
      if (!active) return;
      setCurrentUser(user);
      if (!user) {
        setUserProfile(null);
        return;
      }

      const authName = user.displayName?.trim() || (user.email ? user.email.split('@')[0] : 'AVO User');
      const authPhoto = user.photoURL?.trim() || '/avoplay-logo.png';
      const authEmail = user.email || '';

      setUserProfile({
        displayName: authName,
        photoURL: authPhoto,
        email: authEmail,
      });

      if (!user.emailVerified) {
        return;
      }

      const userPath = `users/${user.uid}`;
      const userRef = doc(db, 'users', user.uid);
      void (async () => {
        try {
          const userSnap = await getDoc(userRef);
          if (!active) return;
          if (userSnap.exists()) {
            const data = userSnap.data();
            const syncedName =
              (user.displayName && user.displayName.trim()) ||
              (typeof data.displayName === 'string' && data.displayName.trim()) ||
              authName;
            const syncedPhoto =
              (user.photoURL && user.photoURL.trim()) ||
              (typeof data.photoURL === 'string' && data.photoURL.trim()) ||
              authPhoto;
            setUserProfile({
              displayName: syncedName,
              photoURL: syncedPhoto,
              email: authEmail,
            });
            try {
              await updateDoc(userRef, {
                displayName: syncedName.slice(0, 120),
                photoURL: syncedPhoto.slice(0, 1024),
                lastLoginAt: serverTimestamp(),
              });
            } catch (writeErr) {
              handleFirestoreError(writeErr, OperationType.UPDATE, userPath);
            }
          } else {
            try {
              await setDoc(userRef, {
                uid: user.uid,
                email: authEmail.slice(0, 254),
                displayName: authName.slice(0, 120),
                photoURL: authPhoto.slice(0, 1024),
                createdAt: serverTimestamp(),
                lastLoginAt: serverTimestamp(),
              });
            } catch (createErr) {
              handleFirestoreError(createErr, OperationType.CREATE, userPath);
            }
          }
        } catch (readErr) {
          try {
            handleFirestoreError(readErr, OperationType.GET, userPath);
          } catch {
            // Keep Firebase Auth fallback profile already set in state
          }
        }
      })();
    });
    return () => {
      active = false;
      unsubscribe();
    };
  }, []);

  React.useEffect(() => {
    void nativeAndroidBridge.setupSystemBars();
  }, []);

  const handleLogicalBack = React.useCallback((): boolean => {
    if (showLogin) {
      closeLogin();
      return true;
    }
    if (isLyricsOpen) {
      closeLyrics();
      return true;
    }
    if (isQueueOpen) {
      closeQueue();
      return true;
    }
    if (isQualityModalOpen) {
      closeQualityModal();
      return true;
    }
    if (isPlayerOpen) {
      closePlayer();
      return true;
    }
    if (cinematicIntroTarget) {
      cancelCinematicIntro();
      return true;
    }
    if (playerSession) {
      closePlayback();
      return true;
    }
    if (serverPickerTarget) {
      closeServerPicker();
      return true;
    }
    if (selectedMedia) {
      closeMediaDetails();
      return true;
    }
    if (activeTab === 'music' && activeMusicView !== 'home') {
      setActiveMusicView('home');
      return true;
    }
    if (activeTab !== 'home') {
      setActiveTab('home');
      return true;
    }
    return false;
  }, [
    showLogin,
    isLyricsOpen,
    isQueueOpen,
    isQualityModalOpen,
    isPlayerOpen,
    cinematicIntroTarget,
    playerSession,
    serverPickerTarget,
    selectedMedia,
    activeTab,
    activeMusicView,
    closeLogin,
    closeLyrics,
    closeQueue,
    closeQualityModal,
    closePlayer,
    cancelCinematicIntro,
    closePlayback,
    closeServerPicker,
    closeMediaDetails,
    setActiveMusicView,
    setActiveTab,
  ]);

  const handleLogicalBackRef = React.useRef(handleLogicalBack);
  React.useEffect(() => {
    handleLogicalBackRef.current = handleLogicalBack;
  }, [handleLogicalBack]);

  const navDepth =
    (activeTab !== 'home' ? 1 : 0) +
    (activeTab === 'music' && activeMusicView !== 'home' ? 1 : 0) +
    (selectedMedia ? 1 : 0) +
    (serverPickerTarget ? 1 : 0) +
    (playerSession ? 1 : 0) +
    (cinematicIntroTarget ? 1 : 0) +
    (isPlayerOpen ? 1 : 0) +
    (isQualityModalOpen ? 1 : 0) +
    (isQueueOpen ? 1 : 0) +
    (isLyricsOpen ? 1 : 0) +
    (showLogin ? 1 : 0);

  const pushedDepthRef = React.useRef(0);
  const ignorePopCountRef = React.useRef(0);

  // Sync in-app navigation stack with Browser History so Chrome/Android Back stays inside AVOPLAY without killing audio
  React.useEffect(() => {
    if (typeof window === 'undefined' || !window.history) return;
    if (navDepth > pushedDepthRef.current) {
      while (pushedDepthRef.current < navDepth) {
        pushedDepthRef.current += 1;
        window.history.pushState({ avoDepth: pushedDepthRef.current }, '');
      }
    } else if (navDepth < pushedDepthRef.current) {
      const diff = pushedDepthRef.current - navDepth;
      pushedDepthRef.current = navDepth;
      ignorePopCountRef.current += diff;
      window.history.go(-diff);
    }
  }, [navDepth]);

  React.useEffect(() => {
    if (typeof window === 'undefined') return;
    const onPopState = () => {
      if (ignorePopCountRef.current > 0) {
        ignorePopCountRef.current -= 1;
        return;
      }
      pushedDepthRef.current = Math.max(0, pushedDepthRef.current - 1);
      handleLogicalBackRef.current();
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  React.useEffect(() => {
    return nativeAndroidBridge.registerBackButtonHandler(() => handleLogicalBackRef.current());
  }, []);

  React.useEffect(() => {
    let rafId: number | null = null;
    const handleScroll = () => {
      if (rafId !== null) return;
      rafId = window.requestAnimationFrame(() => {
        rafId = null;
        const currentScrollY = window.scrollY;
        const nextScrolled = currentScrollY > 24;
        setScrolledDown((prev) => (prev === nextScrolled ? prev : nextScrolled));
        const delta = currentScrollY - lastScrollYRef.current;
        if (delta > 6 && currentScrollY > 40) {
          setNavVisible((prev) => (prev ? false : prev));
        } else if (delta < -6 || currentScrollY <= 24) {
          setNavVisible((prev) => (prev ? prev : true));
        }
        lastScrollYRef.current = currentScrollY;
      });
    };
    window.addEventListener('scroll', handleScroll, { passive: true });
    return () => {
      window.removeEventListener('scroll', handleScroll);
      if (rafId !== null) window.cancelAnimationFrame(rafId);
    };
  }, []);

  return (
    <div className="relative min-h-screen bg-[#07090E] text-slate-100 flex flex-col lg:flex-row overflow-x-clip">
      {/* Lightweight GPU-Composited Ambient Glow Backdrop (no CSS filter: blur) */}
      <div
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 overflow-hidden z-0 contain-strict"
      >
        <div
          className="liquid-blob-a absolute -top-40 -left-32 h-[540px] w-[540px] rounded-full opacity-[0.22]"
          style={{
            background: `radial-gradient(circle, rgba(${accent.glowRgb},0.45) 0%, rgba(${accent.glowRgb},0.12) 45%, transparent 70%)`,
          }}
        />
        <div
          className="liquid-blob-b absolute -bottom-44 -right-32 h-[580px] w-[580px] rounded-full opacity-[0.22]"
          style={{
            background: `radial-gradient(circle, rgba(${accent.glowRgb},0.35) 0%, rgba(${accent.glowRgb},0.10) 45%, transparent 70%)`,
          }}
        />
        <div
          className="liquid-blob-c absolute top-1/3 left-1/2 -translate-x-1/2 h-[420px] w-[420px] rounded-full opacity-[0.14]"
          style={{
            background: 'radial-gradient(circle, rgba(6,182,212,0.4) 0%, transparent 70%)',
          }}
        />
      </div>

      {/* Desktop Translucent Liquid Glass Side Rail */}
      <aside className="relative z-10 hidden lg:flex lg:flex-col lg:w-56 lg:shrink-0 lg:sticky lg:top-0 lg:h-screen bg-[#0B0E16]/95 border-r border-white/[0.09] px-4 py-6 justify-between">
        <div className="space-y-7">
          <button
            type="button"
            onClick={() => setActiveTab('home')}
            className="px-2 text-left flex items-center gap-3 group transition-transform active:scale-95"
            aria-label="AVOPLAY Home"
          >
            <img
              src="/avoplay-logo.png"
              alt="AVOPLAY"
              className="h-9 w-9 rounded-xl object-contain shadow-md shadow-cyan-500/20 group-hover:scale-105 transition-transform"
            />
            <span className="font-display text-xl font-extrabold tracking-[0.16em] text-white whitespace-nowrap uppercase">
              AVOPLAY
            </span>
          </button>

          <nav className="space-y-1.5" aria-label="Primary navigation">
            {DOCK_ITEMS.map((item) => {
              const Icon = item.icon;
              const active =
                item.id === 'library'
                  ? activeTab === 'library' && librarySubTab === 'settings'
                  : activeTab === item.id;
              return (
                <motion.button
                  key={item.id}
                  whileTap={{ scale: 0.96 }}
                  type="button"
                  onClick={() => {
                    if (item.id === 'library') {
                      openLibrarySection('settings');
                    } else {
                      setActiveTab(item.id);
                    }
                  }}
                  className={`relative w-full min-h-[44px] px-3.5 py-2.5 rounded-xl text-sm font-medium flex items-center gap-3 transition-colors whitespace-nowrap shrink-0 ${
                    active
                      ? 'text-slate-900 font-bold'
                      : 'text-slate-400 hover:text-slate-100 hover:bg-white/[0.04]'
                  }`}
                >
                  {active && (
                    <motion.span
                      layoutId="desktop-nav-liquid"
                      transition={LIQUID_SPRING}
                      className="absolute inset-0 rounded-xl bg-white shadow-[0_4px_16px_rgba(255,255,255,0.25)]"
                    />
                  )}
                  <Icon
                    className={`relative z-10 h-5 w-5 shrink-0 ${
                      active ? 'text-slate-900' : 'text-slate-400'
                    }`}
                  />
                  <span className="relative z-10">{item.label}</span>
                </motion.button>
              );
            })}

            <motion.button
              whileTap={{ scale: 0.96 }}
              type="button"
              onClick={() => openLibrarySection('mylist')}
              className={`relative w-full min-h-[44px] px-3.5 py-2.5 rounded-xl text-sm font-medium flex items-center gap-3 transition-colors whitespace-nowrap shrink-0 ${
                activeTab === 'library' && librarySubTab === 'mylist'
                  ? 'text-white'
                  : 'text-slate-400 hover:text-slate-100 hover:bg-white/[0.04]'
              }`}
            >
              {activeTab === 'library' && librarySubTab === 'mylist' && (
                <motion.span
                  layoutId="desktop-nav-liquid"
                  transition={LIQUID_SPRING}
                  className="absolute inset-0 rounded-xl bg-white/[0.11] border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.22),0_8px_24px_rgba(0,0,0,0.3)]"
                />
              )}
              <Bookmark
                className={`relative z-10 h-5 w-5 shrink-0 ${
                  activeTab === 'library' && librarySubTab === 'mylist'
                    ? 'text-[#E50914]'
                    : 'text-slate-400'
                }`}
              />
              <span className="relative z-10">My List</span>
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.96 }}
              type="button"
              onClick={() => openLibrarySection('downloads')}
              className={`relative w-full min-h-[44px] px-3.5 py-2.5 rounded-xl text-sm font-medium flex items-center justify-between gap-2 transition-colors whitespace-nowrap shrink-0 ${
                activeTab === 'library' && librarySubTab === 'downloads'
                  ? 'text-white'
                  : 'text-slate-400 hover:text-slate-100 hover:bg-white/[0.04]'
              }`}
            >
              {activeTab === 'library' && librarySubTab === 'downloads' && (
                <motion.span
                  layoutId="desktop-nav-liquid"
                  transition={LIQUID_SPRING}
                  className="absolute inset-0 rounded-xl bg-white/[0.11] border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.22),0_8px_24px_rgba(0,0,0,0.3)]"
                />
              )}
              <span className="relative z-10 flex items-center gap-3">
                <HardDriveDownload
                  className={`h-5 w-5 shrink-0 ${
                    activeTab === 'library' && librarySubTab === 'downloads'
                      ? 'text-emerald-400'
                      : 'text-slate-400'
                  }`}
                />
                <span>Downloads</span>
              </span>
              {offlineDownloads.length > 0 && (
                <span className="relative z-10 text-xs font-mono-tabular text-slate-300">
                  {offlineDownloads.length}
                </span>
              )}
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.96 }}
              type="button"
              onClick={() => openLibrarySection('extensions')}
              className={`relative w-full min-h-[44px] px-3.5 py-2.5 rounded-xl text-sm font-medium flex items-center gap-3 transition-colors whitespace-nowrap shrink-0 ${
                activeTab === 'library' && librarySubTab === 'extensions'
                  ? 'text-white'
                  : 'text-slate-400 hover:text-slate-100 hover:bg-white/[0.04]'
              }`}
            >
              {activeTab === 'library' && librarySubTab === 'extensions' && (
                <motion.span
                  layoutId="desktop-nav-liquid"
                  transition={LIQUID_SPRING}
                  className="absolute inset-0 rounded-xl bg-white/[0.11] border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.22),0_8px_24px_rgba(0,0,0,0.3)]"
                />
              )}
              <Layers
                className={`relative z-10 h-5 w-5 shrink-0 ${
                  activeTab === 'library' && librarySubTab === 'extensions'
                    ? 'text-blue-400'
                    : 'text-slate-400'
                }`}
              />
              <span className="relative z-10">Extensions</span>
            </motion.button>
          </nav>
        </div>

        <div className="pt-4 border-t border-white/[0.08] space-y-2">
          <PWAInstallButton variant="sidebar" />
          <button
            type="button"
            onClick={openLogin}
            className="w-full min-h-[42px] px-3 py-2 rounded-xl bg-purple-600/20 hover:bg-purple-600/30 border border-purple-500/40 text-xs font-bold text-purple-200 flex items-center gap-2.5 transition-colors whitespace-nowrap"
          >
            {userProfile?.photoURL ? (
              <img
                src={userProfile.photoURL}
                alt={userProfile.displayName}
                referrerPolicy="no-referrer"
                onError={(e) => {
                  e.currentTarget.src = '/avoplay-logo.png';
                }}
                className="h-6 w-6 rounded-full object-cover shrink-0 border border-white/20"
              />
            ) : (
              <UserIcon className="h-4 w-4 text-purple-400 shrink-0" />
            )}
            <span className="truncate">{userProfile ? userProfile.displayName : currentUser ? (currentUser.email || 'Account') : 'Sign In / Register'}</span>
          </button>
        </div>
      </aside>

      {showLogin && (
        <React.Suspense fallback={null}>
          <LoginScreen
            onSuccess={closeLogin}
            onSkip={closeLogin}
          />
        </React.Suspense>
      )}

      {/* Mobile Compact Header (visible on Home & Anime tabs, hidden on movies, live tv, and settings) */}
      {(activeTab === 'home' || activeTab === 'anime') && (
        <header
          className={`lg:hidden fixed top-0 inset-x-0 z-30 h-[56px] px-4 flex items-center justify-between will-change-transform transition-[transform,opacity,background-color,border-color] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
            navVisible
              ? 'translate-y-0 opacity-100 pointer-events-auto'
              : '-translate-y-full opacity-0 pointer-events-none'
          } ${
            !scrolledDown
              ? 'bg-gradient-to-b from-black/75 via-black/35 to-transparent border-b border-transparent'
              : 'bg-[#07090E]/92 backdrop-blur-md border-b border-white/[0.09]'
          }`}
        >
          <button
            type="button"
            onClick={() => setActiveTab('home')}
            className="flex items-center gap-2.5 shrink-0 group transition-transform active:scale-95"
            aria-label="AVOPLAY Home"
          >
            <img
              src="/avoplay-logo.png"
              alt="AVOPLAY"
              className="h-8 w-8 rounded-lg object-contain shadow-sm group-hover:scale-105 transition-transform"
            />
            <span className="font-display text-base sm:text-lg font-extrabold tracking-[0.20em] text-white whitespace-nowrap uppercase drop-shadow-sm">
              AVOPLAY
            </span>
          </button>

          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={() => setActiveTab('search')}
              aria-label="Search catalog"
              className="h-10 w-10 flex items-center justify-center rounded-full bg-[#0D1220]/88 hover:bg-[#172038] border border-white/20 text-white shadow-sm active:scale-95 transition-[transform,background-color] duration-150 ui-tactile"
            >
              <Search className="h-4.5 w-4.5" />
            </button>
            <button
              type="button"
              onClick={() => openLibrarySection('settings')}
              aria-label="Profile & Settings"
              className="h-10 w-10 rounded-full overflow-hidden border-2 border-white/40 hover:border-white/75 bg-gradient-to-br from-indigo-300 via-sky-200 to-purple-300 flex items-center justify-center shadow-md shadow-indigo-500/10 active:scale-95 transition-[transform,border-color,box-shadow] duration-200"
            >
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
                <svg
                  viewBox="0 0 36 36"
                  fill="none"
                  aria-hidden="true"
                  className="h-full w-full"
                >
                  <circle cx="18" cy="18" r="18" fill="#C7D2FE" />
                  <circle cx="18" cy="14" r="6" fill="#7C3AED" opacity="0.8" />
                  <path
                    d="M7 33C8.8 26.8 13 23.5 18 23.5C23 23.5 27.2 26.8 29 33"
                    fill="#4F46E5"
                    opacity="0.85"
                  />
                </svg>
              )}
            </button>
          </div>
        </header>
      )}

      {/* Main Content Area — cached visited tabs with zero-lag GPU switch */}
      <main className="relative z-10 flex-1 min-w-0 pb-24 lg:pb-6">
        <React.Suspense fallback={<div className="min-h-[60vh] bg-[#07090E]" />}>
          {visitedTabs.has('home') && (
            <div className={activeTab === 'home' ? 'ui-enter' : 'hidden'} aria-hidden={activeTab !== 'home'}>
              <HomeScreen />
            </div>
          )}
          {visitedTabs.has('movies') && (
            <div className={activeTab === 'movies' ? 'ui-enter' : 'hidden'} aria-hidden={activeTab !== 'movies'}>
              <CatalogGridScreen mediaType="movie" />
            </div>
          )}
          {visitedTabs.has('anime') && (
            <div className={activeTab === 'anime' ? 'ui-enter' : 'hidden'} aria-hidden={activeTab !== 'anime'}>
              <AnimeCatalogScreen />
            </div>
          )}
          {visitedTabs.has('music') && (
            <div className={activeTab === 'music' ? 'ui-enter' : 'hidden'} aria-hidden={activeTab !== 'music'}>
              <MusicScreen />
            </div>
          )}
          {visitedTabs.has('live') && (
            <div className={activeTab === 'live' ? 'ui-enter' : 'hidden'} aria-hidden={activeTab !== 'live'}>
              <LiveTvScreen />
            </div>
          )}
          {visitedTabs.has('search') && (
            <div className={activeTab === 'search' ? 'ui-enter' : 'hidden'} aria-hidden={activeTab !== 'search'}>
              <SearchScreen />
            </div>
          )}
          {(visitedTabs.has('library:settings') ||
            visitedTabs.has('library:mylist') ||
            visitedTabs.has('library:downloads')) && (
            <div
              className={
                activeTab === 'library' &&
                (librarySubTab === 'settings' ||
                  librarySubTab === 'mylist' ||
                  librarySubTab === 'downloads')
                  ? 'ui-enter'
                  : 'hidden'
              }
              aria-hidden={
                !(
                  activeTab === 'library' &&
                  (librarySubTab === 'settings' ||
                    librarySubTab === 'mylist' ||
                    librarySubTab === 'downloads')
                )
              }
            >
              <SettingsScreen />
            </div>
          )}
          {visitedTabs.has('library:extensions') && (
            <div
              className={activeTab === 'library' && librarySubTab === 'extensions' ? 'ui-enter' : 'hidden'}
              aria-hidden={!(activeTab === 'library' && librarySubTab === 'extensions')}
            >
              <ExtensionsScreen />
            </div>
          )}
        </React.Suspense>
      </main>

      {/* Global persistent mini player & modals mounted when a track or music modal is active so exit animations play smoothly */}
      {(currentTrack || isMusicModalOpen) && (
        <React.Suspense fallback={null}>
          <MusicMiniPlayer />
          <MusicPlayerModal />
          {isQueueOpen && <MusicQueueModal />}
          {isLyricsOpen && <MusicLyricsModal />}
          {isQualityModalOpen && <MusicQualityModal />}
        </React.Suspense>
      )}

      {/* Floating Smooth Animated Mobile Navigation Dock (Settings merged into Profile avatar; hidden when fullscreen music modal is open) */}
      {!isMusicModalOpen && (
        <motion.nav
          initial={{ y: 24, opacity: 0 }}
          animate={{ y: navVisible ? 0 : 88, opacity: navVisible ? 1 : 0 }}
          transition={{ type: 'spring', stiffness: 360, damping: 30, mass: 0.85 }}
          aria-label="Mobile navigation"
          className="lg:hidden fixed bottom-2.5 inset-x-3.5 z-30 h-[60px] px-2.5 rounded-2xl bg-[#0B0F19]/92 backdrop-blur-xl border border-white/[0.16] shadow-[0_18px_44px_rgba(0,0,0,0.72),inset_0_1px_0_rgba(255,255,255,0.2)] flex items-center justify-around"
        >
        {DOCK_ITEMS.filter((item) => item.id !== 'search' && item.id !== 'library').map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <motion.button
              key={item.id}
              whileHover={{ y: -1.5 }}
              whileTap={{ scale: 0.92 }}
              type="button"
              onClick={() => setActiveTab(item.id)}
              aria-label={item.label}
              className={`relative min-h-[44px] rounded-xl flex items-center justify-center gap-1.5 transition-colors whitespace-nowrap px-4 ${
                active
                  ? 'text-slate-950 font-bold'
                  : 'text-slate-400 hover:text-white'
              }`}
            >
              {active && (
                <motion.span
                  layoutId="mobile-nav-liquid"
                  transition={{ type: 'spring', stiffness: 420, damping: 30, mass: 0.72 }}
                  className="absolute inset-0 rounded-xl bg-white shadow-[0_6px_22px_rgba(255,255,255,0.3)]"
                />
              )}
              <motion.div
                animate={{ scale: active ? 1.08 : 1 }}
                transition={{ type: 'spring', stiffness: 420, damping: 24 }}
                className="relative z-10 flex items-center justify-center"
              >
                <Icon className={`h-5 w-5 shrink-0 ${active ? 'text-slate-950' : 'text-slate-400'}`} />
              </motion.div>
              {active && (
                <motion.span
                  initial={{ opacity: 0, x: -5, scale: 0.92 }}
                  animate={{ opacity: 1, x: 0, scale: 1 }}
                  transition={{ type: 'spring', stiffness: 420, damping: 28 }}
                  className="relative z-10 text-xs font-bold text-slate-950 tracking-tight"
                >
                  {item.label}
                </motion.span>
              )}
            </motion.button>
          );
        })}
        </motion.nav>
      )}

      {/* Media Details Overlay */}
      <AnimatePresence>
        {selectedMedia && (
          <motion.div
            key={`details-${selectedMedia.mediaType}-${selectedMedia.id}`}
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 10 }}
            transition={{ duration: 0.16, ease: 'easeOut' }}
            className="fixed inset-0 z-40"
          >
            <React.Suspense fallback={<div className="fixed inset-0 bg-[#07090E]" />}>
              <MediaDetailsScreen
                mediaId={selectedMedia.id}
                mediaType={selectedMedia.mediaType}
                seedItem={selectedMedia.seedItem}
              />
            </React.Suspense>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Server / Provider Picker Modal */}
      <AnimatePresence>
        {serverPickerTarget && (
          <React.Suspense fallback={null}>
            <ServerPickerModal
              key={`picker-${serverPickerTarget.mediaType}-${serverPickerTarget.mediaId}-${serverPickerTarget.seasonNumber || 0}-${serverPickerTarget.episodeNumber || 0}`}
            />
          </React.Suspense>
        )}
      </AnimatePresence>

      {/* Fullscreen Custom Video Player Overlay */}
      <AnimatePresence>
        {playerSession && (
          <motion.div
            key={`player-${playerSession.mediaType}-${playerSession.mediaId}-${playerSession.seasonNumber || 0}-${playerSession.episodeNumber || 0}-${playerSession.liveChannel?.id || ''}`}
            initial={{ opacity: 0, scale: 0.97 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.97 }}
            transition={{ duration: 0.22, ease: [0.16, 1, 0.3, 1] }}
            className="fixed inset-0 z-50"
          >
            <React.Suspense fallback={<div className="fixed inset-0 bg-black" />}>
              <VideoPlayerScreen session={playerSession} />
            </React.Suspense>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Cinematic Logo Intro Overlay (2 seconds pure black background with logo, then auto-vanish) */}
      <AnimatePresence mode="wait">
        {cinematicIntroTarget && (
          <CinematicLogoOverlay
            key={`intro-${cinematicIntroTarget.id}`}
            title={cinematicIntroTarget.title}
            logoCandidates={cinematicIntroTarget.logoCandidates}
          />
        )}
      </AnimatePresence>

      {/* Offline Connectivity Indicator */}
      <OfflineIndicator />
    </div>
  );
};

const CinematicLogoOverlay: React.FC<{
  title: string;
  logoCandidates: string[];
}> = ({ title, logoCandidates }) => {
  const [candidateIdx, setCandidateIdx] = React.useState(0);
  const [allFailed, setAllFailed] = React.useState(false);

  React.useEffect(() => {
    setCandidateIdx(0);
    setAllFailed(false);
  }, [logoCandidates]);

  const currentLogoUrl =
    !allFailed && candidateIdx < logoCandidates.length
      ? logoCandidates[candidateIdx]
      : null;

  const handleImgError = () => {
    if (candidateIdx + 1 < logoCandidates.length) {
      setCandidateIdx((prev) => prev + 1);
    } else {
      setAllFailed(true);
    }
  };

  return (
    <motion.div
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      exit={{ opacity: 0, scale: 1.06 }}
      transition={{ duration: 0.42, ease: [0.16, 1, 0.3, 1] }}
      className="fixed inset-0 z-[60] bg-black flex items-center justify-center p-6 text-center select-none pointer-events-auto"
    >
      <motion.div
        initial={{ opacity: 0, scale: 0.9 }}
        animate={{ opacity: 1, scale: 1 }}
        exit={{ opacity: 0, scale: 1.08 }}
        transition={{ duration: 0.45, ease: [0.16, 1, 0.3, 1] }}
        className="relative z-10 max-w-lg mx-auto flex items-center justify-center"
      >
        {currentLogoUrl ? (
          <img
            key={currentLogoUrl}
            src={currentLogoUrl}
            alt={title}
            referrerPolicy="no-referrer"
            onError={handleImgError}
            className="max-h-36 sm:max-h-48 max-w-[300px] sm:max-w-[440px] w-auto object-contain mx-auto drop-shadow-[0_10px_40px_rgba(0,0,0,0.95)]"
          />
        ) : (
          <h1 className="font-display text-3xl sm:text-5xl font-extrabold tracking-tight text-white [text-wrap:balance]">
            {title}
          </h1>
        )}
      </motion.div>
    </motion.div>
  );
};

interface AppErrorBoundaryState {
  hasError: boolean;
  errorMessage: string;
}

class AppErrorBoundary extends React.Component<
  { children: React.ReactNode },
  AppErrorBoundaryState
> {
  constructor(props: { children: React.ReactNode }) {
    super(props);
    this.state = { hasError: false, errorMessage: '' };
  }

  static getDerivedStateFromError(error: Error): AppErrorBoundaryState {
    return {
      hasError: true,
      errorMessage: error?.message || 'Unexpected rendering error occurred.',
    };
  }

  componentDidCatch(error: Error) {
    console.error('[AVOPLAY] Recovered UI error:', error);
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="min-h-screen bg-[#07090E] text-slate-100 flex items-center justify-center p-6">
          <div className="max-w-md w-full rounded-2xl bg-[#101420] border border-white/15 p-6 text-center space-y-4 shadow-2xl">
            <h1 className="font-display text-xl font-bold text-white">
              Display Interrupted
            </h1>
            <p className="text-xs sm:text-sm text-slate-300 leading-relaxed">
              {this.state.errorMessage}
            </p>
            <div className="flex items-center justify-center gap-3 pt-1">
              <button
                type="button"
                onClick={() => this.setState({ hasError: false, errorMessage: '' })}
                className="min-h-[42px] px-5 py-2 rounded-xl bg-[#E50914] hover:bg-red-500 text-xs font-bold text-white transition-colors"
              >
                Continue
              </button>
              <button
                type="button"
                onClick={() => window.location.reload()}
                className="min-h-[42px] px-4 py-2 rounded-xl bg-white/10 hover:bg-white/20 text-xs font-semibold text-slate-200 transition-colors"
              >
                Reload
              </button>
            </div>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}

export default function App() {
  return (
    <AppErrorBoundary>
      <MotionConfig reducedMotion="user">
        <AppProvider>
          <MusicProvider>
            <AppShell />
          </MusicProvider>
        </AppProvider>
      </MotionConfig>
    </AppErrorBoundary>
  );
}
