/**
 * Upgrades Google/YouTube Music artwork URLs from tiny 60px/120px thumbnails to
 * crisp 720px artwork, and provides a safe fallback chain (e.g. maxresdefault -> hqdefault)
 * when a YouTube video lacks a 1280x720 thumbnail.
 */
export function upgradeArtworkUrl(rawUrl?: string | null): string {
  const clean = (rawUrl || '').trim();
  if (!clean) return '';
  if (clean.startsWith('//')) return upgradeArtworkUrl(`https:${clean}`);

  if (clean.includes('googleusercontent.com') || clean.includes('ggpht.com')) {
    if (/=w\d+-h\d+/i.test(clean)) {
      return clean.replace(/=w\d+-h\d+[^&\s]*/i, '=w720-h720-l90-rj');
    }
    if (/=s\d+/i.test(clean)) {
      return clean.replace(/=s\d+[^&\s]*/i, '=s720-c-k-c0x00ffffff-no-rj');
    }
    if (!clean.includes('=')) {
      return `${clean}=w720-h720-l90-rj`;
    }
    return clean;
  }

  if (clean.includes('ytimg.com/vi/')) {
    return clean.replace(
      /\/(?:default|mqdefault|hqdefault|sddefault)\.jpg(\?.*)?$/i,
      '/maxresdefault.jpg$1'
    );
  }

  return clean;
}

export function getArtworkFallbackUrl(failedUrl: string): string | null {
  const clean = (failedUrl || '').trim();
  if (!clean) return null;

  if (clean.includes('ytimg.com/vi/') && clean.includes('/maxresdefault.jpg')) {
    return clean.replace('/maxresdefault.jpg', '/hqdefault.jpg');
  }
  if (clean.includes('ytimg.com/vi/') && clean.includes('/sddefault.jpg')) {
    return clean.replace('/sddefault.jpg', '/hqdefault.jpg');
  }
  if (clean.includes('=w720-h720-l90-rj')) {
    return clean.replace('=w720-h720-l90-rj', '=w544-h544-l90-rj');
  }
  return null;
}
