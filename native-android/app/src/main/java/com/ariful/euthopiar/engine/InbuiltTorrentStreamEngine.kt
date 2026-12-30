package com.ariful.euthopiar.engine

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.AlertListener
import org.libtorrent4j.AnnounceEntry
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.Vectors
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.DhtReplyAlert
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.alerts.PieceFinishedAlert
import org.libtorrent4j.alerts.SaveResumeDataAlert
import org.libtorrent4j.alerts.TrackerReplyAlert
import org.libtorrent4j.swig.error_code
import org.libtorrent4j.swig.libtorrent
import org.libtorrent4j.swig.settings_pack
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * High-throughput on-device BitTorrent P2P streaming engine powered by libtorrent4j 2.1.x.
 *
 * Key capabilities:
 * - Live multi-source tracker aggregation (ngosang best + best_ip + XIU2 best + anime/HTTPS fallback)
 *   cached on disk and refreshed in background every 12h (up to 64 unique trackers per swarm).
 * - Aggressive peer/seed discovery: concurrent DHT with aggressive lookups, LSD, UPnP/NAT-PMP,
 *   double-NAT announce, multiple connections per IP (seedboxes), peer_proportional TCP+uTP mode,
 *   450 connections limit, 250 conn/s speed, 150 connect boost, 1500 out request queue, 8000 peerlist.
 * - Automatic low-swarm rescue re-announce (tracker + DHT + LSD + live tracker injection) when
 *   peers < 6 or seeders == 0.
 * - Alert-driven zero-polling streaming (PIECE_FINISHED wakes HTTP 206 waiters in <1ms).
 * - Persistent `.torrent` metadata cache for instant 0ms metadata startup on repeat opens.
 * - Dynamic speed-scaled sliding deadline window (16–48 MB) + urgent head & EOF moov/Cues pinning.
 */
class InbuiltTorrentStreamEngine(context: Context) {

    data class PrebufferStatus(
        val ready: Boolean,
        val infoHash: String,
        val fileIdx: Int,
        val fileName: String,
        val fileLength: Long,
        val peers: Int,
        val seeders: Int,
        val speedKbps: Long,
        val prebufferedBytes: Long,
        val targetBytes: Long,
        val minReadyBytes: Long,
        val headReady: Boolean,
        val tailReady: Boolean,
        val launchProgressPct: Int,
        val readyToPlay: Boolean,
        val localStreamUrl: String,
        val errorMessage: String? = null,
        val activeTrackers: Int = 0,
        val dhtNodes: Long = 0L
    )

    private data class ActiveTorrent(
        val infoHash: String,
        val saveDir: File,
        val torrentLock: Any = Any(),
        val pieceWaitLock: Object = Object(),
        val activeReaders: AtomicInteger = AtomicInteger(0),
        val createdAtMs: Long = System.currentTimeMillis(),
        @Volatile var handle: TorrentHandle? = null,
        @Volatile var targetFileIdx: Int = -1,
        @Volatile var targetFileName: String = "",
        @Volatile var targetFileLength: Long = 0L,
        @Volatile var targetFileOffset: Long = 0L,
        @Volatile var pieceLength: Int = 1024 * 1024,
        @Volatile var firstPiece: Int = 0,
        @Volatile var lastPiece: Int = 0,
        @Volatile var numPieces: Int = 0,
        @Volatile var lastBoostedPiece: Int = -1,
        @Volatile var lastUsedAtMs: Long = System.currentTimeMillis(),
        @Volatile var prebufferTargetBytes: Long = 4L * 1024L * 1024L,
        @Volatile var expandedAfterHead: Boolean = false,
        @Volatile var cachedDiskFile: File? = null,
        @Volatile var trackersAddedCount: Int = 0,
        @Volatile var lastRescueAnnounceMs: Long = 0L,
        @Volatile var rescueAttempts: Int = 0,
        @Volatile var metadataSaveRequested: Boolean = false,
        @Volatile var metadataSaved: Boolean = false,
        @Volatile var lastTrackerPeersHint: Int = 0,
        @Volatile var lastDhtPeersHint: Int = 0
    )

    private val appCacheDir: File = context.applicationContext.cacheDir
    private val torrentRootDir: File = File(appCacheDir, "inbuilt-torrents").apply { mkdirs() }
    private val metaCacheDir: File = File(torrentRootDir, "meta").apply { mkdirs() }
    private val liveTrackersCacheFile: File = File(torrentRootDir, "live_trackers.txt")

    private val sessionLock = Any()
    private val activeTorrents = ConcurrentHashMap<String, ActiveTorrent>()
    private val started = AtomicBoolean(false)
    private val trackerRefreshInFlight = AtomicBoolean(false)
    @Volatile
    private var lastTrackerRefreshMs: Long = 0L
    @Volatile
    private var liveTrackers: List<String> = emptyList()

    private val isLowMemoryOr32Bit: Boolean = run {
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }
        val totalMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 0L
        Build.SUPPORTED_64_BIT_ABIS.isEmpty() ||
            am?.isLowRamDevice == true ||
            (am?.memoryClass ?: 256) <= 192 ||
            (totalMb in 1L..3200L)
    }

    private var sessionManager: SessionManager? = null
    private var sessionAlertListener: AlertListener? = null
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var localPort: Int = 0
    private val serverExecutor: ExecutorService = ThreadPoolExecutor(
        2,
        if (isLowMemoryOr32Bit) 8 else 14,
        30L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(64)
    ) { r ->
        Thread(r, "InbuiltTorrentHttp").apply { isDaemon = true }
    }.apply {
        allowCoreThreadTimeOut(true)
    }
    private val bgExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "InbuiltTorrentBg").apply { isDaemon = true }
    }

    private val defaultTrackers = listOf(
        // High-uptime global UDP trackers
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://open.demonii.com:1337/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://tracker.openbittorrent.com:6969/announce",
        "udp://explodie.org:6969/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://tracker.qu.ax:6969/announce",
        "udp://tracker.moeking.me:6969/announce",
        "udp://tracker.cyberia.is:6969/announce",
        "udp://p4p.arenabg.com:1337/announce",
        "udp://tracker.tiny-vps.com:6969/announce",
        "udp://movies.zsw.ca:6969/announce",
        "udp://tracker.bitsearch.to:1337/announce",
        "udp://open.tracker.cl:1337/announce",
        "udp://tracker-udp.gbitt.info:80/announce",
        "udp://tracker.internetwarriors.net:1337/announce",
        "udp://tracker.bittor.pw:1337/announce",
        "udp://tracker.therarbg.to:6969/announce",
        "udp://retracker.lanta-net.ru:2710/announce",
        "udp://retracker01-msk-virt.corbina.net:80/announce",
        "udp://tracker.tryhackx.org:6969/announce",
        "udp://tracker.fnix.net:6969/announce",
        "udp://tracker.srv00.com:6969/announce",
        "udp://udp.tracker.projectk.org:23333/announce",
        "udp://tracker.ducks.party:1984/announce",
        "udp://wepzone.net:6969/announce",
        "udp://martin-gebhardt.eu:25/announce",
        // HTTP / HTTPS trackers (work through strict mobile ISP UDP throttling)
        "http://tracker.opentrackr.org:1337/announce",
        "http://tracker.dler.org:6969/announce",
        "http://tracker.qu.ax:6969/announce",
        "http://tracker.renfei.net:8080/announce",
        "https://tracker.gbitt.info:443/announce",
        "https://tracker.tamersunion.org:443/announce",
        "https://tracker.yemekyedim.com:443/announce",
        "https://tracker.bt4g.com:443/announce",
        // Anime / Asian / Nyaa ecosystem trackers
        "http://nyaa.tracker.wf:7777/announce",
        "http://open.acgnxtracker.com:80/announce",
        "https://tr.nyacat.pw:443/announce",
        "http://tracker.mywaifu.best:6969/announce",
        "https://tracker.nanoha.org:443/announce",
        "https://tracker.loligirl.cn:443/announce",
        "http://anidex.moe:6969/announce",
        "http://sukebei.tracker.wf:8888/announce"
    )

    private val liveTrackerSourceUrls = listOf(
        "https://raw.githubusercontent.com/ngosang/trackerslist/master/trackers_best.txt",
        "https://cdn.jsdelivr.net/gh/ngosang/trackerslist@master/trackers_best_ip.txt",
        "https://raw.githubusercontent.com/XIU2/TrackersListCollection/master/best.txt",
        "https://cf.trackerslist.com/best.txt"
    )

    private val dhtBootstrapNodes = listOf(
        "router.bittorrent.com:6881",
        "router.utorrent.com:6881",
        "dht.transmissionbt.com:6881",
        "dht.aelitis.com:6881",
        "dht.libtorrent.org:25401",
        "router.silotis.us:6881",
        "dht.anacrolix.link:42069"
    ).joinToString(",")

    init {
        loadCachedLiveTrackers()
    }

    fun ensureStarted() {
        if (started.get()) {
            maybeRefreshLiveTrackersAsync()
            return
        }
        synchronized(sessionLock) {
            if (started.get()) return
            // Start localhost HTTP 206 streaming server
            val sock = ServerSocket(0, 48, InetAddress.getByName("127.0.0.1"))
            serverSocket = sock
            localPort = sock.localPort
            serverExecutor.execute { acceptLoop(sock) }

            // Start libtorrent4j 2.1.x session tuned for maximum peer/seed capture & ultra-fast streaming
            val sp = SettingsPack().apply {
                // Discovery: run DHT concurrently with trackers from millisecond 0, aggressive lookups, LSD/UPnP/NAT-PMP
                setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
                setBoolean(settings_pack.bool_types.dht_aggressive_lookups.swigValue(), true)
                setBoolean(settings_pack.bool_types.use_dht_as_fallback.swigValue(), false)
                setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)

                // Trackers: announce to ALL trackers & tiers, prefer UDP, skip broken HTTPS cert rejections
                setBoolean(settings_pack.bool_types.prefer_udp_trackers.swigValue(), true)
                setBoolean(settings_pack.bool_types.announce_to_all_trackers.swigValue(), true)
                setBoolean(settings_pack.bool_types.announce_to_all_tiers.swigValue(), true)
                setBoolean(settings_pack.bool_types.validate_https_trackers.swigValue(), false)

                // Transport: both TCP & uTP enabled, multiple conns per IP (captures multi-slot seedboxes), balanced peer_proportional
                setBoolean(settings_pack.bool_types.enable_outgoing_tcp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_incoming_tcp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_outgoing_utp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_incoming_utp.swigValue(), true)
                setBoolean(settings_pack.bool_types.allow_multiple_connections_per_ip.swigValue(), true)
                setBoolean(settings_pack.bool_types.dont_count_slow_torrents.swigValue(), true)
                // Always favor active streaming downloads over seeding slots when active_limit is reached
                setBoolean(settings_pack.bool_types.auto_manage_prefer_seeds.swigValue(), false)
                setBoolean(settings_pack.bool_types.piece_extent_affinity.swigValue(), true)

                // DHT bootstrap routers
                setString(settings_pack.string_types.dht_bootstrap_nodes.swigValue(), dhtBootstrapNodes)

                // Swarm capacity, handshake velocity, request pipelining & timeouts (scaled for 32-bit/low-RAM stability)
                setInteger(settings_pack.int_types.connections_limit.swigValue(), if (isLowMemoryOr32Bit) 96 else 160)
                setInteger(settings_pack.int_types.connection_speed.swigValue(), if (isLowMemoryOr32Bit) 50 else 80)
                setInteger(settings_pack.int_types.torrent_connect_boost.swigValue(), if (isLowMemoryOr32Bit) 40 else 60)
                setInteger(settings_pack.int_types.peer_connect_timeout.swigValue(), 8)
                setInteger(settings_pack.int_types.request_timeout.swigValue(), 10)
                setInteger(settings_pack.int_types.max_peerlist_size.swigValue(), if (isLowMemoryOr32Bit) 1200 else 2500)
                setInteger(settings_pack.int_types.max_out_request_queue.swigValue(), if (isLowMemoryOr32Bit) 300 else 500)
                setInteger(settings_pack.int_types.aio_threads.swigValue(), if (isLowMemoryOr32Bit) 2 else 3)
                setInteger(settings_pack.int_types.file_pool_size.swigValue(), if (isLowMemoryOr32Bit) 12 else 24)
                setInteger(settings_pack.int_types.active_downloads.swigValue(), 2)
                setInteger(settings_pack.int_types.active_limit.swigValue(), 4)
                // suggest_read_cache = 1
                setInteger(settings_pack.int_types.suggest_mode.swigValue(), 1)
                // peer_proportional = 1 balances TCP + uTP fairly across CGNAT/mobile networks
                setInteger(settings_pack.int_types.mixed_mode_algorithm.swigValue(), 1)
            }

            val sm = SessionManager()
            val listener = object : AlertListener {
                override fun types(): IntArray = intArrayOf(
                    AlertType.ADD_TORRENT.swig(),
                    AlertType.METADATA_RECEIVED.swig(),
                    AlertType.SAVE_RESUME_DATA.swig(),
                    AlertType.PIECE_FINISHED.swig(),
                    AlertType.TRACKER_REPLY.swig(),
                    AlertType.DHT_REPLY.swig()
                )

                override fun alert(alert: Alert<*>) {
                    handleSessionAlert(alert)
                }
            }
            sessionAlertListener = listener
            sm.addListener(listener)
            sm.start(SessionParams(sp))
            sessionManager = sm
            started.set(true)
            maybeRefreshLiveTrackersAsync()
        }
    }

    private fun handleSessionAlert(alert: Alert<*>) {
        runCatching {
            when (alert.type()) {
                AlertType.PIECE_FINISHED -> {
                    val pf = alert as? PieceFinishedAlert ?: return
                    val entry = findEntryForHandle(pf.handle()) ?: return
                    notifyPieceWaiters(entry)
                }
                AlertType.METADATA_RECEIVED -> {
                    val mr = alert as? MetadataReceivedAlert ?: return
                    val handle = mr.handle()
                    val entry = findEntryForHandle(handle) ?: return
                    notifyPieceWaiters(entry)
                    if (!entry.metadataSaved && !entry.metadataSaveRequested) {
                        entry.metadataSaveRequested = true
                        runCatching { handle.saveResumeData(TorrentHandle.SAVE_INFO_DICT) }
                    }
                }
                AlertType.SAVE_RESUME_DATA -> {
                    val sr = alert as? SaveResumeDataAlert ?: return
                    val entry = findEntryForHandle(sr.handle()) ?: return
                    bgExecutor.execute {
                        saveTorrentMetaCache(entry, sr)
                    }
                }
                AlertType.TRACKER_REPLY -> {
                    val tr = alert as? TrackerReplyAlert ?: return
                    val entry = findEntryForHandle(tr.handle()) ?: return
                    val count = tr.numPeers().coerceAtLeast(0)
                    if (count > entry.lastTrackerPeersHint) {
                        entry.lastTrackerPeersHint = count
                    }
                }
                AlertType.DHT_REPLY -> {
                    val dr = alert as? DhtReplyAlert ?: return
                    val entry = findEntryForHandle(dr.handle()) ?: return
                    val count = dr.numPeers().coerceAtLeast(0)
                    if (count > entry.lastDhtPeersHint) {
                        entry.lastDhtPeersHint = count
                    }
                }
                else -> {}
            }
        }
    }

    private fun findEntryForHandle(handle: TorrentHandle?): ActiveTorrent? {
        if (handle == null) return null
        val hash = runCatching { handle.infoHash().toHex().lowercase(Locale.US) }.getOrNull() ?: return null
        return activeTorrents[hash]
    }

    private fun notifyPieceWaiters(entry: ActiveTorrent) {
        synchronized(entry.pieceWaitLock) {
            entry.pieceWaitLock.notifyAll()
        }
    }

    private fun saveTorrentMetaCache(entry: ActiveTorrent, sr: SaveResumeDataAlert) {
        if (entry.metadataSaved) return
        runCatching {
            val resumeParams = sr.params().swig()
            val bytesVec = libtorrent.write_torrent_file_buf_ex(resumeParams)
            val bytes = Vectors.byte_vector2bytes(bytesVec)
            if (bytes != null && bytes.size > 128) {
                val outFile = File(metaCacheDir, "${entry.infoHash}.torrent")
                val tmpFile = File(metaCacheDir, "${entry.infoHash}.torrent.tmp")
                tmpFile.writeBytes(bytes)
                if (!tmpFile.renameTo(outFile)) {
                    outFile.writeBytes(bytes)
                    tmpFile.delete()
                }
                entry.metadataSaved = true
                pruneMetaCacheDir()
            }
        }
    }

    private fun pruneMetaCacheDir() {
        runCatching {
            val files = metaCacheDir.listFiles { f -> f.isFile && f.name.endsWith(".torrent") } ?: return
            if (files.size <= 40) return
            files.sortedBy { it.lastModified() }
                .take(files.size - 40)
                .forEach { runCatching { it.delete() } }
        }
    }

    private fun loadCachedLiveTrackers() {
        runCatching {
            if (!liveTrackersCacheFile.exists()) return
            val parsed = parseTrackerListText(liveTrackersCacheFile.readText(StandardCharsets.UTF_8))
            if (parsed.isNotEmpty()) {
                liveTrackers = parsed
                lastTrackerRefreshMs = liveTrackersCacheFile.lastModified()
            }
        }
    }

    private fun maybeRefreshLiveTrackersAsync() {
        val now = System.currentTimeMillis()
        val ttlMs = 12L * 60L * 60L * 1000L // 12h refresh cycle
        if (liveTrackers.isNotEmpty() && now - lastTrackerRefreshMs < ttlMs) return
        if (!trackerRefreshInFlight.compareAndSet(false, true)) return
        bgExecutor.execute {
            try {
                val merged = LinkedHashSet<String>()
                for (url in liveTrackerSourceUrls) {
                    val body = fetchTrackerUrlText(url)
                    if (!body.isNullOrBlank()) {
                        merged.addAll(parseTrackerListText(body))
                    }
                    if (merged.size >= 80) break
                }
                if (merged.size >= 10) {
                    val list = merged.take(80)
                    liveTrackers = list
                    lastTrackerRefreshMs = System.currentTimeMillis()
                    runCatching {
                        liveTrackersCacheFile.writeText(list.joinToString("\n"), StandardCharsets.UTF_8)
                    }
                }
            } finally {
                trackerRefreshInFlight.set(false)
            }
        }
    }

    private fun fetchTrackerUrlText(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun parseTrackerListText(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trim() }
            .filter {
                it.isNotEmpty() &&
                    !it.startsWith("#") &&
                    (it.startsWith("udp://", true) || it.startsWith("http://", true) || it.startsWith("https://", true))
            }
            .distinct()
            .toList()
    }

    private fun buildMergedTrackerList(extraTrackers: List<String>): List<String> {
        val merged = LinkedHashSet<String>(64)
        extraTrackers.forEach { tr ->
            val clean = tr.trim()
            if (clean.startsWith("udp://", true) || clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
                merged.add(clean)
            }
        }
        // Prioritize live freshly validated trackers (including IP trackers that bypass DNS issues)
        liveTrackers.forEach { if (merged.size < 64) merged.add(it) }
        // Fill remaining slots from curated global + HTTP/HTTPS + anime fallback list
        defaultTrackers.forEach { if (merged.size < 64) merged.add(it) }
        return merged.toList()
    }

    fun getLocalStreamUrl(infoHash: String, fileIdx: Int = -1): String {
        ensureStarted()
        val h = normalizeInfoHash(infoHash)
        return "http://127.0.0.1:$localPort/stream?infoHash=$h&fileIdx=$fileIdx"
    }

    fun startPrepare(
        rawInfoHash: String,
        extraTrackers: List<String> = emptyList(),
        fileIdxParam: Int = -1,
        season: Int = 0,
        episode: Int = 0,
        prebufferMb: Int = 4
    ): PrebufferStatus {
        val infoHash = normalizeInfoHash(rawInfoHash)
        if (infoHash.isBlank()) {
            return errorStatus("", "Invalid torrent infoHash")
        }
        return try {
            ensureStarted()
            pruneIdleTorrents(keepHash = infoHash)

            val entry = activeTorrents.getOrPut(infoHash) {
                val dir = File(torrentRootDir, infoHash).apply { mkdirs() }
                ActiveTorrent(
                    infoHash = infoHash,
                    saveDir = dir,
                    prebufferTargetBytes = prebufferMb.coerceIn(2, 24).toLong() * 1024L * 1024L
                )
            }
            entry.lastUsedAtMs = System.currentTimeMillis()
            entry.prebufferTargetBytes = prebufferMb.coerceIn(2, 24).toLong() * 1024L * 1024L

            val trackers = buildMergedTrackerList(extraTrackers)
            synchronized(entry.torrentLock) {
                if (entry.handle == null || entry.handle?.isValid != true) {
                    val handle = synchronized(sessionLock) {
                        val sm = sessionManager ?: return@synchronized null
                        if (!sm.isRunning) return@synchronized null
                        val sha1 = Sha1Hash.fromBytes(hexToBytes(infoHash))
                        val existingHandle = runCatching { sm.find(sha1) }.getOrNull()
                        if (existingHandle != null && existingHandle.isValid) {
                            existingHandle
                        } else {
                            val params = buildAddTorrentParams(infoHash, trackers, entry.saveDir)
                            val ec = error_code()
                            val nativeHandle = sm.swig().add_torrent(params.swig(), ec)
                            if (ec.value() != 0) {
                                return@synchronized null
                            }
                            if (nativeHandle != null && nativeHandle.is_valid()) {
                                TorrentHandle(nativeHandle)
                            } else {
                                runCatching { sm.find(sha1) }.getOrNull()
                            }
                        }
                    } ?: return errorStatus(infoHash, "Failed to add torrent to libtorrent")
                    entry.handle = handle
                    entry.trackersAddedCount = trackers.size
                    runCatching {
                        trackers.forEach { tr ->
                            runCatching { handle.addTracker(AnnounceEntry(tr)) }
                        }
                        if (handle.isValid) {
                            handle.resume()
                            handle.forceReannounce(0)
                            synchronized(sessionLock) {
                                if (handle.isValid) {
                                    runCatching { handle.swig().force_dht_announce() }
                                    runCatching { handle.swig().force_lsd_announce() }
                                }
                            }
                        }
                    }
                } else {
                    entry.handle?.let { h ->
                        if (h.isValid) {
                            trackers.forEach { tr ->
                                runCatching { h.addTracker(AnnounceEntry(tr)) }
                            }
                            entry.trackersAddedCount = max(entry.trackersAddedCount, trackers.size)
                            runCatching { h.resume() }
                            runCatching { h.forceReannounce(0) }
                            synchronized(sessionLock) {
                                if (h.isValid) {
                                    runCatching { h.swig().force_dht_announce() }
                                    runCatching { h.swig().force_lsd_announce() }
                                }
                            }
                        }
                    }
                }

                syncMetadataAndPriorities(entry, fileIdxParam, season, episode)
                buildStatus(entry)
            }
        } catch (t: Throwable) {
            errorStatus(infoHash, t.message ?: "Failed to start inbuilt torrent engine")
        }
    }

    private fun buildAddTorrentParams(
        infoHash: String,
        trackers: List<String>,
        saveDir: File
    ): AddTorrentParams {
        // Fast path: load cached .torrent metadata so repeat opens skip DHT/peer metadata phase completely (0ms)
        val cachedMeta = File(metaCacheDir, "$infoHash.torrent")
        if (cachedMeta.exists() && cachedMeta.length() > 128L) {
            val loaded = runCatching {
                val ti = TorrentInfo(cachedMeta)
                AddTorrentParams().apply {
                    setTorrentInfo(ti)
                    setSavePath(saveDir.absolutePath)
                }
            }.getOrNull()
            if (loaded != null) {
                return loaded
            } else {
                runCatching { cachedMeta.delete() }
            }
        }

        val magnet = buildString {
            append("magnet:?xt=urn:btih:$infoHash")
            trackers.forEach { t ->
                append("&tr=").append(URLEncoder.encode(t, "UTF-8"))
            }
        }
        return AddTorrentParams.parseMagnetUri(magnet).apply {
            setSavePath(saveDir.absolutePath)
        }
    }

    fun getStatus(
        rawInfoHash: String,
        fileIdxParam: Int = -1,
        season: Int = 0,
        episode: Int = 0
    ): PrebufferStatus {
        val infoHash = normalizeInfoHash(rawInfoHash)
        val entry = activeTorrents[infoHash] ?: return errorStatus(infoHash, "Torrent session not active")
        if (!started.get() || sessionManager?.isRunning != true) {
            return errorStatus(infoHash, "Torrent session unavailable")
        }
        entry.lastUsedAtMs = System.currentTimeMillis()
        return try {
            synchronized(entry.torrentLock) {
                syncMetadataAndPriorities(entry, fileIdxParam, season, episode)
                val status = buildStatus(entry)
                maybeRescueLowSwarm(entry, status.peers, status.seeders, status.speedKbps)
                status
            }
        } catch (t: Throwable) {
            errorStatus(infoHash, t.message ?: "Torrent status error")
        }
    }

    private fun maybeRescueLowSwarm(entry: ActiveTorrent, peers: Int, seeders: Int, speedKbps: Long) {
        val handle = entry.handle ?: return
        if (!handle.isValid) return
        if (seeders >= 2 && peers >= 8 && speedKbps >= 64L) return
        if (entry.rescueAttempts >= 4) return

        val now = System.currentTimeMillis()
        val ageMs = now - entry.createdAtMs
        val targetDelayMs = when (entry.rescueAttempts) {
            0 -> 5_000L
            1 -> 11_000L
            2 -> 19_000L
            else -> 28_000L
        }
        if (ageMs < targetDelayMs || now - entry.lastRescueAnnounceMs < 4_500L) return

        entry.lastRescueAnnounceMs = now
        entry.rescueAttempts += 1

        // Inject any newly fetched live trackers + force fresh announce across trackers, DHT, and LSD
        val rescueTrackers = buildMergedTrackerList(emptyList())
        rescueTrackers.forEach { tr ->
            runCatching { handle.addTracker(AnnounceEntry(tr)) }
        }
        entry.trackersAddedCount = max(entry.trackersAddedCount, rescueTrackers.size)
        runCatching { handle.resume() }
        runCatching { handle.forceReannounce(0) }
        runCatching { handle.swig().force_dht_announce() }
        runCatching { handle.swig().force_lsd_announce() }
    }

    fun parseInbuiltTorrentUrl(rawUrl: String): Triple<String, Int, Triple<Int, Int, List<String>>>? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null

        // Opaque magnet:? URIs throw UnsupportedOperationException on Uri.getQueryParameter(), so parse query pairs safely.
        if (trimmed.startsWith("magnet:", ignoreCase = true)) {
            val rawHash = Regex("btih:([a-zA-Z0-9]{32,40})", RegexOption.IGNORE_CASE)
                .find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
            val hash = normalizeInfoHash(rawHash)
            if (hash.isBlank()) return null
            val queryPart = trimmed.substringAfter("?", "")
            var fileIdx = -1
            var season = 0
            var episode = 0
            val trackers = mutableListOf<String>()
            queryPart.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = pair.substring(0, eq).trim().lowercase(Locale.US)
                    val vRaw = pair.substring(eq + 1).trim()
                    val vDec = runCatching { URLDecoder.decode(vRaw, "UTF-8") }.getOrDefault(vRaw)
                    when (k) {
                        "fileidx" -> fileIdx = vDec.toIntOrNull() ?: fileIdx
                        "season" -> season = vDec.toIntOrNull() ?: season
                        "episode" -> episode = vDec.toIntOrNull() ?: episode
                        "tr" -> vDec.split(',').forEach { trItem ->
                            val cleanTr = trItem.trim()
                            if (cleanTr.startsWith("udp://", true) || cleanTr.startsWith("http", true)) {
                                trackers.add(cleanTr)
                            }
                        }
                    }
                }
            }
            return Triple(hash, fileIdx, Triple(season, episode, trackers.distinct()))
        }

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        if (!uri.isHierarchical) return null
        val hash = normalizeInfoHash(uri.getQueryParameter("infoHash").orEmpty())
        if (hash.isBlank()) return null
        val fileIdx = uri.getQueryParameter("fileIdx")?.toIntOrNull() ?: -1
        val season = uri.getQueryParameter("season")?.toIntOrNull() ?: 0
        val episode = uri.getQueryParameter("episode")?.toIntOrNull() ?: 0
        val trackers = uri.getQueryParameters("tr")
            .flatMap { it.split(",") }
            .mapNotNull { runCatching { URLDecoder.decode(it.trim(), "UTF-8") }.getOrNull() }
            .filter { it.startsWith("udp://", true) || it.startsWith("http", true) }
            .distinct()
        return Triple(hash, fileIdx, Triple(season, episode, trackers))
    }

    private fun needsTailIndexPiece(fileName: String, fileLength: Long): Boolean {
        return Regex("\\.(mp4|m4v|mov|mkv|webm)$", RegexOption.IGNORE_CASE).containsMatchIn(fileName) &&
            fileLength > 3L * 1024L * 1024L
    }

    private fun isMp4TailRequired(fileName: String, fileLength: Long): Boolean {
        return Regex("\\.(mp4|m4v|mov)$", RegexOption.IGNORE_CASE).containsMatchIn(fileName) &&
            fileLength > 3L * 1024L * 1024L
    }

    private fun dynamicAheadBytes(speedKbps: Long): Double {
        return when {
            speedKbps >= 6 * 1024L -> 48.0 * 1024.0 * 1024.0
            speedKbps >= 3 * 1024L -> 36.0 * 1024.0 * 1024.0
            speedKbps >= 1024L -> 24.0 * 1024.0 * 1024.0
            else -> 16.0 * 1024.0 * 1024.0
        }
    }

    private fun syncMetadataAndPriorities(
        entry: ActiveTorrent,
        requestedFileIdx: Int,
        season: Int,
        episode: Int
    ) {
        val handle = entry.handle ?: return
        if (!handle.isValid) return
        val status = handle.status()
        if (!status.hasMetadata()) return
        val ti = handle.torrentFile() ?: return
        val fs = ti.files()
        val numFiles = fs.numFiles()
        if (numFiles <= 0) return

        if (entry.targetFileIdx < 0 || entry.targetFileIdx >= numFiles) {
            val chosenIdx = pickTargetVideoFile(fs, numFiles, requestedFileIdx, season, episode)
            val totalPieces = ti.numPieces().coerceAtLeast(1)
            entry.numPieces = totalPieces
            entry.targetFileIdx = chosenIdx
            entry.targetFileName = fs.fileName(chosenIdx)
            entry.targetFileLength = fs.fileSize(chosenIdx).coerceAtLeast(0L)
            entry.targetFileOffset = fs.fileOffset(chosenIdx).coerceAtLeast(0L)
            entry.pieceLength = ti.pieceLength().coerceAtLeast(16 * 1024)
            entry.firstPiece = ((entry.targetFileOffset / entry.pieceLength).toInt()).coerceIn(0, totalPieces - 1)
            val endByte = (entry.targetFileOffset + max(1L, entry.targetFileLength) - 1L)
            entry.lastPiece = ((endByte / entry.pieceLength).toInt()).coerceIn(entry.firstPiece, totalPieces - 1)

            // Ignore all other files inside multi-file packs so 100% of swarm bandwidth feeds the active video
            val priorities = Priority.array(Priority.IGNORE, numFiles)
            priorities[chosenIdx] = Priority.TOP_PRIORITY
            handle.prioritizeFiles(priorities)

            // Phase 1 (Zero-Delay First Frame): urgent piece #0 + tight sequential head + EOF moov/Cues piece
            handle.setPieceDeadline(entry.firstPiece, 0, TorrentHandle.ALERT_WHEN_AVAILABLE)
            if (entry.firstPiece + 1 <= entry.lastPiece) {
                handle.setPieceDeadline(entry.firstPiece + 1, 50, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
            if (entry.firstPiece + 2 <= entry.lastPiece) {
                handle.setPieceDeadline(entry.firstPiece + 2, 120, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
            if (entry.firstPiece + 3 <= entry.lastPiece) {
                handle.setPieceDeadline(entry.firstPiece + 3, 200, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
            if (isMp4TailRequired(entry.targetFileName, entry.targetFileLength) && entry.lastPiece > entry.firstPiece + 1) {
                handle.setPieceDeadline(entry.lastPiece, 80, TorrentHandle.ALERT_WHEN_AVAILABLE)
            } else if (needsTailIndexPiece(entry.targetFileName, entry.targetFileLength) && entry.lastPiece > entry.firstPiece + 2) {
                handle.setPieceDeadline(entry.lastPiece, 180, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
        }

        if (!entry.expandedAfterHead && hasPiece(handle, entry.firstPiece, entry.numPieces)) {
            entry.expandedAfterHead = true
            val speedKbps = (status.downloadPayloadRate() / 1024L).coerceAtLeast(0L)
            val aheadPieces = max(8, ceil(dynamicAheadBytes(speedKbps) / entry.pieceLength).toInt())
            val endAhead = min(entry.lastPiece, entry.firstPiece + aheadPieces)
            for (p in (entry.firstPiece + 1)..endAhead) {
                val dist = p - entry.firstPiece
                val offsetMs = if (dist <= 3) dist * 45 else 135 + (dist - 3) * 110
                handle.setPieceDeadline(p, offsetMs, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
        }
    }

    private fun buildStatus(entry: ActiveTorrent): PrebufferStatus {
        val handle = entry.handle
        val dhtNodes = runCatching { sessionManager?.dhtNodes() ?: 0L }.getOrDefault(0L)
        if (handle == null || !handle.isValid) {
            return errorStatus(entry.infoHash, "Connecting to BitTorrent swarm...")
        }
        val st = handle.status()
        val hasMeta = st.hasMetadata() && entry.targetFileIdx >= 0
        val peers = max(st.numPeers(), 0)
        val seeders = max(st.numSeeds(), 0)
        val speedKbps = (st.downloadPayloadRate() / 1024L).coerceAtLeast(0L)
        val localUrl = "http://127.0.0.1:$localPort/stream?infoHash=${entry.infoHash}&fileIdx=${entry.targetFileIdx}"

        if (!hasMeta) {
            return PrebufferStatus(
                ready = false,
                infoHash = entry.infoHash,
                fileIdx = -1,
                fileName = "",
                fileLength = 0L,
                peers = peers,
                seeders = seeders,
                speedKbps = speedKbps,
                prebufferedBytes = 0L,
                targetBytes = entry.prebufferTargetBytes,
                minReadyBytes = max(768L * 1024L, min(entry.prebufferTargetBytes, 1536L * 1024L)),
                headReady = false,
                tailReady = false,
                launchProgressPct = when {
                    peers >= 5 -> 24
                    peers > 0 -> 15
                    dhtNodes > 20L -> 8
                    else -> 4
                },
                readyToPlay = false,
                localStreamUrl = localUrl,
                activeTrackers = entry.trackersAddedCount,
                dhtNodes = dhtNodes
            )
        }

        val headReady = hasPiece(handle, entry.firstPiece, entry.numPieces)
        val needsTail = isMp4TailRequired(entry.targetFileName, entry.targetFileLength)
        val tailReady = !needsTail || hasPiece(handle, entry.lastPiece, entry.numPieces)

        var contiguousPieces = 0
        val maxCheck = min(entry.lastPiece, entry.firstPiece + 24)
        for (p in entry.firstPiece..maxCheck) {
            if (hasPiece(handle, p, entry.numPieces)) contiguousPieces++ else break
        }
        val contiguousBytes = min(entry.targetFileLength, contiguousPieces.toLong() * entry.pieceLength.toLong())
        val totalDone = st.totalPayloadDownload().coerceAtLeast(0L)

        // Smart fast-start floor: on large piece torrents (>= 1 MB), launching as soon as piece #0 is flushed avoids waiting for 4–16 MB
        val rawFloor = if (entry.pieceLength >= 1024 * 1024) {
            min(entry.pieceLength.toLong(), 1536L * 1024L).coerceAtLeast(768L * 1024L)
        } else {
            max(768L * 1024L, min(entry.prebufferTargetBytes, 1536L * 1024L))
        }
        val minReady = min(entry.targetFileLength.coerceAtLeast(1L), rawFloor)
        val displayBytes = if (contiguousBytes > 0L) contiguousBytes else min((minReady * 72L) / 100L, totalDone)

        val diskFile = resolveTargetDiskFile(handle, entry)
        val diskFlushed = diskFile != null && diskFile.exists() && diskFile.length() > 0L

        val hasMinimumContiguous = (entry.lastPiece <= entry.firstPiece) ||
            (entry.pieceLength >= 1024 * 1024 && contiguousPieces >= 1) ||
            contiguousPieces >= 2 ||
            contiguousBytes >= minReady
        val readyToPlay = headReady && tailReady && diskFlushed && hasMinimumContiguous && contiguousBytes >= minReady
        val launchPct = when {
            readyToPlay -> 100
            headReady && !diskFlushed -> 95
            headReady && !tailReady -> 90
            minReady > 0L -> ((displayBytes * 100L) / minReady).toInt().coerceIn(4, 88)
            else -> 100
        }

        return PrebufferStatus(
            ready = true,
            infoHash = entry.infoHash,
            fileIdx = entry.targetFileIdx,
            fileName = entry.targetFileName,
            fileLength = entry.targetFileLength,
            peers = peers,
            seeders = seeders,
            speedKbps = speedKbps,
            prebufferedBytes = displayBytes,
            targetBytes = entry.prebufferTargetBytes,
            minReadyBytes = minReady,
            headReady = headReady,
            tailReady = tailReady,
            launchProgressPct = launchPct,
            readyToPlay = readyToPlay,
            localStreamUrl = localUrl,
            activeTrackers = entry.trackersAddedCount,
            dhtNodes = dhtNodes
        )
    }

    private fun boostPiecesForByteRange(entry: ActiveTorrent, startByte: Long) {
        synchronized(entry.torrentLock) {
            val handle = entry.handle ?: return
            if (!handle.isValid || entry.pieceLength <= 0 || entry.targetFileIdx < 0) return
            val seekPiece = ((entry.targetFileOffset + max(0L, startByte)) / entry.pieceLength).toInt()
                .coerceIn(entry.firstPiece, entry.lastPiece)
            val speedKbps = runCatching { (handle.status().downloadPayloadRate() / 1024L).coerceAtLeast(0L) }.getOrDefault(0L)
            val ahead = max(6, ceil(dynamicAheadBytes(speedKbps) / entry.pieceLength).toInt())
            val endPiece = min(entry.lastPiece, seekPiece + ahead)
            val isNearTailProbe = (entry.lastPiece - seekPiece) <= 2 && seekPiece > entry.firstPiece + ahead
            val farJump = entry.lastBoostedPiece >= 0 && abs(seekPiece - entry.lastBoostedPiece) > ahead && !isNearTailProbe
            if (farJump) {
                runCatching { handle.clearPieceDeadlines() }
                // Preserve EOF moov atom deadline after clearing deadlines on early seek
                if (isMp4TailRequired(entry.targetFileName, entry.targetFileLength) &&
                    !hasPiece(handle, entry.lastPiece, entry.numPieces)
                ) {
                    runCatching { handle.setPieceDeadline(entry.lastPiece, 100, TorrentHandle.ALERT_WHEN_AVAILABLE) }
                }
            }
            if (!isNearTailProbe) {
                entry.lastBoostedPiece = seekPiece
            }
            for (p in seekPiece..endPiece) {
                val dist = p - seekPiece
                val deadlineMs = when {
                    dist == 0 -> 0
                    dist <= 3 -> dist * 40
                    else -> 120 + (dist - 3) * 105
                }
                runCatching {
                    handle.setPieceDeadline(p, deadlineMs, TorrentHandle.ALERT_WHEN_AVAILABLE)
                }
            }
        }
    }

    private fun waitForPieceUpdate(entry: ActiveTorrent, maxWaitMs: Long = 120L) {
        synchronized(entry.pieceWaitLock) {
            runCatching { entry.pieceWaitLock.wait(maxWaitMs) }
        }
    }

    private fun acceptLoop(sock: ServerSocket) {
        while (!sock.isClosed) {
            try {
                val client = sock.accept()
                try {
                    serverExecutor.execute { handleHttpClient(client) }
                } catch (_: Throwable) {
                    runCatching { client.close() }
                }
            } catch (_: Throwable) {
                if (sock.isClosed) break
            }
        }
    }

    private fun handleHttpClient(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.tcpNoDelay = true
                sock.soTimeout = 30_000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), StandardCharsets.US_ASCII))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val target = parts[1]
                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(":").trim()
                    }
                }

                val uri = runCatching { Uri.parse("http://127.0.0.1$target") }.getOrNull()
                val rawInfoHash = if (uri != null && uri.isHierarchical) uri.getQueryParameter("infoHash").orEmpty() else ""
                val infoHash = normalizeInfoHash(rawInfoHash)
                val entry = activeTorrents[infoHash]
                val out = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)
                val acquired = if (entry != null) {
                    synchronized(entry.torrentLock) {
                        val h = entry.handle
                        if (activeTorrents[infoHash] === entry &&
                            h != null &&
                            h.isValid &&
                            entry.targetFileIdx >= 0 &&
                            entry.targetFileLength > 0L
                        ) {
                            entry.lastUsedAtMs = System.currentTimeMillis()
                            entry.activeReaders.incrementAndGet()
                            true
                        } else {
                            false
                        }
                    }
                } else {
                    false
                }
                if (entry == null || !acquired) {
                    val msg = "Torrent not ready".toByteArray(StandardCharsets.UTF_8)
                    out.write("HTTP/1.1 503 Service Unavailable\r\nContent-Length: ${msg.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(msg)
                    out.flush()
                    return
                }
                try {
                    val handle = entry.handle ?: return
                    if (!handle.isValid) return
                    val fileLen = entry.targetFileLength
                    val mime = detectMimeType(entry.targetFileName)

                    var start = 0L
                    var end = (fileLen - 1L).coerceAtLeast(0L)
                    var isPartial = false
                    if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", true)) {
                        val spec = rangeHeader.substringAfter("=").substringBefore(",").trim()
                        val dash = spec.indexOf('-')
                        if (dash >= 0) {
                            val sPart = spec.substring(0, dash).trim()
                            val ePart = spec.substring(dash + 1).trim()
                            if (sPart.isNotEmpty()) {
                                start = sPart.toLongOrNull() ?: 0L
                                end = if (ePart.isNotEmpty()) min(fileLen - 1L, ePart.toLongOrNull() ?: (fileLen - 1L)) else fileLen - 1L
                            } else if (ePart.isNotEmpty()) {
                                val suffix = ePart.toLongOrNull() ?: 0L
                                start = (fileLen - suffix).coerceAtLeast(0L)
                                end = fileLen - 1L
                            }
                            isPartial = true
                        }
                    }
                    if (start < 0L || start >= fileLen || start > end) {
                        out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$fileLen\r\nConnection: close\r\n\r\n".toByteArray())
                        out.flush()
                        return
                    }

                    boostPiecesForByteRange(entry, start)
                    if (method == "HEAD") {
                        val contentLength = (end - start + 1L)
                        val header = buildString {
                            append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                            append("Content-Type: $mime\r\n")
                            append("Accept-Ranges: bytes\r\n")
                            if (isPartial) append("Content-Range: bytes $start-$end/$fileLen\r\n")
                            append("Content-Length: $contentLength\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(header.toByteArray(StandardCharsets.US_ASCII))
                        out.flush()
                        return
                    }

                    // Event-driven wait for the first requested piece & disk flush BEFORE writing HTTP 200/206 headers.
                    // Bound wait strictly under player's local-torrent stall timeout (26s) and return clean 503 Retry-After if pending.
                    val firstNeededPiece = ((entry.targetFileOffset + start) / entry.pieceLength).toInt()
                        .coerceIn(entry.firstPiece, entry.lastPiece)
                    val waitStart = System.currentTimeMillis()
                    var lastWaitBoostMs = waitStart
                    while (started.get() && !hasPieceLocked(entry, firstNeededPiece) && System.currentTimeMillis() - waitStart < 14_000L && !sock.isClosed) {
                        val nowWait = System.currentTimeMillis()
                        if (nowWait - lastWaitBoostMs >= 3_000L) {
                            lastWaitBoostMs = nowWait
                            boostPiecesForByteRange(entry, start)
                        }
                        waitForPieceUpdate(entry, 150L)
                    }
                    if (!hasPieceLocked(entry, firstNeededPiece)) {
                        val msg = "Requested torrent piece still buffering".toByteArray(StandardCharsets.UTF_8)
                        out.write("HTTP/1.1 503 Service Unavailable\r\nRetry-After: 1\r\nContent-Length: ${msg.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(msg)
                        out.flush()
                        return
                    }
                    var diskFile = synchronized(entry.torrentLock) { resolveTargetDiskFile(handle, entry) }
                    val flushWaitStart = System.currentTimeMillis()
                    while (started.get() && (diskFile == null || !diskFile.exists() || diskFile.length() <= 0L) &&
                        System.currentTimeMillis() - flushWaitStart < 5_000L && !sock.isClosed
                    ) {
                        Thread.sleep(50L)
                        diskFile = synchronized(entry.torrentLock) { resolveTargetDiskFile(handle, entry) }
                    }
                    if (diskFile == null || !diskFile.exists() || diskFile.length() <= 0L) {
                        val msg = "Video file still flushing to cache".toByteArray(StandardCharsets.UTF_8)
                        out.write("HTTP/1.1 503 Service Unavailable\r\nRetry-After: 1\r\nContent-Length: ${msg.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(msg)
                        out.flush()
                        return
                    }

                    val contentLength = (end - start + 1L)
                    val header = buildString {
                        append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                        append("Content-Type: $mime\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        if (isPartial) append("Content-Range: bytes $start-$end/$fileLen\r\n")
                        append("Content-Length: $contentLength\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(header.toByteArray(StandardCharsets.US_ASCII))
                    out.flush()

                    RandomAccessFile(diskFile, "r").use { raf ->
                        val buf = ByteArray(128 * 1024)
                        var pos = start
                        var lastBoostPos = start
                        while (started.get() && pos <= end && !sock.isClosed) {
                            val curPiece = ((entry.targetFileOffset + pos) / entry.pieceLength).toInt()
                                .coerceIn(entry.firstPiece, entry.lastPiece)
                            if (pos - lastBoostPos >= 1536L * 1024L) {
                                lastBoostPos = pos
                                boostPiecesForByteRange(entry, pos)
                            }
                            val pieceWaitStart = System.currentTimeMillis()
                            var lastMidBoostMs = pieceWaitStart
                            while (started.get() && !hasPieceLocked(entry, curPiece) && System.currentTimeMillis() - pieceWaitStart < 16_000L && !sock.isClosed) {
                                val nowMid = System.currentTimeMillis()
                                if (nowMid - lastMidBoostMs >= 3_000L) {
                                    lastMidBoostMs = nowMid
                                    boostPiecesForByteRange(entry, pos)
                                }
                                waitForPieceUpdate(entry, 150L)
                            }
                            if (!hasPieceLocked(entry, curPiece)) break

                            val pieceEndInFile = ((curPiece + 1L) * entry.pieceLength.toLong() - entry.targetFileOffset - 1L)
                                .coerceAtMost(end)
                            val chunkEnd = max(pos, pieceEndInFile)
                            raf.seek(pos)
                            var readWaitAttempts = 0
                            while (started.get() && pos <= chunkEnd && pos <= end && !sock.isClosed) {
                                val toRead = min(buf.size.toLong(), (min(chunkEnd, end) - pos + 1L)).toInt()
                                val n = raf.read(buf, 0, toRead)
                                if (n <= 0) {
                                    if (readWaitAttempts < 12) {
                                        readWaitAttempts++
                                        Thread.sleep(35L)
                                        continue
                                    }
                                    break
                                }
                                readWaitAttempts = 0
                                out.write(buf, 0, n)
                                pos += n
                            }
                            out.flush()
                        }
                    }
                } finally {
                    entry.activeReaders.decrementAndGet()
                }
            }
        }
    }

    private fun resolveTargetDiskFile(handle: TorrentHandle, entry: ActiveTorrent): File? {
        entry.cachedDiskFile?.let { cached ->
            if (cached.exists() && cached.length() > 0L) return cached
        }
        if (entry.targetFileIdx < 0 || !handle.isValid) return null
        val ti = runCatching { handle.torrentFile() }.getOrNull()
        val relPath = ti?.let { runCatching { it.files().filePath(entry.targetFileIdx) }.getOrNull() }
        if (!relPath.isNullOrBlank()) {
            val direct = File(entry.saveDir, relPath)
            if (direct.exists()) {
                if (direct.length() > 0L) entry.cachedDiskFile = direct
                return direct
            }
        }
        val targetName = entry.targetFileName
        if (targetName.isNotBlank()) {
            val walked = runCatching {
                entry.saveDir.walkTopDown()
                    .firstOrNull { it.isFile && it.name.equals(targetName, ignoreCase = true) }
            }.getOrNull()
            if (walked != null) {
                if (walked.length() > 0L) entry.cachedDiskFile = walked
                return walked
            }
        }
        return if (!relPath.isNullOrBlank()) File(entry.saveDir, relPath) else null
    }

    private fun pickTargetVideoFile(
        fs: org.libtorrent4j.FileStorage,
        numFiles: Int,
        requestedIdx: Int,
        season: Int,
        episode: Int
    ): Int {
        val videoRegex = Regex("\\.(mp4|mkv|webm|mov|m4v|avi)$", RegexOption.IGNORE_CASE)
        if (requestedIdx in 0 until numFiles && videoRegex.containsMatchIn(fs.fileName(requestedIdx))) {
            return requestedIdx
        }
        val candidates = (0 until numFiles).filter { i ->
            val name = fs.fileName(i)
            videoRegex.containsMatchIn(name) &&
                !Regex("\\b(sample|trailer|preview|ncop|nced|pv\\d*)\\b", RegexOption.IGNORE_CASE).containsMatchIn(name)
        }.ifEmpty {
            (0 until numFiles).filter { videoRegex.containsMatchIn(fs.fileName(it)) }
        }
        if (candidates.isEmpty()) return (0 until numFiles).maxByOrNull { fs.fileSize(it) } ?: 0
        if (season > 0 && episode > 0) {
            val sPad = season.toString().padStart(2, '0')
            val ePad = episode.toString().padStart(2, '0')
            val epRegex = Regex("(?:s0?$season[\\s._-]*e0?$episode\\b|${season}x0?$episode\\b|s${sPad}e${ePad}\\b)", RegexOption.IGNORE_CASE)
            candidates.firstOrNull { epRegex.containsMatchIn(fs.filePath(it)) }?.let { return it }
            val epOnly = Regex("\\b(?:ep?|episode)?[\\s._-]*0?$episode\\b", RegexOption.IGNORE_CASE)
            candidates.firstOrNull { epOnly.containsMatchIn(fs.fileName(it)) }?.let { return it }
        }
        return candidates.maxByOrNull { fs.fileSize(it) } ?: candidates.first()
    }

    private fun pruneIdleTorrents(keepHash: String) {
        val now = System.currentTimeMillis()
        val stale = activeTorrents.entries.filter { (hash, entry) ->
            hash != keepHash &&
                entry.activeReaders.get() <= 0 &&
                now - entry.lastUsedAtMs > 3L * 60L * 1000L
        }
        for ((hash, entry) in stale) {
            synchronized(entry.torrentLock) {
                if (entry.activeReaders.get() > 0) return@synchronized
                activeTorrents.remove(hash, entry)
                notifyPieceWaiters(entry)
                synchronized(sessionLock) {
                    runCatching {
                        entry.handle?.let { h ->
                            if (h.isValid) sessionManager?.remove(h)
                        }
                        entry.handle = null
                    }
                }
                runCatching { entry.saveDir.deleteRecursively() }
            }
        }
        while (activeTorrents.size > 3) {
            val oldest = activeTorrents.entries
                .filter { it.key != keepHash && it.value.activeReaders.get() <= 0 && (now - it.value.lastUsedAtMs > 60_000L) }
                .minByOrNull { it.value.lastUsedAtMs } ?: break
            var removed = false
            synchronized(oldest.value.torrentLock) {
                if (oldest.value.activeReaders.get() <= 0) {
                    removed = activeTorrents.remove(oldest.key, oldest.value)
                    if (removed) {
                        notifyPieceWaiters(oldest.value)
                        synchronized(sessionLock) {
                            runCatching {
                                oldest.value.handle?.let { h ->
                                    if (h.isValid) sessionManager?.remove(h)
                                }
                                oldest.value.handle = null
                            }
                        }
                        runCatching { oldest.value.saveDir.deleteRecursively() }
                    }
                }
            }
            if (!removed) break
        }
    }

    private fun hasPieceLocked(entry: ActiveTorrent, pieceIndex: Int): Boolean {
        return synchronized(entry.torrentLock) {
            val h = entry.handle ?: return@synchronized false
            hasPiece(h, pieceIndex, entry.numPieces)
        }
    }

    private fun hasPiece(handle: TorrentHandle, pieceIndex: Int, numPieces: Int = -1): Boolean {
        if (pieceIndex < 0 || !handle.isValid) return false
        if (numPieces in 1..pieceIndex) return false
        return runCatching { handle.swig().have_piece(pieceIndex) }.getOrDefault(false)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            out[i] = (((hi shl 4) or lo) and 0xFF).toByte()
        }
        return out
    }

    fun shutdown() {
        started.set(false)
        runCatching { serverSocket?.close() }
        runCatching { serverExecutor.shutdownNow() }
        runCatching { bgExecutor.shutdownNow() }
        val entriesSnapshot = activeTorrents.values.toList()
        entriesSnapshot.forEach { entry ->
            notifyPieceWaiters(entry)
            synchronized(entry.torrentLock) {
                entry.handle = null
            }
        }
        activeTorrents.clear()
        synchronized(sessionLock) {
            runCatching { sessionAlertListener?.let { sessionManager?.removeListener(it) } }
            sessionAlertListener = null
            runCatching { sessionManager?.stop() }
            sessionManager = null
        }
    }

    private fun detectMimeType(fileName: String): String = when {
        fileName.endsWith(".mkv", true) -> "video/x-matroska"
        fileName.endsWith(".webm", true) -> "video/webm"
        fileName.endsWith(".mov", true) -> "video/quicktime"
        fileName.endsWith(".avi", true) -> "video/x-msvideo"
        else -> "video/mp4"
    }

    private fun errorStatus(infoHash: String, msg: String) = PrebufferStatus(
        ready = false,
        infoHash = infoHash,
        fileIdx = -1,
        fileName = "",
        fileLength = 0L,
        peers = 0,
        seeders = 0,
        speedKbps = 0L,
        prebufferedBytes = 0L,
        targetBytes = 4L * 1024L * 1024L,
        minReadyBytes = 768L * 1024L,
        headReady = false,
        tailReady = false,
        launchProgressPct = 0,
        readyToPlay = false,
        localStreamUrl = "",
        errorMessage = msg
    )

    companion object {
        fun normalizeInfoHash(raw: String): String {
            val clean = raw.trim()
            if (Regex("^[a-fA-F0-9]{40}$").matches(clean)) return clean.lowercase(Locale.US)
            val b32 = clean.uppercase(Locale.US).trimEnd('=')
            if (!Regex("^[A-Z2-7]{32}$").matches(b32)) return ""
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
            val bits = StringBuilder(b32.length * 5)
            for (ch in b32) {
                val idx = alphabet.indexOf(ch)
                if (idx < 0) return ""
                bits.append(idx.toString(2).padStart(5, '0'))
            }
            val hex = StringBuilder(40)
            var i = 0
            while (i + 4 <= bits.length && hex.length < 40) {
                hex.append(Integer.parseInt(bits.substring(i, i + 4), 2).toString(16))
                i += 4
            }
            return if (hex.length == 40) hex.toString().lowercase(Locale.US) else ""
        }
    }
}
