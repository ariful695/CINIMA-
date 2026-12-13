import React, { useState, useEffect, useRef, useMemo } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  Search,
  X,
  Heart,
  Loader2,
  Disc,
  RefreshCw,
  Play,
  MoreVertical,
  Clock,
  Forward,
  ListPlus,
  Radio,
  UserRound,
  Plus,
  Check,
  ArrowUpLeft,
  Disc3,
  ListMusic,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { MusicTrack, MusicAlbum, MusicArtist, MusicPlaylist } from '../../types/music';
import { useMetrolistPalette } from '../../utils/metrolistPalette';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';

type SearchFilter = 'all' | 'songs' | 'videos' | 'albums' | 'artists' | 'playlists';

type TopResultItem =
  | {
      kind: 'Playlist';
      id: string;
      title: string;
      subtitle: string;
      coverUrl: string;
      score: number;
      playlist: MusicPlaylist;
    }
  | {
      kind: 'Album';
      id: string;
      title: string;
      subtitle: string;
      coverUrl: string;
      score: number;
      album: MusicAlbum;
    }
  | {
      kind: 'Artist';
      id: string;
      title: string;
      subtitle: string;
      coverUrl: string;
      score: number;
      artist: MusicArtist;
    }
  | {
      kind: 'Track';
      id: string;
      title: string;
      subtitle: string;
      coverUrl: string;
      score: number;
      track: MusicTrack;
    };

type QuickActionTarget =
  | { kind: 'track'; track: MusicTrack }
  | { kind: 'album'; album: MusicAlbum }
  | { kind: 'artist'; artist: MusicArtist }
  | { kind: 'playlist'; playlist: MusicPlaylist };

function textRelevanceScore(q: string, primary: string, secondary = ''): number {
  const nq = q.trim().toLowerCase();
  const np = (primary || '').trim().toLowerCase();
  const ns = (secondary || '').trim().toLowerCase();
  if (!nq || !np) return 0;
  let score = 0;
  if (np === nq) score += 12;
  else if (np.startsWith(nq)) score += 8;
  else if (np.includes(nq)) score += 5.5;
  else if (ns.includes(nq)) score += 3.2;

  const tokens = nq.split(/\s+/).filter(Boolean);
  for (const tok of tokens) {
    if (np.includes(tok)) score += 1.6;
    else if (ns.includes(tok)) score += 0.8;
  }
  return score;
}

export const MusicSearchScreen: React.FC = () => {
  const {
    activeGenreQuery,
    playTrack,
    playNextInQueue,
    addToQueue,
    currentTrack,
    isPlaying,
    likedTrackIds,
    followedArtistIds,
    toggleLike,
    toggleFollow,
    openArtistView,
    openPlaylistView,
    playAlbum,
    recentSearches,
    addRecentSearch,
    clearRecentSearches,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);

  const [query, setQuery] = useState(activeGenreQuery || '');
  const [filterType, setFilterType] = useState<SearchFilter>('all');
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [songs, setSongs] = useState<MusicTrack[]>([]);
  const [albums, setAlbums] = useState<MusicAlbum[]>([]);
  const [artists, setArtists] = useState<MusicArtist[]>([]);
  const [playlists, setPlaylists] = useState<MusicPlaylist[]>([]);
  const [actionTarget, setActionTarget] = useState<QuickActionTarget | null>(null);
  const [savedTopIds, setSavedTopIds] = useState<Set<string>>(() => {
    const customIds = new Set(musicService.getCustomPlaylists().map((p) => p.id));
    return customIds;
  });

  const debounceTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const abortControllerRef = useRef<AbortController | null>(null);

  const recentHistory = musicService.getHistory().slice(0, 10);

  const trendingTags = [
    'Phonk',
    'Love Story',
    'Shape of You',
    'Espresso',
    'Arijit Singh',
    'The Weeknd',
    'Taylor Swift',
    'Billie Eilish',
    'Diljit Dosanjh',
    'Kendrick Lamar',
  ];

  const performSearch = (q: string, type: SearchFilter) => {
    if (abortControllerRef.current) {
      abortControllerRef.current.abort();
    }

    if (!q.trim()) {
      setSongs([]);
      setAlbums([]);
      setArtists([]);
      setPlaylists([]);
      setErrorMsg(null);
      setLoading(false);
      return;
    }

    const controller = new AbortController();
    abortControllerRef.current = controller;

    setLoading(true);
    setErrorMsg(null);

    const apiType = type === 'videos' ? 'songs' : type;

    musicService
      .search(q.trim(), apiType, controller.signal)
      .then((res) => {
        if (controller.signal.aborted) return;
        setSongs(res.songs || []);
        setAlbums(res.albums || []);
        setArtists(res.artists || []);
        setPlaylists(res.playlists || []);
        setLoading(false);
        addRecentSearch(q.trim());
      })
      .catch((err) => {
        if (err?.name === 'AbortError') return;
        setErrorMsg('Could not reach music search providers. Tap retry.');
        setLoading(false);
      });
  };

  useEffect(() => {
    if (activeGenreQuery) {
      setQuery(activeGenreQuery);
      performSearch(activeGenreQuery, filterType);
    }
    return () => {
      if (abortControllerRef.current) abortControllerRef.current.abort();
      if (debounceTimerRef.current) clearTimeout(debounceTimerRef.current);
    };
  }, [activeGenreQuery]);

  const handleInputChange = (val: string) => {
    setQuery(val);
    if (debounceTimerRef.current) clearTimeout(debounceTimerRef.current);
    if (!val.trim()) {
      performSearch('', filterType);
      return;
    }
    debounceTimerRef.current = setTimeout(() => {
      performSearch(val, filterType);
    }, 300);
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (debounceTimerRef.current) clearTimeout(debounceTimerRef.current);
    performSearch(query, filterType);
  };

  const handleClear = () => {
    if (debounceTimerRef.current) clearTimeout(debounceTimerRef.current);
    if (abortControllerRef.current) abortControllerRef.current.abort();
    setQuery('');
    setSongs([]);
    setAlbums([]);
    setArtists([]);
    setPlaylists([]);
    setErrorMsg(null);
    setLoading(false);
  };

  const videoTracks = useMemo(
    () => songs.filter((s) => Boolean(s.youtubeId || s.youtubeIds?.length)),
    [songs]
  );

  const displayedSongs = filterType === 'videos' ? videoTracks : songs;
  const hasResults =
    songs.length > 0 || albums.length > 0 || artists.length > 0 || playlists.length > 0;

  // Smart Metrolist Top Result selection scored against query
  const topResult: TopResultItem | null = useMemo(() => {
    const candidates: TopResultItem[] = [];
    if (artists[0]) {
      candidates.push({
        kind: 'Artist',
        id: artists[0].id,
        title: artists[0].name,
        subtitle: `Artist${artists[0].followers ? ` · ${artists[0].followers}` : ''}`,
        coverUrl: artists[0].imageUrl,
        score: textRelevanceScore(query, artists[0].name) + 0.5,
        artist: artists[0],
      });
    }
    if (playlists[0]) {
      candidates.push({
        kind: 'Playlist',
        id: playlists[0].id,
        title: playlists[0].title,
        subtitle: `Playlist${playlists[0].creator ? ` · ${playlists[0].creator}` : ''}`,
        coverUrl: playlists[0].coverUrl,
        score: textRelevanceScore(query, playlists[0].title, playlists[0].creator) + 0.6,
        playlist: playlists[0],
      });
    }
    if (albums[0]) {
      candidates.push({
        kind: 'Album',
        id: albums[0].id,
        title: albums[0].title,
        subtitle: `Album · ${albums[0].artist}${albums[0].year ? ` · ${albums[0].year}` : ''}`,
        coverUrl: albums[0].coverUrl,
        score: textRelevanceScore(query, albums[0].title, albums[0].artist) + 0.3,
        album: albums[0],
      });
    }
    if (songs[0]) {
      candidates.push({
        kind: 'Track',
        id: songs[0].id,
        title: songs[0].title,
        subtitle: `Track · ${songs[0].artist}${songs[0].durationFormatted ? ` · ${songs[0].durationFormatted}` : ''}`,
        coverUrl: songs[0].coverUrl,
        score: textRelevanceScore(query, songs[0].title, songs[0].artist),
        track: songs[0],
      });
    }
    if (candidates.length === 0) return null;
    candidates.sort((a, b) => b.score - a.score);
    return candidates[0];
  }, [query, artists, playlists, albums, songs]);

  const handleTopPlay = () => {
    if (!topResult) return;
    if (topResult.kind === 'Track') {
      playTrack(topResult.track, songs);
    } else if (topResult.kind === 'Album') {
      void playAlbum(topResult.album.id);
    } else if (topResult.kind === 'Playlist') {
      if (topResult.playlist.tracks?.length) {
        playTrack(topResult.playlist.tracks[0], topResult.playlist.tracks, {
          type: 'playlist',
          label: topResult.playlist.title,
        });
      } else {
        void musicService.getPlaylistDetails(topResult.playlist.id).then((pl) => {
          if (pl.tracks?.length) {
            playTrack(pl.tracks[0], pl.tracks, { type: 'playlist', label: pl.title });
          } else {
            openPlaylistView(topResult.playlist);
          }
        });
      }
    } else if (topResult.kind === 'Artist') {
      if (songs[0]) playTrack(songs[0], songs);
      else openArtistView(topResult.artist.id, topResult.artist.name);
    }
  };

  const isTopSaved = useMemo(() => {
    if (!topResult) return false;
    if (topResult.kind === 'Track') return likedTrackIds.has(topResult.track.id);
    if (topResult.kind === 'Artist') return followedArtistIds.has(topResult.artist.id);
    return savedTopIds.has(topResult.id);
  }, [topResult, likedTrackIds, followedArtistIds, savedTopIds]);

  const handleTopSave = () => {
    if (!topResult) return;
    if (topResult.kind === 'Track') {
      toggleLike(topResult.track);
      return;
    }
    if (topResult.kind === 'Artist') {
      toggleFollow(topResult.artist.id);
      return;
    }
    const existing = musicService.getCustomPlaylists();
    const alreadySaved = existing.some((p) => p.id === topResult.id);
    if (alreadySaved) {
      musicService.saveCustomPlaylists(existing.filter((p) => p.id !== topResult.id));
      setSavedTopIds((prev) => {
        const next = new Set(prev);
        next.delete(topResult.id);
        return next;
      });
    } else {
      const toSave: MusicPlaylist =
        topResult.kind === 'Playlist'
          ? topResult.playlist
          : {
              id: topResult.album.id,
              title: topResult.album.title,
              creator: topResult.album.artist,
              coverUrl: topResult.album.coverUrl,
              trackCount: topResult.album.songCount || 8,
              tracks: topResult.album.songs || [],
              isAlbum: true,
              year: topResult.album.year,
            };
      musicService.saveCustomPlaylists([toSave, ...existing]);
      setSavedTopIds((prev) => new Set(prev).add(topResult.id));
    }
  };

  const handleOpenPlaylistOrAlbum = (
    item: {
      id: string;
      title: string;
      creator: string;
      coverUrl: string;
      trackCount: number;
      isAlbum?: boolean;
      year?: string;
      tracks?: MusicTrack[];
    }
  ) => {
    openPlaylistView({
      id: item.id,
      title: item.title,
      creator: item.creator,
      coverUrl: item.coverUrl,
      trackCount: item.trackCount,
      tracks: item.tracks || [],
      isAlbum: item.isAlbum,
      year: item.year,
    });
  };

  return (
    <div className="min-h-screen bg-black pb-36 pt-4 px-4 sm:px-6 text-white">
      <div className="max-w-5xl mx-auto space-y-5">
        {/* Metrolist Pill Search Bar */}
        <form onSubmit={handleSubmit} className="relative">
          <div className="h-[52px] w-full rounded-full bg-[#16161B] border border-white/[0.06] flex items-center px-4 gap-3 transition-colors">
            {query ? (
              <button
                type="button"
                onClick={handleClear}
                aria-label="Clear search"
                className="h-8 w-8 rounded-full flex items-center justify-center text-white/80 hover:text-white shrink-0 outline-none"
              >
                <Search className="h-5 w-5" />
              </button>
            ) : (
              <Search className="h-5 w-5 text-white/70 shrink-0 ml-1" />
            )}
            <input
              type="text"
              value={query}
              onChange={(e) => handleInputChange(e.target.value)}
              placeholder="Search songs, albums, artists..."
              className="w-full bg-transparent text-[15px] sm:text-base text-white placeholder-white/45 focus:outline-none"
            />
            {loading && (
              <Loader2
                className="h-5 w-5 animate-spin shrink-0"
                style={{ color: palette.accentContainer }}
              />
            )}
            {query && !loading && (
              <button
                type="button"
                onClick={handleClear}
                aria-label="Clear search"
                className="h-8 w-8 rounded-full hover:bg-white/10 flex items-center justify-center text-white/80 shrink-0 transition-colors outline-none"
              >
                <X className="h-4.5 w-4.5" />
              </button>
            )}
          </div>
        </form>

        {/* Horizontal Filter Pills: All | Tracks | Videos | Albums | Artists | Playlists */}
        {query.trim() && (
          <div className="flex items-center gap-2 overflow-x-auto pb-1 no-scrollbar">
            {(
              [
                { id: 'all', label: 'All' },
                { id: 'songs', label: 'Tracks' },
                { id: 'videos', label: 'Videos' },
                { id: 'albums', label: 'Albums' },
                { id: 'artists', label: 'Artists' },
                { id: 'playlists', label: 'Playlists' },
              ] as const
            ).map((tab) => {
              const active = filterType === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => {
                    setFilterType(tab.id);
                    if (query.trim()) performSearch(query, tab.id);
                  }}
                  style={
                    active
                      ? {
                          backgroundColor: palette.accentContainer,
                          color: palette.onAccentContent,
                        }
                      : undefined
                  }
                  className={`h-9 px-4 rounded-full text-[13px] font-semibold transition-colors whitespace-nowrap shrink-0 outline-none ${
                    active
                      ? 'shadow-sm'
                      : 'bg-[#16161B] text-white/85 border border-white/[0.06] hover:bg-[#1E1E24]'
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </div>
        )}

        {/* Empty Query: From Recent Searches + Recent Searches + Quick Picks */}
        {!query.trim() && (
          <div className="space-y-7 pt-1">
            {recentHistory.length > 0 && (
              <section className="space-y-3.5">
                <div className="flex items-center justify-between">
                  <h2 className="font-metrolist-serif text-[23px] sm:text-2xl font-bold text-white leading-tight">
                    From recent searches
                  </h2>
                </div>
                <div className="flex gap-3.5 overflow-x-auto no-scrollbar pb-1">
                  {recentHistory.map((t) => (
                    <button
                      key={`rec-hist-${t.id}`}
                      type="button"
                      onClick={() => playTrack(t, recentHistory)}
                      className="w-[126px] text-left shrink-0 outline-none"
                    >
                      <MusicArtwork
                        src={t.coverUrl}
                        alt={t.title}
                        variant="square"
                        className="h-[126px] w-[126px] rounded-xl mb-2"
                      />
                      <p className="text-[13px] font-semibold text-white truncate">{t.title}</p>
                      <p className="text-[11.5px] text-white/55 truncate mt-0.5">
                        {t.artist}
                        {t.durationFormatted ? ` · ${t.durationFormatted}` : ''}
                      </p>
                    </button>
                  ))}
                </div>
              </section>
            )}

            {recentSearches.length > 0 && (
              <section className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <h2 className="font-metrolist-serif text-[22px] font-bold text-white">
                    Recent searches
                  </h2>
                  <button
                    type="button"
                    onClick={clearRecentSearches}
                    aria-label="Clear search history"
                    className="h-8 w-8 rounded-full hover:bg-white/10 flex items-center justify-center text-white/60 hover:text-white transition-colors"
                  >
                    <X className="h-4.5 w-4.5" />
                  </button>
                </div>
                <div className="space-y-0.5">
                  {recentSearches.map((term) => (
                    <div
                      key={term}
                      className="w-full h-11 px-2 rounded-xl hover:bg-[#14141A] flex items-center justify-between gap-3 transition-colors"
                    >
                      <button
                        type="button"
                        onClick={() => {
                          setQuery(term);
                          performSearch(term, filterType);
                        }}
                        className="flex items-center gap-3.5 min-w-0 flex-1 text-left text-[15px] font-medium text-white/90 outline-none"
                      >
                        <Clock className="h-4.5 w-4.5 text-white/50 shrink-0" />
                        <span className="truncate">{term}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => setQuery(term)}
                        aria-label={`Fill ${term}`}
                        className="h-8 w-8 rounded-full hover:bg-white/10 flex items-center justify-center text-white/55 hover:text-white shrink-0 outline-none"
                      >
                        <ArrowUpLeft className="h-4 w-4" />
                      </button>
                    </div>
                  ))}
                </div>
              </section>
            )}

            <section className="space-y-3">
              <h2 className="font-metrolist-serif text-lg font-bold text-white">Quick picks</h2>
              <div className="flex flex-wrap gap-2">
                {trendingTags.map((tag) => (
                  <button
                    key={tag}
                    type="button"
                    onClick={() => {
                      setQuery(tag);
                      performSearch(tag, filterType);
                    }}
                    className="h-10 px-4 rounded-full bg-[#16161B] border border-white/[0.06] hover:bg-[#202028] text-[13px] font-medium text-white/85 transition-colors whitespace-nowrap outline-none"
                  >
                    {tag}
                  </button>
                ))}
              </div>
            </section>
          </div>
        )}

        {/* Error state */}
        {errorMsg && (
          <div className="p-6 rounded-3xl bg-[#16161B] text-center space-y-3">
            <p className="text-sm text-rose-300 font-medium">{errorMsg}</p>
            <button
              type="button"
              onClick={() => performSearch(query, filterType)}
              style={{
                backgroundColor: palette.accentContainer,
                color: palette.onAccentContent,
              }}
              className="h-10 px-5 rounded-full text-xs font-bold inline-flex items-center gap-2"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span>Retry Search</span>
            </button>
          </div>
        )}

        {/* Metrolist Search Results: Top results Card + Clean Flat Vertical List Sections */}
        {query.trim() && !errorMsg && (
          <div className="space-y-7">
            {/* Top results Card */}
            {filterType === 'all' && topResult && (
              <section className="space-y-3">
                <h2 className="font-metrolist-serif text-[23px] font-bold text-white">
                  Top results
                </h2>

                <div className="p-4 sm:p-5 rounded-3xl bg-[#16161B] border border-white/[0.06] space-y-4">
                  <div
                    onClick={() => {
                      if (topResult.kind === 'Playlist') openPlaylistView(topResult.playlist);
                      else if (topResult.kind === 'Album')
                        handleOpenPlaylistOrAlbum({
                          id: topResult.album.id,
                          title: topResult.album.title,
                          creator: topResult.album.artist,
                          coverUrl: topResult.album.coverUrl,
                          trackCount: topResult.album.songCount || 8,
                          isAlbum: true,
                          year: topResult.album.year,
                          tracks: topResult.album.songs,
                        });
                      else if (topResult.kind === 'Artist')
                        openArtistView(topResult.artist.id, topResult.artist.name);
                      else if (topResult.kind === 'Track') playTrack(topResult.track, songs);
                    }}
                    className="flex items-center justify-between gap-3.5 cursor-pointer"
                  >
                    <div className="flex items-center gap-4 min-w-0 flex-1 overflow-hidden">
                      <MusicArtwork
                        src={topResult.coverUrl}
                        alt={topResult.title}
                        variant={topResult.kind === 'Artist' ? 'circle' : 'rounded'}
                        className="h-[78px] w-[78px] sm:h-[86px] sm:w-[86px] shrink-0"
                      />
                      <div className="min-w-0 flex-1 overflow-hidden">
                        <h3 className="font-metrolist-serif text-[19px] sm:text-[22px] font-bold text-white truncate">
                          {topResult.title}
                        </h3>
                        <p className="text-[13.5px] text-white/65 truncate mt-0.5">
                          {topResult.subtitle}
                        </p>
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        if (topResult.kind === 'Track')
                          setActionTarget({ kind: 'track', track: topResult.track });
                        else if (topResult.kind === 'Album')
                          setActionTarget({ kind: 'album', album: topResult.album });
                        else if (topResult.kind === 'Artist')
                          setActionTarget({ kind: 'artist', artist: topResult.artist });
                        else if (topResult.kind === 'Playlist')
                          setActionTarget({ kind: 'playlist', playlist: topResult.playlist });
                      }}
                      aria-label="Top result options"
                      className="h-10 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-white/75 shrink-0 outline-none"
                    >
                      <MoreVertical className="h-5 w-5" />
                    </button>
                  </div>

                  {/* Two Equal Action Pills: Play + Save */}
                  <div className="grid grid-cols-2 gap-3">
                    <button
                      type="button"
                      onClick={handleTopPlay}
                      style={{
                        backgroundColor: palette.accentContainer,
                        color: palette.onAccentContent,
                      }}
                      className="h-11 rounded-full text-sm font-bold flex items-center justify-center gap-2 transition-opacity hover:opacity-95 outline-none"
                    >
                      <Play className="h-4 w-4 fill-current" />
                      <span>Play</span>
                    </button>

                    <button
                      type="button"
                      onClick={handleTopSave}
                      style={{ backgroundColor: palette.tonalContainer }}
                      className="h-11 rounded-full text-sm font-semibold text-white flex items-center justify-center gap-2 transition-opacity hover:opacity-95 outline-none"
                    >
                      {isTopSaved ? (
                        <>
                          <Check className="h-4 w-4" />
                          <span>Saved</span>
                        </>
                      ) : (
                        <>
                          <ListPlus className="h-4 w-4" />
                          <span>Save</span>
                        </>
                      )}
                    </button>
                  </div>
                </div>
              </section>
            )}

            {/* Tracks List (compact top 5 in All mode, full list in Tracks mode) */}
            {(filterType === 'all' || filterType === 'songs') && songs.length > 0 && (
              <section className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <h2 className="font-metrolist-serif text-[23px] font-bold text-white">Tracks</h2>
                  {filterType === 'all' && songs.length > 5 && (
                    <button
                      type="button"
                      onClick={() => setFilterType('songs')}
                      className="h-7 px-3 rounded-full bg-[#16161B] border border-white/[0.08] text-xs font-semibold text-white/80 hover:text-white"
                    >
                      More
                    </button>
                  )}
                </div>
                <div className="space-y-0.5">
                  {(filterType === 'all' ? songs.slice(0, 5) : displayedSongs).map((track) => {
                    const isCurrent = currentTrack?.id === track.id;
                    return (
                      <div
                        key={track.id}
                        onClick={() =>
                          playTrack(track, displayedSongs, {
                            type: 'playlist',
                            label: `Search: ${query}`,
                          })
                        }
                        style={isCurrent ? { backgroundColor: palette.tonalContainer } : undefined}
                        className={`px-2 py-2 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                          isCurrent ? '' : 'hover:bg-white/[0.04]'
                        }`}
                      >
                        <div className="flex items-center gap-3.5 min-w-0 flex-1 overflow-hidden">
                          <div className="relative shrink-0">
                            <MusicArtwork
                              src={track.coverUrl}
                              alt={track.title}
                              variant="square"
                              className="h-[54px] w-[54px] rounded-xl"
                            />
                            {isCurrent && isPlaying && (
                              <div className="absolute inset-0 flex items-center justify-center bg-black/50 rounded-xl">
                                <EqualizerBars active color={palette.accentContainer} />
                              </div>
                            )}
                          </div>

                          <div className="min-w-0 flex-1 overflow-hidden">
                            <h4
                              style={isCurrent ? { color: palette.accentContainer } : undefined}
                              className="text-[15px] font-semibold text-white truncate"
                            >
                              {track.title}
                            </h4>
                            <p className="text-[12.5px] text-white/60 truncate mt-0.5">
                              {track.artist}
                              {track.plays
                                ? ` · ${track.plays}`
                                : track.durationFormatted
                                ? ` · ${track.durationFormatted}`
                                : ''}
                            </p>
                          </div>
                        </div>

                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setActionTarget({ kind: 'track', track });
                          }}
                          aria-label="Track options"
                          className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/70 shrink-0 outline-none"
                        >
                          <MoreVertical className="h-4.5 w-4.5" />
                        </button>
                      </div>
                    );
                  })}
                </div>
              </section>
            )}

            {/* Videos List (16:9 Metrolist thumbnails in All + Videos tabs) */}
            {(filterType === 'all' || filterType === 'videos') && videoTracks.length > 0 && (
              <section className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <h2 className="font-metrolist-serif text-[22px] font-bold text-white">Videos</h2>
                  {filterType === 'all' && videoTracks.length > 4 && (
                    <button
                      type="button"
                      onClick={() => setFilterType('videos')}
                      className="h-7 px-3 rounded-full bg-[#16161B] border border-white/[0.08] text-xs font-semibold text-white/80 hover:text-white"
                    >
                      More
                    </button>
                  )}
                </div>
                <div className="space-y-0.5">
                  {(filterType === 'all' ? videoTracks.slice(0, 4) : videoTracks).map((track) => {
                    const isCurrent = currentTrack?.id === track.id;
                    return (
                      <div
                        key={`vid-${track.id}`}
                        onClick={() =>
                          playTrack(track, videoTracks, {
                            type: 'playlist',
                            label: `Videos: ${query}`,
                          })
                        }
                        style={isCurrent ? { backgroundColor: palette.tonalContainer } : undefined}
                        className={`px-2 py-2 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                          isCurrent ? '' : 'hover:bg-white/[0.04]'
                        }`}
                      >
                        <div className="flex items-center gap-3.5 min-w-0 flex-1 overflow-hidden">
                          <MusicArtwork
                            src={track.coverUrl}
                            alt={track.title}
                            variant="rounded"
                            className="h-[48px] w-[84px] rounded-xl shrink-0"
                          />
                          <div className="min-w-0 flex-1 overflow-hidden">
                            <h4
                              style={isCurrent ? { color: palette.accentContainer } : undefined}
                              className="text-[15px] font-semibold text-white truncate"
                            >
                              {track.title}
                            </h4>
                            <p className="text-[12.5px] text-white/60 truncate mt-0.5">
                              {track.artist}
                              {track.durationFormatted ? ` · ${track.durationFormatted}` : ' · Video'}
                            </p>
                          </div>
                        </div>

                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setActionTarget({ kind: 'track', track });
                          }}
                          aria-label="Video options"
                          className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/70 shrink-0 outline-none"
                        >
                          <MoreVertical className="h-4.5 w-4.5" />
                        </button>
                      </div>
                    );
                  })}
                </div>
              </section>
            )}

            {/* Albums Vertical List */}
            {(filterType === 'all' || filterType === 'albums') && albums.length > 0 && (
              <section className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <h2 className="font-metrolist-serif text-[22px] font-bold text-white">Albums</h2>
                  {filterType === 'all' && albums.length > 4 && (
                    <button
                      type="button"
                      onClick={() => setFilterType('albums')}
                      className="h-7 px-3 rounded-full bg-[#16161B] border border-white/[0.08] text-xs font-semibold text-white/80 hover:text-white"
                    >
                      More
                    </button>
                  )}
                </div>
                <div className="space-y-0.5">
                  {(filterType === 'all' ? albums.slice(0, 4) : albums).map((alb) => (
                    <div
                      key={alb.id}
                      onClick={() =>
                        handleOpenPlaylistOrAlbum({
                          id: alb.id,
                          title: alb.title,
                          creator: alb.artist,
                          coverUrl: alb.coverUrl,
                          trackCount: alb.songCount || 8,
                          isAlbum: true,
                          year: alb.year,
                          tracks: alb.songs,
                        })
                      }
                      className="px-2 py-2 rounded-2xl hover:bg-white/[0.04] flex items-center justify-between gap-3 cursor-pointer transition-colors"
                    >
                      <div className="flex items-center gap-3.5 min-w-0 flex-1 overflow-hidden">
                        <MusicArtwork
                          src={alb.coverUrl}
                          alt={alb.title}
                          variant="rounded"
                          className="h-[54px] w-[54px] rounded-xl shrink-0"
                        />
                        <div className="min-w-0 flex-1 overflow-hidden">
                          <h4 className="text-[15px] font-semibold text-white truncate">
                            {alb.title}
                          </h4>
                          <p className="text-[12.5px] text-white/60 truncate mt-0.5">
                            Album · {alb.artist}
                            {alb.year ? ` · ${alb.year}` : ''}
                          </p>
                        </div>
                      </div>

                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setActionTarget({ kind: 'album', album: alb });
                        }}
                        aria-label="Album options"
                        className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/70 shrink-0 outline-none"
                      >
                        <MoreVertical className="h-4.5 w-4.5" />
                      </button>
                    </div>
                  ))}
                </div>
              </section>
            )}

            {/* Artists Vertical List */}
            {(filterType === 'all' || filterType === 'artists') && artists.length > 0 && (
              <section className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <h2 className="font-metrolist-serif text-[22px] font-bold text-white">Artists</h2>
                  {filterType === 'all' && artists.length > 4 && (
                    <button
                      type="button"
                      onClick={() => setFilterType('artists')}
                      className="h-7 px-3 rounded-full bg-[#16161B] border border-white/[0.08] text-xs font-semibold text-white/80 hover:text-white"
                    >
                      More
                    </button>
                  )}
                </div>
                <div className="space-y-0.5">
                  {(filterType === 'all' ? artists.slice(0, 4) : artists).map((art) => (
                    <div
                      key={art.id}
                      onClick={() => openArtistView(art.id, art.name)}
                      className="px-2 py-2 rounded-2xl hover:bg-white/[0.04] flex items-center justify-between gap-3 cursor-pointer transition-colors"
                    >
                      <div className="flex items-center gap-3.5 min-w-0 flex-1 overflow-hidden">
                        <MusicArtwork
                          src={art.imageUrl}
                          alt={art.name}
                          variant="circle"
                          className="h-[54px] w-[54px] shrink-0"
                        />
                        <div className="min-w-0 flex-1 overflow-hidden">
                          <h4 className="text-[15px] font-semibold text-white truncate">
                            {art.name}
                          </h4>
                          <p className="text-[12.5px] text-white/60 truncate mt-0.5">
                            Artist{art.followers ? ` · ${art.followers}` : ''}
                          </p>
                        </div>
                      </div>

                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setActionTarget({ kind: 'artist', artist: art });
                        }}
                        aria-label="Artist options"
                        className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/70 shrink-0 outline-none"
                      >
                        <MoreVertical className="h-4.5 w-4.5" />
                      </button>
                    </div>
                  ))}
                </div>
              </section>
            )}

            {/* Playlists Vertical List */}
            {(filterType === 'all' || filterType === 'playlists') && playlists.length > 0 && (
              <section className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <h2 className="font-metrolist-serif text-[22px] font-bold text-white">
                    Playlists
                  </h2>
                  {filterType === 'all' && playlists.length > 4 && (
                    <button
                      type="button"
                      onClick={() => setFilterType('playlists')}
                      className="h-7 px-3 rounded-full bg-[#16161B] border border-white/[0.08] text-xs font-semibold text-white/80 hover:text-white"
                    >
                      More
                    </button>
                  )}
                </div>
                <div className="space-y-0.5">
                  {(filterType === 'all' ? playlists.slice(0, 4) : playlists).map((pl) => (
                    <div
                      key={pl.id}
                      onClick={() => openPlaylistView(pl)}
                      className="px-2 py-2 rounded-2xl hover:bg-white/[0.04] flex items-center justify-between gap-3 cursor-pointer transition-colors"
                    >
                      <div className="flex items-center gap-3.5 min-w-0 flex-1 overflow-hidden">
                        <MusicArtwork
                          src={pl.coverUrl}
                          alt={pl.title}
                          variant="rounded"
                          className="h-[54px] w-[54px] rounded-xl shrink-0"
                        />
                        <div className="min-w-0 flex-1 overflow-hidden">
                          <h4 className="text-[15px] font-semibold text-white truncate">
                            {pl.title}
                          </h4>
                          <p className="text-[12.5px] text-white/60 truncate mt-0.5">
                            Playlist · {pl.creator}
                            {pl.trackCount ? ` · ${pl.trackCount} tracks` : ''}
                          </p>
                        </div>
                      </div>

                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setActionTarget({ kind: 'playlist', playlist: pl });
                        }}
                        aria-label="Playlist options"
                        className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/70 shrink-0 outline-none"
                      >
                        <MoreVertical className="h-4.5 w-4.5" />
                      </button>
                    </div>
                  ))}
                </div>
              </section>
            )}

            {!loading && !hasResults && (
              <div className="py-16 text-center text-white/55 space-y-2">
                <Disc className="h-10 w-10 text-white/30 mx-auto" />
                <p className="text-sm font-semibold text-white">No results found for "{query}"</p>
                <p className="text-xs text-white/50">Try another song title or artist name</p>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Unified Metrolist Search Quick Actions Bottom Sheet */}
      <AnimatePresence>
        {actionTarget && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setActionTarget(null)}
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
              <div className="w-10 h-1 rounded-full bg-white/25 mx-auto mb-2" />

              {actionTarget.kind === 'track' && (
                <>
                  <div className="flex items-center gap-3 pb-3 border-b border-white/10">
                    <MusicArtwork
                      src={actionTarget.track.coverUrl}
                      alt={actionTarget.track.title}
                      variant="square"
                      className="h-12 w-12 rounded-xl shrink-0"
                    />
                    <div className="min-w-0 flex-1 overflow-hidden">
                      <h4 className="font-metrolist-serif text-base font-bold text-white truncate">
                        {actionTarget.track.title}
                      </h4>
                      <p className="text-xs text-white/60 truncate">{actionTarget.track.artist}</p>
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={() => {
                      playNextInQueue(actionTarget.track);
                      setActionTarget(null);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <Forward className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Play next</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      addToQueue(actionTarget.track);
                      setActionTarget(null);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <ListPlus className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Add to queue</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      playTrack(actionTarget.track, undefined, {
                        type: 'radio',
                        label: `${actionTarget.track.title} Radio`,
                      });
                      setActionTarget(null);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <Radio className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Start radio</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      toggleLike(actionTarget.track);
                      setActionTarget(null);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <Heart
                      className={`h-4.5 w-4.5 ${
                        likedTrackIds.has(actionTarget.track.id) ? 'fill-rose-500 text-rose-500' : ''
                      }`}
                    />
                    <span>
                      {likedTrackIds.has(actionTarget.track.id)
                        ? 'Remove from Liked'
                        : 'Add to Liked'}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      const t = actionTarget.track;
                      setActionTarget(null);
                      openArtistView(t.artistId || `name:${t.artist}`, t.artist);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <UserRound className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Go to artist</span>
                  </button>
                </>
              )}

              {actionTarget.kind === 'album' && (
                <>
                  <div className="flex items-center gap-3 pb-3 border-b border-white/10">
                    <MusicArtwork
                      src={actionTarget.album.coverUrl}
                      alt={actionTarget.album.title}
                      variant="rounded"
                      className="h-12 w-12 rounded-xl shrink-0"
                    />
                    <div className="min-w-0 flex-1 overflow-hidden">
                      <h4 className="font-metrolist-serif text-base font-bold text-white truncate">
                        {actionTarget.album.title}
                      </h4>
                      <p className="text-xs text-white/60 truncate">{actionTarget.album.artist}</p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      void playAlbum(actionTarget.album.id);
                      setActionTarget(null);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <Play className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Play album</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      const alb = actionTarget.album;
                      setActionTarget(null);
                      handleOpenPlaylistOrAlbum({
                        id: alb.id,
                        title: alb.title,
                        creator: alb.artist,
                        coverUrl: alb.coverUrl,
                        trackCount: alb.songCount || 8,
                        isAlbum: true,
                        year: alb.year,
                        tracks: alb.songs,
                      });
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <Disc3 className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>View album</span>
                  </button>
                </>
              )}

              {actionTarget.kind === 'artist' && (
                <>
                  <div className="flex items-center gap-3 pb-3 border-b border-white/10">
                    <MusicArtwork
                      src={actionTarget.artist.imageUrl}
                      alt={actionTarget.artist.name}
                      variant="circle"
                      className="h-12 w-12 shrink-0"
                    />
                    <div className="min-w-0 flex-1 overflow-hidden">
                      <h4 className="font-metrolist-serif text-base font-bold text-white truncate">
                        {actionTarget.artist.name}
                      </h4>
                      <p className="text-xs text-white/60 truncate">Artist</p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      const art = actionTarget.artist;
                      setActionTarget(null);
                      openArtistView(art.id, art.name);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <UserRound className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Go to artist</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      toggleFollow(actionTarget.artist.id);
                      setActionTarget(null);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    {followedArtistIds.has(actionTarget.artist.id) ? (
                      <Check className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    ) : (
                      <Plus className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    )}
                    <span>
                      {followedArtistIds.has(actionTarget.artist.id)
                        ? 'Following artist'
                        : 'Follow artist'}
                    </span>
                  </button>
                </>
              )}

              {actionTarget.kind === 'playlist' && (
                <>
                  <div className="flex items-center gap-3 pb-3 border-b border-white/10">
                    <MusicArtwork
                      src={actionTarget.playlist.coverUrl}
                      alt={actionTarget.playlist.title}
                      variant="rounded"
                      className="h-12 w-12 rounded-xl shrink-0"
                    />
                    <div className="min-w-0 flex-1 overflow-hidden">
                      <h4 className="font-metrolist-serif text-base font-bold text-white truncate">
                        {actionTarget.playlist.title}
                      </h4>
                      <p className="text-xs text-white/60 truncate">
                        {actionTarget.playlist.creator}
                      </p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      const pl = actionTarget.playlist;
                      setActionTarget(null);
                      openPlaylistView(pl);
                    }}
                    className="w-full h-12 px-3 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <ListMusic className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Open playlist</span>
                  </button>
                </>
              )}
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
};
