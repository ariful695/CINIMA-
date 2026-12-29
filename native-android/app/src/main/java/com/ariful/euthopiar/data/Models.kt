package com.ariful.euthopiar.data

import androidx.compose.ui.graphics.Color

enum class NavTab(val label: String) {
    HOME("Home"),
    ANIME("Anime"),
    MUSIC("Music"),
    LIVE("Live TV"),
    DOWNLOADS("Downloads"),
    SEARCH("Search"),
    SETTINGS("Settings")
}

enum class ThemeStyle(val key: String, val label: String, val description: String) {
    OBSIDIAN("obsidian", "Liquid Glass", "Translucent smoked-obsidian glass with crisp white specular edges"),
    AMOLED("amoled", "AMOLED Glass", "True #000000 OLED canvas with high-contrast frosted glass cards"),
    GLASS("glass", "Frosted Glass", "Elevated translucent charcoal glass with luminous silver borders"),
    CINEMATIC("cinematic", "Deep Obsidian", "Minimal deep-obsidian glass cinema surfaces with clean depth");

    companion object {
        fun fromKey(key: String?): ThemeStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: OBSIDIAN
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
    val currentTimeMs: Long = 0L,
    val durationSec: Long = 0L,
    val imdbId: String? = null,
    val releaseDate: String? = null,
    val genreIds: List<Int> = emptyList(),
    val originalLanguage: String = "en",
    val updatedAt: Long = System.currentTimeMillis()
) {
    val effectiveTimeMs: Long
        get() = if (currentTimeMs > 0L) currentTimeMs else currentTimeSec * 1000L
}

data class CapturedStreamProvider(
    val key: String,
    val url: String,
    val format: String = "hls",
    val providerName: String = "",
    val audioLanguage: String = "Original",
    val headers: Map<String, String> = emptyMap(),
    val drm: LiveDrmConfig? = null,
    val resumePosMs: Long = 0L,
    val durationMs: Long = 0L,
    val capturedAtMs: Long = System.currentTimeMillis()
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
    val subtitles: List<SubtitleTrack>,
    val plavioCompleted: Boolean = false
)

data class ServerPickerTarget(
    val item: MediaItem,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val initialTimeSec: Long = 0L,
    val initialTimeMs: Long = 0L
) {
    val effectiveInitialTimeMs: Long
        get() = if (initialTimeMs > 0L) initialTimeMs else initialTimeSec * 1000L
}

data class LiveDrmConfig(
    val type: String = "clearKey",
    val clearKeys: Map<String, String> = emptyMap(),
    val licenseUrl: String? = null
)

data class LiveChannel(
    val id: String,
    val name: String,
    val group: String,
    val logo: String? = null,
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val playlistName: String = "PlayFy Live",
    val fallbackUrls: List<String> = emptyList(),
    val format: String = "",
    val drm: LiveDrmConfig? = null,
    val fallbackHeaders: List<Map<String, String>> = emptyList(),
    val fallbackFormats: List<String> = emptyList(),
    val fallbackDrms: List<LiveDrmConfig?> = emptyList(),
    val language: String = ""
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

enum class LyricsAnimationMode(val label: String) {
    APPLE("Float"),
    KARAOKE("Karaoke"),
    GLOW("Glow"),
    SLIDE("Slide"),
    FADE("Fade"),
    NONE("Classic")
}

data class LyricWord(
    val text: String,
    val timeMs: Long,
    val endTimeMs: Long? = null,
    val spaceBefore: Boolean = true,
    val hasTrailingSpace: Boolean = false
)

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String,
    val endTimeMs: Long? = null,
    val words: List<LyricWord> = emptyList(),
    val singer: String? = null,
    val isBackground: Boolean = false,
    val transliteration: String? = null
)

data class MusicLyricsData(
    val synced: Boolean = false,
    val lines: List<SyncedLyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val hasWordSync: Boolean = false,
    val provider: String = "",
    val granularity: String = "line",
    val language: String? = null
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
    val creator: String = "Library",
    val coverUrl: String = "",
    val trackCount: Int = 0,
    val tracks: List<MusicTrack> = emptyList()
)

data class DownloadedMusicTrack(
    val track: MusicTrack,
    val downloadId: Long,
    val localPath: String = ""
)

data class DownloadedVideo(
    val id: String,
    val downloadId: Long,
    val title: String,
    val mediaId: Int,
    val mediaType: MediaType,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val quality: String = "Offline",
    val createdAt: Long = System.currentTimeMillis()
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
    val pluginCount: Int = 0,
    val category: String = "Streams"
)

data class ProviderHealthEntry(
    val key: String,
    val status: String, // "checking" | "online" | "degraded" | "offline"
    val latencyMs: Long = 0L,
    val detail: String = ""
)

data class RepoPluginDisplayItem(
    val id: String,
    val name: String,
    val description: String = "",
    val languages: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val enabled: Boolean = true
)

object DefaultProviders {
    val NUVIO_REPOS = listOf(
        ProviderConfig(
            id = "nuvio-euthopiar-community",
            name = "Euthopiar Community",
            author = "TheARCreactorGUY",
            description = "Latest 15-scraper bundle: Movy, Bingr, 4KHDHub, NetMirror (Net77), UHDMovies, Freekz, VegaMovies, 7Movies, FMovies, HDHub4u, NetOut, ArrowTV, Racz, 1TamilMV & Movies4u (Cinezo/Punkflix/Vidbolt/Vidnest).",
            manifestUrl = "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "English", "Anime", "Dual Audio"),
            pluginCount = 15,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-cb-providers",
            name = "CB-Providers",
            author = "SA7ANI",
            description = "Hindi, English & Dual-Audio Hindi+ OTT scrapers (NetMirror, Castle, MovieBox, DesiFlix, VegaMovies, MoviesDrive).",
            manifestUrl = "https://raw.githubusercontent.com/SA7ANI/cb-providers/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Dual Audio", "English"),
            pluginCount = 29,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-hindi-d3adlyrocket",
            name = "Hindi-Nuvio",
            author = "D3adlyRocket",
            description = "Dedicated Hindi, Bollywood & Dual-Audio Hindi+ Nuvio plugin repository.",
            manifestUrl = "https://raw.githubusercontent.com/D3adlyRocket/Hindi-Nuvio/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Dual Audio"),
            pluginCount = 14,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-michat88-3",
            name = "Michat88",
            author = "michat88",
            description = "Hindi, English & Dual-Audio Hindi+ sources.",
            manifestUrl = "https://raw.githubusercontent.com/michat88/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "English"),
            pluginCount = 30,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-phisher98-2",
            name = "Phisher",
            author = "phisher98",
            description = "Hindi & English streaming provider by Phisher.",
            manifestUrl = "https://raw.githubusercontent.com/phisher98/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "English"),
            pluginCount = 25,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-d3adlyrocket-1",
            name = "NuvioPlugin All-in-One",
            author = "NuvioPlugin",
            description = "Hindi, English & Dual-Audio Hindi+ provider bundle.",
            manifestUrl = "https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "English", "Dual Audio"),
            pluginCount = 66,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-yoruix",
            name = "Yoru (Tapframe Mirror)",
            author = "yoruix",
            description = "Hindi, Dual-Audio Hindi+ & English Anime provider for Nuvio (HDHub4u, MoviesDrive, Castle, HiAnime).",
            manifestUrl = "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "English", "Anime"),
            pluginCount = 29,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-anime-d3adlyrocket",
            name = "Anime Nuvio (HiAnime · AnimeKai · AllWish · AnimePahe)",
            author = "D3adlyRocket",
            description = "Dedicated Anime Nuvio repository with Hindi, Japanese Sub & English Dub sources (AllWish, AniKotoTV, AnimeKai, AnimeSalt, AnimeWorld, AnimePahe).",
            manifestUrl = "https://raw.githubusercontent.com/D3adlyRocket/Anime-Nuvio/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Anime", "Hindi", "Sub", "Dub"),
            pluginCount = 6,
            category = "Anime"
        ),
        ProviderConfig(
            id = "nuvio-tapframe",
            name = "Tapframe Nuvio (HiAnime · Kurage · AniZone · HDHub4u)",
            author = "Tapframe",
            description = "High-speed curated Nuvio Anime (HiAnime, Kurage, AniZone, AnimePahe, VidNest-Anime) and Hindi/English HD sources (HDHub4u, MoviesDrive, Castle).",
            manifestUrl = "https://raw.githubusercontent.com/tapframe/nuvio-providers/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Anime", "Hindi", "English", "HLS"),
            pluginCount = 8,
            category = "Nuvio"
        )
    )

    val CLOUDSTREAM_REPOS = listOf(
        ProviderConfig(
            id = "cs-phisher",
            name = "Phisher Repo",
            author = "Community",
            description = "Hindi, English & Dual-Audio Hindi+ movies, series and anime plugins.",
            manifestUrl = "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/refs/heads/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("hindi", "english", "dual"),
            pluginCount = 123,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-megix",
            name = "Megix Repo",
            author = "Community",
            description = "Hindi, English & Dual-Audio Hindi+ movie and series sources.",
            manifestUrl = "https://raw.githubusercontent.com/SaurabhKaperwan/CSX/builds/CS.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("hindi", "english", "dual"),
            pluginCount = 8,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-cncverse",
            name = "CNC Verse Repository",
            author = "Community",
            description = "Hindi, Dual-Audio Hindi+ & English Indian OTT and global streaming sources.",
            manifestUrl = "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Cloud-Stream-Extension/refs/heads/builds/CNC.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("hindi", "english", "dual"),
            pluginCount = 66,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-netmirror",
            name = "Netmirror Repo",
            author = "Community",
            description = "Hindi & English Netflix, Disney+, Hotstar, and Prime Video mirror sources.",
            manifestUrl = "https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/refs/heads/builds/Netflix.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("hindi", "english", "dual"),
            pluginCount = 5,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-redowan",
            name = "Redowan's BDIX Repository",
            author = "Redowan99",
            description = "Bengali, Hindi & Bangladeshi BDIX movies, series, BanglaPlex and sports replays.",
            manifestUrl = "https://raw.githubusercontent.com/redowan99/Redowan-CloudStream/master/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("bengali", "hindi", "dual"),
            pluginCount = 18,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-cspr",
            name = "CloudStream Providers",
            author = "Community",
            description = "Official English CloudStream repository.",
            manifestUrl = "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("official", "english"),
            pluginCount = 3,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-raghav",
            name = "Raghav Anime & Hindi Repo",
            author = "Raghav",
            description = "ReAnime, AniLight, AniKoto, AniSuge, AnimeWorldIndia, RareAnimesIndia, HDHub4u, MultiMovies & VegaMovies.",
            manifestUrl = "https://raw.githubusercontent.com/KSHITIJ8473/raghav/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("anime", "hindi", "english", "sub", "dub"),
            pluginCount = 22,
            category = "Anime"
        ),
        ProviderConfig(
            id = "cs-allforu",
            name = "AllForU Anime & Movies Repo",
            author = "AllForU",
            description = "Re:ANIME, Animetsu, WatchAnimeWorld, AnimeVillage, AniVortex, OHLI24, AllDubz, MovieBox & AllOtt.",
            manifestUrl = "https://raw.githubusercontent.com/RVRBEAST76/allforu-repo/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("anime", "hindi", "english", "dual"),
            pluginCount = 13,
            category = "Anime"
        ),
        ProviderConfig(
            id = "cs-desi",
            name = "Desi Anime & Movies Repo",
            author = "Desi",
            description = "AnimeDubHindi, AnimeGG, Anizone, JustAnime, AniStream, ToonWorldForAll, HDHub4u, MoviesMod, VegaMovies & Joya9.",
            manifestUrl = "https://raw.githubusercontent.com/Faisal0786/Desi/main/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("anime", "hindi", "bengali", "dual"),
            pluginCount = 22,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-plaviohd",
            name = "PlavioHD Community Repo",
            author = "Kotlinsyd",
            description = "AniKage, AniZone, ToonWorld4All, 4KHDHub, Castle, Einthusan, HDHub4u, MoviesDrive, NetMirror & SoraStream.",
            manifestUrl = "https://raw.githubusercontent.com/kotlinsyd/plaviohd/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("anime", "hindi", "english", "dual"),
            pluginCount = 16,
            category = "CloudStream"
        )
    )

    val STREMIO_ADDONS = listOf(
        ProviderConfig(
            id = "stremio-plaviohd",
            name = "PLAVIO HD (Hindi, Dual & English)",
            author = "Plavio",
            description = "Direct HTTPS HD Hindi, Dual-Audio Hindi+ & English movies & series.",
            manifestUrl = "https://hd.plavio.site/%7B%22hi%22%3A%22on%22%2C%22multi%22%3A%22on%22%2C%22en%22%3A%22on%22%7D/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "English", "Dual Audio"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-desiflix-v2",
            name = "DesiFlix Worker (Hindi Movies, Web Series & Soaps)",
            author = "DesiFlix",
            description = "High-speed Hindi movies, OTT web series & daily soaps up to 1080p direct HTTP.",
            manifestUrl = "https://desiflix.stremioaddon.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Direct HD", "Series"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-desiflix",
            name = "DesiFlix (Hindi Direct MP4 Mirror)",
            author = "DesiTVHub",
            description = "Direct high-speed Hindi & Bollywood MP4 streams up to 4K.",
            manifestUrl = "https://manifest.desitvhub.eu.org/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Direct MP4", "Hindi"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-hdhub",
            name = "HdHub (Hindi & Dual-Audio 4K/HD)",
            author = "Volecitor",
            description = "Hindi, Dual-Audio Hindi+ & English high-bitrate movies & series.",
            manifestUrl = "https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Dual Audio", "English"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-cncverse",
            name = "CNCVerse Bridge (Hindi OTT & Series)",
            author = "NivinCNC",
            description = "Hindi & Dual-Audio Hindi+ OTT and series direct HLS streams.",
            manifestUrl = "https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Dual Audio"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-raghav-sources",
            name = "Raghav Sources (Anime 1080p HLS & Series)",
            author = "Raghav",
            description = "Direct 1080p HLS anime & series streams via AniLight/Reanime catalog search.",
            manifestUrl = "https://raghav-sources.freedomgamingyt-c35.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Sub", "Dub"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-torrentio",
            name = "Torrentio (Movies, Series & Anime P2P)",
            author = "TheBeastLT",
            description = "Hindi, Dual-Audio, English & Anime (NyaaSi/TokyoTosho/YTS/1337x) seeded torrents.",
            manifestUrl = "https://torrentio.strem.fun/providers=yts,eztv,rarbg,1337x,thepiratebay,kickasstorrents,torrentgalaxy,magnetdl,nyaasi,tokyotosho,anidex|sort=seeders/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Anime", "English", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-meteor",
            name = "Meteor P2P (Movies, Series & Anime)",
            author = "MidnightIgnite",
            description = "High-availability franchise-aware P2P streams for movies, series & anime.",
            manifestUrl = "https://meteorfortheweebs.midnightignite.me/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Movies", "Series", "Anime", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremthru-torz",
            name = "StremThru Torz (P2P Swarm Index)",
            author = "MunifTanjim",
            description = "Fast crowdsourced Torz P2P swarm index for movies, series & anime.",
            manifestUrl = "https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Anime", "English", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-jackettio",
            name = "Jackettio (Jackett & Indexer Aggregator)",
            author = "ElfHosted",
            description = "Aggregated movie, series & anime streams via Jackett indexer backend.",
            manifestUrl = "https://jackettio.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Movies", "Series", "Anime"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-orion",
            name = "Orion (Orionoid Stream Index)",
            author = "Orionoid",
            description = "Fast cached & P2P stream indexer for movies and TV episodes.",
            manifestUrl = "https://5a0d1888fa64-orion.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Movies", "Series", "HD"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-filtorrent",
            name = "Filtorrent P2P (Multi-Indexer & Anime)",
            author = "Filtorrent",
            description = "High-volume multi-indexer P2P torrent streams for movies, series and anime.",
            manifestUrl = "https://ce8c71dcef3b-filtorrent.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Movies", "Anime", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-pipe",
            name = "Pipe Streams (Fast Workers P2P)",
            author = "BoringWays",
            description = "Ultra-fast Cloudflare Workers torrent stream index for series & movies.",
            manifestUrl = "https://pipe.boringways.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Movies", "Series", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-ytztvio",
            name = "Ytztvio (Fast YTS & EZTV P2P)",
            author = "GalacticCapsule",
            description = "Lightweight high-seeder YTS & EZTV P2P MP4/MKV movie and series streams.",
            manifestUrl = "https://ytztvio.galacticcapsule.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Movies", "Series", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-peerflix",
            name = "Peerflix (English & Dual-Audio P2P)",
            author = "Peerflix",
            description = "Fast English & multi-language P2P community streams for movies & series.",
            manifestUrl = "https://peerflix.mov/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("English", "Dual Audio", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-torrentsdb",
            name = "TorrentsDB (Movies, Series & Anime P2P)",
            author = "TorrentsDB",
            description = "Hindi, Dual-Audio, English & Anime seeded torrent index.",
            manifestUrl = "https://torrentsdb.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Anime", "English", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-torrentclaw",
            name = "TorrentClaw (Kitsu Anime & Multi P2P)",
            author = "TorrentClaw",
            description = "Dual-Audio, English & Anime (IMDb + Kitsu) seeded P2P streams.",
            manifestUrl = "https://torrentclaw.com/api/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "English", "Dual Audio"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-aniscraper",
            name = "AniScraper (Nyaa & AnimeTosho Anime)",
            author = "VanoMarb",
            description = "Dedicated Anime torrent index across Nyaa, AnimeTosho & AniRena via Kitsu.",
            manifestUrl = "https://c5541ffce7d3-aniscraper.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Sub", "Dub", "P2P"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-syncler-knaben",
            name = "Knaben Multi-Index (Syncler / Kodi / Nyaa)",
            author = "Syncler / Kodi",
            description = "OpenScrapers JSON API aggregating Nyaa.si Anime, TPB, 1337x & TorrentGalaxy.",
            manifestUrl = "https://api.knaben.org/v1",
            kind = ProviderKind.STREMIO,
            tags = listOf("Syncler", "Kodi", "Anime", "Hindi", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-weyd-solidtorrents",
            name = "SolidTorrents Scraper (Weyd / Syncler P2P)",
            author = "Weyd / Syncler",
            description = "Direct JSON torrent scraper for Hindi, Dual-Audio, English & Anime releases.",
            manifestUrl = "https://solidtorrents.to/api/v1/search?q=hindi",
            kind = ProviderKind.STREMIO,
            tags = listOf("Weyd", "Syncler", "Hindi", "Anime", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-kodi-bitsearch",
            name = "BitSearch Index (Kodi CocoScrapers P2P)",
            author = "Kodi CocoScrapers",
            description = "DHT & tracker torrent search for Hindi, English movies, series & anime.",
            manifestUrl = "https://bitsearch.to/api/v1/search?q=hindi",
            kind = ProviderKind.STREMIO,
            tags = listOf("Kodi", "Hindi", "Anime", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-kodi-nyaa",
            name = "Nyaa.si Anime Index (Kodi / Dual-Audio P2P)",
            author = "Nyaa / Kodi",
            description = "Dedicated live Anime torrent feed for Dual-Audio, English Dub & Sub episodes.",
            manifestUrl = "https://nyaa.si/?page=rss&c=1_2",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Dual Audio", "Kodi", "P2P"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-kodi-eztv",
            name = "EZTV Series Index (Kodi / Syncler P2P)",
            author = "EZTV / Kodi",
            description = "Direct IMDb episode torrent index for English & Dual-Audio TV series.",
            manifestUrl = "https://eztvx.to/api/get-torrents?imdb_id=0903747&limit=5",
            kind = ProviderKind.STREMIO,
            tags = listOf("Series", "Kodi", "Syncler", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stravo",
            name = "Stravo Fallback (VegaMovies · MovieBox MP4)",
            author = "Stravo",
            description = "Fallback HTTPS CDN MP4 mirrors when primary direct providers are unavailable.",
            manifestUrl = "https://stravo.site/local/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Dual Audio", "Fallback"),
            pluginCount = 1,
            category = "Fallback"
        ),
        ProviderConfig(
            id = "stremio-hyper",
            name = "Hyper Fallback (DASH HD)",
            author = "Stravo",
            description = "Fallback DASH mirrors for movies and series.",
            manifestUrl = "https://hyper.stravo.site/local/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "English", "Fallback"),
            pluginCount = 1,
            category = "Fallback"
        ),
        ProviderConfig(
            id = "stremio-playfy",
            name = "PlayFy Live TV & Sports",
            author = "AVOPLAY",
            description = "Built-in Live TV channels, Cricket, Football, News & Entertainment",
            manifestUrl = "/api/playfy/manifest.json",
            kind = ProviderKind.LIVE,
            tags = listOf("Live TV", "Sports"),
            pluginCount = 1,
            category = "Live TV & Sports"
        ),
        ProviderConfig(
            id = "stremio-cricfy",
            name = "CricFy Sports & Live TV",
            author = "CricFy",
            description = "Cricket, Football, FanCode, SonyLiv & live international TV channels",
            manifestUrl = "https://cricfy-stremio-addon.vercel.app/manifest.json",
            kind = ProviderKind.LIVE,
            tags = listOf("Cricket", "Football"),
            pluginCount = 1,
            category = "Live TV & Sports"
        ),
        ProviderConfig(
            id = "live-iptv-hindi",
            name = "IPTV-Org Hindi (Plex / Jellyfin / Kodi)",
            author = "IPTV-Org",
            description = "Verified public Hindi news, movies, music & entertainment HLS channels.",
            manifestUrl = "https://iptv-org.github.io/iptv/languages/hin.m3u",
            kind = ProviderKind.LIVE,
            tags = listOf("Hindi", "Jellyfin", "Kodi", "Plex"),
            pluginCount = 1,
            category = "Live TV & Sports"
        ),
        ProviderConfig(
            id = "live-iptv-india",
            name = "IPTV-Org India (Regional & Live TV M3U)",
            author = "IPTV-Org",
            description = "Indian national & regional live IPTV streams for Kodi/Jellyfin.",
            manifestUrl = "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/in.m3u",
            kind = ProviderKind.LIVE,
            tags = listOf("India", "Hindi", "Kodi"),
            pluginCount = 1,
            category = "Live TV & Sports"
        ),
        ProviderConfig(
            id = "live-freetv-india",
            name = "Free-TV India (Curated Kodi/Plex M3U8)",
            author = "Free-TV",
            description = "Curated high-uptime Indian HD news & entertainment HLS channels.",
            manifestUrl = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_india.m3u8",
            kind = ProviderKind.LIVE,
            tags = listOf("India", "Hindi", "HD"),
            pluginCount = 1,
            category = "Live TV & Sports"
        ),
        ProviderConfig(
            id = "live-samsung-in",
            name = "Samsung TV Plus India (FAST Hindi & Sports)",
            author = "Samsung TV Plus",
            description = "Official free ad-supported Indian movies, music, news & sports streams.",
            manifestUrl = "https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/samsungtvplus_in.m3u",
            kind = ProviderKind.LIVE,
            tags = listOf("Hindi", "FAST", "India"),
            pluginCount = 1,
            category = "Live TV & Sports"
        ),
        ProviderConfig(
            id = "live-plex-in",
            name = "Plex Live TV (Hindi, Bollywood & Cricket FAST)",
            author = "Plex",
            description = "Plex FAST Bollywood, Shemaroo, Sony One & Cricket Gold live channels.",
            manifestUrl = "https://raw.githubusercontent.com/BuddyChewChew/app-m3u-generator/main/playlists/plex_all.m3u",
            kind = ProviderKind.LIVE,
            tags = listOf("Plex", "Hindi", "Cricket"),
            pluginCount = 1,
            category = "Live TV & Sports"
        ),
        ProviderConfig(
            id = "live-fancode-events",
            name = "FanCode Live Events (Kodi / OTT Sports HLS)",
            author = "FanCode Feeds",
            description = "Live cricket & football matches with direct HLS & multi-CDN fallback.",
            manifestUrl = "https://raw.githubusercontent.com/drmlive/fancode-live-events/main/fancode.json",
            kind = ProviderKind.LIVE,
            tags = listOf("FanCode", "Cricket", "Live Sports"),
            pluginCount = 1,
            category = "Live TV & Sports"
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

data class SkipSegment(
    val startMs: Long,
    val endMs: Long,
    val type: String, // "intro" | "outro" | "recap"
    val source: String // "AniSkip" | "IntroDB"
)

data class SkipSegmentsResult(
    val intro: SkipSegment? = null,
    val outro: SkipSegment? = null,
    val recap: SkipSegment? = null
)

data class OnlineSubtitleOption(
    val id: String,
    val fileName: String,
    val language: String,
    val languageCode: String,
    val format: String,
    val downloadUrl: String,
    val isGzip: Boolean,
    val downloads: Int = 0,
    val rating: String = ""
)

