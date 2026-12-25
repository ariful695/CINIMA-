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
): string {
  if (sweepRad <= 0.004) return '';
  const steps = Math.max(24, Math.ceil((sweepRad * 180) / Math.PI / 1.8));
  const taperRad = Math.min(0.2, sweepRad * 0.28);
  let d = '';

  for (let i = 0; i <= steps; i++) {
    const t = i / steps;
    const localAngle = t * sweepRad;
    const theta = startAngleRad + localAngle;
    const edgeDist = Math.min(localAngle, sweepRad - localAngle);
    const taper = taperRad > 0.001 ? Math.min(1, edgeDist / taperRad) : 1;
    const smoothTaper = taper * taper * (3 - 2 * taper);

    const wave = Math.sin(waveCount * localAngle - phase);
    const r = baseRadius + amplitude * smoothTaper * wave;
    const x = cx + r * Math.cos(theta);
    const y = cy + r * Math.sin(theta);

    d += i === 0 ? `M${x.toFixed(2)} ${y.toFixed(2)}` : ` L${x.toFixed(2)} ${y.toFixed(2)}`;
  }
  return d;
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

function mixHexColor(hexA: string, hexB: string, ratioB: number): string {
  const parse = (hex: string): [number, number, number] => {
    const clean = hex.replace('#', '');
    if (clean.length !== 6) return [48, 49, 59];
    return [
      parseInt(clean.slice(0, 2), 16),
      parseInt(clean.slice(2, 4), 16),
      parseInt(clean.slice(4, 6), 16),
    ];
  };
  const [ar, ag, ab] = parse(hexA);
  const [br, bg, bb] = parse(hexB);
  const t = Math.max(0, Math.min(1, ratioB));
  const r = Math.round(ar + (br - ar) * t);
  const g = Math.round(ag + (bg - ag) * t);
  const b = Math.round(ab + (bb - ab) * t);
  return `#${r.toString(16).padStart(2, '0')}${g.toString(16).padStart(2, '0')}${b.toString(16).padStart(2, '0')}`;
}

const CircularProgressArtwork: React.FC<{
  trackId: string;
  coverUrl: string;
  title: string;
  isPlaying: boolean;
  accentColor: string;
  trackColor: string;
}> = React.memo(({ trackId, coverUrl, title, isPlaying, accentColor, trackColor }) => {
  const { currentTime, duration } = useMusicProgress();
  const targetProgress =
    duration > 0 ? Math.max(0, Math.min(1, currentTime / duration)) : 0;

  const size = 54;
  const cx = size / 2;
  const cy = size / 2;
  const strokeWidth = 3.35;
  const baseRadius = 23.2;
  const baseWaveAmplitude = 1.65;
  const playingWaveBoost = 0.25;
  const waveCount = 9;

  const activePathRef = useRef<SVGPathElement | null>(null);
  const trackPathRef = useRef<SVGPathElement | null>(null);
  const targetProgressRef = useRef(targetProgress);
  const isPlayingRef = useRef(isPlaying);
  const phaseRef = useRef(0);
  const displayBoostRef = useRef(isPlaying ? 1 : 0);
  const displayProgressRef = useRef(targetProgress);
  const rafIdRef = useRef<number>(0);
  const lastTsRef = useRef<number>(0);

  targetProgressRef.current = targetProgress;
  isPlayingRef.current = isPlaying;

  useEffect(() => {
    displayProgressRef.current = targetProgressRef.current;
    phaseRef.current = 0;
  }, [trackId]);

  useEffect(() => {
    lastTsRef.current = performance.now();

    const drawPaths = (prog: number, boost: number, phase: number) => {
      const startAngle = -Math.PI / 2;
      const sweepRad = prog * Math.PI * 2;
      const gapRad = 0.22;
      const amp = baseWaveAmplitude + playingWaveBoost * boost;

      if (trackPathRef.current) {
        if (prog <= 0.002) {
          trackPathRef.current.setAttribute(
            'd',
            buildPlainArcPath(cx, cy, baseRadius, startAngle, Math.PI * 2 - 0.001)
          );
        } else if (prog >= 0.94) {
          trackPathRef.current.setAttribute('d', '');
        } else {
          const remStart = startAngle + sweepRad + gapRad;
          const remSweep = Math.PI * 2 - sweepRad - gapRad * 2;
          trackPathRef.current.setAttribute(
            'd',
            remSweep > 0.08 ? buildPlainArcPath(cx, cy, baseRadius, remStart, remSweep) : ''
          );
        }
      }

      if (activePathRef.current) {
        if (prog > 0.002 && sweepRad > 0.01) {
          activePathRef.current.setAttribute(
            'd',
            buildWavyArcPath(cx, cy, baseRadius, startAngle, sweepRad, amp, phase, waveCount)
          );
        } else {
          activePathRef.current.setAttribute('d', '');
        }
      }
    };

    const step = (now: number) => {
      const dt = Math.min(0.05, Math.max(0.001, (now - lastTsRef.current) / 1000));
      lastTsRef.current = now;

      const playing = isPlayingRef.current;
      const tgtProg = targetProgressRef.current;
      const tgtBoost = playing ? 1 : 0;

      const boostBlend = 1 - Math.exp(-7.5 * dt);
      displayBoostRef.current += (tgtBoost - displayBoostRef.current) * boostBlend;

      const progDiff = tgtProg - displayProgressRef.current;
      if (Math.abs(progDiff) > 0.2) {
        displayProgressRef.current = tgtProg;
      } else {
        displayProgressRef.current += progDiff * (1 - Math.exp(-10 * dt));
      }

      if (playing || displayBoostRef.current > 0.02) {
        phaseRef.current = (phaseRef.current + dt * 3.1) % (Math.PI * 2);
      }

      drawPaths(displayProgressRef.current, displayBoostRef.current, phaseRef.current);

      const shouldContinue =
        playing ||
        Math.abs(tgtBoost - displayBoostRef.current) > 0.015 ||
        Math.abs(tgtProg - displayProgressRef.current) > 0.002;

      if (shouldContinue) {
        rafIdRef.current = requestAnimationFrame(step);
      } else {
        rafIdRef.current = 0;
      }
    };

    drawPaths(displayProgressRef.current, displayBoostRef.current, phaseRef.current);

    if (!rafIdRef.current) {
      rafIdRef.current = requestAnimationFrame(step);
    }

    return () => {
      if (rafIdRef.current) {
        cancelAnimationFrame(rafIdRef.current);
        rafIdRef.current = 0;
      }
    };
  }, [isPlaying, trackId]);

  useEffect(() => {
    if (isPlayingRef.current || rafIdRef.current) return;
    displayProgressRef.current = targetProgress;
    const startAngle = -Math.PI / 2;
    const sweepRad = targetProgress * Math.PI * 2;
    const gapRad = 0.22;
    const amp = baseWaveAmplitude;

    if (trackPathRef.current) {
      if (targetProgress <= 0.002) {
        trackPathRef.current.setAttribute(
          'd',
          buildPlainArcPath(cx, cy, baseRadius, startAngle, Math.PI * 2 - 0.001)
        );
      } else if (targetProgress >= 0.94) {
        trackPathRef.current.setAttribute('d', '');
      } else {
        const remStart = startAngle + sweepRad + gapRad;
        const remSweep = Math.PI * 2 - sweepRad - gapRad * 2;
        trackPathRef.current.setAttribute(
          'd',
          remSweep > 0.08 ? buildPlainArcPath(cx, cy, baseRadius, remStart, remSweep) : ''
        );
      }
    }
    if (activePathRef.current) {
      activePathRef.current.setAttribute(
        'd',
        targetProgress > 0.002 && sweepRad > 0.01
          ? buildWavyArcPath(cx, cy, baseRadius, startAngle, sweepRad, amp, phaseRef.current, waveCount)
          : ''
      );
    }
  }, [targetProgress, trackId]);

  return (
    <div className="relative h-[54px] w-[54px] shrink-0 flex items-center justify-center">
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
          strokeWidth={strokeWidth * 0.92}
          strokeLinecap="round"
          opacity={0.72}
        />
        <path
          ref={activePathRef}
          fill="none"
          stroke={accentColor}
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
      <MusicArtwork
        src={coverUrl}
        alt={title}
        variant="cookie"
        className="h-[37px] w-[37px]"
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

  const visible = Boolean(currentTrack && !isPlayerOpen && !isLyricsOpen);

  const pillSurfaceColor = mixHexColor(palette.miniPlayerContainer, '#343540', 0.56);
  const tonalCircleColor = mixHexColor(palette.tonalContainer, '#474854', 0.52);
  const activeAccentColor = palette.isMonochrome ? '#D9DBE3' : palette.accentContainer;
  const onActiveColor = palette.isMonochrome ? '#262730' : palette.onAccentContent;
  const inactiveRingColor = mixHexColor(palette.inactiveTrack, '#636572', 0.45);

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
    <AnimatePresence>
      {visible && currentTrack && (
        <motion.div
          key="music-mini-player-pill"
          initial={{ y: 26, scale: 0.95, opacity: 0 }}
          animate={{ y: 0, scale: 1, opacity: 1 }}
          exit={{ y: 20, scale: 0.93, opacity: 0 }}
          transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
          className="fixed bottom-[74px] lg:bottom-4 inset-x-3 lg:left-72 lg:right-6 z-40 max-w-xl lg:max-w-2xl mx-auto select-none will-change-transform"
        >
          <motion.div
            whileTap={{ scale: 0.982 }}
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
          backgroundColor: `${pillSurfaceColor}C8`,
          transform: dragOffset !== 0 ? `translate3d(${dragOffset}px, 0, 0)` : undefined,
        }}
        className="rust-glass-surface overflow-hidden rounded-full cursor-pointer transition-[transform,background-color] duration-200 px-2.5 py-2 flex items-center justify-between gap-3 touch-pan-y outline-none focus-visible:ring-2 focus-visible:ring-white/40 [tap-highlight-color:transparent]"
      >
        {/* Left: Circular Wavy Progress Ring + Scalloped Cookie Artwork + Title & Artist */}
        <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
          <CircularProgressArtwork
            trackId={currentTrack.id}
            coverUrl={currentTrack.coverUrl}
            title={currentTrack.title}
            isPlaying={isPlaying}
            accentColor={activeAccentColor}
            trackColor={inactiveRingColor}
          />

          <AnimatePresence mode="wait" initial={false}>
            <motion.div
              key={currentTrack.id}
              initial={{ opacity: 0, x: 8 }}
              animate={{ opacity: 1, x: 0 }}
              exit={{ opacity: 0, x: -8 }}
              transition={{ duration: 0.16, ease: [0.22, 1, 0.36, 1] }}
              className="min-w-0 flex-1 overflow-hidden pr-1"
            >
              <h4
                style={{ color: palette.miniPlayerText }}
                className="font-metrolist-serif text-[15px] sm:text-[16px] font-bold truncate leading-tight"
              >
                {currentTrack.title}
              </h4>
              <p
                style={{ color: palette.miniPlayerSubText }}
                className="text-[12.5px] font-normal truncate mt-0.5 leading-tight opacity-80"
              >
                {currentTrack.artist}
              </p>
            </motion.div>
          </AnimatePresence>
        </div>

        {/* Right: Prev Circle | Larger Light Full-Circle Play/Pause | Next Circle */}
        <div
          className="flex items-center gap-1.5 shrink-0"
          onClick={(e) => e.stopPropagation()}
          onPointerDown={(e) => e.stopPropagation()}
        >
          <motion.button
            whileTap={{ scale: 0.9 }}
            type="button"
            onClick={playPrevious}
            aria-label="Previous track"
            style={{ backgroundColor: `${tonalCircleColor}B8` }}
            className="relative z-10 h-11 w-11 rounded-full border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_6px_16px_rgba(0,0,0,0.35)] backdrop-blur-md hover:brightness-115 flex items-center justify-center text-[#F1F5F9] transition-[filter,transform] outline-none"
          >
            <SkipBack className="h-[19px] w-[19px] fill-current" />
          </motion.button>

          <motion.button
            whileTap={{ scale: 0.92 }}
            type="button"
            onClick={togglePlayPause}
            aria-label={isPlaying ? 'Pause' : 'Play'}
            style={{
              backgroundColor: activeAccentColor,
              color: onActiveColor,
            }}
            className="relative z-10 h-[46px] w-[46px] rounded-full border border-white/45 shadow-[inset_0_1.5px_0_rgba(255,255,255,0.72),0_8px_22px_rgba(0,0,0,0.42)] flex items-center justify-center hover:brightness-105 transition-[filter,transform] overflow-hidden outline-none"
          >
            <AnimatePresence mode="wait" initial={false}>
              <motion.span
                key={isPlaying ? 'pause' : 'play'}
                initial={{ scale: 0.72, opacity: 0 }}
                animate={{ scale: 1, opacity: 1 }}
                exit={{ scale: 0.72, opacity: 0 }}
                transition={{ duration: 0.14 }}
                className="flex items-center justify-center"
              >
                {isPlaying ? (
                  <Pause className="h-[20px] w-[20px] fill-current" />
                ) : (
                  <Play className="h-[20px] w-[20px] fill-current translate-x-[1px]" />
                )}
              </motion.span>
            </AnimatePresence>
          </motion.button>

          <motion.button
            whileTap={{ scale: 0.9 }}
            type="button"
            onClick={playNext}
            aria-label="Next track"
            style={{ backgroundColor: `${tonalCircleColor}B8` }}
            className="relative z-10 h-11 w-11 rounded-full border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_6px_16px_rgba(0,0,0,0.35)] backdrop-blur-md hover:brightness-115 flex items-center justify-center text-[#F1F5F9] transition-[filter,transform] outline-none"
          >
            <SkipForward className="h-[19px] w-[19px] fill-current" />
          </motion.button>
        </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
