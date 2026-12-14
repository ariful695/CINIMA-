import React from 'react';
import { Tv } from 'lucide-react';

export const LiveTvScreen: React.FC = React.memo(() => {
  return (
    <div className="flex flex-col items-center justify-center min-h-[60vh] text-center px-4">
      <div className="h-12 w-12 rounded-2xl bg-[#E50914]/20 border border-[#E50914]/40 flex items-center justify-center text-[#E50914] mb-4">
        <Tv className="h-6 w-6 animate-pulse" />
      </div>
      <h2 className="text-xl font-bold text-white mb-2">Live TV & Sports Hub</h2>
      <p className="text-sm text-slate-400 max-w-md">
        Live channels and sports events are fully optimized and playing through the native Android player and web proxy channels.
      </p>
    </div>
  );
});
LiveTvScreen.displayName = 'LiveTvScreen';
