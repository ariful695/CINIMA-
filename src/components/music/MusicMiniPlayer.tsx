import React, { useEffect, useRef, useState } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import { Play, Pause, SkipBack, SkipForward } from 'lucide-react';
import { useMusic, useMusicProgress } from '../../state/MusicContext';
import { useMetrolistPalette } from '../../utils/metrolistPalette';
import { MusicArtwork } from './MusicArtwork';

function buildWavyArcPath(
  cx: number,
  cy: number,
  baseRadius: number,
  startAngleRad: number,
  sweepRad: number,
  amplitude: number,
  phase: number,
  waveCount: number
): { path: string; tipX: number; tipY: number } {
  if (sweepRad <= 0.004) return { path: '', tipX: cx, tipY: cy - baseRadius };
  const steps = Math.max(24, Math.ceil((sweepRad * 180) / Math.PI / 1.8));
  const taperRad = Math.min(0.24, sweepRad * 0.3);
  let d = '';
  let tipX = cx;
  let tipY = cy - baseRadius;

  for (let i = 0; i <= steps; i++) {
    const t = i / steps;
    const localAngle = t * sweepRad;
    const theta = startAngleRad + localAngle;
    const edgeDist = Math.min(localAngle, sweepRad - localAngle);
    const taper = taperRad > 0.001 ? Math.min(1, edgeDist / taperRad) : 1;
    const smoothTaper = taper * taper * (3 - 2 * taper);

    // Expressive dual-harmonic wave: fluid liquid motion matching Metrolist
    const wave =
      Math.sin(waveCount * localAngle - phase) * 0.82 +
      Math.sin(waveCount * 2 * localAngle + phase * 0.7) * 0.18;
    const r = baseRadius + amplitude * smoothTaper * wave;
    const x = cx + r * Math.cos(theta);
    const y = cy + r * Math.sin(theta);

    if (i === 0) {
      d += `M${x.toFixed(2)} ${y.toFixed(2)}`;
    } else {
      d += ` L${x.toFixed(2)} ${y.toFixed(2)}`;
    }

    if (i === steps) {
      tipX = x;
      tipY = y;
    }
  }
  return { path: d, tipX, tipY };
}

function buildPlainArcPath(
  cx: number,
  cy: number,
  radius: number,
  startAngleRad: number,
  sweepRad: number
): string {
  if (sweepRad <= 0.01) return '';
  if (sweepRad >= Math.PI * 2 - 0.01) {
    return `M${(cx + radius).toFixed(2)} ${cy.toFixed(2)} A${radius} ${radius} 0 1 1 ${(cx - radius).toFixed(2)} ${cy.toFixed(2)} A${radius} ${radius} 0 1 1 ${(cx + radius).toFixed(2)} ${cy.toFixed(2)}`;
  }
  const endAngle = startAngleRad + sweepRad;
  const x1 = cx + radius * Math.cos(startAngleRad);
  const y1 = cy + radius * Math.sin(startAngleRad);
  const x2 = cx + radius * Math.cos(endAngle);
  const y2 = cy + radius * Math.sin(endAngle);
  const largeArc = sweepRad > Math.PI ? 1 : 0;
  return `M${x1.toFixed(2)} ${y1.toFixed(2)} A${radius} ${radius} 0 ${largeArc} 1 ${x2.toFixed(2)} ${y2.toFixed(2)}`;
}

const CircularProgressArtwork: React.FC<{
  coverUrl: string;
  title: string;
  isPlaying: boolean;
  accentColor: string;
  trackColor: string;
}> = React.memo(({ coverUrl, title, isPlaying, accentColor, trackColor }) => {
  const { currentTime, duration } = useMusicProgress();
  const targetProgress =
    duration > 0 ? Math.max(0, Math.min(1, currentTime / duration)) : 0;

  const size = 52;
  const cx = size / 2;
  const cy = size / 2;
  const strokeWidth = 2.8;
  const baseRadius = 22.2;
  const maxAmplitude = 1.95;
  const waveCount = 7.5;

  const activePathRef = useRef<SVGPathElement | null>(null);
  const trackPathRef = useRef<SVGPathElement | null>(null);
  const tipCircleRef = useRef<SVGCircleElement | null>(null);
  const targetProgressRef = useRef(targetProgress);
  const isPlayingRef = useRef(isPlaying);
  const phaseRef = useRef(0);
  const displayAmpRef = useRef(isPlaying ? maxAmplitude : 0);
  const displayProgressRef = useRef(targetProgress);
  const rafIdRef = useRef<number>(0);
  const lastTsRef = useRef<number>(0);

  targetProgressRef.current = targetProgress;
  isPlayingRef.current = isPlaying;

  useEffect(() => {
    lastTsRef.current = performance.now();

    const step = (now: number) => {
      const dt = Math.min(0.05, Math.max(0.001, (now - lastTsRef.current) / 1000));
      lastTsRef.current = now;

      const playing = isPlayingRef.current;
      const tgtProg = targetProgressRef.current;
      const tgtAmp = playing ? maxAmplitude : 0;

      const ampBlend = 1 - Math.exp(-7.5 * dt);
      displayAmpRef.current += (tgtAmp - displayAmpRef.current) * ampBlend;

      const progDiff = tgtProg - displayProgressRef.current;
      if (Math.abs(progDiff) > 0.2) {
        displayProgressRef.current = tgtProg;
      } else {
        displayProgressRef.current += progDiff * (1 - Math.exp(-9.5 * dt));
      }

      if (playing || displayAmpRef.current > 0.02) {
        phaseRef.current = (phaseRef.current + dt * 3.6) % (Math.PI * 2);
      }

      const startAngle = -Math.PI / 2;
      const sweepRad = displayProgressRef.current * Math.PI * 2;
      const activeEl = activePathRef.current;
      const trackEl = trackPathRef.current;
      const tipEl = tipCircleRef.current;

      if (activeEl) {
        if (sweepRad > 0.012) {
          const wavy = buildWavyArcPath(
            cx,
            cy,
            baseRadius,
            startAngle,
            sweepRad,
            displayAmpRef.current,
            phaseRef.current,
            waveCount
          );
          activeEl.setAttribute('d', wavy.path);
          if (tipEl) {
            tipEl.setAttribute('cx', wavy.tipX.toFixed(2));
            tipEl.setAttribute('cy', wavy.tipY.toFixed(2));
            tipEl.setAttribute('opacity', displayProgressRef.current > 0.02 ? '1' : '0');
          }
        } else {
          activeEl.setAttribute('d', '');
          if (tipEl) tipEl.setAttribute('opacity', '0');
        }
      }

      if (trackEl) {
        if (displayProgressRef.current <= 0.008) {
          trackEl.setAttribute(
            'd',
            buildPlainArcPath(cx, cy, baseRadius, startAngle, Math.PI * 2 - 0.005)
          );
        } else if (displayProgressRef.current >= 0.965) {
          trackEl.setAttribute('d', '');
        } else {
          const gapRad = 0.12;
          const remStart = startAngle + sweepRad + gapRad;
          const remSweep = Math.PI * 2 - sweepRad - gapRad * 2;
          trackEl.setAttribute(
            'd',
            remSweep > 0.04
              ? buildPlainArcPath(cx, cy, baseRadius, remStart, remSweep)
              : ''
          );
        }
      }

      const shouldContinue =
        playing ||
        Math.abs(tgtAmp - displayAmpRef.current) > 0.015 ||
        Math.abs(tgtProg - displayProgressRef.current) > 0.002;

      if (shouldContinue) {
        rafIdRef.current = requestAnimationFrame(step);
      } else {
        rafIdRef.current = 0;
      }
    };

    if (!rafIdRef.current) {
      rafIdRef.current = requestAnimationFrame(step);
    }

    return () => {
      if (rafIdRef.current) {
        cancelAnimationFrame(rafIdRef.current);
        rafIdRef.current = 0;
      }
    };
  }, [isPlaying]);

  // Redraw immediately when targetProgress updates while paused
  useEffect(() => {
    if (isPlayingRef.current || rafIdRef.current) return;
    displayProgressRef.current = targetProgress;
    const startAngle = -Math.PI / 2;
    const sweepRad = targetProgress * Math.PI * 2;
    if (activePathRef.current) {
      if (sweepRad > 0.012) {
        const wavy = buildWavyArcPath(
          cx,
          cy,
          baseRadius,
          startAngle,
          sweepRad,
          displayAmpRef.current,
          phaseRef.current,
          waveCount
        );
        activePathRef.current.setAttribute('d', wavy.path);
        if (tipCircleRef.current) {
          tipCircleRef.current.setAttribute('cx', wavy.tipX.toFixed(2));
          tipCircleRef.current.setAttribute('cy', wavy.tipY.toFixed(2));
          tipCircleRef.current.setAttribute('opacity', targetProgress > 0.02 ? '1' : '0');
        }
      } else {
        activePathRef.current.setAttribute('d', '');
        if (tipCircleRef.current) tipCircleRef.current.setAttribute('opacity', '0');
      }
    }
    if (trackPathRef.current) {
      if (targetProgress <= 0.008) {
        trackPathRef.current.setAttribute(
          'd',
          buildPlainArcPath(cx, cy, baseRadius, startAngle, Math.PI * 2 - 0.005)
        );
      } else if (targetProgress >= 0.965) {
        trackPathRef.current.setAttribute('d', '');
      } else {
        const gapRad = 0.12;
        const remStart = startAngle + sweepRad + gapRad;
        const remSweep = Math.PI * 2 - sweepRad - gapRad * 2;
        trackPathRef.current.setAttribute(
          'd',
          remSweep > 0.04
            ? buildPlainArcPath(cx, cy, baseRadius, remStart, remSweep)
            : ''
        );
      }
    }
  }, [targetProgress]);

  return (
    <div className="relative h-[52px] w-[52px] shrink-0 flex items-center justify-center">
      <svg
        width={size}
        height={size}
        viewBox={`0 0 ${size} ${size}`}
        className="absolute inset-0 pointer-events-none"
        aria-hidden="true"
      >
        <path
          ref={trackPathRef}
          fill="none"
          stroke={trackColor}
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          opacity={0.42}
        />
        <path
          ref={activePathRef}
          fill="none"
          stroke={accentColor}
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeLinejoin="round"
          className="filter drop-shadow-[0_0_3px_rgba(255,255,255,0.22)]"
        />
        <circle
          ref={tipCircleRef}
          r={2.2}
          fill={accentColor}
          opacity={0}
          className="transition-opacity duration-150"
        />
      </svg>
      {/* 12 o'clock accent indicator dot matching Metrolist MiniPlayer */}
      <span
        aria-hidden="true"
        className="absolute top-[1.5px] left-1/2 -translate-x-1/2 h-1.5 w-1.5 rounded-full pointer-events-none shadow-sm"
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
            isPlaying={isPlaying}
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
