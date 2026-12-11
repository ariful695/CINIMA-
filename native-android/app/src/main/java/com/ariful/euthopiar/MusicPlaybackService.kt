package com.ariful.euthopiar

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {

    companion object {
        @Volatile
        var audioSessionId: Int = 0

        @Volatile
        var onSkipNextRequested: (() -> Unit)? = null

        @Volatile
        var onSkipPreviousRequested: (() -> Unit)? = null

        private const val DEFAULT_BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

        private val streamHeadersByUri = ConcurrentHashMap<String, Map<String, String>>()

        fun registerStreamHeaders(uri: String, headers: Map<String, String>) {
            val cleanUri = uri.trim()
            if (cleanUri.isBlank()) return
            if (headers.isEmpty()) {
                streamHeadersByUri.remove(cleanUri)
                return
            }
            if (streamHeadersByUri.size > 64) {
                streamHeadersByUri.clear()
            }
            streamHeadersByUri[cleanUri] = headers.toMap()
        }
    }

    private var mediaSession: MediaSession? = null

    private fun buildDynamicHttpDataSourceFactory(): DataSource.Factory {
        val defaultHttpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(DEFAULT_BROWSER_UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(20_000)
            .setDefaultRequestProperties(
                mapOf(
                    "Accept" to "*/*",
                    "Accept-Language" to "en-US,en;q=0.9"
                )
            )

        return DataSource.Factory {
            object : DataSource {
                private var delegate: DefaultHttpDataSource? = null
                private val listeners = ArrayList<TransferListener>()

                override fun addTransferListener(transferListener: TransferListener) {
                    listeners.add(transferListener)
                    delegate?.addTransferListener(transferListener)
                }

                override fun open(dataSpec: DataSpec): Long {
                    val uriKey = dataSpec.uri.toString()
                    val customHeaders = streamHeadersByUri[uriKey]
                    val httpSource = if (!customHeaders.isNullOrEmpty()) {
                        val ua = customHeaders["User-Agent"] ?: DEFAULT_BROWSER_UA
                        val extraHeaders = customHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
                        DefaultHttpDataSource.Factory()
                            .setUserAgent(ua)
                            .setAllowCrossProtocolRedirects(true)
                            .setConnectTimeoutMs(12_000)
                            .setReadTimeoutMs(20_000)
                            .setDefaultRequestProperties(
                                mapOf("Accept" to "*/*", "Accept-Language" to "en-US,en;q=0.9") + extraHeaders
                            )
                            .createDataSource()
                    } else {
                        defaultHttpFactory.createDataSource()
                    }
                    listeners.forEach { httpSource.addTransferListener(it) }
                    delegate = httpSource
                    return httpSource.open(dataSpec)
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    return delegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
                }

                override fun getUri(): Uri? = delegate?.uri

                override fun getResponseHeaders(): Map<String, List<String>> =
                    delegate?.responseHeaders ?: emptyMap()

                override fun close() {
                    try {
                        delegate?.close()
                    } finally {
                        delegate = null
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Force audio-only track selection so fallback YouTube video/HLS containers never decode video frames.
        val trackSelector = DefaultTrackSelector(this).apply {
            setParameters(
                buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
            )
        }

        val dataSourceFactory = DefaultDataSource.Factory(this, buildDynamicHttpDataSourceFactory())

        val exoPlayer = ExoPlayer.Builder(this)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        audioSessionId = exoPlayer.audioSessionId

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
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
