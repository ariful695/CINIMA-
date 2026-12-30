package com.ariful.euthopiar.player

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Prebuffering, disk SimpleCache, shared BandwidthMeter & RAM-aware ExoPlayer LoadControl manager:
 * - Persistent LRU stream_cache (64MB-350MB) initialized off main thread for zero-jank launch
 * - Shared DefaultBandwidthMeter so HLS/DASH starts on the optimal bitrate immediately
 * - Fast-start DefaultLoadControl (450ms VOD / 250ms Live) with deep sustained buffer
 * - Recursive HLS prewarming + exact Resume Moment downloading (HLS segments into SimpleCache & MP4/MKV byte slices on disk)
 */
@OptIn(UnstableApi::class)
object StreamingPlaybackCacheManager {

    private const val MIN_CACHE_SIZE_BYTES = 64L * 1024L * 1024L
    private const val MAX_CACHE_SIZE_BYTES = 2048L * 1024L * 1024L
    private const val DEFAULT_CACHE_SIZE_BYTES = 512L * 1024L * 1024L
    private const val MOMENT_MAX_AGE_MS = 4L * 60L * 60L * 1000L
    private const val PREWARM_DEDUP_MS = 60_000L
    private const val MOMENT_PREFETCH_COOLDOWN_MS = 120_000L
    private const val MAX_MOMENT_FOLDERS = 16
    private const val PROGRESSIVE_HEAD_TAIL_BYTES = 1024 * 1024
    private const val PROGRESSIVE_MOMENT_SLICE_BYTES = 2560 * 1024
    private const val CONTINUATION_PREFETCH_BYTES = 768 * 1024
    private const val DEFAULT_INITIAL_BITRATE_ESTIMATE = 6_500_000L

    @Volatile
    private var configuredMaxCacheSizeBytes: Long = DEFAULT_CACHE_SIZE_BYTES

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var databaseProvider: StandaloneDatabaseProvider? = null

    @Volatile
    private var sharedBandwidthMeter: DefaultBandwidthMeter? = null

    private val prebufferWarmExecutor = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "StreamWarm").apply { isDaemon = true }
    }
    private val maintenanceExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "CacheMaint").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }
    private val recentPrewarms = ConcurrentHashMap<String, Long>()
    private val recentMomentPrefetches = ConcurrentHashMap<String, Pair<Long, Long>>() // urlKey -> (resumeMs, atMs)
    private val momentMemoryIndex = ConcurrentHashMap<String, MomentDiskEntry>()
    private val lastTransferBytes = AtomicLong(0L)
    private val lastTransferWindowMs = AtomicLong(System.currentTimeMillis())

    @Volatile
    var isActivePlaybackStreaming: Boolean = false
        private set

    fun setActivePlaybackStreaming(active: Boolean) {
        isActivePlaybackStreaming = active
        if (!active) {
            lastTransferBytes.set(0L)
            lastTransferWindowMs.set(System.currentTimeMillis())
        }
    }

    private fun shouldDeferBackgroundWarmup(): Boolean {
        return isActivePlaybackStreaming || isActivelyReceivingBytes(maxIdleMs = 4_500L)
    }

    private data class CachedByteSlice(
        val start: Long,
        val endExclusive: Long,
        val file: File
    )

    private data class MomentDiskEntry(
        val totalLength: Long,
        val slices: List<CachedByteSlice>,
        val savedAtMs: Long
    )

    @Volatile
    var currentThroughputKbps: Long = 0L
        private set

    @Volatile
    private var lastByteReceivedAtMs: Long = 0L

    fun isActivelyReceivingBytes(maxIdleMs: Long = 3_500L): Boolean {
        val last = lastByteReceivedAtMs
        return last > 0L && (System.currentTimeMillis() - last) <= maxIdleMs && currentThroughputKbps > 20L
    }

    fun configureMaxSizeBytes(bytes: Long) {
        configuredMaxCacheSizeBytes = bytes.coerceIn(MIN_CACHE_SIZE_BYTES, MAX_CACHE_SIZE_BYTES)
    }

    @Synchronized
    fun getCache(context: Context): SimpleCache? {
        simpleCache?.let { return it }
        val appCtx = context.applicationContext
        val cacheDir = File(appCtx.cacheDir, "stream_cache")
        for (attempt in 0..1) {
            try {
                if (!cacheDir.exists()) cacheDir.mkdirs()
                val dbProvider = databaseProvider ?: StandaloneDatabaseProvider(appCtx).also {
                    databaseProvider = it
                }
                val evictor = LeastRecentlyUsedCacheEvictor(configuredMaxCacheSizeBytes)
                return SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
            } catch (_: Throwable) {
                simpleCache = null
                if (attempt == 0) {
                    runCatching {
                        databaseProvider = null
                        cacheDir.listFiles()?.forEach { f ->
                            if (f.name.endsWith(".uid") || f.name.endsWith(".exi") || f.name.startsWith("cached_content_index")) {
                                f.delete()
                            }
                        }
                    }
                }
            }
        }
        return null
    }

    @Synchronized
    fun getBandwidthMeter(context: Context): DefaultBandwidthMeter {
        return sharedBandwidthMeter ?: DefaultBandwidthMeter.Builder(context.applicationContext)
            .setInitialBitrateEstimate(DEFAULT_INITIAL_BITRATE_ESTIMATE)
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

    fun isManifestPlaylistUrl(url: String): Boolean {
        val clean = url.substringBefore('#').substringBefore('?').lowercase()
        val full = url.lowercase()
        return clean.endsWith(".m3u8") ||
            clean.endsWith(".m3u") ||
            clean.endsWith(".mpd") ||
            clean.endsWith("/master.txt") ||
            clean.endsWith("/playlist.txt") ||
            (clean.contains("ferb.st/") && clean.endsWith(".txt")) ||
            full.contains(".m3u8?") ||
            full.contains(".mpd?") ||
            full.contains("format=m3u8") ||
            full.contains("chunklist")
    }

    /**
     * Never serve or store HLS/DASH playlists inside SimpleCache: master/variant playlists often reuse
     * static URLs while issuing short-lived segment tokens, so reading a cached playlist days or hours
     * later causes every segment request to fail with 403/410. Media segments still use SimpleCache.
     */
    private class ManifestBypassCacheDataSource(
        private val cacheDs: DataSource,
        private val directDs: DataSource
    ) : DataSource {
        private var activeDs: DataSource = directDs
        private val listeners = mutableListOf<TransferListener>()

        override fun addTransferListener(transferListener: TransferListener) {
            listeners.add(transferListener)
            cacheDs.addTransferListener(transferListener)
            directDs.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val uriStr = dataSpec.uri.toString()
            activeDs = if (isManifestPlaylistUrl(uriStr) || dataSpec.uri.scheme.equals("file", true) || dataSpec.uri.scheme.equals("content", true)) {
                directDs
            } else {
                cacheDs
            }
            return activeDs.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            activeDs.read(buffer, offset, length)

        override fun getUri(): Uri? = activeDs.uri

        override fun getResponseHeaders(): Map<String, List<String>> = activeDs.responseHeaders

        override fun close() {
            runCatching { activeDs.close() }
        }
    }

    fun createCacheDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory,
        allowBlockingInit: Boolean = false
    ): DataSource.Factory {
        val cache = if (allowBlockingInit) {
            getCache(context)
        } else {
            simpleCache ?: run {
                warmCacheAsync(context)
                return upstreamFactory
            }
        }
        if (cache == null) return upstreamFactory
        val cacheDsFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DataSource.Factory {
            ManifestBypassCacheDataSource(
                cacheDs = cacheDsFactory.createDataSource(),
                directDs = upstreamFactory.createDataSource()
            )
        }
    }

    /**
     * Wraps a progressive (MP4/MKV) DataSource.Factory with lock-free cached Resume Moment slice playback.
     * Pre-downloaded container head/tail + resume moment slices play in <1ms from disk while network catches up seamlessly.
     */
    fun wrapProgressiveWithResumeMoments(
        context: Context,
        upstreamFactory: DataSource.Factory
    ): DataSource.Factory {
        val appCtx = context.applicationContext
        return DataSource.Factory {
            MomentAwareDataSource(appCtx, upstreamFactory.createDataSource())
        }
    }

    private fun canonicalMomentKey(rawUrl: String): String {
        val (clean, _) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl)
        val noFrag = clean.substringBefore('#').trim()
        val digest = MessageDigest.getInstance("SHA-256").digest(noFrag.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    private fun loadMomentDiskEntry(context: Context, urlStr: String): MomentDiskEntry? {
        if (PlayerPlaybackNetworking.isStreamUrlLikelyExpired(urlStr)) return null
        val key = canonicalMomentKey(urlStr)
        val now = System.currentTimeMillis()
        momentMemoryIndex[key]?.let { mem ->
            if (now - mem.savedAtMs <= MOMENT_MAX_AGE_MS && mem.slices.all { it.file.exists() && it.file.length() > 0L }) {
                return mem
            }
            momentMemoryIndex.remove(key)
        }
        val dir = File(File(context.applicationContext.cacheDir, "resume_moments"), key)
        val metaFile = File(dir, "meta.txt")
        if (!metaFile.exists()) return null
        if (now - metaFile.lastModified() > MOMENT_MAX_AGE_MS) {
            runCatching { dir.deleteRecursively() }
            return null
        }
        return try {
            val lines = metaFile.readLines().map { it.trim() }.filter { it.isNotEmpty() }
            val totalLength = lines.firstOrNull()?.toLongOrNull() ?: return null
            if (totalLength <= 0L) return null
            val slices = mutableListOf<CachedByteSlice>()
            for (line in lines.drop(1)) {
                val parts = line.split(':')
                if (parts.size == 3) {
                    val fileName = parts[0]
                    val start = parts[1].toLongOrNull() ?: continue
                    val len = parts[2].toLongOrNull() ?: continue
                    val f = File(dir, fileName)
                    if (f.exists() && f.length() >= len && len > 0L) {
                        slices.add(CachedByteSlice(start, start + len, f))
                    }
                }
            }
            if (slices.isEmpty()) return null
            MomentDiskEntry(totalLength, slices, metaFile.lastModified()).also {
                momentMemoryIndex[key] = it
            }
        } catch (_: Throwable) {
            null
        }
    }

    private class MomentAwareDataSource(
        private val context: Context,
        private val upstream: DataSource
    ) : DataSource {
        private val transferListeners = mutableListOf<TransferListener>()
        private var currentSpec: DataSpec? = null
        private var activeRaf: RandomAccessFile? = null
        private var activeSliceEnd: Long = 0L
        private var currentPosition: Long = 0L
        private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
        private var upstreamOpened: Boolean = false
        private var activeEntry: MomentDiskEntry? = null
        private var lastOpenUri: Uri? = null

        @Volatile
        private var continuationData: ByteArray? = null

        @Volatile
        private var continuationStart: Long = -1L

        @Volatile
        private var continuationReadPos: Int = 0

        @Volatile
        private var continuationScheduledStart: Long = -1L

        override fun addTransferListener(transferListener: TransferListener) {
            transferListeners.add(transferListener)
            upstream.addTransferListener(transferListener)
        }

        private fun triggerContinuationPrefetch(
            urlStr: String,
            specHeaders: Map<String, String>,
            rangeStart: Long,
            totalLength: Long
        ) {
            if (rangeStart <= 0L || rangeStart >= totalLength || continuationScheduledStart == rangeStart) return
            continuationScheduledStart = rangeStart
            val rangeEnd = minOf(totalLength - 1L, rangeStart + CONTINUATION_PREFETCH_BYTES.toLong() - 1L)
            if (rangeEnd < rangeStart) return
            prebufferWarmExecutor.execute {
                runCatching {
                    val (cleanUrl, inlineHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(urlStr)
                    val mergedHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(inlineHeaders + specHeaders)
                    val reqBuilder = Request.Builder()
                        .url(cleanUrl)
                        .header("Range", "bytes=$rangeStart-$rangeEnd")
                        .header("Accept-Encoding", "identity")
                    mergedHeaders.forEach { (k, v) ->
                        if (!k.equals("Range", true) && !k.equals("Host", true)) {
                            runCatching { reqBuilder.header(k, v) }
                        }
                    }
                    if (mergedHeaders.keys.none { it.equals("User-Agent", true) }) {
                        reqBuilder.header("User-Agent", PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT)
                    }
                    PlayerPlaybackNetworking.streamingHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                        if (res.code == 206 || (res.code == 200 && rangeStart == 0L)) {
                            val bytes = res.body?.bytes()
                            if (bytes != null && bytes.isNotEmpty() && continuationScheduledStart == rangeStart) {
                                continuationStart = rangeStart
                                continuationReadPos = 0
                                continuationData = bytes
                            }
                        }
                    }
                }
            }
        }

        override fun open(dataSpec: DataSpec): Long {
            closeLocalOnly()
            continuationData = null
            continuationStart = -1L
            continuationReadPos = 0
            continuationScheduledStart = -1L
            upstreamOpened = false
            currentSpec = dataSpec
            lastOpenUri = dataSpec.uri
            currentPosition = dataSpec.position.coerceAtLeast(0L)

            val urlStr = dataSpec.uri.toString()
            if (urlStr.startsWith("http", true)) {
                try {
                    val entry = loadMomentDiskEntry(context, urlStr)
                    if (entry != null && currentPosition < entry.totalLength) {
                        val matchingSlice = entry.slices.firstOrNull {
                            currentPosition >= it.start && currentPosition < it.endExclusive
                        }
                        if (matchingSlice != null && matchingSlice.file.exists()) {
                            val raf = RandomAccessFile(matchingSlice.file, "r")
                            val seekOffset = (currentPosition - matchingSlice.start).coerceAtLeast(0L)
                            raf.seek(seekOffset)
                            activeRaf = raf
                            activeSliceEnd = matchingSlice.endExclusive
                            activeEntry = entry
                            val availTotal = (entry.totalLength - currentPosition).coerceAtLeast(0L)
                            val resolved = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                                minOf(dataSpec.length, availTotal)
                            } else {
                                availTotal
                            }
                            bytesRemaining = resolved
                            // Warm TLS/TCP + continuation bytes asynchronously so boundary crossing has zero stall
                            if (activeSliceEnd < entry.totalLength) {
                                triggerContinuationPrefetch(
                                    urlStr = urlStr,
                                    specHeaders = dataSpec.httpRequestHeaders,
                                    rangeStart = activeSliceEnd,
                                    totalLength = entry.totalLength
                                )
                            }
                            return resolved
                        }
                    }
                } catch (_: Throwable) {
                    closeLocalOnly()
                }
            }

            upstreamOpened = true
            return upstream.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

            val raf = activeRaf
            if (raf != null && currentPosition < activeSliceEnd) {
                try {
                    val sliceAvail = (activeSliceEnd - currentPosition).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    val maxRead = if (bytesRemaining > 0L) {
                        minOf(length, sliceAvail, bytesRemaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    } else {
                        minOf(length, sliceAvail)
                    }
                    if (maxRead > 0) {
                        val n = raf.read(buffer, offset, maxRead)
                        if (n > 0) {
                            currentPosition += n
                            if (bytesRemaining > 0L) bytesRemaining -= n
                            return n
                        }
                    }
                } catch (_: Throwable) {
                    // Fall through cleanly to continuation buffer or upstream socket if cached slice read fails
                }
                closeLocalOnly()
                if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
            }

            // Consume asynchronously pre-warmed continuation bytes before opening upstream Range socket
            val prefetched = continuationData
            if (prefetched != null && continuationStart >= 0L && !upstreamOpened) {
                val expectedOffset = (currentPosition - continuationStart).toInt()
                if (expectedOffset in 0 until prefetched.size) {
                    val avail = prefetched.size - expectedOffset
                    val maxCopy = if (bytesRemaining > 0L) {
                        minOf(length, avail, bytesRemaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    } else {
                        minOf(length, avail)
                    }
                    if (maxCopy > 0) {
                        System.arraycopy(prefetched, expectedOffset, buffer, offset, maxCopy)
                        currentPosition += maxCopy
                        continuationReadPos = expectedOffset + maxCopy
                        if (bytesRemaining > 0L) bytesRemaining -= maxCopy
                        if (continuationReadPos >= prefetched.size) {
                            continuationData = null
                        }
                        return maxCopy
                    }
                } else {
                    continuationData = null
                }
            }

            if (!upstreamOpened) {
                if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
                val spec = currentSpec ?: return C.RESULT_END_OF_INPUT
                val nextSpec = spec.buildUpon()
                    .setPosition(currentPosition)
                    .setLength(if (bytesRemaining > 0L) bytesRemaining else C.LENGTH_UNSET.toLong())
                    .build()
                upstreamOpened = true
                val upstreamLen = upstream.open(nextSpec)
                if (bytesRemaining < 0L && upstreamLen > 0L) {
                    bytesRemaining = upstreamLen
                }
            }

            val n = upstream.read(buffer, offset, length)
            if (n > 0) {
                currentPosition += n
                if (bytesRemaining > 0L) {
                    bytesRemaining = (bytesRemaining - n).coerceAtLeast(0L)
                }
            }
            return n
        }

        override fun getUri(): Uri? {
            return if (upstreamOpened) (upstream.uri ?: lastOpenUri) else lastOpenUri
        }

        override fun getResponseHeaders(): Map<String, List<String>> {
            if (upstreamOpened) return upstream.responseHeaders
            val total = activeEntry?.totalLength ?: return emptyMap()
            val pos = currentSpec?.position?.coerceAtLeast(0L) ?: 0L
            val headers = LinkedHashMap<String, List<String>>(4)
            headers["Accept-Ranges"] = listOf("bytes")
            val avail = (total - pos).coerceAtLeast(0L)
            headers["Content-Length"] = listOf((if (pos > 0L) avail else total).toString())
            if (pos > 0L && total > 0L && pos < total) {
                val rangeEnd = (total - 1L).coerceAtLeast(pos)
                headers["Content-Range"] = listOf("bytes $pos-$rangeEnd/$total")
            }
            return headers
        }

        override fun close() {
            closeLocalOnly()
            continuationData = null
            continuationStart = -1L
            continuationScheduledStart = -1L
            if (upstreamOpened) {
                upstreamOpened = false
                runCatching { upstream.close() }
            }
        }

        private fun closeLocalOnly() {
            runCatching { activeRaf?.close() }
            activeRaf = null
            activeSliceEnd = 0L
        }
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
        val is32BitDevice = Build.SUPPORTED_64_BIT_ABIS.isEmpty()
        val isLowRam = is32BitDevice || (am?.isLowRamDevice == true) || memClassMb <= 192 || memInfo.lowMemory

        // Safe memory cap prevents OutOfMemoryError crashes on 32-bit Android devices while allowing deep 96MB read-ahead on 64-bit
        val targetRamMb = if (isLowRam) {
            bufferMbPref.coerceIn(24, 28)
        } else {
            bufferMbPref.coerceIn(48, 96)
        }
        val targetBufferBytes = targetRamMb * 1024 * 1024
        val minBufferMs = when {
            isLive -> 8_000
            isLowRam -> 28_000
            else -> 45_000
        }
        val maxBufferMs = when {
            isLive -> 32_000
            else -> (bufferMbPref * 1_600).coerceIn(90_000, 160_000)
        }
        val startupMs = if (startupPrebufferSeconds <= 1) 450 else (startupPrebufferSeconds.coerceIn(1, 15) * 1_000)
        val playStartMs = if (isLive) 400 else startupMs
        val rebufferMs = if (isLive) 1_100 else (playStartMs + 1_150).coerceIn(1_600, 3_000)

        return DefaultLoadControl.Builder()
            .setTargetBufferBytes(targetBufferBytes)
            .setBufferDurationsMs(minBufferMs, maxBufferMs, playStartMs, rebufferMs)
            .setBackBuffer(if (isLive) 8_000 else 30_000, !isLive)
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
                lastByteReceivedAtMs = now
                val prev = lastTransferWindowMs.get()
                val elapsed = now - prev
                if (elapsed > 4_000L && lastTransferWindowMs.compareAndSet(prev, now)) {
                    // Reset idle pause gaps so buffered pause intervals do not drag down active speed readings
                    lastTransferBytes.set(bytesTransferred.toLong())
                    return
                }
                if (elapsed >= 600L && lastTransferWindowMs.compareAndSet(prev, now)) {
                    val sampleBytes = lastTransferBytes.getAndSet(0L)
                    // 1 Byte = 8 bits; bytes/ms == KB/s * 1.024, so (bytes * 8 / elapsedMs) gives true kbps (kilobits/sec)
                    val sampleKbps = ((sampleBytes * 8L) / elapsed.coerceAtLeast(1L)).coerceAtLeast(1L)
                    currentThroughputKbps = if (currentThroughputKbps == 0L) {
                        sampleKbps
                    } else {
                        ((currentThroughputKbps * 6L) + (sampleKbps * 4L)) / 10L
                    }
                } else if (total >= 8_192L && currentThroughputKbps == 0L && elapsed >= 150L) {
                    currentThroughputKbps = ((total * 8L) / elapsed.coerceAtLeast(1L)).coerceAtLeast(1L)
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

    private fun downloadHttpRange(
        url: String,
        safeHeaders: Map<String, String>,
        startOffset: Long,
        maxBytes: Int
    ): Pair<Long, ByteArray>? {
        return try {
            val endOffset = startOffset + maxBytes - 1L
            val reqBuilder = Request.Builder()
                .url(url.substringBefore('#'))
                .get()
                .header("Range", "bytes=$startOffset-$endOffset")
            safeHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
            PlayerPlaybackNetworking.probeHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful && res.code != 206) return null
                val crHeader = res.header("Content-Range").orEmpty()
                val totalLength = Regex("/(\\d+)$").find(crHeader)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    ?: if (startOffset == 0L && res.code == 200) res.header("Content-Length")?.toLongOrNull() ?: 0L else 0L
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
                totalLength to out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun warmHttpHead(url: String, safeHeaders: Map<String, String>, maxBytes: Int): ByteArray? {
        return downloadHttpRange(url, safeHeaders, 0L, maxBytes)?.second
    }

    /**
     * Downloads and persists the playback moment for the captured stream when the active player is NOT downloading:
     * - For HLS: locates the exact variant + #EXTINF segment covering resumeMs and writes playlist + init + 1 upcoming segment into SimpleCache.
     * - For progressive MP4/MKV: stores container head (128KB), tail (128KB), and a ~768KB slice around resumeMs into lock-free resume_moments disk cache.
     */
    fun prebufferResumeMomentAsync(
        context: Context,
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        resumeMs: Long = 0L,
        durationMs: Long = 0L,
        allowDuringPlayback: Boolean = false
    ) {
        if (!allowDuringPlayback && shouldDeferBackgroundWarmup()) return
        val (cleanUrl, merged) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, headers)
        if (!cleanUrl.startsWith("http", true)) return
        if (cleanUrl.contains("/api/torrent/stream", true) || cleanUrl.startsWith("inbuilt-torrent://", true) || cleanUrl.contains("127.0.0.1:", true) || cleanUrl.contains("remux=1", true)) return

        val urlKey = canonicalMomentKey(cleanUrl)
        val now = System.currentTimeMillis()
        recentMomentPrefetches[urlKey]?.let { (prevResume, prevAt) ->
            if (now - prevAt < MOMENT_PREFETCH_COOLDOWN_MS && kotlin.math.abs(resumeMs - prevResume) < 60_000L) {
                return
            }
        }
        recentMomentPrefetches[urlKey] = resumeMs to now

        val appCtx = context.applicationContext
        prebufferWarmExecutor.execute {
            if (!allowDuringPlayback && shouldDeferBackgroundWarmup()) return@execute
            try {
                val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(merged)
                val headProbe = downloadHttpRange(cleanUrl, safeHeaders, 0L, PROGRESSIVE_HEAD_TAIL_BYTES) ?: return@execute
                val (totalLength, headBytes) = headProbe
                if (headBytes.isEmpty()) return@execute

                val prefix = String(headBytes, 0, minOf(headBytes.size, 64), Charsets.US_ASCII)
                    .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                if (prefix.startsWith("#EXTM3U", ignoreCase = true)) {
                    cacheHlsMomentIntoSimpleCache(appCtx, cleanUrl, safeHeaders, String(headBytes, Charsets.UTF_8), resumeMs)
                    return@execute
                }
                if (prefix.contains("<MPD", ignoreCase = true)) {
                    return@execute
                }

                // Progressive MP4 / MKV / WebM: save head, tail (for moov-at-end), and 768KB slice around resumeMs
                if (totalLength <= 0L) return@execute
                val rootDir = File(appCtx.cacheDir, "resume_moments")
                if (!rootDir.exists()) rootDir.mkdirs()
                val entryDir = File(rootDir, urlKey)
                if (!entryDir.exists()) entryDir.mkdirs()

                val slices = mutableListOf<CachedByteSlice>()
                val headFile = File(entryDir, "head.bin")
                headFile.writeBytes(headBytes)
                slices.add(CachedByteSlice(0L, headBytes.size.toLong(), headFile))

                if (!allowDuringPlayback && shouldDeferBackgroundWarmup()) return@execute

                if (totalLength > (PROGRESSIVE_HEAD_TAIL_BYTES * 2L)) {
                    val tailStart = (totalLength - PROGRESSIVE_HEAD_TAIL_BYTES).coerceAtLeast(headBytes.size.toLong())
                    downloadHttpRange(cleanUrl, safeHeaders, tailStart, PROGRESSIVE_HEAD_TAIL_BYTES)?.let { (_, tailBytes) ->
                        if (tailBytes.isNotEmpty()) {
                            val tailFile = File(entryDir, "tail.bin")
                            tailFile.writeBytes(tailBytes)
                            slices.add(CachedByteSlice(tailStart, tailStart + tailBytes.size, tailFile))
                        }
                    }
                }

                if (!allowDuringPlayback && shouldDeferBackgroundWarmup()) return@execute

                if (resumeMs >= 2_000L && durationMs >= 10_000L && totalLength > PROGRESSIVE_HEAD_TAIL_BYTES * 3L) {
                    val ratio = (resumeMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 0.99)
                    val estStart = ((totalLength * ratio).toLong() - (192L * 1024L))
                        .coerceIn(headBytes.size.toLong(), (totalLength - 65_536L).coerceAtLeast(headBytes.size.toLong()))
                    downloadHttpRange(cleanUrl, safeHeaders, estStart, PROGRESSIVE_MOMENT_SLICE_BYTES)?.let { (_, sliceBytes) ->
                        if (sliceBytes.isNotEmpty()) {
                            val momentFile = File(entryDir, "moment.bin")
                            momentFile.writeBytes(sliceBytes)
                            slices.add(CachedByteSlice(estStart, estStart + sliceBytes.size, momentFile))
                        }
                    }
                }

                val metaContent = buildString {
                    appendLine(totalLength)
                    slices.forEach { s ->
                        appendLine("${s.file.name}:${s.start}:${s.endExclusive - s.start}")
                    }
                }
                File(entryDir, "meta.txt").writeText(metaContent)
                momentMemoryIndex[urlKey] = MomentDiskEntry(totalLength, slices, System.currentTimeMillis())

                // Prune oldest moment folders beyond MAX_MOMENT_FOLDERS
                val allDirs = rootDir.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() }.orEmpty()
                if (allDirs.size > MAX_MOMENT_FOLDERS) {
                    allDirs.drop(MAX_MOMENT_FOLDERS).forEach { staleDir ->
                        momentMemoryIndex.remove(staleDir.name)
                        runCatching { staleDir.deleteRecursively() }
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun cacheHlsMomentIntoSimpleCache(
        context: Context,
        playlistUrl: String,
        safeHeaders: Map<String, String>,
        initialText: String,
        resumeMs: Long
    ) {
        try {
            if (shouldDeferBackgroundWarmup()) return
            val okFactory = OkHttpDataSource.Factory(PlayerPlaybackNetworking.probeHttpClient)
                .setDefaultRequestProperties(safeHeaders)
            val disguisedFactory = DisguisedHlsDataSource.Factory(okFactory).apply {
                updateActiveSource(playlistUrl, safeHeaders, emptyList())
            }
            val cacheDsFactory = createCacheDataSourceFactory(context, disguisedFactory, allowBlockingInit = true)

            fun writeUrlToSimpleCache(targetUrl: String, maxBytes: Int = 4 * 1024 * 1024): String? {
                val ds = cacheDsFactory.createDataSource()
                return try {
                    val spec = DataSpec.Builder().setUri(Uri.parse(targetUrl)).build()
                    ds.open(spec)
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (total < maxBytes) {
                        val n = ds.read(buf, 0, buf.size)
                        if (n == C.RESULT_END_OF_INPUT || n <= 0) break
                        if (total < 1024 * 1024) {
                            out.write(buf, 0, minOf(n, 1024 * 1024 - total))
                        }
                        total += n
                    }
                    String(out.toByteArray(), Charsets.UTF_8)
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { ds.close() }
                }
            }

            // Cache master or media playlist into SimpleCache first
            val fetchedText = writeUrlToSimpleCache(playlistUrl, 1024 * 1024) ?: initialText
            var mediaPlaylistUrl = playlistUrl
            var mediaPlaylistText = fetchedText
            val firstHop = extractFirstHlsFollowUpUrl(fetchedText, playlistUrl)
            if (firstHop != null && firstHop.second) {
                mediaPlaylistUrl = firstHop.first
                mediaPlaylistText = writeUrlToSimpleCache(mediaPlaylistUrl, 1024 * 1024) ?: return
            }

            val lines = mediaPlaylistText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            var mapInitUrl: String? = null
            val segments = mutableListOf<Pair<Double, String>>()
            var nextSegDurSec = 6.0
            for (line in lines) {
                if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                    val uriMatch = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.getOrNull(1)
                    if (!uriMatch.isNullOrBlank()) {
                        mapInitUrl = runCatching { URL(URL(mediaPlaylistUrl), uriMatch).toString() }.getOrNull()
                    }
                } else if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                    val rawDur = line.removePrefix("#EXTINF:").substringBefore(',').trim().toDoubleOrNull()
                    if (rawDur != null && rawDur > 0.0) nextSegDurSec = rawDur
                } else if (!line.startsWith("#")) {
                    val segUrl = runCatching { URL(URL(mediaPlaylistUrl), line).toString() }.getOrNull()
                    if (!segUrl.isNullOrBlank()) {
                        segments.add(nextSegDurSec to segUrl)
                    }
                }
            }
            if (!mapInitUrl.isNullOrBlank()) {
                writeUrlToSimpleCache(mapInitUrl, 1024 * 1024)
            }
            if (segments.isEmpty() || shouldDeferBackgroundWarmup()) return

            val targetSec = (resumeMs.coerceAtLeast(0L) / 1000.0)
            var accumSec = 0.0
            var startIdx = 0
            if (targetSec > 2.0) {
                for (i in segments.indices) {
                    val segEnd = accumSec + segments[i].first
                    if (segEnd >= targetSec) {
                        startIdx = i
                        break
                    }
                    accumSec = segEnd
                    startIdx = i
                }
            }
            // Precache target segment + immediate next segment (up to 4MB each) for zero-stutter resume handoff
            writeUrlToSimpleCache(segments[startIdx].second, 4 * 1024 * 1024)
            if (startIdx + 1 < segments.size && !shouldDeferBackgroundWarmup()) {
                writeUrlToSimpleCache(segments[startIdx + 1].second, 4 * 1024 * 1024)
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Background prebuffer warm-up: opens TCP/TLS sockets & DNS entries via probe pool,
     * prefetches small 16KB head when playback is not actively saturating the link.
     */
    fun prebufferHeadAsync(rawUrl: String, headers: Map<String, String> = emptyMap()) {
        if (shouldDeferBackgroundWarmup()) return
        val (cleanUrl, merged) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, headers)
        if (!cleanUrl.startsWith("http", true)) return
        if (cleanUrl.contains("/api/torrent/stream", true) || cleanUrl.startsWith("inbuilt-torrent://", true) || cleanUrl.contains("127.0.0.1:", true) || cleanUrl.contains("remux=1", true)) return

        val now = System.currentTimeMillis()
        val prev = recentPrewarms[cleanUrl]
        if (prev != null && now - prev < PREWARM_DEDUP_MS) return
        recentPrewarms[cleanUrl] = now

        prebufferWarmExecutor.execute {
            if (shouldDeferBackgroundWarmup()) return@execute
            try {
                val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(merged)
                val headBytes = warmHttpHead(cleanUrl, safeHeaders, 16 * 1024) ?: return@execute
                if (headBytes.size < 7) return@execute
                val headPrefix = String(headBytes, 0, minOf(headBytes.size, 32), Charsets.US_ASCII)
                if (!headPrefix.contains("#EXTM3U", ignoreCase = true) || shouldDeferBackgroundWarmup()) return@execute

                // Follow HLS master -> variant playlist headers only (avoid multi-segment pre-download)
                val playlistText = String(headBytes, Charsets.UTF_8)
                val firstHop = extractFirstHlsFollowUpUrl(playlistText, cleanUrl) ?: return@execute
                if (firstHop.second) {
                    warmHttpHead(firstHop.first, safeHeaders, 16 * 1024)
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun prewarmTorrentAsync(torrentStreamUrl: String) {
        if (shouldDeferBackgroundWarmup()) return
        val cleanUrl = torrentStreamUrl.trim()
        val isInbuilt = cleanUrl.startsWith("inbuilt-torrent://", true)
        if (!isInbuilt && !cleanUrl.contains("infoHash=", true)) return
        val now = System.currentTimeMillis()
        val prev = recentPrewarms[cleanUrl]
        if (prev != null && now - prev < PREWARM_DEDUP_MS) return
        recentPrewarms[cleanUrl] = now

        prebufferWarmExecutor.execute {
            if (shouldDeferBackgroundWarmup()) return@execute
            runCatching {
                val engine = com.ariful.euthopiar.data.AvoRepository.peekTorrentEngine() ?: return@runCatching
                val parsed = engine.parseInbuiltTorrentUrl(cleanUrl) ?: return@runCatching
                engine.startPrepare(
                    rawInfoHash = parsed.first,
                    extraTrackers = parsed.third.third,
                    fileIdxParam = parsed.second,
                    season = parsed.third.first,
                    episode = parsed.third.second,
                    prebufferMb = 4
                )
            }
        }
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
        val maxBytes = maxCacheLimitMb.coerceIn(250, 4096) * 1024L * 1024L
        configureMaxSizeBytes(maxBytes)
        if (!autoCleanup) return

        maintenanceExecutor.execute {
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
