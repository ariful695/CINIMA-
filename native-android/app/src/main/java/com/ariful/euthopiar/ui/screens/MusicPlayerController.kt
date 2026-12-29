package com.ariful.euthopiar.ui.screens

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ariful.euthopiar.MusicPlaybackService
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MetrolistAutoplayClient
import com.ariful.euthopiar.data.MusicListeningInsights
import com.ariful.euthopiar.data.MusicLyricsData
import com.ariful.euthopiar.data.MusicPlaybackSnapshot
import com.ariful.euthopiar.data.MusicTrack
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MusicPlayerController(
    context: Context,
    private val repository: AvoRepository,
    private val prefs: AppPreferences? = null
) {
    private val appContext = context.applicationContext
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingMediaItem: MediaItem? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var resolveJob: Job? = null
    private var radioJob: Job? = null
    private var mixJob: Job? = null
    private var lastEndedTrackId: String? = null
    private var audioVisualizer: Visualizer? = null
    private var pendingRestorePositionMs: Long? = null
    private var pendingRestoreTrackId: String? = null
    private var pendingRestoreWasPlaying: Boolean = false

    // Metrolist Automix state & lightweight play/skip tracking
    private var automixContinuation: String? = null
    private var automixSeedId: String? = null
    private val catalogCache = LinkedHashMap<String, MusicTrack>()
    private val localPlayCounts = HashMap<String, Int>()
    private var retriedStreamErrorForTrackId: String? = null
    private var trackPlayStartedAtMs: Long = 0L
    private val playedSessionIds = ArrayDeque<String>()
    private val playedSessionKeys = ArrayDeque<String>()

    private fun recordPlayedForAutoplayDedupe(track: MusicTrack) {
        if (track.id.isNotBlank()) {
            playedSessionIds.remove(track.id)
            playedSessionIds.addFirst(track.id)
            while (playedSessionIds.size > 80) playedSessionIds.removeLast()
        }
        val key = MetrolistAutoplayClient.normalizeSongKey(track.title, track.artist)
        if (key.isNotBlank()) {
            playedSessionKeys.remove(key)
            playedSessionKeys.addFirst(key)
            while (playedSessionKeys.size > 80) playedSessionKeys.removeLast()
        }
    }

    private fun filterNewAutoplayCandidates(
        candidates: List<MusicTrack>,
        excludeIds: Set<String>,
        excludeKeys: Set<String>
    ): List<MusicTrack> {
        val seenIds = excludeIds.toMutableSet()
        val seenKeys = excludeKeys.toMutableSet()
        val out = ArrayList<MusicTrack>(candidates.size)
        for (item in candidates) {
            if (item.id.isBlank() || !seenIds.add(item.id)) continue
            val key = MetrolistAutoplayClient.normalizeSongKey(item.title, item.artist)
            if (key.isNotBlank() && !seenKeys.add(key)) continue
            out.add(item)
        }
        return out
    }

    var visualizerLevels by mutableStateOf(List(24) { 0.08f })
        private set
    var visualizerHasSignal by mutableStateOf(false)
        private set
    var visualizerBassEnergy by mutableStateOf(0f)
        private set
    var beatSequence by mutableIntStateOf(0)
        private set

    var currentTrack by mutableStateOf<MusicTrack?>(null)
        private set
    var queue by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var userQueuedTracks by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var automixQueue by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var upNextTracks by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var recentTracks by mutableStateOf<List<MusicTrack>>(prefs?.getRecentMusicTracks().orEmpty())
        private set
    var excludedTasteIds by mutableStateOf<Set<String>>(prefs?.getExcludedTasteTrackIds().orEmpty())
        private set
    var madeForYouTracks by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var insights by mutableStateOf(MusicListeningInsights())
        private set
    var isLoadingInsights by mutableStateOf(false)
        private set

    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var isShuffled by mutableStateOf(false)
        private set
    var autoplayEnabled by mutableStateOf(prefs?.getSettingBoolean("music_autoplay_enabled", true) ?: true)
        private set
    var repeatMode by mutableStateOf("off") // "off" | "all" | "one"
        private set
    var audioQuality by mutableStateOf("MAX") // "LOW" | "MED" | "HIGH" | "MAX"
        private set
    var currentPosMs by mutableLongStateOf(0L)
        private set
    var playbackSnapshotPosMs by mutableLongStateOf(0L)
        private set
    var playbackSnapshotElapsedMs by mutableLongStateOf(SystemClock.elapsedRealtime())
        private set
    var playbackSpeed by mutableFloatStateOf(1f)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var lyricsData by mutableStateOf<MusicLyricsData?>(null)
        private set
    var lyricsLoading by mutableStateOf(false)
        private set
    var lyricsSyncOffsetMs by mutableLongStateOf(0L)
        private set
    var lyricsAnimationMode by mutableStateOf(
        runCatching {
            com.ariful.euthopiar.data.LyricsAnimationMode.valueOf(prefs?.getLyricsAnimationMode() ?: "APPLE")
        }.getOrDefault(com.ariful.euthopiar.data.LyricsAnimationMode.APPLE)
    )
        private set
    var lyricsLineByLineOnly by mutableStateOf(prefs?.isLyricsLineByLineOnly() ?: false)
        private set
    var seekSequence by mutableIntStateOf(0)
        private set
    val lyrics: String?
        get() = lyricsData?.plainLyrics
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var sleepTimerRemainingMs by mutableLongStateOf(0L)
        private set
    var sleepAfterCurrentSong by mutableStateOf(false)
        private set
    val isSleepTimerActive: Boolean
        get() = sleepAfterCurrentSong || sleepTimerRemainingMs > 0L

    init {
        // Never keep or restore an old mini player session across app exits.
        prefs?.clearMusicPlaybackSnapshot()

        MusicPlaybackService.onSkipNextRequested = {
            scope.launch { playNext() }
        }
        MusicPlaybackService.onSkipPreviousRequested = {
            scope.launch { playPrevious() }
        }

        runCatching {
            val sessionToken = SessionToken(appContext, ComponentName(appContext, MusicPlaybackService::class.java))
            val future = MediaController.Builder(appContext, sessionToken).buildAsync()
            controllerFuture = future

            future.addListener({
                try {
                    val controller = future.get()
                    mediaController = controller
                    attachControllerListener(controller)
                    pendingMediaItem?.let { item ->
                        pendingMediaItem = null
                        controller.setMediaItem(item)
                        controller.prepare()
                        controller.play()
                    }
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(appContext))
        }

        progressJob = scope.launch {
            var sleepAccumMs = 0L
            var lastLoopAtMs = SystemClock.elapsedRealtime()
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val elapsedMs = (now - lastLoopAtMs).coerceIn(0L, 2_000L)
                lastLoopAtMs = now

                val mc = mediaController
                var playingNow = false
                if (mc != null) {
                    runCatching {
                        val pos = mc.currentPosition
                        if (pos >= 0L) {
                            currentPosMs = pos
                            playbackSnapshotPosMs = pos
                            playbackSnapshotElapsedMs = now
                            playbackSpeed = mc.playbackParameters.speed.coerceIn(0.25f, 3f)
                        }
                        val dur = mc.duration
                        if (dur > 0L) {
                            durationMs = dur
                            backfillDurationFromMs(dur)
                        }
                        playingNow = mc.isPlaying
                        if (sleepTimerRemainingMs > 0L && playingNow) {
                            sleepAccumMs += elapsedMs
                            if (sleepAccumMs >= 1_000L) {
                                val wholeSecondsMs = (sleepAccumMs / 1_000L) * 1_000L
                                sleepAccumMs -= wholeSecondsMs
                                val nextRemaining = (sleepTimerRemainingMs - wholeSecondsMs).coerceAtLeast(0L)
                                sleepTimerRemainingMs = nextRemaining
                                if (nextRemaining == 0L) {
                                    mc.pause()
                                    persistPlaybackSnapshot()
                                }
                            }
                        } else {
                            sleepAccumMs = 0L
                        }
                    }
                }
                delay(if (playingNow) 50L else 200L)
            }
        }
    }

    private fun attachControllerListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                val pos = controller.currentPosition.coerceAtLeast(0L)
                currentPosMs = pos
                playbackSnapshotPosMs = pos
                playbackSnapshotElapsedMs = SystemClock.elapsedRealtime()
                playbackSpeed = controller.playbackParameters.speed.coerceIn(0.25f, 3f)
            }

            override fun onPlayerError(error: PlaybackException) {
                val track = currentTrack ?: return
                if (retriedStreamErrorForTrackId != track.id) {
                    retriedStreamErrorForTrackId = track.id
                    startResolveAndPlay(
                        track = track,
                        forceRefresh = true,
                        autoPlayWhenReady = true,
                        skipYoutube = true
                    )
                } else {
                    isBuffering = false
                    errorMessage = "Stream error for ${track.title}. Trying next track…"
                    scope.launch {
                        delay(450L)
                        if (currentTrack?.id == track.id) playNext()
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    currentPosMs = pos
                    playbackSnapshotPosMs = pos
                    playbackSnapshotElapsedMs = SystemClock.elapsedRealtime()
                    playbackSpeed = controller.playbackParameters.speed.coerceIn(0.25f, 3f)
                    val realDur = controller.duration.coerceAtLeast(0L)
                    if (realDur > 0L) {
                        durationMs = realDur
                        backfillDurationFromMs(realDur)
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    val endedId = currentTrack?.id
                    if (endedId != null && lastEndedTrackId != endedId) {
                        lastEndedTrackId = endedId
                        recordCountedPlay(endedId, isFinished = true)
                        if (sleepAfterCurrentSong) {
                            sleepAfterCurrentSong = false
                            sleepTimerRemainingMs = 0L
                            controller.pause()
                            persistPlaybackSnapshot()
                        } else if (repeatMode == "one") {
                            lastEndedTrackId = null
                            controller.seekTo(0L)
                            controller.play()
                        } else {
                            playNext()
                        }
                    }
                }
            }
        })
    }

    private fun backfillDurationFromMs(ms: Long) {
        if (ms <= 0L) return
        val sec = (ms / 1000L).toInt().coerceAtLeast(1)
        val formatted = "%d:%02d".format(sec / 60, sec % 60)
        val cur = currentTrack ?: return
        if (cur.durationSec <= 0 || cur.durationFormatted.isBlank() || cur.durationFormatted == "0:00") {
            val updated = cur.copy(durationSec = sec, durationFormatted = formatted)
            currentTrack = updated
            catalogCache[updated.id] = updated
            queue = queue.map { if (it.id == updated.id) updated else it }
            recentTracks = recentTracks.map { if (it.id == updated.id) updated else it }
            rebuildUpNext()
        }
    }

    fun startAudioVisualizer() {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val sessionId = MusicPlaybackService.audioSessionId
        if (sessionId <= 0 || audioVisualizer != null) return

        var effect: Visualizer? = null
        runCatching {
            var bassFloor = 0.035f
            var lastBeatAtMs = 0L
            val captureRange = Visualizer.getCaptureSizeRange()
            val captureSize = 1024.coerceIn(captureRange[0], captureRange[1])
            effect = Visualizer(sessionId).also { visualizer ->
                visualizer.captureSize = captureSize
                val captureRate = Visualizer.getMaxCaptureRate().coerceAtMost(30_000).coerceAtLeast(10_000)
                val listenerResult = visualizer.setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer,
                            waveform: ByteArray,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer,
                            fft: ByteArray,
                            samplingRate: Int
                        ) {
                            if (!isPlaying || fft.size < 16) return
                            val binCount = fft.size / 2
                            val magnitudes = FloatArray(binCount)
                            for (bin in 1 until binCount) {
                                val real = fft[bin * 2].toInt()
                                val imaginary = fft[bin * 2 + 1].toInt()
                                magnitudes[bin] = kotlin.math.sqrt(
                                    (real * real + imaginary * imaginary).toFloat()
                                )
                            }

                            val bassEnd = minOf(13, binCount)
                            var bassTotal = 0f
                            var bassBins = 0
                            for (bin in 2 until bassEnd) {
                                bassTotal += magnitudes[bin]
                                bassBins++
                            }
                            val bassEnergy = if (bassBins > 0) {
                                (bassTotal / bassBins / 72f).coerceIn(0f, 1f)
                            } else 0f

                            val levels = List(24) { index ->
                                val start = (2 + index * 2).coerceAtMost(binCount - 1)
                                val end = (start + 2).coerceAtMost(binCount)
                                var peak = 0f
                                for (bin in start until end) peak = maxOf(peak, magnitudes[bin])
                                (peak / 92f).coerceIn(0.06f, 1f)
                            }

                            val now = SystemClock.elapsedRealtime()
                            val isBeat = bassEnergy > maxOf(0.14f, bassFloor * 1.34f) &&
                                now - lastBeatAtMs > 190L
                            bassFloor = bassFloor * 0.94f + bassEnergy * 0.06f
                            if (isBeat) lastBeatAtMs = now

                            scope.launch {
                                visualizerLevels = levels
                                visualizerBassEnergy = bassEnergy
                                visualizerHasSignal = true
                                if (isBeat) beatSequence++
                            }
                        }
                    },
                    captureRate,
                    false,
                    true
                )
                check(listenerResult == Visualizer.SUCCESS) { "Audio FFT listener unavailable: $listenerResult" }
                visualizer.enabled = true
            }
            audioVisualizer = effect
        }.onFailure {
            runCatching { effect?.enabled = false }
            runCatching { effect?.release() }
            audioVisualizer = null
            visualizerHasSignal = false
            visualizerBassEnergy = 0f
        }
    }

    fun stopAudioVisualizer() {
        runCatching { audioVisualizer?.setDataCaptureListener(null, 0, false, false) }
        runCatching { audioVisualizer?.enabled = false }
        runCatching { audioVisualizer?.release() }
        audioVisualizer = null
        visualizerLevels = List(24) { 0.06f }
        visualizerBassEnergy = 0f
        visualizerHasSignal = false
    }

    private fun persistPlaybackSnapshot() {
        // Intentionally disabled: mini player and last session must not persist after exiting the app.
    }

    fun stopAndClearSession() {
        resolveJob?.cancel()
        radioJob?.cancel()
        stopAudioVisualizer()
        pendingMediaItem = null
        pendingRestorePositionMs = null
        pendingRestoreTrackId = null
        pendingRestoreWasPlaying = false
        retriedStreamErrorForTrackId = null
        runCatching {
            mediaController?.let { mc ->
                mc.playWhenReady = false
                mc.stop()
                mc.clearMediaItems()
            }
        }
        MusicPlaybackService.streamHeaders = emptyMap()
        currentTrack = null
        queue = emptyList()
        userQueuedTracks = emptyList()
        automixQueue = emptyList()
        upNextTracks = emptyList()
        isPlaying = false
        isBuffering = false
        currentPosMs = 0L
        playbackSnapshotPosMs = 0L
        playbackSnapshotElapsedMs = SystemClock.elapsedRealtime()
        durationMs = 0L
        lyricsData = null
        lyricsLoading = false
        errorMessage = null
        prefs?.clearMusicPlaybackSnapshot()
    }

    fun reloadProfileHistory() {
        recentTracks = prefs?.getRecentMusicTracks().orEmpty()
        excludedTasteIds = prefs?.getExcludedTasteTrackIds().orEmpty()
        refreshInsights()
    }

    fun ingestCatalogTracks(tracks: Collection<MusicTrack>) {
        tracks.forEach { t ->
            if (t.id.isNotBlank()) catalogCache[t.id] = t
        }
        if (madeForYouTracks.isEmpty() && catalogCache.isNotEmpty()) {
            refreshInsights()
        }
    }

    fun getPlayCounts(): Map<String, Int> = localPlayCounts.toMap()

    private fun recordCountedPlay(trackId: String, isFinished: Boolean) {
        if (trackId in excludedTasteIds) return
        val elapsed = if (trackPlayStartedAtMs > 0L) SystemClock.elapsedRealtime() - trackPlayStartedAtMs else currentPosMs
        val counted = isFinished || elapsed >= 30_000L || (durationMs > 0L && elapsed >= durationMs / 2L)
        if (counted) {
            localPlayCounts[trackId] = (localPlayCounts[trackId] ?: 0) + 1
            refreshInsights(skipNetworkMix = true)
        }
    }

    fun playTrack(track: MusicTrack, contextQueue: List<MusicTrack> = emptyList()) {
        playTrackInternal(track = track, contextQueue = contextQueue, isRestore = false)
    }

    private fun playTrackInternal(
        track: MusicTrack,
        contextQueue: List<MusicTrack> = emptyList(),
        isRestore: Boolean = false
    ) {
        if (!isRestore) {
            pendingRestorePositionMs = null
            pendingRestoreTrackId = null
            pendingRestoreWasPlaying = false
            currentTrack?.let { prev ->
                if (prev.id != track.id) recordCountedPlay(prev.id, isFinished = false)
            }
        }
        radioJob?.cancel()
        val cleanQueue = contextQueue.distinctBy { it.id }
        queue = if (cleanQueue.isEmpty()) {
            // Single tapped track (e.g. Search hit): start Metrolist Automix from this seed cleanly.
            listOf(track)
        } else if (cleanQueue.any { it.id == track.id }) {
            cleanQueue
        } else {
            listOf(track) + cleanQueue
        }
        catalogCache[track.id] = track
        cleanQueue.forEach { if (it.id.isNotBlank()) catalogCache[it.id] = it }

        currentTrack = track
        retriedStreamErrorForTrackId = null
        trackPlayStartedAtMs = SystemClock.elapsedRealtime()
        persistPlaybackSnapshot()
        lastEndedTrackId = null
        errorMessage = null
        lyricsData = null
        lyricsSyncOffsetMs = prefs?.getLyricsSyncOffsetMs(track.id) ?: 0L
        lyricsLoading = true
        isBuffering = true
        val initialPos = if (isRestore && pendingRestoreTrackId == track.id) pendingRestorePositionMs ?: 0L else 0L
        currentPosMs = initialPos
        playbackSnapshotPosMs = initialPos
        playbackSnapshotElapsedMs = SystemClock.elapsedRealtime()
        durationMs = (track.durationSec.toLong() * 1000L).coerceAtLeast(0L)

        if (!isRestore) {
            recordPlayedForAutoplayDedupe(track)
            recentTracks = if (prefs != null) {
                prefs.addRecentMusicTrack(track)
            } else {
                (listOf(track) + recentTracks.filterNot { it.id == track.id }).take(25)
            }
        }

        if (automixSeedId != track.id && queue.size <= 1) {
            automixQueue = emptyList()
            automixContinuation = null
            automixSeedId = null
        }

        rebuildUpNext()
        if (autoplayEnabled && !isRestore) {
            prefetchMetrolistAutomixIfNeeded(track)
        }

        startResolveAndPlay(
            track = track,
            forceRefresh = false,
            autoPlayWhenReady = !isRestore
        )
    }

    private fun startResolveAndPlay(
        track: MusicTrack,
        forceRefresh: Boolean,
        autoPlayWhenReady: Boolean,
        skipYoutube: Boolean = false
    ) {
        resolveJob?.cancel()
        resolveJob = scope.launch {
            val lyrJob = launch {
                val loadedLyrics = try {
                    repository.getMusicLyrics(track)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    MusicLyricsData()
                }
                if (currentTrack?.id == track.id) {
                    lyricsData = loadedLyrics
                    lyricsLoading = false
                }
            }

            val resolved = repository.resolveMusicStream(
                track = track,
                audioQuality = audioQuality,
                forceRefresh = forceRefresh,
                skipYoutube = skipYoutube
            )
            if (resolved == null || resolved.url.isBlank()) {
                isBuffering = false
                errorMessage = "Audio stream unavailable for ${track.title}. Trying the next track…"
                delay(450L)
                if (currentTrack?.id == track.id && autoPlayWhenReady) playNext()
                return@launch
            }

            // Fix 0:00 duration immediately if extractor/server resolved real track length
            val updatedTrack = if (resolved.durationSec > 0 &&
                (track.durationSec <= 0 || track.durationFormatted.isBlank() || track.durationFormatted == "0:00")
            ) {
                val fmt = "%d:%02d".format(resolved.durationSec / 60, resolved.durationSec % 60)
                track.copy(durationSec = resolved.durationSec, durationFormatted = fmt)
            } else {
                track
            }
            if (updatedTrack != track) {
                if (currentTrack?.id == track.id) currentTrack = updatedTrack
                queue = queue.map { if (it.id == track.id) updatedTrack else it }
                recentTracks = recentTracks.map { if (it.id == track.id) updatedTrack else it }
                catalogCache[updatedTrack.id] = updatedTrack
                if (durationMs <= 0L) {
                    durationMs = updatedTrack.durationSec.toLong() * 1000L
                }
                // Re-verify lyrics against the newly discovered real track duration if initial lyrics were empty or duration-mismatched
                val curLastMs = lyricsData?.lines?.lastOrNull()?.timeMs ?: 0L
                val realDurMs = updatedTrack.durationSec.toLong() * 1000L
                val durationLooksWrong = curLastMs > 0L && realDurMs > 0L && kotlin.math.abs(curLastMs - realDurMs) > 25_000L && curLastMs > realDurMs + 15_000L
                if (lyricsData == null || lyricsData?.lines.isNullOrEmpty() || durationLooksWrong) {
                    launch {
                        val verifiedLyrics = try {
                            repository.getMusicLyrics(updatedTrack)
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            MusicLyricsData()
                        }
                        if (currentTrack?.id == updatedTrack.id && verifiedLyrics.lines.isNotEmpty()) {
                            lyricsData = verifiedLyrics
                            lyricsLoading = false
                        }
                    }
                }
            }

            val isLocalUri = resolved.url.startsWith("file://", ignoreCase = true) ||
                resolved.url.startsWith("content://", ignoreCase = true)
            MusicPlaybackService.streamHeaders = if (isLocalUri) emptyMap() else resolved.headers

            val metadata = MediaMetadata.Builder()
                .setTitle(updatedTrack.title)
                .setArtist(updatedTrack.artist)
                .setAlbumTitle(updatedTrack.album.ifBlank { "AVOPLAY Music" })
                .apply {
                    if (updatedTrack.coverUrl.startsWith("http", ignoreCase = true)) {
                        setArtworkUri(Uri.parse(updatedTrack.coverUrl))
                    }
                }
                .build()

            val cleanMime = resolved.mimeType.substringBefore(';').trim()
            val mediaItem = MediaItem.Builder()
                .setMediaId(updatedTrack.id)
                .setUri(resolved.url)
                .apply {
                    if (cleanMime.startsWith("audio/") || cleanMime == "application/x-mpegURL") {
                        setMimeType(cleanMime)
                    }
                }
                .setMediaMetadata(metadata)
                .build()

            val mc = mediaController
            if (mc != null) {
                mc.setMediaItem(mediaItem)
                val restorePosition = if (pendingRestoreTrackId == updatedTrack.id) pendingRestorePositionMs else null
                if (restorePosition != null && restorePosition > 0L) mc.seekTo(restorePosition)
                mc.prepare()
                if (restorePosition != null) {
                    if (pendingRestoreWasPlaying) mc.play() else mc.pause()
                    pendingRestorePositionMs = null
                    pendingRestoreTrackId = null
                } else if (autoPlayWhenReady) {
                    mc.play()
                } else {
                    mc.pause()
                }
                val startPos = restorePosition ?: 0L
                currentPosMs = startPos
                playbackSnapshotPosMs = startPos
                playbackSnapshotElapsedMs = SystemClock.elapsedRealtime()
                playbackSpeed = mc.playbackParameters.speed.coerceIn(0.25f, 3f)
            } else {
                pendingMediaItem = mediaItem
            }
            lyrJob.join()
        }
    }

    fun playShuffled(list: List<MusicTrack>) {
        if (list.isEmpty()) return
        val shuffled = list.shuffled()
        isShuffled = true
        playTrack(shuffled.first(), shuffled)
    }

    fun toggleShuffle() {
        isShuffled = !isShuffled
        persistPlaybackSnapshot()
        val current = currentTrack ?: return
        if (isShuffled) {
            val remaining = queue.filterNot { it.id == current.id }.shuffled()
            queue = listOf(current) + remaining
            rebuildUpNext()
        }
    }

    fun toggleAutoplay() {
        autoplayEnabled = !autoplayEnabled
        prefs?.setSettingBoolean("music_autoplay_enabled", autoplayEnabled)
        if (!autoplayEnabled) {
            automixQueue = emptyList()
            automixContinuation = null
        } else {
            currentTrack?.let { prefetchMetrolistAutomixIfNeeded(it) }
        }
        rebuildUpNext()
    }

    fun toggleRepeat() {
        repeatMode = when (repeatMode) {
            "off" -> "all"
            "all" -> "one"
            else -> "off"
        }
        persistPlaybackSnapshot()
    }

    fun updateAudioQuality(q: String) {
        audioQuality = q
        persistPlaybackSnapshot()
    }

    fun addToQueue(track: MusicTrack) {
        if (userQueuedTracks.none { it.id == track.id }) {
            userQueuedTracks = userQueuedTracks + track
            catalogCache[track.id] = track
            rebuildUpNext()
        }
    }

    fun playNextInQueue(track: MusicTrack) {
        userQueuedTracks = listOf(track) + userQueuedTracks.filterNot { it.id == track.id }
        catalogCache[track.id] = track
        rebuildUpNext()
    }

    fun removeFromQueue(trackId: String) {
        userQueuedTracks = userQueuedTracks.filterNot { it.id == trackId }
        automixQueue = automixQueue.filterNot { it.id == trackId }
        queue = queue.filterNot { it.id == trackId }
        rebuildUpNext()
        persistPlaybackSnapshot()
    }

    fun moveUpcomingUp(trackId: String) {
        val uqIdx = userQueuedTracks.indexOfFirst { it.id == trackId }
        if (uqIdx > 0) {
            val mut = userQueuedTracks.toMutableList()
            val moved = mut.removeAt(uqIdx)
            mut.add(uqIdx - 1, moved)
            userQueuedTracks = mut
            rebuildUpNext()
            return
        }
        val cur = currentTrack
        val curIdx = if (cur != null) queue.indexOfFirst { it.id == cur.id } else -1
        val qIdx = queue.indexOfFirst { it.id == trackId }
        if (curIdx >= 0 && qIdx > curIdx + 1) {
            val mut = queue.toMutableList()
            val moved = mut.removeAt(qIdx)
            mut.add(qIdx - 1, moved)
            queue = mut
            rebuildUpNext()
            persistPlaybackSnapshot()
            return
        }
        val amIdx = automixQueue.indexOfFirst { it.id == trackId }
        if (amIdx > 0) {
            val mut = automixQueue.toMutableList()
            val moved = mut.removeAt(amIdx)
            mut.add(amIdx - 1, moved)
            automixQueue = mut
            rebuildUpNext()
        }
    }

    fun startSongRadio(seedTrack: MusicTrack) {
        radioJob?.cancel()
        autoplayEnabled = true
        prefs?.setSettingBoolean("music_autoplay_enabled", true)
        automixQueue = emptyList()
        automixContinuation = null
        automixSeedId = seedTrack.id
        playTrack(seedTrack, listOf(seedTrack))
    }

    fun toggleExcludeFromTaste(trackId: String) {
        if (prefs != null) {
            excludedTasteIds = prefs.toggleExcludedTasteTrackId(trackId)
        } else {
            excludedTasteIds = if (trackId in excludedTasteIds) excludedTasteIds - trackId else excludedTasteIds + trackId
        }
        automixQueue = automixQueue.filterNot { it.id == trackId }
        rebuildUpNext()
        refreshInsights()
    }

    fun refreshInsights(skipNetworkMix: Boolean = false) {
        val allPool = (recentTracks + catalogCache.values + queue).distinctBy { it.id }
            .filterNot { it.id in excludedTasteIds }
        val decayedTop = (recentTracks + allPool).distinctBy { it.id }.take(12)
        val allTimeTop = allPool
            .sortedByDescending { localPlayCounts[it.id] ?: 0 }
            .take(12)
            .map { it to (localPlayCounts[it.id] ?: 1) }

        insights = MusicListeningInsights(
            totalPlays = localPlayCounts.values.sum() + recentTracks.size,
            countedPlays = localPlayCounts.values.sum() + recentTracks.size,
            decayedTopTracks = decayedTop,
            allTimeTopTracks = allTimeTop
        )

        if (skipNetworkMix || mixJob?.isActive == true) {
            if (madeForYouTracks.isEmpty()) madeForYouTracks = decayedTop
            return
        }

        val likedList = prefs?.getLikedTracks().orEmpty()
        mixJob = scope.launch {
            isLoadingInsights = true
            val mixed = runCatching {
                MetrolistAutoplayClient.buildMadeForYouMix(
                    recentTracks = recentTracks,
                    likedTracks = likedList,
                    excludedIds = excludedTasteIds,
                    fallbackCatalog = allPool
                )
            }.getOrDefault(decayedTop)
            madeForYouTracks = mixed.ifEmpty { decayedTop }
            isLoadingInsights = false
        }
    }

    fun togglePlayPause() {
        val mc = mediaController ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
        persistPlaybackSnapshot()
    }

    fun adjustLyricsSync(deltaMs: Long) {
        val next = (lyricsSyncOffsetMs + deltaMs).coerceIn(-5000L, 5000L)
        lyricsSyncOffsetMs = next
        currentTrack?.id?.let { prefs?.setLyricsSyncOffsetMs(it, next) }
        seekSequence++
    }

    fun resetLyricsSync() {
        lyricsSyncOffsetMs = 0L
        currentTrack?.id?.let { prefs?.setLyricsSyncOffsetMs(it, 0L) }
        seekSequence++
    }

    fun cycleLyricsAnimationMode() {
        val modes = com.ariful.euthopiar.data.LyricsAnimationMode.entries
        val next = modes[(modes.indexOf(lyricsAnimationMode) + 1) % modes.size]
        lyricsAnimationMode = next
        prefs?.setLyricsAnimationMode(next.name)
    }

    fun toggleLyricsLineByLine() {
        val next = !lyricsLineByLineOnly
        lyricsLineByLineOnly = next
        prefs?.setLyricsLineByLineOnly(next)
    }

    fun startSleepTimer(minutes: Int) {
        sleepAfterCurrentSong = false
        sleepTimerRemainingMs = (minutes.coerceAtLeast(1).toLong()) * 60_000L
    }

    fun toggleSleepAfterCurrentSong() {
        val next = !sleepAfterCurrentSong
        sleepAfterCurrentSong = next
        if (next) sleepTimerRemainingMs = 0L
    }

    fun cancelSleepTimer() {
        sleepAfterCurrentSong = false
        sleepTimerRemainingMs = 0L
    }

    fun seekTo(positionMs: Long) {
        val mc = mediaController ?: return
        val clamped = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
        runCatching {
            mc.seekTo(clamped)
            currentPosMs = clamped
            playbackSnapshotPosMs = clamped
            playbackSnapshotElapsedMs = SystemClock.elapsedRealtime()
            playbackSpeed = mc.playbackParameters.speed.coerceIn(0.25f, 3f)
            seekSequence++
            persistPlaybackSnapshot()
        }
    }

    fun skipBy(deltaMs: Long) {
        val total = durationMs.coerceAtLeast(1L)
        val next = (currentPosMs + deltaMs).coerceIn(0L, total)
        seekTo(next)
    }

    private fun rebuildUpNext() {
        val curId = currentTrack?.id
        val curIdx = if (curId != null) queue.indexOfFirst { it.id == curId } else -1
        val remainingContext = if (curIdx >= 0 && curIdx + 1 < queue.size) {
            queue.subList(curIdx + 1, queue.size)
        } else {
            emptyList()
        }
        val combined = (userQueuedTracks + remainingContext + if (autoplayEnabled) automixQueue else emptyList())
            .filterNot { it.id == curId || it.id in excludedTasteIds }
            .distinctBy { it.id }
            .take(18)
        upNextTracks = combined
    }

    private fun prefetchMetrolistAutomixIfNeeded(seedTrack: MusicTrack) {
        if (!autoplayEnabled) return
        if (automixQueue.size >= 4 && automixSeedId == seedTrack.id) return
        if (radioJob?.isActive == true) return

        radioJob = scope.launch {
            val exclude = buildSet {
                add(seedTrack.id)
                addAll(recentTracks.take(40).map { it.id })
                addAll(playedSessionIds)
                addAll(queue.map { it.id })
                addAll(userQueuedTracks.map { it.id })
                addAll(automixQueue.map { it.id })
                addAll(excludedTasteIds)
            }
            val excludeKeys = buildSet {
                MetrolistAutoplayClient.normalizeSongKey(seedTrack.title, seedTrack.artist)
                    .takeIf { it.isNotBlank() }?.let(::add)
                recentTracks.take(40).forEach { t ->
                    MetrolistAutoplayClient.normalizeSongKey(t.title, t.artist)
                        .takeIf { it.isNotBlank() }?.let(::add)
                }
                addAll(playedSessionKeys)
                queue.forEach { t ->
                    MetrolistAutoplayClient.normalizeSongKey(t.title, t.artist)
                        .takeIf { it.isNotBlank() }?.let(::add)
                }
                userQueuedTracks.forEach { t ->
                    MetrolistAutoplayClient.normalizeSongKey(t.title, t.artist)
                        .takeIf { it.isNotBlank() }?.let(::add)
                }
                automixQueue.forEach { t ->
                    MetrolistAutoplayClient.normalizeSongKey(t.title, t.artist)
                        .takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val tokenToUse = if (automixSeedId == seedTrack.id) automixContinuation else null
            val page = runCatching {
                MetrolistAutoplayClient.fetchAutoplayQueue(
                    seedTrack = seedTrack,
                    excludeIds = exclude,
                    continuationToken = tokenToUse
                )
            }.getOrNull()

            var candidates = filterNewAutoplayCandidates(
                page?.tracks.orEmpty(),
                exclude,
                excludeKeys
            )

            if (candidates.isEmpty()) {
                val radioRaw = runCatching {
                    repository.getMusicRadioRecommendations(seedTrack, exclude.toList())
                }.getOrDefault(emptyList())
                candidates = filterNewAutoplayCandidates(radioRaw, exclude, excludeKeys)
            }

            if (candidates.isNotEmpty()) {
                automixSeedId = seedTrack.id
                automixContinuation = page?.continuation
                automixQueue = (automixQueue + candidates)
                    .distinctBy { it.id }
                    .distinctBy { MetrolistAutoplayClient.normalizeSongKey(it.title, it.artist).ifBlank { it.id } }
                rebuildUpNext()
            }
        }
    }

    fun playNext() {
        val cur = currentTrack ?: return
        recordCountedPlay(cur.id, isFinished = false)

        // 1. User-queued ("Play Next" / "Add to Queue") always goes first
        if (userQueuedTracks.isNotEmpty()) {
            val nextTrack = userQueuedTracks.first()
            userQueuedTracks = userQueuedTracks.drop(1)
            val updatedQueue = (queue.takeWhile { it.id != cur.id } + listOf(cur, nextTrack) +
                queue.dropWhile { it.id != cur.id }.drop(1)).distinctBy { it.id }
            playTrack(nextTrack, updatedQueue)
            return
        }

        // 2. Remaining items in active album / playlist / queue context
        val idx = queue.indexOfFirst { it.id == cur.id }
        if (idx >= 0 && idx + 1 < queue.size) {
            playTrack(queue[idx + 1], queue)
            return
        }

        // 3. Repeat All wraps the queue cleanly
        if (repeatMode == "all" && queue.size > 1) {
            playTrack(queue.first(), queue)
            return
        }

        // 4. Metrolist Autoplay OFF -> stop playback after single song/album finishes
        if (!autoplayEnabled) {
            mediaController?.pause()
            return
        }

        // 5. Consume pre-fetched Metrolist Automix queue (skipping any song played since prefetch)
        val consumeExcludeIds = buildSet {
            add(cur.id)
            addAll(playedSessionIds)
            addAll(queue.map { it.id })
            addAll(excludedTasteIds)
        }
        val consumeExcludeKeys = buildSet {
            addAll(playedSessionKeys)
            queue.forEach { t ->
                MetrolistAutoplayClient.normalizeSongKey(t.title, t.artist)
                    .takeIf { it.isNotBlank() }?.let(::add)
            }
        }
        val filteredAutomix = filterNewAutoplayCandidates(
            automixQueue,
            consumeExcludeIds,
            consumeExcludeKeys
        )
        if (filteredAutomix.isNotEmpty()) {
            val nextAuto = filteredAutomix.first()
            automixQueue = filteredAutomix.drop(1)
            val updatedQueue = (queue + nextAuto).distinctBy { it.id }
            automixSeedId = nextAuto.id
            playTrack(nextAuto, updatedQueue)
            return
        }
        automixQueue = emptyList()

        // 6. Otherwise fetch Metrolist YouTube Music `/next` Automix + fallback Radio on-demand
        if (radioJob?.isActive == true) return
        radioJob = scope.launch {
            isBuffering = true
            val exclude = buildSet {
                add(cur.id)
                addAll(recentTracks.take(40).map { it.id })
                addAll(playedSessionIds)
                addAll(queue.map { it.id })
                addAll(excludedTasteIds)
            }
            val excludeKeys = buildSet {
                MetrolistAutoplayClient.normalizeSongKey(cur.title, cur.artist)
                    .takeIf { it.isNotBlank() }?.let(::add)
                recentTracks.take(40).forEach { t ->
                    MetrolistAutoplayClient.normalizeSongKey(t.title, t.artist)
                        .takeIf { it.isNotBlank() }?.let(::add)
                }
                addAll(playedSessionKeys)
                queue.forEach { t ->
                    MetrolistAutoplayClient.normalizeSongKey(t.title, t.artist)
                        .takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val page = runCatching {
                MetrolistAutoplayClient.fetchAutoplayQueue(
                    seedTrack = cur,
                    excludeIds = exclude,
                    continuationToken = if (automixSeedId == cur.id) automixContinuation else null
                )
            }.getOrNull()

            var candidates = filterNewAutoplayCandidates(
                page?.tracks.orEmpty(),
                exclude,
                excludeKeys
            )

            if (candidates.isEmpty()) {
                val radioRaw = runCatching {
                    repository.getMusicRadioRecommendations(cur, exclude.toList())
                }.getOrDefault(emptyList())
                candidates = filterNewAutoplayCandidates(radioRaw, exclude, excludeKeys)
            }

            if (candidates.isNotEmpty()) {
                val ordered = if (isShuffled) candidates.shuffled() else candidates
                val firstNext = ordered.first()
                automixSeedId = cur.id
                automixContinuation = page?.continuation
                automixQueue = ordered.drop(1)
                val radioQueue = (queue + firstNext).distinctBy { it.id }
                radioJob = null
                playTrack(firstNext, radioQueue)
            } else {
                isBuffering = false
                radioJob = null
                errorMessage = "No suitable next track found. Try another song."
            }
        }
    }

    fun playPrevious() {
        if (currentPosMs > 3500L) {
            seekTo(0L)
            return
        }
        val cur = currentTrack ?: return
        val idx = queue.indexOfFirst { it.id == cur.id }
        if (idx > 0) {
            playTrack(queue[idx - 1], queue)
        } else {
            seekTo(0L)
            mediaController?.play()
        }
    }

    fun pauseForVideoPlayback() {
        runCatching {
            if (mediaController?.isPlaying == true) {
                mediaController?.pause()
            }
        }
    }

    fun release() {
        runCatching { stopAudioVisualizer() }
        progressJob?.cancel()
        resolveJob?.cancel()
        radioJob?.cancel()
        mixJob?.cancel()
        scope.coroutineContext[Job]?.cancel()
        MusicPlaybackService.onSkipNextRequested = null
        MusicPlaybackService.onSkipPreviousRequested = null
        controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
        controllerFuture = null
        mediaController = null
    }
}
