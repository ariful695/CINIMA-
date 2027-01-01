package com.ariful.euthopiar.engine

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.LruCache
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shared client-side Stream Accelerator Engine:
 * - Tracks per-host EWMA TTFB latency, success rate, and exponential circuit-breaker cooldowns (persisted across launches)
 * - Classifies heavy links (4K, >2.2GB, MKV, Remux, TrueHD/DTS-HD) and steers slower networks to instant adaptive HLS/MP4 first
 * - Pre-resolves HTTP redirects (short TTL cache) and runs parallel head/tail range warmups for heavy progressive links
 * - Shares warm metadata cleanly with StreamingPlaybackCacheManager & PlayerPlaybackNetworking without extra server load
 */
object StreamAcceleratorEngine {

    enum class StreamClass {
        FAST_MP4,
        ADAPTIVE_HLS,
        ADAPTIVE_DASH,
        HEAVY_PROGRESSIVE,
        REMUX_PROXY,
        P2P_TORRENT
    }

    data class HostHealthSnapshot(
        val ewmaLatencyMs: Long = 0L,
        val successes: Int = 0,
        val failures: Int = 0,
        val consecutiveFailures: Int = 0,
        val cooldownUntilMs: Long = 0L,
        val lastUpdatedMs: Long = 0L
    )

    private data class RedirectCacheEntry(
        val resolvedUrl: String,
        val cachedAtMs: Long
    )

    private const val PREFS_NAME = "avo_stream_accelerator_v1"
    private const val PREFS_KEY_HOSTS = "host_health_json"
    private const val MAX_PERSISTED_HOSTS = 160
    private const val REDIRECT_CACHE_TTL_MS = 5L * 60L * 1000L
    private const val PREWARM_DEDUP_MS = 45_000L
    private const val HEAD_PREWARM_BYTES = 512 * 1024 // 512KB fast container header warm
    private const val TAIL_PREWARM_BYTES = 512 * 1024 // 512KB moov-atom tail warm for non-faststart MP4
    private val MEMORY_HEAD_CACHE_BYTES =
        if (android.os.Build.SUPPORTED_64_BIT_ABIS.isEmpty()) 6 * 1024 * 1024 else 10 * 1024 * 1024 // bounded RAM cache

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    private val initialized = AtomicBoolean(false)
    private val persistScheduled = AtomicBoolean(false)
    private val hostHealth = ConcurrentHashMap<String, HostHealthSnapshot>()
    private val redirectCache = ConcurrentHashMap<String, RedirectCacheEntry>()
    private val recentPrewarms = ConcurrentHashMap<String, Long>()

    // Bounded in-memory head slice cache for instant startup reads on heavy progressive streams
    private val headByteCache = object : LruCache<String, ByteArray>(MEMORY_HEAD_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size.coerceAtLeast(1)
    }

    private val workerPool = Executors.newFixedThreadPool(4) { r ->
        Thread(r, "StreamAccel").apply {
            isDaemon = true
            priority = (Thread.NORM_PRIORITY - 1).coerceAtLeast(Thread.MIN_PRIORITY)
        }
    }

    private val noFollowClient by lazy {
        PlayerPlaybackNetworking.probeHttpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(1_800, TimeUnit.MILLISECONDS)
            .readTimeout(1_800, TimeUnit.MILLISECONDS)
            .callTimeout(2_400, TimeUnit.MILLISECONDS)
            .build()
    }

    private val heavyCodecRegex = Regex(
        "(?<![a-z0-9])(remux|truehd|dts-?hd|atmos|flac|bluray\\.?remux|bdremux|2160p|4k|uhd)(?![a-z0-9])",
        RegexOption.IGNORE_CASE
    )
    private val sizeRegex = Regex("(\\d+(?:\\.\\d+)?)\\s*(tb|tib|gb|gib|mb|mib)", RegexOption.IGNORE_CASE)

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val ctx = context.applicationContext
        appContext = ctx
        prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        workerPool.execute { loadPersistedHealth() }
    }

    fun extractHostKey(rawUrl: String): String {
        val clean = rawUrl.trim().substringBefore('|').substringBefore('#')
        if (!clean.startsWith("http", ignoreCase = true)) return ""
        return runCatching {
            Uri.parse(clean).host?.trim()?.lowercase(Locale.US).orEmpty()
        }.getOrDefault("")
    }

    private fun parseSizeGb(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val match = sizeRegex.find(raw) ?: return null
        val num = match.groupValues[1].toDoubleOrNull() ?: return null
        return when (match.groupValues[2].lowercase(Locale.US)) {
            "tb", "tib" -> num * 1024.0
            "gb", "gib" -> num
            "mb", "mib" -> num / 1024.0
            else -> null
        }
    }

    fun classifyStream(source: StreamSource): StreamClass {
        val urlLow = source.url.trim().lowercase(Locale.US)
        val fmtLow = source.format.trim().lowercase(Locale.US)
        if (source.isP2P ||
            urlLow.startsWith("inbuilt-torrent://") ||
            urlLow.startsWith("magnet:") ||
            urlLow.contains("/api/torrent/stream")
        ) {
            return StreamClass.P2P_TORRENT
        }
        if (urlLow.contains("remux=1")) {
            return StreamClass.REMUX_PROXY
        }
        val disguisedHls = urlLow.contains("/master.txt") ||
            urlLow.contains("/playlist.txt") ||
            (urlLow.contains("ferb.st/") && urlLow.contains(".txt"))
        if (fmtLow == "hls" || urlLow.contains(".m3u8") || urlLow.contains("chunklist") || disguisedHls) {
            return StreamClass.ADAPTIVE_HLS
        }
        if (fmtLow == "dash" || urlLow.contains(".mpd")) {
            return StreamClass.ADAPTIVE_DASH
        }
        val sizeGb = parseSizeGb(source.sizeLabel) ?: parseSizeGb(source.label)
        val hay = "${source.label} ${source.quality} ${source.note.orEmpty()} $urlLow"
        val isHeavy = fmtLow == "mkv" ||
            urlLow.contains(".mkv") ||
            heavyCodecRegex.containsMatchIn(hay) ||
            (sizeGb != null && sizeGb >= 2.2)
        return if (isHeavy) StreamClass.HEAVY_PROGRESSIVE else StreamClass.FAST_MP4
    }

    fun isHeavyLink(source: StreamSource): Boolean {
        val cls = classifyStream(source)
        return cls == StreamClass.HEAVY_PROGRESSIVE || cls == StreamClass.REMUX_PROXY
    }

    fun isHostCoolingDown(rawUrl: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val host = extractHostKey(rawUrl)
        if (host.isBlank()) return false
        val snap = hostHealth[host] ?: return false
        return snap.cooldownUntilMs > nowMs
    }

    fun getHostHealthSnapshot(rawUrl: String): HostHealthSnapshot? {
        val host = extractHostKey(rawUrl)
        if (host.isBlank()) return null
        return hostHealth[host]
    }

    fun isHostPersistentlyUnhealthy(rawUrl: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val snap = getHostHealthSnapshot(rawUrl) ?: return false
        if (snap.cooldownUntilMs > nowMs) return true
        val total = snap.successes + snap.failures
        return total >= 8 && snap.successes == 0
    }

    data class HostHealthRow(
        val host: String,
        val ewmaLatencyMs: Long,
        val successes: Int,
        val failures: Int,
        val consecutiveFailures: Int,
        val cooldownRemainingSec: Long,
        val isBlocked: Boolean,
        val lastUpdatedMs: Long
    )

    fun getTrackedHostHealthList(nowMs: Long = System.currentTimeMillis()): List<HostHealthRow> {
        return hostHealth.entries.map { (host, snap) ->
            val remSec = ((snap.cooldownUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
            val total = snap.successes + snap.failures
            val blocked = snap.cooldownUntilMs > nowMs || (total >= 8 && snap.successes == 0)
            HostHealthRow(
                host = host,
                ewmaLatencyMs = snap.ewmaLatencyMs,
                successes = snap.successes,
                failures = snap.failures,
                consecutiveFailures = snap.consecutiveFailures,
                cooldownRemainingSec = remSec,
                isBlocked = blocked,
                lastUpdatedMs = snap.lastUpdatedMs
            )
        }.sortedWith(
            compareByDescending<HostHealthRow> { it.isBlocked }
                .thenByDescending { it.cooldownRemainingSec }
                .thenByDescending { it.failures }
                .thenByDescending { it.lastUpdatedMs }
        )
    }

    fun resetHostHealth(host: String) {
        val clean = host.trim().lowercase(Locale.US)
        if (clean.isBlank()) return
        hostHealth.remove(clean)
        persistHostHealthNowAsync()
    }

    fun clearAllHostHealth() {
        hostHealth.clear()
        redirectCache.clear()
        recentPrewarms.clear()
        runCatching { prefs?.edit()?.remove(PREFS_KEY_HOSTS)?.apply() }
    }

    private fun persistHostHealthNowAsync() {
        val p = prefs ?: return
        workerPool.execute {
            runCatching {
                val out = JSONObject()
                hostHealth.entries
                    .sortedByDescending { it.value.lastUpdatedMs }
                    .take(MAX_PERSISTED_HOSTS)
                    .forEach { (host, snap) ->
                        out.put(
                            host,
                            JSONObject().apply {
                                put("ewma", snap.ewmaLatencyMs)
                                put("ok", snap.successes)
                                put("fail", snap.failures)
                                put("streak", snap.consecutiveFailures)
                                put("cool", snap.cooldownUntilMs)
                                put("ts", snap.lastUpdatedMs)
                            }
                        )
                    }
                p.edit().putString(PREFS_KEY_HOSTS, out.toString()).apply()
            }
        }
    }

    /**
     * Returns a sortable rank for addon/host scheduling (lower = faster & healthier).
     * Cooling-down hosts drop behind healthy ones instead of stalling Wave 0.
     */
    fun hostScoreForSort(rawUrl: String): Long {
        val host = extractHostKey(rawUrl)
        if (host.isBlank()) return 2_000L
        val now = System.currentTimeMillis()
        val snap = hostHealth[host] ?: return 1_400L
        if (snap.cooldownUntilMs > now) {
            return 25_000L + (snap.consecutiveFailures.coerceAtMost(8) * 1_500L)
        }
        val total = (snap.successes + snap.failures).coerceAtLeast(1)
        val failRatio = snap.failures.toDouble() / total.toDouble()
        val baseLatency = if (snap.ewmaLatencyMs > 0L) snap.ewmaLatencyMs else 1_200L
        return baseLatency + (failRatio * 4_000.0).toLong() + (snap.consecutiveFailures * 800L)
    }

    /**
     * Unified fast-start penalty for stream ranking (lower = starts sooner for everyone).
     * Balances real measured host health, circuit-breaker cooldowns, and link weight vs live network speed.
     */
    fun computeFastStartPenalty(
        source: StreamSource,
        throughputKbps: Long = StreamingPlaybackCacheManager.currentThroughputKbps
    ): Int {
        val cls = classifyStream(source)
        if (cls == StreamClass.P2P_TORRENT) {
            return 50_000
        }

        var penalty = 0
        val host = extractHostKey(source.url)
        val now = System.currentTimeMillis()
        val snap = if (host.isNotBlank()) hostHealth[host] else null
        if (snap != null) {
            if (snap.cooldownUntilMs > now) {
                penalty += 2_600
            } else {
                val total = (snap.successes + snap.failures).coerceAtLeast(1)
                val failRate = snap.failures.toDouble() / total.toDouble()
                penalty += (failRate * 700.0).toInt()
                penalty += (snap.consecutiveFailures * 220).coerceAtMost(900)
                if (snap.ewmaLatencyMs > 0L) {
                    penalty += ((snap.ewmaLatencyMs - 300L).coerceIn(0L, 4_000L) / 8L).toInt()
                }
                if (snap.successes >= 2 && snap.consecutiveFailures == 0 && snap.ewmaLatencyMs in 1L..900L) {
                    penalty -= 180 // Reward proven fast direct hosts on this user's network
                }
            }
        }

        // Network-aware heavy link steering: on slow/unknown mobile connections, prefer light MP4 & adaptive HLS first
        val slowNetwork = throughputKbps in 1L..3_800L
        val unknownNetwork = throughputKbps <= 0L
        val sizeGb = parseSizeGb(source.sizeLabel) ?: parseSizeGb(source.label)
        penalty += when (cls) {
            StreamClass.FAST_MP4 -> 0
            StreamClass.ADAPTIVE_HLS -> 20
            StreamClass.ADAPTIVE_DASH -> 110
            StreamClass.HEAVY_PROGRESSIVE -> when {
                slowNetwork -> 1_100
                unknownNetwork -> 520
                else -> 180
            }
            StreamClass.REMUX_PROXY -> 1_600
            StreamClass.P2P_TORRENT -> 10_000
        }
        val qualityHay = "${source.quality} ${source.label} ${source.note.orEmpty()}".lowercase(Locale.US)
        val is4kOrUhdLabel = qualityHay.contains("4k") || qualityHay.contains("2160") || qualityHay.contains("uhd")
        val isRemuxLabel = qualityHay.contains("remux") || qualityHay.contains("truehd") || qualityHay.contains("dts-hd")
        if (is4kOrUhdLabel || isRemuxLabel) {
            penalty += if (cls == StreamClass.ADAPTIVE_HLS || cls == StreamClass.ADAPTIVE_DASH) 180 else 420
        }
        if (cls != StreamClass.ADAPTIVE_HLS && cls != StreamClass.ADAPTIVE_DASH && sizeGb != null) {
            penalty += when {
                sizeGb <= 1.2 -> 0
                sizeGb <= 2.5 -> if (slowNetwork) 220 else 60
                sizeGb <= 5.0 -> if (slowNetwork) 650 else 240
                else -> if (slowNetwork) 1_400 else 560
            }
        }
        return penalty
    }

    fun recordProbeOutcome(rawUrl: String, reachable: Boolean?, latencyMs: Long, statusCode: Int = 0) {
        val host = extractHostKey(rawUrl)
        if (host.isBlank() || reachable == null) return
        // Only treat true HTTP 404/410/451/429/5xx or explicit unreachable as a failure signal
        if (!reachable && statusCode in listOf(401, 403)) return
        updateHostHealth(host, success = reachable, latencyMs = latencyMs, rateLimited = statusCode == 429)
    }

    fun recordPlaybackOutcome(rawUrl: String, success: Boolean, latencyMs: Long = 0L) {
        val host = extractHostKey(rawUrl)
        if (host.isBlank()) return
        updateHostHealth(host, success = success, latencyMs = latencyMs, rateLimited = false)
    }

    private fun updateHostHealth(host: String, success: Boolean, latencyMs: Long, rateLimited: Boolean) {
        val now = System.currentTimeMillis()
        val prev = hostHealth[host] ?: HostHealthSnapshot()
        val next = if (success) {
            val clamped = latencyMs.coerceIn(40L, 15_000L)
            val ewma = if (prev.ewmaLatencyMs <= 0L) clamped else ((prev.ewmaLatencyMs * 0.65) + (clamped * 0.35)).toLong()
            prev.copy(
                ewmaLatencyMs = ewma,
                successes = (prev.successes + 1).coerceAtMost(500),
                consecutiveFailures = 0,
                cooldownUntilMs = 0L,
                lastUpdatedMs = now
            )
        } else {
            val streak = (prev.consecutiveFailures + 1).coerceAtMost(10)
            // Demotion-first: rely on EWMA/failure-rate ranking penalties so working mirrors stay selectable
            // and only apply brief cool-downs after repeated consecutive failures.
            val cooldownMs = when {
                rateLimited -> 20_000L
                streak >= 6 -> 45_000L
                streak >= 4 -> 20_000L
                streak == 3 -> 10_000L
                else -> 0L
            }
            prev.copy(
                failures = (prev.failures + 1).coerceAtMost(500),
                consecutiveFailures = streak,
                cooldownUntilMs = if (cooldownMs > 0L) now + cooldownMs else prev.cooldownUntilMs,
                lastUpdatedMs = now
            )
        }
        hostHealth[host] = next
        schedulePersistHealth()
    }

    fun getCachedRedirectUrl(rawUrl: String): String? {
        val entry = redirectCache[rawUrl.trim()] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > REDIRECT_CACHE_TTL_MS) {
            redirectCache.remove(rawUrl.trim())
            return null
        }
        if (PlayerPlaybackNetworking.isStreamUrlLikelyExpired(entry.resolvedUrl)) {
            redirectCache.remove(rawUrl.trim())
            return null
        }
        return entry.resolvedUrl
    }

    fun getCachedHeadBytes(rawUrl: String): ByteArray? = headByteCache.get(rawUrl.trim())

    /**
     * Pre-warms a direct stream link off the UI thread:
     * 1) Follows redirects once and caches the resolved final CDN URL (so ExoPlayer skips redirect RTTs)
     * 2) For HLS: delegates to StreamingPlaybackCacheManager playlist/TLS warm
     * 3) For heavy progressive MP4/MKV: prefetches head + tail ranges in parallel (when link isn't saturated)
     */
    fun prewarmLinkAsync(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        isHeavyHint: Boolean = false
    ) {
        val clean = rawUrl.trim()
        if (!clean.startsWith("http", ignoreCase = true)) return
        if (clean.contains("127.0.0.1:", true) ||
            clean.contains("remux=1", true)
        ) return

        val now = System.currentTimeMillis()
        val prev = recentPrewarms[clean]
        if (prev != null && now - prev < PREWARM_DEDUP_MS) return
        recentPrewarms[clean] = now

        val (parsedUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(clean, headers)
        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)

        // Defer aggressive byte warm-ups if active playback is already saturating the connection
        if (StreamingPlaybackCacheManager.isActivePlaybackStreaming) {
            StreamingPlaybackCacheManager.prebufferHeadAsync(parsedUrl, safeHeaders)
            return
        }

        workerPool.execute {
            try {
                // Step 1: resolve single-hop redirect quickly so player hits final edge directly
                val resolvedUrl = resolveRedirectQuick(parsedUrl, safeHeaders) ?: parsedUrl
                val ctx = appContext
                if (ctx != null) {
                    // Use maximum-speed parallel multi-part disk/cache preloader for direct VOD streams & HLS
                    StreamingPlaybackCacheManager.prebufferFastDirectMultiPartAsync(
                        context = ctx,
                        rawUrl = resolvedUrl,
                        headers = safeHeaders,
                        isHeavyHint = isHeavyHint,
                        resumeMs = 0L,
                        durationMs = 0L,
                        allowDuringPlayback = false
                    )
                    return@execute
                }
                val lowResolved = resolvedUrl.lowercase(Locale.US)
                if (lowResolved.contains(".m3u8") || lowResolved.contains(".mpd") || lowResolved.contains("chunklist")) {
                    StreamingPlaybackCacheManager.prebufferHeadAsync(resolvedUrl, safeHeaders)
                    return@execute
                }
                prefetchHeadBytes(resolvedUrl, safeHeaders, if (isHeavyHint) HEAD_PREWARM_BYTES else 128 * 1024)
                if (isHeavyHint) {
                    warmTailRangeProbe(resolvedUrl, safeHeaders)
                }
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Click-priority pre-warmer: immediately resolves full redirect chain (bypassing background dedup/throttling),
     * caches final CDN destination for NativePlayerActivity, and triggers multi-part instant RAM/disk prebuffer.
     */
    fun prewarmSelectedClickAsync(
        context: Context,
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        isHeavyHint: Boolean = false,
        resumeMs: Long = 0L,
        durationMs: Long = 0L,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        if (appContext == null) appContext = context.applicationContext
        val clean = rawUrl.trim()
        if (!clean.startsWith("http", ignoreCase = true) ||
            clean.contains("127.0.0.1:", true) ||
            clean.contains("remux=1", true)
        ) {
            onComplete?.invoke(false)
            return
        }
        val appCtx = context.applicationContext
        val (parsedUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(clean, headers)
        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
        recentPrewarms[clean] = System.currentTimeMillis()

        // If redirect was already resolved, skip network hop and start byte prebuffering immediately
        val cachedRedirect = getCachedRedirectUrl(parsedUrl)
        if (!cachedRedirect.isNullOrBlank()) {
            StreamingPlaybackCacheManager.prebufferFastDirectMultiPartAsync(
                context = appCtx,
                rawUrl = cachedRedirect,
                headers = safeHeaders,
                isHeavyHint = isHeavyHint,
                resumeMs = resumeMs,
                durationMs = durationMs,
                allowDuringPlayback = true,
                bypassCooldown = true,
                onComplete = onComplete
            )
            return
        }

        workerPool.execute {
            val resolvedUrl = resolveRedirectQuick(parsedUrl, safeHeaders) ?: parsedUrl
            StreamingPlaybackCacheManager.prebufferFastDirectMultiPartAsync(
                context = appCtx,
                rawUrl = resolvedUrl,
                headers = safeHeaders,
                isHeavyHint = isHeavyHint,
                resumeMs = resumeMs,
                durationMs = durationMs,
                allowDuringPlayback = true,
                bypassCooldown = true,
                onComplete = onComplete
            )
        }
    }

    fun resolveRedirectQuick(url: String, safeHeaders: Map<String, String> = emptyMap()): String? {
        getCachedRedirectUrl(url)?.let { return it }
        var currentUrl = url
        val visited = HashSet<String>(4).apply { add(currentUrl) }
        try {
            repeat(3) {
                val req = Request.Builder()
                    .url(currentUrl)
                    .head()
                    .header("X-Avo-Probe", "1")
                    .apply { safeHeaders.forEach { (k, v) -> header(k, v) } }
                    .build()
                var nextLoc: String? = null
                noFollowClient.newCall(req).execute().use { res ->
                    if (res.code in listOf(301, 302, 303, 307, 308)) {
                        val loc = res.header("Location")?.trim().orEmpty()
                        if (loc.isNotBlank()) {
                            nextLoc = runCatching {
                                java.net.URL(java.net.URL(currentUrl), loc).toString()
                            }.getOrNull()
                        }
                    } else if (res.code in listOf(405, 501)) {
                        // Some CDNs block HEAD redirects — probe 1 byte via GET
                        val getReq = Request.Builder()
                            .url(currentUrl)
                            .get()
                            .header("Range", "bytes=0-0")
                            .header("X-Avo-Probe", "1")
                            .apply { safeHeaders.forEach { (k, v) -> header(k, v) } }
                            .build()
                        noFollowClient.newCall(getReq).execute().use { getRes ->
                            if (getRes.code in listOf(301, 302, 303, 307, 308)) {
                                val loc = getRes.header("Location")?.trim().orEmpty()
                                if (loc.isNotBlank()) {
                                    nextLoc = runCatching {
                                        java.net.URL(java.net.URL(currentUrl), loc).toString()
                                    }.getOrNull()
                                }
                            }
                        }
                    }
                }
                val resolved = nextLoc?.takeIf { it.startsWith("http", ignoreCase = true) && visited.add(it) }
                    ?: return@repeat
                currentUrl = resolved
            }
            if (currentUrl != url) {
                val now = System.currentTimeMillis()
                redirectCache[url.trim()] = RedirectCacheEntry(currentUrl, now)
                return currentUrl
            }
        } catch (_: Throwable) {
        }
        return if (currentUrl != url) currentUrl else null
    }

    private fun prefetchHeadBytes(url: String, safeHeaders: Map<String, String>, maxBytes: Int) {
        if (headByteCache.get(url) != null) return
        try {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Range", "bytes=0-${maxBytes - 1}")
                .header("X-Avo-Probe", "1")
                .apply { safeHeaders.forEach { (k, v) -> header(k, v) } }
                .build()
            PlayerPlaybackNetworking.probeHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful && res.code != 206) return
                val body = res.body ?: return
                val buf = ByteArray(maxBytes)
                var total = 0
                body.byteStream().use { input ->
                    while (total < maxBytes) {
                        val read = input.read(buf, total, maxBytes - total)
                        if (read <= 0) break
                        total += read
                    }
                }
                if (total > 0) {
                    val copy = if (total == buf.size) buf else buf.copyOf(total)
                    headByteCache.put(url, copy)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun warmTailRangeProbe(url: String, safeHeaders: Map<String, String>) {
        try {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Range", "bytes=-$TAIL_PREWARM_BYTES")
                .header("X-Avo-Probe", "1")
                .apply { safeHeaders.forEach { (k, v) -> header(k, v) } }
                .build()
            PlayerPlaybackNetworking.probeHttpClient.newCall(req).execute().use { res ->
                res.body?.close()
            }
        } catch (_: Throwable) {
        }
    }

    private fun loadPersistedHealth() {
        val raw = prefs?.getString(PREFS_KEY_HOSTS, null) ?: return
        runCatching {
            val root = JSONObject(raw)
            val now = System.currentTimeMillis()
            val keys = root.keys()
            while (keys.hasNext()) {
                val host = keys.next()
                val obj = root.optJSONObject(host) ?: continue
                val lastMs = obj.optLong("ts", 0L)
                // Expire stale stats older than 14 days
                if (lastMs > 0L && now - lastMs > 14L * 24L * 60L * 60L * 1000L) continue
                hostHealth[host] = HostHealthSnapshot(
                    ewmaLatencyMs = obj.optLong("ewma", 0L).coerceIn(0L, 30_000L),
                    successes = obj.optInt("ok", 0).coerceAtLeast(0),
                    failures = obj.optInt("fail", 0).coerceAtLeast(0),
                    consecutiveFailures = obj.optInt("streak", 0).coerceIn(0, 8),
                    cooldownUntilMs = obj.optLong("cool", 0L).coerceAtLeast(0L),
                    lastUpdatedMs = lastMs
                )
            }
        }
    }

    private fun schedulePersistHealth() {
        val p = prefs ?: return
        if (!persistScheduled.compareAndSet(false, true)) return
        workerPool.execute {
            try {
                Thread.sleep(6_000L)
                persistScheduled.set(false)
                val out = JSONObject()
                hostHealth.entries
                    .sortedByDescending { it.value.lastUpdatedMs }
                    .take(MAX_PERSISTED_HOSTS)
                    .forEach { (host, snap) ->
                        out.put(
                            host,
                            JSONObject().apply {
                                put("ewma", snap.ewmaLatencyMs)
                                put("ok", snap.successes)
                                put("fail", snap.failures)
                                put("streak", snap.consecutiveFailures)
                                put("cool", snap.cooldownUntilMs)
                                put("ts", snap.lastUpdatedMs)
                            }
                        )
                    }
                p.edit().putString(PREFS_KEY_HOSTS, out.toString()).apply()
            } catch (_: Throwable) {
                persistScheduled.set(false)
            }
        }
    }
}
