package com.ariful.euthopiar.ui.screens

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.Episode
import com.ariful.euthopiar.data.MediaDetails
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.player.StreamingPlaybackCacheManager
import com.ariful.euthopiar.ui.components.EuthopiarMotionTokens
import com.ariful.euthopiar.ui.components.PosterMediaCard
import com.ariful.euthopiar.ui.components.ResilientTmdbImage
import com.ariful.euthopiar.ui.components.ResilientUrlImage
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.elasticLogoRubber
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaDetailsScreen(
    seedItem: MediaItem,
    repository: AvoRepository,
    isInWatchlist: (MediaItem) -> Boolean,
    resumeProgress: WatchProgressItem?,
    onBack: () -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    onSelectTargetToPlay: (ServerPickerTarget) -> Unit,
    onDownloadTarget: (ServerPickerTarget) -> Unit = {},
    onOpenSimilar: (MediaItem) -> Unit,
    isPinnedFavorite: (MediaItem) -> Boolean = { false },
    onTogglePinFavorite: (MediaItem) -> Unit = {}
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val prefs = remember(context) { com.ariful.euthopiar.data.AppPreferences(context) }
    var watchedKeys by remember(seedItem.id, seedItem.mediaType) {
        mutableStateOf(prefs.getWatchedEpisodeKeys())
    }
    val dlEngine = remember(context) { com.ariful.euthopiar.downloads.UniversalDownloadEngine.getInstance(context) }
    val allDownloadJobs by dlEngine.jobs.collectAsState()
    val movieDownloadJob = remember(allDownloadJobs, seedItem.id, seedItem.mediaType) {
        if (seedItem.mediaType == MediaType.MOVIE) {
            allDownloadJobs.firstOrNull { j ->
                j.meta.mediaId == seedItem.id &&
                    j.meta.mediaType == MediaType.MOVIE &&
                    j.state != com.ariful.euthopiar.downloads.DownloadState.CANCELED
            }
        } else null
    }
    var details by remember(seedItem.id, seedItem.mediaType) {
        mutableStateOf(MediaDetails(item = seedItem))
    }
    var resolvedLogoUrls by remember(seedItem.id, seedItem.mediaType) {
        mutableStateOf(repository.getCachedMediaLogoUrls(seedItem.id, seedItem.mediaType, seedItem.imdbId))
    }
    var isLoadingDetails by remember(seedItem.id, seedItem.mediaType) { mutableStateOf(true) }
    var splashPhase by remember(seedItem.id, seedItem.mediaType) { mutableStateOf("HOLD") } // "HOLD" | "CLOSING" | "GONE"
    var splashLogoRendered by remember(seedItem.id, seedItem.mediaType) { mutableStateOf(false) }
    var detailLogoBoundsInRoot by remember(seedItem.id, seedItem.mediaType) { mutableStateOf<Rect?>(null) }
    var overlayLogoAnchorBounds by remember(seedItem.id, seedItem.mediaType) { mutableStateOf<Rect?>(null) }
    val splashOpenProgress = remember(seedItem.id, seedItem.mediaType) { Animatable(0f) }
    val splashCloseProgress = remember(seedItem.id, seedItem.mediaType) { Animatable(0f) }
    val serverBase = remember(repository) { repository.baseUrl() }

    var selectedTab by remember(seedItem.id, seedItem.mediaType) {
        mutableStateOf(if (seedItem.mediaType == MediaType.TV) "episodes" else "info")
    }
    var selectedSeason by remember(seedItem.id, seedItem.mediaType) {
        mutableIntStateOf(resumeProgress?.seasonNumber ?: 1)
    }
    val episodeJobsMap = remember(allDownloadJobs, seedItem.id, selectedSeason) {
        allDownloadJobs
            .filter { j ->
                j.meta.mediaId == seedItem.id &&
                    j.meta.seasonNumber == selectedSeason &&
                    (j.meta.episodeNumber ?: 0) > 0 &&
                    j.state != com.ariful.euthopiar.downloads.DownloadState.CANCELED
            }
            .associateBy { it.meta.episodeNumber ?: 0 }
    }
    var seasonBatchStatus by remember(seedItem.id, selectedSeason) { mutableStateOf<String?>(null) }
    var episodes by remember(seedItem.id, seedItem.mediaType) { mutableStateOf<List<Episode>>(emptyList()) }
    var isLoadingSeason by remember(seedItem.id, seedItem.mediaType) { mutableStateOf(false) }

    // Fetch details and logo candidates in parallel so banners/cards never block on credits/similar
    LaunchedEffect(seedItem.id, seedItem.mediaType) {
        splashPhase = "HOLD"
        splashLogoRendered = false
        splashOpenProgress.snapTo(0f)
        splashCloseProgress.snapTo(0f)
        isLoadingDetails = true
        try {
            coroutineScope {
                val logoDef = async {
                    repository.getMediaLogoUrls(
                        id = seedItem.id,
                        mediaType = seedItem.mediaType,
                        imdbId = seedItem.imdbId,
                        originalLanguage = seedItem.originalLanguage
                    )
                }
                val detailsDef = async {
                    repository.getMediaDetails(seedItem.id, seedItem.mediaType, seedItem)
                }

                val quickLogos = logoDef.await()
                if (quickLogos.isNotEmpty()) {
                    resolvedLogoUrls = quickLogos
                }

                val fetched = detailsDef.await()
                if (fetched != null) {
                    details = fetched
                    if (fetched.item.mediaType == MediaType.TV && fetched.seasons.isNotEmpty()) {
                        val hasCurrentSeason = fetched.seasons.any { it.seasonNumber == selectedSeason }
                        if (!hasCurrentSeason) {
                            fetched.seasons.firstOrNull()?.seasonNumber?.let { selectedSeason = it }
                        }
                    }
                    val merged = repository.getCachedMediaLogoUrls(
                        seedItem.id,
                        seedItem.mediaType,
                        fetched.item.imdbId ?: seedItem.imdbId
                    )
                    if (merged.isNotEmpty()) {
                        resolvedLogoUrls = (quickLogos + merged).distinct()
                    } else {
                        fetched.logoUrl?.takeIf { it.isNotBlank() }?.let { fallbackLogo ->
                            resolvedLogoUrls = AvoRepository.buildLogoImageCandidates(
                                listOf(fallbackLogo),
                                fetched.item.imdbId ?: seedItem.imdbId,
                                serverBase
                            )
                        }
                    }
                }
            }
        } finally {
            isLoadingDetails = false
        }
    }

    // Opening animation for the pure dark logo loading screen
    LaunchedEffect(seedItem.id, seedItem.mediaType) {
        splashOpenProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 420,
                easing = EuthopiarMotionTokens.EaseOutQuint
            )
        )
    }

    // Trigger smooth flight-to-detail-logo close animation once ready (or on safety timeout)
    LaunchedEffect(seedItem.id, seedItem.mediaType, splashLogoRendered, isLoadingDetails, splashPhase) {
        if (splashPhase != "HOLD") return@LaunchedEffect
        if (splashLogoRendered) {
            delay(480L)
            splashPhase = "CLOSING"
        } else if (!isLoadingDetails) {
            delay(if (resolvedLogoUrls.isNotEmpty()) 850L else 420L)
            splashPhase = "CLOSING"
        }
    }

    // Animate logo flying smoothly from screen center into the exact detail page logo position
    LaunchedEffect(splashPhase, seedItem.id, seedItem.mediaType) {
        if (splashPhase == "CLOSING") {
            splashCloseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 540,
                    easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                )
            )
            splashPhase = "GONE"
        }
    }

    LaunchedEffect(seedItem.id, seedItem.mediaType, selectedSeason) {
        if (seedItem.mediaType != MediaType.TV) return@LaunchedEffect
        isLoadingSeason = true
        val sDetails = repository.getSeasonDetails(seedItem.id, selectedSeason)
        episodes = sDetails.episodes
        isLoadingSeason = false
    }

    val activeItem = details.item
    val saved = isInWatchlist(activeItem)
    val logoCandidates = remember(resolvedLogoUrls, details.logoUrl, activeItem.imdbId, serverBase) {
        val seeds = buildList {
            addAll(resolvedLogoUrls)
            details.logoUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        AvoRepository.buildLogoImageCandidates(seeds, activeItem.imdbId, serverBase)
    }

    val preferredQuality = remember(context) { AppPreferences(context).getPreferredQuality() }

    val primaryPlayTarget = remember(activeItem, resumeProgress, episodes, selectedSeason) {
        if (activeItem.mediaType == MediaType.TV) {
            val sNum = resumeProgress?.seasonNumber ?: selectedSeason
            val eNum = resumeProgress?.episodeNumber ?: episodes.firstOrNull()?.episodeNumber ?: 1
            val epName = resumeProgress?.episodeTitle
                ?: episodes.firstOrNull { it.episodeNumber == eNum }?.name
            ServerPickerTarget(
                item = activeItem,
                seasonNumber = sNum,
                episodeNumber = eNum,
                episodeTitle = epName,
                initialTimeSec = resumeProgress?.currentTimeSec ?: 0L,
                initialTimeMs = resumeProgress?.effectiveTimeMs ?: 0L
            )
        } else {
            ServerPickerTarget(
                item = activeItem,
                initialTimeSec = resumeProgress?.currentTimeSec ?: 0L,
                initialTimeMs = resumeProgress?.effectiveTimeMs ?: 0L
            )
        }
    }

    LaunchedEffect(
        activeItem.id,
        primaryPlayTarget.seasonNumber,
        primaryPlayTarget.episodeNumber,
        if (activeItem.mediaType == MediaType.TV) isLoadingSeason else false
    ) {
        if (activeItem.mediaType == MediaType.TV && isLoadingSeason && resumeProgress?.episodeNumber == null) {
            return@LaunchedEffect
        }
        val progressKey = if (activeItem.mediaType == MediaType.TV) {
            "tv:${activeItem.id}:s${(primaryPlayTarget.seasonNumber ?: 1).coerceAtLeast(1)}e${(primaryPlayTarget.episodeNumber ?: 1).coerceAtLeast(1)}"
        } else {
            "movie:${activeItem.id}"
        }
        val captured = AppPreferences(context).getCapturedProvider(progressKey)
        if (captured != null && captured.url.startsWith("http", ignoreCase = true)) {
            StreamingPlaybackCacheManager.prebufferHeadAsync(
                rawUrl = captured.url,
                headers = captured.headers
            )
            return@LaunchedEffect
        }
        repository.prewarmTargetMetadataAsync(
            item = activeItem,
            season = primaryPlayTarget.seasonNumber,
            episode = primaryPlayTarget.episodeNumber
        )
        val isLowRamPrefetch = android.os.Build.SUPPORTED_64_BIT_ABIS.isEmpty() ||
            ((context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true)
        if (!isLowRamPrefetch) {
            triggerAutoplayPrefetch(
                repository = repository,
                target = primaryPlayTarget,
                preferredQuality = preferredQuality
            )
        }
    }

    val detailListState = rememberLazyListState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.VoidBlack)
    ) {
        LazyColumn(
            state = detailListState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .rubberPageOverscroll(),
            contentPadding = PaddingValues(bottom = 84.dp)
        ) {
            // Hero Artwork + Gradient + Logo & Metadata
            item(key = "detailHero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(410.dp)
                        .clipToBounds()
                        .background(AvoColors.VoidBlack)
                ) {
                    ResilientTmdbImage(
                        primaryPath = activeItem.backdropPath,
                        secondaryPath = activeItem.posterPath,
                        size = "w1280",
                        serverBaseUrl = serverBase,
                        contentDescription = activeItem.title,
                        contentScale = ContentScale.Crop,
                        showShimmerWhileLoading = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scrollPx = if (detailListState.firstVisibleItemIndex == 0) {
                                    detailListState.firstVisibleItemScrollOffset.toFloat()
                                } else 500f
                                val ratio = (scrollPx / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                translationY = scrollPx * 0.42f
                                val sc = 1f + ratio * 0.08f
                                scaleX = sc
                                scaleY = sc
                                alpha = (1f - ratio * 0.48f).coerceIn(0.35f, 1f)
                            },
                        fallbackContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF192033), Color(0xFF0A0D16))
                                        )
                                    )
                            )
                        }
                    )

                    // Top Scrim
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                                )
                            )
                    )

                    // Bottom Scrim with subtle ambient glow blend
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(256.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color(0x28141A2E),
                                        AvoColors.VoidBlack.copy(alpha = 0.78f),
                                        AvoColors.VoidBlack
                                    )
                                )
                            )
                    )

                    // Top Floating Navigation Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xD90A0D16))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .clickable { onBack() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xD90A0D16))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                    .clickable {
                                        val shareText = "Watch ${activeItem.title} on AVOPLAY"
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share"))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xD90A0D16))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                    .clickable { onToggleWatchlist(activeItem) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = "Watchlist",
                                    tint = if (saved) AvoColors.Emerald else Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }

                    // Bottom Hero Title / Logo (hidden while flying overlay logo lands cleanly into this exact spot)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        val detailLogoRubber = Modifier.elasticLogoRubber("${activeItem.mediaType.value}:${activeItem.id}")
                        val detailLogoAlpha = when (splashPhase) {
                            "GONE" -> 1f
                            "CLOSING" -> ((splashCloseProgress.value - 0.86f) / 0.14f).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        if (logoCandidates.isNotEmpty()) {
                            ResilientUrlImage(
                                urls = logoCandidates,
                                contentDescription = activeItem.title,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                modifier = detailLogoRubber
                                    .padding(bottom = 10.dp)
                                    .onGloballyPositioned { coords ->
                                        val b = coords.boundsInRoot()
                                        if (b.width > 1f && b.height > 1f) {
                                            detailLogoBoundsInRoot = b
                                        }
                                    }
                                    .graphicsLayer { alpha = detailLogoAlpha }
                                    .height(66.dp)
                                    .widthIn(max = 264.dp),
                                loadingContent = {
                                    Text(
                                        text = activeItem.title,
                                        color = Color.White.copy(alpha = 0.84f),
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 30.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                fallbackContent = {
                                    Text(
                                        text = activeItem.title,
                                        color = Color.White,
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 32.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        } else {
                            Text(
                                text = activeItem.title,
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 32.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = detailLogoRubber
                                    .onGloballyPositioned { coords ->
                                        val b = coords.boundsInRoot()
                                        if (b.width > 1f && b.height > 1f) {
                                            detailLogoBoundsInRoot = b
                                        }
                                    }
                                    .graphicsLayer { alpha = detailLogoAlpha }
                                    .padding(bottom = 8.dp)
                            )
                        }

                        details.tagline?.takeIf { it.isNotBlank() }?.let { tagline ->
                            Text(
                                text = tagline,
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }

                        // Metadata Pills Row
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {

                            val year = activeItem.releaseDate.take(4)
                            if (year.isNotBlank()) {
                                DetailMetaBadge(year)
                            }

                            DetailMetaBadge(
                                if (activeItem.mediaType == MediaType.TV) {
                                    val count = details.seasons.size
                                    if (count > 0) "$count Season${if (count > 1) "s" else ""}" else "Series"
                                } else {
                                    details.runtime?.let { "${it}m" } ?: "Movie"
                                }
                            )

                            DetailMetaBadge(activeItem.originalLanguage.uppercase())
                        }
                    }
                }
            }

            // Action Buttons + Overview + Genres
            item(key = "detailActions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val playTap = rememberSpringTapModifier(onClick = { onSelectTargetToPlay(primaryPlayTarget) })
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .then(playTap)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color(0xFF020617),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val playLabel = when {
                                resumeProgress != null && activeItem.mediaType == MediaType.TV ->
                                    "Resume S${resumeProgress.seasonNumber ?: 1} · E${resumeProgress.episodeNumber ?: 1}"
                                resumeProgress != null -> "Resume Movie"
                                activeItem.mediaType == MediaType.TV ->
                                    "Play S$selectedSeason · E${episodes.firstOrNull()?.episodeNumber ?: 1}"
                                else -> "Play Movie"
                            }
                            Text(
                                text = playLabel,
                                color = Color(0xFF020617),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }

                        val saveTap = rememberSpringTapModifier(onClick = { onToggleWatchlist(activeItem) })
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .then(saveTap)
                                .clip(RoundedCornerShape(50))
                                .background(AvoColors.TileDark)
                                .border(1.dp, AvoColors.GlassBorderStrong, RoundedCornerShape(50))
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (saved) Icons.Rounded.Check else Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = if (saved) AvoColors.Emerald else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (saved) "Saved" else "My List",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        val isPinned = isPinnedFavorite(activeItem)
                        val pinTap = rememberSpringTapModifier(
                            onClick = { onTogglePinFavorite(activeItem) },
                            scaleDown = 0.9f
                        )
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .then(pinTap)
                                .clip(CircleShape)
                                .background(
                                    if (isPinned) Color(0xFFF59E0B).copy(alpha = 0.24f) else AvoColors.TileDark
                                )
                                .border(
                                    1.dp,
                                    if (isPinned) Color(0xFFFBBF24).copy(alpha = 0.65f) else AvoColors.GlassBorderStrong,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = if (isPinned) "Unpin Favorite" else "Pin Favorite",
                                tint = if (isPinned) Color(0xFFFBBF24) else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        val downloadTap = rememberSpringTapModifier(
                            onClick = { onDownloadTarget(primaryPlayTarget) },
                            scaleDown = 0.9f
                        )
                        val isMovieSaved = movieDownloadJob?.state == com.ariful.euthopiar.downloads.DownloadState.COMPLETED
                        val isMovieDownloading = movieDownloadJob?.state?.isActive == true
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .then(downloadTap)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isMovieSaved -> Color(0xFF10B981).copy(alpha = 0.24f)
                                        isMovieDownloading -> accent.copy(alpha = 0.30f)
                                        else -> accent.copy(alpha = 0.18f)
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        isMovieSaved -> Color(0xFF34D399).copy(alpha = 0.72f)
                                        else -> accent.copy(alpha = 0.52f)
                                    },
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isMovieSaved) Icons.Rounded.Check else Icons.Rounded.Download,
                                contentDescription = if (isMovieSaved) "Saved Offline" else "Download",
                                tint = if (isMovieSaved) Color(0xFF6EE7B7) else Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    if (details.genres.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(details.genres, key = { it.id }) { g ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.07f))
                                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(50))
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = g.name,
                                        color = Color(0xFFE2E8F0),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    if (activeItem.overview.isNotBlank()) {
                        Text(
                            text = activeItem.overview,
                            color = Color(0xFFCBD5E1),
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp
                        )
                    }

                    // Section Tabs
                    val tabs = remember(activeItem.mediaType) {
                        if (activeItem.mediaType == MediaType.TV) {
                            listOf("episodes" to "Episodes", "info" to "Cast & Info", "similar" to "Similar")
                        } else {
                            listOf("info" to "Cast & Info", "similar" to "Similar")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tabs.forEach { (id, label) ->
                            val active = selectedTab == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) Color.White else Color.Transparent)
                                    .clickable { selectedTab = id },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) Color(0xFF020617) else AvoColors.TextSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Tab Content
            if (selectedTab == "episodes" && activeItem.mediaType == MediaType.TV) {
                if (details.seasons.isNotEmpty()) {
                    item(key = "seasonSelector") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(details.seasons, key = { it.seasonNumber }) { s ->
                                    val active = s.seasonNumber == selectedSeason
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) Color.White.copy(alpha = 0.22f) else AvoColors.TileDark)
                                            .border(1.dp, if (active) Color.White.copy(alpha = 0.60f) else AvoColors.GlassBorder, RoundedCornerShape(12.dp))
                                            .clickable { selectedSeason = s.seasonNumber }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = s.name,
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (episodes.isNotEmpty()) {
                                val missingCount = episodes.count { ep ->
                                    val st = episodeJobsMap[ep.episodeNumber]?.state
                                    st == null || st == com.ariful.euthopiar.downloads.DownloadState.FAILED
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (missingCount == 0) Color(0xFF10B981).copy(alpha = 0.20f) else accent.copy(alpha = 0.22f))
                                        .border(
                                            1.dp,
                                            if (missingCount == 0) Color(0xFF34D399).copy(alpha = 0.65f) else accent.copy(alpha = 0.58f),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable(enabled = missingCount > 0 && seasonBatchStatus == null) {
                                            val targets = episodes.distinctBy { "${it.seasonNumber}-${it.episodeNumber}" }.map { ep ->
                                                ServerPickerTarget(
                                                    item = activeItem,
                                                    seasonNumber = ep.seasonNumber,
                                                    episodeNumber = ep.episodeNumber,
                                                    episodeTitle = ep.name
                                                )
                                            }
                                            seasonBatchStatus = "Queuing…"
                                            dlEngine.enqueueSeasonBatch(targets, repository) { done, total ->
                                                seasonBatchStatus = if (total == 0 || done >= total) null else "$done/$total"
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (missingCount == 0) Icons.Rounded.Check else Icons.Rounded.Download,
                                        contentDescription = "Download Season",
                                        tint = if (missingCount == 0) Color(0xFF6EE7B7) else Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = seasonBatchStatus ?: if (missingCount == 0) "Saved" else "Season ($missingCount)",
                                        color = if (missingCount == 0) Color(0xFF6EE7B7) else Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isLoadingSeason && episodes.isNotEmpty()) {
                    item(key = "seasonWatchedBar") {
                        val distinctEps = episodes.distinctBy { "${it.seasonNumber}-${it.episodeNumber}" }
                        val watchedCount = distinctEps.count {
                            prefs.episodeWatchedKey(activeItem.id, it.seasonNumber, it.episodeNumber) in watchedKeys
                        }
                        val allWatched = watchedCount == distinctEps.size
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$watchedCount / ${distinctEps.size} watched",
                                color = if (allWatched) Color(0xFF6EE7B7) else AvoColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (allWatched) "Reset Season" else "Mark Season Watched",
                                color = if (allWatched) AvoColors.TextSecondary else Color(0xFF6EE7B7),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (allWatched) Color.White.copy(alpha = 0.08f) else Color(0x2210B981))
                                    .border(
                                        1.dp,
                                        if (allWatched) Color.White.copy(alpha = 0.16f) else Color(0x5534D399),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable {
                                        watchedKeys = prefs.markSeasonWatched(
                                            mediaId = activeItem.id,
                                            season = selectedSeason,
                                            episodeNumbers = distinctEps.map { it.episodeNumber },
                                            watched = !allWatched
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (isLoadingSeason) {
                    items(4) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .height(96.dp)
                        )
                    }
                } else if (episodes.isEmpty()) {
                    item(key = "noEpisodes") {
                        Text(
                            text = "Episodes unavailable for this season.",
                            color = AvoColors.TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(
                        items = episodes.distinctBy { "${it.seasonNumber}-${it.episodeNumber}" },
                        key = { "ep-${it.seasonNumber}-${it.episodeNumber}" },
                        contentType = { "episode" }
                    ) { ep ->
                        val epWatched = prefs.episodeWatchedKey(activeItem.id, ep.seasonNumber, ep.episodeNumber) in watchedKeys
                        EpisodeCardRow(
                            episode = ep,
                            downloadJob = episodeJobsMap[ep.episodeNumber],
                            isWatched = epWatched,
                            onToggleWatched = {
                                watchedKeys = prefs.toggleEpisodeWatched(activeItem.id, ep.seasonNumber, ep.episodeNumber)
                            },
                            onPlay = {
                                onSelectTargetToPlay(
                                    ServerPickerTarget(
                                        item = activeItem,
                                        seasonNumber = ep.seasonNumber,
                                        episodeNumber = ep.episodeNumber,
                                        episodeTitle = ep.name
                                    )
                                )
                            },
                            onDownload = {
                                onDownloadTarget(
                                    ServerPickerTarget(
                                        item = activeItem,
                                        seasonNumber = ep.seasonNumber,
                                        episodeNumber = ep.episodeNumber,
                                        episodeTitle = ep.name
                                    )
                                )
                            }
                        )
                    }
                }
            } else if (selectedTab == "info") {
                if (details.cast.isNotEmpty()) {
                    item(key = "castSection") {
                        Column(
                            modifier = Modifier.padding(top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Top Cast",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(details.cast.distinctBy { it.id }, key = { it.id }) { member ->
                                    Column(
                                        modifier = Modifier.width(88.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(CircleShape)
                                                .background(AvoColors.TileDark)
                                                .border(1.dp, AvoColors.GlassBorder, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ResilientTmdbImage(
                                                primaryPath = member.profilePath,
                                                size = "w185",
                                                serverBaseUrl = serverBase,
                                                contentDescription = member.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                                fallbackContent = {
                                                    Icon(Icons.Rounded.Person, null, tint = AvoColors.TextSecondary, modifier = Modifier.size(28.dp))
                                                }
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = member.name,
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (member.character.isNotBlank()) {
                                            Text(
                                                text = member.character,
                                                color = AvoColors.TextSecondary,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "extraInfoCard") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Title Info", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        InfoLine("Type", if (activeItem.mediaType == MediaType.TV) "TV Series" else "Feature Movie")
                        if (activeItem.releaseDate.isNotBlank()) InfoLine("Release", activeItem.releaseDate)
                        details.status?.takeIf { it.isNotBlank() }?.let { InfoLine("Status", it) }
                        activeItem.imdbId?.takeIf { it.isNotBlank() }?.let { InfoLine("IMDb ID", it) }
                        InfoLine("Language", activeItem.originalLanguage.uppercase())
                    }
                }
            } else {
                item(key = "similarSection") {
                    Column(
                        modifier = Modifier.padding(top = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (details.similar.isEmpty() && !isLoadingDetails) {
                            Text(
                                text = "No similar recommendations available.",
                                color = AvoColors.TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(details.similar.distinctBy { "${it.mediaType.value}-${it.id}" }, key = { "sim-${it.mediaType.value}-${it.id}" }) { sim ->
                                    PosterMediaCard(
                                        item = sim,
                                        isInWatchlist = isInWatchlist(sim),
                                        onCardClick = { onOpenSimilar(sim) },
                                        onQuickPlay = { onSelectTargetToPlay(ServerPickerTarget(sim)) },
                                        onToggleWatchlist = { onToggleWatchlist(sim) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Euthopiar-exact dark atmospheric logo loading overlay with smooth flight into detail page logo
        if (splashPhase != "GONE") {
            val openP = splashOpenProgress.value
            val closeP = splashCloseProgress.value
            val bgAlpha = (openP * (1f - closeP)).coerceIn(0f, 1f)
            val screenBg = Color(0xFF000000)

            val breatheTransition = rememberInfiniteTransition(label = "EuthopiarLogoBreathe")
            val breatheAlpha by breatheTransition.animateFloat(
                initialValue = 0.82f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1400, easing = EaseInOutCubic),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "EuthopiarBreatheAlpha"
            )
            val breatheScale by breatheTransition.animateFloat(
                initialValue = 0.985f,
                targetValue = 1.015f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1400, easing = EaseInOutCubic),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "EuthopiarBreatheScale"
            )

            val startRect = overlayLogoAnchorBounds
            val endRect = detailLogoBoundsInRoot
            val hasValidFlightBounds = startRect != null && endRect != null &&
                startRect.width > 1f && startRect.height > 1f &&
                endRect.width > 1f && endRect.height > 1f

            // Compute exact center-to-center flight & uniform scale from centered overlay into detail hero logo slot
            val flightTx = if (startRect != null && endRect != null && hasValidFlightBounds) {
                (endRect.left + endRect.width / 2f) - (startRect.left + startRect.width / 2f)
            } else 0f
            val flightTy = if (startRect != null && endRect != null && hasValidFlightBounds) {
                (endRect.top + endRect.height / 2f) - (startRect.top + startRect.height / 2f)
            } else 120f
            val endScale = if (startRect != null && endRect != null && hasValidFlightBounds) {
                minOf(endRect.width / startRect.width, endRect.height / startRect.height).coerceIn(0.4f, 1.2f)
            } else 0.82f

            val openScale = 0.84f + 0.16f * openP
            val openRisePx = (1f - openP) * 40f
            val activeBreatheScale = 1f + (breatheScale - 1f) * (1f - closeP)
            val activeBreatheAlpha = 1f - (1f - breatheAlpha) * (1f - closeP)
            val flyingLogoAlpha = if (hasValidFlightBounds) {
                (openP * activeBreatheAlpha * (1f - ((closeP - 0.88f) / 0.12f).coerceIn(0f, 1f))).coerceIn(0f, 1f)
            } else {
                (openP * activeBreatheAlpha * (1f - closeP)).coerceIn(0f, 1f)
            }
            val currentScale = openScale * activeBreatheScale * (1f + (endScale - 1f) * closeP)
            val currentTx = flightTx * closeP
            val currentTy = openRisePx + flightTy * closeP

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(20f)
                    .clickable(enabled = splashPhase == "HOLD") {
                        splashPhase = "CLOSING"
                    },
                contentAlignment = Alignment.Center
            ) {
                // Layer 1: Pure dark AMOLED background + dimmed atmospheric poster + scrims (fades out on close)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = bgAlpha }
                        .background(screenBg)
                ) {
                    val ambientPath = activeItem.posterPath ?: activeItem.backdropPath
                    if (!ambientPath.isNullOrBlank()) {
                        ResilientTmdbImage(
                            primaryPath = ambientPath,
                            size = "w780",
                            serverBaseUrl = serverBase,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            showShimmerWhileLoading = false,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 0.14f }
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to screenBg.copy(alpha = 0.84f),
                                        0.55f to screenBg.copy(alpha = 0.94f),
                                        1.0f to screenBg
                                    )
                                )
                        )
                    }
                    // Subtle optical white radial glow behind center logo
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(width = 320.dp, height = 148.dp)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.05f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                // Layer 2: Fixed non-transformed anchor measuring exact centered logo box in root coordinates
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            if (splashPhase == "HOLD") {
                                val b = coords.boundsInRoot()
                                if (b.width > 1f && b.height > 1f) {
                                    overlayLogoAnchorBounds = b
                                }
                            }
                        }
                        .graphicsLayer {
                            alpha = flyingLogoAlpha
                            scaleX = currentScale
                            scaleY = currentScale
                            translationX = currentTx
                            translationY = currentTy
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (logoCandidates.isNotEmpty()) {
                        ResilientUrlImage(
                            urls = logoCandidates,
                            contentDescription = activeItem.title,
                            contentScale = ContentScale.Fit,
                            alignment = BiasAlignment(horizontalBias = -closeP, verticalBias = 0f),
                            onImageLoaded = { splashLogoRendered = true },
                            modifier = Modifier
                                .height(66.dp)
                                .widthIn(max = 264.dp),
                            loadingContent = {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Text(
                                        text = activeItem.title,
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 24.dp)
                                    )
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White.copy(alpha = 0.78f),
                                        trackColor = Color.White.copy(alpha = 0.14f)
                                    )
                                }
                            },
                            fallbackContent = {
                                Text(
                                    text = activeItem.title,
                                    color = Color.White,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                            }
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = activeItem.title,
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                            if (isLoadingDetails && splashPhase == "HOLD") {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White.copy(alpha = 0.78f),
                                    trackColor = Color.White.copy(alpha = 0.14f)
                                )
                            }
                        }
                    }
                }

                // Layer 3: Persistent escapable Back button during slow metadata loads (fades out on close)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .graphicsLayer { alpha = bgAlpha }
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xD90A0D16))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeCardRow(
    episode: Episode,
    downloadJob: com.ariful.euthopiar.downloads.DownloadJob? = null,
    isWatched: Boolean = false,
    onToggleWatched: () -> Unit = {},
    onPlay: () -> Unit,
    onDownload: () -> Unit = {}
) {
    val accent = LocalAccentColor.current
    val tapMod = rememberSpringTapModifier(onClick = onPlay, scaleDown = 0.98f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .then(tapMod)
            .clip(RoundedCornerShape(16.dp))
            .background(AvoColors.TileDark)
            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(122.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0A0D16)),
            contentAlignment = Alignment.Center
        ) {
            ResilientTmdbImage(
                primaryPath = episode.stillPath,
                size = "w500",
                contentDescription = episode.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                fallbackContent = {
                    Icon(Icons.Rounded.Tv, null, tint = AvoColors.TextMuted, modifier = Modifier.size(22.dp))
                }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "E${episode.episodeNumber}",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (isWatched) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xD9065F46))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "WATCHED",
                        color = Color(0xFF6EE7B7),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            if (downloadJob != null) {
                val isDone = downloadJob.state == com.ariful.euthopiar.downloads.DownloadState.COMPLETED
                val pct = (downloadJob.progressFraction * 100f).toInt().coerceIn(0, 99)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isDone) Color(0xD9065F46) else Color(0xCC0F172A))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isDone) "OFFLINE" else if (downloadJob.state.isActive) "$pct%" else downloadJob.state.label.uppercase(),
                        color = if (isDone) Color(0xFF6EE7B7) else Color(0xFF93C5FD),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episode.name,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (episode.overview.isNotBlank()) {
                Text(
                    text = episode.overview,
                    color = AvoColors.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            val meta = listOfNotNull(
                episode.runtime?.let { "${it}m" },
                episode.airDate.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = AvoColors.TextMuted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .then(rememberSpringTapModifier(onClick = onToggleWatched, scaleDown = 0.88f))
                    .clip(CircleShape)
                    .background(if (isWatched) Color(0xFF10B981).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                    .border(
                        1.dp,
                        if (isWatched) Color(0xFF34D399).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isWatched) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                    contentDescription = if (isWatched) "Watched" else "Mark Watched",
                    tint = if (isWatched) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp)
                )
            }
            val epSaved = downloadJob?.state == com.ariful.euthopiar.downloads.DownloadState.COMPLETED
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .then(rememberSpringTapModifier(onClick = onDownload, scaleDown = 0.88f))
                    .clip(CircleShape)
                    .background(if (epSaved) Color(0xFF10B981).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                    .border(1.dp, if (epSaved) Color(0xFF34D399).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (epSaved) Icons.Rounded.Check else Icons.Rounded.Download,
                    contentDescription = if (epSaved) "Saved Offline" else "Download Episode",
                    tint = if (epSaved) Color(0xFF6EE7B7) else Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, "Play Episode", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DetailMetaBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.7f))
            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = Color(0xFFE2E8F0),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = AvoColors.TextSecondary, fontSize = 12.5.sp)
        Text(value, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
