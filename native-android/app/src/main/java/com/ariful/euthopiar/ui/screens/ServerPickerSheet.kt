package com.ariful.euthopiar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.data.SubtitleTrack
import com.ariful.euthopiar.engine.StreamAcceleratorEngine
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.ResilientTmdbImage
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor


private class ProbeTiming {
    @Volatile var connectStartedNs: Long = 0L
    @Volatile var connectMs: Long = -1L
}

private val sharedProbeClient: OkHttpClient by lazy {
    PlayerPlaybackNetworking.probeHttpClient.newBuilder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2_500, TimeUnit.MILLISECONDS)
        .eventListenerFactory { call ->
            val timing = call.request().tag(ProbeTiming::class.java)
            object : EventListener() {
                override fun connectStart(call: okhttp3.Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
                    timing?.connectStartedNs = System.nanoTime()
                }

                override fun connectEnd(
                    call: okhttp3.Call,
                    inetSocketAddress: InetSocketAddress,
                    proxy: Proxy,
                    protocol: okhttp3.Protocol?
                ) {
                    val started = timing?.connectStartedNs ?: 0L
                    if (started > 0L) {
                        timing?.connectMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                    }
                }
            }
        }
        .build()
}

/** Benchmarks top direct HTTP sources using a single shared OkHttpClient; leaves P2P & overflow neutral. */
private suspend fun benchmarkServerSources(sources: List<StreamSource>): List<StreamSource> = coroutineScope {
    val probeIndices = sources.mapIndexedNotNull { idx, source ->
        val clean = source.url.trim()
        val isP2P = source.isP2P ||
            clean.startsWith("inbuilt-torrent://", true) ||
            clean.startsWith("magnet:", true) ||
            clean.contains("/api/torrent/stream", true)
        if (!isP2P && (clean.startsWith("https://", true) || clean.startsWith("http://", true))) idx else null
    }.take(8).toSet()

    val gate = Semaphore(3)
    sources.mapIndexed { idx, source ->
        async {
            if (!probeIndices.contains(idx)) {
                return@async source
            }
            gate.withPermit {
                withContext(Dispatchers.IO) {
                    val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(
                        source.url,
                        source.headers
                    )
                    try {
                        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
                        val timing = ProbeTiming()
                        val requestBuilder = Request.Builder()
                            .url(cleanUrl)
                            .get()
                            .header("Range", "bytes=0-65535")
                            .tag(ProbeTiming::class.java, timing)
                        safeHeaders.forEach { (key, value) -> requestBuilder.header(key, value) }

                        val startedAt = System.nanoTime()
                        sharedProbeClient.newCall(requestBuilder.build()).execute().use { response ->
                            val headerTimeMs = ((System.nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(1L)
                            val connectMs = timing.connectMs.takeIf { it >= 0L }
                            if (response.code in listOf(405, 416, 501)) {
                                val headReq = Request.Builder()
                                    .url(cleanUrl)
                                    .head()
                                    .tag(ProbeTiming::class.java, timing)
                                safeHeaders.forEach { (key, value) -> headReq.header(key, value) }
                                sharedProbeClient.newCall(headReq.build()).execute().use { headRes ->
                                    val headCt = headRes.header("Content-Type").orEmpty().lowercase()
                                    val okHead = headRes.isSuccessful && !headCt.contains("text/html")
                                    return@withContext source.copy(
                                        pingMs = headerTimeMs,
                                        connectMs = connectMs,
                                        responseMs = headerTimeMs,
                                        isReachable = okHead
                                    )
                                }
                            }
                            if (!response.isSuccessful && response.code != 206) {
                                val errCt = response.header("Content-Type").orEmpty().lowercase()
                                val definitivelyDead = response.code in listOf(404, 410, 451) ||
                                    (response.code == 403 && (PlayerPlaybackNetworking.isPreSignedStorageUrl(response.request.url) || errCt.contains("xml") || errCt.contains("html") || errCt.contains("json")))
                                return@withContext source.copy(
                                    pingMs = headerTimeMs,
                                    connectMs = connectMs,
                                    responseMs = headerTimeMs,
                                    isReachable = if (definitivelyDead) false else null
                                )
                            }
                            val ct = response.header("Content-Type").orEmpty().lowercase()
                            var bytesRead = 0L
                            var detectedFormat = source.format
                            var isHtmlOrJson = false
                            val readStartedAt = System.nanoTime()
                            response.body?.byteStream()?.use { input ->
                                val buffer = ByteArray(16 * 1024)
                                var firstChunkChecked = false
                                while (bytesRead < 64L * 1024L) {
                                    val remaining = (64L * 1024L - bytesRead).coerceAtMost(buffer.size.toLong()).toInt()
                                    val count = input.read(buffer, 0, remaining)
                                    if (count <= 0) break
                                    if (!firstChunkChecked) {
                                        firstChunkChecked = true
                                        val headStr = String(buffer, 0, minOf(count, 2048), Charsets.UTF_8)
                                            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                                        val isHls = headStr.startsWith("#EXTM3U", ignoreCase = true)
                                        val isDash = headStr.contains("<MPD", ignoreCase = true)
                                        isHtmlOrJson = !isHls && !isDash && isNonPlayableErrorPayload(ct, headStr)
                                        if (isHls) detectedFormat = "hls"
                                        else if (isDash) detectedFormat = "dash"
                                        if (isHtmlOrJson) break
                                    }
                                    bytesRead += count
                                }
                            }
                            val elapsedMs = ((System.nanoTime() - readStartedAt) / 1_000_000L).coerceAtLeast(1L)
                            val speed = if (!isHtmlOrJson && bytesRead > 0L) (bytesRead * 1000L / elapsedMs / 1024L).coerceAtLeast(1L) else 0L
                            source.copy(
                                format = detectedFormat,
                                pingMs = headerTimeMs,
                                connectMs = connectMs,
                                responseMs = headerTimeMs,
                                speedKbps = speed,
                                isReachable = !isHtmlOrJson && (bytesRead > 0L || response.isSuccessful)
                            )
                        }
                    } catch (_: Exception) {
                        source.copy(isReachable = null)
                    }
                }
            }
        }
    }.awaitAll()
}

private fun isNonPlayableErrorPayload(contentType: String, headStr: String): Boolean {
    val ct = contentType.lowercase()
    val headLow = headStr.trimStart('\uFEFF', ' ', '\t', '\r', '\n').lowercase()
    if (headLow.startsWith("#extm3u") || headLow.contains("<mpd")) return false
    return ct.contains("text/html") ||
        ct.contains("application/json") ||
        ct.contains("application/xml") ||
        ct.contains("text/xml") ||
        headLow.startsWith("<!doctype") ||
        headLow.startsWith("<html") ||
        headLow.startsWith("<?xml") ||
        headLow.startsWith("<error") ||
        headLow.startsWith("{\"error\"") ||
        headLow.contains("<code>expiredrequest") ||
        headLow.contains("access denied") ||
        headLow.contains("please generate link again")
}

private fun isPlavioHdSource(source: StreamSource): Boolean {
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.url}"
    return Regex("(?:plavio|palvio)(?:[\\s._-]*hd)?|(?:plavio|palvio)\\.site", RegexOption.IGNORE_CASE).containsMatchIn(hay)
}
private fun websiteLanguageTags(raw: String): Set<String> {
    val value = raw.lowercase()
    val rules = linkedMapOf(
        "Hindi" to "(?<![a-z0-9])(hindi|hin|hi|bolly|bollywood|hindustani)(?![a-z0-9])|\\[hin(?:di)?\\]|\\(hin(?:di)?\\)|hin[\\s._+-]+eng|eng[\\s._+-]+hin|🇮🇳",
        "Bengali" to "(?<![a-z0-9])(bengali|bangla|ben|bdix)(?![a-z0-9])|🇧🇩",
        "English" to "(?<![a-z0-9])(english|eng)(?![a-z0-9])|🇬🇧|🇺🇸"
    )
    return rules.filterValues { Regex(it, RegexOption.IGNORE_CASE).containsMatchIn(value) }.keys
        .ifEmpty { setOf(raw.trim().ifBlank { "Original" }) }
}
private fun websiteQualityRank(value: String): Int {
    val q = value.uppercase()
    return when { q.contains("4K") || q.contains("2160") -> 4; q.contains("1080") || q.contains("FHD") -> 3; q.contains("720") -> 2; q.contains("480") || q.contains("360") -> 1; else -> 2 }
}
private fun websiteSourceType(source: StreamSource): String {
    if (source.isP2P || source.url.startsWith("inbuilt-torrent://", true) || source.url.contains("/api/torrent/stream", true)) return "P2P"
    if (source.id.startsWith("yt-", true) || source.url.startsWith("stremio-lazy://yt|", true) || source.providerName.contains("(YouTube)", true)) return "YouTube"
    if (source.id.startsWith("cs-", true)) return "CloudStream"
    if (source.id.startsWith("nuvio-", true)) return "Nuvio"
    if (source.id.startsWith("stremio-", true)) return "Stremio"
    return if (!source.url.contains("remux=1", true) && !source.format.equals("embed", true) && !source.format.equals("youtube", true)) "Direct" else "Other"
}
private fun parseSizeGb(sizeLabel: String?): Double? {
    val raw = sizeLabel?.trim().orEmpty()
    if (raw.isBlank()) return null
    val match = Regex("(\\d+(?:\\.\\d+)?)\\s*(gb|gib|mb|mib|tb|tib)", RegexOption.IGNORE_CASE).find(raw)
        ?: return null
    val num = match.groupValues[1].toDoubleOrNull() ?: return null
    return when (match.groupValues[2].lowercase()) {
        "tb", "tib" -> num * 1024.0
        "gb", "gib" -> num
        "mb", "mib" -> num / 1024.0
        else -> null
    }
}

private fun isDirectMp4Source(source: StreamSource): Boolean {
    val p2p = source.isP2P || source.url.startsWith("inbuilt-torrent://", true) || source.url.startsWith("magnet:", true) || source.url.contains("/api/torrent/stream", true)
    if (p2p || source.url.startsWith("stremio-lazy://", true)) return false
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.note.orEmpty()} ${source.url}".lowercase()
    if (hay.contains("stravo") || hay.contains("hyper.stravo") || source.id.contains("hyper", true)) return false
    val lowUrl = source.url.lowercase()
    val fmt = source.format.lowercase()
    val hls = fmt == "hls" || lowUrl.contains(".m3u8") || lowUrl.contains("chunklist") ||
        Regex("/(?:master|playlist)\\.txt(?:\\?|$|&)", RegexOption.IGNORE_CASE).containsMatchIn(lowUrl) ||
        (lowUrl.contains("ferb.st/") && lowUrl.contains(".txt"))
    val dash = fmt == "dash" || lowUrl.contains(".mpd")
    val mkv = fmt == "mkv" || lowUrl.contains(".mkv") ||
        hay.contains(".mkv") || hay.contains("remux") || hay.contains("truehd") || hay.contains("dts-hd")
    val remux = lowUrl.contains("remux=1")
    val sizeGb = parseSizeGb(source.sizeLabel) ?: parseSizeGb(source.label)
    if (hls || dash || mkv || remux) return false
    if (sizeGb != null && sizeGb > 8.5 && !lowUrl.contains(".mp4")) return false
    return fmt == "mp4" ||
        lowUrl.contains(".mp4") ||
        lowUrl.contains(".m4v") ||
        lowUrl.contains("pixeldrain.") ||
        lowUrl.contains("sssrr.org") ||
        lowUrl.contains("googleusercontent.") ||
        lowUrl.contains("r2.dev") ||
        lowUrl.contains("workers.dev") ||
        (source.isDirectPlayable && fmt.isBlank())
}
private fun isPriorityDirectSource(source: StreamSource): Boolean {
    val p2p = isP2pSource(source)
    if (p2p) return false
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.note.orEmpty()} ${source.url}".lowercase()
    if (hay.contains("stravo") || hay.contains("hyper.stravo") || source.id.contains("hyper", true)) return false
    return isPlavioHdSource(source) ||
        hay.contains("cncverse") ||
        hay.contains("desiflix") ||
        hay.contains("hdhub") ||
        hay.contains("raghav") ||
        hay.contains("hianime") ||
        hay.contains("showbox") ||
        source.id.startsWith("cs-") ||
        source.id.startsWith("nuvio-") ||
        isDirectMp4Source(source)
}

private fun scoreServerChoice(
    source: StreamSource,
    targetTitle: String,
    preferredLanguage: String,
    preferredQuality: String
): Int {
    val p2p = source.isP2P || source.url.startsWith("inbuilt-torrent://", true) || source.url.contains("/api/torrent/stream", true)
    val remux = source.url.contains("remux=1", true)
    val hls = source.format.equals("hls", true) || source.url.contains(".m3u8", true)
    val directMp4 = isDirectMp4Source(source)
    val isPriority = isPriorityDirectSource(source)
    var score = 0
    if (isPlavioHdSource(source)) score += if (remux) 120 else 220
    if (isPriority) score += 420
    if (source.isVerified) score += 500
    if (source.isDirectPlayable && !p2p) score += 480
    if (directMp4) score += 440
    else if (hls && !p2p) score += 260
    if (remux) score -= 240
    if (!source.isDirectPlayable) score -= 350
    if (p2p) score -= 950 // Strictly keep P2P behind every direct stream
    if (preferredLanguage != "All") {
        score += if (websiteLanguageTags("${source.audioLanguage} ${source.label} ${source.url}").contains(preferredLanguage)) 620 else -240
    }
    val prefQ = preferredQuality.lowercase()
    val srcQ = source.quality.lowercase()
    if (prefQ.isNotBlank() && prefQ != "auto") {
        val qualityMatched = (prefQ.contains("4k") || prefQ.contains("2160")) && (srcQ.contains("4k") || srcQ.contains("2160")) ||
            prefQ.contains("1080") && srcQ.contains("1080") ||
            prefQ.contains("720") && srcQ.contains("720") ||
            prefQ.contains("480") && srcQ.contains("480") ||
            prefQ.contains("360") && srcQ.contains("360")
        if (qualityMatched) score += 320
    }
    val words = targetTitle.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").split(Regex("\\s+")).filter { it.length >= 3 }
    if (words.isNotEmpty() && words.all { source.label.lowercase().contains(it) }) score += 120
    if (prefQ.isNotBlank() && prefQ != "auto") {
        score += websiteQualityRank(source.quality) * 20
    }
    if ((source.seeders ?: 0) > 0) score += minOf(90, kotlin.math.round((source.seeders ?: 0) / 6.0).toInt())
    return score
}

private fun isP2pSource(source: StreamSource): Boolean =
    source.isP2P ||
        source.url.startsWith("inbuilt-torrent://", ignoreCase = true) ||
        source.url.startsWith("magnet:", ignoreCase = true) ||
        source.url.contains("/api/torrent/stream", ignoreCase = true)

private fun autoplayTier(source: StreamSource): Int {
    val p2p = isP2pSource(source)
    if (source.url.startsWith("stremio-lazy://yt|", true) || source.format.equals("youtube", true)) return 6 // YouTube strictly last
    if (p2p) {
        val seeds = (source.seeders ?: 0).coerceAtLeast(0)
        // Fastest-link-wins mode: well-seeded P2P torrents compete directly behind instant Tier 0/1 HTTP/HLS links
        return when {
            seeds >= 20 -> 1
            seeds >= 8 -> 2
            else -> 4
        }
    }
    val hay = "${source.providerName} ${source.id} ${source.url}".lowercase()
    val isStravoOrMoviebox = hay.contains("stravo") || hay.contains("hyper") || hay.contains("hakunaymatata")
    val directMp4 = isDirectMp4Source(source)
    val isFastDirect = isPriorityDirectSource(source)
    val isRemux = source.url.contains("remux=1", ignoreCase = true)
    return when {
        isStravoOrMoviebox -> 4 // Demoted out of first-tier to late fallback behind all real direct providers
        (directMp4 || isFastDirect) && !isRemux -> 0 // Fastest direct MP4 or HLS CDN
        source.isDirectPlayable && !isRemux -> 1 // Other direct HTTP playable stream
        !isRemux -> 2
        else -> 4 // Proxy remux fallback
    }
}

private fun sortSourcesLikeWebsite(
    list: List<StreamSource>,
    title: String,
    language: String,
    preferredQuality: String = "Auto"
): List<StreamSource> =
    list.sortedWith(
        compareBy<StreamSource> { autoplayTier(it) }
            .thenBy {
                when (it.isReachable) {
                    true -> 0
                    null -> 1
                    false -> 2
                }
            }
            .thenBy { it.responseMs ?: it.pingMs ?: Long.MAX_VALUE } // Lowest exact measured latency wins regardless of resolution!
            .thenBy { sizeStartupPenalty(it, preferredQuality) }
            .thenByDescending { scoreServerChoice(it, title, language, preferredQuality) }
            .thenBy { it.connectMs ?: Long.MAX_VALUE }
            .thenByDescending { it.speedKbps ?: -1L }
    )

data class AutoplayStreamSelection(
    val selected: StreamSource,
    val sources: List<StreamSource>,
    val subtitles: List<SubtitleTrack>
)

private fun hasHindiAudio(source: StreamSource): Boolean =
    websiteLanguageTags("${source.audioLanguage} ${source.label} ${source.providerName} ${source.note.orEmpty()} ${source.id} ${source.url}")
        .contains("Hindi")

private fun autoplayFormatPriority(source: StreamSource): Int {
    val lowUrl = source.url.lowercase()
    val fmt = source.format.lowercase()
    val disguisedHls = Regex("/(?:master|playlist)\\.txt(?:\\?|$|&)", RegexOption.IGNORE_CASE).containsMatchIn(lowUrl) ||
        (lowUrl.contains("ferb.st/") && lowUrl.contains(".txt"))
    return when {
        lowUrl.contains("remux=1") -> 3
        isDirectMp4Source(source) -> 0
        fmt == "hls" || lowUrl.contains(".m3u8") || lowUrl.contains("chunklist") || disguisedHls -> 1
        fmt == "mkv" || lowUrl.contains(".mkv") -> 2
        fmt == "dash" || lowUrl.contains(".mpd") -> 3
        else -> 2
    }
}

private fun qualityPreferenceMatch(source: StreamSource, preferredQuality: String): Int {
    val srcQ = source.quality.lowercase()
    // Speed-first autoplay: never favor 1080p/4K over fast 720p/480p/360p; only push ultra-heavy 4K/2160p down unless explicitly 4K
    val prefQ = preferredQuality.lowercase()
    if (prefQ.isBlank() || prefQ == "auto") {
        return if (srcQ.contains("4k") || srcQ.contains("2160")) 1 else 0
    }
    return if (srcQ.contains("4k") || srcQ.contains("2160")) {
        if (prefQ.contains("4k") || prefQ.contains("2160")) 0 else 1
    } else 0
}

private fun sizeStartupPenalty(source: StreamSource, preferredQuality: String): Int {
    val lowUrl = source.url.lowercase()
    val fmt = source.format.lowercase()
    val isSegmented = fmt == "hls" || fmt == "dash" || lowUrl.contains(".m3u8") || lowUrl.contains(".mpd") || lowUrl.contains("chunklist")
    if (isSegmented) return 0 // Adaptive HLS/DASH manifests start immediately regardless of listed size
    val srcQ = source.quality.lowercase()
    val gb = parseSizeGb(source.sizeLabel) ?: parseSizeGb(source.label)
    if (gb == null) {
        return if (srcQ.contains("4k") || srcQ.contains("2160")) 2 else 0
    }
    return when {
        gb <= 1.8 -> 0 // Light fast-start MP4/HD streams
        gb <= 4.2 -> 1 // Medium bitrate files
        gb <= 8.5 -> 2 // Heavy multi-GB rips
        else -> 3
    }
}

private fun rankAutoplaySources(
    sources: List<StreamSource>,
    preferHindi: Boolean = false,
    preferredQuality: String = "Auto"
): List<StreamSource> =
    sources.sortedWith(
        compareBy<StreamSource> { autoplayTier(it) } // Tier 0-2 direct, Tier 5 P2P
            .thenBy {
                when (it.isReachable) {
                    true -> 0
                    null -> 1
                    false -> 2
                }
            }
            .thenBy { StreamAcceleratorEngine.computeFastStartPenalty(it) } // Adaptive host health, circuit-breaker cooldowns & heavy-link steering
            .thenBy { it.responseMs ?: it.pingMs ?: Long.MAX_VALUE } // Fastest measured server ALWAYS wins regardless of quality!
            .thenBy { sizeStartupPenalty(it, preferredQuality) } // Before probing: lightest fast streams/HLS first, avoiding heavy 4K/multi-GB rips
            .thenBy { qualityPreferenceMatch(it, preferredQuality) } // Deprioritize heavy 4K unless fastest/only
            .thenBy { autoplayFormatPriority(it) }
            .thenBy { it.connectMs ?: Long.MAX_VALUE }
            .thenByDescending { it.speedKbps ?: -1L }
            .thenByDescending { it.isVerified }
            .thenBy { if (preferHindi && hasHindiAudio(it)) 0 else 1 }
            .thenByDescending { it.seeders ?: 0 }
    )

private data class CachedAutoplayEntry(
    val cachedAtMs: Long,
    val selection: AutoplayStreamSelection
)

private val autoplayCache = ConcurrentHashMap<String, CachedAutoplayEntry>()
private val autoplayInFlight = ConcurrentHashMap<String, CompletableDeferred<AutoplayStreamSelection?>>()
private val autoplayPrefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private const val AUTOPLAY_CACHE_TTL_MS = 10 * 60 * 1000L

private fun autoplayCacheKey(target: ServerPickerTarget, preferredQuality: String): String =
    "${target.item.mediaType.value}:${target.item.id}:s${target.seasonNumber ?: 0}:e${target.episodeNumber ?: 0}:$preferredQuality"

fun cacheSelectedAutoplaySelection(
    target: ServerPickerTarget,
    preferredQuality: String,
    selected: StreamSource,
    sources: List<StreamSource>,
    subtitles: List<SubtitleTrack>
) {
    val key = autoplayCacheKey(target, preferredQuality)
    val ordered = (listOf(selected) + sources.filterNot { it.url == selected.url }).distinctBy { it.url }
    autoplayCache[key] = CachedAutoplayEntry(
        cachedAtMs = System.currentTimeMillis(),
        selection = AutoplayStreamSelection(selected, ordered, subtitles)
    )
}

private fun prewarmSelectionStreams(selection: AutoplayStreamSelection) {
    val primary = selection.selected
    if (isP2pSource(primary)) {
        StreamingPlaybackCacheManager.prewarmTorrentAsync(primary.url)
    } else if (primary.url.startsWith("http", true)) {
        StreamAcceleratorEngine.prewarmLinkAsync(
            rawUrl = primary.url,
            headers = primary.headers,
            isHeavyHint = StreamAcceleratorEngine.isHeavyLink(primary)
        )
    }
}

/**
 * Starts stream resolution and TCP/TLS/head prebuffering in the background
 * (e.g. while browsing MediaDetailsScreen or immediately on Play tap) so the player starts instantaneously.
 */
fun triggerAutoplayPrefetch(
    repository: AvoRepository,
    target: ServerPickerTarget,
    preferredQuality: String
) {
    val key = autoplayCacheKey(target, preferredQuality)
    val now = System.currentTimeMillis()
    autoplayCache[key]?.let { existing ->
        val ttl = AUTOPLAY_CACHE_TTL_MS
        if (now - existing.cachedAtMs < ttl &&
            !PlayerPlaybackNetworking.isStreamUrlLikelyExpired(existing.selection.selected.url, now)
        ) {
            prewarmSelectionStreams(existing.selection)
            return
        }
    }
    if (autoplayInFlight.containsKey(key)) return

    val deferred = CompletableDeferred<AutoplayStreamSelection?>()
    if (autoplayInFlight.putIfAbsent(key, deferred) != null) return

    autoplayPrefetchScope.launch {
        try {
            val resolved = resolveBestAutoplayStreamUncached(repository, target, preferredQuality)
            if (resolved != null) {
                autoplayCache[key] = CachedAutoplayEntry(System.currentTimeMillis(), resolved)
                prewarmSelectionStreams(resolved)
            }
            deferred.complete(resolved)
        } catch (t: Throwable) {
            deferred.complete(null)
        } finally {
            autoplayInFlight.remove(key, deferred)
        }
    }
}

/**
 * Resolves fastest autoplay candidate cleanly with strict priority and in-flight/cache reuse:
 * 1) PALVIO HD / Direct MP4 (starts immediately as soon as direct arrives)
 * 2) Other direct providers (fast multi-threaded probe)
 * 3) P2P torrent fallback (after direct providers fail/finish)
 */
suspend fun resolveBestAutoplayStream(
    repository: AvoRepository,
    target: ServerPickerTarget,
    preferredQuality: String,
    plavioWaitTimeoutMs: Long = 220L,
    directFallbackTimeoutMs: Long = 120L,
    initialSourceTimeoutMs: Long = 5_500L
): AutoplayStreamSelection? {
    val key = autoplayCacheKey(target, preferredQuality)
    val now = System.currentTimeMillis()
    autoplayCache[key]?.let { cached ->
        val ttl = AUTOPLAY_CACHE_TTL_MS
        if (now - cached.cachedAtMs < ttl &&
            !PlayerPlaybackNetworking.isStreamUrlLikelyExpired(cached.selection.selected.url, now)
        ) {
            prewarmSelectionStreams(cached.selection)
            return cached.selection
        }
    }

    autoplayInFlight[key]?.let { running ->
        val joined = running.await()
        if (joined != null) {
            prewarmSelectionStreams(joined)
            return joined
        }
    }

    val deferred = CompletableDeferred<AutoplayStreamSelection?>()
    val existing = autoplayInFlight.putIfAbsent(key, deferred)
    if (existing != null) {
        val joined = existing.await()
        if (joined != null) {
            prewarmSelectionStreams(joined)
        }
        return joined
    }

    return try {
        val resolved = resolveBestAutoplayStreamUncached(
            repository = repository,
            target = target,
            preferredQuality = preferredQuality,
            plavioWaitTimeoutMs = plavioWaitTimeoutMs,
            directFallbackTimeoutMs = directFallbackTimeoutMs,
            initialSourceTimeoutMs = initialSourceTimeoutMs
        )
        if (resolved != null) {
            autoplayCache[key] = CachedAutoplayEntry(System.currentTimeMillis(), resolved)
            prewarmSelectionStreams(resolved)
        }
        deferred.complete(resolved)
        resolved
    } catch (c: CancellationException) {
        deferred.cancel(c)
        throw c
    } catch (t: Throwable) {
        deferred.complete(null)
        null
    } finally {
        autoplayInFlight.remove(key, deferred)
    }
}

private suspend fun probeTopAutoplayCandidates(
    candidates: List<StreamSource>,
    preferredQuality: String = "Auto",
    isMovieTarget: Boolean = false,
    isAnimeTarget: Boolean = false
): List<StreamSource> = coroutineScope {
    val probeTimeoutClient = sharedProbeClient.newBuilder()
        .connectTimeout(1_200, TimeUnit.MILLISECONDS)
        .readTimeout(1_200, TimeUnit.MILLISECONDS)
        .callTimeout(1_750, TimeUnit.MILLISECONDS)
        .build()
    val eligible = candidates.withIndex().filter { (_, src) ->
        !isP2pSource(src) &&
            !src.url.startsWith("stremio-lazy://", ignoreCase = true) &&
            src.url.startsWith("http", ignoreCase = true) &&
            src.isReachable == null
    }
    val healthyFirst = eligible.filterNot { (_, src) ->
        StreamAcceleratorEngine.isHostCoolingDown(src.url) ||
            StreamAcceleratorEngine.isHostPersistentlyUnhealthy(src.url)
    }
    val targets = (if (healthyFirst.isNotEmpty()) healthyFirst else eligible).take(8)
    if (targets.isEmpty()) return@coroutineScope candidates

    val topTargetIdx = targets.first().index
    val completed = java.util.concurrent.ConcurrentHashMap<Int, StreamSource>()
    val firstWinner = CompletableDeferred<Unit>()
    val firstReachableGraceStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    val jobs = targets.map { (idx, src) ->
        launch(Dispatchers.IO) {
            val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(src.url, src.headers)
            val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
            val timing = ProbeTiming()
            val startedAt = System.nanoTime()
            val updated = try {
                val req = Request.Builder()
                    .url(cleanUrl)
                    .get()
                    .header("Range", "bytes=0-2047")
                    .header("X-Avo-Probe", "1")
                    .tag(ProbeTiming::class.java, timing)
                    .apply { safeHeaders.forEach { (k, v) -> header(k, v) } }
                    .build()
                probeTimeoutClient.newCall(req).execute().use { res ->
                    val elapsedMs = ((System.nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(1L)
                    val ct = res.header("Content-Type").orEmpty().lowercase()
                    val crHeader = res.header("Content-Range").orEmpty()
                    val totalSizeBytes = Regex("/(\\d+)$").find(crHeader)?.groupValues?.getOrNull(1)?.toLongOrNull()
                        ?: (if (res.code == 200) res.header("Content-Length")?.toLongOrNull() else null)
                    val buf = ByteArray(2048)
                    val read = try { res.body?.byteStream()?.read(buf) ?: 0 } catch (_: Exception) { 0 }
                    val head = if (read > 0) String(buf, 0, read, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n') else ""
                    val isHlsManifest = head.startsWith("#EXTM3U", ignoreCase = true)
                    val isDashManifest = head.contains("<MPD", ignoreCase = true)
                    val minMovieProbeBytes = if (isAnimeTarget) 35L * 1024L * 1024L else 55L * 1024L * 1024L
                    val isTinyMovieTrailer = isMovieTarget &&
                        !isHlsManifest &&
                        !isDashManifest &&
                        totalSizeBytes != null &&
                        totalSizeBytes in 1L until minMovieProbeBytes
                    val isHtmlOrJson = !isHlsManifest && !isDashManifest && isNonPlayableErrorPayload(ct, head)
                    val isExpiredPreSigned = res.code == 403 &&
                        (isHtmlOrJson || PlayerPlaybackNetworking.isPreSignedStorageUrl(res.request.url))
                    val resolvedFormat = when {
                        isHlsManifest -> "hls"
                        isDashManifest -> "dash"
                        else -> src.format
                    }
                    val result = when {
                        isTinyMovieTrailer ->
                            src.copy(pingMs = elapsedMs, responseMs = elapsedMs, isReachable = false)
                        (res.isSuccessful || res.code == 206) && !isHtmlOrJson ->
                            src.copy(
                                format = resolvedFormat,
                                pingMs = elapsedMs,
                                connectMs = timing.connectMs.takeIf { it >= 0L },
                                responseMs = elapsedMs,
                                isReachable = true
                            )
                        isExpiredPreSigned ->
                            src.copy(pingMs = elapsedMs, responseMs = elapsedMs, isReachable = false)
                        res.code in listOf(401, 403, 429) && !isHtmlOrJson ->
                            src.copy(pingMs = elapsedMs, responseMs = elapsedMs, isReachable = null)
                        res.code in listOf(401, 403, 405, 416, 501) && isHtmlOrJson ->
                            src.copy(pingMs = elapsedMs, responseMs = elapsedMs, isReachable = false)
                        res.code in listOf(405, 416, 501) ->
                            src.copy(pingMs = elapsedMs, responseMs = elapsedMs, isReachable = true)
                        res.code in listOf(404, 410, 451) ->
                            src.copy(pingMs = elapsedMs, responseMs = elapsedMs, isReachable = false)
                        else ->
                            src.copy(pingMs = elapsedMs, responseMs = elapsedMs, isReachable = null)
                    }
                    StreamAcceleratorEngine.recordProbeOutcome(cleanUrl, result.isReachable, elapsedMs, res.code)
                    result
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                src.copy(isReachable = null)
            }
            completed[idx] = updated
            // Fast-winner exit: complete immediately on ANY reachable Tier 0/1 direct stream, or after a brief 65ms tie-break for lower-tier direct hits
            val isFastDirectHit = updated.isReachable == true && autoplayTier(updated) <= 1
            val topFinished = completed[topTargetIdx]
            if (isFastDirectHit ||
                (idx == topTargetIdx && updated.isReachable == true) ||
                (topFinished?.isReachable == false && updated.isReachable == true) ||
                completed.size >= targets.size
            ) {
                firstWinner.complete(Unit)
            } else if (updated.isReachable == true && firstReachableGraceStarted.compareAndSet(false, true)) {
                launch {
                    kotlinx.coroutines.delay(40L)
                    firstWinner.complete(Unit)
                }
            }
        }
    }

    withTimeoutOrNull(1_400L) {
        firstWinner.await()
    }
    jobs.forEach { it.cancel() }

    candidates.mapIndexed { idx, src -> completed[idx] ?: src }
}

private suspend fun resolveBestAutoplayStreamUncached(
    repository: AvoRepository,
    target: ServerPickerTarget,
    preferredQuality: String,
    plavioWaitTimeoutMs: Long = 220L,
    directFallbackTimeoutMs: Long = 120L,
    initialSourceTimeoutMs: Long = 5_500L
): AutoplayStreamSelection? = coroutineScope {
    var latest = com.ariful.euthopiar.data.StreamResolutionResult(emptyList(), emptyList(), plavioCompleted = false)
    val probeCache = ConcurrentHashMap<String, StreamSource>()
    val probeInFlight = ConcurrentHashMap.newKeySet<String>()
    val winnerSignal = CompletableDeferred<StreamSource>()
    val firstDirectArrived = CompletableDeferred<Unit>()
    val discoveryDone = CompletableDeferred<Unit>()
    val probeJobs = java.util.Collections.synchronizedList(mutableListOf<kotlinx.coroutines.Job>())
    val isMovie = target.item.mediaType == MediaType.MOVIE
    val isAnimeTarget = AvoRepository.isLikelyAnimeTarget(
        target.item.genreIds,
        target.item.originalLanguage,
        target.item.title
    )

    fun isBlockedTubeSource(src: StreamSource): Boolean =
        src.format.equals("youtube", true) ||
            src.id.startsWith("yt-", true) ||
            src.id.startsWith("peertube-", true) ||
            Regex("youtube\\.com|youtu\\.be|youtube-nocookie\\.com|peertube|joinpeertube", RegexOption.IGNORE_CASE)
                .containsMatchIn("${src.providerName} ${src.url}")

    fun isRealDirectHttp(src: StreamSource): Boolean =
        !isBlockedTubeSource(src) &&
            AvoRepository.isAllowedStreamLanguage(src, isAnimeTarget, target.item.originalLanguage) &&
            !isP2pSource(src) &&
            src.isDirectPlayable &&
            src.url.startsWith("http", ignoreCase = true) &&
            !src.url.startsWith("stremio-lazy://", ignoreCase = true) &&
            !PlayerPlaybackNetworking.isStreamUrlLikelyExpired(src.url)

    // Collect emissions and probe EVERY newly arrived batch concurrently — never blocking batch #2 behind batch #1!
    val resolverJob = launch {
        try {
            repository.resolveStreamsProgressive(target).collect { next ->
                latest = next
                if (winnerSignal.isCompleted) return@collect

                val unprobedDirect = next.sources
                    .filter(::isRealDirectHttp)
                    .filterNot {
                        it.format.equals("youtube", true) ||
                            it.providerName.contains("PeerTube", ignoreCase = true) ||
                            it.providerName.contains("YouTube", ignoreCase = true)
                    }
                    .distinctBy { it.url.trim().lowercase() }
                    .filter { src ->
                        val key = src.url.trim()
                        !probeCache.containsKey(key) && probeInFlight.add(key)
                    }
                if (unprobedDirect.isNotEmpty()) {
                    firstDirectArrived.complete(Unit)
                    val rankedUnprobed = rankAutoplaySources(unprobedDirect, preferHindi = false, preferredQuality = preferredQuality)
                    val diverseBatch = buildList {
                        val seenProviders = HashSet<String>()
                        rankedUnprobed.forEach { cand ->
                            if (size < 8 && seenProviders.add(cand.providerName.lowercase())) add(cand)
                        }
                        rankedUnprobed.forEach { cand ->
                            if (size < 8 && none { it.url == cand.url }) add(cand)
                        }
                    }
                    // Release unpicked URLs so a later batch or second-chance pass can probe them if needed
                    unprobedDirect.forEach { cand ->
                        if (diverseBatch.none { it.url == cand.url }) {
                            probeInFlight.remove(cand.url.trim())
                        }
                    }
                    val pJob = launch(Dispatchers.IO) {
                        val probedBatch = probeTopAutoplayCandidates(
                            diverseBatch,
                            preferredQuality = preferredQuality,
                            isMovieTarget = isMovie,
                            isAnimeTarget = isAnimeTarget
                        )
                        probedBatch.forEach { p ->
                            val k = p.url.trim()
                            probeInFlight.remove(k)
                            if (p.isReachable != null) {
                                probeCache[k] = p
                            }
                        }
                        val liveNow = probedBatch.filter { it.isReachable == true }
                        if (liveNow.isNotEmpty()) {
                            rankAutoplaySources(liveNow, preferHindi = false, preferredQuality = preferredQuality)
                                .firstOrNull()?.let { bestNow -> winnerSignal.complete(bestNow) }
                        }
                    }
                    probeJobs.add(pJob)
                }

                // Fastest-link-wins: race top high-seed P2P torrent ONLY if no direct HTTP link arrived within 450ms,
                // avoiding libtorrent4j CPU/DHT/bandwidth contention & native crashes while fast direct movies start.
                val unprobedFastP2p = next.sources
                    .filter { isP2pSource(it) && (it.seeders ?: 0) >= 20 && it.url.startsWith("inbuilt-torrent://", true) }
                    .sortedByDescending { it.seeders ?: 0 }
                    .take(1)
                    .filter { src ->
                        val key = src.url.trim()
                        !probeCache.containsKey(key) && probeInFlight.add(key)
                    }
                if (unprobedFastP2p.isNotEmpty() && !winnerSignal.isCompleted) {
                    val p2pRaceJob = launch(Dispatchers.IO) {
                        val directArrivedEarly = withTimeoutOrNull(450L) {
                            firstDirectArrived.await()
                            true
                        } == true
                        if (directArrivedEarly || winnerSignal.isCompleted) {
                            unprobedFastP2p.forEach { probeInFlight.remove(it.url.trim()) }
                            return@launch
                        }
                        val torrentEngine = runCatching {
                            val appCtx = com.ariful.euthopiar.AvoApplication.appContextOrNull()
                            if (appCtx != null) AvoRepository.torrentEngine(appCtx) else null
                        }.getOrNull() ?: run {
                            unprobedFastP2p.forEach { probeInFlight.remove(it.url.trim()) }
                            return@launch
                        }
                        val src = unprobedFastP2p.first()
                        try {
                            val parsed = torrentEngine.parseInbuiltTorrentUrl(src.url) ?: return@launch
                            val t0 = System.nanoTime()
                            torrentEngine.startPrepare(
                                rawInfoHash = parsed.first,
                                extraTrackers = parsed.third.third,
                                fileIdxParam = parsed.second,
                                season = parsed.third.first,
                                episode = parsed.third.second,
                                prebufferMb = 2
                            )
                            val deadline = System.currentTimeMillis() + 4_200L
                            while (!winnerSignal.isCompleted && System.currentTimeMillis() < deadline) {
                                val st = torrentEngine.getStatus(parsed.first, parsed.second, parsed.third.first, parsed.third.second)
                                if (st.readyToPlay || (st.ready && st.headReady && st.tailReady && st.prebufferedBytes >= st.minReadyBytes)) {
                                    val elapsed = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                                    // Tiny tie-breaker so an instant direct hit arriving together still wins cleanly
                                    kotlinx.coroutines.delay(80L)
                                    val won = src.copy(isReachable = true, responseMs = elapsed, pingMs = elapsed)
                                    probeCache[src.url.trim()] = won
                                    winnerSignal.complete(won)
                                    break
                                }
                                kotlinx.coroutines.delay(120L)
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Throwable) {
                        } finally {
                            probeInFlight.remove(src.url.trim())
                        }
                    }
                    probeJobs.add(p2pRaceJob)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
        } finally {
            discoveryDone.complete(Unit)
        }
    }

    val verifiedWinner = try {
        withTimeoutOrNull(initialSourceTimeoutMs) {
            val raceResult = CompletableDeferred<StreamSource?>()
            val watcherA = launch {
                raceResult.complete(winnerSignal.await())
            }
            val watcherB = launch {
                discoveryDone.await()
                val snapshotJobs = synchronized(probeJobs) { probeJobs.toList() }
                withTimeoutOrNull(400L) {
                    snapshotJobs.forEach { it.join() }
                }
                if (!winnerSignal.isCompleted) {
                    raceResult.complete(null)
                }
            }
            // Direct-first fast fallback: if direct HTTP/HLS/MP4 links arrived but probes are blocked/slow (e.g. WAF 403 on Range bytes=0-2047),
            // launch the best direct link immediately instead of stalling until deep/P2P waves time out.
            val watcherC = launch {
                firstDirectArrived.await()
                kotlinx.coroutines.delay(650L)
                if (!winnerSignal.isCompleted) {
                    val directReady = latest.sources
                        .filter(::isRealDirectHttp)
                        .distinctBy { it.url.trim().lowercase() }
                        .map { probeCache[it.url.trim()] ?: it }
                        .filter { it.isReachable != false }
                    if (directReady.isNotEmpty()) {
                        raceResult.complete(
                            rankAutoplaySources(directReady, preferHindi = false, preferredQuality = preferredQuality).firstOrNull()
                        )
                    }
                }
            }
            try {
                raceResult.await()
            } finally {
                watcherA.cancel()
                watcherB.cancel()
                watcherC.cancel()
            }
        }
    } finally {
        resolverJob.cancel()
        synchronized(probeJobs) { probeJobs.forEach { it.cancel() } }
    }

    var realDirectAll = latest.sources
        .filter(::isRealDirectHttp)
        .distinctBy { it.url.trim().lowercase() }
        .map { probeCache[it.url.trim()] ?: it }

    if (verifiedWinner == null && realDirectAll.any { it.isReachable == null } && realDirectAll.none { it.isReachable == true }) {
        val remainingUnprobed = rankAutoplaySources(
            realDirectAll.filter { it.isReachable == null },
            preferHindi = false,
            preferredQuality = preferredQuality
        ).take(6)
        if (remainingUnprobed.isNotEmpty()) {
            val secondChance = withTimeoutOrNull(900L) {
                probeTopAutoplayCandidates(
                    candidates = remainingUnprobed,
                    preferredQuality = preferredQuality,
                    isMovieTarget = isMovie,
                    isAnimeTarget = isAnimeTarget
                )
            }.orEmpty()
            secondChance.forEach { p ->
                if (p.isReachable != null) probeCache[p.url.trim()] = p
            }
            realDirectAll = latest.sources
                .filter(::isRealDirectHttp)
                .distinctBy { it.url.trim().lowercase() }
                .map { probeCache[it.url.trim()] ?: it }
        }
    }

    val nonP2pFallbackPool = latest.sources
        .filter {
            !isBlockedTubeSource(it) &&
                AvoRepository.isAllowedStreamLanguage(it, isAnimeTarget, target.item.originalLanguage) &&
                !isP2pSource(it) &&
                it.isDirectPlayable
        }
        .distinctBy { it.url.trim().lowercase() }

    val p2pFallbackPool = latest.sources
        .filter {
            !isBlockedTubeSource(it) &&
                AvoRepository.isAllowedStreamLanguage(it, isAnimeTarget, target.item.originalLanguage) &&
                isP2pSource(it)
        }
        .distinctBy { it.url.trim().lowercase() }

    val candidatePool = when {
        realDirectAll.isNotEmpty() -> realDirectAll
        nonP2pFallbackPool.isNotEmpty() -> nonP2pFallbackPool
        else -> p2pFallbackPool
    }
    if (candidatePool.isEmpty()) return@coroutineScope null

    val ordered = rankAutoplaySources(candidatePool, preferHindi = false, preferredQuality = preferredQuality)
        .filter { it.isReachable != false }
        .ifEmpty { rankAutoplaySources(candidatePool, preferHindi = false, preferredQuality = preferredQuality) }

    val selected = verifiedWinner
        ?: ordered.firstOrNull { it.isReachable == true }
        ?: ordered.firstOrNull { it.isReachable != false }
        ?: ordered.firstOrNull()
        ?: return@coroutineScope null
    AutoplayStreamSelection(selected, ordered, latest.subtitles)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerPickerSheet(
    target: ServerPickerTarget,
    repository: AvoRepository,
    preferredQuality: String,
    onSelectStream: (StreamSource, List<StreamSource>, List<SubtitleTrack>) -> Unit,
    onDownloadStream: (StreamSource, List<StreamSource>) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sources by remember(target) { mutableStateOf<List<StreamSource>>(emptyList()) }
    var subtitles by remember(target) { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var isFastLoading by remember(target) { mutableStateOf(true) }
    var isFullScanning by remember(target) { mutableStateOf(true) }
    var isBenchmarking by remember(target) { mutableStateOf(false) }
    var selectedLanguage by remember(target) { mutableStateOf("All") }
    var activeTypeFilter by remember(target) { mutableStateOf("All") }
    var activeQualityFilter by remember(target) { mutableStateOf("All") }
    var hideDeadServers by remember(target) { mutableStateOf(true) }
    var refreshSeed by remember(target) { mutableIntStateOf(0) }

    LaunchedEffect(target, refreshSeed) {
        val forceRefresh = refreshSeed > 0
        isFastLoading = sources.isEmpty() || forceRefresh
        isFullScanning = true
        isBenchmarking = false
        if (forceRefresh) {
            sources = emptyList()
            subtitles = emptyList()
        }
        val isAnimeSheetTarget = AvoRepository.isLikelyAnimeTarget(
            target.item.genreIds,
            target.item.originalLanguage,
            target.item.title
        )
        var prewarmedTop = false
        try {
            repository.resolveStreamsProgressive(target, forceRefresh = forceRefresh).collect { batch ->
                val filteredBatch = batch.sources.filter {
                    AvoRepository.isAllowedStreamLanguage(it, isAnimeSheetTarget, target.item.originalLanguage)
                }
                if (filteredBatch.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                    val sorted = sortSourcesLikeWebsite(filteredBatch, target.item.title, selectedLanguage, preferredQuality)
                    sources = sorted
                    subtitles = batch.subtitles
                    isFastLoading = false
                    if (!prewarmedTop && sorted.isNotEmpty()) {
                        prewarmedTop = true
                        sorted.filter { !it.isP2P && !it.url.startsWith("inbuilt-torrent://", true) && !it.url.contains("/api/torrent/stream", true) }
                            .take(1)
                            .forEach { StreamingPlaybackCacheManager.prebufferHeadAsync(it.url, it.headers) }
                    }
                }
            }
        } catch (_: Exception) {
        }
        isFastLoading = false
        isFullScanning = false
        val needsBenchmark = sources.filter {
            !it.isP2P && !it.url.startsWith("inbuilt-torrent://", true) && !it.url.contains("/api/torrent/stream", true) && it.url.startsWith("http", true)
        }.take(6).any { it.isReachable == null }
        if (sources.isNotEmpty() && needsBenchmark) {
            isBenchmarking = true
            val probed = sortSourcesLikeWebsite(benchmarkServerSources(sources), target.item.title, selectedLanguage, preferredQuality)
            sources = probed
            probed.filter { it.isReachable == true && !it.isP2P }.take(1).forEach {
                StreamingPlaybackCacheManager.prebufferHeadAsync(it.url, it.headers)
            }
            isBenchmarking = false
        }
    }

    val languageCounts = remember(sources) {
        val counts = linkedMapOf<String, Int>()
        val tags = listOf("Hindi", "Bengali", "English", "Dual Audio")
        tags.forEach { tag ->
            val count = sources.count { source ->
                if (tag == "Dual Audio") {
                    (source.audioLanguage.contains("dual", true) || source.audioLanguage.contains("/", true) || source.label.contains("dual", true)) &&
                        (websiteLanguageTags(source.audioLanguage + " " + source.label).contains("Hindi") ||
                            websiteLanguageTags(source.audioLanguage + " " + source.label).contains("Bengali"))
                } else {
                    websiteLanguageTags(source.audioLanguage + " " + source.label).contains(tag)
                }
            }
            if (count > 0) counts[tag] = count
        }
        counts
    }
    val deadOrBrokenCount = remember(sources) {
        sources.count { src ->
            src.isReachable == false || (!isP2pSource(src) && StreamAcceleratorEngine.isHostPersistentlyUnhealthy(src.url))
        }
    }
    val filteredSources = remember(sources, selectedLanguage, activeTypeFilter, activeQualityFilter, preferredQuality, hideDeadServers) {
        sources.filter { src ->
            val isDeadOrUnhealthy = src.isReachable == false ||
                (!isP2pSource(src) && StreamAcceleratorEngine.isHostPersistentlyUnhealthy(src.url))
            val healthOk = !hideDeadServers || !isDeadOrUnhealthy || activeTypeFilter == "P2P"
            val langOk = when (selectedLanguage) {
                "All" -> true
                "Dual Audio" -> (src.audioLanguage.contains("dual", true) || src.audioLanguage.contains("/", true) || src.label.contains("dual", true)) &&
                    (websiteLanguageTags(src.audioLanguage + " " + src.label).contains("Hindi") ||
                        websiteLanguageTags(src.audioLanguage + " " + src.label).contains("Bengali"))
                else -> websiteLanguageTags(src.audioLanguage + " " + src.label).contains(selectedLanguage)
            }
            val type = websiteSourceType(src)
            val typeOk = when (activeTypeFilter) {
                "All" -> true
                "Verified" -> src.isVerified && src.isDirectPlayable && type != "P2P"
                else -> type == activeTypeFilter
            }
            val q = src.quality.uppercase()
            val qualityOk = when (activeQualityFilter) {
                "4K" -> q.contains("4K") || q.contains("2160")
                "1080p" -> q.contains("1080") || q.contains("FHD")
                "720p" -> q.contains("720")
                "480p" -> q.contains("480") || q.contains("SD")
                else -> true
            }
            healthOk && langOk && typeOk && qualityOk
        }.let { sortSourcesLikeWebsite(it, target.item.title, selectedLanguage, preferredQuality) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A0D16),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Website-Style Header with Poster + SELECT AUDIO & QUALITY Badge + Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val serverBase = remember(repository) { repository.baseUrl() }
                Box(
                    modifier = Modifier
                        .width(50.dp)
                        .height(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF151B2B))
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(10.dp))
                ) {
                    ResilientTmdbImage(
                        primaryPath = target.item.posterPath,
                        secondaryPath = target.item.backdropPath,
                        size = "w185",
                        serverBaseUrl = serverBase,
                        contentDescription = target.item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "SELECT AUDIO & QUALITY",
                        color = AvoColors.Emerald,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = target.item.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subLabel = if (target.item.mediaType == MediaType.TV) {
                        buildString {
                            append("Season ${target.seasonNumber ?: 1} · Episode ${target.episodeNumber ?: 1}")
                            if (!target.episodeTitle.isNullOrBlank()) append(" — ${target.episodeTitle}")
                        }
                    } else {
                        "${target.item.releaseDate.take(4).ifBlank { "Movie" }} · Tap any server to play"
                    }
                    Text(
                        text = subLabel,
                        color = AvoColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { refreshSeed++ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                }
            }

            // Dynamic Audio Language Filter Pills
            if (languageCounts.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    item(key = "lang-all") {
                        val active = selectedLanguage == "All"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Color(0xFF2563EB) else AvoColors.TileDark)
                                .border(1.dp, if (active) Color(0xFF60A5FA) else AvoColors.GlassBorder, RoundedCornerShape(50))
                                .clickable { selectedLanguage = "All" }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("All Audio (${sources.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    items(languageCounts.entries.toList(), key = { "lang-${it.key}" }) { (lang, count) ->
                        val active = selectedLanguage == lang
                        val displayLabel = if (lang == "Dual Audio") "Dual (Hi+/Bn+)" else lang
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Color(0xFF2563EB) else AvoColors.TileDark)
                                .border(1.dp, if (active) Color(0xFF60A5FA) else AvoColors.GlassBorder, RoundedCornerShape(50))
                                .clickable { selectedLanguage = lang }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("$displayLabel ($count)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("All", "Direct", "Nuvio", "Stremio", "YouTube", "CloudStream", "P2P", "Verified")) { filter ->
                    val active = activeTypeFilter == filter
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (active) Color.White else AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(10.dp)).clickable { activeTypeFilter = filter }
                        .padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(filter, color = if (active) Color(0xFF020617) else Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("All", "4K", "1080p", "720p", "480p")) { filter ->
                    val active = activeQualityFilter == filter
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (active) Color(0xFF2563EB) else AvoColors.TileDark)
                        .border(1.dp, if (active) Color(0xFF60A5FA) else AvoColors.GlassBorder, RoundedCornerShape(10.dp))
                        .clickable { activeQualityFilter = filter }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(filter, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Scan Progress & Subtitles Indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isFastLoading || isFullScanning || isBenchmarking) {
                        Material3ExpressiveLoader(
                            size = 18.dp,
                            color = accent
                        )
                        Text(
                            text = when {
                                sources.isEmpty() -> "Finding Hindi, Bengali & English streams..."
                                isBenchmarking -> "Checking top server speeds..."
                                else -> "Adding remaining providers..."
                            },
                            color = AvoColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    } else {
                        Text(
                            text = "${filteredSources.size} server${if (filteredSources.size == 1) "" else "s"} ready",
                            color = AvoColors.Emerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (deadOrBrokenCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (hideDeadServers) Color(0xFF1F2937) else Color(0xFF7F1D1D).copy(alpha = 0.45f))
                                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(8.dp))
                                .clickable { hideDeadServers = !hideDeadServers }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (hideDeadServers) "Show $deadOrBrokenCount dead" else "Hide dead ($deadOrBrokenCount)",
                                color = Color(0xFFCBD5E1),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (subtitles.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Subtitles, null, tint = AvoColors.TextSecondary, modifier = Modifier.size(14.dp))
                            Text(
                                text = "${subtitles.size} subs",
                                color = AvoColors.TextSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }

            // Server List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                if (isFastLoading && sources.isEmpty()) {
                    item(key = "m3FastLoader") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Material3ExpressiveLoader(size = 42.dp, color = accent)
                            Text(
                                text = "Finding fastest streams...",
                                color = AvoColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    items(3) {
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(72.dp))
                    }
                } else if (filteredSources.isEmpty() && !isFullScanning) {
                    item(key = "noServers") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(AvoColors.TileDark)
                                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No matching streams found right now.",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Check Settings -> Providers to ensure Hindi, Bengali & English providers are enabled.",
                                color = AvoColors.TextSecondary,
                                fontSize = 12.sp
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accent)
                                    .clickable {
                                        selectedLanguage = "All"
                                        activeTypeFilter = "All"
                                        activeQualityFilter = "All"
                                        refreshSeed++
                                    }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Text("Retry All Providers", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    itemsIndexed(filteredSources, key = { idx, it -> "${it.id}-${it.url}-${it.audioLanguage}-$idx" }) { idx, src ->
                        ServerSourceCard(
                            source = src,
                            index = idx,
                            onClick = { onSelectStream(src, sources, subtitles) },
                            onDownload = { onDownloadStream(src, sources) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSourceCard(
    source: StreamSource,
    index: Int = 0,
    onClick: () -> Unit,
    onDownload: () -> Unit = {}
) {
    val accent = LocalAccentColor.current
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.975f)
    val isP2P = source.isP2P || source.url.startsWith("inbuilt-torrent://", true) || source.url.contains("/api/torrent/stream", true)
    val providerDisplayName = if (isPlavioHdSource(source)) "PALVIO HD" else source.providerName
    val qColor = when {
        source.quality.contains("4K", true) || source.quality.contains("2160", true) -> Color(0xFFF59E0B)
        source.quality.contains("1080", true) -> AvoColors.Emerald
        else -> Color(0xFF38BDF8)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(tapMod)
            .clip(RoundedCornerShape(15.dp))
            .background(AvoColors.TileDark)
            .border(
                1.dp,
                if (isP2P) Color(0x458B5CF6) else AvoColors.GlassBorder,
                RoundedCornerShape(15.dp)
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(qColor.copy(alpha = 0.16f))
                .border(1.dp, qColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = source.quality.uppercase().take(6),
                color = qColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }

        androidx.compose.material3.IconButton(
            onClick = onDownload,
            modifier = Modifier.size(38.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudDownload,
                contentDescription = "Download for offline viewing",
                tint = if (source.isP2P || source.format.equals("hls", true) || source.url.contains(".m3u8", true)) {
                    AvoColors.TextMuted
                } else AvoColors.Emerald
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = source.label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (source.isVerified) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Verified",
                        tint = AvoColors.Emerald,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Instant Direct vs P2P Torrent Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (isP2P) Color(0x288B5CF6) else Color(0x2210B981))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isP2P) Icons.Rounded.CloudDownload else Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = if (isP2P) Color(0xFFC4B5FD) else AvoColors.Emerald,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = if (isP2P) "P2P" else source.format.uppercase(),
                        color = if (isP2P) Color(0xFFC4B5FD) else AvoColors.Emerald,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Text(
                    text = providerDisplayName,
                    color = AvoColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (source.audioLanguage.isNotBlank() && source.audioLanguage != "Original") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Rounded.Language, null, tint = Color(0xFF93C5FD), modifier = Modifier.size(11.dp))
                        Text(source.audioLanguage, color = Color(0xFF93C5FD), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if ((source.seeders ?: 0) > 0) {
                    Text("${source.seeders} seeds", color = Color(0xFF86EFAC), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
                if (!source.sizeLabel.isNullOrBlank()) {
                    Text(source.sizeLabel, color = AvoColors.TextMuted, fontSize = 10.sp)
                }
                if (source.isReachable == true) {
                    Text("RESP ${source.responseMs ?: source.pingMs ?: "—"} ms", color = Color(0xFF86EFAC), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if ((source.speedKbps ?: 0L) >= 1024L) "${"%.1f".format(java.util.Locale.US, (source.speedKbps ?: 0L) / 1024f)} MB/s"
                        else "${source.speedKbps ?: 0L} KB/s",
                        color = Color(0xFF93C5FD),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else if (source.isReachable == false) {
                    Text("UNREACHABLE", color = Color(0xFFFCA5A5), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (source.isReachable == true) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(
                        text = "CONNECT " + (source.connectMs?.let { it.toString() + " ms" } ?: "reused / n/a"),
                        color = Color(0xFFC4B5FD),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "PING " + (source.pingMs?.toString() ?: "—") + " ms",
                        color = AvoColors.TextMuted,
                        fontSize = 9.sp
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.PlayArrow, "Play Stream", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}


