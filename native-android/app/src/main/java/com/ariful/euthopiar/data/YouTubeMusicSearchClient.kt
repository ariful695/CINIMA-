package com.ariful.euthopiar.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Direct YouTube Music WEB_REMIX search adapter.
 *
 * Queries unfiltered search shelves alongside Songs and Videos filtered searches in parallel
 * so results include real durations, proper artist attribution (ignoring "Song"/"Video" type labels),
 * album associations, and playable YouTube videos for audio-only streaming.
 */
internal object YouTubeMusicSearchClient {
    private const val CLIENT_VERSION = "1.20250616.01.00"
    private const val SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val SUGGEST_URL = "https://music.youtube.com/youtubei/v1/music/get_search_suggestions?prettyPrint=false"
    private const val PARAMS_SONGS = "Eg-KAQwIARAAGAAgACgAMABqChAEEAUQAxAKEAk="
    private const val PARAMS_VIDEOS = "EgWKAQIQAWoKEAMQBBAJEAoQBQ=="

    private val NON_ARTIST_TOKENS = setOf(
        "song", "video", "single", "ep", "album", "playlist", "artist", "profile",
        "podcast", "episode", "radio", "track"
    )
    private val PLAYS_OR_VIEWS_REGEX = Regex("\\b(?:plays?|views?|listeners?|crore|lakh)\\b", RegexOption.IGNORE_CASE)
    private val DURATION_TOKEN_REGEX = Regex("(?<!\\d)(\\d{1,2}:\\d{2}(?::\\d{2})?)(?!\\d)")
    private val YEAR_ONLY_REGEX = Regex("^(?:19|20)\\d{2}$")
    private val SPOKEN_DURATION_MIN_SEC = Regex("(\\d+)\\s*min(?:ute)?s?(?:,\\s*|\\s+)(\\d+)\\s*sec(?:ond)?s?", RegexOption.IGNORE_CASE)
    private val SPOKEN_DURATION_SEC_ONLY = Regex("(\\d+)\\s*sec(?:ond)?s?", RegexOption.IGNORE_CASE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun context(): JSONObject = JSONObject().put(
        "context",
        JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", CLIENT_VERSION)
                .put("hl", "en")
                .put("gl", "IN")
                .put("utcOffsetMinutes", 330)
        )
    )

    private suspend fun request(url: String, body: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val requestBody = body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(url)
                .post(requestBody)
                .header("Accept", "application/json")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .header("X-Goog-Api-Format-Version", "2")
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", CLIENT_VERSION)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.string()?.let(::JSONObject)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun search(query: String): AvoRepository.MusicSearchPayload {
        if (query.isBlank()) return AvoRepository.MusicSearchPayload()

        val (allRoot, songsRoot, videosRoot) = coroutineScope {
            val allDeferred = async { request(SEARCH_URL, context().put("query", query)) }
            val songsDeferred = async {
                request(SEARCH_URL, context().put("query", query).put("params", PARAMS_SONGS))
            }
            val videosDeferred = async {
                request(SEARCH_URL, context().put("query", query).put("params", PARAMS_VIDEOS))
            }
            Triple(allDeferred.await(), songsDeferred.await(), videosDeferred.await())
        }

        if (allRoot == null && songsRoot == null && videosRoot == null) {
            return AvoRepository.MusicSearchPayload()
        }

        val songs = LinkedHashMap<String, MusicTrack>()
        val videos = LinkedHashMap<String, MusicTrack>()
        val albums = LinkedHashMap<String, MusicAlbum>()
        val artists = LinkedHashMap<String, MusicArtist>()
        val playlists = LinkedHashMap<String, MusicPlaylist>()

        fun mergeTrack(target: LinkedHashMap<String, MusicTrack>, incoming: MusicTrack) {
            val existing = target[incoming.id]
            if (existing == null) {
                target[incoming.id] = incoming
            } else {
                val mergedDurationSec = if (existing.durationSec > 0) existing.durationSec else incoming.durationSec
                val mergedDurationFmt = when {
                    existing.durationFormatted.isNotBlank() && existing.durationFormatted != "0:00" -> existing.durationFormatted
                    incoming.durationFormatted.isNotBlank() && incoming.durationFormatted != "0:00" -> incoming.durationFormatted
                    mergedDurationSec > 0 -> formatDuration(mergedDurationSec)
                    else -> ""
                }
                target[incoming.id] = existing.copy(
                    title = existing.title.takeIf { it != "Unknown Track" } ?: incoming.title,
                    artist = existing.artist.takeIf { it != "Unknown Artist" && it.lowercase() !in NON_ARTIST_TOKENS } ?: incoming.artist,
                    album = existing.album.ifBlank { incoming.album },
                    albumId = existing.albumId.ifBlank { incoming.albumId },
                    artistId = existing.artistId.ifBlank { incoming.artistId },
                    durationSec = mergedDurationSec,
                    durationFormatted = mergedDurationFmt,
                    coverUrl = existing.coverUrl.ifBlank { incoming.coverUrl },
                    releaseYear = existing.releaseYear.ifBlank { incoming.releaseYear },
                    explicit = existing.explicit || incoming.explicit,
                    isVideo = existing.isVideo || incoming.isVideo,
                )
            }
        }

        // 1. Parse Songs-filtered response first/in-parallel map so duration & album metadata are rich
        if (songsRoot != null) {
            collectObjects(songsRoot, "musicResponsiveListItemRenderer").forEach { renderer ->
                val parsed = parseRenderer(renderer, forceVideoFlag = false)
                if (parsed is ParsedMusic.Song) {
                    mergeTrack(songs, parsed.value.copy(isVideo = false))
                }
            }
        }

        // 2. Parse Videos-filtered response cleanly into videos map (audio-playable via InnerTube!)
        if (videosRoot != null) {
            collectObjects(videosRoot, "musicResponsiveListItemRenderer").forEach { renderer ->
                val parsed = parseRenderer(renderer, forceVideoFlag = true)
                if (parsed is ParsedMusic.Song) {
                    mergeTrack(videos, parsed.value.copy(isVideo = true))
                }
            }
        }

        // 3. Parse general unfiltered shelves (Top Result card, mixed Songs, Albums, Artists, Playlists)
        if (allRoot != null) {
            collectObjects(allRoot, "musicCardShelfRenderer").forEach { card ->
                parseCard(card)?.let { item ->
                    when (item) {
                        is ParsedMusic.Song -> {
                            val enriched = songs[item.value.id]?.let { s ->
                                mergePair(item.value, s)
                            } ?: videos[item.value.id]?.let { v ->
                                mergePair(item.value, v)
                            } ?: item.value
                            if (enriched.isVideo) {
                                mergeTrack(videos, enriched)
                            } else {
                                mergeTrack(songs, enriched)
                            }
                        }
                        is ParsedMusic.Album -> albums.putIfAbsent(item.value.id, item.value)
                        is ParsedMusic.Artist -> artists.putIfAbsent(item.value.id, item.value)
                        is ParsedMusic.Playlist -> playlists.putIfAbsent(item.value.id, item.value)
                    }
                }
            }

            collectObjects(allRoot, "musicResponsiveListItemRenderer").forEach { renderer ->
                parseRenderer(renderer)?.let { item ->
                    when (item) {
                        is ParsedMusic.Song -> {
                            if (item.value.isVideo || videos.containsKey(item.value.id)) {
                                mergeTrack(videos, item.value.copy(isVideo = true))
                                // Keep enriched video out of Songs unless Songs already returned it explicitly
                                if (songs.containsKey(item.value.id)) {
                                    mergeTrack(songs, item.value.copy(isVideo = false))
                                }
                            } else {
                                mergeTrack(songs, item.value)
                            }
                        }
                        is ParsedMusic.Album -> albums.putIfAbsent(item.value.id, item.value)
                        is ParsedMusic.Artist -> artists.putIfAbsent(item.value.id, item.value)
                        is ParsedMusic.Playlist -> playlists.putIfAbsent(item.value.id, item.value)
                    }
                }
            }

            collectObjects(allRoot, "musicTwoRowItemRenderer").forEach { renderer ->
                parseTwoRow(renderer)?.let { item ->
                    when (item) {
                        is ParsedMusic.Song -> {
                            if (item.value.isVideo) mergeTrack(videos, item.value)
                            else mergeTrack(songs, item.value)
                        }
                        is ParsedMusic.Album -> albums.putIfAbsent(item.value.id, item.value)
                        is ParsedMusic.Artist -> artists.putIfAbsent(item.value.id, item.value)
                        is ParsedMusic.Playlist -> playlists.putIfAbsent(item.value.id, item.value)
                    }
                }
            }
        }

        // 4. Fallback: if WEB_REMIX returned very few songs (missing track issue), query standard YouTube search
        if (songs.size < 4 && videos.size < 4) {
            runCatching { searchYouTubeFallback(query) }.getOrDefault(emptyList()).forEach { ytTrack ->
                if (songs.size < 12) mergeTrack(songs, ytTrack.copy(isVideo = false))
                mergeTrack(videos, ytTrack.copy(isVideo = true))
            }
        }

        // Cross-enrich any remaining songs from videos map if same videoId lacks duration
        songs.keys.toList().forEach { id ->
            val song = songs[id] ?: return@forEach
            val video = videos[id]
            if (song.durationSec <= 0 && video != null && video.durationSec > 0) {
                songs[id] = song.copy(
                    durationSec = video.durationSec,
                    durationFormatted = video.durationFormatted
                )
            }
        }

        return AvoRepository.MusicSearchPayload(
            songs = songs.values.toList(),
            videos = videos.values.toList(),
            albums = albums.values.toList(),
            artists = artists.values.toList(),
            playlists = playlists.values.toList()
        )
    }

    private suspend fun searchYouTubeFallback(query: String): List<MusicTrack> {
        val body = JSONObject()
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20250616.01.00")
                        .put("hl", "en")
                        .put("gl", "US")
                )
            )
            .put("query", "$query song")
        val root = request("https://www.youtube.com/youtubei/v1/search?prettyPrint=false", body) ?: return emptyList()
        val renderers = collectObjects(root, "videoRenderer")
        val out = ArrayList<MusicTrack>()
        for (r in renderers) {
            val vid = r.optString("videoId").trim()
            if (vid.length != 11) continue
            val title = text(r.optJSONObject("title")).trim()
            if (title.isBlank()) continue
            val channel = text(r.optJSONObject("ownerText")).ifBlank { text(r.optJSONObject("longBylineText")) }.trim()
            val lenStr = text(r.optJSONObject("lengthText")).trim()
            val durSec = lenStr.split(':').mapNotNull { it.toIntOrNull() }.let { parts ->
                when (parts.size) {
                    2 -> parts[0] * 60 + parts[1]
                    3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                    else -> 0
                }
            }
            // Skip shorts/clips (< 35s) and long compilations/mixes (> 12m) for song searches
            if (durSec in 1..34 || durSec > 720) continue
            val thumbs = r.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val cover = if (thumbs != null && thumbs.length() > 0) bestThumbnailUrl(thumbs) else ""
            out.add(
                MusicTrack(
                    id = vid,
                    title = title,
                    artist = channel.removeSuffix(" - Topic").ifBlank { "YouTube" },
                    durationSec = durSec,
                    durationFormatted = formatDuration(durSec),
                    coverUrl = cover,
                    isVideo = true
                )
            )
            if (out.size >= 10) break
        }
        return out
    }

    private fun mergePair(primary: MusicTrack, secondary: MusicTrack): MusicTrack {
        val durSec = if (primary.durationSec > 0) primary.durationSec else secondary.durationSec
        val durFmt = when {
            primary.durationFormatted.isNotBlank() && primary.durationFormatted != "0:00" -> primary.durationFormatted
            secondary.durationFormatted.isNotBlank() && secondary.durationFormatted != "0:00" -> secondary.durationFormatted
            durSec > 0 -> formatDuration(durSec)
            else -> ""
        }
        return primary.copy(
            artist = primary.artist.takeIf { it != "Unknown Artist" && it.lowercase() !in NON_ARTIST_TOKENS } ?: secondary.artist,
            album = primary.album.ifBlank { secondary.album },
            albumId = primary.albumId.ifBlank { secondary.albumId },
            artistId = primary.artistId.ifBlank { secondary.artistId },
            durationSec = durSec,
            durationFormatted = durFmt,
            coverUrl = primary.coverUrl.ifBlank { secondary.coverUrl },
            releaseYear = primary.releaseYear.ifBlank { secondary.releaseYear },
            explicit = primary.explicit || secondary.explicit,
            isVideo = primary.isVideo || secondary.isVideo
        )
    }

    suspend fun suggestions(query: String): AvoRepository.MusicSearchSuggestions {
        if (query.length < 2) return AvoRepository.MusicSearchSuggestions()
        val root = request(SUGGEST_URL, context().put("input", query))
            ?: return AvoRepository.MusicSearchSuggestions()
        val sections = root.optJSONArray("contents") ?: JSONArray()
        val queries = LinkedHashSet<String>()
        val recommended = LinkedHashMap<String, MusicTrack>()

        val querySection = sections.optJSONObject(0)
            ?.optJSONObject("searchSuggestionsSectionRenderer")
            ?.optJSONArray("contents")
        if (querySection != null) {
            for (i in 0 until querySection.length()) {
                val renderer = querySection.optJSONObject(i)
                    ?.optJSONObject("searchSuggestionRenderer") ?: continue
                val suggestion = renderer.optJSONObject("suggestion")
                val value = text(suggestion).trim()
                if (value.isNotBlank()) queries.add(value)
            }
        }

        val itemSection = sections.optJSONObject(1)
            ?.optJSONObject("searchSuggestionsSectionRenderer")
            ?.optJSONArray("contents")
        if (itemSection != null) {
            for (i in 0 until itemSection.length()) {
                val renderer = itemSection.optJSONObject(i)
                    ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                val parsed = parseRenderer(renderer)
                if (parsed is ParsedMusic.Song) recommended.putIfAbsent(parsed.value.id, parsed.value)
            }
        }
        return AvoRepository.MusicSearchSuggestions(
            queries = queries.take(10),
            recommendedTracks = recommended.values.take(8)
        )
    }

    private sealed interface ParsedMusic {
        data class Song(val value: MusicTrack) : ParsedMusic
        data class Album(val value: MusicAlbum) : ParsedMusic
        data class Artist(val value: MusicArtist) : ParsedMusic
        data class Playlist(val value: MusicPlaylist) : ParsedMusic
    }

    private fun parseRenderer(
        renderer: JSONObject,
        forceVideoFlag: Boolean? = null,
    ): ParsedMusic? {
        val columns = renderer.optJSONArray("flexColumns")
        val title = columns?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::text).orEmpty().ifBlank { text(renderer.optJSONObject("title")) }
        val subtitleObject = columns?.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val subtitle = text(subtitleObject)
        val extraColumnText = columns?.optJSONObject(2)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::text).orEmpty()
        val combinedSubtitle = listOf(subtitle, extraColumnText).filter { it.isNotBlank() }.joinToString(" • ")

        val videoId = extractPrimaryVideoId(renderer)
        val browseId = extractPrimaryBrowseId(renderer)
        val image = thumbnail(renderer)
        val runs = subtitleObject?.optJSONArray("runs")
        val artistRun = findArtistRun(runs)
        val albumRun = findAlbumRun(runs)
        val artistName = artistRun?.first.orEmpty().ifBlank {
            extractArtistFromSubtitle(combinedSubtitle)
        }
        val artistId = artistRun?.second.orEmpty()
        val albumName = albumRun?.first.orEmpty()
        val duration = findDuration(renderer)
        val year = Regex("\\b(?:19|20)\\d{2}\\b").find(combinedSubtitle)?.value.orEmpty()
        val explicit = renderer.toString().contains("MUSIC_EXPLICIT_BADGE", ignoreCase = true)

        if (videoId.isNotBlank()) {
            val isVideo = forceVideoFlag ?: subtitle.split(Regex("\\s*[•·]\\s*"))
                .firstOrNull()?.trim().equals("Video", ignoreCase = true)
            return ParsedMusic.Song(
                MusicTrack(
                    id = videoId,
                    title = title.ifBlank { "Unknown Track" },
                    artist = artistName.ifBlank { "Unknown Artist" },
                    album = albumName,
                    durationSec = duration,
                    durationFormatted = formatDuration(duration),
                    coverUrl = image,
                    audioUrl = "",
                    releaseYear = year,
                    artistId = artistId,
                    albumId = albumRun?.second.orEmpty(),
                    explicit = explicit,
                    isVideo = isVideo,
                    subtitleMeta = combinedSubtitle
                )
            )
        }
        if (browseId.isBlank() || title.isBlank()) return null
        val type = combinedSubtitle.lowercase()
        return when {
            browseId.startsWith("UC") || type.contains("artist") || type.contains("profile") ->
                ParsedMusic.Artist(MusicArtist(browseId, title, image))
            browseId.startsWith("VL") || browseId.startsWith("PL") || type.contains("playlist") ->
                ParsedMusic.Playlist(
                    MusicPlaylist(
                        id = browseId,
                        title = title,
                        creator = artistName.ifBlank { "YouTube Music" },
                        coverUrl = image,
                        trackCount = Regex("\\d+").find(combinedSubtitle)?.value?.toIntOrNull() ?: 0
                    )
                )
            type.contains("album") || type.contains("single") || type.contains("ep") || browseId.startsWith("MPRE") || browseId.startsWith("OLAK") ->
                ParsedMusic.Album(MusicAlbum(browseId, title, artistName, image, year, artistId, albumType = "Album"))
            else -> null
        }
    }

    private fun parseTwoRow(renderer: JSONObject): ParsedMusic? {
        val title = text(renderer.optJSONObject("title"))
        val subtitle = text(renderer.optJSONObject("subtitle"))
        val videoId = extractPrimaryVideoId(renderer)
        val browseId = extractPrimaryBrowseId(renderer)
        if (title.isBlank()) return null
        val image = thumbnail(renderer)
        if (videoId.isNotBlank()) {
            val duration = findDuration(renderer)
            val isVideo = subtitle.contains("Video", ignoreCase = true) || subtitle.contains("views", ignoreCase = true)
            return ParsedMusic.Song(
                MusicTrack(
                    id = videoId,
                    title = title,
                    artist = extractArtistFromSubtitle(subtitle).ifBlank { "Unknown Artist" },
                    durationSec = duration,
                    durationFormatted = formatDuration(duration),
                    coverUrl = image,
                    isVideo = isVideo,
                    subtitleMeta = subtitle
                )
            )
        }
        if (browseId.isBlank()) return null
        return when {
            browseId.startsWith("UC") || subtitle.contains("Artist", true) ->
                ParsedMusic.Artist(MusicArtist(browseId, title, image))
            browseId.startsWith("VL") || browseId.startsWith("PL") || subtitle.contains("Playlist", true) ->
                ParsedMusic.Playlist(MusicPlaylist(browseId, title, extractArtistFromSubtitle(subtitle).ifBlank { subtitle }, image))
            else -> ParsedMusic.Album(MusicAlbum(browseId, title, extractArtistFromSubtitle(subtitle), image))
        }
    }

    private fun parseCard(card: JSONObject): ParsedMusic? {
        val title = text(card.optJSONObject("title"))
        val subtitleObj = card.optJSONObject("subtitle")
        val subtitle = text(subtitleObj)
        val browseId = extractPrimaryBrowseId(card)
        val videoId = extractPrimaryVideoId(card)
        val image = thumbnail(card)
        if (title.isBlank()) return null
        val runs = subtitleObj?.optJSONArray("runs")
        val artistRun = findArtistRun(runs)
        val albumRun = findAlbumRun(runs)
        val artistName = artistRun?.first.orEmpty().ifBlank { extractArtistFromSubtitle(subtitle) }
        if (videoId.isNotBlank()) {
            val duration = findDuration(card)
            val isVideo = subtitle.split(Regex("\\s*[•·]\\s*"))
                .firstOrNull()?.trim().equals("Video", ignoreCase = true)
            return ParsedMusic.Song(
                MusicTrack(
                    id = videoId,
                    title = title,
                    artist = artistName.ifBlank { "Unknown Artist" },
                    album = albumRun?.first.orEmpty(),
                    albumId = albumRun?.second.orEmpty(),
                    artistId = artistRun?.second.orEmpty(),
                    durationSec = duration,
                    durationFormatted = formatDuration(duration),
                    coverUrl = image,
                    isVideo = isVideo,
                    subtitleMeta = subtitle
                )
            )
        }
        if (browseId.isBlank()) return null
        return when {
            browseId.startsWith("UC") || subtitle.contains("Artist", true) ->
                ParsedMusic.Artist(MusicArtist(browseId, title, image))
            browseId.startsWith("VL") || browseId.startsWith("PL") || subtitle.contains("Playlist", true) ->
                ParsedMusic.Playlist(MusicPlaylist(browseId, title, artistName.ifBlank { subtitle }, image))
            else -> ParsedMusic.Album(MusicAlbum(browseId, title, artistName, image, artistId = artistRun?.second.orEmpty()))
        }
    }

    private fun extractArtistFromSubtitle(subtitle: String): String {
        val parts = subtitle.split(Regex("\\s*[•·]\\s*"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        for (part in parts) {
            val lower = part.lowercase()
            if (lower in NON_ARTIST_TOKENS) continue
            if (DURATION_TOKEN_REGEX.matches(part)) continue
            if (YEAR_ONLY_REGEX.matches(part)) continue
            if (PLAYS_OR_VIEWS_REGEX.containsMatchIn(part)) continue
            if (part.endsWith("tracks", ignoreCase = true) || part.endsWith("songs", ignoreCase = true)) continue
            return part
        }
        return ""
    }

    private fun findArtistRun(runs: JSONArray?): Pair<String, String>? {
        if (runs == null) return null
        val collectedNames = ArrayList<String>()
        var firstId = ""
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val id = run.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId").orEmpty()
            if (id.startsWith("UC")) {
                val name = run.optString("text").trim()
                if (name.isNotBlank()) {
                    collectedNames.add(name)
                    if (firstId.isBlank()) firstId = id
                }
            }
        }
        if (collectedNames.isNotEmpty()) {
            return collectedNames.joinToString(", ") to firstId
        }
        return null
    }

    private fun findAlbumRun(runs: JSONArray?): Pair<String, String>? {
        if (runs == null) return null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val id = run.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId").orEmpty()
            if (id.startsWith("MPRE") || id.startsWith("OLAK")) return run.optString("text").trim() to id
        }
        return null
    }

    private fun findDuration(root: JSONObject): Int {
        val candidates = ArrayList<String>()
        val numericDurations = ArrayList<Int>()
        val spokenCandidates = ArrayList<String>()

        fun collect(value: Any?, key: String = "") {
            when (value) {
                is JSONObject -> {
                    if (key == "lengthText" ||
                        key == "musicResponsiveListItemFixedColumnRenderer" ||
                        key == "musicResponsiveListItemFlexColumnRenderer" ||
                        key == "thumbnailOverlayTimeStatusRenderer" ||
                        key == "subtitle"
                    ) {
                        text(value.optJSONObject("text")).takeIf { it.isNotBlank() }?.let(candidates::add)
                        text(value).takeIf { it.isNotBlank() }?.let(candidates::add)
                    }
                    if (key == "accessibilityData") {
                        value.optString("label").takeIf { it.isNotBlank() }?.let(spokenCandidates::add)
                    }
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val childKey = keys.next()
                        collect(value.opt(childKey), childKey)
                    }
                }
                is JSONArray -> for (i in 0 until value.length()) collect(value.opt(i), key)
                is String -> when (key) {
                    "lengthText", "simpleText" -> candidates.add(value)
                    "text" -> if (DURATION_TOKEN_REGEX.containsMatchIn(value)) candidates.add(value)
                    "label" -> if (value.contains("minute", ignoreCase = true) || value.contains("second", ignoreCase = true)) {
                        spokenCandidates.add(value)
                    }
                }
                is Number -> if (key == "lengthSeconds" || key == "durationSeconds") {
                    val seconds = value.toInt()
                    if (seconds in 1..86_400) numericDurations.add(seconds)
                }
            }
        }

        collect(root)
        numericDurations.firstOrNull()?.let { return it }

        for (candidate in candidates) {
            val match = DURATION_TOKEN_REGEX.find(candidate) ?: continue
            val parts = match.groupValues[1].split(':').mapNotNull(String::toIntOrNull)
            val seconds = when (parts.size) {
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> 0
            }
            if (seconds in 1..86_400) return seconds
        }

        for (spoken in spokenCandidates) {
            SPOKEN_DURATION_MIN_SEC.find(spoken)?.let { m ->
                val mins = m.groupValues[1].toIntOrNull() ?: 0
                val secs = m.groupValues[2].toIntOrNull() ?: 0
                val total = mins * 60 + secs
                if (total in 1..86_400) return total
            }
            SPOKEN_DURATION_SEC_ONLY.find(spoken)?.let { m ->
                val total = m.groupValues[1].toIntOrNull() ?: 0
                if (total in 1..86_400) return total
            }
        }
        return 0
    }

    private fun formatDuration(seconds: Int): String =
        if (seconds > 0) "%d:%02d".format(seconds / 60, seconds % 60) else ""

    private fun text(obj: JSONObject?): String {
        if (obj == null) return ""
        obj.optString("simpleText").takeIf { it.isNotBlank() && it != "null" }?.let { return it }
        val runs = obj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
    }

    private fun thumbnail(root: JSONObject): String {
        val thumbnailObjects = collectObjects(root, "thumbnail")
        for (obj in thumbnailObjects) {
            val direct = obj.optJSONArray("thumbnails")
            if (direct != null && direct.length() > 0) {
                return bestThumbnailUrl(direct)
            }
            val nested = obj.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            if (nested != null && nested.length() > 0) {
                return bestThumbnailUrl(nested)
            }
            val standard = obj.optJSONObject("thumbnailRenderer")
                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            if (standard != null && standard.length() > 0) {
                return bestThumbnailUrl(standard)
            }
        }
        return ""
    }

    private fun bestThumbnailUrl(thumbnails: JSONArray): String {
        val raw = (0 until thumbnails.length())
            .mapNotNull { thumbnails.optJSONObject(it) }
            .maxByOrNull { it.optInt("width", 0) * it.optInt("height", 0) }
            ?.optString("url")
            .orEmpty()
        return ArtworkUrlUtils.upgradeYtmArtworkUrl(raw)
    }

    /**
     * Extracts ONLY the item's own playable videoId (never from nested menu/radio/share objects).
     * Fixes the bug where Artist/Album rows or songs picked up an unrelated nested videoId.
     */
    private fun extractPrimaryVideoId(renderer: JSONObject): String {
        fun cleanId(raw: String?): String =
            raw?.trim()?.takeIf { it.isNotBlank() && it != "null" && it.length == 11 }.orEmpty()

        // 1. Direct playlistItemData.videoId (most authoritative on YouTube Music song rows)
        cleanId(renderer.optJSONObject("playlistItemData")?.optString("videoId")).takeIf { it.isNotEmpty() }?.let { return it }

        // 2. Card / row tap endpoint (skip browseEndpoint so Artist/Album cards never become songs)
        cleanId(renderer.optJSONObject("onTap")?.optJSONObject("watchEndpoint")?.optString("videoId"))
            .takeIf { it.isNotEmpty() }?.let { return it }
        cleanId(renderer.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId"))
            .takeIf { it.isNotEmpty() }?.let { return it }
        cleanId(renderer.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId"))
            .takeIf { it.isNotEmpty() }?.let { return it }

        // 3. First flex column title link
        cleanId(renderer.optJSONArray("flexColumns")?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId"))
            .takeIf { it.isNotEmpty() }?.let { return it }

        // 4. Thumbnail play overlay button (only direct watchEndpoint, NOT watchPlaylistEndpoint)
        cleanId(renderer.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId"))
            .takeIf { it.isNotEmpty() }?.let { return it }
        cleanId(renderer.optJSONObject("thumbnailOverlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId"))
            .takeIf { it.isNotEmpty() }?.let { return it }

        return ""
    }

    /** Extracts ONLY the item's own browseId (never nested menu/artist chip browseIds). */
    private fun extractPrimaryBrowseId(renderer: JSONObject): String {
        fun clean(raw: String?): String = raw?.trim()?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        clean(renderer.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId"))
            .takeIf { it.isNotEmpty() }?.let { return it }
        clean(renderer.optJSONObject("onTap")?.optJSONObject("browseEndpoint")?.optString("browseId"))
            .takeIf { it.isNotEmpty() }?.let { return it }
        clean(renderer.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId"))
            .takeIf { it.isNotEmpty() }?.let { return it }
        clean(renderer.optJSONArray("flexColumns")?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId"))
            .takeIf { it.isNotEmpty() }?.let { return it }
        return ""
    }

    private fun findString(root: Any?, key: String): String {
        when (root) {
            is JSONObject -> {
                val own = root.optString(key).takeIf { it.isNotBlank() && it != "null" }
                if (own != null) return own
                val keys = root.keys()
                while (keys.hasNext()) {
                    val found = findString(root.opt(keys.next()), key)
                    if (found.isNotBlank()) return found
                }
            }
            is JSONArray -> for (i in 0 until root.length()) {
                val found = findString(root.opt(i), key)
                if (found.isNotBlank()) return found
            }
        }
        return ""
    }

    private fun collectObjects(root: Any?, key: String): List<JSONObject> {
        val result = ArrayList<JSONObject>()
        fun visit(value: Any?) {
            when (value) {
                is JSONObject -> {
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val childKey = keys.next()
                        val child = value.opt(childKey)
                        if (childKey == key && child is JSONObject) result.add(child)
                        visit(child)
                    }
                }
                is JSONArray -> for (i in 0 until value.length()) visit(value.opt(i))
            }
        }
        visit(root)
        return result
    }
}
