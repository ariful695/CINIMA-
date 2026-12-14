package com.ariful.euthopiar

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.DownloadManager
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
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
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.BehindLiveWindowException
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.player.DisguisedHlsDataSource
import com.ariful.euthopiar.player.MasqueradedMimeDataSource
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos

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
    private lateinit var skipIntroButton: TextView

    // Euthopiar-inspired Failover Pill & Buffer Telemetry HUD
    private lateinit var failoverPill: LinearLayout
    private lateinit var failoverPillText: TextView
    private lateinit var bufferStatsBadge: TextView
    private var failoverDismissRunnable: Runnable? = null

    // Euthopiar 3-chevron double-tap seek indicator views
    private lateinit var seekLeftContainer: LinearLayout
    private lateinit var seekRightContainer: LinearLayout
    private lateinit var seekLeftText: TextView
    private lateinit var seekRightText: TextView
    private val seekLeftChevrons = mutableListOf<TextView>()
    private val seekRightChevrons = mutableListOf<TextView>()
    private var seekChevronAnimator: ValueAnimator? = null
    private var accumulatedSeekSec = 0
    private var lastSeekDirection = 0

    private var skipIntroDismissed = false
    private val uiHandler = Handler(Looper.getMainLooper())

    private val skipIntroTicker = object : Runnable {
        override fun run() {
            if (::skipIntroButton.isInitialized) {
                val position = player?.currentPosition ?: 0L
                val isEpisode = !isLive && seasonNumber > 0 && episodeNumber > 0
                skipIntroButton.visibility =
                    if (prefs.getSettingBoolean("auto_skip_intro", false) && isEpisode && !skipIntroDismissed && !isInPictureInPictureMode && position in 30_000L..180_000L) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
            }
            if (!isFinishing && !isDestroyed) uiHandler.postDelayed(this, 1_000L)
        }
    }

    private val bufferTelemetryTicker = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed && ::bufferStatsBadge.isInitialized) {
                val active = player
                if (active != null && (active.playbackState == Player.STATE_BUFFERING || loadingIndicator.visibility == View.VISIBLE)) {
                    val bufferedSec = ((active.bufferedPosition - active.currentPosition).coerceAtLeast(0L) / 1000.0)
                    val kbps = StreamingPlaybackCacheManager.currentThroughputKbps
                    val speedStr = if (kbps >= 1024L) {
                        String.format(java.util.Locale.US, "%.1f MB/s", kbps / 1024.0)
                    } else if (kbps > 0L) {
                        "$kbps KB/s"
                    } else {
                        "Connecting"
                    }
                    val providerLabel = currentActiveProviderLabel()
                    bufferStatsBadge.text = buildString {
                        if (providerLabel.isNotBlank()) {
                            append(providerLabel)
                            append(" · ")
                        }
                        append(speedStr)
                        if (bufferedSec > 0.1) {
                            append(String.format(java.util.Locale.US, " · Buffer %.1fs", bufferedSec))
                        }
                    }
                    if (bufferStatsBadge.visibility != View.VISIBLE && prebufferOverlay.visibility != View.VISIBLE && !isInPictureInPictureMode) {
                        bufferStatsBadge.alpha = 0f
                        bufferStatsBadge.visibility = View.VISIBLE
                        bufferStatsBadge.animate().alpha(1f).setDuration(200L).start()
                    }
                } else if (bufferStatsBadge.visibility == View.VISIBLE) {
                    bufferStatsBadge.animate().alpha(0f).setDuration(220L).withEndAction {
                        if (!isFinishing && !isDestroyed) bufferStatsBadge.visibility = View.GONE
                    }.start()
                }
                uiHandler.postDelayed(this, 500L)
            }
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

    private var streamUrl: String = ""
    private var streamTitle: String = "AVOPLAY Player"
    private var streamFormatHint: String = ""
    private var primaryProviderName: String = ""
    private var respectUserSelection: Boolean = true
    private var fallbackFormatHints: List<String> = emptyList()
    private var fallbackProviderNames: List<String> = emptyList()
    private var isLive: Boolean = false
    private var fallbackUrls: List<String> = emptyList()
    private var currentFallbackIdx: Int = -1
    private var fallbackHeaderBundles: ArrayList<Bundle> = arrayListOf()

    private var okHttpSourceFactory: OkHttpDataSource.Factory? = null
    private var disguisedHlsFactory: DisguisedHlsDataSource.Factory? = null
    private var directMediaSourceFactory: DefaultMediaSourceFactory? = null
    private var cachedMediaSourceFactory: DefaultMediaSourceFactory? = null

    private val customHeaders: MutableMap<String, String> = mutableMapOf()
    private var subtitleConfigs: List<MediaItem.SubtitleConfiguration> = emptyList()
    private var startPosMs: Long = 0L
    private var activeServerStartedAt: Long = 0L

    // Per-server self-healing recovery flags
    private var mimeSniffRetried: Boolean = false
    private var proxyRelayAttempted: Boolean = false
    private var textTrackDisabled: Boolean = false
    private var forcedMimeOverride: String? = null
    private var activePlaybackUrlOverride: String? = null

    private val streamHealthPrefs by lazy { getSharedPreferences("avoplay_stream_health", MODE_PRIVATE) }
    private val streamProbeExecutor = Executors.newFixedThreadPool(4)
    private var subtitleScale = 1.0f
    private var subtitleForeground = Color.WHITE
    private var subtitleBackground = Color.TRANSPARENT
    private var subtitleBottomPadding = 0.08f

    private val bufferingTimeout = Runnable {
        val active = player ?: return@Runnable
        if (active.playbackState == Player.STATE_BUFFERING && !isFinishing && !isDestroyed) {
            if (!proxyRelayAttempted && tryProxyRelayForCurrentServer("Buffering timed out")) return@Runnable
            if (currentFallbackIdx + 1 < fallbackUrls.size && prefs.getSettingBoolean("smart_failover", true)) {
                advanceToNextFallbackOrError("This server did not start playback within 32 seconds")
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
        primaryProviderName = intent.getStringExtra("EXTRA_PROVIDER_NAME").orEmpty()
        respectUserSelection = intent.getBooleanExtra("EXTRA_RESPECT_USER_SELECTION", true)
        fallbackFormatHints = intent.getStringArrayListExtra("EXTRA_FALLBACK_FORMATS") ?: emptyList()
        fallbackProviderNames = intent.getStringArrayListExtra("EXTRA_FALLBACK_PROVIDER_NAMES") ?: emptyList()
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

    private fun makePillBg(fillHex: String = "#990D1220", strokeHex: String = "#33FFFFFF"): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 36f
            setColor(Color.parseColor(fillHex))
            setStroke(2, Color.parseColor(strokeHex))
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
        setupDoubleTapSeekGestures()
        root.addView(playerView)

        loadingIndicator = ProgressBar(this, null, android.R.attr.progressBarStyleLarge).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#E50914"))
            visibility = View.VISIBLE
        }
        root.addView(loadingIndicator)

        // Live throughput & buffer seconds pill below center spinner
        bufferStatsBadge = TextView(this).apply {
            text = "Connecting..."
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            background = makePillBg("#CC0B101B", "#4460A5FA")
            setPadding(28, 10, 28, 10)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                topMargin = 104
            }
        }
        root.addView(bufferStatsBadge)

        // Euthopiar animated Failover Pill at top center
        failoverPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makePillBg("#E6111827", "#66F59E0B")
            setPadding(30, 14, 30, 14)
            visibility = View.GONE
            elevation = 16f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = 44
            }
        }
        val failoverDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#F59E0B"))
            }
            layoutParams = LinearLayout.LayoutParams(16, 16).apply { rightMargin = 16 }
        }
        failoverPillText = TextView(this).apply {
            text = "Switching server..."
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        failoverPill.addView(failoverDot)
        failoverPill.addView(failoverPillText)
        root.addView(failoverPill)

        // Euthopiar 3-chevron double-tap seek overlays
        seekLeftContainer = buildSeekChevronOverlay(isForward = false).also { (container, label, chevrons) ->
            seekLeftText = label
            seekLeftChevrons.addAll(chevrons)
            root.addView(container)
        }.first
        seekRightContainer = buildSeekChevronOverlay(isForward = true).also { (container, label, chevrons) ->
            seekRightText = label
            seekRightChevrons.addAll(chevrons)
            root.addView(container)
        }.first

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
                advanceToNextFallbackOrError("Skipped server.")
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
                if (visibility == View.VISIBLE) {
                    topBar.visibility = View.VISIBLE
                    topBar.animate().alpha(1f).translationY(0f).setDuration(180L)
                        .setInterpolator(DecelerateInterpolator(2f)).start()
                } else {
                    topBar.animate().alpha(0f).translationY(-18f).setDuration(150L)
                        .withEndAction { if (topBar.alpha < 0.05f) topBar.visibility = View.GONE }.start()
                }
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
            gravity = Gravity.CENTER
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
                resetPerServerRecoveryFlags()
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
            typeface = Typeface.DEFAULT_BOLD
            background = makePillBg("#E66D45D9", "#88C4B5FD")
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

    private fun buildSeekChevronOverlay(isForward: Boolean): Triple<LinearLayout, TextView, List<TextView>> {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = makePillBg("#CC0B101B", "#44FFFFFF")
            setPadding(34, 22, 34, 22)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL or if (isForward) Gravity.END else Gravity.START
            ).apply {
                if (isForward) rightMargin = 84 else leftMargin = 84
            }
        }
        val chevronsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val chevrons = List(3) {
            TextView(this).apply {
                text = if (isForward) "›" else "‹"
                setTextColor(Color.WHITE)
                textSize = 24f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(6, 0, 6, 0)
            }
        }
        chevrons.forEach { chevronsRow.addView(it) }
        val label = TextView(this).apply {
            text = if (isForward) "+10s" else "-10s"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 4, 0, 0)
        }
        container.addView(chevronsRow)
        container.addView(label)
        return Triple(container, label, chevrons)
    }

    private fun setupDoubleTapSeekGestures() {
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (isLive || player == null || isInPictureInPictureMode) return false
                val width = playerView.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
                val isForward = e.x >= width * 0.5f
                val stepSec = prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60)
                triggerAnimatedSeek(isForward, stepSec)
                return true
            }
        })
        playerView.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            false
        }
    }

    private fun triggerAnimatedSeek(isForward: Boolean, stepSec: Int) {
        val exo = player ?: return
        val dir = if (isForward) 1 else -1
        if (lastSeekDirection != dir) {
            accumulatedSeekSec = 0
            lastSeekDirection = dir
        }
        accumulatedSeekSec += stepSec
        val targetPos = (exo.currentPosition + dir * stepSec * 1000L).let { pos ->
            if (exo.duration > 0L) pos.coerceIn(0L, exo.duration) else pos.coerceAtLeast(0L)
        }
        exo.seekTo(targetPos)

        val activeContainer = if (isForward) seekRightContainer else seekLeftContainer
        val otherContainer = if (isForward) seekLeftContainer else seekRightContainer
        val activeLabel = if (isForward) seekRightText else seekLeftText
        val chevrons = if (isForward) seekRightChevrons else seekLeftChevrons
        otherContainer.visibility = View.GONE
        activeLabel.text = if (isForward) "+${accumulatedSeekSec}s" else "-${accumulatedSeekSec}s"
        activeContainer.alpha = 1f
        activeContainer.visibility = View.VISIBLE

        // Euthopiar PlayerMotionMath cosine wave phase across the 3 chevrons
        val sigma = if (isForward) 1f else -1f
        val twoPiOverThree = (2.0 * PI / 3.0).toFloat()
        seekChevronAnimator?.cancel()
        seekChevronAnimator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 620L
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val phi = anim.animatedValue as Float
                chevrons.forEachIndexed { i, tv ->
                    val phase = phi - sigma * i * twoPiOverThree
                    val raw = cos(phase.toDouble()).toFloat()
                    val alphaVal = (raw * 0.5f + 0.5f).coerceIn(0.22f, 1.0f)
                    tv.alpha = alphaVal
                    tv.translationX = sigma * ((raw * 4f).coerceIn(-4f, 4f))
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    activeContainer.animate().alpha(0f).setDuration(180L).withEndAction {
                        activeContainer.visibility = View.GONE
                        accumulatedSeekSec = 0
                    }.start()
                }
            })
            start()
        }
    }

    private fun showFailoverPill(message: String) {
        if (!::failoverPill.isInitialized || isInPictureInPictureMode) return
        failoverDismissRunnable?.let { uiHandler.removeCallbacks(it) }
        failoverPillText.text = message
        failoverPill.visibility = View.VISIBLE
        failoverPill.alpha = 0f
        failoverPill.translationY = -48f
        failoverPill.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(260L)
            .setInterpolator(OvershootInterpolator(1.1f))
            .start()
        val dismiss = Runnable {
            failoverPill.animate()
                .alpha(0f)
                .translationY(-28f)
                .setDuration(200L)
                .withEndAction {
                    if (!isFinishing && !isDestroyed) failoverPill.visibility = View.GONE
                }
                .start()
        }
        failoverDismissRunnable = dismiss
        uiHandler.postDelayed(dismiss, 2_800L)
    }

    private fun currentActiveProviderLabel(): String {
        return if (currentFallbackIdx in fallbackProviderNames.indices) {
            fallbackProviderNames[currentFallbackIdx]
        } else {
            primaryProviderName
        }
    }

    private fun enqueueCurrentDownload() {
        if (isLive) {
            android.widget.Toast.makeText(this, "Live streams cannot be saved as a file.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val (url, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(currentActiveUrl(), customHeaders)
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
            PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders).forEach { (key, value) ->
                request.addRequestHeader(key, value)
            }
            val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            android.widget.Toast.makeText(this, "Download added to Android Download Manager.", android.widget.Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            android.widget.Toast.makeText(this, "Unable to start this download.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun currentActiveUrl(): String {
        return activePlaybackUrlOverride ?: if (currentFallbackIdx in fallbackUrls.indices) fallbackUrls[currentFallbackIdx] else streamUrl
    }

    private fun resetPerServerRecoveryFlags() {
        mimeSniffRetried = false
        proxyRelayAttempted = false
        textTrackDisabled = false
        forcedMimeOverride = null
        activePlaybackUrlOverride = null
    }

    private fun buildMediaItem(url: String, mimeOverride: String? = null): MediaItem {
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

        if (subtitleConfigs.isNotEmpty() && !isLive && !textTrackDisabled) {
            builder.setSubtitleConfigurations(subtitleConfigs)
        }

        val effectiveMime = mimeOverride ?: when {
            isRemuxMp4 || format in listOf("mp4", "video/mp4", "direct mp4") -> MimeTypes.VIDEO_MP4
            format in listOf("mkv", "matroska", "video/x-matroska") || probe.substringBefore("?").endsWith(".mkv", ignoreCase = true) -> MimeTypes.VIDEO_MATROSKA
            format in listOf("webm", "video/webm") || probe.substringBefore("?").endsWith(".webm", ignoreCase = true) -> MimeTypes.VIDEO_WEBM
            format in listOf("hls", "m3u8", "application/vnd.apple.mpegurl", "application/x-mpegurl") ||
                probe.contains(".m3u8", ignoreCase = true) || probe.contains("chunklist", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
            format in listOf("dash", "mpd", "application/dash+xml") ||
                probe.contains(".mpd", ignoreCase = true) -> MimeTypes.APPLICATION_MPD
            probe.substringBefore("?").endsWith(".mp4", ignoreCase = true) -> MimeTypes.VIDEO_MP4
            else -> null
        }
        if (effectiveMime != null) {
            builder.setMimeType(effectiveMime)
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

        val throughputListener = StreamingPlaybackCacheManager.createThroughputListener()
        val okHttpFactory = OkHttpDataSource.Factory(PlayerPlaybackNetworking.playbackHttpClient)
            .setTransferListener(throughputListener)
            .setDefaultRequestProperties(PlayerPlaybackNetworking.sanitizeOutboundHeaders(customHeaders))
        okHttpSourceFactory = okHttpFactory

        val masqueradedFactory = MasqueradedMimeDataSource.Factory(okHttpFactory, isMasqueradingEnabled = true)
        val disguisedFactory = DisguisedHlsDataSource.Factory(masqueradedFactory)
        disguisedHlsFactory = disguisedFactory

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )

        val directFactory = DefaultMediaSourceFactory(disguisedFactory, extractorsFactory)
        val cachedDataSourceFactory = StreamingPlaybackCacheManager.createCacheDataSourceFactory(this, disguisedFactory)
        val cachedFactory = DefaultMediaSourceFactory(cachedDataSourceFactory, extractorsFactory)

        directMediaSourceFactory = directFactory
        cachedMediaSourceFactory = cachedFactory

        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val loadControl = StreamingPlaybackCacheManager.buildAdaptiveLoadControl(
            context = this,
            bufferMbPref = prefs.getPlayerBufferMb(),
            isLive = isLive
        )

        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(directFactory)
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) * 1_000L)
            .setSeekForwardIncrementMs(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) * 1_000L)
            .build()

        player = exo
        playerView.player = exo
        uiHandler.removeCallbacks(skipIntroTicker)
        uiHandler.postDelayed(skipIntroTicker, 1_000L)
        uiHandler.removeCallbacks(bufferTelemetryTicker)
        uiHandler.postDelayed(bufferTelemetryTicker, 500L)

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> {
                        uiHandler.removeCallbacks(bufferingTimeout)
                        uiHandler.postDelayed(bufferingTimeout, 32_000L)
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
                handleRecoverableOrFailoverError(error)
            }
        })

        val preferredAudio = prefs.getPreferredAudioLanguages()
        if (preferredAudio.isNotEmpty()) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguages(*preferredAudio.toTypedArray())
                .build()
        }

        if (respectUserSelection) {
            // Honor the user's explicit selection from ServerPickerSheet immediately,
            // while warming up top fallback TLS sockets & head bytes in the background!
            warmUpFallbackCandidates()
            beginLoadUrl(streamUrl)
        } else {
            beginServerHealthCheck()
        }
    }

    private fun warmUpFallbackCandidates() {
        fallbackUrls.take(2).forEachIndexed { idx, rawFallbackUrl ->
            val hdrs = mutableMapOf<String, String>()
            fallbackHeaderBundles.getOrNull(idx)?.let { b ->
                b.keySet().forEach { k -> b.getString(k)?.let { hdrs[k] = it } }
            }
            StreamingPlaybackCacheManager.prebufferHeadAsync(rawFallbackUrl, hdrs)
        }
    }

    private fun handleRecoverableOrFailoverError(error: PlaybackException) {
        val exo = player
        val cause = error.cause

        // 1. Live window behind edge -> seek to live edge & recover cleanly
        if (cause is BehindLiveWindowException && exo != null) {
            exo.seekToDefaultPosition()
            exo.prepare()
            exo.playWhenReady = true
            return
        }

        // 2. Subtitle/text track parse failure -> disable text track and keep video playing
        val causeSummary = "${cause?.javaClass?.simpleName.orEmpty()} ${cause?.message.orEmpty()} ${error.message.orEmpty()}"
        if (!textTrackDisabled && exo != null && (
                causeSummary.contains("TextRenderer", true) ||
                    causeSummary.contains("Subtitle", true) ||
                    causeSummary.contains("Subrip", true) ||
                    causeSummary.contains("Webvtt", true) ||
                    causeSummary.contains("Ssa", true)
                )
        ) {
            textTrackDisabled = true
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            exo.setMediaItem(buildMediaItem(currentActiveUrl(), forcedMimeOverride))
            exo.prepare()
            exo.playWhenReady = true
            showFailoverPill("Disabled broken subtitles to keep playing")
            return
        }

        // 3. Opaque/extensionless URL threw UnrecognizedInputFormatException -> byte-sniff MIME & retry same server once
        if (!mimeSniffRetried && (cause is UnrecognizedInputFormatException || causeSummary.contains("None of the available extractors", true))) {
            mimeSniffRetried = true
            sniffMimeAndRetryCurrentServer(error)
            return
        }

        // 4. Direct external URL blocked/TLS-blocked/HTTP 403/5xx -> try 1 proxy relay attempt via backend before switching servers
        if (!proxyRelayAttempted && tryProxyRelayForCurrentServer(error.errorCodeName)) {
            return
        }

        recordServerResult(currentActiveUrl(), false)
        val msg = error.message ?: "Unable to stream source (${error.errorCodeName})"
        if (prefs.getSettingBoolean("smart_failover", true)) {
            advanceToNextFallbackOrError(msg)
        } else {
            showPlaybackError(msg)
        }
    }

    private fun sniffMimeAndRetryCurrentServer(originalError: PlaybackException) {
        val rawUrl = currentActiveUrl()
        val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, customHeaders)
        if (!cleanUrl.startsWith("http", true)) {
            recordServerResult(rawUrl, false)
            if (prefs.getSettingBoolean("smart_failover", true)) {
                advanceToNextFallbackOrError(originalError.message ?: "Unsupported source format")
            } else {
                showPlaybackError(originalError.message ?: "Unsupported source format")
            }
            return
        }
        streamProbeExecutor.execute {
            var detectedMime: String? = null
            try {
                val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
                val reqBuilder = Request.Builder().url(cleanUrl).get().header("Range", "bytes=0-1023")
                safeHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
                PlayerPlaybackNetworking.probeHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                    if (res.isSuccessful || res.code == 206) {
                        val ct = res.header("Content-Type").orEmpty().lowercase()
                        val bytes = res.body?.bytes() ?: ByteArray(0)
                        val headStr = if (bytes.isNotEmpty()) String(bytes, 0, minOf(bytes.size, 256), Charsets.US_ASCII) else ""
                        detectedMime = when {
                            headStr.contains("#EXTM3U", true) || ct.contains("mpegurl", true) -> MimeTypes.APPLICATION_M3U8
                            headStr.contains("<MPD", true) || ct.contains("dash+xml", true) -> MimeTypes.APPLICATION_MPD
                            bytes.size >= 8 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp" -> MimeTypes.VIDEO_MP4
                            bytes.size >= 4 && bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() && bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte() -> MimeTypes.VIDEO_MATROSKA
                            bytes.isNotEmpty() && bytes[0] == 0x47.toByte() -> MimeTypes.APPLICATION_M3U8
                            ct.startsWith("video/mp4") -> MimeTypes.VIDEO_MP4
                            ct.startsWith("video/webm") -> MimeTypes.VIDEO_WEBM
                            ct.contains("matroska") -> MimeTypes.VIDEO_MATROSKA
                            else -> null
                        }
                    }
                }
            } catch (_: Exception) {
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (detectedMime != null) {
                    forcedMimeOverride = detectedMime
                    startPlaybackUrl(rawUrl)
                } else if (!proxyRelayAttempted && tryProxyRelayForCurrentServer("Unrecognized format")) {
                    // Proxy relay triggered
                } else {
                    recordServerResult(rawUrl, false)
                    if (prefs.getSettingBoolean("smart_failover", true)) {
                        advanceToNextFallbackOrError(originalError.message ?: "Unrecognized stream format")
                    } else {
                        showPlaybackError(originalError.message ?: "Unrecognized stream format")
                    }
                }
            }
        }
    }

    private fun tryProxyRelayForCurrentServer(reason: String): Boolean {
        val rawUrl = currentActiveUrl()
        val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, customHeaders)
        val serverBase = prefs.getServerBaseUrl().trimEnd('/')
        if (serverBase.isBlank()) return false
        if (!cleanUrl.startsWith("http", true)) return false
        if (cleanUrl.contains("/api/stream-proxy", true) ||
            cleanUrl.contains("/api/torrent/stream", true) ||
            PlayerPlaybackNetworking.isLoopbackHost(Uri.parse(cleanUrl).host.orEmpty()) ||
            cleanUrl.startsWith(serverBase, true)
        ) {
            return false
        }

        proxyRelayAttempted = true
        val proxyBuilder = Uri.parse("$serverBase/api/stream-proxy").buildUpon()
            .appendQueryParameter("url", cleanUrl)
        mergedHeaders.entries.firstOrNull { it.key.equals("Referer", true) }?.value?.let {
            proxyBuilder.appendQueryParameter("referer", it)
        }
        mergedHeaders.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value?.let {
            proxyBuilder.appendQueryParameter("ua", it)
        }
        val proxiedUrl = proxyBuilder.build().toString()
        activePlaybackUrlOverride = proxiedUrl
        showFailoverPill("Retrying via Stream Relay ($reason)...")
        startPlaybackUrl(proxiedUrl)
        return true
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
        val namesByUrl = buildMap {
            put(streamUrl, primaryProviderName)
            fallbackUrls.forEachIndexed { index, url ->
                put(url, fallbackProviderNames.getOrNull(index).orEmpty())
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
            val ranked = candidates.mapIndexed { originalIndex, candidate ->
                val (rawCandidateUrl, bundleHeaders) = candidate
                val headerMap = mutableMapOf<String, String>()
                bundleHeaders.keySet().forEach { key -> bundleHeaders.getString(key)?.let { headerMap[key] = it } }
                val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawCandidateUrl, headerMap)
                val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
                val isP2P = cleanUrl.contains("/api/torrent/stream", true) || cleanUrl.contains("infoHash=", true)

                val started = System.nanoTime()
                var reachable = isP2P
                var latencyMs = if (isP2P) 1_200L else 9_999L
                if (!isP2P && (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://"))) {
                    try {
                        val requestBuilder = Request.Builder().url(cleanUrl).get().header("Range", "bytes=0-1023")
                        safeHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }
                        PlayerPlaybackNetworking.probeHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                            if (response.isSuccessful || response.code == 206) {
                                reachable = true
                                response.body?.byteStream()?.use { it.read() }
                            } else if (response.code in listOf(405, 416, 501)) {
                                val headReq = Request.Builder().url(cleanUrl).head()
                                safeHeaders.forEach { (k, v) -> headReq.header(k, v) }
                                PlayerPlaybackNetworking.probeHttpClient.newCall(headReq.build()).execute().use { headRes ->
                                    reachable = headRes.isSuccessful
                                }
                            }
                        }
                        latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                    } catch (_: Exception) {
                        latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started).coerceAtMost(9_999L)
                    }
                }
                val key = "server_" + rawCandidateUrl.hashCode()
                val successes = streamHealthPrefs.getInt(key + "_ok", 0)
                val failures = streamHealthPrefs.getInt(key + "_fail", 0)
                val historyPenalty = if (successes + failures == 0) 0L else failures * 1_500L / (successes + failures)
                val score = if (reachable) latencyMs + historyPenalty + originalIndex * 5L else 30_000L + historyPenalty + originalIndex * 5L
                Triple(candidate, score, reachable)
            }.sortedBy { it.second }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (ranked.isNotEmpty()) {
                    val ordered = ranked.map { it.first }
                    streamUrl = ordered.first().first
                    streamFormatHint = formatsByUrl[streamUrl].orEmpty()
                    primaryProviderName = namesByUrl[streamUrl].orEmpty()
                    customHeaders.clear()
                    ordered.first().second.keySet().forEach { key ->
                        ordered.first().second.getString(key)?.let { customHeaders[key] = it }
                    }
                    fallbackUrls = ordered.drop(1).map { it.first }
                    fallbackFormatHints = ordered.drop(1).map { formatsByUrl[it.first].orEmpty() }
                    fallbackProviderNames = ordered.drop(1).map { namesByUrl[it.first].orEmpty() }
                    fallbackHeaderBundles = ArrayList(ordered.drop(1).map { it.second })
                }
                warmUpFallbackCandidates()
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

    private fun startPlaybackUrl(rawUrl: String) {
        val exo = player ?: return
        loadingIndicator.visibility = View.VISIBLE
        errorOverlay.visibility = View.GONE

        val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, customHeaders)
        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)

        okHttpSourceFactory?.setDefaultRequestProperties(safeHeaders)
        disguisedHlsFactory?.updateActiveSource(cleanUrl, safeHeaders)
        activeServerStartedAt = System.currentTimeMillis()

        val mediaItem = buildMediaItem(cleanUrl, forcedMimeOverride)
        val isRemuxOrP2P = cleanUrl.contains("remux=1", true) || cleanUrl.contains("/api/torrent/stream", true)
        val useDirectOnly = isLive || isRemuxOrP2P
        val factory = if (useDirectOnly) directMediaSourceFactory else cachedMediaSourceFactory
        val mediaSource = factory?.createMediaSource(mediaItem)

        val safeStartPos = if (startPosMs > 0L && !isLive && !cleanUrl.contains("remux=1", true)) startPosMs else 0L
        if (mediaSource != null) {
            if (safeStartPos > 0L) {
                exo.setMediaSource(mediaSource, safeStartPos)
            } else {
                exo.setMediaSource(mediaSource, true)
            }
        } else {
            if (safeStartPos > 0L) {
                exo.setMediaItem(mediaItem, safeStartPos)
            } else {
                exo.setMediaItem(mediaItem)
            }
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
        prebufferOverlay.alpha = 0f
        prebufferOverlay.animate().alpha(1f).setDuration(220L).start()
        prebufferProgressBar.progress = 5
        prebufferStatusText.text = "Connecting to BitTorrent swarm & peers..."
        prebufferStatsText.text = "Preparing metadata & initial video pieces..."

        prebufferExecutor.execute {
            val startedAt = System.currentTimeMillis()
            try {
                val emptyBody = "{}".toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder().url(prepareUrl).post(emptyBody).build()
                PlayerPlaybackNetworking.probeHttpClient.newCall(req).execute().use { /* prepare triggered */ }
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
                    PlayerPlaybackNetworking.probeHttpClient.newCall(statusReq).execute().use { res ->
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
                            peers > 0 -> "Prebuffering initial video chunks ($pct%)..."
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
            resetPerServerRecoveryFlags()
            streamFormatHint = fallbackFormatHints.getOrNull(nextIdx).orEmpty()
            customHeaders.clear()
            fallbackHeaderBundles.getOrNull(nextIdx)?.let { headers ->
                headers.keySet().forEach { key -> headers.getString(key)?.let { customHeaders[key] = it } }
            }
            val nextUrl = fallbackUrls[nextIdx]
            val nextLabel = fallbackProviderNames.getOrNull(nextIdx).orEmpty()
                .ifBlank { "Server ${nextIdx + 2}/${fallbackUrls.size + 1}" }
            errorOverlay.visibility = View.GONE
            loadingIndicator.visibility = View.VISIBLE
            showFailoverPill("Switching to $nextLabel")
            // Pre-warm the subsequent fallback too
            if (nextIdx + 1 < fallbackUrls.size) {
                val upcomingHdrs = mutableMapOf<String, String>()
                fallbackHeaderBundles.getOrNull(nextIdx + 1)?.let { b ->
                    b.keySet().forEach { k -> b.getString(k)?.let { upcomingHdrs[k] = it } }
                }
                StreamingPlaybackCacheManager.prebufferHeadAsync(fallbackUrls[nextIdx + 1], upcomingHdrs)
            }
            beginLoadUrl(nextUrl)
            return
        }
        loadingIndicator.visibility = View.GONE
        errorText.text = "$errorMsg\nAll ${fallbackUrls.size + 1} available servers were tried."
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
                    Typeface.DEFAULT_BOLD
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
                enterPictureInPictureMode(builder.build())
            } catch (_: Exception) {
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        topBar.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        if (isInPictureInPictureMode && ::skipIntroButton.isInitialized) skipIntroButton.visibility = View.GONE
        if (isInPictureInPictureMode && ::failoverPill.isInitialized) failoverPill.visibility = View.GONE
        if (isInPictureInPictureMode && ::bufferStatsBadge.isInitialized) bufferStatsBadge.visibility = View.GONE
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
        seekChevronAnimator?.cancel()
        uiHandler.removeCallbacks(skipIntroTicker)
        uiHandler.removeCallbacks(bufferTelemetryTicker)
        uiHandler.removeCallbacks(progressTicker)
        uiHandler.removeCallbacks(bufferingTimeout)
        failoverDismissRunnable?.let { uiHandler.removeCallbacks(it) }
        streamProbeExecutor.shutdownNow()
        saveCurrentProgress()
        super.onDestroy()
        player?.release()
        player = null
    }
}
