package com.ariful.euthopiar.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * On-device Metrolist-style InnerTube audio extractor.
 *
 * Extracts direct pure audio streams from both YouTube Music tracks and standard
 * YouTube videos directly on the device (bypassing server IP bans and IP-bound CDN 403s)
 * using a multi-client InnerTube fallback chain, visitorData injection, original-track
 * selection, quality selection, and pre-playback byte-range verification.
 */
internal object YouTubePlayerExtractor {

    private data class ClientSpec(
        val id: String,
        val clientName: String,
        val clientVersion: String,
        val endpointHost: String,
        val userAgent: String,
        val osName: String,
        val osVersion: String,
        val deviceMake: String = "",
        val deviceModel: String = "",
        val androidSdkVersion: Int? = null,
        val platform: String? = null,
        val embedUrl: String? = null,
        val requiresVisitorData: Boolean = false,
        val usePlayerHeaders: Map<String, String> = emptyMap(),
        val streamHeaders: Map<String, String> = emptyMap(),
    )

    private data class CachedStreamEntry(
        val stream: ResolvedMusicStream,
        val clientId: String,
        val expiresAtMs: Long,
    )

    private data class AudioCandidate(
        val url: String,
        val mimeType: String,
        val bitrate: Int,
        val isHls: Boolean = false,
        val isMuxedFallback: Boolean = false,
    )

    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val WATCH_ID_REGEX = Regex("(?:v=|/shorts/|youtu\\.be/|/embed/)([A-Za-z0-9_-]{11})")
    private val VISITOR_DATA_REGEX = Regex("\"(Cg[a-zA-Z0-9_%-]{10,})\"")
    private val HTML_VIDEO_ID_REGEX = Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"")
    private val EXPIRE_PARAM_REGEX = Regex("[?&]expire=(\\d+)")

    data class YouTubeVideoHit(
        val videoId: String,
        val title: String,
        val durationSec: Int,
        val channel: String,
    )

    private val CLIP_TITLE_REGEX = Regex(
        "\\b(?:trailer|teaser|promo|preview|short|shorts|clip|clips|best\\s*scene|funny\\s*scene|comedy\\s*scene|highlight|highlights|recap|precap|reaction|review|explained|interview|behind\\s*the\\s*scenes|bts|making|whatsapp|status|reels?|jukebox|full\\s*song|audio\\s*song|lyrical|mashup)\\b",
        RegexOption.IGNORE_CASE
    )

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val visitorMutex = Mutex()
    @Volatile
    private var cachedVisitorData: String? = null
    @Volatile
    private var visitorFetchedAtMs: Long = 0L

    private val streamCache = ConcurrentHashMap<String, CachedStreamEntry>()
    private val failedClientIdsByVideo = ConcurrentHashMap<String, MutableSet<String>>()

    private val CLIENTS = listOf(
        // 1. VISIONOS 0.1 — fast tokenless direct audio on music.youtube.com (requires visitorData)
        ClientSpec(
            id = "VISIONOS_0_1",
            clientName = "VISIONOS",
            clientVersion = "0.1",
            endpointHost = "https://music.youtube.com",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15",
            osName = "VISION_OS",
            osVersion = "1.3",
            deviceMake = "Apple",
            deviceModel = "RealityDevice14,1",
            platform = "MOBILE",
            requiresVisitorData = true,
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "101",
                "X-YouTube-Client-Version" to "0.1",
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_6) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15"
            )
        ),
        // 2. ANDROID_VR 1.61.48 — Oculus Quest 3 tokenless direct adaptive streams
        ClientSpec(
            id = "ANDROID_VR_1_61",
            clientName = "ANDROID_VR",
            clientVersion = "1.61.48",
            endpointHost = "https://music.youtube.com",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)",
            osName = "Android",
            osVersion = "12",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = 32,
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "28",
                "X-YouTube-Client-Version" to "1.61.48",
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)"
            )
        ),
        // 3. ANDROID_VR 1.43.32 — older Quest Cronet profile fallback
        ClientSpec(
            id = "ANDROID_VR_1_43",
            clientName = "ANDROID_VR",
            clientVersion = "1.43.32",
            endpointHost = "https://music.youtube.com",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.43.32 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)",
            osName = "Android",
            osVersion = "12",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = 32,
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "28",
                "X-YouTube-Client-Version" to "1.43.32",
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "com.google.android.apps.youtube.vr.oculus/1.43.32 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)"
            )
        ),
        // 4. ANDROID_VR 1.65.10 — Quest 12L profile
        ClientSpec(
            id = "ANDROID_VR_1_65",
            clientName = "ANDROID_VR",
            clientVersion = "1.65.10",
            endpointHost = "https://music.youtube.com",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            osName = "Android",
            osVersion = "12L",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = 32,
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "28",
                "X-YouTube-Client-Version" to "1.65.10",
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            )
        ),
        // 5. IOS 21.26.4 — Adaptive audio + HLS manifest fallback for standard videos & music
        ClientSpec(
            id = "IOS_21_26",
            clientName = "IOS",
            clientVersion = "21.26.4",
            endpointHost = "https://www.youtube.com",
            userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            osName = "iPhone",
            osVersion = "18.3.2.22D82",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "5",
                "X-YouTube-Client-Version" to "21.26.4",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            )
        ),
        // 6. ANDROID 20.10.38 — Standard YouTube video & music client
        ClientSpec(
            id = "ANDROID_20_10",
            clientName = "ANDROID",
            clientVersion = "20.10.38",
            endpointHost = "https://www.youtube.com",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip",
            osName = "Android",
            osVersion = "15",
            androidSdkVersion = 35,
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "3",
                "X-YouTube-Client-Version" to "20.10.38",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip"
            )
        ),
        // 7. ANDROID_MUSIC 5.34.51
        ClientSpec(
            id = "ANDROID_MUSIC_5_34",
            clientName = "ANDROID_MUSIC",
            clientVersion = "5.34.51",
            endpointHost = "https://music.youtube.com",
            userAgent = "com.google.android.apps.youtube.music/5.34.51 (Linux; U; Android 11) gzip",
            osName = "Android",
            osVersion = "11",
            androidSdkVersion = 30,
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "21",
                "X-YouTube-Client-Version" to "5.34.51",
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "com.google.android.apps.youtube.music/5.34.51 (Linux; U; Android 11) gzip"
            )
        ),
        // 8. WEB_EMBEDDED_PLAYER — handles restricted embeds where regular mobile clients fail
        ClientSpec(
            id = "WEB_EMBEDDED_PLAYER",
            clientName = "WEB_EMBEDDED_PLAYER",
            clientVersion = "2.20260708.00.00",
            endpointHost = "https://www.youtube.com",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            osName = "Windows",
            osVersion = "10.0",
            embedUrl = "https://www.youtube.com/",
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "56",
                "X-YouTube-Client-Version" to "2.20260708.00.00",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )
        ),
        // 9. IOS_PRODUCER 0.10 — Metrolist last-resort tokenless stream client (progressive itag 18, audio extracted cleanly by ExoPlayer)
        ClientSpec(
            id = "IOS_PRODUCER_0_10",
            clientName = "IOS_PRODUCER",
            clientVersion = "0.10",
            endpointHost = "https://www.youtube.com",
            userAgent = "com.google.ios.youtubeproducer/0.10 (iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X;)",
            osName = "iPhone",
            osVersion = "18.6.2.22G100",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            usePlayerHeaders = mapOf(
                "X-YouTube-Client-Name" to "92",
                "X-YouTube-Client-Version" to "0.10",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            ),
            streamHeaders = mapOf(
                "User-Agent" to "com.google.ios.youtubeproducer/0.10 (iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X;)"
            )
        )
    )

    fun isValidVideoId(id: String?): Boolean =
        !id.isNullOrBlank() && VIDEO_ID_REGEX.matches(id.trim())

    fun extractVideoId(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return null
        if (VIDEO_ID_REGEX.matches(clean)) return clean
        return WATCH_ID_REGEX.find(clean)?.groupValues?.getOrNull(1)
    }

    suspend fun resolveDirectAudio(
        videoId: String,
        audioQuality: String = "MAX",
        preferVideoClients: Boolean = false,
        forceRefresh: Boolean = false,
    ): ResolvedMusicStream? = withContext(Dispatchers.IO) {
        val cleanId = extractVideoId(videoId) ?: return@withContext null
        val quality = audioQuality.uppercase(Locale.ROOT)
        val cacheKey = "$cleanId|$quality"

        val now = System.currentTimeMillis()
        if (forceRefresh) {
            streamCache.remove(cacheKey)?.let { evicted ->
                failedClientIdsByVideo.getOrPut(cleanId) { ConcurrentHashMap.newKeySet() }.add(evicted.clientId)
            }
        } else {
            streamCache[cacheKey]?.let { cached ->
                if (now < cached.expiresAtMs) {
                    return@withContext cached.stream
                }
                streamCache.remove(cacheKey)
            }
        }

        val failedClients = failedClientIdsByVideo[cleanId].orEmpty()
        val orderedClients = buildList<ClientSpec> {
            val base = if (preferVideoClients) {
                val vrFirst = CLIENTS.filter { it.id.startsWith("ANDROID_VR") || it.id == "VISIONOS_0_1" || it.id == "IOS_21_26" }
                val rest = CLIENTS.filterNot { it in vrFirst }
                vrFirst + rest
            } else {
                CLIENTS
            }
            addAll(base.filterNot { it.id in failedClients })
            // If all clients have failed previously on this videoId, reset and try all again.
            if (isEmpty()) {
                failedClientIdsByVideo.remove(cleanId)
                addAll(base)
            }
        }

        val tokenlessFast = orderedClients.filterNot { it.requiresVisitorData }.take(3)
        val winnerFast = raceAudioClients(tokenlessFast, cleanId, quality, cachedVisitorData)
        if (winnerFast != null) {
            val expiresAt = computeExpiryMs(winnerFast.first.url, now)
            streamCache[cacheKey] = CachedStreamEntry(winnerFast.first, winnerFast.second, expiresAt)
            return@withContext winnerFast.first
        }

        val visitorData = getVisitorData()
        val remaining = orderedClients.filterNot { it in tokenlessFast }
        val winnerRem = raceAudioClients(remaining.take(3), cleanId, quality, visitorData)
        if (winnerRem != null) {
            val expiresAt = computeExpiryMs(winnerRem.first.url, now)
            streamCache[cacheKey] = CachedStreamEntry(winnerRem.first, winnerRem.second, expiresAt)
            return@withContext winnerRem.first
        }

        for (spec in remaining.drop(3)) {
            if (spec.requiresVisitorData && visitorData.isNullOrBlank()) continue
            val resolved = tryClient(spec, cleanId, quality, visitorData) ?: continue
            val expiresAt = computeExpiryMs(resolved.url, now)
            streamCache[cacheKey] = CachedStreamEntry(resolved, spec.id, expiresAt)
            return@withContext resolved
        }

        // Reset failed client history after full sweep fails so a later retry starts clean.
        failedClientIdsByVideo.remove(cleanId)
        null
    }

    private suspend fun raceAudioClients(
        specs: List<ClientSpec>,
        videoId: String,
        quality: String,
        visitorData: String?,
    ): Pair<ResolvedMusicStream, String>? {
        val runnable = specs.filter { !it.requiresVisitorData || !visitorData.isNullOrBlank() }
        if (runnable.isEmpty()) return null
        if (runnable.size == 1) {
            val s = runnable.first()
            return tryClient(s, videoId, quality, visitorData)?.let { it to s.id }
        }
        return coroutineScope {
            val winner = CompletableDeferred<Pair<ResolvedMusicStream, String>?>()
            val remaining = java.util.concurrent.atomic.AtomicInteger(runnable.size)
            val jobs = runnable.map { spec ->
                launch(Dispatchers.IO) {
                    val res = tryClient(spec, videoId, quality, visitorData)
                    if (res != null) {
                        winner.complete(res to spec.id)
                    } else if (remaining.decrementAndGet() == 0) {
                        winner.complete(null)
                    }
                }
            }
            val result = winner.await()
            jobs.forEach { it.cancel() }
            result
        }
    }

    private suspend fun raceVideoClients(
        specs: List<ClientSpec>,
        videoId: String,
        quality: String,
        visitorData: String?,
    ): Pair<ResolvedMusicStream, String>? {
        val runnable = specs.filter { !it.requiresVisitorData || !visitorData.isNullOrBlank() }
        if (runnable.isEmpty()) return null
        if (runnable.size == 1) {
            val s = runnable.first()
            return tryVideoClient(s, videoId, quality, visitorData)?.let { it to s.id }
        }
        return coroutineScope {
            val winner = CompletableDeferred<Pair<ResolvedMusicStream, String>?>()
            val remaining = java.util.concurrent.atomic.AtomicInteger(runnable.size)
            val jobs = runnable.map { spec ->
                launch(Dispatchers.IO) {
                    val res = tryVideoClient(spec, videoId, quality, visitorData)
                    if (res != null) {
                        winner.complete(res to spec.id)
                    } else if (remaining.decrementAndGet() == 0) {
                        winner.complete(null)
                    }
                }
            }
            val result = winner.await()
            jobs.forEach { it.cancel() }
            result
        }
    }

    suspend fun searchFullVideos(
        query: String,
        minDurationSec: Int,
        maxResults: Int = 5,
    ): List<YouTubeVideoHit> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()
        try {
            val clientObj = JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", "2.20250219.01.00")
                .put("hl", "en")
                .put("gl", "IN")
            val body = JSONObject()
                .put("context", JSONObject().put("client", clientObj))
                .put("query", cleanQuery)
                .put("params", "EgIYAg==") // YouTube filter: Videos > 20 minutes
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .build()
            val root = httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                res.body?.string()?.let(::JSONObject)
            } ?: return@withContext emptyList()

            val hits = ArrayList<YouTubeVideoHit>()
            val seen = HashSet<String>()
            fun parseDurationText(raw: String): Int {
                val parts = raw.trim().split(':').mapNotNull { it.trim().toIntOrNull() }
                return when (parts.size) {
                    3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                    2 -> parts[0] * 60 + parts[1]
                    else -> 0
                }
            }
            fun walk(node: Any?) {
                if (hits.size >= maxResults || node == null) return
                when (node) {
                    is JSONObject -> {
                        val vr = node.optJSONObject("videoRenderer")
                        if (vr != null) {
                            val vid = vr.optString("videoId").trim()
                            val title = vr.optJSONObject("title")?.optJSONArray("runs")
                                ?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                            val lengthRaw = vr.optJSONObject("lengthText")?.optString("simpleText")?.trim().orEmpty()
                            val durationSec = parseDurationText(lengthRaw)
                            val channel = vr.optJSONObject("ownerText")?.optJSONArray("runs")
                                ?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
                            if (vid.length == 11 && title.isNotBlank() && durationSec >= minDurationSec &&
                                !CLIP_TITLE_REGEX.containsMatchIn(title) && seen.add(vid)
                            ) {
                                hits.add(YouTubeVideoHit(vid, title, durationSec, channel))
                            }
                            return
                        }
                        val keys = node.keys()
                        while (keys.hasNext() && hits.size < maxResults) {
                            walk(node.opt(keys.next()))
                        }
                    }
                    is JSONArray -> {
                        for (i in 0 until node.length()) {
                            if (hits.size >= maxResults) break
                            walk(node.opt(i))
                        }
                    }
                }
            }
            walk(root.optJSONObject("contents"))
            hits
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun resolveDirectVideo(
        videoId: String,
        preferredQuality: String = "1080p",
        forceRefresh: Boolean = false,
    ): ResolvedMusicStream? = withContext(Dispatchers.IO) {
        val cleanId = extractVideoId(videoId) ?: return@withContext null
        val quality = preferredQuality.uppercase(Locale.ROOT).ifBlank { "1080P" }
        val cacheKey = "vid|$cleanId|$quality"

        val now = System.currentTimeMillis()
        if (forceRefresh) {
            streamCache.remove(cacheKey)?.let { evicted ->
                failedClientIdsByVideo.getOrPut(cleanId) { ConcurrentHashMap.newKeySet() }.add(evicted.clientId)
            }
        } else {
            streamCache[cacheKey]?.let { cached ->
                if (now < cached.expiresAtMs) {
                    return@withContext cached.stream
                }
                streamCache.remove(cacheKey)
            }
        }

        val videoClients = buildList {
            val priorityIds = listOf("IOS_21_26", "ANDROID_20_10", "ANDROID_VR_1_61", "ANDROID_VR_1_65", "IOS_PRODUCER_0_10")
            priorityIds.forEach { pid -> CLIENTS.firstOrNull { it.id == pid }?.let(::add) }
        }

        // Race top 3 tokenless clients immediately without waiting on visitorData
        val winnerFast = raceVideoClients(videoClients.take(3), cleanId, quality, cachedVisitorData)
        if (winnerFast != null) {
            val expiresAt = computeExpiryMs(winnerFast.first.url, now)
            streamCache[cacheKey] = CachedStreamEntry(winnerFast.first, winnerFast.second, expiresAt)
            return@withContext winnerFast.first
        }

        val visitorData = getVisitorData()
        val winnerRest = raceVideoClients(videoClients.drop(3), cleanId, quality, visitorData)
        if (winnerRest != null) {
            val expiresAt = computeExpiryMs(winnerRest.first.url, now)
            streamCache[cacheKey] = CachedStreamEntry(winnerRest.first, winnerRest.second, expiresAt)
            return@withContext winnerRest.first
        }
        null
    }

    suspend fun resolveByMetadata(
        track: MusicTrack,
        audioQuality: String = "MAX",
        forceRefresh: Boolean = false,
    ): ResolvedMusicStream? {
        extractVideoId(track.id)?.let { id ->
            resolveDirectAudio(id, audioQuality, track.isVideo, forceRefresh)?.let { return it }
        }
        extractVideoId(track.audioUrl)?.let { id ->
            resolveDirectAudio(id, audioQuality, track.isVideo, forceRefresh)?.let { return it }
        }

        val cleanTitle = track.title
            .replace(Regex("""\s*[\(\[]\s*(?:official\s*(?:music\s*)?video|lyric\s*video|audio|hd|4k)[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .trim()
        val cleanArtist = track.artist.split(Regex("""\s*(?:,|&)\s*""")).firstOrNull().orEmpty().trim()
        val query = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null

        val normTargetTitle = cleanTitle.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        val normTargetArtist = cleanArtist.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        val wantFull = "${track.title} ${track.artist}".lowercase()
        val badTerms = listOf(
            "karaoke", "instrumental", "cover", "nightcore", "slowed", "reverb",
            "8d audio", "sped up", "ringtone", "tribute", "chipmunk", "bass boosted", "reaction"
        )
        val titleTokens = normTargetTitle.split(' ').filter { it.length > 1 }

        fun scoreCandidate(c: MusicTrack): Int {
            val ct = c.title.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
            val ca = c.artist.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
            val full = "$ct $ca"
            var score = 0
            if (normTargetTitle.isNotBlank() && ct == normTargetTitle) score += 100
            else if (normTargetTitle.isNotBlank() && ct.contains(normTargetTitle)) score += 70
            else if (titleTokens.isNotEmpty()) {
                val matched = titleTokens.count { full.contains(it) }
                score += (matched * 60) / titleTokens.size
            }
            if (normTargetArtist.isNotBlank() && (ca.contains(normTargetArtist) || ct.contains(normTargetArtist))) {
                score += 45
            }
            if (track.durationSec > 30 && c.durationSec > 30) {
                val diff = kotlin.math.abs(track.durationSec - c.durationSec)
                score += when {
                    diff <= 4 -> 35
                    diff <= 12 -> 20
                    diff <= 25 -> 5
                    diff > 60 -> -55
                    else -> -20
                }
            }
            if (!c.isVideo) score += 12
            for (bad in badTerms) {
                if (full.contains(bad) && !wantFull.contains(bad)) score -= 90
            }
            return score
        }

        val candidateIds = LinkedHashSet<String>()
        runCatching { YouTubeMusicSearchClient.search(query) }.getOrNull()?.let { payload ->
            val pool = (if (track.isVideo) payload.videos + payload.songs else payload.songs + payload.videos)
                .distinctBy { it.id }
            val ranked = pool.map { it to scoreCandidate(it) }
                .filter { it.second >= 25 }
                .sortedByDescending { it.second }
            ranked.forEach { (candidate, _) ->
                extractVideoId(candidate.id)?.let(candidateIds::add)
            }
        }
        if (candidateIds.isEmpty()) {
            searchYouTubeHtmlVideoIds(query).forEach(candidateIds::add)
        }

        for (candidateId in candidateIds.take(4)) {
            val stream = resolveDirectAudio(candidateId, audioQuality, track.isVideo, forceRefresh)
            if (stream != null) return stream
        }
        return null
    }

    private suspend fun searchYouTubeHtmlVideoIds(query: String): List<String> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val req = Request.Builder()
                .url("https://www.youtube.com/results?search_query=$encoded")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext emptyList()
                val html = res.body?.string().orEmpty()
                HTML_VIDEO_ID_REGEX.findAll(html)
                    .map { it.groupValues[1] }
                    .distinct()
                    .take(5)
                    .toList()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun getVisitorData(): String? {
        val now = System.currentTimeMillis()
        cachedVisitorData?.takeIf { now - visitorFetchedAtMs < 25 * 60_000L }?.let { return it }
        return visitorMutex.withLock {
            val freshNow = System.currentTimeMillis()
            cachedVisitorData?.takeIf { freshNow - visitorFetchedAtMs < 25 * 60_000L }?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                try {
                    val req = Request.Builder()
                        .url("https://www.youtube.com/sw.js_data")
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                        .header("Accept", "*/*")
                        .build()
                    httpClient.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@withContext cachedVisitorData
                        val body = res.body?.string().orEmpty()
                        val match = VISITOR_DATA_REGEX.find(body)?.groupValues?.getOrNull(1)
                        if (!match.isNullOrBlank()) {
                            cachedVisitorData = match
                            visitorFetchedAtMs = System.currentTimeMillis()
                        }
                        cachedVisitorData
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    cachedVisitorData
                }
            }
        }
    }

    private fun tryClient(
        spec: ClientSpec,
        videoId: String,
        quality: String,
        visitorData: String?,
    ): ResolvedMusicStream? {
        try {
            val clientObj = JSONObject()
                .put("clientName", spec.clientName)
                .put("clientVersion", spec.clientVersion)
                .put("osName", spec.osName)
                .put("osVersion", spec.osVersion)
                .put("hl", "en")
                .put("gl", "US")
            if (spec.deviceMake.isNotBlank()) clientObj.put("deviceMake", spec.deviceMake)
            if (spec.deviceModel.isNotBlank()) clientObj.put("deviceModel", spec.deviceModel)
            if (spec.androidSdkVersion != null) clientObj.put("androidSdkVersion", spec.androidSdkVersion)
            if (!spec.platform.isNullOrBlank()) clientObj.put("platform", spec.platform)
            if (!visitorData.isNullOrBlank()) clientObj.put("visitorData", visitorData)

            val contextObj = JSONObject().put("client", clientObj)
            if (!spec.embedUrl.isNullOrBlank()) {
                contextObj.put(
                    "thirdParty",
                    JSONObject().put("embedUrl", spec.embedUrl)
                )
            }

            val body = JSONObject()
                .put("context", contextObj)
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
            if (spec.endpointHost.contains("www.youtube.com")) {
                body.put("videoCheckOk", true)
            }

            val reqBuilder = Request.Builder()
                .url("${spec.endpointHost}/youtubei/v1/player?prettyPrint=false")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("X-Goog-Api-Format-Version", "2")
                .header("User-Agent", spec.userAgent)

            spec.usePlayerHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
            if (!visitorData.isNullOrBlank()) {
                reqBuilder.header("X-Goog-Visitor-Id", visitorData)
            }

            val root = httpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) return null
                res.body?.string()?.let(::JSONObject)
            } ?: return null

            val playability = root.optJSONObject("playabilityStatus")
            val status = playability?.optString("status").orEmpty()
            if (!status.equals("OK", ignoreCase = true)) {
                return null
            }

            val durationSec = root.optJSONObject("videoDetails")
                ?.optString("lengthSeconds")
                ?.toIntOrNull()
                ?.coerceAtLeast(0)
                ?: 0

            val streamingData = root.optJSONObject("streamingData") ?: return null
            val candidates = selectAudioCandidates(streamingData, quality)

            for (candidate in candidates) {
                if (verifyCandidatePlayable(candidate, spec.streamHeaders)) {
                    val cleanMime = candidate.mimeType.substringBefore(';').trim()
                        .ifBlank { if (candidate.isHls) "application/x-mpegURL" else "audio/mp4" }
                    return ResolvedMusicStream(
                        url = candidate.url,
                        mimeType = cleanMime,
                        durationSec = durationSec,
                        sourceType = "youtube-${spec.id.lowercase(Locale.ROOT)}",
                        headers = spec.streamHeaders,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        return null
    }

    private fun selectAudioCandidates(
        streamingData: JSONObject,
        quality: String,
    ): List<AudioCandidate> {
        val adaptive = parseAudioAdaptiveFormats(streamingData.optJSONArray("adaptiveFormats"))
        val orderedAdaptive = orderByQuality(adaptive, quality)

        val extras = ArrayList<AudioCandidate>(4)
        streamingData.optString("hlsManifestUrl")
            .takeIf { it.startsWith("https://", ignoreCase = true) }
            ?.let { hlsUrl ->
                extras.add(
                    AudioCandidate(
                        url = hlsUrl,
                        mimeType = "application/x-mpegURL",
                        bitrate = 128_000,
                        isHls = true
                    )
                )
            }

        // Progressive fallback (e.g. itag 18 from IOS_PRODUCER) — ExoPlayer disables video track so only audio plays
        val muxed = streamingData.optJSONArray("formats")
        if (muxed != null) {
            val muxedCandidates = ArrayList<AudioCandidate>()
            for (i in 0 until muxed.length()) {
                val f = muxed.optJSONObject(i) ?: continue
                if (f.has("signatureCipher") || f.has("cipher")) continue
                val url = f.optString("url").trim()
                if (!url.startsWith("https://", ignoreCase = true)) continue
                val mime = f.optString("mimeType").substringBefore(';').trim()
                    .ifBlank { "video/mp4" }
                muxedCandidates.add(
                    AudioCandidate(
                        url = url,
                        mimeType = mime,
                        bitrate = f.optInt("bitrate", f.optInt("averageBitrate", 96_000)),
                        isMuxedFallback = true
                    )
                )
            }
            muxedCandidates
                .sortedBy { if (it.url.contains("itag=18")) 0 else 1 }
                .forEach(extras::add)
        }

        return orderedAdaptive + extras
    }

    private fun tryVideoClient(
        spec: ClientSpec,
        videoId: String,
        quality: String,
        visitorData: String?,
    ): ResolvedMusicStream? {
        try {
            val clientObj = JSONObject()
                .put("clientName", spec.clientName)
                .put("clientVersion", spec.clientVersion)
                .put("osName", spec.osName)
                .put("osVersion", spec.osVersion)
                .put("hl", "en")
                .put("gl", "US")
            if (spec.deviceMake.isNotBlank()) clientObj.put("deviceMake", spec.deviceMake)
            if (spec.deviceModel.isNotBlank()) clientObj.put("deviceModel", spec.deviceModel)
            if (spec.androidSdkVersion != null) clientObj.put("androidSdkVersion", spec.androidSdkVersion)
            if (!spec.platform.isNullOrBlank()) clientObj.put("platform", spec.platform)
            if (!visitorData.isNullOrBlank()) clientObj.put("visitorData", visitorData)

            val body = JSONObject()
                .put("context", JSONObject().put("client", clientObj))
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put("videoCheckOk", true)

            val reqBuilder = Request.Builder()
                .url("${spec.endpointHost}/youtubei/v1/player?prettyPrint=false")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("X-Goog-Api-Format-Version", "2")
                .header("User-Agent", spec.userAgent)

            spec.usePlayerHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
            if (!visitorData.isNullOrBlank()) {
                reqBuilder.header("X-Goog-Visitor-Id", visitorData)
            }

            val root = httpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) return null
                res.body?.string()?.let(::JSONObject)
            } ?: return null

            val playability = root.optJSONObject("playabilityStatus")
            val status = playability?.optString("status").orEmpty()
            if (!status.equals("OK", ignoreCase = true)) return null

            val durationSec = root.optJSONObject("videoDetails")
                ?.optString("lengthSeconds")
                ?.toIntOrNull()
                ?.coerceAtLeast(0)
                ?: 0

            val streamingData = root.optJSONObject("streamingData") ?: return null
            val candidates = selectVideoCandidates(streamingData, quality)
            for (candidate in candidates) {
                if (verifyCandidatePlayable(candidate, spec.streamHeaders)) {
                    val cleanMime = candidate.mimeType.substringBefore(';').trim()
                        .ifBlank { if (candidate.isHls) "application/x-mpegURL" else "video/mp4" }
                    return ResolvedMusicStream(
                        url = candidate.url,
                        mimeType = cleanMime,
                        durationSec = durationSec,
                        sourceType = "youtube-${spec.id.lowercase(Locale.ROOT)}",
                        headers = spec.streamHeaders,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        return null
    }

    private fun selectVideoCandidates(
        streamingData: JSONObject,
        quality: String,
    ): List<AudioCandidate> {
        val out = ArrayList<AudioCandidate>(6)
        val hlsUrl = streamingData.optString("hlsManifestUrl").trim()
        val muxedList = ArrayList<Pair<Int, AudioCandidate>>()

        val muxed = streamingData.optJSONArray("formats")
        if (muxed != null) {
            for (i in 0 until muxed.length()) {
                val f = muxed.optJSONObject(i) ?: continue
                if (f.has("signatureCipher") || f.has("cipher")) continue
                val url = f.optString("url").trim()
                if (!url.startsWith("https://", ignoreCase = true)) continue
                val mime = f.optString("mimeType").substringBefore(';').trim().ifBlank { "video/mp4" }
                val height = f.optInt("height", if (url.contains("itag=22")) 720 else 360)
                val bitrate = f.optInt("bitrate", height * 1500)
                muxedList.add(
                    height to AudioCandidate(
                        url = url,
                        mimeType = mime,
                        bitrate = bitrate,
                        isHls = false,
                        isMuxedFallback = true
                    )
                )
            }
        }

        val sortedMuxed = muxedList.sortedByDescending { it.first }.map { it.second }
        val preferLowMp4 = quality.contains("360") || quality.contains("480")

        if (preferLowMp4 && sortedMuxed.isNotEmpty()) {
            out.addAll(sortedMuxed)
            if (hlsUrl.startsWith("https://", ignoreCase = true)) {
                out.add(AudioCandidate(hlsUrl, "application/x-mpegURL", 1_500_000, isHls = true))
            }
        } else {
            // Prefer HLS manifest first (carries adaptive 1080p/720p/480p/360p video+audio), then progressive MP4 fallback
            if (hlsUrl.startsWith("https://", ignoreCase = true)) {
                out.add(AudioCandidate(hlsUrl, "application/x-mpegURL", 2_500_000, isHls = true))
            }
            out.addAll(sortedMuxed)
        }
        return out
    }

    private fun parseAudioAdaptiveFormats(arr: JSONArray?): List<JSONObject> {
        if (arr == null) return emptyList()
        val rawAudio = ArrayList<JSONObject>()
        for (i in 0 until arr.length()) {
            val f = arr.optJSONObject(i) ?: continue
            if (f.has("signatureCipher") || f.has("cipher")) continue
            val url = f.optString("url").trim()
            if (!url.startsWith("https://", ignoreCase = true)) continue
            val mime = f.optString("mimeType").lowercase(Locale.ROOT)
            if (!mime.startsWith("audio/")) continue
            rawAudio.add(f)
        }
        if (rawAudio.isEmpty()) return emptyList()

        // Prefer original audio tracks over dubbed multi-language tracks when available (Metrolist FormatSelectors behavior)
        val originalOnly = rawAudio.filter { isOriginalTrack(it) }
        return if (originalOnly.isNotEmpty()) originalOnly else rawAudio
    }

    private fun isOriginalTrack(format: JSONObject): Boolean {
        val xtags = format.optString("xtags")
        if (xtags.isNotBlank()) {
            if (xtags.contains("acont=dubbed", ignoreCase = true) ||
                xtags.contains("acont=descriptive", ignoreCase = true)
            ) return false
            if (xtags.contains("acont=original", ignoreCase = true)) return true
        }
        val audioTrack = format.optJSONObject("audioTrack")
        if (audioTrack != null) {
            if (audioTrack.optBoolean("audioIsDefault", false)) return true
            val id = audioTrack.optString("id").lowercase(Locale.ROOT)
            if (id.contains(".4") || id.contains("orig")) return true
            val display = audioTrack.optString("displayName").lowercase(Locale.ROOT)
            if (display.contains("dub")) return false
        }
        return true
    }

    private fun orderByQuality(
        formats: List<JSONObject>,
        quality: String,
    ): List<AudioCandidate> {
        if (formats.isEmpty()) return emptyList()

        val mapped = formats.map { f ->
            val mime = f.optString("mimeType").substringBefore(';').trim()
            val bitrate = f.optInt("averageBitrate", 0).takeIf { it > 0 } ?: f.optInt("bitrate", 0)
            val channels = f.optInt("audioChannels", 2)
            Triple(
                AudioCandidate(
                    url = f.optString("url").trim(),
                    mimeType = mime,
                    bitrate = bitrate
                ),
                channels,
                mime.startsWith("audio/webm", ignoreCase = true)
            )
        }

        val stereoPreferred = mapped.filter { it.second <= 2 }.ifEmpty { mapped }

        val sorted = when (quality) {
            "LOW" -> stereoPreferred.sortedWith(
                compareBy<Triple<AudioCandidate, Int, Boolean>> { it.first.bitrate }
                    .thenBy { if (it.first.mimeType.contains("mp4", ignoreCase = true)) 0 else 1 }
            )
            "MED" -> stereoPreferred.sortedWith(
                compareByDescending<Triple<AudioCandidate, Int, Boolean>> { it.first.bitrate <= 138_000 }
                    .thenByDescending { if (it.first.bitrate <= 138_000) it.first.bitrate else -it.first.bitrate }
            )
            "HIGH" -> stereoPreferred.sortedWith(
                compareByDescending<Triple<AudioCandidate, Int, Boolean>> { it.first.bitrate <= 196_000 }
                    .thenByDescending { if (it.first.bitrate <= 196_000) it.first.bitrate else -it.first.bitrate }
            )
            else -> stereoPreferred.sortedWith(
                compareByDescending<Triple<AudioCandidate, Int, Boolean>> { if (it.third && it.first.bitrate >= 96_000) 1 else 0 }
                    .thenByDescending { it.first.bitrate }
            )
        }

        return sorted.map { it.first }
    }

    private fun verifyCandidatePlayable(
        candidate: AudioCandidate,
        headers: Map<String, String>,
    ): Boolean {
        return try {
            val reqBuilder = Request.Builder().url(candidate.url)
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            if (!candidate.isHls) {
                reqBuilder.header("Range", "bytes=0-65535")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                val code = res.code
                if (code !in listOf(200, 206)) return false
                val contentType = res.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                if (contentType.contains("text/html")) return false
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun computeExpiryMs(url: String, nowMs: Long): Long {
        val maxCache = nowMs + TimeUnit.HOURS.toMillis(4)
        val expireSec = EXPIRE_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (expireSec != null && expireSec > 0L) {
            val safeExpire = expireSec * 1000L - TimeUnit.MINUTES.toMillis(5)
            return minOf(maxCache, safeExpire).coerceAtLeast(nowMs + 60_000L)
        }
        return maxCache
    }
}
