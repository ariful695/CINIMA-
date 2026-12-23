package com.ariful.euthopiar

import android.app.DownloadManager
import android.app.PictureInPictureParams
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
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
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
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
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
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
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
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.CapturedStreamProvider
import com.ariful.euthopiar.data.LiveChannel
import com.ariful.euthopiar.data.LiveEventItem
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.ui.screens.resolveBestAutoplayStream
import com.ariful.euthopiar.data.LiveDrmConfig
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.player.DisguisedHlsDataSource
import com.ariful.euthopiar.player.MasqueradedMimeDataSource
import com.ariful.euthopiar.player.PlayerPlaybackNetworking
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.ResilientUrlImage
import androidx.lifecycle.lifecycleScope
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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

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
    private val prebufferExecutor = Executors.newSingleThreadExecutor()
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
    private var hasPlayedCurrentServer: Boolean = false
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
    private var skipIntroDismissed = false

    private var uiP2pVisible by mutableStateOf(false)
    private var uiP2pProgress by mutableFloatStateOf(0.08f)
    private var uiP2pStatus by mutableStateOf("Connecting to BitTorrent swarm & peers...")
    private var uiP2pStats by mutableStateOf("Peers: 0 · Seeds: 0 · Speed: 0 KB/s")
    private var uiP2pPeers by mutableIntStateOf(0)
    private var uiP2pSeeders by mutableIntStateOf(0)
    private var uiP2pSpeed by mutableStateOf("0 KB/s")
    private var uiP2pBufferMb by mutableStateOf("0.0 / 4.0 MB")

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
    private var seekSettlingUntilMs: Long = 0L
    private var activeSeekPendingMs: Long = -1L
    private var explicitSwitchResumePosMs: Long = -1L
    private var lastKnownPlaybackPosMs: Long = 0L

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
        val exoPos = currentPlaybackPositionMs()
        if (activeSeekPendingMs >= 0L) {
            return maxOf(activeSeekPendingMs, exoPos)
        }
        return maxOf(
            exoPos,
            lastKnownPlaybackPosMs.coerceAtLeast(0L),
            startPosMs.coerceAtLeast(0L)
        )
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
            // Check whether ExoPlayer's buffer is filling OR active network bytes are arriving (for MKV/MP4 headers where bufferedPosition stays 0ms)
            val currentBuffered = active.bufferedPosition.coerceAtLeast(0L)
            val isNetworkActive = StreamingPlaybackCacheManager.isActivelyReceivingBytes(3_500L)
            if ((currentBuffered > lastBufferedSnapshotMs + 300L || isNetworkActive) && bufferingExtensionCount < 4) {
                lastBufferedSnapshotMs = currentBuffered
                bufferingExtensionCount++
                uiHandler.postDelayed(bufferingTimeout, 8_000L)
                return@Runnable
            }
            val preserved = capturePreservedPositionMs()
            if (preserved > 0L) startPosMs = preserved
            if (!isLive && !active.isCurrentMediaItemSeekable && activeSeekPendingMs >= 4_000L && !activeUrl.contains("remux=1", true)) {
                if (performServerRemuxSeek(preserved)) return@Runnable
            }
            // If this provider already played frames cleanly, reconnect the SAME provider in-place before switching
            if (!isLive && hasPlayedCurrentServer && inPlaceReconnectCount < 2) {
                inPlaceReconnectCount++
                startPlaybackUrl(activeUrl)
                return@Runnable
            }
            val hasBackup = currentFallbackIdx + 1 < fallbackUrls.size && prefs.getSettingBoolean("smart_failover", true)
            if (!hasBackup && !proxyRelayAttempted && tryProxyRelayForCurrentServer("Buffering timed out")) return@Runnable
            if (hasBackup) {
                advanceToNextFallbackOrError("This stream did not respond in time")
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
                    if (livePos > 0L && (activeSeekPendingMs < 0L || abs(livePos - activeSeekPendingMs) <= 4_500L)) {
                        if (activeSeekPendingMs >= 0L && abs(livePos - activeSeekPendingMs) <= 4_500L) {
                            activeSeekPendingMs = -1L
                        }
                        lastKnownPlaybackPosMs = livePos
                    }
                    val now = System.currentTimeMillis()
                    if (!uiIsScrubbing && now >= seekSettlingUntilMs && (activeSeekPendingMs < 0L || active.playbackState != Player.STATE_BUFFERING)) {
                        uiCurrentPosMs = if (activeSeekPendingMs >= 4_000L && livePos < 2_000L) {
                            activeSeekPendingMs
                        } else {
                            livePos
                        }
                    }
                    val exoDur = active.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                    if (exoDur > 0L) knownStreamDurationMs = exoDur
                    uiDurationMs = maxOf(exoDur, knownStreamDurationMs)
                    uiBufferedPosMs = (remuxBaseOffsetMs + active.bufferedPosition.coerceAtLeast(0L)).coerceAtLeast(0L)
                    uiIsPlaying = active.isPlaying
                    uiThroughputKbps = StreamingPlaybackCacheManager.currentThroughputKbps
                    val isEpisode = !isLive && seasonNumber > 0 && episodeNumber > 0
                    val introSec = prefs.getSettingInt("intro_duration_sec", 85).coerceIn(15, 240) * 1_000L
                    val outroSec = prefs.getSettingInt("outro_duration_sec", 30).coerceIn(10, 120) * 1_000L
                    val inIntroWindow = uiCurrentPosMs in 20_000L..(20_000L + introSec + 45_000L)
                    val inOutroWindow = uiDurationMs > 300_000L && uiCurrentPosMs >= (uiDurationMs - outroSec - 15_000L)
                    uiShowSkipIntro = prefs.getSettingBoolean("auto_skip_intro", false) &&
                        isEpisode &&
                        !skipIntroDismissed &&
                        !uiPipMode &&
                        (inIntroWindow || inOutroWindow)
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
        respectUserSelection = intent.getBooleanExtra("EXTRA_RESPECT_USER_SELECTION", true)
        skipBgDiscovery = intent.getBooleanExtra("EXTRA_SKIP_BG_DISCOVERY", false)
        val rawFallbackFormats = intent.getStringArrayListExtra("EXTRA_FALLBACK_FORMATS") ?: emptyList()
        val rawFallbackProviderNames = intent.getStringArrayListExtra("EXTRA_FALLBACK_PROVIDER_NAMES") ?: emptyList()
        val rawFallbackProviderLanguages = intent.getStringArrayListExtra("EXTRA_FALLBACK_SERVER_LANGUAGES") ?: emptyList()
        startPosMs = intent.getLongExtra("EXTRA_START_POS_MS", 0L).coerceAtLeast(0L)
        val rawFallbackUrls = intent.getStringArrayListExtra("EXTRA_FALLBACK_URLS") ?: emptyList()
        @Suppress("DEPRECATION")
        val rawFallbackHeaderBundles = intent.getParcelableArrayListExtra<Bundle>("EXTRA_FALLBACK_HEADER_BUNDLES") ?: arrayListOf()

        // Parse primary & fallback ClearKey DRM configurations
        primaryDrm = parseDrmFromIntent(
            type = intent.getStringExtra("EXTRA_DRM_TYPE"),
            licenseUrl = intent.getStringExtra("EXTRA_DRM_LICENSE_URL"),
            ckBundle = intent.getBundleExtra("EXTRA_DRM_CLEAR_KEYS")
        )
        val rawFallbackDrms = (intent.getStringArrayListExtra("EXTRA_FALLBACK_DRM_JSONS") ?: emptyList()).map { jsonRaw ->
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
        fallbackUrls = alignedUrls
        fallbackFormatHints = alignedFormats
        fallbackProviderNames = alignedNames
        fallbackProviderLanguages = alignedLangs
        fallbackHeaderBundles = alignedHeaders
        fallbackDrms = alignedDrms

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

        intent.getBundleExtra("EXTRA_HEADERS")?.let { bundle ->
            for (key in bundle.keySet()) {
                bundle.getString(key)?.let {
                    customHeaders[key] = it
                    primaryHeaders[key] = it
                }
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
            // Do NOT flood the network/Render with a full mirror rescan at t=0ms on manual selection or cached return!
            // Quiet backup discovery runs after STATE_READY if fewer than 3 backups exist, or immediately if playback fails.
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
        providerDiscoveryJob = lifecycleScope.launch {
            val selection = try {
                withContext(Dispatchers.IO) {
                    resolveBestAutoplayStream(lazyLiveRepository, target, preferredQuality)
                }
            } catch (_: Exception) {
                null
            }
            if (isFinishing || isDestroyed) return@launch
            if (selection == null) {
                uiProviderDiscovery = false
                showPlaybackError("No playable direct stream was found. Try another server.")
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
                    if (sub.url.isBlank()) return@mapIndexedNotNull null
                    val mime = when {
                        sub.url.contains(".srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
                        sub.url.contains(".ass", ignoreCase = true) || sub.url.contains(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
                        else -> MimeTypes.TEXT_VTT
                    }
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                        .setMimeType(mime)
                        .setLabel(sub.label.ifBlank { "Subtitle ${idx + 1}" })
                        .setLanguage(sub.language.ifBlank { "en" })
                        .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                        .build()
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
            // resolveBestAutoplayStream already selected and probed the fastest direct provider;
            // start playback immediately instead of blocking behind another multi-server probe pass.
            respectUserSelection = true
            uiProviderDiscovery = false
            refreshUiMirrorInfo()
            initPlayer()
            // Backup discovery runs quietly after STATE_READY only when fewer than 3 backup mirrors are available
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
        if (isLive) return
        val target = explicitTarget ?: buildCurrentDiscoveryTarget() ?: return
        liveMirrorDiscoveryJob?.cancel()
        val allowP2p = prefs.isAllowP2pEnabled()
        val isAnimeDiscoveryTarget = target.item.genreIds.contains(16) || target.item.originalLanguage.equals("ja", ignoreCase = true)
        liveMirrorDiscoveryJob = lifecycleScope.launch(Dispatchers.IO) {
            try {
                withTimeoutOrNull(16_000L) {
                    lazyLiveRepository.resolveStreamsProgressive(target).collect { batch ->
                        val candidates = batch.sources.filter { src ->
                            src.url.isNotBlank() &&
                                (allowP2p || (!src.isP2P && !src.url.contains("/api/torrent/stream", true) && !src.url.contains("infoHash=", true))) &&
                                AvoRepository.isAllowedStreamLanguage(src, isAnimeDiscoveryTarget, target.item.originalLanguage)
                        }
                        if (candidates.isEmpty() && batch.subtitles.isEmpty()) return@collect
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            mergeDiscoveredMirrors(candidates, batch.subtitles)
                        }
                    }
                }
            } catch (_: Exception) {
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
                if (sub.url.isBlank()) return@mapIndexedNotNull null
                val mime = when {
                    sub.url.contains(".srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
                    sub.url.contains(".ass", ignoreCase = true) || sub.url.contains(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
                    else -> MimeTypes.TEXT_VTT
                }
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                    .setMimeType(mime)
                    .setLabel(sub.label.ifBlank { "Subtitle ${idx + 1}" })
                    .setLanguage(sub.language.ifBlank { "en" })
                    .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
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
        val clean = input.trim()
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
            val drmCallback = HttpMediaDrmCallback(cleanUrl, ds)
            PlayerPlaybackNetworking.sanitizeOutboundHeaders(headers).forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    drmCallback.setKeyRequestProperty(k, v)
                }
            }
            val uuid = if (type.equals("widevine", ignoreCase = true)) C.WIDEVINE_UUID else C.CLEARKEY_UUID
            DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(uuid, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(true)
                .build(drmCallback)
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
        uiLiveLeague = ev.league
        uiLiveCategory = ev.category
        uiLiveStartMs = ev.startTimeMs
        uiLiveEndMs = ev.endTimeMs ?: 0L
        streamTitle = ev.title
        uiErrorMsg = null
        uiIsBuffering = true
        triedUrls.clear()

        fun applyFeeds(feeds: List<LiveChannel>) {
            val usable = feeds.filter { it.streamUrl.isNotBlank() }
            if (usable.isEmpty()) {
                showPlaybackError("No broadcast server available for ${ev.title}")
                return
            }
            val first = usable.first()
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

        val hasDirect = ev.channels.any { it.streamUrl.isNotBlank() && !it.streamUrl.startsWith("stremio-lazy://", true) }
        val chId = ev.channelId
        if (chId != null && chId.startsWith("event:", true)) {
            if (hasDirect) {
                applyFeeds(ev.channels)
                // Enrich any additional PlayFy providers directly from the user's IP without interrupting active playback
                lazyResolveJob = lifecycleScope.launch {
                    val resolved = withContext(Dispatchers.IO) {
                        runCatching { lazyLiveRepository.resolveLiveStreams(chId) }.getOrNull().orEmpty()
                    }
                    if (isFinishing || isDestroyed || uiLiveEventId != ev.id) return@launch
                    if (resolved.isNotEmpty()) {
                        mergeExtraLiveProviders(resolved)
                    }
                }
            } else {
                lazyResolveJob = lifecycleScope.launch {
                    val resolved = withContext(Dispatchers.IO) {
                        runCatching { lazyLiveRepository.resolveLiveStreams(chId) }.getOrNull().orEmpty()
                    }
                    if (isFinishing || isDestroyed || uiLiveEventId != ev.id) return@launch
                    val merged = (resolved + ev.channels).distinctBy { it.streamUrl.trim() }
                    if (merged.isNotEmpty()) {
                        applyFeeds(merged)
                    } else {
                        showPlaybackError("No live servers returned for ${ev.title} right now.")
                    }
                }
            }
        } else {
            applyFeeds(ev.channels)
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

        // Animated luminous liquid ambient glow behind frosted glass panels
        val ambientTransition = rememberInfiniteTransition(label = "liquidAmbient")
        val orbDriftA by ambientTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orbDriftA"
        )
        val orbDriftB by ambientTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 15_500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orbDriftB"
        )
        val livePulse by ambientTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_150, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "livePulse"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFF030712),
                        0.32f to Color(0xFF071226),
                        0.68f to Color(0xFF050B1A),
                        1f to Color(0xFF02050D)
                    )
                )
        ) {
            // Drifting liquid-glass caustic glow layer
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x4038BDF8), Color(0x180EA5E9), Color.Transparent),
                        center = Offset(w * (0.12f + 0.24f * orbDriftA), h * (0.28f + 0.08f * orbDriftB)),
                        radius = w * 0.68f
                    ),
                    radius = w * 0.68f,
                    center = Offset(w * (0.12f + 0.24f * orbDriftA), h * (0.28f + 0.08f * orbDriftB))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x336366F1), Color(0x144F46E5), Color.Transparent),
                        center = Offset(w * (0.88f - 0.18f * orbDriftB), h * (0.48f - 0.07f * orbDriftA)),
                        radius = w * 0.62f
                    ),
                    radius = w * 0.62f,
                    center = Offset(w * (0.88f - 0.18f * orbDriftB), h * (0.48f - 0.07f * orbDriftA))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x2B14B8A6), Color(0x0D0D9488), Color.Transparent),
                        center = Offset(w * (0.28f + 0.30f * orbDriftB), h * (0.82f - 0.06f * orbDriftA)),
                        radius = w * 0.58f
                    ),
                    radius = w * 0.58f,
                    center = Offset(w * (0.28f + 0.30f * orbDriftB), h * (0.82f - 0.06f * orbDriftA))
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // 1. 16:9 Top Live Video Viewport with liquid refractive bottom rim
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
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
                                .liquidGlassSurface(
                                    shape = CircleShape,
                                    tintTop = Color(0x52142642),
                                    tintBottom = Color(0x38081120),
                                    borderTop = Color(0x99BAE6FD),
                                    borderBottom = Color(0x2238BDF8),
                                    strokeWidth = 1.dp
                                )
                                .padding(10.dp)
                        ) {
                            Material3ExpressiveLoader(
                                size = 38.dp,
                                color = Color(0xFFBAE6FD),
                                containerColor = Color.Transparent
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiControlsVisible && uiErrorMsg == null,
                        enter = fadeIn(tween(170)),
                        exit = fadeOut(tween(170)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color(0xB3030712),
                                        0.34f to Color.Transparent,
                                        0.66f to Color.Transparent,
                                        1f to Color(0xC2030712)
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
                                GlassIconOrb(
                                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                    onClick = { finish() }
                                )
                                LivePulsingBadge()
                                Text(
                                    text = streamTitle,
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 1f), 4f)),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (!uiIsBuffering) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(54.dp)
                                        .liquidGlassSurface(
                                            shape = CircleShape,
                                            tintTop = Color(0x5A38BDF8),
                                            tintBottom = Color(0x420B182E),
                                            borderTop = Color(0xCCFFFFFF),
                                            borderBottom = Color(0x4438BDF8),
                                            strokeWidth = 1.15.dp
                                        )
                                        .clickable {
                                            val exo = player ?: return@clickable
                                            if (exo.isPlaying) exo.pause() else exo.play()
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
                                GlassIconOrb(
                                    icon = Icons.Rounded.AspectRatio,
                                    contentDescription = "Aspect Ratio",
                                    size = 36.dp,
                                    iconSize = 17.dp,
                                    onClick = {
                                        uiResizeIdx = (uiResizeIdx + 1) % resizeModes.size
                                        playerView.resizeMode = resizeModes[uiResizeIdx].first
                                    }
                                )
                                GlassIconOrb(
                                    icon = Icons.Rounded.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    size = 36.dp,
                                    iconSize = 20.dp,
                                    onClick = { setLiveFullscreenMode(true) }
                                )
                            }
                        }
                    }

                    // Liquid-glass in-frame error overlay
                    if (!uiErrorMsg.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(Color(0xE011192B), Color(0xEE040812))
                                    )
                                )
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                                modifier = Modifier
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(18.dp),
                                        tintTop = Color(0x382A1420),
                                        tintBottom = Color(0x380D1526),
                                        borderTop = Color(0x66FCA5A5),
                                        borderBottom = Color(0x22FFFFFF),
                                        strokeWidth = 0.9.dp
                                    )
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = Color(0xFFFCA5A5),
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = uiErrorMsg.orEmpty(),
                                    color = Color(0xFFFEE2E2),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassPillButton(
                                        label = "Retry Stream",
                                        icon = Icons.Rounded.Refresh,
                                        highlighted = true,
                                        onClick = {
                                            uiErrorMsg = null
                                            uiIsBuffering = true
                                            triedUrls.clear()
                                            switchToMirror(-1)
                                        }
                                    )
                                    if (serverOptions.size > 1) {
                                        val nextIdx = if (uiCurrentFallbackIdx + 1 in fallbackUrls.indices) uiCurrentFallbackIdx + 1 else -1
                                        GlassPillButton(
                                            label = "Next Server",
                                            icon = Icons.Rounded.Dns,
                                            highlighted = false,
                                            onClick = { switchToMirror(nextIdx) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Refractive glowing liquid hairline under the video viewport
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .background(
                                Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    0.22f to Color(0x8038BDF8),
                                    0.5f to Color(0xCCBAE6FD),
                                    0.78f to Color(0x806366F1),
                                    1f to Color.Transparent
                                )
                            )
                    )
                }

                // 2. Liquid-Glass PlayFy Server / Provider Buttons Row
                if (serverOptions.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(12.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF7DD3FC), Color(0xFF6366F1))
                                            )
                                        )
                                )
                                Text(
                                    text = "BROADCAST SERVERS",
                                    color = Color(0xFFB8CCE4),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.1.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .liquidGlassSurface(
                                        shape = CircleShape,
                                        tintTop = Color(0x2838BDF8),
                                        tintBottom = Color(0x140E1F38),
                                        borderTop = Color(0x667DD3FC),
                                        borderBottom = Color(0x22FFFFFF),
                                        strokeWidth = 0.75.dp
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = if (serverOptions.size == 1) "1 FEED" else "${serverOptions.size} FEEDS",
                                    color = Color(0xFFBAE6FD),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                            }
                        }

                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            itemsIndexed(serverOptions, key = { idx, s -> "${s.mirrorIndex}-${s.url}-$idx" }) { _, srv ->
                                val active = srv.isActive
                                val scale by animateFloatAsState(
                                    targetValue = if (active) 1.03f else 1f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "srvScale"
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .liquidGlassSurface(
                                            shape = RoundedCornerShape(14.dp),
                                            tintTop = if (active) Color(0x5238BDF8) else Color(0x241B2F4F),
                                            tintBottom = if (active) Color(0x3D1D4ED8) else Color(0x260A1529),
                                            borderTop = if (active) Color(0xE6BAE6FD) else Color(0x47FFFFFF),
                                            borderBottom = if (active) Color(0x7038BDF8) else Color(0x1438BDF8),
                                            strokeWidth = if (active) 1.2.dp else 0.85.dp
                                        )
                                        .clickable { switchToMirror(srv.mirrorIndex) }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        if (active) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.5.dp)
                                                    .alpha(livePulse)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF7DD3FC))
                                            )
                                        }
                                        Text(
                                            text = srv.title.uppercase(Locale.US),
                                            color = if (active) Color.White else Color(0xFFDCE8F8),
                                            fontSize = 13.sp,
                                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                                            letterSpacing = 0.45.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Liquid-Glass Active Match Versus & Timer Hero Card
                val isVersusMatch = uiLiveTeamA.isNotBlank() &&
                    uiLiveTeamB.isNotBlank() &&
                    !uiLiveTeamA.equals(uiLiveTeamB, ignoreCase = true)
                val isUpcomingMatch = uiLiveStartMs > nowTickMs + 1_000L
                val timerHeading = if (isUpcomingMatch) "Starts In" else "Match Started"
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .liquidGlassSurface(
                            shape = RoundedCornerShape(22.dp),
                            tintTop = Color(0x2E1E3A5F),
                            tintBottom = Color(0x2A091428),
                            borderTop = Color(0x66E0F2FE),
                            borderBottom = Color(0x1F38BDF8),
                            strokeWidth = 1.dp
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isVersusMatch) {
                        Row(
                            modifier = Modifier.weight(1.38f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            PlayFyTeamAvatar(flagUrl = uiLiveFlagA, label = uiLiveTeamA, size = 42.dp, glowRing = true)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .liquidGlassSurface(
                                        shape = CircleShape,
                                        tintTop = Color(0x3838BDF8),
                                        tintBottom = Color(0x240F213E),
                                        borderTop = Color(0x88BAE6FD),
                                        borderBottom = Color(0x22FFFFFF),
                                        strokeWidth = 0.8.dp
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "VS",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            PlayFyTeamAvatar(flagUrl = uiLiveFlagB, label = uiLiveTeamB, size = 42.dp, glowRing = true)
                        }
                    } else {
                        Row(
                            modifier = Modifier.weight(1.38f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlayFyTeamAvatar(flagUrl = uiLiveFlagA, label = streamTitle, size = 40.dp, glowRing = true)
                            Text(
                                text = streamTitle,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 10.dp)
                            .width(1.dp)
                            .height(38.dp)
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.5f to Color(0x887DD3FC),
                                    1f to Color.Transparent
                                )
                            )
                    )

                    Column(
                        modifier = Modifier.weight(0.95f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = timerHeading,
                            color = Color(0xFFDBEAFE),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .alpha(livePulse)
                                    .clip(CircleShape)
                                    .background(if (isUpcomingMatch) Color(0xFF38BDF8) else Color(0xFF34D399))
                            )
                            Text(
                                text = if (uiLiveStartMs > 0L) timerFormatted else "LIVE",
                                color = Color(0xFF7DD3FC),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                // 4. Liquid-Glass Announcement Ribbon
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .liquidGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            tintTop = Color(0x261E3A5F),
                            tintBottom = Color(0x20091427),
                            borderTop = Color(0x4D7DD3FC),
                            borderBottom = Color(0x14FFFFFF),
                            strokeWidth = 0.8.dp
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .liquidGlassSurface(
                                shape = CircleShape,
                                tintTop = Color(0x4438BDF8),
                                tintBottom = Color(0x1F0EA5E9),
                                borderTop = Color(0x88BAE6FD),
                                borderBottom = Color(0x22FFFFFF),
                                strokeWidth = 0.75.dp
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = null,
                            tint = Color(0xFFBAE6FD),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "Thank you for watching AVOPLAY Live TV",
                        color = Color(0xFFEBF4FF),
                        fontSize = 12.8.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 5. Scrollable Liquid-Glass Matches Feed Below Player
                if (navMatches.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(12.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF38BDF8), Color(0xFF14B8A6))
                                        )
                                    )
                            )
                            Text(
                                text = "LIVE & UPCOMING MATCHES",
                                color = Color(0xFFB8CCE4),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp
                            )
                        }
                        Text(
                            text = "${navMatches.size} events",
                            color = Color(0xFF7FA0C4),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(navMatches, key = { it.id }) { ev ->
                        val isCurrent = ev.id == uiLiveEventId
                        val isEvSingle = ev.teamA.isBlank() ||
                            ev.teamB.isBlank() ||
                            ev.teamA.equals(ev.teamB, ignoreCase = true)
                        val timeStr = remember(ev.startTimeMs) {
                            if (ev.startTimeMs > 0L) {
                                SimpleDateFormat("hh:mm a", Locale.US).format(Date(ev.startTimeMs)).lowercase(Locale.US)
                            } else {
                                "live"
                            }
                        }
                        val dateStr = remember(ev.startTimeMs) {
                            if (ev.startTimeMs > 0L) {
                                SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(ev.startTimeMs))
                            } else {
                                ""
                            }
                        }
                        val leagueHeader = listOf(ev.category.trim(), ev.league.trim())
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString(" | ")
                            .ifBlank { "Live Sports" }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(18.dp),
                                    tintTop = if (isCurrent) Color(0x3D38BDF8) else Color(0x211A2E4D),
                                    tintBottom = if (isCurrent) Color(0x331E3A8A) else Color(0x24081223),
                                    borderTop = if (isCurrent) Color(0xCCBAE6FD) else Color(0x3FFFFFFF),
                                    borderBottom = if (isCurrent) Color(0x5538BDF8) else Color(0x1238BDF8),
                                    strokeWidth = if (isCurrent) 1.2.dp else 0.85.dp
                                )
                                .clickable { switchToLiveEvent(ev) }
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                if (!ev.imageUrl.isNullOrBlank()) {
                                    PlayFyTeamAvatar(flagUrl = ev.imageUrl, label = ev.league, size = 20.dp)
                                }
                                Text(
                                    text = leagueHeader,
                                    color = Color(0xFFD6E4F7),
                                    fontSize = 11.8.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .liquidGlassSurface(
                                                shape = CircleShape,
                                                tintTop = Color(0x4D38BDF8),
                                                tintBottom = Color(0x2E0284C7),
                                                borderTop = Color(0xB3BAE6FD),
                                                borderBottom = Color(0x3338BDF8),
                                                strokeWidth = 0.7.dp
                                            )
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .alpha(livePulse)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF7DD3FC))
                                            )
                                            Text(
                                                text = "NOW",
                                                color = Color.White,
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.6.sp
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = timeStr,
                                    color = Color(0xFF7DD3FC),
                                    fontSize = 11.8.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                if (dateStr.isNotBlank()) {
                                    Text(
                                        text = dateStr,
                                        color = Color(0xFFB6C9E0),
                                        fontSize = 11.2.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }

                            if (isEvSingle) {
                                val singleTitle = ev.teamA.ifBlank { ev.title }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    PlayFyTeamAvatar(flagUrl = ev.teamAFlag ?: ev.imageUrl, label = singleTitle, size = 36.dp, glowRing = isCurrent)
                                    Text(
                                        text = singleTitle,
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 10.dp)
                                    )
                                    PlayFyTeamAvatar(flagUrl = ev.teamBFlag ?: ev.teamAFlag ?: ev.imageUrl, label = ev.teamB.ifBlank { singleTitle }, size = 36.dp, glowRing = isCurrent)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PlayFyTeamAvatar(flagUrl = ev.teamAFlag ?: ev.imageUrl, label = ev.teamA, size = 36.dp, glowRing = isCurrent)
                                    Text(
                                        text = ev.teamA,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .liquidGlassSurface(
                                                shape = CircleShape,
                                                tintTop = Color(0x28FFFFFF),
                                                tintBottom = Color(0x101E293B),
                                                borderTop = Color(0x55FFFFFF),
                                                borderBottom = Color(0x14FFFFFF),
                                                strokeWidth = 0.65.dp
                                            )
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = "VS",
                                            color = Color(0xFFE0F2FE),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.6.sp
                                        )
                                    }
                                    Text(
                                        text = ev.teamB,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f)
                                    )
                                    PlayFyTeamAvatar(flagUrl = ev.teamBFlag ?: ev.imageUrl, label = ev.teamB, size = 36.dp, glowRing = isCurrent)
                                }
                            }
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

    private fun Modifier.frostedGlass(
        shape: Shape,
        baseTint: Color = PlayerGlassColors.GlassBase,
        sheenTopAlpha: Float = 0.11f,
        borderAlpha: Float = 0.22f,
        highlighted: Boolean = false
    ): Modifier {
        val topRimAlpha = if (highlighted) maxOf(borderAlpha, 0.38f) else borderAlpha
        val bottomRimAlpha = if (highlighted) 0.12f else 0.05f
        val borderBrush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = topRimAlpha),
                Color.White.copy(alpha = bottomRimAlpha)
            )
        )
        return this
            .clip(shape)
            .background(baseTint)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (highlighted) sheenTopAlpha + 0.07f else sheenTopAlpha),
                        Color.Transparent
                    )
                )
            )
            .border(0.75.dp, borderBrush, shape)
    }

    @Composable
    private fun Material3PlayerOverlay() {
        val glassAccent = PlayerGlassColors.CrystalAccent
        if (uiPipMode) return

        // Auto-hide HUD after 4 seconds of active playback (never while user is scrubbing)
        LaunchedEffect(uiControlsVisible, uiIsPlaying, uiIsBuffering, uiActiveSheet, uiLocked, uiIsScrubbing) {
            if (uiControlsVisible && uiIsPlaying && !uiIsBuffering && !uiIsScrubbing && uiActiveSheet == null && !uiLocked && uiErrorMsg == null && !uiP2pVisible) {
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
                    detectTapGestures(
                        onTap = {
                            if (uiLocked) {
                                uiUnlockHintVisible = !uiUnlockHintVisible
                            } else {
                                uiControlsVisible = !uiControlsVisible
                            }
                        },
                        onDoubleTap = { offset ->
                            if (uiLocked) {
                                uiUnlockHintVisible = true
                                return@detectTapGestures
                            }
                            if (isLive) {
                                uiControlsVisible = !uiControlsVisible
                                return@detectTapGestures
                            }
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val isForward = offset.x >= width * 0.5f
                            performSeekDelta(isForward, stepSeconds)
                        }
                    )
                }
                .pointerInput(uiLocked) {
                    var dragAccum = 0f
                    var isLeftSide = true
                    var startVal = 0.5f
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            if (uiLocked) return@detectVerticalDragGestures
                            dragAccum = 0f
                            isLeftSide = startOffset.x < size.width * 0.5f
                            startVal = if (isLeftSide) {
                                val cur = window.attributes.screenBrightness
                                if (cur < 0f) 0.5f else cur.coerceIn(0.03f, 1f)
                            } else {
                                val am = getSystemService(AUDIO_SERVICE) as AudioManager
                                val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxV.toFloat()
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (uiLocked) return@detectVerticalDragGestures
                            change.consume()
                            dragAccum -= dragAmount
                            val h = size.height.toFloat().coerceAtLeast(400f)
                            val next = (startVal + (dragAccum / (h * 0.65f))).coerceIn(0f, 1f)
                            if (isLeftSide) {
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
                    )
                }
        ) {
            // Subtle top + bottom scrims when controls visible
            AnimatedVisibility(
                visible = uiControlsVisible && !uiLocked && !uiP2pVisible && uiErrorMsg == null,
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
            if ((uiProviderDiscovery || (uiIsBuffering && !uiP2pVisible)) && uiErrorMsg == null) {
                val animateLoader = remember { prefs.getPlayerLoadingAnimationEnabled() }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .frostedGlass(CircleShape, baseTint = PlayerGlassColors.GlassElevated, sheenTopAlpha = 0.12f, borderAlpha = 0.24f)
                        .padding(10.dp)
                ) {
                    if (animateLoader) {
                        Material3ExpressiveLoader(
                            size = 42.dp,
                            color = Color.White,
                            containerColor = Color.Transparent
                        )
                    } else {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(34.dp),
                            color = Color.White,
                            strokeWidth = 3.dp
                        )
                    }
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

            // Top & Bottom Icon-Only Smoked Glass Controls
            AnimatedVisibility(
                visible = uiControlsVisible && !uiLocked && !uiP2pVisible && uiErrorMsg == null && uiActiveSheet == null,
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
                                        if (uiIsEnded) {
                                            startPosMs = 0L
                                            lastKnownPlaybackPosMs = 0L
                                            activeSeekPendingMs = -1L
                                            exo.seekTo(0L)
                                            exo.playWhenReady = true
                                            uiIsEnded = false
                                        } else if (exo.isPlaying) {
                                            exo.pause()
                                        } else {
                                            exo.play()
                                        }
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
                            val duration = uiDurationMs.coerceAtLeast(0L)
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
                                Slider(
                                    value = sliderVal,
                                    enabled = canSeek,
                                    onValueChange = { f ->
                                        val dur = effectiveSeekDurationMs()
                                        if (dur > 0L) {
                                            uiIsScrubbing = true
                                            uiScrubTargetMs = (f * dur).toLong().coerceIn(0L, dur)
                                        }
                                    },
                                    onValueChangeFinished = {
                                        val dur = effectiveSeekDurationMs()
                                        val targetMs = if (uiScrubTargetMs >= 0L) uiScrubTargetMs else uiCurrentPosMs
                                        uiIsScrubbing = false
                                        uiScrubTargetMs = -1L
                                        if (dur > 0L) {
                                            performSeekToPositionMs(targetMs)
                                        }
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = Color.White,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatPlayerTime(uiDurationMs),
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

                        // Sleek centered row of icon-only smoked-glass action orbs (zero text labels)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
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

            // Skip Intro Smoked Glass Orb/Pill
            AnimatedVisibility(
                visible = uiShowSkipIntro && !uiLocked && !uiP2pVisible && uiErrorMsg == null && uiActiveSheet == null,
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
                            val skipSec = prefs.getSettingInt("intro_duration_sec", 85).coerceIn(15, 240)
                            val req = currentPlaybackPositionMs() + skipSec * 1_000L
                            val target = if (dur > 0L) req.coerceAtMost(dur) else req
                            performSeekToPositionMs(target)
                            skipIntroDismissed = true
                            uiShowSkipIntro = false
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text("Skip Intro", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // P2P Swarm Prebuffer Radar & Glass HUD
            if (uiP2pVisible) {
                val p2pAnim = rememberInfiniteTransition(label = "p2pAvoPrebuffer")
                val orbitAngle by p2pAnim.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "p2pOrbit"
                )
                val pulseScale by p2pAnim.animateFloat(
                    initialValue = 0.88f,
                    targetValue = 1.08f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "p2pPulse"
                )
                val shimmerOffset by p2pAnim.animateFloat(
                    initialValue = -0.35f,
                    targetValue = 1.35f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1600, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "p2pShimmer"
                )
                val animatedProgress by animateFloatAsState(
                    targetValue = uiP2pProgress.coerceIn(0.02f, 1f),
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                    label = "p2pProgressSmooth"
                )
                val pctDisplay = (animatedProgress * 100f).toInt().coerceIn(0, 100)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xD80A1220), Color(0xEC03050A))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth(0.88f)
                            .frostedGlass(
                                shape = RoundedCornerShape(28.dp),
                                baseTint = PlayerGlassColors.GlassDrawer,
                                sheenTopAlpha = 0.14f,
                                borderAlpha = 0.24f
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Badge label
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0x1E38BDF8))
                                    .border(1.dp, Color(0x4438BDF8), RoundedCornerShape(50))
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .graphicsLayer {
                                            scaleX = pulseScale
                                            scaleY = pulseScale
                                        }
                                        .clip(CircleShape)
                                        .background(glassAccent)
                                )
                                Text(
                                    text = "P2P FAST PREBUFFER",
                                    color = Color(0xFFE0F2FE),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                )
                            }

                            // Concentric radar sweep + glowing progress ring + live % readout
                            Box(
                                modifier = Modifier.size(116.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val strokePx = 7.dp.toPx()
                                    val thinStrokePx = 2.dp.toPx()
                                    val inset = strokePx / 2f + 6.dp.toPx()
                                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                                    val topLeft = Offset(inset, inset)
                                    val center = Offset(size.width / 2f, size.height / 2f)

                                    // Subtle breathing outer halo
                                    drawCircle(
                                        color = glassAccent.copy(alpha = 0.08f),
                                        radius = (size.minDimension / 2f) * pulseScale.coerceAtMost(1f)
                                    )
                                    // Background ring track
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.12f),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                    )
                                    // Rotating radar sweep arc
                                    rotate(degrees = orbitAngle, pivot = center) {
                                        drawArc(
                                            brush = Brush.sweepGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    glassAccent.copy(alpha = 0.18f),
                                                    glassAccent.copy(alpha = 0.85f),
                                                    Color.White.copy(alpha = 0.95f)
                                                )
                                            ),
                                            startAngle = 0f,
                                            sweepAngle = 115f,
                                            useCenter = false,
                                            topLeft = Offset(inset - 5.dp.toPx(), inset - 5.dp.toPx()),
                                            size = Size(arcSize.width + 10.dp.toPx(), arcSize.height + 10.dp.toPx()),
                                            style = Stroke(width = thinStrokePx, cap = StrokeCap.Round)
                                        )
                                    }
                                    // Actual buffer completion arc
                                    drawArc(
                                        brush = Brush.linearGradient(
                                            colors = listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color.White)
                                        ),
                                        startAngle = -90f,
                                        sweepAngle = (animatedProgress * 360f).coerceIn(10f, 360f),
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$pctDisplay%",
                                        color = Color.White,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = if (pctDisplay >= 95) "READY" else "BUFFER",
                                        color = glassAccent.copy(alpha = 0.9f),
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp
                                    )
                                }
                            }

                            Text(
                                text = uiP2pStatus,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )

                            // Glowing animated horizontal bar with shimmer highlight
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.14f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedProgress.coerceIn(0.04f, 1f))
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(Color(0xFF0EA5E9), glassAccent, Color.White)
                                            )
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                colorStops = arrayOf(
                                                    (shimmerOffset - 0.18f).coerceIn(0f, 1f) to Color.Transparent,
                                                    shimmerOffset.coerceIn(0f, 1f) to Color.White.copy(alpha = 0.42f),
                                                    (shimmerOffset + 0.18f).coerceIn(0f, 1f) to Color.Transparent
                                                )
                                            )
                                        )
                                )
                            }

                            val hideTorrentStats = remember { prefs.getSettingBoolean("p2p_hide_torrent_stats", false) }
                            if (!hideTorrentStats) {
                                // 4-tile live telemetry strip
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val tiles = listOf(
                                        "PEERS" to uiP2pPeers.toString(),
                                        "SEEDS" to uiP2pSeeders.toString(),
                                        "SPEED" to uiP2pSpeed,
                                        "CACHE" to uiP2pBufferMb.substringBefore(" / ")
                                    )
                                    tiles.forEach { (label, value) ->
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                                                .padding(vertical = 7.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = PlayerGlassColors.TextSecondary,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp
                                            )
                                            Text(
                                                text = value,
                                                color = Color.White,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlassPillButton(
                                    label = "Play Now",
                                    highlighted = true,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        prebufferCancelFlag?.set(true)
                                        uiP2pVisible = false
                                        val targetUrl = currentActiveUrl()
                                        if (targetUrl.isNotBlank()) startPlaybackUrl(targetUrl)
                                    }
                                )
                                if (currentFallbackIdx + 1 < fallbackUrls.size) {
                                    GlassPillButton(
                                        label = "Next Server",
                                        highlighted = false,
                                        modifier = Modifier.weight(1f),
                                        onClick = { advanceToNextFallbackOrError("Skipped server.") }
                                    )
                                }
                            }
                        }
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
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .frostedGlass(
                    shape = CircleShape,
                    baseTint = if (highlighted) PlayerGlassColors.GlassElevated else PlayerGlassColors.GlassBase,
                    sheenTopAlpha = 0.12f,
                    borderAlpha = 0.22f,
                    highlighted = highlighted
                )
                .clickable(onClick = onClick)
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
            "audio" -> "Audio"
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
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(options) { rowIdx, opt ->
                                GlassServerOptionRow(
                                    index = rowIdx,
                                    option = opt,
                                    isLiveMode = isLive,
                                    livePulse = liveServerPulse,
                                    onClick = {
                                        onDismiss()
                                        switchToMirror(opt.mirrorIndex)
                                    }
                                )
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

                    "subtitles" -> {
                        val tracks = extractTrackOptions(C.TRACK_TYPE_TEXT)
                        val isOff = player?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true ||
                            tracks.none { it.selected }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
        onClick: () -> Unit
    ) {
        val alphaAnim = remember { Animatable(0f) }
        val slideAnim = remember { Animatable(24f) }
        LaunchedEffect(Unit) {
            delay((index.coerceAtMost(8)) * 24L)
            launch { alphaAnim.animateTo(1f, tween(200, easing = FastOutSlowInEasing)) }
            launch { slideAnim.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) }
        }
        val isLazyMirror = option.url.startsWith("stremio-lazy://", ignoreCase = true)
        val fmtLabel = option.format.uppercase().ifBlank { if (isLazyMirror) "FAST RESOLVE" else "STREAM" }
        Box(
            modifier = Modifier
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
                        if (option.language.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0x2A3B82F6))
                                    .border(1.dp, Color(0x5560A5FA), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                            ) {
                                Text(
                                    text = option.language.uppercase(),
                                    color = Color(0xFF93C5FD),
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
            url.contains("/api/torrent/stream", true) || url.contains("infoHash=", true)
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
            url.contains("/api/torrent/stream", true) || url.contains("infoHash=", true)
        }
        val candidates = allMirrors.filter { normalizeQualityTierLabel("${it.second} ${it.third}") == tier }
        val activeMatch = candidates.firstOrNull { it.first == currentFallbackIdx }
        if (activeMatch != null && uiTranscodeQuality == null) {
            applyPreferredQualityCap(tier)
            showFailoverPill("Already playing $tier")
            return
        }
        val sameProviderMatch = candidates.firstOrNull {
            it.first != currentFallbackIdx && normalizeProviderFamilyKey(it.second) == currentFamily
        }
        if (sameProviderMatch != null) {
            switchToMirror(sameProviderMatch.first)
            return
        }

        // 3. Alternative provider with this quality (preserves exact position)
        val otherProviderMatch = candidates.firstOrNull { it.first != currentFallbackIdx }
        if (otherProviderMatch != null) {
            switchToMirror(otherProviderMatch.first)
            return
        }

        // 4. Optional cloud transcode only when backend mode is active
        if (!isLive && !prefs.isZeroBackendMode() && tier != "4K" &&
            !currentActiveUrl().startsWith("stremio-lazy://", true) &&
            !currentActiveUrl().contains("/api/torrent/stream", true)
        ) {
            switchToServerTranscodeQuality(tier)
            return
        }

        // 5. Fallback adaptive cap on current provider
        if (uiTranscodeQuality != null) {
            revertFromTranscodeQuality()
        } else {
            applyPreferredQualityCap(tier)
        }
        showFailoverPill("Quality capped to $tier")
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
            url.contains("/api/torrent/stream", true) || url.contains("infoHash=", true)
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
                ?: candidates.first()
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
        url.contains("/api/torrent/stream", true) -> "P2P"
        else -> ""
    }

    private fun formatPlayerTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    private fun enterPipSafe() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    builder.setAutoEnterEnabled(true)
                    builder.setSeamlessResizeEnabled(true)
                }
                enterPictureInPictureMode(builder.build())
            } catch (_: Exception) {
            }
        }
    }

    private fun buildProxyRemuxUrlWithSeek(rawUrl: String, seekSec: Long): String? {
        if (prefs.isZeroBackendMode()) return null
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

        if (cleanUrl.contains("/api/torrent/stream", true) ||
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

    private fun performServerRemuxSeek(targetPosMs: Long): Boolean {
        if (isLive) return false
        val dur = effectiveSeekDurationMs()
        val clamped = if (dur > 0L) targetPosMs.coerceIn(0L, dur) else targetPosMs.coerceAtLeast(0L)
        val seekSec = (clamped / 1000L).coerceAtLeast(0L)
        val seekUrl = buildProxyRemuxUrlWithSeek(currentActiveUrl(), seekSec) ?: return false

        remuxBaseOffsetMs = seekSec * 1000L
        startPosMs = clamped
        lastKnownPlaybackPosMs = clamped
        activeSeekPendingMs = clamped
        pendingInitialResumeMs = 0L
        lastSeekInvocationAtMs = System.currentTimeMillis()
        seekSettlingUntilMs = System.currentTimeMillis() + 2_500L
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
        seekSettlingUntilMs = System.currentTimeMillis() + 2_200L
        activeSeekPendingMs = targetPos
        lastKnownPlaybackPosMs = targetPos
        startPosMs = targetPos
        uiCurrentPosMs = targetPos
        uiIsEnded = false

        val isRemux = currentActiveUrl().contains("remux=1", true)
        val unseekablePrepared = exo.playbackState != Player.STATE_IDLE && !exo.isCurrentMediaItemSeekable
        if ((isRemux || unseekablePrepared) && performServerRemuxSeek(targetPos)) {
            return
        }

        exo.setSeekParameters(SeekParameters.EXACT)
        exo.seekTo(targetPos)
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

        val basePos = if (System.currentTimeMillis() < seekSettlingUntilMs && activeSeekPendingMs >= 0L) {
            activeSeekPendingMs
        } else {
            maxOf(currentPlaybackPositionMs(), uiCurrentPosMs)
        }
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
            engine.enqueueUrl(
                url = candidate.url,
                title = streamTitle.ifBlank { "AVOPLAY Media" },
                headers = candidate.headers,
                turboMode = turboMode,
                selectedVariantId = candidate.selectedVariantId,
                selectedVariantLabel = candidate.selectedVariantLabel,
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
        uiP2pVisible = false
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
        val targetUrl = if (currentFallbackIdx >= 0) fallbackUrls[currentFallbackIdx] else streamUrl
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

    private fun ensurePlayerInitialized(): ExoPlayer {
        player?.let { return it }

        val throughputListener = StreamingPlaybackCacheManager.createThroughputListener()
        val bandwidthMeter = StreamingPlaybackCacheManager.getBandwidthMeter(this)
        val liveAwareCallFactory = okhttp3.Call.Factory { req ->
            val client = if (isLive && useLiveHttp1ForCurrent) {
                PlayerPlaybackNetworking.liveHttp1Client
            } else {
                PlayerPlaybackNetworking.playbackHttpClient
            }
            client.newCall(req)
        }
        val okHttpFactory = OkHttpDataSource.Factory(liveAwareCallFactory)
            .setTransferListener(throughputListener)
            .setDefaultRequestProperties(PlayerPlaybackNetworking.sanitizeOutboundHeaders(customHeaders))
        okHttpSourceFactory = okHttpFactory

        val masqueradedFactory = MasqueradedMimeDataSource.Factory(okHttpFactory, isMasqueradingEnabled = true)
        val disguisedFactory = DisguisedHlsDataSource.Factory(masqueradedFactory)
        disguisedHlsFactory = disguisedFactory

        sharedExtractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )

        cachedDataSourceFactory = StreamingPlaybackCacheManager.createCacheDataSourceFactory(this, disguisedFactory)
        progressiveMomentFactory = StreamingPlaybackCacheManager.wrapProgressiveWithResumeMoments(this, disguisedFactory)

        val hwAccelEnabled = prefs.getSettingBoolean("hardware_accel", true)
        val decoderMode = prefs.getSettingString("player_decoder_mode", if (hwAccelEnabled) "AUTO" else "SOFTWARE").uppercase()
        val renderersFactory = DefaultRenderersFactory(this)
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

        val defaultFactory = DefaultMediaSourceFactory(cachedDataSourceFactory ?: disguisedFactory, sharedExtractorsFactory!!)
        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(defaultFactory)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setSeekBackIncrementMs(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) * 1_000L)
            .setSeekForwardIncrementMs(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60) * 1_000L)
            .build()

        player = exo
        playerView.player = exo
        uiHandler.removeCallbacks(telemetryTicker)
        uiHandler.post(telemetryTicker)

        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                uiIsPlaying = isPlaying
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (isLive) return
                val landedPos = remuxBaseOffsetMs + newPosition.positionMs.coerceAtLeast(0L)
                if (activeSeekPendingMs >= 4_000L && landedPos < 2_000L &&
                    (System.currentTimeMillis() - lastSeekInvocationAtMs) < 12_000L
                ) {
                    val target = activeSeekPendingMs
                    if (!currentActiveUrl().contains("remux=1", true) && performServerRemuxSeek(target)) {
                        return
                    }
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> {
                        uiIsEnded = false
                        uiHandler.removeCallbacks(bufferingTimeout)
                        lastBufferedSnapshotMs = exo.bufferedPosition.coerceAtLeast(0L)
                        bufferingExtensionCount = 0
                        val hasBackup = !proxyRelayAttempted || currentFallbackIdx + 1 < fallbackUrls.size
                        val activeNow = currentActiveUrl()
                        val isProxyOrRemux = activeNow.contains("/api/stream-proxy", true) || activeNow.contains("remux=1", true)
                        val isCloudTranscode = uiTranscodeQuality != null || activeNow.contains("quality=", true)
                        val isSeekingOrResuming = !isLive && (pendingInitialResumeMs >= 4_000L || activeSeekPendingMs >= 4_000L)
                        val stallTimeoutMs = when {
                            isLive && isProxyOrRemux -> 14_000L
                            isLive -> 8_500L
                            isCloudTranscode -> 26_000L
                            !isLive && hasPlayedCurrentServer -> 22_000L
                            isSeekingOrResuming -> 18_000L
                            hasBackup && isProxyOrRemux -> 20_000L
                            hasBackup -> 18_000L
                            else -> 22_000L
                        }
                        uiHandler.postDelayed(bufferingTimeout, stallTimeoutMs)
                        if (!uiP2pVisible) {
                            uiIsBuffering = true
                        }
                        uiErrorMsg = null
                    }
                    Player.STATE_READY -> {
                        uiIsEnded = false
                        val rawExoDur = exo.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                        if (!isLive &&
                            MediaType.from(mediaTypeRaw) == MediaType.MOVIE &&
                            remuxBaseOffsetMs == 0L &&
                            uiTranscodeQuality == null &&
                            exo.isCurrentMediaItemSeekable &&
                            rawExoDur in 8_000L..480_000L &&
                            currentFallbackIdx + 1 < fallbackUrls.size
                        ) {
                            uiHandler.removeCallbacks(bufferingTimeout)
                            recordServerResult(currentActiveUrl(), false)
                            advanceToNextFallbackOrError("Skipped short trailer clip (${rawExoDur / 1000L}s)")
                            return
                        }
                        if (rawExoDur > 0L) {
                            knownStreamDurationMs = rawExoDur
                            uiDurationMs = rawExoDur
                        } else if (uiDurationMs <= 0L && knownStreamDurationMs > 0L) {
                            uiDurationMs = knownStreamDurationMs
                        }
                        val actualPos = currentPlaybackPositionMs()
                        val expectedResume = pendingInitialResumeMs
                        if (expectedResume >= 1_000L) {
                            pendingInitialResumeMs = 0L
                            if (!isLive && abs(actualPos - expectedResume) > 2_500L) {
                                if (!exo.isCurrentMediaItemSeekable) {
                                    if (performServerRemuxSeek(expectedResume)) return
                                } else {
                                    activeSeekPendingMs = expectedResume
                                    lastSeekInvocationAtMs = System.currentTimeMillis()
                                    seekSettlingUntilMs = System.currentTimeMillis() + 2_500L
                                    exo.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                                    exo.seekTo(expectedResume)
                                }
                            } else {
                                explicitSwitchResumePosMs = -1L
                            }
                        }
                        val pendingSeek = activeSeekPendingMs
                        if (pendingSeek >= 1_000L && actualPos < 2_000L && !isLive && !exo.isCurrentMediaItemSeekable) {
                            if (performServerRemuxSeek(pendingSeek)) return
                        }
                        if (pendingSeek < 0L || abs(actualPos - pendingSeek) <= 4_500L) {
                            activeSeekPendingMs = -1L
                            explicitSwitchResumePosMs = -1L
                        }
                        hasPlayedCurrentServer = true
                        inPlaceReconnectCount = 0
                        bufferingExtensionCount = 0
                        uiHandler.removeCallbacks(bufferingTimeout)
                        recordServerResult(currentActiveUrl(), true, System.currentTimeMillis() - activeServerStartedAt)
                        uiIsBuffering = false
                        uiP2pVisible = false
                        uiErrorMsg = null
                        applySubtitleStyle()
                        captureWorkingProviderAndMoment(posOverrideMs = actualPos, triggerMomentDownload = true)
                        if (!fallbacksWarmedUp) {
                            fallbacksWarmedUp = true
                            warmUpFallbackCandidates()
                        }
                        if (!isLive && mediaId > 0 && !skipBgDiscovery && fallbackUrls.size < 3 && liveMirrorDiscoveryJob?.isActive != true) {
                            startBackgroundMirrorDiscovery()
                        }
                        uiHandler.removeCallbacks(progressTicker)
                        uiHandler.postDelayed(progressTicker, 15_000L)
                    }
                    Player.STATE_ENDED -> {
                        uiIsBuffering = false
                        uiIsEnded = true
                        saveCurrentProgress()
                    }
                    Player.STATE_IDLE -> {}
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                refreshActiveVideoQualityMetrics(videoSize)
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshActiveVideoQualityMetrics()
            }

            override fun onPlayerError(error: PlaybackException) {
                uiHandler.removeCallbacks(bufferingTimeout)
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
        fallbackUrls.take(3).forEachIndexed { idx, rawFallbackUrl ->
            if (rawFallbackUrl.startsWith("stremio-lazy://", ignoreCase = true)) {
                preResolveLazyMirrorInBackground(idx)
                return@forEachIndexed
            }
            val hdrs = mutableMapOf<String, String>()
            fallbackHeaderBundles.getOrNull(idx)?.let { b ->
                b.keySet().forEach { k -> b.getString(k)?.let { hdrs[k] = it } }
            }
            StreamingPlaybackCacheManager.prebufferHeadAsync(rawFallbackUrl, hdrs)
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
            newBundles.add(fallbackHeaderBundles.getOrNull(i) ?: Bundle())
            newDrms.add(fallbackDrms.getOrNull(i))
        }

        var insertedCount = 0
        var firstHdrs: Map<String, String> = emptyMap()
        var firstUrl = ""

        fun appendCandidate(url: String, hdrs: Map<String, String>, fmt: String, drmCfg: LiveDrmConfig?, tag: String) {
            val clean = url.trim()
            if (clean.isBlank() || clean.startsWith("stremio-lazy://", true) || !seen.add(clean)) return
            newUrls.add(clean)
            newFormats.add(fmt)
            newNames.add(tag)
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
                }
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
                appendCandidate(fUrl, fHdrs, fFmt, fDrm, fTag)
            }
        }

        for (i in (targetIdx + 1) until fallbackUrls.size) {
            newUrls.add(fallbackUrls[i])
            newFormats.add(fallbackFormatHints.getOrNull(i).orEmpty())
            newNames.add(fallbackProviderNames.getOrNull(i).orEmpty())
            newBundles.add(fallbackHeaderBundles.getOrNull(i) ?: Bundle())
            newDrms.add(fallbackDrms.getOrNull(i))
        }

        if (insertedCount == 0) return false
        fallbackUrls = newUrls
        fallbackFormatHints = newFormats
        fallbackProviderNames = newNames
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
                val first = resolved.first()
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
                resetPerServerRecoveryFlags()
                refreshUiMirrorInfo()
                beginLoadUrl(first.streamUrl)
            }
        }
    }

    private fun handleRecoverableOrFailoverError(error: PlaybackException) {
        if (uiTranscodeQuality != null || currentActiveUrl().contains("quality=", true)) {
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
                    causeSummary.contains("Ssa", true)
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
        val isHardDeadHttp = httpCode in listOf(404, 410, 451) ||
            Regex("(?:response\\s*code|http)\\s*:?\\s*(?:404|410|451)\\b", RegexOption.IGNORE_CASE).containsMatchIn(causeSummary)
        val hasBackupMirror = currentFallbackIdx + 1 < fallbackUrls.size && prefs.getSettingBoolean("smart_failover", true)
        val isFormatError = cause is UnrecognizedInputFormatException ||
            causeSummary.contains("None of the available extractors", true) ||
            causeSummary.contains("ParserException", true) ||
            causeSummary.contains("EXTM3U", true) ||
            causeSummary.contains("does not start with", true)

        val isTransientIoOrHttp2 = error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
            causeSummary.contains("StreamResetException", true) ||
            causeSummary.contains("ProtocolException", true) ||
            causeSummary.contains("HttpDataSourceException", true) ||
            causeSummary.contains("SocketTimeoutException", true) ||
            causeSummary.contains("SSLException", true) ||
            causeSummary.contains("EOFException", true)

        if (isLive && !isHardDeadHttp && !http1Retried && isTransientIoOrHttp2) {
            http1Retried = true
            useLiveHttp1ForCurrent = true
            val cur = currentActiveUrl()
            triedUrls.remove(cur)
            startPlaybackUrl(cur)
            return
        }

        if (!isHardDeadHttp && !mimeSniffRetried && (isFormatError || (isLive && isTransientIoOrHttp2))) {
            mimeSniffRetried = true
            sniffMimeAndRetryCurrentServer(error)
            return
        }

        val isHttpBlocked = httpCode in listOf(401, 403, 452, 475)
        // If this provider was already playing smoothly mid-movie and hit a transient drop, retry IN-PLACE first
        if (!isLive && !isHardDeadHttp && !isHttpBlocked && hasPlayedCurrentServer && inPlaceReconnectCount < 2) {
            inPlaceReconnectCount++
            startPlaybackUrl(currentActiveUrl())
            return
        }

        val shouldRemuxViaRelay = isFormatError && mimeSniffRetried && activeDrmConfig() == null && !isLive && !hasBackupMirror
        val allowRelayBeforeFallback = (isHttpBlocked && (!hasBackupMirror || isLive)) || !hasBackupMirror || (isLive && isTransientIoOrHttp2)
        if (!isHardDeadHttp && !proxyRelayAttempted && allowRelayBeforeFallback && !(hasBackupMirror && isFormatError && !isLive) && tryProxyRelayForCurrentServer(
                reason = httpCode?.let { "HTTP $it" } ?: error.errorCodeName,
                forceRemux = shouldRemuxViaRelay
            )
        ) {
            return
        }

        recordServerResult(currentActiveUrl(), false)
        if (currentFallbackIdx < 0 && capturedFromCacheMode && isHardDeadHttp) {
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
                401 -> "Unauthorized (token expired)"
                403 -> "Forbidden (blocked by server)"
                404 -> "Stream not found"
                410 -> "Stream expired / removed"
                429 -> "Rate limited"
                451 -> "Geo-blocked / unavailable"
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

                val probeClient = if (isLive && useLiveHttp1ForCurrent) {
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
                probeClient.newCall(firstReq).execute().use { res ->
                    if (res.isSuccessful || res.code == 206) {
                        probeOutcome = readSample(res)
                    } else if (!isLive && res.code in listOf(405, 416, 501)) {
                        val plainReq = Request.Builder().url(cleanUrl).get().apply {
                            safeHeaders.forEach { (k, v) -> header(k, v) }
                        }.build()
                        probeClient.newCall(plainReq).execute().use { res2 ->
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
                    val isHtmlOrJson = (headStr.startsWith("<!doctype", true) ||
                        headStr.startsWith("<html", true) ||
                        headStr.startsWith("<head", true) ||
                        headStr.startsWith("{\"error\"", true) ||
                        ct.contains("application/json")) &&
                        !headStr.contains("#EXTM3U", true) &&
                        !headStr.contains("<MPD", true)
                    if (isHtmlOrJson) {
                        isDeadHtmlOrJson = true
                    } else {
                        detectedMime = when {
                            headStr.startsWith("#EXTM3U", true) || headStr.contains("#EXTM3U", true) || ct.contains("mpegurl", true) ->
                                MimeTypes.APPLICATION_M3U8
                            headStr.contains("<MPD", true) || ct.contains("dash+xml", true) ->
                                MimeTypes.APPLICATION_MPD
                            bytes.size >= 8 && String(bytes, 4, 4, Charsets.US_ASCII) in setOf("ftyp", "styp", "moof", "moov") ->
                                MimeTypes.VIDEO_MP4
                            bytes.size >= 4 && bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() && bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte() ->
                                MimeTypes.VIDEO_MATROSKA
                            ct.startsWith("video/mp4") -> MimeTypes.VIDEO_MP4
                            ct.startsWith("video/webm") -> MimeTypes.VIDEO_WEBM
                            ct.contains("matroska") -> MimeTypes.VIDEO_MATROSKA
                            bytes.isNotEmpty() && bytes[0] == 0x47.toByte() -> MimeTypes.VIDEO_MP2T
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
        if (cleanUrl.contains("/api/torrent/stream", true) ||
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
        uiP2pVisible = false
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
        if (candidates.size <= 1) {
            beginLoadUrl(streamUrl)
            return
        }
        uiIsBuffering = true
        val probeTargets = candidates.take(10)
        val probeTail = candidates.drop(10)
        val fastProbeClient = PlayerPlaybackNetworking.probeHttpClient.newBuilder()
            .connectTimeout(1_000, TimeUnit.MILLISECONDS)
            .readTimeout(1_000, TimeUnit.MILLISECONDS)
            .callTimeout(1_300, TimeUnit.MILLISECONDS)
            .build()
        lifecycleScope.launch(Dispatchers.IO) {
            val results = java.util.concurrent.ConcurrentHashMap<Int, Triple<Pair<String, Bundle>, Long, Boolean>>()
            val deadUrls = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
            val latch = java.util.concurrent.CountDownLatch(probeTargets.size)
            val firstWinnerLatch = java.util.concurrent.CountDownLatch(1)
            val winnerFound = AtomicBoolean(false)
            probeTargets.forEachIndexed { originalIndex, candidate ->
                streamProbeExecutor.execute {
                    try {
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
                                val requestBuilder = Request.Builder().url(cleanUrl).get()
                                if (!cleanUrl.contains(".m3u8", true)) {
                                    requestBuilder.header("Range", "bytes=0-4095")
                                }
                                safeHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }
                                fastProbeClient.newCall(requestBuilder.build()).execute().use { response ->
                                    if (response.isSuccessful || response.code == 206) {
                                        val ct = response.header("Content-Type").orEmpty().lowercase()
                                        val peekStr = try {
                                            val stream = response.body?.byteStream()
                                            val buf = ByteArray(4096)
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
                                        val isBadBody = !isPlaylistOrMpd && (
                                            ct.contains("text/html") ||
                                                ct.contains("application/json") ||
                                                peekStr.startsWith("<!doctype", true) ||
                                                peekStr.startsWith("<html", true) ||
                                                peekStr.startsWith("{\"error\"", true)
                                            ) || (peekStr.contains("/test/segment_", true) && peekStr.contains("#EXT-X-PLAYLIST-TYPE:VOD", true))
                                        reachable = !isBadBody
                                        if (isBadBody) deadUrls.add(rawCandidateUrl)
                                    } else if (response.code in listOf(401, 403, 404, 410, 429, 451, 405, 416, 501)) {
                                        val errCt = response.header("Content-Type").orEmpty().lowercase()
                                        val softOk = !errCt.contains("text/html") && response.code in listOf(405, 416, 501)
                                        reachable = softOk
                                        if (!softOk && response.code in listOf(401, 403, 404, 410, 451)) {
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
                        val p2pPenalty = if (isP2P) 100_000L else 0L
                        val score = if (reachable) latencyMs + p2pPenalty + historyPenalty + originalIndex * 5L else 30_000L + p2pPenalty + historyPenalty + originalIndex * 5L
                        results[originalIndex] = Triple(candidate, score, reachable)
                        if (reachable && !isP2P && winnerFound.compareAndSet(false, true)) {
                            firstWinnerLatch.countDown()
                        }
                    } finally {
                        latch.countDown()
                    }
                }
            }
            try {
                // Exit early as soon as ANY direct mirror responds reachable (plus brief 180ms grace to pick an even faster CDN)
                val gotWinner = firstWinnerLatch.await(1_350, TimeUnit.MILLISECONDS)
                if (gotWinner) {
                    latch.await(180, TimeUnit.MILLISECONDS)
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
                if (ordered.isNotEmpty()) {
                    streamUrl = ordered.first().first
                    streamFormatHint = formatsByUrl[streamUrl].orEmpty()
                    primaryFormatHint = streamFormatHint
                    primaryProviderName = namesByUrl[streamUrl].orEmpty()
                    primaryDrm = drmByUrl[streamUrl]
                    customHeaders.clear()
                    primaryHeaders.clear()
                    ordered.first().second.keySet().forEach { key ->
                        ordered.first().second.getString(key)?.let {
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
        if (url.startsWith("stremio-lazy://", ignoreCase = true)) {
            resolveLazyMirrorAndPlay(url)
        } else if (url.contains("/api/torrent/stream", ignoreCase = true) || url.contains("infoHash=", ignoreCase = true)) {
            startP2PPrebufferAndPlay(url)
        } else {
            uiP2pVisible = false
            startPlaybackUrl(url)
        }
    }

    private fun startPlaybackUrl(rawUrl: String) {
        val exo = player ?: return
        uiIsBuffering = true
        uiErrorMsg = null
        triedUrls.add(rawUrl)
        refreshUiMirrorInfo()

        val (parsedCleanUrl, mergedHeaders) = PlayerPlaybackNetworking.parseUrlAndInlineHeaders(rawUrl, customHeaders)
        triedUrls.add(parsedCleanUrl)
        val safeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
        val preservedPos = capturePreservedPositionMs()

        var effectiveUrl = parsedCleanUrl
        val safeStartPos: Long
        if (!isLive && effectiveUrl.contains("remux=1", true)) {
            val parsedRemux = runCatching { Uri.parse(effectiveUrl) }.getOrNull()
            val urlSeekSec = if (parsedRemux != null && parsedRemux.isHierarchical) {
                runCatching { parsedRemux.getQueryParameter("ss")?.toLongOrNull() ?: 0L }.getOrDefault(0L)
            } else 0L
            if (urlSeekSec > 0L) {
                remuxBaseOffsetMs = urlSeekSec * 1000L
            } else if (preservedPos >= 1_500L) {
                val targetSec = preservedPos / 1000L
                val updated = buildProxyRemuxUrlWithSeek(effectiveUrl, targetSec)
                if (updated != null) {
                    effectiveUrl = updated
                    activePlaybackUrlOverride = updated
                    remuxBaseOffsetMs = targetSec * 1000L
                }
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
            val defaultSafeHeaders = PlayerPlaybackNetworking.sanitizeOutboundHeaders(safeHeaders)
            okHttpSourceFactory?.setDefaultRequestProperties(defaultSafeHeaders)
            disguisedHlsFactory?.updateActiveSource(effectiveUrl, safeHeaders, clearKeyKids)
            activeServerStartedAt = System.currentTimeMillis()

            val mediaItem = buildMediaItem(effectiveUrl, forcedMimeOverride)
            val isRemuxOrP2P = effectiveUrl.contains("remux=1", true) || effectiveUrl.contains("/api/torrent/stream", true)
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
            // Progressive VOD files (.mkv/.mp4/pixeldrain) use lock-free Resume Moment slice cache while live/remux/P2P go direct
            val useDirectNetworkOnly = isLive || isRemuxOrP2P
            val dsFactory: DataSource.Factory? = when {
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

            val mediaSource = sourceFactory?.createMediaSource(mediaItem)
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
            exo.prepare()
            exo.playWhenReady = true
        } catch (t: Throwable) {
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

    private fun startP2PPrebufferAndPlay(torrentStreamUrl: String) {
        val uri = Uri.parse(torrentStreamUrl)
        val rawQuery = uri.encodedQuery.orEmpty()
        val authorityBase = "${uri.scheme ?: "https"}://${uri.authority ?: return}"
        val prepareUrl = "$authorityBase/api/torrent/prepare?$rawQuery"
        val statusUrl = "$authorityBase/api/torrent/status?$rawQuery"

        val cancelled = AtomicBoolean(false)
        prebufferCancelFlag = cancelled

        uiIsBuffering = false
        uiErrorMsg = null
        uiP2pVisible = true
        uiP2pProgress = 0.04f
        uiP2pPeers = 0
        uiP2pSeeders = 0
        uiP2pSpeed = "0 KB/s"
        uiP2pBufferMb = "0.0 / 4.0 MB"
        uiP2pStatus = "Connecting to BitTorrent swarm & peers..."
        uiP2pStats = "Discovering DHT & tracker peers..."

        // Trigger /api/torrent/prepare asynchronously so the status poll loop immediately surfaces live peer discovery & swarm speed
        val prepareCompleted = AtomicBoolean(false)
        val prepareError = AtomicBoolean(false)
        prebufferExecutor.execute {
            try {
                val emptyBody = "{}".toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder().url(prepareUrl).post(emptyBody).build()
                PlayerPlaybackNetworking.probeHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful && res.code in 400..499) {
                        prepareError.set(true)
                    }
                }
            } catch (_: Exception) {
            } finally {
                prepareCompleted.set(true)
            }
        }

        prebufferExecutor.execute {
            val startedAt = System.currentTimeMillis()
            while (!cancelled.get() && !isDestroyed && !isFinishing) {
                val elapsed = System.currentTimeMillis() - startedAt
                var readyToPlay = false
                var peers = 0
                var seeders = 0
                var speedKbps = 0L
                var prebufferedMb = 0.0
                var targetMb = 4.0
                var displayBytes = 0L
                var minReady = 256L * 1024L
                var pct = 4
                var headReady = false
                var tailReady = true
                var metadataReady = false

                try {
                    val statusReq = Request.Builder().url(statusUrl).get().build()
                    PlayerPlaybackNetworking.probeHttpClient.newCall(statusReq).execute().use { res ->
                        if (res.isSuccessful) {
                            val bodyStr = res.body?.string()
                            if (!bodyStr.isNullOrBlank()) {
                                val j = JSONObject(bodyStr)
                                metadataReady = j.optBoolean("ready", false)
                                headReady = j.optBoolean("headReady", false)
                                tailReady = j.optBoolean("tailReady", true)
                                readyToPlay = j.optBoolean("readyToPlay", false)
                                peers = j.optInt("peers", 0)
                                seeders = j.optInt("seeders", 0)
                                speedKbps = j.optLong("speedKbps", 0L)
                                val bytes = j.optLong("prebufferedBytes", 0L)
                                val contiguous = j.optLong("contiguousBufferedBytes", bytes)
                                displayBytes = maxOf(bytes, contiguous)
                                val targetBytes = j.optLong("targetBytes", 4L * 1024L * 1024L).coerceAtLeast(1L)
                                minReady = j.optLong("minReadyBytes", 256L * 1024L).coerceAtLeast(128L * 1024L)
                                prebufferedMb = displayBytes / (1024.0 * 1024.0)
                                targetMb = targetBytes / (1024.0 * 1024.0)
                                pct = j.optInt("launchProgressPct", ((displayBytes * 100) / minReady).toInt()).coerceIn(4, 100)
                                if (metadataReady && headReady && tailReady && displayBytes >= minReady) {
                                    readyToPlay = true
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }

                runOnUiThread {
                    if (!cancelled.get() && !isDestroyed) {
                        val smoothProgress = (pct / 100f).coerceIn(0.04f, 1f)
                        uiP2pProgress = maxOf(uiP2pProgress, smoothProgress)
                        uiP2pPeers = peers
                        uiP2pSeeders = seeders
                        val speedLabel = if (speedKbps >= 1024L) {
                            String.format(Locale.US, "%.1f MB/s", speedKbps / 1024.0)
                        } else {
                            "$speedKbps KB/s"
                        }
                        uiP2pSpeed = speedLabel
                        uiP2pBufferMb = String.format(Locale.US, "%.2f / %.1f MB", prebufferedMb, targetMb)
                        uiP2pStatus = when {
                            readyToPlay -> "Buffer locked! Launching playback..."
                            headReady && !tailReady -> "Fetching MP4 index (moov)..."
                            metadataReady && prebufferedMb > 0.01 -> "Prebuffering sequential chunks ($pct%)..."
                            peers > 0 -> "Connected to $peers peers · fetching header..."
                            else -> "Discovering BitTorrent peers & trackers..."
                        }
                        uiP2pStats = String.format(
                            Locale.US,
                            "Peers: %d · Seeds: %d · %s · %.2f / %.1f MB",
                            peers,
                            seeders,
                            speedLabel,
                            prebufferedMb,
                            targetMb
                        )
                    }
                }

                val isP2pReady = readyToPlay ||
                    (metadataReady && headReady && (displayBytes >= minReady || (elapsed >= 1_500L && displayBytes >= 256 * 1024L))) ||
                    (elapsed >= 18_000L && displayBytes >= 64 * 1024L)

                if (isP2pReady) {
                    if (!cancelled.get() && !isDestroyed && !isFinishing) {
                        cancelled.set(true)
                        runOnUiThread {
                            uiP2pVisible = false
                            startPlaybackUrl(torrentStreamUrl)
                        }
                    }
                    break
                }
                if (prepareCompleted.get() && prepareError.get() && currentFallbackIdx + 1 < fallbackUrls.size) {
                    cancelled.set(true)
                    runOnUiThread {
                        advanceToNextFallbackOrError("No matching video episode found inside torrent.")
                    }
                    break
                }
                if (elapsed >= 32_000L && !readyToPlay && prebufferedMb <= 0.05) {
                    if (!cancelled.get() && !isDestroyed && !isFinishing) {
                        cancelled.set(true)
                        runOnUiThread {
                            advanceToNextFallbackOrError("P2P swarm did not deliver playable video data in time.")
                        }
                    }
                    break
                }

                if (elapsed >= 14_000L && peers == 0 && speedKbps == 0L && prebufferedMb <= 0.01 && currentFallbackIdx + 1 < fallbackUrls.size) {
                    cancelled.set(true)
                    runOnUiThread {
                        advanceToNextFallbackOrError("No P2P swarm peers available.")
                    }
                    break
                }

                try {
                    Thread.sleep(if (elapsed < 3_000L) 80L else 180L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun advanceToNextFallbackOrError(errorMsg: String) {
        prebufferCancelFlag?.set(true)
        uiP2pVisible = false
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
        val untriedDirect = untriedIndices.filter { i ->
            val u = fallbackUrls[i]
            !u.startsWith("stremio-lazy://", ignoreCase = true) &&
                !u.contains("/api/torrent/stream", true) &&
                !u.contains("infoHash=", true) &&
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
            val nextUrl = fallbackUrls[targetIdx]
            val nextLabel = fallbackProviderNames.getOrNull(targetIdx).orEmpty()
                .ifBlank { "Server ${targetIdx + 2}/${fallbackUrls.size + 1}" }
            uiErrorMsg = null
            uiIsBuffering = true
            showFailoverPill("Switching to $nextLabel")
            if (targetIdx + 1 < fallbackUrls.size) {
                val upcomingUrl = fallbackUrls[targetIdx + 1]
                if (upcomingUrl.startsWith("stremio-lazy://", ignoreCase = true)) {
                    preResolveLazyMirrorInBackground(targetIdx + 1)
                } else {
                    val upcomingHdrs = mutableMapOf<String, String>()
                    fallbackHeaderBundles.getOrNull(targetIdx + 1)?.let { b ->
                        b.keySet().forEach { k -> b.getString(k)?.let { upcomingHdrs[k] = it } }
                    }
                    StreamingPlaybackCacheManager.prebufferHeadAsync(upcomingUrl, upcomingHdrs)
                }
            }
            beginLoadUrl(nextUrl)
        }
        if (nextIdx < fallbackUrls.size) {
            // Parallel-probe up to 6 untried direct mirrors so dead ones are skipped in bulk (<1s) instead of tried one by one
            if (!isLive && untriedDirect.size >= 2) {
                val batch = untriedDirect.take(8)
                uiErrorMsg = null
                uiIsBuffering = true
                showFailoverPill("Connecting to fastest live server...")
                val failoverClient = PlayerPlaybackNetworking.probeHttpClient.newBuilder()
                    .connectTimeout(2_500, TimeUnit.MILLISECONDS)
                    .readTimeout(2_500, TimeUnit.MILLISECONDS)
                    .callTimeout(3_500, TimeUnit.MILLISECONDS)
                    .build()
                lifecycleScope.launch(Dispatchers.IO) {
                    val reachableLatencies = java.util.concurrent.ConcurrentHashMap<Int, Long>()
                    val deadFound = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
                    val allDone = java.util.concurrent.CountDownLatch(batch.size)
                    val firstOk = java.util.concurrent.CountDownLatch(1)
                    batch.forEach { idx ->
                        streamProbeExecutor.execute {
                            try {
                                val rawUrl = fallbackUrls.getOrNull(idx) ?: return@execute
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
                                        val isBad = !head.startsWith("#EXTM3U", true) && !head.contains("<MPD", true) && (
                                            ct.contains("text/html") || ct.contains("application/json") ||
                                                head.startsWith("<!doctype", true) || head.startsWith("<html", true) ||
                                                head.startsWith("{\"error\"", true)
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
                        val gotFirst = firstOk.await(3_500, TimeUnit.MILLISECONDS)
                        if (gotFirst) {
                            // Brief grace window to pick the genuinely fastest reachable server among concurrent probes
                            allDone.await(250, TimeUnit.MILLISECONDS)
                        } else {
                            allDone.await(300, TimeUnit.MILLISECONDS)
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
                                showPlaybackError("$errorMsg\nAll ${fallbackUrls.size + 1} available servers were tried.")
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
                    showPlaybackError("$errorMsg\nAll ${fallbackUrls.size + 1} available servers were tried.")
                }
            }
            return
        }
        showPlaybackError("$errorMsg\nAll ${fallbackUrls.size + 1} available servers were tried.")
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

    private fun captureWorkingProviderAndMoment(posOverrideMs: Long? = null, triggerMomentDownload: Boolean = true) {
        if (isLive || mediaId <= 0 || !hasPlayedCurrentServer) return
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
                durationMs = durMs
            )
        }
    }

    private fun saveCurrentProgress() {
        if (isLive || mediaId <= 0 || player == null) return
        val posMs = capturePreservedPositionMs().coerceAtLeast(0L)
        val durMs = effectiveSeekDurationMs().coerceAtLeast(0L)
        if (hasPlayedCurrentServer) {
            captureWorkingProviderAndMoment(posOverrideMs = posMs, triggerMomentDownload = true)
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
                updatedAt = System.currentTimeMillis()
            )
        )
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
        providerDiscoveryJob?.cancel()
        liveMirrorDiscoveryJob?.cancel()
        lazyResolveJob?.cancel()
        prebufferCancelFlag?.set(true)
        prebufferExecutor.shutdownNow()
        uiHandler.removeCallbacks(telemetryTicker)
        uiHandler.removeCallbacks(progressTicker)
        uiHandler.removeCallbacks(bufferingTimeout)
        failoverDismissRunnable?.let { uiHandler.removeCallbacks(it) }
        streamProbeExecutor.shutdownNow()
        saveCurrentProgress()
        if (prefs.getSettingBoolean("auto_clear_p2p_exit", true)) {
            StreamingPlaybackCacheManager.clearP2pTempCache(this)
        }
        super.onDestroy()
        player?.release()
        player = null
    }
}
