import {
  MusicTrack,
  MusicAlbum,
  MusicArtist,
  MusicPlaylist,
  MusicGenre,
  LyricsData,
  MusicQuality,
  FlixMusicDiscoverResponse,
} from '../types/music';

export interface TrendingResponse {
  trendingSongs: MusicTrack[];
  featuredAlbums: MusicAlbum[];
  popularArtists: MusicArtist[];
  playlists?: MusicPlaylist[];
  genres: MusicGenre[];
  recentlyPlayed: MusicTrack[];
}

export interface SearchResponse {
  query: string;
  songs: MusicTrack[];
  videos?: MusicTrack[];
  albums: MusicAlbum[];
  artists: MusicArtist[];
  playlists: MusicPlaylist[];
}

class MusicService {
  private likedKey = 'nocturne_liked_tracks_v1';
  private historyKey = 'nocturne_playback_history_v1';
  private playlistsKey = 'nocturne_custom_playlists_v1';
  private followedArtistsKey = 'nocturne_followed_artists_v1';
  private downloadedTracksKey = 'nocturne_downloaded_tracks_v1';
  private qualityKey = 'nocturne_audio_quality_v1';
  private lastfmKey = 'nocturne_lastfm_username_v1';
  private recentSearchesKey = 'metrolist_recent_searches_v1';
  private playCountsKey = 'metrolist_play_counts_v1';

  async getTrending(): Promise<TrendingResponse> {
    const res = await fetch('/api/music/trending');
    if (!res.ok) throw new Error('Failed to fetch trending music');
    return res.json();
  }

  async getFlixMusicDiscover(
    username?: string,
    country = 'us'
  ): Promise<FlixMusicDiscoverResponse> {
    const params = new URLSearchParams();
    const targetUser = (username !== undefined ? username : this.getLastFmUsername()).trim();
    if (targetUser) params.set('username', targetUser);
    if (country) params.set('country', country);
    const res = await fetch(`/api/music/flix-music/discover?${params.toString()}`);
    if (!res.ok) throw new Error('Failed to fetch YouTube Music charts');
    return res.json();
  }

  async search(
    query: string,
    type: 'all' | 'songs' | 'videos' | 'albums' | 'artists' | 'playlists' = 'all',
    signal?: AbortSignal
  ): Promise<SearchResponse> {
    const res = await fetch(`/api/music/search?q=${encodeURIComponent(query)}&type=${type}`, {
      signal,
    });
    if (!res.ok) throw new Error('Search request failed');
    return res.json();
  }

  async getSuggestions(
    query: string,
    signal?: AbortSignal
  ): Promise<{ queries: string[]; recommendedTracks: MusicTrack[] }> {
    const clean = query.trim();
    if (clean.length < 2) return { queries: [], recommendedTracks: [] };
    const res = await fetch(`/api/music/suggestions?q=${encodeURIComponent(clean)}`, { signal });
    if (!res.ok) return { queries: [], recommendedTracks: [] };
    return res.json();
  }

  async getSongDetails(id: string): Promise<MusicTrack> {
    const res = await fetch(`/api/music/details?id=${encodeURIComponent(id)}`);
    if (!res.ok) throw new Error('Failed to fetch song details');
    return res.json();
  }

  async resolveStream(
    title: string,
    artist: string,
    duration?: number,
    videoId?: string
  ): Promise<{
    sourceType?: 'youtube';
    directAudioUrl?: string;
    youtubeId?: string;
    youtubeIds?: string[];
    duration?: number;
    audioUrl?: string;
  }> {
    try {
      const params = new URLSearchParams({ title, artist });
      if (duration && duration > 0) params.set('duration', String(Math.round(duration)));
      if (videoId) params.set('videoId', videoId);
      const res = await fetch(`/api/music/resolve-stream?${params.toString()}`);
      if (!res.ok) return {};
      return await res.json();
    } catch {
      return {};
    }
  }

  async getRadioRecommendations(
    track: MusicTrack,
    excludeIds: string[] = [],
    signal?: AbortSignal
  ): Promise<{ genre: string; mood: string; language: string; tracks: MusicTrack[] }> {
    const params = new URLSearchParams({
      trackId: track.id,
      title: track.title,
      artist: track.artist,
      album: track.album || '',
    });
    if (track.genre) params.set('genre', track.genre);
    if (track.mood) params.set('mood', track.mood);
    if (track.language) params.set('language', track.language);
    if (excludeIds.length > 0) params.set('excludeIds', excludeIds.slice(0, 30).join(','));

    const res = await fetch(`/api/music/radio?${params.toString()}`, { signal });
    if (!res.ok) throw new Error('Failed to fetch radio recommendations');
    return res.json();
  }

  async getAlbumDetails(id: string, title?: string, artist?: string): Promise<MusicAlbum> {
    const params = new URLSearchParams({ id });
    if (title) params.set('title', title);
    if (artist) params.set('artist', artist);
    const res = await fetch(`/api/music/album?${params.toString()}`);
    if (!res.ok) throw new Error('Failed to fetch album details');
    return res.json();
  }

  async getPlaylistDetails(id: string): Promise<MusicPlaylist> {
    const res = await fetch(`/api/music/playlist?id=${encodeURIComponent(id)}`);
    if (!res.ok) throw new Error('Failed to fetch playlist details');
    return res.json();
  }

  async getArtistDetails(id: string, name?: string): Promise<MusicArtist> {
    const params = new URLSearchParams();
    if (id) params.set('id', id);
    if (name) params.set('name', name);
    const res = await fetch(`/api/music/artist?${params.toString()}`);
    if (!res.ok) throw new Error('Failed to fetch artist details');
    return res.json();
  }

  async getLyrics(
    track: string,
    artist?: string,
    songId?: string,
    duration?: number,
    provider?: string
  ): Promise<LyricsData> {
    const params = new URLSearchParams({
      track,
      artist: artist || '',
      id: songId || '',
      duration: String(duration || 0),
    });
    if (provider) params.set('provider', provider);
    const res = await fetch(`/api/music/lyrics?${params.toString()}`);
    if (!res.ok) throw new Error('Failed to fetch lyrics');
    return res.json();
  }

  // --- Local Storage Helpers ---

  getLikedTrackIds(): Set<string> {
    try {
      const raw = localStorage.getItem(this.likedKey);
      if (!raw) return new Set();
      return new Set(JSON.parse(raw));
    } catch {
      return new Set();
    }
  }

  toggleLikeTrack(track: MusicTrack): boolean {
    try {
      const ids = this.getLikedTrackIds();
      const liked = ids.has(track.id);
      if (liked) {
        ids.delete(track.id);
      } else {
        ids.add(track.id);
      }
      localStorage.setItem(this.likedKey, JSON.stringify(Array.from(ids)));

      const storeKey = 'nocturne_liked_tracks_catalog_v1';
      const existingRaw = localStorage.getItem(storeKey);
      const catalog: Record<string, MusicTrack> = existingRaw ? JSON.parse(existingRaw) : {};
      if (liked) {
        delete catalog[track.id];
      } else {
        catalog[track.id] = { ...track, isLiked: true };
      }
      localStorage.setItem(storeKey, JSON.stringify(catalog));

      return !liked;
    } catch {
      return false;
    }
  }

  getLikedTracks(): MusicTrack[] {
    try {
      const storeKey = 'nocturne_liked_tracks_catalog_v1';
      const existingRaw = localStorage.getItem(storeKey);
      if (!existingRaw) return [];
      const catalog: Record<string, MusicTrack> = JSON.parse(existingRaw);
      return Object.values(catalog);
    } catch {
      return [];
    }
  }

  getHistory(): MusicTrack[] {
    try {
      const raw = localStorage.getItem(this.historyKey);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  }

  addToHistory(track: MusicTrack) {
    try {
      const list = this.getHistory().filter((t) => t.id !== track.id);
      list.unshift(track);
      localStorage.setItem(this.historyKey, JSON.stringify(list.slice(0, 30)));
      const counts = this.getPlayCounts();
      counts[track.id] = (counts[track.id] || 0) + 1;
      localStorage.setItem(this.playCountsKey, JSON.stringify(counts));
    } catch {
      // ignore
    }
  }

  getPlayCounts(): Record<string, number> {
    try {
      const raw = localStorage.getItem(this.playCountsKey);
      return raw ? JSON.parse(raw) : {};
    } catch {
      return {};
    }
  }

  getRecentSearches(): string[] {
    try {
      const raw = localStorage.getItem(this.recentSearchesKey);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  }

  addRecentSearch(query: string): string[] {
    try {
      const clean = query.trim();
      if (!clean) return this.getRecentSearches();
      const next = [clean, ...this.getRecentSearches().filter((q) => q.toLowerCase() !== clean.toLowerCase())].slice(0, 12);
      localStorage.setItem(this.recentSearchesKey, JSON.stringify(next));
      return next;
    } catch {
      return [];
    }
  }

  clearRecentSearches(): string[] {
    try {
      localStorage.removeItem(this.recentSearchesKey);
    } catch {
      // ignore
    }
    return [];
  }

  getCustomPlaylists(): MusicPlaylist[] {
    try {
      const raw = localStorage.getItem(this.playlistsKey);
      if (!raw) {
        const defaultPl: MusicPlaylist = {
          id: 'recently-added',
          title: 'Recently Added',
          creator: 'You',
          description: 'Your personal mix of saved hits and newly added tracks',
          coverUrl: '',
          trackCount: 0,
          tracks: [],
        };
        localStorage.setItem(this.playlistsKey, JSON.stringify([defaultPl]));
        return [defaultPl];
      }
      return JSON.parse(raw);
    } catch {
      return [];
    }
  }

  saveCustomPlaylists(playlists: MusicPlaylist[]) {
    try {
      localStorage.setItem(this.playlistsKey, JSON.stringify(playlists));
    } catch {
      // ignore
    }
  }

  addTrackToCustomPlaylist(playlistId: string, track: MusicTrack): MusicPlaylist | null {
    const playlists = this.getCustomPlaylists();
    const idx = playlists.findIndex((p) => p.id === playlistId);
    if (idx < 0) return null;
    const pl = playlists[idx];
    const exists = pl.tracks.some((t) => t.id === track.id);
    if (!exists) {
      pl.tracks = [track, ...pl.tracks];
      pl.trackCount = pl.tracks.length;
      if (!pl.coverUrl && track.coverUrl) {
        pl.coverUrl = track.coverUrl;
      }
      this.saveCustomPlaylists(playlists);
    }
    return { ...pl };
  }

  removeTrackFromCustomPlaylist(playlistId: string, trackId: string): MusicPlaylist | null {
    const playlists = this.getCustomPlaylists();
    const idx = playlists.findIndex((p) => p.id === playlistId);
    if (idx < 0) return null;
    const pl = playlists[idx];
    pl.tracks = pl.tracks.filter((t) => t.id !== trackId);
    pl.trackCount = pl.tracks.length;
    this.saveCustomPlaylists(playlists);
    return { ...pl };
  }

  getFollowedArtistIds(): Set<string> {
    try {
      const raw = localStorage.getItem(this.followedArtistsKey);
      return raw ? new Set(JSON.parse(raw)) : new Set();
    } catch {
      return new Set();
    }
  }

  toggleFollowArtist(artistId: string): boolean {
    try {
      const set = this.getFollowedArtistIds();
      const followed = set.has(artistId);
      if (followed) {
        set.delete(artistId);
      } else {
        set.add(artistId);
      }
      localStorage.setItem(this.followedArtistsKey, JSON.stringify(Array.from(set)));
      return !followed;
    } catch {
      return false;
    }
  }

  getPreferredQuality(): MusicQuality {
    try {
      const q = localStorage.getItem(this.qualityKey) as MusicQuality;
      return q === '160' || q === '96' ? q : '320';
    } catch {
      return '320';
    }
  }

  setPreferredQuality(quality: MusicQuality) {
    try {
      localStorage.setItem(this.qualityKey, quality);
    } catch {
      // ignore
    }
  }

  getDownloadedTracks(): MusicTrack[] {
    try {
      const raw = localStorage.getItem(this.downloadedTracksKey);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  }

  addDownloadedTrack(track: MusicTrack) {
    try {
      const list = this.getDownloadedTracks().filter((t) => t.id !== track.id);
      list.unshift(track);
      localStorage.setItem(this.downloadedTracksKey, JSON.stringify(list));
    } catch {
      // ignore
    }
  }

  removeDownloadedTrack(trackId: string) {
    try {
      const list = this.getDownloadedTracks().filter((t) => t.id !== trackId);
      localStorage.setItem(this.downloadedTracksKey, JSON.stringify(list));
    } catch {
      // ignore
    }
  }

  getAutoplayEnabled(): boolean {
    try {
      const raw = localStorage.getItem('nocturne_autoplay_radio_v1');
      return raw === null ? true : raw === 'true';
    } catch {
      return true;
    }
  }

  setAutoplayEnabled(enabled: boolean) {
    try {
      localStorage.setItem('nocturne_autoplay_radio_v1', String(enabled));
    } catch {
      // ignore
    }
  }

  getLastFmUsername(): string {
    try {
      return localStorage.getItem(this.lastfmKey) || '';
    } catch {
      return '';
    }
  }

  setLastFmUsername(username: string) {
    try {
      const clean = username.trim();
      if (clean) {
        localStorage.setItem(this.lastfmKey, clean);
      } else {
        localStorage.removeItem(this.lastfmKey);
      }
    } catch {
      // ignore
    }
  }
}

export const musicService = new MusicService();

