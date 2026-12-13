import { useEffect, useState } from 'react';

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
  gradientMid: '#070709',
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

function isAllowedColor(r: number, g: number, b: number): boolean {
  const rn = r / 255;
  const gn = g / 255;
  const bn = b / 255;
  const max = Math.max(rn, gn, bn);
  const min = Math.min(rn, gn, bn);
  const delta = max - min;
  const valSat = max === 0 ? 0 : delta / max;
  const lightness = max * (1 - valSat / 2);
  if (lightness <= 0.05 || lightness >= 0.95) return false;

  let hue = 0;
  if (delta !== 0) {
    if (max === rn) hue = (((gn - bn) / delta + 6) % 6) * 60;
    else if (max === gn) hue = ((bn - rn) / delta + 2) * 60;
    else hue = ((rn - gn) / delta + 4) * 60;
  }
  const denom = 1 - Math.abs(2 * lightness - 1);
  const sat = denom <= 0.001 ? 0 : clamp((max * valSat) / denom, 0, 1);
  return hue < 10 || hue > 37 || sat > 0.82;
}

function extractPaletteFromPixels(data: Uint8ClampedArray): MetrolistPalette {
  const counts = new Map<number, number>();
  const sumR = new Map<number, number>();
  const sumG = new Map<number, number>();
  const sumB = new Map<number, number>();
  let filteredCount = 0;

  for (let i = 0; i < data.length; i += 4) {
    const a = data[i + 3];
    if (a < 128) continue;
    const r = data[i];
    const g = data[i + 1];
    const b = data[i + 2];
    if (!isAllowedColor(r, g, b)) continue;

    const key = ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
    counts.set(key, (counts.get(key) || 0) + 1);
    sumR.set(key, (sumR.get(key) || 0) + r);
    sumG.set(key, (sumG.get(key) || 0) + g);
    sumB.set(key, (sumB.get(key) || 0) + b);
    filteredCount++;
  }

  if (filteredCount === 0 || counts.size === 0) {
    return MONOCHROME_METROLIST_PALETTE;
  }

  const clusters = Array.from(counts.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, 16)
    .map(([key, count]) => {
      const r = clamp(Math.round((sumR.get(key) || 0) / count), 0, 255);
      const g = clamp(Math.round((sumG.get(key) || 0) / count), 0, 255);
      const b = clamp(Math.round((sumB.get(key) || 0) / count), 0, 255);
      return { r, g, b, count, hsv: rgbToHsv(r, g, b) };
    });

  const dominant = clusters[0];
  let best = dominant;
  let bestWeight = -1;
  for (const cluster of clusters) {
    const [, s, v] = cluster.hsv;
    const vibrancyBonus = s > 0.3 && v > 0.3 ? 1.5 : 1.0;
    const weight = cluster.count * vibrancyBonus * (s + v);
    if (weight > bestWeight) {
      bestWeight = weight;
      best = cluster;
    }
  }

  const maxSaturation = Math.max(dominant.hsv[1], best.hsv[1]);
  if (maxSaturation < 0.14) {
    return MONOCHROME_METROLIST_PALETTE;
  }

  const chosenHsv =
    best.hsv[1] > 0.22 && best.hsv[2] > 0.18 && best.hsv[2] < 0.94
      ? best.hsv
      : dominant.hsv;

  const [hue, rawSat] = chosenHsv;
  const vibrantSat = clamp(rawSat * 1.15, 0.32, 0.78);
  const bgSat = clamp(rawSat * 0.78, 0.22, 0.68);

  const accentContainer = hsvToHex(hue, clamp(vibrantSat * 0.85, 0.36, 0.72), 0.94);
  const onAccentContent =
    relativeLuminance(accentContainer) > 0.36
      ? hsvToHex(hue, clamp(vibrantSat * 0.65, 0.15, 0.55), 0.12)
      : '#FDFCFE';

  const tonalContainer = hsvToHex(hue, clamp(bgSat * 0.8, 0.2, 0.58), 0.27);
  const pillSwitchTrack = hsvToHex(hue, clamp(bgSat * 0.7, 0.18, 0.52), 0.24);
  const inactiveTrack = hsvToHex(hue, clamp(bgSat * 0.45, 0.1, 0.38), 0.3);

  const gradientTop = hsvToHex(hue, clamp(bgSat, 0.24, 0.72), 0.23);
  const gradientMid = hsvToHex(hue, clamp(bgSat * 0.65, 0.14, 0.45), 0.08);
  const gradientBottom = '#000000';

  const miniPlayerContainer = hsvToHex(hue, clamp(bgSat * 0.7, 0.16, 0.48), 0.17);
  const miniPlayerSubText = hsvToHex(hue, clamp(bgSat * 0.28, 0.08, 0.24), 0.78);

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
    onTonalContent: '#F6F5FA',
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

export async function extractMetrolistPalette(coverUrl?: string | null): Promise<MetrolistPalette> {
  const cleanUrl = (coverUrl || '').trim();
  if (!cleanUrl) return DEFAULT_METROLIST_PALETTE;

  const cached = paletteCache.get(cleanUrl);
  if (cached) {
    paletteCache.delete(cleanUrl);
    paletteCache.set(cleanUrl, cached);
    return cached;
  }

  let palette = DEFAULT_METROLIST_PALETTE;
  try {
    const pixels = await loadBitmapPixels(cleanUrl);
    palette = extractPaletteFromPixels(pixels);
  } catch {
    // Fallback via backend proxy if cover host lacks CORS Access-Control-Allow-Origin
    if (cleanUrl.startsWith('http')) {
      try {
        const proxied = `/api/proxy?url=${encodeURIComponent(cleanUrl)}`;
        const pixels = await loadBitmapPixels(proxied);
        palette = extractPaletteFromPixels(pixels);
      } catch {
        palette = DEFAULT_METROLIST_PALETTE;
      }
    }
  }

  paletteCache.set(cleanUrl, palette);
  if (paletteCache.size > 36) {
    const firstKey = paletteCache.keys().next().value;
    if (firstKey) paletteCache.delete(firstKey);
  }
  return palette;
}

export function useMetrolistPalette(coverUrl?: string | null): MetrolistPalette {
  const [palette, setPalette] = useState<MetrolistPalette>(() => {
    const clean = (coverUrl || '').trim();
    return (clean && paletteCache.get(clean)) || DEFAULT_METROLIST_PALETTE;
  });

  useEffect(() => {
    let cancelled = false;
    const clean = (coverUrl || '').trim();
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
