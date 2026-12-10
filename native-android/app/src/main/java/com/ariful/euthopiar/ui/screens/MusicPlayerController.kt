package com.ariful.euthopiar.ui.screens

import android.content.ComponentName
import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ariful.euthopiar.MusicPlaybackService
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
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
    private var lastEndedTrackId: String? = null
    private var audioVisualizer: Visualizer? = null
    private var pendingRestorePositionMs: Long? = null
    private var pendingRestoreTrackId: String? = null
    private var pendingRestoreWasPlaying: Boolean = false
    private var lastSnapshotWriteAtMs: Long = 0L

    var visualizerLevels by mutableStateOf(List(24) { 0.02f })
        private set
    var visualizerHasSignal by mutableStateOf(false)
        private set
    var visualizerBassEnergy by mutableStateOf(0f)
        private set
    var visualizerPhase by androidx.compose.runtime.mutableFloatStateOf(0f)
        private set
    private var smoothedVisualizerLevels = FloatArray(24) { 0.02f }
    var beatSequence by mutableIntStateOf(0)
        private set

    var currentTrack by mutableStateOf<MusicTrack?>(null)
        private set
    var queue by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var recentTracks by mutableStateOf<List<MusicTrack>>(prefs?.getRecentMusicTracks().orEmpty())
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var isShuffled by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf("off") // "off" | "all" | "one"
        private set
    var audioQuality by mutableStateOf("MAX") // "LOW" | "MED" | "HIGH" | "MAX"
        private set
    var currentPosMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var lyricsData by mutableStateOf<MusicLyricsData?>(null)
        private set
    var lyricsLoading by mutableStateOf(false)
        private set
    var lyricsSyncOffsetMs by mutableLongStateOf(0L)
        private set
    val lyrics: String?
        get() = lyricsData?.plainLyrics
    var errorMessage by mutableStateOf<String?>(null)
        private set

    init {
        MusicPlaybackService.onSkipNextRequested = {
            scope.launch { playNext() }
        }
        MusicPlaybackService.onSkipPreviousRequested = {
            scope.launch { playPrevious() }
        }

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
                } ?: restoreSavedPlayback()
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(appContext))

        progressJob = scope.launch {
            while (true) {
                val mc = mediaController
                if (mc != null) {
                    if (mc.currentPosition >= 0L) currentPosMs = mc.currentPosition
                    if (mc.duration > 0) durationMs = mc.duration
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastSnapshotWriteAtMs >= 1_000L) {
                        persistPlaybackSnapshot()
                        lastSnapshotWriteAtMs = now
                    }
                }
                delay(1_000L)
            }
        }
    }

    private fun attachControllerListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = controller.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED) {
                    val endedId = currentTrack?.id
                    if (endedId != null && lastEndedTrackId != endedId) {
                        lastEndedTrackId = endedId
                        if (repeatMode == "one") {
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


    fun startAudioVisualizer() {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val sessionId = MusicPlaybackService.audioSessionId
        if (sessionId <= 0 || audioVisualizer != null) return

        var effect: Visualizer? = null
        runCatching {
            var bassFloor = 0.035f
            var lastBeatAtMs = 0L
            val captureRange = Visualizer.getCaptureSizeRange()
            // A 512-point FFT is sufficient for this 24-band display and lighter on older phones.
            val captureSize = 512.coerceIn(captureRange[0], captureRange[1])
            effect = Visualizer(sessionId).also { visualizer ->
                visualizer.captureSize = captureSize
                val captureRate = Visualizer.getMaxCaptureRate().coerceAtMost(20_000).coerceAtLeast(10_000)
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
                            if (binCount < 8) return
                            val magnitudes = FloatArray(binCount)
                            var strongestBin = 0f
                            for (bin in 1 until binCount) {
                                val real = fft[bin * 2].toInt()
                                val imaginary = fft[bin * 2 + 1].toInt()
                                val magnitude = kotlin.math.sqrt(
                                    (real * real + imaginary * imaginary).toFloat()
                                )
                                magnitudes[bin] = magnitude
                                strongestBin = maxOf(strongestBin, magnitude)
                            }

                            // Logarithmic buckets cover the full bass-to-treble FFT range.
                            val logMax = kotlin.math.ln((binCount - 1).toFloat().coerceAtLeast(2f))
                            val levels = List(24) { index ->
                                val first = kotlin.math.exp(logMax * (index.toFloat() / 24f))
                                    .toInt().coerceIn(1, binCount - 1)
                                val last = kotlin.math.exp(logMax * ((index + 1).toFloat() / 24f))
                                    .toInt().coerceIn(first + 1, binCount)
                                var peak = 0f
                                for (bin in first until last) peak = maxOf(peak, magnitudes[bin])
                                // Suppress the noise floor and preserve useful movement.
                                ((peak - 3.5f) / 105f).coerceIn(0f, 1f)
                            }
                            val bassEnergy = levels.take(5).average().toFloat().coerceIn(0f, 1f)
                            val hasSignal = strongestBin > 5f && levels.any { it > 0.025f }

                            val now = android.os.SystemClock.elapsedRealtime()
                            val isBeat = bassEnergy > maxOf(0.14f, bassFloor * 1.34f) &&
                                now - lastBeatAtMs > 190L
                            // Adaptive floor follows the song's average bass level.
                            bassFloor = bassFloor * 0.94f + bassEnergy * 0.06f
                            if (isBeat) lastBeatAtMs = now

                            // Fast attack + slower release keeps bars fluid without synthetic motion.
                            val smoothed = FloatArray(levels.size) { index ->
                                val previous = smoothedVisualizerLevels[index]
                                val target = levels[index]
                                val response = if (target > previous) 0.48f else 0.20f
                                (previous + (target - previous) * response).coerceIn(0.04f, 1f)
                            }
                            smoothedVisualizerLevels = smoothed
                            scope.launch {
                                visualizerLevels = smoothed.toList()
                                visualizerBassEnergy = bassEnergy
                                visualizerPhase = (visualizerPhase + 0.16f) % 6.2831855f
                                visualizerHasSignal = hasSignal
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
            visualizerPhase = 0f
            smoothedVisualizerLevels = FloatArray(24) { 0.06f }
        }
    }

    fun stopAudioVisualizer() {
        runCatching { audioVisualizer?.setDataCaptureListener(null, 0, false, false) }
        runCatching { audioVisualizer?.enabled = false }
        runCatching { audioVisualizer?.release() }
        audioVisualizer = null
        visualizerLevels = List(24) { 0.02f }
        visualizerBassEnergy = 0f
        visualizerHasSignal = false
        visualizerPhase = 0f
        smoothedVisualizerLevels = FloatArray(24) { 0.06f }
    }


    private fun restoreSavedPlayback() {
        val saved = prefs?.getMusicPlaybackSnapshot() ?: return
        val track = saved.queue.firstOrNull { it.id == saved.currentTrackId } ?: return
        queue = saved.queue
        isShuffled = saved.isShuffled
        repeatMode = saved.repeatMode
        audioQuality = saved.audioQuality
        pendingRestorePositionMs = saved.positionMs
        pendingRestoreTrackId = track.id
        pendingRestoreWasPlaying = saved.wasPlaying
        playTrack(track, saved.queue)
    }

    private fun persistPlaybackSnapshot() {
        val track = currentTrack ?: return
        if (queue.isEmpty()) return
        prefs?.saveMusicPlaybackSnapshot(
            MusicPlaybackSnapshot(
                queue = queue,
                currentTrackId = track.id,
                positionMs = currentPosMs,
                wasPlaying = mediaController?.isPlaying == true,
                isShuffled = isShuffled,
                repeatMode = repeatMode,
                audioQuality = audioQuality
            )
        )
    }

    fun reloadProfileHistory() {
        recentTracks = prefs?.getRecentMusicTracks().orEmpty()
    }

    fun playTrack(track: MusicTrack, contextQueue: List<MusicTrack> = emptyList()) {
        radioJob?.cancel()
        val cleanQueue = contextQueue.distinctBy { it.id }
        queue = if (cleanQueue.isEmpty()) {
            // A direct Search tap is a single-track context, never the search result list.
            listOf(track)
        } else if (cleanQueue.any { it.id == track.id }) {
            cleanQueue
        } else {
            listOf(track) + cleanQueue
        }
        currentTrack = track
        persistPlaybackSnapshot()
        lastEndedTrackId = null
        errorMessage = null
        lyricsData = null
        lyricsSyncOffsetMs = 0L
        lyricsLoading = true
        isBuffering = true
        currentPosMs = 0L
        durationMs = (track.durationSec.toLong() * 1000L).coerceAtLeast(0L)

        recentTracks = if (prefs != null) {
            prefs.addRecentMusicTrack(track)
        } else {
            (listOf(track) + recentTracks.filterNot { it.id == track.id }).take(25)
        }

        resolveJob?.cancel()
        resolveJob = scope.launch {
            val lyrJob = launch {
                lyricsData = try {
                    repository.getMusicLyrics(track)
                } catch (_: Exception) {
                    MusicLyricsData()
                }
                lyricsLoading = false
            }
            val audioUrl = repository.resolveMusicAudioUrl(track)
            if (audioUrl.isNullOrBlank()) {
                isBuffering = false
                errorMessage = "Audio stream unavailable for ${track.title}. Trying the next track…"
                // A broken/expired provider URL must not silently stop autoplay.
                delay(450L)
                if (currentTrack?.id == track.id) playNext()
                return@launch
            }

            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album.ifBlank { "Rhythm Music" })
                .apply {
                    if (track.coverUrl.startsWith("http", ignoreCase = true)) {
                        setArtworkUri(Uri.parse(track.coverUrl))
                    }
                }
                .build()

            val mediaItem = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(audioUrl)
                .setMediaMetadata(metadata)
                .build()

            val mc = mediaController
            if (mc != null) {
                mc.setMediaItem(mediaItem)
                val restorePosition = if (pendingRestoreTrackId == track.id) pendingRestorePositionMs else null
                if (restorePosition != null && restorePosition > 0L) mc.seekTo(restorePosition)
                mc.prepare()
                if (restorePosition != null) {
                    if (pendingRestoreWasPlaying) mc.play() else mc.pause()
                    pendingRestorePositionMs = null
                    pendingRestoreTrackId = null
                } else {
                    mc.play()
                }
                currentPosMs = restorePosition ?: 0L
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
        }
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

    fun removeFromQueue(trackId: String) {
        queue = queue.filterNot { it.id == trackId }
        persistPlaybackSnapshot()
    }

    fun togglePlayPause() {
        val mc = mediaController ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
        persistPlaybackSnapshot()
    }

    fun adjustLyricsSync(deltaMs: Long) {
        lyricsSyncOffsetMs = (lyricsSyncOffsetMs + deltaMs).coerceIn(-5000L, 5000L)
    }

    fun resetLyricsSync() {
        lyricsSyncOffsetMs = 0L
    }

    fun seekTo(positionMs: Long) {
        val mc = mediaController ?: return
        val clamped = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
        mc.seekTo(clamped)
        currentPosMs = clamped
        persistPlaybackSnapshot()
    }

    fun skipBy(deltaMs: Long) {
        val total = durationMs.coerceAtLeast(1L)
        val next = (currentPosMs + deltaMs).coerceIn(0L, total)
        seekTo(next)
    }

    fun playNext() {
        val cur = currentTrack ?: return
        val idx = queue.indexOfFirst { it.id == cur.id }

        if (idx >= 0 && idx + 1 < queue.size) {
            // Shuffle is applied to the remaining queue once, so tracks never repeat randomly.
            playTrack(queue[idx + 1], queue)
            return
        }

        if (repeatMode == "all" && queue.size > 1) {
            playTrack(queue.first(), queue)
            return
        }

        // Queue finished: continue with the server's Spotify-style genre/mood radio.
        if (radioJob?.isActive == true) return
        radioJob = scope.launch {
            val excluded = (recentTracks.take(12).map { it.id } + queue.map { it.id })
                .distinct()
            val recommendations = try {
                repository.getMusicRadioRecommendations(cur, excluded)
            } catch (_: Exception) {
                emptyList()
            }
            val candidates = recommendations
                .filterNot { it.id == cur.id }
                .distinctBy { it.id }
            if (candidates.isNotEmpty()) {
                val orderedCandidates = if (isShuffled) candidates.shuffled() else candidates
                val radioQueue = listOf(cur) + orderedCandidates
                radioJob = null
                playTrack(orderedCandidates.first(), radioQueue)
            } else {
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
            // Spotify-style: Previous on the first track restarts it instead of jumping to the end.
            seekTo(0L)
            mediaController?.play()
        }
    }

    fun pauseForVideoPlayback() {
        if (mediaController?.isPlaying == true) {
            mediaController?.pause()
        }
    }

    fun release() {
        persistPlaybackSnapshot()
        stopAudioVisualizer()
        progressJob?.cancel()
        resolveJob?.cancel()
        radioJob?.cancel()
        scope.coroutineContext[Job]?.cancel()
        MusicPlaybackService.onSkipNextRequested = null
        MusicPlaybackService.onSkipPreviousRequested = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
