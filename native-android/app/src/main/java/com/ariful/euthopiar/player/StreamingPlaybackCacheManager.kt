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
import okhttp3.Request
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Euthopiar-inspired prebuffering, disk SimpleCache & RAM-aware ExoPlayer LoadControl manager:
 * - Persistent LRU stream_cache (64MB-350MB) for instant scrub-back & segment caching
 * - RAM-aware DefaultLoadControl scaled from device memoryClass & user buffer preference
 * - Asynchronous background prebuffering (TLS+TCP socket + initial 384KB head warmup)
 * - Live download throughput estimator (KB/s) via Media3 TransferListener
 */
@OptIn(UnstableApi::class)
object StreamingPlaybackCacheManager {

    private const val MIN_CACHE_SIZE_BYTES = 64L * 1024L * 1024L
    private const val MAX_CACHE_SIZE_BYTES = 350L * 1024L * 1024L
    private const val DEFAULT_CACHE_SIZE_BYTES = 160L * 1024L * 1024L

    @Volatile
    private var configuredMaxCacheSizeBytes: Long = DEFAULT_CACHE_SIZE_BYTES

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var databaseProvider: StandaloneDatabaseProvider? = null

    private val prebufferWarmExecutor = Executors.newFixedThreadPool(2)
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
        startupPrebufferSeconds: Int = 2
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
            isLive -> 4_000
            isLowRam -> 10_000
            else -> 12_000
        }
        val maxBufferMs = when {
            isLive -> 12_000
            else -> (bufferMbPref * 1_000).coerceIn(25_000, 90_000)
        }
        val startupMs = if (startupPrebufferSeconds <= 2) 1_500 else (startupPrebufferSeconds.coerceIn(1, 15) * 1_000)
        val playStartMs = if (isLive) 500 else startupMs
        val rebufferMs = if (isLive) 1_200 else (playStartMs + 900).coerceAtMost(6_000)

        return DefaultLoadControl.Builder()
            .setTargetBufferBytes(targetBufferBytes)
            .setBufferDurationsMs(minBufferMs, maxBufferMs, playStartMs, rebufferMs)
            .setBackBuffer(if (isLive) 4_000 else 15_000, !isLive)
            .setPrioritizeTimeOverSizeThresholds(false)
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

    /**
     * Background prebuffer warm-up: opens TCP/TLS sockets via shared ConnectionPool
     * and prefetches manifest or first 384KB range for rapid startup & instant fallback switching.
     */
    fun prebufferHeadAsync(rawUrl: String, headers: Map<String, String> = emptyMap()) {
        val (cleanUrl, merged) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, headers)
        if (!cleanUrl.startsWith("http", true)) return
        if (cleanUrl.contains("/api/torrent/stream", true) || cleanUrl.contains("remux=1", true)) return

        prebufferWarmExecutor.execute {
            try {
                val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(merged)
                val reqBuilder = Request.Builder()
                    .url(cleanUrl.substringBefore('#'))
                    .get()
                    .header("Range", "bytes=0-393215")
                safeHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
                PlayerPlaybackNetworking.probeHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                    if (res.isSuccessful || res.code == 206) {
                        val buf = ByteArray(16 * 1024)
                        var readTotal = 0
                        res.body?.byteStream()?.use { stream ->
                            while (readTotal < 384 * 1024) {
                                val r = stream.read(buf)
                                if (r <= 0) break
                                readTotal += r
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun isManifestPlaylistUrl(url: String): Boolean {
        val low = url.lowercase()
        return low.contains(".m3u8") || low.contains(".mpd") || low.contains("chunklist")
    }

    @Synchronized
    fun release() {
        try {
            simpleCache?.release()
        } catch (_: Exception) {
        }
        simpleCache = null
        databaseProvider = null
    }
}
