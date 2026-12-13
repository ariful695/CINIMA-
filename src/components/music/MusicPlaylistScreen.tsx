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
import { useMetrolistPalette } from '../../utils/metrolistPalette';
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
  const abortRef = useRef<AbortController | null>(null);
  const debounceRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const coverSeed =
    playlist?.coverUrl || playlist?.tracks?.[0]?.coverUrl || currentTrack?.coverUrl;
  const palette = useMetrolistPalette(coverSeed);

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
          .catch(() => {
            if (!isMounted) return;
            setLoading(false);
          });
      });

    return () => {
      isMounted = false;
    };
  }, [selectedPlaylist?.id]);

  useEffect(() => {
    if (!showAddSheet || pickerQuery.trim()) return;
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
          if (err?.name !== 'AbortError') setPickerLoading(false);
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
    if (sortMode === 'title') return list.sort((a, b) => a.title.localeCompare(b.title));
    if (sortMode === 'artist') return list.sort((a, b) => a.artist.localeCompare(b.artist));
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
      <div className="min-h-screen bg-black p-8 text-center text-white/60">
        <p className="text-sm font-medium text-white">No playlist selected</p>
        <button
          type="button"
          onClick={() => setActiveMusicView('home')}
          style={{
            backgroundColor: palette.accentContainer,
            color: palette.onAccentContent,
          }}
          className="mt-4 px-5 py-2.5 rounded-full text-xs font-bold"
        >
          Return Home
        </button>
      </div>
    );
  }

  const existingIds = new Set(playlist.tracks.map((t) => t.id));

  return (
    <div className="min-h-screen bg-black pb-36 text-white">
      {/* Dynamic Artwork Gradient Header melting into Pure Black */}
      <div
        style={{
          background: `linear-gradient(180deg, ${palette.gradientTop} 0%, ${palette.gradientMid} 55%, #000000 100%)`,
        }}
        className="pt-4 pb-6 px-4 sm:px-6 transition-colors duration-500"
      >
        <div className="max-w-4xl mx-auto space-y-5">
          <div className="flex items-center justify-between gap-3">
            <button
              type="button"
              onClick={() => setActiveMusicView('home')}
              aria-label="Back"
              style={{ backgroundColor: palette.tonalContainer }}
              className="h-11 w-11 rounded-full flex items-center justify-center text-white outline-none"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={cycleSort}
                style={{ backgroundColor: palette.tonalContainer }}
                className="h-10 px-4 rounded-full text-xs font-semibold text-white flex items-center gap-2 whitespace-nowrap outline-none"
              >
                <ArrowUpDown className="h-3.5 w-3.5" />
                <span>
                  {sortMode === 'default' ? 'Order' : sortMode === 'title' ? 'Title ↑' : 'Artist ↑'}
                </span>
              </button>

              <button
                type="button"
                onClick={() => setShowAddSheet(true)}
                aria-label="Add tracks"
                style={{ backgroundColor: palette.tonalContainer }}
                className="h-11 w-11 rounded-full flex items-center justify-center text-white outline-none"
              >
                <Plus className="h-5 w-5" />
              </button>
            </div>
          </div>

          <div className="flex flex-col items-center text-center space-y-3.5 pt-1">
            <MusicArtwork
              src={playlist.coverUrl || playlist.tracks[0]?.coverUrl}
              alt={playlist.title}
              variant="rounded"
              className="h-44 w-44 sm:h-48 sm:w-48 rounded-2xl shadow-2xl"
              iconClassName="h-14 w-14"
            />
            <div className="space-y-1 max-w-xl">
              <h1 className="font-metrolist-serif text-2xl sm:text-3xl font-bold text-white tracking-tight">
                {playlist.title}
              </h1>
              <p className="text-xs sm:text-sm text-white/70">
                {playlist.creator}
                {playlist.year ? ` · ${playlist.year}` : ''}
                {` · ${sortedTracks.length} ${sortedTracks.length === 1 ? 'song' : 'songs'} · ${totalMinutes} mins`}
              </p>
            </div>

            <div className="grid grid-cols-2 gap-3 w-full max-w-sm pt-1">
              <button
                type="button"
                onClick={handlePlayAll}
                disabled={sortedTracks.length === 0}
                style={{
                  backgroundColor: palette.accentContainer,
                  color: palette.onAccentContent,
                }}
                className="h-12 rounded-full disabled:opacity-50 font-bold text-sm flex items-center justify-center gap-2 shadow-lg outline-none"
              >
                <Play className="h-4 w-4 fill-current" />
                <span>Play</span>
              </button>

              <button
                type="button"
                onClick={handleShuffle}
                disabled={sortedTracks.length === 0}
                style={{ backgroundColor: palette.tonalContainer }}
                className="h-12 rounded-full disabled:opacity-50 text-white font-semibold text-sm flex items-center justify-center gap-2 outline-none"
              >
                <Shuffle className="h-4 w-4" />
                <span>Shuffle</span>
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* Tracklist on Pure Black */}
      <div className="px-4 sm:px-6 max-w-4xl mx-auto">
        {loading ? (
          <div className="py-16 flex flex-col items-center justify-center text-white/55 gap-3">
            <Loader2 className="h-7 w-7 animate-spin" style={{ color: palette.accentContainer }} />
            <p className="text-xs">Loading tracks...</p>
          </div>
        ) : sortedTracks.length === 0 ? (
          <div className="py-14 px-6 rounded-3xl bg-[#121216] text-center space-y-4">
            <p className="text-sm font-medium text-white/75">
              This playlist is empty. Add songs to start listening.
            </p>
            <button
              type="button"
              onClick={() => setShowAddSheet(true)}
              style={{
                backgroundColor: palette.accentContainer,
                color: palette.onAccentContent,
              }}
              className="h-11 px-6 rounded-full text-xs font-bold inline-flex items-center gap-2"
            >
              <Plus className="h-4 w-4" />
              <span>Add Songs</span>
            </button>
          </div>
        ) : (
          <div className="space-y-1.5">
            {sortedTracks.map((track, i) => {
              const isCurrent = currentTrack?.id === track.id;
              const isLiked = likedTrackIds.has(track.id);

              return (
                <div
                  key={`${track.id}-${i}`}
                  onClick={() => playTrack(track, sortedTracks, contextInfo)}
                  style={isCurrent ? { backgroundColor: palette.tonalContainer } : undefined}
                  className={`p-2.5 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                    isCurrent ? 'border border-white/15' : 'hover:bg-[#121217]'
                  }`}
                >
                  <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                    <span className="text-xs font-mono-tabular text-white/45 w-6 text-center shrink-0">
                      {i + 1}
                    </span>

                    <div className="relative shrink-0">
                      <MusicArtwork
                        src={track.coverUrl}
                        alt={track.title}
                        variant="square"
                        className="h-12 w-12 rounded-xl"
                      />
                      {isCurrent && isPlaying && (
                        <div className="absolute inset-0 flex items-center justify-center bg-black/50 rounded-xl">
                          <EqualizerBars active color={palette.accentContainer} />
                        </div>
                      )}
                    </div>

                    <div className="min-w-0 flex-1 overflow-hidden">
                      <h3 className="text-sm font-semibold text-white truncate">{track.title}</h3>
                      <p className="text-xs text-white/60 truncate mt-0.5">{track.artist}</p>
                    </div>
                  </div>

                  <div className="flex items-center gap-1.5 shrink-0">
                    <span className="text-xs font-mono-tabular text-white/50">
                      {track.durationFormatted}
                    </span>

                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        toggleLike(track);
                      }}
                      aria-label={isLiked ? 'Unlike' : 'Like'}
                      className="h-10 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-white/60"
                    >
                      <Heart
                        className={`h-4 w-4 ${isLiked ? 'fill-rose-500 text-rose-500' : ''}`}
                      />
                    </button>

                    {isEditableCustomPlaylist ? (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          handleRemoveTrack(track.id);
                        }}
                        aria-label="Remove from playlist"
                        className="h-10 w-10 rounded-full hover:bg-rose-500/20 text-white/60 hover:text-rose-400 flex items-center justify-center"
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
                        className="h-10 w-10 rounded-full hover:bg-white/10 text-white/60 flex items-center justify-center"
                      >
                        <MoreVertical className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Add Tracks Bottom Sheet */}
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
              className="w-full max-w-xl max-h-[78vh] rounded-t-[28px] bg-[#121216] border-t border-white/10 shadow-2xl flex flex-col overflow-hidden"
            >
              <div className="pt-3 pb-2 flex justify-center">
                <button
                  type="button"
                  onClick={() => setShowAddSheet(false)}
                  aria-label="Close sheet"
                  className="w-10 h-1 rounded-full bg-white/30"
                />
              </div>

              <div className="px-5 pb-4 space-y-4">
                <h2 className="font-metrolist-serif text-xl font-bold text-center text-white">
                  Add to {playlist.title}
                </h2>

                <div className="flex items-center gap-2.5">
                  <div className="flex-1 h-12 rounded-full bg-[#1B1B22] px-4 flex items-center gap-3">
                    <Search className="h-4.5 w-4.5 text-white/50 shrink-0" />
                    <input
                      type="text"
                      value={pickerQuery}
                      onChange={(e) => handlePickerSearch(e.target.value)}
                      placeholder="Search a song..."
                      className="w-full bg-transparent text-sm text-white placeholder-white/40 focus:outline-none"
                    />
                    {pickerLoading && (
                      <Loader2
                        className="h-4 w-4 animate-spin shrink-0"
                        style={{ color: palette.accentContainer }}
                      />
                    )}
                  </div>

                  <button
                    type="button"
                    onClick={() => setPickerQuery('')}
                    aria-label="Reset picks"
                    className="h-12 w-12 rounded-full bg-[#1B1B22] hover:bg-[#25252E] flex items-center justify-center text-white/75 shrink-0"
                  >
                    <SlidersHorizontal className="h-4.5 w-4.5" />
                  </button>
                </div>
              </div>

              <div className="flex-1 overflow-y-auto px-5 pb-8 space-y-2">
                {pickerSongs.map((song) => {
                  const alreadyAdded = existingIds.has(song.id) || addedIds.has(song.id);
                  return (
                    <div
                      key={song.id}
                      className="p-2.5 rounded-2xl bg-[#1A1A20] flex items-center justify-between gap-3"
                    >
                      <div
                        onClick={() => playTrack(song, pickerSongs)}
                        className="flex items-center gap-3 min-w-0 flex-1 cursor-pointer overflow-hidden"
                      >
                        <MusicArtwork
                          src={song.coverUrl}
                          alt={song.title}
                          variant="square"
                          className="h-12 w-12 rounded-xl shrink-0"
                        />
                        <div className="min-w-0 flex-1 overflow-hidden">
                          <h4 className="text-sm font-semibold text-white truncate">{song.title}</h4>
                          <p className="text-xs text-white/55 truncate mt-0.5">{song.artist}</p>
                        </div>
                      </div>

                      <button
                        type="button"
                        onClick={() => handleAddTrackToPlaylist(song)}
                        aria-label={alreadyAdded ? 'Added' : 'Add song'}
                        style={
                          alreadyAdded
                            ? undefined
                            : {
                                backgroundColor: palette.accentContainer,
                                color: palette.onAccentContent,
                              }
                        }
                        className={`h-10 w-10 rounded-full flex items-center justify-center shrink-0 transition-colors ${
                          alreadyAdded ? 'bg-emerald-600 text-white' : ''
                        }`}
                      >
                        {alreadyAdded ? <Check className="h-5 w-5" /> : <Plus className="h-5 w-5" />}
                      </button>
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
