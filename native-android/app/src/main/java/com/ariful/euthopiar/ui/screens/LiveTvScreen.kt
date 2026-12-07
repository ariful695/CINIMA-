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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.ui.text.style.TextAlign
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
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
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
    LiveCat("All", "All", Icons.Rounded.LiveTv, Color(0xFF3B82F6)),
    LiveCat("Sports", "Sports", Icons.Rounded.LocalFireDepartment, Color(0xFFE50914)),
    LiveCat("Cricket", "Cricket", Icons.Rounded.SportsCricket, Color(0xFF10B981)),
    LiveCat("Football", "Football", Icons.Rounded.SportsSoccer, Color(0xFF0EA5E9)),
    LiveCat("News", "News", Icons.Rounded.Newspaper, Color(0xFF06B6D4)),
    LiveCat("Kids", "Kids", Icons.Rounded.ChildCare, Color(0xFF14B8A6)),
    LiveCat("Bangla", "Bangla", Icons.Rounded.Public, Color(0xFF22C55E)),
    LiveCat("India", "India", Icons.Rounded.Public, Color(0xFFF97316)),
    LiveCat("UK", "UK", Icons.Rounded.Public, Color(0xFF8B5CF6)),
    LiveCat("Sony", "SONY", Icons.Rounded.Movie, Color(0xFFF59E0B)),
    LiveCat("Zee", "ZEE5", Icons.Rounded.LiveTv, Color(0xFFEC4899)),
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
    var subTab by remember { mutableStateOf("events") } // events | categories | highlights | settings
    var statusSubFilter by remember { mutableStateOf("All") } // All | Live | Recent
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
            val finalUrl = resolvedUrl.takeIf { !it.isNullOrBlank() }
                ?: ch.streamUrl.takeIf { it.isNotBlank() && !it.startsWith("stremio-lazy://") }
                ?: ch.fallbackUrls.firstOrNull()

            if (!finalUrl.isNullOrBlank()) {
                onPlayLiveChannel(
                    ch.copy(
                        streamUrl = finalUrl,
                        headers = if (resolvedHeaders.isNotEmpty()) resolvedHeaders else ch.headers
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.BgDark)
            .rubberPageOverscroll()
    ) {
        // Top Announcement Banner matching PlayFy TV Screenshot ("📢 PLAYFy TV • Click Here to Join Our Telegram")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF1B2238), Color(0xFF2C1E3C), Color(0xFF1B2238))
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("📢", fontSize = 14.sp)
            Text(
                text = "PLAYFy TV • Click Here to Join Our Telegram Community",
                color = Color(0xFFDFD7FF),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        // Header Row: Title + Favorite toggle + Refresh + Search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = "PLAYFy TV",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, CircleShape)
                        .clickable { loadLive() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, CircleShape)
                        .clickable { selectedCategory = if (selectedCategory == "Favorites") "All" else "Favorites" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selectedCategory == "Favorites") Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorites Filter",
                        tint = if (selectedCategory == "Favorites") Color(0xFFEF4444) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Category Icon Pills Strip matching Screenshot 1 top row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            items(LIVE_CATEGORIES, key = { it.id }) { cat ->
                val selected = selectedCategory == cat.id
                val tapMod = rememberSpringTapModifier(onClick = { selectedCategory = cat.id }, scaleDown = 0.94f)
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .then(tapMod)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) accent else AvoColors.TileDark)
                        .border(
                            1.dp,
                            if (selected) Color.White.copy(alpha = 0.35f) else AvoColors.GlassBorder,
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = cat.icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else cat.orbColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = cat.label,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Sub-Filter Status Pills Bar: [All (N)] · [Live (N)] · [Recent (0)]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "All" to "All (${channels.size})",
                "Live" to "Live (${channels.size.coerceAtMost(8)})",
                "Recent" to "Recent (0)"
            ).forEach { (id, label) ->
                val active = statusSubFilter == id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) Color(0xFF28213B) else AvoColors.TileDark)
                        .border(
                            1.dp,
                            if (active) AvoColors.MusicPurple else AvoColors.GlassBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { statusSubFilter = id }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = label,
                        color = if (active) Color(0xFFDFD7FF) else AvoColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Main Content Switch based on SubTab: [Live Events] | [Categories] | [Highlights] | [Settings]
        if (subTab == "categories") {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 82.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp, bottom = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(LIVE_CATEGORIES, key = { "catgrid-${it.id}" }) { cat ->
                    val selected = selectedCategory == cat.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) Color(0xFF28213B) else AvoColors.TileDark)
                            .border(1.dp, if (selected) accent else AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                            .clickable {
                                selectedCategory = cat.id
                                subTab = "events"
                            }
                            .padding(vertical = 16.dp, horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(cat.orbColor.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(cat.icon, null, tint = cat.orbColor, modifier = Modifier.size(24.dp))
                        }
                        Text(
                            text = cat.label,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else if (subTab == "highlights") {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(events, key = { "high-${it.id}" }) { ev ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp))
                            .clickable {
                                val targetId = ev.channelId ?: return@clickable
                                scope.launch {
                                    val (u, hdrs) = repository.resolveLiveStream(targetId)
                                    if (!u.isNullOrBlank()) {
                                        onPlayLiveChannel(
                                            LiveChannel(
                                                id = targetId,
                                                name = ev.title,
                                                group = "Highlights",
                                                logo = ev.imageUrl,
                                                streamUrl = u,
                                                headers = hdrs
                                            )
                                        )
                                    }
                                }
                            }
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
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(accent)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("REPLAY", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                        Text(
                            text = ev.title,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(14.dp)
                        )
                    }
                }
            }
        } else if (subTab == "settings") {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Live TV & Player Settings", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Configured for PlayFy Live stream delivery & hardware acceleration.", color = AvoColors.TextSecondary, fontSize = 13.sp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Active Channels Catalog", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("${channels.size} live streams loaded from catalog", color = AvoColors.Emerald, fontSize = 12.5.sp)
                    }
                }
            }
        } else {
            // Default: Live Events + Channel List matching Screenshot 1
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (events.isNotEmpty()) {
                    item(key = "liveEventsCardRow") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CarouselRowHeader(title = "Live Match Events")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(events, key = { "ev-${it.id}" }) { ev ->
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
                                            .width(260.dp)
                                            .height(134.dp)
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
                                                        listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.9f))
                                                    )
                                                )
                                        )
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color(0xFFE50914))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("LIVE", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                                            }
                                            Text(
                                                text = ev.statusText,
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = ev.title,
                                            color = Color.White,
                                            fontSize = 13.5.sp,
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

                item(key = "channelsTitleRow") {
                    Text(
                        text = "Available Live Channels",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                if (isLoading && channels.isEmpty()) {
                    items(5) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(74.dp)
                        )
                    }
                } else if (filteredChannels.isEmpty()) {
                    item(key = "emptyChannels") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No live channels found in this category.",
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
                                    .size(52.dp)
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

        // Exact PlayFy TV Bottom Sub-Navigation Bar matching the screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFA0B0E16))
                .border(0.5.dp, Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple("events", "Live Events", Icons.Rounded.LiveTv),
                Triple("categories", "Categories", Icons.Rounded.Movie),
                Triple("highlights", "Highlights", Icons.Rounded.PlayArrow),
                Triple("settings", "Settings", Icons.Rounded.Star)
            ).forEach { (id, label, icon) ->
                val active = subTab == id
                val tapMod = rememberSpringTapModifier(onClick = { subTab = id }, scaleDown = 0.93f)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .then(tapMod)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color(0xFF28213B) else Color.Transparent)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (active) Color(0xFFDFD7FF) else AvoColors.TextSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        color = if (active) Color(0xFFDFD7FF) else AvoColors.TextSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
