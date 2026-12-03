import React, { useEffect, useState, useRef } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  ArrowLeft,
  Info,
  Play,
  Pause,
  SkipForward,
  SkipBack,
  RotateCcw,
  RotateCw,
  Shuffle,
  Repeat,
  Repeat1,
  MessageSquareText,
  Speaker,
  Bluetooth,
  Headphones,
  ListMusic,
  ChevronRight,
  Music2,
  Loader2,
} from 'lucide-react';
import { useMusic, useMusicProgress } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { LyricsData } from '../../types/music';
import { MusicArtwork } from './MusicArtwork';

// Smooth C1 cubic Bezier sine wave: 24 full 40px cycles over 960px, centered at y=11
const WAVE_PERIOD = 40;
const WAVE_WIDTH = 960;
const WAVE_HEIGHT = 22;

const STATIC_WAVE_D = (() => {
  const cy = WAVE_HEIGHT / 2;
  const amp = 4.2;
  const parts: string[] = [`M 0 ${cy}`];
  for (let x0 = 0; x0 < WAVE_WIDTH; x0 += WAVE_PERIOD) {
    const q = WAVE_PERIOD / 4; // 10px
    const c1 = +(q * 0.364).toFixed(2);
    const c2 = +(q * 0.636).toFixed(2);
    const ym = +(amp * 0.572).toFixed(2);
    parts.push(
      `C ${x0 + c1} ${(cy - ym).toFixed(2)}, ${x0 + c2} ${(cy - amp).toFixed(2)}, ${x0 + q} ${(cy - amp).toFixed(2)}`,
      `C ${x0 + q + c1} ${(cy - amp).toFixed(2)}, ${x0 + q + c2} ${(cy - ym).toFixed(2)}, ${x0 + q * 2} ${cy}`,
      `C ${x0 + q * 2 + c1} ${(cy + ym).toFixed(2)}, ${x0 + q * 2 + c2} ${(cy + amp).toFixed(2)}, ${x0 + q * 3} ${(cy + amp).toFixed(2)}`,
      `C ${x0 + q * 3 + c1} ${(cy + amp).toFixed(2)}, ${x0 + q * 3 + c2} ${(cy + ym).toFixed(2)}, ${x0 + WAVE_PERIOD} ${cy}`
    );
  }
  return parts.join(' ');
})();

const WavyProgressBar: React.FC<{ isPlaying: boolean; seekTo: (sec: number) => void }> =
  React.memo(({ isPlaying, seekTo }) => {
    const { currentTime, duration } = useMusicProgress();
    const [dragTime, setDragTime] = useState<number | null>(null);
    const isDragging = dragTime !== null;
    const effectiveTime = isDragging ? dragTime : currentTime;
    const safeDuration = duration > 0 ? duration : 0;
    const progressRatio = safeDuration > 0 ? Math.max(0, Math.min(1, effectiveTime / safeDuration)) : 0;
    const pct = progressRatio * 100;

    const formatTime = (sec: number) => {
      if (!sec || isNaN(sec)) return '0:00';
      const m = Math.floor(sec / 60);
      const s = Math.floor(sec % 60);
      return `${m}:${s < 10 ? '0' : ''}${s}`;
    };

    const glideClass = isDragging
      ? 'transition-none'
      : 'transition-[width,left] duration-150 ease-linear';

    return (
      <div className="flex items-center gap-3">
        <span className="px-3 py-1 rounded-full bg-[#1C3D17] text-[#9BE88D] text-xs font-mono-tabular font-semibold shrink-0">
          {formatTime(effectiveTime)}
        </span>

        <div className="flex-1 relative h-7 flex items-center">
          {/* Straight inactive track ONLY on the remaining side (no grey line behind active wave) */}
          <div
            className={`absolute right-0 top-1/2 -translate-y-1/2 h-[3.5px] rounded-r-full bg-[#3C403D] pointer-events-none ${glideClass}`}
            style={{ left: `${pct}%` }}
          />

          {/* Pixel-locked 1:1 Bezier wavy active track clipped strictly from 0% to pct% */}
          <div
            className={`absolute left-0 top-1/2 -translate-y-1/2 h-[22px] overflow-hidden pointer-events-none ${glideClass}`}
            style={{ width: `${pct}%` }}
          >
            <div
              className="h-[22px] w-full origin-center"
              style={{
                transform: isPlaying || isDragging ? 'scaleY(1)' : 'scaleY(0.36)',
                transition: 'transform 260ms cubic-bezier(0.22, 1, 0.36, 1)',
              }}
            >
              <svg
                width={WAVE_WIDTH}
                height={WAVE_HEIGHT}
                viewBox={`0 0 ${WAVE_WIDTH} ${WAVE_HEIGHT}`}
                preserveAspectRatio="none"
                style={{
                  width: `${WAVE_WIDTH}px`,
                  height: `${WAVE_HEIGHT}px`,
                  animationPlayState: isPlaying ? 'running' : 'paused',
                }}
                className="block max-w-none shrink-0 rhythm-wave-animate"
              >
                <path
                  d={STATIC_WAVE_D}
                  fill="none"
                  stroke="#8DE084"
                  strokeWidth="3.6"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
            </div>
          </div>

          {/* Active thumb dot */}
          <div
            className={`pointer-events-none absolute top-1/2 -translate-y-1/2 -translate-x-1/2 rounded-full bg-[#8DE084] shadow-[0_0_8px_rgba(141,224,132,0.65)] ${
              isDragging ? 'h-4.5 w-4.5 scale-110 transition-none' : 'h-4 w-4 transition-[left,transform] duration-150 ease-linear'
            }`}
            style={{ left: `${pct}%` }}
          />

          <input
            type="range"
            min={0}
            max={safeDuration || 100}
            step={0.25}
            value={effectiveTime}
            onPointerDown={() => setDragTime(currentTime)}
            onTouchStart={() => setDragTime(currentTime)}
            onChange={(e) => {
              const val = Number(e.target.value);
              setDragTime(val);
              seekTo(val);
            }}
            onPointerUp={() => setDragTime(null)}
            onPointerCancel={() => setDragTime(null)}
            onTouchEnd={() => setDragTime(null)}
            onBlur={() => setDragTime(null)}
            aria-label="Seek lyrics timeline"
            className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
          />
        </div>

        <span className="px-3 py-1 rounded-full bg-[#1C3D17] text-[#9BE88D] text-xs font-mono-tabular font-semibold shrink-0">
          {formatTime(duration)}
        </span>
      </div>
    );
  });

const LyricsLinesFlow: React.FC<{
  lyricsData: LyricsData | null;
  loading: boolean;
  seekTo: (sec: number) => void;
}> = React.memo(({ lyricsData, loading, seekTo }) => {
  const { currentTime } = useMusicProgress();
  const [activeLineIdx, setActiveLineIdx] = useState<number>(-1);
  const lineRefs = useRef<Array<HTMLButtonElement | null>>([]);

  useEffect(() => {
    setActiveLineIdx(-1);
  }, [lyricsData]);

  useEffect(() => {
    if (!lyricsData?.lines || lyricsData.lines.length === 0) return;

    const lines = lyricsData.lines;
    let currentIdx = -1;
    for (let i = 0; i < lines.length; i++) {
      if (currentTime >= lines[i].time) {
        currentIdx = i;
      } else {
        break;
      }
    }

    if (currentIdx !== activeLineIdx) {
      setActiveLineIdx(currentIdx);
      if (currentIdx >= 0 && lineRefs.current[currentIdx]) {
        lineRefs.current[currentIdx]?.scrollIntoView({
          behavior: 'smooth',
          block: 'center',
        });
      }
    }
  }, [currentTime, lyricsData, activeLineIdx]);

  const renderEmphasizedLine = (text: string, isActive: boolean) => {
    if (!isActive) return text;
    const words = text.split(/\s+/);
    if (words.length < 3) {
      return <span className="text-[#8DE084]">{text}</span>;
    }
    const midIdx = Math.floor(words.length / 2);
    return (
      <>
        {words.slice(0, midIdx).join(' ')}{' '}
        <span className="text-[#8DE084]">{words[midIdx]}</span>{' '}
        {words.slice(midIdx + 1).join(' ')}
      </>
    );
  };

  if (loading) {
    return (
      <div className="h-full flex flex-col items-center justify-center gap-3 text-white/60">
        <Loader2 className="h-7 w-7 text-[#8DE084] animate-spin" />
        <p className="text-xs font-medium">Loading synced lyrics...</p>
      </div>
    );
  }

  if (!lyricsData?.lines || lyricsData.lines.length === 0) {
    return (
      <div className="min-h-full flex flex-col items-center justify-center text-center px-4 py-8 space-y-4">
        <Music2 className="h-10 w-10 text-[#8DE084]/60" />
        <p className="text-base sm:text-lg font-medium text-white/80 whitespace-pre-line leading-relaxed max-w-md">
          {lyricsData?.plainLyrics || 'Lyrics are not available for this track.'}
        </p>
      </div>
    );
  }

  return (
    <div className="space-y-6 text-center py-12">
      {lyricsData.lines.map((line, idx) => {
        const isActive = idx === activeLineIdx;
        return (
          <button
            key={`${line.time}-${idx}`}
            ref={(el) => {
              lineRefs.current[idx] = el;
            }}
            type="button"
            onClick={() => seekTo(line.time)}
            className={`w-full text-center block cursor-pointer font-display leading-snug transition-[transform,opacity] duration-200 ${
              isActive
                ? 'text-2xl sm:text-[26px] font-bold text-white scale-[1.03] opacity-100'
                : 'text-lg sm:text-xl font-semibold text-white opacity-40 hover:opacity-75'
            }`}
          >
            {renderEmphasizedLine(line.text, isActive)}
          </button>
        );
      })}
    </div>
  );
});

export const MusicLyricsModal: React.FC = () => {
  const {
    isLyricsOpen,
    closeLyrics,
    currentTrack,
    isPlaying,
    queue,
    queueIndex,
    isShuffled,
    repeatMode,
    audioQuality,
    activeAudioOutput,
    externalAudioConnected,
    togglePlayPause,
    seekTo,
    skipBy,
    playNext,
    playPrevious,
    toggleShuffle,
    toggleRepeat,
    openQualityModal,
    openQueue,
  } = useMusic();

  const [lyricsData, setLyricsData] = useState<LyricsData | null>(null);
  const [loading, setLoading] = useState(false);
  const [prevTapCount, setPrevTapCount] = useState(0);
  const [nextTapCount, setNextTapCount] = useState(0);
  const [rewTapCount, setRewTapCount] = useState(0);
  const [fwdTapCount, setFwdTapCount] = useState(0);
  const [shuffleTapCount, setShuffleTapCount] = useState(0);
  const [repeatTapCount, setRepeatTapCount] = useState(0);

  useEffect(() => {
    if (!isLyricsOpen || !currentTrack) return;

    let isMounted = true;
    setLoading(true);
    setLyricsData(null);

    musicService
      .getLyrics(currentTrack.title, currentTrack.artist, currentTrack.id, currentTrack.duration)
      .then((data) => {
        if (!isMounted) return;
        setLyricsData(data);
        setLoading(false);
      })
      .catch(() => {
        if (!isMounted) return;
        setLyricsData({
          synced: false,
          lines: [],
          plainLyrics: `Lyrics could not be loaded for "${currentTrack.title}".`,
        });
        setLoading(false);
      });

    return () => {
      isMounted = false;
    };
  }, [isLyricsOpen, currentTrack?.id]);

  return (
    <AnimatePresence>
      {isLyricsOpen && currentTrack && (
        <motion.div
          key="rhythm-lyrics-view"
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: 20 }}
          transition={{ duration: 0.18, ease: [0.22, 1, 0.36, 1] }}
          className="fixed inset-0 z-50 flex flex-col bg-[#101211] text-white overflow-hidden select-none"
        >
          {/* Soft Flower-Clipped Background Cover Silhouette (no heavy CSS blur filter) */}
          <div className="absolute inset-0 pointer-events-none flex items-center justify-center overflow-hidden">
            <div className="w-[320px] h-[320px] sm:w-[400px] sm:h-[400px] opacity-15">
              <MusicArtwork
                src={currentTrack.coverUrl}
                alt=""
                variant="flower"
                className="w-full h-full"
              />
            </div>
            <div
              className="absolute inset-0"
              style={{
                background:
                  'radial-gradient(circle at 50% 45%, rgba(16,18,17,0.35) 0%, rgba(16,18,17,0.92) 72%)',
              }}
            />
          </div>

          {/* Top Bar */}
          <header className="relative z-10 px-5 pt-4 pb-2 flex items-center justify-between gap-3 max-w-lg w-full mx-auto shrink-0">
            <div className="flex items-center gap-3">
              <motion.button
                whileHover={{ scale: 1.06 }}
                whileTap={{ scale: 0.88 }}
                transition={{ type: 'spring', stiffness: 420, damping: 20 }}
                type="button"
                onClick={closeLyrics}
                aria-label="Back to Player"
                className="h-11 w-11 rounded-full bg-[#242725] hover:bg-[#313532] flex items-center justify-center text-white transition-colors"
              >
                <ArrowLeft className="h-5 w-5" />
              </motion.button>
              <span className="font-display text-xl font-medium text-white">Player</span>
            </div>

            <div className="flex items-center gap-3 min-w-0">
              <div className="text-right min-w-0">
                <p className="text-xs font-semibold text-white truncate">Now Playing</p>
                <p className="text-[11px] text-white/60 truncate max-w-[140px]">
                  {currentTrack.album || currentTrack.title}
                </p>
              </div>
              <motion.button
                whileHover={{ scale: 1.06 }}
                whileTap={{ scale: 0.88 }}
                transition={{ type: 'spring', stiffness: 420, damping: 20 }}
                type="button"
                onClick={openQualityModal}
                aria-label="Audio Details"
                className="h-11 w-11 rounded-full bg-[#3A7D25] hover:bg-[#46922E] flex items-center justify-center text-white transition-colors shrink-0"
              >
                <Info className="h-5 w-5" />
              </motion.button>
            </div>
          </header>

          {/* Centered Karaoke Lyrics Flow */}
          <div className="relative z-10 flex-1 overflow-y-auto px-6 py-8 max-w-xl w-full mx-auto min-h-0">
            <LyricsLinesFlow lyricsData={lyricsData} loading={loading} seekTo={seekTo} />
          </div>

          {/* Bottom Material Emerald Controls Dock */}
          <footer className="relative z-10 px-5 pb-6 pt-3 max-w-lg w-full mx-auto space-y-4 shrink-0">
            <WavyProgressBar key={currentTrack.id} isPlaying={isPlaying} seekTo={seekTo} />

            {/* 5-Button Playback Dock */}
            <div className="rounded-[32px] bg-[#1C1E1C] p-2.5 flex items-center justify-between gap-2 shadow-xl">
              <motion.button
                whileHover={{ scale: 1.07 }}
                whileTap={{ scale: 0.86 }}
                transition={{ type: 'spring', stiffness: 440, damping: 18 }}
                type="button"
                onClick={() => {
                  setPrevTapCount((c) => c + 1);
                  playPrevious();
                }}
                aria-label="Previous"
                className="h-14 w-14 rounded-full bg-[#D7E56C] hover:bg-[#E2EE7D] text-[#14170C] flex items-center justify-center transition-colors shrink-0"
              >
                <motion.span
                  key={prevTapCount}
                  initial={prevTapCount > 0 ? { x: 0, scale: 0.85 } : false}
                  animate={prevTapCount > 0 ? { x: [0, -5, 0], scale: [0.85, 1.15, 1] } : { scale: 1 }}
                  transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
                  className="flex items-center justify-center"
                >
                  <SkipBack className="h-5 w-5 fill-current" />
                </motion.span>
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.07 }}
                whileTap={{ scale: 0.86 }}
                transition={{ type: 'spring', stiffness: 440, damping: 18 }}
                type="button"
                onClick={() => {
                  setRewTapCount((c) => c + 1);
                  skipBy(-10);
                }}
                aria-label="Rewind 10 seconds"
                className="relative h-12 w-12 rounded-full bg-[#282B28] hover:bg-[#343834] text-white flex items-center justify-center transition-colors shrink-0"
              >
                <motion.span
                  animate={{ rotate: rewTapCount * -60 }}
                  transition={{ type: 'spring', stiffness: 360, damping: 18 }}
                  className="flex items-center justify-center"
                >
                  <RotateCcw className="h-5 w-5" />
                </motion.span>
                <motion.span
                  key={rewTapCount}
                  initial={rewTapCount > 0 ? { scale: 0.8 } : false}
                  animate={rewTapCount > 0 ? { scale: [0.8, 1.2, 1] } : { scale: 1 }}
                  transition={{ duration: 0.22 }}
                  className="absolute text-[9px] font-bold pt-0.5 pointer-events-none"
                >
                  10
                </motion.span>
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.04 }}
                whileTap={{ scale: 0.9 }}
                animate={{ borderRadius: isPlaying ? '22px' : '999px' }}
                transition={{ type: 'spring', stiffness: 380, damping: 22 }}
                type="button"
                onClick={togglePlayPause}
                aria-label={isPlaying ? 'Pause' : 'Play'}
                className="h-14 flex-1 max-w-[84px] bg-[#8DE084] hover:bg-[#9BE993] text-[#0D1A0B] flex items-center justify-center shadow-lg transition-colors overflow-hidden"
              >
                <AnimatePresence mode="wait" initial={false}>
                  <motion.span
                    key={isPlaying ? 'pause' : 'play'}
                    initial={{ scale: 0.5, opacity: 0, rotate: -25 }}
                    animate={{ scale: 1, opacity: 1, rotate: 0 }}
                    exit={{ scale: 0.5, opacity: 0, rotate: 25 }}
                    transition={{ duration: 0.16 }}
                    className="flex items-center justify-center"
                  >
                    {isPlaying ? (
                      <Pause className="h-6 w-6 fill-current" />
                    ) : (
                      <Play className="h-6 w-6 fill-current translate-x-0.5" />
                    )}
                  </motion.span>
                </AnimatePresence>
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.07 }}
                whileTap={{ scale: 0.86 }}
                transition={{ type: 'spring', stiffness: 440, damping: 18 }}
                type="button"
                onClick={() => {
                  setFwdTapCount((c) => c + 1);
                  skipBy(10);
                }}
                aria-label="Forward 10 seconds"
                className="relative h-12 w-12 rounded-full bg-[#282B28] hover:bg-[#343834] text-white flex items-center justify-center transition-colors shrink-0"
              >
                <motion.span
                  animate={{ rotate: fwdTapCount * 60 }}
                  transition={{ type: 'spring', stiffness: 360, damping: 18 }}
                  className="flex items-center justify-center"
                >
                  <RotateCw className="h-5 w-5" />
                </motion.span>
                <motion.span
                  key={fwdTapCount}
                  initial={fwdTapCount > 0 ? { scale: 0.8 } : false}
                  animate={fwdTapCount > 0 ? { scale: [0.8, 1.2, 1] } : { scale: 1 }}
                  transition={{ duration: 0.22 }}
                  className="absolute text-[9px] font-bold pt-0.5 pointer-events-none"
                >
                  10
                </motion.span>
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.07 }}
                whileTap={{ scale: 0.86 }}
                transition={{ type: 'spring', stiffness: 440, damping: 18 }}
                type="button"
                onClick={() => {
                  setNextTapCount((c) => c + 1);
                  playNext();
                }}
                aria-label="Next"
                className="h-14 w-14 rounded-full bg-[#D7E56C] hover:bg-[#E2EE7D] text-[#14170C] flex items-center justify-center transition-colors shrink-0"
              >
                <motion.span
                  key={nextTapCount}
                  initial={nextTapCount > 0 ? { x: 0, scale: 0.85 } : false}
                  animate={nextTapCount > 0 ? { x: [0, 5, 0], scale: [0.85, 1.15, 1] } : { scale: 1 }}
                  transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
                  className="flex items-center justify-center"
                >
                  <SkipForward className="h-5 w-5 fill-current" />
                </motion.span>
              </motion.button>
            </div>

            {/* Secondary Shuffle / Close Lyrics / Repeat Row */}
            <div className="flex items-center justify-center gap-4">
              <motion.button
                whileHover={{ scale: 1.04 }}
                whileTap={{ scale: 0.91 }}
                transition={{ type: 'spring', stiffness: 400, damping: 20 }}
                type="button"
                onClick={() => {
                  setShuffleTapCount((c) => c + 1);
                  toggleShuffle();
                }}
                className={`h-11 px-5 rounded-full text-xs font-semibold flex items-center gap-2 transition-colors ${
                  isShuffled
                    ? 'bg-[#2C4B24] text-[#B7F2AC] ring-1 ring-[#8DE084]/40'
                    : 'bg-[#232623] hover:bg-[#2D312D] text-white/85'
                }`}
              >
                <motion.span
                  key={shuffleTapCount}
                  animate={shuffleTapCount > 0 ? { rotate: [0, -18, 12, 0], scale: [1, 1.2, 1] } : {}}
                  transition={{ duration: 0.3 }}
                  className="flex items-center justify-center"
                >
                  <Shuffle className="h-4 w-4" />
                </motion.span>
                <span>Shuffle</span>
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.07 }}
                whileTap={{ scale: 0.88, rotate: -8 }}
                transition={{ type: 'spring', stiffness: 420, damping: 20 }}
                type="button"
                onClick={closeLyrics}
                aria-label="Close Lyrics"
                className="h-12 w-12 rounded-full bg-[#ECEEE9] hover:bg-white text-[#121411] flex items-center justify-center shadow-lg transition-colors"
              >
                <MessageSquareText className="h-5 w-5" />
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.04 }}
                whileTap={{ scale: 0.91 }}
                transition={{ type: 'spring', stiffness: 400, damping: 20 }}
                type="button"
                onClick={() => {
                  setRepeatTapCount((c) => c + 1);
                  toggleRepeat();
                }}
                className={`h-11 px-5 rounded-full text-xs font-semibold flex items-center gap-2 transition-colors ${
                  repeatMode !== 'off'
                    ? 'bg-[#2C4B24] text-[#B7F2AC] ring-1 ring-[#8DE084]/40'
                    : 'bg-[#232623] hover:bg-[#2D312D] text-white/85'
                }`}
              >
                <motion.span
                  animate={{ rotate: repeatTapCount * 180 }}
                  transition={{ type: 'spring', stiffness: 320, damping: 20 }}
                  className="flex items-center justify-center"
                >
                  {repeatMode === 'one' ? (
                    <Repeat1 className="h-4 w-4" />
                  ) : (
                    <Repeat className="h-4 w-4" />
                  )}
                </motion.span>
                <span>{repeatMode === 'one' ? 'Repeat 1' : 'Repeat'}</span>
              </motion.button>
            </div>

            {/* Bottom 2 Emerald Output / Queue Pills */}
            <div className="grid grid-cols-2 gap-3 pt-1">
              <motion.button
                whileHover={{ scale: 1.02 }}
                whileTap={{ scale: 0.95 }}
                transition={{ type: 'spring', stiffness: 400, damping: 22 }}
                type="button"
                onClick={openQualityModal}
                className="p-2.5 rounded-full bg-[#2C621D] hover:bg-[#357524] flex items-center justify-between gap-2 transition-colors text-left"
              >
                <div className="flex items-center gap-2.5 min-w-0">
                  <div className="h-9 w-9 rounded-full bg-[#A5EB9B] text-[#11240C] flex items-center justify-center shrink-0">
                    {activeAudioOutput.category === 'bluetooth' ? (
                      <Bluetooth className="h-4.5 w-4.5" />
                    ) : activeAudioOutput.category === 'wired' ? (
                      <Headphones className="h-4.5 w-4.5" />
                    ) : (
                      <Speaker className="h-4.5 w-4.5" />
                    )}
                  </div>
                  <div className="min-w-0">
                    <p className="text-xs font-bold text-white truncate">
                      {activeAudioOutput.label}
                    </p>
                    <p className="text-[11px] text-[#CFF8C9] truncate">
                      {externalAudioConnected ? 'Connected' : `${audioQuality} kbps Master`}
                    </p>
                  </div>
                </div>
                <ChevronRight className="h-4 w-4 text-white/80 shrink-0" />
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.02 }}
                whileTap={{ scale: 0.95 }}
                transition={{ type: 'spring', stiffness: 400, damping: 22 }}
                type="button"
                onClick={openQueue}
                className="p-2.5 rounded-full bg-[#2C621D] hover:bg-[#357524] flex items-center justify-between gap-2 transition-colors text-left"
              >
                <div className="flex items-center gap-2.5 min-w-0">
                  <div className="h-9 w-9 rounded-full bg-[#A5EB9B] text-[#11240C] flex items-center justify-center shrink-0">
                    <ListMusic className="h-4.5 w-4.5" />
                  </div>
                  <div className="min-w-0">
                    <p className="text-xs font-bold text-white truncate">Queue</p>
                    <p className="text-[11px] text-[#CFF8C9] truncate tabular-nums">
                      {queue.length > 0 ? `${queueIndex + 1} of ${queue.length}` : 'Empty'}
                    </p>
                  </div>
                </div>
                <ChevronRight className="h-4 w-4 text-white/80 shrink-0" />
              </motion.button>
            </div>
          </footer>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
