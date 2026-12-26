import {
  CapturedStreamProvider,
  CustomBridgeServer,
  JsonStreamEndpoint,
  MediaItem,
  ProviderToggles,
  StremioAddonConfig,
  StreamSource,
  ThemeColor,
  WatchProgressItem,
} from '../types/media';
import { STREMIO_ADDONS_NET_DIRECTORY } from '../data/nuvioAndStremioCatalog';

const KEYS = {
  TMDB_API_KEY: 'kinostream_tmdb_api_key',
  WATCHLIST: 'kinostream_watchlist',
  CONTINUE_WATCHING: 'kinostream_continue_watching',
  CAPTURED_PROVIDERS: 'kinostream_captured_providers',
  JSON_ENDPOINTS: 'kinostream_json_endpoints',
  STREMIO_ADDONS: 'kinostream_stremio_addons',
  RECENT_SEARCHES: 'kinostream_recent_searches',
  PREFERRED_QUALITY: 'kinostream_preferred_quality',
  FAVORITE_CHANNELS: 'kinostream_favorite_channels',
  PROVIDER_TOGGLES: 'kinostream_provider_toggles',
  PLAYER_BUFFER_MB: 'kinostream_player_buffer_mb',
  CUSTOM_BRIDGES: 'kinostream_custom_bridge_servers',
} as const;

export const DEFAULT_PROVIDER_TOGGLES: ProviderToggles = {
  torrentio: true,
  nuvio: true,
  meteor: true,
  torrentsdb: true,
  stremthru: true,
  filtorrent: true,
  pipe: true,
  torrentclaw: true,
  ytztvio: true,
  bollywood: true,
  hdhub: true,
  cncverse: true,
  notorrent: true,
  peerflix: true,
  cloudstream: true,
  dejavu: true,
  cinemeta: true,
  opensubtitles: true,
  bengali_serials: true,
  plaviohd: true,
};

export const DEFAULT_JSON_ENDPOINTS: JsonStreamEndpoint[] = [];

export const DEFAULT_TORRENTIO_ADDON: StremioAddonConfig = {
  id: 'stremio-torrentio',
  name: 'Torrentio (Hindi, Anime & Multi)',
  manifestUrl:
    'https://torrentio.strem.fun/providers=yts,eztv,rarbg,1337x,thepiratebay,kickasstorrents,torrentgalaxy,magnetdl,nyaasi,tokyotosho,anidex|language=hindi|sort=seeders/manifest.json',
  baseUrl:
    'https://torrentio.strem.fun/providers=yts,eztv,rarbg,1337x,thepiratebay,kickasstorrents,torrentgalaxy,magnetdl,nyaasi,tokyotosho,anidex|language=hindi|sort=seeders',
  enabled: true,
  description: 'Hindi, Dual-Audio & multi-resolution BitTorrent streams for movies, series and anime (including NyaaSi, TokyoTosho & AniDex)',
  version: '0.0.15',
};

export const DEFAULT_VERIFIED_STREAM_ADDONS: StremioAddonConfig[] = [
  {
    id: 'stremio-plaviohd',
    name: 'PlavioHD (Hindi, Multi & HD Streams)',
    manifestUrl:
      'https://hd.plavio.site/%7B%22hi%22%3A%22on%22%2C%22multi%22%3A%22on%22%2C%22en%22%3A%22on%22%7D/manifest.json',
    baseUrl:
      'https://hd.plavio.site/%7B%22hi%22%3A%22on%22%2C%22multi%22%3A%22on%22%2C%22en%22%3A%22on%22%7D',
    enabled: true,
    description: 'Direct HTTPS HD Hindi, Multi-Audio & English movies, series and anime streams',
    version: '1.0.0',
  },
  {
    id: 'stremio-desiflix',
    name: 'DesiFlix (Hindi Movies & Series)',
    manifestUrl: 'https://manifest.desitvhub.eu.org/manifest.json',
    baseUrl: 'https://manifest.desitvhub.eu.org',
    enabled: true,
    description: 'Direct HTTPS MP4 Hindi movies, web series & Indian originals up to 4K',
    version: '1.0.0',
  },
  {
    id: 'stremio-hdhub',
    name: 'HdHub (Hindi & Multi)',
    manifestUrl:
      'https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json',
    baseUrl:
      'https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9',
    enabled: true,
    description: 'Direct & multi-audio Hindi/English streams for movies, series and anime',
    version: '1.0.0',
  },
  {
    id: 'stremio-cncverse-bridge',
    name: 'CNCVerse Bridge (Hindi & Multi)',
    manifestUrl: 'https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json',
    baseUrl: 'https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu',
    enabled: true,
    description: 'Indian OTT, Hindi & multi-audio HLS streams via CNCVerse Bridge',
    version: '1.0.0',
  },
  {
    id: 'stremio-bollywood',
    name: 'Bollywood Streams (Hindi)',
    manifestUrl: 'https://bollywood-streams.onrender.com/manifest.json',
    baseUrl: 'https://bollywood-streams.onrender.com',
    enabled: true,
    description: 'Hindi, Bengali & Dual-Audio dubbed movie and series P2P streams',
    version: '1.0.0',
  },
  {
    id: 'stremio-raghav-sources',
    name: 'Raghav Sources (Anime & Multi)',
    manifestUrl: 'https://raghav-sources.freedomgamingyt-c35.workers.dev/manifest.json',
    baseUrl: 'https://raghav-sources.freedomgamingyt-c35.workers.dev',
    enabled: true,
    description: 'Direct HLS anime & series mirrors (Re:ANIME, AniLight, AniKoto, AniSuge)',
    version: '1.0.0',
  },
  DEFAULT_TORRENTIO_ADDON,
  {
    id: 'stremio-meteor',
    name: 'Meteor P2P',
    manifestUrl: 'https://meteorfortheweebs.midnightignite.me/stremio/manifest.json',
    baseUrl: 'https://meteorfortheweebs.midnightignite.me/stremio',
    enabled: true,
    description: 'High-availability P2P streams for movies, series & anime',
    version: '1.0.0',
  },
  {
    id: 'stremio-torrentsdb',
    name: 'TorrentsDB',
    manifestUrl: 'https://torrentsdb.com/manifest.json',
    baseUrl: 'https://torrentsdb.com',
    enabled: true,
    description: 'Indexed torrent & web streams for movies and TV shows',
    version: '1.0.0',
  },
  {
    id: 'stremio-stremthru-torz',
    name: 'StremThru Torz (P2P)',
    manifestUrl:
      'https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==/manifest.json',
    baseUrl:
      'https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==',
    enabled: true,
    description: 'Fast crowdsourced Torz P2P swarm index for movies, series & anime',
    version: '0.105.4',
  },
  {
    id: 'stremio-filtorrent',
    name: 'Filtorrent P2P',
    manifestUrl: 'https://ce8c71dcef3b-filtorrent.baby-beamup.club/manifest.json',
    baseUrl: 'https://ce8c71dcef3b-filtorrent.baby-beamup.club',
    enabled: true,
    description: 'High-volume multi-indexer P2P torrent streams for movies and TV',
    version: '1.0.0',
  },
  {
    id: 'stremio-pipe',
    name: 'Pipe Streams',
    manifestUrl: 'https://pipe.boringways.workers.dev/manifest.json',
    baseUrl: 'https://pipe.boringways.workers.dev',
    enabled: true,
    description: 'Ultra-fast workers-backed torrent stream index for series & movies',
    version: '1.0.0',
  },
  {
    id: 'stremio-ytztvio',
    name: 'Ytztvio (Fast YTS P2P)',
    manifestUrl: 'https://ytztvio.galacticcapsule.workers.dev/manifest.json',
    baseUrl: 'https://ytztvio.galacticcapsule.workers.dev',
    enabled: true,
    description: 'Lightweight high-seeder YTS P2P MP4/MKV movie streams',
    version: '1.0.0',
  },
  {
    id: 'stremio-torrentclaw',
    name: 'TorrentClaw',
    manifestUrl: 'https://torrentclaw.com/api/stremio/manifest.json',
    baseUrl: 'https://torrentclaw.com/api/stremio',
    enabled: true,
    description: 'Fast P2P & verified mirror aggregator for movies and series',
    version: '1.0.0',
  },
  {
    id: 'stremio-peerflix',
    name: 'Peerflix (English & Dual)',
    manifestUrl: 'https://peerflix.mov/manifest.json',
    baseUrl: 'https://peerflix.mov',
    enabled: true,
    description: 'Fast English & multi-language P2P community streams for movies & series',
    version: '1.0.0',
  },
  {
    id: 'stremio-stravo',
    name: 'Stravo Direct (Hindi · VegaMovies / MovieBox MP4)',
    manifestUrl: 'https://stravo.site/local/manifest.json',
    baseUrl: 'https://stravo.site/local',
    enabled: true,
    description: 'Direct HTTPS CDN MP4 streams for Hindi, Dual-Audio & English movies & series',
    version: '2.3.17',
  },
  {
    id: 'stremio-hyper',
    name: 'Hyper Direct (DASH HD · Movies & Series)',
    manifestUrl: 'https://hyper.stravo.site/local/manifest.json',
    baseUrl: 'https://hyper.stravo.site/local',
    enabled: true,
    description: 'Direct multi-resolution DASH streams for Hindi, Bollywood & global movies and series',
    version: '1.4.0',
  },
  {
    id: 'stremio-aniscraper',
    name: 'AniScraper (Nyaa & AnimeTosho Anime)',
    manifestUrl: 'https://c5541ffce7d3-aniscraper.baby-beamup.club/manifest.json',
    baseUrl: 'https://c5541ffce7d3-aniscraper.baby-beamup.club',
    enabled: true,
    description: 'Dedicated Anime torrent index across Nyaa, AnimeTosho & AniRena via Kitsu',
    version: '2.6.7',
  },
  {
    id: 'stremionet-jackettio',
    name: 'Jackettio (Indexed P2P)',
    manifestUrl: 'https://jackettio.elfhosted.com/manifest.json',
    baseUrl: 'https://jackettio.elfhosted.com',
    enabled: true,
    description: 'Fast Jackett-backed Stremio P2P stream indexer',
    version: '1.0.0',
  },
];

export const DEFAULT_VERIFIED_LIVE_ADDONS: StremioAddonConfig[] = [
  {
    id: 'stremionet-cricfy-sports',
    name: 'CricFy Sports',
    manifestUrl: 'https://cricfy-stremio-addon.vercel.app/manifest.json',
    baseUrl: 'https://cricfy-stremio-addon.vercel.app',
    enabled: true,
    description:
      'Live TV, Cricket, Sports, FanCode, SonyLIV, JioHotstar, Sky Sports & Worldwide IPTV via CricFy',
    logo: 'https://cricfy-stremio-addon.vercel.app/favicon.ico',
    version: '1.0.4',
  },
];

export const DEFAULT_STREMIO_ADDONS: StremioAddonConfig[] = [
  ...DEFAULT_VERIFIED_STREAM_ADDONS,
  ...DEFAULT_VERIFIED_LIVE_ADDONS,
  {
    id: 'stremio-cinemeta',
    name: 'Cinemeta Official',
    manifestUrl: 'https://v3-cinemeta.strem.io/manifest.json',
    baseUrl: 'https://v3-cinemeta.strem.io',
    enabled: true,
    description: 'Official IMDb and TVDb metadata catalog for Stremio',
    version: '3.0.12',
  },
  {
    id: 'stremio-opensubtitles',
    name: 'OpenSubtitles v3',
    manifestUrl: 'https://opensubtitles-v3.strem.io/manifest.json',
    baseUrl: 'https://opensubtitles-v3.strem.io',
    enabled: true,
    description: 'Multi-language subtitle provider for movies and series',
    version: '1.0.0',
  },
];

function safeParse<T>(raw: string | null, fallback: T): T {
  if (!raw) return fallback;
  try {
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function safeSetItem(key: string, value: string): void {
  try {
    localStorage.setItem(key, value);
  } catch {
    // QuotaExceededError recovery: prune oldest continue-watching & recent searches and retry
    try {
      const cw = safeParse<WatchProgressItem[]>(localStorage.getItem(KEYS.CONTINUE_WATCHING), []);
      if (cw.length > 6) {
        const trimmed = cw.sort((a, b) => b.updatedAt - a.updatedAt).slice(0, Math.floor(cw.length / 2));
        localStorage.setItem(KEYS.CONTINUE_WATCHING, JSON.stringify(trimmed));
      } else {
        localStorage.removeItem(KEYS.RECENT_SEARCHES);
      }
      localStorage.setItem(key, value);
    } catch {
      // Ignore if device storage is completely full
    }
  }
}

export const storageService = {
  getTmdbApiKey(): string {
    const stored = localStorage.getItem(KEYS.TMDB_API_KEY);
    if (stored !== null) return stored.trim();
    return window.__KINO_API_CONFIG__?.defaultTmdbApiKey?.trim() || '';
  },

  setTmdbApiKey(apiKey: string): void {
    safeSetItem(KEYS.TMDB_API_KEY, apiKey.trim());
  },

  getWatchlist(): MediaItem[] {
    return safeParse<MediaItem[]>(localStorage.getItem(KEYS.WATCHLIST), []);
  },

  saveWatchlist(items: MediaItem[]): void {
    safeSetItem(KEYS.WATCHLIST, JSON.stringify(items));
  },

  getContinueWatching(): WatchProgressItem[] {
    const items = safeParse<WatchProgressItem[]>(
      localStorage.getItem(KEYS.CONTINUE_WATCHING),
      []
    );
    return items.sort((a, b) => b.updatedAt - a.updatedAt);
  },

  upsertContinueWatching(item: WatchProgressItem): WatchProgressItem[] {
    const list = this.getContinueWatching().filter((existing) => existing.key !== item.key);
    const updated = [item, ...list].slice(0, 24);
    safeSetItem(KEYS.CONTINUE_WATCHING, JSON.stringify(updated));
    return updated;
  },

  removeContinueWatching(key: string): WatchProgressItem[] {
    const updated = this.getContinueWatching().filter((item) => item.key !== key);
    safeSetItem(KEYS.CONTINUE_WATCHING, JSON.stringify(updated));
    return updated;
  },

  clearContinueWatching(): void {
    localStorage.removeItem(KEYS.CONTINUE_WATCHING);
  },

  getCapturedProvider(key: string): CapturedStreamProvider | null {
    if (!key) return null;
    const list = safeParse<CapturedStreamProvider[]>(
      localStorage.getItem(KEYS.CAPTURED_PROVIDERS),
      []
    );
    const maxAgeMs = 7 * 24 * 60 * 60 * 1000;
    const now = Date.now();
    const match = list.find(
      (item) =>
        item &&
        item.key === key &&
        item.source?.url &&
        (!item.capturedAt || now - item.capturedAt <= maxAgeMs)
    );
    return match || null;
  },

  saveCapturedProvider(
    key: string,
    source: StreamSource,
    resumeTime: number,
    duration: number
  ): void {
    if (!key || !source?.url) return;
    if (source.format === 'youtube' || source.format === 'embed') return;
    const maxAgeMs = 7 * 24 * 60 * 60 * 1000;
    const now = Date.now();
    const existing = safeParse<CapturedStreamProvider[]>(
      localStorage.getItem(KEYS.CAPTURED_PROVIDERS),
      []
    ).filter(
      (item) =>
        item &&
        item.key !== key &&
        item.source?.url &&
        (!item.capturedAt || now - item.capturedAt <= maxAgeMs)
    );
    const entry: CapturedStreamProvider = {
      key,
      source,
      resumeTime: Math.max(0, resumeTime),
      duration: Math.max(0, duration),
      capturedAt: now,
    };
    safeSetItem(KEYS.CAPTURED_PROVIDERS, JSON.stringify([entry, ...existing].slice(0, 30)));
  },

  removeCapturedProvider(key: string): void {
    if (!key) return;
    const list = safeParse<CapturedStreamProvider[]>(
      localStorage.getItem(KEYS.CAPTURED_PROVIDERS),
      []
    ).filter((item) => item && item.key !== key);
    safeSetItem(KEYS.CAPTURED_PROVIDERS, JSON.stringify(list));
  },

  getJsonEndpoints(): JsonStreamEndpoint[] {
    const stored = safeParse<JsonStreamEndpoint[] | null>(
      localStorage.getItem(KEYS.JSON_ENDPOINTS),
      null
    );
    if (stored && Array.isArray(stored)) {
      return stored.filter(
        (e) =>
          Boolean(e) &&
          typeof e === 'object' &&
          typeof e.urlTemplate === 'string' &&
          !e.urlTemplate.includes('test-streams.mux.dev')
      );
    }
    return window.__KINO_API_CONFIG__?.defaultStreamEndpoints || DEFAULT_JSON_ENDPOINTS;
  },

  saveJsonEndpoints(endpoints: JsonStreamEndpoint[]): void {
    localStorage.setItem(KEYS.JSON_ENDPOINTS, JSON.stringify(endpoints));
  },

  getRecentSearches(): string[] {
    return safeParse<string[]>(localStorage.getItem(KEYS.RECENT_SEARCHES), []);
  },

  addRecentSearch(query: string): string[] {
    const clean = query.trim();
    if (!clean) return this.getRecentSearches();
    const list = this.getRecentSearches().filter(
      (q) => q.toLowerCase() !== clean.toLowerCase()
    );
    const updated = [clean, ...list].slice(0, 8);
    safeSetItem(KEYS.RECENT_SEARCHES, JSON.stringify(updated));
    return updated;
  },

  clearRecentSearches(): void {
    localStorage.removeItem(KEYS.RECENT_SEARCHES);
  },

  getPreferredQuality(): string {
    return localStorage.getItem(KEYS.PREFERRED_QUALITY) || '720p';
  },

  setPreferredQuality(quality: string): void {
    localStorage.setItem(KEYS.PREFERRED_QUALITY, quality);
  },

  getDejavuApiUrl(): string {
    const stored = localStorage.getItem('kinostream_dejavu_api_url');
    if (stored !== null) return stored.trim().replace(/\/+$/, '');
    return (window.__KINO_API_CONFIG__?.dejavuApi?.baseUrl || '')
      .trim()
      .replace(/\/+$/, '');
  },

  setDejavuApiUrl(url: string): void {
    localStorage.setItem(
      'kinostream_dejavu_api_url',
      url.trim().replace(/\/+$/, '')
    );
  },

  getThemeColor(): ThemeColor {
    const val = localStorage.getItem('kinostream_theme_color');
    if (val === 'purple' || val === 'blue' || val === 'red') return val;
    return 'red';
  },

  setThemeColor(color: ThemeColor): void {
    localStorage.setItem('kinostream_theme_color', color);
  },

  getProviderToggles(): ProviderToggles {
    const stored = safeParse<Record<string, unknown> | null>(
      localStorage.getItem(KEYS.PROVIDER_TOGGLES),
      null
    );
    const merged: ProviderToggles = { ...DEFAULT_PROVIDER_TOGGLES };
    if (stored && typeof stored === 'object') {
      for (const [key, value] of Object.entries(stored)) {
        if (typeof value === 'boolean') {
          merged[key] = value;
        }
      }
    }
    const plavioToggleMigrationKey = 'kinostream_plaviohd_migrated_v4_toggles';
    if (localStorage.getItem(plavioToggleMigrationKey) !== '1') {
      localStorage.setItem(plavioToggleMigrationKey, '1');
      if (merged.plaviohd !== true) {
        merged.plaviohd = true;
        localStorage.setItem(KEYS.PROVIDER_TOGGLES, JSON.stringify(merged));
      }
    }
    return merged;
  },

  setProviderToggles(toggles: ProviderToggles): void {
    localStorage.setItem(KEYS.PROVIDER_TOGGLES, JSON.stringify(toggles));
  },

  isProviderToggleEnabled(key: string): boolean {
    const toggles = this.getProviderToggles();
    return toggles[key] !== false;
  },

  getStremioAddons(): StremioAddonConfig[] {
    const stored = safeParse<StremioAddonConfig[] | null>(
      localStorage.getItem(KEYS.STREMIO_ADDONS),
      null
    );
    const defaultFlagKey = 'kinostream_torrentio_default_v1';
    const workingPackFlagKey = 'kinostream_stremio_working_pack_v3';
    const hindiPackFlagKey = 'kinostream_stremio_hindi_pack_v1';
    const hindiPackFlagKeyV2 = 'kinostream_stremio_hindi_pack_v2';
    const hindiPackFlagKeyV3 = 'kinostream_stremio_hindi_pack_v3';
    const p2pFixedPackKeyV5 = 'kinostream_p2p_fixed_pack_v6';
    const liveTvPackMigrationKeyV3 = 'kinostream_live_tv_pack_v3';
    const liveTvCricfyOnlyKey = 'kinostream_live_tv_cricfy_only_v1';
    const normUrl = (u: string) =>
      (u || '').trim().replace(/^stremio:\/\//i, 'https://').replace(/\/+$/, '').toLowerCase();
    const isCricfyAddon = (a: Pick<StremioAddonConfig, 'id' | 'manifestUrl' | 'name'>) => {
      const m = normUrl(a.manifestUrl);
      return (
        a.id === 'stremionet-cricfy-sports' ||
        a.id === 'org.cricfy.stremio' ||
        m.includes('cricfy-stremio-addon.vercel.app') ||
        m.includes('cricfy')
      );
    };
    const isPlayfyAddon = (a: Pick<StremioAddonConfig, 'id' | 'manifestUrl' | 'name'>) => {
      const m = normUrl(a.manifestUrl);
      return (
        a.id === 'builtin-playfy-tv' ||
        a.id === 'org.playfy.stremio' ||
        m.startsWith('/api/playfy') ||
        /\bplayfy\b/i.test(`${a.id || ''} ${a.name || ''}`)
      );
    };
    const isOldLiveTvAddon = (a: Pick<StremioAddonConfig, 'id' | 'manifestUrl' | 'name' | 'description'>) => {
      if (isCricfyAddon(a)) return false;
      if (isPlayfyAddon(a)) return true;
      const m = normUrl(a.manifestUrl);
      const id = (a.id || '').toLowerCase();
      if (
        [
          'stremionet-all-iptv',
          'stremionet-pluto-tv',
          'stremionet-fayatv',
          'stremionet-stremverse',
          'stremionet-m3uepg-tv-addon',
        ].includes(id)
      ) {
        return true;
      }
      if (
        m.includes('fun.lnpx.workers.dev') ||
        m.includes('nebulawp.org/stremio/pluto-tv-addon') ||
        m.includes('fayatv.stravo.site') ||
        m.includes('stremverse1.alwaysdata.net') ||
        m.includes('stiptv.ddns.me')
      ) {
        return true;
      }
      const hay = `${a.id || ''} ${a.name || ''} ${a.description || ''} ${a.manifestUrl || ''}`;
      if (/plavio\.site|plaviohd|torrentio|torrentsdb|peerflix|cinemeta|opensubtitles|subhero|subsource|hdhub|cncverse|meteor|filtorrent|stremthru|ytztvio|pipe\.boringways|torrentclaw|bollywood|ilcorsaroviola|icv\.stremio/i.test(hay)) {
        return false;
      }
      return /\b(live\s*tv|live\s*events|iptv|pluto\s*tv|fayatv|stremverse|all\s*iptv|m3u\/epg|meufutebol|tvvio|daddylive|usa\s*tv|uk\s*tv|india\s*tv|argentina\s*tv|samsung\s*tv|udptv|moveonjoy|tv\s*pass|thetvapp)\b/i.test(
        hay
      );
    };
    const deadAddonHosts = [
      'notorrent2.workers.dev',
      'nuviostreams.hayd.uk',
      'webstreamr.hayd.uk',
      'webstreamrmbg.baby-beamup.club',
      'stremio-pipe.vercel.app',
      'v2.stravo.site',
      'nuvio.elfhosted.com',
      'comet.elfhosted.com',
      'cometnet.elfhosted.com',
      'comet.feelslegal.com',
      'bridge.cncverse.com',
      'flixfree.vercel.app',
      'ytztvio.vercel.app',
      'ytztvio.elfhosted.com',
      'zilean.elfhosted.com',
      'knaben.elfhosted.com',
      'nuviosports.xyz',
      'sports.highfly.dev',
      'watchio-addon.pages.dev',
      'ryann-devv.github.io/stremio-iptv',
      'hoofoot.stravo.site',
      'meufutebol.oneplayhd.com',
      '263f84288ddb-nexotv.baby-beamup.club',
      'stremiptv.com/addon',
      'free.flixnest.app',
      'tvvio.megaembed-frost.workers.dev',
    ];
    const isUnconfiguredDeadManifest = (m: string) =>
      m === 'https://mediafusion.elfhosted.com/manifest.json' ||
      m === 'https://stremthru.13377001.xyz/stremio/torz/manifest.json';

    if (stored && Array.isArray(stored)) {
      let changed = false;
      const dirById = new Map(STREMIO_ADDONS_NET_DIRECTORY.map((d) => [d.id, d]));

      // Remove non-Stremio CloudStream repo.json entries and confirmed dead/unconfigured endpoints
      let nextList = stored
        .filter((addon): addon is StremioAddonConfig => {
          if (!addon || typeof addon !== 'object') {
            changed = true;
            return false;
          }
          const m = typeof addon.manifestUrl === 'string' ? addon.manifestUrl.toLowerCase().trim() : '';
          if (m.endsWith('/repo.json') || m.endsWith('/cs.json')) {
            changed = true;
            return false;
          }
          if (deadAddonHosts.some((h) => m.includes(h)) || isUnconfiguredDeadManifest(m)) {
            changed = true;
            return false;
          }
          return true;
        })
        .map((addon) => {
          const dirMatch = dirById.get(addon.id);
          if (dirMatch && dirMatch.manifestUrl && addon.manifestUrl !== dirMatch.manifestUrl) {
            changed = true;
            const cleanManifest = dirMatch.manifestUrl;
            return {
              ...addon,
              manifestUrl: cleanManifest,
              baseUrl: cleanManifest.replace(/\/manifest\.json(\?.*)?$/i, ''),
            };
          }
          return addon;
        });

      if (localStorage.getItem(defaultFlagKey) !== '1') {
        const hasTorrentio = nextList.some(
          (a) =>
            a.id === DEFAULT_TORRENTIO_ADDON.id ||
            (typeof a.baseUrl === 'string' && a.baseUrl.includes('torrentio.strem.fun'))
        );
        localStorage.setItem(defaultFlagKey, '1');
        if (!hasTorrentio) {
          nextList = [DEFAULT_TORRENTIO_ADDON, ...nextList];
          changed = true;
        }
      }

      if (
        localStorage.getItem(workingPackFlagKey) !== '1' ||
        localStorage.getItem(hindiPackFlagKey) !== '1' ||
        localStorage.getItem(hindiPackFlagKeyV2) !== '1' ||
        localStorage.getItem(hindiPackFlagKeyV3) !== '1' ||
        localStorage.getItem(p2pFixedPackKeyV5) !== '1'
      ) {
        localStorage.setItem(workingPackFlagKey, '1');
        localStorage.setItem(hindiPackFlagKey, '1');
        localStorage.setItem(hindiPackFlagKeyV2, '1');
        localStorage.setItem(hindiPackFlagKeyV3, '1');
        localStorage.setItem(p2pFixedPackKeyV5, '1');
        const existingNormUrls = new Set(nextList.map((a) => normUrl(a.manifestUrl)));
        const existingIds = new Set(nextList.map((a) => a.id));
        const toPrepend: StremioAddonConfig[] = [];
        for (const defAddon of DEFAULT_VERIFIED_STREAM_ADDONS) {
          const n = normUrl(defAddon.manifestUrl);
          if (!existingIds.has(defAddon.id) && !existingNormUrls.has(n)) {
            toPrepend.push({ ...defAddon, addedAt: Date.now() });
            existingIds.add(defAddon.id);
            existingNormUrls.add(n);
            changed = true;
          }
        }
        if (toPrepend.length > 0) {
          nextList = [...toPrepend, ...nextList];
        }
      }

      const plavioMigrationKey = 'kinostream_plaviohd_migrated_v5';
      if (localStorage.getItem(plavioMigrationKey) !== '1') {
        localStorage.setItem(plavioMigrationKey, '1');
        localStorage.setItem('kinostream_plaviohd_migrated_v4', '1');
        const existingIdx = nextList.findIndex(
          (a) =>
            a.id === 'stremio-plaviohd' ||
            (typeof a.baseUrl === 'string' && a.baseUrl.includes('plavio.site'))
        );
        const plavioDef = DEFAULT_VERIFIED_STREAM_ADDONS.find((a) => a.id === 'stremio-plaviohd');
        if (existingIdx === -1 && plavioDef) {
          nextList = [{ ...plavioDef, enabled: true, addedAt: Date.now() }, ...nextList];
          changed = true;
        } else if (existingIdx !== -1 && plavioDef) {
          const cur = nextList[existingIdx];
          if (
            !cur.enabled ||
            cur.manifestUrl !== plavioDef.manifestUrl ||
            cur.baseUrl !== plavioDef.baseUrl
          ) {
            nextList[existingIdx] = {
              ...cur,
              name: plavioDef.name,
              manifestUrl: plavioDef.manifestUrl,
              baseUrl: plavioDef.baseUrl,
              description: plavioDef.description,
              enabled: true,
            };
            changed = true;
          }
        }
      }

      if (localStorage.getItem(liveTvPackMigrationKeyV3) !== '1') {
        localStorage.setItem(liveTvPackMigrationKeyV3, '1');
        // Remove all old Live TV providers ONLY; keep VOD/Movies/Series/Subtitle addons completely untouched
        const filtered = nextList.filter((addon) => !isOldLiveTvAddon(addon));
        if (filtered.length !== nextList.length) {
          nextList = filtered;
          changed = true;
        }
        const cricfyDef = DEFAULT_VERIFIED_LIVE_ADDONS[0];
        const cricfyIdx = nextList.findIndex((a) => isCricfyAddon(a));
        if (cricfyIdx === -1) {
          nextList = [...nextList, { ...cricfyDef, addedAt: Date.now() }];
          changed = true;
        } else if (!nextList[cricfyIdx].enabled || nextList[cricfyIdx].manifestUrl !== cricfyDef.manifestUrl) {
          nextList[cricfyIdx] = {
            ...nextList[cricfyIdx],
            manifestUrl: cricfyDef.manifestUrl,
            baseUrl: cricfyDef.baseUrl,
            enabled: true,
          };
          changed = true;
        }
      }

      if (localStorage.getItem(liveTvCricfyOnlyKey) !== '1') {
        localStorage.setItem(liveTvCricfyOnlyKey, '1');
        // Remove PlayFy and all other legacy Live TV addons; keep CricFy only (VOD/Movies/Series/Subtitles untouched)
        const filtered = nextList.filter((addon) => !isOldLiveTvAddon(addon) && !isPlayfyAddon(addon));
        if (filtered.length !== nextList.length) {
          nextList = filtered;
          changed = true;
        }
        const cricfyDef = DEFAULT_VERIFIED_LIVE_ADDONS[0];
        const cricfyIdx = nextList.findIndex((a) => isCricfyAddon(a));
        if (cricfyIdx === -1) {
          nextList = [...nextList, { ...cricfyDef, addedAt: Date.now() }];
          changed = true;
        } else if (!nextList[cricfyIdx].enabled || nextList[cricfyIdx].manifestUrl !== cricfyDef.manifestUrl) {
          nextList[cricfyIdx] = {
            ...nextList[cricfyIdx],
            manifestUrl: cricfyDef.manifestUrl,
            baseUrl: cricfyDef.baseUrl,
            enabled: true,
          };
          changed = true;
        }
      }

      const hindiFirstMigrationV7 = 'kinostream_hindi_first_stremio_v7';
      if (localStorage.getItem(hindiFirstMigrationV7) !== '1') {
        localStorage.setItem(hindiFirstMigrationV7, '1');
        localStorage.setItem('kinostream_hindi_first_stremio_v6', '1');
        // Upgrade bare unconfigured cncverse.dpdns.org/manifest.json to live configured profile & upgrade Torrentio to Hindi-priority config
        nextList = nextList.map((addon) => {
          const normM = normUrl(addon.manifestUrl);
          if (normM === 'https://cncverse.dpdns.org/manifest.json' || addon.id === 'stremio-cncverse-bridge') {
            changed = true;
            return {
              ...addon,
              name: 'CNCVerse Bridge (Hindi & Multi)',
              manifestUrl: 'https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json',
              baseUrl: 'https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu',
              enabled: true,
              description: 'Indian OTT, Hindi & multi-audio HLS streams via CNCVerse Bridge',
            };
          }
          if (addon.id === 'stremio-torrentio' && !normM.includes('language=hindi')) {
            changed = true;
            return {
              ...addon,
              name: DEFAULT_TORRENTIO_ADDON.name,
              manifestUrl: DEFAULT_TORRENTIO_ADDON.manifestUrl,
              baseUrl: DEFAULT_TORRENTIO_ADDON.baseUrl,
              description: DEFAULT_TORRENTIO_ADDON.description,
            };
          }
          return addon;
        });

        const existingIds = new Set(nextList.map((a) => a.id));
        const existingUrls = new Set(nextList.map((a) => normUrl(a.manifestUrl)));
        const newHindiDefs = DEFAULT_VERIFIED_STREAM_ADDONS.filter((d) =>
          ['stremio-desiflix', 'stremio-raghav-sources', 'stremio-cncverse-bridge'].includes(d.id)
        );
        const addedNew: StremioAddonConfig[] = [];
        for (const defAddon of newHindiDefs) {
          const n = normUrl(defAddon.manifestUrl);
          if (!existingIds.has(defAddon.id) && !existingUrls.has(n)) {
            addedNew.push({ ...defAddon, addedAt: Date.now() });
            existingIds.add(defAddon.id);
            existingUrls.add(n);
            changed = true;
          }
        }
        if (addedNew.length > 0) {
          nextList = [...addedNew, ...nextList];
        }

        // Ensure PlavioHD, DesiFlix, HdHub, CNCVerse, Bollywood Streams & Raghav Sources sit ahead of English P2P addons
        const isHindiAddonRank = (a: StremioAddonConfig): number => {
          const hay = `${a.id || ''} ${a.manifestUrl || ''}`.toLowerCase();
          if (hay.includes('plavio')) return 0;
          if (hay.includes('desiflix') || hay.includes('desitvhub')) return 1;
          if (hay.includes('hdhub')) return 2;
          if (hay.includes('cncverse')) return 3;
          if (hay.includes('bollywood')) return 4;
          if (hay.includes('raghav')) return 5;
          return 6;
        };
        const reordered = [...nextList].sort((a, b) => isHindiAddonRank(a) - isHindiAddonRank(b));
        if (reordered.some((item, idx) => item.id !== nextList[idx]?.id)) {
          nextList = reordered;
          changed = true;
        }
      }

      const animeStremioMigrationV1 = 'kinostream_anime_stremio_v1';
      if (localStorage.getItem(animeStremioMigrationV1) !== '1') {
        localStorage.setItem(animeStremioMigrationV1, '1');
        nextList = nextList.map((addon) => {
          const normM = normUrl(addon.manifestUrl);
          if (addon.id === 'stremio-torrentio' && !normM.includes('nyaasi')) {
            changed = true;
            return {
              ...addon,
              name: DEFAULT_TORRENTIO_ADDON.name,
              manifestUrl: DEFAULT_TORRENTIO_ADDON.manifestUrl,
              baseUrl: DEFAULT_TORRENTIO_ADDON.baseUrl,
              description: DEFAULT_TORRENTIO_ADDON.description,
            };
          }
          return addon;
        });
        const existingIds = new Set(nextList.map((a) => a.id));
        const existingUrls = new Set(nextList.map((a) => normUrl(a.manifestUrl)));
        const animeDefs = DEFAULT_VERIFIED_STREAM_ADDONS.filter((d) =>
          ['stremio-raghav-sources', 'stremio-aniscraper'].includes(d.id)
        );
        const toInsert: StremioAddonConfig[] = [];
        for (const defAddon of animeDefs) {
          const n = normUrl(defAddon.manifestUrl);
          if (!existingIds.has(defAddon.id) && !existingUrls.has(n)) {
            toInsert.push({ ...defAddon, enabled: true, addedAt: Date.now() });
            existingIds.add(defAddon.id);
            existingUrls.add(n);
            changed = true;
          }
        }
        if (toInsert.length > 0) {
          nextList = [...toInsert, ...nextList];
        }
      }

      const langCleanupMigrationV1 = 'kinostream_stremio_hindi_bn_eng_only_v1';
      if (localStorage.getItem(langCleanupMigrationV1) !== '1') {
        localStorage.setItem(langCleanupMigrationV1, '1');
        const foreignAddonRegex =
          /stremio-icv|ilcorsaroviola|stremio-italia|streamvix|latinobrid|mico-leao|spanish-streams|topx\.stremio|top-x|arabcity|brazuca-torrents|canales-deportivos|cinetorrent|fenixflix|froststream|animeflv|betor-v3|mist-sage|muvibox/i;
        const cleanedLang = nextList.filter(
          (addon) => !foreignAddonRegex.test(`${addon.id || ''} ${addon.name || ''} ${addon.manifestUrl || ''} ${addon.description || ''}`)
        );
        if (cleanedLang.length !== nextList.length) {
          nextList = cleanedLang;
          changed = true;
        }
      }

      if (changed) {
        this.saveStremioAddons(nextList);
      }
      return nextList;
    }
    localStorage.setItem(defaultFlagKey, '1');
    localStorage.setItem(workingPackFlagKey, '1');
    localStorage.setItem(hindiPackFlagKey, '1');
    localStorage.setItem(hindiPackFlagKeyV2, '1');
    localStorage.setItem(hindiPackFlagKeyV3, '1');
    localStorage.setItem(p2pFixedPackKeyV5, '1');
    localStorage.setItem('kinostream_plaviohd_migrated_v4', '1');
    localStorage.setItem('kinostream_plaviohd_migrated_v5', '1');
    localStorage.setItem(liveTvPackMigrationKeyV3, '1');
    localStorage.setItem(liveTvCricfyOnlyKey, '1');
    localStorage.setItem('kinostream_hindi_first_stremio_v6', '1');
    localStorage.setItem('kinostream_hindi_first_stremio_v7', '1');
    localStorage.setItem('kinostream_stremio_hindi_bn_eng_only_v1', '1');
    return window.__KINO_API_CONFIG__?.defaultStremioAddons || DEFAULT_STREMIO_ADDONS;
  },

  saveStremioAddons(addons: StremioAddonConfig[]): void {
    localStorage.setItem(KEYS.STREMIO_ADDONS, JSON.stringify(addons));
  },

  addStremioAddon(addon: StremioAddonConfig): StremioAddonConfig[] {
    const norm = (u: string) =>
      (u || '')
        .trim()
        .replace(/^stremio:\/\//i, 'https://')
        .replace(/\/+$/, '')
        .toLowerCase();
    const targetNorm = norm(addon.manifestUrl);
    const list = this.getStremioAddons().filter(
      (a) => a.id !== addon.id && norm(a.manifestUrl) !== targetNorm
    );
    const updated = [{ ...addon, addedAt: addon.addedAt || Date.now() }, ...list];
    this.saveStremioAddons(updated);
    return updated;
  },

  removeStremioAddon(id: string): StremioAddonConfig[] {
    const updated = this.getStremioAddons().filter((a) => a.id !== id);
    this.saveStremioAddons(updated);
    return updated;
  },

  toggleStremioAddon(id: string, enabled: boolean): StremioAddonConfig[] {
    const updated = this.getStremioAddons().map((a) =>
      a.id === id ? { ...a, enabled } : a
    );
    this.saveStremioAddons(updated);
    return updated;
  },

  getP2PTorrentEnabled(): boolean {
    const migrationKey = 'kinostream_fast_direct_nop2p_v1';
    if (localStorage.getItem(migrationKey) !== '1') {
      localStorage.setItem(migrationKey, '1');
      localStorage.setItem('kinostream_p2p_torrent_enabled', 'false');
      return false;
    }
    return localStorage.getItem('kinostream_p2p_torrent_enabled') === 'true';
  },

  setP2PTorrentEnabled(enabled: boolean): void {
    localStorage.setItem('kinostream_fast_direct_nop2p_v1', '1');
    localStorage.setItem('kinostream_p2p_torrent_enabled', String(enabled));
  },

  getP2PPrebufferSizeMb(): number {
    const val = parseInt(localStorage.getItem('kinostream_p2p_prebuffer_size_mb') || '2', 10);
    if (Number.isFinite(val) && val >= 2 && val <= 30) return val;
    return 2;
  },

  setP2PPrebufferSizeMb(mb: number): void {
    const clamped = Math.max(2, Math.min(30, Math.round(mb)));
    safeSetItem('kinostream_p2p_prebuffer_size_mb', String(clamped));
  },

  getPlayerBufferMb(): 25 | 50 | 75 | 100 {
    const raw = parseInt(localStorage.getItem(KEYS.PLAYER_BUFFER_MB) || '50', 10);
    if (raw === 25 || raw === 50 || raw === 75 || raw === 100) return raw;
    return 50;
  },

  setPlayerBufferMb(mb: 25 | 50 | 75 | 100): void {
    safeSetItem(KEYS.PLAYER_BUFFER_MB, String(mb));
  },

  getDnsProfile(): 'auto' | 'cloudflare' | 'google' | 'quad9' {
    const raw = localStorage.getItem('kinostream_dns_profile');
    if (raw === 'cloudflare' || raw === 'google' || raw === 'quad9' || raw === 'auto') {
      return raw;
    }
    return 'auto';
  },

  setDnsProfile(profile: 'auto' | 'cloudflare' | 'google' | 'quad9'): void {
    safeSetItem('kinostream_dns_profile', profile);
    fetch('/api/dns/set-mode', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ mode: profile }),
    }).catch(() => {});
  },

  getCustomBridgeServers(): CustomBridgeServer[] {
    return safeParse<CustomBridgeServer[]>(localStorage.getItem(KEYS.CUSTOM_BRIDGES), []);
  },

  saveCustomBridgeServers(servers: CustomBridgeServer[]): void {
    safeSetItem(KEYS.CUSTOM_BRIDGES, JSON.stringify(servers));
  },

  addCustomBridgeServer(server: CustomBridgeServer): CustomBridgeServer[] {
    const existing = this.getCustomBridgeServers().filter((s) => s.id !== server.id);
    const updated = [server, ...existing];
    this.saveCustomBridgeServers(updated);
    return updated;
  },

  removeCustomBridgeServer(id: string): CustomBridgeServer[] {
    const updated = this.getCustomBridgeServers().filter((s) => s.id !== id);
    this.saveCustomBridgeServers(updated);
    return updated;
  },

  toggleCustomBridgeServer(id: string, enabled: boolean): CustomBridgeServer[] {
    const updated = this.getCustomBridgeServers().map((s) =>
      s.id === id ? { ...s, enabled } : s
    );
    this.saveCustomBridgeServers(updated);
    return updated;
  },
};


