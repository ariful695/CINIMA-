package com.ariful.euthopiar.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MusicTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MusicPlayerController(
    context: Context,
    private val repository: AvoRepository,
    private val prefs: AppPreferences? = null
) {
    private val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()
    private val scope = CoroutineScope(Dispatchers.Main)
    private var progressJob: Job? = null
    private var resolveJob: Job? = null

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
    var lyrics by mutableStateOf<String?>(null)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = player.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED) {
                    if (repeatMode == "one") {
                        player.seekTo(0L)
                        player.play()
                    } else {
                        playNext()
                    }
                }
            }
        })

        progressJob = scope.launch {
            while (true) {
                if (player.isPlaying) {
                    currentPosMs = player.currentPosition.coerceAtLeast(0L)
                    if (player.duration > 0) durationMs = player.duration
                }
                delay(400L)
            }
        }
    }

    fun playTrack(track: MusicTrack, contextQueue: List<MusicTrack> = emptyList()) {
        if (contextQueue.isNotEmpty()) {
            queue = contextQueue
        } else if (queue.none { it.id == track.id }) {
            queue = listOf(track) + queue
        }
        currentTrack = track
        errorMessage = null
        lyrics = null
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
                lyrics = repository.getMusicLyrics(track)
            }
            val audioUrl = repository.resolveMusicAudioUrl(track)
            if (audioUrl.isNullOrBlank()) {
                isBuffering = false
                errorMessage = "Audio stream unavailable for this track."
                return@launch
            }
            player.setMediaItem(MediaItem.fromUri(audioUrl))
            player.prepare()
            player.play()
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
    }

    fun toggleRepeat() {
        repeatMode = when (repeatMode) {
            "off" -> "all"
            "all" -> "one"
            else -> "off"
        }
    }

    fun updateAudioQuality(q: String) {
        audioQuality = q
    }

    fun removeFromQueue(trackId: String) {
        queue = queue.filterNot { it.id == trackId }
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
        currentPosMs = positionMs
    }

    fun playNext() {
        val cur = currentTrack ?: return
        if (queue.isEmpty()) return
        if (isShuffled && queue.size > 1) {
            val candidates = queue.filter { it.id != cur.id }
            playTrack(candidates.random(), queue)
            return
        }
        val idx = queue.indexOfFirst { it.id == cur.id }
        val nextIdx = if (idx >= 0 && idx + 1 < queue.size) {
            idx + 1
        } else if (repeatMode == "all" || queue.size == 1) {
            0
        } else {
            0
        }
        playTrack(queue[nextIdx], queue)
    }

    fun playPrevious() {
        if (currentPosMs > 3500L) {
            seekTo(0L)
            return
        }
        val cur = currentTrack ?: return
        if (queue.isEmpty()) return
        val idx = queue.indexOfFirst { it.id == cur.id }
        val prevIdx = if (idx > 0) idx - 1 else queue.lastIndex
        playTrack(queue[prevIdx], queue)
    }

    fun pauseForVideoPlayback() {
        if (player.isPlaying) player.pause()
    }

    fun release() {
        progressJob?.cancel()
        resolveJob?.cancel()
        player.release()
    }
}
