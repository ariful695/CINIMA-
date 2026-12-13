import React from 'react';
import { motion, AnimatePresence } from 'motion/react';
import {
  X,
  Check,
  Disc3,
  Zap,
  ShieldCheck,
  Bluetooth,
  Speaker,
  Headphones,
  RefreshCw,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { AudioOutputCategory, MusicQuality } from '../../types/music';
import { useMetrolistPalette } from '../../utils/metrolistPalette';

function OutputIcon({
  category,
  className = 'h-5 w-5',
}: {
  category: AudioOutputCategory;
  className?: string;
}) {
  if (category === 'bluetooth') return <Bluetooth className={className} />;
  if (category === 'wired') return <Headphones className={className} />;
  return <Speaker className={className} />;
}

export const MusicQualityModal: React.FC = () => {
  const {
    currentTrack,
    isQualityModalOpen,
    closeQualityModal,
    audioQuality,
    setQuality,
    audioOutputs,
    activeAudioOutput,
    canWebBluetooth,
    labelsHidden,
    scanningAudioOutputs,
    audioOutputNotice,
    refreshAudioOutputs,
    selectAudioOutputDevice,
    pairBluetoothAudio,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);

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
      description: 'Maximum acoustic fidelity and studio mastering clarity.',
      icon: Disc3,
    },
    {
      id: '160',
      title: 'Balanced High',
      bitrate: '160 kbps AAC',
      description: 'Crisp audio with balanced mobile data usage.',
      icon: ShieldCheck,
    },
    {
      id: '96',
      title: 'Data Saver',
      bitrate: '96 kbps AAC',
      description: 'Reliable playback on low-bandwidth connections.',
      icon: Zap,
    },
  ];

  return (
    <AnimatePresence>
      {isQualityModalOpen && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          onClick={closeQualityModal}
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center p-0 sm:p-4 bg-black/80"
        >
          <motion.div
            initial={{ opacity: 0, y: 36 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 36 }}
            transition={{ type: 'spring', stiffness: 330, damping: 32 }}
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-md max-h-[86vh] overflow-y-auto rounded-t-[28px] sm:rounded-[28px] bg-[#121216] border border-white/10 shadow-2xl p-5 text-white space-y-5"
          >
            <div className="flex items-center justify-between pb-3.5 border-b border-white/10">
              <div>
                <h3 className="font-metrolist-serif text-lg font-bold tracking-tight">
                  Audio Output & Quality
                </h3>
                <p className="text-xs text-white/55 mt-0.5">
                  Select speakers, Bluetooth audio, and bitrate
                </p>
              </div>
              <button
                type="button"
                onClick={closeQualityModal}
                aria-label="Close"
                className="h-10 w-10 rounded-full bg-[#1C1C22] hover:bg-[#272730] flex items-center justify-center text-white"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <section className="space-y-3">
              <div className="flex items-center justify-between gap-2">
                <span className="text-xs font-semibold uppercase tracking-wider text-white/60">
                  Audio Output Devices
                </span>
                <div className="flex items-center gap-1.5 shrink-0">
                  <button
                    type="button"
                    onClick={() => void refreshAudioOutputs(true)}
                    disabled={scanningAudioOutputs}
                    style={{
                      backgroundColor: palette.accentContainer,
                      color: palette.onAccentContent,
                    }}
                    className="h-9 px-3.5 rounded-full disabled:opacity-60 text-xs font-bold flex items-center gap-1.5"
                  >
                    <RefreshCw
                      className={`h-3.5 w-3.5 ${scanningAudioOutputs ? 'animate-spin' : ''}`}
                    />
                    <span>{scanningAudioOutputs ? 'Scanning...' : 'Detect'}</span>
                  </button>

                  {canWebBluetooth && (
                    <button
                      type="button"
                      onClick={() => void pairBluetoothAudio()}
                      disabled={scanningAudioOutputs}
                      style={{ backgroundColor: palette.tonalContainer }}
                      className="h-9 px-3 rounded-full text-white text-xs font-semibold flex items-center gap-1.5"
                    >
                      <Bluetooth className="h-3.5 w-3.5" />
                      <span>Pair</span>
                    </button>
                  )}
                </div>
              </div>

              {audioOutputNotice && (
                <div className="px-3.5 py-2 rounded-xl bg-white/10 text-xs text-white font-medium">
                  {audioOutputNotice}
                </div>
              )}

              {labelsHidden && (
                <p className="text-[11px] text-white/55 leading-relaxed">
                  Tap Detect to list browser audio devices and Bluetooth speaker names.
                </p>
              )}

              <div className="space-y-2">
                {audioOutputs.map((dev, idx) => {
                  const isActive =
                    activeAudioOutput.deviceId === dev.deviceId &&
                    activeAudioOutput.label === dev.label;

                  return (
                    <button
                      key={`${dev.deviceId}-${dev.label}-${idx}`}
                      type="button"
                      onClick={() => void selectAudioOutputDevice(dev.deviceId)}
                      style={isActive ? { backgroundColor: palette.tonalContainer } : undefined}
                      className={`w-full text-left p-3 rounded-2xl flex items-center justify-between gap-3 transition-colors ${
                        isActive ? 'border border-white/20' : 'bg-[#191920] hover:bg-[#22222B]'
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
                          <OutputIcon category={dev.category} className="h-4.5 w-4.5" />
                        </div>
                        <div className="min-w-0">
                          <span className="text-sm font-semibold text-white truncate block">
                            {dev.label}
                          </span>
                          <p className="text-xs text-white/55 capitalize truncate">{dev.category}</p>
                        </div>
                      </div>
                      {isActive && <Check className="h-4 w-4 text-white shrink-0" />}
                    </button>
                  );
                })}
              </div>
            </section>

            <section className="space-y-2.5 pt-2 border-t border-white/10">
              <h4 className="text-xs font-semibold uppercase tracking-wider text-white/60">
                Streaming Bitrate
              </h4>
              {qualities.map((q) => {
                const active = audioQuality === q.id;
                const Icon = q.icon;
                return (
                  <button
                    key={q.id}
                    type="button"
                    onClick={() => {
                      setQuality(q.id);
                      closeQualityModal();
                    }}
                    style={active ? { backgroundColor: palette.tonalContainer } : undefined}
                    className={`w-full text-left p-3.5 rounded-2xl flex items-center justify-between gap-3 transition-colors ${
                      active ? 'border border-white/20' : 'bg-[#191920] hover:bg-[#22222B]'
                    }`}
                  >
                    <div className="flex items-start gap-3 min-w-0">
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
                        <span className="font-semibold text-sm text-white block truncate">
                          {q.title}
                        </span>
                        <div className="text-xs font-mono-tabular text-white/70 mt-0.5">
                          {q.bitrate}
                        </div>
                        <p className="text-xs text-white/55 mt-1 line-clamp-1">{q.description}</p>
                      </div>
                    </div>
                    {active && <Check className="h-4 w-4 text-white shrink-0" />}
                  </button>
                );
              })}
            </section>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
