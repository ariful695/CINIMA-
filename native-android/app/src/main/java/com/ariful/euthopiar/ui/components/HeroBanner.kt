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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tv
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.imageLoader
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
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
    onToggleWatchlist: (MediaItem) -> Unit
) {
    if (slides.isEmpty()) {
        HeroBannerLoadingSkeleton()
        return
    }

    val accent = LocalAccentColor.current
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

    // Pre-fetch logos for ALL hero slides and warm Coil's memory cache so clicking any banner shows its logo instantaneously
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
        (screenHeightDp * 0.60f).coerceIn(430f, 540f).dp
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
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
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
                            val sc = 1f + absOff * 0.20f
                            scaleX = sc
                            scaleY = sc
                            translationX = pageOffset * size.width * 0.09f
                            alpha = (1f - smoothOff * 0.35f).coerceIn(0.42f, 1f)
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

        // Multi-layer Obsidian Cinema Scrims
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight * 0.64f)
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

        // Hero Overlay Content with smooth continuous parallax and depth fade following swipe
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .graphicsLayer {
                    val off = pagerState.currentPageOffsetFraction.coerceIn(-1f, 1f)
                    val absOff = kotlin.math.abs(off)
                    val damped = (-off * 52f).coerceIn(-52f, 52f)
                    translationX = damped
                    val scale = 1f - absOff * 0.025f
                    scaleX = scale
                    scaleY = scale
                }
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
                modifier = Modifier.graphicsLayer {
                    val absOff = kotlin.math.abs(pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                    alpha = (1f - absOff * 1.15f).coerceIn(0.22f, 1f)
                },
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

                Column {
                    if (logoCandidates.isNotEmpty()) {
                        ResilientUrlImage(
                            urls = logoCandidates,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.CenterStart,
                            modifier = logoRubberModifier
                                .height(76.dp)
                                .widthIn(max = 250.dp)
                                .padding(bottom = 10.dp),
                            loadingContent = {
                                Text(
                                    text = item.title,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 30.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            fallbackContent = {
                                Text(
                                    text = item.title,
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
                            text = item.title,
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 32.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = logoRubberModifier.padding(bottom = 10.dp)
                        )
                    }

                    // Banner metadata: year and content type only
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val year = item.releaseDate.take(4)
                        if (year.isNotBlank()) {
                            MetaChip(
                                icon = Icons.Rounded.CalendarMonth,
                                text = year
                            )
                        }
                        MetaChip(
                            icon = if (item.mediaType == MediaType.TV) Icons.Rounded.Tv else Icons.Rounded.Movie,
                            text = if (item.mediaType == MediaType.TV) "Series" else "Movie"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val playTap = rememberSpringTapModifier(onClick = { onPlayClick(currentItem) })
            val detailTap = rememberSpringTapModifier(onClick = { onDetailsClick(currentItem) })
            val watchTap = rememberSpringTapModifier(onClick = { onToggleWatchlist(currentItem) })
            val heroSaved = isInWatchlist(currentItem)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .then(playTap)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.White, Color(0xFFE9EEF7))
                            )
                        ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF06070B),
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Play Now",
                        color = Color(0xFF06070B),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Row(
                    modifier = Modifier
                        .height(46.dp)
                        .then(detailTap)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.09f))
                            )
                        )
                        .border(
                            1.dp,
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.48f), Color.White.copy(alpha = 0.14f))
                            ),
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Details",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .then(watchTap)
                        .clip(CircleShape)
                        .background(if (heroSaved) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.11f))
                        .border(
                            1.dp,
                            if (heroSaved) Color.White.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.30f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (heroSaved) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = "My List",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Centered Hero Carousel Dash Indicators (continuously morph with swipe)
            if (slides.size > 1) {
                Spacer(modifier = Modifier.height(14.dp))
                val exactPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (slides.size - 1).toFloat())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    slides.forEachIndexed { idx, _ ->
                        val distance = kotlin.math.abs(exactPage - idx).coerceIn(0f, 1f)
                        val progress = 1f - distance
                        val dashWidth = (16f + 14f * progress).dp
                        val dashAlpha = 0.28f + 0.72f * progress
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .width(dashWidth)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = dashAlpha))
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
private fun MetaChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.68f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFFCBD5E1),
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            color = Color(0xFFF1F5F9),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun HeroBannerLoadingSkeleton() {
    val accent = LocalAccentColor.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val heroHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.60f).coerceIn(430f, 540f).dp
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .background(Color(0xFF0A0D16))
    ) {
        // Subtle ambient cinema backdrop glow matching active accent
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.10f),
                            Color(0xFF141821).copy(alpha = 0.55f),
                            AvoColors.VoidBlack
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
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
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Shimmering Movie/Series Logo Block
            ShimmerBox(
                modifier = Modifier
                    .width(210.dp)
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Match the two metadata chips shown by the loaded hero.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShimmerBox(
                    modifier = Modifier
                        .width(66.dp)
                        .height(26.dp),
                    shape = RoundedCornerShape(10.dp)
                )
                ShimmerBox(
                    modifier = Modifier
                        .width(76.dp)
                        .height(26.dp),
                    shape = RoundedCornerShape(10.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Match the loaded hero's Play and Details actions.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(50)
                )
                ShimmerBox(
                    modifier = Modifier
                        .width(114.dp)
                        .height(46.dp),
                    shape = RoundedCornerShape(50)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 5 Centered Dash Skeletons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(5) { idx ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .width(if (idx == 0) 28.dp else 18.dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = if (idx == 0) 0.25f else 0.12f))
                    )
                }
            }
        }
    }
}

