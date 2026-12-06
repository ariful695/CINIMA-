import React, { useState, useEffect, useCallback, useMemo } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import { Play, Heart, Shuffle, ChevronRight, Disc3, Radio } from 'lucide-react';
import { useHeroSwipe } from '../../hooks/useHeroSwipe';
import { useMusic } from '../../state/MusicContext';
import { musicService, TrendingResponse } from '../../services/musicService';
import { FlixMusicDiscoverResponse, MusicTrack } from '../../types/music';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';

export const MusicHomeScreen: React.FC = () => {
  const {
    playTrack,
    likedTrackIds,
    toggleLike,
    openPlaylistView,
    openArtistView,
    setActiveMusicView,
    currentTrack,
    isPlaying,
    playAlbum,
  } = useMusic();

  const [data, setData] = useState<TrendingResponse | null>(null);
  const [flixData, setFlixData] = useState<FlixMusicDiscoverResponse | null>(null);
  const [flixTab, setFlixTab] = useState<'top' | 'trending' | 'audius' | 'playlists'>('top');
  const [recentHistory, setRecentHistory] = useState<MusicTrack[]>(() => musicService.getHistory());
  const [loading, setLoading] = useState(true);
  const [heroIdx, setHeroIdx] = useState(0);
  const [heroSwipeDir, setHeroSwipeDir] = useState<1 | -1>(1);
  const [heroInteractionTick, setHeroInteractionTick] = useState(0);
  const [heroPaused, setHeroPaused] = useState(false);
  const [shuffleTapCount, setShuffleTapCount] = useState(0);

  // Fetch trending catalog + Flix-Music discovery once on mount (do NOT refetch on every song change!)
  useEffect(() => {
    let isMounted = true;
    musicService
      .getTrending()
      .then((res) => {
        if (!isMounted) return;
        setData(res);
        setLoading(false);
      })
      .catch((err) => {
        if (!isMounted) return;
        console.warn('Failed to load trending music:', err);
        setLoading(false);
      });

    musicService
      .getFlixMusicDiscover()
      .then((res) => {
        if (!isMounted) return;
        setFlixData(res);
      })
      .catch(() => {});

    return () => {
      isMounted = false;
    };
  }, []);

  // Update recent history list locally without hitting network
  useEffect(() => {
    setRecentHistory(musicService.getHistory());
  }, [currentTrack?.id]);

  const trendingSongs = data?.trendingSongs || [];
  const featuredAlbums = data?.featuredAlbums || [];
  const popularArtists = data?.popularArtists || [];

  const combinedRecent = useMemo(() => {
    const list: MusicTrack[] = [];
    const seen = new Set<string>();
    for (const t of [...recentHistory, ...(data?.recentlyPlayed || []), ...trendingSongs]) {
      if (!seen.has(t.id)) {
        seen.add(t.id);
        list.push(t);
      }
      if (list.length >= 8) break;
    }
    return list;
  }, [recentHistory, data?.recentlyPlayed, trendingSongs]);

  const heroCandidates = useMemo(() => {
    if (trendingSongs.length > 1) return trendingSongs.slice(0, 6);
    if (combinedRecent.length > 1) return combinedRecent.slice(0, 6);
    return trendingSongs.length > 0 ? trendingSongs : combinedRecent;
  }, [trendingSongs, combinedRecent]);

  useEffect(() => {
    if (heroCandidates.length <= 1 || heroPaused) return;
    const timer = window.setInterval(() => {
      setHeroSwipeDir(1);
      setHeroIdx((prev) => (prev + 1) % heroCandidates.length);
    }, 7000);
    return () => window.clearInterval(timer);
  }, [heroCandidates.length, heroPaused, heroInteractionTick]);

  const handleHeroNext = useCallback(() => {
    if (heroCandidates.length <= 1) return;
    setHeroSwipeDir(1);
    setHeroIdx((prev) => (prev + 1) % heroCandidates.length);
    setHeroInteractionTick((t) => t + 1);
  }, [heroCandidates.length]);

  const handleHeroPrev = useCallback(() => {
    if (heroCandidates.length <= 1) return;
    setHeroSwipeDir(-1);
    setHeroIdx((prev) => (prev - 1 + heroCandidates.length) % heroCandidates.length);
    setHeroInteractionTick((t) => t + 1);
  }, [heroCandidates.length]);

  const { swipeTrackRef: heroSwipeTrackRef, swipeHandlers: heroSwipeHandlers } = useHeroSwipe({
    slideCount: heroCandidates.length,
    onNext: handleHeroNext,
    onPrev: handleHeroPrev,
    onPauseChange: setHeroPaused,
  });

  useEffect(() => {
    if (heroCandidates.length <= 1) return;
    const len = heroCandidates.length;
    const nextTrack = heroCandidates[(heroIdx + 1) % len];
    const prevTrack = heroCandidates[(heroIdx - 1 + len) % len];
    for (const track of [nextTrack, prevTrack]) {
      if (track?.coverUrl) {
        const img = new Image();
        img.referrerPolicy = 'no-referrer';
        img.src = track.coverUrl;
      }
    }
  }, [heroIdx, heroCandidates]);

  if (loading) {
    return (
      <div className="min-h-[70vh] flex flex-col items-center justify-center text-slate-400 gap-4">
        <div className="h-14 w-14 rounded-full bg-[#5842B8]/25 border border-[#C9BEFF]/30 flex items-center justify-center text-[#DFD7FF]">
          <Disc3 className="h-7 w-7 ks-spin-arc" />
        </div>
        <p className="text-sm font-medium text-slate-300">Loading Rhythm catalog...</p>
      </div>
    );
  }

  const heroTrack = heroCandidates[heroIdx % Math.max(1, heroCandidates.length)] || combinedRecent[0];

  const handlePlayRecentAll = () => {
    if (combinedRecent.length > 0) {
      playTrack(combinedRecent[0], combinedRecent);
    }
  };

  const handleShuffleRecent = () => {
    if (combinedRecent.length > 0) {
      const shuffled = [...combinedRecent].sort(() => Math.random() - 0.5);
      playTrack(shuffled[0], shuffled);
    }
  };

  return (
    <div className="bg-[#100E14] min-h-screen text-white pb-16">
      <div className="max-w-7xl mx-auto">
        {/* Rhythm Heading Compact Bar */}
        <div className="px-5 pt-4 pb-1 flex items-center justify-between">
          <h1 className="font-display text-3xl sm:text-4xl font-semibold tracking-tight text-white">
            Rhythm
          </h1>
        </div>

        {/* Edge-to-Edge Faded Hero Spotlight (Short n' Sweet Material Style) */}
        {heroTrack && (
          <section
            data-hero-banner="true"
            onMouseEnter={() => setHeroPaused(true)}
            onMouseLeave={() => setHeroPaused(false)}
            {...heroSwipeHandlers}
            className="relative mt-1 overflow-hidden min-h-[370px] sm:min-h-[380px] lg:min-h-[410px] flex flex-col justify-end select-none touch-pan-y"
          >
            <AnimatePresence initial={false}>
              <motion.div
                key={`hero-bg-${heroTrack.id}`}
                initial={{ opacity: 0, scale: 1.03 }}
                animate={{ opacity: 1, scale: 1 }}
                exit={{ opacity: 0 }}
                transition={{ duration: 0.34, ease: [0.22, 1, 0.36, 1] }}
                className="absolute inset-0 pointer-events-none select-none"
              >
                <img
                  src={heroTrack.coverUrl}
                  alt={heroTrack.title}
                  referrerPolicy="no-referrer"
                  loading="eager"
                  fetchPriority="high"
                  decoding="async"
                  className="w-full h-full object-cover object-[50%_20%] sm:object-[50%_25%] opacity-85 sm:opacity-45"
                />
              </motion.div>
            </AnimatePresence>
            <div className="absolute inset-0 pointer-events-none select-none">
              <div className="absolute inset-x-0 top-0 h-16 bg-gradient-to-b from-[#100E14] to-transparent" />
              <div className="absolute inset-0 bg-gradient-to-t from-[#100E14] via-[#100E14]/50 to-transparent" />
              <div className="absolute inset-0 bg-gradient-to-r from-[#100E14]/90 via-[#100E14]/25 to-[#100E14]/40" />
            </div>

            <div
              ref={heroSwipeTrackRef}
              className="relative z-10 px-5 sm:px-8 pb-6 pt-24 flex items-end justify-between gap-6 will-change-transform"
            >
              <div className="space-y-2.5 max-w-xl min-w-0 flex-1">
                <AnimatePresence mode="wait">
                  <motion.div
                    key={`hero-text-${heroTrack.id}`}
                    initial={{ opacity: 0, x: heroSwipeDir * 20 }}
                    animate={{ opacity: 1, x: 0 }}
                    exit={{ opacity: 0, x: heroSwipeDir * -14 }}
                    transition={{ duration: 0.22 }}
                  >
                    <h2 className="font-display text-3xl sm:text-4xl lg:text-5xl font-semibold text-white tracking-tight leading-[1.08] line-clamp-2 drop-shadow-sm">
                      {heroTrack.album || heroTrack.title}
                    </h2>
                    <p className="text-sm sm:text-base font-medium text-slate-200/90 truncate mt-1.5">
                      {heroTrack.artist}
                    </p>
                  </motion.div>
                </AnimatePresence>

                <div className="flex items-center gap-3 pt-2">
                  <motion.button
                    whileHover={{ scale: 1.05 }}
                    whileTap={{ scale: 0.91 }}
                    transition={{ type: 'spring', stiffness: 420, damping: 20 }}
                    type="button"
                    onClick={() => playTrack(heroTrack, trendingSongs)}
                    className="h-11 px-7 rounded-full bg-[#5842B8] hover:bg-[#664FD0] text-white font-semibold text-sm flex items-center justify-center gap-2 shadow-lg shadow-[#5842B8]/30 transition-colors whitespace-nowrap shrink-0"
                  >
                    <Play className="h-4 w-4 fill-current" />
                    <span>Play</span>
                  </motion.button>

                  {heroCandidates.length > 1 && (
                    <div className="flex items-center gap-1.5 pl-1">
                      {heroCandidates.map((cand, idx) => (
                        <button
                          key={cand.id}
                          type="button"
                          onClick={() => {
                            const current = heroIdx % heroCandidates.length;
                            setHeroSwipeDir(idx >= current ? 1 : -1);
                            setHeroIdx(idx);
                            setHeroInteractionTick((t) => t + 1);
                          }}
                          aria-label={`Spotlight ${idx + 1}`}
                          className={`h-2 rounded-full transition-[width,background-color] duration-150 ${
                            idx === heroIdx % heroCandidates.length
                              ? 'w-6 bg-[#DFD7FF]'
                              : 'w-2 bg-white/30 hover:bg-white/50'
                          }`}
                        />
                      ))}
                    </div>
                  )}
                </div>
              </div>

              <div className="flex items-end gap-5 shrink-0">
                <span className="font-display text-2xl sm:text-3xl font-semibold text-white/35 tabular-nums">
                  {heroTrack.releaseYear || '2024'}
                </span>
                <div className="hidden sm:block shrink-0">
                  <MusicArtwork
                    src={heroTrack.coverUrl}
                    alt={heroTrack.album || heroTrack.title}
                    variant="rounded"
                    className="h-40 w-40 md:h-48 md:w-48 shadow-[0_20px_50px_rgba(0,0,0,0.75)] ring-1 ring-white/15"
                  />
                </div>
              </div>
            </div>
          </section>
        )}

        <div className="px-5 sm:px-8 space-y-10 mt-4">
          {/* Recently Played Section */}
          {combinedRecent.length > 0 && (
            <motion.section
              initial={{ opacity: 0, y: 14 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.32, ease: [0.22, 1, 0.36, 1] }}
              className="space-y-4"
            >
              <div className="flex items-center justify-between gap-4">
                <div className="min-w-0">
                  <h2 className="font-display text-xl sm:text-2xl font-semibold text-white tracking-tight">
                    Recently Played
                  </h2>
                  <p className="text-xs text-slate-400 mt-0.5 truncate">
                    Continue your musical journey
                  </p>
                </div>

                <div className="flex items-center gap-2 shrink-0">
                  <motion.button
                    whileHover={{ scale: 1.05 }}
                    whileTap={{ scale: 0.91 }}
                    transition={{ type: 'spring', stiffness: 420, damping: 20 }}
                    type="button"
                    onClick={handlePlayRecentAll}
                    className="h-10 px-5 rounded-full bg-[#DFD7FF] hover:bg-[#EAE4FF] text-[#1C1538] text-xs font-bold flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0"
                  >
                    <Play className="h-3.5 w-3.5 fill-current" />
                    <span>Play</span>
                  </motion.button>

                  <motion.button
                    whileHover={{ scale: 1.06 }}
                    whileTap={{ scale: 0.9 }}
                    transition={{ type: 'spring', stiffness: 420, damping: 18 }}
                    type="button"
                    onClick={() => {
                      setShuffleTapCount((c) => c + 1);
                      handleShuffleRecent();
                    }}
                    aria-label="Shuffle Recently Played"
                    className="h-10 w-12 rounded-2xl bg-[#DFD7FF] hover:bg-[#EAE4FF] text-[#1C1538] flex items-center justify-center transition-colors shrink-0"
                  >
                    <motion.span
                      key={shuffleTapCount}
                      animate={
                        shuffleTapCount > 0 ? { rotate: [0, -18, 14, 0], scale: [1, 1.2, 1] } : {}
                      }
                      transition={{ duration: 0.28 }}
                      className="flex items-center justify-center"
                    >
                      <Shuffle className="h-4 w-4" />
                    </motion.span>
                  </motion.button>
                </div>
              </div>

              <div className="flex lg:grid lg:grid-cols-4 gap-3 overflow-x-auto no-scrollbar pb-1">
                {combinedRecent.map((track) => {
                  const isCurrent = currentTrack?.id === track.id;
                  return (
                    <motion.button
                      key={`recent-${track.id}`}
                      whileHover={{ y: -2 }}
                      whileTap={{ scale: 0.97 }}
                      transition={{ type: 'spring', stiffness: 400, damping: 24 }}
                      type="button"
                      onClick={() => playTrack(track, combinedRecent)}
                      className={`min-w-[215px] sm:min-w-[235px] lg:min-w-0 p-3 rounded-2xl text-left flex items-center justify-between gap-3 transition-colors shrink-0 ${
                        isCurrent
                          ? 'bg-[#2A243D] ring-1 ring-[#C9BEFF]/40'
                          : 'bg-[#1D1B22] hover:bg-[#25222C]'
                      }`}
                    >
                      <div className="flex items-center gap-3 min-w-0 flex-1">
                        <MusicArtwork
                          src={track.coverUrl}
                          alt={track.title}
                          variant="scallop"
                          className="h-13 w-13 shrink-0"
                        />
                        <div className="min-w-0">
                          <h3 className="text-sm font-semibold text-white truncate">
                            {track.title}
                          </h3>
                          <p className="text-xs text-slate-400 truncate mt-0.5">
                            {track.artist}
                          </p>
                        </div>
                      </div>

                      <div className="shrink-0 text-slate-300">
                        {isCurrent && isPlaying ? (
                          <EqualizerBars active />
                        ) : (
                          <Play className="h-3.5 w-3.5 opacity-70" />
                        )}
                      </div>
                    </motion.button>
                  );
                })}
              </div>
            </motion.section>
          )}

          {/* Featured Albums Section */}
          {featuredAlbums.length > 0 && (
            <motion.section
              initial={{ opacity: 0, y: 14 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.35, delay: 0.05, ease: [0.22, 1, 0.36, 1] }}
              className="space-y-4"
            >
              <div className="flex items-center justify-between">
                <h2 className="font-display text-lg sm:text-xl font-semibold text-white tracking-tight">
                  Featured Albums
                </h2>
                <button
                  type="button"
                  onClick={() => setActiveMusicView('search')}
                  className="text-xs font-semibold text-[#C9BEFF] hover:text-white flex items-center gap-1 transition-colors"
                >
                  <span>Explore</span>
                  <ChevronRight className="h-4 w-4" />
                </button>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-5 lg:grid-cols-6 gap-4">
                {featuredAlbums.slice(0, 6).map((album) => (
                  <motion.div
                    key={album.id}
                    whileHover={{ y: -3 }}
                    whileTap={{ scale: 0.97 }}
                    transition={{ type: 'spring', stiffness: 380, damping: 24 }}
                    onClick={() =>
                      openPlaylistView({
                        id: album.id,
                        title: album.title,
                        creator: album.artist,
                        coverUrl: album.coverUrl,
                        trackCount: album.songCount || 8,
                        tracks: [],
                        isAlbum: true,
                        year: album.year,
                      })
                    }
                    className="perf-card p-3 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors group"
                  >
                    <div className="relative mb-3">
                      <MusicArtwork
                        src={album.coverUrl}
                        alt={album.title}
                        variant="rounded"
                        className="w-full aspect-square shadow-md"
                      />
                      <motion.button
                        whileHover={{ scale: 1.1 }}
                        whileTap={{ scale: 0.9 }}
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          playAlbum(album.id);
                        }}
                        aria-label={`Play album ${album.title}`}
                        className="absolute bottom-2.5 right-2.5 h-10 w-10 rounded-full bg-[#5842B8] hover:bg-[#664FD0] text-white shadow-xl flex items-center justify-center opacity-90 sm:opacity-0 group-hover:opacity-100 transition-all duration-150"
                      >
                        <Play className="h-4.5 w-4.5 fill-current translate-x-0.5" />
                      </motion.button>
                    </div>

                    <h3 className="text-sm font-semibold text-white truncate">
                      {album.title}
                    </h3>
                    <div className="flex items-center gap-1.5 text-xs text-slate-400 mt-0.5 truncate">
                      <span className="truncate">{album.artist}</span>
                      {album.year && (
                        <>
                          <span aria-hidden="true">·</span>
                          <span className="tabular-nums shrink-0">{album.year}</span>
                        </>
                      )}
                    </div>
                  </motion.div>
                ))}
              </div>
            </motion.section>
          )}

          {/* Popular Artists */}
          {popularArtists.length > 0 && (
            <motion.section
              initial={{ opacity: 0, y: 14 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.35, delay: 0.1, ease: [0.22, 1, 0.36, 1] }}
              className="space-y-4"
            >
              <div className="flex items-center justify-between">
                <h2 className="font-display text-lg sm:text-xl font-semibold text-white tracking-tight">
                  Popular Artists
                </h2>
                <button
                  type="button"
                  onClick={() => setActiveMusicView('search')}
                  className="text-xs font-semibold text-[#C9BEFF] hover:text-white flex items-center gap-1 transition-colors"
                >
                  <span>Browse</span>
                  <ChevronRight className="h-4 w-4" />
                </button>
              </div>

              <div className="flex lg:grid lg:grid-cols-8 gap-3.5 overflow-x-auto no-scrollbar pb-1">
                {popularArtists.map((artist) => (
                  <motion.div
                    key={artist.id}
                    whileHover={{ y: -3 }}
                    whileTap={{ scale: 0.95 }}
                    transition={{ type: 'spring', stiffness: 400, damping: 22 }}
                    onClick={() => openArtistView(artist.id, artist.name)}
                    className="min-w-[100px] lg:min-w-0 p-2.5 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer text-center transition-colors shrink-0"
                  >
                    <MusicArtwork
                      src={artist.imageUrl}
                      alt={artist.name}
                      variant="scallop"
                      className="h-20 w-20 mx-auto mb-2.5"
                    />
                    <h3 className="text-xs font-semibold text-white truncate">
                      {artist.name}
                    </h3>
                    <p className="text-[11px] text-slate-400 mt-0.5">Artist</p>
                  </motion.div>
                ))}
              </div>
            </motion.section>
          )}

          {/* Flix-Music · Global Charts, Direct Streams & Playlists */}
          {flixData &&
            (flixData.topTracks.length > 0 ||
              flixData.audiusTracks.length > 0 ||
              flixData.playlists.length > 0) && (
              <section className="space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <div className="h-9 w-9 rounded-2xl bg-[#3E2F82] flex items-center justify-center text-[#DFD7FF] shrink-0">
                      <Radio className="h-4.5 w-4.5" />
                    </div>
                    <div className="min-w-0">
                      <h2 className="font-display text-lg sm:text-xl font-semibold text-white tracking-tight truncate">
                        Flix-Music
                      </h2>
                      <p className="text-xs text-slate-400 truncate">
                        Global charts, Audius direct MP3 & curated playlists
                      </p>
                    </div>
                  </div>

                  {flixTab !== 'playlists' && (
                    <motion.button
                      whileHover={{ scale: 1.04 }}
                      whileTap={{ scale: 0.92 }}
                      type="button"
                      onClick={() => {
                        const list =
                          flixTab === 'audius'
                            ? flixData.audiusTracks
                            : flixTab === 'trending'
                            ? flixData.trendingTracks
                            : flixData.topTracks;
                        if (list.length > 0) {
                          playTrack(list[0], list, {
                            type: 'playlist',
                            label:
                              flixTab === 'audius'
                                ? 'Flix-Music · Audius Direct'
                                : flixTab === 'trending'
                                ? 'Flix-Music · Trending'
                                : 'Flix-Music · Global Top',
                          });
                        }
                      }}
                      className="h-9 px-4 rounded-full bg-[#5842B8] hover:bg-[#664FD0] text-white text-xs font-semibold flex items-center gap-1.5 transition-colors shrink-0"
                    >
                      <Play className="h-3.5 w-3.5 fill-current" />
                      <span>Play Chart</span>
                    </motion.button>
                  )}
                </div>

                {/* Flix-Music Sub-Navigation */}
                <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
                  {(
                    [
                      { id: 'top', label: 'Global Top' },
                      { id: 'trending', label: 'Trending Mix' },
                      { id: 'audius', label: 'Audius Direct' },
                      { id: 'playlists', label: 'Playlists' },
                    ] as const
                  ).map((tab) => {
                    const active = flixTab === tab.id;
                    return (
                      <motion.button
                        key={tab.id}
                        whileTap={{ scale: 0.94 }}
                        type="button"
                        onClick={() => setFlixTab(tab.id)}
                        className={`relative h-9 px-4 rounded-full text-xs font-semibold transition-colors whitespace-nowrap shrink-0 ${
                          active ? 'text-[#1C1538]' : 'bg-[#1D1B22] text-slate-300 hover:text-white hover:bg-[#25222C]'
                        }`}
                      >
                        {active && (
                          <motion.span
                            layoutId="flixTabPill"
                            transition={{ type: 'spring', stiffness: 420, damping: 28 }}
                            className="absolute inset-0 rounded-full bg-[#DFD7FF]"
                          />
                        )}
                        <span className="relative z-10">{tab.label}</span>
                      </motion.button>
                    );
                  })}
                </div>

                <AnimatePresence mode="wait">
                {flixTab === 'playlists' ? (
                  <motion.div
                    key="flix-playlists"
                    initial={{ opacity: 0, y: 8 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0, y: -6 }}
                    transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
                    className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6 gap-3.5"
                  >
                    {flixData.playlists.slice(0, 12).map((pl) => (
                      <motion.div
                        key={pl.id}
                        whileHover={{ y: -2 }}
                        whileTap={{ scale: 0.97 }}
                        onClick={() => openPlaylistView(pl)}
                        className="perf-card p-3 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors"
                      >
                        <MusicArtwork
                          src={pl.coverUrl}
                          alt={pl.title}
                          variant="rounded"
                          className="w-full aspect-square mb-2.5 shadow-md"
                        />
                        <h3 className="text-xs font-semibold text-white truncate">{pl.title}</h3>
                        <p className="text-[11px] text-slate-400 truncate mt-0.5">{pl.creator}</p>
                      </motion.div>
                    ))}
                  </motion.div>
                ) : (
                  (() => {
                    const list =
                      flixTab === 'audius'
                        ? flixData.audiusTracks
                        : flixTab === 'trending'
                        ? flixData.trendingTracks
                        : flixData.topTracks;
                    const label =
                      flixTab === 'audius'
                        ? 'Flix-Music · Audius Direct'
                        : flixTab === 'trending'
                        ? 'Flix-Music · Trending'
                        : 'Flix-Music · Global Top';

                    return (
                      <motion.div
                        key={`flix-${flixTab}`}
                        initial={{ opacity: 0, y: 8 }}
                        animate={{ opacity: 1, y: 0 }}
                        exit={{ opacity: 0, y: -6 }}
                        transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
                        className="grid grid-cols-1 md:grid-cols-2 gap-2.5"
                      >
                        {list.slice(0, 10).map((track, idx) => {
                          const isCurrent = currentTrack?.id === track.id;
                          const isLiked = likedTrackIds.has(track.id);
                          return (
                            <motion.div
                              key={`flix-${flixTab}-${track.id}-${idx}`}
                              whileTap={{ scale: 0.985 }}
                              onClick={() =>
                                playTrack(track, list, {
                                  type: 'playlist',
                                  label,
                                })
                              }
                              className={`perf-row p-3 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                                isCurrent
                                  ? 'bg-[#2A243D] ring-1 ring-[#C9BEFF]/40'
                                  : 'bg-[#1D1B22] hover:bg-[#25222C]'
                              }`}
                            >
                              <div className="flex items-center gap-3.5 min-w-0 flex-1">
                                <span className="text-xs font-mono-tabular text-slate-400 w-5 text-center shrink-0">
                                  {idx + 1}
                                </span>
                                <div className="relative shrink-0">
                                  <MusicArtwork
                                    src={track.coverUrl}
                                    alt={track.title}
                                    variant="scallop"
                                    className="h-12 w-12"
                                  />
                                  {isCurrent && isPlaying && (
                                    <div className="absolute inset-0 flex items-center justify-center bg-black/45 rounded-full">
                                      <EqualizerBars active />
                                    </div>
                                  )}
                                </div>
                                <div className="min-w-0">
                                  <h3
                                    className={`text-sm font-semibold truncate ${
                                      isCurrent ? 'text-[#DFD7FF]' : 'text-white'
                                    }`}
                                  >
                                    {track.title}
                                  </h3>
                                  <p className="text-xs text-slate-400 truncate mt-0.5">
                                    {track.artist}
                                    {track.genre ? ` · ${track.genre}` : ''}
                                  </p>
                                </div>
                              </div>

                              <div className="flex items-center gap-2 shrink-0">
                                <button
                                  type="button"
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    toggleLike(track);
                                  }}
                                  aria-label={isLiked ? 'Unlike' : 'Like'}
                                  className="h-10 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-slate-400 hover:text-white transition-colors"
                                >
                                  <Heart
                                    className={`h-4 w-4 ${
                                      isLiked ? 'fill-rose-500 text-rose-500' : ''
                                    }`}
                                  />
                                </button>
                                <span className="text-xs font-mono-tabular text-slate-400 hidden sm:inline">
                                  {track.durationFormatted}
                                </span>
                              </div>
                            </motion.div>
                          );
                        })}
                      </motion.div>
                    );
                  })()
                )}
                </AnimatePresence>
              </section>
            )}

          {/* Top Tracks Chart */}
          <motion.section
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.35, delay: 0.12, ease: [0.22, 1, 0.36, 1] }}
            className="space-y-4"
          >
            <div className="flex items-center justify-between">
              <h2 className="font-display text-lg sm:text-xl font-semibold text-white tracking-tight">
                Top Tracks
              </h2>
              <span className="text-xs font-medium text-slate-400 tabular-nums">
                {trendingSongs.length} tracks · 320 kbps
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
              {trendingSongs.map((track, i) => {
                const isLiked = likedTrackIds.has(track.id);
                const isCurrent = currentTrack?.id === track.id;

                return (
                  <motion.div
                    key={track.id}
                    whileTap={{ scale: 0.985 }}
                    onClick={() => playTrack(track, trendingSongs)}
                    className={`perf-row p-3 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                      isCurrent
                        ? 'bg-[#2A243D] ring-1 ring-[#C9BEFF]/40'
                        : 'bg-[#1D1B22] hover:bg-[#25222C]'
                    }`}
                  >
                    <div className="flex items-center gap-3.5 min-w-0 flex-1">
                      <span className="text-xs font-mono-tabular text-slate-400 w-5 text-center shrink-0">
                        {i + 1}
                      </span>

                      <div className="relative shrink-0">
                        <MusicArtwork
                          src={track.coverUrl}
                          alt={track.title}
                          variant="scallop"
                          className="h-12 w-12"
                        />
                        {isCurrent && isPlaying && (
                          <div className="absolute inset-0 flex items-center justify-center bg-black/45 rounded-full">
                            <EqualizerBars active />
                          </div>
                        )}
                      </div>

                      <div className="min-w-0">
                        <h3
                          className={`text-sm font-semibold truncate ${
                            isCurrent ? 'text-[#DFD7FF]' : 'text-white'
                          }`}
                        >
                          {track.title}
                        </h3>
                        <p className="text-xs text-slate-400 truncate mt-0.5">
                          {track.artist}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      <motion.button
                        whileTap={{ scale: 0.82 }}
                        transition={{ type: 'spring', stiffness: 450, damping: 18 }}
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          toggleLike(track);
                        }}
                        aria-label={isLiked ? 'Unlike' : 'Like'}
                        className="h-11 w-11 rounded-full hover:bg-white/10 flex items-center justify-center text-slate-400 hover:text-white transition-colors"
                      >
                        <motion.span
                          animate={isLiked ? { scale: [1, 1.32, 0.94, 1] } : { scale: 1 }}
                          transition={{ duration: 0.28 }}
                          className="flex items-center justify-center"
                        >
                          <Heart
                            className={`h-4.5 w-4.5 transition-colors ${
                              isLiked ? 'fill-rose-500 text-rose-500' : ''
                            }`}
                          />
                        </motion.span>
                      </motion.button>

                      <span className="text-xs font-mono-tabular text-slate-400 hidden sm:inline">
                        {track.durationFormatted}
                      </span>
                    </div>
                  </motion.div>
                );
              })}
            </div>
          </motion.section>
        </div>
      </div>
    </div>
  );
};
