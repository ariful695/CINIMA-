import React from 'react';
import {
  Atom,
  Film,
  Flame,
  Globe2,
  Heart,
  Music2,
  Newspaper,
  Radio,
  Sparkles,
  Trophy,
  Tv,
} from 'lucide-react';
import { resolveApiUrl } from '../utils/apiBase';

interface OrbVisualProps {
  id: string;
  label: string;
  logoUrl?: string;
  size?: 'sm' | 'md';
}

export function getCategoryTileAccent(idOrName: string): string {
  const s = (idOrName || '').toLowerCase();
  if (s === 'all') return 'rgba(229, 9, 20, 0.28)';
  if (s.includes('fancode')) return 'rgba(249, 115, 22, 0.34)';
  if (s.includes('sonyliv') || s.includes('sony')) return 'rgba(168, 85, 247, 0.32)';
  if (s.includes('crichd') || s.includes('cricket')) return 'rgba(16, 185, 129, 0.32)';
  if (s.includes('sky sports') || s.includes('free sports') || s.includes('football')) {
    return 'rgba(59, 130, 246, 0.34)';
  }
  if (s.includes('sports')) return 'rgba(239, 68, 68, 0.30)';
  if (s.includes('news')) return 'rgba(234, 179, 8, 0.30)';
  if (s.includes('kids')) return 'rgba(139, 92, 246, 0.30)';
  if (s.includes('infotainment') || s.includes('discovery')) return 'rgba(56, 189, 248, 0.32)';
  if (s.includes('bangla') || s.includes('ayna') || s.includes('jago') || s.includes('bdix')) {
    return 'rgba(16, 185, 129, 0.30)';
  }
  if (s.includes('toffee') || s.includes('izzi')) return 'rgba(236, 72, 153, 0.32)';
  if (s.includes('india') || s.includes('dangal') || s.includes('dish') || s.includes('sun')) {
    return 'rgba(249, 115, 22, 0.30)';
  }
  if (s.includes('jio')) return 'rgba(225, 29, 72, 0.32)';
  if (s.includes('waves') || s.includes('sofast') || s.includes('free tv')) {
    return 'rgba(20, 184, 166, 0.30)';
  }
  if (s.includes('akash')) return 'rgba(236, 72, 153, 0.34)';
  if (s.includes('tubi')) return 'rgba(139, 92, 246, 0.34)';
  if (s.includes('pakistan') || s.includes('tapmad')) return 'rgba(34, 197, 94, 0.30)';
  if (s.includes('voot') || s.includes('watcho') || s.includes('movies')) {
    return 'rgba(139, 92, 246, 0.32)';
  }
  if (s.includes('pluto') || s.includes('samsung') || s.includes('uk') || s.includes('usa')) {
    return 'rgba(59, 130, 246, 0.30)';
  }
  if (s.includes('favorites')) return 'rgba(244, 63, 94, 0.34)';
  return 'rgba(56, 189, 248, 0.24)';
}

const GlossyFlagSvg: React.FC<{ country: 'bd' | 'in' | 'pk' | 'uk' | 'us' }> = ({ country }) => {
  if (country === 'bd') {
    return (
      <svg viewBox="0 0 64 64" className="h-full w-full" aria-hidden="true">
        <rect width="64" height="64" fill="#006A4E" />
        <circle cx="29" cy="32" r="16" fill="#F42A41" />
      </svg>
    );
  }
  if (country === 'in') {
    return (
      <svg viewBox="0 0 64 64" className="h-full w-full" aria-hidden="true">
        <rect width="64" height="22" y="0" fill="#FF9933" />
        <rect width="64" height="20" y="22" fill="#FFFFFF" />
        <rect width="64" height="22" y="42" fill="#138808" />
        <circle cx="32" cy="32" r="7.5" fill="none" stroke="#000080" strokeWidth="1.8" />
        <circle cx="32" cy="32" r="1.6" fill="#000080" />
        {[0, 45, 90, 135].map((deg) => (
          <line
            key={deg}
            x1="32"
            y1="25"
            x2="32"
            y2="39"
            stroke="#000080"
            strokeWidth="1"
            transform={`rotate(${deg} 32 32)`}
          />
        ))}
      </svg>
    );
  }
  if (country === 'pk') {
    return (
      <svg viewBox="0 0 64 64" className="h-full w-full" aria-hidden="true">
        <rect width="17" height="64" x="0" fill="#FFFFFF" />
        <rect width="47" height="64" x="17" fill="#01411C" />
        <circle cx="40" cy="32" r="12" fill="#FFFFFF" />
        <circle cx="43.5" cy="29.5" r="9.8" fill="#01411C" />
        <polygon points="45,22 46.7,26 51,26.2 47.6,28.8 48.8,33 45,30.5 41.2,33 42.4,28.8 39,26.2 43.3,26" fill="#FFFFFF" />
      </svg>
    );
  }
  if (country === 'uk') {
    return (
      <svg viewBox="0 0 64 64" className="h-full w-full" aria-hidden="true">
        <rect width="64" height="64" fill="#012169" />
        <path d="M0,0 L64,64 M64,0 L0,64" stroke="#FFFFFF" strokeWidth="10" />
        <path d="M0,0 L64,64 M64,0 L0,64" stroke="#C8102E" strokeWidth="5" />
        <path d="M32,0 V64 M0,32 H64" stroke="#FFFFFF" strokeWidth="14" />
        <path d="M32,0 V64 M0,32 H64" stroke="#C8102E" strokeWidth="8.5" />
      </svg>
    );
  }
  return (
    <svg viewBox="0 0 64 64" className="h-full w-full" aria-hidden="true">
      <rect width="64" height="64" fill="#FFFFFF" />
      {[0, 10, 20, 30, 40, 50, 60].map((y) => (
        <rect key={y} y={y} width="64" height="5" fill="#B22234" />
      ))}
      <rect width="32" height="35" fill="#3C3B6E" />
      {[8, 16, 24].map((x) =>
        [7, 15, 23, 30].map((y) => <circle key={`${x}-${y}`} cx={x} cy={y} r="1.5" fill="#FFFFFF" />)
      )}
    </svg>
  );
};

export const LiveCategoryOrbBadge: React.FC<OrbVisualProps> = ({ id, label, logoUrl, size = 'md' }) => {
  const [imgFailed, setImgFailed] = React.useState(false);
  React.useEffect(() => {
    setImgFailed(false);
  }, [logoUrl]);

  const key = id.trim().toLowerCase();
  const labelLower = label.trim().toLowerCase();
  const hay = `${key} ${labelLower}`;

  const dim = size === 'sm' ? 'h-12 w-12' : 'h-16 w-16 sm:h-20 sm:w-20';
  const iconCls = size === 'sm' ? 'h-5 w-5' : 'h-8 w-8 sm:h-9 sm:w-9';

  const cleanLogoInput = (logoUrl || '').trim();
  const isPlaceholderLogo =
    !cleanLogoInput ||
    /^(?:null|undefined|none|n\/a|false|-)$/i.test(cleanLogoInput) ||
    cleanLogoInput.toLowerCase().includes('iconexperience.com') ||
    cleanLogoInput.toLowerCase().includes('/unknown.png');

  const safeLogoUrl =
    !isPlaceholderLogo && /^https?:\/\//i.test(cleanLogoInput)
      ? cleanLogoInput.startsWith('http://') &&
        typeof window !== 'undefined' &&
        window.location.protocol === 'https:'
        ? resolveApiUrl(`/api/proxy?url=${encodeURIComponent(cleanLogoInput)}`)
        : cleanLogoInput
      : !isPlaceholderLogo && cleanLogoInput.startsWith('/')
      ? cleanLogoInput
      : undefined;

  const isFlagUrl = Boolean(safeLogoUrl && /flagcdn\.com/i.test(safeLogoUrl));

  const renderInner = () => {
    if (safeLogoUrl && !imgFailed) {
      return (
        <div
          className={`h-full w-full flex items-center justify-center overflow-hidden ${
            isFlagUrl ? 'bg-[#0d1220]' : 'bg-[#0e1424] p-1.5'
          }`}
        >
          <img
            src={safeLogoUrl}
            alt={label}
            loading="lazy"
            decoding="async"
            referrerPolicy="no-referrer"
            onError={() => setImgFailed(true)}
            className={
              isFlagUrl
                ? 'h-full w-full object-cover'
                : 'h-full w-full object-contain'
            }
          />
        </div>
      );
    }

    // Region / Country Flag Badges
    if (key === 'bangla' || hay.includes('bangla') || hay.includes('jagobd') || hay.includes('bdix')) {
      return <GlossyFlagSvg country="bd" />;
    }
    if (key === 'india' || labelLower === 'india' || labelLower === 'india 2' || hay.includes('india tv')) {
      return <GlossyFlagSvg country="in" />;
    }
    if (key === 'pakistan' || labelLower === 'pakistan') {
      return <GlossyFlagSvg country="pk" />;
    }
    if (key === 'uk') {
      return <GlossyFlagSvg country="uk" />;
    }
    if (key === 'usa' || hay.includes('united st')) {
      return <GlossyFlagSvg country="us" />;
    }

    // Core Categories matching user reference aesthetic
    if (key === 'all') {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-[#E50914] via-rose-600 to-amber-500 text-white">
          <Tv className={iconCls} />
        </div>
      );
    }
    if (key === 'sports') {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-b from-white to-slate-200 text-slate-900">
          <Trophy className={size === 'sm' ? 'h-4 w-4 text-blue-700' : 'h-5 w-5 sm:h-6 sm:w-6 text-blue-700'} />
          {size !== 'sm' && (
            <span className="mt-0.5 text-[7px] sm:text-[8px] font-black tracking-wider bg-[#0F2A5E] text-white px-1.5 rounded-sm">
              SPORTS
            </span>
          )}
        </div>
      );
    }
    if (key === 'cricket') {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-emerald-500 via-teal-600 to-emerald-900 text-white">
          <Trophy className={iconCls} />
        </div>
      );
    }
    if (key === 'football') {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-sky-400 via-blue-600 to-indigo-900 text-white">
          <Radio className={iconCls} />
        </div>
      );
    }
    if (key === 'news') {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-amber-300 via-yellow-400 to-amber-500 text-slate-900">
          <Newspaper className={iconCls} />
        </div>
      );
    }
    if (key === 'kids') {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-b from-white to-indigo-50">
          <span
            className={`font-display font-black tracking-tight ${
              size === 'sm' ? 'text-[10px]' : 'text-xs sm:text-sm'
            }`}
          >
            <span className="text-rose-500">K</span>
            <span className="text-amber-500">i</span>
            <span className="text-emerald-500">d</span>
            <span className="text-blue-600">s</span>
          </span>
        </div>
      );
    }
    if (key === 'infotainment' || hay.includes('discovery')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-sky-300 via-blue-500 to-indigo-600 text-amber-200">
          <Atom className={iconCls} />
        </div>
      );
    }
    if (key === 'entertainment') {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-fuchsia-500 via-purple-600 to-indigo-800 text-white">
          <Sparkles className={iconCls} />
        </div>
      );
    }
    if (key === 'movies') {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-violet-500 via-purple-700 to-slate-900 text-white">
          <Film className={iconCls} />
        </div>
      );
    }
    if (key === 'music') {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-rose-400 via-pink-600 to-purple-800 text-white">
          <Music2 className={iconCls} />
        </div>
      );
    }
    if (key === 'favorites') {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-rose-500 via-red-600 to-rose-900 text-white">
          <Heart className={`${iconCls} fill-current`} />
        </div>
      );
    }

    // CricFy Sub-Providers (matching screenshot badges!)
    if (hay.includes('fancode')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-[#FF6B1A] to-[#E64100] text-white">
          <span className="text-[7px] font-bold tracking-wider opacity-90 leading-none">FANCODE</span>
          <span className={`font-display font-black italic leading-none ${size === 'sm' ? 'text-sm' : 'text-lg sm:text-xl'}`}>
            FC
          </span>
        </div>
      );
    }
    if (hay.includes('sonyliv')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-slate-900 via-indigo-950 to-fuchsia-900 text-white px-1">
          <span className="text-[7px] font-extrabold tracking-widest leading-none">SONY</span>
          <span
            className={`font-display font-black leading-none bg-gradient-to-r from-amber-300 via-rose-400 to-cyan-300 bg-clip-text text-transparent ${
              size === 'sm' ? 'text-xs' : 'text-base sm:text-lg'
            }`}
          >
            liv
          </span>
        </div>
      );
    }
    if (hay.includes('crichd')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-emerald-500 via-emerald-700 to-slate-950 text-white">
          <span className={`font-display font-black tracking-tight leading-none ${size === 'sm' ? 'text-[9px]' : 'text-[11px] sm:text-xs'}`}>
            CRIC
          </span>
          <span className="text-[8px] font-black text-amber-300 tracking-widest leading-none mt-0.5">HD</span>
        </div>
      );
    }
    if (hay.includes('sky sports')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-[#0D47A1] via-[#1565C0] to-[#B71C1C] text-white">
          <span className={`font-display font-black tracking-tight leading-none ${size === 'sm' ? 'text-[10px]' : 'text-xs sm:text-sm'}`}>
            sky
          </span>
          <span className="text-[7px] font-bold uppercase tracking-widest text-rose-200 leading-none mt-0.5">
            sports
          </span>
        </div>
      );
    }
    if (hay.includes('free sports')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-blue-500 via-indigo-600 to-slate-900 text-white">
          <Flame className={size === 'sm' ? 'h-3.5 w-3.5 text-amber-300' : 'h-4 w-4 text-amber-300'} />
          <span className="text-[7px] font-extrabold tracking-wider leading-none mt-0.5">FREE SP</span>
        </div>
      );
    }
    if (hay.includes('tapmad')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-emerald-950 via-slate-900 to-amber-900 text-amber-300">
          <span className={`font-display font-extrabold tracking-tight leading-none ${size === 'sm' ? 'text-[9px]' : 'text-[11px]'}`}>
            tapmad
          </span>
        </div>
      );
    }
    if (hay.includes('waves')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-cyan-400 via-blue-600 to-indigo-900 text-white">
          <span className={`font-display font-black tracking-tight leading-none ${size === 'sm' ? 'text-[9px]' : 'text-[11px]'}`}>
            WAVES
          </span>
        </div>
      );
    }
    if (hay.includes('jiohotstar') || hay.includes('hotstar')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-[#09184D] via-[#0B5FB0] to-[#EC4899] text-white">
          <Sparkles className={size === 'sm' ? 'h-3.5 w-3.5 text-amber-300' : 'h-5 w-5 text-amber-300'} />
          <span className="text-[7px] font-bold tracking-wide leading-none mt-0.5">Hotstar</span>
        </div>
      );
    }
    if (hay.includes('jiotv+')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-[#19080E] to-[#3B0A18] text-white gap-0.5">
          <span className="inline-flex items-center justify-center rounded-full bg-[#E11D48] px-1 py-0.5 text-[8px] font-black">
            Jio
          </span>
          <span className="text-[9px] font-bold">tv+</span>
        </div>
      );
    }
    if (hay.includes('jio cinema')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-pink-600 via-rose-600 to-purple-800 text-white">
          <span className="text-[10px] font-black leading-none">Jio</span>
          <span className="text-[7px] font-semibold tracking-wider leading-none mt-0.5">CINEMA</span>
        </div>
      );
    }
    if (hay.includes('jio')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-rose-600 to-red-800 text-white">
          <span className="text-[11px] font-black leading-none">JioTV</span>
        </div>
      );
    }
    if (hay.includes('toffee')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-white text-pink-600">
          <span className={`font-display font-black italic leading-none ${size === 'sm' ? 'text-sm' : 'text-lg sm:text-xl'}`}>
            T
          </span>
          {size !== 'sm' && <span className="text-[7px] font-extrabold tracking-widest text-slate-800">TOFFEE</span>}
        </div>
      );
    }
    if (hay.includes('ayna')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-emerald-600 via-teal-700 to-rose-700 text-white">
          <span className={`font-display font-black tracking-wide leading-none ${size === 'sm' ? 'text-[10px]' : 'text-xs'}`}>
            AYNA
          </span>
        </div>
      );
    }
    if (hay.includes('voot')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-white text-purple-700">
          <span className={`font-display font-black tracking-tight ${size === 'sm' ? 'text-[10px]' : 'text-xs sm:text-sm'}`}>
            voot
          </span>
        </div>
      );
    }
    if (hay.includes('sony bd') || hay.includes('sony in')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-b from-slate-950 via-amber-900/80 to-cyan-700 text-white">
          <span className="text-[10px] font-black tracking-widest">SONY</span>
        </div>
      );
    }
    if (hay.includes('zee5')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-slate-900 via-purple-950 to-slate-900 text-white">
          <span className={`font-display font-black ${size === 'sm' ? 'text-xs' : 'text-sm sm:text-base'}`}>Z5</span>
        </div>
      );
    }
    if (hay.includes('tata')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-black text-white">
          <span className="text-[9px] font-black tracking-wider">
            PL<span className="text-pink-500">▶</span>Y
          </span>
        </div>
      );
    }
    if (hay.includes('sun nxt') || hay.includes('sun direct')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-rose-600 via-orange-600 to-amber-500 text-white">
          <span className="text-[9px] font-black tracking-wider leading-none">SUN</span>
          {size !== 'sm' && (
            <span className="text-[7px] font-bold tracking-widest leading-none mt-0.5">
              {hay.includes('nxt') ? 'NXT' : 'DIRECT'}
            </span>
          )}
        </div>
      );
    }
    if (hay.includes('dish tv')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-orange-500 to-red-600 text-white">
          <span className="text-[10px] font-black tracking-tight">dishTV</span>
        </div>
      );
    }
    if (hay.includes('dangal')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-red-600 via-rose-700 to-amber-500 text-white">
          <span className="text-[9px] font-black tracking-tight">DANGAL</span>
        </div>
      );
    }
    if (hay.includes('watcho')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-indigo-500 to-purple-700 text-white">
          <span className="text-[9px] font-black tracking-tight">Watcho</span>
        </div>
      );
    }
    if (hay.includes('pishow')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-white">
          <div className="h-[78%] w-[78%] rounded-full bg-gradient-to-br from-orange-400 to-red-600 flex items-center justify-center text-white">
            <span className="text-[8px] font-black italic">PiSHOW</span>
          </div>
        </div>
      );
    }
    if (hay.includes('world tv')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-white text-slate-900">
          <Globe2 className={size === 'sm' ? 'h-4 w-4 text-sky-600' : 'h-5 w-5 text-sky-600'} />
          {size !== 'sm' && <span className="text-[6.5px] font-black tracking-tight mt-0.5">WORLDTV</span>}
        </div>
      );
    }
    if (hay.includes('pluto')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-slate-950 via-indigo-950 to-amber-500 text-white">
          <span className="text-[9px] font-black tracking-tight text-amber-300">pluto</span>
          <span className="text-[7px] font-bold text-cyan-300 leading-none">TV</span>
        </div>
      );
    }
    if (hay.includes('samsung')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-blue-600 to-indigo-900 text-white">
          <span className="text-[7.5px] font-extrabold tracking-widest">SAMSUNG</span>
          <span className="text-[8px] font-bold text-cyan-300 leading-none mt-0.5">TV+</span>
        </div>
      );
    }
    if (hay.includes('distro')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-slate-900 via-orange-600 to-amber-500 text-white">
          <span className="text-[9px] font-black tracking-tight">DISTRO</span>
        </div>
      );
    }
    if (hay.includes('sofast') || hay.includes('free tv')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-teal-500 via-emerald-600 to-cyan-800 text-white">
          <span className="text-[8.5px] font-black tracking-tight uppercase">
            {hay.includes('sofast') ? 'SOFAST' : 'FREE TV'}
          </span>
        </div>
      );
    }
    if (hay.includes('prime')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-sky-500 via-blue-700 to-slate-950 text-white">
          <span className="text-[9px] font-black tracking-wider">PRIME</span>
        </div>
      );
    }
    if (hay.includes('izzi')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-pink-500 via-rose-600 to-orange-500 text-white">
          <span className="text-[9px] font-black tracking-wider">izzi go</span>
        </div>
      );
    }

    if (hay.includes('akash')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-[#F43F5E] via-[#D946EF] to-[#0284C7] text-white">
          <span className="text-[7px] font-extrabold tracking-widest leading-none opacity-95">AKASH</span>
          <span className={`font-display font-black italic leading-none ${size === 'sm' ? 'text-sm' : 'text-lg sm:text-xl'}`}>
            GO
          </span>
        </div>
      );
    }
    if (hay.includes('tubi')) {
      return (
        <div className="h-full w-full flex items-center justify-center bg-gradient-to-br from-[#5B21B6] via-[#7C3AED] to-[#F97316] text-white">
          <span className={`font-display font-black tracking-tight ${size === 'sm' ? 'text-xs' : 'text-base sm:text-lg'}`}>
            tubi
          </span>
        </div>
      );
    }
    if (hay.includes('playfy') || hay.includes('cricfy')) {
      return (
        <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-[#E50914] via-[#F97316] to-[#F59E0B] text-white">
          <Tv className={size === 'sm' ? 'h-3.5 w-3.5' : 'h-4 w-4 mb-0.5'} />
          <span className={`font-display font-black tracking-wider leading-none ${size === 'sm' ? 'text-[8px]' : 'text-[9px]'}`}>
            LIVE
          </span>
        </div>
      );
    }

    // Crisp fallback monogram orb with TV signal aesthetic
    const words = label.replace(/[^\p{L}\p{N}\s]+/gu, ' ').trim().split(/\s+/).filter(Boolean);
    const mono =
      words.length >= 2
        ? `${words[0][0] || ''}${words[1][0] || ''}`.toUpperCase()
        : (words[0] || 'TV').slice(0, 3).toUpperCase();

    return (
      <div className="h-full w-full flex flex-col items-center justify-center bg-gradient-to-br from-[#162038] via-[#0e1528] to-[#080d1a] text-slate-100">
        <Tv className={size === 'sm' ? 'h-3.5 w-3.5 text-sky-400' : 'h-4 w-4 text-sky-400 mb-0.5'} />
        {size !== 'sm' && <span className="text-[8px] font-bold tracking-wider text-slate-200">{mono}</span>}
      </div>
    );
  };

  return (
    <div
      className={`liquid-orb-ring relative ${dim} rounded-full overflow-hidden ring-1 ring-white/20 shrink-0 select-none`}
    >
      {renderInner()}
    </div>
  );
};
