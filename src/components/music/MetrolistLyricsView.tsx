import React, { useEffect, useMemo, useRef, useState } from 'react';
import { motion } from 'motion/react';
import { Loader2, Music2, ArrowDown } from 'lucide-react';
import { useMusicProgress } from '../../state/MusicContext';
import { LyricsData } from '../../types/music';
import { MetrolistPalette } from '../../utils/metrolistPalette';

interface MetrolistLyricsViewProps {
  lyricsData: LyricsData | null;
  loading: boolean;
  isPlaying: boolean;
  offsetSec?: number;
  expanded?: boolean;
  palette: MetrolistPalette;
  seekTo: (sec: number) => void;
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

const ActiveSweepLine: React.FC<{
  text: string;
  progress: number; // 0..1
}> = ({ text, progress }) => {
  const tokens = useMemo(() => tokenizeLine(text), [text]);
  const clamped = Math.max(0, Math.min(1, progress));

  return (
    <span className="inline">
      {tokens.map((tok, i) => {
        if (tok.isSpace) {
          return <React.Fragment key={i}>{tok.text}</React.Fragment>;
        }
        if (clamped >= tok.endRatio) {
          return (
            <span key={i} className="text-white">
              {tok.text}
            </span>
          );
        }
        if (clamped <= tok.startRatio) {
          return (
            <span key={i} style={{ color: 'rgba(255, 255, 255, 0.40)' }}>
              {tok.text}
            </span>
          );
        }
        const span = Math.max(0.0001, tok.endRatio - tok.startRatio);
        const wordPct = Math.max(0, Math.min(100, ((clamped - tok.startRatio) / span) * 100));
        const softEnd = Math.min(100, wordPct + 16);
        return (
          <span
            key={i}
            style={{
              backgroundImage: `linear-gradient(90deg, #ffffff ${wordPct.toFixed(1)}%, rgba(255, 255, 255, 0.40) ${softEnd.toFixed(1)}%)`,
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
  ({ lyricsData, loading, isPlaying, offsetSec = 0, expanded = false, palette, seekTo }) => {
    const { currentTime } = useMusicProgress();
    const containerRef = useRef<HTMLDivElement | null>(null);
    const lineRefs = useRef<Array<HTMLButtonElement | null>>([]);

    // Anchor timestamp for 60fps local interpolation between audio timeupdate events
    const anchorRef = useRef<{ time: number; perf: number }>({
      time: currentTime,
      perf: typeof performance !== 'undefined' ? performance.now() : 0,
    });
    const [smoothTime, setSmoothTime] = useState(currentTime);

    // Manual scroll hold so user browsing lyrics doesn't fight auto-centering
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

    useEffect(() => {
      if (!isPlaying || !lyricsData?.lines?.length) {
        setSmoothTime(currentTime);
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
    }, [isPlaying, lyricsData?.lines?.length, currentTime]);

    const adjustedTime = smoothTime + offsetSec;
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

    // Reset manual scroll lock whenever track lyrics change
    useEffect(() => {
      manualScrollUntilRef.current = 0;
      setUserScrolledAway(false);
    }, [lyricsData]);

    // Smooth critically damped spring-like scroll loop centering the active lyric line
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
          const desiredTop = Math.max(
            0,
            Math.min(
              maxScroll,
              relativeTop + elRect.height / 2 - container.clientHeight * 0.42
            )
          );
          const diff = desiredTop - container.scrollTop;

          if (Math.abs(diff) > 0.6) {
            const dt = Math.min(0.05, Math.max(0.004, (now - lastTs) / 1000));
            const alpha = 1 - Math.exp(-8.5 * dt);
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
      manualScrollUntilRef.current = performance.now() + 3600;
      setUserScrolledAway(true);
      if (scrollClearTimerRef.current !== null) {
        window.clearTimeout(scrollClearTimerRef.current);
      }
      scrollClearTimerRef.current = window.setTimeout(() => {
        setUserScrolledAway(false);
      }, 3650);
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
        const desiredTop = Math.max(
          0,
          Math.min(maxScroll, relativeTop + elRect.height / 2 - container.clientHeight * 0.42)
        );
        container.scrollTo({ top: desiredTop, behavior: 'smooth' });
      }
    };

    if (loading) {
      return (
        <div className="flex-1 flex flex-col items-center justify-center gap-3 text-white/60 min-h-[180px]">
          <Loader2 className="h-7 w-7 animate-spin" style={{ color: palette.accentContainer }} />
          <p className="text-xs font-medium">Loading lyrics...</p>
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
        </div>
      );
    }

    return (
      <div className="relative flex-1 min-h-0 flex flex-col">
        <div
          ref={containerRef}
          onWheel={handleUserScrollGesture}
          onTouchStart={handleUserScrollGesture}
          onPointerDown={handleUserScrollGesture}
          style={{
            maskImage:
              'linear-gradient(to bottom, transparent 0%, black 14%, black 84%, transparent 100%)',
            WebkitMaskImage:
              'linear-gradient(to bottom, transparent 0%, black 14%, black 84%, transparent 100%)',
          }}
          className={`flex-1 overflow-y-auto px-4 no-scrollbar text-center ${
            expanded ? 'py-24 space-y-7' : 'py-16 space-y-6'
          }`}
        >
          {lines.map((line, idx) => {
            const isActive = idx === activeIdx;
            const dist = activeIdx >= 0 ? Math.abs(idx - activeIdx) : 2;
            const targetOpacity = isActive ? 1 : dist === 1 ? 0.48 : dist === 2 ? 0.30 : 0.22;
            const targetScale = isActive ? 1.05 : dist === 1 ? 0.97 : 0.94;
            const targetBlur = isActive ? 'blur(0px)' : dist === 1 ? 'blur(0.35px)' : 'blur(1px)';

            let lineProgress = 0;
            if (isActive) {
              const nextTime = lines[idx + 1]?.time ?? line.time + 4.2;
              const span = Math.max(0.7, Math.min(12, nextTime - line.time));
              lineProgress = Math.max(0, Math.min(1, (adjustedTime - line.time) / span));
            }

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
                  filter: targetBlur,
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
                className="w-full block text-center font-metrolist-serif text-[21px] sm:text-[24px] leading-[1.35] font-bold text-white cursor-pointer outline-none select-none will-change-transform"
              >
                {isActive ? <ActiveSweepLine text={line.text} progress={lineProgress} /> : line.text}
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
            className="absolute bottom-3 left-1/2 -translate-x-1/2 z-20 h-8 px-3.5 rounded-full text-xs font-bold flex items-center gap-1.5 shadow-lg outline-none"
          >
            <ArrowDown className="h-3.5 w-3.5" />
            <span>Sync Lyrics</span>
          </motion.button>
        )}
      </div>
    );
  }
);
