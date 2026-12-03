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
  Radio,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { AudioOutputCategory, MusicQuality } from '../../types/music';

function OutputIcon({ category, className = 'h-5 w-5' }: { category: AudioOutputCategory; className?: string }) {
  if (category === 'bluetooth') return <Bluetooth className={className} />;
  if (category === 'wired') return <Headphones className={className} />;
  return <Speaker className={className} />;
}

function getCategoryLabel(category: AudioOutputCategory): string {
  if (category === 'bluetooth') return 'Bluetooth Audio';
  if (category === 'external') return 'External Sound System';
  if (category === 'wired') return 'Wired Headphones';
  return 'Built-in Output';
}

export const MusicQualityModal: React.FC = () => {
  const {
    isQualityModalOpen,
    closeQualityModal,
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
  } = useMusic();

  const qualities: Array<{
    id: MusicQuality;
    title: string;
    bitrate: string;
    description: string;
    icon: React.ComponentType<{ className?: string }>;
  }> = [
    {
      id: '320',
      title: 'Studio Master',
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
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center p-0 sm:p-4 bg-black/75"
        >
          <motion.div
            initial={{ opacity: 0, y: 36 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 36 }}
            transition={{ type: 'spring', stiffness: 330, damping: 32 }}
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-md max-h-[86vh] overflow-y-auto rounded-t-[28px] sm:rounded-[28px] bg-[#1D1B22] border border-white/10 shadow-2xl p-5 text-white space-y-5"
          >
            {/* Header */}
            <div className="flex items-center justify-between pb-3.5 border-b border-white/10">
              <div>
                <h3 className="font-display text-lg font-semibold tracking-tight">
                  Sound System & Quality
                </h3>
                <p className="text-xs text-slate-400 mt-0.5">
                  Detect Bluetooth or external speakers and choose bitrate
                </p>
              </div>
              <button
                type="button"
                onClick={closeQualityModal}
                aria-label="Close"
                className="h-10 w-10 rounded-full bg-[#272430] hover:bg-[#322E3D] flex items-center justify-center text-slate-200 transition-colors"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            {/* External / Bluetooth Sound System Detection Section */}
            <section className="space-y-3">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2 min-w-0">
                  <span
                    className={`h-2.5 w-2.5 rounded-full shrink-0 ${
                      externalAudioConnected ? 'bg-[#8DE084]' : 'bg-slate-500'
                    }`}
                  />
                  <span className="text-xs font-bold uppercase tracking-wider text-[#DFD7FF] truncate">
                    {externalAudioConnected
                      ? 'External Sound Detected'
                      : 'Audio Output Devices'}
                  </span>
                </div>

                <div className="flex items-center gap-1.5 shrink-0">
                  <button
                    type="button"
                    onClick={() => void refreshAudioOutputs(true)}
                    disabled={scanningAudioOutputs}
                    className="h-9 px-3.5 rounded-full bg-[#5842B8] hover:bg-[#664FD0] disabled:opacity-60 text-white text-xs font-semibold flex items-center gap-1.5 transition-colors whitespace-nowrap"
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
                      className="h-9 px-3 rounded-full bg-[#272430] hover:bg-[#34303F] text-[#DFD7FF] text-xs font-semibold flex items-center gap-1.5 transition-colors whitespace-nowrap"
                    >
                      <Bluetooth className="h-3.5 w-3.5" />
                      <span>Pair</span>
                    </button>
                  )}
                </div>
              </div>

              {audioOutputNotice && (
                <div className="px-3.5 py-2 rounded-xl bg-[#2C621D]/45 border border-[#8DE084]/30 text-xs text-[#CFF8C9] font-medium">
                  {audioOutputNotice}
                </div>
              )}

              {labelsHidden && (
                <p className="text-[11px] text-slate-400 leading-relaxed">
                  Tap <span className="text-[#DFD7FF] font-semibold">Detect</span> to grant
                  browser audio device listing permission so Bluetooth and external speaker names
                  appear automatically.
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
                      className={`w-full text-left p-3 rounded-2xl flex items-center justify-between gap-3 transition-colors ${
                        isActive
                          ? 'bg-[#2A243D] ring-1 ring-[#C9BEFF]/50'
                          : 'bg-[#25222C] hover:bg-[#2F2B38]'
                      }`}
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div
                          className={`h-10 w-10 rounded-xl flex items-center justify-center shrink-0 ${
                            dev.isExternal
                              ? 'bg-[#2C621D] text-[#A5EB9B]'
                              : isActive
                              ? 'bg-[#5842B8] text-white'
                              : 'bg-[#322E3D] text-slate-300'
                          }`}
                        >
                          <OutputIcon category={dev.category} className="h-4.5 w-4.5" />
                        </div>
                        <div className="min-w-0">
                          <div className="flex items-center gap-2">
                            <span className="text-sm font-semibold text-white truncate">
                              {dev.label}
                            </span>
                            {dev.isExternal && (
                              <span className="text-[10px] font-semibold text-[#9BE88D] flex items-center gap-1 shrink-0">
                                <Radio className="h-3 w-3" />
                                Connected
                              </span>
                            )}
                          </div>
                          <p className="text-xs text-slate-400 truncate mt-0.5">
                            {getCategoryLabel(dev.category)}
                          </p>
                        </div>
                      </div>

                      <div
                        className={`h-5 w-5 rounded-full border flex items-center justify-center shrink-0 ${
                          isActive ? 'border-[#C9BEFF] bg-[#5842B8] text-white' : 'border-white/25'
                        }`}
                      >
                        {isActive && <Check className="h-3 w-3 stroke-[3]" />}
                      </div>
                    </button>
                  );
                })}
              </div>
            </section>

            {/* Streaming Bitrate Quality Options */}
            <section className="space-y-2.5 pt-2 border-t border-white/10">
              <h4 className="text-xs font-bold uppercase tracking-wider text-slate-400">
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
                    className={`w-full text-left p-3.5 rounded-2xl transition-[transform,background-color] duration-150 active:scale-[0.98] flex items-center justify-between gap-3 ${
                      active
                        ? 'bg-[#2A243D] ring-1 ring-[#C9BEFF]/50'
                        : 'bg-[#25222C] hover:bg-[#2F2B38]'
                    }`}
                  >
                    <div className="flex items-start gap-3 min-w-0">
                      <div
                        className={`h-11 w-11 rounded-2xl flex items-center justify-center shrink-0 ${
                          active ? 'bg-[#5842B8] text-white' : 'bg-[#322E3D] text-slate-300'
                        }`}
                      >
                        <Icon className="h-5 w-5" />
                      </div>
                      <div className="min-w-0">
                        <span className="font-semibold text-sm text-white block truncate">
                          {q.title}
                        </span>
                        <div className="text-xs font-mono-tabular text-[#DFD7FF] mt-0.5">
                          {q.bitrate}
                        </div>
                        <p className="text-xs text-slate-400 mt-1 line-clamp-1">
                          {q.description}
                        </p>
                      </div>
                    </div>

                    <div
                      className={`h-6 w-6 rounded-full border flex items-center justify-center shrink-0 ${
                        active ? 'border-[#C9BEFF] bg-[#5842B8] text-white' : 'border-white/25'
                      }`}
                    >
                      {active && <Check className="h-3.5 w-3.5 stroke-[3]" />}
                    </div>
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
