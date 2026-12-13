import React, { useRef, useState } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import { Play, Pause, SkipBack, SkipForward } from 'lucide-react';
import { useMusic, useMusicProgress } from '../../state/MusicContext';
import { useMetrolistPalette } from '../../utils/metrolistPalette';
import { MusicArtwork } from './MusicArtwork';

const CircularProgressArtwork: React.FC<{
  coverUrl: string;
  title: string;
  accentColor: string;
  trackColor: string;
}> = React.memo(({ coverUrl, title, accentColor, trackColor }) => {
  const { currentTime, duration } = useMusicProgress();
  const progress = duration > 0 ? Math.max(0, Math.min(1, currentTime / duration)) : 0;

  const size = 48;
  const strokeWidth = 2.5;
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const dashOffset = circumference * (1 - progress);

  return (
    <div className="relative h-12 w-12 shrink-0 flex items-center justify-center">
      <svg
        width={size}
        height={size}
        viewBox={`0 0 ${size} ${size}`}
        className="absolute inset-0 -rotate-90 pointer-events-none"
        aria-hidden="true"
      >
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={trackColor}
          strokeWidth={strokeWidth}
          opacity={0.45}
        />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={accentColor}
          strokeWidth={strokeWidth}
          strokeDasharray={circumference}
          strokeDashoffset={dashOffset}
          strokeLinecap="round"
          className="transition-[stroke-dashoffset] duration-150 ease-linear"
        />
      </svg>
      {/* 12 o'clock accent indicator dot matching Metrolist MiniPlayer */}
      <span
        aria-hidden="true"
        className="absolute top-0 left-1/2 -translate-x-1/2 -translate-y-[1px] h-1.5 w-1.5 rounded-full pointer-events-none"
        style={{ backgroundColor: accentColor }}
      />
      <MusicArtwork
        src={coverUrl}
        alt={title}
        variant="circle"
        className="h-[38px] w-[38px]"
        iconClassName="h-4 w-4"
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
    playPrevious,
    openPlayer,
    isPlayerOpen,
    isLyricsOpen,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);
  const swipeStartX = useRef<number | null>(null);
  const swipeDeltaX = useRef(0);
  const [dragOffset, setDragOffset] = useState(0);

  if (!currentTrack || isPlayerOpen || isLyricsOpen) return null;

  const handlePointerDown = (e: React.PointerEvent) => {
    swipeStartX.current = e.clientX;
    swipeDeltaX.current = 0;
  };

  const handlePointerMove = (e: React.PointerEvent) => {
    if (swipeStartX.current === null) return;
    const dx = e.clientX - swipeStartX.current;
    swipeDeltaX.current = dx;
    if (Math.abs(dx) > 6) {
      setDragOffset(Math.max(-52, Math.min(52, dx * 0.45)));
    }
  };

  const handlePointerUp = () => {
    if (swipeStartX.current === null) return;
    const dx = swipeDeltaX.current;
    swipeStartX.current = null;
    setDragOffset(0);
    if (dx < -48) {
      playNext();
    } else if (dx > 48) {
      playPrevious();
    }
  };

  return (
    <motion.div
      initial={{ y: 20, opacity: 0 }}
      animate={{ y: 0, opacity: 1 }}
      exit={{ y: 20, opacity: 0 }}
      transition={{ duration: 0.2, ease: [0.16, 1, 0.3, 1] }}
      className="fixed bottom-[74px] lg:bottom-4 inset-x-3 lg:left-72 lg:right-6 z-40 max-w-xl lg:max-w-2xl mx-auto select-none"
    >
      <div
        onClick={() => openPlayer('player')}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        onPointerCancel={handlePointerUp}
        role="button"
        tabIndex={0}
        onKeyDown={(e) => {
          if (e.key === 'Enter' || e.key === ' ') {
            e.preventDefault();
            openPlayer('player');
          }
        }}
        aria-label={`Open player for ${currentTrack.title} by ${currentTrack.artist}`}
        style={{
          backgroundColor: palette.miniPlayerContainer,
          transform: dragOffset !== 0 ? `translate3d(${dragOffset}px, 0, 0)` : undefined,
        }}
        className="relative overflow-hidden rounded-full border border-white/[0.06] shadow-[0_14px_38px_rgba(0,0,0,0.92)] cursor-pointer transition-[transform,background-color] duration-200 px-2.5 py-1.5 flex items-center justify-between gap-2.5 touch-pan-y outline-none focus-visible:ring-2 focus-visible:ring-white/40 [tap-highlight-color:transparent]"
      >
        {/* Left: Circular Progress Ring + Artwork + Truncated Title & Artist */}
        <div className="flex items-center gap-2.5 min-w-0 flex-1 overflow-hidden">
          <CircularProgressArtwork
            coverUrl={currentTrack.coverUrl}
            title={currentTrack.title}
            accentColor={palette.accentContainer}
            trackColor={palette.inactiveTrack}
          />

          <AnimatePresence mode="wait" initial={false}>
            <motion.div
              key={currentTrack.id}
              initial={{ opacity: 0, x: 8 }}
              animate={{ opacity: 1, x: 0 }}
              exit={{ opacity: 0, x: -8 }}
              transition={{ duration: 0.16 }}
              className="min-w-0 flex-1 overflow-hidden pr-1"
            >
              <h4
                style={{ color: palette.miniPlayerText }}
                className="font-metrolist-serif text-[14px] sm:text-[15px] font-bold truncate leading-tight"
              >
                {currentTrack.title}
              </h4>
              <p
                style={{ color: palette.miniPlayerSubText }}
                className="text-[12px] font-medium truncate mt-0.5 leading-tight"
              >
                {currentTrack.artist}
              </p>
            </motion.div>
          </AnimatePresence>
        </div>

        {/* Right: Metrolist Prev / Morphing Accent Play-Pause / Next */}
        <div
          className="flex items-center gap-1 shrink-0"
          onClick={(e) => e.stopPropagation()}
          onPointerDown={(e) => e.stopPropagation()}
        >
          <motion.button
            whileTap={{ scale: 0.86 }}
            type="button"
            onClick={playPrevious}
            aria-label="Previous track"
            className="h-10 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/90 transition-colors outline-none"
          >
            <SkipBack className="h-[18px] w-[18px] fill-current" />
          </motion.button>

          <motion.button
            whileTap={{ scale: 0.88 }}
            animate={{ borderRadius: isPlaying ? '14px' : '999px' }}
            transition={{ type: 'spring', stiffness: 420, damping: 24 }}
            type="button"
            onClick={togglePlayPause}
            aria-label={isPlaying ? 'Pause' : 'Play'}
            style={{
              backgroundColor: palette.accentContainer,
              color: palette.onAccentContent,
            }}
            className="h-10 w-10 flex items-center justify-center shadow-md transition-colors overflow-hidden outline-none"
          >
            <AnimatePresence mode="wait" initial={false}>
              <motion.span
                key={isPlaying ? 'pause' : 'play'}
                initial={{ scale: 0.6, opacity: 0 }}
                animate={{ scale: 1, opacity: 1 }}
                exit={{ scale: 0.6, opacity: 0 }}
                transition={{ duration: 0.12 }}
                className="flex items-center justify-center"
              >
                {isPlaying ? (
                  <Pause className="h-[18px] w-[18px] fill-current" />
                ) : (
                  <Play className="h-[18px] w-[18px] fill-current translate-x-[1px]" />
                )}
              </motion.span>
            </AnimatePresence>
          </motion.button>

          <motion.button
            whileTap={{ scale: 0.86 }}
            type="button"
            onClick={playNext}
            aria-label="Next track"
            className="h-11 w-10 rounded-full hover:bg-white/10 flex items-center justify-center text-white/90 transition-colors outline-none"
          >
            <SkipForward className="h-[18px] w-[18px] fill-current" />
          </motion.button>
        </div>
      </div>
    </motion.div>
  );
};
