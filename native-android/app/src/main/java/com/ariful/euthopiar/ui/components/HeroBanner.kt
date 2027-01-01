package com.ariful.euthopiar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.imageLoader
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.CuratedCatalog
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.ui.theme.AvoColors
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HeroCarouselBanner(
    slides: List<MediaItem>,
    repository: AvoRepository,
    isInWatchlist: (MediaItem) -> Boolean,
    onPlayClick: (MediaItem) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    scrollParallaxProvider: () -> Float = { 0f }
) {
    if (slides.isEmpty()) {
        HeroBannerLoadingSkeleton()
        return
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val heroLogos = remember { mutableStateMapOf<String, List<String>>() }
    var pauseAutoRotate by remember { mutableStateOf(false) }

    // Auto-rotate slides every 7 seconds unless user is interacting with the banner or dragging the logo
    LaunchedEffect(slides.size, pagerState.currentPage, pauseAutoRotate, pagerState.isScrollInProgress) {
        if (slides.size <= 1 || pauseAutoRotate || pagerState.isScrollInProgress) return@LaunchedEffect
        delay(7000L)
        val next = (pagerState.currentPage + 1) % slides.size
        pagerState.animateScrollToPage(
            page = next,
            animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
        )
    }

    val currentItem = slides[pagerState.currentPage.coerceIn(slides.indices)]

    // Pre-fetch logos for ALL hero slides and warm Coil's memory cache so switching banners shows its logo cleanly
    LaunchedEffect(slides) {
        slides.forEach { slide ->
            val key = "${slide.mediaType.value}:${slide.id}"
            val cached = repository.getCachedMediaLogoUrls(slide.id, slide.mediaType, slide.imdbId)
            if (cached.isNotEmpty()) {
                heroLogos[key] = cached
            }
        }
        coroutineScope {
            slides.map { slide ->
                async {
                    val key = "${slide.mediaType.value}:${slide.id}"
                    val urls = repository.getMediaLogoUrls(
                        id = slide.id,
                        mediaType = slide.mediaType,
                        imdbId = slide.imdbId,
                        originalLanguage = slide.originalLanguage
                    )
                    if (urls.isNotEmpty()) {
                        heroLogos[key] = urls
                        urls.firstOrNull()?.let { primary ->
                            context.imageLoader.enqueue(
                                ImageRequest.Builder(context)
                                    .data(primary)
                                    .build()
                            )
                        }
                    }
                }
            }.awaitAll()
        }
    }

    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val heroHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.76f).coerceIn(540f, 680f).dp
    }
    val genreMap = remember {
        (CuratedCatalog.TMDB_GENRES + CuratedCatalog.ANIME_GENRES)
            .associate { it.id to it.name }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .background(AvoColors.VoidBlack)
    ) {
        val serverBase = remember(repository) { repository.baseUrl() }
        val pagerFlingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            snapPositionalThreshold = 0.28f,
            snapAnimationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = Spring.StiffnessLow
            )
        )
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            flingBehavior = pagerFlingBehavior,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val slide = slides[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDetailsClick(slide) }
            ) {
                ResilientTmdbImage(
                    primaryPath = slide.posterPath,
                    secondaryPath = slide.backdropPath,
                    size = "w780",
                    serverBaseUrl = serverBase,
                    contentDescription = slide.title,
                    contentScale = ContentScale.Crop,
                    showShimmerWhileLoading = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = (
                                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                ).coerceIn(-1f, 1f)
                            val absOff = kotlin.math.abs(pageOffset)
                            val smoothOff = absOff * absOff * (3f - 2f * absOff)
                            val vertScroll = scrollParallaxProvider().coerceAtLeast(0f)
                            val vertRatio = (vertScroll / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val sc = 1f + absOff * 0.16f + vertRatio * 0.08f
                            scaleX = sc
                            scaleY = sc
                            translationX = pageOffset * size.width * 0.09f
                            translationY = vertScroll * 0.36f
                            alpha = ((1f - smoothOff * 0.35f) * (1f - vertRatio * 0.45f)).coerceIn(0.32f, 1f)
                        },
                    fallbackContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF171B2A), Color(0xFF070910))
                                    )
                                )
                        )
                    }
                )
            }
        }

        // Subtle top legibility scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.52f), Color.Transparent)
                    )
                )
        )

        // Seamless bottom fade into VoidBlack with subtle ambient horizon glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight * 0.62f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0x24121A32),
                            AvoColors.VoidBlack.copy(alpha = 0.62f),
                            AvoColors.VoidBlack.copy(alpha = 0.92f),
                            AvoColors.VoidBlack
                        )
                    )
                )
        )

        // Apple TV Center-Aligned Hero Overlay Content
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .graphicsLayer {
                    val off = pagerState.currentPageOffsetFraction.coerceIn(-1f, 1f)
                    val absOff = kotlin.math.abs(off)
                    val damped = (-off * 48f).coerceIn(-48f, 48f)
                    translationX = damped
                    val scale = 1f - absOff * 0.025f
                    scaleX = scale
                    scaleY = scale
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedContent(
                targetState = pagerState.currentPage.coerceIn(slides.indices),
                transitionSpec = {
                    val forward = targetState > initialState ||
                        (initialState == slides.lastIndex && targetState == 0)
                    val dir = if (forward) 1 else -1
                    (fadeIn(tween(380, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { width ->
                            (width * 0.14f * dir).toInt()
                        } +
                        scaleIn(
                            initialScale = 0.96f,
                            animationSpec = tween(420, easing = FastOutSlowInEasing)
                        )) togetherWith
                        (fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { width ->
                                (-width * 0.10f * dir).toInt()
                            })
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val absOff = kotlin.math.abs(pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                        alpha = (1f - absOff * 1.15f).coerceIn(0.22f, 1f)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDetailsClick(currentItem) },
                label = "heroInfo"
            ) { pageIndex ->
                val item = slides[pageIndex.coerceIn(slides.indices)]
                val itemHeroKey = "${item.mediaType.value}:${item.id}"
                val logoCandidates = remember(heroLogos[itemHeroKey], item.imdbId, serverBase) {
                    val cached = heroLogos[itemHeroKey].orEmpty()
                    if (cached.isNotEmpty()) cached
                    else repository.getCachedMediaLogoUrls(item.id, item.mediaType, item.imdbId)
                }
                val logoRubberModifier = Modifier.elasticLogoRubber(
                    activeKey = itemHeroKey,
                    onPauseAutoRotate = { pauseAutoRotate = it }
                )

                val eyebrowText = when {
                    pageIndex == 0 && item.mediaType == MediaType.TV -> "Featured Series"
                    pageIndex == 0 -> "Featured Premiere"
                    item.voteAverage >= 7.8 -> "Top Rated"
                    item.mediaType == MediaType.TV -> "Popular Series"
                    else -> "Featured Movie"
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Centered frosted eyebrow tag pill (like "Season Finale")
                    Box(
                        modifier = Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.44f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = eyebrowText,
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Centered Logo or Big Editorial Title
                    if (logoCandidates.isNotEmpty()) {
                        ResilientUrlImage(
                            urls = logoCandidates,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.Center,
                            modifier = logoRubberModifier
                                .height(68.dp)
                                .widthIn(max = 310.dp)
                                .padding(bottom = 8.dp),
                            loadingContent = {
                                HeroFallbackTitleText(item.title)
                            },
                            fallbackContent = {
                                HeroFallbackTitleText(item.title)
                            }
                        )
                    } else {
                        HeroFallbackTitleText(
                            title = item.title,
                            modifier = logoRubberModifier.padding(bottom = 8.dp)
                        )
                    }

                    // Centered single-line metadata row (Type · Genre · Year + Badge)
                    val year = item.releaseDate.take(4).takeIf { it.isNotBlank() }
                    val genresText = item.genreIds
                        .mapNotNull { genreMap[it] }
                        .take(2)
                        .joinToString(" · ")
                        .takeIf { it.isNotBlank() }
                    val typeLabel = if (item.mediaType == MediaType.TV) "TV Show" else "Movie"
                    val metaLine = listOfNotNull(typeLabel, genresText, year).joinToString(" · ")

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .padding(horizontal = 5.dp, vertical = 1.5.dp)
                        ) {
                            Text(
                                text = "AV",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.4.sp
                            )
                        }
                        Text(
                            text = metaLine,
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val ratingLabel = if (item.voteAverage > 0.0) {
                            String.format(java.util.Locale.US, "%.1f", item.voteAverage)
                        } else {
                            "HD"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .border(0.8.dp, Color.White.copy(alpha = 0.56f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = ratingLabel,
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Centered CTA Row: Pure White Play Pill + Detached Circular Frosted '+' Watchlist Orb
            val playTap = rememberSpringTapModifier(onClick = { onPlayClick(currentItem) })
            val watchTap = rememberSpringTapModifier(onClick = { onToggleWatchlist(currentItem) })
            val heroSaved = isInWatchlist(currentItem)

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .width(196.dp)
                        .height(50.dp)
                        .then(playTap)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.White, Color(0xFFE0F2FE), Color(0xFFF3E8FF))
                            )
                        )
                        .border(
                            1.dp,
                            Brush.horizontalGradient(
                                listOf(Color.White.copy(alpha = 0.9f), Color(0xFF67E8F9).copy(alpha = 0.55f))
                            ),
                            RoundedCornerShape(50)
                        ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF0A0A0E),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Play",
                        color = Color(0xFF0A0A0E),
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .then(watchTap)
                        .clip(CircleShape)
                        .background(
                            if (heroSaved) Color.White.copy(alpha = 0.28f)
                            else Color.White.copy(alpha = 0.16f)
                        )
                        .border(
                            0.9.dp,
                            if (heroSaved) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.30f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (heroSaved) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = "My List",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Centered Apple TV Pagination Dots (active dot morphs into pill)
            if (slides.size > 1) {
                Spacer(modifier = Modifier.height(14.dp))
                val exactPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (slides.size - 1).toFloat())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    slides.forEachIndexed { idx, _ ->
                        val distance = kotlin.math.abs(exactPage - idx).coerceIn(0f, 1f)
                        val progress = 1f - distance
                        val dotWidth = (6f + 16f * progress).dp
                        val dotAlpha = 0.34f + 0.66f * progress
                        Box(
                            modifier = Modifier
                                .width(dotWidth)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = dotAlpha))
                                .clickable {
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            page = idx,
                                            animationSpec = tween(
                                                durationMillis = 520,
                                                easing = FastOutSlowInEasing
                                            )
                                        )
                                    }
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroFallbackTitleText(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title.uppercase(),
        style = TextStyle(
            color = Color.White,
            fontSize = 38.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 40.sp,
            letterSpacing = (-0.5).sp,
            textAlign = TextAlign.Center,
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.65f),
                offset = Offset(0f, 4f),
                blurRadius = 14f
            )
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.widthIn(max = 310.dp)
    )
}

@Composable
private fun HeroBannerLoadingSkeleton() {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val heroHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.76f).coerceIn(540f, 680f).dp
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .background(Color(0xFF0A0D16))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color(0xFF141821).copy(alpha = 0.52f),
                            AvoColors.VoidBlack
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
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

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ShimmerBox(
                modifier = Modifier
                    .width(104.dp)
                    .height(26.dp),
                shape = RoundedCornerShape(8.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            ShimmerBox(
                modifier = Modifier
                    .width(248.dp)
                    .height(68.dp),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            ShimmerBox(
                modifier = Modifier
                    .width(184.dp)
                    .height(18.dp),
                shape = RoundedCornerShape(8.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .width(196.dp)
                        .height(50.dp),
                    shape = RoundedCornerShape(50)
                )
                ShimmerBox(
                    modifier = Modifier.size(50.dp),
                    shape = CircleShape
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(6) { idx ->
                    Box(
                        modifier = Modifier
                            .width(if (idx == 0) 22.dp else 6.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = if (idx == 0) 0.28f else 0.14f))
                    )
                }
            }
        }
    }
}
