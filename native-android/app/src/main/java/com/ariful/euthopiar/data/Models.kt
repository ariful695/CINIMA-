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
    val pluginCount: Int = 0,
    val category: String = "Streams"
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
            name = "CB-Providers",
            author = "SA7ANI",
            description = "Verified Hindi & multi-audio OTT scrapers (NetMirror, Castle, MovieBox, DesiFlix, VegaMovies, MoviesDrive).",
            manifestUrl = "https://raw.githubusercontent.com/SA7ANI/cb-providers/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Multi language"),
            pluginCount = 28,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-hindi-d3adlyrocket",
            name = "Hindi-Nuvio",
            author = "D3adlyRocket",
            description = "Dedicated Hindi, Bollywood & Dual-Audio Nuvio plugin repository.",
            manifestUrl = "https://raw.githubusercontent.com/D3adlyRocket/Hindi-Nuvio/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Dual Audio"),
            pluginCount = 14,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-abinanthankv-4",
            name = "Spidey",
            author = "Abinanthankv",
            description = "Tamil content manifest for Nuvio.",
            manifestUrl = "https://raw.githubusercontent.com/Abinanthankv/NuvioRepo/refs/heads/master/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Tamil"),
            pluginCount = 10,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-michat88-3",
            name = "Michat88",
            author = "michat88",
            description = "Multi language manifest for various sources.",
            manifestUrl = "https://raw.githubusercontent.com/michat88/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Multi language"),
            pluginCount = 30,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-phisher98-2",
            name = "Phisher",
            author = "phisher98",
            description = "Multi language provider by Phisher.",
            manifestUrl = "https://raw.githubusercontent.com/phisher98/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Multi language"),
            pluginCount = 8,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-d3adlyrocket-1",
            name = "NuvioPlugin All-in-One",
            author = "NuvioPlugin",
            description = "Multi language premium provider.",
            manifestUrl = "https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Multi language"),
            pluginCount = 45,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-yoruix",
            name = "Yoru (Tapframe Mirror)",
            author = "yoruix",
            description = "Hindi, Dual-Audio & Anime multi-language provider for Nuvio (HDHub4u, MoviesDrive, Castle, AllMovieLand, VidnestAnime, HiAnime).",
            manifestUrl = "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Hindi", "Multi language", "Anime"),
            pluginCount = 26,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-saimuelbr-6",
            name = "Saimuelbr",
            author = "saimuelbr",
            description = "Portuguese (BR) content manifest.",
            manifestUrl = "https://raw.githubusercontent.com/saimuelbr/saimuel-nuvio-repo/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Portuguese (BR)"),
            pluginCount = 2,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-gowaru-8",
            name = "Gowaru",
            author = "Gowaru",
            description = "French content manifest for anime and movies.",
            manifestUrl = "https://raw.githubusercontent.com/Gowaru/gowaru-nuvio-providers/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("French"),
            pluginCount = 9,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-mooncrown04-9",
            name = "MoonCrown",
            author = "mooncrown04",
            description = "Turkish content manifest for Nuvio.",
            manifestUrl = "https://raw.githubusercontent.com/mooncrown04/nuviotr/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Turkish"),
            pluginCount = 18,
            category = "Nuvio"
        ),
        ProviderConfig(
            id = "nuvio-kennethjys-10",
            name = "KennethJYS",
            author = "KennethJYS",
            description = "Latino content manifest from KennethJYS.",
            manifestUrl = "https://raw.githubusercontent.com/KennethJYS/Nuvio-Providers-Latino/refs/heads/main/manifest.json",
            kind = ProviderKind.NUVIO,
            tags = listOf("Latino"),
            pluginCount = 6,
            category = "Nuvio"
        )
    )

    val CLOUDSTREAM_REPOS = listOf(
        ProviderConfig(
            id = "cs-phisher",
            name = "Phisher Repo",
            author = "Community",
            description = "Plugins in Hindi, English, and other languages of India. Huge collection of sources.",
            manifestUrl = "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/refs/heads/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang", "english", "hindi"),
            pluginCount = 123,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-megix",
            name = "Megix Repo",
            author = "Community",
            description = "Hindi and English content with a great selection of movie and streaming sources.",
            manifestUrl = "https://raw.githubusercontent.com/SaurabhKaperwan/CSX/builds/CS.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("hindi", "english"),
            pluginCount = 8,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-cncverse",
            name = "CNC Verse Repository",
            author = "Community",
            description = "A diverse repository covering Indian, Tamil, and global streaming content.",
            manifestUrl = "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Cloud-Stream-Extension/refs/heads/builds/CNC.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang", "hindi", "english"),
            pluginCount = 66,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-netmirror",
            name = "Netmirror Repo",
            author = "Community",
            description = "Provides Netflix, Disney Plus, Hotstar, and Prime Video mirror sources.",
            manifestUrl = "https://raw.githubusercontent.com/Sushan64/NetMirror-Extension/refs/heads/builds/Netflix.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("hindi", "english", "multilang"),
            pluginCount = 5,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-redowan",
            name = "Redowan's BDIX Repository",
            author = "Community",
            description = "BDIX-focused Bangladeshi repository with local TV, movies and sports replay content.",
            manifestUrl = "https://raw.githubusercontent.com/redowan99/Redowan-CloudStream/master/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("hindi", "multilang"),
            pluginCount = 18,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-cspr",
            name = "CloudStream Providers",
            author = "Community",
            description = "The only official CloudStream repository maintained by the core team.",
            manifestUrl = "https://raw.githubusercontent.com/recloudstream/extensions/master/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("official", "english"),
            pluginCount = 3,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-mega",
            name = "Mega Repository",
            author = "Community",
            description = "The \"Mega\" plugin adds ALL repositories each time the app is opened. Uninstall after one run if you do not want all repositories.",
            manifestUrl = "https://raw.githubusercontent.com/self-similarity/MegaRepo/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang", "english"),
            pluginCount = 1,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-3rabi",
            name = "3rabi عربي",
            author = "Community",
            description = "Comprehensive Arabic repository with movies, series, anime and local content.",
            manifestUrl = "https://raw.githubusercontent.com/Abodabodd/re-3arabi/refs/heads/main/repo",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("arabic"),
            pluginCount = 36,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-indostream",
            name = "IndoStream Repo",
            author = "Community",
            description = "Indonesian repository with a wide selection of anime and local drama content.",
            manifestUrl = "https://raw.githubusercontent.com/TeKuma25/IndoStream/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("indonesian"),
            pluginCount = 30,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-cloudx",
            name = "CloudX Repository",
            author = "Community",
            description = "Indonesian-focused repository with movies, dramas, and streaming plugins.",
            manifestUrl = "https://raw.githubusercontent.com/Asm0d3usX/CloudX/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("indonesian"),
            pluginCount = 24,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-dogior",
            name = "doGior's Had Enough",
            author = "Community",
            description = "A mix of Italian, English, and international streaming plugins and live TV sources.",
            manifestUrl = "https://raw.githubusercontent.com/doGior/doGiorsHadEnough/refs/heads/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang", "english"),
            pluginCount = 16,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-diegon",
            name = "DieGon / ItaliaInStreaming",
            author = "Community",
            description = "Italian repository with a rich selection of local streaming, anime and sports sources.",
            manifestUrl = "https://pastebin.com/raw/qndZtL6D",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("italian", "multilang"),
            pluginCount = 17,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-cskarma",
            name = "cs-karma",
            author = "Community",
            description = "Multi-language repository focused on sports, anime, drama and international content.",
            manifestUrl = "https://raw.githubusercontent.com/Kraptor123/cs-Karma/refs/heads/master/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang", "english"),
            pluginCount = 41,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-cakestwix",
            name = "CakesTwix (Ukrainian)",
            author = "Community",
            description = "Ukrainian providers repository with local and international streaming content.",
            manifestUrl = "https://raw.githubusercontent.com/CakesTwix/cloudstream-extensions-uk/master/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang"),
            pluginCount = 1,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-lawlietrepo",
            name = "lawlietrepo",
            author = "Community",
            description = "Brazilian Portuguese repository with anime and local streaming sources.",
            manifestUrl = "https://raw.githubusercontent.com/lawlietbr/lietrepo/refs/heads/main/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang"),
            pluginCount = 8,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-italianprovider",
            name = "Italian Providers Repository",
            author = "Community",
            description = "Italian providers repository with popular local streaming sources.",
            manifestUrl = "https://raw.githubusercontent.com/Gian-Fr/ItalianProvider/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("italian"),
            pluginCount = 2,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-saimuel",
            name = "Saimuel Repo",
            author = "Community",
            description = "Brazilian repository with a wide range of anime, films, and streaming sources.",
            manifestUrl = "https://raw.githubusercontent.com/saimuelbr/saimuelrepo/refs/heads/main/builds/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang"),
            pluginCount = 18,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-vietnamese",
            name = "CloudStream Vietnamese",
            author = "Community",
            description = "Vietnamese repository with local streaming, IPTV and sync features.",
            manifestUrl = "https://gitlab.com/tearrs/cloudstream-vietnamese/-/raw/main/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang"),
            pluginCount = 7,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-german",
            name = "German Providers Repository",
            author = "Community",
            description = "German-language repository with public broadcasters, streaming sites and IPTV.",
            manifestUrl = "https://raw.githubusercontent.com/Bnyro/GermanProviders/refs/heads/master/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("german"),
            pluginCount = 16,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-luna712",
            name = "Luna712 Extensions",
            author = "Community",
            description = "Small repository providing archive and video platform integrations.",
            manifestUrl = "https://raw.githubusercontent.com/Luna712/Luna712-CloudStream-Extensions/28885d17ceb7f24782b732b6056085c14c1fd027/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("multilang", "english"),
            pluginCount = 2,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-zzikozz",
            name = "zzikozz / French Repo",
            author = "Community",
            description = "Maintained repository for French streaming providers, anime and TV sources.",
            manifestUrl = "https://raw.githubusercontent.com/zzikozz/frenchCS/refs/heads/main/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("french", "multilang"),
            pluginCount = 15,
            category = "CloudStream"
        ),
        ProviderConfig(
            id = "cs-gramflix",
            name = "GramFlix / French Repo",
            author = "Community",
            description = "Another great French repository for streaming movies and TV series.",
            manifestUrl = "https://raw.githubusercontent.com/tOntOnbOuLii/GramFlix/main/repo.json",
            kind = ProviderKind.CLOUDSTREAM,
            tags = listOf("french", "multilang"),
            pluginCount = 1,
            category = "CloudStream"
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
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-desiflix",
            name = "DesiFlix (Hindi Direct MP4)",
            author = "DesiTVHub",
            description = "Direct high-speed Hindi & Bollywood MP4 streams up to 4K for movies & web series",
            manifestUrl = "https://manifest.desitvhub.eu.org/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Direct MP4", "Hindi"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-hdhub",
            name = "HdHub (Hindi & Multi-Audio HD)",
            author = "Volecitor",
            description = "Hindi, Dual-Audio & English high-bitrate streams for movies, series & anime",
            manifestUrl = "https://hdhub.thevolecitor.qzz.io/eyJ0b3Jib3giOiJ1bnNldCIsInF1YWxpdGllcyI6IjIxNjBwLDEwODBwLDcyMHAiLCJzb3J0IjoiZGVzYyJ9/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "Multi"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-cncverse",
            name = "CNCVerse Bridge (Hindi OTT & Series)",
            author = "NivinCNC",
            description = "Live Indian OTT & Hindi series direct HLS stream bridge",
            manifestUrl = "https://cncverse.dpdns.org/u/p_0w1h8kl2m1r1eu/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "OTT"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-bollywood",
            name = "Bollywood Streams (Hindi P2P)",
            author = "Community",
            description = "Dedicated Hindi, Bollywood & South-dubbed P2P movie streams",
            manifestUrl = "https://bollywood-streams.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "P2P"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-raghav-sources",
            name = "Raghav Sources (Anime & Series HLS)",
            author = "Raghav",
            description = "Direct HLS anime & series aggregator (Re:ANIME, AniLight, AniKoto, AniSuge)",
            manifestUrl = "https://raghav-sources.freedomgamingyt-c35.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Direct HLS"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-showbox",
            name = "Showbox HD",
            author = "Codiv",
            description = "High-speed HD movies & TV series direct servers",
            manifestUrl = "https://showbox.codiv.dpdns.org/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Direct", "HD"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-hianime",
            name = "HiAnime Streams (Sub & Dub)",
            author = "HiAnime",
            description = "Dedicated Anime Sub & Dub HLS streams",
            manifestUrl = "https://streamio-hianime.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Sub/Dub"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-animestream",
            name = "AnimeStream (Workers)",
            author = "Keypop",
            description = "Fast Cloudflare Workers anime streaming addon",
            manifestUrl = "https://animestream-addon.keypop3750.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Fast"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-animee",
            name = "Animee Multi-Server",
            author = "Stravo",
            description = "Multi-server anime episodes & anime movies",
            manifestUrl = "https://animee.stravo.site/local/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "Multi"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-torrentio",
            name = "Torrentio (Hindi & Multi P2P)",
            author = "TheBeastLT",
            description = "Prioritizes Hindi & Dual-Audio seeded torrents at the top across movies, series & anime",
            manifestUrl = "https://torrentio.strem.fun/providers=yts,eztv,rarbg,1337x,thepiratebay,kickasstorrents,torrentgalaxy,magnetdl|language=hindi|sort=seeders/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-torrentclaw",
            name = "TorrentClaw (Multi-Audio P2P)",
            author = "TorrentClaw",
            description = "Fast multi-audio & Hindi Dual-Audio torrent streams for movies, series & anime",
            manifestUrl = "https://torrentclaw.com/api/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Multi", "P2P"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-torrentsdb",
            name = "TorrentsDB (Multi-Audio P2P)",
            author = "TorrentsDB",
            description = "High-seeder multi-audio torrent index for movies, series & anime",
            manifestUrl = "https://torrentsdb.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("P2P", "Index"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-meteor",
            name = "Meteor (Anime & VOD P2P)",
            author = "MidnightIgnite",
            description = "Anime & TV series multi-audio torrent indexer",
            manifestUrl = "https://meteorfortheweebs.midnightignite.me/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime", "P2P"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-torz",
            name = "StremThru Torz (P2P)",
            author = "MunifTanjim",
            description = "Aggregated P2P torrent streams for movies, series & anime",
            manifestUrl = "https://stremthru.13377001.xyz/stremio/torz/eyJzdG9yZXMiOlt7ImMiOiJwMnAiLCJ0IjoiIn1dfQ==/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("P2P", "Multi"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-filtorrent",
            name = "Filtorrent (Multi-Index P2P)",
            author = "Filtorrent",
            description = "Fast seeded P2P torrents with multi-audio index support",
            manifestUrl = "https://ce8c71dcef3b-filtorrent.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("P2P", "Index"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-pipe",
            name = "Pipe Streams",
            author = "BoringWays",
            description = "Workers-backed stream index for series, movies & anime",
            manifestUrl = "https://pipe.boringways.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Fast", "Workers"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-ytztvio",
            name = "Ytztvio (HD P2P Movies)",
            author = "YTS",
            description = "Fast YTS seeded movie index",
            manifestUrl = "https://ytztvio.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("P2P", "HD"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-peerflix",
            name = "Peerflix (Multi P2P)",
            author = "Peerflix",
            description = "Multi-language community P2P streams for movies & series",
            manifestUrl = "https://peerflix.mov/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Multi", "P2P"),
            pluginCount = 1,
            category = "Streams"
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
            id = "stremio-stremionet-bharat-binge",
            name = "Bharat Binge",
            author = "Stremio Community",
            description = "Discover Indian content - Top 10 charts from Netflix, Prime Video, ZEE5, JioHotstar + Hindi, Tamil, Telugu & more regional catalogs",
            manifestUrl = "https://bharat-binge.semi-column.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Hindi & Regional"),
            pluginCount = 1,
            category = "Hindi & Regional"
        ),
        ProviderConfig(
            id = "stremio-stremionet-ratings-aggregator",
            name = "🎯 Ratings Aggregator",
            author = "Stremio Community",
            description = "Tired of tab-hopping? Get all your essential movie and series ratings in one place! Aggregates scores from IMDb, TMDb, Metacritic (critic & user), Common Sense Media, and CringeMDB (parent-safe tags). Streamline your wat",
            manifestUrl = "https://rating-aggregator.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-ai-search",
            name = "AI Search",
            author = "Stremio Community",
            description = "AI-powered movie and series recommendations",
            manifestUrl = "https://stremio.tomz.dev/aisearch/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-aiometadata-elfhosted",
            name = "AIO Metadata",
            author = "Stremio Community",
            description = "A metadata addon for power users. AIOMetadata uses TMDB, TVDB, TVMaze, MyAnimeList, IMDB and Fanart.tv to provide accurate data for movies, series, and anime. You choose the source.",
            manifestUrl = "https://aiometadata.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-stremionet-aio-subtitle-pro",
            name = "AIO Subtitle PRO",
            author = "Stremio Community",
            description = "Subtitle addon using OpenSubtitles PRO, OpenAI for context-aware subtitle translations, Bilingual and SDH support. Visit https://aiosubtitle.org to easily download subtitles.",
            manifestUrl = "https://api.aiosubtitle.org/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-aiolists",
            name = "AIOLists",
            author = "Stremio Community",
            description = "Manage all your lists in one place.",
            manifestUrl = "https://aiolists.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-aiostreams",
            name = "AIOStreams",
            author = "Stremio Community",
            description = "AIOStreams brings your Stremio addons, debrid services and Usenet together into one list, filtered, sorted and formatted your way, and plays it in Stremio or in its own apps for every screen.",
            manifestUrl = "https://aiostreams.elfhosted.com/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-anime-catalogs",
            name = "Anime Catalogs",
            author = "Stremio Community",
            description = "Stremio catalogs for anime from: MyAnimeList, AniDB, AniList, Kitsu, aniSearch, LiveChart.me, Notify.Moe. Also supports filtering by dubbed and optional setting to use Rating Posters from RPDB.",
            manifestUrl = "https://1fe84bc728af-stremio-anime-catalogs.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-stremionet-anime-kitsu",
            name = "Anime Kitsu",
            author = "Stremio Community",
            description = "Unofficial Kitsu.io anime catalog addon",
            manifestUrl = "https://anime-kitsu.strem.fun/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-stremionet-animeo",
            name = "animeo",
            author = "Stremio Community",
            description = "Track your anime progress with anilist while using stremio.",
            manifestUrl = "https://7a625ac658ec-animeo.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-stremionet-animeflv",
            name = "AnimES",
            author = "Stremio Community",
            description = "Add AnimeAV1, Henaojara, TioAnime, Latanime & Apotoxin Fansub functionallity to Stremio, including catalogs, streams and metadata, even showing upcoming episodes in the calendar! Not affiliated with AnimeAV1, Henaojara,",
            manifestUrl = "https://pigamer37.alwaysdata.net/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-nyaa-scraper-stremio",
            name = "AniScraper",
            author = "Stremio Community",
            description = "Stream anime directly from Nyaa, AnimeTosho, AniRena, or TsukiHime. Configure a debrid service for instant streaming. Visit /configure to set up.",
            manifestUrl = "https://c5541ffce7d3-aniscraper.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-stremionet-arabcity",
            name = "ArabCity",
            author = "Stremio Community",
            description = "استمتع بمكتبة ضخمة من الأفلام والمسلسلات العربية",
            manifestUrl = "https://arabcity.fly.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-asian-tv",
            name = "Asian",
            author = "Stremio Community",
            description = "Discover Asian TV shows and movies. Catalog-only addon - use with your streaming addons (Torrentio, etc.)",
            manifestUrl = "https://k-drama-kq1pjckm.on-forge.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-streamio-auto-subs",
            name = "Auto",
            author = "Stremio Community",
            description = "Stremio Subtitles Addon: AI translation of any movie or series into 30+ languages, timing untouched, no ads in subtitles. Works on Stremio, Kodi and Nuvio.",
            manifestUrl = "https://streamio.auto-subs.com/1d33f2ea06c94470074ceb8b/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-betor-v3-oficial",
            name = "BeTor v3 Oficial",
            author = "Stremio Community",
            description = "Busca de torrents brasileiros do BeTor",
            manifestUrl = "https://stremio-betor.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-bingecat-ai-search-catalog-manager",
            name = "Bingecat AI Assistant",
            author = "Stremio Community",
            description = "AI-powered movie and series catalogs from Bingecat. Log in to configure your personal addon before installation.",
            manifestUrl = "https://bingecat.com/stremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-brazuca-torrents",
            name = "Brazuca Torrents",
            author = "Stremio Community",
            description = "Fornece streams de filmes e series dublados de provedores de torrent. Suporta atualmente ApacheTorrent(+), BaixaFilmesTorrentHD(+), EraiRaws(+), HDRTorrent(+), NyaaSi(+), RedeTorrent(+), VacaTorrent(+). (This addon was m",
            manifestUrl = "https://94c8cb9f702d-brazuca-torrents.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-canales-deportivos",
            name = "Canales Deportivos",
            author = "Stremio Community",
            description = "Canales deportivos en vivo (actualizado julio 2026)",
            manifestUrl = "https://139c618fc3f4-canales-deportivos.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-cartoon-network",
            name = "Cartoon Network",
            author = "Stremio Community",
            description = "The Cartoon Network Stremio Addon lets you stream a wide range of Cartoon Network shows directly within Stremio. It’s a community-made, unofficial addon.",
            manifestUrl = "https://e1fc7808b5de-stremio-cartoon-network.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-cinetorrent",
            name = "CineTorrent",
            author = "Stremio Community",
            description = "Find Multi Language Torrent Streams for Movies and TV Shows supports (Brazilian Portuguese and English) - (TV Shows Support Comming Soon)",
            manifestUrl = "https://150203dd784e-cinetorrent-addon.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-comet",
            name = "Comet",
            author = "Stremio Community",
            description = "Stremio&#x27;s fastest torrent/debrid search add-on.",
            manifestUrl = "https://comet.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-cometnet-elfhosted",
            name = "CometNet",
            author = "Stremio Community",
            description = "Stremio&#x27;s fastest torrent/debrid search add-on.",
            manifestUrl = "https://cometnet.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-content-deep-dive-companion",
            name = "Content Deep Dive Companion",
            author = "Stremio Community",
            description = "A comprehensive companion addon that provides detailed content information, cast details, reviews, and production insights for movies and series.",
            manifestUrl = "https://stremio-content-deepdive-addon-dc8f7b513289.herokuapp.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-debrid-search",
            name = "Debrid Search",
            author = "Stremio Community",
            description = "Stremio Addon to search downloads and torrents in your Debrid cloud",
            manifestUrl = "https://68d69db7dc40-debrid-search.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-fenixflix",
            name = "FenixFlix",
            author = "Stremio Community",
            description = "Addon de filmes, séries, novelas, doramas e animes dublados e legendados em português (PT-BR), com conteúdos em qualidade HD e 4K",
            manifestUrl = "https://fenixflix.fenixhub.online/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-flix-streams",
            name = "Flix",
            author = "Stremio Community",
            description = "Movies, series, anime, live TV, sports, 4K/REMUX sources, media libraries, and built-in subtitles in one Stremio addon.",
            manifestUrl = "https://flixnest.app/flix-streams/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-froststream",
            name = "FrostStream",
            author = "Stremio Community",
            description = "Filmes e séries com reprodução rapida, multiplas fontes para assistir, e sobretudo sem travamentos e com ótima qualidade. Aproveite sem interrupções.",
            manifestUrl = "https://froststream.cloutteam.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-gtsubs",
            name = "GTSubs",
            author = "Stremio Community",
            description = "Auto-translate subtitles using Google Translate",
            manifestUrl = "https://gtsubs.strem.top/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-horror",
            name = "Horror",
            author = "Stremio Community",
            description = "Every kind of scary, sorted. Build your own horror shelf from 20 subgenres (slasher, folk horror, giallo and more), seven decades from the 60s on, 20 franchises, horror on 12 streaming services and 17 special rows like T",
            manifestUrl = "https://horror.debrid.in/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-hyper",
            name = "Hyper",
            author = "Stremio Community",
            description = "Provides fast streams for movies and tv-series",
            manifestUrl = "https://hyper.stravo.site/local/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-ilcorsaroviola",
            name = "IlCorsaroViola",
            author = "Stremio Community",
            description = "Streaming da UIndex, CorsaroNero DB local, Knaben e Jackettio con o senza Real-Debrid, Torbox e Alldebrid.",
            manifestUrl = "https://icv.stremio-italia.eu/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-imdb-catalogs",
            name = "IMDB Catalogs",
            author = "Stremio Community",
            description = "IMDB Movie and Series lists. Supports optional settings to use Rating Posters from RPDB.",
            manifestUrl = "https://1fe84bc728af-imdb-catalogs.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-imdb-ratings",
            name = "IMDb Ratings",
            author = "Stremio Community",
            description = "Shows IMDb ratings for movies and individual TV episodes with a completely configurable format. Works with anime.",
            manifestUrl = "https://imdbratings.kgenovz.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-stremionet-intell-debridsearch",
            name = "Intelligent Debrid Search",
            author = "Stremio Community",
            description = "A smarter Stremio add-on to search downloads and torrents in your Debrid cloud.",
            manifestUrl = "https://intell-debridsearch.nepiraw.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-jackettio",
            name = "Jackettio",
            author = "Stremio Community",
            description = "Stremio addon that resolve streams using Jackett and Debrid. It seamlessly integrates with private trackers.",
            manifestUrl = "https://jackettio.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-k-dramas-binged",
            name = "K",
            author = "Stremio Community",
            description = "Get daily-updated catalog of the latest Korean Dramas and Japanese Dramas with curated user lists. All 4 Catalogs: K-dramas - Latest, Trending Kdramas - This Week, MyDramaList - Top KDramas All Time, Japanese Drama - Lat",
            manifestUrl = "https://83e20802dcf1-kdramacrush.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-knightcrawler-elfhosted",
            name = "KnightCrawler",
            author = "Stremio Community",
            description = "KnightCrawler Community: torrent streams provided by popular trackers and DMM hashes",
            manifestUrl = "https://knightcrawler.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-latinobrid",
            name = "Latinobrid",
            author = "Stremio Community",
            description = "Tus películas y series en español latino, en la mejor calidad!",
            manifestUrl = "https://latinobrid.stremx.net/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-marvel",
            name = "Marvel",
            author = "Stremio Community",
            description = "Watch the entire Marvel catalog! MCU and X-Men (chronologically organized), Movies, Series, and Animations!",
            manifestUrl = "https://addon-marvel.gonp.deno.net/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-marvel2",
            name = "Marvel",
            author = "Stremio Community",
            description = "Marvel in one place — every Marvel film and series, from the MCU saga (Iron Man to Avengers and beyond) to the Netflix Defenders, X-Men, Spider-Man, animated classics and more. Browse Marvel Movies and Marvel Series sepa",
            manifestUrl = "https://h-gate.site/marvel/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-mediafusion-elfhosted",
            name = "MediaFusion",
            author = "Stremio Community",
            description = "MediaFusion — universal torrent & debrid streaming addon for Stremio",
            manifestUrl = "https://mediafusion.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-mico-leao-dublado",
            name = "Mico",
            author = "Stremio Community",
            description = "Assista a FILMES dublados em português de GRAÇA! HD e FULLHD!",
            manifestUrl = "https://27a5b2bfe3c0-stremio-brazilian-addon.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-mist",
            name = "Mist",
            author = "Stremio Community",
            description = "HTTP Addon for chinese content",
            manifestUrl = "https://mist-sage.vercel.app/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-more-like-this",
            name = "More Like This",
            author = "Stremio Community",
            description = "Shows recommendations from various sources",
            manifestUrl = "https://bbab4a35b833-more-like-this.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-muvibox",
            name = "Muvibox",
            author = "Stremio Community",
            description = "Movies, Series, Anime streams and substitles from Netflix, Disney+, Prime Video, Apple TV+, Paramount+, HBO Max, Crunchyroll, Vidio, etc. PRO version available on https://muvipro.inulpc.web.id/configure",
            manifestUrl = "https://muvibox.znzcloud.my.id/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-stremionet-mytrakt-sync-elfhosted",
            name = "MyTrakt Sync",
            author = "Stremio Community",
            description = "Access your Trakt.tv watchlists, collections, custom lists, trending content and calendars directly in Stremio. Seamlessly browse your personal movie and TV show catalogs with genre filtering and search capabilities, Ful",
            manifestUrl = "https://mytrakt.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-nickelodeon",
            name = "Nickelodeon",
            author = "Stremio Community",
            description = "The Nickelodeon Stremio Addon brings your favorite Nickelodeon movies and series right to your screen.",
            manifestUrl = "https://e1fc7808b5de-stremio-nickelodeon.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-nuvio-streams",
            name = "Nuvio Streams",
            author = "Stremio Community",
            description = "Fast direct HTTP multi-language streams for movies & series without torrenting.",
            manifestUrl = "https://nuviostreams.hayd.uk/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-webstreamr-mbg",
            name = "WebStreamrMBG",
            author = "Stremio Community",
            description = "Direct HTTPS web streams for movies & TV series across multiple languages.",
            manifestUrl = "https://87d6a6ef6b58-webstreamrmbg.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-omnicatalogs",
            name = "OmniCatalogs",
            author = "Stremio Community",
            description = "Every streaming platform&#x27;s catalog in one addon. Discover what&#x27;s popular, trending, and new on Netflix, Disney+, HBO Max, Prime Video, and many more — organized by country and language, with translated cover ar",
            manifestUrl = "https://5cfe2edf73d5-omnicatalogs.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-one-pace-addon",
            name = "One Pace Addon",
            author = "Stremio Community",
            description = "OFFICIAL One Pace addon for Stremio (https://onepace.net/). Go to Discover -&gt; Series -&gt; One Pace to watch.",
            manifestUrl = "https://fedew04.github.io/OnePaceStremio/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-opensubtitles-pro",
            name = "opensubtitles PRO",
            author = "Stremio Community",
            description = "ad-free and spam-free subtitles addon",
            manifestUrl = "https://opensubtitlesv3-pro.dexter21767.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-opensubtitles-v3",
            name = "OpenSubtitles v3",
            author = "Stremio Community",
            description = "OpenSubtitles v3 Addon for Stremio",
            manifestUrl = "https://opensubtitles-v3.strem.io/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-orion",
            name = "Orion",
            author = "Stremio Community",
            description = "Orion Stremio Addon, allows Orion-indexed torrent, usenet and hoster links to be played on Stremio. Cached links can be played with RealDebrid, AllDebrid, Debrid-Link, Premiumize or Offcloud. Torrents can be streamed wit",
            manifestUrl = "https://5a0d1888fa64-orion.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-penguplay",
            name = "PenguPlay",
            author = "Stremio Community",
            description = "Stream movies and series in Stremio with configurable provider and quality filters.",
            manifestUrl = "https://pengu.uk/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-plexio",
            name = "Plexio",
            author = "Stremio Community",
            description = "Play movies and series from plex.tv.",
            manifestUrl = "https://plexio.stream/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-ratings",
            name = "Ratings",
            author = "Stremio Community",
            description = "Display Scores & Age Ratings at the top of your streams in Stremio. Now completely free for everyone — display up to 8 Scores & 3 Age Ratings, Vote Counts, Color Markers, and Overall Rating. Please configure before insta",
            manifestUrl = "https://72059fbbd1e5-stremio-addon-ratings.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-rotten-tomatoes",
            name = "Rotten Tomatoes",
            author = "Stremio Community",
            description = "Certified Fresh Movies to Stream at Home and Best TV Shows.",
            manifestUrl = "https://7a82163c306e-rottentomatoes.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-rpdb-catalogs",
            name = "RPDB Catalogs",
            author = "Stremio Community",
            description = "Catalogs to accurately track new / popular / best releases, and add ratings from all popular rating websites to posters. Based on the RatingPosterDB API.",
            manifestUrl = "https://1fe84bc728af-rpdb.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-scyllapick",
            name = "ScyllaPick",
            author = "Stremio Community",
            description = "Merges and ranks streams from your other add-ons and tags them with one bingeGroup so auto-next keeps working.",
            manifestUrl = "https://scyllapick.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-sootio",
            name = "Sootio",
            author = "Stremio Community",
            description = "Your ultimate debrid companion. Sootio intelligently searches your debrid services for cached torrents, using a smart, tiered scoring system to prioritize the highest quality streams first.",
            manifestUrl = "https://sootio.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-spanish-streams",
            name = "Spanish Streams",
            author = "Stremio Community",
            description = "Películas y series con audio en español (latino, castellano o genérico). Catálogos y streams solo con fuentes que tengan audio en español.",
            manifestUrl = "https://965d83ef8484-stremio-latino.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-star-wars-universe",
            name = "Star Wars Universe",
            author = "Stremio Community",
            description = "Explore the Star Wars Universe by sagas, series, eras, and more!",
            manifestUrl = "https://addon-star-wars-u9e3.onrender.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-stravo",
            name = "Stravo",
            author = "Stremio Community",
            description = "For movies and your favorite TV shows - with subtitles",
            manifestUrl = "https://stravo.site/local/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-stravo-ii",
            name = "Stravo II",
            author = "Stremio Community",
            description = "Collections and streams of movies, tv series with audio dub of your choice",
            manifestUrl = "https://v2.stravo.site/local/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-streailer-trailer-provider",
            name = "Streailer",
            author = "Stremio Community",
            description = "Trailer provider with multi-language support. TMDB → YouTube fallback → TMDB en-US. Season recaps for TV series.",
            manifestUrl = "https://streailer.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-streaming-catalogs",
            name = "Streaming Catalogs",
            author = "Stremio Community",
            description = "Trending movies and series on Netflix, HBO Max, Disney+, Apple TV+ and more. Configure to choose your favourite services.",
            manifestUrl = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-streaming-catalogs-plus",
            name = "Streaming Catalogs Plus",
            author = "Stremio Community",
            description = "Streaming Catalog Plus organizes general movies and series by platform (Netflix, Disney+, Prime Video, HBO Max, SkyShowtime and Crunchyroll), excluding kids content and adding initial-letter subcategories, region, langua",
            manifestUrl = "https://scplus.duckdns.org/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-streamvix-elfhosted",
            name = "StreamViX",
            author = "Stremio Community",
            description = "StreamViX addon con Vixsrc, Guardaserie, Altadefinizione, AnimeUnity, AnimeSaturn, AnimeWorld, Eurostreaming, TV ed Eventi Live",
            manifestUrl = "https://streamvix.hayd.uk/%7B%22tmdbApiKey%22%3A%22%22%2C%22mediaFlowProxyUrl%22%3A%22%22%2C%22mediaFlowProxyPassword%22%3A%22%22%2C%22animeunityEnabled%22%3A%22on%22%2C%22animesaturnEnabled%22%3A%22on%22%2C%22animeworldEnabled%22%3A%22on%22%7D/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-streamx",
            name = "StreamX",
            author = "Stremio Community",
            description = "UPDATE! Recreate with install name + salt and enable For you for a stable URL and personalized catalog. High-quality, filtered torrents from public indexers.",
            manifestUrl = "https://streamx.electron.al/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-stremboxd",
            name = "Stremboxd",
            author = "Stremio Community",
            description = "Letterboxd for Stremio: popular films, Top 250, watchlist, custom lists, genre & decade filters, and search. Configure at https://stremboxd.com. Everything here stays free. Supporting pays the hosting and adds automatic",
            manifestUrl = "https://api.stremboxd.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-stremio-community-subtitles",
            name = "Stremio Community Subtitles",
            author = "Stremio Community",
            description = "Community-driven subtitle addon for Stremio with user accounts and uploading.",
            manifestUrl = "https://stremio-community-subtitles.top/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-stremio-liked",
            name = "Stremio Liked",
            author = "Stremio Community",
            description = "Official Stremio liked movies / series catalogs for your account",
            manifestUrl = "https://likes.stremio.com/addons/liked/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-stremio-stats",
            name = "Stremio Stats",
            author = "Stremio Community",
            description = "How many movies you’ve watched on Stremio, how many hours, your favourite genres, directors, days and times, and the list of all of them. Open \"Configure\" for the full dashboard.",
            manifestUrl = "https://stremiostats.stream/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-stremio-status",
            name = "Stremio Status",
            author = "Stremio Community",
            description = "Shows health status of stremio addons & services",
            manifestUrl = "https://addon.stremio-status.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-stremthru-list",
            name = "StremThru List",
            author = "Stremio Community",
            description = "Stremio Addon for accessing Lists",
            manifestUrl = "https://stremthru.13377001.xyz/stremio/list/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-subdl-subtitles",
            name = "SubDL Subtitles",
            author = "Stremio Community",
            description = "Unofficial addon for getting subtitles from SubDL.com",
            manifestUrl = "https://subdl.strem.top/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-submaker-elfhosted",
            name = "SubMaker",
            author = "Stremio Community",
            description = "Configuration Error: Session token not found or expired. Please reconfigure the addon to continue using it.",
            manifestUrl = "https://submaker.elfhosted.com/addon/bedadbea77057c6e79adb38710386e3d/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-subsense",
            name = "SubSense",
            author = "Stremio Community",
            description = "Subtitle aggregator that fetches subtitles in your selected languages from multiple sources including OpenSubtitles, SubDL, SubSource, AnimeTosho and more.",
            manifestUrl = "https://subsense.nepiraw.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-subsource-subtitles",
            name = "SubSource Subtitles",
            author = "Stremio Community",
            description = "Unofficial addon for getting subtitles from SubSource.net",
            manifestUrl = "https://subsource.strem.top/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-subtito",
            name = "Subtito",
            author = "Stremio Community",
            description = "AI translated subtitles in your language. Works with your own OpenRouter key.",
            manifestUrl = "https://subtito.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Subtitles"),
            pluginCount = 1,
            category = "Subtitles"
        ),
        ProviderConfig(
            id = "stremio-stremionet-syncribullet",
            name = "syncribullet",
            author = "Stremio Community",
            description = "App that mixes your syncs",
            manifestUrl = "https://56bca7d190fc-syncribullet.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-the-movie-database-addon",
            name = "The Movie Database Addon",
            author = "Stremio Community",
            description = "Stremio addon that provides rich metadata for movies and TV shows from TMDB, featuring customizable catalogs, multi-language support, favorites lists, watchlist, ratings, and IMDb integration. Current settings: Language:",
            manifestUrl = "https://94c8cb9f702d-tmdb-addon.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-thepiratebay-catalog",
            name = "ThePirateBay Catalog",
            author = "Stremio Community",
            description = "Addon providing a catalog and search from The Pirate Bay.",
            manifestUrl = "https://5db836ec3ef8-thepiratebay-ctl.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-tmdb-collections",
            name = "TMDB Collections",
            author = "Stremio Community",
            description = "Addon lets you explore TMDB Collections, which are essentially grouped movie series. Discover collections featuring newly released movies or browse catalogs of popular and top-rated collections. You can filter by genre o",
            manifestUrl = "https://61ab9c85a149-tmdb-collections.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-toast-translator-elfhosted",
            name = "Toast Translator",
            author = "Stremio Community",
            description = "Translator for catalog addons!",
            manifestUrl = "https://toast-translator.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-top-streaming",
            name = "TOP Streaming",
            author = "Stremio Community",
            description = "Top 10 charts from 48 streaming platforms in 92 countries, refreshed every night, plus Letterboxd, MyAnimeList, Ranker, Shudder, IMDb and Simkl lists, a new list, director and actor every day or week, and your own lists.",
            manifestUrl = "https://top-streaming.stream/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-top-x",
            name = "TOP X",
            author = "Stremio Community",
            description = "Classifiche Top X con cover numerate HD per Nuvio & Stremio",
            manifestUrl = "https://topx.stremio-italia.eu/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-torrent-catalogs",
            name = "Torrent Catalogs",
            author = "Stremio Community",
            description = "Provides catalogs for movies/series/anime based on top seeded torrents. Requires Kitsu addon for anime.",
            manifestUrl = "https://torrent-catalogs.strem.fun/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-stremionet-voteit",
            name = "VoteIt",
            author = "Stremio Community",
            description = "Pick what to watch together. Everyone votes on their phone, and the winners appear as a row on your Stremio home screen. Tap Configure to start or join a group.",
            manifestUrl = "https://voteit.co.uk/VOTEIT/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-watch-next",
            name = "Watch Next",
            author = "Stremio Community",
            description = "Shows similar movies and series right below what you’re currently watching using TMDb recommendations.",
            manifestUrl = "https://099757617587-watch-next.baby-beamup.club/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-watchly",
            name = "Watchly",
            author = "Stremio Community",
            description = "Movie and series recommendations based on your Stremio library.",
            manifestUrl = "https://watchly.elfhosted.com/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Catalogs"),
            pluginCount = 1,
            category = "Catalogs"
        ),
        ProviderConfig(
            id = "stremio-stremionet-yastream",
            name = "yastream",
            author = "Stremio Community",
            description = "Yet Another Stream. Stream asian dramas, series and movies directly with multiple providers. Support catalogs with country selection. Powered by TMDB and TVDB for metadata",
            manifestUrl = "https://yastream.tamthai.de/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-youtubio-elfhosted",
            name = "YouTubio",
            author = "Stremio Community",
            description = "Watch YouTube videos, subscriptions, watch later, and history in Stremio.",
            manifestUrl = "https://youtubio.elfhosted.com/%7B%7D/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-ytztvio",
            name = "Ytztvio",
            author = "Stremio Community",
            description = "Stremio Wrapper for YTS and EZTV Torrents",
            manifestUrl = "https://ytztvio.galacticcapsule.workers.dev/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-stremionet-yukistreams",
            name = "Yukistreams",
            author = "Stremio Community",
            description = "Asian streaming gateway for Stremio — anime and Asian drama (Korean / Japanese / Chinese / Hong Kong primary, with Thai / Filipino sources alongside), plus international movies and series. Anime catalogs include genre/ye",
            manifestUrl = "https://stremio.yukistreams.xyz/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Anime"),
            pluginCount = 1,
            category = "Anime"
        ),
        ProviderConfig(
            id = "stremio-torrentio-public-stream-",
            name = "Torrentio (Public Stream Addon)",
            author = "Stremio Preset",
            description = "Scrapes popular multi-resolution streams with multi-language audio & subs",
            manifestUrl = "https://torrentio.strem.fun/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Streams"
        ),
        ProviderConfig(
            id = "stremio-cncverse-bridge-hindi-mu",
            name = "CNCVerse Bridge (Hindi & Multi)",
            author = "Stremio Preset",
            description = "High-availability Hindi, Bollywood & Dual-Audio direct streams",
            manifestUrl = "https://cncverse.dpdns.org/manifest.json",
            kind = ProviderKind.STREMIO,
            tags = listOf("Streams"),
            pluginCount = 1,
            category = "Hindi & Regional"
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
