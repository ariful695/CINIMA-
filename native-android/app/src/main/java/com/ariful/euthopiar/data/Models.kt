package com.ariful.euthopiar.data

import androidx.compose.ui.graphics.Color

enum class NavTab(val label: String) {
    HOME("Home"),
    ANIME("Anime"),
    MUSIC("Music"),
    LIVE("Live TV"),
    SEARCH("Search"),
    SETTINGS("Settings")
}

enum class ThemeAccent(val key: String, val label: String, val color: Color) {
    RED("red", "Red (Classic)", Color(0xFFE50914)),
    PURPLE("purple", "Purple (Neon)", Color(0xFF8B5CF6)),
    BLUE("blue", "Blue (Cyber)", Color(0xFF3B82F6));

    companion object {
        fun fromKey(key: String?): ThemeAccent =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: RED
    }
}

enum class ThemeStyle(val key: String, val label: String, val description: String) {
    MATERIAL3("material3", "Material 3", "Balanced surfaces, rounded components and clear hierarchy"),
    AMOLED("amoled", "AMOLED Black", "True-black surfaces with compact, high-contrast UI"),
    GLASS("glass", "Glass Studio", "Layered translucent-style cards with softer, larger shapes"),
    CINEMATIC("cinematic", "Cinematic", "Deep theatre surfaces, bold titles and tighter geometry");

    companion object {
        fun fromKey(key: String?): ThemeStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MATERIAL3
    }
}

enum class MediaType(val value: String) {
    MOVIE("movie"),
    TV("tv");

    companion object {
        fun from(raw: String?): MediaType =
            if (raw.equals("tv", ignoreCase = true) || raw.equals("series", ignoreCase = true)) TV else MOVIE
    }
}

data class Genre(
    val id: Int,
    val name: String
)

data class MediaItem(
    val id: Int,
    val mediaType: MediaType,
    val title: String,
    val overview: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val releaseDate: String = "",
    val voteAverage: Double = 0.0,
    val genreIds: List<Int> = emptyList(),
    val originalLanguage: String = "en",
    val imdbId: String? = null,
    val archiveIdentifier: String? = null,
    val sourceTag: String = "TMDB"
)

data class CastMember(
    val id: Int,
    val name: String,
    val character: String,
    val profilePath: String?
)

data class SeasonSummary(
    val id: Int,
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int,
    val posterPath: String? = null
)

data class Episode(
    val id: Int,
    val episodeNumber: Int,
    val seasonNumber: Int,
    val name: String,
    val overview: String,
    val stillPath: String? = null,
    val airDate: String = "",
    val runtime: Int? = null
)

data class SeasonDetails(
    val seasonNumber: Int,
    val name: String,
    val episodes: List<Episode>
)

data class MediaDetails(
    val item: MediaItem,
    val runtime: Int? = null,
    val tagline: String? = null,
    val status: String? = null,
    val logoUrl: String? = null,
    val genres: List<Genre> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val similar: List<MediaItem> = emptyList(),
    val seasons: List<SeasonSummary> = emptyList()
)

data class WatchProgressItem(
    val key: String,
    val mediaId: Int,
    val mediaType: MediaType,
    val title: String,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val currentTimeSec: Long = 0L,
    val durationSec: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

data class StreamSource(
    val id: String,
    val providerName: String,
    val label: String,
    val quality: String,
    val url: String,
    val format: String = "hls",
    val audioLanguage: String = "Original",
    val sizeLabel: String? = null,
    val isDirectPlayable: Boolean = true,
    val isVerified: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val note: String? = null,
    val seeders: Int? = null,
    val isP2P: Boolean = false,
    val pingMs: Long? = null,
    val speedKbps: Long? = null,
    val isReachable: Boolean? = null,
    val connectMs: Long? = null,
    val responseMs: Long? = null
)

data class SubtitleTrack(
    val id: String,
    val label: String,
    val language: String,
    val url: String
)

data class StreamResolutionResult(
    val sources: List<StreamSource>,
    val subtitles: List<SubtitleTrack>
)

data class ServerPickerTarget(
    val item: MediaItem,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val initialTimeSec: Long = 0L
)

data class LiveChannel(
    val id: String,
    val name: String,
    val group: String,
    val logo: String? = null,
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val playlistName: String = "PlayFy Live",
    val fallbackUrls: List<String> = emptyList()
)

data class LiveEventItem(
    val id: String,
    val title: String,
    val category: String,
    val imageUrl: String? = null,
    val teamA: String = "",
    val teamB: String = "",
    val teamAFlag: String? = null,
    val teamBFlag: String? = null,
    val statusText: String = "LIVE",
    val status: String = "live", // "live" | "upcoming" | "recent"
    val matchType: String = category,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long? = null,
    val channelId: String? = null,
    val streamUrl: String? = null,
    val league: String = "",
    val score: String = "",
    val isLive: Boolean = true,
    val channels: List<LiveChannel> = emptyList(),
    val hasDedicatedStream: Boolean = true
)

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

data class MusicLyricsData(
    val synced: Boolean = false,
    val lines: List<SyncedLyricLine> = emptyList(),
    val plainLyrics: String? = null
)

data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val durationFormatted: String = "",
    val coverUrl: String = "",
    val audioUrl: String = "",
    val releaseYear: String = "",
    val language: String = "English",
    val genre: String = "",
    val mood: String = "",
    val albumId: String = "",
    val artistId: String = "",
    val trackNumber: Int = 0,
    val discNumber: Int = 1,
    val explicit: Boolean = false,
    val isVideo: Boolean = false,
    val subtitleMeta: String = ""
)

data class ResolvedMusicStream(
    val url: String,
    val mimeType: String = "",
    val durationSec: Int = 0,
    val sourceType: String = "",
    val headers: Map<String, String> = emptyMap()
)

data class MusicListeningInsights(
    val totalPlays: Int = 0,
    val countedPlays: Int = 0,
    val recommendedPlays: Int = 0,
    val recommendedHits: Int = 0,
    val recommendedSkips: Int = 0,
    val normalSkips: Int = 0,
    val decayedTopTracks: List<MusicTrack> = emptyList(),
    val allTimeTopTracks: List<Pair<MusicTrack, Int>> = emptyList()
)

data class MusicAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val year: String = "",
    val artistId: String = "",
    val albumType: String = "Album"
)

data class MusicAlbumDetails(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val coverUrl: String = "",
    val year: String = "",
    val albumType: String = "Album",
    val genre: String = "",
    val tracks: List<MusicTrack> = emptyList()
)

data class MusicArtist(
    val id: String,
    val name: String,
    val imageUrl: String
)

data class MusicArtistDetails(
    val id: String,
    val name: String,
    val imageUrl: String = "",
    val monthlyListeners: String = "",
    val followers: String = "",
    val bio: String = "",
    val popularTracks: List<MusicTrack> = emptyList(),
    val albums: List<MusicAlbum> = emptyList()
)

data class MusicPlaylist(
    val id: String,
    val title: String,
    val creator: String = "Metrolist",
    val coverUrl: String = "",
    val trackCount: Int = 0,
    val tracks: List<MusicTrack> = emptyList()
)

data class DownloadedMusicTrack(
    val track: MusicTrack,
    val downloadId: Long
)

data class FlixMusicDiscover(
    val topTracks: List<MusicTrack> = emptyList(),
    val trendingTracks: List<MusicTrack> = emptyList(),
    val audiusTracks: List<MusicTrack> = emptyList(),
    val playlists: List<MusicPlaylist> = emptyList()
)

enum class ProviderKind(val label: String) {
    NUVIO("Nuvio"),
    STREMIO("Stremio"),
    CLOUDSTREAM("CloudStream"),
    LIVE("Live TV")
}

data class ProviderConfig(
    val id: String,
    val name: String,
    val author: String,
    val description: String,
    val manifestUrl: String,
    val kind: ProviderKind,
    val enabled: Boolean = true,
    val tags: List<String> = emptyList(),
    val pluginCount: Int = 0
)

data class ProviderHealthEntry(
    val key: String,
    val status: String, // "checking" | "online" | "degraded" | "offline"
    val latencyMs: Long = 0L,
    val detail: String = ""
)

object DefaultProviders {
    val NUVIO_REPOS = listOf(
        ProviderConfig(
            id = "nuvio-cb-providers",
            name = "CB-Providers (Hindi, Dual-Audio & Anime)",
            author = "SA7ANI",
            description = "Top Hindi, Dual-Audio & Anime scrapers (MoviesDrive, 4KHDHub, HDHub4u, DesiFlix, AniKoto, AnimeWorld, ToonStream)",
            manifestUrl = "https://raw.githubusercontent.com/SA7ANI/cb-providers/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Multi", "Anime"),
            pluginCount = 30
        ),
        ProviderConfig(
            id = "nuvio-hindi-d3adlyrocket",
            name = "Hindi-Nuvio (Bollywood & Hindi Dubbed)",
            author = "D3adlyRocket",
            description = "Dedicated Hindi, Bollywood & Hindi-dubbed HD movies and web series (4KHDHub, HindMoviez, CineStream, VegaMovies)",
            manifestUrl = "https://raw.githubusercontent.com/D3adlyRocket/Hindi-Nuvio/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Bollywood"),
            pluginCount = 14
        ),
        ProviderConfig(
            id = "nuvio-yoruix",
            name = "Yoru's Repo (Hindi, Dual-Audio & Anime)",
            author = "yoruix",
            description = "Verified Hindi, Dual-Audio & Anime scrapers (HDHub4u, MoviesDrive, DVDPlay, DooFlix, StreamFlix, Vidnest-Anime)",
            manifestUrl = "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Dual Audio", "Anime"),
            pluginCount = 29
        ),
        ProviderConfig(
            id = "nuvio-abinanthankv-4",
            name = "Spidey's Providers (Hindi & Indian Multi)",
            author = "Abinanthankv",
            description = "Fast Hindi, Indian & Anime scrapers (Movies4u, ToonHub, AnimeLok, XDMovies)",
            manifestUrl = "https://raw.githubusercontent.com/Abinanthankv/NuvioRepo/refs/heads/master/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Anime"),
            pluginCount = 10
        ),
        ProviderConfig(
            id = "nuvio-phisher98-2",
            name = "Tapframe's Repo (Hindi & Anime)",
            author = "phisher98",
            description = "High-availability HDHub4u, Castle, VidnestAnime, StreamFlix & MovieBox scrapers",
            manifestUrl = "https://raw.githubusercontent.com/phisher98/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Anime"),
            pluginCount = 25
        ),
        ProviderConfig(
            id = "nuvio-michat88-3",
            name = "Michat88 Multi HD Scrapers",
            author = "michat88",
            description = "Multi-host HD direct scrapers with Hindi & Dual-Audio support",
            manifestUrl = "https://raw.githubusercontent.com/michat88/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Multi", "HD"),
            pluginCount = 30
        ),
        ProviderConfig(
            id = "nuvio-d3adlyrocket-1",
            name = "All-in-One Community Collection",
            author = "NuvioPlugin",
            description = "Full community collection for Hollywood, Dual-Audio, Anime & 4K releases",
            manifestUrl = "https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("All", "Anime"),
            pluginCount = 66
        )
    )

    val CLOUDSTREAM_REPOS = listOf(
        ProviderConfig(
            id = "cs-phisher",
            name = "Phisher Repo (Hindi, Dual-Audio & Anime)",
            author = "phisher98",
            description = "63 verified Hindi, Bollywood, Dual-Audio & Hindi-dubbed Anime plugins (HDHub4u, MoviesDrive, DesiCinemas, AnimeWorld, ToonStream)",
            manifestUrl = "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/refs/heads/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("Hindi", "Dual Audio", "Anime"),
            pluginCount = 63
        ),
        ProviderConfig(
            id = "cs-megix",
            name = "Megix Repo (Hindi & English HD)",
            author = "SaurabhKaperwan",
            description = "Clean high-speed Hindi & Dual-Audio providers (Bollyflix, CineStream, MoviesDrive, Moviesmod, VegaMovies)",
            manifestUrl = "https://raw.githubusercontent.com/SaurabhKaperwan/CSX/builds/CS.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("Hindi", "Dual Audio"),
            pluginCount = 5
        ),
        ProviderConfig(
            id = "cs-cncverse",
            name = "CNCVerse Repo (Hindi OTT, Serials & Anime)",
            author = "NivinCNC",
            description = "Indian OTT, DesiSerials, SonyLIV, CineVood, VegaMovies, AniKoto & AnimeSuge providers",
            manifestUrl = "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Cloud-Stream-Extension/refs/heads/builds/CNC.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("Hindi", "OTT", "Anime"),
            pluginCount = 12
        ),
        ProviderConfig(
            id = "cs-netmirror",
            name = "NetMirror Extension (Hindi & Multi OTT)",
            author = "Sushan64",
            description = "Hindi, Multi-Audio & OTT mirror catalog for movies and web series",
            manifestUrl = "https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/refs/heads/builds/Netflix.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("Hindi", "OTT"),
            pluginCount = 4
        ),
        ProviderConfig(
            id = "cs-redowan",
            name = "Redowan's Repo (Hindi & Bollywood)",
            author = "redowan99",
            description = "Dedicated Hindi & South-dubbed cinema plugins (9kMovies, TheMoviesFlix, Mp4Moviez, MoviPK)",
            manifestUrl = "https://raw.githubusercontent.com/redowan99/Redowan-CloudStream/master/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("Hindi", "Bollywood"),
            pluginCount = 4
        )
    )

    val STREMIO_ADDONS = listOf(
        ProviderConfig(
            id = "stremio-plaviohd",
            name = "PlavioHD (Hindi, Multi & Anime)",
            author = "Plavio",
            description = "Direct HTTPS HD Hindi, Multi-Audio & English movies, series and anime",
            manifestUrl = "https://hd.plavio.site/%7B%22hi%22%3A%22on%22%2C%22multi%22%3A%22on%22%2C%22en%22%3A%22on%22%7D/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Direct HTTPS", "Hindi"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-desiflix",
            name = "DesiFlix (Hindi Direct MP4)",
            author = "DesiTVHub",
            description = "Direct high-speed Hindi & Bollywood MP4 streams up to 4K for movies & web series",
            manifestUrl = "https://manifest.desitvhub.eu.org/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Direct MP4", "Hindi"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-hdhub",
            name = "HdHub (Hindi & Multi-Audio HD)",
            author = "Volecitor",
            description = "Hindi, Dual-Audio & English high-bitrate streams for movies, series & anime",
            manifestUrl = "https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Multi"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-cncverse",
            name = "CNCVerse Bridge (Hindi OTT & Series)",
            author = "NivinCNC",
            description = "Live Indian OTT & Hindi series direct HLS stream bridge",
            manifestUrl = "https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "OTT"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-bollywood",
            name = "Bollywood Streams (Hindi P2P)",
            author = "Community",
            description = "Dedicated Hindi, Bollywood & South-dubbed P2P movie streams",
            manifestUrl = "https://bollywood-streams.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "P2P"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-raghav-sources",
            name = "Raghav Sources (Anime & Series HLS)",
            author = "Raghav",
            description = "Direct HLS anime & series aggregator (Re:ANIME, AniLight, AniKoto, AniSuge)",
            manifestUrl = "https://raghav-sources.freedomgamingyt-c35.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Direct HLS"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-showbox",
            name = "Showbox HD",
            author = "Codiv",
            description = "High-speed HD movies & TV series direct servers",
            manifestUrl = "https://showbox.codiv.dpdns.org/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Direct", "HD"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-hianime",
            name = "HiAnime Streams (Sub & Dub)",
            author = "HiAnime",
            description = "Dedicated Anime Sub & Dub HLS streams",
            manifestUrl = "https://streamio-hianime.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Sub/Dub"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-animestream",
            name = "AnimeStream (Workers)",
            author = "Keypop",
            description = "Fast Cloudflare Workers anime streaming addon",
            manifestUrl = "https://animestream-addon.keypop3750.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Fast"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-animee",
            name = "Animee Multi-Server",
            author = "Stravo",
            description = "Multi-server anime episodes & anime movies",
            manifestUrl = "https://animee.stravo.site/local/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Multi"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-torrentio",
            name = "Torrentio (Hindi & Multi P2P)",
            author = "TheBeastLT",
            description = "Prioritizes Hindi & Dual-Audio seeded torrents at the top across movies, series & anime",
            manifestUrl = "https://torrentio.strem.fun/providers=yts,eztv,rarbg,1337x,thepiratebay,kickasstorrents,torrentgalaxy,magnetdl|language=hindi|sort=seeders/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "P2P"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-torrentclaw",
            name = "TorrentClaw (Multi-Audio P2P)",
            author = "TorrentClaw",
            description = "Fast multi-audio & Hindi Dual-Audio torrent streams for movies, series & anime",
            manifestUrl = "https://torrentclaw.com/api/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Multi", "P2P"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-torrentsdb",
            name = "TorrentsDB (Multi-Audio P2P)",
            author = "TorrentsDB",
            description = "High-seeder multi-audio torrent index for movies, series & anime",
            manifestUrl = "https://torrentsdb.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("P2P", "Index"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-meteor",
            name = "Meteor (Anime & VOD P2P)",
            author = "MidnightIgnite",
            description = "Anime & TV series multi-audio torrent indexer",
            manifestUrl = "https://meteorfortheweebs.midnightignite.me/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "P2P"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-torz",
            name = "StremThru Torz (P2P)",
            author = "MunifTanjim",
            description = "Aggregated P2P torrent streams for movies, series & anime",
            manifestUrl = "https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("P2P", "Multi"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-filtorrent",
            name = "Filtorrent (Multi-Index P2P)",
            author = "Filtorrent",
            description = "Fast seeded P2P torrents with multi-audio index support",
            manifestUrl = "https://ce8c71dcef3b-filtorrent.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("P2P", "Index"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-pipe",
            name = "Pipe Streams",
            author = "BoringWays",
            description = "Workers-backed stream index for series, movies & anime",
            manifestUrl = "https://pipe.boringways.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Fast", "Workers"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-ytztvio",
            name = "Ytztvio (HD P2P Movies)",
            author = "YTS",
            description = "Fast YTS seeded movie index",
            manifestUrl = "https://ytztvio.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("P2P", "HD"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-peerflix",
            name = "Peerflix (Multi P2P)",
            author = "Peerflix",
            description = "Multi-language community P2P streams for movies & series",
            manifestUrl = "https://peerflix.mov/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Multi", "P2P"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-playfy",
            name = "PlayFy Live TV & Sports",
            author = "AVOPLAY",
            description = "Built-in Live TV channels, Cricket, Football, News & Entertainment",
            manifestUrl = "/api/playfy/manifest.json",
            kind = ProviderKind.LIVE,
            tags = listOf("Live TV", "Sports"),
            pluginCount = 1
        ),
        ProviderConfig(
            id = "stremio-cricfy",
            name = "CricFy Sports & Live TV",
            author = "CricFy",
            description = "Cricket, Football, FanCode, SonyLiv & live international TV channels",
            manifestUrl = "https://cricfy-stremio-addon.vercel.app/manifest.json",
            kind = ProviderKind.LIVE,
            tags = listOf("Cricket", "Football"),
            pluginCount = 1
        )
    )
}

object CuratedCatalog {
    val TMDB_GENRES = listOf(
        Genre(28, "Action"),
        Genre(12, "Adventure"),
        Genre(16, "Animation"),
        Genre(35, "Comedy"),
        Genre(80, "Crime"),
        Genre(18, "Drama"),
        Genre(14, "Fantasy"),
        Genre(27, "Horror"),
        Genre(9648, "Mystery"),
        Genre(10749, "Romance"),
        Genre(878, "Sci-Fi"),
        Genre(53, "Thriller")
    )

    val ANIME_GENRES = listOf(
        Genre(10759, "Action & Adventure"),
        Genre(35, "Comedy"),
        Genre(18, "Drama"),
        Genre(10765, "Sci-Fi & Fantasy"),
        Genre(9648, "Mystery"),
        Genre(10751, "Family")
    )

    val FALLBACK_MOVIES = listOf(
        MediaItem(
            id = 27205,
            mediaType = MediaType.MOVIE,
            title = "Inception",
            overview = "A thief who steals corporate secrets through dream-sharing technology is given the inverse task of planting an idea into the mind of a C.E.O.",
            posterPath = "/oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg",
            backdropPath = "/8ZTVqvKDQ8emSGUEMjsS4yHAwrp.jpg",
            releaseDate = "2010-07-15",
            voteAverage = 8.4,
            genreIds = listOf(28, 878, 12),
            imdbId = "tt1375666"
        ),
        MediaItem(
            id = 157336,
            mediaType = MediaType.MOVIE,
            title = "Interstellar",
            overview = "The adventures of a group of explorers who make use of a newly discovered wormhole to surpass the limitations on human space travel.",
            posterPath = "/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
            backdropPath = "/rAiYTfKGqDCRIIqo664sY9XZIvQ.jpg",
            releaseDate = "2014-11-05",
            voteAverage = 8.4,
            genreIds = listOf(12, 18, 878),
            imdbId = "tt0816692"
        ),
        MediaItem(
            id = 155,
            mediaType = MediaType.MOVIE,
            title = "The Dark Knight",
            overview = "Batman raises the stakes in his war on crime and sets out to dismantle the remaining criminal organizations that plague the streets.",
            posterPath = "/qJ2tW6WMUDux911r6m7haRef0WH.jpg",
            backdropPath = "/hkBaDkMWbLaf8B1lsWsKX7Ew3Xq.jpg",
            releaseDate = "2008-07-16",
            voteAverage = 8.5,
            genreIds = listOf(18, 28, 80, 53),
            imdbId = "tt0468569"
        ),
        MediaItem(
            id = 550,
            mediaType = MediaType.MOVIE,
            title = "Fight Club",
            overview = "An insomniac office worker and a devil-may-care soap maker form an underground fight club that evolves into much more.",
            posterPath = "/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
            backdropPath = "/hZkgoQYus5vegHoetLkCJzb17zJ.jpg",
            releaseDate = "1999-10-15",
            voteAverage = 8.4,
            genreIds = listOf(18),
            imdbId = "tt0137523"
        ),
        MediaItem(
            id = 693134,
            mediaType = MediaType.MOVIE,
            title = "Dune: Part Two",
            overview = "Paul Atreides unites with Chani and the Fremen while seeking revenge against the conspirators who destroyed his family.",
            posterPath = "/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg",
            backdropPath = "/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg",
            releaseDate = "2024-02-27",
            voteAverage = 8.2,
            genreIds = listOf(878, 12),
            imdbId = "tt15239678"
        )
    )

    val FALLBACK_SERIES = listOf(
        MediaItem(
            id = 1396,
            mediaType = MediaType.TV,
            title = "Breaking Bad",
            overview = "A chemistry teacher diagnosed with inoperable lung cancer turns to manufacturing and selling methamphetamine to secure his family's future.",
            posterPath = "/ztkUQFLlC19CCMYHW9o1zWhJRNq.jpg",
            backdropPath = "/tsRy63Mu5cu8etL1X7ZLyf7UP1M.jpg",
            releaseDate = "2008-01-20",
            voteAverage = 8.9,
            genreIds = listOf(18, 80),
            imdbId = "tt0903747"
        ),
        MediaItem(
            id = 66732,
            mediaType = MediaType.TV,
            title = "Stranger Things",
            overview = "When a young boy vanishes, a small town uncovers a mystery involving secret experiments, terrifying supernatural forces and one strange little girl.",
            posterPath = "/uOOtwVbSr4QDjAGIifLDwpb2Pdl.jpg",
            backdropPath = "/56v2KjBlU4XaOv9rVYEQypROD7P.jpg",
            releaseDate = "2016-07-15",
            voteAverage = 8.6,
            genreIds = listOf(18, 10765, 9648),
            imdbId = "tt4574334"
        ),
        MediaItem(
            id = 94605,
            mediaType = MediaType.TV,
            title = "Arcane",
            overview = "Amid the stark discord of twin cities Piltover and Zaun, two sisters fight on rival sides of a war between magic technologies and clashing convictions.",
            posterPath = "/fqldf2t8ztc93wn3kMx8sN6iG2Q.jpg",
            backdropPath = "/rkB4LyZHo1NHXFEDHl9vSD9r1lI.jpg",
            releaseDate = "2021-11-06",
            voteAverage = 8.8,
            genreIds = listOf(16, 10765, 10759),
            imdbId = "tt11126994"
        )
    )

    val FALLBACK_ANIME = listOf(
        MediaItem(
            id = 37854,
            mediaType = MediaType.TV,
            title = "One Piece",
            overview = "Years ago, the fearsome Pirate King, Gol D. Roger was executed leaving a huge pile of treasure and the famous \"One Piece\" behind.",
            posterPath = "/cMD9Ygz11zjJzAovURpO75Qg7rT.jpg",
            backdropPath = "/2rmK7mnchw9Xr3XdiTFSxTTLXqv.jpg",
            releaseDate = "1999-10-20",
            voteAverage = 8.7,
            genreIds = listOf(10759, 35, 16),
            originalLanguage = "ja",
            imdbId = "tt0388629"
        ),
        MediaItem(
            id = 1429,
            mediaType = MediaType.TV,
            title = "Attack on Titan",
            overview = "Several hundred years ago, humans were nearly exterminated by Titans. A small percentage of humanity survived by walling themselves in a city.",
            posterPath = "/hTP1DtLGFamjfu8WqjnuQdP1n4i.jpg",
            backdropPath = "/rqbCbjB19amtOtFQbb3K2lgm2zv.jpg",
            releaseDate = "2013-04-07",
            voteAverage = 8.7,
            genreIds = listOf(16, 10765, 10759),
            originalLanguage = "ja",
            imdbId = "tt2560140"
        ),
        MediaItem(
            id = 95479,
            mediaType = MediaType.TV,
            title = "Jujutsu Kaisen",
            overview = "With his days numbered, high schooler Yuji decides to hunt down and consume the remaining 19 fingers of a deadly curse.",
            posterPath = "/fHpKWq9ayzSk8nSwqRuaAUemRKh.jpg",
            backdropPath = "/gmECX1DvFgdUPjtio2zaL8BPYPu.jpg",
            releaseDate = "2020-10-03",
            voteAverage = 8.6,
            genreIds = listOf(16, 10759, 10765),
            originalLanguage = "ja",
            imdbId = "tt12343534"
        ),
        MediaItem(
            id = 127532,
            mediaType = MediaType.TV,
            title = "Solo Leveling",
            overview = "They say whatever doesn't kill you makes you stronger, but that's not the case for the world's weakest hunter Sung Jinwoo.",
            posterPath = "/geCRueV3ElhRTr0xtJuEWJt6dJ1.jpg",
            backdropPath = "/odVlEHqffeBJJLxs9U0X1V6uQ9M.jpg",
            releaseDate = "2024-01-07",
            voteAverage = 8.5,
            genreIds = listOf(16, 10759, 10765),
            originalLanguage = "ja",
            imdbId = "tt21209876"
        )
    )
}
