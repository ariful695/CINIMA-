import React, { useCallback, useEffect, useRef } from 'react';

interface UseHeroSwipeOptions {
  slideCount: number;
  onNext: () => void;
  onPrev: () => void;
  onPauseChange?: (paused: boolean) => void;
}

export function useHeroSwipe({
  slideCount,
  onNext,
  onPrev,
  onPauseChange,
}: UseHeroSwipeOptions) {
  const swipeTrackRef = useRef<HTMLDivElement>(null);
  const stateRef = useRef({
    active: false,
    mode: 'touch' as 'touch' | 'mouse',
    startX: 0,
    startY: 0,
    lastX: 0,
    lastY: 0,
    startTime: 0,
    lock: 'none' as 'none' | 'horizontal' | 'vertical',
    startedOnLogo: false,
    lastTouchEndTime: 0,
    suppressClickUntil: 0,
  });

  const slideCountRef = useRef(slideCount);
  slideCountRef.current = slideCount;
  const onNextRef = useRef(onNext);
  onNextRef.current = onNext;
  const onPrevRef = useRef(onPrev);
  onPrevRef.current = onPrev;
  const onPauseRef = useRef(onPauseChange);
  onPauseRef.current = onPauseChange;

  const setTrackOffset = useCallback((dx: number, animateSnap: boolean) => {
    const el = swipeTrackRef.current;
    if (!el) return;
    if (animateSnap) {
      el.style.transition = 'transform 260ms cubic-bezier(0.22, 1, 0.36, 1)';
      el.style.transform = 'translate3d(0px, 0px, 0px)';
    } else {
      // Subtle damped rubber follow so finger swing feels responsive without breaking full-bleed edges
      const clamped = Math.max(-44, Math.min(44, dx * 0.28));
      el.style.transition = 'none';
      el.style.transform = `translate3d(${clamped.toFixed(1)}px, 0px, 0px)`;
    }
  }, []);

  const finishGesture = useCallback(
    (endX: number, endY: number) => {
      const st = stateRef.current;
      if (!st.active) return;

      const wasLogo = st.startedOnLogo;
      st.active = false;
      st.startedOnLogo = false;
      onPauseRef.current?.(false);
      if (!wasLogo) {
        setTrackOffset(0, true);
      }

      const dx = endX - st.startX;
      const dy = endY - st.startY;
      const absDx = Math.abs(dx);
      const absDy = Math.abs(dy);
      const elapsed = Date.now() - st.startTime;

      const horizontalRatio = wasLogo ? 1.4 : 1.1;
      const isHorizontalIntent =
        st.lock === 'horizontal' ||
        (st.lock === 'none' && absDx > 16 && absDx > absDy * horizontalRatio);

      if (isHorizontalIntent && absDx > 12) {
        st.suppressClickUntil = Date.now() + 280;
      }

      const metDistance = absDx >= (wasLogo ? 52 : 34);
      const metFlick = absDx >= (wasLogo ? 36 : 20) && elapsed <= 260;

      if (slideCountRef.current > 1 && isHorizontalIntent && (metDistance || metFlick)) {
        if (dx < 0) {
          onNextRef.current();
        } else {
          onPrevRef.current();
        }
      }

      st.lock = 'none';
    },
    [setTrackOffset]
  );

  const onTouchStart = useCallback((e: React.TouchEvent) => {
    if (e.touches.length !== 1) return;
    const t = e.touches[0];
    const st = stateRef.current;
    st.active = true;
    st.mode = 'touch';
    st.startX = t.clientX;
    st.startY = t.clientY;
    st.lastX = t.clientX;
    st.lastY = t.clientY;
    st.startTime = Date.now();
    st.lock = 'none';
    st.startedOnLogo = Boolean(
      (e.target as HTMLElement | null)?.closest('[data-hero-logo="true"]')
    );
    onPauseRef.current?.(true);
  }, []);

  const onTouchMove = useCallback(
    (e: React.TouchEvent) => {
      const st = stateRef.current;
      if (!st.active || st.mode !== 'touch' || e.touches.length !== 1) return;
      const t = e.touches[0];
      st.lastX = t.clientX;
      st.lastY = t.clientY;

      const dx = t.clientX - st.startX;
      const dy = t.clientY - st.startY;
      const absDx = Math.abs(dx);
      const absDy = Math.abs(dy);

      if (st.lock === 'none') {
        if (absDx < 8 && absDy < 8) return;
        if (absDx > absDy * (st.startedOnLogo ? 1.4 : 1.05)) {
          st.lock = 'horizontal';
        } else {
          st.lock = 'vertical';
          return;
        }
      }

      if (st.lock === 'horizontal' && !st.startedOnLogo) {
        setTrackOffset(dx, false);
      }
    },
    [setTrackOffset]
  );

  const onTouchEnd = useCallback(
    (e: React.TouchEvent) => {
      const st = stateRef.current;
      st.lastTouchEndTime = Date.now();
      const changed = e.changedTouches?.[0];
      const endX = changed ? changed.clientX : st.lastX;
      const endY = changed ? changed.clientY : st.lastY;
      finishGesture(endX, endY);
    },
    [finishGesture]
  );

  const onTouchCancel = useCallback(() => {
    const st = stateRef.current;
    const wasLogo = st.startedOnLogo;
    st.active = false;
    st.lock = 'none';
    st.startedOnLogo = false;
    onPauseRef.current?.(false);
    if (!wasLogo) {
      setTrackOffset(0, true);
    }
  }, [setTrackOffset]);

  const onMouseDown = useCallback((e: React.MouseEvent) => {
    if (e.button !== 0) return;
    const st = stateRef.current;
    // Ignore synthesized mouse events right after touch
    if (Date.now() - st.lastTouchEndTime < 500) return;

    st.active = true;
    st.mode = 'mouse';
    st.startX = e.clientX;
    st.startY = e.clientY;
    st.lastX = e.clientX;
    st.lastY = e.clientY;
    st.startTime = Date.now();
    st.lock = 'none';
    st.startedOnLogo = Boolean(
      (e.target as HTMLElement | null)?.closest('[data-hero-logo="true"]')
    );
    onPauseRef.current?.(true);
  }, []);

  useEffect(() => {
    const handleWindowMouseMove = (e: MouseEvent) => {
      const st = stateRef.current;
      if (!st.active || st.mode !== 'mouse') return;
      st.lastX = e.clientX;
      st.lastY = e.clientY;

      const dx = e.clientX - st.startX;
      const dy = e.clientY - st.startY;
      const absDx = Math.abs(dx);
      const absDy = Math.abs(dy);

      if (st.lock === 'none') {
        if (absDx < 8 && absDy < 8) return;
        if (absDx > absDy * (st.startedOnLogo ? 1.4 : 1.05)) {
          st.lock = 'horizontal';
        } else {
          st.lock = 'vertical';
          return;
        }
      }

      if (st.lock === 'horizontal' && !st.startedOnLogo) {
        setTrackOffset(dx, false);
      }
    };

    const handleWindowMouseUp = (e: MouseEvent) => {
      const st = stateRef.current;
      if (!st.active || st.mode !== 'mouse') return;
      finishGesture(e.clientX, e.clientY);
    };

    window.addEventListener('mousemove', handleWindowMouseMove);
    window.addEventListener('mouseup', handleWindowMouseUp);
    window.addEventListener('blur', onTouchCancel);
    return () => {
      window.removeEventListener('mousemove', handleWindowMouseMove);
      window.removeEventListener('mouseup', handleWindowMouseUp);
      window.removeEventListener('blur', onTouchCancel);
    };
  }, [finishGesture, onTouchCancel, setTrackOffset]);

  const onClickCapture = useCallback((e: React.MouseEvent) => {
    if (Date.now() < stateRef.current.suppressClickUntil) {
      stateRef.current.suppressClickUntil = 0;
      e.preventDefault();
      e.stopPropagation();
    }
  }, []);

  return {
    swipeTrackRef,
    swipeHandlers: {
      onTouchStart,
      onTouchMove,
      onTouchEnd,
      onTouchCancel,
      onMouseDown,
      onClickCapture,
    },
  };
}
