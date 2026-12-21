import React, { useEffect, useMemo, useRef, useState } from 'react';
import { motion } from 'motion/react';
import { Loader2, Music2, ArrowDown, Sparkles, SlidersHorizontal, AlignCenter } from 'lucide-react';
import { useMusicProgress } from '../../state/MusicContext';
import { LyricsAnimationMode, LyricsData, SyncedLyricLine, WordTiming } from '../../types/music';
import { MetrolistPalette } from '../../utils/metrolistPalette';

const LYRICS_ANIM_MODES: LyricsAnimationMode[] = ['APPLE', 'KARAOKE', 'GLOW', 'SLIDE', 'FADE', 'NONE'];
const STORAGE_ANIM_MODE_KEY = 'avo_lyrics_anim_mode';
const STORAGE_LINE_ONLY_KEY = 'avo_lyrics_line_only';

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

/**
 * Renders word/syllable-level lyrics across all 6 animation modes:
 * NONE, FADE, KARAOKE, GLOW, APPLE, SLIDE.
 * Preserves exact CJK spacing via `hasTrailingSpace` (no forced gaps between tokens).
 */
const SyncedLineText: React.FC<{
  line: SyncedLyricLine;
  nextLineTime: number;
  currentTime: number;
  isActive: boolean;
  animationMode: LyricsAnimationMode;
  lineByLineOnly: boolean;
  palette: MetrolistPalette;
}> = React.memo(({ line, nextLineTime, currentTime, isActive, animationMode, lineByLineOnly, palette }) => {
  const words = !lineByLineOnly && line.words && line.words.length > 0 ? line.words : null;

  if (words) {
    return (
      <span className="inline">
        {words.map((w, idx) => {
          const addSpace = shouldAddTrailingSpace(words, idx);
          const wStart = w.time;
          const nextWord = words[idx + 1];
          const wEnd = w.endTime && w.endTime > wStart ? w.endTime : nextWord ? nextWord.time : wStart + 0.42;
          const duration = Math.max(0.001, wEnd - wStart);
          const p = clamp01((currentTime - wStart) / duration);
          const isPassed = p >= 1;
          const isFuture = p <= 0;
          const pct = (p * 100).toFixed(1);
          const softEnd = Math.min(100, p * 100 + 14).toFixed(1);

          if (!isActive || animationMode === 'NONE') {
            return (
              <React.Fragment key={idx}>
                <span
                  className={isActive && currentTime >= wStart ? 'text-white font-bold' : undefined}
                  style={isActive && currentTime < wStart ? { color: 'rgba(255,255,255,0.40)' } : undefined}
                >
                  {w.text}
                </span>
                {addSpace ? ' ' : null}
              </React.Fragment>
            );
          }

          if (animationMode === 'FADE') {
            const alpha = isPassed ? 1 : isFuture ? 0.34 : 0.34 + 0.66 * p;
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
                <span className="text-white font-bold" style={glowShadow ? { textShadow: glowShadow } : undefined}>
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

          // Active in-flight token
          const liftPx = animationMode === 'APPLE' ? -2.2 * Math.sin(p * Math.PI) : 0;
          const slideX = animationMode === 'SLIDE' ? (1 - p) * 2.5 : 0;
          const activeScale = animationMode === 'APPLE' ? 1 + 0.045 * Math.sin(p * Math.PI) : 1;
          const activeShadow =
            animationMode === 'GLOW'
              ? `0 0 24px ${palette.accentContainer}CC, 0 0 12px rgba(255,255,255,0.75)`
              : animationMode === 'APPLE'
                ? '0 0 16px rgba(255,255,255,0.58)'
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
                  backgroundImage: `linear-gradient(90deg, #FFFFFF ${pct}%, rgba(255,255,255,0.36) ${softEnd}%)`,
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

  // Line-level fallback (or user opted into Line-by-Line mode)
  if (isActive && !lineByLineOnly && animationMode !== 'NONE' && animationMode !== 'FADE') {
    const lineEnd = line.endTime && line.endTime > line.time ? line.endTime : nextLineTime;
    const spanSec = Math.max(0.45, lineEnd - line.time);
    const normalizedProgress = clamp01((currentTime - line.time) / spanSec);
    return <ActiveSweepLine text={line.text} progress={normalizedProgress} />;
  }

  return <span>{line.text}</span>;
});

const ActiveSweepLine: React.FC<{
  text: string;
  progress: number;
}> = ({ text, progress }) => {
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
              style={{ textShadow: '0 0 16px rgba(255, 255, 255, 0.38)' }}
            >
              {tok.text}
            </span>
          );
        }
        if (clamped <= tok.startRatio) {
          return (
            <span key={i} style={{ color: 'rgba(255, 255, 255, 0.38)' }}>
              {tok.text}
            </span>
          );
        }
        const span = Math.max(0.0001, tok.endRatio - tok.startRatio);
        const wordPct = clamp01((clamped - tok.startRatio) / span) * 100;
        const softEnd = Math.min(100, wordPct + 14);
        return (
          <span
            key={i}
            style={{
              backgroundImage: `linear-gradient(90deg, #FFFFFF ${wordPct.toFixed(1)}%, rgba(255, 255, 255, 0.38) ${softEnd.toFixed(1)}%)`,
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
};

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
    const lineRefs = useRef<Array<HTMLButtonElement | null>>([]);

    const [animationMode, setAnimationMode] = useState<LyricsAnimationMode>(loadSavedAnimMode);
    const [lineByLineOnly, setLineByLineOnly] = useState<boolean>(loadSavedLineOnly);

    const cycleAnimationMode = () => {
      setAnimationMode((prev) => {
        const next = LYRICS_ANIM_MODES[(LYRICS_ANIM_MODES.indexOf(prev) + 1) % LYRICS_ANIM_MODES.length];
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
    const linesCount = lyricsData?.lines?.length || 0;

    useEffect(() => {
      if (!isPlaying || !linesCount) {
        setSmoothTime(anchorRef.current.time);
        return;
      }

      let rafId = 0;
      const tick = (now: number) => {
        // Delta-time cap keeps interpolation stable across tab switches / stutters
        const elapsed = Math.min(0.35, Math.max(0, (now - anchorRef.current.perf) / 1000));
        setSmoothTime(anchorRef.current.time + elapsed);
        rafId = requestAnimationFrame(tick);
      };
      rafId = requestAnimationFrame(tick);
      return () => cancelAnimationFrame(rafId);
    }, [isPlaying, linesCount]);

    // Uniform offset applied to both active-line selection and word progress
    const adjustedTime = (isPlaying ? smoothTime : currentTime) + offsetSec;
    const lines = lyricsData?.lines || [];

    let activeIdx = -1;
    if (lines.length > 0) {
      for (let i = 0; i < lines.length; i++) {
        if (adjustedTime + 0.08 >= lines[i].time) {
          activeIdx = i;
        } else {
          break;
        }
      }
    }

    useEffect(() => {
      manualScrollUntilRef.current = 0;
      setUserScrolledAway(false);
    }, [lyricsData]);

    // True viewport centering: offset = (H_viewport / 2) - (H_activeItem / 2)
    const targetScrollIdxRef = useRef<number>(-1);
    targetScrollIdxRef.current = activeIdx;

    useEffect(() => {
      if (!lines.length || activeIdx < 0) return;

      let rafId = 0;
      let lastTs = performance.now();

      const animateScroll = (now: number) => {
        const container = containerRef.current;
        const idx = targetScrollIdxRef.current;
        const activeEl = idx >= 0 ? lineRefs.current[idx] : null;

        if (container && activeEl && now >= manualScrollUntilRef.current) {
          const containerRect = container.getBoundingClientRect();
          const elRect = activeEl.getBoundingClientRect();
          const relativeTop = elRect.top - containerRect.top + container.scrollTop;
          const maxScroll = Math.max(0, container.scrollHeight - container.clientHeight);
          const centerOffset = container.clientHeight / 2 - elRect.height / 2;
          const desiredTop = Math.max(0, Math.min(maxScroll, relativeTop - centerOffset));
          const diff = desiredTop - container.scrollTop;

          if (Math.abs(diff) > 0.6) {
            const dt = Math.min(0.05, Math.max(0.004, (now - lastTs) / 1000));
            const alpha = 1 - Math.exp(-8.8 * dt);
            container.scrollTop += diff * alpha;
            lastTs = now;
            rafId = requestAnimationFrame(animateScroll);
            return;
          } else {
            container.scrollTop = desiredTop;
          }
        }
        lastTs = now;
      };

      rafId = requestAnimationFrame(animateScroll);
      return () => cancelAnimationFrame(rafId);
    }, [activeIdx, expanded, lines.length]);

    const handleUserScrollGesture = () => {
      manualScrollUntilRef.current = performance.now() + 3800;
      setUserScrolledAway(true);
      if (scrollClearTimerRef.current !== null) {
        window.clearTimeout(scrollClearTimerRef.current);
      }
      scrollClearTimerRef.current = window.setTimeout(() => {
        setUserScrolledAway(false);
      }, 3850);
    };

    const resumeSyncScroll = () => {
      manualScrollUntilRef.current = 0;
      setUserScrolledAway(false);
      const container = containerRef.current;
      const activeEl = activeIdx >= 0 ? lineRefs.current[activeIdx] : null;
      if (container && activeEl) {
        const containerRect = container.getBoundingClientRect();
        const elRect = activeEl.getBoundingClientRect();
        const relativeTop = elRect.top - containerRect.top + container.scrollTop;
        const maxScroll = Math.max(0, container.scrollHeight - container.clientHeight);
        const centerOffset = container.clientHeight / 2 - elRect.height / 2;
        const desiredTop = Math.max(0, Math.min(maxScroll, relativeTop - centerOffset));
        container.scrollTo({ top: desiredTop, behavior: 'smooth' });
      }
    };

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

    const providerName = lyricsData?.provider || 'BetterLyrics';
    const granularityLabel =
      lyricsData?.granularity === 'syllable'
        ? 'Syllable'
        : hasWordSync || lyricsData?.granularity === 'word'
          ? 'Word'
          : 'Line';

    return (
      <div className="relative flex-1 min-h-0 flex flex-col">
        {/* Compact Provider + Animation Mode + Line-by-Line controls */}
        <div className="flex flex-wrap items-center justify-center gap-1.5 pb-2 shrink-0">
          {onOpenSources && (
            <button
              type="button"
              onClick={onOpenSources}
              style={{
                backgroundColor: 'rgba(255, 255, 255, 0.08)',
                borderColor: 'rgba(255, 255, 255, 0.12)',
              }}
              className="px-3 py-1 rounded-full text-[11px] font-medium text-white/82 hover:text-white flex items-center gap-1.5 border backdrop-blur-md transition-all active:scale-95"
            >
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400" />
              <span>{providerName}</span>
              {(granularityLabel === 'Syllable' || granularityLabel === 'Word') && (
                <span className="flex items-center gap-0.5 text-amber-300 font-semibold">
                  <Sparkles className="h-2.5 w-2.5" />
                  {granularityLabel}
                </span>
              )}
            </button>
          )}

          <button
            type="button"
            onClick={cycleAnimationMode}
            title="Cycle lyrics animation mode"
            style={{
              backgroundColor: 'rgba(255, 255, 255, 0.07)',
              borderColor: 'rgba(255, 255, 255, 0.12)',
            }}
            className="px-2.5 py-1 rounded-full text-[10.5px] font-semibold tracking-wide text-white/80 hover:text-white border backdrop-blur-md transition-all active:scale-95"
          >
            {animationMode}
          </button>

          <button
            type="button"
            onClick={toggleLineByLine}
            title="Toggle line-by-line mode"
            style={{
              backgroundColor: lineByLineOnly ? palette.accentContainer : 'rgba(255, 255, 255, 0.07)',
              borderColor: lineByLineOnly ? palette.accentContainer : 'rgba(255, 255, 255, 0.12)',
              color: lineByLineOnly ? palette.onAccentContent : 'rgba(255,255,255,0.78)',
            }}
            className="px-2.5 py-1 rounded-full text-[10.5px] font-semibold flex items-center gap-1 border backdrop-blur-md transition-all active:scale-95"
          >
            <AlignCenter className="h-2.5 w-2.5" />
            <span>{lineByLineOnly ? 'Line Only' : 'Word Sync'}</span>
          </button>
        </div>

        <div
          ref={containerRef}
          onWheel={handleUserScrollGesture}
          onTouchStart={handleUserScrollGesture}
          onPointerDown={handleUserScrollGesture}
          style={{
            maskImage:
              'linear-gradient(to bottom, transparent 0%, black 14%, black 86%, transparent 100%)',
            WebkitMaskImage:
              'linear-gradient(to bottom, transparent 0%, black 14%, black 86%, transparent 100%)',
          }}
          className={`flex-1 overflow-y-auto px-4 no-scrollbar text-center ${
            expanded ? 'py-28 space-y-7' : 'py-20 space-y-6'
          }`}
        >
          {lines.map((line, idx) => {
            const isActive = idx === activeIdx;
            const dist = activeIdx >= 0 ? Math.abs(idx - activeIdx) : 2;
            const targetOpacity = isActive ? 1 : dist === 1 ? 0.46 : dist === 2 ? 0.28 : 0.19;
            const targetScale = isActive ? 1.05 : dist === 1 ? 0.98 : 0.95;

            return (
              <motion.button
                key={`${line.time}-${idx}`}
                ref={(el) => {
                  lineRefs.current[idx] = el;
                }}
                type="button"
                onClick={() => {
                  manualScrollUntilRef.current = 0;
                  setUserScrolledAway(false);
                  seekTo(Math.max(0, line.time - offsetSec));
                }}
                initial={false}
                animate={{
                  opacity: targetOpacity,
                  scale: targetScale,
                }}
                whileHover={{ opacity: isActive ? 1 : 0.72 }}
                whileTap={{ scale: 0.96 }}
                transition={{
                  type: 'spring',
                  stiffness: 240,
                  damping: 26,
                  mass: 0.9,
                }}
                style={{ transformOrigin: 'center center' }}
                className={`w-full block text-center font-metrolist-serif text-[21px] sm:text-[25px] leading-[1.38] cursor-pointer outline-none select-none ${
                  isActive ? 'font-bold' : 'font-semibold'
                } ${line.isBackground ? 'italic text-white/70 text-[18px] sm:text-[21px]' : 'text-white'}`}
              >
                <SyncedLineText
                  line={line}
                  nextLineTime={lines[idx + 1]?.time ?? line.time + 4}
                  currentTime={adjustedTime}
                  isActive={isActive}
                  animationMode={animationMode}
                  lineByLineOnly={lineByLineOnly}
                  palette={palette}
                />
                {line.transliteration && (
                  <span className="block mt-1 text-[13px] sm:text-[14px] font-normal text-white/55 tracking-normal">
                    {line.transliteration}
                  </span>
                )}
              </motion.button>
            );
          })}
        </div>

        {userScrolledAway && activeIdx >= 0 && (
          <motion.button
            initial={{ opacity: 0, y: 8, scale: 0.92 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 8 }}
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
      </div>
    );
  }
);
