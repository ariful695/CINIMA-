package com.ariful.euthopiar.downloads

import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.util.Base64
import com.ariful.euthopiar.NativePlayerActivity
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Universal High-Speed App-Vault Download Engine.
 *
 * - Stores ALL temp chunks and completed files strictly inside app-private storage (`filesDir/downloads/<jobId>/`).
 * - Never writes to public phone storage (`Movies/`, `Downloads/`, or external MediaStore).
 * - Implements HTTP/2 pooled OkHttp client, 5-step detection, adaptive parallelism, work-stealing chunk splitting,
 *   If-Range resume safety, HLS AES-128 parallel segments + live recording, DASH parallel tracks + MediaMuxer muxing,
 *   and ICY/SHOUTcast audio recording.
 */
class UniversalDownloadEngine private constructor(private val appContext: Context) {

    companion object {
        @Volatile
        private var INSTANCE: UniversalDownloadEngine? = null

        fun getInstance(context: Context): UniversalDownloadEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: UniversalDownloadEngine(context.applicationContext).also { INSTANCE = it }
            }
        }

        private const val IO_BUFFER_BYTES = 256 * 1024 // 256 KB buffer for peak disk/network throughput
        private const val MIN_CHUNK_SIZE = 2L * 1024L * 1024L // 2 MB floor per Range chunk for faster multi-segment start
        private const val MAX_CHUNK_SIZE_NORMAL = 12L * 1024L * 1024L // 12 MB chunk sizing for large movies
        private const val MAX_CHUNK_SIZE_TURBO = 20L * 1024L * 1024L // 20 MB chunk sizing for high-speed links
        private const val MAX_SPLIT_THRESHOLD = 1024L * 1024L // Split unfinished range if > 1 MB left
        private const val MIN_MULTI_CONN_SIZE = 8L * 1024L * 1024L // Route >= 8 MB files to parallel Range workers; keep < 8 MB single-stream
        private const val MAX_RETRIES_PER_PIECE = 6
        private const val UI_EMIT_INTERVAL_MS = 250L // Max 4 updates/sec
        private const val PERSIST_INTERVAL_MS = 1200L
        private const val SPEED_HISTORY_POINTS = 32
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Root strictly inside app-private internal filesDir (NOT public phone storage!)
    val vaultRootDir: File = File(appContext.filesDir, "downloads").apply { mkdirs() }
    private val stateFile = File(vaultRootDir, "_jobs_state.json")
    private val settingsFile = File(vaultRootDir, "_settings.json")

    private val downloadDispatcher: okhttp3.Dispatcher by lazy {
        okhttp3.Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 24
        }
    }

    // Reuse shared playback client interceptors (pre-signed redirect header stripping, cookies, DoH DNS)
    // with HTTP/2 + HTTP/1.1 ALPN so progressive Range workers and parallel HLS/DASH pipelines both saturate bandwidth.
    val httpClient: OkHttpClient = PlayerPlaybackNetworking.playbackHttpClient.newBuilder()
        .dispatcher(downloadDispatcher)
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(64, 5, TimeUnit.MINUTES))
        .dns(PlayerPlaybackNetworking.playbackDns)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val torrentLocalHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    private val fastProbeClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val manifestHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(11, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val jobsLock = Mutex()
    private val activeRunners = ConcurrentHashMap<String, Job>()
    private val cancellingRunners = ConcurrentHashMap<String, Job>()
    private val activeCallsByJob = ConcurrentHashMap<String, CopyOnWriteArrayList<Call>>()
    private val activeRunTokens = ConcurrentHashMap<String, Long>()
    private val activeChunkSnapshots = ConcurrentHashMap<String, () -> Pair<Long, List<DownloadChunk>>>()
    private val nextRunToken = AtomicLong(1L)
    private val liveStopFlags = ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicBoolean>()
    private val bestConnectionsPerHost = ConcurrentHashMap<String, Int>()
    private val hlsKeyCache = ConcurrentHashMap<String, ByteArray>()
    private val jobsById = linkedMapOf<String, DownloadJob>()

    // Global token-bucket rate limiter state
    private val tokenLock = Any()
    private var tokenAvailableBytes = 0.0
    private var tokenLastRefillNs = System.nanoTime()

    private val _jobs = MutableStateFlow<List<DownloadJob>>(emptyList())
    val jobs: StateFlow<List<DownloadJob>> = _jobs.asStateFlow()

    private val _settings = MutableStateFlow(DownloadEngineSettings())
    val settings: StateFlow<DownloadEngineSettings> = _settings.asStateFlow()

    private val _storageStats = MutableStateFlow(VaultStorageStats())
    val storageStats: StateFlow<VaultStorageStats> = _storageStats.asStateFlow()

    private val _aggregateSpeedHistory = MutableStateFlow<List<Long>>(List(SPEED_HISTORY_POINTS) { 0L })
    val aggregateSpeedHistory: StateFlow<List<Long>> = _aggregateSpeedHistory.asStateFlow()

    @Volatile
    private var thermalLevel = 0 // 0=normal, 1=moderate, 2=severe

    @Volatile
    private var lastUiEmitMs = 0L

    @Volatile
    private var lastPersistMs = 0L

    init {
        loadSettings()
        loadJobsAndRecover()
        registerThermalWatcher()
        startTelemetryLoop()
        scheduleQueue()
    }

    private fun isCurrentRun(jobId: String, runToken: Long): Boolean {
        return runToken == 0L || activeRunTokens[jobId] == runToken
    }

    private fun cancelActiveCallsForJob(jobId: String) {
        val list = activeCallsByJob[jobId] ?: return
        list.forEach { call -> runCatching { call.cancel() } }
        list.clear()
    }

    private inline fun <T> executeTrackedCall(
        jobId: String?,
        runToken: Long,
        client: OkHttpClient,
        request: Request,
        block: (Response) -> T
    ): T {
        if (jobId != null && !isCurrentRun(jobId, runToken)) {
            throw CancellationException("Download job stopped")
        }
        val call = client.newCall(request)
        val bucket = jobId?.let { id ->
            activeCallsByJob.getOrPut(id) { CopyOnWriteArrayList() }.also { it.add(call) }
        }
        try {
            if (jobId != null && !isCurrentRun(jobId, runToken)) {
                call.cancel()
                throw CancellationException("Download job stopped")
            }
            return call.execute().use(block)
        } finally {
            bucket?.remove(call)
        }
    }

    data class ProbedSourceInfo(
        val type: DownloadSourceType,
        val resolvedUrl: String,
        val contentLength: Long,
        val supportsRanges: Boolean,
        val variants: List<DownloadVariant>,
        val errorMessage: String? = null
    )

    private fun strongEtagOrNull(etag: String): String? {
        val clean = etag.trim()
        if (clean.isBlank()) return null
        if (clean.startsWith("W/", ignoreCase = true)) return null
        return clean
    }

    private fun decodeProxyHeadersParam(rawParam: String?): Map<String, String> {
        val param = rawParam?.trim().orEmpty()
        if (param.isBlank()) return emptyMap()
        return runCatching {
            val normalized = param.replace('-', '+').replace('_', '/')
            val padded = normalized + "=".repeat((4 - (normalized.length % 4)) % 4)
            val json = String(Base64.decode(padded, Base64.DEFAULT), Charsets.UTF_8)
            val obj = JSONObject(json)
            val out = linkedMapOf<String, String>()
            obj.keys().forEach { key ->
                val v = obj.optString(key, "").trim()
                if (key.isNotBlank() && v.isNotBlank()) out[key.trim()] = v
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun isValidQueueUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("http://", true) ||
            trimmed.startsWith("https://", true) ||
            trimmed.startsWith("inbuilt-torrent://", true) ||
            trimmed.startsWith("magnet:", true)
    }

    private fun unwrapProxyUrlAndHeaders(
        rawUrl: String,
        headers: Map<String, String>
    ): Pair<String, Map<String, String>> {
        var curUrl = rawUrl.trim()
        val mergedHeaders = linkedMapOf<String, String>()
        val (_, initHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(curUrl, headers)
        mergedHeaders.putAll(initHeaders)

        repeat(2) {
            val (parsedUrl, parsedHdrs) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(curUrl, emptyMap())
            parsedHdrs.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank() && mergedHeaders.keys.none { it.equals(k, ignoreCase = true) }) {
                    mergedHeaders[k] = v
                }
            }
            if (!parsedUrl.contains("/api/stream-proxy", true) && !parsedUrl.contains("/api/proxy", true)) {
                curUrl = parsedUrl
                return@repeat
            }
            val proxyUri = runCatching { Uri.parse(parsedUrl) }.getOrNull()
            if (proxyUri != null && proxyUri.isHierarchical) {
                fun putIfMissing(headerName: String, value: String?) {
                    val clean = value?.trim().orEmpty()
                    if (clean.isNotBlank() && mergedHeaders.keys.none { it.equals(headerName, ignoreCase = true) }) {
                        mergedHeaders[headerName] = clean
                    }
                }
                decodeProxyHeadersParam(proxyUri.getQueryParameter("h")).forEach { (k, v) ->
                    putIfMissing(k, v)
                }
                putIfMissing("Referer", proxyUri.getQueryParameter("referer"))
                putIfMissing("Origin", proxyUri.getQueryParameter("origin"))
                putIfMissing("Cookie", proxyUri.getQueryParameter("cookie"))
                putIfMissing(
                    "User-Agent",
                    proxyUri.getQueryParameter("ua")
                        ?: proxyUri.getQueryParameter("userAgent")
                        ?: proxyUri.getQueryParameter("user-agent")
                )
                val target = proxyUri.getQueryParameter("url")
                    ?: proxyUri.getQueryParameter("target")
                if (!target.isNullOrBlank() && isValidQueueUrl(target)) {
                    curUrl = target.trim()
                    return@repeat
                }
            }
            curUrl = parsedUrl
            return@repeat
        }
        return curUrl to PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
    }

    suspend fun probeSourceForQualityPicker(
        url: String,
        headers: Map<String, String>
    ): ProbedSourceInfo = withContext(Dispatchers.IO) {
        val (cleanUrl, cleanHeaders) = unwrapProxyUrlAndHeaders(url, headers)
        if (cleanUrl.isBlank()) {
            return@withContext ProbedSourceInfo(DownloadSourceType.UNKNOWN, cleanUrl, -1L, false, emptyList(), "Invalid URL")
        }
        val fallbackHint = ProbedSourceInfo(
            type = DownloadDetector.quickDetectHint(cleanUrl),
            resolvedUrl = cleanUrl,
            contentLength = -1L,
            supportsRanges = false,
            variants = emptyList()
        )
        withTimeoutOrNull(9_500L) {
            val detection = runCatching { DownloadDetector.detect(fastProbeClient, cleanUrl, cleanHeaders) }.getOrNull()
                ?: return@withTimeoutOrNull fallbackHint
            var finalUrl = detection.finalUrl.ifBlank { cleanUrl }
            if (detection.errorCode != null) {
                return@withTimeoutOrNull ProbedSourceInfo(
                    type = detection.type,
                    resolvedUrl = finalUrl,
                    contentLength = -1L,
                    supportsRanges = false,
                    variants = emptyList(),
                    errorMessage = detection.errorMessage
                )
            }
            val variants = when (detection.type) {
                DownloadSourceType.HLS -> {
                    val res = fetchTextWithResult(finalUrl, cleanHeaders)
                    finalUrl = res.finalUrl.ifBlank { finalUrl }
                    val parsed = res.body?.let { DownloadParsers.parseHlsPlaylist(it, finalUrl) }
                    if (parsed is HlsPlaylistResult.Master) parsed.variants else emptyList()
                }
                DownloadSourceType.DASH -> {
                    val res = fetchTextWithResult(finalUrl, cleanHeaders)
                    finalUrl = res.finalUrl.ifBlank { finalUrl }
                    val manifest = res.body?.let { DownloadParsers.parseDashManifest(it, finalUrl) }
                    manifest?.variants.orEmpty()
                }
                else -> emptyList()
            }
            ProbedSourceInfo(
                type = detection.type,
                resolvedUrl = finalUrl,
                contentLength = detection.contentLength,
                supportsRanges = detection.supportsRanges,
                variants = variants
            )
        } ?: fallbackHint
    }

    private fun registerThermalWatcher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
                thermalLevel = mapThermal(pm.currentThermalStatus)
                pm.addThermalStatusListener(appContext.mainExecutor) { status ->
                    thermalLevel = mapThermal(status)
                }
            }
        }
    }

    private fun mapThermal(status: Int): Int = when {
        status >= PowerManager.THERMAL_STATUS_SEVERE -> 2
        status >= PowerManager.THERMAL_STATUS_MODERATE -> 1
        else -> 0
    }

    private fun startTelemetryLoop() {
        scope.launch {
            while (isActive) {
                delay(1000L)
                val snapshot = synchronized(jobsById) { jobsById.values.toList() }
                val totalSpeed = snapshot.filter { it.state.isRunning }.sumOf { it.speedBps }
                val hist = _aggregateSpeedHistory.value.toMutableList()
                hist.add(totalSpeed)
                while (hist.size > SPEED_HISTORY_POINTS) hist.removeAt(0)
                _aggregateSpeedHistory.value = hist
                refreshStorageStats(snapshot)
            }
        }
    }

    fun refreshStorageStats(snapshot: List<DownloadJob> = _jobs.value) {
        runCatching {
            val used = computeDirectorySize(vaultRootDir)
            val stat = StatFs(appContext.filesDir.absolutePath)
            val free = stat.availableBytes
            val total = stat.totalBytes
            _storageStats.value = VaultStorageStats(
                vaultUsedBytes = used,
                appFreeBytes = free,
                appTotalBytes = total,
                completedCount = snapshot.count { it.state == DownloadState.COMPLETED },
                activeCount = snapshot.count { it.state.isActive }
            )
        }
    }

    private fun computeDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val cur = stack.removeFirst()
            if (cur.isFile) {
                if (cur.name != "_jobs_state.json" && cur.name != "_settings.json") {
                    total += cur.length()
                }
            } else {
                cur.listFiles()?.forEach { stack.add(it) }
            }
        }
        return total
    }

    fun updateSettings(transform: (DownloadEngineSettings) -> DownloadEngineSettings) {
        val next = transform(_settings.value)
        _settings.value = next.copy(maxConcurrentJobs = next.maxConcurrentJobs.coerceIn(1, 4))
        persistSettings()
        scheduleQueue()
    }

    fun enqueueUrl(
        url: String,
        title: String = "",
        headers: Map<String, String> = emptyMap(),
        audioOnly: Boolean = false,
        turboMode: Boolean = _settings.value.turboMode,
        meta: DownloadMediaMeta = DownloadMediaMeta(),
        autoPickBestQuality: Boolean = false,
        selectedVariantId: String? = null,
        selectedVariantLabel: String = "",
        fallbackSources: List<DownloadFallbackSource> = emptyList()
    ): String {
        val (cleanUrl, cleanHeaders) = unwrapProxyUrlAndHeaders(url, headers)
        val cleanedFallbacks = fallbackSources
            .map { fb ->
                val (fbUrl, fbHeaders) = unwrapProxyUrlAndHeaders(fb.url, fb.headers)
                DownloadFallbackSource(url = fbUrl, headers = fbHeaders)
            }
            .filter { isValidQueueUrl(it.url) && it.url != cleanUrl }
            .distinctBy { it.url.substringBefore('#').trim() }
            .take(8)
        val id = "dl_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val jobDir = File(vaultRootDir, id).apply { mkdirs() }
        val guessedType = DownloadDetector.quickDetectHint(cleanUrl)
        val cleanTitle = title.trim().ifBlank {
            Uri.parse(cleanUrl).lastPathSegment?.substringBefore('?')?.substringBeforeLast('.')
                ?.replace(Regex("[_\\-.]+"), " ")
                ?.trim()
                ?.take(72)
                .orEmpty()
                .ifBlank { "Media Download" }
        }
        val resolvedVariantId = when {
            !selectedVariantId.isNullOrBlank() -> selectedVariantId
            autoPickBestQuality -> "__auto_best__"
            else -> null
        }
        val job = DownloadJob(
            id = id,
            sourceUrl = cleanUrl,
            resolvedUrl = cleanUrl,
            headers = cleanHeaders,
            fallbackSources = cleanedFallbacks,
            type = guessedType,
            title = cleanTitle,
            state = DownloadState.QUEUED,
            tempDir = jobDir.absolutePath,
            maxConnections = if (turboMode) 16 else 8,
            turboMode = turboMode,
            isAudioOnly = audioOnly,
            selectedVariantId = resolvedVariantId,
            selectedVariantLabel = selectedVariantLabel,
            meta = meta
        )
        putJob(job, forcePersist = true, forceEmit = true)
        scheduleQueue()
        return id
    }

    fun selectVariant(jobId: String, variantId: String) {
        val current = synchronized(jobsById) { jobsById[jobId] } ?: return
        val chosen = current.variants.firstOrNull { it.id == variantId } ?: return
        putJob(
            current.copy(
                selectedVariantId = chosen.id,
                selectedVariantLabel = chosen.label,
                state = DownloadState.QUEUED,
                errorCode = null,
                errorMessage = "",
                updatedAt = System.currentTimeMillis()
            ),
            forcePersist = true,
            forceEmit = true
        )
        scheduleQueue()
    }

    fun toggleTurboForJob(jobId: String) {
        val current = synchronized(jobsById) { jobsById[jobId] } ?: return
        val nextTurbo = !current.turboMode
        putJob(
            current.copy(
                turboMode = nextTurbo,
                maxConnections = if (nextTurbo) 32 else 16,
                activeLimitReason = if (nextTurbo) "Turbo mode enabled" else "Adaptive mode",
                updatedAt = System.currentTimeMillis()
            ),
            forcePersist = true,
            forceEmit = true
        )
    }

    fun pauseJob(jobId: String) {
        activeRunTokens.remove(jobId)
        val liveSnapshot = activeChunkSnapshots.remove(jobId)?.invoke()
        cancelActiveCallsForJob(jobId)
        val runner = activeRunners.remove(jobId)
        if (runner != null) {
            cancellingRunners[jobId] = runner
            runner.cancel()
        }
        val current = synchronized(jobsById) { jobsById[jobId] } ?: return
        if (current.state.isTerminal) return
        val updatedBytes = liveSnapshot?.first?.coerceAtLeast(current.bytesDone) ?: current.bytesDone
        val updatedChunks = liveSnapshot?.second?.takeIf { it.isNotEmpty() } ?: current.chunks
        putJob(
            current.copy(
                state = DownloadState.PAUSED,
                bytesDone = if (current.bytesTotal > 0L) updatedBytes.coerceAtMost(current.bytesTotal) else updatedBytes,
                chunks = updatedChunks,
                speedBps = 0L,
                etaSec = -1L,
                activeConnections = 0,
                activeLimitReason = "Paused",
                updatedAt = System.currentTimeMillis()
            ),
            forcePersist = true,
            forceEmit = true
        )
        scheduleQueue()
    }

    fun stopAndSaveLiveRecording(jobId: String) {
        liveStopFlags[jobId]?.set(true)
    }

    fun pauseAllActive() {
        val ids = synchronized(jobsById) { jobsById.values.filter { it.state.isActive }.map { it.id } }
        ids.forEach { pauseJob(it) }
    }

    fun resumeAllPaused() {
        val ids = synchronized(jobsById) { jobsById.values.filter { it.state == DownloadState.PAUSED }.map { it.id } }
        ids.forEach { resumeJob(it) }
    }

    fun retryAllFailed() {
        val ids = synchronized(jobsById) { jobsById.values.filter { it.state == DownloadState.FAILED }.map { it.id } }
        ids.forEach { retryJob(it) }
    }

    fun hasActiveOrCompletedEpisode(mediaId: Int, season: Int, episode: Int): Boolean {
        if (mediaId <= 0 || season <= 0 || episode <= 0) return false
        return synchronized(jobsById) {
            jobsById.values.any { j ->
                j.meta.mediaId == mediaId &&
                    j.meta.seasonNumber == season &&
                    j.meta.episodeNumber == episode &&
                    j.state !in setOf(DownloadState.CANCELED, DownloadState.FAILED)
            }
        }
    }

    fun findCompletedEpisodeFile(mediaId: Int, season: Int, episode: Int): File? {
        if (mediaId <= 0 || season <= 0 || episode <= 0) return null
        val candidate = synchronized(jobsById) {
            jobsById.values.firstOrNull { j ->
                j.state == DownloadState.COMPLETED &&
                    j.meta.mediaId == mediaId &&
                    j.meta.seasonNumber == season &&
                    j.meta.episodeNumber == episode &&
                    j.outputPath.isNotBlank()
            }
        } ?: return null
        val f = File(candidate.outputPath)
        return f.takeIf { it.exists() && it.isFile && it.length() > 512L * 1024L }
    }

    fun findCompletedMovieFile(mediaId: Int): File? {
        if (mediaId <= 0) return null
        val candidate = synchronized(jobsById) {
            jobsById.values.firstOrNull { j ->
                j.state == DownloadState.COMPLETED &&
                    j.meta.mediaId == mediaId &&
                    j.meta.mediaType == MediaType.MOVIE &&
                    j.outputPath.isNotBlank()
            }
        } ?: return null
        val f = File(candidate.outputPath)
        return f.takeIf { it.exists() && it.isFile && it.length() > 512L * 1024L }
    }

    fun findEpisodeDownloadJob(mediaId: Int, season: Int, episode: Int): DownloadJob? {
        if (mediaId <= 0 || season <= 0 || episode <= 0) return null
        return synchronized(jobsById) {
            jobsById.values
                .filter { j ->
                    j.meta.mediaId == mediaId &&
                        j.meta.seasonNumber == season &&
                        j.meta.episodeNumber == episode &&
                        j.state != DownloadState.CANCELED
                }
                .maxByOrNull { j ->
                    when (j.state) {
                        DownloadState.COMPLETED -> 4
                        DownloadState.DOWNLOADING, DownloadState.POSTPROCESSING, DownloadState.RESOLVING -> 3
                        DownloadState.QUEUED, DownloadState.DETECTING, DownloadState.PAUSED -> 2
                        else -> 1
                    }
                }
        }
    }

    fun findMovieDownloadJob(mediaId: Int): DownloadJob? {
        if (mediaId <= 0) return null
        return synchronized(jobsById) {
            jobsById.values
                .filter { j ->
                    j.meta.mediaId == mediaId &&
                        j.meta.mediaType == MediaType.MOVIE &&
                        j.state != DownloadState.CANCELED
                }
                .maxByOrNull { j ->
                    when (j.state) {
                        DownloadState.COMPLETED -> 4
                        DownloadState.DOWNLOADING, DownloadState.POSTPROCESSING, DownloadState.RESOLVING -> 3
                        DownloadState.QUEUED, DownloadState.DETECTING, DownloadState.PAUSED -> 2
                        else -> 1
                    }
                }
        }
    }

    /**
     * Deletes a completed offline TV/anime episode file once the user finishes watching it.
     */
    fun deleteCompletedEpisodeIfWatched(mediaId: Int, season: Int, episode: Int): Boolean {
        if (mediaId <= 0 || season <= 0 || episode <= 0) return false
        val ids = synchronized(jobsById) {
            jobsById.values
                .filter { j ->
                    j.state == DownloadState.COMPLETED &&
                        j.meta.mediaId == mediaId &&
                        j.meta.seasonNumber == season &&
                        j.meta.episodeNumber == episode
                }
                .map { it.id }
        }
        if (ids.isEmpty()) return false
        ids.forEach { deleteJob(it) }
        return true
    }

    /**
     * Queues all missing episodes of a season in the background by picking each episode's healthiest direct/P2P mirror.
     */
    fun enqueueSeasonBatch(
        targets: List<com.ariful.euthopiar.data.ServerPickerTarget>,
        repository: com.ariful.euthopiar.data.AvoRepository,
        onEpisodeQueued: (queued: Int, total: Int) -> Unit = { _, _ -> }
    ) {
        val pending = targets.filter { t ->
            val s = t.seasonNumber ?: 0
            val e = t.episodeNumber ?: 0
            t.item.id > 0 && s > 0 && e > 0 && !hasActiveOrCompletedEpisode(t.item.id, s, e)
        }
        if (pending.isEmpty()) {
            onEpisodeQueued(0, 0)
            return
        }
        val total = pending.size
        scope.launch(Dispatchers.IO) {
            var queuedCount = 0
            pending.forEach { t ->
                val s = t.seasonNumber ?: return@forEach
                val e = t.episodeNumber ?: return@forEach
                if (hasActiveOrCompletedEpisode(t.item.id, s, e)) {
                    queuedCount++
                    val snapCount = queuedCount
                    withContext(Dispatchers.Main) { onEpisodeQueued(snapCount, total) }
                    return@forEach
                }
                val collected = mutableListOf<com.ariful.euthopiar.data.StreamSource>()
                try {
                    withTimeoutOrNull(14_000L) {
                        repository.resolveStreamsProgressive(t).collect { batch ->
                            if (batch.sources.isNotEmpty()) {
                                val doneEarly = synchronized(collected) {
                                    val seen = collected.mapTo(HashSet()) { it.url }
                                    batch.sources.forEach { src ->
                                        if (seen.add(src.url)) collected.add(src)
                                    }
                                    val hasDirect = collected.any {
                                        !it.isP2P &&
                                            !it.url.startsWith("inbuilt-torrent://", true) &&
                                            !it.url.startsWith("magnet:", true) &&
                                            !it.format.equals("youtube", true) &&
                                            it.isReachable != false
                                    }
                                    hasDirect && collected.size >= 4
                                }
                                if (doneEarly) throw CancellationException("enough_season_candidates")
                            }
                        }
                    }
                } catch (c: CancellationException) {
                    if (c.message != "enough_season_candidates") throw c
                } catch (_: Throwable) {
                }
                val snapshot = synchronized(collected) { collected.toList() }
                if (snapshot.isNotEmpty()) {
                    val title = "${t.item.title} · S${s}E$e"
                    val id = enqueueBestHealthyDownload(
                        candidates = snapshot,
                        title = title,
                        meta = DownloadMediaMeta(
                            mediaId = t.item.id,
                            mediaType = t.item.mediaType,
                            posterPath = t.item.posterPath,
                            backdropPath = t.item.backdropPath,
                            seasonNumber = s,
                            episodeNumber = e,
                            episodeTitle = t.episodeTitle ?: title
                        ),
                        turboMode = _settings.value.turboMode
                    )
                    if (id != null) {
                        queuedCount++
                        val snapCount = queuedCount
                        withContext(Dispatchers.Main) { onEpisodeQueued(snapCount, total) }
                    }
                }
            }
            val finalCount = queuedCount
            withContext(Dispatchers.Main) { onEpisodeQueued(finalCount, total) }
        }
    }

    /**
     * Picks the healthiest non-circuit-broken direct stream first (falling back to top-seeded P2P torrent)
     * and attaches backup mirrors as automatic failover sources.
     */
    fun enqueueBestHealthyDownload(
        candidates: List<com.ariful.euthopiar.data.StreamSource>,
        title: String,
        meta: DownloadMediaMeta = DownloadMediaMeta(),
        turboMode: Boolean = _settings.value.turboMode
    ): String? {
        val usable = candidates.filter { src ->
            isValidQueueUrl(src.url) &&
                !src.format.equals("youtube", true) &&
                !src.url.contains("youtube.com", true) &&
                !src.url.contains("youtu.be", true) &&
                src.isReachable != false &&
                !com.ariful.euthopiar.engine.StreamAcceleratorEngine.isHostPersistentlyUnhealthy(src.url)
        }
        val pool = usable.ifEmpty { candidates.filter { isValidQueueUrl(it.url) && !it.format.equals("youtube", true) } }
        if (pool.isEmpty()) return null

        val ranked = pool.sortedWith(
            compareBy<com.ariful.euthopiar.data.StreamSource> { src ->
                val isP2p = src.isP2P || src.url.startsWith("inbuilt-torrent://", true) || src.url.startsWith("magnet:", true)
                val isRemux = src.url.contains("remux=1", true)
                when {
                    !isP2p && !isRemux && src.isReachable == true -> 0
                    !isP2p && !isRemux -> 1
                    isP2p && (src.seeders ?: 0) >= 8 -> 2
                    !isP2p && isRemux -> 3
                    isP2p -> 4
                    else -> 5
                }
            }
                .thenBy { com.ariful.euthopiar.engine.StreamAcceleratorEngine.computeFastStartPenalty(it) }
                .thenBy { it.responseMs ?: it.pingMs ?: Long.MAX_VALUE }
                .thenByDescending { it.seeders ?: 0 }
        )
        val primary = ranked.first()
        val fallbacks = ranked.drop(1).take(6).map {
            DownloadFallbackSource(url = it.url, headers = it.headers)
        }
        return enqueueUrl(
            url = primary.url,
            title = title,
            headers = primary.headers,
            turboMode = turboMode,
            meta = meta,
            autoPickBestQuality = true,
            fallbackSources = fallbacks
        )
    }

    /**
     * Silently queues the next TV/anime episode download in the background while watching the current one.
     */
    fun autoEnqueueNextEpisodeDownload(
        mediaId: Int,
        mediaType: MediaType,
        mediaTitle: String,
        season: Int,
        nextEpisode: Int,
        candidates: List<com.ariful.euthopiar.data.StreamSource>,
        posterPath: String? = null,
        backdropPath: String? = null
    ): String? {
        if (hasActiveOrCompletedEpisode(mediaId, season, nextEpisode)) return null
        val epTitle = "$mediaTitle · S${season}E$nextEpisode"
        val meta = DownloadMediaMeta(
            mediaId = mediaId,
            mediaType = mediaType,
            posterPath = posterPath,
            backdropPath = backdropPath,
            seasonNumber = season,
            episodeNumber = nextEpisode,
            episodeTitle = epTitle
        )
        return enqueueBestHealthyDownload(
            candidates = candidates,
            title = epTitle,
            meta = meta,
            turboMode = _settings.value.turboMode
        )
    }

    fun resumeJob(jobId: String) {
        val current = synchronized(jobsById) { jobsById[jobId] } ?: return
        if (current.state == DownloadState.COMPLETED) return
        putJob(
            current.copy(
                state = DownloadState.QUEUED,
                errorCode = null,
                errorMessage = "",
                speedBps = 0L,
                activeLimitReason = "Queued to resume",
                updatedAt = System.currentTimeMillis()
            ),
            forcePersist = true,
            forceEmit = true
        )
        scheduleQueue()
    }

    fun retryJob(jobId: String) {
        val current = synchronized(jobsById) { jobsById[jobId] } ?: return
        val resetDetection = current.errorCode in setOf(
            DownloadErrorCode.HTTP_4XX,
            DownloadErrorCode.MANIFEST_INVALID,
            DownloadErrorCode.UNSUPPORTED_SOURCE,
            DownloadErrorCode.VERIFY_FAILED
        )
        putJob(
            current.copy(
                state = DownloadState.QUEUED,
                resolvedUrl = if (resetDetection) current.sourceUrl else current.resolvedUrl,
                type = if (resetDetection) DownloadSourceType.UNKNOWN else current.type,
                etag = if (resetDetection) "" else current.etag,
                lastModified = if (resetDetection) "" else current.lastModified,
                supportsRanges = if (resetDetection) false else current.supportsRanges,
                chunks = if (resetDetection) emptyList() else current.chunks,
                bytesDone = if (resetDetection) 0L else current.bytesDone,
                bytesTotal = if (resetDetection) -1L else current.bytesTotal,
                errorCode = null,
                errorMessage = "",
                speedBps = 0L,
                etaSec = -1L,
                activeConnections = 0,
                updatedAt = System.currentTimeMillis()
            ),
            forcePersist = true,
            forceEmit = true
        )
        scheduleQueue()
    }

    fun deleteJob(jobId: String) {
        activeRunTokens.remove(jobId)
        activeChunkSnapshots.remove(jobId)
        liveStopFlags.remove(jobId)
        cancelActiveCallsForJob(jobId)
        val activeRunner = activeRunners.remove(jobId)?.apply { cancel() }
        val cancellingRunner = cancellingRunners.remove(jobId)?.apply { cancel() }
        val removed = synchronized(jobsById) { jobsById.remove(jobId) }
        if (removed != null) {
            scope.launch {
                // Wait for worker coroutines/HTTP sockets to close file handles before unlinking files
                withTimeoutOrNull(3_000L) {
                    runCatching { activeRunner?.join() }
                    runCatching { cancellingRunner?.join() }
                }
                cancelActiveCallsForJob(jobId)
                activeCallsByJob.remove(jobId)
                val dir = if (removed.tempDir.isNotBlank()) File(removed.tempDir) else File(vaultRootDir, jobId)
                runCatching { dir.deleteRecursively() }
                if (removed.outputPath.isNotBlank()) {
                    runCatching { File(removed.outputPath).delete() }
                }
                refreshStorageStats()
            }
            emitJobs(force = true)
            persistJobs(force = true)
        } else {
            activeCallsByJob.remove(jobId)
        }
        scheduleQueue()
    }

    fun clearFailedAndTemp() {
        val failedIds = synchronized(jobsById) {
            jobsById.values.filter { it.state == DownloadState.FAILED || it.state == DownloadState.CANCELED }.map { it.id }
        }
        failedIds.forEach { deleteJob(it) }
        scope.launch {
            val activeIds = synchronized(jobsById) { jobsById.keys.toSet() }
            vaultRootDir.listFiles()?.forEach { child ->
                if (child.isDirectory && child.name !in activeIds) {
                    runCatching { child.deleteRecursively() }
                }
            }
            refreshStorageStats()
        }
    }

    fun playCompletedJob(context: Context, job: DownloadJob): Boolean {
        val file = File(job.outputPath)
        if (!file.exists() || file.length() <= 0L) return false
        val format = when (job.containerExt.lowercase(Locale.US)) {
            "m3u8" -> "hls"
            "mp3", "aac", "m4a", "flac", "ogg", "opus" -> "progressive"
            else -> "progressive"
        }
        val title = if (job.meta.mediaType == MediaType.TV &&
            job.meta.seasonNumber != null &&
            job.meta.episodeNumber != null
        ) {
            "${job.title} · S${job.meta.seasonNumber} E${job.meta.episodeNumber}"
        } else {
            job.title
        }
        val intent = Intent(context, NativePlayerActivity::class.java).apply {
            putExtra("EXTRA_URL", Uri.fromFile(file).toString())
            putExtra("EXTRA_FORMAT", format)
            putExtra("EXTRA_TITLE", title)
            putExtra("EXTRA_IS_LIVE", false)
            putExtra("EXTRA_IS_OFFLINE", true)
            putExtra("EXTRA_SKIP_BG_DISCOVERY", true)
            putExtra("EXTRA_RESPECT_USER_SELECTION", true)
            putExtra("EXTRA_PROVIDER_NAME", "Offline Vault")
            putExtra("EXTRA_MEDIA_ID", job.meta.mediaId)
            putExtra("EXTRA_MEDIA_TYPE", job.meta.mediaType.value)
            putExtra("EXTRA_MEDIA_TITLE", job.title)
            putExtra("EXTRA_POSTER_PATH", job.meta.posterPath)
            putExtra("EXTRA_BACKDROP_PATH", job.meta.backdropPath)
            putExtra("EXTRA_SEASON_NUM", job.meta.seasonNumber ?: 0)
            putExtra("EXTRA_EPISODE_NUM", job.meta.episodeNumber ?: 0)
            putExtra("EXTRA_EPISODE_TITLE", job.meta.episodeTitle)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return true
    }

    private fun checkNetworkAllowed(): Pair<Boolean, String> {
        val cfg = _settings.value
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true to ""
        val active = cm.activeNetwork ?: return false to "Waiting for internet connection"
        val caps = cm.getNetworkCapabilities(active) ?: return false to "Waiting for internet connection"
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        if (cfg.wifiOnly && !isWifi) {
            return false to "Paused — Wi-Fi only mode enabled"
        }
        if (!cfg.allowMetered && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
            return false to "Paused — metered network blocked"
        }
        if (!cfg.allowRoaming && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)) {
            return false to "Paused — roaming disabled"
        }
        return true to ""
    }

    private fun scheduleQueue() {
        scope.launch {
            jobsLock.withLock {
                val maxConcurrent = _settings.value.maxConcurrentJobs.coerceIn(1, 4)
                val runningCount = activeRunners.size
                if (runningCount >= maxConcurrent) return@withLock
                val queued = synchronized(jobsById) {
                    jobsById.values.filter { it.state == DownloadState.QUEUED }.sortedBy { it.createdAt }
                }
                var slots = maxConcurrent - runningCount
                for (job in queued) {
                    if (slots <= 0) break
                    if (activeRunners.containsKey(job.id)) continue
                    val (allowed, reason) = checkNetworkAllowed()
                    if (!allowed) {
                        putJob(
                            job.copy(
                                state = DownloadState.PAUSED,
                                activeLimitReason = reason,
                                updatedAt = System.currentTimeMillis()
                            ),
                            forcePersist = true,
                            forceEmit = true
                        )
                        continue
                    }
                    val runToken = nextRunToken.getAndIncrement()
                    activeRunTokens[job.id] = runToken
                    val runner = scope.launch {
                        runJob(job.id, runToken)
                    }
                    activeRunners[job.id] = runner
                    slots--
                }
                if (activeRunners.isNotEmpty()) {
                    DownloadForegroundService.ensureRunning(appContext)
                }
            }
        }
    }

    private suspend fun runJob(jobId: String, runToken: Long) {
        try {
            // Wait for any previous paused/cancelled runner to finish closing its file handle before resuming
            cancellingRunners.remove(jobId)?.let { prev ->
                runCatching { prev.join() }
            }
            if (!isCurrentRun(jobId, runToken)) return

            var job = synchronized(jobsById) { jobsById[jobId] } ?: return
            if (job.state == DownloadState.PAUSED || job.state.isTerminal) return
            val jobDir = File(job.tempDir.ifBlank { File(vaultRootDir, job.id).absolutePath }).apply { mkdirs() }
            job = job.copy(tempDir = jobDir.absolutePath, errorCode = null, errorMessage = "")

            // Step 1: DETECT — skip redundant re-probing when resuming an already-detected job
            val needsDetection = job.type == DownloadSourceType.UNKNOWN ||
                job.resolvedUrl.isBlank() ||
                (job.type == DownloadSourceType.DIRECT && job.bytesTotal <= 0L && job.chunks.isEmpty())
            if (needsDetection) {
                putJob(job.copy(state = DownloadState.DETECTING, activeLimitReason = "Detecting protocol..."), forceEmit = true)
                val detection = DownloadDetector.detect(fastProbeClient, job.sourceUrl, job.headers)
                if (!isCurrentRun(job.id, runToken)) return
                if (detection.errorCode != null) {
                    failJob(job.id, detection.errorCode, detection.errorMessage, runToken)
                    return
                }
                val finalTitle = if (job.title == "Media Download" && detection.suggestedFileName.isNotBlank()) {
                    detection.suggestedFileName.substringBeforeLast('.')
                } else job.title
                val safeName = sanitizeDownloadFileName(
                    if (finalTitle.isNotBlank()) finalTitle else detection.suggestedFileName,
                    detection.containerExt
                )
                job = job.copy(
                    type = detection.type,
                    resolvedUrl = detection.finalUrl,
                    mimeType = detection.mimeType,
                    containerExt = detection.containerExt,
                    fileName = safeName,
                    title = finalTitle,
                    bytesTotal = if (detection.contentLength > 0L) detection.contentLength else job.bytesTotal,
                    supportsRanges = detection.supportsRanges || job.supportsRanges,
                    etag = detection.etag.ifBlank { job.etag },
                    lastModified = detection.lastModified.ifBlank { job.lastModified }
                )
                putJob(job, forcePersist = true, forceEmit = true)
            }

            if (!isCurrentRun(job.id, runToken)) return

            // Free space check strictly on app-private internal storage
            val freeBytes = runCatching { StatFs(appContext.filesDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
            if (job.bytesTotal >= 4096L) {
                val multiplier = if (job.type == DownloadSourceType.HLS || job.type == DownloadSourceType.DASH) 1.35 else 1.15
                val required = ((job.bytesTotal - job.bytesDone).coerceAtLeast(0L) * multiplier).toLong()
                if (freeBytes < required) {
                    failJob(
                        job.id,
                        DownloadErrorCode.NO_SPACE,
                        "Needs ${formatByteSize(required)} free in app storage (${formatByteSize(freeBytes)} available).",
                        runToken
                    )
                    return
                }
            } else if (freeBytes < 48L * 1024L * 1024L) {
                failJob(job.id, DownloadErrorCode.NO_SPACE, "Less than 48 MB free in app storage.", runToken)
                return
            }

            // Step 2 & 3: RESOLVE & DOWNLOAD by protocol
            when (job.type) {
                DownloadSourceType.DIRECT -> runDirectDownload(job, jobDir, runToken)
                DownloadSourceType.HLS -> runHlsDownload(job, jobDir, runToken)
                DownloadSourceType.DASH -> runDashDownload(job, jobDir, runToken)
                DownloadSourceType.ICY -> runIcyRecording(job, jobDir)
                DownloadSourceType.TORRENT -> runTorrentDownload(job, jobDir, runToken)
                else -> failJob(
                    job.id,
                    DownloadErrorCode.UNSUPPORTED_SOURCE,
                    "Unsupported source type: ${job.type.label}.",
                    runToken
                )
            }
        } catch (_: CancellationException) {
            // Pause/cancel handled cleanly by caller
        } catch (e: Exception) {
            if (isCurrentRun(jobId, runToken)) {
                failJob(jobId, DownloadErrorCode.UNKNOWN, e.localizedMessage ?: "Unexpected download error.", runToken)
            }
        } finally {
            if (activeRunTokens.remove(jobId, runToken)) {
                activeRunners.remove(jobId)
                activeChunkSnapshots.remove(jobId)
                liveStopFlags.remove(jobId)
                activeCallsByJob.remove(jobId)
            }
            cancellingRunners.remove(jobId)
            scheduleQueue()
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // DIRECT PROGRESSIVE ENGINE (Work-stealing adaptive chunking + If-Range)
    // ──────────────────────────────────────────────────────────────────────────

    private suspend fun runDirectDownload(initialJob: DownloadJob, jobDir: File, runToken: Long) = coroutineScope {
        var job = initialJob
        val targetExt = if (job.isAudioOnly) "m4a" else job.containerExt.ifBlank { "mp4" }
        val fileName = sanitizeDownloadFileName(job.title, targetExt)
        val finalFile = File(jobDir, fileName)
        val partFile = File(jobDir, "$fileName.part")
        val host = runCatching { Uri.parse(job.resolvedUrl).host.orEmpty().lowercase(Locale.US) }.getOrDefault("")

        if (!job.supportsRanges || job.bytesTotal < MIN_MULTI_CONN_SIZE) {
            runDirectSingleStream(job, partFile, finalFile, runToken)
            return@coroutineScope
        }

        val totalBytes = job.bytesTotal
        val hasValidPart = partFile.exists() && partFile.length() in 1L..totalBytes && job.chunks.isNotEmpty()
        val chunks = CopyOnWriteArrayList<DownloadChunk>()

        if (hasValidPart) {
            // Only discard existing .part file when the server explicitly says the remote file changed (200 / 412)
            val rangeCheckOk = verifyIfRangeMatches(job)
            if (!isCurrentRun(job.id, runToken)) return@coroutineScope
            if (rangeCheckOk) {
                chunks.addAll(job.chunks.map { c ->
                    val maxDone = (c.endByte - c.startByte + 1L).coerceAtLeast(0L)
                    c.copy(bytesDone = c.bytesDone.coerceIn(0L, maxDone))
                })
            } else {
                partFile.delete()
            }
        }

        if (chunks.isEmpty()) {
            partFile.parentFile?.mkdirs()
            val chunkSize = chooseChunkSize(totalBytes, job.turboMode)
            var start = 0L
            var idx = 0
            while (start < totalBytes) {
                val end = min(totalBytes - 1L, start + chunkSize - 1L)
                chunks.add(DownloadChunk(index = idx++, startByte = start, endByte = end, bytesDone = 0L))
                start = end + 1L
            }
        }

        val totalDone = AtomicLong(chunks.sumOf { it.bytesDone })
        val chunkDoneMap = ConcurrentHashMap<Int, AtomicLong>().apply {
            chunks.forEach { put(it.index, AtomicLong(it.bytesDone)) }
        }
        val chunkEndMap = ConcurrentHashMap<Int, AtomicLong>().apply {
            chunks.forEach { put(it.index, AtomicLong(it.endByte)) }
        }
        val chunkStartMap = ConcurrentHashMap<Int, Long>().apply {
            chunks.forEach { put(it.index, it.startByte) }
        }
        val nextChunkIdx = AtomicInteger(chunks.maxOfOrNull { it.index + 1 } ?: 0)
        val pendingQueue = java.util.concurrent.ConcurrentLinkedDeque<Int>().apply {
            chunks.filter { !it.isComplete }.forEach { addLast(it.index) }
        }
        val inFlight = ConcurrentHashMap.newKeySet<Int>()
        val workerSpeeds = ConcurrentHashMap<Int, AtomicLong>()
        val activeWorkers = AtomicInteger(0)
        val errorCounter = AtomicInteger(0)
        val rateLimitHits = AtomicInteger(0)
        val fallbackToSingleStream = java.util.concurrent.atomic.AtomicBoolean(false)
        val fatalError = java.util.concurrent.atomic.AtomicReference<Pair<DownloadErrorCode, String>?>(null)

        val maxLimit = computeMaxConnections(job.turboMode)
        val startConns = (bestConnectionsPerHost[host] ?: if (job.turboMode) 3 else 2).coerceIn(1, maxLimit)
        val targetConns = AtomicInteger(startConns)

        val raf = RandomAccessFile(partFile, "rw")
        val channel: FileChannel = raf.channel

        job = job.copy(
            state = DownloadState.DOWNLOADING,
            fileName = fileName,
            chunks = chunks.toList(),
            activeConnections = startConns,
            maxConnections = maxLimit,
            activeLimitReason = if (job.turboMode) "Turbo adaptive (${startConns}x)" else "Adaptive (${startConns}x)"
        )
        putJob(job, forcePersist = true, forceEmit = true)

        fun snapshotChunks(): List<DownloadChunk> {
            return chunkStartMap.keys.sorted().map { id ->
                val s = chunkStartMap[id] ?: 0L
                val e = chunkEndMap[id]?.get() ?: s
                val maxLen = (e - s + 1L).coerceAtLeast(0L)
                val d = (chunkDoneMap[id]?.get() ?: 0L).coerceIn(0L, maxLen)
                DownloadChunk(index = id, startByte = s, endByte = e, bytesDone = d)
            }
        }

        activeChunkSnapshots[job.id] = {
            totalDone.get() to snapshotChunks()
        }

        fun claimNextOrSteal(): Int? {
            pendingQueue.pollFirst()?.let { return it }
            // Work-stealing: split largest unfinished in-flight range in half to eliminate tail slowdown!
            var bestId = -1
            var bestRemaining = 0L
            for (id in inFlight) {
                val s = chunkStartMap[id] ?: continue
                val e = chunkEndMap[id]?.get() ?: continue
                val d = chunkDoneMap[id]?.get() ?: 0L
                val rem = (e - (s + d) + 1L)
                if (rem > bestRemaining) {
                    bestRemaining = rem
                    bestId = id
                }
            }
            if (bestId != -1 && bestRemaining >= MAX_SPLIT_THRESHOLD * 2L) {
                val s = chunkStartMap[bestId] ?: return null
                val done = chunkDoneMap[bestId]?.get() ?: 0L
                val oldEnd = chunkEndMap[bestId]?.get() ?: return null
                val midpoint = s + done + (oldEnd - (s + done)) / 2L
                if (midpoint >= s + done && midpoint < oldEnd) {
                    val splitUpdated = chunkEndMap[bestId]?.compareAndSet(oldEnd, midpoint) == true
                    if (splitUpdated) {
                        val newId = nextChunkIdx.getAndIncrement()
                        chunkStartMap[newId] = midpoint + 1L
                        chunkEndMap[newId] = AtomicLong(oldEnd)
                        chunkDoneMap[newId] = AtomicLong(0L)
                        return newId
                    }
                }
            }
            return null
        }

        // Telemetry + adaptive parallelism controller (runs every 2s)
        var prevBytes = totalDone.get()
        var prevTimeNs = System.nanoTime()
        var lastSpeedBps = 0L
        var bestSpeedAtPrevConns = 0L
        var lastAdjustAtMs = System.currentTimeMillis()
        val speedWindow = ArrayDeque<Long>()

        val monitorJob = launch {
            while (isActive && fatalError.get() == null && !fallbackToSingleStream.get()) {
                delay(250L)
                val nowMs = System.currentTimeMillis()
                val nowNs = System.nanoTime()
                val curDone = totalDone.get()
                val dtSec = ((nowNs - prevTimeNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                val instBps = ((curDone - prevBytes) / dtSec).toLong().coerceAtLeast(0L)
                prevBytes = curDone
                prevTimeNs = nowNs

                speedWindow.addLast(instBps)
                while (speedWindow.size > 12) speedWindow.removeFirst() // ~3s moving average
                val avgBps = if (speedWindow.isNotEmpty()) speedWindow.average().toLong() else 0L
                lastSpeedBps = avgBps
                val remaining = (totalBytes - curDone).coerceAtLeast(0L)
                val eta = if (avgBps > 0L) remaining / avgBps else -1L

                // Adaptive parallelism tuning every 2s
                var reason = if (job.turboMode) "Turbo · filling link" else "Optimal"
                if (nowMs - lastAdjustAtMs >= 2000L) {
                    lastAdjustAtMs = nowMs
                    val errs = errorCounter.getAndSet(0)
                    val curTarget = targetConns.get()
                    val thermalCap = when (thermalLevel) {
                        2 -> max(2, maxLimit / 2)
                        1 -> max(2, (maxLimit * 3) / 4)
                        else -> maxLimit
                    }
                    when {
                        thermalLevel >= 2 -> {
                            targetConns.set(min(curTarget, thermalCap))
                            reason = "Thermal back-off (${targetConns.get()}x)"
                        }
                        errs >= 2 -> {
                            val reduced = max(2, (curTarget * 3) / 4)
                            targetConns.set(reduced)
                            reason = "Server cap / throttle (${reduced}x)"
                        }
                        rateLimitHits.get() == 0 && avgBps > bestSpeedAtPrevConns * 1.10 && curTarget < thermalCap -> {
                            bestSpeedAtPrevConns = avgBps
                            val next = min(thermalCap, curTarget + if (job.turboMode) 2 else 1)
                            targetConns.set(next)
                            if (host.isNotBlank()) bestConnectionsPerHost[host] = next
                            reason = "Scaling speed (${next}x)"
                        }
                        curTarget > 4 && bestSpeedAtPrevConns > 0 && avgBps < bestSpeedAtPrevConns * 0.85 -> {
                            val reduced = max(4, (curTarget * 3) / 4)
                            targetConns.set(reduced)
                            reason = "Peak reached (${reduced}x)"
                        }
                        else -> {
                            reason = if (avgBps > 15_000_000L) "Line speed saturated" else "Optimal (${curTarget}x)"
                        }
                    }
                }

                val curJob = synchronized(jobsById) { jobsById[job.id] } ?: break
                val hist = curJob.speedHistory.toMutableList()
                if (nowMs - curJob.updatedAt >= 900L) {
                    hist.add(avgBps)
                    while (hist.size > 24) hist.removeAt(0)
                }
                putJob(
                    curJob.copy(
                        bytesDone = curDone,
                        bytesTotal = totalBytes,
                        speedBps = avgBps,
                        etaSec = eta,
                        activeConnections = activeWorkers.get(),
                        maxConnections = targetConns.get(),
                        activeLimitReason = reason,
                        chunks = snapshotChunks(),
                        speedHistory = hist,
                        updatedAt = nowMs
                    )
                )
            }
        }

        // Launch worker pool scaled up to maxLimit; extra workers sleep when > targetConns
        // CRITICAL: Idle workers must exit once all chunks are done or aborted so workers.join() never deadlocks at 100%.
        val workers = (0 until maxLimit).map { workerId ->
            launch(Dispatchers.IO) {
                val buf = ByteArray(IO_BUFFER_BYTES)
                val byteBuf = ByteBuffer.wrap(buf)
                while (isActive && fatalError.get() == null && !fallbackToSingleStream.get()) {
                    if (totalDone.get() >= totalBytes || (pendingQueue.isEmpty() && inFlight.isEmpty())) {
                        break
                    }
                    if (workerId >= targetConns.get()) {
                        delay(150L)
                        continue
                    }
                    val chunkId = claimNextOrSteal() ?: break
                    inFlight.add(chunkId)
                    activeWorkers.incrementAndGet()
                    try {
                        val cStart = chunkStartMap[chunkId] ?: continue
                        val cDoneAtom = chunkDoneMap[chunkId] ?: continue
                        val cEndAtom = chunkEndMap[chunkId] ?: continue
                        var attempts = 0
                        var finished = false
                        var slowSinceMs = 0L

                        while (!finished && isActive && fatalError.get() == null && !fallbackToSingleStream.get()) {
                            val currentOffset = cStart + cDoneAtom.get()
                            val currentEnd = cEndAtom.get()
                            if (currentOffset > currentEnd) {
                                finished = true
                                break
                            }
                            try {
                                val reqBuilder = Request.Builder()
                                    .url(job.resolvedUrl)
                                    .header("Accept-Encoding", "identity")
                                    .header("Range", "bytes=$currentOffset-$currentEnd")
                                applyHeaders(reqBuilder, job.headers)
                                val strongTag = strongEtagOrNull(job.etag)
                                if (strongTag != null) reqBuilder.header("If-Range", strongTag)
                                else if (job.lastModified.isNotBlank()) reqBuilder.header("If-Range", job.lastModified)

                                executeTrackedCall(job.id, runToken, httpClient, reqBuilder.build()) { res ->
                                    if (res.code in setOf(401, 404, 410, 451, 452, 453, 455, 456, 458, 462, 463)) {
                                        fatalError.compareAndSet(
                                            null,
                                            DownloadErrorCode.HTTP_4XX to "Server returned HTTP ${res.code}."
                                        )
                                        return@executeTrackedCall
                                    }
                                    if (res.code == 403 || res.code == 454 || res.code == 457 || res.code == 461) {
                                        // Strict CDNs reject parallel Range connections with 403; fall back cleanly to single stream before failing.
                                        if (totalDone.get() < 512L * 1024L || (targetConns.get() <= 1 && attempts >= 1)) {
                                            if (host.isNotBlank()) bestConnectionsPerHost[host] = 1
                                            fallbackToSingleStream.set(true)
                                            return@executeTrackedCall
                                        }
                                        val hits = rateLimitHits.incrementAndGet()
                                        if (targetConns.get() > 1 || hits <= 2) {
                                            errorCounter.incrementAndGet()
                                            targetConns.set(1)
                                            if (host.isNotBlank()) bestConnectionsPerHost[host] = 1
                                            attempts++
                                            if (attempts > MAX_RETRIES_PER_PIECE) {
                                                fallbackToSingleStream.set(true)
                                                return@executeTrackedCall
                                            }
                                            delay(parseRetryAfterMs(res.header("Retry-After"), attempts))
                                            return@executeTrackedCall
                                        }
                                        fallbackToSingleStream.set(true)
                                        return@executeTrackedCall
                                    }
                                    if (res.code == 408 || res.code == 429 || res.code >= 500) {
                                        errorCounter.incrementAndGet()
                                        if (res.code == 429) {
                                            rateLimitHits.incrementAndGet()
                                            targetConns.set(1)
                                            if (host.isNotBlank()) bestConnectionsPerHost[host] = 1
                                        }
                                        val waitMs = parseRetryAfterMs(res.header("Retry-After"), attempts)
                                        attempts++
                                        if (attempts > MAX_RETRIES_PER_PIECE) {
                                            fatalError.compareAndSet(
                                                null,
                                                (if (res.code >= 500) DownloadErrorCode.HTTP_5XX else DownloadErrorCode.HTTP_4XX) to
                                                    "Chunk failed after $MAX_RETRIES_PER_PIECE attempts (HTTP ${res.code})."
                                            )
                                            return@executeTrackedCall
                                        }
                                        delay(waitMs)
                                        return@executeTrackedCall
                                    }
                                    if (res.code == 416) {
                                        if (currentOffset >= currentEnd || currentOffset >= totalBytes) {
                                            finished = true
                                            return@executeTrackedCall
                                        }
                                        if (totalDone.get() < 512L * 1024L) {
                                            if (host.isNotBlank()) bestConnectionsPerHost[host] = 1
                                            fallbackToSingleStream.set(true)
                                            return@executeTrackedCall
                                        }
                                        fatalError.compareAndSet(
                                            null,
                                            DownloadErrorCode.HTTP_4XX to "Server rejected byte range (HTTP 416)."
                                        )
                                        return@executeTrackedCall
                                    }
                                    if (res.code == 200 && currentOffset > 0L) {
                                        // Server stopped honoring Range mid-download; fall back to clean single-stream download.
                                        fallbackToSingleStream.set(true)
                                        return@executeTrackedCall
                                    }
                                    if (res.code != 206 && !(res.code == 200 && currentOffset == 0L)) {
                                        fatalError.compareAndSet(
                                            null,
                                            DownloadErrorCode.NETWORK to "Server did not honor byte range (HTTP ${res.code})."
                                        )
                                        return@executeTrackedCall
                                    }
                                    if (res.code == 206) {
                                        val cr = HttpRangeValidator.parseContentRange(res.header("Content-Range"))
                                        val etagOk = HttpRangeValidator.isStrongEtagMatch(job.etag, res.header("ETag"))
                                        val modOk = HttpRangeValidator.isLastModifiedMatch(job.lastModified, res.header("Last-Modified"))
                                        val rangeMatches = cr != null &&
                                            cr.start == currentOffset &&
                                            (cr.total <= 0L || totalBytes <= 0L || cr.total == totalBytes)
                                        if (!rangeMatches || !etagOk || !modOk) {
                                            if (totalDone.get() < 1024L * 1024L) {
                                                if (host.isNotBlank()) bestConnectionsPerHost[host] = 1
                                                fallbackToSingleStream.set(true)
                                            } else {
                                                fatalError.compareAndSet(
                                                    null,
                                                    DownloadErrorCode.VERIFY_FAILED to "Remote file or byte range changed mid-download."
                                                )
                                            }
                                            return@executeTrackedCall
                                        }
                                    } else if (res.code == 200 && currentOffset == 0L) {
                                        val resLen = res.header("Content-Length")?.toLongOrNull() ?: -1L
                                        if (resLen > 0L && totalBytes > 0L && resLen != totalBytes) {
                                            fallbackToSingleStream.set(true)
                                            return@executeTrackedCall
                                        }
                                    }
                                    val ct = res.header("Content-Type").orEmpty().lowercase(Locale.US)
                                    if (ct.contains("text/html") || ct.contains("application/json")) {
                                        fatalError.compareAndSet(
                                            null,
                                            DownloadErrorCode.HTTP_4XX to "Server returned an HTML/JSON page instead of media."
                                        )
                                        return@executeTrackedCall
                                    }
                                    val stream = res.body?.byteStream() ?: throw IOException("Empty response stream")
                                    var writePos = currentOffset
                                    var wBytes = 0L
                                    var wStartNs = System.nanoTime()

                                    while (isActive && fatalError.get() == null && !fallbackToSingleStream.get()) {
                                        val maxToRead = (cEndAtom.get() - writePos + 1L)
                                        if (maxToRead <= 0L) {
                                            finished = true
                                            break
                                        }
                                        val readLen = stream.read(buf, 0, min(buf.size.toLong(), maxToRead).toInt())
                                        if (readLen <= 0) {
                                            if (writePos > cEndAtom.get()) {
                                                finished = true
                                            } else {
                                                attempts++
                                                if (attempts > MAX_RETRIES_PER_PIECE) {
                                                    fatalError.compareAndSet(
                                                        null,
                                                        DownloadErrorCode.NETWORK to "Stream ended early repeatedly."
                                                    )
                                                } else {
                                                    delay(backoffDelayMs(attempts))
                                                }
                                            }
                                            break
                                        }
                                        if (writePos == 0L && isSoftErrorOrZipMagic(buf, readLen)) {
                                            fatalError.compareAndSet(
                                                null,
                                                DownloadErrorCode.HTTP_4XX to "Server returned an HTML/JSON/ZIP payload instead of media."
                                            )
                                            break
                                        }
                                        // Re-check cEndAtom after blocking read in case another worker stole the tail of this chunk.
                                        val allowedAfterRead = (cEndAtom.get() - writePos + 1L)
                                        val toWrite = min(readLen.toLong(), allowedAfterRead).toInt()
                                        if (toWrite <= 0) {
                                            finished = true
                                            break
                                        }
                                        applySpeedLimit(toWrite)
                                        byteBuf.position(0)
                                        byteBuf.limit(toWrite)
                                        while (byteBuf.hasRemaining()) {
                                            writePos += channel.write(byteBuf, writePos)
                                        }
                                        cDoneAtom.addAndGet(toWrite.toLong())
                                        totalDone.addAndGet(toWrite.toLong())
                                        wBytes += toWrite
                                        attempts = 0
                                        if (toWrite < readLen || writePos > cEndAtom.get()) {
                                            finished = true
                                            break
                                        }

                                        // Per-worker speed tracking & slow-connection killer
                                        val nowNs = System.nanoTime()
                                        if (nowNs - wStartNs >= 1_000_000_000L) {
                                            val mySpeed = (wBytes * 1_000_000_000L) / (nowNs - wStartNs).coerceAtLeast(1L)
                                            workerSpeeds.getOrPut(workerId) { AtomicLong(0L) }.set(mySpeed)
                                            wBytes = 0L
                                            wStartNs = nowNs
                                            val median = computeMedianWorkerSpeed(workerSpeeds.values.map { it.get() })
                                            if (median > 250_000L && mySpeed < median * 0.30) {
                                                if (slowSinceMs == 0L) slowSinceMs = System.currentTimeMillis()
                                                else if (System.currentTimeMillis() - slowSinceMs > 5000L) {
                                                    // Reconnect on a potentially faster route!
                                                    break
                                                }
                                            } else {
                                                slowSinceMs = 0L
                                            }
                                        }
                                    }
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: IOException) {
                                errorCounter.incrementAndGet()
                                attempts++
                                if (attempts > MAX_RETRIES_PER_PIECE) {
                                    fatalError.compareAndSet(
                                        null,
                                        DownloadErrorCode.NETWORK to (e.localizedMessage ?: "Connection dropped repeatedly.")
                                    )
                                } else {
                                    delay(backoffDelayMs(attempts))
                                }
                            }
                        }
                    } finally {
                        inFlight.remove(chunkId)
                        workerSpeeds.remove(workerId)
                        activeWorkers.decrementAndGet()
                    }
                }
            }
        }

        try {
            workers.forEach { it.join() }
        } finally {
            monitorJob.cancel()
            activeChunkSnapshots.remove(job.id)
            runCatching {
                if (fatalError.get() == null && !fallbackToSingleStream.get() && totalDone.get() >= totalBytes && totalBytes > 0L) {
                    channel.truncate(totalBytes)
                }
            }
            runCatching { channel.force(false) }
            runCatching { channel.close() }
            runCatching { raf.close() }
            withContext(NonCancellable) {
                val cur = synchronized(jobsById) { jobsById[job.id] }
                if (cur != null && cur.state == DownloadState.PAUSED) {
                    putJob(
                        cur.copy(
                            bytesDone = totalDone.get().coerceIn(0L, totalBytes),
                            chunks = snapshotChunks(),
                            speedBps = 0L,
                            etaSec = -1L,
                            activeConnections = 0
                        ),
                        forcePersist = true,
                        forceEmit = true
                    )
                }
            }
        }

        if (!isCurrentRun(job.id, runToken) || !isActive) return@coroutineScope
        val stateAfterWorkers = synchronized(jobsById) { jobsById[job.id]?.state }
        if (stateAfterWorkers == DownloadState.PAUSED || stateAfterWorkers == DownloadState.CANCELED) {
            return@coroutineScope
        }

        if (fallbackToSingleStream.get()) {
            // Delete the sparse multi-chunk .part file before restarting cleanly from byte 0.
            runCatching { partFile.delete() }
            runDirectSingleStream(
                job.copy(supportsRanges = false, chunks = emptyList(), bytesDone = 0L),
                partFile,
                finalFile,
                runToken
            )
            return@coroutineScope
        }

        val err = fatalError.get()
        if (err != null) {
            failJob(job.id, err.first, err.second, runToken)
            return@coroutineScope
        }
        val finalDone = totalDone.get()
        if (finalDone < totalBytes) {
            failJob(
                job.id,
                DownloadErrorCode.VERIFY_FAILED,
                "Incomplete download (${formatByteSize(finalDone)} / ${formatByteSize(totalBytes)}).",
                runToken
            )
            return@coroutineScope
        }

        // POSTPROCESSING: Rename .part to final app-private vault file
        putJob(
            (synchronized(jobsById) { jobsById[job.id] } ?: job).copy(
                state = DownloadState.POSTPROCESSING,
                activeLimitReason = "Verifying & saving in app vault..."
            ),
            forceEmit = true
        )
        if (finalFile.exists()) finalFile.delete()
        val moved = partFile.renameTo(finalFile) || runCatching {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
            true
        }.getOrDefault(false)
        if (!moved || !finalFile.exists() || finalFile.length() != totalBytes) {
            failJob(job.id, DownloadErrorCode.VERIFY_FAILED, "Unable to finalize file inside app storage.", runToken)
            return@coroutineScope
        }

        completeJob(job.id, finalFile, totalBytes, lastSpeedBps, runToken)
    }

    private suspend fun runDirectSingleStream(
        job: DownloadJob,
        partFile: File,
        finalFile: File,
        runToken: Long,
        clientOverride: OkHttpClient? = null
    ) {
        val activeClient = clientOverride ?: httpClient
        val maxRetries = if (clientOverride != null) 12 else MAX_RETRIES_PER_PIECE
        val existingLen = if (partFile.exists()) partFile.length() else 0L
        putJob(
            job.copy(
                state = DownloadState.DOWNLOADING,
                bytesDone = existingLen,
                activeConnections = 1,
                maxConnections = 1,
                activeLimitReason = if (existingLen > 0L) "Resuming stream..." else if (clientOverride != null) "P2P sequential stream" else "Single stream"
            ),
            forcePersist = true,
            forceEmit = true
        )

        var activeJob = job
        var attempts = 0
        var stripRefOrigin = false
        var forceDesktopUa = false
        while (attempts <= maxRetries && currentCoroutineContext().isActive && isCurrentRun(activeJob.id, runToken)) {
            val resumeFrom = if (partFile.exists()) partFile.length() else 0L
            val activeHeaders = LinkedHashMap<String, String>(activeJob.headers.size + 1).apply {
                activeJob.headers.forEach { (k, v) ->
                    if (!stripRefOrigin || (!k.equals("Referer", true) && !k.equals("Origin", true))) {
                        put(k, v)
                    }
                }
                if (forceDesktopUa) {
                    keys.filter { it.equals("User-Agent", true) }.forEach { remove(it) }
                    put("User-Agent", PlayerPlaybackNetworking.DESKTOP_CHROME_USER_AGENT)
                }
            }
            val reqBuilder = Request.Builder()
                .url(activeJob.resolvedUrl)
                .header("Accept-Encoding", "identity")
            applyHeaders(reqBuilder, activeHeaders)
            if (resumeFrom > 0L) {
                reqBuilder.header("Range", "bytes=$resumeFrom-")
                val strongTag = strongEtagOrNull(activeJob.etag)
                if (strongTag != null) reqBuilder.header("If-Range", strongTag)
                else if (activeJob.lastModified.isNotBlank()) reqBuilder.header("If-Range", activeJob.lastModified)
            }

            try {
                executeTrackedCall(activeJob.id, runToken, activeClient, reqBuilder.build()) { res ->
                    if (!isCurrentRun(activeJob.id, runToken) || !currentCoroutineContext().isActive) return
                    if (res.code == 416) {
                        if (activeJob.bytesTotal > 0L && resumeFrom >= activeJob.bytesTotal) {
                            if (finalFile.exists()) finalFile.delete()
                            val moved = partFile.renameTo(finalFile) || runCatching {
                                partFile.copyTo(finalFile, overwrite = true)
                                partFile.delete()
                                true
                            }.getOrDefault(false)
                            if (moved && finalFile.exists()) {
                                completeJob(activeJob.id, finalFile, finalFile.length(), 0L, runToken)
                                return
                            }
                        }
                        if (resumeFrom > 0L) {
                            // Stale or mismatched .part file: discard and restart from byte 0.
                            runCatching { partFile.delete() }
                            attempts++
                            if (attempts > maxRetries) {
                                failJob(activeJob.id, DownloadErrorCode.HTTP_4XX, "Server rejected byte range (HTTP 416).", runToken)
                                return
                            }
                            delay(backoffDelayMs(attempts))
                            return@executeTrackedCall
                        }
                        failJob(activeJob.id, DownloadErrorCode.HTTP_4XX, "Server rejected byte range (HTTP 416).", runToken)
                        return
                    }
                    if (res.code in setOf(401, 404, 410, 451, 452, 453, 455, 456, 458, 462, 463)) {
                        failJob(activeJob.id, DownloadErrorCode.HTTP_4XX, "Server returned HTTP ${res.code}.", runToken)
                        return
                    }
                    if (res.code == 403 || res.code == 406 || res.code == 454 || res.code == 457 || res.code == 461) {
                        attempts++
                        val canStrip = !stripRefOrigin && activeJob.headers.keys.any {
                            it.equals("Referer", true) || it.equals("Origin", true)
                        }
                        if (canStrip) {
                            stripRefOrigin = true
                            delay(parseRetryAfterMs(res.header("Retry-After"), attempts))
                            return@executeTrackedCall
                        }
                        if (!forceDesktopUa) {
                            forceDesktopUa = true
                            delay(parseRetryAfterMs(res.header("Retry-After"), attempts))
                            return@executeTrackedCall
                        }
                        if (attempts <= 3) {
                            delay(parseRetryAfterMs(res.header("Retry-After"), attempts))
                            return@executeTrackedCall
                        }
                        failJob(activeJob.id, DownloadErrorCode.HTTP_4XX, "Server returned HTTP ${res.code}.", runToken)
                        return
                    }
                    if (res.code == 408 || res.code == 429 || res.code >= 500) {
                        val waitMs = parseRetryAfterMs(res.header("Retry-After"), attempts)
                        attempts++
                        if (attempts > maxRetries) {
                            failJob(activeJob.id, DownloadErrorCode.HTTP_5XX, "Server error HTTP ${res.code}.", runToken)
                            return
                        }
                        delay(waitMs)
                        return@executeTrackedCall
                    }
                    if (!res.isSuccessful && res.code != 206) {
                        failJob(activeJob.id, DownloadErrorCode.HTTP_4XX, "HTTP ${res.code}", runToken)
                        return
                    }
                    var appendMode = res.code == 206 && resumeFrom > 0L
                    var parsedCr: HttpRangeValidator.ParsedContentRange? = null
                    if (res.code == 206) {
                        parsedCr = HttpRangeValidator.parseContentRange(res.header("Content-Range"))
                        val etagOk = HttpRangeValidator.isStrongEtagMatch(activeJob.etag, res.header("ETag"))
                        val modOk = HttpRangeValidator.isLastModifiedMatch(activeJob.lastModified, res.header("Last-Modified"))
                        val startMatches = parsedCr != null && parsedCr.start == resumeFrom
                        val totalMatches = parsedCr == null || activeJob.bytesTotal <= 0L || parsedCr.total <= 0L || parsedCr.total == activeJob.bytesTotal
                        if (appendMode && (!startMatches || !totalMatches || !etagOk || !modOk)) {
                            // Server sent mismatched byte offset or changed remote file; discard stale .part and restart cleanly from 0.
                            runCatching { partFile.delete() }
                            activeJob = activeJob.copy(
                                bytesDone = 0L,
                                etag = res.header("ETag").orEmpty(),
                                lastModified = res.header("Last-Modified").orEmpty()
                            )
                            attempts++
                            if (attempts > maxRetries) {
                                failJob(activeJob.id, DownloadErrorCode.VERIFY_FAILED, "Server returned mismatched resume range.", runToken)
                                return
                            }
                            delay(backoffDelayMs(attempts))
                            return@executeTrackedCall
                        }
                    }
                    val ct = res.header("Content-Type").orEmpty().lowercase(Locale.US)
                    if (!appendMode && (ct.contains("text/html") || ct.contains("application/json"))) {
                        failJob(activeJob.id, DownloadErrorCode.HTTP_4XX, "Server returned an HTML/JSON page instead of media.", runToken)
                        return
                    }
                    val contentRangeTotal = parsedCr?.total ?: -1L
                    val contentLen = res.header("Content-Length")?.toLongOrNull() ?: -1L
                    val total = when {
                        contentRangeTotal > 0L -> contentRangeTotal
                        appendMode && contentLen > 0L -> resumeFrom + contentLen
                        contentLen > 0L -> contentLen
                        else -> activeJob.bytesTotal
                    }
                    val stream = res.body?.byteStream() ?: throw IOException("Empty body")
                    var done = if (appendMode) resumeFrom else 0L
                    var lastEmit = 0L
                    var lastBytes = done
                    var lastNs = System.nanoTime()
                    val buf = ByteArray(IO_BUFFER_BYTES)

                    BufferedOutputStream(FileOutputStream(partFile, appendMode), IO_BUFFER_BYTES).use { out ->
                        try {
                            while (currentCoroutineContext().isActive && isCurrentRun(activeJob.id, runToken)) {
                                if (total > 0L && done >= total) break
                                val maxToRead = if (total > 0L) {
                                    min(buf.size.toLong(), (total - done).coerceAtLeast(1L)).toInt()
                                } else {
                                    buf.size
                                }
                                val r = stream.read(buf, 0, maxToRead)
                                if (r <= 0) break
                                if (done == 0L && isSoftErrorOrZipMagic(buf, r)) {
                                    failJob(activeJob.id, DownloadErrorCode.HTTP_4XX, "Server returned an HTML/JSON/ZIP payload instead of media.", runToken)
                                    return
                                }
                                applySpeedLimit(r)
                                out.write(buf, 0, r)
                                done += r
                                val reachedExpectedEnd = total > 0L && done >= total
                                val now = System.currentTimeMillis()
                                if (reachedExpectedEnd || now - lastEmit >= UI_EMIT_INTERVAL_MS) {
                                    val ns = System.nanoTime()
                                    val dt = ((ns - lastNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                                    val bps = ((done - lastBytes) / dt).toLong().coerceAtLeast(0L)
                                    lastBytes = done
                                    lastNs = ns
                                    lastEmit = now
                                    val cur = synchronized(jobsById) { jobsById[activeJob.id] } ?: activeJob
                                    if (cur.state == DownloadState.PAUSED) break
                                    putJob(
                                        cur.copy(
                                            bytesDone = done,
                                            bytesTotal = total,
                                            speedBps = bps,
                                            etaSec = if (total > 0L && bps > 0L) (total - done).coerceAtLeast(0L) / bps else -1L,
                                            activeConnections = 1
                                        )
                                    )
                                }
                                if (reachedExpectedEnd) break
                            }
                        } finally {
                            runCatching { out.flush() }
                        }
                    }

                    if (!currentCoroutineContext().isActive || !isCurrentRun(activeJob.id, runToken)) {
                        withContext(NonCancellable) {
                            val cur = synchronized(jobsById) { jobsById[activeJob.id] }
                            if (cur != null && cur.state == DownloadState.PAUSED) {
                                putJob(
                                    cur.copy(bytesDone = done, bytesTotal = total, speedBps = 0L, etaSec = -1L, activeConnections = 0),
                                    forcePersist = true,
                                    forceEmit = true
                                )
                            }
                        }
                        return
                    }
                    if (total > 0L && done < total) {
                        attempts++
                        if (attempts > maxRetries) {
                            failJob(activeJob.id, DownloadErrorCode.VERIFY_FAILED, "Stream ended early (${formatByteSize(done)} / ${formatByteSize(total)}).", runToken)
                            return
                        }
                        delay(backoffDelayMs(attempts))
                        return@executeTrackedCall
                    }
                    if (finalFile.exists()) finalFile.delete()
                    val moved = partFile.renameTo(finalFile) || runCatching {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                        true
                    }.getOrDefault(false)
                    if (!moved || !finalFile.exists() || finalFile.length() <= 0L) {
                        failJob(activeJob.id, DownloadErrorCode.VERIFY_FAILED, "Unable to save file inside app storage.", runToken)
                        return
                    }
                    completeJob(activeJob.id, finalFile, finalFile.length(), 0L, runToken)
                    return
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (!currentCoroutineContext().isActive || !isCurrentRun(job.id, runToken)) return
                attempts++
                if (attempts > maxRetries) {
                    failJob(job.id, DownloadErrorCode.NETWORK, e.localizedMessage ?: "Single-stream failed.", runToken)
                    return
                }
                delay(backoffDelayMs(attempts))
            }
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // INBUILT P2P / TORRENT ENGINE (On-device libtorrent4j sequential vault save)
    // ──────────────────────────────────────────────────────────────────────────

    private suspend fun runTorrentDownload(initialJob: DownloadJob, jobDir: File, runToken: Long) {
        var job = initialJob
        putJob(
            job.copy(state = DownloadState.RESOLVING, activeLimitReason = "Connecting to P2P swarm..."),
            forceEmit = true
        )
        val engine = com.ariful.euthopiar.data.AvoRepository.torrentEngine(appContext)
        val parsed = engine.parseInbuiltTorrentUrl(job.sourceUrl)
            ?: engine.parseInbuiltTorrentUrl(job.resolvedUrl)
        if (parsed == null) {
            failJob(job.id, DownloadErrorCode.TORRENT_ERROR, "Invalid torrent or magnet link.", runToken)
            return
        }
        val infoHash = parsed.first
        val fileIdx = parsed.second
        val season = parsed.third.first
        val episode = parsed.third.second
        val trackers = parsed.third.third

        val initStatus = runCatching {
            engine.startPrepare(
                rawInfoHash = infoHash,
                extraTrackers = trackers,
                fileIdxParam = fileIdx,
                season = season,
                episode = episode,
                prebufferMb = 8
            )
        }.getOrElse { err ->
            failJob(
                job.id,
                DownloadErrorCode.TORRENT_ERROR,
                err.localizedMessage ?: "Failed to start BitTorrent engine.",
                runToken
            )
            return
        }
        if (!initStatus.errorMessage.isNullOrBlank() && initStatus.infoHash.isBlank()) {
            failJob(job.id, DownloadErrorCode.TORRENT_ERROR, initStatus.errorMessage.orEmpty(), runToken)
            return
        }

        val startedAt = System.currentTimeMillis()
        var lastUiUpdateMs = 0L
        var readyStatus: com.ariful.euthopiar.engine.InbuiltTorrentStreamEngine.PrebufferStatus? = null
        while (currentCoroutineContext().isActive && isCurrentRun(job.id, runToken)) {
            val curState = synchronized(jobsById) { jobsById[job.id]?.state }
            if (curState == DownloadState.PAUSED || curState == DownloadState.CANCELED) return

            val st = engine.getStatus(infoHash, fileIdx, season, episode)
            if (!st.errorMessage.isNullOrBlank() && st.infoHash.isBlank()) {
                failJob(job.id, DownloadErrorCode.TORRENT_ERROR, st.errorMessage.orEmpty(), runToken)
                return
            }
            if (st.ready && st.fileLength > 0L && st.localStreamUrl.isNotBlank()) {
                readyStatus = st
                break
            }
            val now = System.currentTimeMillis()
            val elapsed = now - startedAt
            if (elapsed - lastUiUpdateMs >= 750L || lastUiUpdateMs == 0L) {
                lastUiUpdateMs = elapsed
                val speedText = if (st.speedKbps > 0L) " · ${st.speedKbps} KB/s" else ""
                val dhtText = if (st.dhtNodes > 0L) " · DHT ${st.dhtNodes}" else ""
                putJob(
                    job.copy(
                        state = DownloadState.RESOLVING,
                        activeLimitReason = "Swarm: ${st.peers} peers · ${st.seeders} seeds$speedText$dhtText"
                    ),
                    forceEmit = true
                )
            }
            if (elapsed >= 120_000L) {
                failJob(
                    job.id,
                    DownloadErrorCode.TORRENT_NO_METADATA,
                    "P2P torrent metadata timed out (no reachable seeds).",
                    runToken
                )
                return
            }
            delay(300L)
        }
        val finalStatus = readyStatus ?: return
        if (!isCurrentRun(job.id, runToken)) return

        val freeBytes = runCatching { StatFs(appContext.filesDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
        val required = (finalStatus.fileLength * 1.05).toLong()
        if (freeBytes < required) {
            failJob(
                job.id,
                DownloadErrorCode.NO_SPACE,
                "Needs ${formatByteSize(required)} free in app storage (${formatByteSize(freeBytes)} available).",
                runToken
            )
            return
        }

        val detectedExt = finalStatus.fileName
            .substringAfterLast('.', "")
            .lowercase(Locale.US)
            .takeIf { it in setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts") }
            ?: job.containerExt.ifBlank { "mkv" }
        val detectedMime = when (detectedExt) {
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "ts" -> "video/mp2t"
            else -> "video/mp4"
        }
        val cleanTitle = if (job.title == "Media Download" && finalStatus.fileName.isNotBlank()) {
            finalStatus.fileName.substringBeforeLast('.')
        } else {
            job.title
        }
        val safeName = sanitizeDownloadFileName(cleanTitle, detectedExt)
        val finalFile = File(jobDir, safeName)
        val partFile = File(jobDir, "$safeName.part")

        job = job.copy(
            resolvedUrl = finalStatus.localStreamUrl,
            bytesTotal = finalStatus.fileLength,
            supportsRanges = true,
            containerExt = detectedExt,
            mimeType = detectedMime,
            fileName = safeName,
            title = cleanTitle
        )
        putJob(job, forcePersist = true, forceEmit = true)
        runDirectSingleStream(
            job = job,
            partFile = partFile,
            finalFile = finalFile,
            runToken = runToken,
            clientOverride = torrentLocalHttpClient
        )
    }

    // ──────────────────────────────────────────────────────────────────────────
    // HLS (.m3u8) ENGINE (Parallel segments + AES-128 + Live recording)
    // ──────────────────────────────────────────────────────────────────────────

    private suspend fun runHlsDownload(initialJob: DownloadJob, jobDir: File, runToken: Long) = coroutineScope {
        var job = initialJob
        putJob(job.copy(state = DownloadState.RESOLVING, activeLimitReason = "Parsing HLS playlist..."), forceEmit = true)
        val playlistRes = fetchTextWithResult(job.resolvedUrl, job.headers)
        val playlistText = playlistRes.body
        val playlistCode = playlistRes.statusCode
        if (playlistText == null) {
            if (isCurrentRun(job.id, runToken) && isActive) {
                val detail = if (playlistCode > 0) " (HTTP $playlistCode)" else ""
                failJob(job.id, DownloadErrorCode.MANIFEST_INVALID, "Unable to fetch HLS playlist$detail.", runToken)
            }
            return@coroutineScope
        }

        var mediaUrl = playlistRes.finalUrl.ifBlank { job.resolvedUrl }
        var mediaBody = playlistText
        val parsed = DownloadParsers.parseHlsPlaylist(playlistText, mediaUrl)
        if (parsed is HlsPlaylistResult.Master) {
            if (parsed.variants.isEmpty()) {
                failJob(job.id, DownloadErrorCode.MANIFEST_INVALID, "No playable streams found in HLS master playlist.", runToken)
                return@coroutineScope
            }
            val selected = when {
                job.selectedVariantId == "__auto_best__" -> parsed.variants.first()
                !job.selectedVariantId.isNullOrBlank() -> parsed.variants.firstOrNull { it.id == job.selectedVariantId }
                    ?: parsed.variants.firstOrNull { it.label.equals(job.selectedVariantLabel, true) }
                    ?: parsed.variants.firstOrNull()
                else -> null
            }
            if (selected == null) {
                putJob(
                    job.copy(
                        state = DownloadState.AWAITING_CHOICE,
                        variants = parsed.variants,
                        activeLimitReason = "Choose stream quality to start"
                    ),
                    forcePersist = true,
                    forceEmit = true
                )
                return@coroutineScope
            }
            mediaUrl = selected.url
            job = job.copy(selectedVariantId = selected.id, selectedVariantLabel = selected.label)
            putJob(job, forcePersist = true)
            val variantRes = fetchTextWithResult(mediaUrl, job.headers)
            val variantBody = variantRes.body
            val variantCode = variantRes.statusCode
            if (variantBody == null) {
                if (isCurrentRun(job.id, runToken) && isActive) {
                    val detail = if (variantCode > 0) " (HTTP $variantCode)" else ""
                    failJob(job.id, DownloadErrorCode.MANIFEST_INVALID, "Unable to fetch selected HLS variant$detail.", runToken)
                }
                return@coroutineScope
            }
            mediaUrl = variantRes.finalUrl.ifBlank { mediaUrl }
            mediaBody = variantBody
        }

        val mediaParsed = DownloadParsers.parseHlsPlaylist(mediaBody, mediaUrl)
        if (mediaParsed !is HlsPlaylistResult.Media || mediaParsed.segments.isEmpty()) {
            failJob(job.id, DownloadErrorCode.MANIFEST_INVALID, "No segments found in HLS playlist.", runToken)
            return@coroutineScope
        }
        if (mediaParsed.hasDrm) {
            failJob(job.id, DownloadErrorCode.DRM_PROTECTED, mediaParsed.drmMessage, runToken)
            return@coroutineScope
        }

        val ext = if (mediaParsed.isFmp4) "mp4" else "ts"
        val outFile = File(jobDir, sanitizeDownloadFileName(job.title, ext))
        val segDir = File(jobDir, "segs").apply { mkdirs() }
        // Clean up any half-written temp segment files from an interrupted run
        segDir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { runCatching { it.delete() } }
        val isLive = mediaParsed.isLive
        val stopFlag = liveStopFlags.getOrPut(job.id) { java.util.concurrent.atomic.AtomicBoolean(false) }

        if (isLive) {
            putJob(
                job.copy(
                    state = DownloadState.DOWNLOADING,
                    isLiveRecording = true,
                    containerExt = ext,
                    activeLimitReason = "Recording live HLS — tap Stop & Save anytime"
                ),
                forcePersist = true,
                forceEmit = true
            )
            var bytesWritten = 0L
            var segCount = 0
            val seenSeq = hashSetOf<Long>()
            BufferedOutputStream(FileOutputStream(outFile), IO_BUFFER_BYTES).use { out ->
                while (isActive && !stopFlag.get()) {
                    val freshText = fetchText(mediaUrl, job.headers)
                    val fresh = freshText?.let { DownloadParsers.parseHlsPlaylist(it, mediaUrl) } as? HlsPlaylistResult.Media
                    val segs = fresh?.segments.orEmpty()
                    for (seg in segs) {
                        if (stopFlag.get() || !isActive) break
                        if (seg.isInit && seenSeq.contains(-1L)) continue
                        if (!seg.isInit && !seenSeq.add(seg.mediaSequence)) continue
                        if (seg.isInit) seenSeq.add(-1L)
                        val bytes = downloadAndDecryptSegment(seg, job.headers) ?: continue
                        out.write(bytes)
                        bytesWritten += bytes.size
                        segCount++
                        putJob(
                            (synchronized(jobsById) { jobsById[job.id] } ?: job).copy(
                                bytesDone = bytesWritten,
                                segmentsDoneCount = segCount,
                                activeConnections = 1,
                                isLiveRecording = true
                            )
                        )
                    }
                    if (fresh != null && !fresh.isLive) break
                    val pollMs = ((fresh?.targetDurationSec ?: 4.0) * 500.0).toLong().coerceIn(1500L, 6000L)
                    delay(pollMs)
                }
                out.flush()
            }
            if (outFile.exists() && outFile.length() > 0L) {
                completeJob(job.id, outFile, outFile.length(), 0L)
            } else {
                failJob(job.id, DownloadErrorCode.SEGMENT_FAILED, "Live recording saved 0 bytes.")
            }
            return@coroutineScope
        }

        // VOD AIMD Parallel Segment Download (scales 4..24 in-flight requests, backs off cleanly on 429/503)
        val segments = mediaParsed.segments
        val maxConcurrency = computeSegmentConcurrency(job.turboMode)
        val minConcurrency = min(4, maxConcurrency)
        val activeCap = AtomicInteger(min(maxConcurrency, max(minConcurrency, maxConcurrency / 2)))
        val smoothStreak = AtomicInteger(0)
        val cooldownUntilMs = AtomicLong(0L)
        val totalSegs = segments.size
        val doneSegs = AtomicInteger(0)
        val failedSegs = AtomicInteger(0)
        val totalBytesDone = AtomicLong(0L)
        val startNs = System.nanoTime()

        putJob(
            job.copy(
                state = DownloadState.DOWNLOADING,
                containerExt = ext,
                segmentsTotalCount = totalSegs,
                segmentsDoneCount = 0,
                activeConnections = activeCap.get(),
                maxConnections = maxConcurrency,
                activeLimitReason = "AIMD HLS (${activeCap.get()}/${maxConcurrency}x)"
            ),
            forcePersist = true,
            forceEmit = true
        )

        val queue = java.util.concurrent.ConcurrentLinkedDeque(segments)
        val failedList = java.util.concurrent.ConcurrentLinkedQueue<DownloadSegment>()
        val workers = (0 until maxConcurrency).map { workerId ->
            async(Dispatchers.IO) {
                while (isActive && isCurrentRun(job.id, runToken)) {
                    if (doneSegs.get() + failedSegs.get() >= totalSegs) break
                    if (workerId >= activeCap.get()) {
                        if (queue.isEmpty()) break
                        delay(150L)
                        continue
                    }
                    val waitMs = cooldownUntilMs.get() - System.currentTimeMillis()
                    if (waitMs > 0L) delay(waitMs)
                    val seg = queue.pollFirst() ?: break
                    val targetName = if (seg.isInit) "init.seg" else String.format(Locale.US, "seg_%05d.seg", seg.index)
                    val segFile = File(segDir, targetName)
                    if (segFile.exists() && segFile.length() > 0L) {
                        doneSegs.incrementAndGet()
                        totalBytesDone.addAndGet(segFile.length())
                        continue
                    }
                    val bytes = downloadAndDecryptSegment(seg, job.headers) { retryAfterMs ->
                        val nextCap = max(minConcurrency, (activeCap.get() * 3) / 5)
                        activeCap.set(nextCap)
                        smoothStreak.set(0)
                        cooldownUntilMs.set(max(cooldownUntilMs.get(), System.currentTimeMillis() + retryAfterMs))
                    }
                    if (!isActive || !isCurrentRun(job.id, runToken)) break
                    if (bytes == null || bytes.isEmpty()) {
                        failedList.add(seg)
                        failedSegs.incrementAndGet()
                    } else {
                        if (smoothStreak.incrementAndGet() >= 8) {
                            smoothStreak.set(0)
                            val curCap = activeCap.get()
                            if (curCap < maxConcurrency) activeCap.compareAndSet(curCap, curCap + 1)
                        }
                        val tmpSeg = File(segDir, "$targetName.tmp")
                        tmpSeg.writeBytes(bytes)
                        if (!tmpSeg.renameTo(segFile)) {
                            segFile.writeBytes(bytes)
                            tmpSeg.delete()
                        }
                        val dCount = doneSegs.incrementAndGet()
                        val bTotal = totalBytesDone.addAndGet(bytes.size.toLong())
                        val dt = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.2)
                        val bps = (bTotal / dt).toLong()
                        val estTotal = if (dCount > 0) (bTotal * totalSegs) / dCount else -1L
                        val eta = if (bps > 0L && estTotal > bTotal) (estTotal - bTotal) / bps else -1L
                        val cur = synchronized(jobsById) { jobsById[job.id] } ?: job
                        if (cur.state == DownloadState.PAUSED) break
                        putJob(
                            cur.copy(
                                bytesDone = bTotal,
                                bytesTotal = estTotal,
                                segmentsDoneCount = dCount,
                                segmentsTotalCount = totalSegs,
                                speedBps = bps,
                                etaSec = eta,
                                activeConnections = activeCap.get(),
                                maxConnections = maxConcurrency,
                                activeLimitReason = "AIMD HLS (${activeCap.get()}x)"
                            )
                        )
                    }
                }
            }
        }
        workers.awaitAll()

        if (!isActive || !isCurrentRun(job.id, runToken)) return@coroutineScope
        var curState = synchronized(jobsById) { jobsById[job.id]?.state }
        if (curState == DownloadState.PAUSED || curState == DownloadState.CANCELED) return@coroutineScope

        // Second recovery pass for transiently failed segments using gentle 2x concurrency
        if (failedList.isNotEmpty() && failedList.size < totalSegs) {
            delay(800L)
            val retryQueue = java.util.concurrent.ConcurrentLinkedDeque(failedList)
            failedList.clear()
            failedSegs.set(0)
            val retryWorkers = (0 until min(2, retryQueue.size)).map {
                async(Dispatchers.IO) {
                    while (isActive && isCurrentRun(job.id, runToken)) {
                        val seg = retryQueue.pollFirst() ?: break
                        val targetName = if (seg.isInit) "init.seg" else String.format(Locale.US, "seg_%05d.seg", seg.index)
                        val segFile = File(segDir, targetName)
                        if (segFile.exists() && segFile.length() > 0L) continue
                        val bytes = downloadAndDecryptSegment(seg, job.headers)
                        if (!isActive || !isCurrentRun(job.id, runToken)) break
                        if (bytes == null || bytes.isEmpty()) {
                            failedSegs.incrementAndGet()
                        } else {
                            val tmpSeg = File(segDir, "$targetName.tmp")
                            tmpSeg.writeBytes(bytes)
                            if (!tmpSeg.renameTo(segFile)) {
                                segFile.writeBytes(bytes)
                                tmpSeg.delete()
                            }
                            val dCount = doneSegs.incrementAndGet()
                            val bTotal = totalBytesDone.addAndGet(bytes.size.toLong())
                            val cur = synchronized(jobsById) { jobsById[job.id] } ?: job
                            if (cur.state == DownloadState.PAUSED) break
                            putJob(
                                cur.copy(
                                    bytesDone = bTotal,
                                    segmentsDoneCount = dCount,
                                    segmentsTotalCount = totalSegs,
                                    activeConnections = 2
                                )
                            )
                        }
                    }
                }
            }
            retryWorkers.awaitAll()
            curState = synchronized(jobsById) { jobsById[job.id]?.state }
            if (curState == DownloadState.PAUSED || curState == DownloadState.CANCELED) return@coroutineScope
        }

        if (failedSegs.get() >= totalSegs || failedSegs.get() > max(1, (totalSegs * 0.05).toInt())) {
            failJob(job.id, DownloadErrorCode.SEGMENT_FAILED, "${failedSegs.get()} of $totalSegs segments failed.", runToken)
            return@coroutineScope
        }

        // Assemble sequentially into final app-private file
        putJob(
            (synchronized(jobsById) { jobsById[job.id] } ?: job).copy(
                state = DownloadState.POSTPROCESSING,
                activeLimitReason = "Assembling segments inside app vault..."
            ),
            forceEmit = true
        )
        BufferedOutputStream(FileOutputStream(outFile), IO_BUFFER_BYTES).use { out ->
            val initFile = File(segDir, "init.seg")
            if (initFile.exists()) {
                FileInputStream(initFile).use { it.copyTo(out, IO_BUFFER_BYTES) }
            }
            segments.filter { !it.isInit }.sortedBy { it.index }.forEach { seg ->
                val f = File(segDir, String.format(Locale.US, "seg_%05d.seg", seg.index))
                if (f.exists()) FileInputStream(f).use { it.copyTo(out, IO_BUFFER_BYTES) }
            }
            out.flush()
        }
        runCatching { segDir.deleteRecursively() }
        if (!outFile.exists() || outFile.length() <= 0L) {
            failJob(job.id, DownloadErrorCode.VERIFY_FAILED, "Assembled HLS file is empty.", runToken)
            return@coroutineScope
        }
        completeJob(job.id, outFile, outFile.length(), 0L, runToken)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // DASH (.mpd) ENGINE (Parallel video+audio + Android MediaMuxer)
    // ──────────────────────────────────────────────────────────────────────────

    private suspend fun runDashDownload(initialJob: DownloadJob, jobDir: File, runToken: Long) = coroutineScope {
        var job = initialJob
        putJob(job.copy(state = DownloadState.RESOLVING, activeLimitReason = "Parsing DASH manifest..."), forceEmit = true)
        val xmlRes = fetchTextWithResult(job.resolvedUrl, job.headers)
        val xml = xmlRes.body
        val xmlCode = xmlRes.statusCode
        if (xml == null) {
            if (isCurrentRun(job.id, runToken) && isActive) {
                val detail = if (xmlCode > 0) " (HTTP $xmlCode)" else ""
                failJob(job.id, DownloadErrorCode.MANIFEST_INVALID, "Unable to fetch DASH manifest$detail.", runToken)
            }
            return@coroutineScope
        }
        val effectiveMpdUrl = xmlRes.finalUrl.ifBlank { job.resolvedUrl }
        val manifest = DownloadParsers.parseDashManifest(xml, effectiveMpdUrl)
        if (manifest.hasDrm) {
            failJob(job.id, DownloadErrorCode.DRM_PROTECTED, manifest.drmMessage, runToken)
            return@coroutineScope
        }
        if (manifest.variants.isEmpty()) {
            failJob(job.id, DownloadErrorCode.MANIFEST_INVALID, "No playable representations found in MPD.", runToken)
            return@coroutineScope
        }
        val chosen = when {
            job.selectedVariantId == "__auto_best__" -> manifest.variants.first()
            !job.selectedVariantId.isNullOrBlank() -> manifest.variants.firstOrNull { it.id == job.selectedVariantId }
                ?: manifest.variants.firstOrNull { it.label.equals(job.selectedVariantLabel, true) }
                ?: manifest.variants.firstOrNull()
            else -> null
        }
        if (chosen == null) {
            putJob(
                job.copy(
                    state = DownloadState.AWAITING_CHOICE,
                    variants = manifest.variants,
                    activeLimitReason = "Choose DASH quality to start"
                ),
                forcePersist = true,
                forceEmit = true
            )
            return@coroutineScope
        }

        val videoRepId = chosen.url.substringAfter("#rep=", "")
        val audioRepId = chosen.audioUrl?.substringAfter("#rep=", "").orEmpty()
        val videoTrack = DownloadParsers.resolveDashTrackSegments(xml, effectiveMpdUrl, videoRepId, TrackType.VIDEO)
        val audioTrack = if (audioRepId.isNotBlank()) {
            DownloadParsers.resolveDashTrackSegments(xml, effectiveMpdUrl, audioRepId, TrackType.AUDIO)
        } else null

        if (videoTrack.segments.isEmpty()) {
            failJob(job.id, DownloadErrorCode.MANIFEST_INVALID, "DASH representation has no downloadable segments.", runToken)
            return@coroutineScope
        }

        val totalSegCount = videoTrack.segments.size + (audioTrack?.segments?.size ?: 0)
        val concurrency = computeSegmentConcurrency(job.turboMode)
        val doneSegs = AtomicInteger(0)
        val bytesDone = AtomicLong(0L)
        val startNs = System.nanoTime()

        putJob(
            job.copy(
                state = DownloadState.DOWNLOADING,
                selectedVariantId = chosen.id,
                selectedVariantLabel = chosen.label,
                segmentsTotalCount = totalSegCount,
                activeConnections = concurrency,
                maxConnections = concurrency,
                activeLimitReason = "Parallel DASH (${concurrency}x segments)"
            ),
            forcePersist = true,
            forceEmit = true
        )

        val videoFile = File(jobDir, "dash_video.${videoTrack.containerExt}")
        val audioFile = if (audioTrack != null && audioTrack.segments.isNotEmpty()) {
            File(jobDir, "dash_audio.${audioTrack.containerExt}")
        } else null

        val vDir = File(jobDir, "dash_v").apply { mkdirs() }
        val aDir = File(jobDir, "dash_a").apply { if (audioFile != null) mkdirs() }

        // Download video and audio fMP4 tracks CONCURRENTLY (matching PDF multi-track DASH architecture)
        val videoConcurrency = if (audioFile != null) max(4, (concurrency * 3) / 4) else concurrency
        val audioConcurrency = if (audioFile != null) max(2, concurrency - videoConcurrency) else 0
        val videoDeferred = async {
            downloadDashTrack(videoTrack, vDir, videoFile, job.headers, videoConcurrency, job.id, totalSegCount, doneSegs, bytesDone, startNs)
        }
        val audioDeferred = if (audioTrack != null && audioFile != null) {
            async {
                downloadDashTrack(audioTrack, aDir, audioFile, job.headers, audioConcurrency, job.id, totalSegCount, doneSegs, bytesDone, startNs)
            }
        } else null

        val videoOk = videoDeferred.await()
        val audioOk = audioDeferred?.await() ?: true

        if (!isActive || !isCurrentRun(job.id, runToken)) return@coroutineScope
        val afterState = synchronized(jobsById) { jobsById[job.id]?.state }
        if (afterState == DownloadState.PAUSED || afterState == DownloadState.CANCELED) return@coroutineScope

        if (!videoOk) {
            failJob(job.id, DownloadErrorCode.SEGMENT_FAILED, "Failed to download DASH video track.", runToken)
            return@coroutineScope
        }

        val finalExt = if (videoTrack.containerExt == "webm") "webm" else "mp4"
        val finalFile = File(jobDir, sanitizeDownloadFileName(job.title, finalExt))

        putJob(
            (synchronized(jobsById) { jobsById[job.id] } ?: job).copy(
                state = DownloadState.POSTPROCESSING,
                activeLimitReason = "Muxing video & audio inside app vault..."
            ),
            forceEmit = true
        )

        if (audioOk && audioFile != null && audioFile.exists() && audioFile.length() > 0L && finalExt == "mp4") {
            val muxed = muxMp4Tracks(videoFile, audioFile, finalFile)
            if (!muxed) {
                if (finalFile.exists()) finalFile.delete()
                if (!videoFile.renameTo(finalFile)) {
                    videoFile.copyTo(finalFile, overwrite = true)
                }
            }
        } else {
            if (finalFile.exists()) finalFile.delete()
            if (!videoFile.renameTo(finalFile)) {
                videoFile.copyTo(finalFile, overwrite = true)
            }
        }

        runCatching { videoFile.delete(); audioFile?.delete(); vDir.deleteRecursively(); aDir.deleteRecursively() }
        if (!finalFile.exists() || finalFile.length() <= 0L) {
            failJob(job.id, DownloadErrorCode.VERIFY_FAILED, "DASH output file is empty.", runToken)
            return@coroutineScope
        }
        completeJob(job.id, finalFile, finalFile.length(), 0L, runToken)
    }

    private suspend fun downloadDashTrack(
        track: DashTrackSegments,
        segDir: File,
        outFile: File,
        headers: Map<String, String>,
        concurrency: Int,
        jobId: String,
        totalSegCount: Int,
        doneSegs: AtomicInteger,
        bytesDone: AtomicLong,
        startNs: Long
    ): Boolean = coroutineScope {
        segDir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { runCatching { it.delete() } }
        val initFile = File(segDir, "init.seg")
        if (!track.initUrl.isNullOrBlank()) {
            if (initFile.exists() && initFile.length() > 0L) {
                bytesDone.addAndGet(initFile.length())
            } else {
                val initBytes = downloadBytesWithRetry(track.initUrl, headers, -1L, -1L)
                    ?.takeIf { it.isNotEmpty() } ?: return@coroutineScope false
                val tmpInit = File(segDir, "init.seg.tmp")
                tmpInit.writeBytes(initBytes)
                if (!tmpInit.renameTo(initFile)) {
                    initFile.writeBytes(initBytes)
                    tmpInit.delete()
                }
                bytesDone.addAndGet(initBytes.size.toLong())
            }
        }
        val queue = java.util.concurrent.ConcurrentLinkedDeque(track.segments)
        val failed = AtomicInteger(0)
        val failedList = java.util.concurrent.ConcurrentLinkedQueue<DownloadSegment>()
        val workers = (0 until concurrency).map {
            async(Dispatchers.IO) {
                while (isActive) {
                    val seg = queue.pollFirst() ?: break
                    val segName = String.format(Locale.US, "s_%05d.seg", seg.index)
                    val f = File(segDir, segName)
                    if (f.exists() && f.length() > 0L) {
                        doneSegs.incrementAndGet()
                        bytesDone.addAndGet(f.length())
                        continue
                    }
                    val data = downloadBytesWithRetry(seg.url, headers, seg.byteRangeStart, seg.byteRangeEnd)
                    if (!isActive) break
                    if (data == null || data.isEmpty()) {
                        failedList.add(seg)
                        failed.incrementAndGet()
                    } else {
                        val tmpSeg = File(segDir, "$segName.tmp")
                        tmpSeg.writeBytes(data)
                        if (!tmpSeg.renameTo(f)) {
                            f.writeBytes(data)
                            tmpSeg.delete()
                        }
                        val d = doneSegs.incrementAndGet()
                        val b = bytesDone.addAndGet(data.size.toLong())
                        val dt = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.2)
                        val bps = (b / dt).toLong()
                        val cur = synchronized(jobsById) { jobsById[jobId] }
                        if (cur != null && cur.state != DownloadState.PAUSED) {
                            val est = if (d > 0) (b * totalSegCount) / d else -1L
                            putJob(
                                cur.copy(
                                    bytesDone = b,
                                    bytesTotal = est,
                                    segmentsDoneCount = d,
                                    segmentsTotalCount = totalSegCount,
                                    speedBps = bps,
                                    etaSec = if (bps > 0L && est > b) (est - b) / bps else -1L
                                )
                            )
                        }
                    }
                }
            }
        }
        workers.awaitAll()
        if (!isActive) return@coroutineScope false
        if (failedList.isNotEmpty() && failedList.size < track.segments.size) {
            delay(800L)
            val retryQueue = java.util.concurrent.ConcurrentLinkedDeque(failedList)
            failed.set(0)
            val retryWorkers = (0 until min(2, retryQueue.size)).map {
                async(Dispatchers.IO) {
                    while (isActive) {
                        val seg = retryQueue.pollFirst() ?: break
                        val segName = String.format(Locale.US, "s_%05d.seg", seg.index)
                        val f = File(segDir, segName)
                        if (f.exists() && f.length() > 0L) continue
                        val data = downloadBytesWithRetry(seg.url, headers, seg.byteRangeStart, seg.byteRangeEnd)
                        if (!isActive) break
                        if (data == null || data.isEmpty()) {
                            failed.incrementAndGet()
                        } else {
                            val tmpSeg = File(segDir, "$segName.tmp")
                            tmpSeg.writeBytes(data)
                            if (!tmpSeg.renameTo(f)) {
                                f.writeBytes(data)
                                tmpSeg.delete()
                            }
                            doneSegs.incrementAndGet()
                            bytesDone.addAndGet(data.size.toLong())
                        }
                    }
                }
            }
            retryWorkers.awaitAll()
            if (!isActive) return@coroutineScope false
        }
        if (failed.get() >= track.segments.size || failed.get() > max(1, (track.segments.size * 0.05).toInt())) return@coroutineScope false
        BufferedOutputStream(FileOutputStream(outFile), IO_BUFFER_BYTES).use { out ->
            if (initFile.exists()) FileInputStream(initFile).use { it.copyTo(out, IO_BUFFER_BYTES) }
            track.segments.sortedBy { it.index }.forEach { s ->
                val f = File(segDir, String.format(Locale.US, "s_%05d.seg", s.index))
                if (f.exists()) FileInputStream(f).use { it.copyTo(out, IO_BUFFER_BYTES) }
            }
            out.flush()
        }
        outFile.exists() && outFile.length() > 0L
    }

    private fun muxMp4Tracks(videoFile: File, audioFile: File, outputFile: File): Boolean {
        var muxer: MediaMuxer? = null
        val vExt = MediaExtractor()
        val aExt = MediaExtractor()
        return try {
            vExt.setDataSource(videoFile.absolutePath)
            aExt.setDataSource(audioFile.absolutePath)
            var vTrackIdx = -1
            var vFormat: MediaFormat? = null
            for (i in 0 until vExt.trackCount) {
                val f = vExt.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    vTrackIdx = i; vFormat = f; break
                }
            }
            var aTrackIdx = -1
            var aFormat: MediaFormat? = null
            for (i in 0 until aExt.trackCount) {
                val f = aExt.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    aTrackIdx = i; aFormat = f; break
                }
            }
            if (vTrackIdx < 0 || vFormat == null) return false

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outV = muxer.addTrack(vFormat)
            val outA = if (aTrackIdx >= 0 && aFormat != null) muxer.addTrack(aFormat) else -1
            muxer.start()

            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()

            vExt.selectTrack(vTrackIdx)
            while (true) {
                val sz = vExt.readSampleData(buffer, 0)
                if (sz < 0) break
                info.offset = 0
                info.size = sz
                info.presentationTimeUs = vExt.sampleTime
                info.flags = if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(outV, buffer, info)
                if (!vExt.advance()) break
            }

            if (outA >= 0) {
                aExt.selectTrack(aTrackIdx)
                while (true) {
                    val sz = aExt.readSampleData(buffer, 0)
                    if (sz < 0) break
                    info.offset = 0
                    info.size = sz
                    info.presentationTimeUs = aExt.sampleTime
                    info.flags = 0
                    muxer.writeSampleData(outA, buffer, info)
                    if (!aExt.advance()) break
                }
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { vExt.release() }
            runCatching { aExt.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // ICY / SHOUTCAST AUDIO RECORDER
    // ──────────────────────────────────────────────────────────────────────────

    private suspend fun runIcyRecording(job: DownloadJob, jobDir: File) {
        val ext = if (job.containerExt == "aac") "aac" else "mp3"
        val outFile = File(jobDir, sanitizeDownloadFileName(job.title, ext))
        val stopFlag = liveStopFlags.getOrPut(job.id) { java.util.concurrent.atomic.AtomicBoolean(false) }

        putJob(
            job.copy(
                state = DownloadState.DOWNLOADING,
                isLiveRecording = true,
                containerExt = ext,
                activeConnections = 1,
                activeLimitReason = "Recording ICY audio — tap Stop & Save anytime"
            ),
            forcePersist = true,
            forceEmit = true
        )

        val reqBuilder = Request.Builder()
            .url(job.resolvedUrl)
            .header("Icy-MetaData", "1")
            .header("Accept-Encoding", "identity")
        applyHeaders(reqBuilder, job.headers)

        var totalBytes = 0L
        var lastEmit = 0L
        var lastBytes = 0L
        var lastNs = System.nanoTime()
        var currentTrack = ""

        executeTrackedCall(job.id, 0L, httpClient, reqBuilder.build()) { res ->
            if (!res.isSuccessful) {
                failJob(job.id, DownloadErrorCode.HTTP_4XX, "ICY stream returned HTTP ${res.code}.")
                return
            }
            val metaInt = res.header("icy-metaint")?.toIntOrNull() ?: 0
            val raw = BufferedInputStream(res.body?.byteStream() ?: throw IOException("Empty ICY stream"))
            BufferedOutputStream(FileOutputStream(outFile), IO_BUFFER_BYTES).use { out ->
                val buf = ByteArray(16 * 1024)
                var untilMeta = metaInt
                while (!stopFlag.get()) {
                    val toRead = if (metaInt > 0) min(buf.size, untilMeta) else buf.size
                    val r = raw.read(buf, 0, toRead)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    totalBytes += r
                    if (metaInt > 0) {
                        untilMeta -= r
                        if (untilMeta == 0) {
                            val lenByte = raw.read()
                            if (lenByte < 0) break
                            val metaLen = lenByte * 16
                            if (metaLen > 0) {
                                val metaBuf = ByteArray(metaLen)
                                var mRead = 0
                                while (mRead < metaLen) {
                                    val mr = raw.read(metaBuf, mRead, metaLen - mRead)
                                    if (mr <= 0) break
                                    mRead += mr
                                }
                                val metaStr = String(metaBuf, 0, mRead, Charsets.UTF_8)
                                val m = Regex("""StreamTitle='([^']*)'""").find(metaStr)
                                if (m != null && m.groupValues[1].isNotBlank()) {
                                    currentTrack = m.groupValues[1].trim()
                                }
                            }
                            untilMeta = metaInt
                        }
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastEmit >= UI_EMIT_INTERVAL_MS) {
                        val ns = System.nanoTime()
                        val dt = ((ns - lastNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                        val bps = ((totalBytes - lastBytes) / dt).toLong().coerceAtLeast(0L)
                        lastBytes = totalBytes
                        lastNs = ns
                        lastEmit = now
                        val cur = synchronized(jobsById) { jobsById[job.id] } ?: job
                        putJob(
                            cur.copy(
                                bytesDone = totalBytes,
                                speedBps = bps,
                                liveTrackTitle = currentTrack,
                                isLiveRecording = true
                            )
                        )
                    }
                }
                out.flush()
            }
        }
        if (outFile.exists() && outFile.length() > 0L) {
            completeJob(job.id, outFile, outFile.length(), 0L)
        } else {
            failJob(job.id, DownloadErrorCode.NETWORK, "ICY recording ended with 0 bytes.")
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // SEGMENT & NETWORK HELPERS
    // ──────────────────────────────────────────────────────────────────────────

    private fun isSoftErrorOrZipMagic(buf: ByteArray, len: Int): Boolean {
        if (len >= 4 && buf[0] == 0x50.toByte() && buf[1] == 0x4B.toByte() &&
            buf[2] == 0x03.toByte() && buf[3] == 0x04.toByte()
        ) {
            return true
        }
        if (len >= 8) {
            val headText = String(buf, 0, min(len, 256), Charsets.UTF_8)
                .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                .lowercase(Locale.US)
            if (headText.startsWith("<!doctype") || headText.startsWith("<html") ||
                headText.startsWith("<head") || headText.startsWith("<body") ||
                headText.startsWith("{\"error\"")
            ) {
                return true
            }
        }
        return false
    }

    private suspend fun downloadAndDecryptSegment(
        seg: DownloadSegment,
        headers: Map<String, String>,
        onRateLimited: ((Long) -> Unit)? = null
    ): ByteArray? {
        val raw = downloadBytesWithRetry(seg.url, headers, seg.byteRangeStart, seg.byteRangeEnd, onRateLimited) ?: return null
        val keyUrl = seg.keyUrl ?: return raw
        val key = hlsKeyCache[keyUrl] ?: downloadBytesWithRetry(keyUrl, headers, -1L, -1L, onRateLimited)?.also {
            if (it.size == 16) hlsKeyCache[keyUrl] = it
        } ?: return null
        if (key.size != 16) return null
        val iv = if (!seg.ivHex.isNullOrBlank()) {
            hexToBytes(seg.ivHex.padStart(32, '0').takeLast(32)) ?: return null
        } else {
            val out = ByteArray(16)
            var seq = seg.mediaSequence
            for (i in 15 downTo 8) {
                out[i] = (seq and 0xFFL).toByte()
                seq = seq ushr 8
            }
            out
        }
        return runCatching {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            cipher.doFinal(raw)
        }.getOrNull()
    }

    private suspend fun downloadBytesWithRetry(
        url: String,
        headers: Map<String, String>,
        rangeStart: Long,
        rangeEnd: Long,
        onRateLimited: ((Long) -> Unit)? = null
    ): ByteArray? {
        var attempt = 0
        var stripRefOrigin = false
        while (attempt <= MAX_RETRIES_PER_PIECE && currentCoroutineContext().isActive) {
            try {
                val activeHeaders = if (stripRefOrigin) {
                    headers.filterKeys { k -> !k.equals("Referer", true) && !k.equals("Origin", true) }
                } else headers
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("Accept-Encoding", "identity")
                applyHeaders(reqBuilder, activeHeaders)
                if (rangeStart >= 0L && rangeEnd >= rangeStart) {
                    reqBuilder.header("Range", "bytes=$rangeStart-$rangeEnd")
                }
                httpClient.newCall(reqBuilder.build()).execute().use { res ->
                    if (res.code in setOf(401, 404, 410, 451, 452, 453, 455, 456, 458, 462, 463)) return null
                    if (res.code == 403 || res.code == 454 || res.code == 457 || res.code == 461) {
                        val canStrip = !stripRefOrigin && headers.keys.any {
                            it.equals("Referer", true) || it.equals("Origin", true)
                        }
                        if (canStrip || attempt < 2) {
                            if (canStrip && attempt >= 1) stripRefOrigin = true
                            attempt++
                            delay(parseRetryAfterMs(res.header("Retry-After"), attempt))
                            return@use
                        }
                        return null
                    }
                    if (res.code == 408 || res.code == 429 || res.code >= 500) {
                        val waitMs = parseRetryAfterMs(res.header("Retry-After"), attempt)
                        if (res.code == 429 || res.code == 503) {
                            onRateLimited?.invoke(waitMs)
                        }
                        delay(waitMs)
                        attempt++
                        return@use
                    }
                    if (!res.isSuccessful && res.code != 206) return null
                    val ct = res.header("Content-Type").orEmpty().lowercase(Locale.US)
                    if (ct.contains("text/html") || ct.contains("application/json")) return null
                    val bytes = res.body?.bytes() ?: return null
                    if (bytes.isEmpty()) return null
                    if (isSoftErrorOrZipMagic(bytes, bytes.size)) return null
                    if (bytes.size >= 8) {
                        val headText = String(bytes, 0, min(bytes.size, 64), Charsets.UTF_8)
                            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                            .lowercase(Locale.US)
                        if (headText.startsWith("#extm3u")) return null
                    }
                    applySpeedLimit(bytes.size)
                    return bytes
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                attempt++
                if (attempt > MAX_RETRIES_PER_PIECE) return null
                delay(backoffDelayMs(attempt))
            } catch (_: IllegalArgumentException) {
                return null
            }
        }
        return null
    }

    private data class FetchedTextResult(
        val body: String?,
        val statusCode: Int,
        val finalUrl: String
    )

    private fun fetchText(url: String, headers: Map<String, String>): String? {
        return fetchTextWithResult(url, headers).body
    }

    private fun fetchTextWithStatus(url: String, headers: Map<String, String>): Pair<String?, Int> {
        val res = fetchTextWithResult(url, headers)
        return res.body to res.statusCode
    }

    private fun fetchTextWithResult(url: String, headers: Map<String, String>): FetchedTextResult {
        var lastCode = 0
        var lastUrl = url
        val cleanHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(headers)
        val strippedHeaders = cleanHeaders.filterKeys { k ->
            !k.equals("Referer", true) && !k.equals("Origin", true)
        }
        val desktopHeaders = LinkedHashMap<String, String>(cleanHeaders).apply {
            keys.filter { it.equals("User-Agent", true) }.toList().forEach { remove(it) }
            put("User-Agent", PlayerPlaybackNetworking.DESKTOP_CHROME_USER_AGENT)
        }
        val attempts: List<Pair<OkHttpClient, Map<String, String>>> = listOf(
            manifestHttpClient to cleanHeaders,
            PlayerPlaybackNetworking.streamingHttpClient to desktopHeaders,
            PlayerPlaybackNetworking.streamingHttpClient to strippedHeaders
        )
        for ((idx, pair) in attempts.withIndex()) {
            val (client, hdrs) = pair
            try {
                val reqBuilder = Request.Builder().url(url).header("Accept-Encoding", "identity")
                applyHeaders(reqBuilder, hdrs)
                client.newCall(reqBuilder.build()).execute().use { res ->
                    lastCode = res.code
                    lastUrl = res.request.url.toString().ifBlank { url }
                    if (res.isSuccessful) {
                        val body = res.body?.string()
                        if (!body.isNullOrBlank()) return FetchedTextResult(body, res.code, lastUrl)
                    } else if (res.code == 404 || res.code == 410) {
                        return FetchedTextResult(null, res.code, lastUrl)
                    }
                }
            } catch (_: Exception) {
                if (idx == attempts.lastIndex) break
            }
            if (idx < attempts.lastIndex) {
                runCatching { Thread.sleep(100L) }
            }
        }
        return FetchedTextResult(null, lastCode, lastUrl)
    }

    private fun verifyIfRangeMatches(job: DownloadJob): Boolean {
        val strongTag = strongEtagOrNull(job.etag)
        // Without a strong validator (strong ETag/Last-Modified), trust the existing chunk offsets directly
        // and let chunk workers handle HTTP 200/416 if the server actually changed.
        if (strongTag == null && job.lastModified.isBlank()) return true
        return runCatching {
            val reqBuilder = Request.Builder().url(job.resolvedUrl).header("Range", "bytes=0-0")
            applyHeaders(reqBuilder, job.headers)
            if (strongTag != null) reqBuilder.header("If-Range", strongTag)
            else if (job.lastModified.isNotBlank()) reqBuilder.header("If-Range", job.lastModified)
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                // Only discard saved chunks if server explicitly reports the resource changed / rejected range.
                res.code != 200 && res.code != 412
            }
        }.getOrDefault(true)
    }

    private fun applyHeaders(builder: Request.Builder, headers: Map<String, String>) {
        if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            builder.header("User-Agent", PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT)
        }
        headers.forEach { (k, v) ->
            val key = k.trim()
            val value = v.trim()
            val lower = key.lowercase(Locale.US)
            if (key.isNotBlank() && value.isNotBlank() &&
                lower != "range" &&
                lower != "host" &&
                lower != "content-length" &&
                lower != "transfer-encoding" &&
                lower != "connection" &&
                lower != "accept-encoding" &&
                lower != "x-feed-language" &&
                lower != "x-server-name" &&
                lower != "x-source-label"
            ) {
                runCatching { builder.header(key, value) }
            }
        }
    }

    private suspend fun applySpeedLimit(bytesRead: Int) {
        val limit = _settings.value.speedLimitBytesPerSec
        if (limit <= 0L || bytesRead <= 0) return
        var waitMs = 0L
        synchronized(tokenLock) {
            val now = System.nanoTime()
            val elapsedSec = ((now - tokenLastRefillNs) / 1_000_000_000.0).coerceAtLeast(0.0)
            tokenLastRefillNs = now
            tokenAvailableBytes = min(limit.toDouble(), tokenAvailableBytes + elapsedSec * limit.toDouble())
            if (tokenAvailableBytes >= bytesRead) {
                tokenAvailableBytes -= bytesRead
            } else {
                val deficit = bytesRead - tokenAvailableBytes
                tokenAvailableBytes = 0.0
                waitMs = ((deficit / limit.toDouble()) * 1000.0).toLong().coerceAtMost(500L)
            }
        }
        if (waitMs > 0L) delay(waitMs)
    }

    private fun chooseChunkSize(totalBytes: Long, turbo: Boolean): Long {
        val maxChunk = if (turbo) MAX_CHUNK_SIZE_TURBO else MAX_CHUNK_SIZE_NORMAL
        val desired = totalBytes / if (turbo) 24L else 12L
        return desired.coerceIn(MIN_CHUNK_SIZE, maxChunk)
    }

    private fun computeMaxConnections(turbo: Boolean): Int {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val isWifi = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            ?.let { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) }
            ?: true
        return when {
            turbo && isWifi -> 24
            turbo -> 16
            isWifi -> 16
            else -> 8
        }
    }

    private fun computeSegmentConcurrency(turbo: Boolean): Int {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val isWifi = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            ?.let { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) }
            ?: true
        return when {
            turbo && isWifi -> 24
            turbo -> 12
            isWifi -> 10
            else -> 4
        }
    }

    private fun computeMedianWorkerSpeed(values: List<Long>): Long {
        if (values.size < 2) return 0L
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }

    private fun parseRetryAfterMs(header: String?, attempt: Int): Long {
        val sec = header?.trim()?.toLongOrNull()
        if (sec != null && sec > 0L) return (sec * 1000L).coerceAtMost(30_000L)
        return backoffDelayMs(attempt + 1)
    }

    private fun backoffDelayMs(attempt: Int): Long {
        val exp = (1000L shl min(attempt, 5)).coerceAtMost(30_000L)
        return exp + Random.nextLong(100L, 650L)
    }

    private fun hexToBytes(hex: String): ByteArray? {
        val clean = hex.trim()
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        return runCatching {
            val out = ByteArray(clean.length / 2)
            for (i in out.indices) {
                val hi = clean[i * 2].digitToInt(16)
                val lo = clean[i * 2 + 1].digitToInt(16)
                out[i] = ((hi shl 4) + lo).toByte()
            }
            out
        }.getOrNull()
    }

    // ──────────────────────────────────────────────────────────────────────────
    // STATE TRANSITIONS & PERSISTENCE
    // ──────────────────────────────────────────────────────────────────────────

    private fun completeJob(jobId: String, file: File, finalSize: Long, finalSpeed: Long, runToken: Long = 0L) {
        if (!isCurrentRun(jobId, runToken)) return
        val cur = synchronized(jobsById) { jobsById[jobId] } ?: return
        putJob(
            cur.copy(
                state = DownloadState.COMPLETED,
                outputPath = file.absolutePath,
                fileName = file.name,
                bytesDone = finalSize,
                bytesTotal = finalSize,
                speedBps = 0L,
                etaSec = 0L,
                activeConnections = 0,
                activeLimitReason = "Saved in app vault",
                chunks = emptyList(),
                isLiveRecording = false,
                updatedAt = System.currentTimeMillis()
            ),
            forcePersist = true,
            forceEmit = true
        )
        refreshStorageStats()
    }

    private fun failJob(jobId: String, code: DownloadErrorCode, message: String, runToken: Long = 0L) {
        if (!isCurrentRun(jobId, runToken)) return
        val cur = synchronized(jobsById) { jobsById[jobId] } ?: return
        if (cur.state == DownloadState.PAUSED || cur.state == DownloadState.CANCELED || cur.state == DownloadState.COMPLETED) {
            return
        }
        // Automatically rotate to backup mirrors only before meaningful byte/segment progress exists,
        // or keep the exact job on disk once substantial partial data is saved for user resume.
        val isTerminalAbort = code == DownloadErrorCode.NO_SPACE ||
            code == DownloadErrorCode.CANCELED ||
            code == DownloadErrorCode.STORAGE_DENIED
        val canFallback = !isTerminalAbort &&
            cur.fallbackSources.isNotEmpty() &&
            cur.bytesDone < 512L * 1024L &&
            cur.segmentsDoneCount == 0
        if (canFallback) {
            val next = cur.fallbackSources.first()
            val remaining = cur.fallbackSources.drop(1)
            val jobDir = File(cur.tempDir.ifBlank { File(vaultRootDir, cur.id).absolutePath })
            runCatching {
                jobDir.listFiles()?.forEach { f ->
                    if (f.isDirectory) f.deleteRecursively() else f.delete()
                }
            }
            val switched = cur.copy(
                sourceUrl = next.url,
                resolvedUrl = next.url,
                headers = next.headers,
                fallbackSources = remaining,
                type = DownloadDetector.quickDetectHint(next.url),
                state = DownloadState.QUEUED,
                bytesDone = 0L,
                bytesTotal = -1L,
                speedBps = 0L,
                etaSec = -1L,
                etag = "",
                lastModified = "",
                supportsRanges = false,
                selectedVariantId = "__auto_best__",
                selectedVariantLabel = "",
                chunks = emptyList(),
                segmentsDoneCount = 0,
                segmentsTotalCount = 0,
                errorCode = null,
                errorMessage = "",
                activeLimitReason = "Mirror failed — switching to backup (${remaining.size + 1} left)...",
                updatedAt = System.currentTimeMillis()
            )
            putJob(switched, forcePersist = true, forceEmit = true)
            // Only remove THIS runToken so a newly scheduled backup runner isn't wiped out
            if (runToken != 0L && activeRunTokens.remove(jobId, runToken)) {
                activeRunners.remove(jobId)
            }
            scheduleQueue()
            return
        }
        putJob(
            cur.copy(
                state = DownloadState.FAILED,
                errorCode = code,
                errorMessage = message,
                speedBps = 0L,
                etaSec = -1L,
                activeConnections = 0,
                isLiveRecording = false,
                activeLimitReason = code.title,
                updatedAt = System.currentTimeMillis()
            ),
            forcePersist = true,
            forceEmit = true
        )
    }

    private fun putJob(job: DownloadJob, forcePersist: Boolean = false, forceEmit: Boolean = false) {
        synchronized(jobsById) {
            jobsById[job.id] = job
        }
        emitJobs(force = forceEmit)
        persistJobs(force = forcePersist)
    }

    private fun emitJobs(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUiEmitMs < UI_EMIT_INTERVAL_MS) return
        lastUiEmitMs = now
        val list = synchronized(jobsById) {
            jobsById.values.sortedByDescending { it.createdAt }
        }
        _jobs.value = list
    }

    private fun persistJobs(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPersistMs < PERSIST_INTERVAL_MS) return
        lastPersistMs = now
        val snapshot = synchronized(jobsById) { jobsById.values.toList() }
        scope.launch {
            runCatching {
                val arr = JSONArray()
                snapshot.forEach { j ->
                    arr.put(JSONObject().apply {
                        put("id", j.id)
                        put("sourceUrl", j.sourceUrl)
                        put("resolvedUrl", j.resolvedUrl)
                        put("headers", JSONObject(j.headers))
                        put("type", j.type.name)
                        put("title", j.title)
                        put("state", j.state.name)
                        put("bytesDone", j.bytesDone)
                        put("bytesTotal", j.bytesTotal)
                        put("tempDir", j.tempDir)
                        put("outputPath", j.outputPath)
                        put("fileName", j.fileName)
                        put("mimeType", j.mimeType)
                        put("containerExt", j.containerExt)
                        put("etag", j.etag)
                        put("lastModified", j.lastModified)
                        put("supportsRanges", j.supportsRanges)
                        put("errorCode", j.errorCode?.name ?: "")
                        put("errorMessage", j.errorMessage)
                        put("createdAt", j.createdAt)
                        put("updatedAt", j.updatedAt)
                        put("turboMode", j.turboMode)
                        put("isAudioOnly", j.isAudioOnly)
                        put("selectedVariantId", j.selectedVariantId ?: "")
                        put("selectedVariantLabel", j.selectedVariantLabel)
                        put("meta", JSONObject().apply {
                            put("mediaId", j.meta.mediaId)
                            put("mediaType", j.meta.mediaType.value)
                            put("posterPath", j.meta.posterPath ?: "")
                            put("backdropPath", j.meta.backdropPath ?: "")
                            put("seasonNumber", j.meta.seasonNumber ?: 0)
                            put("episodeNumber", j.meta.episodeNumber ?: 0)
                            put("episodeTitle", j.meta.episodeTitle ?: "")
                            put("quality", j.meta.quality)
                        })
                        val cArr = JSONArray()
                        j.chunks.forEach { c ->
                            cArr.put(JSONObject().apply {
                                put("i", c.index)
                                put("s", c.startByte)
                                put("e", c.endByte)
                                put("d", c.bytesDone)
                            })
                        }
                        put("chunks", cArr)
                        val fbArr = JSONArray()
                        j.fallbackSources.forEach { fb ->
                            fbArr.put(JSONObject().apply {
                                put("u", fb.url)
                                put("h", JSONObject(fb.headers))
                            })
                        }
                        put("fallbacks", fbArr)
                    })
                }
                val tmp = File(vaultRootDir, "_jobs_state.json.tmp")
                tmp.writeText(arr.toString())
                tmp.renameTo(stateFile)
            }
        }
    }

    private fun loadJobsAndRecover() {
        runCatching {
            if (!stateFile.exists()) return
            val arr = JSONArray(stateFile.readText())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val headersObj = o.optJSONObject("headers")
                val headers = linkedMapOf<String, String>()
                headersObj?.keys()?.forEach { k -> headers[k] = headersObj.optString(k) }
                val metaObj = o.optJSONObject("meta")
                val meta = DownloadMediaMeta(
                    mediaId = metaObj?.optInt("mediaId") ?: 0,
                    mediaType = MediaType.from(metaObj?.optString("mediaType")),
                    posterPath = metaObj?.optString("posterPath")?.ifBlank { null },
                    backdropPath = metaObj?.optString("backdropPath")?.ifBlank { null },
                    seasonNumber = metaObj?.optInt("seasonNumber")?.takeIf { it > 0 },
                    episodeNumber = metaObj?.optInt("episodeNumber")?.takeIf { it > 0 },
                    episodeTitle = metaObj?.optString("episodeTitle")?.ifBlank { null },
                    quality = metaObj?.optString("quality").orEmpty()
                )
                val cArr = o.optJSONArray("chunks")
                val chunks = buildList {
                    if (cArr != null) {
                        for (ci in 0 until cArr.length()) {
                            val co = cArr.optJSONObject(ci) ?: continue
                            add(DownloadChunk(co.optInt("i"), co.optLong("s"), co.optLong("e"), co.optLong("d")))
                        }
                    }
                }
                val rawState = runCatching { DownloadState.valueOf(o.optString("state")) }.getOrDefault(DownloadState.PAUSED)
                // Crash/reboot recovery: interrupted active downloads move to PAUSED ready for byte-exact resume
                val recoveredState = when (rawState) {
                    DownloadState.DOWNLOADING, DownloadState.DETECTING, DownloadState.RESOLVING, DownloadState.POSTPROCESSING -> DownloadState.PAUSED
                    else -> rawState
                }
                val outputPath = o.optString("outputPath")
                if (recoveredState == DownloadState.COMPLETED && (outputPath.isBlank() || !File(outputPath).exists())) {
                    continue
                }
                val fbArr = o.optJSONArray("fallbacks")
                val fallbackSources = buildList {
                    if (fbArr != null) {
                        for (fi in 0 until fbArr.length()) {
                            val fo = fbArr.optJSONObject(fi) ?: continue
                            val fu = fo.optString("u")
                            if (isValidQueueUrl(fu)) {
                                val fhObj = fo.optJSONObject("h")
                                val fh = linkedMapOf<String, String>()
                                fhObj?.keys()?.forEach { k -> fh[k] = fhObj.optString(k) }
                                add(DownloadFallbackSource(url = fu, headers = fh))
                            }
                        }
                    }
                }
                val job = DownloadJob(
                    id = o.optString("id"),
                    sourceUrl = o.optString("sourceUrl"),
                    resolvedUrl = o.optString("resolvedUrl", o.optString("sourceUrl")),
                    headers = headers,
                    fallbackSources = fallbackSources,
                    type = runCatching { DownloadSourceType.valueOf(o.optString("type")) }.getOrDefault(DownloadSourceType.UNKNOWN),
                    title = o.optString("title", "Media Download"),
                    state = recoveredState,
                    bytesDone = o.optLong("bytesDone"),
                    bytesTotal = o.optLong("bytesTotal", -1L),
                    tempDir = o.optString("tempDir"),
                    outputPath = outputPath,
                    fileName = o.optString("fileName"),
                    mimeType = o.optString("mimeType", "video/mp4"),
                    containerExt = o.optString("containerExt", "mp4"),
                    etag = o.optString("etag"),
                    lastModified = o.optString("lastModified"),
                    supportsRanges = o.optBoolean("supportsRanges"),
                    errorCode = o.optString("errorCode").takeIf { it.isNotBlank() }?.let { runCatching { DownloadErrorCode.valueOf(it) }.getOrNull() },
                    errorMessage = o.optString("errorMessage"),
                    createdAt = o.optLong("createdAt"),
                    updatedAt = o.optLong("updatedAt"),
                    turboMode = o.optBoolean("turboMode"),
                    isAudioOnly = o.optBoolean("isAudioOnly"),
                    selectedVariantId = o.optString("selectedVariantId").ifBlank { null },
                    selectedVariantLabel = o.optString("selectedVariantLabel"),
                    chunks = chunks,
                    meta = meta,
                    activeLimitReason = if (recoveredState == DownloadState.PAUSED && rawState.isRunning) "Interrupted · tap Resume" else ""
                )
                if (job.id.isNotBlank()) jobsById[job.id] = job
            }
            emitJobs(force = true)
            refreshStorageStats()
        }
    }

    private fun loadSettings() {
        runCatching {
            if (!settingsFile.exists()) return
            val o = JSONObject(settingsFile.readText())
            _settings.value = DownloadEngineSettings(
                wifiOnly = o.optBoolean("wifiOnly", false),
                allowMetered = o.optBoolean("allowMetered", true),
                allowRoaming = o.optBoolean("allowRoaming", true),
                maxConcurrentJobs = o.optInt("maxConcurrentJobs", 2).coerceIn(1, 4),
                turboMode = o.optBoolean("turboMode", false),
                speedLimitBytesPerSec = o.optLong("speedLimitBytesPerSec", 0L),
                defaultContainer = o.optString("defaultContainer", "MP4")
            )
        }
    }

    private fun persistSettings() {
        val s = _settings.value
        scope.launch {
            runCatching {
                val o = JSONObject().apply {
                    put("wifiOnly", s.wifiOnly)
                    put("allowMetered", s.allowMetered)
                    put("allowRoaming", s.allowRoaming)
                    put("maxConcurrentJobs", s.maxConcurrentJobs)
                    put("turboMode", s.turboMode)
                    put("speedLimitBytesPerSec", s.speedLimitBytesPerSec)
                    put("defaultContainer", s.defaultContainer)
                }
                settingsFile.writeText(o.toString())
            }
        }
    }
}
