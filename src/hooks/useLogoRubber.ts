import React, { useCallback, useEffect, useRef } from 'react';

interface UseLogoRubberOptions {
  activeKey?: string;
  onPauseChange?: (paused: boolean) => void;
}

const rubberCurve = (delta: number, maxOffset: number, power = 0.76, factor = 1.12): number => {
  if (delta === 0) return 0;
  const sign = delta >= 0 ? 1 : -1;
  const mag = Math.min(maxOffset, Math.pow(Math.abs(delta), power) * factor);
  return sign * mag;
};

const clamp = (val: number, min: number, max: number): number =>
  Math.max(min, Math.min(max, val));

export function useLogoRubber({ activeKey, onPauseChange }: UseLogoRubberOptions = {}) {
  const logoRef = useRef<HTMLDivElement>(null);
  const rafRef = useRef<number | null>(null);
  const pulseTimerRef = useRef<number | null>(null);
  const onPauseRef = useRef(onPauseChange);
  onPauseRef.current = onPauseChange;

  const stateRef = useRef({
    active: false,
    mode: 'touch' as 'touch' | 'mouse',
    startX: 0,
    startY: 0,
    maxDist: 0,
    lastTouchEndTime: 0,
  });

  const clearTimers = useCallback(() => {
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    if (pulseTimerRef.current !== null) {
      window.clearTimeout(pulseTimerRef.current);
      pulseTimerRef.current = null;
    }
  }, []);

  const applyElasticTransform = useCallback(
    (dx: number, dy: number, animateSnap: boolean) => {
      const el = logoRef.current;
      if (!el) return;

      el.style.transformOrigin = 'center center';
      el.style.transition = animateSnap
        ? 'transform 560ms cubic-bezier(0.22, 1.52, 0.36, 1)'
        : 'none';

      if (dx === 0 && dy === 0) {
        el.style.transform = 'translate3d(0px, 0px, 0px) scale(1, 1) rotate(0deg)';
        return;
      }

      const rx = rubberCurve(dx, 48);
      const ry = rubberCurve(dy, 58);

      const nx = Math.min(1, Math.abs(rx) / 48);
      const ny = Math.min(1, Math.abs(ry) / 58);

      // Volume-preserving elastic squash & stretch strictly on the hero logo
      const sx = clamp(1 + nx * 0.16 - ny * 0.065, 0.9, 1.18);
      const sy = clamp(1 + ny * 0.18 - nx * 0.055, 0.9, 1.2);
      const rot = clamp(rx * 0.05 * (ry >= 0 ? 1 : -1), -3.2, 3.2);

      el.style.transform = `translate3d(${rx.toFixed(2)}px, ${ry.toFixed(2)}px, 0px) scale(${sx.toFixed(4)}, ${sy.toFixed(4)}) rotate(${rot.toFixed(2)}deg)`;
    },
    []
  );

  const scheduleElasticFrame = useCallback(
    (dx: number, dy: number) => {
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current);
      rafRef.current = requestAnimationFrame(() => {
        applyElasticTransform(dx, dy, false);
      });
    },
    [applyElasticTransform]
  );

  const playTapSquash = useCallback(() => {
    const el = logoRef.current;
    if (!el) return;
    clearTimers();
    el.style.transformOrigin = 'center center';
    el.style.transition = 'transform 85ms cubic-bezier(0.2, 0, 0.4, 1)';
    el.style.transform = 'translate3d(0px, 2px, 0px) scale(1.06, 0.93) rotate(0deg)';

    pulseTimerRef.current = window.setTimeout(() => {
      applyElasticTransform(0, 0, true);
    }, 85);
  }, [applyElasticTransform, clearTimers]);

  const finishPull = useCallback(
    (allowTapSquash: boolean) => {
      const st = stateRef.current;
      if (!st.active) return;
      const maxDist = st.maxDist;
      st.active = false;
      st.maxDist = 0;
      onPauseRef.current?.(false);

      if (rafRef.current !== null) {
        cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }

      if (maxDist < 6 && allowTapSquash) {
        playTapSquash();
      } else {
        applyElasticTransform(0, 0, true);
      }
    },
    [applyElasticTransform, playTapSquash]
  );

  // Snap logo immediately to rest when hero slide switches
  useEffect(() => {
    stateRef.current.active = false;
    stateRef.current.maxDist = 0;
    clearTimers();
    const el = logoRef.current;
    if (el) {
      el.style.transition = 'none';
      el.style.transform = 'translate3d(0px, 0px, 0px) scale(1, 1) rotate(0deg)';
    }
  }, [activeKey, clearTimers]);

  const onTouchStart = useCallback(
    (e: React.TouchEvent) => {
      if (e.touches.length !== 1) return;
      clearTimers();
      const t = e.touches[0];
      const st = stateRef.current;
      st.active = true;
      st.mode = 'touch';
      st.startX = t.clientX;
      st.startY = t.clientY;
      st.maxDist = 0;
      onPauseRef.current?.(true);
    },
    [clearTimers]
  );

  const onTouchMove = useCallback(
    (e: React.TouchEvent) => {
      const st = stateRef.current;
      if (!st.active || st.mode !== 'touch' || e.touches.length !== 1) return;
      const t = e.touches[0];
      const dx = t.clientX - st.startX;
      const dy = t.clientY - st.startY;
      st.maxDist = Math.max(st.maxDist, Math.hypot(dx, dy));
      scheduleElasticFrame(dx, dy);
    },
    [scheduleElasticFrame]
  );

  const onTouchEnd = useCallback(() => {
    stateRef.current.lastTouchEndTime = Date.now();
    finishPull(true);
  }, [finishPull]);

  const onTouchCancel = useCallback(() => {
    finishPull(false);
  }, [finishPull]);

  const onMouseDown = useCallback(
    (e: React.MouseEvent) => {
      if (e.button !== 0) return;
      const st = stateRef.current;
      if (Date.now() - st.lastTouchEndTime < 500) return;
      clearTimers();
      st.active = true;
      st.mode = 'mouse';
      st.startX = e.clientX;
      st.startY = e.clientY;
      st.maxDist = 0;
      onPauseRef.current?.(true);
    },
    [clearTimers]
  );

  const onDragStart = useCallback((e: React.DragEvent) => {
    e.preventDefault();
  }, []);

  useEffect(() => {
    const handleMouseMove = (e: MouseEvent) => {
      const st = stateRef.current;
      if (!st.active || st.mode !== 'mouse') return;
      const dx = e.clientX - st.startX;
      const dy = e.clientY - st.startY;
      st.maxDist = Math.max(st.maxDist, Math.hypot(dx, dy));
      scheduleElasticFrame(dx, dy);
    };

    const handleMouseUp = () => {
      const st = stateRef.current;
      if (!st.active || st.mode !== 'mouse') return;
      finishPull(true);
    };

    const handleBlur = () => {
      finishPull(false);
    };

    window.addEventListener('mousemove', handleMouseMove);
    window.addEventListener('mouseup', handleMouseUp);
    window.addEventListener('blur', handleBlur);
    return () => {
      clearTimers();
      window.removeEventListener('mousemove', handleMouseMove);
      window.removeEventListener('mouseup', handleMouseUp);
      window.removeEventListener('blur', handleBlur);
    };
  }, [clearTimers, finishPull, scheduleElasticFrame]);

  return {
    logoRef,
    logoRubberHandlers: {
      onTouchStart,
      onTouchMove,
      onTouchEnd,
      onTouchCancel,
      onMouseDown,
      onDragStart,
    },
  };
}
