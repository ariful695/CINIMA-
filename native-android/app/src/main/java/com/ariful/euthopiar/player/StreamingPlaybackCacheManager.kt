package com.ariful.euthopiar.player

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Prebuffering, disk SimpleCache, shared BandwidthMeter & RAM-aware ExoPlayer LoadControl manager:
 * - Persistent LRU stream_cache (64MB-350MB) initialized off main thread for zero-jank launch
 * - Shared DefaultBandwidthMeter so HLS/DASH starts on the optimal bitrate immediately
 * - Fast-start DefaultLoadControl (450ms VOD / 250ms Live) with deep sustained buffer
 * - Recursive HLS prewarming (master -> variant -> first segment CDN host TLS+DNS warmup)
 */
@OptIn(UnstableApi::class)
object StreamingPlaybackCacheManager {

    private const val MIN_CACHE_SIZE_BYTES = 64L * 1024L * 1024L
    private const val MAX_CACHE_SIZE_BYTES = 2048L * 1024L * 1024L
    private const val DEFAULT_CACHE_SIZE_BYTES = 500L * 1024L * 1024L
    private const val PREWARM_DEDUP_MS = 30_000L

    @Volatile
    private var configuredMaxCacheSizeBytes: Long = DEFAULT_CACHE_SIZE_BYTES

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var databaseProvider: StandaloneDatabaseProvider? = null

    @Volatile
    private var sharedBandwidthMeter: DefaultBandwidthMeter? = null

    private val prebufferWarmExecutor = Executors.newFixedThreadPool(4)
    private val recentPrewarms = ConcurrentHashMap<String, Long>()
    private val lastTransferBytes = AtomicLong(0L)
    private val lastTransferWindowMs = AtomicLong(System.currentTimeMillis())

    @Volatile
    var currentThroughputKbps: Long = 0L
        private set

    fun configureMaxSizeBytes(bytes: Long) {
        configuredMaxCacheSizeBytes = bytes.coerceIn(MIN_CACHE_SIZE_BYTES, MAX_CACHE_SIZE_BYTES)
    }

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: run {
            val cacheDir = File(context.applicationContext.cacheDir, "stream_cache")
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val dbProvider = databaseProvider ?: StandaloneDatabaseProvider(context.applicationContext).also {
                databaseProvider = it
            }
            val evictor = LeastRecentlyUsedCacheEvictor(configuredMaxCacheSizeBytes)
            SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
        }
    }

    @Synchronized
    fun getBandwidthMeter(context: Context): DefaultBandwidthMeter {
        return sharedBandwidthMeter ?: DefaultBandwidthMeter.Builder(context.applicationContext)
            .setResetOnNetworkTypeChange(true)
            .build()
            .also { sharedBandwidthMeter = it }
    }

    /** Pre-initializes SimpleCache & BandwidthMeter off the main UI thread so player startup has zero disk I/O stall. */
    fun warmCacheAsync(context: Context) {
        val appCtx = context.applicationContext
        prebufferWarmExecutor.execute {
            runCatching {
                getCache(appCtx)
                getBandwidthMeter(appCtx)
            }
        }
    }

    fun createCacheDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory
    ): CacheDataSource.Factory {
        val cache = getCache(context)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun buildAdaptiveLoadControl(
        context: Context,
        bufferMbPref: Int,
        isLive: Boolean,
        startupPrebufferSeconds: Int = 1
    ): DefaultLoadControl {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val memClassMb = am?.memoryClass ?: 256
        val isLowRam = (am?.isLowRamDevice == true) || memClassMb <= 192 || memInfo.lowMemory

        val targetRamMb = if (isLowRam) {
            bufferMbPref.coerceIn(24, 64)
        } else {
            bufferMbPref.coerceIn(32, 128)
        }
        val targetBufferBytes = targetRamMb * 1024 * 1024
        val minBufferMs = when {
            isLive -> 5_000
            isLowRam -> 8_000
            else -> 10_000
        }
        val maxBufferMs = when {
            isLive -> 18_000
            else -> (bufferMbPref * 1_000).coerceIn(28_000, 90_000)
        }
        val startupMs = if (startupPrebufferSeconds <= 2) 250 else (startupPrebufferSeconds.coerceIn(1, 15) * 1_000)
        val playStartMs = if (isLive) 600 else startupMs
        val rebufferMs = if (isLive) 1_500 else (playStartMs + 550).coerceAtMost(2_200)

        return DefaultLoadControl.Builder()
            .setTargetBufferBytes(targetBufferBytes)
            .setBufferDurationsMs(minBufferMs, maxBufferMs, playStartMs, rebufferMs)
            .setBackBuffer(if (isLive) 6_000 else 15_000, !isLive)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }

    fun createThroughputListener(): TransferListener {
        return object : TransferListener {
            override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
                if (!isNetwork || bytesTransferred <= 0) return
                val total = lastTransferBytes.addAndGet(bytesTransferred.toLong())
                val now = System.currentTimeMillis()
                val prev = lastTransferWindowMs.get()
                val elapsed = now - prev
                if (elapsed >= 600L && lastTransferWindowMs.compareAndSet(prev, now)) {
                    val sampleBytes = lastTransferBytes.getAndSet(0L)
                    val sampleKbps = ((sampleBytes * 1000L) / elapsed.coerceAtLeast(1L) / 1024L).coerceAtLeast(1L)
                    currentThroughputKbps = if (currentThroughputKbps == 0L) {
                        sampleKbps
                    } else {
                        ((currentThroughputKbps * 6L) + (sampleKbps * 4L)) / 10L
                    }
                } else if (total > 0L && currentThroughputKbps == 0L && elapsed >= 150L) {
                    currentThroughputKbps = ((total * 1000L) / elapsed.coerceAtLeast(1L) / 1024L).coerceAtLeast(1L)
                }
            }
            override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
        }
    }

    private fun extractFirstHlsFollowUpUrl(playlistText: String, basePlaylistUrl: String): Pair<String, Boolean>? {
        val lines = playlistText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        var isMaster = false
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                isMaster = true
                continue
            }
            if (!line.startsWith("#") && isMaster) {
                val resolved = runCatching { URL(URL(basePlaylistUrl), line).toString() }.getOrNull()
                if (!resolved.isNullOrBlank()) return resolved to true
            }
            if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                val uriMatch = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                if (!uriMatch.isNullOrBlank()) {
                    val resolved = runCatching { URL(URL(basePlaylistUrl), uriMatch).toString() }.getOrNull()
                    if (!resolved.isNullOrBlank()) return resolved to false
                }
            }
        }
        val firstMedia = lines.firstOrNull { !it.startsWith("#") } ?: return null
        val resolved = runCatching { URL(URL(basePlaylistUrl), firstMedia).toString() }.getOrNull() ?: return null
        return resolved to false
    }

    private fun warmHttpHead(url: String, safeHeaders: Map<String, String>, maxBytes: Int): ByteArray? {
        return try {
            val reqBuilder = Request.Builder()
                .url(url.substringBefore('#'))
                .get()
                .header("Range", "bytes=0-${maxBytes - 1}")
            safeHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
            PlayerPlaybackNetworking.probeHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful && res.code != 206) return null
                val buf = ByteArray(16 * 1024)
                val out = ByteArrayOutputStream()
                var readTotal = 0
                res.body?.byteStream()?.use { stream ->
                    while (readTotal < maxBytes) {
                        val r = stream.read(buf)
                        if (r <= 0) break
                        val take = minOf(r, maxBytes - readTotal)
                        out.write(buf, 0, take)
                        readTotal += take
                    }
                }
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Background prebuffer warm-up: opens TCP/TLS sockets & DNS entries via shared ConnectionPool,
     * prefetches initial 256KB head, and follows HLS master -> variant -> first segment CDN host
     * so ExoPlayer sees 0ms connection setup on both manifest and video CDN.
     */
    fun prebufferHeadAsync(rawUrl: String, headers: Map<String, String> = emptyMap()) {
        val (cleanUrl, merged) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, headers)
        if (!cleanUrl.startsWith("http", true)) return
        if (cleanUrl.contains("/api/torrent/stream", true) || cleanUrl.contains("remux=1", true)) return

        val now = System.currentTimeMillis()
        val prev = recentPrewarms[cleanUrl]
        if (prev != null && now - prev < PREWARM_DEDUP_MS) return
        recentPrewarms[cleanUrl] = now

        prebufferWarmExecutor.execute {
            try {
                val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(merged)
                val headBytes = warmHttpHead(cleanUrl, safeHeaders, 256 * 1024) ?: return@execute
                if (headBytes.size < 7) return@execute
                val headPrefix = String(headBytes, 0, minOf(headBytes.size, 32), Charsets.US_ASCII)
                if (!headPrefix.contains("#EXTM3U", ignoreCase = true)) return@execute

                // Follow HLS playlist up to 2 hops (Master -> Variant -> First segment / init)
                val playlistText = String(headBytes, Charsets.UTF_8)
                val firstHop = extractFirstHlsFollowUpUrl(playlistText, cleanUrl) ?: return@execute
                if (firstHop.second) {
                    val variantBytes = warmHttpHead(firstHop.first, safeHeaders, 128 * 1024) ?: return@execute
                    val variantText = String(variantBytes, Charsets.UTF_8)
                    val segHop = extractFirstHlsFollowUpUrl(variantText, firstHop.first) ?: return@execute
                    warmHttpHead(segHop.first, safeHeaders, 192 * 1024)
                } else {
                    warmHttpHead(firstHop.first, safeHeaders, 192 * 1024)
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun prewarmTorrentAsync(torrentStreamUrl: String) {
        val cleanUrl = torrentStreamUrl.trim()
        if (!cleanUrl.contains("/api/torrent/stream", true)) return
        val now = System.currentTimeMillis()
        val prev = recentPrewarms[cleanUrl]
        if (prev != null && now - prev < PREWARM_DEDUP_MS) return
        recentPrewarms[cleanUrl] = now

        prebufferWarmExecutor.execute {
            runCatching {
                val uri = Uri.parse(cleanUrl)
                val auth = uri.authority ?: return@runCatching
                val scheme = uri.scheme ?: "https"
                val q = uri.encodedQuery.orEmpty()
                val prepareUrl = "$scheme://$auth/api/torrent/prepare?$q"
                val req = Request.Builder()
                    .url(prepareUrl)
                    .get()
                    .build()
                PlayerPlaybackNetworking.probeHttpClient.newCall(req).execute().close()
            }
        }
    }

    fun isManifestPlaylistUrl(url: String): Boolean {
        val low = url.lowercase()
        return low.contains(".m3u8") || low.contains(".mpd") || low.contains("chunklist")
    }

    fun clearP2pTempCache(context: Context) {
        val cacheRoot = context.applicationContext.cacheDir
        listOf("p2p_cache", "torrent_cache", "p2p_temp").forEach { name ->
            runCatching {
                val dir = File(cacheRoot, name)
                if (dir.exists()) dir.deleteRecursively()
            }
        }
    }

    fun runMaintenanceCleanup(
        context: Context,
        autoCleanup: Boolean,
        retentionDays: Int,
        maxCacheLimitMb: Int
    ) {
        val appCtx = context.applicationContext
        val maxBytes = maxCacheLimitMb.coerceIn(250, 2048) * 1024L * 1024L
        configureMaxSizeBytes(maxBytes)
        if (!autoCleanup) return

        prebufferWarmExecutor.execute {
            runCatching {
                val now = System.currentTimeMillis()
                val cutoffMs = now - (retentionDays.coerceIn(1, 90) * 24L * 60L * 60L * 1000L)
                val targetDirs = listOf("image_cache", "http_cache", "p2p_cache", "torrent_cache", "stream_cache")
                    .map { File(appCtx.cacheDir, it) }
                    .filter { it.exists() && it.isDirectory }

                // 1) Delete expired files older than retentionDays (never touch SimpleCache db/index files)
                val candidateFiles = mutableListOf<File>()
                targetDirs.forEach { dir ->
                    dir.walkBottomUp().forEach { f ->
                        if (f.isFile && !f.name.endsWith(".uid") && !f.name.endsWith(".exi") && !f.name.endsWith(".db")) {
                            if (f.lastModified() in 1L until cutoffMs && dir.name != "stream_cache") {
                                runCatching { f.delete() }
                            } else if (dir.name != "stream_cache") {
                                candidateFiles.add(f)
                            }
                        }
                    }
                }

                // 2) Enforce max cache limit across non-SimpleCache temp directories (oldest first)
                var totalBytes = candidateFiles.sumOf { it.length().coerceAtLeast(0L) }
                if (totalBytes > maxBytes) {
                    candidateFiles.sortedBy { it.lastModified() }.forEach { f ->
                        if (totalBytes <= maxBytes) return@forEach
                        val len = f.length().coerceAtLeast(0L)
                        if (runCatching { f.delete() }.getOrDefault(false)) {
                            totalBytes -= len
                        }
                    }
                }
            }
        }
    }

    @Synchronized
    fun release() {
        try {
            simpleCache?.release()
        } catch (_: Exception) {
        }
        simpleCache = null
        databaseProvider = null
        sharedBandwidthMeter = null
    }
}
