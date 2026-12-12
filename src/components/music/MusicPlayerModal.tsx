import React, { useState, useEffect } from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  ArrowLeft,
  Info,
  MoreVertical,
  Heart,
  Download,
  Shuffle,
  Play,
  Pause,
  SkipBack,
  SkipForward,
  Repeat,
  Repeat1,
  Bluetooth,
  Speaker,
  Headphones,
  ListMusic,
  MessageSquareText,
  Check,
  Share2,
  Loader2,
  UserRound,
  Radio,
  Disc3,
  Sparkles,
} from 'lucide-react';
import { useMusic, useMusicProgress } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { MusicArtwork, ScallopActionButton } from './MusicArtwork';
import { MusicVisualizer } from './MusicVisualizer';

const PlayerProgressScrubber: React.FC<{ seekTo: (sec: number) => void }> = React.memo(
  ({ seekTo }) => {
    const { currentTime, duration } = useMusicProgress();
    const [dragTime, setDragTime] = useState<number | null>(null);
    const isDragging = dragTime !== null;
    const effectiveTime = isDragging ? dragTime : currentTime;

    const formatTime = (sec: number) => {
      if (!sec || isNaN(sec)) return '0:00';
      const m = Math.floor(sec / 60);
      const s = Math.floor(sec % 60);
      return `${m}:${s < 10 ? '0' : ''}${s}`;
    };

    const pct = duration > 0 ? Math.max(0, Math.min(100, (effectiveTime / duration) * 100)) : 0;

    return (
      <div className="flex-1 space-y-2 pr-1">
        <div className="relative h-6 flex items-center">
          <div className="w-full h-1.5 rounded-full bg-[#454052] overflow-hidden">
            <div
              className={`h-full bg-[#C9BEFF] rounded-full ${
                isDragging ? 'transition-none' : 'transition-[width] duration-150 ease-linear'
              }`}
              style={{ width: `${pct}%` }}
            />
          </div>
          <div
            className={`pointer-events-none absolute top-1/2 -translate-y-1/2 -translate-x-1/2 rounded-full bg-[#DFD7FF] shadow-md ${
              isDragging
                ? 'h-4.5 w-4.5 scale-110 transition-none'
                : 'h-4 w-4 transition-[left,transform] duration-150 ease-linear'
            }`}
            style={{ left: `${pct}%` }}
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

        <div className="flex items-center justify-between text-xs font-mono-tabular text-white/60">
          <span>{formatTime(effectiveTime)}</span>
          <span>{formatTime(duration)}</span>
        </div>
      </div>
    );
  }
);

export const MusicPlayerModal: React.FC = () => {
  const {
    isPlayerOpen,
    closePlayer,
    currentTrack,
    isPlaying,
    isBuffering,
    queue,
    queueIndex,
    isShuffled,
    repeatMode,
    likedTrackIds,
    activeAudioOutput,
    externalAudioConnected,
    audioOutputNotice,
    togglePlayPause,
    seekTo,
    playNext,
    playPrevious,
    toggleShuffle,
    toggleRepeat,
    toggleLike,
    openLyrics,
    openQueue,
    openQualityModal,
    openArtistView,
    playbackContext,
    autoplayEnabled,
    toggleAutoplay,
    detectedGenre,
    detectedMood,
    playAlbum,
  } = useMusic();

  const [isDownloaded, setIsDownloaded] = useState(false);
  const [showToast, setShowToast] = useState<string | null>(null);
  const [showMoreMenu, setShowMoreMenu] = useState(false);
  const [trackDir, setTrackDir] = useState<1 | -1>(1);
  const [likeBurstKey, setLikeBurstKey] = useState(0);

  useEffect(() => {
    setShowMoreMenu(false);
    setIsDownloaded(false);
  }, [currentTrack?.id]);

  const handleNext = () => {
    setTrackDir(1);
    playNext();
  };

  const handlePrevious = () => {
    setTrackDir(-1);
    playPrevious();
  };

  const handleToggleLike = () => {
    if (!currentTrack) return;
    const currentlyLiked = likedTrackIds.has(currentTrack.id);
    if (!currentlyLiked) setLikeBurstKey((k) => k + 1);
    toggleLike(currentTrack);
  };

  const handleDownload = () => {
    if (!currentTrack) return;
    musicService.addDownloadedTrack(currentTrack);
    setIsDownloaded(true);
    setShowMoreMenu(false);
    setShowToast('Saved to Offline Library');
    setTimeout(() => setShowToast(null), 2400);
  };

  const handleShare = () => {
    if (!currentTrack) return;
    setShowMoreMenu(false);
    if (navigator.share) {
      navigator
        .share({
          title: currentTrack.title,
          text: `Listening to ${currentTrack.title} by ${currentTrack.artist} on Rhythm`,
          url: window.location.href,
        })
        .catch(() => {});
    } else {
      navigator.clipboard?.writeText(
        `Listening to ${currentTrack.title} by ${currentTrack.artist} on Rhythm`
      );
      setShowToast('Track link copied');
      setTimeout(() => setShowToast(null), 2400);
    }
  };

  const handleGoToArtist = () => {
    if (!currentTrack) return;
    setShowMoreMenu(false);
    closePlayer();
    const artistId = currentTrack.artistId || `name:${currentTrack.artist}`;
    openArtistView(artistId, currentTrack.artist);
  };

  return (
    <AnimatePresence>
      {isPlayerOpen && currentTrack && (
        <motion.div
          key="rhythm-full-player"
          initial={{ y: '100%' }}
          animate={{ y: 0 }}
          exit={{ y: '100%' }}
          transition={{ type: 'spring', stiffness: 330, damping: 34 }}
          className="fixed inset-0 z-50 flex flex-col bg-[#100E14] text-white overflow-y-auto overflow-x-hidden select-none"
        >
          {/* Zero-lag GPU-composited Radial Ambient Glow (replaces expensive blur-3xl) */}
          <div
            aria-hidden="true"
            className="fixed inset-0 pointer-events-none"
            style={{
              background:
                'radial-gradient(ellipse 85% 55% at 50% 25%, rgba(140, 113, 72, 0.20) 0%, rgba(88, 66, 184, 0.14) 45%, rgba(16, 14, 20, 0) 80%)',
            }}
          />

          {/* Top Bar matching Player_2 reference */}
          <header className="relative z-20 px-5 pt-4 pb-2 flex items-center justify-between gap-3 max-w-lg w-full mx-auto shrink-0">
            <motion.button
              whileTap={{ scale: 0.9 }}
              type="button"
              onClick={closePlayer}
              aria-label="Back"
              className="h-11 w-11 rounded-full bg-[#24212B] hover:bg-[#312D3A] flex items-center justify-center text-white transition-colors shrink-0"
            >
              <ArrowLeft className="h-5 w-5" />
            </motion.button>

            <div className="flex-1 min-w-0 text-center px-2">
              <span className="inline-block text-[10px] font-bold uppercase tracking-wider text-[#C9BEFF] px-2 py-0.5 rounded-full bg-white/5 truncate max-w-full">
                {playbackContext?.type === 'album'
                  ? `Album · ${playbackContext.label}`
                  : playbackContext?.type === 'radio'
                  ? `Autoplay Radio · ${detectedGenre || 'Similar Vibes'}`
                  : playbackContext?.type === 'playlist'
                  ? `Playlist · ${playbackContext.label}`
                  : 'Rhythm Studio'}
              </span>
              <p className="text-xs sm:text-sm font-medium text-white/90 truncate mt-0.5">
                {currentTrack.album || currentTrack.title}
              </p>
            </div>

            <div className="flex items-center gap-2 shrink-0 relative">
              <motion.button
                whileTap={{ scale: 0.9 }}
                type="button"
                onClick={openQualityModal}
                aria-label="Audio Information & Quality"
                className="h-11 w-11 rounded-2xl bg-[#24212B] hover:bg-[#312D3A] flex items-center justify-center text-white/85 transition-colors"
              >
                <Info className="h-5 w-5" />
              </motion.button>

              <motion.button
                whileTap={{ scale: 0.9 }}
                type="button"
                onClick={() => setShowMoreMenu((prev) => !prev)}
                aria-label="More Options"
                className="h-11 w-11 rounded-2xl bg-[#24212B] hover:bg-[#312D3A] flex items-center justify-center text-white/85 transition-colors"
              >
                <MoreVertical className="h-5 w-5" />
              </motion.button>

              <AnimatePresence>
                {showMoreMenu && (
                  <motion.div
                    initial={{ opacity: 0, scale: 0.94, y: -4 }}
                    animate={{ opacity: 1, scale: 1, y: 0 }}
                    exit={{ opacity: 0, scale: 0.94, y: -4 }}
                    transition={{ duration: 0.12 }}
                    className="absolute right-0 top-13 w-52 rounded-2xl bg-[#221F2A] border border-white/10 shadow-2xl p-1.5 z-40"
                  >
                    <button
                      type="button"
                      onClick={() => {
                        toggleShuffle();
                        setShowMoreMenu(false);
                      }}
                      className="w-full px-3 py-2.5 rounded-xl hover:bg-white/10 text-xs font-medium flex items-center justify-between text-white"
                    >
                      <span className="flex items-center gap-2.5">
                        <Shuffle className="h-4 w-4 text-[#C9BEFF]" />
                        <span>Shuffle Queue</span>
                      </span>
                      <span className="text-[11px] text-[#C9BEFF] font-semibold">
                        {isShuffled ? 'On' : 'Off'}
                      </span>
                    </button>

                    <button
                      type="button"
                      onClick={() => {
                        toggleAutoplay();
                        setShowToast(autoplayEnabled ? 'Autoplay Radio turned off' : 'Autoplay Radio activated');
                        setTimeout(() => setShowToast(null), 2000);
                      }}
                      className="w-full px-3 py-2.5 rounded-xl hover:bg-white/10 text-xs font-medium flex items-center justify-between text-white"
                    >
                      <span className="flex items-center gap-2.5">
                        <Radio className="h-4 w-4 text-[#C9BEFF]" />
                        <span>Autoplay Similar</span>
                      </span>
                      <span className={`text-[11px] font-semibold ${autoplayEnabled ? 'text-emerald-400' : 'text-white/40'}`}>
                        {autoplayEnabled ? 'On' : 'Off'}
                      </span>
                    </button>

                    {currentTrack.albumId && (
                      <button
                        type="button"
                        onClick={() => {
                          if (currentTrack.albumId) {
                            playAlbum(currentTrack.albumId);
                            setShowMoreMenu(false);
                            setShowToast(`Playing album: ${currentTrack.album}`);
                            setTimeout(() => setShowToast(null), 2000);
                          }
                        }}
                        className="w-full px-3 py-2.5 rounded-xl hover:bg-white/10 text-xs font-medium flex items-center gap-2.5 text-white"
                      >
                        <Disc3 className="h-4 w-4 text-[#C9BEFF]" />
                        <span>Play Full Album</span>
                      </button>
                    )}

                    <button
                      type="button"
                      onClick={() => {
                        toggleRepeat();
                        setShowMoreMenu(false);
                      }}
                      className="w-full px-3 py-2.5 rounded-xl hover:bg-white/10 text-xs font-medium flex items-center justify-between text-white"
                    >
                      <span className="flex items-center gap-2.5">
                        {repeatMode === 'one' ? (
                          <Repeat1 className="h-4 w-4 text-[#C9BEFF]" />
                        ) : (
                          <Repeat className="h-4 w-4 text-[#C9BEFF]" />
                        )}
                        <span>Repeat Mode</span>
                      </span>
                      <span className="text-[11px] text-[#C9BEFF] font-semibold capitalize">
                        {repeatMode}
                      </span>
                    </button>

                    <button
                      type="button"
                      onClick={handleGoToArtist}
                      className="w-full px-3 py-2.5 rounded-xl hover:bg-white/10 text-xs font-medium flex items-center gap-2.5 text-white"
                    >
                      <UserRound className="h-4 w-4 text-[#C9BEFF]" />
                      <span>Go to Artist</span>
                    </button>

                    <button
                      type="button"
                      onClick={handleDownload}
                      className="w-full px-3 py-2.5 rounded-xl hover:bg-white/10 text-xs font-medium flex items-center gap-2.5 text-white"
                    >
                      {isDownloaded ? (
                        <Check className="h-4 w-4 text-emerald-400" />
                      ) : (
                        <Download className="h-4 w-4 text-[#C9BEFF]" />
                      )}
                      <span>{isDownloaded ? 'Saved Offline' : 'Download Audio'}</span>
                    </button>

                    <button
                      type="button"
                      onClick={handleShare}
                      className="w-full px-3 py-2.5 rounded-xl hover:bg-white/10 text-xs font-medium flex items-center gap-2.5 text-white"
                    >
                      <Share2 className="h-4 w-4 text-[#C9BEFF]" />
                      <span>Share Track</span>
                    </button>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>
          </header>

          {/* Main Centered Player Body with clean vertical breathing room */}
          <div className="relative z-10 flex-1 flex flex-col items-center justify-between px-6 pb-7 pt-2 max-w-lg w-full mx-auto min-h-0 gap-4">
            {/* Double-Stadium / Peanut Artwork Frame with Directional Track Transition */}
            <div className="flex-1 flex flex-col items-center justify-center w-full min-h-0 overflow-hidden gap-2">
              <AnimatePresence mode="popLayout" custom={trackDir}>
                <motion.div
                  key={currentTrack.id}
                  custom={trackDir}
                  initial={{ x: trackDir * 36, scale: 0.9, opacity: 0 }}
                  animate={{
                    x: 0,
                    scale: isPlaying ? 1 : 0.94,
                    opacity: 1,
                  }}
                  exit={{ x: trackDir * -36, scale: 0.9, opacity: 0 }}
                  transition={{ type: 'spring', stiffness: 300, damping: 26 }}
                  className="relative h-[min(36vh,268px)] w-[min(36vh,268px)] sm:h-[300px] sm:w-[300px] flex items-center justify-center shrink-0"
                >
                  <div
                    style={{ clipPath: 'url(#rhythm-peanut-clip)' }}
                    className="absolute inset-0 bg-gradient-to-br from-[#9C7F52] via-[#7A613D] to-[#57452B] shadow-[0_20px_50px_rgba(0,0,0,0.85)]"
                  />
                  <div className="relative w-[91%] h-[91%]">
                    <MusicArtwork
                      src={currentTrack.coverUrl}
                      alt={currentTrack.title}
                      variant="peanut"
                      className="w-full h-full"
                      iconClassName="h-16 w-16"
                    />
                  </div>
                </motion.div>
              </AnimatePresence>
              <MusicVisualizer active={isPlaying && !isBuffering} />
            </div>

            {/* Song Info + Control Deck + Bottom Bar */}
            <div className="w-full space-y-4 shrink-0">
              <div className="flex items-center justify-between gap-4">
                <div className="min-w-0 flex-1 overflow-hidden">
                  <AnimatePresence mode="wait">
                    <motion.div
                      key={`meta-${currentTrack.id}`}
                      initial={{ opacity: 0, y: 6 }}
                      animate={{ opacity: 1, y: 0 }}
                      exit={{ opacity: 0, y: -6 }}
                      transition={{ duration: 0.16 }}
                    >
                      <h2 className="font-display text-2xl sm:text-[26px] font-bold text-white truncate tracking-tight leading-tight">
                        {currentTrack.title}
                      </h2>
                      <button
                        type="button"
                        onClick={handleGoToArtist}
                        className="text-sm sm:text-base font-normal text-white/75 hover:text-[#DFD7FF] truncate mt-0.5 block text-left transition-colors max-w-full"
                      >
                        {currentTrack.artist}
                      </button>

                      {(detectedGenre || detectedMood || currentTrack.trackNumber) && (
                        <div className="flex items-center gap-1.5 mt-2 flex-wrap">
                          {detectedGenre && (
                            <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-[#2A243D] text-[#C9BEFF] ring-1 ring-[#C9BEFF]/30">
                              <Sparkles className="h-3 w-3 text-[#C9BEFF]" />
                              <span>{detectedGenre}</span>
                            </span>
                          )}
                          {detectedMood && (
                            <span className="inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-white/10 text-white/80">
                              {detectedMood}
                            </span>
                          )}
                          {currentTrack.trackNumber && (
                            <span className="inline-flex items-center px-2 py-0.5 rounded-full text-[10px] font-mono-tabular bg-white/5 text-white/50">
                              Track {currentTrack.trackNumber}
                            </span>
                          )}
                        </div>
                      )}
                    </motion.div>
                  </AnimatePresence>
                </div>

                <div className="flex items-center gap-2.5 shrink-0">
                  <motion.button
                    whileHover={{ scale: 1.06 }}
                    whileTap={{ scale: 0.88, rotate: -6 }}
                    transition={{ type: 'spring', stiffness: 420, damping: 20 }}
                    type="button"
                    onClick={openLyrics}
                    aria-label="Open Synced Lyrics"
                    className="h-12 w-12 rounded-2xl bg-[#23202A] hover:bg-[#302C3A] flex items-center justify-center text-[#DFD7FF] transition-colors"
                  >
                    <MessageSquareText className="h-5 w-5" />
                  </motion.button>

                  <motion.button
                    whileHover={{ scale: 1.06 }}
                    whileTap={{ scale: 0.82 }}
                    transition={{ type: 'spring', stiffness: 450, damping: 18 }}
                    type="button"
                    onClick={handleToggleLike}
                    aria-label={likedTrackIds.has(currentTrack.id) ? 'Unlike' : 'Like'}
                    className="relative h-12 w-12 rounded-2xl bg-[#23202A] hover:bg-[#302C3A] flex items-center justify-center transition-colors"
                  >
                    {likeBurstKey > 0 && likedTrackIds.has(currentTrack.id) && (
                      <motion.span
                        key={likeBurstKey}
                        initial={{ scale: 0.5, opacity: 0.85 }}
                        animate={{ scale: 1.75, opacity: 0 }}
                        transition={{ duration: 0.42, ease: 'easeOut' }}
                        className="absolute inset-0 rounded-2xl border-2 border-rose-400 pointer-events-none"
                      />
                    )}
                    <motion.div
                      animate={
                        likedTrackIds.has(currentTrack.id)
                          ? { scale: [1, 1.32, 0.94, 1] }
                          : { scale: 1 }
                      }
                      transition={{ duration: 0.3 }}
                    >
                      <Heart
                        className={`h-5 w-5 transition-colors ${
                          likedTrackIds.has(currentTrack.id)
                            ? 'fill-rose-500 text-rose-500'
                            : 'text-white/80 hover:text-white'
                        }`}
                      />
                    </motion.div>
                  </motion.button>
                </div>
              </div>

              {/* Elevated Control Deck Card */}
              <div className="w-full rounded-[28px] bg-[#1D1B22] p-4 sm:p-5 space-y-3.5 shadow-[0_18px_50px_rgba(0,0,0,0.65)]">
                <div className="flex items-center gap-3.5">
                  <motion.button
                    whileHover={{ scale: 1.02 }}
                    whileTap={{ scale: 0.94 }}
                    animate={{
                      borderRadius: isPlaying ? '22px' : '999px',
                    }}
                    transition={{ type: 'spring', stiffness: 360, damping: 24 }}
                    type="button"
                    onClick={togglePlayPause}
                    aria-label={isPlaying ? 'Pause' : 'Play'}
                    className="flex-1 h-[68px] sm:h-[72px] bg-[#5842B8] hover:bg-[#664FD0] text-white font-bold text-xl flex items-center justify-center gap-2.5 shadow-[0_12px_28px_rgba(88,66,184,0.45)] transition-colors overflow-hidden"
                  >
                    {isBuffering ? (
                      <Loader2 className="h-5 w-5 animate-spin text-[#DFD7FF]" />
                    ) : (
                      <AnimatePresence mode="wait" initial={false}>
                        <motion.span
                          key={isPlaying ? 'pause-icon' : 'play-icon'}
                          initial={{ scale: 0.55, opacity: 0, rotate: -20 }}
                          animate={{ scale: 1, opacity: 1, rotate: 0 }}
                          exit={{ scale: 0.55, opacity: 0, rotate: 20 }}
                          transition={{ duration: 0.16 }}
                          className="flex items-center justify-center"
                        >
                          {isPlaying ? (
                            <Pause className="h-5 w-5 fill-current" />
                          ) : (
                            <Play className="h-5 w-5 fill-current translate-x-0.5" />
                          )}
                        </motion.span>
                      </AnimatePresence>
                    )}
                    <AnimatePresence mode="wait" initial={false}>
                      <motion.span
                        key={isPlaying ? 'pause-text' : 'play-text'}
                        initial={{ y: 6, opacity: 0 }}
                        animate={{ y: 0, opacity: 1 }}
                        exit={{ y: -6, opacity: 0 }}
                        transition={{ duration: 0.15 }}
                      >
                        {isPlaying ? 'Pause' : 'Play'}
                      </motion.span>
                    </AnimatePresence>
                  </motion.button>

                  <ScallopActionButton
                    onClick={handleNext}
                    ariaLabel="Next Track"
                    sizeClass="h-[68px] w-[68px] sm:h-[72px] sm:w-[72px]"
                    className="bg-[#34303D] hover:bg-[#413C4B] text-white"
                    tapRotate={28}
                    tapNudgeX={5}
                  >
                    <SkipForward className="h-6 w-6 fill-current" />
                  </ScallopActionButton>
                </div>

                <div className="flex items-center gap-4">
                  <ScallopActionButton
                    onClick={handlePrevious}
                    ariaLabel="Previous Track"
                    sizeClass="h-[68px] w-[68px] sm:h-[72px] sm:w-[72px]"
                    className="bg-[#34303D] hover:bg-[#413C4B] text-white"
                    tapRotate={-28}
                    tapNudgeX={-5}
                  >
                    <SkipBack className="h-6 w-6 fill-current" />
                  </ScallopActionButton>

                  <PlayerProgressScrubber key={currentTrack.id} seekTo={seekTo} />
                </div>
              </div>

              {/* Bottom Auxiliary Bar: Live Audio Output (Bluetooth / External Sound System) & Queue */}
              <div className="flex items-center justify-between gap-3 pt-0.5">
                <motion.button
                  whileTap={{ scale: 0.95 }}
                  type="button"
                  onClick={openQualityModal}
                  className={`h-11 px-4 rounded-full text-xs font-semibold flex items-center gap-2 transition-colors min-w-0 max-w-[58%] ${
                    externalAudioConnected
                      ? 'bg-[#233320] hover:bg-[#2C4228] text-[#CFF8C9] ring-1 ring-[#8DE084]/30'
                      : 'bg-[#1D1B22] hover:bg-[#282530] text-white/85'
                  }`}
                >
                  {activeAudioOutput.category === 'bluetooth' ? (
                    <Bluetooth className="h-4 w-4 text-[#8DE084] shrink-0" />
                  ) : activeAudioOutput.category === 'wired' ? (
                    <Headphones className="h-4 w-4 text-[#C9BEFF] shrink-0" />
                  ) : (
                    <Speaker
                      className={`h-4 w-4 shrink-0 ${
                        externalAudioConnected ? 'text-[#8DE084]' : 'text-[#C9BEFF]'
                      }`}
                    />
                  )}
                  <span className="truncate">{activeAudioOutput.label}</span>
                  {externalAudioConnected && (
                    <span className="h-2 w-2 rounded-full bg-[#8DE084] shrink-0" />
                  )}
                </motion.button>

                <motion.button
                  whileTap={{ scale: 0.95 }}
                  type="button"
                  onClick={openQueue}
                  className="h-11 px-4 rounded-full bg-[#1D1B22] hover:bg-[#282530] text-xs font-semibold text-white/85 flex items-center gap-2 transition-colors whitespace-nowrap tabular-nums shrink-0"
                >
                  <ListMusic className="h-4 w-4 text-[#C9BEFF]" />
                  <span>
                    Queue {queue.length > 0 ? `${queueIndex + 1}/${queue.length}` : '0/0'}
                  </span>
                </motion.button>
              </div>
            </div>
          </div>

          <AnimatePresence>
            {(showToast || audioOutputNotice) && (
              <motion.div
                initial={{ opacity: 0, y: 12 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: 12 }}
                className="fixed bottom-24 left-1/2 -translate-x-1/2 z-50 px-4 py-2 rounded-full bg-[#5842B8] text-white text-xs font-semibold shadow-xl whitespace-nowrap"
              >
                {showToast || audioOutputNotice}
              </motion.div>
            )}
          </AnimatePresence>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
