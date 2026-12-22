package com.ariful.euthopiar.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onOpenSimilar: (MediaItem) -> Unit
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current

    var details by remember(seedItem.id, seedItem.mediaType) {
        mutableStateOf(MediaDetails(item = seedItem))
    }
    var resolvedLogoUrls by remember(seedItem.id, seedItem.mediaType) {
        mutableStateOf(repository.getCachedMediaLogoUrls(seedItem.id, seedItem.mediaType, seedItem.imdbId))
    }
    var isLoadingDetails by remember(seedItem.id, seedItem.mediaType) { mutableStateOf(true) }
    var showSplash by remember(seedItem.id, seedItem.mediaType) { mutableStateOf(true) }
    var splashLogoRendered by remember(seedItem.id, seedItem.mediaType) { mutableStateOf(false) }
    val serverBase = remember(repository) { repository.baseUrl() }

    var selectedTab by remember(seedItem.id, seedItem.mediaType) {
        mutableStateOf(if (seedItem.mediaType == MediaType.TV) "episodes" else "info")
    }
    var selectedSeason by remember(seedItem.id, seedItem.mediaType) {
        mutableIntStateOf(resumeProgress?.seasonNumber ?: 1)
    }
    var episodes by remember(seedItem.id, seedItem.mediaType) { mutableStateOf<List<Episode>>(emptyList()) }
    var isLoadingSeason by remember(seedItem.id, seedItem.mediaType) { mutableStateOf(false) }

    // Fetch details and logo candidates in parallel so banners/cards never block on credits/similar
    LaunchedEffect(seedItem.id, seedItem.mediaType) {
        showSplash = true
        splashLogoRendered = false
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
                            selectedSeason = fetched.seasons.first().seasonNumber
                        }
                    }
                    val merged = repository.getCachedMediaLogoUrls(
                        seedItem.id,
                        seedItem.mediaType,
                        fetched.item.imdbId ?: seedItem.imdbId
                    )
                    if (merged.isNotEmpty()) {
                        resolvedLogoUrls = (quickLogos + merged).distinct()
                    } else if (!fetched.logoUrl.isNullOrBlank()) {
                        resolvedLogoUrls = AvoRepository.buildLogoImageCandidates(
                            listOf(fetched.logoUrl!!),
                            fetched.item.imdbId ?: seedItem.imdbId,
                            serverBase
                        )
                    }
                }
            }
        } finally {
            isLoadingDetails = false
        }
    }

    // Dismiss cinematic logo splash once the logo image has rendered cleanly (or after a short safety timeout)
    LaunchedEffect(seedItem.id, seedItem.mediaType, splashLogoRendered, isLoadingDetails) {
        if (!showSplash) return@LaunchedEffect
        if (splashLogoRendered) {
            delay(460L)
            showSplash = false
        } else if (!isLoadingDetails) {
            delay(if (resolvedLogoUrls.isNotEmpty()) 950L else 420L)
            showSplash = false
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
        activeItem.imdbId,
        primaryPlayTarget.seasonNumber,
        primaryPlayTarget.episodeNumber,
        isLoadingSeason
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
            StreamingPlaybackCacheManager.prebufferResumeMomentAsync(
                context = context,
                rawUrl = captured.url,
                headers = captured.headers,
                resumeMs = maxOf(primaryPlayTarget.effectiveInitialTimeMs, captured.resumePosMs),
                durationMs = captured.durationMs
            )
            return@LaunchedEffect
        }
        triggerAutoplayPrefetch(repository, primaryPlayTarget, preferredQuality)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.VoidBlack)
    ) {
        LazyColumn(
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
                        modifier = Modifier.fillMaxSize(),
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

                    // Bottom Scrim
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        AvoColors.VoidBlack.copy(alpha = 0.72f),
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

                    // Bottom Hero Title / Logo
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        val detailLogoRubber = Modifier.elasticLogoRubber("${activeItem.mediaType.value}:${activeItem.id}")
                        if (logoCandidates.isNotEmpty()) {
                            ResilientUrlImage(
                                urls = logoCandidates,
                                contentDescription = activeItem.title,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                modifier = detailLogoRubber
                                    .height(76.dp)
                                    .widthIn(max = 264.dp)
                                    .padding(bottom = 10.dp),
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
                                modifier = detailLogoRubber.padding(bottom = 8.dp)
                            )
                        }

                        if (!details.tagline.isNullOrBlank()) {
                            Text(
                                text = details.tagline!!,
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
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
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
                                .padding(horizontal = 16.dp),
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

                        val downloadTap = rememberSpringTapModifier(
                            onClick = { onDownloadTarget(primaryPlayTarget) },
                            scaleDown = 0.9f
                        )
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .then(downloadTap)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.18f))
                                .border(1.dp, accent.copy(alpha = 0.52f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download",
                                tint = Color.White,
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
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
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
                    items(episodes.distinctBy { "${it.seasonNumber}-${it.episodeNumber}" }, key = { "ep-${it.seasonNumber}-${it.episodeNumber}" }) { ep ->
                        EpisodeCardRow(
                            episode = ep,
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
                        if (!details.status.isNullOrBlank()) InfoLine("Status", details.status!!)
                        if (!activeItem.imdbId.isNullOrBlank()) InfoLine("IMDb ID", activeItem.imdbId!!)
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

        // Euthopiar Cinematic Logo Reveal Overlay (tappable to dismiss immediately)
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(280))
        ) {
            val splashScale = remember(seedItem.id, seedItem.mediaType) { Animatable(0.90f) }
            LaunchedEffect(showSplash, seedItem.id) {
                if (showSplash) {
                    splashScale.animateTo(
                        targetValue = 1.0f,
                        animationSpec = tween(durationMillis = 420, easing = EuthopiarMotionTokens.EaseOutQuint)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFA040508))
                    .clickable { showSplash = false },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(320.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(accent.copy(alpha = 0.14f), Color.Transparent)
                            )
                        )
                )
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = splashScale.value
                        scaleY = splashScale.value
                    },
                    contentAlignment = Alignment.Center
                ) {
                    if (logoCandidates.isNotEmpty()) {
                        ResilientUrlImage(
                            urls = logoCandidates,
                            contentDescription = activeItem.title,
                            contentScale = ContentScale.Fit,
                            onImageLoaded = { splashLogoRendered = true },
                            modifier = Modifier
                                .height(104.dp)
                                .widthIn(max = 280.dp),
                            loadingContent = {
                                Text(
                                    text = activeItem.title,
                                    color = Color.White.copy(alpha = 0.42f),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 28.dp)
                                )
                            },
                            fallbackContent = {
                                Text(
                                    text = activeItem.title,
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 28.dp)
                                )
                            }
                        )
                    } else {
                        Text(
                            text = activeItem.title,
                            color = Color.White.copy(alpha = if (isLoadingDetails) 0.55f else 1f),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeCardRow(
    episode: Episode,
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
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .then(rememberSpringTapModifier(onClick = onDownload, scaleDown = 0.88f))
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Download, "Download Episode", tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, "Play Episode", tint = Color.White, modifier = Modifier.size(20.dp))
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
