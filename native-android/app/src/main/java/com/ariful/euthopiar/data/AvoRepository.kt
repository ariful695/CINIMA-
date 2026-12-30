package com.ariful.euthopiar.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.ariful.euthopiar.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.ariful.euthopiar.engine.InbuiltNuvioJsEngine
import com.ariful.euthopiar.engine.InbuiltTorrentStreamEngine
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.brotli.BrotliInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume

class AvoRepository(private val prefs: AppPreferences) {

    private val client: OkHttpClient
        get() = sharedHttpClient

    data class PlayFyCategoryMeta(
        val id: String,
        val title: String,
        val imageUrl: String?
    )

    private val imdbCache = mutableMapOf<String, String?>()

    private data class CloudStreamPluginMeta(
        val name: String,
        val tvTypes: List<String>,
        val language: String
    )

    fun getPlayFyCategoryLogos(): Map<String, String> = sharedPlayFyCategoryLogos.toMap()
    fun getPlayFyCategoriesOrdered(): List<PlayFyCategoryMeta> = synchronized(sharedPlayFyCategoriesOrdered) {
        sharedPlayFyCategoriesOrdered.toList()
    }
    fun getCachedLiveChannelsSnapshot(): List<LiveChannel>? {
        sharedLiveChannelsCache?.second?.takeIf { it.isNotEmpty() }?.let { return it }
        val diskRaw = prefs.readCacheFile("cricfy_channels_raw.json") ?: return null
        return try {
            val arr = JSONArray(diskRaw)
            val parsed = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val streamUrl = o.optString("streamUrl").trim()
                    if (streamUrl.isBlank()) continue
                    val hdrMap = linkedMapOf<String, String>()
                    o.optJSONObject("headers")?.let { ho ->
                        val ks = ho.keys()
                        while (ks.hasNext()) {
                            val k = ks.next()
                            val v = ho.optString(k)
                            if (k.isNotBlank() && v.isNotBlank()) hdrMap[k] = v
                        }
                    }
                    val fbUrls = buildList {
                        o.optJSONArray("fallbackUrls")?.let { fa ->
                            for (j in 0 until fa.length()) {
                                fa.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    val fbHdrs = buildList {
                        o.optJSONArray("fallbackHeaders")?.let { fa ->
                            for (j in 0 until fa.length()) {
                                val hm = linkedMapOf<String, String>()
                                fa.optJSONObject(j)?.let { ho ->
                                    val ks = ho.keys()
                                    while (ks.hasNext()) {
                                        val k = ks.next()
                                        val v = ho.optString(k)
                                        if (k.isNotBlank() && v.isNotBlank()) hm[k] = v
                                    }
                                }
                                add(hm)
                            }
                        }
                    }
                    val fbFmts = buildList {
                        o.optJSONArray("fallbackFormats")?.let { fa ->
                            for (j in 0 until fa.length()) add(fa.optString(j))
                        }
                    }
                    val primaryDrm = decodeLiveDrmJson(o.optJSONObject("drm"))
                    val fbDrms = buildList {
                        o.optJSONArray("fallbackDrms")?.let { fa ->
                            for (j in 0 until fa.length()) {
                                add(decodeLiveDrmJson(fa.optJSONObject(j)))
                            }
                        }
                    }
                    add(
                        LiveChannel(
                            id = o.optString("id", "cricfy-$i"),
                            name = o.optString("name", "Live Channel"),
                            group = o.optString("group", "CricFy"),
                            logo = o.optString("logo").ifBlank { null },
                            streamUrl = streamUrl,
                            headers = hdrMap,
                            playlistName = o.optString("playlistName", "CricFy"),
                            fallbackUrls = fbUrls,
                            format = o.optString("format"),
                            drm = primaryDrm,
                            fallbackHeaders = fbHdrs,
                            fallbackFormats = fbFmts,
                            fallbackDrms = fbDrms,
                            language = o.optString("language")
                        )
                    )
                }
            }
            if (parsed.isNotEmpty()) {
                sharedLiveChannelsCache = System.currentTimeMillis() to parsed
                parsed
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeLiveDrmJson(drm: LiveDrmConfig?): JSONObject? {
        if (drm == null) return null
        return JSONObject().apply {
            put("type", drm.type)
            if (!drm.licenseUrl.isNullOrBlank()) put("licenseUrl", drm.licenseUrl)
            if (drm.clearKeys.isNotEmpty()) {
                put("clearKeys", JSONObject(drm.clearKeys as Map<*, *>))
            }
        }
    }

    private fun decodeLiveDrmJson(obj: JSONObject?): LiveDrmConfig? {
        if (obj == null) return null
        val clearKeys = linkedMapOf<String, String>()
        obj.optJSONObject("clearKeys")?.let { ckObj ->
            val ks = ckObj.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                val v = ckObj.optString(k).trim()
                if (k.isNotBlank() && v.isNotBlank()) clearKeys[k.trim()] = v
            }
        }
        val lic = obj.optString("licenseUrl").trim().takeIf { it.isNotBlank() }
        if (clearKeys.isEmpty() && lic == null) return null
        return LiveDrmConfig(
            type = obj.optString("type").trim().ifBlank { "clearKey" },
            clearKeys = clearKeys,
            licenseUrl = lic
        )
    }

    fun getCachedLiveEventsSnapshot(): List<LiveEventItem>? {
        return cachedMergedLiveEvents?.takeIf { it.isNotEmpty() }
    }

    fun baseUrl(): String = prefs.getServerBaseUrl()

    fun resolveServerUrl(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return ""
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            return clean
        }
        return if (clean.startsWith("/")) "${baseUrl()}$clean" else "${baseUrl()}/$clean"
    }

    companion object {
        @Volatile
        var preferTmdbImageProxy: Boolean = false

        @Volatile
        var tmdbApiDirectBlocked: Boolean = false

        @Volatile
        private var tmdbDirectFailCount: Int = 0

        @Volatile
        private var tmdbDirectBlockedUntilMs: Long = 0L

        private val sharedDispatcher: okhttp3.Dispatcher by lazy {
            okhttp3.Dispatcher().apply {
                maxRequests = 128
                maxRequestsPerHost = 28
            }
        }

        private val defaultSharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .dispatcher(sharedDispatcher)
                .connectionPool(PlayerPlaybackNetworking.sharedConnectionPool)
                .dns(PlayerPlaybackNetworking.playbackDns)
                .addInterceptor(BrotliInterceptor)
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(24, TimeUnit.SECONDS)
                .writeTimeout(14, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .build()
        }

        @Volatile
        private var cachedSharedHttpClient: OkHttpClient? = null

        @Volatile
        private var cachedAppContext: Context? = null

        private val sharedHttpClient: OkHttpClient
            get() = cachedSharedHttpClient ?: defaultSharedHttpClient

        private val httpCacheLock = Any()

        /**
         * Initializes a 64 MB persistent OkHttp disk cache and persistent JS scraper cache
         * so repeat TMDB/Stremio/addon calls return instantaneously across restarts.
         */
        fun initHttpCache(context: Context) {
            val appCtx = context.applicationContext
            cachedAppContext = appCtx
            sharedNuvioJsEngine?.initPersistence(appCtx)
            if (cachedSharedHttpClient != null) return
            synchronized(httpCacheLock) {
                if (cachedSharedHttpClient != null) return
                runCatching {
                    val cacheDir = File(appCtx.cacheDir, "http_cache")
                    val httpCache = Cache(cacheDir, 64L * 1024L * 1024L)
                    cachedSharedHttpClient = defaultSharedHttpClient.newBuilder()
                        .cache(httpCache)
                        .build()
                }
            }
        }

        @Volatile
        private var cachedTimeoutClientsBase: OkHttpClient? = null
        @Volatile
        private var cachedTimeout3s: OkHttpClient? = null
        @Volatile
        private var cachedTimeout5s: OkHttpClient? = null
        @Volatile
        private var cachedTimeout7s: OkHttpClient? = null
        @Volatile
        private var cachedTimeout10s: OkHttpClient? = null
        @Volatile
        private var cachedTimeout12s: OkHttpClient? = null
        @Volatile
        private var cachedTimeout15s: OkHttpClient? = null

        private fun resetTimeoutClientsIfNeeded(): OkHttpClient {
            val base = sharedHttpClient
            if (cachedTimeoutClientsBase !== base) {
                synchronized(httpCacheLock) {
                    if (cachedTimeoutClientsBase !== base) {
                        cachedTimeout3s = base.newBuilder().connectTimeout(2500, TimeUnit.MILLISECONDS).readTimeout(3000, TimeUnit.MILLISECONDS).callTimeout(4000, TimeUnit.MILLISECONDS).build()
                        cachedTimeout5s = base.newBuilder().connectTimeout(3000, TimeUnit.MILLISECONDS).readTimeout(5000, TimeUnit.MILLISECONDS).callTimeout(6500, TimeUnit.MILLISECONDS).build()
                        cachedTimeout7s = base.newBuilder().connectTimeout(3500, TimeUnit.MILLISECONDS).readTimeout(7000, TimeUnit.MILLISECONDS).callTimeout(8500, TimeUnit.MILLISECONDS).build()
                        cachedTimeout10s = base.newBuilder().connectTimeout(4500, TimeUnit.MILLISECONDS).readTimeout(10000, TimeUnit.MILLISECONDS).callTimeout(12000, TimeUnit.MILLISECONDS).build()
                        cachedTimeout12s = base.newBuilder().connectTimeout(5000, TimeUnit.MILLISECONDS).readTimeout(12000, TimeUnit.MILLISECONDS).callTimeout(14000, TimeUnit.MILLISECONDS).build()
                        cachedTimeout15s = base.newBuilder().connectTimeout(6000, TimeUnit.MILLISECONDS).readTimeout(15000, TimeUnit.MILLISECONDS).callTimeout(18000, TimeUnit.MILLISECONDS).build()
                        cachedTimeoutClientsBase = base
                    }
                }
            }
            return base
        }

        private fun getOrBuildTimeoutClient(slot: Int): OkHttpClient {
            val base = sharedHttpClient
            if (cachedTimeoutClientsBase !== base) {
                resetTimeoutClientsIfNeeded()
            }
            val pick = when (slot) {
                3 -> cachedTimeout3s
                5 -> cachedTimeout5s
                7 -> cachedTimeout7s
                10 -> cachedTimeout10s
                12 -> cachedTimeout12s
                else -> cachedTimeout15s
            }
            if (pick != null && cachedTimeoutClientsBase === base) return pick
            return synchronized(httpCacheLock) {
                resetTimeoutClientsIfNeeded()
                val resolved = when (slot) {
                    3 -> cachedTimeout3s
                    5 -> cachedTimeout5s
                    7 -> cachedTimeout7s
                    10 -> cachedTimeout10s
                    12 -> cachedTimeout12s
                    else -> cachedTimeout15s
                }
                resolved ?: sharedHttpClient
            }
        }

        private val clientTimeout3s get() = getOrBuildTimeoutClient(3)
        private val clientTimeout5s get() = getOrBuildTimeoutClient(5)
        private val clientTimeout7s get() = getOrBuildTimeoutClient(7)
        private val clientTimeout10s get() = getOrBuildTimeoutClient(10)
        private val clientTimeout12s get() = getOrBuildTimeoutClient(12)
        private val clientTimeout15s get() = getOrBuildTimeoutClient(15)

        private val proxyPreferredStremioHosts = ConcurrentHashMap.newKeySet<String>()
        private val sharedImdbCache = ConcurrentHashMap<String, String>()
        private val sharedKitsuCache = ConcurrentHashMap<String, String>()
        private val sharedAnimeAltTitlesCache = ConcurrentHashMap<String, List<String>>()
        private val sharedHostCooldownUntilMs = ConcurrentHashMap<String, Long>()
        private val sharedHostTimeoutStreak = ConcurrentHashMap<String, Int>()
        private val sharedLogoCache = ConcurrentHashMap<String, List<String>>()
        private val sharedStremioBodyCache = ConcurrentHashMap<String, Pair<Long, String>>()
        private const val STREMIO_CACHE_TTL_MS = 12 * 60 * 1000L
        private val sharedResolvedStreamsCache = ConcurrentHashMap<String, Pair<Long, StreamResolutionResult>>()
        private const val RESOLVED_STREAMS_FRESH_TTL_MS = 10 * 60 * 1000L
        private const val RESOLVED_STREAMS_STALE_TTL_MS = 45 * 60 * 1000L
        private val cncVerseRequestMutex = Mutex()
        @Volatile
        private var cncVerseCooldownUntilMs: Long = 0L
        @Volatile
        private var cncVerseLastCallAtMs: Long = 0L

        private const val LIVE_CHANNELS_CACHE_TTL_MS = 2 * 60 * 1000L
        private const val LIVE_EVENTS_CACHE_TTL_MS = 90 * 1000L

        @Volatile
        private var sharedLiveChannelsCache: Pair<Long, List<LiveChannel>>? = null

        private val sharedCatalogMemCache = ConcurrentHashMap<String, List<MediaItem>>()

        @Volatile
        private var backendCircuitDownUntilMs: Long = 0L

        @Volatile
        private var sharedNuvioJsEngine: InbuiltNuvioJsEngine? = null

        @Volatile
        private var sharedTorrentEngine: InbuiltTorrentStreamEngine? = null

        private val engineLock = Any()

        private val sharedCsPluginCache = ConcurrentHashMap<String, Pair<Long, List<CloudStreamPluginMeta>>>()
        private val sharedNuvioPluginDisplayCache = ConcurrentHashMap<String, Pair<Long, List<RepoPluginDisplayItem>>>()
        private val repoAutoUpdateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile
        private var lastCsAutoUpdateMs: Long = 0L

        fun nuvioEngine(): InbuiltNuvioJsEngine {
            sharedNuvioJsEngine?.let { return it }
            return synchronized(engineLock) {
                sharedNuvioJsEngine ?: InbuiltNuvioJsEngine(sharedHttpClient).also { engine ->
                    cachedAppContext?.let { engine.initPersistence(it) }
                    engine.onManifestUpdated = { manifestUrl, _ ->
                        sharedNuvioPluginDisplayCache.remove(manifestUrl)
                    }
                    sharedNuvioJsEngine = engine
                }
            }
        }

        fun refreshAllProviderReposAsync(context: Context, force: Boolean = false) {
            val appCtx = context.applicationContext
            if (cachedAppContext == null) cachedAppContext = appCtx
            val now = System.currentTimeMillis()
            if (!force && lastCsAutoUpdateMs > 0L && now - lastCsAutoUpdateMs < 15L * 60L * 1000L) return
            if (!force) lastCsAutoUpdateMs = now else lastCsAutoUpdateMs = now

            repoAutoUpdateScope.launch {
                if (!force) {
                    // Let first-paint Home catalogs, UI frame rendering, and any immediate user action run uncontested first
                    kotlinx.coroutines.delay(2_400L)
                }
                if (!force && com.ariful.euthopiar.player.StreamingPlaybackCacheManager.isActivePlaybackStreaming) {
                    return@launch
                }
                val prefs = AppPreferences(appCtx)
                fun enabledNuvioUrls(): List<String> {
                    val disabled = prefs.getDisabledProviderIds()
                    val custom = prefs.getCustomProviders().filter { it.kind == ProviderKind.NUVIO }
                    return (DefaultProviders.NUVIO_REPOS + custom)
                        .filter { !disabled.contains(it.id) }
                        .map { it.manifestUrl }
                        .distinct()
                }
                val engine = nuvioEngine()
                engine.checkAndUpdateAllReposAsync(enabledNuvioUrls(), force = force)
                engine.startAutoUpdateLoop { enabledNuvioUrls() }

                runCatching {
                    val disabled = prefs.getDisabledProviderIds()
                    val customCs = prefs.getCustomProviders().filter { it.kind == ProviderKind.CLOUDSTREAM }
                    val enabledCs = (DefaultProviders.CLOUDSTREAM_REPOS + customCs)
                        .filter { !disabled.contains(it.id) }
                    val repoInstance = AvoRepository(prefs)
                    val gate = Semaphore(3)
                    enabledCs.map { repo ->
                        async {
                            if (!force && com.ariful.euthopiar.player.StreamingPlaybackCacheManager.isActivePlaybackStreaming) {
                                return@async
                            }
                            gate.withPermit {
                                runCatching {
                                    repoInstance.fetchCloudStreamPluginsForRepo(repo, forceRefresh = force)
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
        }

        fun torrentEngine(context: Context): InbuiltTorrentStreamEngine {
            sharedTorrentEngine?.let { return it }
            return synchronized(engineLock) {
                sharedTorrentEngine ?: InbuiltTorrentStreamEngine(context.applicationContext).also {
                    sharedTorrentEngine = it
                }
            }
        }

        fun peekTorrentEngine(): InbuiltTorrentStreamEngine? = sharedTorrentEngine

        fun shutdownTorrentEngine() {
            synchronized(engineLock) {
                runCatching { sharedTorrentEngine?.shutdown() }
                sharedTorrentEngine = null
            }
        }

        @Volatile
        private var sharedPlayFyEventsCache: Pair<Long, List<LiveEventItem>>? = null

        @Volatile
        var cachedMergedLiveEvents: List<LiveEventItem> = emptyList()

        @Volatile
        private var cricfyDirectBlocked: Boolean = false

        private val sharedCricfyM3uCache = ConcurrentHashMap<String, Pair<Long, List<LiveChannel>>>()
        private val cricfyEmptyGenreUntilMs = ConcurrentHashMap<String, Long>()
        private val sharedPlayFyCategoryLogos = ConcurrentHashMap<String, String>()
        private val sharedPlayFyCategoriesOrdered = mutableListOf<PlayFyCategoryMeta>()

        private data class PlayFyDirectConfig(
            val baseUrl: String,
            val lora: String,
            val fetchedAtMs: Long
        )
        private const val PLAYFY_RC_URL = "https://firebaseremoteconfig.googleapis.com/v1/projects/239487160038/namespaces/firebase:fetch"
        private const val PLAYFY_RC_API_KEY = "AIzaSyDdHIwVAD3XgP5bEwZOcR1QIz7gO5q5EoM"
        private const val PLAYFY_RC_PACKAGE = "com.playfy.tv"
        private const val PLAYFY_RC_CERT = "31CD6939D1BEAE32D1B0EF2D9460B170116A1885"
        private const val PLAYFY_RC_APP_ID = "1:239487160038:android:308875071ce6f0fd48f527"
        private const val PLAYFY_CRYPTO_SALT = "Mc1pOdG+rjLRsO8tlGCxcBFqGIU"
        private const val PLAYFY_DEFAULT_BASE_URL = "https://easypdfmaker.online"
        private val PLAYFY_FALLBACK_KEY = "ouAzyvGQqd5yAi5G".toByteArray(Charsets.UTF_8)
        private val PLAYFY_FALLBACK_IV = "QC4a1NX)XXEHq1bf".toByteArray(Charsets.UTF_8)
        private const val PLAYFY_API_UA = "PLAYFy/1.7 (Android)"
        private val playFyConfigMutex = Mutex()
        @Volatile
        private var sharedPlayFyDirectConfig: PlayFyDirectConfig? = null
        private val sharedPlayFyDirectEventCache = ConcurrentHashMap<String, Pair<Long, List<LiveChannel>>>()

        private val LIVE_ENDED_STATUS_REGEX = Regex(
            "\\b(ended|finished|completed|complete|result|final|full\\s*time|ft|aet|pens|stumps|abandoned|cancelled|canceled|postponed|no\\s*result|match\\s*over|won\\s+by)\\b",
            RegexOption.IGNORE_CASE
        )
        private val M3U_LINE_SPLIT_REGEX = Regex("\\r?\\n")
        private val M3U_PLACEHOLDER_REGEX = Regex("video\\.twimg\\.com/amplify_video/2068980653379764224|/test/segment_", RegexOption.IGNORE_CASE)
        private val M3U_EXP_REGEX = Regex("[?&](?:e|exp|expires)=(\\d{9,11})(?:&|~|$)", RegexOption.IGNORE_CASE)
        private val M3U_UNSUPPORTED_DRM_REGEX = Regex("\\b(widevine|playready|fairplay)\\b", RegexOption.IGNORE_CASE)
        private val M3U_DEAD_TAG_REGEX = Regex("\\[(?:offline|dead)\\]", RegexOption.IGNORE_CASE)
        private val M3U_HLS_HINT_REGEX = Regex("\\.m3u8|player=m3u8|format=m3u8|playlist\\.m3u|\\.smil", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_TVG_LOGO = Regex("tvg-logo\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_GROUP_LOGO = Regex("group-logo\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_GROUP_TITLE = Regex("group-title\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_TVG_LANG = Regex("tvg-language\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_TVG_NAME = Regex("tvg-name\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_KEYID = Regex("keyid\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_DRM_KEYID = Regex("drm-keyid\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_KEY = Regex("key\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        private val M3U_ATTR_DRM_KEY = Regex("drm-key\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)

        fun maxLiveDurationMsForEvent(category: String, matchType: String, title: String): Long {
            val hay = "$category $matchType $title".lowercase(Locale.ROOT)
            return when {
                hay.contains("test match") || Regex("\\b(test|first[- ]class|ranji|sheffield|county championship)\\b").containsMatchIn(hay) ->
                    5L * 24L * 60L * 60_000L
                Regex("\\b(odi|one day|50[- ]over|list a)\\b").containsMatchIn(hay) ->
                    10L * 60L * 60_000L
                Regex("\\b(t10|hundred)\\b").containsMatchIn(hay) ->
                    3L * 60L * 60_000L
                hay.contains("cricket") || Regex("\\b(t20|ipl|bbl|wbbl|psl|cpl|bpl|lpl|sa20|ilt20|mlc|wpl)\\b").containsMatchIn(hay) ->
                    5L * 60L * 60_000L + 30L * 60_000L
                hay.contains("football") || hay.contains("soccer") || Regex("\\b(epl|ucl|la liga|serie a|bundesliga|ligue 1|mls|fifa|uefa|copa)\\b").containsMatchIn(hay) ->
                    3L * 60L * 60_000L
                hay.contains("basketball") || hay.contains("nba") ->
                    3L * 60L * 60_000L + 30L * 60_000L
                hay.contains("combat") || Regex("\\b(wwe|ufc|mma|boxing|nxt|aew)\\b").containsMatchIn(hay) ->
                    5L * 60L * 60_000L + 30L * 60_000L
                hay.contains("motorsport") || Regex("\\b(f1|formula|motogp|nascar)\\b").containsMatchIn(hay) ->
                    4L * 60L * 60_000L + 30L * 60_000L
                else -> 4L * 60L * 60_000L + 30L * 60_000L
            }
        }

        fun resolveEffectiveLiveStatus(
            rawStatus: String,
            statusText: String,
            title: String,
            category: String,
            matchType: String,
            startTimeMs: Long,
            endTimeMs: Long?,
            hasPlayableStreams: Boolean,
            nowMs: Long = System.currentTimeMillis()
        ): String {
            val statusRaw = rawStatus.trim().lowercase(Locale.ROOT)
            val statusHay = "$statusRaw $statusText".trim()
            if (statusRaw == "recent" || statusRaw == "ended" || statusRaw == "completed" || statusRaw == "finished") {
                return "recent"
            }
            if (LIVE_ENDED_STATUS_REGEX.containsMatchIn(statusHay) || LIVE_ENDED_STATUS_REGEX.containsMatchIn(title)) {
                return "recent"
            }
            if (endTimeMs != null && endTimeMs > 0L && nowMs > endTimeMs) {
                return "recent"
            }
            if (startTimeMs > nowMs + 60_000L) {
                return "upcoming"
            }
            if (startTimeMs > 0L && endTimeMs == null) {
                val maxDur = maxLiveDurationMsForEvent(category, matchType, title)
                if (nowMs - startTimeMs > maxDur) {
                    return "recent"
                }
            }
            return if (statusRaw == "live" || (hasPlayableStreams && startTimeMs in 1L..nowMs)) {
                "live"
            } else if (hasPlayableStreams && startTimeMs <= 0L) {
                "live"
            } else {
                "upcoming"
            }
        }

        fun resolveEffectiveLiveStatus(event: LiveEventItem, nowMs: Long = System.currentTimeMillis()): String {
            return resolveEffectiveLiveStatus(
                rawStatus = event.status,
                statusText = event.statusText,
                title = event.title,
                category = event.category,
                matchType = event.matchType,
                startTimeMs = event.startTimeMs,
                endTimeMs = event.endTimeMs,
                hasPlayableStreams = event.hasDedicatedStream || event.channels.isNotEmpty() || !event.streamUrl.isNullOrBlank(),
                nowMs = nowMs
            )
        }

        fun detectLiveFeedLanguage(vararg hints: String?): String {
            val rawJoined = hints.filterNotNull()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString(" | ")
            if (rawJoined.isBlank()) return ""
            val lower = rawJoined.lowercase()

            // Explicit dual / multi audio markers
            if (Regex("\\b(dual\\s*audio|multi\\s*audio|hin\\s*[+/&]\\s*eng|eng\\s*[+/&]\\s*hin|hindi\\s*[+/&]\\s*english)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
                return "Dual Audio"
            }

            // Explicit language / country broadcast tags (check high-signal channel & stream markers first)
            val hasHindi = Regex("\\b(hindi|hin|hnd|hi)\\b|star\\s*sports\\s*(?:1\\s*)?hindi|sports\\s*18\\s*(?:1\\s*)?hindi|willow\\s*hindi|sony\\s*ten\\s*3|aaj\\s*tak|abp\\s*news|zee\\s*news|dd\\s*sports|dd\\s*national|colors\\s*cineplex|sab\\s*tv|star\\s*plus|star\\s*gold|zee\\s*cinema|set\\s*max", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasBengali = Regex("\\b(bengali|bangla|bng|ben|bn)\\b|t\\s*sports|tsports|gtv\\b|gazi\\s*tv|toffee|ayna|akash\\s*go|jagobd|bdix|somoy|jamuna|ekattor|star\\s*jalsha|zee\\s*bangla|colors\\s*bangla|sony\\s*aath|maasranga|deepto|channel\\s*i|rtv|ntv\\s*bd|banglavision", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasUrdu = Regex("\\b(urdu|urd)\\b|ptv\\s*sports|ptv\\s*home|tapmad|a\\s*sports|geo\\s*super|geo\\s*news|ary\\s*news|hum\\s*tv|ten\\s*sports\\s*pk|samaa", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasTamil = Regex("\\b(tamil|tam|ta)\\b|star\\s*sports\\s*(?:1\\s*)?tamil|sun\\s*tv|sun\\s*nxt|vijay\\s*tv|kalaignar|jaya\\s*tv", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasTelugu = Regex("\\b(telugu|tel|te)\\b|star\\s*sports\\s*(?:1\\s*)?telugu|gemini\\s*tv|etv\\s*telugu|star\\s*maa", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasMalayalam = Regex("\\b(malayalam|mal|ml)\\b|asianet|mazhavil|surya\\s*tv", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasKannada = Regex("\\b(kannada|kan|kn)\\b|star\\s*sports\\s*(?:1\\s*)?kannada|star\\s*suvarna|udaya\\s*tv", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasMarathi = Regex("\\b(marathi|mar|mr)\\b|zee\\s*marathi|star\\s*pravah|colors\\s*marathi", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasPunjabi = Regex("\\b(punjabi|pun|pa)\\b|ptc\\s*punjabi", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasArabic = Regex("\\b(arabic|arab|ara|ar)\\b|be\\s*in\\s*sports\\s*(?:ar|arabic|mena|\\d)|ad\\s*sports|abu\\s*dhabi\\s*sports|dubai\\s*sports|alkass|ssc\\s*sport|mbc\\b|al\\s*jazeera\\s*ar", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasSpanish = Regex("\\b(spanish|espanol|espa[nñ]ol|castellano|esp|es|latino|es-mx|es-es)\\b|dazn\\s*(?:es|laliga)|movistar|laliga\\s*tv|tyc\\s*sports|tudn|univision|espn\\s*deportes|fox\\s*deportes|gol\\s*tv", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasPortuguese = Regex("\\b(portuguese|portugu[eê]s|pt|pt-br|brasil|brazil)\\b|sport\\s*tv\\s*\\d|sportv|caze\\s*tv|globo|band\\s*sports|premiere\\s*fc", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasFrench = Regex("\\b(french|fran[cç]ais|fra|fr)\\b|canal\\s*\\+|be\\s*in\\s*sports\\s*fr|rmc\\s*sport|tf1|france\\s*2", RegexOption.IGNORE_CASE).containsMatchIn(lower)
            val hasEnglish = Regex("\\b(english|eng|en|en-us|en-gb)\\b|sky\\s*sports|tnt\\s*sports|bt\\s*sport|fox\\s*sports|fox\\s*cricket|espn\\b|willow\\b|premier\\s*sports|bbc\\b|cnn\\b|nbc\\b|cbs\\b|abc\\b|astro\\s*(?:cricket|super\\s*sport)|super\\s*sport\\s*(?:cricket|premier|variety|grandstand)|hub\\s*premier|optus\\s*sport|stan\\s*sport|usa\\s*network|united\\s*states|\\buk\\b|\\busa\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower)

            return when {
                hasHindi && hasEnglish -> "Dual Audio"
                hasHindi -> "Hindi"
                hasBengali -> "Bengali"
                hasUrdu -> "Urdu"
                hasTamil -> "Tamil"
                hasTelugu -> "Telugu"
                hasMalayalam -> "Malayalam"
                hasKannada -> "Kannada"
                hasMarathi -> "Marathi"
                hasPunjabi -> "Punjabi"
                hasArabic -> "Arabic"
                hasSpanish -> "Spanish"
                hasPortuguese -> "Portuguese"
                hasFrench -> "French"
                hasEnglish -> "English"
                Regex("\\b(fancode|jio\\s*tv|jiohotstar|jio\\s*cinema|tataplay|sonyliv|sony\\s*ten\\s*[125]|india\\s*tv|voot|india|ind)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> "Hindi / English"
                Regex("\\b(bd|bangladesh)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> "Bengali"
                Regex("\\b(pak|pakistan)\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> "Urdu"
                else -> ""
            }
        }

        fun scoreLiveFeedLanguageMatch(
            feedLanguage: String,
            selectedFilter: String,
            preferredCodes: List<String> = emptyList()
        ): Int {
            val langLow = feedLanguage.trim().lowercase()
            if (selectedFilter.isNotBlank() && !selectedFilter.equals("All", true)) {
                val filterLow = selectedFilter.trim().lowercase()
                if (langLow == filterLow) return 400
                if (langLow.contains(filterLow)) return 320
                if (langLow == "dual audio" && (filterLow == "hindi" || filterLow == "english")) return 280
                if (langLow.contains("hindi / english") && (filterLow == "hindi" || filterLow == "english")) return 240
                return 0
            }
            if (langLow.isBlank()) return 0
            preferredCodes.forEachIndexed { idx, code ->
                val target = when (code.lowercase()) {
                    "hi", "hin" -> "hindi"
                    "bn", "ben", "bng" -> "bengali"
                    "en", "eng" -> "english"
                    "ur", "urd" -> "urdu"
                    "ta", "tam" -> "tamil"
                    "te", "tel" -> "telugu"
                    "ar", "ara" -> "arabic"
                    "es", "spa" -> "spanish"
                    "pt", "por" -> "portuguese"
                    "fr", "fra" -> "french"
                    else -> code.lowercase()
                }
                if (langLow.contains(target) || (langLow == "dual audio" && (target == "hindi" || target == "english"))) {
                    return (120 - idx * 25).coerceAtLeast(30)
                }
            }
            return 10
        }

        fun tmdbImageUrl(path: String?, size: String = "w500"): String? {
            val clean = path?.trim().orEmpty()
            if (clean.isBlank()) return null
            if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
            val effectiveSize = if (clean.endsWith(".svg", ignoreCase = true)) "original" else size
            return if (clean.startsWith("/")) {
                "https://image.tmdb.org/t/p/$effectiveSize$clean"
            } else {
                "https://image.tmdb.org/t/p/$effectiveSize/$clean"
            }
        }

        fun tmdbImageProxyUrl(serverBaseUrl: String, directUrl: String): String? {
            if (directUrl.isBlank()) return null
            return directUrl
        }

        fun buildLogoImageCandidates(
            primaryUrls: List<String>,
            imdbId: String? = null,
            serverBaseUrl: String? = null
        ): List<String> {
            val out = linkedSetOf<String>()
            val base = serverBaseUrl?.trim()?.trimEnd('/').orEmpty()
            primaryUrls.forEach { raw ->
                val clean = raw.trim()
                if (clean.isBlank()) return@forEach
                out.add(clean)
                val isTmdb = clean.contains("image.tmdb.org", ignoreCase = true)
                if (isTmdb && base.isNotBlank() && preferTmdbImageProxy) {
                    tmdbImageProxyUrl(base, clean)?.let { out.add(it) }
                }
            }
            imdbId?.trim()?.takeIf { it.startsWith("tt") }?.let { tt ->
                out.add("https://images.metahub.space/logo/large/$tt/img")
                out.add("https://images.metahub.space/logo/medium/$tt/img")
            }
            return out.toList()
        }

        fun tmdbImageCandidates(
            path: String?,
            secondaryPath: String? = null,
            size: String = "w500",
            serverBaseUrl: String? = null
        ): List<String> {
            val candidates = linkedSetOf<String>()
            fun addForPath(rawPath: String?, reqSize: String) {
                val direct = tmdbImageUrl(rawPath, reqSize) ?: return
                candidates.add(direct)
                if (preferTmdbImageProxy && !serverBaseUrl.isNullOrBlank()) {
                    tmdbImageProxyUrl(serverBaseUrl, direct)?.let { candidates.add(it) }
                }
            }
            addForPath(path, size)
            addForPath(secondaryPath, size)
            if (size != "w500" && size != "original") {
                addForPath(path, "w500")
                addForPath(secondaryPath, "w500")
            }
            return candidates.toList()
        }

        private val ANIME_TITLE_HINT_REGEX = Regex(
            "\\b(?:anime|doraemon|shinchan|naruto|boruto|one\\s*piece|bleach|dragon\\s*ball|jujutsu|demon\\s*slayer|kimetsu|attack\\s*on\\s*titan|solo\\s*leveling|chainsaw\\s*man|spy\\s*x\\s*family|death\\s*note)\\b",
            RegexOption.IGNORE_CASE
        )

        fun isLikelyAnimeTarget(genreIds: List<Int>, originalLanguage: String?, title: String): Boolean =
            genreIds.contains(16) ||
                originalLanguage.equals("ja", ignoreCase = true) ||
                ANIME_TITLE_HINT_REGEX.containsMatchIn(title)

        private val disallowedForeignDubRegex = Regex(
            "(?<![a-z0-9])(german|deutsch|french|vostfr|truefrench|spanish|espa[nñ]ol|castellano|latino|italian|portuguese|pt-br|russian|ukrainian|turkish|arabic|indonesian|thai|tamil|telugu|malayalam|kannada|marathi|punjabi)(?![a-z0-9])",
            RegexOption.IGNORE_CASE
        )

        fun isAllowedStreamLanguage(
            source: StreamSource,
            isAnime: Boolean = true,
            originalLanguage: String = ""
        ): Boolean {
            val lang = source.audioLanguage.trim()
            val combined = "$lang ${source.label}".lowercase()
            val origIso = originalLanguage.trim().lowercase()
            val origLangRegex = when (origIso) {
                "ta" -> Regex("(?<![a-z0-9])(tamil|tam)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "te" -> Regex("(?<![a-z0-9])(telugu|tel)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "ml" -> Regex("(?<![a-z0-9])(malayalam|mal)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "kn" -> Regex("(?<![a-z0-9])(kannada|kan)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "mr" -> Regex("(?<![a-z0-9])(marathi|mar)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "pa" -> Regex("(?<![a-z0-9])(punjabi|pun)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "fr" -> Regex("(?<![a-z0-9])(french|fra|fre|vostfr|truefrench)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "de" -> Regex("(?<![a-z0-9])(german|deutsch|deu|ger)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "es" -> Regex("(?<![a-z0-9])(spanish|espa[nñ]ol|castellano|latino|spa)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "it" -> Regex("(?<![a-z0-9])(italian|ita)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "pt" -> Regex("(?<![a-z0-9])(portuguese|pt-br|por)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "ru" -> Regex("(?<![a-z0-9])(russian|rus)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "tr" -> Regex("(?<![a-z0-9])(turkish|tur)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "ar" -> Regex("(?<![a-z0-9])(arabic|ara)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "id" -> Regex("(?<![a-z0-9])(indonesian|ind)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "th" -> Regex("(?<![a-z0-9])(thai|tha)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "ko" -> Regex("(?<![a-z0-9])(korean|kor)(?![a-z0-9])", RegexOption.IGNORE_CASE)
                "ja" -> Regex("(?<![a-z0-9])(japanese|jpn|jap|sub|subbed|esub|esubs)(?![a-z0-9])|🇯🇵", RegexOption.IGNORE_CASE)
                else -> null
            }
            if (origLangRegex != null && origLangRegex.containsMatchIn(combined)) {
                return true
            }
            val hasPrimaryAllowed = Regex(
                "(?<![a-z0-9])(hindi|hin|bengali|bangla|english|eng)(?![a-z0-9])|🇮🇳|🇬🇧|🇺🇸|🇧🇩",
                RegexOption.IGNORE_CASE
            ).containsMatchIn(lang)
            if (hasPrimaryAllowed) return true
            if (Regex("(?<![a-z0-9])(hindi|hin|bengali|bangla)(?![a-z0-9])|🇮🇳", RegexOption.IGNORE_CASE).containsMatchIn(combined)) {
                return true
            }
            if (Regex("(?<![a-z0-9])(english|eng|dual[\\s._-]*audio|multi[\\s._-]*audio)(?![a-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(combined)) {
                val foreignHit = disallowedForeignDubRegex.containsMatchIn(lang)
                if (!foreignHit) return true
            }
            if (isAnime && Regex("(?<![a-z0-9])(japanese|jpn|jap|sub|subbed|esub|esubs)(?![a-z0-9])|🇯🇵", RegexOption.IGNORE_CASE).containsMatchIn(combined)) {
                if (!disallowedForeignDubRegex.containsMatchIn(lang)) return true
            }
            if (disallowedForeignDubRegex.containsMatchIn(lang) ||
                (source.isP2P && disallowedForeignDubRegex.containsMatchIn(source.label))
            ) {
                return false
            }
            return true
        }

        private fun encode(v: String): String =
            URLEncoder.encode(v, StandardCharsets.UTF_8.name())
    }

    private data class HttpTextResult(
        val body: String?,
        val statusCode: Int = 0,
        val retryAfterSec: Int = 0,
        val cancelled: Boolean = false
    )

    private fun isBackendUrl(url: String): Boolean {
        val base = baseUrl().trimEnd('/')
        return base.isNotBlank() && url.startsWith(base, ignoreCase = true)
    }

    private fun shouldSkipBackendUrl(url: String): Boolean {
        if (!isBackendUrl(url)) return false
        if (prefs.isZeroBackendMode()) return true
        return System.currentTimeMillis() < backendCircuitDownUntilMs
    }

    private val unreliableCooldownExemptHosts = setOf(
        "api.themoviedb.org", "image.tmdb.org", "raw.githubusercontent.com",
        "github.com", "v3-cinemeta.strem.io", "api.jikan.moe", "kitsu.io", "anime-kitsu.strem.fun",
        "hd.plavio.site", "hdhub.thevolecitor.qzz.io", "raghav-sources.freedomgamingyt-c35.workers.dev"
    )

    private fun isRetryableIoException(e: IOException): Boolean =
        e is SocketTimeoutException || e is InterruptedIOException || e is SocketException || e is ConnectException

    private fun cacheAnimeAltTitles(cacheKey: String, titles: List<String>) {
        val cleaned = titles.map { it.trim() }
            .filter { candidate ->
                candidate.length >= 2 && candidate.any { ch -> ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' }
            }
            .distinct()
        if (cleaned.isEmpty()) return
        val existing = sharedAnimeAltTitlesCache[cacheKey].orEmpty()
        sharedAnimeAltTitlesCache[cacheKey] = (existing + cleaned).distinct().take(14)
    }

    private fun isLikelyAnimeItem(item: MediaItem): Boolean {
        if (item.genreIds.contains(16) || item.originalLanguage.equals("ja", true)) return true
        return Regex(
            "\\b(?:anime|doraemon|shinchan|naruto|boruto|one\\s*piece|bleach|dragon\\s*ball|jujutsu|demon\\s*slayer|kimetsu|attack\\s*on\\s*titan|solo\\s*leveling|chainsaw\\s*man|spy\\s*x\\s*family|death\\s*note|suzume|your\\s*name|kimi\\s*no\\s*na|spirited\\s*away|haikyuu|boku\\s*no\\s*hero|my\\s*hero\\s*academia|frieren|dandadan|vinland|hunter\\s*x\\s*hunter|fullmetal|steins;?gate|evangelion|ghibli)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(item.title)
    }

    private suspend fun executeHttpTextAttempt(
        clientToUse: OkHttpClient,
        req: Request,
        isBackend: Boolean
    ): Pair<HttpTextResult, Boolean> = suspendCancellableCoroutine { continuation ->
        try {
            val call = clientToUse.newCall(req)
            continuation.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    val wasCanceled = call.isCanceled()
                    if (isBackend && !wasCanceled) {
                        backendCircuitDownUntilMs = System.currentTimeMillis() + 180_000L
                    }
                    val retryable = !wasCanceled && isRetryableIoException(e)
                    if (continuation.isActive) {
                        continuation.resume(HttpTextResult(null, 0, 0, cancelled = wasCanceled) to retryable)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val retryAfter = res.header("Retry-After")?.trim()?.toIntOrNull()?.coerceIn(1, 15) ?: 0
                        val text = if (res.isSuccessful) {
                            try {
                                res.body?.string()
                            } catch (_: Throwable) {
                                null
                            }
                        } else {
                            null
                        }
                        val shouldRetry5xx = res.code in setOf(502, 503, 504)
                        if (continuation.isActive) {
                            continuation.resume(HttpTextResult(text, res.code, retryAfter) to shouldRetry5xx)
                        }
                    }
                }
            })
        } catch (_: Exception) {
            if (continuation.isActive) {
                continuation.resume(HttpTextResult(null, 0, 0) to false)
            }
        }
    }

    private suspend fun getTextWithStatus(
        url: String,
        timeoutReadSec: Long = 22,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpTextResult {
        if (shouldSkipBackendUrl(url)) return HttpTextResult(null, 0, 0)
        val hostLower = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
        val trackCooldown = hostLower.isNotBlank() && hostLower !in unreliableCooldownExemptHosts && !url.startsWith(baseUrl(), true)
        if (trackCooldown) {
            val cooldownUntil = sharedHostCooldownUntilMs[hostLower] ?: 0L
            if (System.currentTimeMillis() < cooldownUntil) {
                return HttpTextResult(null, 0, 0)
            }
        }
        val req = try {
            val isStremioTarget = url.contains("plavio", true) ||
                url.contains("cncverse", true) ||
                url.contains("desitvhub", true) ||
                url.contains("desiflix", true) ||
                url.contains("hdhub", true) ||
                url.contains("torrentio", true) ||
                url.contains("torrentsdb", true) ||
                url.contains("torrentclaw", true) ||
                url.contains("stremio", true) ||
                url.contains("raghav-sources", true) ||
                url.contains("anime-kitsu", true) ||
                url.contains("nyaa.si", true)
            val isCricfyPlaylistTarget = url.contains("alex4528.site", true) ||
                url.contains("/playlist/", true) ||
                url.endsWith(".m3u", true) ||
                url.endsWith(".m3u8", true)
            val ua = when {
                isCricfyPlaylistTarget && !url.startsWith(baseUrl(), true) ->
                    PlayerPlaybackNetworking.CRICFY_M3U_USER_AGENT
                isStremioTarget || !url.startsWith(baseUrl(), true) ->
                    PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT
                else -> "AVOPLAY-Android/1.2 (Linux; Android)"
            }
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/json, text/plain, */*")
                .header("User-Agent", ua)
            if (isStremioTarget && !url.startsWith(baseUrl(), true)) {
                builder.header("Origin", "https://web.stremio.com")
                builder.header("Referer", "https://web.stremio.com/")
            }
            extraHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) builder.header(k, v)
            }
            builder.build()
        } catch (_: Exception) {
            return HttpTextResult(null, 0, 0)
        }
        val isBackend = url.startsWith(baseUrl(), true)
        val customClient = when {
            isBackend -> client.newBuilder()
                .connectTimeout(minOf(timeoutReadSec, 7L).coerceAtLeast(4L), TimeUnit.SECONDS)
                .readTimeout(timeoutReadSec.coerceIn(4L, 24L), TimeUnit.SECONDS)
                .build()
            timeoutReadSec == 22L -> client
            timeoutReadSec <= 3L -> clientTimeout3s
            timeoutReadSec <= 5L -> clientTimeout5s
            timeoutReadSec <= 7L -> clientTimeout7s
            timeoutReadSec <= 10L -> clientTimeout10s
            timeoutReadSec <= 12L -> clientTimeout12s
            timeoutReadSec <= 15L -> clientTimeout15s
            else -> client.newBuilder()
                .connectTimeout(minOf(timeoutReadSec, 9L), TimeUnit.SECONDS)
                .readTimeout(timeoutReadSec, TimeUnit.SECONDS)
                .build()
        }

        val (firstResult, firstRetryable) = executeHttpTextAttempt(customClient, req, isBackend)
        if (firstResult.cancelled) {
            return firstResult
        }
        if (firstResult.statusCode > 0) {
            if (trackCooldown) sharedHostTimeoutStreak.remove(hostLower)
            if (!firstRetryable) return firstResult
        }
        if (firstRetryable && !firstResult.cancelled && !isBackend) {
            kotlinx.coroutines.delay(150L)
            val (retryResult, _) = executeHttpTextAttempt(customClient, req, isBackend)
            if (retryResult.cancelled) return retryResult
            if (retryResult.statusCode > 0) {
                if (trackCooldown) sharedHostTimeoutStreak.remove(hostLower)
                return retryResult
            }
        }
        if (trackCooldown && !firstResult.cancelled && firstResult.statusCode == 0) {
            val streak = (sharedHostTimeoutStreak[hostLower] ?: 0) + 1
            sharedHostTimeoutStreak[hostLower] = streak
            if (streak >= 3) {
                sharedHostCooldownUntilMs[hostLower] = System.currentTimeMillis() + 12_000L
                sharedHostTimeoutStreak[hostLower] = 0
            }
        }
        return firstResult
    }

    private suspend fun getText(url: String, timeoutReadSec: Long = 22): String? =
        getTextWithStatus(url, timeoutReadSec).body

    private suspend fun postJson(url: String, jsonBody: String, timeoutReadSec: Long = 24): String? {
        if (shouldSkipBackendUrl(url)) return null
        val req = try {
            val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
            Request.Builder()
                .url(url)
                .post(body)
                .header("Accept", "application/json")
                .header("User-Agent", "AVOPLAY-Android/1.2 (Linux; Android)")
                .build()
        } catch (_: Exception) {
            return null
        }
        val customClient = if (timeoutReadSec != 28L) {
            client.newBuilder()
                .connectTimeout(minOf(timeoutReadSec, 12L), TimeUnit.SECONDS)
                .readTimeout(timeoutReadSec, TimeUnit.SECONDS)
                .callTimeout(timeoutReadSec + 4L, TimeUnit.SECONDS)
                .build()
        } else {
            client
        }
        val (firstRes, firstRetryable) = executeHttpTextAttempt(customClient, req, isBackend = false)
        if (firstRes.body != null || !firstRetryable) return firstRes.body
        kotlinx.coroutines.delay(150L)
        return executeHttpTextAttempt(customClient, req, isBackend = false).first.body
    }

    private suspend fun getTmdbJson(endpoint: String, params: Map<String, String> = emptyMap()): JSONObject? {
        val cleanEndpoint = if (endpoint.startsWith("/")) endpoint else "/$endpoint"
        val queryParts = params.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }
        val suffix = if (queryParts.isNotBlank()) "&$queryParts" else ""

        val directUrl = "https://api.themoviedb.org/3$cleanEndpoint?api_key=${BuildConfig.TMDB_API_KEY}&language=en-US$suffix"
        val proxyUrl = "${baseUrl()}/api/tmdb$cleanEndpoint?language=en-US$suffix"

        val nowMs = System.currentTimeMillis()
        val zeroBackend = prefs.isZeroBackendMode()
        val directTemporarilyBlocked = !zeroBackend && tmdbApiDirectBlocked && nowMs < tmdbDirectBlockedUntilMs
        if (!directTemporarilyBlocked) {
            // 1. Direct TMDB API on-device (0ms server wake-up, backed by 25 MB OkHttp cache)
            getText(directUrl, 6)?.let { body ->
                try {
                    val parsed = JSONObject(body)
                    tmdbDirectFailCount = 0
                    tmdbApiDirectBlocked = false
                    tmdbDirectBlockedUntilMs = 0L
                    preferTmdbImageProxy = false
                    return parsed
                } catch (_: Exception) {
                }
            }
            if (!zeroBackend) {
                val fails = ++tmdbDirectFailCount
                if (fails >= 3) {
                    // Cooldown 2 minutes instead of permanently locking the session to Render
                    tmdbApiDirectBlocked = true
                    tmdbDirectBlockedUntilMs = nowMs + 120_000L
                    preferTmdbImageProxy = true
                }
            }
        }

        // 2. Fallback via server /api/tmdb proxy ONLY when zero-backend mode is disabled
        if (!prefs.isZeroBackendMode()) {
            getText(proxyUrl, 10)?.let { body ->
                try {
                    return JSONObject(body)
                } catch (_: Exception) {
                }
            }
        }

        // 3. Final direct retry in case server backend is sleeping
        getText(directUrl, 8)?.let { body ->
            try {
                val parsed = JSONObject(body)
                tmdbDirectFailCount = 0
                tmdbApiDirectBlocked = false
                tmdbDirectBlockedUntilMs = 0L
                preferTmdbImageProxy = false
                return parsed
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun parseMediaArray(arr: JSONArray?, forcedType: MediaType? = null): List<MediaItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rawType = o.optString("media_type")
                if (rawType == "person") continue
                val mediaType = forcedType ?: MediaType.from(rawType)
                val id = o.optInt("id")
                if (id <= 0) continue
                val title = o.optString("title").ifBlank { o.optString("name") }.ifBlank { "Untitled" }
                val genres = mutableListOf<Int>()
                o.optJSONArray("genre_ids")?.let { gArr ->
                    for (gIdx in 0 until gArr.length()) {
                        val gid = gArr.optInt(gIdx)
                        if (gid > 0) genres.add(gid)
                    }
                }
                add(
                    MediaItem(
                        id = id,
                        mediaType = mediaType,
                        title = title,
                        overview = o.optString("overview"),
                        posterPath = o.optString("poster_path").takeIf { it.isNotBlank() && it != "null" },
                        backdropPath = o.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" },
                        releaseDate = o.optString("release_date").ifBlank { o.optString("first_air_date") },
                        voteAverage = o.optDouble("vote_average", 0.0),
                        genreIds = genres,
                        originalLanguage = o.optString("original_language", "en")
                    )
                )
            }
        }.distinctBy { "${it.mediaType.value}:${it.id}" }
    }

    // ==================== HOME & ANIME CATALOG (INSTANT CACHE + PROVIDER ROWS) ====================

    fun getCachedCatalogList(cacheKey: String): List<MediaItem> {
        sharedCatalogMemCache[cacheKey]?.takeIf { it.isNotEmpty() }?.let { return it }
        val diskRaw = prefs.readCacheFile("catalog_$cacheKey.json") ?: return emptyList()
        return runCatching {
            val arr = JSONArray(diskRaw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optInt("id")
                    if (id <= 0) continue
                    val genres = mutableListOf<Int>()
                    o.optJSONArray("genreIds")?.let { gArr ->
                        for (g in 0 until gArr.length()) {
                            val gid = gArr.optInt(g)
                            if (gid > 0) genres.add(gid)
                        }
                    }
                    add(
                        MediaItem(
                            id = id,
                            mediaType = MediaType.from(o.optString("mediaType", "movie")),
                            title = o.optString("title", "Untitled"),
                            overview = o.optString("overview"),
                            posterPath = o.optString("posterPath").takeIf { it.isNotBlank() && it != "null" },
                            backdropPath = o.optString("backdropPath").takeIf { it.isNotBlank() && it != "null" },
                            releaseDate = o.optString("releaseDate"),
                            voteAverage = o.optDouble("voteAverage", 0.0),
                            genreIds = genres,
                            originalLanguage = o.optString("originalLanguage", "en")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList()).also { list ->
            if (list.isNotEmpty()) sharedCatalogMemCache[cacheKey] = list
        }
    }

    fun saveCatalogList(cacheKey: String, items: List<MediaItem>) {
        if (items.isEmpty()) return
        sharedCatalogMemCache[cacheKey] = items
        runCatching {
            val arr = JSONArray()
            items.take(24).forEach { m ->
                arr.put(JSONObject().apply {
                    put("id", m.id)
                    put("mediaType", m.mediaType.value)
                    put("title", m.title)
                    put("overview", m.overview)
                    put("posterPath", m.posterPath ?: "")
                    put("backdropPath", m.backdropPath ?: "")
                    put("releaseDate", m.releaseDate)
                    put("voteAverage", m.voteAverage)
                    put("genreIds", JSONArray(m.genreIds))
                    put("originalLanguage", m.originalLanguage)
                })
            }
            prefs.writeCacheFile("catalog_$cacheKey.json", arr.toString())
        }
    }

    fun isCatalogCacheFresh(cacheKey: String, maxAgeMs: Long = 20L * 60L * 1000L): Boolean {
        val age = prefs.getCacheFileAgeMs("catalog_$cacheKey.json")
        return age in 0L..maxAgeMs && getCachedCatalogList(cacheKey).isNotEmpty()
    }

    /**
     * Loads streaming provider catalogs directly from TMDB watch providers (Netflix=8, Prime=119/9,
     * Disney+=337, Apple TV+=350, Max=1899) with zero backend calls and instant cache persistence.
     */
    suspend fun getStreamingProviderCatalog(
        providerId: Int,
        mediaType: MediaType = MediaType.TV,
        region: String = "IN",
        cacheKey: String = "provider_${providerId}_${mediaType.value}"
    ): List<MediaItem> = coroutineScope {
        val path = if (mediaType == MediaType.TV) "/discover/tv" else "/discover/movie"
        val regionalDef = async {
            parseMediaArray(
                getTmdbJson(
                    path,
                    mapOf(
                        "with_watch_providers" to providerId.toString(),
                        "watch_region" to region,
                        "sort_by" to "popularity.desc"
                    )
                )?.optJSONArray("results"),
                mediaType
            )
        }
        val globalDef = if (!region.equals("US", ignoreCase = true)) {
            async {
                parseMediaArray(
                    getTmdbJson(
                        path,
                        mapOf(
                            "with_watch_providers" to providerId.toString(),
                            "watch_region" to "US",
                            "sort_by" to "popularity.desc"
                        )
                    )?.optJSONArray("results"),
                    mediaType
                )
            }
        } else null
        val regional = regionalDef.await()
        val result = if (regional.size >= 8 || globalDef == null) {
            regional
        } else {
            (regional + globalDef.await()).distinctBy { "${it.mediaType.value}:${it.id}" }
        }
        if (result.isNotEmpty()) {
            saveCatalogList(cacheKey, result)
            return@coroutineScope result
        }
        getCachedCatalogList(cacheKey)
    }

    suspend fun getTrendingMovies(): List<MediaItem> {
        val json = getTmdbJson("/trending/movie/week")
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
        if (parsed.isNotEmpty()) {
            saveCatalogList("trending_movies", parsed)
            return parsed
        }
        return getCachedCatalogList("trending_movies").ifEmpty { CuratedCatalog.FALLBACK_MOVIES }
    }

    suspend fun getTrendingToday(): List<MediaItem> {
        val json = getTmdbJson("/trending/all/day")
        val parsed = parseMediaArray(json?.optJSONArray("results"))
        if (parsed.isNotEmpty()) {
            saveCatalogList("trending_today", parsed)
            return parsed
        }
        return getCachedCatalogList("trending_today").ifEmpty { CuratedCatalog.FALLBACK_MOVIES + CuratedCatalog.FALLBACK_SERIES }
    }

    suspend fun getPopularTvSeries(): List<MediaItem> {
        val json = getTmdbJson("/tv/popular")
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.TV)
        if (parsed.isNotEmpty()) {
            saveCatalogList("popular_series", parsed)
            return parsed
        }
        return getCachedCatalogList("popular_series").ifEmpty { CuratedCatalog.FALLBACK_SERIES }
    }

    suspend fun getTopRatedMovies(): List<MediaItem> {
        val json = getTmdbJson("/movie/top_rated")
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
        if (parsed.isNotEmpty()) {
            saveCatalogList("top_rated", parsed)
            return parsed
        }
        return getCachedCatalogList("top_rated").ifEmpty { CuratedCatalog.FALLBACK_MOVIES }
    }

    suspend fun getByGenre(genreId: Int): List<MediaItem> {
        val cacheKey = "genre_$genreId"
        val json = getTmdbJson(
            "/discover/movie",
            mapOf("with_genres" to genreId.toString(), "sort_by" to "popularity.desc")
        )
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
        if (parsed.isNotEmpty()) {
            saveCatalogList(cacheKey, parsed)
            return parsed
        }
        return getCachedCatalogList(cacheKey).ifEmpty { CuratedCatalog.FALLBACK_MOVIES }
    }

    suspend fun getMoviesByLanguage(langCode: String): List<MediaItem> {
        val cacheKey = "lang_$langCode"
        val json = getTmdbJson(
            "/discover/movie",
            mapOf("with_original_language" to langCode, "sort_by" to "popularity.desc")
        )
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
        if (parsed.isNotEmpty()) {
            saveCatalogList(cacheKey, parsed)
            return parsed
        }
        return getCachedCatalogList(cacheKey)
    }

    suspend fun getTrendingAnimeToday(): List<MediaItem> {
        val json = getTmdbJson(
            "/discover/tv",
            mapOf(
                "with_genres" to "16",
                "with_original_language" to "ja",
                "sort_by" to "popularity.desc"
            )
        )
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.TV)
        if (parsed.isNotEmpty()) {
            saveCatalogList("anime_trending", parsed)
            return parsed
        }
        return getCachedCatalogList("anime_trending").ifEmpty { CuratedCatalog.FALLBACK_ANIME }
    }

    suspend fun getTopRatedAnime(): List<MediaItem> {
        val json = getTmdbJson(
            "/discover/tv",
            mapOf(
                "with_genres" to "16",
                "with_original_language" to "ja",
                "sort_by" to "vote_average.desc",
                "vote_count.gte" to "250"
            )
        )
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.TV)
        if (parsed.isNotEmpty()) {
            saveCatalogList("anime_top", parsed)
            return parsed
        }
        return getCachedCatalogList("anime_top").ifEmpty { CuratedCatalog.FALLBACK_ANIME }
    }

    suspend fun getPopularAnimeMovies(): List<MediaItem> {
        val json = getTmdbJson(
            "/discover/movie",
            mapOf(
                "with_genres" to "16",
                "with_original_language" to "ja",
                "sort_by" to "popularity.desc"
            )
        )
        val parsed = parseMediaArray(json?.optJSONArray("results"), MediaType.MOVIE)
        if (parsed.isNotEmpty()) {
            saveCatalogList("anime_movies", parsed)
            return parsed
        }
        return getCachedCatalogList("anime_movies")
    }

    suspend fun getAiringAnime(): List<MediaItem> {
        val json = getTmdbJson("/tv/on_the_air")
        val all = parseMediaArray(json?.optJSONArray("results"), MediaType.TV)
        val filtered = all.filter { it.genreIds.contains(16) || it.originalLanguage == "ja" }
        if (filtered.isNotEmpty()) {
            saveCatalogList("anime_airing", filtered)
            return filtered
        }
        return getCachedCatalogList("anime_airing").ifEmpty {
            CuratedCatalog.FALLBACK_ANIME
        }
    }

    suspend fun getCrunchyrollAnimeSeries(): List<MediaItem> =
        getStreamingProviderCatalog(providerId = 283, mediaType = MediaType.TV, region = "US", cacheKey = "provider_283_tv")

    suspend fun getCrunchyrollAnimeMovies(): List<MediaItem> =
        getStreamingProviderCatalog(providerId = 283, mediaType = MediaType.MOVIE, region = "US", cacheKey = "provider_283_movie")

    suspend fun getAnimeByGenre(genreId: Int): List<MediaItem> {
        val genresParam = if (genreId == 16) "16" else "16,$genreId"
        val json = getTmdbJson(
            "/discover/tv",
            mapOf(
                "with_genres" to genresParam,
                "with_original_language" to "ja",
                "sort_by" to "popularity.desc"
            )
        )
        return parseMediaArray(json?.optJSONArray("results"), MediaType.TV).ifEmpty { CuratedCatalog.FALLBACK_ANIME }
    }

    private fun buildRankedTmdbLogoUrls(
        logos: JSONArray?,
        originalLanguage: String = "en"
    ): List<String> {
        if (logos == null || logos.length() == 0) return emptyList()
        val origLang = originalLanguage.trim().lowercase()
        val scored = mutableListOf<Pair<Int, String>>()
        for (i in 0 until logos.length()) {
            val logo = logos.optJSONObject(i) ?: continue
            val filePath = logo.optString("file_path").trim()
            if (filePath.isBlank() || filePath == "null") continue
            val iso = logo.optString("iso_639_1").trim().lowercase()
            val isSvg = filePath.endsWith(".svg", ignoreCase = true)
            val aspect = logo.optDouble("aspect_ratio", 1.0)
            val voteAvg = logo.optDouble("vote_average", 0.0)
            val langScore = when {
                iso == "en" -> 1000
                iso.isBlank() || iso == "null" -> 800
                origLang.isNotBlank() && iso == origLang -> 720
                else -> 150
            }
            val formatScore = if (!isSvg) 300 else 80
            val aspectScore = if (aspect >= 1.35) 50 else 0
            val voteScore = (voteAvg * 8.0).toInt().coerceIn(0, 80)
            val url = tmdbImageUrl(filePath, if (isSvg) "original" else "w500") ?: continue
            scored.add((langScore + formatScore + aspectScore + voteScore) to url)
        }
        return scored
            .sortedByDescending { it.first }
            .map { it.second }
            .distinct()
            .take(5)
    }

    fun getCachedMediaLogoUrls(id: Int, mediaType: MediaType, imdbId: String? = null): List<String> {
        val cacheKey = "${mediaType.value}:$id"
        val cached = sharedLogoCache[cacheKey].orEmpty()
        val resolvedImdb = imdbId?.takeIf { it.startsWith("tt") } ?: sharedImdbCache[cacheKey]
        return buildLogoImageCandidates(cached, resolvedImdb, baseUrl())
    }

    suspend fun getMediaLogoUrls(
        id: Int,
        mediaType: MediaType,
        imdbId: String? = null,
        originalLanguage: String = "en"
    ): List<String> {
        val cacheKey = "${mediaType.value}:$id"
        val existing = sharedLogoCache[cacheKey]
        var activeImdb = imdbId?.takeIf { it.startsWith("tt") } ?: sharedImdbCache[cacheKey]
        if (!existing.isNullOrEmpty()) {
            return buildLogoImageCandidates(existing, activeImdb, baseUrl())
        }

        val json = getTmdbJson(
            "/${mediaType.value}/$id/images",
            mapOf("include_image_language" to "en,hi,bn,ja,null")
        )
        val rankedTmdb = buildRankedTmdbLogoUrls(json?.optJSONArray("logos"), originalLanguage)

        if (activeImdb == null && rankedTmdb.isEmpty()) {
            val extJson = getTmdbJson("/${mediaType.value}/$id/external_ids")
            val fetchedImdb = extJson?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
            if (!fetchedImdb.isNullOrBlank()) {
                activeImdb = fetchedImdb
                sharedImdbCache[cacheKey] = fetchedImdb
                imdbCache[cacheKey] = fetchedImdb
            }
        }

        if (rankedTmdb.isNotEmpty()) {
            sharedLogoCache[cacheKey] = rankedTmdb
        }
        return buildLogoImageCandidates(rankedTmdb, activeImdb, baseUrl())
    }

    suspend fun getMediaLogoUrl(id: Int, mediaType: MediaType, imdbId: String? = null): String? =
        getMediaLogoUrls(id, mediaType, imdbId).firstOrNull()

    // ==================== DETAILS & SEASONS ====================

    suspend fun getMediaDetails(id: Int, mediaType: MediaType, seed: MediaItem? = null): MediaDetails? {
        val json = getTmdbJson(
            "/${mediaType.value}/$id",
            mapOf(
                "append_to_response" to "credits,similar,images,external_ids,alternative_titles",
                "include_image_language" to "en,hi,bn,ja,null"
            )
        )
        if (json == null) {
            return seed?.let { MediaDetails(item = it) }
        }

        val genres = mutableListOf<Genre>()
        json.optJSONArray("genres")?.let { gArr ->
            for (i in 0 until gArr.length()) {
                val g = gArr.optJSONObject(i) ?: continue
                genres.add(Genre(g.optInt("id"), g.optString("name")))
            }
        }

        val cacheKey = "${mediaType.value}:$id"
        val altTitleCandidates = buildList {
            json.optString("original_title").takeIf { it.isNotBlank() }?.let { add(it) }
            json.optString("original_name").takeIf { it.isNotBlank() }?.let { add(it) }
            val altObj = json.optJSONObject("alternative_titles")
            val altArr = altObj?.optJSONArray("titles") ?: altObj?.optJSONArray("results")
            if (altArr != null) {
                for (i in 0 until altArr.length()) {
                    val altEntry = altArr.optJSONObject(i) ?: continue
                    val iso = altEntry.optString("iso_3166_1")
                    if (iso.isBlank() || iso in setOf("US", "GB", "JP", "IN")) {
                        altEntry.optString("title").takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
        }
        cacheAnimeAltTitles(cacheKey, altTitleCandidates)

        val imdbId = json.optJSONObject("external_ids")?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
            ?: seed?.imdbId
        if (!imdbId.isNullOrBlank()) {
            imdbCache[cacheKey] = imdbId
            sharedImdbCache[cacheKey] = imdbId
        }

        val cast = mutableListOf<CastMember>()
        json.optJSONObject("credits")?.optJSONArray("cast")?.let { cArr ->
            for (i in 0 until minOf(18, cArr.length())) {
                val c = cArr.optJSONObject(i) ?: continue
                cast.add(
                    CastMember(
                        id = c.optInt("id"),
                        name = c.optString("name"),
                        character = c.optString("character"),
                        profilePath = c.optString("profile_path").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
            }
        }

        val similar = parseMediaArray(json.optJSONObject("similar")?.optJSONArray("results"), mediaType)

        val seasons = mutableListOf<SeasonSummary>()
        json.optJSONArray("seasons")?.let { sArr ->
            for (i in 0 until sArr.length()) {
                val s = sArr.optJSONObject(i) ?: continue
                val sNum = s.optInt("season_number")
                if (sNum <= 0) continue
                seasons.add(
                    SeasonSummary(
                        id = s.optInt("id", sNum),
                        seasonNumber = sNum,
                        name = s.optString("name").ifBlank { "Season $sNum" },
                        episodeCount = s.optInt("episode_count"),
                        posterPath = s.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
            }
        }

        val origLang = json.optString("original_language", seed?.originalLanguage ?: "en")
        val rankedTmdbLogos = buildRankedTmdbLogoUrls(
            json.optJSONObject("images")?.optJSONArray("logos"),
            origLang
        )
        if (rankedTmdbLogos.isNotEmpty()) {
            sharedLogoCache["${mediaType.value}:$id"] = rankedTmdbLogos
        }
        val logoUrl: String? = rankedTmdbLogos.firstOrNull()
            ?: sharedLogoCache["${mediaType.value}:$id"]?.firstOrNull()
            ?: imdbId?.takeIf { it.startsWith("tt") }?.let { "https://images.metahub.space/logo/large/$it/img" }

        val epRun = json.optJSONArray("episode_run_time")?.optInt(0)
        val runtime = json.optInt("runtime").takeIf { it > 0 } ?: epRun?.takeIf { it > 0 }

        val title = json.optString("title").ifBlank { json.optString("name") }.ifBlank { seed?.title ?: "Untitled" }
        val item = MediaItem(
            id = json.optInt("id", id),
            mediaType = mediaType,
            title = title,
            overview = json.optString("overview").ifBlank { seed?.overview.orEmpty() },
            posterPath = json.optString("poster_path").takeIf { it.isNotBlank() && it != "null" } ?: seed?.posterPath,
            backdropPath = json.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" } ?: seed?.backdropPath,
            releaseDate = json.optString("release_date").ifBlank { json.optString("first_air_date") }.ifBlank { seed?.releaseDate.orEmpty() },
            voteAverage = json.optDouble("vote_average", seed?.voteAverage ?: 0.0),
            genreIds = genres.map { it.id },
            originalLanguage = json.optString("original_language", seed?.originalLanguage ?: "en"),
            imdbId = imdbId
        )

        return MediaDetails(
            item = item,
            runtime = runtime,
            tagline = json.optString("tagline").takeIf { it.isNotBlank() },
            status = json.optString("status").takeIf { it.isNotBlank() },
            logoUrl = logoUrl,
            genres = genres,
            cast = cast,
            similar = similar,
            seasons = seasons
        )
    }

    suspend fun getSeasonDetails(tvId: Int, seasonNumber: Int): SeasonDetails {
        val json = getTmdbJson("/tv/$tvId/season/$seasonNumber")
        val epArr = json?.optJSONArray("episodes")
        val episodes = buildList {
            if (epArr != null) {
                for (i in 0 until epArr.length()) {
                    val e = epArr.optJSONObject(i) ?: continue
                    add(
                        Episode(
                            id = e.optInt("id"),
                            episodeNumber = e.optInt("episode_number", i + 1),
                            seasonNumber = e.optInt("season_number", seasonNumber),
                            name = e.optString("name").ifBlank { "Episode ${i + 1}" },
                            overview = e.optString("overview"),
                            stillPath = e.optString("still_path").takeIf { it.isNotBlank() && it != "null" },
                            airDate = e.optString("air_date"),
                            runtime = e.optInt("runtime").takeIf { it > 0 }
                        )
                    )
                }
            }
        }
        return SeasonDetails(
            seasonNumber = seasonNumber,
            name = json?.optString("name")?.ifBlank { "Season $seasonNumber" } ?: "Season $seasonNumber",
            episodes = episodes
        )
    }

    // ==================== SEARCH & DISCOVER ====================

    private fun shouldIncludeAdultSearchObject(o: JSONObject): Boolean {
        if (!o.optBoolean("adult", false)) return true
        val titleText = "${o.optString("title").ifBlank { o.optString("name") }} ${o.optString("original_title").ifBlank { o.optString("original_name") }}".trim()
        val gArr = o.optJSONArray("genre_ids")
        var isAnimeGenre = false
        if (gArr != null) {
            for (i in 0 until gArr.length()) {
                if (gArr.optInt(i) == 16) {
                    isAnimeGenre = true
                    break
                }
            }
        }
        val votes = o.optInt("vote_count", 0)
        val popularity = o.optDouble("popularity", 0.0)
        val origLang = o.optString("original_language", "")
        val spamRegex = Regex(
            "\\b(?:creampie|porno|xxx|brazzers|bangbros|onlyfans|naughty\\s*america|jav|gangbang|blowjob|anal\\s*sex|fuckfest|sex\\s*tape)\\b",
            RegexOption.IGNORE_CASE
        )
        if (spamRegex.containsMatchIn(titleText) && !isAnimeGenre) return false
        if (isAnimeGenre) return votes >= 1 || popularity >= 0.5 || origLang.equals("ja", true)
        return votes >= 3
    }

    suspend fun searchMulti(query: String): List<MediaItem> = coroutineScope {
        val clean = query.trim()
        if (clean.isBlank()) return@coroutineScope emptyList()

        var baseTitle = clean
        var extractedYear: String? = null
        Regex("^(.+?)\\s*\\(((?:19|20)\\d{2})\\)\\s*$").find(clean)?.let { m ->
            if (m.groupValues[1].trim().isNotBlank()) {
                baseTitle = m.groupValues[1].trim()
                extractedYear = m.groupValues[2]
            }
        } ?: Regex("^(.+?)\\s+((?:19|20)\\d{2})$").find(clean)?.let { m ->
            if (m.groupValues[1].trim().length >= 2) {
                baseTitle = m.groupValues[1].trim()
                extractedYear = m.groupValues[2]
            }
        }

        val movieParamsP1 = mutableMapOf("query" to baseTitle, "include_adult" to "true", "page" to "1")
        extractedYear?.let { movieParamsP1["year"] = it }
        val tvParamsP1 = mutableMapOf("query" to baseTitle, "include_adult" to "true", "page" to "1")
        extractedYear?.let { tvParamsP1["first_air_date_year"] = it }

        val multiDef = async { getTmdbJson("/search/multi", mapOf("query" to baseTitle, "include_adult" to "true")) }
        val movieP1Def = async { getTmdbJson("/search/movie", movieParamsP1) }
        val movieInDef = async { getTmdbJson("/search/movie", movieParamsP1 + ("region" to "IN")) }
        val movieP2Def = async {
            if (extractedYear == null) getTmdbJson("/search/movie", mapOf("query" to baseTitle, "include_adult" to "true", "page" to "2")) else null
        }
        val tvP1Def = async { getTmdbJson("/search/tv", tvParamsP1) }
        val tvP2Def = async {
            if (extractedYear == null) getTmdbJson("/search/tv", mapOf("query" to baseTitle, "include_adult" to "true", "page" to "2")) else null
        }

        val multiJson = multiDef.await()
        val movieP1 = movieP1Def.await()
        val movieIn = movieInDef.await()
        val movieP2 = movieP2Def.await()
        val tvP1 = tvP1Def.await()
        val tvP2 = tvP2Def.await()

        val popularityMap = mutableMapOf<String, Double>()
        val deduped = linkedMapOf<String, MediaItem>()

        fun ingestArray(arr: JSONArray?, forcedType: MediaType? = null) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (!shouldIncludeAdultSearchObject(o)) continue
                val single = parseMediaArray(JSONArray().put(o), forcedType).firstOrNull() ?: continue
                val key = "${single.mediaType.value}:${single.id}"
                if (!deduped.containsKey(key)) {
                    deduped[key] = single
                    popularityMap[key] = o.optDouble("popularity", 0.0)
                }
            }
        }

        ingestArray(multiJson?.optJSONArray("results"), null)
        ingestArray(movieP1?.optJSONArray("results"), MediaType.MOVIE)
        ingestArray(movieIn?.optJSONArray("results"), MediaType.MOVIE)
        ingestArray(movieP2?.optJSONArray("results"), MediaType.MOVIE)
        ingestArray(tvP1?.optJSONArray("results"), MediaType.TV)
        ingestArray(tvP2?.optJSONArray("results"), MediaType.TV)

        val normQuery = baseTitle.lowercase().replace(Regex("[^a-z0-9]"), "")
        val hasExactMatch = normQuery.length >= 2 && deduped.values.any {
            it.title.lowercase().replace(Regex("[^a-z0-9]"), "") == normQuery
        }

        // Alias lookup via Kitsu & Jikan when TMDB search yields sparse hits or no exact title match
        if (deduped.size < 4 || !hasExactMatch) {
            val kitsuDef = async {
                getText("https://kitsu.io/api/edge/anime?filter[text]=${encode(baseTitle)}&page[limit]=3", 4)
            }
            val jikanDef = async {
                getText("https://api.jikan.moe/v4/anime?q=${encode(baseTitle)}&limit=3", 4)
            }
            val aliasCandidates = linkedSetOf<String>()
            kitsuDef.await()?.let { body ->
                runCatching {
                    val data = JSONObject(body).optJSONArray("data")
                    if (data != null) {
                        for (i in 0 until data.length()) {
                            val attrs = data.optJSONObject(i)?.optJSONObject("attributes") ?: continue
                            val titlesObj = attrs.optJSONObject("titles")
                            listOf(
                                titlesObj?.optString("en").orEmpty(),
                                attrs.optString("canonicalTitle"),
                                titlesObj?.optString("en_jp").orEmpty()
                            ).forEach { candidate ->
                                val t = candidate.trim()
                                if (t.length >= 2 && t.lowercase().replace(Regex("[^a-z0-9]"), "") != normQuery && t.all { it.code < 128 }) {
                                    aliasCandidates.add(t)
                                }
                            }
                        }
                    }
                }
            }
            jikanDef.await()?.let { body ->
                runCatching {
                    val data = JSONObject(body).optJSONArray("data")
                    if (data != null) {
                        for (i in 0 until data.length()) {
                            val d = data.optJSONObject(i) ?: continue
                            listOf(d.optString("title_english"), d.optString("title")).forEach { candidate ->
                                val t = candidate.trim()
                                if (t.length >= 2 && t.lowercase().replace(Regex("[^a-z0-9]"), "") != normQuery && t.all { it.code < 128 }) {
                                    aliasCandidates.add(t)
                                }
                            }
                        }
                    }
                }
            }

            aliasCandidates.take(3).map { alias ->
                async {
                    val aTv = getTmdbJson("/search/tv", mapOf("query" to alias, "include_adult" to "true", "page" to "1"))
                    val aMov = getTmdbJson("/search/movie", mapOf("query" to alias, "include_adult" to "true", "page" to "1"))
                    aTv to aMov
                }
            }.awaitAll().forEach { (aTv, aMov) ->
                ingestArray(aTv?.optJSONArray("results"), MediaType.TV)
                ingestArray(aMov?.optJSONArray("results"), MediaType.MOVIE)
            }
        }

        if (deduped.isNotEmpty()) {
            val indianLangs = setOf("hi", "te", "ta", "ml", "kn", "bn", "mr", "pa")
            val targetYearNum = extractedYear?.toIntOrNull()
            fun scoreSearchItem(item: MediaItem): Double {
                var score = 0.0
                val normTitle = item.title.lowercase().replace(Regex("[^a-z0-9]"), "")
                if (normTitle == normQuery) score += 500.0
                else if (normQuery.isNotBlank() && normTitle.startsWith(normQuery)) score += 200.0
                else if (normQuery.isNotBlank() && normTitle.contains(normQuery)) score += 80.0

                val itemYear = item.releaseDate.take(4).toIntOrNull()
                if (targetYearNum != null && itemYear != null) {
                    if (itemYear == targetYearNum) score += 800.0
                    else if (kotlin.math.abs(itemYear - targetYearNum) <= 1) score += 250.0
                }
                val origLang = item.originalLanguage.lowercase()
                if (origLang in indianLangs && (normTitle == normQuery || (normQuery.isNotBlank() && normTitle.contains(normQuery)))) {
                    score += 180.0
                }
                if ((item.genreIds.contains(16) || origLang == "ja") && (normTitle == normQuery || (normQuery.isNotBlank() && normTitle.startsWith(normQuery)))) {
                    score += 90.0
                }
                val pop = popularityMap["${item.mediaType.value}:${item.id}"] ?: 0.0
                score += minOf(180.0, kotlin.math.ln(1.0 + pop.coerceAtLeast(0.0)) * 32.0)
                if (!item.posterPath.isNullOrBlank()) score += 35.0
                return score
            }
            return@coroutineScope deduped.values.sortedByDescending { scoreSearchItem(it) }
        }

        val allFallback = CuratedCatalog.FALLBACK_MOVIES + CuratedCatalog.FALLBACK_SERIES + CuratedCatalog.FALLBACK_ANIME
        allFallback.filter { it.title.contains(clean, ignoreCase = true) }
    }

    suspend fun discoverByFilters(typeFilter: String, genreId: Int?, year: String?): List<MediaItem> {
        val endpoint = if (typeFilter == "tv") "/discover/tv" else "/discover/movie"
        val params = mutableMapOf("sort_by" to "popularity.desc")
        if (genreId != null) params["with_genres"] = genreId.toString()
        if (!year.isNullOrBlank()) {
            when (year) {
                "2010s" -> {
                    params[if (typeFilter == "tv") "first_air_date.gte" else "primary_release_date.gte"] = "2010-01-01"
                    params[if (typeFilter == "tv") "first_air_date.lte" else "primary_release_date.lte"] = "2019-12-31"
                }
                "2000s" -> {
                    params[if (typeFilter == "tv") "first_air_date.gte" else "primary_release_date.gte"] = "2000-01-01"
                    params[if (typeFilter == "tv") "first_air_date.lte" else "primary_release_date.lte"] = "2009-12-31"
                }
                "Classic" -> {
                    params[if (typeFilter == "tv") "first_air_date.lte" else "primary_release_date.lte"] = "1999-12-31"
                }
                else -> {
                    params[if (typeFilter == "tv") "first_air_date_year" else "primary_release_year"] = year
                }
            }
        }
        val json = getTmdbJson(endpoint, params)
        return parseMediaArray(
            json?.optJSONArray("results"),
            if (typeFilter == "tv") MediaType.TV else MediaType.MOVIE
        )
    }

    // ==================== STREAM RESOLUTION (ALL NUVIO REPOS + STREMIO + P2P + ARCHIVE) ====================

    private fun toBase64Url(text: String): String = Base64.encodeToString(
        text.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )

    private fun wrapStreamProxyIfNeeded(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        forceRemux: Boolean = false,
        isHevc: Boolean = false,
        preferredAudioLang: String? = null
    ): String {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return ""
        // Zero-backend standalone mode: Native ExoPlayer/OkHttp plays MP4, MKV, WebM, HLS, DASH, and Pixeldrain directly.
        return clean
    }

    private fun normalizeInfoHashToHex(raw: String): String {
        val clean = raw.trim().lowercase()
        if (Regex("^[a-f0-9]{40}$").matches(clean)) return clean
        if (Regex("^[a-z2-7]{32}$").matches(clean)) {
            val alphabet = "abcdefghijklmnopqrstuvwxyz234567"
            var buffer = 0
            var bitsLeft = 0
            val out = mutableListOf<Int>()
            for (ch in clean) {
                val v = alphabet.indexOf(ch)
                if (v < 0) return ""
                buffer = (buffer shl 5) or v
                bitsLeft += 5
                if (bitsLeft >= 8) {
                    out.add((buffer ushr (bitsLeft - 8)) and 0xFF)
                    bitsLeft -= 8
                }
            }
            if (out.size >= 20) {
                return out.take(20).joinToString("") { "%02x".format(it) }
            }
        }
        return ""
    }

    private fun extractTrackersFromStream(s: JSONObject, rawMagnetOrUrl: String): List<String> {
        val trackers = linkedSetOf<String>()
        s.optJSONArray("sources")?.let { arr ->
            for (i in 0 until arr.length()) {
                val entry = arr.optString(i).trim()
                val stripped = entry.removePrefix("tracker:").trim()
                if (stripped.startsWith("udp://", true) || stripped.startsWith("http", true)) {
                    trackers.add(stripped)
                }
            }
        }
        Regex("[?&]tr=([^&]+)").findAll(rawMagnetOrUrl).forEach { m ->
            try {
                val decoded = java.net.URLDecoder.decode(m.groupValues[1], "UTF-8").trim()
                if (decoded.startsWith("udp://", true) || decoded.startsWith("http", true)) {
                    trackers.add(decoded)
                }
            } catch (_: Exception) {
            }
        }
        return trackers.take(8)
    }

    private fun detectAudioLanguageLabel(text: String, providerName: String = ""): String {
        val primary = text.trim()
        val tags = mutableListOf<String>()
        if (Regex("(?<![a-z0-9])(hindi|hin|bolly|bollywood|hindustani)(?![a-z0-9])|\\[hi\\]|\\(hi\\)|(?<![a-z0-9])hi[\\s._+-]+(?:eng|en|dub|audio)(?![a-z0-9])|(?<![a-z0-9])(?:eng|en)[\\s._+-]+hi(?![a-z0-9])|hin[\\s._+-]+eng|eng[\\s._+-]+hin", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Hindi")
        if (Regex("(?<![a-z0-9])(bengali|bangla|ben|bn|bdix)(?![a-z0-9])|🇧🇩", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Bengali")
        if (Regex("(?<![a-z0-9])(english|eng)(?![a-z0-9])|🇬🇧|🇺🇸", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("English")
        if (Regex("(?<![a-z0-9])(tamil|tam)(?![a-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Tamil")
        if (Regex("(?<![a-z0-9])(telugu|tel)(?![a-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Telugu")
        if (Regex("(?<![a-z0-9])(malayalam|mal)(?![a-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Malayalam")
        if (Regex("(?<![a-z0-9])(kannada|kan)(?![a-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Kannada")
        if (Regex("(?<![a-z0-9])(punjabi|marathi|gujarati)(?![a-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Regional")
        if (Regex("(?<![a-z0-9])(japanese|jpn|jap)(?![a-z0-9])|🇯🇵", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Japanese")
        if (Regex("(?<![a-z0-9])(korean|kor)(?![a-z0-9])|🇰🇷", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Korean")
        if (Regex("(?<![a-z0-9])(french|vostfr|truefrench)(?![a-z0-9])|🇫🇷", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("French")
        if (Regex("(?<![a-z0-9])(spanish|castellano|latino)(?![a-z0-9])|🇪🇸", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Spanish")
        if (Regex("(?<![a-z0-9])(italian|ita)(?![a-z0-9])|🇮🇹", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Italian")
        if (Regex("(?<![a-z0-9])(portuguese|pt-br)(?![a-z0-9])|🇧🇷|🇵🇹", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Portuguese")
        if (Regex("(?<![a-z0-9])(german|deutsch)(?![a-z0-9])|🇩🇪", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("German")
        if (Regex("(?<![a-z0-9])(russian|ukrainian)(?![a-z0-9])|🇷🇺|🇺🇦", RegexOption.IGNORE_CASE).containsMatchIn(primary)) tags.add("Russian")
        if (tags.isEmpty() && primary.contains("🇮🇳")) tags.add("Hindi")

        val preferredTagOrder = listOf("Hindi", "Bengali", "English", "Japanese")
        val sortedTags = tags.sortedBy { t ->
            val idx = preferredTagOrder.indexOf(t)
            if (idx >= 0) idx else preferredTagOrder.size
        }
        val hasDualOrMultiHint = Regex("(?<![a-z0-9])(dual[\\s._-]*audio|multi[\\s._-]*audio|dual|multi)(?![a-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(primary)
        if (sortedTags.size >= 2) return sortedTags.take(2).joinToString(" / ")
        if (sortedTags.size == 1) {
            if (hasDualOrMultiHint) return "Dual Audio (${sortedTags.first()})"
            return sortedTags.first()
        }
        if (hasDualOrMultiHint) {
            return "Dual Audio"
        }
        return "Original"
    }

    private data class EpisodeMappingInfo(
        val imdbId: String? = null,
        val absoluteEpisode: Int? = null,
        val altSeason: Int? = null,
        val altEpisode: Int? = null,
        val kitsuId: String? = null
    )

    private suspend fun resolveEpisodeMapping(
        item: MediaItem,
        imdbId: String?,
        season: Int,
        episode: Int
    ): EpisodeMappingInfo = coroutineScope {
        if (item.mediaType != MediaType.TV) return@coroutineScope EpisodeMappingInfo(imdbId = imdbId)

        // Zero-backend direct TMDB mapping first (cached by 25 MB OkHttp cache)
        val directResult = runCatching {
            val showDeferred = async { getTmdbJson("/tv/${item.id}", mapOf("append_to_response" to "external_ids")) }
            val showJson = showDeferred.await()
            if (showJson != null) {
                val resolvedImdb = imdbId?.takeIf { it.startsWith("tt") }
                    ?: showJson.optJSONObject("external_ids")?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
                var absEp = episode
                val seasonsArr = showJson.optJSONArray("seasons")
                if (seasonsArr != null) {
                    var priorCount = 0
                    for (i in 0 until seasonsArr.length()) {
                        val sObj = seasonsArr.optJSONObject(i) ?: continue
                        val sNum = sObj.optInt("season_number", 0)
                        if (sNum in 1 until season) {
                            priorCount += sObj.optInt("episode_count", 0).coerceAtLeast(0)
                        }
                    }
                    if (priorCount > 0) absEp = priorCount + episode
                }
                EpisodeMappingInfo(resolvedImdb, absEp.takeIf { it > 0 }, null, null)
            } else null
        }.getOrNull()

        if (directResult != null) return@coroutineScope directResult

        // Fallback via server /api/episode-mapping only when direct TMDB didn't respond
        val imdbPart = imdbId?.takeIf { it.startsWith("tt") }?.let { "&imdbId=${encode(it)}" }.orEmpty()
        val url = "${baseUrl()}/api/episode-mapping?tmdbId=${item.id}&season=$season&episode=$episode$imdbPart"
        val body = getText(url, 6) ?: return@coroutineScope EpisodeMappingInfo(imdbId = imdbId)
        try {
            val json = JSONObject(body)
            val resolvedImdb = json.optString("imdbId").takeIf { it.startsWith("tt") } ?: imdbId
            val absEp = json.optInt("absoluteEpisode", 0).takeIf { it > 0 }
            var altS: Int? = null
            var altE: Int? = null
            json.optJSONArray("alternatePairs")?.optJSONObject(0)?.let { p ->
                val s = p.optInt("season", 0)
                val e = p.optInt("episode", 0)
                if (s > 0 && e > 0) {
                    altS = s
                    altE = e
                }
            }
            EpisodeMappingInfo(resolvedImdb, absEp, altS, altE)
        } catch (_: Exception) {
            EpisodeMappingInfo(imdbId = imdbId)
        }
    }

    private suspend fun resolveImdbId(item: MediaItem): String? = coroutineScope {
        item.imdbId?.takeIf { it.startsWith("tt") }?.let { return@coroutineScope it }
        val cacheKey = "${item.mediaType.value}:${item.id}"
        imdbCache[cacheKey]?.let { return@coroutineScope it }
        sharedImdbCache[cacheKey]?.let {
            imdbCache[cacheKey] = it
            return@coroutineScope it
        }

        val tmdbExtJob = async {
            withTimeoutOrNull(2_800L) {
                runCatching {
                    val extJson = getTmdbJson("/${item.mediaType.value}/${item.id}/external_ids")
                    extJson?.optString("imdb_id")?.takeIf { it.startsWith("tt") }
                }.getOrNull()
            }
        }
        val cineJob = async {
            val cineType = if (item.mediaType == MediaType.TV) "series" else "movie"
            val body = getText("https://v3-cinemeta.strem.io/catalog/$cineType/top/search=${encode(item.title)}.json", 4)
                ?: return@async null
            try {
                val metas = JSONObject(body).optJSONArray("metas") ?: return@async null
                val targetNorm = item.title.lowercase().replace(Regex("[^a-z0-9]"), "")
                val targetYear = item.releaseDate.take(4).toIntOrNull()
                if (targetNorm.isNotBlank()) {
                    for (i in 0 until metas.length()) {
                        val candidate = metas.optJSONObject(i) ?: continue
                        val cid = candidate.optString("imdb_id").ifBlank { candidate.optString("id") }.trim()
                        if (!Regex("^tt\\d+$", RegexOption.IGNORE_CASE).matches(cid)) continue
                        val cname = candidate.optString("name").trim()
                        val cNorm = cname.lowercase().replace(Regex("[^a-z0-9]"), "")
                        if (cNorm.isBlank()) continue
                        val releaseInfo = candidate.optString("releaseInfo")
                        val cYear = Regex("(19\\d{2}|20\\d{2})").find(releaseInfo)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        if (targetYear != null && (cYear == null || kotlin.math.abs(targetYear - cYear) > 1)) continue
                        if (cNorm == targetNorm) return@async cid
                    }
                }
            } catch (_: Exception) {
            }
            null
        }

        // Race TMDB and Cinemeta instead of blocking on a slow TMDB response before reading Cinemeta.
        // Give TMDB a brief 120ms tie-breaker if Cinemeta arrives first so canonical IDs stay preferred.
        val race = CompletableDeferred<String?>()
        val remaining = java.util.concurrent.atomic.AtomicInteger(2)
        val tmdbWatcher = launch {
            val tmdbId = tmdbExtJob.await()
            if (tmdbId != null) {
                race.complete(tmdbId)
            } else if (remaining.decrementAndGet() == 0) {
                race.complete(null)
            }
        }
        val cineWatcher = launch {
            val cineId = cineJob.await()
            if (cineId != null) {
                val tmdbWinner = withTimeoutOrNull(120L) { tmdbExtJob.await() }
                race.complete(tmdbWinner ?: cineId)
            } else if (remaining.decrementAndGet() == 0) {
                race.complete(null)
            }
        }
        val resolved = race.await()
        tmdbWatcher.cancel()
        cineWatcher.cancel()
        if (resolved != null) {
            tmdbExtJob.cancel()
            cineJob.cancel()
            imdbCache[cacheKey] = resolved
            sharedImdbCache[cacheKey] = resolved
            return@coroutineScope resolved
        }

        if (!prefs.isZeroBackendMode()) {
            val srvImdb = withTimeoutOrNull(2_500L) {
                runCatching {
                    val yearQ = item.releaseDate.take(4).takeIf { it.length == 4 }?.let { "&year=$it" }.orEmpty()
                    val srvUrl = "${baseUrl()}/api/resolve-imdb?tmdbId=${item.id}&mediaType=${item.mediaType.value}&title=${encode(item.title)}$yearQ"
                    getText(srvUrl, 5)?.let { body ->
                        JSONObject(body).optString("imdbId").takeIf { it.startsWith("tt") }
                    }
                }.getOrNull()
            }
            if (srvImdb != null) {
                imdbCache[cacheKey] = srvImdb
                sharedImdbCache[cacheKey] = srvImdb
                return@coroutineScope srvImdb
            }
        }
        null
    }

    private suspend fun resolveAnimeKitsuId(item: MediaItem, imdbId: String? = null): String? = coroutineScope {
        val cacheKey = "${item.mediaType.value}:${item.id}"
        val cachedId = sharedKitsuCache[cacheKey]
        val altCandidates = sharedAnimeAltTitlesCache[cacheKey].orEmpty()
        val cleanTitle = item.title
            .replace(Regex("[:\\-–—/]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanTitle.isBlank()) return@coroutineScope cachedId
        val searchQueries = (listOf(cleanTitle) + altCandidates.map {
            it.replace(Regex("[:\\-–—/]+"), " ").replace(Regex("\\s+"), " ").trim()
        }).filter { it.isNotBlank() }.distinct().take(2)

        val tokenSets = searchQueries.map { q ->
            q.lowercase()
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length >= 2 && it !in setOf("the", "and", "no", "wa", "ni", "wo", "movie", "film") }
                .toSet()
        }.filter { it.isNotEmpty() }

        fun matchesKitsuEntry(name: String?, metaImdb: String?, yearStr: String?): Boolean {
            if (!imdbId.isNullOrBlank() && !metaImdb.isNullOrBlank() && imdbId.equals(metaImdb, true)) {
                return true
            }
            val n = name?.lowercase()?.replace(Regex("[^a-z0-9\\s]"), " ")?.trim().orEmpty()
            if (n.isBlank() || tokenSets.isEmpty()) return false
            val matchedAny = tokenSets.any { tokens ->
                val hit = tokens.count { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(n) }
                hit >= maxOf(1, (tokens.size * 2) / 3)
            }
            if (!matchedAny) return false
            val itemYear = item.releaseDate.take(4).toIntOrNull()
            val mYear = yearStr?.take(4)?.toIntOrNull()
            if (itemYear != null && mYear != null && kotlin.math.abs(itemYear - mYear) > 2) return false
            return true
        }

        // Fast race: Stremio Kitsu + Kitsu Edge API + Jikan (MAL) for Romaji/English alternate titles & IDs
        val stremioJob = async {
            val body = getText("https://anime-kitsu.strem.fun/catalog/anime/kitsu-anime-list/search=${encode(cleanTitle)}.json", 6)
                ?: return@async null
            try {
                val metas = JSONObject(body).optJSONArray("metas") ?: return@async null
                for (i in 0 until metas.length()) {
                    val m = metas.optJSONObject(i) ?: continue
                    val rawId = m.optString("kitsu_id").ifBlank { m.optString("id").removePrefix("kitsu:") }.trim()
                    if (!Regex("^\\d+$").matches(rawId)) continue
                    val aliasesArr = m.optJSONArray("aliases")
                    val collectedAliases = buildList {
                        m.optString("name").takeIf { it.isNotBlank() }?.let { add(it) }
                        if (aliasesArr != null) {
                            for (idx in 0 until aliasesArr.length()) {
                                aliasesArr.optString(idx).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    val aliasHit = collectedAliases.any { alias ->
                        matchesKitsuEntry(alias, m.optString("imdb_id"), m.optString("releaseInfo"))
                    }
                    if (aliasHit) {
                        cacheAnimeAltTitles(cacheKey, collectedAliases)
                        return@async rawId
                    }
                }
            } catch (_: Exception) {
            }
            null
        }

        val edgeJob = async {
            for (q in searchQueries) {
                val edgeBody = getText("https://kitsu.io/api/edge/anime?filter[text]=${encode(q)}&page[limit]=5", 6) ?: continue
                try {
                    val data = JSONObject(edgeBody).optJSONArray("data") ?: continue
                    for (i in 0 until data.length()) {
                        val d = data.optJSONObject(i) ?: continue
                        val id = d.optString("id").trim()
                        if (!Regex("^\\d+$").matches(id)) continue
                        val attrs = d.optJSONObject("attributes") ?: continue
                        val titlesObj = attrs.optJSONObject("titles")
                        val canonical = attrs.optString("canonicalTitle")
                        val enTitle = titlesObj?.optString("en").orEmpty()
                        val enJpTitle = titlesObj?.optString("en_jp").orEmpty()
                        val startDate = attrs.optString("startDate")
                        if (matchesKitsuEntry(canonical, null, startDate) ||
                            matchesKitsuEntry(enTitle, null, startDate) ||
                            matchesKitsuEntry(enJpTitle, null, startDate)
                        ) {
                            val altSyns = buildList {
                                add(canonical)
                                add(enTitle)
                                add(enJpTitle)
                                attrs.optJSONArray("abbreviatedTitles")?.let { abbr ->
                                    for (a in 0 until abbr.length()) add(abbr.optString(a))
                                }
                            }
                            cacheAnimeAltTitles(cacheKey, altSyns)
                            return@async id
                        }
                    }
                } catch (_: Exception) {
                }
            }
            null
        }

        val jikanJob = async {
            val typeParam = if (item.mediaType == MediaType.MOVIE) "&type=movie" else ""
            val jikanBody = getText("https://api.jikan.moe/v4/anime?q=${encode(cleanTitle)}$typeParam&limit=5", 6)
                ?: return@async
            try {
                val data = JSONObject(jikanBody).optJSONArray("data") ?: return@async
                for (i in 0 until data.length()) {
                    val d = data.optJSONObject(i) ?: continue
                    val jTitle = d.optString("title")
                    val jEn = d.optString("title_english")
                    val yearStr = d.optInt("year", 0).takeIf { it > 0 }?.toString()
                        ?: d.optJSONObject("aired")?.optString("from")?.take(4)
                    if (matchesKitsuEntry(jTitle, null, yearStr) || matchesKitsuEntry(jEn, null, yearStr)) {
                        val collected = buildList {
                            add(jTitle)
                            add(jEn)
                            d.optJSONArray("title_synonyms")?.let { syns ->
                                for (s in 0 until syns.length()) add(syns.optString(s))
                            }
                        }
                        cacheAnimeAltTitles(cacheKey, collected)
                        break
                    }
                }
            } catch (_: Exception) {
            }
        }

        val winnerId = cachedId ?: stremioJob.await() ?: edgeJob.await()
        withTimeoutOrNull(450L) { jikanJob.await() }
        if (!winnerId.isNullOrBlank()) {
            sharedKitsuCache[cacheKey] = winnerId
            return@coroutineScope winnerId
        }
        null
    }

    private fun extractSequelNumber(raw: String): Int? {
        val romanMap = mapOf("ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6)
        val norm = raw.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim()
        Regex("\\b(?:chapter|part|vol|volume|book)\\s*(\\d+)\\b|\\b([2-9])\\s*$", RegexOption.IGNORE_CASE)
            .find(norm)?.let { m ->
                (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull()?.let { return it }
            }
        Regex("\\b(ii|iii|iv|v|vi)\\b$", RegexOption.IGNORE_CASE)
            .find(norm)?.let { m ->
                romanMap[m.groupValues[1].lowercase()]?.let { return it }
            }
        return null
    }

    private fun isTargetUnreleasedOrFuture(target: ServerPickerTarget): Boolean {
        val rawDate = target.item.releaseDate.trim()
        if (rawDate.isBlank()) return false
        return try {
            if (rawDate.length >= 10) {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val relMs = sdf.parse(rawDate.take(10))?.time
                if (relMs != null) return relMs > System.currentTimeMillis() + (2 * 24 * 60 * 60 * 1000L)
            }
            val yr = rawDate.take(4).toIntOrNull() ?: return false
            val curYr = Calendar.getInstance(TimeZone.getTimeZone("UTC")).get(Calendar.YEAR)
            yr > curYr
        } catch (_: Exception) {
            false
        }
    }

    private fun extractDecodedUrlFilename(rawUrl: String): String {
        if (rawUrl.isBlank()) return ""
        val decodedFull = runCatching { java.net.URLDecoder.decode(rawUrl, "UTF-8") }.getOrElse { rawUrl }
        Regex("response-content-disposition=[^&#]*filename\\*?=(?:UTF-8''|\"|')?([^\"'&;]+)", RegexOption.IGNORE_CASE)
            .find(decodedFull)?.groupValues?.getOrNull(1)?.trim()?.let { dispName ->
                val cleanDisp = dispName.replace(Regex("[\"';]+$"), "").trim()
                if (cleanDisp.length >= 4) return cleanDisp
            }
        val cleanPath = decodedFull.substringBefore("?").substringBefore("#")
        val lastSeg = cleanPath.substringAfterLast('/').trim()
        val lowerSeg = lastSeg.lowercase()
        val isGenericSeg = lowerSeg.isBlank() ||
            lowerSeg in setOf("master.m3u8", "playlist.m3u8", "index.m3u8", "master.txt", "playlist.txt", "video.mp4", "stream.mp4", "download", "play", "stream", "file") ||
            Regex("^[a-f0-9_-]{24,}$").matches(lowerSeg.substringBeforeLast('.'))
        return if (!isGenericSeg && (lastSeg.contains('.') || lastSeg.contains('-') || lastSeg.contains('_'))) {
            lastSeg
        } else {
            ""
        }
    }

    private fun isStreamMetadataMatchingTarget(
        target: ServerPickerTarget,
        filename: String,
        title: String,
        name: String,
        mapping: EpisodeMappingInfo? = null,
        rawUrl: String = "",
        altTitles: List<String> = emptyList()
    ): Boolean {
        val yearRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b(?!\\s*[x×]\\s*\\d)", RegexOption.IGNORE_CASE)
        val epTagRegex = Regex("\\bS0*(\\d{1,2})\\s*E0*(\\d{1,4})\\b", RegexOption.IGNORE_CASE)
        val dottedAcronymRegex = Regex("\\b(?:[a-zA-Z]\\.){2,}[a-zA-Z]?\\b")
        fun normalizeAcronyms(raw: String): String = dottedAcronymRegex.replace(raw) { m -> m.value.replace(".", "") }
        val titleStopWords = setOf(
            "the", "and", "for", "with", "from", "into", "that", "this",
            "movie", "film", "full", "series", "season", "episode", "part", "ep", "eps", "new", "complete",
            "hindi", "english", "bengali", "tamil", "telugu", "malayalam", "kannada", "dual", "audio",
            "multi", "org", "orig", "original", "dub", "dubbed", "sub", "subbed", "esub", "esubs",
            "bluray", "brrip", "bdrip", "webdl", "webrip", "hdrip", "hdcam", "camrip", "hdtc", "hdts", "hevc", "x264", "x265", "avc",
            "10bit", "8bit", "fhd", "uhd", "hdr", "hdr10", "dv", "server", "stream", "direct", "mirror",
            "hd", "sd", "mp4", "mkv", "avi", "webm", "dash", "hls", "fast", "cloud", "plavio", "palvio",
            "cncverse", "desiflix", "hdhub", "hdhub4u", "4khdhub", "nuvio", "cloudstream", "play", "watch", "aac", "ac3", "eac3", "ddp", "atmos",
            "sonyliv", "sony", "sab", "hotstar", "jiohotstar", "jiocinema", "zee5", "voot", "mxplayer", "altbalaji", "colors", "starplus", "netflix", "prime", "amzn", "dsnp", "web"
        )
        val isAnimeTarget = isLikelyAnimeItem(target.item)
        val targetClean = normalizeAcronyms(target.item.title).lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim()
        val cachedAlts = sharedAnimeAltTitlesCache["${target.item.mediaType.value}:${target.item.id}"].orEmpty()
        val candidateTitles = buildList {
            add(target.item.title)
            if (isAnimeTarget && (target.item.title.contains(":") || target.item.title.contains(" - "))) {
                target.item.title.split(":", " - ", limit = 2).forEach { part ->
                    val trimmed = part.trim()
                    if (trimmed.length >= 4) add(trimmed)
                }
            }
            addAll(cachedAlts)
            addAll(altTitles)
        }.distinct()
        val candidateTokenSets = candidateTitles.map { rawCandTitle ->
            normalizeAcronyms(rawCandTitle).lowercase()
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { it.length >= 2 && it !in titleStopWords }
        }.filter { it.isNotEmpty() }.distinct()
        val targetTitleTokens = candidateTokenSets.firstOrNull().orEmpty()
        val targetYearInt = target.item.releaseDate.take(4).toIntOrNull()
        val targetSeqNum = extractSequelNumber(target.item.title)
        val season = target.seasonNumber ?: 1
        val episode = target.episodeNumber ?: 1

        val urlExtractedFilename = extractDecodedUrlFilename(rawUrl)
        val combinedProbe = "$filename $urlExtractedFilename $title $name".replace(Regex("[._]+"), " ")
        val trailerClipRegex = Regex(
            "\\b(?:trailer|teaser|official[-_\\s]*promo|promo|preview|sneak[-_\\s]?peek|featurette|tv[-_\\s]?spot|sample|behind[-_\\s]?the[-_\\s]?scenes|bts|trl|short|shorts|clip|clips|best[-_\\s]+scene|funny[-_\\s]+scene|comedy[-_\\s]+scene|highlights?|recap|precap|glimpse|whatsapp|status|reels?|mashup|full[-_\\s]+song|jukebox|dialogue|making|making[-_\\s]+of|documentary|interview|reaction|explained|review|roast|parody|spoof|fan[-_\\s]*made|fan[-_\\s]*edit|episode[-_\\s]+promo|next[-_\\s]+episode|upcoming[-_\\s]+episode)\\b",
            RegexOption.IGNORE_CASE
        )
        val trailerUrlRegex = Regex("/(?:trailer|teaser|promo|preview|sample|trl)\\b", RegexOption.IGNORE_CASE)
        if (!trailerClipRegex.containsMatchIn(target.item.title) &&
            (trailerClipRegex.containsMatchIn(combinedProbe) || trailerUrlRegex.containsMatchIn(rawUrl))
        ) {
            return false
        }
        val releaseMarkerRegex = Regex(
            "\\(\\s*(?:19\\d{2}|20\\d{2})\\s*\\)|\\[[^\\]]*(?:19\\d{2}|20\\d{2}|\\d{3,4}p|sub|dub|dual|multi|[a-f0-9]{6,8})[^\\]]*\\]|\\s+[-–—]\\s+0*\\d{1,4}\\b|\\b(?:19\\d{2}|20\\d{2}|480p|720p|1080p|2160p|4k|web-?dl|webrip|bluray|hdrip|brrip|bdrip|hdtc|hdts|hdcam|camrip|hevc|x264|x265|s\\d{1,2}\\s*e\\d{1,4}|s\\d{1,2}|season\\s*\\d+|ep(?:isode)?\\s*\\d+)\\b",
            RegexOption.IGNORE_CASE
        )
        val isGenericServerLabel = Regex("^(?:hd\\s*server|server|direct|mirror|stream|play|watch|source|backup|desktop|original|auto)(?:\\s*\\d+)?$", RegexOption.IGNORE_CASE)
        val titleLine = title.substringBefore("\n").trim()
        val hasRealTitleWords: (String) -> Boolean = { raw ->
            val stripped = raw.replace(Regex("[^a-zA-Z0-9\\s]"), " ").trim()
            stripped.length >= 3 && !isGenericServerLabel.matches(stripped) &&
                stripped.split(Regex("\\s+")).any { tok ->
                    tok.length >= 2 && tok.lowercase() !in titleStopWords && !Regex("^\\d{3,4}p?$").matches(tok.lowercase())
                }
        }
        val candidateSource = when {
            filename.isNotBlank() -> filename
            urlExtractedFilename.isNotBlank() && hasRealTitleWords(urlExtractedFilename) -> urlExtractedFilename
            titleLine.isNotBlank() && releaseMarkerRegex.containsMatchIn(titleLine) && hasRealTitleWords(titleLine) -> titleLine
            titleLine.isNotBlank() && hasRealTitleWords(titleLine) -> titleLine
            else -> ""
        }

        val hasExactTargetEpTag = target.item.mediaType == MediaType.TV &&
            epTagRegex.findAll(combinedProbe).any { m ->
                val tagS = m.groupValues[1].toIntOrNull()
                val tagE = m.groupValues[2].toIntOrNull()
                (tagS == season && tagE == episode) ||
                    (mapping?.altSeason != null && mapping.altEpisode != null && tagS == mapping.altSeason && tagE == mapping.altEpisode) ||
                    (mapping?.absoluteEpisode != null && tagE == mapping.absoluteEpisode)
            }

        fun matchesOrderedTitlePrefix(sourceText: String): Boolean {
            if (sourceText.isBlank() || candidateTokenSets.isEmpty()) return true
            val cleanedCand = normalizeAcronyms(sourceText)
                .replace(Regex("\\[[^\\]]*]"), " ")
                .replace(Regex("[._-]+"), " ")
                .replace(Regex("^foo\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            val rawPrefix = cleanedCand.split(releaseMarkerRegex).firstOrNull().orEmpty().trim()
            val prefix = if (rawPrefix.isBlank() && Regex("^(?:19\\d{2}|20\\d{2})\\b").containsMatchIn(targetClean)) {
                cleanedCand
            } else {
                rawPrefix
            }
            val candNorm = prefix.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim()
            val candTokens = candNorm.split(Regex("\\s+")).filter { it.length >= 2 && it !in titleStopWords }
            if (candTokens.isEmpty()) return true

            val candSeq = extractSequelNumber(prefix)
            if (targetSeqNum != null && candSeq != null && candSeq != targetSeqNum) return false
            if (targetSeqNum == null && candSeq != null && candSeq > 1) return false

            val matchesAnyTitleSet = candidateTokenSets.any { refTokens ->
                val hitCount = refTokens.count { tok -> candTokens.contains(tok) }
                val requiredHits = when {
                    refTokens.size <= 2 -> refTokens.size
                    else -> kotlin.math.ceil(refTokens.size * 0.7).toInt().coerceAtLeast(2)
                }
                if (hitCount < requiredHits) return@any false

                if (refTokens.size >= 2) {
                    var lastIdx = -1
                    var inOrderHits = 0
                    for (tok in refTokens) {
                        val idx = candTokens.indexOf(tok)
                        if (idx >= 0 && idx > lastIdx) {
                            inOrderHits += 1
                            lastIdx = idx
                        }
                    }
                    if (inOrderHits < requiredHits) return@any false
                }

                // For non-anime titles, block unrelated extra words on short 1-2 word titles;
                // anime releases often append Japanese Romaji or arc subtitles, and TV releases with
                // an exact matching SxxExx tag often append show subtitles (e.g. "CID Crime Investigation Department S01E01").
                if (!isAnimeTarget && refTokens.size <= 2) {
                    val targetSet = refTokens.toSet()
                    val extraTokens = candTokens.filter { tok ->
                        tok !in targetSet && !Regex("^\\d+$").matches(tok)
                    }
                    val startsWithTarget = candTokens.size >= refTokens.size &&
                        refTokens.indices.all { idx -> candTokens[idx] == refTokens[idx] }
                    if (extraTokens.isNotEmpty() && !(hasExactTargetEpTag && startsWithTarget)) return@any false
                }
                true
            }
            return matchesAnyTitleSet
        }

        if (target.item.mediaType == MediaType.TV) {
            // Reject OVA / ONA / Special / Recap leaks unless requested target explicitly expects it
            // or the release carries an exact matching SxxExx episode tag (prevents rejecting "CID Special Episode" S01E05).
            val expectedMetaLower = "${target.item.title} ${target.episodeTitle.orEmpty()}".lowercase()
            if (!hasExactTargetEpTag &&
                !Regex("\\b(?:ova|ona|special|recap|movie)\\b", RegexOption.IGNORE_CASE).containsMatchIn(expectedMetaLower) &&
                Regex("\\b(?:ova|ona|special|recap)\\b", RegexOption.IGNORE_CASE).containsMatchIn(combinedProbe)
            ) {
                return false
            }
            val epTags = epTagRegex.findAll(combinedProbe).toList()
            if (epTags.isNotEmpty()) {
                val matchesTargetEp = epTags.any { m ->
                    val tagS = m.groupValues[1].toIntOrNull()
                    val tagE = m.groupValues[2].toIntOrNull()
                    (tagS == season && tagE == episode) ||
                        (mapping?.altSeason != null && mapping.altEpisode != null && tagS == mapping.altSeason && tagE == mapping.altEpisode) ||
                        (mapping?.absoluteEpisode != null && tagE == mapping.absoluteEpisode)
                }
                if (!matchesTargetEp) return false
            } else {
                // Check explicit Episode-only or anime "- 05" numbering & Season-only mismatches
                val seasonOnlyMatches = Regex("\\b(?:s0*(\\d{1,2})|season\\s*0*(\\d{1,2}))\\b", RegexOption.IGNORE_CASE)
                    .findAll(combinedProbe)
                    .mapNotNull { m -> (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull() }
                    .toList()
                if (seasonOnlyMatches.isNotEmpty()) {
                    val seasonOk = seasonOnlyMatches.any { sNum ->
                        sNum == season || (mapping?.altSeason != null && sNum == mapping.altSeason)
                    }
                    if (!seasonOk) return false
                }
                val epOnlyRegex = Regex("(?:\\b(?:episode|ep\\.?)\\s*0*(\\d{1,4})\\b|(?:^|\\s)[-–—]\\s*0*(\\d{1,4})(?=\\s|\\[|\\(|$))", RegexOption.IGNORE_CASE)
                val serverLabelPrefixRegex = Regex("\\b(?:server|mirror|link|part|disc|disk|cd|ver|version|track|channel|ch)\\s*$", RegexOption.IGNORE_CASE)
                val epOnlyNums = epOnlyRegex.findAll(combinedProbe)
                    .mapNotNull { m ->
                        val isExplicitEpKeyword = m.groupValues[1].isNotBlank()
                        if (!isExplicitEpKeyword) {
                            val prefix = combinedProbe.substring((m.range.first - 18).coerceAtLeast(0), m.range.first)
                            if (serverLabelPrefixRegex.containsMatchIn(prefix)) return@mapNotNull null
                        }
                        (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull()
                    }
                    .filter { it !in 1900..2099 }
                    .toList()
                if (epOnlyNums.isNotEmpty()) {
                    val allowedEps = setOfNotNull(episode, mapping?.altEpisode, mapping?.absoluteEpisode)
                    if (epOnlyNums.none { it in allowedEps }) return false
                }
            }
            if (filename.isNotBlank() && !matchesOrderedTitlePrefix(filename)) return false
            if (urlExtractedFilename.isNotBlank() && hasRealTitleWords(urlExtractedFilename) && !matchesOrderedTitlePrefix(urlExtractedFilename)) {
                return false
            }
            if (candidateSource.isNotBlank() && !matchesOrderedTitlePrefix(candidateSource)) {
                return false
            }
            return true
        }

        // Movie checks: reject explicit TV episode tags unless the movie title itself has one
        if (!epTagRegex.containsMatchIn(target.item.title) && epTagRegex.containsMatchIn(combinedProbe)) {
            return false
        }
        // Reject explicit release year mismatches (ignore resolution strings like 1920x1080)
        if (targetYearInt != null) {
            val foundYears = yearRegex.findAll(combinedProbe).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
            if (foundYears.isNotEmpty() && foundYears.none { kotlin.math.abs(it - targetYearInt) <= 1 }) {
                return false
            }
        }
        // Independently validate filename, decoded URL filename, and descriptive titleLine so no addon wrapper masks a wrong URL file
        if (filename.isNotBlank() && !matchesOrderedTitlePrefix(filename)) return false
        if (urlExtractedFilename.isNotBlank() && hasRealTitleWords(urlExtractedFilename) && !matchesOrderedTitlePrefix(urlExtractedFilename)) {
            return false
        }
        if (titleLine.isNotBlank() && hasRealTitleWords(titleLine) && !matchesOrderedTitlePrefix(titleLine)) {
            return false
        }
        return matchesOrderedTitlePrefix(candidateSource)
    }

    private fun parseNuvioResponse(rawBody: String?, target: ServerPickerTarget? = null): StreamResolutionResult {
        if (rawBody.isNullOrBlank()) return StreamResolutionResult(emptyList(), emptyList())
        val parsedSources = mutableListOf<StreamSource>()
        val parsedSubs = mutableListOf<SubtitleTrack>()
        try {
            val json = JSONObject(rawBody)
            val sArr = json.optJSONArray("sources")
            if (sArr != null) {
                for (i in 0 until sArr.length()) {
                    val s = sArr.optJSONObject(i) ?: continue
                    val rawStreamUrl = s.optString("url")
                    if (rawStreamUrl.isBlank()) continue
                    var finalStreamUrl = resolveServerUrl(rawStreamUrl)
                    val headersMap = mutableMapOf<String, String>()
                    s.optJSONObject("headers")?.let { hObj ->
                        val keys = hObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = hObj.optString(k)
                            if (v.isNotBlank()) headersMap[k] = v
                        }
                    }
                    val isP2P = finalStreamUrl.startsWith("inbuilt-torrent://", ignoreCase = true) ||
                        finalStreamUrl.contains("/api/torrent/stream", ignoreCase = true) ||
                        rawStreamUrl.startsWith("magnet:", ignoreCase = true)
                    if (!isP2P && finalStreamUrl.contains("/api/stream-proxy", ignoreCase = true)) {
                        try {
                            val proxyUri = Uri.parse(finalStreamUrl)
                            val inner = proxyUri.getQueryParameter("url")?.trim().orEmpty()
                            val innerPath = inner.substringBefore("?").lowercase()
                            val isRemuxProxy = finalStreamUrl.contains("remux=1", ignoreCase = true)
                            val isDirectFriendlyCdn = Regex(
                                "(?:pixeldrain\\.|googleusercontent\\.|r2\\.cloudflarestorage\\.|workers\\.dev|hscow\\.com|hakunaymatata\\.|sssrr\\.org|imgcdn\\.kim|freecdn4\\.top|fcxmb\\.com|fyvio\\.|flixcloud\\.|megacloud\\.|rabbitstream\\.|bakayaro\\.|satella\\.|anikage\\.|anikoto\\.|reanime\\.|anilight\\.|crystaldrift\\.|nexabloom\\.)",
                                RegexOption.IGNORE_CASE
                            ).containsMatchIn(inner)
                            if (inner.startsWith("http", ignoreCase = true) &&
                                !inner.contains("/api/stream-proxy", ignoreCase = true) &&
                                !innerPath.endsWith(".avi") &&
                                !innerPath.endsWith(".wmv") &&
                                !innerPath.endsWith(".flv") &&
                                (isRemuxProxy || isDirectFriendlyCdn)
                            ) {
                                proxyUri.getQueryParameter("h")?.let { b64 ->
                                    try {
                                        val decoded = String(
                                            Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                                            Charsets.UTF_8
                                        )
                                        val hJson = JSONObject(decoded)
                                        val it = hJson.keys()
                                        while (it.hasNext()) {
                                            val k = it.next()
                                            val v = hJson.optString(k)
                                            if (v.isNotBlank() && !headersMap.containsKey(k)) {
                                                headersMap[k] = v
                                            }
                                        }
                                    } catch (_: Exception) {
                                    }
                                }
                                proxyUri.getQueryParameter("referer")?.takeIf { it.isNotBlank() && !headersMap.containsKey("Referer") }?.let { headersMap["Referer"] = it }
                                proxyUri.getQueryParameter("origin")?.takeIf { it.isNotBlank() && !headersMap.containsKey("Origin") }?.let { headersMap["Origin"] = it }
                                proxyUri.getQueryParameter("ua")?.takeIf { it.isNotBlank() && !headersMap.containsKey("User-Agent") }?.let { headersMap["User-Agent"] = it }
                                finalStreamUrl = inner
                            }
                        } catch (_: Exception) {
                        }
                    }
                    val label = s.optString("label").ifBlank { "HD Server ${i + 1}" }
                    val provider = s.optString("providerName").ifBlank { "Nuvio Server" }
                    val sFilename = s.optString("filename")
                    if (s.optString("format").equals("youtube", true) ||
                        Regex("youtube\\.com|youtu\\.be|youtube-nocookie\\.com|peertube|joinpeertube", RegexOption.IGNORE_CASE)
                            .containsMatchIn("$provider $label $finalStreamUrl")
                    ) {
                        continue
                    }
                    if (target != null && !isStreamMetadataMatchingTarget(target, filename = sFilename, title = label, name = provider, rawUrl = finalStreamUrl)) {
                        continue
                    }
                    val serverDurationSec = s.optInt("durationSec", 0)
                    if (target?.item?.mediaType == MediaType.MOVIE && serverDurationSec in 1 until 480) {
                        continue
                    }
                    if (target?.item?.mediaType == MediaType.TV && (serverDurationSec in 1 until 240 || serverDurationSec > 10800)) {
                        continue
                    }
                    val serverDeclaredLang = s.optString("audioLanguage").trim()
                    val labelDetectedLang = detectAudioLanguageLabel(label, provider)
                    val rawLang = when {
                        serverDeclaredLang.equals("Hindi", true) &&
                            labelDetectedLang != "Original" &&
                            !labelDetectedLang.contains("Hindi", true) &&
                            !labelDetectedLang.contains("Dual", true) &&
                            !labelDetectedLang.contains("Multi", true) -> labelDetectedLang
                        serverDeclaredLang.isNotBlank() && !serverDeclaredLang.equals("Original", true) -> serverDeclaredLang
                        else -> labelDetectedLang
                    }
                    val finalPath = finalStreamUrl.substringBefore("?").lowercase()
                    val resolvedFormat = s.optString("format").ifBlank {
                        when {
                            isP2P -> "mp4"
                            finalStreamUrl.contains(".m3u8", ignoreCase = true) || finalPath.endsWith(".m3u8") -> "hls"
                            finalStreamUrl.contains(".mpd", ignoreCase = true) || finalPath.endsWith(".mpd") -> "dash"
                            finalPath.endsWith(".mkv") -> "mkv"
                            finalPath.endsWith(".webm") -> "webm"
                            finalPath.endsWith(".mp4") || finalPath.endsWith(".m4v") -> "mp4"
                            else -> ""
                        }
                    }
                    val sizeLabelStr = s.optString("sizeLabel").takeIf { it.isNotBlank() }
                    val minMovieMb = if (target != null && isLikelyAnimeItem(target.item)) 35.0 else 65.0
                    if (target?.item?.mediaType == MediaType.MOVIE &&
                        resolvedFormat != "hls" && resolvedFormat != "dash" &&
                        sizeLabelStr != null
                    ) {
                        val mbMatch = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(mb|mib)\\b", RegexOption.IGNORE_CASE).find(sizeLabelStr)
                        val parsedMb = mbMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                        if (parsedMb != null && parsedMb > 0.0 && parsedMb < minMovieMb) {
                            continue
                        }
                    }
                    parsedSources.add(
                        StreamSource(
                            id = s.optString("id").ifBlank { "src-$i" },
                            providerName = provider,
                            label = label,
                            quality = s.optString("quality").ifBlank { "HD" },
                            url = finalStreamUrl,
                            format = resolvedFormat,
                            audioLanguage = rawLang,
                            sizeLabel = sizeLabelStr,
                            isDirectPlayable = !isP2P && s.optBoolean("isDirectPlayable", true),
                            isVerified = s.optBoolean("isVerified", false),
                            headers = headersMap,
                            note = s.optString("note").takeIf { it.isNotBlank() },
                            seeders = s.optInt("seeders", 0).takeIf { it > 0 },
                            isP2P = isP2P
                        )
                    )
                }
            }
            val subArr = json.optJSONArray("subtitles")
            if (subArr != null) {
                for (i in 0 until subArr.length()) {
                    val sub = subArr.optJSONObject(i) ?: continue
                    val subUrl = resolveServerUrl(sub.optString("url"))
                    if (subUrl.isBlank()) continue
                    parsedSubs.add(
                        SubtitleTrack(
                            id = sub.optString("id").ifBlank { "sub-$i" },
                            label = sub.optString("label").ifBlank { sub.optString("language", "English") },
                            language = sub.optString("language", "en"),
                            url = subUrl
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return StreamResolutionResult(parsedSources, parsedSubs)
    }

    private suspend fun queryStremioAddon(
        addon: ProviderConfig,
        target: ServerPickerTarget,
        imdbId: String?,
        initialMapping: EpisodeMappingInfo,
        lazyMappingProvider: (suspend () -> EpisodeMappingInfo)? = null,
        kitsuId: String? = null
    ): List<StreamSource> {
        val season = target.seasonNumber ?: 1
        val episode = target.episodeNumber ?: 1
        val stremioType = if (target.item.mediaType == MediaType.TV) "series" else "movie"

        fun buildIdCandidates(m: EpisodeMappingInfo): List<String> = buildList {
            val activeImdb = m.imdbId?.takeIf { it.startsWith("tt") } ?: imdbId?.takeIf { it.startsWith("tt") }
            if (!activeImdb.isNullOrBlank()) {
                if (target.item.mediaType == MediaType.TV) {
                    add("$activeImdb:$season:$episode")
                    if (m.altSeason != null && m.altEpisode != null) {
                        add("$activeImdb:${m.altSeason}:${m.altEpisode}")
                    }
                    if (m.absoluteEpisode != null) {
                        add("$activeImdb:1:${m.absoluteEpisode}")
                    }
                } else {
                    add(activeImdb)
                }
            }
            val activeKitsu = m.kitsuId?.takeIf { it.isNotBlank() } ?: kitsuId?.takeIf { it.isNotBlank() }
            if (!activeKitsu.isNullOrBlank()) {
                if (target.item.mediaType == MediaType.TV) {
                    val kitsuEp = m.absoluteEpisode ?: episode
                    add("kitsu:$activeKitsu:$kitsuEp")
                    if (kitsuEp != episode) add("kitsu:$activeKitsu:$episode")
                } else {
                    add("kitsu:$activeKitsu")
                }
            }
            val tmdbSeg = if (target.item.mediaType == MediaType.TV) "tmdb:${target.item.id}:$season:$episode" else "tmdb:${target.item.id}"
            add(tmdbSeg)
        }.distinct()

        val parts = addon.manifestUrl.split("?", limit = 2)
        val cleanBase = parts[0].replace(Regex("/manifest\\.json$", RegexOption.IGNORE_CASE), "").trimEnd('/')
        val querySuffix = if (parts.size > 1 && parts[1].isNotBlank()) "?${parts[1]}" else ""
        val isPlavio = addon.id.equals("stremio-plaviohd", true) || cleanBase.contains("plavio", true)
        val isRaghavCatalogAddon = addon.id.equals("stremio-raghav-sources", true) || cleanBase.contains("raghav-sources", true)

        if (isRaghavCatalogAddon) {
            return queryCatalogSearchStremioAddon(
                addon = addon,
                cleanBase = cleanBase,
                querySuffix = querySuffix,
                target = target,
                catalogId = "raghav-search",
                season = season,
                episode = episode
            )
        }

        val isStravoOrHyper = addon.id.equals("stremio-stravo", true) ||
            addon.id.equals("stremio-hyper", true) ||
            cleanBase.contains("stravo.site", true)
        val isTorrentsDb = addon.id.equals("stremio-torrentsdb", true) ||
            cleanBase.contains("torrentsdb.com", true)
        val isCncVerse = addon.id.equals("stremio-cncverse", true) || cleanBase.contains("cncverse", true)
        var awaitedLazyMapping = false

        fun selectCandidates(m: EpisodeMappingInfo): List<String> {
            val all = buildIdCandidates(m)
            return when {
                isPlavio -> {
                    val imdbAndTmdb = all.filter { it.startsWith("tt", true) || it.startsWith("tmdb:", true) }
                    if (imdbAndTmdb.any { it.startsWith("tt", true) }) {
                        imdbAndTmdb.filter { it.startsWith("tt", true) }.take(1) + imdbAndTmdb.filter { it.startsWith("tmdb:", true) }.take(1)
                    } else {
                        imdbAndTmdb.take(2).ifEmpty { all.take(2) }
                    }
                }
                isCncVerse -> {
                    // CNCVerse times out (~10s) and triggers HTTP 429 on tmdb: IDs; wait for tt... IMDb ID first.
                    val imdbOnly = all.filter { it.startsWith("tt", true) }
                    when {
                        imdbOnly.isNotEmpty() -> imdbOnly.take(1)
                        !awaitedLazyMapping && lazyMappingProvider != null -> emptyList()
                        else -> all.filterNot { it.startsWith("kitsu:", true) }.take(1)
                    }
                }
                isStravoOrHyper -> {
                    // Stravo returns 404 for tmdb: IDs; strongly prefer IMDb tt... when available
                    val imdbOnly = all.filter { it.startsWith("tt", true) }
                    if (imdbOnly.isNotEmpty()) imdbOnly.take(2) else all.take(2)
                }
                isTorrentsDb -> {
                    // TorrentsDB returns HTTP 500 on kitsu: IDs — restrict to IMDb tt... IDs
                    val imdbOnly = all.filter { it.startsWith("tt", true) }
                    if (imdbOnly.isNotEmpty()) imdbOnly.take(2) else all.filterNot { it.startsWith("kitsu:", true) }.take(2)
                }
                else -> all.take(4)
            }
        }

        val isPlavioOrCnc = isPlavio || isCncVerse
        val directTimeoutSec = when {
            isPlavio -> 5L
            isCncVerse -> 4L
            isStravoOrHyper -> 4L
            else -> 4L
        }
        val hostLower = runCatching { Uri.parse(cleanBase).host?.lowercase().orEmpty() }.getOrDefault("")
        val isFastPriorityDirect = isPlavio || addon.id in setOf(
            "stremio-hdhub", "stremio-cncverse", "stremio-raghav-sources"
        )
        var activeMapping = initialMapping
        val attemptedSegs = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        var body: String? = null

        fun hasValidStreams(raw: String?): Boolean {
            if (raw.isNullOrBlank()) return false
            return try {
                val arr = JSONObject(raw).optJSONArray("streams")
                arr != null && arr.length() > 0
            } catch (_: Exception) {
                false
            }
        }

        val cacheTtlMs = if (isCncVerse) 30 * 60 * 1000L else STREMIO_CACHE_TTL_MS
        val proxyTimeoutSec = when {
            isPlavio -> 8L
            isCncVerse -> 6L
            else -> 5L
        }
        val raceTimeoutMs = when {
            isPlavio -> 8_000L
            isCncVerse -> 6_000L
            isStravoOrHyper -> 5_500L
            else -> 5_000L
        }

        suspend fun trySingleSegment(seg: String): String? = coroutineScope {
            if (!attemptedSegs.add(seg)) return@coroutineScope null
            val now = System.currentTimeMillis()
            // Kitsu anime IDs respond 2x-3.5x faster on /stream/anime/ across Torrentio/Meteor/TorrentClaw
            val effectiveStremioType = if (seg.startsWith("kitsu:", ignoreCase = true) && !isPlavio && !isCncVerse && !isStravoOrHyper) {
                "anime"
            } else {
                stremioType
            }
            val endpointUrl = "$cleanBase/stream/$effectiveStremioType/$seg.json$querySuffix"
            val cached = sharedStremioBodyCache[endpointUrl]
            if (cached != null && now - cached.first < cacheTtlMs) {
                return@coroutineScope if (hasValidStreams(cached.second)) cached.second else null
            }
            val candidateBody = if (isFastPriorityDirect) {
                    val proxyEndpoint = "${baseUrl()}/api/proxy?url=${encode(endpointUrl)}"
                    if (isCncVerse) {
                        // CNCVerse enforces strict anti-burst rate limits (HTTP 429). Serialize requests with a Mutex
                        // and keep >= 1300ms spacing on the phone's own clean IP so back-to-back titles don't trigger 429.
                        cncVerseRequestMutex.withLock {
                            val cachedInner = sharedStremioBodyCache[endpointUrl]
                            if (cachedInner != null && System.currentTimeMillis() - cachedInner.first < cacheTtlMs && hasValidStreams(cachedInner.second)) {
                                return@withLock cachedInner.second
                            }
                            var winner: String? = null
                            val tsNow = System.currentTimeMillis()
                            if (tsNow >= cncVerseCooldownUntilMs) {
                                val sinceLast = tsNow - cncVerseLastCallAtMs
                                if (sinceLast in 0L..649L) {
                                    kotlinx.coroutines.delay(650L - sinceLast)
                                }
                                cncVerseLastCallAtMs = System.currentTimeMillis()
                                val dirRes = getTextWithStatus(endpointUrl, directTimeoutSec)
                                if (hasValidStreams(dirRes.body)) {
                                    winner = dirRes.body
                                } else if (dirRes.statusCode == 429) {
                                    val waitSec = dirRes.retryAfterSec.coerceIn(2, 6)
                                    cncVerseCooldownUntilMs = System.currentTimeMillis() + waitSec * 1000L
                                    if (prefs.isZeroBackendMode() && waitSec <= 2) {
                                        kotlinx.coroutines.delay(waitSec * 1000L)
                                        cncVerseLastCallAtMs = System.currentTimeMillis()
                                        val retryRes = getTextWithStatus(endpointUrl, directTimeoutSec)
                                        if (hasValidStreams(retryRes.body)) {
                                            winner = retryRes.body
                                        }
                                    }
                                }
                            }
                            if (!hasValidStreams(winner) && !prefs.isZeroBackendMode()) {
                                // Check Render proxy (benefits from server-side single-flight cache if another client fetched it)
                                val pxRes = getTextWithStatus(proxyEndpoint, proxyTimeoutSec)
                                if (hasValidStreams(pxRes.body)) {
                                    winner = pxRes.body
                                }
                            }
                            if (hasValidStreams(winner) && winner != null) {
                                sharedStremioBodyCache[endpointUrl] = System.currentTimeMillis() to winner
                            }
                            winner
                        }
                    } else if (prefs.isZeroBackendMode()) {
                        // Zero-backend direct mode: hit addon directly with zero proxy race/hedge overhead
                        val directRes = getTextWithStatus(endpointUrl, directTimeoutSec)
                        val body = directRes.body
                        if (hasValidStreams(body) && body != null) {
                            sharedStremioBodyCache[endpointUrl] = now to body
                        }
                        body
                    } else if (hostLower.isNotBlank() && hostLower in proxyPreferredStremioHosts) {
                        val race = CompletableDeferred<String?>()
                        val remaining = java.util.concurrent.atomic.AtomicInteger(2)
                        val proxyJob = launch {
                            val res = getTextWithStatus(proxyEndpoint, proxyTimeoutSec)
                            if (hasValidStreams(res.body)) {
                                race.complete(res.body)
                            } else if (remaining.decrementAndGet() == 0) {
                                race.complete(null)
                            }
                        }
                        val directJob = launch {
                            val res = getTextWithStatus(endpointUrl, directTimeoutSec)
                            if (hasValidStreams(res.body)) {
                                proxyPreferredStremioHosts.remove(hostLower)
                                race.complete(res.body)
                            } else if (remaining.decrementAndGet() == 0) {
                                race.complete(null)
                            }
                        }
                        val winner = withTimeoutOrNull(raceTimeoutMs) { race.await() }
                        proxyJob.cancel()
                        directJob.cancel()
                        if (hasValidStreams(winner) && winner != null) sharedStremioBodyCache[endpointUrl] = now to winner
                        winner
                    } else {
                        // Hedge direct vs backend proxy quickly if direct doesn't finish within 700ms
                        val hedgeDelayMs = 700L
                        val directJob = async { getTextWithStatus(endpointUrl, directTimeoutSec) }
                        val fastRes = withTimeoutOrNull(hedgeDelayMs) { directJob.await() }
                        var winner = fastRes?.body
                        if (!hasValidStreams(winner)) {
                            if (directJob.isCompleted) {
                                if (fastRes?.statusCode == 429 && hostLower.isNotBlank()) {
                                    proxyPreferredStremioHosts.add(hostLower)
                                }
                                val pxRes = getTextWithStatus(proxyEndpoint, proxyTimeoutSec)
                                winner = pxRes.body
                                if (hasValidStreams(winner) && hostLower.isNotBlank()) {
                                    proxyPreferredStremioHosts.add(hostLower)
                                }
                            } else {
                                val race = CompletableDeferred<String?>()
                                val remaining = java.util.concurrent.atomic.AtomicInteger(2)
                                val dWatcher = launch {
                                    val res = runCatching { directJob.await() }.getOrNull()
                                    if (hasValidStreams(res?.body)) {
                                        race.complete(res?.body)
                                    } else {
                                        if (res?.statusCode == 429 && hostLower.isNotBlank()) {
                                            proxyPreferredStremioHosts.add(hostLower)
                                        }
                                        if (remaining.decrementAndGet() == 0) race.complete(null)
                                    }
                                }
                                val proxyJob = launch {
                                    val res = getTextWithStatus(proxyEndpoint, proxyTimeoutSec)
                                    if (hasValidStreams(res.body)) {
                                        if (hostLower.isNotBlank()) proxyPreferredStremioHosts.add(hostLower)
                                        race.complete(res.body)
                                    } else if (remaining.decrementAndGet() == 0) {
                                        race.complete(null)
                                    }
                                }
                                winner = withTimeoutOrNull(raceTimeoutMs) { race.await() }
                                dWatcher.cancel()
                                proxyJob.cancel()
                                directJob.cancel()
                            }
                        }
                        if (hasValidStreams(winner) && winner != null) {
                            sharedStremioBodyCache[endpointUrl] = now to winner
                        }
                        winner
                    }
                } else {
                    val directRes = getTextWithStatus(endpointUrl, directTimeoutSec)
                    val fetched = if (hasValidStreams(directRes.body)) {
                        directRes.body
                    } else if (!prefs.isZeroBackendMode()) {
                        if (directRes.statusCode == 429 && hostLower.isNotBlank()) {
                            proxyPreferredStremioHosts.add(hostLower)
                        }
                        getText("${baseUrl()}/api/proxy?url=${encode(endpointUrl)}", proxyTimeoutSec)
                    } else {
                        null
                    }
                    if (hasValidStreams(fetched) && fetched != null) {
                        sharedStremioBodyCache[endpointUrl] = now to fetched
                    }
                    fetched
                }
            if (hasValidStreams(candidateBody)) candidateBody else null
        }

        suspend fun trySegments(segs: List<String>): String? = coroutineScope {
            val cleanSegs = segs.filterNot { attemptedSegs.contains(it) }
            if (cleanSegs.isEmpty()) return@coroutineScope null
            // Prefer exact IMDb tt... lookup FIRST instead of racing tmdb: concurrently,
            // so addons that misinterpret tmdb: IDs can never beat the true IMDb match with a wrong movie.
            val hasLeadingImdb = cleanSegs.first().startsWith("tt", true)
            val firstBatch = if (isCncVerse || hasLeadingImdb || cleanSegs.size == 1) cleanSegs.take(1) else cleanSegs.take(2)
            if (firstBatch.size > 1) {
                val winnerDeferred = CompletableDeferred<String?>()
                val remaining = java.util.concurrent.atomic.AtomicInteger(firstBatch.size)
                val jobs = firstBatch.map { seg ->
                    launch {
                        val res = runCatching { trySingleSegment(seg) }.getOrNull()
                        if (hasValidStreams(res)) {
                            winnerDeferred.complete(res)
                        } else if (remaining.decrementAndGet() == 0) {
                            winnerDeferred.complete(null)
                        }
                    }
                }
                val firstWinner = withTimeoutOrNull(raceTimeoutMs) { winnerDeferred.await() }
                jobs.forEach { it.cancel() }
                if (hasValidStreams(firstWinner)) return@coroutineScope firstWinner
            } else {
                val singleWinner = trySingleSegment(firstBatch.first())
                if (hasValidStreams(singleWinner)) return@coroutineScope singleWinner
            }
            for (seg in cleanSegs.drop(firstBatch.size)) {
                val res = trySingleSegment(seg)
                if (hasValidStreams(res)) return@coroutineScope res
            }
            null
        }

        body = trySegments(selectCandidates(activeMapping))
        if (body == null && lazyMappingProvider != null) {
            awaitedLazyMapping = true
            activeMapping = lazyMappingProvider()
            val extraSegs = selectCandidates(activeMapping).filterNot { attemptedSegs.contains(it) }
            if (extraSegs.isNotEmpty()) {
                body = trySegments(extraSegs)
            }
        }
        if (body.isNullOrBlank()) return emptyList()
        val mapping = activeMapping

        return try {
            val json = JSONObject(body)
            val arr = json.optJSONArray("streams") ?: return emptyList()

            val directHttpCount = (0 until arr.length()).count { idx ->
                val obj = arr.optJSONObject(idx) ?: return@count false
                val u = obj.optString("url").trim()
                u.startsWith("http", true) &&
                    !Regex("/redirect\\?p=|donation\\.html|discord\\.gg|hubdrive\\.|gdflix\\.|vcloud\\.|filepress\\.|mixdrop\\.|streamtape\\.|doodstream\\.|fyvio\\.[^/]+\\.qzz\\.io|songoku\\.qzz\\.io", RegexOption.IGNORE_CASE).containsMatchIn(u)
            }
            val hubCloudTargets = if (directHttpCount < 2) {
                (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val u = obj.optString("url").trim()
                    val ext = obj.optString("externalUrl").trim()
                    if (u.isBlank() && ext.startsWith("http", true) && Regex("hubcloud\\.", RegexOption.IGNORE_CASE).containsMatchIn(ext)) {
                        idx to ext
                    } else null
                }.take(4)
            } else emptyList()
            val resolvedHubCloudUrls = if (hubCloudTargets.isNotEmpty()) {
                coroutineScope {
                    hubCloudTargets.map { (idx, extUrl) ->
                        async { idx to resolveHubCloudDirectUrl(extUrl) }
                    }.awaitAll().mapNotNull { (idx, resolved) -> resolved?.let { idx to it } }.toMap()
                }
            } else emptyMap()

            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    val name = s.optString("name")
                    val title = s.optString("title").ifBlank { s.optString("description") }
                    val hintsObj = s.optJSONObject("behaviorHints")
                    val filename = hintsObj?.optString("filename").orEmpty()
                    val bingeGroup = hintsObj?.optString("bingeGroup").orEmpty()
                    var rawUrl = s.optString("url").trim().ifBlank { resolvedHubCloudUrls[i].orEmpty() }
                    val urlExtractedFilename = extractDecodedUrlFilename(rawUrl)
                    val decodedUrlLangHint = runCatching {
                        java.net.URLDecoder.decode(rawUrl, "UTF-8").replace(Regex("[/_.-]+"), " ")
                    }.getOrDefault("")
                    val combined = listOf(name, title, filename, bingeGroup, rawUrl)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")

                    if (!isStreamMetadataMatchingTarget(target, filename, title, name, mapping, rawUrl)) {
                        continue
                    }

                    // Handle /extract/?url= redirect wrappers and rewrite internal dotless container hosts to hd.plavio.site
                    Regex("/extract/\\?(?:[^#]*&)?url=([^&#]+)", RegexOption.IGNORE_CASE).find(rawUrl)?.let { m ->
                        try {
                            val unwrapped = java.net.URLDecoder.decode(m.groupValues[1], "UTF-8").trim()
                            if (unwrapped.startsWith("http", true)) rawUrl = unwrapped
                        } catch (_: Exception) {
                        }
                    }
                    if (Regex("^https?://[^./]*plaviohd[^/]*/", RegexOption.IGNORE_CASE).containsMatchIn(rawUrl)) {
                        rawUrl = rawUrl.replaceFirst(
                            Regex("^https?://[^/]+", RegexOption.IGNORE_CASE),
                            "https://hd.plavio.site"
                        )
                    }

                    // Extract BitTorrent infoHash / magnet URI if no direct HTTP URL (Torrentio, MediaFusion, TorrentsDB, Comet, Torz, etc.)
                    val rawInfoHash = s.optString("infoHash").trim().ifBlank {
                        Regex("btih:([a-zA-Z0-9]{32,40})", RegexOption.IGNORE_CASE)
                            .find(rawUrl)?.groupValues?.getOrNull(1).orEmpty()
                    }
                    val hexHash = normalizeInfoHashToHex(rawInfoHash)

                    val quality = when {
                        Regex("2160p|4k|uhd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "4K"
                        Regex("1080p|fhd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "1080p"
                        Regex("720p|hd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "720p"
                        Regex("480p|sd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "480p"
                        else -> "HD"
                    }
                    val lang = detectAudioLanguageLabel("$combined $urlExtractedFilename $decodedUrlLangHint", addon.name)
                    val seedersCount = Regex("(?:👤|🌱|seeders?:?)\\s*(\\d+)", RegexOption.IGNORE_CASE)
                        .find(combined)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    val hintsVideoSize = hintsObj?.optLong("videoSize", -1L)?.takeIf { it > 0L }
                    val hintsDurationSec = hintsObj?.optLong("duration", -1L)?.takeIf { it > 0L }
                    val sizeMatch = Regex("(\\d+(?:\\.\\d+)?\\s*(?:GB|MB|GiB|MiB))", RegexOption.IGNORE_CASE)
                        .find(combined)?.groupValues?.getOrNull(1)
                        ?: hintsVideoSize?.let { formatScraperBytesLabel(it) }
                    val isHevc = Regex("h\\.?265|hevc|x265|10\\s*-?bit", RegexOption.IGNORE_CASE).containsMatchIn(combined)
                    val cleanUrlPath = rawUrl.substringBefore("?").lowercase()
                    val isExplicitMkvLabel = filename.endsWith(".mkv", true) ||
                        cleanUrlPath.endsWith(".mkv") ||
                        cleanUrlPath.endsWith(".avi") ||
                        (!rawUrl.contains(".m3u8", true) && Regex("(?<![a-z0-9])(mkv|remux|dts|truehd)(?![a-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn("$title $name $filename"))
                    val isExplicitMp4 = cleanUrlPath.endsWith(".mp4") || cleanUrlPath.endsWith(".m4v") ||
                        (!isExplicitMkvLabel && rawUrl.contains("pixeldrain.", true)) ||
                        (filename.endsWith(".mp4", true) && !cleanUrlPath.endsWith(".mkv"))
                    val isMkv = !isExplicitMp4 && isExplicitMkvLabel

                    val displayBase = title.ifBlank { filename }.ifBlank { name }.ifBlank { "${addon.name} Stream" }
                        .replace("\n", " · ")
                    val labelLine = if (displayBase.length <= 108) {
                        displayBase
                    } else if (!lang.equals("Original", true) && !displayBase.contains(lang.substringBefore(" "), ignoreCase = true)) {
                        "${displayBase.take(86)} · $lang"
                    } else {
                        displayBase.take(108)
                    }

                    if (hexHash.isNotBlank() && (rawUrl.isBlank() || rawUrl.startsWith("magnet:", true))) {
                        if (!prefs.isAllowP2pEnabled()) continue
                        val fileIdx = s.optInt("fileIdx", -1)
                        val trackers = extractTrackersFromStream(s, rawUrl)
                        val p2pUrl = buildString {
                            append("inbuilt-torrent://stream?infoHash=$hexHash&p2p=1&prebufferMb=4")
                            if (fileIdx >= 0) append("&fileIdx=$fileIdx")
                            if (target.item.mediaType == MediaType.TV) {
                                append("&season=$season&episode=$episode")
                                mapping.absoluteEpisode?.let { append("&absEp=$it") }
                                if (mapping.altSeason != null && mapping.altEpisode != null) {
                                    append("&altSeason=${mapping.altSeason}&altEp=${mapping.altEpisode}")
                                }
                            }
                            if (trackers.isNotEmpty()) append("&tr=${encode(trackers.joinToString(","))}")
                            if (isMkv) append("&remux=1")
                            if (isHevc) append("&hevc=1")
                            val firstLang = lang.split("/").firstOrNull()?.trim()
                            if (!firstLang.isNullOrBlank() && !firstLang.equals("Original", true)) {
                                append("&lang=${encode(firstLang)}")
                            }
                        }
                        add(
                            StreamSource(
                                id = "p2p-${addon.id}-$hexHash-$i",
                                providerName = addon.name,
                                label = labelLine,
                                quality = quality,
                                url = p2pUrl,
                                format = "mp4",
                                audioLanguage = lang,
                                sizeLabel = sizeMatch,
                                isDirectPlayable = false,
                                isVerified = (seedersCount ?: 0) >= 10,
                                note = "P2P · ${addon.name}",
                                seeders = seedersCount,
                                isP2P = true
                            )
                        )
                        continue
                    }

                    if (rawUrl.isBlank() || !rawUrl.startsWith("http", ignoreCase = true)) continue

                    // Skip HTML donation/landing pages, unplayable file-locker landing pages, dead Cloudflare-403 workers,
                    // and IP-locked Worker tokens (media.satella.online returns client_network_mismatch in zero-backend mode).
                    if (Regex("/redirect\\?p=|donation\\.html|discord\\.gg|hubdrive\\.|gdflix\\.|vcloud\\.|filepress\\.|mixdrop\\.|streamtape\\.|doodstream\\.|fyvio\\.[^/]+\\.qzz\\.io|songoku\\.qzz\\.io", RegexOption.IGNORE_CASE).containsMatchIn(rawUrl)) {
                        continue
                    }
                    if (prefs.isZeroBackendMode() && Regex("media\\.satella\\.online", RegexOption.IGNORE_CASE).containsMatchIn(rawUrl)) {
                        continue
                    }
                    if (Regex("hubcloud\\.mov", RegexOption.IGNORE_CASE).containsMatchIn(rawUrl) &&
                        !Regex("workers\\.dev|pixeldrain|fsl\\.gigabytes|r2\\.dev|cdn", RegexOption.IGNORE_CASE).containsMatchIn(rawUrl)
                    ) {
                        continue
                    }
                    if (com.ariful.euthopiar.player.PlayerPlaybackNetworking.isStreamUrlLikelyExpired(rawUrl)) {
                        continue
                    }

                    // Convert pixeldrain web page URL to direct file download URL
                    Regex("^https?://pixeldrain\\.(?:com|dev|net)/u/([a-zA-Z0-9_-]+)", RegexOption.IGNORE_CASE)
                        .find(rawUrl)?.groupValues?.getOrNull(1)?.let { pdId ->
                            rawUrl = "https://pixeldrain.com/api/file/$pdId?download"
                        }

                    val headersMap = mutableMapOf<String, String>()
                    s.optJSONObject("headers")?.let { topH ->
                        val keys = topH.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = topH.optString(k)
                            if (v.isNotBlank()) headersMap[k] = v
                        }
                    }
                    s.optJSONObject("behaviorHints")
                        ?.optJSONObject("proxyHeaders")
                        ?.optJSONObject("request")
                        ?.let { hObj ->
                            val keys = hObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val v = hObj.optString(k)
                                if (v.isNotBlank()) headersMap[k] = v
                            }
                        }

                    val cleanPath = rawUrl.substringBefore("?").lowercase()
                    val isHls = rawUrl.contains(".m3u8", ignoreCase = true) ||
                        cleanPath.endsWith(".m3u8") ||
                        cleanPath.contains("/m3u8") ||
                        cleanPath.contains("chunklist") ||
                        cleanPath.endsWith("/master.txt") ||
                        cleanPath.endsWith("/playlist.txt") ||
                        (cleanPath.endsWith(".txt") && (rawUrl.contains("ferb.st", ignoreCase = true) || Regex("\\bhls\\b", RegexOption.IGNORE_CASE).containsMatchIn(combined)))
                    val isDash = rawUrl.contains(".mpd", ignoreCase = true) || cleanPath.contains("/manifest.mpd")
                    val detectedFormat = when {
                        isHls -> "hls"
                        isDash -> "dash"
                        cleanPath.endsWith(".mkv") -> "mkv"
                        cleanPath.endsWith(".webm") -> "webm"
                        cleanPath.endsWith(".mp4") || cleanPath.endsWith(".m4v") -> "mp4"
                        else -> "" // Leave blank so ExoPlayer + DisguisedHlsDataSource auto-detects .txt HLS or extensionless files
                    }

                    val finalUrl = wrapStreamProxyIfNeeded(
                        rawUrl = rawUrl,
                        headers = headersMap,
                        forceRemux = false,
                        isHevc = isHevc,
                        preferredAudioLang = lang.split("/").firstOrNull()?.trim()
                    )

                    val isStravoOrMoviebox = addon.id.contains("stravo", true) ||
                        addon.id.contains("hyper", true) ||
                        addon.manifestUrl.contains("stravo.site", true) ||
                        rawUrl.contains("hakunaymatata.", true)
                    val isFutureUnreleased = isTargetUnreleasedOrFuture(target)
                    // Stravo/Hyper omit behaviorHints.filename on many REAL working MP4s (e.g. Demon Slayer S1E1 HTTP 200).
                    // Only require a verifiable filename when the title is unreleased/future to block wrong-movie fakes.
                    if (isStravoOrMoviebox && isFutureUnreleased && filename.isBlank() && urlExtractedFilename.isBlank()) {
                        continue
                    }
                    // Unreleased future movies never legitimately exist as clean Hotstar/Netflix/Prime WEB-DL OTT rips (catches CNCVerse fake NetMirror links)
                    if (isFutureUnreleased && target.item.mediaType == MediaType.MOVIE &&
                        Regex("\\b(hotstar|jiocinema|netflix|prime\\s*video|amzn|dsnp|zee5|sonyliv)\\b", RegexOption.IGNORE_CASE)
                            .containsMatchIn("$filename $urlExtractedFilename $title $name")
                    ) {
                        continue
                    }
                    // Skip cleartext raw-IP HTTP links for unreleased titles or unverified bridges
                    if (isFutureUnreleased && Regex("^http://\\d+\\.\\d+\\.\\d+\\.\\d+").containsMatchIn(rawUrl)) {
                        continue
                    }

                    val displayProviderName = if (isPlavio) "PLAVIO HD" else addon.name
                    val sizeGbNum = hintsVideoSize?.let { it / (1024.0 * 1024.0 * 1024.0) }
                        ?: sizeMatch?.let { sz ->
                            val num = Regex("([0-9]+(?:\\.[0-9]+)?)").find(sz)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                            if (num == null) null else if (sz.contains("mb", true) || sz.contains("mib", true)) num / 1024.0 else num
                        }
                    // Reject short clips / trailers (<8 min or tiny single-file movie clips disguised as "Full Movie")
                    val minMovieMb = if (isLikelyAnimeItem(target.item)) 35.0 else 65.0
                    if (target.item.mediaType == MediaType.MOVIE) {
                        if (hintsDurationSec != null && hintsDurationSec < 480L) {
                            continue
                        }
                        if (!isHls && !isDash && sizeGbNum != null && sizeGbNum > 0.0 && (sizeGbNum * 1024.0) < minMovieMb) {
                            continue
                        }
                    } else {
                        // Reject short TV clips/promos/recaps (e.g. 3-minute CID clips disguised as full episodes)
                        if (hintsDurationSec != null && hintsDurationSec in 1L..419L) {
                            continue
                        }
                        if (!isHls && !isDash && sizeGbNum != null && sizeGbNum > 0.0 && (sizeGbNum * 1024.0) < 35.0) {
                            continue
                        }
                    }
                    val genericTitleCheck = Regex("^(?:\\p{So}|\\s|\\d+|p|hd|fhd|uhd|4k|original|audio|mp4|dash|hls|gb|mb|•|\\[|\\]|-)+$", RegexOption.IGNORE_CASE)
                    val hasVerifiableTitle = filename.isNotBlank() || urlExtractedFilename.isNotBlank() || (
                        Regex("[a-zA-Z]{3,}").containsMatchIn(title) &&
                            !genericTitleCheck.matches(title.substringBefore("\n").trim())
                        )
                    val tvHasEpisodeTag = target.item.mediaType != MediaType.TV ||
                        Regex("(?:s\\d{1,2}\\s*e\\d{1,3}|season\\s*\\d+|ep(?:isode)?\\s*\\d+|\\b\\d{1,2}x\\d{1,3}\\b)", RegexOption.IGNORE_CASE)
                            .containsMatchIn("$filename $urlExtractedFilename $title $name")
                    val maxVerifiedGb = if (addon.id.equals("stremio-hdhub", true)) 12.0 else 7.5
                    val fastPlayableVerified = !isStravoOrMoviebox &&
                        hasVerifiableTitle &&
                        tvHasEpisodeTag &&
                        (sizeGbNum == null || sizeGbNum <= maxVerifiedGb)

                    add(
                        StreamSource(
                            id = "stremio-${addon.id}-$i",
                            providerName = displayProviderName,
                            label = labelLine,
                            quality = quality,
                            url = finalUrl,
                            format = detectedFormat,
                            audioLanguage = lang,
                            sizeLabel = sizeMatch,
                            isDirectPlayable = true,
                            isVerified = fastPlayableVerified,
                            headers = headersMap,
                            note = if (isPlavio) "PLAVIO HD · Direct" else "Stremio · ${addon.name}",
                            seeders = seedersCount,
                            isP2P = false
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun resolveHubCloudDirectUrl(hubCloudUrl: String): String? {
        val clean = hubCloudUrl.trim()
        if (!clean.contains("hubcloud.", ignoreCase = true)) return null
        return withTimeoutOrNull(2_800L) {
            val hop1Html = getText(clean, 3) ?: return@withTimeoutOrNull null
            val hop1Regex1 = Regex("""var\s+url\s*=\s*['"](https?://[^'"]+)['"]""", RegexOption.IGNORE_CASE)
            val hop1Regex2 = Regex("""href\s*=\s*['"](https?://[^'"]*hubcloud\.php[^'"]+)['"]""", RegexOption.IGNORE_CASE)
            val hop2Url = hop1Regex1.find(hop1Html)?.groupValues?.getOrNull(1)
                ?: hop1Regex2.find(hop1Html)?.groupValues?.getOrNull(1)
                ?: return@withTimeoutOrNull null
            val hop2Html = getText(hop2Url, 3) ?: return@withTimeoutOrNull null
            val hrefRegex = Regex("""href\s*=\s*['"](https?://[^'"]+)['"]""", RegexOption.IGNORE_CASE)
            val candidates = hrefRegex.findAll(hop2Html)
                .map { it.groupValues[1].trim() }
                .filter { u ->
                    !u.contains("jsdelivr", true) &&
                        !u.contains("cloudflare.com/cdn", true) &&
                        !u.contains("bootstrap", true) &&
                        !u.contains("hubcloud.php", true) &&
                        Regex("""workers\.dev|r2\.cloudflarestorage\.com|r2\.dev|hubfilesserver|fsl\.gigabytes|pixeldrain\.(?:com|dev|net)|\.mkv(?:\?|$)|\.mp4(?:\?|$)""", RegexOption.IGNORE_CASE).containsMatchIn(u)
                }
                .toList()
            candidates.firstOrNull { u ->
                u.contains("workers.dev", true) || u.contains("r2.", true) || u.contains("hubfilesserver", true) || u.contains("fsl.", true)
            } ?: candidates.firstOrNull()
        }
    }

    private suspend fun queryCatalogSearchStremioAddon(
        addon: ProviderConfig,
        cleanBase: String,
        querySuffix: String,
        target: ServerPickerTarget,
        catalogId: String,
        season: Int,
        episode: Int
    ): List<StreamSource> {
        val stremioType = if (target.item.mediaType == MediaType.TV) "series" else "movie"
        val cleanTitle = target.item.title
            .replace(Regex("[:\\-–—/]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanTitle.isBlank()) return emptyList()

        val targetYearInt = target.item.releaseDate.take(4).toIntOrNull()
        val cachedAlts = sharedAnimeAltTitlesCache["${target.item.mediaType.value}:${target.item.id}"].orEmpty()
        val altCleanTitles = (listOf(cleanTitle) + cachedAlts.map {
            it.replace(Regex("[:\\-–—/]+"), " ").replace(Regex("\\s+"), " ").trim()
        }).filter { it.isNotBlank() }.distinct()
        val targetTokenSets = altCleanTitles.map { q ->
            q.lowercase()
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length >= 2 && it !in setOf("the", "and", "for", "with", "part", "season", "movie", "film") }
        }.filter { it.isNotEmpty() }.distinct()
        val targetNorms = altCleanTitles.map { it.lowercase().replace(Regex("[^a-z0-9]"), "") }.filter { it.isNotBlank() }.toSet()
        val targetNorm = targetNorms.firstOrNull().orEmpty()

        val targetSeqNum = extractSequelNumber(cleanTitle)

        fun titleMatches(candidateName: String, releaseInfo: String = ""): Boolean {
            val candNorm = candidateName.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (candNorm.isBlank()) return false
            val yearText = "$releaseInfo $candidateName"
            if (targetYearInt != null) {
                val cYear = Regex("\\b(19\\d{2}|20\\d{2})\\b").find(yearText)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (cYear != null) {
                    if (target.item.mediaType == MediaType.TV && season > 1) {
                        if (cYear < targetYearInt - 1) return false
                    } else if (kotlin.math.abs(targetYearInt - cYear) > 1) {
                        return false
                    }
                }
            }
            if (target.item.mediaType == MediaType.TV) {
                val declaredSeason = Regex("\\bseason\\s*0*(\\d{1,2})\\b|\\b(\\d+)(?:st|nd|rd|th)\\s*season\\b", RegexOption.IGNORE_CASE)
                    .find(candidateName)
                    ?.let { m -> (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull() }
                if (declaredSeason != null && declaredSeason != season && !Regex("\\bseason\\s*$declaredSeason\\b", RegexOption.IGNORE_CASE).containsMatchIn(cleanTitle)) {
                    return false
                }
            } else {
                val candSeq = extractSequelNumber(candidateName)
                if (targetSeqNum != null && candSeq != null && candSeq != targetSeqNum) return false
                if (targetSeqNum == null && candSeq != null && candSeq > 1) return false
            }
            if (candNorm in targetNorms) return true
            if (targetTokenSets.isEmpty()) return false
            val candSpaced = candidateName.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim()
            return targetTokenSets.any { tokens ->
                val matched = tokens.count { tok -> Regex("\\b${Regex.escape(tok)}\\b").containsMatchIn(candSpaced) }
                val required = if (tokens.size <= 3) tokens.size else maxOf(2, (tokens.size * 4) / 5)
                matched >= required
            }
        }

        suspend fun fetchMetasForQuery(qTitle: String, typeSeg: String): JSONArray? {
            val catalogUrl = "$cleanBase/catalog/$typeSeg/$catalogId/search=${encode(qTitle)}.json$querySuffix"
            val body = sharedStremioBodyCache[catalogUrl]?.takeIf {
                System.currentTimeMillis() - it.first < STREMIO_CACHE_TTL_MS
            }?.second ?: getText(catalogUrl, 9)
                ?.also { sharedStremioBodyCache[catalogUrl] = System.currentTimeMillis() to it }
            val metas = body?.let { runCatching { JSONObject(it).optJSONArray("metas") }.getOrNull() }
            return metas?.takeIf { it.length() > 0 }
        }

        var catType = stremioType
        var metas: JSONArray? = null
        for (q in altCleanTitles.take(2)) {
            val primaryMetas = fetchMetasForQuery(q, stremioType)
            if (primaryMetas != null) {
                catType = stremioType
                metas = primaryMetas
                break
            }
            if (stremioType == "series") {
                val mvMetas = fetchMetasForQuery(q, "movie")
                if (mvMetas != null) {
                    catType = "movie"
                    metas = mvMetas
                    break
                }
            }
        }
        if (metas == null) return emptyList()

        val matchingMetas = try {
            buildList {
                for (i in 0 until metas.length()) {
                    val m = metas.optJSONObject(i) ?: continue
                    val id = m.optString("id").trim()
                    val name = m.optString("name").trim()
                    val rel = m.optString("releaseInfo")
                    if (id.isNotBlank() && titleMatches(name, rel)) {
                        val isExact = name.lowercase().replace(Regex("[^a-z0-9]"), "") in targetNorms
                        val seasonHit = if (target.item.mediaType == MediaType.TV && season > 1 &&
                            Regex("\\bseason\\s*0*$season\\b|\\b$season(?:nd|rd|th)\\s*season\\b", RegexOption.IGNORE_CASE).containsMatchIn(name)
                        ) 0 else 1
                        add(Triple(id, name, (if (isExact) 0 else 2) + seasonHit))
                    }
                }
            }.sortedBy { it.third }.map { it.first to it.second }.distinctBy { it.first }.take(2)
        } catch (_: Exception) {
            return emptyList()
        }
        if (matchingMetas.isEmpty()) return emptyList()

        val out = coroutineScope {
            matchingMetas.map { (metaId, metaDisplayName) ->
                async {
                    val perMetaOut = mutableListOf<StreamSource>()
                    var streamTargetId: String? = metaId
                    if (target.item.mediaType == MediaType.TV) {
                        val metaUrl = "$cleanBase/meta/$catType/${encode(metaId)}.json$querySuffix"
                        val metaBody = getText(metaUrl, 7)
                        if (!metaBody.isNullOrBlank()) {
                            runCatching {
                                val videos = JSONObject(metaBody).optJSONObject("meta")?.optJSONArray("videos")
                                if (videos != null && videos.length() > 0) {
                                    var matchedEpId: String? = null
                                    for (vIdx in 0 until videos.length()) {
                                        val v = videos.optJSONObject(vIdx) ?: continue
                                        val vSeason = v.optInt("season", 1)
                                        val vEp = v.optInt("episode", v.optInt("number", -1))
                                        val vId = v.optString("id").trim()
                                        if (vId.isNotBlank() && vSeason == season && vEp == episode) {
                                            matchedEpId = vId
                                            break
                                        }
                                        if (matchedEpId == null && vId.isNotBlank() && vEp == episode && season == 1) {
                                            matchedEpId = vId
                                        }
                                    }
                                    // Never fall back to bare metaId when videos list exists without target episode (prevents Episode 1 playback!)
                                    streamTargetId = matchedEpId
                                }
                            }
                        }
                    }
                    val targetEpId = streamTargetId ?: return@async perMetaOut
                    val streamUrl = "$cleanBase/stream/$catType/${encode(targetEpId)}.json$querySuffix"
                    val streamBody = getText(streamUrl, 9)
                    if (streamBody.isNullOrBlank()) return@async perMetaOut
                    runCatching {
                        val arr = JSONObject(streamBody).optJSONArray("streams") ?: return@runCatching
                        for (i in 0 until arr.length()) {
                            val s = arr.optJSONObject(i) ?: continue
                            val rawUrl = s.optString("url").trim()
                            if (rawUrl.isBlank() || !rawUrl.startsWith("http", true)) continue
                            if (prefs.isZeroBackendMode() && Regex("media\\.satella\\.online", RegexOption.IGNORE_CASE).containsMatchIn(rawUrl)) {
                                continue
                            }
                            val name = s.optString("name")
                            val title = s.optString("title").ifBlank { s.optString("description") }
                            val filename = s.optJSONObject("behaviorHints")?.optString("filename").orEmpty()
                            if (!isStreamMetadataMatchingTarget(target, filename = filename, title = title.ifBlank { metaDisplayName }, name = name, rawUrl = rawUrl)) {
                                continue
                            }
                            val combined = "$name $title $rawUrl"
                            val quality = when {
                                Regex("2160p|4k|uhd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "4K"
                                Regex("1080p|fhd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "1080p"
                                Regex("720p|hd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "720p"
                                Regex("480p|sd", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "480p"
                                else -> "1080p"
                            }
                            val lang = detectAudioLanguageLabel(combined, addon.name).let {
                                if (it == "Original" && Regex("\\bsub\\b", RegexOption.IGNORE_CASE).containsMatchIn(combined)) "Japanese"
                                else if (it == "Original" && Regex("\\bdub\\b", RegexOption.IGNORE_CASE).containsMatchIn(combined)) "English"
                                else it
                            }
                            val headersMap = mutableMapOf<String, String>()
                            s.optJSONObject("behaviorHints")?.optJSONObject("proxyHeaders")?.optJSONObject("request")?.let { hObj ->
                                val keys = hObj.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next()
                                    val v = hObj.optString(k)
                                    if (v.isNotBlank()) headersMap[k] = v
                                }
                            }
                            val isHls = rawUrl.contains(".m3u8", true) || rawUrl.contains("/m3u8", true) ||
                                Regex("\\bhls\\b", RegexOption.IGNORE_CASE).containsMatchIn(combined)
                            val cleanPath = rawUrl.substringBefore("?").lowercase()
                            val fmt = when {
                                isHls -> "hls"
                                cleanPath.endsWith(".mp4") -> "mp4"
                                else -> ""
                            }
                            val finalUrl = wrapStreamProxyIfNeeded(rawUrl, headersMap, forceRemux = false, isHevc = false, preferredAudioLang = lang)
                            perMetaOut.add(
                                StreamSource(
                                    id = "stremio-${addon.id}-${perMetaOut.size}-$i",
                                    providerName = addon.name,
                                    label = title.ifBlank { name }.ifBlank { "${addon.name} · $quality" }.replace("\n", " · ").take(108),
                                    quality = quality,
                                    url = finalUrl,
                                    format = fmt,
                                    audioLanguage = lang,
                                    isDirectPlayable = true,
                                    isVerified = true,
                                    headers = headersMap,
                                    note = "Stremio · ${addon.name}",
                                    isP2P = false
                                )
                            )
                        }
                    }
                    perMetaOut
                }
            }.awaitAll().flatten()
        }
        return out.distinctBy { it.url }
    }

    private suspend fun fetchCloudStreamPluginsForRepo(
        repo: ProviderConfig,
        forceRefresh: Boolean = false
    ): List<CloudStreamPluginMeta> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            sharedCsPluginCache[repo.manifestUrl]?.let { (fetchedAt, cached) ->
                if (now - fetchedAt < 15 * 60 * 1000L && cached.isNotEmpty()) return cached
            }
        }
        val discovered = mutableListOf<CloudStreamPluginMeta>()
        val seen = mutableSetOf<String>()

        fun addPluginObj(obj: JSONObject?) {
            if (obj == null) return
            if (obj.optInt("status", 1) == 0) return
            val name = obj.optString("name").ifBlank { obj.optString("internalName") }.trim()
            if (name.isBlank() || !seen.add(name.lowercase())) return
            val tvArr = obj.optJSONArray("tvTypes")
            val tvTypes = buildList {
                if (tvArr != null) {
                    for (i in 0 until tvArr.length()) {
                        val t = tvArr.optString(i).trim()
                        if (t.isNotBlank()) add(t)
                    }
                }
            }
            if (tvTypes.any { it.equals("NSFW", true) }) return
            discovered.add(
                CloudStreamPluginMeta(
                    name = name,
                    tvTypes = tvTypes,
                    language = obj.optString("language", "")
                )
            )
        }

        val rootText = getText(repo.manifestUrl, 6)
        if (!rootText.isNullOrBlank()) {
            val clean = rootText.trim().removePrefix("\uFEFF")
            try {
                if (clean.startsWith("[")) {
                    val arr = JSONArray(clean)
                    for (i in 0 until arr.length()) addPluginObj(arr.optJSONObject(i))
                } else if (clean.startsWith("{")) {
                    val rootObj = JSONObject(clean)
                    rootObj.optJSONArray("extensions")?.let { arr ->
                        for (i in 0 until arr.length()) addPluginObj(arr.optJSONObject(i))
                    }
                    val listsArr = rootObj.optJSONArray("pluginLists")
                    if (listsArr != null) {
                        val listUrls = buildList {
                            for (i in 0 until minOf(3, listsArr.length())) {
                                val u = listsArr.optString(i).trim()
                                if (u.startsWith("http", true)) add(u)
                            }
                        }
                        listUrls.forEach { listUrl ->
                            val listBody = getText(listUrl, 5)
                            if (!listBody.isNullOrBlank()) {
                                val trimmedList = listBody.trim().removePrefix("\uFEFF")
                                if (trimmedList.startsWith("[")) {
                                    val arr = JSONArray(trimmedList)
                                    for (i in 0 until arr.length()) addPluginObj(arr.optJSONObject(i))
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        val finalPlugins = if (discovered.isNotEmpty()) {
            discovered
        } else {
            listOf(
                CloudStreamPluginMeta(
                    name = repo.name.substringBefore(" (").trim().ifBlank { repo.name },
                    tvTypes = listOf("Movie", "TvSeries", "Anime"),
                    language = repo.tags.firstOrNull().orEmpty()
                )
            )
        }
        if (discovered.isNotEmpty()) {
            sharedCsPluginCache[repo.manifestUrl] = now to finalPlugins
        } else if (sharedCsPluginCache[repo.manifestUrl] == null) {
            sharedCsPluginCache[repo.manifestUrl] = now to finalPlugins
        }
        return if (discovered.isNotEmpty()) finalPlugins else sharedCsPluginCache[repo.manifestUrl]?.second ?: finalPlugins
    }

    suspend fun fetchRepoPluginsForDisplay(provider: ProviderConfig): List<RepoPluginDisplayItem> = withContext(Dispatchers.IO) {
        when (provider.kind) {
            ProviderKind.CLOUDSTREAM -> {
                fetchCloudStreamPluginsForRepo(provider).mapIndexed { idx, p ->
                    RepoPluginDisplayItem(
                        id = "${provider.id}-cs-$idx",
                        name = p.name,
                        description = if (p.tvTypes.isNotEmpty()) p.tvTypes.joinToString(" · ") else "CloudStream Plugin",
                        languages = listOfNotNull(p.language.takeIf { it.isNotBlank() }),
                        types = p.tvTypes,
                        enabled = true
                    )
                }
            }
            ProviderKind.NUVIO -> {
                val now = System.currentTimeMillis()
                sharedNuvioPluginDisplayCache[provider.manifestUrl]?.let { (fetchedAt, cached) ->
                    if (now - fetchedAt < 15 * 60 * 1000L && cached.isNotEmpty()) return@withContext cached
                }
                val manifest = nuvioEngine().fetchManifest(provider.manifestUrl)
                val parsed = manifest?.scrapers?.mapIndexed { i, s ->
                    RepoPluginDisplayItem(
                        id = s.id.ifBlank { "${provider.id}-$i" },
                        name = s.name.ifBlank { s.id },
                        description = s.description,
                        languages = s.contentLanguage,
                        types = s.supportedTypes,
                        enabled = s.enabled
                    )
                }.orEmpty()
                if (parsed.isNotEmpty()) {
                    sharedNuvioPluginDisplayCache[provider.manifestUrl] = now to parsed
                }
                parsed
            }
            else -> emptyList()
        }
    }

    private fun mapCloudStreamReposToCandidates(
        reposWithPlugins: List<Pair<ProviderConfig, List<CloudStreamPluginMeta>>>,
        candidates: List<StreamSource>,
        mediaType: MediaType,
        isAnimeMedia: Boolean
    ): List<StreamSource> {
        val playable = candidates.filter { src ->
            !src.id.startsWith("cs-", ignoreCase = true) &&
                src.url.isNotBlank() &&
                !src.format.equals("embed", true) &&
                !src.format.equals("youtube", true)
        }
        if (playable.isEmpty() || reposWithPlugins.isEmpty()) return emptyList()

        val usedUrls = mutableSetOf<String>()
        fun pickCandidate(predicate: (StreamSource) -> Boolean): StreamSource? {
            val fresh = playable.firstOrNull { !usedUrls.contains(it.url) && predicate(it) }
                ?: playable.firstOrNull(predicate)
                ?: playable.firstOrNull()
            if (fresh != null) usedUrls.add(fresh.url)
            return fresh
        }

        val hindiRegex = Regex(
            "hindi|desi|bolly|hdhub|multimovies|hindmovie|moviesmod|4khdhub|fourkhd|filmy|movies4u|allmovieland|moviebox|vegamovies|netmirror|mkvcinemas|cinestream|moviesdrive|xdmovies|toonhub|toonstream|toonworld|toonplay|animesalt|animedekho|animeworld|animedubhindi|watchanimeworld|rareanimes|floxanime|alldubz|themoviesflix|hdplay4u|cinedoz|hindidrama|dooflix|castle|streamflix|mp4moviez|movipk|uhdmovies|cinevood|einthusan|plavio|palvio",
            RegexOption.IGNORE_CASE
        )
        val animePluginRegex = Regex(
            "anime|ani|toon|reanime|anilight|anikoto|anisuge|anichan|anidap|anihosts|anipm|aniwaves|gotaku|nineanime|raghav|animetsu|anivortex|ohli24|anizone|subdub|anikage|sorastream|hicine",
            RegexOption.IGNORE_CASE
        )
        val bengaliRegex = Regex("bangla|bengali|bdix|redowan|joya9", RegexOption.IGNORE_CASE)
        val foreignPluginRegex = Regex(
            "tamil|telugu|malayalam|kannada|punjabi|marathi|french|vostfr|spanish|latino|italian|portuguese|german|turkish|arabic|indonesian|ukrainian|korean|russian|tamilblasters|tamilmv|isaidub|mallumv|dvdplay|kisskh",
            RegexOption.IGNORE_CASE
        )
        val allowedPluginLangs = if (isAnimeMedia) {
            setOf("", "en", "hi", "bn", "ba", "all", "multi", "ja")
        } else {
            setOf("", "en", "hi", "bn", "ba", "all", "multi")
        }

        val out = mutableListOf<StreamSource>()
        for ((repo, plugins) in reposWithPlugins) {
            val compatible = plugins.filter { p ->
                val low = p.name.lowercase()
                val langLow = p.language.lowercase().trim()
                if (Regex("\\b(iptv|livetv|live\\s*tv|sport|cric|radio|tv\\s*channels?)\\b", RegexOption.IGNORE_CASE).containsMatchIn(low)) {
                    false
                } else if (foreignPluginRegex.containsMatchIn(low) || (langLow.isNotBlank() && langLow !in allowedPluginLangs)) {
                    false
                } else if (p.tvTypes.isEmpty()) {
                    true
                } else if (isAnimeMedia && p.tvTypes.any { it.contains("anime", true) }) {
                    true
                } else if (mediaType == MediaType.TV) {
                    p.tvTypes.any { Regex("tvseries|movie|asian|drama|anime|cartoon", RegexOption.IGNORE_CASE).containsMatchIn(it) }
                } else {
                    p.tvTypes.any { Regex("movie|tvseries|asian|drama|anime|cartoon", RegexOption.IGNORE_CASE).containsMatchIn(it) }
                }
            }
            if (compatible.isEmpty()) continue

            var addedForRepo = 0
            for (plugin in compatible.take(5)) {
                if (addedForRepo >= 3) break
                val pLow = plugin.name.lowercase()
                val match = when {
                    bengaliRegex.containsMatchIn(pLow) ->
                        pickCandidate { !it.isP2P && it.isDirectPlayable && Regex("bengali|bangla|hindi|dual", RegexOption.IGNORE_CASE).containsMatchIn("${it.audioLanguage} ${it.label}") }
                    hindiRegex.containsMatchIn(pLow) ->
                        pickCandidate { !it.isP2P && it.isDirectPlayable && Regex("hindi|dual", RegexOption.IGNORE_CASE).containsMatchIn("${it.audioLanguage} ${it.label}") }
                    animePluginRegex.containsMatchIn(pLow) ->
                        pickCandidate { !it.isP2P && it.isDirectPlayable && Regex("hindi|bengali|english|japanese|anime|sub|dub", RegexOption.IGNORE_CASE).containsMatchIn("${it.audioLanguage} ${it.label}") }
                    else ->
                        pickCandidate { !it.isP2P && it.isDirectPlayable && !it.url.contains("remux=1", true) }
                } ?: continue
                addedForRepo += 1
                val slug = pLow.replace(Regex("[^a-z0-9]+"), "-").trim('-').take(24).ifBlank { "plugin" }
                out.add(
                    match.copy(
                        id = "cs-${repo.id}-$slug-$addedForRepo",
                        providerName = "${plugin.name} · CloudStream",
                        label = "${plugin.name} · ${match.label}",
                        note = "CloudStream · ${repo.name} · ${plugin.name}"
                    )
                )
            }
        }
        return out.take(48)
    }

    fun resolveStreamsProgressive(
        target: ServerPickerTarget,
        forceRefresh: Boolean = false
    ): Flow<StreamResolutionResult> = channelFlow {
        val item = target.item
        val season = target.seasonNumber ?: 1
        val episode = target.episodeNumber ?: 1
        val year = item.releaseDate.take(4)
        val disabledIds = prefs.getDisabledProviderIds()
        val customProviders = prefs.getCustomProviders()
        val hasAnimeTitleHint = Regex(
            "\\b(?:anime|doraemon|shinchan|naruto|boruto|one\\s*piece|bleach|dragon\\s*ball|jujutsu|demon\\s*slayer|kimetsu|attack\\s*on\\s*titan|solo\\s*leveling|chainsaw\\s*man|spy\\s*x\\s*family|death\\s*note)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(item.title)
        val isAnimeMedia = item.genreIds.contains(16) || item.originalLanguage.equals("ja", ignoreCase = true) || hasAnimeTitleHint
        val allowP2pForKey = prefs.isAllowP2pEnabled()
        val cacheKey = "${item.mediaType.value}:${item.id}:s${if (item.mediaType == MediaType.TV) season else 0}:e${if (item.mediaType == MediaType.TV) episode else 0}:p2p$allowP2pForKey"
        val cacheEntry = if (!forceRefresh) sharedResolvedStreamsCache[cacheKey] else null
        val cacheAgeMs = if (cacheEntry != null) System.currentTimeMillis() - cacheEntry.first else Long.MAX_VALUE
        if (cacheEntry != null && cacheEntry.second.sources.isNotEmpty() && cacheAgeMs < RESOLVED_STREAMS_STALE_TTL_MS) {
            send(cacheEntry.second.copy(plavioCompleted = true))
            if (cacheAgeMs < RESOLVED_STREAMS_FRESH_TTL_MS) {
                return@channelFlow
            }
        }

        val allNuvio = (DefaultProviders.NUVIO_REPOS + customProviders.filter { it.kind == ProviderKind.NUVIO })
            .filter { !disabledIds.contains(it.id) }
            .sortedBy { repo ->
                if (isAnimeMedia) {
                    when {
                        repo.id.contains("euthopiar-community", true) || repo.manifestUrl.contains("TheARCreactorGUY/Plugins", true) -> 0
                        repo.id.contains("anime-d3adlyrocket", true) -> 1
                        repo.id.contains("tapframe", true) -> 2
                        repo.id.contains("yoruix", true) -> 3
                        repo.tags.any { it.equals("Anime", true) } -> 4
                        repo.id.contains("d3adlyrocket-1", true) -> 5
                        repo.id.contains("cb-providers", true) -> 6
                        repo.id.contains("phisher", true) -> 7
                        else -> 8
                    }
                } else {
                    when {
                        repo.id.contains("euthopiar-community", true) || repo.manifestUrl.contains("TheARCreactorGUY/Plugins", true) -> 0
                        repo.id.contains("cb-providers", true) || repo.manifestUrl.contains("cb-providers", true) -> 1
                        repo.id.contains("d3adlyrocket-1", true) || repo.manifestUrl.contains("hindi-nuvio", true) -> 2
                        repo.id.contains("michat88", true) || repo.manifestUrl.contains("michat88", true) -> 3
                        repo.id.contains("all-in-one", true) -> 4
                        repo.id.contains("tapframe", true) -> 5
                        repo.id.contains("phisher", true) -> 6
                        repo.id.contains("yoruix", true) -> 7
                        repo.id.contains("anime-d3adlyrocket", true) -> 8
                        else -> 1
                    }
                }
            }
        val priorityBatchSize = if (isAnimeMedia) 4 else 3
        val hindiPriorityUrls = allNuvio.take(priorityBatchSize).map { it.manifestUrl }
        val generalUrls = allNuvio.drop(priorityBatchSize).map { it.manifestUrl }
        val allNuvioUrls = allNuvio.map { it.manifestUrl }

        val enabledCloudStream = (DefaultProviders.CLOUDSTREAM_REPOS + customProviders.filter { it.kind == ProviderKind.CLOUDSTREAM })
            .filter { !disabledIds.contains(it.id) }
            .sortedBy { repo ->
                if (!isAnimeMedia) 0 else when {
                    repo.id.contains("raghav", true) -> 0
                    repo.id.contains("allforu", true) -> 1
                    repo.id.contains("desi", true) -> 2
                    repo.id.contains("plaviohd", true) -> 3
                    repo.id.contains("phisher", true) -> 4
                    else -> 5
                }
            }

        val claimedNuvioScripts = ConcurrentHashMap.newKeySet<String>()
        val localNuvioEngine = nuvioEngine()

        val priorityAddonOrder = listOf(
            "stremio-plaviohd", "stremio-hdhub",
            "stremio-cncverse", "stremio-raghav-sources",
            "stremio-torrentio", "stremio-meteor", "stremio-stremthru-torz", "stremio-filtorrent",
            "stremio-pipe", "stremio-ytztvio", "stremio-peerflix", "stremio-torrentclaw",
            "stremio-aniscraper", "stremio-torrentsdb", "stremio-kodi-nyaa",
            "stremio-syncler-knaben", "stremio-weyd-solidtorrents", "stremio-kodi-bitsearch",
            "stremio-kodi-eztv", "stremio-stravo", "stremio-hyper"
        )
        val synclerWeydKodiIds = setOf(
            "stremio-syncler-knaben",
            "stremio-weyd-solidtorrents",
            "stremio-kodi-bitsearch",
            "stremio-kodi-nyaa",
            "stremio-kodi-eztv"
        )
        val fallbackTierDirectIds = setOf("stremio-stravo", "stremio-hyper")
        val deprecatedAddonHosts = setOf(
            "nuviostreams.hayd.uk", "webstreamr.hayd.uk", "webstreamrmbg",
            "bollywood-streams.onrender.com", "streamio-hianime.onrender.com",
            "ytztvio.onrender.com", "einthusan.asaddon.com",
            "desiflix.stremioaddon.workers.dev", "manifest.desitvhub.eu.org",
            "peerflix.mov"
        )
        val enabledStremio = (DefaultProviders.STREMIO_ADDONS + customProviders)
            .filter { addon ->
                addon.kind == ProviderKind.STREMIO &&
                    !disabledIds.contains(addon.id) &&
                    addon.category !in setOf("Catalogs", "Subtitles", "Music", "Live TV & Sports") &&
                    deprecatedAddonHosts.none { addon.manifestUrl.contains(it, true) || addon.id.contains(it, true) }
            }
            .sortedBy { addon ->
                val idx = priorityAddonOrder.indexOf(addon.id)
                if (idx >= 0) idx else priorityAddonOrder.size
            }
        val knownP2pStremioIds = setOf(
            "stremio-torrentio", "stremio-meteor", "stremio-stremthru-torz",
            "stremio-jackettio", "stremio-orion", "stremio-filtorrent",
            "stremio-pipe", "stremio-ytztvio", "stremio-peerflix",
            "stremio-torrentsdb", "stremio-torrentclaw", "stremio-aniscraper"
        )
        fun isP2pStremioAddon(addon: ProviderConfig): Boolean =
            addon.id in knownP2pStremioIds ||
                addon.category.equals("P2P", ignoreCase = true) ||
                addon.id.contains("torrent", ignoreCase = true) ||
                addon.manifestUrl.contains("torrentio", ignoreCase = true) ||
                addon.manifestUrl.contains("torrentsdb", ignoreCase = true) ||
                addon.manifestUrl.contains("jackettio", ignoreCase = true) ||
                addon.manifestUrl.contains("comet", ignoreCase = true)

        fun isStravoFallbackAddon(addon: ProviderConfig): Boolean =
            addon.id in fallbackTierDirectIds || addon.manifestUrl.contains("stravo.site", true)

        val directStremioAddons = enabledStremio.filter { addon ->
            // Include Raghav Anime catalog when item is Anime (series OR anime movie) or when genreIds wasn't passed
            if (!isAnimeMedia && !isLikelyAnimeItem(item) && item.genreIds.isNotEmpty() && addon.id.equals("stremio-raghav-sources", true)) {
                return@filter false
            }
            (addon.id !in synclerWeydKodiIds) &&
                !isStravoFallbackAddon(addon) &&
                !addon.id.equals("stremio-youtube-cinema", true) &&
                !isP2pStremioAddon(addon)
        }.sortedBy { addon ->
            com.ariful.euthopiar.engine.StreamAcceleratorEngine.hostScoreForSort(addon.manifestUrl)
        }
        val fallbackDirectStremioAddons = enabledStremio.filter { isStravoFallbackAddon(it) }
        val enabledCustomScrapers = enabledStremio.filter { it.id in synclerWeydKodiIds }
        val allowP2p = prefs.isAllowP2pEnabled()
        val hasActiveDebrid = prefs.getSettingBoolean("debrid_enabled", false) && (
            prefs.getSettingString("debrid_rd_key", "").isNotBlank() ||
                prefs.getSettingString("debrid_ad_key", "").isNotBlank() ||
                prefs.getSettingString("debrid_tb_key", "").isNotBlank()
            )
        val allowTorrentSources = allowP2p || hasActiveDebrid
        val torrentStremioAddons = if (allowTorrentSources) {
            enabledStremio.filter {
                it !in directStremioAddons &&
                    !isStravoFallbackAddon(it) &&
                    it.id !in synclerWeydKodiIds &&
                    !it.id.equals("stremio-youtube-cinema", true)
            }.sortedBy { addon ->
                com.ariful.euthopiar.engine.StreamAcceleratorEngine.hostScoreForSort(addon.manifestUrl)
            }
        } else {
            emptyList()
        }
        val plavioCompleted = AtomicBoolean(directStremioAddons.isEmpty())
        val directSourceArrived = CompletableDeferred<Unit>()
        val directWaveDone = CompletableDeferred<Unit>()

        val mutex = Mutex()
        val accumulatedSources = mutableListOf<StreamSource>()
        val accumulatedSubs = mutableListOf<SubtitleTrack>()

        fun normalizeSourceUrlKey(raw: String): String =
            raw.trim().substringBefore("#").lowercase()

        val blockedTubeRegex = Regex("youtube\\.com|youtu\\.be|youtube-nocookie\\.com|peertube|joinpeertube", RegexOption.IGNORE_CASE)
        suspend fun emitBatch(newSources: List<StreamSource>, newSubs: List<SubtitleTrack>, forceEmit: Boolean = false) {
            val allowedSources = newSources.filter {
                !it.format.equals("youtube", true) &&
                    !it.id.startsWith("yt-", true) &&
                    !it.id.startsWith("peertube-", true) &&
                    !blockedTubeRegex.containsMatchIn("${it.providerName} ${it.url}") &&
                    isAllowedStreamLanguage(it, isAnimeMedia, item.originalLanguage) &&
                    (allowTorrentSources || !it.isP2P)
            }
            if (allowedSources.any { !it.isP2P && it.isDirectPlayable && it.url.startsWith("http", ignoreCase = true) }) {
                directSourceArrived.complete(Unit)
            }
            if (!forceEmit && allowedSources.isEmpty() && newSubs.isEmpty()) return
            val snapshot = mutex.withLock {
                val existingUrlKeys = accumulatedSources.map { normalizeSourceUrlKey(it.url) }.toMutableSet()
                allowedSources.forEach { src ->
                    val uKey = normalizeSourceUrlKey(src.url)
                    if (uKey.isNotBlank() && existingUrlKeys.add(uKey)) {
                        accumulatedSources.add(src)
                    }
                }
                val existingSubUrls = accumulatedSubs.map { it.url }.toSet()
                newSubs.forEach { sub ->
                    if (!existingSubUrls.contains(sub.url)) {
                        accumulatedSubs.add(sub)
                    }
                }
                StreamResolutionResult(
                    sources = accumulatedSources.distinctBy { normalizeSourceUrlKey(it.url) },
                    subtitles = accumulatedSubs.distinctBy { it.url },
                    plavioCompleted = plavioCompleted.get()
                )
            }
            send(snapshot)
        }

        coroutineScope {
            // Resolve IMDb ID & Anime Kitsu ID in parallel so direct providers fire immediately
            val imdbJob = async { resolveImdbId(item) }
            val kitsuJob = if (isAnimeMedia) async { resolveAnimeKitsuId(item, item.imdbId) } else null
            val epMappingJob = if (item.mediaType == MediaType.TV) {
                async {
                    val resolvedImdb = imdbJob.await()
                    val base = resolveEpisodeMapping(item, resolvedImdb, season, episode)
                    val resolvedKitsu = kitsuJob?.await()
                    if (resolvedKitsu != null) base.copy(kitsuId = resolvedKitsu) else base
                }
            } else null

            // Wave 0 (Highest Priority): Fire PLAVIO HD IMMEDIATELY at t=0ms with tmdb: or cached IMDb,
            // and supply lazyMappingProvider so both Movies and TV automatically retry with tt<imdbId>/kitsu: once ready!
            val sharedLazyMapping: (suspend () -> EpisodeMappingInfo) = if (epMappingJob != null) {
                { epMappingJob.await() }
            } else {
                { EpisodeMappingInfo(imdbId = imdbJob.await(), kitsuId = kitsuJob?.await()) }
            }
            if (directStremioAddons.isNotEmpty()) {
                val plavioAddons = directStremioAddons.filter {
                    it.id.equals("stremio-plaviohd", true) || it.manifestUrl.contains("plavio", true)
                }
                val otherDirectAddons = directStremioAddons.filterNot { it in plavioAddons }
                if (plavioAddons.isEmpty()) {
                    plavioCompleted.set(true)
                } else {
                    launch {
                        val quickPair = coroutineScope {
                            val imdbD = async {
                                item.imdbId?.takeIf { it.startsWith("tt", true) }
                                    ?: sharedImdbCache["${item.mediaType.value}:${item.id}"]
                                    ?: withTimeoutOrNull(120L) { imdbJob.await() }
                            }
                            val kitsuD = async {
                                if (isAnimeMedia) withTimeoutOrNull(120L) { kitsuJob?.await() } else null
                            }
                            imdbD.await() to kitsuD.await()
                        }
                        val quickImdb = quickPair.first
                        val quickKitsu = quickPair.second
                        val initialEpMap = EpisodeMappingInfo(imdbId = quickImdb, kitsuId = quickKitsu)
                        try {
                            plavioAddons.map { addon ->
                                async {
                                    try {
                                        val list = queryStremioAddon(addon, target, quickImdb, initialEpMap, sharedLazyMapping, kitsuId = quickKitsu)
                                        if (list.isNotEmpty()) {
                                            emitBatch(list, emptyList(), forceEmit = true)
                                        }
                                    } catch (_: Exception) {
                                    }
                                }
                            }.awaitAll()
                        } finally {
                            plavioCompleted.set(true)
                            emitBatch(emptyList(), emptyList(), forceEmit = true)
                        }
                    }
                }

                if (otherDirectAddons.isNotEmpty()) {
                    launch {
                        try {
                            val resolvedPair = coroutineScope {
                                val imdbD = async {
                                    item.imdbId?.takeIf { it.startsWith("tt", true) }
                                        ?: sharedImdbCache["${item.mediaType.value}:${item.id}"]
                                        ?: withTimeoutOrNull(120L) { imdbJob.await() }
                                }
                                val kitsuD = async {
                                    if (isAnimeMedia) withTimeoutOrNull(120L) { kitsuJob?.await() } else null
                                }
                                imdbD.await() to kitsuD.await()
                            }
                            val resolvedImdb = resolvedPair.first
                            val resolvedKitsu = resolvedPair.second
                            val initialEpMap = EpisodeMappingInfo(imdbId = resolvedImdb, kitsuId = resolvedKitsu)
                            val (unhealthyDirect, healthyDirect) = otherDirectAddons.partition { addon ->
                                com.ariful.euthopiar.engine.StreamAcceleratorEngine.isHostCoolingDown(addon.manifestUrl) ||
                                    com.ariful.euthopiar.engine.StreamAcceleratorEngine.isHostPersistentlyUnhealthy(addon.manifestUrl)
                            }
                            val directGate = Semaphore(16)
                            healthyDirect.map { addon ->
                                async {
                                    directGate.withPermit {
                                        try {
                                            val list = queryStremioAddon(addon, target, resolvedImdb, initialEpMap, sharedLazyMapping, kitsuId = resolvedKitsu)
                                            if (list.isNotEmpty()) {
                                                plavioCompleted.set(true)
                                                emitBatch(list, emptyList(), forceEmit = true)
                                            }
                                        } catch (c: kotlinx.coroutines.CancellationException) {
                                            throw c
                                        } catch (_: Throwable) {
                                        }
                                    }
                                }
                            }.awaitAll()
                            if (unhealthyDirect.isNotEmpty()) {
                                val coldGate = Semaphore(3)
                                unhealthyDirect.map { addon ->
                                    async {
                                        coldGate.withPermit {
                                            try {
                                                val list = queryStremioAddon(addon, target, resolvedImdb, initialEpMap, sharedLazyMapping, kitsuId = resolvedKitsu)
                                                if (list.isNotEmpty()) {
                                                    plavioCompleted.set(true)
                                                    emitBatch(list, emptyList(), forceEmit = true)
                                                }
                                            } catch (c: kotlinx.coroutines.CancellationException) {
                                                throw c
                                            } catch (_: Throwable) {
                                            }
                                        }
                                    }
                                }.awaitAll()
                            }
                            emitBatch(emptyList(), emptyList(), forceEmit = true)
                        } catch (c: kotlinx.coroutines.CancellationException) {
                            throw c
                        } catch (_: Throwable) {
                        }
                    }
                }
            }

            // Inbuilt on-device QuickJS Nuvio Waves (zero backend)
            val instantDone = CompletableDeferred<Unit>()
            val fastDone = CompletableDeferred<Unit>()
            val quickNuvioImdbDeferred = async {
                item.imdbId?.takeIf { it.startsWith("tt", true) }
                    ?: sharedImdbCache["${item.mediaType.value}:${item.id}"]
                    ?: withTimeoutOrNull(120L) { imdbJob.await() }.orEmpty()
            }

            // Wave 0B: Instant-Lane inbuilt QuickJS Nuvio scrapers (runs at t=0ms cleanly on isolated instantRunGate)
            if (hindiPriorityUrls.isNotEmpty()) {
                launch {
                    try {
                        val nuvioImdb = quickNuvioImdbDeferred.await()
                        localNuvioEngine.resolveStreams(
                            manifestUrls = hindiPriorityUrls,
                            tmdbId = item.id,
                            mediaType = item.mediaType.value,
                            title = item.title,
                            season = season,
                            episode = episode,
                            isAnime = isAnimeMedia,
                            lane = "instant",
                            disabledIds = disabledIds,
                            claimedScriptKeys = claimedNuvioScripts,
                            year = year,
                            imdbId = nuvioImdb,
                            originalLanguage = item.originalLanguage,
                            onBatch = { batch ->
                                if (batch.sources.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                                    emitBatch(batch.sources, batch.subtitles, forceEmit = true)
                                }
                            }
                        )
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    } finally {
                        instantDone.complete(Unit)
                    }
                }
            } else {
                instantDone.complete(Unit)
            }

            // Wave 1A: Fast-Lane inbuilt QuickJS Nuvio (priority Hindi/Anime/Euthopiar repos) waits briefly so instant scrapers get clean network/CPU headroom
            if (hindiPriorityUrls.isNotEmpty()) {
                launch {
                    try {
                        withTimeoutOrNull(160L) { instantDone.await() }
                        val nuvioImdb = withTimeoutOrNull(60L) { imdbJob.await() } ?: quickNuvioImdbDeferred.await()
                        localNuvioEngine.resolveStreams(
                            manifestUrls = hindiPriorityUrls,
                            tmdbId = item.id,
                            mediaType = item.mediaType.value,
                            title = item.title,
                            season = season,
                            episode = episode,
                            isAnime = isAnimeMedia,
                            lane = "fast",
                            disabledIds = disabledIds,
                            claimedScriptKeys = claimedNuvioScripts,
                            year = year,
                            imdbId = nuvioImdb,
                            originalLanguage = item.originalLanguage,
                            onBatch = { batch ->
                                if (batch.sources.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                                    emitBatch(batch.sources, batch.subtitles, forceEmit = true)
                                }
                            }
                        )
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    } finally {
                        fastDone.complete(Unit)
                    }
                }
            } else {
                fastDone.complete(Unit)
            }

            // Wave 1B: Remaining Fast-Lane inbuilt QuickJS Nuvio repos runs after instant priority scrapers start/settle
            if (generalUrls.isNotEmpty()) {
                launch {
                    try {
                        withTimeoutOrNull(260L) { instantDone.await() }
                        val nuvioImdb = withTimeoutOrNull(60L) { imdbJob.await() } ?: quickNuvioImdbDeferred.await()
                        localNuvioEngine.resolveStreams(
                            manifestUrls = generalUrls,
                            tmdbId = item.id,
                            mediaType = item.mediaType.value,
                            title = item.title,
                            season = season,
                            episode = episode,
                            isAnime = isAnimeMedia,
                            lane = "fast",
                            disabledIds = disabledIds,
                            claimedScriptKeys = claimedNuvioScripts,
                            year = year,
                            imdbId = nuvioImdb,
                            originalLanguage = item.originalLanguage,
                            onBatch = { batch ->
                                if (batch.sources.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                                    emitBatch(batch.sources, batch.subtitles, forceEmit = true)
                                }
                            }
                        )
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    }
                }
            }

            // Wave CS: On-device CloudStream repo plugin metadata mapping (zero backend)
            if (enabledCloudStream.isNotEmpty()) {
                launch {
                    try {
                        withTimeoutOrNull(100L) { fastDone.await() }
                        val csGate = Semaphore(10)
                        val reposWithPlugins = enabledCloudStream.map { repo ->
                            async {
                                csGate.withPermit {
                                    runCatching { repo to fetchCloudStreamPluginsForRepo(repo) }.getOrNull()
                                }
                            }
                        }.awaitAll().filterNotNull()
                        val baseSnapshot = mutex.withLock { accumulatedSources.toList() }
                        val mapped = mapCloudStreamReposToCandidates(reposWithPlugins, baseSnapshot, item.mediaType, isAnimeMedia)
                        if (mapped.isNotEmpty()) {
                            emitBatch(mapped, emptyList())
                        }
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    }
                }
            }

            // Wave 2: Deep / Multi-hop inbuilt QuickJS Nuvio scrapers (runs after priority instant/fast settle so they never starve instant Euthopiar/Anime scrapers)
            if (allNuvioUrls.isNotEmpty()) {
                launch {
                    try {
                        withTimeoutOrNull(380L) { instantDone.await() }
                        withTimeoutOrNull(220L) { fastDone.await() }
                        val nuvioImdb = withTimeoutOrNull(80L) { imdbJob.await() } ?: quickNuvioImdbDeferred.await()
                        localNuvioEngine.resolveStreams(
                            manifestUrls = allNuvioUrls,
                            tmdbId = item.id,
                            mediaType = item.mediaType.value,
                            title = item.title,
                            season = season,
                            episode = episode,
                            isAnime = isAnimeMedia,
                            lane = "deep",
                            disabledIds = disabledIds,
                            claimedScriptKeys = claimedNuvioScripts,
                            year = year,
                            imdbId = nuvioImdb,
                            originalLanguage = item.originalLanguage,
                            onBatch = { batch ->
                                if (batch.sources.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                                    emitBatch(batch.sources, batch.subtitles)
                                }
                            }
                        )
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    }
                }
            }

            // Gate P2P waves slightly behind direct providers so fast direct links land first without stalling anime/fallback sources
            launch {
                val hasDirectStremio = directStremioAddons.isNotEmpty()
                val hasInstantNuvio = hindiPriorityUrls.isNotEmpty()
                if (!hasDirectStremio && !hasInstantNuvio) {
                    directWaveDone.complete(Unit)
                    return@launch
                }
                val startWaitMs = System.currentTimeMillis()
                while (!directSourceArrived.isCompleted && (System.currentTimeMillis() - startWaitMs) < 320L) {
                    if (plavioCompleted.get() && instantDone.isCompleted) break
                    kotlinx.coroutines.delay(30L)
                }
                if (directSourceArrived.isCompleted) {
                    kotlinx.coroutines.delay(20L)
                }
                directWaveDone.complete(Unit)
            }

            // Wave 2B: Stravo / Hyper demoted late fallback wave (only runs after Tier 1 direct providers)
            if (fallbackDirectStremioAddons.isNotEmpty()) {
                launch {
                    try {
                        directWaveDone.await()
                        val resolvedImdb = item.imdbId?.takeIf { it.startsWith("tt", true) }
                            ?: withTimeoutOrNull(1_500L) { imdbJob.await() }
                        val initialEpMap = EpisodeMappingInfo(imdbId = resolvedImdb)
                        fallbackDirectStremioAddons.map { addon ->
                            async {
                                try {
                                    val list = queryStremioAddon(addon, target, resolvedImdb, initialEpMap, sharedLazyMapping)
                                    if (list.isNotEmpty()) {
                                        emitBatch(list, emptyList())
                                    }
                                } catch (c: kotlinx.coroutines.CancellationException) {
                                    throw c
                                } catch (_: Throwable) {
                                }
                            }
                        }.awaitAll()
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    }
                }
            }

            // Wave 3: P2P Torrent Addons (Torrentio, TorrentClaw, TorrentsDB) with IMDb + Kitsu anime IDs
            if (torrentStremioAddons.isNotEmpty()) {
                launch {
                    try {
                        directWaveDone.await()
                        val resolvedImdb = item.imdbId?.takeIf { it.startsWith("tt", true) } ?: imdbJob.await()
                        val resolvedKitsu = kitsuJob?.await()
                        val initialEpMap = EpisodeMappingInfo(imdbId = resolvedImdb, kitsuId = resolvedKitsu)
                        val lazyEpMap: (suspend () -> EpisodeMappingInfo)? = if (epMappingJob != null) {
                            { epMappingJob.await() }
                        } else null
                        val stremioGate = Semaphore(14)
                        torrentStremioAddons.map { addon ->
                            async {
                                stremioGate.withPermit {
                                    try {
                                        val list = queryStremioAddon(addon, target, resolvedImdb, initialEpMap, lazyEpMap, resolvedKitsu)
                                        if (list.isNotEmpty()) {
                                            emitBatch(list, emptyList())
                                        }
                                    } catch (c: kotlinx.coroutines.CancellationException) {
                                        throw c
                                    } catch (_: Throwable) {
                                    }
                                }
                            }
                        }.awaitAll()
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    }
                }
            }

            // Wave 3B: Syncler / Weyd / Kodi OpenScrapers JSON & RSS APIs (Knaben, SolidTorrents, BitSearch, Nyaa.si, EZTV)
            if (allowTorrentSources && enabledCustomScrapers.isNotEmpty()) {
                launch {
                    try {
                        directWaveDone.await()
                        val resolvedImdb = item.imdbId?.takeIf { it.startsWith("tt", true) }
                            ?: withTimeoutOrNull(1_500L) { imdbJob.await() }
                        val initialEpMap = if (epMappingJob != null) {
                            withTimeoutOrNull(1_500L) { epMappingJob.await() } ?: EpisodeMappingInfo(imdbId = resolvedImdb)
                        } else {
                            EpisodeMappingInfo(imdbId = resolvedImdb)
                        }
                        val scraperSources = querySynclerWeydKodiScrapers(
                            item = item,
                            season = season,
                            episode = episode,
                            mapping = initialEpMap.copy(imdbId = initialEpMap.imdbId ?: resolvedImdb),
                            enabledIds = enabledCustomScrapers.map { it.id }.toSet(),
                            isAnimeMedia = isAnimeMedia
                        )
                        if (scraperSources.isNotEmpty()) {
                            emitBatch(scraperSources, emptyList())
                        }
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    }
                }
            }

            // Archive.org direct MP4s when available
            if (!item.archiveIdentifier.isNullOrBlank()) {
                launch {
                    try {
                        val arch = resolveArchiveStreams(item.archiveIdentifier)
                        emitBatch(arch, emptyList())
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    }
                }
            }

            // PDF Providers #14 (Zilean DMM Index) & #20 (Popcorn Time / fusme.link) — strictly after direct wave
            if (allowTorrentSources) {
                launch {
                    try {
                        directWaveDone.await()
                        val resolvedImdb = item.imdbId?.takeIf { it.startsWith("tt", true) }
                            ?: withTimeoutOrNull(2_000L) { imdbJob.await() }
                        if (resolvedImdb.isNullOrBlank() || !resolvedImdb.startsWith("tt", true)) return@launch

                        val seasonQ = if (item.mediaType == MediaType.TV && season > 0) "&season=$season" else ""
                        val episodeQ = if (item.mediaType == MediaType.TV && episode > 0) "&episode=$episode" else ""

                        val zileanJob = async {
                            try {
                                val directRaw = getText("https://zileanfortheweebs.midnightignite.me/dmm/filtered?imdbId=${encode(resolvedImdb)}$seasonQ$episodeQ", 6)
                                val directParsed = if (!directRaw.isNullOrBlank()) {
                                    runCatching {
                                        val arr = JSONArray(directRaw)
                                        buildList {
                                            for (i in 0 until minOf(arr.length(), 40)) {
                                                val o = arr.optJSONObject(i) ?: continue
                                                val hash = o.optString("info_hash").trim().lowercase()
                                                if (!Regex("^[a-f0-9]{40}$").matches(hash)) continue
                                                val titleStr = o.optString("raw_title", o.optString("parsed_title", item.title))
                                                val magnet = "magnet:?xt=urn:btih:$hash&dn=${encode(titleStr)}"
                                                val langsArr = o.optJSONArray("languages")
                                                val lang = if (langsArr != null && langsArr.length() > 0) langsArr.optString(0, "Original") else "Original"
                                                val sizeBytes = o.optString("size").toLongOrNull() ?: o.optLong("size", 0L)
                                                add(
                                                    StreamSource(
                                                        id = "zilean-$hash-$i",
                                                        providerName = "Zilean DMM",
                                                        label = titleStr,
                                                        quality = o.optString("resolution").ifBlank { "HD" },
                                                        url = magnet,
                                                        format = "torrent",
                                                        audioLanguage = lang,
                                                        sizeLabel = formatScraperBytesLabel(sizeBytes),
                                                        isDirectPlayable = false,
                                                        isVerified = false,
                                                        note = "Zilean · DMM Cached Index",
                                                        isP2P = true
                                                    )
                                                )
                                            }
                                        }
                                    }.getOrDefault(emptyList())
                                } else emptyList()
                                directParsed
                            } catch (c: kotlinx.coroutines.CancellationException) {
                                throw c
                            } catch (_: Throwable) {
                                emptyList()
                            }
                        }

                        val popcornJob = async {
                            try {
                                val fusmeType = if (item.mediaType == MediaType.TV) "show" else "movie"
                                val directRaw = getText("https://fusme.link/$fusmeType/${encode(resolvedImdb)}", 6)
                                val directParsed = if (!directRaw.isNullOrBlank()) {
                                    runCatching {
                                        val data = JSONObject(directRaw)
                                        val baseTitle = data.optString("title", resolvedImdb)
                                        buildList {
                                            if (fusmeType == "movie") {
                                                val torrentsObj = data.optJSONObject("torrents")
                                                val langKeys = torrentsObj?.keys()
                                                while (langKeys != null && langKeys.hasNext()) {
                                                    val langCode = langKeys.next()
                                                    val qObj = torrentsObj.optJSONObject(langCode) ?: continue
                                                    val qKeys = qObj.keys()
                                                    while (qKeys.hasNext()) {
                                                        val qKey = qKeys.next()
                                                        val tObj = qObj.optJSONObject(qKey) ?: continue
                                                        val magnet = tObj.optString("url").trim()
                                                        if (!magnet.startsWith("magnet:", true)) continue
                                                        val seeds = tObj.optInt("seed", 0)
                                                        add(
                                                            StreamSource(
                                                                id = "popcorntime-$langCode-$qKey-${magnet.hashCode()}",
                                                                providerName = "Popcorn Time",
                                                                label = "$baseTitle ($qKey)",
                                                                quality = qKey,
                                                                url = magnet,
                                                                format = "torrent",
                                                                audioLanguage = langCode.uppercase(Locale.US),
                                                                sizeLabel = tObj.optString("filesize").ifBlank { null },
                                                                isDirectPlayable = false,
                                                                isVerified = false,
                                                                note = "Popcorn Time · $seeds seeds",
                                                                seeders = seeds,
                                                                isP2P = true
                                                            )
                                                        )
                                                    }
                                                }
                                            } else {
                                                val eps = data.optJSONArray("episodes") ?: JSONArray()
                                                for (eIdx in 0 until eps.length()) {
                                                    val ep = eps.optJSONObject(eIdx) ?: continue
                                                    val epS = ep.optInt("season", 0)
                                                    val epE = ep.optInt("episode", 0)
                                                    if (season > 0 && epS != season) continue
                                                    if (episode > 0 && epE != episode) continue
                                                    val tMap = ep.optJSONObject("torrents") ?: continue
                                                    val qKeys = tMap.keys()
                                                    while (qKeys.hasNext()) {
                                                        val qKey = qKeys.next()
                                                        val tObj = tMap.optJSONObject(qKey) ?: continue
                                                        val magnet = tObj.optString("url").trim()
                                                        if (!magnet.startsWith("magnet:", true)) continue
                                                        val seeds = tObj.optInt("seeds", 0)
                                                        val sTag = epS.toString().padStart(2, '0')
                                                        val eTag = epE.toString().padStart(2, '0')
                                                        add(
                                                            StreamSource(
                                                                id = "popcorntime-s${sTag}e${eTag}-$qKey-${magnet.hashCode()}",
                                                                providerName = "Popcorn Time",
                                                                label = "$baseTitle S${sTag}E${eTag} ($qKey)",
                                                                quality = qKey,
                                                                url = magnet,
                                                                format = "torrent",
                                                                audioLanguage = "EN",
                                                                sizeLabel = tObj.optString("filesize").ifBlank { tObj.optString("provider").ifBlank { null } },
                                                                isDirectPlayable = false,
                                                                isVerified = false,
                                                                note = "Popcorn Time · $seeds seeds",
                                                                seeders = seeds,
                                                                isP2P = true
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }.sortedByDescending { it.seeders ?: 0 }
                                    }.getOrDefault(emptyList())
                                } else emptyList()
                                directParsed
                            } catch (c: kotlinx.coroutines.CancellationException) {
                                throw c
                            } catch (_: Throwable) {
                                emptyList()
                            }
                        }

                        val zList = zileanJob.await()
                        if (zList.isNotEmpty()) emitBatch(zList, emptyList())
                        val pList = popcornJob.await()
                        if (pList.isNotEmpty()) emitBatch(pList, emptyList())
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                    }
                }
            }
        }
        val finalSnapshot = mutex.withLock {
            if (accumulatedSources.isEmpty()) null
            else StreamResolutionResult(
                sources = accumulatedSources.distinctBy { normalizeSourceUrlKey(it.url) },
                subtitles = accumulatedSubs.distinctBy { it.url },
                plavioCompleted = true
            )
        }
        if (finalSnapshot != null) {
            sharedResolvedStreamsCache[cacheKey] = System.currentTimeMillis() to finalSnapshot
            if (sharedResolvedStreamsCache.size > 120) {
                val oldestKey = sharedResolvedStreamsCache.entries.minByOrNull { it.value.first }?.key
                if (oldestKey != null) sharedResolvedStreamsCache.remove(oldestKey)
            }
        }
    }

    private fun formatScraperBytesLabel(bytes: Long): String? {
        if (bytes <= 0L) return null
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) {
            String.format(Locale.US, "%.2f GB", gb)
        } else {
            val mb = bytes / (1024.0 * 1024.0)
            String.format(Locale.US, "%.0f MB", mb)
        }
    }

    private suspend fun querySynclerWeydKodiScrapers(
        item: MediaItem,
        season: Int,
        episode: Int,
        mapping: EpisodeMappingInfo,
        enabledIds: Set<String>,
        isAnimeMedia: Boolean = false
    ): List<StreamSource> = coroutineScope {
        if (!prefs.isAllowP2pEnabled()) return@coroutineScope emptyList()
        val rawTitle = item.title
            .replace(Regex("[:\\-–—/]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (rawTitle.isBlank()) return@coroutineScope emptyList()

        val year = item.releaseDate.take(4).takeIf { it.length == 4 }.orEmpty()
        val sPad = season.toString().padStart(2, '0')
        val ePad = episode.toString().padStart(2, '0')
        val absPad = mapping.absoluteEpisode?.toString()?.padStart(2, '0')
        val epQuery = if (item.mediaType == MediaType.TV) "$rawTitle S${sPad}E${ePad}" else listOf(rawTitle, year).filter { it.isNotBlank() }.joinToString(" ")
        val hindiEpQuery = "$epQuery Hindi"
        val animeAbsQuery = if (item.mediaType == MediaType.TV) {
            listOfNotNull(
                if (absPad != null) "$rawTitle $absPad" else null,
                "$rawTitle $ePad"
            ).firstOrNull() ?: epQuery
        } else {
            epQuery
        }
        val queryList = if (isAnimeMedia) {
            listOf(epQuery, animeAbsQuery, hindiEpQuery).distinct()
        } else {
            listOf(hindiEpQuery, epQuery, "$rawTitle Hindi").distinct()
        }

        val titleStopWords = setOf(
            "the", "and", "for", "with", "part", "movie", "film", "full", "series", "season", "episode",
            "hindi", "english", "bengali", "tamil", "telugu", "malayalam", "kannada", "dual", "audio",
            "multi", "dub", "dubbed", "sub", "subbed", "hevc", "x264", "x265", "bluray", "webdl", "webrip",
            "hdrip", "hd", "fhd", "uhd", "4k", "mkv", "mp4"
        )
        val titleTokens = rawTitle.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in titleStopWords && !Regex("^\\d{4}$").matches(it) }
        val altTitleTokenSets = buildList {
            if (titleTokens.isNotEmpty()) add(titleTokens)
            if (isAnimeMedia) {
                sharedAnimeAltTitlesCache["${item.mediaType.value}:${item.id}"].orEmpty().forEach { alt ->
                    val toks = alt.lowercase()
                        .replace(Regex("[^a-z0-9\\s]"), " ")
                        .split(Regex("\\s+"))
                        .filter { it.length >= 2 && it !in titleStopWords && !Regex("^\\d{4}$").matches(it) }
                    if (toks.isNotEmpty()) add(toks)
                }
            }
        }.distinct()
        val targetYearInt = year.toIntOrNull()
        val targetSeqNum = extractSequelNumber(rawTitle)
        val isFutureMovieTarget = item.mediaType == MediaType.MOVIE &&
            targetYearInt != null && targetYearInt > java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val minBytes = when {
            item.mediaType == MediaType.TV -> 35_000_000L
            isAnimeMedia -> 75_000_000L
            else -> 190_000_000L
        }
        val nonVideoRegex = Regex("\\b(soundtrack|ost|mp3|flac|discography|ebook|pdf|epub|apk|trailer|teaser|promo|sample|making[-_\\s]*of|behind[-_\\s]*the[-_\\s]*scenes|bts|documentary|interview|reaction|explained|recap|review|parody|spoof|fan[-_\\s]*made|short[-_\\s]*film)\\b", RegexOption.IGNORE_CASE)
        val epTagRegex = Regex("\\bS0*(\\d{1,2})\\s*E0*(\\d{1,3})\\b", RegexOption.IGNORE_CASE)
        val seasonOnlyRegex = Regex("\\b(?:S0*(\\d{1,2})|Season\\s*(\\d{1,2}))\\b", RegexOption.IGNORE_CASE)
        val yearMatchRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b(?!\\s*[x×]\\s*\\d)", RegexOption.IGNORE_CASE)
        val prefixSplitRegex = Regex("\\(\\s*(?:19\\d{2}|20\\d{2})\\s*\\)|\\b(?:19\\d{2}|20\\d{2}|480p|720p|1080p|2160p|4k|web-?dl|webrip|bluray|hdrip|brrip|bdrip|hdtc|hdts|hdcam|camrip|hevc|x264|x265|s\\d{1,2}\\s*e\\d{1,3}|season\\s*\\d+)\\b", RegexOption.IGNORE_CASE)

        fun matchesMediaResult(tTitle: String, bytes: Long): Boolean {
            if (tTitle.isBlank()) return false
            if (!nonVideoRegex.containsMatchIn(rawTitle) && nonVideoRegex.containsMatchIn(tTitle)) return false
            if (bytes in 1L until minBytes) return false
            val normTitle = tTitle.lowercase().replace(Regex("[^a-z0-9\\s]"), " ")
            val candWordSet = normTitle.split(Regex("\\s+")).filter { it.isNotBlank() }.toSet()
            if (altTitleTokenSets.isNotEmpty()) {
                val matchedAnySet = altTitleTokenSets.any { refToks ->
                    val matchedCount = refToks.count { it in candWordSet }
                    val required = if (refToks.size <= 2) refToks.size else maxOf(2, kotlin.math.ceil(refToks.size * 0.75).toInt())
                    matchedCount >= required
                }
                if (!matchedAnySet) return false
            }
            if (item.mediaType == MediaType.MOVIE) {
                if (epTagRegex.containsMatchIn(tTitle)) return false
                if (isFutureMovieTarget && Regex("\\b(hotstar|jiocinema|netflix|prime\\s*video|amzn|dsnp|zee5|sonyliv|web-?dl|webrip|bluray|hdrip|hdts|hdcam|camrip|predvd)\\b", RegexOption.IGNORE_CASE).containsMatchIn(tTitle)) {
                    return false
                }
                if (targetYearInt != null) {
                    val foundYears = yearMatchRegex.findAll(tTitle).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
                    if (foundYears.isNotEmpty() && foundYears.none { kotlin.math.abs(it - targetYearInt) <= 1 }) {
                        return false
                    }
                    if (isFutureMovieTarget && foundYears.isEmpty()) return false
                }
                val prefixOnly = tTitle.replace(Regex("[._-]+"), " ").split(prefixSplitRegex).firstOrNull().orEmpty().trim()
                val candSeq = extractSequelNumber(prefixOnly)
                if (targetSeqNum != null && candSeq != null && candSeq != targetSeqNum) return false
                if (targetSeqNum == null && candSeq != null && candSeq > 1) return false
                if (!isAnimeMedia && titleTokens.size == 1) {
                    val prefixTokens = prefixOnly.lowercase()
                        .replace(Regex("[^a-z0-9\\s]"), " ")
                        .split(Regex("\\s+"))
                        .filter { it.length >= 2 && it !in titleStopWords && !Regex("^\\d+$").matches(it) }
                    if (prefixTokens.any { it != titleTokens[0] }) return false
                }
            }
            if (item.mediaType == MediaType.TV) {
                val epTags = epTagRegex.findAll(tTitle).toList()
                if (epTags.isNotEmpty()) {
                    val ok = epTags.any { m ->
                        val ts = m.groupValues[1].toIntOrNull()
                        val te = m.groupValues[2].toIntOrNull()
                        (ts == season && te == episode) ||
                            (mapping.altSeason != null && mapping.altEpisode != null && ts == mapping.altSeason && te == mapping.altEpisode) ||
                            (mapping.absoluteEpisode != null && te == mapping.absoluteEpisode)
                    }
                    if (!ok) return false
                } else {
                    val sTags = seasonOnlyRegex.findAll(tTitle).toList()
                    if (sTags.isNotEmpty()) {
                        val sMatch = sTags.any { m ->
                            val sNum = m.groupValues[1].ifBlank { m.groupValues[2] }.toIntOrNull()
                            sNum == season || (mapping.altSeason != null && sNum == mapping.altSeason)
                        }
                        if (!sMatch) return false
                    }
                }
            }
            return true
        }

        fun buildTorrentStreamSource(
            idx: Int,
            scraperId: String,
            providerLabel: String,
            torrentTitle: String,
            rawHash: String,
            magnetUri: String,
            bytes: Long,
            seeders: Int,
            sizeOverrideLabel: String? = null
        ): StreamSource? {
            val hexHash = normalizeInfoHashToHex(
                rawHash.ifBlank {
                    Regex("btih:([a-zA-Z0-9]{32,40})", RegexOption.IGNORE_CASE)
                        .find(magnetUri)?.groupValues?.getOrNull(1).orEmpty()
                }
            )
            if (hexHash.isBlank()) return null
            if (!matchesMediaResult(torrentTitle, bytes)) return null

            val quality = when {
                Regex("2160p|4k|uhd", RegexOption.IGNORE_CASE).containsMatchIn(torrentTitle) -> "4K"
                Regex("1080p|fhd", RegexOption.IGNORE_CASE).containsMatchIn(torrentTitle) -> "1080p"
                Regex("720p|hd", RegexOption.IGNORE_CASE).containsMatchIn(torrentTitle) -> "720p"
                Regex("480p|sd", RegexOption.IGNORE_CASE).containsMatchIn(torrentTitle) -> "480p"
                else -> "HD"
            }
            val lang = detectAudioLanguageLabel(torrentTitle, providerLabel)
            val isHevc = Regex("h\\.?265|hevc|x265|10\\s*-?bit", RegexOption.IGNORE_CASE).containsMatchIn(torrentTitle)
            val isMkv = torrentTitle.endsWith(".mkv", true) || Regex("\\bmkv\\b", RegexOption.IGNORE_CASE).containsMatchIn(torrentTitle)
            val trackers = buildList {
                Regex("[?&]tr=([^&]+)").findAll(magnetUri).forEach { m ->
                    runCatching { java.net.URLDecoder.decode(m.groupValues[1], "UTF-8").trim() }
                        .getOrNull()?.takeIf { it.startsWith("udp://", true) || it.startsWith("http", true) }
                        ?.let { add(it) }
                }
            }.distinct().take(6)

            val p2pUrl = buildString {
                append("inbuilt-torrent://stream?infoHash=$hexHash&p2p=1&prebufferMb=4")
                if (item.mediaType == MediaType.TV) {
                    append("&season=$season&episode=$episode")
                    mapping.absoluteEpisode?.let { append("&absEp=$it") }
                    if (mapping.altSeason != null && mapping.altEpisode != null) {
                        append("&altSeason=${mapping.altSeason}&altEp=${mapping.altEpisode}")
                    }
                }
                if (trackers.isNotEmpty()) append("&tr=${encode(trackers.joinToString(","))}")
                if (isMkv) append("&remux=1")
                if (isHevc) append("&hevc=1")
                val firstLang = lang.split("/").firstOrNull()?.trim()
                if (!firstLang.isNullOrBlank() && !firstLang.equals("Original", true)) {
                    append("&lang=${encode(firstLang)}")
                }
            }
            val sizeStr = sizeOverrideLabel?.takeIf { it.isNotBlank() } ?: formatScraperBytesLabel(bytes)
            val seedTag = if (seeders > 0) " · 👤 $seeders" else ""
            val cleanDisplay = torrentTitle.replace("\n", " ").take(96)
            return StreamSource(
                id = "p2p-$scraperId-$hexHash-$idx",
                providerName = providerLabel,
                label = "$cleanDisplay$seedTag",
                quality = quality,
                url = p2pUrl,
                format = "mp4",
                audioLanguage = lang,
                sizeLabel = sizeStr,
                isDirectPlayable = false,
                isVerified = seeders >= 5,
                note = "P2P · $providerLabel",
                seeders = seeders.takeIf { it > 0 },
                isP2P = true
            )
        }

        val jobs = mutableListOf<kotlinx.coroutines.Deferred<List<StreamSource>>>()

        if ("stremio-syncler-knaben" in enabledIds) {
            jobs.add(async {
                val out = mutableListOf<StreamSource>()
                for (q in queryList) {
                    val payload = JSONObject().apply {
                        put("search_field", "title")
                        put("search_type", "100%")
                        put("query", q)
                        put("order_by", "seeders")
                        put("order_direction", "desc")
                        put("from", 0)
                        put("size", 14)
                        put("hide_unsafe", true)
                        put("hide_xxx", true)
                    }.toString()
                    val body = postJson("https://api.knaben.org/v1", payload, 7) ?: continue
                    try {
                        val hits = JSONObject(body).optJSONArray("hits") ?: continue
                        for (i in 0 until hits.length()) {
                            val h = hits.optJSONObject(i) ?: continue
                            val origin = h.optString("cachedOrigin").trim().takeIf { it.isNotBlank() }
                            val provName = if (origin != null) "Knaben · $origin" else "Knaben (Syncler/Kodi)"
                            buildTorrentStreamSource(
                                idx = i,
                                scraperId = "knaben",
                                providerLabel = provName,
                                torrentTitle = h.optString("title"),
                                rawHash = h.optString("hash"),
                                magnetUri = h.optString("magnetUrl"),
                                bytes = h.optLong("bytes", 0L),
                                seeders = h.optInt("liveSeeders", h.optInt("seeders", 0))
                            )?.let { out.add(it) }
                        }
                        if (out.isNotEmpty()) break
                    } catch (_: Exception) {
                    }
                }
                out.take(10)
            })
        }

        if ("stremio-weyd-solidtorrents" in enabledIds) {
            jobs.add(async {
                val out = mutableListOf<StreamSource>()
                for (q in queryList) {
                    val url = "https://solidtorrents.to/api/v1/search?q=${encode(q)}&sort=seeders"
                    val body = getText(url, 7) ?: continue
                    try {
                        val arr = JSONObject(body).optJSONArray("results") ?: continue
                        for (i in 0 until arr.length()) {
                            val r = arr.optJSONObject(i) ?: continue
                            buildTorrentStreamSource(
                                idx = i,
                                scraperId = "solidtorrents",
                                providerLabel = "SolidTorrents (Weyd/Syncler)",
                                torrentTitle = r.optString("title"),
                                rawHash = r.optString("infohash"),
                                magnetUri = r.optString("magnet"),
                                bytes = r.optLong("size", 0L),
                                seeders = r.optInt("seeders", 0)
                            )?.let { out.add(it) }
                        }
                        if (out.isNotEmpty()) break
                    } catch (_: Exception) {
                    }
                }
                out.take(10)
            })
        }

        if ("stremio-kodi-bitsearch" in enabledIds) {
            jobs.add(async {
                val out = mutableListOf<StreamSource>()
                for (q in queryList) {
                    val url = "https://bitsearch.to/api/v1/search?q=${encode(q)}"
                    val body = getText(url, 7) ?: continue
                    try {
                        val arr = JSONObject(body).optJSONArray("results") ?: continue
                        for (i in 0 until arr.length()) {
                            val r = arr.optJSONObject(i) ?: continue
                            buildTorrentStreamSource(
                                idx = i,
                                scraperId = "bitsearch",
                                providerLabel = "BitSearch (Kodi CocoScrapers)",
                                torrentTitle = r.optString("title"),
                                rawHash = r.optString("infohash"),
                                magnetUri = r.optString("magnet"),
                                bytes = r.optLong("size", 0L),
                                seeders = r.optInt("seeders", 0)
                            )?.let { out.add(it) }
                        }
                        if (out.isNotEmpty()) break
                    } catch (_: Exception) {
                    }
                }
                out.take(10)
            })
        }

        if ("stremio-kodi-nyaa" in enabledIds && isAnimeMedia) {
            jobs.add(async {
                val out = mutableListOf<StreamSource>()
                val cachedAlt = sharedAnimeAltTitlesCache["${item.mediaType.value}:${item.id}"]
                    ?.firstOrNull()
                    ?.replace(Regex("[:\\-–—/]+"), " ")
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                val nyaaQueries = if (item.mediaType == MediaType.MOVIE) {
                    listOfNotNull(epQuery, rawTitle, cachedAlt).filter { it.isNotBlank() }.distinct()
                } else {
                    listOfNotNull(epQuery, animeAbsQuery, cachedAlt?.let { "$it $ePad" }).filter { it.isNotBlank() }.distinct()
                }
                val itemRegex = Regex("<item>([\\s\\S]*?)</item>")
                val titleRegex = Regex("<title>([^<]+)</title>")
                val hashRegex = Regex("<nyaa:infoHash>([a-fA-F0-9]{40})</nyaa:infoHash>")
                val seedRegex = Regex("<nyaa:seeders>(\\d+)</nyaa:seeders>")
                val sizeRegex = Regex("<nyaa:size>([^<]+)</nyaa:size>")

                for (q in nyaaQueries) {
                    val url = "https://nyaa.si/?page=rss&q=${encode(q)}&c=1_2&f=0"
                    val xml = getText(url, 7) ?: continue
                    var idx = 0
                    for (itemMatch in itemRegex.findAll(xml)) {
                        val block = itemMatch.groupValues[1]
                        val tTitle = titleRegex.find(block)?.groupValues?.getOrNull(1)
                            ?.replace("&amp;", "&")?.replace("&#34;", "\"")?.replace("&quot;", "\"")?.trim()
                            ?: continue
                        val infoHash = hashRegex.find(block)?.groupValues?.getOrNull(1) ?: continue
                        val seeders = seedRegex.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                        if (seeders <= 0) continue
                        val sizeStr = sizeRegex.find(block)?.groupValues?.getOrNull(1)?.trim()
                        buildTorrentStreamSource(
                            idx = idx++,
                            scraperId = "nyaa",
                            providerLabel = "Nyaa.si Anime (Kodi)",
                            torrentTitle = tTitle,
                            rawHash = infoHash,
                            magnetUri = "",
                            bytes = 0L,
                            seeders = seeders,
                            sizeOverrideLabel = sizeStr
                        )?.let { out.add(it) }
                        if (out.size >= 10) break
                    }
                    if (out.isNotEmpty()) break
                }
                out.sortedByDescending { it.seeders ?: 0 }.take(10)
            })
        }

        if ("stremio-kodi-eztv" in enabledIds && item.mediaType == MediaType.TV) {
            val imdbDigits = mapping.imdbId?.replace(Regex("[^0-9]"), "")?.takeIf { it.isNotBlank() }
            if (imdbDigits != null) {
                jobs.add(async {
                    val out = mutableListOf<StreamSource>()
                    val url = "https://eztvx.to/api/get-torrents?imdb_id=$imdbDigits&limit=50"
                    val body = getText(url, 7)
                    if (!body.isNullOrBlank()) {
                        try {
                            val arr = JSONObject(body).optJSONArray("torrents")
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val t = arr.optJSONObject(i) ?: continue
                                    val tSeason = t.optString("season").toIntOrNull()
                                    val tEp = t.optString("episode").toIntOrNull()
                                    val epMatch = (tSeason == season && tEp == episode) ||
                                        (mapping.altSeason != null && mapping.altEpisode != null && tSeason == mapping.altSeason && tEp == mapping.altEpisode)
                                    if (!epMatch) continue
                                    buildTorrentStreamSource(
                                        idx = i,
                                        scraperId = "eztv",
                                        providerLabel = "EZTV Series (Kodi/Syncler)",
                                        torrentTitle = t.optString("title").ifBlank { t.optString("filename") },
                                        rawHash = t.optString("hash"),
                                        magnetUri = t.optString("magnet_url"),
                                        bytes = t.optLong("size_bytes", 0L),
                                        seeders = t.optInt("seeds", 0)
                                    )?.let { out.add(it) }
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }
                    out.sortedByDescending { it.seeders ?: 0 }.take(10)
                })
            }
        }

        jobs.awaitAll().flatten().distinctBy { it.url }
    }

    private suspend fun resolveArchiveStreams(identifier: String): List<StreamSource> {
        val body = getText("https://archive.org/metadata/${encode(identifier)}", 10) ?: return emptyList()
        return try {
            val json = JSONObject(body)
            val files = json.optJSONArray("files") ?: return emptyList()
            buildList {
                for (i in 0 until files.length()) {
                    val f = files.optJSONObject(i) ?: continue
                    val name = f.optString("name")
                    if (name.endsWith(".mp4", ignoreCase = true)) {
                        add(
                            StreamSource(
                                id = "archive-$i",
                                providerName = "Archive.org",
                                label = "Archive Direct MP4 · $name",
                                quality = "720p",
                                url = "https://archive.org/download/$identifier/${encode(name)}",
                                format = "mp4",
                                audioLanguage = "Original",
                                isDirectPlayable = true,
                                isVerified = true
                            )
                        )
                    }
                }
            }.take(3)
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ==================== LIVE TV & SPORTS ====================

    private val countryIsoMap = mapOf(
        "india" to "in", "ind" to "in",
        "pakistan" to "pk", "pak" to "pk",
        "bangladesh" to "bd", "ban" to "bd", "bd" to "bd",
        "australia" to "au", "aus" to "au",
        "england" to "gb-eng", "eng" to "gb-eng", "uk" to "gb", "united kingdom" to "gb",
        "new zealand" to "nz", "nz" to "nz",
        "south africa" to "za", "sa" to "za", "rsa" to "za",
        "sri lanka" to "lk", "sl" to "lk",
        "afghanistan" to "af", "afg" to "af",
        "west indies" to "jm", "wi" to "jm",
        "ireland" to "ie", "ire" to "ie",
        "zimbabwe" to "zw", "zim" to "zw",
        "nepal" to "np", "nep" to "np",
        "maldives" to "mv", "mdv" to "mv",
        "bhutan" to "bt", "bhu" to "bt",
        "oman" to "om", "oma" to "om",
        "uae" to "ae", "united arab emirates" to "ae",
        "usa" to "us", "united states" to "us",
        "canada" to "ca", "can" to "ca",
        "scotland" to "gb-sct", "sco" to "gb-sct",
        "netherlands" to "nl", "ned" to "nl",
        "namibia" to "na", "nam" to "na",
        "hong kong" to "hk",
        "singapore" to "sg",
        "malaysia" to "my",
        "qatar" to "qa",
        "kuwait" to "kw",
        "saudi arabia" to "sa",
        "brazil" to "br", "bra" to "br",
        "argentina" to "ar", "arg" to "ar",
        "france" to "fr", "fra" to "fr",
        "germany" to "de", "ger" to "de",
        "spain" to "es", "esp" to "es",
        "italy" to "it", "ita" to "it",
        "portugal" to "pt", "por" to "pt",
        "belgium" to "be", "bel" to "be",
        "croatia" to "hr", "cro" to "hr",
        "japan" to "jp", "jpn" to "jp",
        "south korea" to "kr", "korea" to "kr",
        "morocco" to "ma", "mar" to "ma",
        "mexico" to "mx", "mex" to "mx",
        "colombia" to "co", "col" to "co",
        "uruguay" to "uy", "uru" to "uy",
        "turkey" to "tr", "turkiye" to "tr",
        "egypt" to "eg", "egy" to "eg",
        "nigeria" to "ng", "nga" to "ng"
    )

    private fun resolveCountryFlagUrl(teamName: String?): String? {
        val raw = teamName?.trim()?.lowercase()?.replace(Regex("[^a-z\\s]"), " ")?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (raw.isBlank()) return null
        val exact = countryIsoMap[raw]
        if (exact != null) return "https://flagcdn.com/w80/$exact.png"
        val partial = countryIsoMap.entries.firstOrNull { (k, _) ->
            k.length >= 4 && (raw.startsWith("$k ") || raw.endsWith(" $k") || raw == k)
        }?.value
        return partial?.let { "https://flagcdn.com/w80/$it.png" }
    }

    private fun parseIsoUtcMs(iso: String?): Long? {
        val clean = iso?.trim().orEmpty()
        if (clean.isBlank()) return null
        val offsetPatterns = listOf(
            "yyyy/MM/dd HH:mm:ss Z",
            "yyyy-MM-dd HH:mm:ss Z",
            "yyyy/MM/dd'T'HH:mm:ss Z",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
        )
        for (p in offsetPatterns) {
            try {
                val parsed = SimpleDateFormat(p, Locale.US).parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        val utcPatterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy/MM/dd HH:mm"
        )
        for (p in utcPatterns) {
            try {
                val sdf = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private data class LiveFeedVariant(
        val url: String,
        val headers: Map<String, String> = emptyMap(),
        val format: String = "",
        val drm: LiveDrmConfig? = null
    )

    private fun parseLiveDrmConfig(streamObj: JSONObject?, rawUrl: String = ""): LiveDrmConfig? {
        val drmObj = streamObj?.optJSONObject("behaviorHints")?.optJSONObject("drm")
            ?: streamObj?.optJSONObject("drm")
        val clearKeys = linkedMapOf<String, String>()

        fun ingestPair(rawKid: String?, rawKey: String?) {
            val kid = rawKid?.trim()?.removePrefix("0x")?.removePrefix("0X").orEmpty()
            val key = rawKey?.trim()?.removePrefix("0x")?.removePrefix("0X").orEmpty()
            if (kid.isNotBlank() && key.isNotBlank()) {
                clearKeys[kid] = key
            }
        }

        if (drmObj != null) {
            when (val ckRaw = drmObj.opt("clearKeys")) {
                is JSONObject -> {
                    val keys = ckRaw.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        ingestPair(k, ckRaw.optString(k))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until ckRaw.length()) {
                        when (val entry = ckRaw.opt(i)) {
                            is String -> {
                                val idx = if (entry.contains(':')) entry.indexOf(':') else entry.indexOf('=')
                                if (idx > 0) ingestPair(entry.substring(0, idx), entry.substring(idx + 1))
                            }
                            is JSONObject -> {
                                val kid = entry.optString("keyId").ifBlank { entry.optString("kid") }.ifBlank { entry.optString("id") }
                                val key = entry.optString("key").ifBlank { entry.optString("k") }.ifBlank { entry.optString("value") }
                                ingestPair(kid, key)
                            }
                        }
                    }
                }
                is String -> {
                    ckRaw.split(Regex("[,;&]")).forEach { part ->
                        val idx = if (part.contains(':')) part.indexOf(':') else part.indexOf('=')
                        if (idx > 0) ingestPair(part.substring(0, idx), part.substring(idx + 1))
                    }
                }
            }
        }

        if (clearKeys.isEmpty() && rawUrl.startsWith("http", ignoreCase = true)) {
            runCatching {
                val uri = Uri.parse(rawUrl.substringBefore("|").trim())
                val ckParam = uri.getQueryParameter("clearkey") ?: uri.getQueryParameter("ck")
                val kidParam = uri.getQueryParameter("key_id") ?: uri.getQueryParameter("kid")
                val keyParam = uri.getQueryParameter("key") ?: uri.getQueryParameter("k")
                val ckValue = ckParam.orEmpty()
                val kidValue = kidParam.orEmpty()
                val keyValue = keyParam.orEmpty()
                if (ckValue.isNotBlank() && (ckValue.contains(':') || ckValue.contains('='))) {
                    val idx = if (ckValue.contains(':')) ckValue.indexOf(':') else ckValue.indexOf('=')
                    ingestPair(ckValue.substring(0, idx), ckValue.substring(idx + 1))
                } else if (kidValue.isNotBlank() && keyValue.isNotBlank()) {
                    ingestPair(kidValue, keyValue)
                }
            }
        }

        val rawType = drmObj?.optString("type").orEmpty().trim()
        val rawLicOrig = drmObj?.optString("licenseUrl").orEmpty().trim()
        val repairedLic = if (rawLicOrig.isNotBlank() &&
            Regex("[?&]([a-zA-Z0-9_]+)=?$", RegexOption.IGNORE_CASE).containsMatchIn(rawLicOrig)
        ) {
            val paramName = Regex("[?&]([a-zA-Z0-9_]+)=?$", RegexOption.IGNORE_CASE)
                .find(rawLicOrig)?.groupValues?.getOrNull(1).orEmpty()
            val urlParamVal = if (paramName.isNotBlank() && rawUrl.startsWith("http", true)) {
                runCatching { Uri.parse(rawUrl.substringBefore("|").trim()).getQueryParameter(paramName) }.getOrNull().orEmpty()
            } else ""
            if (urlParamVal.isNotBlank()) {
                if (rawLicOrig.endsWith("=")) "$rawLicOrig$urlParamVal" else "$rawLicOrig=$urlParamVal"
            } else {
                rawLicOrig
            }
        } else {
            rawLicOrig
        }
        val licenseUrl = if (repairedLic.isNotBlank() &&
            !Regex("/license[^/?#]*\\?(?:[^&#=]+=?)$", RegexOption.IGNORE_CASE).containsMatchIn(repairedLic) &&
            !Regex("[?&](?:id|key|kid|token)=?$", RegexOption.IGNORE_CASE).containsMatchIn(repairedLic)
        ) {
            resolveServerUrl(repairedLic)
        } else null

        val hasClearKeys = clearKeys.isNotEmpty()
        val isHardwareDrmWithoutClearKey = Regex("\\b(widevine|playready|fairplay|nagra|verimatrix)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(rawType) && !hasClearKeys
        if (isHardwareDrmWithoutClearKey) return null
        if (!hasClearKeys && licenseUrl.isNullOrBlank() && rawType.isBlank()) return null

        return LiveDrmConfig(
            type = if (hasClearKeys) "clearKey" else rawType.ifBlank { "clearKey" },
            clearKeys = clearKeys,
            licenseUrl = licenseUrl
        )
    }

    private fun detectLiveStreamFormat(rawUrl: String, drm: LiveDrmConfig? = null): String {
        val cleanPath = rawUrl.substringBefore("?").substringBefore("|").lowercase()
        val lower = rawUrl.substringBefore("|").lowercase()
        if (cleanPath.endsWith(".mpd") ||
            Regex("\\.mpd(\\b|\\?|&|$)", RegexOption.IGNORE_CASE).containsMatchIn(lower) ||
            lower.contains("format=dash") ||
            lower.contains("/manifest.mpd")
        ) {
            return "dash"
        }
        if (cleanPath.endsWith(".m3u8") ||
            Regex("\\.m3u8(\\b|\\?|&|$)", RegexOption.IGNORE_CASE).containsMatchIn(lower) ||
            lower.contains("chunklist") ||
            lower.contains("format=hls") ||
            lower.contains("format=m3u8") ||
            lower.contains("player=m3u8") ||
            cleanPath.endsWith("/master.txt") ||
            cleanPath.endsWith("/playlist.txt") ||
            lower.contains("/playlist/")
        ) {
            return "hls"
        }
        if (drm != null && !cleanPath.endsWith(".m3u8")) {
            return "dash"
        }
        return ""
    }

    private fun isUnplayableLiveUrl(
        rawUrl: String,
        title: String = "",
        group: String = "",
        drm: LiveDrmConfig? = null,
        streamObj: JSONObject? = null
    ): Boolean {
        val u = rawUrl.trim()
        if (u.isBlank()) return true
        if (u.startsWith("stremio-lazy://", ignoreCase = true)) return false
        val low = u.lowercase()
        if (!low.startsWith("http://") && !low.startsWith("https://")) return true
        if (isExpiredLiveTokenUrl(u)) return true
        if (low.contains("youtube.com/") || low.contains("youtu.be/")) return true
        if (low.contains("video.twimg.com/amplify_video/2068980653379764224")) return true
        if (low.contains("tiger-hub.vercel.app")) return true
        if (low.endsWith("/no-link") || low.contains("no-link.m3u8")) return true
        if (low.endsWith("/configure") || low.contains("/configure?")) return true
        val pathOnly = low.substringBefore("?").substringBefore("#")
        if (Regex("\\.(?:jpe?g|png|webp|svg|gif|ico|bmp)$").containsMatchIn(pathOnly)) return true
        val hasUsableDrm = drm != null && (drm.clearKeys.isNotEmpty() || !drm.licenseUrl.isNullOrBlank())
        val rawDrmType = streamObj?.optJSONObject("behaviorHints")?.optJSONObject("drm")?.optString("type")
            ?: streamObj?.optJSONObject("drm")?.optString("type")
            ?: ""
        if (Regex("widevine|playready|fairplay", RegexOption.IGNORE_CASE).containsMatchIn("$title $group $rawDrmType") && !hasUsableDrm) {
            return true
        }
        if (Regex("\\[drm\\]|offline|not\\s*available", RegexOption.IGNORE_CASE).containsMatchIn("$title $group") && !hasUsableDrm) {
            return true
        }
        return false
    }

    private fun stripPipeHeaders(rawUrl: String): String {
        val pipeIdx = rawUrl.indexOf('|')
        return if (pipeIdx > 0) rawUrl.substring(0, pipeIdx).trim() else rawUrl.trim()
    }

    private fun normalizeLiveHeaderName(rawKey: String): String {
        return when (rawKey.trim().lowercase()) {
            "user-agent", "user_agent" -> "User-Agent"
            "referer", "referrer" -> "Referer"
            "origin" -> "Origin"
            "cookie" -> "Cookie"
            "authorization" -> "Authorization"
            else -> rawKey.trim()
        }
    }

    private fun parseBehaviorHeaders(streamObj: JSONObject?, rawUrl: String = ""): Map<String, String> {
        val headersMap = linkedMapOf<String, String>()
        val headerNameValid = Regex("^[!#$%&'*+\\-.^_`|~0-9A-Za-z]+$")
        fun putCleanHeader(rawK: String?, rawV: String?) {
            val k = normalizeLiveHeaderName(rawK.orEmpty())
            val v = rawV.orEmpty().trim()
            if (k.isNotBlank() && !k.contains('%') && !k.contains('|') && headerNameValid.matches(k) && v.isNotBlank()) {
                headersMap[k] = v
            }
        }
        val hints = streamObj?.optJSONObject("behaviorHints")
        listOf(
            hints?.optJSONObject("proxyHeaders")?.optJSONObject("request"),
            hints?.optJSONObject("headers"),
            streamObj?.optJSONObject("headers")
        ).forEach { hObj ->
            if (hObj != null) {
                val keys = hObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    putCleanHeader(k, hObj.optString(k))
                }
            }
        }
        val pipeIdx = rawUrl.indexOf('|')
        if (pipeIdx > 0 && pipeIdx + 1 < rawUrl.length) {
            val headerPart = rawUrl.substring(pipeIdx + 1).trim()
            headerPart.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = runCatching { Uri.decode(pair.substring(0, eq)).trim() }.getOrDefault(pair.substring(0, eq).trim())
                    val v = runCatching { Uri.decode(pair.substring(eq + 1)).trim() }.getOrDefault(pair.substring(eq + 1).trim())
                    putCleanHeader(k, v)
                }
            }
        }
        return headersMap
    }

    private fun isRemuxNeededForLive(
        rawUrl: String,
        streamObj: JSONObject? = null,
        drm: LiveDrmConfig? = null
    ): Boolean {
        if (drm != null) return false
        val low = stripPipeHeaders(rawUrl).lowercase()
        val cleanPath = low.substringBefore("?")
        // Never force valid HLS playlists, DASH MPDs, or native MP4/WebM streams through FFmpeg remux even if marked notWebReady
        if (cleanPath.endsWith(".m3u8") ||
            low.contains("chunklist") ||
            cleanPath.endsWith(".mpd") ||
            cleanPath.endsWith(".mp4") ||
            cleanPath.endsWith(".m4v") ||
            cleanPath.endsWith(".webm")
        ) {
            return false
        }
        if (low.contains("remux=1") ||
            cleanPath.endsWith(".ts") ||
            cleanPath.endsWith(".mpegts") ||
            cleanPath.endsWith(".flv") ||
            cleanPath.endsWith(".mkv") ||
            cleanPath.endsWith(".avi") ||
            cleanPath.endsWith(".wmv")
        ) {
            return true
        }
        return false
    }

    private fun buildLiveProxyUrl(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        forceRemux: Boolean = false,
        hasClearKey: Boolean = false
    ): String {
        val clean = resolveServerUrl(stripPipeHeaders(rawUrl))
        if (clean.isBlank() || clean.startsWith("stremio-lazy://", true)) return clean
        return clean
    }

    private fun buildLiveFeedVariants(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        notWebReady: Boolean = false,
        drm: LiveDrmConfig? = null
    ): List<LiveFeedVariant> {
        val (inlineClean, inlineHeaders) = com.ariful.euthopiar.player.PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, headers)
        val stripped = stripPipeHeaders(inlineClean)
        var resolved = resolveServerUrl(stripped)
        if (resolved.isBlank()) return emptyList()
        if (resolved.startsWith("stremio-lazy://", true)) {
            return listOf(LiveFeedVariant(url = resolved, headers = inlineHeaders, format = "", drm = drm))
        }
        val safeHeaders = com.ariful.euthopiar.player.PlayerPlaybackNetworking.sanitizeOutboundHeaders(inlineHeaders)
        if (resolved.contains("/api/stream-proxy", true)) {
            val inner = runCatching { Uri.parse(resolved).getQueryParameter("url")?.trim().orEmpty() }.getOrDefault("")
            if (inner.startsWith("http", true)) {
                resolved = inner
            }
        }
        val enrichedHeaders = LinkedHashMap<String, String>(safeHeaders.size + 2).apply { putAll(safeHeaders) }
        val hasExplicitRefOrOrigin = enrichedHeaders.keys.any {
            it.equals("Referer", ignoreCase = true) || it.equals("Origin", ignoreCase = true)
        }
        val resolvedHost = runCatching { Uri.parse(resolved).host.orEmpty() }.getOrDefault("")
        if (!hasExplicitRefOrOrigin && resolvedHost.isNotBlank()) {
            val cdnDefaults = com.ariful.euthopiar.player.PlayerPlaybackNetworking.defaultCdnHeadersForHost(resolvedHost)
            cdnDefaults.forEach { (k, v) ->
                if (enrichedHeaders.keys.none { it.equals(k, ignoreCase = true) }) {
                    enrichedHeaders[k] = v
                }
            }
        }
        val formatHint = detectLiveStreamFormat(resolved, drm)
        val out = mutableListOf<LiveFeedVariant>()
        val seenUrls = hashSetOf<String>()

        fun addVariant(url: String, hdrs: Map<String, String>, fmt: String, d: LiveDrmConfig?) {
            if (url.isNotBlank() && seenUrls.add(url)) {
                out.add(LiveFeedVariant(url = url, headers = hdrs, format = fmt, drm = d))
            }
        }

        addVariant(resolved, enrichedHeaders, formatHint, drm)
        return out
    }

    private fun buildLiveStreamFeedUrls(
        rawUrl: String,
        headers: Map<String, String> = emptyMap(),
        notWebReady: Boolean = false
    ): List<String> = buildLiveFeedVariants(rawUrl, headers, notWebReady, null).map { it.url }

    private fun normalizePlayableLiveUrl(
        rawUrl: String,
        headers: Map<String, String>,
        notWebReady: Boolean = false
    ): String {
        return buildLiveFeedVariants(rawUrl, headers, notWebReady, null).firstOrNull()?.url
            ?: resolveServerUrl(stripPipeHeaders(rawUrl))
    }

    private fun cleanStremioLiveTitle(raw: String): String {
        var s = raw.trim()
        val quoteComma = s.lastIndexOf("\",")
        if (quoteComma >= 0 && quoteComma + 2 < s.length) {
            s = s.substring(quoteComma + 2).trim()
        }
        s = s.replace(Regex("^\\S{1,120}(?:%7C|%2F)[^,]{0,200},", RegexOption.IGNORE_CASE), "").trim()
        s = s.replace(Regex("[☰━═]+"), " ").replace(Regex("\\s+"), " ").trim()
        return s.ifBlank { "Live Channel" }
    }

    private fun cleanLiveLogoUrl(raw: String?): String? {
        val resolved = resolveServerUrl(raw).trim()
        if (resolved.isBlank()) return null
        val low = resolved.lowercase()
        if (low in setOf("null", "undefined", "none", "n/a", "false", "-") ||
            low.contains("iconexperience.com") ||
            low.contains("/unknown.png")
        ) {
            return null
        }
        return resolved
    }

    private fun normalizeDistinctTeamFlags(
        flagA: String?,
        flagB: String?,
        banner: String?
    ): Pair<String?, String?> {
        val cleanA = cleanLiveLogoUrl(flagA)
        val cleanB = cleanLiveLogoUrl(flagB)
        val cleanBanner = cleanLiveLogoUrl(banner)
        fun key(u: String): String = u.substringBefore('?').substringBefore('#').trim().lowercase()
        val aKey = cleanA?.let(::key)
        val bKey = cleanB?.let(::key)
        val bannerKey = cleanBanner?.let(::key)
        // If either "flag" is actually the shared match poster or both flags are identical, drop them so UI displays a single poster.
        if (aKey != null && bKey != null && aKey == bKey) return null to null
        val outA = if (aKey != null && aKey != bannerKey) cleanA else null
        val outB = if (bKey != null && bKey != bannerKey) cleanB else null
        return outA to outB
    }

    private fun isExpiredLiveTokenUrl(rawUrl: String): Boolean {
        val matches = Regex("[?&~/=](?:e|exp|expires)=(\\d{9,11})(?:[&~/|]|$)", RegexOption.IGNORE_CASE).findAll(rawUrl)
        val nowSec = System.currentTimeMillis() / 1000L
        for (m in matches) {
            val expSec = m.groupValues[1].toLongOrNull() ?: continue
            if (expSec in 1_000_000_000L..(nowSec - 60L)) return true
        }
        return false
    }

    private fun cleanLiveChannelMirrorKey(rawName: String): String {
        return cleanStremioLiveTitle(rawName)
            .replace(Regex("[☰┃┆║★•]+"), " ")
            .replace(Regex("\\[[^\\]]*\\]"), " ")
            .replace(
                Regex(
                    "\\((?:[^)]*\\b(?:1080p|720p|480p|360p|4k|uhd|fhd|hd|sd|hevc|h\\.?265|h\\.?264|backup|feed|alt|mirror|server|live|not\\s*24/7|geo-?blocked|opt|hls|dash|bk|uk|bd|in|ind)\\b[^)]*)\\)",
                    RegexOption.IGNORE_CASE
                ),
                " "
            )
            .replace(Regex("^(?:BD|IN|IND|PK|PAK|UK|US|USA|VIP|ENG|HIN|BNG|BEN)\\s*[:|\\-]\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(4k|uhd|fhd|hd|sd|1080p|720p|480p|360p|backup|bk)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[^\\p{L}\\p{N}\\s]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
    }

    private fun parseStremioLiveMetas(
        metas: JSONArray?,
        addonBaseUrl: String,
        addonName: String
    ): List<LiveChannel> {
        if (metas == null) return emptyList()
        val total = metas.length()
        val priorityRegex = Regex(
            "sony|zee|star\\s*(?:sports|jalsha|plus|gold|movies|bharat)|colors|aath|sab\\b|jalsha|bangla|somoy|jamuna|ekattor|tsports|t\\s*sports|gtv|gazi|maasranga|deepto|ntv|rtv|atn|btv|cricket|ipl|psl|bpl|willow|fancode|crichd|ten\\s*\\d|espn|sky\\s*sports|tnt\\s*sports|bein|discovery|nat\\s*geo|cartoon|nick|pogo|aaj\\s*tak|ndtv|abp",
            RegexOption.IGNORE_CASE
        )
        val prioritizedIndices = if (total <= 220) {
            (0 until total).toList()
        } else {
            val high = ArrayList<Int>(160)
            val rest = ArrayList<Int>(total)
            for (i in 0 until total) {
                val nm = metas.optJSONObject(i)?.optString("name").orEmpty()
                if (priorityRegex.containsMatchIn(nm)) high.add(i) else rest.add(i)
            }
            (high + rest).take(220)
        }
        val junkMetaNameRegex = Regex("^[\\s☰━═┃|]+$|group-title\\s*=|^\\s*q_\\d+,w_\\d+", RegexOption.IGNORE_CASE)
        val groupAttrExtractRegex = Regex("group-title\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
        val logoAttrExtractRegex = Regex("tvg-logo\\s*=\\s*\"(https?://[^\"]+)\"", RegexOption.IGNORE_CASE)
        return buildList {
            for (i in prioritizedIndices) {
                val m = metas.optJSONObject(i) ?: continue
                val id = m.optString("id").ifBlank { "$addonName-$i" }
                val rawMetaName = m.optString("name").trim()
                val leakedGroup = groupAttrExtractRegex.find(rawMetaName)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val leakedLogo = logoAttrExtractRegex.find(rawMetaName)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                // Clean leaked M3U attributes BEFORE junk filtering so valid JioHotstar/Distro TV/Jio Cinema Ind channels are preserved
                val cleanedName = cleanStremioLiveTitle(rawMetaName)
                if (rawMetaName.isNotBlank() && junkMetaNameRegex.containsMatchIn(cleanedName)) continue
                val genres = m.optJSONArray("genres")
                val group = addonName.ifBlank {
                    leakedGroup.ifBlank { genres?.optString(0)?.takeIf { it.isNotBlank() } ?: "Sports" }
                }
                val logo = cleanLiveLogoUrl(
                    m.optString("logo").ifBlank { m.optString("poster") }.ifBlank { leakedLogo }
                )

                val streams = m.optJSONArray("streams")
                val variants = mutableListOf<LiveFeedVariant>()
                val seenVariantUrls = hashSetOf<String>()
                // Tag every CricFy channel cleanly with its genre/source
                val playlistTitle = addonName.ifBlank { group }
                val streamLangHints = mutableListOf<String>()
                m.optString("language").takeIf { it.isNotBlank() }?.let { streamLangHints.add(it) }
                m.optString("lang").takeIf { it.isNotBlank() }?.let { streamLangHints.add(it) }
                if (streams != null) {
                    for (sIdx in 0 until streams.length()) {
                        val st = streams.optJSONObject(sIdx) ?: continue
                        val rawUrl = st.optString("url").trim()
                        val stServerName = st.optString("name").ifBlank { st.optString("title") }.trim()
                        val stTitle = st.optString("title").ifBlank { st.optString("name") }
                        st.optString("language").takeIf { it.isNotBlank() }?.let { streamLangHints.add(it) }
                        st.optString("lang").takeIf { it.isNotBlank() }?.let { streamLangHints.add(it) }
                        val drmCfg = parseLiveDrmConfig(st, rawUrl)
                        if (isUnplayableLiveUrl(rawUrl, "$cleanedName $stTitle", group, drmCfg, st)) continue
                        if (stTitle.isNotBlank()) streamLangHints.add(stTitle)
                        val baseHdrs = parseBehaviorHeaders(st, rawUrl)
                        val hdrs = if (stServerName.isNotBlank() && !baseHdrs.containsKey("X-Server-Name")) {
                            baseHdrs + ("X-Server-Name" to stServerName)
                        } else baseHdrs
                        val remux = isRemuxNeededForLive(rawUrl, st, drmCfg)
                        val feedVariants = buildLiveFeedVariants(rawUrl, hdrs, remux, drmCfg)
                        if (feedVariants.isNotEmpty()) {
                            feedVariants.forEach { v ->
                                if (seenVariantUrls.add(v.url)) variants.add(v)
                            }
                        }
                    }
                }

                // Skip broken CricFy blank-name placeholder entries that have no inline streams (dead upstream scrapers)
                if (rawMetaName.isBlank() && variants.isEmpty()) continue
                val name = if (rawMetaName.isBlank()) "Live Channel" else cleanedName.replace(Regex("^[☰━═┃|\\s]+"), "").trim()
                if (name.length < 2 && variants.isEmpty()) continue
                val detectedLanguage = detectLiveFeedLanguage(
                    streamLangHints.joinToString(" "),
                    rawMetaName,
                    cleanedName,
                    group,
                    playlistTitle
                )

                if (variants.isNotEmpty()) {
                    val primary = variants.first()
                    val fallbacks = variants.drop(1).take(24)
                    add(
                        LiveChannel(
                            id = id,
                            name = name,
                            group = group,
                            logo = logo,
                            streamUrl = primary.url,
                            headers = primary.headers,
                            playlistName = playlistTitle,
                            fallbackUrls = fallbacks.map { it.url },
                            format = primary.format,
                            drm = primary.drm,
                            fallbackHeaders = fallbacks.map { it.headers },
                            fallbackFormats = fallbacks.map { it.format },
                            fallbackDrms = fallbacks.map { it.drm },
                            language = detectedLanguage
                        )
                    )
                } else {
                    val encodedAddon = toBase64Url(addonBaseUrl)
                    add(
                        LiveChannel(
                            id = "stremio-lazy://$encodedAddon|$id",
                            name = name,
                            group = group,
                            logo = logo,
                            streamUrl = "stremio-lazy://$encodedAddon|$id",
                            headers = emptyMap(),
                            playlistName = playlistTitle,
                            language = detectedLanguage
                        )
                    )
                }
            }
        }
    }

    private fun extractM3uAttr(extInfLine: String, attr: String): String {
        val m = Regex("$attr\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(extInfLine)
        return m?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun parseM3uIptvPlaylist(
        body: String,
        sourceSlug: String,
        playlistName: String,
        filterRegex: Regex? = null,
        maxChannels: Int = 600,
        fallbackLangHint: String = "Hindi / English",
        deduplicateByName: Boolean = true
    ): List<LiveChannel> {
        if (body.isBlank() || !body.contains("#EXTINF", ignoreCase = true)) return emptyList()
        val lines = body.lineSequence().iterator()
        val out = mutableListOf<LiveChannel>()
        val seenNames = hashSetOf<String>()
        var pendingExtInf: String? = null
        val pendingHeaders = linkedMapOf<String, String>()
        var pendingLicenseType = ""
        var pendingLicenseUrl: String? = null
        val pendingClearKeys = linkedMapOf<String, String>()
        var pendingManifestType = ""

        fun resetPendingProps() {
            pendingHeaders.clear()
            pendingLicenseType = ""
            pendingLicenseUrl = null
            pendingClearKeys.clear()
            pendingManifestType = ""
        }

        fun ingestClearKeySpec(rawSpec: String) {
            val trimmed = rawSpec.trim()
            if (trimmed.isBlank()) return
            if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                val (cleanLic, licHdrs) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(trimmed)
                if (cleanLic.isNotBlank()) pendingLicenseUrl = cleanLic
                licHdrs.forEach { (hk, hv) -> pendingHeaders.putIfAbsent(hk, hv) }
                return
            }
            if (trimmed.startsWith("{")) {
                runCatching {
                    val j = JSONObject(trimmed)
                    val keysArr = j.optJSONArray("keys")
                    if (keysArr != null) {
                        for (ki in 0 until keysArr.length()) {
                            val ko = keysArr.optJSONObject(ki) ?: continue
                            val kid = ko.optString("kid").ifBlank { ko.optString("keyId") }.trim()
                            val kVal = ko.optString("k").ifBlank { ko.optString("key") }.trim()
                            if (kid.isNotBlank() && kVal.isNotBlank()) pendingClearKeys[kid] = kVal
                        }
                    } else {
                        val it = j.keys()
                        while (it.hasNext()) {
                            val k = it.next()
                            val v = j.optString(k).trim()
                            if (k.isNotBlank() && v.isNotBlank() && !k.equals("type", true)) {
                                pendingClearKeys[k.removePrefix("0x").removePrefix("0X")] = v.removePrefix("0x").removePrefix("0X")
                            }
                        }
                    }
                }
                return
            }
            trimmed.split(Regex("[,;&]")).forEach { part ->
                val splitIdx = if (part.contains(':')) part.indexOf(':') else part.indexOf('=')
                if (splitIdx > 0) {
                    val kid = part.substring(0, splitIdx).trim().removePrefix("0x").removePrefix("0X")
                    val key = part.substring(splitIdx + 1).trim().removePrefix("0x").removePrefix("0X")
                    if (kid.isNotBlank() && key.isNotBlank()) {
                        pendingClearKeys[kid] = key
                    }
                }
            }
        }

        while (lines.hasNext() && out.size < maxChannels) {
            val rawLine = lines.next().trim()
            if (rawLine.isEmpty()) continue
            if (rawLine.startsWith("#EXTM3U", ignoreCase = true)) continue
            if (rawLine.startsWith("#EXTINF", ignoreCase = true)) {
                pendingExtInf = rawLine
                resetPendingProps()
                extractM3uAttr(rawLine, "http-user-agent").takeIf { it.isNotBlank() }?.let { pendingHeaders["User-Agent"] = it }
                extractM3uAttr(rawLine, "http-referrer").takeIf { it.isNotBlank() }?.let { pendingHeaders["Referer"] = it }
                extractM3uAttr(rawLine, "http-origin").takeIf { it.isNotBlank() }?.let { pendingHeaders["Origin"] = it }
                continue
            }
            if (rawLine.startsWith("#EXTVLCOPT:", ignoreCase = true)) {
                val opt = rawLine.substringAfter(":").trim()
                val eq = opt.indexOf('=')
                if (eq > 0) {
                    val k = opt.substring(0, eq).trim().lowercase()
                    val v = opt.substring(eq + 1).trim()
                    if (v.isNotBlank()) {
                        when (k) {
                            "http-user-agent" -> pendingHeaders["User-Agent"] = v
                            "http-referrer", "http-referer" -> pendingHeaders["Referer"] = v
                            "http-origin" -> pendingHeaders["Origin"] = v
                            "http-cookie" -> pendingHeaders["Cookie"] = v
                        }
                    }
                }
                continue
            }
            if (rawLine.startsWith("#EXTHTTP:", ignoreCase = true)) {
                val jsonPart = rawLine.substringAfter(":").trim()
                if (jsonPart.startsWith("{")) {
                    runCatching {
                        val obj = JSONObject(jsonPart)
                        val it = obj.keys()
                        while (it.hasNext()) {
                            val k = it.next()
                            val v = obj.optString(k).trim()
                            if (k.isNotBlank() && v.isNotBlank()) {
                                pendingHeaders[normalizeLiveHeaderName(k)] = v
                            }
                        }
                    }
                }
                continue
            }
            if (rawLine.startsWith("#KODIPROP:", ignoreCase = true)) {
                val prop = rawLine.substringAfter(":").trim()
                val eq = prop.indexOf('=')
                if (eq > 0) {
                    val k = prop.substring(0, eq).trim().lowercase()
                    val v = prop.substring(eq + 1).trim()
                    when {
                        k == "inputstream.adaptive.license_type" -> pendingLicenseType = v
                        k == "inputstream.adaptive.license_key" -> ingestClearKeySpec(v)
                        k == "inputstream.adaptive.manifest_type" -> pendingManifestType = v.lowercase()
                        k == "inputstream.adaptive.stream_headers" && v.isNotBlank() -> {
                            v.split('&').forEach { pair ->
                                val peq = pair.indexOf('=')
                                if (peq > 0) {
                                    val hk = normalizeLiveHeaderName(
                                        runCatching { Uri.decode(pair.substring(0, peq)).trim() }
                                            .getOrDefault(pair.substring(0, peq).trim())
                                    )
                                    val hv = runCatching { Uri.decode(pair.substring(peq + 1)).trim() }
                                        .getOrDefault(pair.substring(peq + 1).trim())
                                    if (hk.isNotBlank() && hv.isNotBlank()) pendingHeaders[hk] = hv
                                }
                            }
                        }
                        k == "http-cookie" && v.isNotBlank() -> pendingHeaders["Cookie"] = v
                        k == "http-user-agent" && v.isNotBlank() -> pendingHeaders["User-Agent"] = v
                    }
                }
                continue
            }
            if (rawLine.startsWith("#")) continue

            val extInf = pendingExtInf
            pendingExtInf = null
            if (extInf == null) {
                resetPendingProps()
                continue
            }

            // Extract channel title after last comma outside quotes
            var inQuotes = false
            var commaIdx = -1
            for (ci in extInf.indices) {
                when (extInf[ci]) {
                    '"' -> inQuotes = !inQuotes
                    ',' -> if (!inQuotes) commaIdx = ci
                }
            }
            val rawName = if (commaIdx >= 0 && commaIdx + 1 < extInf.length) {
                extInf.substring(commaIdx + 1).trim()
            } else {
                extractM3uAttr(extInf, "tvg-name").ifBlank { "Live Channel" }
            }
            val cleanedTitle = cleanStremioLiveTitle(
                rawName.replace(Regex("\\s*[ⓎⒼ]+\\s*$"), "").trim()
            )
            if (filterRegex != null && !filterRegex.containsMatchIn("$cleanedTitle $extInf")) {
                resetPendingProps()
                continue
            }

            val groupAttr = extractM3uAttr(extInf, "group-title")
                .split(';')
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                .orEmpty()
                .ifBlank { playlistName }
            val logoUrl = cleanLiveLogoUrl(extractM3uAttr(extInf, "tvg-logo"))
            val tvgLang = extractM3uAttr(extInf, "tvg-language")
            val pipeHdrs = parseBehaviorHeaders(null, rawLine)
            val combinedHdrs = linkedMapOf<String, String>().apply {
                putAll(pendingHeaders)
                putAll(pipeHdrs)
            }
            val licTypeLower = pendingLicenseType.lowercase()
            val hasClearKeyHint = licTypeLower.contains("clearkey") ||
                pendingClearKeys.isNotEmpty() ||
                (!pendingLicenseUrl.isNullOrBlank() && !Regex("widevine|playready|fairplay", RegexOption.IGNORE_CASE).containsMatchIn(licTypeLower))
            val drmCfg = if (hasClearKeyHint && (pendingClearKeys.isNotEmpty() || !pendingLicenseUrl.isNullOrBlank())) {
                LiveDrmConfig(
                    type = "clearKey",
                    clearKeys = LinkedHashMap(pendingClearKeys),
                    licenseUrl = pendingLicenseUrl
                )
            } else null
            val hintFormat = when {
                pendingManifestType == "mpd" || pendingManifestType == "dash" -> "dash"
                pendingManifestType == "hls" -> "hls"
                else -> ""
            }
            resetPendingProps()

            if (isUnplayableLiveUrl(rawLine, cleanedTitle, groupAttr, drmCfg, null)) continue
            val variants = buildLiveFeedVariants(
                rawUrl = rawLine,
                headers = combinedHdrs,
                notWebReady = isRemuxNeededForLive(rawLine, null, drmCfg),
                drm = drmCfg
            )
            if (variants.isEmpty()) continue
            if (deduplicateByName) {
                val dedupKey = "${cleanLiveChannelMirrorKey(cleanedTitle)}|${groupAttr.lowercase()}"
                if (filterRegex != null && !seenNames.add(cleanLiveChannelMirrorKey(cleanedTitle))) {
                    continue
                } else if (!seenNames.add(dedupKey)) {
                    continue
                }
            }

            val detectedLang = detectLiveFeedLanguage(tvgLang, cleanedTitle, groupAttr, playlistName)
                .ifBlank { fallbackLangHint }
            val primary = variants.first()
            val primaryFmt = primary.format.ifBlank { hintFormat }
            val rest = variants.drop(1).take(6)
            out.add(
                LiveChannel(
                    id = "$sourceSlug-${out.size}",
                    name = cleanedTitle,
                    group = groupAttr,
                    logo = logoUrl,
                    streamUrl = primary.url,
                    headers = primary.headers,
                    playlistName = playlistName,
                    fallbackUrls = rest.map { it.url },
                    format = primaryFmt,
                    drm = primary.drm,
                    fallbackHeaders = rest.map { it.headers },
                    fallbackFormats = rest.map { it.format.ifBlank { hintFormat } },
                    fallbackDrms = rest.map { it.drm },
                    language = detectedLang
                )
            )
        }
        return out
    }

    private suspend fun fetchCricfyDirectM3uChannels(m3uUrl: String, playlistLabel: String = "CricFy"): List<LiveChannel> {
        val cleanUrl = m3uUrl.trim()
        if (!cleanUrl.startsWith("http", true)) return emptyList()
        val now = System.currentTimeMillis()
        val staleEntry = sharedCricfyM3uCache[cleanUrl]
        if (staleEntry != null && now - staleEntry.first < 5 * 60 * 1000L && staleEntry.second.isNotEmpty()) {
            return staleEntry.second
        }
        val candidateUas = listOf(
            PlayerPlaybackNetworking.CRICFY_M3U_USER_AGENT,
            PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT,
            PlayerPlaybackNetworking.IPTV_PLAYER_USER_AGENT
        )
        var body: String? = null
        for (ua in candidateUas) {
            val res = getTextWithStatus(
                cleanUrl,
                timeoutReadSec = 8,
                extraHeaders = mapOf("User-Agent" to ua)
            )
            val candidateBody = res.body
            if (!candidateBody.isNullOrBlank() && candidateBody.contains("#EXTINF", ignoreCase = true)) {
                body = candidateBody
                break
            }
        }
        if (body.isNullOrBlank()) {
            return staleEntry?.second.orEmpty()
        }
        val parsed = parseM3uIptvPlaylist(
            body = body,
            sourceSlug = "cricfy-m3u-${cleanUrl.hashCode()}",
            playlistName = playlistLabel,
            filterRegex = null,
            maxChannels = 800,
            fallbackLangHint = "",
            deduplicateByName = false
        )
        if (parsed.isNotEmpty()) {
            sharedCricfyM3uCache[cleanUrl] = now to parsed
            return parsed
        }
        return staleEntry?.second.orEmpty()
    }

    private suspend fun fetchAndParseM3uPlaylist(
        providerId: String,
        url: String,
        cacheFile: String,
        playlistName: String,
        filterRegex: Regex? = null,
        maxChannels: Int = 160,
        fallbackLangHint: String = "Hindi / English"
    ): List<LiveChannel> {
        if (prefs.getDisabledProviderIds().contains(providerId)) return emptyList()
        val fetched = getText(url, 6)?.takeIf { it.contains("#EXTINF", ignoreCase = true) }
        if (!fetched.isNullOrBlank()) {
            val parsed = parseM3uIptvPlaylist(fetched, providerId, playlistName, filterRegex, maxChannels, fallbackLangHint)
            if (parsed.isNotEmpty()) {
                prefs.writeCacheFile(cacheFile, fetched)
                return parsed
            }
        }
        val cached = prefs.readCacheFile(cacheFile)
        if (!cached.isNullOrBlank()) {
            return parseM3uIptvPlaylist(cached, providerId, playlistName, filterRegex, maxChannels, fallbackLangHint)
        }
        return emptyList()
    }

    private suspend fun fetchFanCodeBundle(nowMs: Long): Pair<List<LiveChannel>, List<LiveEventItem>> = coroutineScope {
        if (prefs.getDisabledProviderIds().contains("live-fancode-events")) {
            return@coroutineScope emptyList<LiveChannel>() to emptyList()
        }
        val primaryUrl = "https://raw.githubusercontent.com/drmlive/fancode-live-events/main/fancode.json"
        val backupUrl = "https://raw.githubusercontent.com/byte-capsule/FanCode-Hls-Fetcher/main/Fancode_hls_m3u8.Json"

        val primaryJob = async {
            getText(primaryUrl, 5)?.takeIf { it.contains("\"matches\"", true) }
        }
        val backupJob = async {
            getText(backupUrl, 5)?.takeIf { it.contains("\"matches\"", true) }
        }

        val rawPrimary = primaryJob.await().also {
            if (!it.isNullOrBlank()) prefs.writeCacheFile("fancode_primary.json", it)
        } ?: prefs.readCacheFile("fancode_primary.json")
        val rawBackup = backupJob.await().also {
            if (!it.isNullOrBlank()) prefs.writeCacheFile("fancode_backup.json", it)
        } ?: prefs.readCacheFile("fancode_backup.json")

        val channelsOut = mutableListOf<LiveChannel>()
        val eventsOut = mutableListOf<LiveEventItem>()
        val eventIndexByKey = hashMapOf<String, Int>()
        val fanCodeDefaultHeaders = mapOf(
            "Referer" to "https://www.fancode.com/",
            "Origin" to "https://www.fancode.com",
            "Accept" to "*/*"
        )

        fun parseFanCodeFeedBody(body: String?, sourceTag: String) {
            if (body.isNullOrBlank()) return
            try {
                val arr = JSONObject(body).optJSONArray("matches") ?: return
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val matchId = m.optString("match_id").ifBlank { "$sourceTag-$i" }
                    val matchName = m.optString("match_name").ifBlank { m.optString("title") }.trim()
                    val eventName = m.optString("event_name").trim()
                    val cat = m.optString("event_category").ifBlank { m.optString("event_catagory") }.trim()
                        .ifBlank { detectSportCategory("$matchName $eventName") }
                    if (matchName.isBlank()) continue
                    if (isHighlightOrPromo("$matchName $eventName $cat")) continue

                    val statusRaw = m.optString("status").trim().uppercase()
                    val team1 = m.optString("team_1").trim()
                    val team2 = m.optString("team_2").trim()
                    val banner = cleanLiveLogoUrl(m.optString("src").ifBlank { m.optString("banner") })
                    val (flag1, flag2) = normalizeDistinctTeamFlags(
                        flagA = cleanLiveLogoUrl(m.optString("team_1_flag")) ?: resolveCountryFlagUrl(team1),
                        flagB = cleanLiveLogoUrl(m.optString("team_2_flag")) ?: resolveCountryFlagUrl(team2),
                        banner = banner
                    )

                    val candidateStreamUrls = linkedMapOf<String, String>()
                    fun addStreamUrl(label: String, raw: String?) {
                        val u = raw?.trim().orEmpty()
                        if (u.startsWith("http", true) && !isUnplayableLiveUrl(u, matchName, cat, null, null)) {
                            candidateStreamUrls.putIfAbsent(u, label)
                        }
                    }
                    addStreamUrl("AdFree HLS", m.optString("adfree_url"))
                    addStreamUrl("FanCode DAI", m.optString("dai_url"))
                    addStreamUrl("FanCode HLS", m.optString("stream_link"))
                    m.optJSONObject("STREAMING_CDN")?.let { cdn ->
                        val keys = cdn.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = cdn.optString(k)
                            if (v.startsWith("http", true)) {
                                addStreamUrl(k.replace("_", " "), v)
                            }
                        }
                    }

                    val matchChannels = mutableListOf<LiveChannel>()
                    candidateStreamUrls.entries.forEachIndexed { idx, (rawUrl, cdnLabel) ->
                        val initialHeaders = if (rawUrl.contains("fancode", true) || rawUrl.contains("fdlive", true)) {
                            fanCodeDefaultHeaders
                        } else {
                            emptyMap()
                        }
                        val variants = buildLiveFeedVariants(rawUrl, initialHeaders, false, null)
                        if (variants.isNotEmpty()) {
                            val first = variants.first()
                            val rest = variants.drop(1)
                            val ch = LiveChannel(
                                id = "fancode-$sourceTag-$matchId-$idx",
                                name = "$matchName ($cdnLabel)",
                                group = "FanCode · $cat",
                                logo = banner ?: flag1,
                                streamUrl = first.url,
                                headers = first.headers,
                                playlistName = "FanCode Sports",
                                fallbackUrls = rest.map { it.url },
                                format = first.format,
                                drm = null,
                                fallbackHeaders = rest.map { it.headers },
                                fallbackFormats = rest.map { it.format },
                                fallbackDrms = rest.map { it.drm },
                                language = detectLiveFeedLanguage(m.optString("language"), matchName, eventName, "Hindi / English")
                            )
                            matchChannels.add(ch)
                            channelsOut.add(ch)
                        }
                    }

                    val fcStartMs = parseIsoUtcMs(m.optString("startTime"))
                        ?: parseIsoUtcMs(m.optString("start_time"))
                        ?: 0L
                    val fcEndMs = parseIsoUtcMs(m.optString("endTime"))
                        ?: parseIsoUtcMs(m.optString("end_time"))
                    val isExplicitlyEnded = statusRaw in setOf("COMPLETED", "ENDED", "RESULT", "FINISHED", "FT", "FINAL", "CANCELLED", "CANCELED", "ABANDONED", "POSTPONED") ||
                        LIVE_ENDED_STATUS_REGEX.containsMatchIn("$statusRaw $matchName")
                    val derivedStatus = when {
                        isExplicitlyEnded -> "recent"
                        fcEndMs != null && fcEndMs > 0L && nowMs > fcEndMs -> "recent"
                        fcStartMs > nowMs + 60_000L -> "upcoming"
                        fcStartMs > 0L && fcEndMs == null && (nowMs - fcStartMs > maxLiveDurationMsForEvent(cat, cat, matchName)) -> "recent"
                        statusRaw == "LIVE" -> "live"
                        statusRaw == "UPCOMING" || statusRaw == "SCHEDULED" || statusRaw == "NOT STARTED" -> "upcoming"
                        matchChannels.isNotEmpty() -> "live"
                        else -> "upcoming"
                    }
                    val effectiveStartMs = when {
                        fcStartMs > 0L -> fcStartMs
                        derivedStatus == "live" -> nowMs - 30 * 60_000L
                        derivedStatus == "upcoming" -> nowMs + 60 * 60_000L
                        else -> 0L
                    }
                    val dedupKey = if (team1.isNotBlank() && team2.isNotBlank()) {
                        canonicalPairKey(team1, team2)
                    } else {
                        matchName.lowercase().replace(Regex("\\s+"), " ")
                    }
                    val existingIdx = eventIndexByKey[dedupKey]
                    if (existingIdx != null) {
                        val existing = eventsOut[existingIdx]
                        if (existing.status != "recent" && derivedStatus != "recent" && matchChannels.isNotEmpty()) {
                            val mergedChannels = (existing.channels + matchChannels)
                                .distinctBy { it.streamUrl.trim().substringBefore('|').lowercase() }
                            val upgradedLive = existing.isLive || derivedStatus == "live"
                            val (mergedFlagA, mergedFlagB) = normalizeDistinctTeamFlags(
                                flagA = existing.teamAFlag ?: flag1,
                                flagB = existing.teamBFlag ?: flag2,
                                banner = existing.imageUrl ?: banner
                            )
                            eventsOut[existingIdx] = existing.copy(
                                imageUrl = existing.imageUrl ?: banner,
                                teamAFlag = mergedFlagA,
                                teamBFlag = mergedFlagB,
                                statusText = if (upgradedLive) "LIVE" else existing.statusText,
                                status = if (upgradedLive) "live" else existing.status,
                                isLive = upgradedLive,
                                channelId = existing.channelId ?: mergedChannels.firstOrNull()?.id,
                                streamUrl = existing.streamUrl ?: mergedChannels.firstOrNull()?.streamUrl,
                                channels = mergedChannels,
                                hasDedicatedStream = mergedChannels.isNotEmpty()
                            )
                        }
                    } else if (derivedStatus != "recent" || fcEndMs != null || isExplicitlyEnded) {
                        eventIndexByKey[dedupKey] = eventsOut.size
                        eventsOut.add(
                            LiveEventItem(
                                id = "fancode-$matchId",
                                title = if (eventName.isNotBlank() && !matchName.contains(eventName, true)) "$matchName ($eventName)" else matchName,
                                category = detectSportCategory("$matchName $cat"),
                                imageUrl = banner,
                                teamA = team1,
                                teamB = team2,
                                teamAFlag = flag1,
                                teamBFlag = flag2,
                                statusText = when (derivedStatus) {
                                    "live" -> "LIVE"
                                    "recent" -> if (statusRaw.isNotBlank() && statusRaw != "LIVE") statusRaw else "ENDED"
                                    else -> "UPCOMING"
                                },
                                status = derivedStatus,
                                matchType = cat.uppercase().takeIf { it.length <= 16 } ?: "CRICKET",
                                startTimeMs = effectiveStartMs,
                                endTimeMs = fcEndMs,
                                channelId = if (derivedStatus != "recent") matchChannels.firstOrNull()?.id else null,
                                streamUrl = if (derivedStatus != "recent") matchChannels.firstOrNull()?.streamUrl else null,
                                league = eventName.ifBlank { "FanCode" },
                                isLive = derivedStatus == "live",
                                channels = if (derivedStatus != "recent") matchChannels else emptyList(),
                                hasDedicatedStream = derivedStatus != "recent" && matchChannels.isNotEmpty()
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        parseFanCodeFeedBody(rawPrimary, "drmlive")
        parseFanCodeFeedBody(rawBackup, "bytecap")
        channelsOut to eventsOut
    }

    suspend fun getLiveChannels(forceRefresh: Boolean = false): List<LiveChannel> = coroutineScope {
        if (!forceRefresh) {
            sharedLiveChannelsCache?.let { (ts, cached) ->
                if (System.currentTimeMillis() - ts < LIVE_CHANNELS_CACHE_TTL_MS && cached.isNotEmpty()) {
                    return@coroutineScope cached
                }
            }
        }

        val cricfyBase = "https://cricfy-stremio-addon.vercel.app"
        val nowMs = System.currentTimeMillis()
        if (forceRefresh) {
            cricfyEmptyGenreUntilMs.clear()
            sharedCricfyM3uCache.clear()
        }
        val preferredOrder = listOf(
            "SKY SPORTS", "FREE SPORTS", "SONY BD", "JIOHOTSTAR", "TOFFEE BD",
            "HOTSTAR", "TAPMAD LIVE", "ICC TV", "FANCODE IND", "SONYLIV",
            "PRIME LIVE", "CRICHD", "JIOTV+", "WAVES OTT", "SONY IN",
            "JIO CINEMA IND", "SUN NXT", "SUN NXT 2", "SUN DIRECT", "DISH TV",
            "INDIA TV", "INDIA TV 2", "AYNA", "AYNA 2", "VOOT BD", "SAMSUNG TV",
            "DISTRO TV", "FREE TV", "PISHOW", "WATCHO", "DANGAL TV",
            "SOFAST", "IZZI GO", "JAGOBD", "YUPPTV", "PLUTO TV", "WORLD TV 2"
        )

        val manifestBody = getText("$cricfyBase/manifest.json", 6)

        val discoveredGenres = mutableListOf<String>()
        if (!manifestBody.isNullOrBlank()) {
            try {
                val cats = JSONObject(manifestBody).optJSONArray("catalogs")
                if (cats != null) {
                    for (i in 0 until cats.length()) {
                        val c = cats.optJSONObject(i) ?: continue
                        val extra = c.optJSONArray("extra") ?: continue
                        for (exIdx in 0 until extra.length()) {
                            val ex = extra.optJSONObject(exIdx) ?: continue
                            if (ex.optString("name") == "genre") {
                                val opts = ex.optJSONArray("options") ?: continue
                                for (gIdx in 0 until opts.length()) {
                                    val g = opts.optString(gIdx).trim()
                                    val coolUntil = cricfyEmptyGenreUntilMs[g.lowercase()] ?: 0L
                                    if (g.isNotBlank() && (forceRefresh || nowMs >= coolUntil)) {
                                        discoveredGenres.add(g)
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val baseGenrePool = if (discoveredGenres.isNotEmpty()) discoveredGenres else preferredOrder
        val orderedGenres = (
            preferredOrder.filter { p -> baseGenrePool.any { it.equals(p, ignoreCase = true) } } +
                baseGenrePool.filter { g -> preferredOrder.none { it.equals(g, ignoreCase = true) } }
            ).distinctBy { it.lowercase() }

        // Publish CricFy genre order so LiveTvScreen shows sports & popular Indian/BD OTT categories first
        val genreMetas = orderedGenres.mapIndexed { idx, genre ->
            PlayFyCategoryMeta("cricfy-$idx", genre, null)
        }
        synchronized(sharedPlayFyCategoriesOrdered) {
            sharedPlayFyCategoriesOrdered.clear()
            sharedPlayFyCategoriesOrdered.addAll(genreMetas)
        }
        sharedPlayFyCategoryLogos.clear()

        suspend fun fetchCricfyGenre(genreLabel: String): List<LiveChannel> {
            val encodedGenre = encode(genreLabel).replace("+", "%20")
            val catUrl = "$cricfyBase/catalog/tv/cricfy_catalog/genre=$encodedGenre.json"
            val body = getText(catUrl, 5) ?: return emptyList()
            return try {
                val metas = JSONObject(body).optJSONArray("metas")
                val parsed = parseStremioLiveMetas(metas, cricfyBase, genreLabel)
                if (parsed.isEmpty()) {
                    cricfyEmptyGenreUntilMs[genreLabel.lowercase()] = System.currentTimeMillis() + 30 * 60 * 1000L
                } else {
                    cricfyEmptyGenreUntilMs.remove(genreLabel.lowercase())
                }
                parsed
            } catch (_: Exception) {
                emptyList()
            }
        }

        val sem = Semaphore(10)
        val allChannels = orderedGenres.map { genre ->
            async {
                sem.withPermit {
                    fetchCricfyGenre(genre)
                }
            }
        }.awaitAll().flatten()

        // Group same-name + same-group CricFy mirrors so backup stream feeds preserve headers, format, ClearKey DRM, and lazy fallbacks
        val grouped = allChannels
            .groupBy {
                val cleanKey = cleanLiveChannelMirrorKey(it.name).ifBlank { it.name.lowercase().trim() }
                cleanKey to it.group.lowercase().trim()
            }
            .values
            .map { copies ->
                val sortedCopies = copies.sortedWith(
                    compareBy<LiveChannel>(
                        { if (it.streamUrl.startsWith("stremio-lazy://", true)) 1 else 0 },
                        { if (isExpiredLiveTokenUrl(it.streamUrl)) 1 else 0 },
                        { if (it.streamUrl.contains("tiger-hub.vercel.app", true)) 2 else 0 },
                        { if (it.streamUrl.contains("slivcdn.com", true) && !it.streamUrl.contains("hdnea=", true) && !it.streamUrl.contains("token=", true)) 1 else 0 },
                        { if (it.streamUrl.startsWith("https://", true)) 0 else 1 }
                    )
                )
                val playableCopies = sortedCopies.filter { !it.streamUrl.startsWith("stremio-lazy://", ignoreCase = true) }
                val lazyCopies = sortedCopies.filter { it.streamUrl.startsWith("stremio-lazy://", ignoreCase = true) }
                val primary = playableCopies.firstOrNull() ?: sortedCopies.first()
                val bestLogo = sortedCopies.firstNotNullOfOrNull { it.logo } ?: primary.logo
                val mergedVariants = mutableListOf<LiveFeedVariant>()
                val seenUrls = hashSetOf<String>()
                playableCopies.forEach { cp ->
                    val cpHdrs = if (cp.name.isNotBlank() && !cp.headers.containsKey("X-Server-Name")) {
                        cp.headers + ("X-Server-Name" to cp.name)
                    } else cp.headers
                    if (cp.streamUrl.isNotBlank() && seenUrls.add(cp.streamUrl)) {
                        mergedVariants.add(LiveFeedVariant(cp.streamUrl, cpHdrs, cp.format, cp.drm))
                    }
                    cp.fallbackUrls.forEachIndexed { idx, fUrl ->
                        if (fUrl.isNotBlank() && seenUrls.add(fUrl)) {
                            val fbHdr = cp.fallbackHeaders.getOrNull(idx).orEmpty()
                            val fbWithServer = if (cp.name.isNotBlank() && !fbHdr.containsKey("X-Server-Name")) {
                                fbHdr + ("X-Server-Name" to cp.name)
                            } else fbHdr
                            mergedVariants.add(
                                LiveFeedVariant(
                                    url = fUrl,
                                    headers = fbWithServer,
                                    format = cp.fallbackFormats.getOrNull(idx).orEmpty(),
                                    drm = cp.fallbackDrms.getOrNull(idx)
                                )
                            )
                        }
                    }
                }
                lazyCopies.forEach { lc ->
                    if (lc.streamUrl.isNotBlank() && seenUrls.add(lc.streamUrl)) {
                        val lcHdr = if (lc.name.isNotBlank() && !lc.headers.containsKey("X-Server-Name")) {
                            lc.headers + ("X-Server-Name" to lc.name)
                        } else lc.headers
                        mergedVariants.add(LiveFeedVariant(lc.streamUrl, lcHdr, lc.format, lc.drm))
                    }
                }
                val bestLanguage = sortedCopies
                    .firstOrNull { it.language.isNotBlank() }?.language
                    ?: primary.language
                if (mergedVariants.isNotEmpty()) {
                    val firstVar = mergedVariants.first()
                    val rest = mergedVariants.drop(1).take(16)
                    primary.copy(
                        logo = bestLogo,
                        streamUrl = firstVar.url,
                        headers = firstVar.headers,
                        format = firstVar.format,
                        drm = firstVar.drm,
                        fallbackUrls = rest.map { it.url },
                        fallbackHeaders = rest.map { it.headers },
                        fallbackFormats = rest.map { it.format },
                        fallbackDrms = rest.map { it.drm },
                        language = bestLanguage
                    )
                } else {
                    primary.copy(logo = bestLogo, language = bestLanguage)
                }
            }

        if (grouped.isNotEmpty()) {
            sharedLiveChannelsCache = System.currentTimeMillis() to grouped
            // Persist compact CricFy snapshot for instant warm startup (preserving ClearKey DRM & fallback headers)
            runCatching {
                val arr = JSONArray()
                grouped.take(1000).forEach { ch ->
                    arr.put(
                        JSONObject().apply {
                            put("id", ch.id)
                            put("name", ch.name)
                            put("group", ch.group)
                            put("logo", ch.logo.orEmpty())
                            put("streamUrl", ch.streamUrl)
                            put("playlistName", ch.playlistName)
                            put("format", ch.format)
                            put("language", ch.language)
                            if (ch.headers.isNotEmpty()) put("headers", JSONObject(ch.headers))
                            encodeLiveDrmJson(ch.drm)?.let { put("drm", it) }
                            if (ch.fallbackUrls.isNotEmpty()) put("fallbackUrls", JSONArray(ch.fallbackUrls))
                            if (ch.fallbackFormats.isNotEmpty()) put("fallbackFormats", JSONArray(ch.fallbackFormats))
                            if (ch.fallbackHeaders.isNotEmpty()) {
                                put("fallbackHeaders", JSONArray(ch.fallbackHeaders.map { hm -> JSONObject(hm) }))
                            }
                            if (ch.fallbackDrms.any { it != null }) {
                                put(
                                    "fallbackDrms",
                                    JSONArray().apply {
                                        ch.fallbackDrms.forEach { d -> put(encodeLiveDrmJson(d) ?: JSONObject.NULL) }
                                    }
                                )
                            }
                        }
                    )
                }
                prefs.writeCacheFile("cricfy_channels_raw.json", arr.toString())
            }
            return@coroutineScope grouped
        }
        getCachedLiveChannelsSnapshot().orEmpty()
    }

    private fun detectSportCategory(text: String): String = when {
        Regex("cricket|ipl|t20|odi|test\\b|psl|bpl|bbl|iltt20|ilt20|sa20|cpl|willow|cric", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Cricket"
        Regex("football|soccer|premier|champions|ucl|europa|la liga|laliga|bundesliga|serie a|ligue 1|mls|fc\\b|fifa|uefa", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Football"
        Regex("wwe|ufc|mma|nxt|smackdown|raw|aew|boxing|combat|fight night", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Combat"
        Regex("f1|formula|motogp|nascar|racing|motorsport|grand prix", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Motorsport"
        Regex("nba|basketball|wnba|euroleague", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Basketball"
        else -> "Sports"
    }

    private fun isHighlightOrPromo(text: String): Boolean =
        Regex("\\b(full\\s+highlights?|highlights?\\b|replay\\b|recap\\b|pre[-\\s]?show|post[-\\s]?show)\\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)

    private val liveLangPrefixRegex = Regex("^(?:ENG|HIN|TAM|TEL|BNG|SPA|POR|ITA|KAN|UK)\\s*\\|\\s*", RegexOption.IGNORE_CASE)
    private val liveQualityBracketRegex = Regex("\\[(?:LIVE|HD|FHD|4K|SD|UHD|RAW|MULTI|H264|H265)\\]|\\((?:LIVE|HD|FHD|4K|SD|UHD)\\)", RegexOption.IGNORE_CASE)
    private val liveNonMatchNoiseRegex = Regex("\\b(chef\\s+vs\\s+chef|gli\\s+immortali|seagal\\s+vs\\s+lundgren|food\\s+network)\\b", RegexOption.IGNORE_CASE)
    private val liveVsSplitRegex = Regex("\\s+vs\\.?\\s+", RegexOption.IGNORE_CASE)
    private val liveBroadcasterPrefixRegex = Regex(
        "^(?:fancode|crichd|sonyliv|sony\\s*liv|sony|tapmad|stream|sky\\s*sports(?:\\s*\\w+)?|star\\s*sports(?:\\s*\\w+)?|tnt\\s*sports(?:\\s*\\w+)?|bt\\s*sport(?:\\s*\\w+)?|ptv\\s*sports|a\\s*sports|ten\\s*sports|ten\\s*cricket|willow(?:\\s*hd)?|espn(?:\\s*\\w+)?|bein(?:\\s*sports?)?(?:\\s*\\w+)?|fox\\s*sports(?:\\s*\\w+)?|super\\s*sport(?:\\s*\\w+)?|t\\s*sports|gtv|live\\s*event|live|hd|fhd)\\s*\\d*\\s*[:|\\-–—]\\s*",
        RegexOption.IGNORE_CASE
    )
    private val liveTrailingSuffixRegex = Regex(
        "\\s*[:|\\-–—]\\s*(?:live|hd|fhd|4k|sd|uhd|stream(?:\\s*\\d+)?|server\\s*\\d+|feed\\s*\\d+|backup|replay|highlights?|eng(?:lish)?|hin(?:di)?|urdu|bangla|bengali|tam(?:il)?|tel(?:ugu)?|ara(?:bic)?|spa(?:nish)?|por(?:tuguese)?|fra(?:nch)?|dual(?:\\s*audio)?|multi(?:\\s*audio)?|match|coverage|watch(?:\\s*live)?)\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val liveShortCodePrefixRegex = Regex("^[a-z]{2,3}$", RegexOption.IGNORE_CASE)
    private val nonAlphaNumSpaceRegex = Regex("[^a-z0-9\\s]")
    private val teamNoiseWordsRegex = Regex("\\b(fc|sc|cf|afc|club|united|city|xi|women|w)\\b")
    private val multiSpaceRegex = Regex("\\s+")
    private val extraSportsNameHintRegex = Regex(
        "\\b(cricket|t20|t10|odi|ipl|bbl|wbbl|psl|cpl|ilt20|sa20|bpl|lpl|mlc|fancode|willow|premier league|champions league|la liga|serie a|bundesliga|ligue 1|ufc|wwe|aew|nba|nfl|women\\s+vs|strikers|hurricanes|scorchers|sixers|knight riders|super kings|titans|challengers|warriors)\\b",
        RegexOption.IGNORE_CASE
    )

    private fun isMatchTitledChannel(name: String): Boolean {
        val cleaned = cleanStremioLiveTitle(name).replace(liveLangPrefixRegex, "")
        if (liveNonMatchNoiseRegex.containsMatchIn(cleaned)) return false
        return liveVsSplitRegex.containsMatchIn(cleaned)
    }

    private fun extractTeamPair(rawTitle: String): Pair<String, String>? {
        var s = cleanStremioLiveTitle(rawTitle)
        s = s.replace(liveLangPrefixRegex, "")
        s = s.replace(liveQualityBracketRegex, "").trim()
        if (liveNonMatchNoiseRegex.containsMatchIn(s)) return null
        val parts = s.split(liveVsSplitRegex, limit = 2)
        if (parts.size != 2) return null
        var left = parts[0].trim()
        var right = parts[1].trim()
        // Strip only known broadcaster prefixes (preserve legitimate names like "India - A", "PSG - U19", "Al-Hilal - FC")
        repeat(2) {
            left = left.replace(liveBroadcasterPrefixRegex, "").trim()
        }
        // Strip only trailing quality/language/feed labels rather than truncating on " - "
        repeat(3) {
            val next = right.replace(liveTrailingSuffixRegex, "").trim()
            if (next == right) return@repeat
            right = next
        }
        left = left.trim(' ', '-', '|', ':', '•', '*', '–', '—')
        right = right.trim(' ', '-', '|', ':', '•', '*', '–', '—')
        if (left.length < 2 || right.length < 2) return null
        if (liveShortCodePrefixRegex.matches(left) && rawTitle.contains(":")) return null
        return left to right
    }

    private val teamAliasMap = mapOf(
        "ind" to "india",
        "pak" to "pakistan",
        "aus" to "australia",
        "eng" to "england",
        "nz" to "new zealand",
        "sa" to "south africa",
        "rsa" to "south africa",
        "sl" to "sri lanka",
        "ban" to "bangladesh",
        "bd" to "bangladesh",
        "afg" to "afghanistan",
        "wi" to "west indies",
        "ire" to "ireland",
        "zim" to "zimbabwe",
        "nep" to "nepal",
        "mdv" to "maldives",
        "bhu" to "bhutan",
        "uae" to "united arab emirates",
        "usa" to "united states",
        "ned" to "netherlands",
        "sco" to "scotland",
        "nam" to "namibia",
        "oma" to "oman",
        "oman" to "oman",
        "man utd" to "manchester united",
        "man united" to "manchester united",
        "man city" to "manchester city",
        "barca" to "barcelona",
        "psg" to "paris saint germain",
        "spurs" to "tottenham",
        "tottenham hotspur" to "tottenham",
        "bayern" to "bayern munich",
        "inter" to "inter milan",
        "atleti" to "atletico madrid"
    )

    private fun normalizeTeamCanonical(raw: String): String {
        val rawSpace = raw.lowercase()
            .replace(nonAlphaNumSpaceRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
        val cleaned = rawSpace
            .replace(teamNoiseWordsRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
        return teamAliasMap[rawSpace] ?: teamAliasMap[cleaned] ?: cleaned.ifBlank { rawSpace }
    }

    private fun singleTeamMatches(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val na = normalizeTeamCanonical(a)
        val nb = normalizeTeamCanonical(b)
        if (na == nb) return true
        val tokA = na.split(" ").filter { it.length >= 3 }.toSet()
        val tokB = nb.split(" ").filter { it.length >= 3 }.toSet()
        if (tokA.isEmpty() || tokB.isEmpty()) return na == nb
        val overlap = tokA.intersect(tokB)
        return overlap.isNotEmpty() && overlap.size == minOf(tokA.size, tokB.size)
    }

    private fun teamsMatch(a1: String, a2: String, b1: String, b2: String): Boolean {
        if (a1.isBlank() || a2.isBlank() || b1.isBlank() || b2.isBlank()) return false
        return (singleTeamMatches(a1, b1) && singleTeamMatches(a2, b2)) ||
            (singleTeamMatches(a1, b2) && singleTeamMatches(a2, b1))
    }

    private fun canonicalPairKey(tA: String, tB: String): String {
        val k1 = normalizeTeamCanonical(tA).replace(" ", "")
        val k2 = normalizeTeamCanonical(tB).replace(" ", "")
        return if (k1 <= k2) "$k1-vs-$k2" else "$k2-vs-$k1"
    }

    private val nonSportsMatchExcludeRegex = Regex(
        "\\b(movie|movies|cinema|film|films|music|musics|kids|cartoon|pluto|distro|samsung|tubi|bigboss|discovery|infotainment|docu|entertainment|drama|comedy|news|series|episode|season|world tv|ayna|bangla|india\\b|india 2|india tv|pakistan|united states|uk\\b|spain|vzy|zee5|jio\\s*tv|tataplay|voot|toffee|akash|pishow|sun\\s*nxt|sun\\s*direct|watcho|dangal|dish\\s*tv|free\\s*tv|waves\\s*ott|sofast)\\b",
        RegexOption.IGNORE_CASE
    )
    private val explicitSportsGenreOrTitleRegex = Regex(
        "\\b(fancode|crichd|sonyliv|sony\\s*liv|tapmad|prime live|prime video sports|sky sports|free sports|tnt sports|bt sport|bein|willow|cric|cricket|t20|t10|odi|ipl|bbl|wbbl|psl|cpl|ilt20|sa20|bpl|lpl|mlc|icc|world sport|sports?|football|soccer|premier league|epl|champions league|ucl|europa|la liga|laliga|serie a|bundesliga|ligue 1|mls|ufc|wwe|aew|mma|boxing|f1|formula|motogp|nba|nfl|nhl|mlb)\\b",
        RegexOption.IGNORE_CASE
    )

    private fun isEligibleSportsMatchChannel(ch: LiveChannel): Boolean {
        val groupAndPlaylist = "${ch.playlistName} ${ch.group}"
        val full = "$groupAndPlaylist ${ch.name}"
        if (isHighlightOrPromo(full)) return false
        if (nonSportsMatchExcludeRegex.containsMatchIn(groupAndPlaylist)) return false
        return explicitSportsGenreOrTitleRegex.containsMatchIn(groupAndPlaylist) ||
            extraSportsNameHintRegex.containsMatchIn(ch.name)
    }

    /**
     * Discovers additional live backup channels for the same match across cached merged events
     * (FanCode primary/backup, PlayFy, ICC TV, SonyLIV, Tapmad) and cached CricFy/IPTV channels.
     * Prioritizes distinct upstream hosts/sources so a single CDN 403 does not kill the whole match.
     */
    fun findLiveFallbackChannelsForEvent(
        title: String,
        teamA: String,
        teamB: String,
        category: String = "",
        excludeUrls: Set<String> = emptySet(),
        memoryOnly: Boolean = false
    ): List<LiveChannel> {
        val cleanTitle = cleanStremioLiveTitle(title).ifBlank { title.trim() }
        val pair = if (teamA.isNotBlank() && teamB.isNotBlank()) {
            teamA.trim() to teamB.trim()
        } else {
            extractTeamPair(cleanTitle) ?: extractTeamPair(title)
        }
        val targetNormA = pair?.first?.let { normalizeTeamCanonical(it) }.orEmpty()
        val targetNormB = pair?.second?.let { normalizeTeamCanonical(it) }.orEmpty()
        val targetPairKey = if (targetNormA.isNotBlank() && targetNormB.isNotBlank()) {
            canonicalPairKey(targetNormA, targetNormB)
        } else {
            ""
        }
        val targetTitleKey = cleanLiveChannelMirrorKey(cleanTitle)

        val excludedNorms = excludeUrls.mapTo(HashSet()) { it.trim().substringBefore('|').substringBefore('#').lowercase() }
        val seenNorms = HashSet<String>(excludedNorms)
        val candidates = ArrayList<LiveChannel>()

        fun matchesSameEvent(otherTitle: String, oTeamA: String, oTeamB: String): Boolean {
            if (targetNormA.isNotBlank() && targetNormB.isNotBlank()) {
                val otherPair = if (oTeamA.isNotBlank() && oTeamB.isNotBlank()) {
                    oTeamA to oTeamB
                } else {
                    extractTeamPair(otherTitle)
                }
                if (otherPair != null) {
                    val targetPair = pair
                    if (targetPair != null && teamsMatch(targetPair.first, targetPair.second, otherPair.first, otherPair.second)) return true
                    val otherPairKey = canonicalPairKey(otherPair.first, otherPair.second)
                    if (otherPairKey == targetPairKey) return true
                }
                val normOther = normalizeTeamCanonical(otherTitle)
                if (normOther.contains(targetNormA) && normOther.contains(targetNormB)) return true
            }
            if (targetTitleKey.length >= 8) {
                val otherKey = cleanLiveChannelMirrorKey(cleanStremioLiveTitle(otherTitle))
                if (otherKey.isNotBlank() && otherKey == targetTitleKey) return true
            }
            return false
        }

        fun collectChannel(ch: LiveChannel) {
            val cleanUrl = ch.streamUrl.trim()
            val norm = cleanUrl.substringBefore('|').substringBefore('#').lowercase()
            if (cleanUrl.isBlank() || norm.isBlank()) return
            if (isUnplayableLiveUrl(cleanUrl, ch.name, category.ifBlank { ch.group }, ch.drm, null)) return
            val hasNewPrimary = seenNorms.add(norm)
            val newFallbackCount = ch.fallbackUrls.count { fUrl ->
                val fNorm = fUrl.trim().substringBefore('|').substringBefore('#').lowercase()
                fNorm.isNotBlank() && fNorm !in seenNorms
            }
            if (hasNewPrimary || newFallbackCount > 0) {
                ch.fallbackUrls.forEach { fUrl ->
                    val fNorm = fUrl.trim().substringBefore('|').substringBefore('#').lowercase()
                    if (fNorm.isNotBlank()) seenNorms.add(fNorm)
                }
                candidates.add(ch)
            }
        }

        getCachedLiveEventsSnapshot().orEmpty().forEach { ev ->
            if (ev.status == "recent") return@forEach
            if (matchesSameEvent(ev.title, ev.teamA, ev.teamB)) {
                ev.channels.forEach { ch -> collectChannel(ch) }
            }
        }

        val liveChannelsSource = if (memoryOnly) {
            sharedLiveChannelsCache?.second.orEmpty()
        } else {
            getCachedLiveChannelsSnapshot().orEmpty()
        }
        liveChannelsSource.forEach { ch ->
            if (!isEligibleSportsMatchChannel(ch)) return@forEach
            if (matchesSameEvent(ch.name, "", "")) {
                collectChannel(ch)
            }
        }

        // Prioritize direct (non-lazy) streams and diversify away from a single FanCode CDN first
        return candidates.sortedBy { ch ->
            val isLazy = if (ch.streamUrl.startsWith("stremio-lazy://", true)) 2 else 0
            val isFanCode = if (ch.streamUrl.contains("fancode", true) || ch.streamUrl.contains("fdlive", true)) 1 else 0
            isLazy + isFanCode
        }.take(24)
    }

    suspend fun getLiveEvents(
        channels: List<LiveChannel> = emptyList(),
        forceRefresh: Boolean = false
    ): List<LiveEventItem> = coroutineScope {
        val nowMs = System.currentTimeMillis()
        val cricfyDeferred = async {
            if (!forceRefresh && !cachedMergedLiveEvents.isNullOrEmpty() && channels.isEmpty()) {
                cachedMergedLiveEvents.orEmpty()
            } else {
                fetchCricFyLiveEventsFallback(nowMs)
            }
        }
        // Always include FanCode direct HLS/DAI feeds as backup mirrors so CricFy 403/offline matches auto-failover
        val fanCodeDeferred = async {
            runCatching { fetchFanCodeBundle(nowMs) }.getOrNull()
                ?: (emptyList<LiveChannel>() to emptyList<LiveEventItem>())
        }
        val cricfyBaseEvents = cricfyDeferred.await()
        val (fanCodeChannels, fanCodeEvents) = fanCodeDeferred.await()
        mergeLiveEventsWithChannels(
            playfyEvents = cricfyBaseEvents + fanCodeEvents,
            channels = channels + fanCodeChannels,
            nowMs = nowMs
        )
    }

    private suspend fun fetchCricFyLiveEventsFallback(nowMs: Long): List<LiveEventItem> = coroutineScope {
        val cricfyBase = "https://cricfy-stremio-addon.vercel.app"
        val genres = listOf("FANCODE IND", "SONYLIV", "ICC TV", "PRIME LIVE", "TAPMAD LIVE", "SKY SPORTS", "FREE SPORTS", "CRICHD", "SONY BD", "JIOHOTSTAR", "TOFFEE BD")
        genres.map { genre ->
            async {
                val enc = encode(genre).replace("+", "%20")
                val catUrl = "$cricfyBase/catalog/tv/cricfy_catalog/genre=$enc.json"
                val body = getText(catUrl, 5) ?: return@async emptyList<LiveEventItem>()
                runCatching {
                    val metas = JSONObject(body).optJSONArray("metas") ?: return@runCatching emptyList<LiveEventItem>()
                    val parsedChannels = parseStremioLiveMetas(metas, cricfyBase, genre)
                    parsedChannels.take(15).mapNotNull { ch ->
                        val cleanTitle = ch.name.trim()
                        if (cleanTitle.length < 3 || isHighlightOrPromo(cleanTitle)) return@mapNotNull null
                        val teamPair = extractTeamPair(cleanTitle)
                        val tA = teamPair?.first.orEmpty()
                        val tB = teamPair?.second.orEmpty()
                        LiveEventItem(
                            id = "cricfy-ev-${genre.lowercase().replace(" ", "-")}-${ch.id.hashCode()}",
                            title = cleanTitle,
                            category = detectSportCategory("$cleanTitle $genre"),
                            imageUrl = ch.logo,
                            teamA = tA,
                            teamB = tB,
                            teamAFlag = resolveCountryFlagUrl(tA),
                            teamBFlag = resolveCountryFlagUrl(tB),
                            statusText = "LIVE",
                            status = "live",
                            matchType = genre,
                            startTimeMs = nowMs,
                            endTimeMs = null,
                            channelId = ch.id,
                            streamUrl = ch.streamUrl,
                            league = genre,
                            isLive = true,
                            channels = listOf(ch),
                            hasDedicatedStream = true
                        )
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }

    private suspend fun fetchPlayFyBaseEvents(nowMs: Long): List<LiveEventItem> {
        // Zero-backend direct PlayFy events fetch & AES-128-CBC decryption first
        val directEvents = fetchPlayFyDirectEvents(nowMs)
        if (directEvents.isNotEmpty()) {
            sharedPlayFyEventsCache = System.currentTimeMillis() to directEvents
            return directEvents
        }

        // Fallback: server /api/playfy/events (only when NOT in zero-backend mode)
        if (prefs.isZeroBackendMode()) return emptyList()
        val body = getText("${baseUrl()}/api/playfy/events", 10)
        if (!body.isNullOrBlank()) {
            val parsed = parsePlayFyEventsJson(body, nowMs)
            if (parsed.isNotEmpty()) {
                prefs.writeCacheFile("playfy_events_raw.json", body)
                sharedPlayFyEventsCache = System.currentTimeMillis() to parsed
                return parsed
            }
        }
        val cachedDisk = prefs.readCacheFile("playfy_events_raw.json")
        if (!cachedDisk.isNullOrBlank()) {
            val diskParsed = parsePlayFyEventsJson(cachedDisk, nowMs)
            if (diskParsed.isNotEmpty()) {
                sharedPlayFyEventsCache = System.currentTimeMillis() to diskParsed
                return diskParsed
            }
        }
        return emptyList()
    }

    private fun parsePlayFyEventsJson(body: String, nowMs: Long): List<LiveEventItem> {
        val parsed = try {
            val json = JSONObject(body)
            val arr = json.optJSONArray("events") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    if (e.optString("publish", "1") != "1") continue
                    val info = e.optJSONObject("eventInfo")
                    val id = e.optString("id").trim()
                    val rawTitle = e.optString("title").ifBlank { info?.optString("eventName") ?: "Live Match" }.trim()
                    val cat = e.optString("cat").ifBlank {
                        e.optString("category").ifBlank {
                            info?.optString("eventName").orEmpty().ifBlank { detectSportCategory(rawTitle) }
                        }
                    }
                    if (isHighlightOrPromo("$rawTitle $cat ${info?.optString("eventName").orEmpty()}")) continue

                    val rawStartMs = parseIsoUtcMs(info?.optString("startTime"))
                        ?: parseIsoUtcMs(e.optString("startTime"))
                    val startMs = rawStartMs ?: 0L
                    val rawEndMs = parseIsoUtcMs(info?.optString("endTime"))
                        ?: parseIsoUtcMs(e.optString("endTime"))
                    val endMs = if (rawEndMs != null && (rawStartMs == null || rawEndMs > rawStartMs)) rawEndMs else null

                    val hasActiveStreams = e.optBoolean("hasActiveStreams", true)
                    val isPlaceholderOnly = e.optBoolean("isPlaceholderOnly", false)
                    val isFutureScheduled = rawStartMs != null && rawStartMs > nowMs + 60_000L
                    val isNoStream = !hasActiveStreams || isPlaceholderOnly

                    if (isNoStream && !isFutureScheduled) continue

                    val matchTypeRaw = cat.ifBlank { detectSportCategory(rawTitle) }
                    val bannerImg = cleanLiveLogoUrl(
                        info?.optString("eventBanner")?.ifBlank { e.optString("image") } ?: e.optString("image")
                    )

                    var teamA = info?.optString("teamA")?.trim().orEmpty()
                    var teamB = info?.optString("teamB")?.trim().orEmpty()
                    if (teamA.isBlank() || teamB.isBlank()) {
                        extractTeamPair(rawTitle)?.let { (a, b) ->
                            if (teamA.isBlank()) teamA = a
                            if (teamB.isBlank()) teamB = b
                        }
                    }
                    if (teamA.isNotBlank() && teamA.equals(teamB, ignoreCase = true)) {
                        teamA = ""
                        teamB = ""
                    }
                    val (flagA, flagB) = normalizeDistinctTeamFlags(
                        flagA = cleanLiveLogoUrl(info?.optString("teamAFlag")) ?: resolveCountryFlagUrl(teamA),
                        flagB = cleanLiveLogoUrl(info?.optString("teamBFlag")) ?: resolveCountryFlagUrl(teamB),
                        banner = bannerImg
                    )

                    val inlineChannels = mutableListOf<LiveChannel>()
                    e.optJSONArray("servers")?.let { srvArr ->
                        for (sIdx in 0 until srvArr.length()) {
                            val srv = srvArr.optJSONObject(sIdx) ?: continue
                            val rawUrl = srv.optString("url").trim()
                            val srvName = srv.optString("name").ifBlank { srv.optString("title") }.ifBlank { "Stream ${sIdx + 1}" }
                            val srvLangRaw = srv.optString("language")
                                .ifBlank { srv.optString("lang") }
                                .ifBlank { srv.optString("audio") }
                                .ifBlank { srv.optString("audioLanguage") }
                            val srvLang = detectLiveFeedLanguage(srvLangRaw, srvName, srv.optString("description"), rawTitle, cat)
                            val drmCfg = parseLiveDrmConfig(srv, rawUrl)
                            if (isUnplayableLiveUrl(rawUrl, "$rawTitle $srvName", cat, drmCfg, srv)) continue
                            val baseHdrs = parseBehaviorHeaders(srv, rawUrl)
                            val hdrs = if (srvName.isNotBlank() && !baseHdrs.containsKey("X-Server-Name")) {
                                baseHdrs + ("X-Server-Name" to srvName)
                            } else baseHdrs
                            val remux = isRemuxNeededForLive(rawUrl, srv, drmCfg)
                            val variants = buildLiveFeedVariants(rawUrl, hdrs, remux, drmCfg)
                            if (variants.isNotEmpty()) {
                                val firstVar = variants.first()
                                val rest = variants.drop(1)
                                inlineChannels.add(
                                    LiveChannel(
                                        id = "ev-$id-$sIdx",
                                        name = srvName,
                                        group = cat,
                                        logo = bannerImg ?: flagA,
                                        streamUrl = firstVar.url,
                                        headers = firstVar.headers,
                                        playlistName = srv.optString("provider").ifBlank { srv.optString("source") }.ifBlank { "PlayFy Event" },
                                        fallbackUrls = rest.map { it.url },
                                        format = firstVar.format,
                                        drm = firstVar.drm,
                                        fallbackHeaders = rest.map { it.headers },
                                        fallbackFormats = rest.map { it.format },
                                        fallbackDrms = rest.map { it.drm },
                                        language = srvLang
                                    )
                                )
                            }
                        }
                    }

                    val rawStatusHint = e.optString("status").ifBlank { info?.optString("status").orEmpty() }.trim()
                    val resolvedCat = detectSportCategory("$rawTitle $cat")
                    val derivedStatus = resolveEffectiveLiveStatus(
                        rawStatus = rawStatusHint,
                        statusText = rawStatusHint,
                        title = rawTitle,
                        category = resolvedCat,
                        matchType = matchTypeRaw,
                        startTimeMs = startMs,
                        endTimeMs = endMs,
                        hasPlayableStreams = hasActiveStreams && (inlineChannels.isNotEmpty() || id.isNotBlank()),
                        nowMs = nowMs
                    )

                    if (!hasActiveStreams && inlineChannels.isEmpty() && derivedStatus == "live") {
                        continue
                    }

                    add(
                        LiveEventItem(
                            id = if (id.isNotBlank()) "playfy-$id" else "playfy-ev-$i",
                            title = rawTitle,
                            category = resolvedCat,
                            imageUrl = bannerImg,
                            teamA = teamA,
                            teamB = teamB,
                            teamAFlag = flagA,
                            teamBFlag = flagB,
                            statusText = when (derivedStatus) {
                                "live" -> "LIVE"
                                "recent" -> "ENDED"
                                else -> "UPCOMING"
                            },
                            status = derivedStatus,
                            matchType = matchTypeRaw.uppercase().takeIf { it.length <= 20 } ?: cat,
                            startTimeMs = startMs,
                            endTimeMs = endMs,
                            channelId = if (id.isNotBlank() && !isNoStream) "event:$id" else inlineChannels.firstOrNull()?.id,
                            streamUrl = inlineChannels.firstOrNull()?.streamUrl,
                            league = info?.optString("eventName").orEmpty().ifBlank { cat },
                            isLive = derivedStatus == "live",
                            channels = inlineChannels,
                            hasDedicatedStream = inlineChannels.isNotEmpty() || (!isNoStream && id.isNotBlank())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
        return parsed
    }

    fun mergeLiveEventsWithChannels(
        playfyEvents: List<LiveEventItem>,
        channels: List<LiveChannel>,
        nowMs: Long = System.currentTimeMillis()
    ): List<LiveEventItem> {
        val matchGroups = linkedMapOf<String, MutableList<Triple<LiveChannel, String, String>>>()
        for (ch in channels) {
            if (!isEligibleSportsMatchChannel(ch)) continue
            val pair = extractTeamPair(ch.name) ?: continue
            if (pair.first.equals(pair.second, ignoreCase = true)) continue
            val key = canonicalPairKey(pair.first, pair.second)
            matchGroups.getOrPut(key) { mutableListOf() }.add(Triple(ch, pair.first, pair.second))
        }

        val matchChannelsFromCatalog = matchGroups.entries.map { (pairKey, entries) ->
            val firstEntry = entries.first()
            val primaryCh = firstEntry.first
            val tA = firstEntry.second
            val tB = firstEntry.third
            val cleanedTitle = "$tA vs $tB"
            val sportCat = detectSportCategory("${primaryCh.name} ${primaryCh.group} ${primaryCh.playlistName}")
            val groupChannels = entries.map { it.first }.distinctBy { "${it.id}|${it.streamUrl}" }
            val matchPoster = cleanLiveLogoUrl(primaryCh.logo)
            val (fA, fB) = normalizeDistinctTeamFlags(
                flagA = resolveCountryFlagUrl(tA),
                flagB = resolveCountryFlagUrl(tB),
                banner = matchPoster
            )
            val playableFirst = groupChannels.firstOrNull { !it.streamUrl.startsWith("stremio-lazy://", true) }
                ?: groupChannels.first()
            LiveEventItem(
                id = "ch-match-$pairKey",
                title = cleanedTitle,
                category = sportCat,
                imageUrl = cleanLiveLogoUrl(primaryCh.logo),
                teamA = tA,
                teamB = tB,
                teamAFlag = fA,
                teamBFlag = fB,
                statusText = "LIVE",
                status = "live",
                matchType = if (primaryCh.group.isNotBlank() && !primaryCh.group.equals("CricFy Sports", true)) primaryCh.group else sportCat,
                startTimeMs = nowMs - (35L * 60_000L),
                channelId = playableFirst.id,
                streamUrl = playableFirst.streamUrl,
                league = primaryCh.playlistName,
                isLive = true,
                channels = groupChannels,
                hasDedicatedStream = true
            )
        }

        val normCache = HashMap<String, String>(256)
        val tokenCache = HashMap<String, Set<String>>(256)
        fun cachedNorm(raw: String): String = normCache.getOrPut(raw) { normalizeTeamCanonical(raw) }
        fun cachedTokens(norm: String): Set<String> = tokenCache.getOrPut(norm) {
            norm.split(' ').filter { it.length >= 3 }.toSet()
        }
        fun fastSingleMatch(na: String, nb: String): Boolean {
            if (na.isBlank() || nb.isBlank()) return false
            if (na == nb) return true
            val tokA = cachedTokens(na)
            val tokB = cachedTokens(nb)
            if (tokA.isEmpty() || tokB.isEmpty()) return false
            val minSize = minOf(tokA.size, tokB.size)
            var overlap = 0
            val smaller = if (tokA.size <= tokB.size) tokA else tokB
            val larger = if (tokA.size <= tokB.size) tokB else tokA
            for (t in smaller) {
                if (t in larger) overlap++
            }
            return overlap > 0 && overlap == minSize
        }
        fun preferFullerName(cur: String, incoming: String): String {
            val c = cur.trim()
            val inc = incoming.trim()
            if (c.isBlank()) return inc
            if (inc.isBlank()) return c
            // Prefer fuller team name over short abbreviations (e.g. "India" over "IND")
            return if (inc.length > c.length && inc.length <= 48 && !liveQualityBracketRegex.containsMatchIn(inc)) inc else c
        }

        val mergedEvents = ArrayList<LiveEventItem>(playfyEvents.size + matchChannelsFromCatalog.size)
        val idToIdx = HashMap<String, Int>(playfyEvents.size + matchChannelsFromCatalog.size)
        val pairKeyToIdx = HashMap<String, Int>(playfyEvents.size + matchChannelsFromCatalog.size)
        val titleKeyToIdx = HashMap<String, Int>(playfyEvents.size + matchChannelsFromCatalog.size)
        val mergedNormPairs = ArrayList<Pair<String, String>>(playfyEvents.size + matchChannelsFromCatalog.size)

        for (ev in (playfyEvents + matchChannelsFromCatalog)) {
            val evHasTeams = ev.teamA.isNotBlank() && ev.teamB.isNotBlank()
            val nA = if (evHasTeams) cachedNorm(ev.teamA) else ""
            val nB = if (evHasTeams) cachedNorm(ev.teamB) else ""
            val pKey = if (evHasTeams) {
                val k1 = nA.replace(" ", "")
                val k2 = nB.replace(" ", "")
                if (k1 <= k2) "$k1|$k2" else "$k2|$k1"
            } else ""
            val tKey = ev.title.trim().lowercase()

            var existingIdx = idToIdx[ev.id]
                ?: (if (pKey.isNotEmpty()) pairKeyToIdx[pKey] else null)
                ?: (if (!evHasTeams && tKey.isNotEmpty()) titleKeyToIdx[tKey] else null)
                ?: -1

            if (existingIdx < 0 && evHasTeams) {
                for (i in mergedEvents.indices) {
                    val (cA, cB) = mergedNormPairs[i]
                    if (cA.isEmpty() || cB.isEmpty()) continue
                    if ((fastSingleMatch(cA, nA) && fastSingleMatch(cB, nB)) ||
                        (fastSingleMatch(cA, nB) && fastSingleMatch(cB, nA))
                    ) {
                        existingIdx = i
                        break
                    }
                }
            }

            if (existingIdx >= 0) {
                val cur = mergedEvents[existingIdx]
                val combinedCh = (cur.channels + ev.channels).distinctBy { "${it.id}|${it.streamUrl}" }
                val curPair = mergedNormPairs[existingIdx]
                val sameOrder = !evHasTeams || curPair.first.isEmpty() ||
                    (fastSingleMatch(curPair.first, nA) && fastSingleMatch(curPair.second, nB))
                val bestTeamA = if (sameOrder) preferFullerName(cur.teamA, ev.teamA) else preferFullerName(cur.teamA, ev.teamB)
                val bestTeamB = if (sameOrder) preferFullerName(cur.teamB, ev.teamB) else preferFullerName(cur.teamB, ev.teamA)
                val bestTitle = if (bestTeamA.isNotBlank() && bestTeamB.isNotBlank() &&
                    (bestTeamA != cur.teamA || bestTeamB != cur.teamB)
                ) {
                    "$bestTeamA vs $bestTeamB"
                } else if (ev.title.length > cur.title.length && ev.title.length <= 96 && !liveQualityBracketRegex.containsMatchIn(ev.title)) {
                    ev.title
                } else {
                    cur.title
                }
                val bestLeague = if (cur.league.isBlank() || (cur.league.equals(cur.category, true) && ev.league.isNotBlank() && !ev.league.equals(ev.category, true))) {
                    ev.league
                } else cur.league
                val effectiveCurStatus = resolveEffectiveLiveStatus(cur, nowMs)
                val effectiveEvStatus = resolveEffectiveLiveStatus(ev, nowMs)
                // Never let a generic channel-catalog item resurrect an already-ended event as LIVE
                val finalStatus = when {
                    effectiveCurStatus == "recent" && ev.id.startsWith("ch-match-") -> "recent"
                    effectiveEvStatus == "recent" && cur.id.startsWith("ch-match-") -> "recent"
                    effectiveCurStatus == "recent" || effectiveEvStatus == "recent" ->
                        if (effectiveCurStatus == "recent" && effectiveEvStatus == "recent") "recent"
                        else if (cur.id.startsWith("ch-match-")) effectiveEvStatus
                        else effectiveCurStatus
                    else -> effectiveCurStatus
                }
                val mergedPoster = cur.imageUrl ?: ev.imageUrl
                val (mergedFlagA, mergedFlagB) = normalizeDistinctTeamFlags(
                    flagA = cur.teamAFlag ?: ev.teamAFlag,
                    flagB = cur.teamBFlag ?: ev.teamBFlag,
                    banner = mergedPoster
                )
                mergedEvents[existingIdx] = cur.copy(
                    title = bestTitle,
                    teamA = bestTeamA,
                    teamB = bestTeamB,
                    league = bestLeague,
                    status = finalStatus,
                    statusText = when (finalStatus) {
                        "live" -> "LIVE"
                        "recent" -> if (cur.statusText.isNotBlank() && !cur.statusText.equals("LIVE", true)) cur.statusText else "ENDED"
                        else -> cur.statusText.ifBlank { "UPCOMING" }
                    },
                    isLive = finalStatus == "live",
                    channels = combinedCh,
                    channelId = cur.channelId ?: ev.channelId,
                    streamUrl = cur.streamUrl ?: ev.streamUrl,
                    teamAFlag = mergedFlagA,
                    teamBFlag = mergedFlagB,
                    imageUrl = mergedPoster,
                    hasDedicatedStream = cur.hasDedicatedStream || ev.hasDedicatedStream
                )
            } else {
                val effStatus = resolveEffectiveLiveStatus(ev, nowMs)
                val normalizedEv = if (effStatus != ev.status || (effStatus != "live" && ev.isLive)) {
                    ev.copy(
                        status = effStatus,
                        statusText = when (effStatus) {
                            "live" -> "LIVE"
                            "recent" -> if (ev.statusText.isNotBlank() && !ev.statusText.equals("LIVE", true)) ev.statusText else "ENDED"
                            else -> ev.statusText.ifBlank { "UPCOMING" }
                        },
                        isLive = effStatus == "live"
                    )
                } else ev
                val newIdx = mergedEvents.size
                mergedEvents.add(normalizedEv)
                mergedNormPairs.add(nA to nB)
                idToIdx[normalizedEv.id] = newIdx
                if (pKey.isNotEmpty()) pairKeyToIdx.putIfAbsent(pKey, newIdx)
                if (tKey.isNotEmpty()) titleKeyToIdx.putIfAbsent(tKey, newIdx)
            }
        }

        val sorted = mergedEvents.sortedWith(
            compareBy<LiveEventItem>(
                {
                    when (it.status) {
                        "live" -> 0
                        "upcoming" -> 1
                        else -> 2
                    }
                },
                { if (it.hasDedicatedStream) 0 else 1 },
                { if (it.channels.isNotEmpty() || !it.channelId.isNullOrBlank() || !it.streamUrl.isNullOrBlank()) 0 else 1 },
                { if (it.startTimeMs > 0L) it.startTimeMs else Long.MAX_VALUE }
            )
        )
        if (sorted.isNotEmpty()) {
            cachedMergedLiveEvents = sorted
        }
        return sorted
    }

    private fun decodeCricfyMetaParts(stremioId: String): Pair<String, String>? {
        if (!stremioId.startsWith("cricfy_", ignoreCase = true)) return null
        val rest = stremioId.removePrefix("cricfy_")
        val sepIdx = rest.indexOf('_')
        if (sepIdx <= 0) return null
        val b64M3u = rest.substring(0, sepIdx)
        val b64Name = rest.substring(sepIdx + 1)
        fun decodeB64Flexible(raw: String): String? {
            if (raw.isBlank()) return ""
            return runCatching {
                val padded = when (raw.length % 4) {
                    2 -> "$raw=="
                    3 -> "$raw="
                    else -> raw
                }
                String(Base64.decode(padded, Base64.DEFAULT), Charsets.UTF_8)
            }.getOrNull() ?: runCatching {
                String(Base64.decode(raw, Base64.URL_SAFE or Base64.NO_PADDING), Charsets.UTF_8)
            }.getOrNull()
        }
        val m3uUrl = decodeB64Flexible(b64M3u)?.trim().orEmpty()
        if (!m3uUrl.startsWith("http", true)) return null
        val chanName = decodeB64Flexible(b64Name)?.trim().orEmpty()
        return m3uUrl to chanName
    }

    suspend fun resolveLiveStreams(metaId: String): List<LiveChannel> = coroutineScope {
        if (metaId.startsWith("stremio-lazy://yt|", ignoreCase = true)) {
            val rawPayload = metaId.removePrefix("stremio-lazy://yt|").trim()
            val videoId = rawPayload.substringBefore('&').substringBefore('?').trim()
            val prefQuality = Regex("(?:^|[?&])q=([^&]+)").find(rawPayload)?.groupValues?.getOrNull(1).orEmpty().ifBlank { "1080p" }
            val resolved = YouTubePlayerExtractor.resolveDirectVideo(videoId, prefQuality) ?: return@coroutineScope emptyList()
            val fmt = if (resolved.mimeType.contains("mpegurl", true) || resolved.url.contains("hls_playlist", true) || resolved.url.contains(".m3u8", true)) "hls" else "mp4"
            return@coroutineScope listOf(
                LiveChannel(
                    id = metaId,
                    name = "YouTube Video",
                    group = "YouTube",
                    streamUrl = resolved.url,
                    headers = resolved.headers,
                    playlistName = "YouTube",
                    format = fmt
                )
            )
        }
        if (metaId.startsWith("stremio-lazy://", ignoreCase = true)) {
            val payload = metaId.removePrefix("stremio-lazy://")
            val pipeIdx = payload.indexOf('|')
            if (pipeIdx <= 0) return@coroutineScope emptyList()
            val encodedBase = payload.substring(0, pipeIdx)
            val stremioId = payload.substring(pipeIdx + 1)
            val addonBase = try {
                String(Base64.decode(encodedBase, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
                    .trimEnd('/')
            } catch (_: Exception) {
                return@coroutineScope emptyList()
            }
            val encodedId = encode(stremioId).replace("+", "%20")
            val directEndpoint = "$addonBase/stream/tv/$encodedId.json"
            val cricfyDecoded = decodeCricfyMetaParts(stremioId)

            val addonDeferred = async {
                getText(directEndpoint, 8)
                    ?: getTextWithStatus(
                        directEndpoint,
                        timeoutReadSec = 6,
                        extraHeaders = mapOf("User-Agent" to PlayerPlaybackNetworking.CRICFY_M3U_USER_AGENT)
                    ).body
                    ?: getText("$addonBase/meta/tv/$encodedId.json", 6)
            }
            val directM3uDeferred = async {
                val decoded = cricfyDecoded ?: return@async emptyList<LiveChannel>()
                val m3uChannels = fetchCricfyDirectM3uChannels(decoded.first, "CricFy")
                if (m3uChannels.isEmpty()) return@async emptyList<LiveChannel>()
                val rawTarget = decoded.second
                val cleanTarget = cleanStremioLiveTitle(rawTarget)
                val targetKey = cleanLiveChannelMirrorKey(cleanTarget)
                val targetBaseKey = targetKey.replace(Regex("\\s+server\\s*\\d+\\s*$"), "").trim()
                val targetPairKey = extractTeamPair(cleanTarget)?.let { canonicalPairKey(it.first, it.second) }
                    ?: extractTeamPair(rawTarget)?.let { canonicalPairKey(it.first, it.second) }
                m3uChannels.filter { ch ->
                    val chKey = cleanLiveChannelMirrorKey(ch.name)
                    val chBaseKey = chKey.replace(Regex("\\s+server\\s*\\d+\\s*$"), "").trim()
                    if (ch.name.equals(rawTarget, ignoreCase = true) ||
                        ch.name.equals(cleanTarget, ignoreCase = true) ||
                        (targetKey.isNotBlank() && chKey == targetKey) ||
                        (targetBaseKey.length >= 6 && chBaseKey == targetBaseKey)
                    ) {
                        true
                    } else if (!targetPairKey.isNullOrBlank()) {
                        val chPairKey = extractTeamPair(ch.name)?.let { canonicalPairKey(it.first, it.second) }
                        chPairKey == targetPairKey
                    } else {
                        false
                    }
                }
            }

            val body = addonDeferred.await()
            val directMatches = directM3uDeferred.await()

            val addonParsed = if (!body.isNullOrBlank()) {
                try {
                    val root = JSONObject(body)
                    val streams = root.optJSONArray("streams")
                        ?: root.optJSONObject("meta")?.optJSONArray("streams")
                    if (streams != null) {
                        buildList {
                            for (i in 0 until streams.length()) {
                                val st = streams.optJSONObject(i) ?: continue
                                val rawUrl = st.optString("url").trim()
                                val stName = st.optString("title").ifBlank { st.optString("name") }.ifBlank { "Server ${i + 1}" }
                                val stLangRaw = st.optString("language")
                                    .ifBlank { st.optString("lang") }
                                    .ifBlank { st.optString("audioLanguage") }
                                val stLang = detectLiveFeedLanguage(stLangRaw, stName, st.optString("name"), st.optString("description"))
                                val drmCfg = parseLiveDrmConfig(st, rawUrl)
                                if (isUnplayableLiveUrl(rawUrl, stName, "", drmCfg, st)) continue
                                val hdrs = parseBehaviorHeaders(st, rawUrl)
                                val remux = isRemuxNeededForLive(rawUrl, st, drmCfg)
                                val variants = buildLiveFeedVariants(rawUrl, hdrs, remux, drmCfg)
                                if (variants.isNotEmpty()) {
                                    val firstVar = variants.first()
                                    val rest = variants.drop(1)
                                    add(
                                        LiveChannel(
                                            id = "$metaId-$i",
                                            name = cleanStremioLiveTitle(stName),
                                            group = st.optString("name").ifBlank { "Live Feed" },
                                            streamUrl = firstVar.url,
                                            headers = firstVar.headers,
                                            playlistName = st.optString("name").ifBlank { "CricFy" },
                                            fallbackUrls = rest.map { it.url },
                                            format = firstVar.format,
                                            drm = firstVar.drm,
                                            fallbackHeaders = rest.map { it.headers },
                                            fallbackFormats = rest.map { it.format },
                                            fallbackDrms = rest.map { it.drm },
                                            language = stLang
                                        )
                                    )
                                }
                            }
                        }
                    } else emptyList()
                } catch (_: Exception) {
                    emptyList()
                }
            } else emptyList()

            // Prefer untruncated direct M3U feeds when they provide ClearKey DRM or fuller headers over truncated Vercel streams
            val merged = buildList {
                val seenStreamUrls = hashSetOf<String>()
                fun normUrl(u: String): String = u.trim().substringBefore('|').lowercase()
                directMatches.forEach { d ->
                    if (seenStreamUrls.add(normUrl(d.streamUrl))) add(d)
                }
                addonParsed.forEach { a ->
                    val alreadyCovered = !seenStreamUrls.add(normUrl(a.streamUrl))
                    if (!alreadyCovered) {
                        // Drop broken Vercel DASH copy that lost its ClearKey licenseUrl when direct M3U matched
                        val lostDrm = directMatches.any { it.drm != null } && a.drm == null && a.format.equals("dash", true)
                        if (!lostDrm) add(a)
                    }
                }
            }
            return@coroutineScope merged.sortedBy { ch ->
                val u = ch.streamUrl.lowercase()
                when {
                    u.startsWith("https://") && u.contains(".m3u8") -> 0
                    u.startsWith("https://") && u.contains(".mpd") -> 1
                    u.startsWith("https://") -> 2
                    Regex("^http://\\d+\\.\\d+\\.\\d+\\.\\d+").containsMatchIn(u) -> 4
                    else -> 3
                }
            }
        } else {
            // Legacy non-CricFy PlayFy event IDs are no longer used; only CricFy stremio-lazy:// streams are resolved.
            return@coroutineScope emptyList()
        }
    }

    private fun fnv1a32PlayFy(input: String, seed: Long): Long {
        var h = seed and 0xFFFFFFFFL
        for (i in input.indices) {
            h = ((h xor (input[i].code.toLong() and 0xFFL)) * 0x01000193L) and 0xFFFFFFFFL
        }
        return h
    }

    private fun derivePlayFyAesKeyIv(lora: String): Pair<ByteArray, ByteArray>? {
        if (lora.isBlank()) return null
        val key = ByteArray(16)
        var hk = fnv1a32PlayFy(PLAYFY_CRYPTO_SALT, 0x811c9dc5L)
        var stateK = 0L
        for (i in 0 until 16) {
            val saltChar = PLAYFY_CRYPTO_SALT[i % PLAYFY_CRYPTO_SALT.length].code.toLong()
            hk = (((hk.toInt() * 31).toLong() and 0xFFFFFFFFL) xor ((saltChar + stateK) and 0xFFFFFFFFL)) and 0xFFFFFFFFL
            key[i] = (lora[(hk % lora.length.toLong()).toInt()].code and 0xFF).toByte()
            stateK = (stateK + 13L) and 0xFFFFFFFFL
        }
        val iv = ByteArray(16)
        var hi = fnv1a32PlayFy(PLAYFY_CRYPTO_SALT, 0x811c832aL)
        var stateI = 0L
        var step = 0
        for (i in 0 until 16) {
            val saltChar = PLAYFY_CRYPTO_SALT[step % PLAYFY_CRYPTO_SALT.length].code.toLong()
            hi = (((hi.toInt() * 29).toLong() and 0xFFFFFFFFL) xor ((saltChar + stateI) and 0xFFFFFFFFL)) and 0xFFFFFFFFL
            iv[i] = (lora[(hi % lora.length.toLong()).toInt()].code and 0xFF).toByte()
            step += 3
            stateI = (stateI + 7L) and 0xFFFFFFFFL
        }
        return key to iv
    }

    private fun unpadPlayFyBytes(buf: ByteArray): ByteArray {
        if (buf.isEmpty()) return buf
        val pad = buf[buf.size - 1].toInt() and 0xFF
        if (pad in 1..16 && buf.size >= pad) {
            var valid = true
            for (i in (buf.size - pad) until buf.size) {
                if ((buf[i].toInt() and 0xFF) != pad) {
                    valid = false
                    break
                }
            }
            if (valid) return buf.copyOf(buf.size - pad)
        }
        var end = buf.size
        while (end > 0 && buf[end - 1].toInt() == 0) end--
        return buf.copyOf(end)
    }

    private fun decryptPlayFyJsonArray(rawText: String, lora: String): JSONArray? {
        val trimmed = rawText.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("[")) {
            return runCatching { JSONArray(trimmed) }.getOrNull()
        }
        val dataB64 = if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            obj.optString("data").trim().takeIf { it.isNotBlank() } ?: return null
        } else {
            trimmed
        }
        val cipherBytes = runCatching { Base64.decode(dataB64, Base64.DEFAULT) }.getOrNull() ?: return null
        if (cipherBytes.isEmpty() || cipherBytes.size % 16 != 0) return null
        val candidates = buildList {
            derivePlayFyAesKeyIv(lora)?.let { add(it) }
            add(PLAYFY_FALLBACK_KEY to PLAYFY_FALLBACK_IV)
        }
        for ((keyBytes, ivBytes) in candidates) {
            try {
                val cipher = Cipher.getInstance("AES/CBC/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
                val plain = String(unpadPlayFyBytes(cipher.doFinal(cipherBytes)), Charsets.UTF_8)
                    .trimStart('\uFEFF')
                    .trim()
                if (plain.startsWith("[")) {
                    return JSONArray(plain)
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private data class DirectPlayFyCategory(
        val id: String,
        val title: String,
        val imageUrl: String?,
        val catLink: String,
        val position: Int
    )

    private fun decryptPlayFyJsonPayload(rawText: String, lora: String): String? {
        val trimmed = rawText.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("[") || (trimmed.startsWith("{") && !runCatching {
                val o = JSONObject(trimmed)
                o.length() <= 2 && o.has("data")
            }.getOrDefault(false))
        ) {
            return trimmed
        }
        val dataB64 = if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            obj.optString("data").trim().takeIf { it.isNotBlank() } ?: return trimmed
        } else {
            trimmed
        }
        val cipherBytes = runCatching { Base64.decode(dataB64, Base64.DEFAULT) }.getOrNull() ?: return null
        if (cipherBytes.isEmpty() || cipherBytes.size % 16 != 0) return null
        val candidates = buildList {
            derivePlayFyAesKeyIv(lora)?.let { add(it) }
            add(PLAYFY_FALLBACK_KEY to PLAYFY_FALLBACK_IV)
        }
        for ((keyBytes, ivBytes) in candidates) {
            try {
                val cipher = Cipher.getInstance("AES/CBC/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
                val plain = String(unpadPlayFyBytes(cipher.doFinal(cipherBytes)), Charsets.UTF_8)
                    .trimStart('\uFEFF')
                    .trim()
                if (plain.startsWith("[") || plain.startsWith("{")) {
                    return plain
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private suspend fun fetchPlayFyDecryptedText(relPath: String, timeoutSec: Long = 7L): String? = withContext(Dispatchers.IO) {
        val cleanPath = if (relPath.startsWith("/")) relPath else "/$relPath"
        for (attempt in 0..1) {
            val cfg = getPlayFyDirectConfig(forceRefresh = attempt > 0)
            val bases = listOf(cfg.baseUrl, PLAYFY_DEFAULT_BASE_URL)
                .map { it.trimEnd('/') }
                .filter { it.isNotBlank() }
                .distinct()
            for (base in bases) {
                try {
                    val req = Request.Builder()
                        .url("$base$cleanPath")
                        .header("User-Agent", PLAYFY_API_UA)
                        .header("Accept", "application/json")
                        .build()
                    val decoded = clientTimeout7s.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use null
                        val body = res.body?.string().orEmpty()
                        decryptPlayFyJsonPayload(body, cfg.lora)
                    }
                    if (!decoded.isNullOrBlank()) return@withContext decoded
                } catch (_: Exception) {
                }
            }
            sharedPlayFyDirectConfig = null
        }
        null
    }

    private fun decryptPlayFyM3uContent(rawText: String): String {
        val trimmed = rawText.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("#EXTM3U") || trimmed.startsWith("#EXTINF") || trimmed.startsWith("#KODIPROP")) {
            return trimmed
        }
        if (trimmed.startsWith("<") || trimmed.startsWith("{") || Regex("^\\d{3}:").containsMatchIn(trimmed)) {
            return ""
        }
        if (trimmed.length >= 79) {
            val first3 = trimmed.take(3)
            val last3 = trimmed.takeLast(3)
            if (first3.reversed() == last3) {
                val shift = trimmed[3].digitToIntOrNull(16)
                if (shift != null) {
                    val mid = trimmed.substring(4, trimmed.length - 3)
                    val totalBytes = mid.length / 2
                    if (mid.length >= 64 && totalBytes > 32) {
                        fun getByte(bi: Int): Byte {
                            val c1 = mid[(bi * 2 + shift) % mid.length]
                            val c2 = mid[(bi * 2 + 1 + shift) % mid.length]
                            val v = ((c1.digitToIntOrNull(16) ?: 0) shl 4) or (c2.digitToIntOrNull(16) ?: 0)
                            return v.toByte()
                        }
                        val key = ByteArray(16) { getByte(it) }
                        val iv = ByteArray(16) { getByte(16 + it) }
                        val ctLen = totalBytes - 32
                        val ct = ByteArray(ctLen) { getByte(32 + it) }
                        if (ctLen > 0 && ctLen % 16 == 0) {
                            for (transform in listOf("AES/CBC/PKCS5Padding", "AES/CBC/NoPadding")) {
                                try {
                                    val cipher = Cipher.getInstance(transform)
                                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                                    val rawOut = cipher.doFinal(ct)
                                    val plainBytes = if (transform.endsWith("NoPadding")) unpadPlayFyBytes(rawOut) else rawOut
                                    val plain = String(plainBytes, Charsets.UTF_8).trimStart('\uFEFF').trim()
                                    if (plain.contains("#EXTINF") || plain.contains("#EXTM3U") || plain.contains("#KODIPROP")) {
                                        return plain
                                    }
                                } catch (_: Exception) {
                                }
                            }
                        }
                    }
                }
            }
        }
        return if (trimmed.contains("#EXTINF")) trimmed else ""
    }

    private fun parsePlayFyM3uPlaylist(
        m3uText: String,
        categoryTitle: String,
        categorySlug: String,
        playlistName: String = categoryTitle,
        defaultLanguage: String = "",
        limit: Int = Int.MAX_VALUE
    ): List<LiveChannel> {
        val lines = m3uText.split(M3U_LINE_SPLIT_REGEX)
        val out = mutableListOf<LiveChannel>()
        val seen = HashSet<String>()
        val nowSec = System.currentTimeMillis() / 1000L

        var curName = ""
        var curGroup = categoryTitle
        var curLogo: String? = null
        var curLanguage = defaultLanguage
        val curHeaders = linkedMapOf<String, String>()
        val curClearKeys = linkedMapOf<String, String>()
        var curLicenseType = ""
        var curLicenseUrl: String? = null
        var hasExtInf = false

        fun resetCurrent() {
            curName = ""
            curGroup = categoryTitle
            curLogo = null
            curLanguage = defaultLanguage
            curHeaders.clear()
            curClearKeys.clear()
            curLicenseType = ""
            curLicenseUrl = null
            hasExtInf = false
        }

        fun readAttr(attrSection: String, pattern: Regex): String? {
            return pattern.find(attrSection)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }

        val placeholderRegex = M3U_PLACEHOLDER_REGEX
        val expRegex = M3U_EXP_REGEX

        for (rawLine in lines) {
            if (out.size >= limit) break
            val line = rawLine.trim()
            if (line.isEmpty() || line == "#EXTM3U") continue

            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                if (hasExtInf) resetCurrent()
                hasExtInf = true
                var inQuotes = false
                var commaIdx = -1
                for (i in line.lastIndex downTo 0) {
                    val ch = line[i]
                    if (ch == '"') inQuotes = !inQuotes
                    else if (ch == ',' && !inQuotes) {
                        commaIdx = i
                        break
                    }
                }
                if (commaIdx < 0) commaIdx = line.lastIndexOf(',')
                val attrSection = if (commaIdx >= 0) line.substring(0, commaIdx) else line
                val tailTitle = if (commaIdx >= 0 && commaIdx + 1 < line.length) line.substring(commaIdx + 1).trim() else ""
                curLogo = cleanLiveLogoUrl(readAttr(attrSection, M3U_ATTR_TVG_LOGO) ?: readAttr(attrSection, M3U_ATTR_GROUP_LOGO))
                readAttr(attrSection, M3U_ATTR_GROUP_TITLE)?.let { curGroup = it }
                readAttr(attrSection, M3U_ATTR_TVG_LANG)?.let { curLanguage = it }
                curName = tailTitle.ifBlank { readAttr(attrSection, M3U_ATTR_TVG_NAME).orEmpty() }.trim()
                val kId = readAttr(attrSection, M3U_ATTR_KEYID) ?: readAttr(attrSection, M3U_ATTR_DRM_KEYID)
                val kVal = readAttr(attrSection, M3U_ATTR_KEY) ?: readAttr(attrSection, M3U_ATTR_DRM_KEY)
                if (!kId.isNullOrBlank() && !kVal.isNullOrBlank()) curClearKeys[kId] = kVal
                continue
            }

            if (line.startsWith("#EXTHTTP:", ignoreCase = true)) {
                runCatching {
                    val obj = JSONObject(line.substring("#EXTHTTP:".length).trim())
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = obj.optString(k).trim()
                        if (k.isNotBlank() && v.isNotBlank()) curHeaders[normalizeLiveHeaderName(k)] = v
                    }
                }
                continue
            }

            if (line.startsWith("#EXTVLCOPT:", ignoreCase = true)) {
                val opt = line.substring("#EXTVLCOPT:".length).trim()
                val eq = opt.indexOf('=')
                if (eq > 0) {
                    val k = opt.substring(0, eq).trim().lowercase()
                    val v = opt.substring(eq + 1).trim()
                    if (v.isNotBlank()) {
                        when (k) {
                            "http-user-agent" -> curHeaders["User-Agent"] = v
                            "http-referrer", "http-referer" -> curHeaders["Referer"] = v
                            "http-origin" -> curHeaders["Origin"] = v
                            "http-cookie" -> curHeaders["Cookie"] = v
                        }
                    }
                }
                continue
            }

            if (line.startsWith("#KODIPROP:", ignoreCase = true)) {
                val prop = line.substring("#KODIPROP:".length).trim()
                val eq = prop.indexOf('=')
                if (eq > 0) {
                    val k = prop.substring(0, eq).trim().lowercase()
                    val v = prop.substring(eq + 1).trim()
                    if (k == "inputstream.adaptive.license_type") {
                        curLicenseType = v.lowercase()
                    } else if (k == "inputstream.adaptive.license_key" && v.isNotBlank()) {
                        parsePlayFyApiClearKeys(v, curLicenseType)?.let { cfg ->
                            curClearKeys.putAll(cfg.clearKeys)
                            if (!cfg.licenseUrl.isNullOrBlank()) curLicenseUrl = cfg.licenseUrl
                        }
                    }
                }
                continue
            }

            if (line.startsWith("#")) continue

            if (line.startsWith("http://", true) || line.startsWith("https://", true)) {
                val cleanUrl = stripPipeHeaders(line).removeSuffix("?").trim()
                if (cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true)) {
                    val pipeHeaders = parseBehaviorHeaders(null, line)
                    val mergedHeaders = LinkedHashMap<String, String>(curHeaders.size + pipeHeaders.size)
                    mergedHeaders.putAll(curHeaders)
                    mergedHeaders.putAll(pipeHeaders)

                    val hasCk = curClearKeys.isNotEmpty()
                    val unsupportedDrm = M3U_UNSUPPORTED_DRM_REGEX.containsMatchIn(curLicenseType) && !hasCk
                    val isClearKey = !unsupportedDrm && (curLicenseType.contains("clearkey") || hasCk)
                    val drmCfg = if (isClearKey && (hasCk || !curLicenseUrl.isNullOrBlank())) {
                        LiveDrmConfig(type = "clearKey", clearKeys = curClearKeys.toMap(), licenseUrl = curLicenseUrl)
                    } else null

                    val cleanLower = cleanUrl.substringBefore("?").lowercase()
                    val fullLower = cleanUrl.lowercase()
                    val displayName = curName.ifBlank { "$categoryTitle Channel ${out.size + 1}" }
                    val isDead = placeholderRegex.containsMatchIn(cleanUrl) ||
                        fullLower.contains("tiger-hub.vercel.app") ||
                        cleanLower.endsWith("/no-link") ||
                        fullLower.contains("no-link.m3u8") ||
                        cleanLower.endsWith("/configure") ||
                        fullLower.contains("/configure?") ||
                        isHighlightOrPromo("$displayName $curGroup") ||
                        M3U_DEAD_TAG_REGEX.containsMatchIn(displayName)
                    val expVal = expRegex.find(cleanUrl)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    val isExpired = expVal != null && expVal > 1_000_000_000L && expVal < nowSec - 60L

                    if (!unsupportedDrm && !isDead && !isExpired) {
                        val dedupKey = "$cleanUrl::${displayName.lowercase()}"
                        if (seen.add(dedupKey)) {
                            val format = if (M3U_HLS_HINT_REGEX.containsMatchIn(cleanUrl)) {
                                "hls"
                            } else if (cleanUrl.contains(".mpd", true)) {
                                "dash"
                            } else ""
                            out.add(
                                LiveChannel(
                                    id = "pf-m3u-$categorySlug-${out.size}",
                                    name = displayName,
                                    group = curGroup.ifBlank { categoryTitle },
                                    logo = curLogo,
                                    streamUrl = cleanUrl,
                                    headers = mergedHeaders,
                                    playlistName = playlistName,
                                    format = format,
                                    drm = drmCfg,
                                    language = curLanguage.ifBlank { detectLiveFeedLanguage(displayName, curGroup) }
                                )
                            )
                        }
                    }
                }
                resetCurrent()
            }
        }
        return out
    }

    private suspend fun fetchPlayFyDirectCategories(): List<DirectPlayFyCategory> {
        val decoded = fetchPlayFyDecryptedText("/cc.json", 7L) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(decoded)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (o.optString("publish") != "1") continue
                    val title = o.optString("title").trim()
                    val catLink = o.optString("catLink").replace(Regex("\\s+"), "").trim()
                    if (title.isBlank() || catLink.isBlank() || catLink.equals("null", true) || !catLink.startsWith("http", true)) continue
                    if (catLink.contains("cdn.playfytvapk.com", ignoreCase = true)) continue
                    add(
                        DirectPlayFyCategory(
                            id = o.optString("id").trim().ifBlank { "pf-$i" },
                            title = title,
                            imageUrl = cleanLiveLogoUrl(o.optString("image")),
                            catLink = catLink,
                            position = o.optString("position").toIntOrNull() ?: 999
                        )
                    )
                }
            }.sortedBy { it.position }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchPlayFyDirectCategoryChannels(cat: DirectPlayFyCategory): List<LiveChannel> = withContext(Dispatchers.IO) {
        val slug = cat.title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { cat.id }
        try {
            val req = Request.Builder()
                .url(cat.catLink)
                .header("User-Agent", PLAYFY_API_UA)
                .header("Accept", "*/*")
                .build()
            val raw = clientTimeout7s.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                res.body?.string()
            } ?: return@withContext emptyList()
            val decrypted = decryptPlayFyM3uContent(raw)
            if (decrypted.isBlank()) emptyList()
            else parsePlayFyM3uPlaylist(decrypted, cat.title, slug, playlistName = cat.title)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun fetchPlayFyDirectEvents(nowMs: Long): List<LiveEventItem> = coroutineScope {
        val decoded = fetchPlayFyDecryptedText("/cats/live-events.json", 7L) ?: return@coroutineScope emptyList()
        data class RawEventHolder(
            val id: String,
            val title: String,
            val cat: String,
            val league: String,
            val imageUrl: String?,
            val teamA: String,
            val teamB: String,
            val flagA: String?,
            val flagB: String?,
            val startMs: Long,
            val endMs: Long?,
            val rawStartMs: Long?
        )
        val rawEvents = runCatching {
            val arr = JSONObject(decoded).optJSONArray("channels") ?: return@runCatching emptyList<RawEventHolder>()
            buildList<RawEventHolder> {
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    if (e.optString("publish", "1") != "1") continue
                    val id = e.optString("id").trim()
                    if (id.isBlank()) continue
                    val info = e.optJSONObject("eventInfo")
                    val rawTitle = e.optString("title").ifBlank { info?.optString("eventName").orEmpty() }.ifBlank { "Live Match" }.trim()
                    val cat = e.optString("cat").ifBlank { e.optString("category") }.ifBlank { info?.optString("eventName").orEmpty() }.ifBlank { detectSportCategory(rawTitle) }
                    if (isHighlightOrPromo("$rawTitle $cat ${info?.optString("eventName").orEmpty()}")) continue

                    var teamA = info?.optString("teamA")?.trim().orEmpty()
                    var teamB = info?.optString("teamB")?.trim().orEmpty()
                    if (teamA.isBlank() || teamB.isBlank()) {
                        extractTeamPair(rawTitle)?.let { (a, b) ->
                            if (teamA.isBlank()) teamA = a
                            if (teamB.isBlank()) teamB = b
                        }
                    }
                    if (teamA.isNotBlank() && teamA.equals(teamB, ignoreCase = true)) {
                        teamA = ""
                        teamB = ""
                    }
                    val rawStartMs = parseIsoUtcMs(info?.optString("startTime")) ?: parseIsoUtcMs(e.optString("startTime"))
                    val rawEndMs = parseIsoUtcMs(info?.optString("endTime")) ?: parseIsoUtcMs(e.optString("endTime"))
                    val endMs = if (rawEndMs != null && (rawStartMs == null || rawEndMs > rawStartMs)) rawEndMs else null
                    val rawBanner = cleanLiveLogoUrl(info?.optString("eventBanner")?.ifBlank { e.optString("image") } ?: e.optString("image"))
                    val (rawFlagA, rawFlagB) = normalizeDistinctTeamFlags(
                        flagA = cleanLiveLogoUrl(info?.optString("teamAFlag")) ?: resolveCountryFlagUrl(teamA),
                        flagB = cleanLiveLogoUrl(info?.optString("teamBFlag")) ?: resolveCountryFlagUrl(teamB),
                        banner = rawBanner
                    )
                    add(
                        RawEventHolder(
                            id = id,
                            title = rawTitle,
                            cat = cat,
                            league = info?.optString("eventName").orEmpty().ifBlank { cat },
                            imageUrl = rawBanner,
                            teamA = teamA,
                            teamB = teamB,
                            flagA = rawFlagA,
                            flagB = rawFlagB,
                            startMs = rawStartMs ?: 0L,
                            endMs = endMs,
                            rawStartMs = rawStartMs
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (rawEvents.isEmpty()) return@coroutineScope emptyList()

        val sem = Semaphore(6)
        rawEvents.map { ev ->
            async {
                sem.withPermit {
                    val streams = runCatching { fetchPlayFyDirectEventStreams(ev.id) }.getOrDefault(emptyList())
                    val isFuture = ev.rawStartMs != null && ev.rawStartMs > nowMs + 60_000L
                    if (streams.isEmpty() && !isFuture) return@withPermit null
                    val resolvedCat = detectSportCategory("${ev.title} ${ev.cat}")
                    val derivedStatus = resolveEffectiveLiveStatus(
                        rawStatus = "",
                        statusText = "",
                        title = ev.title,
                        category = resolvedCat,
                        matchType = ev.cat,
                        startTimeMs = ev.startMs,
                        endTimeMs = ev.endMs,
                        hasPlayableStreams = streams.isNotEmpty(),
                        nowMs = nowMs
                    )
                    LiveEventItem(
                        id = "playfy-${ev.id}",
                        title = ev.title,
                        category = resolvedCat,
                        imageUrl = ev.imageUrl,
                        teamA = ev.teamA,
                        teamB = ev.teamB,
                        teamAFlag = ev.flagA,
                        teamBFlag = ev.flagB,
                        statusText = when (derivedStatus) {
                            "live" -> "LIVE"
                            "recent" -> "ENDED"
                            else -> "UPCOMING"
                        },
                        status = derivedStatus,
                        matchType = ev.cat.uppercase().takeIf { it.length <= 20 } ?: ev.cat,
                        startTimeMs = ev.startMs,
                        endTimeMs = ev.endMs,
                        channelId = if (streams.isNotEmpty()) "event:${ev.id}" else null,
                        streamUrl = streams.firstOrNull()?.streamUrl,
                        league = ev.league,
                        isLive = derivedStatus == "live",
                        channels = streams.mapIndexed { sIdx, ch ->
                            ch.copy(
                                id = "ev-${ev.id}-$sIdx",
                                group = ev.cat,
                                logo = ev.imageUrl ?: ev.flagA,
                                playlistName = ch.playlistName.ifBlank { "PlayFy Live" }
                            )
                        },
                        hasDedicatedStream = streams.isNotEmpty()
                    )
                }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun fetchCuratedLiveTvDirect(): List<LiveChannel> = coroutineScope {
        data class CuratedFeed(
            val id: String,
            val name: String,
            val url: String,
            val defaultGroup: String,
            val language: String,
            val limit: Int
        )
        val feeds = listOf(
            CuratedFeed("freetv", "Free-TV Global", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8", "Entertainment", "", 120),
            CuratedFeed("iptv-in", "IPTV-Org India", "https://iptv-org.github.io/iptv/countries/in.m3u", "India", "", 120),
            CuratedFeed("iptv-bd", "IPTV-Org Bangladesh", "https://iptv-org.github.io/iptv/countries/bd.m3u", "Bangla", "bn", 60),
            CuratedFeed("iptv-hin", "IPTV-Org Hindi", "https://iptv-org.github.io/iptv/languages/hin.m3u", "Hindi", "hi", 100),
            CuratedFeed("iptv-ben", "IPTV-Org Bengali", "https://iptv-org.github.io/iptv/languages/ben.m3u", "Bangla", "bn", 60),
            CuratedFeed("iptv-sports", "IPTV-Org Sports", "https://iptv-org.github.io/iptv/categories/sports.m3u", "Sports", "", 90),
            CuratedFeed("iptv-news", "IPTV-Org News", "https://iptv-org.github.io/iptv/categories/news.m3u", "News", "", 80),
            CuratedFeed("iptv-movies", "IPTV-Org Movies", "https://iptv-org.github.io/iptv/categories/movies.m3u", "Movies", "", 80),
            CuratedFeed("iptv-kids", "IPTV-Org Kids", "https://iptv-org.github.io/iptv/categories/kids.m3u", "Kids", "", 50),
            CuratedFeed("iptv-music", "IPTV-Org Music", "https://iptv-org.github.io/iptv/categories/music.m3u", "Music", "", 50),
            CuratedFeed("iptv-eng", "IPTV-Org English", "https://iptv-org.github.io/iptv/languages/eng.m3u", "English", "en", 80)
        )
        val sem = Semaphore(5)
        feeds.map { feed ->
            async {
                sem.withPermit {
                    val body = getText(feed.url, 4) ?: return@withPermit emptyList<LiveChannel>()
                    if (!body.contains("#EXTINF", ignoreCase = true)) return@withPermit emptyList<LiveChannel>()
                    parsePlayFyM3uPlaylist(
                        m3uText = body,
                        categoryTitle = feed.defaultGroup,
                        categorySlug = feed.id,
                        playlistName = feed.name,
                        defaultLanguage = feed.language,
                        limit = feed.limit
                    )
                }
            }
        }.awaitAll().flatten()
    }

    private suspend fun getPlayFyDirectConfig(forceRefresh: Boolean = false): PlayFyDirectConfig = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val ttlMs = 30L * 60_000L
        if (!forceRefresh) {
            sharedPlayFyDirectConfig?.takeIf { nowMs - it.fetchedAtMs < ttlMs }?.let { return@withContext it }
        }
        playFyConfigMutex.withLock {
            val innerNow = System.currentTimeMillis()
            if (!forceRefresh) {
                sharedPlayFyDirectConfig?.takeIf { innerNow - it.fetchedAtMs < ttlMs }?.let { return@withLock it }
            }
            try {
                val payload = JSONObject().apply {
                    put("appVersion", "1.7")
                    put("appInstanceIdToken", "")
                    put("languageCode", "en-IN")
                    put("appBuild", "8")
                    put("appInstanceId", UUID.randomUUID().toString().replace("-", ""))
                    put("countryCode", "IN")
                    put("analyticsUserProperties", JSONObject())
                    put("appId", PLAYFY_RC_APP_ID)
                    put("platformVersion", "33")
                    put("sdkVersion", "22.1.2")
                    put("packageName", PLAYFY_RC_PACKAGE)
                }.toString()
                val req = Request.Builder()
                    .url(PLAYFY_RC_URL)
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("Accept", "application/json")
                    .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 13; Pixel 5 Build/TQ3A.230901.001)")
                    .header("X-Android-Cert", PLAYFY_RC_CERT)
                    .header("X-Android-Package", PLAYFY_RC_PACKAGE)
                    .header("X-Firebase-RC-Fetch-Type", "BASE/1")
                    .header("X-Goog-Api-Key", PLAYFY_RC_API_KEY)
                    .header("X-Google-GFE-Can-Retry", "yes")
                    .build()
                clientTimeout7s.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val entries = JSONObject(res.body?.string().orEmpty()).optJSONObject("entries")
                        val rawBase = entries?.optString("baseUrl")?.trim()?.trimEnd('/').orEmpty()
                        val lora = entries?.optString("lora")?.trim().orEmpty()
                        if (rawBase.startsWith("http", ignoreCase = true)) {
                            return@withLock PlayFyDirectConfig(rawBase, lora, innerNow).also {
                                sharedPlayFyDirectConfig = it
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
            PlayFyDirectConfig(
                baseUrl = sharedPlayFyDirectConfig?.baseUrl ?: PLAYFY_DEFAULT_BASE_URL,
                lora = sharedPlayFyDirectConfig?.lora.orEmpty(),
                fetchedAtMs = innerNow - (ttlMs - 120_000L)
            ).also { sharedPlayFyDirectConfig = it }
        }
    }

    private fun parsePlayFyApiClearKeys(rawApi: String, itemType: String): LiveDrmConfig? {
        val trimmed = rawApi.trim().substringBefore("|").trim()
        if (trimmed.isBlank() || trimmed.equals("null", true) || trimmed.equals("undefined", true) || trimmed.equals("none", true) || trimmed == "0") {
            return null
        }
        val clearKeys = linkedMapOf<String, String>()
        var licenseUrl: String? = null
        when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> {
                if (!Regex("/license[^/?#]*\\?(?:[^&#=]+=?)$", RegexOption.IGNORE_CASE).containsMatchIn(trimmed) &&
                    !Regex("[?&](?:id|key|kid|token)=?$", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)
                ) {
                    licenseUrl = trimmed
                }
            }
            trimmed.startsWith("{") -> {
                runCatching {
                    val j = JSONObject(trimmed)
                    val arr = j.optJSONArray("keys")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val e = arr.optJSONObject(i) ?: continue
                            val kid = e.optString("kid").trim()
                            val k = e.optString("k").trim()
                            if (kid.isNotBlank() && k.isNotBlank()) clearKeys[kid] = k
                        }
                    } else {
                        val kid = j.optString("kid").trim()
                        val k = j.optString("k").trim()
                        if (kid.isNotBlank() && k.isNotBlank()) clearKeys[kid] = k
                    }
                }
            }
            else -> {
                trimmed.split(',').forEach { pair ->
                    val colonIdx = pair.indexOf(':')
                    if (colonIdx > 0) {
                        val kid = pair.substring(0, colonIdx).trim().removePrefix("0x").removePrefix("0X")
                        val key = pair.substring(colonIdx + 1).trim().removePrefix("0x").removePrefix("0X")
                        if (kid.isNotBlank() && key.isNotBlank()) clearKeys[kid] = key
                    }
                }
            }
        }
        val hasCk = clearKeys.isNotEmpty()
        if (Regex("\\b(widevine|playready|fairplay)\\b", RegexOption.IGNORE_CASE).containsMatchIn(itemType) && !hasCk) {
            return null
        }
        if (!hasCk && licenseUrl != null && Regex("widevine|wv|playready|fairplay", RegexOption.IGNORE_CASE).containsMatchIn(licenseUrl)) {
            return null
        }
        if (!hasCk && licenseUrl == null) return null
        return LiveDrmConfig(
            type = "clearKey",
            clearKeys = clearKeys,
            licenseUrl = licenseUrl
        )
    }

    private suspend fun fetchPlayFyDirectEventStreams(eventId: String): List<LiveChannel> = withContext(Dispatchers.IO) {
        val cleanId = eventId.trim()
        if (!cleanId.matches(Regex("^[a-zA-Z0-9_-]{1,32}$"))) return@withContext emptyList()
        val nowMs = System.currentTimeMillis()
        sharedPlayFyDirectEventCache[cleanId]?.takeIf { nowMs - it.first < 60_000L }?.let { return@withContext it.second }

        for (attempt in 0..1) {
            val cfg = getPlayFyDirectConfig(forceRefresh = attempt > 0)
            val bases = listOf(cfg.baseUrl, PLAYFY_DEFAULT_BASE_URL)
                .map { it.trimEnd('/') }
                .filter { it.isNotBlank() }
                .distinct()
            for (base in bases) {
                try {
                    val req = Request.Builder()
                        .url("$base/channels/${encode(cleanId)}.json")
                        .header("User-Agent", PLAYFY_API_UA)
                        .header("Accept", "application/json")
                        .build()
                    val arr = clientTimeout7s.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use null
                        decryptPlayFyJsonArray(res.body?.string().orEmpty(), cfg.lora)
                    } ?: continue

                    val seenUrls = HashSet<String>()
                    val parsed = buildList {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val rawCandidate = item.optString("link").ifBlank { item.optString("webLink") }.trim()
                            if (rawCandidate.isBlank() || Regex("^<!doctype|^<html", RegexOption.IGNORE_CASE).containsMatchIn(rawCandidate)) continue
                            val cleanUrl = stripPipeHeaders(rawCandidate).removeSuffix("?").trim()
                            if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) continue
                            if (Regex("video\\.twimg\\.com/amplify_video/2068980653379764224|/test/segment_", RegexOption.IGNORE_CASE).containsMatchIn(cleanUrl)) continue

                            val cleanLower = cleanUrl.substringBefore("?").lowercase()
                            val isHtmlOrEmbed = Regex("\\.(html?|php|aspx?)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(cleanLower) ||
                                Regex("/embed(/|\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(cleanLower)
                            val hasMediaHint = Regex("\\.(m3u8|mpd|mp4|m4v|webm|ts)(\\b|\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(cleanUrl) ||
                                Regex("/playlist/|/load-playlist", RegexOption.IGNORE_CASE).containsMatchIn(cleanLower)
                            if (isHtmlOrEmbed && !hasMediaHint) continue

                            val title = item.optString("title").replace(Regex("\\s+"), " ").trim().ifBlank { "Server ${i + 1}" }
                            if (Regex("\\[(?:offline|dead)\\]", RegexOption.IGNORE_CASE).containsMatchIn(title)) continue

                            val rawType = item.optString("type").trim()
                            val drmCfg = parsePlayFyApiClearKeys(item.optString("api"), rawType)
                            val hasUsableCk = drmCfg != null && (drmCfg.clearKeys.isNotEmpty() || !drmCfg.licenseUrl.isNullOrBlank())
                            if (Regex("\\b(widevine|playready|fairplay)\\b", RegexOption.IGNORE_CASE).containsMatchIn(rawType) && !hasUsableCk) continue
                            val isCencDash = Regex("/enc/.*cenc[-_]?(?:sd|hd)?\\.mpd|[/_.-]cenc[-_]?(?:sd|hd)?\\.mpd(\\b|\\?|&|$)|/dash(?:-sd)?/enc/", RegexOption.IGNORE_CASE)
                                .containsMatchIn(cleanUrl)
                            if (isCencDash && !hasUsableCk) continue
                            if (!seenUrls.add(cleanUrl)) continue

                            val baseHdrs = parseBehaviorHeaders(null, rawCandidate)
                            val hdrs = if (!baseHdrs.containsKey("X-Server-Name")) {
                                baseHdrs + ("X-Server-Name" to title)
                            } else baseHdrs
                            val langRaw = item.optString("defaultLanguage")
                            val lang = detectLiveFeedLanguage(langRaw, title)
                            val remux = isRemuxNeededForLive(cleanUrl, null, drmCfg)
                            val variants = buildLiveFeedVariants(cleanUrl, hdrs, remux, drmCfg)
                            if (variants.isNotEmpty()) {
                                val firstVar = variants.first()
                                val rest = variants.drop(1)
                                add(
                                    LiveChannel(
                                        id = "pf-direct-$cleanId-$i",
                                        name = title,
                                        group = "PlayFy Live",
                                        streamUrl = firstVar.url,
                                        headers = firstVar.headers,
                                        playlistName = "PlayFy Live",
                                        fallbackUrls = rest.map { it.url },
                                        format = firstVar.format,
                                        drm = firstVar.drm,
                                        fallbackHeaders = rest.map { it.headers },
                                        fallbackFormats = rest.map { it.format },
                                        fallbackDrms = rest.map { it.drm },
                                        language = lang
                                    )
                                )
                            }
                        }
                    }
                    if (parsed.isNotEmpty()) {
                        val ranked = parsed.sortedBy { ch ->
                            val u = ch.streamUrl.lowercase()
                            when {
                                u.startsWith("https://") && (u.contains(".m3u8") || u.contains("/playlist/")) && !u.contains("/load-playlist") -> 0
                                u.startsWith("https://") && u.contains(".mpd") -> 1
                                u.startsWith("https://") && !u.contains("/load-playlist") -> 2
                                u.startsWith("https://") -> 3
                                Regex("^http://\\d+\\.\\d+\\.\\d+\\.\\d+").containsMatchIn(u) -> 5
                                else -> 4
                            }
                        }
                        sharedPlayFyDirectEventCache[cleanId] = nowMs to ranked
                        return@withContext ranked
                    }
                } catch (_: Exception) {
                }
            }
            sharedPlayFyDirectConfig = null
        }
        emptyList()
    }

    suspend fun resolveLiveStream(metaId: String): Pair<String?, Map<String, String>> {
        val list = resolveLiveStreams(metaId)
        val first = list.firstOrNull() ?: return null to emptyMap()
        return first.streamUrl to first.headers
    }

    // ==================== MUSIC (RHYTHM) ====================

    data class MusicTrendingPayload(
        val songs: List<MusicTrack>,
        val albums: List<MusicAlbum>,
        val artists: List<MusicArtist>,
        val recentlyPlayed: List<MusicTrack>
    )

    data class MusicSearchPayload(
        val songs: List<MusicTrack> = emptyList(),
        val videos: List<MusicTrack> = emptyList(),
        val albums: List<MusicAlbum> = emptyList(),
        val artists: List<MusicArtist> = emptyList(),
        val playlists: List<MusicPlaylist> = emptyList()
    )

    data class MusicSearchSuggestions(
        val queries: List<String> = emptyList(),
        val recommendedTracks: List<MusicTrack> = emptyList()
    )

    private fun parseMusicTracks(arr: JSONArray?): List<MusicTrack> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val durSec = o.optInt("duration", o.optInt("durationSec", 0)).coerceAtLeast(0)
                val rawDurFmt = o.optString("durationFormatted", "").trim()
                val cleanDurFmt = when {
                    rawDurFmt.isNotBlank() && rawDurFmt != "0:00" -> rawDurFmt
                    durSec > 0 -> "%d:%02d".format(durSec / 60, durSec % 60)
                    else -> ""
                }
                add(
                    MusicTrack(
                        id = o.optString("id").ifBlank { "track-$i" },
                        title = o.optString("title").ifBlank { "Unknown Track" },
                        artist = o.optString("artist").ifBlank { "Artist" },
                        album = o.optString("album"),
                        durationSec = durSec,
                        durationFormatted = cleanDurFmt,
                        coverUrl = ArtworkUrlUtils.upgradeYtmArtworkUrl(o.optString("coverUrl")),
                        audioUrl = o.optString("audioUrl"),
                        releaseYear = o.optString("releaseYear"),
                        language = o.optString("language", "English"),
                        genre = o.optString("genre"),
                        mood = o.optString("mood"),
                        albumId = o.optString("albumId"),
                        artistId = o.optString("artistId"),
                        trackNumber = o.optInt("trackNumber", 0),
                        discNumber = o.optInt("discNumber", 1).coerceAtLeast(1),
                        explicit = o.optBoolean("explicit", false),
                        isVideo = o.optBoolean("isVideo", false),
                        subtitleMeta = o.optString("subtitleMeta")
                    )
                )
            }
        }.distinctBy { it.id }
    }

    suspend fun getMusicTrending(): MusicTrendingPayload = coroutineScope {
        // Zero-backend direct trending first: iTunes Top Songs RSS + YouTube Music search in parallel
        val directDeferred = async {
            val ytResult = runCatching { YouTubeMusicSearchClient.search("top hits 2026") }.getOrDefault(MusicSearchPayload())
            val itunesTracks = runCatching<List<MusicTrack>> {
                val rss = getText("https://itunes.apple.com/us/rss/topsongs/limit=25/json", 6) ?: return@runCatching emptyList()
                val entries = JSONObject(rss).optJSONObject("feed")?.optJSONArray("entry") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until entries.length()) {
                        val e = entries.optJSONObject(i) ?: continue
                        val title = e.optJSONObject("im:name")?.optString("label").orEmpty().trim()
                        val artist = e.optJSONObject("im:artist")?.optString("label").orEmpty().trim()
                        if (title.isBlank()) continue
                        val imgArr = e.optJSONArray("im:image")
                        val rawImg = if (imgArr != null && imgArr.length() > 0) {
                            imgArr.optJSONObject(imgArr.length() - 1)?.optString("label").orEmpty()
                        } else ""
                        val coverUrl = rawImg.replace(Regex("\\d+x\\d+bb"), "600x600bb")
                        val albumName = e.optJSONObject("im:collection")?.optJSONObject("im:name")?.optString("label").orEmpty()
                        val idVal = e.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id").orEmpty().ifBlank { "itunes-$i" }
                        add(
                            MusicTrack(
                                id = "itunes-$idVal",
                                title = title,
                                artist = artist,
                                album = albumName,
                                coverUrl = coverUrl,
                                genre = e.optJSONObject("category")?.optJSONObject("attributes")?.optString("label").orEmpty()
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
            val mergedSongs = (ytResult.songs + itunesTracks).distinctBy { "${it.title.lowercase()}::${it.artist.lowercase()}" }
            MusicTrendingPayload(mergedSongs, ytResult.albums, ytResult.artists, emptyList())
        }

        val serverDeferred = async {
            val body = getText("${baseUrl()}/api/music/trending", 7) ?: return@async null
            try {
                val json = JSONObject(body)
                val songs = parseMusicTracks(json.optJSONArray("trendingSongs"))
                val recent = parseMusicTracks(json.optJSONArray("recentlyPlayed"))
                val albums = buildList {
                    json.optJSONArray("featuredAlbums")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val a = arr.optJSONObject(i) ?: continue
                            add(
                                MusicAlbum(
                                    id = a.optString("id"),
                                    title = a.optString("title").ifBlank { a.optString("name") },
                                    artist = a.optString("artist"),
                                    coverUrl = ArtworkUrlUtils.upgradeYtmArtworkUrl(a.optString("coverUrl")),
                                    year = a.optString("year"),
                                    artistId = a.optString("artistId"),
                                    albumType = a.optString("albumType").ifBlank { "Album" }
                                )
                            )
                        }
                    }
                }
                val artists = buildList {
                    json.optJSONArray("popularArtists")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val ar = arr.optJSONObject(i) ?: continue
                            add(
                                MusicArtist(
                                    id = ar.optString("id"),
                                    name = ar.optString("name"),
                                    imageUrl = ArtworkUrlUtils.upgradeYtmArtworkUrl(ar.optString("imageUrl").ifBlank { ar.optString("image") })
                                )
                            )
                        }
                    }
                }
                if (songs.isNotEmpty() || albums.isNotEmpty()) MusicTrendingPayload(songs, albums, artists, recent) else null
            } catch (_: Exception) {
                null
            }
        }

        val direct = directDeferred.await()
        if (direct.songs.isNotEmpty()) return@coroutineScope direct
        serverDeferred.await() ?: direct
    }

    suspend fun getMusicFlixDiscover(): FlixMusicDiscover = coroutineScope {
        // Zero-backend direct Audius trending + YouTube Music discover first
        val audiusJob = async {
            runCatching<List<MusicTrack>> {
                val raw = getText("https://discoveryprovider.audius.co/v1/tracks/trending?app_name=AVOPLAY", 6) ?: return@runCatching emptyList()
                val arr = JSONObject(raw).optJSONArray("data") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until minOf(arr.length(), 24)) {
                        val t = arr.optJSONObject(i) ?: continue
                        val id = t.optString("id").trim()
                        val title = t.optString("title").trim()
                        if (id.isBlank() || title.isBlank()) continue
                        val dur = t.optInt("duration", 0)
                        val artwork = t.optJSONObject("artwork")?.optString("480x480")
                            ?.ifBlank { t.optJSONObject("artwork")?.optString("150x150") }.orEmpty()
                        add(
                            MusicTrack(
                                id = "audius-$id",
                                title = title,
                                artist = t.optJSONObject("user")?.optString("name").orEmpty().ifBlank { "Audius Artist" },
                                durationSec = dur,
                                durationFormatted = if (dur > 0) "%d:%02d".format(dur / 60, dur % 60) else "",
                                coverUrl = artwork,
                                audioUrl = "https://discoveryprovider.audius.co/v1/tracks/$id/stream?app_name=AVOPLAY",
                                genre = t.optString("genre"),
                                mood = t.optString("mood")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
        val ytmJob = async {
            runCatching { YouTubeMusicSearchClient.search("trending music") }.getOrDefault(MusicSearchPayload())
        }
        val audiusDirect = audiusJob.await()
        val ytmDirect = ytmJob.await()
        if (audiusDirect.isNotEmpty() || ytmDirect.songs.isNotEmpty()) {
            return@coroutineScope FlixMusicDiscover(
                topTracks = ytmDirect.songs.take(15),
                trendingTracks = ytmDirect.songs.drop(15).ifEmpty { audiusDirect.take(12) },
                audiusTracks = audiusDirect,
                playlists = ytmDirect.playlists
            )
        }

        val body = getText("${baseUrl()}/api/music/flix-music/discover", 10) ?: return@coroutineScope FlixMusicDiscover()
        try {
            val json = JSONObject(body)
            val top = parseMusicTracks(json.optJSONArray("topTracks"))
            val trending = parseMusicTracks(json.optJSONArray("trendingTracks"))
            val audius = parseMusicTracks(json.optJSONArray("audiusTracks"))
            val playlists = buildList {
                json.optJSONArray("playlists")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONObject(i) ?: continue
                        add(
                            MusicPlaylist(
                                id = p.optString("id").ifBlank { "pl-$i" },
                                title = p.optString("title"),
                                creator = p.optString("creator", "YouTube Music"),
                                coverUrl = ArtworkUrlUtils.upgradeYtmArtworkUrl(p.optString("coverUrl")),
                                trackCount = p.optInt("trackCount")
                            )
                        )
                    }
                }
            }
            FlixMusicDiscover(top, trending, audius, playlists)
        } catch (_: Exception) {
            FlixMusicDiscover()
        }
    }

    suspend fun searchMusicSuggestions(query: String): MusicSearchSuggestions {
        val clean = query.trim()
        if (clean.isEmpty()) return MusicSearchSuggestions()
        val local = if (clean.length >= 2) {
            runCatching { YouTubeMusicSearchClient.suggestions(clean) }
                .getOrDefault(MusicSearchSuggestions())
        } else {
            MusicSearchSuggestions()
        }
        if (local.queries.isNotEmpty()) return local

        val body = getText("${baseUrl()}/api/music/suggestions?q=${encode(clean)}", 8) ?: return local
        return try {
            val json = JSONObject(body)
            val arr = json.optJSONArray("queries")
            val queries = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotBlank()) add(s)
                    }
                }
            }.distinct()
            val tracks = parseMusicTracks(json.optJSONArray("recommendedTracks"))
            MusicSearchSuggestions(
                queries = queries.ifEmpty { local.queries },
                recommendedTracks = tracks.ifEmpty { local.recommendedTracks }
            )
        } catch (_: Exception) {
            local
        }
    }

    private fun parseServerSearchPayload(body: String?): MusicSearchPayload {
        if (body.isNullOrBlank()) return MusicSearchPayload()
        return try {
            val json = JSONObject(body)
            val songs = parseMusicTracks(json.optJSONArray("songs"))
            val albums = buildList {
                val arr = json.optJSONArray("albums") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    val id = a.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = a.optString("title").ifBlank { a.optString("name") }
                    if (title.isBlank()) continue
                    add(
                        MusicAlbum(
                            id = id,
                            title = title,
                            artist = a.optString("artist"),
                            coverUrl = a.optString("coverUrl"),
                            year = a.optString("year"),
                            artistId = a.optString("artistId"),
                            albumType = a.optString("albumType").ifBlank { "Album" }
                        )
                    )
                }
            }.distinctBy { it.id }
            val artists = buildList {
                val arr = json.optJSONArray("artists") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    val id = a.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = a.optString("name").ifBlank { a.optString("title") }
                    if (name.isBlank()) continue
                    add(MusicArtist(id = id, name = name, imageUrl = a.optString("imageUrl")))
                }
            }.distinctBy { it.id }
            val playlists = buildList {
                val arr = json.optJSONArray("playlists") ?: return@buildList
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val id = p.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = p.optString("title").ifBlank { p.optString("name") }
                    if (title.isBlank()) continue
                    add(
                        MusicPlaylist(
                            id = id,
                            title = title,
                            creator = p.optString("creator").ifBlank { "Official playlist" },
                            coverUrl = p.optString("coverUrl"),
                            trackCount = p.optInt("trackCount")
                        )
                    )
                }
            }.distinctBy { it.id }
            MusicSearchPayload(
                songs = songs,
                videos = emptyList(),
                albums = albums,
                artists = artists,
                playlists = playlists
            )
        } catch (_: Exception) {
            MusicSearchPayload()
        }
    }

    suspend fun searchMusicCatalog(query: String): MusicSearchPayload {
        val clean = query.trim()
        if (clean.isBlank()) return MusicSearchPayload()

        return coroutineScope {
            val ytDeferred = async {
                runCatching { YouTubeMusicSearchClient.search(clean) }.getOrDefault(MusicSearchPayload())
            }
            val serverDeferred = async {
                val body = getText("${baseUrl()}/api/music/search?q=${encode(clean)}", 18)
                parseServerSearchPayload(body)
            }
            val yt = ytDeferred.await()
            val srv = serverDeferred.await()

            val songById = LinkedHashMap<String, MusicTrack>()
            (yt.songs + srv.songs).forEach { track ->
                val existing = songById[track.id]
                if (existing == null) {
                    songById[track.id] = track
                } else {
                    val durSec = if (existing.durationSec > 0) existing.durationSec else track.durationSec
                    val durFmt = when {
                        existing.durationFormatted.isNotBlank() && existing.durationFormatted != "0:00" -> existing.durationFormatted
                        track.durationFormatted.isNotBlank() && track.durationFormatted != "0:00" -> track.durationFormatted
                        durSec > 0 -> "%d:%02d".format(durSec / 60, durSec % 60)
                        else -> ""
                    }
                    songById[track.id] = existing.copy(
                        durationSec = durSec,
                        durationFormatted = durFmt,
                        coverUrl = existing.coverUrl.ifBlank { track.coverUrl },
                        audioUrl = existing.audioUrl.ifBlank { track.audioUrl },
                        album = existing.album.ifBlank { track.album },
                        albumId = existing.albumId.ifBlank { track.albumId },
                        artistId = existing.artistId.ifBlank { track.artistId },
                        explicit = existing.explicit || track.explicit,
                    )
                }
            }

            // If YT Music + server returned very few tracks (missing songs issue), supplement from JioSaavn direct catalog
            if (songById.size < 6) {
                runCatching { searchJioSaavnCatalogTracks(clean) }.getOrDefault(emptyList()).forEach { jTrack ->
                    val dupKey = "${jTrack.title.lowercase(Locale.ROOT).trim()}|${jTrack.artist.lowercase(Locale.ROOT).trim()}"
                    val alreadyHasSimilar = songById.values.any {
                        "${it.title.lowercase(Locale.ROOT).trim()}|${it.artist.lowercase(Locale.ROOT).trim()}" == dupKey
                    }
                    if (!alreadyHasSimilar) songById.putIfAbsent(jTrack.id, jTrack)
                }
            }

            MusicSearchPayload(
                songs = songById.values.toList(),
                videos = yt.videos.distinctBy { it.id },
                albums = (yt.albums + srv.albums).distinctBy { it.id },
                artists = (yt.artists + srv.artists).distinctBy { it.id },
                playlists = (yt.playlists + srv.playlists).distinctBy { it.id },
            )
        }
    }

    private suspend fun searchJioSaavnCatalogTracks(query: String): List<MusicTrack> = withContext(Dispatchers.IO) {
        val url = "https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=12&q=${encode(query)}"
        val raw = getText(url, 5) ?: return@withContext emptyList()
        runCatching {
            val arr = JSONObject(raw).optJSONArray("results") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id").trim()
                    if (id.isBlank()) continue
                    val more = item.optJSONObject("more_info")
                    val title = item.optString("title")
                        .replace("&quot;", "\"")
                        .replace("&#039;", "'")
                        .replace("&amp;", "&")
                        .trim()
                    if (title.isBlank()) continue
                    val artist = more?.optJSONObject("artistMap")?.optJSONArray("primary_artists")
                        ?.let { pa ->
                            (0 until pa.length()).mapNotNull { pa.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
                                .joinToString(", ")
                        }
                        .orEmpty()
                        .ifBlank { item.optString("subtitle").substringBefore(" - ").trim() }
                    val durSec = more?.optString("duration")?.toIntOrNull() ?: 0
                    val img = item.optString("image")
                        .replace("150x150", "500x500")
                        .replace("50x50", "500x500")
                    val enc = more?.optString("encrypted_media_url").orEmpty().trim()
                    val directUrl = if (enc.isNotBlank()) {
                        decryptJioSaavnMediaUrl(enc)?.replace(Regex("_(96|160|320)\\.mp4", RegexOption.IGNORE_CASE), "_320.mp4").orEmpty()
                    } else ""
                    add(
                        MusicTrack(
                            id = "js_$id",
                            title = title,
                            artist = artist.ifBlank { "Unknown Artist" },
                            album = more?.optString("album").orEmpty(),
                            durationSec = durSec,
                            durationFormatted = if (durSec > 0) "%d:%02d".format(durSec / 60, durSec % 60) else "",
                            coverUrl = img,
                            audioUrl = directUrl,
                            releaseYear = item.optString("year"),
                            language = item.optString("language").replaceFirstChar { it.uppercase() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun getMusicAlbumDetails(album: MusicAlbum): MusicAlbumDetails {
        val cleanId = album.id.trim()
        if (cleanId.isNotBlank() && !cleanId.startsWith("MPRE") && !cleanId.startsWith("OLAK")) {
            val url = "${baseUrl()}/api/music/album?id=${encode(cleanId)}&title=${encode(album.title)}&artist=${encode(album.artist)}"
            val body = getText(url, 18)
            if (!body.isNullOrBlank()) {
                try {
                    val json = JSONObject(body)
                    val songs = parseMusicTracks(json.optJSONArray("songs"))
                        .sortedWith(compareBy<MusicTrack> { it.discNumber }.thenBy { it.trackNumber })
                    if (songs.isNotEmpty()) {
                        return MusicAlbumDetails(
                            id = json.optString("id").ifBlank { cleanId },
                            title = json.optString("title").ifBlank { album.title },
                            artist = json.optString("artist").ifBlank { album.artist },
                            artistId = json.optString("artistId").ifBlank { album.artistId },
                            coverUrl = json.optString("coverUrl").ifBlank { album.coverUrl },
                            year = json.optString("year").ifBlank { album.year },
                            albumType = album.albumType.ifBlank { "Album" },
                            genre = json.optString("genre"),
                            tracks = songs
                        )
                    }
                } catch (_: Exception) {
                }
            }
        }
        val query = "${album.title} ${album.artist}".trim()
        val catalog = if (query.isNotBlank()) searchMusicCatalog(query) else MusicSearchPayload()
        val ordered = catalog.songs
            .sortedWith(compareBy<MusicTrack> { it.discNumber }.thenBy { it.trackNumber })
        return MusicAlbumDetails(
            id = album.id,
            title = album.title,
            artist = album.artist,
            artistId = album.artistId,
            coverUrl = album.coverUrl.ifBlank { ordered.firstOrNull()?.coverUrl.orEmpty() },
            year = album.year,
            albumType = album.albumType.ifBlank { "Album" },
            tracks = ordered
        )
    }

    suspend fun getMusicArtistDetails(artist: MusicArtist): MusicArtistDetails {
        val cleanId = artist.id.trim()
        if (cleanId.isNotBlank() && !cleanId.startsWith("UC")) {
            val url = "${baseUrl()}/api/music/artist?id=${encode(cleanId)}&name=${encode(artist.name)}"
            val body = getText(url, 18)
            if (!body.isNullOrBlank()) {
                try {
                    val json = JSONObject(body)
                    val popular = parseMusicTracks(json.optJSONArray("popularTracks"))
                    val albums = buildList {
                        json.optJSONArray("albums")?.let { arr ->
                            for (i in 0 until arr.length()) {
                                val a = arr.optJSONObject(i) ?: continue
                                add(
                                    MusicAlbum(
                                        id = a.optString("id").ifBlank { "alb-$i" },
                                        title = a.optString("title"),
                                        artist = a.optString("artist").ifBlank { artist.name },
                                        coverUrl = a.optString("coverUrl"),
                                        year = a.optString("year"),
                                        artistId = cleanId,
                                        albumType = a.optString("albumType").ifBlank { "Album" }
                                    )
                                )
                            }
                        }
                    }
                    if (popular.isNotEmpty() || albums.isNotEmpty()) {
                        return MusicArtistDetails(
                            id = json.optString("id").ifBlank { cleanId },
                            name = json.optString("name").ifBlank { artist.name },
                            imageUrl = json.optString("imageUrl").ifBlank { artist.imageUrl },
                            monthlyListeners = json.optString("monthlyListeners"),
                            followers = json.optString("followers"),
                            bio = json.optString("bio"),
                            popularTracks = popular,
                            albums = albums
                        )
                    }
                } catch (_: Exception) {
                }
            }
        }
        val catalog = if (artist.name.isNotBlank()) searchMusicCatalog(artist.name) else MusicSearchPayload()
        return MusicArtistDetails(
            id = artist.id,
            name = artist.name,
            imageUrl = artist.imageUrl.ifBlank { catalog.songs.firstOrNull()?.coverUrl.orEmpty() },
            popularTracks = catalog.songs.take(20),
            albums = catalog.albums.take(15)
        )
    }

    suspend fun getMusicPlaylistDetails(id: String): MusicPlaylist? {
        val cleanId = id.trim()
        if (cleanId.isBlank()) return null
        val body = getText("${baseUrl()}/api/music/playlist?id=${encode(cleanId)}", 20) ?: return null
        return try {
            val json = JSONObject(body)
            val tracks = parseMusicTracks(json.optJSONArray("tracks"))
            MusicPlaylist(
                id = json.optString("id").ifBlank { cleanId },
                title = json.optString("title").ifBlank { "Playlist" },
                creator = json.optString("creator").ifBlank { "Official playlist" },
                coverUrl = json.optString("coverUrl"),
                trackCount = json.optInt("trackCount", tracks.size),
                tracks = tracks
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchMusic(query: String): List<MusicTrack> =
        searchMusicCatalog(query).songs

    suspend fun getMusicRadioRecommendations(
        track: MusicTrack,
        excludeIds: List<String> = emptyList()
    ): List<MusicTrack> {
        val params = buildString {
            append("trackId=${encode(track.id)}")
            append("&title=${encode(track.title)}")
            append("&artist=${encode(track.artist)}")
            append("&album=${encode(track.album)}")
            append("&language=${encode(track.language)}")
            if (track.genre.isNotBlank()) append("&genre=${encode(track.genre)}")
            if (track.mood.isNotBlank()) append("&mood=${encode(track.mood)}")
            if (excludeIds.isNotEmpty()) append("&excludeIds=${encode(excludeIds.distinct().take(40).joinToString(","))}")
        }
        val body = getText("${baseUrl()}/api/music/radio?$params", 22) ?: return emptyList()
        return try {
            val json = JSONObject(body)
            val detectedGenre = json.optString("genre", track.genre)
            val detectedMood = json.optString("mood", track.mood)
            parseMusicTracks(json.optJSONArray("tracks")).map { candidate ->
                candidate.copy(
                    genre = candidate.genre.ifBlank { detectedGenre },
                    mood = candidate.mood.ifBlank { detectedMood }
                )
            }.filterNot { it.id == track.id }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun resolveMusicStream(
        track: MusicTrack,
        audioQuality: String = "MAX",
        forceRefresh: Boolean = false,
        skipYoutube: Boolean = false
    ): ResolvedMusicStream? {
        val exactAudioUrl = track.audioUrl.trim()
        val isLocalFile = exactAudioUrl.startsWith("content://", ignoreCase = true) ||
            exactAudioUrl.startsWith("file://", ignoreCase = true)
        if (!forceRefresh && isLocalFile) {
            return ResolvedMusicStream(
                url = exactAudioUrl,
                durationSec = track.durationSec,
                sourceType = "local"
            )
        }
        if (!forceRefresh &&
            !skipYoutube &&
            isPlayableMusicUrl(exactAudioUrl) &&
            YouTubePlayerExtractor.extractVideoId(exactAudioUrl) == null
        ) {
            return ResolvedMusicStream(
                url = exactAudioUrl,
                durationSec = track.durationSec,
                sourceType = "direct"
            )
        }

        // 1. Race on-device YouTube InnerTube and direct JioSaavn 320kbps AAC in parallel so songs start fast
        val racedPrimary: ResolvedMusicStream? = coroutineScope {
            val ytJob = if (!skipYoutube) {
                async {
                    runCatching {
                        YouTubePlayerExtractor.resolveByMetadata(
                            track = track,
                            audioQuality = audioQuality,
                            forceRefresh = forceRefresh
                        )
                    }.getOrNull()
                }
            } else null
            val saavnJob = async {
                runCatching { resolveJioSaavnDirectAudio(track, audioQuality) }.getOrNull()
            }

            if (ytJob == null) {
                saavnJob.await()
            } else {
                val saavnResult = saavnJob.await()
                if (saavnResult != null) {
                    val ytQuick = withTimeoutOrNull(350L) { ytJob.await() }
                    ytQuick ?: saavnResult
                } else {
                    ytJob.await()
                }
            }
        }
        if (racedPrimary != null) {
            return racedPrimary
        }

        // 1b. Direct Audius fallback
        resolveAudiusDirectAudio(track)?.let { return it }

        // 2. Backend resolve-stream fallback (only when all direct on-device extractors returned null)
        val ytHintId = YouTubePlayerExtractor.extractVideoId(track.id)
            ?: YouTubePlayerExtractor.extractVideoId(exactAudioUrl)
            ?: ""
        val url = buildString {
            append("${baseUrl()}/api/music/resolve-stream")
            append("?title=${encode(track.title)}")
            append("&artist=${encode(track.artist)}")
            append("&duration=${track.durationSec.coerceAtLeast(0)}")
            append("&quality=${encode(audioQuality)}")
            if (ytHintId.isNotBlank()) append("&videoId=${encode(ytHintId)}")
            if (forceRefresh) append("&forceRefresh=1")
            if (skipYoutube) append("&skipYoutube=1")
        }
        val body = getText(url, 10)
        if (!body.isNullOrBlank()) {
            try {
                val json = JSONObject(body)
                val serverDur = json.optInt("duration", 0).coerceAtLeast(track.durationSec)
                val serverMime = json.optString("mimeType", "").substringBefore(';').trim()
                val serverSource = json.optString("sourceType", "server").ifBlank { "server" }
                val serverHeaders = buildMap<String, String> {
                    val hObj = json.optJSONObject("headers")
                    if (hObj != null) {
                        val keys = hObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = hObj.optString(k)
                            if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                        }
                    }
                }
                val direct = json.optString("audioUrl320").ifBlank {
                    json.optString("directAudioUrl").ifBlank {
                        json.optString("mediaUrl").ifBlank {
                            json.optString("audioUrl160").ifBlank {
                                json.optString("audioUrl")
                            }
                        }
                    }
                }
                val resolved = resolveServerUrl(direct)
                if (isPlayableMusicUrl(resolved)) {
                    return ResolvedMusicStream(
                        url = resolved,
                        mimeType = serverMime,
                        durationSec = serverDur,
                        sourceType = serverSource,
                        headers = serverHeaders
                    )
                }
                if (!skipYoutube) {
                    val ytIds = json.optJSONArray("youtubeIds")
                    val ytCandidate = ytIds?.optString(0)?.takeIf { it.isNotBlank() }
                        ?: YouTubePlayerExtractor.extractVideoId(direct)
                    if (!ytCandidate.isNullOrBlank()) {
                        YouTubePlayerExtractor.resolveDirectAudio(
                            videoId = ytCandidate,
                            audioQuality = audioQuality,
                            preferVideoClients = track.isVideo,
                            forceRefresh = forceRefresh
                        )?.let { stream ->
                            return if (stream.durationSec > 0) stream else stream.copy(durationSec = serverDur)
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        return exactAudioUrl.takeIf { isPlayableMusicUrl(it) }?.let {
            ResolvedMusicStream(url = it, durationSec = track.durationSec, sourceType = "fallback")
        }
    }

    private suspend fun resolveJioSaavnOnDevice(
        track: MusicTrack,
        audioQuality: String
    ): ResolvedMusicStream? = withContext(Dispatchers.IO) {
        val cleanTitle = track.title
            .replace(Regex("""\s*[\(\[]\s*(?:feat|ft|official|lyric|video|audio|remix|version|live|remaster|from|soundtrack|explicit|clean)[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+[-–—]\s+(?:official|lyric|audio|video|from|remaster).*$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { track.title }
        val primaryArtist = track.artist.split(Regex("""\s*(?:,|&)\s*""")).firstOrNull().orEmpty().trim()
        val queries = listOf("$cleanTitle $primaryArtist".trim(), cleanTitle).filter { it.isNotBlank() }.distinct()
        val badTerms = listOf(
            "karaoke", "instrumental", "nightcore", "slowed", "reverb",
            "8d", "ringtone", "tribute", "originally performed", "cover", "lofi", "lo-fi"
        )
        val wantFull = "${track.title} ${track.artist}".lowercase(Locale.ROOT)
        val wt = cleanTitle.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        val wa = primaryArtist.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        val ua = PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT

        var bestEnc = ""
        var bestDur = 0
        var bestScore = Int.MIN_VALUE

        for (q in queries) {
            try {
                val req = Request.Builder()
                    .url("https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=web6dot0&n=10&q=${encode(q)}")
                    .header("User-Agent", ua)
                    .header("Accept", "application/json")
                    .build()
                val body = client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) null else res.body?.string()
                } ?: continue
                val results = JSONObject(body).optJSONArray("results") ?: continue
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val more = item.optJSONObject("more_info") ?: continue
                    val enc = more.optString("encrypted_media_url").trim()
                    if (enc.isBlank()) continue
                    val cTitleRaw = item.optString("title")
                        .replace("&quot;", "\"")
                        .replace("&#039;", "'")
                        .replace("&amp;", "&")
                    val cSubRaw = item.optString("subtitle")
                    val cFull = "$cTitleRaw $cSubRaw".lowercase(Locale.ROOT)
                    val ct = cTitleRaw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
                    val ca = cSubRaw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
                    val cDur = more.optString("duration").toIntOrNull() ?: 0

                    var score = 0
                    if (wt.isNotBlank() && ct == wt) score += 100
                    else if (wt.isNotBlank() && ct.startsWith(wt)) score += 75
                    else if (wt.isNotBlank() && ct.contains(wt)) score += 55
                    else {
                        val tokens = wt.split(' ').filter { it.length > 1 }
                        val cSet = ca.split(' ').toSet() + ct.split(' ').toSet()
                        if (tokens.isNotEmpty()) score += (tokens.count { it in cSet } * 45) / tokens.size
                    }
                    if (wa.isNotBlank() && ca.contains(wa)) score += 45
                    if (track.durationSec > 20 && cDur > 20) {
                        val diff = kotlin.math.abs(track.durationSec - cDur)
                        if (diff <= 4) score += 30
                        else if (diff <= 12) score += 18
                        else if (diff > 60) score -= 35
                    }
                    for (bad in badTerms) {
                        if (cFull.contains(bad) && !wantFull.contains(bad)) score -= 80
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestEnc = enc
                        bestDur = cDur
                    }
                }
                if (bestScore >= 120) break
            } catch (_: Exception) {
            }
        }

        if (bestEnc.isBlank() || bestScore < 30) return@withContext null

        val decrypted = runCatching {
            val cipher = javax.crypto.Cipher.getInstance("DES/ECB/PKCS5Padding")
            val keySpec = javax.crypto.spec.SecretKeySpec("38346591".toByteArray(StandardCharsets.UTF_8), "DES")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, keySpec)
            val decoded = Base64.decode(bestEnc, Base64.DEFAULT)
            String(cipher.doFinal(decoded), StandardCharsets.UTF_8).trim()
        }.getOrNull()?.takeIf { it.startsWith("http", ignoreCase = true) } ?: return@withContext null

        val qUpper = audioQuality.uppercase(Locale.ROOT)
        val suffixOrder = when (qUpper) {
            "LOW" -> listOf("_96.mp4", "_160.mp4")
            "MED" -> listOf("_160.mp4", "_96.mp4", "_320.mp4")
            else -> listOf("_320.mp4", "_160.mp4", "_96.mp4")
        }
        val candidates = (suffixOrder.map { decrypted.replace(Regex("_(96|160|320)\\.mp4", RegexOption.IGNORE_CASE), it) } + decrypted).distinct()
        val headers = mapOf("User-Agent" to ua)
        for (candUrl in candidates) {
            val ok = runCatching {
                val probe = Request.Builder()
                    .url(candUrl)
                    .header("User-Agent", ua)
                    .header("Range", "bytes=0-1023")
                    .build()
                client.newCall(probe).execute().use { res ->
                    val ct = res.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                    (res.code == 200 || res.code == 206) && !ct.contains("text/html")
                }
            }.getOrDefault(false)
            if (ok) {
                return@withContext ResolvedMusicStream(
                    url = candUrl,
                    mimeType = "audio/mp4",
                    durationSec = bestDur.coerceAtLeast(track.durationSec),
                    sourceType = "jiosaavn-device",
                    headers = headers
                )
            }
        }
        null
    }

    suspend fun resolveMusicAudioUrl(track: MusicTrack): String? =
        resolveMusicStream(track)?.url

    private fun isPlayableMusicUrl(url: String): Boolean {
        val clean = url.trim()
        return (clean.startsWith("http", ignoreCase = true) ||
            clean.startsWith("content://", ignoreCase = true) ||
            clean.startsWith("file://", ignoreCase = true)) &&
            !clean.contains("preview", ignoreCase = true) &&
            !clean.contains("youtube.com/embed", ignoreCase = true) &&
            !clean.contains("youtu.be/", ignoreCase = true)
    }

    private fun parseTtmlSeconds(raw: String?): Double {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return 0.0
        if (clean.contains(':')) {
            val parts = clean.split(':').mapNotNull { it.toDoubleOrNull() }
            return when (parts.size) {
                3 -> parts[0] * 3600.0 + parts[1] * 60.0 + parts[2]
                2 -> parts[0] * 60.0 + parts[1]
                else -> 0.0
            }
        }
        return clean.removeSuffix("s").toDoubleOrNull() ?: 0.0
    }

    private fun parseDirectTtmlLyrics(ttml: String, providerName: String = "BetterLyrics"): MusicLyricsData? {
        if (!ttml.contains("<p", ignoreCase = true)) return null
        val pRegex = Regex("<p\\b([^>]*)>([\\s\\S]*?)</p>", RegexOption.IGNORE_CASE)
        val spanRegex = Regex("<span\\b([^>]*)>([\\s\\S]*?)</span>", RegexOption.IGNORE_CASE)
        val attrBegin = Regex("begin=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val attrEnd = Regex("end=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val attrAgent = Regex("ttm:agent=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val attrLang = Regex("xml:lang=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val tagStrip = Regex("<[^>]+>")
        val language = attrLang.find(ttml)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

        var hasWordSync = false
        var nonCjkJoinedCount = 0
        val parsedLines = mutableListOf<SyncedLyricLine>()
        for (pm in pRegex.findAll(ttml)) {
            val pAttrs = pm.groupValues[1]
            val pBody = pm.groupValues[2]
            val lineStartMs = (parseTtmlSeconds(attrBegin.find(pAttrs)?.groupValues?.getOrNull(1)) * 1000.0).toLong().coerceAtLeast(0L)
            val lineEndMsRaw = (parseTtmlSeconds(attrEnd.find(pAttrs)?.groupValues?.getOrNull(1)) * 1000.0).toLong()
            val lineEndMs = if (lineEndMsRaw > lineStartMs) lineEndMsRaw else null
            val singer = attrAgent.find(pAttrs)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            val isBg = pAttrs.contains("role=\"x-bg\"", true) ||
                pAttrs.contains("role=\"background\"", true) ||
                pAttrs.contains("itunes:key=\"x\"", true)

            val words = mutableListOf<LyricWord>()
            var prevEndIdx = 0
            var prevHadTrailingSpace = false
            for (sm in spanRegex.findAll(pBody)) {
                val sAttrs = sm.groupValues[1]
                val rawInner = sm.groupValues[2].replace(tagStrip, "")
                val wordText = rawInner.trim()
                val between = pBody.substring(prevEndIdx, sm.range.first).replace(tagStrip, "")
                val spaceBefore = words.isNotEmpty() &&
                    (prevHadTrailingSpace || between.any { it.isWhitespace() } || rawInner.firstOrNull()?.isWhitespace() == true)
                prevEndIdx = sm.range.last + 1
                prevHadTrailingSpace = rawInner.lastOrNull()?.isWhitespace() == true
                if (wordText.isBlank()) continue

                if (words.isNotEmpty()) {
                    val prev = words.last()
                    words[words.lastIndex] = prev.copy(hasTrailingSpace = spaceBefore)
                    if (!spaceBefore && prev.text.any { it in 'a'..'z' || it in 'A'..'Z' } && wordText.any { it in 'a'..'z' || it in 'A'..'Z' }) {
                        nonCjkJoinedCount++
                    }
                }

                val wStartMs = attrBegin.find(sAttrs)?.groupValues?.getOrNull(1)
                    ?.let { (parseTtmlSeconds(it) * 1000.0).toLong().coerceAtLeast(0L) }
                    ?: lineStartMs
                val wEndMsRaw = attrEnd.find(sAttrs)?.groupValues?.getOrNull(1)
                    ?.let { (parseTtmlSeconds(it) * 1000.0).toLong() }
                    ?: lineEndMs
                words.add(
                    LyricWord(
                        text = wordText,
                        timeMs = wStartMs,
                        endTimeMs = wEndMsRaw?.takeIf { it > wStartMs },
                        spaceBefore = if (words.isEmpty()) false else spaceBefore,
                        hasTrailingSpace = false
                    )
                )
            }
            val cleanText = if (words.isNotEmpty()) {
                hasWordSync = true
                buildString {
                    words.forEachIndexed { idx, w ->
                        append(w.text)
                        if (idx < words.lastIndex && w.hasTrailingSpace) append(' ')
                    }
                }
            } else {
                pBody.replace(tagStrip, "").replace(Regex("\\s+"), " ").trim()
            }
            if (cleanText.isNotBlank()) {
                parsedLines.add(
                    SyncedLyricLine(
                        timeMs = lineStartMs,
                        text = cleanText,
                        endTimeMs = lineEndMs,
                        words = words,
                        singer = singer,
                        isBackground = isBg
                    )
                )
            }
        }
        val sorted = parsedLines.sortedBy { it.timeMs }
        if (sorted.isEmpty()) return null
        val gran = when {
            !hasWordSync -> "line"
            ttml.contains("itunes:timing=\"Syllable\"", true) || nonCjkJoinedCount >= 2 -> "syllable"
            else -> "word"
        }
        return MusicLyricsData(
            synced = true,
            lines = sorted,
            plainLyrics = sorted.joinToString("\n") { it.text },
            hasWordSync = hasWordSync,
            provider = providerName,
            granularity = gran,
            language = language
        )
    }

    private fun parseLyricsPlusJson(jsonStr: String): MusicLyricsData? {
        return try {
            val root = JSONObject(jsonStr)
            val arr = root.optJSONArray("lyrics") ?: return null
            if (arr.length() == 0) return null
            val outLines = mutableListOf<SyncedLyricLine>()
            var detectedWordSync = false
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val startMs = item.optLong("time", 0L).coerceAtLeast(0L)
                val durMs = item.optLong("duration", 0L)
                val endMs = if (durMs > 0L) startMs + durMs else null
                val elem = item.optJSONObject("element")
                val singer = elem?.optString("singer")?.takeIf { it.isNotBlank() && it != "null" }
                val isBg = elem?.optBoolean("isBackground", false) == true
                val syllArr = item.optJSONArray("syllabus")
                val words = mutableListOf<LyricWord>()
                if (syllArr != null && syllArr.length() > 0) {
                    var prevTrailingSpace = false
                    for (si in 0 until syllArr.length()) {
                        val sObj = syllArr.optJSONObject(si) ?: continue
                        val rawText = sObj.optString("text")
                        val trimmed = rawText.trim()
                        val spaceBefore = words.isNotEmpty() && (prevTrailingSpace || rawText.firstOrNull()?.isWhitespace() == true)
                        prevTrailingSpace = rawText.lastOrNull()?.isWhitespace() == true
                        if (trimmed.isBlank()) continue
                        if (words.isNotEmpty()) {
                            val prev = words.last()
                            words[words.lastIndex] = prev.copy(hasTrailingSpace = spaceBefore)
                        }
                        val wtMs = sObj.optLong("time", startMs).coerceAtLeast(0L)
                        val wDurMs = sObj.optLong("duration", 0L)
                        words.add(
                            LyricWord(
                                text = trimmed,
                                timeMs = wtMs,
                                endTimeMs = if (wDurMs > 0L) wtMs + wDurMs else null,
                                spaceBefore = if (words.isEmpty()) false else spaceBefore,
                                hasTrailingSpace = false
                            )
                        )
                    }
                }
                if (words.isNotEmpty()) detectedWordSync = true
                val lineText = item.optString("text").trim().ifBlank {
                    buildString {
                        words.forEachIndexed { idx, w ->
                            append(w.text)
                            if (idx < words.lastIndex && w.hasTrailingSpace) append(' ')
                        }
                    }
                }
                if (lineText.isNotBlank()) {
                    outLines.add(
                        SyncedLyricLine(
                            timeMs = startMs,
                            text = lineText,
                            endTimeMs = endMs,
                            words = words,
                            singer = singer,
                            isBackground = isBg
                        )
                    )
                }
            }
            val declaredType = root.optString("type").lowercase()
            val language = root.optJSONObject("metadata")?.optString("language")?.takeIf { it.isNotBlank() && it != "null" }
            val gran = when {
                !detectedWordSync -> "line"
                declaredType.contains("syllable") -> "syllable"
                else -> "word"
            }
            if (outLines.isEmpty()) null
            else MusicLyricsData(
                synced = true,
                lines = outLines.sortedBy { it.timeMs },
                plainLyrics = outLines.joinToString("\n") { it.text },
                hasWordSync = detectedWordSync,
                provider = "LyricsPlus",
                granularity = gran,
                language = language
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getMusicLyrics(track: MusicTrack): MusicLyricsData = coroutineScope {
        val cleanTitle = track.title
            .replace(Regex("""\s*[\(\[]\s*(?:feat|ft|official|lyric|video|audio|remix|version|live|remaster|from|soundtrack|explicit|clean)[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+[-–—]\s+(?:official|lyric|audio|video|from|remaster).*$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { track.title }
        val primaryArtist = track.artist.split(Regex("""\s*(?:,|&)\s*""")).firstOrNull().orEmpty().trim()
        val durParam = if (track.durationSec > 0) "&duration=${track.durationSec}" else ""
        val albumParam = if (track.album.isNotBlank()) "&album=${encode(track.album)}" else ""

        // Query backend (races Paxsenix, BetterLyrics, Unison, LyricsPlus, LrcLib, KuGou)
        // plus direct on-device BetterLyrics, Unison & rotating LyricsPlus mirrors concurrently
        val backendDeferred = async {
            val url = "${baseUrl()}/api/music/lyrics?track=${encode(track.title)}&artist=${encode(track.artist)}&id=${encode(track.id)}$durParam$albumParam"
            val body = getText(url, 8) ?: return@async null
            try {
                val json = JSONObject(body)
                val syncedFlag = json.optBoolean("synced", false)
                val hasWordSyncFlag = json.optBoolean("hasWordSync", false)
                val providerName = json.optString("provider", "")
                val granStr = json.optString("granularity", if (hasWordSyncFlag) "word" else if (syncedFlag) "line" else "plain")
                val langStr = json.optString("language").takeIf { it.isNotBlank() && it != "null" }
                var detectedWordSync = hasWordSyncFlag
                val parsedLines = buildList {
                    val arr = json.optJSONArray("lines")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val tSec = obj.optDouble("time", 0.0)
                            val tMs = (tSec * 1000.0).toLong().coerceAtLeast(0L)
                            val endSec = if (obj.has("endTime") && !obj.isNull("endTime")) obj.optDouble("endTime", -1.0) else -1.0
                            val endMs = if (endSec > tSec) (endSec * 1000.0).toLong() else null
                            val text = obj.optString("text").trim()
                            val singer = obj.optString("singer").takeIf { it.isNotBlank() && it != "null" }
                            val isBg = obj.optBoolean("isBackground", false)
                            val translit = obj.optString("transliteration").takeIf { it.isNotBlank() && it != "null" }
                            val wordsList = buildList {
                                val wArr = obj.optJSONArray("words")
                                if (wArr != null) {
                                    for (wIdx in 0 until wArr.length()) {
                                        val wObj = wArr.optJSONObject(wIdx) ?: continue
                                        val wText = wObj.optString("text").trim()
                                        if (wText.isBlank()) continue
                                        val wtSec = wObj.optDouble("time", tSec)
                                        val wEndSec = if (wObj.has("endTime") && !wObj.isNull("endTime")) wObj.optDouble("endTime", -1.0) else -1.0
                                        val spaceBefore = if (wObj.has("spaceBefore") && !wObj.isNull("spaceBefore")) {
                                            wObj.optBoolean("spaceBefore", true)
                                        } else {
                                            wIdx > 0
                                        }
                                        val trailingSpace = if (wObj.has("hasTrailingSpace") && !wObj.isNull("hasTrailingSpace")) {
                                            wObj.optBoolean("hasTrailingSpace", false)
                                        } else {
                                            false
                                        }
                                        add(
                                            LyricWord(
                                                text = wText,
                                                timeMs = (wtSec * 1000.0).toLong().coerceAtLeast(0L),
                                                endTimeMs = if (wEndSec > wtSec) (wEndSec * 1000.0).toLong() else null,
                                                spaceBefore = if (wIdx == 0) false else spaceBefore,
                                                hasTrailingSpace = trailingSpace
                                            )
                                        )
                                    }
                                }
                            }
                            if (wordsList.isNotEmpty()) detectedWordSync = true
                            if (text.isNotBlank()) {
                                add(
                                    SyncedLyricLine(
                                        timeMs = tMs,
                                        text = text,
                                        endTimeMs = endMs,
                                        words = wordsList,
                                        singer = singer,
                                        isBackground = isBg,
                                        transliteration = translit
                                    )
                                )
                            }
                        }
                    }
                }
                val plain = json.optString("plainLyrics").ifBlank { json.optString("lyrics") }.takeIf { it.isNotBlank() }
                MusicLyricsData(
                    synced = syncedFlag && parsedLines.isNotEmpty(),
                    lines = parsedLines,
                    plainLyrics = plain,
                    hasWordSync = detectedWordSync,
                    provider = providerName,
                    granularity = granStr,
                    language = langStr
                )
            } catch (_: Exception) {
                null
            }
        }

        val boiduDeferred = async {
            val boiduUrl = buildString {
                append("https://lyrics-api.boidu.dev/getLyrics?s=${encode(cleanTitle)}&a=${encode(primaryArtist)}")
                if (track.durationSec > 0) append("&d=${track.durationSec}")
                if (track.album.isNotBlank()) append("&al=${encode(track.album)}")
            }
            val raw = getText(boiduUrl, 5) ?: return@async null
            try {
                val ttml = JSONObject(raw).optString("ttml")
                if (ttml.isNotBlank()) parseDirectTtmlLyrics(ttml, "BetterLyrics") else null
            } catch (_: Exception) {
                null
            }
        }

        val unisonDeferred = async {
            val unisonUrl = buildString {
                append("https://unison.boidu.dev/getLyrics?s=${encode(cleanTitle)}&a=${encode(primaryArtist)}")
                if (track.durationSec > 0) append("&d=${track.durationSec}")
                if (track.album.isNotBlank()) append("&al=${encode(track.album)}")
            }
            val raw = getText(unisonUrl, 5) ?: return@async null
            try {
                val obj = JSONObject(raw)
                val ttml = obj.optString("ttml").ifBlank { obj.optString("lyrics") }
                if (ttml.contains("<p", true)) parseDirectTtmlLyrics(ttml, "Unison") else null
            } catch (_: Exception) {
                null
            }
        }

        val lyricsPlusDeferred = async {
            val mirrors = listOf(
                "https://lyricsplus.binimum.org",
                "https://lyricsplus.atomix.one",
                "https://lyricsplus-seven.vercel.app",
                "https://lyricsplus.prjktla.workers.dev",
                "https://lyrics-plus-backend.vercel.app"
            )
            val query = buildString {
                append("/v2/lyrics/get?title=${encode(cleanTitle)}&artist=${encode(primaryArtist)}")
                if (track.durationSec > 0) append("&duration=${track.durationSec}")
                if (track.album.isNotBlank()) append("&album=${encode(track.album)}")
                append("&source=apple,lyricsplus,musixmatch,spotify,musixmatch-word")
            }
            for (mirror in mirrors) {
                val raw = getText("$mirror$query", 4) ?: continue
                val parsed = parseLyricsPlusJson(raw)
                if (parsed != null && parsed.lines.isNotEmpty()) return@async parsed
            }
            null
        }

        fun rankScore(d: MusicLyricsData): Int {
            val base = when (d.granularity.lowercase()) {
                "syllable" -> 400
                "word" -> 300
                "line" -> 200
                else -> if (d.hasWordSync) 300 else if (d.synced) 200 else 100
            }
            val bonus = when (d.provider.lowercase()) {
                "paxsenix" -> 40
                "betterlyrics" -> 32
                "unison" -> 28
                "lyricsplus" -> 24
                "lrclib" -> 18
                "kugou" -> 12
                else -> 0
            }
            return base + bonus
        }

        fun isDurationCompatible(d: MusicLyricsData?): Boolean {
            if (d == null || d.lines.isEmpty()) return false
            if (track.durationSec <= 45) return true
            val lastMs = d.lines.maxOfOrNull { it.endTimeMs ?: it.timeMs } ?: return false
            val lastSec = lastMs / 1000.0
            // Reject wildly wrong lyrics whose timeline ends far past the song or under 35% of the song length
            if (lastSec > track.durationSec + 35.0) return false
            if (track.durationSec >= 120 && lastSec < track.durationSec * 0.35) return false
            return true
        }

        val lrclibDeferred = async {
            fun norm(raw: String): String = raw.lowercase(Locale.ROOT)
                .replace(Regex("""\s*[\(\[].*?[\)\]]"""), " ")
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

            val targetTitleNorm = norm(cleanTitle)
            val targetArtistNorm = norm(primaryArtist)
            val targetTitleTokens = targetTitleNorm.split(' ').filter { it.length > 1 }
            val wantInstrumental = "${track.title} ${track.artist}".contains("instrumental", ignoreCase = true)
            val badVariantTerms = listOf("karaoke", "cover", "slowed", "reverb", "nightcore", "8d", "remix", "live", "tribute", "sped up")
            val wantFull = "${track.title} ${track.artist}".lowercase(Locale.ROOT)

            fun pickBestLrcObj(searchRaw: String): JSONObject? {
                val arr = runCatching { JSONArray(searchRaw) }.getOrNull() ?: return null
                var bestObj: JSONObject? = null
                var bestScore = Int.MIN_VALUE
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (o.optBoolean("instrumental", false) && !wantInstrumental) continue
                    val tRaw = o.optString("trackName").ifBlank { o.optString("name") }
                    val aRaw = o.optString("artistName")
                    val candDur = o.optDouble("duration", 0.0).toInt()
                    val tNorm = norm(tRaw)
                    val aNorm = norm(aRaw)
                    val fullLow = "$tRaw $aRaw".lowercase(Locale.ROOT)

                    // Strip common "Artist - Title" format returned by some LRCLIB entries
                    val strippedTitle = if (tRaw.contains(" - ")) norm(tRaw.substringAfter(" - ")) else tNorm

                    var score = 0
                    when {
                        targetTitleNorm.isNotBlank() && (tNorm == targetTitleNorm || strippedTitle == targetTitleNorm) -> score += 100
                        targetTitleNorm.isNotBlank() && (tNorm.contains(targetTitleNorm) || strippedTitle.contains(targetTitleNorm)) -> score += 70
                        targetTitleTokens.isNotEmpty() -> {
                            val matched = targetTitleTokens.count { tNorm.contains(it) }
                            if (matched == 0) continue
                            score += (matched * 55) / targetTitleTokens.size
                        }
                        else -> continue
                    }

                    if (targetArtistNorm.isNotBlank()) {
                        val aTokens = targetArtistNorm.split(' ').filter { it.length > 1 }
                        val artistMatches = aNorm.contains(targetArtistNorm) ||
                            tNorm.contains(targetArtistNorm) ||
                            (aTokens.isNotEmpty() && aTokens.any { aNorm.contains(it) })
                        if (artistMatches) score += 50 else score -= 25
                    }

                    // Strict duration check prevents loading lyrics from a completely different song/edit!
                    if (track.durationSec > 30 && candDur > 30) {
                        val diff = kotlin.math.abs(track.durationSec - candDur)
                        score += when {
                            diff <= 3 -> 55
                            diff <= 8 -> 30
                            diff <= 15 -> 5
                            else -> -90
                        }
                    }

                    for (bad in badVariantTerms) {
                        if (fullLow.contains(bad) && !wantFull.contains(bad)) score -= 85
                    }
                    if (!o.optString("syncedLyrics").isNullOrBlank() && o.optString("syncedLyrics") != "null") score += 20
                    if (score > bestScore) {
                        bestScore = score
                        bestObj = o
                    }
                }
                return if (bestScore >= 55) bestObj else null
            }

            // Try exact /api/get first ONLY if we have track duration, otherwise score /api/search candidates
            val exactRaw = if (track.durationSec > 30) {
                getText("https://lrclib.net/api/get?track_name=${encode(cleanTitle)}&artist_name=${encode(primaryArtist)}$durParam$albumParam", 5)
            } else null
            val chosenObj = exactRaw?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?.takeIf { !(it.optBoolean("instrumental", false) && !wantInstrumental) }
                ?: getText("https://lrclib.net/api/search?track_name=${encode(cleanTitle)}&artist_name=${encode(primaryArtist)}", 5)
                    ?.let(::pickBestLrcObj)
                ?: getText("https://lrclib.net/api/search?q=${encode("$cleanTitle $primaryArtist".trim())}", 5)
                    ?.let(::pickBestLrcObj)
                ?: return@async null

            runCatching {
                val obj = chosenObj
                val syncedStr = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                val plainStr = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
                if (!syncedStr.isNullOrBlank()) {
                    val lrcRegex = Regex("^\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]\\s*(.*)$")
                    val linesOut = buildList {
                        syncedStr.lines().forEach { line ->
                            val m = lrcRegex.find(line.trim()) ?: return@forEach
                            val mm = m.groupValues[1].toLongOrNull() ?: 0L
                            val ss = m.groupValues[2].toLongOrNull() ?: 0L
                            val fracRaw = m.groupValues[3]
                            val fracMs = when (fracRaw.length) {
                                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                                3 -> fracRaw.toLongOrNull() ?: 0L
                                else -> 0L
                            }
                            val txt = m.groupValues[4].trim()
                            if (txt.isNotBlank()) {
                                add(SyncedLyricLine(timeMs = mm * 60_000L + ss * 1_000L + fracMs, text = txt))
                            }
                        }
                    }.sortedBy { it.timeMs }
                    if (linesOut.isNotEmpty()) {
                        MusicLyricsData(
                            synced = true,
                            lines = linesOut,
                            plainLyrics = plainStr ?: linesOut.joinToString("\n") { it.text },
                            hasWordSync = false,
                            provider = "LRCLIB",
                            granularity = "line"
                        )
                    } else null
                } else if (!plainStr.isNullOrBlank()) {
                    MusicLyricsData(
                        synced = false,
                        lines = emptyList(),
                        plainLyrics = plainStr,
                        hasWordSync = false,
                        provider = "LRCLIB",
                        granularity = "plain"
                    )
                } else null
            }.getOrNull()
        }

        val results = listOfNotNull(
            boiduDeferred.await(),
            unisonDeferred.await(),
            lyricsPlusDeferred.await(),
            lrclibDeferred.await(),
            backendDeferred.await()
        )
        val bestSynced = results
            .filter { isDurationCompatible(it) }
            .maxByOrNull { rankScore(it) }
        if (bestSynced != null) return@coroutineScope bestSynced

        val fallbackSynced = results
            .filter { it.lines.isNotEmpty() }
            .maxByOrNull { rankScore(it) }
        if (fallbackSynced != null) return@coroutineScope fallbackSynced

        results.firstOrNull { !it.plainLyrics.isNullOrBlank() } ?: MusicLyricsData()
    }

    private fun decryptJioSaavnMediaUrl(encryptedBase64: String): String? {
        return runCatching {
            val keyBytes = "38346591".toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "DES"))
            val decoded = String(cipher.doFinal(Base64.decode(encryptedBase64, Base64.DEFAULT)), Charsets.UTF_8).trim()
            if (decoded.startsWith("http://", true) || decoded.startsWith("https://", true)) decoded else null
        }.getOrNull()
    }

    private suspend fun resolveJioSaavnDirectAudio(track: MusicTrack, audioQuality: String): ResolvedMusicStream? =
        resolveJioSaavnOnDevice(track, audioQuality)

    private suspend fun resolveAudiusDirectAudio(track: MusicTrack): ResolvedMusicStream? = withContext(Dispatchers.IO) {
        val cleanTitle = track.title.replace(Regex("""\s*[\(\[].*?[\)\]]"""), "").trim().ifBlank { track.title }
        val primaryArtist = track.artist.split(Regex("""\s*(?:,|&)\s*""")).firstOrNull().orEmpty().trim()
        val query = "$cleanTitle $primaryArtist".trim()
        if (query.isBlank()) return@withContext null
        val targetTitleNorm = cleanTitle.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        val targetArtistNorm = primaryArtist.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        val wantFull = "${track.title} ${track.artist}".lowercase(Locale.ROOT)
        val badTerms = listOf("remix", "cover", "karaoke", "slowed", "reverb", "nightcore", "8d", "flip", "edit", "bootleg")

        val raw = getText("https://discoveryprovider.audius.co/v1/tracks/search?query=${encode(query)}&app_name=AVOPLAY", 5) ?: return@withContext null
        runCatching<ResolvedMusicStream?> {
            val arr = JSONObject(raw).optJSONArray("data") ?: return@runCatching null
            var bestId = ""
            var bestDur = 0
            var bestScore = Int.MIN_VALUE
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("id").trim()
                if (id.isBlank()) continue
                val cTitle = item.optString("title").trim()
                val cArtist = item.optJSONObject("user")?.optString("name").orEmpty().trim()
                val cDur = item.optInt("duration", 0)
                val ct = cTitle.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
                val ca = cArtist.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
                val full = "$ct $ca"
                var score = 0
                if (targetTitleNorm.isNotBlank() && ct == targetTitleNorm) score += 100
                else if (targetTitleNorm.isNotBlank() && ct.contains(targetTitleNorm)) score += 65
                else continue
                if (targetArtistNorm.isNotBlank() && (ca.contains(targetArtistNorm) || ct.contains(targetArtistNorm))) score += 45
                if (track.durationSec > 30 && cDur > 30) {
                    val diff = kotlin.math.abs(track.durationSec - cDur)
                    score += when {
                        diff <= 4 -> 35
                        diff <= 12 -> 20
                        diff > 45 -> -60
                        else -> -15
                    }
                }
                for (bad in badTerms) {
                    if (full.contains(bad) && !wantFull.contains(bad)) score -= 85
                }
                if (score > bestScore) {
                    bestScore = score
                    bestId = id
                    bestDur = cDur
                }
            }
            if (bestId.isBlank() || bestScore < 70) return@runCatching null
            ResolvedMusicStream(
                url = "https://discoveryprovider.audius.co/v1/tracks/$bestId/stream?app_name=AVOPLAY",
                mimeType = "audio/mpeg",
                durationSec = bestDur.coerceAtLeast(track.durationSec),
                sourceType = "audius",
                headers = mapOf("User-Agent" to PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT)
            )
        }.getOrNull()
    }

    // ==================== SKIP INTRO / OUTRO (ANISKIP + INTRODB) ====================

    private val skipCache = java.util.concurrent.ConcurrentHashMap<String, SkipSegmentsResult>()

    suspend fun fetchSkipSegments(
        title: String,
        isAnime: Boolean,
        season: Int,
        episode: Int,
        durationSec: Int,
        imdbId: String?
    ): SkipSegmentsResult = withContext(Dispatchers.IO) {
        if (episode <= 0) return@withContext SkipSegmentsResult()
        val cacheKey = "${imdbId.orEmpty()}|${title.lowercase(Locale.ROOT)}|$isAnime|s$season|e$episode"
        skipCache[cacheKey]?.let { return@withContext it }

        var introSeg: SkipSegment? = null
        var outroSeg: SkipSegment? = null
        var recapSeg: SkipSegment? = null

        // 1. Anime: AniSkip API (crowd-sourced OP/ED timestamps via MAL ID from Jikan)
        if (isAnime && title.isNotBlank()) {
            runCatching {
                val cleanTitle = title.replace(Regex("""\s*\(\d{4}\)\s*$"""), "").trim()
                val jikanRaw = getText("https://api.jikan.moe/v4/anime?q=${encode(cleanTitle)}&limit=3", 6)
                val malId = if (!jikanRaw.isNullOrBlank()) {
                    val data = JSONObject(jikanRaw).optJSONArray("data")
                    var picked = 0
                    if (data != null) {
                        for (i in 0 until data.length()) {
                            val obj = data.optJSONObject(i) ?: continue
                            val id = obj.optInt("mal_id", 0)
                            if (id <= 0) continue
                            val tEn = obj.optString("title_english").lowercase(Locale.ROOT)
                            val tDef = obj.optString("title").lowercase(Locale.ROOT)
                            val want = cleanTitle.lowercase(Locale.ROOT)
                            if (tEn == want || tDef == want) {
                                picked = id
                                break
                            }
                            if (picked == 0) picked = id
                        }
                    }
                    picked
                } else 0

                if (malId > 0) {
                    val lenParam = if (durationSec in 60..18000) "&episodeLength=$durationSec" else ""
                    val aniskipUrl = "https://api.aniskip.com/v2/skip-times/$malId/$episode?types[]=op&types[]=ed&types[]=recap$lenParam"
                    val raw = getText(aniskipUrl, 6)
                    if (!raw.isNullOrBlank()) {
                        val root = JSONObject(raw)
                        if (root.optBoolean("found", false)) {
                            val arr = root.optJSONArray("results")
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val entry = arr.optJSONObject(i) ?: continue
                                    val type = entry.optString("skipType").lowercase(Locale.ROOT)
                                    val interval = entry.optJSONObject("interval") ?: continue
                                    val sMs = (interval.optDouble("startTime", -1.0) * 1000.0).toLong()
                                    val eMs = (interval.optDouble("endTime", -1.0) * 1000.0).toLong()
                                    if (sMs >= 0L && eMs > sMs + 3_000L) {
                                        when (type) {
                                            "op" -> if (introSeg == null) introSeg = SkipSegment(sMs, eMs, "intro", "AniSkip")
                                            "ed" -> if (outroSeg == null) outroSeg = SkipSegment(sMs, eMs, "outro", "AniSkip")
                                            "recap" -> if (recapSeg == null) recapSeg = SkipSegment(sMs, eMs, "recap", "AniSkip")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. TV Shows (and Anime fallback): IntroDB crowd-sourced segments API
        if ((introSeg == null || outroSeg == null) && !imdbId.isNullOrBlank() && imdbId.startsWith("tt", true)) {
            runCatching {
                val url = "https://api.introdb.app/segments?imdb_id=${encode(imdbId.trim())}&season=${season.coerceAtLeast(1)}&episode=$episode"
                val raw = getText(url, 6)
                if (!raw.isNullOrBlank()) {
                    val root = JSONObject(raw)
                    fun parseObj(obj: JSONObject?, kind: String): SkipSegment? {
                        if (obj == null) return null
                        val sMs = obj.optLong("start_ms", (obj.optDouble("start_sec", -1.0) * 1000.0).toLong())
                        val eMs = obj.optLong("end_ms", (obj.optDouble("end_sec", -1.0) * 1000.0).toLong())
                        return if (sMs >= 0L && eMs > sMs + 3_000L) SkipSegment(sMs, eMs, kind, "IntroDB") else null
                    }
                    if (introSeg == null) introSeg = parseObj(root.optJSONObject("intro"), "intro")
                    if (outroSeg == null) outroSeg = parseObj(root.optJSONObject("outro"), "outro")
                    if (recapSeg == null) recapSeg = parseObj(root.optJSONObject("recap"), "recap")
                }
            }
        }

        val result = SkipSegmentsResult(intro = introSeg, outro = outroSeg, recap = recapSeg)
        if (result.intro != null || result.outro != null || result.recap != null) {
            skipCache[cacheKey] = result
        }
        result
    }

    // ==================== ONLINE SUBTITLE SEARCH (OPENSUBTITLES REST) ====================

    suspend fun searchOnlineSubtitles(
        imdbId: String?,
        mediaType: MediaType,
        season: Int,
        episode: Int,
        title: String,
        languageIso: String = "eng"
    ): List<OnlineSubtitleOption> = withContext(Dispatchers.IO) {
        val cleanImdb = imdbId?.trim()?.lowercase(Locale.ROOT)?.removePrefix("tt")?.filter { it.isDigit() }.orEmpty()
        val langPart = if (languageIso.isNotBlank() && !languageIso.equals("all", true)) "sublanguageid-$languageIso/" else ""
        val urls = buildList {
            if (cleanImdb.isNotBlank()) {
                val padded = cleanImdb.padStart(7, '0')
                if (mediaType == MediaType.TV && season > 0 && episode > 0) {
                    add("https://rest.opensubtitles.org/search/${langPart}imdbid-$padded/season-$season/episode-$episode")
                    if (langPart.isNotEmpty()) {
                        add("https://rest.opensubtitles.org/search/imdbid-$padded/season-$season/episode-$episode")
                    }
                } else {
                    add("https://rest.opensubtitles.org/search/${langPart}imdbid-$padded")
                    if (langPart.isNotEmpty()) {
                        add("https://rest.opensubtitles.org/search/imdbid-$padded")
                    }
                }
            }
            val cleanQuery = title.replace(Regex("""\s*\(\d{4}\)\s*$"""), "").trim()
            if (cleanQuery.isNotBlank()) {
                val qEnc = encode(cleanQuery)
                if (mediaType == MediaType.TV && season > 0 && episode > 0) {
                    add("https://rest.opensubtitles.org/search/episode-$episode/query-$qEnc/season-$season/${langPart.trimEnd('/')}")
                } else {
                    add("https://rest.opensubtitles.org/search/query-$qEnc/${langPart.trimEnd('/')}")
                }
            }
        }

        val collected = LinkedHashMap<String, OnlineSubtitleOption>()
        for (url in urls) {
            val cleanUrl = url.trimEnd('/')
            val raw = runCatching {
                val req = Request.Builder()
                    .url(cleanUrl)
                    .header("User-Agent", "TemporaryUserAgent")
                    .header("X-User-Agent", "TemporaryUserAgent")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) null else res.body?.string()
                }
            }.getOrNull() ?: continue

            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("IDSubtitleFile").ifBlank { o.optString("IDSubtitle") }.trim()
                    val dl = o.optString("SubDownloadLink").trim()
                    if (id.isBlank() || dl.isBlank()) continue
                    val fileName = o.optString("SubFileName").ifBlank { "Subtitle $id.srt" }.trim()
                    val fmt = o.optString("SubFormat", "srt").lowercase(Locale.ROOT).ifBlank { "srt" }
                    val langName = o.optString("LanguageName", "English").ifBlank { "Unknown" }
                    val iso = o.optString("ISO639", "en").ifBlank { "en" }
                    val downloads = o.optString("SubDownloadsCnt").toIntOrNull() ?: 0
                    val rating = o.optString("SubRating", "")
                    collected.putIfAbsent(
                        id,
                        OnlineSubtitleOption(
                            id = id,
                            fileName = fileName,
                            language = langName,
                            languageCode = iso,
                            format = fmt,
                            downloadUrl = dl,
                            isGzip = dl.endsWith(".gz", true),
                            downloads = downloads,
                            rating = rating
                        )
                    )
                }
            }
            if (collected.size >= 10) break
        }
        collected.values
            .sortedWith(
                compareByDescending<OnlineSubtitleOption> { it.languageCode.equals("en", true) }
                    .thenByDescending { it.downloads }
            )
            .take(25)
    }

    suspend fun downloadSubtitleText(url: String, isGzip: Boolean): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TemporaryUserAgent")
                .header("X-User-Agent", "TemporaryUserAgent")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body ?: return@use null
                val bytes = if (isGzip || url.endsWith(".gz", true)) {
                    java.util.zip.GZIPInputStream(body.byteStream()).use { it.readBytes() }
                } else {
                    body.bytes()
                }
                String(bytes, StandardCharsets.UTF_8).removePrefix("\uFEFF")
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun shiftSubtitleTimestamps(rawText: String, offsetMs: Long): String {
        if (offsetMs == 0L) return rawText
        val srtLine = Regex("""(\d{2}):(\d{2}):(\d{2})([,.])(\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})([,.])(\d{3})""")
        fun formatTs(totalMs: Long, sep: String): String {
            val clamped = totalMs.coerceAtLeast(0L)
            val hh = clamped / 3_600_000L
            val mm = (clamped % 3_600_000L) / 60_000L
            val ss = (clamped % 60_000L) / 1_000L
            val ms = clamped % 1_000L
            return "%02d:%02d:%02d%s%03d".format(hh, mm, ss, sep, ms)
        }
        return srtLine.replace(rawText) { m ->
            val sMs = m.groupValues[1].toLong() * 3_600_000L +
                m.groupValues[2].toLong() * 60_000L +
                m.groupValues[3].toLong() * 1_000L +
                m.groupValues[5].toLong() + offsetMs
            val eMs = m.groupValues[6].toLong() * 3_600_000L +
                m.groupValues[7].toLong() * 60_000L +
                m.groupValues[8].toLong() * 1_000L +
                m.groupValues[10].toLong() + offsetMs
            val sSep = m.groupValues[4]
            val eSep = m.groupValues[9]
            "${formatTs(sMs, sSep)} --> ${formatTs(eMs, eSep)}"
        }
    }

    // ==================== PROVIDER HEALTH & SERVER STATUS ====================

    suspend fun checkProvidersHealth(providers: List<ProviderConfig>): Map<String, ProviderHealthEntry> = coroutineScope {
        if (providers.isEmpty()) return@coroutineScope emptyMap()
        // Zero-backend direct on-device parallel health probe (no Render POST required)
        val sem = Semaphore(8)
        providers.map { p ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    val rawManifest = p.manifestUrl.trim()
                    val isRelative = rawManifest.startsWith("/")
                    val targetUrl = if (isRelative) resolveServerUrl(rawManifest) else rawManifest
                    val startMs = System.currentTimeMillis()
                    val probeResult = runCatching {
                        val req = Request.Builder()
                            .url(targetUrl)
                            .header("Accept", "application/json,text/plain,*/*")
                            .header("User-Agent", PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT)
                            .build()
                        clientTimeout5s.newCall(req).execute().use { res ->
                            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                            val bodyPrefix = runCatching { res.peekBody(2048L).string() }.getOrDefault("")
                            val status = when {
                                res.isSuccessful && (bodyPrefix.contains("{") || bodyPrefix.contains("[") || bodyPrefix.contains("#EXT", true)) -> "online"
                                res.code in 200..399 -> "degraded"
                                res.code == 403 || res.code == 429 -> "degraded"
                                else -> "offline"
                            }
                            ProviderHealthEntry(
                                key = p.id,
                                status = status,
                                latencyMs = latency,
                                detail = "HTTP ${res.code}"
                            )
                        }
                    }.getOrElse { err ->
                        ProviderHealthEntry(
                            key = p.id,
                            status = "offline",
                            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                            detail = err.javaClass.simpleName
                        )
                    }
                    p.id to probeResult
                }
            }
        }.awaitAll().toMap()
    }

    suspend fun testServerHealth(candidateUrl: String): Pair<Boolean, Long> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        var clean = candidateUrl.trim().trimEnd('/')
        if (clean.isBlank()) return@withContext false to -1L
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            clean = "https://$clean"
        }
        val healthUrl = "$clean/api/health"

        fun isHealthyJson(raw: String?): Boolean {
            if (raw.isNullOrBlank()) return false
            return runCatching { JSONObject(raw).optBoolean("ok", false) }.getOrDefault(false) ||
                raw.replace(" ", "").contains("\"ok\":true", ignoreCase = true)
        }

        // First attempt: fast shared client (HTTP/2 + configured DNS)
        val firstBody = getText(healthUrl, 8)
        if (isHealthyJson(firstBody)) {
            return@withContext true to (System.currentTimeMillis() - start)
        }

        // Fallback attempt: HTTP/1.1 with fresh socket & relaxed timeout for mobile carriers / proxies that stall HTTP/2
        val retryClient = client.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(10L, TimeUnit.SECONDS)
            .readTimeout(12L, TimeUnit.SECONDS)
            .build()
        val retryBody = try {
            val req = Request.Builder()
                .url(healthUrl)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT)
                .build()
            retryClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
        val elapsed = System.currentTimeMillis() - start
        if (isHealthyJson(retryBody)) {
            true to elapsed
        } else {
            false to elapsed
        }
    }
}
