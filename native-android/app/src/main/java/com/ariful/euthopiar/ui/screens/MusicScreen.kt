package com.ariful.euthopiar.ui.screens

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.FlixMusicDiscover
import com.ariful.euthopiar.data.MusicAlbum
import com.ariful.euthopiar.data.MusicArtist
import com.ariful.euthopiar.data.MusicArtistDetails
import com.ariful.euthopiar.data.MusicTrack
import com.ariful.euthopiar.data.MusicPlaylist
import com.ariful.euthopiar.data.DownloadedMusicTrack
import com.ariful.euthopiar.music.autoplay.Origin
import com.ariful.euthopiar.music.search.MusicSearchEngine
import com.ariful.euthopiar.music.search.TopSearchResult
import com.ariful.euthopiar.music.search.UnifiedSearchResults
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import com.ariful.euthopiar.ui.components.EqualizerBars
import com.ariful.euthopiar.ui.components.ScallopActionButton
import com.ariful.euthopiar.ui.components.ScallopCookieShape
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.elasticLogoRubber
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.AvoThemePalette
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import com.ariful.euthopiar.ui.theme.LocalAvoThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RhythmCardBg: Color @Composable get() = AvoColors.CardDark
private val RhythmSubText: Color @Composable get() = AvoColors.TextSecondary
private val RhythmLavenderSoft = Color(0xFFC9BEFF)

@Composable
private fun rememberDominantArtworkColor(
    imageUrl: String?,
    fallback: Color? = null,
): Color {
    val fallbackColor = fallback ?: LocalAccentColor.current
    val context = LocalContext.current
    var extracted by remember(imageUrl) { mutableStateOf(fallbackColor) }
    LaunchedEffect(imageUrl) {
        val url = imageUrl?.trim().orEmpty()
        if (!url.startsWith("http", ignoreCase = true)) {
            extracted = fallbackColor
            return@LaunchedEffect
        }
        val color = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(48)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult
                val bmp = result?.drawable?.toBitmap(48, 48) ?: return@runCatching fallbackColor
                val hsv = FloatArray(3)
                val bucketCounts = HashMap<Int, Pair<Double, Triple<Double, Double, Double>>>()
                for (y in 0 until bmp.height step 2) {
                    for (x in 0 until bmp.width step 2) {
                        val px = bmp.getPixel(x, y)
                        val alpha = AndroidColor.alpha(px)
                        if (alpha < 128) continue
                        AndroidColor.colorToHSV(px, hsv)
                        val sat = hsv[1]
                        val bri = hsv[2]
                        if (bri < 0.14f || bri > 0.94f) continue
                        val weight = (0.35 + sat * 1.9 + (1.0 - kotlin.math.abs(bri - 0.55))).coerceAtLeast(0.1)
                        val bucket = ((hsv[0] / 20f).toInt().coerceIn(0, 17)) * 4 + (sat * 3f).toInt().coerceIn(0, 3)
                        val prev = bucketCounts[bucket]
                        val r = AndroidColor.red(px).toDouble()
                        val g = AndroidColor.green(px).toDouble()
                        val b = AndroidColor.blue(px).toDouble()
                        if (prev == null) {
                            bucketCounts[bucket] = weight to Triple(r * weight, g * weight, b * weight)
                        } else {
                            bucketCounts[bucket] = (prev.first + weight) to Triple(
                                prev.second.first + r * weight,
                                prev.second.second + g * weight,
                                prev.second.third + b * weight,
                            )
                        }
                    }
                }
                val best = bucketCounts.values.maxByOrNull { it.first }
                if (best != null && best.first > 0.0) {
                    val r = (best.second.first / best.first).toInt().coerceIn(24, 215)
                    val g = (best.second.second / best.first).toInt().coerceIn(20, 215)
                    val b = (best.second.third / best.first).toInt().coerceIn(28, 225)
                    Color(r, g, b)
                } else fallbackColor
            }.getOrDefault(fallbackColor)
        }
        extracted = color
    }
    return animateColorAsState(targetValue = extracted, animationSpec = tween(420), label = "dominantArtworkColor").value
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    repository: AvoRepository,
    controller: MusicPlayerController,
    listState: LazyListState,
    likedTracks: List<MusicTrack>,
    downloadedTracks: List<DownloadedMusicTrack>,
    playlists: List<MusicPlaylist>,
    onToggleLike: (MusicTrack) -> Unit,
    onDownloadTrack: (MusicTrack) -> Unit,
    onDownloadAlbum: (List<MusicTrack>) -> Unit = { list -> list.forEach(onDownloadTrack) },
    onRemoveDownload: (DownloadedMusicTrack) -> Unit,
    onPlayDownloaded: (DownloadedMusicTrack, List<MusicTrack>) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (String, MusicTrack) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenNowPlaying: () -> Unit,
    startInSearch: Boolean = false,
    onSearchModeChanged: (Boolean) -> Unit = {},
    bottomOverlayHeight: Dp = 175.dp
) {
    // Music has its own fixed Rhythm Studio palette and does not inherit Settings theme changes.
    val musicPalette = AvoThemePalette(
        background = Color(0xFF100E14),
        surface = Color(0xFF1D1B22),
        card = Color(0xFF1D1B22),
        tile = Color(0xFF17151D),
        dock = Color(0xF5100E14),
        border = Color(0x24FFFFFF),
        borderStrong = Color(0x38FFFFFF),
        fill = Color(0x14FFFFFF),
        fillStrong = Color(0x26FFFFFF),
        textPrimary = Color(0xFFF4F0FF),
        textSecondary = Color(0xFFA79FC0),
        textMuted = Color(0xFF777184)
    )
    val musicAccent = Color(0xFF5842B8)
    CompositionLocalProvider(
        LocalAvoThemePalette provides musicPalette,
        LocalAccentColor provides musicAccent
    ) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = musicAccent,
                onPrimary = Color.White,
                secondary = Color(0xFFC9BEFF),
                background = musicPalette.background,
                onBackground = musicPalette.textPrimary,
                surface = musicPalette.surface,
                onSurface = musicPalette.textPrimary,
                surfaceVariant = musicPalette.tile,
                onSurfaceVariant = musicPalette.textSecondary,
                outline = musicPalette.border
            ),
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            MusicScreenContent(
                repository = repository, controller = controller, listState = listState,
                likedTracks = likedTracks, downloadedTracks = downloadedTracks, playlists = playlists,
                onToggleLike = onToggleLike, onDownloadTrack = onDownloadTrack, onDownloadAlbum = onDownloadAlbum,
                onRemoveDownload = onRemoveDownload, onPlayDownloaded = onPlayDownloaded,
                onCreatePlaylist = onCreatePlaylist, onAddTrackToPlaylist = onAddTrackToPlaylist,
                onDeletePlaylist = onDeletePlaylist, onOpenNowPlaying = onOpenNowPlaying,
                startInSearch = startInSearch, onSearchModeChanged = onSearchModeChanged,
                bottomOverlayHeight = bottomOverlayHeight
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicScreenContent(
    repository: AvoRepository,
    controller: MusicPlayerController,
    listState: LazyListState,
    likedTracks: List<MusicTrack>,
    downloadedTracks: List<DownloadedMusicTrack>,
    playlists: List<MusicPlaylist>,
    onToggleLike: (MusicTrack) -> Unit,
    onDownloadTrack: (MusicTrack) -> Unit,
    onDownloadAlbum: (List<MusicTrack>) -> Unit = { list -> list.forEach(onDownloadTrack) },
    onRemoveDownload: (DownloadedMusicTrack) -> Unit,
    onPlayDownloaded: (DownloadedMusicTrack, List<MusicTrack>) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (String, MusicTrack) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenNowPlaying: () -> Unit,
    startInSearch: Boolean = false,
    onSearchModeChanged: (Boolean) -> Unit = {},
    bottomOverlayHeight: Dp = 175.dp
) {
    val context = LocalContext.current
    val searchAccent = RhythmLavenderSoft
    val searchCanvas = AvoColors.BgDark
    val searchCard = AvoColors.CardDark
    val searchPill = AvoColors.TileDark
    val searchChip = AvoColors.TileDark
    val searchIconBubble = searchAccent.copy(alpha = 0.18f)
    val searchButtonSecondary = AvoColors.TileDark
    val searchOutline = AvoColors.GlassBorder
    val searchText = AvoColors.TextPrimary
    val searchMuted = AvoColors.TextSecondary
    val searchHeading = searchAccent
    val scope = rememberCoroutineScope()
    var musicSubView by remember(startInSearch) { mutableStateOf(if (startInSearch) "search" else "home") } // home | explore | library | search | album | artist | detail
    SideEffect { onSearchModeChanged(musicSubView == "search") }
    DisposableEffect(Unit) {
        onDispose { onSearchModeChanged(false) }
    }
    var prevSubView by remember { mutableStateOf("home") }
    var libraryFilter by remember { mutableStateOf("liked") }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var trackToAddToPlaylist by remember { mutableStateOf<MusicTrack?>(null) }
    var songs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var smartMixTracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var serverRecent by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var albums by remember { mutableStateOf<List<MusicAlbum>>(emptyList()) }
    var artists by remember { mutableStateOf<List<MusicArtist>>(emptyList()) }
    var flixDiscover by remember { mutableStateOf(FlixMusicDiscover()) }
    var flixTab by remember { mutableStateOf("top") } // top | trending | audius | playlists
    var showAllAlbums by remember { mutableStateOf(false) }
    var topSongsWindow by remember { mutableStateOf("30d") } // 30d | all

    // Search state (Spotify-style unified + 150ms debounced local+remote index)
    var searchQuery by remember { mutableStateOf("") }
    var remoteSearchPayload by remember { mutableStateOf(AvoRepository.MusicSearchPayload()) }
    var searchSuggestions by remember { mutableStateOf(AvoRepository.MusicSearchSuggestions()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchFilter by remember { mutableStateOf("All") }
    var searchCommitted by remember { mutableStateOf(false) }

    // Keep suggestion taps safe even when a provider returns incomplete catalogue metadata.
    fun commitSearchSuggestion(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isBlank()) return
        searchQuery = query
        searchFilter = "All"
        searchCommitted = true
        runCatching { controller.addSearchHistory(query) }
    }

    fun playSearchSuggestion(track: MusicTrack, contextTracks: List<MusicTrack>) {
        if (track.id.isBlank()) return
        val safeContext = contextTracks.filter { it.id.isNotBlank() }.distinctBy { it.id }
        runCatching { controller.playTrack(track, safeContext) }
    }

    // Dedicated Album Page state
    var activeAlbum by remember { mutableStateOf<MusicAlbum?>(null) }
    var albumLoading by remember { mutableStateOf(false) }

    // Dedicated Artist Page state
    var activeArtist by remember { mutableStateOf<MusicArtist?>(null) }
    var artistDetails by remember { mutableStateOf<MusicArtistDetails?>(null) }
    var artistLoading by remember { mutableStateOf(false) }
    var artistDiscoFilter by remember { mutableStateOf("all") } // all | Album | Single | Compilation

    // Playlist / curated detail state
    var detailPlaylistId by remember { mutableStateOf<String?>(null) }
    var detailTitle by remember { mutableStateOf("") }
    var detailSubtitle by remember { mutableStateOf("") }
    var detailImageUrl by remember { mutableStateOf("") }
    var detailQuery by remember { mutableStateOf("") }
    var detailTracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var detailLoading by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(true) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }

    fun navigateToSubView(target: String) {
        if (musicSubView !in listOf("album", "artist", "detail")) {
            prevSubView = musicSubView
        }
        musicSubView = target
    }

    fun openAlbumPage(album: MusicAlbum) {
        navigateToSubView("album")
        activeAlbum = album
        albumLoading = true
        scope.launch {
            val loaded = runCatching {
                repository.getMusicAlbumDetails(
                    id = album.id,
                    titleHint = album.title,
                    artistHint = album.artist
                )
            }.getOrNull()
            if (loaded != null) {
                activeAlbum = album.copy(
                    title = loaded.title.ifBlank { album.title },
                    artist = loaded.artist.ifBlank { album.artist },
                    coverUrl = loaded.coverUrl.ifBlank { album.coverUrl },
                    year = loaded.year.ifBlank { album.year },
                    artistId = loaded.artistId.ifBlank { album.artistId },
                    albumType = loaded.albumType.ifBlank { album.albumType },
                    releaseDate = loaded.releaseDate.ifBlank { album.releaseDate },
                    songCount = loaded.tracks.size.coerceAtLeast(loaded.songCount),
                    genre = loaded.genre.ifBlank { album.genre },
                    tracks = loaded.tracks
                )
            }
            albumLoading = false
        }
    }

    fun openAlbumFromTrack(track: MusicTrack) {
        val seedTitle = track.album.ifBlank { track.title }
        openAlbumPage(
            MusicAlbum(
                id = track.albumId.ifBlank { seedTitle },
                title = seedTitle,
                artist = track.artist,
                coverUrl = track.coverUrl,
                year = track.releaseYear,
                artistId = track.artistId,
                albumType = if (track.album.isBlank()) "Single" else "Album",
                releaseDate = track.releaseYear,
                genre = track.genre,
                tracks = listOf(track)
            )
        )
    }

    fun openArtistPage(artist: MusicArtist) {
        navigateToSubView("artist")
        activeArtist = artist
        artistDetails = null
        artistDiscoFilter = "all"
        artistLoading = true
        scope.launch {
            val loaded = runCatching {
                repository.getMusicArtistDetails(id = artist.id, nameHint = artist.name)
            }.getOrNull()
            if (loaded != null) {
                artistDetails = loaded
                activeArtist = loaded.artist.copy(
                    imageUrl = loaded.artist.imageUrl.ifBlank { artist.imageUrl }
                )
            }
            artistLoading = false
        }
    }

    fun openArtistByName(name: String, idHint: String = "", imageHint: String = "") {
        val cleanName = name.split(",").firstOrNull()?.trim().orEmpty().ifBlank { name.trim() }
        if (cleanName.isBlank()) return
        val matched = artists.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        openArtistPage(
            matched ?: MusicArtist(
                id = idHint.ifBlank { cleanName },
                name = cleanName,
                imageUrl = imageHint
            )
        )
    }

    fun openPlaylistDetail(playlist: MusicPlaylist) {
        navigateToSubView("detail")
        detailTitle = playlist.title
        detailSubtitle = "${playlist.creator} · ${playlist.trackCount} tracks"
        detailImageUrl = playlist.coverUrl
        detailPlaylistId = playlist.id
        detailQuery = ""
        detailTracks = playlist.tracks
    }

    LaunchedEffect(Unit) {
        loading = true
        coroutineScope {
            val trendingDef = async { repository.getMusicTrending() }
            val flixDef = async { repository.getMusicFlixDiscover() }
            val data = trendingDef.await()
            songs = data.songs
            albums = data.albums
            artists = data.artists
            serverRecent = data.recentlyPlayed
            flixDiscover = flixDef.await()
        }
        loading = false
        controller.refreshInsights()
    }

    LaunchedEffect(controller.recentTracks) {
        val history = controller.recentTracks
        val topGenre = history.asSequence()
            .map { it.genre.trim() }
            .filter { it.isNotBlank() }
            .groupingBy { it.lowercase() }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        val discovered = if (!topGenre.isNullOrBlank()) {
            runCatching { repository.searchMusic(topGenre) }.getOrDefault(emptyList())
        } else emptyList()
        smartMixTracks = (history + discovered)
            .distinctBy { it.id }
            .take(24)
    }

    // Match Metrolist's search flow: fetch lightweight suggestions while typing,
    // and run the full catalogue search only after the user submits a query.
    LaunchedEffect(searchQuery, musicSubView, searchCommitted) {
        if (musicSubView != "search" || !searchCommitted) {
            remoteSearchPayload = AvoRepository.MusicSearchPayload()
            searchLoading = false
            return@LaunchedEffect
        }
        val q = searchQuery.trim()
        if (q.isBlank()) {
            remoteSearchPayload = AvoRepository.MusicSearchPayload()
            searchLoading = false
            return@LaunchedEffect
        }
        delay(280L)
        searchLoading = true
        val result = runCatching { repository.searchMusicCatalog(q) }
            .getOrDefault(AvoRepository.MusicSearchPayload())
        if (searchQuery.trim() == q && musicSubView == "search" && searchCommitted) {
            remoteSearchPayload = result
        }
        searchLoading = false
    }

    LaunchedEffect(searchQuery, musicSubView, searchCommitted) {
        val q = searchQuery.trim()
        if (musicSubView != "search" || searchCommitted || q.length < 2) {
            searchSuggestions = AvoRepository.MusicSearchSuggestions()
            return@LaunchedEffect
        }
        delay(300L)
        val result = runCatching { repository.getMusicSearchSuggestions(q) }
            .getOrDefault(AvoRepository.MusicSearchSuggestions())
        if (searchQuery.trim() == q && musicSubView == "search" && !searchCommitted) {
            searchSuggestions = result
        }
    }

    LaunchedEffect(detailQuery, musicSubView) {
        if (musicSubView != "detail") return@LaunchedEffect
        val query = detailQuery.trim()
        if (query.isBlank()) return@LaunchedEffect
        detailLoading = true
        detailTracks = runCatching { repository.searchMusic(query) }.getOrDefault(emptyList())
        detailLoading = false
    }

    LaunchedEffect(detailPlaylistId, musicSubView) {
        val playlistId = detailPlaylistId ?: return@LaunchedEffect
        if (musicSubView != "detail") return@LaunchedEffect
        detailLoading = true
        val playlist = runCatching { repository.getMusicPlaylistDetails(playlistId) }.getOrNull()
        detailTracks = playlist?.tracks.orEmpty()
        detailLoading = false
    }

    val heroTracks = remember(songs, flixDiscover) {
        (songs.ifEmpty { flixDiscover.topTracks }).take(6)
    }

    val recentlyPlayedList = remember(controller.recentTracks, serverRecent, songs) {
        (controller.recentTracks + serverRecent + songs).distinctBy { it.id }.take(12)
    }

    val allTimePlayMap = remember(controller.listeningInsights.allTimeTopTracks) {
        controller.listeningInsights.allTimeTopTracks.associate { it.first.id to it.second }
    }

    val localCatalogTracks = remember(
        songs,
        serverRecent,
        smartMixTracks,
        controller.madeForYouTracks,
        likedTracks,
        downloadedTracks,
        flixDiscover
    ) {
        (
            songs +
                serverRecent +
                smartMixTracks +
                controller.madeForYouTracks +
                likedTracks +
                downloadedTracks.map { it.track } +
                flixDiscover.topTracks +
                flixDiscover.trendingTracks +
                flixDiscover.audiusTracks
            ).distinctBy { it.id }
    }

    val unifiedSearchResults = remember(
        searchQuery,
        remoteSearchPayload,
        localCatalogTracks,
        albums,
        artists,
        playlists,
        flixDiscover.playlists,
        allTimePlayMap,
        likedTracks,
        controller.dislikedTrackIds,
        controller.searchClickCounts
    ) {
        if (searchQuery.isBlank()) {
            UnifiedSearchResults()
        } else {
            runCatching {
                MusicSearchEngine.rankUnified(
                query = searchQuery,
                remote = remoteSearchPayload,
                localTracks = localCatalogTracks,
                localAlbums = albums,
                localArtists = artists,
                localPlaylists = playlists + flixDiscover.playlists,
                playCounts = allTimePlayMap,
                likedIds = likedTracks.map { it.id }.toSet(),
                dislikedIds = controller.dislikedTrackIds,
                searchClickCounts = controller.searchClickCounts
                )
            }.getOrElse { UnifiedSearchResults(query = searchQuery) }
        }
    }

    LaunchedEffect(
        songs,
        serverRecent,
        smartMixTracks,
        flixDiscover,
        remoteSearchPayload,
        detailTracks,
        activeAlbum,
        artistDetails
    ) {
        val discovered = (
            songs +
                serverRecent +
                smartMixTracks +
                flixDiscover.topTracks +
                flixDiscover.trendingTracks +
                flixDiscover.audiusTracks +
                flixDiscover.playlists.flatMap { it.tracks } +
                remoteSearchPayload.songs +
                detailTracks +
                activeAlbum?.tracks.orEmpty() +
                artistDetails?.popularTracks.orEmpty()
            ).distinctBy { it.id }
        if (discovered.isNotEmpty()) {
            controller.ingestCatalogTracks(discovered)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (musicSubView == "search") Color(0xFF14121A) else AvoColors.MusicCanvas)
    ) {
        if (musicSubView != "search") {
        // AVOPLAY music navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AvoColors.DockBg)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AvoColors.MusicCapsule)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple("home", "Home", Icons.Rounded.Home),
                        Triple("library", "Library", Icons.Rounded.LibraryMusic)
                    ).forEach { (id, label, icon) ->
                        val active = musicSubView == id
                        val tapMod = rememberSpringTapModifier(onClick = { musicSubView = id }, scaleDown = 0.94f)
                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .then(tapMod)
                                .clip(RoundedCornerShape(50))
                                .background(if (active) AvoColors.MusicPurple else Color.Transparent)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                icon,
                                null,
                                tint = if (active) Color.White else RhythmSubText,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = label,
                                color = if (active) Color.White else Color(0xFFEAE5FA),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                val searchTap = rememberSpringTapModifier(
                    onClick = { musicSubView = if (musicSubView == "search") "home" else "search" },
                    scaleDown = 0.9f
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .then(searchTap)
                        .clip(CircleShape)
                        .background(if (musicSubView == "search") AvoColors.MusicPurple else AvoColors.MusicLavender),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search Music",
                        tint = if (musicSubView == "search") Color.White else AvoColors.MusicLavenderText,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val queueTap = rememberSpringTapModifier(onClick = { showQueueSheet = true }, scaleDown = 0.9f)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .then(queueTap)
                        .clip(CircleShape)
                        .background(Color(0xFF24212B))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.PlaylistPlay,
                        "Playback Queue",
                        tint = Color(0xFFE4DCFF),
                        modifier = Modifier.size(20.dp)
                    )
                }

                val tuneTap = rememberSpringTapModifier(onClick = { showQualitySheet = true }, scaleDown = 0.9f)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .then(tuneTap)
                        .clip(CircleShape)
                        .background(Color(0xFF4B3D96)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        "Audio Settings",
                        tint = Color(0xFFE4DCFF),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .rubberPageOverscroll(),
            contentPadding = PaddingValues(bottom = bottomOverlayHeight + 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (musicSubView == "album") {
                val album = activeAlbum
                if (album != null) {
                    val albumTracks = album.tracks
                    val totalDurationSec = albumTracks.sumOf { it.durationSec }
                    val totalMinutes = ((totalDurationSec + 30) / 60).coerceAtLeast(if (albumTracks.isEmpty()) 0 else 1)
                    val allExcluded = albumTracks.isNotEmpty() && albumTracks.all { controller.isExcludedFromTaste(it.id) }
                    val allDownloaded = albumTracks.isNotEmpty() && albumTracks.all { t -> downloadedTracks.any { it.track.id == t.id } }

                    item(key = "albumHeroHeader-${album.id}") {
                        val dominant = rememberDominantArtworkColor(album.coverUrl)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            dominant.copy(alpha = 0.72f),
                                            dominant.copy(alpha = 0.24f),
                                            AvoColors.MusicCanvas
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.32f))
                                        .clickable { musicSubView = prevSubView },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = album.albumType.uppercase(),
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.4.sp
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(album.coverUrl).crossfade(true).build(),
                                    contentDescription = album.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(124.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(AvoColors.MusicCapsule)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = album.title,
                                        color = Color.White,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (album.artist.isNotBlank()) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.White.copy(alpha = 0.12f))
                                                .clickable { openArtistByName(album.artist, album.artistId, album.coverUrl) }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.Rounded.Person, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                            Text(
                                                text = album.artist,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    val metaParts = buildList {
                                        add(album.albumType.ifBlank { "Album" })
                                        val rel = album.releaseDate.ifBlank { album.year }
                                        if (rel.isNotBlank()) add(rel)
                                        if (album.genre.isNotBlank()) add(album.genre)
                                    }
                                    Text(
                                        text = metaParts.joinToString(" · "),
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val countLabel = if (albumLoading && albumTracks.isEmpty()) {
                                        "Loading tracklist..."
                                    } else {
                                        val count = albumTracks.size.coerceAtLeast(album.songCount)
                                        if (totalMinutes > 0) "$count songs · $totalMinutes min" else "$count songs"
                                    }
                                    Text(
                                        text = countLabel,
                                        color = searchAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (albumTracks.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(AvoColors.MusicPurple)
                                            .clickable {
                                                controller.playTrack(albumTracks.first(), albumTracks)
                                            }
                                            .padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Text("Play", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(AvoColors.MusicLavender)
                                            .clickable { controller.playShuffled(albumTracks) }
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, null, tint = AvoColors.MusicLavenderText, modifier = Modifier.size(16.dp))
                                        Text("Shuffle", color = AvoColors.MusicLavenderText, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(if (allDownloaded) Color(0xFF1F3B2E) else Color.White.copy(alpha = 0.1f))
                                            .clickable { onDownloadAlbum(albumTracks) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Save album offline",
                                            tint = if (allDownloaded) Color(0xFF8DE0B2) else Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(if (allExcluded) Color(0xFF47253B) else Color.White.copy(alpha = 0.1f))
                                            .clickable {
                                                controller.excludeTracksFromTaste(albumTracks.map { it.id }, !allExcluded)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.VisibilityOff,
                                            contentDescription = if (allExcluded) "Include in taste profile" else "Exclude album from taste profile",
                                            tint = if (allExcluded) Color(0xFFFCA5A5) else Color.White,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (albumLoading && albumTracks.isEmpty()) {
                        items(6, key = { "album-shimmer-$it" }) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(64.dp)
                            )
                        }
                    } else if (albumTracks.isEmpty()) {
                        item(key = "albumEmpty") {
                            Text(
                                text = "No tracks were returned for this release.",
                                color = RhythmSubText,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                            )
                        }
                    } else {
                        val discNumbers = albumTracks.map { it.discNumber.coerceAtLeast(1) }.distinct()
                        val showDiscHeaders = discNumbers.size > 1
                        var lastDisc = -1
                        albumTracks.forEachIndexed { idx, track ->
                            val d = track.discNumber.coerceAtLeast(1)
                            if (showDiscHeaders && d != lastDisc) {
                                lastDisc = d
                                item(key = "album-disc-$d") {
                                    Text(
                                        text = "Disc $d",
                                        color = searchAccent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            item(key = "album-${album.id}-${track.id}-$idx") {
                                val disliked = controller.isTrackDisliked(track.id)
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = controller.currentTrack?.id == track.id,
                                    isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                    isLiked = likedTracks.any { it.id == track.id },
                                    isDisliked = disliked,
                                    trackNumberBadge = track.trackNumber.takeIf { it > 0 } ?: (idx + 1),
                                    isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                                    liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                                    onClick = { controller.playTrack(track, albumTracks) },
                                    onToggleLike = { onToggleLike(track) },
                                    isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                    onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                    onAddToPlaylist = { trackToAddToPlaylist = track },
                                    onPlayNext = { controller.playNextTrack(track) },
                                    onAddToQueue = { controller.enqueueTrack(track) },
                                    onStartSongRadio = { controller.startSongRadio(track) },
                                    onGoToArtist = { openArtistByName(track.artist, track.artistId, track.coverUrl) },
                                    onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                                    onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                                )
                            }
                        }
                    }
                }
            } else if (musicSubView == "artist") {
                val artist = activeArtist
                if (artist != null) {
                    val popularTracks = artistDetails?.popularTracks.orEmpty()
                    val discography = artistDetails?.albums.orEmpty()
                    val filteredDiscography = discography
                        .filter { al ->
                            when (artistDiscoFilter) {
                                "Album" -> al.albumType.equals("Album", ignoreCase = true)
                                "Single" -> al.albumType.contains("Single", ignoreCase = true) || al.albumType.contains("EP", ignoreCase = true)
                                "Compilation" -> al.albumType.contains("Compilation", ignoreCase = true)
                                else -> true
                            }
                        }
                        .sortedByDescending { it.releaseDate.ifBlank { it.year } }

                    item(key = "artistHeroHeader-${artist.id}") {
                        val dominant = rememberDominantArtworkColor(artist.imageUrl)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            dominant.copy(alpha = 0.72f),
                                            dominant.copy(alpha = 0.25f),
                                            AvoColors.MusicCanvas
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.32f))
                                        .clickable { musicSubView = prevSubView },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = "ARTIST",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.4.sp
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(104.dp)
                                        .clip(ScallopCookieShape(lobes = 12))
                                        .background(AvoColors.MusicCapsule)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = artist.name,
                                        color = Color.White,
                                        fontSize = 23.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val statsLine = listOfNotNull(
                                        artist.monthlyListeners.takeIf { it.isNotBlank() },
                                        artist.followers.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (statsLine.isNotBlank()) {
                                        Text(
                                            text = statsLine,
                                            color = searchAccent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (artist.bio.isNotBlank()) {
                                        Text(
                                            text = artist.bio,
                                            color = Color.White.copy(alpha = 0.78f),
                                            fontSize = 11.5.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (popularTracks.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(AvoColors.MusicPurple)
                                            .clickable { controller.playTrack(popularTracks.first(), popularTracks) }
                                            .padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Text("Play Top Songs", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(AvoColors.MusicLavender)
                                            .clickable { controller.playShuffled(popularTracks) }
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, null, tint = AvoColors.MusicLavenderText, modifier = Modifier.size(16.dp))
                                        Text("Shuffle", color = AvoColors.MusicLavenderText, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (artistLoading && popularTracks.isEmpty() && discography.isEmpty()) {
                        items(5, key = { "artist-shimmer-$it" }) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(64.dp)
                            )
                        }
                    } else {
                        if (popularTracks.isNotEmpty()) {
                            item(key = "artistPopularHeading") {
                                Text(
                                    text = "Popular",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            itemsIndexed(popularTracks.take(10), key = { idx, t -> "artist-pop-${t.id}-$idx" }) { idx, track ->
                                val disliked = controller.isTrackDisliked(track.id)
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = controller.currentTrack?.id == track.id,
                                    isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                    isLiked = likedTracks.any { it.id == track.id },
                                    isDisliked = disliked,
                                    trackNumberBadge = idx + 1,
                                    isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                                    liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                                    onClick = { controller.playTrack(track, popularTracks) },
                                    onToggleLike = { onToggleLike(track) },
                                    isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                    onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                    onAddToPlaylist = { trackToAddToPlaylist = track },
                                    onPlayNext = { controller.playNextTrack(track) },
                                    onAddToQueue = { controller.enqueueTrack(track) },
                                    onStartSongRadio = { controller.startSongRadio(track) },
                                    onGoToAlbum = { openAlbumFromTrack(track) },
                                    onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                                    onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                                )
                            }
                        }

                        if (discography.isNotEmpty()) {
                            item(key = "artistDiscographyHeader") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Discography",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(
                                            listOf(
                                                "all" to "All",
                                                "Album" to "Albums",
                                                "Single" to "Singles & EPs",
                                                "Compilation" to "Compilations"
                                            )
                                        ) { (key, label) ->
                                            val active = artistDiscoFilter == key
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(if (active) AvoColors.MusicPurple else RhythmCardBg)
                                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                                                    .clickable { artistDiscoFilter = key }
                                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (active) Color.White else RhythmSubText,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            items(filteredDiscography, key = { "disco-${it.id}-${it.title}" }) { rel ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(RhythmCardBg)
                                        .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                                        .clickable { openAlbumPage(rel) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(rel.coverUrl).crossfade(true).build(),
                                        contentDescription = rel.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(AvoColors.MusicCapsule)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = rel.title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val releaseTag = listOfNotNull(
                                            rel.releaseDate.ifBlank { rel.year }.takeIf { it.isNotBlank() },
                                            rel.albumType.ifBlank { "Album" }
                                        ).joinToString(" · ")
                                        Text(
                                            text = releaseTag,
                                            color = RhythmSubText,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = RhythmSubText)
                                }
                            }
                        }
                    }
                }
            } else if (musicSubView == "detail") {
                item(key = "musicDetailHeader") {
                    val detailAccent = rememberDominantArtworkColor(detailImageUrl)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to music",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { musicSubView = prevSubView }
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "YOUR COLLECTION",
                                    color = searchAccent,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.3.sp
                                )
                                Text(
                                    text = "Playlist details",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            detailAccent.copy(alpha = 0.30f),
                                            AvoColors.CardDark,
                                            Color(0xFF191821)
                                        )
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(detailImageUrl).crossfade(false).build(),
                                contentDescription = detailTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AvoColors.MusicCapsule)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = detailTitle,
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = detailSubtitle,
                                    color = RhythmSubText,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (detailLoading) "Loading tracks..." else "${detailTracks.size} tracks",
                                    color = searchAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (detailTracks.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(AvoColors.MusicPurple)
                                                .clickable { controller.playTrack(detailTracks.first(), detailTracks) }
                                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                            Text("Play all", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(AvoColors.MusicLavender)
                                                .clickable { controller.playShuffled(detailTracks) }
                                                .padding(horizontal = 13.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.Rounded.Shuffle, null, tint = AvoColors.MusicLavenderText, modifier = Modifier.size(16.dp))
                                            Text("Shuffle", color = AvoColors.MusicLavenderText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (detailLoading && detailTracks.isEmpty()) {
                    items(5, key = { "detail-loading-$it" }) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(64.dp)
                        )
                    }
                } else if (detailTracks.isEmpty()) {
                    item(key = "musicDetailEmpty") {
                        Text(
                            text = "No tracks found for this selection.",
                            color = RhythmSubText,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                        )
                    }
                } else {
                    itemsIndexed(detailTracks, key = { idx, track -> "detail-${track.id}-$idx" }) { _, track ->
                        val disliked = controller.isTrackDisliked(track.id)
                        MusicTrackRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = likedTracks.any { it.id == track.id },
                            isDisliked = disliked,
                            isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                            liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                            onClick = { controller.playTrack(track, detailTracks) },
                            onToggleLike = { onToggleLike(track) },
                            isDownloaded = downloadedTracks.any { it.track.id == track.id },
                            onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                            onAddToPlaylist = { trackToAddToPlaylist = track },
                            onPlayNext = { controller.playNextTrack(track) },
                            onAddToQueue = { controller.enqueueTrack(track) },
                            onStartSongRadio = { controller.startSongRadio(track) },
                            onGoToAlbum = { openAlbumFromTrack(track) },
                            onGoToArtist = { openArtistByName(track.artist, track.artistId, track.coverUrl) },
                            onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                            onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                        )
                    }
                }
            } else if (musicSubView == "search") {
                item(key = "musicSearchHeading") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("MUSIC SEARCH", color = Color(0xFFC9BEFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            Text("Search", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Text("YouTube Music", color = Color(0xFFA79FC0), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
                item(key = "musicSearchBar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 7.dp)
                            .height(56.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF282239), Color(0xFF1D1B28), Color(0xFF191923))
                                )
                            )
                            .border(1.dp, Color(0xFFC9BEFF).copy(alpha = 0.22f), RoundedCornerShape(28.dp))
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFC9BEFF).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = Color(0xFFC9BEFF), modifier = Modifier.size(19.dp))
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it; searchCommitted = false; searchFilter = "All" },
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { if (searchQuery.isNotBlank()) { searchCommitted = true; runCatching { controller.addSearchHistory(searchQuery) } } }),
                            cursorBrush = SolidColor(Color(0xFFC9BEFF)),
                            textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                            decorationBox = { inner ->
                                if (searchQuery.isEmpty()) {
                                    Text("Songs, artists, albums, playlists...", color = Color(0xFF9A94A8), fontSize = 14.sp)
                                }
                                inner()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.Close,
                                "Clear",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    }
                }

                if (searchQuery.isNotBlank()) {
                    item(key = "searchTypeFilters") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("All", "Songs", "Videos", "Artists", "Albums", "Playlists")) { filter ->
                                val selected = searchFilter == filter
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(50.dp))
                                        .background(if (selected) Color(0xFFC9BEFF) else Color(0xFF1D1B22))
                                        .border(1.dp, if (selected) Color(0xFFC9BEFF) else Color.White.copy(alpha = 0.09f), RoundedCornerShape(50.dp))
                                        .clickable { searchFilter = filter }
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(filter, color = if (selected) Color(0xFF17151D) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                if (searchSuggestions.recommendedTracks.isNotEmpty() && !searchCommitted) {
                    item(key = "youtubeMusicRecommendedSuggestions") {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("Recommended", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
                            searchSuggestions.recommendedTracks.take(5).forEach { track ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { playSearchSuggestion(track, searchSuggestions.recommendedTracks) }
                                        .padding(horizontal = 4.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(track.coverUrl)).crossfade(true).build(),
                                        contentDescription = track.title, contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp))
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(track.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, color = Color(0xFFA79FC0), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFFC9BEFF), modifier = Modifier.size(21.dp))
                                }
                            }
                        }
                    }
                }

                if (searchSuggestions.queries.isNotEmpty() && !searchCommitted) {
                    item(key = "youtubeMusicSearchSuggestions") {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Search suggestions", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
                            searchSuggestions.queries.distinct().take(7).forEach { suggestion ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { commitSearchSuggestion(suggestion) }
                                        .padding(horizontal = 4.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Search, null, tint = Color(0xFFA79FC0), modifier = Modifier.size(19.dp))
                                    Text(suggestion, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color(0xFFA79FC0), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                if (searchQuery.isBlank() || !searchCommitted) {
                    if (controller.musicRecentSearches.isNotEmpty()) {
                        item(key = "recentSearchesSection") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.History, null, tint = Color(0xFFC9BEFF), modifier = Modifier.size(17.dp))
                                        Text("Recent searches", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        text = "Clear all",
                                        color = Color(0xFFC9BEFF),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { controller.clearSearchHistory() }
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    controller.musicRecentSearches.take(7).forEach { q ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { commitSearchSuggestion(q) }
                                                .padding(horizontal = 4.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(Icons.Rounded.History, null, tint = Color(0xFFA79FC0), modifier = Modifier.size(18.dp))
                                            Text(q, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Icon(Icons.Rounded.Close, "Remove search", tint = Color(0xFFA79FC0), modifier = Modifier.size(16.dp).clickable { controller.removeSearchHistory(q) })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "searchBrowseMoods") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Browse by mood",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(listOf("Bollywood", "Lo-Fi", "Indie", "Late Night", "Workout", "Hip-Hop", "Acoustic")) { tag ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFF302744), Color(0xFF201E2C))
                                                )
                                            )
                                            .border(1.dp, Color(0xFF5842B8).copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                                            .clickable { commitSearchSuggestion(tag) }
                                            .padding(horizontal = 14.dp, vertical = 9.dp)
                                    ) {
                                        Text(tag, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    if (songs.isNotEmpty()) {
                        item(key = "searchSuggestedSongsHeader") {
                            Text(
                                text = "Popular Right Now",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        itemsIndexed(songs.take(12), key = { idx, track -> "search-pop-${track.id}-$idx" }) { _, track ->
                            val disliked = controller.isTrackDisliked(track.id)
                            MusicTrackRow(
                                track = track,
                                isCurrent = controller.currentTrack?.id == track.id,
                                isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                isLiked = likedTracks.any { it.id == track.id },
                                isDisliked = disliked,
                                isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                                liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                                onClick = { playSearchSuggestion(track, songs) },
                                onToggleLike = { onToggleLike(track) },
                                isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                onAddToPlaylist = { trackToAddToPlaylist = track },
                                onPlayNext = { controller.playNextTrack(track) },
                                onAddToQueue = { controller.enqueueTrack(track) },
                                onStartSongRadio = { controller.startSongRadio(track) },
                                onGoToAlbum = { openAlbumFromTrack(track) },
                                onGoToArtist = { openArtistByName(track.artist, track.artistId, track.coverUrl) },
                                onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                                onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                            )
                        }
                    }
                } else {
                    val hasAnyResults = (searchFilter == "All" && unifiedSearchResults.topResult != null) ||
                        (searchFilter in listOf("All", "Songs") && unifiedSearchResults.songs.isNotEmpty()) ||
                        (searchFilter in listOf("All", "Videos") && unifiedSearchResults.videos.isNotEmpty()) ||
                        (searchFilter in listOf("All", "Artists") && unifiedSearchResults.artists.isNotEmpty()) ||
                        (searchFilter in listOf("All", "Albums") && unifiedSearchResults.albums.isNotEmpty()) ||
                        (searchFilter in listOf("All", "Playlists") && unifiedSearchResults.playlists.isNotEmpty())

                    if (searchLoading && !hasAnyResults) {
                        items(5, key = { "search-load-$it" }) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(64.dp)
                            )
                        }
                    } else if (!hasAnyResults) {
                        item(key = "searchEmptyState") {
                            Text(
                                "No songs, artists or albums found.",
                                color = Color(0xFFA79FC0),
                                fontSize = 13.sp,
                                modifier = Modifier.fillMaxWidth().padding(24.dp)
                            )
                        }
                    } else {
                        // Top Result Hero Card
                        if (searchFilter == "All") unifiedSearchResults.topResult?.let { top ->
                            item(key = "searchTopResult") {
                                val topTitle: String
                                val topSub: String
                                val topImg: String
                                val topIsCircle: Boolean
                                when (top) {
                                    is TopSearchResult.Song -> {
                                        topTitle = top.track.title
                                        topSub = "Song · ${top.track.artist}"
                                        topImg = top.track.coverUrl
                                        topIsCircle = false
                                    }
                                    is TopSearchResult.Artist -> {
                                        topTitle = top.artist.name
                                        topSub = "Artist"
                                        topImg = top.artist.imageUrl
                                        topIsCircle = true
                                    }
                                    is TopSearchResult.Album -> {
                                        topTitle = top.album.title
                                        topSub = "${top.album.albumType} · ${top.album.artist}"
                                        topImg = top.album.coverUrl
                                        topIsCircle = false
                                    }
                                    is TopSearchResult.Playlist -> {
                                        topTitle = top.playlist.title
                                        topSub = "Playlist · ${top.playlist.creator}"
                                        topImg = top.playlist.coverUrl
                                        topIsCircle = false
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color(0xFF231D34))
                                        .border(1.dp, Color(0xFF5842B8).copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                                        .clickable {
                                            controller.addSearchHistory(searchQuery)
                                            when (top) {
                                                is TopSearchResult.Song -> {
                                                    runCatching { controller.recordSearchClick("song", top.track.id) }
                                                    playSearchSuggestion(top.track, unifiedSearchResults.songs)
                                                }
                                                is TopSearchResult.Artist -> {
                                                    controller.recordSearchClick("artist", top.artist.id)
                                                    openArtistPage(top.artist)
                                                }
                                                is TopSearchResult.Album -> {
                                                    controller.recordSearchClick("album", top.album.id)
                                                    openAlbumPage(top.album)
                                                }
                                                is TopSearchResult.Playlist -> {
                                                    controller.recordSearchClick("playlist", top.playlist.id)
                                                    openPlaylistDetail(top.playlist)
                                                }
                                            }
                                        }
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "TOP RESULT",
                                        color = Color(0xFFC9BEFF),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.3.sp
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(topImg).crossfade(true).build(),
                                            contentDescription = topTitle,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(68.dp)
                                                .clip(if (topIsCircle) CircleShape else RoundedCornerShape(14.dp))
                                                .background(AvoColors.MusicCapsule)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = MusicSearchEngine.highlightMatches(topTitle, searchQuery, Color(0xFFC9BEFF)),
                                                color = Color.White,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = topSub,
                                                color = Color(0xFFA79FC0),
                                                fontSize = 12.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF5842B8)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                if (top is TopSearchResult.Song) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                null,
                                                tint = Color.White,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if ((searchFilter == "All" || searchFilter == "Songs") && unifiedSearchResults.songs.isNotEmpty()) {
                            item(key = "searchSongsHeading") {
                                Text(
                                    "Songs · ${unifiedSearchResults.songs.size}",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 16.dp, top = 6.dp)
                                )
                            }
                            itemsIndexed(unifiedSearchResults.songs, key = { idx, track -> "ms-${track.id}-$idx" }) { _, track ->
                                val disliked = controller.isTrackDisliked(track.id)
                                val hlTitle = remember(track.title, searchQuery) {
                                    MusicSearchEngine.highlightMatches(track.title, searchQuery, Color(0xFFC9BEFF))
                                }
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = controller.currentTrack?.id == track.id,
                                    isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                    isLiked = likedTracks.any { it.id == track.id },
                                    isDisliked = disliked,
                                    isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                                    liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                                    highlightedTitle = hlTitle,
                                    onClick = {
                                        controller.addSearchHistory(searchQuery)
                                        controller.recordSearchClick("song", track.id)
                                        controller.playTrack(track, unifiedSearchResults.songs)
                                    },
                                    onToggleLike = { onToggleLike(track) },
                                    isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                    onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                    onAddToPlaylist = { trackToAddToPlaylist = track },
                                    onPlayNext = { controller.playNextTrack(track) },
                                    onAddToQueue = { controller.enqueueTrack(track) },
                                    onStartSongRadio = {
                                        controller.addSearchHistory(searchQuery)
                                        controller.startSongRadio(track)
                                    },
                                    onGoToAlbum = {
                                        controller.addSearchHistory(searchQuery)
                                        openAlbumFromTrack(track)
                                    },
                                    onGoToArtist = {
                                        controller.addSearchHistory(searchQuery)
                                        openArtistByName(track.artist, track.artistId, track.coverUrl)
                                    },
                                    onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                                    onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                                )
                            }
                        }

                        if ((searchFilter == "All" || searchFilter == "Videos") && unifiedSearchResults.videos.isNotEmpty()) {
                            item(key = "searchVideosHeading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Videos · ${unifiedSearchResults.videos.size}",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Audio Stream",
                                        color = Color(0xFFC9BEFF),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            itemsIndexed(unifiedSearchResults.videos, key = { idx, video -> "mv-${video.id}-$idx" }) { _, video ->
                                val disliked = controller.isTrackDisliked(video.id)
                                val hlTitle = remember(video.title, searchQuery) {
                                    MusicSearchEngine.highlightMatches(video.title, searchQuery, Color(0xFFC9BEFF))
                                }
                                MusicTrackRow(
                                    track = video,
                                    isCurrent = controller.currentTrack?.id == video.id,
                                    isPlaying = controller.currentTrack?.id == video.id && controller.isPlaying,
                                    isLiked = likedTracks.any { it.id == video.id },
                                    isDisliked = disliked,
                                    isExcludedFromTaste = controller.isExcludedFromTaste(video.id),
                                    liveDurationMs = if (controller.currentTrack?.id == video.id) controller.durationMs else 0L,
                                    highlightedTitle = hlTitle,
                                    onClick = {
                                        controller.addSearchHistory(searchQuery)
                                        controller.recordSearchClick("video", video.id)
                                        controller.playTrack(video, unifiedSearchResults.videos)
                                    },
                                    onToggleLike = { onToggleLike(video) },
                                    isDownloaded = downloadedTracks.any { it.track.id == video.id },
                                    onDownload = { downloadedTracks.firstOrNull { it.track.id == video.id }?.let(onRemoveDownload) ?: onDownloadTrack(video) },
                                    onAddToPlaylist = { trackToAddToPlaylist = video },
                                    onPlayNext = { controller.playNextTrack(video) },
                                    onAddToQueue = { controller.enqueueTrack(video) },
                                    onStartSongRadio = {
                                        controller.addSearchHistory(searchQuery)
                                        controller.startSongRadio(video)
                                    },
                                    onGoToArtist = {
                                        controller.addSearchHistory(searchQuery)
                                        openArtistByName(video.artist, video.artistId, video.coverUrl)
                                    },
                                    onToggleExcludeTaste = { controller.toggleExcludeFromTaste(video.id) },
                                    onDislike = { if (disliked) controller.undislikeTrack(video.id) else controller.dislikeTrack(video) }
                                )
                            }
                        }

                        if ((searchFilter == "All" || searchFilter == "Artists") && unifiedSearchResults.artists.isNotEmpty()) {
                            item(key = "searchArtistsHeading") {
                                Text(
                                    "Artists · ${unifiedSearchResults.artists.size}",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 16.dp, top = 8.dp)
                                )
                            }
                            itemsIndexed(unifiedSearchResults.artists, key = { idx, artist -> "search-artist-${artist.id}-$idx" }) { _, artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            controller.addSearchHistory(searchQuery)
                                            runCatching { controller.recordSearchClick("artist", artist.id) }
                                            runCatching { openArtistPage(artist) }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                        contentDescription = artist.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(54.dp).clip(CircleShape).background(Color(0xFF1D1B22))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = MusicSearchEngine.highlightMatches(artist.name, searchQuery, Color(0xFFC9BEFF)),
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("Artist", color = Color(0xFFA79FC0), fontSize = 11.5.sp)
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color(0xFFA79FC0))
                                }
                            }
                        }

                        if ((searchFilter == "All" || searchFilter == "Albums") && unifiedSearchResults.albums.isNotEmpty()) {
                            item(key = "searchAlbumsHeading") {
                                Text(
                                    "Albums · ${unifiedSearchResults.albums.size}",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 16.dp, top = 8.dp)
                                )
                            }
                            itemsIndexed(unifiedSearchResults.albums, key = { idx, album -> "search-album-${album.id}-$idx" }) { _, album ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            controller.addSearchHistory(searchQuery)
                                            runCatching { controller.recordSearchClick("album", album.id) }
                                            runCatching { openAlbumPage(album) }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(album.coverUrl).crossfade(true).build(),
                                        contentDescription = album.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1D1B22))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = MusicSearchEngine.highlightMatches(album.title, searchQuery, Color(0xFFC9BEFF)),
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = listOfNotNull(album.albumType.takeIf { it.isNotBlank() }, album.artist.takeIf { it.isNotBlank() }, album.year.takeIf { it.isNotBlank() }).joinToString(" · ")
                                        Text(meta.ifBlank { "Album" }, color = Color(0xFFA79FC0), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color(0xFFA79FC0))
                                }
                            }
                        }

                        if ((searchFilter == "All" || searchFilter == "Playlists") && unifiedSearchResults.playlists.isNotEmpty()) {
                            item(key = "searchPlaylistsHeading") {
                                Text(
                                    "Playlists · ${unifiedSearchResults.playlists.size}",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 16.dp, top = 8.dp)
                                )
                            }
                            itemsIndexed(unifiedSearchResults.playlists, key = { idx, playlist -> "search-playlist-${playlist.id}-$idx" }) { _, playlist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            controller.addSearchHistory(searchQuery)
                                            runCatching { controller.recordSearchClick("playlist", playlist.id) }
                                            runCatching { openPlaylistDetail(playlist) }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(playlist.coverUrl).crossfade(true).build(),
                                        contentDescription = playlist.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1D1B22))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = MusicSearchEngine.highlightMatches(playlist.title, searchQuery, Color(0xFFC9BEFF)),
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("${playlist.creator} · ${playlist.trackCount} tracks", color = Color(0xFFA79FC0), fontSize = 11.5.sp, maxLines = 1)
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color(0xFFA79FC0))
                                }
                            }
                        }
                    }
                }

            } else if (musicSubView == "explore") {
                item(key = "exploreIntro") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("DISCOVER MUSIC", color = searchAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                        Text("Explore", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Find something new to love.", color = RhythmSubText, fontSize = 13.sp)
                    }
                }
                item(key = "exploreGenres") {
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Text("Browse all", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp))
                        val genres = listOf("Pop" to Color(0xFF7048A8), "Hip-Hop" to Color(0xFF315C91), "R&B" to Color(0xFF9B4F65), "Electronic" to Color(0xFF286B72), "Rock" to Color(0xFF9A6038), "Lo-Fi" to Color(0xFF586A9C), "Bollywood" to Color(0xFF9A4F83), "Indie" to Color(0xFF4F795A))
                        genres.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { (genre, tint) ->
                                    Box(Modifier.weight(1f).height(76.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.58f)))).clickable { searchQuery = genre; musicSubView = "search" }.padding(13.dp), contentAlignment = Alignment.BottomStart) {
                                        Text(genre, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }
                }
                val exploreTracks = flixDiscover.trendingTracks.ifEmpty { songs }
                if (exploreTracks.isNotEmpty()) {
                    item(key = "exploreTrendingTitle") { Text("Trending music", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 18.dp)) }
                    itemsIndexed(exploreTracks.take(12), key = { idx, track -> "explore-track-${track.id}-$idx" }) { _, track ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(12.dp)).clickable { controller.playTrack(track, exploreTracks) }.padding(horizontal = 2.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(track.coverUrl)).crossfade(true).build(), contentDescription = track.title, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(7.dp)).background(RhythmCardBg))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(track.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = RhythmSubText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.PlayArrow, null, tint = searchAccent, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                if (albums.isNotEmpty()) {
                    item(key = "exploreAlbumsTitle") { Text("New releases & albums", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 18.dp)) }
                    item(key = "exploreAlbumsRow") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                            itemsIndexed(albums.take(12), key = { idx, album -> "explore-album-${album.id}-$idx" }) { _, album ->
                                Column(Modifier.width(142.dp).clickable { openAlbumPage(album) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AsyncImage(model = ImageRequest.Builder(context).data(album.coverUrl).crossfade(true).build(), contentDescription = album.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(9.dp)).background(RhythmCardBg))
                                    Text(album.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(album.artist, color = RhythmSubText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                if (artists.isNotEmpty()) {
                    item(key = "exploreArtistsTitle") { Text("Popular artists", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 18.dp)) }
                    item(key = "exploreArtistsRow") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                            itemsIndexed(artists.take(14), key = { idx, artist -> "explore-artist-${artist.id}-$idx" }) { _, artist ->
                                Column(Modifier.width(88.dp).clickable { openArtistPage(artist) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AsyncImage(model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(), contentDescription = artist.name, contentScale = ContentScale.Crop, modifier = Modifier.size(76.dp).clip(CircleShape).background(RhythmCardBg))
                                    Text(artist.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            } else if (musicSubView == "library") {
                item(key = "libraryHeader") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "YOUR COLLECTION",
                                    color = searchAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.8.sp
                                )
                                Text("Library", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    when (libraryFilter) {
                                        "liked" -> "${likedTracks.size} liked tracks"
                                        "downloads" -> "${downloadedTracks.size} offline tracks"
                                        else -> "${playlists.size} personal playlists"
                                    },
                                    color = RhythmSubText,
                                    fontSize = 12.sp
                                )
                            }
                            if (libraryFilter == "playlists" && selectedPlaylistId == null) {
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape)
                                        .background(AvoColors.MusicLavender)
                                        .clickable { showCreatePlaylist = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Add, "Create playlist", tint = AvoColors.MusicLavenderText, modifier = Modifier.size(25.dp))
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.055f))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("liked" to "Liked", "downloads" to "Downloads", "playlists" to "Playlists").forEach { (key, label) ->
                                val selected = libraryFilter == key
                                Box(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) AvoColors.MusicLavender else Color.Transparent)
                                        .clickable { libraryFilter = key; selectedPlaylistId = null }
                                        .padding(vertical = 11.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label,
                                        color = if (selected) AvoColors.MusicLavenderText else Color.White.copy(alpha = 0.72f),
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
                when (libraryFilter) {
                    "liked" -> {
                        item(key = "likedSummary") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF4A2C67), AvoColors.CardDark, AvoColors.CardDark)
                                        )
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                                    .padding(15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFB68AE8)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(24.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Liked songs", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("${likedTracks.size} tracks saved", color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp)
                                }
                                if (likedTracks.isNotEmpty()) {
                                    Box(
                                        Modifier.size(42.dp).clip(CircleShape).background(AvoColors.MusicLavender)
                                            .clickable { controller.playTrack(likedTracks.first(), likedTracks) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, "Play liked songs", tint = AvoColors.MusicLavenderText, modifier = Modifier.size(25.dp))
                                    }
                                }
                            }
                        }
                        if (likedTracks.isEmpty()) item(key = "emptyLiked") {
                            Text("Tap the heart on any song to save it here.", color = RhythmSubText, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        } else itemsIndexed(likedTracks, key = { idx, track -> "liked-${track.id}-$idx" }) { _, track ->
                            val disliked = controller.isTrackDisliked(track.id)
                            MusicTrackRow(
                                track = track,
                                isCurrent = controller.currentTrack?.id == track.id,
                                isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                isLiked = true,
                                isDisliked = disliked,
                                isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                                liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                                isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                onClick = { controller.playTrack(track, likedTracks) },
                                onToggleLike = { onToggleLike(track) },
                                onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                onAddToPlaylist = { trackToAddToPlaylist = track },
                                onPlayNext = { controller.playNextTrack(track) },
                                onAddToQueue = { controller.enqueueTrack(track) },
                                onStartSongRadio = { controller.startSongRadio(track) },
                                onGoToAlbum = { openAlbumFromTrack(track) },
                                onGoToArtist = { openArtistByName(track.artist, track.artistId, track.coverUrl) },
                                onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                                onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                            )
                        }
                    }
                    "downloads" -> {
                        item(key = "downloadsSummary") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Brush.linearGradient(listOf(Color(0xFF245B51), Color(0xFF1D3436), Color(0xFF1A202A))))
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                                    .padding(15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF72D6B5)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Download, null, tint = Color(0xFF102923), modifier = Modifier.size(24.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Offline downloads", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("${downloadedTracks.size} saved · ready when offline", color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp)
                                }
                            }
                        }
                        if (downloadedTracks.isEmpty()) item(key = "emptyDownloads") {
                            Text("Your downloaded songs will appear here. Tap the download icon beside any song.", color = RhythmSubText, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        } else itemsIndexed(downloadedTracks, key = { idx, saved -> "download-${saved.track.id}-$idx" }) { _, saved ->
                            val disliked = controller.isTrackDisliked(saved.track.id)
                            MusicTrackRow(
                                track = saved.track,
                                isCurrent = controller.currentTrack?.id == saved.track.id,
                                isPlaying = controller.currentTrack?.id == saved.track.id && controller.isPlaying,
                                isLiked = likedTracks.any { it.id == saved.track.id },
                                isDownloaded = true,
                                isDisliked = disliked,
                                isExcludedFromTaste = controller.isExcludedFromTaste(saved.track.id),
                                liveDurationMs = if (controller.currentTrack?.id == saved.track.id) controller.durationMs else 0L,
                                onClick = { onPlayDownloaded(saved, downloadedTracks.map { it.track }) },
                                onToggleLike = { onToggleLike(saved.track) },
                                onDownload = { onRemoveDownload(saved) },
                                onAddToPlaylist = { trackToAddToPlaylist = saved.track },
                                onPlayNext = { controller.playNextTrack(saved.track) },
                                onAddToQueue = { controller.enqueueTrack(saved.track) },
                                onStartSongRadio = { controller.startSongRadio(saved.track) },
                                onGoToAlbum = { openAlbumFromTrack(saved.track) },
                                onGoToArtist = { openArtistByName(saved.track.artist, saved.track.artistId, saved.track.coverUrl) },
                                onToggleExcludeTaste = { controller.toggleExcludeFromTaste(saved.track.id) },
                                onDislike = { if (disliked) controller.undislikeTrack(saved.track.id) else controller.dislikeTrack(saved.track) }
                            )
                        }
                    }
                    "playlists" -> {
                        val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
                        if (selectedPlaylist != null) {
                            val plExcluded = selectedPlaylist.tracks.isNotEmpty() && selectedPlaylist.tracks.all { controller.isExcludedFromTaste(it.id) }
                            item(key = "playlistDetailHeader") {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable { selectedPlaylistId = null }.padding(end = 12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(selectedPlaylist.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                        Text("${selectedPlaylist.tracks.size} songs", color = RhythmSubText, fontSize = 11.sp)
                                    }
                                    if (selectedPlaylist.tracks.isNotEmpty()) {
                                        Icon(
                                            Icons.Rounded.VisibilityOff,
                                            contentDescription = if (plExcluded) "Include playlist in taste" else "Exclude playlist from taste",
                                            tint = if (plExcluded) Color(0xFFFCA5A5) else RhythmSubText,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clickable {
                                                    controller.excludeTracksFromTaste(selectedPlaylist.tracks.map { it.id }, !plExcluded)
                                                }
                                                .padding(end = 4.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Text("PLAY", color = AvoColors.MusicLavender, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                        selectedPlaylist.tracks.firstOrNull()?.let { controller.playTrack(it, selectedPlaylist.tracks) }
                                    })
                                }
                            }
                            if (selectedPlaylist.tracks.isEmpty()) item(key = "emptyPlaylist") {
                                Text("This playlist is empty. Add songs using the + button beside a track.", color = RhythmSubText, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                            } else itemsIndexed(selectedPlaylist.tracks, key = { idx, track -> "playlist-${selectedPlaylist.id}-${track.id}-$idx" }) { _, track ->
                                val disliked = controller.isTrackDisliked(track.id)
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = controller.currentTrack?.id == track.id,
                                    isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                    isLiked = likedTracks.any { it.id == track.id },
                                    isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                    isDisliked = disliked,
                                    isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                                    liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                                    onClick = { controller.playTrack(track, selectedPlaylist.tracks) },
                                    onToggleLike = { onToggleLike(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onAddToPlaylist = { trackToAddToPlaylist = track },
                                    onPlayNext = { controller.playNextTrack(track) },
                                    onAddToQueue = { controller.enqueueTrack(track) },
                                    onStartSongRadio = { controller.startSongRadio(track) },
                                    onGoToAlbum = { openAlbumFromTrack(track) },
                                    onGoToArtist = { openArtistByName(track.artist, track.artistId, track.coverUrl) },
                                    onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                                    onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                                )
                            }
                        } else if (playlists.isEmpty()) item(key = "emptyPlaylists") {
                            Text("Create your first playlist and organize your favourite music.", color = RhythmSubText, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        } else itemsIndexed(playlists, key = { idx, pl -> "saved-playlist-${pl.id}-$idx" }) { _, playlist ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White.copy(alpha = 0.055f))
                                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
                                    .clickable { selectedPlaylistId = playlist.id }.padding(13.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)
                            ) {
                                Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(AvoColors.MusicCanvas)) {
                                    AsyncImage(
                                        model = playlist.coverUrl.ifBlank { playlist.tracks.firstOrNull()?.coverUrl },
                                        contentDescription = playlist.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (playlist.coverUrl.isBlank() && playlist.tracks.isEmpty()) {
                                        Icon(Icons.Rounded.MusicNote, null, tint = searchAccent, modifier = Modifier.align(Alignment.Center))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(playlist.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${playlist.tracks.size} songs · Your playlist", color = RhythmSubText, fontSize = 11.sp)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open playlist", tint = RhythmSubText, modifier = Modifier.size(22.dp))
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = RhythmSubText, modifier = Modifier.size(19.dp).clickable { onDeletePlaylist(playlist.id) })
                            }
                        }
                    }
                }
            } else {
                // 1. Edge-to-Edge Faded Hero Spotlight Banner
                item(key = "rhythmHero") {
                    RhythmHeroSpotlightBanner(
                        tracks = heroTracks,
                        isLoading = loading && heroTracks.isEmpty(),
                        onPlayTrack = { t -> controller.playTrack(t, songs.ifEmpty { heroTracks }) }
                    )
                }

                // 2. Recently Played
                if (recentlyPlayedList.isNotEmpty()) {
                    item(key = "recentlyPlayedSection") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Recently Played",
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Continue your musical journey",
                                        color = RhythmSubText,
                                        fontSize = 12.sp
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val playTap = rememberSpringTapModifier(
                                        onClick = { controller.playTrack(recentlyPlayedList.first(), recentlyPlayedList) },
                                        scaleDown = 0.92f
                                    )
                                    Row(
                                        modifier = Modifier
                                            .height(38.dp)
                                            .then(playTap)
                                            .clip(RoundedCornerShape(50))
                                            .background(AvoColors.MusicLavender)
                                            .padding(horizontal = 15.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            null,
                                            tint = AvoColors.MusicLavenderText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Play",
                                            color = AvoColors.MusicLavenderText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }


                                    val shuffleTap = rememberSpringTapModifier(
                                        onClick = { controller.playShuffled(recentlyPlayedList) },
                                        scaleDown = 0.9f
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .then(shuffleTap)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(AvoColors.MusicLavender),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            "Shuffle",
                                            tint = AvoColors.MusicLavenderText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(recentlyPlayedList, key = { idx, track -> "rp-${track.id}-$idx" }) { _, track ->
                                    val isCurrent = controller.currentTrack?.id == track.id
                                    val isPlayingNow = isCurrent && controller.isPlaying
                                    val tapMod = rememberSpringTapModifier(
                                        onClick = { controller.playTrack(track, recentlyPlayedList) },
                                        scaleDown = 0.96f
                                    )
                                    Row(
                                        modifier = Modifier
                                            .width(232.dp)
                                            .then(tapMod)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(if (isCurrent) Color(0xFF2A243D) else RhythmCardBg)
                                            .border(
                                                1.dp,
                                                if (isCurrent) RhythmLavenderSoft.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.06f),
                                                RoundedCornerShape(18.dp)
                                            )
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(ScallopCookieShape(lobes = 10))
                                                .background(AvoColors.MusicCanvas),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(track.coverUrl)).crossfade(true).build(),
                                                contentDescription = track.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                color = if (isCurrent) RhythmLavenderSoft else Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = track.artist,
                                                color = RhythmSubText,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isPlayingNow) {
                                            EqualizerBars(color = searchAccent, modifier = Modifier.padding(end = 4.dp))
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = RhythmSubText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2.5 Made For You (Hybrid CF + Tag/Artist Content + 20% Exploration Shelf)
                if (controller.madeForYouTracks.isNotEmpty()) {
                    item(key = "madeForYouSection") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.AutoAwesome, null, tint = searchAccent, modifier = Modifier.size(17.dp))
                                        Text(
                                            text = "Made For You",
                                            color = Color.White,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Text(
                                        text = "Familiar favourites mixed with fresh discovery",
                                        color = RhythmSubText,
                                        fontSize = 12.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(AvoColors.MusicPurple)
                                        .clickable {
                                            controller.playTrack(controller.madeForYouTracks.first(), controller.madeForYouTracks)
                                        }
                                        .padding(horizontal = 13.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text("Play Mix", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(controller.madeForYouTracks, key = { idx, track -> "mfy-${track.id}-$idx" }) { _, track ->
                                    Column(
                                        modifier = Modifier
                                            .width(138.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(RhythmCardBg)
                                            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                                            .clickable { controller.playTrack(track, controller.madeForYouTracks) }
                                            .padding(10.dp)
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(track.coverUrl)).crossfade(true).build(),
                                            contentDescription = track.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(AvoColors.MusicCapsule)
                                        )
                                        Spacer(modifier = Modifier.height(7.dp))
                                        Text(
                                            text = track.title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = track.artist,
                                            color = RhythmSubText,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2.6 Your Top Songs (30-Day Half-Life Decayed vs All-Time Play Counts)
                val topDecayed = controller.listeningInsights.decayedTopTracks
                val topAllTime = controller.listeningInsights.allTimeTopTracks
                if (topDecayed.isNotEmpty() || topAllTime.isNotEmpty()) {
                    item(key = "yourTopSongsSection") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Your Top Songs",
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = if (topSongsWindow == "30d") "Weighted with 30-day recency decay" else "All-time counted plays",
                                        color = RhythmSubText,
                                        fontSize = 12.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(AvoColors.MusicCapsule)
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    listOf("30d" to "30 Days", "all" to "All Time").forEach { (id, lbl) ->
                                        val active = topSongsWindow == id
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (active) AvoColors.MusicPurple else Color.Transparent)
                                                .clickable { topSongsWindow = id }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = lbl,
                                                color = if (active) Color.White else RhythmSubText,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            val displayedTop = if (topSongsWindow == "30d") {
                                topDecayed.map { it to null }.ifEmpty { topAllTime.map { it.first to it.second } }
                            } else {
                                topAllTime.map { it.first to it.second }.ifEmpty { topDecayed.map { it to null } }
                            }.take(8)
                            val topQueue = displayedTop.map { it.first }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                displayedTop.forEachIndexed { idx, (track, playsCount) ->
                                    val disliked = controller.isTrackDisliked(track.id)
                                    MusicTrackRow(
                                        track = track,
                                        isCurrent = controller.currentTrack?.id == track.id,
                                        isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                        isLiked = likedTracks.any { it.id == track.id },
                                        isDisliked = disliked,
                                        trackNumberBadge = idx + 1,
                                        subtitleOverride = if (playsCount != null) "${track.artist} · $playsCount plays" else null,
                                        isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                                        onClick = { controller.playTrack(track, topQueue) },
                                        onToggleLike = { onToggleLike(track) },
                                        isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                        onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                        onAddToPlaylist = { trackToAddToPlaylist = track },
                                        onPlayNext = { controller.playNextTrack(track) },
                                        onAddToQueue = { controller.enqueueTrack(track) },
                                        onStartSongRadio = { controller.startSongRadio(track) },
                                        onGoToAlbum = { openAlbumFromTrack(track) },
                                        onGoToArtist = { openArtistByName(track.artist, track.artistId, track.coverUrl) },
                                        onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                                        onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Featured Albums — 2-column Grid
                if (albums.isNotEmpty()) {
                    val displayedAlbums = if (showAllAlbums) albums else albums.take(6)
                    item(key = "featuredAlbumsHeader") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Featured Albums",
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { showAllAlbums = !showAllAlbums }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (showAllAlbums) "Show Less" else "Explore",
                                    color = searchAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    null,
                                    tint = searchAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    val albumPairs = displayedAlbums.chunked(2)
                    items(albumPairs.size, key = { idx -> "albumPair-$idx" }) { idx ->
                        val pair = albumPairs[idx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { album ->
                                val albumTap = rememberSpringTapModifier(
                                    onClick = { openAlbumPage(album) },
                                    scaleDown = 0.96f
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(albumTap)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(RhythmCardBg)
                                        .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(18.dp))
                                        .padding(10.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(album.coverUrl).crossfade(true).build(),
                                        contentDescription = album.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(AvoColors.MusicCapsule)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = album.title,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = listOfNotNull(album.artist.takeIf { it.isNotBlank() }, album.year.takeIf { it.isNotBlank() }).joinToString(" · "),
                                        color = RhythmSubText,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // 4. Popular Artists (Scallop 12-lobe Portraits)
                if (artists.isNotEmpty()) {
                    item(key = "artistsRow") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Popular Artists",
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(artists, key = { idx, artist -> "home-artist-${artist.id}-$idx" }) { _, artist ->
                                    val artistTap = rememberSpringTapModifier(
                                        onClick = { openArtistPage(artist) },
                                        scaleDown = 0.94f
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(102.dp)
                                            .then(artistTap)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(RhythmCardBg)
                                            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(18.dp))
                                            .padding(horizontal = 10.dp, vertical = 12.dp)
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                            contentDescription = artist.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(74.dp)
                                                .clip(ScallopCookieShape(lobes = 12))
                                                .background(AvoColors.MusicCanvas)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = artist.name,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = "Artist",
                                            color = RhythmSubText,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Flix-Music Showcase
                val hasFlix = flixDiscover.topTracks.isNotEmpty() ||
                    flixDiscover.trendingTracks.isNotEmpty() ||
                    flixDiscover.audiusTracks.isNotEmpty() ||
                    flixDiscover.playlists.isNotEmpty()
                if (hasFlix) {
                    item(key = "flixMusicSection") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Flix-Music",
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Global mixes, indie & direct HQ streams",
                                        color = RhythmSubText,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    listOf(
                                        "top" to "Global Top",
                                        "trending" to "Trending Mix",
                                        "audius" to "Audius Direct",
                                        "playlists" to "Playlists"
                                    )
                                ) { (id, label) ->
                                    val active = flixTab == id
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (active) AvoColors.MusicLavender else RhythmCardBg)
                                            .border(
                                                1.dp,
                                                if (active) AvoColors.MusicLavender else Color.White.copy(alpha = 0.08f),
                                                RoundedCornerShape(50)
                                            )
                                            .clickable { flixTab = id }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (active) AvoColors.MusicLavenderText else RhythmSubText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            if (flixTab == "playlists") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(flixDiscover.playlists, key = { idx, pl -> "pl-${pl.id}-$idx" }) { _, pl ->
                                        Column(
                                            modifier = Modifier
                                                .width(142.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(RhythmCardBg)
                                                .clickable { openPlaylistDetail(pl) }
                                                .padding(10.dp)
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(pl.coverUrl).crossfade(true).build(),
                                                contentDescription = pl.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(AvoColors.MusicCapsule)
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(pl.title, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pl.trackCount} tracks · ${pl.creator}", color = RhythmSubText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            } else {
                                val flixTracks = when (flixTab) {
                                    "trending" -> flixDiscover.trendingTracks.ifEmpty { flixDiscover.topTracks }
                                    "audius" -> flixDiscover.audiusTracks.ifEmpty { flixDiscover.topTracks }
                                    else -> flixDiscover.topTracks
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    flixTracks.take(8).forEach { track ->
                                        val disliked = controller.isTrackDisliked(track.id)
                                        MusicTrackRow(
                                            track = track,
                                            isCurrent = controller.currentTrack?.id == track.id,
                                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                            isLiked = likedTracks.any { it.id == track.id },
                                            isDisliked = disliked,
                                            isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                                            liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                                            onClick = { controller.playTrack(track, flixTracks) },
                                            onToggleLike = { onToggleLike(track) },
                                            isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                            onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                            onAddToPlaylist = { trackToAddToPlaylist = track },
                                            onPlayNext = { controller.playNextTrack(track) },
                                            onAddToQueue = { controller.enqueueTrack(track) },
                                            onStartSongRadio = { controller.startSongRadio(track) },
                                            onGoToAlbum = { openAlbumFromTrack(track) },
                                            onGoToArtist = { openArtistByName(track.artist, track.artistId, track.coverUrl) },
                                            onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                                            onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Trending Songs
                item(key = "trendingSongsTitle") {
                    Text(
                        text = "Top Tracks",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }

                if (loading && songs.isEmpty()) {
                    items(6) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(64.dp)
                        )
                    }
                } else {
                    itemsIndexed(songs, key = { idx, track -> "home-song-${track.id}-$idx" }) { _, track ->
                        val disliked = controller.isTrackDisliked(track.id)
                        MusicTrackRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = likedTracks.any { it.id == track.id },
                            isDisliked = disliked,
                            isExcludedFromTaste = controller.isExcludedFromTaste(track.id),
                            liveDurationMs = if (controller.currentTrack?.id == track.id) controller.durationMs else 0L,
                            onClick = { controller.playTrack(track, songs) },
                            onToggleLike = { onToggleLike(track) },
                            isDownloaded = downloadedTracks.any { it.track.id == track.id },
                            onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                            onAddToPlaylist = { trackToAddToPlaylist = track },
                            onPlayNext = { controller.playNextTrack(track) },
                            onAddToQueue = { controller.enqueueTrack(track) },
                            onStartSongRadio = { controller.startSongRadio(track) },
                            onGoToAlbum = { openAlbumFromTrack(track) },
                            onGoToArtist = { openArtistByName(track.artist, track.artistId, track.coverUrl) },
                            onToggleExcludeTaste = { controller.toggleExcludeFromTaste(track.id) },
                            onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                        )
                    }
                }
            }
        }
    }


    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("Create playlist", color = Color.White) },
            text = {
                BasicTextField(
                    value = newPlaylistTitle,
                    onValueChange = { newPlaylistTitle = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(AvoColors.MusicLavender),
                    modifier = Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp)).padding(14.dp),
                    decorationBox = { inner -> if (newPlaylistTitle.isEmpty()) Text("Playlist name", color = RhythmSubText); inner() }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreatePlaylist(newPlaylistTitle)
                    newPlaylistTitle = ""
                    showCreatePlaylist = false
                }, enabled = newPlaylistTitle.isNotBlank()) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") } },
            containerColor = RhythmCardBg
        )
    }

    trackToAddToPlaylist?.let { track ->
        AlertDialog(
            onDismissRequest = { trackToAddToPlaylist = null },
            title = { Text("Add to playlist", color = Color.White) },
            text = {
                if (playlists.isEmpty()) Text("Create a playlist first from the Playlists tab.", color = RhythmSubText)
                else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    playlists.forEach { playlist ->
                        TextButton(onClick = {
                            onAddTrackToPlaylist(playlist.id, track)
                            trackToAddToPlaylist = null
                        }) { Text(playlist.title, color = Color.White) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { trackToAddToPlaylist = null }) { Text("Close") } },
            containerColor = RhythmCardBg
        )
    }

    // Queue Modal Sheet
    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AvoColors.SurfaceDark,
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("PLAYING QUEUE", color = searchAccent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
                        Text("Up next", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${controller.queueEntries.size} tracks in this session", color = RhythmSubText, fontSize = 11.sp)
                    }
                    Icon(
                        Icons.Rounded.Close,
                        "Close",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp).clickable { showQueueSheet = false }
                    )
                }
                controller.currentTrack?.let { current ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF29223B))
                            .border(1.dp, AvoColors.MusicLavender.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                            .padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(current.coverUrl)).crossfade(true).build(),
                            contentDescription = current.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("NOW PLAYING", color = searchAccent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
                            Text(current.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(current.artist, color = RhythmSubText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(
                            if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp).clickable { controller.togglePlayPause() }
                        )
                    }
                }
                RhythmQueueContent(
                    controller = controller,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)
                )
            }
        }
    }

    // Audio Quality Bottom Sheet
    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AvoColors.SurfaceDark,
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Rhythm Audio Quality", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Select preferred streaming bitrate tier", color = RhythmSubText, fontSize = 12.5.sp)
                listOf(
                    "MAX" to "Lossless / 320 kbps Ultra",
                    "HIGH" to "High (192–256 kbps AAC)",
                    "MED" to "Balanced (128 kbps)",
                    "LOW" to "Data Saver (64 kbps)"
                ).forEach { (code, desc) ->
                    val active = controller.audioQuality == code
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) AvoColors.MusicPurple.copy(alpha = 0.25f) else RhythmCardBg)
                            .border(1.dp, if (active) AvoColors.MusicPurple else Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                            .clickable {
                                controller.updateAudioQuality(code)
                                showQualitySheet = false
                            }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(code, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(desc, color = RhythmSubText, fontSize = 12.sp)
                        }
                        if (active) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = searchAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RhythmHeroSpotlightBanner(
    tracks: List<MusicTrack>,
    isLoading: Boolean,
    onPlayTrack: (MusicTrack) -> Unit
) {
    val context = LocalContext.current

    // Matching Hero Banner Loading Skeleton (spinning disc + hero layout shimmer)
    if (isLoading || tracks.isEmpty()) {
        val infinite = rememberInfiniteTransition(label = "rhythmHeroLoad")
        val spinAngle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "discSpin"
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .background(AvoColors.MusicCanvas)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(
                                AvoColors.MusicPurple.copy(alpha = 0.26f),
                                AvoColors.CardDark,
                                AvoColors.MusicCanvas
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(AvoColors.MusicPurple.copy(alpha = 0.22f))
                        .border(1.dp, RhythmLavenderSoft.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = AvoColors.MusicPurple,
                        modifier = Modifier
                            .size(34.dp)
                            .graphicsLayer { rotationZ = spinAngle }
                    )
                }
                Text("Loading Rhythm...", color = AvoColors.MusicPurple, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShimmerBox(modifier = Modifier.width(190.dp).height(28.dp), shape = RoundedCornerShape(10.dp))
                ShimmerBox(modifier = Modifier.width(136.dp).height(16.dp), shape = RoundedCornerShape(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShimmerBox(modifier = Modifier.width(108.dp).height(42.dp), shape = RoundedCornerShape(50))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(6) { i ->
                            Box(
                                modifier = Modifier
                                    .width(if (i == 0) 24.dp else 7.dp)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = if (i == 0) 0.32f else 0.14f))
                            )
                        }
                    }
                    ShimmerBox(modifier = Modifier.width(48.dp).height(20.dp), shape = RoundedCornerShape(6.dp))
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { tracks.size })
    val scope = rememberCoroutineScope()
    var pauseAutoRotate by remember { mutableStateOf(false) }

    LaunchedEffect(tracks.size, pagerState.currentPage, pauseAutoRotate, pagerState.isScrollInProgress) {
        if (tracks.size <= 1 || pauseAutoRotate || pagerState.isScrollInProgress) return@LaunchedEffect
        delay(6500L)
        val next = (pagerState.currentPage + 1) % tracks.size
        pagerState.animateScrollToPage(next)
    }

    val currentTrack = tracks[pagerState.currentPage.coerceIn(tracks.indices)]

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(292.dp)
            .background(AvoColors.MusicCanvas)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val slide = tracks[page]
            AsyncImage(
                model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(slide.coverUrl)).crossfade(320).build(),
                contentDescription = slide.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Fixed Rhythm Studio dark canvas edge-to-edge fading scrims (no dynamic artwork color tinting)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(AvoColors.MusicCanvas, Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0x99100E14),
                            AvoColors.MusicCanvas
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xDC100E14),
                            Color(0x40100E14),
                            Color.Transparent
                        )
                    )
                )
        )

        // Rhythm header mark matching the original Rhythm Home spotlight
        Text(
            text = "Rhythm",
            color = Color.White,
            fontSize = 24.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .graphicsLayer {
                    translationX = (-pagerState.currentPageOffsetFraction * 40f).coerceIn(-40f, 40f)
                }
        ) {
            AnimatedContent(
                targetState = currentTrack,
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
                label = "musicHeroText"
            ) { track ->
                Column(
                    modifier = Modifier.elasticLogoRubber(
                        activeKey = track.id,
                        onPauseAutoRotate = { pauseAutoRotate = it }
                    )
                ) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        color = AvoColors.TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Play CTA + Dot/Elongated Active Indicator + Release Year
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val playTap = rememberSpringTapModifier(onClick = { onPlayTrack(currentTrack) }, scaleDown = 0.93f)
                Row(
                    modifier = Modifier
                        .height(42.dp)
                        .then(playTap)
                        .clip(RoundedCornerShape(50))
                        .background(AvoColors.MusicPurple)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(19.dp))
                    Text("Play", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }

                if (tracks.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tracks.forEachIndexed { idx, _ ->
                            val active = idx == pagerState.currentPage
                            val pillWidth by animateDpAsState(
                                targetValue = if (active) 24.dp else 7.dp,
                                animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
                                label = "heroDot"
                            )
                            Box(
                                modifier = Modifier
                                    .width(pillWidth)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (active) AvoColors.MusicLavender else Color.White.copy(alpha = 0.28f))
                                    .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                            )
                        }
                    }
                }

                val yearLabel = currentTrack.releaseYear.ifBlank { "2026" }
                Text(
                    text = yearLabel,
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun RhythmQueueContent(
    controller: MusicPlayerController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val entries = controller.queueEntries
    val hasUserQueue = entries.any { !it.isCurrent && it.origin == Origin.USER_QUEUE }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (controller.autoplayEnabled) AvoColors.MusicPurple.copy(alpha = 0.28f) else RhythmCardBg)
                        .border(
                            1.dp,
                            if (controller.autoplayEnabled) RhythmLavenderSoft.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f),
                            RoundedCornerShape(50)
                        )
                        .clickable { controller.setAutoplayEnabled(!controller.autoplayEnabled) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (controller.autoplayEnabled) RhythmLavenderSoft else RhythmSubText,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (controller.autoplayEnabled) "Autoplay On" else "Autoplay Off",
                        color = if (controller.autoplayEnabled) Color.White else RhythmSubText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (hasUserQueue) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { controller.clearUserQueue() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ClearAll,
                            contentDescription = "Clear queued songs",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Clear",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Text(
                text = if (entries.isEmpty()) "0 songs" else "${entries.size} in queue",
                color = RhythmSubText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (entries.isEmpty()) {
            Text(
                text = "Your playback queue is empty. Tap any song to start listening.",
                color = RhythmSubText,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(entries, key = { idx, item -> "qe-${item.origin.name}-${item.track.id}-$idx" }) { _, entry ->
                    val t = entry.track
                    val active = entry.isCurrent
                    val badgeLabel = when {
                        active -> "NOW PLAYING"
                        entry.origin == Origin.USER_QUEUE -> "QUEUED"
                        entry.origin == Origin.AUTOPLAY -> "AUTOPLAY"
                        else -> "UP NEXT"
                    }
                    val badgeColor = when {
                        active -> AvoColors.TextPrimary
                        entry.origin == Origin.USER_QUEUE -> Color(0xFF8DE084)
                        entry.origin == Origin.AUTOPLAY -> RhythmLavenderSoft
                        else -> RhythmSubText
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) AvoColors.CardDark else RhythmCardBg)
                            .border(
                                1.dp,
                                if (active) LocalAccentColor.current.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.05f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { controller.playQueueEntry(entry) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(t.coverUrl)).crossfade(true).build(),
                            contentDescription = t.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    color = badgeColor,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.5.sp
                                )
                                if (entry.origin == Origin.AUTOPLAY && entry.reasons.isNotEmpty()) {
                                    Text(
                                        text = "· ${entry.reasons.take(2).joinToString(" · ")}",
                                        color = AvoColors.MusicPurple.copy(alpha = 0.85f),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = t.title,
                                color = if (active) RhythmLavenderSoft else Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = t.artist,
                                color = RhythmSubText,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (active && controller.isPlaying) {
                            EqualizerBars(color = AvoColors.MusicPurple)
                        } else if (!active) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (entry.origin == Origin.USER_QUEUE || entry.origin == Origin.AUTOPLAY) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Move up",
                                        tint = AvoColors.MusicPurple,
                                        modifier = Modifier
                                            .size(19.dp)
                                            .clickable { controller.moveQueueEntryUp(t.id) }
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ThumbDown,
                                    contentDescription = "Don't play this song",
                                    tint = RhythmSubText,
                                    modifier = Modifier
                                        .size(17.dp)
                                        .clickable { controller.dislikeTrack(t) }
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove from queue",
                                    tint = RhythmSubText,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { controller.removeFromQueue(t.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicTrackRow(
    track: MusicTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    isDownloaded: Boolean = false,
    isDisliked: Boolean = false,
    trackNumberBadge: Int? = null,
    subtitleOverride: String? = null,
    isExcludedFromTaste: Boolean = false,
    liveDurationMs: Long = 0L,
    highlightedTitle: AnnotatedString? = null,
    onDownload: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onStartSongRadio: (() -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onToggleExcludeTaste: (() -> Unit)? = null,
    onDislike: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.97f)
    var showRowMenu by remember { mutableStateOf(false) }
    val hasMenuActions = onAddToPlaylist != null || onPlayNext != null || onAddToQueue != null ||
        onDislike != null || onStartSongRadio != null || onGoToAlbum != null ||
        onGoToArtist != null || onToggleExcludeTaste != null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(tapMod)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) AvoColors.CardDark else RhythmCardBg)
            .border(
                1.dp,
                if (isCurrent) AvoColors.MusicPurple else Color.White.copy(alpha = 0.06f),
                RoundedCornerShape(16.dp)
            )
            .graphicsLayer { alpha = if (isDisliked) 0.56f else 1f }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (trackNumberBadge != null) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                if (isCurrent && isPlaying) {
                    EqualizerBars(color = AvoColors.MusicPurple)
                } else {
                    Text(
                        text = "$trackNumberBadge",
                        color = if (isCurrent) RhythmLavenderSoft else RhythmSubText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        AsyncImage(
            model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(track.coverUrl)).crossfade(true).build(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(50.dp)
                .clip(ScallopCookieShape(lobes = 10))
                .background(AvoColors.MusicCanvas)
        )
        Column(modifier = Modifier.weight(1f)) {
            if (highlightedTitle != null) {
                Text(
                    text = highlightedTitle,
                    color = if (isCurrent) RhythmLavenderSoft else Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = track.title,
                    color = if (isCurrent) RhythmLavenderSoft else Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (track.explicit) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("E", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                val validDuration = when {
                    liveDurationMs > 0L -> formatAudioMs(liveDurationMs)
                    track.durationSec > 0 -> "%d:%02d".format(track.durationSec / 60, track.durationSec % 60)
                    track.durationFormatted.isNotBlank() && track.durationFormatted != "0:00" -> track.durationFormatted
                    else -> ""
                }
                val defaultArtistMeta = buildString {
                    if (track.isVideo) append("Video · ")
                    append(track.artist)
                    if (validDuration.isNotBlank()) {
                        append(" · ")
                        append(validDuration)
                    }
                }
                val baseSub = subtitleOverride ?: defaultArtistMeta
                val statusSub = when {
                    isDisliked -> "${track.artist} · Hidden from autoplay"
                    isExcludedFromTaste -> "$baseSub · Taste excluded"
                    else -> baseSub
                }
                Text(
                    text = statusSub,
                    color = if (isDisliked) Color(0xFFFCA5A5) else RhythmSubText,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onDownload != null) {
            Icon(
                Icons.Rounded.Download,
                contentDescription = if (isDownloaded) "Remove download" else "Download",
                tint = if (isDownloaded) Color(0xFF8DE0B2) else RhythmSubText,
                modifier = Modifier.size(20.dp).clickable { onDownload() }
            )
        }
        Icon(
            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Like",
            tint = if (isLiked) Color(0xFFF43F5E) else RhythmSubText,
            modifier = Modifier
                .size(21.dp)
                .clickable { onToggleLike() }
        )
        if (hasMenuActions) {
            Box {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = RhythmSubText,
                    modifier = Modifier
                        .size(21.dp)
                        .clickable { showRowMenu = true }
                )
                DropdownMenu(
                    expanded = showRowMenu,
                    onDismissRequest = { showRowMenu = false },
                    modifier = Modifier.background(AvoColors.CardDark)
                ) {
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text("Play Next", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, null, tint = AvoColors.TextSecondary) },
                            onClick = {
                                showRowMenu = false
                                onPlayNext()
                            }
                        )
                    }
                    if (onAddToQueue != null) {
                        DropdownMenuItem(
                            text = { Text("Add to Queue", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = Color(0xFF8DE084)) },
                            onClick = {
                                showRowMenu = false
                                onAddToQueue()
                            }
                        )
                    }
                    if (onStartSongRadio != null) {
                        DropdownMenuItem(
                            text = { Text("Start Song Radio", color = AvoColors.TextSecondary, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = AvoColors.TextSecondary) },
                            onClick = {
                                showRowMenu = false
                                onStartSongRadio()
                            }
                        )
                    }
                    if (onGoToAlbum != null) {
                        DropdownMenuItem(
                            text = { Text("Go to Album", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Album, null, tint = Color.White) },
                            onClick = {
                                showRowMenu = false
                                onGoToAlbum()
                            }
                        )
                    }
                    if (onGoToArtist != null) {
                        DropdownMenuItem(
                            text = { Text("Go to Artist", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Person, null, tint = Color.White) },
                            onClick = {
                                showRowMenu = false
                                onGoToArtist()
                            }
                        )
                    }
                    if (onAddToPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Add to Playlist", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Add, null, tint = Color.White) },
                            onClick = {
                                showRowMenu = false
                                onAddToPlaylist()
                            }
                        )
                    }
                    if (onToggleExcludeTaste != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isExcludedFromTaste) "Include in Taste Profile" else "Exclude from Taste Profile",
                                    color = if (isExcludedFromTaste) Color(0xFF8DE084) else Color.White,
                                    fontSize = 13.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.VisibilityOff,
                                    null,
                                    tint = if (isExcludedFromTaste) Color(0xFF8DE084) else RhythmSubText
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                onToggleExcludeTaste()
                            }
                        )
                    }
                    if (onDislike != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isDisliked) "Allow in Autoplay Again" else "Don't Play This Song",
                                    color = if (isDisliked) Color(0xFF8DE084) else Color(0xFFFCA5A5),
                                    fontSize = 13.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (isDisliked) Icons.Rounded.AutoAwesome else Icons.Rounded.Block,
                                    null,
                                    tint = if (isDisliked) Color(0xFF8DE084) else Color(0xFFFCA5A5)
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                onDislike()
                            }
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(if (isPlaying) 11.dp else 18.dp))
                .background(AvoColors.MusicPurple),
            contentAlignment = Alignment.Center
        ) {
            if (isPlaying) {
                EqualizerBars(color = Color.White)
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}


@Composable
private fun MusicBeatVisualizer(
    controller: MusicPlayerController,
    modifier: Modifier = Modifier
) {
    val levels = controller.visualizerLevels
    Canvas(modifier = modifier) {
        val count = levels.size.coerceAtLeast(1)
        val gap = size.width * 0.035f
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        levels.forEachIndexed { index, raw ->
            val level = if (controller.isPlaying) raw.coerceIn(0.08f, 1f) else 0.08f
            val barHeight = size.height * level
            val x = index * (barWidth + gap)
            drawRoundRect(
                color = Color.White.copy(alpha = 0.55f + level * 0.4f),
                topLeft = Offset(x, (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f)
            )
        }
    }
}

private fun highResolutionArtworkUrl(rawUrl: String?): String {
    val url = rawUrl?.trim().orEmpty()
    if (url.isBlank()) return url
    val host = url.substringAfter("://", "").substringBefore('/').substringBefore(':').lowercase()
    val clean = url.substringBefore('#').substringBefore('?')
    if (host == "i.ytimg.com" || host.endsWith(".ytimg.com")) {
        val videoMatch = Regex("/vi(?:_webp)?/([^/?#]+)/(?:mqdefault|hqdefault|sddefault|hq720|maxresdefault)\\.(jpg|webp)$").find(clean)
        if (videoMatch != null) {
            val videoId = videoMatch.groupValues[1]
            return "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"
        }
    }
    if (host.endsWith(".googleusercontent.com") || host.endsWith(".ggpht.com")) {
        return if (Regex("=s\\d+").containsMatchIn(url)) {
            url.replace(Regex("=s\\d+"), "=s1200")
        } else {
            "${url.substringBefore('#').substringBefore('?')}=s1200"
        }
    }
    return url
}

@Composable
fun MusicMiniPlayerBar(
    controller: MusicPlayerController,
    onOpenSheet: () -> Unit,
    onOpenLyrics: () -> Unit = onOpenSheet,
    onOpenQueue: () -> Unit = onOpenSheet,
    modifier: Modifier = Modifier
) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current

    // Fixed Rhythm Studio dark purple-charcoal gradient and pastel lavender ring (no artwork palette extraction).
    val miniPlayerGradient = listOf(Color(0xFF261E3A), Color(0xFF171421))
    val miniPlayerControl = Color(0xFF2D273D)
    val miniPlayerRing = Color(0xFFD2C7FF)

    // A continuous, slow album-ring rotation while music is playing.
    val artworkMotion = rememberInfiniteTransition(label = "miniPlayerArtworkMotion")
    val ringRotation by artworkMotion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "miniPlayerRingRotation"
    )
    val artworkPulse by artworkMotion.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "miniPlayerArtworkPulse"
    )
    val coverScale by animateFloatAsState(
        targetValue = if (controller.isPlaying) artworkPulse else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f),
        label = "miniPlayerCoverScale"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .shadow(12.dp, RoundedCornerShape(34.dp), clip = false)
            .clip(RoundedCornerShape(34.dp))
            .background(Brush.horizontalGradient(miniPlayerGradient))
            .border(1.dp, Color(0xFFC9BEFF).copy(alpha = 0.28f), RoundedCornerShape(34.dp))
            .clickable { onOpenSheet() }
            .height(72.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Circular artwork with rotating lavender arc ring
        Box(
            modifier = Modifier.size(56.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = if (controller.isPlaying) ringRotation else 0f }
            ) {
                drawCircle(
                    color = miniPlayerRing.copy(alpha = 0.35f),
                    style = Stroke(width = 4.5.dp.toPx())
                )
                drawArc(
                    color = miniPlayerRing,
                    startAngle = -92f,
                    sweepAngle = 108f,
                    useCenter = false,
                    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(highResolutionArtworkUrl(track.coverUrl))
                    .crossfade(true)
                    .build(),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                    }
                    .clip(CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.78f), CircleShape)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .clickable { onOpenSheet() },
            verticalArrangement = Arrangement.Center
        ) {
            androidx.compose.animation.AnimatedContent(
                targetState = track.id,
                transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn(tween(180))) togetherWith
                        (slideOutVertically { -it / 2 } + fadeOut(tween(140)))
                },
                label = "miniPlayerTrackText"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        color = Color(0xFFC2B9DC),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(miniPlayerControl)
                    .clickable { controller.playPrevious() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF845FF7), Color(0xFF6A47D9))
                        )
                    )
                    .clickable { controller.togglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                if (controller.isBuffering) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Icon(
                        if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (controller.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(miniPlayerControl)
                    .clickable { controller.playNext() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicNowPlayingSheet(
    controller: MusicPlayerController,
    likedTracks: List<MusicTrack>,
    initialView: String = "player",
    onToggleLike: (MusicTrack) -> Unit,
    onDismiss: () -> Unit
) {
    val track = controller.currentTrack ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    // Fixed Rhythm Studio colors (no artwork dominant-color extraction).
    val playerBackgroundColor = Color(0xFF121018)
    val playerSurfaceColor = Color(0xFF1B1922)
    val playerControlBg = Color(0xFF24212C)
    val playerDeckControlBg = Color(0xFF2D2A37)
    val playerPrimaryPurple = Color(0xFF7B57E8)
    val playerLavender = Color(0xFFD2C7FF)
    val playerContentWhite = Color.White
    val rhythmSheetPalette = AvoThemePalette(
        background = playerBackgroundColor,
        surface = playerSurfaceColor,
        card = playerSurfaceColor,
        tile = playerControlBg,
        dock = playerBackgroundColor,
        border = Color(0x20FFFFFF),
        borderStrong = Color(0x38FFFFFF),
        fill = Color(0x14FFFFFF),
        fillStrong = Color(0x26FFFFFF),
        textPrimary = Color(0xFFF4F0FF),
        textSecondary = Color(0xFFA79FC0),
        textMuted = Color(0xFF777184)
    )

    val liked = likedTracks.any { it.id == track.id }
    var activeModalView by remember(initialView) { mutableStateOf(initialView) } // player | lyrics | queue | quality

    val visualizerPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) controller.startAudioVisualizer()
    }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            controller.startAudioVisualizer()
        } else {
            visualizerPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(track.id, controller.isPlaying) {
        if (controller.isPlaying &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) {
            repeat(12) {
                if (controller.visualizerHasSignal) return@LaunchedEffect
                controller.startAudioVisualizer()
                delay(500L)
            }
        }
    }
    var showMoreMenu by remember { mutableStateOf(false) }
    var trackNavDir by remember { mutableIntStateOf(1) }
    var likeBurstCount by remember { mutableIntStateOf(0) }

    val audioOutput = remember(controller.isPlaying, activeModalView) {
        try {
            val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager
            val devices = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
            val bt = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
            val wired = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
            when {
                bt != null -> Triple("bt", bt.productName?.toString()?.ifBlank { "Bluetooth Audio" } ?: "Bluetooth Audio", true)
                wired != null -> Triple("wired", "Wired Headphones", true)
                else -> Triple("speaker", "Phone Speaker · ${controller.audioQuality}", false)
            }
        } catch (_: Exception) {
            Triple("speaker", "Phone Speaker · ${controller.audioQuality}", false)
        }
    }

    val playShapeRadius by animateDpAsState(
        targetValue = if (controller.isPlaying) 22.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 340f),
        label = "playCornerMorph"
    )
    val heartScale by animateFloatAsState(
        targetValue = if (liked) 1.15f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
        label = "heartPopScale"
    )
    val likeBurstProgress = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(likeBurstCount) {
        if (likeBurstCount > 0) {
            likeBurstProgress.snapTo(0f)
            likeBurstProgress.animateTo(1f, tween(440))
        }
    }

    CompositionLocalProvider(
        LocalAvoThemePalette provides rhythmSheetPalette,
        LocalAccentColor provides playerPrimaryPurple
    ) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = playerPrimaryPurple,
                onPrimary = Color.White,
                secondary = playerLavender,
                tertiary = Color(0xFF8DE084),
                background = playerBackgroundColor,
                onBackground = Color.White,
                surface = Color(0xFF201D28),
                onSurface = Color.White,
                surfaceVariant = playerControlBg,
                onSurfaceVariant = Color(0xFFA79FC0)
            )
        ) {
            ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = sheetState,
                containerColor = playerBackgroundColor,
                contentColor = playerContentWhite,
                dragHandle = null
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF2A1E46),
                                    Color(0xFF171322),
                                    playerBackgroundColor
                                ),
                                radius = 980f
                            )
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top Header matching Rhythm Studio screenshot
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(playerControlBg)
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                                    .clickable {
                                        if (activeModalView != "player") {
                                            activeModalView = "player"
                                        } else {
                                            onDismiss()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (activeModalView != "player") Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50.dp))
                                        .background(Color(0xFF211E29))
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50.dp))
                                        .padding(horizontal = 13.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        "RHYTHM STUDIO",
                                        color = Color(0xFFC9BEFF),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.25.sp,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    track.album.ifBlank { track.title },
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(playerControlBg)
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                        .clickable {
                                            activeModalView = if (activeModalView == "quality") "player" else "quality"
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Info, "Audio Info", tint = Color.White, modifier = Modifier.size(20.dp))
                                }

                                Box {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(playerControlBg)
                                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                            .clickable { showMoreMenu = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, "More", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                    DropdownMenu(
                                        expanded = showMoreMenu,
                                        onDismissRequest = { showMoreMenu = false },
                                        modifier = Modifier.background(Color(0xFF201D28))
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Shuffle: ${if (controller.isShuffled) "On" else "Off"}", color = Color.White, fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Shuffle, null, tint = Color(0xFFC9BEFF)) },
                                            onClick = {
                                                controller.toggleShuffle()
                                                showMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Repeat: ${controller.repeatMode.replaceFirstChar { it.uppercase() }}", color = Color.White, fontSize = 13.sp) },
                                            leadingIcon = {
                                                Icon(
                                                    if (controller.repeatMode == "one") Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                                    null,
                                                    tint = Color(0xFFC9BEFF)
                                                )
                                            },
                                            onClick = {
                                                controller.toggleRepeat()
                                                showMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Autoplay: ${if (controller.autoplayEnabled) "On" else "Off"}", color = Color.White, fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = if (controller.autoplayEnabled) Color(0xFFC9BEFF) else RhythmSubText) },
                                            onClick = {
                                                controller.setAutoplayEnabled(!controller.autoplayEnabled)
                                                showMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Start Song Radio", color = Color(0xFFC9BEFF), fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = Color(0xFFC9BEFF)) },
                                            onClick = {
                                                showMoreMenu = false
                                                controller.startSongRadio(track)
                                            }
                                        )
                                        val trackTasteExcluded = controller.isExcludedFromTaste(track.id)
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (trackTasteExcluded) "Include in Taste Profile" else "Exclude from Taste Profile",
                                                    color = if (trackTasteExcluded) Color(0xFF8DE084) else Color.White,
                                                    fontSize = 13.sp
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.VisibilityOff,
                                                    null,
                                                    tint = if (trackTasteExcluded) Color(0xFF8DE084) else RhythmSubText
                                                )
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                controller.toggleExcludeFromTaste(track.id)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Lyrics", color = Color.White, fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Subtitles, null, tint = Color(0xFF8DE084)) },
                                            onClick = {
                                                activeModalView = "lyrics"
                                                showMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Queue (${controller.queueEntries.size})", color = Color.White, fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, null, tint = Color(0xFFC9BEFF)) },
                                            onClick = {
                                                activeModalView = "queue"
                                                showMoreMenu = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share Track", color = Color.White, fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Share, null, tint = Color(0xFFC9BEFF)) },
                                            onClick = {
                                                showMoreMenu = false
                                                val shareText = "${track.title} — ${track.artist}"
                                                runCatching {
                                                    context.startActivity(
                                                        Intent.createChooser(
                                                            Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                                            },
                                                            "Share song"
                                                        )
                                                    )
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Don't Play This Song", color = Color(0xFFFCA5A5), fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.ThumbDown, null, tint = Color(0xFFFCA5A5)) },
                                            onClick = {
                                                showMoreMenu = false
                                                controller.dislikeTrack(track)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (activeModalView == "queue") {
                            RhythmQueueContent(
                                controller = controller,
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        } else if (activeModalView == "quality") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(playerSurfaceColor)
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Streaming Audio Bitrate", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("LOW", "MED", "HIGH", "MAX").forEach { q ->
                                        val selected = controller.audioQuality == q
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (selected) playerPrimaryPurple else playerControlBg)
                                                .clickable { controller.updateAudioQuality(q) }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(q, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Text(
                                    text = "Active Output: ${audioOutput.second}",
                                    color = if (audioOutput.third) Color(0xFF8DE084) else Color(0xFFC9BEFF),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            // Animated asymmetric petal artwork matching the Rhythm Studio player screenshot.
                            val artworkMotion = rememberInfiniteTransition(label = "artworkFloat")
                            val artworkPhase by artworkMotion.animateFloat(
                                initialValue = -1f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(2800, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "artworkFloatPhase"
                            )
                            val artworkGlow by artworkMotion.animateFloat(
                                initialValue = 0.28f,
                                targetValue = 0.62f,
                                animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
                                label = "artworkGlow"
                            )
                            val beatMotion = remember { androidx.compose.animation.core.Animatable(0f) }
                            LaunchedEffect(controller.beatSequence) {
                                if (controller.beatSequence > 0 && controller.isPlaying) {
                                    beatMotion.snapTo(0.04f)
                                    beatMotion.animateTo(
                                        0.32f,
                                        spring(dampingRatio = 0.62f, stiffness = 900f)
                                    )
                                    beatMotion.animateTo(
                                        0f,
                                        tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                    )
                                }
                            }
                            val beatBounce = if (controller.isPlaying) beatMotion.value else 0f
                            val bassResponse = if (controller.isPlaying && controller.visualizerHasSignal) {
                                controller.visualizerBassEnergy.coerceIn(0f, 1f)
                            } else 0f
                            val artworkShape = RoundedCornerShape(
                                topStart = 54.dp,
                                topEnd = 22.dp,
                                bottomEnd = 54.dp,
                                bottomStart = 22.dp
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .heightIn(min = 215.dp, max = 300.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                // Fixed subtle lavender-purple halo (zero artwork color extraction)
                                Box(
                                    Modifier
                                        .size(width = 250.dp, height = 264.dp)
                                        .graphicsLayer {
                                            scaleX = 1f + artworkGlow * 0.035f
                                            scaleY = 1f + artworkGlow * 0.035f
                                            alpha = artworkGlow
                                        }
                                        .background(
                                            Brush.radialGradient(
                                                listOf(
                                                    Color(0xFF6B50D8).copy(alpha = 0.34f),
                                                    Color(0xFF473294).copy(alpha = 0.16f),
                                                    Color.Transparent
                                                )
                                            ),
                                            CircleShape
                                        )
                                )

                                // Floating decorative dots matching screenshot
                                Box(
                                    modifier = Modifier
                                        .offset(x = 126.dp, y = (-68).dp)
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(playerLavender)
                                )
                                Box(
                                    modifier = Modifier
                                        .offset(x = (-124).dp, y = 78.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF6CD669))
                                )

                                Box(
                                    modifier = Modifier
                                        .size(width = 232.dp, height = 248.dp)
                                        .graphicsLayer {
                                            translationY = artworkPhase * 2.5.dp.toPx() - beatBounce * (2.2f + bassResponse * 1.2f).dp.toPx()
                                            rotationZ = artworkPhase * 0.65f + beatBounce * (0.28f + bassResponse * 0.12f)
                                            val breathing = (if (controller.isPlaying) 1f + artworkGlow * 0.018f else 1f) +
                                                bassResponse * 0.006f + beatBounce * (0.014f + bassResponse * 0.008f)
                                            scaleX = breathing
                                            scaleY = breathing
                                        }
                                        .shadow(26.dp, artworkShape, spotColor = Color(0xFF7B57E8).copy(alpha = 0.45f))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(0xFFD2C7FF),
                                                    Color(0xFFB7A6FF),
                                                    Color(0xFF9F8CFF),
                                                    Color(0xFFAEA0FF)
                                                )
                                            ),
                                            artworkShape
                                        )
                                        .border(1.2.dp, Color.White.copy(alpha = 0.38f), artworkShape)
                                        .padding(4.dp)
                                ) {
                                    AnimatedContent(
                                        targetState = track,
                                        transitionSpec = {
                                            (slideInHorizontally(tween(320)) { it * trackNavDir / 3 } +
                                                scaleIn(tween(320), initialScale = 0.94f) +
                                                fadeIn(tween(260))) togetherWith
                                                (slideOutHorizontally(tween(220)) { -it * trackNavDir / 3 } +
                                                    scaleOut(tween(220), targetScale = 0.94f) +
                                                    fadeOut(tween(180)))
                                        },
                                        label = "asymmetricAlbumArtwork"
                                    ) { t ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(artworkShape)
                                                .background(Color(0xFF1A1625))
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(highResolutionArtworkUrl(t.coverUrl))
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = t.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(
                                                                Color.White.copy(alpha = 0.14f),
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = 0.25f)
                                                            )
                                                        )
                                                    )
                                            )
                                            // Top-left notch accent matching screenshot
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(start = 22.dp, top = 16.dp)
                                                    .width(34.dp)
                                                    .height(5.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color.White.copy(alpha = 0.58f))
                                            )
                                            // Bottom-right dark vinyl badge matching screenshot
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(end = 14.dp, bottom = 14.dp)
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xCC1B1822))
                                                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Album,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Title + Artist + Language/Year Pills Left, Lyrics & Like Rounded Square Buttons Right
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AnimatedContent(
                                    targetState = track,
                                    transitionSpec = {
                                        (slideInHorizontally(tween(260)) { it * trackNavDir / 3 } + fadeIn(tween(220))) togetherWith
                                            (slideOutHorizontally(tween(180)) { -it * trackNavDir / 3 } + fadeOut(tween(160)))
                                    },
                                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                                    label = "trackMetaSlide"
                                ) { t ->
                                    Column {
                                        Text(
                                            text = t.title,
                                            color = Color.White,
                                            fontSize = 24.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = t.artist,
                                            color = Color(0xFFC8C2D6),
                                            fontSize = 15.sp,
                                            fontFamily = FontFamily.Serif,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                        Row(
                                            modifier = Modifier.padding(top = 9.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val tagLabel = t.language.ifBlank { t.genre.ifBlank { "Music" } }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color(0xFF28223C))
                                                    .border(1.dp, Color(0xFF6C55CA), RoundedCornerShape(50))
                                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = tagLabel,
                                                    color = Color(0xFFDAD1FF),
                                                    fontSize = 11.5.sp,
                                                    fontFamily = FontFamily.Serif,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }
                                            val yearText = t.releaseYear.ifBlank { "2024" }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color(0xFF26232D))
                                                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
                                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = yearText,
                                                    color = Color(0xFFC5BFCF),
                                                    fontSize = 11.5.sp,
                                                    fontFamily = FontFamily.Serif,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(playerControlBg)
                                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                            .clickable { activeModalView = "lyrics" },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Subtitles, "Lyrics", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (liked) Color(0xFF3E2634) else playerControlBg)
                                            .border(
                                                1.dp,
                                                if (liked) Color(0xFFF43F5E) else Color.White.copy(alpha = 0.08f),
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable {
                                                if (!liked) likeBurstCount++
                                                onToggleLike(track)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (likeBurstProgress.value < 0.99f) {
                                            val bp = likeBurstProgress.value
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .graphicsLayer {
                                                        val s = 0.7f + bp * 0.95f
                                                        scaleX = s
                                                        scaleY = s
                                                        alpha = (1f - bp).coerceIn(0f, 1f)
                                                    }
                                                    .border(2.dp, Color(0xFFF43F5E), CircleShape)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = "Like",
                                            tint = if (liked) Color(0xFFF43F5E) else Color.White,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .graphicsLayer {
                                                    scaleX = heartScale
                                                    scaleY = heartScale
                                                }
                                        )
                                    }
                                }
                            }

                            if (!controller.errorMessage.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(playerSurfaceColor)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.12f),
                                            RoundedCornerShape(16.dp)
                                        )
                                        .clickable { controller.retryCurrentTrack() }
                                        .padding(horizontal = 13.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Retry audio",
                                        tint = Color(0xFFC9BEFF),
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Text(
                                        controller.errorMessage.orEmpty(),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "RETRY",
                                        color = Color(0xFFC9BEFF),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Elevated Control Deck Card (#1B1922) matching Rhythm Studio screenshot
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(playerSurfaceColor)
                                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(28.dp))
                                    .padding(horizontal = 18.dp, vertical = 17.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Top Deck Row: Wide Morphing Purple Play/Pause Pill + Scallop Next Button
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(66.dp)
                                            .clip(RoundedCornerShape(playShapeRadius))
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF7B57E8), Color(0xFF8C69F8))
                                                )
                                            )
                                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(playShapeRadius))
                                            .clickable { controller.togglePlayPause() },
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (controller.isBuffering) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.5.dp,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        } else {
                                            AnimatedContent(
                                                targetState = controller.isPlaying,
                                                transitionSpec = {
                                                    (scaleIn(tween(180), initialScale = 0.7f) + fadeIn(tween(150))) togetherWith
                                                        (scaleOut(tween(140), targetScale = 0.7f) + fadeOut(tween(120)))
                                                },
                                                label = "playIconTextMorph"
                                            ) { playing ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                        contentDescription = if (playing) "Pause" else "Play",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(27.dp)
                                                    )
                                                    Text(
                                                        text = if (playing) "Pause" else "Play",
                                                        color = Color.White,
                                                        fontSize = 19.sp,
                                                        fontFamily = FontFamily.Serif,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    ScallopActionButton(
                                        icon = Icons.Rounded.SkipNext,
                                        contentDescription = "Next Track",
                                        rotateDirection = 1f,
                                        onClick = {
                                            trackNavDir = 1
                                            controller.playNext()
                                        },
                                        size = 66.dp,
                                        containerColor = playerDeckControlBg,
                                        iconTint = Color.White
                                    )
                                }

                                // Bottom Deck Row: Scallop Prev Button + Thick Pill Scrubber with Vertical Handle
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ScallopActionButton(
                                        icon = Icons.Rounded.SkipPrevious,
                                        contentDescription = "Previous Track",
                                        rotateDirection = -1f,
                                        onClick = {
                                            trackNavDir = -1
                                            controller.playPrevious()
                                        },
                                        size = 66.dp,
                                        containerColor = playerDeckControlBg,
                                        iconTint = Color.White
                                    )

                                    RhythmPillProgressScrubber(
                                        currentPosMs = controller.currentPosMs,
                                        durationMs = controller.durationMs,
                                        onSeekTo = { controller.seekTo(it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Bottom Auxiliary Bar: Audio Output Pill + Queue Counter Pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (audioOutput.third) Color(0xFF233320) else Color(0xFF1E1B24))
                                        .border(
                                            1.dp,
                                            if (audioOutput.third) Color(0xFF8DE084).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                            RoundedCornerShape(50)
                                        )
                                        .clickable { activeModalView = "quality" }
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = when (audioOutput.first) {
                                            "bt" -> Icons.Rounded.Bluetooth
                                            "wired" -> Icons.Rounded.Headphones
                                            else -> Icons.Rounded.Speaker
                                        },
                                        contentDescription = null,
                                        tint = if (audioOutput.third) Color(0xFF8DE084) else Color(0xFFC9BEFF),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = audioOutput.second,
                                        color = Color.White.copy(alpha = 0.90f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                val qIdx = controller.queue.indexOfFirst { it.id == track.id }
                                Row(
                                    modifier = Modifier
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0xFF1E1B24))
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                                        .clickable { activeModalView = "queue" }
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(Icons.Rounded.PlaylistPlay, null, tint = Color(0xFFC9BEFF), modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Queue ${if (controller.queue.isNotEmpty()) "${qIdx + 1}/${controller.queue.size}" else "0/0"}",
                                        color = Color.White.copy(alpha = 0.90f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    // Keep lyrics inside the sheet with fixed Rhythm emerald-dark palette (no artwork color extraction).
                    androidx.compose.animation.AnimatedVisibility(
                        visible = activeModalView == "lyrics",
                        enter = fadeIn(tween(220)) + slideInVertically(tween(300)) { it / 18 },
                        exit = fadeOut(tween(160)) + slideOutVertically(tween(220)) { it / 20 },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        MusicLyricsOverlay(
                            controller = controller,
                            audioOutput = audioOutput,
                            onBackToPlayer = { activeModalView = "player" },
                            onOpenQuality = { activeModalView = "quality" },
                            onOpenQueue = { activeModalView = "queue" },
                            primaryButtonColor = Color(0xFF8DE084),
                            secondaryButtonColor = Color(0xFF282B28),
                            buttonContentColor = Color(0xFFECEEE9),
                            artworkBackgroundStart = Color(0xFF162019),
                            artworkBackgroundEnd = Color(0xFF101311),
                            artworkDominantColor = Color(0xFF8DE084)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RhythmPillProgressScrubber(
    currentPosMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasDuration = durationMs > 0L
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = if (hasDuration) {
        (currentPosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .pointerInput(safeDuration, hasDuration) {
                    if (hasDuration) {
                        detectTapGestures { offset ->
                            val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onSeekTo((ratio * safeDuration).toLong())
                        }
                    }
                }
                .pointerInput(safeDuration, hasDuration) {
                    if (hasDuration) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val ratio = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onSeekTo((ratio * safeDuration).toLong())
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val cy = size.height / 2f
                val trackH = 13.dp.toPx()
                val handleW = 4.5.dp.toPx()
                val handleH = 38.dp.toPx()
                val gap = 5.dp.toPx()
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                val thumbX = (w * fraction).coerceIn(handleW / 2f, w - handleW / 2f)

                val leftWidth = (thumbX - handleW / 2f - gap).coerceAtLeast(0f)
                if (leftWidth > 2f) {
                    drawRoundRect(
                        color = Color(0xFFD7CBFF),
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(leftWidth, trackH),
                        cornerRadius = radius
                    )
                }

                val rightStart = thumbX + handleW / 2f + gap
                val rightWidth = (w - rightStart).coerceAtLeast(0f)
                if (rightWidth > 2f) {
                    drawRoundRect(
                        color = Color(0xFF393642),
                        topLeft = Offset(rightStart, cy - trackH / 2f),
                        size = Size(rightWidth, trackH),
                        cornerRadius = radius
                    )
                    drawCircle(
                        color = Color(0xFF9E8CE2),
                        radius = 2.dp.toPx(),
                        center = Offset(w - 7.dp.toPx(), cy)
                    )
                }

                drawRoundRect(
                    color = Color(0xFFE0D5FF),
                    topLeft = Offset(thumbX - handleW / 2f, cy - handleH / 2f),
                    size = Size(handleW, handleH),
                    cornerRadius = CornerRadius(handleW / 2f, handleW / 2f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatAudioMs(currentPosMs), color = Color(0xFFA09BAE), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(formatAudioDuration(durationMs), color = Color(0xFFA09BAE), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun MusicLyricsOverlay(
    controller: MusicPlayerController,
    audioOutput: Triple<String, String, Boolean>,
    onBackToPlayer: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenQueue: () -> Unit,
    primaryButtonColor: Color,
    secondaryButtonColor: Color,
    buttonContentColor: Color,
    artworkBackgroundStart: Color,
    artworkBackgroundEnd: Color,
    artworkDominantColor: Color
) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current
    val lyricsData = controller.lyricsData
    val lyricsListState = rememberLazyListState()

    var rewTapCount by remember { mutableIntStateOf(0) }
    var fwdTapCount by remember { mutableIntStateOf(0) }
    var repeatTapCount by remember { mutableIntStateOf(0) }

    val rewAngle by animateFloatAsState(
        targetValue = rewTapCount * -60f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 360f),
        label = "lyricsRewSpin"
    )
    val fwdAngle by animateFloatAsState(
        targetValue = fwdTapCount * 60f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 360f),
        label = "lyricsFwdSpin"
    )
    val repeatAngle by animateFloatAsState(
        targetValue = repeatTapCount * 180f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 320f),
        label = "lyricsRepeatSpin"
    )
    val emeraldPlayRadius by animateDpAsState(
        targetValue = if (controller.isPlaying) 20.dp else 50.dp,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 380f),
        label = "emeraldPlayRadius"
    )

    val lines = lyricsData?.lines.orEmpty()
    val lyricPositionMs = controller.currentPosMs.coerceAtLeast(0L)
    val activeLineIdx = remember(lines, lyricPositionMs) {
        if (lines.isEmpty()) -1
        else lines.indexOfLast { lyricPositionMs + 150L >= it.timeMs }
    }

    LaunchedEffect(activeLineIdx) {
        if (activeLineIdx >= 0 && lines.isNotEmpty()) {
            runCatching {
                // Keep the current line in the visual center, like a karaoke/Metrolist lyrics view.
                lyricsListState.animateScrollToItem(
                    index = (activeLineIdx - 2).coerceAtLeast(0),
                    scrollOffset = 0
                )
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        artworkBackgroundStart.copy(alpha = 0.98f),
                        artworkBackgroundEnd.copy(alpha = 0.99f)
                    )
                )
            )
            .systemBarsPadding()
    ) {
        // Preserve the full-screen layout while tightening fixed controls on short displays.
        val compactLyricsLayout = maxHeight < 760.dp
        // Flower-Clipped Background Cover Silhouette + Radial Violet-Dark Vignette
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(track.coverUrl)).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(340.dp)
                    .graphicsLayer {
                        val s = 0.96f
                        scaleX = s
                        scaleY = s
                        alpha = 0.16f
                    }
                    .clip(ScallopCookieShape(10))
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                artworkDominantColor.copy(alpha = 0.24f),
                                artworkBackgroundStart.copy(alpha = 0.34f),
                                artworkBackgroundEnd.copy(alpha = 0.80f)
                            ),
                            radius = 900f
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = if (compactLyricsLayout) 2.dp else 8.dp)
        ) {
            // Top Bar matching MusicLyricsModal.tsx
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 40.dp else 44.dp)
                            .clip(CircleShape)
                            .background(secondaryButtonColor.copy(alpha = 0.46f))
                            .border(1.dp, primaryButtonColor.copy(alpha = 0.30f), CircleShape)
                            .clickable { onBackToPlayer() },
                        contentAlignment = Alignment.Center
                    ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Player", tint = buttonContentColor, modifier = Modifier.size(21.dp))
                    }
                        Text(
                            text = "Lyrics",
                            color = buttonContentColor,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 112.dp)) {
                        Text(
                            text = "NOW PLAYING",
                            color = buttonContentColor.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = track.album.ifBlank { track.title },
                            color = buttonContentColor.copy(alpha = 0.68f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 40.dp else 44.dp)
                            .clip(CircleShape)
                            .background(primaryButtonColor)
                            .border(1.dp, primaryButtonColor.copy(alpha = 0.56f), CircleShape)
                            .clickable {
                                onBackToPlayer()
                                onOpenQuality()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Info, "Audio Details", tint = buttonContentColor, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Metrolist-inspired, large left-aligned synchronized lyrics
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = if (compactLyricsLayout) 0.dp else 2.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                when {
                    controller.lyricsLoading -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = primaryButtonColor, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                            Text("Loading lyrics...", color = buttonContentColor.copy(alpha = 0.70f), fontSize = 12.5.sp)
                        }
                    }

                    lines.isNotEmpty() -> {
                        LazyColumn(
                            state = lyricsListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = if (compactLyricsLayout) 10.dp else 24.dp, horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(if (compactLyricsLayout) 14.dp else 20.dp)
                        ) {
                            itemsIndexed(lines, key = { idx, ln -> "${track.id}-${ln.timeMs}-$idx" }) { idx, line ->
                                val isActive = idx == activeLineIdx
                                val isNear = activeLineIdx >= 0 && kotlin.math.abs(idx - activeLineIdx) == 1
                                val lineAlpha by animateFloatAsState(
                                    targetValue = when {
                                        isActive -> 1f
                                        isNear -> 0.48f
                                        else -> 0.28f
                                    },
                                    animationSpec = tween(durationMillis = 360, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    label = "lyricAlpha"
                                )
                                val lineScale by animateFloatAsState(
                                    targetValue = if (isActive) 1.015f else 1f,
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 220f),
                                    label = "lyricScale"
                                )

                                val styledLine = line.text

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = lineScale
                                            scaleY = lineScale
                                            alpha = lineAlpha
                                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                        }
                                        .clickable { controller.seekTo(line.timeMs.coerceAtLeast(0L)) }
                                        .padding(vertical = if (isActive) 8.dp else 2.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (isActive && line.words.isNotEmpty()) {
                                        var wordFramePositionMs by remember(track.id, line.timeMs) {
                                            mutableLongStateOf(lyricPositionMs)
                                        }
                                        LaunchedEffect(
                                            track.id,
                                            isActive,
                                            controller.isPlaying,
                                            controller.isBuffering,
                                            lyricPositionMs,
                                            line.timeMs
                                        ) {
                                            if (controller.isPlaying && !controller.isBuffering) {
                                                val anchorPositionMs = lyricPositionMs
                                                val anchorFrameNanos = withFrameNanos { it }
                                                while (isActive && controller.isPlaying && !controller.isBuffering) {
                                                    withFrameNanos { frameNanos ->
                                                        wordFramePositionMs = anchorPositionMs +
                                                            ((frameNanos - anchorFrameNanos) / 1_000_000L)
                                                    }
                                                }
                                            } else {
                                                wordFramePositionMs = lyricPositionMs
                                            }
                                        }
                                        val karaokeText = remember(line.words, wordFramePositionMs, primaryButtonColor) {
                                            buildAnnotatedString {
                                                line.words.forEach { word ->
                                                    val duration = (word.endMs - word.startMs).coerceAtLeast(1L)
                                                    val progress = ((wordFramePositionMs - word.startMs).toFloat() / duration)
                                                        .coerceIn(0f, 1f)
                                                    // Smoothstep avoids a harsh linear colour jump at syllable boundaries.
                                                    val easedProgress = progress * progress * (3f - 2f * progress)
                                                    val baseAlpha = if (word.isBackground) 0.30f else 0.48f
                                                    val accentAlpha = if (word.isBackground) 0.72f else 1f
                                                    val base = artworkDominantColor.copy(alpha = baseAlpha)
                                                    val accent = primaryButtonColor.copy(alpha = accentAlpha)
                                                    val color = Color(
                                                        red = base.red + (accent.red - base.red) * easedProgress,
                                                        green = base.green + (accent.green - base.green) * easedProgress,
                                                        blue = base.blue + (accent.blue - base.blue) * easedProgress,
                                                        alpha = base.alpha + (accent.alpha - base.alpha) * easedProgress
                                                    )
                                                    withStyle(
                                                        SpanStyle(
                                                            color = color,
                                                            fontWeight = when {
                                                                word.isBackground -> FontWeight.Normal
                                                                progress > 0.02f -> FontWeight.Bold
                                                                else -> FontWeight.SemiBold
                                                            },
                                                            fontStyle = if (word.isBackground) FontStyle.Italic else FontStyle.Normal
                                                        )
                                                    ) {
                                                        append(word.text)
                                                    }
                                                }
                                            }
                                        }
                                        Text(
                                            text = karaokeText,
                                            fontFamily = FontFamily.Serif,
                                            fontSize = if (isActive) { if (compactLyricsLayout) 27.sp else 36.sp } else if (compactLyricsLayout) 22.sp else 29.sp,
                                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                                            lineHeight = if (isActive) { if (compactLyricsLayout) 33.sp else 42.sp } else if (compactLyricsLayout) 28.sp else 35.sp,
                                            textAlign = TextAlign.Start
                                        )
                                    } else {
                                        Text(
                                            text = styledLine,
                                            fontFamily = FontFamily.Serif,
                                            color = if (isActive) buttonContentColor else artworkDominantColor.copy(alpha = 0.48f),
                                            fontSize = if (isActive) { if (compactLyricsLayout) 28.sp else 38.sp } else if (compactLyricsLayout) 23.sp else 31.sp,
                                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                                            lineHeight = if (isActive) { if (compactLyricsLayout) 34.sp else 44.sp } else if (compactLyricsLayout) 29.sp else 38.sp,
                                            textAlign = TextAlign.Start
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.MusicNote, null, tint = primaryButtonColor.copy(alpha = 0.82f), modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = lyricsData?.plainLyrics ?: "Lyrics are not available for this track yet.",
                                color = buttonContentColor.copy(alpha = 0.82f),
                                fontSize = 16.5.sp,
                                lineHeight = 26.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Bottom Material Controls Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (compactLyricsLayout) 2.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactLyricsLayout) 6.dp else 11.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(highResolutionArtworkUrl(track.coverUrl)).crossfade(true).build(),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(if (compactLyricsLayout) 48.dp else 56.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, color = buttonContentColor, fontSize = 18.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = buttonContentColor.copy(alpha = 0.72f), fontSize = 14.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.Info, "Audio details", tint = buttonContentColor, modifier = Modifier.size(22.dp).clickable { onBackToPlayer(); onOpenQuality() })
                }

                ArtworkAccentProgressBar(
                    isPlaying = controller.isPlaying,
                    currentPosMs = controller.currentPosMs,
                    durationMs = controller.durationMs,
                    accentColor = primaryButtonColor,
                    onSeekTo = { controller.seekTo(it) }
                )

                // Rhythm Studio dark emerald playback dock
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(32.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF1D2C22).copy(alpha = 0.92f),
                                    Color(0xFF2C621D).copy(alpha = 0.65f)
                                )
                            )
                        )
                        .border(1.dp, primaryButtonColor.copy(alpha = 0.28f), RoundedCornerShape(32.dp))
                        .padding(if (compactLyricsLayout) 7.dp else 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val darkControlInk = Color(0xFF101810)
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 48.dp else 54.dp)
                            .clip(CircleShape)
                            .background(primaryButtonColor)
                            .clickable { controller.playPrevious() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = darkControlInk, modifier = Modifier.size(26.dp))
                    }

                    // 2. #282B28 -10s Rewind
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 44.dp else 48.dp)
                            .clip(CircleShape)
                            .background(secondaryButtonColor)
                            .clickable {
                                rewTapCount++
                                controller.skipBy(-10_000L)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10s",
                            tint = primaryButtonColor,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer { rotationZ = rewAngle }
                        )
                    }

                    // Center play/pause control
                    Box(
                        modifier = Modifier
                            .width(if (compactLyricsLayout) 72.dp else 84.dp)
                            .height(if (compactLyricsLayout) 48.dp else 54.dp)
                            .clip(RoundedCornerShape(emeraldPlayRadius))
                            .background(primaryButtonColor)
                            .clickable { controller.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = controller.isPlaying,
                            transitionSpec = {
                                (scaleIn(tween(190), initialScale = 0.78f) + fadeIn(tween(170))) togetherWith
                                    (scaleOut(tween(150), targetScale = 0.82f) + fadeOut(tween(130)))
                            },
                            label = "lyricsPlayPausePill"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = darkControlInk,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // 4. #282B28 +10s Forward
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 44.dp else 48.dp)
                            .clip(CircleShape)
                            .background(secondaryButtonColor)
                            .clickable {
                                fwdTapCount++
                                controller.skipBy(10_000L)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10s",
                            tint = primaryButtonColor,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer { rotationZ = fwdAngle }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 48.dp else 54.dp)
                            .clip(CircleShape)
                            .background(primaryButtonColor)
                            .clickable { controller.playNext() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SkipNext, "Next", tint = darkControlInk, modifier = Modifier.size(26.dp))
                    }
                }

                // Secondary Row: Shuffle | Close Lyrics | Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(if (compactLyricsLayout) 36.dp else 42.dp)
                            .clip(RoundedCornerShape(50))
                            .background(secondaryButtonColor.copy(alpha = if (controller.isShuffled) 0.76f else 0.56f))
                            .border(
                                1.dp,
                                if (controller.isShuffled) primaryButtonColor.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(50)
                            )
                            .clickable { controller.toggleShuffle() }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            null,
                            tint = if (controller.isShuffled) primaryButtonColor else buttonContentColor.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Shuffle",
                            color = if (controller.isShuffled) primaryButtonColor else buttonContentColor.copy(alpha = 0.82f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.width(if (compactLyricsLayout) 8.dp else 14.dp))

                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 44.dp else 48.dp)
                            .clip(CircleShape)
                            .background(buttonContentColor)
                            .clickable { onBackToPlayer() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Subtitles, "Close Lyrics", tint = Color(0xFF101810), modifier = Modifier.size(21.dp))
                    }

                    Spacer(modifier = Modifier.width(if (compactLyricsLayout) 8.dp else 14.dp))

                    val repActive = controller.repeatMode != "off"
                    Row(
                        modifier = Modifier
                            .height(if (compactLyricsLayout) 36.dp else 42.dp)
                            .clip(RoundedCornerShape(50))
                            .background(secondaryButtonColor.copy(alpha = 0.56f))
                            .border(
                                1.dp,
                                if (repActive) primaryButtonColor.copy(alpha = 0.68f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(50)
                            )
                            .clickable {
                                repeatTapCount++
                                controller.toggleRepeat()
                            }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = if (controller.repeatMode == "one") Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repActive) primaryButtonColor else buttonContentColor.copy(alpha = 0.82f),
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = repeatAngle }
                        )
                        Text(
                            text = if (controller.repeatMode == "one") "Repeat 1" else "Repeat",
                            color = if (repActive) primaryButtonColor else buttonContentColor.copy(alpha = 0.82f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Bottom 2 Action Pills: Audio Output & Queue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF1D2C22).copy(alpha = 0.88f))
                            .clickable {
                                onBackToPlayer()
                                onOpenQuality()
                            }
                            .padding(if (compactLyricsLayout) 6.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (compactLyricsLayout) 30.dp else 34.dp)
                                    .clip(CircleShape)
                                    .background(primaryButtonColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (audioOutput.first) {
                                        "bt" -> Icons.Rounded.Bluetooth
                                        "wired" -> Icons.Rounded.Headphones
                                        else -> Icons.Rounded.Speaker
                                    },
                                    contentDescription = null,
                                    tint = Color(0xFF101810),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = audioOutput.second,
                                    color = buttonContentColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (audioOutput.third) "Connected" else "${controller.audioQuality} kbps Master",
                                    color = buttonContentColor.copy(alpha = 0.64f),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = buttonContentColor.copy(alpha = 0.70f), modifier = Modifier.size(18.dp))
                    }

                    val qIdx = controller.queue.indexOfFirst { it.id == track.id }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF1D2C22).copy(alpha = 0.88f))
                            .clickable {
                                onBackToPlayer()
                                onOpenQueue()
                            }
                            .padding(if (compactLyricsLayout) 6.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (compactLyricsLayout) 30.dp else 34.dp)
                                    .clip(CircleShape)
                                    .background(primaryButtonColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlaylistPlay, null, tint = Color(0xFF101810), modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Queue", color = buttonContentColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(
                                    text = if (controller.queue.isNotEmpty()) "${qIdx + 1} of ${controller.queue.size}" else "Empty",
                                    color = buttonContentColor.copy(alpha = 0.64f),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = buttonContentColor.copy(alpha = 0.70f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtworkAccentProgressBar(
    isPlaying: Boolean,
    currentPosMs: Long,
    durationMs: Long,
    accentColor: Color,
    onSeekTo: (Long) -> Unit
) {
    val hasDuration = durationMs > 0L
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = if (hasDuration) {
        (currentPosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val phaseAnim = rememberInfiniteTransition(label = "wavySine")
    val wavePhase by phaseAnim.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase"
    )
    val ampFactor by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.34f,
        animationSpec = tween(260),
        label = "waveAmplitudeFactor"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(accentColor.copy(alpha = 0.20f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = formatAudioMs(currentPosMs),
                color = accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }

        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .pointerInput(safeDuration, hasDuration) {
                    if (hasDuration) {
                        detectTapGestures { offset ->
                            val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onSeekTo((ratio * safeDuration).toLong())
                        }
                    }
                }
                .pointerInput(safeDuration, hasDuration) {
                    if (hasDuration) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val ratio = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onSeekTo((ratio * safeDuration).toLong())
                        }
                    }
                }
        ) {
            val w = size.width
            val cy = size.height / 2f
            val thumbX = (w * fraction).coerceIn(0f, w)

            // Remaining inactive track (#3C403D)
            if (thumbX < w) {
                drawLine(
                    color = accentColor.copy(alpha = 0.28f),
                    start = Offset(thumbX, cy),
                    end = Offset(w, cy),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Active wavy sine path (#8DE084) clipped strictly to [0..thumbX]
            if (thumbX > 2f) {
                val periodPx = 24.dp.toPx()
                val ampPx = 4.5.dp.toPx() * ampFactor
                val activePhase = if (isPlaying) wavePhase else 0f
                val path = Path()
                var x = 0f
                val step = 3f
                while (x <= thumbX + step) {
                    val clampedX = x.coerceAtMost(thumbX)
                    val y = cy + sin((clampedX / periodPx) * (2f * PI).toFloat() - activePhase) * ampPx
                    if (x == 0f) path.moveTo(clampedX, y) else path.lineTo(clampedX, y)
                    x += step
                }
                clipRect(left = 0f, top = 0f, right = thumbX, bottom = size.height) {
                    drawPath(
                        path = path,
                        color = accentColor,
                        style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // Glowing #8DE084 Thumb dot
            drawCircle(
                color = accentColor.copy(alpha = 0.34f),
                radius = 10.dp.toPx(),
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = accentColor,
                radius = 7.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(accentColor.copy(alpha = 0.20f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = formatAudioDuration(durationMs),
                color = accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

private fun formatAudioDuration(ms: Long): String =
    if (ms <= 0L) "--:--" else formatAudioMs(ms)

private fun formatAudioMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "$m:${s.toString().padStart(2, '0')}"
}
