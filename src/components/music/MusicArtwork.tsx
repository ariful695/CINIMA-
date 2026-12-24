import React, { useState, useEffect, useId, useMemo } from 'react';
import { motion } from 'motion/react';
import { Music2 } from 'lucide-react';
import { upgradeArtworkUrl, getArtworkFallbackUrl } from '../../utils/artworkUrl';

function buildCookieClipPath(): string {
  const cx = 0.5;
  const cy = 0.5;
  const maxR = 0.5;
  const lobes = 10;
  const depth = 0.085;
  const steps = 96;
  let d = '';
  for (let i = 0; i <= steps; i++) {
    const theta = (i / steps) * Math.PI * 2;
    const r = maxR * (1 - depth * 0.5 + depth * 0.5 * Math.cos(lobes * theta));
    const x = cx + r * Math.cos(theta);
    const y = cy + r * Math.sin(theta);
    d += i === 0 ? `M${x.toFixed(4)} ${y.toFixed(4)}` : ` L${x.toFixed(4)} ${y.toFixed(4)}`;
  }
  return `${d} Z`;
}

const COOKIE_CLIP_PATH_D = buildCookieClipPath();

interface MusicArtworkProps {
  src?: string;
  alt: string;
  variant?: 'rounded' | 'circle' | 'square' | 'cookie';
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
  const rawClipId = useId();
  const clipId = useMemo(() => `avo-cookie-${rawClipId.replace(/[^a-zA-Z0-9_-]/g, '')}`, [rawClipId]);
  const upgraded = upgradeArtworkUrl(src);
  const [activeSrc, setActiveSrc] = useState(upgraded);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setActiveSrc(upgradeArtworkUrl(src));
    setFailed(false);
  }, [src]);

  const shapeClass =
    variant === 'circle'
      ? 'rounded-full'
      : variant === 'cookie'
      ? ''
      : variant === 'square'
      ? 'rounded-lg'
      : 'rounded-2xl';

  return (
    <div
      style={variant === 'cookie' ? { clipPath: `url(#${clipId})` } : undefined}
      className={`relative overflow-hidden bg-[#121216] flex items-center justify-center select-none ${shapeClass} ${className}`}
    >
      {variant === 'cookie' && (
        <svg width="0" height="0" className="absolute pointer-events-none" aria-hidden="true">
          <defs>
            <clipPath id={clipId} clipPathUnits="objectBoundingBox">
              <path d={COOKIE_CLIP_PATH_D} />
            </clipPath>
          </defs>
        </svg>
      )}
      {activeSrc && !failed ? (
        <img
          src={activeSrc}
          alt={alt}
          loading="lazy"
          decoding="async"
          referrerPolicy="no-referrer"
          onError={() => {
            const next = getArtworkFallbackUrl(activeSrc);
            if (next && next !== activeSrc) {
              setActiveSrc(next);
            } else {
              setFailed(true);
            }
          }}
          className="h-full w-full object-cover"
        />
      ) : (
        <div className="flex flex-col items-center justify-center text-white/40 select-none">
          <Music2 className={iconClassName} />
        </div>
      )}
    </div>
  );
};

export const EqualizerBars: React.FC<{
  active?: boolean;
  colorClass?: string;
  color?: string;
}> = ({ active = true, colorClass = '', color }) => {
  if (!active) return null;
  const barStyle = color ? { backgroundColor: color } : undefined;
  const cls = color ? '' : colorClass || 'bg-white';
  return (
    <div className="flex items-end gap-[2.5px] h-3.5 shrink-0" aria-hidden="true">
      <motion.span
        animate={{ scaleY: [0.35, 1, 0.45, 0.9, 0.35] }}
        transition={{ repeat: Infinity, duration: 0.9, ease: 'easeInOut' }}
        style={barStyle}
        className={`w-[2.5px] h-full rounded-full origin-bottom ${cls}`}
      />
      <motion.span
        animate={{ scaleY: [0.85, 0.3, 1, 0.4, 0.85] }}
        transition={{ repeat: Infinity, duration: 0.75, ease: 'easeInOut' }}
        style={barStyle}
        className={`w-[2.5px] h-full rounded-full origin-bottom ${cls}`}
      />
      <motion.span
        animate={{ scaleY: [0.45, 0.95, 0.3, 0.8, 0.45] }}
        transition={{ repeat: Infinity, duration: 1.05, ease: 'easeInOut' }}
        style={barStyle}
        className={`w-[2.5px] h-full rounded-full origin-bottom ${cls}`}
      />
    </div>
  );
};
