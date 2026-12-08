package com.ariful.euthopiar.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsCricket
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.launch

private data class LiveCat(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val orbColor: Color
)

private val LIVE_CATEGORIES = listOf(
    LiveCat("All", "All", Icons.Rounded.LiveTv, Color(0xFF3B82F6)),
    LiveCat("Cricket", "Cricket", Icons.Rounded.SportsCricket, Color(0xFF10B981)),
    LiveCat("Football", "Football", Icons.Rounded.SportsSoccer, Color(0xFF0EA5E9)),
    LiveCat("Sports", "Sports", Icons.Rounded.LocalFireDepartment, Color(0xFFE50914)),
    LiveCat("India", "India", Icons.Rounded.Public, Color(0xFFF97316)),
    LiveCat("Bangla", "Bangla", Icons.Rounded.Public, Color(0xFF22C55E)),
    LiveCat("News", "News", Icons.Rounded.Newspaper, Color(0xFF06B6D4)),
    LiveCat("Kids", "Kids", Icons.Rounded.ChildCare, Color(0xFF14B8A6)),
    LiveCat("Sony", "SONY", Icons.Rounded.Movie, Color(0xFFF59E0B)),
    LiveCat("Zee", "ZEE5", Icons.Rounded.LiveTv, Color(0xFFEC4899)),
    LiveCat("UK", "UK", Icons.Rounded.Public, Color(0xFF8B5CF6)),
    LiveCat("Favorites", "Favorites", Icons.Rounded.Favorite, Color(0xFFEF4444))
)

@OptIn(ExperimentalMaterial3Api::class)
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
    var activeMode by remember { mutableStateOf("sports") } // "sports" | "channels"
    var sportFilter by remember { mutableStateOf("All") } // "All" | "Cricket" | "Football" | "Live"
    var selectedCategory by remember { mutableStateOf("All") }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var resolvingId by remember { mutableStateOf<String?>(null) }
    var pickerEvent by remember { mutableStateOf<LiveEventItem?>(null) }

    fun loadLive() {
        scope.launch {
            isLoading = true
            val loadedChannels = repository.getLiveChannels()
            channels = loadedChannels
            events = repository.getLiveEvents(loadedChannels)
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadLive()
    }

    fun launchChannel(ch: LiveChannel) {
        if (ch.streamUrl.isNotBlank() && !ch.streamUrl.startsWith("stremio-lazy://", true)) {
            onPlayLiveChannel(ch)
            return
        }
        scope.launch {
            resolvingId = ch.id
            val feeds = repository.resolveLiveStreams(ch.id)
            resolvingId = null
            if (feeds.isNotEmpty()) {
                val primary = feeds.first()
                val mergedFallbacks = (feeds.drop(1).map { it.streamUrl } + ch.fallbackUrls).distinct()
                onPlayLiveChannel(
                    ch.copy(
                        streamUrl = primary.streamUrl,
                        headers = if (primary.headers.isNotEmpty()) primary.headers else ch.headers,
                        fallbackUrls = mergedFallbacks
                    )
                )
            } else {
                Toast.makeText(context, "Stream offline for ${ch.name}. Try another channel.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun handleEventClick(ev: LiveEventItem) {
        if (ev.channels.size > 1) {
            pickerEvent = ev
            return
        }
        if (ev.channels.size == 1) {
            launchChannel(ev.channels.first())
            return
        }
        val targetId = ev.channelId
        if (!targetId.isNullOrBlank()) {
            scope.launch {
                resolvingId = ev.id
                val feeds = repository.resolveLiveStreams(targetId)
                resolvingId = null
                if (feeds.size > 1) {
                    pickerEvent = ev.copy(channels = feeds)
                } else if (feeds.size == 1) {
                    val f = feeds.first()
                    onPlayLiveChannel(f.copy(name = "${ev.title} · ${f.name}", logo = ev.imageUrl ?: f.logo))
                } else {
                    Toast.makeText(context, "No broadcast stream active for this match yet.", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        Toast.makeText(context, "No broadcast stream found for this match.", Toast.LENGTH_SHORT).show()
    }

    val filteredEvents = remember(events, sportFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        events.filter { ev ->
            val spOk = when (sportFilter) {
                "Cricket" -> ev.category.equals("Cricket", true) || ev.title.contains("cricket", true)
                "Football" -> ev.category.equals("Football", true) || ev.title.contains("football", true)
                "Live" -> ev.isLive
                else -> true
            }
            val qOk = q.isBlank() || ev.title.lowercase().contains(q) || ev.league.lowercase().contains(q)
            spOk && qOk
        }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.BgDark)
            .rubberPageOverscroll()
    ) {
        // Clean Unified Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        .background(Color(0xFFE50914))
                )
                Text(
                    text = "LIVE TV & SPORTS",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (showSearch) accent else AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, CircleShape)
                        .clickable {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Search",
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
                        .clickable {
                            activeMode = "channels"
                            selectedCategory = if (selectedCategory == "Favorites") "All" else "Favorites"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selectedCategory == "Favorites") Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorites",
                        tint = if (selectedCategory == "Favorites") Color(0xFFEF4444) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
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
            }
        }

        // Collapsible Search Bar
        AnimatedVisibility(visible = showSearch) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0E1422))
                    .border(1.dp, AvoColors.GlassBorderStrong, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search Cricket, Football, Star Sports, Sony, News...",
                        color = AvoColors.TextMuted,
                        fontSize = 13.sp
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = TextStyle(color = Color.White, fontSize = 13.5.sp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Simple 2-Tab Mode Switcher: [Sports & Matches] | [TV Channels]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0E1320))
                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                "sports" to "Sports & Matches (${events.size})",
                "channels" to "TV Channels (${channels.size})"
            ).forEach { (id, label) ->
                val selected = activeMode == id
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) accent else Color.Transparent)
                        .clickable { activeMode = id }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else AvoColors.TextSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (activeMode == "sports") {
            // Sport Filters: All · Cricket · Football · Live Now
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                items(
                    listOf(
                        Triple("All", "All Sports", Icons.Rounded.LocalFireDepartment),
                        Triple("Cricket", "Cricket", Icons.Rounded.SportsCricket),
                        Triple("Football", "Football", Icons.Rounded.SportsSoccer),
                        Triple("Live", "Live Now", Icons.Rounded.LiveTv)
                    ),
                    key = { it.first }
                ) { (id, label, icon) ->
                    val selected = sportFilter == id
                    val tapMod = rememberSpringTapModifier(onClick = { sportFilter = id }, scaleDown = 0.94f)
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .then(tapMod)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color.White else AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) Color(0xFF020617) else Color(0xFF10B981),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = label,
                            color = if (selected) Color(0xFF020617) else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isLoading && events.isEmpty()) {
                    items(5) {
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(106.dp))
                    }
                } else if (filteredEvents.isEmpty()) {
                    item(key = "noMatches") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(AvoColors.TileDark)
                                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No live matches matching this filter.", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Switch to TV Channels to browse Cricket & Football networks directly.", color = AvoColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                } else {
                    items(filteredEvents, key = { it.id }) { ev ->
                        val isResolving = resolvingId == ev.id
                        val tapMod = rememberSpringTapModifier(onClick = { handleEventClick(ev) }, scaleDown = 0.98f)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(tapMod)
                                .clip(RoundedCornerShape(18.dp))
                                .background(AvoColors.TileDark)
                                .border(
                                    1.dp,
                                    if (ev.isLive) Color(0x55E50914) else AvoColors.GlassBorder,
                                    RoundedCornerShape(18.dp)
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (ev.isLive) Color(0xFFE50914) else Color(0xFF1E293B))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = if (ev.isLive) "LIVE" else ev.statusText.uppercase().take(12),
                                            color = Color.White,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                    Text(
                                        text = ev.league.ifBlank { ev.category },
                                        color = AvoColors.TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(ev.category, color = Color(0xFF93C5FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = ev.title,
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (ev.score.isNotBlank()) {
                                        Text(
                                            text = ev.score,
                                            color = AvoColors.Emerald,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else {
                                        Text(
                                            text = if (ev.channels.isNotEmpty()) "${ev.channels.size} broadcast channel${if (ev.channels.size == 1) "" else "s"} ready" else ev.statusText,
                                            color = AvoColors.TextMuted,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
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
                                        Icon(Icons.Rounded.PlayArrow, "Watch Match", tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // TV CHANNELS TAB
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                items(LIVE_CATEGORIES, key = { it.id }) { cat ->
                    val selected = selectedCategory == cat.id
                    val tapMod = rememberSpringTapModifier(onClick = { selectedCategory = cat.id }, scaleDown = 0.94f)
                    Row(
                        modifier = Modifier
                            .height(38.dp)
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
                            modifier = Modifier.size(15.dp)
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

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isLoading && channels.isEmpty()) {
                    items(6) {
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(74.dp))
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
                                text = "No live channels found in $selectedCategory.",
                                color = AvoColors.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    items(filteredChannels.take(220), key = { it.id }) { ch ->
                        ChannelListRowCard(
                            channel = ch,
                            isFavorite = favoriteChannelIds.contains(ch.id),
                            isResolving = resolvingId == ch.id,
                            accent = accent,
                            onToggleFavorite = { onToggleFavoriteChannel(ch.id) },
                            onClick = { launchChannel(ch) }
                        )
                    }
                }
            }
        }
    }

    // Match Broadcast Channel Picker Sheet
    val activeMatch = pickerEvent
    if (activeMatch != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pickerEvent = null },
            sheetState = sheetState,
            containerColor = Color(0xFF0B0E16),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "SELECT BROADCAST CHANNEL",
                        color = AvoColors.Emerald,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = activeMatch.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${activeMatch.league.ifBlank { activeMatch.category }} · ${activeMatch.statusText}",
                        color = AvoColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(activeMatch.channels, key = { "evch-${it.id}-${it.name}" }) { ch ->
                        ChannelListRowCard(
                            channel = ch,
                            isFavorite = favoriteChannelIds.contains(ch.id),
                            isResolving = resolvingId == ch.id,
                            accent = accent,
                            onToggleFavorite = { onToggleFavoriteChannel(ch.id) },
                            onClick = {
                                pickerEvent = null
                                launchChannel(ch)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelListRowCard(
    channel: LiveChannel,
    isFavorite: Boolean,
    isResolving: Boolean,
    accent: Color,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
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
                .size(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0A0D16))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (!channel.logo.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(channel.logo).crossfade(true).build(),
                    contentDescription = channel.name,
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
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 14.sp,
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
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                Text(
                    text = "${channel.group} · ${channel.playlistName}",
                    color = AvoColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable { onToggleFavorite() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (isFavorite) accent else AvoColors.TextSecondary,
                modifier = Modifier.size(19.dp)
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
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}
