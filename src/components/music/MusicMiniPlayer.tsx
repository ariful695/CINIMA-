import React, { useState } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import { Play, Pause, SkipForward, MessageSquareText, ListMusic } from 'lucide-react';
import { useMusic, useMusicProgress } from '../../state/MusicContext';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';

const MiniPlayerProgressBar: React.FC = React.memo(() => {
  const { currentTime, duration } = useMusicProgress();
  const progressPercent = duration > 0 ? Math.min(100, (currentTime / duration) * 100) : 0;

  return (
    <div className="absolute top-0 inset-x-0 h-[2.5px] bg-white/10">
      <div
        className="h-full bg-gradient-to-r from-[#5842B8] via-[#C9BEFF] to-[#DFD7FF] transition-[width] duration-150 ease-linear"
        style={{ width: `${progressPercent}%` }}
      />
    </div>
  );
});

export const MusicMiniPlayer: React.FC = () => {
  const {
    currentTrack,
    isPlaying,
    togglePlayPause,
    playNext,
    openPlayer,
    openLyrics,
    openQueue,
    isPlayerOpen,
    isLyricsOpen,
  } = useMusic();

  const [nextTapCount, setNextTapCount] = useState(0);

  if (!currentTrack || isPlayerOpen || isLyricsOpen) return null;

  return (
    <motion.div
      initial={{ y: 18, opacity: 0 }}
      animate={{ y: 0, opacity: 1 }}
      exit={{ y: 18, opacity: 0 }}
      transition={{ duration: 0.18 }}
      className="fixed bottom-[74px] lg:bottom-4 inset-x-3 lg:left-72 lg:right-6 z-40 max-w-xl lg:max-w-2xl mx-auto"
    >
      <div
        onClick={openPlayer}
        className="relative overflow-hidden rounded-2xl bg-[#1D1B22]/96 border border-white/15 shadow-[0_12px_36px_rgba(0,0,0,0.85),0_0_24px_rgba(88,66,184,0.2)] cursor-pointer group transition-colors hover:border-[#C9BEFF]/40"
      >
        <MiniPlayerProgressBar />

        <div className="p-2 sm:p-2.5 flex items-center justify-between gap-3">
          {/* Scalloped Cover & Info with Smooth Track Crossfade */}
          <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
            <AnimatePresence mode="wait" initial={false}>
              <motion.div
                key={currentTrack.id}
                initial={{ opacity: 0, x: 10 }}
                animate={{ opacity: 1, x: 0 }}
                exit={{ opacity: 0, x: -10 }}
                transition={{ duration: 0.18, ease: [0.22, 1, 0.36, 1] }}
                className="flex items-center gap-3 min-w-0 flex-1"
              >
                <div className="relative h-11 w-11 shrink-0">
                  <MusicArtwork
                    src={currentTrack.coverUrl}
                    alt={currentTrack.title}
                    variant="scallop"
                    className="h-11 w-11"
                  />
                  {isPlaying && (
                    <div className="absolute inset-0 bg-black/40 rounded-full flex items-center justify-center">
                      <EqualizerBars active />
                    </div>
                  )}
                </div>

                <div className="min-w-0">
                  <h4 className="text-xs sm:text-sm font-bold text-white truncate group-hover:text-[#DFD7FF] transition-colors">
                    {currentTrack.title}
                  </h4>
                  <p className="text-[11px] text-slate-400 truncate mt-0.5">{currentTrack.artist}</p>
                </div>
              </motion.div>
            </AnimatePresence>
          </div>

          {/* Action Buttons */}
          <div
            className="flex items-center gap-1 sm:gap-1.5 shrink-0"
            onClick={(e) => e.stopPropagation()}
          >
            <motion.button
              whileHover={{ scale: 1.08 }}
              whileTap={{ scale: 0.85, rotate: -6 }}
              transition={{ type: 'spring', stiffness: 420, damping: 20 }}
              type="button"
              onClick={openLyrics}
              title="Lyrics"
              aria-label="Open Lyrics"
              className="h-10 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-slate-300 hover:text-[#DFD7FF] transition-colors"
            >
              <MessageSquareText className="h-4 w-4" />
            </motion.button>

            <motion.button
              whileHover={{ scale: 1.08 }}
              whileTap={{ scale: 0.85, rotate: 6 }}
              transition={{ type: 'spring', stiffness: 420, damping: 20 }}
              type="button"
              onClick={openQueue}
              title="Queue"
              aria-label="Open Queue"
              className="h-10 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-slate-300 hover:text-[#DFD7FF] transition-colors"
            >
              <ListMusic className="h-4 w-4" />
            </motion.button>

            <motion.button
              whileHover={{ scale: 1.07 }}
              whileTap={{ scale: 0.88 }}
              animate={{ borderRadius: isPlaying ? '14px' : '999px' }}
              transition={{ type: 'spring', stiffness: 400, damping: 22 }}
              type="button"
              onClick={togglePlayPause}
              aria-label={isPlaying ? 'Pause' : 'Play'}
              className="h-10 w-10 bg-[#5842B8] hover:bg-[#664FD0] text-white flex items-center justify-center shadow-lg transition-colors overflow-hidden"
            >
              <AnimatePresence mode="wait" initial={false}>
                <motion.span
                  key={isPlaying ? 'pause' : 'play'}
                  initial={{ scale: 0.55, opacity: 0, rotate: -20 }}
                  animate={{ scale: 1, opacity: 1, rotate: 0 }}
                  exit={{ scale: 0.55, opacity: 0, rotate: 20 }}
                  transition={{ duration: 0.14 }}
                  className="flex items-center justify-center"
                >
                  {isPlaying ? (
                    <Pause className="h-4.5 w-4.5 fill-current" />
                  ) : (
                    <Play className="h-4.5 w-4.5 fill-current translate-x-0.5" />
                  )}
                </motion.span>
              </AnimatePresence>
            </motion.button>

            <motion.button
              whileHover={{ scale: 1.08 }}
              whileTap={{ scale: 0.86 }}
              transition={{ type: 'spring', stiffness: 420, damping: 18 }}
              type="button"
              onClick={() => {
                setNextTapCount((c) => c + 1);
                playNext();
              }}
              aria-label="Next Track"
              className="h-10 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-slate-300 hover:text-white transition-colors"
            >
              <motion.span
                key={nextTapCount}
                initial={nextTapCount > 0 ? { x: 0, scale: 0.85 } : false}
                animate={nextTapCount > 0 ? { x: [0, 5, 0], scale: [0.85, 1.15, 1] } : { scale: 1 }}
                transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
                className="flex items-center justify-center"
              >
                <SkipForward className="h-4 w-4" />
              </motion.span>
            </motion.button>
          </div>
        </div>
      </div>
    </motion.div>
  );
};
