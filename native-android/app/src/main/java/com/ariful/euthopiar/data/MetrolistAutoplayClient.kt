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
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Metrolist-style YouTube Music InnerTube `/next` + `automixPreviewVideoRenderer` autoplay engine.
 *
 * Uses YouTube Music's `WEB_REMIX` `youtubei/v1/next` endpoint (`RDAMVM<videoId>` radio seed,
 * `playlistPanelVideoRenderer`, `automixPreviewVideoRenderer`, and `nextRadioContinuationData` tokens)
 * to generate seamless continuous autoplay & Song Radio queues matching Metrolist.
 */
internal object MetrolistAutoplayClient {

    private const val CLIENT_VERSION = "1.20250616.01.00"
    private const val NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false"
    private val DURATION_TOKEN_REGEX = Regex("(?<!\\d)(\\d{1,2}:\\d{2}(?::\\d{2})?)(?!\\d)")
    private val YEAR_ONLY_REGEX = Regex("^(?:19|20)\\d{2}$")

    data class NextMixPage(
        val tracks: List<MusicTrack> = emptyList(),
        val continuation: String? = null,
        val resolvedSeedVideoId: String? = null,
    )

    private data class AutomixEndpoint(
        val videoId: String?,
        val playlistId: String?,
        val params: String?,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .callTimeout(22, TimeUnit.SECONDS)
        .build()

    private fun webRemixContext(): JSONObject = JSONObject().put(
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

    private suspend fun postNext(payload: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(NEXT_URL)
                .post(body)
                .header("Accept", "application/json")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .header("X-Goog-Api-Format-Version", "2")
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", CLIENT_VERSION)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                res.body?.string()?.let(::JSONObject)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Fetches Metrolist-style autoplay / radio candidates via YouTube Music `/next` (`RDAMVM` + `automix`).
     * Supports both starting fresh from a seed track and paging with a [continuationToken].
     */
    suspend fun fetchAutoplayQueue(
        seedTrack: MusicTrack,
        excludeIds: Set<String> = emptySet(),
        continuationToken: String? = null,
    ): NextMixPage {
        if (!continuationToken.isNullOrBlank()) {
            val contRoot = postNext(
                webRemixContext().put("continuation", continuationToken.trim())
            ) ?: return NextMixPage()
            return parseNextRoot(
                root = contRoot,
                seedTrack = seedTrack,
                resolvedSeedVideoId = null,
                excludeIds = excludeIds,
            )
        }

        val seedVideoId = resolveSeedVideoId(seedTrack) ?: return NextMixPage()
        val initialPayload = webRemixContext()
            .put("videoId", seedVideoId)
            .put("playlistId", "RDAMVM$seedVideoId")
            .put("params", "wAEB")
            .put("enablePersistentPlaylistPanel", true)
            .put("isAudioOnly", true)

        val initialRoot = postNext(initialPayload) ?: return NextMixPage(resolvedSeedVideoId = seedVideoId)
        val firstPage = parseNextRoot(
            root = initialRoot,
            seedTrack = seedTrack,
            resolvedSeedVideoId = seedVideoId,
            excludeIds = excludeIds,
        )

        // Exact Metrolist behavior: if `/next` returned an `automixPreviewVideoRenderer` endpoint
        // and we have few/no follow-up tracks yet, load the Automix watchEndpoint automatically.
        if (firstPage.tracks.size < 4) {
            val automix = findAutomixEndpoint(initialRoot)
            if (automix != null && (!automix.playlistId.isNullOrBlank() || !automix.videoId.isNullOrBlank())) {
                val automixPayload = webRemixContext()
                    .put("videoId", automix.videoId?.takeIf { it.isNotBlank() } ?: seedVideoId)
                    .put("enablePersistentPlaylistPanel", true)
                    .put("isAudioOnly", true)
                automix.playlistId?.takeIf { it.isNotBlank() }?.let { automixPayload.put("playlistId", it) }
                automix.params?.takeIf { it.isNotBlank() }?.let { automixPayload.put("params", it) }

                val automixRoot = postNext(automixPayload)
                if (automixRoot != null) {
                    val automixPage = parseNextRoot(
                        root = automixRoot,
                        seedTrack = seedTrack,
                        resolvedSeedVideoId = seedVideoId,
                        excludeIds = excludeIds,
                    )
                    val combined = (firstPage.tracks + automixPage.tracks)
                        .distinctBy { it.id }
                        .distinctBy { normalizeSongKey(it.title, it.artist).ifBlank { it.id } }
                    return NextMixPage(
                        tracks = combined,
                        continuation = automixPage.continuation ?: firstPage.continuation,
                        resolvedSeedVideoId = seedVideoId,
                    )
                }
            }
        }

        return firstPage
    }

    /**
     * Builds a fresh Metrolist-style "Made For You" mix using the user's recent & liked seeds
     * via `/next` radio channels (`RDAMVM<videoId>`), falling back cleanly to local tracks.
     */
    suspend fun buildMadeForYouMix(
        recentTracks: List<MusicTrack>,
        likedTracks: List<MusicTrack>,
        excludedIds: Set<String>,
        fallbackCatalog: List<MusicTrack>,
    ): List<MusicTrack> {
        val seeds = (likedTracks.take(2) + recentTracks.take(3))
            .filterNot { it.id in excludedIds }
            .distinctBy { it.id }
            .take(3)

        if (seeds.isEmpty()) {
            return fallbackCatalog.filterNot { it.id in excludedIds }.take(16)
        }

        val fetchedLists = coroutineScope {
            seeds.map { seed ->
                async {
                    runCatching {
                        fetchAutoplayQueue(
                            seedTrack = seed,
                            excludeIds = excludedIds + seeds.map { it.id }.toSet()
                        ).tracks
                    }.getOrDefault(emptyList())
                }
            }.map { it.await() }
        }

        val out = LinkedHashMap<String, MusicTrack>()
        val artistCounts = HashMap<String, Int>()
        val maxLen = fetchedLists.maxOfOrNull { it.size } ?: 0
        for (idx in 0 until maxLen) {
            for (list in fetchedLists) {
                val track = list.getOrNull(idx) ?: continue
                if (track.id in excludedIds || out.containsKey(track.id)) continue
                val artistKey = track.artist.split(',', '&').firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val cnt = artistCounts[artistKey] ?: 0
                if (artistKey.isNotBlank() && cnt >= 2) continue
                out[track.id] = track
                if (artistKey.isNotBlank()) artistCounts[artistKey] = cnt + 1
                if (out.size >= 18) break
            }
            if (out.size >= 18) break
        }

        if (out.size < 8) {
            for (t in fallbackCatalog) {
                if (t.id in excludedIds || out.containsKey(t.id)) continue
                out[t.id] = t
                if (out.size >= 16) break
            }
        }
        return out.values.toList()
    }

    private suspend fun resolveSeedVideoId(track: MusicTrack): String? {
        YouTubePlayerExtractor.extractVideoId(track.id)?.let { return it }
        YouTubePlayerExtractor.extractVideoId(track.audioUrl)?.let { return it }

        val cleanTitle = track.title
            .replace(Regex("""\s*[\(\[]\s*(?:official|lyric|audio|video|hd|4k)[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .trim()
        val cleanArtist = track.artist.split(',', '&').firstOrNull().orEmpty().trim()
        val query = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null

        val search = runCatching { YouTubeMusicSearchClient.search(query) }.getOrNull() ?: return null
        val preferred = if (track.isVideo) search.videos + search.songs else search.songs + search.videos
        return preferred.firstNotNullOfOrNull { candidate ->
            YouTubePlayerExtractor.extractVideoId(candidate.id)
        }
    }

    private fun parseNextRoot(
        root: JSONObject,
        seedTrack: MusicTrack,
        resolvedSeedVideoId: String?,
        excludeIds: Set<String>,
    ): NextMixPage {
        val renderers = collectObjects(root, "playlistPanelVideoRenderer")
        val seedSongKey = normalizeSongKey(seedTrack.title, seedTrack.artist)
        val seenSongKeys = HashSet<String>().apply {
            if (seedSongKey.isNotBlank()) add(seedSongKey)
        }
        val parsed = LinkedHashMap<String, MusicTrack>()

        for (renderer in renderers) {
            val track = parsePanelVideoRenderer(renderer) ?: continue
            if (track.id == seedTrack.id || track.id == resolvedSeedVideoId || track.id in excludeIds) continue
            val sKey = normalizeSongKey(track.title, track.artist)
            if (sKey.isNotBlank() && !seenSongKeys.add(sKey)) continue
            parsed.putIfAbsent(track.id, track)
        }

        val continuation = findNextContinuation(root)
        return NextMixPage(
            tracks = parsed.values.toList(),
            continuation = continuation,
            resolvedSeedVideoId = resolvedSeedVideoId,
        )
    }

    private fun parsePanelVideoRenderer(renderer: JSONObject): MusicTrack? {
        val videoId = renderer.optString("videoId").trim()
        if (!YouTubePlayerExtractor.isValidVideoId(videoId)) return null

        val title = text(renderer.optJSONObject("title")).trim()
        if (title.isBlank()) return null

        val bylineObj = renderer.optJSONObject("longBylineText")
            ?: renderer.optJSONObject("shortBylineText")
        val runs = bylineObj?.optJSONArray("runs")

        val artists = ArrayList<String>()
        var artistId = ""
        var album = ""
        var albumId = ""
        var year = ""

        if (runs != null) {
            for (i in 0 until runs.length()) {
                val run = runs.optJSONObject(i) ?: continue
                val runText = run.optString("text").trim()
                if (runText.isBlank() || runText == "•" || runText == "·" || runText == "," || runText == "&") continue
                val browseEndpoint = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
                val browseId = browseEndpoint?.optString("browseId").orEmpty()
                val pageType = browseEndpoint
                    ?.optJSONObject("browseEndpointContextSupportedConfigs")
                    ?.optJSONObject("browseEndpointContextMusicConfig")
                    ?.optString("pageType").orEmpty()

                when {
                    browseId.startsWith("UC") || pageType.contains("ARTIST", ignoreCase = true) -> {
                        artists.add(runText)
                        if (artistId.isBlank() && browseId.isNotBlank()) artistId = browseId
                    }
                    browseId.startsWith("MPRE") || browseId.startsWith("OLAK") || pageType.contains("ALBUM", ignoreCase = true) -> {
                        if (album.isBlank()) {
                            album = runText
                            albumId = browseId
                        }
                    }
                    YEAR_ONLY_REGEX.matches(runText) -> {
                        year = runText
                    }
                }
            }
        }

        val bylinePlain = text(bylineObj)
        val artist = if (artists.isNotEmpty()) {
            artists.distinct().joinToString(", ")
        } else {
            bylinePlain.split(Regex("\\s*[•·]\\s*"))
                .firstOrNull { part ->
                    part.isNotBlank() &&
                        !DURATION_TOKEN_REGEX.matches(part.trim()) &&
                        !YEAR_ONLY_REGEX.matches(part.trim())
                }
                ?.trim()
                ?.ifBlank { "Artist" }
                ?: "Artist"
        }

        val lengthStr = text(renderer.optJSONObject("lengthText")).trim()
        val durationSec = parseDurationSeconds(lengthStr)
        val durationFormatted = if (durationSec > 0) "%d:%02d".format(durationSec / 60, durationSec % 60) else ""
        val coverUrl = bestThumbnailUrl(renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
        val explicit = renderer.toString().contains("MUSIC_EXPLICIT_BADGE", ignoreCase = true)

        return MusicTrack(
            id = videoId,
            title = title,
            artist = artist,
            album = album,
            durationSec = durationSec,
            durationFormatted = durationFormatted,
            coverUrl = coverUrl,
            audioUrl = "",
            releaseYear = year,
            albumId = albumId,
            artistId = artistId,
            explicit = explicit,
            isVideo = bylinePlain.contains("Video", ignoreCase = true),
            subtitleMeta = bylinePlain,
        )
    }

    private fun findAutomixEndpoint(root: JSONObject): AutomixEndpoint? {
        val automixRenderers = collectObjects(root, "automixPreviewVideoRenderer")
        for (item in automixRenderers) {
            val watch = item.optJSONObject("content")
                ?.optJSONObject("automixSliderVideoRenderer")
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?: continue
            val videoId = watch.optString("videoId").takeIf { it.isNotBlank() }
            val playlistId = watch.optString("playlistId").takeIf { it.isNotBlank() }
            val params = watch.optString("params").takeIf { it.isNotBlank() }
            if (videoId != null || playlistId != null) {
                return AutomixEndpoint(videoId, playlistId, params)
            }
        }
        return null
    }

    private fun findNextContinuation(root: JSONObject): String? {
        val radioData = collectObjects(root, "nextRadioContinuationData").firstOrNull()
        radioData?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }

        val nextCont = collectObjects(root, "nextContinuationData").firstOrNull()
        nextCont?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }

        val cmd = collectObjects(root, "continuationCommand").firstOrNull()
        cmd?.optString("token")?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    private fun parseDurationSeconds(raw: String): Int {
        val match = DURATION_TOKEN_REGEX.find(raw) ?: return 0
        val parts = match.groupValues[1].split(':').mapNotNull(String::toIntOrNull)
        val total = when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
        return if (total in 1..86_400) total else 0
    }

    private fun normalizeTitleKey(raw: String): String =
        raw.trim()
            .replace(
                Regex(
                    """\s*[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?|visualizer|mv)|lyric(?:s)?\s*(?:video)?|full\s*(?:song|video|audio)|hd|4k|8k|remaster(?:ed)?|feat\.?|ft\.?|with|from\s+["']?[^)\]]*)[^)\]]*[\)\]]""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(
                Regex(
                    """\s*[-–—|]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?)|lyric(?:s)?\s*video|full\s*(?:song|video|audio)|from\s+.+|remaster(?:ed)?|radio\s*edit|single\s*version|live\s*version|acoustic\s*version).*$""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(Regex("""\s+(?:feat\.?|ft\.?)\s+.+$""", RegexOption.IGNORE_CASE), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]"""), "")

    internal fun normalizeSongKey(title: String, artist: String): String {
        val cleanTitle = normalizeTitleKey(title)
        if (cleanTitle.isBlank()) return ""
        val primaryArtist = artist
            .split(Regex("""[,&|/]|feat\.?|ft\.?""", RegexOption.IGNORE_CASE))
            .firstOrNull()
            .orEmpty()
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]"""), "")
        return "$cleanTitle::$primaryArtist"
    }

    private fun text(obj: JSONObject?): String {
        if (obj == null) return ""
        obj.optString("simpleText").takeIf { it.isNotBlank() && it != "null" }?.let { return it }
        val runs = obj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
    }

    private fun bestThumbnailUrl(thumbnails: JSONArray?): String {
        if (thumbnails == null) return ""
        val raw = (0 until thumbnails.length())
            .mapNotNull { thumbnails.optJSONObject(it) }
            .maxByOrNull { it.optInt("width", 0) * it.optInt("height", 0) }
            ?.optString("url")
            .orEmpty()
        return ArtworkUrlUtils.upgradeYtmArtworkUrl(raw)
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
