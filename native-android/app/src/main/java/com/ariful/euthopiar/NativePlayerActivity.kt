package com.ariful.euthopiar

import android.app.DownloadManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.content.pm.ActivityInfo
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Rational
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallbackException
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.BehindLiveWindowException
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.extractor.DefaultExtractorsFactory
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.CapturedStreamProvider
import com.ariful.euthopiar.data.LiveChannel
import com.ariful.euthopiar.data.LiveEventItem
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.ui.screens.resolveBestAutoplayStream
import com.ariful.euthopiar.ui.screens.triggerAutoplayPrefetch
import com.ariful.euthopiar.downloads.UniversalDownloadEngine
import com.ariful.euthopiar.audio.AudioFxManager
import com.ariful.euthopiar.audio.SharedAudioFxPanel
import com.ariful.euthopiar.data.LiveDrmConfig
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.OnlineSubtitleOption
import com.ariful.euthopiar.data.SkipSegment
import com.ariful.euthopiar.data.SkipSegmentsResult
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.player.DisguisedHlsDataSource
import com.ariful.euthopiar.player.MasqueradedMimeDataSource
import com.ariful.euthopiar.player.PlayerLaunchPayloadCache
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.ResilientUrlImage
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.hypot

private data class TrackOptionUi(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val selected: Boolean,
    val rawGroup: Tracks.Group
)

private data class ServerOptionUi(
    val mirrorIndex: Int, // -1 for primary, 0+ for fallbackUrls
    val title: String,
    val url: String,
    val format: String,
    val hasDrm: Boolean,
    val isActive: Boolean,
    val language: String = ""
)

/**
 * Self-contained smoked dark glassmorphism palette for the player screen.
 * Intentionally decoupled from both app theme settings and Android system light/dark themes.
 */
private object PlayerGlassColors {
    val CrystalAccent = Color.White
    val GlassBase = Color(0x52080B12)
    val GlassElevated = Color(0x70080B12)
    val GlassDrawer = Color(0x88070A10)
    val GlassRow = Color(0x14FFFFFF)
    val GlassRowSelected = Color(0x2EFFFFFF)
    val TextPrimary = Color.White
    val TextSecondary = Color(0xB8FFFFFF)
    val DangerTint = Color(0x661E0A0E)
    val DangerBorder = Color(0x66FCA5A5)
}

private val PlayerIndependentColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color(0xFF080B12),
    secondary = Color(0xFFD6DCE8),
    background = Color.Black,
    onBackground = PlayerGlassColors.TextPrimary,
    surface = PlayerGlassColors.GlassDrawer,
    onSurface = PlayerGlassColors.TextPrimary,
    surfaceVariant = PlayerGlassColors.GlassRow,
    onSurfaceVariant = PlayerGlassColors.TextSecondary,
    outline = Color.White.copy(alpha = 0.22f)
)

@OptIn(UnstableApi::class)
class NativePlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var prefs: AppPreferences

    private val uiHandler = Handler(Looper.getMainLooper())
    private val prebufferExecutor = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "StreamPrebuffer").apply { isDaemon = true }
    }
    private val streamProbeExecutor = Executors.newFixedThreadPool(10)
    private var prebufferCancelFlag: AtomicBoolean? = null

    private var streamUrl: String = ""
    private var providerDiscoveryJob: Job? = null
    private var liveMirrorDiscoveryJob: Job? = null
    private var lazyResolveJob: Job? = null
    private val lazyLiveRepository by lazy { AvoRepository(prefs) }
    private var providerDiscoveryMode: Boolean = false
    private var streamTitle: String = "AVOPLAY Player"
    private var streamFormatHint: String = ""
    private var primaryFormatHint: String = ""
    private var primaryProviderName: String = ""
    private var primaryProviderLanguage: String = ""
    private var respectUserSelection: Boolean = true
    private var skipBgDiscovery: Boolean = false
    private var isOfflinePlayback: Boolean = false
    private var isLive: Boolean = false
    private var startPosMs: Long = 0L
    private var activeServerStartedAt: Long = 0L

    private var fallbackUrls: List<String> = emptyList()
    private var fallbackFormatHints: List<String> = emptyList()
    private var fallbackProviderNames: List<String> = emptyList()
    private var fallbackProviderLanguages: List<String> = emptyList()
    private var fallbackHeaderBundles: ArrayList<Bundle> = arrayListOf()
    private var primaryHeaders: MutableMap<String, String> = mutableMapOf()
    private var primaryDrm: LiveDrmConfig? = null
    private var fallbackDrms: List<LiveDrmConfig?> = emptyList()
    private var currentFallbackIdx: Int = -1

    private var okHttpSourceFactory: OkHttpDataSource.Factory? = null
    private var localFileDataSourceFactory: DataSource.Factory? = null
    private var disguisedHlsFactory: DisguisedHlsDataSource.Factory? = null
    private var cachedDataSourceFactory: DataSource.Factory? = null
    private var progressiveMomentFactory: DataSource.Factory? = null
    private var sharedExtractorsFactory: DefaultExtractorsFactory? = null

    private val customHeaders: MutableMap<String, String> = mutableMapOf()
    private var subtitleConfigs: List<MediaItem.SubtitleConfiguration> = emptyList()

    // Per-server self-healing recovery flags
    private var mimeSniffRetried: Boolean = false
    private var proxyRelayAttempted: Boolean = false
    private var http1Retried: Boolean = false
    private var useLiveHttp1ForCurrent: Boolean = false
    private var textTrackDisabled: Boolean = false
    private var forcedMimeOverride: String? = null
    private var activePlaybackUrlOverride: String? = null
    private var waitingForDiscoveryFallback: Boolean = false
    private var live403RescueAttempted: Boolean = false
    private var hasPlayedCurrentServer: Boolean = false
    private var userManuallyPaused: Boolean = false
    private var bufferingStartedAtMs: Long = 0L
    private var inPlaceReconnectCount: Int = 0
    private var bufferingExtensionCount: Int = 0
    private var lastBufferedSnapshotMs: Long = -1L
    private var capturedFromCacheMode: Boolean = false
    private val triedUrls: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

    private val streamHealthPrefs by lazy { getSharedPreferences("avoplay_stream_health", MODE_PRIVATE) }

    // Subtitle appearance state
    private var subtitleScale = 1.0f
    private var subtitleForeground = AndroidColor.WHITE
    private var subtitleBackground = AndroidColor.TRANSPARENT
    private var subtitleBottomPadding = 0.08f

    // Progress metadata for Continue Watching
    private var mediaId: Int = 0
    private var mediaTypeRaw: String = "movie"
    private var mediaTitle: String = ""
    private var mediaImdbId: String? = null
    private var mediaReleaseDate: String? = null
    private var posterPath: String? = null
    private var backdropPath: String? = null
    private var seasonNumber: Int = 0
    private var episodeNumber: Int = 0
    private var episodeTitle: String? = null

    private var remuxBaseOffsetMs: Long = 0L
    private var knownStreamDurationMs: Long = 0L
    @Volatile
    private var expectedRuntimeMs: Long = 0L
    private var pendingInitialResumeMs: Long = 0L
    private var fallbacksWarmedUp: Boolean = false
    private var lastSeekInvocationAtMs: Long = 0L

    private val resizeModes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "FIT",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "FILL",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "ZOOM"
    )

    // Reactive Compose HUD State
    private var uiIsPlaying by mutableStateOf(false)
    private var uiIsBuffering by mutableStateOf(true)
    private var uiProviderDiscovery by mutableStateOf(false)
    private var uiIsEnded by mutableStateOf(false)
    private var uiCurrentPosMs by mutableLongStateOf(0L)
    private var uiDurationMs by mutableLongStateOf(0L)
    private var uiBufferedPosMs by mutableLongStateOf(0L)
    private var uiThroughputKbps by mutableLongStateOf(0L)
    private var uiControlsVisible by mutableStateOf(true)
    private var uiLocked by mutableStateOf(false)
    private var uiUnlockHintVisible by mutableStateOf(false)
    private var uiPipMode by mutableStateOf(false)
    private var uiSpeed by mutableFloatStateOf(1.0f)
    private var uiResizeIdx by mutableIntStateOf(0)
    private var uiErrorMsg by mutableStateOf<String?>(null)
    private var uiFailoverMsg by mutableStateOf<String?>(null)
    private var uiShowSkipIntro by mutableStateOf(false)
    private var uiSkipPillLabel by mutableStateOf("Skip Intro")
    private var uiSkipPillSource by mutableStateOf("")
    private var uiSkipTargetMs by mutableLongStateOf(0L)
    private var skipIntroDismissed = false
    private var skipOutroDismissed = false
    private var autoSkippedIntroOnce = false
    private var skipSegments by mutableStateOf(SkipSegmentsResult())
    private var activeSkipSegment: SkipSegment? = null

    // In-player Next Episode 10-second Auto-Countdown state
    private var uiShowNextEpCard by mutableStateOf(false)
    private var uiNextEpCountdownSec by mutableIntStateOf(10)
    private var nextEpCancelled = false
    private var nextEpLaunched = false
    private var nextEpPreloadTriggered = false
    private var nextEpPreloadJob: Job? = null
    private var nextEpCountdownAccumMs = 0L
    private var lastTickerElapsedMs = 0L

    // Subtitle Sync Delay & Online Subtitle Search state
    private var uiSubtitleDelayMs by mutableLongStateOf(0L)
    private var activeOnlineSubtitleText: String? = null
    private var activeOnlineSubtitleLabel: String? = null
    private var activeOnlineSubtitleLang: String = "en"
    private var activeOnlineSubtitleFormat: String = "srt"
    private var uiOnlineSubResults by mutableStateOf<List<OnlineSubtitleOption>>(emptyList())
    private var uiOnlineSubSearching by mutableStateOf(false)
    private var uiOnlineSubSearchedOnce by mutableStateOf(false)
    private var uiOnlineSubLoadingId by mutableStateOf<String?>(null)

    private var uiCurrentFallbackIdx by mutableIntStateOf(-1)
    private var uiActiveProvider by mutableStateOf("")
    private var uiActiveQualityLabel by mutableStateOf("")
    private var uiActiveBitrateLabel by mutableStateOf("")
    private var uiPreferredQualityPref by mutableStateOf("Auto")
    private var uiTranscodeQuality by mutableStateOf<String?>(null)
    private var uiHasDrmActive by mutableStateOf(false)
    private var uiHasSubtitles by mutableStateOf(false)

    // PlayFy-style Live TV Portrait / Fullscreen Player state (unused when !isLive)
    private var uiLiveFullscreen by mutableStateOf(false)
    private var uiLiveEventId by mutableStateOf("")
    private var uiLiveTeamA by mutableStateOf("")
    private var uiLiveTeamB by mutableStateOf("")
    private var uiLiveFlagA by mutableStateOf("")
    private var uiLiveFlagB by mutableStateOf("")
    private var uiLiveImageUrl by mutableStateOf("")
    private var uiLiveLeague by mutableStateOf("")
    private var uiLiveCategory by mutableStateOf("")
    private var uiLiveStartMs by mutableLongStateOf(0L)
    private var uiLiveEndMs by mutableLongStateOf(0L)
    private var uiLiveMatchEvents by mutableStateOf<List<LiveEventItem>>(emptyList())
    private var uiMirrorsRevision by mutableIntStateOf(0)

    // Independent Left & Right Seek animation state (prevents cross-screen flipping mid-fade)
    private var uiLeftSeekVisible by mutableStateOf(false)
    private var uiLeftSeekAccumSec by mutableIntStateOf(0)
    private var uiLeftSeekSeq by mutableIntStateOf(0)
    private var uiRightSeekVisible by mutableStateOf(false)
    private var uiRightSeekAccumSec by mutableIntStateOf(0)
    private var uiRightSeekSeq by mutableIntStateOf(0)
    private var uiIsScrubbing by mutableStateOf(false)
    private var uiScrubTargetMs by mutableLongStateOf(-1L)
    private var uiHorizontalScrubVisible by mutableStateOf(false)
    private var uiHorizontalScrubDeltaMs by mutableLongStateOf(0L)
    private var seekSettlingUntilMs: Long = 0L
    private var activeSeekPendingMs: Long = -1L
    private var explicitSwitchResumePosMs: Long = -1L
    private var lastKnownPlaybackPosMs: Long = 0L

    // Long-press 2.0x speed hold state (restores user's speed cleanly on release)
    private var uiLongPress2xActive by mutableStateOf(false)
    private var speedBeforeLongPress: Float = 1.0f

    // Brightness / Volume gesture HUD
    private var uiGestureType by mutableStateOf<String?>(null) // "brightness" | "volume"
    private var uiGestureValue by mutableFloatStateOf(0.5f)
    private var uiGestureSeq by mutableIntStateOf(0)

    // Bottom Sheet control: null | "servers" | "speed" | "quality" | "audio" | "subtitles" | "subtitleStyle"
    private var uiActiveSheet by mutableStateOf<String?>(null)
    private var uiShowDownloadPicker by mutableStateOf(false)
    private var uiDownloadCandidates by mutableStateOf<List<com.ariful.euthopiar.ui.components.DownloadQualityCandidate>>(emptyList())
    private var uiDownloadLoading by mutableStateOf(false)
    private var uiDownloadStatus by mutableStateOf("")
    private var uiDownloadError by mutableStateOf<String?>(null)
    private var uiSubtitleScaleState by mutableFloatStateOf(1.0f)
    private var uiSubtitleColorState by mutableIntStateOf(AndroidColor.WHITE)
    private var uiSubtitleBgDarkState by mutableStateOf(false)

    private var failoverDismissRunnable: Runnable? = null

    private fun currentPlaybackPositionMs(): Long {
        if (isLive) return 0L
        val rawExo = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        return (remuxBaseOffsetMs + rawExo).coerceAtLeast(0L)
    }

    private fun effectiveSeekDurationMs(): Long {
        val exoDur = player?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        return maxOf(exoDur, knownStreamDurationMs)
    }

    private fun captureExactSwitchPositionMs(): Long {
        if (isLive) return 0L
        val exo = player
        val exoPos = currentPlaybackPositionMs()
        if (activeSeekPendingMs >= 0L && System.currentTimeMillis() < seekSettlingUntilMs) {
            return activeSeekPendingMs.coerceAtLeast(0L)
        }
        if (exo != null && (exo.playbackState == Player.STATE_READY || exo.playbackState == Player.STATE_ENDED) && exoPos >= 0L) {
            if (exoPos < 2_000L && lastKnownPlaybackPosMs >= 10_000L && activeSeekPendingMs < 0L) {
                return lastKnownPlaybackPosMs
            }
            return exoPos
        }
        if (explicitSwitchResumePosMs >= 0L) return explicitSwitchResumePosMs
        if (uiCurrentPosMs > 0L) return uiCurrentPosMs
        if (lastKnownPlaybackPosMs > 0L) return lastKnownPlaybackPosMs
        return startPosMs.coerceAtLeast(0L)
    }

    private fun capturePreservedPositionMs(): Long {
        if (isLive) return 0L
        if (explicitSwitchResumePosMs >= 0L) {
            return explicitSwitchResumePosMs
        }
        val now = System.currentTimeMillis()
        if (activeSeekPendingMs >= 0L && (now < seekSettlingUntilMs || (now - lastSeekInvocationAtMs) < 12_000L)) {
            return activeSeekPendingMs.coerceAtLeast(0L)
        }
        val exoPos = currentPlaybackPositionMs()
        if (exoPos > 0L) return exoPos
        return maxOf(
            lastKnownPlaybackPosMs.coerceAtLeast(0L),
            startPosMs.coerceAtLeast(0L)
        )
    }

    private fun captureGestureSeekBasePosMs(): Long {
        if (isLive) return 0L
        if (uiIsScrubbing && uiScrubTargetMs >= 0L) {
            return uiScrubTargetMs.coerceAtLeast(0L)
        }
        val now = System.currentTimeMillis()
        if (activeSeekPendingMs >= 0L && (now < seekSettlingUntilMs || (now - lastSeekInvocationAtMs) < 12_000L)) {
            return activeSeekPendingMs.coerceAtLeast(0L)
        }
        val exo = player
        val livePos = currentPlaybackPositionMs()
        if (exo != null && exo.playbackState == Player.STATE_READY && livePos > 0L) {
            if (livePos < 2_000L && lastKnownPlaybackPosMs >= 4_000L && (now - lastSeekInvocationAtMs) < 4_500L) {
                return maxOf(uiCurrentPosMs, lastKnownPlaybackPosMs).coerceAtLeast(0L)
            }
            return livePos
        }
        return maxOf(livePos, uiCurrentPosMs, lastKnownPlaybackPosMs, startPosMs).coerceAtLeast(0L)
    }

    private fun activateLongPress2xSpeed() {
        if (isLive || uiLocked) return
        val exo = player ?: return
        if (!uiLongPress2xActive) {
            speedBeforeLongPress = uiSpeed
        }
        uiLongPress2xActive = true
        exo.setPlaybackParameters(PlaybackParameters(2.0f))
    }

    private fun deactivateLongPress2xSpeed() {
        if (!uiLongPress2xActive) return
        uiLongPress2xActive = false
        val restore = speedBeforeLongPress.takeIf { it > 0.1f } ?: uiSpeed.takeIf { it > 0.1f } ?: 1.0f
        player?.setPlaybackParameters(PlaybackParameters(restore))
    }

    private val bufferingTimeout: Runnable = Runnable {
        val active = player ?: return@Runnable
        if (active.playbackState == Player.STATE_BUFFERING && !isFinishing && !isDestroyed) {
            val activeUrl = currentActiveUrl()
            val isCloudTranscode = uiTranscodeQuality != null || activeUrl.contains("quality=", true)
            if (isCloudTranscode) {
                revertFromTranscodeQuality()
                return@Runnable
            }
            // Before the first frame plays, only extend briefly if real buffered media duration grew (never on trickle throughput).
            // Once playback has already started mid-movie, allow longer throughput-aware extensions to survive network dips.
            val currentBuffered = active.bufferedPosition.coerceAtLeast(0L)
            val bufferedGrew = currentBuffered > lastBufferedSnapshotMs + 500L
            val isNetworkActive = hasPlayedCurrentServer && StreamingPlaybackCacheManager.isActivelyReceivingBytes(3_000L)
            val hasBackup = !respectUserSelection && currentFallbackIdx + 1 < fallbackUrls.size && prefs.getSettingBoolean("smart_failover", true)
            // Only auto-skip slow auto-selected mirrors before first frame renders; never yank a user-chosen or already-playing server prematurely.
            if (!isLive && !hasPlayedCurrentServer && hasBackup) {
                com.ariful.euthopiar.engine.StreamAcceleratorEngine.recordPlaybackOutcome(activeUrl, success = false)
                advanceToNextFallbackOrError("Slow mirror · switched automatically")
                return@Runnable
            }
            val anyBackupForRecovery = currentFallbackIdx + 1 < fallbackUrls.size && prefs.getSettingBoolean("smart_failover", true)
            val maxExtensions = when {
                hasPlayedCurrentServer && anyBackupForRecovery -> 3
                hasPlayedCurrentServer -> 5
                respectUserSelection -> 2
                else -> 2
            }
            if ((bufferedGrew || isNetworkActive) && bufferingExtensionCount < maxExtensions) {
                lastBufferedSnapshotMs = currentBuffered
                bufferingExtensionCount++
                uiHandler.postDelayed(bufferingTimeout, if (hasPlayedCurrentServer) 6_000L else 4_500L)
                return@Runnable
            }
            val preserved = capturePreservedPositionMs()
            if (preserved > 0L) startPosMs = preserved
            if (isOfflinePlayback || isLocalOfflineUrl(activeUrl)) {
                showPlaybackError("Unable to read this offline file. It may be incomplete or corrupted.")
                return@Runnable
            }
            if (!isLive && !active.isCurrentMediaItemSeekable && activeSeekPendingMs >= 4_000L && !activeUrl.contains("remux=1", true)) {
                if (performServerRemuxSeek(preserved, allowSeekRescue = true)) return@Runnable
            }
            val isLocalProxy = activeUrl.contains("127.0.0.1:", true)
            val canFailoverOnTimeout = hasBackup || anyBackupForRecovery
            if (isLive && canFailoverOnTimeout) {
                com.ariful.euthopiar.engine.StreamAcceleratorEngine.recordPlaybackOutcome(activeUrl, success = false)
                advanceToNextFallbackOrError("Live stream stalled · switching backup")
                return@Runnable
            }
            if (isLive && !canFailoverOnTimeout && inPlaceReconnectCount < 2) {
                inPlaceReconnectCount++
                uiFailoverMsg = "Reconnecting live stream…"
                uiHandler.removeCallbacks(failoverDismissRunnable ?: Runnable {})
                startPlaybackUrl(activeUrl)
                return@Runnable
            }
            // Silent switch: when a backup mirror exists, try at most 1 fast in-place reconnect before switching mirrors seamlessly
            val maxInPlaceReconnects = if (canFailoverOnTimeout) 1 else 2
            if (!isLive && (hasPlayedCurrentServer || isLocalProxy) && inPlaceReconnectCount < maxInPlaceReconnects) {
                inPlaceReconnectCount++
                if (activeUrl.contains("remux=1", true) && preserved >= 1_500L && performServerRemuxSeek(preserved)) {
                    return@Runnable
                }
                startPlaybackUrl(activeUrl)
                return@Runnable
            }
            if (!canFailoverOnTimeout && !proxyRelayAttempted && tryProxyRelayForCurrentServer("Buffering timed out")) return@Runnable
            if (canFailoverOnTimeout) {
                com.ariful.euthopiar.engine.StreamAcceleratorEngine.recordPlaybackOutcome(activeUrl, success = false)
                advanceToNextFallbackOrError("Switched to faster mirror")
            } else {
                showPlaybackError("Playback timed out. Check your connection or switch servers.")
            }
        }
    }

    private val telemetryTicker = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed) {
                val active = player
                if (active != null) {
                    val livePos = currentPlaybackPositionMs()
                    val now = System.currentTimeMillis()
                    val pending = activeSeekPendingMs
                    if (pending >= 0L) {
                        val diff = abs(livePos - pending)
                        val seekElapsed = (now - lastSeekInvocationAtMs).coerceAtLeast(0L)
                        val snappedBackToOrigin = pending >= 4_000L && livePos < 1_500L
                        val landedClose = !snappedBackToOrigin && (
                            diff <= 1_800L ||
                                (diff <= 4_500L && now >= seekSettlingUntilMs && active.playbackState == Player.STATE_READY)
                            )
                        if (landedClose) {
                            activeSeekPendingMs = -1L
                            lastKnownPlaybackPosMs = livePos
                        } else if (snappedBackToOrigin &&
                            seekElapsed >= 1_800L &&
                            active.playbackState == Player.STATE_READY &&
                            !currentActiveUrl().contains("remux=1", true) &&
                            performServerRemuxSeek(pending, allowSeekRescue = true)
                        ) {
                            uiHandler.postDelayed(this, 350L)
                            return
                        } else if (seekElapsed >= 12_000L) {
                            activeSeekPendingMs = -1L
                            if (livePos >= 2_000L || pending < 4_000L) {
                                lastKnownPlaybackPosMs = livePos
                            }
                        }
                    } else if (livePos > 0L) {
                        lastKnownPlaybackPosMs = livePos
                    }
                    if (!uiIsScrubbing) {
                        val activePending = activeSeekPendingMs
                        uiCurrentPosMs = if (activePending >= 0L) {
                            activePending
                        } else {
                            livePos
                        }
                    }
                    val exoDur = active.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                    if (exoDur > 0L) knownStreamDurationMs = exoDur
                    uiDurationMs = maxOf(exoDur, knownStreamDurationMs)
                    uiBufferedPosMs = (remuxBaseOffsetMs + active.bufferedPosition.coerceAtLeast(0L)).coerceAtLeast(0L)
                    uiIsPlaying = active.isPlaying
                    if (uiErrorMsg == null && !uiProviderDiscovery) {
                        uiIsBuffering = active.playbackState == Player.STATE_BUFFERING
                    }
                    uiThroughputKbps = StreamingPlaybackCacheManager.currentThroughputKbps
                    val isEpisode = !isLive && seasonNumber > 0 && episodeNumber > 0
                    val nowElapsed = android.os.SystemClock.elapsedRealtime()
                    val deltaMs = if (lastTickerElapsedMs > 0L) (nowElapsed - lastTickerElapsedMs).coerceIn(0L, 1_500L) else 0L
                    lastTickerElapsedMs = nowElapsed

                    // Real AniSkip / IntroDB skip segment detection (with fallback to user offsets only if API returned nothing)
                    val realIntro = skipSegments.intro
                    val realOutro = skipSegments.outro
                    val realRecap = skipSegments.recap
                    val autoSkipOn = prefs.getSettingBoolean("auto_skip_intro", false)

                    val matchedSeg: SkipSegment? = when {
                        !isEpisode || uiPipMode -> null
                        realIntro != null && !skipIntroDismissed && uiCurrentPosMs in realIntro.startMs..(realIntro.endMs - 1_500L) -> realIntro
                        realRecap != null && !skipIntroDismissed && uiCurrentPosMs in realRecap.startMs..(realRecap.endMs - 1_500L) -> realRecap
                        realOutro != null && !skipOutroDismissed && uiCurrentPosMs in realOutro.startMs..(realOutro.endMs - 1_500L) -> realOutro
                        else -> null
                    }
                    if (matchedSeg != null) {
                        activeSkipSegment = matchedSeg
                        uiSkipTargetMs = matchedSeg.endMs
                        uiSkipPillSource = matchedSeg.source
                        uiSkipPillLabel = when (matchedSeg.type) {
                            "outro" -> "Skip Outro"
                            "recap" -> "Skip Recap"
                            else -> "Skip Intro"
                        }
                        if (autoSkipOn && matchedSeg.type == "intro" && !autoSkippedIntroOnce) {
                            autoSkippedIntroOnce = true
                            skipIntroDismissed = true
                            uiShowSkipIntro = false
                            performSeekToPositionMs(matchedSeg.endMs)
                        } else {
                            uiShowSkipIntro = true
                        }
                    } else {
                        val introSec = prefs.getSettingInt("intro_duration_sec", 85).coerceIn(15, 240) * 1_000L
                        val outroSec = prefs.getSettingInt("outro_duration_sec", 90).coerceIn(30, 180) * 1_000L
                        val inFallbackIntro = realIntro == null && isEpisode && !skipIntroDismissed && !uiPipMode &&
                            uiCurrentPosMs in 20_000L..(20_000L + introSec + 25_000L)
                        val fallbackOutroStartMs = (uiDurationMs - outroSec).coerceAtLeast(120_000L)
                        val inFallbackOutro = realOutro == null && isEpisode && !skipOutroDismissed && !uiPipMode &&
                            uiDurationMs > 300_000L && uiCurrentPosMs in fallbackOutroStartMs..(uiDurationMs - 14_000L)
                        when {
                            inFallbackIntro -> {
                                activeSkipSegment = null
                                uiSkipPillLabel = "Skip Intro"
                                uiSkipPillSource = ""
                                uiSkipTargetMs = 20_000L + introSec
                                if (autoSkipOn && !autoSkippedIntroOnce) {
                                    autoSkippedIntroOnce = true
                                    skipIntroDismissed = true
                                    uiShowSkipIntro = false
                                    performSeekToPositionMs(uiSkipTargetMs)
                                } else {
                                    uiShowSkipIntro = true
                                }
                            }
                            inFallbackOutro -> {
                                activeSkipSegment = null
                                uiSkipPillLabel = "Skip Outro"
                                uiSkipPillSource = ""
                                uiSkipTargetMs = uiDurationMs
                                uiShowSkipIntro = true
                            }
                            else -> {
                                activeSkipSegment = null
                                uiShowSkipIntro = false
                            }
                        }
                    }

                    // Preload next episode streams & optionally auto-download it while watching (50% mark or last 3 minutes)
                    val remainingMs = if (uiDurationMs > 0L) (uiDurationMs - uiCurrentPosMs).coerceAtLeast(0L) else Long.MAX_VALUE
                    if (isEpisode &&
                        !isOfflinePlayback &&
                        !nextEpPreloadTriggered &&
                        uiDurationMs > 180_000L &&
                        (uiCurrentPosMs >= uiDurationMs / 2L || remainingMs <= 180_000L)
                    ) {
                        nextEpPreloadTriggered = true
                        preloadNextEpisodeInBackground()
                    }

                    // In-player 10-second Next Episode Auto-Countdown card in the final 16s
                    // (or after a real outro ends) so Skip Outro stays visible during credits
                    val pastRealOutro = realOutro != null &&
                        realOutro.endMs < uiDurationMs - 20_000L &&
                        uiCurrentPosMs >= realOutro.endMs - 1_500L &&
                        remainingMs <= 30_000L
                    val inNextWindow = isEpisode &&
                        !uiPipMode &&
                        !nextEpCancelled &&
                        !nextEpLaunched &&
                        uiDurationMs > 180_000L &&
                        (remainingMs <= 16_000L || pastRealOutro)
                    if (inNextWindow) {
                        if (!uiShowNextEpCard) {
                            uiShowNextEpCard = true
                            uiNextEpCountdownSec = 10
                            nextEpCountdownAccumMs = 0L
                        } else if (active.isPlaying) {
                            nextEpCountdownAccumMs += deltaMs
                            if (nextEpCountdownAccumMs >= 1_000L) {
                                val dec = (nextEpCountdownAccumMs / 1_000L).toInt()
                                nextEpCountdownAccumMs -= dec * 1_000L
                                val nextSec = (uiNextEpCountdownSec - dec).coerceAtLeast(0)
                                uiNextEpCountdownSec = nextSec
                                if (nextSec == 0) {
                                    launchNextEpisode()
                                }
                            }
                        }
                    } else if (uiShowNextEpCard && remainingMs > 25_000L && !pastRealOutro) {
                        uiShowNextEpCard = false
                        uiNextEpCountdownSec = 10
                        nextEpCountdownAccumMs = 0L
                    }
                }
                uiHandler.postDelayed(this, 350L)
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StreamingPlaybackCacheManager.warmCacheAsync(applicationContext)

        prefs = AppPreferences(this)
        subtitleScale = (prefs.getSettingInt("subtitle_size", 18).coerceIn(12, 32) / 18f)
        uiSubtitleScaleState = subtitleScale
        subtitleForeground = when (prefs.getSettingString("subtitle_color", "WHITE").uppercase()) {
            "WARM_CREAM", "CREAM" -> AndroidColor.parseColor("#FFF4D6")
            "YELLOW" -> AndroidColor.parseColor("#FACC15")
            "CYAN" -> AndroidColor.parseColor("#38BDF8")
            "GREEN" -> AndroidColor.parseColor("#4ADE80")
            "ROSE", "PINK" -> AndroidColor.parseColor("#FFB8CE")
            else -> AndroidColor.WHITE
        }
        uiSubtitleColorState = subtitleForeground
        val savedBgEnabled = prefs.getSettingBoolean("subtitle_background_enabled", false)
        val savedBgStyle = prefs.getSettingString("subtitle_bg_style", "NONE").uppercase()
        val savedBgOpacity = prefs.getSettingInt("subtitle_bg_opacity", 60).coerceIn(15, 95)
        val effectiveBgStyle = if (savedBgStyle != "NONE") savedBgStyle else if (savedBgEnabled) "SOFT_PILL" else "NONE"
        subtitleBackground = when (effectiveBgStyle) {
            "SOFT_PILL", "GLASS_PILL", "SOLID_BOX" -> {
                val alpha = ((savedBgOpacity / 100f) * 255f).toInt().coerceIn(38, 245)
                AndroidColor.argb(alpha, 10, 10, 14)
            }
            else -> AndroidColor.TRANSPARENT
        }
        uiSubtitleBgDarkState = effectiveBgStyle != "NONE"
        val offsetFraction = prefs.getSettingInt("subtitle_vertical_offset_pct", 6).coerceIn(0, 25) / 100f
        subtitleBottomPadding = when (prefs.getSettingString("subtitle_v_pos", "BOTTOM").uppercase()) {
            "TOP" -> (0.80f - offsetFraction * 0.4f).coerceIn(0.60f, 0.88f)
            "LOWER_THIRD" -> (0.20f + offsetFraction * 0.5f).coerceIn(0.14f, 0.42f)
            else -> offsetFraction.coerceIn(0.03f, 0.28f)
        }
        isLive = intent.getBooleanExtra("EXTRA_IS_LIVE", false)
        requestedOrientation = if (isLive && !uiLiveFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        if (isLive && !uiLiveFullscreen) {
            controller.show(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }

        uiLiveEventId = intent.getStringExtra("EXTRA_LIVE_EVENT_ID").orEmpty()
        uiLiveTeamA = intent.getStringExtra("EXTRA_LIVE_TEAM_A").orEmpty()
        uiLiveTeamB = intent.getStringExtra("EXTRA_LIVE_TEAM_B").orEmpty()
        uiLiveFlagA = intent.getStringExtra("EXTRA_LIVE_FLAG_A").orEmpty()
        uiLiveFlagB = intent.getStringExtra("EXTRA_LIVE_FLAG_B").orEmpty()
        uiLiveImageUrl = intent.getStringExtra("EXTRA_LIVE_IMAGE_URL").orEmpty()
        uiLiveLeague = intent.getStringExtra("EXTRA_LIVE_LEAGUE").orEmpty()
        uiLiveCategory = intent.getStringExtra("EXTRA_LIVE_CATEGORY").orEmpty()
        uiLiveStartMs = intent.getLongExtra("EXTRA_LIVE_START_MS", 0L)
        uiLiveEndMs = intent.getLongExtra("EXTRA_LIVE_END_MS", 0L)
        if (isLive) {
            uiLiveMatchEvents = AvoRepository.cachedMergedLiveEvents
        }

        providerDiscoveryMode = intent.getBooleanExtra("EXTRA_PROVIDER_DISCOVERY", false)
        capturedFromCacheMode = intent.getBooleanExtra("EXTRA_CAPTURED_PROVIDER", false)
        uiProviderDiscovery = providerDiscoveryMode
        streamUrl = intent.getStringExtra("EXTRA_URL") ?: intent.dataString.orEmpty()
        streamTitle = intent.getStringExtra("EXTRA_TITLE") ?: "AVOPLAY Player"
        streamFormatHint = intent.getStringExtra("EXTRA_FORMAT").orEmpty()
        primaryFormatHint = streamFormatHint
        primaryProviderName = intent.getStringExtra("EXTRA_PROVIDER_NAME").orEmpty()
        primaryProviderLanguage = intent.getStringExtra("EXTRA_PRIMARY_SERVER_LANGUAGE").orEmpty()
        isOfflinePlayback = intent.getBooleanExtra("EXTRA_IS_OFFLINE", false) || isLocalOfflineUrl(streamUrl)
        respectUserSelection = isOfflinePlayback || intent.getBooleanExtra("EXTRA_RESPECT_USER_SELECTION", true)
        skipBgDiscovery = isOfflinePlayback || intent.getBooleanExtra("EXTRA_SKIP_BG_DISCOVERY", false)
        val launchPayload = PlayerLaunchPayloadCache.peek(intent.getStringExtra(PlayerLaunchPayloadCache.EXTRA_PAYLOAD_ID))
        val rawFallbackFormats = launchPayload?.fallbackFormats ?: intent.getStringArrayListExtra("EXTRA_FALLBACK_FORMATS") ?: emptyList()
        val rawFallbackProviderNames = launchPayload?.fallbackProviderNames ?: intent.getStringArrayListExtra("EXTRA_FALLBACK_PROVIDER_NAMES") ?: emptyList()
        val rawFallbackProviderLanguages = launchPayload?.fallbackServerLanguages ?: intent.getStringArrayListExtra("EXTRA_FALLBACK_SERVER_LANGUAGES") ?: emptyList()
        startPosMs = intent.getLongExtra("EXTRA_START_POS_MS", 0L).coerceAtLeast(0L)
        val rawFallbackUrls = launchPayload?.fallbackUrls ?: intent.getStringArrayListExtra("EXTRA_FALLBACK_URLS") ?: emptyList()
        @Suppress("DEPRECATION")
        val rawFallbackHeaderBundles = launchPayload?.fallbackHeaderBundles ?: intent.getParcelableArrayListExtra<Bundle>("EXTRA_FALLBACK_HEADER_BUNDLES") ?: arrayListOf()

        // Parse primary & fallback ClearKey DRM configurations
        primaryDrm = parseDrmFromIntent(
            type = intent.getStringExtra("EXTRA_DRM_TYPE"),
            licenseUrl = intent.getStringExtra("EXTRA_DRM_LICENSE_URL"),
            ckBundle = intent.getBundleExtra("EXTRA_DRM_CLEAR_KEYS")
        )
        val rawFallbackDrms = (launchPayload?.fallbackDrmJsons ?: intent.getStringArrayListExtra("EXTRA_FALLBACK_DRM_JSONS") ?: emptyList()).map { jsonRaw ->
            parseDrmJson(jsonRaw)
        }

        // Keep URLs, format hints, provider labels, language tags, header bundles, and ClearKey DRM configs strictly aligned by index
        val seenFallbackUrls = HashSet<String>()
        val alignedUrls = ArrayList<String>(rawFallbackUrls.size)
        val alignedFormats = ArrayList<String>(rawFallbackUrls.size)
        val alignedNames = ArrayList<String>(rawFallbackUrls.size)
        val alignedLangs = ArrayList<String>(rawFallbackUrls.size)
        val alignedHeaders = ArrayList<Bundle>(rawFallbackUrls.size)
        val alignedDrms = ArrayList<LiveDrmConfig?>(rawFallbackUrls.size)
        rawFallbackUrls.forEachIndexed { idx, candidateUrl ->
            val clean = candidateUrl.trim()
            if (clean.isNotEmpty() && seenFallbackUrls.add(clean)) {
                alignedUrls.add(clean)
                alignedFormats.add(rawFallbackFormats.getOrNull(idx).orEmpty())
                alignedNames.add(rawFallbackProviderNames.getOrNull(idx).orEmpty())
                alignedLangs.add(rawFallbackProviderLanguages.getOrNull(idx).orEmpty())
                alignedHeaders.add(rawFallbackHeaderBundles.getOrNull(idx) ?: Bundle())
                alignedDrms.add(rawFallbackDrms.getOrNull(idx))
            }
        }
        if (isOfflinePlayback) {
            fallbackUrls = emptyList()
            fallbackFormatHints = emptyList()
            fallbackProviderNames = emptyList()
            fallbackProviderLanguages = emptyList()
            fallbackHeaderBundles = arrayListOf()
            fallbackDrms = emptyList()
        } else {
            fallbackUrls = alignedUrls
            fallbackFormatHints = alignedFormats
            fallbackProviderNames = alignedNames
            fallbackProviderLanguages = alignedLangs
            fallbackHeaderBundles = alignedHeaders
            fallbackDrms = alignedDrms
        }

        mediaId = intent.getIntExtra("EXTRA_MEDIA_ID", 0)
        mediaTypeRaw = intent.getStringExtra("EXTRA_MEDIA_TYPE") ?: "movie"
        mediaTitle = intent.getStringExtra("EXTRA_MEDIA_TITLE") ?: streamTitle
        mediaImdbId = intent.getStringExtra("EXTRA_IMDB_ID")?.takeIf { it.startsWith("tt", true) }
        mediaReleaseDate = intent.getStringExtra("EXTRA_RELEASE_DATE")?.ifBlank { null }
        posterPath = intent.getStringExtra("EXTRA_POSTER_PATH")
        backdropPath = intent.getStringExtra("EXTRA_BACKDROP_PATH")
        seasonNumber = intent.getIntExtra("EXTRA_SEASON_NUM", 0)
        episodeNumber = intent.getIntExtra("EXTRA_EPISODE_NUM", 0)
        episodeTitle = intent.getStringExtra("EXTRA_EPISODE_TITLE")

        if (mediaId > 0 && !isLive) {
            val progressKey = if (MediaType.from(mediaTypeRaw) == MediaType.TV) {
                "tv:$mediaId:s${seasonNumber.coerceAtLeast(1)}e${episodeNumber.coerceAtLeast(1)}"
            } else {
                "movie:$mediaId"
            }
            val savedItem = prefs.getContinueWatching().firstOrNull { it.key == progressKey }
            val savedMs = savedItem?.effectiveTimeMs ?: 0L
            if (savedMs > 0L) {
                startPosMs = savedMs
            }
            if (mediaImdbId.isNullOrBlank()) mediaImdbId = savedItem?.imdbId
            if (mediaReleaseDate.isNullOrBlank()) mediaReleaseDate = savedItem?.releaseDate
        }
        if (startPosMs > 0L && !isLive) {
            lastKnownPlaybackPosMs = startPosMs
            uiCurrentPosMs = startPosMs
        }

        val extraRuntimeMin = intent.getIntExtra("EXTRA_RUNTIME_MINUTES", 0)
        if (extraRuntimeMin > 0 && !isLive) {
            expectedRuntimeMs = extraRuntimeMin * 60_000L
        }

        if (mediaId > 0 && !isLive && !isOfflinePlayback) {
            val reqType = MediaType.from(mediaTypeRaw)
            val reqMediaId = mediaId
            val reqSeason = seasonNumber.coerceAtLeast(1)
            val reqEp = episodeNumber.coerceAtLeast(1)
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    var runtimeMin = 0
                    if (reqType == MediaType.TV) {
                        val seasonInfo = lazyLiveRepository.getSeasonDetails(reqMediaId, reqSeason)
                        runtimeMin = seasonInfo.episodes.firstOrNull { it.episodeNumber == reqEp }?.runtime ?: 0
                    }
                    if (runtimeMin <= 0) {
                        runtimeMin = lazyLiveRepository.getMediaDetails(reqMediaId, reqType)?.runtime ?: 0
                    }
                    if (runtimeMin > 0) {
                        expectedRuntimeMs = runtimeMin * 60_000L
                    }
                }
            }
        }

        (launchPayload?.primaryHeaders ?: intent.getBundleExtra("EXTRA_HEADERS"))?.let { bundle ->
            for (key in bundle.keySet()) {
                bundle.getString(key)?.let {
                    customHeaders[key] = it
                    primaryHeaders[key] = it
                }
            }
        }

        val subUrls = launchPayload?.subtitleUrls ?: intent.getStringArrayListExtra("EXTRA_SUBTITLE_URLS") ?: emptyList()
        val subLabels = launchPayload?.subtitleLabels ?: intent.getStringArrayListExtra("EXTRA_SUBTITLE_LABELS") ?: emptyList()
        val subLangs = launchPayload?.subtitleLangs ?: intent.getStringArrayListExtra("EXTRA_SUBTITLE_LANGS") ?: emptyList()
        val resolvedSubUrls: List<String>
        val resolvedSubLabels: List<String>
        val resolvedSubLangs: List<String>
        if (subUrls.isEmpty() && isOfflinePlayback) {
            val localVideoFile = runCatching {
                val parsed = Uri.parse(streamUrl)
                if (parsed.scheme.equals("file", true)) parsed.path?.let { java.io.File(it) }
                else java.io.File(streamUrl)
            }.getOrNull()
            val synced = if (localVideoFile != null && localVideoFile.exists()) {
                runCatching {
                    UniversalDownloadEngine.getInstance(applicationContext).findLocalSubtitlesForVideo(localVideoFile)
                }.getOrDefault(emptyList())
            } else emptyList()
            resolvedSubUrls = synced.map { it.url }
            resolvedSubLabels = synced.map { it.label }
            resolvedSubLangs = synced.map { it.language }
        } else {
            resolvedSubUrls = subUrls
            resolvedSubLabels = subLabels
            resolvedSubLangs = subLangs
        }
        subtitleConfigs = resolvedSubUrls.mapIndexedNotNull { idx, subUrl ->
            val trimmedSub = subUrl.trim()
            if (trimmedSub.isBlank() ||
                (!trimmedSub.startsWith("http://", true) &&
                    !trimmedSub.startsWith("https://", true) &&
                    !trimmedSub.startsWith("file://", true) &&
                    !trimmedSub.startsWith("content://", true))
            ) {
                return@mapIndexedNotNull null
            }
            val mime = when {
                trimmedSub.contains(".srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
                trimmedSub.contains(".ass", ignoreCase = true) || trimmedSub.contains(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
                else -> MimeTypes.TEXT_VTT
            }
            runCatching {
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(trimmedSub))
                    .setMimeType(mime)
                    .setLabel(resolvedSubLabels.getOrNull(idx) ?: "Subtitle ${idx + 1}")
                    .setLanguage(resolvedSubLangs.getOrNull(idx) ?: "en")
                    .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
            }.getOrNull()
        }
        uiHasSubtitles = subtitleConfigs.isNotEmpty()
        uiPreferredQualityPref = intent.getStringExtra("EXTRA_PREFERRED_QUALITY")?.takeIf { it.isNotBlank() }
            ?: prefs.getPreferredQuality()
        refreshUiMirrorInfo()

        buildLayout()
        ensurePlayerInitialized()
        if (providerDiscoveryMode && streamUrl.isBlank()) {
            beginProviderDiscovery()
        } else {
            initPlayer()
            if (!isLive && !isOfflinePlayback && mediaId > 0 && !skipBgDiscovery && fallbackUrls.isEmpty() && liveMirrorDiscoveryJob?.isActive != true) {
                startBackgroundMirrorDiscovery()
            }
        }
        if (!isLive && episodeNumber > 0 && seasonNumber > 0) {
            loadSkipSegmentsAsync()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (uiActiveSheet != null) {
                    uiActiveSheet = null
                    return
                }
                if (uiLocked) {
                    uiUnlockHintVisible = true
                    return
                }
                if (isLive && uiLiveFullscreen) {
                    setLiveFullscreenMode(false)
                    return
                }
                saveCurrentProgress()
                finish()
            }
        })
    }

    private fun beginProviderDiscovery() {
        val target = ServerPickerTarget(
            item = com.ariful.euthopiar.data.MediaItem(
                id = mediaId,
                mediaType = MediaType.from(mediaTypeRaw),
                title = mediaTitle,
                posterPath = posterPath,
                backdropPath = backdropPath,
                releaseDate = intent.getStringExtra("EXTRA_RELEASE_DATE").orEmpty(),
                originalLanguage = intent.getStringExtra("EXTRA_ORIGINAL_LANGUAGE").orEmpty().ifBlank { "en" },
                imdbId = intent.getStringExtra("EXTRA_IMDB_ID")?.takeIf { it.startsWith("tt", true) },
                genreIds = intent.getIntegerArrayListExtra("EXTRA_GENRE_IDS")?.toList().orEmpty()
            ),
            seasonNumber = seasonNumber.takeIf { it > 0 },
            episodeNumber = episodeNumber.takeIf { it > 0 },
            episodeTitle = episodeTitle,
            initialTimeSec = startPosMs / 1000L
        )
        val preferredQuality = intent.getStringExtra("EXTRA_PREFERRED_QUALITY") ?: prefs.getPreferredQuality()
        StreamingPlaybackCacheManager.setActivePlaybackStreaming(true)
        providerDiscoveryJob = lifecycleScope.launch {
            val selection = try {
                withContext(Dispatchers.IO) {
                    resolveBestAutoplayStream(
                        repository = lazyLiveRepository,
                        target = target,
                        preferredQuality = preferredQuality,
                        initialSourceTimeoutMs = 8_500L,
                        preferHindi = prefs.getSettingBoolean("default_prefer_hindi_dual", true)
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                null
            }
            if (isFinishing || isDestroyed) return@launch
            if (selection == null) {
                StreamingPlaybackCacheManager.setActivePlaybackStreaming(false)
                uiProviderDiscovery = false
                showPlaybackError("No playable stream was found for this title. Tap Retry or choose another server.")
                return@launch
            }
            val selected = selection.selected
            val alternatives = selection.sources.filter { it.url.isNotBlank() && it.url != selected.url }.distinctBy { it.url }
            streamUrl = selected.url
            streamFormatHint = selected.format
            primaryFormatHint = selected.format
            primaryProviderName = formatProviderDisplayLabel(selected)
            primaryProviderLanguage = selected.audioLanguage
            customHeaders.clear()
            primaryHeaders.clear()
            selected.headers.forEach { (k, v) ->
                customHeaders[k] = v
                primaryHeaders[k] = v
            }
            if (prefs.getSettingBoolean("external_subtitles", true) && subtitleConfigs.isEmpty() && selection.subtitles.isNotEmpty()) {
                subtitleConfigs = selection.subtitles.mapIndexedNotNull { idx, sub ->
                    val trimmedSub = sub.url.trim()
                    if (trimmedSub.isBlank() ||
                        (!trimmedSub.startsWith("http://", true) &&
                            !trimmedSub.startsWith("https://", true) &&
                            !trimmedSub.startsWith("file://", true) &&
                            !trimmedSub.startsWith("content://", true))
                    ) {
                        return@mapIndexedNotNull null
                    }
                    val mime = when {
                        trimmedSub.contains(".srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
                        trimmedSub.contains(".ass", ignoreCase = true) || trimmedSub.contains(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
                        else -> MimeTypes.TEXT_VTT
                    }
                    runCatching {
                        MediaItem.SubtitleConfiguration.Builder(Uri.parse(trimmedSub))
                            .setMimeType(mime)
                            .setLabel(sub.label.ifBlank { "Subtitle ${idx + 1}" })
                            .setLanguage(sub.language.ifBlank { "en" })
                            .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                            .build()
                    }.getOrNull()
                }
                uiHasSubtitles = subtitleConfigs.isNotEmpty()
            }
            fallbackUrls = alternatives.map { it.url }
            fallbackFormatHints = ArrayList(alternatives.map { it.format })
            fallbackProviderNames = ArrayList(alternatives.map { formatProviderDisplayLabel(it) })
            fallbackProviderLanguages = ArrayList(alternatives.map { it.audioLanguage })
            fallbackHeaderBundles = ArrayList(alternatives.map { source ->
                Bundle().apply { source.headers.forEach { (key, value) -> putString(key, value) } }
            })
            // Start direct HTTP/HLS/MP4 streams immediately in ExoPlayer (already ranked/probed in resolveBestAutoplayStream)
            // instead of running a duplicate blocking beginServerHealthCheck() round-trip.
            val isDirectHttpSelected = !isP2pStreamUrl(selected.url) && selected.url.startsWith("http", ignoreCase = true)
            respectUserSelection = selected.isReachable == true || isDirectHttpSelected || alternatives.isEmpty()
            uiProviderDiscovery = false
            refreshUiMirrorInfo()
            initPlayer()
            if (!isLive && !isOfflinePlayback && mediaId > 0 && !skipBgDiscovery && alternatives.size < 5 && liveMirrorDiscoveryJob?.isActive != true) {
                if (alternatives.isEmpty()) {
                    startBackgroundMirrorDiscovery(target)
                } else {
                    lifecycleScope.launch {
                        kotlinx.coroutines.delay(4_000L)
                        if (!isFinishing && !isDestroyed && liveMirrorDiscoveryJob?.isActive != true) {
                            startBackgroundMirrorDiscovery(target)
                        }
                    }
                }
            }
        }
    }

    private fun buildCurrentDiscoveryTarget(): ServerPickerTarget? {
        if (isLive || mediaId <= 0) return null
        return ServerPickerTarget(
            item = com.ariful.euthopiar.data.MediaItem(
                id = mediaId,
                mediaType = MediaType.from(mediaTypeRaw),
                title = mediaTitle.ifBlank { streamTitle },
                posterPath = posterPath,
                backdropPath = backdropPath,
                releaseDate = mediaReleaseDate ?: intent.getStringExtra("EXTRA_RELEASE_DATE").orEmpty(),
                genreIds = intent.getIntegerArrayListExtra("EXTRA_GENRE_IDS")?.toList().orEmpty(),
                originalLanguage = intent.getStringExtra("EXTRA_ORIGINAL_LANGUAGE").orEmpty().ifBlank { "en" },
                imdbId = mediaImdbId ?: intent.getStringExtra("EXTRA_IMDB_ID")?.takeIf { it.startsWith("tt", true) }
            ),
            seasonNumber = seasonNumber.takeIf { it > 0 },
            episodeNumber = episodeNumber.takeIf { it > 0 },
            episodeTitle = episodeTitle,
            initialTimeSec = startPosMs / 1000L
        )
    }

    private fun formatProviderDisplayLabel(src: StreamSource): String {
        val baseName = if (Regex("(?:plavio|palvio)(?:[\\s._-]*hd)?", RegexOption.IGNORE_CASE).containsMatchIn("${src.providerName} ${src.id}")) {
            "PLAVIO HD"
        } else {
            src.providerName
        }
        val langTag = src.audioLanguage.takeIf { it.isNotBlank() && !it.equals("Original", true) }
        return listOfNotNull(baseName, src.quality.takeIf { it.isNotBlank() }, langTag).joinToString(" · ")
    }

    private fun startBackgroundMirrorDiscovery(explicitTarget: ServerPickerTarget? = null) {
        if (isLive || isOfflinePlayback || isLocalOfflineUrl(streamUrl)) return
        val target = explicitTarget ?: buildCurrentDiscoveryTarget() ?: return
        liveMirrorDiscoveryJob?.cancel()
        val isAnimeDiscoveryTarget = AvoRepository.isLikelyAnimeTarget(
            target.item.genreIds,
            target.item.originalLanguage,
            target.item.title
        )
        liveMirrorDiscoveryJob = lifecycleScope.launch(Dispatchers.IO) {
            try {
                withTimeoutOrNull(16_000L) {
                    lazyLiveRepository.resolveStreamsProgressive(target).collect { batch ->
                        val candidates = batch.sources.filter { src ->
                            src.url.isNotBlank() &&
                                !src.isP2P &&
                                !isP2pStreamUrl(src.url) &&
                                AvoRepository.isAllowedStreamLanguage(src, isAnimeDiscoveryTarget, target.item.originalLanguage)
                        }
                        if (candidates.isEmpty() && batch.subtitles.isEmpty()) return@collect
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            mergeDiscoveredMirrors(candidates, batch.subtitles)
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
            }
        }
    }

    private fun mergeDiscoveredMirrors(
        candidates: List<StreamSource>,
        discoveredSubs: List<com.ariful.euthopiar.data.SubtitleTrack>
    ) {
        val existingUrls = HashSet<String>().apply {
            if (streamUrl.isNotBlank()) add(streamUrl.trim())
            fallbackUrls.forEach { add(it.trim()) }
        }
        val fresh = candidates.filter { src ->
            val clean = src.url.trim()
            clean.isNotBlank() && existingUrls.add(clean)
        }
        if (fresh.isNotEmpty()) {
            val nextUrls = ArrayList(fallbackUrls)
            val nextFormats = ArrayList(fallbackFormatHints)
            val nextNames = ArrayList(fallbackProviderNames)
            val nextLangs = ArrayList(fallbackProviderLanguages)
            val nextBundles = ArrayList(fallbackHeaderBundles)
            val nextDrms = ArrayList(fallbackDrms)
            fresh.forEach { src ->
                nextUrls.add(src.url.trim())
                nextFormats.add(src.format)
                nextNames.add(formatProviderDisplayLabel(src))
                nextLangs.add(src.audioLanguage)
                nextBundles.add(Bundle().apply { src.headers.forEach { (k, v) -> putString(k, v) } })
                nextDrms.add(null)
            }
            fallbackUrls = nextUrls
            fallbackFormatHints = nextFormats
            fallbackProviderNames = nextNames
            fallbackProviderLanguages = nextLangs
            fallbackHeaderBundles = nextBundles
            fallbackDrms = nextDrms
            refreshUiMirrorInfo()
        }
        if (prefs.getSettingBoolean("external_subtitles", true) && subtitleConfigs.isEmpty() && discoveredSubs.isNotEmpty()) {
            subtitleConfigs = discoveredSubs.mapIndexedNotNull { idx, sub ->
                val trimmedSub = sub.url.trim()
                if (trimmedSub.isBlank() ||
                    (!trimmedSub.startsWith("http://", true) &&
                        !trimmedSub.startsWith("https://", true) &&
                        !trimmedSub.startsWith("file://", true) &&
                        !trimmedSub.startsWith("content://", true))
                ) {
                    return@mapIndexedNotNull null
                }
                val mime = when {
                    trimmedSub.contains(".srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
                    trimmedSub.contains(".ass", ignoreCase = true) || trimmedSub.contains(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
                    else -> MimeTypes.TEXT_VTT
                }
                runCatching {
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(trimmedSub))
                        .setMimeType(mime)
                        .setLabel(sub.label.ifBlank { "Subtitle ${idx + 1}" })
                        .setLanguage(sub.language.ifBlank { "en" })
                        .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                        .build()
                }.getOrNull()
            }
            uiHasSubtitles = subtitleConfigs.isNotEmpty()
        }
    }

    private fun parseDrmFromIntent(type: String?, licenseUrl: String?, ckBundle: Bundle?): LiveDrmConfig? {
        val clearKeys = mutableMapOf<String, String>()
        if (ckBundle != null) {
            for (k in ckBundle.keySet()) {
                val v = ckBundle.getString(k)?.trim().orEmpty()
                if (k.isNotBlank() && v.isNotBlank()) clearKeys[k.trim()] = v
            }
        }
        val cleanLic = licenseUrl?.trim()?.takeIf { it.isNotBlank() }
        if (clearKeys.isEmpty() && cleanLic == null) return null
        return LiveDrmConfig(
            type = type?.trim()?.ifBlank { "clearKey" } ?: "clearKey",
            clearKeys = clearKeys,
            licenseUrl = cleanLic
        )
    }

    private fun parseDrmJson(raw: String?): LiveDrmConfig? {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return null
        return try {
            val obj = JSONObject(clean)
            val clearKeys = mutableMapOf<String, String>()
            obj.optJSONObject("clearKeys")?.let { ck ->
                val it = ck.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = ck.optString(k).trim()
                    if (k.isNotBlank() && v.isNotBlank()) clearKeys[k.trim()] = v
                }
            }
            val lic = obj.optString("licenseUrl").trim().takeIf { it.isNotBlank() }
            if (clearKeys.isEmpty() && lic == null) null
            else LiveDrmConfig(
                type = obj.optString("type").ifBlank { "clearKey" },
                clearKeys = clearKeys,
                licenseUrl = lic
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun activeDrmConfig(): LiveDrmConfig? {
        return if (currentFallbackIdx in fallbackDrms.indices) {
            fallbackDrms[currentFallbackIdx]
        } else if (currentFallbackIdx < 0) {
            primaryDrm
        } else {
            null
        }
    }

    private fun refreshUiMirrorInfo() {
        uiCurrentFallbackIdx = currentFallbackIdx
        uiActiveProvider = currentActiveProviderLabel()
        uiHasDrmActive = activeDrmConfig() != null
        uiMirrorsRevision++
    }

    private fun mergeExtraLiveProviders(extraFeeds: List<LiveChannel>) {
        if (extraFeeds.isEmpty()) return
        val seen = HashSet<String>().apply {
            if (streamUrl.isNotBlank()) add(streamUrl.trim().substringBefore("|"))
            fallbackUrls.forEach { u ->
                val k = u.trim().substringBefore("|")
                if (k.isNotBlank()) add(k)
            }
        }
        val nextUrls = ArrayList(fallbackUrls)
        val nextFormats = ArrayList(fallbackFormatHints)
        val nextNames = ArrayList(fallbackProviderNames)
        val nextLangs = ArrayList(fallbackProviderLanguages)
        val nextBundles = ArrayList(fallbackHeaderBundles)
        val nextDrms = ArrayList(fallbackDrms)
        var added = 0

        fun pushOne(url: String, fmt: String, name: String, lang: String, hdrs: Map<String, String>, drmCfg: LiveDrmConfig?) {
            val clean = url.trim()
            val key = clean.substringBefore("|")
            if (clean.isBlank() || key.isBlank() || !seen.add(key) || nextUrls.size >= 32) return
            nextUrls.add(clean)
            nextFormats.add(fmt)
            nextNames.add(name.trim().ifBlank { "Server ${nextUrls.size + 1}" })
            nextLangs.add(lang)
            nextBundles.add(Bundle().apply {
                hdrs.forEach { (k, v) ->
                    if (!k.equals("X-Server-Name", true) && !k.equals("X-Source-Label", true) && !k.equals("X-Feed-Language", true)) {
                        putString(k, v)
                    }
                }
            })
            nextDrms.add(drmCfg)
            added++
        }

        extraFeeds.forEach { ch ->
            val label = ch.headers["X-Server-Name"].orEmpty().ifBlank { ch.name }
            pushOne(ch.streamUrl, ch.format, label, ch.language, ch.headers, ch.drm)
            ch.fallbackUrls.forEachIndexed { idx, fUrl ->
                val fHdrs = ch.fallbackHeaders.getOrNull(idx) ?: ch.headers
                val fLabel = fHdrs["X-Server-Name"].orEmpty().ifBlank { label }
                pushOne(fUrl, ch.fallbackFormats.getOrNull(idx) ?: ch.format, fLabel, ch.language, fHdrs, ch.fallbackDrms.getOrNull(idx))
            }
        }
        if (added > 0) {
            fallbackUrls = nextUrls
            fallbackFormatHints = nextFormats
            fallbackProviderNames = nextNames
            fallbackProviderLanguages = nextLangs
            fallbackHeaderBundles = nextBundles
            fallbackDrms = nextDrms
            refreshUiMirrorInfo()
        }
    }

    private fun hexOrB64ToBase64Url(input: String): String {
        val clean = input.replace(" ", "").trim()
        val unhyphenated = clean.replace("-", "")
        if (unhyphenated.matches(Regex("^[0-9a-fA-F]{32}$"))) {
            val bytes = ByteArray(16)
            for (i in 0 until 16) {
                bytes[i] = unhyphenated.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        }
        return clean
            .replace("+", "-")
            .replace("/", "_")
            .trimEnd('=')
    }

    private fun normalizeClearKeyLicensePayload(rawBody: String): ByteArray? {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return null
        val normalizedKeys = JSONArray()

        fun addKeyPair(kidRaw: String, keyRaw: String) {
            val kidB64 = runCatching { hexOrB64ToBase64Url(kidRaw) }.getOrDefault("")
            val keyB64 = runCatching { hexOrB64ToBase64Url(keyRaw) }.getOrDefault("")
            if (kidB64.isNotBlank() && keyB64.isNotBlank()) {
                normalizedKeys.put(
                    JSONObject().apply {
                        put("kty", "oct")
                        put("k", keyB64)
                        put("kid", kidB64)
                    }
                )
            }
        }

        fun extractFromJsonObject(obj: JSONObject) {
            val keysArr = obj.optJSONArray("keys")
                ?: obj.optJSONObject("data")?.optJSONArray("keys")
            if (keysArr != null) {
                for (i in 0 until keysArr.length()) {
                    val item = keysArr.optJSONObject(i) ?: continue
                    val kid = item.optString("kid").ifBlank { item.optString("keyId") }
                    val k = item.optString("k").ifBlank { item.optString("key") }
                    if (kid.isNotBlank() && k.isNotBlank()) addKeyPair(kid, k)
                }
                if (normalizedKeys.length() > 0) return
            }
            val nestedObj = obj.optJSONObject("keys") ?: obj.optJSONObject("data")
            val targetObj = nestedObj ?: obj
            val ignored = setOf("type", "status", "message", "success", "error", "code", "kty")
            val iter = targetObj.keys()
            while (iter.hasNext()) {
                val keyName = iter.next()
                if (keyName.lowercase() in ignored) continue
                val value = targetObj.optString(keyName)
                if (keyName.isNotBlank() && value.isNotBlank()) {
                    addKeyPair(keyName, value)
                }
            }
        }

        if (trimmed.startsWith("{")) {
            runCatching { extractFromJsonObject(JSONObject(trimmed)) }
        } else if (trimmed.startsWith("[")) {
            runCatching {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val kid = item.optString("kid").ifBlank { item.optString("keyId") }
                    val k = item.optString("k").ifBlank { item.optString("key") }
                    if (kid.isNotBlank() && k.isNotBlank()) addKeyPair(kid, k)
                }
            }
        } else {
            trimmed.split(',', '\n', ';').forEach { entry ->
                val clean = entry.trim()
                val colonIdx = clean.indexOf(':')
                val eqIdx = clean.indexOf('=')
                val splitIdx = when {
                    colonIdx > 0 -> colonIdx
                    eqIdx > 0 -> eqIdx
                    else -> -1
                }
                if (splitIdx > 0) {
                    addKeyPair(clean.substring(0, splitIdx), clean.substring(splitIdx + 1))
                }
            }
        }

        if (normalizedKeys.length() == 0) return null
        return JSONObject().apply {
            put("keys", normalizedKeys)
            put("type", "temporary")
        }.toString().toByteArray(Charsets.UTF_8)
    }

    private fun buildClearKeyDrmManager(drm: LiveDrmConfig): DefaultDrmSessionManager? {
        if (drm.clearKeys.isEmpty()) return null
        return try {
            val keysArray = JSONArray()
            drm.clearKeys.forEach { (kidRaw, keyRaw) ->
                val kidB64 = runCatching { hexOrB64ToBase64Url(kidRaw) }.getOrDefault("")
                val keyB64 = runCatching { hexOrB64ToBase64Url(keyRaw) }.getOrDefault("")
                if (kidB64.isNotBlank() && keyB64.isNotBlank()) {
                    keysArray.put(
                        JSONObject().apply {
                            put("kty", "oct")
                            put("k", keyB64)
                            put("kid", kidB64)
                        }
                    )
                }
            }
            if (keysArray.length() == 0) return null
            val jsonPayload = JSONObject().apply {
                put("keys", keysArray)
                put("type", "temporary")
            }.toString().toByteArray(Charsets.UTF_8)

            DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(true)
                .build(LocalMediaDrmCallback(jsonPayload))
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildLicenseUrlDrmManager(
        licenseUrl: String,
        type: String = "clearKey",
        headers: Map<String, String> = emptyMap()
    ): DefaultDrmSessionManager? {
        val cleanUrl = licenseUrl.trim()
        if (cleanUrl.isBlank()) return null
        val ds = disguisedHlsFactory ?: okHttpSourceFactory ?: return null
        return try {
            val sanitizedHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(headers).toMutableMap()
            val ref = sanitizedHeaders["Referer"]
            if (!ref.isNullOrBlank() && sanitizedHeaders["Origin"].isNullOrBlank()) {
                runCatching {
                    val u = Uri.parse(ref)
                    val scheme = u.scheme
                    val host = u.host
                    if (!scheme.isNullOrBlank() && !host.isNullOrBlank()) {
                        val portPart = if (u.port > 0 && u.port != 80 && u.port != 443) ":${u.port}" else ""
                        sanitizedHeaders["Origin"] = "$scheme://$host$portPart"
                    }
                }
            }
            val delegateCallback = HttpMediaDrmCallback(cleanUrl, ds).apply {
                sanitizedHeaders.forEach { (k, v) ->
                    if (k.isNotBlank() && v.isNotBlank()) {
                        setKeyRequestProperty(k, v)
                    }
                }
            }
            val isWidevine = type.equals("widevine", ignoreCase = true)
            val isPlayReady = type.equals("playready", ignoreCase = true)
            val uuid = when {
                isWidevine -> C.WIDEVINE_UUID
                isPlayReady -> C.PLAYREADY_UUID
                else -> C.CLEARKEY_UUID
            }

            val callback: MediaDrmCallback = if (isWidevine || isPlayReady) {
                delegateCallback
            } else {
                object : MediaDrmCallback {
                    override fun executeProvisionRequest(
                        uuid: UUID,
                        request: ExoMediaDrm.ProvisionRequest
                    ): ByteArray {
                        return delegateCallback.executeProvisionRequest(uuid, request)
                    }

                    override fun executeKeyRequest(
                        uuid: UUID,
                        request: ExoMediaDrm.KeyRequest
                    ): ByteArray {
                        val targetUrl = request.licenseServerUrl.takeIf { !it.isNullOrBlank() } ?: cleanUrl
                        val client = PlayerPlaybackNetworking.streamingHttpClient
                        val postReq = Request.Builder()
                            .url(targetUrl)
                            .post(request.data.toRequestBody("application/json; charset=utf-8".toMediaType()))
                            .apply {
                                sanitizedHeaders.forEach { (k, v) -> header(k, v) }
                                header("Content-Type", "application/json")
                            }
                            .build()
                        val postAttempt = runCatching {
                            client.newCall(postReq).execute().use { res ->
                                val bodyStr = res.body?.string().orEmpty()
                                res.code to bodyStr
                            }
                        }.getOrNull()
                        if (postAttempt != null && postAttempt.first in 200..299) {
                            normalizeClearKeyLicensePayload(postAttempt.second)?.let { return it }
                        }

                        if (postAttempt == null || postAttempt.first !in listOf(401, 403, 404, 410) || postAttempt.first in listOf(400, 404, 405, 415)) {
                            val getReq = Request.Builder()
                                .url(targetUrl)
                                .get()
                                .apply {
                                    sanitizedHeaders.forEach { (k, v) -> header(k, v) }
                                }
                                .build()
                            val getAttempt = runCatching {
                                client.newCall(getReq).execute().use { res ->
                                    val bodyStr = res.body?.string().orEmpty()
                                    res.code to bodyStr
                                }
                            }.getOrNull()
                            if (getAttempt != null && getAttempt.first in 200..299) {
                                normalizeClearKeyLicensePayload(getAttempt.second)?.let { return it }
                            }
                        }

                        return try {
                            delegateCallback.executeKeyRequest(uuid, request)
                        } catch (e: MediaDrmCallbackException) {
                            throw e
                        } catch (t: Throwable) {
                            throw MediaDrmCallbackException(
                                DataSpec.Builder().setUri(Uri.parse(targetUrl)).build(),
                                Uri.parse(targetUrl),
                                emptyMap(),
                                0L,
                                t
                            )
                        }
                    }
                }
            }

            DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(uuid, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(true)
                .build(callback)
        } catch (_: Throwable) {
            null
        }
    }

    private fun setLiveFullscreenMode(fullscreen: Boolean) {
        uiLiveFullscreen = fullscreen
        requestedOrientation = if (fullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    private fun switchToLiveEvent(ev: LiveEventItem) {
        if (!isLive) return
        if (ev.status == "upcoming" && !ev.hasDedicatedStream && ev.channels.isEmpty()) {
            Toast.makeText(this, "Match hasn't started yet · Broadcast streams open near kick-off.", Toast.LENGTH_SHORT).show()
            return
        }
        lazyResolveJob?.cancel()
        uiLiveEventId = ev.id
        uiLiveTeamA = ev.teamA
        uiLiveTeamB = ev.teamB
        uiLiveFlagA = ev.teamAFlag.orEmpty()
        uiLiveFlagB = ev.teamBFlag.orEmpty()
        uiLiveImageUrl = ev.imageUrl.orEmpty()
        uiLiveLeague = ev.league
        uiLiveCategory = ev.category
        uiLiveStartMs = ev.startTimeMs
        uiLiveEndMs = ev.endTimeMs ?: 0L
        streamTitle = ev.title
        uiErrorMsg = null
        uiIsBuffering = true
        triedUrls.clear()
        live403RescueAttempted = false

        fun applyFeeds(feeds: List<LiveChannel>) {
            val usable = feeds.filter { it.streamUrl.isNotBlank() }
            if (usable.isEmpty()) {
                showPlaybackError("No broadcast server available for ${ev.title}")
                return
            }
            val first = usable.firstOrNull() ?: run {
                showPlaybackError("No broadcast server available for ${ev.title}")
                return
            }
            streamUrl = first.streamUrl.trim()
            streamFormatHint = first.format
            primaryFormatHint = first.format
            primaryProviderName = first.headers["X-Server-Name"].orEmpty().ifBlank { first.name }
            primaryProviderLanguage = first.language
            primaryDrm = first.drm
            primaryHeaders.clear()
            first.headers.forEach { (k, v) ->
                if (!k.equals("X-Server-Name", true) && !k.equals("X-Source-Label", true) && !k.equals("X-Feed-Language", true)) {
                    primaryHeaders[k] = v
                }
            }
            val seen = hashSetOf(streamUrl)
            val fbUrls = ArrayList<String>()
            val fbFormats = ArrayList<String>()
            val fbNames = ArrayList<String>()
            val fbLangs = ArrayList<String>()
            val fbBundles = ArrayList<Bundle>()
            val fbDrms = ArrayList<LiveDrmConfig?>()

            fun addMirror(url: String, fmt: String, name: String, lang: String, hdrs: Map<String, String>, drmCfg: LiveDrmConfig?) {
                val clean = url.trim()
                if (clean.isBlank() || !seen.add(clean) || fbUrls.size >= 24) return
                fbUrls.add(clean)
                fbFormats.add(fmt)
                fbNames.add(name.trim().ifBlank { "Server ${fbUrls.size + 1}" })
                fbLangs.add(lang)
                fbBundles.add(Bundle().apply {
                    hdrs.forEach { (k, v) ->
                        if (!k.equals("X-Server-Name", true) && !k.equals("X-Source-Label", true) && !k.equals("X-Feed-Language", true)) {
                            putString(k, v)
                        }
                    }
                })
                fbDrms.add(drmCfg)
            }

            first.fallbackUrls.forEachIndexed { idx, fUrl ->
                addMirror(
                    fUrl,
                    first.fallbackFormats.getOrNull(idx) ?: first.format,
                    first.headers["X-Server-Name"].orEmpty().ifBlank { first.name },
                    first.language,
                    first.fallbackHeaders.getOrNull(idx) ?: first.headers,
                    first.fallbackDrms.getOrNull(idx)
                )
            }
            usable.drop(1).forEach { sib ->
                addMirror(
                    sib.streamUrl,
                    sib.format,
                    sib.headers["X-Server-Name"].orEmpty().ifBlank { sib.name },
                    sib.language,
                    sib.headers,
                    sib.drm
                )
                sib.fallbackUrls.forEachIndexed { idx, fUrl ->
                    val fbHdrs = sib.fallbackHeaders.getOrNull(idx) ?: sib.headers
                    val fbSrvName = fbHdrs["X-Server-Name"].orEmpty()
                        .ifBlank { sib.headers["X-Server-Name"].orEmpty() }
                        .ifBlank { sib.name }
                    addMirror(
                        fUrl,
                        sib.fallbackFormats.getOrNull(idx) ?: sib.format,
                        fbSrvName,
                        sib.language,
                        fbHdrs,
                        sib.fallbackDrms.getOrNull(idx)
                    )
                }
            }
            fallbackUrls = fbUrls
            fallbackFormatHints = fbFormats
            fallbackProviderNames = fbNames
            fallbackProviderLanguages = fbLangs
            fallbackHeaderBundles = fbBundles
            fallbackDrms = fbDrms
            switchToMirror(-1)
        }

        val crossEventBackups = buildList {
            val evTeamA = ev.teamA.trim().lowercase()
            val evTeamB = ev.teamB.trim().lowercase()
            if (evTeamA.isNotBlank() && evTeamB.isNotBlank()) {
                uiLiveMatchEvents.forEach { other ->
                    if (other.id == ev.id) return@forEach
                    val oA = other.teamA.trim().lowercase()
                    val oB = other.teamB.trim().lowercase()
                    if ((oA == evTeamA && oB == evTeamB) || (oA == evTeamB && oB == evTeamA)) {
                        addAll(other.channels)
                    }
                }
            }
            val initialExclude = (ev.channels + this).mapNotNull { it.streamUrl.trim().takeIf(String::isNotBlank) }.toSet()
            addAll(
                lazyLiveRepository.findLiveFallbackChannelsForEvent(
                    title = ev.title,
                    teamA = ev.teamA,
                    teamB = ev.teamB,
                    category = ev.category,
                    excludeUrls = initialExclude,
                    memoryOnly = true
                )
            )
        }
        val combinedChannels = (ev.channels + crossEventBackups).distinctBy { it.streamUrl.trim().substringBefore('|').lowercase() }
        val hasDirect = combinedChannels.any { it.streamUrl.isNotBlank() && !it.streamUrl.startsWith("stremio-lazy://", true) }
        val chId = ev.channelId
        val isLazyChannelId = chId != null && (chId.startsWith("event:", true) || chId.startsWith("stremio-lazy://", true))
        if (isLazyChannelId) {
            if (hasDirect) {
                applyFeeds(combinedChannels)
                // Enrich any additional backup providers directly from the user's IP without interrupting active playback
                lazyResolveJob = lifecycleScope.launch {
                    val resolved = withContext(Dispatchers.IO) {
                        val directResolved = runCatching { lazyLiveRepository.resolveLiveStreams(chId) }.getOrNull().orEmpty()
                        val catalogBackups = runCatching {
                            lazyLiveRepository.findLiveFallbackChannelsForEvent(
                                title = ev.title,
                                teamA = ev.teamA,
                                teamB = ev.teamB,
                                category = ev.category
                            )
                        }.getOrNull().orEmpty()
                        (directResolved + catalogBackups).distinctBy { it.streamUrl.trim().substringBefore('|').lowercase() }
                    }
                    if (isFinishing || isDestroyed || uiLiveEventId != ev.id) return@launch
                    if (resolved.isNotEmpty()) {
                        mergeExtraLiveProviders(resolved)
                    }
                }
            } else {
                lazyResolveJob = lifecycleScope.launch {
                    val resolved = withContext(Dispatchers.IO) {
                        val directResolved = runCatching { lazyLiveRepository.resolveLiveStreams(chId) }.getOrNull().orEmpty()
                        val catalogBackups = runCatching {
                            lazyLiveRepository.findLiveFallbackChannelsForEvent(
                                title = ev.title,
                                teamA = ev.teamA,
                                teamB = ev.teamB,
                                category = ev.category
                            )
                        }.getOrNull().orEmpty()
                        (directResolved + catalogBackups).distinctBy { it.streamUrl.trim().substringBefore('|').lowercase() }
                    }
                    if (isFinishing || isDestroyed || uiLiveEventId != ev.id) return@launch
                    val merged = (resolved + combinedChannels).distinctBy { it.streamUrl.trim().substringBefore('|').lowercase() }
                    if (merged.isNotEmpty()) {
                        applyFeeds(merged)
                    } else {
                        showPlaybackError("No live servers returned for ${ev.title} right now.")
                    }
                }
            }
        } else {
            applyFeeds(combinedChannels)
            // Quietly look for extra cross-source mirrors (e.g. SonyLIV/ICC/CricFy backup) while the first stream plays
            lazyResolveJob = lifecycleScope.launch {
                val extra = withContext(Dispatchers.IO) {
                    runCatching {
                        lazyLiveRepository.findLiveFallbackChannelsForEvent(
                            title = ev.title,
                            teamA = ev.teamA,
                            teamB = ev.teamB,
                            category = ev.category
                        )
                    }.getOrNull().orEmpty()
                }
                if (isFinishing || isDestroyed || uiLiveEventId != ev.id) return@launch
                if (extra.isNotEmpty()) {
                    mergeExtraLiveProviders(extra)
                }
            }
        }
    }

    private fun formatLiveServerChipTitle(rawTitle: String, matchTitle: String, index: Int): String {
        var clean = rawTitle.trim()
        if (clean.isBlank()) return "Server ${index + 1}"
        // Strip leading language prefixes like "ENG | ", "English | ", "HIN - "
        clean = clean.replace(Regex("^(?:eng(?:lish)?|hin(?:di)?|ben(?:gali)?|bn|tam(?:il)?|tel(?:ugu)?|urd(?:u)?|ara(?:bic)?)\\s*[|\\-:]+\\s*", RegexOption.IGNORE_CASE), "").trim()
        // Strip trailing date suffixes like " - 27 Dec 2026"
        clean = clean.replace(Regex("\\s*[|\\-–—]\\s*\\d{1,2}\\s+[A-Za-z]{3,9}(?:\\s+\\d{2,4})?.*$"), "").trim()
        val matchNorm = matchTitle.replace(Regex("[^a-z0-9]"), "")
        val cleanNorm = clean.replace(Regex("[^a-z0-9]"), "")
        if (clean.length > 26 || (matchNorm.length >= 6 && cleanNorm.startsWith(matchNorm.take(12)))) {
            val langTag = Regex("\\b(english|eng|hindi|hin|bengali|bangla|tamil|telugu|urdu)\\b", RegexOption.IGNORE_CASE)
                .find(rawTitle)?.value?.take(3)?.uppercase()
            val baseLabel = uiLiveLeague.takeIf { it.isNotBlank() && it.length <= 16 } ?: "Server ${index + 1}"
            return if (!langTag.isNullOrBlank()) "$baseLabel · $langTag" else if (index == 0) baseLabel else "$baseLabel #${index + 1}"
        }
        return clean.ifBlank { "Server ${index + 1}" }
    }

    private fun formatAllServersTriedMsg(errorMsg: String, totalServers: Int): String {
        return if (totalServers <= 1) {
            "$errorMsg\nOnly 1 server is currently available for this match."
        } else {
            "$errorMsg\nAll $totalServers available servers were tried."
        }
    }

    private fun buildLayout() {
        val savedAspect = prefs.getSettingString("player_aspect_ratio", "FIT").uppercase()
        val initialResizeMode = when (savedAspect) {
            "FILL" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            "ZOOM" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            "FIXED_WIDTH", "16:9" -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
            "FIXED_HEIGHT", "4:3" -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        uiResizeIdx = resizeModes.indexOfFirst { it.first == initialResizeMode }.coerceAtLeast(0)
        playerView = PlayerView(this).apply {
            useController = false
            resizeMode = initialResizeMode
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        if (isLive) {
            val liveCompose = ComposeView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent {
                    MaterialTheme(colorScheme = PlayerIndependentColorScheme) {
                        PlayFyLivePlayerRoot()
                    }
                }
            }
            setContentView(liveCompose)
            return
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(AndroidColor.BLACK)
        }
        root.addView(playerView)

        val composeOverlay = ComposeView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MaterialTheme(colorScheme = PlayerIndependentColorScheme) {
                    Material3PlayerOverlay()
                }
            }
        }
        root.addView(composeOverlay)
        setContentView(root)
    }

    @Composable
    private fun PlayFyLivePlayerRoot() {
        LaunchedEffect(isLive) {
            if (isLive && uiLiveMatchEvents.isEmpty()) {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching { lazyLiveRepository.getLiveEvents(forceRefresh = false) }.getOrNull().orEmpty()
                }
                if (loaded.isNotEmpty()) {
                    uiLiveMatchEvents = loaded
                }
            }
        }

        // Automatically sync all PlayFy providers directly from the user's device IP for the active event
        LaunchedEffect(uiLiveEventId) {
            val evKey = uiLiveEventId.trim()
            if (isLive && evKey.startsWith("playfy-", ignoreCase = true)) {
                val rawEventId = evKey.removePrefix("playfy-").trim()
                if (rawEventId.isNotBlank()) {
                    val extra = withContext(Dispatchers.IO) {
                        runCatching { lazyLiveRepository.resolveLiveStreams("event:$rawEventId") }.getOrNull().orEmpty()
                    }
                    if (!isFinishing && !isDestroyed && uiLiveEventId == evKey && extra.isNotEmpty()) {
                        mergeExtraLiveProviders(extra)
                        // If the initial single stream failed before all providers loaded, auto-jump to a newly discovered server
                        if (!uiErrorMsg.isNullOrBlank() && currentFallbackIdx + 1 < fallbackUrls.size) {
                            advanceToNextFallbackOrError("Retrying with newly loaded PlayFy server...")
                        }
                    }
                }
            }
        }

        var nowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(isLive) {
            while (true) {
                nowTickMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }

        val serverOptions = remember(
            streamUrl,
            primaryProviderName,
            fallbackUrls,
            fallbackProviderNames,
            uiCurrentFallbackIdx,
            uiMirrorsRevision
        ) {
            buildList {
                if (streamUrl.isNotBlank()) {
                    add(
                        ServerOptionUi(
                            mirrorIndex = -1,
                            title = primaryProviderName.ifBlank { "LIVE SERVER 1" },
                            url = streamUrl,
                            format = primaryFormatHint.ifBlank { detectShortFormat(streamUrl) },
                            hasDrm = primaryDrm != null,
                            isActive = uiCurrentFallbackIdx == -1
                        )
                    )
                }
                fallbackUrls.forEachIndexed { idx, fUrl ->
                    val fTitle = fallbackProviderNames.getOrNull(idx).orEmpty()
                        .ifBlank { "LIVE SERVER ${idx + 2}" }
                    add(
                        ServerOptionUi(
                            mirrorIndex = idx,
                            title = fTitle,
                            url = fUrl,
                            format = fallbackFormatHints.getOrNull(idx).orEmpty().ifBlank { detectShortFormat(fUrl) },
                            hasDrm = fallbackDrms.getOrNull(idx) != null,
                            isActive = uiCurrentFallbackIdx == idx
                        )
                    )
                }
            }
        }

        if (uiLiveFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = {
                        (playerView.parent as? ViewGroup)?.removeView(playerView)
                        playerView
                    },
                    update = { pv ->
                        if (pv.player !== player) pv.player = player
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Material3PlayerOverlay()
            }
            return
        }

        LaunchedEffect(uiControlsVisible, uiIsPlaying, uiIsBuffering, uiErrorMsg) {
            if (uiControlsVisible && uiIsPlaying && !uiIsBuffering && uiErrorMsg == null) {
                delay(3_800L)
                uiControlsVisible = false
            }
        }

        val navMatches = remember(uiLiveMatchEvents, uiLiveEventId) {
            uiLiveMatchEvents
                .sortedWith(
                    compareBy<LiveEventItem>(
                        { if (it.id == uiLiveEventId) 0 else 1 },
                        { when (it.status.lowercase()) { "live" -> 0; "upcoming" -> 1; else -> 2 } },
                        { it.startTimeMs }
                    )
                )
        }

        val pulseTransition = rememberInfiniteTransition(label = "livePulseAnim")
        val livePulse by pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "livePulse"
        )

        val isVersusMatch = uiLiveTeamA.isNotBlank() &&
            uiLiveTeamB.isNotBlank() &&
            !uiLiveTeamA.equals(uiLiveTeamB, ignoreCase = true)
        val isUpcomingMatch = uiLiveStartMs > nowTickMs + 1_000L
        val timerDiffSec = when {
            uiLiveStartMs <= 0L -> 0L
            isUpcomingMatch -> ((uiLiveStartMs - nowTickMs) / 1000L).coerceAtLeast(0L)
            else -> ((nowTickMs - uiLiveStartMs) / 1000L).coerceAtLeast(0L)
        }
        val timerFormatted = remember(timerDiffSec) {
            val hrs = timerDiffSec / 3600L
            val mins = (timerDiffSec % 3600L) / 60L
            val secs = timerDiffSec % 60L
            if (hrs > 0L) String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
            else String.format(Locale.US, "%02d:%02d", mins, secs)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 1. Edge-to-edge Theatre Video Viewport (full width, generous height, zero wasted bezel)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp)
                    .aspectRatio(16f / 9.6f)
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        uiControlsVisible = !uiControlsVisible
                    }
            ) {
                AndroidView(
                    factory = {
                        (playerView.parent as? ViewGroup)?.removeView(playerView)
                        playerView
                    },
                    update = { pv ->
                        if (pv.player !== player) pv.player = player
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (uiIsBuffering && uiErrorMsg == null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Material3ExpressiveLoader(
                            size = 36.dp,
                            color = Color.White,
                            containerColor = Color.Transparent
                        )
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = uiControlsVisible && uiErrorMsg == null,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.72f),
                                    0.32f to Color.Transparent,
                                    0.65f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.78f)
                                )
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable { finish() }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            LivePulsingBadge()
                            Text(
                                text = streamTitle,
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!uiIsBuffering) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                    .clickable {
                                        val exo = player ?: return@clickable
                                        handlePlayPauseToggle(exo)
                                    }
                            ) {
                                Icon(
                                    imageVector = if (uiIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (uiIsPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.align(Alignment.BottomEnd),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        uiResizeIdx = (uiResizeIdx + 1) % resizeModes.size
                                        playerView.resizeMode = resizeModes[uiResizeIdx].first
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AspectRatio,
                                    contentDescription = "Aspect Ratio",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .clickable { setLiveFullscreenMode(true) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }

                // Clean in-frame error overlay
                if (!uiErrorMsg.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xF008080A))
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF6B6B),
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiErrorMsg.orEmpty(),
                            color = Color(0xFFF3F4F6),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                                    .clickable {
                                        uiErrorMsg = null
                                        uiIsBuffering = true
                                        triedUrls.clear()
                                        val activeEv = uiLiveMatchEvents.firstOrNull { it.id == uiLiveEventId }
                                        if (activeEv != null && fallbackUrls.isEmpty()) {
                                            lifecycleScope.launch {
                                                val refreshedEvents = withContext(Dispatchers.IO) {
                                                    runCatching { lazyLiveRepository.getLiveEvents(forceRefresh = true) }.getOrNull().orEmpty()
                                                }
                                                if (!isFinishing && !isDestroyed) {
                                                    if (refreshedEvents.isNotEmpty()) uiLiveMatchEvents = refreshedEvents
                                                    val freshMatch = refreshedEvents.firstOrNull { it.id == activeEv.id }
                                                        ?: refreshedEvents.firstOrNull {
                                                            activeEv.teamA.isNotBlank() && activeEv.teamB.isNotBlank() &&
                                                                it.teamA.equals(activeEv.teamA, true) && it.teamB.equals(activeEv.teamB, true)
                                                        }
                                                    if (freshMatch != null) {
                                                        switchToLiveEvent(freshMatch)
                                                    } else {
                                                        switchToMirror(-1)
                                                    }
                                                }
                                            }
                                        } else {
                                            switchToMirror(-1)
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "Retry",
                                    color = Color.Black,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (serverOptions.size > 1) {
                                val nextIdx = if (uiCurrentFallbackIdx + 1 in fallbackUrls.indices) uiCurrentFallbackIdx + 1 else -1
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1E1E24))
                                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                                        .clickable { switchToMirror(nextIdx) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "Next Server",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Compact AMOLED Match Header Strip + Fullscreen Action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0A0D))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val headerHasDistinctLogos = isVersusMatch && hasDistinctTeamLogos(uiLiveFlagA, uiLiveFlagB, uiLiveImageUrl)
                val headerSinglePoster = uiLiveImageUrl.ifBlank { uiLiveFlagA }.ifBlank { uiLiveFlagB }
                if (headerHasDistinctLogos) {
                    PlayFyTeamAvatar(flagUrl = uiLiveFlagA, label = uiLiveTeamA, size = 30.dp)
                    PlayFyTeamAvatar(flagUrl = uiLiveFlagB, label = uiLiveTeamB, size = 30.dp)
                } else if (headerSinglePoster.isNotBlank()) {
                    PlayFySinglePoster(posterUrl = headerSinglePoster, label = streamTitle, width = 52.dp, height = 32.dp)
                } else {
                    PlayFyTeamAvatar(flagUrl = "", label = if (isVersusMatch) uiLiveTeamA else streamTitle, size = 30.dp)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isVersusMatch) "$uiLiveTeamA vs $uiLiveTeamB" else streamTitle,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .alpha(livePulse)
                                .clip(CircleShape)
                                .background(if (isUpcomingMatch) Color(0xFF38BDF8) else Color(0xFFEF4444))
                        )
                        val metaSub = buildString {
                            append(if (isUpcomingMatch) "Starts in $timerFormatted" else if (uiLiveStartMs > 0L) "LIVE · $timerFormatted" else "LIVE")
                            if (uiLiveLeague.isNotBlank()) append(" · $uiLiveLeague")
                        }
                        Text(
                            text = metaSub,
                            color = Color(0xFFA1A1AA),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF18181D))
                        .border(0.8.dp, Color(0x28FFFFFF), RoundedCornerShape(9.dp))
                        .clickable { setLiveFullscreenMode(true) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Full",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 3. Compact Server Switcher Row
            if (serverOptions.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0A0D))
                        .padding(bottom = 10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(serverOptions, key = { idx, s -> "${s.mirrorIndex}-${s.url}-$idx" }) { idx, srv ->
                        val active = srv.isActive
                        val cleanChipTitle = remember(srv.title, streamTitle, uiLiveLeague, idx) {
                            formatLiveServerChipTitle(srv.title, streamTitle, idx)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .widthIn(max = 220.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) Color.White else Color(0xFF16161B))
                                .border(
                                    width = if (active) 0.dp else 0.75.dp,
                                    color = if (active) Color.Transparent else Color(0x22FFFFFF),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { switchToMirror(srv.mirrorIndex) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = cleanChipTitle,
                                color = if (active) Color.Black else Color(0xFFE4E4E7),
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Hairline divider separating theatre deck from feed
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0xFF18181B))
            )

            // 4. Flat Smooth-Scrolling Matches List
            if (navMatches.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Matches",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${navMatches.size} live & upcoming",
                        color = Color(0xFF71717A),
                        fontSize = 11.5.sp
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(navMatches.distinctBy { it.id }, key = { it.id }) { ev ->
                    val isCurrent = ev.id == uiLiveEventId
                    val isEvSingle = ev.teamA.isBlank() ||
                        ev.teamB.isBlank() ||
                        ev.teamA.equals(ev.teamB, ignoreCase = true)
                    val timeStr = remember(ev.startTimeMs) {
                        if (ev.startTimeMs > 0L) {
                            SimpleDateFormat("hh:mm a", Locale.US).format(Date(ev.startTimeMs))
                        } else {
                            "LIVE"
                        }
                    }
                    val leagueHeader = listOf(ev.category.trim(), ev.league.trim())
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(" · ")
                        .ifBlank { "Live Sports" }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) Color(0xFF17171D) else Color(0xFF0D0D11))
                            .border(
                                width = if (isCurrent) 1.dp else 0.7.dp,
                                color = if (isCurrent) Color(0x88FFFFFF) else Color(0x18FFFFFF),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { switchToLiveEvent(ev) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val rowHasDistinctLogos = !isEvSingle && hasDistinctTeamLogos(ev.teamAFlag, ev.teamBFlag, ev.imageUrl)
                        val rowSinglePoster = ev.imageUrl?.trim().orEmpty()
                            .ifBlank { ev.teamAFlag?.trim().orEmpty() }
                            .ifBlank { ev.teamBFlag?.trim().orEmpty() }
                        if (rowHasDistinctLogos) {
                            PlayFyTeamAvatar(
                                flagUrl = ev.teamAFlag,
                                label = ev.teamA,
                                size = 34.dp,
                                glowRing = isCurrent
                            )
                        } else if (rowSinglePoster.isNotBlank()) {
                            PlayFySinglePoster(
                                posterUrl = rowSinglePoster,
                                label = ev.title,
                                width = 58.dp,
                                height = 36.dp,
                                glowRing = isCurrent
                            )
                        } else {
                            PlayFyTeamAvatar(
                                flagUrl = "",
                                label = if (isEvSingle) ev.title else ev.teamA,
                                size = 34.dp,
                                glowRing = isCurrent
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isEvSingle) ev.title else "${ev.teamA} vs ${ev.teamB}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$leagueHeader · $timeStr",
                                color = Color(0xFF8E8E93),
                                fontSize = 11.2.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (rowHasDistinctLogos) {
                            PlayFyTeamAvatar(
                                flagUrl = ev.teamBFlag,
                                label = ev.teamB,
                                size = 34.dp,
                                glowRing = isCurrent
                            )
                        }
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .alpha(livePulse)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                            )
                        }
                    }
                }
            }
        }
    }

    private fun Modifier.liquidGlassSurface(
        shape: Shape,
        tintTop: Color,
        tintBottom: Color,
        borderTop: Color,
        borderBottom: Color,
        strokeWidth: Dp = 1.dp
    ): Modifier {
        return this
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(tintTop, tintBottom)
                )
            )
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent,
                        Color(0x1038BDF8)
                    )
                )
            )
            .border(
                width = strokeWidth,
                brush = Brush.verticalGradient(
                    colors = listOf(borderTop, borderBottom)
                ),
                shape = shape
            )
    }

    @Composable
    private fun PlayFyTeamAvatar(flagUrl: String?, label: String, size: Dp, glowRing: Boolean = false) {
        val clean = flagUrl?.trim().orEmpty()
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (glowRing) size + 4.dp else size)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            if (glowRing) Color(0x4538BDF8) else Color(0x28FFFFFF),
                            Color(0x180B182E)
                        )
                    )
                )
                .border(
                    width = if (glowRing) 1.2.dp else 0.75.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            if (glowRing) Color(0xCCBAE6FD) else Color.White.copy(alpha = 0.34f),
                            if (glowRing) Color(0x4438BDF8) else Color.White.copy(alpha = 0.10f)
                        )
                    ),
                    shape = CircleShape
                )
        ) {
            ResilientUrlImage(
                urls = if (clean.isNotBlank()) listOf(clean) else emptyList(),
                contentDescription = label,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(Color(0xFF0E1D34)),
                fallbackContent = {
                    Text(
                        text = label.trim().take(2).uppercase(Locale.US).ifBlank { "TV" },
                        color = Color(0xFFE0F2FE),
                        fontSize = (size.value * 0.33f).sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            )
        }
    }

    private fun hasDistinctTeamLogos(flagA: String?, flagB: String?, poster: String?): Boolean {
        fun norm(u: String?): String = u?.trim().orEmpty().substringBefore('?').substringBefore('#').lowercase(Locale.US)
        val a = norm(flagA)
        val b = norm(flagB)
        val p = norm(poster)
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return false
        if (p.isNotBlank() && (a == p || b == p)) return false
        return true
    }

    @Composable
    private fun PlayFySinglePoster(
        posterUrl: String,
        label: String,
        width: Dp,
        height: Dp,
        glowRing: Boolean = false
    ) {
        val shape = RoundedCornerShape(8.dp)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = width, height = height)
                .clip(shape)
                .background(Color(0xFF0E1D34))
                .border(
                    width = if (glowRing) 1.2.dp else 0.75.dp,
                    color = if (glowRing) Color(0xCCBAE6FD) else Color.White.copy(alpha = 0.22f),
                    shape = shape
                )
        ) {
            ResilientUrlImage(
                urls = listOf(posterUrl.trim()),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                fallbackContent = {
                    Text(
                        text = label.trim().take(2).uppercase(Locale.US).ifBlank { "TV" },
                        color = Color(0xFFE0F2FE),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            )
        }
    }

    private fun Modifier.frostedGlass(
        shape: Shape,
        baseTint: Color = PlayerGlassColors.GlassBase,
        sheenTopAlpha: Float = 0.14f,
        borderAlpha: Float = 0.28f,
        highlighted: Boolean = false
    ): Modifier {
        val topRimAlpha = if (highlighted) maxOf(borderAlpha, 0.56f) else maxOf(borderAlpha, 0.40f)
        val bottomRimAlpha = if (highlighted) 0.26f else 0.14f
        // Subtle chromatic prism edge dispersion inspired by rust-glass
        val borderBrush = Brush.linearGradient(
            0f to Color.White.copy(alpha = topRimAlpha),
            0.28f to Color(0xFF93E0FF).copy(alpha = if (highlighted) 0.36f else 0.24f),
            0.54f to Color.White.copy(alpha = bottomRimAlpha),
            0.80f to Color(0xFFC4B5FD).copy(alpha = if (highlighted) 0.32f else 0.20f),
            1f to Color.White.copy(alpha = if (highlighted) 0.42f else 0.26f)
        )
        return this
            .clip(shape)
            .background(baseTint)
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (highlighted) sheenTopAlpha + 0.08f else sheenTopAlpha),
                    0.38f to Color(0xFFBAE6FD).copy(alpha = if (highlighted) 0.06f else 0.03f),
                    1f to Color.Black.copy(alpha = 0.10f)
                )
            )
            .border(if (highlighted) 0.95.dp else 0.8.dp, borderBrush, shape)
    }

    @Composable
    private fun Material3PlayerOverlay() {
        val glassAccent = PlayerGlassColors.CrystalAccent
        if (uiPipMode) return

        val haptic = LocalHapticFeedback.current
        val gestureScope = rememberCoroutineScope()
        val sliderInteractionSource = remember { MutableInteractionSource() }
        val isSliderDragged by sliderInteractionSource.collectIsDraggedAsState()
        val isSliderPressed by sliderInteractionSource.collectIsPressedAsState()
        val effectiveScrubbing = uiIsScrubbing || isSliderDragged || isSliderPressed

        // Auto-hide HUD after 4 seconds of active playback (never while user is scrubbing)
        LaunchedEffect(uiControlsVisible, uiIsPlaying, uiIsBuffering, uiActiveSheet, uiLocked, effectiveScrubbing) {
            if (uiControlsVisible && uiIsPlaying && !uiIsBuffering && !effectiveScrubbing && uiActiveSheet == null && !uiLocked && uiErrorMsg == null) {
                delay(4_200L)
                uiControlsVisible = false
            }
        }

        // Auto-dismiss gesture HUD (brightness / volume)
        LaunchedEffect(uiGestureSeq) {
            if (uiGestureType != null) {
                delay(1_200L)
                uiGestureType = null
            }
        }

        // Auto-dismiss independent Left rewind seek pill
        LaunchedEffect(uiLeftSeekSeq) {
            if (uiLeftSeekVisible) {
                delay(780L)
                uiLeftSeekVisible = false
                delay(200L)
                if (!uiLeftSeekVisible) {
                    uiLeftSeekAccumSec = 0
                }
            }
        }

        // Auto-dismiss independent Right forward seek pill
        LaunchedEffect(uiRightSeekSeq) {
            if (uiRightSeekVisible) {
                delay(780L)
                uiRightSeekVisible = false
                delay(200L)
                if (!uiRightSeekVisible) {
                    uiRightSeekAccumSec = 0
                }
            }
        }

        // Auto-dismiss lock hint pill
        LaunchedEffect(uiUnlockHintVisible) {
            if (uiUnlockHintVisible) {
                delay(2_400L)
                uiUnlockHintVisible = false
            }
        }

        val stepSeconds = remember { prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(uiLocked, isLive) {
                    val touchSlop = viewConfiguration.touchSlop
                    val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis.coerceAtLeast(350L)
                    val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis.coerceIn(180L, 320L)
                    var pendingSingleTapJob: Job? = null
                    var lastTapUpAtMs = 0L
                    var lastTapPos = Offset.Zero

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        if (uiActiveSheet != null || uiShowDownloadPicker || !uiErrorMsg.isNullOrBlank()) {
                            return@awaitEachGesture
                        }
                        val downPos = down.position
                        val downTime = System.currentTimeMillis()
                        val inControlBarZone = uiControlsVisible && (
                            downPos.y < 68.dp.toPx() || downPos.y > (size.height - 110.dp.toPx())
                        )

                        if (uiLocked) {
                            var moved = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (ch.isConsumed) break
                                if (!ch.pressed) {
                                    if (!moved) {
                                        uiUnlockHintVisible = !uiUnlockHintVisible
                                    }
                                    break
                                }
                                if (hypot((ch.position.x - downPos.x).toDouble(), (ch.position.y - downPos.y).toDouble()) > touchSlop) {
                                    moved = true
                                }
                            }
                            return@awaitEachGesture
                        }

                        // Modes: 0=undecided, 1=vertical drag, 2=horizontal timeline swipe, 3=long-press 2x, 4=tap up, 5=cancelled/ignored
                        var mode = 0
                        var upPos = downPos
                        var vDragAccum = 0f
                        var vIsLeft = true
                        var vStartVal = 0.5f

                        var hStartPosMs = 0L
                        var hDurationMs = 0L
                        var hCurrentTargetMs = 0L

                        while (mode == 0) {
                            val remainingMs = (longPressTimeoutMs - (System.currentTimeMillis() - downTime)).coerceAtLeast(1L)
                            val ev = withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                            if (ev == null) {
                                if (!inControlBarZone && !isLive && player != null && uiActiveSheet == null && !uiShowDownloadPicker && uiErrorMsg == null) {
                                    mode = 3
                                    pendingSingleTapJob?.cancel()
                                    pendingSingleTapJob = null
                                    lastTapUpAtMs = 0L
                                    activateLongPress2xSpeed()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                } else {
                                    mode = 5
                                }
                                break
                            }
                            val ch = ev.changes.firstOrNull { it.id == down.id }
                            if (ch == null || ch.isConsumed || ev.changes.count { it.pressed } > 1) {
                                mode = 5
                                break
                            }
                            if (!ch.pressed) {
                                upPos = ch.position
                                mode = 4
                                break
                            }
                            val dx = ch.position.x - downPos.x
                            val dy = ch.position.y - downPos.y
                            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                            if (dist > touchSlop) {
                                val edgeMarginPx = 24.dp.toPx()
                                val nearEdge = downPos.x < edgeMarginPx || downPos.x > (size.width - edgeMarginPx)
                                if (!inControlBarZone && !nearEdge && abs(dx) > abs(dy) * 1.2f && !isLive && effectiveSeekDurationMs() > 0L) {
                                    pendingSingleTapJob?.cancel()
                                    pendingSingleTapJob = null
                                    lastTapUpAtMs = 0L
                                    mode = 2
                                    hDurationMs = effectiveSeekDurationMs()
                                    hStartPosMs = captureGestureSeekBasePosMs().coerceIn(0L, hDurationMs)
                                    hCurrentTargetMs = hStartPosMs
                                    uiIsScrubbing = true
                                    uiHorizontalScrubVisible = true
                                    uiHorizontalScrubDeltaMs = 0L
                                    uiScrubTargetMs = hStartPosMs
                                    ch.consume()
                                } else if (!inControlBarZone && abs(dy) >= abs(dx)) {
                                    pendingSingleTapJob?.cancel()
                                    pendingSingleTapJob = null
                                    lastTapUpAtMs = 0L
                                    mode = 1
                                    vDragAccum = 0f
                                    vIsLeft = downPos.x < size.width * 0.5f
                                    vStartVal = if (vIsLeft) {
                                        val cur = window.attributes.screenBrightness
                                        if (cur < 0f) 0.5f else cur.coerceIn(0.03f, 1f)
                                    } else {
                                        val am = getSystemService(AUDIO_SERVICE) as AudioManager
                                        val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxV.toFloat()
                                    }
                                    ch.consume()
                                } else {
                                    mode = 5
                                }
                            }
                        }

                        when (mode) {
                            1 -> {
                                var prevY = downPos.y
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val dragAmount = ch.position.y - prevY
                                    prevY = ch.position.y
                                    ch.consume()
                                    vDragAccum -= dragAmount
                                    val h = size.height.toFloat().coerceAtLeast(400f)
                                    val next = (vStartVal + (vDragAccum / (h * 0.65f))).coerceIn(0f, 1f)
                                    if (vIsLeft) {
                                        val b = next.coerceIn(0.03f, 1f)
                                        val lp = window.attributes
                                        lp.screenBrightness = b
                                        window.attributes = lp
                                        uiGestureType = "brightness"
                                        uiGestureValue = b
                                    } else {
                                        val am = getSystemService(AUDIO_SERVICE) as AudioManager
                                        val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val targetVol = kotlin.math.round(next * maxV).toInt().coerceIn(0, maxV)
                                        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        uiGestureType = "volume"
                                        uiGestureValue = targetVol.toFloat() / maxV.toFloat()
                                    }
                                    uiGestureSeq++
                                }
                            }
                            2 -> {
                                try {
                                    val spanMs = minOf(hDurationMs, 180_000L).coerceAtLeast(30_000L)
                                    val widthPx = size.width.toFloat().coerceAtLeast(300f)
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) break
                                        ch.consume()
                                        val totalDx = ch.position.x - downPos.x
                                        val deltaMs = ((totalDx / widthPx) * spanMs).toLong()
                                        val nextTarget = (hStartPosMs + deltaMs).coerceIn(0L, hDurationMs)
                                        hCurrentTargetMs = nextTarget
                                        uiScrubTargetMs = nextTarget
                                        uiHorizontalScrubDeltaMs = nextTarget - hStartPosMs
                                    }
                                    val commitTarget = hCurrentTargetMs
                                    uiHorizontalScrubVisible = false
                                    performSeekToPositionMs(commitTarget)
                                } finally {
                                    uiHorizontalScrubVisible = false
                                    uiHorizontalScrubDeltaMs = 0L
                                    uiIsScrubbing = false
                                    uiScrubTargetMs = -1L
                                }
                            }
                            3 -> {
                                try {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val anyPressed = ev.changes.any { it.pressed }
                                        ev.changes.forEach { it.consume() }
                                        if (!anyPressed) break
                                    }
                                } finally {
                                    deactivateLongPress2xSpeed()
                                }
                            }
                            4 -> {
                                val now = System.currentTimeMillis()
                                if (isLive) {
                                    uiControlsVisible = !uiControlsVisible
                                } else {
                                    val tapDist = hypot((upPos.x - lastTapPos.x).toDouble(), (upPos.y - lastTapPos.y).toDouble())
                                    if (lastTapUpAtMs > 0L && (now - lastTapUpAtMs) <= doubleTapTimeoutMs && tapDist <= 90.dp.toPx()) {
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = null
                                        lastTapUpAtMs = 0L
                                        val width = size.width.toFloat().coerceAtLeast(1f)
                                        val isForward = upPos.x >= width * 0.5f
                                        performSeekDelta(isForward, stepSeconds)
                                    } else {
                                        lastTapUpAtMs = now
                                        lastTapPos = upPos
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = gestureScope.launch {
                                            delay(doubleTapTimeoutMs)
                                            uiControlsVisible = !uiControlsVisible
                                            lastTapUpAtMs = 0L
                                        }
                                    }
                                }
                            }
                            else -> {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    if (ev.changes.none { it.pressed }) break
                                }
                            }
                        }
                    }
                }
        ) {
            // Subtle top + bottom scrims when controls visible
            AnimatedVisibility(
                visible = uiControlsVisible && !uiLocked && uiErrorMsg == null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.62f),
                                0.24f to Color.Transparent,
                                0.68f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.78f)
                            )
                        )
                )
            }

            // Minimal centered smoked-glass loading indicator
            if ((uiProviderDiscovery || uiIsBuffering) && uiErrorMsg == null) {
                val animateLoader = remember { prefs.getPlayerLoadingAnimationEnabled() }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .frostedGlass(CircleShape, baseTint = PlayerGlassColors.GlassElevated, sheenTopAlpha = 0.12f, borderAlpha = 0.24f)
                        .padding(10.dp)
                ) {
                    Material3ExpressiveLoader(
                        size = 42.dp,
                        color = Color.White,
                        containerColor = Color.Transparent,
                        animate = animateLoader
                    )
                }
            }

            // Independent Left Rewind Seek Smoked Glass Pill
            AnimatedVisibility(
                visible = uiLeftSeekVisible && !uiLocked,
                enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.88f, animationSpec = tween(130)),
                exit = fadeOut(tween(170)) + scaleOut(targetScale = 0.92f, animationSpec = tween(170)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 42.dp)
            ) {
                Box(
                    modifier = Modifier.frostedGlass(
                        shape = RoundedCornerShape(22.dp),
                        baseTint = PlayerGlassColors.GlassElevated,
                        sheenTopAlpha = 0.12f,
                        borderAlpha = 0.24f
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "-${uiLeftSeekAccumSec}s",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Independent Right Forward Seek Smoked Glass Pill
            AnimatedVisibility(
                visible = uiRightSeekVisible && !uiLocked,
                enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.88f, animationSpec = tween(130)),
                exit = fadeOut(tween(170)) + scaleOut(targetScale = 0.92f, animationSpec = tween(170)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(horizontal = 42.dp)
            ) {
                Box(
                    modifier = Modifier.frostedGlass(
                        shape = RoundedCornerShape(22.dp),
                        baseTint = PlayerGlassColors.GlassElevated,
                        sheenTopAlpha = 0.12f,
                        borderAlpha = 0.24f
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "+${uiRightSeekAccumSec}s",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Brightness / Volume Vertical Smoked Glass HUD
            AnimatedVisibility(
                visible = uiGestureType != null && !uiLocked,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 20.dp)
            ) {
                Box(
                    modifier = Modifier.frostedGlass(
                        shape = RoundedCornerShape(50),
                        baseTint = PlayerGlassColors.GlassElevated,
                        sheenTopAlpha = 0.12f,
                        borderAlpha = 0.22f
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (uiGestureType == "brightness") Icons.Rounded.BrightnessHigh else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        LinearProgressIndicator(
                            progress = { uiGestureValue.coerceIn(0f, 1f) },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.22f),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .width(104.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        Text(
                            text = "${(uiGestureValue * 100).toInt()}%",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Top-center Long-Press 2.0x Speed Pill HUD
            AnimatedVisibility(
                visible = uiLongPress2xActive && !uiLocked && !isLive && uiErrorMsg == null,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.90f, animationSpec = tween(140)),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f, animationSpec = tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .padding(top = 14.dp)
            ) {
                val speedPulse by rememberInfiniteTransition(label = "speed2xPulse").animateFloat(
                    initialValue = 0.55f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "speed2xAlpha"
                )
                Box(
                    modifier = Modifier.frostedGlass(
                        shape = RoundedCornerShape(50),
                        baseTint = PlayerGlassColors.GlassElevated,
                        sheenTopAlpha = 0.16f,
                        borderAlpha = 0.34f,
                        highlighted = true
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = "2.0x Speed",
                            tint = Color.White.copy(alpha = speedPulse),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "2.0x Speed",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Center Horizontal Timeline Swipe Scrub Preview Pill
            AnimatedVisibility(
                visible = uiHorizontalScrubVisible && uiScrubTargetMs >= 0L && !uiLocked && !isLive && uiErrorMsg == null,
                enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.92f, animationSpec = tween(120)),
                exit = fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 16.dp)
            ) {
                val scrubDur = maxOf(uiDurationMs, knownStreamDurationMs).coerceAtLeast(1L)
                val scrubTarget = uiScrubTargetMs.coerceIn(0L, scrubDur)
                val deltaSec = uiHorizontalScrubDeltaMs / 1000L
                val deltaSign = if (deltaSec >= 0L) "+" else "-"
                val deltaAbs = abs(deltaSec)
                val deltaFormatted = String.format(Locale.US, "%s%02d:%02d", deltaSign, deltaAbs / 60L, deltaAbs % 60L)
                Box(
                    modifier = Modifier.frostedGlass(
                        shape = RoundedCornerShape(20.dp),
                        baseTint = PlayerGlassColors.GlassElevated,
                        sheenTopAlpha = 0.14f,
                        borderAlpha = 0.28f,
                        highlighted = true
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formatPlayerTime(scrubTarget),
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "/ ${formatPlayerTime(scrubDur)}",
                                color = PlayerGlassColors.TextSecondary,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (scrubTarget.toFloat() / scrubDur.toFloat()).coerceIn(0f, 1f) },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.22f),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .width(150.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        Text(
                            text = deltaFormatted,
                            color = Color(0xFFD6DCE8),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Top & Bottom Icon-Only Smoked Glass Controls
            AnimatedVisibility(
                visible = uiControlsVisible && !uiLocked && uiErrorMsg == null && uiActiveSheet == null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    // TOP BAR: Back orb + clean shadow-lit title + icon-only orbs (no boxes around title or labels on buttons)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassIconOrb(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            size = 40.dp,
                            iconSize = 19.dp,
                            onClick = {
                                saveCurrentProgress()
                                finish()
                            }
                        )

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isLive) {
                                LivePulsingBadge()
                            }
                            Text(
                                text = streamTitle,
                                color = Color.White,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.72f),
                                        offset = Offset(0f, 1.5f),
                                        blurRadius = 8f
                                    )
                                )
                            )
                        }

                        GlassIconOrb(
                            icon = Icons.Rounded.AspectRatio,
                            contentDescription = "Aspect Ratio",
                            size = 40.dp,
                            iconSize = 19.dp,
                            onClick = {
                                uiResizeIdx = (uiResizeIdx + 1) % resizeModes.size
                                playerView.resizeMode = resizeModes[uiResizeIdx].first
                            }
                        )

                        if (isLive) {
                            GlassIconOrb(
                                icon = Icons.Rounded.FullscreenExit,
                                contentDescription = "Exit Fullscreen",
                                size = 40.dp,
                                iconSize = 19.dp,
                                onClick = { setLiveFullscreenMode(false) }
                            )
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            GlassIconOrb(
                                icon = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "Picture in Picture",
                                size = 40.dp,
                                iconSize = 18.dp,
                                onClick = { enterPipSafe() }
                            )
                        }

                        GlassIconOrb(
                            icon = Icons.Rounded.Lock,
                            contentDescription = "Lock Controls",
                            size = 40.dp,
                            iconSize = 18.dp,
                            onClick = {
                                deactivateLongPress2xSpeed()
                                uiLocked = true
                                uiUnlockHintVisible = true
                                uiControlsVisible = false
                            }
                        )
                    }

                    // CENTER TRANSPORT CLUSTER
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(32.dp)
                    ) {
                        if (!isLive) {
                            GlassIconOrb(
                                icon = Icons.Rounded.Replay10,
                                contentDescription = "Rewind",
                                size = 50.dp,
                                iconSize = 24.dp,
                                onClick = { performSeekDelta(false, stepSeconds) }
                            )
                        }

                        if (!uiIsBuffering) {
                            val playScale by animateFloatAsState(
                                targetValue = if (uiIsPlaying) 1.0f else 1.06f,
                                animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
                                label = "glassPlayScale"
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(66.dp)
                                    .graphicsLayer {
                                        scaleX = playScale
                                        scaleY = playScale
                                    }
                                    .frostedGlass(
                                        shape = CircleShape,
                                        baseTint = PlayerGlassColors.GlassElevated,
                                        sheenTopAlpha = 0.16f,
                                        borderAlpha = 0.32f,
                                        highlighted = true
                                    )
                                    .clickable {
                                        val exo = player ?: return@clickable
                                        handlePlayPauseToggle(exo)
                                    }
                            ) {
                                Icon(
                                    imageVector = if (uiIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (uiIsPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        if (!isLive) {
                            GlassIconOrb(
                                icon = Icons.Rounded.Forward10,
                                contentDescription = "Forward",
                                size = 50.dp,
                                iconSize = 24.dp,
                                onClick = { performSeekDelta(true, stepSeconds) }
                            )
                        }
                    }

                    // BOTTOM CONTROLS (Clean borderless scrim layout: sleek scrubber + icon-only glass orbs)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isLive) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                LivePulsingBadge()
                                GlassIconOrb(
                                    icon = Icons.Rounded.FastForward,
                                    contentDescription = "Live Edge",
                                    size = 38.dp,
                                    iconSize = 18.dp,
                                    onClick = {
                                        player?.let { p ->
                                            p.seekToDefaultPosition()
                                            p.prepare()
                                            p.playWhenReady = true
                                        }
                                    }
                                )
                            }
                        } else {
                            val duration = maxOf(uiDurationMs, knownStreamDurationMs).coerceAtLeast(0L)
                            val canSeek = duration > 0L
                            val livePos = if (canSeek) uiCurrentPosMs.coerceIn(0L, duration) else uiCurrentPosMs.coerceAtLeast(0L)
                            val displayTimeMs = if (uiIsScrubbing && uiScrubTargetMs >= 0L && canSeek) {
                                uiScrubTargetMs.coerceIn(0L, duration)
                            } else {
                                livePos
                            }
                            val sliderVal = if (canSeek) {
                                (displayTimeMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val bufferedFrac = if (canSeek) {
                                (uiBufferedPosMs.toFloat() / duration.toFloat()).coerceIn(sliderVal, 1f)
                            } else {
                                0f
                            }
                            val deltaMs = displayTimeMs - livePos
                            val deltaLabel = when {
                                abs(deltaMs) < 1_000L -> "0s"
                                deltaMs > 0L -> "+${formatPlayerTime(deltaMs)}"
                                else -> "-${formatPlayerTime(-deltaMs)}"
                            }

                            // Animated Seekbar Scrubbing Preview Tooltip anchored above thumb
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 42.dp)
                            ) {
                                val tooltipW = 122.dp
                                val maxTravel = (maxWidth - tooltipW).coerceAtLeast(0.dp)
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = effectiveScrubbing && canSeek,
                                    enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.86f, animationSpec = tween(140)),
                                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.90f, animationSpec = tween(130)),
                                    modifier = Modifier.offset(x = maxTravel * sliderVal)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .width(tooltipW)
                                            .frostedGlass(
                                                shape = RoundedCornerShape(14.dp),
                                                baseTint = PlayerGlassColors.GlassElevated,
                                                sheenTopAlpha = 0.18f,
                                                borderAlpha = 0.42f,
                                                highlighted = true
                                            )
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = formatPlayerTime(displayTimeMs),
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = deltaLabel,
                                            color = if (deltaMs >= 0L) Color(0xFF67E8F9) else Color(0xFFFCA5A5),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = formatPlayerTime(displayTimeMs),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.7f),
                                            offset = Offset(0f, 1f),
                                            blurRadius = 6f
                                        )
                                    )
                                )
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Frosted buffered track bar behind slider
                                    if (canSeek && bufferedFrac > sliderVal) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.White.copy(alpha = 0.12f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(bufferedFrac)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color(0xFF67E8F9).copy(alpha = 0.42f))
                                            )
                                        }
                                    }
                                    Slider(
                                        value = sliderVal,
                                        enabled = canSeek,
                                        interactionSource = sliderInteractionSource,
                                        onValueChange = { f ->
                                            val dur = maxOf(effectiveSeekDurationMs(), duration)
                                            if (dur > 0L) {
                                                uiIsScrubbing = true
                                                uiScrubTargetMs = (f * dur).toLong().coerceIn(0L, dur)
                                            }
                                        },
                                        onValueChangeFinished = {
                                            val dur = maxOf(effectiveSeekDurationMs(), duration)
                                            val targetMs = if (uiScrubTargetMs >= 0L) uiScrubTargetMs else displayTimeMs
                                            if (dur > 0L) {
                                                performSeekToPositionMs(targetMs)
                                            }
                                            uiIsScrubbing = false
                                            uiScrubTargetMs = -1L
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color(0xFF67E8F9),
                                            activeTrackColor = Color.White,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Text(
                                    text = formatPlayerTime(duration),
                                    color = PlayerGlassColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    style = TextStyle(
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.7f),
                                            offset = Offset(0f, 1f),
                                            blurRadius = 6f
                                        )
                                    )
                                )
                            }
                        }

                        // Modern Frosted Pill HUD housing smoked-glass action orbs
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .frostedGlass(
                                        shape = RoundedCornerShape(50),
                                        baseTint = PlayerGlassColors.GlassBase,
                                        sheenTopAlpha = 0.14f,
                                        borderAlpha = 0.26f
                                    )
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                            if (fallbackUrls.isNotEmpty()) {
                                GlassIconOrb(
                                    icon = Icons.Rounded.Dns,
                                    contentDescription = "Servers",
                                    size = 42.dp,
                                    iconSize = 19.dp,
                                    highlighted = uiCurrentFallbackIdx >= 0,
                                    onClick = { uiActiveSheet = "servers" }
                                )
                            }
                            if (!isLive) {
                                GlassIconOrb(
                                    icon = Icons.Rounded.Speed,
                                    contentDescription = "Speed",
                                    size = 42.dp,
                                    iconSize = 19.dp,
                                    highlighted = abs(uiSpeed - 1.0f) > 0.01f,
                                    onClick = { uiActiveSheet = "speed" }
                                )
                            }
                            val activeQualityShort = uiTranscodeQuality ?: uiActiveQualityLabel
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(42.dp)
                                    .widthIn(min = 42.dp)
                                    .frostedGlass(
                                        shape = CircleShape,
                                        baseTint = if (activeQualityShort.isNotBlank() || !uiPreferredQualityPref.equals("Auto", true)) {
                                            PlayerGlassColors.GlassElevated
                                        } else {
                                            PlayerGlassColors.GlassBase
                                        },
                                        sheenTopAlpha = 0.12f,
                                        borderAlpha = 0.22f,
                                        highlighted = uiTranscodeQuality != null || !uiPreferredQualityPref.equals("Auto", true)
                                    )
                                    .clickable { uiActiveSheet = "quality" }
                                    .padding(horizontal = if (activeQualityShort.isNotBlank()) 11.dp else 0.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.HighQuality,
                                        contentDescription = "Quality",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    if (activeQualityShort.isNotBlank()) {
                                        Text(
                                            text = activeQualityShort,
                                            color = Color.White,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            GlassIconOrb(
                                icon = Icons.Rounded.Audiotrack,
                                contentDescription = "Audio",
                                size = 42.dp,
                                iconSize = 19.dp,
                                onClick = { uiActiveSheet = "audio" }
                            )
                            if (!isLive) {
                                GlassIconOrb(
                                    icon = Icons.Rounded.Subtitles,
                                    contentDescription = "Subtitles",
                                    size = 42.dp,
                                    iconSize = 19.dp,
                                    highlighted = uiHasSubtitles,
                                    onClick = { uiActiveSheet = "subtitles" }
                                )
                                GlassIconOrb(
                                    icon = Icons.Rounded.Tune,
                                    contentDescription = "Caption Style",
                                    size = 42.dp,
                                    iconSize = 19.dp,
                                    onClick = { uiActiveSheet = "subtitleStyle" }
                                )
                                    GlassIconOrb(
                                        icon = Icons.Rounded.Download,
                                        contentDescription = "Download",
                                        size = 42.dp,
                                        iconSize = 19.dp,
                                        onClick = { openDownloadQualityPicker() }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Locked screen floating smoked-glass unlock orb (icon-only)
            AnimatedVisibility(
                visible = uiLocked && uiUnlockHintVisible,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp)
            ) {
                GlassIconOrb(
                    icon = Icons.Rounded.LockOpen,
                    contentDescription = "Unlock Controls",
                    size = 48.dp,
                    iconSize = 21.dp,
                    highlighted = true,
                    onClick = {
                        uiLocked = false
                        uiUnlockHintVisible = false
                        uiControlsVisible = true
                    }
                )
            }

            // Skip Intro / Outro Smoked Glass Pill (powered by AniSkip + IntroDB)
            AnimatedVisibility(
                visible = uiShowSkipIntro && !uiShowNextEpCard && !uiLocked && uiErrorMsg == null && uiActiveSheet == null,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 112.dp)
            ) {
                Box(
                    modifier = Modifier
                        .frostedGlass(
                            shape = RoundedCornerShape(50),
                            baseTint = PlayerGlassColors.GlassElevated,
                            sheenTopAlpha = 0.14f,
                            borderAlpha = 0.30f,
                            highlighted = true
                        )
                        .clickable {
                            if (player == null) return@clickable
                            val dur = effectiveSeekDurationMs()
                            val seg = activeSkipSegment
                            val req = if (seg != null && seg.endMs > 0L) {
                                seg.endMs
                            } else if (uiSkipTargetMs > 0L) {
                                uiSkipTargetMs
                            } else {
                                currentPlaybackPositionMs() + prefs.getSettingInt("intro_duration_sec", 85).coerceIn(15, 240) * 1_000L
                            }
                            val isOutroSkip = seg?.type == "outro" || uiSkipPillLabel == "Skip Outro"
                            val target = if (dur > 0L) req.coerceAtMost(dur) else req
                            if (isOutroSkip) {
                                skipOutroDismissed = true
                                uiShowSkipIntro = false
                                if (!isLive && seasonNumber > 0 && episodeNumber > 0 && dur > 0L && (dur - target) <= 25_000L) {
                                    launchNextEpisode()
                                } else {
                                    performSeekToPositionMs(target)
                                }
                            } else {
                                performSeekToPositionMs(target)
                                skipIntroDismissed = true
                                uiShowSkipIntro = false
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (uiSkipPillSource.isNotBlank()) "$uiSkipPillLabel · $uiSkipPillSource" else uiSkipPillLabel,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Sleek 10-second Next Episode Auto-Countdown Card
            AnimatedVisibility(
                visible = uiShowNextEpCard && !uiLocked && uiErrorMsg == null && uiActiveSheet == null,
                enter = fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 2 },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 104.dp)
            ) {
                val nextEpNum = episodeNumber + 1
                val progress = ((10 - uiNextEpCountdownSec).coerceIn(0, 10) / 10f)
                Column(
                    modifier = Modifier
                        .widthIn(min = 246.dp, max = 290.dp)
                        .frostedGlass(
                            shape = RoundedCornerShape(18.dp),
                            baseTint = PlayerGlassColors.GlassDrawer,
                            sheenTopAlpha = 0.14f,
                            borderAlpha = 0.30f,
                            highlighted = true
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NEXT EPISODE IN ${uiNextEpCountdownSec}s",
                                color = Color(0xFF93C5FD),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = "S${seasonNumber}E$nextEpNum · $mediaTitle",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = Color(0xFF60A5FA),
                        trackColor = Color.White.copy(alpha = 0.18f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPillButton(
                            label = "Cancel",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                nextEpCancelled = true
                                uiShowNextEpCard = false
                            }
                        )
                        GlassPillButton(
                            label = "Play Now",
                            highlighted = true,
                            modifier = Modifier.weight(1f),
                            onClick = { launchNextEpisode() }
                        )
                    }
                }
            }

            // Playback Error Smoked Glass Card
            if (!uiErrorMsg.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xA605070C)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 400.dp)
                            .fillMaxWidth(0.86f)
                            .frostedGlass(
                                shape = RoundedCornerShape(24.dp),
                                baseTint = PlayerGlassColors.DangerTint,
                                sheenTopAlpha = 0.10f,
                                borderAlpha = 0.28f
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = uiErrorMsg.orEmpty(),
                                color = Color(0xFFFEE2E2),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlassPillButton(
                                    label = "Retry",
                                    icon = Icons.Rounded.Refresh,
                                    highlighted = true,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        uiErrorMsg = null
                                        uiIsBuffering = true
                                        triedUrls.clear()
                                        waitingForDiscoveryFallback = false
                                        live403RescueAttempted = false
                                        if (!isLive && mediaId > 0 && fallbackUrls.size <= 2 && liveMirrorDiscoveryJob?.isActive != true) {
                                            startBackgroundMirrorDiscovery()
                                        }
                                        switchToMirror(-1)
                                    }
                                )
                                if (fallbackUrls.isNotEmpty()) {
                                    GlassPillButton(
                                        label = "Servers",
                                        icon = Icons.Rounded.Dns,
                                        highlighted = false,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            uiErrorMsg = null
                                            uiActiveSheet = "servers"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Transparent Smoked Glass Side Panel (slides in from the right)
            var retainedSheetType by remember { mutableStateOf("quality") }
            uiActiveSheet?.let { retainedSheetType = it }

            AnimatedVisibility(
                visible = uiActiveSheet != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.24f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { uiActiveSheet = null }
                )
            }

            AnimatedVisibility(
                visible = uiActiveSheet != null,
                enter = slideInHorizontally(tween(240)) { it } + fadeIn(tween(200)),
                exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 12.dp, end = 14.dp)
            ) {
                PlayerGlassSidePanel(
                    sheetType = retainedSheetType,
                    onDismiss = { uiActiveSheet = null }
                )
            }

            // Animated Download Quality Picker (Landscape Compact Glass Modal)
            val playerDlSubtitle = if (seasonNumber > 0 && episodeNumber > 0) {
                listOfNotNull("S$seasonNumber · E$episodeNumber", episodeTitle?.ifBlank { null }).joinToString(" · ")
            } else {
                currentActiveProviderLabel()
            }
            com.ariful.euthopiar.ui.components.DownloadQualityPickerOverlay(
                visible = uiShowDownloadPicker,
                title = streamTitle.ifBlank { "AVOPLAY Media" },
                subtitle = playerDlSubtitle,
                posterPath = posterPath,
                candidates = uiDownloadCandidates,
                isLoading = uiDownloadLoading,
                statusText = uiDownloadStatus,
                errorMessage = uiDownloadError,
                defaultTurbo = com.ariful.euthopiar.downloads.UniversalDownloadEngine.getInstance(applicationContext).settings.value.turboMode,
                isLandscapeCompact = true,
                onDismiss = { uiShowDownloadPicker = false },
                onConfirmDownload = { candidate, turbo ->
                    startDownloadFromCandidate(candidate, turbo)
                }
            )
        }
    }

    @Composable
    private fun LivePulsingBadge() {
        val alpha by rememberInfiniteTransition(label = "liveBadge").animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(750, easing = LinearEasing), RepeatMode.Reverse),
            label = "liveDot"
        )
        Surface(
            color = Color(0xFFE50914),
            shape = RoundedCornerShape(50)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .alpha(alpha)
                        .clip(CircleShape)
                        .background(Color.White)
                )
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
        }
    }

    @Composable
    private fun GlassIconOrb(
        icon: ImageVector,
        contentDescription: String?,
        size: Dp,
        iconSize: Dp,
        highlighted: Boolean = false,
        onClick: () -> Unit
    ) {
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.90f else 1f,
            animationSpec = spring(stiffness = 440f, dampingRatio = 0.68f),
            label = "glassOrbScale"
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .frostedGlass(
                    shape = CircleShape,
                    baseTint = if (highlighted) PlayerGlassColors.GlassElevated else PlayerGlassColors.GlassBase,
                    sheenTopAlpha = 0.16f,
                    borderAlpha = 0.30f,
                    highlighted = highlighted
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick
                )
        ) {
            Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(iconSize))
        }
    }

    @Composable
    private fun GlassPillButton(
        label: String,
        icon: ImageVector? = null,
        highlighted: Boolean = false,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .frostedGlass(
                    shape = RoundedCornerShape(50),
                    baseTint = if (highlighted) PlayerGlassColors.GlassRowSelected else PlayerGlassColors.GlassRow,
                    sheenTopAlpha = 0.12f,
                    borderAlpha = if (highlighted) 0.36f else 0.16f,
                    highlighted = highlighted
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Text(label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }

    @Composable
    private fun PlayerGlassSidePanel(
        sheetType: String,
        onDismiss: () -> Unit
    ) {
        val headerTitle = when (sheetType) {
            "servers" -> "Servers"
            "speed" -> "Playback Speed"
            "quality" -> "Video Quality"
            "audio" -> "Audio & Equalizer"
            "audioFx" -> "Boost & Equalizer"
            "subtitles" -> "Subtitles"
            "subtitleStyle" -> "Caption Style"
            else -> "Options"
        }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(min = 276.dp, max = 340.dp)
                .frostedGlass(
                    shape = RoundedCornerShape(24.dp),
                    baseTint = PlayerGlassColors.GlassDrawer,
                    sheenTopAlpha = 0.12f,
                    borderAlpha = 0.22f
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = headerTitle,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    GlassIconOrb(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        size = 34.dp,
                        iconSize = 16.dp,
                        onClick = onDismiss
                    )
                }

                when (sheetType) {
                    "servers" -> {
                        val options = buildList {
                            add(
                                ServerOptionUi(
                                    mirrorIndex = -1,
                                    title = primaryProviderName.ifBlank { "Server 1" },
                                    url = streamUrl,
                                    format = primaryFormatHint.ifBlank { detectShortFormat(streamUrl) },
                                    hasDrm = primaryDrm != null,
                                    isActive = uiCurrentFallbackIdx == -1,
                                    language = if (isLive) primaryProviderLanguage.ifBlank {
                                        AvoRepository.detectLiveFeedLanguage(primaryProviderName, streamUrl)
                                    } else primaryProviderLanguage.takeIf { it.isNotBlank() && !it.equals("Original", true) }.orEmpty()
                                )
                            )
                            fallbackUrls.forEachIndexed { idx, fUrl ->
                                val fTitle = fallbackProviderNames.getOrNull(idx).orEmpty().ifBlank { "Server ${idx + 2}" }
                                val fLang = fallbackProviderLanguages.getOrNull(idx).orEmpty()
                                add(
                                    ServerOptionUi(
                                        mirrorIndex = idx,
                                        title = fTitle,
                                        url = fUrl,
                                        format = fallbackFormatHints.getOrNull(idx).orEmpty().ifBlank { detectShortFormat(fUrl) },
                                        hasDrm = fallbackDrms.getOrNull(idx) != null,
                                        isActive = uiCurrentFallbackIdx == idx,
                                        language = if (isLive) fLang.ifBlank {
                                            AvoRepository.detectLiveFeedLanguage(fTitle, fUrl)
                                        } else fLang.takeIf { it.isNotBlank() && !it.equals("Original", true) }.orEmpty()
                                    )
                                )
                            }
                        }
                        val liveServerPulse by rememberInfiniteTransition(label = "playerSrvPulse").animateFloat(
                            initialValue = 0.4f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                            label = "srvDotAlpha"
                        )
                        var drawerQuery by remember { mutableStateOf("") }
                        var drawerFilter by remember { mutableStateOf("All") }

                        // Smart preload: warm top 2 direct non-active backup mirrors while drawer is open
                        LaunchedEffect(options.size, uiCurrentFallbackIdx) {
                            withContext(Dispatchers.IO) {
                                options.asSequence()
                                    .filter { !it.isActive && it.url.startsWith("http", ignoreCase = true) && !it.url.startsWith("stremio-lazy://", ignoreCase = true) }
                                    .sortedBy { opt ->
                                        val low = "${opt.title} ${opt.language} ${opt.url}".lowercase(Locale.US)
                                        when {
                                            low.contains("hindi") || low.contains("dual") -> 0
                                            low.contains("720p") -> 1
                                            else -> 2
                                        }
                                    }
                                    .take(2)
                                    .forEach { opt ->
                                        runCatching {
                                            com.ariful.euthopiar.engine.StreamAcceleratorEngine.prewarmSelectedClickAsync(
                                                context = this@NativePlayerActivity,
                                                rawUrl = opt.url
                                            )
                                        }
                                    }
                            }
                        }

                        val filteredOptions = remember(options, drawerQuery, drawerFilter) {
                            val q = drawerQuery.trim().lowercase(Locale.US)
                            options.filter { opt ->
                                val hay = "${opt.title} ${opt.language} ${opt.format} ${opt.url}".lowercase(Locale.US)
                                val filterOk = when (drawerFilter) {
                                    "Hindi" -> hay.contains("hindi") || hay.contains("dual") || hay.contains("multi audio") || hay.contains("hin")
                                    "720p" -> hay.contains("720p") || hay.contains("720")
                                    "Direct" -> opt.format.equals("MP4", true) || opt.format.equals("MKV", true) || opt.url.contains(".mp4", true) || opt.url.contains(".mkv", true)
                                    else -> true
                                }
                                if (!filterOk) return@filter false
                                if (q.isEmpty()) true else hay.contains(q)
                            }
                        }

                        val nextFastOption = remember(options) {
                            options.firstOrNull { !it.isActive && !it.url.startsWith("stremio-lazy://", ignoreCase = true) }
                                ?: options.firstOrNull { !it.isActive }
                        }

                        if (isLive) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x1F10B981))
                                    .border(1.dp, Color(0x4410B981), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF34D399).copy(alpha = liveServerPulse))
                                )
                                Text(
                                    text = "${options.size} live mirrors · Auto-failover active",
                                    color = Color(0xFFA7F3D0),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (nextFastOption != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0x337C3AED), Color(0x3306B6D4))
                                        )
                                    )
                                    .border(1.dp, Color(0x6622D3EE), RoundedCornerShape(12.dp))
                                    .clickable {
                                        onDismiss()
                                        switchToMirror(nextFastOption.mirrorIndex)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = Color(0xFF67E8F9),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Next Fast: ${nextFastOption.title}",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (!isLive && options.size > 3) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.07f))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(14.dp)
                                )
                                BasicTextField(
                                    value = drawerQuery,
                                    onValueChange = { drawerQuery = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(Color(0xFF22D3EE)),
                                    textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        if (drawerQuery.isEmpty()) {
                                            Text("Search ${options.size} servers...", color = Color.White.copy(alpha = 0.42f), fontSize = 11.5.sp)
                                        }
                                        inner()
                                    }
                                )
                                if (drawerQuery.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable { drawerQuery = "" }
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf("All", "Hindi", "720p", "Direct"), key = { it }) { filterName ->
                                    val active = drawerFilter == filterName
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                when {
                                                    active && filterName == "Hindi" -> Color(0x4410B981)
                                                    active && filterName == "720p" -> Color(0x4406B6D4)
                                                    active -> Color.White.copy(alpha = 0.22f)
                                                    else -> Color.White.copy(alpha = 0.06f)
                                                }
                                            )
                                            .border(
                                                1.dp,
                                                when {
                                                    active && filterName == "Hindi" -> Color(0xFF34D399)
                                                    active && filterName == "720p" -> Color(0xFF22D3EE)
                                                    active -> Color.White.copy(alpha = 0.55f)
                                                    else -> Color.White.copy(alpha = 0.14f)
                                                },
                                                RoundedCornerShape(50)
                                            )
                                            .clickable { drawerFilter = filterName }
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = filterName,
                                            color = Color.White,
                                            fontSize = 10.5.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (filteredOptions.isEmpty()) {
                                item(key = "noFilteredServer") {
                                    Text(
                                        text = "No matching servers. Tap All to view all ${options.size}.",
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.padding(vertical = 18.dp, horizontal = 6.dp)
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = filteredOptions,
                                    key = { _, opt -> "${opt.mirrorIndex}-${opt.url.hashCode()}" },
                                    contentType = { _, _ -> "playerServerRow" }
                                ) { rowIdx, opt ->
                                    val preloaded = remember(opt.url) {
                                        StreamingPlaybackCacheManager.hasPreloadedParts(opt.url)
                                    }
                                    GlassServerOptionRow(
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = tween(180),
                                            placementSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                                            fadeOutSpec = tween(120)
                                        ),
                                        index = rowIdx,
                                        option = opt,
                                        isLiveMode = isLive,
                                        livePulse = liveServerPulse,
                                        isPreloaded = preloaded,
                                        onClick = {
                                            onDismiss()
                                            switchToMirror(opt.mirrorIndex)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    "speed" -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { spd ->
                                GlassOptionRow(
                                    title = if (spd == 1.0f) "Normal (1.0x)" else "${spd}x",
                                    subtitle = null,
                                    selected = abs(uiSpeed - spd) < 0.01f,
                                    onClick = {
                                        uiSpeed = spd
                                        player?.setPlaybackParameters(PlaybackParameters(spd))
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }

                    "quality" -> {
                        val videoTracks = extractTrackOptions(C.TRACK_TYPE_VIDEO)
                        val unifiedQualities = remember(
                            streamUrl,
                            primaryProviderName,
                            fallbackUrls,
                            fallbackProviderNames,
                            uiCurrentFallbackIdx,
                            uiActiveQualityLabel,
                            uiTranscodeQuality,
                            uiPreferredQualityPref,
                            videoTracks.size
                        ) {
                            collectUnifiedQualityOptions(videoTracks)
                        }
                        val activeTier = uiTranscodeQuality
                            ?: normalizeQualityTierLabel(uiActiveQualityLabel)
                            ?: if (uiPreferredQualityPref.equals("Auto", true)) "Auto" else normalizeQualityTierLabel(uiPreferredQualityPref) ?: "Auto"
                        val currentSummaryTitle = buildString {
                            append(uiTranscodeQuality ?: uiActiveQualityLabel.ifBlank { uiPreferredQualityPref })
                            if (uiActiveBitrateLabel.isNotBlank() && uiTranscodeQuality == null) {
                                append(" · ")
                                append(uiActiveBitrateLabel)
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Playing: $currentSummaryTitle",
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = uiActiveProvider.ifBlank { "Direct Stream" },
                                        color = PlayerGlassColors.TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            itemsIndexed(unifiedQualities) { _, qOpt ->
                                val isSelected = if (qOpt.tier == "Auto") {
                                    uiTranscodeQuality == null && videoTracks.none { it.selected } && uiPreferredQualityPref.equals("Auto", true)
                                } else {
                                    activeTier.equals(qOpt.tier, ignoreCase = true) && qOpt.isCurrentActive
                                }
                                GlassOptionRow(
                                    title = qOpt.tier,
                                    subtitle = qOpt.subtitle,
                                    selected = isSelected,
                                    onClick = {
                                        onDismiss()
                                        selectUnifiedQuality(qOpt.tier, videoTracks)
                                    }
                                )
                            }
                        }
                    }

                    "audio" -> {
                        val tracks = extractTrackOptions(C.TRACK_TYPE_AUDIO)
                        val prefLangRaw = prefs.getPreferredAudioLanguages().firstOrNull().orEmpty().lowercase()
                        val prefLang = normalizeLanguageCode(prefLangRaw)
                        val unifiedLanguages = remember(
                            streamUrl,
                            primaryProviderName,
                            primaryProviderLanguage,
                            fallbackUrls,
                            fallbackProviderNames,
                            fallbackProviderLanguages,
                            uiCurrentFallbackIdx,
                            tracks.size,
                            prefLang
                        ) {
                            collectUnifiedAudioOptions(tracks)
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                val boostNow = AudioFxManager.boostPercent
                                val eqNow = AudioFxManager.eqEnabled
                                GlassOptionRow(
                                    title = "Audio Boost & Equalizer",
                                    subtitle = "Boost: ${boostNow}% · EQ: ${if (eqNow) AudioFxManager.eqPreset else "Off"}",
                                    selected = boostNow > 100 || eqNow,
                                    onClick = { uiActiveSheet = "audioFx" }
                                )
                            }
                            itemsIndexed(unifiedLanguages) { _, langOpt ->
                                val isSelected = if (langOpt.code.isBlank()) {
                                    prefLang.isBlank() && tracks.none { it.selected }
                                } else {
                                    langOpt.isActive || (prefLang == langOpt.code && tracks.none { it.selected && !matchesAudioTrackLanguage(it, langOpt.code) })
                                }
                                GlassOptionRow(
                                    title = langOpt.displayName,
                                    subtitle = langOpt.subtitle,
                                    selected = isSelected,
                                    onClick = {
                                        onDismiss()
                                        applyPreferredAudioLanguage(langOpt.code, langOpt.displayName, tracks)
                                    }
                                )
                            }
                        }
                    }

                    "audioFx" -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SharedAudioFxPanel(
                                context = this@NativePlayerActivity,
                                accentColor = Color(0xFF60A5FA)
                            )
                        }
                    }

                    "subtitles" -> {
                        val tracks = extractTrackOptions(C.TRACK_TYPE_TEXT)
                        val isOff = player?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true ||
                            tracks.none { it.selected }
                        val delayLabel = if (uiSubtitleDelayMs == 0L) "0.0s" else "%+.1fs".format(uiSubtitleDelayMs / 1000f)
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Subtitle Sync Controls (-0.5s / +0.5s / Reset)
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Subtitle Sync", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = delayLabel,
                                            color = if (uiSubtitleDelayMs != 0L) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.72f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        GlassPillButton(
                                            label = "-0.5s",
                                            modifier = Modifier.weight(1f),
                                            onClick = { adjustSubtitleDelay(-500L) }
                                        )
                                        GlassPillButton(
                                            label = "-0.1s",
                                            modifier = Modifier.weight(1f),
                                            onClick = { adjustSubtitleDelay(-100L) }
                                        )
                                        GlassPillButton(
                                            label = "Reset",
                                            modifier = Modifier.weight(0.9f),
                                            onClick = { adjustSubtitleDelay(0L, reset = true) }
                                        )
                                        GlassPillButton(
                                            label = "+0.1s",
                                            modifier = Modifier.weight(1f),
                                            onClick = { adjustSubtitleDelay(100L) }
                                        )
                                        GlassPillButton(
                                            label = "+0.5s",
                                            modifier = Modifier.weight(1f),
                                            onClick = { adjustSubtitleDelay(500L) }
                                        )
                                    }
                                }
                            }

                            // Online Subtitle Search (OpenSubtitles REST — zero key)
                            item {
                                GlassPillButton(
                                    label = if (uiOnlineSubSearching) "Searching OpenSubtitles..." else "Search Online Subtitles",
                                    highlighted = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        if (!uiOnlineSubSearching) searchOnlineSubtitlesNow()
                                    }
                                )
                            }

                            if (uiOnlineSubResults.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "ONLINE RESULTS (${uiOnlineSubResults.size})",
                                        color = Color(0xFF93C5FD),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.8.sp,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                itemsIndexed(uiOnlineSubResults) { _, opt ->
                                    val isLoadingThis = uiOnlineSubLoadingId == opt.id
                                    GlassOptionRow(
                                        title = if (isLoadingThis) "Loading ${opt.language}..." else opt.fileName,
                                        subtitle = "${opt.language} · ${opt.format.uppercase()} · ${opt.downloads} DL",
                                        selected = activeOnlineSubtitleLabel == opt.fileName,
                                        onClick = {
                                            if (uiOnlineSubLoadingId == null) {
                                                loadOnlineSubtitleOption(opt)
                                            }
                                        }
                                    )
                                }
                            } else if (uiOnlineSubSearchedOnce && !uiOnlineSubSearching) {
                                item {
                                    Text(
                                        text = "No matching online subtitles found.",
                                        color = Color.White.copy(alpha = 0.6f),
                                        fontSize = 11.5.sp
                                    )
                                }
                            }

                            item {
                                Text(
                                    text = "PLAYER TRACKS",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            item {
                                GlassOptionRow(
                                    title = "Off",
                                    subtitle = "Disable subtitles",
                                    selected = isOff,
                                    onClick = {
                                        player?.let { exo ->
                                            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                                .build()
                                        }
                                        onDismiss()
                                    }
                                )
                            }
                            itemsIndexed(tracks) { _, opt ->
                                GlassOptionRow(
                                    title = opt.label,
                                    subtitle = null,
                                    selected = opt.selected && !isOff,
                                    onClick = {
                                        selectTrackOption(C.TRACK_TYPE_TEXT, opt)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }

                    "subtitleStyle" -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassPillButton(
                                    label = "Smaller (A-)",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        subtitleScale = (subtitleScale - 0.12f).coerceAtLeast(0.7f)
                                        uiSubtitleScaleState = subtitleScale
                                        applySubtitleStyle()
                                    }
                                )
                                GlassPillButton(
                                    label = "Larger (A+)",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        subtitleScale = (subtitleScale + 0.12f).coerceAtMost(1.8f)
                                        uiSubtitleScaleState = subtitleScale
                                        applySubtitleStyle()
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    AndroidColor.WHITE to "White",
                                    AndroidColor.YELLOW to "Yellow",
                                    AndroidColor.CYAN to "Cyan"
                                ).forEach { (c, label) ->
                                    GlassPillButton(
                                        label = label,
                                        highlighted = uiSubtitleColorState == c,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            subtitleForeground = c
                                            uiSubtitleColorState = c
                                            applySubtitleStyle()
                                        }
                                    )
                                }
                            }
                            GlassOptionRow(
                                title = if (uiSubtitleBgDarkState) "Dark Box Background: ON" else "Dark Box Background: OFF",
                                subtitle = "Toggle translucent caption backdrop",
                                selected = uiSubtitleBgDarkState,
                                onClick = {
                                    uiSubtitleBgDarkState = !uiSubtitleBgDarkState
                                    subtitleBackground = if (uiSubtitleBgDarkState) AndroidColor.argb(190, 0, 0, 0) else AndroidColor.TRANSPARENT
                                    applySubtitleStyle()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun GlassOptionRow(
        title: String,
        subtitle: String?,
        selected: Boolean,
        onClick: () -> Unit
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .frostedGlass(
                    shape = RoundedCornerShape(14.dp),
                    baseTint = if (selected) PlayerGlassColors.GlassRowSelected else PlayerGlassColors.GlassRow,
                    sheenTopAlpha = if (selected) 0.14f else 0.06f,
                    borderAlpha = if (selected) 0.36f else 0.14f,
                    highlighted = selected
                )
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = PlayerGlassColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    @Composable
    private fun GlassServerOptionRow(
        index: Int,
        option: ServerOptionUi,
        isLiveMode: Boolean,
        livePulse: Float,
        isPreloaded: Boolean = false,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
    ) {
        val alphaAnim = remember { Animatable(0f) }
        val slideAnim = remember { Animatable(24f) }
        LaunchedEffect(Unit) {
            delay((index.coerceAtMost(8)) * 20L)
            launch { alphaAnim.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
            launch { slideAnim.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)) }
        }
        val isLazyMirror = option.url.startsWith("stremio-lazy://", ignoreCase = true)
        val fmtLabel = option.format.uppercase().ifBlank { if (isLazyMirror) "FAST RESOLVE" else "STREAM" }
        val isHindiTag = remember(option.title, option.language) {
            val low = "${option.title} ${option.language}".lowercase(Locale.US)
            low.contains("hindi") || low.contains("dual") || low.contains("multi audio")
        }
        val is720Tag = remember(option.title, option.url) {
            "${option.title} ${option.url}".lowercase(Locale.US).contains("720p")
        }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = alphaAnim.value
                    translationX = slideAnim.value
                }
                .frostedGlass(
                    shape = RoundedCornerShape(14.dp),
                    baseTint = if (option.isActive) PlayerGlassColors.GlassRowSelected else PlayerGlassColors.GlassRow,
                    sheenTopAlpha = if (option.isActive) 0.16f else 0.06f,
                    borderAlpha = if (option.isActive) 0.42f else 0.14f,
                    highlighted = option.isActive
                )
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (option.isActive) Color(0x3310B981) else Color.White.copy(alpha = 0.08f)
                        )
                        .border(
                            1.dp,
                            if (option.isActive) Color(0xAA34D399) else Color.White.copy(alpha = 0.16f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (option.isActive && isLiveMode) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF34D399).copy(alpha = livePulse))
                        )
                    } else {
                        Text(
                            text = "${index + 1}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = option.title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (option.isActive) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (isLazyMirror) Color(0x2838BDF8) else Color.White.copy(alpha = 0.10f))
                                .padding(horizontal = 5.dp, vertical = 1.5.dp)
                        ) {
                            Text(
                                text = if (isLazyMirror) "$fmtLabel · LAZY" else fmtLabel,
                                color = if (isLazyMirror) Color(0xFF7DD3FC) else PlayerGlassColors.TextSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (isPreloaded) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0x2A06B6D4))
                                    .border(1.dp, Color(0x5522D3EE), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = "READY",
                                    color = Color(0xFF67E8F9),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        if (is720Tag) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0x2806B6D4))
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = "720p",
                                    color = Color(0xFF67E8F9),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        if (option.language.isNotBlank() || isHindiTag) {
                            val badgeText = if (option.language.isNotBlank()) option.language.uppercase() else "HINDI"
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (isHindiTag) Color(0x2A10B981) else Color(0x2A3B82F6))
                                    .border(1.dp, if (isHindiTag) Color(0x5534D399) else Color(0x5560A5FA), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    color = if (isHindiTag) Color(0xFF6EE7B7) else Color(0xFF93C5FD),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        if (option.hasDrm) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0x2AF59E0B))
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = "DRM",
                                    color = Color(0xFFFCD34D),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
                if (option.isActive) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    private fun extractTrackOptions(trackType: Int): List<TrackOptionUi> {
        val exo = player ?: return emptyList()
        val result = mutableListOf<TrackOptionUi>()
        exo.currentTracks.groups.forEachIndexed { gIdx, group ->
            if (group.type != trackType || !group.isSupported) return@forEachIndexed
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val fmt = group.getTrackFormat(tIdx)
                val label = when (trackType) {
                    C.TRACK_TYPE_VIDEO -> {
                        val h = fmt.height
                        val brMbps = if (fmt.bitrate > 0) String.format(Locale.US, " · %.1f Mbps", fmt.bitrate / 1_000_000.0) else ""
                        if (h > 0) "${h}p$brMbps" else fmt.label ?: "Track ${result.size + 1}"
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        val lang = formatLanguageDisplayName(fmt.language)
                        val ch = if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
                        val baseLabel = when {
                            !fmt.label.isNullOrBlank() && !fmt.label.equals("und", true) -> fmt.label
                            !lang.isNullOrBlank() -> lang
                            else -> null
                        }
                        listOfNotNull(baseLabel, ch.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { "Audio ${result.size + 1}" }
                    }
                    else -> {
                        val lang = formatLanguageDisplayName(fmt.language)
                        fmt.label?.takeIf { it.isNotBlank() && !it.equals("und", true) } ?: lang ?: "Subtitle ${result.size + 1}"
                    }
                }
                result.add(
                    TrackOptionUi(
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        label = label,
                        selected = group.isTrackSelected(tIdx),
                        rawGroup = group
                    )
                )
            }
        }
        return result
    }

    private data class DirectQualityMirrorUi(
        val mirrorIndex: Int,
        val qualityLabel: String,
        val providerSummary: String,
        val isActive: Boolean
    )

    private data class UnifiedQualityOptionUi(
        val tier: String,
        val subtitle: String,
        val isCurrentActive: Boolean,
        val mirrorIndex: Int? = null
    )

    private data class UnifiedAudioOptionUi(
        val code: String,
        val displayName: String,
        val subtitle: String,
        val isActive: Boolean
    )

    private fun normalizeProviderFamilyKey(rawName: String): String {
        val base = rawName.substringBefore("·").substringBefore("-").substringBefore("(").trim().lowercase()
        return base.replace(Regex("\\s*(4k|2160p?|1080p?|720p?|480p?|360p?|hd|fhd|uhd|direct|server|mirror|\\d+)$"), "").trim()
            .ifBlank { rawName.trim().lowercase() }
    }

    private fun normalizeQualityTierLabel(rawText: String): String? {
        val lower = rawText.lowercase()
        return when {
            lower.contains("2160") || lower.contains("4k") || lower.contains("uhd") -> "4K"
            lower.contains("1080") || lower.contains("fhd") -> "1080p"
            lower.contains("720") -> "720p"
            lower.contains("480") -> "480p"
            lower.contains("360") -> "360p"
            else -> null
        }
    }

    private fun tierMatchesVideoTrack(option: TrackOptionUi, tier: String): Boolean {
        val h = runCatching { option.rawGroup.getTrackFormat(option.trackIndex).height }.getOrDefault(0)
        val w = runCatching { option.rawGroup.getTrackFormat(option.trackIndex).width }.getOrDefault(0)
        return when (tier) {
            "4K" -> h >= 2000 || w >= 3600
            "1080p" -> h in 900..1999 || w in 1600..3599
            "720p" -> h in 600..899 || w in 1100..1599
            "480p" -> h in 420..599
            "360p" -> h in 1..419
            else -> false
        }
    }

    private fun collectUnifiedQualityOptions(videoTracks: List<TrackOptionUi>): List<UnifiedQualityOptionUi> {
        val tierOrder = listOf("4K", "1080p", "720p", "480p", "360p")
        val currentFamily = normalizeProviderFamilyKey(currentActiveProviderLabel())
        val allMirrors = buildList {
            if (streamUrl.isNotBlank()) {
                add(Triple(-1, primaryProviderName.ifBlank { "Primary Server" }, streamUrl))
            }
            fallbackUrls.forEachIndexed { idx, url ->
                add(Triple(idx, fallbackProviderNames.getOrNull(idx).orEmpty().ifBlank { "Server ${idx + 2}" }, url))
            }
        }.filterNot { (_, _, url) ->
            isP2pStreamUrl(url)
        }

        val activeTier = uiTranscodeQuality ?: normalizeQualityTierLabel(uiActiveQualityLabel)
        val out = mutableListOf(
            UnifiedQualityOptionUi(
                tier = "Auto",
                subtitle = "Adapts automatically",
                isCurrentActive = uiTranscodeQuality == null && videoTracks.none { it.selected }
            )
        )

        tierOrder.forEach { tier ->
            val embeddedTrack = videoTracks.firstOrNull { tierMatchesVideoTrack(it, tier) }
            val candidates = allMirrors.filter { normalizeQualityTierLabel("${it.second} ${it.third}") == tier }
            val sameProviderMirror = candidates.firstOrNull {
                it.first != uiCurrentFallbackIdx && normalizeProviderFamilyKey(it.second) == currentFamily
            }
            val activeMirror = candidates.firstOrNull { it.first == uiCurrentFallbackIdx }
            val otherProviderMirror = candidates.firstOrNull {
                it.first != uiCurrentFallbackIdx && normalizeProviderFamilyKey(it.second) != currentFamily
            }
            val subtitle = when {
                embeddedTrack != null -> if (embeddedTrack.selected && uiTranscodeQuality == null) "Playing on current server" else "Available on current server"
                activeMirror != null && uiTranscodeQuality == null -> "Playing on current server"
                sameProviderMirror != null -> "Same provider"
                otherProviderMirror != null -> "Switches to ${otherProviderMirror.second.substringBefore(" ·").take(22)}"
                !isLive && !prefs.isZeroBackendMode() && tier != "4K" -> "Cloud quality"
                else -> "Adaptive cap"
            }
            val isThisTierActive = (embeddedTrack?.selected == true && uiTranscodeQuality == null) ||
                (activeMirror != null && uiTranscodeQuality == null && activeTier == tier) ||
                (uiTranscodeQuality == tier)
            val chosenMirrorIdx = sameProviderMirror?.first ?: activeMirror?.first ?: otherProviderMirror?.first
            out.add(
                UnifiedQualityOptionUi(
                    tier = tier,
                    subtitle = subtitle,
                    isCurrentActive = isThisTierActive,
                    mirrorIndex = chosenMirrorIdx
                )
            )
        }
        return out
    }

    private fun selectUnifiedQuality(tier: String, videoTracks: List<TrackOptionUi>) {
        if (tier.equals("Auto", ignoreCase = true)) {
            uiPreferredQualityPref = "Auto"
            prefs.setPreferredQuality("Auto")
            if (uiTranscodeQuality != null) {
                revertFromTranscodeQuality()
            } else {
                clearTrackOverride(C.TRACK_TYPE_VIDEO)
            }
            showFailoverPill("Quality: Auto")
            return
        }

        uiPreferredQualityPref = tier
        prefs.setPreferredQuality(tier)

        // 1. Same active stream embedded video track (instant, zero reload)
        val matchingTrack = videoTracks.firstOrNull { tierMatchesVideoTrack(it, tier) }
        if (matchingTrack != null && uiTranscodeQuality == null) {
            applyPreferredQualityCap(tier)
            selectTrackOption(C.TRACK_TYPE_VIDEO, matchingTrack)
            uiActiveQualityLabel = tier
            showFailoverPill("Quality: $tier")
            return
        }

        // 2. Same provider mirror with this quality (preserves exact position)
        val currentFamily = normalizeProviderFamilyKey(currentActiveProviderLabel())
        val allMirrors = buildList {
            if (streamUrl.isNotBlank()) {
                add(Triple(-1, primaryProviderName.ifBlank { "Primary Server" }, streamUrl))
            }
            fallbackUrls.forEachIndexed { idx, url ->
                add(Triple(idx, fallbackProviderNames.getOrNull(idx).orEmpty().ifBlank { "Server ${idx + 2}" }, url))
            }
        }.filterNot { (_, _, url) ->
            isP2pStreamUrl(url)
        }
        val candidates = allMirrors.filter { normalizeQualityTierLabel("${it.second} ${it.third}") == tier }
        val activeMatch = candidates.firstOrNull { it.first == currentFallbackIdx }
        if (activeMatch != null && uiTranscodeQuality == null) {
            applyPreferredQualityCap(tier)
            uiActiveQualityLabel = tier
            showFailoverPill("Already playing $tier")
            return
        }
        val sameProviderMatch = candidates.firstOrNull {
            it.first != currentFallbackIdx && normalizeProviderFamilyKey(it.second) == currentFamily
        }
        if (sameProviderMatch != null) {
            uiActiveQualityLabel = tier
            showFailoverPill("Switching to $tier...")
            switchToMirror(sameProviderMatch.first)
            return
        }

        // 3. Alternative provider with this quality (preserves exact position)
        val otherProviderMatch = candidates.firstOrNull { it.first != currentFallbackIdx }
        if (otherProviderMatch != null) {
            uiActiveQualityLabel = tier
            showFailoverPill("Switching to $tier...")
            switchToMirror(otherProviderMatch.first)
            return
        }

        // 4. Optional cloud transcode only when backend mode is active
        if (!isLive && !prefs.isZeroBackendMode() && tier != "4K" &&
            !currentActiveUrl().startsWith("stremio-lazy://", true)
        ) {
            switchToServerTranscodeQuality(tier)
            return
        }

        // 5. Fallback adaptive cap on current provider (only report cap when multiple video tracks exist)
        if (uiTranscodeQuality != null) {
            revertFromTranscodeQuality()
            showFailoverPill("Quality: Auto")
        } else if (videoTracks.size > 1) {
            applyPreferredQualityCap(tier)
            showFailoverPill("Quality capped to $tier")
        } else {
            applyPreferredQualityCap(tier)
            showFailoverPill("Single-resolution stream · Saved $tier preference")
        }
    }

    private fun collectDirectQualityMirrors(): List<DirectQualityMirrorUi> {
        val allEntries = buildList {
            if (streamUrl.isNotBlank()) {
                add(Triple(-1, primaryProviderName.ifBlank { "Primary Server" }, streamUrl))
            }
            fallbackUrls.forEachIndexed { idx, url ->
                add(Triple(idx, fallbackProviderNames.getOrNull(idx).orEmpty().ifBlank { "Server ${idx + 2}" }, url))
            }
        }.filterNot { (_, _, url) ->
            isP2pStreamUrl(url)
        }

        val tierOrder = listOf("4K", "1080p", "720p", "480p", "360p")
        val grouped = linkedMapOf<String, MutableList<Triple<Int, String, String>>>()
        allEntries.forEach { entry ->
            val tier = normalizeQualityTierLabel("${entry.second} ${entry.third}") ?: return@forEach
            grouped.getOrPut(tier) { mutableListOf() }.add(entry)
        }

        return tierOrder.mapNotNull { tier ->
            val candidates = grouped[tier] ?: return@mapNotNull null
            val activeCandidate = candidates.firstOrNull { it.first == uiCurrentFallbackIdx }
            val chosen = activeCandidate
                ?: candidates.firstOrNull { it.second.contains("palvio", true) || it.second.contains("plavio", true) }
                ?: candidates.firstOrNull { it.second.contains("hindi", true) }
                ?: candidates.firstOrNull()
                ?: return@mapNotNull null
            DirectQualityMirrorUi(
                mirrorIndex = chosen.first,
                qualityLabel = tier,
                providerSummary = if (candidates.size > 1) {
                    "${chosen.second} (+${candidates.size - 1} mirrors)"
                } else {
                    chosen.second
                },
                isActive = chosen.first == uiCurrentFallbackIdx
            )
        }
    }

    private fun applyPreferredQualityCap(quality: String) {
        val exo = player ?: return
        val builder = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        when (quality.lowercase()) {
            "4k", "2160p" -> builder.setMaxVideoSize(3840, 2160).setMaxVideoBitrate(Int.MAX_VALUE)
            "1080p" -> builder.setMaxVideoSize(1920, 1080).setMaxVideoBitrate(Int.MAX_VALUE)
            "720p" -> builder.setMaxVideoSize(1280, 720).setMaxVideoBitrate(Int.MAX_VALUE)
            "480p" -> builder.setMaxVideoSize(854, 480).setMaxVideoBitrate(Int.MAX_VALUE)
            "360p" -> builder.setMaxVideoSize(640, 360).setMaxVideoBitrate(Int.MAX_VALUE)
            else -> builder.clearVideoSizeConstraints().setMaxVideoBitrate(Int.MAX_VALUE)
        }
        exo.trackSelectionParameters = builder.build()
    }

    private fun refreshActiveVideoQualityMetrics(videoSize: VideoSize? = null) {
        val exo = player
        var height = videoSize?.height ?: 0
        var width = videoSize?.width ?: 0
        var bitrate = 0
        exo?.currentTracks?.groups?.forEach { group ->
            if (group.type == C.TRACK_TYPE_VIDEO && group.isSelected) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        val fmt = group.getTrackFormat(i)
                        if (fmt.height > 0) height = fmt.height
                        if (fmt.width > 0) width = fmt.width
                        if (fmt.bitrate > 0) bitrate = fmt.bitrate
                        break
                    }
                }
            }
        }
        val detectedLabel = when {
            height >= 2100 || width >= 3800 -> "4K"
            height >= 1000 || width >= 1880 -> "1080p"
            height >= 700 || width >= 1240 -> "720p"
            height >= 460 -> "480p"
            height > 0 -> "360p"
            else -> normalizeQualityTierLabel(currentActiveProviderLabel()).orEmpty()
        }
        if (detectedLabel.isNotBlank()) {
            uiActiveQualityLabel = detectedLabel
        }
        uiActiveBitrateLabel = when {
            bitrate >= 1_000_000 -> String.format(Locale.US, "%.1f Mbps", bitrate / 1_000_000.0)
            bitrate >= 1_000 -> "${bitrate / 1_000} Kbps"
            else -> ""
        }
    }

    private fun buildProxyTranscodeUrlWithSeek(rawUrl: String, quality: String, seekSec: Long): String? {
        val baseRemux = buildProxyRemuxUrlWithSeek(rawUrl, seekSec) ?: return null
        val parsed = Uri.parse(baseRemux)
        val rebuilt = Uri.parse("${parsed.scheme}://${parsed.authority}${parsed.encodedPath}").buildUpon()
        parsed.queryParameterNames.forEach { name ->
            if (!name.equals("quality", true)) {
                parsed.getQueryParameters(name).forEach { value ->
                    rebuilt.appendQueryParameter(name, value)
                }
            }
        }
        rebuilt.appendQueryParameter("quality", quality)
        val prefLang = prefs.getPreferredAudioLanguages().firstOrNull()?.takeIf { it.isNotBlank() }
        if (prefLang != null && parsed.getQueryParameter("lang").isNullOrBlank()) {
            rebuilt.appendQueryParameter("lang", prefLang)
        }
        return rebuilt.build().toString()
    }

    private fun switchToServerTranscodeQuality(quality: String) {
        if (isLive) return
        val baseSourceUrl = if (currentFallbackIdx in fallbackUrls.indices) fallbackUrls[currentFallbackIdx] else streamUrl
        val dur = effectiveSeekDurationMs()
        if (dur > 0L) {
            knownStreamDurationMs = maxOf(knownStreamDurationMs, dur)
            uiDurationMs = knownStreamDurationMs
        }
        val preserved = capturePreservedPositionMs()
        val clamped = if (dur > 0L) preserved.coerceIn(0L, dur) else preserved.coerceAtLeast(0L)
        val seekSec = (clamped / 1000L).coerceAtLeast(0L)
        val transcodeUrl = buildProxyTranscodeUrlWithSeek(baseSourceUrl, quality, seekSec) ?: return

        resetPerServerRecoveryFlags()
        proxyRelayAttempted = true
        uiTranscodeQuality = quality
        uiActiveQualityLabel = quality
        remuxBaseOffsetMs = seekSec * 1000L
        startPosMs = clamped
        lastKnownPlaybackPosMs = clamped
        activeSeekPendingMs = clamped
        pendingInitialResumeMs = 0L
        seekSettlingUntilMs = System.currentTimeMillis() + 3_500L
        uiCurrentPosMs = clamped
        forcedMimeOverride = MimeTypes.VIDEO_MP4
        activePlaybackUrlOverride = transcodeUrl
        startPlaybackUrl(transcodeUrl)
    }

    private fun revertFromTranscodeQuality() {
        val baseSourceUrl = if (currentFallbackIdx in fallbackUrls.indices) fallbackUrls[currentFallbackIdx] else streamUrl
        val preserved = capturePreservedPositionMs()
        if (!isLive && preserved > 0L) startPosMs = preserved
        uiTranscodeQuality = null
        forcedMimeOverride = null
        activePlaybackUrlOverride = null
        remuxBaseOffsetMs = 0L
        beginLoadUrl(baseSourceUrl)
    }

    private fun formatLanguageDisplayName(rawLang: String?): String? {
        val code = rawLang?.trim()?.lowercase().orEmpty()
        if (code.isBlank() || code == "und" || code == "unk" || code == "unknown") return null
        return when (code.substringBefore("-").substringBefore("_")) {
            "hi", "hin", "hindi" -> "Hindi"
            "bn", "ben", "bengali", "bangla" -> "Bengali"
            "en", "eng", "english" -> "English"
            "ta", "tam", "tamil" -> "Tamil"
            "te", "tel", "telugu" -> "Telugu"
            "ml", "mal", "malayalam" -> "Malayalam"
            "kn", "kan", "kannada" -> "Kannada"
            "mr", "mar", "marathi" -> "Marathi"
            "pa", "pan", "punjabi" -> "Punjabi"
            "ja", "jpn", "japanese" -> "Japanese"
            "ko", "kor", "korean" -> "Korean"
            "es", "spa", "spanish" -> "Spanish"
            "fr", "fre", "fra", "french" -> "French"
            "de", "ger", "deu", "german" -> "German"
            "it", "ita", "italian" -> "Italian"
            "pt", "por", "portuguese" -> "Portuguese"
            "ru", "rus", "russian" -> "Russian"
            "ar", "ara", "arabic" -> "Arabic"
            "zh", "chi", "zho", "chinese" -> "Chinese"
            else -> runCatching { Locale(code).displayLanguage }.getOrNull()
                ?.takeIf { it.isNotBlank() && !it.equals("und", true) }
                ?: rawLang?.uppercase()
        }
    }

    private fun normalizeLanguageCode(raw: String): String {
        val clean = raw.trim().lowercase().substringBefore("-").substringBefore("_")
        return when (clean) {
            "hi", "hin", "hindi" -> "hi"
            "bn", "ben", "bengali", "bangla" -> "bn"
            "en", "eng", "english" -> "en"
            "ta", "tam", "tamil" -> "ta"
            "te", "tel", "telugu" -> "te"
            "ml", "mal", "malayalam" -> "ml"
            "kn", "kan", "kannada" -> "kn"
            "mr", "mar", "marathi" -> "mr"
            "pa", "pan", "punjabi" -> "pa"
            "ja", "jpn", "japanese" -> "ja"
            "ko", "kor", "korean" -> "ko"
            "es", "spa", "spanish" -> "es"
            "fr", "fre", "fra", "french" -> "fr"
            "de", "ger", "deu", "german" -> "de"
            "it", "ita", "italian" -> "it"
            "pt", "por", "portuguese" -> "pt"
            "ru", "rus", "russian" -> "ru"
            "ar", "ara", "arabic" -> "ar"
            "zh", "chi", "zho", "chinese" -> "zh"
            else -> ""
        }
    }

    private fun audioLanguageAliases(code: String): List<String> = when (code.lowercase()) {
        "hi", "hin", "hindi" -> listOf("hi", "hin", "hindi")
        "bn", "ben", "bengali", "bangla" -> listOf("bn", "ben", "bengali", "bangla")
        "en", "eng", "english" -> listOf("en", "eng", "english")
        "ta", "tam", "tamil" -> listOf("ta", "tam", "tamil")
        "te", "tel", "telugu" -> listOf("te", "tel", "telugu")
        "ml", "mal", "malayalam" -> listOf("ml", "mal", "malayalam")
        "kn", "kan", "kannada" -> listOf("kn", "kan", "kannada")
        "mr", "mar", "marathi" -> listOf("mr", "mar", "marathi")
        "pa", "pan", "punjabi" -> listOf("pa", "pan", "punjabi")
        "ja", "jpn", "japanese" -> listOf("ja", "jpn", "japanese")
        "ko", "kor", "korean" -> listOf("ko", "kor", "korean")
        "es", "spa", "spanish" -> listOf("es", "spa", "spanish")
        "fr", "fre", "fra", "french" -> listOf("fr", "fre", "fra", "french")
        "de", "ger", "deu", "german" -> listOf("de", "ger", "deu", "german")
        "it", "ita", "italian" -> listOf("it", "ita", "italian")
        "pt", "por", "portuguese" -> listOf("pt", "por", "portuguese")
        "ru", "rus", "russian" -> listOf("ru", "rus", "russian")
        "ar", "ara", "arabic" -> listOf("ar", "ara", "arabic")
        "zh", "chi", "zho", "chinese" -> listOf("zh", "chi", "zho", "chinese")
        else -> listOf(code.lowercase()).filter { it.isNotBlank() }
    }

    private fun extractLanguageCodesFromText(raw: String): List<String> {
        val low = raw.lowercase()
        val found = mutableListOf<String>()
        listOf(
            "hi" to "\\b(hindi|hin)\\b",
            "bn" to "\\b(bengali|bangla|ben)\\b",
            "en" to "\\b(english|eng)\\b",
            "ta" to "\\b(tamil|tam)\\b",
            "te" to "\\b(telugu|tel)\\b",
            "ml" to "\\b(malayalam|mal)\\b",
            "kn" to "\\b(kannada|kan)\\b",
            "mr" to "\\b(marathi|mar)\\b",
            "pa" to "\\b(punjabi|pan)\\b",
            "ja" to "\\b(japanese|jpn)\\b",
            "ko" to "\\b(korean|kor)\\b",
            "es" to "\\b(spanish|spa)\\b",
            "fr" to "\\b(french|fra|fre)\\b",
            "de" to "\\b(german|deu|ger)\\b",
            "it" to "\\b(italian|ita)\\b",
            "pt" to "\\b(portuguese|por)\\b",
            "ru" to "\\b(russian|rus)\\b",
            "ar" to "\\b(arabic|ara)\\b",
            "zh" to "\\b(chinese|zho|chi)\\b"
        ).forEach { (code, pattern) ->
            if (Regex(pattern).containsMatchIn(low)) found.add(code)
        }
        return found
    }

    private fun collectUnifiedAudioOptions(tracks: List<TrackOptionUi>): List<UnifiedAudioOptionUi> {
        val currentFamily = normalizeProviderFamilyKey(currentActiveProviderLabel())
        val discoveredCodes = linkedSetOf<String>()

        tracks.forEach { opt ->
            val fmt = runCatching { opt.rawGroup.getTrackFormat(opt.trackIndex) }.getOrNull()
            val c = normalizeLanguageCode(fmt?.language.orEmpty())
                .ifBlank { extractLanguageCodesFromText("${fmt?.label.orEmpty()} ${opt.label}").firstOrNull().orEmpty() }
            if (c.isNotBlank()) discoveredCodes.add(c)
        }
        extractLanguageCodesFromText("$primaryProviderLanguage $primaryProviderName").forEach { discoveredCodes.add(it) }
        fallbackUrls.indices.forEach { idx ->
            val fLang = fallbackProviderLanguages.getOrNull(idx).orEmpty()
            val fName = fallbackProviderNames.getOrNull(idx).orEmpty()
            extractLanguageCodesFromText("$fLang $fName").forEach { discoveredCodes.add(it) }
        }

        val out = mutableListOf(
            UnifiedAudioOptionUi(
                code = "",
                displayName = "Original / Auto",
                subtitle = "Use default audio track",
                isActive = tracks.none { it.selected } && prefs.getPreferredAudioLanguages().isEmpty()
            )
        )

        discoveredCodes.forEach { code ->
            val display = formatLanguageDisplayName(code) ?: return@forEach
            val matchingTrack = tracks.firstOrNull { matchesAudioTrackLanguage(it, code) }
            val mirrorIdx = findMirrorIndexForAudioLanguage(code)
            val mirrorName = when {
                mirrorIdx == null -> ""
                mirrorIdx < 0 -> primaryProviderName
                else -> fallbackProviderNames.getOrNull(mirrorIdx).orEmpty()
            }
            val sameProvider = mirrorIdx != null && (mirrorIdx == uiCurrentFallbackIdx || normalizeProviderFamilyKey(mirrorName) == currentFamily)
            val subtitle = when {
                matchingTrack != null -> if (matchingTrack.selected) "Playing on current server" else "Available on current server"
                mirrorIdx == uiCurrentFallbackIdx -> "Playing on current server"
                sameProvider -> "Same provider"
                mirrorIdx != null -> "Switches to ${mirrorName.substringBefore(" ·").take(22)}"
                else -> "Unavailable"
            }
            out.add(
                UnifiedAudioOptionUi(
                    code = code,
                    displayName = display,
                    subtitle = subtitle,
                    isActive = matchingTrack?.selected == true || (matchingTrack == null && mirrorIdx == uiCurrentFallbackIdx)
                )
            )
        }
        return out
    }

    private fun matchesAudioTrackLanguage(option: TrackOptionUi, langCode: String): Boolean {
        val aliases = audioLanguageAliases(langCode)
        if (aliases.isEmpty()) return false
        val fmt = runCatching { option.rawGroup.getTrackFormat(option.trackIndex) }.getOrNull()
        val fmtLang = fmt?.language?.trim()?.lowercase().orEmpty()
        val fmtLangBase = fmtLang.substringBefore("-").substringBefore("_")
        if (fmtLangBase.isNotBlank() && aliases.contains(fmtLangBase)) return true
        val probe = "${fmt?.label.orEmpty()} ${option.label}".lowercase()
        return aliases.any { alias ->
            alias.length >= 3 && Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(probe)
        }
    }

    private fun findMirrorIndexForAudioLanguage(langCode: String): Int? {
        val aliases = audioLanguageAliases(langCode)
        if (aliases.isEmpty()) return null
        val matchText: (String) -> Boolean = { raw ->
            val low = raw.lowercase()
            aliases.any { alias ->
                if (alias.length >= 3) {
                    Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(low)
                } else {
                    low == alias
                }
            }
        }
        val currentFamily = normalizeProviderFamilyKey(currentActiveProviderLabel())
        val activeLang = if (currentFallbackIdx >= 0) {
            fallbackProviderLanguages.getOrNull(currentFallbackIdx).orEmpty()
        } else primaryProviderLanguage
        val activeName = if (currentFallbackIdx >= 0) {
            fallbackProviderNames.getOrNull(currentFallbackIdx).orEmpty()
        } else primaryProviderName
        if (matchText(activeLang) || matchText(activeName)) {
            return currentFallbackIdx
        }
        val allMirrors = buildList {
            if (streamUrl.isNotBlank()) add(Triple(-1, primaryProviderName, primaryProviderLanguage))
            fallbackUrls.indices.forEach { idx ->
                add(Triple(idx, fallbackProviderNames.getOrNull(idx).orEmpty(), fallbackProviderLanguages.getOrNull(idx).orEmpty()))
            }
        }.filter { (_, name, lang) -> matchText(lang) || matchText(name) }

        // Prefer same provider family before switching to a different provider
        return allMirrors.firstOrNull { normalizeProviderFamilyKey(it.second) == currentFamily }?.first
            ?: allMirrors.firstOrNull()?.first
    }

    private fun applyPreferredAudioLanguage(code: String, displayName: String, tracks: List<TrackOptionUi>) {
        val langs = if (code.isBlank()) emptyList() else listOf(code)
        prefs.setPreferredAudioLanguages(langs)
        val exo = player
        if (exo != null) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .setPreferredAudioLanguages(*langs.toTypedArray())
                .build()
        }
        if (code.isBlank()) {
            showFailoverPill("Audio set to Original / Auto")
            return
        }
        // 1. Embedded track on current active stream (instant, zero reload)
        val matchingTrack = tracks.firstOrNull { matchesAudioTrackLanguage(it, code) }
        if (matchingTrack != null) {
            selectTrackOption(C.TRACK_TYPE_AUDIO, matchingTrack)
            showFailoverPill("Audio: $displayName")
            return
        }
        // 2. Same provider mirror first, then alternative provider (preserves exact position)
        val mirrorIdx = findMirrorIndexForAudioLanguage(code)
        if (mirrorIdx != null) {
            if (mirrorIdx == currentFallbackIdx) {
                showFailoverPill("Already playing $displayName")
            } else {
                switchToMirror(mirrorIdx)
            }
            return
        }
        showFailoverPill("No $displayName track or server available")
    }

    private fun selectTrackOption(trackType: Int, option: TrackOptionUi) {
        val exo = player ?: return
        val builder = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .setOverrideForType(TrackSelectionOverride(option.rawGroup.mediaTrackGroup, option.trackIndex))
        if (trackType == C.TRACK_TYPE_VIDEO) {
            builder.clearVideoSizeConstraints()
        }
        exo.trackSelectionParameters = builder.build()
    }

    private fun clearTrackOverride(trackType: Int) {
        if (trackType == C.TRACK_TYPE_VIDEO) {
            applyPreferredQualityCap(uiPreferredQualityPref)
            return
        }
        val exo = player ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .clearOverridesOfType(trackType)
            .build()
    }

    private fun detectShortFormat(url: String): String = when {
        url.contains(".m3u8", true) -> "HLS"
        url.contains(".mpd", true) -> "DASH"
        url.contains(".mp4", true) -> "MP4"
        url.contains(".mkv", true) -> "MKV"
        else -> ""
    }

    private fun formatPlayerTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    private fun buildPipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val vs = player?.videoSize
        val ratio = if (vs != null && vs.width > 0 && vs.height > 0) {
            val raw = vs.width.toFloat() / vs.height.toFloat()
            val clamped = raw.coerceIn(0.42f, 2.39f)
            Rational((clamped * 1000f).toInt(), 1000)
        } else {
            Rational(16, 9)
        }
        return PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setAutoEnterEnabled(player?.isPlaying == true)
                    setSeamlessResizeEnabled(true)
                }
            }
            .build()
    }

    private fun updatePipParamsIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isFinishing && !isDestroyed) {
            runCatching {
                buildPipParams()?.let { setPictureInPictureParams(it) }
            }
        }
    }

    private fun enterPipSafe() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val params = buildPipParams() ?: return
                enterPictureInPictureMode(params)
            } catch (_: Exception) {
            }
        }
    }

    private fun buildProxyRemuxUrlWithSeek(rawUrl: String, seekSec: Long, allowSeekRescue: Boolean = false): String? {
        if (prefs.isZeroBackendMode() && !allowSeekRescue) return null
        val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, customHeaders)
        val serverBase = prefs.getServerBaseUrl().trimEnd('/')
        if (!cleanUrl.startsWith("http", true) || serverBase.isBlank()) return null

        if (cleanUrl.contains("/api/stream-proxy", true)) {
            val parsed = Uri.parse(cleanUrl)
            val rebuilt = Uri.parse("${parsed.scheme}://${parsed.authority}${parsed.encodedPath}").buildUpon()
            parsed.queryParameterNames.forEach { name ->
                if (!name.equals("ss", true) && !name.equals("t", true) && !name.equals("remux", true)) {
                    parsed.getQueryParameters(name).forEach { value ->
                        rebuilt.appendQueryParameter(name, value)
                    }
                }
            }
            rebuilt.appendQueryParameter("remux", "1")
            if (seekSec > 0L) rebuilt.appendQueryParameter("ss", seekSec.toString())
            return rebuilt.build().toString()
        }

        if (isP2pStreamUrl(cleanUrl) ||
            PlayerPlaybackNetworking.isLoopbackHost(Uri.parse(cleanUrl).host.orEmpty()) ||
            cleanUrl.startsWith(serverBase, true)
        ) {
            return null
        }

        val proxyBuilder = Uri.parse("$serverBase/api/stream-proxy").buildUpon()
            .appendQueryParameter("url", cleanUrl)
            .appendQueryParameter("remux", "1")
        if (seekSec > 0L) proxyBuilder.appendQueryParameter("ss", seekSec.toString())

        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
        if (safeHeaders.isNotEmpty()) {
            val hdrObj = JSONObject()
            safeHeaders.forEach { (k, v) -> hdrObj.put(k, v) }
            val encodedH = Base64.encodeToString(
                hdrObj.toString().toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
            )
            proxyBuilder.appendQueryParameter("h", encodedH)
        }
        safeHeaders.entries.firstOrNull { it.key.equals("Referer", true) }?.value?.let {
            proxyBuilder.appendQueryParameter("referer", it)
        }
        safeHeaders.entries.firstOrNull { it.key.equals("Origin", true) }?.value?.let {
            proxyBuilder.appendQueryParameter("origin", it)
        }
        safeHeaders.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value?.let {
            proxyBuilder.appendQueryParameter("ua", it)
        }
        val drm = activeDrmConfig()
        if (drm != null && drm.clearKeys.isNotEmpty()) {
            proxyBuilder.appendQueryParameter("ck", "1")
        }
        return proxyBuilder.build().toString()
    }

    private fun performServerRemuxSeek(targetPosMs: Long, allowSeekRescue: Boolean = false): Boolean {
        if (isLive) return false
        val dur = effectiveSeekDurationMs()
        val clamped = if (dur > 0L) targetPosMs.coerceIn(0L, dur) else targetPosMs.coerceAtLeast(0L)
        val seekSec = (clamped / 1000L).coerceAtLeast(0L)
        val seekUrl = buildProxyRemuxUrlWithSeek(currentActiveUrl(), seekSec, allowSeekRescue = allowSeekRescue) ?: return false

        remuxBaseOffsetMs = seekSec * 1000L
        startPosMs = clamped
        lastKnownPlaybackPosMs = clamped
        activeSeekPendingMs = clamped
        pendingInitialResumeMs = 0L
        lastSeekInvocationAtMs = System.currentTimeMillis()
        seekSettlingUntilMs = System.currentTimeMillis() + 3_500L
        uiCurrentPosMs = clamped
        proxyRelayAttempted = true
        forcedMimeOverride = MimeTypes.VIDEO_MP4
        activePlaybackUrlOverride = seekUrl
        startPlaybackUrl(seekUrl)
        return true
    }

    private fun performSeekToPositionMs(targetPosRaw: Long) {
        if (isLive) return
        val exo = player ?: return
        val dur = effectiveSeekDurationMs()
        val targetPos = if (dur > 0L) targetPosRaw.coerceIn(0L, dur) else targetPosRaw.coerceAtLeast(0L)

        lastSeekInvocationAtMs = System.currentTimeMillis()
        seekSettlingUntilMs = System.currentTimeMillis() + 3_500L
        activeSeekPendingMs = targetPos
        lastKnownPlaybackPosMs = targetPos
        startPosMs = targetPos
        uiCurrentPosMs = targetPos
        uiIsEnded = false

        val isRemux = currentActiveUrl().contains("remux=1", true)
        val unseekablePrepared = exo.playbackState != Player.STATE_IDLE && !exo.isCurrentMediaItemSeekable
        if ((isRemux || unseekablePrepared) && performServerRemuxSeek(targetPos, allowSeekRescue = unseekablePrepared)) {
            return
        }

        // Exact seek prevents sparse 10s-keyframe movies (e.g. MKV/WebRip) from snapping seeks backward to 00:00 or 00:10
        exo.setSeekParameters(SeekParameters.EXACT)
        exo.seekTo(targetPos)
        if (exo.playbackState == Player.STATE_IDLE) {
            exo.prepare()
        }
    }

    private fun performSeekDelta(isForward: Boolean, stepSec: Int) {
        if (isLive || player == null) return
        val dir = if (isForward) 1 else -1
        if (isForward) {
            uiLeftSeekVisible = false
            uiRightSeekAccumSec = if (uiRightSeekVisible) uiRightSeekAccumSec + stepSec else stepSec
            uiRightSeekVisible = true
            uiRightSeekSeq++
        } else {
            uiRightSeekVisible = false
            uiLeftSeekAccumSec = if (uiLeftSeekVisible) uiLeftSeekAccumSec + stepSec else stepSec
            uiLeftSeekVisible = true
            uiLeftSeekSeq++
        }

        val basePos = captureGestureSeekBasePosMs()
        val dur = effectiveSeekDurationMs()
        val targetPos = (basePos + dir * stepSec * 1000L).let { pos ->
            if (dur > 0L) pos.coerceIn(0L, dur) else pos.coerceAtLeast(0L)
        }
        performSeekToPositionMs(targetPos)
    }

    private fun showFailoverPill(message: String) {
        // Keep player HUD clean without status banners
    }

    private fun currentActiveProviderLabel(): String {
        return if (currentFallbackIdx in fallbackProviderNames.indices) {
            fallbackProviderNames[currentFallbackIdx]
        } else {
            primaryProviderName
        }
    }

    private fun openDownloadQualityPicker() {
        val (activeUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(currentActiveUrl(), customHeaders)
        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
        val baseCandidates = buildList {
            if (com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(activeUrl)) {
                val activeLabel = currentActiveProviderLabel().ifBlank { "Current Stream" }
                val rank = com.ariful.euthopiar.ui.components.inferQualityRankFromText("$uiActiveQualityLabel $activeLabel $activeUrl")
                val tag = if (rank > 0) "${rank}p" else uiActiveQualityLabel.ifBlank { "BEST" }
                add(
                    com.ariful.euthopiar.ui.components.DownloadQualityCandidate(
                        id = "active_stream",
                        label = com.ariful.euthopiar.ui.components.qualityLabelForRank(rank, "Best Available"),
                        qualityTag = tag,
                        detail = listOf(activeLabel, "Playing now").filter { it.isNotBlank() }.joinToString(" · "),
                        url = activeUrl,
                        headers = safeHeaders,
                        selectedVariantId = "__auto_best__",
                        selectedVariantLabel = tag,
                        qualityRank = rank,
                        isRecommended = true
                    )
                )
            }
            fallbackUrls.forEachIndexed { idx, rawFallback ->
                val bundleHeaders = LinkedHashMap<String, String>()
                fallbackHeaderBundles.getOrNull(idx)?.let { b ->
                    b.keySet().forEach { k -> b.getString(k)?.let { bundleHeaders[k] = it } }
                }
                val (fUrl, fHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawFallback, bundleHeaders)
                if (fUrl != activeUrl && com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(fUrl)) {
                    val fName = fallbackProviderNames.getOrNull(idx).orEmpty().ifBlank { "Mirror ${idx + 2}" }
                    val rank = com.ariful.euthopiar.ui.components.inferQualityRankFromText("$fName $fUrl")
                    val tag = if (rank > 0) "${rank}p" else "AUTO"
                    add(
                        com.ariful.euthopiar.ui.components.DownloadQualityCandidate(
                            id = "fb_$idx",
                            label = com.ariful.euthopiar.ui.components.qualityLabelForRank(rank, fName),
                            qualityTag = tag,
                            detail = fName,
                            url = fUrl,
                            headers = PlayerPlaybackNetworking.sanitizeOutboundHeaders(fHeaders),
                            selectedVariantId = "__auto_best__",
                            selectedVariantLabel = fName,
                            qualityRank = rank,
                            isRecommended = false
                        )
                    )
                }
            }
        }.distinctBy { it.url.substringBefore('#').trim() }

        uiDownloadCandidates = baseCandidates
        uiDownloadError = if (baseCandidates.isEmpty()) "This source cannot be downloaded inside the app vault." else null
        uiDownloadLoading = com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(activeUrl)
        uiDownloadStatus = "Scanning available resolutions..."
        uiShowDownloadPicker = true

        if (com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(activeUrl)) {
            lifecycleScope.launch {
                try {
                    val engine = com.ariful.euthopiar.downloads.UniversalDownloadEngine.getInstance(applicationContext)
                    val probed = engine.probeSourceForQualityPicker(activeUrl, safeHeaders)
                    if (probed.variants.isNotEmpty()) {
                        val variantCandidates = com.ariful.euthopiar.ui.components.buildCandidatesFromVariants(
                            baseUrl = probed.resolvedUrl.ifBlank { activeUrl },
                            headers = safeHeaders,
                            variants = probed.variants,
                            sourceLabel = currentActiveProviderLabel()
                        )
                        uiDownloadCandidates = variantCandidates + baseCandidates.filter { it.id != "active_stream" }
                    } else if (probed.contentLength > 0L && uiDownloadCandidates.isNotEmpty()) {
                        uiDownloadCandidates = uiDownloadCandidates.map { c ->
                            if (c.id == "active_stream") c.copy(sizeBytes = probed.contentLength) else c
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    uiDownloadLoading = false
                    uiDownloadStatus = ""
                }
            }
        }
    }

    private fun startDownloadFromCandidate(
        candidate: com.ariful.euthopiar.ui.components.DownloadQualityCandidate,
        turboMode: Boolean
    ) {
        if (!com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(candidate.url)) {
            Toast.makeText(this, "This source cannot be downloaded inside the app vault.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val engine = com.ariful.euthopiar.downloads.UniversalDownloadEngine.getInstance(applicationContext)
            val candidateFallbacks = uiDownloadCandidates
                .asSequence()
                .filter { it.url != candidate.url && com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(it.url) }
                .map { com.ariful.euthopiar.downloads.DownloadFallbackSource(url = it.url, headers = it.headers) }
            val mirrorFallbacks = fallbackUrls.mapIndexedNotNull { idx, rawFUrl ->
                val rawTrimmed = rawFUrl.trim()
                if (rawTrimmed.isBlank()) {
                    null
                } else {
                    val bundleHeaders = LinkedHashMap<String, String>()
                    fallbackHeaderBundles.getOrNull(idx)?.let { b ->
                        b.keySet().forEach { k -> b.getString(k)?.let { bundleHeaders[k] = it } }
                    }
                    val (fUrl, fHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawTrimmed, bundleHeaders)
                    if (fUrl == candidate.url || !com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(fUrl)) {
                        null
                    } else {
                        com.ariful.euthopiar.downloads.DownloadFallbackSource(
                            url = fUrl,
                            headers = PlayerPlaybackNetworking.sanitizeOutboundHeaders(fHeaders)
                        )
                    }
                }
            }.asSequence()
            val fallbacks = (candidateFallbacks + mirrorFallbacks)
                .distinctBy { it.url.substringBefore('#').trim() }
                .take(8)
                .toList()
            engine.enqueueUrl(
                url = candidate.url,
                title = streamTitle.ifBlank { "AVOPLAY Media" },
                headers = candidate.headers,
                turboMode = turboMode,
                selectedVariantId = candidate.selectedVariantId,
                selectedVariantLabel = candidate.selectedVariantLabel,
                fallbackSources = fallbacks,
                meta = com.ariful.euthopiar.downloads.DownloadMediaMeta(
                    mediaId = mediaId,
                    mediaType = com.ariful.euthopiar.data.MediaType.from(mediaTypeRaw),
                    posterPath = posterPath?.ifBlank { null },
                    backdropPath = backdropPath?.ifBlank { null },
                    seasonNumber = seasonNumber.takeIf { it > 0 },
                    episodeNumber = episodeNumber.takeIf { it > 0 },
                    episodeTitle = episodeTitle?.ifBlank { null },
                    quality = candidate.qualityTag
                )
            )
            uiShowDownloadPicker = false
            val msg = if (isLive) "Recording live stream into App Vault..."
            else "Downloading ${candidate.qualityTag} inside App Vault."
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to start this download.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun currentActiveUrl(): String {
        return activePlaybackUrlOverride ?: if (currentFallbackIdx in fallbackUrls.indices) fallbackUrls[currentFallbackIdx] else streamUrl
    }

    private fun resetPerServerRecoveryFlags() {
        mimeSniffRetried = false
        proxyRelayAttempted = false
        http1Retried = false
        useLiveHttp1ForCurrent = false
        textTrackDisabled = false
        forcedMimeOverride = null
        activePlaybackUrlOverride = null
        uiTranscodeQuality = null
        hasPlayedCurrentServer = false
        inPlaceReconnectCount = 0
        bufferingExtensionCount = 0
        lastBufferedSnapshotMs = -1L
        uiActiveQualityLabel = normalizeQualityTierLabel(currentActiveProviderLabel()).orEmpty()
        uiActiveBitrateLabel = ""
        remuxBaseOffsetMs = 0L
        knownStreamDurationMs = 0L
        pendingInitialResumeMs = 0L
        activeSeekPendingMs = -1L
    }

    private fun switchToMirror(mirrorIndex: Int) {
        prebufferCancelFlag?.set(true)
        val preserved = captureExactSwitchPositionMs()
        runCatching { player?.stop() }
        if (!isLive && preserved >= 1_000L) {
            explicitSwitchResumePosMs = preserved
            startPosMs = preserved
            lastKnownPlaybackPosMs = preserved
            uiCurrentPosMs = preserved
        } else {
            explicitSwitchResumePosMs = -1L
        }
        currentFallbackIdx = if (mirrorIndex in fallbackUrls.indices) mirrorIndex else -1
        respectUserSelection = true
        resetPerServerRecoveryFlags()
        if (!isLive && preserved >= 1_000L) {
            activeSeekPendingMs = preserved
            pendingInitialResumeMs = preserved
            seekSettlingUntilMs = System.currentTimeMillis() + 3_500L
        }
        customHeaders.clear()
        if (currentFallbackIdx >= 0) {
            streamFormatHint = fallbackFormatHints.getOrNull(currentFallbackIdx).orEmpty()
            fallbackHeaderBundles.getOrNull(currentFallbackIdx)?.let { headers ->
                headers.keySet().forEach { key -> headers.getString(key)?.let { customHeaders[key] = it } }
            }
        } else {
            streamFormatHint = primaryFormatHint
            customHeaders.putAll(primaryHeaders)
        }
        refreshUiMirrorInfo()
        val rawTargetUrl = if (currentFallbackIdx >= 0) fallbackUrls[currentFallbackIdx] else streamUrl
        val targetUrl = if (rawTargetUrl.startsWith("http", true)) {
            com.ariful.euthopiar.engine.StreamAcceleratorEngine.getCachedRedirectUrl(rawTargetUrl) ?: rawTargetUrl
        } else {
            rawTargetUrl
        }
        triedUrls.remove(rawTargetUrl)
        triedUrls.remove(targetUrl)
        uiErrorMsg = null
        uiIsBuffering = true
        showFailoverPill("Switching to ${currentActiveProviderLabel().ifBlank { "Server ${currentFallbackIdx + 2}" }}")
        beginLoadUrl(targetUrl)
    }

    private fun buildMediaItem(url: String, mimeOverride: String? = null): MediaItem {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: Uri.EMPTY
        val decodedInnerUrl = try {
            if (uri.isHierarchical) Uri.decode(uri.getQueryParameter("url").orEmpty()) else ""
        } catch (_: Exception) {
            ""
        }
        val effectiveTargetUrl = decodedInnerUrl.ifBlank { url }
        val probe = "$url $decodedInnerUrl"
        val format = streamFormatHint.lowercase()
        val isRemuxMp4 = url.contains("remux=1", ignoreCase = true)

        val builder = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(url)

        if (subtitleConfigs.isNotEmpty() && !isLive && !textTrackDisabled) {
            builder.setSubtitleConfigurations(subtitleConfigs)
        }

        val cleanPath = effectiveTargetUrl.substringBefore("#").substringBefore("?").lowercase()
        val isDisguisedHlsTxt = cleanPath.endsWith("/master.txt") ||
            cleanPath.endsWith("/playlist.txt") ||
            (cleanPath.contains("ferb.st/") && cleanPath.endsWith(".txt"))
        val isDisguisedTextOrAsset = cleanPath.endsWith(".txt") ||
            cleanPath.endsWith(".png") ||
            cleanPath.endsWith(".js") ||
            cleanPath.endsWith(".html") ||
            cleanPath.contains("pixeldrain", ignoreCase = true)
        val hasTsExtension = cleanPath.endsWith(".ts") ||
            Regex("\\.ts(?:\\?|$|&|#)", RegexOption.IGNORE_CASE).containsMatchIn(effectiveTargetUrl)
        val drm = activeDrmConfig()
        val effectiveMime = mimeOverride ?: when {
            isRemuxMp4 -> MimeTypes.VIDEO_MP4
            format in listOf("hls", "m3u8", "application/vnd.apple.mpegurl", "application/x-mpegurl") ||
                probe.contains(".m3u8", ignoreCase = true) ||
                probe.contains("chunklist", ignoreCase = true) ||
                isDisguisedHlsTxt -> MimeTypes.APPLICATION_M3U8
            format in listOf("dash", "mpd", "application/dash+xml") ||
                probe.contains(".mpd", ignoreCase = true) ||
                (drm != null && drm.clearKeys.isNotEmpty()) -> MimeTypes.APPLICATION_MPD
            format in listOf("ts", "mpegts", "video/mp2t") || hasTsExtension -> MimeTypes.VIDEO_MP2T
            format in listOf("mkv", "matroska", "video/x-matroska") || cleanPath.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
            format in listOf("webm", "video/webm") || cleanPath.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
            !isDisguisedTextOrAsset && (cleanPath.endsWith(".mp4") || cleanPath.endsWith(".m4v") || format in listOf("mp4", "video/mp4", "direct mp4")) -> MimeTypes.VIDEO_MP4
            else -> null
        }
        if (effectiveMime != null) {
            builder.setMimeType(effectiveMime)
        }

        if (drm != null && drm.clearKeys.isEmpty() && !drm.licenseUrl.isNullOrBlank()) {
            val drmUuid = if (drm.type.equals("widevine", ignoreCase = true)) C.WIDEVINE_UUID else C.CLEARKEY_UUID
            builder.setDrmConfiguration(
                MediaItem.DrmConfiguration.Builder(drmUuid)
                    .setLicenseUri(drm.licenseUrl)
                    .setMultiSession(true)
                    .build()
            )
        }

        // Let ExoPlayer honor each live playlist's native target duration / live window
        // instead of forcing a tight 2.5s offset that causes BehindLiveWindow resets.
        return builder.build()
    }

    private fun checkWrongDurationOrFailover(exo: ExoPlayer): Boolean {
        val rawExoDur = exo.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        val activeNowForDur = currentActiveUrl()
        if (isLive ||
            isOfflinePlayback ||
            respectUserSelection ||
            hasPlayedCurrentServer ||
            isLocalOfflineUrl(activeNowForDur) ||
            activeNowForDur.contains("127.0.0.1:", true) ||
            remuxBaseOffsetMs != 0L ||
            uiTranscodeQuality != null ||
            !exo.isCurrentMediaItemSeekable ||
            rawExoDur <= 90_000L
        ) {
            return false
        }
        val isMovieTarget = MediaType.from(mediaTypeRaw) == MediaType.MOVIE
        val expMs = expectedRuntimeMs
        // Only auto-skip unmistakably bogus clips/trailers on auto-selected mirrors;
        // never abort real movies/OVAs/specials just because TMDB runtime metadata disagrees.
        val isWrongDuration = if (isMovieTarget) {
            when {
                expMs >= 45 * 60_000L -> rawExoDur < 4 * 60_000L
                else -> rawExoDur < 3 * 60_000L
            }
        } else {
            when {
                expMs >= 10 * 60_000L -> rawExoDur < 90_000L
                else -> rawExoDur < 60_000L
            }
        }
        if (!isWrongDuration) return false

        uiHandler.removeCallbacks(bufferingTimeout)
        recordServerResult(currentActiveUrl(), false)
        if (currentFallbackIdx + 1 < fallbackUrls.size) {
            advanceToNextFallbackOrError("Skipped clip/trailer (${rawExoDur / 60_000L}m)")
            return true
        }
        return false
    }

    private fun ensurePlayerInitialized(): ExoPlayer {
        player?.let { return it }

        val throughputListener = StreamingPlaybackCacheManager.createThroughputListener()
        val bandwidthMeter = StreamingPlaybackCacheManager.getBandwidthMeter(this)
        val liveAwareCallFactory = okhttp3.Call.Factory { req ->
            val targetClient = if (useLiveHttp1ForCurrent) {
                PlayerPlaybackNetworking.liveHttp1Client
            } else {
                PlayerPlaybackNetworking.streamingHttpClient
            }
            targetClient.newCall(req)
        }
        val okHttpFactory = OkHttpDataSource.Factory(liveAwareCallFactory)
            .setTransferListener(throughputListener)
            .setDefaultRequestProperties(PlayerPlaybackNetworking.sanitizeOutboundHeaders(customHeaders))
        okHttpSourceFactory = okHttpFactory

        val masqueradedFactory = MasqueradedMimeDataSource.Factory(okHttpFactory, isMasqueradingEnabled = true)
        val disguisedFactory = DisguisedHlsDataSource.Factory(masqueradedFactory)
        disguisedHlsFactory = disguisedFactory
        localFileDataSourceFactory = DefaultDataSource.Factory(this)

        sharedExtractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )

        cachedDataSourceFactory = runCatching {
            StreamingPlaybackCacheManager.createCacheDataSourceFactory(
                context = this,
                upstreamFactory = disguisedFactory,
                allowBlockingInit = false
            )
        }.getOrDefault(disguisedFactory)
        progressiveMomentFactory = runCatching {
            StreamingPlaybackCacheManager.wrapProgressiveWithResumeMoments(this, disguisedFactory)
        }.getOrDefault(disguisedFactory)

        val hwAccelEnabled = prefs.getSettingBoolean("hardware_accel", true)
        val decoderMode = prefs.getSettingString("player_decoder_mode", if (hwAccelEnabled) "AUTO" else "SOFTWARE").uppercase()
        val renderersFactory = NextRenderersFactory(this)
            .setExtensionRendererMode(
                when (decoderMode) {
                    "SOFTWARE" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                    "HARDWARE" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                    else -> if (hwAccelEnabled) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                }
            )
            .setEnableDecoderFallback(true)

        val loadControl = StreamingPlaybackCacheManager.buildAdaptiveLoadControl(
            context = this,
            bufferMbPref = prefs.getPlayerBufferMb(),
            isLive = isLive,
            startupPrebufferSeconds = prefs.getStartupPrebufferSeconds()
        )

        val activeExtractors = sharedExtractorsFactory ?: DefaultExtractorsFactory()
        val defaultFactory = DefaultMediaSourceFactory(cachedDataSourceFactory ?: disguisedFactory, activeExtractors)
        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(defaultFactory)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                false
            )
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setSeekBackIncrementMs(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) * 1_000L)
            .setSeekForwardIncrementMs(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) * 1_000L)
            .build()

        player = exo
        playerView.player = exo
        AudioFxManager.attach(this, exo.audioSessionId)
        uiHandler.removeCallbacks(telemetryTicker)
        uiHandler.post(telemetryTicker)

        exo.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId > 0) {
                    AudioFxManager.attach(this@NativePlayerActivity, audioSessionId)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                uiIsPlaying = isPlaying
                if (isPlaying) {
                    hasPlayedCurrentServer = true
                    uiIsBuffering = false
                    uiHandler.removeCallbacks(bufferingTimeout)
                }
                StreamingPlaybackCacheManager.setActivePlaybackStreaming(
                    isPlaying || exo.playbackState == Player.STATE_BUFFERING
                )
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && !userManuallyPaused && !isFinishing && !isDestroyed &&
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
                ) {
                    exo.playWhenReady = true
                }
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
                    !userManuallyPaused && !isFinishing && !isDestroyed
                ) {
                    exo.playWhenReady = true
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (isLive) return
                if (reason != Player.DISCONTINUITY_REASON_SEEK && reason != Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) return
                val landedPos = remuxBaseOffsetMs + newPosition.positionMs.coerceAtLeast(0L)
                if (activeSeekPendingMs >= 4_000L && landedPos < 2_000L &&
                    (System.currentTimeMillis() - lastSeekInvocationAtMs) < 12_000L
                ) {
                    val target = activeSeekPendingMs
                    if (!currentActiveUrl().contains("remux=1", true) && performServerRemuxSeek(target, allowSeekRescue = true)) {
                        return
                    }
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> {
                        StreamingPlaybackCacheManager.setActivePlaybackStreaming(true)
                        uiIsEnded = false
                        bufferingStartedAtMs = System.currentTimeMillis()
                        uiHandler.removeCallbacks(bufferingTimeout)
                        lastBufferedSnapshotMs = exo.bufferedPosition.coerceAtLeast(0L)
                        bufferingExtensionCount = 0
                        val hasBackup = !proxyRelayAttempted || currentFallbackIdx + 1 < fallbackUrls.size
                        val activeNow = currentActiveUrl()
                        val isLocalProxy = activeNow.contains("127.0.0.1:", true)
                        val isProxyOrRemux = activeNow.contains("/api/stream-proxy", true) || activeNow.contains("remux=1", true) || isLocalProxy
                        val isCloudTranscode = uiTranscodeQuality != null || activeNow.contains("quality=", true)
                        val isSeekingOrResuming = !isLive && (pendingInitialResumeMs >= 4_000L || activeSeekPendingMs >= 4_000L)
                        val hasAnyBackupMirror = currentFallbackIdx + 1 < fallbackUrls.size && prefs.getSettingBoolean("smart_failover", true)
                        val isInitialStartupWithBackup = !isLive && !hasPlayedCurrentServer && !respectUserSelection && hasAnyBackupMirror && !isSeekingOrResuming && !isCloudTranscode
                        val stallTimeoutMs = when {
                            isInitialStartupWithBackup -> 6_500L
                            isLive && isProxyOrRemux -> 14_000L
                            isLive -> 10_000L
                            isLocalProxy -> 26_000L
                            isCloudTranscode -> 22_000L
                            !isLive && hasPlayedCurrentServer -> 20_000L
                            respectUserSelection -> 14_000L
                            hasBackup && isProxyOrRemux -> 12_000L
                            hasBackup && isSeekingOrResuming -> 12_000L
                            hasBackup -> 8_500L
                            isSeekingOrResuming -> 15_000L
                            else -> 14_000L
                        }
                        uiHandler.postDelayed(bufferingTimeout, stallTimeoutMs)
                        uiIsBuffering = true
                        uiErrorMsg = null
                    }
                    Player.STATE_READY -> {
                        uiIsEnded = false
                        val rawExoDur = exo.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                        if (checkWrongDurationOrFailover(exo)) {
                            return
                        }
                        if (rawExoDur > 0L) {
                            knownStreamDurationMs = rawExoDur
                            uiDurationMs = rawExoDur
                        } else if (uiDurationMs <= 0L && knownStreamDurationMs > 0L) {
                            uiDurationMs = knownStreamDurationMs
                        }
                        val actualPos = currentPlaybackPositionMs()
                        val rawExpectedResume = pendingInitialResumeMs
                        val expectedResume = if (rawExoDur >= 10_000L && rawExpectedResume >= rawExoDur - 3_000L) {
                            startPosMs = 0L
                            explicitSwitchResumePosMs = -1L
                            0L
                        } else {
                            rawExpectedResume
                        }
                        pendingInitialResumeMs = 0L
                        if (expectedResume >= 1_000L) {
                            if (!isLive && abs(actualPos - expectedResume) > 2_500L) {
                                if (!exo.isCurrentMediaItemSeekable) {
                                    if (performServerRemuxSeek(expectedResume, allowSeekRescue = true)) return
                                } else {
                                    activeSeekPendingMs = expectedResume
                                    lastSeekInvocationAtMs = System.currentTimeMillis()
                                    seekSettlingUntilMs = System.currentTimeMillis() + 3_500L
                                    exo.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                                    exo.seekTo(expectedResume)
                                }
                            } else {
                                explicitSwitchResumePosMs = -1L
                            }
                        }
                        val pendingSeek = activeSeekPendingMs
                        if (pendingSeek >= 4_000L && actualPos < 2_000L && !isLive &&
                            (!exo.isCurrentMediaItemSeekable || (System.currentTimeMillis() - lastSeekInvocationAtMs) > 1_200L)
                        ) {
                            if (!currentActiveUrl().contains("remux=1", true) &&
                                performServerRemuxSeek(pendingSeek, allowSeekRescue = true)
                            ) return
                        }
                        val seekSettled = pendingSeek < 0L ||
                            (
                                !(pendingSeek >= 4_000L && actualPos < 1_500L) &&
                                    (abs(actualPos - pendingSeek) <= 1_800L ||
                                        (abs(actualPos - pendingSeek) <= 4_500L && System.currentTimeMillis() >= seekSettlingUntilMs))
                            )
                        if (seekSettled) {
                            activeSeekPendingMs = -1L
                            explicitSwitchResumePosMs = -1L
                        }
                        val effectiveSpeed = if (uiLongPress2xActive && !isLive && !uiLocked) 2.0f else uiSpeed
                        if (abs(exo.playbackParameters.speed - effectiveSpeed) > 0.01f) {
                            exo.setPlaybackParameters(PlaybackParameters(effectiveSpeed))
                        }
                        hasPlayedCurrentServer = true
                        inPlaceReconnectCount = 0
                        bufferingExtensionCount = 0
                        bufferingStartedAtMs = 0L
                        uiHandler.removeCallbacks(bufferingTimeout)
                        recordServerResult(currentActiveUrl(), true, System.currentTimeMillis() - activeServerStartedAt)
                        uiIsBuffering = false
                        uiErrorMsg = null
                        if (!userManuallyPaused && (!exo.playWhenReady || !exo.isPlaying)) {
                            exo.playWhenReady = true
                            exo.play()
                        }
                        applySubtitleStyle()
                        captureWorkingProviderAndMoment(
                            posOverrideMs = if (pendingSeek >= 0L) pendingSeek else actualPos,
                            triggerMomentDownload = false
                        )
                        if (!isLive && !isOfflinePlayback && mediaId > 0 && !skipBgDiscovery && fallbackUrls.isEmpty() && liveMirrorDiscoveryJob?.isActive != true) {
                            startBackgroundMirrorDiscovery()
                        }
                        if (!isOfflinePlayback && currentFallbackIdx + 1 in fallbackUrls.indices) {
                            warmUpFallbackCandidates()
                        }
                        uiHandler.removeCallbacks(progressTicker)
                        uiHandler.postDelayed(progressTicker, 15_000L)
                    }
                    Player.STATE_ENDED -> {
                        StreamingPlaybackCacheManager.setActivePlaybackStreaming(false)
                        uiIsBuffering = false
                        uiIsEnded = true
                        saveCurrentProgress(allowMomentPrefetch = false)
                        if (!isLive && episodeNumber > 0 && seasonNumber > 0 && !nextEpCancelled && !nextEpLaunched &&
                            prefs.getSettingBoolean("auto_next_episode", true)
                        ) {
                            uiShowNextEpCard = true
                            uiNextEpCountdownSec = 3
                            uiHandler.postDelayed({
                                if (uiIsEnded && !nextEpCancelled && !nextEpLaunched && !isFinishing && !isDestroyed) {
                                    launchNextEpisode()
                                }
                            }, 3_000L)
                        }
                    }
                    Player.STATE_IDLE -> {
                        StreamingPlaybackCacheManager.setActivePlaybackStreaming(false)
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                refreshActiveVideoQualityMetrics(videoSize)
                updatePipParamsIfSupported()
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshActiveVideoQualityMetrics()
            }

            override fun onRenderedFirstFrame() {
                inPlaceReconnectCount = 0
                bufferingExtensionCount = 0
                uiErrorMsg = null
                // Only clear buffering spinner & stall watchdog once ExoPlayer is actually STATE_READY/playing;
                // if frame 1 rendered while still STATE_BUFFERING, keep the watchdog alive so playback never silently freezes.
                if (exo.playbackState == Player.STATE_READY || exo.isPlaying) {
                    hasPlayedCurrentServer = true
                    bufferingStartedAtMs = 0L
                    uiHandler.removeCallbacks(bufferingTimeout)
                    uiIsBuffering = false
                    recordServerResult(currentActiveUrl(), true, (System.currentTimeMillis() - activeServerStartedAt).coerceAtLeast(1L))
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                uiHandler.removeCallbacks(bufferingTimeout)
                if (isFinishing || isDestroyed) return
                handleRecoverableOrFailoverError(error)
            }
        })

        return exo
    }

    private fun initPlayer() {
        if (streamUrl.isBlank()) {
            showPlaybackError("No stream URL provided")
            return
        }

        StreamingPlaybackCacheManager.warmCacheAsync(applicationContext)
        val exo = ensurePlayerInitialized()

        val preferredAudio = prefs.getPreferredAudioLanguages()
        val audioPassthrough = prefs.getSettingBoolean("audio_passthrough", false)
        val paramsBuilder = exo.trackSelectionParameters.buildUpon()
        if (preferredAudio.isNotEmpty()) {
            paramsBuilder.setPreferredAudioLanguages(*preferredAudio.toTypedArray())
        }
        val offloadPrefs = androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(
                if (audioPassthrough) {
                    androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                } else {
                    androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                }
            )
            .build()
        paramsBuilder.setAudioOffloadPreferences(offloadPrefs)
        exo.trackSelectionParameters = paramsBuilder.build()
        applyPreferredQualityCap(uiPreferredQualityPref)

        if (respectUserSelection) {
            beginLoadUrl(streamUrl)
        } else {
            beginServerHealthCheck()
        }
    }

    private fun warmUpFallbackCandidates() {
        val nextStart = (currentFallbackIdx + 1).coerceAtLeast(0)
        val candidates = if (nextStart < fallbackUrls.size) {
            (nextStart until minOf(fallbackUrls.size, nextStart + 2)).toList()
        } else {
            listOfNotNull(fallbackUrls.indices.firstOrNull())
        }
        candidates.forEachIndexed { pos, idx ->
            val rawFallbackUrl = fallbackUrls.getOrNull(idx) ?: return@forEachIndexed
            if (rawFallbackUrl.startsWith("stremio-lazy://", ignoreCase = true)) {
                preResolveLazyMirrorInBackground(idx)
                return@forEachIndexed
            }
            val hdrs = mutableMapOf<String, String>()
            fallbackHeaderBundles.getOrNull(idx)?.let { b ->
                b.keySet().forEach { k -> b.getString(k)?.let { hdrs[k] = it } }
            }
            if (pos == 0 && !isLive) {
                StreamingPlaybackCacheManager.prebufferFastDirectMultiPartAsync(
                    context = applicationContext,
                    rawUrl = rawFallbackUrl,
                    headers = hdrs,
                    isHeavyHint = false,
                    resumeMs = currentPlaybackPositionMs().coerceAtLeast(0L),
                    durationMs = knownStreamDurationMs.coerceAtLeast(0L),
                    allowDuringPlayback = false
                )
            } else {
                StreamingPlaybackCacheManager.prebufferHeadAsync(rawFallbackUrl, hdrs)
            }
        }
    }

    private fun preResolveLazyMirrorInBackground(idx: Int) {
        val rawLazy = fallbackUrls.getOrNull(idx)?.takeIf { it.startsWith("stremio-lazy://", ignoreCase = true) } ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val resolved = runCatching { lazyLiveRepository.resolveLiveStreams(rawLazy) }.getOrNull().orEmpty()
            if (resolved.isEmpty() || isFinishing || isDestroyed) return@launch
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val currentIdx = fallbackUrls.indexOf(rawLazy)
                if (currentIdx >= 0) {
                    spliceResolvedLazyIntoFallbacks(currentIdx, resolved, autoPrebufferFirst = true)
                }
            }
        }
    }

    private fun spliceResolvedLazyIntoFallbacks(
        targetIdx: Int,
        resolved: List<com.ariful.euthopiar.data.LiveChannel>,
        autoPrebufferFirst: Boolean = false
    ): Boolean {
        if (targetIdx !in fallbackUrls.indices || resolved.isEmpty()) return false
        val newUrls = ArrayList<String>(fallbackUrls.size + resolved.size * 2)
        val newFormats = ArrayList<String>(fallbackFormatHints.size + resolved.size * 2)
        val newNames = ArrayList<String>(fallbackProviderNames.size + resolved.size * 2)
        val newLangs = ArrayList<String>(fallbackProviderLanguages.size + resolved.size * 2)
        val newBundles = ArrayList<Bundle>(fallbackHeaderBundles.size + resolved.size * 2)
        val newDrms = ArrayList<LiveDrmConfig?>(fallbackDrms.size + resolved.size * 2)

        val seen = HashSet<String>().apply {
            if (streamUrl.isNotBlank()) add(streamUrl)
            fallbackUrls.forEachIndexed { idx, u -> if (idx != targetIdx) add(u) }
        }
        val baseLabel = fallbackProviderNames.getOrNull(targetIdx).orEmpty().ifBlank { streamTitle }

        for (i in 0 until targetIdx) {
            newUrls.add(fallbackUrls[i])
            newFormats.add(fallbackFormatHints.getOrNull(i).orEmpty())
            newNames.add(fallbackProviderNames.getOrNull(i).orEmpty())
            newLangs.add(fallbackProviderLanguages.getOrNull(i).orEmpty())
            newBundles.add(fallbackHeaderBundles.getOrNull(i) ?: Bundle())
            newDrms.add(fallbackDrms.getOrNull(i))
        }

        var insertedCount = 0
        var firstHdrs: Map<String, String> = emptyMap()
        var firstUrl = ""

        fun appendCandidate(url: String, hdrs: Map<String, String>, fmt: String, drmCfg: LiveDrmConfig?, tag: String, lang: String) {
            val clean = url.trim()
            if (clean.isBlank() || clean.startsWith("stremio-lazy://", true) || !seen.add(clean)) return
            newUrls.add(clean)
            newFormats.add(fmt)
            newNames.add(tag)
            newLangs.add(lang)
            newBundles.add(Bundle().apply { hdrs.forEach { (k, v) -> putString(k, v) } })
            newDrms.add(drmCfg)
            if (insertedCount == 0) {
                firstUrl = clean
                firstHdrs = hdrs
            }
            insertedCount++
        }

        resolved.forEachIndexed { chIdx, ch ->
            val exactLiveName = ch.headers["X-Server-Name"].orEmpty().ifBlank { ch.name }.trim()
            val labelPrefix = ch.playlistName.ifBlank { baseLabel }
            val modeTag = if (ch.streamUrl.contains("/api/stream-proxy", true)) "Relay" else "Direct"
            appendCandidate(
                ch.streamUrl,
                ch.headers,
                ch.format,
                ch.drm,
                when {
                    isLive && exactLiveName.isNotBlank() -> exactLiveName
                    resolved.size > 1 -> "$labelPrefix #${chIdx + 1} · $modeTag"
                    else -> "$labelPrefix · $modeTag"
                },
                ch.language
            )
            ch.fallbackUrls.forEachIndexed { fIdx, fUrl ->
                val fHdrs = ch.fallbackHeaders.getOrNull(fIdx) ?: ch.headers
                val fFmt = ch.fallbackFormats.getOrNull(fIdx) ?: ch.format
                val fDrm = ch.fallbackDrms.getOrNull(fIdx)
                val fServerName = fHdrs["X-Server-Name"].orEmpty().ifBlank { exactLiveName }
                val fTag = when {
                    isLive && fServerName.isNotBlank() -> fServerName
                    fUrl.contains("remux=1", true) -> "$labelPrefix · Remux"
                    fUrl.contains("/api/stream-proxy", true) -> "$labelPrefix · Relay"
                    else -> "$labelPrefix · Backup"
                }
                appendCandidate(fUrl, fHdrs, fFmt, fDrm, fTag, ch.language)
            }
        }

        for (i in (targetIdx + 1) until fallbackUrls.size) {
            newUrls.add(fallbackUrls[i])
            newFormats.add(fallbackFormatHints.getOrNull(i).orEmpty())
            newNames.add(fallbackProviderNames.getOrNull(i).orEmpty())
            newLangs.add(fallbackProviderLanguages.getOrNull(i).orEmpty())
            newBundles.add(fallbackHeaderBundles.getOrNull(i) ?: Bundle())
            newDrms.add(fallbackDrms.getOrNull(i))
        }

        if (insertedCount == 0) return false
        fallbackUrls = newUrls
        fallbackFormatHints = newFormats
        fallbackProviderNames = newNames
        fallbackProviderLanguages = newLangs
        fallbackHeaderBundles = newBundles
        fallbackDrms = newDrms
        if (currentFallbackIdx > targetIdx) {
            currentFallbackIdx += (insertedCount - 1)
        }
        refreshUiMirrorInfo()
        if (autoPrebufferFirst && firstUrl.isNotBlank()) {
            StreamingPlaybackCacheManager.prebufferHeadAsync(firstUrl, firstHdrs)
        }
        return true
    }

    private fun resolveLazyMirrorAndPlay(rawLazyUrl: String) {
        lazyResolveJob?.cancel()
        uiErrorMsg = null
        uiIsBuffering = true
        lazyResolveJob = lifecycleScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching { lazyLiveRepository.resolveLiveStreams(rawLazyUrl) }.getOrNull().orEmpty()
            }
            if (isFinishing || isDestroyed) return@launch
            if (resolved.isEmpty()) {
                recordServerResult(rawLazyUrl, false)
                advanceToNextFallbackOrError("Feed offline on this mirror.")
                return@launch
            }
            val idx = currentFallbackIdx
            if (idx in fallbackUrls.indices && spliceResolvedLazyIntoFallbacks(idx, resolved, autoPrebufferFirst = false)) {
                resetPerServerRecoveryFlags()
                streamFormatHint = fallbackFormatHints.getOrNull(idx).orEmpty()
                customHeaders.clear()
                fallbackHeaderBundles.getOrNull(idx)?.let { headers ->
                    headers.keySet().forEach { key -> headers.getString(key)?.let { customHeaders[key] = it } }
                }
                refreshUiMirrorInfo()
                beginLoadUrl(fallbackUrls[idx])
            } else {
                val first = resolved.firstOrNull() ?: run {
                    advanceToNextFallbackOrError("Feed offline on this mirror.")
                    return@launch
                }
                streamUrl = first.streamUrl
                streamFormatHint = first.format
                primaryFormatHint = first.format
                primaryDrm = first.drm
                customHeaders.clear()
                primaryHeaders.clear()
                first.headers.forEach { (k, v) ->
                    customHeaders[k] = v
                    primaryHeaders[k] = v
                }

                // Preserve resolved backup mirrors (first.fallbackUrls + resolved.drop(1)) alongside any remaining fallbacks
                val nextUrls = ArrayList<String>()
                val nextFormats = ArrayList<String>()
                val nextNames = ArrayList<String>()
                val nextLangs = ArrayList<String>()
                val nextBundles = ArrayList<Bundle>()
                val nextDrms = ArrayList<LiveDrmConfig?>()
                val seen = HashSet<String>().apply { add(first.streamUrl) }
                val baseLabel = streamTitle

                fun pushExtra(url: String, fmt: String, name: String, lang: String, hdrs: Map<String, String>, drmCfg: LiveDrmConfig?) {
                    val clean = url.trim()
                    if (clean.isBlank() || clean == rawLazyUrl || !seen.add(clean)) return
                    nextUrls.add(clean)
                    nextFormats.add(fmt)
                    nextNames.add(name)
                    nextLangs.add(lang)
                    nextBundles.add(Bundle().apply { hdrs.forEach { (k, v) -> putString(k, v) } })
                    nextDrms.add(drmCfg)
                }

                resolved.forEachIndexed { chIdx, ch ->
                    val label = ch.headers["X-Server-Name"].orEmpty().ifBlank { ch.name }.ifBlank { "$baseLabel #${chIdx + 1}" }
                    if (chIdx > 0) {
                        pushExtra(ch.streamUrl, ch.format, label, ch.language, ch.headers, ch.drm)
                    }
                    ch.fallbackUrls.forEachIndexed { fIdx, fUrl ->
                        val fHdrs = ch.fallbackHeaders.getOrNull(fIdx) ?: ch.headers
                        val fLabel = fHdrs["X-Server-Name"].orEmpty().ifBlank { "$label · Backup" }
                        pushExtra(
                            fUrl,
                            ch.fallbackFormats.getOrNull(fIdx) ?: ch.format,
                            fLabel,
                            ch.language,
                            fHdrs,
                            ch.fallbackDrms.getOrNull(fIdx)
                        )
                    }
                }
                fallbackUrls.forEachIndexed { fIdx, fUrl ->
                    val hdrMap = mutableMapOf<String, String>()
                    fallbackHeaderBundles.getOrNull(fIdx)?.let { b ->
                        b.keySet().forEach { k -> b.getString(k)?.let { hdrMap[k] = it } }
                    }
                    pushExtra(
                        fUrl,
                        fallbackFormatHints.getOrNull(fIdx).orEmpty(),
                        fallbackProviderNames.getOrNull(fIdx).orEmpty(),
                        fallbackProviderLanguages.getOrNull(fIdx).orEmpty(),
                        hdrMap,
                        fallbackDrms.getOrNull(fIdx)
                    )
                }
                fallbackUrls = nextUrls
                fallbackFormatHints = nextFormats
                fallbackProviderNames = nextNames
                fallbackProviderLanguages = nextLangs
                fallbackHeaderBundles = nextBundles
                fallbackDrms = nextDrms

                resetPerServerRecoveryFlags()
                refreshUiMirrorInfo()
                beginLoadUrl(first.streamUrl)
            }
        }
    }

    private fun handleRecoverableOrFailoverError(error: PlaybackException) {
        if (isFinishing || isDestroyed) return
        val activeUrlForTranscodeCheck = currentActiveUrl()
        if (isOfflinePlayback || isLocalOfflineUrl(activeUrlForTranscodeCheck)) {
            showPlaybackError("Unable to play this offline video. ${formatPlaybackErrorDetail(error)}")
            return
        }
        val isProxyQualityTranscode =
            uiTranscodeQuality != null ||
                (activeUrlForTranscodeCheck.contains("/api/stream-proxy", true) &&
                    activeUrlForTranscodeCheck.contains("quality=", true))
        if (isProxyQualityTranscode) {
            revertFromTranscodeQuality()
            return
        }
        val exo = player
        val cause = error.cause

        val preserved = capturePreservedPositionMs()
        if (preserved > 0L) startPosMs = preserved

        if (cause is BehindLiveWindowException && exo != null) {
            exo.seekToDefaultPosition()
            exo.prepare()
            exo.playWhenReady = true
            return
        }

        val causeSummary = "${cause?.javaClass?.simpleName.orEmpty()} ${cause?.message.orEmpty()} ${error.message.orEmpty()}"
        if (!textTrackDisabled && exo != null && (
                causeSummary.contains("TextRenderer", true) ||
                    causeSummary.contains("Subtitle", true) ||
                    causeSummary.contains("Subrip", true) ||
                    causeSummary.contains("Webvtt", true) ||
                    causeSummary.contains("Ssa", true) ||
                    causeSummary.contains("text/x-ssa", true) ||
                    causeSummary.contains("SubtitleDecoderException", true)
                )
        ) {
            textTrackDisabled = true
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            startPlaybackUrl(currentActiveUrl())
            return
        }

        val httpError = cause as? HttpDataSource.InvalidResponseCodeException
        val httpCode = httpError?.responseCode
        val isHardDeadHttp = httpCode in listOf(401, 404, 410, 451, 452, 453, 455, 456, 458, 462, 463) ||
            Regex("(?:response\\s*code|http)\\s*:?\\s*(?:401|404|410|451|452|453|455|456|458|462|463)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(causeSummary)
        val hasBackupMirror = currentFallbackIdx + 1 < fallbackUrls.size && prefs.getSettingBoolean("smart_failover", true)
        val isFormatError = cause is UnrecognizedInputFormatException ||
            causeSummary.contains("None of the available extractors", true) ||
            causeSummary.contains("ParserException", true) ||
            causeSummary.contains("EXTM3U", true) ||
            causeSummary.contains("does not start with", true)

        val isTransientIoOrHttp2 = (httpCode == null || httpCode < 400) && (
            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                causeSummary.contains("StreamResetException", true) ||
                causeSummary.contains("ProtocolException", true) ||
                causeSummary.contains("SocketTimeoutException", true) ||
                causeSummary.contains("SSLException", true) ||
                causeSummary.contains("EOFException", true)
            )

        if (!isHardDeadHttp && !http1Retried && isTransientIoOrHttp2) {
            http1Retried = true
            useLiveHttp1ForCurrent = true
            val cur = currentActiveUrl()
            triedUrls.remove(cur)
            startPlaybackUrl(cur)
            return
        }

        val isHttpBlocked = httpCode in listOf(403, 454, 457, 461, 475) ||
            Regex("(?:response\\s*code|http)\\s*:?\\s*(?:403|454|457|461|475)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(causeSummary)
        if (!isHardDeadHttp && !isHttpBlocked && !mimeSniffRetried && (isFormatError || isTransientIoOrHttp2)) {
            mimeSniffRetried = true
            sniffMimeAndRetryCurrentServer(error)
            return
        }
        val curActiveForRetry = currentActiveUrl()
        val isLocalProxyRetry = curActiveForRetry.contains("127.0.0.1:", true)
        // If this provider was already playing smoothly mid-movie (or is our local proxy) and hit a transient drop, retry IN-PLACE first
        if (!isLive && !isHardDeadHttp && !isHttpBlocked && httpCode != 429 && (hasPlayedCurrentServer || isLocalProxyRetry) && inPlaceReconnectCount < 2) {
            inPlaceReconnectCount++
            if (curActiveForRetry.contains("remux=1", true) && preserved >= 1_500L && performServerRemuxSeek(preserved)) {
                return
            }
            startPlaybackUrl(curActiveForRetry)
            return
        }

        val shouldRemuxViaRelay = isFormatError && mimeSniffRetried && activeDrmConfig() == null && !isLive && !hasBackupMirror
        val allowRelayBeforeFallback = (isHttpBlocked && (!hasBackupMirror || isLive)) || !hasBackupMirror || (isLive && isTransientIoOrHttp2 && httpCode != 429)
        if (!isHardDeadHttp && !proxyRelayAttempted && allowRelayBeforeFallback && !(hasBackupMirror && isFormatError && !isLive) && tryProxyRelayForCurrentServer(
                reason = httpCode?.let { "HTTP $it" } ?: error.errorCodeName,
                forceRemux = shouldRemuxViaRelay
            )
        ) {
            return
        }

        recordServerResult(currentActiveUrl(), false)
        if (currentFallbackIdx < 0 && capturedFromCacheMode && (isHardDeadHttp || isHttpBlocked)) {
            prefs.removeCapturedProvider(currentProgressStorageKey())
        }
        val msg = formatPlaybackErrorDetail(error)
        if (hasBackupMirror || prefs.getSettingBoolean("smart_failover", true)) {
            advanceToNextFallbackOrError(msg)
        } else {
            showPlaybackError(msg)
        }
    }

    private fun formatPlaybackErrorDetail(error: PlaybackException): String {
        val cause = error.cause
        val httpErr = cause as? HttpDataSource.InvalidResponseCodeException
        if (httpErr != null) {
            val code = httpErr.responseCode
            val reason = when (code) {
                401 -> "Unauthorized (token or account expired)"
                403 -> "Forbidden (blocked by server or CDN)"
                404 -> "Stream not found"
                410 -> "Stream expired / removed"
                429 -> "Rate limited (too many requests)"
                451, 452, 453 -> "IPTV account expired or disabled ($code)"
                454, 457, 461 -> "Provider rejected player User-Agent ($code)"
                455, 456 -> "Geographic or network block ($code)"
                458 -> "Concurrent stream session limit reached (458)"
                462, 463 -> "Registered device identifier rejected ($code)"
                in 500..599 -> "Server temporarily unavailable"
                else -> "Request rejected"
            }
            return "HTTP $code: $reason"
        }
        return when {
            cause is SSLException || cause?.cause is SSLException ->
                "SSL/TLS certificate error on this server"
            cause is UnknownHostException || cause?.cause is UnknownHostException ->
                "Server domain unreachable (DNS error)"
            cause is SocketTimeoutException || cause?.cause is SocketTimeoutException ->
                "Server connection timed out"
            cause is UnrecognizedInputFormatException ->
                "Unsupported or invalid stream format"
            error.message.isNullOrBlank() || error.message.equals("Source error", ignoreCase = true) ->
                "Stream failed (${error.errorCodeName.removePrefix("ERROR_CODE_").replace('_', ' ').lowercase(Locale.US)})"
            else -> error.message ?: "Unable to stream source (${error.errorCodeName})"
        }
    }

    private fun submitProbeTask(onSkipped: (() -> Unit)? = null, block: () -> Unit) {
        if (isFinishing || isDestroyed || streamProbeExecutor.isShutdown) {
            onSkipped?.invoke()
            return
        }
        try {
            streamProbeExecutor.execute(block)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            onSkipped?.invoke()
        } catch (_: Throwable) {
            onSkipped?.invoke()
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
        submitProbeTask {
            var detectedMime: String? = null
            var forceRemuxNeeded = false
            var isDeadHtmlOrJson = false
            try {
                val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
                fun readSample(res: okhttp3.Response): Pair<String, ByteArray> {
                    val ct = res.header("Content-Type").orEmpty().lowercase()
                    val stream = res.body?.byteStream() ?: return ct to ByteArray(0)
                    val buf = ByteArray(2048)
                    var total = 0
                    while (total < buf.size) {
                        val n = stream.read(buf, total, buf.size - total)
                        if (n <= 0) break
                        total += n
                    }
                    return ct to buf.copyOf(total)
                }

                val probeClient = if (useLiveHttp1ForCurrent) {
                    PlayerPlaybackNetworking.liveHttp1Client
                } else {
                    PlayerPlaybackNetworking.probeHttpClient
                }
                val firstReq = Request.Builder().url(cleanUrl).get().apply {
                    if (!isLive && !cleanUrl.contains(".m3u8", true)) {
                        header("Range", "bytes=0-2047")
                    }
                    safeHeaders.forEach { (k, v) -> header(k, v) }
                }.build()
                var probeOutcome: Pair<String, ByteArray>? = null
                var finalUrlLower = cleanUrl.lowercase()
                probeClient.newCall(firstReq).execute().use { res ->
                    finalUrlLower = res.request.url.toString().lowercase()
                    if (res.isSuccessful || res.code == 206) {
                        probeOutcome = readSample(res)
                    } else if (!isLive && res.code in listOf(405, 416, 501)) {
                        val plainReq = Request.Builder().url(cleanUrl).get().apply {
                            safeHeaders.forEach { (k, v) -> header(k, v) }
                        }.build()
                        probeClient.newCall(plainReq).execute().use { res2 ->
                            finalUrlLower = res2.request.url.toString().lowercase()
                            if (res2.isSuccessful || res2.code == 206) {
                                probeOutcome = readSample(res2)
                            } else {
                                isDeadHtmlOrJson = true
                            }
                        }
                    } else if (res.code in listOf(403, 404, 410, 429, 451, 500, 502, 503)) {
                        isDeadHtmlOrJson = !isLive || res.code in listOf(404, 410)
                    }
                }

                probeOutcome?.let { (ct, bytes) ->
                    val headStr = if (bytes.isNotEmpty()) {
                        String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8)
                            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                    } else ""
                    val headLow = headStr.lowercase()
                    val isHtmlOrJson = (headLow.startsWith("<!doctype") ||
                        headLow.startsWith("<html") ||
                        headLow.startsWith("<head") ||
                        headLow.startsWith("<?xml") ||
                        headLow.startsWith("<error") ||
                        headLow.contains("<code>expiredrequest") ||
                        headLow.contains("access denied") ||
                        headLow.contains("please generate link again") ||
                        headLow.startsWith("{\"error\"") ||
                        ct.contains("application/json") ||
                        ct.contains("application/xml") ||
                        ct.contains("text/xml")) &&
                        !headLow.contains("#extm3u") &&
                        !headLow.contains("#ext-x-") &&
                        !headLow.contains("<mpd")
                    if (isHtmlOrJson) {
                        isDeadHtmlOrJson = true
                    } else {
                        val finalPath = finalUrlLower.substringBefore("?").substringBefore("#")
                        detectedMime = when {
                            headStr.startsWith("#EXTM3U", true) || headStr.contains("#EXTM3U", true) || headStr.contains("#EXT-X-", true) || ct.contains("mpegurl", true) || finalPath.endsWith(".m3u8") ->
                                MimeTypes.APPLICATION_M3U8
                            headStr.contains("<MPD", true) || ct.contains("dash+xml", true) || finalPath.endsWith(".mpd") ->
                                MimeTypes.APPLICATION_MPD
                            bytes.size >= 8 && String(bytes, 4, 4, Charsets.US_ASCII) in setOf("ftyp", "styp", "moof", "moov") ->
                                MimeTypes.VIDEO_MP4
                            bytes.size >= 4 && bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() && bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte() ->
                                MimeTypes.VIDEO_MATROSKA
                            ct.startsWith("video/mp4") -> MimeTypes.VIDEO_MP4
                            ct.startsWith("video/webm") -> MimeTypes.VIDEO_WEBM
                            ct.contains("matroska") -> MimeTypes.VIDEO_MATROSKA
                            (bytes.isNotEmpty() && bytes[0] == 0x47.toByte()) || ct.contains("mp2t") || finalPath.endsWith(".ts") -> MimeTypes.VIDEO_MP2T
                            else -> null
                        }
                    }
                }
            } catch (_: Exception) {
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (detectedMime != null && detectedMime != forcedMimeOverride) {
                    forcedMimeOverride = detectedMime
                    startPlaybackUrl(rawUrl)
                } else if (!isDeadHtmlOrJson && !proxyRelayAttempted && tryProxyRelayForCurrentServer("Unrecognized format", forceRemux = forceRemuxNeeded || (!isLive && activeDrmConfig() == null))) {
                    // Proxy relay or live remux relay triggered only when origin wasn't confirmed dead/HTML/404/403
                } else {
                    recordServerResult(rawUrl, false)
                    val detailMsg = formatPlaybackErrorDetail(originalError)
                    if (prefs.getSettingBoolean("smart_failover", true)) {
                        advanceToNextFallbackOrError(detailMsg)
                    } else {
                        showPlaybackError(detailMsg)
                    }
                }
            }
        }
    }

    private fun tryProxyRelayForCurrentServer(reason: String, forceRemux: Boolean = false): Boolean {
        val rawUrl = currentActiveUrl()
        val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, customHeaders)
        val serverBase = prefs.getServerBaseUrl().trimEnd('/')
        if (!cleanUrl.startsWith("http", true)) return false

        // Bidirectional fallback: if already proxied via /api/stream-proxy, unwrap ONLY if direct URL wasn't already tried
        if (cleanUrl.contains("/api/stream-proxy", true)) {
            val uri = runCatching { Uri.parse(cleanUrl) }.getOrNull()
            val innerUrl = if (uri != null && uri.isHierarchical) {
                runCatching { uri.getQueryParameter("url")?.trim().orEmpty() }.getOrDefault("")
            } else ""
            if (innerUrl.startsWith("http", true) &&
                !innerUrl.contains("/api/stream-proxy", true) &&
                !triedUrls.contains(innerUrl)
            ) {
                proxyRelayAttempted = true
                if (uri != null && uri.isHierarchical) {
                    uri.getQueryParameter("h")?.let { b64 ->
                        try {
                            val decoded = String(Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
                            val j = JSONObject(decoded)
                            val it = j.keys()
                            while (it.hasNext()) {
                                val k = it.next()
                                val v = j.optString(k)
                                if (v.isNotBlank()) customHeaders[k] = v
                            }
                        } catch (_: Exception) {
                        }
                    }
                    uri.getQueryParameter("referer")?.takeIf { it.isNotBlank() }?.let { customHeaders["Referer"] = it }
                    uri.getQueryParameter("origin")?.takeIf { it.isNotBlank() }?.let { customHeaders["Origin"] = it }
                    uri.getQueryParameter("ua")?.takeIf { it.isNotBlank() }?.let { customHeaders["User-Agent"] = it }
                }
                activePlaybackUrlOverride = innerUrl
                showFailoverPill("Trying direct stream...")
                startPlaybackUrl(innerUrl)
                return true
            }
            return false
        }

        if (prefs.isZeroBackendMode() || serverBase.isBlank()) return false
        if (isP2pStreamUrl(cleanUrl) ||
            PlayerPlaybackNetworking.isLoopbackHost(Uri.parse(cleanUrl).host.orEmpty()) ||
            cleanUrl.startsWith(serverBase, true)
        ) {
            return false
        }

        proxyRelayAttempted = true
        val proxyBuilder = Uri.parse("$serverBase/api/stream-proxy").buildUpon()
            .appendQueryParameter("url", cleanUrl)
        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
        if (safeHeaders.isNotEmpty()) {
            val hdrObj = JSONObject()
            safeHeaders.forEach { (k, v) -> hdrObj.put(k, v) }
            val encodedH = Base64.encodeToString(
                hdrObj.toString().toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
            )
            proxyBuilder.appendQueryParameter("h", encodedH)
        }
        safeHeaders.entries.firstOrNull { it.key.equals("Referer", true) }?.value?.let {
            proxyBuilder.appendQueryParameter("referer", it)
        }
        safeHeaders.entries.firstOrNull { it.key.equals("Origin", true) }?.value?.let {
            proxyBuilder.appendQueryParameter("origin", it)
        }
        safeHeaders.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value?.let {
            proxyBuilder.appendQueryParameter("ua", it)
        }
        val drm = activeDrmConfig()
        if (drm != null && drm.clearKeys.isNotEmpty()) {
            proxyBuilder.appendQueryParameter("ck", "1")
        }
        if (forceRemux && drm == null) {
            proxyBuilder.appendQueryParameter("remux", "1")
            forcedMimeOverride = MimeTypes.VIDEO_MP4
        }
        val proxiedUrl = proxyBuilder.build().toString()
        if (triedUrls.contains(proxiedUrl)) return false
        activePlaybackUrlOverride = proxiedUrl
        showFailoverPill("Retrying via Stream Relay ($reason)...")
        startPlaybackUrl(proxiedUrl)
        return true
    }

    private fun showPlaybackError(message: String) {
        uiErrorMsg = message
        uiIsBuffering = false
    }

    private fun beginServerHealthCheck() {
        if (isLive) {
            beginLoadUrl(streamUrl)
            return
        }
        val formatsByUrl = linkedMapOf<String, String>().apply {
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
        val drmByUrl = buildMap {
            put(streamUrl, primaryDrm)
            fallbackUrls.forEachIndexed { index, url ->
                put(url, fallbackDrms.getOrNull(index))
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
            .filterNot { isP2pStreamUrl(it.first) }
        if (candidates.size <= 1) {
            beginLoadUrl(candidates.firstOrNull()?.first ?: streamUrl)
            return
        }
        uiIsBuffering = true
        val healthyFirstCandidates = candidates.filterNot {
            com.ariful.euthopiar.engine.StreamAcceleratorEngine.isHostCoolingDown(it.first)
        }
        val orderedForProbe = if (healthyFirstCandidates.isNotEmpty()) {
            healthyFirstCandidates + candidates.filter {
                com.ariful.euthopiar.engine.StreamAcceleratorEngine.isHostCoolingDown(it.first)
            }
        } else {
            candidates
        }
        val probeTargets = orderedForProbe.take(16)
        val probeTail = orderedForProbe.drop(16)
        val fastProbeClient = PlayerPlaybackNetworking.probeHttpClient.newBuilder()
            .connectTimeout(1_300, TimeUnit.MILLISECONDS)
            .readTimeout(1_500, TimeUnit.MILLISECONDS)
            .callTimeout(1_700, TimeUnit.MILLISECONDS)
            .build()
        lifecycleScope.launch(Dispatchers.IO) {
            val results = java.util.concurrent.ConcurrentHashMap<Int, Triple<Pair<String, Bundle>, Long, Boolean>>()
            val deadUrls = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
            val latch = java.util.concurrent.CountDownLatch(probeTargets.size)
            val firstWinnerLatch = java.util.concurrent.CountDownLatch(1)
            val winnerFound = AtomicBoolean(false)
            probeTargets.forEachIndexed { originalIndex, candidate ->
                submitProbeTask(onSkipped = { latch.countDown() }) {
                    try {
                        val (rawCandidateUrl, bundleHeaders) = candidate
                        val headerMap = mutableMapOf<String, String>()
                        bundleHeaders.keySet().forEach { key -> bundleHeaders.getString(key)?.let { headerMap[key] = it } }
                        val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawCandidateUrl, headerMap)
                        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)

                        val started = System.nanoTime()
                        var reachable = false
                        var latencyMs = 9_999L
                        if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                            try {
                                val requestBuilder = Request.Builder().url(cleanUrl).get()
                                    .header("X-Avo-Probe", "1")
                                if (!cleanUrl.contains(".m3u8", true)) {
                                    requestBuilder.header("Range", "bytes=0-2047")
                                }
                                safeHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }
                                fastProbeClient.newCall(requestBuilder.build()).execute().use { response ->
                                    if (response.isSuccessful || response.code == 206) {
                                        val ct = response.header("Content-Type").orEmpty().lowercase()
                                        val peekStr = try {
                                            val stream = response.body?.byteStream()
                                            val buf = ByteArray(2048)
                                            val read = stream?.read(buf) ?: 0
                                            if (read > 0) String(buf, 0, read, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n') else ""
                                        } catch (_: Exception) {
                                            ""
                                        }
                                        if (peekStr.startsWith("#EXTM3U", true)) {
                                            synchronized(formatsByUrl) { formatsByUrl[rawCandidateUrl] = "hls" }
                                        } else if (peekStr.contains("<MPD", true)) {
                                            synchronized(formatsByUrl) { formatsByUrl[rawCandidateUrl] = "dash" }
                                        }
                                        val isPlaylistOrMpd = peekStr.startsWith("#EXTM3U", true) || peekStr.contains("<MPD", true)
                                        val peekLow = peekStr.lowercase()
                                        val isBadBody = !isPlaylistOrMpd && (
                                            ct.contains("text/html") ||
                                                ct.contains("application/json") ||
                                                ct.contains("application/xml") ||
                                                ct.contains("text/xml") ||
                                                peekLow.startsWith("<!doctype") ||
                                                peekLow.startsWith("<html") ||
                                                peekLow.startsWith("<?xml") ||
                                                peekLow.startsWith("<error") ||
                                                peekLow.contains("<code>expiredrequest") ||
                                                peekLow.contains("access denied") ||
                                                peekLow.contains("please generate link again") ||
                                                peekLow.startsWith("{\"error\"")
                                            ) || (peekStr.contains("/test/segment_", true) && peekStr.contains("#EXT-X-PLAYLIST-TYPE:VOD", true))
                                        reachable = !isBadBody
                                        if (isBadBody) deadUrls.add(rawCandidateUrl)
                                    } else if (response.code in listOf(401, 403, 404, 410, 429, 451, 405, 416, 501)) {
                                        val errCt = response.header("Content-Type").orEmpty().lowercase()
                                        val softOk = !errCt.contains("text/html") && response.code in listOf(405, 416, 501)
                                        reachable = softOk
                                        val isPreSigned403 = response.code == 403 && (
                                            PlayerPlaybackNetworking.isPreSignedStorageUrl(response.request.url) ||
                                                errCt.contains("html") ||
                                                errCt.contains("json") ||
                                                errCt.contains("xml") ||
                                                errCt.contains("text/plain") ||
                                                cleanUrl.contains("workers.dev", true)
                                            )
                                        if (!softOk && (isPreSigned403 || response.code in listOf(404, 410, 451))) {
                                            deadUrls.add(rawCandidateUrl)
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
                        results[originalIndex] = Triple(candidate, score, reachable)
                        if (reachable && winnerFound.compareAndSet(false, true)) {
                            firstWinnerLatch.countDown()
                        }
                    } finally {
                        latch.countDown()
                    }
                }
            }
            try {
                // Wait long enough for mobile TLS handshakes on direct HTTPS mirrors, exiting early as soon as one responds reachable
                val gotWinner = firstWinnerLatch.await(1_400, TimeUnit.MILLISECONDS)
                if (gotWinner) {
                    latch.await(80, TimeUnit.MILLISECONDS)
                }
            } catch (_: InterruptedException) {
            }

            val rankedHead = probeTargets.indices.map { idx ->
                results[idx] ?: Triple(probeTargets[idx], 20_000L + idx * 5L, false)
            }.sortedBy { it.second }.map { it.first }
            val ordered = rankedHead + probeTail

            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed) return@withContext
                deadUrls.forEach { dead ->
                    if (dead != ordered.firstOrNull()?.first) {
                        triedUrls.add(dead)
                    }
                }
                val topOrdered = ordered.firstOrNull()
                if (topOrdered != null) {
                    streamUrl = topOrdered.first
                    streamFormatHint = formatsByUrl[streamUrl].orEmpty()
                    primaryFormatHint = streamFormatHint
                    primaryProviderName = namesByUrl[streamUrl].orEmpty()
                    primaryDrm = drmByUrl[streamUrl]
                    customHeaders.clear()
                    primaryHeaders.clear()
                    topOrdered.second.keySet().forEach { key ->
                        topOrdered.second.getString(key)?.let {
                            customHeaders[key] = it
                            primaryHeaders[key] = it
                        }
                    }
                    fallbackUrls = ordered.drop(1).map { it.first }
                    fallbackFormatHints = ordered.drop(1).map { formatsByUrl[it.first].orEmpty() }
                    fallbackProviderNames = ordered.drop(1).map { namesByUrl[it.first].orEmpty() }
                    fallbackDrms = ordered.drop(1).map { drmByUrl[it.first] }
                    fallbackHeaderBundles = ArrayList(ordered.drop(1).map { it.second })
                    refreshUiMirrorInfo()
                }
                beginLoadUrl(streamUrl)
            }
        }
    }

    private fun recordServerResult(url: String, success: Boolean, latencyMs: Long = 0L) {
        if (url.isBlank() || isOfflinePlayback || isLocalOfflineUrl(url)) return
        com.ariful.euthopiar.engine.StreamAcceleratorEngine.recordPlaybackOutcome(url, success, latencyMs)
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

    private fun isLocalOfflineUrl(url: String): Boolean =
        url.startsWith("file://", ignoreCase = true) ||
            url.startsWith("content://", ignoreCase = true)

    private fun isP2pStreamUrl(url: String): Boolean =
        url.startsWith("inbuilt-torrent://", ignoreCase = true) ||
            url.startsWith("magnet:", ignoreCase = true) ||
            url.contains("/api/torrent/stream", ignoreCase = true) ||
            url.substringBefore('?').endsWith(".torrent", ignoreCase = true)

    private fun beginLoadUrl(url: String) {
        prebufferCancelFlag?.set(true)
        if (url.startsWith("stremio-lazy://", ignoreCase = true)) {
            resolveLazyMirrorAndPlay(url)
        } else if (isP2pStreamUrl(url)) {
            advanceToNextFallbackOrError("P2P streams are disabled.")
        } else {
            startPlaybackUrl(url)
        }
    }

    private fun startPlaybackUrl(rawUrl: String) {
        if (isFinishing || isDestroyed) return
        val exo = player ?: return
        uiHandler.removeCallbacks(bufferingTimeout)
        uiIsBuffering = true
        uiErrorMsg = null
        triedUrls.add(rawUrl)
        refreshUiMirrorInfo()

        val (parsedCleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, customHeaders)
        triedUrls.add(parsedCleanUrl)
        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
        val preservedPos = capturePreservedPositionMs()

        var effectiveUrl = if (!isLive && !isOfflinePlayback && !isLocalOfflineUrl(parsedCleanUrl)) {
            com.ariful.euthopiar.engine.StreamAcceleratorEngine.getCachedRedirectUrl(parsedCleanUrl) ?: parsedCleanUrl
        } else {
            parsedCleanUrl
        }
        val safeStartPos: Long
        if (!isLive && effectiveUrl.contains("remux=1", true)) {
            val parsedRemux = runCatching { Uri.parse(effectiveUrl) }.getOrNull()
            val urlSeekSec = if (parsedRemux != null && parsedRemux.isHierarchical) {
                runCatching { parsedRemux.getQueryParameter("ss")?.toLongOrNull() ?: 0L }.getOrDefault(0L)
            } else 0L
            if (preservedPos >= 1_500L && (urlSeekSec == 0L || preservedPos > urlSeekSec * 1000L + 3_000L)) {
                val targetSec = preservedPos / 1000L
                val updated = buildProxyRemuxUrlWithSeek(effectiveUrl, targetSec)
                if (updated != null) {
                    effectiveUrl = updated
                    activePlaybackUrlOverride = updated
                    remuxBaseOffsetMs = targetSec * 1000L
                } else {
                    remuxBaseOffsetMs = urlSeekSec * 1000L
                }
            } else if (urlSeekSec > 0L) {
                remuxBaseOffsetMs = urlSeekSec * 1000L
            } else {
                remuxBaseOffsetMs = 0L
            }
            pendingInitialResumeMs = 0L
            safeStartPos = 0L
        } else {
            remuxBaseOffsetMs = 0L
            safeStartPos = if (preservedPos >= 1_000L && !isLive) preservedPos else 0L
            pendingInitialResumeMs = safeStartPos
            if (safeStartPos > 0L) {
                activeSeekPendingMs = safeStartPos
                lastSeekInvocationAtMs = System.currentTimeMillis()
                seekSettlingUntilMs = System.currentTimeMillis() + 2_500L
                uiCurrentPosMs = safeStartPos
            } else {
                explicitSwitchResumePosMs = -1L
            }
        }

        try {
            val drm = activeDrmConfig()
            val clearKeyKids = drm?.clearKeys?.keys?.toList().orEmpty()
            val hasClearKeyDrm = drm != null && !drm.type.equals("widevine", true) && !drm.type.equals("playready", true)
            val defaultSafeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(safeHeaders).toMap()
            okHttpSourceFactory?.setDefaultRequestProperties(defaultSafeHeaders)
            disguisedHlsFactory?.updateActiveSource(effectiveUrl, defaultSafeHeaders, clearKeyKids.toList(), hasClearKeyDrm = hasClearKeyDrm)
            activeServerStartedAt = System.currentTimeMillis()

            val mediaItem = buildMediaItem(effectiveUrl, forcedMimeOverride)
            val isRemuxProxy = effectiveUrl.contains("remux=1", true) || effectiveUrl.contains("127.0.0.1:", true)
            val lowerTarget = effectiveUrl.substringBefore("#").substringBefore("?").lowercase()
            val isDisguisedSegmented = lowerTarget.endsWith("/master.txt") ||
                lowerTarget.endsWith("/playlist.txt") ||
                (lowerTarget.contains("ferb.st/") && lowerTarget.endsWith(".txt"))
            val isSegmentedStream = effectiveUrl.contains(".m3u8", true) ||
                effectiveUrl.contains(".mpd", true) ||
                effectiveUrl.contains("chunklist", true) ||
                isDisguisedSegmented ||
                forcedMimeOverride == MimeTypes.APPLICATION_M3U8 ||
                forcedMimeOverride == MimeTypes.APPLICATION_MPD ||
                streamFormatHint.equals("hls", true) ||
                streamFormatHint.equals("dash", true) ||
                clearKeyKids.isNotEmpty()
            val isLocalOfflineFile = isOfflinePlayback || isLocalOfflineUrl(effectiveUrl)
            // Progressive VOD files (.mkv/.mp4/pixeldrain) use lock-free Resume Moment slice cache while live/remux go direct,
            // and offline file:// / content:// downloads MUST use DefaultDataSource (never OkHttpDataSource).
            val useDirectNetworkOnly = isLive || isRemuxProxy
            val dsFactory: DataSource.Factory? = when {
                isLocalOfflineFile -> localFileDataSourceFactory ?: DefaultDataSource.Factory(this)
                useDirectNetworkOnly -> disguisedHlsFactory
                isSegmentedStream -> cachedDataSourceFactory
                else -> progressiveMomentFactory ?: disguisedHlsFactory
            }
            val extractors = sharedExtractorsFactory
            val sourceFactory = if (dsFactory != null && extractors != null) {
                DefaultMediaSourceFactory(dsFactory, extractors).apply {
                    if (drm != null) {
                        val drmManager = when {
                            drm.clearKeys.isNotEmpty() -> buildClearKeyDrmManager(drm)
                            !drm.licenseUrl.isNullOrBlank() -> buildLicenseUrlDrmManager(drm.licenseUrl, drm.type, safeHeaders)
                            else -> null
                        }
                        if (drmManager != null) {
                            setDrmSessionManagerProvider { _ -> drmManager }
                        }
                    }
                }
            } else {
                null
            }

            val isDashStream = forcedMimeOverride == MimeTypes.APPLICATION_MPD ||
                (forcedMimeOverride == null && (effectiveUrl.contains(".mpd", true) || streamFormatHint.equals("dash", true)))
            val isExplicitHls = forcedMimeOverride == MimeTypes.APPLICATION_M3U8 ||
                (forcedMimeOverride == null && !isDashStream && !isDisguisedSegmented && !isRemuxProxy &&
                    (effectiveUrl.contains(".m3u8", true) ||
                        effectiveUrl.contains("chunklist", true) ||
                        streamFormatHint.equals("hls", true)))

            val mediaSource = if (dsFactory != null && isExplicitHls && drm == null) {
                runCatching {
                    HlsMediaSource.Factory(dsFactory)
                        .setAllowChunklessPreparation(true)
                        .createMediaSource(mediaItem)
                }.getOrElse {
                    sourceFactory?.createMediaSource(mediaItem)
                }
            } else {
                sourceFactory?.createMediaSource(mediaItem)
            }
            userManuallyPaused = false
            bufferingStartedAtMs = System.currentTimeMillis()
            exo.setSeekParameters(SeekParameters.CLOSEST_SYNC)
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
            exo.playWhenReady = true
            exo.prepare()
            exo.play()
        } catch (t: Throwable) {
            if (isOfflinePlayback || isLocalOfflineUrl(effectiveUrl)) {
                showPlaybackError(t.message ?: "Unable to open this offline file.")
                return
            }
            recordServerResult(rawUrl, false)
            if (!proxyRelayAttempted && tryProxyRelayForCurrentServer("Stream init error")) {
                return
            }
            if (prefs.getSettingBoolean("smart_failover", true) && currentFallbackIdx + 1 < fallbackUrls.size) {
                advanceToNextFallbackOrError(t.message ?: "Unable to open this stream.")
            } else {
                showPlaybackError(t.message ?: "Unable to open this stream.")
            }
        }
    }

    private fun advanceToNextFallbackOrError(errorMsg: String) {
        if (isOfflinePlayback || isLocalOfflineUrl(streamUrl)) {
            showPlaybackError(errorMsg)
            return
        }
        prebufferCancelFlag?.set(true)
        val preserved = capturePreservedPositionMs()
        if (!isLive && preserved > 0L) {
            startPosMs = preserved
        }
        val triedNormalized = triedUrls.mapTo(HashSet()) { it.trim().substringBefore("#").lowercase() }
        var nextIdx = currentFallbackIdx + 1
        while (nextIdx < fallbackUrls.size) {
            val candUrl = fallbackUrls[nextIdx]
            val candNorm = candUrl.trim().substringBefore("#").lowercase()
            if (triedUrls.contains(candUrl) || triedNormalized.contains(candNorm)) {
                nextIdx++
            } else {
                break
            }
        }
        val untriedIndices = (nextIdx until fallbackUrls.size).filter { i ->
            val u = fallbackUrls[i]
            val norm = u.trim().substringBefore("#").lowercase()
            !triedUrls.contains(u) && !triedNormalized.contains(norm)
        }
        val healthyUntriedIndices = if (isLive) {
            val healthy = untriedIndices.filter { i ->
                !com.ariful.euthopiar.engine.StreamAcceleratorEngine.isHostPersistentlyUnhealthy(fallbackUrls[i])
            }
            healthy.ifEmpty { untriedIndices }
        } else {
            untriedIndices
        }
        val untriedDirect = healthyUntriedIndices.filter { i ->
            val u = fallbackUrls[i]
            !u.startsWith("stremio-lazy://", ignoreCase = true) &&
                !isP2pStreamUrl(u) &&
                u.startsWith("http", true)
        }
        fun launchMirrorAtIndex(targetIdx: Int) {
            currentFallbackIdx = targetIdx
            resetPerServerRecoveryFlags()
            streamFormatHint = fallbackFormatHints.getOrNull(targetIdx).orEmpty()
            customHeaders.clear()
            fallbackHeaderBundles.getOrNull(targetIdx)?.let { headers ->
                headers.keySet().forEach { key -> headers.getString(key)?.let { customHeaders[key] = it } }
            }
            refreshUiMirrorInfo()
            val rawNextUrl = fallbackUrls[targetIdx]
            val nextUrl = if (rawNextUrl.startsWith("http", true)) {
                com.ariful.euthopiar.engine.StreamAcceleratorEngine.getCachedRedirectUrl(rawNextUrl) ?: rawNextUrl
            } else {
                rawNextUrl
            }
            val nextLabel = fallbackProviderNames.getOrNull(targetIdx).orEmpty()
                .ifBlank { "Server ${targetIdx + 2}/${fallbackUrls.size + 1}" }
            uiErrorMsg = null
            uiIsBuffering = true
            showFailoverPill("Switched to $nextLabel")
            if (targetIdx + 1 < fallbackUrls.size) {
                val upcomingUrl = fallbackUrls[targetIdx + 1]
                if (upcomingUrl.startsWith("stremio-lazy://", ignoreCase = true)) {
                    preResolveLazyMirrorInBackground(targetIdx + 1)
                } else {
                    val upcomingHdrs = mutableMapOf<String, String>()
                    fallbackHeaderBundles.getOrNull(targetIdx + 1)?.let { b ->
                        b.keySet().forEach { k -> b.getString(k)?.let { upcomingHdrs[k] = it } }
                    }
                    com.ariful.euthopiar.engine.StreamAcceleratorEngine.prewarmLinkAsync(
                        rawUrl = upcomingUrl,
                        headers = upcomingHdrs,
                        isHeavyHint = upcomingUrl.contains(".mkv", true) || upcomingUrl.contains("4k", true) || upcomingUrl.contains("2160p", true)
                    )
                }
            }
            beginLoadUrl(nextUrl)
        }
        if (nextIdx < fallbackUrls.size) {
            // Parallel-probe untried direct mirrors so dead ones are skipped in bulk (<1.5s) instead of stalling sequentially.
            // For Live TV, probe only across distinct hosts (up to 4) to avoid triggering single-account concurrent session locks.
            val probeCandidates = if (isLive) {
                untriedDirect
                    .distinctBy { idx ->
                        val raw = fallbackUrls.getOrNull(idx).orEmpty()
                        runCatching { Uri.parse(raw.substringBefore('|')).host.orEmpty().lowercase() }
                            .getOrDefault(raw)
                    }
                    .take(4)
            } else {
                untriedDirect.take(8)
            }
            if (probeCandidates.size >= 2) {
                val batch = probeCandidates
                uiErrorMsg = null
                uiIsBuffering = true
                showFailoverPill(if (isLive) "Finding fastest live backup..." else "Connecting to fastest live server...")
                val probeWaitMs = if (isLive) 1_600L else 2_000L
                val failoverClient = PlayerPlaybackNetworking.probeHttpClient.newBuilder()
                    .connectTimeout(probeWaitMs, TimeUnit.MILLISECONDS)
                    .readTimeout(if (isLive) 1_800L else 2_400L, TimeUnit.MILLISECONDS)
                    .callTimeout(if (isLive) 2_200L else 3_000L, TimeUnit.MILLISECONDS)
                    .build()
                lifecycleScope.launch(Dispatchers.IO) {
                    val reachableLatencies = java.util.concurrent.ConcurrentHashMap<Int, Long>()
                    val deadFound = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
                    val allDone = java.util.concurrent.CountDownLatch(batch.size)
                    val firstOk = java.util.concurrent.CountDownLatch(1)
                    batch.forEach { idx ->
                        submitProbeTask(onSkipped = { allDone.countDown() }) {
                            try {
                                val rawUrl = fallbackUrls.getOrNull(idx) ?: return@submitProbeTask
                                val hdrMap = mutableMapOf<String, String>()
                                fallbackHeaderBundles.getOrNull(idx)?.let { b ->
                                    b.keySet().forEach { k -> b.getString(k)?.let { hdrMap[k] = it } }
                                }
                                val (cleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, hdrMap)
                                val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
                                val startedNs = System.nanoTime()
                                val req = Request.Builder().url(cleanUrl).get().apply {
                                    if (!cleanUrl.contains(".m3u8", true)) header("Range", "bytes=0-2047")
                                    safeHeaders.forEach { (k, v) -> header(k, v) }
                                }.build()
                                failoverClient.newCall(req).execute().use { resp ->
                                    if (resp.isSuccessful || resp.code == 206) {
                                        val ct = resp.header("Content-Type").orEmpty().lowercase()
                                        val buf = ByteArray(1024)
                                        val n = try { resp.body?.byteStream()?.read(buf) ?: 0 } catch (_: Exception) { 0 }
                                        val head = if (n > 0) String(buf, 0, n, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n') else ""
                                        val headLow = head.lowercase()
                                        val isBad = !head.startsWith("#EXTM3U", true) && !head.contains("<MPD", true) && (
                                            ct.contains("text/html") || ct.contains("application/json") ||
                                                ct.contains("application/xml") || ct.contains("text/xml") ||
                                                headLow.startsWith("<!doctype") || headLow.startsWith("<html") ||
                                                headLow.startsWith("<?xml") || headLow.startsWith("<error") ||
                                                headLow.contains("<code>expiredrequest") ||
                                                headLow.contains("access denied") ||
                                                headLow.startsWith("{\"error\"")
                                            )
                                        if (!isBad) {
                                            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNs)
                                            reachableLatencies[idx] = elapsedMs
                                            firstOk.countDown()
                                        } else {
                                            deadFound.add(rawUrl)
                                        }
                                    } else if (resp.code in listOf(401, 403, 404, 410, 451)) {
                                        deadFound.add(rawUrl)
                                    }
                                }
                            } catch (_: Exception) {
                            } finally {
                                allDone.countDown()
                            }
                        }
                    }
                    try {
                        val gotFirst = firstOk.await(2_400, TimeUnit.MILLISECONDS)
                        if (gotFirst) {
                            // Brief grace window to pick the genuinely fastest reachable server among concurrent probes
                            allDone.await(120, TimeUnit.MILLISECONDS)
                        } else {
                            allDone.await(150, TimeUnit.MILLISECONDS)
                        }
                    } catch (_: InterruptedException) {
                    }
                    val chosen = reachableLatencies.entries.minByOrNull { it.value }?.key ?: -1
                    withContext(Dispatchers.Main) {
                        if (isFinishing || isDestroyed) return@withContext
                        deadFound.forEach { d ->
                            if (chosen < 0 || d != fallbackUrls.getOrNull(chosen)) triedUrls.add(d)
                        }
                        if (chosen in fallbackUrls.indices) {
                            launchMirrorAtIndex(chosen)
                        } else {
                            // Fall back to first still-untried mirror
                            val nextAliveIdx = untriedIndices.firstOrNull { i ->
                                val u = fallbackUrls.getOrNull(i).orEmpty()
                                u.isNotBlank() && !triedUrls.contains(u)
                            }
                            if (nextAliveIdx != null) {
                                launchMirrorAtIndex(nextAliveIdx)
                            } else {
                                showPlaybackError(formatAllServersTriedMsg(errorMsg, fallbackUrls.size + 1))
                            }
                        }
                    }
                }
                return
            }
            launchMirrorAtIndex(nextIdx)
            return
        }
        var activeDiscovery = liveMirrorDiscoveryJob
        if (!isLive && mediaId > 0 && !waitingForDiscoveryFallback && activeDiscovery?.isActive != true) {
            startBackgroundMirrorDiscovery()
            activeDiscovery = liveMirrorDiscoveryJob
        }
        if (!isLive && activeDiscovery?.isActive == true && !waitingForDiscoveryFallback) {
            waitingForDiscoveryFallback = true
            uiErrorMsg = null
            uiIsBuffering = true
            showFailoverPill("Searching backup servers...")
            lifecycleScope.launch {
                val foundFresh = withTimeoutOrNull(4_500L) {
                    while (activeDiscovery.isActive) {
                        val hasUntried = fallbackUrls.any { cand ->
                            val norm = cand.trim().substringBefore("#").lowercase()
                            !triedUrls.contains(cand) && triedUrls.none { it.trim().substringBefore("#").lowercase() == norm }
                        }
                        if (hasUntried) return@withTimeoutOrNull true
                        delay(200L)
                    }
                    fallbackUrls.any { cand ->
                        val norm = cand.trim().substringBefore("#").lowercase()
                        !triedUrls.contains(cand) && triedUrls.none { it.trim().substringBefore("#").lowercase() == norm }
                    }
                } ?: false
                waitingForDiscoveryFallback = false
                if (isFinishing || isDestroyed) return@launch
                if (foundFresh) {
                    advanceToNextFallbackOrError(errorMsg)
                } else {
                    showPlaybackError(formatAllServersTriedMsg(errorMsg, fallbackUrls.size + 1))
                }
            }
            return
        }
        if (isLive && !live403RescueAttempted) {
            live403RescueAttempted = true
            val rescueEventId = uiLiveEventId
            val rescueTitle = streamTitle
            val rescueTeamA = uiLiveTeamA
            val rescueTeamB = uiLiveTeamB
            val rescueCategory = uiLiveCategory
            val rescueChannelId = uiLiveMatchEvents.firstOrNull { it.id == rescueEventId }?.channelId
            val triedSnapshot = triedUrls.toSet()
            uiErrorMsg = null
            uiIsBuffering = true
            showFailoverPill("Searching backup live feeds...")
            lifecycleScope.launch {
                val rescuedFeeds = withContext(Dispatchers.IO) {
                    val out = ArrayList<LiveChannel>()
                    runCatching {
                        lazyLiveRepository.getLiveEvents(forceRefresh = true)
                    }
                    if (!rescueChannelId.isNullOrBlank() &&
                        (rescueChannelId.startsWith("event:", true) || rescueChannelId.startsWith("stremio-lazy://", true))
                    ) {
                        runCatching {
                            out.addAll(lazyLiveRepository.resolveLiveStreams(rescueChannelId))
                        }
                    }
                    runCatching {
                        out.addAll(
                            lazyLiveRepository.findLiveFallbackChannelsForEvent(
                                title = rescueTitle,
                                teamA = rescueTeamA,
                                teamB = rescueTeamB,
                                category = rescueCategory,
                                excludeUrls = triedSnapshot
                            )
                        )
                    }
                    out.distinctBy { it.streamUrl.trim().substringBefore('|').lowercase() }
                }
                if (isFinishing || isDestroyed || uiLiveEventId != rescueEventId) return@launch
                if (rescuedFeeds.isNotEmpty()) {
                    mergeExtraLiveProviders(rescuedFeeds)
                }
                val hasUntriedNow = fallbackUrls.any { cand ->
                    val norm = cand.trim().substringBefore("#").lowercase()
                    !triedUrls.contains(cand) && triedUrls.none { it.trim().substringBefore("#").lowercase() == norm }
                }
                if (hasUntriedNow) {
                    advanceToNextFallbackOrError(errorMsg)
                } else {
                    showPlaybackError(formatAllServersTriedMsg(errorMsg, fallbackUrls.size + 1))
                }
            }
            return
        }
        showPlaybackError(formatAllServersTriedMsg(errorMsg, fallbackUrls.size + 1))
    }

    private fun applySubtitleStyle() {
        val isBold = prefs.getSettingBoolean("subtitle_bold", true)
        val typeface = when (prefs.getSettingString("subtitle_font", "SANS").uppercase()) {
            "SERIF" -> Typeface.create(Typeface.SERIF, if (isBold) Typeface.BOLD else Typeface.NORMAL)
            "MONO" -> Typeface.create(Typeface.MONOSPACE, if (isBold) Typeface.BOLD else Typeface.NORMAL)
            "CONDENSED" -> Typeface.create("sans-serif-condensed", if (isBold) Typeface.BOLD else Typeface.NORMAL)
            else -> Typeface.create(Typeface.SANS_SERIF, if (isBold) Typeface.BOLD else Typeface.NORMAL)
        }
        val outlineEnabled = prefs.getSettingBoolean("subtitle_outline", true)
        val edgeType = if (!outlineEnabled) {
            CaptionStyleCompat.EDGE_TYPE_NONE
        } else {
            when (prefs.getSettingString("subtitle_edge", "DROP_SHADOW").uppercase()) {
                "NONE" -> CaptionStyleCompat.EDGE_TYPE_NONE
                "DROP_SHADOW" -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
                "SOFT_GLOW" -> CaptionStyleCompat.EDGE_TYPE_RAISED
                else -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
            }
        }
        playerView.subtitleView?.apply {
            setStyle(
                CaptionStyleCompat(
                    subtitleForeground,
                    subtitleBackground,
                    AndroidColor.TRANSPARENT,
                    edgeType,
                    AndroidColor.BLACK,
                    typeface
                )
            )
            setFractionalTextSize(0.0533f * subtitleScale, true)
            setBottomPaddingFraction(subtitleBottomPadding)
        }
    }

    private fun currentProgressStorageKey(): String {
        val mType = MediaType.from(mediaTypeRaw)
        return if (mType == MediaType.TV) {
            "tv:$mediaId:s${seasonNumber.coerceAtLeast(1)}e${episodeNumber.coerceAtLeast(1)}"
        } else {
            "movie:$mediaId"
        }
    }

    private fun stripTransientSeekParam(rawUrl: String): String {
        if (!rawUrl.contains("ss=", ignoreCase = true)) return rawUrl
        return rawUrl
            .replace(Regex("([?&])ss=\\d+(?=&|$)", RegexOption.IGNORE_CASE), "$1")
            .replace("?&", "?")
            .trimEnd('?', '&')
    }

    private fun captureWorkingProviderAndMoment(
        posOverrideMs: Long? = null,
        triggerMomentDownload: Boolean = false
    ) {
        if (isLive || isOfflinePlayback || isLocalOfflineUrl(currentActiveUrl()) || mediaId <= 0 || !hasPlayedCurrentServer) return
        val rawActiveUrl = currentActiveUrl().trim()
        if (!rawActiveUrl.startsWith("http", ignoreCase = true)) return
        val cleanCaptureUrl = stripTransientSeekParam(rawActiveUrl)
        val posMs = (posOverrideMs ?: capturePreservedPositionMs()).coerceAtLeast(0L)
        val durMs = effectiveSeekDurationMs().coerceAtLeast(0L)
        val progressKey = currentProgressStorageKey()
        val lang = if (currentFallbackIdx in fallbackProviderLanguages.indices) {
            fallbackProviderLanguages[currentFallbackIdx]
        } else {
            primaryProviderLanguage
        }.ifBlank { "Original" }

        prefs.saveCapturedProvider(
            CapturedStreamProvider(
                key = progressKey,
                url = cleanCaptureUrl,
                format = streamFormatHint.ifBlank {
                    when {
                        cleanCaptureUrl.contains(".m3u8", true) -> "hls"
                        cleanCaptureUrl.contains(".mpd", true) -> "dash"
                        else -> "mp4"
                    }
                },
                providerName = currentActiveProviderLabel().ifBlank { primaryProviderName },
                audioLanguage = lang,
                headers = LinkedHashMap(customHeaders),
                drm = activeDrmConfig(),
                resumePosMs = posMs,
                durationMs = durMs,
                capturedAtMs = System.currentTimeMillis()
            )
        )
        if (triggerMomentDownload) {
            StreamingPlaybackCacheManager.prebufferResumeMomentAsync(
                context = applicationContext,
                rawUrl = cleanCaptureUrl,
                headers = LinkedHashMap(customHeaders),
                resumeMs = posMs,
                durationMs = durMs,
                allowDuringPlayback = true
            )
        }
    }

    private fun saveCurrentProgress(allowMomentPrefetch: Boolean = false) {
        if (isLive || mediaId <= 0 || player == null) return
        val posMs = capturePreservedPositionMs().coerceAtLeast(0L)
        val durMs = effectiveSeekDurationMs().coerceAtLeast(0L)
        if (hasPlayedCurrentServer) {
            captureWorkingProviderAndMoment(
                posOverrideMs = posMs,
                triggerMomentDownload = allowMomentPrefetch
            )
        }
        if (posMs < 2_000L) return

        val posSec = posMs / 1000L
        val durSec = durMs / 1000L
        val mType = MediaType.from(mediaTypeRaw)
        val key = currentProgressStorageKey()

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
                currentTimeMs = posMs,
                durationSec = durSec,
                imdbId = mediaImdbId,
                releaseDate = mediaReleaseDate,
                genreIds = intent.getIntegerArrayListExtra("EXTRA_GENRE_IDS")?.toList().orEmpty(),
                originalLanguage = intent.getStringExtra("EXTRA_ORIGINAL_LANGUAGE").orEmpty().ifBlank { "en" },
                updatedAt = System.currentTimeMillis()
            )
        )

        // Auto-delete completed offline TV/anime episode once watched past 92% (or final 60s on >=5m episodes)
        if (mType == MediaType.TV &&
            seasonNumber > 0 &&
            episodeNumber > 0 &&
            durMs >= 300_000L &&
            (posMs.toFloat() / durMs.toFloat() >= 0.92f || (durMs - posMs) <= 60_000L) &&
            runCatching { prefs.getSettingBoolean("auto_delete_watched_downloads", true) }.getOrDefault(true)
        ) {
            runCatching {
                UniversalDownloadEngine.getInstance(applicationContext)
                    .deleteCompletedEpisodeIfWatched(mediaId, seasonNumber, episodeNumber)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && player?.isPlaying == true) {
            enterPipSafe()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        uiPipMode = isInPictureInPictureMode
    }

    private fun handlePlayPauseToggle(exo: ExoPlayer) {
        if (uiIsEnded) {
            userManuallyPaused = false
            startPosMs = 0L
            lastKnownPlaybackPosMs = 0L
            activeSeekPendingMs = -1L
            exo.seekTo(0L)
            if (exo.playbackState == Player.STATE_IDLE) {
                exo.prepare()
            }
            exo.playWhenReady = true
            exo.play()
            uiIsEnded = false
            return
        }
        if (exo.isPlaying) {
            userManuallyPaused = true
            exo.pause()
            return
        }
        userManuallyPaused = false
        when (exo.playbackState) {
            Player.STATE_IDLE -> {
                val active = currentActiveUrl()
                if (active.isNotBlank()) {
                    startPlaybackUrl(active)
                } else {
                    exo.playWhenReady = true
                    exo.prepare()
                    exo.play()
                }
            }
            Player.STATE_BUFFERING -> {
                val stalledLong = bufferingStartedAtMs > 0L && (System.currentTimeMillis() - bufferingStartedAtMs) >= 1_500L
                if (stalledLong) {
                    val active = currentActiveUrl()
                    if (active.isNotBlank()) {
                        startPlaybackUrl(active)
                        return
                    }
                }
                exo.playWhenReady = true
                exo.play()
            }
            else -> {
                exo.playWhenReady = true
                exo.play()
                if (exo.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    exo.seekTo(exo.currentPosition.coerceAtLeast(0L))
                    exo.play()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!userManuallyPaused) {
            player?.playWhenReady = true
        }
        uiHandler.removeCallbacks(progressTicker)
        uiHandler.postDelayed(progressTicker, 15_000L)
    }

    override fun onPause() {
        super.onPause()
        deactivateLongPress2xSpeed()
        uiHandler.removeCallbacks(progressTicker)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) {
            // Keep playing in PiP
            saveCurrentProgress(allowMomentPrefetch = false)
        } else {
            player?.pause()
            StreamingPlaybackCacheManager.setActivePlaybackStreaming(false)
            saveCurrentProgress(allowMomentPrefetch = true)
        }
    }

    private fun loadSkipSegmentsAsync() {
        lifecycleScope.launch {
            val isAnime = mediaTitle.contains("anime", ignoreCase = true) ||
                primaryProviderName.contains("ani", ignoreCase = true) ||
                primaryProviderName.contains("crunchy", ignoreCase = true) ||
                primaryProviderName.contains("hianime", ignoreCase = true) ||
                primaryProviderName.contains("gogo", ignoreCase = true) ||
                primaryProviderName.contains("zoro", ignoreCase = true)
            val durSec = (knownStreamDurationMs / 1000L).toInt().takeIf { it > 60 } ?: 0
            val result = runCatching {
                AvoRepository(prefs).fetchSkipSegments(
                    title = mediaTitle,
                    isAnime = isAnime,
                    season = seasonNumber.coerceAtLeast(1),
                    episode = episodeNumber,
                    durationSec = durSec,
                    imdbId = mediaImdbId
                )
            }.getOrDefault(SkipSegmentsResult())
            skipSegments = result
        }
    }

    private fun preloadNextEpisodeInBackground() {
        if (episodeNumber <= 0 || seasonNumber <= 0 || mediaId <= 0) return
        val nextEp = episodeNumber + 1
        val dlEngine = runCatching { UniversalDownloadEngine.getInstance(applicationContext) }.getOrNull()
        // Skip network preload if next episode is already completely downloaded locally
        if (dlEngine?.findCompletedEpisodeFile(mediaId, seasonNumber, nextEp) != null) return

        val nextTarget = ServerPickerTarget(
            item = com.ariful.euthopiar.data.MediaItem(
                id = mediaId,
                mediaType = MediaType.from(mediaTypeRaw),
                title = mediaTitle,
                posterPath = posterPath,
                backdropPath = backdropPath,
                releaseDate = mediaReleaseDate.orEmpty(),
                originalLanguage = intent.getStringExtra("EXTRA_ORIGINAL_LANGUAGE").orEmpty().ifBlank { "en" },
                imdbId = mediaImdbId?.takeIf { it.startsWith("tt", true) },
                genreIds = intent.getIntegerArrayListExtra("EXTRA_GENRE_IDS")?.toList().orEmpty()
            ),
            seasonNumber = seasonNumber,
            episodeNumber = nextEp,
            episodeTitle = "$mediaTitle · S${seasonNumber}E$nextEp",
            initialTimeSec = 0L
        )
        runCatching {
            triggerAutoplayPrefetch(lazyLiveRepository, nextTarget, uiPreferredQualityPref)
        }

        val autoDownloadEnabled = runCatching { prefs.getSettingBoolean("auto_download_next_ep", true) }.getOrDefault(true)
        if (!autoDownloadEnabled || dlEngine == null) return
        if (dlEngine.hasActiveOrCompletedEpisode(mediaId, seasonNumber, nextEp)) return

        nextEpPreloadJob?.cancel()
        nextEpPreloadJob = lifecycleScope.launch(Dispatchers.IO) {
            try {
                val collected = mutableListOf<StreamSource>()
                try {
                    withTimeoutOrNull(12_000L) {
                        lazyLiveRepository.resolveStreamsProgressive(nextTarget).collect { batch ->
                            if (batch.sources.isNotEmpty()) {
                                val shouldStopEarly = synchronized(collected) {
                                    val existingUrls = collected.mapTo(HashSet()) { it.url }
                                    batch.sources.forEach { src ->
                                        if (existingUrls.add(src.url)) collected.add(src)
                                    }
                                    val hasDirect = collected.any {
                                        !it.isP2P &&
                                            !it.url.startsWith("inbuilt-torrent://", true) &&
                                            !it.url.startsWith("magnet:", true) &&
                                            !it.format.equals("youtube", true) &&
                                            it.isReachable != false
                                    }
                                    hasDirect && collected.size >= 4
                                }
                                // Stop early once we have healthy direct candidates to avoid burning bandwidth while streaming
                                if (shouldStopEarly) {
                                    throw CancellationException("enough_candidates")
                                }
                            }
                        }
                    }
                } catch (c: CancellationException) {
                    if (c.message != "enough_candidates") throw c
                }
                val snapshot = synchronized(collected) { collected.toList() }
                if (snapshot.isNotEmpty()) {
                    dlEngine.autoEnqueueNextEpisodeDownload(
                        mediaId = mediaId,
                        mediaType = MediaType.from(mediaTypeRaw),
                        mediaTitle = mediaTitle,
                        season = seasonNumber,
                        nextEpisode = nextEp,
                        candidates = snapshot,
                        posterPath = posterPath,
                        backdropPath = backdropPath
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
            }
        }
    }

    private fun launchNextEpisode() {
        if (nextEpLaunched || episodeNumber <= 0 || seasonNumber <= 0) return
        nextEpLaunched = true
        nextEpPreloadJob?.cancel()
        uiShowNextEpCard = false
        saveCurrentProgress()
        val nextEp = episodeNumber + 1
        val localNextFile = runCatching {
            UniversalDownloadEngine.getInstance(applicationContext).findCompletedEpisodeFile(mediaId, seasonNumber, nextEp)
        }.getOrNull()
        val nextIntent = Intent(this, NativePlayerActivity::class.java).apply {
            putExtra("EXTRA_MEDIA_ID", mediaId)
            putExtra("EXTRA_MEDIA_TYPE", mediaTypeRaw)
            putExtra("EXTRA_MEDIA_TITLE", mediaTitle)
            putExtra("EXTRA_TITLE", "$mediaTitle · S${seasonNumber}E$nextEp")
            putExtra("EXTRA_IMDB_ID", mediaImdbId)
            putExtra("EXTRA_RELEASE_DATE", mediaReleaseDate)
            putExtra("EXTRA_POSTER_PATH", posterPath)
            putExtra("EXTRA_BACKDROP_PATH", backdropPath)
            putExtra("EXTRA_SEASON_NUM", seasonNumber)
            putExtra("EXTRA_EPISODE_NUM", nextEp)
            if (localNextFile != null) {
                putExtra("EXTRA_URL", localNextFile.toURI().toString())
                putExtra("EXTRA_FORMAT", localNextFile.extension.lowercase(Locale.ROOT).ifBlank { "mp4" })
                putExtra("EXTRA_IS_OFFLINE", true)
                putExtra("EXTRA_SKIP_BG_DISCOVERY", true)
                putExtra("EXTRA_PROVIDER_DISCOVERY", false)
                putExtra("EXTRA_PROVIDER_NAME", "Offline Download")
            } else {
                putExtra("EXTRA_PROVIDER_DISCOVERY", true)
            }
            putExtra("EXTRA_PREFERRED_QUALITY", uiPreferredQualityPref)
        }
        try {
            startActivity(nextIntent)
            finish()
        } catch (_: Exception) {
            nextEpLaunched = false
            Toast.makeText(this, "Unable to launch next episode.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun searchOnlineSubtitlesNow() {
        uiOnlineSubSearching = true
        uiOnlineSubSearchedOnce = true
        lifecycleScope.launch {
            val langIso = when (prefs.getPreferredAudioLanguages().firstOrNull()?.lowercase(Locale.ROOT)) {
                "hi", "hindi" -> "hin"
                "bn", "bengali", "bangla" -> "ben"
                "es", "spanish" -> "spa"
                "fr", "french" -> "fre"
                "ar", "arabic" -> "ara"
                else -> "eng"
            }
            val found = runCatching {
                AvoRepository(prefs).searchOnlineSubtitles(
                    imdbId = mediaImdbId,
                    mediaType = MediaType.from(mediaTypeRaw),
                    season = seasonNumber,
                    episode = episodeNumber,
                    title = mediaTitle,
                    languageIso = langIso
                )
            }.getOrDefault(emptyList())
            uiOnlineSubResults = found
            uiOnlineSubSearching = false
        }
    }

    private fun loadOnlineSubtitleOption(opt: OnlineSubtitleOption) {
        uiOnlineSubLoadingId = opt.id
        lifecycleScope.launch {
            val text = AvoRepository(prefs).downloadSubtitleText(opt.downloadUrl, opt.isGzip)
            uiOnlineSubLoadingId = null
            if (text.isNullOrBlank()) {
                Toast.makeText(this@NativePlayerActivity, "Could not download subtitle", Toast.LENGTH_SHORT).show()
                return@launch
            }
            activeOnlineSubtitleText = text
            activeOnlineSubtitleLabel = opt.fileName
            activeOnlineSubtitleLang = opt.languageCode.ifBlank { "en" }
            activeOnlineSubtitleFormat = opt.format.ifBlank { "srt" }
            applyActiveOnlineSubtitleWithOffset()
            uiActiveSheet = null
            Toast.makeText(this@NativePlayerActivity, "Loaded ${opt.language} subtitle", Toast.LENGTH_SHORT).show()
        }
    }

    private fun adjustSubtitleDelay(deltaMs: Long, reset: Boolean = false) {
        uiSubtitleDelayMs = if (reset) 0L else (uiSubtitleDelayMs + deltaMs).coerceIn(-10_000L, 10_000L)
        if (!activeOnlineSubtitleText.isNullOrBlank()) {
            applyActiveOnlineSubtitleWithOffset()
        } else {
            // Try loading active external HTTP subtitle URL locally so delay shifting works on it too
            val extHttpSub = subtitleConfigs.firstOrNull {
                it.uri.scheme.equals("http", true) || it.uri.scheme.equals("https", true)
            }
            if (extHttpSub != null) {
                lifecycleScope.launch {
                    val fetched = AvoRepository(prefs).downloadSubtitleText(extHttpSub.uri.toString(), false)
                    if (!fetched.isNullOrBlank()) {
                        activeOnlineSubtitleText = fetched
                        activeOnlineSubtitleLabel = extHttpSub.label ?: "External Subtitle"
                        activeOnlineSubtitleLang = extHttpSub.language ?: "en"
                        activeOnlineSubtitleFormat = if (extHttpSub.mimeType == MimeTypes.TEXT_VTT) "vtt" else "srt"
                        applyActiveOnlineSubtitleWithOffset()
                    } else {
                        Toast.makeText(this@NativePlayerActivity, "Search an online subtitle to shift timing", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                Toast.makeText(
                    this@NativePlayerActivity,
                    "Sync set to ${"%+.1fs".format(uiSubtitleDelayMs / 1000f)} (applies to online/external subs)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun applyActiveOnlineSubtitleWithOffset() {
        val rawText = activeOnlineSubtitleText ?: return
        val exo = player ?: return
        val shifted = AvoRepository(prefs).shiftSubtitleTimestamps(rawText, uiSubtitleDelayMs)
        val ext = if (activeOnlineSubtitleFormat.equals("vtt", true)) "vtt" else "srt"
        val mime = if (ext == "vtt") MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
        val subDir = java.io.File(cacheDir, "subtitles").apply { mkdirs() }
        val outFile = java.io.File(subDir, "active_sub_${System.currentTimeMillis()}.$ext")
        runCatching {
            outFile.writeText(shifted, Charsets.UTF_8)
            val newSubConfig = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(outFile))
                .setMimeType(mime)
                .setLanguage(activeOnlineSubtitleLang)
                .setLabel(activeOnlineSubtitleLabel ?: "Online Subtitle")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            subtitleConfigs = listOf(newSubConfig) + subtitleConfigs.filterNot {
                it.label == newSubConfig.label && it.uri.scheme == "file"
            }
            uiHasSubtitles = true
            val curPos = currentPlaybackPositionMs()
            val wasPlaying = exo.isPlaying
            val activeUrl = currentActiveUrl()
            textTrackDisabled = false
            val item = buildMediaItem(activeUrl, mimeOverride = null)
            exo.setMediaItem(item, curPos)
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
            exo.prepare()
            if (wasPlaying) exo.play()
        }
    }

    override fun onDestroy() {
        runCatching { deactivateLongPress2xSpeed() }
        providerDiscoveryJob?.cancel()
        liveMirrorDiscoveryJob?.cancel()
        lazyResolveJob?.cancel()
        prebufferCancelFlag?.set(true)
        runCatching { prebufferExecutor.shutdownNow() }
        runCatching { StreamingPlaybackCacheManager.setActivePlaybackStreaming(false) }
        uiHandler.removeCallbacks(telemetryTicker)
        uiHandler.removeCallbacks(progressTicker)
        uiHandler.removeCallbacks(bufferingTimeout)
        failoverDismissRunnable?.let { uiHandler.removeCallbacks(it) }
        runCatching { streamProbeExecutor.shutdownNow() }
        if (::prefs.isInitialized) {
            runCatching { saveCurrentProgress(allowMomentPrefetch = true) }
        }
        // Detach and release ExoPlayer BEFORE deleting any temp cache directories so open codecs/file descriptors close cleanly first
        runCatching { player?.audioSessionId?.let { AudioFxManager.detachIfSession(it) } }
        if (::playerView.isInitialized) {
            runCatching { playerView.player = null }
        }
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        val appCtx = applicationContext
        Thread(
            { runCatching { StreamingPlaybackCacheManager.clearP2pTempCache(appCtx) } },
            "AvoLegacyP2pClean"
        ).apply {
            isDaemon = true
            start()
        }
        super.onDestroy()
    }
}
