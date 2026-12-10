import { Capacitor, registerPlugin } from '@capacitor/core';
import { App as CapApp } from '@capacitor/app';
import { StatusBar, Style } from '@capacitor/status-bar';

interface NativePlayerPluginInterface {
  openNativePlayer(options: {
    url: string;
    title: string;
    subtitle?: string;
    isLive?: boolean;
    headers?: Record<string, string>;
    bufferMb?: number;
    fallbackUrls?: string[];
  }): Promise<{ launched: boolean }>;
  setImmersiveFullscreen(options: {
    enabled: boolean;
    landscape?: boolean;
  }): Promise<{ ok: boolean }>;
  enterPictureInPicture(): Promise<{ ok: boolean }>;
  downloadMedia(options: {
    url: string;
    fileName: string;
    title: string;
  }): Promise<{ downloadId: number }>;
}

const NativePlayer = registerPlugin<NativePlayerPluginInterface>('NativePlayer');

function toAbsoluteUrl(rawUrl: string): string {
  if (!rawUrl) return rawUrl;
  if (/^https?:\/\//i.test(rawUrl)) return rawUrl;
  if (typeof window !== 'undefined' && rawUrl.startsWith('/')) {
    return `${window.location.origin}${rawUrl}`;
  }
  return rawUrl;
}

export const nativeAndroidBridge = {
  isNativeAndroid(): boolean {
    try {
      if (typeof window !== 'undefined' && ((window as any).NativePlayer || (window as any).AndroidBridge)) {
        return true;
      }
      return Capacitor.isNativePlatform() && Capacitor.getPlatform() === 'android';
    } catch {
      return false;
    }
  },

  async setupSystemBars(): Promise<void> {
    if (!this.isNativeAndroid()) return;
    try {
      await StatusBar.setStyle({ style: Style.Dark });
      await StatusBar.setBackgroundColor({ color: '#07090e' });
    } catch {
      // Ignore if plugin unavailable
    }
  },

  registerBackButtonHandler(onBack: () => boolean): () => void {
    if (!this.isNativeAndroid()) {
      return () => {};
    }
    let removed = false;
    const handlePromise = CapApp.addListener('backButton', ({ canGoBack }) => {
      const handled = onBack();
      if (handled) return;
      if (canGoBack) {
        window.history.back();
      } else {
        void CapApp.minimizeApp();
      }
    });
    return () => {
      if (removed) return;
      removed = true;
      void handlePromise.then((h) => h.remove()).catch(() => {});
    };
  },

  async setPlayerFullscreen(enabled: boolean, landscape = false): Promise<void> {
    if (!this.isNativeAndroid()) return;
    if (typeof window !== 'undefined') {
      const bridge = (window as any).NativePlayer || (window as any).AndroidBridge;
      if (bridge && typeof bridge.setImmersiveFullscreen === 'function') {
        try {
          bridge.setImmersiveFullscreen(JSON.stringify({ enabled, landscape }));
          return;
        } catch {}
      }
    }
    try {
      await NativePlayer.setImmersiveFullscreen({ enabled, landscape });
    } catch {
      // Fallback to StatusBar hide/show
      try {
        if (enabled) await StatusBar.hide();
        else await StatusBar.show();
      } catch {}
    }
  },

  supportsExternalOrExoPlayer(): boolean {
    return true;
  },

  async openNativeExoPlayer(options: {
    url: string;
    title: string;
    subtitle?: string;
    isLive?: boolean;
    headers?: Record<string, string>;
    bufferMb?: number;
    fallbackUrls?: string[];
  }): Promise<boolean> {
    const absUrl = toAbsoluteUrl(options.url);
    if (typeof window !== 'undefined') {
      const bridge = (window as any).NativePlayer || (window as any).AndroidBridge;
      if (bridge && typeof bridge.openNativePlayer === 'function') {
        try {
          const res = bridge.openNativePlayer(JSON.stringify({
            ...options,
            url: absUrl,
          }));
          if (res) return true;
        } catch {}
      }
    }
    if (this.isNativeAndroid()) {
      try {
        const res = await NativePlayer.openNativePlayer({
          ...options,
          url: absUrl,
          fallbackUrls: options.fallbackUrls?.map((u) => toAbsoluteUrl(u)),
        });
        if (res?.launched) return true;
      } catch {}
    }

    if (typeof window === 'undefined') return false;
    const isAndroid = typeof navigator !== 'undefined' && /Android/i.test(navigator.userAgent);
    if (isAndroid) {
      try {
        const cleanNoProto = absUrl.replace(/^https?:\/\//i, '');
        const scheme = absUrl.startsWith('https://') ? 'https' : 'http';
        const isM3u8 = /\.m3u8(\b|\?|$)/i.test(absUrl);
        const isMpd = /\.mpd(\b|\?|$)/i.test(absUrl);
        const mime = isMpd
          ? 'application/dash+xml'
          : isM3u8
          ? 'application/vnd.apple.mpegurl'
          : 'video/*';
        const titlePart = options.title ? `S.title=${encodeURIComponent(options.title)};` : '';
        const intentUrl = `intent://${cleanNoProto}#Intent;action=android.intent.action.VIEW;scheme=${scheme};type=${mime};${titlePart}end`;
        window.location.href = intentUrl;
        return true;
      } catch {
        return false;
      }
    }

    // Desktop / iOS: Try VLC protocol or open in new tab
    try {
      const vlcUrl = `vlc://${absUrl}`;
      const win = window.open(vlcUrl, '_blank');
      if (!win) {
        window.location.href = vlcUrl;
      }
      return true;
    } catch {
      return false;
    }
  },

  async enterPictureInPicture(): Promise<boolean> {
    if (!this.isNativeAndroid()) return false;
    if (typeof window !== 'undefined') {
      const bridge = (window as any).NativePlayer || (window as any).AndroidBridge;
      if (bridge && typeof bridge.enterPictureInPicture === 'function') {
        try {
          if (bridge.enterPictureInPicture()) return true;
        } catch {}
      }
    }
    try {
      const res = await NativePlayer.enterPictureInPicture();
      return Boolean(res?.ok);
    } catch {
      return false;
    }
  },

  async downloadWithAndroidManager(options: {
    url: string;
    fileName: string;
    title: string;
  }): Promise<boolean> {
    if (!this.isNativeAndroid()) return false;
    try {
      const res = await NativePlayer.downloadMedia({
        ...options,
        url: toAbsoluteUrl(options.url),
      });
      return typeof res?.downloadId === 'number' && res.downloadId > 0;
    } catch {
      return false;
    }
  },
};
