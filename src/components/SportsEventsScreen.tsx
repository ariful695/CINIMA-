import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  ClipboardList,
  Flame,
  Globe,
  Heart,
  KeyRound,
  Play,
  Radio,
  RefreshCw,
  Sparkles,
  Trophy,
  Tv,
  Users,
} from 'lucide-react';
import { AnimatePresence, motion } from 'motion/react';
import { cricbuzzService } from '../services/cricbuzzService';
import { useAppState } from '../state/AppContext';
import { resolveApiUrl } from '../utils/apiBase';
import {
  SportCategory,
  SportsBroadcastChannel,
  SportsEvent,
  SportsEventStatus,
  SportsTeam,
} from '../types/media';
import { StreamSelectorModal } from './StreamSelectorModal';
import { sanitizeSourceDisplayName } from '../utils/streamFilters';

const MATCH_TYPE_TABS: Array<{
  id: SportCategory;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}> = [
  { id: 'all', label: 'All Matches', icon: Sparkles },
  { id: 'Cricket', label: 'Cricket', icon: Trophy },
  { id: 'Football', label: 'Football', icon: Flame },
  { id: 'Combat', label: 'WWE & UFC', icon: Flame },
  { id: 'Motorsport', label: 'F1 & MotoGP', icon: Radio },
  { id: 'Basketball', label: 'Basketball', icon: Trophy },
  { id: 'CricFy', label: 'Live Streams', icon: Radio },
  { id: 'International', label: 'International', icon: Globe },
  { id: 'League', label: 'Leagues', icon: Sparkles },
  { id: 'Women', label: 'Women', icon: Users },
  { id: 'Domestic', label: 'Domestic', icon: ClipboardList },
];

function formatStartDateTime(ms: number): { timeText: string; dateText: string; dateTimeText: string } {
  const d = new Date(ms);
  const timeText = d
    .toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: true })
    .toLowerCase();
  const dd = String(d.getDate()).padStart(2, '0');
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const yyyy = d.getFullYear();
  const shortMonth = d.toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
  return {
    timeText,
    dateText: `${dd}/${mm}/${yyyy}`,
    dateTimeText: `${shortMonth} · ${timeText}`,
  };
}

function formatElapsed(startMs: number, nowMs: number): string | null {
  if (!Number.isFinite(startMs) || startMs <= 0) return null;
  const diff = Math.max(0, Math.floor((nowMs - startMs) / 1000));
  const pad = (n: number) => String(n).padStart(2, '0');
  if (diff >= 86400) {
    const days = Math.floor(diff / 86400);
    const hrs = Math.floor((diff % 86400) / 3600);
    const mins = Math.floor((diff % 3600) / 60);
    return `${days}d ${hrs}h ${pad(mins)}m`;
  }
  const h = Math.floor(diff / 3600);
  const m = Math.floor((diff % 3600) / 60);
  const s = diff % 60;
  return `${h}:${pad(m)}:${pad(s)}`;
}

function formatRemaining(endMs: number | undefined, nowMs: number): string | null {
  if (!endMs || !Number.isFinite(endMs)) return null;
  const diffSec = Math.floor((endMs - nowMs) / 1000);
  if (diffSec <= 0) return null;
  const pad = (n: number) => String(n).padStart(2, '0');
  const days = Math.floor(diffSec / 86400);
  const hrs = Math.floor((diffSec % 86400) / 3600);
  const mins = Math.floor((diffSec % 3600) / 60);
  const secs = diffSec % 60;
  if (days > 0) return `${days}d ${hrs}h left`;
  if (hrs > 0) return `${hrs}h ${pad(mins)}m left`;
  return `${mins}:${pad(secs)} left`;
}

function formatStartsIn(startMs: number, nowMs: number): string {
  if (!Number.isFinite(startMs) || startMs <= 0) return 'Scheduled';
  const diffSec = Math.floor((startMs - nowMs) / 1000);
  if (diffSec <= 0) return 'Starting soon';
  const pad = (n: number) => String(n).padStart(2, '0');
  const days = Math.floor(diffSec / 86400);
  const hrs = Math.floor((diffSec % 86400) / 3600);
  const mins = Math.floor((diffSec % 3600) / 60);
  const secs = diffSec % 60;
  if (days > 0) return `In ${days}d ${hrs}h`;
  if (hrs > 0) return `In ${hrs}h ${pad(mins)}m`;
  return `In ${mins}m ${pad(secs)}s`;
}

function cleanEventLogoUrl(raw?: string): string | undefined {
  const trimmed = (raw || '').trim();
  if (!trimmed) return undefined;
  const lower = trimmed.toLowerCase();
  if (
    lower === 'null' ||
    lower === 'undefined' ||
    lower === 'none' ||
    lower === 'n/a' ||
    lower === 'false' ||
    lower === '-' ||
    lower.includes('iconexperience.com') ||
    lower.includes('/unknown.png')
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
    return resolveApiUrl(`/api/proxy?url=${encodeURIComponent(trimmed)}`);
  }
  return trimmed;
}

const EventLogo: React.FC<{
  name: string;
  shortName: string;
  url?: string;
  accentColor?: string;
}> = ({ name, shortName, url, accentColor }) => {
  const [failed, setFailed] = useState(false);
  const safeUrl = cleanEventLogoUrl(url);
  const isFlagAsset = Boolean(safeUrl && /flagcdn\.com/i.test(safeUrl));

  useEffect(() => {
    setFailed(false);
  }, [safeUrl]);

  if (safeUrl && !failed) {
    return (
      <div className="h-11 w-11 sm:h-12 sm:w-12 rounded-full border border-white/25 bg-slate-950/90 overflow-hidden flex items-center justify-center shrink-0 shadow-lg">
        <img
          src={safeUrl}
          alt={name}
          loading="lazy"
          decoding="async"
          referrerPolicy="no-referrer"
          onError={() => setFailed(true)}
          className={
            isFlagAsset
              ? 'h-full w-full object-cover'
              : 'h-full w-full object-contain p-1'
          }
        />
      </div>
    );
  }
  return (
    <div
      className="h-11 w-11 sm:h-12 sm:w-12 rounded-full border border-white/30 flex items-center justify-center shrink-0 shadow-lg"
      style={{ backgroundColor: accentColor || '#1E293B' }}
    >
      <span className="font-display text-[11px] font-extrabold tracking-tight text-white uppercase px-1 text-center leading-none">
        {(shortName || name || 'TEAM').slice(0, 3)}
      </span>
    </div>
  );
};

interface SportsEventsScreenProps {
  favoritesOnly?: boolean;
  searchQuery?: string;
  refreshTick?: number;
  onLoadingChange?: (loading: boolean) => void;
  initialStatusFilter?: 'all' | SportsEventStatus;
}

export const SportsEventsScreen: React.FC<SportsEventsScreenProps> = React.memo(({
  favoritesOnly = false,
  searchQuery = '',
  refreshTick = 0,
  onLoadingChange,
  initialStatusFilter,
}) => {
  const { liveChannels, liveLoading, startPlayback, favoriteChannelIds, toggleFavoriteChannel } =
    useAppState();

  const [events, setEvents] = useState<SportsEvent[]>([]);
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [apiConfigured, setApiConfigured] = useState(true);
  const [usingFallback, setUsingFallback] = useState(false);
  const [authError, setAuthError] = useState(false);
  const [showKeySetup, setShowKeySetup] = useState(false);
  const [rapidApiInput, setRapidApiInput] = useState('');
  const [hasKeyOverride, setHasKeyOverride] = useState(() => cricbuzzService.hasApiKeyOverride());

  const [selectedCategory, setSelectedCategory] = useState<SportCategory>('all');
  const [statusFilter, setStatusFilter] = useState<'all' | SportsEventStatus>(
    () => initialStatusFilter || 'all'
  );
  const [selectedEventForModal, setSelectedEventForModal] = useState<SportsEvent | null>(null);
  const [nowMs, setNowMs] = useState(() => Date.now());

  useEffect(() => {
    if (initialStatusFilter) {
      setStatusFilter(initialStatusFilter);
    }
  }, [initialStatusFilter]);

  const loadEvents = useCallback(
    async (force = false, silent = false) => {
      if (!silent) {
        setLoading(true);
        onLoadingChange?.(true);
      }
      const res = await cricbuzzService.fetchSportsEvents(liveChannels, force);
      setEvents(res.events);
      setErrorMsg(res.error || null);
      setApiConfigured(res.apiConfigured);
      setUsingFallback(res.usingFallback);
      setAuthError(Boolean(res.authError));
      setHasKeyOverride(cricbuzzService.hasApiKeyOverride());
      if (!silent) {
        setLoading(false);
        onLoadingChange?.(false);
      }
    },
    [liveChannels, onLoadingChange]
  );

  const handleSaveApiKey = (e: React.FormEvent) => {
    e.preventDefault();
    const clean = rapidApiInput.trim();
    if (!clean) return;
    cricbuzzService.saveApiKeyOverride(clean);
    setRapidApiInput('');
    setShowKeySetup(false);
    setHasKeyOverride(true);
    void loadEvents(true, false);
  };

  const handleResetApiKey = () => {
    cricbuzzService.clearApiKeyOverride();
    setRapidApiInput('');
    setHasKeyOverride(false);
    void loadEvents(true, false);
  };

  useEffect(() => {
    void loadEvents(refreshTick > 0, false);
  }, [loadEvents, refreshTick]);

  // Silent 2-minute polling to refresh live match statuses & scores without exhausting RapidAPI quota
  useEffect(() => {
    const pollId = window.setInterval(() => {
      void loadEvents(false, true);
    }, 120_000);
    return () => window.clearInterval(pollId);
  }, [loadEvents]);

  // Lightweight 1s ticker when active (live) or upcoming matches exist
  const hasLiveMatches = useMemo(() => events.some((e) => e.status === 'live'), [events]);
  const hasTickingMatches = useMemo(
    () => events.some((e) => e.status === 'live' || e.status === 'upcoming'),
    [events]
  );
  useEffect(() => {
    if (!hasTickingMatches) return;
    setNowMs(Date.now());
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, [hasTickingMatches]);

  // Ongoing Cricbuzz matches (with live scores) for the top auto-scrolling ticker bar
  const tickerEvents = useMemo(() => {
    const ongoing = events.filter((ev) => ev.status === 'live');
    if (ongoing.length > 0) return ongoing;
    return events.filter((ev) => ev.team1.score || ev.team2.score).slice(0, 6);
  }, [events]);

  const tickerDurationSec = useMemo(
    () => Math.max(22, tickerEvents.length * 9),
    [tickerEvents.length]
  );

  const categoryFilteredEvents = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return events.filter((ev) => {
      if (selectedCategory !== 'all') {
        const eventText = `${ev.leagueName} ${ev.matchDesc} ${ev.team1.name} ${ev.team2.name}`;
        const isCricketEvent =
          /\b(cricket|t20|t20i|odi|test match|ipl|bbl|wbbl|psl|cpl|ilt20|sa20|bpl|lpl|mlc|hundred|ashes|ranji|asia cup|icc|willow|cric)\b/i.test(
            eventText
          );
        const isFootballEvent =
          ev.matchType === 'Football' ||
          (!isCricketEvent &&
            /\b(football|soccer|futebol|laliga|la liga|ligue 1|serie a|serie b|bundesliga|premier league|epl|efl|championship|fa cup|carabao|champions league|europa|conference league|eredivisie|primeira liga|super lig|mls|saudi pro|liga mx|scottish|celtic|rangers|hibernian|inter|milan|napoli|roma|lazio|atalanta|monza|como|juventus|bayern|dortmund|leverkusen|leipzig|augsburg|psg|lyon|marseille|arsenal|chelsea|liverpool|man city|man utd|manchester|tottenham|newcastle|aston villa|everton|brighton|west ham|fulham|bournemouth|brentford|wolves|amedspor|barcelona|real madrid|atletico|fc|sc|cf|afc)\b/i.test(
              eventText
            ));

        if (selectedCategory === 'CricFy') {
          if (
            !ev.id.startsWith('cricfy-match-') &&
            !ev.id.startsWith('playfy-event-') &&
            ev.status !== 'live' &&
            !ev.channels.some(
              (c) =>
                Boolean(c.stremioMeta) ||
                /fancode|sonyliv|prime live|tapmad|crichd|sky sports|ayna|sony bd|waves ott|pluto tv|samsung tv|sliv|sliick|playfy/i.test(
                  c.playlistName || ''
                )
            )
          ) {
            return false;
          }
        } else if (selectedCategory === 'Cricket') {
          if (
            isFootballEvent ||
            ev.matchType === 'Combat' ||
            ev.matchType === 'Motorsport' ||
            ev.matchType === 'Basketball' ||
            (ev.matchType === 'Sports' && !isCricketEvent)
          ) {
            return false;
          }
        } else if (selectedCategory === 'Football') {
          if (!isFootballEvent) {
            return false;
          }
        } else if (ev.matchType !== selectedCategory) {
          return false;
        }
      }
      if (favoritesOnly && !favoriteChannelIds.includes(ev.id)) return false;
      if (q) {
        const haystack =
          `${ev.leagueName} ${ev.matchDesc} ${ev.matchType} ${ev.team1.name} ${ev.team2.name} ${ev.channels
            .map((c) => c.name)
            .join(' ')}`.toLowerCase();
        if (!haystack.includes(q)) return false;
      }
      return true;
    });
  }, [events, selectedCategory, favoritesOnly, favoriteChannelIds, searchQuery]);

  const counts = useMemo(() => {
    let live = 0;
    let upcoming = 0;
    let recent = 0;
    for (const ev of categoryFilteredEvents) {
      if (ev.status === 'live') live += 1;
      else if (ev.status === 'upcoming') upcoming += 1;
      else recent += 1;
    }
    return {
      all: categoryFilteredEvents.length,
      live,
      upcoming,
      recent,
    };
  }, [categoryFilteredEvents]);

  const displayedEvents = useMemo(() => {
    if (statusFilter === 'all') return categoryFilteredEvents;
    return categoryFilteredEvents.filter((ev) => ev.status === statusFilter);
  }, [categoryFilteredEvents, statusFilter]);

  const handleSelectChannel = useCallback(
    (channel: SportsBroadcastChannel, eventOverride?: SportsEvent) => {
      const ev = eventOverride || selectedEventForModal;
      if (!ev) return;
      setSelectedEventForModal(null);

      const findFullChannel = (c: SportsBroadcastChannel) =>
        liveChannels.find((lc) => lc.id === c.id || lc.streamUrl === c.streamUrl);

      const selectedMatched = findFullChannel(channel);
      const fallbackFeeds = ev.channels
        .filter((c) => c.id !== channel.id && Boolean(c.streamUrl))
        .sort((a, b) => Number(Boolean(b.isVerifiedPlayable)) - Number(Boolean(a.isVerifiedPlayable)))
        .map((c) => {
          const full = findFullChannel(c);
          return {
            id: `${ev.id}-${c.id}`,
            name: c.name,
            group: 'Sports',
            logo: c.logo,
            streamUrl: c.streamUrl,
            playlistId: full?.playlistId || 'sports-events',
            playlistName: sanitizeSourceDisplayName(c.playlistName || full?.playlistName, ev.leagueName),
            isLive: true,
            country: c.country,
            headers: c.headers || full?.headers,
            needsRemux: c.needsRemux ?? full?.needsRemux,
            streamFormat: c.streamFormat || full?.streamFormat,
            drm: c.drm || full?.drm,
            stremioMeta: c.stremioMeta || full?.stremioMeta,
          };
        });

      const isSingleEntity =
        ev.team1.name.trim().toLowerCase() === ev.team2.name.trim().toLowerCase();
      startPlayback({
        mediaId:
          ev.matchId ||
          Math.abs(ev.id.split('').reduce((acc, ch) => acc + ch.charCodeAt(0), 0)),
        mediaType: 'live',
        title: isSingleEntity
          ? ev.team1.name
          : `${ev.team1.shortName} vs ${ev.team2.shortName}`,
        subtitle: `${ev.leagueName}${ev.matchDesc ? ` · ${ev.matchDesc}` : ''}`,
        liveEvent: ev,
        liveEventsFeed: events,
        liveChannel: {
          id: `${ev.id}-${channel.id}`,
          name: channel.name,
          group: 'Sports',
          logo: channel.logo,
          streamUrl: channel.streamUrl,
          playlistId: selectedMatched?.playlistId || 'sports-events',
          playlistName: sanitizeSourceDisplayName(channel.playlistName || selectedMatched?.playlistName, ev.leagueName),
          isLive: true,
          country: channel.country,
          headers: channel.headers || selectedMatched?.headers,
          needsRemux: channel.needsRemux ?? selectedMatched?.needsRemux,
          streamFormat: channel.streamFormat || selectedMatched?.streamFormat,
          drm: channel.drm || selectedMatched?.drm,
          stremioMeta: channel.stremioMeta || selectedMatched?.stremioMeta,
        },
        fallbackFeeds,
      });
    },
    [selectedEventForModal, liveChannels, events, startPlayback]
  );

  return (
    <div className="space-y-4">
      {/* Slim Auto-Scrolling Real-Time Cricbuzz Score Ticker */}
      {tickerEvents.length > 0 && (
        <div
          className="sports-ticker-container h-[38px] rounded-xl liquid-glass flex items-center overflow-hidden"
          aria-label="Live cricket score updates"
        >
          <div className="h-full px-3 bg-white/[0.04] border-r border-white/[0.08] flex items-center gap-1.5 shrink-0">
            <Radio
              className={`h-3.5 w-3.5 ${
                hasLiveMatches ? 'text-[#E50914]' : 'text-[#3B82F6]'
              }`}
            />
            <span className="font-display text-[11px] font-bold uppercase tracking-wider text-slate-200 whitespace-nowrap">
              {hasLiveMatches ? 'Live Scores' : 'Scores'}
            </span>
          </div>

          <div
            className="flex-1 overflow-hidden"
            style={{
              maskImage:
                'linear-gradient(to right, transparent 0%, black 3%, black 97%, transparent 100%)',
              WebkitMaskImage:
                'linear-gradient(to right, transparent 0%, black 3%, black 97%, transparent 100%)',
            }}
          >
            <div
              className="sports-ticker-track"
              style={{ '--ticker-duration': `${tickerDurationSec}s` } as React.CSSProperties}
            >
              {[0, 1].map((dupIdx) => (
                <div key={dupIdx} className="flex items-center shrink-0">
                  {tickerEvents.map((ev) => {
                    const isLiveEv = ev.status === 'live';
                    const isSingleEntity =
                      ev.team1.name.trim().toLowerCase() === ev.team2.name.trim().toLowerCase();
                    return (
                      <button
                        key={`${dupIdx}-${ev.id}`}
                        type="button"
                        onClick={() => setSelectedEventForModal(ev)}
                        className="inline-flex items-center gap-2 px-4 py-1 text-xs hover:text-white transition-colors whitespace-nowrap shrink-0 cursor-pointer"
                      >
                        <span
                          className={`h-1.5 w-1.5 rounded-full shrink-0 ${
                            isLiveEv ? 'bg-[#E50914]' : 'bg-emerald-400'
                          }`}
                        />
                        {isSingleEntity ? (
                          <span className="font-semibold text-white">{ev.team1.name}</span>
                        ) : (
                          <>
                            <span className="font-semibold text-white">
                              {ev.team1.shortName}
                              {ev.team1.score ? (
                                <span className="font-mono text-sky-300 ml-1">{ev.team1.score}</span>
                              ) : null}
                            </span>
                            <span className="text-slate-500 font-semibold">vs</span>
                            <span className="font-semibold text-white">
                              {ev.team2.shortName}
                              {ev.team2.score ? (
                                <span className="font-mono text-sky-300 ml-1">{ev.team2.score}</span>
                              ) : null}
                            </span>
                          </>
                        )}
                        {ev.statusSummary && (
                          <span className="text-slate-400">· {ev.statusSummary}</span>
                        )}
                        <span className="text-white/15 pl-2">|</span>
                      </button>
                    );
                  })}
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Real Cricbuzz MatchType Filter Bar */}
      <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
        {MATCH_TYPE_TABS.map((tab) => {
          const Icon = tab.icon;
          const active = selectedCategory === tab.id;
          return (
            <button
              key={tab.id}
              type="button"
              onClick={() => setSelectedCategory(tab.id)}
              className={`relative min-h-[44px] px-4 rounded-xl border flex items-center gap-2 shrink-0 text-xs sm:text-sm font-medium ui-tactile transition-colors ${
                active
                  ? 'border-white/30 text-white font-semibold'
                  : 'bg-white/[0.05] border-white/[0.1] text-slate-300 hover:text-white hover:bg-white/[0.09]'
              }`}
            >
              {active && (
                <motion.span
                  layoutId="sports-matchtype-liquid"
                  transition={{ type: 'spring', stiffness: 350, damping: 26 }}
                  className="absolute inset-0 rounded-xl bg-white/[0.16] shadow-sm"
                />
              )}
              <Icon className={`relative z-10 h-4 w-4 ${active ? 'text-[#3B82F6]' : 'text-slate-400'}`} />
              <span className="relative z-10">{tab.label}</span>
            </button>
          );
        })}
      </div>

      {/* Status Filter Bar (All / Live / Upcoming / Recent) */}
      <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
        <button
          type="button"
          onClick={() => setStatusFilter('all')}
          className={`relative min-h-[44px] px-3.5 rounded-xl border text-xs sm:text-sm font-semibold flex items-center gap-1.5 shrink-0 ui-tactile transition-colors ${
            statusFilter === 'all'
              ? 'border-white/35 text-white'
              : 'bg-white/[0.04] border-white/10 text-slate-300 hover:text-white'
          }`}
        >
          {statusFilter === 'all' && (
            <motion.span
              layoutId="sports-status-liquid"
              transition={{ type: 'spring', stiffness: 350, damping: 26 }}
              className="absolute inset-0 rounded-xl bg-white/[0.14]"
            />
          )}
          <CheckCircle2 className="relative z-10 h-4 w-4" />
          <span className="relative z-10">All ({counts.all})</span>
        </button>

        <button
          type="button"
          onClick={() => setStatusFilter('live')}
          className={`relative min-h-[44px] px-3.5 rounded-xl border text-xs sm:text-sm font-semibold flex items-center gap-1.5 shrink-0 ui-tactile transition-colors ${
            statusFilter === 'live'
              ? 'border-[#E50914]/60 text-rose-200'
              : 'bg-white/[0.04] border-white/10 text-slate-300 hover:text-white'
          }`}
        >
          {statusFilter === 'live' && (
            <motion.span
              layoutId="sports-status-liquid"
              transition={{ type: 'spring', stiffness: 350, damping: 26 }}
              className="absolute inset-0 rounded-xl bg-[#E50914]/25 shadow-sm shadow-[#E50914]/20"
            />
          )}
          <Radio className="relative z-10 h-4 w-4 text-[#E50914]" />
          <span className="relative z-10">Live ({counts.live})</span>
        </button>

        <button
          type="button"
          onClick={() => setStatusFilter('upcoming')}
          className={`relative min-h-[44px] px-3.5 rounded-xl border text-xs sm:text-sm font-semibold flex items-center gap-1.5 shrink-0 ui-tactile transition-colors ${
            statusFilter === 'upcoming'
              ? 'border-[#3B82F6]/60 text-sky-200'
              : 'bg-white/[0.04] border-white/10 text-slate-300 hover:text-white'
          }`}
        >
          {statusFilter === 'upcoming' && (
            <motion.span
              layoutId="sports-status-liquid"
              transition={{ type: 'spring', stiffness: 350, damping: 26 }}
              className="absolute inset-0 rounded-xl bg-[#3B82F6]/25 shadow-sm shadow-[#3B82F6]/20"
            />
          )}
          <CalendarClock className="relative z-10 h-4 w-4 text-[#3B82F6]" />
          <span className="relative z-10">Upcoming ({counts.upcoming})</span>
        </button>

        <button
          type="button"
          onClick={() => setStatusFilter('recent')}
          className={`relative min-h-[44px] px-3.5 rounded-xl border text-xs sm:text-sm font-semibold flex items-center gap-1.5 shrink-0 ui-tactile transition-colors ${
            statusFilter === 'recent'
              ? 'border-emerald-400/50 text-emerald-200'
              : 'bg-white/[0.04] border-white/10 text-slate-300 hover:text-white'
          }`}
        >
          {statusFilter === 'recent' && (
            <motion.span
              layoutId="sports-status-liquid"
              transition={{ type: 'spring', stiffness: 350, damping: 26 }}
              className="absolute inset-0 rounded-xl bg-emerald-500/20 shadow-sm shadow-emerald-500/20"
            />
          )}
          <ClipboardList className="relative z-10 h-4 w-4 text-emerald-400" />
          <span className="relative z-10">Recent ({counts.recent})</span>
        </button>
      </div>

      {/* Cricbuzz API Setup / Cached & Public Schedule Banner */}
      {(errorMsg || !apiConfigured || usingFallback) && (
        <div className="rounded-2xl bg-amber-500/10 border border-amber-400/30 px-4 py-3.5 space-y-3">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start gap-2.5 min-w-0">
              <AlertTriangle className="h-4 w-4 text-amber-300 shrink-0 mt-0.5" />
              <div className="space-y-0.5 text-xs">
                <p className="font-semibold text-amber-100">
                  {!apiConfigured || authError
                    ? 'Cricbuzz RapidAPI Key Setup'
                    : 'Showing Cached / Public Cricket Schedule'}
                </p>
                <p className="text-amber-200/90 leading-relaxed">
                  {errorMsg ||
                    'Live RapidAPI scores are currently offline. Verified sports channels remain playable on every fixture card.'}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-2 flex-wrap shrink-0">
              <button
                type="button"
                onClick={() => setShowKeySetup((v) => !v)}
                className="min-h-[44px] px-3.5 rounded-xl bg-amber-400/20 hover:bg-amber-400/30 border border-amber-300/35 text-xs font-semibold text-amber-100 inline-flex items-center gap-1.5 transition-colors"
              >
                <KeyRound className="h-3.5 w-3.5" />
                <span>{showKeySetup ? 'Close Key Setup' : 'Configure API Key'}</span>
              </button>
              <button
                type="button"
                onClick={() => void loadEvents(true, false)}
                className="min-h-[44px] px-3.5 rounded-xl bg-white/[0.08] hover:bg-white/[0.15] border border-white/15 text-xs font-semibold text-white inline-flex items-center gap-1.5 transition-colors"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                <span>Retry</span>
              </button>
            </div>
          </div>

          {showKeySetup && (
            <form
              onSubmit={handleSaveApiKey}
              className="pt-2 border-t border-amber-400/20 flex flex-col sm:flex-row items-stretch sm:items-center gap-2"
            >
              <input
                type="password"
                value={rapidApiInput}
                onChange={(e) => setRapidApiInput(e.target.value)}
                placeholder="Paste your Cricbuzz RapidAPI x-rapidapi-key..."
                aria-label="Cricbuzz RapidAPI Key"
                className="flex-1 min-h-[44px] px-3.5 rounded-xl bg-black/45 border border-white/15 text-xs text-white placeholder:text-slate-400 focus:outline-none focus:border-amber-300"
              />
              <div className="flex items-center gap-2">
                <button
                  type="submit"
                  className="min-h-[44px] px-4 rounded-xl bg-amber-500 hover:bg-amber-400 text-slate-950 text-xs font-bold transition-colors"
                >
                  Save Key
                </button>
                {hasKeyOverride && (
                  <button
                    type="button"
                    onClick={handleResetApiKey}
                    className="min-h-[44px] px-3.5 rounded-xl bg-white/10 hover:bg-white/20 text-xs font-semibold text-slate-200 transition-colors"
                  >
                    Use Default
                  </button>
                )}
              </div>
            </form>
          )}
        </div>
      )}

      {/* Event Cards Feed */}
      {loading || (liveLoading && liveChannels.length === 0) ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3.5 pt-1">
          {Array.from({ length: 6 }).map((_, idx) => (
            <div key={idx} className="h-24 rounded-2xl liquid-glass p-4 space-y-3">
              <div className="h-4 w-2/3 rounded bg-white/[0.06] liquid-skeleton" />
              <div className="h-8 w-full rounded bg-white/[0.06] liquid-skeleton" />
            </div>
          ))}
        </div>
      ) : displayedEvents.length === 0 ? (
        <div className="rounded-2xl liquid-glass py-14 px-6 text-center">
          <Tv className="h-9 w-9 text-slate-500 mx-auto mb-3" />
          <p className="text-sm font-semibold text-white">
            {statusFilter === 'live'
              ? 'No live matches currently streaming'
              : 'No sports events found'}
          </p>
          <p className="text-xs text-slate-400 mt-1">
            Matches without an active streaming channel are hidden. Browse 24/7 broadcasters in the TV Channels tab or refresh.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3.5 pt-1">
          {displayedEvents.map((ev, evIdx) => {
            const logo1 =
              cleanEventLogoUrl(ev.team1.flagUrl) ||
              cleanEventLogoUrl(ev.channels[0]?.logo);
            const logo2 =
              cleanEventLogoUrl(ev.team2.flagUrl) ||
              cleanEventLogoUrl(ev.channels[1]?.logo);
            const isPausedLive =
              ev.status === 'live' &&
              /\b(stumps|innings break|lunch|tea|rain|delay|delayed|break)\b/i.test(
                ev.stateText || ''
              );
            const upcomingDateTimeLabel =
              ev.status === 'upcoming' ? formatStartDateTime(ev.startTimeMs).dateTimeText : '';
            const elapsedLabel =
              ev.status === 'live' ? formatElapsed(ev.startTimeMs, nowMs) : null;
            const remainingLabel =
              ev.status === 'live' ? formatRemaining(ev.endTimeMs, nowMs) : null;
            const startsInLabel =
              ev.status === 'upcoming' ? formatStartsIn(ev.startTimeMs, nowMs) : null;
            const isSingleEntity =
              ev.team1.name.trim().toLowerCase() === ev.team2.name.trim().toLowerCase();
            return (
              <motion.div
                key={ev.id}
                role="button"
                tabIndex={0}
                initial={{ opacity: 0, y: 12 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{
                  duration: 0.22,
                  delay: Math.min(evIdx * 0.025, 0.22),
                  ease: [0.22, 1, 0.36, 1],
                }}
                whileTap={{ scale: 0.985 }}
                onClick={() => {
                  if (ev.status === 'upcoming' && ev.channels.length === 0) {
                    setSelectedEventForModal(ev);
                    return;
                  }
                  if (ev.channels.length >= 1) {
                    handleSelectChannel(ev.channels[0], ev);
                  } else {
                    setSelectedEventForModal(ev);
                  }
                }}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    if (ev.status === 'upcoming' && ev.channels.length === 0) {
                      setSelectedEventForModal(ev);
                      return;
                    }
                    if (ev.channels.length >= 1) {
                      handleSelectChannel(ev.channels[0], ev);
                    } else {
                      setSelectedEventForModal(ev);
                    }
                  }
                }}
                className="perf-card live-glass-card cursor-pointer rounded-2xl p-4 sm:p-5 hover:bg-white/[0.09] hover:border-white/35 border border-white/12 transition-[background-color,border-color] duration-150 flex flex-col gap-3 group liquid-glass shadow-xl shadow-black/40 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#3B82F6]"
              >
                {/* Status Header */}
                <div className="flex items-center justify-between gap-2 min-w-0">
                  <div className="flex items-center gap-1.5 min-w-0">
                    {ev.status === 'live' ? (
                      isPausedLive ? (
                        <>
                          <span className="h-2 w-2 rounded-full bg-amber-400 shrink-0" />
                          <span className="text-[10px] font-bold uppercase tracking-wider text-amber-300 truncate">
                            {ev.stateText}
                            {(remainingLabel || elapsedLabel) && (
                              <span className="font-mono-tabular font-semibold normal-case text-amber-200/80 ml-1">
                                · {remainingLabel || elapsedLabel}
                              </span>
                            )}
                          </span>
                        </>
                      ) : (
                        <>
                          <span className="h-2 w-2 rounded-full bg-[#E50914] shadow-[0_0_8px_#E50914] shrink-0" />
                          <span className="text-[10px] font-bold uppercase tracking-wider text-rose-400 shrink-0">
                            Live
                          </span>
                          {(elapsedLabel || remainingLabel) && (
                            <span className="font-mono-tabular text-[11px] font-semibold text-slate-200/90 truncate">
                              {elapsedLabel ? `· ${elapsedLabel}` : ''}
                              {remainingLabel ? (
                                <span className="text-slate-400 font-medium">
                                  {` · ${remainingLabel}`}
                                </span>
                              ) : null}
                            </span>
                          )}
                        </>
                      )
                    ) : ev.status === 'upcoming' ? (
                      <>
                        <span className="h-2 w-2 rounded-full bg-[#3B82F6] shrink-0" />
                        <span className="text-[10px] font-bold uppercase tracking-wider text-sky-300 truncate">
                          Upcoming ·{' '}
                          <span className="font-mono-tabular normal-case font-semibold text-sky-200">
                            {startsInLabel}
                          </span>
                          {upcomingDateTimeLabel ? (
                            <span className="normal-case font-medium text-slate-400">
                              {` (${upcomingDateTimeLabel})`}
                            </span>
                          ) : null}
                        </span>
                      </>
                    ) : (
                      <>
                        <span className="h-2 w-2 rounded-full bg-slate-400 shrink-0" />
                        <span className="text-[10px] font-bold uppercase tracking-wider text-slate-400">
                          Ended
                        </span>
                      </>
                    )}
                  </div>
                  {ev.matchType && (
                    <span className="text-[10px] font-semibold text-slate-400 uppercase tracking-wider">
                      {ev.matchType}
                    </span>
                  )}
                </div>

                {/* Teams Layout OR Single-Entity Event Header */}
                {isSingleEntity ? (
                  <div className="flex items-center justify-center gap-3 py-1.5 text-center">
                    <EventLogo
                      name={ev.team1.name}
                      shortName={ev.team1.shortName}
                      url={logo1}
                      accentColor={ev.team1.accentColor}
                    />
                    <div className="min-w-0 text-left">
                      <p className="text-sm sm:text-base font-extrabold text-white tracking-tight leading-snug break-words">
                        {ev.team1.name}
                      </p>
                      {ev.leagueName &&
                        ev.leagueName.trim().toLowerCase() !== ev.team1.name.trim().toLowerCase() && (
                          <p className="text-[11px] text-slate-400 truncate">{ev.leagueName}</p>
                        )}
                    </div>
                  </div>
                ) : (
                  <div className="flex items-center justify-between gap-3 py-1">
                    <div className="flex items-center gap-2.5 min-w-0 flex-1">
                      <EventLogo
                        name={ev.team1.name}
                        shortName={ev.team1.shortName}
                        url={logo1}
                        accentColor={ev.team1.accentColor}
                      />
                      <p className="text-sm sm:text-base font-extrabold text-white tracking-tight leading-snug break-words">
                        {ev.team1.name}
                      </p>
                    </div>

                    <span className="text-slate-500 font-bold px-2 shrink-0">vs</span>

                    <div className="flex items-center gap-2.5 min-w-0 flex-1 justify-end text-right">
                      <p className="text-sm sm:text-base font-extrabold text-white tracking-tight leading-snug break-words">
                        {ev.team2.name}
                      </p>
                      <EventLogo
                        name={ev.team2.name}
                        shortName={ev.team2.shortName}
                        url={logo2}
                        accentColor={ev.team2.accentColor}
                      />
                    </div>
                  </div>
                )}

                {/* Bottom Center Watch / Scheduled Button */}
                <div className="flex justify-center pt-1">
                  {ev.status === 'upcoming' && ev.channels.length === 0 ? (
                    <div
                      className="w-full min-h-[44px] px-4 rounded-xl bg-sky-500/15 border border-sky-400/30 text-sky-200 text-xs sm:text-sm font-semibold inline-flex items-center justify-center gap-2"
                    >
                      <CalendarClock className="h-4 w-4 text-sky-300 shrink-0" />
                      <span>
                        {startsInLabel || 'Upcoming'}
                        {upcomingDateTimeLabel ? ` · ${upcomingDateTimeLabel}` : ''}
                      </span>
                    </div>
                  ) : (
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        if (ev.channels.length >= 1) {
                          handleSelectChannel(ev.channels[0], ev);
                        } else {
                          setSelectedEventForModal(ev);
                        }
                      }}
                      className="ui-tactile w-full min-h-[44px] px-6 rounded-xl bg-gradient-to-r from-[#E50914] to-rose-600 hover:brightness-110 text-white text-xs sm:text-sm font-bold inline-flex items-center justify-center gap-2 shadow-lg shadow-[#E50914]/30 cursor-pointer transition-transform group-hover:scale-[1.01]"
                      aria-label={
                        isSingleEntity
                          ? `Watch ${ev.team1.name}`
                          : `Watch ${ev.team1.name} vs ${ev.team2.name}`
                      }
                    >
                      <Play className="h-4 w-4 fill-current" />
                      <span>
                        {isSingleEntity ? 'Watch Event' : 'Watch Match'}
                      </span>
                    </button>
                  )}
                </div>
              </motion.div>
            );
          })}
        </div>
      )}

      {/* Channel Picker Modal */}
      <AnimatePresence>
        {selectedEventForModal && (
          <StreamSelectorModal
            event={selectedEventForModal}
            onSelectChannel={handleSelectChannel}
            onClose={() => setSelectedEventForModal(null)}
          />
        )}
      </AnimatePresence>
    </div>
  );
});
