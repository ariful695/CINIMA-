package com.ariful.euthopiar.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
 * Uses the same public InnerTube search surfaces as modern YouTube Music clients:
 * structured search shelves for submitted queries and the dedicated suggestions
 * endpoint while the user is typing. Parsing is intentionally independent from
 * Metrolist's GPL-3.0 implementation.
 */
internal object YouTubeMusicSearchClient {
    private const val CLIENT_VERSION = "1.20250616.01.00"
    private const val SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val SUGGEST_URL = "https://music.youtube.com/youtubei/v1/music/get_search_suggestions?prettyPrint=false"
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
        val body = context().put("query", query)
        val root = request(SEARCH_URL, body) ?: return AvoRepository.MusicSearchPayload()
        val songs = LinkedHashMap<String, MusicTrack>()
        val albums = LinkedHashMap<String, MusicAlbum>()
        val artists = LinkedHashMap<String, MusicArtist>()
        val playlists = LinkedHashMap<String, MusicPlaylist>()

        // Music-card shelves are YouTube Music's explicit Top Result block.
        collectObjects(root, "musicCardShelfRenderer").forEach { card ->
            parseCard(card)?.let { item ->
                when (item) {
                    is ParsedMusic.Song -> songs.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Album -> albums.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Artist -> artists.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Playlist -> playlists.putIfAbsent(item.value.id, item.value)
                }
            }
        }

        // Preserve YouTube Music's returned order within each result category.
        collectObjects(root, "musicResponsiveListItemRenderer").forEach { renderer ->
            parseRenderer(renderer)?.let { item ->
                when (item) {
                    is ParsedMusic.Song -> songs.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Album -> albums.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Artist -> artists.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Playlist -> playlists.putIfAbsent(item.value.id, item.value)
                }
            }
        }
        collectObjects(root, "musicTwoRowItemRenderer").forEach { renderer ->
            parseTwoRow(renderer)?.let { item ->
                when (item) {
                    is ParsedMusic.Song -> songs.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Album -> albums.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Artist -> artists.putIfAbsent(item.value.id, item.value)
                    is ParsedMusic.Playlist -> playlists.putIfAbsent(item.value.id, item.value)
                }
            }
        }

        return AvoRepository.MusicSearchPayload(
            songs = songs.values.toList(),
            albums = albums.values.toList(),
            artists = artists.values.toList(),
            playlists = playlists.values.toList()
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

    private fun parseRenderer(renderer: JSONObject): ParsedMusic? {
        val columns = renderer.optJSONArray("flexColumns")
        val title = columns?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::text).orEmpty().ifBlank { text(renderer.optJSONObject("title")) }
        val subtitleObject = columns?.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val subtitle = text(subtitleObject)
        val videoId = findString(renderer, "videoId")
        val browseId = findString(renderer, "browseId")
        val image = thumbnail(renderer)
        val runs = subtitleObject?.optJSONArray("runs")
        val artistRun = findArtistRun(runs)
        val albumRun = findAlbumRun(runs)
        val artistName = artistRun?.first.orEmpty().ifBlank {
            subtitle.split(Regex("\\s*[•·]\\s*")).firstOrNull().orEmpty()
        }
        val artistId = artistRun?.second.orEmpty()
        val albumName = albumRun?.first.orEmpty()
        val duration = findDuration(renderer)
        val year = Regex("\\b(?:19|20)\\d{2}\\b").find(subtitle)?.value.orEmpty()

        if (videoId.isNotBlank()) {
            return ParsedMusic.Song(
                MusicTrack(
                    id = videoId,
                    title = title.ifBlank { "Unknown Track" },
                    artist = artistName.ifBlank { "Unknown Artist" },
                    album = albumName,
                    durationSec = duration,
                    durationFormatted = if (duration > 0) "%d:%02d".format(duration / 60, duration % 60) else "0:00",
                    coverUrl = image,
                    audioUrl = "",
                    releaseYear = year,
                    artistId = artistId,
                    albumId = findAlbumRun(runs)?.second.orEmpty()
                )
            )
        }
        if (browseId.isBlank() || title.isBlank()) return null
        val type = subtitle.lowercase()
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
                        trackCount = Regex("\\d+").find(subtitle)?.value?.toIntOrNull() ?: 0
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
        val browseId = findString(renderer, "browseId")
        if (title.isBlank() || browseId.isBlank()) return null
        val image = thumbnail(renderer)
        return when {
            browseId.startsWith("UC") || subtitle.contains("Artist", true) ->
                ParsedMusic.Artist(MusicArtist(browseId, title, image))
            browseId.startsWith("VL") || browseId.startsWith("PL") || subtitle.contains("Playlist", true) ->
                ParsedMusic.Playlist(MusicPlaylist(browseId, title, subtitle, image))
            else -> ParsedMusic.Album(MusicAlbum(browseId, title, subtitle.substringBefore(" • "), image))
        }
    }

    private fun parseCard(card: JSONObject): ParsedMusic? {
        val title = text(card.optJSONObject("title"))
        val subtitle = text(card.optJSONObject("subtitle"))
        val browseId = findString(card, "browseId")
        val videoId = findString(card, "videoId")
        val image = thumbnail(card)
        if (title.isBlank()) return null
        if (videoId.isNotBlank()) {
            val duration = findDuration(card)
            return ParsedMusic.Song(
                MusicTrack(
                    id = videoId,
                    title = title,
                    artist = subtitle.substringBefore(" • ").ifBlank { "Unknown Artist" },
                    durationSec = duration,
                    durationFormatted = if (duration > 0) "%d:%02d".format(duration / 60, duration % 60) else "0:00",
                    coverUrl = image
                )
            )
        }
        if (browseId.isBlank()) return null
        return when {
            browseId.startsWith("UC") || subtitle.contains("Artist", true) ->
                ParsedMusic.Artist(MusicArtist(browseId, title, image))
            browseId.startsWith("VL") || browseId.startsWith("PL") || subtitle.contains("Playlist", true) ->
                ParsedMusic.Playlist(MusicPlaylist(browseId, title, subtitle, image))
            else -> ParsedMusic.Album(MusicAlbum(browseId, title, subtitle.substringBefore(" • "), image))
        }
    }

    private fun findArtistRun(runs: JSONArray?): Pair<String, String>? {
        if (runs == null) return null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val id = run.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId").orEmpty()
            if (id.startsWith("UC")) return run.optString("text") to id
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
            if (id.startsWith("MPRE") || id.startsWith("OLAK")) return run.optString("text") to id
        }
        return null
    }

    private fun findDuration(root: JSONObject): Int {
        val candidates = ArrayList<String>()
        val numericDurations = ArrayList<Int>()

        fun collect(value: Any?, key: String = "") {
            when (value) {
                is JSONObject -> {
                    if (key == "lengthText" || key == "musicResponsiveListItemFixedColumnRenderer" ||
                        key == "thumbnailOverlayTimeStatusRenderer"
                    ) {
                        text(value.optJSONObject("text")).takeIf { it.isNotBlank() }?.let(candidates::add)
                        text(value).takeIf { it.isNotBlank() }?.let(candidates::add)
                    }
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val childKey = keys.next()
                        collect(value.opt(childKey), childKey)
                    }
                }
                is JSONArray -> for (i in 0 until value.length()) collect(value.opt(i), key)
                is String -> if (key == "lengthText" || key == "simpleText") candidates.add(value)
                is Number -> if (key == "lengthSeconds" || key == "durationSeconds") {
                    val seconds = value.toInt()
                    if (seconds in 1..86_400) numericDurations.add(seconds)
                }
            }
        }

        collect(root)
        numericDurations.firstOrNull()?.let { return it }
        for (candidate in candidates) {
            val match = Regex("(?<!\\d)(\\d{1,2}:\\d{2}(?::\\d{2})?)(?!\\d)").find(candidate)
                ?: continue
            val parts = match.groupValues[1].split(':').mapNotNull(String::toIntOrNull)
            val seconds = when (parts.size) {
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> 0
            }
            if (seconds in 1..86_400) return seconds
        }
        return 0
    }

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
                return direct.optJSONObject(direct.length() - 1)?.optString("url").orEmpty()
            }
            val nested = obj.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            if (nested != null && nested.length() > 0) {
                return nested.optJSONObject(nested.length() - 1)?.optString("url").orEmpty()
            }
            val standard = obj.optJSONObject("thumbnailRenderer")
                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            if (standard != null && standard.length() > 0) {
                return standard.optJSONObject(standard.length() - 1)?.optString("url").orEmpty()
            }
        }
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
