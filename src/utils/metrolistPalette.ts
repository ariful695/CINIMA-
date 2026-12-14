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
 * - Detects true B&W and dark neutral artwork (e.g. MALEMO Slowed, phonk, dark trap)
 * - Fixes the reddish button bug: never forces hue 0° (Red) when artwork has low saturation
 * - Eliminates artificial minimum saturation clamping (clamp 0.38 -> smooth scale to 0)
 * - Preserves vibrant colors when genuine chromatic presence exists (>10% colored pixels with chroma >= 0.12)
 */
function extractPaletteFromPixels(data: Uint8ClampedArray): MetrolistPalette {
  const counts = new Map<number, number>();
  const sumR = new Map<number, number>();
  const sumG = new Map<number, number>();
  const sumB = new Map<number, number>();

  let totalOpaque = 0;
  let chromaticCount = 0;
  let totalChroma = 0;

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

    totalChroma += chroma;

    // Reject near-black (JPEG noise < 0.14 val), near-white, and neutral grayscale/muddy noise
    // Near-black JPEG compression has slight red bias (R > G,B) with hue=0, which must be rejected!
    if (val < 0.14 || val > 0.94 || sat < 0.22 || chroma < 0.12) {
      continue;
    }

    chromaticCount++;
    const key = ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
    counts.set(key, (counts.get(key) || 0) + 1);
    sumR.set(key, (sumR.get(key) || 0) + r);
    sumG.set(key, (sumG.get(key) || 0) + g);
    sumB.set(key, (sumB.get(key) || 0) + b);
  }

  const avgChroma = totalOpaque > 0 ? totalChroma / totalOpaque : 0;
  const chromaticFraction = totalOpaque > 0 ? chromaticCount / totalOpaque : 0;

  // If the artwork is overall gray/black/monochrome, return pure graphite monochrome palette
  if (totalOpaque === 0 || chromaticCount === 0 || chromaticFraction < 0.10 || avgChroma < 0.055 || counts.size === 0) {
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
    const popFraction = c.count / chromaticCount;
    const midLightBonus = v >= 0.28 && v <= 0.90 ? 1.30 : 0.85;
    const vividChroma = Math.pow(s, 1.25) * Math.min(1, v * 1.15);
    const score = (popFraction * 0.45 + vividChroma * 0.55) * midLightBonus * (0.5 + s * 1.3);
    if (score > bestScore) {
      bestScore = score;
      best = c;
    }
  }

  // If even the most vivid cluster is under 0.24 saturation, it's neutral/grayscale
  if (maxObservedSat < 0.24 || best.hsv[1] < 0.20) {
    return MONOCHROME_METROLIST_PALETTE;
  }

  const [hue, rawSat] = best.hsv;

  // Scale saturation smoothly without an artificial floor (fixes reddish button on dark/gray cover)
  const satScale = rawSat < 0.35 ? Math.pow(rawSat / 0.35, 1.4) : 1;
  const vibrantSat = clamp(rawSat * 1.05 * satScale, 0.16, 0.82);
  const bgSat = clamp(rawSat * 0.72 * satScale, 0.10, 0.65);

  const accentContainer = hsvToHex(hue, vibrantSat * 0.80, 0.96);
  const onAccentContent =
    relativeLuminance(accentContainer) > 0.36
      ? hsvToHex(hue, vibrantSat * 0.65, 0.11)
      : '#FDFCFE';

  const tonalContainer = hsvToHex(hue, bgSat * 0.78, 0.32);
  const pillSwitchTrack = hsvToHex(hue, bgSat * 0.68, 0.24);
  const inactiveTrack = hsvToHex(hue, bgSat * 0.44, 0.32);

  const gradientTop = hsvToHex(hue, bgSat * 0.88, 0.27);
  const gradientMid = hsvToHex(hue, bgSat * 0.60, 0.09);
  const gradientBottom = '#000000';

  const miniPlayerContainer = hsvToHex(hue, bgSat * 0.66, 0.19);
  const miniPlayerSubText = hsvToHex(hue, bgSat * 0.26, 0.82);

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
