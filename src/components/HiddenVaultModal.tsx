import React, { useEffect, useRef, useState } from 'react';
import {
  Lock,
  Music,
  Pause,
  Play,
  Repeat,
  Shuffle,
  SkipBack,
  SkipForward,
  Unlock,
  X,
} from 'lucide-react';

export const HIDDEN_VAULT_PASSCODE = '120';

export interface SecretVaultTrack {
  id: string;
  title: string;
  subtitle: string;
  artist: string;
  src: string;
  durationHintSec: number;
}

export const SECRET_VAULT_TRACKS: SecretVaultTrack[] = [
  {
    id: 'vault-minur-beta',
    title: 'মিনুর বেটা',
    subtitle: 'Track 01 · Exclusive Vault Audio',
    artist: 'ariful506',
    src: '/assets/aistudio/___________c2ba5628.mp3',
    durationHintSec: 92,
  },
  {
    id: 'vault-srk-chapters',
    title: 'SRK — আজমালের তিন অধ্যায়',
    subtitle: 'Track 02 · Full Chapter Edition',
    artist: 'ariful506',
    src: '/assets/aistudio/SRK_______________________94070c0e.mp3',
    durationHintSec: 186,
  },
  {
    id: 'vault-srk-chapters-v1',
    title: 'SRK — আজমালের তিন অধ্যায় (Remix)',
    subtitle: 'Track 03 · Alternate Mix',
    artist: 'ariful506',
    src: '/assets/aistudio/SRK________________________1__79140b50.mp3',
    durationHintSec: 131,
  },
  {
    id: 'vault-ajmal-don',
    title: 'Ajmal Don',
    subtitle: 'Track 04 · Special Cut',
    artist: 'ariful506',
    src: '/assets/aistudio/Ajmal_Don_223ace2e.mp3',
    durationHintSec: 125,
  },
  {
    id: 'vault-srk-as-milk',
    title: 'Don-এর কাহিনি (SRK AS MILK)',
    subtitle: 'Track 05 · Bonus Session',
    artist: 'ariful506',
    src: '/assets/aistudio/SRK__AS_MILK__7dd067ac.mp3',
    durationHintSec: 151,
  },
];

function formatTime(sec: number): string {
  const safe = Math.max(0, Math.floor(sec));
  const m = Math.floor(safe / 60);
  const s = safe % 60;
  return `${m}:${s.toString().padStart(2, '0')}`;
}

interface HiddenVaultPasswordModalProps {
  open: boolean;
  accentHex: string;
  onClose: () => void;
  onUnlocked: () => void;
}

export const HiddenVaultPasswordModal: React.FC<HiddenVaultPasswordModalProps> = ({
  open,
  accentHex,
  onClose,
  onUnlocked,
}) => {
  const [passcode, setPasscode] = useState('');
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) {
      setPasscode('');
      setError(null);
    }
  }, [open]);

  if (!open) return null;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (passcode.trim() === HIDDEN_VAULT_PASSCODE) {
      setError(null);
      setPasscode('');
      onUnlocked();
    } else {
      setError('Incorrect passcode');
      setPasscode('');
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 backdrop-blur-md p-4"
      onClick={onClose}
    >
      <div
        className="w-full max-w-sm rounded-2xl bg-[#101218] border border-white/15 p-6 shadow-2xl space-y-4"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div
              className="h-10 w-10 rounded-xl flex items-center justify-center border border-white/15"
              style={{ backgroundColor: `${accentHex}24` }}
            >
              <Lock className="h-5 w-5" style={{ color: accentHex }} />
            </div>
            <div>
              <h3 className="font-display text-base font-bold text-white">Private Vault</h3>
              <p className="text-xs text-slate-400">Enter passcode to unlock</p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="h-8 w-8 rounded-full bg-white/[0.08] hover:bg-white/[0.15] flex items-center justify-center text-slate-300"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-3">
          <input
            type="password"
            inputMode="numeric"
            autoFocus
            value={passcode}
            onChange={(e) => {
              setPasscode(e.target.value);
              if (error) setError(null);
            }}
            placeholder="Passcode"
            className="w-full rounded-xl bg-white/[0.06] border border-white/15 px-3.5 py-2.5 text-sm text-white tracking-widest focus:outline-none focus:border-white/40"
          />

          {error && <p className="text-xs font-medium text-rose-400">{error}</p>}

          <div className="grid grid-cols-3 gap-2">
            {['1', '2', '3', '4', '5', '6', '7', '8', '9', 'Clear', '0', '⌫'].map((key) => (
              <button
                key={key}
                type="button"
                onClick={() => {
                  setError(null);
                  if (key === 'Clear') setPasscode('');
                  else if (key === '⌫') setPasscode((p) => p.slice(0, -1));
                  else setPasscode((p) => (p.length < 12 ? p + key : p));
                }}
                className="h-10 rounded-xl bg-white/[0.06] hover:bg-white/[0.12] border border-white/10 text-sm font-semibold text-white transition-colors"
              >
                {key}
              </button>
            ))}
          </div>

          <button
            type="submit"
            disabled={!passcode}
            className="w-full min-h-[42px] rounded-xl text-sm font-bold text-black disabled:opacity-40 transition-opacity"
            style={{ backgroundColor: accentHex }}
          >
            Unlock Vault
          </button>
        </form>
      </div>
    </div>
  );
};

interface HiddenVaultSectionProps {
  accentHex: string;
  onLock: () => void;
}

export const HiddenVaultSection: React.FC<HiddenVaultSectionProps> = ({
  accentHex,
  onLock,
}) => {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const [activeIdx, setActiveIdx] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(SECRET_VAULT_TRACKS[0].durationHintSec);
  const [shuffle, setShuffle] = useState(false);
  const [repeatAll, setRepeatAll] = useState(true);

  const currentTrack = SECRET_VAULT_TRACKS[activeIdx];

  const playIndex = (idx: number) => {
    setActiveIdx(idx);
    setCurrentTime(0);
    setDuration(SECRET_VAULT_TRACKS[idx].durationHintSec);
    setIsPlaying(true);
    setTimeout(() => {
      void audioRef.current?.play().catch(() => {});
    }, 0);
  };

  const handleNext = (autoEnded = false) => {
    if (shuffle && SECRET_VAULT_TRACKS.length > 1) {
      const choices = SECRET_VAULT_TRACKS.map((_, i) => i).filter((i) => i !== activeIdx);
      playIndex(choices[Math.floor(Math.random() * choices.length)]);
      return;
    }
    if (activeIdx + 1 < SECRET_VAULT_TRACKS.length) {
      playIndex(activeIdx + 1);
    } else if (repeatAll || !autoEnded) {
      playIndex(0);
    } else {
      setIsPlaying(false);
    }
  };

  const handlePrev = () => {
    if (currentTime > 3.5 && audioRef.current) {
      audioRef.current.currentTime = 0;
      setCurrentTime(0);
      return;
    }
    playIndex(activeIdx - 1 >= 0 ? activeIdx - 1 : SECRET_VAULT_TRACKS.length - 1);
  };

  const togglePlay = () => {
    const audio = audioRef.current;
    if (!audio) return;
    if (isPlaying) {
      audio.pause();
      setIsPlaying(false);
    } else {
      void audio.play().then(() => setIsPlaying(true)).catch(() => {});
    }
  };

  useEffect(() => {
    return () => {
      audioRef.current?.pause();
    };
  }, []);

  return (
    <section className="rounded-2xl liquid-glass p-5 sm:p-6 space-y-5 border border-white/15">
      <audio
        ref={audioRef}
        src={currentTrack.src}
        onTimeUpdate={(e) => setCurrentTime(e.currentTarget.currentTime)}
        onLoadedMetadata={(e) => {
          if (e.currentTarget.duration > 0) {
            setDuration(e.currentTarget.duration);
          }
        }}
        onPlay={() => setIsPlaying(true)}
        onPause={() => setIsPlaying(false)}
        onEnded={() => handleNext(true)}
      />

      <div className="flex items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <div
            className="h-10 w-10 rounded-xl flex items-center justify-center border border-white/15"
            style={{ backgroundColor: `${accentHex}24` }}
          >
            <Unlock className="h-5 w-5" style={{ color: accentHex }} />
          </div>
          <div>
            <h2 className="font-display text-base sm:text-lg font-bold text-white">
              Private Vault
            </h2>
            <p className="text-xs text-slate-400">
              {SECRET_VAULT_TRACKS.length} private songs · Unlocked
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={() => {
            audioRef.current?.pause();
            onLock();
          }}
          className="min-h-[36px] px-3.5 rounded-full bg-rose-500/15 hover:bg-rose-500/25 border border-rose-400/35 text-xs font-bold text-rose-200 inline-flex items-center gap-1.5"
        >
          <Lock className="h-3.5 w-3.5" />
          <span>Lock &amp; Hide</span>
        </button>
      </div>

      {/* Player Card */}
      <div className="rounded-2xl bg-black/40 border border-white/10 p-4 space-y-3.5">
        <div className="flex items-center gap-3">
          <div
            className="h-12 w-12 rounded-xl flex items-center justify-center shrink-0 border border-white/15"
            style={{ backgroundColor: `${accentHex}30` }}
          >
            <Music className="h-5 w-5 text-white" />
          </div>
          <div className="min-w-0 flex-1">
            <p className="text-sm font-bold text-white truncate">{currentTrack.title}</p>
            <p className="text-xs text-slate-400 truncate">
              {currentTrack.artist} · {currentTrack.subtitle}
            </p>
          </div>
        </div>

        <div className="space-y-1">
          <input
            type="range"
            min={0}
            max={Math.max(1, duration)}
            step={0.1}
            value={Math.min(currentTime, Math.max(1, duration))}
            onChange={(e) => {
              const next = parseFloat(e.target.value);
              setCurrentTime(next);
              if (audioRef.current) audioRef.current.currentTime = next;
            }}
            className="w-full accent-white cursor-pointer"
          />
          <div className="flex justify-between text-[11px] font-mono-tabular text-slate-400">
            <span>{formatTime(currentTime)}</span>
            <span>{formatTime(duration)}</span>
          </div>
        </div>

        <div className="flex items-center justify-center gap-3">
          <button
            type="button"
            onClick={() => setShuffle((s) => !s)}
            className={`h-9 w-9 rounded-full flex items-center justify-center transition-colors ${
              shuffle ? 'bg-white/15 text-white' : 'text-slate-400 hover:text-white'
            }`}
            title="Shuffle"
          >
            <Shuffle className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={handlePrev}
            className="h-10 w-10 rounded-full bg-white/[0.08] hover:bg-white/[0.14] flex items-center justify-center text-white"
            title="Previous"
          >
            <SkipBack className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={togglePlay}
            className="h-12 w-12 rounded-full flex items-center justify-center text-black font-bold"
            style={{ backgroundColor: accentHex }}
            title={isPlaying ? 'Pause' : 'Play'}
          >
            {isPlaying ? <Pause className="h-5 w-5" /> : <Play className="h-5 w-5 ml-0.5" />}
          </button>
          <button
            type="button"
            onClick={() => handleNext(false)}
            className="h-10 w-10 rounded-full bg-white/[0.08] hover:bg-white/[0.14] flex items-center justify-center text-white"
            title="Next"
          >
            <SkipForward className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={() => setRepeatAll((r) => !r)}
            className={`h-9 w-9 rounded-full flex items-center justify-center transition-colors ${
              repeatAll ? 'bg-white/15 text-white' : 'text-slate-400 hover:text-white'
            }`}
            title="Repeat All"
          >
            <Repeat className="h-4 w-4" />
          </button>
        </div>
      </div>

      {/* Song List */}
      <div className="space-y-2">
        {SECRET_VAULT_TRACKS.map((track, idx) => {
          const active = idx === activeIdx;
          return (
            <button
              key={track.id}
              type="button"
              onClick={() => {
                if (active) togglePlay();
                else playIndex(idx);
              }}
              className={`w-full flex items-center gap-3 rounded-xl px-3.5 py-2.5 border text-left transition-colors ${
                active
                  ? 'bg-white/[0.10] border-white/25'
                  : 'bg-white/[0.03] hover:bg-white/[0.07] border-white/[0.07]'
              }`}
            >
              <span className="w-6 text-xs font-bold text-slate-400">
                {String(idx + 1).padStart(2, '0')}
              </span>
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold text-white truncate">{track.title}</p>
                <p className="text-[11px] text-slate-400 truncate">
                  {track.artist} · {track.subtitle}
                </p>
              </div>
              <span className="text-xs font-mono-tabular text-slate-400">
                {formatTime(track.durationHintSec)}
              </span>
              <div className="h-8 w-8 rounded-full bg-white/[0.08] flex items-center justify-center text-white shrink-0">
                {active && isPlaying ? (
                  <Pause className="h-3.5 w-3.5" />
                ) : (
                  <Play className="h-3.5 w-3.5 ml-0.5" />
                )}
              </div>
            </button>
          );
        })}
      </div>
    </section>
  );
};
