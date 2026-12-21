export interface MusicTrack {
  id: string;
  title: string;
  artist: string;
  artistId?: string;
  album: string;
  albumId?: string;
  duration: number; // Duration in seconds
  durationFormatted: string; // e.g. "3:45"
  coverUrl: string; // High-res image
  audioUrl: string; // 320kbps direct stream
  audioUrl160?: string;
  audioUrl96?: string;
  releaseYear?: string;
  language?: string;
  hasLyrics?: boolean;
  plays?: string;
  isLiked?: boolean;
  sourceType?: 'youtube' | 'itunes' | 'flix-music';
  youtubeId?: string;
  youtubeIds?: string[];
  isVideo?: boolean;
  score?: number;
  genre?: string;
  mood?: string;
  trackNumber?: number;
}

export interface MusicAlbum {
  id: string;
  title: string;
  artist: string;
  artistId?: string;
  coverUrl: string;
  year?: string;
  songCount?: number;
  songs?: MusicTrack[];
  genre?: string;
}

export interface MusicArtist {
  id: string;
  name: string;
  imageUrl: string;
  monthlyListeners?: string;
  followers?: string;
  bio?: string;
  popularTracks: MusicTrack[];
  albums: MusicAlbum[];
  isFollowed?: boolean;
}

export interface MusicPlaylist {
  id: string;
  title: string;
  creator: string;
  description?: string;
  coverUrl: string;
  trackCount: number;
  durationFormatted?: string;
  tracks: MusicTrack[];
  isAlbum?: boolean;
  year?: string;
}

export interface FlixMusicDiscoverResponse {
  providerName: string;
  country: string;
  lastfmUsername?: string;
  lastfmConnected: boolean;
  topTracks: MusicTrack[];
  trendingTracks: MusicTrack[];
  audiusTracks: MusicTrack[];
  topAlbums: MusicAlbum[];
  playlists: MusicPlaylist[];
  lastfmTracks: MusicTrack[];
}

export type PlaybackContextType = 'single' | 'album' | 'playlist' | 'artist' | 'radio';

export interface PlaybackContextInfo {
  type: PlaybackContextType;
  label: string;
  albumId?: string;
  playlistId?: string;
}

export interface MusicGenre {
  id: string;
  name: string;
  color: string;
  query: string;
  iconName?: string;
}

export interface WordTiming {
  text: string;
  time: number; // in seconds
  endTime?: number;
  spaceBefore?: boolean;
  hasTrailingSpace?: boolean;
}

export type LyricsGranularity = 'syllable' | 'word' | 'line' | 'plain';

export type LyricsAnimationMode = 'NONE' | 'FADE' | 'KARAOKE' | 'GLOW' | 'APPLE' | 'SLIDE';

export type LyricsProviderSource =
  | 'Paxsenix'
  | 'BetterLyrics'
  | 'LyricsPlus'
  | 'Unison'
  | 'SimpMusic'
  | 'LrcLib'
  | 'KuGou'
  | 'YouTube Music';

export interface SyncedLyricLine {
  time: number; // in seconds
  endTime?: number;
  text: string;
  words?: WordTiming[];
  singer?: string;
  isBackground?: boolean;
  transliteration?: string;
}

export interface LyricsData {
  synced: boolean;
  hasWordSync?: boolean;
  granularity?: LyricsGranularity;
  provider?: LyricsProviderSource;
  language?: string;
  lines: SyncedLyricLine[];
  plainLyrics?: string;
  sourceUrl?: string;
}

export type MusicQuality = '320' | '160' | '96';
export type RepeatMode = 'off' | 'all' | 'one';

export type MusicViewMode =
  | 'home'
  | 'search'
  | 'library'
  | 'playlist'
  | 'artist'
  | 'player'
  | 'queue'
  | 'lyrics';

export type AudioOutputCategory = 'bluetooth' | 'external' | 'wired' | 'speaker';

export interface AudioOutputDevice {
  deviceId: string;
  label: string;
  category: AudioOutputCategory;
  isExternal: boolean;
  isDefault: boolean;
  source: 'media-devices' | 'web-bluetooth';
}


