package com.ariful.euthopiar

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.WatchProgressItem

@OptIn(UnstableApi::class)
class NativePlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var loadingIndicator: ProgressBar
    private lateinit var topBar: FrameLayout
    private lateinit var titleView: TextView
    private lateinit var speedBtn: TextView
    private lateinit var aspectBtn: TextView
    private lateinit var errorOverlay: FrameLayout
    private lateinit var errorText: TextView

    private lateinit var prefs: AppPreferences

    private var streamUrl: String = ""
    private var streamTitle: String = "AVOPLAY Player"
    private var isLive: Boolean = false
    private var fallbackUrls: List<String> = emptyList()
    private var currentFallbackIdx: Int = -1
    private val customHeaders: MutableMap<String, String> = mutableMapOf()
    private var subtitleConfigs: List<MediaItem.SubtitleConfiguration> = emptyList()
    private var startPosMs: Long = 0L

    // Progress metadata for Continue Watching
    private var mediaId: Int = 0
    private var mediaTypeRaw: String = "movie"
    private var mediaTitle: String = ""
    private var posterPath: String? = null
    private var backdropPath: String? = null
    private var seasonNumber: Int = 0
    private var episodeNumber: Int = 0
    private var episodeTitle: String? = null

    private val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)
    private var speedIdx = 0

    private val resizeModes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "FIT",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "FILL",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "ZOOM"
    )
    private var resizeIdx = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = AppPreferences(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        streamUrl = intent.getStringExtra("EXTRA_URL") ?: intent.dataString.orEmpty()
        streamTitle = intent.getStringExtra("EXTRA_TITLE") ?: "AVOPLAY Player"
        isLive = intent.getBooleanExtra("EXTRA_IS_LIVE", false)
        startPosMs = intent.getLongExtra("EXTRA_START_POS_MS", 0L).coerceAtLeast(0L)
        fallbackUrls = intent.getStringArrayListExtra("EXTRA_FALLBACK_URLS")?.filter { it.isNotBlank() } ?: emptyList()

        mediaId = intent.getIntExtra("EXTRA_MEDIA_ID", 0)
        mediaTypeRaw = intent.getStringExtra("EXTRA_MEDIA_TYPE") ?: "movie"
        mediaTitle = intent.getStringExtra("EXTRA_MEDIA_TITLE") ?: streamTitle
        posterPath = intent.getStringExtra("EXTRA_POSTER_PATH")
        backdropPath = intent.getStringExtra("EXTRA_BACKDROP_PATH")
        seasonNumber = intent.getIntExtra("EXTRA_SEASON_NUM", 0)
        episodeNumber = intent.getIntExtra("EXTRA_EPISODE_NUM", 0)
        episodeTitle = intent.getStringExtra("EXTRA_EPISODE_TITLE")

        intent.getBundleExtra("EXTRA_HEADERS")?.let { bundle ->
            for (key in bundle.keySet()) {
                bundle.getString(key)?.let { customHeaders[key] = it }
            }
        }

        val subUrls = intent.getStringArrayListExtra("EXTRA_SUBTITLE_URLS") ?: emptyList()
        val subLabels = intent.getStringArrayListExtra("EXTRA_SUBTITLE_LABELS") ?: emptyList()
        val subLangs = intent.getStringArrayListExtra("EXTRA_SUBTITLE_LANGS") ?: emptyList()
        subtitleConfigs = subUrls.mapIndexedNotNull { idx, subUrl ->
            if (subUrl.isBlank()) return@mapIndexedNotNull null
            val mime = when {
                subUrl.contains(".srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
                subUrl.contains(".ass", ignoreCase = true) || subUrl.contains(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.TEXT_VTT
            }
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                .setMimeType(mime)
                .setLabel(subLabels.getOrNull(idx) ?: "Subtitle ${idx + 1}")
                .setLanguage(subLangs.getOrNull(idx) ?: "en")
                .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }

        buildLayout()
        initPlayer()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                saveCurrentProgress()
                finish()
            }
        })
    }

    private fun makePillBg(fillHex: String = "#990D1220"): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 36f
            setColor(Color.parseColor(fillHex))
            setStroke(2, Color.parseColor("#33FFFFFF"))
        }
    }

    private fun buildLayout() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        playerView = PlayerView(this).apply {
            useController = true
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowSubtitleButton(subtitleConfigs.isNotEmpty())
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
            setPadding(32, 40, 32, 16)
        }

        val backBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_revert)
            setColorFilter(Color.WHITE)
            background = makePillBg()
            setOnClickListener {
                saveCurrentProgress()
                finish()
            }
            layoutParams = FrameLayout.LayoutParams(92, 92, Gravity.START or Gravity.CENTER_VERTICAL)
        }
        topBar.addView(backBtn)

        titleView = TextView(this).apply {
            text = streamTitle
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            setPadding(120, 0, 230, 0)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        topBar.addView(titleView)

        val rightControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL
            )
        }

        speedBtn = TextView(this).apply {
            text = "1.0x"
            setTextColor(Color.WHITE)
            textSize = 12f
            background = makePillBg()
            setPadding(24, 12, 24, 12)
            visibility = if (isLive) View.GONE else View.VISIBLE
            setOnClickListener {
                speedIdx = (speedIdx + 1) % speeds.size
                val nextSpeed = speeds[speedIdx]
                player?.setPlaybackParameters(PlaybackParameters(nextSpeed))
                text = "${nextSpeed}x"
            }
        }
        rightControls.addView(speedBtn)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(16, 1)
        }
        rightControls.addView(spacer)

        aspectBtn = TextView(this).apply {
            text = "FIT"
            setTextColor(Color.WHITE)
            textSize = 12f
            background = makePillBg()
            setPadding(24, 12, 24, 12)
            setOnClickListener {
                resizeIdx = (resizeIdx + 1) % resizeModes.size
                val (mode, label) = resizeModes[resizeIdx]
                playerView.resizeMode = mode
                text = label
            }
        }
        rightControls.addView(aspectBtn)

        topBar.addView(rightControls)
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
            setPadding(32, 0, 32, 32)
        }
        errorContent.addView(errorText)

        val retryBtn = Button(this).apply {
            text = "Retry Stream"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#E50914"))
            setPadding(48, 16, 48, 16)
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

        if (subtitleConfigs.isNotEmpty() && !isLive) {
            builder.setSubtitleConfigurations(subtitleConfigs)
        }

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
            .setUserAgent("AVOPLAY-Android/1.2 (Linux; Android)")

        if (customHeaders.isNotEmpty()) {
            httpSourceFactory.setDefaultRequestProperties(customHeaders)
        }

        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val bufferMb = prefs.getPlayerBufferMb()
        val maxBufferMs = (bufferMb * 1_000).coerceIn(25_000, 100_000)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, maxBufferMs, 1_200, 2_500)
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
        if (startPosMs > 0L && !isLive) {
            exo.seekTo(startPosMs)
        }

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
                        saveCurrentProgress()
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

    private fun saveCurrentProgress() {
        if (isLive || mediaId <= 0) return
        val exo = player ?: return
        val posSec = (exo.currentPosition / 1000L).coerceAtLeast(0L)
        val durSec = (exo.duration / 1000L).coerceAtLeast(0L)
        if (posSec < 5L) return

        val mType = MediaType.from(mediaTypeRaw)
        val key = if (mType == MediaType.TV) {
            "tv:$mediaId:s${seasonNumber.coerceAtLeast(1)}e${episodeNumber.coerceAtLeast(1)}"
        } else {
            "movie:$mediaId"
        }

        prefs.upsertWatchProgress(
            WatchProgressItem(
                key = key,
                mediaId = mediaId,
                mediaType = mType,
                title = mediaTitle.ifBlank { streamTitle },
                posterPath = posterPath,
                backdropPath = backdropPath,
                seasonNumber = if (mType == MediaType.TV) seasonNumber.coerceAtLeast(1) else null,
                episodeNumber = if (mType == MediaType.TV) episodeNumber.coerceAtLeast(1) else null,
                episodeTitle = episodeTitle,
                currentTimeSec = posSec,
                durationSec = durSec,
                updatedAt = System.currentTimeMillis()
            )
        )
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
        saveCurrentProgress()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) {
            // Keep playing in PiP
        } else {
            player?.pause()
        }
    }

    override fun onDestroy() {
        saveCurrentProgress()
        super.onDestroy()
        player?.release()
        player = null
    }
}
