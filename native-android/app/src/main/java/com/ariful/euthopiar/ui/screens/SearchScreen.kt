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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.CuratedCatalog
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.ui.components.PosterMediaCard
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.preloadPosterBatch
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

private val searchMemoryCache = ConcurrentHashMap<String, Pair<List<MediaItem>, Long>>()
private val discoverMemoryCache = ConcurrentHashMap<String, Pair<List<MediaItem>, Long>>()

private val FRANCHISE_STOP_WORDS = setOf(
    "the", "and", "of", "in", "to", "a", "an", "for", "on", "at", "movie", "film",
    "part", "vol", "season", "episode", "chapter", "special", "new", "return", "rise"
)

private val KNOWN_FRANCHISE_ROOTS = listOf(
    "doraemon" to "Doraemon",
    "shin chan" to "Crayon Shin-chan",
    "shinchan" to "Crayon Shin-chan",
    "crayon shin" to "Crayon Shin-chan",
    "naruto" to "Naruto",
    "one piece" to "One Piece",
    "dragon ball" to "Dragon Ball",
    "pokemon" to "Pokémon",
    "pokémon" to "Pokémon",
    "demon slayer" to "Demon Slayer",
    "kimetsu" to "Demon Slayer",
    "jujutsu kaisen" to "Jujutsu Kaisen",
    "attack on titan" to "Attack on Titan",
    "bleach" to "Bleach",
    "detective conan" to "Detective Conan",
    "my hero academia" to "My Hero Academia",
    "solo leveling" to "Solo Leveling",
    "chainsaw man" to "Chainsaw Man",
    "harry potter" to "Harry Potter",
    "john wick" to "John Wick",
    "avengers" to "Avengers",
    "spider-man" to "Spider-Man",
    "spider man" to "Spider-Man",
    "batman" to "Batman",
    "fast & furious" to "Fast & Furious",
    "fast and furious" to "Fast & Furious",
    "bahubali" to "Baahubali",
    "baahubali" to "Baahubali",
    "kgf" to "K.G.F",
    "pushpa" to "Pushpa",
    "hera pheri" to "Hera Pheri",
    "golmaal" to "Golmaal",
    "singham" to "Singham",
    "dhoom" to "Dhoom"
)

private val ANIME_SEARCH_ALIASES = mapOf(
    "doremon" to "doraemon",
    "doremom" to "doraemon",
    "nobita" to "doraemon",
    "shizuka" to "doraemon",
    "shinchan" to "shin chan",
    "sinchan" to "shin chan",
    "pokemon" to "pokémon",
    "aot" to "attack on titan",
    "jjk" to "jujutsu kaisen",
    "mha" to "my hero academia",
    "bnha" to "my hero academia",
    "ds" to "demon slayer",
    "opm" to "one punch man",
    "dbz" to "dragon ball z",
    "hxh" to "hunter x hunter",
    "fmab" to "fullmetal alchemist",
    "tokyoghoul" to "tokyo ghoul",
    "csm" to "chainsaw man"
)

private val QUICK_ANIME_DISCOVERY_CHIPS = listOf(
    "Doraemon",
    "Shin-chan",
    "Naruto",
    "One Piece",
    "Solo Leveling",
    "Demon Slayer",
    "Jujutsu Kaisen",
    "Dragon Ball"
)

private fun isAnimeSearchItem(item: MediaItem): Boolean =
    AvoRepository.isLikelyAnimeTarget(item.genreIds, item.originalLanguage, item.title)

private fun isHindiSearchItem(item: MediaItem): Boolean =
    item.originalLanguage.equals("hi", ignoreCase = true) ||
        item.title.contains("hindi", ignoreCase = true) ||
        item.overview.contains("bollywood", ignoreCase = true)

private fun detectFranchiseLabel(title: String): String? {
    val clean = title.trim()
    if (clean.length < 4) return null
    val low = clean.lowercase()
    for ((needle, display) in KNOWN_FRANCHISE_ROOTS) {
        if (low.contains(needle)) return display
    }
    val beforeSep = clean.substringBefore(":").substringBefore(" - ").substringBefore(" – ").trim()
    val words = beforeSep.split(Regex("\\s+")).filter { it.length >= 2 }
    if (words.isEmpty()) return null
    val first = words.first()
    val firstLow = first.lowercase().filter { it.isLetterOrDigit() }
    if (firstLow.length < 4 || firstLow in FRANCHISE_STOP_WORDS) return null
    return first.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}

private data class FranchiseCluster(
    val label: String,
    val count: Int,
    val items: List<MediaItem>
)

private fun applySearchTypeFilter(list: List<MediaItem>, filter: String): List<MediaItem> = when (filter) {
    "movie" -> list.filter { it.mediaType.value == "movie" }
    "tv" -> list.filter { it.mediaType.value == "tv" }
    "anime" -> list.filter(::isAnimeSearchItem)
    "hindi" -> list.filter(::isHindiSearchItem)
    else -> list
}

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
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("all") }
    var selectedGenreId by remember { mutableStateOf<Int?>(null) }
    var selectedFranchise by remember { mutableStateOf<String?>(null) }
    var rawResults by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(query, selectedGenreId, typeFilter) {
        selectedFranchise = null
        val clean = query.trim()
        val now = System.currentTimeMillis()
        val cacheTtlMs = 10L * 60L * 1000L
        if (clean.isNotBlank()) {
            val cacheKey = clean.lowercase()
            val cached = searchMemoryCache[cacheKey]?.takeIf { now - it.second < cacheTtlMs }?.first
            if (cached != null) {
                rawResults = cached
                items = applySearchTypeFilter(cached, typeFilter)
                isLoading = false
                preloadPosterBatch(context, items, limit = 24)
                return@LaunchedEffect
            }
            // Instant local filter preview while debounce waits
            if (rawResults.isNotEmpty()) {
                val localHits = rawResults.filter { it.title.contains(clean, ignoreCase = true) }
                if (localHits.isNotEmpty()) {
                    items = applySearchTypeFilter(localHits, typeFilter)
                }
            }
            delay(150L)
            isLoading = items.isEmpty()
            val primaryFound = repository.searchMulti(clean)
            val aliasTarget = ANIME_SEARCH_ALIASES[cacheKey.replace("-", "").replace(" ", "")]
                ?: ANIME_SEARCH_ALIASES.entries.firstOrNull { cacheKey.contains(it.key) }?.value
            val found = if (aliasTarget != null && !aliasTarget.equals(clean, ignoreCase = true)) {
                val aliasFound = repository.searchMulti(aliasTarget)
                (aliasFound + primaryFound).distinctBy { "${it.mediaType.value}-${it.id}" }
            } else {
                primaryFound
            }
            searchMemoryCache[cacheKey] = found to System.currentTimeMillis()
            while (searchMemoryCache.size > 40) {
                val oldestKey = searchMemoryCache.entries.minByOrNull { it.value.second }?.key ?: break
                searchMemoryCache.remove(oldestKey)
            }
            rawResults = found
            items = applySearchTypeFilter(found, typeFilter)
            preloadPosterBatch(context, items, limit = 24)
            onAddRecentSearch(clean)
            isLoading = false
        } else if (typeFilter != "all" || selectedGenreId != null) {
            val activeGenreId = selectedGenreId
            val effectiveType = if (typeFilter == "tv") "tv" else "movie"
            val effectiveGenre = activeGenreId
            val dKey = "${typeFilter}_${effectiveType}_${effectiveGenre ?: "all"}"
            val cached = discoverMemoryCache[dKey]?.takeIf { now - it.second < cacheTtlMs }?.first
            if (cached != null) {
                rawResults = cached
                items = cached
                isLoading = false
                return@LaunchedEffect
            }
            isLoading = true
            val found = when (typeFilter) {
                "anime" -> {
                    if (activeGenreId != null) repository.getAnimeByGenre(activeGenreId)
                    else repository.getTrendingAnimeToday()
                }
                "hindi" -> {
                    val base = repository.searchMulti("hindi")
                    base.ifEmpty { repository.discoverByFilters("movie", activeGenreId, null) }
                }
                else -> repository.discoverByFilters(
                    typeFilter = effectiveType,
                    genreId = effectiveGenre,
                    year = null
                )
            }
            discoverMemoryCache[dKey] = found to System.currentTimeMillis()
            rawResults = found
            items = applySearchTypeFilter(found, typeFilter).ifEmpty { found }
            preloadPosterBatch(context, items, limit = 24)
            isLoading = false
        } else {
            val cached = discoverMemoryCache["trending_today"]?.takeIf { now - it.second < cacheTtlMs }?.first
            if (cached != null) {
                rawResults = cached
                items = cached
                isLoading = false
                preloadPosterBatch(context, items, limit = 24)
                return@LaunchedEffect
            }
            isLoading = true
            val found = repository.getTrendingToday()
            discoverMemoryCache["trending_today"] = found to System.currentTimeMillis()
            rawResults = found
            items = found
            preloadPosterBatch(context, items, limit = 24)
            isLoading = false
        }
    }

    val franchiseClusters = remember(items, query) {
        if (query.isBlank() && items.size < 6) emptyList()
        else {
            val groups = LinkedHashMap<String, MutableList<MediaItem>>()
            items.distinctBy { "${it.mediaType.value}-${it.id}" }.forEach { item ->
                val label = detectFranchiseLabel(item.title) ?: return@forEach
                groups.getOrPut(label) { mutableListOf() }.add(item)
            }
            groups.entries
                .filter { it.value.size >= 2 }
                .map { FranchiseCluster(it.key, it.value.size, it.value) }
                .sortedByDescending { it.count }
                .take(8)
        }
    }

    val displayedItems = remember(items, selectedFranchise, franchiseClusters) {
        val chosen = selectedFranchise ?: return@remember items
        franchiseClusters.firstOrNull { it.label == chosen }?.items ?: items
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

                // Smart Type, Anime & Hindi Filter Pills
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chips = listOf(
                        "all" to "All",
                        "anime" to "Anime",
                        "hindi" to "Hindi",
                        "movie" to "Movies",
                        "tv" to "Series"
                    )
                    items(chips, key = { it.first }) { (id, label) ->
                        val active = typeFilter == id
                        val count = if (query.isNotBlank() && rawResults.isNotEmpty() && id != "all") {
                            applySearchTypeFilter(rawResults, id).size
                        } else 0
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    when {
                                        active && id == "hindi" -> Color(0xFF059669).copy(alpha = 0.45f)
                                        active && id == "anime" -> Color(0xFF7C3AED).copy(alpha = 0.45f)
                                        active -> Color.White.copy(alpha = 0.22f)
                                        else -> AvoColors.TileDark
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        active && id == "hindi" -> Color(0xFF34D399)
                                        active && id == "anime" -> Color(0xFFA78BFA)
                                        active -> Color.White.copy(alpha = 0.62f)
                                        else -> AvoColors.GlassBorder
                                    },
                                    RoundedCornerShape(50)
                                )
                                .clickable { typeFilter = id }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (count > 0) "$label ($count)" else label,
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

                // Quick Anime & Cartoon Discovery Chips
                if (query.isBlank()) {
                    Text("Popular Anime & Cartoons", color = AvoColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QUICK_ANIME_DISCOVERY_CHIPS, key = { "qa-$it" }) { animeTitle ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0x287C3AED))
                                    .border(1.dp, Color(0x66A78BFA), RoundedCornerShape(50))
                                    .clickable {
                                        typeFilter = "all"
                                        query = animeTitle
                                    }
                                    .padding(horizontal = 13.dp, vertical = 6.dp)
                            ) {
                                Text(animeTitle, color = Color(0xFFDDD6FE), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (franchiseClusters.isNotEmpty()) {
                    Text(
                        text = "Franchise Collections",
                        color = AvoColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(franchiseClusters, key = { "fr-${it.label}" }) { cluster ->
                            val active = selectedFranchise == cluster.label
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) accent.copy(alpha = 0.34f) else AvoColors.TileDark)
                                    .border(
                                        1.dp,
                                        if (active) accent.copy(alpha = 0.78f) else AvoColors.GlassBorderStrong,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        selectedFranchise = if (active) null else cluster.label
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "${cluster.label} · ${cluster.count} titles",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        selectedFranchise != null -> "$selectedFranchise Collection (${displayedItems.size})"
                        query.isNotBlank() -> "Results (${displayedItems.size})"
                        typeFilter == "anime" -> "Trending Anime"
                        typeFilter == "hindi" -> "Hindi Movies & Shows"
                        else -> "Trending Now"
                    },
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (isLoading && displayedItems.isEmpty()) {
            items(9) {
                ShimmerBox(modifier = Modifier.height(175.dp))
            }
        } else {
            items(
                items = displayedItems.distinctBy { "${it.mediaType.value}-${it.id}" },
                key = { "s-${it.mediaType.value}-${it.id}" },
                contentType = { "searchCard" }
            ) { item ->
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
