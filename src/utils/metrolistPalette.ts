import { useEffect, useState } from 'react';
import { upgradeArtworkUrl, getArtworkFallbackUrl } from './artworkUrl';

export interface MetrolistPalette {
  seedColor: string;
  gradientTop: string;
  gradientMid: string;
  gradientBottom: string;
  accentContainer: string;
  onAccentContent: string;
  tonalContainer: string;
  onTonalContent: string;
  pillSwitchTrack: string;
  inactiveTrack: string;
  miniPlayerContainer: string;
  miniPlayerText: string;
  miniPlayerSubText: string;
  isMonochrome: boolean;
}

export const DEFAULT_METROLIST_PALETTE: MetrolistPalette = {
  seedColor: '#DEDEE4',
  gradientTop: '#1A1A1E',
  gradientMid: '#08080A',
  gradientBottom: '#000000',
  accentContainer: '#EBEBF0',
  onAccentContent: '#101013',
  tonalContainer: '#1E1E24',
  onTonalContent: '#F6F5FA',
  pillSwitchTrack: '#18181D',
  inactiveTrack: '#33333A',
  miniPlayerContainer: '#151519',
  miniPlayerText: '#F8F8FC',
  miniPlayerSubText: '#B5B5BF',
  isMonochrome: false,
};

export const MONOCHROME_METROLIST_PALETTE: MetrolistPalette = {
  seedColor: '#E0E0E4',
  gradientTop: '#1F1F22',
  gradientMid: '#0A0A0C',
  gradientBottom: '#000000',
  accentContainer: '#EAEAEF',
  onAccentContent: '#101012',
  tonalContainer: '#28282C',
  onTonalContent: '#F5F5F7',
  pillSwitchTrack: '#1E1E22',
  inactiveTrack: '#38383E',
  miniPlayerContainer: '#18181B',
  miniPlayerText: '#FFFFFF',
  miniPlayerSubText: '#B5B5BC',
  isMonochrome: true,
};

const paletteCache = new Map<string, MetrolistPalette>();

function clamp(v: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, v));
}

function rgbToHsv(r: number, g: number, b: number): [number, number, number] {
  const rn = r / 255;
  const gn = g / 255;
  const bn = b / 255;
  const max = Math.max(rn, gn, bn);
  const min = Math.min(rn, gn, bn);
  const d = max - min;
  let h = 0;
  if (d !== 0) {
    if (max === rn) h = ((gn - bn) / d) % 6;
    else if (max === gn) h = (bn - rn) / d + 2;
    else h = (rn - gn) / d + 4;
    h *= 60;
    if (h < 0) h += 360;
  }
  const s = max === 0 ? 0 : d / max;
  return [h, s, max];
}

function hsvToHex(h: number, s: number, v: number): string {
  const c = v * s;
  const x = c * (1 - Math.abs(((h / 60) % 2) - 1));
  const m = v - c;
  let r = 0;
  let g = 0;
  let b = 0;
  if (h < 60) [r, g, b] = [c, x, 0];
  else if (h < 120) [r, g, b] = [x, c, 0];
  else if (h < 180) [r, g, b] = [0, c, x];
  else if (h < 240) [r, g, b] = [0, x, c];
  else if (h < 300) [r, g, b] = [x, 0, c];
  else [r, g, b] = [c, 0, x];

  const toHex = (n: number) =>
    clamp(Math.round((n + m) * 255), 0, 255)
      .toString(16)
      .padStart(2, '0');
  return `#${toHex(r)}${toHex(g)}${toHex(b)}`;
}

function relativeLuminance(hex: string): number {
  const clean = hex.replace('#', '');
  const r = parseInt(clean.slice(0, 2), 16) / 255;
  const g = parseInt(clean.slice(2, 4), 16) / 255;
  const b = parseInt(clean.slice(4, 6), 16) / 255;
  const lin = (c: number) => (c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
  return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
}

/**
 * Metrolist / Material You perceptual color extraction:
 * - Preserves warm orange/amber/gold hues (fixes prior 10°..37° exclusion bug)
 * - Detects true B&W monochrome artwork when <4.5% of opaque pixels carry chroma
 * - Scores clusters perceptually by chroma * population so expressive cover tones stand out
 */
function extractPaletteFromPixels(data: Uint8ClampedArray): MetrolistPalette {
  const counts = new Map<number, number>();
  const sumR = new Map<number, number>();
  const sumG = new Map<number, number>();
  const sumB = new Map<number, number>();

  let totalOpaque = 0;
  let coloredCount = 0;

  for (let i = 0; i < data.length; i += 4) {
    const a = data[i + 3];
    if (a < 128) continue;
    totalOpaque++;

    const r = data[i];
    const g = data[i + 1];
    const b = data[i + 2];
    const [, sat, val] = rgbToHsv(r, g, b);
    const maxCh = Math.max(r, g, b);
    const minCh = Math.min(r, g, b);
    const chroma = (maxCh - minCh) / 255;

    // Exclude near-pure black, near-pure white, and flat neutral greys
    if (val < 0.08 || (val > 0.96 && chroma < 0.08) || sat < 0.08 || chroma < 0.045) {
      continue;
    }

    coloredCount++;
    const key = ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
    counts.set(key, (counts.get(key) || 0) + 1);
    sumR.set(key, (sumR.get(key) || 0) + r);
    sumG.set(key, (sumG.get(key) || 0) + g);
    sumB.set(key, (sumB.get(key) || 0) + b);
  }

  if (totalOpaque === 0 || coloredCount === 0 || coloredCount / totalOpaque < 0.045 || counts.size === 0) {
    return MONOCHROME_METROLIST_PALETTE;
  }

  const clusters = Array.from(counts.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, 24)
    .map(([key, count]) => {
      const r = clamp(Math.round((sumR.get(key) || 0) / count), 0, 255);
      const g = clamp(Math.round((sumG.get(key) || 0) / count), 0, 255);
      const b = clamp(Math.round((sumB.get(key) || 0) / count), 0, 255);
      return { r, g, b, count, hsv: rgbToHsv(r, g, b) };
    });

  let best = clusters[0];
  let bestScore = -1;
  let maxObservedSat = 0;

  for (const c of clusters) {
    const [, s, v] = c.hsv;
    if (s > maxObservedSat) maxObservedSat = s;
    const popFraction = c.count / coloredCount;
    const midLightBonus = v >= 0.25 && v <= 0.92 ? 1.35 : 0.85;
    const vividChroma = Math.pow(s, 1.35) * Math.min(1, v * 1.15);
    const score = (popFraction * 0.48 + vividChroma * 0.52) * midLightBonus * (0.4 + s * 1.4);
    if (score > bestScore) {
      bestScore = score;
      best = c;
    }
  }

  if (maxObservedSat < 0.14) {
    return MONOCHROME_METROLIST_PALETTE;
  }

  const [hue, rawSat] = best.hsv;
  const vibrantSat = clamp(rawSat * 1.12, 0.36, 0.84);
  const bgSat = clamp(rawSat * 0.84, 0.26, 0.72);

  // Expressive Material 3 dark surface & vibrant pill tones inspired by Metrolist
  const accentContainer = hsvToHex(hue, clamp(vibrantSat * 0.82, 0.38, 0.74), 0.96);
  const onAccentContent =
    relativeLuminance(accentContainer) > 0.36
      ? hsvToHex(hue, clamp(vibrantSat * 0.7, 0.22, 0.6), 0.11)
      : '#FDFCFE';

  const tonalContainer = hsvToHex(hue, clamp(bgSat * 0.82, 0.24, 0.62), 0.33);
  const pillSwitchTrack = hsvToHex(hue, clamp(bgSat * 0.72, 0.2, 0.54), 0.26);
  const inactiveTrack = hsvToHex(hue, clamp(bgSat * 0.48, 0.12, 0.4), 0.34);

  const gradientTop = hsvToHex(hue, clamp(bgSat * 0.92, 0.28, 0.76), 0.29);
  const gradientMid = hsvToHex(hue, clamp(bgSat * 0.68, 0.16, 0.48), 0.10);
  const gradientBottom = '#000000';

  const miniPlayerContainer = hsvToHex(hue, clamp(bgSat * 0.74, 0.2, 0.52), 0.20);
  const miniPlayerSubText = hsvToHex(hue, clamp(bgSat * 0.3, 0.08, 0.28), 0.82);

  return {
    seedColor: `#${best.r.toString(16).padStart(2, '0')}${best.g
      .toString(16)
      .padStart(2, '0')}${best.b.toString(16).padStart(2, '0')}`,
    gradientTop,
    gradientMid,
    gradientBottom,
    accentContainer,
    onAccentContent,
    tonalContainer,
    onTonalContent: '#F7F7FB',
    pillSwitchTrack,
    inactiveTrack,
    miniPlayerContainer,
    miniPlayerText: '#FFFFFF',
    miniPlayerSubText,
    isMonochrome: false,
  };
}

function loadBitmapPixels(url: string): Promise<Uint8ClampedArray> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.referrerPolicy = 'no-referrer';
    img.onload = () => {
      try {
        const size = 96;
        const canvas = document.createElement('canvas');
        canvas.width = size;
        canvas.height = size;
        const ctx = canvas.getContext('2d', { willReadFrequently: true });
        if (!ctx) {
          reject(new Error('No 2d canvas context'));
          return;
        }
        ctx.drawImage(img, 0, 0, size, size);
        const imageData = ctx.getImageData(0, 0, size, size);
        resolve(imageData.data);
      } catch (err) {
        reject(err);
      }
    };
    img.onerror = () => reject(new Error('Image load failed'));
    img.src = url;
  });
}

async function loadBitmapWithFallback(url: string): Promise<Uint8ClampedArray> {
  const candidates = [url];
  const fb = getArtworkFallbackUrl(url);
  if (fb && fb !== url) candidates.push(fb);

  for (const cand of candidates) {
    try {
      return await loadBitmapPixels(cand);
    } catch {
      if (cand.startsWith('http')) {
        try {
          return await loadBitmapPixels(`/api/proxy?url=${encodeURIComponent(cand)}`);
        } catch {
          // try next candidate
        }
      }
    }
  }
  throw new Error('All palette image loads failed');
}

export async function extractMetrolistPalette(coverUrl?: string | null): Promise<MetrolistPalette> {
  const cleanUrl = upgradeArtworkUrl(coverUrl);
  if (!cleanUrl) return DEFAULT_METROLIST_PALETTE;

  const cached = paletteCache.get(cleanUrl);
  if (cached) {
    paletteCache.delete(cleanUrl);
    paletteCache.set(cleanUrl, cached);
    return cached;
  }

  let palette = DEFAULT_METROLIST_PALETTE;
  try {
    const pixels = await loadBitmapWithFallback(cleanUrl);
    palette = extractPaletteFromPixels(pixels);
  } catch {
    palette = DEFAULT_METROLIST_PALETTE;
  }

  paletteCache.set(cleanUrl, palette);
  if (paletteCache.size > 48) {
    const firstKey = paletteCache.keys().next().value;
    if (firstKey) paletteCache.delete(firstKey);
  }
  return palette;
}

export function useMetrolistPalette(coverUrl?: string | null): MetrolistPalette {
  const [palette, setPalette] = useState<MetrolistPalette>(() => {
    const clean = upgradeArtworkUrl(coverUrl);
    return (clean && paletteCache.get(clean)) || DEFAULT_METROLIST_PALETTE;
  });

  useEffect(() => {
    let cancelled = false;
    const clean = upgradeArtworkUrl(coverUrl);
    if (!clean) {
      setPalette(DEFAULT_METROLIST_PALETTE);
      return;
    }
    const hit = paletteCache.get(clean);
    if (hit) {
      setPalette(hit);
      return;
    }
    extractMetrolistPalette(clean).then((res) => {
      if (!cancelled) setPalette(res);
    });
    return () => {
      cancelled = true;
    };
  }, [coverUrl]);

  return palette;
}
