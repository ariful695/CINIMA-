import React, { useEffect, useState, useRef, useMemo } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  ArrowLeft,
  ArrowUpDown,
  Play,
  Shuffle,
  Heart,
  MoreVertical,
  Plus,
  Check,
  Search,
  Loader2,
  SlidersHorizontal,
  Trash2,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { MusicPlaylist, MusicTrack, PlaybackContextInfo } from '../../types/music';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';

type SortMode = 'default' | 'title' | 'artist';

export const MusicPlaylistScreen: React.FC = () => {
  const {
    selectedPlaylist,
    setActiveMusicView,
    playTrack,
    currentTrack,
    isPlaying,
    likedTrackIds,
    toggleLike,
  } = useMusic();

  const [playlist, setPlaylist] = useState<MusicPlaylist | null>(selectedPlaylist);
  const [loading, setLoading] = useState(false);
  const [sortMode, setSortMode] = useState<SortMode>('default');
  const [showAddSheet, setShowAddSheet] = useState(false);
  const [pickerQuery, setPickerQuery] = useState('');
  const [pickerSongs, setPickerSongs] = useState<MusicTrack[]>([]);
  const [pickerLoading, setPickerLoading] = useState(false);
  const [addedIds, setAddedIds] = useState<Set<string>>(new Set());
  const [shuffleTapCount, setShuffleTapCount] = useState(0);
  const abortRef = useRef<AbortController | null>(null);
  const debounceRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const isEditableCustomPlaylist = useMemo(() => {
    if (!playlist) return false;
    const customs = musicService.getCustomPlaylists();
    return customs.some((p) => p.id === playlist.id);
  }, [playlist?.id]);

  useEffect(() => {
    if (!selectedPlaylist) return;

    if (selectedPlaylist.tracks && selectedPlaylist.tracks.length > 0) {
      setPlaylist(selectedPlaylist);
      return;
    }

    // Check custom playlists first
    const customs = musicService.getCustomPlaylists();
    const matchedCustom = customs.find((p) => p.id === selectedPlaylist.id);
    if (matchedCustom) {
      setPlaylist(matchedCustom);
      return;
    }

    let isMounted = true;
    setLoading(true);

    const isAlbumId = Boolean(
      selectedPlaylist.isAlbum ||
        selectedPlaylist.id.startsWith('itunes-alb-') ||
        selectedPlaylist.id.startsWith('audius-alb-') ||
        selectedPlaylist.id.startsWith('alb-')
    );

    const loadAsAlbum = () =>
      musicService
        .getAlbumDetails(selectedPlaylist.id, selectedPlaylist.title, selectedPlaylist.creator)
        .then((alb) => ({
          id: alb.id,
          title: alb.title,
          creator: alb.artist,
          coverUrl: alb.coverUrl,
          trackCount: alb.songs?.length || 0,
          tracks: alb.songs || [],
          isAlbum: true,
          year: alb.year,
        }));

    const loadPrimary = isAlbumId
      ? loadAsAlbum
      : () => musicService.getPlaylistDetails(selectedPlaylist.id);
    const loadFallback = isAlbumId
      ? () => musicService.getPlaylistDetails(selectedPlaylist.id)
      : loadAsAlbum;

    loadPrimary()
      .then((data) => {
        if (!isMounted) return;
        setPlaylist(data);
        setLoading(false);
      })
      .catch(() => {
        loadFallback()
          .then((data) => {
            if (!isMounted) return;
            setPlaylist(data);
            setLoading(false);
          })
          .catch((err) => {
            if (!isMounted) return;
            console.warn('Failed to load playlist/album tracks:', err);
            setLoading(false);
          });
      });

    return () => {
      isMounted = false;
    };
  }, [selectedPlaylist?.id]);

  // Load default picks when opening "Add to..." sheet
  useEffect(() => {
    if (!showAddSheet) return;
    if (pickerQuery.trim()) return;

    setPickerLoading(true);
    musicService
      .getTrending()
      .then((res) => {
        setPickerSongs(res.trendingSongs || []);
        setPickerLoading(false);
      })
      .catch(() => setPickerLoading(false));
  }, [showAddSheet, pickerQuery]);

  const handlePickerSearch = (val: string) => {
    setPickerQuery(val);
    if (debounceRef.current) clearTimeout(debounceRef.current);
    if (!val.trim()) return;

    debounceRef.current = setTimeout(() => {
      if (abortRef.current) abortRef.current.abort();
      const ctrl = new AbortController();
      abortRef.current = ctrl;
      setPickerLoading(true);

      musicService
        .search(val.trim(), 'songs', ctrl.signal)
        .then((res) => {
          setPickerSongs(res.songs || []);
          setPickerLoading(false);
        })
        .catch((err) => {
          if (err?.name !== 'AbortError') {
            setPickerLoading(false);
          }
        });
    }, 300);
  };

  const handleAddTrackToPlaylist = (track: MusicTrack) => {
    if (!playlist) return;

    if (isEditableCustomPlaylist) {
      const updated = musicService.addTrackToCustomPlaylist(playlist.id, track);
      if (updated) setPlaylist(updated);
    } else {
      const exists = playlist.tracks.some((t) => t.id === track.id);
      if (!exists) {
        setPlaylist({
          ...playlist,
          tracks: [track, ...playlist.tracks],
          trackCount: playlist.tracks.length + 1,
        });
      }
    }
    setAddedIds((prev) => new Set(prev).add(track.id));
  };

  const handleRemoveTrack = (trackId: string) => {
    if (!playlist) return;
    if (isEditableCustomPlaylist) {
      const updated = musicService.removeTrackFromCustomPlaylist(playlist.id, trackId);
      if (updated) setPlaylist(updated);
    } else {
      const next = playlist.tracks.filter((t) => t.id !== trackId);
      setPlaylist({ ...playlist, tracks: next, trackCount: next.length });
    }
  };

  const sortedTracks = useMemo(() => {
    if (!playlist?.tracks) return [];
    const list = [...playlist.tracks];
    if (sortMode === 'title') {
      return list.sort((a, b) => a.title.localeCompare(b.title));
    }
    if (sortMode === 'artist') {
      return list.sort((a, b) => a.artist.localeCompare(b.artist));
    }
    return list;
  }, [playlist?.tracks, sortMode]);

  const totalMinutes = useMemo(() => {
    const secs = sortedTracks.reduce((sum, t) => sum + (t.duration || 0), 0);
    return Math.max(1, Math.round(secs / 60));
  }, [sortedTracks]);

  const cycleSort = () => {
    setSortMode((prev) => (prev === 'default' ? 'title' : prev === 'title' ? 'artist' : 'default'));
  };

  const isAlbumContext = Boolean(
    playlist?.isAlbum ||
    playlist?.id?.startsWith('itunes-alb-') ||
    playlist?.id?.startsWith('audius-alb-') ||
    playlist?.id?.startsWith('alb-')
  );

  const contextInfo: PlaybackContextInfo = {
    type: isAlbumContext ? 'album' : 'playlist',
    label: playlist?.title || 'Catalog',
    albumId: isAlbumContext ? playlist?.id : undefined,
    playlistId: !isAlbumContext ? playlist?.id : undefined,
  };

  const handlePlayAll = () => {
    if (sortedTracks.length > 0) {
      playTrack(sortedTracks[0], sortedTracks, contextInfo);
    }
  };

  const handleShuffle = () => {
    if (sortedTracks.length > 0) {
      const shuffled = [...sortedTracks].sort(() => Math.random() - 0.5);
      playTrack(shuffled[0], shuffled, contextInfo);
    }
  };

  if (!playlist) {
    return (
      <div className="p-8 text-center text-slate-400">
        <p className="text-sm font-medium text-white">No playlist selected</p>
        <button
          type="button"
          onClick={() => setActiveMusicView('home')}
          className="mt-4 px-5 py-2.5 rounded-full bg-[#5842B8] text-white text-xs font-semibold"
        >
          Return Home
        </button>
      </div>
    );
  }

  const existingIds = new Set(playlist.tracks.map((t) => t.id));

  return (
    <div className="min-h-screen bg-[#100E14] pb-36 text-white">
      <div className="pt-5 px-5 sm:px-8 max-w-4xl mx-auto space-y-6">
        {/* Top Navigation Row matching Playlist screenshot */}
        <div className="flex items-center justify-between gap-3">
          <motion.button
            whileTap={{ scale: 0.92 }}
            type="button"
            onClick={() => setActiveMusicView('home')}
            aria-label="Back"
            className="h-11 w-11 rounded-full bg-[#24212B] hover:bg-[#312D3A] flex items-center justify-center text-white transition-colors"
          >
            <ArrowLeft className="h-5 w-5" />
          </motion.button>

          <div className="flex items-center gap-2">
            <motion.button
              whileTap={{ scale: 0.95 }}
              type="button"
              onClick={cycleSort}
              className="h-10 px-4 rounded-full bg-[#3E2F82] hover:bg-[#4B3A9A] text-[#E4DCFF] text-xs font-semibold flex items-center gap-2 transition-colors whitespace-nowrap shrink-0"
            >
              <ArrowUpDown className="h-3.5 w-3.5" />
              <span>{sortMode === 'default' ? 'Order' : sortMode === 'title' ? 'Title ↑' : 'Artist ↑'}</span>
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.92 }}
              type="button"
              onClick={() => setShowAddSheet(true)}
              aria-label="Add tunes to playlist"
              className="h-11 w-11 rounded-full bg-[#24212B] hover:bg-[#312D3A] flex items-center justify-center text-white transition-colors"
            >
              <Plus className="h-5 w-5" />
            </motion.button>
          </div>
        </div>

        {/* Large Editorial Playlist Title */}
        <motion.div
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          className="space-y-1 pt-2"
        >
          <h1 className="font-display text-3xl sm:text-4xl font-semibold text-white tracking-tight">
            {playlist.title}
          </h1>
          <p className="text-xs sm:text-sm text-slate-400">
            {playlist.creator}
          </p>
        </motion.div>

        {/* Equal Rounded-Square Action Buttons (Play All + Shuffle) */}
        <div className="grid grid-cols-2 gap-3">
          <motion.button
            whileHover={{ scale: 1.02 }}
            whileTap={{ scale: 0.94 }}
            transition={{ type: 'spring', stiffness: 420, damping: 20 }}
            type="button"
            onClick={handlePlayAll}
            disabled={sortedTracks.length === 0}
            className="h-13 rounded-2xl bg-[#BDB3EE] hover:bg-[#CCC4F4] disabled:opacity-50 text-[#1C1438] font-bold text-sm flex items-center justify-center gap-2 shadow-lg transition-colors whitespace-nowrap"
          >
            <Play className="h-4.5 w-4.5 fill-current" />
            <span>Play All</span>
          </motion.button>

          <motion.button
            whileHover={{ scale: 1.02 }}
            whileTap={{ scale: 0.94 }}
            transition={{ type: 'spring', stiffness: 420, damping: 20 }}
            type="button"
            onClick={() => {
              setShuffleTapCount((c) => c + 1);
              handleShuffle();
            }}
            disabled={sortedTracks.length === 0}
            className="h-13 rounded-2xl bg-[#25232C] hover:bg-[#312E3A] disabled:opacity-50 text-white font-semibold text-sm flex items-center justify-center gap-2 transition-colors whitespace-nowrap"
          >
            <motion.span
              key={shuffleTapCount}
              animate={shuffleTapCount > 0 ? { rotate: [0, -18, 12, 0], scale: [1, 1.2, 1] } : {}}
              transition={{ duration: 0.28 }}
              className="flex items-center justify-center"
            >
              <Shuffle className="h-4.5 w-4.5" />
            </motion.span>
            <span>Shuffle</span>
          </motion.button>
        </div>

        {/* Clean Unboxed Centered Metadata Line */}
        <div className="text-center text-sm font-semibold text-slate-300 tabular-nums py-1">
          {sortedTracks.length} {sortedTracks.length === 1 ? 'song' : 'songs'} · {totalMinutes} mins
        </div>

        {/* Tracklist */}
        {loading ? (
          <div className="py-16 flex flex-col items-center justify-center text-slate-400 gap-3">
            <Loader2 className="h-7 w-7 text-[#C9BEFF] animate-spin" />
            <p className="text-xs">Loading tracks...</p>
          </div>
        ) : sortedTracks.length === 0 ? (
          <div className="py-14 px-6 rounded-3xl bg-[#1B1921] text-center space-y-4">
            <p className="text-sm font-medium text-slate-300">
              This playlist is empty. Pick tunes to build your mix!
            </p>
            <button
              type="button"
              onClick={() => setShowAddSheet(true)}
              className="h-11 px-6 rounded-full bg-[#5842B8] hover:bg-[#664FD0] text-white text-xs font-bold inline-flex items-center gap-2 transition-colors"
            >
              <Plus className="h-4 w-4" />
              <span>Add Songs</span>
            </button>
          </div>
        ) : (
          <motion.div
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
            className="space-y-2.5"
          >
            {sortedTracks.map((track, i) => {
              const isCurrent = currentTrack?.id === track.id;
              const isLiked = likedTrackIds.has(track.id);

              return (
                <motion.div
                  key={`${track.id}-${i}`}
                  whileTap={{ scale: 0.985 }}
                  onClick={() => playTrack(track, sortedTracks, contextInfo)}
                  className={`perf-row p-3 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                    isCurrent
                      ? 'bg-[#2A243D] ring-1 ring-[#C9BEFF]/40'
                      : 'bg-[#1B1921] hover:bg-[#24212B]'
                  }`}
                >
                  <div className="flex items-center gap-3.5 min-w-0 flex-1">
                    <div className="relative shrink-0">
                      <MusicArtwork
                        src={track.coverUrl}
                        alt={track.title}
                        variant="scallop"
                        className="h-13 w-13"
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
                      <p className="text-xs text-slate-300 truncate mt-0.5">{track.artist}</p>
                      <p className="text-[11px] text-slate-400 truncate">{track.album}</p>
                    </div>
                  </div>

                  <div className="flex items-center gap-2 shrink-0">
                    <span className="text-xs font-mono-tabular text-slate-400">
                      {track.durationFormatted}
                    </span>

                    <motion.button
                      whileTap={{ scale: 0.82 }}
                      transition={{ type: 'spring', stiffness: 450, damping: 18 }}
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        toggleLike(track);
                      }}
                      aria-label={isLiked ? 'Unlike' : 'Like'}
                      className="h-10 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-slate-400 hover:text-white transition-colors"
                    >
                      <motion.span
                        animate={isLiked ? { scale: [1, 1.32, 0.94, 1] } : { scale: 1 }}
                        transition={{ duration: 0.28 }}
                        className="flex items-center justify-center"
                      >
                        <Heart
                          className={`h-4 w-4 transition-colors ${
                            isLiked ? 'fill-rose-500 text-rose-500' : ''
                          }`}
                        />
                      </motion.span>
                    </motion.button>

                    {isEditableCustomPlaylist ? (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          handleRemoveTrack(track.id);
                        }}
                        aria-label="Remove from playlist"
                        className="h-10 w-10 rounded-full bg-[#272430] hover:bg-rose-500/20 text-slate-300 hover:text-rose-400 flex items-center justify-center transition-colors"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setShowAddSheet(true);
                        }}
                        aria-label="More options"
                        className="h-10 w-10 rounded-full bg-[#272430] hover:bg-[#322E3D] text-slate-300 flex items-center justify-center transition-colors"
                      >
                        <MoreVertical className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                </motion.div>
              );
            })}
          </motion.div>
        )}
      </div>

      {/* Animated Slide-Up "Add to Playlist" Bottom Sheet matching Playlist_a3c5ed7e.png */}
      <AnimatePresence>
        {showAddSheet && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setShowAddSheet(false)}
            className="fixed inset-0 z-50 bg-black/80 flex items-end justify-center"
          >
            <motion.div
              initial={{ y: '100%' }}
              animate={{ y: 0 }}
              exit={{ y: '100%' }}
              transition={{ type: 'spring', stiffness: 320, damping: 32 }}
              onClick={(e) => e.stopPropagation()}
              className="w-full max-w-xl max-h-[78vh] rounded-t-[28px] bg-[#1B1921] border-t border-white/10 shadow-2xl flex flex-col overflow-hidden"
            >
              {/* Drag Handle */}
              <div className="pt-3 pb-2 flex justify-center">
                <button
                  type="button"
                  onClick={() => setShowAddSheet(false)}
                  aria-label="Close sheet"
                  className="w-10 h-1 rounded-full bg-[#B8AEEC]"
                />
              </div>

              <div className="px-5 pb-4 space-y-4">
                <h2 className="font-display text-xl font-bold text-center text-white">
                  Add to {playlist.title}
                </h2>

                {/* Pick a tune search bar */}
                <div className="flex items-center gap-2.5">
                  <div className="flex-1 h-12 rounded-full bg-[#27252E] px-4 flex items-center gap-3 focus-within:ring-2 focus-within:ring-[#5842B8]">
                    <Search className="h-4.5 w-4.5 text-slate-400 shrink-0" />
                    <input
                      type="text"
                      value={pickerQuery}
                      onChange={(e) => handlePickerSearch(e.target.value)}
                      placeholder="Pick a tune..."
                      className="w-full bg-transparent text-sm text-white placeholder-slate-400 focus:outline-none"
                    />
                    {pickerLoading && (
                      <Loader2 className="h-4 w-4 text-[#C9BEFF] animate-spin shrink-0" />
                    )}
                  </div>

                  <button
                    type="button"
                    onClick={() => {
                      setPickerQuery('');
                    }}
                    aria-label="Reset picks"
                    className="h-12 w-12 rounded-full bg-[#27252E] hover:bg-[#322F3A] flex items-center justify-center text-slate-300 shrink-0 transition-colors"
                  >
                    <SlidersHorizontal className="h-4.5 w-4.5" />
                  </button>
                </div>
              </div>

              {/* Scrollable Tune Results */}
              <div className="flex-1 overflow-y-auto px-5 pb-8 space-y-2.5">
                {pickerSongs.map((song) => {
                  const alreadyAdded = existingIds.has(song.id) || addedIds.has(song.id);
                  return (
                    <div
                      key={song.id}
                      className="p-2.5 rounded-2xl bg-[#23202B] flex items-center justify-between gap-3"
                    >
                      <div
                        onClick={() => playTrack(song, pickerSongs)}
                        className="flex items-center gap-3 min-w-0 flex-1 cursor-pointer"
                      >
                        <MusicArtwork
                          src={song.coverUrl}
                          alt={song.title}
                          variant="rounded"
                          className="h-12 w-12 shrink-0"
                        />
                        <div className="min-w-0">
                          <h4 className="text-sm font-semibold text-white truncate">
                            {song.title}
                          </h4>
                          <p className="text-xs text-slate-400 truncate mt-0.5">
                            {song.artist} · {song.album}
                          </p>
                        </div>
                      </div>

                      <motion.button
                        whileTap={{ scale: 0.85 }}
                        type="button"
                        onClick={() => handleAddTrackToPlaylist(song)}
                        aria-label={alreadyAdded ? 'Added' : 'Add song'}
                        className={`h-10 w-10 rounded-full flex items-center justify-center shrink-0 transition-colors ${
                          alreadyAdded
                            ? 'bg-emerald-600 text-white'
                            : 'bg-[#5842B8] hover:bg-[#6A51D4] text-white'
                        }`}
                      >
                        {alreadyAdded ? (
                          <Check className="h-5 w-5" />
                        ) : (
                          <Plus className="h-5 w-5" />
                        )}
                      </motion.button>
                    </div>
                  );
                })}
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
};
