import React from 'react';
import { motion } from 'motion/react';

interface Material3LoaderProps {
  size?: number;
  color?: string;
  label?: string;
  className?: string;
  showContainer?: boolean;
}

/**
 * Material 3 Expressive Loading Indicator:
 * Morphing geometric capsule/polygon spinner with rounded Material 3 surface container.
 */
export const Material3Loader: React.FC<Material3LoaderProps> = ({
  size = 44,
  color = '#E50914',
  label,
  className = '',
  showContainer = false,
}) => {
  const inner = (
    <div
      className="relative flex items-center justify-center shrink-0"
      style={{ width: size, height: size }}
      aria-label={label || 'Loading'}
      role="status"
    >
      <motion.svg
        viewBox="0 0 48 48"
        className="w-full h-full"
        animate={{ rotate: [0, 90, 180, 270, 360] }}
        transition={{
          duration: 2.2,
          repeat: Infinity,
          ease: 'linear',
        }}
      >
        <motion.path
          fill={color}
          animate={{
            d: [
              // Rounded 4-lobe clover / flower
              'M24,4 C29.5,4 32,9.5 36,12 C40,14.5 44,18.5 44,24 C44,29.5 40,33.5 36,36 C32,38.5 29.5,44 24,44 C18.5,44 16,38.5 12,36 C8,33.5 4,29.5 4,24 C4,18.5 8,14.5 12,12 C16,9.5 18.5,4 24,4 Z',
              // Smooth squircle pill
              'M24,6 C34,6 42,10 42,24 C42,38 34,42 24,42 C14,42 6,38 6,24 C6,10 14,6 24,6 Z',
              // Soft 4-point expressive star
              'M24,3 C27.5,11.5 36.5,20.5 45,24 C36.5,27.5 27.5,36.5 24,45 C20.5,36.5 11.5,27.5 3,24 C11.5,20.5 20.5,11.5 24,3 Z',
              // Back to clover
              'M24,4 C29.5,4 32,9.5 36,12 C40,14.5 44,18.5 44,24 C44,29.5 40,33.5 36,36 C32,38.5 29.5,44 24,44 C18.5,44 16,38.5 12,36 C8,33.5 4,29.5 4,24 C4,18.5 8,14.5 12,12 C16,9.5 18.5,4 24,4 Z',
            ],
            scale: [0.92, 1.02, 0.88, 0.92],
          }}
          transition={{
            duration: 1.8,
            repeat: Infinity,
            ease: 'easeInOut',
          }}
          style={{ transformOrigin: '24px 24px' }}
        />
      </motion.svg>
    </div>
  );

  if (!showContainer && !label) {
    return <div className={className}>{inner}</div>;
  }

  return (
    <div
      className={`inline-flex flex-col items-center justify-center gap-2.5 ${
        showContainer
          ? 'rounded-3xl bg-[#181C28]/90 border border-white/12 px-5 py-4 shadow-2xl'
          : ''
      } ${className}`}
    >
      {inner}
      {label ? (
        <span className="text-xs font-semibold text-slate-200 tracking-tight">{label}</span>
      ) : null}
    </div>
  );
};

interface Material3LinearProgressProps {
  progress?: number | null; // 0..100 for determinate, null/undefined for indeterminate
  color?: string;
  height?: number;
  className?: string;
}

export const Material3LinearProgress: React.FC<Material3LinearProgressProps> = ({
  progress,
  color = '#E50914',
  height = 4,
  className = '',
}) => {
  const isDeterminate = typeof progress === 'number' && Number.isFinite(progress);
  const clamped = isDeterminate ? Math.min(100, Math.max(0, progress!)) : 0;

  return (
    <div
      className={`relative w-full overflow-hidden rounded-full bg-white/15 ${className}`}
      style={{ height }}
      role="progressbar"
      aria-valuenow={isDeterminate ? Math.round(clamped) : undefined}
      aria-valuemin={0}
      aria-valuemax={100}
    >
      {isDeterminate ? (
        <motion.div
          className="h-full rounded-full"
          style={{ backgroundColor: color }}
          initial={false}
          animate={{ width: `${clamped}%` }}
          transition={{ duration: 0.2, ease: 'easeOut' }}
        />
      ) : (
        <motion.div
          className="absolute inset-y-0 rounded-full"
          style={{ backgroundColor: color, width: '38%' }}
          animate={{ x: ['-110%', '280%'] }}
          transition={{ duration: 1.35, repeat: Infinity, ease: 'easeInOut' }}
        />
      )}
    </div>
  );
};
