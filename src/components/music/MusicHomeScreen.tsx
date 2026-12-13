import React, { useState, useEffect, useMemo } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  Play,
  Heart,
  ChevronRight,
  Disc3,
  Radio,
  MoreVertical,
  ListPlus,
  UserRound,
  Forward,
  Shuffle,
  Loader2,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { musicService, TrendingResponse } from '../../services/musicService';
import { FlixMusicDiscoverResponse, MusicTrack } from '../../types/music';
import { useMetrolistPalette } from '../../utils/metrolistPalette';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';

const MOOD_CHIPS = [
  { id: 'All', query: '' },
  { id: 'Relax', query: 'chill acoustic relax' },
  { id: 'Energize', query: 'upbeat dance energize' },
  { id: 'Workout', query: 'workout gym phonk hip hop' },
  { id: 'Focus', query: 'instrumental lo-fi focus' },
  { id: 'Party', query: 'party club hits' },
  { id: 'Romance', query: 'romantic love songs' },
] as const;

export const MusicHomeScreen: React.FC = () => {
  const {
    playTrack,
    playShuffled,
    playNextInQueue,
    addToQueue,
    likedTrackIds,
    toggleLike,
    openPlaylistView,
    openArtistView,
    setActiveMusicView,
    currentTrack,
    isPlaying,
    playAlbum,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);

  const [data, setData] = useState<TrendingResponse | null>(null);
  const [flixData, setFlixData] = useState<FlixMusicDiscoverResponse | null>(null);
  const [flixTab, setFlixTab] = useState<'top' | 'trending' | 'audius' | 'playlists'>('top');
  const [recentHistory, setRecentHistory] = useState<MusicTrack[]>(() => musicService.getHistory());
  const [loading, setLoading] = useState(true);

  const [selectedMood, setSelectedMood] = useState<string>('All');
  const [moodTracks, setMoodTracks] = useState<MusicTrack[]>([]);
  const [moodLoading, setMoodLoading] = useState(false);

  const [actionTrack, setActionTrack] = useState<MusicTrack | null>(null);

  useEffect(() => {
    let isMounted = true;
    musicService
      .getTrending()
      .then((res) => {
        if (!isMounted) return;
        setData(res);
        setLoading(false);
      })
      .catch(() => {
        if (!isMounted) return;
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

  useEffect(() => {
    setRecentHistory(musicService.getHistory());
  }, [currentTrack?.id]);

  const handleSelectMood = (moodId: string, moodQuery: string) => {
    setSelectedMood(moodId);
    if (moodId === 'All' || !moodQuery) {
      setMoodTracks([]);
      setMoodLoading(false);
      return;
    }
    setMoodLoading(true);
    musicService
      .search(moodQuery, 'songs')
      .then((res) => {
        setMoodTracks(res.songs || []);
        setMoodLoading(false);
      })
      .catch(() => {
        setMoodLoading(false);
      });
  };

  const trendingSongs = data?.trendingSongs || [];
  const featuredAlbums = data?.featuredAlbums || [];
  const popularArtists = data?.popularArtists || [];

  const speedDialTracks = useMemo(() => {
    const out: MusicTrack[] = [];
    const seen = new Set<string>();
    for (const t of [...recentHistory, ...(data?.recentlyPlayed || []), ...trendingSongs]) {
      if (!seen.has(t.id)) {
        seen.add(t.id);
        out.push(t);
      }
      if (out.length >= 12) break;
    }
    return out;
  }, [recentHistory, data?.recentlyPlayed, trendingSongs]);

  const quickPicksColumns = useMemo(() => {
    const source = trendingSongs.slice(0, 16);
    const cols: MusicTrack[][] = [];
    for (let i = 0; i < source.length; i += 4) {
      cols.push(source.slice(i, i + 4));
    }
    return cols;
  }, [trendingSongs]);

  const forgottenFavorites = useMemo(() => {
    const counts = musicService.getPlayCounts();
    const combined = [...recentHistory, ...trendingSongs];
    const seen = new Set<string>();
    const unique: MusicTrack[] = [];
    for (const t of combined) {
      if (!seen.has(t.id)) {
        seen.add(t.id);
        unique.push(t);
      }
    }
    return unique
      .slice()
      .sort((a, b) => (counts[a.id] || 0) - (counts[b.id] || 0))
      .slice(0, 10);
  }, [recentHistory, trendingSongs]);

  if (loading) {
    return (
      <div className="min-h-[65vh] bg-black flex flex-col items-center justify-center text-white/60 gap-3">
        <Loader2 className="h-7 w-7 animate-spin" style={{ color: palette.accentContainer }} />
        <p className="text-xs font-medium">Loading music feed...</p>
      </div>
    );
  }

  return (
    <div className="bg-black min-h-screen text-white pb-12">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 pt-4 space-y-8">
        {/* Mood & Genre Chips Row */}
        <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
          {MOOD_CHIPS.map((chip) => {
            const active = selectedMood === chip.id;
            return (
              <button
                key={chip.id}
                type="button"
                onClick={() => handleSelectMood(chip.id, chip.query)}
                style={
                  active
                    ? {
                        backgroundColor: palette.accentContainer,
                        color: palette.onAccentContent,
                      }
                    : undefined
                }
                className={`h-9 px-4 rounded-full text-xs font-semibold transition-colors whitespace-nowrap shrink-0 outline-none ${
                  active
                    ? 'shadow-sm'
                    : 'bg-[#141418] text-white/80 hover:bg-[#1E1E24] hover:text-white'
                }`}
              >
                {chip.id}
              </button>
            );
          })}
        </div>

        {/* Dynamic Mood Filter Feed (when non-All selected) */}
        {selectedMood !== 'All' && (
          <section className="space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="font-metrolist-serif text-xl font-bold text-white">
                {selectedMood} Mix
              </h2>
              {moodTracks.length > 0 && (
                <button
                  type="button"
                  onClick={() =>
                    playTrack(moodTracks[0], moodTracks, {
                      type: 'playlist',
                      label: `${selectedMood} Mix`,
                    })
                  }
                  style={{
                    backgroundColor: palette.accentContainer,
                    color: palette.onAccentContent,
                  }}
                  className="h-9 px-4 rounded-full text-xs font-bold flex items-center gap-1.5 outline-none"
                >
                  <Play className="h-3.5 w-3.5 fill-current" />
                  <span>Play all</span>
                </button>
              )}
            </div>

            {moodLoading ? (
              <div className="py-10 flex items-center justify-center gap-2 text-white/60 text-xs">
                <Loader2 className="h-4 w-4 animate-spin" />
                <span>Curating {selectedMood} songs...</span>
              </div>
            ) : (
              <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                {moodTracks.slice(0, 10).map((track) => {
                  const isCurrent = currentTrack?.id === track.id;
                  return (
                    <div
                      key={`mood-${track.id}`}
                      onClick={() =>
                        playTrack(track, moodTracks, {
                          type: 'playlist',
                          label: `${selectedMood} Mix`,
                        })
                      }
                      style={isCurrent ? { backgroundColor: palette.tonalContainer } : undefined}
                      className={`p-2.5 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                        isCurrent ? 'border border-white/15' : 'bg-[#0E0E12] hover:bg-[#16161C]'
                      }`}
                    >
                      <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                        <MusicArtwork
                          src={track.coverUrl}
                          alt={track.title}
                          variant="square"
                          className="h-12 w-12 rounded-xl shrink-0"
                        />
                        <div className="min-w-0 flex-1 overflow-hidden">
                          <h3 className="text-sm font-semibold text-white truncate">
                            {track.title}
                          </h3>
                          <p className="text-xs text-white/60 truncate mt-0.5">{track.artist}</p>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setActionTrack(track);
                        }}
                        aria-label="Track options"
                        className="h-10 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-white/60 shrink-0"
                      >
                        <MoreVertical className="h-4 w-4" />
                      </button>
                    </div>
                  );
                })}
              </div>
            )}
          </section>
        )}

        {/* Speed Dial (Horizontal 2-Row Swipeable Square Tiles) */}
        {speedDialTracks.length > 0 && (
          <section className="space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="font-metrolist-serif text-xl sm:text-2xl font-bold text-white">
                Speed dial
              </h2>
              <button
                type="button"
                onClick={() =>
                  playShuffled(speedDialTracks, { type: 'playlist', label: 'Speed dial' })
                }
                style={{ backgroundColor: palette.tonalContainer, color: palette.onTonalContent }}
                className="h-9 px-3.5 rounded-full text-xs font-semibold flex items-center gap-1.5 outline-none"
              >
                <Shuffle className="h-3.5 w-3.5" />
                <span>Shuffle</span>
              </button>
            </div>

            <div className="grid grid-flow-col grid-rows-2 auto-cols-[118px] sm:auto-cols-[140px] gap-2.5 overflow-x-auto no-scrollbar pb-1">
              {speedDialTracks.slice(0, 12).map((track) => {
                const isCurrent = currentTrack?.id === track.id;
                return (
                  <button
                    key={`dial-${track.id}`}
                    type="button"
                    onClick={() =>
                      playTrack(track, speedDialTracks, { type: 'playlist', label: 'Speed dial' })
                    }
                    className="group relative aspect-square rounded-2xl overflow-hidden bg-[#121216] text-left outline-none"
                  >
                    <MusicArtwork
                      src={track.coverUrl}
                      alt={track.title}
                      variant="square"
                      className="h-full w-full rounded-none"
                    />
                    <div className="absolute inset-0 bg-gradient-to-t from-black/90 via-black/25 to-transparent" />
                    {isCurrent && isPlaying && (
                      <div className="absolute top-2 right-2">
                        <EqualizerBars active color={palette.accentContainer} />
                      </div>
                    )}
                    <span
                      style={isCurrent ? { color: palette.accentContainer } : undefined}
                      className="absolute inset-x-2.5 bottom-2 text-xs font-semibold text-white line-clamp-2 leading-tight"
                    >
                      {track.title}
                    </span>
                  </button>
                );
              })}
            </div>
          </section>
        )}

        {/* Quick Picks (Swipeable 4-Track Columns, Cardless Metrolist Rows) */}
        {quickPicksColumns.length > 0 && (
          <section className="space-y-3">
            <div className="flex items-center justify-between">
              <div>
                <h2 className="font-metrolist-serif text-xl sm:text-2xl font-bold text-white">
                  Quick picks
                </h2>
                <p className="text-xs text-white/55 mt-0.5">Start radio from a track</p>
              </div>
              <button
                type="button"
                onClick={() =>
                  playTrack(trendingSongs[0], trendingSongs, {
                    type: 'playlist',
                    label: 'Quick picks',
                  })
                }
                style={{
                  backgroundColor: palette.accentContainer,
                  color: palette.onAccentContent,
                }}
                className="h-9 px-4 rounded-full text-xs font-bold flex items-center gap-1.5 outline-none"
              >
                <Play className="h-3.5 w-3.5 fill-current" />
                <span>Play all</span>
              </button>
            </div>

            <div className="flex gap-3 overflow-x-auto no-scrollbar pb-1 snap-x">
              {quickPicksColumns.map((col, colIdx) => (
                <div
                  key={`qp-col-${colIdx}`}
                  className="min-w-[86%] sm:min-w-[340px] lg:min-w-[360px] space-y-1 snap-start shrink-0"
                >
                  {col.map((track) => {
                    const isCurrent = currentTrack?.id === track.id;
                    return (
                      <div
                        key={`qp-${track.id}`}
                        onClick={() =>
                          playTrack(track, trendingSongs, {
                            type: 'playlist',
                            label: 'Quick picks',
                          })
                        }
                        style={
                          isCurrent ? { backgroundColor: palette.tonalContainer } : undefined
                        }
                        className={`px-2 py-2 rounded-2xl flex items-center justify-between gap-2.5 cursor-pointer transition-colors ${
                          isCurrent ? '' : 'hover:bg-white/[0.05]'
                        }`}
                      >
                        <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                          <div className="relative shrink-0">
                            <MusicArtwork
                              src={track.coverUrl}
                              alt={track.title}
                              variant="square"
                              className="h-[52px] w-[52px] rounded-xl"
                            />
                            {isCurrent && isPlaying && (
                              <div className="absolute inset-0 bg-black/50 rounded-xl flex items-center justify-center">
                                <EqualizerBars active color={palette.accentContainer} />
                              </div>
                            )}
                          </div>
                          <div className="min-w-0 flex-1 overflow-hidden">
                            <h3
                              style={isCurrent ? { color: palette.accentContainer } : undefined}
                              className="text-sm font-semibold text-white truncate"
                            >
                              {track.title}
                            </h3>
                            <p className="text-xs text-white/60 truncate mt-0.5">
                              {track.artist}
                              {track.plays ? ` · ${track.plays}` : ''}
                            </p>
                          </div>
                        </div>

                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setActionTrack(track);
                          }}
                          aria-label="Track options"
                          className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/55 shrink-0"
                        >
                          <MoreVertical className="h-4 w-4" />
                        </button>
                      </div>
                    );
                  })}
                </div>
              ))}
            </div>
          </section>
        )}

        {/* Keep Listening */}
        {recentHistory.length > 0 && (
          <section className="space-y-3">
            <h2 className="font-metrolist-serif text-xl font-bold text-white">Keep listening</h2>
            <div className="flex gap-3.5 overflow-x-auto no-scrollbar pb-1">
              {recentHistory.slice(0, 10).map((track) => (
                <button
                  key={`keep-${track.id}`}
                  type="button"
                  onClick={() => playTrack(track, recentHistory)}
                  className="w-[132px] sm:w-[148px] text-left shrink-0 group outline-none"
                >
                  <MusicArtwork
                    src={track.coverUrl}
                    alt={track.title}
                    variant="rounded"
                    className="w-full aspect-square mb-2 rounded-2xl"
                  />
                  <h3 className="text-xs sm:text-sm font-semibold text-white truncate">
                    {track.title}
                  </h3>
                  <p className="text-[11px] text-white/60 truncate">{track.artist}</p>
                </button>
              ))}
            </div>
          </section>
        )}

        {/* Recommended Albums */}
        {featuredAlbums.length > 0 && (
          <section className="space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="font-metrolist-serif text-xl font-bold text-white">
                Recommended albums
              </h2>
              <button
                type="button"
                onClick={() => setActiveMusicView('search')}
                className="text-xs font-semibold text-white/70 hover:text-white flex items-center gap-1"
              >
                <span>Explore</span>
                <ChevronRight className="h-4 w-4" />
              </button>
            </div>

            <div className="flex gap-3.5 overflow-x-auto no-scrollbar pb-1">
              {featuredAlbums.slice(0, 12).map((album) => (
                <div
                  key={album.id}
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
                  className="group w-[144px] sm:w-[162px] shrink-0 cursor-pointer space-y-2"
                >
                  <div className="relative">
                    <MusicArtwork
                      src={album.coverUrl}
                      alt={album.title}
                      variant="rounded"
                      className="w-full aspect-square rounded-2xl"
                    />
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        void playAlbum(album.id);
                      }}
                      aria-label={`Play ${album.title}`}
                      style={{
                        backgroundColor: palette.accentContainer,
                        color: palette.onAccentContent,
                      }}
                      className="absolute bottom-2.5 right-2.5 h-10 w-10 rounded-full shadow-xl flex items-center justify-center opacity-95 sm:opacity-0 group-hover:opacity-100 transition-opacity"
                    >
                      <Play className="h-4 w-4 fill-current translate-x-[1px]" />
                    </button>
                  </div>
                  <div className="min-w-0">
                    <h3 className="text-sm font-semibold text-white truncate">{album.title}</h3>
                    <p className="text-xs text-white/60 truncate">
                      {album.artist}
                      {album.year ? ` · ${album.year}` : ''}
                    </p>
                  </div>
                </div>
              ))}
            </div>
          </section>
        )}

        {/* Forgotten Favorites */}
        {forgottenFavorites.length > 0 && (
          <section className="space-y-3">
            <h2 className="font-metrolist-serif text-xl font-bold text-white">
              Forgotten favorites
            </h2>
            <div className="flex gap-3.5 overflow-x-auto no-scrollbar pb-1">
              {forgottenFavorites.map((track) => (
                <button
                  key={`fav-${track.id}`}
                  type="button"
                  onClick={() =>
                    playTrack(track, forgottenFavorites, {
                      type: 'playlist',
                      label: 'Forgotten favorites',
                    })
                  }
                  className="w-[128px] text-left shrink-0 outline-none"
                >
                  <MusicArtwork
                    src={track.coverUrl}
                    alt={track.title}
                    variant="rounded"
                    className="w-full aspect-square mb-2 rounded-2xl"
                  />
                  <h3 className="text-xs font-semibold text-white truncate">{track.title}</h3>
                  <p className="text-[11px] text-white/60 truncate">{track.artist}</p>
                </button>
              ))}
            </div>
          </section>
        )}

        {/* Popular Artists (Circular Portraits) */}
        {popularArtists.length > 0 && (
          <section className="space-y-3">
            <h2 className="font-metrolist-serif text-xl font-bold text-white">Artists</h2>
            <div className="flex gap-4 overflow-x-auto no-scrollbar pb-1">
              {popularArtists.map((artist) => (
                <button
                  key={artist.id}
                  type="button"
                  onClick={() => openArtistView(artist.id, artist.name)}
                  className="w-24 text-center shrink-0 outline-none group"
                >
                  <MusicArtwork
                    src={artist.imageUrl}
                    alt={artist.name}
                    variant="circle"
                    className="h-24 w-24 mx-auto mb-2 ring-1 ring-white/10 group-hover:ring-white/30 transition-all"
                  />
                  <h3 className="text-xs font-semibold text-white truncate">{artist.name}</h3>
                </button>
              ))}
            </div>
          </section>
        )}

        {/* Charts & Global Discovery (Flix-Music) */}
        {flixData &&
          (flixData.topTracks.length > 0 ||
            flixData.audiusTracks.length > 0 ||
            flixData.playlists.length > 0) && (
            <section className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-2.5 min-w-0">
                  <div
                    style={{
                      backgroundColor: palette.tonalContainer,
                      color: palette.accentContainer,
                    }}
                    className="h-10 w-10 rounded-2xl flex items-center justify-center shrink-0"
                  >
                    <Radio className="h-4.5 w-4.5" />
                  </div>
                  <div className="min-w-0">
                    <h2 className="font-metrolist-serif text-xl font-bold text-white truncate">
                      Charts & Mixes
                    </h2>
                    <p className="text-xs text-white/55 truncate">
                      Global Top, Trending & Direct Audio
                    </p>
                  </div>
                </div>

                {flixTab !== 'playlists' && (
                  <button
                    type="button"
                    onClick={() => {
                      const list =
                        flixTab === 'audius'
                          ? flixData.audiusTracks
                          : flixTab === 'trending'
                          ? flixData.trendingTracks
                          : flixData.topTracks;
                      if (list.length > 0) {
                        playTrack(list[0], list, { type: 'playlist', label: 'Global Charts' });
                      }
                    }}
                    style={{
                      backgroundColor: palette.accentContainer,
                      color: palette.onAccentContent,
                    }}
                    className="h-9 px-4 rounded-full text-xs font-bold flex items-center gap-1.5 outline-none"
                  >
                    <Play className="h-3.5 w-3.5 fill-current" />
                    <span>Play all</span>
                  </button>
                )}
              </div>

              <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
                {(
                  [
                    { id: 'top', label: 'Global Top' },
                    { id: 'trending', label: 'Trending' },
                    { id: 'audius', label: 'Direct Streams' },
                    { id: 'playlists', label: 'Playlists' },
                  ] as const
                ).map((tab) => {
                  const active = flixTab === tab.id;
                  return (
                    <button
                      key={tab.id}
                      type="button"
                      onClick={() => setFlixTab(tab.id)}
                      style={
                        active
                          ? {
                              backgroundColor: palette.accentContainer,
                              color: palette.onAccentContent,
                            }
                          : undefined
                      }
                      className={`h-9 px-4 rounded-full text-xs font-semibold whitespace-nowrap shrink-0 transition-colors outline-none ${
                        active ? '' : 'bg-[#141418] text-white/75 hover:text-white'
                      }`}
                    >
                      {tab.label}
                    </button>
                  );
                })}
              </div>

              {flixTab === 'playlists' ? (
                <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-5 lg:grid-cols-6 gap-3.5">
                  {flixData.playlists.slice(0, 12).map((pl) => (
                    <div
                      key={pl.id}
                      onClick={() => openPlaylistView(pl)}
                      className="cursor-pointer space-y-2"
                    >
                      <MusicArtwork
                        src={pl.coverUrl}
                        alt={pl.title}
                        variant="rounded"
                        className="w-full aspect-square rounded-2xl"
                      />
                      <h3 className="text-xs font-semibold text-white truncate">{pl.title}</h3>
                      <p className="text-[11px] text-white/55 truncate">{pl.creator}</p>
                    </div>
                  ))}
                </div>
              ) : (
                (() => {
                  const list =
                    flixTab === 'audius'
                      ? flixData.audiusTracks
                      : flixTab === 'trending'
                      ? flixData.trendingTracks
                      : flixData.topTracks;

                  return (
                    <div className="grid grid-cols-1 md:grid-cols-2 gap-1">
                      {list.slice(0, 10).map((track, idx) => {
                        const isCurrent = currentTrack?.id === track.id;
                        return (
                          <div
                            key={`chart-${flixTab}-${track.id}-${idx}`}
                            onClick={() =>
                              playTrack(track, list, { type: 'playlist', label: 'Charts' })
                            }
                            style={
                              isCurrent ? { backgroundColor: palette.tonalContainer } : undefined
                            }
                            className={`px-2 py-2 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                              isCurrent ? '' : 'hover:bg-white/[0.05]'
                            }`}
                          >
                            <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                              <span className="text-xs font-mono-tabular text-white/45 w-5 text-center shrink-0">
                                {idx + 1}
                              </span>
                              <MusicArtwork
                                src={track.coverUrl}
                                alt={track.title}
                                variant="square"
                                className="h-12 w-12 rounded-xl shrink-0"
                              />
                              <div className="min-w-0 flex-1 overflow-hidden">
                                <h3
                                  style={isCurrent ? { color: palette.accentContainer } : undefined}
                                  className="text-sm font-semibold text-white truncate"
                                >
                                  {track.title}
                                </h3>
                                <p className="text-xs text-white/60 truncate mt-0.5">
                                  {track.artist}
                                </p>
                              </div>
                            </div>

                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation();
                                setActionTrack(track);
                              }}
                              aria-label="Track options"
                              className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/55 shrink-0"
                            >
                              <MoreVertical className="h-4 w-4" />
                            </button>
                          </div>
                        );
                      })}
                    </div>
                  );
                })()
              )}
            </section>
          )}
      </div>

      {/* Track Quick Actions Bottom Sheet */}
      <AnimatePresence>
        {actionTrack && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setActionTrack(null)}
            className="fixed inset-0 z-50 bg-black/75 flex items-end justify-center"
          >
            <motion.div
              initial={{ y: '100%' }}
              animate={{ y: 0 }}
              exit={{ y: '100%' }}
              transition={{ type: 'spring', stiffness: 340, damping: 32 }}
              onClick={(e) => e.stopPropagation()}
              className="w-full max-w-lg rounded-t-3xl bg-[#121216] border-t border-white/10 p-5 space-y-2 pb-8"
            >
              <div className="flex items-center gap-3 pb-3 border-b border-white/10">
                <MusicArtwork
                  src={actionTrack.coverUrl}
                  alt={actionTrack.title}
                  variant="square"
                  className="h-12 w-12 rounded-xl shrink-0"
                />
                <div className="min-w-0 flex-1 overflow-hidden">
                  <h4 className="font-metrolist-serif text-base font-bold text-white truncate">
                    {actionTrack.title}
                  </h4>
                  <p className="text-xs text-white/60 truncate">{actionTrack.artist}</p>
                </div>
              </div>

              <button
                type="button"
                onClick={() => {
                  playNextInQueue(actionTrack);
                  setActionTrack(null);
                }}
                className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white"
              >
                <Forward className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                <span>Play next</span>
              </button>

              <button
                type="button"
                onClick={() => {
                  addToQueue(actionTrack);
                  setActionTrack(null);
                }}
                className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white"
              >
                <ListPlus className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                <span>Add to queue</span>
              </button>

              <button
                type="button"
                onClick={() => {
                  playTrack(actionTrack, undefined, {
                    type: 'radio',
                    label: `${actionTrack.title} Radio`,
                  });
                  setActionTrack(null);
                }}
                className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white"
              >
                <Radio className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                <span>Start radio</span>
              </button>

              <button
                type="button"
                onClick={() => {
                  toggleLike(actionTrack);
                  setActionTrack(null);
                }}
                className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white"
              >
                <Heart
                  className={`h-4.5 w-4.5 ${
                    likedTrackIds.has(actionTrack.id) ? 'fill-rose-500 text-rose-500' : ''
                  }`}
                />
                <span>
                  {likedTrackIds.has(actionTrack.id) ? 'Remove from Liked' : 'Add to Liked'}
                </span>
              </button>

              <button
                type="button"
                onClick={() => {
                  const t = actionTrack;
                  setActionTrack(null);
                  openArtistView(t.artistId || `name:${t.artist}`, t.artist);
                }}
                className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white"
              >
                <UserRound className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                <span>Go to artist</span>
              </button>

              {actionTrack.albumId && (
                <button
                  type="button"
                  onClick={() => {
                    const t = actionTrack;
                    setActionTrack(null);
                    openPlaylistView({
                      id: t.albumId!,
                      title: t.album || t.title,
                      creator: t.artist,
                      coverUrl: t.coverUrl,
                      trackCount: 8,
                      tracks: [],
                      isAlbum: true,
                    });
                  }}
                  className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white"
                >
                  <Disc3 className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                  <span>Go to album</span>
                </button>
              )}
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
};
