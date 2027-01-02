package com.ariful.euthopiar.ui.screens

import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamResolutionResult
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.data.SubtitleTrack
import com.ariful.euthopiar.engine.StreamAcceleratorEngine
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private val BLOCKED_TUBE_REGEX = Regex(
    "youtube\\.com|youtu\\.be|youtube-nocookie\\.com|peertube|joinpeertube",
    RegexOption.IGNORE_CASE
)

private class ProbeTiming {
    @Volatile var connectStartedNs: Long = 0L
    @Volatile var connectMs: Long = -1L
}

private val sharedProbeClient: OkHttpClient by lazy {
    PlayerPlaybackNetworking.probeHttpClient.newBuilder()
        .connectTimeout(1_300, TimeUnit.MILLISECONDS)
        .readTimeout(1_500, TimeUnit.MILLISECONDS)
        .callTimeout(2_000, TimeUnit.MILLISECONDS)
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
internal suspend fun benchmarkServerSources(sources: List<StreamSource>): List<StreamSource> = coroutineScope {
    val probeIndices = sources.mapIndexedNotNull { idx, source ->
        val clean = source.url.trim()
        if (!isP2pSource(source) && (clean.startsWith("https://", true) || clean.startsWith("http://", true))) idx else null
    }.take(48).toSet()

    val gate = Semaphore(16)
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
                            .header("Range", "bytes=0-8191")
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
                                val errPeek = if (response.code in listOf(401, 403, 429)) {
                                    try {
                                        val buf = ByteArray(512)
                                        val n = response.body?.byteStream()?.read(buf) ?: 0
                                        if (n > 0) String(buf, 0, n, Charsets.UTF_8) else ""
                                    } catch (_: Exception) {
                                        ""
                                    }
                                } else ""
                                val definitivelyDead = response.code in listOf(404, 410, 451) ||
                                    (response.code == 403 && (
                                        PlayerPlaybackNetworking.isPreSignedStorageUrl(response.request.url) ||
                                            errCt.contains("xml") ||
                                            errCt.contains("html") ||
                                            errCt.contains("json") ||
                                            errCt.contains("text/plain") ||
                                            cleanUrl.contains("workers.dev", true) ||
                                            (errPeek.isNotBlank() && isNonPlayableErrorPayload(errCt, errPeek))
                                        ))
                                if (definitivelyDead) {
                                    StreamAcceleratorEngine.recordProbeOutcome(cleanUrl, false, headerTimeMs, response.code)
                                }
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
                                val buffer = ByteArray(8 * 1024)
                                var firstChunkChecked = false
                                while (bytesRead < 8L * 1024L) {
                                    val remaining = (8L * 1024L - bytesRead).coerceAtMost(buffer.size.toLong()).toInt()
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
                            val reachable = !isHtmlOrJson && (bytesRead > 0L || response.isSuccessful)
                            StreamAcceleratorEngine.recordProbeOutcome(cleanUrl, reachable, headerTimeMs, response.code)
                            source.copy(
                                format = detectedFormat,
                                pingMs = headerTimeMs,
                                connectMs = connectMs,
                                responseMs = headerTimeMs,
                                speedKbps = speed,
                                isReachable = reachable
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

internal fun isPlavioHdSource(source: StreamSource): Boolean {
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.url}"
    return PLAVIO_SOURCE_REGEX.containsMatchIn(hay)
}
internal fun websiteLanguageTags(raw: String): Set<String> {
    val value = raw.lowercase()
    val tags = linkedSetOf<String>()
    if (LANG_HINDI_REGEX.containsMatchIn(value)) tags.add("Hindi")
    if (LANG_BENGALI_REGEX.containsMatchIn(value)) tags.add("Bengali")
    if (LANG_ENGLISH_REGEX.containsMatchIn(value)) tags.add("English")
    return if (tags.isNotEmpty()) tags else setOf(raw.trim().ifBlank { "Original" })
}
internal fun websiteQualityRank(value: String): Int {
    val q = value.uppercase()
    return when { q.contains("4K") || q.contains("2160") -> 4; q.contains("1080") || q.contains("FHD") -> 3; q.contains("720") -> 2; q.contains("480") || q.contains("360") -> 1; else -> 2 }
}
internal fun isEuthopiarSource(source: StreamSource): Boolean {
    val hay = "${source.providerName} ${source.id} ${source.note.orEmpty()} ${source.url}".lowercase()
    return hay.contains("euthopiar") ||
        hay.contains("thearcreactorguy") ||
        source.id.startsWith("nuvio-euthopiar", true) ||
        source.id.startsWith("nuvio-local-movy", true) ||
        source.id.startsWith("nuvio-local-bingr", true) ||
        source.id.startsWith("nuvio-local-4khdhub", true) ||
        source.id.startsWith("nuvio-local-net77", true) ||
        source.id.startsWith("nuvio-local-uhdmovies", true) ||
        source.id.startsWith("nuvio-local-freekz", true) ||
        source.id.startsWith("nuvio-local-vegamovies", true) ||
        source.id.startsWith("nuvio-local-7movies", true) ||
        source.id.startsWith("nuvio-local-fmovies", true) ||
        source.id.startsWith("nuvio-local-hdhub4u", true) ||
        source.id.startsWith("nuvio-local-netout", true) ||
        source.id.startsWith("nuvio-local-arrowtv", true) ||
        source.id.startsWith("nuvio-local-racz", true) ||
        source.id.startsWith("nuvio-local-1tamilmv", true) ||
        source.id.startsWith("nuvio-local-movies4u", true)
}

internal fun websiteSourceType(source: StreamSource): String {
    if (isEuthopiarSource(source)) return "Euthopiar"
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

internal fun isDirectMp4Source(source: StreamSource): Boolean {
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
internal fun isFastDirectShowcaseSource(source: StreamSource): Boolean {
    if (isP2pSource(source) || !source.isDirectPlayable) return false
    if (isEuthopiarSource(source)) return true
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.note.orEmpty()} ${source.url}".lowercase()
    if (hay.contains("stravo") || hay.contains("hyper.stravo") || source.id.contains("hyper", true) || hay.contains("hakunaymatata")) return false
    if (source.format.equals("youtube", true) || source.id.startsWith("yt-", true)) return false
    return isPlavioHdSource(source) ||
        hay.contains("euthopiar") ||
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
        hay.contains("movies4u") ||
        hay.contains("moviesdrive") ||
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
    if (isShowcase) score += if (remux) 40 else 120
    if (isPlavioHdSource(source)) score += if (remux) 15 else 40
    if (isPriority) score += 420
    if (source.isVerified) score += 500
    if (source.isDirectPlayable) score += 480
    if (directMp4) score += 440
    else if (hls) score += 260
    if (remux) score -= 240
    if (!source.isDirectPlayable) score -= 350
    if (preferredLanguage != "All") {
        score += if (websiteLanguageTags("${source.audioLanguage} ${source.label} ${source.providerName} ${source.url}").contains(preferredLanguage)) 680 else -240
    }
    val prefQ = preferredQuality.lowercase()
    val srcQ = source.quality.lowercase()
    val metaHay = "${source.label} ${source.quality} ${source.note.orEmpty()} ${source.url}".lowercase()
    val is4kOrUhd = srcQ.contains("4k") || srcQ.contains("2160") || metaHay.contains("2160p") || metaHay.contains("uhd") || metaHay.contains("bdremux")
    val is1080 = srcQ.contains("1080") || srcQ.contains("fhd")
    val is720 = srcQ.contains("720")
    val is480Or360 = srcQ.contains("480") || srcQ.contains("360")
    val userWants4k = prefQ.contains("4k") || prefQ.contains("2160")
    val userWants1080 = prefQ.contains("1080")
    val userWants720OrAuto = prefQ.isBlank() || prefQ == "auto" || prefQ.contains("720")
    if (is4kOrUhd && !userWants4k) {
        score -= 550
    } else if (metaHay.contains("remux") && !userWants4k) {
        score -= 360
    }
    if (userWants720OrAuto) {
        when {
            is720 -> score += 480
            is480Or360 -> score += 180
            is1080 -> score -= 260
        }
    } else {
        val qualityMatched = (userWants4k && is4kOrUhd) ||
            (userWants1080 && is1080) ||
            (prefQ.contains("480") && srcQ.contains("480")) ||
            (prefQ.contains("360") && srcQ.contains("360"))
        if (qualityMatched) score += 480
    }
    val sizeGb = parseSizeGb(source.sizeLabel) ?: parseSizeGb(source.label)
    if (!hls && sizeGb != null) {
        when {
            sizeGb <= 1.8 -> score += 160
            sizeGb > 6.0 -> score -= 280
            sizeGb > 3.5 -> score -= 140
        }
    }
    val words = targetTitle.lowercase().replace(NON_ALNUM_SPACE_REGEX, " ").split(WHITESPACE_SPLIT_REGEX).filter { it.length >= 3 }
    if (words.isNotEmpty() && words.all { source.label.lowercase().contains(it) }) score += 120
    return score
}

internal fun isP2pSource(source: StreamSource): Boolean =
    source.isP2P ||
        source.url.startsWith("inbuilt-torrent://", ignoreCase = true) ||
        source.url.startsWith("magnet:", ignoreCase = true) ||
        source.url.contains("/api/torrent/stream", ignoreCase = true) ||
        source.url.substringBefore('?').endsWith(".torrent", ignoreCase = true)

private val BLOCKED_DEAD_PROVIDER_REGEX = Regex(
    "stravo|starvo|hyper\\.stravo|stremio-hyper|hakunaymatata",
    RegexOption.IGNORE_CASE
)

internal fun isBlockedDeadProvider(source: StreamSource): Boolean {
    val hay = "${source.providerName} ${source.id} ${source.label} ${source.note.orEmpty()} ${source.url}"
    return BLOCKED_DEAD_PROVIDER_REGEX.containsMatchIn(hay)
}

private fun autoplayTier(source: StreamSource): Int {
    if (isP2pSource(source) || isBlockedDeadProvider(source)) return 7
    if (source.url.startsWith("stremio-lazy://yt|", true) || source.format.equals("youtube", true)) return 6 // YouTube strictly last
    val isShowcase = isFastDirectShowcaseSource(source)
    val isEuthopiar = isEuthopiarSource(source)
    val directMp4 = isDirectMp4Source(source)
    val isFastDirect = isPriorityDirectSource(source)
    val isRemux = source.url.contains("remux=1", ignoreCase = true)
    val isFastMeasuredShowcase = isShowcase && (source.responseMs ?: source.pingMs)?.let { it <= 900L } == true
    return when {
        (isEuthopiar || isFastMeasuredShowcase) && !isRemux -> 0 // Euthopiar or verified-fast showcase mirrors first
        (directMp4 || isFastDirect || isShowcase) && !isRemux -> 1 // Fast direct MP4/HLS CDN and unverified showcase mirrors compete fairly
        source.isDirectPlayable && !isRemux -> 2 // Other direct HTTP playable stream
        !isRemux -> 3
        else -> 4 // Proxy remux fallback
    }
}

private fun fastQualityWeightPenalty(source: StreamSource, preferredQuality: String): Int {
    val prefQ = preferredQuality.lowercase()
    val userWants4k = prefQ.contains("4k") || prefQ.contains("2160")
    val userWants1080 = prefQ.contains("1080")
    val userWants720OrAuto = prefQ.isBlank() || prefQ == "auto" || prefQ.contains("720")
    val srcQ = source.quality.lowercase()
    val lowUrl = source.url.lowercase()
    val fmt = source.format.lowercase()
    val hay = "${source.label} ${source.quality} ${source.note.orEmpty()} $lowUrl"
    val isSegmented = fmt == "hls" || fmt == "dash" || lowUrl.contains(".m3u8") || lowUrl.contains(".mpd") || lowUrl.contains("chunklist")
    val is4k = srcQ.contains("4k") || srcQ.contains("2160") || hay.contains("2160p") || hay.contains("uhd")
    val is1080 = srcQ.contains("1080") || srcQ.contains("fhd")
    val isRemuxOrHeavy = hay.contains("remux") || hay.contains("truehd") || hay.contains("dts-hd")
    val gb = parseSizeGb(source.sizeLabel) ?: parseSizeGb(source.label)
    return when {
        is4k && !userWants4k -> 3
        isRemuxOrHeavy && !userWants4k -> 3
        !isSegmented && gb != null && gb > 3.5 -> 2
        userWants720OrAuto && is1080 && !userWants1080 -> 1
        !isSegmented && (fmt == "mkv" || lowUrl.contains(".mkv")) && (gb == null || gb > 1.8) -> 1
        !isSegmented && gb != null && gb > 2.2 -> 1
        else -> 0
    }
}

private fun latencyBucketMs(source: StreamSource): Long {
    val ms = source.responseMs ?: source.pingMs ?: return Long.MAX_VALUE
    return (ms / 150L) * 150L
}

internal fun sortSourcesLikeWebsite(
    list: List<StreamSource>,
    title: String,
    language: String,
    preferredQuality: String = "720p",
    preferHindi: Boolean = language.equals("Hindi", true) || language.equals("Dual Audio", true)
): List<StreamSource> =
    list.filterNot(::isP2pSource).sortedWith(
        compareBy<StreamSource> { if (autoplayTier(it) >= 6) 1 else 0 } // Keep YouTube / blocked strictly last
            .thenBy {
                when (it.isReachable) {
                    true -> 0 // Verified live & reachable FIRST
                    null -> 1
                    false -> 2
                }
            }
            .thenBy { if (preferHindi && hasHindiAudio(it)) 0 else 1 } // Hindi/Dual ahead when preferred
            .thenBy { fastQualityWeightPenalty(it, preferredQuality) } // Fast 720p before heavy 1080p/4K/remux
            .thenBy { qualityPreferenceMatch(it, preferredQuality) }
            .thenBy { StreamAcceleratorEngine.computeFastStartPenalty(it) } // Adaptive host health, cooldowns & speed class
            .thenBy { sizeStartupPenalty(it, preferredQuality) }
            .thenBy { autoplayTier(it) }
            .thenBy { latencyBucketMs(it) }
            .thenByDescending { scoreServerChoice(it, title, language, preferredQuality) }
            .thenBy { it.responseMs ?: it.pingMs ?: Long.MAX_VALUE }
            .thenBy { it.connectMs ?: Long.MAX_VALUE }
            .thenByDescending { it.speedKbps ?: -1L }
    )

data class AutoplayStreamSelection(
    val selected: StreamSource,
    val sources: List<StreamSource>,
    val subtitles: List<SubtitleTrack>
)

private fun hasHindiAudio(source: StreamSource): Boolean {
    val hay = "${source.audioLanguage} ${source.label} ${source.providerName} ${source.note.orEmpty()} ${source.id} ${source.url}"
    if (websiteLanguageTags(hay).contains("Hindi")) return true
    val low = hay.lowercase()
    return low.contains("dual audio") || low.contains("dual-audio") || low.contains("multi audio") || low.contains("hin-eng") || low.contains("eng-hin")
}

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
    val is4k = srcQ.contains("4k") || srcQ.contains("2160")
    val is1080 = srcQ.contains("1080") || srcQ.contains("fhd")
    val is720 = srcQ.contains("720")
    val is480 = srcQ.contains("480") || srcQ.contains("360")
    val prefQ = preferredQuality.lowercase()
    return when {
        prefQ.contains("4k") || prefQ.contains("2160") -> when {
            is4k -> 0; is1080 -> 1; is720 -> 2; else -> 3
        }
        prefQ.contains("1080") -> when {
            is1080 -> 0; is720 -> 1; is480 -> 2; is4k -> 3; else -> 1
        }
        prefQ.contains("480") || prefQ.contains("360") -> when {
            is480 -> 0; is720 -> 1; is1080 -> 2; else -> 3
        }
        // "720p" or "Auto": ALWAYS prioritize fast, crisp 720p first over heavy 1080p/4K!
        else -> when {
            is720 -> 0
            is480 -> 1
            is1080 -> 2
            is4k -> 4
            else -> 1
        }
    }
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
    preferHindi: Boolean = true,
    preferredQuality: String = "720p"
): List<StreamSource> =
    sources.sortedWith(
        compareBy<StreamSource> { if (autoplayTier(it) >= 6) 1 else 0 } // Keep YouTube / blocked strictly last
            .thenBy {
                when (it.isReachable) {
                    true -> 0 // Verified live & reachable FIRST
                    null -> 1
                    false -> 2
                }
            }
            .thenBy { StreamAcceleratorEngine.computeFastStartPenalty(it) } // Adaptive host health & circuit breakers
            .thenBy { if (preferHindi && hasHindiAudio(it)) 0 else 1 } // Hindi/Dual prioritized whenever available
            .thenBy { fastQualityWeightPenalty(it, preferredQuality) } // Fast 720p before heavy 1080p/4K/remux
            .thenBy { qualityPreferenceMatch(it, preferredQuality) }
            .thenBy { sizeStartupPenalty(it, preferredQuality) }
            .thenBy { autoplayTier(it) }
            .thenBy { latencyBucketMs(it) }
            .thenBy { autoplayFormatPriority(it) }
            .thenBy { it.responseMs ?: it.pingMs ?: Long.MAX_VALUE }
            .thenBy { it.connectMs ?: Long.MAX_VALUE }
            .thenByDescending { it.speedKbps ?: -1L }
            .thenByDescending { it.isVerified }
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
    preferredQuality: String,
    preferHindi: Boolean = true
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
            val resolved = resolveBestAutoplayStreamUncached(
                repository = repository,
                target = target,
                preferredQuality = preferredQuality,
                preferHindi = preferHindi
            )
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
 * 1) Verified live Hindi/Dual 720p fast direct streams
 * 2) Other fast direct providers (multi-threaded probe)
 */
suspend fun resolveBestAutoplayStream(
    repository: AvoRepository,
    target: ServerPickerTarget,
    preferredQuality: String,
    plavioWaitTimeoutMs: Long = 220L,
    directFallbackTimeoutMs: Long = 120L,
    initialSourceTimeoutMs: Long = 8_500L,
    preferHindi: Boolean = true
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
            initialSourceTimeoutMs = initialSourceTimeoutMs,
            preferHindi = preferHindi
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
        .connectTimeout(900, TimeUnit.MILLISECONDS)
        .readTimeout(1_000, TimeUnit.MILLISECONDS)
        .callTimeout(1_400, TimeUnit.MILLISECONDS)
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
    val targets = (if (healthyFirst.isNotEmpty()) healthyFirst else eligible).take(16)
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
                    val isExpiredPreSigned = res.code == 403 && (
                        isHtmlOrJson ||
                            ct.contains("text/plain") ||
                            cleanUrl.contains("workers.dev", true) ||
                            PlayerPlaybackNetworking.isPreSignedStorageUrl(res.request.url)
                        )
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

    withTimeoutOrNull(1_100L) {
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
    initialSourceTimeoutMs: Long = 8_500L,
    preferHindi: Boolean = true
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
            BLOCKED_TUBE_REGEX.containsMatchIn("${src.providerName} ${src.url}")

    fun isRealDirectHttp(src: StreamSource): Boolean =
        !isBlockedTubeSource(src) &&
            !isBlockedDeadProvider(src) &&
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
                    val rankedUnprobed = rankAutoplaySources(unprobedDirect, preferHindi = preferHindi, preferredQuality = preferredQuality)
                    val diverseBatch = buildList {
                        val seenProviders = HashSet<String>()
                        rankedUnprobed.forEach { cand ->
                            if (size < 12 && seenProviders.add(cand.providerName.lowercase())) add(cand)
                        }
                        rankedUnprobed.forEach { cand ->
                            if (size < 12 && none { it.url == cand.url }) add(cand)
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
                            rankAutoplaySources(liveNow, preferHindi = preferHindi, preferredQuality = preferredQuality)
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
                kotlinx.coroutines.delay(220L)
                if (!winnerSignal.isCompleted) {
                    val directReady = latest.sources
                        .filter(::isRealDirectHttp)
                        .distinctBy { it.url.trim().lowercase() }
                        .map { probeCache[it.url.trim()] ?: it }
                        .filter { it.isReachable != false }
                    if (directReady.isNotEmpty()) {
                        raceResult.complete(
                            rankAutoplaySources(directReady, preferHindi = preferHindi, preferredQuality = preferredQuality).firstOrNull()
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
            preferHindi = preferHindi,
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

    val ordered = rankAutoplaySources(candidatePool, preferHindi = preferHindi, preferredQuality = preferredQuality)
        .filter { it.isReachable != false }
        .ifEmpty { rankAutoplaySources(candidatePool, preferHindi = preferHindi, preferredQuality = preferredQuality) }

    val selected = verifiedWinner
        ?: ordered.firstOrNull { it.isReachable == true }
        ?: ordered.firstOrNull { it.isReachable != false }
        ?: ordered.firstOrNull()
        ?: return@coroutineScope null
    AutoplayStreamSelection(selected, ordered, latest.subtitles)
}
