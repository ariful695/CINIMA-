import React, { useEffect, useRef } from 'react';

interface MusicVisualizerProps {
  active: boolean;
}

const BAR_COUNT = 40;
const GREEN = '#9BEA72';
const analyserCache = new WeakMap<HTMLAudioElement, { analyser: AnalyserNode; context: AudioContext }>();

export const MusicVisualizer: React.FC<MusicVisualizerProps> = ({ active }) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const activeRef = useRef(active);
  const analyserRef = useRef<AnalyserNode | null>(null);
  const contextRef = useRef<AudioContext | null>(null);
  const drawRef = useRef<() => void>(() => {});
  const frameRef = useRef(0);

  useEffect(() => {
    activeRef.current = active;
    if (active && contextRef.current?.state === 'suspended') {
      void contextRef.current.resume().catch(() => {});
    }
    if (active && frameRef.current === 0) {
      frameRef.current = window.requestAnimationFrame(drawRef.current);
    } else if (!active && frameRef.current !== 0) {
      window.cancelAnimationFrame(frameRef.current);
      frameRef.current = 0;
      drawRef.current();
    }
  }, [active]);

  useEffect(() => {
    const canvas = canvasRef.current;
    const audio = document.querySelector('audio');
    if (!canvas) return;

    let data: Uint8Array | null = null;
    let analyser: AnalyserNode | null = null;
    let audioContext: AudioContext | null = null;

    if (audio) {
      try {
        const url = audio.currentSrc || audio.src;
        const sameOrigin = !url || new URL(url, window.location.href).origin === window.location.origin;
        const AudioContextCtor = window.AudioContext || (window as any).webkitAudioContext;
        if (sameOrigin && AudioContextCtor) {
          const cached = analyserCache.get(audio);
          if (cached) {
            analyser = cached.analyser;
            audioContext = cached.context;
          } else {
            audioContext = new AudioContextCtor();
            const source = audioContext.createMediaElementSource(audio);
            analyser = audioContext.createAnalyser();
            analyser.fftSize = 2048;
            analyser.smoothingTimeConstant = 0.82;
            source.connect(analyser);
            analyser.connect(audioContext.destination);
            analyserCache.set(audio, { analyser, context: audioContext });
          }
          data = new Uint8Array(analyser.frequencyBinCount);
          analyserRef.current = analyser;
          contextRef.current = audioContext;
        }
      } catch {
        analyser = null;
        analyserRef.current = null;
      }
    }

    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const draw = () => {
      const width = canvas.clientWidth || 320;
      const height = canvas.clientHeight || 42;
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      if (canvas.width !== Math.round(width * dpr) || canvas.height !== Math.round(height * dpr)) {
        canvas.width = Math.round(width * dpr);
        canvas.height = Math.round(height * dpr);
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, width, height);

      const playing = activeRef.current;
      if (playing && analyser && data) analyser.getByteFrequencyData(data);

      const center = width / 2;
      const gap = 2.5;
      const barWidth = Math.max(2, Math.min(4, (width * 0.44 - gap * 20) / 20));
      const maxHeight = height - 4;

      for (let i = 0; i < BAR_COUNT / 2; i++) {
        let magnitude = 0;
        if (playing && analyser && data) {
          const low = Math.max(1, Math.floor(1 + Math.pow(i / 20, 2.4) * 150));
          const high = Math.max(low + 1, Math.floor(2 + Math.pow((i + 1) / 20, 2.4) * 420));
          for (let bin = low; bin < Math.min(data.length, high); bin++) {
            magnitude = Math.max(magnitude, data[bin] / 255);
          }
        }
        const barHeight = playing ? Math.max(2, magnitude * maxHeight) : 2;
        const offset = i * (barWidth + gap);
        ctx.fillStyle = GREEN;
        ctx.globalAlpha = playing ? 0.5 + magnitude * 0.5 : 0.35;
        ctx.beginPath();
        ctx.roundRect(center - offset - barWidth, (height - barHeight) / 2, barWidth, barHeight, barWidth / 2);
        ctx.roundRect(center + offset, (height - barHeight) / 2, barWidth, barHeight, barWidth / 2);
        ctx.fill();
      }
      ctx.globalAlpha = 1;
      if (activeRef.current) frameRef.current = window.requestAnimationFrame(draw);
    };

    drawRef.current = draw;
    draw();
    if (activeRef.current) frameRef.current = window.requestAnimationFrame(draw);

    return () => {
      window.cancelAnimationFrame(frameRef.current);
      frameRef.current = 0;
      analyserRef.current = null;
      contextRef.current = null;
    };
  }, []);

  return (
    <div className="w-full h-[42px] px-3" aria-label={active ? 'Audio visualizer active' : 'Audio visualizer paused'}>
      <canvas ref={canvasRef} className="w-full h-full" />
    </div>
  );
};
