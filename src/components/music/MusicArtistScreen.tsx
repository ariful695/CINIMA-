import React, { useEffect, useState } from 'react';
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
import { useMetrolistPalette } from '../../utils/metrolistPalette';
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

  const palette = useMetrolistPalette(artist?.imageUrl || currentTrack?.coverUrl);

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
      .catch(() => {
        if (!isMounted) return;
        setLoading(false);
      });

    return () => {
      isMounted = false;
    };
  }, [selectedArtistId, selectedArtistName]);

  const isFollowed = artist ? followedArtistIds.has(artist.id) : false;

  const handlePlayAll = () => {
    if (artist && artist.popularTracks.length > 0) {
      playTrack(artist.popularTracks[0], artist.popularTracks, {
        type: 'artist',
        label: artist.name,
      });
    }
  };

  const handleShuffle = () => {
    if (artist && artist.popularTracks.length > 0) {
      const shuffled = [...artist.popularTracks].sort(() => Math.random() - 0.5);
      playTrack(shuffled[0], shuffled, {
        type: 'artist',
        label: artist.name,
      });
    }
  };

  if (loading) {
    return (
      <div className="min-h-[70vh] bg-black flex flex-col items-center justify-center text-white/60 gap-3">
        <Loader2 className="h-7 w-7 animate-spin" style={{ color: palette.accentContainer }} />
        <p className="text-xs">Loading artist discography...</p>
      </div>
    );
  }

  if (!artist) {
    return (
      <div className="min-h-[70vh] bg-black p-8 text-center text-white/60 flex flex-col items-center justify-center">
        <p className="text-base font-semibold text-white">Artist not found</p>
        <button
          type="button"
          onClick={() => setActiveMusicView('home')}
          style={{
            backgroundColor: palette.accentContainer,
            color: palette.onAccentContent,
          }}
          className="mt-4 h-11 px-6 rounded-full text-xs font-bold"
        >
          Return Home
        </button>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-black pb-36 text-white">
      {/* Metrolist Dynamic Artwork Header melting into #000000 */}
      <div
        style={{
          background: `linear-gradient(180deg, ${palette.gradientTop} 0%, ${palette.gradientMid} 55%, #000000 100%)`,
        }}
        className="pt-4 pb-6 px-4 sm:px-6 transition-colors duration-500"
      >
        <div className="max-w-5xl mx-auto space-y-5">
          <button
            type="button"
            onClick={() => setActiveMusicView('home')}
            aria-label="Back"
            style={{ backgroundColor: palette.tonalContainer }}
            className="h-11 w-11 rounded-full flex items-center justify-center text-white outline-none"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>

          <div className="flex flex-col items-center text-center space-y-3">
            <MusicArtwork
              src={artist.imageUrl}
              alt={artist.name}
              variant="circle"
              className="h-40 w-40 sm:h-44 sm:w-44 shadow-2xl ring-2 ring-white/10"
            />

            <div className="space-y-1">
              <div className="flex items-center justify-center gap-1.5 text-xs font-semibold text-white/80">
                <BadgeCheck className="h-4 w-4" style={{ color: palette.accentContainer }} />
                <span>Artist</span>
              </div>

              <h1 className="font-metrolist-serif text-3xl sm:text-4xl font-bold text-white tracking-tight">
                {artist.name}
              </h1>

              <p className="text-xs text-white/65">
                {artist.followers || 'Verified Artist'} · {artist.monthlyListeners || 'Global'}
              </p>
            </div>

            <div className="flex flex-wrap items-center justify-center gap-2.5 pt-1">
              <button
                type="button"
                onClick={handlePlayAll}
                style={{
                  backgroundColor: palette.accentContainer,
                  color: palette.onAccentContent,
                }}
                className="h-11 px-7 rounded-full font-bold text-sm flex items-center gap-2 shadow-lg outline-none"
              >
                <Play className="h-4 w-4 fill-current" />
                <span>Play</span>
              </button>

              <button
                type="button"
                onClick={handleShuffle}
                aria-label="Shuffle artist"
                style={{ backgroundColor: palette.tonalContainer }}
                className="h-11 px-5 rounded-full text-white text-sm font-semibold flex items-center gap-2 outline-none"
              >
                <Shuffle className="h-4 w-4" />
                <span>Shuffle</span>
              </button>

              <button
                type="button"
                onClick={() => toggleFollow(artist.id)}
                style={
                  isFollowed
                    ? {
                        backgroundColor: palette.accentContainer,
                        color: palette.onAccentContent,
                      }
                    : { backgroundColor: palette.tonalContainer, color: '#FFFFFF' }
                }
                className="h-11 px-5 rounded-full text-xs font-semibold flex items-center gap-1.5 outline-none"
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
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* Main Content */}
      <div className="px-4 sm:px-6 max-w-5xl mx-auto space-y-8 mt-2">
        {artist.popularTracks && artist.popularTracks.length > 0 && (
          <div className="space-y-3">
            <h2 className="font-metrolist-serif text-xl font-bold text-white">Top songs</h2>
            <div className="space-y-1.5">
              {artist.popularTracks.slice(0, 12).map((track, i) => {
                const isCurrent = currentTrack?.id === track.id;
                return (
                  <div
                    key={track.id}
                    onClick={() => playTrack(track, artist.popularTracks)}
                    style={isCurrent ? { backgroundColor: palette.tonalContainer } : undefined}
                    className={`p-2.5 rounded-2xl flex items-center justify-between gap-3 cursor-pointer transition-colors ${
                      isCurrent ? 'border border-white/15' : 'hover:bg-[#121217]'
                    }`}
                  >
                    <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                      <span className="text-xs font-mono-tabular text-white/45 w-5 text-center shrink-0">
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
                        <h4 className="text-sm font-semibold text-white truncate">{track.title}</h4>
                        <p className="text-xs text-white/60 truncate mt-0.5">
                          {track.album || artist.name}
                        </p>
                      </div>
                    </div>

                    <span className="text-xs font-mono-tabular text-white/50 shrink-0">
                      {track.durationFormatted}
                    </span>
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {artist.albums && artist.albums.length > 0 && (
          <div className="space-y-3">
            <h2 className="font-metrolist-serif text-xl font-bold text-white">Albums</h2>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3.5">
              {artist.albums.map((album) => (
                <div
                  key={album.id}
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
                  className="cursor-pointer space-y-2"
                >
                  <MusicArtwork
                    src={album.coverUrl}
                    alt={album.title}
                    variant="rounded"
                    className="w-full aspect-square rounded-2xl"
                  />
                  <h3 className="text-xs sm:text-sm font-semibold text-white truncate">
                    {album.title}
                  </h3>
                  <p className="text-[11px] text-white/55">
                    {album.year || 'Album'} · {album.songCount || 8} songs
                  </p>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
