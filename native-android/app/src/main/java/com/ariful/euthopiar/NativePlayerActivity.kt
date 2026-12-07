package com.ariful.euthopiar

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class NativePlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var loadingIndicator: ProgressBar
    private lateinit var topBar: FrameLayout
    private lateinit var titleView: TextView
    private lateinit var errorOverlay: FrameLayout
    private lateinit var errorText: TextView

    private var streamUrl: String = ""
    private var streamTitle: String = "AVOPLAY Player"
    private var isLive: Boolean = false
    private var fallbackUrls: List<String> = emptyList()
    private var currentFallbackIdx: Int = -1
    private val customHeaders: MutableMap<String, String> = mutableMapOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        streamUrl = intent.getStringExtra("EXTRA_URL") ?: intent.dataString.orEmpty()
        streamTitle = intent.getStringExtra("EXTRA_TITLE") ?: "AVOPLAY Player"
        isLive = intent.getBooleanExtra("EXTRA_IS_LIVE", false)
        fallbackUrls = intent.getStringArrayListExtra("EXTRA_FALLBACK_URLS")?.filter { it.isNotBlank() } ?: emptyList()

        intent.getBundleExtra("EXTRA_HEADERS")?.let { bundle ->
            for (key in bundle.keySet()) {
                bundle.getString(key)?.let { customHeaders[key] = it }
            }
        }

        buildLayout()
        initPlayer()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
            }
        })
    }

    private fun buildLayout() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        playerView = PlayerView(this).apply {
            useController = true
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(playerView)

        loadingIndicator = ProgressBar(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            visibility = View.VISIBLE
        }
        root.addView(loadingIndicator)

        topBar = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(32, 48, 32, 16)
        }

        val backBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_revert)
            setColorFilter(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
            layoutParams = FrameLayout.LayoutParams(96, 96, Gravity.START or Gravity.CENTER_VERTICAL)
        }
        topBar.addView(backBtn)

        titleView = TextView(this).apply {
            text = streamTitle
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        topBar.addView(titleView)
        root.addView(topBar)

        playerView.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { visibility ->
                topBar.visibility = visibility
            }
        )

        errorOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#E607090E"))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val errorContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        errorText = TextView(this).apply {
            setTextColor(Color.parseColor("#FFB4AB"))
            textSize = 14f
            text = "Playback Error"
            setPadding(0, 0, 0, 32)
        }
        errorContent.addView(errorText)

        val retryBtn = Button(this).apply {
            text = "Retry"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#E50914"))
            setOnClickListener {
                errorOverlay.visibility = View.GONE
                loadingIndicator.visibility = View.VISIBLE
                currentFallbackIdx = -1
                player?.setMediaItem(buildMediaItem(streamUrl))
                player?.prepare()
                player?.play()
            }
        }
        errorContent.addView(retryBtn)
        errorOverlay.addView(errorContent)
        root.addView(errorOverlay)

        setContentView(root)
    }

    private fun buildMediaItem(url: String): MediaItem {
        val uri = Uri.parse(url)
        val decodedInnerUrl = try {
            Uri.decode(uri.getQueryParameter("url").orEmpty())
        } catch (_: Exception) {
            ""
        }
        val probe = "$url $decodedInnerUrl"

        val builder = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(url)

        when {
            probe.contains(".m3u8", ignoreCase = true) -> {
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            probe.contains(".mpd", ignoreCase = true) -> {
                builder.setMimeType(MimeTypes.APPLICATION_MPD)
            }
        }

        if (isLive) {
            builder.setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(2_500L)
                    .build()
            )
        }
        return builder.build()
    }

    private fun initPlayer() {
        if (streamUrl.isBlank()) {
            errorText.text = "No stream URL provided"
            errorOverlay.visibility = View.VISIBLE
            loadingIndicator.visibility = View.GONE
            return
        }

        val httpSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .setUserAgent("AVOPLAY-Android/1.1 (Linux; Android)")

        if (customHeaders.isNotEmpty()) {
            httpSourceFactory.setDefaultRequestProperties(customHeaders)
        }

        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_200, 2_500)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpSourceFactory))
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        player = exo
        playerView.player = exo
        exo.setMediaItem(buildMediaItem(streamUrl))

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> {
                        loadingIndicator.visibility = View.VISIBLE
                        errorOverlay.visibility = View.GONE
                    }
                    Player.STATE_READY -> {
                        loadingIndicator.visibility = View.GONE
                        errorOverlay.visibility = View.GONE
                    }
                    Player.STATE_ENDED -> {
                        loadingIndicator.visibility = View.GONE
                    }
                    Player.STATE_IDLE -> {}
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val nextIdx = currentFallbackIdx + 1
                if (nextIdx < fallbackUrls.size) {
                    currentFallbackIdx = nextIdx
                    val nextUrl = fallbackUrls[nextIdx]
                    errorOverlay.visibility = View.GONE
                    loadingIndicator.visibility = View.VISIBLE
                    exo.setMediaItem(buildMediaItem(nextUrl))
                    exo.prepare()
                    exo.playWhenReady = true
                    return
                }
                loadingIndicator.visibility = View.GONE
                errorText.text = error.message ?: "Unable to stream source (${error.errorCodeName})"
                errorOverlay.visibility = View.VISIBLE
            }
        })

        exo.prepare()
        exo.playWhenReady = true
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && player?.isPlaying == true) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            } catch (_: Exception) {}
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        topBar.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        playerView.useController = !isInPictureInPictureMode
    }

    override fun onResume() {
        super.onResume()
        player?.playWhenReady = true
    }

    override fun onPause() {
        super.onPause()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) {
            // Keep playing in PiP
        } else {
            player?.pause()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }
}
