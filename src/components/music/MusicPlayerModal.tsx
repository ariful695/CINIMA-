import React, { useState, useEffect, useRef } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  ChevronDown,
  Headphones,
  PlaySquare,
  Cast,
  Share2,
  Heart,
  Play,
  Pause,
  SkipBack,
  SkipForward,
  ListMusic,
  Moon,
  Shuffle,
  MessageSquareText,
  Repeat,
  Repeat1,
  MoreVertical,
  Loader2,
  Maximize2,
  Minimize2,
  ArrowUp,
  ArrowDown,
  X,
  Trash2,
  Radio,
  Disc3,
  UserRound,
  Download,
  Check,
  Bluetooth,
  Speaker,
  RefreshCw,
  Copy,
  Minus,
  Plus,
  ShieldCheck,
  Zap,
} from 'lucide-react';
import { useMusic, useMusicProgress } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { LyricsData, MusicQuality, AudioOutputCategory } from '../../types/music';
import { useMetrolistPalette, MetrolistPalette } from '../../utils/metrolistPalette';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';
import { MusicVisualizer } from './MusicVisualizer';
import { MetrolistLyricsView } from './MetrolistLyricsView';

function formatTime(sec: number): string {
  if (!sec || isNaN(sec) || sec < 0) return '0:00';
  const total = Math.floor(sec);
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${m}:${s < 10 ? '0' : ''}${s}`;
}

function formatSleepRemaining(ms: number): string {
  const totalSec = Math.max(0, Math.ceil(ms / 1000));
  const m = Math.floor(totalSec / 60);
  const s = totalSec % 60;
  return `${m}:${s < 10 ? '0' : ''}${s}`;
}

function OutputIcon({
  category,
  className = 'h-4.5 w-4.5',
}: {
  category: AudioOutputCategory;
  className?: string;
}) {
  if (category === 'bluetooth') return <Bluetooth className={className} />;
  if (category === 'wired') return <Headphones className={className} />;
  return <Speaker className={className} />;
}

const MetrolistPillScrubber: React.FC<{
  seekTo: (sec: number) => void;
  palette: MetrolistPalette;
}> = React.memo(({ seekTo, palette }) => {
  const { currentTime, duration } = useMusicProgress();
  const [dragTime, setDragTime] = useState<number | null>(null);
  const isDragging = dragTime !== null;
  const effectiveTime = isDragging ? dragTime : currentTime;
  const pct =
    duration > 0 ? Math.max(0, Math.min(100, (effectiveTime / duration) * 100)) : 0;

  return (
    <div className="w-full space-y-1.5 select-none">
      <div className="relative h-11 flex items-center">
        {/* Inactive rounded bar */}
        <div
          className="w-full h-2.5 rounded-full relative overflow-hidden"
          style={{ backgroundColor: palette.inactiveTrack }}
        >
          {/* Active filled progress bar */}
          <div
            className={`h-full rounded-l-full ${
              isDragging ? 'transition-none' : 'transition-[width] duration-150 ease-linear'
            }`}
            style={{ width: `${pct}%`, backgroundColor: palette.accentContainer }}
          />
          {/* Small end dot indicator on inactive right edge */}
          <span
            aria-hidden="true"
            className="absolute right-1.5 top-1/2 -translate-y-1/2 h-1.5 w-1.5 rounded-full opacity-80 pointer-events-none"
            style={{ backgroundColor: palette.accentContainer }}
          />
        </div>

        {/* Tall vertical Metrolist capsule thumb */}
        <div
          className={`pointer-events-none absolute top-1/2 -translate-y-1/2 -translate-x-1/2 w-[7px] rounded-full shadow-md ${
            isDragging
              ? 'h-9 transition-none'
              : 'h-8 transition-[left] duration-150 ease-linear'
          }`}
          style={{
            left: `calc(${pct}% * 0.98 + 1%)`,
            backgroundColor: palette.accentContainer,
          }}
        />

        <input
          type="range"
          min={0}
          max={duration || 100}
          step={0.25}
          value={effectiveTime}
          onPointerDown={() => setDragTime(currentTime)}
          onTouchStart={() => setDragTime(currentTime)}
          onChange={(e) => {
            const val = Number(e.target.value);
            setDragTime(val);
            seekTo(val);
          }}
          onPointerUp={() => setDragTime(null)}
          onPointerCancel={() => setDragTime(null)}
          onTouchEnd={() => setDragTime(null)}
          onBlur={() => setDragTime(null)}
          aria-label="Seek playback position"
          className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
        />
      </div>

      <div className="flex items-center justify-between text-xs font-mono-tabular text-white/75">
        <span>{formatTime(effectiveTime)}</span>
        <span>{formatTime(duration)}</span>
      </div>
    </div>
  );
});

export const MusicPlayerModal: React.FC = () => {
  const {
    isPlayerOpen,
    playerInitialTab,
    closePlayer,
    currentTrack,
    isPlaying,
    isBuffering,
    queue,
    queueIndex,
    isShuffled,
    repeatMode,
    likedTrackIds,
    audioQuality,
    setQuality,
    audioOutputs,
    activeAudioOutput,
    externalAudioConnected,
    canWebBluetooth,
    labelsHidden,
    scanningAudioOutputs,
    audioOutputNotice,
    refreshAudioOutputs,
    selectAudioOutputDevice,
    pairBluetoothAudio,
    togglePlayPause,
    seekTo,
    playNext,
    playPrevious,
    toggleShuffle,
    toggleRepeat,
    toggleLike,
    openArtistView,
    playTrack,
    removeFromQueue,
    reorderQueue,
    clearQueue,
    autoplayEnabled,
    toggleAutoplay,
    autoplayRadioQueue,
    detectedGenre,
    detectedMood,
    playAlbum,
    sleepTimerRemainingMs,
    sleepAfterCurrentSong,
    setSleepTimerMinutes,
    setSleepAfterCurrentSong,
    cancelSleepTimer,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);

  const [activeTab, setActiveTab] = useState<'player' | 'lyrics' | 'queue' | 'quality'>('player');
  const [mediaMode, setMediaMode] = useState<'audio' | 'video'>('audio');
  const [showVisualizer, setShowVisualizer] = useState(false);
  const [lyricsExpanded, setLyricsExpanded] = useState(false);
  const [lyricsData, setLyricsData] = useState<LyricsData | null>(null);
  const [lyricsLoading, setLyricsLoading] = useState(false);
  const [lyricsOffsetSec, setLyricsOffsetSec] = useState(0);
  const [showLyricsSyncControls, setShowLyricsSyncControls] = useState(false);

  const [showSleepSheet, setShowSleepSheet] = useState(false);
  const [showMoreSheet, setShowMoreSheet] = useState(false);
  const [isDownloaded, setIsDownloaded] = useState(false);
  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const [trackDir, setTrackDir] = useState<1 | -1>(1);

  useEffect(() => {
    if (isPlayerOpen) {
      setActiveTab(playerInitialTab || 'player');
      setShowMoreSheet(false);
      setShowSleepSheet(false);
    }
  }, [isPlayerOpen, playerInitialTab]);

  useEffect(() => {
    setIsDownloaded(false);
    setLyricsOffsetSec(0);
    setShowLyricsSyncControls(false);
    setLyricsData(null);
  }, [currentTrack?.id]);

  // Fetch lyrics on demand when entering lyrics tab
  useEffect(() => {
    if (!isPlayerOpen || activeTab !== 'lyrics' || !currentTrack) return;
    if (lyricsData) return;

    let cancelled = false;
    setLyricsLoading(true);
    musicService
      .getLyrics(currentTrack.title, currentTrack.artist, currentTrack.id, currentTrack.duration)
      .then((res) => {
        if (!cancelled) {
          setLyricsData(res);
          setLyricsLoading(false);
        }
      })
      .catch(() => {
        if (!cancelled) {
          setLyricsData({
            synced: false,
            lines: [],
            plainLyrics: `Lyrics could not be loaded for "${currentTrack.title}".`,
          });
          setLyricsLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [isPlayerOpen, activeTab, currentTrack?.id, lyricsData]);

  const showNotice = (msg: string) => {
    setToastMsg(msg);
    window.setTimeout(() => setToastMsg(null), 2200);
  };

  const handleShare = () => {
    if (!currentTrack) return;
    setShowMoreSheet(false);
    if (navigator.share) {
      navigator
        .share({
          title: currentTrack.title,
          text: `${currentTrack.title} — ${currentTrack.artist}`,
          url: window.location.href,
        })
        .catch(() => {});
    } else {
      navigator.clipboard?.writeText(`${currentTrack.title} — ${currentTrack.artist}`);
      showNotice('Track info copied');
    }
  };

  const handleDownload = () => {
    if (!currentTrack) return;
    musicService.addDownloadedTrack(currentTrack);
    setIsDownloaded(true);
    setShowMoreSheet(false);
    showNotice('Saved to Offline Library');
  };

  const handleGoToArtist = () => {
    if (!currentTrack) return;
    setShowMoreSheet(false);
    closePlayer();
    openArtistView(currentTrack.artistId || `name:${currentTrack.artist}`, currentTrack.artist);
  };

  const handleCopyLyrics = () => {
    const text =
      lyricsData?.lines && lyricsData.lines.length > 0
        ? lyricsData.lines.map((l) => l.text).join('\n')
        : lyricsData?.plainLyrics || '';
    if (text) {
      navigator.clipboard?.writeText(text);
      showNotice('Lyrics copied');
    }
  };

  const sleepActive = Boolean(sleepAfterCurrentSong || (sleepTimerRemainingMs && sleepTimerRemainingMs > 0));
  const upcomingTracks = queue.slice(queueIndex + 1);

  const qualities: Array<{
    id: MusicQuality;
    title: string;
    bitrate: string;
    description: string;
    icon: React.ComponentType<{ className?: string }>;
  }> = [
    {
      id: '320',
      title: 'Studio Master (MAX)',
      bitrate: '320 kbps AAC/MP4',
      description: 'Highest fidelity audio playback.',
      icon: Disc3,
    },
    {
      id: '160',
      title: 'High Quality',
      bitrate: '160 kbps AAC',
      description: 'Crisp sound with balanced bandwidth.',
      icon: ShieldCheck,
    },
    {
      id: '96',
      title: 'Data Saver',
      bitrate: '96 kbps AAC',
      description: 'Fast streaming on cellular data.',
      icon: Zap,
    },
  ];

  return (
    <AnimatePresence>
      {isPlayerOpen && currentTrack && (
        <React.Fragment key="metrolist-full-player-shell">
          <motion.div
            key="metrolist-full-player-backdrop"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
            className="fixed inset-0 z-40 bg-black/60 pointer-events-none"
          />
          <motion.div
            key="metrolist-full-player"
            initial={{ y: '92%', scale: 0.9, opacity: 0.5, borderRadius: '36px' }}
            animate={{ y: 0, scale: 1, opacity: 1, borderRadius: '0px' }}
            exit={{ y: '94%', scale: 0.9, opacity: 0.42, borderRadius: '36px' }}
            transition={{ type: 'spring', stiffness: 290, damping: 32, mass: 0.9 }}
            style={{
              transformOrigin: '50% 100%',
              background: `linear-gradient(180deg, ${palette.gradientTop} 0%, ${palette.gradientMid} 52%, ${palette.gradientBottom} 100%)`,
            }}
            className="fixed inset-0 z-50 flex flex-col text-white overflow-hidden select-none will-change-transform [tap-highlight-color:transparent] transition-colors duration-500"
          >
          {/* Top Bar (Exact Metrolist Top Chrome: Collapse | Audio/Video Segmented Pill | Cast/Output) */}
          <header className="relative z-20 px-4 sm:px-5 pt-[max(1rem,env(safe-area-inset-top))] pb-2 flex items-center justify-between gap-3 max-w-lg w-full mx-auto shrink-0">
            <motion.button
              whileTap={{ scale: 0.9 }}
              type="button"
              onClick={() => {
                if (activeTab !== 'player') {
                  setActiveTab('player');
                  setLyricsExpanded(false);
                } else {
                  closePlayer();
                }
              }}
              aria-label={activeTab === 'player' ? 'Collapse player' : 'Back to player'}
              style={{ backgroundColor: `${palette.tonalContainer}B8` }}
              className="h-11 w-11 rounded-full border border-white/22 shadow-[inset_0_1px_0_rgba(255,255,255,0.44),0_8px_20px_rgba(0,0,0,0.34)] backdrop-blur-xl flex items-center justify-center text-white transition-[transform,filter] hover:brightness-110 outline-none shrink-0"
            >
              <ChevronDown className="h-5 w-5" />
            </motion.button>

            {/* Center Audio / Video 2-Segment Toggle Pill */}
            <div
              style={{ backgroundColor: `${palette.pillSwitchTrack}B8` }}
              className="relative flex items-center p-1 rounded-[18px] border border-white/18 backdrop-blur-xl shadow-[inset_0_1px_0_rgba(255,255,255,0.30),0_10px_26px_rgba(0,0,0,0.38)]"
            >
              <button
                type="button"
                onClick={() => {
                  setMediaMode('audio');
                  if (activeTab !== 'player') setActiveTab('player');
                }}
                aria-label="Audio mode"
                style={
                  mediaMode === 'audio'
                    ? { color: palette.onAccentContent }
                    : undefined
                }
                className={`relative h-9 w-16 rounded-[14px] flex items-center justify-center transition-colors outline-none ${
                  mediaMode === 'audio' ? '' : 'text-white/75 hover:text-white'
                }`}
              >
                {mediaMode === 'audio' && (
                  <motion.span
                    layoutId="music-mode-liquid-lens"
                    transition={{ type: 'spring', stiffness: 420, damping: 30, mass: 0.72 }}
                    style={{ backgroundColor: palette.accentContainer }}
                    className="absolute inset-0 rounded-[14px] border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.68),0_6px_16px_rgba(0,0,0,0.32)]"
                  />
                )}
                <Headphones className="relative z-10 h-[18px] w-[18px]" />
              </button>

              <button
                type="button"
                onClick={() => {
                  setMediaMode('video');
                  if (activeTab !== 'player') setActiveTab('player');
                }}
                aria-label="Visualizer & Video mode"
                style={
                  mediaMode === 'video'
                    ? { color: palette.onAccentContent }
                    : undefined
                }
                className={`relative h-9 w-16 rounded-[14px] flex items-center justify-center transition-colors outline-none ${
                  mediaMode === 'video' ? '' : 'text-white/75 hover:text-white'
                }`}
              >
                {mediaMode === 'video' && (
                  <motion.span
                    layoutId="music-mode-liquid-lens"
                    transition={{ type: 'spring', stiffness: 420, damping: 30, mass: 0.72 }}
                    style={{ backgroundColor: palette.accentContainer }}
                    className="absolute inset-0 rounded-[14px] border border-white/45 shadow-[inset_0_1px_0_rgba(255,255,255,0.68),0_6px_16px_rgba(0,0,0,0.32)]"
                  />
                )}
                <PlaySquare className="relative z-10 h-[18px] w-[18px]" />
              </button>
            </div>

            <motion.button
              whileTap={{ scale: 0.9 }}
              type="button"
              onClick={() =>
                setActiveTab((prev) => (prev === 'quality' ? 'player' : 'quality'))
              }
              aria-label="Audio output and quality"
              style={{
                backgroundColor:
                  activeTab === 'quality' || externalAudioConnected
                    ? palette.accentContainer
                    : `${palette.tonalContainer}B8`,
                color:
                  activeTab === 'quality' || externalAudioConnected
                    ? palette.onAccentContent
                    : '#FFFFFF',
              }}
              className="relative h-11 w-11 rounded-full border border-white/24 shadow-[inset_0_1px_0_rgba(255,255,255,0.46),0_8px_20px_rgba(0,0,0,0.34)] backdrop-blur-xl flex items-center justify-center transition-[transform,filter] hover:brightness-110 outline-none shrink-0"
            >
              {externalAudioConnected ? (
                <OutputIcon category={activeAudioOutput.category} className="h-[18px] w-[18px]" />
              ) : (
                <Cast className="h-[18px] w-[18px]" />
              )}
            </motion.button>
          </header>

          {/* Main Switchable Body */}
          {activeTab === 'queue' ? (
            /* ================= METROLIST INLINE QUEUE VIEW ================= */
            <div className="flex-1 flex flex-col min-h-0 max-w-lg w-full mx-auto px-4 sm:px-5 pb-5 pt-2 gap-4">
              <div className="flex items-center justify-between gap-2 shrink-0">
                <div>
                  <h2 className="font-metrolist-serif text-xl font-bold text-white">Queue</h2>
                  <p className="text-xs text-white/60 tabular-nums">
                    {queue.length > 0 ? `${queueIndex + 1} of ${queue.length} tracks` : 'Empty'}
                  </p>
                </div>

                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={toggleAutoplay}
                    style={
                      autoplayEnabled
                        ? {
                            backgroundColor: palette.accentContainer,
                            color: palette.onAccentContent,
                          }
                        : { backgroundColor: palette.tonalContainer, color: '#FFFFFF' }
                    }
                    className="h-9 px-3.5 rounded-full text-xs font-semibold flex items-center gap-1.5 transition-colors outline-none"
                  >
                    <Radio className="h-3.5 w-3.5" />
                    <span>Automix {autoplayEnabled ? 'On' : 'Off'}</span>
                  </button>

                  {queue.length > 1 && (
                    <button
                      type="button"
                      onClick={clearQueue}
                      aria-label="Clear upcoming queue"
                      className="h-9 w-9 rounded-full bg-white/10 hover:bg-rose-500/20 text-white/80 hover:text-rose-300 flex items-center justify-center transition-colors outline-none"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  )}
                </div>
              </div>

              <div className="flex-1 overflow-y-auto no-scrollbar space-y-5 pr-0.5">
                {/* Now Playing */}
                <div
                  style={{ backgroundColor: palette.tonalContainer }}
                  className="p-3 rounded-2xl flex items-center justify-between gap-3 border border-white/10"
                >
                  <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                    <div className="relative shrink-0">
                      <MusicArtwork
                        src={currentTrack.coverUrl}
                        alt={currentTrack.title}
                        variant="rounded"
                        className="h-12 w-12"
                      />
                      {isPlaying && (
                        <div className="absolute inset-0 bg-black/45 rounded-2xl flex items-center justify-center">
                          <EqualizerBars active color={palette.accentContainer} />
                        </div>
                      )}
                    </div>
                    <div className="min-w-0 flex-1 overflow-hidden">
                      <p className="text-[11px] font-semibold uppercase tracking-wider text-white/60">
                        Now Playing
                      </p>
                      <h3 className="font-metrolist-serif text-sm font-bold text-white truncate">
                        {currentTrack.title}
                      </h3>
                      <p className="text-xs text-white/70 truncate">{currentTrack.artist}</p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={togglePlayPause}
                    style={{
                      backgroundColor: palette.accentContainer,
                      color: palette.onAccentContent,
                    }}
                    className="h-10 w-10 rounded-full flex items-center justify-center shrink-0 outline-none"
                  >
                    {isPlaying ? (
                      <Pause className="h-4 w-4 fill-current" />
                    ) : (
                      <Play className="h-4 w-4 fill-current translate-x-[1px]" />
                    )}
                  </button>
                </div>

                {/* Up Next */}
                <div className="space-y-2">
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-white/55 tabular-nums">
                    Up Next ({upcomingTracks.length})
                  </h3>

                  {upcomingTracks.length > 0 ? (
                    upcomingTracks.map((track, i) => {
                      const actualIdx = queueIndex + 1 + i;
                      return (
                        <div
                          key={`${track.id}-${actualIdx}`}
                          className="p-2.5 rounded-2xl bg-white/[0.04] hover:bg-white/[0.08] flex items-center justify-between gap-2.5 transition-colors"
                        >
                          <button
                            type="button"
                            onClick={() => playTrack(track, queue)}
                            className="flex items-center gap-3 min-w-0 flex-1 text-left overflow-hidden outline-none"
                          >
                            <MusicArtwork
                              src={track.coverUrl}
                              alt={track.title}
                              variant="square"
                              className="h-11 w-11 shrink-0"
                            />
                            <div className="min-w-0 flex-1 overflow-hidden">
                              <p className="text-sm font-semibold text-white truncate">
                                {track.title}
                              </p>
                              <p className="text-xs text-white/60 truncate">{track.artist}</p>
                            </div>
                          </button>

                          <div className="flex items-center gap-0.5 shrink-0">
                            {i > 0 && (
                              <button
                                type="button"
                                onClick={() => reorderQueue(actualIdx, actualIdx - 1)}
                                aria-label="Move up"
                                className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/70"
                              >
                                <ArrowUp className="h-4 w-4" />
                              </button>
                            )}
                            {i < upcomingTracks.length - 1 && (
                              <button
                                type="button"
                                onClick={() => reorderQueue(actualIdx, actualIdx + 1)}
                                aria-label="Move down"
                                className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/70"
                              >
                                <ArrowDown className="h-4 w-4" />
                              </button>
                            )}
                            <button
                              type="button"
                              onClick={() => removeFromQueue(actualIdx)}
                              aria-label="Remove from queue"
                              className="h-9 w-9 rounded-full hover:bg-rose-500/20 flex items-center justify-center text-white/60 hover:text-rose-300"
                            >
                              <X className="h-4 w-4" />
                            </button>
                          </div>
                        </div>
                      );
                    })
                  ) : (
                    <p className="text-xs text-white/50 py-3">No manually queued tracks remaining.</p>
                  )}
                </div>

                {/* Automix Similar Tracks (Metrolist Radio) */}
                {autoplayEnabled && autoplayRadioQueue.length > 0 && (
                  <div className="space-y-2 pt-2 border-t border-white/10">
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-semibold uppercase tracking-wider text-white/65">
                        Automix Up Next · {detectedGenre || 'Similar Vibes'}
                      </span>
                    </div>
                    {autoplayRadioQueue.slice(0, 8).map((track, idx) => (
                      <button
                        key={`automix-${track.id}-${idx}`}
                        type="button"
                        onClick={() =>
                          playTrack(track, undefined, {
                            type: 'radio',
                            label: detectedGenre || 'Automix',
                          })
                        }
                        className="w-full p-2.5 rounded-2xl bg-white/[0.03] hover:bg-white/[0.08] flex items-center justify-between gap-3 text-left transition-colors outline-none"
                      >
                        <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                          <MusicArtwork
                            src={track.coverUrl}
                            alt={track.title}
                            variant="square"
                            className="h-10 w-10 shrink-0"
                          />
                          <div className="min-w-0 flex-1 overflow-hidden">
                            <p className="text-sm font-medium text-white truncate">{track.title}</p>
                            <p className="text-xs text-white/60 truncate">{track.artist}</p>
                          </div>
                        </div>
                        <span className="text-xs font-mono-tabular text-white/45 shrink-0">
                          {track.durationFormatted}
                        </span>
                      </button>
                    ))}
                  </div>
                )}
              </div>
            </div>
          ) : activeTab === 'quality' ? (
            /* ================= METROLIST AUDIO OUTPUT & QUALITY VIEW ================= */
            <div className="flex-1 overflow-y-auto no-scrollbar max-w-lg w-full mx-auto px-4 sm:px-5 pb-8 pt-2 space-y-5">
              <div>
                <h2 className="font-metrolist-serif text-xl font-bold text-white">
                  Audio Output & Quality
                </h2>
                <p className="text-xs text-white/60 mt-0.5">
                  Switch Bluetooth/external sound system and streaming bitrate
                </p>
              </div>

              <div className="space-y-2.5">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-semibold uppercase tracking-wider text-white/60">
                    Connected Devices
                  </span>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => void refreshAudioOutputs(true)}
                      disabled={scanningAudioOutputs}
                      style={{
                        backgroundColor: palette.accentContainer,
                        color: palette.onAccentContent,
                      }}
                      className="h-9 px-3.5 rounded-full text-xs font-semibold flex items-center gap-1.5 outline-none"
                    >
                      <RefreshCw
                        className={`h-3.5 w-3.5 ${scanningAudioOutputs ? 'animate-spin' : ''}`}
                      />
                      <span>{scanningAudioOutputs ? 'Scanning' : 'Detect'}</span>
                    </button>
                    {canWebBluetooth && (
                      <button
                        type="button"
                        onClick={() => void pairBluetoothAudio()}
                        disabled={scanningAudioOutputs}
                        style={{ backgroundColor: palette.tonalContainer }}
                        className="h-9 px-3 rounded-full text-xs font-semibold text-white flex items-center gap-1.5 outline-none"
                      >
                        <Bluetooth className="h-3.5 w-3.5" />
                        <span>Pair</span>
                      </button>
                    )}
                  </div>
                </div>

                {labelsHidden && (
                  <p className="text-[11px] text-white/55">
                    Tap Detect to list browser audio devices and Bluetooth speaker names.
                  </p>
                )}

                {audioOutputs.map((dev, idx) => {
                  const isActive =
                    activeAudioOutput.deviceId === dev.deviceId &&
                    activeAudioOutput.label === dev.label;
                  return (
                    <button
                      key={`${dev.deviceId}-${idx}`}
                      type="button"
                      onClick={() => void selectAudioOutputDevice(dev.deviceId)}
                      style={isActive ? { backgroundColor: palette.tonalContainer } : undefined}
                      className={`w-full p-3 rounded-2xl flex items-center justify-between gap-3 text-left transition-colors outline-none ${
                        isActive ? 'border border-white/20' : 'bg-white/[0.04] hover:bg-white/[0.08]'
                      }`}
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div
                          style={
                            isActive
                              ? {
                                  backgroundColor: palette.accentContainer,
                                  color: palette.onAccentContent,
                                }
                              : undefined
                          }
                          className="h-10 w-10 rounded-xl bg-white/10 flex items-center justify-center shrink-0"
                        >
                          <OutputIcon category={dev.category} />
                        </div>
                        <div className="min-w-0">
                          <p className="text-sm font-semibold text-white truncate">{dev.label}</p>
                          <p className="text-xs text-white/55 capitalize">{dev.category}</p>
                        </div>
                      </div>
                      {isActive && <Check className="h-4 w-4 text-white shrink-0" />}
                    </button>
                  );
                })}
              </div>

              <div className="space-y-2.5 pt-2 border-t border-white/10">
                <span className="text-xs font-semibold uppercase tracking-wider text-white/60 block">
                  Audio Bitrate
                </span>
                {qualities.map((q) => {
                  const active = audioQuality === q.id;
                  const Icon = q.icon;
                  return (
                    <button
                      key={q.id}
                      type="button"
                      onClick={() => {
                        setQuality(q.id);
                        showNotice(`${q.title} selected`);
                      }}
                      style={active ? { backgroundColor: palette.tonalContainer } : undefined}
                      className={`w-full p-3.5 rounded-2xl flex items-center justify-between gap-3 text-left transition-colors outline-none ${
                        active ? 'border border-white/20' : 'bg-white/[0.04] hover:bg-white/[0.08]'
                      }`}
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div
                          style={
                            active
                              ? {
                                  backgroundColor: palette.accentContainer,
                                  color: palette.onAccentContent,
                                }
                              : undefined
                          }
                          className="h-10 w-10 rounded-xl bg-white/10 flex items-center justify-center shrink-0"
                        >
                          <Icon className="h-5 w-5" />
                        </div>
                        <div className="min-w-0">
                          <p className="text-sm font-semibold text-white">{q.title}</p>
                          <p className="text-xs font-mono-tabular text-white/65">{q.bitrate}</p>
                        </div>
                      </div>
                      {active && <Check className="h-4 w-4 text-white shrink-0" />}
                    </button>
                  );
                })}
              </div>
            </div>
          ) : (
            /* ================= METROLIST PLAYER & INLINE LYRICS VIEW ================= */
            <div className="relative z-10 flex-1 flex flex-col justify-between px-5 sm:px-6 pb-6 pt-1 max-w-lg w-full mx-auto min-h-0 gap-3">
              {activeTab === 'lyrics' ? (
                /* ---- LYRICS PANE + COMPACT PLAYER HEADER ---- */
                <>
                  {showLyricsSyncControls && (
                    <div className="flex items-center justify-center gap-2 shrink-0 py-1">
                      <button
                        type="button"
                        onClick={() => setLyricsOffsetSec((v) => +(v - 0.5).toFixed(1))}
                        className="h-9 px-3 rounded-full bg-white/10 text-xs font-mono-tabular flex items-center gap-1"
                      >
                        <Minus className="h-3.5 w-3.5" />
                        <span>0.5s</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => setLyricsOffsetSec(0)}
                        className="h-9 px-3 rounded-full bg-white/15 text-xs font-mono-tabular"
                      >
                        Sync {lyricsOffsetSec >= 0 ? `+${lyricsOffsetSec}` : lyricsOffsetSec}s
                      </button>
                      <button
                        type="button"
                        onClick={() => setLyricsOffsetSec((v) => +(v + 0.5).toFixed(1))}
                        className="h-9 px-3 rounded-full bg-white/10 text-xs font-mono-tabular flex items-center gap-1"
                      >
                        <Plus className="h-3.5 w-3.5" />
                        <span>0.5s</span>
                      </button>
                      <button
                        type="button"
                        onClick={handleCopyLyrics}
                        aria-label="Copy lyrics"
                        className="h-9 w-9 rounded-full bg-white/10 flex items-center justify-center"
                      >
                        <Copy className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  )}

                  <MetrolistLyricsView
                    lyricsData={lyricsData}
                    loading={lyricsLoading}
                    isPlaying={isPlaying}
                    offsetSec={lyricsOffsetSec}
                    expanded={lyricsExpanded}
                    palette={palette}
                    seekTo={seekTo}
                  />

                  {/* Compact Track Row matching Metrolist Lyrics Screenshot */}
                  <div className="flex items-center justify-between gap-3 shrink-0 pt-1">
                    <button
                      type="button"
                      onClick={() => setActiveTab('player')}
                      className="flex items-center gap-3 min-w-0 flex-1 text-left overflow-hidden outline-none"
                    >
                      <MusicArtwork
                        src={currentTrack.coverUrl}
                        alt={currentTrack.title}
                        variant="square"
                        className="h-12 w-12 rounded-xl shrink-0"
                      />
                      <div className="min-w-0 flex-1 overflow-hidden">
                        <h3 className="font-metrolist-serif text-[18px] font-bold text-white truncate leading-tight">
                          {currentTrack.title}
                        </h3>
                        <p className="text-xs font-medium text-white/70 truncate mt-0.5">
                          {currentTrack.artist}
                        </p>
                      </div>
                    </button>

                    <div className="flex items-center gap-[2px] shrink-0">
                      <button
                        type="button"
                        onClick={() => setLyricsExpanded((e) => !e)}
                        aria-label={lyricsExpanded ? 'Restore controls' : 'Expand lyrics'}
                        style={{ backgroundColor: palette.tonalContainer }}
                        className="h-11 w-12 rounded-l-2xl rounded-r-[4px] flex items-center justify-center text-white outline-none"
                      >
                        {lyricsExpanded ? (
                          <Minimize2 className="h-4.5 w-4.5" />
                        ) : (
                          <Maximize2 className="h-4.5 w-4.5" />
                        )}
                      </button>
                      <button
                        type="button"
                        onClick={() => setShowLyricsSyncControls((s) => !s)}
                        aria-label="Lyrics sync controls"
                        style={{ backgroundColor: palette.tonalContainer }}
                        className="h-11 w-12 rounded-r-2xl rounded-l-[4px] flex items-center justify-center text-white outline-none"
                      >
                        <MoreVertical className="h-4.5 w-4.5" />
                      </button>
                    </div>
                  </div>
                </>
              ) : (
                /* ---- PLAYER ARTWORK PANE + METADATA ROW ---- */
                <>
                  <div className="flex-1 flex flex-col items-center justify-center min-h-0 py-1 gap-3">
                    <AnimatePresence mode="popLayout" custom={trackDir}>
                      <motion.div
                        key={currentTrack.id}
                        custom={trackDir}
                        initial={{ x: trackDir * 32, scale: 0.94, opacity: 0 }}
                        animate={{
                          x: 0,
                          scale: isPlaying ? 1 : 0.95,
                          opacity: 1,
                        }}
                        exit={{ x: trackDir * -32, scale: 0.94, opacity: 0 }}
                        transition={{ type: 'spring', stiffness: 320, damping: 28 }}
                        onClick={() => setShowVisualizer((v) => !v)}
                        className="relative w-full max-w-[min(42vh,340px)] sm:max-w-[348px] aspect-square cursor-pointer shrink-0"
                      >
                        <MusicArtwork
                          src={currentTrack.coverUrl}
                          alt={currentTrack.title}
                          variant="rounded"
                          className="w-full h-full rounded-2xl shadow-[0_24px_54px_rgba(0,0,0,0.85)]"
                          iconClassName="h-16 w-16"
                        />
                        {(mediaMode === 'video' || showVisualizer) && (
                          <div className="absolute inset-x-0 bottom-0 p-3 rounded-b-2xl bg-gradient-to-t from-black/85 via-black/45 to-transparent">
                            <MusicVisualizer
                              active={isPlaying && !isBuffering}
                              color={palette.accentContainer}
                            />
                          </div>
                        )}
                      </motion.div>
                    </AnimatePresence>
                  </div>

                  {/* Title / Artist + Split Action Pill (Share | Heart) */}
                  <div className="flex items-center justify-between gap-3 shrink-0">
                    <div className="min-w-0 flex-1 overflow-hidden">
                      <h2 className="font-metrolist-serif text-[23px] sm:text-[26px] font-bold text-white truncate leading-tight">
                        {currentTrack.title}
                      </h2>
                      <button
                        type="button"
                        onClick={handleGoToArtist}
                        className="text-sm font-medium text-white/75 hover:text-white truncate mt-0.5 block text-left max-w-full transition-colors outline-none"
                      >
                        {currentTrack.artist}
                      </button>
                    </div>

                    {/* Connected Split Pill: Share | Heart */}
                    <div className="flex items-center gap-[2px] shrink-0">
                      <motion.button
                        whileTap={{ scale: 0.9 }}
                        type="button"
                        onClick={handleShare}
                        aria-label="Share track"
                        style={{ backgroundColor: `${palette.tonalContainer}B8` }}
                        className="h-12 w-12 rounded-l-[18px] rounded-r-[4px] border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_8px_18px_rgba(0,0,0,0.3)] backdrop-blur-lg hover:brightness-110 flex items-center justify-center text-white outline-none"
                      >
                        <Share2 className="h-[18px] w-[18px]" />
                      </motion.button>

                      <motion.button
                        whileTap={{ scale: 0.88 }}
                        type="button"
                        onClick={() => toggleLike(currentTrack)}
                        aria-label={likedTrackIds.has(currentTrack.id) ? 'Unlike' : 'Like'}
                        style={
                          likedTrackIds.has(currentTrack.id)
                            ? {
                                backgroundColor: palette.accentContainer,
                                color: palette.onAccentContent,
                              }
                            : { backgroundColor: `${palette.tonalContainer}B8`, color: '#FFFFFF' }
                        }
                        className="h-12 w-12 rounded-r-[18px] rounded-l-[4px] border border-white/24 shadow-[inset_0_1px_0_rgba(255,255,255,0.48),0_8px_18px_rgba(0,0,0,0.3)] backdrop-blur-lg hover:brightness-110 flex items-center justify-center transition-colors outline-none"
                      >
                        <Heart
                          className={`h-[18px] w-[18px] ${
                            likedTrackIds.has(currentTrack.id) ? 'fill-current' : ''
                          }`}
                        />
                      </motion.button>
                    </div>
                  </div>
                </>
              )}

              {/* Shared Scrubber + Transport Controls + Bottom 6-Icon Toolbar (Hidden only when Lyrics is expanded) */}
              {(!lyricsExpanded || activeTab !== 'lyrics') && (
                <div className="space-y-3.5 shrink-0">
                  <MetrolistPillScrubber
                    key={currentTrack.id}
                    seekTo={seekTo}
                    palette={palette}
                  />

                  {/* Primary Transport: Prev Circle | Big Morphing Play-Pause Pill | Next Circle */}
                  <div className="flex items-center justify-between gap-3">
                    <motion.button
                      whileTap={{ scale: 0.9 }}
                      type="button"
                      onClick={() => {
                        setTrackDir(-1);
                        playPrevious();
                      }}
                      aria-label="Previous track"
                      style={{ backgroundColor: `${palette.tonalContainer}C2` }}
                      className="h-16 w-16 sm:h-[68px] sm:w-[68px] rounded-full border border-white/24 shadow-[inset_0_1.5px_0_rgba(255,255,255,0.48),inset_0_-1px_0_rgba(147,224,255,0.16),0_12px_28px_rgba(0,0,0,0.42)] backdrop-blur-xl hover:brightness-110 flex items-center justify-center text-white transition-[transform,filter] outline-none shrink-0"
                    >
                      <SkipBack className="h-6 w-6 fill-current" />
                    </motion.button>

                    <motion.button
                      whileTap={{ scale: 0.95 }}
                      animate={{ borderRadius: isPlaying ? '22px' : '999px' }}
                      transition={{ type: 'spring', stiffness: 380, damping: 24 }}
                      type="button"
                      onClick={togglePlayPause}
                      aria-label={isPlaying ? 'Pause' : 'Play'}
                      style={{
                        backgroundColor: palette.accentContainer,
                        color: palette.onAccentContent,
                      }}
                      className="h-16 sm:h-[68px] flex-1 max-w-[196px] border border-white/50 shadow-[inset_0_2px_0_rgba(255,255,255,0.72),inset_0_-2px_0_rgba(0,0,0,0.14),0_16px_34px_rgba(0,0,0,0.46)] font-bold text-lg flex items-center justify-center gap-2.5 transition-[filter,colors] hover:brightness-105 overflow-hidden outline-none"
                    >
                      {isBuffering ? (
                        <Loader2 className="h-5 w-5 animate-spin" />
                      ) : isPlaying ? (
                        <Pause className="h-5 w-5 fill-current" />
                      ) : (
                        <Play className="h-5 w-5 fill-current translate-x-[1px]" />
                      )}
                      <span>{isPlaying ? 'Pause' : 'Play'}</span>
                    </motion.button>

                    <motion.button
                      whileTap={{ scale: 0.9 }}
                      type="button"
                      onClick={() => {
                        setTrackDir(1);
                        playNext();
                      }}
                      aria-label="Next track"
                      style={{ backgroundColor: `${palette.tonalContainer}C2` }}
                      className="h-16 w-16 sm:h-[68px] sm:w-[68px] rounded-full border border-white/24 shadow-[inset_0_1.5px_0_rgba(255,255,255,0.48),inset_0_-1px_0_rgba(147,224,255,0.16),0_12px_28px_rgba(0,0,0,0.42)] backdrop-blur-xl hover:brightness-110 flex items-center justify-center text-white transition-[transform,filter] outline-none shrink-0"
                    >
                      <SkipForward className="h-6 w-6 fill-current" />
                    </motion.button>
                  </div>

                  {/* Bottom 6-Icon Metrolist Toolbar: Queue | Sleep | Shuffle | Lyrics | Repeat | More */}
                  <div className="flex items-center justify-between gap-2 pt-0.5">
                    <div className="flex items-center gap-1.5 sm:gap-2">
                      {/* 1. Queue */}
                      <motion.button
                        whileTap={{ scale: 0.9 }}
                        type="button"
                        onClick={() => setActiveTab('queue')}
                        aria-label="Queue"
                        style={{ backgroundColor: `${palette.tonalContainer}B8` }}
                        className="h-12 w-12 rounded-2xl border border-white/18 shadow-[inset_0_1px_0_rgba(255,255,255,0.40),0_8px_18px_rgba(0,0,0,0.3)] backdrop-blur-lg hover:brightness-110 flex items-center justify-center text-white transition-[transform,filter] outline-none"
                      >
                        <ListMusic className="h-[18px] w-[18px]" />
                      </motion.button>

                      {/* 2. Sleep Timer */}
                      <motion.button
                        whileTap={{ scale: 0.9 }}
                        type="button"
                        onClick={() => setShowSleepSheet(true)}
                        aria-label="Sleep Timer"
                        style={
                          sleepActive
                            ? {
                                backgroundColor: palette.accentContainer,
                                color: palette.onAccentContent,
                              }
                            : { backgroundColor: `${palette.tonalContainer}B8`, color: '#FFFFFF' }
                        }
                        className="h-12 min-w-[48px] px-2.5 rounded-2xl border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_8px_18px_rgba(0,0,0,0.3)] backdrop-blur-lg hover:brightness-110 flex items-center justify-center gap-1 transition-[transform,filter,colors] outline-none"
                      >
                        <Moon className="h-[18px] w-[18px]" />
                        {sleepActive && (
                          <span className="text-[10px] font-mono-tabular font-bold">
                            {sleepAfterCurrentSong
                              ? 'End'
                              : formatSleepRemaining(sleepTimerRemainingMs || 0)}
                          </span>
                        )}
                      </motion.button>

                      {/* 3. Shuffle */}
                      <motion.button
                        whileTap={{ scale: 0.9 }}
                        type="button"
                        onClick={toggleShuffle}
                        aria-label="Shuffle"
                        style={
                          isShuffled
                            ? {
                                backgroundColor: palette.accentContainer,
                                color: palette.onAccentContent,
                              }
                            : { backgroundColor: `${palette.tonalContainer}B8`, color: '#FFFFFF' }
                        }
                        className="h-12 w-12 rounded-2xl border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_8px_18px_rgba(0,0,0,0.3)] backdrop-blur-lg hover:brightness-110 flex items-center justify-center transition-[transform,filter,colors] outline-none"
                      >
                        <Shuffle className="h-[18px] w-[18px]" />
                      </motion.button>

                      {/* 4. Lyrics */}
                      <motion.button
                        whileTap={{ scale: 0.9 }}
                        type="button"
                        onClick={() =>
                          setActiveTab((prev) => (prev === 'lyrics' ? 'player' : 'lyrics'))
                        }
                        aria-label="Lyrics"
                        style={
                          activeTab === 'lyrics'
                            ? {
                                backgroundColor: palette.accentContainer,
                                color: palette.onAccentContent,
                              }
                            : { backgroundColor: `${palette.tonalContainer}B8`, color: '#FFFFFF' }
                        }
                        className="h-12 w-12 rounded-full border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_8px_18px_rgba(0,0,0,0.3)] backdrop-blur-lg hover:brightness-110 flex items-center justify-center transition-[transform,filter,colors] outline-none"
                      >
                        <MessageSquareText className="h-[18px] w-[18px]" />
                      </motion.button>

                      {/* 5. Repeat */}
                      <motion.button
                        whileTap={{ scale: 0.9 }}
                        type="button"
                        onClick={toggleRepeat}
                        aria-label={`Repeat: ${repeatMode}`}
                        style={
                          repeatMode !== 'off'
                            ? {
                                backgroundColor: palette.accentContainer,
                                color: palette.onAccentContent,
                              }
                            : { backgroundColor: `${palette.tonalContainer}B8`, color: '#FFFFFF' }
                        }
                        className="h-12 w-12 rounded-full border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_8px_18px_rgba(0,0,0,0.3)] backdrop-blur-lg hover:brightness-110 flex items-center justify-center transition-[transform,filter,colors] outline-none"
                      >
                        {repeatMode === 'one' ? (
                          <Repeat1 className="h-[18px] w-[18px]" />
                        ) : (
                          <Repeat className="h-[18px] w-[18px]" />
                        )}
                      </motion.button>
                    </div>

                    {/* 6. More Sheet */}
                    <motion.button
                      whileTap={{ scale: 0.9 }}
                      type="button"
                      onClick={() => setShowMoreSheet(true)}
                      aria-label="More options"
                      style={{ backgroundColor: `${palette.tonalContainer}B8` }}
                      className="h-12 w-12 rounded-full border border-white/20 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_8px_18px_rgba(0,0,0,0.3)] backdrop-blur-lg hover:brightness-110 flex items-center justify-center text-white transition-[transform,filter] outline-none shrink-0"
                    >
                      <MoreVertical className="h-[18px] w-[18px]" />
                    </motion.button>
                  </div>
                </div>
              )}
            </div>
          )}

          {/* Sleep Timer Bottom Sheet */}
          <AnimatePresence>
            {showSleepSheet && (
              <motion.div
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                exit={{ opacity: 0 }}
                onClick={() => setShowSleepSheet(false)}
                className="fixed inset-0 z-50 bg-black/75 flex items-end justify-center"
              >
                <motion.div
                  initial={{ y: '100%' }}
                  animate={{ y: 0 }}
                  exit={{ y: '100%' }}
                  transition={{ type: 'spring', stiffness: 340, damping: 32 }}
                  onClick={(e) => e.stopPropagation()}
                  className="w-full max-w-lg rounded-t-3xl bg-[#121216] border-t border-white/10 p-5 space-y-4"
                >
                  <div className="w-10 h-1 rounded-full bg-white/25 mx-auto" />
                  <div className="flex items-center justify-between">
                    <h3 className="font-metrolist-serif text-lg font-bold text-white">
                      Sleep Timer
                    </h3>
                    {sleepActive && (
                      <button
                        type="button"
                        onClick={() => {
                          cancelSleepTimer();
                          setShowSleepSheet(false);
                          showNotice('Sleep timer turned off');
                        }}
                        className="text-xs font-semibold text-rose-300 px-3 py-1.5 rounded-full bg-rose-500/15"
                      >
                        Turn off
                      </button>
                    )}
                  </div>

                  <div className="grid grid-cols-3 gap-2.5">
                    {[5, 10, 15, 30, 45, 60].map((mins) => (
                      <button
                        key={mins}
                        type="button"
                        onClick={() => {
                          setSleepTimerMinutes(mins);
                          setShowSleepSheet(false);
                          showNotice(`Sleep timer set for ${mins} minutes`);
                        }}
                        style={{ backgroundColor: palette.tonalContainer }}
                        className="h-12 rounded-2xl text-sm font-semibold text-white hover:opacity-90 transition-opacity tabular-nums outline-none"
                      >
                        {mins} min
                      </button>
                    ))}
                  </div>

                  <button
                    type="button"
                    onClick={() => {
                      setSleepAfterCurrentSong(!sleepAfterCurrentSong);
                      setShowSleepSheet(false);
                      showNotice(
                        !sleepAfterCurrentSong
                          ? 'Playback will stop after this song'
                          : 'End of song timer cleared'
                      );
                    }}
                    style={
                      sleepAfterCurrentSong
                        ? {
                            backgroundColor: palette.accentContainer,
                            color: palette.onAccentContent,
                          }
                        : { backgroundColor: palette.tonalContainer, color: '#FFFFFF' }
                    }
                    className="w-full h-12 rounded-2xl text-sm font-semibold flex items-center justify-center gap-2 outline-none"
                  >
                    <Moon className="h-4 w-4" />
                    <span>End of current song</span>
                  </button>
                </motion.div>
              </motion.div>
            )}
          </AnimatePresence>

          {/* More Actions Bottom Sheet */}
          <AnimatePresence>
            {showMoreSheet && (
              <motion.div
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                exit={{ opacity: 0 }}
                onClick={() => setShowMoreSheet(false)}
                className="fixed inset-0 z-50 bg-black/75 flex items-end justify-center"
              >
                <motion.div
                  initial={{ y: '100%' }}
                  animate={{ y: 0 }}
                  exit={{ y: '100%' }}
                  transition={{ type: 'spring', stiffness: 340, damping: 32 }}
                  onClick={(e) => e.stopPropagation()}
                  className="w-full max-w-lg rounded-t-3xl bg-[#121216] border-t border-white/10 p-5 space-y-2 pb-7"
                >
                  <div className="w-10 h-1 rounded-full bg-white/25 mx-auto mb-2" />
                  <button
                    type="button"
                    onClick={() => {
                      toggleAutoplay();
                      setShowMoreSheet(false);
                      showNotice(
                        autoplayEnabled ? 'Automix autoplay disabled' : 'Automix autoplay enabled'
                      );
                    }}
                    className="w-full h-12 px-4 rounded-2xl hover:bg-white/[0.06] flex items-center justify-between text-sm font-medium text-white outline-none"
                  >
                    <span className="flex items-center gap-3">
                      <Radio className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                      <span>Automix Autoplay</span>
                    </span>
                    <span className="text-xs font-semibold text-white/70">
                      {autoplayEnabled ? 'On' : 'Off'}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreSheet(false);
                      setActiveTab('quality');
                    }}
                    className="w-full h-12 px-4 rounded-2xl hover:bg-white/[0.06] flex items-center justify-between text-sm font-medium text-white outline-none"
                  >
                    <span className="flex items-center gap-3">
                      <Speaker className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                      <span>Audio Output & Bitrate</span>
                    </span>
                    <span className="text-xs text-white/60 truncate max-w-[140px]">
                      {activeAudioOutput.label} · {audioQuality}
                    </span>
                  </button>

                  {currentTrack.albumId && (
                    <button
                      type="button"
                      onClick={() => {
                        if (currentTrack.albumId) {
                          void playAlbum(currentTrack.albumId);
                          setShowMoreSheet(false);
                          showNotice(`Playing album: ${currentTrack.album}`);
                        }
                      }}
                      className="w-full h-12 px-4 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                    >
                      <Disc3 className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                      <span>Play Full Album</span>
                    </button>
                  )}

                  <button
                    type="button"
                    onClick={handleGoToArtist}
                    className="w-full h-12 px-4 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <UserRound className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Go to Artist</span>
                  </button>

                  <button
                    type="button"
                    onClick={handleDownload}
                    className="w-full h-12 px-4 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    {isDownloaded ? (
                      <Check className="h-4.5 w-4.5 text-emerald-400" />
                    ) : (
                      <Download className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    )}
                    <span>{isDownloaded ? 'Saved Offline' : 'Download Audio'}</span>
                  </button>

                  <button
                    type="button"
                    onClick={handleShare}
                    className="w-full h-12 px-4 rounded-2xl hover:bg-white/[0.06] flex items-center gap-3 text-sm font-medium text-white outline-none"
                  >
                    <Share2 className="h-4.5 w-4.5" style={{ color: palette.accentContainer }} />
                    <span>Share Track</span>
                  </button>
                </motion.div>
              </motion.div>
            )}
          </AnimatePresence>

          {/* Toast */}
          <AnimatePresence>
            {(toastMsg || audioOutputNotice) && (
              <motion.div
                initial={{ opacity: 0, y: 12 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: 12 }}
                style={{
                  backgroundColor: palette.accentContainer,
                  color: palette.onAccentContent,
                }}
                className="fixed bottom-24 left-1/2 -translate-x-1/2 z-50 px-4 py-2 rounded-full text-xs font-bold shadow-xl whitespace-nowrap"
              >
                {toastMsg || audioOutputNotice}
              </motion.div>
            )}
          </AnimatePresence>
          </motion.div>
        </React.Fragment>
      )}
    </AnimatePresence>
  );
};
