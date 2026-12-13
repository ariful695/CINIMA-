import React, { useEffect, useState, useRef } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  ChevronDown,
  Play,
  Pause,
  SkipForward,
  SkipBack,
  Shuffle,
  Repeat,
  Repeat1,
  MessageSquareText,
  ListMusic,
  SlidersHorizontal,
} from 'lucide-react';
import { useMusic, useMusicProgress } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { LyricsData } from '../../types/music';
import { useMetrolistPalette, MetrolistPalette } from '../../utils/metrolistPalette';
import { MusicArtwork } from './MusicArtwork';
import { MetrolistLyricsView } from './MetrolistLyricsView';

function formatTime(sec: number) {
  if (!sec || isNaN(sec)) return '0:00';
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${s < 10 ? '0' : ''}${s}`;
}

const ScrubberBar: React.FC<{ seekTo: (sec: number) => void; palette: MetrolistPalette }> =
  React.memo(({ seekTo, palette }) => {
    const { currentTime, duration } = useMusicProgress();
    const [dragTime, setDragTime] = useState<number | null>(null);
    const isDragging = dragTime !== null;
    const effective = isDragging ? dragTime : currentTime;
    const pct = duration > 0 ? Math.max(0, Math.min(100, (effective / duration) * 100)) : 0;

    return (
      <div className="space-y-1.5 select-none">
        <div className="relative h-10 flex items-center">
          <div
            className="w-full h-2 rounded-full overflow-hidden"
            style={{ backgroundColor: palette.inactiveTrack }}
          >
            <div
              className="h-full rounded-l-full"
              style={{ width: `${pct}%`, backgroundColor: palette.accentContainer }}
            />
          </div>
          <div
            className="pointer-events-none absolute top-1/2 -translate-y-1/2 -translate-x-1/2 w-[6px] h-7 rounded-full"
            style={{
              left: `calc(${pct}% * 0.98 + 1%)`,
              backgroundColor: palette.accentContainer,
            }}
          />
          <input
            type="range"
            min={0}
            max={duration || 100}
            step={0.25}
            value={effective}
            onPointerDown={() => setDragTime(currentTime)}
            onChange={(e) => {
              const v = Number(e.target.value);
              setDragTime(v);
              seekTo(v);
            }}
            onPointerUp={() => setDragTime(null)}
            aria-label="Seek lyrics timeline"
            className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
          />
        </div>
        <div className="flex justify-between text-xs font-mono-tabular text-white/70">
          <span>{formatTime(effective)}</span>
          <span>{formatTime(duration)}</span>
        </div>
      </div>
    );
  });

export const MusicLyricsModal: React.FC = () => {
  const {
    isLyricsOpen,
    closeLyrics,
    currentTrack,
    isPlaying,
    isShuffled,
    repeatMode,
    togglePlayPause,
    seekTo,
    playNext,
    playPrevious,
    toggleShuffle,
    toggleRepeat,
    openQualityModal,
    openQueue,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);
  const [lyricsData, setLyricsData] = useState<LyricsData | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!isLyricsOpen || !currentTrack) return;
    let isMounted = true;
    setLoading(true);
    setLyricsData(null);

    musicService
      .getLyrics(currentTrack.title, currentTrack.artist, currentTrack.id, currentTrack.duration)
      .then((data) => {
        if (isMounted) {
          setLyricsData(data);
          setLoading(false);
        }
      })
      .catch(() => {
        if (isMounted) {
          setLyricsData({
            synced: false,
            lines: [],
            plainLyrics: `Lyrics could not be loaded for "${currentTrack.title}".`,
          });
          setLoading(false);
        }
      });

    return () => {
      isMounted = false;
    };
  }, [isLyricsOpen, currentTrack?.id]);

  return (
    <AnimatePresence>
      {isLyricsOpen && currentTrack && (
        <motion.div
          key="metrolist-lyrics-view"
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: 20 }}
          transition={{ duration: 0.18 }}
          style={{
            background: `linear-gradient(180deg, ${palette.gradientTop} 0%, ${palette.gradientMid} 55%, #000000 100%)`,
          }}
          className="fixed inset-0 z-50 flex flex-col text-white overflow-hidden select-none"
        >
          <header className="px-5 pt-4 pb-2 flex items-center justify-between gap-3 max-w-lg w-full mx-auto shrink-0">
            <button
              type="button"
              onClick={closeLyrics}
              aria-label="Close lyrics"
              style={{ backgroundColor: palette.tonalContainer }}
              className="h-11 w-11 rounded-full flex items-center justify-center text-white"
            >
              <ChevronDown className="h-5 w-5" />
            </button>
            <div className="min-w-0 text-center flex-1">
              <p className="font-metrolist-serif text-base font-bold text-white truncate">
                {currentTrack.title}
              </p>
              <p className="text-xs text-white/60 truncate">{currentTrack.artist}</p>
            </div>
            <button
              type="button"
              onClick={openQualityModal}
              aria-label="Audio output and quality"
              style={{ backgroundColor: palette.tonalContainer }}
              className="h-11 w-11 rounded-full flex items-center justify-center text-white"
            >
              <SlidersHorizontal className="h-4.5 w-4.5" />
            </button>
          </header>

          <div className="flex-1 flex flex-col px-4 py-2 max-w-xl w-full mx-auto min-h-0">
            <MetrolistLyricsView
              lyricsData={lyricsData}
              loading={loading}
              isPlaying={isPlaying}
              palette={palette}
              seekTo={seekTo}
            />
          </div>

          <footer className="px-5 pb-6 pt-3 max-w-lg w-full mx-auto space-y-3.5 shrink-0">
            <div className="flex items-center gap-3">
              <MusicArtwork
                src={currentTrack.coverUrl}
                alt={currentTrack.title}
                variant="square"
                className="h-11 w-11 rounded-xl shrink-0"
              />
              <div className="min-w-0 flex-1 overflow-hidden">
                <p className="font-metrolist-serif text-base font-bold text-white truncate">
                  {currentTrack.title}
                </p>
                <p className="text-xs text-white/65 truncate">{currentTrack.artist}</p>
              </div>
            </div>

            <ScrubberBar key={currentTrack.id} seekTo={seekTo} palette={palette} />

            <div className="flex items-center justify-between gap-3">
              <button
                type="button"
                onClick={playPrevious}
                aria-label="Previous"
                style={{ backgroundColor: palette.tonalContainer }}
                className="h-14 w-14 rounded-full flex items-center justify-center text-white shrink-0"
              >
                <SkipBack className="h-5 w-5 fill-current" />
              </button>

              <button
                type="button"
                onClick={togglePlayPause}
                aria-label={isPlaying ? 'Pause' : 'Play'}
                style={{
                  backgroundColor: palette.accentContainer,
                  color: palette.onAccentContent,
                }}
                className="h-14 flex-1 max-w-[180px] rounded-full font-bold text-base flex items-center justify-center gap-2 shadow-lg"
              >
                {isPlaying ? (
                  <Pause className="h-5 w-5 fill-current" />
                ) : (
                  <Play className="h-5 w-5 fill-current translate-x-[1px]" />
                )}
                <span>{isPlaying ? 'Pause' : 'Play'}</span>
              </button>

              <button
                type="button"
                onClick={playNext}
                aria-label="Next"
                style={{ backgroundColor: palette.tonalContainer }}
                className="h-14 w-14 rounded-full flex items-center justify-center text-white shrink-0"
              >
                <SkipForward className="h-5 w-5 fill-current" />
              </button>
            </div>

            <div className="flex items-center justify-center gap-3">
              <button
                type="button"
                onClick={openQueue}
                style={{ backgroundColor: palette.tonalContainer }}
                className="h-11 w-11 rounded-2xl flex items-center justify-center text-white"
              >
                <ListMusic className="h-4.5 w-4.5" />
              </button>
              <button
                type="button"
                onClick={toggleShuffle}
                style={
                  isShuffled
                    ? { backgroundColor: palette.accentContainer, color: palette.onAccentContent }
                    : { backgroundColor: palette.tonalContainer, color: '#FFFFFF' }
                }
                className="h-11 w-11 rounded-2xl flex items-center justify-center"
              >
                <Shuffle className="h-4.5 w-4.5" />
              </button>
              <button
                type="button"
                onClick={closeLyrics}
                style={{
                  backgroundColor: palette.accentContainer,
                  color: palette.onAccentContent,
                }}
                className="h-11 w-11 rounded-full flex items-center justify-center"
              >
                <MessageSquareText className="h-4.5 w-4.5" />
              </button>
              <button
                type="button"
                onClick={toggleRepeat}
                style={
                  repeatMode !== 'off'
                    ? { backgroundColor: palette.accentContainer, color: palette.onAccentContent }
                    : { backgroundColor: palette.tonalContainer, color: '#FFFFFF' }
                }
                className="h-11 w-11 rounded-full flex items-center justify-center"
              >
                {repeatMode === 'one' ? (
                  <Repeat1 className="h-4.5 w-4.5" />
                ) : (
                  <Repeat className="h-4.5 w-4.5" />
                )}
              </button>
            </div>
          </footer>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
