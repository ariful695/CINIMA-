package com.ariful.euthopiar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.wrapContentHeight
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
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

/** Benchmarks top direct HTTP sources using a single shared OkHttpClient; leaves overflow neutral. */
private suspend fun benchmarkServerSources(sources: List<StreamSource>): List<StreamSource> = coroutineScope {
    val probeIndices = sources.mapIndexedNotNull { idx, source ->
        val clean = source.url.trim()
        if (!isP2pSource(source) && (clean.startsWith("https://", true) || clean.startsWith("http://", true))) idx else null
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

private val PLAVIO_SOURCE_REGEX = Regex("(?:plavio|palvio)(?:[\\s._-]*hd)?|(?:plavio|palvio)\\.site", RegexOption.IGNORE_CASE)
private val LANG_HINDI_REGEX = Regex("(?<![a-z0-9])(hindi|hin|hi|bolly|bollywood|hindustani)(?![a-z0-9])|\\[hin(?:di)?\\]|\\(hin(?:di)?\\)|hin[\\s._+-]+eng|eng[\\s._+-]+hin|🇮🇳", RegexOption.IGNORE_CASE)
private val LANG_BENGALI_REGEX = Regex("(?<![a-z0-9])(bengali|bangla|ben|bdix)(?![a-z0-9])|🇧🇩", RegexOption.IGNORE_CASE)
private val LANG_ENGLISH_REGEX = Regex("(?<![a-z0-9])(english|eng)(?![a-z0-9])|🇬🇧|🇺🇸", RegexOption.IGNORE_CASE)
private val SIZE_LABEL_REGEX = Regex("(\\d+(?:\\.\\d+)?)\\s*(gb|gib|mb|mib|tb|tib)", RegexOption.IGNORE_CASE)
private val DISGUISED_HLS_REGEX = Regex("/(?:master|playlist)\\.txt(?:\\?|$|&)", RegexOption.IGNORE_CASE)
private val NON_ALNUM_SPACE_REGEX = Regex("[^a-z0-9\\s]")
private val WHITESPACE_SPLIT_REGEX = Regex("\\s+")

private fun isPlavioHdSource(source: StreamSource): Boolean {
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.url}"
    return PLAVIO_SOURCE_REGEX.containsMatchIn(hay)
}
private fun websiteLanguageTags(raw: String): Set<String> {
    val value = raw.lowercase()
    val tags = linkedSetOf<String>()
    if (LANG_HINDI_REGEX.containsMatchIn(value)) tags.add("Hindi")
    if (LANG_BENGALI_REGEX.containsMatchIn(value)) tags.add("Bengali")
    if (LANG_ENGLISH_REGEX.containsMatchIn(value)) tags.add("English")
    return if (tags.isNotEmpty()) tags else setOf(raw.trim().ifBlank { "Original" })
}
private fun websiteQualityRank(value: String): Int {
    val q = value.uppercase()
    return when { q.contains("4K") || q.contains("2160") -> 4; q.contains("1080") || q.contains("FHD") -> 3; q.contains("720") -> 2; q.contains("480") || q.contains("360") -> 1; else -> 2 }
}
private fun websiteSourceType(source: StreamSource): String {
    if (source.id.startsWith("yt-", true) || source.url.startsWith("stremio-lazy://yt|", true) || source.providerName.contains("(YouTube)", true)) return "YouTube"
    if (source.id.startsWith("cs-", true)) return "CloudStream"
    if (source.id.startsWith("nuvio-", true)) return "Nuvio"
    if (source.id.startsWith("stremio-", true)) return "Stremio"
    return if (!source.url.contains("remux=1", true) && !source.format.equals("embed", true) && !source.format.equals("youtube", true)) "Direct" else "Other"
}
private fun parseSizeGb(sizeLabel: String?): Double? {
    val raw = sizeLabel?.trim().orEmpty()
    if (raw.isBlank()) return null
    val match = SIZE_LABEL_REGEX.find(raw) ?: return null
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
        DISGUISED_HLS_REGEX.containsMatchIn(lowUrl) ||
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
private fun isFastDirectShowcaseSource(source: StreamSource): Boolean {
    if (isP2pSource(source) || !source.isDirectPlayable) return false
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.note.orEmpty()} ${source.url}".lowercase()
    if (hay.contains("stravo") || hay.contains("hyper.stravo") || source.id.contains("hyper", true) || hay.contains("hakunaymatata")) return false
    if (source.format.equals("youtube", true) || source.id.startsWith("yt-", true)) return false
    return isPlavioHdSource(source) ||
        hay.contains("cncverse") ||
        hay.contains("cinezo") ||
        hay.contains("netmirror") ||
        hay.contains("net mirror") ||
        hay.contains("net77") ||
        hay.contains("net11") ||
        hay.contains("7clouds") ||
        hay.contains("7cloud") ||
        hay.contains("7 clouds") ||
        hay.contains("sevenclouds") ||
        hay.contains("4khdhub") ||
        hay.contains("hdhub") ||
        hay.contains("movies4u") ||
        hay.contains("moviesdrive") ||
        hay.contains("uhdmovies") ||
        hay.contains("vegamovies") ||
        hay.contains("desiflix") ||
        hay.contains("castle") ||
        hay.contains("raghav")
}

private fun isPriorityDirectSource(source: StreamSource): Boolean {
    if (isP2pSource(source)) return false
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.note.orEmpty()} ${source.url}".lowercase()
    if (hay.contains("stravo") || hay.contains("hyper.stravo") || source.id.contains("hyper", true)) return false
    return isFastDirectShowcaseSource(source) ||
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
    val remux = source.url.contains("remux=1", true)
    val hls = source.format.equals("hls", true) || source.url.contains(".m3u8", true)
    val directMp4 = isDirectMp4Source(source)
    val isShowcase = isFastDirectShowcaseSource(source)
    val isPriority = isPriorityDirectSource(source)
    var score = 0
    if (isShowcase) score += if (remux) 320 else 750
    if (isPlavioHdSource(source)) score += if (remux) 120 else 280
    if (isPriority) score += 420
    if (source.isVerified) score += 500
    if (source.isDirectPlayable) score += 480
    if (directMp4) score += 440
    else if (hls) score += 260
    if (remux) score -= 240
    if (!source.isDirectPlayable) score -= 350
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
    val words = targetTitle.lowercase().replace(NON_ALNUM_SPACE_REGEX, " ").split(WHITESPACE_SPLIT_REGEX).filter { it.length >= 3 }
    if (words.isNotEmpty() && words.all { source.label.lowercase().contains(it) }) score += 120
    if (prefQ.isNotBlank() && prefQ != "auto") {
        score += websiteQualityRank(source.quality) * 20
    }
    return score
}

private fun isP2pSource(source: StreamSource): Boolean =
    source.isP2P ||
        source.url.startsWith("inbuilt-torrent://", ignoreCase = true) ||
        source.url.startsWith("magnet:", ignoreCase = true) ||
        source.url.contains("/api/torrent/stream", ignoreCase = true) ||
        source.url.substringBefore('?').endsWith(".torrent", ignoreCase = true)

private fun autoplayTier(source: StreamSource): Int {
    if (isP2pSource(source)) return 7
    if (source.url.startsWith("stremio-lazy://yt|", true) || source.format.equals("youtube", true)) return 6 // YouTube strictly last
    val hay = "${source.providerName} ${source.id} ${source.url}".lowercase()
    val isStravoOrMoviebox = hay.contains("stravo") || hay.contains("hyper") || hay.contains("hakunaymatata")
    val isShowcase = isFastDirectShowcaseSource(source)
    val directMp4 = isDirectMp4Source(source)
    val isFastDirect = isPriorityDirectSource(source)
    val isRemux = source.url.contains("remux=1", ignoreCase = true)
    return when {
        isStravoOrMoviebox -> 4 // Demoted out of first-tier to late fallback behind all real direct providers
        isShowcase && !isRemux -> 0 // PALVIO, cncverse, cinezo, net mirror, 7 clouds, 4khdhub always at the very top
        (directMp4 || isFastDirect) && !isRemux -> 1 // Fastest direct MP4 or HLS CDN
        source.isDirectPlayable && !isRemux -> 2 // Other direct HTTP playable stream
        !isRemux -> 3
        else -> 4 // Proxy remux fallback
    }
}

private fun sortSourcesLikeWebsite(
    list: List<StreamSource>,
    title: String,
    language: String,
    preferredQuality: String = "Auto"
): List<StreamSource> =
    list.filterNot(::isP2pSource).sortedWith(
        compareBy<StreamSource> { autoplayTier(it) }
            .thenBy {
                when (it.isReachable) {
                    true -> 0
                    null -> 1
                    false -> 2
                }
            }
            .thenBy { if (isFastDirectShowcaseSource(it)) 0 else 1 }
            .thenBy { it.responseMs ?: it.pingMs ?: Long.MAX_VALUE } // Lowest exact measured latency wins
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
    val disguisedHls = DISGUISED_HLS_REGEX.containsMatchIn(lowUrl) ||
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
    if (!isP2pSource(primary) && primary.url.startsWith("http", true)) {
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
 * Resolves fastest direct stream cleanly with strict priority and in-flight/cache reuse:
 * 1) PALVIO HD, cncverse, cinezo, net mirror, 7 clouds & Direct MP4
 * 2) Other direct providers (fast multi-threaded probe)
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

    val directFallbackPool = latest.sources
        .filter {
            !isBlockedTubeSource(it) &&
                AvoRepository.isAllowedStreamLanguage(it, isAnimeTarget, target.item.originalLanguage) &&
                !isP2pSource(it) &&
                it.isDirectPlayable
        }
        .distinctBy { it.url.trim().lowercase() }

    val candidatePool = realDirectAll.ifEmpty { directFallbackPool }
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
    var preloadedRefreshTick by remember(target) { mutableIntStateOf(0) }
    val multiPartPrewarmed = remember(target, refreshSeed) { ConcurrentHashMap.newKeySet<String>() }

    LaunchedEffect(target, refreshSeed) {
        val forceRefresh = refreshSeed > 0
        StreamingPlaybackCacheManager.warmCacheAsync(context)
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
        val probedByUrl = ConcurrentHashMap<String, StreamSource>()
        val probedOrInFlight = ConcurrentHashMap.newKeySet<String>()

        fun triggerTopMultiPartWarmup(candidateList: List<StreamSource>, maxTargets: Int = 2) {
            candidateList.asSequence()
                .filter {
                    !isP2pSource(it) &&
                        it.url.startsWith("http", true) &&
                        !it.url.startsWith("stremio-lazy://", true) &&
                        it.isReachable != false &&
                        !PlayerPlaybackNetworking.isStreamUrlLikelyExpired(it.url)
                }
                .take(maxTargets)
                .forEach { topSrc ->
                    val key = topSrc.url.trim()
                    if (multiPartPrewarmed.add(key)) {
                        StreamingPlaybackCacheManager.prebufferFastDirectMultiPartAsync(
                            context = context,
                            rawUrl = topSrc.url,
                            headers = topSrc.headers,
                            isHeavyHint = StreamAcceleratorEngine.isHeavyLink(topSrc),
                            onComplete = { ok ->
                                if (ok) preloadedRefreshTick++
                            }
                        )
                    }
                }
        }

        fun mergeAndSort(rawList: List<StreamSource>): List<StreamSource> {
            val merged = rawList.filterNot(::isP2pSource)
                .distinctBy { "${it.url.trim().lowercase()}::${it.audioLanguage}" }
                .map { src -> probedByUrl[src.url.trim()] ?: src }
            return sortSourcesLikeWebsite(merged, target.item.title, selectedLanguage, preferredQuality)
        }

        val latestRawRef = AtomicReference<List<StreamSource>>(emptyList())
        val sortFlushSignal = Channel<Unit>(Channel.CONFLATED)
        val firstBatchPublished = AtomicBoolean(false)

        try {
            coroutineScope {
                val processorJob = launch(Dispatchers.Default) {
                    var lastFlushAt = 0L
                    for (_sig in sortFlushSignal) {
                        val isFirst = !firstBatchPublished.get()
                        if (!isFirst) {
                            val sinceLast = System.currentTimeMillis() - lastFlushAt
                            if (sinceLast < 110L) {
                                kotlinx.coroutines.delay(110L - sinceLast)
                            }
                            while (sortFlushSignal.tryReceive().isSuccess) {
                                // Drain coalesced notifications so heavy sort runs once per window
                            }
                        }
                        val snapshot = latestRawRef.get()
                        if (snapshot.isEmpty()) continue
                        val sorted = mergeAndSort(snapshot)
                        lastFlushAt = System.currentTimeMillis()
                        firstBatchPublished.set(true)
                        withContext(Dispatchers.Main) {
                            sources = sorted
                            isFastLoading = false
                        }
                        triggerTopMultiPartWarmup(
                            sorted.filter { it.isReachable == true }.ifEmpty { sorted },
                            maxTargets = 2
                        )
                        val toProbeNow = sorted.filter {
                            it.url.startsWith("http", true) &&
                                !it.url.startsWith("stremio-lazy://", true) &&
                                it.isReachable == null &&
                                probedOrInFlight.add(it.url.trim())
                        }.take(6)
                        if (toProbeNow.isNotEmpty()) {
                            launch(Dispatchers.IO) {
                                withContext(Dispatchers.Main) { isBenchmarking = true }
                                try {
                                    val probed = benchmarkServerSources(toProbeNow)
                                    probed.forEach { p ->
                                        probedByUrl[p.url.trim()] = p
                                    }
                                    sortFlushSignal.trySend(Unit)
                                } finally {
                                    withContext(Dispatchers.Main) { isBenchmarking = false }
                                }
                            }
                        }
                    }
                }

                repository.resolveStreamsProgressive(target, forceRefresh = forceRefresh).collect { batch ->
                    val filteredBatch = batch.sources.filter {
                        !isP2pSource(it) &&
                            AvoRepository.isAllowedStreamLanguage(it, isAnimeSheetTarget, target.item.originalLanguage)
                    }
                    if (filteredBatch.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                        if (filteredBatch.isNotEmpty()) {
                            latestRawRef.set(filteredBatch)
                            isFastLoading = false
                            sortFlushSignal.trySend(Unit)
                        }
                        if (batch.subtitles.isNotEmpty()) {
                            subtitles = batch.subtitles
                        }
                    }
                }
                sortFlushSignal.close()
                processorJob.join()
            }
        } catch (_: Exception) {
        } finally {
            sortFlushSignal.close()
        }
        isFastLoading = false
        isFullScanning = false
        val remainingUnprobed = sources.filter {
            it.url.startsWith("http", true) &&
                !it.url.startsWith("stremio-lazy://", true) &&
                it.isReachable == null &&
                probedOrInFlight.add(it.url.trim())
        }.take(6)
        if (remainingUnprobed.isNotEmpty()) {
            isBenchmarking = true
            val probed = benchmarkServerSources(remainingUnprobed)
            probed.forEach { p -> probedByUrl[p.url.trim()] = p }
            isBenchmarking = false
        }
        val finalRaw = latestRawRef.get().ifEmpty { sources }
        if (finalRaw.isNotEmpty() && (remainingUnprobed.isNotEmpty() || probedByUrl.isNotEmpty())) {
            val mergedFinal = withContext(Dispatchers.Default) {
                mergeAndSort(finalRaw)
            }
            sources = mergedFinal
            triggerTopMultiPartWarmup(
                mergedFinal.filter { it.isReachable == true }.ifEmpty { mergedFinal },
                maxTargets = 2
            )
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
        sources.count { src -> src.isReachable == false }
    }
    val filteredSources = remember(sources, selectedLanguage, activeTypeFilter, activeQualityFilter, preferredQuality, hideDeadServers) {
        val matchingCriteria = sources.filter { src ->
            if (isP2pSource(src)) return@filter false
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
                "Fast Direct" -> isFastDirectShowcaseSource(src) || isDirectMp4Source(src) || type == "Direct"
                "Verified" -> src.isVerified && src.isDirectPlayable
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
            langOk && typeOk && qualityOk
        }.distinctBy { "${it.url.trim().lowercase()}::${it.audioLanguage}" }
        val healthFiltered = if (hideDeadServers) {
            val liveOnly = matchingCriteria.filter { it.isReachable != false }
            liveOnly.ifEmpty { matchingCriteria }
        } else {
            matchingCriteria
        }
        if (selectedLanguage == "All") healthFiltered
        else sortSourcesLikeWebsite(healthFiltered, target.item.title, selectedLanguage, preferredQuality)
    }

    val emeraldCta = Color(0xFF10B981)
    val emeraldTextDark = Color(0xFF03150E)
    val emeraldTintBg = Color(0xFF112C24)
    val emeraldTintBorder = Color(0xFF34D399)
    val emeraldTintText = Color(0xFF6EE7B7)
    val pillInactiveBg = Color(0xFF141A26)
    val pillInactiveBorder = Color(0x26FFFFFF)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A0E17),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Obsidian Header with Poster + Eyebrow + Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val serverBase = remember(repository) { repository.baseUrl() }
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(pillInactiveBg)
                        .border(1.dp, pillInactiveBorder, RoundedCornerShape(10.dp))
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
                        color = emeraldTintBorder,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = target.item.title,
                        color = Color(0xFFF8FAFC),
                        fontSize = 16.5.sp,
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
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(pillInactiveBg)
                            .border(1.dp, pillInactiveBorder, CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color(0xFFE2E8F0), modifier = Modifier.size(16.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(pillInactiveBg)
                            .border(1.dp, pillInactiveBorder, CircleShape)
                            .clickable { refreshSeed++ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = Color(0xFFE2E8F0), modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Row 1: Dynamic Audio Language Filter Pills (Primary Emerald Active)
            if (languageCounts.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    item(key = "lang-all") {
                        val active = selectedLanguage == "All"
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (active) emeraldCta else pillInactiveBg)
                                .border(1.dp, if (active) emeraldTintBorder else pillInactiveBorder, RoundedCornerShape(50))
                                .clickable { selectedLanguage = "All" }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "All Audio (${sources.size})",
                                color = if (active) emeraldTextDark else Color(0xFFCBD5E1),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    items(languageCounts.entries.toList(), key = { "lang-${it.key}" }) { (lang, count) ->
                        val active = selectedLanguage == lang
                        val displayLabel = if (lang == "Dual Audio") "Dual (Hi+/Bn+)" else lang
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (active) emeraldCta else pillInactiveBg)
                                .border(1.dp, if (active) emeraldTintBorder else pillInactiveBorder, RoundedCornerShape(50))
                                .clickable { selectedLanguage = lang }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$displayLabel ($count)",
                                color = if (active) emeraldTextDark else Color(0xFFCBD5E1),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Row 2: Source Engine Filter Pills (Unified Obsidian-Emerald Tint)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("All", "Fast Direct", "Nuvio", "Stremio", "CloudStream", "Verified")) { filter ->
                    val active = activeTypeFilter == filter
                    Box(
                        modifier = Modifier
                            .height(29.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) emeraldTintBg else pillInactiveBg)
                            .border(1.dp, if (active) emeraldTintBorder else pillInactiveBorder, RoundedCornerShape(50))
                            .clickable { activeTypeFilter = filter }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = filter,
                            color = if (active) emeraldTintText else Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Row 3: Quality Filter Pills (Unified Obsidian-Emerald Tint)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("All", "4K", "1080p", "720p", "480p")) { filter ->
                    val active = activeQualityFilter == filter
                    Box(
                        modifier = Modifier
                            .height(29.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) emeraldTintBg else pillInactiveBg)
                            .border(1.dp, if (active) emeraldTintBorder else pillInactiveBorder, RoundedCornerShape(50))
                            .clickable { activeQualityFilter = filter }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = filter,
                            color = if (active) emeraldTintText else Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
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
                            size = 17.dp,
                            color = emeraldCta
                        )
                        Text(
                            text = when {
                                sources.isEmpty() -> "Finding fast direct streams..."
                                isBenchmarking -> "Checking & preloading top servers..."
                                else -> "Adding remaining providers..."
                            },
                            color = Color(0xFF94A3B8),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "${filteredSources.size} server${if (filteredSources.size == 1) "" else "s"} ready",
                            color = emeraldTintBorder,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (deadOrBrokenCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (hideDeadServers) pillInactiveBg else Color(0x557F1D1D))
                                .border(1.dp, pillInactiveBorder, RoundedCornerShape(50))
                                .clickable { hideDeadServers = !hideDeadServers }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (hideDeadServers) "Show $deadOrBrokenCount offline" else "Hide offline ($deadOrBrokenCount)",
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
                            Icon(Icons.Rounded.Subtitles, null, tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                            Text(
                                text = "${subtitles.size} subs",
                                color = Color(0xFF94A3B8),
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
                    .heightIn(min = 180.dp, max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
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
                            Material3ExpressiveLoader(size = 40.dp, color = emeraldCta)
                            Text(
                                text = "Finding fastest direct streams...",
                                color = Color(0xFF94A3B8),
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
                                .background(pillInactiveBg)
                                .border(1.dp, pillInactiveBorder, RoundedCornerShape(16.dp))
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
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(emeraldCta)
                                    .clickable {
                                        selectedLanguage = "All"
                                        activeTypeFilter = "All"
                                        activeQualityFilter = "All"
                                        refreshSeed++
                                    }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Text("Retry All Providers", color = emeraldTextDark, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                } else {
                    itemsIndexed(filteredSources, key = { _, it -> "${it.url.trim().lowercase()}::${it.audioLanguage}::${it.id}" }) { idx, src ->
                        ServerSourceCard(
                            source = src,
                            index = idx,
                            preloadedTick = preloadedRefreshTick,
                            onClick = {
                                if (!isP2pSource(src) && src.url.startsWith("http", true) && !src.url.startsWith("stremio-lazy://", true)) {
                                    StreamingPlaybackCacheManager.prebufferFastDirectMultiPartAsync(
                                        context = context,
                                        rawUrl = src.url,
                                        headers = src.headers,
                                        isHeavyHint = StreamAcceleratorEngine.isHeavyLink(src),
                                        allowDuringPlayback = true
                                    )
                                }
                                onSelectStream(src, sources, subtitles)
                            },
                            onDownload = { onDownloadStream(src, sources) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerSourceCard(
    source: StreamSource,
    index: Int = 0,
    preloadedTick: Int = 0,
    onClick: () -> Unit,
    onDownload: () -> Unit = {}
) {
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f)
    val providerDisplayName = remember(source.providerName, source.id, source.label, source.url) {
        if (isPlavioHdSource(source)) "PALVIO HD" else source.providerName.ifBlank { "Direct" }
    }
    val isFastShowcase = isFastDirectShowcaseSource(source)
    val isPartCached = remember(source.url, preloadedTick) {
        StreamingPlaybackCacheManager.hasPreloadedParts(source.url)
    }
    val qLabel = remember(source.quality) {
        val u = source.quality.uppercase()
        when {
            u.contains("4K") || u.contains("2160") -> "4K"
            u.contains("1080") || u.contains("FHD") -> "1080P"
            u.contains("720") -> "720P"
            u.contains("480") -> "480P"
            u.contains("360") -> "360P"
            else -> u.ifBlank { "HD" }.take(5)
        }
    }
    val formatTag = remember(source.format, source.url) {
        val f = source.format.uppercase()
        val u = source.url.lowercase()
        when {
            f == "HLS" || u.contains(".m3u8") || u.contains("chunklist") -> "HLS"
            f == "MP4" || u.contains(".mp4") -> "MP4"
            f == "MKV" || u.contains(".mkv") -> "MKV"
            f == "DASH" || u.contains(".mpd") -> "DASH"
            else -> "DIR"
        }
    }
    val qColor = when {
        qLabel == "4K" -> Color(0xFFF59E0B)
        qLabel == "1080P" -> Color(0xFF34D399)
        else -> Color(0xFF38BDF8)
    }
    val cardBg = when {
        isPartCached || (isFastShowcase && index == 0) -> Color(0xFF0F1D1B)
        else -> Color(0xFF121722)
    }
    val cardBorder = when {
        source.isReachable == false -> Color(0xFFF87171).copy(alpha = 0.42f)
        isPartCached -> Color(0xFF10B981).copy(alpha = 0.65f)
        isFastShowcase -> Color(0xFF10B981).copy(alpha = 0.36f)
        else -> Color(0x1EFFFFFF)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .then(tapMod)
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left: Compact Quality + Format Badge (fixed 48dp width so center column gets maximum room)
        Column(
            modifier = Modifier
                .width(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(qColor.copy(alpha = 0.14f))
                .border(1.dp, qColor.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
                .padding(vertical = 7.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = qLabel,
                color = qColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = formatTag,
                color = qColor.copy(alpha = 0.80f),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }

        // Center: Balanced 3-Line Hierarchy with FlowRow chips (never crushes provider name or wraps letters)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Line 1: Title + Verified badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = source.label,
                    color = Color(0xFFF8FAFC),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (source.isVerified || isFastShowcase) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Verified Direct",
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Line 2: FlowRow Metadata Chips (Provider always visible + Fast/Cached + Language + Size)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Provider Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isFastShowcase) Color(0xFF132924) else Color(0xFF1A2233))
                        .border(
                            1.dp,
                            if (isFastShowcase) Color(0x5534D399) else Color(0x22FFFFFF),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = providerDisplayName,
                        color = if (isFastShowcase) Color(0xFF6EE7B7) else Color(0xFFE2E8F0),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Speed / Multi-Part Cache Badge
                if (isPartCached) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF10B981).copy(alpha = 0.22f))
                            .border(1.dp, Color(0xFF34D399).copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(Icons.Rounded.Bolt, null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(10.dp))
                        Text(
                            text = "PART-CACHED",
                            color = Color(0xFF6EE7B7),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else if (isFastShowcase) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x2210B981))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(Icons.Rounded.Bolt, null, tint = Color(0xFF34D399), modifier = Modifier.size(10.dp))
                        Text(
                            text = "FAST",
                            color = Color(0xFF34D399),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Audio Language Chip
                if (source.audioLanguage.isNotBlank() && source.audioLanguage != "Original") {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF162133))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Rounded.Language, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(10.dp))
                        Text(
                            text = source.audioLanguage,
                            color = Color(0xFFBAE6FD),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // File Size Chip
                if (!source.sizeLabel.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF191F2C))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = source.sizeLabel,
                            color = Color(0xFF94A3B8),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Line 3: Compact Single-Line Telemetry (Status Dot + Latency · Speed · Conn)
            val telemetryDotColor = when (source.isReachable) {
                true -> Color(0xFF34D399)
                false -> Color(0xFFF87171)
                null -> if (isFastShowcase) Color(0xFF38BDF8) else Color(0xFF64748B)
            }
            val telemetryText = when (source.isReachable) {
                true -> buildString {
                    val ms = source.responseMs ?: source.pingMs
                    if (ms != null) append("${ms}ms")
                    val kbps = source.speedKbps ?: 0L
                    if (kbps > 0L) {
                        if (isNotEmpty()) append(" · ")
                        append(
                            if (kbps >= 1024L) "${"%.1f".format(java.util.Locale.US, kbps / 1024f)} MB/s"
                            else "$kbps KB/s"
                        )
                    }
                    val connLabel = source.connectMs?.let { "${it}ms conn" } ?: "Ready"
                    if (isNotEmpty()) append(" · ")
                    append(connLabel)
                }
                false -> "Offline · Unreachable"
                null -> if (isPartCached) "Cached · Instant start" else if (isFastShowcase) "Priority CDN · Ready" else "Direct link · Tap to play"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(telemetryDotColor)
                )
                Text(
                    text = telemetryText,
                    color = if (source.isReachable == false) Color(0xFFFCA5A5) else Color(0xFF94A3B8),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Right: Compact Download + High-Contrast Emerald Play CTA (no white-on-white)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF171F2E))
                    .border(1.dp, Color(0x22FFFFFF), CircleShape)
                    .clickable(onClick = onDownload),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = "Download for offline viewing",
                    tint = if (formatTag == "HLS") Color(0xFF94A3B8) else Color(0xFF34D399),
                    modifier = Modifier.size(17.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play Stream",
                    tint = Color(0xFF03150E),
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}



