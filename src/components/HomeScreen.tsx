import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Calendar,
  Check,
  ChevronLeft,
  ChevronRight,
  Film,
  Info,
  Play,
  Plus,
  Tv,
  X,
} from 'lucide-react';
import { TMDB_GENRES } from '../data/curatedCatalog';
import { archiveMovieService } from '../services/archiveMovieService';
import { bengaliSerialService } from '../services/bengaliSerialService';
import { dejavuApiService } from '../services/dejavuApiService';
import { tmdbService } from '../services/tmdbService';
import { useAppState } from '../state/AppContext';
import { Genre, MediaItem, WatchProgressItem } from '../types/media';
import { AnimatePresence, motion } from 'motion/react';
import { MediaCard } from './MediaCard';
import { MediaPosterImage } from './MediaPosterImage';

function formatRemaining(currentTime: number, duration: number): string {
  const remaining = Math.max(0, Math.floor((duration - currentTime) / 60));
  if (remaining <= 1) return '1m left';
  if (remaining >= 60) {
    const h = Math.floor(remaining / 60);
    const m = remaining % 60;
    return `${h}h ${m}m left`;
  }
  return `${remaining}m left`;
}

function isInCinemas(releaseDate?: string): boolean {
  if (!releaseDate) return false;
  const ts = Date.parse(releaseDate);
  if (!Number.isFinite(ts)) return false;
  const diffDays = (Date.now() - ts) / (1000 * 60 * 60 * 24);
  return diffDays >= -14 && diffDays <= 75;
}

interface CarouselRowProps {
  title: string;
  subtitle?: string;
  rightAction?: React.ReactNode;
  children: React.ReactNode;
}

const CarouselRow: React.FC<CarouselRowProps> = React.memo(({
  title,
  subtitle,
  rightAction,
  children,
}) => {
  const scrollRef = useRef<HTMLDivElement>(null);

  const scrollByAmount = (direction: 'left' | 'right') => {
    const el = scrollRef.current;
    if (!el) return;
    const offset = Math.max(320, el.clientWidth * 0.78);
    el.scrollBy({
      left: direction === 'left' ? -offset : offset,
      behavior: 'smooth',
    });
  };

  return (
    <section className="space-y-3.5 ui-enter">
      <div className="flex items-start justify-between gap-4 px-4 sm:px-6 lg:px-8">
        <div>
          <div className="flex items-center gap-2.5">
            <span className="w-1 h-5 rounded-full bg-[#E50914] shrink-0" aria-hidden="true" />
            <h2 className="font-display text-lg sm:text-xl font-bold tracking-tight text-white">
              {title}
            </h2>
          </div>
          {subtitle && (
            <p className="text-xs text-slate-400 pl-3.5 mt-0.5">{subtitle}</p>
          )}
        </div>

        <div className="flex items-center gap-2 shrink-0">
          {rightAction}
          <div className="hidden sm:flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => scrollByAmount('left')}
              aria-label={`Scroll ${title} left`}
              className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg bg-white/[0.07] border border-white/15 text-slate-200 hover:text-white hover:bg-white/[0.14] ui-tactile"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={() => scrollByAmount('right')}
              aria-label={`Scroll ${title} right`}
              className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg bg-white/[0.07] border border-white/15 text-slate-200 hover:text-white hover:bg-white/[0.14] ui-tactile"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
        </div>
      </div>

      <div
        ref={scrollRef}
        className="flex gap-3.5 sm:gap-4 overflow-x-auto no-scrollbar px-4 sm:px-6 lg:px-8 pb-2 pt-1"
      >
        {children}
      </div>
    </section>
  );
});

export const HomeScreen: React.FC = React.memo(() => {
  const {
    catalogRefreshTick,
    continueWatching,
    removeWatchProgress,
    clearWatchHistory,
    openMediaDetails,
    startPlayback,
    isInWatchlist,
    toggleWatchlist,
    openServerPicker,
  } = useAppState();

  const [trendingMovies, setTrendingMovies] = useState<MediaItem[]>([]);
  const [trendingToday, setTrendingToday] = useState<MediaItem[]>([]);
  const [popularSeries, setPopularSeries] = useState<MediaItem[]>([]);
  const [topRated, setTopRated] = useState<MediaItem[]>([]);
  const [publicDomainMovies, setPublicDomainMovies] = useState<MediaItem[]>(() =>
    archiveMovieService.getCuratedPublicDomainMovies()
  );
  const [bengaliMovies, setBengaliMovies] = useState<MediaItem[]>(() =>
    archiveMovieService.getCuratedRegionalMovies('bn')
  );
  const [hindiMovies, setHindiMovies] = useState<MediaItem[]>(() =>
    archiveMovieService.getCuratedRegionalMovies('hi')
  );
  const [publicDomainSeries, setPublicDomainSeries] = useState<MediaItem[]>(() =>
    archiveMovieService.getCuratedPublicDomainSeries()
  );
  const [zeeBanglaDaily, setZeeBanglaDaily] = useState<MediaItem[]>([]);
  const [bengaliCartoons, setBengaliCartoons] = useState<MediaItem[]>([]);
  const [genres, setGenres] = useState<Genre[]>(TMDB_GENRES);
  const [selectedGenreId, setSelectedGenreId] = useState<number>(878);
  const [genreItems, setGenreItems] = useState<MediaItem[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  const [homeTab, setHomeTab] = useState<'all' | 'movies' | 'series'>('all');
  const [heroIndex, setHeroIndex] = useState(0);
  const [heroPaused, setHeroPaused] = useState(false);
  const [heroLogos, setHeroLogos] = useState<Record<string, { candidates: string[]; idx: number }>>({});

  // Smooth 60fps GPU-driven full-screen rubber-band drag refs (no React re-renders during drag)
  const homeRootRef = useRef<HTMLDivElement>(null);
  const heroSectionRef = useRef<HTMLElement>(null);
  const heroBgRef = useRef<HTMLDivElement>(null);
  const pointerStateRef = useRef<{
    active: boolean;
    isTouch: boolean;
    startX: number;
    startY: number;
    anchorY: number | null;
    anchorDir: 'down' | 'up' | null;
    direction: 'none' | 'vertical' | 'horizontal';
    currentPull: number;
    maxDragDist: number;
    suppressNextClick: boolean;
    cachedHeroH: number;
    cachedMaxScroll: number;
  }>({
    active: false,
    isTouch: false,
    startX: 0,
    startY: 0,
    anchorY: null,
    anchorDir: null,
    direction: 'none',
    currentPull: 0,
    maxDragDist: 0,
    suppressNextClick: false,
    cachedHeroH: 380,
    cachedMaxScroll: 0,
  });
  const rafRef = useRef<number | null>(null);
  const snapTimerRef = useRef<number | null>(null);

  useEffect(() => {
    const applyTransforms = (y: number, animateSnap: boolean) => {
      const rootEl = homeRootRef.current;
      const bgEl = heroBgRef.current;
      const heroH = pointerStateRef.current.cachedHeroH || 380;
      if (rootEl) {
        rootEl.style.transition = animateSnap
          ? 'transform 480ms cubic-bezier(0.22, 1.25, 0.36, 1)'
          : 'none';
        rootEl.style.transform = y === 0 ? 'translate3d(0px, 0px, 0px)' : `translate3d(0px, ${y.toFixed(2)}px, 0px)`;
      }
      if (bgEl) {
        // Anchor scaling at bottom-center so pulling down expands the hero artwork upward (zero top black gap)
        const scale = y > 0 ? 1 + y / (heroH * 0.95) : 1;
        bgEl.style.transformOrigin = 'bottom center';
        bgEl.style.transition = animateSnap
          ? 'transform 480ms cubic-bezier(0.22, 1.25, 0.36, 1)'
          : 'none';
        bgEl.style.transform = scale === 1 ? 'scale(1)' : `scale(${scale.toFixed(4)})`;
      }
    };

    const scheduleFrame = (y: number) => {
      pointerStateRef.current.currentPull = y;
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      rafRef.current = requestAnimationFrame(() => {
        applyTransforms(y, false);
      });
    };

    const snapBack = () => {
      const st = pointerStateRef.current;
      const hadPull = Math.abs(st.currentPull) > 0.5;
      const didDrag = st.maxDragDist > 8;
      st.active = false;
      st.anchorY = null;
      st.anchorDir = null;
      st.direction = 'none';
      st.currentPull = 0;
      st.maxDragDist = 0;

      if (didDrag) {
        st.suppressNextClick = true;
        window.setTimeout(() => {
          pointerStateRef.current.suppressNextClick = false;
        }, 120);
      }

      if (rafRef.current) {
        cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }

      if (hadPull) {
        applyTransforms(0, true);
        if (snapTimerRef.current) window.clearTimeout(snapTimerRef.current);
        snapTimerRef.current = window.setTimeout(() => {
          const rootEl = homeRootRef.current;
          const bgEl = heroBgRef.current;
          if (!pointerStateRef.current.active) {
            if (rootEl) rootEl.style.transform = 'translate3d(0px, 0px, 0px)';
            if (bgEl) bgEl.style.transform = 'scale(1)';
          }
        }, 500);
      }
    };

    const handleStart = (e: TouchEvent | MouseEvent) => {
      const rootEl = homeRootRef.current;
      if (!rootEl) return;
      const targetEl = e.target as HTMLElement | null;
      if (!targetEl) return;
      const inHome = rootEl.contains(targetEl);
      const inTopHeaderSurface = Boolean(targetEl.closest('header') && !targetEl.closest('button, a, input'));
      if (!inHome && !inTopHeaderSurface) return;
      if (targetEl.closest('input, select, textarea, [data-no-rubber]')) return;

      const isTouch = 'touches' in e;
      if (!isTouch && (e as MouseEvent).button !== 0) return;

      const clientX = isTouch ? e.touches[0]?.clientX ?? 0 : (e as MouseEvent).clientX;
      const clientY = isTouch ? e.touches[0]?.clientY ?? 0 : (e as MouseEvent).clientY;
      if (!clientY && !clientX) return;

      if (snapTimerRef.current) {
        window.clearTimeout(snapTimerRef.current);
        snapTimerRef.current = null;
      }
      if (rafRef.current) {
        cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }

      const st = pointerStateRef.current;
      st.active = true;
      st.isTouch = isTouch;
      st.startX = clientX;
      st.startY = clientY;
      st.anchorY = null;
      st.anchorDir = null;
      st.direction = 'none';
      st.currentPull = 0;
      st.maxDragDist = 0;
      st.suppressNextClick = false;

      // Cache layout metrics ONCE at touchstart to eliminate synchronous reflows inside move frames
      st.cachedHeroH = heroSectionRef.current?.offsetHeight || 380;
      st.cachedMaxScroll = Math.max(
        0,
        (document.documentElement.scrollHeight || document.body.scrollHeight || 0) - window.innerHeight
      );
    };

    const handleMove = (e: TouchEvent | MouseEvent) => {
      const st = pointerStateRef.current;
      if (!st.active) return;

      const isTouch = 'touches' in e;
      if (isTouch !== st.isTouch) return;

      const clientX = isTouch ? e.touches[0]?.clientX ?? st.startX : (e as MouseEvent).clientX;
      const clientY = isTouch ? e.touches[0]?.clientY ?? st.startY : (e as MouseEvent).clientY;
      const dx = clientX - st.startX;
      const dy = clientY - st.startY;
      const absDx = Math.abs(dx);
      const absDy = Math.abs(dy);

      if (st.direction === 'none') {
        if (absDx < 1 && absDy < 1) return;
        const insideHorizontalScroll = Boolean(
          (e.target as HTMLElement | null)?.closest('.overflow-x-auto')
        );
        if (absDx > absDy * (insideHorizontalScroll ? 0.9 : 1.25)) {
          st.direction = 'horizontal';
          st.active = false;
          return;
        }
        st.direction = 'vertical';
      }

      if (st.direction !== 'vertical') return;
      st.maxDragDist = Math.max(st.maxDragDist, absDy);

      if (!isTouch) {
        // Desktop mouse drag works anywhere on HomeScreen (even mid-page)
        if (st.anchorY === null) {
          st.anchorY = st.startY;
        }
        const raw = clientY - st.anchorY;
        const sign = raw >= 0 ? 1 : -1;
        const rubber = sign * Math.min(80, Math.pow(Math.abs(raw), 0.78) * 1.15);
        scheduleFrame(rubber);
        return;
      }

      // Touch drag: uses cached metrics and non-blocking calculations
      const currentScrollY = window.scrollY || document.documentElement.scrollTop || 0;
      const atTop = currentScrollY <= 2;
      const atBottom = st.cachedMaxScroll > 8 && currentScrollY >= st.cachedMaxScroll - 2;

      if (atTop && dy > 0) {
        if (st.anchorDir !== 'down') {
          st.anchorDir = 'down';
          st.anchorY = clientY;
        }
        const raw = Math.max(0, clientY - (st.anchorY ?? clientY));
        const rubber = Math.min(80, Math.pow(raw, 0.78) * 1.15);
        scheduleFrame(rubber);
      } else if (atBottom && dy < 0) {
        if (st.anchorDir !== 'up') {
          st.anchorDir = 'up';
          st.anchorY = clientY;
        }
        const raw = Math.max(0, (st.anchorY ?? clientY) - clientY);
        const rubber = -Math.min(70, Math.pow(raw, 0.78) * 1.05);
        scheduleFrame(rubber);
      } else if (st.currentPull !== 0) {
        st.anchorY = null;
        st.anchorDir = null;
        scheduleFrame(0);
      }
    };

    const handleDragStart = (e: DragEvent) => {
      const rootEl = homeRootRef.current;
      if (rootEl && e.target instanceof Node && rootEl.contains(e.target)) {
        e.preventDefault();
      }
    };

    const handleClickCapture = (e: MouseEvent) => {
      if (pointerStateRef.current.suppressNextClick) {
        pointerStateRef.current.suppressNextClick = false;
        e.preventDefault();
        e.stopPropagation();
      }
    };

    // 100% passive touch listeners: ensures browser compositor thread handles scrolling at 60fps with 0 main thread lag
    window.addEventListener('touchstart', handleStart, { passive: true });
    window.addEventListener('touchmove', handleMove, { passive: true });
    window.addEventListener('touchend', snapBack, { passive: true });
    window.addEventListener('touchcancel', snapBack, { passive: true });
    window.addEventListener('mousedown', handleStart);
    window.addEventListener('mousemove', handleMove);
    window.addEventListener('mouseup', snapBack);
    window.addEventListener('blur', snapBack);
    window.addEventListener('dragstart', handleDragStart);
    window.addEventListener('click', handleClickCapture, true);

    return () => {
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      if (snapTimerRef.current) window.clearTimeout(snapTimerRef.current);
      window.removeEventListener('touchstart', handleStart);
      window.removeEventListener('touchmove', handleMove);
      window.removeEventListener('touchend', snapBack);
      window.removeEventListener('touchcancel', snapBack);
      window.removeEventListener('mousedown', handleStart);
      window.removeEventListener('mousemove', handleMove);
      window.removeEventListener('mouseup', snapBack);
      window.removeEventListener('blur', snapBack);
      window.removeEventListener('dragstart', handleDragStart);
      window.removeEventListener('click', handleClickCapture, true);
    };
  }, []);

  useEffect(() => {
    let active = true;
    const loadHomeData = async () => {
      setIsLoading(true);
      const [
        moviesRes,
        todayRes,
        tvRes,
        topRes,
        genreList,
        dvMovies,
        dvTv,
        dvLatestMovies,
        archiveMovies,
        archiveSeries,
        bnArchive,
        hiArchive,
        bnTmdb,
        hiTmdb,
        bengaliCatalog,
      ] = await Promise.all([
        tmdbService.getTrendingMovies(),
        tmdbService.getTrendingToday(),
        tmdbService.getPopularTvSeries(),
        tmdbService.getTopRated(),
        tmdbService.getGenres(),
        dejavuApiService.isConfigured() ? dejavuApiService.getTrendingMovies() : Promise.resolve([]),
        dejavuApiService.isConfigured() ? dejavuApiService.getTrendingTvShows() : Promise.resolve([]),
        dejavuApiService.isConfigured() ? dejavuApiService.getLatestMovies() : Promise.resolve([]),
        archiveMovieService.fetchLivePublicDomainMovies(),
        archiveMovieService.fetchLivePublicDomainSeries(),
        archiveMovieService.fetchLiveArchiveByLanguage('bengali', 10),
        archiveMovieService.fetchLiveArchiveByLanguage('hindi', 10),
        tmdbService.getMoviesByLanguage('bn'),
        tmdbService.getMoviesByLanguage('hi'),
        bengaliSerialService.getCatalog(),
      ]);

      if (!active) return;
      setTrendingMovies(dvMovies.length > 0 ? dvMovies : moviesRes.items);
      setTrendingToday(todayRes.length > 0 ? todayRes : moviesRes.items);
      setPopularSeries(dvTv.length > 0 ? dvTv : tvRes.items);
      setTopRated(
        dvLatestMovies.length > 0
          ? [...dvLatestMovies, ...(moviesRes.isLive ? topRes.items : [])]
          : topRes.items
      );
      if (archiveMovies.length > 0) setPublicDomainMovies(archiveMovies);
      if (archiveSeries.length > 0) setPublicDomainSeries(archiveSeries);
      setBengaliMovies([...bnArchive, ...bnTmdb]);
      setHindiMovies([...hiArchive, ...hiTmdb]);
      setZeeBanglaDaily(bengaliCatalog.zeeBanglaDaily);
      setBengaliCartoons(bengaliCatalog.bengaliCartoons);
      setGenres(genreList);
      if (genreList.length > 0 && !genreList.some((g) => g.id === selectedGenreId)) {
        setSelectedGenreId(genreList[0].id);
      }
      setIsLoading(false);
    };

    void loadHomeData();
    return () => {
      active = false;
    };
  }, [catalogRefreshTick]);

  useEffect(() => {
    let active = true;
    const loadGenre = async () => {
      const items = await tmdbService.getByGenre(selectedGenreId);
      if (active) setGenreItems(items);
    };
    void loadGenre();
    return () => {
      active = false;
    };
  }, [selectedGenreId, catalogRefreshTick]);

  const heroSlides = useMemo(() => {
    if (homeTab === 'movies') {
      return trendingMovies.length > 0
        ? trendingMovies.slice(0, 6)
        : topRated.filter((i) => i.mediaType === 'movie').slice(0, 6);
    }
    if (homeTab === 'series') {
      return popularSeries.length > 0
        ? popularSeries.slice(0, 6)
        : topRated.filter((i) => i.mediaType === 'tv').slice(0, 6);
    }
    const mixed: MediaItem[] = [];
    const maxLen = Math.max(trendingMovies.length, popularSeries.length);
    for (let i = 0; i < maxLen && mixed.length < 6; i += 1) {
      if (popularSeries[i]) mixed.push(popularSeries[i]);
      if (mixed.length < 6 && trendingMovies[i]) mixed.push(trendingMovies[i]);
    }
    return mixed.length > 0 ? mixed : topRated.slice(0, 6);
  }, [homeTab, trendingMovies, popularSeries, topRated]);

  useEffect(() => {
    if (heroSlides.length <= 1 || heroPaused) return;
    const timer = window.setInterval(() => {
      setHeroIndex((prev) => (prev + 1) % heroSlides.length);
    }, 7000);
    return () => window.clearInterval(timer);
  }, [heroSlides.length, heroPaused]);

  const activeHero = heroSlides[heroIndex % Math.max(1, heroSlides.length)];
  const activeHeroKey = activeHero ? `${activeHero.mediaType}:${activeHero.id}` : '';
  const activeHeroLogoEntry = activeHeroKey ? heroLogos[activeHeroKey] : undefined;
  const activeHeroLogo =
    activeHeroLogoEntry && activeHeroLogoEntry.idx < activeHeroLogoEntry.candidates.length
      ? activeHeroLogoEntry.candidates[activeHeroLogoEntry.idx]
      : null;
  const heroSaved = activeHero ? isInWatchlist(activeHero.id, activeHero.mediaType) : false;

  const heroLogosRef = useRef(heroLogos);
  heroLogosRef.current = heroLogos;

  // Fetch official title logo candidates for current hero slide (cached in tmdbService)
  useEffect(() => {
    if (!activeHero) return;
    const key = `${activeHero.mediaType}:${activeHero.id}`;
    if (key in heroLogosRef.current) return;
    let active = true;
    tmdbService
      .getMediaLogoCandidates(activeHero.id, activeHero.mediaType, activeHero.imdbId)
      .then((candidates) => {
        if (active) {
          setHeroLogos((prev) => ({ ...prev, [key]: { candidates, idx: 0 } }));
        }
      });
    return () => {
      active = false;
    };
  }, [activeHero]);

  const handleHeroPlay = useCallback(
    (item: MediaItem) => {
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
    },
    [openServerPicker]
  );

  const handleResumeItem = (progress: WatchProgressItem) => {
    startPlayback({
      mediaId: progress.mediaId,
      mediaType: progress.mediaType,
      title: progress.title,
      subtitle:
        progress.mediaType === 'tv' && progress.seasonNumber && progress.episodeNumber
          ? `S${progress.seasonNumber} E${progress.episodeNumber}${
              progress.episodeTitle ? ` · ${progress.episodeTitle}` : ''
            }`
          : undefined,
      posterPath: progress.posterPath,
      backdropPath: progress.backdropPath,
      fallbackPoster: progress.fallbackPoster,
      fallbackBackdrop: progress.fallbackBackdrop,
      seasonNumber: progress.seasonNumber,
      episodeNumber: progress.episodeNumber,
      episodeTitle: progress.episodeTitle,
      initialTime: progress.currentTime,
    });
  };

  const filteredContinueWatching = useMemo(() => {
    if (homeTab === 'movies') return continueWatching.filter((i) => i.mediaType === 'movie');
    if (homeTab === 'series') return continueWatching.filter((i) => i.mediaType === 'tv');
    return continueWatching;
  }, [continueWatching, homeTab]);

  const top10Items = useMemo(() => {
    const pool =
      homeTab === 'series'
        ? popularSeries
        : homeTab === 'movies'
        ? trendingMovies
        : trendingToday.length > 0
        ? trendingToday
        : trendingMovies;
    return (pool.length > 0 ? pool : topRated).slice(0, 10);
  }, [homeTab, trendingToday, trendingMovies, popularSeries, topRated]);

  const trendingTodayItems = useMemo(() => {
    const base = trendingToday.length > 0 ? trendingToday : trendingMovies;
    if (homeTab === 'movies') return base.filter((i) => i.mediaType === 'movie');
    if (homeTab === 'series') return base.filter((i) => i.mediaType === 'tv');
    return base;
  }, [homeTab, trendingToday, trendingMovies]);

  const topRatedFiltered = useMemo(() => {
    if (homeTab === 'movies') return topRated.filter((i) => i.mediaType === 'movie');
    if (homeTab === 'series') return topRated.filter((i) => i.mediaType === 'tv');
    return topRated;
  }, [homeTab, topRated]);

  return (
    <div ref={homeRootRef} className="pb-12 space-y-8 bg-[#050609] select-none touch-pan-y">
      {/* Featured Full-Bleed Auto-Rotating Hero Banner */}
      {activeHero ? (
        <section
          ref={heroSectionRef}
          className="relative w-full bg-[#050609] select-none touch-pan-y"
          style={{ clipPath: 'inset(-220px 0px 0px 0px)' }}
          onMouseEnter={() => setHeroPaused(true)}
          onMouseLeave={() => setHeroPaused(false)}
        >
          <AnimatePresence initial={false}>
            <motion.div
              key={`${activeHero.mediaType}-${activeHero.id}`}
              initial={{ opacity: 0, scale: 1.03 }}
              animate={{ opacity: 1, scale: 1 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.42, ease: [0.16, 1, 0.3, 1] }}
              className="absolute inset-0"
            >
              <div
                ref={heroBgRef}
                className="relative h-full w-full"
                style={{ transformOrigin: 'bottom center' }}
              >
                {/* Mobile portrait framing matches screenshot hero proportions */}
                <div className="sm:hidden h-full w-full">
                  <MediaPosterImage
                    path={activeHero.posterPath || activeHero.backdropPath}
                    fallbackSrc={activeHero.fallbackPoster || activeHero.fallbackBackdrop}
                    size="w780"
                    alt={`${activeHero.title} artwork`}
                    titleForFallback={activeHero.title}
                    className="h-full w-full object-cover object-top"
                  />
                </div>
                {/* Tablet & Desktop cinematic widescreen backdrop */}
                <div className="hidden sm:block h-full w-full">
                  <MediaPosterImage
                    path={activeHero.backdropPath || activeHero.posterPath}
                    fallbackSrc={activeHero.fallbackBackdrop || activeHero.fallbackPoster}
                    size="w1280"
                    alt={`${activeHero.title} backdrop`}
                    titleForFallback={activeHero.title}
                    className="h-full w-full object-cover object-center"
                  />
                </div>
                {/* Top Contrast Scrim moves upward with hero artwork */}
                <div className="absolute inset-0 bg-gradient-to-b from-black/70 via-transparent to-transparent pointer-events-none" />
              </div>
            </motion.div>
          </AnimatePresence>

          {/* Bottom & Side Cinema Contrast Scrims */}
          <div className="absolute inset-0 bg-gradient-to-t from-[#050609] via-[#050609]/55 to-transparent pointer-events-none" />
          <div className="hidden sm:block absolute inset-0 bg-gradient-to-r from-[#050609]/85 via-[#050609]/25 to-transparent pointer-events-none" />

          <div
            className="relative z-10 flex flex-col justify-end min-h-[380px] sm:min-h-[440px] lg:min-h-[480px] px-4 sm:px-6 lg:px-8 pt-20 pb-5 sm:pb-8 max-w-2xl lg:max-w-3xl"
          >
            <motion.div
              key={`hero-info-${activeHero.mediaType}-${activeHero.id}`}
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.24, ease: [0.16, 1, 0.3, 1] }}
            >
              {/* Title Logo PNG (when available) or crisp display title */}
              <div className="mb-3.5">
                {activeHeroLogo ? (
                  <img
                    key={activeHeroLogo}
                    src={activeHeroLogo}
                    alt={activeHero.title}
                    referrerPolicy="no-referrer"
                    onError={() => {
                      if (!activeHeroKey) return;
                      setHeroLogos((prev) => {
                        const curr = prev[activeHeroKey];
                        if (!curr) return prev;
                        return { ...prev, [activeHeroKey]: { ...curr, idx: curr.idx + 1 } };
                      });
                    }}
                    className="max-h-[76px] sm:max-h-[96px] max-w-[240px] sm:max-w-[340px] w-auto object-contain object-left drop-shadow-[0_6px_20px_rgba(0,0,0,0.85)]"
                  />
                ) : (
                  <h1 className="font-display text-3xl sm:text-5xl font-extrabold tracking-tight text-white leading-[1.06] text-balance drop-shadow-[0_4px_18px_rgba(0,0,0,0.9)]">
                    {activeHero.title}
                  </h1>
                )}
              </div>

              {/* Metadata Chips Row (Year · Type · IMDb Rating) */}
              <div className="flex flex-wrap items-center gap-2">
                {activeHero.releaseDate && (
                  <div className="px-2.5 py-1.5 rounded-xl bg-black/65 border border-white/15 text-xs font-medium text-slate-100 inline-flex items-center gap-1.5">
                    <Calendar className="h-3.5 w-3.5 text-slate-300" />
                    <span className="font-mono-tabular">{String(activeHero.releaseDate).slice(0, 4)}</span>
                  </div>
                )}
                <div className="px-2.5 py-1.5 rounded-xl bg-black/65 border border-white/15 text-xs font-medium text-slate-100 inline-flex items-center gap-1.5">
                  {activeHero.mediaType === 'tv' ? (
                    <Tv className="h-3.5 w-3.5 text-slate-300" />
                  ) : (
                    <Film className="h-3.5 w-3.5 text-slate-300" />
                  )}
                  <span>{activeHero.mediaType === 'tv' ? 'Series' : 'Movie'}</span>
                </div>
                {activeHero.voteAverage > 0 && (
                  <div className="px-2.5 py-1.5 rounded-xl bg-black/65 border border-white/15 text-xs font-semibold text-white inline-flex items-center gap-1.5 font-mono-tabular">
                    <span className="px-1.5 py-0.5 rounded bg-[#F5C518] text-slate-950 font-black text-[10px] leading-none tracking-tight">
                      IMDb
                    </span>
                    <span>{activeHero.voteAverage.toFixed(1)}/10</span>
                  </div>
                )}
              </div>
            </motion.div>

            {/* Primary Hero CTA Row (Play + Details + Watchlist +) */}
            <div className="mt-4 flex items-center gap-2.5 sm:gap-3">
              <button
                type="button"
                onClick={() => handleHeroPlay(activeHero)}
                className="min-h-[46px] flex-1 sm:flex-none sm:min-w-[168px] px-7 rounded-full bg-white hover:bg-slate-100 text-slate-950 font-semibold text-sm flex items-center justify-center gap-2 shadow-[0_10px_28px_rgba(255,255,255,0.2)] ui-tactile whitespace-nowrap shrink-0"
              >
                <Play className="h-4 w-4 fill-current" />
                <span>Play</span>
              </button>

              <button
                type="button"
                onClick={() => openMediaDetails(activeHero.id, activeHero.mediaType, activeHero)}
                className="min-h-[46px] px-6 rounded-full bg-white/[0.14] hover:bg-white/[0.22] border border-white/25 text-white font-semibold text-sm flex items-center justify-center gap-2 ui-tactile whitespace-nowrap shrink-0"
              >
                <Info className="h-4 w-4" />
                <span>Details</span>
              </button>

              <button
                type="button"
                onClick={() => toggleWatchlist(activeHero)}
                aria-label={heroSaved ? `Remove ${activeHero.title} from Watchlist` : `Add ${activeHero.title} to Watchlist`}
                className="h-[46px] w-[46px] shrink-0 rounded-full bg-white/[0.14] hover:bg-white/[0.22] border border-white/25 text-white flex items-center justify-center ui-tactile"
              >
                {heroSaved ? <Check className="h-4 w-4 text-emerald-400" /> : <Plus className="h-5 w-5" />}
              </button>
            </div>
          </div>

          {/* Centered Hero Carousel Dash Indicators */}
          {heroSlides.length > 1 && (
            <div className="relative z-10 pb-3 flex items-center justify-center gap-1.5">
              {heroSlides.map((slide, idx) => (
                <button
                  key={`${slide.mediaType}-${slide.id}`}
                  type="button"
                  onClick={() => setHeroIndex(idx)}
                  aria-label={`Slide ${idx + 1}`}
                  className={`h-[3px] rounded-full transition-[transform,background-color,opacity] duration-200 ${
                    idx === heroIndex % heroSlides.length
                      ? 'w-7 bg-white scale-y-125'
                      : 'w-5 bg-white/30 hover:bg-white/55'
                  }`}
                />
              ))}
            </div>
          )}
        </section>
      ) : (
        <div className="h-[470px] w-full bg-[#121620] liquid-skeleton" />
      )}



      {/* Continue Watching Carousel */}
      {filteredContinueWatching.length > 0 && (
        <CarouselRow
          title="Continue Watching"
          rightAction={
            <button
              type="button"
              onClick={clearWatchHistory}
              className="min-h-[36px] px-2 text-xs font-medium text-slate-300 hover:text-white transition-colors"
            >
              Clear
            </button>
          }
        >
          {filteredContinueWatching.map((progress) => {
            const ratio =
              progress.duration > 0 ? progress.currentTime / progress.duration : 0.1;
            const isSeries = progress.mediaType === 'tv';
            return (
              <div
                key={progress.key}
                className="relative group shrink-0 w-[244px] sm:w-[288px] live-glass-card"
              >
                <div
                  onClick={() => handleResumeItem(progress)}
                  role="button"
                  tabIndex={0}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' || e.key === ' ') {
                      e.preventDefault();
                      handleResumeItem(progress);
                    }
                  }}
                  className="relative aspect-video overflow-hidden rounded-2xl bg-[#111520] border border-white/[0.14] group-hover:border-white/30 shadow-[0_12px_28px_rgba(0,0,0,0.45)] cursor-pointer transition-colors duration-150"
                >
                  <MediaPosterImage
                    path={progress.backdropPath || progress.posterPath}
                    fallbackSrc={progress.fallbackBackdrop || progress.fallbackPoster}
                    size="w780"
                    alt={progress.title}
                    titleForFallback={progress.title}
                    className="h-full w-full object-cover transition-transform duration-200 ease-[cubic-bezier(0.16,1,0.3,1)] group-hover:scale-[1.04]"
                  />

                  {/* Top-left Type / Episode Badge */}
                  <div className="absolute top-2.5 left-2.5 px-2.5 py-1 rounded-full bg-black/75 border border-white/15 text-[11px] font-semibold text-white inline-flex items-center gap-1.5 pointer-events-none">
                    {isSeries ? (
                      <Tv className="h-3 w-3 text-slate-200" />
                    ) : (
                      <Film className="h-3 w-3 text-slate-200" />
                    )}
                    <span className="font-mono-tabular">
                      {isSeries
                        ? `S${progress.seasonNumber || 1} · E${progress.episodeNumber || 1}`
                        : 'Movie'}
                    </span>
                  </div>

                  <div className="absolute inset-0 flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity duration-150">
                    <div className="h-11 w-11 rounded-full bg-black/70 border border-white/30 flex items-center justify-center text-white group-hover:bg-[#E50914] group-hover:border-[#E50914] group-hover:scale-105 transition-[transform,background-color,border-color] duration-150">
                      <Play className="h-5 w-5 fill-current ml-0.5" />
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      removeWatchProgress(progress.key);
                    }}
                    aria-label={`Remove ${progress.title} from Continue Watching`}
                    className="absolute top-2 right-2 min-h-[34px] min-w-[34px] flex items-center justify-center rounded-full bg-black/75 text-slate-200 hover:text-white opacity-0 group-hover:opacity-100 focus:opacity-100 ui-tactile"
                  >
                    <X className="h-4 w-4" />
                  </button>

                  <div className="absolute inset-x-0 bottom-0 h-1 bg-white/20">
                    <div
                      className="h-full bg-[#E50914]"
                      style={{ width: `${Math.min(100, Math.max(5, ratio * 100))}%` }}
                    />
                  </div>
                </div>

                <div className="mt-2 px-0.5 flex items-baseline justify-between gap-2">
                  <h3 className="text-sm font-semibold text-white truncate">
                    {progress.title}
                  </h3>
                  <span className="text-[11px] text-slate-400 font-mono-tabular shrink-0">
                    {formatRemaining(progress.currentTime, progress.duration)}
                  </span>
                </div>
              </div>
            );
          })}
        </CarouselRow>
      )}

      {/* Trending Today Section */}
      {trendingTodayItems.length > 0 && (
        <CarouselRow title="Trending Today" subtitle="Top trending titles today">
          {trendingTodayItems.map((item) => (
            <div key={`today-${item.mediaType}-${item.id}`} className="shrink-0 w-[142px] sm:w-[164px]">
              <MediaCard item={item} posterOnly glassHover onQuickPlay={handleHeroPlay} />
            </div>
          ))}
        </CarouselRow>
      )}

      {/* Zee Bangla Daily Serials Carousel */}
      {homeTab !== 'movies' && zeeBanglaDaily.length > 0 && (
        <CarouselRow title="Zee Bangla Daily Serials">
          {zeeBanglaDaily.map((item) => (
            <div key={`zb-${item.bengaliSerialSlug || item.id}`} className="shrink-0 w-[196px] sm:w-[228px]">
              <MediaCard
                item={item}
                aspect="landscape"
                subtitleLine={item.latestEpisodeLabel || 'Zee Bangla Daily'}
                glassHover
                onQuickPlay={handleHeroPlay}
              />
            </div>
          ))}
        </CarouselRow>
      )}

      {/* Bengali Cartoons & Family */}
      {homeTab !== 'movies' && bengaliCartoons.length > 0 && (
        <CarouselRow title="Bengali Cartoons & Family">
          {bengaliCartoons.map((item, bIdx) => (
            <div key={`bntoon-${item.bengaliSerialSlug || item.id}-${bIdx}`} className="shrink-0 w-[196px] sm:w-[228px]">
              <MediaCard
                item={item}
                aspect="landscape"
                subtitleLine={item.latestEpisodeLabel || 'Bengali Cartoon'}
                glassHover
                onQuickPlay={handleHeroPlay}
              />
            </div>
          ))}
        </CarouselRow>
      )}

      {/* Top Rated Carousel */}
      {topRatedFiltered.length > 0 && (
        <CarouselRow title="Top Rated">
          {topRatedFiltered.map((item) => (
            <div key={`top-${item.mediaType}-${item.id}`} className="shrink-0 w-[142px] sm:w-[164px]">
              <MediaCard item={item} posterOnly glassHover onQuickPlay={handleHeroPlay} />
            </div>
          ))}
        </CarouselRow>
      )}

      {/* Public Domain Archive Classics */}
      {homeTab === 'movies' && publicDomainMovies.length > 0 && (
        <CarouselRow title="Open Archive Classics">
          {publicDomainMovies.slice(0, 12).map((item) => (
            <div key={`pd-${item.id}`} className="shrink-0 w-[142px] sm:w-[164px]">
              <MediaCard item={item} posterOnly glassHover onQuickPlay={handleHeroPlay} />
            </div>
          ))}
        </CarouselRow>
      )}

      {homeTab === 'series' && publicDomainSeries.length > 0 && (
        <CarouselRow title="Classic Broadcast Series">
          {publicDomainSeries.slice(0, 12).map((item) => (
            <div key={`pds-${item.id}`} className="shrink-0 w-[142px] sm:w-[164px]">
              <MediaCard item={item} posterOnly glassHover onQuickPlay={handleHeroPlay} />
            </div>
          ))}
        </CarouselRow>
      )}

      {/* Browse by Genre */}
      <section className="space-y-4 ui-enter">
        <div className="px-4 sm:px-6 lg:px-8 space-y-3">
          <div className="flex items-center gap-2.5">
            <span className="w-1 h-5 rounded-full bg-[#E50914] shrink-0" aria-hidden="true" />
            <h2 className="font-display text-lg sm:text-xl font-bold tracking-tight text-white">
              Browse by Genre
            </h2>
          </div>

          <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
            {genres.map((genre) => {
              const active = genre.id === selectedGenreId;
              return (
                <button
                  key={genre.id}
                  type="button"
                  onClick={() => setSelectedGenreId(genre.id)}
                  className={`relative min-h-[40px] px-4 py-2 rounded-full text-xs sm:text-sm font-medium ui-tactile whitespace-nowrap shrink-0 ${
                    active
                      ? 'text-white'
                      : 'bg-white/[0.05] text-slate-300 border border-white/[0.10] hover:text-white hover:bg-white/[0.10]'
                  }`}
                >
                  {active && (
                    <motion.span
                      layoutId="home-genre-liquid"
                      transition={{ type: 'spring', stiffness: 360, damping: 28 }}
                      className="absolute inset-0 rounded-full bg-white/[0.18] border border-white/30"
                    />
                  )}
                  <span className="relative z-10">{genre.name}</span>
                </button>
              );
            })}
          </div>
        </div>

        <div className="flex gap-3.5 sm:gap-4 overflow-x-auto no-scrollbar px-4 sm:px-6 lg:px-8 pb-2 pt-1">
          {genreItems.length > 0 ? (
            genreItems.map((item) => (
              <div
                key={`genre-${selectedGenreId}-${item.mediaType}-${item.id}`}
                className="shrink-0 w-[142px] sm:w-[164px]"
              >
                <MediaCard item={item} posterOnly glassHover onQuickPlay={handleHeroPlay} />
              </div>
            ))
          ) : (
            <div className="px-4 py-8 text-sm text-slate-400">
              No titles in this genre.
            </div>
          )}
        </div>
      </section>
    </div>
  );
});
