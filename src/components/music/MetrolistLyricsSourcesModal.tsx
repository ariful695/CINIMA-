import React from 'react';
import { motion, AnimatePresence } from 'motion/react';
import { ArrowLeft, GripVertical, Check, Sparkles } from 'lucide-react';
import { MetrolistPalette } from '../../utils/metrolistPalette';
import { LyricsProviderSource } from '../../types/music';

export interface LyricsProviderInfo {
  id: LyricsProviderSource;
  title: string;
  description: string;
  hasWordSync: boolean;
}

export const METROLIST_LYRICS_SOURCES: LyricsProviderInfo[] = [
  {
    id: 'Paxsenix',
    title: 'Primary Syllable',
    description: 'Precision syllable-by-syllable timing with backing vocals',
    hasWordSync: true,
  },
  {
    id: 'BetterLyrics',
    title: 'Studio Word Sync',
    description: 'Word-synced timing with smooth highlights & background cues',
    hasWordSync: true,
  },
  {
    id: 'Unison',
    title: 'Alternate Word Sync',
    description: 'Backup word-level synchronized lyrics mirror',
    hasWordSync: true,
  },
  {
    id: 'LyricsPlus',
    title: 'Multi-Mirror Sync',
    description: 'Balanced word and line sync across rotating mirrors',
    hasWordSync: true,
  },
  {
    id: 'LrcLib',
    title: 'Community Line Sync',
    description: 'Duration-matched line-synced and plain lyrics',
    hasWordSync: false,
  },
  {
    id: 'KuGou',
    title: 'Global LRC',
    description: 'Wide-catalog line-synced lyrics backup',
    hasWordSync: false,
  },
  {
    id: 'YouTube Music',
    title: 'Audio Captions',
    description: 'Track captions fallback when synced lyrics are unavailable',
    hasWordSync: false,
  },
];

interface MetrolistLyricsSourcesModalProps {
  isOpen: boolean;
  onClose: () => void;
  palette: MetrolistPalette;
  currentProvider?: LyricsProviderSource;
  onSelectProvider: (provider: LyricsProviderSource) => void;
}

export const MetrolistLyricsSourcesModal: React.FC<MetrolistLyricsSourcesModalProps> = ({
  isOpen,
  onClose,
  palette,
  currentProvider,
  onSelectProvider,
}) => {
  return (
    <AnimatePresence>
      {isOpen && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          className="fixed inset-0 z-50 flex flex-col bg-black text-white select-none overflow-hidden"
          style={{
            background: `linear-gradient(180deg, ${palette.gradientTop} 0%, #0c0c0e 40%, #000000 100%)`,
          }}
        >
          {/* Header matching Metrolist "Manual lyrics sources" */}
          <header className="px-4 py-3.5 flex items-center gap-3 border-b border-white/8 shrink-0">
            <button
              type="button"
              onClick={onClose}
              aria-label="Back to lyrics"
              className="h-10 w-10 rounded-full flex items-center justify-center text-white/90 active:scale-95 transition-transform"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div className="flex-1 min-w-0">
              <h1 className="font-metrolist-serif text-lg font-bold text-white tracking-tight">
                Lyrics sources
              </h1>
              <p className="text-xs text-white/50 truncate">
                Choose automatic quality order or select a source
              </p>
            </div>
          </header>

          {/* Provider List */}
          <div className="flex-1 overflow-y-auto px-4 py-3 divide-y divide-white/6 max-w-xl w-full mx-auto no-scrollbar">
            {METROLIST_LYRICS_SOURCES.map((source) => {
              const isSelected = currentProvider === source.id;

              return (
                <div
                  key={source.id}
                  onClick={() => {
                    onSelectProvider(source.id);
                  }}
                  className="py-4.5 flex items-start gap-3.5 cursor-pointer hover:bg-white/[0.03] px-2 rounded-2xl transition-colors active:scale-[0.99]"
                >
                  {/* Grip Icon */}
                  <div className="pt-1 text-white/30 shrink-0">
                    <GripVertical className="h-5 w-5" />
                  </div>

                  {/* Title & Description */}
                  <div className="flex-1 min-w-0 space-y-1">
                    <div className="flex items-center gap-2">
                      <span className="font-metrolist-serif text-base font-bold text-white">
                        {source.title}
                      </span>
                      {source.hasWordSync && (
                        <span
                          style={{
                            backgroundColor: palette.tonalContainer,
                            color: palette.onTonalContent,
                          }}
                          className="px-2 py-0.5 rounded-full text-[10px] font-semibold tracking-wide flex items-center gap-1"
                        >
                          <Sparkles className="h-2.5 w-2.5" />
                          Word Sync
                        </span>
                      )}
                    </div>
                    <p className="text-xs text-white/60 leading-relaxed">
                      {source.description}
                    </p>
                  </div>

                  {/* Material Switch Toggle (Metrolist styling) */}
                  <div className="pt-1 shrink-0">
                    <div
                      style={{
                        backgroundColor: isSelected
                          ? palette.accentContainer
                          : palette.pillSwitchTrack,
                      }}
                      className="w-13 h-7.5 rounded-full p-1 flex items-center transition-colors shadow-inner"
                    >
                      <motion.div
                        layout
                        transition={{ type: 'spring', stiffness: 500, damping: 30 }}
                        style={{
                          backgroundColor: isSelected
                            ? palette.onAccentContent
                            : '#7A7A85',
                          marginLeft: isSelected ? 'auto' : '0',
                        }}
                        className="w-5.5 h-5.5 rounded-full flex items-center justify-center shadow-md"
                      >
                        {isSelected && (
                          <Check
                            className="h-3.5 w-3.5"
                            style={{ color: palette.accentContainer }}
                          />
                        )}
                      </motion.div>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>

          {/* Footer Info */}
          <footer className="px-6 py-4 border-t border-white/8 text-center text-xs text-white/45 max-w-xl w-full mx-auto">
            Automatically picks the highest-precision match: Syllable &gt; Word &gt; Line &gt; Plain.
          </footer>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
