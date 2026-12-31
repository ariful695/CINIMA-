package com.ariful.euthopiar

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.DefaultProviders
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.brotli.BrotliInterceptor
import org.conscrypt.Conscrypt
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.security.Security
import java.util.Date
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Custom Application entry point:
 * - Installs Conscrypt BoringSSL TLS 1.3 security provider at highest JVM priority for instant HTTPS handshakes
 * - Configures high-headroom Coil ImageLoader (150MB disk cache, 25% heap memory cache, Brotli, HTTP/2 pooling)
 * - Pre-warms DoH DNS entries, Media3 SimpleCache, OkHttp 64MB HTTP disk cache, and Nuvio JS repos off the main thread
 */
class AvoApplication : Application(), ImageLoaderFactory {

    companion object {
        @Volatile
        private var appContextRef: android.content.Context? = null

        fun appContextOrNull(): android.content.Context? = appContextRef
    }

    private val startupExecutor = Executors.newFixedThreadPool(3) { r ->
        Thread(r, "AvoStartupWarmup").apply { isDaemon = true }
    }

    override fun onCreate() {
        super.onCreate()

        installSafeCrashHandler()

        // Install Conscrypt BoringSSL at priority 1 for fast TLS 1.3 session resumption across Android versions
        runCatching {
            Security.insertProviderAt(Conscrypt.newProvider(), 1)
        }

        val appCtx = applicationContext
        appContextRef = appCtx
        runCatching {
            com.ariful.euthopiar.engine.StreamAcceleratorEngine.init(appCtx)
        }
        runCatching {
            com.ariful.euthopiar.engine.WebViewCloudflareBypass.init(appCtx)
        }
        val prefs = AppPreferences(appCtx)
        runCatching {
            PlayerPlaybackNetworking.configureDohProvider(
                prefs.getSettingString("doh_provider", "CLOUDFLARE")
            )
        }
        runCatching {
            StreamingPlaybackCacheManager.runMaintenanceCleanup(
                context = appCtx,
                autoCleanup = prefs.getSettingBoolean("auto_cache_cleanup", true),
                retentionDays = prefs.getSettingInt("cache_retention_days", 7),
                maxCacheLimitMb = prefs.getSettingInt("max_cache_limit_mb", 1024)
            )
        }

        startupExecutor.execute {
            runCatching {
                PlayerPlaybackNetworking.prewarmCriticalDnsAsync()
            }
        }
        startupExecutor.execute {
            runCatching {
                StreamingPlaybackCacheManager.warmCacheAsync(appCtx)
            }
        }
        startupExecutor.execute {
            runCatching {
                AvoRepository.initHttpCache(appCtx)
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        val coilDispatcher = Dispatcher().apply {
            maxRequests = 24
            maxRequestsPerHost = 8
        }
        return ImageLoader.Builder(applicationContext)
            .components {
                add(SvgDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(applicationContext)
                    .maxSizePercent(0.16)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(applicationContext.cacheDir, "image_cache"))
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .okHttpClient {
                OkHttpClient.Builder()
                    .dispatcher(coilDispatcher)
                    .connectionPool(PlayerPlaybackNetworking.sharedConnectionPool)
                    .dns(PlayerPlaybackNetworking.playbackDns)
                    .addInterceptor(BrotliInterceptor)
                    .connectTimeout(6, TimeUnit.SECONDS)
                    .readTimeout(12, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .addInterceptor { chain ->
                        val req = chain.request()
                        val b = req.newBuilder()
                        if (req.header("User-Agent").isNullOrBlank()) {
                            b.header("User-Agent", PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT)
                        }
                        if (req.header("Accept").isNullOrBlank()) {
                            b.header("Accept", "image/avif,image/webp,image/png,image/svg+xml,image/*,*/*;q=0.8")
                        }
                        chain.proceed(b.build())
                    }
                    .build()
            }
            .allowHardware(true)
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .crossfade(100)
            .build()
    }

    private fun installSafeCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            // Known Android framework OEM bug where slow native GC finalizers kill healthy apps
            if (thread.name == "FinalizerWatchdogDaemon" && throwable is TimeoutException) {
                return@setDefaultUncaughtExceptionHandler
            }
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val report = "Time: ${Date()}\nThread: ${thread.name}\n$sw"
                File(filesDir, "last_crash.txt").writeText(report.take(32_000))
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            runCatching { Coil.imageLoader(applicationContext).memoryCache?.trimMemory(level) }
            runCatching { AvoRepository.nuvioEngine().trimWarmVmsAsync() }
        }
        @Suppress("DEPRECATION")
        if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            runCatching { Coil.imageLoader(applicationContext).memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(applicationContext).memoryCache?.clear() }
        runCatching { AvoRepository.nuvioEngine().trimWarmVmsAsync() }
    }
}
