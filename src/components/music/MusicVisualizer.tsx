import React, { useEffect, useRef } from 'react';

interface MusicVisualizerProps {
  active: boolean;
}

const BAR_COUNT = 40;
const GREEN = '#9BEA72';

export const MusicVisualizer: React.FC<MusicVisualizerProps> = ({ active }) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;

    let frame = 0;
    let analyser: AnalyserNode | null = null;
    let audioContext: AudioContext | null = null;
    let source: MediaElementAudioSourceNode | null = null;
    let data: Uint8Array<ArrayBuffer> | null = null;

    const audio = document.querySelector('audio');
    if (audio) {
      try {
        const url = audio.currentSrc || audio.src;
        const sameOrigin = !url || new URL(url, window.location.href).origin === window.location.origin;
        if (sameOrigin) {
          const AudioContextCtor = window.AudioContext || (window as any).webkitAudioContext;
          if (AudioContextCtor) {
            audioContext = new AudioContextCtor();
            source = audioContext.createMediaElementSource(audio);
            analyser = audioContext.createAnalyser();
            analyser.fftSize = 2048;
            analyser.smoothingTimeConstant = 0.82;
            source.connect(analyser);
            analyser.connect(audioContext.destination);
            data = new Uint8Array(analyser.frequencyBinCount) as Uint8Array<ArrayBuffer>;
            if (active && audioContext.state === 'suspended') void audioContext.resume();
          }
        }
      } catch {
        analyser = null;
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

      if (active && analyser && data) {
        if (audioContext?.state === 'suspended') void audioContext.resume();
        analyser.getByteFrequencyData(data);
      }

      const center = width / 2;
      const gap = 3;
      const barWidth = Math.max(2, Math.min(4, (width * 0.44 - gap * (BAR_COUNT / 2)) / (BAR_COUNT / 2)));
      const maxHeight = height - 4;
      for (let i = 0; i < BAR_COUNT / 2; i++) {
        let magnitude = 0;
        if (active && analyser && data) {
          const minBin = Math.max(1, Math.floor(Math.pow(data.length, i / (BAR_COUNT / 2)) * 0.02));
          const maxBin = Math.max(minBin + 1, Math.floor(Math.pow(data.length, (i + 1) / (BAR_COUNT / 2)) * 0.42));
          for (let bin = minBin; bin < Math.min(data.length, maxBin); bin++) {
            magnitude = Math.max(magnitude, data[bin] / 255);
          }
        }
        const barHeight = active ? Math.max(2, magnitude * maxHeight) : 2;
        const offset = i * (barWidth + gap);
        ctx.fillStyle = GREEN;
        ctx.globalAlpha = active ? 0.48 + magnitude * 0.52 : 0.35;
        ctx.beginPath();
        ctx.roundRect(center - offset - barWidth, (height - barHeight) / 2, barWidth, barHeight, barWidth / 2);
        ctx.roundRect(center + offset, (height - barHeight) / 2, barWidth, barHeight, barWidth / 2);
        ctx.fill();
      }
      ctx.globalAlpha = 1;
      if (active) frame = window.requestAnimationFrame(draw);
    };

    draw();
    if (active) frame = window.requestAnimationFrame(draw);

    return () => {
      window.cancelAnimationFrame(frame);
      if (audioContext && audioContext.state !== 'closed') {
        void audioContext.close().catch(() => {});
      }
    };
  }, [active]);

  return (
    <div className="w-full h-[42px] px-3" aria-label={active ? 'Audio visualizer active' : 'Audio visualizer paused'}>
      <canvas ref={canvasRef} className="w-full h-full" />
    </div>
  );
};
