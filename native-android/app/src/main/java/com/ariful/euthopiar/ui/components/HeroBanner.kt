package com.ariful.euthopiar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.ui.theme.AvoColors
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
        ShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(460.dp),
            shape = RoundedCornerShape(0.dp)
        )
        return
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val heroLogos = remember { mutableStateMapOf<String, String?>() }

    // Auto-rotate slides every 7 seconds like web HomeScreen.tsx
    LaunchedEffect(slides.size, pagerState.currentPage) {
        if (slides.size <= 1) return@LaunchedEffect
        delay(7000L)
        val next = (pagerState.currentPage + 1) % slides.size
        pagerState.animateScrollToPage(next)
    }

    val currentItem = slides[pagerState.currentPage.coerceIn(slides.indices)]
    val heroKey = "${currentItem.mediaType.value}:${currentItem.id}"

    LaunchedEffect(heroKey) {
        if (!heroLogos.containsKey(heroKey)) {
            heroLogos[heroKey] = repository.getMediaLogoUrl(
                currentItem.id,
                currentItem.mediaType,
                currentItem.imdbId
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(470.dp)
            .background(AvoColors.VoidBlack)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val slide = slides[page]
            val artUrl = AvoRepository.tmdbImageUrl(slide.posterPath ?: slide.backdropPath, "w780")
            Box(modifier = Modifier.fillMaxSize()) {
                if (artUrl != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(artUrl).crossfade(320).build(),
                        contentDescription = slide.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Top & Bottom cinema contrast scrims matching HomeScreen.tsx
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)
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
                            AvoColors.VoidBlack.copy(alpha = 0.65f),
                            AvoColors.VoidBlack
                        )
                    )
                )
        )

        // Hero Overlay Content
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            AnimatedContent(
                targetState = currentItem,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 12 }) togetherWith fadeOut(tween(180))
                },
                label = "heroInfo"
            ) { item ->
                val logoUrl = heroLogos["${item.mediaType.value}:${item.id}"]
                Column {
                    if (!logoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(logoUrl)
                                .decoderFactory(SvgDecoder.Factory())
                                .crossfade(true)
                                .build(),
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.CenterStart,
                            modifier = Modifier
                                .height(72.dp)
                                .widthIn(max = 240.dp)
                                .padding(bottom = 10.dp)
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
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }

                    // Metadata Chips Row (Year · Type · IMDb)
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
                        if (item.voteAverage > 0.0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.68f))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(AvoColors.ImdbYellow)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "IMDb",
                                        color = Color(0xFF020617),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                Text(
                                    text = "${String.format("%.1f", item.voteAverage)}/10",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Primary CTA Row (Play · Details · +)
            val saved = isInWatchlist(currentItem)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val playTap = rememberSpringTapModifier(onClick = { onPlayClick(currentItem) })
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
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
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Play",
                        color = Color(0xFF020617),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val detailTap = rememberSpringTapModifier(onClick = { onDetailsClick(currentItem) })
                Row(
                    modifier = Modifier
                        .height(46.dp)
                        .then(detailTap)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(50))
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Details",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val wlTap = rememberSpringTapModifier(onClick = { onToggleWatchlist(currentItem) })
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .then(wlTap)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape),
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

            // Centered Hero Carousel Dash Indicators
            if (slides.size > 1) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    slides.forEachIndexed { idx, _ ->
                        val active = idx == pagerState.currentPage
                        val dashWidth by animateDpAsState(
                            targetValue = if (active) 28.dp else 18.dp,
                            animationSpec = tween(220),
                            label = "dashWidth"
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .width(dashWidth)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (active) Color.White else Color.White.copy(alpha = 0.30f)
                                )
                                .clickable {
                                    scope.launch { pagerState.animateScrollToPage(idx) }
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
