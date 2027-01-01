package com.ariful.euthopiar

import android.Manifest
import android.content.Intent
import android.app.DownloadManager
import android.net.Uri
import android.os.Environment
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoUserProfile
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.CapturedStreamProvider
import com.ariful.euthopiar.data.LiveChannel
import com.ariful.euthopiar.data.LiveEventItem
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.MusicTrack
import com.ariful.euthopiar.data.MusicPlaylist
import com.ariful.euthopiar.data.DownloadedMusicTrack
import com.ariful.euthopiar.data.DownloadedVideo
import com.ariful.euthopiar.data.NavTab
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.data.SubtitleTrack
import com.ariful.euthopiar.data.ThemeStyle
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.engine.StreamAcceleratorEngine
import com.ariful.euthopiar.player.PlayerLaunchPayloadCache
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import com.ariful.euthopiar.ui.components.DownloadQualityCandidate
import com.ariful.euthopiar.ui.components.DownloadQualityPickerOverlay
import com.ariful.euthopiar.ui.components.FloatingBottomDock
import com.ariful.euthopiar.ui.components.FloatingMobileTopBar
import com.ariful.euthopiar.ui.components.buildCandidatesFromStreamSources
import com.ariful.euthopiar.ui.components.buildCandidatesFromVariants
import com.ariful.euthopiar.downloads.DownloadForegroundService
import com.ariful.euthopiar.downloads.DownloadMediaMeta
import com.ariful.euthopiar.downloads.UniversalDownloadEngine
import com.ariful.euthopiar.ui.screens.DownloadsScreen
import com.ariful.euthopiar.ui.screens.HomeScreen
import com.ariful.euthopiar.ui.screens.LiveTvScreen
import com.ariful.euthopiar.ui.screens.MediaDetailsScreen
import com.ariful.euthopiar.ui.screens.MusicMiniPlayerBar
import com.ariful.euthopiar.ui.screens.MusicNowPlayingSheet
import com.ariful.euthopiar.ui.screens.MusicPlayerController
import com.ariful.euthopiar.ui.screens.MusicScreen
import com.ariful.euthopiar.ui.screens.SearchScreen
import com.ariful.euthopiar.ui.screens.ServerPickerSheet
import com.ariful.euthopiar.ui.screens.SettingsScreen
import com.ariful.euthopiar.ui.screens.cacheSelectedAutoplaySelection
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.AvoPlayTheme
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import com.ariful.euthopiar.update.UpdateAvailableBanner
import com.ariful.euthopiar.update.UpdateDialog
import com.ariful.euthopiar.update.UpdateManager
import com.ariful.euthopiar.update.UpdatePhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

private fun downloadQualityRank(value: String): Int = when {
    value.contains("4K", ignoreCase = true) || value.contains("2160", ignoreCase = true) -> 4
    value.contains("1080", ignoreCase = true) -> 3
    value.contains("720", ignoreCase = true) -> 2
    value.contains("480", ignoreCase = true) -> 1
    value.contains("360", ignoreCase = true) -> 0
    else -> 1
}

private fun chooseDownloadSource(sources: List<StreamSource>, preferredQuality: String): StreamSource? {
    val directSources = sources.filter { source ->
        val url = source.url
        !source.isP2P &&
            url.startsWith("http", ignoreCase = true) &&
            !source.format.equals("hls", ignoreCase = true) &&
            !url.contains(".m3u8", ignoreCase = true) &&
            !url.contains("/embed", ignoreCase = true) &&
            !url.contains("youtube.com", ignoreCase = true)
    }
    if (directSources.isEmpty()) return null
    if (preferredQuality == "Auto") return directSources.maxByOrNull { downloadQualityRank(it.quality) }

    val targetRank = downloadQualityRank(preferredQuality)
    return directSources.minWithOrNull(
        compareBy<StreamSource> {
            val rank = downloadQualityRank(it.quality)
            when {
                rank == targetRank -> 0
                rank < targetRank -> targetRank - rank
                else -> 100 + rank - targetRank
            }
        }.thenByDescending { it.isVerified }.thenByDescending { it.speedKbps ?: 0L }
    )
}

class MainActivity : ComponentActivity() {

    private lateinit var prefs: AppPreferences
    private lateinit var repository: AvoRepository
    private lateinit var musicController: MusicPlayerController
    private lateinit var updateManager: UpdateManager
    private lateinit var downloadEngine: UniversalDownloadEngine

    private var resumeTick by mutableIntStateOf(0)
    private var openDownloadsSignal by mutableIntStateOf(0)
    private var openLiveTabSignal by mutableIntStateOf(0)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.decorView.isForceDarkAllowed = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        prefs = AppPreferences(this)
        com.ariful.euthopiar.player.PlayerPlaybackNetworking.configureDohProvider(
            prefs.getSettingString("doh_provider", "CLOUDFLARE")
        )
        repository = AvoRepository(prefs)
        musicController = MusicPlayerController(this, repository, prefs)
        updateManager = UpdateManager(this)
        downloadEngine = UniversalDownloadEngine.getInstance(applicationContext)
        handleIncomingIntent(intent)

        setContent {
            var currentThemeStyle by remember { mutableStateOf(prefs.getThemeStyle()) }

            AvoPlayTheme(style = currentThemeStyle) {
                AvoPlayNativeApp(
                    prefs = prefs,
                    repository = repository,
                    musicController = musicController,
                    updateManager = updateManager,
                    downloadEngine = downloadEngine,
                    openDownloadsSignal = openDownloadsSignal,
                    openLiveTabSignal = openLiveTabSignal,
                    resumeTick = resumeTick,
                    currentThemeStyle = currentThemeStyle,
                    onThemeStyleChange = { next ->
                        currentThemeStyle = next
                        prefs.setThemeStyle(next)
                    },
                    onExitApp = {
                        musicController.stopAndClearSession()
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == DownloadForegroundService.ACTION_OPEN_DOWNLOADS) {
            openDownloadsSignal++
        }
        if (intent.getBooleanExtra(com.ariful.euthopiar.notifications.MatchReminderReceiver.EXTRA_OPEN_LIVE_TAB, false)) {
            openLiveTabSignal++
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
        if (::updateManager.isInitialized) {
            updateManager.onHostResumed()
        }
        runCatching {
            AvoRepository.refreshAllProviderReposAsync(applicationContext, force = false)
        }
    }

    override fun onDestroy() {
        if (isFinishing && ::musicController.isInitialized) {
            musicController.stopAndClearSession()
        }
        super.onDestroy()
        if (::updateManager.isInitialized) {
            updateManager.release()
        }
        if (::musicController.isInitialized) {
            musicController.release()
        }
    }
}

@Composable
private fun AvoPlayNativeApp(
    prefs: AppPreferences,
    repository: AvoRepository,
    musicController: MusicPlayerController,
    updateManager: UpdateManager,
    downloadEngine: UniversalDownloadEngine,
    openDownloadsSignal: Int,
    openLiveTabSignal: Int,
    resumeTick: Int,
    currentThemeStyle: ThemeStyle,
    onThemeStyleChange: (ThemeStyle) -> Unit,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val updateState by updateManager.uiState.collectAsState()
    val downloadJobs by downloadEngine.jobs.collectAsState()
    val activeDownloadsCount = remember(downloadJobs) {
        downloadJobs.count { it.state.isActive }
    }

    var activeTab by remember { mutableStateOf(NavTab.HOME) }
    LaunchedEffect(openDownloadsSignal) {
        if (openDownloadsSignal > 0) {
            activeTab = NavTab.DOWNLOADS
        }
    }
    LaunchedEffect(openLiveTabSignal) {
        if (openLiveTabSignal > 0) {
            activeTab = NavTab.LIVE
        }
    }
    var showLaunchSplash by remember { mutableStateOf(true) }
    var serverUrl by remember { mutableStateOf(prefs.getServerBaseUrl()) }
    var preferredQuality by remember { mutableStateOf(prefs.getPreferredQuality()) }
    var bufferMb by remember { mutableStateOf(prefs.getPlayerBufferMb()) }

    var watchlist by remember { mutableStateOf(prefs.getWatchlist()) }
    var pinnedFavorites by remember { mutableStateOf(prefs.getPinnedFavorites()) }
    var continueWatching by remember { mutableStateOf(prefs.getContinueWatching()) }
    var favoriteChannelIds by remember { mutableStateOf(prefs.getFavoriteChannelIds()) }
    var recentSearches by remember { mutableStateOf(prefs.getRecentSearches()) }
    var recentMusicSearches by remember { mutableStateOf(prefs.getRecentMusicSearches()) }
    var musicSearchClickCounts by remember { mutableStateOf(prefs.getMusicSearchClickCounts()) }
    var likedTracks by remember { mutableStateOf(prefs.getLikedTracks()) }
    var downloadedMusicTracks by remember { mutableStateOf(prefs.getDownloadedMusicTracks()) }
    var downloadedVideos by remember { mutableStateOf(prefs.getDownloadedVideos()) }
    var musicPlaylists by remember { mutableStateOf(prefs.getMusicPlaylists()) }
    var profiles by remember { mutableStateOf(prefs.getProfiles()) }
    var activeProfileId by remember { mutableStateOf(prefs.getActiveProfileId()) }
    var showProfiles by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var disabledProviderIds by remember { mutableStateOf(prefs.getDisabledProviderIds()) }
    var customProviders by remember { mutableStateOf(prefs.getCustomProviders()) }
    val appScope = rememberCoroutineScope()

    val detailStack = remember { mutableStateListOf<MediaItem>() }
    var autoPlayTarget by remember { mutableStateOf<ServerPickerTarget?>(null) }
    var downloadPickerTarget by remember { mutableStateOf<ServerPickerTarget?>(null) }
    var downloadPickerPreseeded by remember { mutableStateOf(false) }
    var downloadPickerCandidates by remember { mutableStateOf<List<DownloadQualityCandidate>>(emptyList()) }
    var downloadPickerLoading by remember { mutableStateOf(false) }
    var downloadPickerStatus by remember { mutableStateOf("") }
    var downloadPickerError by remember { mutableStateOf<String?>(null) }
    val downloadSettings by downloadEngine.settings.collectAsState()
    var showNowPlayingSheet by remember { mutableStateOf(false) }
    var nowPlayingInitialView by remember { mutableStateOf("player") }
    var lastBackTapMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(downloadPickerTarget) {
        val target = downloadPickerTarget ?: return@LaunchedEffect
        val wasPreseeded = downloadPickerPreseeded
        downloadPickerPreseeded = false
        val serverBase = repository.baseUrl().trimEnd('/')
        fun normalizeStreamUrl(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.startsWith("/") && serverBase.startsWith("http", true)) {
                "$serverBase$trimmed"
            } else {
                trimmed
            }
        }
        if (wasPreseeded && downloadPickerCandidates.isNotEmpty()) {
            val top = downloadPickerCandidates.firstOrNull() ?: return@LaunchedEffect
            downloadPickerLoading = true
            downloadPickerStatus = if (top.url.contains(".m3u8", true) || top.url.contains(".mpd", true)) {
                "Checking HLS/DASH resolution tiers..."
            } else {
                "Checking file size & stream info..."
            }
            try {
                val probed = downloadEngine.probeSourceForQualityPicker(top.url, top.headers)
                if (probed.variants.isNotEmpty()) {
                    val variantCandidates = buildCandidatesFromVariants(
                        baseUrl = probed.resolvedUrl.ifBlank { top.url },
                        headers = top.headers,
                        variants = probed.variants,
                        sourceLabel = top.detail.substringBefore(" · ")
                    )
                    downloadPickerCandidates = variantCandidates + downloadPickerCandidates.drop(1)
                } else if (probed.contentLength > 0L) {
                    downloadPickerCandidates = downloadPickerCandidates.mapIndexed { idx, c ->
                        if (idx == 0) c.copy(sizeBytes = probed.contentLength) else c
                    }
                }
            } catch (_: Exception) {
            } finally {
                downloadPickerLoading = false
                downloadPickerStatus = ""
            }
            return@LaunchedEffect
        }
        downloadPickerCandidates = emptyList()
        downloadPickerError = null
        downloadPickerLoading = true
        downloadPickerStatus = "Finding downloadable qualities..."
        val probedUrls = hashSetOf<String>()
        val accumulatedSources = linkedMapOf<String, StreamSource>()
        var expandedVariants: List<DownloadQualityCandidate> = emptyList()
        var expandedParentUrl: String? = null
        try {
            repository.resolveStreamsProgressive(target).collect { res ->
                res.sources.forEach { s ->
                    val fixedUrl = normalizeStreamUrl(s.url)
                    val normalized = if (fixedUrl != s.url) s.copy(url = fixedUrl) else s
                    val key = normalized.url.substringBefore('#').trim()
                    if (key.isNotBlank()) accumulatedSources[key] = normalized
                }
                val streamCandidates = buildCandidatesFromStreamSources(accumulatedSources.values.toList())
                if (streamCandidates.isEmpty()) return@collect

                val merged = if (expandedVariants.isNotEmpty() && expandedParentUrl != null) {
                    expandedVariants + streamCandidates.filter { it.url != expandedParentUrl }
                } else {
                    streamCandidates
                }
                downloadPickerCandidates = merged

                val probeTarget = streamCandidates.firstOrNull {
                    it.url !in probedUrls && (it.url.contains(".m3u8", true) || it.url.contains(".mpd", true))
                } ?: streamCandidates.firstOrNull { it.url !in probedUrls }

                if (probeTarget != null && probedUrls.size < 2 && expandedVariants.isEmpty()) {
                    probedUrls.add(probeTarget.url)
                    downloadPickerStatus = if (probeTarget.url.contains(".m3u8", true) || probeTarget.url.contains(".mpd", true)) {
                        "Checking HLS/DASH resolution tiers..."
                    } else {
                        "Verifying downloadable mirror..."
                    }
                    val probed = kotlinx.coroutines.withTimeoutOrNull(6_000L) {
                        downloadEngine.probeSourceForQualityPicker(probeTarget.url, probeTarget.headers)
                    }
                    if (probed != null && probed.errorMessage != null && streamCandidates.size > 1) {
                        accumulatedSources.remove(probeTarget.url.substringBefore('#').trim())
                        val cleaned = buildCandidatesFromStreamSources(accumulatedSources.values.toList())
                        if (cleaned.isNotEmpty()) downloadPickerCandidates = cleaned
                    } else if (probed != null && probed.variants.isNotEmpty()) {
                        expandedParentUrl = probeTarget.url
                        expandedVariants = buildCandidatesFromVariants(
                            baseUrl = probed.resolvedUrl.ifBlank { probeTarget.url },
                            headers = probeTarget.headers,
                            variants = probed.variants,
                            sourceLabel = probeTarget.detail.substringBefore(" · ")
                        )
                        downloadPickerCandidates = expandedVariants + streamCandidates.filter { it.url != probeTarget.url }
                    } else if (probed != null && probed.contentLength > 0L) {
                        downloadPickerCandidates = downloadPickerCandidates.map { c ->
                            if (c.url == probeTarget.url) c.copy(sizeBytes = probed.contentLength) else c
                        }
                    }
                }
            }
            if (downloadPickerCandidates.isEmpty()) {
                downloadPickerError = "No downloadable stream was found for this title right now."
            }
        } catch (_: Exception) {
            if (downloadPickerCandidates.isEmpty()) {
                downloadPickerError = "Unable to inspect streams for download."
            }
        } finally {
            downloadPickerLoading = false
            downloadPickerStatus = ""
        }
    }

    var showWalkthrough by remember { mutableStateOf(prefs.getSettingInt("walkthrough_completed_version", 1) == 0) }
    var walkthroughStep by remember { mutableIntStateOf(0) }
    var liveTrueBlack by remember { mutableStateOf(prefs.getSettingBoolean("true_black", true)) }
    var liveNavbarStyle by remember { mutableStateOf(prefs.getSettingString("navbar_style", "floating")) }
    var liveGlassStyle by remember { mutableStateOf(prefs.getSettingString("glass_style", "liquid")) }
    var liveUiBlur by remember { mutableStateOf(prefs.getSettingBoolean("ui_blur_enabled", true)) }

    // Check remote update.json automatically on app launch only if enabled in Settings
    LaunchedEffect(Unit) {
        if (prefs.getSettingBoolean("auto_update_check", true)) {
            updateManager.checkOnLaunch(serverUrl)
        }
    }

    // Brief branded launch cover while the first screen initializes.
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1_150L)
        showLaunchSplash = false
    }

    // Refresh watch progress and appearance/walkthrough prefs whenever returning from player or changing tab
    LaunchedEffect(resumeTick, activeTab) {
        continueWatching = prefs.getContinueWatching()
        liveTrueBlack = prefs.getSettingBoolean("true_black", true)
        liveNavbarStyle = prefs.getSettingString("navbar_style", "floating")
        liveGlassStyle = prefs.getSettingString("glass_style", "liquid")
        liveUiBlur = prefs.getSettingBoolean("ui_blur_enabled", true)
        if (prefs.getSettingInt("walkthrough_completed_version", 1) == 0) {
            showWalkthrough = true
        }
    }

    // Per-tab scroll states so scrolling & positions feel smooth and natural
    val homeListState = rememberLazyListState()
    val musicListState = rememberLazyListState()
    val liveListState = rememberLazyListState()
    val downloadsListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    val currentListState: LazyListState? = when (activeTab) {
        NavTab.HOME, NavTab.ANIME -> homeListState
        NavTab.MUSIC -> musicListState
        NavTab.LIVE -> liveListState
        NavTab.DOWNLOADS -> downloadsListState
        NavTab.SETTINGS -> settingsListState
        NavTab.SEARCH -> null
    }

    var isTopBarScrolled by remember { mutableStateOf(false) }
    var topBarVisible by remember { mutableStateOf(true) }
    var dockVisible by remember { mutableStateOf(true) }

    LaunchedEffect(activeTab, currentListState) {
        dockVisible = true
        topBarVisible = true
        if (currentListState == null) {
            isTopBarScrolled = true
            return@LaunchedEffect
        }
        var prevIdx = currentListState.firstVisibleItemIndex
        var prevOffset = currentListState.firstVisibleItemScrollOffset
        isTopBarScrolled = prevIdx > 0 || prevOffset > 40
        snapshotFlow {
            currentListState.firstVisibleItemIndex to currentListState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { (idx, offset) ->
                isTopBarScrolled = idx > 0 || offset > 40
                if (idx == 0 && offset < 28) {
                    dockVisible = true
                    topBarVisible = true
                } else if (idx > prevIdx || (idx == prevIdx && offset > prevOffset + 12)) {
                    dockVisible = false
                    topBarVisible = false
                } else if (idx < prevIdx || (idx == prevIdx && offset < prevOffset - 16)) {
                    dockVisible = true
                    topBarVisible = true
                }
                prevIdx = idx
                prevOffset = offset
            }
    }

    fun isInWatchlist(item: MediaItem): Boolean =
        watchlist.any { it.id == item.id && it.mediaType == item.mediaType }

    fun toggleWatchlist(item: MediaItem) {
        val next = if (isInWatchlist(item)) {
            watchlist.filterNot { it.id == item.id && it.mediaType == item.mediaType }
        } else {
            listOf(item) + watchlist
        }
        watchlist = next
        prefs.saveWatchlist(next)
    }

    fun isPinnedFavorite(item: MediaItem): Boolean =
        pinnedFavorites.any { it.id == item.id && it.mediaType == item.mediaType }

    fun togglePinFavorite(item: MediaItem) {
        val next = if (isPinnedFavorite(item)) {
            pinnedFavorites.filterNot { it.id == item.id && it.mediaType == item.mediaType }
        } else {
            listOf(item) + pinnedFavorites
        }
        pinnedFavorites = next
        prefs.savePinnedFavorites(next)
    }

    fun toggleFavoriteChannel(id: String) {
        val next = if (favoriteChannelIds.contains(id)) {
            favoriteChannelIds - id
        } else {
            favoriteChannelIds + id
        }
        favoriteChannelIds = next
        prefs.saveFavoriteChannelIds(next)
    }

    fun toggleLikeTrack(track: MusicTrack) {
        val exists = likedTracks.any { it.id == track.id }
        val next = if (exists) likedTracks.filterNot { it.id == track.id } else listOf(track) + likedTracks
        likedTracks = next
        prefs.saveLikedTracks(next)
    }


    fun downloadMusicTrack(track: MusicTrack) {
        val existing = downloadedMusicTracks.firstOrNull { it.track.id == track.id }
        if (existing != null) {
            val existsLocally = existing.localPath.isNotBlank() && File(existing.localPath).let { it.exists() && it.length() > 0L }
            if (existsLocally || existing.localPath.isBlank()) {
                Toast.makeText(context, "Already saved inside app.", Toast.LENGTH_SHORT).show()
                return
            }
        }
        Toast.makeText(context, "Saving inside app: ${track.title}", Toast.LENGTH_SHORT).show()
        appScope.launch {
            val dlClient = com.ariful.euthopiar.player.PlayerPlaybackNetworking.playbackHttpClient.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .callTimeout(180, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()

            val privateDir = File(context.filesDir, "offline_music").apply {
                if (!exists()) mkdirs()
                val noMedia = File(this, ".nomedia")
                if (!noMedia.exists()) runCatching { noMedia.createNewFile() }
            }
            val safeId = track.id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "track_${System.currentTimeMillis()}" }

            suspend fun tryDownloadCandidate(
                candidateUrl: String,
                candidateMime: String,
                candidateHeaders: Map<String, String>
            ): Result<File> = withContext(Dispatchers.IO) {
                runCatching {
                    val cleanUrl = candidateUrl.trim()
                    if (cleanUrl.isBlank() ||
                        cleanUrl.contains("youtube.com/embed", ignoreCase = true) ||
                        cleanUrl.contains("m3u8", ignoreCase = true)
                    ) {
                        error("Unsupported audio stream")
                    }
                    val ext = when {
                        candidateMime.contains("webm", ignoreCase = true) || cleanUrl.contains("mime=audio%2Fwebm", true) -> "webm"
                        candidateMime.contains("mpeg", ignoreCase = true) || cleanUrl.endsWith(".mp3", true) -> "mp3"
                        else -> "m4a"
                    }
                    val destFile = File(privateDir, "$safeId.$ext")
                    val partFile = File(privateDir, "$safeId.$ext.part")

                    val (parsedUrl, mergedHeaders) = com.ariful.euthopiar.player.PlayerPlaybackNetworking.parseUrlAndInlineHeaders(
                        cleanUrl,
                        candidateHeaders
                    )
                    val safeHeaders = com.ariful.euthopiar.player.PlayerPlaybackNetworking.sanitizeOutboundHeaders(mergedHeaders)
                    val reqBuilder = Request.Builder().url(parsedUrl)
                    var hasUa = false
                    safeHeaders.forEach { (key, value) ->
                        val lower = key.lowercase()
                        if (key.isNotBlank() && value.isNotBlank() &&
                            lower != "host" && lower != "content-length" && lower != "accept-encoding"
                        ) {
                            if (lower == "user-agent") hasUa = true
                            reqBuilder.header(key, value)
                        }
                    }
                    if (!hasUa) {
                        reqBuilder.header(
                            "User-Agent",
                            com.ariful.euthopiar.player.PlayerPlaybackNetworking.DEFAULT_MOBILE_USER_AGENT
                        )
                    }

                    dlClient.newCall(reqBuilder.build()).execute().use { res ->
                        if (!res.isSuccessful) error("HTTP ${res.code}")
                        val body = res.body ?: error("Empty response")
                        val ct = res.header("Content-Type").orEmpty().lowercase()
                        if (ct.contains("text/html")) error("Invalid audio response")
                        val expectedLen = res.header("Content-Length")?.toLongOrNull() ?: -1L
                        if (partFile.exists()) partFile.delete()
                        var written = 0L
                        FileOutputStream(partFile).use { out ->
                            body.byteStream().use { input ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    out.write(buf, 0, read)
                                    written += read
                                }
                                out.flush()
                            }
                        }
                        if (expectedLen > 0L && written < expectedLen) {
                            partFile.delete()
                            error("Incomplete stream")
                        }
                    }
                    if (!partFile.exists() || partFile.length() < 1024L) {
                        partFile.delete()
                        error("Incomplete file")
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }
                    destFile
                }
            }

            var savedFile: File? = null
            var resolved = runCatching {
                repository.resolveMusicStream(track, musicController.audioQuality)
            }.getOrNull()
            var lastError = ""

            val primaryUrl = resolved?.url?.takeIf { it.isNotBlank() } ?: track.audioUrl.trim()
            if (primaryUrl.isNotBlank()) {
                val res1 = tryDownloadCandidate(primaryUrl, resolved?.mimeType.orEmpty(), resolved?.headers.orEmpty())
                savedFile = res1.getOrNull()
                if (savedFile == null) {
                    lastError = res1.exceptionOrNull()?.message.orEmpty()
                }
            }

            if (savedFile == null) {
                val fallback = runCatching {
                    repository.resolveMusicStream(track, musicController.audioQuality, forceRefresh = true, skipYoutube = true)
                }.getOrNull()
                val fallbackUrl = fallback?.url?.takeIf { it.isNotBlank() }.orEmpty()
                if (fallbackUrl.isNotBlank() && fallbackUrl != primaryUrl) {
                    val res2 = tryDownloadCandidate(fallbackUrl, fallback?.mimeType.orEmpty(), fallback?.headers.orEmpty())
                    savedFile = res2.getOrNull()
                    if (savedFile != null) {
                        resolved = fallback
                    } else {
                        lastError = res2.exceptionOrNull()?.message.orEmpty().ifBlank { lastError }
                    }
                }
            }

            if (savedFile == null || !savedFile.exists() || savedFile.length() <= 0L) {
                val detail = lastError.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                Toast.makeText(context, "Download failed for ${track.title}$detail.", Toast.LENGTH_LONG).show()
                return@launch
            }

            val updatedTrack = if (resolved != null && resolved.durationSec > 0 && track.durationSec <= 0) {
                track.copy(
                    durationSec = resolved.durationSec,
                    durationFormatted = "%d:%02d".format(resolved.durationSec / 60, resolved.durationSec % 60),
                    audioUrl = ""
                )
            } else {
                track.copy(audioUrl = "")
            }
            val entry = DownloadedMusicTrack(
                track = updatedTrack,
                downloadId = System.currentTimeMillis(),
                localPath = savedFile.absolutePath
            )
            val next = listOf(entry) + downloadedMusicTracks.filterNot { it.track.id == track.id }
            downloadedMusicTracks = next
            prefs.saveDownloadedMusicTracks(next)
            Toast.makeText(context, "Saved offline inside app: ${track.title}", Toast.LENGTH_SHORT).show()
        }
    }

    fun downloadVideo(source: StreamSource, target: ServerPickerTarget, availableSources: List<StreamSource> = listOf(source)) {
        val serverBase = repository.baseUrl().trimEnd('/')
        val seedList = (listOf(source) + availableSources)
            .map { s ->
                val trimmed = s.url.trim()
                if (trimmed.startsWith("/") && serverBase.startsWith("http", true)) {
                    s.copy(url = "$serverBase$trimmed")
                } else {
                    s
                }
            }
            .distinctBy { it.url.trim() }
        val candidates = buildCandidatesFromStreamSources(seedList)
        if (candidates.isEmpty()) {
            Toast.makeText(context, "This source cannot be downloaded for offline viewing.", Toast.LENGTH_LONG).show()
            return
        }
        downloadPickerCandidates = candidates
        downloadPickerError = null
        downloadPickerLoading = false
        downloadPickerPreseeded = true
        downloadPickerTarget = target
    }

    fun playDownloadedVideo(item: DownloadedVideo) {
        val manager = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager
        val uri = runCatching { manager.getUriForDownloadedFile(item.downloadId) }.getOrNull()
        if (uri == null) {
            Toast.makeText(context, "This download is still in progress or unavailable.", Toast.LENGTH_SHORT).show()
            return
        }
        val title = if (item.mediaType == MediaType.TV && item.seasonNumber != null && item.episodeNumber != null) {
            "${item.title} · S${item.seasonNumber} E${item.episodeNumber}"
        } else item.title
        try {
            context.startActivity(Intent(context, NativePlayerActivity::class.java).apply {
                putExtra("EXTRA_URL", uri.toString())
                putExtra("EXTRA_FORMAT", "progressive")
                putExtra("EXTRA_TITLE", title)
                putExtra("EXTRA_IS_LIVE", false)
                putExtra("EXTRA_IS_OFFLINE", true)
                putExtra("EXTRA_SKIP_BG_DISCOVERY", true)
                putExtra("EXTRA_RESPECT_USER_SELECTION", true)
                putExtra("EXTRA_PROVIDER_NAME", "Offline Download")
                putExtra("EXTRA_MEDIA_ID", item.mediaId)
                putExtra("EXTRA_MEDIA_TYPE", item.mediaType.value)
                putExtra("EXTRA_MEDIA_TITLE", item.title)
                putExtra("EXTRA_POSTER_PATH", item.posterPath)
                putExtra("EXTRA_BACKDROP_PATH", item.backdropPath)
                putExtra("EXTRA_SEASON_NUM", item.seasonNumber ?: 0)
                putExtra("EXTRA_EPISODE_NUM", item.episodeNumber ?: 0)
                putExtra("EXTRA_EPISODE_TITLE", item.episodeTitle)
            })
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open offline video player.", Toast.LENGTH_SHORT).show()
        }
    }

    fun removeDownloadedVideo(item: DownloadedVideo) {
        val manager = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager
        runCatching { manager.remove(item.downloadId) }
        prefs.removeDownloadedVideo(item.id)
        downloadedVideos = prefs.getDownloadedVideos()
    }

    fun removeMusicDownload(item: DownloadedMusicTrack) {
        if (item.localPath.isNotBlank()) {
            runCatching { File(item.localPath).delete() }
        } else {
            runCatching {
                val manager = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager
                manager.remove(item.downloadId)
            }
        }
        val next = downloadedMusicTracks.filterNot { it.track.id == item.track.id }
        downloadedMusicTracks = next
        prefs.saveDownloadedMusicTracks(next)
    }

    fun playDownloadedMusic(item: DownloadedMusicTrack, queue: List<MusicTrack>) {
        fun resolveOfflineUri(entry: DownloadedMusicTrack): Uri? {
            if (entry.localPath.isNotBlank()) {
                val f = File(entry.localPath)
                if (f.exists() && f.length() > 0L) return Uri.fromFile(f)
                return null
            }
            val manager = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager
            return runCatching { manager.getUriForDownloadedFile(entry.downloadId) }.getOrNull()
        }

        val localUri = resolveOfflineUri(item)
        if (localUri == null) {
            Toast.makeText(context, "Offline file unavailable. Please download it again.", Toast.LENGTH_SHORT).show()
            return
        }
        val localTrack = item.track.copy(audioUrl = localUri.toString())
        val localQueue = queue.map { candidate ->
            val saved = downloadedMusicTracks.firstOrNull { it.track.id == candidate.id }
            val uri = saved?.let(::resolveOfflineUri)
            if (uri != null) candidate.copy(audioUrl = uri.toString()) else candidate
        }
        musicController.playTrack(localTrack, listOf(localTrack) + localQueue.filterNot { it.id == localTrack.id })
    }

    fun createMusicPlaylist(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        val next = listOf(MusicPlaylist(
            id = "user_${System.currentTimeMillis()}",
            title = clean,
            creator = "You",
            coverUrl = musicController.currentTrack?.coverUrl.orEmpty(),
            tracks = emptyList()
        )) + musicPlaylists
        musicPlaylists = next
        prefs.saveMusicPlaylists(next)
    }

    fun addTrackToMusicPlaylist(playlistId: String, track: MusicTrack) {
        val next = musicPlaylists.map { playlist ->
            if (playlist.id != playlistId || playlist.tracks.any { it.id == track.id }) playlist
            else playlist.copy(tracks = playlist.tracks + track, trackCount = playlist.tracks.size + 1)
        }
        musicPlaylists = next
        prefs.saveMusicPlaylists(next)
        Toast.makeText(context, "Added to playlist", Toast.LENGTH_SHORT).show()
    }

    fun deleteMusicPlaylist(playlistId: String) {
        val next = musicPlaylists.filterNot { it.id == playlistId }
        musicPlaylists = next
        prefs.saveMusicPlaylists(next)
    }

    fun switchProfile(profileId: String) {
        if (!prefs.setActiveProfile(profileId)) return
        activeProfileId = profileId
        watchlist = prefs.getWatchlist()
        continueWatching = prefs.getContinueWatching()
        favoriteChannelIds = prefs.getFavoriteChannelIds()
        recentSearches = prefs.getRecentSearches()
        recentMusicSearches = prefs.getRecentMusicSearches()
        musicSearchClickCounts = prefs.getMusicSearchClickCounts()
        likedTracks = prefs.getLikedTracks()
        downloadedMusicTracks = prefs.getDownloadedMusicTracks()
        musicPlaylists = prefs.getMusicPlaylists()
        profiles = prefs.getProfiles()
        musicController.reloadProfileHistory()
        detailStack.clear()
        autoPlayTarget = null
        showProfiles = false
    }

    fun launchStreamPlayer(
        target: ServerPickerTarget,
        selected: StreamSource,
        allSources: List<StreamSource>,
        subtitles: List<SubtitleTrack>
    ) {
        musicController.pauseForVideoPlayback()
        cacheSelectedAutoplaySelection(target, preferredQuality, selected, allSources, subtitles)
        val rawSelectedUrl = selected.url.trim()
        val fastResolvedUrl = if (!selected.isP2P && rawSelectedUrl.startsWith("http", true)) {
            StreamAcceleratorEngine.getCachedRedirectUrl(rawSelectedUrl) ?: rawSelectedUrl
        } else {
            rawSelectedUrl
        }
        if (!selected.isP2P && rawSelectedUrl.startsWith("http", true) && !rawSelectedUrl.startsWith("stremio-lazy://", true)) {
            StreamAcceleratorEngine.prewarmSelectedClickAsync(
                context = context,
                rawUrl = fastResolvedUrl,
                headers = selected.headers,
                isHeavyHint = StreamAcceleratorEngine.isHeavyLink(selected),
                resumeMs = target.effectiveInitialTimeMs
            )
        }
        val fallbackSources = allSources
            .filter {
                it.url.isNotBlank() &&
                    it.url != selected.url &&
                    !it.isP2P &&
                    !it.url.startsWith("inbuilt-torrent://", true) &&
                    !it.url.startsWith("magnet:", true) &&
                    !it.url.contains("/api/torrent/stream", true)
            }
            .distinctBy { it.url }
            .take(36)
        fallbackSources.take(2).forEach { backup ->
            val backupUrl = backup.url.trim()
            if (backupUrl.startsWith("http", true) && !backupUrl.startsWith("stremio-lazy://", true)) {
                StreamAcceleratorEngine.prewarmLinkAsync(
                    rawUrl = backupUrl,
                    headers = backup.headers,
                    isHeavyHint = StreamAcceleratorEngine.isHeavyLink(backup)
                )
            }
        }
        val fallbacks = ArrayList(fallbackSources.map { it.url })
        val fallbackHeaderBundles = ArrayList(fallbackSources.map { source ->
            Bundle().apply { source.headers.forEach { (key, value) -> putString(key, value) } }
        })
        val cappedSubtitles = subtitles.take(24)
        val subUrls = ArrayList(cappedSubtitles.map { it.url })
        val subLabels = ArrayList(cappedSubtitles.map { it.label })
        val subLangs = ArrayList(cappedSubtitles.map { it.language })

        val title = if (target.item.mediaType == MediaType.TV) {
            "${target.item.title} · S${target.seasonNumber ?: 1} E${target.episodeNumber ?: 1}"
        } else {
            target.item.title
        }

        val formatLabelWithLang: (StreamSource) -> String = { src ->
            val langTag = src.audioLanguage.takeIf { it.isNotBlank() && !it.equals("Original", true) }
            listOfNotNull("${src.providerName} (${src.quality})", langTag).joinToString(" · ")
        }
        val primaryHeadersBundle = if (selected.headers.isNotEmpty()) {
            Bundle().apply { selected.headers.forEach { (k, v) -> putString(k, v) } }
        } else null
        val payloadId = PlayerLaunchPayloadCache.put(
            PlayerLaunchPayloadCache.Payload(
                fallbackUrls = fallbacks,
                fallbackFormats = ArrayList(fallbackSources.map { it.format }),
                fallbackProviderNames = ArrayList(fallbackSources.map(formatLabelWithLang)),
                fallbackServerLanguages = ArrayList(fallbackSources.map { it.audioLanguage }),
                fallbackHeaderBundles = fallbackHeaderBundles,
                primaryHeaders = primaryHeadersBundle,
                subtitleUrls = subUrls,
                subtitleLabels = subLabels,
                subtitleLangs = subLangs
            )
        )
        val intent = Intent(context, NativePlayerActivity::class.java).apply {
            putExtra(PlayerLaunchPayloadCache.EXTRA_PAYLOAD_ID, payloadId)
            putExtra("EXTRA_URL", fastResolvedUrl)
            putExtra("EXTRA_FORMAT", selected.format)
            putExtra("EXTRA_PROVIDER_NAME", formatLabelWithLang(selected))
            putExtra("EXTRA_PRIMARY_SERVER_LANGUAGE", selected.audioLanguage)
            putExtra("EXTRA_RESPECT_USER_SELECTION", true)
            putExtra("EXTRA_SKIP_BG_DISCOVERY", fallbackSources.size >= 4)
            putExtra("EXTRA_TITLE", title)
            putExtra("EXTRA_IS_LIVE", false)
            putExtra("EXTRA_START_POS_MS", target.effectiveInitialTimeMs)
            putExtra("EXTRA_IMDB_ID", target.item.imdbId)
            putExtra("EXTRA_RELEASE_DATE", target.item.releaseDate)
            putExtra("EXTRA_ORIGINAL_LANGUAGE", target.item.originalLanguage)
            putIntegerArrayListExtra("EXTRA_GENRE_IDS", ArrayList(target.item.genreIds))
            putExtra("EXTRA_MEDIA_ID", target.item.id)
            putExtra("EXTRA_MEDIA_TYPE", target.item.mediaType.value)
            putExtra("EXTRA_MEDIA_TITLE", target.item.title)
            putExtra("EXTRA_POSTER_PATH", target.item.posterPath)
            putExtra("EXTRA_BACKDROP_PATH", target.item.backdropPath)
            putExtra("EXTRA_SEASON_NUM", target.seasonNumber ?: 0)
            putExtra("EXTRA_EPISODE_NUM", target.episodeNumber ?: 0)
            putExtra("EXTRA_EPISODE_TITLE", target.episodeTitle)
            putExtra("EXTRA_PREFERRED_QUALITY", preferredQuality)
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            Toast.makeText(context, "Unable to open video player.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchDeferredStreamPlayer(target: ServerPickerTarget) {
        musicController.pauseForVideoPlayback()
        val intent = Intent(context, NativePlayerActivity::class.java).apply {
            putExtra("EXTRA_PROVIDER_DISCOVERY", true)
            putExtra("EXTRA_TITLE", target.item.title)
            putExtra("EXTRA_MEDIA_ID", target.item.id)
            putExtra("EXTRA_MEDIA_TYPE", target.item.mediaType.value)
            putExtra("EXTRA_MEDIA_TITLE", target.item.title)
            putExtra("EXTRA_IMDB_ID", target.item.imdbId)
            putExtra("EXTRA_RELEASE_DATE", target.item.releaseDate)
            putExtra("EXTRA_ORIGINAL_LANGUAGE", target.item.originalLanguage)
            putIntegerArrayListExtra("EXTRA_GENRE_IDS", ArrayList(target.item.genreIds))
            putExtra("EXTRA_POSTER_PATH", target.item.posterPath)
            putExtra("EXTRA_BACKDROP_PATH", target.item.backdropPath)
            putExtra("EXTRA_SEASON_NUM", target.seasonNumber ?: 0)
            putExtra("EXTRA_EPISODE_NUM", target.episodeNumber ?: 0)
            putExtra("EXTRA_EPISODE_TITLE", target.episodeTitle)
            putExtra("EXTRA_START_POS_MS", target.effectiveInitialTimeMs)
            putExtra("EXTRA_PREFERRED_QUALITY", preferredQuality)
            putExtra("EXTRA_RESPECT_USER_SELECTION", true)
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            Toast.makeText(context, "Unable to open video player.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchCapturedProviderPlayer(target: ServerPickerTarget, captured: CapturedStreamProvider) {
        musicController.pauseForVideoPlayback()
        val effectiveResumeMs = maxOf(target.effectiveInitialTimeMs, captured.resumePosMs)
        val title = if (target.item.mediaType == MediaType.TV) {
            "${target.item.title} · S${target.seasonNumber ?: 1} E${target.episodeNumber ?: 1}"
        } else {
            target.item.title
        }
        val intent = Intent(context, NativePlayerActivity::class.java).apply {
            putExtra("EXTRA_PROVIDER_DISCOVERY", false)
            putExtra("EXTRA_CAPTURED_PROVIDER", true)
            putExtra("EXTRA_URL", captured.url)
            putExtra("EXTRA_FORMAT", captured.format)
            putExtra("EXTRA_PROVIDER_NAME", captured.providerName)
            putExtra("EXTRA_PRIMARY_SERVER_LANGUAGE", captured.audioLanguage)
            putExtra("EXTRA_RESPECT_USER_SELECTION", true)
            putExtra("EXTRA_TITLE", title)
            putExtra("EXTRA_IS_LIVE", false)
            putExtra("EXTRA_START_POS_MS", effectiveResumeMs)
            putExtra("EXTRA_MEDIA_ID", target.item.id)
            putExtra("EXTRA_MEDIA_TYPE", target.item.mediaType.value)
            putExtra("EXTRA_MEDIA_TITLE", target.item.title)
            putExtra("EXTRA_IMDB_ID", target.item.imdbId)
            putExtra("EXTRA_RELEASE_DATE", target.item.releaseDate)
            putExtra("EXTRA_ORIGINAL_LANGUAGE", target.item.originalLanguage)
            putIntegerArrayListExtra("EXTRA_GENRE_IDS", ArrayList(target.item.genreIds))
            putExtra("EXTRA_POSTER_PATH", target.item.posterPath)
            putExtra("EXTRA_BACKDROP_PATH", target.item.backdropPath)
            putExtra("EXTRA_SEASON_NUM", target.seasonNumber ?: 0)
            putExtra("EXTRA_EPISODE_NUM", target.episodeNumber ?: 0)
            putExtra("EXTRA_EPISODE_TITLE", target.episodeTitle)
            putExtra("EXTRA_PREFERRED_QUALITY", preferredQuality)
            if (captured.headers.isNotEmpty()) {
                val bundle = Bundle()
                captured.headers.forEach { (k, v) -> bundle.putString(k, v) }
                putExtra("EXTRA_HEADERS", bundle)
            }
            captured.drm?.let { drmCfg ->
                putExtra("EXTRA_DRM_TYPE", drmCfg.type)
                if (!drmCfg.licenseUrl.isNullOrBlank()) {
                    putExtra("EXTRA_DRM_LICENSE_URL", drmCfg.licenseUrl)
                }
                if (drmCfg.clearKeys.isNotEmpty()) {
                    val ckBundle = Bundle()
                    drmCfg.clearKeys.forEach { (k, v) -> ckBundle.putString(k, v) }
                    putExtra("EXTRA_DRM_CLEAR_KEYS", ckBundle)
                }
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            Toast.makeText(context, "Unable to open video player.", Toast.LENGTH_SHORT).show()
        }
    }

    fun playMediaDirect(target: ServerPickerTarget) {
        autoPlayTarget = target
    }

    fun launchLivePlayer(channel: LiveChannel, eventItem: LiveEventItem? = null) {
        val primaryUrl = channel.streamUrl.trim()
        val isSupportedScheme = primaryUrl.startsWith("http://", ignoreCase = true) ||
            primaryUrl.startsWith("https://", ignoreCase = true) ||
            primaryUrl.startsWith("stremio-lazy://", ignoreCase = true)
        if (primaryUrl.isBlank() || !isSupportedScheme) {
            Toast.makeText(context, "Live stream link unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        fun sanitizeHeaderText(raw: String): String =
            raw.replace(Regex("[\\r\\n\\u0000-\\u001F\\u007F]"), "").trim()

        musicController.pauseForVideoPlayback()
        fun resolveMirrorLanguage(url: String, explicitLang: String = "", sourceHint: String = ""): String {
            return explicitLang.trim().ifBlank {
                AvoRepository.detectLiveFeedLanguage(channel.name, sourceHint, channel.playlistName, channel.group, url)
            }
        }
        fun describeLiveMirror(serverNameHint: String, url: String, index: Int): String {
            val cleanSrv = serverNameHint.trim()
            if (cleanSrv.isNotBlank()) return cleanSrv
            if (url.startsWith("stremio-lazy://", ignoreCase = true)) {
                return channel.playlistName.ifBlank { "SERVER ${index + 1}" }
            }
            return channel.name.ifBlank { "SERVER ${index + 1}" }
        }

        val primaryLang = resolveMirrorLanguage(primaryUrl, channel.language, channel.playlistName)
        val primaryServerLabel = describeLiveMirror(
            channel.headers["X-Server-Name"].orEmpty().ifBlank { channel.name },
            primaryUrl,
            0
        )
        val seenUrls = HashSet<String>().apply { add(primaryUrl) }
        val maxFallbacks = 24
        val cleanFallbackUrls = ArrayList<String>(minOf(channel.fallbackUrls.size, maxFallbacks))
        val fallbackHeaderBundles = ArrayList<Bundle>(minOf(channel.fallbackUrls.size, maxFallbacks))
        val fallbackFormats = ArrayList<String>(minOf(channel.fallbackUrls.size, maxFallbacks))
        val fallbackNames = ArrayList<String>(minOf(channel.fallbackUrls.size, maxFallbacks))
        val fallbackLanguages = ArrayList<String>(minOf(channel.fallbackUrls.size, maxFallbacks))
        val fallbackDrmJsons = ArrayList<String>(minOf(channel.fallbackUrls.size, maxFallbacks))

        channel.fallbackUrls.forEachIndexed { idx, rawUrl ->
            if (cleanFallbackUrls.size >= maxFallbacks) return@forEachIndexed
            val clean = rawUrl.trim()
            val okScheme = clean.startsWith("http://", true) ||
                clean.startsWith("https://", true) ||
                clean.startsWith("stremio-lazy://", true)
            if (clean.isBlank() || !okScheme || !seenUrls.add(clean)) return@forEachIndexed
            cleanFallbackUrls.add(clean)
            val hdrs = channel.fallbackHeaders.getOrNull(idx).orEmpty()
            val sourceHint = hdrs["X-Source-Label"].orEmpty()
            val serverHint = hdrs["X-Server-Name"].orEmpty().ifBlank { sourceHint }
            val feedLangHint = resolveMirrorLanguage(clean, hdrs["X-Feed-Language"].orEmpty(), sourceHint)
            fallbackHeaderBundles.add(Bundle().apply {
                hdrs.forEach { (k, v) ->
                    if (!k.equals("X-Source-Label", true) &&
                        !k.equals("X-Feed-Language", true) &&
                        !k.equals("X-Server-Name", true)
                    ) {
                        val sk = sanitizeHeaderText(k)
                        val sv = sanitizeHeaderText(v)
                        if (sk.isNotBlank() && sv.isNotBlank() && sv.length <= 2048) putString(sk, sv)
                    }
                }
            })
            val fmt = channel.fallbackFormats.getOrNull(idx).orEmpty()
            fallbackFormats.add(fmt)
            fallbackLanguages.add(feedLangHint)
            fallbackNames.add(describeLiveMirror(serverHint, clean, cleanFallbackUrls.size))
            val d = channel.fallbackDrms.getOrNull(idx)
            fallbackDrmJsons.add(
                if (d == null) "" else runCatching {
                    org.json.JSONObject().apply {
                        put("type", d.type)
                        if (!d.licenseUrl.isNullOrBlank()) put("licenseUrl", d.licenseUrl)
                        if (d.clearKeys.isNotEmpty()) {
                            put("clearKeys", org.json.JSONObject(d.clearKeys as Map<*, *>))
                        }
                    }.toString()
                }.getOrDefault("")
            )
        }

        val liveDisplayTitle = eventItem?.title?.takeIf { it.isNotBlank() } ?: channel.name
        val primaryLiveHeaders = if (channel.headers.isNotEmpty()) {
            Bundle().apply {
                channel.headers.forEach { (k, v) ->
                    if (!k.equals("X-Source-Label", true) &&
                        !k.equals("X-Feed-Language", true) &&
                        !k.equals("X-Server-Name", true)
                    ) {
                        val sk = sanitizeHeaderText(k)
                        val sv = sanitizeHeaderText(v)
                        if (sk.isNotBlank() && sv.isNotBlank() && sv.length <= 2048) putString(sk, sv)
                    }
                }
            }.takeIf { !it.isEmpty }
        } else null
        // Rank Live TV backup mirrors by measured host health so dead/cooling-down backups are skipped automatically
        val order = cleanFallbackUrls.indices.sortedBy { idx ->
            com.ariful.euthopiar.engine.StreamAcceleratorEngine.hostScoreForSort(cleanFallbackUrls[idx])
        }
        val sortedFallbackUrls = ArrayList(order.map { cleanFallbackUrls[it] })
        val sortedFallbackFormats = ArrayList(order.map { fallbackFormats.getOrNull(it).orEmpty() })
        val sortedFallbackNames = ArrayList(order.map { fallbackNames.getOrNull(it).orEmpty() })
        val sortedFallbackLanguages = ArrayList(order.map { fallbackLanguages.getOrNull(it).orEmpty() })
        val sortedFallbackHeaders = ArrayList(order.map { fallbackHeaderBundles.getOrNull(it) ?: Bundle() })
        val sortedFallbackDrms = ArrayList(order.map { fallbackDrmJsons.getOrNull(it).orEmpty() })

        runCatching {
            com.ariful.euthopiar.engine.StreamAcceleratorEngine.prewarmLinkAsync(
                rawUrl = primaryUrl,
                headers = channel.headers,
                isHeavyHint = false
            )
        }

        val livePayloadId = PlayerLaunchPayloadCache.put(
            PlayerLaunchPayloadCache.Payload(
                fallbackUrls = sortedFallbackUrls,
                fallbackFormats = sortedFallbackFormats,
                fallbackProviderNames = sortedFallbackNames,
                fallbackServerLanguages = sortedFallbackLanguages,
                fallbackHeaderBundles = sortedFallbackHeaders,
                fallbackDrmJsons = sortedFallbackDrms,
                primaryHeaders = primaryLiveHeaders
            )
        )
        val intent = Intent(context, NativePlayerActivity::class.java).apply {
            putExtra(PlayerLaunchPayloadCache.EXTRA_PAYLOAD_ID, livePayloadId)
            putExtra("EXTRA_URL", primaryUrl)
            putExtra("EXTRA_FORMAT", channel.format)
            putExtra("EXTRA_TITLE", liveDisplayTitle)
            putExtra("EXTRA_PROVIDER_NAME", primaryServerLabel)
            putExtra("EXTRA_PRIMARY_SERVER_LANGUAGE", primaryLang)
            putExtra("EXTRA_RESPECT_USER_SELECTION", true)
            putExtra("EXTRA_IS_LIVE", true)
            if (eventItem != null) {
                putExtra("EXTRA_LIVE_EVENT_ID", eventItem.id)
                putExtra("EXTRA_LIVE_TEAM_A", eventItem.teamA)
                putExtra("EXTRA_LIVE_TEAM_B", eventItem.teamB)
                putExtra("EXTRA_LIVE_FLAG_A", eventItem.teamAFlag.orEmpty())
                putExtra("EXTRA_LIVE_FLAG_B", eventItem.teamBFlag.orEmpty())
                putExtra("EXTRA_LIVE_IMAGE_URL", eventItem.imageUrl.orEmpty())
                putExtra("EXTRA_LIVE_LEAGUE", eventItem.league)
                putExtra("EXTRA_LIVE_CATEGORY", eventItem.category)
                putExtra("EXTRA_LIVE_START_MS", eventItem.startTimeMs)
                putExtra("EXTRA_LIVE_END_MS", eventItem.endTimeMs ?: 0L)
            } else {
                putExtra("EXTRA_LIVE_FLAG_A", channel.logo.orEmpty())
                putExtra("EXTRA_LIVE_IMAGE_URL", channel.logo.orEmpty())
                putExtra("EXTRA_LIVE_LEAGUE", channel.group.ifBlank { channel.playlistName })
                putExtra("EXTRA_LIVE_CATEGORY", channel.group)
            }
            channel.drm?.let { d ->
                putExtra("EXTRA_DRM_TYPE", d.type)
                d.licenseUrl?.takeIf { it.isNotBlank() }?.let { putExtra("EXTRA_DRM_LICENSE_URL", it) }
                if (d.clearKeys.isNotEmpty()) {
                    val ckBundle = Bundle()
                    d.clearKeys.forEach { (k, v) ->
                        val sk = sanitizeHeaderText(k)
                        val sv = sanitizeHeaderText(v)
                        if (sk.isNotBlank() && sv.isNotBlank()) ckBundle.putString(sk, sv)
                    }
                    putExtra("EXTRA_DRM_CLEAR_KEYS", ckBundle)
                }
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open Live TV player.", Toast.LENGTH_SHORT).show()
        }
    }

    fun resumeWatchProgress(progress: WatchProgressItem) {
        val item = MediaItem(
            id = progress.mediaId,
            mediaType = progress.mediaType,
            title = progress.title,
            posterPath = progress.posterPath,
            backdropPath = progress.backdropPath,
            releaseDate = progress.releaseDate.orEmpty(),
            genreIds = progress.genreIds,
            originalLanguage = progress.originalLanguage,
            imdbId = progress.imdbId
        )
        playMediaDirect(ServerPickerTarget(
            item = item,
            seasonNumber = progress.seasonNumber,
            episodeNumber = progress.episodeNumber,
            episodeTitle = progress.episodeTitle,
            initialTimeSec = progress.currentTimeSec,
            initialTimeMs = progress.effectiveTimeMs
        ))
    }

    // Native Android Back Navigation
    BackHandler {
        when {
            showNowPlayingSheet -> showNowPlayingSheet = false
            autoPlayTarget != null -> autoPlayTarget = null
            detailStack.isNotEmpty() -> detailStack.removeAt(detailStack.lastIndex)
            activeTab != NavTab.HOME -> activeTab = NavTab.HOME
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackTapMs < 2000L) {
                    onExitApp()
                } else {
                    lastBackTapMs = now
                    Toast.makeText(context, "Press back again to exit AVOPLAY", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val rootBg = if (liveTrueBlack && currentThemeStyle == ThemeStyle.AMOLED) {
        Color.Black
    } else {
        AvoColors.VoidBlack
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBg)
    ) {
        // Neutral frosted glassmorphic sheen (zero theme-color tinting)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color(0xFF1A1F2A).copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = androidx.compose.ui.geometry.Offset(540f, 0f),
                        radius = 1280f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.035f),
                            Color.Transparent
                        ),
                        center = androidx.compose.ui.geometry.Offset(180f, 1650f),
                        radius = 900f
                    )
                )
        )
        // Primary Tab Content with smooth crossfade
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.986f, animationSpec = tween(220, easing = FastOutSlowInEasing)))
                    .togetherWith(fadeOut(tween(150, easing = FastOutSlowInEasing)))
            },
            label = "mainTabContent"
        ) { tab ->
            when (tab) {
                NavTab.HOME, NavTab.ANIME -> HomeScreen(
                    repository = repository,
                    listState = homeListState,
                    continueWatching = continueWatching,
                    isInWatchlist = ::isInWatchlist,
                    onOpenDetails = { detailStack.add(it) },
                    onQuickPlay = { playMediaDirect(ServerPickerTarget(it)) },
                    onResumeProgress = ::resumeWatchProgress,
                    onRemoveProgress = { key ->
                        val next = continueWatching.filterNot { it.key == key }
                        continueWatching = next
                        prefs.saveContinueWatching(next)
                    },
                    onClearHistory = {
                        continueWatching = emptyList()
                        prefs.saveContinueWatching(emptyList())
                    },
                    onToggleWatchlist = ::toggleWatchlist,
                    pinnedFavorites = pinnedFavorites,
                    onTogglePinFavorite = ::togglePinFavorite
                )

                NavTab.MUSIC -> MusicScreen(
                    repository = repository,
                    controller = musicController,
                    listState = musicListState,
                    likedTracks = likedTracks,
                    downloadedTracks = downloadedMusicTracks,
                    playlists = musicPlaylists,
                    recentMusicSearches = recentMusicSearches,
                    searchClickCounts = musicSearchClickCounts,
                    onAddRecentMusicSearch = { q ->
                        prefs.addRecentMusicSearch(q)
                        recentMusicSearches = prefs.getRecentMusicSearches()
                    },
                    onClearRecentMusicSearches = {
                        prefs.clearRecentMusicSearches()
                        recentMusicSearches = emptyList()
                    },
                    onRecordMusicSearchClick = { key ->
                        prefs.recordMusicSearchClick(key)
                        musicSearchClickCounts = prefs.getMusicSearchClickCounts()
                    },
                    onToggleLike = ::toggleLikeTrack,
                    onDownloadTrack = ::downloadMusicTrack,
                    onRemoveDownload = ::removeMusicDownload,
                    onPlayDownloaded = ::playDownloadedMusic,
                    onCreatePlaylist = ::createMusicPlaylist,
                    onAddTrackToPlaylist = ::addTrackToMusicPlaylist,
                    onDeletePlaylist = ::deleteMusicPlaylist,
                    onOpenNowPlaying = {
                        nowPlayingInitialView = "player"
                        showNowPlayingSheet = true
                    },
                    onOpenLyrics = {
                        nowPlayingInitialView = "lyrics"
                        showNowPlayingSheet = true
                    }
                )

                NavTab.LIVE -> LiveTvScreen(
                    repository = repository,
                    listState = liveListState,
                    favoriteChannelIds = favoriteChannelIds,
                    onToggleFavoriteChannel = ::toggleFavoriteChannel,
                    onPlayLiveChannel = { ch, ev -> launchLivePlayer(ch, ev) }
                )

                NavTab.DOWNLOADS -> DownloadsScreen(
                    engine = downloadEngine,
                    listState = downloadsListState
                )

                NavTab.SEARCH -> SearchScreen(
                    repository = repository,
                    recentSearches = recentSearches,
                    onAddRecentSearch = { q ->
                        prefs.addRecentSearch(q)
                        recentSearches = prefs.getRecentSearches()
                    },
                    onClearRecentSearches = {
                        prefs.clearRecentSearches()
                        recentSearches = emptyList()
                    },
                    isInWatchlist = ::isInWatchlist,
                    onOpenDetails = { detailStack.add(it) },
                    onQuickPlay = { playMediaDirect(ServerPickerTarget(it)) },
                    onToggleWatchlist = ::toggleWatchlist
                )

                NavTab.SETTINGS -> SettingsScreen(
                    repository = repository,
                    listState = settingsListState,
                    currentThemeStyle = currentThemeStyle,
                    onSelectThemeStyle = onThemeStyleChange,
                    serverUrl = serverUrl,
                    onSaveServerUrl = { next ->
                        prefs.setServerBaseUrl(next)
                        serverUrl = prefs.getServerBaseUrl()
                    },
                    preferredQuality = preferredQuality,
                    onSelectQuality = { q ->
                        preferredQuality = q
                        prefs.setPreferredQuality(q)
                    },
                    bufferMb = bufferMb,
                    onSelectBufferMb = { mb ->
                        bufferMb = mb
                        prefs.setPlayerBufferMb(mb)
                    },
                    disabledProviderIds = disabledProviderIds,
                    onToggleProvider = { id, enabled ->
                        prefs.setProviderEnabled(id, enabled)
                        disabledProviderIds = prefs.getDisabledProviderIds()
                    },
                    customProviders = customProviders,
                    onEnableAllProviders = {
                        prefs.enableAllProviders()
                        disabledProviderIds = prefs.getDisabledProviderIds()
                        Toast.makeText(context, "All Hindi, English & Anime direct providers activated", Toast.LENGTH_SHORT).show()
                    },
                    onAddCustomProvider = { name, url, kind ->
                        customProviders = prefs.addCustomProvider(name, url, kind)
                        Toast.makeText(context, "Custom provider installed", Toast.LENGTH_SHORT).show()
                    },
                    onRemoveCustomProvider = { id ->
                        customProviders = prefs.removeCustomProvider(id)
                    },
                    watchlist = watchlist,
                    continueWatching = continueWatching,
                    downloadedVideos = downloadedVideos,
                    onPlayDownloadedVideo = ::playDownloadedVideo,
                    onRemoveDownloadedVideo = ::removeDownloadedVideo,
                    onOpenDetails = { detailStack.add(it) },
                    onQuickPlay = { playMediaDirect(ServerPickerTarget(it)) },
                    onToggleWatchlist = ::toggleWatchlist,
                    onResumeProgress = ::resumeWatchProgress,
                    onRemoveProgress = { key ->
                        val next = continueWatching.filterNot { it.key == key }
                        continueWatching = next
                        prefs.saveContinueWatching(next)
                    },
                    onClearHistory = {
                        continueWatching = emptyList()
                        prefs.saveContinueWatching(emptyList())
                    },
                    isCheckingUpdate = updateState.phase is UpdatePhase.Checking,
                    onCheckForUpdate = {
                        updateManager.checkManually(serverUrl) {
                            Toast.makeText(
                                context,
                                "AVOPLAY v${BuildConfig.VERSION_NAME} is up to date",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onPauseBackgroundMusic = {
                        if (musicController.isPlaying) {
                            musicController.togglePlayPause()
                        }
                    },
                    onBack = { activeTab = NavTab.HOME }
                )
            }
        }

        // Top Floating Header on Home & Anime (smoothly vanishes when scrolling down)
        AnimatedVisibility(
            visible = detailStack.isEmpty() &&
                (activeTab == NavTab.HOME || activeTab == NavTab.ANIME) &&
                topBarVisible,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            ) { -it } + fadeIn(
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            ),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            ) { -it } + fadeOut(
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        ) {
            val activeProfileName = remember(profiles, activeProfileId) {
                profiles.firstOrNull { it.id == activeProfileId }?.name.orEmpty().trim()
            }
            val profileInitials = remember(activeProfileName) {
                val parts = activeProfileName.split(Regex("\\s+")).filter { it.isNotBlank() }
                when {
                    parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                    parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
                    parts.size == 1 -> parts[0].uppercase()
                    else -> "AV"
                }
            }
            FloatingMobileTopBar(
                scrolled = isTopBarScrolled,
                title = if (activeTab == NavTab.ANIME) NavTab.HOME.label else activeTab.label,
                profileInitials = profileInitials,
                onLogoClick = { activeTab = NavTab.HOME },
                onSearchClick = { activeTab = NavTab.SEARCH },
                onProfileClick = { activeTab = NavTab.SETTINGS }
            )
        }

        // Fullscreen Media Details Overlay with smooth scale-morph transition
        AnimatedVisibility(
            visible = detailStack.isNotEmpty(),
            enter = slideInVertically(tween(280)) { it / 10 } +
                androidx.compose.animation.scaleIn(initialScale = 0.94f, animationSpec = tween(280)) +
                fadeIn(tween(240)),
            exit = slideOutVertically(tween(220)) { it / 10 } +
                androidx.compose.animation.scaleOut(targetScale = 0.96f, animationSpec = tween(220)) +
                fadeOut(tween(180))
        ) {
            val activeDetailItem = detailStack.lastOrNull()
            if (activeDetailItem != null) {
                val matchingProgress = continueWatching
                    .filter { it.mediaId == activeDetailItem.id && it.mediaType == activeDetailItem.mediaType }
                    .maxByOrNull { it.updatedAt }
                MediaDetailsScreen(
                    seedItem = activeDetailItem,
                    repository = repository,
                    isInWatchlist = ::isInWatchlist,
                    resumeProgress = matchingProgress,
                    onBack = {
                        if (detailStack.isNotEmpty()) detailStack.removeAt(detailStack.lastIndex)
                    },
                    onToggleWatchlist = ::toggleWatchlist,
                    onSelectTargetToPlay = ::playMediaDirect,
                    onDownloadTarget = { target ->
                        downloadPickerTarget = target
                    },
                    onOpenSimilar = { sim -> detailStack.add(sim) },
                    isPinnedFavorite = ::isPinnedFavorite,
                    onTogglePinFavorite = ::togglePinFavorite
                )
            }
        }

        // Animated Download Quality Picker Overlay (Details & Server Picker)
        val activeDlTarget = downloadPickerTarget
        val dlSubtitle = activeDlTarget?.let { t ->
            if (t.item.mediaType == MediaType.TV && t.seasonNumber != null && t.episodeNumber != null) {
                listOfNotNull("S${t.seasonNumber} · E${t.episodeNumber}", t.episodeTitle?.ifBlank { null }).joinToString(" · ")
            } else {
                t.item.releaseDate.take(4).ifBlank { "Movie" }
            }
        }.orEmpty()
        DownloadQualityPickerOverlay(
            visible = activeDlTarget != null,
            title = activeDlTarget?.item?.title.orEmpty(),
            subtitle = dlSubtitle,
            posterPath = activeDlTarget?.item?.posterPath,
            candidates = downloadPickerCandidates,
            isLoading = downloadPickerLoading,
            statusText = downloadPickerStatus,
            errorMessage = downloadPickerError,
            defaultTurbo = downloadSettings.turboMode,
            isLandscapeCompact = false,
            onDismiss = { downloadPickerTarget = null },
            onConfirmDownload = { candidate, turbo ->
                val target = activeDlTarget ?: return@DownloadQualityPickerOverlay
                if (!com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(candidate.url)) {
                    Toast.makeText(context, "This source cannot be downloaded inside App Vault.", Toast.LENGTH_LONG).show()
                    return@DownloadQualityPickerOverlay
                }
                val title = if (target.item.mediaType == MediaType.TV && target.seasonNumber != null && target.episodeNumber != null) {
                    "${target.item.title} S${target.seasonNumber}E${target.episodeNumber}"
                } else {
                    target.item.title
                }
                val fallbackSources = downloadPickerCandidates
                    .asSequence()
                    .filter { it.url != candidate.url && com.ariful.euthopiar.ui.components.isDownloadableHttpUrl(it.url) }
                    .distinctBy { it.url.substringBefore('#').trim() }
                    .take(8)
                    .map { com.ariful.euthopiar.downloads.DownloadFallbackSource(url = it.url, headers = it.headers) }
                    .toList()
                runCatching {
                    downloadEngine.enqueueUrl(
                        url = candidate.url,
                        title = title,
                        headers = candidate.headers,
                        turboMode = turbo,
                        selectedVariantId = candidate.selectedVariantId,
                        selectedVariantLabel = candidate.selectedVariantLabel,
                        fallbackSources = fallbackSources,
                        meta = DownloadMediaMeta(
                            mediaId = target.item.id,
                            mediaType = target.item.mediaType,
                            posterPath = target.item.posterPath,
                            backdropPath = target.item.backdropPath,
                            seasonNumber = target.seasonNumber,
                            episodeNumber = target.episodeNumber,
                            episodeTitle = target.episodeTitle,
                            quality = candidate.qualityTag
                        )
                    )
                }.onSuccess {
                    downloadPickerTarget = null
                    Toast.makeText(
                        context,
                        "Downloading ${candidate.qualityTag} inside App Vault.",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.localizedMessage ?: "Unable to start download.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )

        // Bottom Floating Chrome: Music Mini Bar + Floating Bottom Dock
        if (detailStack.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                AnimatedVisibility(
                    visible = !showNowPlayingSheet &&
                        musicController.currentTrack != null &&
                        (activeTab == NavTab.MUSIC || dockVisible),
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
                    ) { it / 2 } + fadeIn(
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                    ) + scaleIn(
                        initialScale = 0.94f,
                        transformOrigin = TransformOrigin(0.5f, 1f),
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                    ),
                    exit = slideOutVertically(
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    ) { it / 3 } + fadeOut(
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                    ) + scaleOut(
                        targetScale = 0.93f,
                        transformOrigin = TransformOrigin(0.5f, 1f),
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    )
                ) {
                    MusicMiniPlayerBar(
                        controller = musicController,
                        onOpenSheet = {
                            nowPlayingInitialView = "player"
                            showNowPlayingSheet = true
                        },
                        onOpenLyrics = {
                            nowPlayingInitialView = "lyrics"
                            showNowPlayingSheet = true
                        },
                        onOpenQueue = {
                            nowPlayingInitialView = "queue"
                            showNowPlayingSheet = true
                        },
                        modifier = Modifier
                            .padding(bottom = if (dockVisible) 2.dp else 12.dp)
                            .then(if (!dockVisible) Modifier.navigationBarsPadding() else Modifier)
                    )
                }

                FloatingBottomDock(
                    visible = dockVisible,
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    navbarStyle = liveNavbarStyle,
                    glassStyle = liveGlassStyle,
                    uiBlurEnabled = liveUiBlur,
                    activeDownloadsCount = activeDownloadsCount
                )
            }
        }

        // Old Server Picker modal (lists fast direct servers first: PALVIO, cncverse, cinezo, net mirror, 7 clouds, etc.)
        val activePickerTarget = autoPlayTarget
        if (activePickerTarget != null) {
            ServerPickerSheet(
                target = activePickerTarget,
                repository = repository,
                preferredQuality = preferredQuality,
                onSelectStream = { selected, allSources, subtitles ->
                    autoPlayTarget = null
                    launchStreamPlayer(activePickerTarget, selected, allSources, subtitles)
                },
                onDownloadStream = { selected, allSources ->
                    val ordered = (listOf(selected) + allSources).distinctBy { it.url.trim() }
                    val built = buildCandidatesFromStreamSources(ordered)
                    if (built.isNotEmpty()) {
                        downloadPickerCandidates = built
                        downloadPickerError = null
                        downloadPickerPreseeded = true
                    }
                    autoPlayTarget = null
                    downloadPickerTarget = activePickerTarget
                },
                onDismiss = { autoPlayTarget = null }
            )
        }

        // Subtle dimming scrim behind the expanding Now Playing player
        AnimatedVisibility(
            visible = showNowPlayingSheet && musicController.currentTrack != null,
            enter = fadeIn(animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)),
            exit = fadeOut(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
            )
        }

        // Fullscreen Edge-to-Edge Music Now Playing Overlay (expands smoothly from mini player and collapses back into it)
        AnimatedVisibility(
            visible = showNowPlayingSheet && musicController.currentTrack != null,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            ) { (it * 0.85f).toInt() } + scaleIn(
                initialScale = 0.88f,
                transformOrigin = TransformOrigin(0.5f, 1f),
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            ) + fadeIn(
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            ),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
            ) { (it * 0.90f).toInt() } + scaleOut(
                targetScale = 0.88f,
                transformOrigin = TransformOrigin(0.5f, 1f),
                animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
            ) + fadeOut(
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
            )
        ) {
            MusicNowPlayingSheet(
                controller = musicController,
                likedTracks = likedTracks,
                initialView = nowPlayingInitialView,
                onToggleLike = ::toggleLikeTrack,
                onDismiss = { showNowPlayingSheet = false }
            )
        }

        if (showProfiles) {
            AlertDialog(
                onDismissRequest = { showProfiles = false },
                title = { Text("Who's watching?") },
                text = {
                    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                        profiles.forEach { profile ->
                            val selected = profile.id == activeProfileId
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${profile.avatar}  ${profile.name}",
                                    modifier = Modifier.weight(1f),
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.72f)
                                )
                                TextButton(onClick = { switchProfile(profile.id) }) {
                                    Text(if (selected) "Active" else "Switch")
                                }
                                if (profiles.size > 1 && profile.id != "default") {
                                    TextButton(onClick = {
                                        profiles = prefs.deleteProfile(profile.id)
                                        activeProfileId = prefs.getActiveProfileId()
                                        watchlist = prefs.getWatchlist()
                                        continueWatching = prefs.getContinueWatching()
                                        favoriteChannelIds = prefs.getFavoriteChannelIds()
                                        recentSearches = prefs.getRecentSearches()
                                        likedTracks = prefs.getLikedTracks()
                                    }) { Text("Delete") }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = newProfileName,
                            onValueChange = { newProfileName = it },
                            singleLine = true,
                            label = { Text("New profile name") },
                            enabled = profiles.size < 6
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = newProfileName.trim().isNotEmpty() && profiles.size < 6,
                        onClick = {
                            profiles = prefs.addProfile(newProfileName)
                            newProfileName = ""
                        }
                    ) { Text("Add profile") }
                },
                dismissButton = {
                    TextButton(onClick = { showProfiles = false }) { Text("Close") }
                }
            )
        }

        // Subtle dismissible banner if user tapped LATER on an optional update
        UpdateAvailableBanner(
            uiState = updateState,
            onOpenDialog = { updateManager.openFromBanner() },
            onDismissBanner = { updateManager.hideBanner() },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Native Auto-Update Dialog & Mandatory Update Blocker
        UpdateDialog(
            uiState = updateState,
            onStartUpdate = { updateManager.startUpdate() },
            onRetry = { updateManager.retry() },
            onDismissLater = { updateManager.dismissOptionalUpdate() },
            onPermissionReturned = { updateManager.onHostResumed() }
        )

        if (showWalkthrough && !showLaunchSplash) {
            val steps = listOf(
                "1. Pick Your Catalog & Language" to "Open Settings → Appearance to choose up to 4 regional cinema catalogs, your App Language, Card Scale, and Navigation Bar style.",
                "2. Direct-First & Fast Prebuffering" to "Streams automatically prefer direct HTTPS/HLS servers with adaptive memory buffering, smart failover, and encrypted DoH DNS.",
                "3. Caption Studio & Offline Vault" to "Customize live subtitle presets, font, outline, and offset %. Downloaded music always stays safely inside app-private storage."
            )
            val safeIdx = walkthroughStep.coerceIn(0, steps.lastIndex)
            AlertDialog(
                onDismissRequest = {
                    prefs.setSettingInt("walkthrough_completed_version", 1)
                    showWalkthrough = false
                    walkthroughStep = 0
                },
                containerColor = Color(0xFF121217),
                title = { Text(steps[safeIdx].first, color = Color.White) },
                text = { Text(steps[safeIdx].second, color = Color.White.copy(alpha = 0.78f)) },
                confirmButton = {
                    TextButton(onClick = {
                        if (safeIdx < steps.lastIndex) {
                            walkthroughStep = safeIdx + 1
                        } else {
                            prefs.setSettingInt("walkthrough_completed_version", 1)
                            showWalkthrough = false
                            walkthroughStep = 0
                        }
                    }) {
                        Text(if (safeIdx < steps.lastIndex) "Next (${safeIdx + 1}/3)" else "Get Started")
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        prefs.setSettingInt("walkthrough_completed_version", 1)
                        showWalkthrough = false
                        walkthroughStep = 0
                    }) {
                        Text("Skip")
                    }
                }
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showLaunchSplash,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(360)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(
                                androidx.compose.ui.graphics.Color(0xFFF1FAFF),
                                androidx.compose.ui.graphics.Color(0xFFEAF5FF),
                                androidx.compose.ui.graphics.Color(0xFFF8FCFF)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                AvoPlayOpeningSplash()
            }
        }
    }
}


@Composable
private fun AvoPlayOpeningSplash() {
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050508)),
        factory = { context ->
            val darkBg = android.graphics.Color.parseColor("#050508")
            android.widget.FrameLayout(context).apply {
                setBackgroundColor(darkBg)
                val video = android.widget.VideoView(context).apply {
                    alpha = 0f
                    setBackgroundColor(darkBg)
                    setZOrderOnTop(false)
                    layoutParams = android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    ).apply {
                        gravity = android.view.Gravity.CENTER
                    }
                    setVideoURI(
                        android.net.Uri.parse(
                            "android.resource://${context.packageName}/${com.ariful.euthopiar.R.raw.avoplay_loading}"
                        )
                    )
                    setMediaController(null)
                    setOnPreparedListener { player ->
                        player.isLooping = false
                        player.setVolume(0f, 0f)
                        player.setOnInfoListener { _, what, _ ->
                            if (what == android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                animate().alpha(1f).setDuration(140L).start()
                                true
                            } else {
                                false
                            }
                        }
                        start()
                    }
                }
                addView(video)
            }
        },
        update = {}
    )
}
