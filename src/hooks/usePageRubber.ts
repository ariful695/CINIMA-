import { useEffect, useRef } from 'react';

/**
 * 60fps GPU-composited whole-page rubber-band overscroll / drag pull.
 * Intentionally excludes `[data-hero-banner="true"]` so the hero banner
 * background stays steady while the hero banner logo handles its own rubber pull.
 */
export function usePageRubber() {
  const pageRootRef = useRef<HTMLDivElement>(null);
  const pointerStateRef = useRef<{
    active: boolean;
    isTouch: boolean;
    startX: number;
    startY: number;
    anchorY: number | null;
    anchorDir: 'down' | 'up' | null;
    direction: 'none' | 'vertical' | 'horizontal';
    currentPull: number;
    maxDragDist: number;
    suppressNextClick: boolean;
    cachedMaxScroll: number;
  }>({
    active: false,
    isTouch: false,
    startX: 0,
    startY: 0,
    anchorY: null,
    anchorDir: null,
    direction: 'none',
    currentPull: 0,
    maxDragDist: 0,
    suppressNextClick: false,
    cachedMaxScroll: 0,
  });
  const rafRef = useRef<number | null>(null);
  const snapTimerRef = useRef<number | null>(null);

  useEffect(() => {
    const applyTransform = (y: number, animateSnap: boolean) => {
      const rootEl = pageRootRef.current;
      if (!rootEl) return;
      rootEl.style.transition = animateSnap
        ? 'transform 480ms cubic-bezier(0.22, 1.25, 0.36, 1)'
        : 'none';
      rootEl.style.transform =
        y === 0 ? 'translate3d(0px, 0px, 0px)' : `translate3d(0px, ${y.toFixed(2)}px, 0px)`;
    };

    const scheduleFrame = (y: number) => {
      pointerStateRef.current.currentPull = y;
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      rafRef.current = requestAnimationFrame(() => {
        applyTransform(y, false);
      });
    };

    const snapBack = () => {
      const st = pointerStateRef.current;
      const hadPull = Math.abs(st.currentPull) > 0.5;
      const didDrag = st.maxDragDist > 8;
      st.active = false;
      st.anchorY = null;
      st.anchorDir = null;
      st.direction = 'none';
      st.currentPull = 0;
      st.maxDragDist = 0;

      if (didDrag) {
        st.suppressNextClick = true;
        window.setTimeout(() => {
          pointerStateRef.current.suppressNextClick = false;
        }, 120);
      }

      if (rafRef.current) {
        cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }

      if (hadPull) {
        applyTransform(0, true);
        if (snapTimerRef.current) window.clearTimeout(snapTimerRef.current);
        snapTimerRef.current = window.setTimeout(() => {
          const rootEl = pageRootRef.current;
          if (!pointerStateRef.current.active && rootEl) {
            rootEl.style.transform = 'translate3d(0px, 0px, 0px)';
          }
        }, 500);
      }
    };

    const handleStart = (e: TouchEvent | MouseEvent) => {
      const rootEl = pageRootRef.current;
      if (!rootEl) return;
      const targetEl = e.target as HTMLElement | null;
      if (!targetEl) return;

      const inPage = rootEl.contains(targetEl);
      const inTopHeaderSurface = Boolean(
        targetEl.closest('header') && !targetEl.closest('button, a, input')
      );
      if (!inPage && !inTopHeaderSurface) return;

      // Exclude inputs, opt-out elements, and the hero banner itself (only logo has rubber inside hero)
      if (
        targetEl.closest('input, select, textarea, [data-no-rubber], [data-hero-banner="true"]')
      ) {
        return;
      }

      const isTouch = 'touches' in e;
      if (!isTouch && (e as MouseEvent).button !== 0) return;

      const clientX = isTouch ? e.touches[0]?.clientX ?? 0 : (e as MouseEvent).clientX;
      const clientY = isTouch ? e.touches[0]?.clientY ?? 0 : (e as MouseEvent).clientY;
      if (!clientY && !clientX) return;

      if (snapTimerRef.current) {
        window.clearTimeout(snapTimerRef.current);
        snapTimerRef.current = null;
      }
      if (rafRef.current) {
        cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }

      const st = pointerStateRef.current;
      st.active = true;
      st.isTouch = isTouch;
      st.startX = clientX;
      st.startY = clientY;
      st.anchorY = null;
      st.anchorDir = null;
      st.direction = 'none';
      st.currentPull = 0;
      st.maxDragDist = 0;
      st.suppressNextClick = false;
      st.cachedMaxScroll = Math.max(
        0,
        (document.documentElement.scrollHeight || document.body.scrollHeight || 0) -
          window.innerHeight
      );
    };

    const handleMove = (e: TouchEvent | MouseEvent) => {
      const st = pointerStateRef.current;
      if (!st.active) return;

      const isTouch = 'touches' in e;
      if (isTouch !== st.isTouch) return;

      const clientX = isTouch ? e.touches[0]?.clientX ?? st.startX : (e as MouseEvent).clientX;
      const clientY = isTouch ? e.touches[0]?.clientY ?? st.startY : (e as MouseEvent).clientY;
      const dx = clientX - st.startX;
      const dy = clientY - st.startY;
      const absDx = Math.abs(dx);
      const absDy = Math.abs(dy);

      if (st.direction === 'none') {
        if (absDx < 8 && absDy < 8) return;
        const targetEl = e.target as HTMLElement | null;
        const insideHorizontalZone = Boolean(targetEl?.closest('.overflow-x-auto'));
        if (absDx > absDy * (insideHorizontalZone ? 0.9 : 1.25)) {
          st.direction = 'horizontal';
          st.active = false;
          return;
        }
        st.direction = 'vertical';
      }

      if (st.direction !== 'vertical') return;
      st.maxDragDist = Math.max(st.maxDragDist, absDy);

      if (!isTouch) {
        if (st.anchorY === null) {
          st.anchorY = st.startY;
        }
        const raw = clientY - st.anchorY;
        const sign = raw >= 0 ? 1 : -1;
        const rubber = sign * Math.min(80, Math.pow(Math.abs(raw), 0.78) * 1.15);
        scheduleFrame(rubber);
        return;
      }

      const currentScrollY = window.scrollY || document.documentElement.scrollTop || 0;
      const atTop = currentScrollY <= 2;
      const atBottom = st.cachedMaxScroll > 8 && currentScrollY >= st.cachedMaxScroll - 2;

      if (atTop && dy > 0) {
        if (st.anchorDir !== 'down') {
          st.anchorDir = 'down';
          st.anchorY = clientY;
        }
        const raw = Math.max(0, clientY - (st.anchorY ?? clientY));
        const rubber = Math.min(80, Math.pow(raw, 0.78) * 1.15);
        scheduleFrame(rubber);
      } else if (atBottom && dy < 0) {
        if (st.anchorDir !== 'up') {
          st.anchorDir = 'up';
          st.anchorY = clientY;
        }
        const raw = Math.max(0, (st.anchorY ?? clientY) - clientY);
        const rubber = -Math.min(70, Math.pow(raw, 0.78) * 1.05);
        scheduleFrame(rubber);
      } else if (st.currentPull !== 0) {
        st.anchorY = null;
        st.anchorDir = null;
        scheduleFrame(0);
      }
    };

    const handleDragStart = (e: DragEvent) => {
      const rootEl = pageRootRef.current;
      if (rootEl && e.target instanceof Node && rootEl.contains(e.target)) {
        e.preventDefault();
      }
    };

    const handleClickCapture = (e: MouseEvent) => {
      if (pointerStateRef.current.suppressNextClick) {
        pointerStateRef.current.suppressNextClick = false;
        e.preventDefault();
        e.stopPropagation();
      }
    };

    window.addEventListener('touchstart', handleStart, { passive: true });
    window.addEventListener('touchmove', handleMove, { passive: true });
    window.addEventListener('touchend', snapBack, { passive: true });
    window.addEventListener('touchcancel', snapBack, { passive: true });
    window.addEventListener('mousedown', handleStart);
    window.addEventListener('mousemove', handleMove);
    window.addEventListener('mouseup', snapBack);
    window.addEventListener('blur', snapBack);
    window.addEventListener('dragstart', handleDragStart);
    window.addEventListener('click', handleClickCapture, true);

    return () => {
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      if (snapTimerRef.current) window.clearTimeout(snapTimerRef.current);
      window.removeEventListener('touchstart', handleStart);
      window.removeEventListener('touchmove', handleMove);
      window.removeEventListener('touchend', snapBack);
      window.removeEventListener('touchcancel', snapBack);
      window.removeEventListener('mousedown', handleStart);
      window.removeEventListener('mousemove', handleMove);
      window.removeEventListener('mouseup', snapBack);
      window.removeEventListener('blur', snapBack);
      window.removeEventListener('dragstart', handleDragStart);
      window.removeEventListener('click', handleClickCapture, true);
    };
  }, []);

  return pageRootRef;
}
