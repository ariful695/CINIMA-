package com.ariful.euthopiar.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.CuratedCatalog
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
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
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class StreamingPlatform(
    val id: Int,
    val name: String,
    val brandColor: Color,
    val gradient: List<Color>,
    val badgeText: String,
    val badgeSubText: String = "",
    val tmdbLogoPath: String = "",
    val defaultRegion: String = "IN"
)

val STREAMING_PLATFORMS = listOf(
    StreamingPlatform(
        id = 283,
        name = "Crunchyroll",
        brandColor = Color(0xFFF47521),
        gradient = listOf(Color(0xFFF47521), Color(0xFF6B2200)),
        badgeText = "CR",
        tmdbLogoPath = "/uFL3c4Cq8M6WoLymlC5Y8bmGytV.png",
        defaultRegion = "US"
    ),
    StreamingPlatform(
        id = 8,
        name = "Netflix",
        brandColor = Color(0xFFE50914),
        gradient = listOf(Color(0xFFE50914), Color(0xFF4A0000)),
        badgeText = "N",
        tmdbLogoPath = "/rK1KljqmbvO9HQa1PBFLILWah72.png"
    ),
    StreamingPlatform(
        id = 119,
        name = "Prime Video",
        brandColor = Color(0xFF00A8E1),
        gradient = listOf(Color(0xFF00A8E1), Color(0xFF021B33)),
        badgeText = "P",
        badgeSubText = "video",
        tmdbLogoPath = "/gMZdpavHmxFNnLpMHwVxfqeux2g.png"
    ),
    StreamingPlatform(
        id = 337,
        name = "Disney+",
        brandColor = Color(0xFF113CCF),
        gradient = listOf(Color(0xFF113CCF), Color(0xFF040E3D)),
        badgeText = "D+",
        tmdbLogoPath = "/5eZ872CghnHFLB1j8grszbrx0dx.png"
    ),
    StreamingPlatform(
        id = 350,
        name = "Apple TV+",
        brandColor = Color(0xFFE5E5EA),
        gradient = listOf(Color(0xFF3A3A3C), Color(0xFF1C1C1E)),
        badgeText = "tv+",
        badgeSubText = "Apple",
        tmdbLogoPath = "/v9SnyvYt0U3KGgBH3Sbh3z4yODe.png"
    ),
    StreamingPlatform(
        id = 1899,
        name = "Max",
        brandColor = Color(0xFF002BE7),
        gradient = listOf(Color(0xFF002BE7), Color(0xFF38008F)),
        badgeText = "max",
        tmdbLogoPath = "/skypuy7SXuugIQeYg0IglmzoKaS.png"
    ),
    StreamingPlatform(
        id = 531,
        name = "Paramount+",
        brandColor = Color(0xFF0064FF),
        gradient = listOf(Color(0xFF0064FF), Color(0xFF001B52)),
        badgeText = "P+",
        tmdbLogoPath = "/pkx3klJlwW5JdtaulvDx6hDNtch.png",
        defaultRegion = "US"
    ),
    StreamingPlatform(
        id = 237,
        name = "Sony LIV",
        brandColor = Color(0xFFFF7700),
        gradient = listOf(Color(0xFFFF7700), Color(0xFF3D1300)),
        badgeText = "LIV",
        tmdbLogoPath = "/coM4QWbmIOa0xJ5cGR9BRmoV25B.png"
    ),
    StreamingPlatform(
        id = 232,
        name = "ZEE5",
        brandColor = Color(0xFF8230C6),
        gradient = listOf(Color(0xFF8230C6), Color(0xFF280045)),
        badgeText = "Z5",
        tmdbLogoPath = "/uQvhdtB8skccsGHmvKi3y5bqBsX.png"
    )
)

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
    onToggleWatchlist: (MediaItem) -> Unit,
    pinnedFavorites: List<MediaItem> = emptyList(),
    onTogglePinFavorite: (MediaItem) -> Unit = {}
) {
    var activePlatformHub by remember { mutableStateOf<StreamingPlatform?>(null) }

    // Anime-dominant primary state
    var crunchyrollAnime by remember { mutableStateOf(repository.getCachedCatalogList("provider_283_tv")) }
    var crunchyrollMovies by remember { mutableStateOf(repository.getCachedCatalogList("provider_283_movie")) }
    var trendingAnime by remember { mutableStateOf(repository.getCachedCatalogList("anime_trending")) }
    var topRatedAnime by remember { mutableStateOf(repository.getCachedCatalogList("anime_top")) }
    var animeMovies by remember { mutableStateOf(repository.getCachedCatalogList("anime_movies")) }
    var airingAnime by remember { mutableStateOf(repository.getCachedCatalogList("anime_airing")) }
    var selectedAnimeGenreId by remember { mutableIntStateOf(10759) }
    var animeGenreItems by remember { mutableStateOf(repository.getCachedCatalogList("anime_genre_10759")) }

    // General movies, series & OTT state
    var trendingToday by remember { mutableStateOf(repository.getCachedCatalogList("trending_today")) }
    var trendingMovies by remember { mutableStateOf(repository.getCachedCatalogList("trending_movies")) }
    var popularSeries by remember { mutableStateOf(repository.getCachedCatalogList("popular_series")) }
    var topRated by remember { mutableStateOf(repository.getCachedCatalogList("top_rated")) }
    var netflixCatalog by remember { mutableStateOf(repository.getCachedCatalogList("provider_8_tv")) }
    var primeCatalog by remember { mutableStateOf(repository.getCachedCatalogList("provider_119_movie")) }
    var disneyCatalog by remember { mutableStateOf(repository.getCachedCatalogList("provider_337_tv")) }
    var hindiMovies by remember { mutableStateOf(repository.getCachedCatalogList("lang_hi")) }
    var bengaliMovies by remember { mutableStateOf(repository.getCachedCatalogList("lang_bn")) }

    var selectedGenreId by remember { mutableIntStateOf(878) }
    var genreItems by remember { mutableStateOf(repository.getCachedCatalogList("genre_878")) }
    var isLoading by remember {
        mutableStateOf(
            trendingAnime.isEmpty() && crunchyrollAnime.isEmpty() && trendingToday.isEmpty() && popularSeries.isEmpty()
        )
    }
    var pickedForYou by remember { mutableStateOf(repository.getCachedCatalogList("home_picked_for_you")) }
    var recommendationReason by remember { mutableStateOf("Based on your anime & cinema activity") }

    val smartContinueWatching = remember(continueWatching) {
        continueWatching.sortedWith(
            compareByDescending<WatchProgressItem> { it.updatedAt }
                .thenByDescending { continueProgressRatio(it) }
        )
    }

    LaunchedEffect(smartContinueWatching) {
        if (smartContinueWatching.isNotEmpty()) {
            val animeRecs = loadPersonalizedRecommendations(repository, smartContinueWatching, animeOnly = true)
            if (animeRecs.first.size >= 4) {
                pickedForYou = animeRecs.first
                recommendationReason = animeRecs.second
                repository.saveCatalogList("home_picked_for_you", animeRecs.first)
            } else {
                val mixedRecs = loadPersonalizedRecommendations(repository, smartContinueWatching, animeOnly = false)
                val merged = (animeRecs.first + mixedRecs.first)
                    .distinctBy { "${it.mediaType.value}:${it.id}" }
                    .take(18)
                pickedForYou = merged
                recommendationReason = if (animeRecs.first.isNotEmpty()) animeRecs.second else mixedRecs.second
                if (merged.isNotEmpty()) repository.saveCatalogList("home_picked_for_you", merged)
            }
        } else {
            pickedForYou = emptyList()
        }
    }

    val context = LocalContext.current

    LaunchedEffect(Unit) {
        // Prefetch upcoming home shelf posters right away so scrolling shows images instantly
        runCatching {
            val serverBase = repository.baseUrl()
            val warmupItems = (crunchyrollAnime.take(8) + trendingAnime.take(8) + trendingToday.take(8) + popularSeries.take(8))
                .distinctBy { "${it.mediaType.value}:${it.id}" }
            com.ariful.euthopiar.ui.components.preloadPosterBatch(
                context = context,
                items = warmupItems,
                serverBaseUrl = serverBase,
                limit = 24
            )
        }
        // Smart stale-while-revalidate: keep fresh cached home shelves (< 20 min) instantly with zero redundant requests
        val freshTtlMs = 20L * 60L * 1000L
        coroutineScope {
            // Wave 1: Hero & primary above-the-fold rows load first for fast time-to-first-frame
            if (!repository.isCatalogCacheFresh("provider_283_tv", freshTtlMs)) launch {
                val data = repository.getCrunchyrollAnimeSeries()
                if (data.isNotEmpty()) {
                    crunchyrollAnime = data
                    isLoading = false
                    launch {
                        data.take(4).map { item ->
                            async {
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
                        }.awaitAll()
                    }
                }
            }
            if (!repository.isCatalogCacheFresh("anime_trending", freshTtlMs)) launch {
                val data = repository.getTrendingAnimeToday()
                if (data.isNotEmpty()) {
                    trendingAnime = data
                    isLoading = false
                    launch {
                        data.take(3).map { item ->
                            async {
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
                        }.awaitAll()
                    }
                }
            }
            if (!repository.isCatalogCacheFresh("trending_today", freshTtlMs)) launch {
                val data = repository.getTrendingToday()
                if (data.isNotEmpty()) {
                    trendingToday = data
                    isLoading = false
                    launch {
                        data.take(3).map { item ->
                            async {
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
                        }.awaitAll()
                    }
                }
            }
            if (!repository.isCatalogCacheFresh("trending_movies", freshTtlMs)) launch {
                val data = repository.getTrendingMovies()
                if (data.isNotEmpty()) {
                    trendingMovies = data
                    isLoading = false
                }
            }
            if (!repository.isCatalogCacheFresh("popular_series", freshTtlMs)) launch {
                val data = repository.getPopularTvSeries()
                if (data.isNotEmpty()) {
                    popularSeries = data
                    isLoading = false
                }
            }

            // Wave 2: Secondary anime, OTT platform, and regional shelves staggered briefly (only if stale/missing)
            kotlinx.coroutines.delay(140L)
            if (!repository.isCatalogCacheFresh("provider_283_movie", freshTtlMs)) launch {
                val data = repository.getCrunchyrollAnimeMovies()
                if (data.isNotEmpty()) crunchyrollMovies = data
            }
            if (!repository.isCatalogCacheFresh("anime_top", freshTtlMs)) launch {
                val data = repository.getTopRatedAnime()
                if (data.isNotEmpty()) {
                    topRatedAnime = data
                    isLoading = false
                }
            }
            if (!repository.isCatalogCacheFresh("anime_movies", freshTtlMs)) launch {
                val data = repository.getPopularAnimeMovies()
                if (data.isNotEmpty()) animeMovies = data
            }
            if (!repository.isCatalogCacheFresh("anime_airing", freshTtlMs)) launch {
                val data = repository.getAiringAnime()
                if (data.isNotEmpty()) airingAnime = data
            }
            if (!repository.isCatalogCacheFresh("top_rated", freshTtlMs)) launch {
                val data = repository.getTopRatedMovies()
                if (data.isNotEmpty()) {
                    topRated = data
                    isLoading = false
                }
            }
            if (!repository.isCatalogCacheFresh("provider_8_tv", freshTtlMs)) launch {
                val data = repository.getStreamingProviderCatalog(
                    providerId = 8,
                    mediaType = MediaType.TV,
                    region = "IN",
                    cacheKey = "provider_8_tv"
                )
                if (data.isNotEmpty()) {
                    netflixCatalog = data
                    isLoading = false
                }
            }
            if (!repository.isCatalogCacheFresh("provider_119_movie", freshTtlMs)) launch {
                val data = repository.getStreamingProviderCatalog(
                    providerId = 119,
                    mediaType = MediaType.MOVIE,
                    region = "IN",
                    cacheKey = "provider_119_movie"
                )
                if (data.isNotEmpty()) primeCatalog = data
            }
            if (!repository.isCatalogCacheFresh("provider_337_tv", freshTtlMs)) launch {
                val data = repository.getStreamingProviderCatalog(
                    providerId = 337,
                    mediaType = MediaType.TV,
                    region = "IN",
                    cacheKey = "provider_337_tv"
                )
                if (data.isNotEmpty()) disneyCatalog = data
            }
            if (!repository.isCatalogCacheFresh("lang_hi", freshTtlMs)) launch {
                val data = repository.getMoviesByLanguage("hi")
                if (data.isNotEmpty()) hindiMovies = data
            }
            if (!repository.isCatalogCacheFresh("lang_bn", freshTtlMs)) launch {
                val data = repository.getMoviesByLanguage("bn")
                if (data.isNotEmpty()) bengaliMovies = data
            }
        }
        isLoading = false
    }

    LaunchedEffect(selectedAnimeGenreId) {
        val fresh = repository.getAnimeByGenre(selectedAnimeGenreId)
        if (fresh.isNotEmpty()) animeGenreItems = fresh
    }

    LaunchedEffect(selectedGenreId) {
        val cached = repository.getCachedCatalogList("genre_$selectedGenreId")
        if (cached.isNotEmpty()) genreItems = cached
        val fresh = repository.getByGenre(selectedGenreId)
        if (fresh.isNotEmpty()) genreItems = fresh
    }

    // Anime-dominant Hero Slides: ~6 anime spotlights interleaved with top global cinema/series hits
    val heroSlides = remember(
        crunchyrollAnime, airingAnime, trendingAnime, crunchyrollMovies, animeMovies, topRatedAnime,
        trendingToday, netflixCatalog, popularSeries, trendingMovies
    ) {
        val hasArt: (MediaItem) -> Boolean = { !it.posterPath.isNullOrBlank() || !it.backdropPath.isNullOrBlank() }
        val latestCrunchyroll = (crunchyrollAnime + crunchyrollMovies)
            .filter { hasArt(it) && it.releaseDate.length >= 4 }
            .sortedWith(
                compareByDescending<MediaItem> { !it.backdropPath.isNullOrBlank() }
                    .thenByDescending { it.releaseDate }
                    .thenByDescending { it.voteAverage }
            )
        val latestAnime = (airingAnime + trendingAnime + animeMovies + topRatedAnime)
            .filter { hasArt(it) }
            .sortedWith(
                compareByDescending<MediaItem> { !it.backdropPath.isNullOrBlank() }
                    .thenByDescending { it.releaseDate }
                    .thenByDescending { it.voteAverage }
            )
        val topGeneral = (trendingToday + netflixCatalog + popularSeries + trendingMovies)
            .filter { hasArt(it) }
        val combined = buildList {
            // Pattern: Anime, Anime, Anime, Global Hit, Anime, Anime, Global Hit, Anime
            val animePool = (latestCrunchyroll + latestAnime + trendingAnime.filter(hasArt) + crunchyrollAnime.filter(hasArt))
                .distinctBy { "${it.mediaType.value}:${it.id}" }
            val generalPool = topGeneral
                .filterNot { g -> animePool.any { it.id == g.id && it.mediaType == g.mediaType } }
                .distinctBy { "${it.mediaType.value}:${it.id}" }
            addAll(animePool.take(3))
            generalPool.getOrNull(0)?.let { add(it) }
            addAll(animePool.drop(3).take(2))
            generalPool.getOrNull(1)?.let { add(it) }
            addAll(animePool.drop(5))
            addAll(generalPool.drop(2))
        }
        combined
            .distinctBy { "${it.mediaType.value}:${it.id}" }
            .take(8)
    }

    activePlatformHub?.let { platform ->
        BackHandler { activePlatformHub = null }
        StreamingPlatformCatalogView(
            platform = platform,
            repository = repository,
            isInWatchlist = isInWatchlist,
            onOpenDetails = onOpenDetails,
            onQuickPlay = onQuickPlay,
            onToggleWatchlist = onToggleWatchlist,
            onBack = { activePlatformHub = null }
        )
        return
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
        item(key = "hero", contentType = "hero") {
            HeroCarouselBanner(
                slides = heroSlides,
                repository = repository,
                isInWatchlist = isInWatchlist,
                onPlayClick = onQuickPlay,
                onDetailsClick = onOpenDetails,
                onToggleWatchlist = onToggleWatchlist,
                scrollParallaxProvider = {
                    if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 500f
                }
            )
        }

        item(key = "streamingPlatformsRow", contentType = "platforms") {
            StreamingPlatformsSection(
                platforms = STREAMING_PLATFORMS,
                onSelectPlatform = { activePlatformHub = it }
            )
        }

        if (pinnedFavorites.isNotEmpty()) {
            item(key = "pinnedFavorites", contentType = "carousel") {
                MediaCarouselSection(
                    title = "Pinned Favorites",
                    subtitle = "Quick access to your pinned movies, shows & anime",
                    items = pinnedFavorites,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        if (smartContinueWatching.isNotEmpty()) {
            item(key = "continue", contentType = "continue") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CarouselRowHeader(
                        title = "Continue Watching",
                        subtitle = "Sorted by your latest activity · Resume or jump straight in",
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
                        items(
                            items = smartContinueWatching.distinctBy { it.key },
                            key = { it.key },
                            contentType = { "continueCard" }
                        ) { progress ->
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

        // ====== ANIME-DOMINANT PRIMARY SECTIONS ======
        item(key = "animeTrending", contentType = "carousel") {
            MediaCarouselSection(
                title = "Top 10 Anime on AVOPLAY",
                subtitle = "Most popular Japanese animation series today",
                items = trendingAnime.take(10),
                isLoading = isLoading && trendingAnime.isEmpty(),
                ranked = true,
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (crunchyrollAnime.isNotEmpty()) {
            item(key = "crunchyrollSeries") {
                MediaCarouselSection(
                    title = "Crunchyroll Simulcasts",
                    subtitle = "Popular seasonal anime series from Crunchyroll",
                    items = crunchyrollAnime,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        if (airingAnime.isNotEmpty()) {
            item(key = "animeAiring") {
                MediaCarouselSection(
                    title = "Currently Airing Episodes",
                    subtitle = "New anime episodes broadcasting this season",
                    items = airingAnime,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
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

        if (topRatedAnime.isNotEmpty() || isLoading) {
            item(key = "animeTop") {
                MediaCarouselSection(
                    title = "Top Rated Anime Masterpieces",
                    subtitle = "Highest-rated anime series of all time",
                    items = topRatedAnime,
                    isLoading = isLoading && topRatedAnime.isEmpty(),
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        if (crunchyrollMovies.isNotEmpty() || animeMovies.isNotEmpty()) {
            item(key = "animeMovies") {
                val combinedFilms = (crunchyrollMovies + animeMovies).distinctBy { "${it.mediaType.value}:${it.id}" }
                MediaCarouselSection(
                    title = "Anime Theatrical Films",
                    subtitle = "Feature films & cinematic releases",
                    items = combinedFilms,
                    isLoading = false,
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
                    selectedId = selectedAnimeGenreId,
                    onSelect = { selectedAnimeGenreId = it }
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(animeGenreItems.distinctBy { "${it.mediaType.value}-${it.id}" }, key = { "ag-$selectedAnimeGenreId-${it.mediaType.value}-${it.id}" }) { item ->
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

        // ====== MOVIES & SERIES SECTIONS ======
        item(key = "trendingToday") {
            MediaCarouselSection(
                title = "Top 10 Movies & Shows",
                items = trendingToday.take(10),
                isLoading = isLoading && trendingToday.isEmpty(),
                ranked = true,
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (netflixCatalog.isNotEmpty()) {
            item(key = "netflixCatalog") {
                MediaCarouselSection(
                    title = "Netflix Originals & Hits",
                    subtitle = "Popular series catalog from Netflix",
                    items = netflixCatalog,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        if (primeCatalog.isNotEmpty()) {
            item(key = "primeCatalog") {
                MediaCarouselSection(
                    title = "Prime Video",
                    subtitle = "Trending movies streaming on Prime",
                    items = primeCatalog,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        if (disneyCatalog.isNotEmpty()) {
            item(key = "disneyCatalog") {
                MediaCarouselSection(
                    title = "Disney+",
                    subtitle = "Top series & originals on Disney+",
                    items = disneyCatalog,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        item(key = "popularSeries") {
            MediaCarouselSection(
                title = "Popular Series",
                subtitle = "Trending shows with full season support",
                items = popularSeries,
                isLoading = isLoading && popularSeries.isEmpty(),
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
                isLoading = isLoading && topRated.isEmpty(),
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
                CarouselRowHeader(title = "Browse Movies & Shows by Genre")
                GenreChipsRow(
                    genres = CuratedCatalog.TMDB_GENRES,
                    selectedId = selectedGenreId,
                    onSelect = { selectedGenreId = it }
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(genreItems.distinctBy { "${it.mediaType.value}-${it.id}" }, key = { "g-$selectedGenreId-${it.mediaType.value}-${it.id}" }) { item ->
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
fun StreamingPlatformsSection(
    platforms: List<StreamingPlatform>,
    onSelectPlatform: (StreamingPlatform) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CarouselRowHeader(
            title = "Streaming Networks"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(platforms, key = { it.id }) { platform ->
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(platform.gradient))
                        .border(
                            1.5.dp,
                            platform.brandColor.copy(alpha = 0.65f),
                            CircleShape
                        )
                        .clickable { onSelectPlatform(platform) },
                    contentAlignment = Alignment.Center
                ) {
                    if (platform.tmdbLogoPath.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data("https://image.tmdb.org/t/p/w300${platform.tmdbLogoPath}")
                                .crossfade(true)
                                .build(),
                            contentDescription = platform.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.linearGradient(platform.gradient)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = platform.badgeText,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            },
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.linearGradient(platform.gradient)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = platform.badgeText,
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        )
                    } else {
                        Text(
                            text = platform.badgeText,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StreamingPlatformCatalogView(
    platform: StreamingPlatform,
    repository: AvoRepository,
    isInWatchlist: (MediaItem) -> Boolean,
    onOpenDetails: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    onBack: () -> Unit
) {
    var tvItems by remember(platform.id) {
        mutableStateOf(repository.getCachedCatalogList("provider_${platform.id}_tv"))
    }
    var movieItems by remember(platform.id) {
        mutableStateOf(repository.getCachedCatalogList("provider_${platform.id}_movie"))
    }
    var selectedTab by remember { mutableStateOf("All") } // "All", "Series", "Movies"
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember(platform.id) {
        mutableStateOf(tvItems.isEmpty() && movieItems.isEmpty())
    }

    LaunchedEffect(platform.id) {
        coroutineScope {
            launch {
                val tv = repository.getStreamingProviderCatalog(
                    providerId = platform.id,
                    mediaType = MediaType.TV,
                    region = platform.defaultRegion,
                    cacheKey = "provider_${platform.id}_tv"
                )
                if (tv.isNotEmpty()) {
                    tvItems = tv
                    isLoading = false
                }
            }
            launch {
                val mov = repository.getStreamingProviderCatalog(
                    providerId = platform.id,
                    mediaType = MediaType.MOVIE,
                    region = platform.defaultRegion,
                    cacheKey = "provider_${platform.id}_movie"
                )
                if (mov.isNotEmpty()) {
                    movieItems = mov
                    isLoading = false
                }
            }
        }
        isLoading = false
    }

    val combinedItems = remember(tvItems, movieItems, selectedTab, searchQuery) {
        val base = when (selectedTab) {
            "Series" -> tvItems
            "Movies" -> movieItems
            else -> (tvItems + movieItems).distinctBy { "${it.mediaType.value}:${it.id}" }
        }
        if (searchQuery.isBlank()) {
            base
        } else {
            val q = searchQuery.trim().lowercase()
            base.filter { it.title.lowercase().contains(q) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.VoidBlack)
            .statusBarsPadding()
    ) {
        // Platform Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            if (platform.tmdbLogoPath.isNotBlank()) {
                AsyncImage(
                    model = "https://image.tmdb.org/t/p/w300${platform.tmdbLogoPath}",
                    contentDescription = platform.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(1.dp, platform.brandColor.copy(alpha = 0.6f), CircleShape)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${platform.name} Catalog",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${combinedItems.size} titles found",
                    color = platform.brandColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Tab Selector & Search Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("All", "Series", "Movies").forEach { tab ->
                val active = selectedTab == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) platform.brandColor else Color(0xFF1E1E24))
                        .clickable { selectedTab = tab }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = tab,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }

            // Search Bar
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1C1C22))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = Color.Gray,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                        cursorBrush = SolidColor(platform.brandColor),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        decorationBox = { innerTextField ->
                            if (searchQuery.isBlank()) {
                                Text(
                                    text = "Filter titles...",
                                    color = Color.Gray,
                                    fontSize = 12.sp
                                )
                            }
                            innerTextField()
                        }
                    )
                    if (searchQuery.isNotBlank()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = Color.Gray,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Catalog 3-Column Grid
        if (isLoading && combinedItems.isEmpty()) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeat(3) {
                            ShimmerBox(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(168.dp)
                            )
                        }
                    }
                }
            }
        } else if (combinedItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No titles found matching \"$searchQuery\"",
                    color = Color.Gray,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(combinedItems.chunked(3)) { rowChunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowChunk.forEach { item ->
                            Box(modifier = Modifier.weight(1f)) {
                                PosterMediaCard(
                                    item = item,
                                    isInWatchlist = isInWatchlist(item),
                                    onCardClick = { onOpenDetails(item) },
                                    onQuickPlay = { onQuickPlay(item) },
                                    onToggleWatchlist = { onToggleWatchlist(item) }
                                )
                            }
                        }
                        repeat(3 - rowChunk.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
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
    var crunchyrollAnime by remember { mutableStateOf(repository.getCachedCatalogList("provider_283_tv")) }
    var crunchyrollMovies by remember { mutableStateOf(repository.getCachedCatalogList("provider_283_movie")) }
    var trendingAnime by remember { mutableStateOf(repository.getCachedCatalogList("anime_trending")) }
    var topRatedAnime by remember { mutableStateOf(repository.getCachedCatalogList("anime_top")) }
    var animeMovies by remember { mutableStateOf(repository.getCachedCatalogList("anime_movies")) }
    var airingAnime by remember { mutableStateOf(repository.getCachedCatalogList("anime_airing")) }
    var selectedGenreId by remember { mutableIntStateOf(10759) }
    var genreItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isLoading by remember {
        mutableStateOf(
            trendingAnime.isEmpty() && crunchyrollAnime.isEmpty() && topRatedAnime.isEmpty()
        )
    }
    var pickedForYou by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var recommendationReason by remember { mutableStateOf("Based on your anime watch activity") }

    val context = LocalContext.current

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
        coroutineScope {
            launch {
                val data = repository.getCrunchyrollAnimeSeries()
                if (data.isNotEmpty()) {
                    crunchyrollAnime = data
                    isLoading = false
                    launch {
                        data.take(6).map { item ->
                            async {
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
                        }.awaitAll()
                    }
                }
            }
            launch {
                val data = repository.getCrunchyrollAnimeMovies()
                if (data.isNotEmpty()) crunchyrollMovies = data
            }
            launch {
                val data = repository.getTrendingAnimeToday()
                if (data.isNotEmpty()) {
                    trendingAnime = data
                    isLoading = false
                }
            }
            launch {
                val data = repository.getTopRatedAnime()
                if (data.isNotEmpty()) {
                    topRatedAnime = data
                    isLoading = false
                }
            }
            launch {
                val data = repository.getPopularAnimeMovies()
                if (data.isNotEmpty()) animeMovies = data
            }
            launch {
                val data = repository.getAiringAnime()
                if (data.isNotEmpty()) airingAnime = data
            }
        }
        isLoading = false
    }

    LaunchedEffect(selectedGenreId) {
        genreItems = repository.getAnimeByGenre(selectedGenreId)
    }

    val animeHeroSlides = remember(crunchyrollAnime, airingAnime, trendingAnime, crunchyrollMovies, animeMovies, topRatedAnime) {
        val hasArt: (MediaItem) -> Boolean = { !it.backdropPath.isNullOrBlank() || !it.posterPath.isNullOrBlank() }
        val latestCrunchyroll = (crunchyrollAnime + crunchyrollMovies)
            .filter { hasArt(it) && it.releaseDate.length >= 4 }
            .sortedWith(
                compareByDescending<MediaItem> { !it.backdropPath.isNullOrBlank() }
                    .thenByDescending { it.releaseDate }
                    .thenByDescending { it.voteAverage }
            )
        val latestOther = (airingAnime + trendingAnime + animeMovies)
            .filter { hasArt(it) && it.releaseDate.length >= 4 }
            .sortedWith(
                compareByDescending<MediaItem> { !it.backdropPath.isNullOrBlank() }
                    .thenByDescending { it.releaseDate }
                    .thenByDescending { it.voteAverage }
            )
        val combined = buildList {
            val max = maxOf(latestCrunchyroll.size, latestOther.size)
            for (i in 0 until max) {
                latestCrunchyroll.getOrNull(i)?.let { add(it) }
                latestOther.getOrNull(i)?.let { add(it) }
            }
            addAll(crunchyrollAnime.filter(hasArt))
            addAll(airingAnime.filter(hasArt))
            addAll(trendingAnime.filter(hasArt))
            addAll(topRatedAnime.filter(hasArt))
        }
        combined
            .distinctBy { "${it.mediaType.value}:${it.id}" }
            .take(8)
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
                onToggleWatchlist = onToggleWatchlist,
                scrollParallaxProvider = {
                    if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 500f
                }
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
                subtitle = "Top 10 most popular Japanese animation series today",
                items = trendingAnime.take(10),
                isLoading = isLoading && trendingAnime.isEmpty(),
                ranked = true,
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (crunchyrollAnime.isNotEmpty()) {
            item(key = "crunchyrollSeries") {
                MediaCarouselSection(
                    title = "Crunchyroll Simulcasts",
                    subtitle = "Popular seasonal series from Crunchyroll",
                    items = crunchyrollAnime,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        if (airingAnime.isNotEmpty()) {
            item(key = "animeAiring") {
                MediaCarouselSection(
                    title = "Currently Airing Episodes",
                    subtitle = "New episodes broadcasting this season",
                    items = airingAnime,
                    isLoading = false,
                    isInWatchlist = isInWatchlist,
                    onOpenDetails = onOpenDetails,
                    onQuickPlay = onQuickPlay,
                    onToggleWatchlist = onToggleWatchlist
                )
            }
        }

        item(key = "animeTop") {
            MediaCarouselSection(
                title = "Top Rated Masterpieces",
                subtitle = "Highest-rated anime series of all time",
                items = topRatedAnime,
                isLoading = isLoading && topRatedAnime.isEmpty(),
                isInWatchlist = isInWatchlist,
                onOpenDetails = onOpenDetails,
                onQuickPlay = onQuickPlay,
                onToggleWatchlist = onToggleWatchlist
            )
        }

        if (crunchyrollMovies.isNotEmpty() || animeMovies.isNotEmpty()) {
            item(key = "animeMovies") {
                val combinedFilms = (crunchyrollMovies + animeMovies).distinctBy { it.id }
                MediaCarouselSection(
                    title = "Anime Theatrical Films",
                    subtitle = "Feature films & cinematic releases",
                    items = combinedFilms,
                    isLoading = false,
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(genreItems.distinctBy { "${it.mediaType.value}-${it.id}" }, key = { "ag-$selectedGenreId-${it.mediaType.value}-${it.id}" }) { item ->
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(6) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(112.dp)
                            .height(160.dp),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }
        } else {
            val safeItems = remember(items) { items.distinctBy { "${it.mediaType.value}-${it.id}" } }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(safeItems, key = { _, it -> "${it.mediaType.value}-${it.id}" }) { index, item ->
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
