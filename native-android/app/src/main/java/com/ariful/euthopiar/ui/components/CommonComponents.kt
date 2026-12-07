package com.ariful.euthopiar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ariful.euthopiar.R
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.NavTab
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor

@Composable
fun rememberSpringTapModifier(onClick: () -> Unit, scaleDown: Float = 0.95f): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) scaleDown else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 460f),
        label = "tapScale"
    )
    return Modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp)
) {
    val transition = rememberInfiniteTransition(label = "liquidShimmer")
    val translate by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF101420),
            Color(0xFF1B2235),
            Color(0xFF101420)
        ),
        start = Offset(translate, 0f),
        end = Offset(translate + 260f, 180f)
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun CarouselRowHeader(
    title: String,
    subtitle: String? = null,
    rightAction: (@Composable () -> Unit)? = null
) {
    val accent = LocalAccentColor.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                )
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = AvoColors.TextSecondary,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(start = 14.dp, top = 2.dp)
                )
            }
        }
        if (rightAction != null) {
            rightAction()
        }
    }
}

@Composable
fun PosterMediaCard(
    item: MediaItem,
    isInWatchlist: Boolean,
    onCardClick: () -> Unit,
    onQuickPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    width: Dp = 142.dp
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val posterUrl = AvoRepository.tmdbImageUrl(item.posterPath ?: item.backdropPath, "w500")
    val tapMod = rememberSpringTapModifier(onClick = onCardClick, scaleDown = 0.96f)

    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(2f / 3f)
            .then(tapMod)
            .shadow(10.dp, RoundedCornerShape(16.dp), spotColor = Color.Black)
            .clip(RoundedCornerShape(16.dp))
            .background(AvoColors.CardDark)
            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
    ) {
        if (posterUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(posterUrl)
                    .crossfade(220)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF192033), Color(0xFF0A0D16))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Bottom subtle contrast gradient for badges
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
        )

        // Top-left rating badge
        if (item.voteAverage > 0.0) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = AvoColors.ImdbYellow,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = String.format("%.1f", item.voteAverage),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Top-right bookmark button
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(7.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.72f))
                .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                .clickable { onToggleWatchlist() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isInWatchlist) Icons.Rounded.Check else Icons.Rounded.Bookmark,
                contentDescription = null,
                tint = if (isInWatchlist) AvoColors.Emerald else Color.White,
                modifier = Modifier.size(14.dp)
            )
        }

        // Bottom quick-play circle
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.92f))
                .clickable { onQuickPlay() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun LandscapeContinueCard(
    progress: WatchProgressItem,
    onResume: () -> Unit,
    onRemove: () -> Unit
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val imageUrl = AvoRepository.tmdbImageUrl(progress.backdropPath ?: progress.posterPath, "w780")
    val ratio = if (progress.durationSec > 0) {
        (progress.currentTimeSec.toFloat() / progress.durationSec.toFloat()).coerceIn(0.05f, 1f)
    } else 0.15f
    val tapMod = rememberSpringTapModifier(onClick = onResume, scaleDown = 0.96f)

    Column(
        modifier = Modifier
            .width(248.dp)
            .then(tapMod)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(AvoColors.CardDark)
                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(imageUrl).crossfade(200).build(),
                    contentDescription = progress.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
            )

            // Type / S·E badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (progress.mediaType == MediaType.TV) Icons.Rounded.Tv else Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (progress.mediaType == MediaType.TV) {
                        "S${progress.seasonNumber ?: 1} · E${progress.episodeNumber ?: 1}"
                    } else "Movie",
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Remove X button
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.75f))
                    .clickable { onRemove() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Center play icon
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.7f))
                    .border(1.2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Resume",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Progress bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.2f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio)
                        .background(accent)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 2.dp, end = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = progress.title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (progress.durationSec > 0) {
                val remMin = ((progress.durationSec - progress.currentTimeSec).coerceAtLeast(60L) / 60L)
                Text(
                    text = "${remMin}m left",
                    color = AvoColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
fun FloatingMobileTopBar(
    scrolled: Boolean,
    onLogoClick: () -> Unit,
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit
) {
    val bgModifier = if (scrolled) {
        Modifier
            .background(Color(0xF207090E))
            .border(0.5.dp, Color.White.copy(alpha = 0.08f))
    } else {
        Modifier.background(
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.32f), Color.Transparent)
            )
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(bgModifier)
            .statusBarsPadding()
            .height(58.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.clickable { onLogoClick() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.avoplay_logo),
                contentDescription = "AVOPLAY",
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E1424))
            )
            Text(
                text = "AVOPLAY",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.2.sp
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xE00D1220))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    .clickable { onSearchClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFA5B4FC), Color(0xFF7DD3FC), Color(0xFFC4B5FD))
                        )
                    )
                    .border(1.8.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                    .clickable { onProfileClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = "Profile & Settings",
                    tint = Color(0xFF1E1B4B),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

private data class DockEntry(
    val tab: NavTab,
    val label: String,
    val icon: ImageVector
)

private val DOCK_ENTRIES = listOf(
    DockEntry(NavTab.HOME, "Home", Icons.Rounded.Home),
    DockEntry(NavTab.ANIME, "Anime", Icons.Rounded.LocalFireDepartment),
    DockEntry(NavTab.MUSIC, "Music", Icons.Rounded.MusicNote),
    DockEntry(NavTab.LIVE, "Live TV", Icons.Rounded.LiveTv),
    DockEntry(NavTab.SETTINGS, "Settings", Icons.Rounded.Settings)
)

@Composable
fun FloatingBottomDock(
    visible: Boolean,
    activeTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = spring(stiffness = 350f, dampingRatio = 0.8f)
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = spring(stiffness = 350f, dampingRatio = 0.85f)
        ) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .height(62.dp)
                .shadow(18.dp, RoundedCornerShape(18.dp), spotColor = Color.Black)
                .clip(RoundedCornerShape(18.dp))
                .background(AvoColors.DockBg)
                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DOCK_ENTRIES.forEach { entry ->
                val isSelected = activeTab == entry.tab
                val tapMod = rememberSpringTapModifier(
                    onClick = { onSelectTab(entry.tab) },
                    scaleDown = 0.92f
                )
                val bgColor = if (isSelected) Color.White else Color.Transparent
                val fgColor = if (isSelected) Color(0xFF020617) else Color(0xFF94A3B8)

                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .then(tapMod)
                        .clip(RoundedCornerShape(13.dp))
                        .background(bgColor)
                        .padding(horizontal = if (isSelected) 13.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = entry.label,
                        tint = fgColor,
                        modifier = Modifier.size(21.dp)
                    )
                    AnimatedVisibility(visible = isSelected) {
                        Text(
                            text = entry.label,
                            color = Color(0xFF020617),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GenreChipsRow(
    genres: List<com.ariful.euthopiar.data.Genre>,
    selectedId: Int,
    onSelect: (Int) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(genres, key = { it.id }) { genre ->
            val selected = genre.id == selectedId
            val tapMod = rememberSpringTapModifier(onClick = { onSelect(genre.id) }, scaleDown = 0.95f)
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .then(tapMod)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f))
                    .border(
                        1.dp,
                        if (selected) Color.White.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.10f),
                        RoundedCornerShape(50)
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = genre.name,
                    color = if (selected) Color.White else Color(0xFFCBD5E1),
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}
