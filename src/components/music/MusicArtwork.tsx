import React, { useState, useEffect } from 'react';
import { motion } from 'motion/react';
import { Music2 } from 'lucide-react';

interface MusicArtworkProps {
  src?: string;
  alt: string;
  variant?: 'rounded' | 'circle' | 'square';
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

  const shapeClass =
    variant === 'circle'
      ? 'rounded-full'
      : variant === 'square'
      ? 'rounded-lg'
      : 'rounded-2xl';

  return (
    <div
      className={`relative overflow-hidden bg-[#121216] flex items-center justify-center select-none ${shapeClass} ${className}`}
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
