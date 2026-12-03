import React from 'react';
import { motion, AnimatePresence } from 'motion/react';
import { ArrowLeft, Trash2, Play, Pause, ArrowUp, ArrowDown, Music, X } from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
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
  } = useMusic();

  const upcomingTracks = queue.slice(queueIndex + 1);

  return (
    <AnimatePresence>
      {isQueueOpen && (
        <motion.div
          key="rhythm-queue-modal"
          initial={{ opacity: 0, y: 24 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: 24 }}
          transition={{ type: 'spring', stiffness: 320, damping: 32 }}
          className="fixed inset-0 z-50 flex flex-col bg-[#100E14] text-white"
        >
          {/* Top Header */}
          <header className="px-5 pt-4 pb-3 flex items-center justify-between border-b border-white/10 max-w-xl w-full mx-auto shrink-0">
            <div className="flex items-center gap-3">
              <motion.button
                whileTap={{ scale: 0.9 }}
                type="button"
                onClick={closeQueue}
                aria-label="Close Queue"
                className="h-11 w-11 rounded-full bg-[#24212B] hover:bg-[#312D3A] flex items-center justify-center text-white transition-colors"
              >
                <ArrowLeft className="h-5 w-5" />
              </motion.button>
              <h2 className="font-display text-lg font-semibold tracking-tight">Playing Queue</h2>
            </div>

            {queue.length > 1 && (
              <motion.button
                whileTap={{ scale: 0.94 }}
                type="button"
                onClick={clearQueue}
                className="h-10 px-4 rounded-full bg-rose-500/15 hover:bg-rose-500/25 text-rose-300 text-xs font-semibold flex items-center gap-1.5 transition-colors"
              >
                <Trash2 className="h-3.5 w-3.5" />
                <span>Clear</span>
              </motion.button>
            )}
          </header>

          {/* Content Area */}
          <div className="flex-1 overflow-y-auto px-5 py-5 max-w-xl w-full mx-auto space-y-6">
            {/* Now Playing */}
            <div>
              <h3 className="text-xs font-bold uppercase tracking-wider text-[#C9BEFF] mb-3">
                Now Playing
              </h3>

              {currentTrack ? (
                <div className="p-3.5 rounded-2xl bg-[#2A243D] ring-1 ring-[#C9BEFF]/30 flex items-center justify-between gap-3 shadow-lg">
                  <div className="flex items-center gap-3.5 min-w-0">
                    <div className="relative h-12 w-12 shrink-0">
                      <MusicArtwork
                        src={currentTrack.coverUrl}
                        alt={currentTrack.title}
                        variant="scallop"
                        className="h-12 w-12"
                      />
                      {isPlaying && (
                        <div className="absolute inset-0 bg-black/45 rounded-full flex items-center justify-center">
                          <EqualizerBars active />
                        </div>
                      )}
                    </div>

                    <div className="min-w-0">
                      <h4 className="text-sm font-bold text-white truncate">
                        {currentTrack.title}
                      </h4>
                      <p className="text-xs text-[#DFD7FF]/80 truncate mt-0.5">
                        {currentTrack.artist}
                      </p>
                    </div>
                  </div>

                  <motion.button
                    whileHover={{ scale: 1.07 }}
                    whileTap={{ scale: 0.88 }}
                    animate={{ borderRadius: isPlaying ? '14px' : '999px' }}
                    transition={{ type: 'spring', stiffness: 400, damping: 22 }}
                    type="button"
                    onClick={togglePlayPause}
                    aria-label={isPlaying ? 'Pause' : 'Play'}
                    className="h-11 w-11 bg-[#5842B8] hover:bg-[#664FD0] text-white flex items-center justify-center shrink-0 shadow transition-colors overflow-hidden"
                  >
                    <AnimatePresence mode="wait" initial={false}>
                      <motion.span
                        key={isPlaying ? 'pause' : 'play'}
                        initial={{ scale: 0.55, opacity: 0, rotate: -20 }}
                        animate={{ scale: 1, opacity: 1, rotate: 0 }}
                        exit={{ scale: 0.55, opacity: 0, rotate: 20 }}
                        transition={{ duration: 0.14 }}
                        className="flex items-center justify-center"
                      >
                        {isPlaying ? (
                          <Pause className="h-4.5 w-4.5 fill-current" />
                        ) : (
                          <Play className="h-4.5 w-4.5 fill-current translate-x-0.5" />
                        )}
                      </motion.span>
                    </AnimatePresence>
                  </motion.button>
                </div>
              ) : (
                <div className="p-4 rounded-2xl bg-[#1D1B22] text-center text-sm text-slate-400">
                  No track currently playing.
                </div>
              )}
            </div>

            {/* Next Up */}
            <div>
              <h3 className="text-xs font-bold uppercase tracking-wider text-slate-400 mb-3 tabular-nums">
                Up Next ({upcomingTracks.length})
              </h3>

              {upcomingTracks.length > 0 ? (
                <div className="space-y-2.5">
                  {upcomingTracks.map((track, i) => {
                    const actualQueueIndex = queueIndex + 1 + i;
                    return (
                      <motion.div
                        key={`${track.id}-${actualQueueIndex}`}
                        initial={{ opacity: 0, y: 6 }}
                        animate={{ opacity: 1, y: 0 }}
                        transition={{ delay: Math.min(i * 0.02, 0.2) }}
                        className="p-3 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] flex items-center justify-between gap-3 group transition-colors"
                      >
                        <div
                          className="flex items-center gap-3 min-w-0 flex-1 cursor-pointer"
                          onClick={() => playTrack(track, queue)}
                        >
                          <span className="text-xs font-mono-tabular text-slate-500 w-5 text-center shrink-0">
                            {i + 1}
                          </span>

                          <MusicArtwork
                            src={track.coverUrl}
                            alt={track.title}
                            variant="scallop"
                            className="h-11 w-11 shrink-0"
                          />

                          <div className="min-w-0">
                            <h4 className="text-sm font-semibold text-white truncate group-hover:text-[#DFD7FF] transition-colors">
                              {track.title}
                            </h4>
                            <p className="text-xs text-slate-400 truncate mt-0.5">{track.artist}</p>
                          </div>
                        </div>

                        <div className="flex items-center gap-1 shrink-0">
                          {i > 0 && (
                            <button
                              type="button"
                              onClick={() => reorderQueue(actualQueueIndex, actualQueueIndex - 1)}
                              aria-label="Move Up"
                              className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-slate-400 hover:text-white"
                            >
                              <ArrowUp className="h-4 w-4" />
                            </button>
                          )}

                          {i < upcomingTracks.length - 1 && (
                            <button
                              type="button"
                              onClick={() => reorderQueue(actualQueueIndex, actualQueueIndex + 1)}
                              aria-label="Move Down"
                              className="h-9 w-9 rounded-full hover:bg-white/10 flex items-center justify-center text-slate-400 hover:text-white"
                            >
                              <ArrowDown className="h-4 w-4" />
                            </button>
                          )}

                          <button
                            type="button"
                            onClick={() => removeFromQueue(actualQueueIndex)}
                            aria-label="Remove from Queue"
                            className="h-9 w-9 rounded-full hover:bg-rose-500/20 text-slate-400 hover:text-rose-400 flex items-center justify-center transition-colors"
                          >
                            <X className="h-4 w-4" />
                          </button>
                        </div>
                      </motion.div>
                    );
                  })}
                </div>
              ) : (
                <div className="p-8 rounded-3xl bg-[#1D1B22] text-center flex flex-col items-center justify-center text-slate-400">
                  <Music className="h-10 w-10 text-slate-600 mb-2 stroke-[1.5]" />
                  <p className="text-sm font-medium text-white">No more tracks in queue</p>
                  <p className="text-xs text-slate-400 mt-1">
                    Pick tracks from Home, Search, or Playlists
                  </p>
                </div>
              )}
            </div>
          </div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
