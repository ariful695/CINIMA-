import React, { useEffect, useState } from 'react';
import { motion } from 'motion/react';
import {
  ArrowLeft,
  Play,
  Shuffle,
  Check,
  Plus,
  Loader2,
  BadgeCheck,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { MusicArtist } from '../../types/music';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';

export const MusicArtistScreen: React.FC = () => {
  const {
    selectedArtistId,
    selectedArtistName,
    setActiveMusicView,
    playTrack,
    currentTrack,
    isPlaying,
    followedArtistIds,
    toggleFollow,
    openPlaylistView,
  } = useMusic();

  const [artist, setArtist] = useState<MusicArtist | null>(null);
  const [loading, setLoading] = useState(true);
  const [shuffleTapCount, setShuffleTapCount] = useState(0);

  useEffect(() => {
    let isMounted = true;
    setLoading(true);
    setArtist(null);

    musicService
      .getArtistDetails(selectedArtistId || '', selectedArtistName || undefined)
      .then((data) => {
        if (!isMounted) return;
        setArtist(data);
        setLoading(false);
      })
      .catch((err) => {
        if (!isMounted) return;
        console.warn('Failed to load artist:', err);
        setLoading(false);
      });

    return () => {
      isMounted = false;
    };
  }, [selectedArtistId, selectedArtistName]);

  const isFollowed = artist ? followedArtistIds.has(artist.id) : false;

  const handlePlayAll = () => {
    if (artist && artist.popularTracks.length > 0) {
      playTrack(artist.popularTracks[0], artist.popularTracks);
    }
  };

  const handleShuffle = () => {
    if (artist && artist.popularTracks.length > 0) {
      const shuffled = [...artist.popularTracks].sort(() => Math.random() - 0.5);
      playTrack(shuffled[0], shuffled);
    }
  };

  if (loading) {
    return (
      <div className="min-h-[70vh] bg-[#100E14] flex flex-col items-center justify-center text-slate-400 gap-3">
        <Loader2 className="h-8 w-8 text-[#C9BEFF] animate-spin" />
        <p className="text-sm">Loading artist discography...</p>
      </div>
    );
  }

  if (!artist) {
    return (
      <div className="min-h-[70vh] bg-[#100E14] p-8 text-center text-slate-400 flex flex-col items-center justify-center">
        <p className="text-base font-semibold text-white">Artist not found</p>
        <button
          type="button"
          onClick={() => setActiveMusicView('home')}
          className="mt-4 h-11 px-6 rounded-full bg-[#5842B8] text-white text-xs font-semibold"
        >
          Return Home
        </button>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-[#100E14] pb-36 text-white">
      {/* Hero Banner */}
      <div className="relative h-72 sm:h-84 w-full overflow-hidden">
        {artist.imageUrl ? (
          <motion.img
            initial={{ opacity: 0, scale: 1.08 }}
            animate={{ opacity: 1, scale: 1.02 }}
            transition={{ duration: 0.48, ease: [0.22, 1, 0.36, 1] }}
            src={artist.imageUrl}
            alt={artist.name}
            referrerPolicy="no-referrer"
            className="w-full h-full object-cover object-center filter brightness-75"
          />
        ) : (
          <div className="w-full h-full bg-gradient-to-br from-[#3E2F82] to-[#100E14]" />
        )}
        <div className="absolute inset-0 bg-gradient-to-t from-[#100E14] via-[#100E14]/55 to-transparent" />

        <motion.button
          whileTap={{ scale: 0.9 }}
          type="button"
          onClick={() => setActiveMusicView('home')}
          aria-label="Back"
          className="absolute top-4 left-4 z-20 h-11 w-11 rounded-full bg-[#24212B]/90 hover:bg-[#312D3A] flex items-center justify-center text-white transition-colors"
        >
          <ArrowLeft className="h-5 w-5" />
        </motion.button>

        <motion.div
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.35, ease: [0.22, 1, 0.36, 1] }}
          className="absolute bottom-6 inset-x-6 z-20 max-w-5xl mx-auto"
        >
          <div className="flex items-center gap-1.5 text-[#DFD7FF] text-xs font-semibold mb-1">
            <BadgeCheck className="h-4 w-4 fill-[#C9BEFF] text-[#100E14]" />
            <span>Verified Artist</span>
          </div>

          <h1 className="font-display text-3xl sm:text-4xl lg:text-5xl font-bold text-white tracking-tight">
            {artist.name}
          </h1>

          <div className="flex items-center gap-2.5 text-xs text-slate-300 mt-2 font-medium">
            <span>{artist.followers || 'Verified Artist'}</span>
            <span aria-hidden="true">·</span>
            <span>{artist.monthlyListeners || 'Global Catalog'}</span>
          </div>
        </motion.div>
      </div>

      {/* Main Content Area */}
      <div className="px-5 sm:px-6 max-w-5xl mx-auto space-y-8 mt-4">
        <div className="flex items-center gap-3">
          <motion.button
            whileHover={{ scale: 1.05 }}
            whileTap={{ scale: 0.91 }}
            transition={{ type: 'spring', stiffness: 420, damping: 20 }}
            type="button"
            onClick={handlePlayAll}
            className="h-11 px-7 rounded-full bg-[#5842B8] hover:bg-[#664FD0] text-white font-semibold text-sm flex items-center gap-2 shadow-lg transition-colors"
          >
            <Play className="h-4 w-4 fill-current" />
            <span>Play</span>
          </motion.button>

          <motion.button
            whileHover={{ scale: 1.06 }}
            whileTap={{ scale: 0.9 }}
            transition={{ type: 'spring', stiffness: 420, damping: 18 }}
            type="button"
            onClick={() => {
              setShuffleTapCount((c) => c + 1);
              handleShuffle();
            }}
            aria-label="Shuffle artist"
            className="h-11 w-12 rounded-2xl bg-[#DFD7FF] hover:bg-[#EAE4FF] text-[#1C1438] flex items-center justify-center transition-colors"
          >
            <motion.span
              key={shuffleTapCount}
              animate={shuffleTapCount > 0 ? { rotate: [0, -18, 14, 0], scale: [1, 1.2, 1] } : {}}
              transition={{ duration: 0.28 }}
              className="flex items-center justify-center"
            >
              <Shuffle className="h-4.5 w-4.5" />
            </motion.span>
          </motion.button>

          <motion.button
            whileHover={{ scale: 1.04 }}
            whileTap={{ scale: 0.92 }}
            transition={{ type: 'spring', stiffness: 420, damping: 20 }}
            type="button"
            onClick={() => toggleFollow(artist.id)}
            className={`h-11 px-5 rounded-full text-xs font-semibold flex items-center gap-1.5 transition-colors ${
              isFollowed
                ? 'bg-[#3E2F82] text-[#E4DCFF]'
                : 'bg-[#1D1B22] text-white hover:bg-[#272430]'
            }`}
          >
            {isFollowed ? (
              <>
                <Check className="h-4 w-4" />
                <span>Following</span>
              </>
            ) : (
              <>
                <Plus className="h-4 w-4" />
                <span>Follow</span>
              </>
            )}
          </motion.button>
        </div>

        {/* Popular Tracks */}
        {artist.popularTracks && artist.popularTracks.length > 0 && (
          <div className="space-y-3">
            <h2 className="font-display text-lg font-semibold text-white">Popular Tracks</h2>
            <div className="space-y-2">
              {artist.popularTracks.slice(0, 12).map((track, i) => {
                const isCurrent = currentTrack?.id === track.id;
                return (
                  <motion.div
                    key={track.id}
                    whileTap={{ scale: 0.99 }}
                    onClick={() => playTrack(track, artist.popularTracks)}
                    className={`p-3 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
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
                        <p className="text-xs text-slate-400 truncate mt-0.5">
                          {track.album || artist.name}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-3 text-xs font-mono-tabular text-slate-400 shrink-0">
                      <span>{track.durationFormatted}</span>
                    </div>
                  </motion.div>
                );
              })}
            </div>
          </div>
        )}

        {/* Albums & Singles */}
        {artist.albums && artist.albums.length > 0 && (
          <div className="space-y-3">
            <h2 className="font-display text-lg font-semibold text-white">Albums & Singles</h2>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3.5">
              {artist.albums.map((album) => (
                <motion.div
                  key={album.id}
                  whileHover={{ y: -3 }}
                  whileTap={{ scale: 0.96 }}
                  transition={{ type: 'spring', stiffness: 380, damping: 24 }}
                  onClick={() =>
                    openPlaylistView({
                      id: album.id,
                      title: album.title,
                      creator: artist.name,
                      coverUrl: album.coverUrl,
                      trackCount: album.songCount || 8,
                      tracks: [],
                      isAlbum: true,
                      year: album.year,
                    })
                  }
                  className="p-3 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors"
                >
                  <MusicArtwork
                    src={album.coverUrl}
                    alt={album.title}
                    variant="rounded"
                    className="w-full aspect-square mb-2.5"
                  />
                  <h3 className="text-xs font-semibold text-white truncate">{album.title}</h3>
                  <div className="flex items-center gap-1.5 text-[11px] text-slate-400 mt-0.5">
                    <span>{album.year || 'Album'}</span>
                    <span aria-hidden="true">·</span>
                    <span className="tabular-nums">{album.songCount || 8} songs</span>
                  </div>
                </motion.div>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
