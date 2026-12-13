import React, { useEffect, useRef } from 'react';

interface MusicVisualizerProps {
  active: boolean;
  color?: string;
}

const BAR_COUNT = 40;
const DEFAULT_ACCENT = '#EBEBF0';
const analyserCache = new WeakMap<
  HTMLAudioElement,
  { analyser: AnalyserNode; context: AudioContext }
>();

export const MusicVisualizer: React.FC<MusicVisualizerProps> = ({
  active,
  color = DEFAULT_ACCENT,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const activeRef = useRef(active);
  const colorRef = useRef(color);
  const analyserRef = useRef<AnalyserNode | null>(null);
  const contextRef = useRef<AudioContext | null>(null);
  const phaseRef = useRef(0);

  useEffect(() => {
    colorRef.current = color || DEFAULT_ACCENT;
  }, [color]);

  // Keep playback state current without restarting the drawing loop.
  useEffect(() => {
    activeRef.current = active;
    if (active && contextRef.current?.state === 'suspended') {
      void contextRef.current.resume().catch(() => {});
    }
  }, [active]);

  // Attach to the app's persistent HTMLAudioElement when its stream is
  // same-origin. YouTube iframe playback cannot expose its audio samples
  // to this Web Audio analyser, so it uses the smooth playback animation below.
  useEffect(() => {
    const audio = document.querySelector('audio');
    if (!audio) return;

    const attachAnalyser = () => {
      const url = audio.currentSrc || audio.src;
      if (!url) return;

      let sameOrigin = false;
      try {
        sameOrigin = new URL(url, window.location.href).origin === window.location.origin;
      } catch {
        return;
      }
      if (!sameOrigin || analyserRef.current) return;

      try {
        const AudioContextCtor =
          window.AudioContext || (window as Window & { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
        if (!AudioContextCtor) return;

        const cached = analyserCache.get(audio);
        if (cached) {
          analyserRef.current = cached.analyser;
          contextRef.current = cached.context;
          return;
        }

        const context = new AudioContextCtor();
        const source = context.createMediaElementSource(audio);
        const analyser = context.createAnalyser();
        analyser.fftSize = 2048;
        analyser.smoothingTimeConstant = 0.84;
        source.connect(analyser);
        analyser.connect(context.destination);

        analyserCache.set(audio, { analyser, context });
        analyserRef.current = analyser;
        contextRef.current = context;
        if (activeRef.current && context.state === 'suspended') {
          void context.resume().catch(() => {});
        }
      } catch {
        // Keep the visual playback animation if Web Audio is unavailable.
      }
    };

    attachAnalyser();
    audio.addEventListener('loadedmetadata', attachAnalyser);
    audio.addEventListener('durationchange', attachAnalyser);
    return () => {
      audio.removeEventListener('loadedmetadata', attachAnalyser);
      audio.removeEventListener('durationchange', attachAnalyser);
    };
  }, []);

  // One requestAnimationFrame chain per playback state. The loop is
  // cancelled on pause/unmount and restarted exactly once on resume.
  useEffect(() => {
    const canvas = canvasRef.current;
    const ctx = canvas?.getContext('2d');
    if (!canvas || !ctx) return;

    let data: Uint8Array<ArrayBuffer> | null = null;
    let raf = 0;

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

      const analyser = analyserRef.current;
      if (active && analyser) {
        if (!data || data.length !== analyser.frequencyBinCount) {
          data = new Uint8Array(analyser.frequencyBinCount);
        }
        analyser.getByteFrequencyData(data);
      }
      phaseRef.current += active ? 0.075 : 0;

      const center = width / 2;
      const gap = 2.5;
      const barWidth = Math.max(2, Math.min(4, (width * 0.44 - gap * 20) / 20));
      const maxHeight = height - 4;
      const fill = colorRef.current || DEFAULT_ACCENT;

      for (let i = 0; i < BAR_COUNT / 2; i++) {
        let magnitude = 0;

        if (active && analyser && data) {
          const low = Math.max(1, Math.floor(1 + Math.pow(i / 20, 2.4) * 150));
          const high = Math.max(low + 1, Math.floor(2 + Math.pow((i + 1) / 20, 2.4) * 420));
          for (let bin = low; bin < Math.min(data.length, high); bin++) {
            magnitude = Math.max(magnitude, data[bin] / 255);
          }
        } else if (active) {
          const envelope = 0.18 + 0.42 * (0.5 + 0.5 * Math.sin(phaseRef.current * 1.7));
          const wave = 0.5 + 0.5 * Math.sin(phaseRef.current + i * 0.48);
          magnitude = envelope * wave * (1 - i / 27);
        }

        const barHeight = active ? Math.max(2, magnitude * maxHeight) : 2;
        const offset = i * (barWidth + gap);
        ctx.fillStyle = fill;
        ctx.globalAlpha = active ? 0.55 + magnitude * 0.45 : 0.35;
        ctx.beginPath();
        ctx.roundRect(center - offset - barWidth, (height - barHeight) / 2, barWidth, barHeight, barWidth / 2);
        ctx.roundRect(center + offset, (height - barHeight) / 2, barWidth, barHeight, barWidth / 2);
        ctx.fill();
      }

      ctx.globalAlpha = 1;
      if (active) raf = window.requestAnimationFrame(draw);
    };

    if (active) raf = window.requestAnimationFrame(draw);
    else draw();

    return () => {
      if (raf) window.cancelAnimationFrame(raf);
    };
  }, [active, color]);

  return (
    <div
      className="w-full h-[42px] px-3"
      aria-label={active ? 'Audio visualizer active' : 'Audio visualizer paused'}
    >
      <canvas ref={canvasRef} className="w-full h-full" />
    </div>
  );
};
