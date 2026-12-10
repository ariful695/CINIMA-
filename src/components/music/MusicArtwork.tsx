import React, { useState, useEffect } from 'react';
import { motion } from 'motion/react';
import { Music2 } from 'lucide-react';

// Generate a smooth scalloped "cookie" SVG path in 0..1 objectBoundingBox coordinates
function buildScallopPath(lobes = 10, outerR = 0.49, innerR = 0.425): string {
  const cx = 0.5;
  const cy = 0.5;
  const pts: string[] = [];
  const steps = lobes * 2;
  for (let i = 0; i <= steps; i++) {
    const angle = (i / steps) * Math.PI * 2 - Math.PI / 2;
    const nextAngle = ((i + 1) / steps) * Math.PI * 2 - Math.PI / 2;
    const midAngle = (angle + nextAngle) / 2;
    const r = i % 2 === 0 ? outerR : innerR;
    const x = cx + r * Math.cos(angle);
    const y = cy + r * Math.sin(angle);
    if (i === 0) {
      pts.push(`M ${x.toFixed(4)} ${y.toFixed(4)}`);
    }
    if (i < steps) {
      const rNext = (i + 1) % 2 === 0 ? outerR : innerR;
      const nx = cx + rNext * Math.cos(nextAngle);
      const ny = cy + rNext * Math.sin(nextAngle);
      const ctrlR = (outerR + innerR) / 2 + 0.015;
      const ctrlX = cx + ctrlR * Math.cos(midAngle);
      const ctrlY = cy + ctrlR * Math.sin(midAngle);
      pts.push(`Q ${ctrlX.toFixed(4)} ${ctrlY.toFixed(4)} ${nx.toFixed(4)} ${ny.toFixed(4)}`);
    }
  }
  pts.push('Z');
  return pts.join(' ');
}

const SCALLOP_10_PATH = buildScallopPath(10, 0.49, 0.425);
const SCALLOP_12_PATH = buildScallopPath(12, 0.495, 0.43);
const FLOWER_8_PATH = buildScallopPath(8, 0.49, 0.365);

// Symmetric double-stadium / peanut / figure-8 silhouette matching Player_2 reference
const PEANUT_PATH =
  'M 0.24 0.02 L 0.76 0.02 C 0.92 0.02 0.99 0.14 0.99 0.28 C 0.99 0.41 0.89 0.47 0.85 0.50 C 0.89 0.53 0.99 0.59 0.99 0.72 C 0.99 0.86 0.92 0.98 0.76 0.98 L 0.24 0.98 C 0.08 0.98 0.01 0.86 0.01 0.72 C 0.01 0.59 0.11 0.53 0.15 0.50 C 0.11 0.47 0.01 0.41 0.01 0.28 C 0.01 0.14 0.08 0.02 0.24 0.02 Z';

export const RhythmSvgDefs: React.FC = () => (
  <svg width="0" height="0" className="absolute pointer-events-none" aria-hidden="true">
    <defs>
      <clipPath id="rhythm-scallop-clip" clipPathUnits="objectBoundingBox">
        <path d={SCALLOP_10_PATH} />
      </clipPath>
      <clipPath id="rhythm-scallop-12-clip" clipPathUnits="objectBoundingBox">
        <path d={SCALLOP_12_PATH} />
      </clipPath>
      <clipPath id="rhythm-flower-clip" clipPathUnits="objectBoundingBox">
        <path d={FLOWER_8_PATH} />
      </clipPath>
      <clipPath id="rhythm-peanut-clip" clipPathUnits="objectBoundingBox">
        <path d={PEANUT_PATH} />
      </clipPath>
    </defs>
  </svg>
);

interface MusicArtworkProps {
  src?: string;
  alt: string;
  variant?: 'scallop' | 'peanut' | 'flower' | 'rounded' | 'circle';
  className?: string;
  iconClassName?: string;
}

export const MusicArtwork: React.FC<MusicArtworkProps> = ({
  src,
  alt,
  variant = 'rounded',
  className = '',
  iconClassName = 'h-6 w-6',
}) => {
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [src]);

  const clipStyle: React.CSSProperties | undefined =
    variant === 'scallop'
      ? { clipPath: 'url(#rhythm-scallop-clip)' }
      : variant === 'peanut'
      ? { clipPath: 'url(#rhythm-peanut-clip)' }
      : variant === 'flower'
      ? { clipPath: 'url(#rhythm-flower-clip)' }
      : undefined;

  const shapeClass =
    variant === 'circle'
      ? 'rounded-full'
      : variant === 'rounded'
      ? 'rounded-2xl'
      : '';

  return (
    <div
      style={clipStyle}
      className={`relative overflow-hidden bg-gradient-to-br from-[#2B2340] via-[#1C1829] to-[#13111A] flex items-center justify-center ${shapeClass} ${className}`}
    >
      {src && !failed ? (
        <img
          src={src}
          alt={alt}
          referrerPolicy="no-referrer"
          onError={() => setFailed(true)}
          className="h-full w-full object-cover"
        />
      ) : (
        <div className="flex flex-col items-center justify-center text-[#CFC4FF]/70 select-none">
          <Music2 className={iconClassName} />
        </div>
      )}
    </div>
  );
};

interface ScallopActionButtonProps {
  onClick: () => void;
  ariaLabel: string;
  children: React.ReactNode;
  className?: string;
  sizeClass?: string;
  tapRotate?: number;
  tapNudgeX?: number;
}

export const ScallopActionButton: React.FC<ScallopActionButtonProps> = ({
  onClick,
  ariaLabel,
  children,
  className = 'bg-[#2B2834] hover:bg-[#373342] text-white',
  sizeClass = 'h-16 w-16',
  tapRotate = 24,
  tapNudgeX = 0,
}) => {
  const [tapCount, setTapCount] = useState(0);

  const handleClick = () => {
    setTapCount((c) => c + 1);
    onClick();
  };

  return (
    <motion.button
      type="button"
      onClick={handleClick}
      aria-label={ariaLabel}
      whileHover={{ scale: 1.06 }}
      whileTap={{ scale: 0.9 }}
      transition={{ type: 'spring', stiffness: 450, damping: 20 }}
      className={`relative ${sizeClass} flex items-center justify-center focus-visible:outline-2 focus-visible:outline-[#C9BEFF] shrink-0 group`}
    >
      {/* Rotating scalloped shape backing */}
      <motion.span
        aria-hidden="true"
        animate={{ rotate: tapCount * tapRotate }}
        transition={{ type: 'spring', stiffness: 300, damping: 18 }}
        style={{ clipPath: 'url(#rhythm-scallop-12-clip)' }}
        className={`absolute inset-0 transition-colors ${className}`}
      />
      {/* Crisp upright directional icon bounce */}
      <motion.span
        key={tapCount}
        initial={tapNudgeX !== 0 ? { x: 0, scale: 0.85 } : false}
        animate={tapNudgeX !== 0 ? { x: [0, tapNudgeX, 0], scale: [0.85, 1.12, 1] } : { scale: 1 }}
        transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
        className="relative z-10 flex items-center justify-center pointer-events-none"
      >
        {children}
      </motion.span>
    </motion.button>
  );
};

export const EqualizerBars: React.FC<{ active?: boolean; colorClass?: string }> = ({
  active = true,
  colorClass = 'bg-[#C9BEFF]',
}) => {
  if (!active) return null;
  return (
    <div className="flex items-end gap-[2.5px] h-3.5" aria-hidden="true">
      <motion.span
        animate={{ scaleY: [0.35, 1, 0.45, 0.9, 0.35] }}
        transition={{ repeat: Infinity, duration: 0.9, ease: 'easeInOut' }}
        className={`w-[2.5px] h-full rounded-full origin-bottom ${colorClass}`}
      />
      <motion.span
        animate={{ scaleY: [0.85, 0.3, 1, 0.4, 0.85] }}
        transition={{ repeat: Infinity, duration: 0.75, ease: 'easeInOut' }}
        className={`w-[2.5px] h-full rounded-full origin-bottom ${colorClass}`}
      />
      <motion.span
        animate={{ scaleY: [0.45, 0.95, 0.3, 0.8, 0.45] }}
        transition={{ repeat: Infinity, duration: 1.05, ease: 'easeInOut' }}
        className={`w-[2.5px] h-full rounded-full origin-bottom ${colorClass}`}
      />
    </div>
  );
};
