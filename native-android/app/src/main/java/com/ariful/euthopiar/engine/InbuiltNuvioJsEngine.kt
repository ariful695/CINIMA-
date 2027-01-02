package com.ariful.euthopiar.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Base64
import com.ariful.euthopiar.data.StreamResolutionResult
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.data.SubtitleTrack
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Inbuilt on-device JavaScript scraper engine powered by QuickJS + OkHttp + Jsoup.
 * Executes Nuvio provider manifests and JS scrapers directly inside Android with zero backend.
 */
class InbuiltNuvioJsEngine(
    private val baseHttpClient: OkHttpClient
) {
    data class ScraperMeta(
        val id: String,
        val name: String,
        val filename: String,
        val description: String,
        val enabled: Boolean,
        val supportedTypes: List<String>,
        val contentLanguage: List<String>,
        val baseUrl: String,
        val version: String = "",
        val author: String = ""
    )

    data class ManifestPayload(
        val name: String,
        val version: String,
        val baseUrl: String,
        val scrapers: List<ScraperMeta>
    )

    private data class CachedEntry<T>(val fetchedAtMs: Long, val value: T)

    private data class CacheMeta(
        val etag: String = "",
        val lastModified: String = "",
        val checkedAtMs: Long = 0L,
        val version: String = ""
    )

    private sealed class ConditionalResponse {
        object NotModified : ConditionalResponse()
        data class Updated(val body: String, val etag: String, val lastModified: String) : ConditionalResponse()
        object Failed : ConditionalResponse()
    }

    @Volatile
    var onManifestUpdated: ((manifestUrl: String, payload: ManifestPayload) -> Unit)? = null

    @Volatile
    private var autoUpdateLoopStarted = false

    @Volatile
    private var lastAutoUpdateCheckMs: Long = 0L

    private val autoUpdateLock = Any()

    private val httpClient: OkHttpClient by lazy {
        baseHttpClient.newBuilder()
            .connectTimeout(3_500, TimeUnit.MILLISECONDS)
            .readTimeout(6_000, TimeUnit.MILLISECONDS)
            .writeTimeout(4_000, TimeUnit.MILLISECONDS)
            .callTimeout(7_500, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val noRedirectHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val secureRandom = SecureRandom()
    private val textClientsByTimeout = ConcurrentHashMap<Long, OkHttpClient>()

    @Volatile
    private var diskCacheRoot: File? = null
    @Volatile
    private var appContextRef: Context? = null
    private val lastMemTrimAtMs = AtomicLong(0L)
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class VmInvocationState(
        val docs: ConcurrentHashMap<Int, Document> = ConcurrentHashMap(),
        val elementsMap: ConcurrentHashMap<Int, List<Element>> = ConcurrentHashMap(),
        val sleepWaiters: ConcurrentHashMap<Int, CompletableDeferred<Boolean>> = ConcurrentHashMap(),
        val activeCalls: CopyOnWriteArrayList<okhttp3.Call> = CopyOnWriteArrayList(),
        val nextId: AtomicInteger = AtomicInteger(1),
        val logs: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf()),
        val isDisposed: AtomicBoolean = AtomicBoolean(false)
    )

    private data class WarmScriptVm(
        val scriptKey: String,
        val generation: Long,
        val quickJs: QuickJs,
        val stateRef: AtomicReference<VmInvocationState?>,
        @Volatile var lastUsedAtMs: Long = System.currentTimeMillis()
    )

    private inner class VmSlot(val index: Int) {
        val dispatcher: ExecutorCoroutineDispatcher = newSingleVmDispatcher()
        val busy = AtomicBoolean(false)
        val loadedScripts = ConcurrentHashMap.newKeySet<String>()
        val warmVms = LinkedHashMap<String, WarmScriptVm>(8, 0.75f, true)
    }

    private data class ScraperPerfStat(
        val ewmaLatencyMs: Long = 0L,
        val successes: Int = 0,
        val consecutiveFailures: Int = 0,
        val lastSuccessMs: Long = 0L,
        val quarantineUntilMs: Long = 0L
    )

    private val scriptGenerations = ConcurrentHashMap<String, AtomicLong>()
    private val globalCacheEpoch = AtomicLong(1L)
    private val scraperStats = ConcurrentHashMap<String, ScraperPerfStat>()
    private val statsDirty = AtomicBoolean(false)
    private val statsSaveScheduled = AtomicBoolean(false)

    private val is32BitProcess: Boolean = Build.SUPPORTED_64_BIT_ABIS.isEmpty()

    @Volatile
    private var isLowMemoryDevice: Boolean = is32BitProcess

    private fun currentScriptGeneration(scriptUrl: String): Long {
        val local = scriptGenerations[scriptUrl]?.get() ?: 0L
        return globalCacheEpoch.get() * 1_000_000L + local
    }

    private fun bumpScriptGeneration(scriptUrl: String) {
        scriptGenerations.computeIfAbsent(scriptUrl) { AtomicLong(0L) }.incrementAndGet()
    }

    fun initPersistence(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        WebViewCloudflareBypass.init(appCtx)
        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
        val totalMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 0L
        isLowMemoryDevice = is32BitProcess ||
            am?.isLowRamDevice == true ||
            (am?.memoryClass ?: 256) <= 192 ||
            (totalMb in 1L..3200L)

        if (diskCacheRoot != null) return
        val dir = File(appCtx.cacheDir, "nuvio_js_cache")
        runCatching {
            File(dir, "manifests").mkdirs()
            File(dir, "scripts").mkdirs()
            diskCacheRoot = dir
        }
        backgroundScope.launch {
            loadScraperStatsFromDisk()
        }
    }

    // Dedicated single-thread VM lease pool with per-slot warm QuickJS VMs:
    // Each QuickJS C JSRuntime stays strictly bound to its single owning OS thread while keeping
    // NUVIO_JS_POLYFILL_BOOTSTRAP, compiled plugin AST, and plugin-internal caches (seed/cookie/domain) warm across runs.
    // Scaled down on 32-bit/low-RAM phones to keep native JS heap allocation well under the 32-bit VAS ceiling.
    private val vmThreadSeq = AtomicInteger(1)
    // Safe bounded VM pool (4 on 32-bit/low-RAM, 6 on 64-bit) prevents native QuickJS OOM/SIGSEGV crashes
    private val vmPoolSize = if (is32BitProcess || isLowMemoryDevice) 4 else 6
    private val warmVmIdleTtlMs = 2L * 60L * 1000L
    private fun effectiveMaxWarmVmsPerSlot(): Int =
        if (is32BitProcess || isLowMemoryDevice) 1 else 2
    private val slotPermits = Semaphore(vmPoolSize)
    private val vmSlots = Array(vmPoolSize) { idx -> VmSlot(idx) }
    private val vmPoolLock = Any()

    private fun isUnderMemoryPressure(): Boolean {
        val ctx = appContextRef ?: return isLowMemoryDevice
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return isLowMemoryDevice
        val info = ActivityManager.MemoryInfo()
        runCatching { am.getMemoryInfo(info) }
        val availMb = if (info.availMem > 0L) info.availMem / (1024L * 1024L) else Long.MAX_VALUE
        return info.lowMemory || availMb < if (isLowMemoryDevice) 260L else 200L
    }

    private fun newSingleVmDispatcher(): ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "InbuiltQuickJS-${vmThreadSeq.getAndIncrement()}").apply {
                isDaemon = true
                priority = (Thread.NORM_PRIORITY - 1).coerceAtLeast(Thread.MIN_PRIORITY)
            }
        }.asCoroutineDispatcher()

    private suspend fun borrowVmSlot(scriptKey: String): VmSlot {
        slotPermits.acquire()
        synchronized(vmPoolLock) {
            val preferredIdx = (scriptKey.hashCode() and 0x7fffffff) % vmPoolSize
            val pref = vmSlots[preferredIdx]
            if (pref.busy.compareAndSet(false, true)) return pref
            for (slot in vmSlots) {
                if (scriptKey in slot.loadedScripts && slot.busy.compareAndSet(false, true)) {
                    return slot
                }
            }
            for (slot in vmSlots) {
                if (slot.busy.compareAndSet(false, true)) return slot
            }
        }
        // Should be unreachable because slotPermits == vmPoolSize, release defensively if invariant breaks
        slotPermits.release()
        throw IllegalStateException("No free QuickJS VM slot available despite holding permit")
    }

    private fun releaseVmSlot(slot: VmSlot) {
        synchronized(vmPoolLock) {
            slot.busy.set(false)
        }
        slotPermits.release()
    }

    fun trimWarmVmsAsync() {
        globalCacheEpoch.incrementAndGet()
        backgroundScope.launch {
            for (slot in vmSlots) {
                if (!slotPermits.tryAcquire()) continue
                try {
                    if (slot.busy.compareAndSet(false, true)) {
                        try {
                            withContext(slot.dispatcher + NonCancellable) {
                                slot.warmVms.values.forEach { entry ->
                                    runCatching { entry.quickJs.close() }
                                }
                                slot.warmVms.clear()
                                slot.loadedScripts.clear()
                            }
                        } finally {
                            slot.busy.set(false)
                        }
                    }
                } finally {
                    slotPermits.release()
                }
            }
        }
    }

    private fun loadScraperStatsFromDisk() {
        val root = diskCacheRoot ?: return
        val file = File(root, "scraper_stats.json")
        if (!file.exists() || !file.isFile) return
        runCatching {
            val obj = JSONObject(file.readText(StandardCharsets.UTF_8))
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val item = obj.optJSONObject(k) ?: continue
                val savedFail = item.optInt("fail", 0).coerceIn(0, 10)
                val savedQuarantine = item.optLong("q", 0L).coerceAtLeast(0L)
                scraperStats[k] = ScraperPerfStat(
                    ewmaLatencyMs = item.optLong("ewma", 0L).coerceIn(0L, 30_000L),
                    successes = item.optInt("ok", 0).coerceAtLeast(0),
                    consecutiveFailures = savedFail,
                    lastSuccessMs = item.optLong("ts", 0L).coerceAtLeast(0L),
                    quarantineUntilMs = savedQuarantine
                )
            }
        }
    }

    private fun scheduleSaveScraperStats() {
        statsDirty.set(true)
        if (!statsSaveScheduled.compareAndSet(false, true)) return
        backgroundScope.launch {
            kotlinx.coroutines.delay(12_000L)
            statsSaveScheduled.set(false)
            if (!statsDirty.compareAndSet(true, false)) return@launch
            val root = diskCacheRoot ?: return@launch
            runCatching {
                val out = JSONObject()
                scraperStats.entries.take(220).forEach { (k, v) ->
                    out.put(
                        k,
                        JSONObject().apply {
                            put("ewma", v.ewmaLatencyMs)
                            put("ok", v.successes)
                            put("fail", v.consecutiveFailures)
                            put("ts", v.lastSuccessMs)
                            if (v.quarantineUntilMs > System.currentTimeMillis()) {
                                put("q", v.quarantineUntilMs)
                            }
                        }
                    )
                }
                File(root, "scraper_stats.json").writeText(out.toString(), StandardCharsets.UTF_8)
            }
        }
    }

    private fun recordScraperSuccess(scriptKey: String, latencyMs: Long) {
        val prev = scraperStats[scriptKey]
        val clamped = latencyMs.coerceIn(50L, 20_000L)
        val nextEwma = if (prev == null || prev.ewmaLatencyMs <= 0L) {
            clamped
        } else {
            ((prev.ewmaLatencyMs * 0.65) + (clamped * 0.35)).toLong()
        }
        scraperStats[scriptKey] = ScraperPerfStat(
            ewmaLatencyMs = nextEwma,
            successes = (prev?.successes ?: 0) + 1,
            consecutiveFailures = 0,
            lastSuccessMs = System.currentTimeMillis(),
            quarantineUntilMs = 0L
        )
        scheduleSaveScraperStats()
    }

    private fun recordScraperFailure(scriptKey: String): Int {
        val prev = scraperStats[scriptKey]
        val nextFails = ((prev?.consecutiveFailures ?: 0) + 1).coerceAtMost(20)
        val nowMs = System.currentTimeMillis()
        // Ultra-conservative background cooldown so transient timeouts or busy slots
        // never hide working scrapers across movies, series, and anime.
        val quarantineMs = when {
            nextFails >= 18 -> 10L * 60L * 1000L
            nextFails >= 14 -> 3L * 60L * 1000L
            else -> 0L
        }
        val nextQuarantineUntil = if (quarantineMs > 0L) nowMs + quarantineMs else (prev?.quarantineUntilMs ?: 0L)
        scraperStats[scriptKey] = (prev ?: ScraperPerfStat()).copy(
            consecutiveFailures = nextFails,
            quarantineUntilMs = nextQuarantineUntil
        )
        scheduleSaveScraperStats()
        return nextFails
    }

    data class QuarantinedScraperEntry(
        val id: String,
        val remainingMinutes: Int,
        val failures: Int
    )

    data class ScraperHealthSummary(
        val totalTracked: Int,
        val healthyCount: Int,
        val quarantinedCount: Int,
        val topQuarantined: List<QuarantinedScraperEntry>
    )

    fun getScraperHealthSummary(): ScraperHealthSummary {
        val nowMs = System.currentTimeMillis()
        val quarantined = mutableListOf<QuarantinedScraperEntry>()
        var healthy = 0
        scraperStats.forEach { (key, stat) ->
            val qUntil = stat.quarantineUntilMs
            if (qUntil > nowMs) {
                val mins = (((qUntil - nowMs) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                val shortId = key.substringAfterLast('/').removeSuffix(".js").ifBlank { key }
                quarantined.add(QuarantinedScraperEntry(shortId, mins, stat.consecutiveFailures))
            } else if (stat.successes > 0 || stat.consecutiveFailures < 3) {
                healthy++
            }
        }
        val sortedQ = quarantined.sortedByDescending { it.remainingMinutes }.take(8)
        return ScraperHealthSummary(
            totalTracked = scraperStats.size,
            healthyCount = healthy,
            quarantinedCount = quarantined.size,
            topQuarantined = sortedQ
        )
    }

    fun resetAllQuarantines(): Int {
        var cleared = 0
        val keys = scraperStats.keys.toList()
        for (k in keys) {
            val st = scraperStats[k] ?: continue
            if (st.quarantineUntilMs > 0L || st.consecutiveFailures > 0) {
                scraperStats[k] = st.copy(consecutiveFailures = 0, quarantineUntilMs = 0L)
                cleared++
            }
        }
        cleared += deadScriptUntilMs.size
        cleared += deadFetchHostUntilMs.size
        deadScriptUntilMs.clear()
        deadFetchHostUntilMs.clear()
        deadFetchHostFailCount.clear()
        deadFetchUrlUntilMs.clear()
        cooldownCache.clear()
        rawResultCache.clear()
        WebViewCloudflareBypass.clearCache()
        scheduleSaveScraperStats()
        return cleared
    }

    // Balanced throughput concurrency gates aligned with safe vmPoolSize to prevent native crashes and frame drops
    private val scriptFetchGate = Semaphore(if (is32BitProcess || isLowMemoryDevice) 8 else 12)
    private val instantRunGate = Semaphore(if (is32BitProcess || isLowMemoryDevice) 4 else 6)
    private val fastRunGate = Semaphore(if (is32BitProcess || isLowMemoryDevice) 4 else 6)
    private val deepRunGate = Semaphore(if (is32BitProcess || isLowMemoryDevice) 3 else 5)
    private val allRunGate = Semaphore(if (is32BitProcess || isLowMemoryDevice) 4 else 6)
    private val globalManifestGate = Semaphore(if (is32BitProcess || isLowMemoryDevice) 12 else 16)

    private val manifestCache = ConcurrentHashMap<String, CachedEntry<ManifestPayload>>()
    private val manifestInFlight = ConcurrentHashMap<String, CompletableDeferred<ManifestPayload?>>()
    private val scriptCache = ConcurrentHashMap<String, CachedEntry<String>>()
    private val rawResultCache = ConcurrentHashMap<String, CachedEntry<String>>()
    private val cooldownCache = ConcurrentHashMap<String, Long>()
    private val deadScriptUntilMs = ConcurrentHashMap<String, Long>()
    private val deadFetchHostUntilMs = ConcurrentHashMap<String, Long>()
    private val deadFetchHostFailCount = ConcurrentHashMap<String, Int>()
    private val deadFetchUrlUntilMs = ConcurrentHashMap<String, Long>()
    private val bgRefreshingKeys = ConcurrentHashMap.newKeySet<String>()

    private val hostCooldownExemptHosts = setOf(
        "api.themoviedb.org", "image.tmdb.org", "raw.githubusercontent.com",
        "github.com", "cdn.jsdelivr.net", "unpkg.com", "v3-cinemeta.strem.io",
        "api.jikan.moe", "kitsu.io", "anime-kitsu.strem.fun"
    )

    private fun recordDeadFetchHostFailure(host: String, cooldownMs: Long, minStreak: Int = 2) {
        if (host.isBlank() || host in hostCooldownExemptHosts) return
        val streak = (deadFetchHostFailCount[host] ?: 0) + 1
        deadFetchHostFailCount[host] = streak
        if (streak >= minStreak) {
            deadFetchHostUntilMs[host] = System.currentTimeMillis() + cooldownMs
        }
    }

    private fun clearDeadFetchHostFailure(host: String) {
        if (host.isBlank()) return
        deadFetchHostFailCount.remove(host)
        deadFetchHostUntilMs.remove(host)
    }

    // Only permanently block genuinely retired placeholder workers; recoverable movie/anime domains are demoted via health stats instead
    private val permanentDeadHosts = setOf(
        "badboysxs-morpheus.hf.space",
        "manifest.desitvhub.eu.org",
        "desiflix.stremioaddon.workers.dev",
        "fyvio.songoku.qzz.io",
        "stravo.site",
        "hyper.stravo.site",
        "v2.stravo.site",
        "animee.stravo.site",
        "cdn.stravo.site",
        "starvo.site"
    )

    private val manifestTtlMs = 45L * 60L * 1000L
    private val manifestDiskMaxAgeMs = 7L * 24L * 60L * 60L * 1000L
    private val scriptTtlMs = 120L * 60L * 1000L
    private val scriptDiskRefreshMs = 90L * 60L * 1000L
    private val scriptDiskMaxAgeMs = 14L * 24L * 60L * 60L * 1000L
    private val autoUpdateThrottleMs = 10L * 60L * 1000L
    private val autoUpdateIntervalMs = 30L * 60L * 1000L
    private val resultTtlMs = 20L * 60L * 1000L
    private val cooldownTtlMs = 25L * 1000L

    private val defaultUa =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val blockedLiveRegex = Regex(
        "\\b(cricify|cricfy|playfy|pikashow|iptv|live\\s*tv|livetv|fancode|crichd|daddylive|pluto\\s*tv|jiotv|tv\\s*channels?)\\b",
        RegexOption.IGNORE_CASE
    )
    private val blockedTubeRegex = Regex(
        "youtube\\.com|youtu\\.be|youtube-nocookie\\.com|peertube|joinpeertube",
        RegexOption.IGNORE_CASE
    )
    private val animeScraperKeywords = Regex(
        "anime|toon|ani|kurage|hianime|pahe|puretoons|animelok|animetsu|anizone|allwish|aniflix|animejl|just4anime|watch-cartoon|kickassanime|animesky|animesdigital|anime-sama|animezey|anizen|anidb|dhakaflix|ctgmovies|kisskh|topcartoons|miruro|donghua|animecube|animewitcher|anim3rb|flicx",
        RegexOption.IGNORE_CASE
    )
    private val hindiScraperKeywords = Regex(
        "hindi|hindmovie|hdhub|4khdhub|vegamovies|moviesdrive|movies4u|uhdmovies|multimovies|hdmovie2|desiflix|einthusan|cinezo|cncverse|palvio|plavio|netmirror|toonstream|puretoons|animesalt|animeworld|animedekho|toonhub|1tamilmv|zinkmovies|xdmovies|ctgmovies|flixindia|movieblast|bolly|rogmovies|bollyflix|dhakaflix",
        RegexOption.IGNORE_CASE
    )
    private val instantScraperIds = setOf(
        "palvio", "palviohd", "plavio", "plaviohd", "cb-palvio", "cb-plavio",
        "cncverse", "cb-cncverse",
        "cinezo", "cb-cinezo", "cinezo-live", "cinezo-net",
        "netmirror", "cb-netmirror", "net-mirror", "net77", "cb-net77", "net11",
        "7clouds", "7cloud", "cb-7clouds", "cb-7cloud", "sevenclouds", "7movies", "cb-7movies",
        "movy", "bingr", "freekz", "fmovies", "netout", "arrowtv",
        "racz", "uhdmovies", "vegamovies", "movies4u", "moviesdrive", "cb-moviesdrive",
        "punkflix", "vidbolt", "vidnest", "flystream", "vadapav", "flicx", "flixindia",
        "castle", "cb-castle", "desiflix", "cb-desiflix",
        "hindmoviez", "cb-hindmoviez", "4khdhub", "cb-4khdhub", "hdhub4u", "cb-hdhub4u", "hdhub",
        "vidrock", "vixsrc", "vidlink", "vidfast", "videasy", "1tamilmv",
        "toonstream", "cb-toonstream", "puretoons", "cb-puretoons",
        "anikage", "cb-anikage", "anikototv", "cb-anikototv", "anikoto", "cb-anikoto",
        "allwish", "cb-allwish", "vidnest-anime", "anizone", "animetsu", "kurage", "cb-kurage",
        "reanime", "cb-reanime", "hianime", "cb-hianime", "animekai", "cb-animekai",
        "animepahe", "cb-animepahe", "allanime", "cb-allanime", "animeworld", "cb-animeworld",
        "animesalt", "cb-animesalt", "toonhub", "animelok",
        "aniflix-uno", "animejlprovider", "just4anime", "anidb", "watch-cartoon-online",
        "kickassanime", "animesky", "animesdigital", "anime-sama", "animezey",
        "dhakaflix", "ctgmovies", "topcartoons",
        "donghuastream", "animecube", "animewitcher", "anim3rb"
    )
    private val instantScraperPattern = Regex(
        "palvio|plavio|cncverse|cinezo|net[-_\\s]*mirror|net77|net11|7[-_\\s]*cloud|seven[-_\\s]*cloud|4khdhub|hdhub|desiflix|castle|movies4u|moviesdrive|uhdmovies|vegamovies|movy|bingr|7movies|punkflix|vidbolt|vidnest|flystream|dhakaflix|flicx|flixindia",
        RegexOption.IGNORE_CASE
    )
    private val fastScraperIds = instantScraperIds + setOf(
        "einthusan", "cb-einthusan", "hdplay4u", "cb-hdplay4u", "cb-vegamovies",
        "nuvio-vegamovies", "multimovies", "cb-multimovies", "playimdb", "cb-playimdb",
        "movieblast", "cb-movieblast", "allmovieland", "cb-allmovieland", "cinemacity",
        "cinestream", "flixindia", "hdmovie2", "streamflix", "cb-streamflix",
        "ls2allanimes", "cb-ls2allanimes", "animedekho", "anizen", "cb-anizen", "zinkmovies",
        "xdmovies", "dooflix", "ctgmovies", "cb-ctgmovies", "moonflix", "peachify", "cb-peachify",
        "gramcinema", "cb-gramcinema", "hdghartv", "cb-hdghartv", "fibwatch", "cb-fibwatch",
        "cinefreak", "goated", "xpass", "1shows", "redflix",
        "rivestream", "rivestream-ru", "rivestream-app", "vuflix", "pstream", "hexa",
        "shuttletv", "67movies", "meowtv", "boredflix", "overlook", "watchott",
        "corsflix", "neonflix", "flixhq", "dahmermovies", "primesrc", "vidzee",
        "vidcore", "vaplayer", "cinejoy", "rogmovies", "bollyflix", "kisskh",
        "movienight", "xdownloader", "moviesmod", "hindmovie", "a111477", "stigstream", "movish",
        "showbox", "cineby", "xprime", "mapple", "nakios", "onlykdrama", "tamilian", "moviesda",
        "isaidub", "watch32", "hdrezka", "4khdhubtv", "4khdhub_yoruix", "4khdhub_murph",
        "hdhub4u_murph", "oscartv", "cimacloud", "cinemabox", "dahmermovies-tv"
    )

    private fun toJsDelivrFallbackUrl(url: String): String? {
        val m = Regex(
            "^https?://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/(?:refs/heads/)?([^/]+)/(.+)$",
            RegexOption.IGNORE_CASE
        ).find(url.trim()) ?: return null
        val user = m.groupValues[1]
        val repo = m.groupValues[2]
        val branch = m.groupValues[3]
        val path = m.groupValues[4]
        return "https://cdn.jsdelivr.net/gh/$user/$repo@$branch/$path"
    }

    private fun cacheKeyHash(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(StandardCharsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    private fun readDiskCache(subDir: String, keyUrl: String, maxAgeMs: Long): Pair<String, Long>? {
        val root = diskCacheRoot ?: return null
        val file = File(File(root, subDir), "${cacheKeyHash(keyUrl)}.dat")
        if (!file.exists() || !file.isFile) return null
        val ageMs = (System.currentTimeMillis() - file.lastModified()).coerceAtLeast(0L)
        if (ageMs > maxAgeMs) return null
        val text = runCatching { file.readText(StandardCharsets.UTF_8) }.getOrNull()
        if (text.isNullOrBlank()) return null
        return text to ageMs
    }

    private fun readDiskMeta(subDir: String, keyUrl: String): CacheMeta? {
        val root = diskCacheRoot ?: return null
        val file = File(File(root, subDir), "${cacheKeyHash(keyUrl)}.meta")
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val obj = JSONObject(file.readText(StandardCharsets.UTF_8))
            CacheMeta(
                etag = obj.optString("etag"),
                lastModified = obj.optString("lastModified"),
                checkedAtMs = obj.optLong("checkedAtMs", 0L),
                version = obj.optString("version")
            )
        }.getOrNull()
    }

    private fun writeDiskMeta(subDir: String, keyUrl: String, meta: CacheMeta) {
        val root = diskCacheRoot ?: return
        runCatching {
            val dir = File(root, subDir).apply { mkdirs() }
            val file = File(dir, "${cacheKeyHash(keyUrl)}.meta")
            val obj = JSONObject().apply {
                put("etag", meta.etag)
                put("lastModified", meta.lastModified)
                put("checkedAtMs", meta.checkedAtMs)
                put("version", meta.version)
            }
            file.writeText(obj.toString(), StandardCharsets.UTF_8)
        }
    }

    private fun writeDiskCache(subDir: String, keyUrl: String, content: String, meta: CacheMeta? = null) {
        val root = diskCacheRoot ?: return
        runCatching {
            val dir = File(root, subDir).apply { mkdirs() }
            val file = File(dir, "${cacheKeyHash(keyUrl)}.dat")
            file.writeText(content, StandardCharsets.UTF_8)
            if (meta != null) {
                writeDiskMeta(subDir, keyUrl, meta)
            }
        }
    }

    private fun deleteDiskCache(subDir: String, keyUrl: String) {
        val root = diskCacheRoot ?: return
        runCatching {
            val dir = File(root, subDir)
            val hash = cacheKeyHash(keyUrl)
            File(dir, "$hash.dat").delete()
            File(dir, "$hash.meta").delete()
        }
    }

    private fun scraperScriptUrl(scraper: ScraperMeta): String =
        if (scraper.filename.startsWith("http", true)) scraper.filename
        else "${scraper.baseUrl.trimEnd('/')}/${scraper.filename.trimStart('/')}"

    private fun invalidateScriptEntries(scriptUrl: String, baseUrl: String = "", scraperId: String = "") {
        bumpScriptGeneration(scriptUrl)
        scriptCache.remove(scriptUrl)
        deleteDiskCache("scripts", scriptUrl)
        val prefix = "$scriptUrl::"
        val iter = rawResultCache.keys.iterator()
        while (iter.hasNext()) {
            if (iter.next().startsWith(prefix)) iter.remove()
        }
        if (baseUrl.isNotBlank() && scraperId.isNotBlank()) {
            cooldownCache.remove("$baseUrl::$scraperId")
        }
    }

    private fun diffAndInvalidateUpdatedScrapers(
        oldManifest: ManifestPayload?,
        newManifest: ManifestPayload
    ): List<ScraperMeta> {
        val oldById = oldManifest?.scrapers?.associateBy { it.id.lowercase(Locale.US) }.orEmpty()
        val newById = newManifest.scrapers.associateBy { it.id.lowercase(Locale.US) }
        val toRefresh = mutableListOf<ScraperMeta>()

        // Purge removed scrapers
        for ((idKey, oldScraper) in oldById) {
            val next = newById[idKey]
            if (next == null || !next.enabled) {
                invalidateScriptEntries(scraperScriptUrl(oldScraper), oldScraper.baseUrl, oldScraper.id)
            }
        }

        // Detect new or changed scrapers (version, filename, or re-enabled)
        for ((idKey, scraper) in newById) {
            if (!scraper.enabled) continue
            val oldScraper = oldById[idKey]
            val scriptUrl = scraperScriptUrl(scraper)
            val diskMeta = readDiskMeta("scripts", scriptUrl)
            val versionChanged = (oldScraper != null && (
                oldScraper.version != scraper.version ||
                    oldScraper.filename != scraper.filename ||
                    !oldScraper.enabled
                )) || (scraper.version.isNotBlank() && diskMeta != null && diskMeta.version.isNotBlank() && diskMeta.version != scraper.version)

            if (oldScraper == null || versionChanged) {
                if (versionChanged) {
                    invalidateScriptEntries(scriptUrl, scraper.baseUrl, scraper.id)
                }
                toRefresh.add(scraper)
            }
        }
        return toRefresh
    }

    fun clearCache() {
        manifestCache.clear()
        scriptCache.clear()
        rawResultCache.clear()
        cooldownCache.clear()
        deadScriptUntilMs.clear()
        deadFetchHostUntilMs.clear()
        deadFetchHostFailCount.clear()
        deadFetchUrlUntilMs.clear()
        scraperStats.clear()
        WebViewCloudflareBypass.clearCache()
        trimWarmVmsAsync()
        runCatching { diskCacheRoot?.deleteRecursively() }
        diskCacheRoot?.let {
            runCatching {
                File(it, "manifests").mkdirs()
                File(it, "scripts").mkdirs()
            }
        }
    }

    fun prewarmReposAsync(manifestUrls: List<String>) {
        checkAndUpdateAllReposAsync(manifestUrls, force = false)
    }

    fun startAutoUpdateLoop(manifestUrlsProvider: () -> List<String>) {
        synchronized(autoUpdateLock) {
            if (autoUpdateLoopStarted) return
            autoUpdateLoopStarted = true
        }
        backgroundScope.launch {
            while (true) {
                kotlinx.coroutines.delay(autoUpdateIntervalMs)
                runCatching {
                    val urls = manifestUrlsProvider()
                    if (urls.isNotEmpty()) {
                        checkAndUpdateAllReposAsync(urls, force = true)
                    }
                }
            }
        }
    }

    fun checkAndUpdateAllReposAsync(manifestUrls: List<String>, force: Boolean = false) {
        val cleanUrls = manifestUrls.map { it.trim() }.filter { it.startsWith("http", true) }.distinct()
        if (cleanUrls.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(autoUpdateLock) {
            if (!force && lastAutoUpdateCheckMs > 0L && now - lastAutoUpdateCheckMs < autoUpdateThrottleMs) {
                return
            }
            lastAutoUpdateCheckMs = now
        }
        backgroundScope.launch {
            val manifests = cleanUrls.map { url ->
                async {
                    runCatching {
                        fetchManifest(url, forceRefresh = true)
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()

            // Prewarm top instant/anime scraper .js files into RAM + flash cache (conditional ETag keeps unchanged files free!)
            val priorityScripts = manifests.flatMap { it.scrapers }
                .filter { s ->
                    if (!s.enabled) return@filter false
                    val sid = s.id.lowercase(Locale.US)
                    sid != "desiflix" &&
                        !blockedLiveRegex.containsMatchIn("${s.id} ${s.name} ${s.description}") &&
                        (sid in instantScraperIds || animeScraperKeywords.containsMatchIn("${s.id} ${s.name}"))
                }
                .distinctBy { scraperScriptUrl(it) }
                .take(44)

            priorityScripts.map { scraper ->
                async {
                    if (com.ariful.euthopiar.player.StreamingPlaybackCacheManager.isActivePlaybackStreaming) {
                        return@async
                    }
                    scriptFetchGate.withPermit {
                        if (com.ariful.euthopiar.player.StreamingPlaybackCacheManager.isActivePlaybackStreaming) {
                            return@withPermit
                        }
                        runCatching {
                            fetchScriptCode(
                                scriptUrl = scraperScriptUrl(scraper),
                                forceRefresh = false,
                                expectedVersion = scraper.version
                            )
                        }
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun fetchManifest(manifestUrl: String, forceRefresh: Boolean = false): ManifestPayload? =
        withContext(Dispatchers.IO) {
            val cleanUrl = manifestUrl.trim()
            if (!cleanUrl.startsWith("http", ignoreCase = true)) return@withContext null
            val now = System.currentTimeMillis()
            val previousManifest = manifestCache[cleanUrl]?.value ?: readDiskCache("manifests", cleanUrl, manifestDiskMaxAgeMs)?.let { (diskBody, _) ->
                parseManifestJson(cleanUrl, diskBody)
            }

            if (!forceRefresh) {
                manifestCache[cleanUrl]?.let { cached ->
                    if (now - cached.fetchedAtMs < manifestTtlMs) return@withContext cached.value
                }
                readDiskCache("manifests", cleanUrl, manifestDiskMaxAgeMs)?.let { (diskBody, _) ->
                    val diskMeta = readDiskMeta("manifests", cleanUrl)
                    val checkedAge = if (diskMeta != null && diskMeta.checkedAtMs > 0L) {
                        (now - diskMeta.checkedAtMs).coerceAtLeast(0L)
                    } else {
                        Long.MAX_VALUE
                    }
                    parseManifestJson(cleanUrl, diskBody)?.let { parsed ->
                        manifestCache[cleanUrl] = CachedEntry(
                            fetchedAtMs = if (checkedAge < manifestTtlMs) diskMeta?.checkedAtMs ?: now else now,
                            value = parsed
                        )
                        if (checkedAge >= manifestTtlMs && bgRefreshingKeys.add("m::$cleanUrl")) {
                            backgroundScope.launch {
                                try {
                                    fetchManifest(cleanUrl, forceRefresh = true)
                                } finally {
                                    bgRefreshingKeys.remove("m::$cleanUrl")
                                }
                            }
                        }
                        return@withContext parsed
                    }
                }
            }
            val newDeferred = CompletableDeferred<ManifestPayload?>()
            val existing = if (forceRefresh) null else manifestInFlight.putIfAbsent(cleanUrl, newDeferred)
            if (existing != null) {
                return@withContext existing.await()
            }
            try {
                val diskMeta = readDiskMeta("manifests", cleanUrl)
                val useConditional = previousManifest != null
                val cond = globalManifestGate.withPermit {
                    val primary = httpGetConditional(
                        url = cleanUrl,
                        timeoutSec = 8,
                        etag = if (useConditional) diskMeta?.etag.orEmpty() else "",
                        lastModified = if (useConditional) diskMeta?.lastModified.orEmpty() else ""
                    )
                    if (primary is ConditionalResponse.Failed) {
                        val cdnUrl = toJsDelivrFallbackUrl(cleanUrl)
                        if (cdnUrl != null) {
                            httpGetConditional(url = cdnUrl, timeoutSec = 8, etag = "", lastModified = "")
                        } else {
                            primary
                        }
                    } else {
                        primary
                    }
                }
                val ts = System.currentTimeMillis()
                val result: ManifestPayload? = when (cond) {
                    is ConditionalResponse.NotModified -> {
                        if (previousManifest != null) {
                            manifestCache[cleanUrl] = CachedEntry(ts, previousManifest)
                            writeDiskMeta(
                                "manifests",
                                cleanUrl,
                                (diskMeta ?: CacheMeta()).copy(checkedAtMs = ts, version = previousManifest.version)
                            )
                            previousManifest
                        } else {
                            null
                        }
                    }
                    is ConditionalResponse.Updated -> {
                        val parsed = parseManifestJson(cleanUrl, cond.body)
                        if (parsed != null) {
                            manifestCache[cleanUrl] = CachedEntry(ts, parsed)
                            writeDiskCache(
                                "manifests",
                                cleanUrl,
                                cond.body,
                                CacheMeta(
                                    etag = cond.etag,
                                    lastModified = cond.lastModified,
                                    checkedAtMs = ts,
                                    version = parsed.version
                                )
                            )
                            val updatedScrapers = diffAndInvalidateUpdatedScrapers(previousManifest, parsed)
                            if (updatedScrapers.isNotEmpty() || previousManifest?.version != parsed.version) {
                                runCatching { onManifestUpdated?.invoke(cleanUrl, parsed) }
                                if (updatedScrapers.isNotEmpty()) {
                                    backgroundScope.launch {
                                        updatedScrapers.take(24).map { scraper ->
                                            async {
                                                scriptFetchGate.withPermit {
                                                    runCatching {
                                                        fetchScriptCode(
                                                            scriptUrl = scraperScriptUrl(scraper),
                                                            forceRefresh = true,
                                                            expectedVersion = scraper.version
                                                        )
                                                    }
                                                }
                                            }
                                        }.awaitAll()
                                    }
                                }
                            }
                        }
                        parsed ?: previousManifest
                    }
                    is ConditionalResponse.Failed -> previousManifest
                }
                newDeferred.complete(result)
                result
            } catch (t: Throwable) {
                newDeferred.complete(previousManifest)
                previousManifest
            } finally {
                manifestInFlight.remove(cleanUrl, newDeferred)
            }
        }

    suspend fun resolveStreams(
        manifestUrls: List<String>,
        tmdbId: Int,
        mediaType: String,
        title: String,
        season: Int = 1,
        episode: Int = 1,
        isAnime: Boolean = false,
        lane: String = "fast", // "instant" | "fast" | "deep"
        disabledIds: Set<String> = emptySet(),
        claimedScriptKeys: MutableSet<String>? = null,
        year: String = "",
        imdbId: String = "",
        originalLanguage: String = "",
        altTitles: List<String> = emptyList(),
        kitsuId: String = "",
        ignoreQuarantine: Boolean = false,
        onBatch: (suspend (StreamResolutionResult) -> Unit)? = null
    ): StreamResolutionResult = coroutineScope {
        if (tmdbId <= 0 || manifestUrls.isEmpty()) {
            return@coroutineScope StreamResolutionResult(emptyList(), emptyList())
        }

        val uniqueManifests = manifestUrls.map { it.trim() }.filter { it.startsWith("http", true) }.distinct()
        val manifests = uniqueManifests.map { url ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(if (lane == "instant") 6_000L else 8_500L) {
                    fetchManifest(url)
                }
            }
        }.awaitAll().filterNotNull()

        if (manifests.isEmpty()) {
            return@coroutineScope StreamResolutionResult(emptyList(), emptyList())
        }

        fun normalizeScraperFamily(rawId: String): String =
            rawId.lowercase(Locale.US)
                .removePrefix("cb-")
                .removePrefix("nuvio-")
                .replace("-tv", "")
                .replace("net77", "netmirror")
                .replace("plaviohd", "palvio")
                .replace("plavio", "palvio")
                .replace("palviohd", "palvio")

        fun repoSourcePriority(s: ScraperMeta): Int {
            val base = s.baseUrl.lowercase(Locale.US)
            return when {
                base.contains("thearcreactorguy/plugins") -> 0
                isAnime && base.contains("d3adlyrocket/anime-nuvio") -> 1
                isAnime && base.contains("niakw/niakvio") -> 1
                isAnime && base.contains("nuvioplugin/asura-providers") -> 1
                isAnime && base.contains("abelmutinda9-rgb/onstreak") -> 1
                isAnime && base.contains("dazaike/nuvio-flicx") -> 1
                isAnime && base.contains("vanomarb/anime-scraper") -> 1
                isAnime && base.contains("techenthusiast47/phisher-nuvio-providers") -> 1
                isAnime && base.contains("itsmeadarsh2008/streamline") -> 2
                isAnime && base.contains("codeinexo/dhakaflix-plugin") -> 2
                isAnime && base.contains("d3adlyrocket/nuvio-tv") -> 2
                isAnime && base.contains("mo7ammed64/nuvio-plugins") -> 3
                base.contains("sa7ani/cb-providers") -> 1
                base.contains("d3adlyrocket/hindi-nuvio") -> 2
                base.contains("ummarm/doom-plug") -> 2
                base.contains("mkv9903/nuvioproviders") -> 2
                base.contains("phuanh004/direct-streams-providers") -> 2
                base.contains("techenthusiast47/phisher-nuvio-providers") -> 2
                base.contains("dazaike/nuvio-flicx") -> 2
                base.contains("ahmedelkassrawy/nuvio-providers") -> 3
                base.contains("ting1996/stream-nuvio-plugin") -> 3
                base.contains("tapframe/nuvio-providers") -> 3
                base.contains("abelmutinda9-rgb/onstreak") -> 3
                base.contains("nuvioplugin/all-in-one-nuvio") -> 4
                base.contains("itsmeadarsh2008/streamline") -> 4
                base.contains("niakw/niakvio") -> 4
                base.contains("yoruix/nuvio-providers") -> 5
                base.contains("phisher98/nuvio-providers") -> 6
                else -> 7
            }
        }

        val collectedMeta = mutableListOf<ScraperMeta>()
        val quarantinedFallbackMeta = mutableListOf<ScraperMeta>()
        val seenIds = hashSetOf<String>()
        val seenFallbackIds = hashSetOf<String>()
        for (m in manifests) {
            for (s in m.scrapers) {
                if (!s.enabled) continue
                val sid = s.id.lowercase(Locale.US)
                if (sid == "desiflix" || sid == "cb-desiflix") continue
                if (disabledIds.contains(s.id) || disabledIds.contains(sid)) continue
                if (blockedLiveRegex.containsMatchIn("${s.id} ${s.name} ${s.description}")) continue
                if (s.supportedTypes.isNotEmpty() && s.supportedTypes.none { t ->
                        val tl = t.lowercase(Locale.US)
                        if (mediaType == "tv") tl == "tv" || tl == "series" || tl == "anime" || tl == "all"
                        else tl == "movie" || tl == "anime" || tl == "all"
                    }
                ) continue

                val scriptKey = "${s.baseUrl}/${s.filename}".lowercase(Locale.US)
                val isInstantDirect = sid in instantScraperIds ||
                    instantScraperPattern.containsMatchIn("${s.id} ${s.name} ${s.filename}")
                if (lane != "all") {
                    if (lane == "instant" && !isInstantDirect) continue
                    if (lane == "fast" && !isInstantDirect && sid !in fastScraperIds) continue
                    if (lane == "deep" && (isInstantDirect || sid in fastScraperIds)) continue
                }
                if (claimedScriptKeys != null && claimedScriptKeys.contains(scriptKey)) continue

                val nowSkipMs = System.currentTimeMillis()
                val scriptUrlLower = scraperScriptUrl(s).lowercase(Locale.US)
                val skippedByQuarantine = !ignoreQuarantine && (
                    (deadScriptUntilMs[scriptUrlLower] ?: 0L) > nowSkipMs ||
                        (scraperStats[scriptUrlLower]?.quarantineUntilMs ?: 0L) > nowSkipMs
                    )
                if (skippedByQuarantine) {
                    if (seenFallbackIds.add(scriptKey)) quarantinedFallbackMeta.add(s)
                    continue
                }
                if (seenIds.add(scriptKey)) {
                    collectedMeta.add(s)
                }
            }
        }
        // Always include fallback scrapers if primary filter left empty, and when running all repos never hide healthy forks
        if (collectedMeta.isEmpty() && quarantinedFallbackMeta.isNotEmpty()) {
            collectedMeta.addAll(quarantinedFallbackMeta)
        } else if (lane == "all" && quarantinedFallbackMeta.isNotEmpty()) {
            quarantinedFallbackMeta.forEach { s ->
                val scriptKey = "${s.baseUrl}/${s.filename}".lowercase(Locale.US)
                if (seenIds.add(scriptKey)) collectedMeta.add(s)
            }
        }

        val preRanked = collectedMeta.sortedWith(
            compareBy<ScraperMeta>(
                { s ->
                    val isEuthopiar = s.baseUrl.contains("TheARCreactorGUY/Plugins", ignoreCase = true) ||
                        s.author.contains("Euthopiar", ignoreCase = true)
                    val isVipFast = instantScraperPattern.containsMatchIn("${s.id} ${s.name} ${s.filename}")
                    when {
                        isEuthopiar -> 0 // Euthopiar Community plugins always absolute highest priority
                        isAnime && (animeScraperKeywords.containsMatchIn("${s.id} ${s.name}") || s.supportedTypes.any { it.equals("anime", true) }) -> 1
                        isVipFast -> 1
                        else -> 2
                    }
                },
                { s -> repoSourcePriority(s) },
                { s ->
                    val cooldownUntil = cooldownCache["${s.baseUrl}::${s.id}"] ?: 0L
                    if (cooldownUntil > System.currentTimeMillis()) return@compareBy 3
                    val stat = scraperStats[scraperScriptUrl(s).lowercase(Locale.US)]
                    when {
                        stat == null || stat.consecutiveFailures <= 1 -> 0
                        stat.consecutiveFailures <= 3 -> 1
                        else -> 2
                    }
                },
                { s ->
                    val stat = scraperStats[scraperScriptUrl(s).lowercase(Locale.US)]
                    stat?.ewmaLatencyMs?.takeIf { it > 0L } ?: 1_600L
                }
            )
        )

        // Round-robin interleave across distinct provider families so ~2-3 diverse providers run immediately (~28 fast scrapers max)
        val byFamily = LinkedHashMap<String, MutableList<ScraperMeta>>()
        for (s in preRanked) {
            val scriptKey = "${s.baseUrl}/${s.filename}".lowercase(Locale.US)
            if (claimedScriptKeys != null && !claimedScriptKeys.add(scriptKey)) continue
            val family = normalizeScraperFamily(s.id).ifBlank { s.id.lowercase(Locale.US) }
            byFamily.getOrPut(family) { mutableListOf() }.add(s)
        }
        val toRun = mutableListOf<ScraperMeta>()
        val familyIterators = byFamily.values.map { it.take(2).iterator() }
        val maxScrapersBudget = if (isLowMemoryDevice || is32BitProcess) 20 else 28
        while (toRun.size < maxScrapersBudget) {
            var addedInPass = false
            for (iter in familyIterators) {
                if (iter.hasNext()) {
                    toRun.add(iter.next())
                    addedInPass = true
                    if (toRun.size >= maxScrapersBudget) break
                }
            }
            if (!addedInPass) break
        }
        if (toRun.isEmpty()) {
            return@coroutineScope StreamResolutionResult(emptyList(), emptyList())
        }

        val execTimeoutMs = when {
            lane == "all" && isAnime -> 6_500L
            lane == "all" -> 6_000L
            isAnime && lane == "instant" -> 6_000L
            isAnime && lane == "fast" -> 6_500L
            isAnime -> 7_000L
            lane == "instant" -> 5_000L
            lane == "fast" -> 6_000L
            else -> 6_800L
        }
        val laneGate = when (lane) {
            "all" -> allRunGate
            "instant" -> instantRunGate
            "deep" -> deepRunGate
            else -> fastRunGate
        }
        val collectedSources = mutableListOf<StreamSource>()
        val collectedSubs = mutableListOf<SubtitleTrack>()
        val familyCounts = HashMap<String, Int>()
        val seenUrls = hashSetOf<String>()
        val seenSubUrls = hashSetOf<String>()
        val listLock = Any()
        val completedJobs = AtomicInteger(0)
        val totalTargets = toRun.size
        val allDoneSignal = CompletableDeferred<Unit>()
        val maxSourcesPerFamily = 3
        val targetBalancedSources = 18
        val targetDistinctFamilies = 5

        val jobs = toRun.map { scraper ->
            async(Dispatchers.IO) {
                val scriptKey = "${scraper.baseUrl}/${scraper.filename}".lowercase(Locale.US)
                val scraperFamily = normalizeScraperFamily(scraper.id).ifBlank { scraper.providerNameOrIdFallback(scraper.id) }
                try {
                    val res = runSingleScraper(
                        scraper = scraper,
                        tmdbId = tmdbId,
                        mediaType = mediaType,
                        title = title,
                        season = season,
                        episode = episode,
                        lane = lane,
                        laneGate = laneGate,
                        timeoutMs = execTimeoutMs,
                        year = year,
                        imdbId = imdbId,
                        originalLanguage = originalLanguage,
                        altTitles = altTitles,
                        kitsuId = kitsuId,
                        ignoreCooldown = ignoreQuarantine,
                        isAnimeTarget = isAnime
                    )
                    if (res.sources.isEmpty() && res.subtitles.isEmpty()) {
                        if (lane != "all" && (imdbId.isBlank() || (isAnime && (kitsuId.isBlank() || altTitles.isEmpty())))) {
                            claimedScriptKeys?.remove(scriptKey)
                        }
                        return@async
                    }
                    val freshSources = mutableListOf<StreamSource>()
                    val freshSubs = mutableListOf<SubtitleTrack>()
                    var enoughBalanced = false
                    synchronized(listLock) {
                        for (src in res.sources) {
                            val currentCount = familyCounts[scraperFamily] ?: 0
                            if (currentCount >= maxSourcesPerFamily) break
                            val key = "${src.url}::${src.audioLanguage}::${src.providerName}".lowercase(Locale.US)
                            if (src.url.isNotBlank() && seenUrls.add(key)) {
                                collectedSources.add(src)
                                freshSources.add(src)
                                familyCounts[scraperFamily] = currentCount + 1
                            }
                        }
                        for (sub in res.subtitles) {
                            if (sub.url.isNotBlank() && seenSubUrls.add(sub.url)) {
                                collectedSubs.add(sub)
                                freshSubs.add(sub)
                            }
                        }
                        enoughBalanced = collectedSources.size >= targetBalancedSources && familyCounts.size >= targetDistinctFamilies
                    }
                    if ((freshSources.isNotEmpty() || freshSubs.isNotEmpty()) && onBatch != null) {
                        onBatch(StreamResolutionResult(freshSources, freshSubs))
                    }
                    if (enoughBalanced) {
                        allDoneSignal.complete(Unit)
                    }
                } catch (c: CancellationException) {
                    claimedScriptKeys?.remove(scriptKey)
                    throw c
                } catch (_: Throwable) {
                    if (lane != "all" && (imdbId.isBlank() || (isAnime && (kitsuId.isBlank() || altTitles.isEmpty())))) {
                        claimedScriptKeys?.remove(scriptKey)
                    }
                } finally {
                    if (completedJobs.incrementAndGet() >= totalTargets) {
                        allDoneSignal.complete(Unit)
                    }
                }
            }
        }

        val overallWaitMs = if (lane == "all") 7_400L else execTimeoutMs + 1_200L
        withTimeoutOrNull(overallWaitMs) {
            allDoneSignal.await()
        }
        jobs.forEach { if (it.isActive) it.cancel() }

        StreamResolutionResult(
            sources = synchronized(listLock) { collectedSources.toList() },
            subtitles = synchronized(listLock) { collectedSubs.toList() }
        )
    }

    private fun ScraperMeta.providerNameOrIdFallback(fallback: String): String =
        name.ifBlank { fallback }.lowercase(Locale.US)

    private suspend fun runSingleScraper(
        scraper: ScraperMeta,
        tmdbId: Int,
        mediaType: String,
        title: String,
        season: Int,
        episode: Int,
        lane: String,
        laneGate: Semaphore,
        timeoutMs: Long,
        year: String = "",
        imdbId: String = "",
        originalLanguage: String = "",
        altTitles: List<String> = emptyList(),
        kitsuId: String = "",
        ignoreCooldown: Boolean = false,
        isAnimeTarget: Boolean = false
    ): StreamResolutionResult {
        val scriptUrl = if (scraper.filename.startsWith("http", true)) {
            scraper.filename
        } else {
            "${scraper.baseUrl.trimEnd('/')}/${scraper.filename.trimStart('/')}"
        }
        val statKey = scriptUrl.lowercase(Locale.US)
        val cooldownKey = "${scraper.baseUrl}::${scraper.id}"
        val now = System.currentTimeMillis()
        if (!ignoreCooldown) {
            cooldownCache[cooldownKey]?.let { until ->
                if (now < until) return StreamResolutionResult(emptyList(), emptyList())
            }
        }

        val cacheKey = "$scriptUrl::$tmdbId::$mediaType::$season::$episode"
        if (!ignoreCooldown) {
            rawResultCache[cacheKey]?.let { cached ->
                if (now - cached.fetchedAtMs < resultTtlMs) {
                    return parseRawStreamsJson(cached.value, scraper, mediaType, title, altTitles, isAnimeTarget)
                }
            }
        }

        // Prefetch scraper JS outside JS VM run gates so network downloads don't starve execution slots
        val code = scriptFetchGate.withPermit {
            fetchScriptCode(scriptUrl, forceRefresh = false, expectedVersion = scraper.version)
        } ?: run {
            cooldownCache[cooldownKey] = now + 10_000L
            return StreamResolutionResult(emptyList(), emptyList())
        }

        val startedAtMs = System.currentTimeMillis()
        val rawJson = laneGate.withPermit {
            val slot = try {
                withTimeoutOrNull(4_500L) { borrowVmSlot(scriptUrl) }
            } catch (c: CancellationException) {
                throw c
            } ?: return@withPermit null
            try {
                withTimeoutOrNull(timeoutMs) {
                    executeInQuickJsWithSlot(
                        slot = slot,
                        scriptKey = scriptUrl,
                        code = code,
                        tmdbId = tmdbId.toString(),
                        mediaType = mediaType,
                        season = season,
                        episode = episode,
                        title = title,
                        year = year,
                        imdbId = imdbId,
                        originalLanguage = originalLanguage,
                        altTitles = altTitles,
                        kitsuId = kitsuId
                    )
                }.also { res ->
                    if (res == null) {
                        val fails = recordScraperFailure(statKey)
                        if (lane != "instant" && fails >= 6) {
                            cooldownCache[cooldownKey] = System.currentTimeMillis() + 18_000L
                        } else if (fails >= 9) {
                            cooldownCache[cooldownKey] = System.currentTimeMillis() + cooldownTtlMs
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                val fails = recordScraperFailure(statKey)
                if (lane != "instant" && fails >= 6) {
                    cooldownCache[cooldownKey] = System.currentTimeMillis() + 18_000L
                }
                null
            } finally {
                releaseVmSlot(slot)
            }
        } ?: return StreamResolutionResult(emptyList(), emptyList())

        if (rawJson.isBlank() || rawJson == "[]" || rawJson == "null") {
            return StreamResolutionResult(emptyList(), emptyList())
        }

        val parsed = parseRawStreamsJson(rawJson, scraper, mediaType, title, altTitles, isAnimeTarget)
        if (parsed.sources.isNotEmpty()) {
            val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
            recordScraperSuccess(statKey, elapsedMs)
            rawResultCache[cacheKey] = CachedEntry(now, rawJson)
            if (rawResultCache.size > 120) {
                val toEvict = rawResultCache.entries
                    .sortedBy { it.value.fetchedAtMs }
                    .take(24)
                    .map { it.key }
                toEvict.forEach { rawResultCache.remove(it) }
            }
            cooldownCache.remove(cooldownKey)
        }
        return parsed
    }

    private suspend fun createWarmScriptVm(
        slot: VmSlot,
        scriptKey: String,
        generation: Long,
        code: String
    ): WarmScriptVm {
        val quickJs = QuickJs.create(slot.dispatcher)
        val stateRef = AtomicReference<VmInvocationState?>(null)
        try {
            // Host HTTP bridge backed by Android OkHttp (runs directly on user IP!)
            quickJs.asyncFunction("__native_fetch") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get()) {
                    return@asyncFunction """{"ok":false,"status":0,"statusText":"Cancelled","url":"","headers":{},"body":""}"""
                }
                val url = args.getOrNull(0)?.toString().orEmpty()
                val optsJson = args.getOrNull(1)?.toString().orEmpty()
                executeOkHttpFetch(url, optsJson, state)
            }

            // Cancellable async timer bridge backing JS setTimeout/clearTimeout
            quickJs.asyncFunction("__native_sleep") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get()) return@asyncFunction "0"
                val timerId = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@asyncFunction "0"
                val ms = args.getOrNull(1)?.toString()?.toDoubleOrNull()?.toLong()?.coerceIn(0L, 10_000L) ?: 0L
                val waiter = CompletableDeferred<Boolean>()
                state.sleepWaiters[timerId] = waiter
                if (state.isDisposed.get()) {
                    state.sleepWaiters.remove(timerId, waiter)
                    return@asyncFunction "0"
                }
                val fired = try {
                    if (ms <= 0L) {
                        !state.isDisposed.get() && !waiter.isCompleted
                    } else {
                        withTimeoutOrNull(ms) {
                            waiter.await()
                        } ?: !state.isDisposed.get()
                    }
                } catch (_: CancellationException) {
                    false
                } finally {
                    state.sleepWaiters.remove(timerId, waiter)
                }
                if (fired && !state.isDisposed.get()) "1" else "0"
            }
            quickJs.function("__native_cancel_sleep") { args ->
                val state = stateRef.get() ?: return@function ""
                val timerId = args.getOrNull(0)?.toString()?.toIntOrNull()
                if (timerId != null) {
                    state.sleepWaiters.remove(timerId)?.complete(false)
                }
                ""
            }

            // Host Base64 (binary-safe ISO-8859-1 per Web atob/btoa spec) & Crypto bridges
            quickJs.function("__native_b64_encode") { args ->
                runCatching {
                    val s = args.getOrNull(0)?.toString().orEmpty()
                    Base64.encodeToString(s.toByteArray(StandardCharsets.ISO_8859_1), Base64.NO_WRAP)
                }.getOrDefault("")
            }
            quickJs.function("__native_b64_decode") { args ->
                val raw = args.getOrNull(0)?.toString().orEmpty()
                runCatching {
                    val urlFixed = raw.replace(Regex("\\s+"), "")
                        .replace('-', '+')
                        .replace('_', '/')
                    val mod = urlFixed.length % 4
                    val padded = if (mod == 0) urlFixed else urlFixed + "=".repeat(4 - mod)
                    String(Base64.decode(padded, Base64.DEFAULT), StandardCharsets.ISO_8859_1)
                }.getOrDefault("")
            }
            quickJs.function("__native_hash") { args ->
                runCatching {
                    val algo = args.getOrNull(0)?.toString().orEmpty().uppercase(Locale.US)
                    val input = args.getOrNull(1)?.toString().orEmpty()
                    val jAlgo = when (algo) {
                        "MD5" -> "MD5"
                        "SHA1", "SHA-1" -> "SHA-1"
                        "SHA512", "SHA-512" -> "SHA-512"
                        else -> "SHA-256"
                    }
                    val digest = MessageDigest.getInstance(jAlgo).digest(input.toByteArray(StandardCharsets.UTF_8))
                    digest.joinToString("") { "%02x".format(it) }
                }.getOrDefault("")
            }
            quickJs.function("__native_crypto_digest") { args ->
                runCatching {
                    val algo = args.getOrNull(0)?.toString().orEmpty().uppercase(Locale.US)
                    val dataB64 = args.getOrNull(1)?.toString().orEmpty()
                    val jAlgo = when (algo) {
                        "MD5" -> "MD5"
                        "SHA1", "SHA-1" -> "SHA-1"
                        "SHA384", "SHA-384" -> "SHA-384"
                        "SHA512", "SHA-512" -> "SHA-512"
                        else -> "SHA-256"
                    }
                    val inputBytes = if (dataB64.isEmpty()) ByteArray(0) else Base64.decode(dataB64, Base64.DEFAULT)
                    val digest = MessageDigest.getInstance(jAlgo).digest(inputBytes)
                    Base64.encodeToString(digest, Base64.NO_WRAP)
                }.getOrElse { "__ERR__:${it.message.orEmpty()}" }
            }
            quickJs.function("__native_crypto_random_bytes") { args ->
                runCatching {
                    val len = args.getOrNull(0)?.toString()?.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
                    val buf = ByteArray(len)
                    if (len > 0) secureRandom.nextBytes(buf)
                    Base64.encodeToString(buf, Base64.NO_WRAP)
                }.getOrDefault("")
            }
            quickJs.function("__native_crypto_aes_gcm_decrypt") { args ->
                runCatching {
                    val keyB64 = args.getOrNull(0)?.toString().orEmpty()
                    val ivB64 = args.getOrNull(1)?.toString().orEmpty()
                    val ctB64 = args.getOrNull(2)?.toString().orEmpty()
                    val tagLenBits = args.getOrNull(3)?.toString()?.toIntOrNull() ?: 128
                    val aadB64 = args.getOrNull(4)?.toString().orEmpty()
                    val keyBytes = Base64.decode(keyB64, Base64.DEFAULT)
                    val ivBytes = Base64.decode(ivB64, Base64.DEFAULT)
                    val ctBytes = Base64.decode(ctB64, Base64.DEFAULT)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    val spec = GCMParameterSpec(tagLenBits, ivBytes)
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), spec)
                    if (aadB64.isNotEmpty()) {
                        cipher.updateAAD(Base64.decode(aadB64, Base64.DEFAULT))
                    }
                    val plain = cipher.doFinal(ctBytes)
                    Base64.encodeToString(plain, Base64.NO_WRAP)
                }.getOrElse { "__ERR__:${it.message.orEmpty()}" }
            }
            quickJs.function("__native_cryptojs_aes") { args ->
                runCatching {
                    val modeOp = args.getOrNull(0)?.toString().orEmpty() // "enc" | "dec"
                    val cipherMode = args.getOrNull(1)?.toString().orEmpty().uppercase(Locale.US) // CBC | ECB
                    val padMode = args.getOrNull(2)?.toString().orEmpty().uppercase(Locale.US) // PKCS7 | NOPADDING
                    val keyB64 = args.getOrNull(3)?.toString().orEmpty()
                    val ivB64 = args.getOrNull(4)?.toString().orEmpty()
                    val dataB64 = args.getOrNull(5)?.toString().orEmpty()
                    val passphrase = args.getOrNull(6)?.toString().orEmpty()
                    val usePassphrase = args.getOrNull(7)?.toString() == "1"

                    var keyBytes = if (keyB64.isNotEmpty()) Base64.decode(keyB64, Base64.DEFAULT) else ByteArray(0)
                    var ivBytes = if (ivB64.isNotEmpty()) Base64.decode(ivB64, Base64.DEFAULT) else ByteArray(0)
                    var inputBytes = if (dataB64.isNotEmpty()) Base64.decode(dataB64, Base64.DEFAULT) else ByteArray(0)
                    var saltPrefix: ByteArray? = null

                    if (usePassphrase) {
                        val md5 = MessageDigest.getInstance("MD5")
                        val passBytes = passphrase.toByteArray(StandardCharsets.UTF_8)
                        val salt = if (modeOp == "dec" && inputBytes.size >= 16 &&
                            inputBytes.copyOfRange(0, 8).contentEquals("Salted__".toByteArray(StandardCharsets.ISO_8859_1))
                        ) {
                            val s = inputBytes.copyOfRange(8, 16)
                            inputBytes = inputBytes.copyOfRange(16, inputBytes.size)
                            s
                        } else if (modeOp == "enc") {
                            ByteArray(8).also { secureRandom.nextBytes(it) }.also { s ->
                                saltPrefix = "Salted__".toByteArray(StandardCharsets.ISO_8859_1) + s
                            }
                        } else ByteArray(0)

                        val keyAndIv = ByteArray(48)
                        var offset = 0
                        var prev = ByteArray(0)
                        while (offset < 48) {
                            md5.reset()
                            if (prev.isNotEmpty()) md5.update(prev)
                            md5.update(passBytes)
                            if (salt.isNotEmpty()) md5.update(salt)
                            prev = md5.digest()
                            val take = minOf(prev.size, 48 - offset)
                            System.arraycopy(prev, 0, keyAndIv, offset, take)
                            offset += take
                        }
                        keyBytes = keyAndIv.copyOfRange(0, 32)
                        ivBytes = keyAndIv.copyOfRange(32, 48)
                    } else if (keyBytes.size !in setOf(16, 24, 32)) {
                        keyBytes = keyBytes.copyOf(if (keyBytes.size <= 16) 16 else if (keyBytes.size <= 24) 24 else 32)
                    }

                    val mName = if (cipherMode == "ECB") "ECB" else "CBC"
                    val pName = if (padMode == "NOPADDING") "NoPadding" else "PKCS5Padding"
                    val cipher = Cipher.getInstance("AES/$mName/$pName")
                    val op = if (modeOp == "enc") Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE
                    if (mName == "ECB") {
                        cipher.init(op, SecretKeySpec(keyBytes, "AES"))
                    } else {
                        val normIv = if (ivBytes.size == 16) ivBytes else ivBytes.copyOf(16)
                        cipher.init(op, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(normIv))
                    }
                    val outBytes = cipher.doFinal(inputBytes)
                    val finalOut = saltPrefix?.let { it + outBytes } ?: outBytes
                    Base64.encodeToString(finalOut, Base64.NO_WRAP)
                }.getOrElse { "__ERR__:${it.message.orEmpty()}" }
            }
            quickJs.function("__native_crypto_hmac") { args ->
                runCatching {
                    val algo = args.getOrNull(0)?.toString().orEmpty().uppercase(Locale.US)
                    val keyB64 = args.getOrNull(1)?.toString().orEmpty()
                    val dataB64 = args.getOrNull(2)?.toString().orEmpty()
                    val jAlgo = when (algo) {
                        "MD5", "HMACMD5" -> "HmacMD5"
                        "SHA1", "HMACSHA1" -> "HmacSHA1"
                        "SHA512", "HMACSHA512" -> "HmacSHA512"
                        else -> "HmacSHA256"
                    }
                    val keyBytes = if (keyB64.isNotEmpty()) Base64.decode(keyB64, Base64.DEFAULT) else ByteArray(0)
                    val dataBytes = if (dataB64.isNotEmpty()) Base64.decode(dataB64, Base64.DEFAULT) else ByteArray(0)
                    val mac = Mac.getInstance(jAlgo)
                    mac.init(SecretKeySpec(keyBytes, jAlgo))
                    Base64.encodeToString(mac.doFinal(dataBytes), Base64.NO_WRAP)
                }.getOrElse { "__ERR__:${it.message.orEmpty()}" }
            }
            quickJs.function("__native_log") { args ->
                val state = stateRef.get()
                if (state != null && !state.isDisposed.get()) {
                    val msg = args.getOrNull(0)?.toString().orEmpty()
                    synchronized(state.logs) {
                        if (state.logs.size < 40) state.logs.add(msg)
                    }
                }
                ""
            }

            // Host Jsoup HTML bridge for cheerio.load(html)
            quickJs.function("__native_html_parse") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.docs.size >= 6) return@function "0"
                runCatching {
                    val html = args.getOrNull(0)?.toString().orEmpty().take(450_000)
                    val docId = state.nextId.getAndIncrement()
                    state.docs[docId] = Jsoup.parse(html)
                    docId.toString()
                }.getOrDefault("0")
            }
            quickJs.function("__native_html_select") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 1_800) return@function "[]"
                val scopeId = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val selector = args.getOrNull(1)?.toString().orEmpty()
                val isDoc = args.getOrNull(2)?.toString() == "1"
                val found = mutableListOf<Element>()
                runCatching {
                    if (isDoc) {
                        state.docs[scopeId]?.select(selector)?.let { found.addAll(it) }
                    } else {
                        state.elementsMap[scopeId]?.forEach { el ->
                            found.addAll(el.select(selector))
                        }
                    }
                }
                val ids = JSONArray()
                for (el in found) {
                    if (state.elementsMap.size >= 1_800) break
                    val eid = state.nextId.getAndIncrement()
                    state.elementsMap[eid] = listOf(el)
                    ids.put(eid)
                }
                ids.toString()
            }
            quickJs.function("__native_html_text") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get()) return@function ""
                val idsJson = args.getOrNull(0)?.toString().orEmpty()
                val ids = runCatching { JSONArray(idsJson) }.getOrNull() ?: return@function ""
                val sb = StringBuilder()
                for (i in 0 until ids.length()) {
                    state.elementsMap[ids.optInt(i)]?.firstOrNull()?.let { el ->
                        if (sb.isNotEmpty()) sb.append(" ")
                        sb.append(el.text())
                    }
                }
                sb.toString().trim()
            }
            quickJs.function("__native_html_html") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get()) return@function ""
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function ""
                state.elementsMap[id]?.firstOrNull()?.html().orEmpty()
            }
            quickJs.function("__native_html_attr") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get()) return@function ""
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function ""
                val name = args.getOrNull(1)?.toString().orEmpty()
                val el = state.elementsMap[id]?.firstOrNull() ?: return@function ""
                if (el.hasAttr(name)) el.attr(name) else ""
            }
            quickJs.function("__native_html_has_class") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get()) return@function "0"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "0"
                val cls = args.getOrNull(1)?.toString().orEmpty()
                if (state.elementsMap[id]?.firstOrNull()?.hasClass(cls) == true) "1" else "0"
            }
            quickJs.function("__native_html_parent") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 1_800) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val p = state.elementsMap[id]?.firstOrNull()?.parent() ?: return@function "[]"
                val pid = state.nextId.getAndIncrement()
                state.elementsMap[pid] = listOf(p)
                JSONArray().put(pid).toString()
            }
            quickJs.function("__native_html_children") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 1_800) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val out = JSONArray()
                val children = state.elementsMap[id]?.firstOrNull()?.children() ?: return@function "[]"
                for (ch in children) {
                    if (state.elementsMap.size >= 1_800) break
                    val cid = state.nextId.getAndIncrement()
                    state.elementsMap[cid] = listOf(ch)
                    out.put(cid)
                }
                out.toString()
            }
            quickJs.function("__native_html_nav") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 1_800) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val op = args.getOrNull(1)?.toString().orEmpty()
                val sel = args.getOrNull(2)?.toString().orEmpty().trim()
                val el = state.elementsMap[id]?.firstOrNull() ?: return@function "[]"
                val results = mutableListOf<Element>()
                runCatching {
                    when (op) {
                        "next" -> {
                            val n = el.nextElementSibling()
                            if (n != null && (sel.isEmpty() || n.`is`(sel))) results.add(n)
                        }
                        "prev" -> {
                            val p = el.previousElementSibling()
                            if (p != null && (sel.isEmpty() || p.`is`(sel))) results.add(p)
                        }
                        "nextAll" -> {
                            var cur = el.nextElementSibling()
                            while (cur != null) {
                                if (sel.isEmpty() || cur.`is`(sel)) results.add(cur)
                                cur = cur.nextElementSibling()
                            }
                        }
                        "siblings" -> {
                            el.siblingElements().forEach { s ->
                                if (sel.isEmpty() || s.`is`(sel)) results.add(s)
                            }
                        }
                        "closest" -> {
                            if (sel.isNotEmpty()) el.closest(sel)?.let { results.add(it) }
                        }
                        "filter" -> {
                            if (sel.isEmpty() || el.`is`(sel)) results.add(el)
                        }
                        "not" -> {
                            if (sel.isNotEmpty() && !el.`is`(sel)) results.add(el)
                        }
                        "is" -> {
                            if (sel.isNotEmpty() && el.`is`(sel)) results.add(el)
                        }
                    }
                }
                val out = JSONArray()
                for (r in results) {
                    if (state.elementsMap.size >= 1_800) break
                    val rid = state.nextId.getAndIncrement()
                    state.elementsMap[rid] = listOf(r)
                    out.put(rid)
                }
                out.toString()
            }

            // Inject Node/Browser polyfills + require('cheerio'|'crypto'|'url'|'querystring') once per VM
            quickJs.evaluate<Any?>(NUVIO_JS_POLYFILL_BOOTSTRAP)

            // Evaluate scraper module once per VM so internal caches (seedCache/cookies/baseUrls) stay warm
            val wrappedCode = """
                (function() {
                    var module = { exports: {} };
                    var exports = module.exports;
                    $code
                    globalThis.__scraperExports = module.exports || exports;
                    if (typeof globalThis.__scraperExports.getStreams !== 'function' && typeof getStreams === 'function') {
                        globalThis.__scraperExports.getStreams = getStreams;
                    }
                })();
            """.trimIndent()
            quickJs.evaluate<Any?>(wrappedCode)
            return WarmScriptVm(scriptKey, generation, quickJs, stateRef)
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                runCatching { quickJs.close() }
            }
            throw t
        }
    }

    private suspend fun executeInQuickJsWithSlot(
        slot: VmSlot,
        scriptKey: String,
        code: String,
        tmdbId: String,
        mediaType: String,
        season: Int,
        episode: Int,
        title: String = "",
        year: String = "",
        imdbId: String = "",
        originalLanguage: String = "",
        altTitles: List<String> = emptyList(),
        kitsuId: String = ""
    ): String {
        return withContext(slot.dispatcher) {
                val nowMs = System.currentTimeMillis()
                // Evict stale warm VMs before acquiring/creating a runtime to keep native RAM bounded
                val staleKeys = slot.warmVms.entries
                    .filter { (k, vm) -> k != scriptKey && nowMs - vm.lastUsedAtMs > warmVmIdleTtlMs }
                    .map { it.key }
                staleKeys.forEach { staleKey ->
                    slot.warmVms.remove(staleKey)?.let { staleVm ->
                        slot.loadedScripts.remove(staleKey)
                        withContext(NonCancellable) { runCatching { staleVm.quickJs.close() } }
                    }
                }

                val expectedGen = currentScriptGeneration(scriptKey)
                val existingVm = slot.warmVms[scriptKey]
                val reusableVm = if (existingVm != null && existingVm.generation != expectedGen) {
                    slot.warmVms.remove(scriptKey)
                    slot.loadedScripts.remove(scriptKey)
                    withContext(NonCancellable) { runCatching { existingVm.quickJs.close() } }
                    null
                } else {
                    existingVm?.apply { lastUsedAtMs = nowMs }
                }
                val memPressure = isUnderMemoryPressure()
                val prevTrim = lastMemTrimAtMs.get()
                if (memPressure && nowMs - prevTrim > 8_000L && lastMemTrimAtMs.compareAndSet(prevTrim, nowMs)) {
                    trimWarmVmsAsync()
                }
                val warmCap = if (memPressure) 1 else effectiveMaxWarmVmsPerSlot()
                val activeVm: WarmScriptVm = if (reusableVm != null) {
                    reusableVm
                } else {
                    // When creating a new VM under memory pressure, evict this slot's existing warm VMs first
                    if (memPressure && slot.warmVms.isNotEmpty()) {
                        val toEvict = slot.warmVms.entries.toList()
                        slot.warmVms.clear()
                        slot.loadedScripts.clear()
                        toEvict.forEach { (_, evicted) ->
                            withContext(NonCancellable) { runCatching { evicted.quickJs.close() } }
                        }
                    }
                    val created = createWarmScriptVm(slot, scriptKey, expectedGen, code)
                    slot.warmVms[scriptKey] = created
                    slot.loadedScripts.add(scriptKey)
                    while (slot.warmVms.size > warmCap) {
                        val eldestKey = slot.warmVms.keys.firstOrNull() ?: break
                        if (eldestKey == scriptKey && slot.warmVms.size <= 1) break
                        val evicted = slot.warmVms.remove(eldestKey)
                        slot.loadedScripts.remove(eldestKey)
                        if (evicted != null) {
                            withContext(NonCancellable) { runCatching { evicted.quickJs.close() } }
                        }
                    }
                    created
                }

                val state = VmInvocationState()
                activeVm.stateRef.set(state)
                var keepWarm = false
                try {
                    val callArgsJson = JSONObject().apply {
                        if (title.isNotBlank()) {
                            put("title", title)
                            put("name", title)
                        }
                        if (year.isNotBlank()) {
                            put("year", year)
                            put("releaseYear", year)
                            put("releaseDate", "$year-01-01")
                        }
                        if (imdbId.startsWith("tt", ignoreCase = true)) {
                            put("imdbId", imdbId)
                            put("imdb_id", imdbId)
                        }
                        if (originalLanguage.isNotBlank()) {
                            put("originalLanguage", originalLanguage)
                            put("original_language", originalLanguage)
                        }
                        if (kitsuId.isNotBlank()) put("kitsuId", kitsuId)
                        if (altTitles.isNotEmpty()) {
                            val distinctAlts = altTitles.distinct().take(8)
                            put("altTitles", JSONArray(distinctAlts))
                            put("alternativeTitles", JSONArray(distinctAlts))
                        }
                        put("mediaType", mediaType)
                    }.toString()
                    val seasonArg = if (mediaType == "tv") season.toString() else "undefined"
                    val episodeArg = if (mediaType == "tv") episode.toString() else "undefined"
                    val invokeJs = """
                        (async () => {
                            const callArgs = $callArgsJson;
                            globalThis.__CALL_ARGS__ = callArgs;
                            const exp = globalThis.__scraperExports || {};
                            const fn = exp.getStreams || globalThis.getStreams;
                            if (typeof fn !== 'function') return '[]';
                            const out = await fn(${JSONObject.quote(tmdbId)}, ${JSONObject.quote(mediaType)}, $seasonArg, $episodeArg, callArgs);
                            return JSON.stringify(Array.isArray(out) ? out : []);
                        })()
                    """.trimIndent()

                    var evalFailed = false
                    val result = runCatching { activeVm.quickJs.evaluate<String?>(invokeJs) }.getOrElse { err ->
                        if (err is CancellationException) throw err
                        evalFailed = true
                        null
                    } ?: "[]"

                    keepWarm = !evalFailed
                    result
                } finally {
                    state.isDisposed.set(true)
                    state.activeCalls.forEach { call -> runCatching { call.cancel() } }
                    state.activeCalls.clear()
                    state.sleepWaiters.values.forEach { it.complete(false) }
                    state.sleepWaiters.clear()
                    state.docs.clear()
                    state.elementsMap.clear()
                    activeVm.stateRef.compareAndSet(state, null)
                    if (!keepWarm) {
                        slot.warmVms.remove(scriptKey, activeVm)
                        slot.loadedScripts.remove(scriptKey)
                        withContext(NonCancellable) {
                            runCatching { activeVm.quickJs.close() }
                        }
                    }
                }
            }
    }

    private suspend fun executeOkHttpFetch(url: String, optsJson: String, state: VmInvocationState? = null): String =
        withContext(Dispatchers.IO) {
            if (state?.isDisposed?.get() == true) {
                return@withContext """{"ok":false,"status":0,"statusText":"Cancelled","url":"","headers":{},"body":""}"""
            }
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                return@withContext JSONObject().apply {
                    put("ok", false); put("status", 0); put("statusText", "Invalid URL")
                    put("url", url); put("headers", JSONObject()); put("body", "")
                }.toString()
            }
            var effectiveUrl = url.trim()
            if (effectiveUrl.contains("euthopiar-vault.sehgalvansh716.workers.dev", ignoreCase = true)) {
                effectiveUrl = effectiveUrl.replace("euthopiar-vault.sehgalvansh716.workers.dev", "db.wecollege.net", ignoreCase = true)
            }
            val nowMs = System.currentTimeMillis()
            val reqHost = runCatching { android.net.Uri.parse(effectiveUrl).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
            if (reqHost in permanentDeadHosts || (deadFetchHostUntilMs[reqHost] ?: 0L) > nowMs) {
                return@withContext JSONObject().apply {
                    put("ok", false); put("status", 404); put("statusText", "Cached dead host")
                    put("url", effectiveUrl); put("headers", JSONObject()); put("body", "")
                }.toString()
            }
            val cleanFetchKey = effectiveUrl.lowercase(Locale.US)
            if ((deadFetchUrlUntilMs[cleanFetchKey] ?: 0L) > nowMs) {
                return@withContext JSONObject().apply {
                    put("ok", false); put("status", 404); put("statusText", "Cached 404")
                    put("url", effectiveUrl); put("headers", JSONObject()); put("body", "")
                }.toString()
            }
            val opts = runCatching { JSONObject(optsJson) }.getOrNull()
            val method = opts?.optString("method", "GET")?.uppercase(Locale.US)?.ifBlank { "GET" } ?: "GET"
            val reqBuilder = Request.Builder().url(effectiveUrl)
            var hasUa = false
            var existingCookie: String? = null
            val outgoingHeaders = LinkedHashMap<String, String>()
            opts?.optJSONObject("headers")?.let { ho ->
                val keys = ho.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = ho.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) {
                        if (k.equals("User-Agent", true)) hasUa = true
                        if (k.equals("Cookie", true)) {
                            existingCookie = v
                        } else {
                            outgoingHeaders[k] = v
                            reqBuilder.header(k, v)
                        }
                    }
                }
            }
            val cachedCfCookie = if (reqHost.isNotBlank()) WebViewCloudflareBypass.cookieHeaderFor(reqHost) else null
            val mergedCookie = WebViewCloudflareBypass.mergeCookieHeaders(existingCookie, cachedCfCookie)
            if (!mergedCookie.isNullOrBlank()) {
                outgoingHeaders["Cookie"] = mergedCookie
                reqBuilder.header("Cookie", mergedCookie)
            }
            val cachedCfUa = if (reqHost.isNotBlank()) WebViewCloudflareBypass.userAgentFor(reqHost) else null
            val resolvedUa = when {
                !cachedCfUa.isNullOrBlank() && !hasUa -> cachedCfUa
                !hasUa -> defaultUa
                else -> outgoingHeaders.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: defaultUa
            }
            if (!hasUa) {
                reqBuilder.header("User-Agent", resolvedUa)
                outgoingHeaders["User-Agent"] = resolvedUa
            }

            val rawBody = opts?.optString("body")?.takeIf { it.isNotEmpty() && opts.has("body") && !opts.isNull("body") }
            when (method) {
                "POST", "PUT", "PATCH", "DELETE" -> {
                    val ct = opts?.optJSONObject("headers")?.optString("Content-Type")
                        ?.takeIf { it.isNotBlank() } ?: "application/x-www-form-urlencoded"
                    val reqBody = (rawBody ?: "").toRequestBody(ct.toMediaTypeOrNull())
                    reqBuilder.method(method, reqBody)
                }
                "HEAD" -> reqBuilder.head()
                else -> reqBuilder.get()
            }

            val req = reqBuilder.build()
            val hasRangeProbe = !req.header("Range").isNullOrBlank()
            val manualRedirect = opts?.optString("redirect")?.equals("manual", ignoreCase = true) == true
            val client = if (manualRedirect) noRedirectHttpClient else httpClient
            val maxAttempts = 1
            var lastErr: Exception? = null
            for (attempt in 1..maxAttempts) {
                if (state?.isDisposed?.get() == true) break
                val call = client.newCall(req)
                state?.activeCalls?.add(call)
                try {
                    var respCode = 0
                    var respOk = false
                    var respMsg = ""
                    var respFinalUrl = url
                    var contentType = ""
                    var isBinaryMedia = false
                    var bodyStr = ""
                    val respHeaders = JSONObject()
                    call.execute().use { resp ->
                        respCode = resp.code
                        respOk = resp.isSuccessful
                        respMsg = resp.message
                        respFinalUrl = resp.request.url.toString()
                        for (name in resp.headers.names()) {
                            val lower = name.lowercase(Locale.US)
                            val value = if (lower == "set-cookie") {
                                resp.headers(name).joinToString("; ")
                            } else {
                                resp.header(name).orEmpty()
                            }
                            respHeaders.put(lower, value)
                        }
                        contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                        isBinaryMedia = contentType.startsWith("video/") ||
                            contentType.startsWith("audio/") ||
                            contentType.startsWith("application/octet-stream") ||
                            contentType.startsWith("binary/")
                        // Never drain multi-GB MP4/MKV/TS streams when a CDN ignores Range or returns binary video!
                        val bodyLimitBytes = when {
                            method == "HEAD" -> 0
                            hasRangeProbe || isBinaryMedia -> 4_096
                            isLowMemoryDevice -> 650_000
                            else -> 950_000
                        }
                        bodyStr = if (bodyLimitBytes <= 0) {
                            ""
                        } else {
                            runCatching {
                                val src = resp.body?.source() ?: return@runCatching ""
                                val out = java.io.ByteArrayOutputStream(minOf(bodyLimitBytes, 8192))
                                val buf = ByteArray(4096)
                                var remaining = bodyLimitBytes
                                while (remaining > 0 && state?.isDisposed?.get() != true) {
                                    val n = src.read(buf, 0, minOf(buf.size, remaining))
                                    if (n == -1) break
                                    out.write(buf, 0, n)
                                    remaining -= n
                                }
                                String(out.toByteArray(), StandardCharsets.UTF_8)
                            }.getOrDefault("")
                        }
                    }
                    if (respOk || respCode in 200..399) {
                        clearDeadFetchHostFailure(reqHost)
                    }
                    val isInteractiveCaptcha = reqHost.isNotBlank() &&
                        respCode in setOf(403, 503, 429) &&
                        contentType.contains("text/html") &&
                        WebViewCloudflareBypass.isInteractiveCaptcha(bodyStr)
                    val isChallengeHtml = reqHost.isNotBlank() &&
                        !isInteractiveCaptcha &&
                        WebViewCloudflareBypass.isCloudflareChallenge(respCode, contentType, bodyStr)
                    if (isInteractiveCaptcha) {
                        recordDeadFetchHostFailure(reqHost, 20L * 1000L, minStreak = 4)
                    } else if (isChallengeHtml && method == "GET" && !hasRangeProbe && !manualRedirect && !isBinaryMedia && state?.isDisposed?.get() != true) {
                        val bypass = WebViewCloudflareBypass.fetchWithBypass(
                            url = url,
                            userAgent = resolvedUa,
                            headers = outgoingHeaders,
                            timeoutMs = 4_500L
                        )
                        if (bypass != null && bypass.body.isNotBlank()) {
                            clearDeadFetchHostFailure(reqHost)
                            val mergedHeaders = JSONObject(respHeaders.toString())
                            if (bypass.cookieHeader.isNotBlank()) {
                                mergedHeaders.put("set-cookie", bypass.cookieHeader)
                            }
                            return@withContext JSONObject().apply {
                                put("ok", true)
                                put("status", bypass.status)
                                put("statusText", "OK")
                                put("url", bypass.finalUrl)
                                put("headers", mergedHeaders)
                                put("body", bypass.body)
                            }.toString()
                        } else {
                            recordDeadFetchHostFailure(reqHost, 20L * 1000L, minStreak = 4)
                        }
                    } else if (respCode == 403 && reqHost.isNotBlank() && contentType.contains("text/html") && WebViewCloudflareBypass.isHardBlocked(bodyStr)) {
                        recordDeadFetchHostFailure(reqHost, 20L * 1000L, minStreak = 5)
                    } else if (respCode in setOf(502, 503, 521, 522, 523, 525, 526, 530) && reqHost.isNotBlank()) {
                        recordDeadFetchHostFailure(reqHost, 15L * 1000L, minStreak = 5)
                    } else if (respCode == 404 && !hasRangeProbe && method == "GET") {
                        deadFetchUrlUntilMs[cleanFetchKey] = System.currentTimeMillis() + 20L * 1000L
                    }
                    return@withContext JSONObject().apply {
                        put("ok", respOk)
                        put("status", respCode)
                        put("statusText", respMsg)
                        put("url", respFinalUrl)
                        put("headers", respHeaders)
                        put("body", bodyStr)
                    }.toString()
                } catch (e: Exception) {
                    lastErr = e
                    if ((e is java.net.UnknownHostException || e is java.net.SocketTimeoutException) && reqHost.isNotBlank()) {
                        val cdMs = if (e is java.net.UnknownHostException) 25L * 1000L else 15L * 1000L
                        recordDeadFetchHostFailure(reqHost, cdMs, minStreak = 4)
                        break
                    }
                    val isRetryableTimeout = e is java.io.InterruptedIOException ||
                        e is java.net.SocketException ||
                        e is java.net.ConnectException
                    if (attempt < maxAttempts && isRetryableTimeout && state?.isDisposed?.get() != true) {
                        kotlinx.coroutines.delay(100L)
                        continue
                    }
                } finally {
                    state?.activeCalls?.remove(call)
                }
            }
            JSONObject().apply {
                put("ok", false)
                put("status", 0)
                put("statusText", lastErr?.message ?: "Network error")
                put("url", url)
                put("headers", JSONObject())
                put("body", "")
            }.toString()
        }

    private fun isStreamTitleCompatible(
        candidateLabel: String,
        targetTitle: String,
        altTitles: List<String>,
        hasFilenameHint: Boolean = false
    ): Boolean {
        val raw = candidateLabel.substringBefore("\n").trim()
        if (raw.isBlank()) return true
        // Only run strict title verification when the scraper returned an actual release filename/descriptor
        // (never reject clean server/CDN display names like "BingeBang Rive 2160p", "FastCloud", "Hindi Dub Server 1")
        val looksLikeReleaseTitle = hasFilenameHint || Regex(
            "(?:\\(\\s*(?:19\\d{2}|20\\d{2})\\s*\\)|\\bS0*\\d{1,2}\\s*E0*\\d{1,4}\\b|\\.(?:mkv|mp4|avi)\\b|\\b(?:web-?dl|webrip|bluray|bdrip|brrip|hdrip|hdcam|camrip|x264|x265|hevc)\\b)",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(raw)
        if (!looksLikeReleaseTitle) return true
        val stopWords = setOf(
            "the", "and", "for", "with", "from", "of", "in", "on", "to", "a", "an",
            "auto", "server", "mirror", "link", "stream", "direct", "fast", "cdn", "backup", "fallback",
            "premium", "quality", "hd", "fhd", "uhd", "sd", "4k", "2160p", "1080p", "720p", "480p", "360p",
            "sub", "dub", "subbed", "dubbed", "esub", "hindi", "hin", "english", "eng", "japanese", "jpn",
            "tamil", "telugu", "malayalam", "kannada", "bengali", "bangla", "korean", "german", "ger",
            "dual", "multi", "audio", "web", "dl", "webdl", "webrip", "bluray", "hdrip", "hevc", "x264", "x265",
            "10bit", "mp4", "mkv", "hls", "m3u8", "movie", "film", "series", "season", "episode", "ep",
            "streamflix", "vidlink", "vidnest", "vixsrc", "vidrock", "vidfast", "videasy", "bingr", "movy",
            "racz", "netout", "arrowtv", "freekz", "fmovies", "netmirror", "movieblast", "4khdhub", "hdhub4u",
            "moviesdrive", "vegamovies", "movies4u", "uhdmovies", "anikage", "animesalt", "anikoto", "anikototv",
            "reanime", "animesky", "allwish", "dahmermovies", "toonstream", "castle", "plavio", "palvio",
            "koto", "hdhub", "tv", "pro", "vip", "main", "primary", "bingebang", "rive", "cinezo", "vidsrc",
            "superembed", "autoembed", "flixhq", "sflix", "myflixer", "pixeldrain", "hubcloud", "workers", "cloudflare",
            "flicx", "flixindia", "onstreak", "niakvio", "asura", "streamline", "dhakaflix", "doom", "desiflix",
            "showbox", "ting", "cartoon", "kids", "full", "new", "hq", "org", "original", "brrip", "hdtv",
            "amzn", "nf", "dsnp", "hs", "zee5", "jiocinema", "sonyliv", "crunchyroll", "hidive", "bilibili",
            "eps", "part", "vol", "s1", "s2", "e1", "e2", "provider", "source", "mirror", "node", "cdn1", "cdn2"
        )
        // Only inspect text before release markers / bracketed server tags
        val stripped = raw
            .replace(Regex("\\[[^\\]]*]"), " ")
            .replace(Regex("\\(\\s*(?:19\\d{2}|20\\d{2}|fallback|premium|sub|dub|hindi|eng|dual)\\s*\\)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\bS0*\\d{1,2}\\s*E0*\\d{1,4}\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b(?:19\\d{2}|20\\d{2}|\\d{3,4}p|web-?dl|webrip|bluray|hevc|x264|x265)\\b", RegexOption.IGNORE_CASE), " ")
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .trim()
        val candTokens = stripped.split(Regex("\\s+")).filter { it.length >= 2 && it !in stopWords }
        if (candTokens.isEmpty()) return true

        val lowRaw = raw.lowercase(Locale.US)
        val lowTarget = targetTitle.lowercase(Locale.US)
        if ((lowRaw.contains("godzilla") || lowRaw.contains("gojira")) &&
            (lowTarget.contains("godzilla") || lowTarget.contains("gojira"))
        ) {
            if (lowTarget.contains("minus") || lowTarget.contains("-1.0") || lowTarget.contains("1.0") || lowTarget.contains("zero")) {
                if (lowRaw.contains("minus") || lowRaw.contains("-1.0") || lowRaw.contains("1.0") || lowRaw.contains("zero") || lowRaw.contains("2023")) {
                    return true
                }
            } else {
                return true
            }
        }

        val extraRefs = buildList {
            add(targetTitle)
            addAll(altTitles)
            val lowT = targetTitle.lowercase(Locale.US)
            if (lowT.contains("godzilla") || lowT.contains("gojira")) {
                add("godzilla")
                add("gojira")
                add("godzilla -1.0")
                add("gojira -1.0")
                add("godzilla minus one")
                add("gojira minus one")
                add("godzilla minus zero")
                add("gojira minus zero")
                add("-1.0")
                add("1.0")
            }
            if (lowT.contains("minus one") || lowT.contains("minus zero") || lowT.contains("-1.0")) {
                add("minus one")
                add("minus zero")
                add("-1.0")
                add("1.0")
            }
            if (lowT.contains("doraemon") || lowT.contains("doremon") || lowT.contains("nobita")) {
                add("doraemon"); add("doremon"); add("nobita")
            }
            if (lowT.contains("shin chan") || lowT.contains("shinchan")) {
                add("shinchan"); add("shin chan"); add("crayon shin")
            }
        }
        val refs = extraRefs.map { t ->
            t.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { it.length >= 2 && it !in stopWords }
        }.filter { it.isNotEmpty() }
        if (refs.isEmpty()) return true

        fun isFuzzyTokenMatch(a: String, b: String): Boolean {
            if (a == b) return true
            if (a.length >= 4 && b.length >= 4 && (a.contains(b) || b.contains(a))) return true
            if (a.length >= 5 && b.length >= 5 && kotlin.math.abs(a.length - b.length) <= 1) {
                var i = 0; var j = 0; var edits = 0
                while (i < a.length && j < b.length) {
                    if (a[i] == b[j]) { i++; j++ }
                    else {
                        edits++
                        if (edits > 1) return false
                        if (a.length > b.length) i++
                        else if (b.length > a.length) j++
                        else { i++; j++ }
                    }
                }
                if (i < a.length || j < b.length) edits++
                return edits <= 1
            }
            return false
        }

        val candJoined = candTokens.joinToString("")
        return refs.any { refTokens ->
            val refJoined = refTokens.joinToString("")
            candTokens.any { ct -> refTokens.any { rt -> isFuzzyTokenMatch(ct, rt) } } ||
                (refJoined.length >= 4 && (candJoined.contains(refJoined) || refJoined.contains(candJoined)))
        }
    }

    private fun parseRawStreamsJson(
        rawJson: String,
        scraper: ScraperMeta,
        mediaType: String,
        fallbackTitle: String,
        altTitles: List<String> = emptyList(),
        isAnimeTarget: Boolean = false
    ): StreamResolutionResult {
        val arr = runCatching { JSONArray(rawJson) }.getOrNull()
            ?: return StreamResolutionResult(emptyList(), emptyList())
        val sources = mutableListOf<StreamSource>()
        val subs = mutableListOf<SubtitleTrack>()
        val seenUrls = hashSetOf<String>()
        val cleanName = scraper.name.replace(Regex("[^\\p{L}\\p{N}\\s.\\-_]"), "").trim().ifBlank { scraper.name }

        for (i in 0 until minOf(arr.length(), 120)) {
            val raw = arr.optJSONObject(i) ?: continue
            var streamUrl = raw.optString("url").ifBlank { raw.optString("file") }.trim()
            if (streamUrl.startsWith("//")) streamUrl = "https:$streamUrl"
            if (streamUrl.contains("/extract", true)) {
                val inner = runCatching {
                    android.net.Uri.parse(streamUrl).getQueryParameter("url")?.trim().orEmpty()
                }.getOrDefault("")
                if (inner.startsWith("http", true)) streamUrl = inner else continue
            }
            val pdMatch = Regex("^https?://(pixeldrain\\.(?:com|dev|net))/u/([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
                .find(streamUrl)
            if (pdMatch != null) {
                streamUrl = "https://${pdMatch.groupValues[1]}/api/file/${pdMatch.groupValues[2]}?download"
            }
            if (!streamUrl.startsWith("http://", true) && !streamUrl.startsWith("https://", true)) continue
            if (Regex("stravo|starvo|hyper\\.stravo|hakunaymatata", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)) continue
            if (!seenUrls.add(streamUrl)) continue

            val nameStr = raw.optString("name")
            val titleStr = raw.optString("title")
            val descStr = raw.optString("description")
            val qualRaw = raw.optString("quality")
            val sizeRaw = raw.optString("size").trim().takeIf { it.isNotBlank() }
            val rawLang = raw.optString("language").trim()
            val audioObj = raw.optJSONObject("audio")
            val audioPrimary = audioObj?.optString("primary").orEmpty()
            val rawTypeFmt = raw.optString("format").ifBlank { raw.optString("type") }.trim()
            val hints = raw.optJSONObject("behaviorHints")
            val hintFile = hints?.optString("filename").orEmpty()
            val combinedText = "$nameStr $titleStr $descStr $qualRaw $hintFile $rawLang $audioPrimary"

            if (blockedTubeRegex.containsMatchIn("$streamUrl $combinedText $cleanName")) continue
            if (blockedLiveRegex.containsMatchIn(combinedText)) continue
            if (Regex("/test/segment_", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)) continue
            if (Regex("/tg/go|/slowdown|/wp-login\\.php|/cdn-cgi/", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)) continue
            if (Regex("\\b(mixdrop\\.|streamtape\\.|doodstream\\.|dood\\.|filemoon\\.|voe\\.sx|upstream\\.to|dropload\\.|vidhide\\.|lulustream\\.|streamwish\\.)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl) &&
                !Regex("\\.(mp4|mkv|webm|m3u8)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)
            ) continue
            val isAnimeScraper = scraper.supportedTypes.any { it.equals("anime", true) } ||
                animeScraperKeywords.containsMatchIn("${scraper.id} ${scraper.name}")
            if (!isAnimeScraper && !isAnimeTarget &&
                !isStreamTitleCompatible(hintFile.ifBlank { titleStr }, fallbackTitle, altTitles, hasFilenameHint = hintFile.isNotBlank())
            ) continue

            val isHls = rawTypeFmt.equals("hls", true) || rawTypeFmt.equals("m3u8", true) ||
                streamUrl.contains(".m3u8", true) ||
                Regex("/m3u8(?:/|\\?|$)|\\b(m3u8|hls)\\b", RegexOption.IGNORE_CASE).containsMatchIn("$streamUrl $combinedText")
            val quality = extractQualityLabel("$qualRaw $combinedText")
            val lang = extractAudioLanguage(combinedText, scraper.contentLanguage)

            val headersMap = linkedMapOf<String, String>()
            hints?.optJSONObject("proxyHeaders")?.optJSONObject("request")?.let { ho ->
                val ks = ho.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    val v = ho.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) headersMap[k] = v
                }
            }
            raw.optJSONObject("headers")?.let { ho ->
                val ks = ho.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    val v = ho.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) headersMap[k] = v
                }
            }

            var displayLabel = titleStr.ifBlank { nameStr }.ifBlank { hintFile }.ifBlank { "$cleanName · $quality" }
                .substringBefore("\n")
                .trim()
            if (mediaType == "movie") {
                displayLabel = displayLabel.replace(Regex("\\bS0?1\\s*E0?1\\b", RegexOption.IGNORE_CASE), "").trim()
            }
            if (displayLabel.isBlank()) displayLabel = "$fallbackTitle · $quality"

            val isTs = !isHls && (rawTypeFmt.equals("ts", true) || Regex("\\.ts(?:\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl))
            val isMkv = !isHls && !isTs && (rawTypeFmt.equals("mkv", true) ||
                Regex("\\.(mkv|avi|flv|wmv)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl))

            val isEuthopiarScraper = scraper.baseUrl.contains("TheARCreactorGUY/Plugins", ignoreCase = true) ||
                scraper.author.contains("Euthopiar", ignoreCase = true)
            val normalizedName = normalizeDirectProviderName(scraper.id, cleanName)
            val prettyProviderName = if (isEuthopiarScraper) {
                "Euthopiar ($normalizedName)"
            } else {
                normalizedName
            }
            sources.add(
                StreamSource(
                    id = "nuvio-local-${scraper.id}-$i-${streamUrl.hashCode()}",
                    providerName = prettyProviderName,
                    label = displayLabel.take(108),
                    quality = quality,
                    url = streamUrl,
                    format = if (isHls) "hls" else if (isTs) "ts" else if (isMkv) "mkv" else "mp4",
                    audioLanguage = lang,
                    sizeLabel = sizeRaw,
                    isDirectPlayable = true,
                    isVerified = true,
                    note = "Direct QuickJS · $prettyProviderName · $lang · $quality",
                    headers = headersMap,
                    isP2P = false
                )
            )

            raw.optJSONArray("subtitles")?.let { sa ->
                for (si in 0 until sa.length()) {
                    val sub = sa.optJSONObject(si) ?: continue
                    val subUrl = sub.optString("url").ifBlank { sub.optString("file") }.trim()
                    if (!subUrl.startsWith("http", true)) continue
                    val sLang = sub.optString("lang").ifBlank { sub.optString("language").ifBlank { "en" } }
                    val sLabel = sub.optString("label").ifBlank { sub.optString("language").ifBlank { "Subtitle" } }
                    subs.add(
                        SubtitleTrack(
                            id = "nuvio-local-sub-${scraper.id}-$i-$si",
                            label = sLabel,
                            language = sLang,
                            url = subUrl
                        )
                    )
                }
            }
        }

        // Order fastest Hindi/720p direct playback first (MP4 -> HLS -> MKV) and cap per scraper to keep results diverse
        val sortedSources = sources.sortedWith(
            compareBy<StreamSource>(
                {
                    val langLow = "${it.audioLanguage} ${it.label}".lowercase(Locale.US)
                    if (langLow.contains("hindi") || langLow.contains("dual") || langLow.contains("multi")) 0 else 1
                },
                {
                    when (it.format.lowercase(Locale.US)) {
                        "mp4" -> 0
                        "hls" -> 1
                        else -> 2
                    }
                },
                {
                    val q = it.quality.lowercase(Locale.US)
                    when {
                        q.contains("720") -> 0
                        q.contains("1080") -> 1
                        q.contains("480") -> 2
                        else -> 3
                    }
                }
            )
        ).take(4)
        return StreamResolutionResult(sortedSources, subs)
    }

    private fun parseManifestJson(manifestUrl: String, body: String): ManifestPayload? {
        return runCatching {
            val obj = JSONObject(body)
            val baseUrl = manifestUrl.substringBeforeLast("/")
            val scrapersArr = obj.optJSONArray("scrapers") ?: JSONArray()
            val scrapers = buildList {
                for (i in 0 until scrapersArr.length()) {
                    val s = scrapersArr.optJSONObject(i) ?: continue
                    val id = s.optString("id").trim()
                    val filename = s.optString("filename").trim()
                    if (id.isBlank() || filename.isBlank()) continue
                    val langs = buildList {
                        s.optJSONArray("contentLanguage")?.let { a ->
                            for (j in 0 until a.length()) a.optString(j).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                    val types = buildList {
                        s.optJSONArray("supportedTypes")?.let { a ->
                            for (j in 0 until a.length()) a.optString(j).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                    add(
                        ScraperMeta(
                            id = id,
                            name = s.optString("name").ifBlank { id },
                            filename = filename,
                            description = s.optString("description"),
                            enabled = s.optBoolean("enabled", true),
                            supportedTypes = types,
                            contentLanguage = langs,
                            baseUrl = baseUrl,
                            version = s.optString("version").trim(),
                            author = s.optString("author").trim()
                        )
                    )
                }
            }
            ManifestPayload(
                name = obj.optString("name", "Nuvio Repo"),
                version = obj.optString("version", "1.0"),
                baseUrl = baseUrl,
                scrapers = scrapers
            )
        }.getOrNull()
    }

    private fun fetchScriptCode(
        scriptUrl: String,
        forceRefresh: Boolean = false,
        expectedVersion: String = ""
    ): String? {
        val now = System.currentTimeMillis()
        val deadKey = scriptUrl.lowercase(Locale.US)
        if (!forceRefresh && (deadScriptUntilMs[deadKey] ?: 0L) > now) {
            return null
        }
        val diskMeta = readDiskMeta("scripts", scriptUrl)
        val versionMismatch = expectedVersion.isNotBlank() &&
            diskMeta != null &&
            diskMeta.version.isNotBlank() &&
            diskMeta.version != expectedVersion

        val cachedDiskBody = if (!forceRefresh && !versionMismatch) {
            scriptCache[scriptUrl]?.let { cached ->
                if (now - cached.fetchedAtMs < scriptTtlMs) return cached.value
            }
            readDiskCache("scripts", scriptUrl, scriptDiskMaxAgeMs)?.let { (diskBody, _) ->
                val trimmedDisk = diskBody.trimStart()
                if (trimmedDisk.length >= 30 && !trimmedDisk.startsWith("<") && !trimmedDisk.startsWith("{")) {
                    val checkedAge = if (diskMeta != null && diskMeta.checkedAtMs > 0L) {
                        (now - diskMeta.checkedAtMs).coerceAtLeast(0L)
                    } else {
                        Long.MAX_VALUE
                    }
                    scriptCache[scriptUrl] = CachedEntry(
                        fetchedAtMs = if (checkedAge < scriptTtlMs) diskMeta?.checkedAtMs ?: now else now,
                        value = diskBody
                    )
                    if (checkedAge > scriptDiskRefreshMs && bgRefreshingKeys.add("s::$scriptUrl")) {
                        backgroundScope.launch {
                            try {
                                fetchScriptCode(scriptUrl, forceRefresh = true, expectedVersion = expectedVersion)
                            } finally {
                                bgRefreshingKeys.remove("s::$scriptUrl")
                            }
                        }
                    }
                    return diskBody
                }
                null
            }
        } else {
            scriptCache[scriptUrl]?.value
        }

        val useConditional = !versionMismatch && (cachedDiskBody != null || readDiskCache("scripts", scriptUrl, scriptDiskMaxAgeMs) != null)
        val primaryCond = httpGetConditional(
            url = scriptUrl,
            timeoutSec = 9,
            etag = if (useConditional) diskMeta?.etag.orEmpty() else "",
            lastModified = if (useConditional) diskMeta?.lastModified.orEmpty() else "",
            onHttpError = { code ->
                if (code == 404 || code == 410) {
                    deadScriptUntilMs[deadKey] = System.currentTimeMillis() + 30L * 60L * 1000L
                }
            }
        )
        val cond = if (primaryCond is ConditionalResponse.Failed) {
            val cdnUrl = toJsDelivrFallbackUrl(scriptUrl)
            if (cdnUrl != null) {
                httpGetConditional(url = cdnUrl, timeoutSec = 9, etag = "", lastModified = "")
            } else {
                primaryCond
            }
        } else {
            primaryCond
        }
        val ts = System.currentTimeMillis()
        return when (cond) {
            is ConditionalResponse.NotModified -> {
                deadScriptUntilMs.remove(deadKey)
                val existing = cachedDiskBody ?: readDiskCache("scripts", scriptUrl, scriptDiskMaxAgeMs)?.first
                if (existing != null) {
                    scriptCache[scriptUrl] = CachedEntry(ts, existing)
                    writeDiskMeta(
                        "scripts",
                        scriptUrl,
                        (diskMeta ?: CacheMeta()).copy(
                            checkedAtMs = ts,
                            version = expectedVersion.ifBlank { diskMeta?.version.orEmpty() }
                        )
                    )
                }
                existing
            }
            is ConditionalResponse.Updated -> {
                deadScriptUntilMs.remove(deadKey)
                val trimmed = cond.body.trimStart()
                if (trimmed.length < 30 || trimmed.startsWith("<") || trimmed.startsWith("{")) return cachedDiskBody
                scriptCache[scriptUrl] = CachedEntry(ts, cond.body)
                writeDiskCache(
                    "scripts",
                    scriptUrl,
                    cond.body,
                    CacheMeta(
                        etag = cond.etag,
                        lastModified = cond.lastModified,
                        checkedAtMs = ts,
                        version = expectedVersion
                    )
                )
                cond.body
            }
            is ConditionalResponse.Failed -> cachedDiskBody
        }
    }

    private fun httpGetConditional(
        url: String,
        timeoutSec: Long,
        etag: String = "",
        lastModified: String = "",
        onHttpError: ((Int) -> Unit)? = null
    ): ConditionalResponse {
        val c = textClientsByTimeout.getOrPut(timeoutSec) {
            httpClient.newBuilder()
                .connectTimeout(minOf(timeoutSec, 7L), TimeUnit.SECONDS)
                .callTimeout(timeoutSec + 3L, TimeUnit.SECONDS)
                .readTimeout(timeoutSec, TimeUnit.SECONDS)
                .build()
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", defaultUa)
            .header("Accept", "application/json, text/plain, */*")
        if (etag.isNotBlank()) reqBuilder.header("If-None-Match", etag)
        if (lastModified.isNotBlank()) reqBuilder.header("If-Modified-Since", lastModified)
        val req = reqBuilder.build()

        for (attempt in 1..2) {
            try {
                c.newCall(req).execute().use { resp ->
                    if (resp.code == 304) return ConditionalResponse.NotModified
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        return ConditionalResponse.Updated(
                            body = body,
                            etag = resp.header("ETag").orEmpty(),
                            lastModified = resp.header("Last-Modified").orEmpty()
                        )
                    }
                    onHttpError?.invoke(resp.code)
                    if (resp.code in 500..599 && attempt == 1) {
                        Thread.sleep(100L)
                        return@use
                    }
                    return ConditionalResponse.Failed
                }
            } catch (e: Exception) {
                val retryable = e is java.net.SocketTimeoutException ||
                    e is java.io.InterruptedIOException ||
                    e is java.net.SocketException ||
                    e is java.net.ConnectException
                if (attempt == 1 && retryable) {
                    runCatching { Thread.sleep(120L) }
                    continue
                }
                return ConditionalResponse.Failed
            }
        }
        return ConditionalResponse.Failed
    }

    private fun extractQualityLabel(text: String): String = when {
        Regex("2160p|4k|uhd", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "4K"
        Regex("1080p|fhd", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "1080p"
        Regex("720p|hd\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "720p"
        Regex("480p|sd\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "480p"
        Regex("360p", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "360p"
        else -> "HD"
    }

    private fun extractAudioLanguage(text: String, repoLangs: List<String>): String {
        val low = text.lowercase(Locale.US)
        val hasHi = Regex("\\b(hindi|hin)\\b|🇮🇳", RegexOption.IGNORE_CASE).containsMatchIn(low)
        val hasBn = Regex("\\b(bengali|bangla|ben|bn)\\b", RegexOption.IGNORE_CASE).containsMatchIn(low)
        val hasEn = Regex("\\b(english|eng)\\b", RegexOption.IGNORE_CASE).containsMatchIn(low)
        val hasJa = Regex("\\b(japanese|jpn|sub|eng\\s*sub)\\b", RegexOption.IGNORE_CASE).containsMatchIn(low)
        val hasDual = Regex("\\b(dual[\\s._-]?audio|multi[\\s._-]?audio|dual|multi)\\b", RegexOption.IGNORE_CASE).containsMatchIn(low)
        return when {
            hasDual && hasHi && hasEn -> "Hindi / English"
            hasDual && hasHi -> "Dual Audio (Hindi)"
            hasDual && hasEn -> "Dual Audio (English)"
            hasDual -> "Dual Audio"
            hasHi && hasEn -> "Hindi / English"
            hasHi -> "Hindi"
            hasBn -> "Bengali"
            hasEn -> "English"
            hasJa -> "Japanese"
            repoLangs.any { it.equals("hi", true) || it.equals("hindi", true) } -> "Hindi"
            else -> "Original"
        }
    }

    private fun normalizeDirectProviderName(id: String, cleanName: String): String {
        val hay = "$id $cleanName".lowercase(Locale.US)
        return when {
            hay.contains("palvio") || hay.contains("plavio") -> "PALVIO HD"
            hay.contains("cncverse") -> "CNCVerse"
            hay.contains("cinezo") -> "Cinezo"
            hay.contains("netmirror") || hay.contains("net-mirror") || hay.contains("net77") || hay.contains("net11") -> "NetMirror"
            hay.contains("7cloud") || hay.contains("sevencloud") -> "7Clouds"
            hay.contains("4khdhub") -> "4KHDHub"
            hay.contains("hdhub4u") -> "HDHub4u"
            hay.contains("uhdmovies") -> "UHDMovies"
            hay.contains("movies4u") -> "Movies4u"
            hay.contains("moviesdrive") -> "MoviesDrive"
            hay.contains("vegamovies") -> "VegaMovies"
            hay.contains("7movies") -> "7Movies"
            else -> cleanName.replace(Regex("\\s*\\((?:inbuilt|direct|plugin)\\)", RegexOption.IGNORE_CASE), "").trim()
                .ifBlank { cleanName }
        }
    }

}
