import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  ArrowLeft,
  ChevronRight,
  Heart,
  Play,
  Radio,
  RefreshCw,
  Search,
  Trophy,
  Tv,
  X,
} from 'lucide-react';
import { motion } from 'motion/react';
import { useAppState } from '../state/AppContext';
import { LiveChannel, THEME_ACCENTS } from '../types/media';
import { resolveApiUrl } from '../utils/apiBase';
import { getCategoryTileAccent, LiveCategoryOrbBadge } from './LiveCategoryTileVisuals';
import { Material3Loader } from './Material3Loader';
import { SportsEventsScreen } from './SportsEventsScreen';
import { sanitizeSourceDisplayName } from '../utils/streamFilters';
import { cleanMatchChannelName, cricbuzzService } from '../services/cricbuzzService';

interface PlayFyCategoryMeta {
  id: string;
  title: string;
  image?: string;
}

interface ChannelGroup {
  key: string;
  name: string;
  group: string;
  logo?: string;
  country?: string;
  language?: string;
  primary: LiveChannel;
  feeds: LiveChannel[];
}

function normalizeKey(value: string): string {
  return value
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function normalizeChannelTitle(rawName: string): string {
  return cleanMatchChannelName(rawName || '')
    .replace(/\[(?:geo-blocked|not 24\/7|hd|fhd|sd|4k|drm)\]/gi, '')
    .replace(/\((?:1080p|720p|576p|480p|360p|backup|hd|fhd)\)/gi, '')
    .replace(/^(?:\[DRM\]\s*|ENG\s*\|\s*|HIN\s*\|\s*|UK\s*\|\s*|US\s*\|\s*)+/gi, '')
    .replace(/\s+/g, ' ')
    .trim();
}

function isPlaceholderLogoUrl(raw?: string): boolean {
  const lower = (raw || '').trim().toLowerCase();
  if (!lower) return true;
  return (
    lower === 'null' ||
    lower === 'undefined' ||
    lower === 'none' ||
    lower === 'n/a' ||
    lower === 'false' ||
    lower === '-' ||
    lower.includes('iconexperience.com') ||
    lower.includes('/unknown.png')
  );
}

function resolveChannelLogoSrc(raw?: string, forceProxy = false): string | undefined {
  const trimmed = (raw || '').trim();
  if (!trimmed || isPlaceholderLogoUrl(trimmed)) return undefined;
  if (trimmed.startsWith('/')) {
    return trimmed.startsWith('/api/') ? resolveApiUrl(trimmed) : trimmed;
  }
  if (!/^https?:\/\//i.test(trimmed)) return undefined;
  if (
    forceProxy ||
    (trimmed.startsWith('http://') &&
      typeof window !== 'undefined' &&
      window.location.protocol === 'https:')
  ) {
    return resolveApiUrl(`/api/proxy?url=${encodeURIComponent(trimmed)}`);
  }
  return trimmed;
}

const ChannelLogoImg: React.FC<{
  name: string;
  logo?: string;
}> = ({ name, logo }) => {
  const [step, setStep] = useState<'direct' | 'proxy' | 'failed'>('direct');

  useEffect(() => {
    setStep('direct');
  }, [logo]);

  const src = useMemo(() => {
    if (!logo || step === 'failed') return undefined;
    return resolveChannelLogoSrc(logo, step === 'proxy');
  }, [logo, step]);

  if (!src) {
    return (
      <div className="h-12 w-12 rounded-2xl bg-white/[0.06] border border-white/10 flex items-center justify-center shrink-0 text-slate-300 font-bold text-sm">
        {name.slice(0, 2).toUpperCase() || <Tv className="h-5 w-5" />}
      </div>
    );
  }

  return (
    <div className="h-12 w-12 rounded-2xl bg-[#0B101D] border border-white/10 overflow-hidden flex items-center justify-center shrink-0">
      <img
        src={src}
        alt={name}
        loading="lazy"
        decoding="async"
        referrerPolicy="no-referrer"
        onError={() => {
          if (step === 'direct' && /^https?:\/\//i.test(logo || '')) {
            setStep('proxy');
          } else {
            setStep('failed');
          }
        }}
        className="h-full w-full object-contain p-1"
      />
    </div>
  );
};

export const LiveTvScreen: React.FC = React.memo(() => {
  const {
    liveChannels,
    liveLoading,
    liveErrors,
    refreshLiveChannels,
    favoriteChannelIds,
    toggleFavoriteChannel,
    startPlayback,
    themeColor,
  } = useAppState();

  const accent = THEME_ACCENTS[themeColor || 'red'];

  const [mode, setMode] = useState<'channels' | 'matches'>('channels');
  const [selectedCategory, setSelectedCategory] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [favoritesOnly, setFavoritesOnly] = useState(false);
  const [matchesRefreshTick, setMatchesRefreshTick] = useState(0);
  const [matchesLoading, setMatchesLoading] = useState(false);
  const [playfyCategories, setPlayfyCategories] = useState<PlayFyCategoryMeta[]>([]);

  // Fetch exact PlayFy categories + category logos
  useEffect(() => {
    let active = true;
    const loadCategories = async () => {
      try {
        const res = await fetch(resolveApiUrl('/api/playfy/categories'));
        if (!res.ok) return;
        const data = (await res.json()) as {
          ok?: boolean;
          categories?: PlayFyCategoryMeta[];
        };
        if (active && Array.isArray(data.categories)) {
          setPlayfyCategories(data.categories);
        }
      } catch {
        // Best-effort category logo enrichment
      }
    };
    void loadCategories();
    return () => {
      active = false;
    };
  }, []);

  // Build lookup map of PlayFy category title / normalized key -> PlayFy logo URL
  const categoryLogoMap = useMemo(() => {
    const map = new Map<string, string>();
    for (const cat of playfyCategories) {
      const title = (cat.title || '').trim();
      const image = (cat.image || '').trim();
      if (!title || !image) continue;
      map.set(title.toLowerCase(), image);
      map.set(normalizeKey(title), image);
    }
    return map;
  }, [playfyCategories]);

  // Group duplicate streams of the same channel into primary + fallbackFeeds mirrors
  const groupedChannels = useMemo<ChannelGroup[]>(() => {
    const map = new Map<string, ChannelGroup>();
    const scoreChannel = (ch: LiveChannel): number => {
      let s = 0;
      if (ch.streamFormat === 'hls' || /\.m3u8(\b|\?|$)/i.test(ch.streamUrl)) s += 30;
      if (!ch.needsRemux) s += 20;
      if (!ch.drm) s += 10;
      if (ch.logo) s += 5;
      if (/playfy/i.test(ch.playlistId || ch.playlistName || '')) s += 8;
      return s;
    };

    for (const ch of liveChannels) {
      const cleanTitle = normalizeChannelTitle(ch.name) || ch.name;
      const key = normalizeKey(cleanTitle);
      if (!key) continue;
      const validChLogo = !isPlaceholderLogoUrl(ch.logo) ? ch.logo : undefined;

      const existing = map.get(key);
      if (!existing) {
        map.set(key, {
          key,
          name: cleanTitle,
          group: (ch.group || 'General').trim(),
          logo: validChLogo,
          country: ch.country,
          language: ch.language,
          primary: ch,
          feeds: [ch],
        });
      } else {
        if (!existing.feeds.some((f) => f.streamUrl === ch.streamUrl)) {
          existing.feeds.push(ch);
        }
        if (!existing.logo && validChLogo) existing.logo = validChLogo;
        if (scoreChannel(ch) > scoreChannel(existing.primary)) {
          existing.primary = ch;
          if (validChLogo) existing.logo = validChLogo;
        }
      }
    }

    return Array.from(map.values()).map((grp) => ({
      ...grp,
      feeds: grp.feeds.sort((a, b) => scoreChannel(b) - scoreChannel(a)),
    }));
  }, [liveChannels]);

  // Build ordered category tiles matching PlayFy order + group counts
  const categoryTiles = useMemo(() => {
    const counts = new Map<string, { label: string; count: number; sampleLogo?: string }>();

    for (const grp of groupedChannels) {
      const label = grp.group || 'General';
      const k = normalizeKey(label);
      const validLogo = !isPlaceholderLogoUrl(grp.logo) ? grp.logo : undefined;
      const prev = counts.get(k);
      if (!prev) {
        counts.set(k, {
          label,
          count: 1,
          sampleLogo: validLogo,
        });
      } else {
        prev.count += 1;
        if (!prev.sampleLogo && validLogo) {
          prev.sampleLogo = validLogo;
        }
      }
    }

    const playfyOrder = new Map<string, number>();
    playfyCategories.forEach((c, idx) => {
      playfyOrder.set(normalizeKey(c.title || ''), idx);
    });

    const dynamicCats = Array.from(counts.entries())
      .map(([k, info]) => {
        const directPlayfyLogo =
          categoryLogoMap.get(info.label.toLowerCase()) || categoryLogoMap.get(k);
        const fuzzyPlayfyLogo =
          directPlayfyLogo ||
          playfyCategories.find((c) => {
            const ct = normalizeKey(c.title || '');
            return ct && (ct.includes(k) || k.includes(ct));
          })?.image;
        return {
          id: info.label,
          label: info.label,
          count: info.count,
          logoUrl: fuzzyPlayfyLogo || info.sampleLogo,
          order: playfyOrder.has(k) ? (playfyOrder.get(k) as number) : 500,
        };
      })
      .sort((a, b) => a.order - b.order || b.count - a.count || a.label.localeCompare(b.label));

    const favCount = groupedChannels.filter((g) =>
      g.feeds.some((f) => favoriteChannelIds.includes(f.id))
    ).length;

    return [
      {
        id: 'All',
        label: 'All Channels',
        count: groupedChannels.length,
        logoUrl: undefined,
        order: -2,
      },
      ...(favCount > 0
        ? [
            {
              id: 'Favorites',
              label: 'Favorites',
              count: favCount,
              logoUrl: undefined,
              order: -1,
            },
          ]
        : []),
      ...dynamicCats,
    ];
  }, [groupedChannels, playfyCategories, categoryLogoMap, favoriteChannelIds]);

  const filteredChannels = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return groupedChannels.filter((grp) => {
      const isFav = grp.feeds.some((f) => favoriteChannelIds.includes(f.id));
      if (favoritesOnly && !isFav) return false;
      if (selectedCategory && selectedCategory !== 'All') {
        if (selectedCategory === 'Favorites') {
          if (!isFav) return false;
        } else if (normalizeKey(grp.group) !== normalizeKey(selectedCategory)) {
          return false;
        }
      }
      if (q) {
        const hay = `${grp.name} ${grp.group} ${grp.primary.playlistName || ''} ${grp.country || ''}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [groupedChannels, selectedCategory, favoritesOnly, favoriteChannelIds, searchQuery]);

  const handlePlayGroup = useCallback(
    (grp: ChannelGroup) => {
      const primary = grp.primary;
      const fallbacks = grp.feeds.filter((f) => f.streamUrl !== primary.streamUrl);
      const numericId = Math.abs(
        grp.key.split('').reduce((acc, ch) => (acc * 31 + ch.charCodeAt(0)) | 0, 7)
      );
      startPlayback({
        mediaId: numericId || 880100,
        mediaType: 'live',
        title: grp.name,
        subtitle: sanitizeSourceDisplayName(primary.playlistName, grp.group),
        liveChannel: primary,
        fallbackFeeds: fallbacks,
        liveEventsFeed: cricbuzzService.getCachedSportsEvents(),
      });
    },
    [startPlayback]
  );

  const handleRefresh = () => {
    if (mode === 'matches') {
      setMatchesRefreshTick((t) => t + 1);
    } else {
      void refreshLiveChannels(true);
    }
  };

  const showingChannelGrid = Boolean(
    selectedCategory || searchQuery.trim().length > 0 || favoritesOnly
  );

  return (
    <div className="space-y-5 pb-10">
      {/* Compact Header Toolbar */}
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-3">
        <div className="flex items-center gap-2 flex-wrap">
          {mode === 'channels' && showingChannelGrid && (
            <button
              type="button"
              onClick={() => {
                setSelectedCategory(null);
                setFavoritesOnly(false);
                setSearchQuery('');
              }}
              className="min-h-[44px] px-3.5 rounded-2xl bg-white/[0.06] hover:bg-white/[0.12] border border-white/10 text-xs font-semibold text-white inline-flex items-center gap-1.5 transition-colors cursor-pointer"
            >
              <ArrowLeft className="h-4 w-4" />
              <span>Categories</span>
            </button>
          )}

          {/* Segmented Mode Toggle */}
          <div className="inline-flex items-center p-1 rounded-2xl bg-white/[0.05] border border-white/10">
            <button
              type="button"
              onClick={() => setMode('channels')}
              className={`min-h-[40px] px-4 rounded-xl text-xs sm:text-sm font-semibold inline-flex items-center gap-2 transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                mode === 'channels'
                  ? 'text-white shadow-sm'
                  : 'text-slate-400 hover:text-white'
              }`}
              style={
                mode === 'channels'
                  ? { backgroundColor: `${accent.hex}33`, border: `1px solid ${accent.hex}66` }
                  : undefined
              }
            >
              <Tv className="h-4 w-4" />
              <span>TV Channels</span>
            </button>
            <button
              type="button"
              onClick={() => setMode('matches')}
              className={`min-h-[40px] px-4 rounded-xl text-xs sm:text-sm font-semibold inline-flex items-center gap-2 transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                mode === 'matches'
                  ? 'text-white shadow-sm'
                  : 'text-slate-400 hover:text-white'
              }`}
              style={
                mode === 'matches'
                  ? { backgroundColor: `${accent.hex}33`, border: `1px solid ${accent.hex}66` }
                  : undefined
              }
            >
              <Trophy className="h-4 w-4" />
              <span>Live Matches</span>
            </button>
          </div>
        </div>

        {/* Search + Favorites + Refresh */}
        <div className="flex items-center gap-2 flex-1 lg:max-w-md">
          <div className="relative flex-1">
            <Search className="h-4 w-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder={mode === 'matches' ? 'Search matches or teams...' : 'Search channels...'}
              aria-label={mode === 'matches' ? 'Search matches' : 'Search channels'}
              className="w-full min-h-[44px] pl-10 pr-9 rounded-2xl bg-white/[0.05] border border-white/10 text-xs sm:text-sm text-white placeholder:text-slate-400 focus:outline-none focus:border-white/30"
            />
            {searchQuery && (
              <button
                type="button"
                onClick={() => setSearchQuery('')}
                aria-label="Clear search"
                className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 rounded-full text-slate-400 hover:text-white"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          <button
            type="button"
            onClick={() => setFavoritesOnly((prev) => !prev)}
            aria-label="Filter favorites"
            className={`min-h-[44px] min-w-[44px] px-3 rounded-2xl border flex items-center justify-center gap-1.5 text-xs font-semibold transition-colors cursor-pointer shrink-0 ${
              favoritesOnly
                ? 'bg-rose-500/20 border-rose-400/50 text-rose-200'
                : 'bg-white/[0.05] border-white/10 text-slate-300 hover:text-white'
            }`}
          >
            <Heart className={`h-4 w-4 ${favoritesOnly ? 'fill-current text-rose-400' : ''}`} />
          </button>

          <button
            type="button"
            onClick={handleRefresh}
            aria-label="Refresh streams"
            className="min-h-[44px] min-w-[44px] px-3 rounded-2xl bg-white/[0.05] hover:bg-white/[0.1] border border-white/10 text-slate-200 flex items-center justify-center transition-colors cursor-pointer shrink-0"
          >
            <RefreshCw
              className={`h-4 w-4 ${
                (mode === 'channels' && liveLoading) || (mode === 'matches' && matchesLoading)
                  ? 'animate-spin'
                  : ''
              }`}
            />
          </button>
        </div>
      </div>

      {mode === 'matches' ? (
        <SportsEventsScreen
          searchQuery={searchQuery}
          favoritesOnly={favoritesOnly}
          refreshTick={matchesRefreshTick}
          onLoadingChange={setMatchesLoading}
        />
      ) : liveLoading && groupedChannels.length === 0 ? (
        <div className="flex flex-col items-center justify-center py-20">
          <Material3Loader size={52} color={accent.hex} label="Loading channels..." showContainer />
        </div>
      ) : groupedChannels.length === 0 ? (
        <div className="rounded-3xl bg-white/[0.04] border border-white/10 py-14 px-6 text-center space-y-3">
          <Tv className="h-9 w-9 text-slate-400 mx-auto" />
          <p className="text-sm font-semibold text-white">No Live Channels Available</p>
          {Object.values(liveErrors).length > 0 && (
            <p className="text-xs text-slate-400 max-w-md mx-auto">{Object.values(liveErrors)[0]}</p>
          )}
          <button
            type="button"
            onClick={() => void refreshLiveChannels(true)}
            className="min-h-[44px] px-5 rounded-2xl text-xs font-bold text-white inline-flex items-center gap-2 cursor-pointer"
            style={{ backgroundColor: accent.hex }}
          >
            <RefreshCw className="h-4 w-4" />
            <span>Reload Channels</span>
          </button>
        </div>
      ) : !showingChannelGrid ? (
        /* Category Tiles Grid with PlayFy Logos */
        <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3.5">
          {categoryTiles.map((cat, idx) => (
            <motion.button
              key={cat.id}
              type="button"
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.2, delay: Math.min(idx * 0.02, 0.24) }}
              whileTap={{ scale: 0.97 }}
              onClick={() => setSelectedCategory(cat.id)}
              className="group text-left rounded-3xl p-4 bg-[#121622]/90 hover:bg-[#192033] border border-white/10 hover:border-white/25 transition-all flex flex-col items-center justify-between gap-3 shadow-lg cursor-pointer min-h-[154px]"
              style={{
                backgroundImage: `radial-gradient(circle at 50% 0%, ${getCategoryTileAccent(
                  cat.label
                )}, transparent 72%)`,
              }}
            >
              <LiveCategoryOrbBadge id={cat.id} label={cat.label} logoUrl={cat.logoUrl} />
              <div className="w-full text-center space-y-0.5">
                <p className="text-sm font-bold text-white truncate">{cat.label}</p>
                <p className="text-[11px] text-slate-400 font-medium tabular-nums inline-flex items-center gap-1 justify-center">
                  <span>{cat.count} channels</span>
                  <ChevronRight className="h-3 w-3 opacity-60 group-hover:translate-x-0.5 transition-transform" />
                </p>
              </div>
            </motion.button>
          ))}
        </div>
      ) : (
        /* Channel Cards Grid */
        <div className="space-y-3 ui-enter">
          {selectedCategory && (
            <div className="flex items-center justify-between px-1">
              <div className="flex items-center gap-2">
                <Radio className="h-4 w-4" style={{ color: accent.hex }} />
                <h2 className="text-base font-bold text-white">
                  {selectedCategory === 'All' ? 'All Channels' : selectedCategory}
                </h2>
                <span className="text-xs text-slate-400 tabular-nums">
                  · {filteredChannels.length} channels
                </span>
              </div>
              {liveLoading && <Material3Loader size={24} color={accent.hex} />}
            </div>
          )}

          {filteredChannels.length === 0 ? (
            <div className="rounded-3xl bg-white/[0.04] border border-white/10 py-14 px-6 text-center space-y-2">
              <Tv className="h-8 w-8 text-slate-400 mx-auto" />
              <p className="text-sm font-semibold text-white">No matching channels</p>
              <p className="text-xs text-slate-400">Try a different search or category filter.</p>
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-3">
              {filteredChannels.map((grp) => {
                const isFav = grp.feeds.some((f) => favoriteChannelIds.includes(f.id));
                const mirrorCount = grp.feeds.length;
                return (
                  <div
                    key={grp.key}
                    role="button"
                    tabIndex={0}
                    onClick={() => handlePlayGroup(grp)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        handlePlayGroup(grp);
                      }
                    }}
                    className="group rounded-2xl p-3.5 bg-[#121622]/90 hover:bg-[#192033] border border-white/10 hover:border-white/25 transition-all flex items-center gap-3 cursor-pointer shadow-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/40"
                  >
                    <ChannelLogoImg name={grp.name} logo={grp.logo} />

                    <div className="min-w-0 flex-1 space-y-0.5">
                      <p className="text-sm font-bold text-white truncate">{grp.name}</p>
                      <p className="text-[11px] text-slate-400 truncate">
                        {grp.group}
                        {mirrorCount > 1 ? ` · ${mirrorCount} feeds` : ''}
                      </p>
                    </div>

                    <div className="flex items-center gap-1 shrink-0">
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          toggleFavoriteChannel(grp.primary.id);
                        }}
                        aria-label={isFav ? `Remove ${grp.name} from favorites` : `Favorite ${grp.name}`}
                        className="min-h-[40px] min-w-[40px] rounded-xl flex items-center justify-center text-slate-400 hover:text-rose-400 hover:bg-white/[0.06] transition-colors cursor-pointer"
                      >
                        <Heart className={`h-4 w-4 ${isFav ? 'fill-current text-rose-500' : ''}`} />
                      </button>
                      <span
                        className="min-h-[40px] min-w-[40px] rounded-xl flex items-center justify-center text-white shadow-sm group-hover:scale-105 transition-transform"
                        style={{ backgroundColor: accent.hex }}
                      >
                        <Play className="h-4 w-4 fill-current" />
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}
    </div>
  );
});

LiveTvScreen.displayName = 'LiveTvScreen';
