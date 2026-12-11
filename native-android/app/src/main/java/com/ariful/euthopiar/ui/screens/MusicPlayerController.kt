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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ariful.euthopiar.MusicPlaybackService
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MusicListeningInsights
import com.ariful.euthopiar.data.MusicLyricsData
import com.ariful.euthopiar.data.MusicPlaybackSnapshot
import com.ariful.euthopiar.data.MusicTrack
import com.ariful.euthopiar.data.ResolvedMusicStream
import com.ariful.euthopiar.music.autoplay.EndReason
import com.ariful.euthopiar.music.autoplay.ExplicitFeedback
import com.ariful.euthopiar.music.autoplay.Origin
import com.ariful.euthopiar.music.autoplay.PlaybackEvent
import com.ariful.euthopiar.music.autoplay.QueueItem
import com.ariful.euthopiar.music.autoplay.RepeatMode
import com.ariful.euthopiar.music.autoplay.TuneflowAutoplayHost
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class MusicQueueEntry(
    val track: MusicTrack,
    val origin: Origin,
    val reasons: List<String> = emptyList(),
    val isCurrent: Boolean = false,
)

class MusicPlayerController(
    context: Context,
    private val repository: AvoRepository,
    private val prefs: AppPreferences? = null,
) {
    private val appContext = context.applicationContext
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingMediaItem: MediaItem? = null
    // A restored queue item must be prepared paused; only an explicit user play may start it.
    private var pendingMediaItemShouldPlay: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var resolveJob: Job? = null
    private var prefetchJob: Job? = null
    private var autoNextJob: Job? = null
    private var naturalEndHandledTrackId: String? = null
    private var audioVisualizer: Visualizer? = null

    private var pendingRestorePositionMs: Long? = null
    private var pendingRestoreTrackId: String? = null
    private var pendingRestoreWasPlaying: Boolean = false
    private var lastSnapshotWriteAtMs: Long = 0L

    // Tuneflow autoplay coordinator state (wall-clock playback tracking & pre-resolved stream cache)
    private val autoplayHost = TuneflowAutoplayHost(appContext, prefs)
    private val preResolvedUrls = ConcurrentHashMap<String, ResolvedMusicStream>()
    private val retryCountsByTrackId = ConcurrentHashMap<String, Int>()
    private var trackingId: String? = null
    private var trackingWasAutoplay: Boolean = false
    private var trackingDurationMs: Long = 0L
    private var listenedMs: Long = 0L
    private var playingSince: Long = -1L
    private var consecutiveErrors: Int = 0
    private var lastRadioSeedId: String? = null
    private var fadeInOnCurrentStart: Boolean = false

    var visualizerLevels by mutableStateOf(List(24) { 0.02f })
        private set
    var visualizerHasSignal by mutableStateOf(false)
        private set
    var visualizerBassEnergy by mutableFloatStateOf(0f)
        private set
    var visualizerPhase by mutableFloatStateOf(0f)
        private set
    private var smoothedVisualizerLevels = FloatArray(24) { 0.02f }
    var beatSequence by mutableIntStateOf(0)
        private set

    var currentTrack by mutableStateOf<MusicTrack?>(null)
        private set
    var queue by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var queueEntries by mutableStateOf<List<MusicQueueEntry>>(emptyList())
        private set
    var currentQueueOrigin by mutableStateOf(Origin.CONTEXT)
        private set
    var currentAutoplayReasons by mutableStateOf<List<String>>(emptyList())
        private set
    private var autoplayEnabledState by mutableStateOf(prefs?.getSettingBoolean("music_autoplay_enabled", true) ?: true)
    val autoplayEnabled: Boolean
        get() = autoplayEnabledState
    private var timeOfDayBiasEnabledState by mutableStateOf(prefs?.getSettingBoolean("music_time_of_day_bias", true) ?: true)
    val timeOfDayBiasEnabled: Boolean
        get() = timeOfDayBiasEnabledState
    private var crossfadeSecondsState by mutableIntStateOf((prefs?.getSettingInt("music_crossfade_seconds", 0) ?: 0).coerceIn(0, 8))
    val crossfadeSeconds: Int
        get() = crossfadeSecondsState
    var dislikedTrackIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var excludedTasteIds by mutableStateOf<Set<String>>(prefs?.getExcludedMusicTasteIds().orEmpty())
        private set
    var catalogTrackCount by mutableIntStateOf(0)
        private set
    var engineObservations by mutableIntStateOf(0)
        private set
    var listeningInsights by mutableStateOf(MusicListeningInsights())
        private set
    var madeForYouTracks by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var musicRecentSearches by mutableStateOf<List<String>>(prefs?.getMusicRecentSearches().orEmpty())
        private set
    var searchClickCounts by mutableStateOf<Map<String, Int>>(prefs?.getMusicSearchClickCounts().orEmpty())
        private set

    var recentTracks by mutableStateOf<List<MusicTrack>>(prefs?.getRecentMusicTracks().orEmpty())
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var isShuffled by mutableStateOf(true)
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

        val initialSeeds = (prefs?.getRecentMusicTracks().orEmpty() + prefs?.getLikedTracks().orEmpty())
            .distinctBy { it.id }
        autoplayHost.initializeAsync(initialSeeds) {
            // Restore the user's Auto Play preference; normal queue continuation is independent
            // from the separate, explicitly-started Song Radio recommendation mode.
            autoplayEnabledState = autoplayHost.queue.autoplayEnabled
            syncEngineDiagnostics()
            refreshQueueState()
            refreshInsights()
            prefetchNextAudioUrl()
        }

        val sessionToken = SessionToken(appContext, ComponentName(appContext, MusicPlaybackService::class.java))
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future

        future.addListener({
            try {
                val controller = future.get()
                mediaController = controller
                // Opening AVOPLAY must never start music by itself. A restored session
                // remains available in the Music section, but starts paused.
                controller.pause()
                attachControllerListener(controller)
                pendingMediaItem?.let { item ->
                    val shouldPlay = pendingMediaItemShouldPlay
                    pendingMediaItem = null
                    pendingMediaItemShouldPlay = false
                    controller.setMediaItem(item)
                    controller.prepare()
                    if (shouldPlay) controller.play() else controller.pause()
                } ?: restoreSavedPlayback()
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(appContext))

        progressJob = scope.launch {
            while (true) {
                val mc = mediaController
                if (mc != null) {
                    if (mc.currentPosition >= 0L) currentPosMs = mc.currentPosition
                    val mcDur = mc.duration
                    if (mcDur > 0L && mcDur != C.TIME_UNSET) {
                        if (durationMs != mcDur) {
                            applyResolvedDuration(currentTrack?.id, mcDur)
                        }
                    } else if (durationMs <= 0L) {
                        val sec = currentTrack?.durationSec ?: 0
                        if (sec > 0) durationMs = sec.toLong() * 1000L
                    }
                    updateCrossfadeVolume(mc)
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastSnapshotWriteAtMs >= 1_000L) {
                        persistPlaybackSnapshot()
                        lastSnapshotWriteAtMs = now
                    }
                }
                delay(250L)
            }
        }
    }

    private fun attachControllerListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                val id = trackingId ?: return
                val now = SystemClock.elapsedRealtime()
                if (playing) {
                    if (playingSince < 0L) playingSince = now
                } else if (playingSince >= 0L) {
                    listenedMs += now - playingSince
                    playingSince = -1L
                }
                val dur = controller.duration
                if (trackingDurationMs <= 0L && dur > 0L && dur != C.TIME_UNSET) {
                    trackingDurationMs = dur
                }
                // Keep snapshot accurate when pausing/resuming
                if (id == currentTrack?.id) persistPlaybackSnapshot()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    val actualDuration = controller.duration
                    if (actualDuration > 0L && actualDuration != C.TIME_UNSET) {
                        applyResolvedDuration(currentTrack?.id, actualDuration)
                    } else if (durationMs <= 0L) {
                        val sec = currentTrack?.durationSec ?: 0
                        if (sec > 0) durationMs = sec.toLong() * 1000L
                    }
                    if (trackingDurationMs <= 0L && durationMs > 0L) {
                        trackingDurationMs = durationMs
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    handleNaturalTrackEnd(controller)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val cur = currentTrack ?: return
                preResolvedUrls.remove(cur.id)
                val attempts = retryCountsByTrackId[cur.id] ?: 0
                if (attempts < 2) {
                    retryCountsByTrackId[cur.id] = attempts + 1
                    errorMessage = "Switching audio source…"
                    isBuffering = true
                    refreshCurrentStream(cur)
                } else {
                    handleStreamFailure(cur)
                }
            }
        })
    }

    private fun handleNaturalTrackEnd(controller: MediaController) {
        val cur = currentTrack ?: return
        if (naturalEndHandledTrackId == cur.id) return
        naturalEndHandledTrackId = cur.id
        finishTracking(EndReason.FINISHED)
        if (repeatMode == "one") {
            fadeInOnCurrentStart = false
            naturalEndHandledTrackId = null
            controller.volume = 1f
            beginTracking(cur, wasAutoplay = false)
            controller.seekTo(0L)
            controller.play()
            refreshQueueState()
            return
        }
        if (!autoplayEnabled) {
            isPlaying = false
            isBuffering = false
            refreshQueueState()
            errorMessage = null
            return
        }
        // Consume the current queue first; if it is exhausted, wait for the related-track refill.
        scope.launch {
            if (autoplayHost.queue.lookahead(1).isEmpty()) {
                isBuffering = true
                errorMessage = null
                ensureAutoNextQueueDepth(cur, force = true)
                autoNextJob?.join()
            }
            if (currentTrack?.id != cur.id) return@launch
            if (!autoplayEnabled) {
                isPlaying = false
                isBuffering = false
                refreshQueueState()
                return@launch
            }
            if (autoplayHost.queue.lookahead(1).isEmpty()) {
                // Last-resort continuity only when discovery is unavailable.
                autoplayHost.ensureTracksPresentSynchronously(listOf(cur))
                autoplayHost.queue.addAutoNext(listOf(autoplayHost.trackForMusicTrack(cur)))
                refreshQueueState()
            }
            advanceQueue(naturalEnd = true, reasonOnEmpty = EndReason.FINISHED)
        }
    }

    // ---------------------------------------------------------------- Audio Visualizer

    fun startAudioVisualizer() {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val sessionId = MusicPlaybackService.audioSessionId
        if (sessionId <= 0 || audioVisualizer != null) return

        var effect: Visualizer? = null
        runCatching {
            var bassFloor = 0.035f
            var lastBeatAtMs = 0L
            val captureRange = Visualizer.getCaptureSizeRange()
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

                            val logMax = kotlin.math.ln((binCount - 1).toFloat().coerceAtLeast(2f))
                            val levels = List(24) { index ->
                                val first = kotlin.math.exp(logMax * (index.toFloat() / 24f))
                                    .toInt().coerceIn(1, binCount - 1)
                                val last = kotlin.math.exp(logMax * ((index + 1).toFloat() / 24f))
                                    .toInt().coerceIn(first + 1, binCount)
                                var peak = 0f
                                for (bin in first until last) peak = maxOf(peak, magnitudes[bin])
                                ((peak - 3.5f) / 105f).coerceIn(0f, 1f)
                            }
                            val bassEnergy = levels.take(5).average().toFloat().coerceIn(0f, 1f)
                            val hasSignal = strongestBin > 5f && levels.any { it > 0.025f }

                            val now = SystemClock.elapsedRealtime()
                            val isBeat = bassEnergy > maxOf(0.14f, bassFloor * 1.34f) &&
                                now - lastBeatAtMs > 190L
                            bassFloor = bassFloor * 0.94f + bassEnergy * 0.06f
                            if (isBeat) lastBeatAtMs = now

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

    // ---------------------------------------------------------------- Snapshot & Profile

    private fun restoreSavedPlayback() {
        val saved = prefs?.getMusicPlaybackSnapshot() ?: return
        val track = saved.queue.firstOrNull { it.id == saved.currentTrackId } ?: return
        // Shuffle is a permanent playback rule; do not restore an old OFF state.
        isShuffled = true
        autoplayHost.queue.enableShuffle(true)
        repeatMode = saved.repeatMode
        autoplayHost.queue.repeatMode = repeatModeFromString(saved.repeatMode)
        audioQuality = saved.audioQuality
        pendingRestorePositionMs = saved.positionMs
        pendingRestoreTrackId = track.id
        // Keep the saved track/position visible, but require an explicit user Play action.
        pendingRestoreWasPlaying = false
        playTrackInternal(track, saved.queue, isRestoring = true)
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
        excludedTasteIds = prefs?.getExcludedMusicTasteIds().orEmpty()
        musicRecentSearches = prefs?.getMusicRecentSearches().orEmpty()
        searchClickCounts = prefs?.getMusicSearchClickCounts().orEmpty()
        autoplayHost.reloadProfile {
            autoplayEnabledState = autoplayHost.queue.autoplayEnabled
            syncEngineDiagnostics()
            refreshQueueState()
            refreshInsights()
        }
    }

    // ---------------------------------------------------------------- Tuneflow Catalog & Feedback

    fun refreshInsights() {
        val likedIds = prefs?.getLikedTracks().orEmpty().map { it.id }.toSet()
        autoplayHost.computeInsightsAndMadeForYou(excludedTasteIds, likedIds) { insights, recs ->
            listeningInsights = insights
            madeForYouTracks = recs
        }
    }

    /** Feed newly fetched trending/search/playlist tracks into Tuneflow's semantic index. */
    fun ingestCatalogTracks(tracks: Collection<MusicTrack>, popularityBoost: Float? = null) {
        if (tracks.isEmpty()) return
        autoplayHost.ingestTracks(tracks, popularityBoost = popularityBoost) {
            syncEngineDiagnostics()
            refreshQueueState()
            refreshInsights()
        }
    }

    fun onTrackLikeChanged(track: MusicTrack, liked: Boolean) {
        autoplayHost.recordExplicitFeedback(
            track = track,
            kind = if (liked) ExplicitFeedback.LIKE else ExplicitFeedback.UNLIKE
        )
        syncEngineDiagnostics()
        refreshQueueState()
        refreshInsights()
    }

    fun isExcludedFromTaste(trackId: String): Boolean = trackId in excludedTasteIds

    fun toggleExcludeFromTaste(trackId: String) {
        val next = excludedTasteIds.toMutableSet()
        if (!next.add(trackId)) next.remove(trackId)
        excludedTasteIds = next
        prefs?.saveExcludedMusicTasteIds(next)
        refreshInsights()
    }

    fun excludeTracksFromTaste(trackIds: List<String>, exclude: Boolean) {
        val next = excludedTasteIds.toMutableSet()
        if (exclude) next.addAll(trackIds) else next.removeAll(trackIds.toSet())
        excludedTasteIds = next
        prefs?.saveExcludedMusicTasteIds(next)
        refreshInsights()
    }

    fun clearExcludedTasteIds() {
        excludedTasteIds = emptySet()
        prefs?.saveExcludedMusicTasteIds(emptySet())
        refreshInsights()
    }

    fun setTimeOfDayBiasEnabled(enabled: Boolean) {
        timeOfDayBiasEnabledState = enabled
        autoplayHost.setTimeOfDayBiasEnabled(enabled)
        syncEngineDiagnostics()
        refreshQueueState()
        prefetchNextAudioUrl()
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 8)
        crossfadeSecondsState = clamped
        prefs?.setSettingInt("music_crossfade_seconds", clamped)
        if (clamped == 0) {
            fadeInOnCurrentStart = false
            mediaController?.volume = 1f
        }
    }

    fun addSearchHistory(query: String) {
        musicRecentSearches = prefs?.addMusicRecentSearch(query) ?: musicRecentSearches
    }

    fun removeSearchHistory(query: String) {
        musicRecentSearches = prefs?.removeMusicRecentSearch(query) ?: musicRecentSearches
    }

    fun clearSearchHistory() {
        prefs?.clearMusicRecentSearches()
        musicRecentSearches = emptyList()
    }

    fun recordSearchClick(kind: String, id: String) {
        if (id.isBlank()) return
        searchClickCounts = prefs?.incrementMusicSearchClick("$kind:$id") ?: searchClickCounts
    }

    fun clearListeningHistory() {
        prefs?.clearRecentMusicTracks()
        recentTracks = emptyList()
        autoplayHost.clearListeningHistory {
            syncEngineDiagnostics()
            refreshQueueState()
            refreshInsights()
        }
    }

    fun dislikeTrack(track: MusicTrack) {
        val isCurrentlyPlaying = currentTrack?.id == track.id
        autoplayHost.recordExplicitFeedback(track, ExplicitFeedback.DISLIKE)
        syncEngineDiagnostics()
        refreshQueueState()
        if (isCurrentlyPlaying) {
            playNext()
        } else {
            prefetchNextAudioUrl()
        }
    }

    fun undislikeTrack(trackId: String) {
        autoplayHost.engine.unban(trackId)
        autoplayHost.queue.forceRebuildAutoplay()
        autoplayHost.saveSnapshotNow()
        syncEngineDiagnostics()
        refreshQueueState()
    }

    fun isTrackDisliked(trackId: String): Boolean = trackId in dislikedTrackIds

    // ---------------------------------------------------------------- Queue Commands

    fun playTrack(track: MusicTrack, contextQueue: List<MusicTrack> = emptyList()) {
        consecutiveErrors = 0
        playTrackInternal(track, contextQueue, isRestoring = false)
    }

    private fun playTrackInternal(
        track: MusicTrack,
        contextQueue: List<MusicTrack>,
        isRestoring: Boolean,
    ) {
        autoNextJob?.cancel()
        autoNextJob = null
        naturalEndHandledTrackId = null
        fadeInOnCurrentStart = false
        if (!isRestoring) {
            finishTracking(EndReason.USER_PICKED_OTHER)
        }
        val cleanQueue = contextQueue.distinctBy { it.id }
        val contextMusicTracks = if (cleanQueue.isEmpty()) {
            listOf(track)
        } else if (cleanQueue.any { it.id == track.id }) {
            cleanQueue
        } else {
            listOf(track) + cleanQueue
        }
        val startIdx = contextMusicTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        autoplayHost.ensureTracksPresentSynchronously(contextMusicTracks)
        val tfContext = contextMusicTracks.map { autoplayHost.trackForMusicTrack(it) }
        val item = autoplayHost.queue.playContext(tfContext, startIndex = startIdx, shuffle = isShuffled) ?: return
        loadQueueItem(item, track, isRestoring = isRestoring)
    }

    fun playQueueEntry(entry: MusicQueueEntry) {
        if (entry.track.id == currentTrack?.id) return
        if (entry.origin == Origin.CONTEXT) {
            val contextTracks = queueEntries
                .filter { it.origin == Origin.CONTEXT }
                .map { it.track }
            val startList = if (contextTracks.any { it.id == entry.track.id }) contextTracks else listOf(entry.track)
            playTrack(entry.track, startList)
        } else {
            playTrack(entry.track)
        }
    }

    fun enqueueTrack(track: MusicTrack) {
        autoplayHost.ensureTracksPresentSynchronously(listOf(track))
        autoplayHost.queue.addToQueue(autoplayHost.trackForMusicTrack(track))
        syncEngineDiagnostics()
        refreshQueueState()
        prefetchNextAudioUrl()
    }

    fun playNextTrack(track: MusicTrack) {
        autoplayHost.ensureTracksPresentSynchronously(listOf(track))
        autoplayHost.queue.playNext(autoplayHost.trackForMusicTrack(track))
        syncEngineDiagnostics()
        refreshQueueState()
        prefetchNextAudioUrl()
    }

    fun clearUserQueue() {
        autoplayHost.queue.clearQueue()
        refreshQueueState()
        prefetchNextAudioUrl()
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        autoplayEnabledState = enabled
        prefs?.setSettingBoolean("music_autoplay_enabled", enabled)
        autoplayHost.queue.autoplayEnabled = enabled
        if (!enabled) {
            autoNextJob?.cancel()
            autoNextJob = null
        }
        refreshQueueState()
        if (enabled) currentTrack?.let { ensureAutoNextQueueDepth(it) }
        prefetchNextAudioUrl()
    }

    fun playShuffled(list: List<MusicTrack>) {
        if (list.isEmpty()) return
        isShuffled = true
        val start = list.random()
        playTrack(start, list)
    }

    fun toggleShuffle() {
        // Shuffle is always enabled in AVOPLAY; this remains idempotent for old UI callbacks.
        isShuffled = true
        autoplayHost.queue.enableShuffle(true)
        refreshQueueState()
        prefetchNextAudioUrl()
        persistPlaybackSnapshot()
    }

    fun toggleRepeat() {
        repeatMode = when (repeatMode) {
            "off" -> "all"
            "all" -> "one"
            else -> "off"
        }
        autoplayHost.queue.repeatMode = repeatModeFromString(repeatMode)
        refreshQueueState()
        prefetchNextAudioUrl()
        persistPlaybackSnapshot()
    }

    fun updateAudioQuality(q: String) {
        audioQuality = q
        preResolvedUrls.clear()
        persistPlaybackSnapshot()
    }

    fun startSongRadio(track: MusicTrack) {
        autoNextJob?.cancel()
        autoNextJob = null
        val sameTrack = currentTrack?.id == track.id
        if (!sameTrack) {
            finishTracking(EndReason.USER_PICKED_OTHER)
        }
        autoplayEnabledState = true
        prefs?.setSettingBoolean("music_autoplay_enabled", true)
        isShuffled = true
        autoplayHost.queue.enableShuffle(true)
        fadeInOnCurrentStart = false
        val item = autoplayHost.startSongRadio(track)
        if (sameTrack) {
            currentQueueOrigin = Origin.CONTEXT
            currentAutoplayReasons = listOf("Song Radio")
            syncEngineDiagnostics()
            refreshQueueState()
            ensureOnlineCatalogDepth(track)
            prefetchNextAudioUrl()
        } else {
            loadQueueItem(item, track, isRestoring = false)
        }
    }

    fun moveQueueEntryUp(trackId: String) {
        if (autoplayHost.queue.moveUpcomingUpById(trackId)) {
            refreshQueueState()
            prefetchNextAudioUrl()
            persistPlaybackSnapshot()
        }
    }

    fun removeFromQueue(trackId: String) {
        if (trackId == currentTrack?.id) return
        autoplayHost.queue.removeUpcomingById(trackId)
        refreshQueueState()
        prefetchNextAudioUrl()
        persistPlaybackSnapshot()
    }

    fun togglePlayPause() {
        val mc = mediaController ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            mc.volume = 1f
            fadeInOnCurrentStart = false
            mc.play()
        }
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
        fadeInOnCurrentStart = false
        mc.volume = 1f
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
        // A manual skip with no next item must not detach the active track from the queue.
        if (autoplayHost.queue.lookahead(1).isEmpty() && repeatMode != "all") return
        consecutiveErrors = 0
        finishTracking(EndReason.USER_SKIP_NEXT)
        advanceQueue(naturalEnd = false, reasonOnEmpty = EndReason.USER_SKIP_NEXT)
    }

    fun playPrevious() {
        val cur = currentTrack ?: return
        val before = autoplayHost.queue.current
        val prevItem = autoplayHost.queue.previous(currentPosMs) ?: return
        if (prevItem === before || prevItem.track.id == cur.id) {
            seekTo(0L)
            mediaController?.play()
            return
        }
        finishTracking(EndReason.USER_PICKED_OTHER)
        val prevMusic = autoplayHost.resolveMusicTrack(prevItem.track)
        loadQueueItem(prevItem, prevMusic, isRestoring = false)
    }

    fun pauseForVideoPlayback() {
        if (mediaController?.isPlaying == true) {
            mediaController?.pause()
        }
    }

    fun release() {
        finishTracking(EndReason.USER_STOPPED)
        persistPlaybackSnapshot()
        autoplayHost.release()
        stopAudioVisualizer()
        progressJob?.cancel()
        resolveJob?.cancel()
        prefetchJob?.cancel()
        autoNextJob?.cancel()
        scope.coroutineContext[Job]?.cancel()
        MusicPlaybackService.onSkipNextRequested = null
        MusicPlaybackService.onSkipPreviousRequested = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    // ---------------------------------------------------------------- Internal Playback & Engine Sync

    private fun advanceQueue(naturalEnd: Boolean, @Suppress("UNUSED_PARAMETER") reasonOnEmpty: EndReason) {
        val nextItem = autoplayHost.queue.next(naturalEnd = naturalEnd)
        if (nextItem != null) {
            val nextMusic = autoplayHost.resolveMusicTrack(nextItem.track)
            loadQueueItem(nextItem, nextMusic, isRestoring = false)
            return
        }
        // Natural-end callers refill Auto Next before reaching this empty-queue fallback.
        isPlaying = false
        isBuffering = false
        refreshQueueState()
        errorMessage = null
    }

    /**
     * Expands the radio pool through independent catalogue searches instead of relying
     * on a single /radio response. Search phrases stay anchored to artist/genre/mood.
     */
    private suspend fun discoverRadioCandidates(
        seed: MusicTrack,
        excludedIds: Set<String>,
    ): List<MusicTrack> {
        val found = LinkedHashMap<String, MusicTrack>()
        val seedArtist = seed.artist.lowercase().filter { it.isLetterOrDigit() }
        val seedAlbum = seed.album.trim().lowercase()
        val seedGenre = seed.genre.trim().lowercase()
        val seedMood = seed.mood.trim().lowercase()

        fun addAll(tracks: List<MusicTrack>, queryContext: String = "") {
            val normalizedQuery = queryContext.lowercase().filter { it.isLetterOrDigit() }
            val queryHasArtist = seedArtist.length > 2 && normalizedQuery.contains(seedArtist)
            val queryHasGenre = seedGenre.length > 2 &&
                normalizedQuery.contains(seedGenre.filter { it.isLetterOrDigit() })
            for (candidate in tracks) {
                if (candidate.id.isBlank() || candidate.id == seed.id) continue
                if (candidate.id in excludedIds || candidate.id in dislikedTrackIds) continue
                if (found.containsKey(candidate.id)) continue

                val candidateArtist = candidate.artist.lowercase().filter { it.isLetterOrDigit() }
                val albumMatch = seedAlbum.isNotBlank() && candidate.album.trim().equals(seedAlbum, ignoreCase = true)
                val artistMatch = seedArtist.isNotBlank() && candidateArtist.isNotBlank() &&
                    (candidateArtist.contains(seedArtist) || seedArtist.contains(candidateArtist))
                val candidateGenre = candidate.genre.trim().lowercase()
                val genreMatch = seedGenre.isNotBlank() && candidateGenre.isNotBlank() &&
                    (seedGenre == candidateGenre ||
                        seedGenre.split(Regex("\\s+")).any { it.length > 2 && candidateGenre.contains(it) })
                val candidateMood = candidate.mood.trim().lowercase()
                val moodMatch = seedMood.isNotBlank() && candidateMood.isNotBlank() &&
                    (seedMood == candidateMood || candidateMood.contains(seedMood) || seedMood.contains(candidateMood))

                // Missing metadata may inherit relevance only from a search explicitly
                // built around this seed's artist or genre. A known different genre is rejected.
                val inferredFromQuery =
                    (candidateGenre.isBlank() && queryHasGenre) ||
                    (candidateArtist.isBlank() && queryHasArtist)
                val sameGenreAndMood = genreMatch &&
                    (seedMood.isBlank() || candidateMood.isBlank() || moodMatch)
                if (albumMatch || artistMatch || sameGenreAndMood || (seedGenre.isBlank() && moodMatch) || inferredFromQuery) {
                    found[candidate.id] = candidate
                }
            }
        }

        runCatching { repository.getMusicRadioRecommendations(seed, excludedIds.toList()) }
            .getOrNull()?.let { addAll(it, "${seed.artist} ${seed.genre} ${seed.mood}") }

        val artist = seed.artist.trim()
        val genre = seed.genre.trim()
        val mood = seed.mood.trim()
        val queries = listOf(
            listOf(seed.album, artist, "songs").filter { it.isNotBlank() }.joinToString(" "),
            listOf(artist, "songs").filter { it.isNotBlank() }.joinToString(" "),
            listOf(genre, mood, "music").filter { it.isNotBlank() }.joinToString(" "),
            listOf(genre, "songs").filter { it.isNotBlank() }.joinToString(" "),
            listOf(artist, genre).filter { it.isNotBlank() }.joinToString(" "),
            listOf(mood, genre, "music").filter { it.isNotBlank() }.joinToString(" ")
        ).filter { it.isNotBlank() }.distinct()

        for (query in queries) {
            if (found.size >= 100) break
            val results = runCatching { repository.searchMusic(query) }.getOrDefault(emptyList())
            addAll(results, query)
        }
        return found.values.take(120)
    }

    private suspend fun discoverAutoNextCandidates(seed: MusicTrack, excludedIds: Set<String>): List<MusicTrack> {
        val discovered = discoverRadioCandidates(seed, excludedIds)
        val albumKey = seed.album.trim().lowercase()
        val artistKey = seed.artist.lowercase().filter { it.isLetterOrDigit() }
        val seedGenre = seed.genre.trim().lowercase()
        val seedMood = seed.mood.trim().lowercase()
        val albumTracks = ArrayList<MusicTrack>()
        val artistTracks = ArrayList<MusicTrack>()
        val relatedTracks = ArrayList<MusicTrack>()
        for (candidate in discovered) {
            val isAlbum = albumKey.isNotBlank() && candidate.album.trim().equals(albumKey, ignoreCase = true)
            val candidateArtist = candidate.artist.lowercase().filter { it.isLetterOrDigit() }
            val isArtist = artistKey.isNotBlank() && candidateArtist.isNotBlank() &&
                (candidateArtist.contains(artistKey) || artistKey.contains(candidateArtist))
            val genreMatch = seedGenre.isNotBlank() && candidate.genre.isNotBlank() &&
                (candidate.genre.equals(seedGenre, ignoreCase = true) ||
                    seedGenre.split(Regex("\\s+")).any { it.length > 2 && candidate.genre.contains(it, ignoreCase = true) })
            val moodMatch = seedMood.isBlank() || candidate.mood.isBlank() ||
                candidate.mood.contains(seedMood, ignoreCase = true) || seedMood.contains(candidate.mood, ignoreCase = true)
            when {
                isAlbum -> albumTracks.add(candidate)
                isArtist -> artistTracks.add(candidate)
                (genreMatch || seedGenre.isBlank()) && moodMatch -> relatedTracks.add(candidate)
            }
        }
        return (albumTracks.shuffled() + artistTracks.shuffled() + relatedTracks.shuffled()).distinctBy { it.id }
    }

    private fun ensureAutoNextQueueDepth(seed: MusicTrack, force: Boolean = false) {
        if (!autoplayEnabled || autoplayHost.queue.isSongRadioActive) return
        if (autoNextJob?.isActive == true) return
        if (!force && autoplayHost.queue.lookahead(25).size > 3) return
        if (autoplayHost.queue.autoNextPreview().size >= 8) return
        autoNextJob = scope.launch {
            val excluded = (queue.map { it.id } + recentTracks.take(20).map { it.id } + dislikedTrackIds).distinct().toSet()
            val candidates = runCatching { discoverAutoNextCandidates(seed, excluded) }.getOrDefault(emptyList())
            if (currentTrack?.id != seed.id || !autoplayEnabled) return@launch
            val batch = candidates.take(24)
            if (batch.isNotEmpty()) {
                autoplayHost.ensureTracksPresentSynchronously(batch)
                autoplayHost.queue.addAutoNext(batch.map { autoplayHost.trackForMusicTrack(it) })
                syncEngineDiagnostics()
            }
            refreshQueueState()
            prefetchNextAudioUrl()
        }
    }

    private fun ensureOnlineCatalogDepth(seed: MusicTrack) {
        if (!autoplayEnabled) return
        val previewCount = autoplayHost.queue.autoplayPreview().size
        if (autoplayHost.catalog.size >= 80 && previewCount >= 4) return
        if (lastRadioSeedId == seed.id && autoplayHost.catalog.size >= 40) return
        lastRadioSeedId = seed.id

        scope.launch {
            val excluded = (queue.map { it.id } + recentTracks.take(15).map { it.id } + dislikedTrackIds).distinct()
            val recommendations = discoverRadioCandidates(seed, excluded.toSet())
            if (recommendations.isNotEmpty()) {
                autoplayHost.ingestTracks(recommendations) {
                    syncEngineDiagnostics()
                    refreshQueueState()
                    prefetchNextAudioUrl()
                }
            }
        }
    }

    private fun applyResolvedDuration(trackId: String?, resolvedDurationMs: Long) {
        if (trackId.isNullOrBlank() || resolvedDurationMs <= 0L || resolvedDurationMs == C.TIME_UNSET) return
        if (currentTrack?.id == trackId) {
            durationMs = resolvedDurationMs
            trackingDurationMs = resolvedDurationMs
        }
        val sec = ((resolvedDurationMs + 500L) / 1000L).toInt().coerceAtLeast(1)
        val formatted = "%d:%02d".format(sec / 60, sec % 60)

        fun patchTrack(t: MusicTrack): MusicTrack {
            if (t.id != trackId) return t
            if (t.durationSec > 0 && t.durationFormatted.isNotBlank() && t.durationFormatted != "0:00" &&
                kotlin.math.abs(t.durationSec - sec) <= 2
            ) return t
            return t.copy(durationSec = sec, durationFormatted = formatted)
        }

        currentTrack?.let { cur ->
            val patched = patchTrack(cur)
            if (patched != cur) {
                currentTrack = patched
                autoplayHost.ensureTracksPresentSynchronously(listOf(patched))
            }
        }
        if (queueEntries.any { it.track.id == trackId }) {
            queueEntries = queueEntries.map { entry ->
                if (entry.track.id == trackId) entry.copy(track = patchTrack(entry.track)) else entry
            }
            queue = queueEntries.map { it.track }.distinctBy { it.id }
        }
        if (recentTracks.any { it.id == trackId }) {
            recentTracks = recentTracks.map(::patchTrack)
        }
    }

    private fun loadQueueItem(item: QueueItem, track: MusicTrack, isRestoring: Boolean) {
        currentTrack = track
        naturalEndHandledTrackId = null
        currentQueueOrigin = item.origin
        currentAutoplayReasons = item.pick?.reasons.orEmpty()
        errorMessage = null
        lyricsData = null
        lyricsSyncOffsetMs = 0L
        lyricsLoading = true
        isBuffering = true
        currentPosMs = 0L
        durationMs = (track.durationSec.toLong() * 1000L).coerceAtLeast(0L)
        retryCountsByTrackId.remove(track.id)

        refreshQueueState()
        syncEngineDiagnostics()
        persistPlaybackSnapshot()

        recentTracks = if (prefs != null) {
            prefs.addRecentMusicTrack(track)
        } else {
            (listOf(track) + recentTracks.filterNot { it.id == track.id }).take(25)
        }

        beginTracking(track, item.origin == Origin.AUTOPLAY)
        if (!fadeInOnCurrentStart) {
            mediaController?.volume = 1f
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

            val cachedStream = preResolvedUrls.remove(track.id)
            val resolvedStream = cachedStream ?: if (
                track.audioUrl.startsWith("content://", ignoreCase = true) ||
                track.audioUrl.startsWith("file://", ignoreCase = true)
            ) {
                ResolvedMusicStream(url = track.audioUrl, durationSec = track.durationSec)
            } else {
                repository.resolveMusicStream(track, audioQuality = audioQuality)
            }

            if (currentTrack?.id != track.id) return@launch

            if (resolvedStream == null || resolvedStream.url.isBlank()) {
                isBuffering = false
                handleStreamFailure(track)
                lyrJob.join()
                return@launch
            }

            consecutiveErrors = 0
            if (resolvedStream.durationSec > 0) {
                applyResolvedDuration(track.id, resolvedStream.durationSec.toLong() * 1000L)
            }

            MusicPlaybackService.registerStreamHeaders(resolvedStream.url, resolvedStream.headers)
            val mediaItem = buildMediaItem(track, resolvedStream)
            val mc = mediaController
            if (mc != null) {
                mc.setMediaItem(mediaItem)
                val restorePosition = if (isRestoring && pendingRestoreTrackId == track.id) pendingRestorePositionMs else null
                if (restorePosition != null && restorePosition > 0L) mc.seekTo(restorePosition)
                mc.prepare()
                if (isRestoring) {
                    // A restored session is always paused, even if its saved position is 0.
                    if (pendingRestoreWasPlaying) mc.play() else mc.pause()
                    pendingRestorePositionMs = null
                    pendingRestoreTrackId = null
                } else {
                    mc.play()
                }
                currentPosMs = restorePosition ?: 0L
            } else {
                pendingMediaItem = mediaItem
                // Restore operations are metadata/position restoration, never an auto-play request.
                pendingMediaItemShouldPlay = !isRestoring || pendingRestoreWasPlaying
            }

            if (autoplayHost.queue.isSongRadioActive) {
                ensureOnlineCatalogDepth(track)
            } else {
                ensureAutoNextQueueDepth(track)
            }
            prefetchNextAudioUrl()
            lyrJob.join()
        }
    }

    private fun buildMediaItem(track: MusicTrack, stream: ResolvedMusicStream): MediaItem {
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

        val cleanMime = stream.mimeType?.substringBefore(';')?.trim()
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(stream.url)
            .apply {
                if (cleanMime != null && (
                        cleanMime.startsWith("audio/", ignoreCase = true) ||
                            cleanMime.equals("application/x-mpegURL", ignoreCase = true)
                        )
                ) {
                    setMimeType(cleanMime)
                }
            }
            .setMediaMetadata(metadata)
            .build()
    }

    private fun refreshCurrentStream(track: MusicTrack) {
        val controller = mediaController ?: run {
            isBuffering = false
            return
        }
        scope.launch {
            val refreshed = runCatching {
                repository.resolveMusicStream(track, audioQuality = audioQuality, forceRefresh = true)
            }.getOrNull()

            if (currentTrack?.id != track.id) return@launch
            if (refreshed == null || refreshed.url.isBlank()) {
                handleStreamFailure(track)
                return@launch
            }

            if (refreshed.durationSec > 0) {
                applyResolvedDuration(track.id, refreshed.durationSec.toLong() * 1000L)
            }
            errorMessage = null
            isBuffering = true
            MusicPlaybackService.registerStreamHeaders(refreshed.url, refreshed.headers)
            controller.volume = 1f
            controller.setMediaItem(buildMediaItem(track, refreshed))
            controller.prepare()
            controller.play()
            consecutiveErrors = 0
        }
    }

    private fun handleStreamFailure(track: MusicTrack) {
        if (currentTrack?.id != track.id) return
        isBuffering = false
        finishTracking(EndReason.ERROR)
        consecutiveErrors++
        if (consecutiveErrors < 5) {
            errorMessage = "Audio unavailable for ${track.title}. Trying another source…"
            scope.launch {
                delay(500L)
                if (currentTrack?.id == track.id) {
                    advanceQueue(naturalEnd = false, reasonOnEmpty = EndReason.ERROR)
                }
            }
        } else {
            errorMessage = "Unable to play this track. Check your connection or try again."
        }
    }

    fun retryCurrentTrack() {
        val track = currentTrack ?: return
        retryCountsByTrackId.remove(track.id)
        errorMessage = "Refreshing audio stream…"
        isBuffering = true
        refreshCurrentStream(track)
    }

    private fun prefetchNextAudioUrl() {
        val nextItem = autoplayHost.queue.lookahead(1).firstOrNull() ?: return
        val nextTrack = autoplayHost.resolveMusicTrack(nextItem.track)
        if (nextTrack.id == currentTrack?.id) return
        if (preResolvedUrls.containsKey(nextTrack.id)) return
        if (nextTrack.audioUrl.startsWith("content://", ignoreCase = true) ||
            nextTrack.audioUrl.startsWith("file://", ignoreCase = true)
        ) {
            preResolvedUrls[nextTrack.id] = ResolvedMusicStream(
                url = nextTrack.audioUrl,
                durationSec = nextTrack.durationSec
            )
            return
        }
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            delay(400L)
            val resolved = runCatching {
                repository.resolveMusicStream(nextTrack, audioQuality = audioQuality)
            }.getOrNull()
            if (resolved != null && resolved.url.isNotBlank()) {
                if (preResolvedUrls.size > 16) preResolvedUrls.clear()
                preResolvedUrls[nextTrack.id] = resolved
            }
        }
    }

    private fun refreshQueueState() {
        val curItem = autoplayHost.queue.current
        val curMusic = curItem?.let { autoplayHost.resolveMusicTrack(it.track) } ?: currentTrack
        val lookaheadItems = autoplayHost.queue.lookahead(25)

        val entries = ArrayList<MusicQueueEntry>(1 + lookaheadItems.size)
        if (curMusic != null) {
            val curOrigin = curItem?.origin ?: currentQueueOrigin
            val curReasons = curItem?.pick?.reasons ?: currentAutoplayReasons
            entries.add(MusicQueueEntry(curMusic, curOrigin, curReasons, isCurrent = true))
        }
        for (item in lookaheadItems) {
            val music = autoplayHost.resolveMusicTrack(item.track)
            entries.add(MusicQueueEntry(music, item.origin, item.pick?.reasons.orEmpty(), isCurrent = false))
        }
        queueEntries = entries
        queue = entries.map { it.track }.distinctBy { it.id }
    }

    private fun syncEngineDiagnostics() {
        dislikedTrackIds = autoplayHost.engine.bannedIds()
        catalogTrackCount = autoplayHost.catalog.size
        engineObservations = autoplayHost.engine.keepModelObservations()
    }

    private fun updateCrossfadeVolume(mc: MediaController) {
        val cfMs = crossfadeSeconds * 1000L
        if (cfMs <= 0L || repeatMode == "one" || !mc.isPlaying) {
            if (!fadeInOnCurrentStart) mc.volume = 1f
            return
        }
        val pos = mc.currentPosition.coerceAtLeast(0L)
        val rawDur = mc.duration
        val dur = if (rawDur != C.TIME_UNSET && rawDur > 0L) rawDur else durationMs
        val fadeInMs = (cfMs * 0.65f).toLong().coerceAtLeast(800L)
        if (fadeInOnCurrentStart && pos < fadeInMs) {
            val frac = (pos.toFloat() / fadeInMs).coerceIn(0f, 1f)
            mc.volume = (0.28f + 0.72f * frac).coerceIn(0.28f, 1f)
            return
        }
        fadeInOnCurrentStart = false
        val hasNext = autoplayEnabled || queueEntries.size > 1
        if (hasNext && dur > cfMs + 4_000L) {
            val remaining = dur - pos
            if (remaining in 1L..cfMs) {
                val frac = (remaining.toFloat() / cfMs).coerceIn(0f, 1f)
                mc.volume = (0.18f + 0.82f * frac).coerceIn(0.18f, 1f)
                return
            }
        }
        mc.volume = 1f
    }

    private fun beginTracking(track: MusicTrack, wasAutoplay: Boolean) {
        trackingId = track.id
        trackingWasAutoplay = wasAutoplay
        trackingDurationMs = if (track.durationSec > 0) {
            track.durationSec.toLong() * 1000L
        } else {
            durationMs.coerceAtLeast(200_000L)
        }
        listenedMs = 0L
        playingSince = if (mediaController?.isPlaying == true) SystemClock.elapsedRealtime() else -1L
    }

    private fun finishTracking(reason: EndReason) {
        val id = trackingId ?: return
        val now = SystemClock.elapsedRealtime()
        if (playingSince >= 0L) {
            listenedMs += now - playingSince
            playingSince = -1L
        }
        val effectiveDuration = if (durationMs > 0L) durationMs else trackingDurationMs
        val event = PlaybackEvent(
            trackId = id,
            listenedMs = listenedMs,
            durationMs = effectiveDuration,
            reason = reason,
            timestampMs = System.currentTimeMillis(),
            wasAutoplay = trackingWasAutoplay,
            excludedFromTaste = isExcludedFromTaste(id),
        )
        trackingId = null
        trackingWasAutoplay = false
        listenedMs = 0L
        autoplayHost.recordPlaybackEvent(event)
        syncEngineDiagnostics()
        refreshInsights()
    }

    private fun repeatModeFromString(raw: String): RepeatMode = when (raw) {
        "all" -> RepeatMode.ALL
        "one" -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }
}
