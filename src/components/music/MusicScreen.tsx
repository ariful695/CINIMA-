import React from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  Home,
  Search,
  Library,
  History,
  ListMusic,
  SlidersHorizontal,
  Bluetooth,
  Speaker,
  MessageSquareText,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { useMetrolistPalette } from '../../utils/metrolistPalette';
import { MusicHomeScreen } from './MusicHomeScreen';
import { MusicSearchScreen } from './MusicSearchScreen';
import { MusicLibraryScreen } from './MusicLibraryScreen';
import { MusicPlaylistScreen } from './MusicPlaylistScreen';
import { MusicArtistScreen } from './MusicArtistScreen';

export const MusicScreen: React.FC = () => {
  const {
    activeMusicView,
    setActiveMusicView,
    openPlaylistView,
    openQueue,
    openLyrics,
    openQualityModal,
    currentTrack,
    externalAudioConnected,
    activeAudioOutput,
    audioOutputNotice,
    isPlayerOpen,
    isLyricsOpen,
    isQueueOpen,
    isQualityModalOpen,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);

  const isHomeTab =
    activeMusicView === 'home' ||
    activeMusicView === 'playlist' ||
    activeMusicView === 'artist';
  const isSearchTab = activeMusicView === 'search';
  const isLibraryTab = activeMusicView === 'library';

  const anyModalOpen =
    isPlayerOpen || isLyricsOpen || isQueueOpen || isQualityModalOpen;

  const handleOpenHistory = () => {
    const historyTracks = musicService.getHistory();
    openPlaylistView({
      id: 'history-songs',
      title: 'Listening History',
      creator: 'Metrolist',
      description: 'Recently played songs in order.',
      coverUrl: historyTracks[0]?.coverUrl || '',
      trackCount: historyTracks.length,
      tracks: historyTracks,
    });
  };

  return (
    <div className="relative min-h-screen bg-black text-white pb-36 select-none [tap-highlight-color:transparent]">
      {/* Sleek Pure-Black Metrolist Sticky Header + Borderless 3-Tab Navigation */}
      <header className="sticky top-0 z-20 bg-black/95 px-4 sm:px-6 pt-3 pb-2.5">
        <div className="max-w-7xl mx-auto flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2.5">
          {/* Top Row (Mobile) / Left+Right (Desktop): Editorial Serif Brand + Action Icons */}
          <div className="flex items-center justify-between gap-3 sm:contents">
            <button
              type="button"
              onClick={() => setActiveMusicView('home')}
              className="font-metrolist-serif text-2xl sm:text-[26px] font-bold tracking-tight text-white whitespace-nowrap outline-none sm:order-1"
            >
              Metrolist
            </button>

            <div className="flex items-center gap-1.5 shrink-0 sm:order-3">
              <button
                type="button"
                onClick={handleOpenHistory}
                aria-label="Listening history"
                title="History"
                className="h-10 w-10 rounded-full bg-[#141418] hover:bg-[#1E1E24] flex items-center justify-center text-white/85 transition-colors outline-none"
              >
                <History className="h-[18px] w-[18px]" />
              </button>

              <button
                type="button"
                onClick={openQueue}
                aria-label="Open queue"
                title="Queue"
                className="h-10 w-10 rounded-full bg-[#141418] hover:bg-[#1E1E24] flex items-center justify-center text-white/85 transition-colors outline-none"
              >
                <ListMusic className="h-[18px] w-[18px]" />
              </button>

              <button
                type="button"
                onClick={openQualityModal}
                aria-label={
                  externalAudioConnected
                    ? `Connected: ${activeAudioOutput.label}`
                    : 'Audio output and quality'
                }
                title={
                  externalAudioConnected
                    ? `Connected: ${activeAudioOutput.label}`
                    : 'Audio Output & Quality'
                }
                style={
                  externalAudioConnected
                    ? {
                        backgroundColor: palette.accentContainer,
                        color: palette.onAccentContent,
                      }
                    : undefined
                }
                className={`relative h-10 w-10 rounded-full flex items-center justify-center transition-colors outline-none ${
                  externalAudioConnected
                    ? ''
                    : 'bg-[#141418] hover:bg-[#1E1E24] text-white/85'
                }`}
              >
                {externalAudioConnected ? (
                  activeAudioOutput.category === 'bluetooth' ? (
                    <Bluetooth className="h-[18px] w-[18px]" />
                  ) : (
                    <Speaker className="h-[18px] w-[18px]" />
                  )
                ) : (
                  <SlidersHorizontal className="h-[18px] w-[18px]" />
                )}
              </button>
            </div>
          </div>

          {/* Borderless Material 3 Expressive 3-Tab Pills: Home | Search | Library */}
          <nav
            aria-label="Music navigation"
            className="grid grid-cols-3 sm:flex sm:items-center gap-2 sm:order-2"
          >
            {(
              [
                { id: 'home', label: 'Home', icon: Home, active: isHomeTab },
                { id: 'search', label: 'Search', icon: Search, active: isSearchTab },
                { id: 'library', label: 'Library', icon: Library, active: isLibraryTab },
              ] as const
            ).map((tab) => {
              const Icon = tab.icon;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setActiveMusicView(tab.id)}
                  style={
                    tab.active
                      ? {
                          backgroundColor: palette.accentContainer,
                          color: palette.onAccentContent,
                        }
                      : undefined
                  }
                  className={`h-9 sm:h-10 px-4 rounded-full text-xs sm:text-sm font-semibold flex items-center justify-center gap-2 transition-colors whitespace-nowrap outline-none ${
                    tab.active
                      ? 'shadow-sm'
                      : 'bg-[#141418] text-white/75 hover:bg-[#1E1E24] hover:text-white'
                  }`}
                >
                  <Icon className="h-4 w-4 shrink-0" />
                  <span>{tab.label}</span>
                </button>
              );
            })}
          </nav>
        </div>
      </header>

      {/* Audio Output Notice Banner */}
      <AnimatePresence>
        {audioOutputNotice && (
          <motion.div
            initial={{ opacity: 0, y: -8 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -8 }}
            style={{
              backgroundColor: palette.accentContainer,
              color: palette.onAccentContent,
            }}
            className="fixed top-24 left-1/2 -translate-x-1/2 z-30 px-4 py-2 rounded-full text-xs font-bold shadow-xl whitespace-nowrap"
          >
            {audioOutputNotice}
          </motion.div>
        )}
      </AnimatePresence>

      {/* Active Metrolist Screen */}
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

      {/* Floating Lyrics FAB anchored cleanly above Mini Player (Matches Android Metrolist) */}
      <AnimatePresence>
        {currentTrack && !anyModalOpen && (
          <motion.button
            initial={{ scale: 0.8, opacity: 0 }}
            animate={{ scale: 1, opacity: 1 }}
            exit={{ scale: 0.8, opacity: 0 }}
            whileTap={{ scale: 0.9 }}
            type="button"
            onClick={openLyrics}
            aria-label="Open Lyrics"
            title="Lyrics"
            style={{
              backgroundColor: palette.tonalContainer,
              color: palette.onTonalContent,
            }}
            className="fixed bottom-[144px] lg:bottom-[86px] right-4 lg:right-8 z-30 h-[52px] w-[52px] rounded-2xl border border-white/15 shadow-[0_10px_28px_rgba(0,0,0,0.85)] flex items-center justify-center transition-colors outline-none"
          >
            <MessageSquareText className="h-5 w-5" />
          </motion.button>
        )}
      </AnimatePresence>
    </div>
  );
};
