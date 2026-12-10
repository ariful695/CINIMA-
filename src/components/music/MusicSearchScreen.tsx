import React, { useState, useEffect, useRef } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  Search,
  X,
  Heart,
  Loader2,
  Disc,
  RefreshCw,
  Play,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { MusicTrack, MusicAlbum, MusicArtist, MusicPlaylist } from '../../types/music';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';

export const MusicSearchScreen: React.FC = () => {
  const {
    activeGenreQuery,
    playTrack,
    currentTrack,
    isPlaying,
    likedTrackIds,
    toggleLike,
    openArtistView,
    openPlaylistView,
    playAlbum,
  } = useMusic();

  const [query, setQuery] = useState(activeGenreQuery || '');
  const [filterType, setFilterType] = useState<'all' | 'songs' | 'albums' | 'artists' | 'playlists'>('all');
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [songs, setSongs] = useState<MusicTrack[]>([]);
  const [albums, setAlbums] = useState<MusicAlbum[]>([]);
  const [artists, setArtists] = useState<MusicArtist[]>([]);
  const [playlists, setPlaylists] = useState<MusicPlaylist[]>([]);

  const debounceTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const abortControllerRef = useRef<AbortController | null>(null);

  const trendingTags = [
    'Shape of You',
    'Espresso',
    'Linger',
    'Sabrina Carpenter',
    'Ed Sheeran',
    'Arijit Singh',
    'The Weeknd',
    'Taylor Swift',
    'Billie Eilish',
    'The Cranberries',
    'Diljit Dosanjh',
    'Kendrick Lamar',
  ];

  const genres = [
    { name: 'Pop Hits', color: 'from-[#4E3B9C] to-[#271F4F]', query: 'Sabrina Carpenter Espresso' },
    { name: 'Bollywood', color: 'from-[#8C3752] to-[#3B1825]', query: 'Arijit Singh' },
    { name: 'Hip-Hop', color: 'from-[#2E6942] to-[#132E1C]', query: 'Kendrick Lamar' },
    { name: 'Lo-Fi Chill', color: 'from-[#3B4B96] to-[#1A2145]', query: 'Lofi Chill Beats' },
    { name: 'Punjabi', color: 'from-[#8F5328] to-[#3D2210]', query: 'Diljit Dosanjh' },
    { name: 'Alt & Rock', color: 'from-[#7A357A] to-[#331636]', query: 'The Cranberries' },
    { name: 'R&B / Soul', color: 'from-[#286B7D] to-[#122F38]', query: 'The Weeknd' },
    { name: 'Indie', color: 'from-[#2B6E60] to-[#13332C]', query: 'The 1975' },
  ];

  const popularArtistsList = [
    {
      id: 'itunes-art-390647681',
      name: 'Sabrina Carpenter',
      img: 'https://is1-ssl.mzstatic.com/image/thumb/Music221/v4/a1/1c/ca/a11ccab6-7d4c-e041-d028-998bcebeb709/24UMGIM61704.rgb.jpg/600x600bb.jpg',
    },
    {
      id: '459320',
      name: 'Arijit Singh',
      img: 'https://c.saavncdn.com/artists/Arijit_Singh_004_20241118063717_500x500.jpg',
    },
    {
      id: 'itunes-art-479756766',
      name: 'The Weeknd',
      img: 'https://c.saavncdn.com/artists/The_Weeknd_500x500.jpg',
    },
    {
      id: 'itunes-art-183313439',
      name: 'Ed Sheeran',
      img: 'https://c.saavncdn.com/artists/Ed_Sheeran_500x500.jpg',
    },
    {
      id: 'itunes-art-159260351',
      name: 'Taylor Swift',
      img: 'https://c.saavncdn.com/artists/Taylor_Swift_004_20230623063529_500x500.jpg',
    },
    {
      id: 'itunes-art-1065981054',
      name: 'Billie Eilish',
      img: 'https://c.saavncdn.com/artists/Billie_Eilish_500x500.jpg',
    },
  ];

  const performSearch = (
    q: string,
    type: 'all' | 'songs' | 'albums' | 'artists' | 'playlists'
  ) => {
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

    musicService
      .search(q.trim(), type, controller.signal)
      .then((res) => {
        if (controller.signal.aborted) return;
        setSongs(res.songs || []);
        setAlbums(res.albums || []);
        setArtists(res.artists || []);
        setPlaylists(res.playlists || []);
        setLoading(false);
      })
      .catch((err) => {
        if (err?.name === 'AbortError') return;
        console.warn('Search failed:', err);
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
    }, 280);
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (debounceTimerRef.current) clearTimeout(debounceTimerRef.current);
    performSearch(query, filterType);
  };

  const handleTagClick = (tag: string) => {
    setQuery(tag);
    performSearch(tag, filterType);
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

  const hasResults =
    songs.length > 0 || albums.length > 0 || artists.length > 0 || playlists.length > 0;

  return (
    <div className="min-h-screen bg-[#100E14] pb-36 pt-5 px-4 sm:px-6">
      <div className="max-w-5xl mx-auto text-white space-y-6">
        {/* Heading */}
        <div className="flex items-center justify-between">
          <h1 className="font-display text-2xl sm:text-3xl font-semibold text-white tracking-tight">
            Search
          </h1>
        </div>

        {/* Material You Pill Search Bar */}
        <form onSubmit={handleSubmit} className="relative">
          <div className="h-14 w-full rounded-full bg-[#1D1B22] border border-white/10 flex items-center px-5 gap-3 focus-within:border-[#C9BEFF]/60 focus-within:bg-[#24212B] transition-colors shadow-lg">
            <Search className="h-5 w-5 text-[#C9BEFF] shrink-0" />
            <input
              type="text"
              value={query}
              onChange={(e) => handleInputChange(e.target.value)}
              placeholder="Pick a tune, artist, or album..."
              className="w-full bg-transparent text-sm sm:text-base text-white placeholder-slate-400 focus:outline-none"
            />
            {loading && <Loader2 className="h-5 w-5 text-[#C9BEFF] animate-spin shrink-0" />}
            {query && !loading && (
              <button
                type="button"
                onClick={handleClear}
                aria-label="Clear search"
                className="h-9 w-9 rounded-full bg-white/10 hover:bg-white/20 flex items-center justify-center text-slate-200 shrink-0 transition-colors"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </div>
        </form>

        {/* Segmented Filter Tabs */}
        <div className="flex items-center gap-2 overflow-x-auto pb-1 no-scrollbar">
          {(['all', 'songs', 'albums', 'artists', 'playlists'] as const).map((tab) => {
            const active = filterType === tab;
            return (
              <motion.button
                key={tab}
                whileTap={{ scale: 0.94 }}
                type="button"
                onClick={() => {
                  setFilterType(tab);
                  if (query.trim()) performSearch(query, tab);
                }}
                className={`relative h-10 px-5 rounded-full text-xs font-semibold capitalize transition-colors whitespace-nowrap shrink-0 ${
                  active ? 'text-white' : 'bg-[#1D1B22] text-slate-300 hover:text-white hover:bg-[#272430]'
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="searchFilterPill"
                    transition={{ type: 'spring', stiffness: 420, damping: 28 }}
                    className="absolute inset-0 rounded-full bg-[#5842B8] shadow-md"
                  />
                )}
                <span className="relative z-10">{tab}</span>
              </motion.button>
            );
          })}
        </div>

        {/* If No Query: Quick Picks, Popular Artists, Browse Genres */}
        <AnimatePresence mode="wait">
        {!query.trim() && (
          <motion.div
            key="search-discover"
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -8 }}
            transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
            className="space-y-8 pt-2"
          >
            {/* Quick Searches */}
            <div className="space-y-3">
              <h2 className="font-display text-base font-semibold text-slate-200">
                Quick Picks
              </h2>
              <div className="flex flex-wrap gap-2">
                {trendingTags.map((tag) => (
                  <motion.button
                    key={tag}
                    whileTap={{ scale: 0.94 }}
                    type="button"
                    onClick={() => handleTagClick(tag)}
                    className="h-10 px-4 rounded-full bg-[#1D1B22] hover:bg-[#3E2F82] text-xs font-medium text-slate-200 hover:text-white transition-colors whitespace-nowrap"
                  >
                    {tag}
                  </motion.button>
                ))}
              </div>
            </div>

            {/* Popular Artists */}
            <div className="space-y-3">
              <h2 className="font-display text-lg font-semibold text-white">Popular Artists</h2>
              <div className="grid grid-cols-3 sm:grid-cols-6 gap-3">
                {popularArtistsList.map((art) => (
                  <motion.div
                    key={art.id}
                    whileTap={{ scale: 0.95 }}
                    onClick={() => openArtistView(art.id, art.name)}
                    className="p-3 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer text-center transition-colors"
                  >
                    <MusicArtwork
                      src={art.img}
                      alt={art.name}
                      variant="scallop"
                      className="h-18 w-18 sm:h-20 sm:w-20 mx-auto mb-2"
                    />
                    <h4 className="text-xs font-semibold text-white truncate">{art.name}</h4>
                    <p className="text-[11px] text-slate-400 mt-0.5">Artist</p>
                  </motion.div>
                ))}
              </div>
            </div>

            {/* Music Genres Cards */}
            <div className="space-y-3">
              <h2 className="font-display text-lg font-semibold text-white">Browse Genres</h2>
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
                {genres.map((g) => (
                  <motion.div
                    key={g.name}
                    whileHover={{ y: -2 }}
                    whileTap={{ scale: 0.96 }}
                    onClick={() => handleTagClick(g.query)}
                    className={`relative h-24 rounded-2xl bg-gradient-to-br ${g.color} p-4 flex flex-col justify-between overflow-hidden shadow-lg cursor-pointer`}
                  >
                    <span className="text-base font-bold text-white tracking-tight">{g.name}</span>
                    <span className="text-[11px] text-white/80 font-medium">Explore →</span>
                  </motion.div>
                ))}
              </div>
            </div>
          </motion.div>
        )}

        {/* Error state */}
        {errorMsg && (
          <motion.div
            key="search-error"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            className="p-6 rounded-2xl bg-[#1D1B22] text-center space-y-3"
          >
            <p className="text-sm text-rose-300 font-medium">{errorMsg}</p>
            <button
              type="button"
              onClick={() => performSearch(query, filterType)}
              className="h-10 px-5 rounded-full bg-[#5842B8] text-white text-xs font-semibold inline-flex items-center gap-2"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span>Retry Search</span>
            </button>
          </motion.div>
        )}

        {/* Search Results */}
        {query.trim() && !errorMsg && (
          <motion.div
            key={`search-results-${filterType}`}
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -6 }}
            transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
            className="space-y-8"
          >
            {/* Songs List */}
            {(filterType === 'all' || filterType === 'songs') && songs.length > 0 && (
              <section className="space-y-3">
                <h2 className="font-display text-base font-semibold text-[#DFD7FF]">
                  Songs · {songs.length}
                </h2>
                <div className="space-y-2">
                  {songs.map((track, i) => {
                    const isLiked = likedTrackIds.has(track.id);
                    const isCurrent = currentTrack?.id === track.id;

                    return (
                      <motion.div
                        key={track.id}
                        whileTap={{ scale: 0.985 }}
                        onClick={() =>
                          playTrack(track, songs, {
                            type: 'playlist',
                            label: `Search: ${query}`,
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
                            <h4
                              className={`text-sm font-semibold truncate ${
                                isCurrent ? 'text-[#DFD7FF]' : 'text-white'
                              }`}
                            >
                              {track.title}
                            </h4>
                            <div className="flex items-center gap-1.5 text-xs text-slate-400 mt-0.5 truncate">
                              <span className="truncate">{track.artist}</span>
                              {track.album && (
                                <>
                                  <span aria-hidden="true">·</span>
                                  <span className="truncate">{track.album}</span>
                                </>
                              )}
                              {track.genre && (
                                <span className="text-[10px] px-1.5 py-0.2 rounded bg-white/5 text-[#C9BEFF] shrink-0">
                                  {track.genre}
                                </span>
                              )}
                            </div>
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
                              className={`h-4 w-4 ${isLiked ? 'fill-rose-500 text-rose-500' : ''}`}
                            />
                          </button>
                          <span className="text-xs font-mono-tabular text-slate-400">
                            {track.durationFormatted}
                          </span>
                        </div>
                      </motion.div>
                    );
                  })}
                </div>
              </section>
            )}

            {/* Albums */}
            {(filterType === 'all' || filterType === 'albums') && albums.length > 0 && (
              <section className="space-y-3">
                <h2 className="font-display text-base font-semibold text-[#DFD7FF]">
                  Albums · {albums.length}
                </h2>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
                  {albums.map((alb) => (
                    <motion.div
                      key={alb.id}
                      whileTap={{ scale: 0.96 }}
                      onClick={() =>
                        openPlaylistView({
                          id: alb.id,
                          title: alb.title,
                          creator: alb.artist,
                          coverUrl: alb.coverUrl,
                          trackCount: alb.songCount || 8,
                          tracks: [],
                          isAlbum: true,
                          year: alb.year,
                        })
                      }
                      className="p-3 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors group"
                    >
                      <div className="relative mb-2.5">
                        <MusicArtwork
                          src={alb.coverUrl}
                          alt={alb.title}
                          variant="rounded"
                          className="w-full aspect-square"
                        />
                        <motion.button
                          whileHover={{ scale: 1.1 }}
                          whileTap={{ scale: 0.9 }}
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            playAlbum(alb.id);
                          }}
                          aria-label={`Play album ${alb.title}`}
                          className="absolute bottom-2 right-2 h-9 w-9 rounded-full bg-[#5842B8] hover:bg-[#664FD0] text-white shadow-xl flex items-center justify-center opacity-90 sm:opacity-0 group-hover:opacity-100 transition-all duration-150"
                        >
                          <Play className="h-4 w-4 fill-current translate-x-0.5" />
                        </motion.button>
                      </div>
                      <h4 className="text-xs font-semibold text-white truncate">{alb.title}</h4>
                      <p className="text-[11px] text-slate-400 truncate mt-0.5">{alb.artist}</p>
                    </motion.div>
                  ))}
                </div>
              </section>
            )}

            {/* Artists */}
            {(filterType === 'all' || filterType === 'artists') && artists.length > 0 && (
              <section className="space-y-3">
                <h2 className="font-display text-base font-semibold text-[#DFD7FF]">
                  Artists · {artists.length}
                </h2>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
                  {artists.map((art) => (
                    <motion.div
                      key={art.id}
                      whileTap={{ scale: 0.96 }}
                      onClick={() => openArtistView(art.id, art.name)}
                      className="p-3.5 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer text-center transition-colors"
                    >
                      <MusicArtwork
                        src={art.imageUrl}
                        alt={art.name}
                        variant="scallop"
                        className="h-18 w-18 mx-auto mb-2.5"
                      />
                      <h4 className="text-xs font-semibold text-white truncate">{art.name}</h4>
                      <p className="text-[11px] text-slate-400 mt-0.5">{art.followers}</p>
                    </motion.div>
                  ))}
                </div>
              </section>
            )}

            {/* Playlists */}
            {(filterType === 'all' || filterType === 'playlists') && playlists.length > 0 && (
              <section className="space-y-3">
                <h2 className="font-display text-base font-semibold text-[#DFD7FF]">
                  Playlists · {playlists.length}
                </h2>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
                  {playlists.map((pl) => (
                    <motion.div
                      key={pl.id}
                      whileTap={{ scale: 0.96 }}
                      onClick={() => openPlaylistView(pl)}
                      className="p-3 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors"
                    >
                      <MusicArtwork
                        src={pl.coverUrl}
                        alt={pl.title}
                        variant="rounded"
                        className="w-full aspect-square mb-2.5"
                      />
                      <h4 className="text-xs font-semibold text-white truncate">{pl.title}</h4>
                      <p className="text-[11px] text-slate-400 truncate mt-0.5">{pl.creator}</p>
                    </motion.div>
                  ))}
                </div>
              </section>
            )}

            {!loading && !hasResults && (
              <div className="py-16 text-center text-slate-400 space-y-2">
                <Disc className="h-10 w-10 text-slate-600 mx-auto" />
                <p className="text-sm font-semibold text-white">No results found for "{query}"</p>
                <p className="text-xs text-slate-400">Try searching a track title or artist name</p>
              </div>
            )}
          </motion.div>
        )}
        </AnimatePresence>
      </div>
    </div>
  );
};
