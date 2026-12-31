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
import okhttp3.brotli.BrotliInterceptor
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
        val version: String = ""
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
            .addInterceptor(BrotliInterceptor)
            .connectTimeout(3_000, TimeUnit.MILLISECONDS)
            .readTimeout(5_000, TimeUnit.MILLISECONDS)
            .writeTimeout(4_000, TimeUnit.MILLISECONDS)
            .callTimeout(6_500, TimeUnit.MILLISECONDS)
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
        val lastSuccessMs: Long = 0L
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
    // JS_POLYFILL_BOOTSTRAP, compiled plugin AST, and plugin-internal caches (seed/cookie/domain) warm across runs.
    // Scaled down on 32-bit/low-RAM phones to keep native JS heap allocation well under the 32-bit VAS ceiling.
    private val vmThreadSeq = AtomicInteger(1)
    private val vmPoolSize = if (is32BitProcess) 6 else 10
    private val warmVmIdleTtlMs = 4L * 60L * 1000L
    private fun effectiveMaxWarmVmsPerSlot(): Int = if (isLowMemoryDevice) 2 else 3
    private val slotPermits = Semaphore(vmPoolSize)
    private val vmSlots = Array(vmPoolSize) { idx -> VmSlot(idx) }
    private val vmPoolLock = Any()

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
                scraperStats[k] = ScraperPerfStat(
                    ewmaLatencyMs = item.optLong("ewma", 0L).coerceIn(0L, 30_000L),
                    successes = item.optInt("ok", 0).coerceAtLeast(0),
                    consecutiveFailures = item.optInt("fail", 0).coerceIn(0, 1),
                    lastSuccessMs = item.optLong("ts", 0L).coerceAtLeast(0L)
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
                scraperStats.entries.take(160).forEach { (k, v) ->
                    out.put(
                        k,
                        JSONObject().apply {
                            put("ewma", v.ewmaLatencyMs)
                            put("ok", v.successes)
                            put("fail", v.consecutiveFailures)
                            put("ts", v.lastSuccessMs)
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
            lastSuccessMs = System.currentTimeMillis()
        )
        scheduleSaveScraperStats()
    }

    private fun recordScraperFailure(scriptKey: String): Int {
        val prev = scraperStats[scriptKey]
        val nextFails = ((prev?.consecutiveFailures ?: 0) + 1).coerceAtMost(10)
        scraperStats[scriptKey] = (prev ?: ScraperPerfStat()).copy(consecutiveFailures = nextFails)
        scheduleSaveScraperStats()
        return nextFails
    }

    // Dedicated per-lane concurrency gates aligned tightly with vmPoolSize to avoid stalled waiters and socket starvation
    private val scriptFetchGate = Semaphore(16)
    private val instantRunGate = Semaphore(if (is32BitProcess) 5 else 8)
    private val fastRunGate = Semaphore(if (is32BitProcess) 4 else 6)
    private val deepRunGate = Semaphore(if (is32BitProcess) 3 else 4)
    private val globalManifestGate = Semaphore(12)

    private val manifestCache = ConcurrentHashMap<String, CachedEntry<ManifestPayload>>()
    private val manifestInFlight = ConcurrentHashMap<String, CompletableDeferred<ManifestPayload?>>()
    private val scriptCache = ConcurrentHashMap<String, CachedEntry<String>>()
    private val rawResultCache = ConcurrentHashMap<String, CachedEntry<String>>()
    private val cooldownCache = ConcurrentHashMap<String, Long>()
    private val deadScriptUntilMs = ConcurrentHashMap<String, Long>()
    private val deadFetchHostUntilMs = ConcurrentHashMap<String, Long>()
    private val deadFetchUrlUntilMs = ConcurrentHashMap<String, Long>()
    private val bgRefreshingKeys = ConcurrentHashMap.newKeySet<String>()

    private val permanentDeadHosts = setOf(
        "euthopiar-vault.sehgalvansh716.workers.dev",
        "moviebox.s4nch1tt.workers.dev",
        "badboysxs-morpheus.hf.space",
        "manifest.desitvhub.eu.org",
        "desiflix.stremioaddon.workers.dev",
        "fyvio.songoku.qzz.io",
        "anizone.to",
        "anikoto.net",
        "backend.vidnest.fun",
        "first.vidnest.fun",
        "www3.anikai.cc",
        "watchanimeworld.net",
        "api3.aoneroom.com",
        "api4.aoneroom.com",
        "api5.aoneroom.com",
        "h5-api.aoneroom.com",
        "api.hlowb.com",
        "hdmovie2.com.se",
        "hdm2.ink",
        "new1.movies4u.finance",
        "net52.cc",
        "4khdhub.click",
        "uhdmovies.pink",
        "dvdplay.cv",
        "1moviesz.to"
    )

    private val manifestTtlMs = 30L * 60L * 1000L
    private val manifestDiskMaxAgeMs = 7L * 24L * 60L * 60L * 1000L
    private val scriptTtlMs = 90L * 60L * 1000L
    private val scriptDiskRefreshMs = 60L * 60L * 1000L
    private val scriptDiskMaxAgeMs = 14L * 24L * 60L * 60L * 1000L
    private val autoUpdateThrottleMs = 10L * 60L * 1000L
    private val autoUpdateIntervalMs = 30L * 60L * 1000L
    private val resultTtlMs = 10L * 60L * 1000L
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
        "anime|toon|ani|kurage|hianime|pahe|puretoons|animelok|animetsu|anizone|allwish",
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
        "punkflix", "vidbolt", "vidnest",
        "castle", "cb-castle", "desiflix", "cb-desiflix",
        "hindmoviez", "cb-hindmoviez", "4khdhub", "cb-4khdhub", "hdhub4u", "cb-hdhub4u", "hdhub",
        "vidrock", "vixsrc", "vidlink", "vidfast", "videasy", "1tamilmv",
        "toonstream", "cb-toonstream", "puretoons", "cb-puretoons",
        "anikage", "cb-anikage", "anikototv", "cb-anikototv", "anikoto", "cb-anikoto",
        "allwish", "cb-allwish", "vidnest-anime", "anizone", "animetsu", "kurage", "cb-kurage",
        "reanime", "cb-reanime", "hianime", "cb-hianime", "animekai", "cb-animekai",
        "animepahe", "cb-animepahe", "allanime", "cb-allanime", "animeworld", "cb-animeworld",
        "animesalt", "cb-animesalt", "toonhub", "animelok"
    )
    private val instantScraperPattern = Regex(
        "palvio|plavio|cncverse|cinezo|net[-_\\s]*mirror|net77|net11|7[-_\\s]*cloud|seven[-_\\s]*cloud|4khdhub|hdhub|desiflix|castle|movies4u|moviesdrive|uhdmovies|vegamovies|movy|bingr|7movies|punkflix|vidbolt|vidnest",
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
        "cinefreak", "goated", "xpass", "1shows", "redflix"
    )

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
        scraperStats.clear()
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
                    httpGetConditional(
                        url = cleanUrl,
                        timeoutSec = 7,
                        etag = if (useConditional) diskMeta?.etag.orEmpty() else "",
                        lastModified = if (useConditional) diskMeta?.lastModified.orEmpty() else ""
                    )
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
        onBatch: (suspend (StreamResolutionResult) -> Unit)? = null
    ): StreamResolutionResult = coroutineScope {
        if (tmdbId <= 0 || manifestUrls.isEmpty()) {
            return@coroutineScope StreamResolutionResult(emptyList(), emptyList())
        }

        val uniqueManifests = manifestUrls.map { it.trim() }.filter { it.startsWith("http", true) }.distinct()
        val manifests = uniqueManifests.map { url ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(if (lane == "instant") 2_600L else 4_000L) {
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
                base.contains("sa7ani/cb-providers") -> 1
                isAnime && base.contains("d3adlyrocket/anime-nuvio") -> 1
                base.contains("d3adlyrocket/hindi-nuvio") -> 2
                base.contains("tapframe/nuvio-providers") -> 3
                base.contains("nuvioplugin/all-in-one-nuvio") -> 4
                base.contains("yoruix/nuvio-providers") -> 5
                base.contains("phisher98/nuvio-providers") -> 6
                else -> 7
            }
        }

        val collectedMeta = mutableListOf<ScraperMeta>()
        val seenIds = hashSetOf<String>()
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

                val scriptUrlLower = scraperScriptUrl(s).lowercase(Locale.US)
                if ((deadScriptUntilMs[scriptUrlLower] ?: 0L) > System.currentTimeMillis()) continue

                val scriptKey = "${s.baseUrl}/${s.filename}".lowercase(Locale.US)
                val isInstantDirect = sid in instantScraperIds ||
                    instantScraperPattern.containsMatchIn("${s.id} ${s.name} ${s.filename}")
                if (lane == "instant" && !isInstantDirect) continue
                if (lane == "fast" && !isInstantDirect && sid !in fastScraperIds) continue
                if (lane == "deep" && (isInstantDirect || sid in fastScraperIds)) continue
                if (claimedScriptKeys != null && claimedScriptKeys.contains(scriptKey)) continue
                if (seenIds.add(scriptKey)) {
                    collectedMeta.add(s)
                }
            }
        }

        val preRanked = collectedMeta.sortedWith(
            compareBy<ScraperMeta>(
                { s ->
                    val isVipFast = instantScraperPattern.containsMatchIn("${s.id} ${s.name} ${s.filename}")
                    val isEuthopiar = s.baseUrl.contains("TheARCreactorGUY/Plugins", ignoreCase = true)
                    when {
                        isAnime && (animeScraperKeywords.containsMatchIn("${s.id} ${s.name}") || s.supportedTypes.any { it.equals("anime", true) }) -> 0
                        isVipFast -> 0
                        isEuthopiar -> if (isAnime) 1 else 0
                        else -> if (isAnime) 2 else 1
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

        // Cap duplicate forks per scraper family to 2 (3 for anime) so duplicate repos don't hammer the same upstream domain or trigger 403/429
        val familyCounts = HashMap<String, Int>(64)
        val ordered = mutableListOf<ScraperMeta>()
        val nowMs = System.currentTimeMillis()
        for (s in preRanked) {
            val fam = normalizeScraperFamily(s.id)
            val prevCount = familyCounts[fam] ?: 0
            val cap = if (isAnime && animeScraperKeywords.containsMatchIn("${s.id} ${s.name}")) 3 else 2
            if (prevCount >= cap) continue
            val scriptKey = "${s.baseUrl}/${s.filename}".lowercase(Locale.US)
            if (claimedScriptKeys != null && !claimedScriptKeys.add(scriptKey)) continue
            val isDegraded = (cooldownCache["${s.baseUrl}::${s.id}"] ?: 0L) > nowMs ||
                (scraperStats[scraperScriptUrl(s).lowercase(Locale.US)]?.consecutiveFailures ?: 0) >= 3
            if (!isDegraded) {
                familyCounts[fam] = prevCount + 1
            }
            ordered.add(s)
        }

        val maxBatch = when {
            isAnime && lane == "instant" -> 44
            isAnime && lane == "fast" -> 44
            isAnime -> 36
            lane == "instant" -> 36
            lane == "fast" -> 40
            else -> 32
        }
        val toRun = ordered.take(maxBatch)
        if (toRun.isEmpty()) {
            return@coroutineScope StreamResolutionResult(emptyList(), emptyList())
        }

        val execTimeoutMs = when (lane) {
            "instant" -> 8_500L
            "fast" -> 9_500L
            else -> 11_000L
        }
        val graceMs = when (lane) {
            "instant" -> 3_200L
            "fast" -> 3_500L
            else -> 4_000L
        }
        val laneGate = when (lane) {
            "instant" -> instantRunGate
            "deep" -> deepRunGate
            else -> fastRunGate
        }
        val collectedSources = mutableListOf<StreamSource>()
        val collectedSubs = mutableListOf<SubtitleTrack>()
        val seenUrls = hashSetOf<String>()
        val seenSubUrls = hashSetOf<String>()
        val listLock = Any()
        val scrapersWithHits = AtomicInteger(0)
        val completedJobs = AtomicInteger(0)
        val totalTargets = toRun.size
        val graceStarted = AtomicBoolean(false)
        val earlyExitSignal = CompletableDeferred<Unit>()
        val graceTimerJob = AtomicReference<kotlinx.coroutines.Job?>(null)

        val jobs = toRun.map { scraper ->
            async(Dispatchers.IO) {
                val scriptKey = "${scraper.baseUrl}/${scraper.filename}".lowercase(Locale.US)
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
                        kitsuId = kitsuId
                    )
                    if (res.sources.isEmpty() && res.subtitles.isEmpty()) {
                        // Allow Wave 1 / Wave 2 to retry IMDb-dependent scrapers if instant wave ran before IMDb resolved
                        if (imdbId.isBlank()) {
                            claimedScriptKeys?.remove(scriptKey)
                        }
                        return@async
                    }
                    val freshSources = mutableListOf<StreamSource>()
                    val freshSubs = mutableListOf<SubtitleTrack>()
                    var uniqueSourceCount = 0
                    synchronized(listLock) {
                        for (src in res.sources) {
                            val key = "${src.url}::${src.audioLanguage}".lowercase(Locale.US)
                            if (src.url.isNotBlank() && seenUrls.add(key)) {
                                collectedSources.add(src)
                                freshSources.add(src)
                            }
                        }
                        for (sub in res.subtitles) {
                            if (sub.url.isNotBlank() && seenSubUrls.add(sub.url)) {
                                collectedSubs.add(sub)
                                freshSubs.add(sub)
                            }
                        }
                        uniqueSourceCount = collectedSources.size
                    }
                    if ((freshSources.isNotEmpty() || freshSubs.isNotEmpty()) && onBatch != null) {
                        onBatch(StreamResolutionResult(freshSources, freshSubs))
                    }
                    if (freshSources.isNotEmpty()) {
                        val hitScrapers = scrapersWithHits.incrementAndGet()
                        if ((lane == "instant" && hitScrapers >= 18 && uniqueSourceCount >= 48) ||
                            (lane == "fast" && hitScrapers >= 16 && uniqueSourceCount >= 42) ||
                            (lane == "deep" && hitScrapers >= 14 && uniqueSourceCount >= 36)
                        ) {
                            if (graceStarted.compareAndSet(false, true)) {
                                val tJob = launch {
                                    kotlinx.coroutines.delay(graceMs)
                                    earlyExitSignal.complete(Unit)
                                }
                                graceTimerJob.set(tJob)
                            }
                        }
                    }
                } catch (c: CancellationException) {
                    claimedScriptKeys?.remove(scriptKey)
                    throw c
                } catch (_: Throwable) {
                    if (imdbId.isBlank()) {
                        claimedScriptKeys?.remove(scriptKey)
                    }
                } finally {
                    if (completedJobs.incrementAndGet() >= totalTargets) {
                        earlyExitSignal.complete(Unit)
                    }
                }
            }
        }

        val overallWaitMs = if (lane == "deep") execTimeoutMs + 10_500L else execTimeoutMs + 3_500L
        withTimeoutOrNull(overallWaitMs) {
            earlyExitSignal.await()
        }
        graceTimerJob.get()?.cancel()
        jobs.forEach { if (it.isActive) it.cancel() }

        StreamResolutionResult(
            sources = synchronized(listLock) { collectedSources.toList() },
            subtitles = synchronized(listLock) { collectedSubs.toList() }
        )
    }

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
        kitsuId: String = ""
    ): StreamResolutionResult {
        val scriptUrl = if (scraper.filename.startsWith("http", true)) {
            scraper.filename
        } else {
            "${scraper.baseUrl.trimEnd('/')}/${scraper.filename.trimStart('/')}"
        }
        val statKey = scriptUrl.lowercase(Locale.US)
        val cooldownKey = "${scraper.baseUrl}::${scraper.id}"
        val now = System.currentTimeMillis()
        cooldownCache[cooldownKey]?.let { until ->
            if (now < until) return StreamResolutionResult(emptyList(), emptyList())
        }

        val cacheKey = "$scriptUrl::$tmdbId::$mediaType::$season::$episode"
        rawResultCache[cacheKey]?.let { cached ->
            if (now - cached.fetchedAtMs < resultTtlMs) {
                return parseRawStreamsJson(cached.value, scraper, mediaType, title, altTitles)
            }
        }

        // Prefetch scraper JS outside JS VM run gates so network downloads don't starve execution slots
        val code = scriptFetchGate.withPermit {
            fetchScriptCode(scriptUrl, expectedVersion = scraper.version)
        } ?: run {
            cooldownCache[cooldownKey] = now + cooldownTtlMs
            return StreamResolutionResult(emptyList(), emptyList())
        }

        val startedAtMs = System.currentTimeMillis()
        val rawJson = laneGate.withPermit {
            try {
                withTimeoutOrNull(timeoutMs) {
                    executeInQuickJs(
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
                        if (lane != "instant" && fails >= 5) {
                            cooldownCache[cooldownKey] = System.currentTimeMillis() + 18_000L
                        } else if (fails >= 7) {
                            cooldownCache[cooldownKey] = System.currentTimeMillis() + cooldownTtlMs
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                val fails = recordScraperFailure(statKey)
                if (lane != "instant" && fails >= 5) {
                    cooldownCache[cooldownKey] = System.currentTimeMillis() + 18_000L
                }
                null
            }
        } ?: return StreamResolutionResult(emptyList(), emptyList())

        if (rawJson.isBlank() || rawJson == "[]" || rawJson == "null") {
            return StreamResolutionResult(emptyList(), emptyList())
        }

        val parsed = parseRawStreamsJson(rawJson, scraper, mediaType, title, altTitles)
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
                if (state == null || state.isDisposed.get() || state.docs.size >= 12) return@function "0"
                runCatching {
                    val html = args.getOrNull(0)?.toString().orEmpty().take(650_000)
                    val docId = state.nextId.getAndIncrement()
                    state.docs[docId] = Jsoup.parse(html)
                    docId.toString()
                }.getOrDefault("0")
            }
            quickJs.function("__native_html_select") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 3_500) return@function "[]"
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
                    if (state.elementsMap.size >= 3_500) break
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
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 3_500) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val p = state.elementsMap[id]?.firstOrNull()?.parent() ?: return@function "[]"
                val pid = state.nextId.getAndIncrement()
                state.elementsMap[pid] = listOf(p)
                JSONArray().put(pid).toString()
            }
            quickJs.function("__native_html_children") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 3_500) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val out = JSONArray()
                val children = state.elementsMap[id]?.firstOrNull()?.children() ?: return@function "[]"
                for (ch in children) {
                    if (state.elementsMap.size >= 3_500) break
                    val cid = state.nextId.getAndIncrement()
                    state.elementsMap[cid] = listOf(ch)
                    out.put(cid)
                }
                out.toString()
            }
            quickJs.function("__native_html_nav") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 3_500) return@function "[]"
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
                    if (state.elementsMap.size >= 3_500) break
                    val rid = state.nextId.getAndIncrement()
                    state.elementsMap[rid] = listOf(r)
                    out.put(rid)
                }
                out.toString()
            }

            // Inject Node/Browser polyfills + require('cheerio'|'crypto'|'url'|'querystring') once per VM
            quickJs.evaluate<Any?>(JS_POLYFILL_BOOTSTRAP)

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

    private suspend fun executeInQuickJs(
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
        val slot = borrowVmSlot(scriptKey)
        try {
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
                val warmCap = effectiveMaxWarmVmsPerSlot()
                val activeVm: WarmScriptVm = if (reusableVm != null) {
                    reusableVm
                } else {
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
                        if (year.isNotBlank()) put("year", year)
                        if (imdbId.startsWith("tt", ignoreCase = true)) put("imdbId", imdbId)
                        if (originalLanguage.isNotBlank()) put("originalLanguage", originalLanguage)
                        if (kitsuId.isNotBlank()) put("kitsuId", kitsuId)
                        if (altTitles.isNotEmpty()) put("altTitles", JSONArray(altTitles.distinct().take(8)))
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

                    // Guard against search scrapers falling back blindly to rows[0] without killing healthy warm VMs
                    val blindFallback = synchronized(state.logs) {
                        state.logs.any { line ->
                            Regex("\\b(using first result|fallback to first|using default result)\\b", RegexOption.IGNORE_CASE)
                                .containsMatchIn(line)
                        }
                    }
                    keepWarm = !evalFailed
                    if (blindFallback) "[]" else result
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
        } finally {
            releaseVmSlot(slot)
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
            val nowMs = System.currentTimeMillis()
            val reqHost = runCatching { android.net.Uri.parse(url).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
            if (reqHost in permanentDeadHosts || (deadFetchHostUntilMs[reqHost] ?: 0L) > nowMs) {
                return@withContext JSONObject().apply {
                    put("ok", false); put("status", 404); put("statusText", "Cached dead host")
                    put("url", url); put("headers", JSONObject()); put("body", "")
                }.toString()
            }
            val cleanFetchKey = url.trim().lowercase(Locale.US)
            if ((deadFetchUrlUntilMs[cleanFetchKey] ?: 0L) > nowMs) {
                return@withContext JSONObject().apply {
                    put("ok", false); put("status", 404); put("statusText", "Cached 404")
                    put("url", url); put("headers", JSONObject()); put("body", "")
                }.toString()
            }
            val opts = runCatching { JSONObject(optsJson) }.getOrNull()
            val method = opts?.optString("method", "GET")?.uppercase(Locale.US)?.ifBlank { "GET" } ?: "GET"
            val reqBuilder = Request.Builder().url(url)
            var hasUa = false
            opts?.optJSONObject("headers")?.let { ho ->
                val keys = ho.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = ho.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) {
                        if (k.equals("User-Agent", true)) hasUa = true
                        reqBuilder.header(k, v)
                    }
                }
            }
            if (!hasUa) reqBuilder.header("User-Agent", defaultUa)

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
            val canRetry = (method == "GET" || method == "HEAD") && !hasRangeProbe
            val maxAttempts = if (canRetry) 2 else 1
            var lastErr: Exception? = null
            for (attempt in 1..maxAttempts) {
                if (state?.isDisposed?.get() == true) break
                val call = client.newCall(req)
                state?.activeCalls?.add(call)
                try {
                    call.execute().use { resp ->
                        val respHeaders = JSONObject()
                        for (name in resp.headers.names()) {
                            val lower = name.lowercase(Locale.US)
                            val value = if (lower == "set-cookie") {
                                resp.headers(name).joinToString("; ")
                            } else {
                                resp.header(name).orEmpty()
                            }
                            respHeaders.put(lower, value)
                        }
                        if (resp.code in setOf(502, 503, 521, 522, 523, 525, 526, 530) && reqHost.isNotBlank()) {
                            deadFetchHostUntilMs[reqHost] = System.currentTimeMillis() + 8L * 60L * 1000L
                        } else if (resp.code == 404 && !hasRangeProbe && method == "GET") {
                            deadFetchUrlUntilMs[cleanFetchKey] = System.currentTimeMillis() + 5L * 60L * 1000L
                        }
                        val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                        val isBinaryMedia = contentType.startsWith("video/") ||
                            contentType.startsWith("audio/") ||
                            contentType.startsWith("application/octet-stream") ||
                            contentType.startsWith("binary/")
                        // Never drain multi-GB MP4/MKV/TS streams when a CDN ignores Range or returns binary video!
                        val bodyLimitBytes = when {
                            method == "HEAD" -> 0
                            hasRangeProbe || isBinaryMedia -> 4_096
                            else -> 1_200_000
                        }
                        val bodyStr = if (bodyLimitBytes <= 0) {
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
                        if (resp.code == 403 && reqHost.isNotBlank() && contentType.contains("text/html")) {
                            val bLow = bodyStr.take(8_192).lowercase(Locale.US)
                            val isCloudflareBlock = bLow.contains("cf-browser-verification") ||
                                bLow.contains("just a moment") ||
                                bLow.contains("attention required") ||
                                bLow.contains("_cf_chl_opt") ||
                                bLow.contains("cf-chl") ||
                                bLow.contains("turnstile") ||
                                bLow.contains("error code: 1020") ||
                                bLow.contains("error code: 1010")
                            if (isCloudflareBlock) {
                                deadFetchHostUntilMs[reqHost] = System.currentTimeMillis() + 10L * 60L * 1000L
                            }
                        }
                        return@withContext JSONObject().apply {
                            put("ok", resp.isSuccessful)
                            put("status", resp.code)
                            put("statusText", resp.message)
                            put("url", resp.request.url.toString())
                            put("headers", respHeaders)
                            put("body", bodyStr)
                        }.toString()
                    }
                } catch (e: Exception) {
                    lastErr = e
                    if ((e is java.net.UnknownHostException || e is java.net.SocketTimeoutException) && reqHost.isNotBlank()) {
                        deadFetchHostUntilMs[reqHost] = System.currentTimeMillis() + if (e is java.net.UnknownHostException) 3L * 60L * 1000L else 90L * 1000L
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
        altTitles: List<String>
    ): Boolean {
        val raw = candidateLabel.substringBefore("\n").trim()
        if (raw.isBlank()) return true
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
            "koto", "hdhub", "hdhub4u", "tv", "pro", "vip", "main", "primary"
        )
        // Only inspect text before release markers / bracketed server tags
        val stripped = raw
            .replace(Regex("\\[[^\\]]*]"), " ")
            .replace(Regex("\\(\\s*(?:19\\d{2}|20\\d{2}|fallback|premium|sub|dub)\\s*\\)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\bS0*\\d{1,2}\\s*E0*\\d{1,4}\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b(?:19\\d{2}|20\\d{2}|\\d{3,4}p|web-?dl|webrip|bluray|hevc|x264|x265)\\b", RegexOption.IGNORE_CASE), " ")
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .trim()
        val candTokens = stripped.split(Regex("\\s+")).filter { it.length >= 2 && it !in stopWords }
        if (candTokens.isEmpty()) return true

        val refs = (listOf(targetTitle) + altTitles).map { t ->
            t.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { it.length >= 2 && it !in stopWords }
        }.filter { it.isNotEmpty() }
        if (refs.isEmpty()) return true

        val candJoined = candTokens.joinToString("")
        return refs.any { refTokens ->
            val refJoined = refTokens.joinToString("")
            candTokens.any { it in refTokens } ||
                (refJoined.length >= 4 && (candJoined.contains(refJoined) || refJoined.contains(candJoined)))
        }
    }

    private fun parseRawStreamsJson(
        rawJson: String,
        scraper: ScraperMeta,
        mediaType: String,
        fallbackTitle: String,
        altTitles: List<String> = emptyList()
    ): StreamResolutionResult {
        val arr = runCatching { JSONArray(rawJson) }.getOrNull()
            ?: return StreamResolutionResult(emptyList(), emptyList())
        val sources = mutableListOf<StreamSource>()
        val subs = mutableListOf<SubtitleTrack>()
        val seenUrls = hashSetOf<String>()
        val cleanName = scraper.name.replace(Regex("[^\\p{L}\\p{N}\\s.\\-_]"), "").trim().ifBlank { scraper.name }

        for (i in 0 until minOf(arr.length(), 32)) {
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
            if (Regex("\\.ts(?:\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)) continue
            if (Regex("/tg/go|/slowdown|/wp-login\\.php|/cdn-cgi/", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)) continue
            if (Regex("\\b(mixdrop\\.|streamtape\\.|doodstream\\.|dood\\.|filemoon\\.|voe\\.sx|upstream\\.to|dropload\\.|vidhide\\.|lulustream\\.|streamwish\\.)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl) &&
                !Regex("\\.(mp4|mkv|webm|m3u8)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)
            ) continue
            if (!isStreamTitleCompatible(hintFile.ifBlank { titleStr }, fallbackTitle, altTitles)) continue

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

            val isMkv = !isHls && (rawTypeFmt.equals("mkv", true) ||
                Regex("\\.(mkv|avi|flv|wmv)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl))

            val prettyProviderName = normalizeDirectProviderName(scraper.id, cleanName)
            sources.add(
                StreamSource(
                    id = "nuvio-local-${scraper.id}-$i-${streamUrl.hashCode()}",
                    providerName = prettyProviderName,
                    label = displayLabel.take(108),
                    quality = quality,
                    url = streamUrl,
                    format = if (isHls) "hls" else if (isMkv) "mkv" else "mp4",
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

        // Order fastest direct playback first: MP4 -> HLS -> MKV
        val sortedSources = sources.sortedBy { s ->
            when (s.format.lowercase(Locale.US)) {
                "mp4" -> 0
                "hls" -> 1
                else -> 2
            }
        }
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
                            version = s.optString("version").trim()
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
        val cond = httpGetConditional(
            url = scriptUrl,
            timeoutSec = 9,
            etag = if (useConditional) diskMeta?.etag.orEmpty() else "",
            lastModified = if (useConditional) diskMeta?.lastModified.orEmpty() else "",
            onHttpError = { code ->
                if (code == 404 || code == 410) {
                    deadScriptUntilMs[deadKey] = System.currentTimeMillis() + 6L * 60L * 60L * 1000L
                }
            }
        )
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

    companion object {
        private val JS_POLYFILL_BOOTSTRAP = """
            var global = globalThis;
            var process = { env: {} };
            var console = {
                log: function() { __native_log(Array.prototype.slice.call(arguments).join(' ')); },
                info: function() { __native_log(Array.prototype.slice.call(arguments).join(' ')); },
                warn: function() { __native_log(Array.prototype.slice.call(arguments).join(' ')); },
                error: function() { __native_log(Array.prototype.slice.call(arguments).join(' ')); },
                debug: function() {}
            };
            function btoa(str) { return __native_b64_encode(String(str == null ? '' : str)); }
            function atob(str) { return __native_b64_decode(String(str == null ? '' : str)); }

            var __nextTimerId = 1;
            var __activeTimers = {};
            function setTimeout(fn, ms) {
                if (typeof fn !== 'function') return 0;
                var extraArgs = Array.prototype.slice.call(arguments, 2);
                var id = __nextTimerId++;
                var delayMs = Number(ms);
                if (!isFinite(delayMs) || delayMs < 0) delayMs = 0;
                delayMs = Math.min(Math.round(delayMs), 10000);
                __activeTimers[id] = true;
                __native_sleep(String(id), String(delayMs)).then(function(ok) {
                    if (__activeTimers[id] && ok === '1') {
                        delete __activeTimers[id];
                        try { fn.apply(null, extraArgs); } catch(e) {}
                    } else {
                        delete __activeTimers[id];
                    }
                }, function() {
                    delete __activeTimers[id];
                });
                return id;
            }
            function clearTimeout(id) {
                if (id != null && __activeTimers[id]) {
                    delete __activeTimers[id];
                    try { __native_cancel_sleep(String(id)); } catch(e) {}
                }
            }

            function __toU8(src) {
                if (!src) return new Uint8Array(0);
                if (src instanceof Uint8Array) return src;
                if (src instanceof ArrayBuffer) return new Uint8Array(src);
                if (ArrayBuffer.isView(src)) return new Uint8Array(src.buffer, src.byteOffset, src.byteLength);
                return new Uint8Array(0);
            }
            function __u8ToB64(u8) {
                var arr = __toU8(u8);
                var bin = '';
                for (var i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i]);
                return btoa(bin);
            }
            function __b64ToU8(b64) {
                var bin = atob(b64 || '');
                var out = new Uint8Array(bin.length);
                for (var i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i) & 0xff;
                return out;
            }

            class TextEncoder {
                constructor() { this.encoding = 'utf-8'; }
                encode(str) {
                    var s = String(str == null ? '' : str);
                    var bytes = [];
                    for (var i = 0; i < s.length; i++) {
                        var code = s.charCodeAt(i);
                        if (code < 0x80) {
                            bytes.push(code);
                        } else if (code < 0x800) {
                            bytes.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f));
                        } else if (code >= 0xd800 && code <= 0xdbff && i + 1 < s.length) {
                            var next = s.charCodeAt(++i);
                            var cp = 0x10000 + (((code & 0x3ff) << 10) | (next & 0x3ff));
                            bytes.push(
                                0xf0 | (cp >> 18),
                                0x80 | ((cp >> 12) & 0x3f),
                                0x80 | ((cp >> 6) & 0x3f),
                                0x80 | (cp & 0x3f)
                            );
                        } else {
                            bytes.push(0xe0 | (code >> 12), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f));
                        }
                    }
                    return new Uint8Array(bytes);
                }
            }

            class TextDecoder {
                constructor(label) { this.encoding = String(label || 'utf-8').toLowerCase(); }
                decode(input) {
                    var bytes = __toU8(input);
                    var out = '';
                    var i = 0;
                    while (i < bytes.length) {
                        var b0 = bytes[i++];
                        if (b0 < 0x80) {
                            out += String.fromCharCode(b0);
                        } else if ((b0 & 0xe0) === 0xc0 && i < bytes.length) {
                            var b1 = bytes[i++];
                            out += String.fromCharCode(((b0 & 0x1f) << 6) | (b1 & 0x3f));
                        } else if ((b0 & 0xf0) === 0xe0 && i + 1 < bytes.length) {
                            var c1 = bytes[i++], c2 = bytes[i++];
                            out += String.fromCharCode(((b0 & 0x0f) << 12) | ((c1 & 0x3f) << 6) | (c2 & 0x3f));
                        } else if ((b0 & 0xf8) === 0xf0 && i + 2 < bytes.length) {
                            var d1 = bytes[i++], d2 = bytes[i++], d3 = bytes[i++];
                            var cp = ((b0 & 0x07) << 18) | ((d1 & 0x3f) << 12) | ((d2 & 0x3f) << 6) | (d3 & 0x3f);
                            cp -= 0x10000;
                            out += String.fromCharCode(0xd800 + (cp >> 10), 0xdc00 + (cp & 0x3ff));
                        } else {
                            out += '\ufffd';
                        }
                    }
                    return out;
                }
            }

            var crypto = {
                getRandomValues: function(typedArray) {
                    var u8 = __toU8(typedArray);
                    var rnd = __b64ToU8(__native_crypto_random_bytes(String(u8.length)));
                    for (var i = 0; i < u8.length; i++) u8[i] = rnd[i] || 0;
                    return typedArray;
                },
                subtle: {
                    digest: async function(algorithm, data) {
                        var algoName = typeof algorithm === 'string' ? algorithm : (algorithm && algorithm.name) || 'SHA-256';
                        var resB64 = __native_crypto_digest(String(algoName), __u8ToB64(data));
                        if (!resB64 || resB64.indexOf('__ERR__:') === 0) throw new Error(resB64 || 'digest failed');
                        var out = __b64ToU8(resB64);
                        return out.buffer;
                    },
                    importKey: async function(format, keyData, algorithm, extractable, keyUsages) {
                        var fmt = String(format || '').toLowerCase();
                        if (fmt !== 'raw') throw new Error('Unsupported key format: ' + format);
                        var algoObj = typeof algorithm === 'string' ? { name: algorithm } : (algorithm || {});
                        return {
                            type: 'secret',
                            extractable: !!extractable,
                            algorithm: algoObj,
                            usages: keyUsages || [],
                            __keyB64: __u8ToB64(keyData)
                        };
                    },
                    decrypt: async function(algorithm, key, data) {
                        var algoObj = typeof algorithm === 'string' ? { name: algorithm } : (algorithm || {});
                        var name = String(algoObj.name || '').toUpperCase();
                        if (name !== 'AES-GCM') throw new Error('Unsupported cipher: ' + name);
                        var ivB64 = __u8ToB64(algoObj.iv);
                        var ctB64 = __u8ToB64(data);
                        var tagLen = algoObj.tagLength ? String(algoObj.tagLength) : '128';
                        var aadB64 = algoObj.additionalData ? __u8ToB64(algoObj.additionalData) : '';
                        var resB64 = __native_crypto_aes_gcm_decrypt(key && key.__keyB64 ? key.__keyB64 : '', ivB64, ctB64, tagLen, aadB64);
                        if (!resB64 || resB64.indexOf('__ERR__:') === 0) throw new Error(resB64 || 'AES-GCM decrypt failed');
                        var out = __b64ToU8(resB64);
                        return out.buffer;
                    }
                }
            };
            globalThis.crypto = crypto;
            globalThis.TextEncoder = TextEncoder;
            globalThis.TextDecoder = TextDecoder;

            class URLSearchParams {
                constructor(init) {
                    this._map = [];
                    if (!init) return;
                    if (typeof init === 'string') {
                        var s = init.charAt(0) === '?' ? init.slice(1) : init;
                        if (s) s.split('&').forEach((p) => {
                            var eq = p.indexOf('=');
                            var k = eq >= 0 ? p.slice(0, eq) : p;
                            var v = eq >= 0 ? p.slice(eq + 1) : '';
                            this._map.push([decodeURIComponent(k.replace(/\+/g, ' ')), decodeURIComponent(v.replace(/\+/g, ' '))]);
                        });
                    } else if (typeof init === 'object') {
                        Object.keys(init).forEach((k) => this._map.push([k, String(init[k])]));
                    }
                }
                get(k) { var f = this._map.find((e) => e[0] === k); return f ? f[1] : null; }
                getAll(k) { return this._map.filter((e) => e[0] === k).map((e) => e[1]); }
                has(k) { return this._map.some((e) => e[0] === k); }
                set(k, v) { this.delete(k); this._map.push([String(k), String(v)]); }
                append(k, v) { this._map.push([String(k), String(v)]); }
                delete(k) { this._map = this._map.filter((e) => e[0] !== k); }
                toString() { return this._map.map((e) => encodeURIComponent(e[0]) + '=' + encodeURIComponent(e[1])).join('&'); }
                forEach(cb) { this._map.forEach((e) => cb(e[1], e[0], this)); }
                keys() { return this._map.map((e) => e[0])[Symbol.iterator](); }
                values() { return this._map.map((e) => e[1])[Symbol.iterator](); }
                entries() { return this._map.map((e) => [e[0], e[1]])[Symbol.iterator](); }
                [Symbol.iterator]() { return this.entries(); }
                sort() { this._map.sort((a, b) => a[0] < b[0] ? -1 : (a[0] > b[0] ? 1 : 0)); }
            }

            class URL {
                constructor(u, base) {
                    var s = String(u || '');
                    if (base && !/^https?:\/\//i.test(s)) {
                        var b = String(base);
                        var mBase = b.match(/^(https?:)(\/\/[^\/?#]+)/i);
                        if (s.startsWith('//')) s = (mBase ? mBase[1] : 'https:') + s;
                        else if (s.startsWith('/')) s = (mBase ? (mBase[1] + mBase[2]) : '') + s;
                        else s = b.replace(/\/[^\/]*$/, '/') + s;
                    }
                    var m = s.match(/^(https?:)\/\/([^\/?#]+)([^?#]*)(\?[^#]*)?(#.*)?$/i);
                    this.href = s;
                    this.protocol = m ? m[1] : '';
                    this.host = m ? m[2] : '';
                    this.hostname = this.host.split(':')[0];
                    this.origin = m ? (m[1] + '//' + m[2]) : '';
                    this.pathname = m ? (m[3] || '/') : '/';
                    this.search = m && m[4] ? m[4] : '';
                    this.hash = m && m[5] ? m[5] : '';
                    this.searchParams = new URLSearchParams(this.search);
                }
                toString() {
                    var q = this.searchParams.toString();
                    return this.origin + this.pathname + (q ? '?' + q : '') + this.hash;
                }
            }

            function __wrapBuffer(u8) {
                var arr = __toU8(u8);
                arr.toString = function(outEnc) {
                    var e = String(outEnc || 'utf8').toLowerCase();
                    if (e === 'base64') return __u8ToB64(arr);
                    if (e === 'base64url') return __u8ToB64(arr).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
                    if (e === 'hex') {
                        var h = '';
                        for (var i = 0; i < arr.length; i++) h += ('0' + arr[i].toString(16)).slice(-2);
                        return h;
                    }
                    if (e === 'latin1' || e === 'binary' || e === 'ascii') {
                        var bin = '';
                        for (var j = 0; j < arr.length; j++) bin += String.fromCharCode(arr[j]);
                        return bin;
                    }
                    return new TextDecoder().decode(arr);
                };
                return arr;
            }
            var Buffer = {
                isBuffer: function(v) { return v instanceof Uint8Array; },
                alloc: function(size, fill) {
                    var u = new Uint8Array(Math.max(0, Number(size) || 0));
                    if (typeof fill === 'number') u.fill(fill & 0xff);
                    return __wrapBuffer(u);
                },
                concat: function(list, totalLength) {
                    var parts = (list || []).map(__toU8);
                    var len = typeof totalLength === 'number' ? totalLength : parts.reduce(function(a, p) { return a + p.length; }, 0);
                    var out = new Uint8Array(len), off = 0;
                    for (var i = 0; i < parts.length && off < len; i++) {
                        var chunk = parts[i].subarray(0, len - off);
                        out.set(chunk, off);
                        off += chunk.length;
                    }
                    return __wrapBuffer(out);
                },
                from: function(input, enc) {
                    if (input == null) return __wrapBuffer(new Uint8Array(0));
                    if (typeof input === 'string') {
                        var e = String(enc || 'utf8').toLowerCase();
                        if (e === 'base64' || e === 'base64url') return __wrapBuffer(__b64ToU8(input));
                        if (e === 'hex') {
                            var clean = input.replace(/[^0-9a-f]/gi, '');
                            var u = new Uint8Array(clean.length >> 1);
                            for (var i = 0; i < u.length; i++) u[i] = parseInt(clean.substr(i * 2, 2), 16) || 0;
                            return __wrapBuffer(u);
                        }
                        if (e === 'latin1' || e === 'binary' || e === 'ascii') {
                            var b = new Uint8Array(input.length);
                            for (var j = 0; j < input.length; j++) b[j] = input.charCodeAt(j) & 0xff;
                            return __wrapBuffer(b);
                        }
                        return __wrapBuffer(new TextEncoder().encode(input));
                    }
                    if (Array.isArray(input)) return __wrapBuffer(new Uint8Array(input));
                    return __wrapBuffer(__toU8(input));
                }
            };
            globalThis.Buffer = Buffer;

            class Headers {
                constructor(init) {
                    this._map = {};
                    if (!init) return;
                    if (init instanceof Headers || typeof init.forEach === 'function') {
                        init.forEach((v, k) => this.set(k, v));
                    } else if (Array.isArray(init)) {
                        init.forEach((p) => { if (Array.isArray(p) && p.length >= 2) this.set(p[0], p[1]); });
                    } else if (typeof init === 'object') {
                        Object.keys(init).forEach((k) => this.set(k, init[k]));
                    }
                }
                append(k, v) { var lk = String(k || '').toLowerCase(); this._map[lk] = this._map[lk] ? (this._map[lk] + ', ' + String(v)) : String(v); }
                set(k, v) { this._map[String(k || '').toLowerCase()] = String(v); }
                get(k) { var lk = String(k || '').toLowerCase(); return Object.prototype.hasOwnProperty.call(this._map, lk) ? this._map[lk] : null; }
                has(k) { return Object.prototype.hasOwnProperty.call(this._map, String(k || '').toLowerCase()); }
                delete(k) { delete this._map[String(k || '').toLowerCase()]; }
                forEach(cb) { Object.keys(this._map).forEach((k) => cb(this._map[k], k, this)); }
                keys() { return Object.keys(this._map)[Symbol.iterator](); }
                values() { return Object.keys(this._map).map((k) => this._map[k])[Symbol.iterator](); }
                entries() { return Object.keys(this._map).map((k) => [k, this._map[k]])[Symbol.iterator](); }
            }
            globalThis.Headers = Headers;

            class AbortController {
                constructor() {
                    var self = this;
                    this.signal = {
                        aborted: false,
                        reason: undefined,
                        onabort: null,
                        addEventListener: function() {},
                        removeEventListener: function() {}
                    };
                }
                abort(reason) {
                    if (this.signal.aborted) return;
                    this.signal.aborted = true;
                    this.signal.reason = reason || new Error('Aborted');
                    if (typeof this.signal.onabort === 'function') {
                        try { this.signal.onabort({ type: 'abort' }); } catch(e) {}
                    }
                }
            }
            globalThis.AbortController = AbortController;
            var AbortSignal = {
                timeout: function(ms) {
                    var c = new AbortController();
                    setTimeout(function() { try { c.abort(new Error('TimeoutError')); } catch(e) {} }, Number(ms) || 5000);
                    return c.signal;
                },
                abort: function(reason) {
                    var c = new AbortController();
                    c.abort(reason);
                    return c.signal;
                }
            };
            globalThis.AbortSignal = AbortSignal;

            async function fetch(url, opts) {
                var cleanOpts = {};
                if (opts && typeof opts === 'object') {
                    if (opts.signal && opts.signal.aborted) {
                        throw new Error('The operation was aborted.');
                    }
                    Object.keys(opts).forEach(function(k) {
                        if (k === 'signal') return;
                        if (k === 'headers' && opts.headers) {
                            if (typeof opts.headers.forEach === 'function') {
                                var ho = {};
                                opts.headers.forEach(function(v, hk) { ho[hk] = v; });
                                cleanOpts.headers = ho;
                            } else {
                                cleanOpts.headers = opts.headers;
                            }
                        } else {
                            cleanOpts[k] = opts[k];
                        }
                    });
                }
                var raw = await __native_fetch(String(url || ''), opts ? JSON.stringify(cleanOpts) : '{}');
                var parsed = JSON.parse(raw || '{}');
                var hdrs = parsed.headers || {};
                var bodyStr = String(parsed.body || '');
                function makeRes() {
                    var resObj = {
                        ok: !!parsed.ok,
                        status: parsed.status || 0,
                        statusText: parsed.statusText || '',
                        url: parsed.url || String(url || ''),
                        headers: {
                            get: function(k) { return hdrs[String(k || '').toLowerCase()] || null; },
                            has: function(k) { return Object.prototype.hasOwnProperty.call(hdrs, String(k || '').toLowerCase()); },
                            forEach: function(cb) { Object.keys(hdrs).forEach(function(k) { cb(hdrs[k], k); }); }
                        },
                        body: {
                            cancel: function() { return Promise.resolve(); },
                            getReader: function() {
                                return {
                                    read: async function() { return { done: true, value: undefined }; },
                                    cancel: async function() {}
                                };
                            }
                        },
                        text: async function() { return bodyStr; },
                        json: async function() { return JSON.parse(bodyStr); },
                        arrayBuffer: async function() { return new TextEncoder().encode(bodyStr).buffer; },
                        clone: function() { return makeRes(); }
                    };
                    return resObj;
                }
                return makeRes();
            }

            function __wrapCheerio(ids, isDoc) {
                var navMany = function(op, sel) {
                    var out = [];
                    for (var i = 0; i < ids.length; i++) {
                        var sub = JSON.parse(__native_html_nav(String(ids[i]), op, String(sel || '')) || '[]');
                        out = out.concat(sub);
                    }
                    return __wrapCheerio(out, false);
                };
                var obj = {
                    length: ids.length,
                    find: function(sel) {
                        var out = [];
                        for (var i = 0; i < ids.length; i++) {
                            var sub = JSON.parse(__native_html_select(String(ids[i]), String(sel), isDoc ? '1' : '0') || '[]');
                            out = out.concat(sub);
                        }
                        return __wrapCheerio(out, false);
                    },
                    text: function() { return __native_html_text(JSON.stringify(ids)); },
                    html: function() { return ids.length ? __native_html_html(String(ids[0])) : ''; },
                    attr: function(name) { return ids.length ? (__native_html_attr(String(ids[0]), String(name)) || undefined) : undefined; },
                    data: function(name) { return obj.attr('data-' + String(name || '')); },
                    hasClass: function(cls) { return ids.length ? (__native_html_has_class(String(ids[0]), String(cls)) === '1') : false; },
                    first: function() { return __wrapCheerio(ids.length ? [ids[0]] : [], false); },
                    last: function() { return __wrapCheerio(ids.length ? [ids[ids.length - 1]] : [], false); },
                    eq: function(idx) { var j = idx < 0 ? ids.length + idx : idx; return __wrapCheerio(j >= 0 && j < ids.length ? [ids[j]] : [], false); },
                    get: function(idx) { return arguments.length ? (idx < 0 ? ids[ids.length + idx] : ids[idx]) : ids.slice(); },
                    slice: function(start, end) { return __wrapCheerio(ids.slice(start, end), false); },
                    parent: function() { return __wrapCheerio(ids.length ? JSON.parse(__native_html_parent(String(ids[0])) || '[]') : [], false); },
                    children: function(sel) {
                        var ch = __wrapCheerio(ids.length ? JSON.parse(__native_html_children(String(ids[0])) || '[]') : [], false);
                        return sel ? ch.filter(sel) : ch;
                    },
                    next: function(sel) { return navMany('next', sel); },
                    prev: function(sel) { return navMany('prev', sel); },
                    nextAll: function(sel) { return navMany('nextAll', sel); },
                    siblings: function(sel) { return navMany('siblings', sel); },
                    closest: function(sel) { return navMany('closest', sel); },
                    not: function(sel) { return navMany('not', sel); },
                    is: function(sel) { return navMany('is', sel).length > 0; },
                    filter: function(selOrFn) {
                        if (typeof selOrFn === 'function') {
                            var keep = [];
                            for (var i = 0; i < ids.length; i++) {
                                if (selOrFn.call(ids[i], i, ids[i])) keep.push(ids[i]);
                            }
                            return __wrapCheerio(keep, false);
                        }
                        return navMany('filter', selOrFn);
                    },
                    each: function(cb) {
                        for (var i = 0; i < ids.length; i++) {
                            if (cb.call(ids[i], i, ids[i]) === false) break;
                        }
                        return obj;
                    },
                    map: function(cb) {
                        var res = [];
                        for (var i = 0; i < ids.length; i++) res.push(cb.call(ids[i], i, ids[i]));
                        return { get: function() { return res; }, toArray: function() { return res; } };
                    },
                    toArray: function() { return ids.slice(); }
                };
                return obj;
            }

            var __cheerio = {
                load: function(html) {
                    var docId = Number(__native_html_parse(String(html || '')));
                    var dollar = function(sel) {
                        if (typeof sel === 'number') return __wrapCheerio([sel], false);
                        if (sel && typeof sel === 'object' && typeof sel.find === 'function') return sel;
                        var ids = JSON.parse(__native_html_select(String(docId), String(sel || ''), '1') || '[]');
                        return __wrapCheerio(ids, false);
                    };
                    dollar.html = function() { return String(html || ''); };
                    dollar.root = function() { return __wrapCheerio([docId], true); };
                    return dollar;
                }
            };

            function __wa(u8) {
                var arr = u8 instanceof Uint8Array ? u8 : new Uint8Array(0);
                return {
                    __isWordArray: true,
                    __u8: arr,
                    sigBytes: arr.length,
                    words: (function() {
                        var w = [];
                        for (var i = 0; i < arr.length; i += 4) {
                            w.push(((arr[i] || 0) << 24) | ((arr[i + 1] || 0) << 16) | ((arr[i + 2] || 0) << 8) | (arr[i + 3] || 0));
                        }
                        return w;
                    })(),
                    toString: function(enc) {
                        if (enc && typeof enc.stringify === 'function') return enc.stringify(this);
                        return CryptoJS.enc.Hex.stringify(this);
                    }
                };
            }
            function __toWordBytes(v, fallbackEnc) {
                if (!v) return new Uint8Array(0);
                if (v.__u8) return v.__u8;
                if (v.ciphertext && v.ciphertext.__u8) return v.ciphertext.__u8;
                if (Array.isArray(v.words)) {
                    var sb = typeof v.sigBytes === 'number' ? v.sigBytes : v.words.length * 4;
                    var out = new Uint8Array(sb);
                    for (var i = 0; i < sb; i++) out[i] = (v.words[i >>> 2] >>> (24 - (i % 4) * 8)) & 0xff;
                    return out;
                }
                if (typeof v === 'string') {
                    if (fallbackEnc === 'base64') return __b64ToU8(v);
                    return new TextEncoder().encode(v);
                }
                return new Uint8Array(0);
            }
            var CryptoJS = {
                lib: {
                    WordArray: {
                        create: function(wordsOrU8, sigBytes) {
                            if (wordsOrU8 instanceof Uint8Array || ArrayBuffer.isView(wordsOrU8)) {
                                var view = __toU8(wordsOrU8);
                                return __wa(typeof sigBytes === 'number' ? view.slice(0, sigBytes) : view);
                            }
                            if (Array.isArray(wordsOrU8)) {
                                var sb = typeof sigBytes === 'number' ? sigBytes : wordsOrU8.length * 4;
                                var u = new Uint8Array(sb);
                                for (var i = 0; i < sb; i++) u[i] = (wordsOrU8[i >>> 2] >>> (24 - (i % 4) * 8)) & 0xff;
                                return __wa(u);
                            }
                            return __wa(new Uint8Array(0));
                        },
                        random: function(nBytes) {
                            return __wa(__b64ToU8(__native_crypto_random_bytes(String(nBytes || 16))));
                        }
                    }
                },
                enc: {
                    Utf8: {
                        parse: function(s) { return __wa(new TextEncoder().encode(String(s == null ? '' : s))); },
                        stringify: function(wa) { return new TextDecoder().decode(__toWordBytes(wa, 'utf8')); }
                    },
                    Latin1: {
                        parse: function(s) {
                            var str = String(s == null ? '' : s), u = new Uint8Array(str.length);
                            for (var i = 0; i < str.length; i++) u[i] = str.charCodeAt(i) & 0xff;
                            return __wa(u);
                        },
                        stringify: function(wa) {
                            var u = __toWordBytes(wa, 'utf8'), o = '';
                            for (var i = 0; i < u.length; i++) o += String.fromCharCode(u[i]);
                            return o;
                        }
                    },
                    Base64: {
                        parse: function(s) { return __wa(__b64ToU8(String(s || ''))); },
                        stringify: function(wa) { return __u8ToB64(__toWordBytes(wa, 'base64')); }
                    },
                    Base64url: {
                        parse: function(s) { return __wa(__b64ToU8(String(s || ''))); },
                        stringify: function(wa) { return __u8ToB64(__toWordBytes(wa, 'base64')).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, ''); }
                    },
                    Hex: {
                        parse: function(hex) {
                            var h = String(hex || '').replace(/[^0-9a-f]/gi, '');
                            var u = new Uint8Array(h.length >> 1);
                            for (var i = 0; i < u.length; i++) u[i] = parseInt(h.substr(i * 2, 2), 16) || 0;
                            return __wa(u);
                        },
                        stringify: function(wa) {
                            var u = __toWordBytes(wa, 'utf8'), hex = '';
                            for (var i = 0; i < u.length; i++) hex += ('0' + u[i].toString(16)).slice(-2);
                            return hex;
                        }
                    }
                },
                mode: { CBC: { __name: 'CBC' }, ECB: { __name: 'ECB' } },
                pad: { Pkcs7: { __name: 'PKCS7' }, NoPadding: { __name: 'NOPADDING' } },
                MD5: function(msg) { return CryptoJS.enc.Hex.parse(__native_hash('MD5', typeof msg === 'string' ? msg : CryptoJS.enc.Utf8.stringify(msg))); },
                SHA1: function(msg) { return CryptoJS.enc.Hex.parse(__native_hash('SHA-1', typeof msg === 'string' ? msg : CryptoJS.enc.Utf8.stringify(msg))); },
                SHA256: function(msg) { return CryptoJS.enc.Hex.parse(__native_hash('SHA-256', typeof msg === 'string' ? msg : CryptoJS.enc.Utf8.stringify(msg))); },
                SHA512: function(msg) { return CryptoJS.enc.Hex.parse(__native_hash('SHA-512', typeof msg === 'string' ? msg : CryptoJS.enc.Utf8.stringify(msg))); },
                HmacMD5: function(msg, key) { return __wa(__b64ToU8(__native_crypto_hmac('MD5', __u8ToB64(__toWordBytes(key, 'utf8')), __u8ToB64(__toWordBytes(msg, 'utf8'))))); },
                HmacSHA1: function(msg, key) { return __wa(__b64ToU8(__native_crypto_hmac('SHA1', __u8ToB64(__toWordBytes(key, 'utf8')), __u8ToB64(__toWordBytes(msg, 'utf8'))))); },
                HmacSHA256: function(msg, key) { return __wa(__b64ToU8(__native_crypto_hmac('SHA256', __u8ToB64(__toWordBytes(key, 'utf8')), __u8ToB64(__toWordBytes(msg, 'utf8'))))); },
                HmacSHA512: function(msg, key) { return __wa(__b64ToU8(__native_crypto_hmac('SHA512', __u8ToB64(__toWordBytes(key, 'utf8')), __u8ToB64(__toWordBytes(msg, 'utf8'))))); },
                AES: {
                    encrypt: function(message, key, cfg) {
                        var m = (cfg && cfg.mode && cfg.mode.__name) || 'CBC';
                        var p = (cfg && cfg.padding && cfg.padding.__name) || 'PKCS7';
                        var isPass = typeof key === 'string';
                        var ptB64 = __u8ToB64(__toWordBytes(message, 'utf8'));
                        var keyB64 = isPass ? '' : __u8ToB64(__toWordBytes(key, 'utf8'));
                        var ivB64 = cfg && cfg.iv ? __u8ToB64(__toWordBytes(cfg.iv, 'utf8')) : '';
                        var resB64 = __native_cryptojs_aes('enc', m, p, keyB64, ivB64, ptB64, isPass ? key : '', isPass ? '1' : '0');
                        if (!resB64 || resB64.indexOf('__ERR__:') === 0) throw new Error(resB64 || 'AES encrypt failed');
                        var ctWa = __wa(__b64ToU8(resB64));
                        return {
                            ciphertext: ctWa,
                            toString: function(fmt) { return fmt && fmt.stringify ? fmt.stringify(ctWa) : resB64; }
                        };
                    },
                    decrypt: function(cipherParams, key, cfg) {
                        var m = (cfg && cfg.mode && cfg.mode.__name) || 'CBC';
                        var p = (cfg && cfg.padding && cfg.padding.__name) || 'PKCS7';
                        var isPass = typeof key === 'string';
                        var ctB64 = typeof cipherParams === 'string'
                            ? cipherParams
                            : __u8ToB64(__toWordBytes(cipherParams && (cipherParams.ciphertext || cipherParams), 'base64'));
                        var keyB64 = isPass ? '' : __u8ToB64(__toWordBytes(key, 'utf8'));
                        var ivB64 = cfg && cfg.iv ? __u8ToB64(__toWordBytes(cfg.iv, 'utf8')) : '';
                        var resB64 = __native_cryptojs_aes('dec', m, p, keyB64, ivB64, ctB64, isPass ? key : '', isPass ? '1' : '0');
                        if (!resB64 || resB64.indexOf('__ERR__:') === 0) return __wa(new Uint8Array(0));
                        return __wa(__b64ToU8(resB64));
                    }
                }
            };
            globalThis.CryptoJS = CryptoJS;

            var __crypto = {
                webcrypto: crypto,
                subtle: crypto.subtle,
                getRandomValues: crypto.getRandomValues,
                randomBytes: function(n) {
                    return __wrapBuffer(__b64ToU8(__native_crypto_random_bytes(String(n || 16))));
                },
                createHash: function(algo) {
                    var parts = [];
                    return {
                        update: function(chunk, enc) {
                            if (chunk != null) parts.push(typeof chunk === 'string' ? (enc ? Buffer.from(chunk, enc).toString('latin1') : chunk) : __wrapBuffer(chunk).toString('latin1'));
                            return this;
                        },
                        digest: function(outEnc) {
                            var hex = __native_hash(String(algo || 'sha256'), parts.join(''));
                            if (outEnc === 'hex') return hex;
                            var buf = Buffer.from(hex, 'hex');
                            return outEnc ? buf.toString(outEnc) : buf;
                        }
                    };
                },
                createHmac: function(algo, key) {
                    var keyBytes = typeof key === 'string' ? new TextEncoder().encode(key) : __toU8(key);
                    var chunks = [];
                    return {
                        update: function(chunk, enc) {
                            if (chunk != null) chunks.push(typeof chunk === 'string' ? Buffer.from(chunk, enc || 'utf8') : __toU8(chunk));
                            return this;
                        },
                        digest: function(outEnc) {
                            var msg = Buffer.concat(chunks);
                            var resB64 = __native_crypto_hmac(String(algo || 'sha256'), __u8ToB64(keyBytes), __u8ToB64(msg));
                            var buf = Buffer.from(resB64, 'base64');
                            return outEnc ? buf.toString(outEnc) : buf;
                        }
                    };
                }
            };
            var __querystring = {
                parse: function(s) {
                    var out = {};
                    new URLSearchParams(String(s || '')).forEach(function(v, k) {
                        out[k] = Object.prototype.hasOwnProperty.call(out, k) ? [].concat(out[k], v) : v;
                    });
                    return out;
                },
                stringify: function(obj) { return new URLSearchParams(obj || {}).toString(); },
                escape: function(s) { return encodeURIComponent(String(s == null ? '' : s)); },
                unescape: function(s) { return decodeURIComponent(String(s == null ? '' : s).replace(/\+/g, ' ')); }
            };

            function __makeAxios(defaultCfg) {
                var defs = defaultCfg || {};
                async function req(cfgOrUrl, maybeCfg) {
                    var rawCfg = typeof cfgOrUrl === 'string'
                        ? Object.assign({}, maybeCfg || {}, { url: cfgOrUrl })
                        : (cfgOrUrl || {});
                    var cfg = Object.assign({}, defs, rawCfg);
                    cfg.headers = Object.assign({}, defs.headers || {}, rawCfg.headers || {});
                    var base = String(cfg.baseURL || '');
                    var u = String(cfg.url || '');
                    if (base && u && !/^https?:\/\//i.test(u)) {
                        u = base.replace(/\/+$/, '') + '/' + u.replace(/^\/+/, '');
                    } else if (base && !u) {
                        u = base;
                    }
                    if (cfg.params && typeof cfg.params === 'object') {
                        var qs = new URLSearchParams(cfg.params).toString();
                        if (qs) u += (u.indexOf('?') >= 0 ? '&' : '?') + qs;
                    }
                    var method = String(cfg.method || 'GET').toUpperCase();
                    var hdrs = Object.assign({}, cfg.headers || {});
                    var body = cfg.data;
                    if (body != null && typeof body === 'object' && !(body instanceof URLSearchParams) && typeof body !== 'string') {
                        if (!hdrs['Content-Type'] && !hdrs['content-type']) hdrs['Content-Type'] = 'application/json';
                        body = JSON.stringify(body);
                    }
                    var sig = cfg.signal;
                    if (!sig && cfg.timeout > 0) sig = AbortSignal.timeout(cfg.timeout);
                    var fOpts = { method: method, headers: hdrs };
                    if (sig) fOpts.signal = sig;
                    if (method !== 'GET' && method !== 'HEAD' && body !== undefined) fOpts.body = body;
                    var res = await fetch(u, fOpts);
                    var text = await res.text();
                    var data = text;
                    if (cfg.responseType !== 'text') {
                        try { data = JSON.parse(text); } catch (e) { data = text; }
                    }
                    var outHeaders = {};
                    if (res.headers && typeof res.headers.forEach === 'function') {
                        res.headers.forEach(function(v, k) { outHeaders[k] = v; });
                    }
                    if (!res.ok) {
                        var err = new Error('Request failed with status code ' + res.status);
                        err.response = { status: res.status, statusText: res.statusText, headers: outHeaders, data: data };
                        throw err;
                    }
                    return { status: res.status, statusText: res.statusText, headers: outHeaders, data: data, config: cfg };
                }
                req.get = function(u, c) { return req(u, Object.assign({}, c || {}, { method: 'GET' })); };
                req.delete = function(u, c) { return req(u, Object.assign({}, c || {}, { method: 'DELETE' })); };
                req.head = function(u, c) { return req(u, Object.assign({}, c || {}, { method: 'HEAD' })); };
                req.post = function(u, d, c) { return req(u, Object.assign({}, c || {}, { method: 'POST', data: d })); };
                req.put = function(u, d, c) { return req(u, Object.assign({}, c || {}, { method: 'PUT', data: d })); };
                req.patch = function(u, d, c) { return req(u, Object.assign({}, c || {}, { method: 'PATCH', data: d })); };
                req.request = function(c) { return req(c); };
                req.create = function(defaults) {
                    var d = defaults || {};
                    var merged = Object.assign({}, defs, d);
                    merged.headers = Object.assign({}, defs.headers || {}, d.headers || {});
                    return __makeAxios(merged);
                };
                req.default = req;
                return req;
            }
            var __axios = __makeAxios();
            var __util = {
                promisify: function(fn) {
                    return function() {
                        var args = Array.prototype.slice.call(arguments);
                        return new Promise(function(resolve, reject) {
                            args.push(function(err, res) { if (err) reject(err); else resolve(res); });
                            try { fn.apply(null, args); } catch (e) { reject(e); }
                        });
                    };
                },
                format: function() { return Array.prototype.slice.call(arguments).join(' '); },
                TextEncoder: TextEncoder,
                TextDecoder: TextDecoder
            };
            var __events = {
                EventEmitter: function() {
                    this._ev = {};
                    this.on = function(k, fn) { (this._ev[k] = this._ev[k] || []).push(fn); return this; };
                    this.once = this.on;
                    this.off = function() { return this; };
                    this.emit = function(k) {
                        var args = Array.prototype.slice.call(arguments, 1);
                        (this._ev[k] || []).forEach(function(fn) { try { fn.apply(null, args); } catch(e) {} });
                    };
                }
            };

            function require(mod) {
                var m = String(mod || '').toLowerCase().replace(/^node:/, '');
                if (m === 'cheerio' || m === 'cheerio-without-node-native') return __cheerio;
                if (m === 'crypto-js' || m.endsWith('/crypto-js')) return CryptoJS;
                if (m === 'axios') return __axios;
                if (m === 'crypto') return __crypto;
                if (m === 'buffer') return { Buffer: Buffer };
                if (m === 'url') return { URL: URL, URLSearchParams: URLSearchParams };
                if (m === 'querystring' || m === 'qs') return __querystring;
                if (m === 'node-fetch' || m === 'undici') return { default: fetch, fetch: fetch, Headers: Headers };
                if (m === 'util') return __util;
                if (m === 'events') return __events;
                if (m === 'timers') return { setTimeout: setTimeout, clearTimeout: clearTimeout };
                return {};
            }
        """.trimIndent()
    }
}
