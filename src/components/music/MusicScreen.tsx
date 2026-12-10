import React from 'react';
import { motion, AnimatePresence } from 'motion/react';
import { Home, Search, Library, ListMusic, SlidersHorizontal, Bluetooth, Speaker } from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { MusicHomeScreen } from './MusicHomeScreen';
import { MusicSearchScreen } from './MusicSearchScreen';
import { MusicLibraryScreen } from './MusicLibraryScreen';
import { MusicPlaylistScreen } from './MusicPlaylistScreen';
import { MusicArtistScreen } from './MusicArtistScreen';

export const MusicScreen: React.FC = () => {
  const {
    activeMusicView,
    setActiveMusicView,
    openQueue,
    openQualityModal,
    externalAudioConnected,
    activeAudioOutput,
    audioOutputNotice,
  } = useMusic();

  const isHomeTab =
    activeMusicView === 'home' ||
    activeMusicView === 'playlist' ||
    activeMusicView === 'artist';
  const isLibraryTab = activeMusicView === 'library';
  const isSearchTab = activeMusicView === 'search';

  return (
    <div className="relative min-h-screen bg-[#100E14] pb-32">
      {/* Sticky Top Rhythm Navigation Bar (Slightly Zoomed & Always Accessible Without Bottom Overlap) */}
      <header className="sticky top-0 z-20 bg-[#100E14]/96 border-b border-white/[0.06] px-3.5 sm:px-6 py-3">
        <div className="max-w-7xl mx-auto flex items-center justify-between gap-2">
          {/* Left: Enlarged / Zoomed Rhythm Navigation Capsule + Search Button */}
          <div className="flex items-center gap-2 sm:gap-3 origin-left scale-[1.03] sm:scale-[1.06]">
            <div className="flex items-center gap-1 p-1 rounded-full bg-[#1C1A22] border border-white/10 shadow-lg">
              <button
                type="button"
                onClick={() => setActiveMusicView('home')}
                aria-label="Rhythm Home"
                className={`relative h-11 px-4 sm:px-5 rounded-full text-sm font-semibold flex items-center gap-1.5 sm:gap-2 transition-colors whitespace-nowrap ${
                  isHomeTab ? 'text-white' : 'text-slate-300 hover:text-white'
                }`}
              >
                {isHomeTab && (
                  <motion.span
                    layoutId="rhythm-topnav-pill"
                    transition={{ type: 'spring', stiffness: 360, damping: 28 }}
                    className="absolute inset-0 rounded-full bg-[#5842B8] shadow-md"
                  />
                )}
                <Home className="relative z-10 h-4.5 w-4.5" />
                <span className="relative z-10">Home</span>
              </button>

              <button
                type="button"
                onClick={() => setActiveMusicView('library')}
                aria-label="Rhythm Library"
                className={`relative h-11 px-4 sm:px-5 rounded-full text-sm font-semibold flex items-center gap-1.5 sm:gap-2 transition-colors whitespace-nowrap ${
                  isLibraryTab ? 'text-white' : 'text-slate-300 hover:text-white'
                }`}
              >
                {isLibraryTab && (
                  <motion.span
                    layoutId="rhythm-topnav-pill"
                    transition={{ type: 'spring', stiffness: 360, damping: 28 }}
                    className="absolute inset-0 rounded-full bg-[#5842B8] shadow-md"
                  />
                )}
                <Library className="relative z-10 h-4.5 w-4.5" />
                <span className="relative z-10">Library</span>
              </button>
            </div>

            {/* Slightly Zoomed Circular Search Button */}
            <motion.button
              whileHover={{ scale: 1.07 }}
              whileTap={{ scale: 0.9 }}
              transition={{ type: 'spring', stiffness: 420, damping: 18 }}
              type="button"
              onClick={() => setActiveMusicView('search')}
              aria-label="Search Rhythm Music"
              className={`h-12 w-12 rounded-full flex items-center justify-center shadow-lg transition-colors shrink-0 ${
                isSearchTab
                  ? 'bg-[#5842B8] text-white ring-2 ring-[#DFD7FF]/60'
                  : 'bg-[#DFD7FF] hover:bg-[#ECE6FF] text-[#1C1538]'
              }`}
            >
              <Search className="h-5 w-5 stroke-[2.2]" />
            </motion.button>
          </div>

          {/* Right: Queue & Quality Quick Actions */}
          <div className="flex items-center gap-1.5 sm:gap-2 shrink-0">
            <motion.button
              whileHover={{ scale: 1.07 }}
              whileTap={{ scale: 0.88, rotate: 6 }}
              transition={{ type: 'spring', stiffness: 420, damping: 18 }}
              type="button"
              onClick={openQueue}
              aria-label="Open Playback Queue"
              className="h-10 w-10 sm:h-11 sm:w-11 rounded-full bg-[#24212B] hover:bg-[#312D3A] flex items-center justify-center text-slate-200 transition-colors"
            >
              <ListMusic className="h-4.5 w-4.5 sm:h-5 sm:w-5" />
            </motion.button>

            <motion.button
              whileHover={{ scale: 1.07 }}
              whileTap={{ scale: 0.88, rotate: -6 }}
              transition={{ type: 'spring', stiffness: 420, damping: 18 }}
              type="button"
              onClick={openQualityModal}
              aria-label={
                externalAudioConnected
                  ? `Connected: ${activeAudioOutput.label}`
                  : 'Sound System & Audio Quality'
              }
              title={
                externalAudioConnected
                  ? `Connected: ${activeAudioOutput.label}`
                  : 'Sound System & Audio Quality'
              }
              className={`relative h-10 w-10 sm:h-11 sm:w-11 rounded-full flex items-center justify-center transition-colors shadow-md ${
                externalAudioConnected
                  ? 'bg-[#2C621D] hover:bg-[#357524] text-[#CFF8C9]'
                  : 'bg-[#4B3D96] hover:bg-[#5B4BB0] text-[#E4DCFF]'
              }`}
            >
              {externalAudioConnected ? (
                activeAudioOutput.category === 'bluetooth' ? (
                  <Bluetooth className="h-4.5 w-4.5 sm:h-5 sm:w-5" />
                ) : (
                  <Speaker className="h-4.5 w-4.5 sm:h-5 sm:w-5" />
                )
              ) : (
                <SlidersHorizontal className="h-4.5 w-4.5 sm:h-5 sm:w-5" />
              )}
              {externalAudioConnected && (
                <span className="absolute -top-0.5 -right-0.5 h-3 w-3 rounded-full bg-[#8DE084] ring-2 ring-[#100E14]" />
              )}
            </motion.button>
          </div>
        </div>
      </header>

      {/* Real-time Sound System Connect / Disconnect Toast */}
      <AnimatePresence>
        {audioOutputNotice && (
          <motion.div
            initial={{ opacity: 0, y: -8 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -8 }}
            className="fixed top-18 left-1/2 -translate-x-1/2 z-30 px-4 py-2 rounded-full bg-[#2C621D] border border-[#8DE084]/40 text-[#E5FCE2] text-xs font-semibold shadow-xl whitespace-nowrap flex items-center gap-2"
          >
            <span className="h-2 w-2 rounded-full bg-[#8DE084]" />
            <span>{audioOutputNotice}</span>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Dynamic Screen View (instant lightweight transition, no layout wait blocking) */}
      <AnimatePresence mode="sync">
        <motion.div
          key={activeMusicView}
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          transition={{ duration: 0.14 }}
        >
          {activeMusicView === 'home' && <MusicHomeScreen />}
          {activeMusicView === 'search' && <MusicSearchScreen />}
          {activeMusicView === 'library' && <MusicLibraryScreen />}
          {activeMusicView === 'playlist' && <MusicPlaylistScreen />}
          {activeMusicView === 'artist' && <MusicArtistScreen />}
        </motion.div>
      </AnimatePresence>
    </div>
  );
};
