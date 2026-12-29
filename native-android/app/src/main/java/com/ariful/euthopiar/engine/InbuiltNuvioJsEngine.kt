package com.ariful.euthopiar.engine

import android.content.Context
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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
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
            .connectTimeout(6_000, TimeUnit.MILLISECONDS)
            .readTimeout(9_000, TimeUnit.MILLISECONDS)
            .writeTimeout(6_000, TimeUnit.MILLISECONDS)
            .callTimeout(12_000, TimeUnit.MILLISECONDS)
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
        val nextId: AtomicInteger = AtomicInteger(1),
        val logs: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf()),
        val isDisposed: AtomicBoolean = AtomicBoolean(false)
    )

    private data class WarmScriptVm(
        val scriptKey: String,
        val generation: Long,
        val quickJs: QuickJs,
        val stateRef: AtomicReference<VmInvocationState?>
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

    private fun currentScriptGeneration(scriptUrl: String): Long {
        val local = scriptGenerations[scriptUrl]?.get() ?: 0L
        return globalCacheEpoch.get() * 1_000_000L + local
    }

    private fun bumpScriptGeneration(scriptUrl: String) {
        scriptGenerations.computeIfAbsent(scriptUrl) { AtomicLong(0L) }.incrementAndGet()
    }

    fun initPersistence(context: Context) {
        if (diskCacheRoot != null) return
        val dir = File(context.applicationContext.cacheDir, "nuvio_js_cache")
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
    private val vmThreadSeq = AtomicInteger(1)
    private val vmPoolSize = 10
    private val maxWarmVmsPerSlot = 5
    private val slotPermits = Semaphore(vmPoolSize)
    private val vmSlots = Array(vmPoolSize) { idx -> VmSlot(idx) }

    private fun newSingleVmDispatcher(): ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "InbuiltQuickJS-${vmThreadSeq.getAndIncrement()}").apply {
                isDaemon = true
                priority = (Thread.NORM_PRIORITY - 1).coerceAtLeast(Thread.MIN_PRIORITY)
            }
        }.asCoroutineDispatcher()

    private suspend fun borrowVmSlot(scriptKey: String): VmSlot {
        slotPermits.acquire()
        try {
            val preferredIdx = (scriptKey.hashCode() and 0x7fffffff) % vmPoolSize
            while (true) {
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
                kotlinx.coroutines.yield()
            }
        } catch (t: Throwable) {
            slotPermits.release()
            throw t
        }
    }

    private fun releaseVmSlot(slot: VmSlot) {
        slot.busy.set(false)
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
                    consecutiveFailures = item.optInt("fail", 0).coerceIn(0, 10),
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

    // Separate script-fetching concurrency from JS VM execution permits so downloading .js files never stalls VMs
    private val scriptFetchGate = Semaphore(24)
    private val fastRunGate = Semaphore(10)
    private val deepRunGate = Semaphore(6)
    private val globalManifestGate = Semaphore(16)

    private val manifestCache = ConcurrentHashMap<String, CachedEntry<ManifestPayload>>()
    private val manifestInFlight = ConcurrentHashMap<String, CompletableDeferred<ManifestPayload?>>()
    private val scriptCache = ConcurrentHashMap<String, CachedEntry<String>>()
    private val rawResultCache = ConcurrentHashMap<String, CachedEntry<String>>()
    private val cooldownCache = ConcurrentHashMap<String, Long>()
    private val bgRefreshingKeys = ConcurrentHashMap.newKeySet<String>()

    private val manifestTtlMs = 10L * 60L * 1000L
    private val manifestDiskMaxAgeMs = 7L * 24L * 60L * 60L * 1000L
    private val scriptTtlMs = 30L * 60L * 1000L
    private val scriptDiskRefreshMs = 30L * 60L * 1000L
    private val scriptDiskMaxAgeMs = 14L * 24L * 60L * 60L * 1000L
    private val autoUpdateThrottleMs = 10L * 60L * 1000L
    private val autoUpdateIntervalMs = 30L * 60L * 1000L
    private val resultTtlMs = 3L * 60L * 1000L
    private val cooldownTtlMs = 12L * 1000L

    private val defaultUa =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val blockedLiveRegex = Regex(
        "\\b(cricify|cricfy|playfy|pikashow|iptv|live\\s*tv|livetv|fancode|crichd|daddylive|pluto\\s*tv|jiotv|jiohotstar|sonyliv|tv\\s*channels?)\\b",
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
        "movy", "bingr", "net77", "freekz", "7movies", "fmovies", "netout", "arrowtv",
        "castle", "cb-castle", "desiflix", "cb-desiflix", "netmirror", "cb-netmirror",
        "hindmoviez", "cb-hindmoviez", "4khdhub", "cb-4khdhub", "hdhub4u", "cb-hdhub4u",
        "vidrock", "vixsrc", "toonstream", "cb-toonstream", "puretoons", "cb-puretoons",
        "anikage", "cb-anikage", "anikototv", "cb-anikototv", "anikoto", "cb-anikoto",
        "allwish", "cb-allwish", "vidnest-anime", "anizone", "animetsu", "kurage", "cb-kurage",
        "reanime", "cb-reanime", "hianime", "cb-hianime", "animekai", "cb-animekai",
        "animepahe", "cb-animepahe", "allanime", "cb-allanime", "animeworld", "cb-animeworld",
        "animesalt", "cb-animesalt", "toonhub", "animelok"
    )
    private val fastScraperIds = instantScraperIds + setOf(
        "uhdmovies", "racz", "1tamilmv",
        "einthusan", "cb-einthusan", "hdplay4u", "cb-hdplay4u", "vegamovies", "cb-vegamovies",
        "nuvio-vegamovies", "multimovies", "cb-multimovies", "playimdb", "cb-playimdb",
        "movieblast", "cb-movieblast", "allmovieland", "cb-allmovieland", "cinemacity",
        "cinestream", "flixindia", "hdmovie2", "movies4u", "streamflix", "cb-streamflix",
        "ls2allanimes", "cb-ls2allanimes", "animedekho", "anizen", "cb-anizen", "zinkmovies",
        "xdmovies", "dooflix", "ctgmovies", "cb-ctgmovies", "moonflix", "peachify", "cb-peachify",
        "gramcinema", "cb-gramcinema", "hdghartv", "cb-hdghartv", "fibwatch", "cb-fibwatch",
        "cinefreak", "goated", "xpass", "1shows", "redflix", "vidlink", "vidfast", "videasy"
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
                    !blockedLiveRegex.containsMatchIn("${s.id} ${s.name} ${s.description}") &&
                        (sid in instantScraperIds || animeScraperKeywords.containsMatchIn("${s.id} ${s.name}"))
                }
                .distinctBy { scraperScriptUrl(it) }
                .take(56)

            priorityScripts.map { scraper ->
                async {
                    scriptFetchGate.withPermit {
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
        onBatch: (suspend (StreamResolutionResult) -> Unit)? = null
    ): StreamResolutionResult = coroutineScope {
        if (tmdbId <= 0 || manifestUrls.isEmpty()) {
            return@coroutineScope StreamResolutionResult(emptyList(), emptyList())
        }

        val uniqueManifests = manifestUrls.map { it.trim() }.filter { it.startsWith("http", true) }.distinct()
        val manifests = uniqueManifests.map { url ->
            async(Dispatchers.IO) {
                withTimeoutOrNull(if (lane == "instant") 4_500L else 6_800L) {
                    fetchManifest(url)
                }
            }
        }.awaitAll().filterNotNull()

        if (manifests.isEmpty()) {
            return@coroutineScope StreamResolutionResult(emptyList(), emptyList())
        }

        val candidates = mutableListOf<ScraperMeta>()
        val seenIds = hashSetOf<String>()
        for (m in manifests) {
            for (s in m.scrapers) {
                if (!s.enabled) continue
                val sid = s.id.lowercase(Locale.US)
                if (disabledIds.contains(s.id) || disabledIds.contains(sid)) continue
                if (blockedLiveRegex.containsMatchIn("${s.id} ${s.name} ${s.description}")) continue
                if (s.supportedTypes.isNotEmpty() && s.supportedTypes.none { t ->
                        val tl = t.lowercase(Locale.US)
                        if (mediaType == "tv") tl == "tv" || tl == "series" || tl == "anime" || tl == "all"
                        else tl == "movie" || tl == "anime" || tl == "all"
                    }
                ) continue

                val scriptKey = "${s.baseUrl}/${s.filename}".lowercase(Locale.US)
                if (lane == "instant" && sid !in instantScraperIds) continue
                if (lane == "fast" && sid !in fastScraperIds) continue
                if (lane == "deep" && sid in fastScraperIds) continue
                if (claimedScriptKeys != null && !claimedScriptKeys.add(scriptKey)) continue
                if (seenIds.add(scriptKey)) {
                    candidates.add(s)
                }
            }
        }

        val ordered = candidates.sortedWith(
            compareBy<ScraperMeta>(
                { s ->
                    if (!isAnime) 0
                    else {
                        val txt = "${s.id} ${s.name}"
                        if (animeScraperKeywords.containsMatchIn(txt) || s.supportedTypes.any { it.equals("anime", true) }) 0 else 1
                    }
                },
                { s ->
                    val cooldownUntil = cooldownCache["${s.baseUrl}::${s.id}"] ?: 0L
                    if (cooldownUntil > System.currentTimeMillis()) return@compareBy 3
                    val stat = scraperStats[scraperScriptUrl(s).lowercase(Locale.US)]
                    when {
                        stat == null || stat.consecutiveFailures == 0 -> 0
                        stat.consecutiveFailures <= 2 -> 1
                        else -> 2
                    }
                },
                { s ->
                    val stat = scraperStats[scraperScriptUrl(s).lowercase(Locale.US)]
                    stat?.ewmaLatencyMs?.takeIf { it > 0L } ?: 1_600L
                }
            )
        )

        val maxBatch = when {
            isAnime && lane == "instant" -> 28
            isAnime && lane == "fast" -> 44
            isAnime -> 42
            lane == "instant" -> 26
            lane == "fast" -> 40
            else -> 36
        }
        val toRun = ordered.take(maxBatch)
        if (toRun.isEmpty()) {
            return@coroutineScope StreamResolutionResult(emptyList(), emptyList())
        }

        val execTimeoutMs = when (lane) {
            "instant" -> 6_000L
            "fast" -> 8_000L
            else -> 10_000L
        }
        val graceMs = when (lane) {
            "instant" -> 1_400L
            "fast" -> 1_800L
            else -> 2_200L
        }
        val laneGate = if (lane == "deep") deepRunGate else fastRunGate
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
                        originalLanguage = originalLanguage
                    )
                    if (res.sources.isEmpty() && res.subtitles.isEmpty()) return@async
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
                        if ((hitScrapers >= 2 && uniqueSourceCount >= 4) ||
                            hitScrapers >= 3 ||
                            (lane == "instant" && hitScrapers >= 1 && uniqueSourceCount >= 6)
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
                    throw c
                } catch (_: Throwable) {
                } finally {
                    if (completedJobs.incrementAndGet() >= totalTargets) {
                        earlyExitSignal.complete(Unit)
                    }
                }
            }
        }

        withTimeoutOrNull(execTimeoutMs + 2_000L) {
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
        originalLanguage: String = ""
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
                return parseRawStreamsJson(cached.value, scraper, mediaType, title)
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
                        originalLanguage = originalLanguage
                    )
                }.also { res ->
                    if (res == null) {
                        val fails = recordScraperFailure(statKey)
                        if (lane != "instant" || fails >= 3) {
                            cooldownCache[cooldownKey] = System.currentTimeMillis() + if (fails >= 3) 45_000L else cooldownTtlMs
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                val fails = recordScraperFailure(statKey)
                if (lane != "instant" || fails >= 3) {
                    cooldownCache[cooldownKey] = System.currentTimeMillis() + if (fails >= 3) 45_000L else cooldownTtlMs
                }
                null
            }
        } ?: return StreamResolutionResult(emptyList(), emptyList())

        if (rawJson.isBlank() || rawJson == "[]" || rawJson == "null") {
            return StreamResolutionResult(emptyList(), emptyList())
        }

        val parsed = parseRawStreamsJson(rawJson, scraper, mediaType, title)
        if (parsed.sources.isNotEmpty()) {
            val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
            recordScraperSuccess(statKey, elapsedMs)
            rawResultCache[cacheKey] = CachedEntry(now, rawJson)
            if (rawResultCache.size > 300) {
                val iter = rawResultCache.keys.iterator()
                if (iter.hasNext()) {
                    iter.next()
                    iter.remove()
                }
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
                executeOkHttpFetch(url, optsJson)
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
                    val cleaned = raw.replace(Regex("\\s+"), "")
                    String(Base64.decode(cleaned, Base64.DEFAULT), StandardCharsets.ISO_8859_1)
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
                if (state == null || state.isDisposed.get() || state.docs.size >= 36) return@function "0"
                runCatching {
                    val html = args.getOrNull(0)?.toString().orEmpty().take(1_200_000)
                    val docId = state.nextId.getAndIncrement()
                    state.docs[docId] = Jsoup.parse(html)
                    docId.toString()
                }.getOrDefault("0")
            }
            quickJs.function("__native_html_select") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 8_000) return@function "[]"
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
                    if (state.elementsMap.size >= 8_000) break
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
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 8_000) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val p = state.elementsMap[id]?.firstOrNull()?.parent() ?: return@function "[]"
                val pid = state.nextId.getAndIncrement()
                state.elementsMap[pid] = listOf(p)
                JSONArray().put(pid).toString()
            }
            quickJs.function("__native_html_children") { args ->
                val state = stateRef.get()
                if (state == null || state.isDisposed.get() || state.elementsMap.size >= 8_000) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val out = JSONArray()
                val children = state.elementsMap[id]?.firstOrNull()?.children() ?: return@function "[]"
                for (ch in children) {
                    if (state.elementsMap.size >= 8_000) break
                    val cid = state.nextId.getAndIncrement()
                    state.elementsMap[cid] = listOf(ch)
                    out.put(cid)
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
        originalLanguage: String = ""
    ): String {
        val slot = borrowVmSlot(scriptKey)
        try {
            return withContext(slot.dispatcher) {
                val expectedGen = currentScriptGeneration(scriptKey)
                val existingVm = slot.warmVms[scriptKey]
                val reusableVm = if (existingVm != null && existingVm.generation != expectedGen) {
                    slot.warmVms.remove(scriptKey)
                    slot.loadedScripts.remove(scriptKey)
                    withContext(NonCancellable) { runCatching { existingVm.quickJs.close() } }
                    null
                } else {
                    existingVm
                }
                val activeVm: WarmScriptVm = if (reusableVm != null) {
                    reusableVm
                } else {
                    val created = createWarmScriptVm(slot, scriptKey, expectedGen, code)
                    slot.warmVms[scriptKey] = created
                    slot.loadedScripts.add(scriptKey)
                    while (slot.warmVms.size > maxWarmVmsPerSlot) {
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

                    val result = activeVm.quickJs.evaluate<String?>(invokeJs) ?: "[]"

                    // Guard against search scrapers falling back blindly to rows[0]
                    val blindFallback = synchronized(state.logs) {
                        state.logs.any { line ->
                            Regex("\\b(using first result|fallback to first|using default result)\\b", RegexOption.IGNORE_CASE)
                                .containsMatchIn(line)
                        }
                    }
                    keepWarm = !blindFallback
                    if (blindFallback) "[]" else result
                } finally {
                    state.isDisposed.set(true)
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

    private suspend fun executeOkHttpFetch(url: String, optsJson: String): String =
        withContext(Dispatchers.IO) {
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                return@withContext JSONObject().apply {
                    put("ok", false); put("status", 0); put("statusText", "Invalid URL")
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
            val manualRedirect = opts?.optString("redirect")?.equals("manual", ignoreCase = true) == true
            val client = if (manualRedirect) noRedirectHttpClient else httpClient
            val canRetry = method == "GET" || method == "HEAD"
            val maxAttempts = if (canRetry) 2 else 1
            var lastErr: Exception? = null
            for (attempt in 1..maxAttempts) {
                try {
                    client.newCall(req).execute().use { resp ->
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
                        val bodyStr = if (method == "HEAD") "" else runCatching {
                            resp.body?.string().orEmpty()
                        }.getOrDefault("")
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
                    val isRetryableTimeout = e is java.net.SocketTimeoutException ||
                        e is java.io.InterruptedIOException ||
                        e is java.net.SocketException ||
                        e is java.net.ConnectException
                    if (attempt < maxAttempts && isRetryableTimeout) {
                        kotlinx.coroutines.delay(120L)
                        continue
                    }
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

    private fun parseRawStreamsJson(
        rawJson: String,
        scraper: ScraperMeta,
        mediaType: String,
        fallbackTitle: String
    ): StreamResolutionResult {
        val arr = runCatching { JSONArray(rawJson) }.getOrNull()
            ?: return StreamResolutionResult(emptyList(), emptyList())
        val sources = mutableListOf<StreamSource>()
        val subs = mutableListOf<SubtitleTrack>()
        val seenUrls = hashSetOf<String>()
        val cleanName = scraper.name.replace(Regex("[^\\p{L}\\p{N}\\s.\\-_]"), "").trim().ifBlank { scraper.name }

        for (i in 0 until minOf(arr.length(), 20)) {
            val raw = arr.optJSONObject(i) ?: continue
            var streamUrl = raw.optString("url").trim()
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
            val hints = raw.optJSONObject("behaviorHints")
            val hintFile = hints?.optString("filename").orEmpty()
            val combinedText = "$nameStr $titleStr $descStr $qualRaw $hintFile"

            if (blockedTubeRegex.containsMatchIn("$streamUrl $combinedText $cleanName")) continue
            if (blockedLiveRegex.containsMatchIn(combinedText)) continue
            if (Regex("\\.ts(?:\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)) continue
            if (Regex("/tg/go|/slowdown|/wp-login\\.php|/cdn-cgi/", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)) continue
            if (Regex("\\b(mixdrop\\.|streamtape\\.|doodstream\\.|dood\\.|filemoon\\.|voe\\.sx|upstream\\.to|dropload\\.|vidhide\\.|lulustream\\.|streamwish\\.)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl) &&
                !Regex("\\.(mp4|mkv|webm|m3u8)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)
            ) continue

            val isHls = streamUrl.contains(".m3u8", true) ||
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

            val isMkv = !isHls && Regex("\\.(mkv|avi|flv|wmv)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(streamUrl)

            sources.add(
                StreamSource(
                    id = "nuvio-local-${scraper.id}-$i-${streamUrl.hashCode()}",
                    providerName = "$cleanName (Inbuilt)",
                    label = displayLabel.take(108),
                    quality = quality,
                    url = streamUrl,
                    format = if (isHls) "hls" else if (isMkv) "mkv" else "mp4",
                    audioLanguage = lang,
                    isDirectPlayable = true,
                    isVerified = true,
                    note = "Inbuilt QuickJS · $cleanName · $lang · $quality",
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
            lastModified = if (useConditional) diskMeta?.lastModified.orEmpty() else ""
        )
        val ts = System.currentTimeMillis()
        return when (cond) {
            is ConditionalResponse.NotModified -> {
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
        lastModified: String = ""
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
            hasDual && hasHi -> "Hindi / Dual Audio"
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
            }

            class URL {
                constructor(u, base) {
                    var s = String(u || '');
                    if (base && !/^https?:\/\//i.test(s)) {
                        var b = String(base);
                        var mBase = b.match(/^(https?:\/\/[^\/?#]+)/i);
                        if (s.startsWith('/')) s = (mBase ? mBase[1] : '') + s;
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

            var Buffer = {
                from: function(str, enc) {
                    var s = String(str || '');
                    return {
                        toString: function(outEnc) {
                            if (enc === 'base64' && (!outEnc || outEnc === 'utf8' || outEnc === 'utf-8')) return atob(s);
                            if (outEnc === 'base64') return btoa(s);
                            return s;
                        }
                    };
                }
            };

            async function fetch(url, opts) {
                var raw = await __native_fetch(String(url || ''), opts ? JSON.stringify(opts) : '{}');
                var parsed = JSON.parse(raw || '{}');
                var hdrs = parsed.headers || {};
                var bodyStr = String(parsed.body || '');
                return {
                    ok: !!parsed.ok,
                    status: parsed.status || 0,
                    statusText: parsed.statusText || '',
                    url: parsed.url || String(url || ''),
                    headers: {
                        get: function(k) { return hdrs[String(k || '').toLowerCase()] || null; },
                        has: function(k) { return Object.prototype.hasOwnProperty.call(hdrs, String(k || '').toLowerCase()); },
                        forEach: function(cb) { Object.keys(hdrs).forEach(function(k) { cb(hdrs[k], k); }); }
                    },
                    text: async function() { return bodyStr; },
                    json: async function() { return JSON.parse(bodyStr); }
                };
            }

            function __wrapCheerio(ids, isDoc) {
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
                    hasClass: function(cls) { return ids.length ? (__native_html_has_class(String(ids[0]), String(cls)) === '1') : false; },
                    first: function() { return __wrapCheerio(ids.length ? [ids[0]] : [], false); },
                    last: function() { return __wrapCheerio(ids.length ? [ids[ids.length - 1]] : [], false); },
                    eq: function(idx) { return __wrapCheerio(idx >= 0 && idx < ids.length ? [ids[idx]] : [], false); },
                    parent: function() { return __wrapCheerio(ids.length ? JSON.parse(__native_html_parent(String(ids[0])) || '[]') : [], false); },
                    children: function() { return __wrapCheerio(ids.length ? JSON.parse(__native_html_children(String(ids[0])) || '[]') : [], false); },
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

            var __crypto = {
                createHash: function(algo) {
                    var data = '';
                    return {
                        update: function(chunk) { data += String(chunk || ''); return this; },
                        digest: function() { return __native_hash(String(algo || 'sha256'), data); }
                    };
                }
            };

            function require(mod) {
                var m = String(mod || '').toLowerCase();
                if (m === 'cheerio' || m === 'cheerio-without-node-native') return __cheerio;
                if (m === 'crypto') return __crypto;
                if (m === 'buffer') return { Buffer: Buffer };
                if (m === 'url') return { URL: URL, URLSearchParams: URLSearchParams };
                return {};
            }
        """.trimIndent()
    }
}
