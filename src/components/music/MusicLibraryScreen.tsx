import React, { useState, useEffect } from 'react';
import { motion } from 'motion/react';
import {
  ListMusic,
  Heart,
  Download,
  History,
  Plus,
  Play,
  Radio,
  Check,
} from 'lucide-react';
import { useMusic } from '../../state/MusicContext';
import { musicService } from '../../services/musicService';
import { MusicTrack, MusicPlaylist, FlixMusicDiscoverResponse } from '../../types/music';
import { MusicArtwork } from './MusicArtwork';

export const MusicLibraryScreen: React.FC = () => {
  const {
    likedTrackIds,
    openPlaylistView,
    openArtistView,
    playTrack,
  } = useMusic();

  const [activeTab, setActiveTab] = useState<'playlists' | 'artists'>('playlists');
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
    <div className="min-h-screen bg-[#100E14] pb-36 pt-5 px-5 sm:px-8">
      <div className="max-w-5xl mx-auto text-white space-y-6">
        {/* Title & New Playlist */}
        <div className="flex items-center justify-between gap-3">
          <div>
            <h1 className="font-display text-3xl font-semibold tracking-tight">Library</h1>
            <p className="text-xs text-slate-400 mt-0.5">
              Playlists, saved tracks, downloads & history
            </p>
          </div>

          <motion.button
            whileTap={{ scale: 0.94 }}
            type="button"
            onClick={() => setShowCreateModal(true)}
            className="h-11 px-5 rounded-full bg-[#5842B8] hover:bg-[#664FD0] text-white text-xs font-semibold flex items-center gap-1.5 shadow-lg transition-colors whitespace-nowrap shrink-0"
          >
            <Plus className="h-4 w-4" />
            <span>New Playlist</span>
          </motion.button>
        </div>

        {/* 4 Quick Collection Cards */}
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
          <motion.div
            whileTap={{ scale: 0.96 }}
            onClick={() => {
              if (customPlaylists.length > 0) {
                openPlaylistView(customPlaylists[0]);
              } else {
                setShowCreateModal(true);
              }
            }}
            className="p-4 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors"
          >
            <div className="h-10 w-10 rounded-2xl bg-[#3E2F82] flex items-center justify-center text-[#DFD7FF] mb-3">
              <ListMusic className="h-5 w-5" />
            </div>
            <h3 className="text-sm font-semibold text-white">Recently Added</h3>
            <p className="text-xs text-slate-400 mt-0.5 tabular-nums">
              {customPlaylists.length} Playlists
            </p>
          </motion.div>

          <motion.div
            whileTap={{ scale: 0.96 }}
            onClick={() =>
              openPlaylistView({
                id: 'liked-songs',
                title: 'Liked Songs',
                creator: 'You',
                description: 'All your favorite saved tracks in one place.',
                coverUrl: likedTracks[0]?.coverUrl || '',
                trackCount: likedTracks.length,
                tracks: likedTracks,
              })
            }
            className="p-4 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors"
          >
            <div className="h-10 w-10 rounded-2xl bg-rose-500/20 flex items-center justify-center text-rose-400 mb-3">
              <Heart className="h-5 w-5 fill-current" />
            </div>
            <h3 className="text-sm font-semibold text-white">Liked Songs</h3>
            <p className="text-xs text-slate-400 mt-0.5 tabular-nums">
              {likedTracks.length} Songs
            </p>
          </motion.div>

          <motion.div
            whileTap={{ scale: 0.96 }}
            onClick={() =>
              openPlaylistView({
                id: 'downloaded-songs',
                title: 'Downloaded Music',
                creator: 'Device Storage',
                description: 'Cached 320kbps tracks saved for quick access.',
                coverUrl: downloadedTracks[0]?.coverUrl || '',
                trackCount: downloadedTracks.length,
                tracks: downloadedTracks,
              })
            }
            className="p-4 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors"
          >
            <div className="h-10 w-10 rounded-2xl bg-emerald-500/20 flex items-center justify-center text-emerald-400 mb-3">
              <Download className="h-5 w-5" />
            </div>
            <h3 className="text-sm font-semibold text-white">Saved</h3>
            <p className="text-xs text-slate-400 mt-0.5 tabular-nums">
              {downloadedTracks.length} Songs
            </p>
          </motion.div>

          <motion.div
            whileTap={{ scale: 0.96 }}
            onClick={() =>
              openPlaylistView({
                id: 'history-songs',
                title: 'Listening History',
                creator: 'Recent Session',
                description: 'Songs you listened to recently.',
                coverUrl: historyTracks[0]?.coverUrl || '',
                trackCount: historyTracks.length,
                tracks: historyTracks,
              })
            }
            className="p-4 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer transition-colors"
          >
            <div className="h-10 w-10 rounded-2xl bg-amber-500/20 flex items-center justify-center text-amber-300 mb-3">
              <History className="h-5 w-5" />
            </div>
            <h3 className="text-sm font-semibold text-white">History</h3>
            <p className="text-xs text-slate-400 mt-0.5 tabular-nums">
              {historyTracks.length} Played
            </p>
          </motion.div>
        </div>

        {/* Segmented Toggle */}
        <div className="pt-2">
          <div className="flex items-center gap-1.5 p-1.5 bg-[#1D1B22] rounded-full max-w-xs mb-4">
            <button
              type="button"
              onClick={() => setActiveTab('playlists')}
              className={`flex-1 py-2 rounded-full text-xs font-semibold transition-colors ${
                activeTab === 'playlists'
                  ? 'bg-[#5842B8] text-white shadow'
                  : 'text-slate-300 hover:text-white'
              }`}
            >
              Playlists
            </button>
            <button
              type="button"
              onClick={() => setActiveTab('artists')}
              className={`flex-1 py-2 rounded-full text-xs font-semibold transition-colors ${
                activeTab === 'artists'
                  ? 'bg-[#5842B8] text-white shadow'
                  : 'text-slate-300 hover:text-white'
              }`}
            >
              Artists
            </button>
          </div>

          {activeTab === 'playlists' && (
            <div className="space-y-2.5">
              {customPlaylists.map((pl) => (
                <motion.div
                  key={pl.id}
                  whileTap={{ scale: 0.98 }}
                  onClick={() => openPlaylistView(pl)}
                  className="p-3 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] flex items-center justify-between gap-3 cursor-pointer transition-colors group"
                >
                  <div className="flex items-center gap-3.5 min-w-0">
                    <MusicArtwork
                      src={pl.coverUrl || pl.tracks[0]?.coverUrl}
                      alt={pl.title}
                      variant="scallop"
                      className="h-13 w-13 shrink-0"
                    />
                    <div className="min-w-0">
                      <h4 className="text-sm font-semibold text-white truncate">{pl.title}</h4>
                      <p className="text-xs text-slate-400 mt-0.5 tabular-nums">
                        {pl.tracks?.length || pl.trackCount || 0} Tracks
                      </p>
                    </div>
                  </div>

                  <div className="h-10 w-10 rounded-full bg-[#2B2834] group-hover:bg-[#5842B8] flex items-center justify-center text-white transition-colors">
                    <Play className="h-4 w-4 fill-current translate-x-0.5" />
                  </div>
                </motion.div>
              ))}
            </div>
          )}

          {activeTab === 'artists' && (
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3.5">
              {[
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
              ].map((art) => (
                <motion.div
                  key={art.id}
                  whileTap={{ scale: 0.96 }}
                  onClick={() => openArtistView(art.id, art.name)}
                  className="p-3.5 rounded-2xl bg-[#1D1B22] hover:bg-[#25222C] cursor-pointer text-center transition-colors"
                >
                  <MusicArtwork
                    src={art.img}
                    alt={art.name}
                    variant="scallop"
                    className="h-20 w-20 mx-auto mb-2.5"
                  />
                  <h4 className="text-xs font-semibold text-white truncate">{art.name}</h4>
                  <p className="text-[11px] text-slate-400 mt-0.5">Artist</p>
                </motion.div>
              ))}
            </div>
          )}
        </div>

        {/* Flix-Music Discovery & Last.fm Sync Card */}
        <section className="p-5 rounded-3xl bg-[#1D1B22] border border-white/5 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <div className="h-10 w-10 rounded-2xl bg-[#3E2F82] flex items-center justify-center text-[#DFD7FF] shrink-0">
                <Radio className="h-5 w-5" />
              </div>
              <div>
                <h2 className="font-display text-base font-semibold text-white">
                  Flix-Music Discovery
                </h2>
                <p className="text-xs text-slate-400">
                  Link an optional Last.fm username or open Flix-Music charts directly
                </p>
              </div>
            </div>

            {flixDiscover && flixDiscover.topTracks.length > 0 && (
              <button
                type="button"
                onClick={() =>
                  openPlaylistView({
                    id: 'flixmusic-global-top',
                    title: 'Flix-Music · Global Charts',
                    creator: 'Flix-Music',
                    description: 'Top global tracks & Audius direct streams',
                    coverUrl: flixDiscover.topTracks[0]?.coverUrl || '',
                    trackCount: flixDiscover.topTracks.length,
                    tracks: flixDiscover.topTracks,
                  })
                }
                className="h-9 px-4 rounded-full bg-[#DFD7FF] hover:bg-[#EAE4FF] text-[#1C1538] text-xs font-bold flex items-center gap-1.5 transition-colors"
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
              className="flex-1 h-11 px-4 rounded-full bg-[#27252E] text-white text-xs placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-[#5842B8]"
            />
            <button
              type="submit"
              disabled={syncingLastFm}
              className="h-11 px-5 rounded-full bg-[#5842B8] hover:bg-[#664FD0] disabled:opacity-60 text-white text-xs font-semibold flex items-center gap-1.5 transition-colors shrink-0"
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
              <p className="text-xs font-semibold text-[#C9BEFF]">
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
                        label: `Flix-Music · ${flixDiscover.lastfmUsername}`,
                      })
                    }
                    className="p-2.5 rounded-2xl bg-[#27252E] hover:bg-[#312E3A] flex items-center gap-3 text-left transition-colors"
                  >
                    <MusicArtwork
                      src={t.coverUrl}
                      alt={t.title}
                      variant="scallop"
                      className="h-10 w-10 shrink-0"
                    />
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-semibold text-white truncate">{t.title}</p>
                      <p className="text-[11px] text-slate-400 truncate">{t.artist}</p>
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
              className="w-full max-w-sm rounded-3xl bg-[#1D1B22] border border-white/10 p-6 shadow-2xl text-white space-y-4"
            >
              <h3 className="font-display text-lg font-bold">New Playlist</h3>
              <input
                type="text"
                autoFocus
                placeholder="Playlist name (e.g. Late Night)"
                value={newPlaylistTitle}
                onChange={(e) => setNewPlaylistTitle(e.target.value)}
                className="w-full px-4 py-3 rounded-2xl bg-[#27252E] text-white text-sm focus:outline-none focus:ring-2 focus:ring-[#5842B8]"
              />
              <div className="flex items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setShowCreateModal(false)}
                  className="h-10 px-4 rounded-full text-xs font-semibold text-slate-300 hover:text-white"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="h-10 px-6 rounded-full bg-[#5842B8] hover:bg-[#664FD0] text-white text-xs font-semibold shadow"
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
