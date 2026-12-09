package com.ariful.euthopiar

import android.app.DownloadManager
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Environment
import android.os.Bundle
import android.util.Rational
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.media3.ui.CaptionStyleCompat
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
import androidx.media3.ui.TrackSelectionDialogBuilder
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.WatchProgressItem
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(UnstableApi::class)
class NativePlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private val connectivityManager by lazy {
        getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    private var networkCallbackRegistered = false
    private var networkWasUnavailable = false
    private var pendingNetworkRetry = false
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) networkWasUnavailable = true
            }
        }

        override fun onAvailable(network: Network) {
            runOnUiThread {
                if (isFinishing || isDestroyed || !networkWasUnavailable) return@runOnUiThread
                networkWasUnavailable = false
                uiHandler.removeCallbacks(networkRecoveryRunnable)
                uiHandler.postDelayed(networkRecoveryRunnable, 1_200L)
            }
        }
    }
    private val networkRecoveryRunnable = Runnable { recoverPlaybackAfterNetworkReturn() }
    private lateinit var playerView: PlayerView
    private lateinit var loadingIndicator: ProgressBar
    private lateinit var topBar: FrameLayout
    private lateinit var titleView: TextView
    private lateinit var speedBtn: TextView
    private lateinit var aspectBtn: TextView
    private lateinit var errorOverlay: FrameLayout
    private lateinit var errorText: TextView
    private lateinit var skipIntroButton: TextView
    private var skipIntroDismissed = false
    private val uiHandler = Handler(Looper.getMainLooper())
    private val skipIntroTicker = object : Runnable {
        override fun run() {
            if (::skipIntroButton.isInitialized) {
                val position = player?.currentPosition ?: 0L
                val isEpisode = !isLive && seasonNumber > 0 && episodeNumber > 0
                skipIntroButton.visibility = if (prefs.getSettingBoolean("auto_skip_intro", false) && isEpisode && !skipIntroDismissed && !isInPictureInPictureMode && position in 30_000L..180_000L) View.VISIBLE else View.GONE
            }
            if (!isFinishing && !isDestroyed) uiHandler.postDelayed(this, 1_000L)
        }
    }

    // P2P Swarm Prebuffer HUD
    private lateinit var prebufferOverlay: FrameLayout
    private lateinit var prebufferStatusText: TextView
    private lateinit var prebufferStatsText: TextView
    private lateinit var prebufferProgressBar: ProgressBar

    private lateinit var prefs: AppPreferences
    private val prebufferExecutor = Executors.newSingleThreadExecutor()
    private var prebufferCancelFlag: AtomicBoolean? = null
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    private var streamUrl: String = ""
    private var streamTitle: String = "AVOPLAY Player"
    private var streamFormatHint: String = ""
    private var fallbackFormatHints: List<String> = emptyList()
    private var isLive: Boolean = false
    private var fallbackUrls: List<String> = emptyList()
    private var currentFallbackIdx: Int = -1
    private var fallbackHeaderBundles: ArrayList<Bundle> = arrayListOf()
    private var httpSourceFactory: DefaultHttpDataSource.Factory? = null
    private val customHeaders: MutableMap<String, String> = mutableMapOf()
    private var subtitleConfigs: List<MediaItem.SubtitleConfiguration> = emptyList()
    private var startPosMs: Long = 0L
    private var activeServerStartedAt: Long = 0L
    private val streamHealthPrefs by lazy { getSharedPreferences("avoplay_stream_health", MODE_PRIVATE) }
    private val streamProbeExecutor = Executors.newFixedThreadPool(4)
    private var subtitleScale = 1.0f
    private var subtitleForeground = Color.WHITE
    private var subtitleBackground = Color.TRANSPARENT
    private var subtitleBottomPadding = 0.08f
    private val bufferingTimeout = Runnable {
        val active = player ?: return@Runnable
        if (!hasInternetConnection()) {
            networkWasUnavailable = true
            pendingNetworkRetry = true
            return@Runnable
        }
        if (active.playbackState == Player.STATE_BUFFERING && !isFinishing && !isDestroyed) {
            if (currentFallbackIdx + 1 < fallbackUrls.size) {
                advanceToNextFallbackOrError("This server did not start playback within 35 seconds")
            } else {
                showPlaybackError("Playback timed out. Check your connection or choose another server.")
            }
        }
    }

    private val progressTicker = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed) {
                saveCurrentProgress()
                uiHandler.postDelayed(this, 15_000L)
            }
        }
    }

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
        subtitleScale = (prefs.getSettingInt("subtitle_size", 18).coerceIn(12, 32) / 18f)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        streamUrl = intent.getStringExtra("EXTRA_URL") ?: intent.dataString.orEmpty()
        streamTitle = intent.getStringExtra("EXTRA_TITLE") ?: "AVOPLAY Player"
        streamFormatHint = intent.getStringExtra("EXTRA_FORMAT").orEmpty()
        fallbackFormatHints = intent.getStringArrayListExtra("EXTRA_FALLBACK_FORMATS") ?: emptyList()
        isLive = intent.getBooleanExtra("EXTRA_IS_LIVE", false)
        startPosMs = intent.getLongExtra("EXTRA_START_POS_MS", 0L).coerceAtLeast(0L)
        fallbackUrls = intent.getStringArrayListExtra("EXTRA_FALLBACK_URLS")?.filter { it.isNotBlank() }?.distinct() ?: emptyList()
        @Suppress("DEPRECATION")
        run {
            fallbackHeaderBundles = intent.getParcelableArrayListExtra<Bundle>("EXTRA_FALLBACK_HEADER_BUNDLES") ?: arrayListOf()
        }

        mediaId = intent.getIntExtra("EXTRA_MEDIA_ID", 0)
        mediaTypeRaw = intent.getStringExtra("EXTRA_MEDIA_TYPE") ?: "movie"
        mediaTitle = intent.getStringExtra("EXTRA_MEDIA_TITLE") ?: streamTitle
        posterPath = intent.getStringExtra("EXTRA_POSTER_PATH")
        backdropPath = intent.getStringExtra("EXTRA_BACKDROP_PATH")
        seasonNumber = intent.getIntExtra("EXTRA_SEASON_NUM", 0)
        episodeNumber = intent.getIntExtra("EXTRA_EPISODE_NUM", 0)
        episodeTitle = intent.getStringExtra("EXTRA_EPISODE_TITLE")

        // Restore the last saved position when the caller did not provide an explicit seek.
        if (startPosMs <= 0L && mediaId > 0 && !isLive) {
            val progressKey = if (MediaType.from(mediaTypeRaw) == MediaType.TV) {
                "tv:$mediaId:s${seasonNumber.coerceAtLeast(1)}e${episodeNumber.coerceAtLeast(1)}"
            } else {
                "movie:$mediaId"
            }
            startPosMs = prefs.getContinueWatching()
                .firstOrNull { it.key == progressKey }
                ?.currentTimeSec?.coerceAtLeast(0L)?.times(1000L) ?: 0L
        }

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

        // P2P Prebuffer Overlay
        prebufferOverlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#EA080B13"))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val prebufferCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 32f
                setColor(Color.parseColor("#FF141827"))
                setStroke(2, Color.parseColor("#558B5CF6"))
            }
            setPadding(44, 36, 44, 36)
            layoutParams = FrameLayout.LayoutParams(
                (resources.displayMetrics.widthPixels * 0.72f).toInt().coerceAtMost(960),
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        val prebufferBadge = TextView(this).apply {
            text = "P2P SWARM PREBUFFERING"
            setTextColor(Color.parseColor("#C4B5FD"))
            textSize = 11f
            setPadding(0, 0, 0, 12)
        }
        prebufferCard.addView(prebufferBadge)

        prebufferStatusText = TextView(this).apply {
            text = "Connecting to BitTorrent swarm & peers..."
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }
        prebufferCard.addView(prebufferStatusText)

        prebufferProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 8
            isIndeterminate = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                22
            ).apply {
                bottomMargin = 16
            }
        }
        prebufferCard.addView(prebufferProgressBar)

        prebufferStatsText = TextView(this).apply {
            text = "Peers: 0 · Seeds: 0 · Speed: 0 KB/s"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }
        prebufferCard.addView(prebufferStatsText)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val playNowBtn = Button(this).apply {
            text = "Play Now"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#7C3AED"))
            setPadding(36, 12, 36, 12)
            setOnClickListener {
                prebufferCancelFlag?.set(true)
                prebufferOverlay.visibility = View.GONE
                val targetUrl = currentActiveUrl()
                if (targetUrl.isNotBlank()) startPlaybackUrl(targetUrl)
            }
        }
        btnRow.addView(playNowBtn)

        val btnSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(24, 1)
        }
        btnRow.addView(btnSpacer)

        val skipServerBtn = Button(this).apply {
            text = "Next Server"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#334155"))
            setPadding(32, 12, 32, 12)
            setOnClickListener {
                advanceToNextFallbackOrError("No playable fallback server remaining.")
            }
        }
        btnRow.addView(skipServerBtn)
        prebufferCard.addView(btnRow)
        prebufferOverlay.addView(prebufferCard)
        root.addView(prebufferOverlay)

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

        val qualityBtn = TextView(this).apply {
            text = "QUALITY"
            setTextColor(Color.WHITE)
            textSize = 11f
            background = makePillBg()
            setPadding(18, 12, 18, 12)
            visibility = if (isLive) View.GONE else View.VISIBLE
            setOnClickListener { showTrackSelection(C.TRACK_TYPE_VIDEO, "Available video qualities") }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = 10 }
        }
        rightControls.addView(qualityBtn)

        val audioBtn = TextView(this).apply {
            text = "AUDIO"
            setTextColor(Color.WHITE)
            textSize = 11f
            background = makePillBg()
            setPadding(18, 12, 18, 12)
            visibility = if (isLive) View.GONE else View.VISIBLE
            setOnClickListener { showAudioLanguageOptions() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 10 }
        }
        rightControls.addView(audioBtn)

        val subtitleBtn = TextView(this).apply {
            text = "SUBS"
            setTextColor(Color.WHITE)
            textSize = 11f
            background = makePillBg()
            setPadding(18, 12, 18, 12)
            visibility = if (isLive) View.GONE else View.VISIBLE
            setOnClickListener { showTrackSelection(C.TRACK_TYPE_TEXT, "Subtitles") }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = 10 }
        }
        rightControls.addView(subtitleBtn)

        val subtitleStyleBtn = TextView(this).apply {
            text = "STYLE"
            setTextColor(Color.WHITE)
            textSize = 11f
            background = makePillBg()
            setPadding(18, 12, 18, 12)
            visibility = if (isLive) View.GONE else View.VISIBLE
            setOnClickListener { showSubtitleSettings() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = 10 }
        }
        rightControls.addView(subtitleStyleBtn)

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

        val downloadBtn = TextView(this).apply {
            text = "↓"
            setTextColor(Color.WHITE)
            textSize = 19f
            background = makePillBg()
            setPadding(22, 10, 22, 10)
            visibility = if (isLive) View.GONE else View.VISIBLE
            setOnClickListener { enqueueCurrentDownload() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = 16 }
        }
        rightControls.addView(downloadBtn)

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
                beginLoadUrl(streamUrl)
            }
        }
        errorContent.addView(retryBtn)
        errorOverlay.addView(errorContent)
        root.addView(errorOverlay)

        skipIntroButton = TextView(this).apply {
            text = "SKIP INTRO  ›"
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = makePillBg("#E66D45D9")
            setPadding(30, 18, 30, 18)
            visibility = View.GONE
            elevation = 18f
            setOnClickListener {
                val exo = player ?: return@setOnClickListener
                val requestedTarget = exo.currentPosition + 85_000L
                val target = if (exo.duration > 0L) requestedTarget.coerceAtMost(exo.duration) else requestedTarget
                exo.seekTo(target)
                skipIntroDismissed = true
                visibility = View.GONE
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply {
                rightMargin = 36
                bottomMargin = 150
            }
        }
        root.addView(skipIntroButton)

        setContentView(root)
    }

    private fun enqueueCurrentDownload() {
        if (isLive) {
            android.widget.Toast.makeText(this, "Live streams cannot be saved as a file.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val url = currentActiveUrl()
        val uri = Uri.parse(url)
        val path = uri.path.orEmpty().lowercase()
        val extension = listOf(".mp4", ".mkv", ".webm", ".mp3", ".m4a").firstOrNull { path.endsWith(it) }
        if (extension == null || url.contains(".m3u8", true) || url.contains(".mpd", true) || url.contains("/api/torrent/stream", true)) {
            android.widget.Toast.makeText(this, "Offline download is available for direct media files only.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        try {
            val safeName = streamTitle.replace(Regex("[^A-Za-z0-9._ -]"), "").trim()
                .replace(Regex("\\s+"), "_").take(70).ifBlank { "AVOPLAY_Download" } + extension
            val request = DownloadManager.Request(uri)
                .setTitle(streamTitle)
                .setDescription("AVOPLAY download")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, safeName)
            customHeaders.forEach { (key, value) -> request.addRequestHeader(key, value) }
            val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            android.widget.Toast.makeText(this, "Download added to Android Download Manager.", android.widget.Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            android.widget.Toast.makeText(this, "Unable to start this download.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun currentActiveUrl(): String {
        return if (currentFallbackIdx in fallbackUrls.indices) fallbackUrls[currentFallbackIdx] else streamUrl
    }

    private fun buildMediaItem(url: String): MediaItem {
        val uri = Uri.parse(url)
        val decodedInnerUrl = try {
            Uri.decode(uri.getQueryParameter("url").orEmpty())
        } catch (_: Exception) {
            ""
        }
        val probe = "$url $decodedInnerUrl"
        val format = streamFormatHint.lowercase()
        val isRemuxMp4 = url.contains("remux=1", ignoreCase = true)

        val builder = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(url)

        if (subtitleConfigs.isNotEmpty() && !isLive) {
            builder.setSubtitleConfigurations(subtitleConfigs)
        }

        // Provider format metadata is more reliable than URL suffixes: many providers
        // hide HLS/DASH/MP4 behind opaque API routes or encoded proxy URLs.
        when {
            isRemuxMp4 || format in listOf("mp4", "video/mp4", "direct mp4") ->
                builder.setMimeType(MimeTypes.VIDEO_MP4)
            format in listOf("hls", "m3u8", "application/vnd.apple.mpegurl", "application/x-mpegurl") ||
                probe.contains(".m3u8", ignoreCase = true) || probe.contains("chunklist", ignoreCase = true) ->
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            format in listOf("dash", "mpd", "application/dash+xml") ||
                probe.contains(".mpd", ignoreCase = true) ->
                builder.setMimeType(MimeTypes.APPLICATION_MPD)
            probe.substringBefore("?").endsWith(".mp4", ignoreCase = true) ->
                builder.setMimeType(MimeTypes.VIDEO_MP4)
        }

        if (isLive && !isRemuxMp4) {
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

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(18_000)
            .setReadTimeoutMs(35_000)
            .setUserAgent("Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
        httpSourceFactory = httpFactory
        if (customHeaders.isNotEmpty()) httpFactory.setDefaultRequestProperties(customHeaders)

        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val bufferMb = prefs.getPlayerBufferMb()
        val maxBufferMs = (bufferMb * 1_000).coerceIn(25_000, 100_000)
        // Fast-start thresholds (450ms playback start) while retaining rich max buffer
        val minBufferMs = if (isLive) 6_000 else 12_000
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBufferMs, maxBufferMs, 450, 1_500)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) * 1_000L)
            .setSeekForwardIncrementMs(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) * 1_000L)
            .build()

        player = exo
        playerView.player = exo
        registerNetworkCallback()
        uiHandler.removeCallbacks(skipIntroTicker)
        uiHandler.postDelayed(skipIntroTicker, 1_000L)

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> {
                        uiHandler.removeCallbacks(bufferingTimeout)
                        uiHandler.postDelayed(bufferingTimeout, 35_000L)
                        if (prebufferOverlay.visibility != View.VISIBLE) {
                            loadingIndicator.visibility = View.VISIBLE
                        }
                        errorOverlay.visibility = View.GONE
                    }
                    Player.STATE_READY -> {
                        uiHandler.removeCallbacks(bufferingTimeout)
                        recordServerResult(currentActiveUrl(), true, System.currentTimeMillis() - activeServerStartedAt)
                        loadingIndicator.visibility = View.GONE
                        prebufferOverlay.visibility = View.GONE
                        errorOverlay.visibility = View.GONE
                        applySubtitleStyle()
                        uiHandler.removeCallbacks(progressTicker)
                        uiHandler.postDelayed(progressTicker, 15_000L)
                    }
                    Player.STATE_ENDED -> {
                        loadingIndicator.visibility = View.GONE
                        saveCurrentProgress()
                    }
                    Player.STATE_IDLE -> {}
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                uiHandler.removeCallbacks(bufferingTimeout)
                if (!hasInternetConnection()) {
                    networkWasUnavailable = true
                    pendingNetworkRetry = true
                    loadingIndicator.visibility = View.VISIBLE
                    errorOverlay.visibility = View.GONE
                    return
                }
                recordServerResult(currentActiveUrl(), false)
                if (prefs.getSettingBoolean("smart_failover", true)) advanceToNextFallbackOrError(error.message ?: "Unable to stream source (${error.errorCodeName})") else showPlaybackError(error.message ?: "Unable to stream source (${error.errorCodeName})")
            }
        })

        val preferredAudio = prefs.getPreferredAudioLanguages()
        if (preferredAudio.isNotEmpty()) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguages(*preferredAudio.toTypedArray())
                .build()
        }
        beginServerHealthCheck()
    }

    private fun hasInternetConnection(): Boolean {
        return try {
            val network = connectivityManager.activeNetwork ?: return false
            connectivityManager.getNetworkCapabilities(network)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        } catch (_: Exception) {
            false
        }
    }

    private fun registerNetworkCallback() {
        if (networkCallbackRegistered) return
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        } catch (_: Exception) {
            networkCallbackRegistered = false
        }
    }

    private fun recoverPlaybackAfterNetworkReturn() {
        val exo = player ?: return
        if (isFinishing || isDestroyed) return
        val needsRecovery = pendingNetworkRetry ||
            exo.playbackState == Player.STATE_BUFFERING ||
            exo.playbackState == Player.STATE_IDLE
        if (!needsRecovery || exo.mediaItemCount == 0) return

        val resumeWhenReady = exo.playWhenReady
        val resumePosition = exo.currentPosition.coerceAtLeast(0L)
        pendingNetworkRetry = false
        uiHandler.removeCallbacks(bufferingTimeout)
        errorOverlay.visibility = View.GONE
        loadingIndicator.visibility = View.VISIBLE
        exo.seekTo(resumePosition)
        exo.prepare()
        exo.playWhenReady = resumeWhenReady
    }

    private fun showPlaybackError(message: String) {
        errorText.text = message
        errorOverlay.visibility = View.VISIBLE
        loadingIndicator.visibility = View.GONE
    }

    private fun beginServerHealthCheck() {
        val formatsByUrl = buildMap {
            put(streamUrl, streamFormatHint)
            fallbackUrls.forEachIndexed { index, url ->
                put(url, fallbackFormatHints.getOrNull(index).orEmpty())
            }
        }
        val candidates = buildList {
            add(streamUrl to Bundle().apply {
                customHeaders.forEach { (key, value) -> putString(key, value) }
            })
            fallbackUrls.forEachIndexed { index, url ->
                add(url to (fallbackHeaderBundles.getOrNull(index) ?: Bundle()))
            }
        }.distinctBy { it.first }
        if (candidates.size <= 1) {
            beginLoadUrl(streamUrl)
            return
        }
        loadingIndicator.visibility = View.VISIBLE
        streamProbeExecutor.execute {
            val probeClient = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(7, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            val ranked = candidates.map { candidate ->
                val (url, headers) = candidate
                val started = System.nanoTime()
                var reachable = false
                var latencyMs = 9_999L
                if (!url.contains("/api/torrent/stream", true) &&
                    !url.contains("infoHash=", true) &&
                    (url.startsWith("http://") || url.startsWith("https://"))) {
                    try {
                        val requestBuilder = Request.Builder().url(url).get().header("Range", "bytes=0-0")
                        headers.keySet().forEach { key -> headers.getString(key)?.let { requestBuilder.header(key, it) } }
                        probeClient.newCall(requestBuilder.build()).execute().use { response ->
                            reachable = response.isSuccessful || response.code == 206
                            response.body?.byteStream()?.use { it.read() }
                        }
                        latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                    } catch (_: Exception) {
                        latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started).coerceAtMost(9_999L)
                    }
                } else {
                    // P2P/proxy endpoints cannot be proven healthy by a simple HTTP range probe.
                    // Keep them as unverified fallbacks; the player will validate the swarm itself.
                    reachable = false
                    latencyMs = 30_000L
                }
                val key = "server_" + url.hashCode()
                val successes = streamHealthPrefs.getInt(key + "_ok", 0)
                val failures = streamHealthPrefs.getInt(key + "_fail", 0)
                val historyPenalty = if (successes + failures == 0) 0L else failures * 1_500L / (successes + failures)
                Triple(candidate, if (reachable) latencyMs + historyPenalty else 30_000L + historyPenalty, reachable)
            }.sortedBy { it.second }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (ranked.isNotEmpty()) {
                    val ordered = ranked.map { it.first }
                    streamUrl = ordered.first().first
                    streamFormatHint = formatsByUrl[streamUrl].orEmpty()
                    customHeaders.clear()
                    ordered.first().second.keySet().forEach { key ->
                        ordered.first().second.getString(key)?.let { customHeaders[key] = it }
                    }
                    fallbackUrls = ordered.drop(1).map { it.first }
                    fallbackFormatHints = ordered.drop(1).map { formatsByUrl[it.first].orEmpty() }
                    fallbackHeaderBundles = ArrayList(ordered.drop(1).map { it.second })
                    android.widget.Toast.makeText(
                        this,
                        if (ranked.first().third) "Smart server selected · " + ranked.first().second + " ms score" else "Using fallback order · probe unavailable",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
                beginLoadUrl(streamUrl)
            }
        }
    }

    private fun recordServerResult(url: String, success: Boolean, latencyMs: Long = 0L) {
        if (url.isBlank()) return
        val key = "server_" + url.hashCode()
        val editor = streamHealthPrefs.edit()
        if (success) {
            editor.putInt(key + "_ok", (streamHealthPrefs.getInt(key + "_ok", 0) + 1).coerceAtMost(100))
            if (latencyMs > 0L) editor.putLong(key + "_latency", latencyMs)
        } else {
            editor.putInt(key + "_fail", (streamHealthPrefs.getInt(key + "_fail", 0) + 1).coerceAtMost(100))
        }
        editor.apply()
    }

    private fun beginLoadUrl(url: String) {
        prebufferCancelFlag?.set(true)
        if (url.contains("/api/torrent/stream", ignoreCase = true) || url.contains("infoHash=", ignoreCase = true)) {
            startP2PPrebufferAndPlay(url)
        } else {
            prebufferOverlay.visibility = View.GONE
            startPlaybackUrl(url)
        }
    }

    private fun startPlaybackUrl(url: String) {
        val exo = player ?: return
        loadingIndicator.visibility = View.VISIBLE
        errorOverlay.visibility = View.GONE
        httpSourceFactory?.setDefaultRequestProperties(customHeaders)
        activeServerStartedAt = System.currentTimeMillis()
        exo.setMediaItem(buildMediaItem(url))
        if (startPosMs > 0L && !isLive) {
            exo.seekTo(startPosMs)
        }
        exo.prepare()
        exo.playWhenReady = true
    }

    private fun startP2PPrebufferAndPlay(torrentStreamUrl: String) {
        val uri = Uri.parse(torrentStreamUrl)
        val rawQuery = uri.encodedQuery.orEmpty()
        val authorityBase = "${uri.scheme ?: "https"}://${uri.authority ?: return}"
        val prepareUrl = "$authorityBase/api/torrent/prepare?$rawQuery"
        val statusUrl = "$authorityBase/api/torrent/status?$rawQuery"

        val cancelled = AtomicBoolean(false)
        prebufferCancelFlag = cancelled

        loadingIndicator.visibility = View.GONE
        errorOverlay.visibility = View.GONE
        prebufferOverlay.visibility = View.VISIBLE
        prebufferProgressBar.progress = 5
        prebufferStatusText.text = "Connecting to BitTorrent swarm & peers..."
        prebufferStatsText.text = "Preparing metadata & initial video pieces..."

        prebufferExecutor.execute {
            val startedAt = System.currentTimeMillis()
            try {
                val emptyBody = "{}".toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder().url(prepareUrl).post(emptyBody).build()
                httpClient.newCall(req).execute().use { /* prepare triggered */ }
            } catch (_: Exception) {
            }

            while (!cancelled.get() && !isDestroyed && !isFinishing) {
                val elapsed = System.currentTimeMillis() - startedAt
                var readyToPlay = false
                var peers = 0
                var seeders = 0
                var speedKbps = 0L
                var prebufferedMb = 0.0
                var targetMb = 3.0
                var pct = 10

                try {
                    val statusReq = Request.Builder().url(statusUrl).get().build()
                    httpClient.newCall(statusReq).execute().use { res ->
                        if (res.isSuccessful) {
                            val bodyStr = res.body?.string()
                            if (!bodyStr.isNullOrBlank()) {
                                val j = JSONObject(bodyStr)
                                val ready = j.optBoolean("ready", false)
                                val headReady = j.optBoolean("headReady", false)
                                readyToPlay = j.optBoolean("readyToPlay", false)
                                peers = j.optInt("peers", 0)
                                seeders = j.optInt("seeders", 0)
                                speedKbps = j.optLong("speedKbps", 0L)
                                val bytes = j.optLong("prebufferedBytes", 0L)
                                val targetBytes = j.optLong("targetBytes", 3L * 1024L * 1024L).coerceAtLeast(1L)
                                prebufferedMb = bytes / (1024.0 * 1024.0)
                                targetMb = targetBytes / (1024.0 * 1024.0)
                                pct = j.optInt("launchProgressPct", ((bytes * 100) / targetBytes).toInt()).coerceIn(5, 100)
                                if (ready && headReady && bytes >= 262_144L) {
                                    readyToPlay = true
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }

                runOnUiThread {
                    if (!cancelled.get() && !isDestroyed) {
                        prebufferProgressBar.progress = pct
                        prebufferStatusText.text = when {
                            readyToPlay -> "Prebuffer ready! Launching player..."
                            peers > 0 -> "Prebuffering initial video chunks (${pct}%)..."
                            else -> "Discovering swarm peers & trackers..."
                        }
                        prebufferStatsText.text = String.format(
                            java.util.Locale.US,
                            "Peers: %d · Seeds: %d · %d KB/s · %.1f / %.1f MB",
                            peers,
                            seeders,
                            speedKbps,
                            prebufferedMb,
                            targetMb
                        )
                    }
                }

                if (readyToPlay || (elapsed >= 32_000L && prebufferedMb > 0.01)) {
                    if (!cancelled.get() && !isDestroyed && !isFinishing) {
                        cancelled.set(true)
                        runOnUiThread {
                            prebufferOverlay.visibility = View.GONE
                            startPlaybackUrl(torrentStreamUrl)
                        }
                    }
                    break
                }
                if (elapsed >= 32_000L && !readyToPlay && prebufferedMb <= 0.01) {
                    if (!cancelled.get() && !isDestroyed && !isFinishing) {
                        cancelled.set(true)
                        runOnUiThread {
                            advanceToNextFallbackOrError("P2P source did not deliver playable video data.")
                        }
                    }
                    break
                }

                // Auto-switch if zero peers & zero bytes after 13s and fallbacks remain
                if (elapsed >= 13_000L && peers == 0 && prebufferedMb <= 0.01 && currentFallbackIdx + 1 < fallbackUrls.size) {
                    cancelled.set(true)
                    runOnUiThread {
                        advanceToNextFallbackOrError("No P2P swarm peers available.")
                    }
                    break
                }

                try {
                    Thread.sleep(450L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun advanceToNextFallbackOrError(errorMsg: String) {
        prebufferCancelFlag?.set(true)
        prebufferOverlay.visibility = View.GONE
        player?.let { activePlayer ->
            if (!isLive && activePlayer.currentPosition > 0L) {
                startPosMs = activePlayer.currentPosition.coerceAtLeast(0L)
            }
        }
        val nextIdx = currentFallbackIdx + 1
        if (nextIdx < fallbackUrls.size) {
            currentFallbackIdx = nextIdx
            streamFormatHint = fallbackFormatHints.getOrNull(nextIdx).orEmpty()
            customHeaders.clear()
            fallbackHeaderBundles.getOrNull(nextIdx)?.let { headers ->
                headers.keySet().forEach { key -> headers.getString(key)?.let { customHeaders[key] = it } }
            }
            val nextUrl = fallbackUrls[nextIdx]
            errorOverlay.visibility = View.GONE
            loadingIndicator.visibility = View.VISIBLE
            android.widget.Toast.makeText(this, "Server ${nextIdx + 2}/${fallbackUrls.size + 1} failed. Trying next source…", android.widget.Toast.LENGTH_SHORT).show()
            beginLoadUrl(nextUrl)
            return
        }
        loadingIndicator.visibility = View.GONE
        errorText.text = "$errorMsg. All ${fallbackUrls.size + 1} available servers were tried."
        errorOverlay.visibility = View.VISIBLE
    }

    private fun showTrackSelection(trackType: Int, dialogTitle: String) {
        val exo = player ?: return
        val hasTracks = exo.currentTracks.groups.any { group -> group.type == trackType && group.isSupported }
        if (!hasTracks) {
            android.widget.Toast.makeText(this, "No alternate $dialogTitle available for this stream.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        TrackSelectionDialogBuilder(this, dialogTitle, exo, trackType).build().show()
    }

    private fun showAudioLanguageOptions() {
        val labels = arrayOf("Hindi", "English", "Bengali", "Tamil", "Telugu", "Original / Auto")
        val codes = arrayOf("hi", "en", "bn", "ta", "te", "")
        val current = prefs.getPreferredAudioLanguages().firstOrNull().orEmpty()
        val selected = codes.indexOf(current).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Preferred audio language")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                val chosen = codes[which]
                val languages = if (chosen.isBlank()) emptyList() else listOf(chosen, "en")
                prefs.setPreferredAudioLanguages(languages)
                player?.let { exo ->
                    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                        .setPreferredAudioLanguages(*languages.toTypedArray())
                        .build()
                }
                dialog.dismiss()
                showTrackSelection(C.TRACK_TYPE_AUDIO, "Available audio tracks")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSubtitleSettings() {
        val options = arrayOf(
            "Increase text size", "Decrease text size",
            "White text", "Yellow text", "Cyan text",
            "Dark background", "Transparent background",
            "Move subtitles up", "Move subtitles down", "Reset style"
        )
        AlertDialog.Builder(this)
            .setTitle("Subtitle appearance")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> subtitleScale = (subtitleScale + 0.1f).coerceAtMost(1.8f)
                    1 -> subtitleScale = (subtitleScale - 0.1f).coerceAtLeast(0.7f)
                    2 -> subtitleForeground = Color.WHITE
                    3 -> subtitleForeground = Color.YELLOW
                    4 -> subtitleForeground = Color.CYAN
                    5 -> subtitleBackground = Color.argb(190, 0, 0, 0)
                    6 -> subtitleBackground = Color.TRANSPARENT
                    7 -> subtitleBottomPadding = (subtitleBottomPadding + 0.04f).coerceAtMost(0.28f)
                    8 -> subtitleBottomPadding = (subtitleBottomPadding - 0.04f).coerceAtLeast(0.02f)
                    9 -> {
                        subtitleScale = 1.0f
                        subtitleForeground = Color.WHITE
                        subtitleBackground = Color.TRANSPARENT
                        subtitleBottomPadding = 0.08f
                    }
                }
                applySubtitleStyle()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun applySubtitleStyle() {
        playerView.subtitleView?.apply {
            setStyle(
                CaptionStyleCompat(
                    subtitleForeground,
                    subtitleBackground,
                    Color.TRANSPARENT,
                    CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                    Color.BLACK,
                    android.graphics.Typeface.DEFAULT_BOLD
                )
            )
            setFractionalTextSize(0.0533f * subtitleScale, true)
            setBottomPaddingFraction(subtitleBottomPadding)
        }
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
                val builder = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    builder.setAutoEnterEnabled(true)
                    builder.setSeamlessResizeEnabled(true)
                }
                val params = builder.build()
                enterPictureInPictureMode(params)
            } catch (_: Exception) {}
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        topBar.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        if (isInPictureInPictureMode && ::skipIntroButton.isInitialized) skipIntroButton.visibility = View.GONE
        playerView.useController = !isInPictureInPictureMode
    }

    override fun onResume() {
        super.onResume()
        player?.playWhenReady = true
        uiHandler.removeCallbacks(progressTicker)
        uiHandler.postDelayed(progressTicker, 15_000L)
    }

    override fun onPause() {
        super.onPause()
        uiHandler.removeCallbacks(progressTicker)
        saveCurrentProgress()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) {
            // Keep playing in PiP
        } else {
            player?.pause()
        }
    }

    override fun onDestroy() {
        prebufferCancelFlag?.set(true)
        prebufferExecutor.shutdownNow()
        uiHandler.removeCallbacks(skipIntroTicker)
        uiHandler.removeCallbacks(progressTicker)
        uiHandler.removeCallbacks(bufferingTimeout)
        streamProbeExecutor.shutdownNow()
        uiHandler.removeCallbacks(networkRecoveryRunnable)
        if (networkCallbackRegistered) {
            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
        saveCurrentProgress()
        super.onDestroy()
        player?.release()
        player = null
    }
}
