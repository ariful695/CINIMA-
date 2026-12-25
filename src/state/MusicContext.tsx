import React, { createContext, useContext, useState, useEffect, useRef, useCallback, useMemo } from 'react';
import {
  MusicTrack,
  MusicPlaylist,
  MusicQuality,
  RepeatMode,
  MusicViewMode,
  AudioOutputDevice,
  PlaybackContextInfo,
} from '../types/music';
import { musicService } from '../services/musicService';
import {
  scanAudioOutputs,
  detectAudioOutputsWithUserPrompt,
  requestBluetoothAudioDevice,
  subscribeAudioDeviceChanges,
} from '../services/audioOutputService';
import { resolveApiUrl } from '../utils/apiBase';
import { Capacitor } from '@capacitor/core';
import { App as CapApp } from '@capacitor/app';

declare global {
  interface Window {
    YT?: any;
    onYouTubeIframeAPIReady?: () => void;
  }
}

interface MusicContextValue {
  // Current playback state (progress lives in MusicProgressContext to avoid cascade re-renders)
  currentTrack: MusicTrack | null;
  isPlaying: boolean;
  isBuffering: boolean;
  volume: number;
  isMuted: boolean;
  queue: MusicTrack[];
  queueIndex: number;
  isShuffled: boolean;
  repeatMode: RepeatMode;
  audioQuality: MusicQuality;
  likedTrackIds: Set<string>;
  followedArtistIds: Set<string>;

  // Smart Context & Spotify-style Autoplay Radio
  playbackContext: PlaybackContextInfo;
  autoplayEnabled: boolean;
  toggleAutoplay: () => void;
  autoplayRadioQueue: MusicTrack[];
  detectedGenre: string | null;
  detectedMood: string | null;

  // UI state & Modals
  isPlayerOpen: boolean;
  playerInitialTab: 'player' | 'lyrics' | 'queue' | 'quality';
  isQueueOpen: boolean;
  isLyricsOpen: boolean;
  isQualityModalOpen: boolean;
  activeMusicView: MusicViewMode;
  selectedPlaylist: MusicPlaylist | null;
  selectedArtistId: string | null;
  selectedArtistName: string | null;
  activeGenreQuery: string | null;
  recentSearches: string[];

  // Sleep Timer
  sleepTimerRemainingMs: number | null;
  sleepAfterCurrentSong: boolean;
  setSleepTimerMinutes: (minutes: number) => void;
  setSleepAfterCurrentSong: (enabled: boolean) => void;
  cancelSleepTimer: () => void;

  // Actions
  playTrack: (
    track: MusicTrack,
    newQueue?: MusicTrack[],
    context?: PlaybackContextInfo
  ) => void;
  playShuffled: (tracks: MusicTrack[], context?: PlaybackContextInfo) => void;
  playAlbum: (albumId: string, startTrackIndex?: number) => Promise<void>;
  togglePlayPause: () => void;
  seekTo: (seconds: number) => void;
  skipBy: (deltaSeconds: number) => void;
  setVolume: (volume: number) => void;
  toggleMute: () => void;
  playNext: () => void;
  playPrevious: () => void;
  toggleShuffle: () => void;
  toggleRepeat: () => void;
  toggleLike: (track: MusicTrack) => void;
  toggleFollow: (artistId: string) => void;
  addToQueue: (track: MusicTrack) => void;
  removeFromQueue: (index: number) => void;
  reorderQueue: (fromIndex: number, toIndex: number) => void;
  clearQueue: () => void;
  setQuality: (quality: MusicQuality) => void;
  addRecentSearch: (query: string) => void;
  clearRecentSearches: () => void;

  // Modal openers
  openPlayer: (tab?: 'player' | 'lyrics' | 'queue' | 'quality') => void;
  closePlayer: () => void;
  openQueue: () => void;
  closeQueue: () => void;
  openLyrics: () => void;
  closeLyrics: () => void;
  openQualityModal: () => void;
  closeQualityModal: () => void;

  // Navigation
  setActiveMusicView: (view: MusicViewMode) => void;
  openPlaylistView: (playlist: MusicPlaylist) => void;
  openArtistView: (artistId: string, artistName?: string) => void;
  openGenreView: (query: string) => void;

  // Audio Output & Bluetooth / External Sound System Detection
  audioOutputs: AudioOutputDevice[];
  activeAudioOutput: AudioOutputDevice;
  externalAudioConnected: boolean;
  canSwitchSink: boolean;
  canWebBluetooth: boolean;
  labelsHidden: boolean;
  scanningAudioOutputs: boolean;
  audioOutputNotice: string | null;
  refreshAudioOutputs: (requestPermission?: boolean) => Promise<void>;
  selectAudioOutputDevice: (deviceId: string) => Promise<boolean>;
  pairBluetoothAudio: () => Promise<string | null>;
}

interface MusicProgressValue {
  currentTime: number;
  duration: number;
}

const MusicContext = createContext<MusicContextValue | undefined>(undefined);
const MusicProgressContext = createContext<MusicProgressValue>({ currentTime: 0, duration: 0 });

let ytApiPromise: Promise<void> | null = null;
function loadYouTubeIframeApi(): Promise<void> {
  if (typeof window === 'undefined') return Promise.resolve();
  if (window.YT && window.YT.Player) return Promise.resolve();
  if (ytApiPromise) return ytApiPromise;

  ytApiPromise = new Promise<void>((resolve) => {
    const prevCallback = window.onYouTubeIframeAPIReady;
    window.onYouTubeIframeAPIReady = () => {
      if (prevCallback) prevCallback();
      resolve();
    };
    const existing = document.querySelector('script[src*="youtube.com/iframe_api"]');
    if (!existing) {
      const script = document.createElement('script');
      script.src = 'https://www.youtube.com/iframe_api';
      script.async = true;
      document.head.appendChild(script);
    }
    setTimeout(() => {
      if (window.YT && window.YT.Player) resolve();
    }, 1500);
  });
  return ytApiPromise;
}

export const MusicProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [currentTrack, setCurrentTrack] = useState<MusicTrack | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [isBuffering, setIsBuffering] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [volume, setVolumeState] = useState(0.85);
  const [isMuted, setIsMuted] = useState(false);

  const [queue, setQueue] = useState<MusicTrack[]>([]);
  const [queueIndex, setQueueIndex] = useState(0);
  const [isShuffled, setIsShuffled] = useState(false);
  const [repeatMode, setRepeatMode] = useState<RepeatMode>('off');
  const [audioQuality, setAudioQualityState] = useState<MusicQuality>(() =>
    musicService.getPreferredQuality()
  );

  const [likedTrackIds, setLikedTrackIds] = useState<Set<string>>(() =>
    musicService.getLikedTrackIds()
  );
  const [followedArtistIds, setFollowedArtistIds] = useState<Set<string>>(() =>
    musicService.getFollowedArtistIds()
  );

  // Views & Modals
  const [isPlayerOpen, setIsPlayerOpen] = useState(false);
  const [playerInitialTab, setPlayerInitialTab] = useState<'player' | 'lyrics' | 'queue' | 'quality'>('player');
  const [isQueueOpen, setIsQueueOpen] = useState(false);
  const [isLyricsOpen, setIsLyricsOpen] = useState(false);
  const [isQualityModalOpen, setIsQualityModalOpen] = useState(false);
  const [activeMusicView, setActiveMusicView] = useState<MusicViewMode>('home');
  const [selectedPlaylist, setSelectedPlaylist] = useState<MusicPlaylist | null>(null);
  const [selectedArtistId, setSelectedArtistId] = useState<string | null>(null);
  const [selectedArtistName, setSelectedArtistName] = useState<string | null>(null);
  const [activeGenreQuery, setActiveGenreQuery] = useState<string | null>(null);
  const [recentSearches, setRecentSearches] = useState<string[]>(() =>
    musicService.getRecentSearches()
  );

  // Sleep Timer state
  const [sleepTimerRemainingMs, setSleepTimerRemainingMs] = useState<number | null>(null);
  const [sleepAfterCurrentSong, setSleepAfterCurrentSongState] = useState(false);
  const sleepAfterCurrentSongRef = useRef(false);

  // Audio Output / Bluetooth / External Sound System Detection State
  const [audioOutputs, setAudioOutputs] = useState<AudioOutputDevice[]>([
    {
      deviceId: 'default',
      label: 'Phone Speaker',
      category: 'speaker',
      isExternal: false,
      isDefault: true,
      source: 'media-devices',
    },
  ]);
  const [selectedSinkId, setSelectedSinkId] = useState<string>('default');
  const [activeAudioOutput, setActiveAudioOutput] = useState<AudioOutputDevice>({
    deviceId: 'default',
    label: 'Phone Speaker',
    category: 'speaker',
    isExternal: false,
    isDefault: true,
    source: 'media-devices',
  });
  const [externalAudioConnected, setExternalAudioConnected] = useState(false);
  const [canSwitchSink, setCanSwitchSink] = useState(false);
  const [canWebBluetooth, setCanWebBluetooth] = useState(false);
  const [labelsHidden, setLabelsHidden] = useState(false);
  const [scanningAudioOutputs, setScanningAudioOutputs] = useState(false);
  const [audioOutputNotice, setAudioOutputNotice] = useState<string | null>(null);
  const prevExternalLabelRef = useRef<string | null>(null);
  const initialAudioScanDoneRef = useRef(false);
  const noticeTimerRef = useRef<number | null>(null);

  // Playback Context & Metrolist Automix Radio state
  const [playbackContext, setPlaybackContext] = useState<PlaybackContextInfo>({
    type: 'single',
    label: 'YouTube Music',
  });
  const [autoplayEnabled, setAutoplayEnabledState] = useState<boolean>(() =>
    musicService.getAutoplayEnabled()
  );
  const [autoplayRadioQueue, setAutoplayRadioQueue] = useState<MusicTrack[]>([]);
  const [detectedGenre, setDetectedGenre] = useState<string | null>(null);
  const [detectedMood, setDetectedMood] = useState<string | null>(null);

  const audioRef = useRef<HTMLAudioElement | null>(null);
  const ytContainerRef = useRef<HTMLDivElement | null>(null);
  const ytPlayerRef = useRef<any>(null);
  const ytReadyRef = useRef(false);
  const ytCandidatesRef = useRef<string[]>([]);
  const ytCandidateIdxRef = useRef(0);
  const [ytActiveId, setYtActiveId] = useState<string | null>(null);

  const originalQueueRef = useRef<MusicTrack[]>([]);
  const queueRef = useRef<MusicTrack[]>([]);
  const queueIndexRef = useRef<number>(0);
  const repeatModeRef = useRef<RepeatMode>(repeatMode);
  const ytActiveRef = useRef<string | null>(ytActiveId);
  const currentTrackRef = useRef<MusicTrack | null>(currentTrack);
  const currentTimeRef = useRef<number>(0);
  const durationRef = useRef<number>(0);
  const proxyTriedRef = useRef(false);
  const consecutiveAutoSkipRef = useRef(0);
  const autoAdvancingRef = useRef(false);
  const wantPlayingRef = useRef(false);
  const explicitPauseRef = useRef(false);
  const bgResumeAttemptsRef = useRef(0);
  const lastPositionSyncRef = useRef(0);
  const playNextRef = useRef<(fromAutoSkip?: boolean) => void>(() => {});
  const togglePlayPauseRef = useRef<() => void>(() => {});
  const pausePlaybackRef = useRef<() => void>(() => {});
  const resumePlaybackRef = useRef<() => void>(() => {});
  const playPreviousRef = useRef<() => void>(() => {});
  const seekToRef = useRef<(sec: number) => void>(() => {});
  const playSessionIdRef = useRef(0);
  const playbackContextRef = useRef<PlaybackContextInfo>(playbackContext);
  const autoplayEnabledRef = useRef<boolean>(autoplayEnabled);
  const autoplayRadioQueueRef = useRef<MusicTrack[]>(autoplayRadioQueue);
  const detectedGenreRef = useRef<string | null>(detectedGenre);
  const detectedMoodRef = useRef<string | null>(detectedMood);
  const playedTrackIdsRef = useRef<string[]>([]);
  const playedSongKeysRef = useRef<string[]>([]);

  const normalizeSongKey = useCallback((title?: string, artist?: string): string => {
    const cleanTitle = (title || '')
      .toLowerCase()
      .replace(/\s*[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?|visualizer|mv)|lyric(?:s)?\s*(?:video)?|full\s*(?:song|video|audio)|hd|4k|8k|remaster(?:ed)?|feat\.?|ft\.?|from\s+["']?[^)\]]*)[^)\]]*[\)\]]/gi, '')
      .replace(/\s*(?:[-–—|]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?)|lyric(?:s)?\s*video|full\s*(?:song|video|audio)|from\s+.+|remaster(?:ed)?|radio\s*edit|single\s*version|live\s*version|acoustic\s*version).*)$/gi, '')
      .replace(/\s+(?:feat\.?|ft\.?)\s+.+$/gi, '')
      .replace(/[^a-z0-9]/g, '');
    const primaryArtist = (artist || '')
      .toLowerCase()
      .split(/[,&|/]|feat\.?|ft\.?/i)[0]
      ?.replace(/[^a-z0-9]/g, '') || '';
    if (!cleanTitle) return '';
    return `${cleanTitle}::${primaryArtist}`;
  }, []);

  const dedupeRadioCandidates = useCallback(
    (
      candidates: MusicTrack[],
      excludeIds: Set<string>,
      excludeKeys: Set<string>
    ): MusicTrack[] => {
      const seenIds = new Set<string>(excludeIds);
      const seenKeys = new Set<string>(excludeKeys);
      const out: MusicTrack[] = [];
      for (const item of candidates) {
        if (!item?.id || seenIds.has(item.id)) continue;
        const key = normalizeSongKey(item.title, item.artist);
        if (key && seenKeys.has(key)) continue;
        seenIds.add(item.id);
        if (key) seenKeys.add(key);
        out.push(item);
      }
      return out;
    },
    [normalizeSongKey]
  );

  useEffect(() => {
    queueRef.current = queue;
  }, [queue]);

  useEffect(() => {
    queueIndexRef.current = queueIndex;
  }, [queueIndex]);

  useEffect(() => {
    playbackContextRef.current = playbackContext;
  }, [playbackContext]);

  useEffect(() => {
    autoplayEnabledRef.current = autoplayEnabled;
  }, [autoplayEnabled]);

  useEffect(() => {
    autoplayRadioQueueRef.current = autoplayRadioQueue;
  }, [autoplayRadioQueue]);

  useEffect(() => {
    detectedGenreRef.current = detectedGenre;
  }, [detectedGenre]);

  useEffect(() => {
    detectedMoodRef.current = detectedMood;
  }, [detectedMood]);

  useEffect(() => {
    repeatModeRef.current = repeatMode;
  }, [repeatMode]);

  useEffect(() => {
    ytActiveRef.current = ytActiveId;
  }, [ytActiveId]);

  useEffect(() => {
    currentTrackRef.current = currentTrack;
  }, [currentTrack]);

  useEffect(() => {
    currentTimeRef.current = currentTime;
  }, [currentTime]);

  useEffect(() => {
    durationRef.current = duration;
  }, [duration]);

  // Persistent single DOM-mounted HTMLAudioElement for the lifetime of MusicProvider
  useEffect(() => {
    const audio = audioRef.current;
    if (!audio) return;

    audio.preload = 'auto';
    audio.volume = 0.85;
    audio.setAttribute('playsinline', 'true');
    audio.setAttribute('webkit-playsinline', 'true');

    const onTimeUpdate = () => {
      if (!ytActiveRef.current) {
        currentTimeRef.current = audio.currentTime;
        setCurrentTime(audio.currentTime);
        if (audio.currentTime > 0) setIsBuffering(false);
      }
    };

    const onDurationChange = () => {
      if (!ytActiveRef.current && audio.duration && !isNaN(audio.duration) && isFinite(audio.duration)) {
        durationRef.current = audio.duration;
        setDuration(audio.duration);
      }
    };

    const onWaiting = () => {
      if (!ytActiveRef.current) setIsBuffering(true);
    };

    const onCanPlay = () => {
      if (!ytActiveRef.current) setIsBuffering(false);
    };

    const onPlaying = () => {
      if (!ytActiveRef.current) {
        consecutiveAutoSkipRef.current = 0;
        bgResumeAttemptsRef.current = 0;
        explicitPauseRef.current = false;
        setIsPlaying(true);
        setIsBuffering(false);
      }
    };

    const onPlay = () => {
      if (!ytActiveRef.current) {
        explicitPauseRef.current = false;
        setIsPlaying(true);
        if (audio.readyState >= 3) setIsBuffering(false);
      }
    };

    const onPause = () => {
      if (!ytActiveRef.current) {
        const isBackgroundTransient =
          !explicitPauseRef.current &&
          wantPlayingRef.current &&
          !audio.ended &&
          (document.hidden || document.visibilityState === 'hidden');

        if (isBackgroundTransient && bgResumeAttemptsRef.current < 2) {
          bgResumeAttemptsRef.current += 1;
          try {
            if ('mediaSession' in navigator) {
              navigator.mediaSession.playbackState = 'playing';
            }
          } catch {
            // ignore
          }
          audio.play().catch(() => {
            setIsPlaying(false);
            setIsBuffering(false);
          });
          return;
        }

        setIsPlaying(false);
        setIsBuffering(false);
      }
    };

    const onEnded = () => {
      if (ytActiveRef.current) return;
      if (sleepAfterCurrentSongRef.current) {
        sleepAfterCurrentSongRef.current = false;
        setSleepAfterCurrentSongState(false);
        wantPlayingRef.current = false;
        explicitPauseRef.current = true;
        setIsPlaying(false);
        return;
      }
      if (repeatModeRef.current === 'one') {
        audio.currentTime = 0;
        audio.play().catch(() => {});
        return;
      }
      playNextRef.current(false);
    };

    const onError = () => {
      if (ytActiveRef.current) return;
      const track = currentTrackRef.current;
      if (track && !proxyTriedRef.current && audio.src && !audio.src.includes('/api/music/stream-proxy')) {
        const directUrl = audio.src;
        if (directUrl.startsWith('http')) {
          proxyTriedRef.current = true;
          audio.src = resolveApiUrl(`/api/music/stream-proxy?url=${encodeURIComponent(directUrl)}`);
          audio.play().catch(() => {
            if (
              consecutiveAutoSkipRef.current < 3 &&
              (queueRef.current.length > 1 || autoplayEnabledRef.current)
            ) {
              const sid = playSessionIdRef.current;
              window.setTimeout(() => {
                if (playSessionIdRef.current === sid) playNextRef.current(true);
              }, 250);
            } else {
              wantPlayingRef.current = false;
              setIsBuffering(false);
              setIsPlaying(false);
            }
          });
          return;
        }
      }
      if (
        consecutiveAutoSkipRef.current < 3 &&
        (queueRef.current.length > 1 || autoplayEnabledRef.current)
      ) {
        const sid = playSessionIdRef.current;
        window.setTimeout(() => {
          if (playSessionIdRef.current === sid) playNextRef.current(true);
        }, 250);
        return;
      }
      wantPlayingRef.current = false;
      setIsBuffering(false);
      setIsPlaying(false);
    };

    audio.addEventListener('timeupdate', onTimeUpdate);
    audio.addEventListener('durationchange', onDurationChange);
    audio.addEventListener('waiting', onWaiting);
    audio.addEventListener('canplay', onCanPlay);
    audio.addEventListener('playing', onPlaying);
    audio.addEventListener('play', onPlay);
    audio.addEventListener('pause', onPause);
    audio.addEventListener('ended', onEnded);
    audio.addEventListener('error', onError);

    return () => {
      audio.removeEventListener('timeupdate', onTimeUpdate);
      audio.removeEventListener('durationchange', onDurationChange);
      audio.removeEventListener('waiting', onWaiting);
      audio.removeEventListener('canplay', onCanPlay);
      audio.removeEventListener('playing', onPlaying);
      audio.removeEventListener('play', onPlay);
      audio.removeEventListener('pause', onPause);
      audio.removeEventListener('ended', onEnded);
      audio.removeEventListener('error', onError);
      audio.pause();
      audio.src = '';
    };
  }, []);

  // Initialize & drive YouTube IFrame Player API when ytActiveId is set
  useEffect(() => {
    if (!ytActiveId) {
      if (ytPlayerRef.current && ytReadyRef.current) {
        try {
          ytPlayerRef.current.pauseVideo?.();
        } catch {
          // ignore
        }
      }
      return;
    }

    let cancelled = false;
    setIsBuffering(true);

    loadYouTubeIframeApi().then(() => {
      if (cancelled || !window.YT || !window.YT.Player || !ytContainerRef.current) return;

      if (ytPlayerRef.current && ytReadyRef.current) {
        try {
          ytPlayerRef.current.loadVideoById(ytActiveId);
          ytPlayerRef.current.setVolume(isMuted ? 0 : Math.round(volume * 100));
          ytPlayerRef.current.playVideo();
          return;
        } catch {
          // recreate below
        }
      }

      ytPlayerRef.current = new window.YT.Player(ytContainerRef.current, {
        videoId: ytActiveId,
        height: '10',
        width: '10',
        playerVars: {
          autoplay: 1,
          controls: 0,
          disablekb: 1,
          fs: 0,
          modestbranding: 1,
          playsinline: 1,
          origin: window.location.origin,
        },
        events: {
          onReady: (ev: any) => {
            if (cancelled) return;
            ytReadyRef.current = true;
            ev.target.setVolume(isMuted ? 0 : Math.round(volume * 100));
            ev.target.playVideo();
          },
          onStateChange: (ev: any) => {
            if (cancelled || !ytActiveRef.current) return;
            const YTState = window.YT?.PlayerState;
            if (!YTState) return;

            if (ev.data === YTState.PLAYING) {
              consecutiveAutoSkipRef.current = 0;
              setIsPlaying(true);
              setIsBuffering(false);
              const d = ev.target.getDuration?.();
              if (d && d > 0) {
                durationRef.current = d;
                setDuration(d);
              }
            } else if (ev.data === YTState.PAUSED) {
              setIsPlaying(false);
              setIsBuffering(false);
            } else if (ev.data === YTState.BUFFERING) {
              setIsBuffering(true);
            } else if (ev.data === YTState.ENDED) {
              setIsBuffering(false);
              if (sleepAfterCurrentSongRef.current) {
                sleepAfterCurrentSongRef.current = false;
                setSleepAfterCurrentSongState(false);
                wantPlayingRef.current = false;
                explicitPauseRef.current = true;
                setIsPlaying(false);
              } else if (repeatModeRef.current === 'one') {
                ev.target.seekTo(0, true);
                ev.target.playVideo();
              } else {
                playNextRef.current(false);
              }
            }
          },
          onError: () => {
            if (cancelled) return;
            const nextIdx = ytCandidateIdxRef.current + 1;
            if (nextIdx < ytCandidatesRef.current.length) {
              ytCandidateIdxRef.current = nextIdx;
              const fallbackId = ytCandidatesRef.current[nextIdx];
              setYtActiveId(fallbackId);
            } else {
              const track = currentTrackRef.current;
              setYtActiveId(null);
              ytActiveRef.current = null;
              const audio = audioRef.current;
              if (audio && track?.audioUrl) {
                audio.src = resolveApiUrl(track.audioUrl);
                audio.play().catch(() => {
                  if (
                    consecutiveAutoSkipRef.current < 3 &&
                    (queueRef.current.length > 1 || autoplayEnabledRef.current)
                  ) {
                    const sid = playSessionIdRef.current;
                    window.setTimeout(() => {
                      if (playSessionIdRef.current === sid) playNextRef.current(true);
                    }, 250);
                  } else {
                    setIsBuffering(false);
                    setIsPlaying(false);
                  }
                });
              } else if (
                consecutiveAutoSkipRef.current < 3 &&
                (queueRef.current.length > 1 || autoplayEnabledRef.current)
              ) {
                const sid = playSessionIdRef.current;
                window.setTimeout(() => {
                  if (playSessionIdRef.current === sid) playNextRef.current(true);
                }, 250);
              } else {
                setIsBuffering(false);
                setIsPlaying(false);
              }
            }
          },
        },
      });
    });

    return () => {
      cancelled = true;
    };
  }, [ytActiveId]);

  // Smooth 150ms ticker for both HTML5 audio & YouTube playback timelines (isolated to MusicProgressContext)
  useEffect(() => {
    if (!isPlaying) return;

    const timer = window.setInterval(() => {
      if (ytActiveId) {
        const player = ytPlayerRef.current;
        if (player && ytReadyRef.current && typeof player.getCurrentTime === 'function') {
          const cur = Number(player.getCurrentTime() || 0);
          const dur = Number(player.getDuration?.() || 0);
          if (dur > 0 && Math.abs(dur - durationRef.current) > 0.25) {
            durationRef.current = dur;
            setDuration(dur);
          }
          if (!isNaN(cur) && Math.abs(cur - currentTimeRef.current) >= 0.05) {
            currentTimeRef.current = cur;
            setCurrentTime(cur);
            if (cur > 0 && player.getPlayerState?.() === window.YT?.PlayerState?.PLAYING) {
              setIsBuffering(false);
            }
          }
        }
      } else {
        const audio = audioRef.current;
        if (audio && !audio.paused) {
          const cur = audio.currentTime;
          if (!isNaN(cur) && Math.abs(cur - currentTimeRef.current) >= 0.05) {
            currentTimeRef.current = cur;
            setCurrentTime(cur);
            if (cur > 0) setIsBuffering(false);
          }
        }
      }
    }, 150);

    return () => window.clearInterval(timer);
  }, [ytActiveId, isPlaying]);

  const resolveAudioUrl = useCallback((track: MusicTrack, quality: MusicQuality) => {
    if (quality === '96' && track.audioUrl96) return track.audioUrl96;
    if (quality === '160' && track.audioUrl160) return track.audioUrl160;
    return track.audioUrl || track.audioUrl160 || track.audioUrl96;
  }, []);

  // MediaSession API setup for background playback notification & lock screen controls
  useEffect(() => {
    if (typeof window === 'undefined' || !('mediaSession' in navigator)) return;

    if (currentTrack) {
      try {
        navigator.mediaSession.metadata = new MediaMetadata({
          title: currentTrack.title,
          artist: currentTrack.artist,
          album: currentTrack.album || 'AVOPLAY',
          artwork: currentTrack.coverUrl
            ? [
                { src: currentTrack.coverUrl, sizes: '96x96', type: 'image/jpeg' },
                { src: currentTrack.coverUrl, sizes: '128x128', type: 'image/jpeg' },
                { src: currentTrack.coverUrl, sizes: '256x256', type: 'image/jpeg' },
                { src: currentTrack.coverUrl, sizes: '512x512', type: 'image/jpeg' },
              ]
            : [],
        });
      } catch {
        // ignore
      }
    }

    const setAction = (action: MediaSessionAction, handler: MediaSessionActionHandler | null) => {
      try {
        navigator.mediaSession.setActionHandler(action, handler);
      } catch {
        // unsupported action
      }
    };

    setAction('play', () => {
      resumePlaybackRef.current();
    });
    setAction('pause', () => {
      pausePlaybackRef.current();
    });
    setAction('previoustrack', () => {
      playPreviousRef.current();
    });
    setAction('nexttrack', () => {
      playNextRef.current();
    });
    setAction('seekto', (details) => {
      if (typeof details.seekTime === 'number') {
        seekToRef.current(details.seekTime);
      }
    });
    setAction('seekbackward', (details) => {
      const skip = details.seekOffset || 10;
      seekToRef.current(Math.max(0, currentTimeRef.current - skip));
    });
    setAction('seekforward', (details) => {
      const skip = details.seekOffset || 10;
      seekToRef.current(Math.min(durationRef.current || 300, currentTimeRef.current + skip));
    });
    setAction('stop', () => {
      pausePlaybackRef.current();
    });
  }, [currentTrack]);

  // Keep MediaSession playbackState synchronized
  useEffect(() => {
    if (typeof window === 'undefined' || !('mediaSession' in navigator)) return;
    try {
      navigator.mediaSession.playbackState = isPlaying ? 'playing' : 'paused';
    } catch {
      // ignore
    }
  }, [isPlaying]);

  // Keep position state synced periodically (max ~1/sec) with lock screen
  useEffect(() => {
    if (
      typeof window === 'undefined' ||
      !('mediaSession' in navigator) ||
      typeof navigator.mediaSession.setPositionState !== 'function'
    )
      return;
    const now = Date.now();
    if (isPlaying && now - lastPositionSyncRef.current < 950) return;
    lastPositionSyncRef.current = now;
    const dur = durationRef.current;
    const cur = currentTimeRef.current;
    if (dur > 0 && cur >= 0 && cur <= dur) {
      try {
        navigator.mediaSession.setPositionState({
          duration: dur,
          playbackRate: isPlaying ? 1 : 0,
          position: Math.min(cur, dur),
        });
      } catch {
        // ignore
      }
    }
  }, [currentTime, duration, isPlaying]);

  // Keep background audio active across tab/app minimize, lock screen, and foreground restore
  useEffect(() => {
    const ensureBackgroundAudioAlive = () => {
      if (!wantPlayingRef.current || explicitPauseRef.current || !currentTrackRef.current) return;
      if (!ytActiveRef.current) {
        const audio = audioRef.current;
        if (audio && audio.paused && audio.src) {
          audio.play().catch(() => {});
        }
      } else if (!document.hidden && ytPlayerRef.current && ytReadyRef.current) {
        try {
          ytPlayerRef.current.playVideo?.();
        } catch {
          // ignore
        }
      }
    };

    const handleVisibility = () => {
      if (document.hidden) {
        bgResumeAttemptsRef.current = 0;
        ensureBackgroundAudioAlive();
      } else {
        ensureBackgroundAudioAlive();
      }
    };

    const handlePageShow = () => {
      ensureBackgroundAudioAlive();
    };

    const handleFocus = () => {
      ensureBackgroundAudioAlive();
    };

    document.addEventListener('visibilitychange', handleVisibility);
    window.addEventListener('pageshow', handlePageShow);
    window.addEventListener('focus', handleFocus);

    let capListenerRemoved = false;
    let capHandlePromise: Promise<{ remove: () => Promise<void> }> | null = null;
    if (Capacitor.isNativePlatform()) {
      capHandlePromise = CapApp.addListener('appStateChange', () => {
        bgResumeAttemptsRef.current = 0;
        ensureBackgroundAudioAlive();
      });
    }

    return () => {
      document.removeEventListener('visibilitychange', handleVisibility);
      window.removeEventListener('pageshow', handlePageShow);
      window.removeEventListener('focus', handleFocus);
      if (capHandlePromise && !capListenerRemoved) {
        capListenerRemoved = true;
        void capHandlePromise.then((h) => h.remove()).catch(() => {});
      }
    };
  }, []);

  const toggleAutoplay = useCallback(() => {
    setAutoplayEnabledState((prev) => {
      const next = !prev;
      autoplayEnabledRef.current = next;
      musicService.setAutoplayEnabled(next);
      return next;
    });
  }, []);

  const playTrack = useCallback(
    (
      track: MusicTrack,
      newQueue?: MusicTrack[],
      context?: PlaybackContextInfo,
      fromAutoSkip = false
    ) => {
      const sessionId = ++playSessionIdRef.current;
      if (!fromAutoSkip) {
        consecutiveAutoSkipRef.current = 0;
      }
      wantPlayingRef.current = true;
      explicitPauseRef.current = false;
      bgResumeAttemptsRef.current = 0;
      const audio = audioRef.current;
      proxyTriedRef.current = false;

      currentTimeRef.current = 0;
      durationRef.current = track.duration || 210;
      setCurrentTrack(track);
      setCurrentTime(0);
      setDuration(track.duration || 210);
      setIsBuffering(true);
      musicService.addToHistory(track);
      if (track.id) {
        playedTrackIdsRef.current = [
          track.id,
          ...playedTrackIdsRef.current.filter((id) => id !== track.id),
        ].slice(0, 80);
      }
      const playedKey = normalizeSongKey(track.title, track.artist);
      if (playedKey) {
        playedSongKeysRef.current = [
          playedKey,
          ...playedSongKeysRef.current.filter((k) => k !== playedKey),
        ].slice(0, 80);
      }

      if (track.genre) {
        setDetectedGenre(track.genre);
        detectedGenreRef.current = track.genre;
      }
      if (track.mood) {
        setDetectedMood(track.mood);
        detectedMoodRef.current = track.mood;
      }

      // Handle queue and context with pristine separation:
      // When playing an album/playlist, strictly queue the album's tracks in track order.
      // When clicking a single track from Search, Home, or Artist Top Tracks:
      // Clear out the stale queue and set queue to [track] so old songs don't linger!
      let effectiveQueue = queueRef.current;
      if (newQueue && newQueue.length > 0) {
        setQueue(newQueue);
        queueRef.current = newQueue;
        originalQueueRef.current = [...newQueue];
        const idx = newQueue.findIndex((t) => t.id === track.id);
        const resolvedIdx = idx >= 0 ? idx : 0;
        setQueueIndex(resolvedIdx);
        queueIndexRef.current = resolvedIdx;
        effectiveQueue = newQueue;
        const ctx: PlaybackContextInfo = context || {
          type: 'playlist',
          label: track.album || 'Playlist',
          albumId: track.albumId,
        };
        setPlaybackContext(ctx);
        playbackContextRef.current = ctx;
      } else {
        const singleQueue = [track];
        setQueue(singleQueue);
        queueRef.current = singleQueue;
        originalQueueRef.current = singleQueue;
        setQueueIndex(0);
        queueIndexRef.current = 0;
        effectiveQueue = singleQueue;
        const ctx: PlaybackContextInfo = context || {
          type: 'single',
          label: track.title,
          albumId: track.albumId,
        };
        setPlaybackContext(ctx);
        playbackContextRef.current = ctx;
      }

      // Spotify-Style Autoplay: Defer radio fetch slightly so audio startup gets 100% network priority
      const radioExcludeIdsSet = new Set<string>([
        ...effectiveQueue.map((t) => t.id),
        ...playedTrackIdsRef.current,
      ]);
      const radioExcludeKeysSet = new Set<string>([
        ...effectiveQueue.map((t) => normalizeSongKey(t.title, t.artist)).filter(Boolean),
        ...playedSongKeysRef.current,
      ]);
      window.setTimeout(() => {
        if (playSessionIdRef.current !== sessionId) return;
        musicService
          .getRadioRecommendations(track, Array.from(radioExcludeIdsSet))
          .then((res) => {
            if (playSessionIdRef.current !== sessionId) return;
            if (res.genre) {
              setDetectedGenre(res.genre);
              detectedGenreRef.current = res.genre;
            }
            if (res.mood) {
              setDetectedMood(res.mood);
              detectedMoodRef.current = res.mood;
            }
            const freshRadio = dedupeRadioCandidates(
              res.tracks || [],
              radioExcludeIdsSet,
              radioExcludeKeysSet
            );
            setAutoplayRadioQueue(freshRadio);
            autoplayRadioQueueRef.current = freshRadio;
          })
          .catch(() => {});
      }, 600);

      if (
        track.sourceType === 'youtube' ||
        track.sourceType === 'itunes' ||
        track.sourceType === 'flix-music' ||
        Boolean(track.youtubeId) ||
        (track.youtubeIds && track.youtubeIds.length > 0) ||
        !track.audioUrl
      ) {
        const candidates =
          track.youtubeIds && track.youtubeIds.length > 0
            ? track.youtubeIds
            : track.youtubeId
            ? [track.youtubeId]
            : /^[A-Za-z0-9_-]{11}$/.test(track.id)
            ? [track.id]
            : [];

        if (track.audioUrl && audio && track.audioUrl.startsWith('/api/music/stream-proxy')) {
          setYtActiveId(null);
          ytActiveRef.current = null;
          audio.src = resolveApiUrl(track.audioUrl);
          audio.currentTime = 0;
          audio.play().catch(() => setIsPlaying(false));
          return;
        }

        if (candidates.length > 0) {
          if (audio) audio.pause();
          ytCandidatesRef.current = candidates;
          ytCandidateIdxRef.current = 0;
          ytActiveRef.current = candidates[0];
          setYtActiveId(candidates[0]);
          setIsPlaying(true);
        } else {
          setYtActiveId(null);
          ytActiveRef.current = null;

          musicService
            .resolveStream(track.title, track.artist, track.duration, track.youtubeId || track.id)
            .then((res) => {
              if (playSessionIdRef.current !== sessionId) return;

              if (res.directAudioUrl && audio) {
                setYtActiveId(null);
                ytActiveRef.current = null;
                audio.src = resolveApiUrl(res.directAudioUrl);
                audio.currentTime = 0;
                audio.play().catch(() => setIsPlaying(false));
                if (res.duration) {
                  durationRef.current = res.duration;
                  setDuration(res.duration);
                }
                return;
              }

              const resolvedList =
                res.youtubeIds && res.youtubeIds.length > 0
                  ? res.youtubeIds
                  : res.youtubeId
                  ? [res.youtubeId]
                  : [];
              if (resolvedList.length > 0) {
                track.youtubeId = resolvedList[0];
                track.youtubeIds = resolvedList;
                if (audio) audio.pause();
                ytCandidatesRef.current = resolvedList;
                ytCandidateIdxRef.current = 0;
                ytActiveRef.current = resolvedList[0];
                setYtActiveId(resolvedList[0]);
                setIsPlaying(true);
                if (res.duration) {
                  durationRef.current = res.duration;
                  setDuration(res.duration);
                }
              } else {
                if (
                  consecutiveAutoSkipRef.current < 3 &&
                  (queueRef.current.length > 1 || autoplayEnabledRef.current)
                ) {
                  window.setTimeout(() => {
                    if (playSessionIdRef.current === sessionId) playNextRef.current(true);
                  }, 250);
                } else {
                  setIsBuffering(false);
                  setIsPlaying(false);
                }
              }
            });
        }
      } else {
        setYtActiveId(null);
        ytActiveRef.current = null;
        if (ytPlayerRef.current && ytReadyRef.current) {
          try {
            ytPlayerRef.current.pauseVideo?.();
          } catch {
            // ignore
          }
        }
        const streamUrl = resolveAudioUrl(track, audioQuality);
        if (audio && streamUrl) {
          audio.src = resolveApiUrl(streamUrl);
          audio.currentTime = 0;
          audio.play().catch(() => {
            setIsBuffering(false);
          });
        } else if (
          consecutiveAutoSkipRef.current < 3 &&
          (queueRef.current.length > 1 || autoplayEnabledRef.current)
        ) {
          window.setTimeout(() => {
            if (playSessionIdRef.current === sessionId) playNextRef.current(true);
          }, 250);
        } else {
          setIsBuffering(false);
          setIsPlaying(false);
        }
      }
    },
    [audioQuality, resolveAudioUrl]
  );

  const playAlbum = useCallback(
    async (albumId: string, startTrackIndex = 0) => {
      try {
        setIsBuffering(true);
        const album = await musicService.getAlbumDetails(albumId);
        if (album && album.songs && album.songs.length > 0) {
          const startIndex = Math.max(0, Math.min(startTrackIndex, album.songs.length - 1));
          const targetSong = album.songs[startIndex];
          const albumContext: PlaybackContextInfo = {
            type: 'album',
            label: album.title,
            albumId: album.id,
          };
          playTrack(targetSong, album.songs, albumContext);
        }
      } catch (err) {
        console.warn('Failed to play album:', err);
      } finally {
        setIsBuffering(false);
      }
    },
    [playTrack]
  );

  const playNext = useCallback(
    async (fromAutoSkip = false) => {
      const curQueue = queueRef.current;
      const curIdx = queueIndexRef.current;
      if (curQueue.length === 0) return;

      if (fromAutoSkip) {
        consecutiveAutoSkipRef.current += 1;
        if (consecutiveAutoSkipRef.current > 3) {
          setIsPlaying(false);
          setIsBuffering(false);
          return;
        }
      } else {
        consecutiveAutoSkipRef.current = 0;
      }

      const nextIdx = curIdx + 1;
      if (nextIdx < curQueue.length) {
        const nextTrack = curQueue[nextIdx];
        setQueueIndex(nextIdx);
        queueIndexRef.current = nextIdx;
        playTrack(nextTrack, curQueue, playbackContextRef.current, fromAutoSkip);
        return;
      }

      // Reached end of current album or playlist queue!
      if (repeatModeRef.current === 'all') {
        const firstTrack = curQueue[0];
        setQueueIndex(0);
        queueIndexRef.current = 0;
        playTrack(firstTrack, curQueue, playbackContextRef.current, fromAutoSkip);
        return;
      }

      // Spotify-Style Autoplay: Continue seamlessly with matching genre & mood radio (or trending fallback)
      if (autoplayEnabledRef.current) {
        if (autoAdvancingRef.current) return;
        autoAdvancingRef.current = true;
        try {
          const excludeIds = new Set<string>([
            ...curQueue.map((t) => t.id),
            ...playedTrackIdsRef.current,
          ]);
          const excludeKeys = new Set<string>([
            ...curQueue.map((t) => normalizeSongKey(t.title, t.artist)).filter(Boolean),
            ...playedSongKeysRef.current,
          ]);
          let radioPool = dedupeRadioCandidates(
            autoplayRadioQueueRef.current,
            excludeIds,
            excludeKeys
          );

          if (radioPool.length === 0) {
            setIsBuffering(true);
            const seedTrack = curQueue[curIdx] || curQueue[curQueue.length - 1];
            try {
              const res = await musicService.getRadioRecommendations(
                seedTrack,
                Array.from(excludeIds)
              );
              if (res.genre) {
                setDetectedGenre(res.genre);
                detectedGenreRef.current = res.genre;
              }
              if (res.mood) {
                setDetectedMood(res.mood);
                detectedMoodRef.current = res.mood;
              }
              radioPool = dedupeRadioCandidates(res.tracks || [], excludeIds, excludeKeys);
            } catch {
              // fallback to trending below
            }

            if (radioPool.length === 0) {
              try {
                const tr = await musicService.getTrending();
                radioPool = dedupeRadioCandidates(
                  tr.trendingSongs || [],
                  excludeIds,
                  excludeKeys
                );
              } catch {
                // ignore
              }
            }
          }

          if (radioPool.length > 0) {
            const nextRadioTrack = radioPool[0];
            const remainingRadio = radioPool.slice(1);
            setAutoplayRadioQueue(remainingRadio);
            autoplayRadioQueueRef.current = remainingRadio;

            const updatedQueue = [...curQueue, nextRadioTrack];
            setQueue(updatedQueue);
            queueRef.current = updatedQueue;
            const newIdx = curQueue.length;
            setQueueIndex(newIdx);
            queueIndexRef.current = newIdx;

            const radioContext: PlaybackContextInfo = {
              type: 'radio',
              label: `${detectedGenreRef.current || 'Radio'} · ${detectedMoodRef.current || 'Autoplay'}`,
            };
            setPlaybackContext(radioContext);
            playbackContextRef.current = radioContext;

            playTrack(nextRadioTrack, updatedQueue, radioContext, fromAutoSkip);

            // Top up recommendations asynchronously if remaining radio queue runs low
            if (remainingRadio.length < 4) {
              const topUpExcludeIds = new Set<string>([
                ...updatedQueue.map((t) => t.id),
                ...playedTrackIdsRef.current,
              ]);
              musicService
                .getRadioRecommendations(nextRadioTrack, Array.from(topUpExcludeIds))
                .then((res) => {
                  const existingIds = new Set<string>([
                    ...queueRef.current.map((t) => t.id),
                    ...playedTrackIdsRef.current,
                    ...autoplayRadioQueueRef.current.map((t) => t.id),
                  ]);
                  const existingKeys = new Set<string>([
                    ...queueRef.current.map((t) => normalizeSongKey(t.title, t.artist)).filter(Boolean),
                    ...playedSongKeysRef.current,
                    ...autoplayRadioQueueRef.current
                      .map((t) => normalizeSongKey(t.title, t.artist))
                      .filter(Boolean),
                  ]);
                  const fresh = dedupeRadioCandidates(
                    res.tracks || [],
                    existingIds,
                    existingKeys
                  );
                  if (fresh.length > 0) {
                    const merged = [...autoplayRadioQueueRef.current, ...fresh];
                    autoplayRadioQueueRef.current = merged;
                    setAutoplayRadioQueue(merged);
                  }
                })
                .catch(() => {});
            }
            return;
          }
        } finally {
          autoAdvancingRef.current = false;
        }
      }

      wantPlayingRef.current = false;
      explicitPauseRef.current = true;
      setIsPlaying(false);
      setIsBuffering(false);
    },
    [playTrack]
  );

  useEffect(() => {
    playNextRef.current = (fromAutoSkip = false) => {
      void playNext(fromAutoSkip);
    };
  }, [playNext]);

  const pausePlayback = useCallback(() => {
    if (!currentTrack) return;
    explicitPauseRef.current = true;
    wantPlayingRef.current = false;

    if (ytActiveId && ytPlayerRef.current && ytReadyRef.current) {
      ytPlayerRef.current.pauseVideo?.();
      setIsPlaying(false);
      setIsBuffering(false);
      return;
    }

    const audio = audioRef.current;
    if (audio) {
      audio.pause();
    }
    setIsPlaying(false);
    setIsBuffering(false);
  }, [currentTrack, ytActiveId]);

  const resumePlayback = useCallback(() => {
    if (!currentTrack) return;
    explicitPauseRef.current = false;
    wantPlayingRef.current = true;
    bgResumeAttemptsRef.current = 0;

    if (ytActiveId && ytPlayerRef.current && ytReadyRef.current) {
      ytPlayerRef.current.playVideo?.();
      setIsPlaying(true);
      return;
    }

    const audio = audioRef.current;
    if (audio && audio.src) {
      audio.play().catch(() => {});
    }
  }, [currentTrack, ytActiveId]);

  const togglePlayPause = useCallback(() => {
    if (!currentTrack) return;
    if (isPlaying) {
      pausePlayback();
    } else {
      resumePlayback();
    }
  }, [isPlaying, currentTrack, pausePlayback, resumePlayback]);

  useEffect(() => {
    pausePlaybackRef.current = pausePlayback;
    resumePlaybackRef.current = resumePlayback;
    togglePlayPauseRef.current = togglePlayPause;
  }, [pausePlayback, resumePlayback, togglePlayPause]);

  const seekTo = useCallback(
    (seconds: number) => {
      const dur = durationRef.current || seconds;
      const clamped = Math.max(0, Math.min(seconds, dur));
      currentTimeRef.current = clamped;
      setCurrentTime(clamped);

      if (ytActiveId && ytPlayerRef.current && ytReadyRef.current) {
        ytPlayerRef.current.seekTo?.(clamped, true);
        return;
      }

      const audio = audioRef.current;
      if (audio) {
        audio.currentTime = clamped;
      }
    },
    [ytActiveId]
  );

  useEffect(() => {
    seekToRef.current = seekTo;
  }, [seekTo]);

  const skipBy = useCallback(
    (deltaSeconds: number) => {
      seekTo(currentTimeRef.current + deltaSeconds);
    },
    [seekTo]
  );

  const setVolume = useCallback((val: number) => {
    const clamped = Math.max(0, Math.min(1, val));
    setVolumeState(clamped);
    if (clamped > 0) setIsMuted(false);

    if (ytPlayerRef.current && ytReadyRef.current) {
      ytPlayerRef.current.unMute?.();
      ytPlayerRef.current.setVolume?.(Math.round(clamped * 100));
    }

    const audio = audioRef.current;
    if (audio) {
      audio.volume = clamped;
    }
  }, []);

  const toggleMute = useCallback(() => {
    const audio = audioRef.current;
    if (isMuted) {
      if (audio) audio.volume = volume;
      if (ytPlayerRef.current && ytReadyRef.current) {
        ytPlayerRef.current.unMute?.();
        ytPlayerRef.current.setVolume?.(Math.round(volume * 100));
      }
      setIsMuted(false);
    } else {
      if (audio) audio.volume = 0;
      if (ytPlayerRef.current && ytReadyRef.current) {
        ytPlayerRef.current.mute?.();
      }
      setIsMuted(true);
    }
  }, [isMuted, volume]);

  const playPrevious = useCallback(() => {
    if (currentTimeRef.current > 3) {
      seekTo(0);
      return;
    }

    if (queue.length === 0) return;

    let prevIdx = queueIndex - 1;
    if (prevIdx < 0) {
      prevIdx = queue.length - 1;
    }

    const prevTrack = queue[prevIdx];
    if (prevTrack) {
      setQueueIndex(prevIdx);
      playTrack(prevTrack);
    }
  }, [seekTo, queue, queueIndex, playTrack]);

  useEffect(() => {
    playPreviousRef.current = playPrevious;
  }, [playPrevious]);

  const toggleShuffle = useCallback(() => {
    setIsShuffled((prev) => {
      const next = !prev;
      if (next) {
        if (!currentTrack) return next;
        const rest = queue.filter((t) => t.id !== currentTrack.id);
        for (let i = rest.length - 1; i > 0; i--) {
          const j = Math.floor(Math.random() * (i + 1));
          [rest[i], rest[j]] = [rest[j], rest[i]];
        }
        setQueue([currentTrack, ...rest]);
        setQueueIndex(0);
      } else if (originalQueueRef.current.length > 0) {
        setQueue(originalQueueRef.current);
        if (currentTrack) {
          const idx = originalQueueRef.current.findIndex((t) => t.id === currentTrack.id);
          setQueueIndex(idx >= 0 ? idx : 0);
        }
      }
      return next;
    });
  }, [currentTrack, queue]);

  const toggleRepeat = useCallback(() => {
    setRepeatMode((prev) => {
      if (prev === 'off') return 'all';
      if (prev === 'all') return 'one';
      return 'off';
    });
  }, []);

  const toggleLike = useCallback((track: MusicTrack) => {
    musicService.toggleLikeTrack(track);
    setLikedTrackIds(musicService.getLikedTrackIds());
  }, []);

  const toggleFollow = useCallback((artistId: string) => {
    musicService.toggleFollowArtist(artistId);
    setFollowedArtistIds(musicService.getFollowedArtistIds());
  }, []);

  const addToQueue = useCallback((track: MusicTrack) => {
    setQueue((prev) => [...prev, track]);
    originalQueueRef.current.push(track);
  }, []);

  const removeFromQueue = useCallback(
    (index: number) => {
      setQueue((prev) => prev.filter((_, i) => i !== index));
      if (index < queueIndex) {
        setQueueIndex((prev) => Math.max(0, prev - 1));
      }
    },
    [queueIndex]
  );

  const reorderQueue = useCallback((fromIndex: number, toIndex: number) => {
    setQueue((prev) => {
      const copy = [...prev];
      const [moved] = copy.splice(fromIndex, 1);
      copy.splice(toIndex, 0, moved);
      return copy;
    });
  }, []);

  const clearQueue = useCallback(() => {
    if (currentTrack) {
      setQueue([currentTrack]);
      setQueueIndex(0);
    } else {
      setQueue([]);
      setQueueIndex(0);
    }
  }, [currentTrack]);

  const setQuality = useCallback(
    (quality: MusicQuality) => {
      setAudioQualityState(quality);
      musicService.setPreferredQuality(quality);

      if (currentTrack && !ytActiveId && audioRef.current) {
        const audio = audioRef.current;
        const curTime = audio.currentTime;
        const wasPlaying = !audio.paused;
        const newUrl = resolveAudioUrl(currentTrack, quality);

        if (newUrl && newUrl !== audio.src) {
          audio.src = resolveApiUrl(newUrl);
          audio.currentTime = curTime;
          if (wasPlaying) {
            audio.play().catch(() => {});
          }
        }
      }
    },
    [currentTrack, ytActiveId, resolveAudioUrl]
  );

  const playShuffled = useCallback(
    (tracks: MusicTrack[], context?: PlaybackContextInfo) => {
      if (!tracks || tracks.length === 0) return;
      const copy = [...tracks];
      for (let i = copy.length - 1; i > 0; i--) {
        const j = Math.floor(Math.random() * (i + 1));
        [copy[i], copy[j]] = [copy[j], copy[i]];
      }
      setIsShuffled(true);
      playTrack(copy[0], copy, context);
    },
    [playTrack]
  );

  const addRecentSearch = useCallback((query: string) => {
    setRecentSearches(musicService.addRecentSearch(query));
  }, []);

  const clearRecentSearches = useCallback(() => {
    setRecentSearches(musicService.clearRecentSearches());
  }, []);

  const setSleepTimerMinutes = useCallback((minutes: number) => {
    sleepAfterCurrentSongRef.current = false;
    setSleepAfterCurrentSongState(false);
    setSleepTimerRemainingMs(Math.max(1, minutes) * 60 * 1000);
  }, []);

  const setSleepAfterCurrentSong = useCallback((enabled: boolean) => {
    setSleepTimerRemainingMs(null);
    sleepAfterCurrentSongRef.current = enabled;
    setSleepAfterCurrentSongState(enabled);
  }, []);

  const cancelSleepTimer = useCallback(() => {
    setSleepTimerRemainingMs(null);
    sleepAfterCurrentSongRef.current = false;
    setSleepAfterCurrentSongState(false);
  }, []);

  useEffect(() => {
    if (sleepTimerRemainingMs === null) return;
    const timer = window.setInterval(() => {
      setSleepTimerRemainingMs((prev) => {
        if (prev === null) return null;
        const next = prev - 1000;
        if (next <= 0) {
          pausePlaybackRef.current();
          return null;
        }
        return next;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [sleepTimerRemainingMs !== null]);

  const openPlayer = useCallback((tab: 'player' | 'lyrics' | 'queue' | 'quality' = 'player') => {
    setPlayerInitialTab(tab);
    setIsPlayerOpen(true);
    setIsQueueOpen(false);
    setIsLyricsOpen(false);
    setIsQualityModalOpen(false);
  }, []);
  const closePlayer = useCallback(() => setIsPlayerOpen(false), []);
  const openQueue = useCallback(() => {
    setPlayerInitialTab('queue');
    setIsPlayerOpen(true);
    setIsQueueOpen(false);
  }, []);
  const closeQueue = useCallback(() => setIsQueueOpen(false), []);
  const openLyrics = useCallback(() => {
    setPlayerInitialTab('lyrics');
    setIsPlayerOpen(true);
    setIsLyricsOpen(false);
  }, []);
  const closeLyrics = useCallback(() => setIsLyricsOpen(false), []);
  const openQualityModal = useCallback(() => {
    setPlayerInitialTab('quality');
    setIsPlayerOpen(true);
    setIsQualityModalOpen(false);
  }, []);
  const closeQualityModal = useCallback(() => setIsQualityModalOpen(false), []);

  const openPlaylistView = useCallback((playlist: MusicPlaylist) => {
    setSelectedPlaylist(playlist);
    setActiveMusicView('playlist');
  }, []);

  const openArtistView = useCallback((artistId: string, artistName?: string) => {
    setSelectedArtistId(artistId);
    setSelectedArtistName(artistName || null);
    setActiveMusicView('artist');
  }, []);

  const openGenreView = useCallback((query: string) => {
    setActiveGenreQuery(query);
    setActiveMusicView('search');
  }, []);

  const showOutputNotice = useCallback((msg: string) => {
    setAudioOutputNotice(msg);
    if (noticeTimerRef.current) window.clearTimeout(noticeTimerRef.current);
    noticeTimerRef.current = window.setTimeout(() => {
      setAudioOutputNotice(null);
    }, 3400);
  }, []);

  const applyAudioScanResult = useCallback(
    (scan: Awaited<ReturnType<typeof scanAudioOutputs>>) => {
      setAudioOutputs(scan.devices);
      setActiveAudioOutput(scan.activeDevice);
      setExternalAudioConnected(scan.hasExternalAudio);
      setCanSwitchSink(scan.canSwitchSink);
      setCanWebBluetooth(scan.canWebBluetooth);
      setLabelsHidden(scan.labelsHidden);

      const newExtLabel = scan.externalDevice ? scan.externalDevice.label : null;
      if (initialAudioScanDoneRef.current) {
        if (newExtLabel && newExtLabel !== prevExternalLabelRef.current) {
          showOutputNotice(`Connected: ${newExtLabel}`);
        } else if (!newExtLabel && prevExternalLabelRef.current) {
          showOutputNotice(`Disconnected: ${prevExternalLabelRef.current}`);
        }
      }
      prevExternalLabelRef.current = newExtLabel;
      initialAudioScanDoneRef.current = true;
    },
    [showOutputNotice]
  );

  const refreshAudioOutputs = useCallback(
    async (requestPermission = false) => {
      setScanningAudioOutputs(true);
      try {
        if (requestPermission) {
          const { selectedDeviceId, scan } = await detectAudioOutputsWithUserPrompt();
          if (selectedDeviceId) {
            setSelectedSinkId(selectedDeviceId);
            const audio = audioRef.current as any;
            if (audio && typeof audio.setSinkId === 'function') {
              await audio.setSinkId(selectedDeviceId).catch(() => {});
            }
          }
          applyAudioScanResult(scan);
        } else {
          const scan = await scanAudioOutputs({ selectedSinkId });
          applyAudioScanResult(scan);
        }
      } finally {
        setScanningAudioOutputs(false);
      }
    },
    [selectedSinkId, applyAudioScanResult]
  );

  const selectAudioOutputDevice = useCallback(
    async (deviceId: string): Promise<boolean> => {
      const target = audioOutputs.find((d) => d.deviceId === deviceId);
      setSelectedSinkId(deviceId);
      if (target) {
        setActiveAudioOutput(target);
      }

      const audio = audioRef.current as any;
      if (audio && typeof audio.setSinkId === 'function' && !deviceId.startsWith('bt-')) {
        try {
          await audio.setSinkId(deviceId);
          showOutputNotice(`Audio routed to ${target?.label || 'Selected Output'}`);
          return true;
        } catch {
          // Fall back if sink routing denied
        }
      }

      if (target) {
        showOutputNotice(`Selected ${target.label}`);
      }
      return false;
    },
    [audioOutputs, showOutputNotice]
  );

  const pairBluetoothAudio = useCallback(async (): Promise<string | null> => {
    setScanningAudioOutputs(true);
    try {
      const res = await requestBluetoothAudioDevice();
      if (res.connectedName) {
        await refreshAudioOutputs(false);
        showOutputNotice(`Connected: ${res.connectedName}`);
        return res.connectedName;
      }
      if (res.error) {
        showOutputNotice(res.error);
      }
      return null;
    } finally {
      setScanningAudioOutputs(false);
    }
  }, [refreshAudioOutputs, showOutputNotice]);

  useEffect(() => {
    void refreshAudioOutputs(false);
    const unsub = subscribeAudioDeviceChanges(() => {
      void refreshAudioOutputs(false);
    });
    return () => {
      unsub();
      if (noticeTimerRef.current) window.clearTimeout(noticeTimerRef.current);
    };
  }, [refreshAudioOutputs]);

  const value = useMemo<MusicContextValue>(
    () => ({
      currentTrack,
      isPlaying,
      isBuffering,
      volume,
      isMuted,
      queue,
      queueIndex,
      isShuffled,
      repeatMode,
      audioQuality,
      likedTrackIds,
      followedArtistIds,

      playbackContext,
      autoplayEnabled,
      toggleAutoplay,
      autoplayRadioQueue,
      detectedGenre,
      detectedMood,

      isPlayerOpen,
      playerInitialTab,
      isQueueOpen,
      isLyricsOpen,
      isQualityModalOpen,
      activeMusicView,
      selectedPlaylist,
      selectedArtistId,
      selectedArtistName,
      activeGenreQuery,
      recentSearches,

      sleepTimerRemainingMs,
      sleepAfterCurrentSong,
      setSleepTimerMinutes,
      setSleepAfterCurrentSong,
      cancelSleepTimer,

      playTrack,
      playShuffled,
      playAlbum,
      togglePlayPause,
      seekTo,
      skipBy,
      setVolume,
      toggleMute,
      playNext,
      playPrevious,
      toggleShuffle,
      toggleRepeat,
      toggleLike,
      toggleFollow,
      addToQueue,
      removeFromQueue,
      reorderQueue,
      clearQueue,
      setQuality,
      addRecentSearch,
      clearRecentSearches,

      openPlayer,
      closePlayer,
      openQueue,
      closeQueue,
      openLyrics,
      closeLyrics,
      openQualityModal,
      closeQualityModal,

      setActiveMusicView,
      openPlaylistView,
      openArtistView,
      openGenreView,

      audioOutputs,
      activeAudioOutput,
      externalAudioConnected,
      canSwitchSink,
      canWebBluetooth,
      labelsHidden,
      scanningAudioOutputs,
      audioOutputNotice,
      refreshAudioOutputs,
      selectAudioOutputDevice,
      pairBluetoothAudio,
    }),
    [
      currentTrack,
      isPlaying,
      isBuffering,
      volume,
      isMuted,
      queue,
      queueIndex,
      isShuffled,
      repeatMode,
      audioQuality,
      likedTrackIds,
      followedArtistIds,
      playbackContext,
      autoplayEnabled,
      toggleAutoplay,
      autoplayRadioQueue,
      detectedGenre,
      detectedMood,
      isPlayerOpen,
      playerInitialTab,
      isQueueOpen,
      isLyricsOpen,
      isQualityModalOpen,
      activeMusicView,
      selectedPlaylist,
      selectedArtistId,
      selectedArtistName,
      activeGenreQuery,
      recentSearches,
      sleepTimerRemainingMs,
      sleepAfterCurrentSong,
      setSleepTimerMinutes,
      setSleepAfterCurrentSong,
      cancelSleepTimer,
      playTrack,
      playShuffled,
      playAlbum,
      togglePlayPause,
      seekTo,
      skipBy,
      setVolume,
      toggleMute,
      playNext,
      playPrevious,
      toggleShuffle,
      toggleRepeat,
      toggleLike,
      toggleFollow,
      addToQueue,
      removeFromQueue,
      reorderQueue,
      clearQueue,
      setQuality,
      addRecentSearch,
      clearRecentSearches,
      openPlayer,
      closePlayer,
      openQueue,
      closeQueue,
      openLyrics,
      closeLyrics,
      openQualityModal,
      closeQualityModal,
      openPlaylistView,
      openArtistView,
      openGenreView,
      audioOutputs,
      activeAudioOutput,
      externalAudioConnected,
      canSwitchSink,
      canWebBluetooth,
      labelsHidden,
      scanningAudioOutputs,
      audioOutputNotice,
      refreshAudioOutputs,
      selectAudioOutputDevice,
      pairBluetoothAudio,
    ]
  );

  const progressValue = useMemo<MusicProgressValue>(
    () => ({ currentTime, duration }),
    [currentTime, duration]
  );

  return (
    <MusicContext.Provider value={value}>
      <MusicProgressContext.Provider value={progressValue}>
        {children}
        {/* Persistent DOM-mounted audio element for uninterrupted mobile/background playback */}
        <audio
          ref={audioRef}
          playsInline
          preload="auto"
          aria-hidden="true"
          className="hidden"
        />
        {/* Hidden YouTube IFrame API mount container */}
        <div
          aria-hidden="true"
          className="fixed -bottom-96 -right-96 w-3 h-3 opacity-0 pointer-events-none overflow-hidden"
        >
          <div ref={ytContainerRef} />
        </div>
      </MusicProgressContext.Provider>
    </MusicContext.Provider>
  );
};

export const useMusic = () => {
  const context = useContext(MusicContext);
  if (!context) {
    throw new Error('useMusic must be used within a MusicProvider');
  }
  return context;
};

export const useMusicProgress = () => useContext(MusicProgressContext);
