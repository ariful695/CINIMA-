import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Film } from 'lucide-react';
import { getTmdbImageUrl } from '../services/tmdbService';

interface MediaPosterImageProps {
  path: string | null | undefined;
  secondaryPath?: string | null | undefined;
  fallbackSrc?: string;
  secondaryFallbackSrc?: string;
  size?: 'w185' | 'w342' | 'w500' | 'w780' | 'w1280' | 'original';
  alt: string;
  titleForFallback?: string;
  className?: string;
  priority?: boolean;
}

export const MediaPosterImage: React.FC<MediaPosterImageProps> = React.memo(({
  path,
  secondaryPath,
  fallbackSrc,
  secondaryFallbackSrc,
  size = 'w500',
  alt,
  className = '',
  priority = false,
}) => {
  const candidates = useMemo(() => {
    const list: string[] = [];
    const add = (url: string | null | undefined) => {
      if (url && !list.includes(url)) list.push(url);
    };
    add(getTmdbImageUrl(path, size));
    add(fallbackSrc);
    add(getTmdbImageUrl(secondaryPath, size));
    add(secondaryFallbackSrc);
    return list;
  }, [path, secondaryPath, fallbackSrc, secondaryFallbackSrc, size]);

  const candidatesKey = candidates.join('|');
  const [candidateIdx, setCandidateIdx] = useState(0);
  const [loaded, setLoaded] = useState(priority);
  const imgRef = useRef<HTMLImageElement | null>(null);

  const currentSrc = candidateIdx < candidates.length ? candidates[candidateIdx] : null;

  useEffect(() => {
    setCandidateIdx(0);
    setLoaded(priority);
  }, [candidatesKey, priority]);

  const setImgNode = useCallback(
    (node: HTMLImageElement | null) => {
      imgRef.current = node;
      if (node && node.complete && node.naturalWidth > 0) {
        setLoaded(true);
      }
    },
    []
  );

  useEffect(() => {
    const img = imgRef.current;
    if (img && img.complete && img.naturalWidth > 0) {
      setLoaded(true);
    }
  }, [currentSrc]);

  const handleError = () => {
    if (candidateIdx + 1 < candidates.length) {
      setCandidateIdx((idx) => idx + 1);
      if (!priority) setLoaded(false);
    } else {
      setCandidateIdx(candidates.length);
    }
  };

  if (!currentSrc) {
    return (
      <div
        className={`flex flex-col items-center justify-center bg-gradient-to-br from-[#1B2232] via-[#121620] to-[#0B0D12] p-4 text-center ${className}`}
        role="img"
        aria-label={alt}
      >
        <Film className="h-8 w-8 text-slate-500" />
      </div>
    );
  }

  return (
    <img
      ref={setImgNode}
      src={currentSrc}
      alt={alt}
      referrerPolicy="no-referrer"
      loading={priority ? 'eager' : 'lazy'}
      fetchPriority={priority ? 'high' : 'auto'}
      decoding="async"
      onLoad={() => setLoaded(true)}
      onError={handleError}
      className={`${className} ${
        priority ? 'opacity-100' : `transition-opacity duration-200 ease-out ${loaded ? 'opacity-100' : 'opacity-0'}`
      }`}
    />
  );
});
