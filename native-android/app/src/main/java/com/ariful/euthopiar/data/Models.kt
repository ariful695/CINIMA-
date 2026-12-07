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
    val note: String? = null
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
    val statusText: String = "LIVE",
    val channelId: String? = null,
    val streamUrl: String? = null
)

data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val durationFormatted: String = "0:00",
    val coverUrl: String = "",
    val audioUrl: String = "",
    val releaseYear: String = "",
    val language: String = "English",
    val genre: String = ""
)

data class MusicAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val year: String = ""
)

data class MusicArtist(
    val id: String,
    val name: String,
    val imageUrl: String
)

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
