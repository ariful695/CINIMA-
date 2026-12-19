package com.ariful.euthopiar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.imageLoader
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.CuratedCatalog
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.ui.components.CarouselRowHeader
import com.ariful.euthopiar.ui.components.GenreChipsRow
import com.ariful.euthopiar.ui.components.HeroCarouselBanner
import com.ariful.euthopiar.ui.components.LandscapeContinueCard
import com.ariful.euthopiar.ui.components.PosterMediaCard
import com.ariful.euthopiar.ui.components.RankedPosterMediaCard
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private fun continueProgressRatio(progress: WatchProgressItem): Float =
    if (progress.durationSec > 0L) {
        (progress.currentTimeSec.toFloat() / progress.durationSec.toFloat()).coerceIn(0f, 1f)
    } else 0f

@Composable
fun HomeScreen(
    repository: AvoRepository,
    listState: LazyListState,
    continueWatching: List<WatchProgressItem>,
    isInWatchlist: (MediaItem) -> Boolean,
    onOpenDetails: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem) -> Unit,
    onResumeProgress: (WatchProgressItem) -> Unit,
    onRemoveProgress: (String) -> Unit,
    onClearHistory: () -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit
) {
    var trendingToday by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var trendingMovies by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var popularSeries by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var topRated by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var hindiMovies by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var bengaliMovies by remember { mutableStateOf<List<MediaItem>>(emptyList()) }

    var selectedGenreId by remember { mutableIntStateOf(878) }
    var genreItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var pickedForYou by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var recommendationReason by remember { mutableStateOf("Based on your recent watch activity") }

    val smartContinueWatching = remember(continueWatching) {
        continueWatching.sortedWith(
            compareByDescending<WatchProgressItem> { it.updatedAt }
                .thenByDescending { continueProgressRatio(it) }
        )
    }

    LaunchedEffect(smartContinueWatching) {
        if (smartContinueWatching.isNotEmpty()) {
            val result = loadPersonalizedRecommendations(repository, smartContinueWatching, animeOnly = false)
            pickedForYou = result.first
            recommendationReason = result.second
        } else {
            pickedForYou = emptyList()
        }
    }

    val context = LocalContext.current

    LaunchedEffect(Unit) {
        isLoading = true
        coroutineScope {
            val todayDef = async { repository.getTrendingToday() }
            val moviesDef = async { repository.getTrendingMovies() }
            val tvDef = async { repository.getPopularTvSeries() }
            val topDef = async { repository.getTopRatedMovies() }
            trendingToday = todayDef.await()
            trendingMovies = moviesDef.await()
            popularSeries = tvDef.await()
            topRated = topDef.await()
            isLoading = false

            // Silently pre-warm top trending logos so tapping any movie/series banner renders its logo immediately
            launch {
                trendingToday.take(8).forEach { item ->
                    val urls = repository.getMediaLogoUrls(
                        id = item.id,
                        mediaType = item.mediaType,
                        imdbId = item.imdbId,
                        originalLanguage = item.originalLanguage
                    )
                    urls.firstOrNull()?.let { primary ->
                        context.imageLoader.enqueue(ImageRequest.Builder(context).data(primary).build())
                    }
                }
            }

            val hiDef = async { repository.getMoviesByLanguage("hi") }
            val bnDef = async { repository.getMoviesByLanguage("bn") }
            hindiMovies = hiDef.await()
            bengaliMovies = bnDef.await()
        }
    }

    LaunchedEffect(selectedGenreId) {
        genreItems = repository.getByGenre(selectedGenreId)
    }

    val heroSlides = remember(trendingToday, trendingMovies, popularSeries, topRated) {
        buildList {
            val interleaved = buildList {
                val max = maxOf(trendingToday.size, trendingMovies.size, popularSeries.size)
                for (i in 0 until max) {
                    trendingToday.getOrNull(i)?.let { add(it) }
                    popularSeries.getOrNull(i)?.let { add(it) }
                    trendingMovies.getOrNull(i)?.let { add(it) }
                }
                addAll(topRated)
            }
            interleaved
                .filter { !it.posterPath.isNullOrBlank() || !it.backdropPath.isNullOrBlank() }
                .distinctBy { "${it.mediaType.value}:${it.id}" }
                .take(6)
                .forEach { add(it) }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.VoidBlack)
            .rubberPageOverscroll(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp)
    ) {
        item(key = "hero") {
            HeroCarouselBanner(
                slides = heroSlides,
                repository = repository,
                isInWatchlist = isInWatchlist,
                onPlayClick = onQuickPlay,
                onDetailsClick = onOpenDetails,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (smartContinueWatching.isNotEmpty()) {
            item(key = "continue") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CarouselRowHeader(
                        title = "Continue Watching",
                        subtitle = "Sorted by your latest activity",
                        rightAction = {
                            Text(
                                text = "Clear",
                                color = AvoColors.TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { onClearHistory() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(smartContinueWatching, key = { it.key }) { progress ->
                            LandscapeContinueCard(
                                progress = progress,
                                onResume = { onResumeProgress(progress) },
                                onRemove = { onRemoveProgress(progress.key) }
                            )
                        }
                    }
                }
            }
        }

        if (pickedForYou.isNotEmpty()) {
            item(key = "pickedForYou") {
                MediaCarouselSection(
                    title = "Picked for You",
                    subtitle = recommendationReason,
                    items = pickedForYou,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        item(key = "trendingToday") {
            MediaCarouselSection(
                title = "Trending Today",
                subtitle = "Top 10 trending movies & series today",
                items = trendingToday.take(10),
                isLoading = isLoading,
                ranked = true,
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        item(key = "popularSeries") {
            MediaCarouselSection(
                title = "Popular Series",
                subtitle = "Trending shows with full season support",
                items = popularSeries,
                isLoading = isLoading,
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        item(key = "topRated") {
            MediaCarouselSection(
                title = "Top Rated Cinema",
                items = topRated,
                isLoading = isLoading,
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (hindiMovies.isNotEmpty()) {
            item(key = "hindiMovies") {
                MediaCarouselSection(
                    title = "Hindi & Bollywood",
                    items = hindiMovies,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        if (bengaliMovies.isNotEmpty()) {
            item(key = "bengaliMovies") {
                MediaCarouselSection(
                    title = "Bengali Cinema",
                    items = bengaliMovies,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        item(key = "genreSection") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CarouselRowHeader(title = "Browse by Genre")
                GenreChipsRow(
                    genres = CuratedCatalog.TMDB_GENRES,
                    selectedId = selectedGenreId,
                    onSelect = { selectedGenreId = it }
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(genreItems, key = { "g-$selectedGenreId-${it.mediaType.value}-${it.id}" }) { item ->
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
    }
}

@Composable
fun AnimeScreen(
    repository: AvoRepository,
    listState: LazyListState,
    continueWatching: List<WatchProgressItem>,
    isInWatchlist: (MediaItem) -> Boolean,
    onOpenDetails: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit
) {
    var trendingAnime by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var topRatedAnime by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var animeMovies by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var airingAnime by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var selectedGenreId by remember { mutableIntStateOf(10759) }
    var genreItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var pickedForYou by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var recommendationReason by remember { mutableStateOf("Based on your anime watch activity") }

    LaunchedEffect(continueWatching) {
        if (continueWatching.isNotEmpty()) {
            val result = loadPersonalizedRecommendations(repository, continueWatching, animeOnly = true)
            pickedForYou = result.first
            recommendationReason = result.second
        } else {
            pickedForYou = emptyList()
        }
    }

    LaunchedEffect(Unit) {
        isLoading = true
        coroutineScope {
            val tDef = async { repository.getTrendingAnimeToday() }
            val topDef = async { repository.getTopRatedAnime() }
            val movDef = async { repository.getPopularAnimeMovies() }
            val airDef = async { repository.getAiringAnime() }
            trendingAnime = tDef.await()
            topRatedAnime = topDef.await()
            animeMovies = movDef.await()
            airingAnime = airDef.await()
            isLoading = false
        }
    }

    LaunchedEffect(selectedGenreId) {
        genreItems = repository.getAnimeByGenre(selectedGenreId)
    }

    val animeHeroSlides = remember(trendingAnime, topRatedAnime, airingAnime, animeMovies) {
        (trendingAnime + topRatedAnime + airingAnime + animeMovies)
            .filter { !it.posterPath.isNullOrBlank() || !it.backdropPath.isNullOrBlank() }
            .distinctBy { "${it.mediaType.value}:${it.id}" }
            .take(6)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.VoidBlack)
            .rubberPageOverscroll(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp)
    ) {
        item(key = "animeHero") {
            HeroCarouselBanner(
                slides = animeHeroSlides,
                repository = repository,
                isInWatchlist = isInWatchlist,
                onPlayClick = onQuickPlay,
                onDetailsClick = onOpenDetails,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (pickedForYou.isNotEmpty()) {
            item(key = "animePickedForYou") {
                MediaCarouselSection(
                    title = "Recommended Anime for You",
                    subtitle = recommendationReason,
                    items = pickedForYou,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        item(key = "animeTrending") {
            MediaCarouselSection(
                title = "Trending Anime",
                subtitle = "Most popular Japanese animation series",
                items = trendingAnime,
                isLoading = isLoading,
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        item(key = "animeTop") {
            MediaCarouselSection(
                title = "Top Rated Anime",
                items = topRatedAnime,
                isLoading = isLoading,
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (airingAnime.isNotEmpty()) {
            item(key = "animeAiring") {
                MediaCarouselSection(
                    title = "Currently Airing",
                    items = airingAnime,
                    isLoading = isLoading,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        if (animeMovies.isNotEmpty()) {
            item(key = "animeMovies") {
                MediaCarouselSection(
                    title = "Anime Feature Films",
                    items = animeMovies,
                    isLoading = isLoading,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        item(key = "animeGenres") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CarouselRowHeader(title = "Browse Anime by Genre")
                GenreChipsRow(
                    genres = CuratedCatalog.ANIME_GENRES,
                    selectedId = selectedGenreId,
                    onSelect = { selectedGenreId = it }
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(genreItems, key = { "ag-$selectedGenreId-${it.id}" }) { item ->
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
    }
}


private suspend fun loadPersonalizedRecommendations(
    repository: AvoRepository,
    history: List<WatchProgressItem>,
    animeOnly: Boolean
): Pair<List<MediaItem>, String> {
    val recent = history.sortedByDescending { it.updatedAt }.take(5)
    if (recent.isEmpty()) return emptyList<MediaItem>() to "Start watching to personalize your feed"

    val seedDetails = recent.mapNotNull { progress ->
        runCatching {
            repository.getMediaDetails(
                progress.mediaId,
                progress.mediaType,
                MediaItem(
                    id = progress.mediaId,
                    mediaType = progress.mediaType,
                    title = progress.title,
                    posterPath = progress.posterPath,
                    backdropPath = progress.backdropPath
                )
            )
        }.getOrNull()
    }

    val similar = seedDetails.flatMap { it.similar }
        .filter { if (animeOnly) it.genreIds.contains(16) || it.originalLanguage.equals("ja", true) else true }

    val genreCounts = seedDetails.flatMap { it.genres }
        .groupingBy { it.id to it.name }
        .eachCount()
    val topGenre = genreCounts.maxByOrNull { it.value }?.key

    val genreMatches = topGenre?.let { (id, _) ->
        runCatching {
            if (animeOnly) repository.getAnimeByGenre(id) else repository.getByGenre(id)
        }.getOrDefault(emptyList())
    }.orEmpty()

    val language = seedDetails
        .groupingBy { it.item.originalLanguage }
        .eachCount()
        .maxByOrNull { it.value }?.key
        ?.takeIf { it.isNotBlank() }

    val languageMatches = if (!animeOnly && !language.isNullOrBlank()) {
        runCatching { repository.getMoviesByLanguage(language) }.getOrDefault(emptyList())
    } else emptyList()

    val combined = (similar + genreMatches + languageMatches)
        .filterNot { candidate ->
            recent.any { it.mediaId == candidate.id && it.mediaType == candidate.mediaType }
        }
        .distinctBy { "${it.mediaType.value}:${it.id}" }
        .sortedByDescending { it.voteAverage }
        .take(18)

    val reason = buildList {
        if (topGenre != null) add("Because you watched ${topGenre.second}")
        if (!language.isNullOrBlank()) add("Language: ${language.uppercase()}")
    }.joinToString(" · ").ifBlank { "Similar titles based on your recent watch activity" }

    return combined to reason
}

@Composable
private fun MediaCarouselSection(
    title: String,
    subtitle: String? = null,
    items: List<MediaItem>,
    isLoading: Boolean,
    ranked: Boolean = false,
    isInWatchlist: (MediaItem) -> Boolean,
    onOpenDetails: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CarouselRowHeader(title = title, subtitle = subtitle)
        if (isLoading && items.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(6) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(142.dp)
                            .height(213.dp)
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(if (ranked) 14.dp else 12.dp)
            ) {
                itemsIndexed(items, key = { _, it -> "${it.mediaType.value}-${it.id}" }) { index, item ->
                    if (ranked) {
                        RankedPosterMediaCard(
                            rank = index + 1,
                            item = item,
                            isInWatchlist = isInWatchlist(item),
                            onCardClick = { onOpenDetails(item) },
                            onQuickPlay = { onQuickPlay(item) },
                            onToggleWatchlist = { onToggleWatchlist(item) }
                        )
                    } else {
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
    }
}
