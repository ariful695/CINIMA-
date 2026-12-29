package com.ariful.euthopiar.engine

import android.content.Context
import android.net.Uri
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.AlertListener
import org.libtorrent4j.AnnounceEntry
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.swig.error_code
import org.libtorrent4j.swig.settings_pack
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Inbuilt on-device BitTorrent P2P streaming & prebuffering engine powered by libtorrent4j 2.x.
 * Includes TCP-biased swarm tuning (prefer_tcp), reactive setPieceDeadline() scheduling,
 * MP4 moov / MKV Cues prioritization, and an embedded localhost HTTP 206 Range server for ExoPlayer.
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
        val errorMessage: String? = null
    )

    private data class ActiveTorrent(
        val infoHash: String,
        val saveDir: File,
        val torrentLock: Any = Any(),
        val activeReaders: AtomicInteger = AtomicInteger(0),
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
        @Volatile var expandedAfterHead: Boolean = false
    )

    private val torrentRootDir: File = File(context.applicationContext.cacheDir, "inbuilt-torrents").apply {
        mkdirs()
    }

    private val sessionLock = Any()
    private val activeTorrents = ConcurrentHashMap<String, ActiveTorrent>()
    private val started = AtomicBoolean(false)
    private var sessionManager: SessionManager? = null
    private var sessionAlertListener: AlertListener? = null
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var localPort: Int = 0
    private val serverExecutor: ExecutorService = Executors.newFixedThreadPool(24) { r ->
        Thread(r, "InbuiltTorrentHttp").apply { isDaemon = true }
    }

    private val defaultTrackers = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://open.demonii.com:1337/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://tracker.openbittorrent.com:6969/announce",
        "udp://explodie.org:6969/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://tracker.moeking.me:6969/announce",
        "udp://tracker.cyberia.is:6969/announce",
        "udp://p4p.arenabg.com:1337/announce",
        "udp://tracker.tiny-vps.com:6969/announce",
        "udp://movies.zsw.ca:6969/announce",
        "udp://tracker.bitsearch.to:1337/announce",
        "udp://open.tracker.cl:1337/announce",
        "udp://retracker01-msk-virt.corbina.net:80/announce",
        "http://nyaa.tracker.wf:7777/announce",
        "http://open.acgnxtracker.com:80/announce",
        "https://tracker.tamersunion.org:443/announce",
        "http://tracker.mywaifu.best:6969/announce",
        "https://tracker.nanoha.org:443/announce",
        "https://tracker.loligirl.cn:443/announce"
    )

    private val dhtBootstrapNodes = listOf(
        "router.bittorrent.com:6881",
        "router.utorrent.com:6881",
        "dht.transmissionbt.com:6881",
        "dht.aelitis.com:6881",
        "dht.libtorrent.org:25401"
    ).joinToString(",")

    fun ensureStarted() {
        if (started.get()) return
        synchronized(sessionLock) {
            if (started.get()) return
            // Start localhost HTTP 206 streaming server
            val sock = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
            serverSocket = sock
            localPort = sock.localPort
            serverExecutor.execute { acceptLoop(sock) }

            // Start libtorrent4j 2.x session tuned for fast streaming & rapid swarm discovery
            val sp = SettingsPack().apply {
                setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)
                setBoolean(settings_pack.bool_types.prefer_udp_trackers.swigValue(), true)
                setBoolean(settings_pack.bool_types.announce_to_all_trackers.swigValue(), true)
                setBoolean(settings_pack.bool_types.announce_to_all_tiers.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_outgoing_tcp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_incoming_tcp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_outgoing_utp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_incoming_utp.swigValue(), true)
                setBoolean(settings_pack.bool_types.allow_multiple_connections_per_ip.swigValue(), true)
                setBoolean(settings_pack.bool_types.dont_count_slow_torrents.swigValue(), true)
                setString(settings_pack.string_types.dht_bootstrap_nodes.swigValue(), dhtBootstrapNodes)
                setInteger(settings_pack.int_types.connections_limit.swigValue(), 200)
                setInteger(settings_pack.int_types.connection_speed.swigValue(), 120)
                setInteger(settings_pack.int_types.torrent_connect_boost.swigValue(), 80)
                setInteger(settings_pack.int_types.max_peerlist_size.swigValue(), 3500)
                setInteger(settings_pack.int_types.max_out_request_queue.swigValue(), 500)
                setInteger(settings_pack.int_types.aio_threads.swigValue(), 4)
                setInteger(settings_pack.int_types.file_pool_size.swigValue(), 32)
                setInteger(settings_pack.int_types.active_downloads.swigValue(), 3)
                setInteger(settings_pack.int_types.active_limit.swigValue(), 5)
                // Prefer TCP over uTP (libtorrent settings_pack::prefer_tcp = 0; peer_proportional = 1)
                setInteger(
                    settings_pack.int_types.mixed_mode_algorithm.swigValue(),
                    0
                )
            }

            val sm = SessionManager()
            val listener = object : AlertListener {
                override fun types(): IntArray = intArrayOf(AlertType.ADD_TORRENT.swig())
                override fun alert(alert: Alert<*>) {
                    // Handled lazily in prepareTorrent/getStatus
                }
            }
            sessionAlertListener = listener
            sm.addListener(listener)
            sm.start(SessionParams(sp))
            sessionManager = sm
            started.set(true)
        }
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

            val trackers = (extraTrackers + defaultTrackers).distinct().take(32)
            synchronized(entry.torrentLock) {
                if (entry.handle == null || entry.handle?.isValid != true) {
                    val magnet = buildString {
                        append("magnet:?xt=urn:btih:$infoHash")
                        trackers.forEach { t ->
                            append("&tr=").append(URLEncoder.encode(t, "UTF-8"))
                        }
                    }
                    val params = AddTorrentParams.parseMagnetUri(magnet)
                    params.setSavePath(entry.saveDir.absolutePath)
                    val sm = sessionManager ?: return errorStatus(infoHash, "Torrent session unavailable")
                    if (!sm.isRunning) return errorStatus(infoHash, "Torrent session restarting...")
                    val sha1 = Sha1Hash.fromBytes(hexToBytes(infoHash))
                    val existingHandle = runCatching { sm.find(sha1) }.getOrNull()
                    val handle = if (existingHandle != null && existingHandle.isValid) {
                        existingHandle
                    } else {
                        val ec = error_code()
                        val nativeHandle = sm.swig().add_torrent(params.swig(), ec)
                        if (ec.value() != 0) {
                            return errorStatus(infoHash, ec.message() ?: "Failed to add magnet to libtorrent")
                        }
                        if (nativeHandle != null && nativeHandle.is_valid()) TorrentHandle(nativeHandle) else runCatching { sm.find(sha1) }.getOrNull()
                    }
                    entry.handle = handle
                    handle?.let { h ->
                        trackers.forEach { tr ->
                            runCatching { h.addTracker(AnnounceEntry(tr)) }
                        }
                        runCatching { h.resume() }
                        runCatching { h.forceReannounce(0) }
                        runCatching { h.swig().force_dht_announce() }
                    }
                } else {
                    entry.handle?.let { h ->
                        if (h.isValid) {
                            trackers.forEach { tr ->
                                runCatching { h.addTracker(AnnounceEntry(tr)) }
                            }
                            runCatching { h.resume() }
                            runCatching { h.forceReannounce(0) }
                            runCatching { h.swig().force_dht_announce() }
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
                buildStatus(entry)
            }
        } catch (t: Throwable) {
            errorStatus(infoHash, t.message ?: "Torrent status error")
        }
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

            // Ignore all other files inside multi-file packs so 100% of bandwidth feeds the active video
            val priorities = Priority.array(Priority.IGNORE, numFiles)
            priorities[chosenIdx] = Priority.TOP_PRIORITY
            handle.prioritizeFiles(priorities)
            // Phase 1 (Focused Fast-Start): piece #0 urgent + piece #1/#2 + single EOF moov piece for MP4
            handle.setPieceDeadline(entry.firstPiece, 0, TorrentHandle.ALERT_WHEN_AVAILABLE)
            if (entry.firstPiece + 1 <= entry.lastPiece) {
                handle.setPieceDeadline(entry.firstPiece + 1, 120, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
            if (entry.firstPiece + 2 <= entry.lastPiece) {
                handle.setPieceDeadline(entry.firstPiece + 2, 260, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
            val needsTail = Regex("\\.(mp4|m4v|mov)$", RegexOption.IGNORE_CASE).containsMatchIn(entry.targetFileName) &&
                entry.targetFileLength > 3L * 1024L * 1024L
            if (needsTail && entry.lastPiece > entry.firstPiece + 1) {
                handle.setPieceDeadline(entry.lastPiece, 150, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
        }

        if (!entry.expandedAfterHead && hasPiece(handle, entry.firstPiece, entry.numPieces)) {
            entry.expandedAfterHead = true
            val aheadPieces = max(8, ceil((24.0 * 1024.0 * 1024.0) / entry.pieceLength).toInt())
            val endAhead = min(entry.lastPiece, entry.firstPiece + aheadPieces)
            for (p in (entry.firstPiece + 1)..endAhead) {
                val offsetMs = (p - entry.firstPiece) * 140
                handle.setPieceDeadline(p, offsetMs, TorrentHandle.ALERT_WHEN_AVAILABLE)
            }
        }
    }

    private fun buildStatus(entry: ActiveTorrent): PrebufferStatus {
        val handle = entry.handle
        if (handle == null || !handle.isValid) {
            return errorStatus(entry.infoHash, "Connecting to BitTorrent swarm...")
        }
        val st = handle.status()
        val hasMeta = st.hasMetadata() && entry.targetFileIdx >= 0
        val peers = st.numPeers()
        val seeders = st.numSeeds()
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
                minReadyBytes = max(1024L * 1024L, min(entry.prebufferTargetBytes, 2L * 1024L * 1024L)),
                headReady = false,
                tailReady = false,
                launchProgressPct = if (peers > 0) 15 else 4,
                readyToPlay = false,
                localStreamUrl = localUrl
            )
        }

        val headReady = hasPiece(handle, entry.firstPiece, entry.numPieces)
        val needsTail = Regex("\\.(mp4|m4v|mov)$", RegexOption.IGNORE_CASE).containsMatchIn(entry.targetFileName) &&
            entry.targetFileLength > 3L * 1024L * 1024L
        val tailReady = !needsTail || hasPiece(handle, entry.lastPiece, entry.numPieces)

        var contiguousPieces = 0
        val maxCheck = min(entry.lastPiece, entry.firstPiece + 24)
        for (p in entry.firstPiece..maxCheck) {
            if (hasPiece(handle, p, entry.numPieces)) contiguousPieces++ else break
        }
        val contiguousBytes = min(entry.targetFileLength, contiguousPieces.toLong() * entry.pieceLength.toLong())
        val totalDone = st.totalPayloadDownload().coerceAtLeast(0L)
        val minReadyFloor = max(1024L * 1024L, min(entry.prebufferTargetBytes, 2L * 1024L * 1024L))
        val minReady = min(entry.targetFileLength.coerceAtLeast(1L), minReadyFloor)
        val displayBytes = if (contiguousBytes > 0L) contiguousBytes else min((minReady * 72L) / 100L, totalDone)

        val diskFile = resolveTargetDiskFile(handle, entry)
        val diskFlushed = diskFile != null && diskFile.exists() && diskFile.length() > 0L

        val hasMinimumContiguous = (entry.lastPiece <= entry.firstPiece) || contiguousPieces >= 2 || contiguousBytes >= minReady
        val readyToPlay = headReady && tailReady && diskFlushed && hasMinimumContiguous && contiguousBytes >= minReady
        val launchPct = when {
            readyToPlay -> 100
            headReady && !diskFlushed -> 94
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
            localStreamUrl = localUrl
        )
    }

    private fun boostPiecesForByteRange(entry: ActiveTorrent, startByte: Long) {
        synchronized(entry.torrentLock) {
            val handle = entry.handle ?: return
            if (!handle.isValid || entry.pieceLength <= 0 || entry.targetFileIdx < 0) return
            val seekPiece = ((entry.targetFileOffset + max(0L, startByte)) / entry.pieceLength).toInt()
                .coerceIn(entry.firstPiece, entry.lastPiece)
            val ahead = max(4, ceil((24.0 * 1024.0 * 1024.0) / entry.pieceLength).toInt())
            val endPiece = min(entry.lastPiece, seekPiece + ahead)
            val isNearTailProbe = (entry.lastPiece - seekPiece) <= 2 && seekPiece > entry.firstPiece + ahead
            val farJump = entry.lastBoostedPiece >= 0 && abs(seekPiece - entry.lastBoostedPiece) > ahead && !isNearTailProbe
            if (farJump) {
                runCatching { handle.clearPieceDeadlines() }
            }
            if (!isNearTailProbe) {
                entry.lastBoostedPiece = seekPiece
            }
            for (p in seekPiece..endPiece) {
                runCatching {
                    handle.setPieceDeadline(p, (p - seekPiece) * 140, TorrentHandle.ALERT_WHEN_AVAILABLE)
                }
            }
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

                    // Wait for the first requested piece AND disk file flush BEFORE writing HTTP 200/206 headers
                    // so ExoPlayer never receives an empty body/EOF that triggers false server failover.
                    val firstNeededPiece = ((entry.targetFileOffset + start) / entry.pieceLength).toInt()
                        .coerceIn(entry.firstPiece, entry.lastPiece)
                    val waitStart = System.currentTimeMillis()
                    while (started.get() && !hasPieceLocked(entry, firstNeededPiece) && System.currentTimeMillis() - waitStart < 35_000L && !sock.isClosed) {
                        Thread.sleep(60L)
                    }
                    var diskFile = synchronized(entry.torrentLock) { resolveTargetDiskFile(handle, entry) }
                    val flushWaitStart = System.currentTimeMillis()
                    while (started.get() && (diskFile == null || !diskFile.exists() || diskFile.length() <= 0L) &&
                        System.currentTimeMillis() - flushWaitStart < 8_000L && !sock.isClosed
                    ) {
                        Thread.sleep(80L)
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
                        val buf = ByteArray(64 * 1024)
                        var pos = start
                        var lastBoostPos = start
                        while (started.get() && pos <= end && !sock.isClosed) {
                            val curPiece = ((entry.targetFileOffset + pos) / entry.pieceLength).toInt()
                                .coerceIn(entry.firstPiece, entry.lastPiece)
                            if (pos - lastBoostPos >= 2L * 1024L * 1024L) {
                                lastBoostPos = pos
                                boostPiecesForByteRange(entry, pos)
                            }
                            val pieceWaitStart = System.currentTimeMillis()
                            while (started.get() && !hasPieceLocked(entry, curPiece) && System.currentTimeMillis() - pieceWaitStart < 45_000L && !sock.isClosed) {
                                Thread.sleep(60L)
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
                                    if (readWaitAttempts < 10) {
                                        readWaitAttempts++
                                        Thread.sleep(50L)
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
        if (entry.targetFileIdx < 0 || !handle.isValid) return null
        val ti = runCatching { handle.torrentFile() }.getOrNull()
        val relPath = ti?.let { runCatching { it.files().filePath(entry.targetFileIdx) }.getOrNull() }
        if (!relPath.isNullOrBlank()) {
            val direct = File(entry.saveDir, relPath)
            if (direct.exists()) return direct
        }
        val targetName = entry.targetFileName
        if (targetName.isNotBlank()) {
            val walked = runCatching {
                entry.saveDir.walkTopDown()
                    .firstOrNull { it.isFile && it.name.equals(targetName, ignoreCase = true) }
            }.getOrNull()
            if (walked != null) return walked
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
                runCatching {
                    entry.handle?.let { h ->
                        if (h.isValid) sessionManager?.remove(h)
                    }
                    entry.handle = null
                }
                runCatching { entry.saveDir.deleteRecursively() }
            }
        }
        while (activeTorrents.size > 3) {
            val oldest = activeTorrents.entries
                .filter { it.key != keepHash && it.value.activeReaders.get() <= 0 }
                .minByOrNull { it.value.lastUsedAtMs } ?: break
            var removed = false
            synchronized(oldest.value.torrentLock) {
                if (oldest.value.activeReaders.get() <= 0) {
                    removed = activeTorrents.remove(oldest.key, oldest.value)
                    if (removed) {
                        runCatching {
                            oldest.value.handle?.let { h ->
                                if (h.isValid) sessionManager?.remove(h)
                            }
                            oldest.value.handle = null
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
        synchronized(sessionLock) {
            runCatching { sessionAlertListener?.let { sessionManager?.removeListener(it) } }
            sessionAlertListener = null
            activeTorrents.values.forEach { entry ->
                synchronized(entry.torrentLock) {
                    entry.handle = null
                }
            }
            activeTorrents.clear()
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
        minReadyBytes = 128L * 1024L,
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
