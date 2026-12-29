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
import kotlinx.coroutines.channels.Channel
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
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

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
        val baseUrl: String
    )

    data class ManifestPayload(
        val name: String,
        val version: String,
        val baseUrl: String,
        val scrapers: List<ScraperMeta>
    )

    private data class CachedEntry<T>(val fetchedAtMs: Long, val value: T)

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

    private val textClientsByTimeout = ConcurrentHashMap<Long, OkHttpClient>()

    @Volatile
    private var diskCacheRoot: File? = null
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun initPersistence(context: Context) {
        if (diskCacheRoot != null) return
        val dir = File(context.applicationContext.cacheDir, "nuvio_js_cache")
        runCatching {
            File(dir, "manifests").mkdirs()
            File(dir, "scripts").mkdirs()
            diskCacheRoot = dir
        }
    }

    // Dedicated single-thread VM lease pool so each QuickJS runtime is created, evaluated, and closed
    // strictly on the SAME OS thread (QuickJS C JSRuntime crashes with SIGSEGV if touched across pool threads).
    private val vmThreadSeq = AtomicInteger(1)
    private val vmPoolSize = 6
    private val vmPool = Channel<ExecutorCoroutineDispatcher>(vmPoolSize).apply {
        repeat(vmPoolSize) {
            trySend(newSingleVmDispatcher())
        }
    }

    private fun newSingleVmDispatcher(): ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "InbuiltQuickJS-${vmThreadSeq.getAndIncrement()}").apply {
                isDaemon = true
                priority = (Thread.NORM_PRIORITY - 1).coerceAtLeast(Thread.MIN_PRIORITY)
            }
        }.asCoroutineDispatcher()

    private suspend fun borrowVmDispatcher(): Pair<ExecutorCoroutineDispatcher, Boolean> {
        return vmPool.receive() to true
    }

    private fun returnVmDispatcher(dispatcher: ExecutorCoroutineDispatcher, pooled: Boolean) {
        if (pooled) {
            if (!vmPool.trySend(dispatcher).isSuccess) {
                runCatching { dispatcher.close() }
            }
        } else {
            runCatching { dispatcher.close() }
        }
    }

    // Separate script-fetching concurrency from JS VM execution permits so downloading .js files never stalls VMs
    private val scriptFetchGate = Semaphore(18)
    private val fastRunGate = Semaphore(6)
    private val deepRunGate = Semaphore(4)
    private val globalManifestGate = Semaphore(12)

    private val manifestCache = ConcurrentHashMap<String, CachedEntry<ManifestPayload>>()
    private val manifestInFlight = ConcurrentHashMap<String, CompletableDeferred<ManifestPayload?>>()
    private val scriptCache = ConcurrentHashMap<String, CachedEntry<String>>()
    private val rawResultCache = ConcurrentHashMap<String, CachedEntry<String>>()
    private val cooldownCache = ConcurrentHashMap<String, Long>()
    private val bgRefreshingKeys = ConcurrentHashMap.newKeySet<String>()

    private val manifestTtlMs = 20L * 60L * 1000L
    private val manifestDiskMaxAgeMs = 6L * 60L * 60L * 1000L
    private val scriptTtlMs = 45L * 60L * 1000L
    private val scriptDiskRefreshMs = 6L * 60L * 60L * 1000L
    private val scriptDiskMaxAgeMs = 48L * 60L * 60L * 1000L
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

    private fun writeDiskCache(subDir: String, keyUrl: String, content: String) {
        val root = diskCacheRoot ?: return
        runCatching {
            val dir = File(root, subDir).apply { mkdirs() }
            val file = File(dir, "${cacheKeyHash(keyUrl)}.dat")
            file.writeText(content, StandardCharsets.UTF_8)
        }
    }

    fun clearCache() {
        manifestCache.clear()
        scriptCache.clear()
        rawResultCache.clear()
        cooldownCache.clear()
        runCatching { diskCacheRoot?.deleteRecursively() }
        diskCacheRoot?.let {
            runCatching {
                File(it, "manifests").mkdirs()
                File(it, "scripts").mkdirs()
            }
        }
    }

    fun prewarmReposAsync(manifestUrls: List<String>) {
        val cleanUrls = manifestUrls.map { it.trim() }.filter { it.startsWith("http", true) }.distinct()
        if (cleanUrls.isEmpty()) return
        backgroundScope.launch {
            val manifests = cleanUrls.map { url ->
                async { runCatching { fetchManifest(url) }.getOrNull() }
            }.awaitAll().filterNotNull()

            // Prewarm top instant/anime scraper .js files into flash cache for 0ms first search
            val priorityScripts = manifests.flatMap { it.scrapers }
                .filter { s ->
                    if (!s.enabled) return@filter false
                    val sid = s.id.lowercase(Locale.US)
                    !blockedLiveRegex.containsMatchIn("${s.id} ${s.name} ${s.description}") &&
                        (sid in instantScraperIds || animeScraperKeywords.containsMatchIn("${s.id} ${s.name}"))
                }
                .map { s ->
                    if (s.filename.startsWith("http", true)) s.filename
                    else "${s.baseUrl.trimEnd('/')}/${s.filename.trimStart('/')}"
                }
                .distinct()
                .take(40)

            priorityScripts.map { scriptUrl ->
                async {
                    scriptFetchGate.withPermit {
                        runCatching { fetchScriptCode(scriptUrl) }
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
            if (!forceRefresh) {
                manifestCache[cleanUrl]?.let { cached ->
                    if (now - cached.fetchedAtMs < manifestTtlMs) return@withContext cached.value
                }
                readDiskCache("manifests", cleanUrl, manifestDiskMaxAgeMs)?.let { (diskBody, ageMs) ->
                    parseManifestJson(cleanUrl, diskBody)?.let { parsed ->
                        manifestCache[cleanUrl] = CachedEntry(now, parsed)
                        if (ageMs > manifestTtlMs && bgRefreshingKeys.add("m::$cleanUrl")) {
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
                var rawBody: String? = null
                val parsed = globalManifestGate.withPermit {
                    val body = httpGetText(cleanUrl, timeoutSec = 7) ?: return@withPermit null
                    rawBody = body
                    parseManifestJson(cleanUrl, body)
                }
                if (parsed != null) {
                    manifestCache[cleanUrl] = CachedEntry(System.currentTimeMillis(), parsed)
                    rawBody?.let { writeDiskCache("manifests", cleanUrl, it) }
                }
                newDeferred.complete(parsed)
                parsed
            } catch (t: Throwable) {
                newDeferred.complete(null)
                null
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

        val ordered = if (isAnime) {
            candidates.sortedBy { s ->
                val txt = "${s.id} ${s.name}"
                if (animeScraperKeywords.containsMatchIn(txt) || s.supportedTypes.any { it.equals("anime", true) }) 0 else 1
            }
        } else {
            candidates
        }

        val maxBatch = when {
            isAnime && lane == "instant" -> 22
            isAnime && lane == "fast" -> 40
            isAnime -> 42
            lane == "instant" -> 18
            lane == "fast" -> 34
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
        val laneGate = if (lane == "deep") deepRunGate else fastRunGate
        val collectedSources = mutableListOf<StreamSource>()
        val collectedSubs = mutableListOf<SubtitleTrack>()
        val seenUrls = hashSetOf<String>()
        val seenSubUrls = hashSetOf<String>()
        val listLock = Any()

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
                        timeoutMs = execTimeoutMs
                    )
                    if (res.sources.isEmpty() && res.subtitles.isEmpty()) return@async
                    val freshSources = mutableListOf<StreamSource>()
                    val freshSubs = mutableListOf<SubtitleTrack>()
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
                    }
                    if ((freshSources.isNotEmpty() || freshSubs.isNotEmpty()) && onBatch != null) {
                        onBatch(StreamResolutionResult(freshSources, freshSubs))
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Throwable) {
                }
            }
        }
        jobs.awaitAll()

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
        timeoutMs: Long
    ): StreamResolutionResult {
        val scriptUrl = if (scraper.filename.startsWith("http", true)) {
            scraper.filename
        } else {
            "${scraper.baseUrl.trimEnd('/')}/${scraper.filename.trimStart('/')}"
        }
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
            fetchScriptCode(scriptUrl)
        } ?: run {
            cooldownCache[cooldownKey] = now + cooldownTtlMs
            return StreamResolutionResult(emptyList(), emptyList())
        }

        val rawJson = laneGate.withPermit {
            try {
                withTimeoutOrNull(timeoutMs) {
                    executeInQuickJs(
                        code = code,
                        tmdbId = tmdbId.toString(),
                        mediaType = mediaType,
                        season = season,
                        episode = episode
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                if (lane != "instant") {
                    cooldownCache[cooldownKey] = now + cooldownTtlMs
                }
                null
            }
        } ?: return StreamResolutionResult(emptyList(), emptyList())

        if (rawJson.isBlank() || rawJson == "[]" || rawJson == "null") {
            return StreamResolutionResult(emptyList(), emptyList())
        }

        val parsed = parseRawStreamsJson(rawJson, scraper, mediaType, title)
        if (parsed.sources.isNotEmpty()) {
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

    private suspend fun executeInQuickJs(
        code: String,
        tmdbId: String,
        mediaType: String,
        season: Int,
        episode: Int
    ): String {
        val docs = ConcurrentHashMap<Int, Document>()
        val elementsMap = ConcurrentHashMap<Int, List<Element>>()
        val nextId = AtomicInteger(1)
        val logs = java.util.Collections.synchronizedList(mutableListOf<String>())
        val isDisposed = java.util.concurrent.atomic.AtomicBoolean(false)

        val (vmDispatcher, isPooled) = borrowVmDispatcher()
        try {
            return withContext(vmDispatcher) {
                val quickJs = QuickJs.create(vmDispatcher)
                try {
                    // Host HTTP bridge backed by Android OkHttp (runs directly on user IP!)
                    quickJs.asyncFunction("__native_fetch") { args ->
                        if (isDisposed.get()) {
                            return@asyncFunction """{"ok":false,"status":0,"statusText":"Cancelled","url":"","headers":{},"body":""}"""
                        }
                        val url = args.getOrNull(0)?.toString().orEmpty()
                        val optsJson = args.getOrNull(1)?.toString().orEmpty()
                        executeOkHttpFetch(url, optsJson)
                    }

                    // Host Base64 / Crypto bridges
                    quickJs.function("__native_b64_encode") { args ->
                        runCatching {
                            val s = args.getOrNull(0)?.toString().orEmpty()
                            Base64.encodeToString(s.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                        }.getOrDefault("")
                    }
                    quickJs.function("__native_b64_decode") { args ->
                        val s = args.getOrNull(0)?.toString().orEmpty()
                        runCatching {
                            String(Base64.decode(s, Base64.DEFAULT), StandardCharsets.UTF_8)
                        }.getOrDefault("")
                    }
                    quickJs.function("__native_hash") { args ->
                        runCatching {
                            val algo = args.getOrNull(0)?.toString().orEmpty().uppercase(Locale.US)
                            val input = args.getOrNull(1)?.toString().orEmpty()
                            val jAlgo = when (algo) {
                                "MD5" -> "MD5"
                                "SHA1", "SHA-1" -> "SHA-1"
                                else -> "SHA-256"
                            }
                            val digest = MessageDigest.getInstance(jAlgo).digest(input.toByteArray(StandardCharsets.UTF_8))
                            digest.joinToString("") { "%02x".format(it) }
                        }.getOrDefault("")
                    }
                    quickJs.function("__native_log") { args ->
                        if (!isDisposed.get()) {
                            val msg = args.getOrNull(0)?.toString().orEmpty()
                            synchronized(logs) {
                                if (logs.size < 40) logs.add(msg)
                            }
                        }
                        ""
                    }

                    // Host Jsoup HTML bridge for cheerio.load(html)
                    quickJs.function("__native_html_parse") { args ->
                        if (isDisposed.get() || docs.size >= 36) return@function "0"
                        runCatching {
                            val html = args.getOrNull(0)?.toString().orEmpty().take(1_200_000)
                            val docId = nextId.getAndIncrement()
                            docs[docId] = Jsoup.parse(html)
                            docId.toString()
                        }.getOrDefault("0")
                    }
                    quickJs.function("__native_html_select") { args ->
                        if (isDisposed.get() || elementsMap.size >= 8_000) return@function "[]"
                        val scopeId = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                        val selector = args.getOrNull(1)?.toString().orEmpty()
                        val isDoc = args.getOrNull(2)?.toString() == "1"
                        val found = mutableListOf<Element>()
                        runCatching {
                            if (isDoc) {
                                docs[scopeId]?.select(selector)?.let { found.addAll(it) }
                            } else {
                                elementsMap[scopeId]?.forEach { el ->
                                    found.addAll(el.select(selector))
                                }
                            }
                        }
                        val ids = JSONArray()
                        for (el in found) {
                            if (elementsMap.size >= 8_000) break
                            val eid = nextId.getAndIncrement()
                            elementsMap[eid] = listOf(el)
                            ids.put(eid)
                        }
                        ids.toString()
                    }
            quickJs.function("__native_html_text") { args ->
                if (isDisposed.get()) return@function ""
                val idsJson = args.getOrNull(0)?.toString().orEmpty()
                val ids = runCatching { JSONArray(idsJson) }.getOrNull() ?: return@function ""
                val sb = StringBuilder()
                for (i in 0 until ids.length()) {
                    elementsMap[ids.optInt(i)]?.firstOrNull()?.let { el ->
                        if (sb.isNotEmpty()) sb.append(" ")
                        sb.append(el.text())
                    }
                }
                sb.toString().trim()
            }
            quickJs.function("__native_html_html") { args ->
                if (isDisposed.get()) return@function ""
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function ""
                elementsMap[id]?.firstOrNull()?.html().orEmpty()
            }
            quickJs.function("__native_html_attr") { args ->
                if (isDisposed.get()) return@function ""
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function ""
                val name = args.getOrNull(1)?.toString().orEmpty()
                val el = elementsMap[id]?.firstOrNull() ?: return@function ""
                if (el.hasAttr(name)) el.attr(name) else ""
            }
            quickJs.function("__native_html_has_class") { args ->
                if (isDisposed.get()) return@function "0"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "0"
                val cls = args.getOrNull(1)?.toString().orEmpty()
                if (elementsMap[id]?.firstOrNull()?.hasClass(cls) == true) "1" else "0"
            }
            quickJs.function("__native_html_parent") { args ->
                if (isDisposed.get() || elementsMap.size >= 8_000) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val p = elementsMap[id]?.firstOrNull()?.parent() ?: return@function "[]"
                val pid = nextId.getAndIncrement()
                elementsMap[pid] = listOf(p)
                JSONArray().put(pid).toString()
            }
            quickJs.function("__native_html_children") { args ->
                if (isDisposed.get() || elementsMap.size >= 8_000) return@function "[]"
                val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: return@function "[]"
                val out = JSONArray()
                val children = elementsMap[id]?.firstOrNull()?.children() ?: return@function "[]"
                for (ch in children) {
                    if (elementsMap.size >= 8_000) break
                    val cid = nextId.getAndIncrement()
                    elementsMap[cid] = listOf(ch)
                    out.put(cid)
                }
                out.toString()
            }

            // Inject Node/Browser polyfills + require('cheerio'|'crypto'|'url'|'querystring')
            quickJs.evaluate<Any?>(JS_POLYFILL_BOOTSTRAP)

            // Execute scraper module inside CommonJS wrapper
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

            val seasonArg = if (mediaType == "tv") season.toString() else "undefined"
            val episodeArg = if (mediaType == "tv") episode.toString() else "undefined"
            val invokeJs = """
                (async () => {
                    const exp = globalThis.__scraperExports || {};
                    const fn = exp.getStreams || globalThis.getStreams;
                    if (typeof fn !== 'function') return '[]';
                    const out = await fn(${JSONObject.quote(tmdbId)}, ${JSONObject.quote(mediaType)}, $seasonArg, $episodeArg);
                    return JSON.stringify(Array.isArray(out) ? out : []);
                })()
            """.trimIndent()

            val result = quickJs.evaluate<String?>(invokeJs) ?: "[]"

            // Guard against search scrapers falling back blindly to rows[0]
            val blindFallback = synchronized(logs) {
                logs.any { line ->
                    Regex("\\b(using first result|fallback to first|using default result)\\b", RegexOption.IGNORE_CASE)
                        .containsMatchIn(line)
                }
            }
            if (blindFallback) "[]" else result
            } finally {
                isDisposed.set(true)
                withContext(NonCancellable) {
                    runCatching { quickJs.close() }
                }
                docs.clear()
                elementsMap.clear()
            }
        }
        } finally {
            returnVmDispatcher(vmDispatcher, isPooled)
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
            val canRetry = method == "GET" || method == "HEAD"
            val maxAttempts = if (canRetry) 2 else 1
            var lastErr: Exception? = null
            for (attempt in 1..maxAttempts) {
                try {
                    httpClient.newCall(req).execute().use { resp ->
                        val respHeaders = JSONObject()
                        for (name in resp.headers.names()) {
                            respHeaders.put(name.lowercase(Locale.US), resp.header(name).orEmpty())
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
                            baseUrl = baseUrl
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

    private fun fetchScriptCode(scriptUrl: String, forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            scriptCache[scriptUrl]?.let { cached ->
                if (now - cached.fetchedAtMs < scriptTtlMs) return cached.value
            }
            readDiskCache("scripts", scriptUrl, scriptDiskMaxAgeMs)?.let { (diskBody, ageMs) ->
                val trimmedDisk = diskBody.trimStart()
                if (trimmedDisk.length >= 30 && !trimmedDisk.startsWith("<") && !trimmedDisk.startsWith("{")) {
                    scriptCache[scriptUrl] = CachedEntry(now, diskBody)
                    if (ageMs > scriptDiskRefreshMs && bgRefreshingKeys.add("s::$scriptUrl")) {
                        backgroundScope.launch {
                            try {
                                fetchScriptCode(scriptUrl, forceRefresh = true)
                            } finally {
                                bgRefreshingKeys.remove("s::$scriptUrl")
                            }
                        }
                    }
                    return diskBody
                }
            }
        }
        val body = httpGetText(scriptUrl, timeoutSec = 9) ?: return null
        val trimmed = body.trimStart()
        if (trimmed.length < 30 || trimmed.startsWith("<") || trimmed.startsWith("{")) return null
        scriptCache[scriptUrl] = CachedEntry(now, body)
        writeDiskCache("scripts", scriptUrl, body)
        return body
    }

    private fun httpGetText(url: String, timeoutSec: Long): String? {
        val c = textClientsByTimeout.getOrPut(timeoutSec) {
            httpClient.newBuilder()
                .connectTimeout(minOf(timeoutSec, 7L), TimeUnit.SECONDS)
                .callTimeout(timeoutSec + 3L, TimeUnit.SECONDS)
                .readTimeout(timeoutSec, TimeUnit.SECONDS)
                .build()
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", defaultUa)
            .header("Accept", "application/json, text/plain, */*")
            .build()
        for (attempt in 1..2) {
            try {
                c.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) return resp.body?.string()
                    if (resp.code in 500..599 && attempt == 1) {
                        Thread.sleep(100L)
                        return@use
                    }
                    return null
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
                return null
            }
        }
        return null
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
            function btoa(str) { return __native_b64_encode(String(str || '')); }
            function atob(str) { return __native_b64_decode(String(str || '')); }
            function setTimeout(fn) { try { if (typeof fn === 'function') fn(); } catch(e) {} return 0; }
            function clearTimeout() {}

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
