package com.ariful.euthopiar

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {

    companion object {
        @Volatile
        var audioSessionId: Int = 0

        @Volatile
        var streamHeaders: Map<String, String> = emptyMap()

        @Volatile
        var onSkipNextRequested: (() -> Unit)? = null

        @Volatile
        var onSkipPreviousRequested: (() -> Unit)? = null
    }

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val dynamicCallFactory = okhttp3.Call.Factory { req ->
            val headersCopy = PlayerPlaybackNetworking.sanitizeOutboundHeaders(HashMap(streamHeaders))
            val builder = req.newBuilder()
            headersCopy.forEach { (k, v) ->
                if (req.header(k).isNullOrBlank()) {
                    builder.header(k, v)
                }
            }
            PlayerPlaybackNetworking.playbackHttpClient.newCall(builder.build())
        }
        val dynamicHttpFactory = OkHttpDataSource.Factory(dynamicCallFactory)

        val mediaSourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(this, dynamicHttpFactory)
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                12_000, // minBufferMs
                35_000, // maxBufferMs
                450,    // bufferForPlaybackMs (fast start instead of 2500ms default)
                1_200   // bufferForPlaybackAfterRebufferMs (instead of 5000ms default)
            )
            .setBackBuffer(10_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = NextRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Music player is strictly audio-only (even when playing YouTube video muxed fallbacks).
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()

        audioSessionId = exoPlayer.audioSessionId
        com.ariful.euthopiar.audio.AudioFxManager.attach(this, audioSessionId)
        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(newSessionId: Int) {
                if (newSessionId > 0) {
                    audioSessionId = newSessionId
                    com.ariful.euthopiar.audio.AudioFxManager.attach(this@MusicPlaybackService, newSessionId)
                }
            }
        })

        val forwardingPlayer = object : ForwardingPlayer(exoPlayer) {
            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    COMMAND_SEEK_TO_NEXT,
                    COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    COMMAND_SEEK_TO_PREVIOUS,
                    COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .addAll(
                        COMMAND_SEEK_TO_NEXT,
                        COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        COMMAND_SEEK_TO_PREVIOUS,
                        COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                    )
                    .build()
            }

            override fun seekToNext() {
                onSkipNextRequested?.invoke() ?: super.seekToNext()
            }

            override fun seekToNextMediaItem() {
                onSkipNextRequested?.invoke() ?: super.seekToNextMediaItem()
            }

            override fun seekToPrevious() {
                onSkipPreviousRequested?.invoke() ?: super.seekToPrevious()
            }

            override fun seekToPreviousMediaItem() {
                onSkipPreviousRequested?.invoke() ?: super.seekToPreviousMediaItem()
            }
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        mediaSession?.player?.let { player ->
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
        }
        stopSelf()
    }

    override fun onDestroy() {
        com.ariful.euthopiar.audio.AudioFxManager.detachIfSession(audioSessionId)
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
