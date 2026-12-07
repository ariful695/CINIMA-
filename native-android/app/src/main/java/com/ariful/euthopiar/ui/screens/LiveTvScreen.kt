package com.ariful.euthopiar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsCricket
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.LiveChannel
import com.ariful.euthopiar.data.LiveEventItem
import com.ariful.euthopiar.ui.components.CarouselRowHeader
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private data class LiveCat(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val orbColor: Color
)

private val LIVE_CATEGORIES = listOf(
    LiveCat("All", "All Live", Icons.Rounded.LiveTv, Color(0xFF3B82F6)),
    LiveCat("Sports", "Sports", Icons.Rounded.LocalFireDepartment, Color(0xFFE50914)),
    LiveCat("Cricket", "Cricket", Icons.Rounded.SportsCricket, Color(0xFF10B981)),
    LiveCat("Football", "Football", Icons.Rounded.SportsSoccer, Color(0xFF0EA5E9)),
    LiveCat("News", "News", Icons.Rounded.Newspaper, Color(0xFF06B6D4)),
    LiveCat("Entertainment", "Entertainment", Icons.Rounded.LiveTv, Color(0xFF8B5CF6)),
    LiveCat("Movies", "Movies", Icons.Rounded.Movie, Color(0xFFF59E0B)),
    LiveCat("Kids", "Kids", Icons.Rounded.ChildCare, Color(0xFF14B8A6)),
    LiveCat("Music", "Music", Icons.Rounded.MusicNote, Color(0xFFEC4899)),
    LiveCat("Bangla", "Bangla", Icons.Rounded.Public, Color(0xFF22C55E)),
    LiveCat("India", "India", Icons.Rounded.Public, Color(0xFFF97316)),
    LiveCat("Favorites", "Favorites", Icons.Rounded.Favorite, Color(0xFFEF4444))
)

@Composable
fun LiveTvScreen(
    repository: AvoRepository,
    listState: LazyListState,
    favoriteChannelIds: Set<String>,
    onToggleFavoriteChannel: (String) -> Unit,
    onPlayLiveChannel: (LiveChannel) -> Unit
) {
    val accent = LocalAccentColor.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var channels by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var events by remember { mutableStateOf<List<LiveEventItem>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var resolvingId by remember { mutableStateOf<String?>(null) }

    fun loadLive() {
        scope.launch {
            isLoading = true
            coroutineScope {
                val chDef = async { repository.getLiveChannels() }
                val evDef = async { repository.getLiveEvents() }
                channels = chDef.await()
                events = evDef.await()
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadLive()
    }

    val filteredChannels = remember(channels, selectedCategory, searchQuery, favoriteChannelIds) {
        val q = searchQuery.trim().lowercase()
        channels.filter { ch ->
            val catOk = when (selectedCategory) {
                "All" -> true
                "Favorites" -> favoriteChannelIds.contains(ch.id)
                else -> {
                    val hay = "${ch.group} ${ch.name} ${ch.playlistName}".lowercase()
                    hay.contains(selectedCategory.lowercase())
                }
            }
            val queryOk = q.isBlank() || ch.name.lowercase().contains(q) || ch.group.lowercase().contains(q)
            catOk && queryOk
        }
    }

    fun launchChannel(ch: LiveChannel) {
        if (ch.streamUrl.isNotBlank() && !ch.streamUrl.startsWith("stremio-lazy://")) {
            onPlayLiveChannel(ch)
            return
        }
        scope.launch {
            resolvingId = ch.id
            val (resolvedUrl, resolvedHeaders) = repository.resolveLiveStream(ch.id)
            resolvingId = null
            if (!resolvedUrl.isNullOrBlank()) {
                onPlayLiveChannel(
                    ch.copy(
                        streamUrl = resolvedUrl,
                        headers = if (resolvedHeaders.isNotEmpty()) resolvedHeaders else ch.headers
                    )
                )
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.BgDark),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "liveHeader") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Text(
                                text = "Live TV & Sports",
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text(
                            text = "${channels.size} live streams available",
                            color = AvoColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { loadLive() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh Channels",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Channel Search Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = AvoColors.TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text("Search live channels, sports, news...", color = AvoColors.TextMuted, fontSize = 13.5.sp)
                            }
                            inner()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (events.isNotEmpty()) {
            item(key = "liveEvents") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CarouselRowHeader(title = "Live Sports Events")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(events, key = { it.id }) { ev ->
                            val tapMod = rememberSpringTapModifier(onClick = {
                                val targetId = ev.channelId ?: return@rememberSpringTapModifier
                                scope.launch {
                                    resolvingId = targetId
                                    val (u, hdrs) = repository.resolveLiveStream(targetId)
                                    resolvingId = null
                                    if (!u.isNullOrBlank()) {
                                        onPlayLiveChannel(
                                            LiveChannel(
                                                id = targetId,
                                                name = ev.title,
                                                group = ev.category,
                                                logo = ev.imageUrl,
                                                streamUrl = u,
                                                headers = hdrs
                                            )
                                        )
                                    }
                                }
                            })
                            Box(
                                modifier = Modifier
                                    .width(232.dp)
                                    .height(126.dp)
                                    .then(tapMod)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AvoColors.TileDark)
                                    .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                            ) {
                                if (!ev.imageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(ev.imageUrl).crossfade(true).build(),
                                        contentDescription = ev.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.88f))
                                            )
                                        )
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(accent)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = ev.category.uppercase(),
                                        color = Color.White,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                Text(
                                    text = ev.title,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Category Tiles Strip matching .liquid-cat-tile in index.css
        item(key = "liveCats") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(LIVE_CATEGORIES, key = { it.id }) { cat ->
                    val selected = selectedCategory == cat.id
                    val tapMod = rememberSpringTapModifier(onClick = { selectedCategory = cat.id })
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .then(tapMod)
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (selected) Color(0xFF1C2338) else AvoColors.TileDark)
                            .border(
                                1.2.dp,
                                if (selected) accent else AvoColors.GlassBorder,
                                RoundedCornerShape(13.dp)
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(cat.orbColor.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = null,
                                tint = cat.orbColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = cat.label,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (isLoading && channels.isEmpty()) {
            items(6) {
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(74.dp)
                )
            }
        } else if (filteredChannels.isEmpty()) {
            item(key = "emptyLive") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No channels found in this category.",
                        color = AvoColors.TextSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            items(filteredChannels.take(160), key = { it.id }) { ch ->
                val isFav = favoriteChannelIds.contains(ch.id)
                val isResolving = resolvingId == ch.id
                val tapMod = rememberSpringTapModifier(onClick = { launchChannel(ch) }, scaleDown = 0.98f)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .then(tapMod)
                        .clip(RoundedCornerShape(16.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A0D16))
                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!ch.logo.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(ch.logo).crossfade(true).build(),
                                contentDescription = ch.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.LiveTv,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ch.name,
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accent.copy(alpha = 0.2f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "LIVE",
                                    color = accent,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Text(
                                text = ch.group,
                                color = AvoColors.TextSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { onToggleFavoriteChannel(ch.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFav) accent else AvoColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isResolving) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Watch",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
