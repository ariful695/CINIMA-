import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Activity,
  AlertCircle,
  ArrowLeft,
  Atom,
  Baby,
  CheckCircle2,
  CircleDot,
  Film,
  Flame,
  Globe2,
  Heart,
  Music2,
  Newspaper,
  Play,
  Radio,
  RefreshCw,
  Search,
  Settings,
  Sparkles,
  Trophy,
  Tv,
  WifiOff,
  X,
} from 'lucide-react';
import { AnimatePresence, motion } from 'motion/react';
import { iptvParser } from '../services/iptvParser';
import { liveTvAddonService } from '../services/liveTvAddonService';
import { cricbuzzService } from '../services/cricbuzzService';
import { useAppState } from '../state/AppContext';
import { LiveChannel, SportsEvent } from '../types/media';
import { getCategoryTileAccent, LiveCategoryOrbBadge } from './LiveCategoryTileVisuals';
import { SportsEventsScreen } from './SportsEventsScreen';
import { sanitizeSourceDisplayName } from '../utils/streamFilters';

const PAGE_SIZE = 36;

const CURATED_LIVE_CATEGORIES: Array<{
  id: string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}> = [
  { id: 'All', label: 'All Live', icon: Tv },
  { id: 'Sports', label: 'Sports', icon: Flame },
  { id: 'Cricket', label: 'Cricket', icon: Trophy },
  { id: 'Football', label: 'Football', icon: CircleDot },
  { id: 'News', label: 'News', icon: Newspaper },
  { id: 'Kids', label: 'Kids', icon: Baby },
  { id: 'Infotainment', label: 'Infotainment', icon: Atom },
  { id: 'Entertainment', label: 'Entertainment', icon: Sparkles },
  { id: 'Movies', label: 'Movies', icon: Film },
  { id: 'Music', label: 'Music', icon: Music2 },
  { id: 'Bangla', label: 'Bangla', icon: Globe2 },
  { id: 'India', label: 'India', icon: Globe2 },
  { id: 'Pakistan', label: 'Pakistan', icon: Globe2 },
  { id: 'UK', label: 'UK', icon: Globe2 },
  { id: 'USA', label: 'United States', icon: Globe2 },
  { id: 'Favorites', label: 'Favorites', icon: Heart },
];

function cleanChannelBaseName(rawName: string): string {
  return (rawName || '')
    .replace(/\[[^\]]*\]/g, ' ')
    .replace(
      /\((?:[^)]*\b(?:1080p|720p|480p|360p|4k|uhd|fhd|hd|sd|hevc|h\.?265|h\.?264|backup|feed|alt|mirror|server|live|not\s*24\/7|geo-?blocked|opt|hls|dash)\b[^)]*)\)/gi,
      ' '
    )
    .replace(/\b(4k|uhd|fhd|hd|sd|1080p|720p|480p|360p|hevc|h\.?265|h\.?264|backup|feed|alt|mirror|server|live)\b/gi, ' ')
    .replace(/[^\p{L}\p{N}\s]+/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function scoreLiveSourceName(nameOrId: string): number {
  const s = (nameOrId || '').toLowerCase();
  if (s.includes('prime x')) return 15;
  if (s.includes('fancode')) return 120;
  if (s.includes('sonyliv') || s.includes('crichd')) return 115;
  if (s.includes('akash go')) return 114;
  if (s.includes('ayna') || s.includes('sony bd')) return 112;
  if (s.includes('zee5 hd')) return 110;
  if (s.includes('waves ott') || s.includes('pluto tv') || s.includes('samsung') || s.includes('tubi tv')) return 108;
  if (s.includes('tapmad') || s.includes('prime live')) return 105;
  if (s.includes('bangla') || s.includes('india 2') || s.includes('pakistan') || s.includes('united states')) return 96;
  if (s.includes('sky sports') || s.includes('free sports')) return 88;
  if (s.includes('jiohotstar') || s.includes('jio cinema') || s.includes('jiotv+')) return 85;
  if (s.includes('india tv') || s === 'india' || s === 'uk') return 84;
  if (s.includes('toffee') || s.includes('voot bd')) return 78;
  if (s.includes('sun direct') || s.includes('dish tv') || s.includes('dangal') || s.includes('sun nxt')) return 75;
  if (s.includes('sofast') || s.includes('distro') || s.includes('pishow')) return 70;
  if (s.includes('world tv')) return 60;
  return 50;
}

function getNormalizedSourceKey(ch: LiveChannel): string {
  return (ch.playlistName || ch.playlistId || 'Live Source').trim().toLowerCase();
}

function scoreLiveFeedPriority(ch: LiveChannel, healthMap: Record<string, boolean>): number {
  let score = 0;
  const health = healthMap[ch.id];
  if (health === true) score += 1000;
  else if (health === false) score -= 1000;
  const isLazy = Boolean(ch.stremioMeta) || ch.streamUrl.startsWith('stremio-lazy://');
  if (!isLazy) score += 200;
  score += scoreLiveSourceName(`${ch.playlistId} ${ch.playlistName}`);
  const nameLower = (ch.name || '').toLowerCase();
  if (nameLower.includes('geo-blocked') || nameLower.includes('[geo')) {
    score -= 120;
  }
  if (nameLower.includes('not 24/7')) {
    score -= 40;
  }
  if (!ch.needsRemux) score += 30;
  return score;
}

function getGroupSortBucket(entry: GroupedChannelEntry, healthMap: Record<string, boolean>): number {
  const health = healthMap[entry.primary.id];
  if (health === true) return 3;
  if (health === false) return -2;
  const nameLower = (entry.primary.name || '').toLowerCase();
  if (nameLower.includes('geo-blocked') || nameLower.includes('[geo')) return -1;
  const srcScore = scoreLiveSourceName(`${entry.primary.playlistId} ${entry.primary.playlistName}`);
  if (srcScore >= 90) return 2;
  return 1;
}

function channelMatchesCategory(ch: LiveChannel, category: string, favoriteIds: string[]): boolean {
  if (category === 'All') return true;
  if (category === 'Favorites') return favoriteIds.includes(ch.id);
  const g = (ch.group || '').toLowerCase();
  const n = (ch.name || '').toLowerCase();
  const p = (ch.playlistName || '').toLowerCase();
  const d = (ch.description || '').toLowerCase();
  const country = (ch.country || '').toLowerCase();
  const c = category.toLowerCase();
  if (g === c) return true;
  const hay = `${g} ${n} ${p} ${country} ${d}`;
  if (c === 'cricket') {
    return /\b(cricket|ipl|psl|bbl|wbbl|cpl|ilt20|sa20|bpl|t20|t10|odi|test match|ranji|ashes|hundred|willow|cric|pcb|bcci|ptv sports|a sports|ten cricket|star sports|sky sports cricket|fox cricket|super\s*sport\s*cricket|scorchers|hurricanes|warriorz|capitals)\b/i.test(
      hay
    );
  }
  if (c === 'football') {
    return /\b(football|soccer|futebol|epl|premier league|ucl|champions league|europa|la liga|serie a|bundesliga|ligue 1|mls|fifa|uefa|mutv|lfctv|chelsea tv|real madrid|barca|laliga|tnt sports|sky sports premier|sky sports football|bein sports|espnsoccer|dazn|premiere|sportv|copa)\b/i.test(
      hay
    );
  }
  if (c === 'sports') {
    return /\b(sport|sports|esportes?|cricket|football|soccer|futebol|ten|sony|star|espn|fox sports|bein|f1|racing|wwe|ufc|nba|nfl|mlb|nhl|golf|tennis|dazn|tnt sports|sky sports|eurosport|red bull|fancode|crichd|tapmad|t sports)\b/i.test(
      hay
    );
  }
  if (c === 'news') {
    return /\b(news|not[ií]cias?|cnn|bbc|al jazeera|sky news|ndtv|aaj tak|republic|wion|bloomberg|cnbc|msnbc|abp|zee news|france 24|dw|fox news|euronews|reuters|somoy|jamuna|ekattor|dd news|sansad)\b/i.test(
      hay
    );
  }
  if (c === 'infotainment') {
    return /\b(discovery|nat geo|national geographic|history|animal planet|tlc|science|travel|bbc earth|sony bbc|infotainment|docu|knowledge|investigat|wildlife|planet)\b/i.test(
      hay
    );
  }
  if (c === 'entertainment') {
    return /\b(entertain|variedades?|abertos?|drama|comedy|lifestyle|general|geral|series|tv|colors|zeetv|zee tv|sony|sab|star plus|star jalsha|zee bangla|mtv|bravo|tlc|amc|usa network|fx|tnt|tbs|cbs|nbc|abc|fox|dangal)\b/i.test(
      hay
    );
  }
  if (c === 'movies') {
    return /\b(movie|movies|cinema|film|films|filmes?|hbo|star gold|set max|zee cinema|pictures|thriller|action|showtime|cinemax|starz|tcm|paramount|sony max|b4u movies|jio cinema)\b/i.test(
      hay
    );
  }
  if (c === 'music') {
    return /\b(music|mtv|9xm|vh1|b4u music|mastiii|zing|gaan|songs|hits|radio|fm|audio|beats|concert)\b/i.test(
      hay
    );
  }
  if (c === 'kids') {
    return /\b(kid|kids|infantil|crian[cç]as?|cartoon|desenhos?|anim|disney|nick|nickelodeon|pogo|cn|cartoon network|hungama|sonic|baby|pbs kids|boomerang|chutti)\b/i.test(
      hay
    );
  }
  if (c === 'bangla') {
    return /\b(bangla|bengali|kolkata|dhaka|bd|toffee|ayna|jagobd|bdix|voot bd|sony bd|zee bangla|star jalsha|colors bangla|somoy|jamuna|ekattor|independent|channel i|ntv|rtv|atn|gtv|maasranga|boishakhi|t sports|tsports|banglavision|desh tv|deepto)\b/i.test(
      hay
    );
  }
  if (c === 'india') {
    return /\b(india|hindi|desi|star|zee|sony|colors|sab|aaj tak|ndtv|republic|dd |doordarshan|waves|jio|sun|dangal|watcho|tata|fancode ind|sonyliv|voot|b4u|shemaroo|9xm|tamil|telugu|malayalam|kannada|punjabi|marathi)\b/i.test(
      hay
    );
  }
  if (c === 'pakistan') {
    return /\b(pakistan|pak|ptv|geo|ary|hum|samaa|express|tapmad|a sports|dunya|bol|92 news|abb takk|urdu)\b/i.test(
      hay
    );
  }
  if (c === 'uk') {
    return /\b(uk|united kingdom|british|bbc|itv|channel 4|channel 5|sky|e4|dave|bt sport|tnt sports|talksport|gb news)\b/i.test(
      hay
    );
  }
  if (c === 'usa') {
    return /\b(usa|united states|us|american|nbc|cbs|abc|fox|espn|cnn|msnbc|cnbc|hbo|showtime|amc|tnt|tbs|fx|usa network|pluto|samsung tv|distro)\b/i.test(
      hay
    );
  }
  return g.includes(c);
}

interface GroupedChannelEntry {
  key: string;
  displayName: string;
  primary: LiveChannel;
  feeds: LiveChannel[];
}

function getCategoryPreviewAccent(group: string, name: string): {
  glow: string;
  secondaryGlow: string;
  accentText: string;
} {
  const hay = `${group} ${name}`.toLowerCase();
  if (/\b(cricket|ipl|psl|willow|cric)\b/i.test(hay)) {
    return {
      glow: 'rgba(16, 185, 129, 0.24)',
      secondaryGlow: 'rgba(245, 158, 11, 0.16)',
      accentText: 'text-emerald-300',
    };
  }
  if (/\b(football|soccer|epl|ucl|liga|serie|bundesliga)\b/i.test(hay)) {
    return {
      glow: 'rgba(59, 130, 246, 0.26)',
      secondaryGlow: 'rgba(16, 185, 129, 0.15)',
      accentText: 'text-sky-300',
    };
  }
  if (/\b(sport|racing|f1|ufc|nba|nfl|espn|ten)\b/i.test(hay)) {
    return {
      glow: 'rgba(229, 9, 20, 0.24)',
      secondaryGlow: 'rgba(249, 115, 22, 0.14)',
      accentText: 'text-rose-300',
    };
  }
  if (/\b(news|cnn|bbc|bloomberg|cnbc|ndtv)\b/i.test(hay)) {
    return {
      glow: 'rgba(6, 182, 212, 0.22)',
      secondaryGlow: 'rgba(59, 130, 246, 0.14)',
      accentText: 'text-cyan-300',
    };
  }
  if (/\b(movie|cinema|film|hbo)\b/i.test(hay)) {
    return {
      glow: 'rgba(139, 92, 246, 0.24)',
      secondaryGlow: 'rgba(229, 9, 20, 0.14)',
      accentText: 'text-violet-300',
    };
  }
  if (/\b(kid|cartoon|disney|nick)\b/i.test(hay)) {
    return {
      glow: 'rgba(20, 184, 166, 0.24)',
      secondaryGlow: 'rgba(250, 204, 21, 0.14)',
      accentText: 'text-teal-300',
    };
  }
  return {
    glow: 'rgba(59, 130, 246, 0.20)',
    secondaryGlow: 'rgba(148, 163, 184, 0.12)',
    accentText: 'text-slate-300',
  };
}

function cleanLogoUrl(raw?: string): string | undefined {
  const trimmed = (raw || '').trim();
  if (!trimmed) return undefined;
  const lower = trimmed.toLowerCase();
  if (
    lower === 'null' ||
    lower === 'undefined' ||
    lower === 'none' ||
    lower === 'n/a' ||
    lower === 'false' ||
    lower === '-'
  ) {
    return undefined;
  }
  if (trimmed.startsWith('/')) return trimmed;
  if (!/^https?:\/\//i.test(trimmed)) return undefined;
  if (
    trimmed.startsWith('http://') &&
    typeof window !== 'undefined' &&
    window.location.protocol === 'https:'
  ) {
    return `/api/proxy?url=${encodeURIComponent(trimmed)}`;
  }
  return trimmed;
}

let cachedPlayfyCategoryLogos: Record<string, string> | null = null;
let playfyCategoryLogosPromise: Promise<Record<string, string>> | null = null;

async function loadPlayfyCategoryLogos(): Promise<Record<string, string>> {
  if (cachedPlayfyCategoryLogos) return cachedPlayfyCategoryLogos;
  if (!playfyCategoryLogosPromise) {
    playfyCategoryLogosPromise = fetch('/api/playfy/categories')
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        const map: Record<string, string> = {};
        const list = Array.isArray(data?.categories) ? data.categories : [];
        for (const item of list) {
          const title = typeof item?.title === 'string' ? item.title.trim().toLowerCase() : '';
          const img = cleanLogoUrl(typeof item?.image === 'string' ? item.image : undefined);
          if (title && img) {
            map[title] = img;
            if (title === 'usa') map['united states'] = img;
            if (title === 'united states') map['usa'] = img;
          }
        }
        cachedPlayfyCategoryLogos = map;
        return map;
      })
      .catch(() => {
        playfyCategoryLogosPromise = null;
        return {};
      });
  }
  return playfyCategoryLogosPromise;
}

const ChannelPreviewThumbnail: React.FC<{
  channel: LiveChannel;
  compact?: boolean;
  showPlayHover?: boolean;
}> = ({ channel, compact = false, showPlayHover = true }) => {
  const [thumbFailed, setThumbFailed] = useState(false);

  const safeThumb = cleanLogoUrl(channel.thumbnail);
  const safeLogo = cleanLogoUrl(channel.logo);
  const primaryArtwork = safeThumb || safeLogo;
  const hasDistinctBackdrop = Boolean(
    safeThumb &&
      safeLogo &&
      safeThumb !== safeLogo &&
      !thumbFailed
  );

  useEffect(() => {
    setThumbFailed(false);
  }, [channel.thumbnail, channel.logo]);

  const accent = getCategoryPreviewAccent(channel.group, channel.name);
  const initials = channel.name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((w) => w[0]?.toUpperCase() || '')
    .join('');

  return (
    <div
      className="aspect-video w-full rounded-xl border border-white/[0.08] overflow-hidden relative flex items-center justify-center bg-[#060911]"
      style={{
        backgroundImage: `radial-gradient(circle at 80% 20%, ${accent.glow}, transparent 58%), radial-gradient(circle at 18% 85%, ${accent.secondaryGlow}, transparent 55%)`,
      }}
    >
      {/* Subtle studio broadcast scan-grid texture */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 opacity-[0.07]"
        style={{
          backgroundImage:
            'linear-gradient(to right, rgba(255,255,255,0.45) 1px, transparent 1px), linear-gradient(to bottom, rgba(255,255,255,0.45) 1px, transparent 1px)',
          backgroundSize: '24px 24px',
        }}
      />

      {hasDistinctBackdrop && safeThumb ? (
        <>
          <img
            src={safeThumb}
            alt={`${channel.name} preview`}
            referrerPolicy="no-referrer"
            loading="lazy"
            onError={() => setThumbFailed(true)}
            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
          />
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 bg-gradient-to-t from-[#070A12]/80 via-[#070A12]/15 to-transparent"
          />
        </>
      ) : primaryArtwork && !thumbFailed ? (
        <>
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0"
            style={{
              background:
                'radial-gradient(circle at 50% 45%, rgba(59, 130, 246, 0.14), rgba(7, 10, 18, 0.85) 75%)',
            }}
          />
          <div className={`relative z-[1] flex items-center justify-center w-full h-full ${compact ? 'p-2' : 'p-3.5'}`}>
            <img
              src={primaryArtwork}
              alt={`${channel.name} preview`}
              referrerPolicy="no-referrer"
              loading="lazy"
              onError={() => setThumbFailed(true)}
              className="max-h-[90%] max-w-[92%] object-contain drop-shadow-[0_0_8px_rgba(255,255,255,0.22)] drop-shadow-[0_6px_18px_rgba(0,0,0,0.85)] transition-transform duration-300 group-hover:scale-110"
            />
          </div>
        </>
      ) : (
        <div className="relative z-[1] flex flex-col items-center justify-center gap-1.5 px-3 text-center">
          <div
            className={`${
              compact ? 'h-10 w-10 text-xs' : 'h-12 w-12 text-sm'
            } rounded-xl bg-white/[0.07] border border-white/15 flex items-center justify-center font-display font-bold text-white shadow-inner`}
          >
            {initials || <Tv className="h-5 w-5 text-slate-300" />}
          </div>
          {!compact && (
            <span className={`text-[10px] font-semibold uppercase tracking-wider truncate max-w-[16ch] ${accent.accentText}`}>
              {channel.group || 'Live TV'}
            </span>
          )}
        </div>
      )}

      {/* Subtle hover play affordance */}
      {showPlayHover && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-[2] flex items-center justify-center bg-black/30 opacity-0 group-hover:opacity-100 group-focus-visible:opacity-100 transition-opacity duration-150"
        >
          <div className="h-11 w-11 rounded-full bg-[#E50914]/95 text-white flex items-center justify-center shadow-lg shadow-[#E50914]/35">
            <Play className="h-4 w-4 fill-current ml-0.5" />
          </div>
        </div>
      )}
    </div>
  );
};

export const LiveTvScreen: React.FC = React.memo(() => {
  const {
    liveChannels,
    liveErrors,
    liveLoading,
    refreshLiveChannels,
    startPlayback,
    openLibrarySection,
    favoriteChannelIds,
    toggleFavoriteChannel,
    channelHealthMap,
    mergeChannelHealth,
  } = useAppState();

  const [liveSection, setLiveSection] = useState<'channels' | 'events' | 'highlights'>('events');
  const [liveBrowseView, setLiveBrowseView] = useState<'categories' | 'channels'>('categories');
  const [sportsLoading, setSportsLoading] = useState(false);
  const [sportsRefreshTick, setSportsRefreshTick] = useState(0);

  const [selectedGroup, setSelectedGroup] = useState<string>('All');
  const [selectedSource, setSelectedSource] = useState<string>('all');
  const [channelFilter, setChannelFilter] = useState('');
  const [searchOpen, setSearchOpen] = useState(false);
  const [favoritesOnly, setFavoritesOnly] = useState(false);
  const [httpsOnly, setHttpsOnly] = useState(false);
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);
  const [probing, setProbing] = useState(false);
  const [checkingIds, setCheckingIds] = useState<Set<string>>(new Set());
  const [verifiedOnly, setVerifiedOnly] = useState(false);

  const [showAllErrors, setShowAllErrors] = useState(false);
  const [errorsDismissed, setErrorsDismissed] = useState(false);
  const [playfyCategoryLogos, setPlayfyCategoryLogos] = useState<Record<string, string>>(
    () => cachedPlayfyCategoryLogos || {}
  );

  const healthMapRef = useRef(channelHealthMap);
  healthMapRef.current = channelHealthMap;

  useEffect(() => {
    let active = true;
    void loadPlayfyCategoryLogos().then((logos) => {
      if (active && Object.keys(logos).length > 0) {
        setPlayfyCategoryLogos(logos);
      }
    });
    return () => {
      active = false;
    };
  }, []);

  const resolveTileLogoUrl = (id: string, label: string): string | undefined => {
    const k = id.trim().toLowerCase();
    const l = label.trim().toLowerCase();
    if (k === 'all' || k === 'favorites') return undefined;
    return playfyCategoryLogos[k] || playfyCategoryLogos[l];
  };

  useEffect(() => {
    setErrorsDismissed(false);
  }, [liveErrors]);

  // Reset pagination when filters change
  useEffect(() => {
    setVisibleCount(PAGE_SIZE);
  }, [selectedGroup, selectedSource, channelFilter, favoritesOnly, httpsOnly, verifiedOnly]);

  const availableSources = useMemo(() => {
    const map = new Map<string, { id: string; name: string; count: number }>();
    for (const ch of liveChannels) {
      const id = getNormalizedSourceKey(ch);
      const displayName = sanitizeSourceDisplayName(ch.playlistName || ch.playlistId, 'Live Broadcast');
      const existing = map.get(id);
      if (existing) {
        existing.count += 1;
      } else {
        map.set(id, { id, name: displayName, count: 1 });
      }
    }
    return Array.from(map.values()).sort(
      (a, b) => scoreLiveSourceName(b.name) - scoreLiveSourceName(a.name)
    );
  }, [liveChannels]);

  const categoryTilesWithCounts = useMemo(() => {
    return CURATED_LIVE_CATEGORIES.map((cat) => {
      const count =
        cat.id === 'All'
          ? liveChannels.length
          : liveChannels.filter((ch) => channelMatchesCategory(ch, cat.id, favoriteChannelIds))
              .length;
      return { ...cat, count };
    }).filter((cat) => {
      if (cat.id === 'All' || cat.id === 'Favorites') return true;
      if (liveChannels.length === 0) return true;
      return cat.count > 0;
    });
  }, [liveChannels, favoriteChannelIds]);

  const openCategoryTile = (catId: string) => {
    setSelectedSource('all');
    setSelectedGroup(catId);
    setFavoritesOnly(catId === 'Favorites');
    setLiveBrowseView('channels');
  };

  const openSourceTile = (sourceId: string) => {
    setSelectedGroup('All');
    setFavoritesOnly(false);
    setSelectedSource(sourceId);
    setLiveBrowseView('channels');
  };

  const activeCategoryMeta = useMemo(() => {
    if (selectedSource !== 'all') {
      const src = availableSources.find((s) => s.id === selectedSource);
      return {
        id: selectedSource,
        label: src?.name || 'Channel Network',
        subtitle: 'Broadcast Network',
      };
    }
    const cat = CURATED_LIVE_CATEGORIES.find((c) => c.id === selectedGroup);
    return {
      id: selectedGroup,
      label: cat?.label || selectedGroup,
      subtitle: selectedGroup === 'All' ? 'All Live Channels' : 'Category',
    };
  }, [selectedSource, selectedGroup, availableSources]);

  useEffect(() => {
    if (selectedSource !== 'all' && !availableSources.some((s) => s.id === selectedSource)) {
      setSelectedSource('all');
    }
  }, [availableSources, selectedSource]);

  const protocolFiltered = useMemo(() => {
    let list = liveChannels;
    if (selectedSource !== 'all') {
      list = list.filter((ch) => getNormalizedSourceKey(ch) === selectedSource);
    }
    if (!httpsOnly) return list;
    return list.filter(
      (ch) =>
        ch.streamUrl.startsWith('https://') ||
        ch.streamUrl.startsWith('/api/') ||
        ch.streamUrl.startsWith('stremio-lazy://')
    );
  }, [liveChannels, selectedSource, httpsOnly]);

  const baseMatchingChannels = useMemo(() => {
    const q = channelFilter.trim().toLowerCase();
    const queryTerms = q ? q.split(/\s+/).filter(Boolean) : [];

    return protocolFiltered.filter((ch) => {
      if (favoritesOnly && !favoriteChannelIds.includes(ch.id)) return false;
      // When a query is entered, search across all categories globally
      const matchesGroup =
        queryTerms.length > 0
          ? true
          : channelMatchesCategory(ch, selectedGroup, favoriteChannelIds);
      if (!matchesGroup) return false;

      if (queryTerms.length === 0) return true;

      const searchableText = `${ch.name} ${ch.group} ${ch.playlistName} ${ch.country || ''} ${ch.description || ''}`.toLowerCase();
      return queryTerms.every((term) => searchableText.includes(term));
    });
  }, [protocolFiltered, selectedGroup, channelFilter, favoritesOnly, favoriteChannelIds]);

  const filteredChannels = useMemo(() => {
    if (!verifiedOnly) return baseMatchingChannels;
    return baseMatchingChannels.filter((ch) => channelHealthMap[ch.id] === true);
  }, [baseMatchingChannels, verifiedOnly, channelHealthMap]);

  // Group duplicate feeds sharing normalized base channel name & deduplicate identical URLs
  const groupedChannels = useMemo<GroupedChannelEntry[]>(() => {
    const groupMap = new Map<string, GroupedChannelEntry>();
    for (const ch of filteredChannels) {
      const cleanName = cleanChannelBaseName(ch.name) || ch.name.trim();
      const key = cleanName.toLowerCase();
      const existing = groupMap.get(key);
      if (!existing) {
        groupMap.set(key, {
          key,
          displayName: cleanName,
          primary: ch,
          feeds: [ch],
        });
      } else {
        const alreadyHasUrl = existing.feeds.some(
          (f) => f.streamUrl.trim() === ch.streamUrl.trim()
        );
        if (!alreadyHasUrl) {
          existing.feeds.push(ch);
        }
      }
    }
    const entries = Array.from(groupMap.values());
    for (const entry of entries) {
      if (entry.feeds.length > 1) {
        entry.feeds.sort(
          (a, b) => scoreLiveFeedPriority(b, channelHealthMap) - scoreLiveFeedPriority(a, channelHealthMap)
        );
        entry.primary = entry.feeds[0];
      }
    }
    entries.sort(
      (a, b) => getGroupSortBucket(b, channelHealthMap) - getGroupSortBucket(a, channelHealthMap)
    );
    return entries;
  }, [filteredChannels, channelHealthMap]);

  const healthSummary = useMemo(() => {
    let playable = 0;
    let offline = 0;
    for (const entry of groupedChannels) {
      const status = channelHealthMap[entry.primary.id];
      if (status === true) playable += 1;
      else if (status === false) offline += 1;
    }
    return { playable, offline };
  }, [groupedChannels, channelHealthMap]);

  const spotlightEntry = useMemo(() => {
    if (groupedChannels.length === 0) return null;
    return (
      groupedChannels.find(
        (g) =>
          channelMatchesCategory(g.primary, 'Cricket', favoriteChannelIds) ||
          channelMatchesCategory(g.primary, 'Football', favoriteChannelIds) ||
          channelHealthMap[g.primary.id] === true
      ) || groupedChannels[0]
    );
  }, [groupedChannels, favoriteChannelIds, channelHealthMap]);

  const handleScanPlayable = async (limit = 36) => {
    const targetGroups = groupedChannels
      .filter((entry) => entry.feeds.every((f) => healthMapRef.current[f.id] === undefined))
      .slice(0, limit);
    if (targetGroups.length === 0) return;

    setProbing(true);
    setCheckingIds(new Set(targetGroups.map((g) => g.primary.id)));
    try {
      for (let i = 0; i < targetGroups.length; i += 4) {
        const batch = targetGroups.slice(i, i + 4);
        const batchResults: Record<string, boolean> = {};
        await Promise.all(
          batch.map(async (entry) => {
            const orderedFeeds = [
              entry.primary,
              ...entry.feeds.filter((f) => f.id !== entry.primary.id),
            ].slice(0, 3);
            let workingFeedId: string | null = null;
            const failedFeedIds: string[] = [];
            for (const feed of orderedFeeds) {
              let playable = false;
              await iptvParser.probeChannelsBatch(
                [feed],
                (res) => {
                  playable = Boolean(res[feed.id]);
                },
                1
              );
              if (playable) {
                workingFeedId = feed.id;
                break;
              }
              failedFeedIds.push(feed.id);
            }
            for (const fId of failedFeedIds) {
              batchResults[fId] = false;
            }
            if (workingFeedId) {
              batchResults[workingFeedId] = true;
            } else {
              batchResults[entry.primary.id] = false;
            }
          })
        );
        mergeChannelHealth(batchResults);
        setCheckingIds((prev) => {
          const next = new Set(prev);
          for (const entry of batch) {
            next.delete(entry.primary.id);
          }
          return next;
        });
      }
    } finally {
      setCheckingIds(new Set());
      setProbing(false);
    }
  };

  const pagedGroups = useMemo(
    () => groupedChannels.slice(0, visibleCount),
    [groupedChannels, visibleCount]
  );

  const errorEntries = Object.entries(liveErrors);

  const cricfyLiveMatches = useMemo(() => {
    return cricbuzzService.extractCricfyMatchEvents(liveChannels);
  }, [liveChannels]);

  const handlePlayCricfyMatch = (match: SportsEvent) => {
    if (match.channels.length === 0) return;
    const primary = match.channels[0];
    const cleanPrimarySource = sanitizeSourceDisplayName(primary.playlistName, 'Live Sports');
    const fullChannel: LiveChannel = {
      id: `${match.id}-${primary.id}`,
      name: primary.name,
      group: 'Sports',
      logo: primary.logo,
      streamUrl: primary.streamUrl,
      playlistId: primary.playlistName || 'cricfy-live',
      playlistName: cleanPrimarySource,
      isLive: true,
      country: primary.country,
      headers: primary.headers,
      needsRemux: primary.needsRemux,
      streamFormat: primary.streamFormat,
      drm: primary.drm,
      stremioMeta: primary.stremioMeta,
    };

    const fallbackFeeds: LiveChannel[] = match.channels.slice(1).map((c) => ({
      id: `${match.id}-${c.id}`,
      name: c.name,
      group: 'Sports',
      logo: c.logo,
      streamUrl: c.streamUrl,
      playlistId: c.playlistName || 'cricfy-live',
      playlistName: sanitizeSourceDisplayName(c.playlistName, 'Live Sports'),
      isLive: true,
      country: c.country,
      headers: c.headers,
      needsRemux: c.needsRemux,
      streamFormat: c.streamFormat,
      drm: c.drm,
      stremioMeta: c.stremioMeta,
    }));

    startPlayback({
      mediaId: match.matchId || 0,
      mediaType: 'live',
      title: `${match.team1.name} vs ${match.team2.name}`,
      subtitle: `${match.leagueName} · Streaming on ${cleanPrimarySource}`,
      liveChannel: fullChannel,
      fallbackFeeds,
    });
  };

  const handlePlayGroup = (entry: GroupedChannelEntry) => {
    const allFeeds = [
      entry.primary,
      ...entry.feeds.filter((f) => f.id !== entry.primary.id),
    ];
    const healthyOrUntested = allFeeds.filter((f) => channelHealthMap[f.id] !== false);
    const orderedFeeds = healthyOrUntested.length > 0 ? healthyOrUntested : allFeeds;
    const channel = orderedFeeds[0];
    startPlayback({
      mediaId: 0,
      mediaType: 'live',
      title: entry.displayName || channel.name,
      subtitle: `${channel.group} · ${sanitizeSourceDisplayName(channel.playlistName, 'Live Broadcast')}${orderedFeeds.length > 1 ? ` · ${orderedFeeds.length} Feeds` : ''}`,
      liveChannel: channel,
      fallbackFeeds: orderedFeeds.slice(1),
    });
  };

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-3 sm:py-5 space-y-2.5 sm:space-y-4">
      {/* Broadcast Top Header — compact single-row on mobile so channel cards sit above the fold */}
      <div className="flex flex-nowrap items-center justify-between gap-2 sm:gap-3">
        <div className="min-w-0">
          <div className="flex flex-wrap items-baseline gap-x-2.5 gap-y-0.5">
            <h1 className="font-display text-xl sm:text-3xl font-bold tracking-tight text-white whitespace-nowrap">
              Live TV
            </h1>
            {liveSection === 'channels' && (
              <span className="text-[11px] sm:text-xs font-mono-tabular text-slate-400 truncate">
                {groupedChannels.length.toLocaleString()} ch
                {(healthSummary.playable > 0 || healthSummary.offline > 0) && (
                  <>
                    {' · '}
                    <span className="text-emerald-400">{healthSummary.playable} playable</span>
                    {healthSummary.offline > 0 && (
                      <>
                        {' · '}
                        <span className="text-rose-400">{healthSummary.offline} offline</span>
                      </>
                    )}
                  </>
                )}
              </span>
            )}
          </div>
          <p className="hidden sm:block text-xs text-slate-400 mt-0.5 truncate">
            {liveSection === 'channels'
              ? `${availableSources.length} active ${availableSources.length === 1 ? 'source' : 'sources'} · Instant live tuning`
              : 'Live cricket fixtures & sports broadcast feeds'}
          </p>
        </div>

        <div className="flex items-center gap-1.5 sm:gap-2 shrink-0">
          <button
            type="button"
            onClick={() => {
              const next = !favoritesOnly;
              setFavoritesOnly(next);
              if (next) {
                setSelectedGroup('Favorites');
                setSelectedSource('all');
                setLiveBrowseView('channels');
              } else if (selectedGroup === 'Favorites') {
                setSelectedGroup('All');
              }
            }}
            aria-label={favoritesOnly ? 'Show all channels' : 'Show favorite channels'}
            aria-pressed={favoritesOnly}
            className={`ui-tactile h-11 w-11 rounded-full border flex items-center justify-center ${
              favoritesOnly
                ? 'bg-[#E50914] border-[#E50914] text-white shadow-lg shadow-[#E50914]/30'
                : 'bg-white/[0.06] border-white/15 text-slate-200 hover:bg-white/[0.12] hover:border-white/25'
            }`}
          >
            <Heart className={`h-4 w-4 ${favoritesOnly ? 'fill-current' : ''}`} />
          </button>

          <button
            type="button"
            onClick={() => setSearchOpen((v) => !v)}
            aria-label="Toggle channel search"
            aria-pressed={searchOpen}
            className={`ui-tactile h-11 w-11 rounded-full border flex items-center justify-center ${
              searchOpen
                ? 'bg-white/25 text-white border-white/40'
                : 'bg-white/[0.06] border-white/15 text-slate-200 hover:bg-white/[0.12] hover:border-white/25'
            }`}
          >
            <Search className="h-4 w-4" />
          </button>

          <button
            type="button"
            onClick={() => {
              if (liveSection === 'events' || liveSection === 'highlights') {
                setSportsRefreshTick((t) => t + 1);
              } else {
                liveTvAddonService.clearLiveStreamCache();
                iptvParser.clearCache();
                void refreshLiveChannels(true);
              }
            }}
            disabled={liveSection === 'channels' ? liveLoading : sportsLoading}
            aria-label={liveSection === 'channels' ? 'Refresh channels' : 'Refresh events and highlights'}
            className="ui-tactile h-11 w-11 rounded-full bg-white/[0.06] border border-white/15 text-slate-200 hover:bg-white/[0.12] hover:border-white/25 flex items-center justify-center"
          >
            <RefreshCw
              className={`h-4 w-4 ${
                (liveSection === 'channels' ? liveLoading : sportsLoading) ? 'animate-spin' : ''
              }`}
            />
          </button>

          <button
            type="button"
            onClick={() => openLibrarySection('extensions')}
            aria-label="Manage Live TV sources"
            className="ui-tactile h-11 w-11 sm:w-auto sm:px-4 rounded-full bg-white/[0.06] border border-white/15 text-xs font-medium text-slate-200 hover:bg-white/[0.12] hover:border-white/25 inline-flex items-center justify-center gap-1.5 whitespace-nowrap"
          >
            <Settings className="h-4 w-4 text-[#3B82F6]" />
            <span className="hidden sm:inline">Sources</span>
          </button>
        </div>
      </div>

      {/* Mode Switcher + Stream Utilities */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 sm:gap-3">
        <div className="relative inline-flex p-1 rounded-xl bg-[#0E1422] border border-white/12 gap-1 self-start">
          <button
            type="button"
            onClick={() => setLiveSection('events')}
            className={`relative ui-tactile min-h-[40px] px-3.5 sm:px-4 rounded-lg text-xs sm:text-sm font-semibold flex items-center gap-1.5 whitespace-nowrap transition-colors ${
              liveSection === 'events' ? 'text-white' : 'text-slate-300 hover:text-white'
            }`}
          >
            {liveSection === 'events' && (
              <motion.span
                layoutId="livetv-mode-liquid"
                transition={{ type: 'spring', stiffness: 340, damping: 25 }}
                className="absolute inset-0 rounded-lg bg-gradient-to-r from-[#3B82F6] to-cyan-500 shadow-sm shadow-[#3B82F6]/30"
              />
            )}
            <Radio className={`relative z-10 h-4 w-4 ${liveSection === 'events' ? 'text-white' : 'text-slate-400'}`} />
            <span className="relative z-10">Live Events</span>
          </button>
          <button
            type="button"
            onClick={() => setLiveSection('highlights')}
            className={`relative ui-tactile min-h-[40px] px-3.5 sm:px-4 rounded-lg text-xs sm:text-sm font-semibold flex items-center gap-1.5 whitespace-nowrap transition-colors ${
              liveSection === 'highlights' ? 'text-white' : 'text-slate-300 hover:text-white'
            }`}
          >
            {liveSection === 'highlights' && (
              <motion.span
                layoutId="livetv-mode-liquid"
                transition={{ type: 'spring', stiffness: 340, damping: 25 }}
                className="absolute inset-0 rounded-lg bg-gradient-to-r from-fuchsia-600 to-purple-600 shadow-sm shadow-fuchsia-600/30"
              />
            )}
            <Film className={`relative z-10 h-4 w-4 ${liveSection === 'highlights' ? 'text-white' : 'text-slate-400'}`} />
            <span className="relative z-10">Highlights</span>
          </button>
          <button
            type="button"
            onClick={() => setLiveSection('channels')}
            className={`relative ui-tactile min-h-[40px] px-3.5 sm:px-4 rounded-lg text-xs sm:text-sm font-semibold flex items-center gap-1.5 whitespace-nowrap transition-colors ${
              liveSection === 'channels' ? 'text-white' : 'text-slate-300 hover:text-white'
            }`}
          >
            {liveSection === 'channels' && (
              <motion.span
                layoutId="livetv-mode-liquid"
                transition={{ type: 'spring', stiffness: 340, damping: 25 }}
                className="absolute inset-0 rounded-lg bg-gradient-to-r from-[#E50914] to-rose-600 shadow-sm shadow-[#E50914]/30"
              />
            )}
            <Tv className="relative z-10 h-4 w-4" />
            <span className="relative z-10">TV Channels</span>
          </button>
        </div>

        {liveSection === 'channels' && liveBrowseView === 'channels' && (
          <div className="flex items-center gap-1.5 sm:gap-2 overflow-x-auto no-scrollbar">
            <button
              type="button"
              onClick={() => void handleScanPlayable(36)}
              disabled={probing}
              className="min-h-[40px] sm:min-h-[44px] px-3 sm:px-3.5 rounded-xl bg-white/[0.06] hover:bg-white/[0.11] border border-white/15 text-xs font-medium text-slate-100 inline-flex items-center gap-1.5 ui-tactile whitespace-nowrap shrink-0"
            >
              <CheckCircle2 className={`h-3.5 w-3.5 text-emerald-400 ${probing ? 'animate-spin' : ''}`} />
              <span>{probing ? 'Checking...' : 'Check Streams'}</span>
            </button>

            <button
              type="button"
              onClick={() => setVerifiedOnly((v) => !v)}
              className={`min-h-[40px] sm:min-h-[44px] px-3 sm:px-3.5 rounded-xl border text-xs font-medium ui-tactile whitespace-nowrap shrink-0 ${
                verifiedOnly
                  ? 'bg-emerald-500/20 border-emerald-400/45 text-emerald-200'
                  : 'bg-white/[0.06] border-white/15 text-slate-200 hover:bg-white/[0.1]'
              }`}
            >
              {verifiedOnly ? 'Playable Only' : 'All Streams'}
            </button>

            <button
              type="button"
              onClick={() => setHttpsOnly((v) => !v)}
              className={`min-h-[40px] sm:min-h-[44px] px-3 sm:px-3.5 rounded-xl border text-xs font-medium ui-tactile whitespace-nowrap shrink-0 ${
                httpsOnly
                  ? 'bg-[#3B82F6]/20 border-[#3B82F6]/50 text-white'
                  : 'bg-white/[0.06] border-white/15 text-slate-300 hover:text-white'
              }`}
            >
              {httpsOnly ? 'HTTPS Only' : 'All Protocols'}
            </button>
          </div>
        )}
      </div>

      {/* Category Drilldown Bar OR Liquid Category & Provider Grid (TV Channels mode) */}
      {liveSection === 'channels' && liveBrowseView === 'channels' && !channelFilter.trim() && (
        <div className="space-y-2">
          {/* Active Category / Provider Header Bar */}
          <div className="liquid-glass rounded-2xl px-3 py-2.5 flex items-center justify-between gap-3">
            <div className="flex items-center gap-2.5 min-w-0">
              <button
                type="button"
                onClick={() => setLiveBrowseView('categories')}
                className="ui-tactile min-h-[44px] px-3 rounded-xl bg-white/[0.07] hover:bg-white/[0.14] border border-white/15 text-xs font-semibold text-white inline-flex items-center gap-1.5 whitespace-nowrap shrink-0"
              >
                <ArrowLeft className="h-3.5 w-3.5" />
                <span>Categories</span>
              </button>
              <LiveCategoryOrbBadge
                id={activeCategoryMeta.id}
                label={activeCategoryMeta.label}
                logoUrl={resolveTileLogoUrl(activeCategoryMeta.id, activeCategoryMeta.label)}
                size="sm"
              />
              <div className="min-w-0">
                <h2 className="font-display text-sm sm:text-base font-bold text-white truncate">
                  {activeCategoryMeta.label}
                </h2>
                <p className="text-[11px] font-mono-tabular text-slate-400 truncate">
                  {activeCategoryMeta.subtitle} · {groupedChannels.length.toLocaleString()} channels
                </p>
              </div>
            </div>
          </div>

          {/* Quick Horizontal Category Switcher */}
          <div className="flex items-center gap-1.5 sm:gap-2 overflow-x-auto no-scrollbar">
            {categoryTilesWithCounts.map((cat) => {
              const Icon = cat.icon;
              const isSelected = selectedSource === 'all' && selectedGroup === cat.id;
              return (
                <button
                  key={cat.id}
                  type="button"
                  onClick={() => openCategoryTile(cat.id)}
                  className={`relative min-h-[40px] px-3 rounded-xl text-xs font-semibold whitespace-nowrap inline-flex items-center gap-1.5 ui-tactile shrink-0 ${
                    isSelected
                      ? 'text-white'
                      : 'bg-white/[0.05] hover:bg-white/[0.11] border border-white/10 text-slate-300 hover:text-white'
                  }`}
                >
                  {isSelected && (
                    <motion.span
                      layoutId="livetv-cat-liquid"
                      transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                      className="absolute inset-0 rounded-xl bg-[#E50914] shadow-md shadow-[#E50914]/30"
                    />
                  )}
                  <Icon className={`relative z-10 h-3.5 w-3.5 ${isSelected ? 'text-white' : 'text-slate-400'}`} />
                  <span className="relative z-10">{cat.label}</span>
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* Expandable Search Input */}
      <AnimatePresence>
        {searchOpen && (
          <motion.div
            initial={{ opacity: 0, y: -12, scale: 0.97 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: -10, scale: 0.97 }}
            transition={{ type: 'spring', stiffness: 320, damping: 24 }}
            className="relative"
          >
            <Search className="h-4 w-4 text-slate-300 absolute left-4 top-1/2 -translate-y-1/2 pointer-events-none z-10" />
            <input
              type="search"
              autoFocus
              value={channelFilter}
              onChange={(e) => setChannelFilter(e.target.value)}
              placeholder={
                liveSection === 'highlights'
                  ? 'Search football & cricket highlights, replays...'
                  : liveSection === 'events'
                  ? 'Search match, team, series, or broadcast channel...'
                  : 'Search channels, Cricket, Football, News, or Add-on...'
              }
              aria-label="Search live TV"
              className="w-full min-h-[46px] pl-11 pr-11 rounded-2xl bg-[#101523] border border-white/15 text-sm text-white placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-[#3B82F6] transition-colors"
            />
            {channelFilter && (
              <button
                type="button"
                onClick={() => setChannelFilter('')}
                aria-label="Clear search"
                className="min-h-[40px] min-w-[40px] flex items-center justify-center absolute right-1.5 top-1/2 -translate-y-1/2 text-slate-300 hover:text-white"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </motion.div>
        )}
      </AnimatePresence>

      {liveSection === 'events' ? (
        <SportsEventsScreen
          favoritesOnly={favoritesOnly}
          searchQuery={channelFilter}
          refreshTick={sportsRefreshTick}
          onLoadingChange={setSportsLoading}
          initialStatusFilter="all"
        />
      ) : liveSection === 'highlights' ? (
        <SportsEventsScreen
          favoritesOnly={favoritesOnly}
          searchQuery={channelFilter}
          refreshTick={sportsRefreshTick}
          onLoadingChange={setSportsLoading}
          initialStatusFilter="highlights"
        />
      ) : liveBrowseView === 'categories' && !channelFilter.trim() ? (
        <motion.div
          key="livetv-categories-hub"
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
          className="space-y-5 pt-1"
        >
          {/* Categories 3-Col Mobile -> 7-Col Desktop Liquid Glass Grid */}
          <section className="space-y-3.5">
            <div className="flex items-center justify-between px-1">
              <div>
                <h2 className="font-display text-base sm:text-lg font-bold text-white tracking-tight">
                  Categories
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Browse curated channels by genre, sports, and entertainment
                </p>
              </div>
              <span className="text-xs font-mono-tabular px-2.5 py-1 rounded-full bg-white/[0.06] border border-white/10 text-slate-300">
                {categoryTilesWithCounts.length} collections
              </span>
            </div>

            <div className="grid grid-cols-3 sm:grid-cols-4 md:grid-cols-5 lg:grid-cols-6 xl:grid-cols-7 gap-3 sm:gap-4">
              {categoryTilesWithCounts.map((cat) => {
                const isActive =
                  selectedSource === 'all' && selectedGroup === cat.id && !favoritesOnly;
                const glow = getCategoryTileAccent(cat.id);
                return (
                  <button
                    key={cat.id}
                    type="button"
                    onClick={() => openCategoryTile(cat.id)}
                    style={{ '--tile-glow': glow } as React.CSSProperties}
                    className={`liquid-cat-tile rounded-[22px] px-2.5 py-4 sm:px-3.5 sm:py-4.5 flex flex-col items-center justify-center gap-2.5 text-center focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#3B82F6] ${
                      isActive ? 'liquid-cat-tile-active' : ''
                    }`}
                  >
                    <span className="liquid-cat-sheen" aria-hidden="true" />
                    <LiveCategoryOrbBadge
                      id={cat.id}
                      label={cat.label}
                      logoUrl={resolveTileLogoUrl(cat.id, cat.label)}
                    />
                    <div className="relative z-10 w-full space-y-0.5">
                      <span className="block w-full truncate text-xs sm:text-[13px] font-semibold tracking-tight text-white">
                        {cat.label}
                      </span>
                      {liveChannels.length > 0 && (
                        <span className="block text-[10px] font-mono-tabular text-slate-400/90">
                          {cat.count.toLocaleString()} ch
                        </span>
                      )}
                    </div>
                  </button>
                );
              })}
            </div>
          </section>

          {/* CricFy Providers & Channels 3-Col -> 7-Col Liquid Glass Grid */}
          <section className="space-y-3.5">
            <div className="flex items-center justify-between px-1">
              <div>
                <h2 className="font-display text-base sm:text-lg font-bold text-white tracking-tight">
                  Broadcast Networks
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Direct sports and live TV channel groups
                </p>
              </div>
              <span className="text-xs font-mono-tabular px-2.5 py-1 rounded-full bg-white/[0.06] border border-white/10 text-slate-300">
                {availableSources.length > 0
                  ? `${availableSources.length} ${availableSources.length === 1 ? 'live source' : 'live sources'}`
                  : liveLoading
                  ? 'Loading...'
                  : '0 sources'}
              </span>
            </div>

            {liveLoading && availableSources.length === 0 ? (
              <div className="grid grid-cols-3 sm:grid-cols-4 md:grid-cols-5 lg:grid-cols-6 xl:grid-cols-7 gap-3 sm:gap-4">
                {Array.from({ length: 12 }).map((_, idx) => (
                  <div
                    key={idx}
                    className="rounded-[22px] bg-[#0F1524]/85 border border-white/10 px-2.5 py-4 flex flex-col items-center gap-2.5"
                  >
                    <div className="h-14 w-14 sm:h-16 sm:w-16 rounded-full liquid-skeleton" />
                    <div className="h-3 w-16 rounded liquid-skeleton" />
                    <div className="h-2.5 w-10 rounded liquid-skeleton" />
                  </div>
                ))}
              </div>
            ) : availableSources.length > 0 ? (
              <div className="grid grid-cols-3 sm:grid-cols-4 md:grid-cols-5 lg:grid-cols-6 xl:grid-cols-7 gap-3 sm:gap-4">
                {availableSources.map((src) => {
                  const isActive = selectedSource === src.id;
                  const glow = getCategoryTileAccent(src.name);
                  return (
                    <button
                      key={src.id}
                      type="button"
                      onClick={() => openSourceTile(src.id)}
                      style={{ '--tile-glow': glow } as React.CSSProperties}
                      className={`liquid-cat-tile rounded-[22px] px-2.5 py-4 sm:px-3.5 sm:py-4.5 flex flex-col items-center justify-center gap-2.5 text-center focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#3B82F6] ${
                        isActive ? 'liquid-cat-tile-active' : ''
                      }`}
                    >
                      <span className="liquid-cat-sheen" aria-hidden="true" />
                      <LiveCategoryOrbBadge
                        id={src.id}
                        label={src.name}
                        logoUrl={resolveTileLogoUrl(src.id, src.name)}
                      />
                      <div className="relative z-10 w-full space-y-0.5">
                        <span className="block w-full truncate text-xs sm:text-[13px] font-semibold tracking-tight text-white">
                          {src.name}
                        </span>
                        <span className="block text-[10px] font-mono-tabular text-slate-400/90">
                          {src.count.toLocaleString()} ch
                        </span>
                      </div>
                    </button>
                  );
                })}
              </div>
            ) : null}
          </section>

          {errorEntries.length > 0 && (
            <div className="rounded-2xl bg-amber-500/10 border border-amber-400/30 p-3.5 flex items-center justify-between gap-3">
              <div className="flex items-center gap-2.5 min-w-0">
                <AlertCircle className="h-4 w-4 text-amber-400 shrink-0" />
                <p className="text-xs text-amber-200 truncate font-medium">
                  {errorEntries[0]?.[1] || 'Could not load live TV channels.'}
                </p>
              </div>
              <button
                type="button"
                onClick={() => {
                  liveTvAddonService.clearLiveStreamCache();
                  void refreshLiveChannels(true);
                }}
                className="min-h-[38px] px-3 rounded-xl bg-amber-500/20 hover:bg-amber-500/30 text-amber-100 text-xs font-semibold shrink-0"
              >
                Retry
              </button>
            </div>
          )}
        </motion.div>
      ) : (
        <>
          {/* Featured Broadcast Spotlight Banner (only when viewing All Channels without search) */}
          {spotlightEntry &&
            selectedGroup === 'All' &&
            selectedSource === 'all' &&
            !channelFilter &&
            !favoritesOnly &&
            !verifiedOnly && (
              <div
                className="ui-enter relative overflow-hidden rounded-2xl border border-white/12 p-4 sm:p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
                style={{
                  background:
                    'radial-gradient(circle at 85% 20%, rgba(229,9,20,0.22), transparent 55%), radial-gradient(circle at 15% 80%, rgba(59,130,246,0.18), transparent 55%), rgba(13,18,30,0.88)',
                }}
              >
                <div className="flex items-center gap-4 min-w-0">
                  <div className="w-28 sm:w-36 shrink-0">
                    <ChannelPreviewThumbnail
                      channel={spotlightEntry.primary}
                      compact
                      showPlayHover={false}
                    />
                  </div>
                  <div className="min-w-0 space-y-1">
                    <p className="text-[11px] font-semibold uppercase tracking-wider text-rose-400">
                      Featured Broadcast · Live Now
                    </p>
                    <h2 className="font-display text-lg sm:text-xl font-bold text-white truncate">
                      {spotlightEntry.displayName}
                    </h2>
                    <p className="text-xs text-slate-300 truncate">
                      {spotlightEntry.primary.group} · {sanitizeSourceDisplayName(spotlightEntry.primary.playlistName, 'Live Broadcast')}
                      {spotlightEntry.feeds.length > 1
                        ? ` · ${spotlightEntry.feeds.length} Backup Feeds`
                        : ''}
                    </p>
                  </div>
                </div>

                <div className="flex items-center gap-2.5 shrink-0">
                  <button
                    type="button"
                    onClick={() => handlePlayGroup(spotlightEntry)}
                    className="min-h-[44px] px-5 rounded-xl bg-[#E50914] hover:bg-[#f61b26] text-white text-xs sm:text-sm font-semibold inline-flex items-center gap-2 shadow-lg shadow-[#E50914]/30 ui-tactile whitespace-nowrap"
                  >
                    <Play className="h-4 w-4 fill-current" />
                    <span>Watch Live</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => openCategoryTile('Cricket')}
                    className="min-h-[44px] px-4 rounded-xl bg-white/[0.08] hover:bg-white/[0.14] border border-white/15 text-xs font-semibold text-slate-100 whitespace-nowrap ui-tactile"
                  >
                    Cricket
                  </button>
                  <button
                    type="button"
                    onClick={() => openCategoryTile('Football')}
                    className="min-h-[44px] px-4 rounded-xl bg-white/[0.08] hover:bg-white/[0.14] border border-white/15 text-xs font-semibold text-slate-100 whitespace-nowrap ui-tactile"
                  >
                    Football
                  </button>
                </div>
              </div>
            )}

          {errorEntries.length > 0 && liveChannels.length === 0 && (
            <div className="rounded-2xl bg-amber-500/10 border border-amber-400/30 p-3.5 space-y-2">
              <div className="flex items-center justify-between gap-3">
                <div className="flex items-center gap-2.5 min-w-0">
                  <AlertCircle className="h-4 w-4 text-amber-400 shrink-0" />
                  <p className="text-xs text-amber-200 truncate font-medium">
                    {errorEntries[0]?.[1] || 'Could not load add-on.'}
                  </p>
                </div>
                {errorEntries.length > 1 && (
                  <button
                    type="button"
                    onClick={() => setShowAllErrors((v) => !v)}
                    className="text-[11px] font-semibold text-amber-300 hover:text-amber-100 bg-amber-500/20 px-2.5 py-1 rounded-lg shrink-0 transition-colors"
                  >
                    {showAllErrors ? 'Hide details' : `+${errorEntries.length - 1} more`}
                  </button>
                )}
              </div>
              {showAllErrors && errorEntries.length > 1 && (
                <div className="pt-2 border-t border-amber-400/20 space-y-1">
                  {errorEntries.slice(1).map(([source, err]) => (
                    <p key={source} className="text-[11px] text-amber-300/90 pl-6 truncate">
                      <span className="font-semibold text-amber-200">{source}:</span> {err}
                    </p>
                  ))}
                </div>
              )}
            </div>
          )}

          {/* Channel Grid (2 cols mobile -> 5 cols desktop) */}
          {liveLoading && liveChannels.length === 0 ? (
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3.5 sm:gap-4">
              {Array.from({ length: 10 }).map((_, idx) => (
                <div key={idx} className="rounded-2xl bg-[#0F1524]/85 border border-white/10 p-2.5 sm:p-3 space-y-2.5">
                  <div className="aspect-video rounded-xl bg-white/[0.06] liquid-skeleton" />
                  <div className="space-y-1.5 px-0.5">
                    <div className="h-3.5 w-3/4 rounded-md bg-white/[0.06] liquid-skeleton" />
                    <div className="h-3 w-1/2 rounded-md bg-white/[0.05] liquid-skeleton" />
                  </div>
                </div>
              ))}
            </div>
          ) : pagedGroups.length > 0 ? (
            <>
              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3.5 sm:gap-4 pt-1 ui-enter">
                {pagedGroups.map((entry) => {
                  const channel = entry.primary;
                  const isFav = entry.feeds.some((f) => favoriteChannelIds.includes(f.id));
                  const health = channelHealthMap[channel.id];
                  const isChecking = checkingIds.has(channel.id);

                  return (
                    <div
                      key={entry.key}
                      onClick={() => handlePlayGroup(entry)}
                      onPointerEnter={() => liveTvAddonService.prefetchLiveChannelStreams(channel)}
                      onTouchStart={() => liveTvAddonService.prefetchLiveChannelStreams(channel)}
                      role="button"
                      tabIndex={0}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' || e.key === ' ') {
                          e.preventDefault();
                          handlePlayGroup(entry);
                        }
                      }}
                      className="group perf-card live-glass-card relative rounded-2xl bg-[#0F1524]/85 border border-white/10 hover:bg-[#161F34] hover:border-white/30 p-2.5 sm:p-3 cursor-pointer flex flex-col focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#3B82F6]"
                    >
                      {/* Favorite toggle */}
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          toggleFavoriteChannel(channel.id);
                        }}
                        aria-label={
                          isFav ? `Unfavorite ${entry.displayName}` : `Favorite ${entry.displayName}`
                        }
                        className={`absolute top-4 right-4 z-10 h-10 w-10 rounded-full flex items-center justify-center ui-tactile ${
                          isFav
                            ? 'bg-[#E50914] text-white opacity-100 shadow-md'
                            : 'bg-black/75 border border-white/20 text-slate-200 opacity-0 group-hover:opacity-100 focus:opacity-100 hover:bg-white/20'
                        }`}
                      >
                        <Heart className={`h-4 w-4 ${isFav ? 'fill-current' : ''}`} />
                      </button>

                      {/* 16:9 High-Quality Thumbnail Preview Stage */}
                      <ChannelPreviewThumbnail channel={channel} />

                      {/* Channel Details & Explicit Channel Health Status */}
                      <div className="pt-2.5 pb-0.5 px-0.5 flex-1 flex flex-col justify-between gap-2 text-left">
                        <div className="space-y-0.5 min-w-0">
                          <h3 className="font-display text-xs sm:text-sm font-semibold text-white truncate">
                            {entry.displayName}
                          </h3>
                          <p className="text-[11px] text-slate-400 truncate">
                            {channel.group} · {sanitizeSourceDisplayName(channel.playlistName, 'Live Broadcast')}
                          </p>
                        </div>

                        <div className="pt-1.5 border-t border-white/[0.07] flex items-center justify-between gap-2 text-[11px]">
                          {isChecking ? (
                            <span className="inline-flex items-center gap-1.5 font-medium text-sky-300">
                              <RefreshCw className="h-3.5 w-3.5 animate-spin shrink-0" />
                              <span>Checking</span>
                            </span>
                          ) : health === true ? (
                            <span className="inline-flex items-center gap-1.5 font-medium text-emerald-400">
                              <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
                              <span>Playable</span>
                            </span>
                          ) : health === false ? (
                            <span className="inline-flex items-center gap-1.5 font-medium text-rose-400">
                              <WifiOff className="h-3.5 w-3.5 shrink-0" />
                              <span>Offline</span>
                            </span>
                          ) : (
                            <span className="inline-flex items-center gap-1.5 font-medium text-slate-400">
                              <Activity className="h-3.5 w-3.5 shrink-0" />
                              <span>Ready</span>
                            </span>
                          )}

                          {entry.feeds.length > 1 && (
                            <span className="font-mono-tabular text-slate-400 shrink-0">
                              {entry.feeds.length} feeds
                            </span>
                          )}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>

              {/* Pagination Load More */}
              {pagedGroups.length < groupedChannels.length && (
                <div className="pt-3 flex justify-center">
                  <button
                    type="button"
                    onClick={() => setVisibleCount((c) => c + PAGE_SIZE)}
                    className="min-h-[44px] px-6 py-2.5 rounded-xl liquid-glass hover:border-white/30 text-sm font-medium text-white ui-tactile"
                  >
                    Load More ({groupedChannels.length - pagedGroups.length})
                  </button>
                </div>
              )}
            </>
          ) : (
            <div className="rounded-2xl liquid-glass p-10 text-center space-y-4">
              <Tv className="h-9 w-9 text-slate-500 mx-auto" />
              <div className="space-y-1">
                <p className="text-sm font-medium text-slate-200">
                  {favoritesOnly
                    ? 'No favorite channels yet.'
                    : verifiedOnly
                    ? 'No verified channels in this filter.'
                    : `No channels found in ${selectedGroup}.`}
                </p>
                <p className="text-xs text-slate-400">
                  Install or enable a Live TV IPTV add-on or switch categories above.
                </p>
              </div>
              <div className="flex flex-wrap items-center justify-center gap-2.5">
                {verifiedOnly && baseMatchingChannels.length > 0 && (
                  <>
                    <button
                      type="button"
                      onClick={() => void handleScanPlayable(48)}
                      disabled={probing}
                      className="min-h-[44px] px-4 py-2 rounded-xl bg-[#E50914] hover:bg-[#f41824] text-white text-xs font-semibold transition-colors"
                    >
                      {probing ? 'Scanning...' : 'Scan Channels'}
                    </button>
                    <button
                      type="button"
                      onClick={() => setVerifiedOnly(false)}
                      className="min-h-[44px] px-4 py-2 rounded-xl bg-white/5 hover:bg-white/10 border border-white/10 text-slate-200 text-xs font-medium transition-colors"
                    >
                      Show All Streams
                    </button>
                  </>
                )}
                <button
                  type="button"
                  onClick={() => {
                    setFavoritesOnly(false);
                    setSelectedGroup('All');
                    setSelectedSource('all');
                    setLiveBrowseView('categories');
                  }}
                  className="min-h-[44px] px-4 py-2 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] border border-white/15 text-slate-100 text-xs font-semibold transition-colors"
                >
                  Back to Categories
                </button>
                {(selectedGroup !== 'All' || selectedSource !== 'all') && (
                  <button
                    type="button"
                    onClick={() => {
                      setFavoritesOnly(false);
                      setSelectedGroup('All');
                      setSelectedSource('all');
                    }}
                    className="min-h-[44px] px-4 py-2 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] border border-white/15 text-slate-100 text-xs font-semibold transition-colors"
                  >
                    View All Channels
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => openLibrarySection('extensions')}
                  className="min-h-[44px] px-4 py-2 rounded-xl bg-[#3B82F6] hover:bg-blue-500 text-white text-xs font-semibold transition-colors"
                >
                  Manage Sources
                </button>
              </div>
            </div>
          )}
          {/* Quiet, dismissible add-on availability summary placed below the channel grid so channels always appear above the fold */}
          {errorEntries.length > 0 && liveChannels.length > 0 && !errorsDismissed && (
            <div className="rounded-xl bg-white/[0.03] border border-white/10 px-3.5 py-2.5 space-y-2">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2 min-w-0">
                  <AlertCircle className="h-3.5 w-3.5 text-amber-400 shrink-0" />
                  <p className="text-xs text-slate-300 truncate">
                    <span className="sm:hidden">{errorEntries.length} add-ons unavailable</span>
                    <span className="hidden sm:inline">
                      {errorEntries.length}{' '}
                      {errorEntries.length === 1 ? 'add-on source is' : 'add-on sources are'} currently unavailable upstream.
                    </span>
                  </p>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => setShowAllErrors((v) => !v)}
                    className="text-[11px] font-medium text-slate-300 hover:text-white underline-offset-2 hover:underline"
                  >
                    {showAllErrors ? 'Hide' : 'Details'}
                  </button>
                  <button
                    type="button"
                    onClick={() => openLibrarySection('extensions')}
                    className="text-[11px] font-medium text-[#3B82F6] hover:text-blue-300"
                  >
                    Manage
                  </button>
                  <button
                    type="button"
                    onClick={() => setErrorsDismissed(true)}
                    aria-label="Dismiss add-on availability notice"
                    className="p-1 text-slate-400 hover:text-white"
                  >
                    <X className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
              {showAllErrors && (
                <div className="pt-2 border-t border-white/[0.07] space-y-1">
                  {errorEntries.map(([source, err]) => (
                    <p key={source} className="text-[11px] text-slate-400 truncate">
                      <span className="font-medium text-slate-200">{source}:</span> {err}
                    </p>
                  ))}
                </div>
              )}
            </div>
          )}
        </>
      )}
    </div>
  );
});
