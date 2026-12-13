import React from 'react';
import { motion, AnimatePresence } from 'motion/react';
import { ArrowLeft, Trash2, Play, Pause, ArrowUp, ArrowDown, Music, X, Radio } from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { useMetrolistPalette } from '../../utils/metrolistPalette';
import { MusicArtwork, EqualizerBars } from './MusicArtwork';

export const MusicQueueModal: React.FC = () => {
  const {
    isQueueOpen,
    closeQueue,
    currentTrack,
    isPlaying,
    queue,
    queueIndex,
    playTrack,
    togglePlayPause,
    removeFromQueue,
    reorderQueue,
    clearQueue,
    playbackContext,
    autoplayEnabled,
    toggleAutoplay,
    autoplayRadioQueue,
    detectedGenre,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);
  const upcomingTracks = queue.slice(queueIndex + 1);

  return (
    <AnimatePresence>
      {isQueueOpen && (
        <motion.div
          key="metrolist-queue-modal"
          initial={{ opacity: 0, y: 24 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: 24 }}
          transition={{ type: 'spring', stiffness: 320, damping: 32 }}
          className="fixed inset-0 z-50 flex flex-col bg-black text-white select-none"
        >
          <header className="px-5 pt-4 pb-3 flex items-center justify-between border-b border-white/10 max-w-xl w-full mx-auto shrink-0">
            <div className="flex items-center gap-3">
              <button
                type="button"
                onClick={closeQueue}
                aria-label="Close Queue"
                style={{ backgroundColor: palette.tonalContainer }}
                className="h-11 w-11 rounded-full flex items-center justify-center text-white"
              >
                <ArrowLeft className="h-5 w-5" />
              </button>
              <h2 className="font-metrolist-serif text-xl font-bold tracking-tight">Queue</h2>
            </div>

            {queue.length > 1 && (
              <button
                type="button"
                onClick={clearQueue}
                className="h-10 px-4 rounded-full bg-rose-500/15 hover:bg-rose-500/25 text-rose-300 text-xs font-semibold flex items-center gap-1.5"
              >
                <Trash2 className="h-3.5 w-3.5" />
                <span>Clear</span>
              </button>
            )}
          </header>

          <div className="flex-1 overflow-y-auto px-5 py-5 max-w-xl w-full mx-auto space-y-6">
            <div className="p-3.5 rounded-2xl bg-[#121216] border border-white/10 space-y-3">
              <div className="flex items-center justify-between gap-2">
                <span className="text-xs font-semibold text-white/75 truncate">
                  {playbackContext?.type === 'album'
                    ? `Album · ${playbackContext.label}`
                    : playbackContext?.type === 'radio'
                    ? `Metrolist Automix · ${detectedGenre || 'Similar Vibes'}`
                    : playbackContext?.type === 'playlist'
                    ? `Playlist · ${playbackContext.label}`
                    : 'Playing Queue'}
                </span>
                <span className="text-xs font-mono-tabular text-white/55 shrink-0">
                  {queue.length > 0 ? `${queueIndex + 1} of ${queue.length}` : '0/0'}
                </span>
              </div>

              <div className="flex items-center justify-between gap-3 pt-2 border-t border-white/5">
                <div className="flex items-center gap-2.5 min-w-0">
                  <Radio
                    className="h-4 w-4 shrink-0"
                    style={{ color: autoplayEnabled ? palette.accentContainer : '#71717A' }}
                  />
                  <div className="min-w-0">
                    <p className="text-xs font-semibold text-white truncate">
                      Metrolist Automix Autoplay
                    </p>
                    <p className="text-[11px] text-white/55 truncate">
                      Continue seamlessly with similar tracks
                    </p>
                  </div>
                </div>

                <button
                  type="button"
                  onClick={toggleAutoplay}
                  style={
                    autoplayEnabled
                      ? { backgroundColor: palette.accentContainer, color: palette.onAccentContent }
                      : undefined
                  }
                  className={`h-8 px-3.5 rounded-full text-xs font-bold shrink-0 ${
                    autoplayEnabled ? '' : 'bg-white/10 text-white/60'
                  }`}
                >
                  {autoplayEnabled ? 'ON' : 'OFF'}
                </button>
              </div>
            </div>

            {currentTrack && (
              <div>
                <h3 className="text-xs font-semibold uppercase tracking-wider text-white/55 mb-2.5">
                  Now Playing
                </h3>
                <div
                  style={{ backgroundColor: palette.tonalContainer }}
                  className="p-3 rounded-2xl border border-white/15 flex items-center justify-between gap-3"
                >
                  <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                    <div className="relative shrink-0">
                      <MusicArtwork
                        src={currentTrack.coverUrl}
                        alt={currentTrack.title}
                        variant="square"
                        className="h-12 w-12 rounded-xl"
                      />
                      {isPlaying && (
                        <div className="absolute inset-0 bg-black/50 rounded-xl flex items-center justify-center">
                          <EqualizerBars active color={palette.accentContainer} />
                        </div>
                      )}
                    </div>
                    <div className="min-w-0 flex-1 overflow-hidden">
                      <h4 className="font-metrolist-serif text-sm font-bold text-white truncate">
                        {currentTrack.title}
                      </h4>
                      <p className="text-xs text-white/70 truncate mt-0.5">{currentTrack.artist}</p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={togglePlayPause}
                    style={{
                      backgroundColor: palette.accentContainer,
                      color: palette.onAccentContent,
                    }}
                    className="h-10 w-10 rounded-full flex items-center justify-center shrink-0"
                  >
                    {isPlaying ? (
                      <Pause className="h-4.5 w-4.5 fill-current" />
                    ) : (
                      <Play className="h-4.5 w-4.5 fill-current translate-x-[1px]" />
                    )}
                  </button>
                </div>
              </div>
            )}

            <div>
              <h3 className="text-xs font-semibold uppercase tracking-wider text-white/55 mb-2.5 tabular-nums">
                Up Next ({upcomingTracks.length})
              </h3>

              {upcomingTracks.length > 0 ? (
                <div className="space-y-1.5">
                  {upcomingTracks.map((track, i) => {
                    const actualIdx = queueIndex + 1 + i;
                    return (
                      <div
                        key={`${track.id}-${actualIdx}`}
                        className="p-2.5 rounded-2xl bg-[#121216] hover:bg-[#191920] flex items-center justify-between gap-3"
                      >
                        <div
                          onClick={() => playTrack(track, queue)}
                          className="flex items-center gap-3 min-w-0 flex-1 cursor-pointer overflow-hidden"
                        >
                          <span className="text-xs font-mono-tabular text-white/45 w-5 text-center shrink-0">
                            {i + 1}
                          </span>
                          <MusicArtwork
                            src={track.coverUrl}
                            alt={track.title}
                            variant="square"
                            className="h-11 w-11 rounded-xl shrink-0"
                          />
                          <div className="min-w-0 flex-1 overflow-hidden">
                            <h4 className="text-sm font-semibold text-white truncate">
                              {track.title}
                            </h4>
                            <p className="text-xs text-white/55 truncate">{track.artist}</p>
                          </div>
                        </div>

                        <div className="flex items-center gap-1 shrink-0">
                          {i > 0 && (
                            <button
                              type="button"
                              onClick={() => reorderQueue(actualIdx, actualIdx - 1)}
                              aria-label="Move Up"
                              className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/65"
                            >
                              <ArrowUp className="h-4 w-4" />
                            </button>
                          )}
                          {i < upcomingTracks.length - 1 && (
                            <button
                              type="button"
                              onClick={() => reorderQueue(actualIdx, actualIdx + 1)}
                              aria-label="Move Down"
                              className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-white/65"
                            >
                              <ArrowDown className="h-4 w-4" />
                            </button>
                          )}
                          <button
                            type="button"
                            onClick={() => removeFromQueue(actualIdx)}
                            aria-label="Remove"
                            className="h-9 w-9 rounded-full hover:bg-rose-500/20 text-white/60 hover:text-rose-400 flex items-center justify-center"
                          >
                            <X className="h-4 w-4" />
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              ) : (
                <div className="p-8 rounded-3xl bg-[#121216] text-center flex flex-col items-center text-white/55">
                  <Music className="h-9 w-9 text-white/30 mb-2" />
                  <p className="text-sm font-medium text-white">No more tracks in queue</p>
                </div>
              )}
            </div>

            {autoplayEnabled && autoplayRadioQueue.length > 0 && (
              <div className="space-y-2.5 pt-2 border-t border-white/10">
                <h3 className="text-xs font-semibold uppercase tracking-wider text-white/65">
                  Automix Up Next · {detectedGenre || 'Similar Vibes'}
                </h3>
                <div className="space-y-1.5">
                  {autoplayRadioQueue.slice(0, 6).map((track, i) => (
                    <div
                      key={`radio-${track.id}-${i}`}
                      onClick={() =>
                        playTrack(track, undefined, {
                          type: 'radio',
                          label: detectedGenre || 'Metrolist Automix',
                        })
                      }
                      className="p-2.5 rounded-2xl bg-[#121216] hover:bg-[#191920] flex items-center justify-between gap-3 cursor-pointer"
                    >
                      <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                        <MusicArtwork
                          src={track.coverUrl}
                          alt={track.title}
                          variant="square"
                          className="h-10 w-10 rounded-xl shrink-0"
                        />
                        <div className="min-w-0 flex-1 overflow-hidden">
                          <h4 className="text-xs font-semibold text-white truncate">{track.title}</h4>
                          <p className="text-[11px] text-white/55 truncate">{track.artist}</p>
                        </div>
                      </div>
                      <Play className="h-3.5 w-3.5 text-white/60 shrink-0" />
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
