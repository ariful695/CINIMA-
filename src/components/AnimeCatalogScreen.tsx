import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  Info,
  Loader2,
  Play,
  Plus,
  Check,
  RotateCcw,
  Sparkles,
} from 'lucide-react';
import { motion, AnimatePresence } from 'motion/react';
import { CURATED_ANIME, TMDB_GENRES } from '../data/curatedCatalog';
import { tmdbService } from '../services/tmdbService';
import { useAppState } from '../state/AppContext';
import { Genre, MediaItem, THEME_ACCENTS } from '../types/media';
import {
  DISCOVER_COUNTRIES,
  DISCOVER_YEARS,
  GenreSelectionFilter,
} from './GenreSelectionFilter';
import { MediaCard } from './MediaCard';
import { MediaPosterImage } from './MediaPosterImage';

type SortOption = 'popular' | 'rating' | 'newest';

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
            <span className="w-1 h-5 rounded-full bg-[#8B5CF6] shrink-0" aria-hidden="true" />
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

export const AnimeCatalogScreen: React.FC = React.memo(() => {
  const {
    catalogRefreshTick,
    openMediaDetails,
    openServerPicker,
    isInWatchlist,
    toggleWatchlist,
    themeColor,
  } = useAppState();
  const accent = THEME_ACCENTS[themeColor || 'red'];

  const [items, setItems] = useState<MediaItem[]>(CURATED_ANIME);
  const [discoverItems, setDiscoverItems] = useState<MediaItem[]>([]);
  const [discoverPage, setDiscoverPage] = useState(1);
  const [discoverTotalPages, setDiscoverTotalPages] = useState(1);
  const [loadingMore, setLoadingMore] = useState(false);

  const [genres, setGenres] = useState<Genre[]>([
    { id: 16, name: 'Animation' },
    { id: 878, name: 'Sci-Fi' },
    { id: 12, name: 'Adventure' },
    { id: 18, name: 'Drama' },
    { id: 28, name: 'Action' },
    { id: 14, name: 'Fantasy' },
  ]);
  const [selectedGenre, setSelectedGenre] = useState<number | 'all' | 'archive'>('all');
  const [selectedCountry, setSelectedCountry] = useState<string>('all');
  const [selectedYear, setSelectedYear] = useState<string>('all');
  const [sortBy, setSortBy] = useState<SortOption>('popular');
  const [loading, setLoading] = useState(true);

  const [heroIndex, setHeroIndex] = useState(0);
  const [heroPaused, setHeroPaused] = useState(false);

  // Load initial anime items
  useEffect(() => {
    let active = true;
    const loadAnime = async () => {
      setLoading(true);
      try {
        const res = await tmdbService.discoverCatalog({
          type: 'tv',
          genreId: 16,
          page: 1,
        });
        if (!active) return;
        const mergedMap = new Map<string, MediaItem>();
        for (const item of [...CURATED_ANIME, ...res.items]) {
          const key = String(item.id);
          if (!mergedMap.has(key)) {
            mergedMap.set(key, item);
          }
        }
        setItems(Array.from(mergedMap.values()));
      } catch {
        setItems(CURATED_ANIME);
      } finally {
        if (active) setLoading(false);
      }
    };

    void loadAnime();
    return () => {
      active = false;
    };
  }, [catalogRefreshTick]);

  // Hero banner auto-rotation
  const heroList = useMemo(() => items.slice(0, 5), [items]);

  useEffect(() => {
    if (heroPaused || heroList.length <= 1) return;
    const timer = setInterval(() => {
      setHeroIndex((prev) => (prev + 1) % heroList.length);
    }, 6500);
    return () => clearInterval(timer);
  }, [heroPaused, heroList.length]);

  const activeHero = heroList[heroIndex] || heroList[0];

  const isDiscoverActive =
    selectedGenre !== 'archive' &&
    (selectedGenre !== 'all' ||
      selectedCountry !== 'all' ||
      selectedYear !== 'all' ||
      sortBy !== 'popular' ||
      discoverPage > 1);

  useEffect(() => {
    if (!isDiscoverActive) {
      setDiscoverItems([]);
      setDiscoverTotalPages(1);
      return;
    }

    let active = true;
    const runDiscover = async () => {
      if (discoverPage === 1) {
        setLoading(true);
      } else {
        setLoadingMore(true);
      }

      const genreId = selectedGenre === 'all' ? 16 : (selectedGenre as number);
      const discoverRes = await tmdbService.discoverCatalog({
        type: 'tv',
        genreId,
        year: selectedYear,
        country: selectedCountry,
        sortBy,
        page: discoverPage,
      });

      if (!active) return;

      setDiscoverItems((prev) => {
        if (discoverPage === 1) return discoverRes.items;
        const nextMap = new Map<string, MediaItem>();
        for (const existing of prev) {
          nextMap.set(String(existing.id), existing);
        }
        for (const item of discoverRes.items) {
          if (!nextMap.has(String(item.id))) nextMap.set(String(item.id), item);
        }
        return Array.from(nextMap.values());
      });
      setDiscoverTotalPages(discoverRes.totalPages);
      setLoading(false);
      setLoadingMore(false);
    };

    void runDiscover();
    return () => {
      active = false;
    };
  }, [
    isDiscoverActive,
    selectedGenre,
    selectedCountry,
    selectedYear,
    sortBy,
    discoverPage,
    catalogRefreshTick,
  ]);

  const filteredItems = useMemo(() => {
    if (isDiscoverActive) {
      return discoverItems;
    }
    return items.filter((item) => {
      if (selectedGenre !== 'all' && selectedGenre !== 'archive') {
        if (!item.genreIds.includes(selectedGenre)) return false;
      }
      if (selectedYear !== 'all') {
        const y = parseInt((item.releaseDate || '').slice(0, 4), 10);
        if (selectedYear === '2020s') {
          if (y < 2020 || y > 2029) return false;
        } else if (String(y) !== selectedYear) {
          return false;
        }
      }
      return true;
    });
  }, [items, isDiscoverActive, discoverItems, selectedGenre, selectedYear]);

  const topTodayList = useMemo(
    () => [...items].sort((a, b) => b.voteAverage - a.voteAverage).slice(0, 10),
    [items]
  );

  const actionAdventureList = useMemo(
    () => items.filter((i) => i.genreIds.includes(28) || i.genreIds.includes(12)).slice(0, 10),
    [items]
  );

  const sciFiList = useMemo(
    () => items.filter((i) => i.genreIds.includes(878)).slice(0, 10),
    [items]
  );

  const fantasyList = useMemo(
    () => items.filter((i) => i.genreIds.includes(14) || i.genreIds.includes(18)).slice(0, 10),
    [items]
  );

  const inWatchlist = activeHero ? isInWatchlist(activeHero.id, activeHero.mediaType) : false;

  const handleHeroPlay = (item: MediaItem) => {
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
    });
  };

  return (
    <div className="min-h-screen bg-[#07090E] text-slate-100 pb-28 space-y-8">
      {/* Cinematic Hero Banner Carousel */}
      {activeHero && (
        <section
          onMouseEnter={() => setHeroPaused(true)}
          onMouseLeave={() => setHeroPaused(false)}
          className="relative w-full h-[460px] sm:h-[540px] lg:h-[620px] overflow-hidden bg-black select-none"
        >
          <AnimatePresence mode="wait">
            <motion.div
              key={activeHero.id}
              initial={{ opacity: 0, scale: 1.04 }}
              animate={{ opacity: 1, scale: 1 }}
              exit={{ opacity: 0, scale: 0.98 }}
              transition={{ duration: 0.6, ease: [0.16, 1, 0.3, 1] }}
              className="absolute inset-0"
            >
              <MediaPosterImage
                path={activeHero.backdropPath || activeHero.posterPath}
                fallbackSrc={activeHero.fallbackBackdrop || activeHero.fallbackPoster}
                size="w1280"
                alt={`${activeHero.title} backdrop`}
                titleForFallback={activeHero.title}
                className="w-full h-full object-cover object-center filter brightness-[0.85]"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-[#07090E] via-[#07090E]/50 to-transparent" />
              <div className="absolute inset-0 bg-gradient-to-r from-[#07090E] via-transparent to-transparent" />
            </motion.div>
          </AnimatePresence>

          <div className="absolute inset-x-0 bottom-0 z-20 px-4 sm:px-8 lg:px-12 pb-10 max-w-5xl space-y-4">
            <div className="flex items-center gap-2.5">
              <span className="px-2.5 py-1 rounded-md bg-purple-600/90 text-white text-xs font-bold tracking-wide uppercase shadow-md">
                Anime Series
              </span>
              {activeHero.releaseDate && (
                <div className="px-2.5 py-1 rounded-md bg-white/10 backdrop-blur-md text-white text-xs font-medium">
                  {activeHero.releaseDate.slice(0, 4)}
                </div>
              )}
              {activeHero.voteAverage > 0 && (
                <div className="px-2.5 py-1 rounded-md bg-amber-500/20 border border-amber-500/40 text-amber-300 text-xs font-bold">
                  ★ {activeHero.voteAverage}
                </div>
              )}
            </div>

            <h1 className="font-display text-3xl sm:text-5xl lg:text-6xl font-extrabold tracking-tight text-white drop-shadow-lg line-clamp-2">
              {activeHero.title}
            </h1>

            <p className="text-xs sm:text-sm lg:text-base text-slate-300 line-clamp-3 max-w-2xl drop-shadow">
              {activeHero.overview}
            </p>

            <div className="flex flex-wrap items-center gap-3.5 pt-2">
              <button
                type="button"
                onClick={() => handleHeroPlay(activeHero)}
                className={`min-h-[48px] px-7 py-3 rounded-2xl ${accent.bgClass} hover:opacity-90 text-white font-bold text-sm sm:text-base inline-flex items-center gap-2.5 shadow-xl shadow-purple-600/30 active:scale-95 transition-all ui-tactile`}
              >
                <Play className="h-5 w-5 fill-current" />
                <span>Play Now</span>
              </button>

              <button
                type="button"
                onClick={() => openMediaDetails(activeHero.id, activeHero.mediaType, activeHero)}
                className="min-h-[48px] px-6 py-3 rounded-2xl bg-white/[0.12] hover:bg-white/[0.2] border border-white/20 text-white font-semibold text-sm sm:text-base inline-flex items-center gap-2 backdrop-blur-md active:scale-95 transition-all ui-tactile"
              >
                <Info className="h-5 w-5" />
                <span>Details</span>
              </button>

              <button
                type="button"
                onClick={() => toggleWatchlist(activeHero)}
                aria-label="Add to Watchlist"
                className="h-12 w-12 rounded-2xl bg-white/[0.12] hover:bg-white/[0.20] border border-white/20 text-white flex items-center justify-center backdrop-blur-md active:scale-95 transition-transform"
              >
                {inWatchlist ? <Check className="h-5 w-5 text-emerald-400" /> : <Plus className="h-5 w-5" />}
              </button>
            </div>

            {/* Pagination Dots */}
            <div className="flex items-center gap-2 pt-3">
              {heroList.map((hero, idx) => (
                <button
                  key={hero.id}
                  type="button"
                  onClick={() => setHeroIndex(idx)}
                  className={`h-2 rounded-full transition-all ${
                    idx === heroIndex ? 'w-8 bg-purple-500' : 'w-2 bg-white/30 hover:bg-white/60'
                  }`}
                />
              ))}
            </div>
          </div>
        </section>
      )}

      {/* Anime Header Title & Filter Controls */}
      <div className="max-w-[1700px] mx-auto px-4 sm:px-8 space-y-6 pt-2">
        <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4">
          <div>
            <div className="flex items-center gap-2.5 mb-1">
              <span className={`p-2 rounded-xl ${accent.bgClass} text-white shadow-md`}>
                <Sparkles className="h-5 w-5" />
              </span>
              <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-white">
                Anime Universe
              </h1>
            </div>
            <p className="text-sm text-slate-400">
              Immersive Japanese animation, cinematic action series, and fantasy adventures.
            </p>
          </div>

          <div className="flex items-center gap-3">
            <select
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value as SortOption)}
              className="bg-white/[0.06] border border-white/15 rounded-xl px-3.5 py-2 text-sm text-slate-200 focus:outline-none focus:border-white/40"
            >
              <option value="popular" className="bg-[#0B0E16]">Most Popular</option>
              <option value="rating" className="bg-[#0B0E16]">Highest Rated</option>
              <option value="newest" className="bg-[#0B0E16]">Newest Releases</option>
            </select>

            <button
              type="button"
              onClick={() => {
                setSelectedGenre('all');
                setSelectedCountry('all');
                setSelectedYear('all');
                setSortBy('popular');
                setDiscoverPage(1);
              }}
              aria-label="Reset filters"
              className="p-2.5 rounded-xl bg-white/[0.06] border border-white/15 hover:bg-white/[0.12] text-slate-300 transition-colors"
            >
              <RotateCcw className="h-4 w-4" />
            </button>
          </div>
        </div>

        <GenreSelectionFilter
          genres={genres}
          selectedGenre={selectedGenre}
          onGenreChange={(nextGenre) => {
            setSelectedGenre(nextGenre);
            setDiscoverPage(1);
          }}
          selectedCountry={selectedCountry}
          onCountryChange={(nextCountry) => {
            setSelectedCountry(nextCountry);
            setDiscoverPage(1);
          }}
          selectedYear={selectedYear}
          onYearChange={(nextYear) => {
            setSelectedYear(nextYear);
            setDiscoverPage(1);
          }}
          accentHex={accent.hex}
          layoutPrefix="catalog-anime"
          activeFilterLabels={[]}
          onResetAll={() => {
            setSelectedGenre('all');
            setSelectedCountry('all');
            setSelectedYear('all');
            setSortBy('popular');
            setDiscoverPage(1);
          }}
        />
      </div>

      {/* Carousel Rows (Top Today, Action, Sci-Fi, Fantasy) */}
      {!isDiscoverActive && (
        <div className="space-y-10">
          {topTodayList.length > 0 && (
            <CarouselRow title="Top Today" subtitle="Highest rated anime trending right now">
              {topTodayList.map((item, index) => (
                <div key={`top-${item.id}-${index}`} className="w-[180px] sm:w-[210px] shrink-0">
                  <MediaCard item={item} glassHover />
                </div>
              ))}
            </CarouselRow>
          )}

          {actionAdventureList.length > 0 && (
            <CarouselRow title="Action & Epic Adventures" subtitle="High-octane battles and legendary quests">
              {actionAdventureList.map((item, index) => (
                <div key={`action-${item.id}-${index}`} className="w-[180px] sm:w-[210px] shrink-0">
                  <MediaCard item={item} glassHover />
                </div>
              ))}
            </CarouselRow>
          )}

          {sciFiList.length > 0 && (
            <CarouselRow title="Sci-Fi & Cyberpunk" subtitle="Futuristic megacities, mechas, and neural links">
              {sciFiList.map((item, index) => (
                <div key={`scifi-${item.id}-${index}`} className="w-[180px] sm:w-[210px] shrink-0">
                  <MediaCard item={item} glassHover />
                </div>
              ))}
            </CarouselRow>
          )}

          {fantasyList.length > 0 && (
            <CarouselRow title="Fantasy & Supernatural" subtitle="Mystical realms, magic spells, and legendary spirits">
              {fantasyList.map((item, index) => (
                <div key={`fantasy-${item.id}-${index}`} className="w-[180px] sm:w-[210px] shrink-0">
                  <MediaCard item={item} glassHover />
                </div>
              ))}
            </CarouselRow>
          )}
        </div>
      )}

      {/* All Anime Grid (or discover results) */}
      <div className="max-w-[1700px] mx-auto px-4 sm:px-8 space-y-6">
        <div className="flex items-center gap-2.5 pt-4">
          <span className="w-1 h-5 rounded-full bg-purple-500 shrink-0" aria-hidden="true" />
          <h2 className="font-display text-xl font-bold tracking-tight text-white">
            {isDiscoverActive ? 'Search & Discover Anime' : 'All Anime Catalog'}
          </h2>
        </div>

        {loading && filteredItems.length === 0 ? (
          <div className="flex items-center justify-center py-32">
            <Loader2 className={`h-10 w-10 animate-spin ${accent.textClass}`} />
          </div>
        ) : filteredItems.length === 0 ? (
          <div className="text-center py-28 bg-white/[0.02] border border-white/10 rounded-2xl">
            <p className="text-slate-400 text-base mb-2">No anime found matching your filter.</p>
            <button
              type="button"
              onClick={() => {
                setSelectedGenre('all');
                setSelectedCountry('all');
                setSelectedYear('all');
              }}
              className={`px-4 py-2 rounded-xl text-sm font-bold text-white ${accent.bgClass}`}
            >
              Clear Filters
            </button>
          </div>
        ) : (
          <>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4 sm:gap-6">
              {filteredItems.map((item, index) => (
                <motion.div
                  key={`${item.mediaType}-${item.id}-${index}`}
                  initial={{ opacity: 0, y: 12 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ duration: 0.25, delay: (index % 12) * 0.03 }}
                >
                  <MediaCard item={item} glassHover />
                </motion.div>
              ))}
            </div>

            {isDiscoverActive && discoverPage < discoverTotalPages && (
              <div className="mt-12 flex justify-center">
                <button
                  type="button"
                  disabled={loadingMore}
                  onClick={() => setDiscoverPage((p) => p + 1)}
                  className={`px-6 py-3 rounded-xl font-bold text-sm text-white ${accent.bgClass} flex items-center gap-2 shadow-lg active:scale-95 transition-transform`}
                >
                  {loadingMore && <Loader2 className="h-4 w-4 animate-spin" />}
                  Load More Anime
                </button>
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
});
