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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.CuratedCatalog
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.ui.components.PosterMediaCard
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

private val searchMemoryCache = ConcurrentHashMap<String, Pair<List<MediaItem>, Long>>()
private val discoverMemoryCache = ConcurrentHashMap<String, Pair<List<MediaItem>, Long>>()

@Composable
fun SearchScreen(
    repository: AvoRepository,
    recentSearches: List<String>,
    onAddRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    isInWatchlist: (MediaItem) -> Boolean,
    onOpenDetails: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit
) {
    val accent = LocalAccentColor.current
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("all") }
    var selectedGenreId by remember { mutableStateOf<Int?>(null) }
    var rawResults by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(query, selectedGenreId, typeFilter) {
        val clean = query.trim()
        val now = System.currentTimeMillis()
        val cacheTtlMs = 10L * 60L * 1000L
        if (clean.isNotBlank()) {
            val cacheKey = clean.lowercase()
            val cached = searchMemoryCache[cacheKey]?.takeIf { now - it.second < cacheTtlMs }?.first
            if (cached != null) {
                rawResults = cached
                items = when (typeFilter) {
                    "movie" -> cached.filter { it.mediaType.value == "movie" }
                    "tv" -> cached.filter { it.mediaType.value == "tv" }
                    else -> cached
                }
                isLoading = false
                return@LaunchedEffect
            }
            // Instant local filter preview while debounce waits
            if (rawResults.isNotEmpty()) {
                val localHits = rawResults.filter { it.title.contains(clean, ignoreCase = true) }
                if (localHits.isNotEmpty()) {
                    items = when (typeFilter) {
                        "movie" -> localHits.filter { it.mediaType.value == "movie" }
                        "tv" -> localHits.filter { it.mediaType.value == "tv" }
                        else -> localHits
                    }
                }
            }
            delay(180L)
            isLoading = items.isEmpty()
            val found = repository.searchMulti(clean)
            searchMemoryCache[cacheKey] = found to System.currentTimeMillis()
            while (searchMemoryCache.size > 40) {
                val oldestKey = searchMemoryCache.entries.minByOrNull { it.value.second }?.key ?: break
                searchMemoryCache.remove(oldestKey)
            }
            rawResults = found
            items = when (typeFilter) {
                "movie" -> found.filter { it.mediaType.value == "movie" }
                "tv" -> found.filter { it.mediaType.value == "tv" }
                else -> found
            }
            onAddRecentSearch(clean)
            isLoading = false
        } else if (typeFilter != "all" || selectedGenreId != null) {
            val effectiveType = if (typeFilter == "tv") "tv" else "movie"
            val dKey = "${effectiveType}_${selectedGenreId ?: "all"}"
            val cached = discoverMemoryCache[dKey]?.takeIf { now - it.second < cacheTtlMs }?.first
            if (cached != null) {
                rawResults = cached
                items = cached
                isLoading = false
                return@LaunchedEffect
            }
            isLoading = true
            val found = repository.discoverByFilters(
                typeFilter = effectiveType,
                genreId = selectedGenreId,
                year = null
            )
            discoverMemoryCache[dKey] = found to System.currentTimeMillis()
            rawResults = found
            items = found
            isLoading = false
        } else {
            val cached = discoverMemoryCache["trending_today"]?.takeIf { now - it.second < cacheTtlMs }?.first
            if (cached != null) {
                rawResults = cached
                items = cached
                isLoading = false
                return@LaunchedEffect
            }
            isLoading = true
            val found = repository.getTrendingToday()
            discoverMemoryCache["trending_today"] = found to System.currentTimeMillis()
            rawResults = found
            items = found
            isLoading = false
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.BgDark)
            .rubberPageOverscroll(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Search & Discover",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                // Glass Search Input
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, if (query.isNotEmpty()) accent.copy(alpha = 0.6f) else AvoColors.GlassBorderStrong, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (query.isNotEmpty()) accent else AvoColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        cursorBrush = SolidColor(accent),
                        textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text("Movies, series, anime...", color = AvoColors.TextMuted, fontSize = 14.sp)
                            }
                            inner()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = Color.White,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { query = "" }
                        )
                    }
                }

                // Type Filter Pills
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "All", "movie" to "Movies", "tv" to "Series").forEach { (id, label) ->
                        val active = typeFilter == id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Color.White.copy(alpha = 0.22f) else AvoColors.TileDark)
                                .border(
                                    1.dp,
                                    if (active) Color.White.copy(alpha = 0.62f) else AvoColors.GlassBorder,
                                    RoundedCornerShape(50)
                                )
                                .clickable { typeFilter = id }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Genre Filter Strip
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CuratedCatalog.TMDB_GENRES) { g ->
                        val active = selectedGenreId == g.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                                .border(
                                    1.dp,
                                    if (active) Color.White.copy(alpha = 0.62f) else AvoColors.GlassBorder,
                                    RoundedCornerShape(50)
                                )
                                .clickable {
                                    selectedGenreId = if (active) null else g.id
                                }
                                .padding(horizontal = 13.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = g.name,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Recent Searches
                if (query.isBlank() && recentSearches.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent", color = AvoColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Clear",
                            color = accent,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable { onClearRecentSearches() }
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(recentSearches) { term ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(AvoColors.TileDark)
                                    .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(50))
                                    .clickable { query = term }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.History, null, tint = AvoColors.TextSecondary, modifier = Modifier.size(13.dp))
                                Text(term, color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (query.isNotBlank()) "Results" else "Trending Now",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (isLoading && items.isEmpty()) {
            items(9) {
                ShimmerBox(modifier = Modifier.height(175.dp))
            }
        } else {
            items(items.distinctBy { "${it.mediaType.value}-${it.id}" }, key = { "s-${it.mediaType.value}-${it.id}" }) { item ->
                PosterMediaCard(
                    item = item,
                    isInWatchlist = isInWatchlist(item),
                    onCardClick = { onOpenDetails(item) },
                    onQuickPlay = { onQuickPlay(item) },
                    onToggleWatchlist = { onToggleWatchlist(item) }
                )
            }
        }
    }
}
