import React, { useState, useEffect, useMemo } from 'react';
import {
  Heart,
  Download,
  History,
  Flame,
  Plus,
  Play,
  Radio,
  Check,
  ArrowUpDown,
  LayoutGrid,
  List,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { MusicTrack, MusicPlaylist, FlixMusicDiscoverResponse } from '../../types/music';
import { useMetrolistPalette } from '../../utils/metrolistPalette';
import { MusicArtwork } from './MusicArtwork';

type LibFilter = 'all' | 'playlists' | 'songs' | 'albums' | 'artists';

export const MusicLibraryScreen: React.FC = () => {
  const {
    currentTrack,
    likedTrackIds,
    openPlaylistView,
    openArtistView,
    playTrack,
  } = useMusic();

  const palette = useMetrolistPalette(currentTrack?.coverUrl);

  const [filter, setFilter] = useState<LibFilter>('all');
  const [sortAZ, setSortAZ] = useState(false);
  const [gridView, setGridView] = useState(false);

  const [likedTracks, setLikedTracks] = useState<MusicTrack[]>([]);
  const [downloadedTracks, setDownloadedTracks] = useState<MusicTrack[]>([]);
  const [historyTracks, setHistoryTracks] = useState<MusicTrack[]>([]);
  const [customPlaylists, setCustomPlaylists] = useState<MusicPlaylist[]>([]);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [newPlaylistTitle, setNewPlaylistTitle] = useState('');
  const [lastfmInput, setLastfmInput] = useState(() => musicService.getLastFmUsername());
  const [flixDiscover, setFlixDiscover] = useState<FlixMusicDiscoverResponse | null>(null);
  const [syncingLastFm, setSyncingLastFm] = useState(false);

  const refreshData = () => {
    setLikedTracks(musicService.getLikedTracks());
    setDownloadedTracks(musicService.getDownloadedTracks());
    setHistoryTracks(musicService.getHistory());
    setCustomPlaylists(musicService.getCustomPlaylists());
  };

  useEffect(() => {
    refreshData();
  }, [likedTrackIds]);

  useEffect(() => {
    musicService
      .getFlixMusicDiscover()
      .then((res) => setFlixDiscover(res))
      .catch(() => {});
  }, []);

  const topPlayedTracks = useMemo(() => {
    const counts = musicService.getPlayCounts();
    const map = new Map<string, MusicTrack>();
    for (const t of [...historyTracks, ...likedTracks, ...downloadedTracks]) {
      if (!map.has(t.id)) map.set(t.id, t);
    }
    return Array.from(map.values()).sort((a, b) => (counts[b.id] || 0) - (counts[a.id] || 0));
  }, [historyTracks, likedTracks, downloadedTracks]);

  const allSavedSongs = useMemo(() => {
    const map = new Map<string, MusicTrack>();
    for (const t of [...likedTracks, ...downloadedTracks, ...historyTracks]) {
      if (!map.has(t.id)) map.set(t.id, t);
    }
    const arr = Array.from(map.values());
    return sortAZ ? arr.sort((a, b) => a.title.localeCompare(b.title)) : arr;
  }, [likedTracks, downloadedTracks, historyTracks, sortAZ]);

  const sortedPlaylists = useMemo(() => {
    const arr = [...customPlaylists];
    return sortAZ ? arr.sort((a, b) => a.title.localeCompare(b.title)) : arr;
  }, [customPlaylists, sortAZ]);

  const artistsList = useMemo(() => {
    const base = [
      {
        id: 'itunes-art-390647681',
        name: 'Sabrina Carpenter',
        img: 'https://is1-ssl.mzstatic.com/image/thumb/Music221/v4/a1/1c/ca/a11ccab6-7d4c-e041-d028-998bcebeb709/24UMGIM61704.rgb.jpg/600x600bb.jpg',
      },
      {
        id: '459320',
        name: 'Arijit Singh',
        img: 'https://c.saavncdn.com/artists/Arijit_Singh_004_20241118063717_500x500.jpg',
      },
      {
        id: 'itunes-art-479756766',
        name: 'The Weeknd',
        img: 'https://c.saavncdn.com/artists/The_Weeknd_500x500.jpg',
      },
      {
        id: 'itunes-art-183313439',
        name: 'Ed Sheeran',
        img: 'https://c.saavncdn.com/artists/Ed_Sheeran_500x500.jpg',
      },
    ];
    return sortAZ ? [...base].sort((a, b) => a.name.localeCompare(b.name)) : base;
  }, [sortAZ]);

  const handleSaveLastFm = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = lastfmInput.trim();
    musicService.setLastFmUsername(cleaned);
    setSyncingLastFm(true);
    try {
      const res = await musicService.getFlixMusicDiscover(cleaned);
      setFlixDiscover(res);
    } catch {
      // ignore transient error
    } finally {
      setSyncingLastFm(false);
    }
  };

  const handleCreatePlaylist = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newPlaylistTitle.trim()) return;

    const newPl: MusicPlaylist = {
      id: `pl-${Date.now()}`,
      title: newPlaylistTitle.trim(),
      creator: 'You',
      coverUrl: '',
      trackCount: 0,
      tracks: [],
    };

    const updated = [newPl, ...customPlaylists];
    musicService.saveCustomPlaylists(updated);
    setCustomPlaylists(updated);
    setNewPlaylistTitle('');
    setShowCreateModal(false);
  };

  return (
    <div className="min-h-screen bg-black pb-36 pt-4 px-4 sm:px-6 text-white">
      <div className="max-w-5xl mx-auto space-y-6">
        {/* Header Row: Title + Sort / View Mode / New Playlist */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h1 className="font-metrolist-serif text-2xl sm:text-3xl font-bold tracking-tight">
              Library
            </h1>
            <p className="text-xs text-white/55 mt-0.5">
              Playlists, liked songs, downloads & top plays
            </p>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => setSortAZ((s) => !s)}
              className="h-10 px-3.5 rounded-full bg-[#141418] hover:bg-[#1E1E24] text-xs font-semibold text-white/85 flex items-center gap-1.5 outline-none"
            >
              <ArrowUpDown className="h-3.5 w-3.5" />
              <span>{sortAZ ? 'A–Z' : 'Recent'}</span>
            </button>

            <button
              type="button"
              onClick={() => setGridView((g) => !g)}
              aria-label="Toggle layout view"
              className="h-10 w-10 rounded-full bg-[#141418] hover:bg-[#1E1E24] flex items-center justify-center text-white/85 outline-none"
            >
              {gridView ? <List className="h-4 w-4" /> : <LayoutGrid className="h-4 w-4" />}
            </button>

            <button
              type="button"
              onClick={() => setShowCreateModal(true)}
              style={{
                backgroundColor: palette.accentContainer,
                color: palette.onAccentContent,
              }}
              className="h-10 px-4 rounded-full text-xs font-bold flex items-center gap-1.5 shadow-md whitespace-nowrap outline-none"
            >
              <Plus className="h-4 w-4" />
              <span>New</span>
            </button>
          </div>
        </div>

        {/* Filter Chips: All | Playlists | Songs | Albums | Artists */}
        <div className="flex items-center gap-2 overflow-x-auto no-scrollbar pb-1">
          {(
            [
              { id: 'all', label: 'All' },
              { id: 'playlists', label: 'Playlists' },
              { id: 'songs', label: 'Songs' },
              { id: 'albums', label: 'Albums' },
              { id: 'artists', label: 'Artists' },
            ] as const
          ).map((chip) => {
            const active = filter === chip.id;
            return (
              <button
                key={chip.id}
                type="button"
                onClick={() => setFilter(chip.id)}
                style={
                  active
                    ? {
                        backgroundColor: palette.accentContainer,
                        color: palette.onAccentContent,
                      }
                    : undefined
                }
                className={`h-9 px-4 rounded-full text-xs font-semibold whitespace-nowrap shrink-0 transition-colors outline-none ${
                  active ? 'shadow-sm' : 'bg-[#141418] text-white/75 hover:bg-[#1E1E24] hover:text-white'
                }`}
              >
                {chip.label}
              </button>
            );
          })}
        </div>

        {/* 4 Smart Metrolist Auto-Playlists (Liked | Downloaded | Top Songs | History) */}
        {(filter === 'all' || filter === 'playlists') && (
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            <button
              type="button"
              onClick={() =>
                openPlaylistView({
                  id: 'liked-songs',
                  title: 'Liked Songs',
                  creator: 'You',
                  description: 'Tracks you liked.',
                  coverUrl: likedTracks[0]?.coverUrl || '',
                  trackCount: likedTracks.length,
                  tracks: likedTracks,
                })
              }
              className="p-4 rounded-2xl bg-[#131317] hover:bg-[#1B1B22] text-left transition-colors outline-none"
            >
              <div
                style={{
                  backgroundColor: palette.tonalContainer,
                  color: palette.accentContainer,
                }}
                className="h-10 w-10 rounded-xl flex items-center justify-center mb-3"
              >
                <Heart className="h-5 w-5 fill-current" />
              </div>
              <h3 className="text-sm font-semibold text-white">Liked</h3>
              <p className="text-xs text-white/55 mt-0.5 tabular-nums">
                {likedTracks.length} songs
              </p>
            </button>

            <button
              type="button"
              onClick={() =>
                openPlaylistView({
                  id: 'downloaded-songs',
                  title: 'Downloaded',
                  creator: 'Device Storage',
                  description: 'Offline cached tracks.',
                  coverUrl: downloadedTracks[0]?.coverUrl || '',
                  trackCount: downloadedTracks.length,
                  tracks: downloadedTracks,
                })
              }
              className="p-4 rounded-2xl bg-[#131317] hover:bg-[#1B1B22] text-left transition-colors outline-none"
            >
              <div
                style={{
                  backgroundColor: palette.tonalContainer,
                  color: palette.accentContainer,
                }}
                className="h-10 w-10 rounded-xl flex items-center justify-center mb-3"
              >
                <Download className="h-5 w-5" />
              </div>
              <h3 className="text-sm font-semibold text-white">Downloaded</h3>
              <p className="text-xs text-white/55 mt-0.5 tabular-nums">
                {downloadedTracks.length} songs
              </p>
            </button>

            <button
              type="button"
              onClick={() =>
                openPlaylistView({
                  id: 'top-songs',
                  title: 'My Top Songs',
                  creator: 'Most Played',
                  description: 'Your most frequently played tracks.',
                  coverUrl: topPlayedTracks[0]?.coverUrl || '',
                  trackCount: topPlayedTracks.length,
                  tracks: topPlayedTracks,
                })
              }
              className="p-4 rounded-2xl bg-[#131317] hover:bg-[#1B1B22] text-left transition-colors outline-none"
            >
              <div
                style={{
                  backgroundColor: palette.tonalContainer,
                  color: palette.accentContainer,
                }}
                className="h-10 w-10 rounded-xl flex items-center justify-center mb-3"
              >
                <Flame className="h-5 w-5" />
              </div>
              <h3 className="text-sm font-semibold text-white">Top Songs</h3>
              <p className="text-xs text-white/55 mt-0.5 tabular-nums">
                {topPlayedTracks.length} songs
              </p>
            </button>

            <button
              type="button"
              onClick={() =>
                openPlaylistView({
                  id: 'history-songs',
                  title: 'Listening History',
                  creator: 'Recent Session',
                  description: 'Recently played tracks.',
                  coverUrl: historyTracks[0]?.coverUrl || '',
                  trackCount: historyTracks.length,
                  tracks: historyTracks,
                })
              }
              className="p-4 rounded-2xl bg-[#131317] hover:bg-[#1B1B22] text-left transition-colors outline-none"
            >
              <div
                style={{
                  backgroundColor: palette.tonalContainer,
                  color: palette.accentContainer,
                }}
                className="h-10 w-10 rounded-xl flex items-center justify-center mb-3"
              >
                <History className="h-5 w-5" />
              </div>
              <h3 className="text-sm font-semibold text-white">History</h3>
              <p className="text-xs text-white/55 mt-0.5 tabular-nums">
                {historyTracks.length} played
              </p>
            </button>
          </div>
        )}

        {/* Custom Playlists */}
        {(filter === 'all' || filter === 'playlists') && sortedPlaylists.length > 0 && (
          <section className="space-y-3">
            <h2 className="font-metrolist-serif text-lg font-bold text-white">Playlists</h2>
            <div className={gridView ? 'grid grid-cols-2 sm:grid-cols-4 gap-3' : 'space-y-1'}>
              {sortedPlaylists.map((pl) =>
                gridView ? (
                  <div
                    key={pl.id}
                    onClick={() => openPlaylistView(pl)}
                    className="cursor-pointer space-y-2"
                  >
                    <MusicArtwork
                      src={pl.coverUrl || pl.tracks[0]?.coverUrl}
                      alt={pl.title}
                      variant="rounded"
                      className="w-full aspect-square rounded-2xl"
                    />
                    <h4 className="text-sm font-semibold text-white truncate">{pl.title}</h4>
                    <p className="text-xs text-white/55 tabular-nums">
                      {pl.tracks?.length || pl.trackCount || 0} tracks
                    </p>
                  </div>
                ) : (
                  <div
                    key={pl.id}
                    onClick={() => openPlaylistView(pl)}
                    className="px-2 py-2 rounded-2xl hover:bg-white/[0.05] flex items-center justify-between gap-3 cursor-pointer transition-colors"
                  >
                    <div className="flex items-center gap-3.5 min-w-0 flex-1 overflow-hidden">
                      <MusicArtwork
                        src={pl.coverUrl || pl.tracks[0]?.coverUrl}
                        alt={pl.title}
                        variant="square"
                        className="h-12 w-12 rounded-xl shrink-0"
                      />
                      <div className="min-w-0 flex-1 overflow-hidden">
                        <h4 className="text-sm font-semibold text-white truncate">{pl.title}</h4>
                        <p className="text-xs text-white/55 mt-0.5 tabular-nums">
                          {pl.tracks?.length || pl.trackCount || 0} tracks
                        </p>
                      </div>
                    </div>
                    <div
                      style={{
                        backgroundColor: palette.tonalContainer,
                        color: palette.onTonalContent,
                      }}
                      className="h-10 w-10 rounded-full flex items-center justify-center shrink-0"
                    >
                      <Play className="h-4 w-4 fill-current translate-x-[1px]" />
                    </div>
                  </div>
                )
              )}
            </div>
          </section>
        )}

        {/* Saved Songs View */}
        {filter === 'songs' && (
          <section className="space-y-3">
            <h2 className="font-metrolist-serif text-lg font-bold text-white">Saved Songs</h2>
            {allSavedSongs.length === 0 ? (
              <p className="text-xs text-white/50 py-6">Like or play songs to build your library.</p>
            ) : (
              <div className="space-y-1.5">
                {allSavedSongs.map((t) => (
                  <div
                    key={t.id}
                    onClick={() => playTrack(t, allSavedSongs)}
                    className="p-2.5 rounded-2xl hover:bg-[#14141A] flex items-center justify-between gap-3 cursor-pointer transition-colors"
                  >
                    <div className="flex items-center gap-3 min-w-0 flex-1 overflow-hidden">
                      <MusicArtwork
                        src={t.coverUrl}
                        alt={t.title}
                        variant="square"
                        className="h-12 w-12 rounded-xl shrink-0"
                      />
                      <div className="min-w-0 flex-1 overflow-hidden">
                        <h4 className="text-sm font-semibold text-white truncate">{t.title}</h4>
                        <p className="text-xs text-white/60 truncate">{t.artist}</p>
                      </div>
                    </div>
                    <span className="text-xs font-mono-tabular text-white/50 shrink-0">
                      {t.durationFormatted}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </section>
        )}

        {/* Albums View */}
        {filter === 'albums' && flixDiscover?.topAlbums && (
          <section className="space-y-3">
            <h2 className="font-metrolist-serif text-lg font-bold text-white">Albums</h2>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
              {flixDiscover.topAlbums.slice(0, 8).map((alb) => (
                <div
                  key={alb.id}
                  onClick={() =>
                    openPlaylistView({
                      id: alb.id,
                      title: alb.title,
                      creator: alb.artist,
                      coverUrl: alb.coverUrl,
                      trackCount: alb.songCount || 8,
                      tracks: [],
                      isAlbum: true,
                      year: alb.year,
                    })
                  }
                  className="cursor-pointer space-y-2"
                >
                  <MusicArtwork
                    src={alb.coverUrl}
                    alt={alb.title}
                    variant="rounded"
                    className="w-full aspect-square rounded-2xl"
                  />
                  <h4 className="text-xs sm:text-sm font-semibold text-white truncate">
                    {alb.title}
                  </h4>
                  <p className="text-xs text-white/55 truncate">{alb.artist}</p>
                </div>
              ))}
            </div>
          </section>
        )}

        {/* Artists Section */}
        {(filter === 'all' || filter === 'artists') && (
          <section className="space-y-3">
            <h2 className="font-metrolist-serif text-lg font-bold text-white">Artists</h2>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
              {artistsList.map((art) => (
                <button
                  key={art.id}
                  type="button"
                  onClick={() => openArtistView(art.id, art.name)}
                  className="p-3 rounded-2xl hover:bg-white/[0.04] text-center transition-colors outline-none"
                >
                  <MusicArtwork
                    src={art.img}
                    alt={art.name}
                    variant="circle"
                    className="h-24 w-24 mx-auto mb-2.5"
                  />
                  <h4 className="text-xs font-semibold text-white truncate">{art.name}</h4>
                  <p className="text-[11px] text-white/55 mt-0.5">Artist</p>
                </button>
              ))}
            </div>
          </section>
        )}

        {/* Flix-Music Discovery & Last.fm Sync Card */}
        <section className="p-5 rounded-3xl bg-[#131317] space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <div
                style={{
                  backgroundColor: palette.tonalContainer,
                  color: palette.accentContainer,
                }}
                className="h-10 w-10 rounded-2xl flex items-center justify-center shrink-0"
              >
                <Radio className="h-5 w-5" />
              </div>
              <div>
                <h2 className="font-metrolist-serif text-base font-bold text-white">
                  Charts & Last.fm Sync
                </h2>
                <p className="text-xs text-white/55">
                  Link Last.fm username or open Global Charts
                </p>
              </div>
            </div>

            {flixDiscover && flixDiscover.topTracks.length > 0 && (
              <button
                type="button"
                onClick={() =>
                  openPlaylistView({
                    id: 'flixmusic-global-top',
                    title: 'Global Charts',
                    creator: 'Flix-Music',
                    description: 'Top global tracks & direct audio',
                    coverUrl: flixDiscover.topTracks[0]?.coverUrl || '',
                    trackCount: flixDiscover.topTracks.length,
                    tracks: flixDiscover.topTracks,
                  })
                }
                style={{
                  backgroundColor: palette.accentContainer,
                  color: palette.onAccentContent,
                }}
                className="h-9 px-4 rounded-full text-xs font-bold flex items-center gap-1.5"
              >
                <Play className="h-3.5 w-3.5 fill-current" />
                <span>Open Charts</span>
              </button>
            )}
          </div>

          <form onSubmit={handleSaveLastFm} className="flex items-center gap-2.5">
            <input
              type="text"
              value={lastfmInput}
              onChange={(e) => setLastfmInput(e.target.value)}
              placeholder="Last.fm username (optional)"
              className="flex-1 h-11 px-4 rounded-full bg-[#1B1B22] text-white text-xs placeholder-white/40 focus:outline-none focus:ring-1 focus:ring-white/30"
            />
            <button
              type="submit"
              disabled={syncingLastFm}
              style={{
                backgroundColor: palette.accentContainer,
                color: palette.onAccentContent,
              }}
              className="h-11 px-5 rounded-full disabled:opacity-60 text-xs font-bold flex items-center gap-1.5 shrink-0"
            >
              {syncingLastFm ? (
                <span>Syncing...</span>
              ) : (
                <>
                  <Check className="h-3.5 w-3.5" />
                  <span>Save</span>
                </>
              )}
            </button>
          </form>

          {flixDiscover && flixDiscover.lastfmTracks.length > 0 && (
            <div className="space-y-2 pt-1">
              <p className="text-xs font-semibold text-white/75">
                Recent Last.fm Tracks · {flixDiscover.lastfmUsername}
              </p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                {flixDiscover.lastfmTracks.slice(0, 6).map((t) => (
                  <button
                    key={t.id}
                    type="button"
                    onClick={() =>
                      playTrack(t, flixDiscover.lastfmTracks, {
                        type: 'playlist',
                        label: `Last.fm · ${flixDiscover.lastfmUsername}`,
                      })
                    }
                    className="p-2.5 rounded-2xl bg-[#1A1A20] hover:bg-[#22222B] flex items-center gap-3 text-left transition-colors"
                  >
                    <MusicArtwork
                      src={t.coverUrl}
                      alt={t.title}
                      variant="square"
                      className="h-10 w-10 rounded-xl shrink-0"
                    />
                    <div className="min-w-0 flex-1 overflow-hidden">
                      <p className="text-xs font-semibold text-white truncate">{t.title}</p>
                      <p className="text-[11px] text-white/55 truncate">{t.artist}</p>
                    </div>
                  </button>
                ))}
              </div>
            </div>
          )}
        </section>

        {/* Create Playlist Modal */}
        {showCreateModal && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/85">
            <form
              onSubmit={handleCreatePlaylist}
              className="w-full max-w-sm rounded-3xl bg-[#141418] border border-white/10 p-6 shadow-2xl text-white space-y-4"
            >
              <h3 className="font-metrolist-serif text-lg font-bold">New Playlist</h3>
              <input
                type="text"
                autoFocus
                placeholder="Playlist name (e.g. Late Night)"
                value={newPlaylistTitle}
                onChange={(e) => setNewPlaylistTitle(e.target.value)}
                className="w-full px-4 py-3 rounded-2xl bg-[#1D1D24] text-white text-sm focus:outline-none focus:ring-1 focus:ring-white/30"
              />
              <div className="flex items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setShowCreateModal(false)}
                  className="h-10 px-4 rounded-full text-xs font-semibold text-white/65 hover:text-white"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  style={{
                    backgroundColor: palette.accentContainer,
                    color: palette.onAccentContent,
                  }}
                  className="h-10 px-6 rounded-full text-xs font-bold shadow"
                >
                  Create
                </button>
              </div>
            </form>
          </div>
        )}
      </div>
    </div>
  );
};
