import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import { Loader2, Music2, ArrowDown, Sparkles, SlidersHorizontal, AlignCenter } from 'lucide-react';
import { useMusicProgress } from '../../state/MusicContext';
import { LyricsAnimationMode, LyricsData, SyncedLyricLine, WordTiming } from '../../types/music';
import { MetrolistPalette } from '../../utils/metrolistPalette';

const LYRICS_ANIM_MODES: LyricsAnimationMode[] = ['APPLE', 'KARAOKE', 'GLOW', 'SLIDE', 'FADE', 'NONE'];
const STORAGE_ANIM_MODE_KEY = 'avo_lyrics_anim_mode';
const STORAGE_LINE_ONLY_KEY = 'avo_lyrics_line_only';

const ANIM_MODE_LABELS: Record<LyricsAnimationMode, string> = {
  APPLE: 'Float',
  KARAOKE: 'Karaoke',
  GLOW: 'Glow',
  SLIDE: 'Slide',
  FADE: 'Fade',
  NONE: 'Classic',
};

function getCleanSourceLabel(lyricsData: LyricsData | null, hasWordSync: boolean): string {
  if (!lyricsData) return 'Synced';
  switch (lyricsData.granularity) {
    case 'syllable':
      return 'Syllable';
    case 'word':
      return 'Word Sync';
    case 'line':
      return 'Line Sync';
    case 'plain':
      return 'Lyrics';
    default:
      return hasWordSync ? 'Word Sync' : lyricsData.synced ? 'Line Sync' : 'Synced';
  }
}

function loadSavedAnimMode(): LyricsAnimationMode {
  try {
    const val = window.localStorage.getItem(STORAGE_ANIM_MODE_KEY) as LyricsAnimationMode | null;
    if (val && LYRICS_ANIM_MODES.includes(val)) return val;
  } catch {
    // ignore
  }
  return 'APPLE';
}

function loadSavedLineOnly(): boolean {
  try {
    return window.localStorage.getItem(STORAGE_LINE_ONLY_KEY) === '1';
  } catch {
    return false;
  }
}

function shouldAddTrailingSpace(words: WordTiming[], idx: number): boolean {
  if (idx >= words.length - 1) return false;
  const current = words[idx];
  if (typeof current.hasTrailingSpace === 'boolean') return current.hasTrailingSpace;
  return words[idx + 1]?.spaceBefore !== false;
}

interface MetrolistLyricsViewProps {
  lyricsData: LyricsData | null;
  loading: boolean;
  isPlaying: boolean;
  offsetSec?: number;
  expanded?: boolean;
  palette: MetrolistPalette;
  seekTo: (sec: number) => void;
  onOpenSources?: () => void;
}

interface WordToken {
  text: string;
  isSpace: boolean;
  startRatio: number;
  endRatio: number;
}

function tokenizeLine(text: string): WordToken[] {
  const parts = text.split(/(\s+)/);
  const totalLen = Math.max(1, text.length);
  let cursor = 0;
  return parts
    .filter((p) => p.length > 0)
    .map((part) => {
      const startRatio = cursor / totalLen;
      cursor += part.length;
      const endRatio = cursor / totalLen;
      return {
        text: part,
        isSpace: /^\s+$/.test(part),
        startRatio,
        endRatio,
      };
    });
}

function clamp01(v: number): number {
  return v < 0 ? 0 : v > 1 ? 1 : v;
}

const InterludeDots: React.FC<{ isPlaying: boolean; color: string }> = React.memo(
  ({ isPlaying, color }) => (
    <div className="flex items-center justify-center gap-3 py-3" aria-hidden="true">
      {[0, 1, 2].map((idx) => (
        <motion.span
          key={idx}
          animate={
            isPlaying
              ? { scale: [0.8, 1.18, 0.8], opacity: [0.28, 0.95, 0.28] }
              : { scale: 0.88, opacity: 0.34 }
          }
          transition={
            isPlaying
              ? {
                  duration: 1.45,
                  repeat: Infinity,
                  ease: 'easeInOut',
                  delay: idx * 0.22,
                }
              : { duration: 0.3 }
          }
          style={{ backgroundColor: color }}
          className="h-2.5 w-2.5 rounded-full shadow-[0_0_12px_rgba(255,255,255,0.28)]"
        />
      ))}
    </div>
  )
);

/**
 * Renders word/syllable-level lyrics across all 6 animation modes with
 * feathered gradient sweeps, subtle vertical lift, and CJK-safe spacing.
 */
const SyncedLineText: React.FC<{
  line: SyncedLyricLine;
  nextLineTime: number;
  currentTime: number;
  isActive: boolean;
  animationMode: LyricsAnimationMode;
  lineByLineOnly: boolean;
  palette: MetrolistPalette;
}> = React.memo(
  ({ line, nextLineTime, currentTime, isActive, animationMode, lineByLineOnly, palette }) => {
    const words = !lineByLineOnly && line.words && line.words.length > 0 ? line.words : null;

    if (words) {
      return (
        <span className="inline">
          {words.map((w, idx) => {
            const addSpace = shouldAddTrailingSpace(words, idx);
            const wStart = w.time;
            const nextWord = words[idx + 1];
            const wEnd =
              w.endTime && w.endTime > wStart
                ? w.endTime
                : nextWord
                  ? nextWord.time
                  : wStart + 0.42;
            const duration = Math.max(0.001, wEnd - wStart);
            const p = clamp01((currentTime - wStart) / duration);
            const isPassed = p >= 1;
            const isFuture = p <= 0;
            const pct = (p * 100).toFixed(1);
            const softEnd = Math.min(100, p * 100 + 22).toFixed(1);

            if (!isActive || animationMode === 'NONE') {
              return (
                <React.Fragment key={idx}>
                  <span
                    className={isActive && currentTime >= wStart ? 'text-white font-bold' : undefined}
                    style={
                      isActive && currentTime < wStart
                        ? { color: 'rgba(255,255,255,0.40)' }
                        : undefined
                    }
                  >
                    {w.text}
                  </span>
                  {addSpace ? ' ' : null}
                </React.Fragment>
              );
            }

            if (animationMode === 'FADE') {
              const alpha = isPassed ? 1 : isFuture ? 0.34 : 0.34 + 0.66 * (p * p * (3 - 2 * p));
              return (
                <React.Fragment key={idx}>
                  <span style={{ color: `rgba(255,255,255,${alpha.toFixed(3)})` }}>{w.text}</span>
                  {addSpace ? ' ' : null}
                </React.Fragment>
              );
            }

            if (isPassed) {
              const glowShadow =
                animationMode === 'GLOW' || animationMode === 'APPLE'
                  ? `0 0 18px ${palette.accentContainer}88, 0 0 10px rgba(255,255,255,0.42)`
                  : animationMode === 'KARAOKE' || animationMode === 'SLIDE'
                    ? '0 0 14px rgba(255,255,255,0.34)'
                    : undefined;
              return (
                <React.Fragment key={idx}>
                  <span
                    className="text-white font-bold"
                    style={{
                      textShadow: glowShadow,
                      transition: 'text-shadow 260ms ease-out',
                    }}
                  >
                    {w.text}
                  </span>
                  {addSpace ? ' ' : null}
                </React.Fragment>
              );
            }

            if (isFuture) {
              return (
                <React.Fragment key={idx}>
                  <span style={{ color: 'rgba(255,255,255,0.36)' }}>{w.text}</span>
                  {addSpace ? ' ' : null}
                </React.Fragment>
              );
            }

            const wave = Math.sin(p * Math.PI);
            const liftPx = animationMode === 'APPLE' ? -2.8 * wave : 0;
            const slideX = animationMode === 'SLIDE' ? (1 - p) * 3.2 : 0;
            const activeScale =
              animationMode === 'APPLE'
                ? 1 + 0.055 * wave
                : animationMode === 'GLOW'
                  ? 1 + 0.03 * wave
                  : 1;
            const activeShadow =
              animationMode === 'GLOW'
                ? `0 0 26px ${palette.accentContainer}CC, 0 0 14px rgba(255,255,255,0.78)`
                : animationMode === 'APPLE'
                  ? `0 0 18px ${palette.accentContainer}70, 0 0 10px rgba(255,255,255,0.52)`
                  : undefined;

            return (
              <React.Fragment key={idx}>
                <span
                  className="inline-block"
                  style={{
                    transform:
                      liftPx !== 0 || slideX !== 0 || activeScale !== 1
                        ? `translate3d(${slideX.toFixed(2)}px, ${liftPx.toFixed(2)}px, 0) scale(${activeScale.toFixed(3)})`
                        : undefined,
                    backgroundImage: `linear-gradient(90deg, #FFFFFF ${pct}%, rgba(255,255,255,0.34) ${softEnd}%)`,
                    WebkitBackgroundClip: 'text',
                    backgroundClip: 'text',
                    color: 'transparent',
                    WebkitTextFillColor: 'transparent',
                    textShadow: activeShadow,
                    willChange: 'transform',
                  }}
                >
                  {w.text}
                </span>
                {addSpace ? ' ' : null}
              </React.Fragment>
            );
          })}
        </span>
      );
    }

    // Line-level smooth sweep fallback (or user opted into Line-by-Line mode)
    if (isActive && !lineByLineOnly && animationMode !== 'NONE' && animationMode !== 'FADE') {
      const lineEnd = line.endTime && line.endTime > line.time ? line.endTime : nextLineTime;
      const spanSec = Math.max(0.45, lineEnd - line.time);
      const normalizedProgress = clamp01((currentTime - line.time) / spanSec);
      return (
        <ActiveSweepLine
          text={line.text}
          progress={normalizedProgress}
          animationMode={animationMode}
          accent={palette.accentContainer}
        />
      );
    }

    return <span>{line.text}</span>;
  }
);

const ActiveSweepLine: React.FC<{
  text: string;
  progress: number;
  animationMode: LyricsAnimationMode;
  accent: string;
}> = React.memo(({ text, progress, animationMode, accent }) => {
  const tokens = useMemo(() => tokenizeLine(text), [text]);
  const clamped = clamp01(progress);

  return (
    <span className="inline">
      {tokens.map((tok, i) => {
        if (tok.isSpace) {
          return <React.Fragment key={i}>{tok.text}</React.Fragment>;
        }
        if (clamped >= tok.endRatio) {
          return (
            <span
              key={i}
              className="text-white font-bold"
              style={{
                textShadow:
                  animationMode === 'GLOW'
                    ? `0 0 20px ${accent}88, 0 0 10px rgba(255,255,255,0.44)`
                    : '0 0 16px rgba(255, 255, 255, 0.36)',
              }}
            >
              {tok.text}
            </span>
          );
        }
        if (clamped <= tok.startRatio) {
          return (
            <span key={i} style={{ color: 'rgba(255, 255, 255, 0.36)' }}>
              {tok.text}
            </span>
          );
        }
        const span = Math.max(0.0001, tok.endRatio - tok.startRatio);
        const localP = clamp01((clamped - tok.startRatio) / span);
        const wordPct = localP * 100;
        const softEnd = Math.min(100, wordPct + 22);
        const wave = Math.sin(localP * Math.PI);
        const liftPx = animationMode === 'APPLE' ? -2.0 * wave : 0;
        const slideX = animationMode === 'SLIDE' ? (1 - localP) * 2.5 : 0;
        return (
          <span
            key={i}
            className="inline-block"
            style={{
              transform:
                liftPx !== 0 || slideX !== 0
                  ? `translate3d(${slideX.toFixed(2)}px, ${liftPx.toFixed(2)}px, 0)`
                  : undefined,
              backgroundImage: `linear-gradient(90deg, #FFFFFF ${wordPct.toFixed(1)}%, rgba(255, 255, 255, 0.36) ${softEnd.toFixed(1)}%)`,
              WebkitBackgroundClip: 'text',
              backgroundClip: 'text',
              color: 'transparent',
              WebkitTextFillColor: 'transparent',
            }}
          >
            {tok.text}
          </span>
        );
      })}
    </span>
  );
});

const LyricLineButton: React.FC<{
  line: SyncedLyricLine;
  idx: number;
  isActive: boolean;
  isPast: boolean;
  dist: number;
  nextLineTime: number;
  adjustedTime: number;
  animationMode: LyricsAnimationMode;
  lineByLineOnly: boolean;
  palette: MetrolistPalette;
  onSeekLine: (time: number) => void;
  setRef: (idx: number, el: HTMLButtonElement | null) => void;
}> = React.memo(
  ({
    line,
    idx,
    isActive,
    isPast,
    dist,
    nextLineTime,
    adjustedTime,
    animationMode,
    lineByLineOnly,
    palette,
    onSeekLine,
    setRef,
  }) => {
    const targetOpacity = isActive
      ? line.isBackground
        ? 0.88
        : 1
      : dist === 1
        ? 0.48
        : dist === 2
          ? 0.27
          : dist === 3
            ? 0.18
            : isPast
              ? 0.14
              : 0.15;
    const targetScale = isActive
      ? animationMode === 'APPLE'
        ? 1.055
        : 1.035
      : dist === 1
        ? 0.975
        : 0.945;
    const targetBlur = isActive ? 0 : dist === 1 ? 0.5 : dist === 2 ? 1.1 : 1.7;
    const targetY = isActive && animationMode === 'APPLE' ? -2 : 0;

    return (
      <button
        ref={(el) => setRef(idx, el)}
        type="button"
        onClick={() => onSeekLine(line.time)}
        style={{
          opacity: targetOpacity,
          transform: `translate3d(0, ${targetY}px, 0) scale(${targetScale})`,
          filter: targetBlur > 0 ? `blur(${targetBlur}px)` : 'none',
          transformOrigin: 'center center',
          transition:
            'transform 520ms cubic-bezier(0.22, 1, 0.36, 1), opacity 420ms cubic-bezier(0.22, 1, 0.36, 1), filter 420ms cubic-bezier(0.22, 1, 0.36, 1)',
          willChange: isActive || dist <= 2 ? 'transform, opacity' : 'auto',
        }}
        className={`w-full block text-center font-metrolist-serif text-[21px] sm:text-[26px] leading-[1.36] cursor-pointer outline-none select-none active:scale-95 hover:!opacity-90 hover:!blur-none ${
          isActive ? 'font-bold' : 'font-semibold'
        } ${
          line.isBackground ? 'italic text-white/75 text-[18px] sm:text-[21px]' : 'text-white'
        }`}
      >
        <SyncedLineText
          line={line}
          nextLineTime={nextLineTime}
          currentTime={isActive ? adjustedTime : line.time}
          isActive={isActive}
          animationMode={animationMode}
          lineByLineOnly={lineByLineOnly}
          palette={palette}
        />
        {line.transliteration && (
          <span
            className="block mt-1 text-[13px] sm:text-[14px] font-normal tracking-normal transition-opacity duration-300"
            style={{ color: isActive ? 'rgba(255,255,255,0.62)' : 'rgba(255,255,255,0.36)' }}
          >
            {line.transliteration}
          </span>
        )}
      </button>
    );
  },
  (prev, next) =>
    prev.line === next.line &&
    prev.isActive === next.isActive &&
    prev.isPast === next.isPast &&
    prev.dist === next.dist &&
    prev.animationMode === next.animationMode &&
    prev.lineByLineOnly === next.lineByLineOnly &&
    prev.palette === next.palette &&
    (!next.isActive || prev.adjustedTime === next.adjustedTime)
);

export const MetrolistLyricsView: React.FC<MetrolistLyricsViewProps> = React.memo(
  ({
    lyricsData,
    loading,
    isPlaying,
    offsetSec = 0,
    expanded = false,
    palette,
    seekTo,
    onOpenSources,
  }) => {
    const { currentTime } = useMusicProgress();
    const containerRef = useRef<HTMLDivElement | null>(null);
    const innerRef = useRef<HTMLDivElement | null>(null);
    const lineRefs = useRef<Array<HTMLButtonElement | null>>([]);
    const lineCentersRef = useRef<number[]>([]);
    const scrollCurrentRef = useRef<number>(0);
    const scrollTargetRef = useRef<number | null>(null);
    const scrollVelocityRef = useRef<number>(0);
    const isProgrammaticScrollRef = useRef<boolean>(false);

    const [animationMode, setAnimationMode] = useState<LyricsAnimationMode>(loadSavedAnimMode);
    const [lineByLineOnly, setLineByLineOnly] = useState<boolean>(loadSavedLineOnly);
    const [viewportPad, setViewportPad] = useState<number>(expanded ? 180 : 120);

    const setLineRef = useCallback((idx: number, el: HTMLButtonElement | null) => {
      lineRefs.current[idx] = el;
    }, []);

    const cycleAnimationMode = () => {
      setAnimationMode((prev) => {
        const next =
          LYRICS_ANIM_MODES[(LYRICS_ANIM_MODES.indexOf(prev) + 1) % LYRICS_ANIM_MODES.length];
        try {
          window.localStorage.setItem(STORAGE_ANIM_MODE_KEY, next);
        } catch {
          // ignore
        }
        return next;
      });
    };

    const toggleLineByLine = () => {
      setLineByLineOnly((prev) => {
        const next = !prev;
        try {
          window.localStorage.setItem(STORAGE_LINE_ONLY_KEY, next ? '1' : '0');
        } catch {
          // ignore
        }
        return next;
      });
    };

    // High-resolution frame-synced clock interpolation (delta-time capped)
    const anchorRef = useRef<{ time: number; perf: number }>({
      time: currentTime,
      perf: typeof performance !== 'undefined' ? performance.now() : 0,
    });
    const [smoothTime, setSmoothTime] = useState(currentTime);

    const manualScrollUntilRef = useRef(0);
    const scrollClearTimerRef = useRef<number | null>(null);
    const [userScrolledAway, setUserScrolledAway] = useState(false);

    useEffect(() => {
      return () => {
        if (scrollClearTimerRef.current !== null) {
          window.clearTimeout(scrollClearTimerRef.current);
        }
      };
    }, []);

    useEffect(() => {
      anchorRef.current = {
        time: currentTime,
        perf: performance.now(),
      };
      setSmoothTime(currentTime);
    }, [currentTime]);

    const hasWordSync = Boolean(lyricsData?.hasWordSync);
    const lines = lyricsData?.lines || [];
    const linesCount = lines.length;

    useEffect(() => {
      if (!isPlaying || !linesCount) {
        setSmoothTime(anchorRef.current.time);
        return;
      }

      let rafId = 0;
      const tick = (now: number) => {
        const elapsed = Math.min(0.35, Math.max(0, (now - anchorRef.current.perf) / 1000));
        setSmoothTime(anchorRef.current.time + elapsed);
        rafId = requestAnimationFrame(tick);
      };
      rafId = requestAnimationFrame(tick);
      return () => cancelAnimationFrame(rafId);
    }, [isPlaying, linesCount]);

    // Uniform offset applied identically to active-line index and word progress
    const adjustedTime = (isPlaying ? smoothTime : currentTime) + offsetSec;

    let activeIdx = -1;
    if (lines.length > 0) {
      for (let i = 0; i < lines.length; i++) {
        if (adjustedTime + 0.1 >= lines[i].time) {
          activeIdx = i;
        } else {
          break;
        }
      }
    }

    const firstStart = lines[0]?.time ?? 0;
    const showIntroDots = lines.length > 0 && firstStart > 1.8 && adjustedTime < firstStart - 0.35;

    // Measure container & cache line centers without per-frame layout thrashing
    const recomputeLineCenters = useCallback(() => {
      const container = containerRef.current;
      if (!container) return;
      const h = container.clientHeight;
      if (h > 0) {
        setViewportPad(Math.max(88, Math.round(h * 0.44)));
      }
      const centers: number[] = new Array(lineRefs.current.length);
      for (let i = 0; i < lineRefs.current.length; i++) {
        const el = lineRefs.current[i];
        if (el) {
          centers[i] = el.offsetTop + el.offsetHeight / 2;
        }
      }
      lineCentersRef.current = centers;
    }, []);

    useEffect(() => {
      manualScrollUntilRef.current = 0;
      setUserScrolledAway(false);
      scrollVelocityRef.current = 0;
      scrollTargetRef.current = null;
      const id = requestAnimationFrame(() => {
        recomputeLineCenters();
        const container = containerRef.current;
        if (container) {
          container.scrollTop = 0;
          scrollCurrentRef.current = 0;
        }
      });
      return () => cancelAnimationFrame(id);
    }, [lyricsData, recomputeLineCenters]);

    useEffect(() => {
      const container = containerRef.current;
      if (!container) return;
      recomputeLineCenters();
      const ro = new ResizeObserver(() => recomputeLineCenters());
      ro.observe(container);
      if (innerRef.current) ro.observe(innerRef.current);
      return () => ro.disconnect();
    }, [linesCount, expanded, recomputeLineCenters]);

    // Update target center whenever active line changes (never restarts RAF loop!)
    const activeIdxRef = useRef(-1);
    activeIdxRef.current = activeIdx;

    const computeDesiredScroll = useCallback((idx: number): number | null => {
      const container = containerRef.current;
      if (!container || idx < 0) return null;
      let center = lineCentersRef.current[idx];
      if (typeof center !== 'number' || Number.isNaN(center)) {
        const el = lineRefs.current[idx];
        if (!el) return null;
        center = el.offsetTop + el.offsetHeight / 2;
        lineCentersRef.current[idx] = center;
      }
      const maxScroll = Math.max(0, container.scrollHeight - container.clientHeight);
      return Math.max(0, Math.min(maxScroll, center - container.clientHeight / 2));
    }, []);

    useEffect(() => {
      if (activeIdx < 0) return;
      if (performance.now() < manualScrollUntilRef.current) return;
      const desired = computeDesiredScroll(activeIdx);
      if (desired !== null) {
        scrollTargetRef.current = desired;
      }
    }, [activeIdx, viewportPad, computeDesiredScroll]);

    // Single persistent critically-damped spring scroll loop (zero stutter on rapid lines)
    useEffect(() => {
      if (!linesCount) return;
      let rafId = 0;
      let lastTs = performance.now();

      const step = (now: number) => {
        const dt = Math.min(0.05, Math.max(0.001, (now - lastTs) / 1000));
        lastTs = now;

        const container = containerRef.current;
        const target = scrollTargetRef.current;
        if (container && target !== null && now >= manualScrollUntilRef.current) {
          const current = container.scrollTop;
          // Sync internal tracker if user/browser adjusted scroll externally
          if (Math.abs(current - scrollCurrentRef.current) > 2.5) {
            scrollCurrentRef.current = current;
            scrollVelocityRef.current = 0;
          }
          const diff = target - scrollCurrentRef.current;
          if (Math.abs(diff) > 0.35 || Math.abs(scrollVelocityRef.current) > 1.5) {
            // Critically damped spring (omega = 6.2 rad/s -> silky smooth ~0.55s settle, zero bounce)
            const omega = 6.2;
            const springForce = diff * omega * omega;
            const dampingForce = scrollVelocityRef.current * (2 * omega);
            scrollVelocityRef.current += (springForce - dampingForce) * dt;
            scrollCurrentRef.current += scrollVelocityRef.current * dt;

            const maxScroll = Math.max(0, container.scrollHeight - container.clientHeight);
            scrollCurrentRef.current = Math.max(0, Math.min(maxScroll, scrollCurrentRef.current));

            isProgrammaticScrollRef.current = true;
            container.scrollTop = scrollCurrentRef.current;
            isProgrammaticScrollRef.current = false;
          } else {
            scrollCurrentRef.current = target;
            scrollVelocityRef.current = 0;
            isProgrammaticScrollRef.current = true;
            container.scrollTop = target;
            isProgrammaticScrollRef.current = false;
            scrollTargetRef.current = null;
          }
        }
        rafId = requestAnimationFrame(step);
      };

      rafId = requestAnimationFrame(step);
      return () => cancelAnimationFrame(rafId);
    }, [linesCount]);

    const handleManualGesture = useCallback(() => {
      manualScrollUntilRef.current = performance.now() + 3600;
      scrollTargetRef.current = null;
      scrollVelocityRef.current = 0;
      setUserScrolledAway(true);
      if (scrollClearTimerRef.current !== null) {
        window.clearTimeout(scrollClearTimerRef.current);
      }
      scrollClearTimerRef.current = window.setTimeout(() => {
        setUserScrolledAway(false);
        const desired = computeDesiredScroll(activeIdxRef.current);
        if (desired !== null) {
          scrollCurrentRef.current = containerRef.current?.scrollTop ?? desired;
          scrollTargetRef.current = desired;
        }
      }, 3650);
    }, [computeDesiredScroll]);

    const handleScroll = useCallback(() => {
      if (isProgrammaticScrollRef.current) return;
      if (containerRef.current) {
        scrollCurrentRef.current = containerRef.current.scrollTop;
      }
    }, []);

    const handleSeekLine = useCallback(
      (lineTime: number) => {
        manualScrollUntilRef.current = 0;
        if (scrollClearTimerRef.current !== null) {
          window.clearTimeout(scrollClearTimerRef.current);
        }
        setUserScrolledAway(false);
        seekTo(Math.max(0, lineTime - offsetSec));
      },
      [offsetSec, seekTo]
    );

    const resumeSyncScroll = useCallback(() => {
      manualScrollUntilRef.current = 0;
      if (scrollClearTimerRef.current !== null) {
        window.clearTimeout(scrollClearTimerRef.current);
      }
      setUserScrolledAway(false);
      const container = containerRef.current;
      const desired = computeDesiredScroll(activeIdxRef.current);
      if (container && desired !== null) {
        scrollCurrentRef.current = container.scrollTop;
        scrollVelocityRef.current = 0;
        scrollTargetRef.current = desired;
      }
    }, [computeDesiredScroll]);

    if (loading) {
      return (
        <div className="flex-1 flex flex-col items-center justify-center gap-3 text-white/60 min-h-[180px]">
          <Loader2 className="h-7 w-7 animate-spin" style={{ color: palette.accentContainer }} />
          <p className="text-xs font-medium">Loading synced lyrics...</p>
        </div>
      );
    }

    if (!lines.length) {
      return (
        <div className="flex-1 overflow-y-auto px-4 py-8 flex flex-col items-center justify-center text-center gap-4 min-h-[180px] no-scrollbar">
          <Music2 className="h-9 w-9 text-white/35" />
          <p className="font-metrolist-serif text-lg sm:text-xl font-bold text-white/82 whitespace-pre-line leading-relaxed max-w-md">
            {lyricsData?.plainLyrics || 'Lyrics are not available for this track.'}
          </p>
          {onOpenSources && (
            <button
              type="button"
              onClick={onOpenSources}
              style={{
                backgroundColor: palette.tonalContainer,
                color: palette.onTonalContent,
              }}
              className="mt-2 px-4 py-2 rounded-full text-xs font-semibold flex items-center gap-2 active:scale-95 transition-transform"
            >
              <SlidersHorizontal className="h-3.5 w-3.5" />
              <span>Change Source</span>
            </button>
          )}
        </div>
      );
    }

    const syncLabel = getCleanSourceLabel(lyricsData, hasWordSync);
    const showSparkle = lyricsData?.granularity === 'syllable' || hasWordSync || lyricsData?.granularity === 'word';

    return (
      <div className="relative flex-1 min-h-0 flex flex-col">
        {/* Clean generic sync + animation controls (no third-party branding) */}
        <div className="flex flex-wrap items-center justify-center gap-1.5 pb-2 shrink-0">
          {onOpenSources && (
            <button
              type="button"
              onClick={onOpenSources}
              style={{
                backgroundColor: 'rgba(255, 255, 255, 0.08)',
                borderColor: 'rgba(255, 255, 255, 0.12)',
              }}
              className="px-3 py-1 rounded-full text-[11px] font-medium text-white/84 hover:text-white flex items-center gap-1.5 border backdrop-blur-md transition-all active:scale-95"
            >
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400" />
              <span>{syncLabel}</span>
              {showSparkle && <Sparkles className="h-2.5 w-2.5 text-amber-300" />}
            </button>
          )}

          <button
            type="button"
            onClick={cycleAnimationMode}
            title="Switch lyrics animation"
            style={{
              backgroundColor: 'rgba(255, 255, 255, 0.07)',
              borderColor: 'rgba(255, 255, 255, 0.12)',
            }}
            className="px-2.5 py-1 rounded-full text-[10.5px] font-semibold tracking-wide text-white/82 hover:text-white border backdrop-blur-md transition-all active:scale-95"
          >
            {ANIM_MODE_LABELS[animationMode]}
          </button>

          <button
            type="button"
            onClick={toggleLineByLine}
            title="Toggle line-by-line mode"
            style={{
              backgroundColor: lineByLineOnly ? palette.accentContainer : 'rgba(255, 255, 255, 0.07)',
              borderColor: lineByLineOnly ? palette.accentContainer : 'rgba(255, 255, 255, 0.12)',
              color: lineByLineOnly ? palette.onAccentContent : 'rgba(255,255,255,0.80)',
            }}
            className="px-2.5 py-1 rounded-full text-[10.5px] font-semibold flex items-center gap-1 border backdrop-blur-md transition-all active:scale-95"
          >
            <AlignCenter className="h-2.5 w-2.5" />
            <span>{lineByLineOnly ? 'Line Only' : 'Word Sync'}</span>
          </button>
        </div>

        <div
          ref={containerRef}
          onScroll={handleScroll}
          onWheel={handleManualGesture}
          onTouchMove={handleManualGesture}
          style={{
            maskImage:
              'linear-gradient(to bottom, transparent 0%, black 15%, black 85%, transparent 100%)',
            WebkitMaskImage:
              'linear-gradient(to bottom, transparent 0%, black 15%, black 85%, transparent 100%)',
            overscrollBehavior: 'contain',
          }}
          className="relative flex-1 overflow-y-auto px-4 no-scrollbar text-center"
        >
          <div
            ref={innerRef}
            style={{ paddingTop: viewportPad, paddingBottom: viewportPad }}
            className={expanded ? 'relative space-y-7' : 'relative space-y-6'}
          >
            <AnimatePresence>
              {showIntroDots && (
                <motion.div
                  initial={{ opacity: 0, scale: 0.9 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.9 }}
                  transition={{ duration: 0.28 }}
                >
                  <InterludeDots isPlaying={isPlaying} color={palette.accentContainer} />
                </motion.div>
              )}
            </AnimatePresence>

            {lines.map((line, idx) => {
              const isActive = idx === activeIdx;
              const isPast = activeIdx >= 0 && idx < activeIdx;
              const dist = activeIdx >= 0 ? Math.abs(idx - activeIdx) : idx + 1;
              return (
                <LyricLineButton
                  key={`${line.time}-${idx}`}
                  line={line}
                  idx={idx}
                  isActive={isActive}
                  isPast={isPast}
                  dist={dist}
                  nextLineTime={lines[idx + 1]?.time ?? line.time + 4}
                  adjustedTime={adjustedTime}
                  animationMode={animationMode}
                  lineByLineOnly={lineByLineOnly}
                  palette={palette}
                  onSeekLine={handleSeekLine}
                  setRef={setLineRef}
                />
              );
            })}
          </div>
        </div>

        <AnimatePresence>
          {userScrolledAway && activeIdx >= 0 && (
            <motion.button
              initial={{ opacity: 0, y: 10, scale: 0.92 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: 10, scale: 0.92 }}
              transition={{ type: 'spring', stiffness: 420, damping: 28 }}
              type="button"
              onClick={resumeSyncScroll}
              style={{
                backgroundColor: palette.accentContainer,
                color: palette.onAccentContent,
              }}
              className="absolute bottom-3 left-1/2 -translate-x-1/2 z-20 h-8 px-4 rounded-full text-xs font-bold flex items-center gap-1.5 shadow-lg outline-none active:scale-95 transition-transform"
            >
              <ArrowDown className="h-3.5 w-3.5" />
              <span>Sync Lyrics</span>
            </motion.button>
          )}
        </AnimatePresence>
      </div>
    );
  }
);
