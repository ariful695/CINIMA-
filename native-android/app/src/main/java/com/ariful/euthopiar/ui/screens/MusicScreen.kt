package com.ariful.euthopiar.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.DownloadedMusicTrack
import com.ariful.euthopiar.data.FlixMusicDiscover
import com.ariful.euthopiar.data.MusicAlbum
import com.ariful.euthopiar.data.MusicAlbumDetails
import com.ariful.euthopiar.data.MusicArtist
import com.ariful.euthopiar.data.MusicArtistDetails
import com.ariful.euthopiar.data.MusicPlaylist
import com.ariful.euthopiar.data.MusicTrack
import com.ariful.euthopiar.data.SyncedLyricLine
import com.ariful.euthopiar.music.search.MusicSearchEngine
import com.ariful.euthopiar.music.search.TopSearchResult
import com.ariful.euthopiar.music.search.UnifiedSearchResults
import com.ariful.euthopiar.ui.components.EqualizerBars
import com.ariful.euthopiar.ui.components.EuthopiarMotionTokens
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.gpuStaggeredEntrance
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.MetrolistArtworkPalette
import com.ariful.euthopiar.ui.theme.formatShareSummary
import com.ariful.euthopiar.ui.theme.formatSleepTimerShort
import com.ariful.euthopiar.ui.theme.mixWith
import com.ariful.euthopiar.ui.theme.rememberMetrolistArtworkPalette
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val MetrolistPureBlack = Color(0xFF000000)
private val MetrolistElevatedSurface = Color(0xFF101014)
private val MetrolistSubText = Color(0xFFA2A2AE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    repository: AvoRepository,
    controller: MusicPlayerController,
    listState: LazyListState,
    likedTracks: List<MusicTrack>,
    downloadedTracks: List<DownloadedMusicTrack>,
    playlists: List<MusicPlaylist>,
    recentMusicSearches: List<String> = emptyList(),
    searchClickCounts: Map<String, Int> = emptyMap(),
    onAddRecentMusicSearch: (String) -> Unit = {},
    onClearRecentMusicSearches: () -> Unit = {},
    onRecordMusicSearchClick: (String) -> Unit = {},
    onToggleLike: (MusicTrack) -> Unit,
    onDownloadTrack: (MusicTrack) -> Unit,
    onRemoveDownload: (DownloadedMusicTrack) -> Unit,
    onPlayDownloaded: (DownloadedMusicTrack, List<MusicTrack>) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (String, MusicTrack) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenLyrics: () -> Unit = onOpenNowPlaying
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var musicSubView by remember { mutableStateOf("home") } // home | library | search | detail
    var libraryFilter by remember { mutableStateOf("all") } // all | playlists | songs | albums | artists
    var librarySongBucket by remember { mutableStateOf("liked") } // liked | downloads | top | history
    var librarySortMode by remember { mutableStateOf("recent") } // recent | title
    var libraryGridView by remember { mutableStateOf(false) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var trackToAddToPlaylist by remember { mutableStateOf<MusicTrack?>(null) }
    var songs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var serverRecent by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var albums by remember { mutableStateOf<List<MusicAlbum>>(emptyList()) }
    var artists by remember { mutableStateOf<List<MusicArtist>>(emptyList()) }
    var flixDiscover by remember { mutableStateOf(FlixMusicDiscover()) }
    var flixTab by remember { mutableStateOf("top") } // top | trending | audius | playlists
    var selectedMood by remember { mutableStateOf("All") }
    var moodTracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }

    val palette = rememberMetrolistArtworkPalette(controller.currentTrack?.coverUrl)

    // Material 3 Music Search states
    var searchQuery by remember { mutableStateOf("") }
    var searchCommitted by remember { mutableStateOf(false) }
    var searchFilter by remember { mutableStateOf("All") } // All | Tracks | Videos | Albums | Artists | Playlists
    var searchSuggestions by remember { mutableStateOf(AvoRepository.MusicSearchSuggestions()) }
    var searchSuggestionsLoading by remember { mutableStateOf(false) }
    var remoteSearchPayload by remember { mutableStateOf(AvoRepository.MusicSearchPayload()) }
    var searchLoading by remember { mutableStateOf(false) }

    // Rich Album / Artist / Playlist detail states
    var detailAlbumTarget by remember { mutableStateOf<MusicAlbum?>(null) }
    var detailArtistTarget by remember { mutableStateOf<MusicArtist?>(null) }
    var detailAlbumInfo by remember { mutableStateOf<MusicAlbumDetails?>(null) }
    var detailArtistInfo by remember { mutableStateOf<MusicArtistDetails?>(null) }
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

    fun openAlbumDetail(album: MusicAlbum) {
        detailArtistTarget = null
        detailArtistInfo = null
        detailPlaylistId = null
        detailAlbumTarget = album
        detailAlbumInfo = null
        detailTitle = album.title
        detailSubtitle = album.artist.ifBlank { "Album" }
        detailImageUrl = album.coverUrl
        detailQuery = ""
        detailTracks = emptyList()
        musicSubView = "detail"
    }

    fun openArtistDetail(artist: MusicArtist) {
        detailAlbumTarget = null
        detailAlbumInfo = null
        detailPlaylistId = null
        detailArtistTarget = artist
        detailArtistInfo = null
        detailTitle = artist.name
        detailSubtitle = "Artist"
        detailImageUrl = artist.imageUrl
        detailQuery = ""
        detailTracks = emptyList()
        musicSubView = "detail"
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
    }

    // Feed catalog into controller so Metrolist Made For You mix & play counts have rich fallback candidates
    LaunchedEffect(songs, flixDiscover, controller.recentTracks, likedTracks) {
        val pool = buildList {
            addAll(songs)
            addAll(serverRecent)
            addAll(flixDiscover.topTracks)
            addAll(flixDiscover.trendingTracks)
            addAll(flixDiscover.audiusTracks)
            addAll(likedTracks)
        }.distinctBy { it.id }
        if (pool.isNotEmpty()) {
            controller.ingestCatalogTracks(pool)
        }
    }

    LaunchedEffect(selectedMood) {
        if (selectedMood == "All") {
            moodTracks = emptyList()
        } else {
            val q = "$selectedMood music mix"
            moodTracks = runCatching { repository.searchMusic(q) }.getOrDefault(emptyList())
        }
    }

    // Stage 1 (typing): ONLY fetch lightweight YouTube Music suggestions — never fetch songs yet!
    LaunchedEffect(searchQuery, searchCommitted, musicSubView) {
        if (musicSubView != "search") return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.isBlank()) {
            searchSuggestions = AvoRepository.MusicSearchSuggestions()
            searchSuggestionsLoading = false
            remoteSearchPayload = AvoRepository.MusicSearchPayload()
            searchLoading = false
            return@LaunchedEffect
        }
        if (searchCommitted) {
            searchSuggestionsLoading = false
            return@LaunchedEffect
        }
        searchSuggestionsLoading = true
        delay(120L)
        val fetched = runCatching { repository.searchMusicSuggestions(q) }
            .getOrDefault(AvoRepository.MusicSearchSuggestions())
        if (!searchCommitted && searchQuery.trim() == q) {
            searchSuggestions = fetched
            searchSuggestionsLoading = false
        }
    }

    // Stage 2 (committed): ONLY fetch full catalog songs/videos/albums/artists after clicking a suggestion or pressing Search!
    LaunchedEffect(searchQuery, searchCommitted, musicSubView) {
        if (musicSubView != "search" || !searchCommitted) return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.isBlank()) return@LaunchedEffect
        searchLoading = true
        val fetched = runCatching { repository.searchMusicCatalog(q) }
            .getOrDefault(AvoRepository.MusicSearchPayload())
        if (searchCommitted && searchQuery.trim() == q) {
            remoteSearchPayload = fetched
            searchLoading = false
        }
    }

    LaunchedEffect(detailAlbumTarget, musicSubView) {
        val alb = detailAlbumTarget ?: return@LaunchedEffect
        if (musicSubView != "detail") return@LaunchedEffect
        detailLoading = true
        val info = runCatching { repository.getMusicAlbumDetails(alb) }.getOrNull()
        detailAlbumInfo = info
        if (info != null) {
            detailTitle = info.title.ifBlank { alb.title }
            val metaParts = listOfNotNull(
                info.artist.takeIf { it.isNotBlank() },
                info.albumType.takeIf { it.isNotBlank() },
                info.year.takeIf { it.isNotBlank() }
            )
            detailSubtitle = metaParts.joinToString(" · ")
            detailImageUrl = info.coverUrl.ifBlank { alb.coverUrl }
            detailTracks = info.tracks
        }
        detailLoading = false
    }

    LaunchedEffect(detailArtistTarget, musicSubView) {
        val art = detailArtistTarget ?: return@LaunchedEffect
        if (musicSubView != "detail") return@LaunchedEffect
        detailLoading = true
        val info = runCatching { repository.getMusicArtistDetails(art) }.getOrNull()
        detailArtistInfo = info
        if (info != null) {
            detailTitle = info.name.ifBlank { art.name }
            detailSubtitle = listOfNotNull(
                "Artist",
                info.monthlyListeners.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            detailImageUrl = info.imageUrl.ifBlank { art.imageUrl }
            detailTracks = info.popularTracks
        }
        detailLoading = false
    }

    LaunchedEffect(detailQuery, musicSubView) {
        if (musicSubView != "detail") return@LaunchedEffect
        val query = detailQuery.trim()
        if (query.isBlank() || detailAlbumTarget != null || detailArtistTarget != null || detailPlaylistId != null) return@LaunchedEffect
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

    val localCatalogTracks = remember(songs, serverRecent, controller.recentTracks, likedTracks, flixDiscover) {
        (controller.recentTracks + likedTracks + songs + serverRecent + flixDiscover.topTracks + flixDiscover.trendingTracks + flixDiscover.audiusTracks)
            .distinctBy { it.id }
    }
    val likedIds = remember(likedTracks) { likedTracks.map { it.id }.toSet() }
    val unifiedResults: UnifiedSearchResults = remember(
        searchQuery,
        searchCommitted,
        remoteSearchPayload,
        localCatalogTracks,
        albums,
        artists,
        playlists,
        searchClickCounts,
        likedIds,
        controller.excludedTasteIds
    ) {
        if (!searchCommitted || searchQuery.isBlank()) {
            UnifiedSearchResults()
        } else {
            MusicSearchEngine.rankUnified(
                query = searchQuery,
                remote = remoteSearchPayload,
                localTracks = localCatalogTracks,
                localAlbums = albums,
                localArtists = artists,
                localPlaylists = playlists + flixDiscover.playlists,
                playCounts = controller.getPlayCounts(),
                likedIds = likedIds,
                dislikedIds = controller.excludedTasteIds,
                searchClickCounts = searchClickCounts
            )
        }
    }

    val heroTracks = remember(songs, flixDiscover) {
        (songs.ifEmpty { flixDiscover.topTracks }).take(6)
    }

    val recentlyPlayedList = remember(controller.recentTracks, serverRecent, songs) {
        (controller.recentTracks + serverRecent + songs).distinctBy { it.id }.take(12)
    }

    AnimatedContent(
        targetState = musicSubView == "search",
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(220, easing = EuthopiarMotionTokens.EaseOutQuint)) +
                    slideInVertically(tween(280, easing = EuthopiarMotionTokens.EaseOutQuint)) { it / 16 } +
                    scaleIn(tween(280, easing = EuthopiarMotionTokens.EaseOutQuint), initialScale = 0.96f))
                    .togetherWith(
                        fadeOut(tween(150)) +
                            scaleOut(tween(200), targetScale = 0.98f)
                    )
            } else {
                (fadeIn(tween(200, easing = EuthopiarMotionTokens.EaseOutQuint)) +
                    scaleIn(tween(240, easing = EuthopiarMotionTokens.EaseOutQuint), initialScale = 0.98f))
                    .togetherWith(
                        fadeOut(tween(160)) +
                            slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 18 } +
                            scaleOut(tween(200), targetScale = 0.96f)
                    )
            }.using(SizeTransform(clip = false))
        },
        label = "musicSearchScreenTransition"
    ) { isSearchView ->
        if (isSearchView) {
            Material3MusicSearchScreen(
            query = searchQuery,
            committed = searchCommitted,
            activeFilter = searchFilter,
            isLoading = searchLoading,
            isSuggestionsLoading = searchSuggestionsLoading,
            suggestions = searchSuggestions,
            recentSearches = recentMusicSearches,
            recentTracks = recentlyPlayedList,
            recommendedFallback = (controller.madeForYouTracks + songs).distinctBy { it.id }.take(10),
            unifiedResults = unifiedResults,
            currentTrack = controller.currentTrack,
            isPlaying = controller.isPlaying,
            likedIds = likedIds,
            downloadedTracks = downloadedTracks,
            excludedTasteIds = controller.excludedTasteIds,
            onQueryChange = { next ->
                val changed = next != searchQuery
                searchQuery = next
                if (changed) {
                    searchCommitted = false
                    remoteSearchPayload = AvoRepository.MusicSearchPayload()
                    searchLoading = false
                    if (next.isBlank()) {
                        searchSuggestions = AvoRepository.MusicSearchSuggestions()
                        searchSuggestionsLoading = false
                    }
                }
            },
            onSubmitQuery = { q ->
                val clean = q.trim()
                if (clean.isNotBlank()) {
                    searchQuery = clean
                    searchFilter = "All"
                    remoteSearchPayload = AvoRepository.MusicSearchPayload()
                    searchLoading = true
                    searchCommitted = true
                    onAddRecentMusicSearch(clean)
                    keyboardController?.hide()
                }
            },
            onSelectFilter = { searchFilter = it },
            onBack = {
                keyboardController?.hide()
                musicSubView = "home"
            },
            onClearQuery = {
                searchQuery = ""
                searchCommitted = false
                searchFilter = "All"
                searchSuggestions = AvoRepository.MusicSearchSuggestions()
                searchSuggestionsLoading = false
                remoteSearchPayload = AvoRepository.MusicSearchPayload()
                searchLoading = false
            },
            onClearRecent = onClearRecentMusicSearches,
            onOpenCurrentLyrics = onOpenLyrics,
            onPlayTrack = { track, queueList ->
                onRecordMusicSearchClick("song:${track.id}")
                controller.playTrack(track, queueList)
            },
            onPlayNext = { track -> controller.playNextInQueue(track) },
            onAddToQueue = { track -> controller.addToQueue(track) },
            onStartRadio = { track -> controller.startSongRadio(track) },
            onToggleLike = onToggleLike,
            onDownload = { track ->
                downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track)
            },
            onAddToPlaylist = { track -> trackToAddToPlaylist = track },
            onToggleExclude = { track -> controller.toggleExcludeFromTaste(track.id) },
            onOpenAlbum = { album ->
                onRecordMusicSearchClick("album:${album.id}")
                openAlbumDetail(album)
            },
            onOpenArtist = { artist ->
                onRecordMusicSearchClick("artist:${artist.id}")
                openArtistDetail(artist)
            },
            onOpenPlaylist = { playlist ->
                onRecordMusicSearchClick("playlist:${playlist.id}")
                detailAlbumTarget = null
                detailArtistTarget = null
                detailTitle = playlist.title
                detailSubtitle = "${playlist.creator} · ${playlist.trackCount} tracks"
                detailImageUrl = playlist.coverUrl
                detailPlaylistId = playlist.id
                detailQuery = ""
                detailTracks = playlist.tracks
                musicSubView = "detail"
            }
        )
        } else {
        val detailPalette = rememberMetrolistArtworkPalette(detailImageUrl.ifBlank { controller.currentTrack?.coverUrl })
        val topPlayedTracks = remember(controller.recentTracks, songs, likedTracks, controller.getPlayCounts()) {
            val counts = controller.getPlayCounts()
            (controller.recentTracks + likedTracks + songs)
                .distinctBy { it.id }
                .sortedByDescending { counts[it.id] ?: 0 }
        }
        val quickPickTracks = remember(selectedMood, moodTracks, songs, flixDiscover, recentlyPlayedList) {
            when {
                selectedMood != "All" && moodTracks.isNotEmpty() -> moodTracks
                songs.isNotEmpty() -> songs
                flixDiscover.topTracks.isNotEmpty() -> flixDiscover.topTracks
                else -> recentlyPlayedList
            }.distinctBy { it.id }.take(16)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MetrolistPureBlack)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MetrolistPureBlack)
            ) {
                if (musicSubView != "detail") {
                    // Sleek Pure-Black Metrolist TopAppBar + Borderless Material 3 Nav Pills
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MetrolistPureBlack)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Borderless Material 3 Expressive Navigation Pills: Home | Search | Library
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                Triple("home", "Home", Icons.Rounded.Home),
                                Triple("search", "Search", Icons.Rounded.Search),
                                Triple("library", "Library", Icons.Rounded.LibraryMusic)
                            ).forEach { (id, label, icon) ->
                                val active = musicSubView == id
                                val navTap = rememberSpringTapModifier(
                                    onClick = {
                                        if (id == "search") {
                                            searchCommitted = false
                                        }
                                        musicSubView = id
                                    },
                                    scaleDown = 0.95f
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .then(navTap)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (active) palette.accentContainer else MetrolistElevatedSurface),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = if (active) palette.onAccentContent else MetrolistSubText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        color = if (active) palette.onAccentContent else Color(0xFFEAEAF0),
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MetrolistPureBlack)
                        .rubberPageOverscroll(),
                    contentPadding = PaddingValues(bottom = 195.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (musicSubView == "detail") {
                        item(key = "musicDetailHeader") {
                            val totalSec = remember(detailTracks) { detailTracks.sumOf { it.durationSec.coerceAtLeast(0) } }
                            val totalTimeLabel = if (totalSec > 0) {
                                val mins = totalSec / 60
                                if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "$mins min"
                            } else ""
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to detailPalette.gradientTop,
                                            0.58f to detailPalette.gradientMid,
                                            1f to MetrolistPureBlack
                                        )
                                    )
                                    .statusBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(detailPalette.tonalContainer)
                                            .clickable { musicSubView = "home" },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Back",
                                            tint = detailPalette.onTonalContent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Text(
                                        text = when {
                                            detailArtistTarget != null -> "Artist"
                                            detailAlbumTarget != null -> detailAlbumInfo?.albumType ?: detailAlbumTarget?.albumType ?: "Album"
                                            else -> "Playlist"
                                        },
                                        color = detailPalette.onTonalContent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.size(42.dp))
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(detailImageUrl).crossfade(false).build(),
                                        contentDescription = detailTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(188.dp)
                                            .clip(if (detailArtistTarget != null) CircleShape else RoundedCornerShape(16.dp))
                                            .background(MetrolistElevatedSurface)
                                    )
                                    Text(
                                        text = detailTitle,
                                        color = Color.White,
                                        fontSize = 24.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaSummary = listOfNotNull(
                                        detailSubtitle.takeIf { it.isNotBlank() },
                                        if (detailLoading) "Loading tracks..." else "${detailTracks.size} songs",
                                        totalTimeLabel.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    Text(
                                        text = metaSummary,
                                        color = detailPalette.miniPlayerSubText,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (detailTracks.isNotEmpty()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .height(44.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(detailPalette.accentContainer)
                                                    .clickable { controller.playTrack(detailTracks.first(), detailTracks) }
                                                    .padding(horizontal = 22.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, null, tint = detailPalette.onAccentContent, modifier = Modifier.size(20.dp))
                                                Text("Play", color = detailPalette.onAccentContent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .height(44.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(detailPalette.tonalContainer)
                                                    .clickable { controller.playShuffled(detailTracks) }
                                                    .padding(horizontal = 20.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Rounded.Shuffle, null, tint = detailPalette.onTonalContent, modifier = Modifier.size(18.dp))
                                                Text("Shuffle", color = detailPalette.onTonalContent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val artistDiscography = detailArtistInfo?.albums.orEmpty()
                        if (detailArtistTarget != null && artistDiscography.isNotEmpty()) {
                            item(key = "artistDiscographyRow") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Albums & Releases",
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(artistDiscography, key = { "art-alb-${it.id}" }) { alb ->
                                            Column(
                                                modifier = Modifier
                                                    .width(136.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { openAlbumDetail(alb) }
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(alb.coverUrl).crossfade(true).build(),
                                                    contentDescription = alb.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MetrolistElevatedSurface)
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(alb.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(listOfNotNull(alb.albumType.takeIf { it.isNotBlank() }, alb.year.takeIf { it.isNotBlank() }).joinToString(" · "), color = MetrolistSubText, fontSize = 11.5.sp, maxLines = 1)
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
                                    color = MetrolistSubText,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                                )
                            }
                        } else {
                            val hasMultiDiscs = detailAlbumTarget != null && detailTracks.map { it.discNumber }.distinct().size > 1
                            itemsIndexed(detailTracks, key = { idx, t -> "detail-${t.id}-$idx" }) { idx, track ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (hasMultiDiscs && (idx == 0 || detailTracks[idx - 1].discNumber != track.discNumber)) {
                                        Text(
                                            text = "Disc ${track.discNumber}",
                                            color = detailPalette.accentContainer,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                                        )
                                    }
                                    MusicTrackRow(
                                        track = track,
                                        isCurrent = controller.currentTrack?.id == track.id,
                                        isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                        isLiked = likedTracks.any { it.id == track.id },
                                        palette = detailPalette,
                                        onClick = { controller.playTrack(track, detailTracks) },
                                        onToggleLike = { onToggleLike(track) },
                                        isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                        onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                        onAddToPlaylist = { trackToAddToPlaylist = track },
                                        onPlayNext = { controller.playNextInQueue(track) },
                                        onAddToQueue = { controller.addToQueue(track) },
                                        onStartRadio = { controller.startSongRadio(track) },
                                        isExcludedFromTaste = track.id in controller.excludedTasteIds,
                                        onToggleExclude = { controller.toggleExcludeFromTaste(track.id) }
                                    )
                                }
                            }
                        }
                    } else if (musicSubView == "library") {
                        item(key = "libraryHeader") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Library",
                                        color = Color.White,
                                        fontSize = 26.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(MetrolistElevatedSurface)
                                                .clickable {
                                                    librarySortMode = if (librarySortMode == "recent") "title" else "recent"
                                                }
                                                .padding(horizontal = 13.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = if (librarySortMode == "recent") "Recent" else "A-Z",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(MetrolistElevatedSurface)
                                                .clickable { showCreatePlaylist = true },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Create playlist", tint = palette.accentContainer, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }

                                // Metrolist Library Filter Chips: All | Playlists | Songs | Albums | Artists
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(
                                        listOf(
                                            "all" to "All",
                                            "playlists" to "Playlists",
                                            "songs" to "Songs",
                                            "albums" to "Albums",
                                            "artists" to "Artists"
                                        )
                                    ) { (key, label) ->
                                        val selected = libraryFilter == key
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (selected) palette.accentContainer else MetrolistElevatedSurface)
                                                .clickable {
                                                    libraryFilter = key
                                                    selectedPlaylistId = null
                                                }
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (selected) palette.onAccentContent else Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                // 2x2 Metrolist Quick Smart Library Cards
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    MetrolistSmartCard(
                                        title = "Liked",
                                        subtitle = "${likedTracks.size} songs",
                                        icon = Icons.Rounded.Favorite,
                                        palette = palette,
                                        active = libraryFilter == "songs" && librarySongBucket == "liked",
                                        modifier = Modifier.weight(1f),
                                        onClick = { libraryFilter = "songs"; librarySongBucket = "liked"; selectedPlaylistId = null }
                                    )
                                    MetrolistSmartCard(
                                        title = "Downloaded",
                                        subtitle = "${downloadedTracks.size} offline",
                                        icon = Icons.Rounded.Download,
                                        palette = palette,
                                        active = libraryFilter == "songs" && librarySongBucket == "downloads",
                                        modifier = Modifier.weight(1f),
                                        onClick = { libraryFilter = "songs"; librarySongBucket = "downloads"; selectedPlaylistId = null }
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    MetrolistSmartCard(
                                        title = "Top Songs",
                                        subtitle = "${topPlayedTracks.size} tracks",
                                        icon = Icons.Rounded.GraphicEq,
                                        palette = palette,
                                        active = libraryFilter == "songs" && librarySongBucket == "top",
                                        modifier = Modifier.weight(1f),
                                        onClick = { libraryFilter = "songs"; librarySongBucket = "top"; selectedPlaylistId = null }
                                    )
                                    MetrolistSmartCard(
                                        title = "History",
                                        subtitle = "${recentlyPlayedList.size} played",
                                        icon = Icons.Rounded.History,
                                        palette = palette,
                                        active = libraryFilter == "songs" && librarySongBucket == "history",
                                        modifier = Modifier.weight(1f),
                                        onClick = { libraryFilter = "songs"; librarySongBucket = "history"; selectedPlaylistId = null }
                                    )
                                }
                            }
                        }

                        when (libraryFilter) {
                            "songs" -> {
                                val rawList = when (librarySongBucket) {
                                    "downloads" -> downloadedTracks.map { it.track }
                                    "top" -> topPlayedTracks
                                    "history" -> recentlyPlayedList
                                    else -> likedTracks
                                }
                                val sortedList = if (librarySortMode == "title") rawList.sortedBy { it.title.lowercase() } else rawList
                                item(key = "songBucketTabs") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(
                                            listOf("liked" to "Liked", "downloads" to "Downloaded", "top" to "Top Songs", "history" to "History")
                                        ) { (bucket, label) ->
                                            val sel = librarySongBucket == bucket
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(if (sel) palette.tonalContainer else Color.Transparent)
                                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                                                    .clickable { librarySongBucket = bucket }
                                                    .padding(horizontal = 13.dp, vertical = 6.dp)
                                            ) {
                                                Text(label, color = if (sel) palette.onTonalContent else MetrolistSubText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                                item(key = "songsSummary") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${sortedList.size} songs", color = MetrolistSubText, fontSize = 12.5.sp)
                                        if (sortedList.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(palette.accentContainer)
                                                    .clickable { controller.playTrack(sortedList.first(), sortedList) }
                                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, null, tint = palette.onAccentContent, modifier = Modifier.size(16.dp))
                                                Text("Play all", color = palette.onAccentContent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                                if (sortedList.isEmpty()) {
                                    item(key = "emptySongs") {
                                        Text("No songs saved in this section yet.", color = MetrolistSubText, fontSize = 13.5.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                                    }
                                } else {
                                    itemsIndexed(sortedList, key = { idx, t -> "lib-song-${librarySongBucket}-${t.id}-$idx" }) { _, track ->
                                        val dlMatch = downloadedTracks.firstOrNull { it.track.id == track.id }
                                        MusicTrackRow(
                                            track = track,
                                            isCurrent = controller.currentTrack?.id == track.id,
                                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                            isLiked = likedTracks.any { it.id == track.id },
                                            isDownloaded = dlMatch != null,
                                            palette = palette,
                                            onClick = {
                                                if (librarySongBucket == "downloads" && dlMatch != null) {
                                                    onPlayDownloaded(dlMatch, sortedList)
                                                } else {
                                                    controller.playTrack(track, sortedList)
                                                }
                                            },
                                            onToggleLike = { onToggleLike(track) },
                                            onDownload = { dlMatch?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                            onAddToPlaylist = { trackToAddToPlaylist = track },
                                            onPlayNext = { controller.playNextInQueue(track) },
                                            onAddToQueue = { controller.addToQueue(track) },
                                            onStartRadio = { controller.startSongRadio(track) }
                                        )
                                    }
                                }
                            }
                            "albums" -> {
                                val sortedAlbums = if (librarySortMode == "title") albums.sortedBy { it.title.lowercase() } else albums
                                val albumPairs = sortedAlbums.chunked(2)
                                items(albumPairs.size, key = { idx -> "lib-alb-pair-$idx" }) { idx ->
                                    val pair = albumPairs[idx]
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        pair.forEach { album ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { openAlbumDetail(album) }
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(album.coverUrl).crossfade(true).build(),
                                                    contentDescription = album.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(MetrolistElevatedSurface)
                                                )
                                                Spacer(modifier = Modifier.height(7.dp))
                                                Text(album.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(album.artist, color = MetrolistSubText, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                            "artists" -> {
                                val sortedArtists = if (librarySortMode == "title") artists.sortedBy { it.name.lowercase() } else artists
                                items(sortedArtists, key = { "lib-art-${it.id}" }) { artist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { openArtistDetail(artist) }
                                            .padding(vertical = 8.dp, horizontal = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                            contentDescription = artist.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(52.dp).clip(CircleShape).background(MetrolistElevatedSurface)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(artist.name, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("Artist", color = MetrolistSubText, fontSize = 12.sp)
                                        }
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MetrolistSubText)
                                    }
                                }
                            }
                            "playlists" -> {
                                val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
                                if (selectedPlaylist != null) {
                                    item(key = "playlistDetailHeader") {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable { selectedPlaylistId = null }.padding(end = 12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(selectedPlaylist.title, color = Color.White, fontSize = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                                                Text("${selectedPlaylist.tracks.size} songs", color = MetrolistSubText, fontSize = 12.sp)
                                            }
                                            if (selectedPlaylist.tracks.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(50))
                                                        .background(palette.accentContainer)
                                                        .clickable { controller.playTrack(selectedPlaylist.tracks.first(), selectedPlaylist.tracks) }
                                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Play", color = palette.onAccentContent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                    if (selectedPlaylist.tracks.isEmpty()) item(key = "emptyPlaylist") {
                                        Text("This playlist is empty. Add songs using the + option on any track.", color = MetrolistSubText, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                                    } else items(selectedPlaylist.tracks, key = { "playlist-${selectedPlaylist.id}-${it.id}" }) { track ->
                                        MusicTrackRow(
                                            track = track, isCurrent = controller.currentTrack?.id == track.id,
                                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                            isLiked = likedTracks.any { it.id == track.id }, isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                            palette = palette,
                                            onClick = { controller.playTrack(track, selectedPlaylist.tracks) }, onToggleLike = { onToggleLike(track) },
                                            onDownload = { onDownloadTrack(track) }, onAddToPlaylist = { trackToAddToPlaylist = track },
                                            onPlayNext = { controller.playNextInQueue(track) }, onAddToQueue = { controller.addToQueue(track) }, onStartRadio = { controller.startSongRadio(track) }
                                        )
                                    }
                                } else if (playlists.isEmpty()) {
                                    item(key = "emptyPlaylists") {
                                        Text("Create your first playlist using the + button above.", color = MetrolistSubText, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                                    }
                                } else {
                                    items(playlists, key = { "saved-playlist-${it.id}" }) { playlist ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { selectedPlaylistId = playlist.id }.padding(horizontal = 4.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AsyncImage(
                                                model = playlist.coverUrl.ifBlank { playlist.tracks.firstOrNull()?.coverUrl },
                                                contentDescription = playlist.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(MetrolistElevatedSurface)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(playlist.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${playlist.tracks.size} songs · Playlist", color = MetrolistSubText, fontSize = 12.sp)
                                            }
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = MetrolistSubText, modifier = Modifier.size(20.dp).clickable { onDeletePlaylist(playlist.id) })
                                        }
                                    }
                                }
                            }
                            else -> {
                                // "all" overview: Playlists + Recently Liked + Catalog Albums
                                if (playlists.isNotEmpty()) {
                                    item(key = "libAllPlaylistsTitle") {
                                        Text("Playlists", color = Color.White, fontSize = 19.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
                                    }
                                    items(playlists.take(4), key = { "lib-all-pl-${it.id}" }) { playlist ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { libraryFilter = "playlists"; selectedPlaylistId = playlist.id }.padding(horizontal = 4.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AsyncImage(
                                                model = playlist.coverUrl.ifBlank { playlist.tracks.firstOrNull()?.coverUrl },
                                                contentDescription = playlist.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(MetrolistElevatedSurface)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(playlist.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${playlist.tracks.size} songs", color = MetrolistSubText, fontSize = 12.sp)
                                            }
                                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MetrolistSubText)
                                        }
                                    }
                                }
                                if (likedTracks.isNotEmpty()) {
                                    item(key = "libAllLikedTitle") {
                                        Text("Saved Songs", color = Color.White, fontSize = 19.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                                    }
                                    items(likedTracks.take(8), key = { "lib-all-liked-${it.id}" }) { track ->
                                        MusicTrackRow(
                                            track = track, isCurrent = controller.currentTrack?.id == track.id,
                                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                            isLiked = true, isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                            palette = palette,
                                            onClick = { controller.playTrack(track, likedTracks) }, onToggleLike = { onToggleLike(track) },
                                            onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                            onAddToPlaylist = { trackToAddToPlaylist = track },
                                            onPlayNext = { controller.playNextInQueue(track) }, onAddToQueue = { controller.addToQueue(track) }, onStartRadio = { controller.startSongRadio(track) }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // METROLIST HOME SCREEN
                        // 1. Mood & Genre Filter Chips
                        item(key = "metrolistMoodChips") {
                            val moods = listOf("All", "Relax", "Energize", "Workout", "Focus", "Party", "Romance")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(moods) { mood ->
                                    val selected = selectedMood == mood
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) palette.accentContainer else MetrolistElevatedSurface)
                                            .clickable { selectedMood = mood }
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = mood,
                                            color = if (selected) palette.onAccentContent else Color(0xFFEBEBF0),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // 2. Speed Dial (Mixed frequent tracks, albums, and artists in compact 2-row horizontal grid)
                        val speedDialSongs = (recentlyPlayedList + likedTracks + songs).distinctBy { it.id }.take(6)
                        val speedDialAlbums = albums.take(4)
                        val speedDialArtists = artists.take(2)
                        val speedDialItems = buildList {
                            speedDialSongs.forEach { add("track" to it) }
                            speedDialAlbums.forEach { add("album" to it) }
                            speedDialArtists.forEach { add("artist" to it) }
                        }
                        if (speedDialItems.isNotEmpty()) {
                            item(key = "metrolistSpeedDial") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Speed dial",
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    val columns = speedDialItems.chunked(2)
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(columns.size, key = { "sd-col-$it" }) { colIdx ->
                                            val pair = columns[colIdx]
                                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                pair.forEach { (kind, itemObj) ->
                                                    when (kind) {
                                                        "track" -> {
                                                            val t = itemObj as MusicTrack
                                                            val isCur = controller.currentTrack?.id == t.id
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(116.dp)
                                                                    .clip(RoundedCornerShape(16.dp))
                                                                    .background(MetrolistElevatedSurface)
                                                                    .clickable { controller.playTrack(t, speedDialSongs) }
                                                            ) {
                                                                AsyncImage(
                                                                    model = ImageRequest.Builder(context).data(t.coverUrl).crossfade(true).build(),
                                                                    contentDescription = t.title,
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                                Box(
                                                                    modifier = Modifier
                                                                        .fillMaxSize()
                                                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
                                                                )
                                                                Text(
                                                                    text = t.title,
                                                                    color = if (isCur) palette.accentContainer else Color.White,
                                                                    fontSize = 11.5.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.align(Alignment.BottomStart).padding(9.dp)
                                                                )
                                                            }
                                                        }
                                                        "album" -> {
                                                            val alb = itemObj as MusicAlbum
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(116.dp)
                                                                    .clip(RoundedCornerShape(16.dp))
                                                                    .background(MetrolistElevatedSurface)
                                                                    .clickable { openAlbumDetail(alb) }
                                                            ) {
                                                                AsyncImage(
                                                                    model = ImageRequest.Builder(context).data(alb.coverUrl).crossfade(true).build(),
                                                                    contentDescription = alb.title,
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                                Box(
                                                                    modifier = Modifier
                                                                        .fillMaxSize()
                                                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))))
                                                                )
                                                                Text(
                                                                    text = alb.title,
                                                                    color = Color.White,
                                                                    fontSize = 11.5.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.align(Alignment.BottomStart).padding(9.dp)
                                                                )
                                                            }
                                                        }
                                                        else -> {
                                                            val art = itemObj as MusicArtist
                                                            Column(
                                                                modifier = Modifier
                                                                    .size(116.dp)
                                                                    .clip(RoundedCornerShape(16.dp))
                                                                    .background(MetrolistElevatedSurface)
                                                                    .clickable { openArtistDetail(art) }
                                                                    .padding(8.dp),
                                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                                verticalArrangement = Arrangement.Center
                                                            ) {
                                                                AsyncImage(
                                                                    model = ImageRequest.Builder(context).data(art.imageUrl).crossfade(true).build(),
                                                                    contentDescription = art.name,
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.size(66.dp).clip(CircleShape).background(MetrolistPureBlack)
                                                                )
                                                                Spacer(modifier = Modifier.height(6.dp))
                                                                Text(art.name, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Quick Picks (Swipeable 4-track columns + Play all)
                        if (quickPickTracks.isNotEmpty()) {
                            item(key = "metrolistQuickPicks") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (selectedMood == "All") "Quick picks" else "$selectedMood picks",
                                            color = Color.White,
                                            fontSize = 22.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(palette.tonalContainer)
                                                .clickable { controller.playTrack(quickPickTracks.first(), quickPickTracks) }
                                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                        ) {
                                            Text("Play all", color = palette.onTonalContent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    val pickColumns = quickPickTracks.chunked(4)
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(pickColumns.size, key = { "qp-col-$it" }) { colIdx ->
                                            val colTracks = pickColumns[colIdx]
                                            Column(
                                                modifier = Modifier.width(304.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                colTracks.forEach { track ->
                                                    val isCur = controller.currentTrack?.id == track.id
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(if (isCur) palette.tonalContainer.copy(alpha = 0.55f) else Color.Transparent)
                                                            .clickable { controller.playTrack(track, quickPickTracks) }
                                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        AsyncImage(
                                                            model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
                                                            contentDescription = track.title,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier
                                                                .size(48.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(MetrolistElevatedSurface)
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = track.title,
                                                                color = if (isCur) palette.accentContainer else Color.White,
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            val sub = listOfNotNull(
                                                                track.artist.takeIf { it.isNotBlank() },
                                                                track.durationFormatted.takeIf { it.isNotBlank() && it != "0:00" }
                                                            ).joinToString(" · ")
                                                            Text(sub, color = MetrolistSubText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                        if (isCur && controller.isPlaying) {
                                                            EqualizerBars(color = palette.accentContainer)
                                                        } else {
                                                            Icon(
                                                                imageVector = Icons.Rounded.PlayArrow,
                                                                contentDescription = null,
                                                                tint = MetrolistSubText,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (loading) {
                            items(4, key = { "home-shimmer-$it" }) {
                                ShimmerBox(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(64.dp))
                            }
                        }

                        // 4. Keep Listening
                        if (recentlyPlayedList.isNotEmpty()) {
                            item(key = "metrolistKeepListening") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Keep listening",
                                            color = Color.White,
                                            fontSize = 22.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(palette.accentContainer)
                                                .clickable { controller.playTrack(recentlyPlayedList.first(), recentlyPlayedList) }
                                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                        ) {
                                            Text("Play", color = palette.onAccentContent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(recentlyPlayedList, key = { "kl-${it.id}" }) { track ->
                                            val isCur = controller.currentTrack?.id == track.id
                                            Column(
                                                modifier = Modifier
                                                    .width(136.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { controller.playTrack(track, recentlyPlayedList) }
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
                                                    contentDescription = track.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MetrolistElevatedSurface)
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = track.title,
                                                    color = if (isCur) palette.accentContainer else Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(track.artist, color = MetrolistSubText, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 5. Forgotten Favorites / Made For You (Metrolist Automix)
                        val personalMix = controller.madeForYouTracks.ifEmpty { flixDiscover.topTracks }
                        if (personalMix.isNotEmpty()) {
                            item(key = "metrolistPersonalMix") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "Forgotten favorites",
                                                color = Color.White,
                                                fontSize = 22.sp,
                                                fontFamily = FontFamily.Serif,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Metrolist Automix & personal rotation",
                                                color = MetrolistSubText,
                                                fontSize = 12.sp
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(palette.tonalContainer)
                                                .clickable { controller.playShuffled(personalMix) }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Shuffle", color = palette.onTonalContent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(personalMix.take(12), key = { "mfy-${it.id}" }) { track ->
                                            Column(
                                                modifier = Modifier
                                                    .width(136.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { controller.playTrack(track, personalMix) }
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
                                                    contentDescription = track.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MetrolistElevatedSurface)
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(track.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(track.artist, color = MetrolistSubText, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 6. Recommended Albums (Metrolist Horizontal Carousel)
                        if (albums.isNotEmpty()) {
                            item(key = "featuredAlbumsCarousel") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Recommended albums",
                                            color = Color.White,
                                            fontSize = 22.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable {
                                                    musicSubView = "search"
                                                    searchFilter = "Albums"
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Explore", color = MetrolistSubText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MetrolistSubText, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(albums, key = { "home-alb-${it.id}" }) { album ->
                                            val albumTap = rememberSpringTapModifier(onClick = { openAlbumDetail(album) }, scaleDown = 0.96f)
                                            Column(
                                                modifier = Modifier
                                                    .width(146.dp)
                                                    .then(albumTap)
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(album.coverUrl).crossfade(true).build(),
                                                    contentDescription = album.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(MetrolistElevatedSurface)
                                                )
                                                Spacer(modifier = Modifier.height(7.dp))
                                                Text(album.title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    text = listOfNotNull(album.artist.takeIf { it.isNotBlank() }, album.year.takeIf { it.isNotBlank() }).joinToString(" · "),
                                                    color = MetrolistSubText,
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

                        // 7. Popular Artists (Circular Metrolist Portraits)
                        if (artists.isNotEmpty()) {
                            item(key = "artistsRow") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Popular artists",
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        items(artists, key = { it.id }) { artist ->
                                            val artistTap = rememberSpringTapModifier(onClick = { openArtistDetail(artist) }, scaleDown = 0.94f)
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.width(86.dp).then(artistTap)
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                                    contentDescription = artist.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(78.dp)
                                                        .clip(CircleShape)
                                                        .background(MetrolistElevatedSurface)
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = artist.name,
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 8. Flix-Music Charts & Playlists (Restyled Pure Black)
                        val hasFlix = flixDiscover.topTracks.isNotEmpty() ||
                            flixDiscover.trendingTracks.isNotEmpty() ||
                            flixDiscover.audiusTracks.isNotEmpty() ||
                            flixDiscover.playlists.isNotEmpty()
                        if (hasFlix) {
                            item(key = "flixMusicSection") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Charts & mixes",
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(
                                            listOf(
                                                "top" to "Global Top",
                                                "trending" to "Trending Mix",
                                                "featured" to "Featured Hits",
                                                "playlists" to "Playlists"
                                            )
                                        ) { (id, label) ->
                                            val active = flixTab == id
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(if (active) palette.accentContainer else MetrolistElevatedSurface)
                                                    .clickable { flixTab = id }
                                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                                            ) {
                                                Text(label, color = if (active) palette.onAccentContent else MetrolistSubText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    if (flixTab == "playlists") {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            items(flixDiscover.playlists, key = { "pl-${it.id}" }) { pl ->
                                                Column(
                                                    modifier = Modifier
                                                        .width(142.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            detailAlbumTarget = null
                                                            detailArtistTarget = null
                                                            detailTitle = pl.title
                                                            detailSubtitle = "${pl.creator} · ${pl.trackCount} tracks"
                                                            detailImageUrl = pl.coverUrl
                                                            detailPlaylistId = pl.id
                                                            detailQuery = ""
                                                            detailTracks = pl.tracks
                                                            musicSubView = "detail"
                                                        }
                                                ) {
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(context).data(pl.coverUrl).crossfade(true).build(),
                                                        contentDescription = pl.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(MetrolistElevatedSurface)
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(pl.title, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("${pl.trackCount} tracks · ${pl.creator}", color = MetrolistSubText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    } else {
                                        val flixTracks = when (flixTab) {
                                            "trending" -> flixDiscover.trendingTracks.ifEmpty { flixDiscover.topTracks }
                                            "featured" -> flixDiscover.topTracks.ifEmpty { flixDiscover.trendingTracks }
                                            else -> flixDiscover.topTracks
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            flixTracks.take(8).forEach { track ->
                                                MusicTrackRow(
                                                    track = track,
                                                    isCurrent = controller.currentTrack?.id == track.id,
                                                    isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                                    isLiked = likedTracks.any { it.id == track.id },
                                                    palette = palette,
                                                    onClick = { controller.playTrack(track, flixTracks) },
                                                    onToggleLike = { onToggleLike(track) },
                                                    isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                                    onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                                    onAddToPlaylist = { trackToAddToPlaylist = track },
                                                    onPlayNext = { controller.playNextInQueue(track) },
                                                    onAddToQueue = { controller.addToQueue(track) },
                                                    onStartRadio = { controller.startSongRadio(track) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 9. Top Tracks
                        if (songs.isNotEmpty()) {
                            item(key = "trendingSongsTitle") {
                                Text(
                                    text = "Top songs",
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                                )
                            }
                            items(songs, key = { it.id }) { track ->
                                MusicTrackRow(
                                    track = track,
                                    isCurrent = controller.currentTrack?.id == track.id,
                                    isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                    isLiked = likedTracks.any { it.id == track.id },
                                    palette = palette,
                                    onClick = { controller.playTrack(track, songs) },
                                    onToggleLike = { onToggleLike(track) },
                                    isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                    onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                    onAddToPlaylist = { trackToAddToPlaylist = track },
                                    onPlayNext = { controller.playNextInQueue(track) },
                                    onAddToQueue = { controller.addToQueue(track) },
                                    onStartRadio = { controller.startSongRadio(track) },
                                    isExcludedFromTaste = track.id in controller.excludedTasteIds,
                                    onToggleExclude = { controller.toggleExcludeFromTaste(track.id) }
                                )
                            }
                        }
                    }
                }
            }

            // Metrolist Floating Lyrics FAB when track is active
            if (controller.currentTrack != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = 148.dp)
                        .size(54.dp)
                        .shadow(14.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.tonalContainer)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                        .clickable { onOpenLyrics() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Lyrics",
                        tint = palette.onTonalContent,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
        }
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("Create playlist", color = Color.White, fontFamily = FontFamily.Serif) },
            text = {
                BasicTextField(
                    value = newPlaylistTitle,
                    onValueChange = { newPlaylistTitle = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(palette.accentContainer),
                    modifier = Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp)).padding(14.dp),
                    decorationBox = { inner -> if (newPlaylistTitle.isEmpty()) Text("Playlist name", color = MetrolistSubText); inner() }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreatePlaylist(newPlaylistTitle)
                    newPlaylistTitle = ""
                    showCreatePlaylist = false
                }, enabled = newPlaylistTitle.isNotBlank()) { Text("Create", color = palette.accentContainer) }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel", color = MetrolistSubText) } },
            containerColor = MetrolistElevatedSurface
        )
    }

    trackToAddToPlaylist?.let { track ->
        AlertDialog(
            onDismissRequest = { trackToAddToPlaylist = null },
            title = { Text("Add to playlist", color = Color.White, fontFamily = FontFamily.Serif) },
            text = {
                if (playlists.isEmpty()) Text("Create a playlist first from the Playlists tab.", color = MetrolistSubText)
                else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    playlists.forEach { playlist ->
                        TextButton(onClick = {
                            onAddTrackToPlaylist(playlist.id, track)
                            trackToAddToPlaylist = null
                        }) { Text(playlist.title, color = Color.White) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { trackToAddToPlaylist = null }) { Text("Close", color = palette.accentContainer) } },
            containerColor = MetrolistElevatedSurface
        )
    }

    // Metrolist Pure-Black Queue Modal Sheet
    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF0A0A0D),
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
                    Column {
                        Text("Up Next (${controller.queue.size})", color = Color.White, fontSize = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (controller.autoplayEnabled) "Metrolist Automix active" else "Autoplay off",
                            color = MetrolistSubText,
                            fontSize = 12.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(
                            checked = controller.autoplayEnabled,
                            onCheckedChange = { controller.toggleAutoplay() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onAccentContent,
                                checkedTrackColor = palette.accentContainer,
                                uncheckedThumbColor = MetrolistSubText,
                                uncheckedTrackColor = MetrolistElevatedSurface
                            )
                        )
                        Icon(
                            Icons.Rounded.Close,
                            "Close",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp).clickable { showQueueSheet = false }
                        )
                    }
                }
                val displayQueue = if (controller.upNextTracks.isNotEmpty()) controller.upNextTracks else controller.queue
                if (displayQueue.isEmpty()) {
                    Text("Your playback queue is empty.", color = MetrolistSubText, fontSize = 13.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(displayQueue, key = { "q-${it.id}" }) { t ->
                            val active = controller.currentTrack?.id == t.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) palette.tonalContainer.copy(alpha = 0.65f) else MetrolistElevatedSurface)
                                    .clickable { controller.playTrack(t, (listOfNotNull(controller.currentTrack) + displayQueue).distinctBy { it.id }) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(t.coverUrl).crossfade(true).build(),
                                    contentDescription = t.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(MetrolistPureBlack)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, color = if (active) palette.accentContainer else Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artist, color = MetrolistSubText, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (active && controller.isPlaying) {
                                    EqualizerBars(color = palette.accentContainer)
                                } else {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        "Move up",
                                        tint = palette.accentContainer,
                                        modifier = Modifier.size(18.dp).clickable { controller.moveUpcomingUp(t.id) }
                                    )
                                    Icon(
                                        Icons.Rounded.Radio,
                                        "Song radio",
                                        tint = MetrolistSubText,
                                        modifier = Modifier.size(18.dp).clickable { controller.startSongRadio(t) }
                                    )
                                    Icon(
                                        Icons.Rounded.Close,
                                        "Remove",
                                        tint = MetrolistSubText,
                                        modifier = Modifier.size(18.dp).clickable { controller.removeFromQueue(t.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // Metrolist Pure-Black Audio Quality Sheet
    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF0A0A0D),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Audio Quality", color = Color.White, fontSize = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                Text("Select preferred streaming bitrate tier", color = MetrolistSubText, fontSize = 12.5.sp)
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
                            .background(if (active) palette.tonalContainer else MetrolistElevatedSurface)
                            .border(1.dp, if (active) palette.accentContainer else Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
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
                            Text(desc, color = MetrolistSubText, fontSize = 12.sp)
                        }
                        if (active) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = palette.accentContainer)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetrolistSmartCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    palette: MetrolistArtworkPalette,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) palette.tonalContainer else MetrolistElevatedSurface)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (active) palette.accentContainer else palette.tonalContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (active) palette.onAccentContent else palette.accentContainer,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = MetrolistSubText,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    palette: MetrolistArtworkPalette = MetrolistArtworkPalette(),
    isDownloaded: Boolean = false,
    onDownload: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    isExcludedFromTaste: Boolean = false,
    onToggleExclude: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.97f)
    val metaText = remember(track.artist, track.durationFormatted, track.isVideo) {
        buildList {
            if (track.isVideo) add("Video")
            if (track.artist.isNotBlank()) add(track.artist)
            if (track.durationFormatted.isNotBlank() && track.durationFormatted != "0:00") {
                add(track.durationFormatted)
            }
        }.joinToString(" · ")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .then(tapMod)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) palette.tonalContainer.copy(alpha = 0.62f) else Color.Transparent)
            .border(
                1.dp,
                if (isCurrent) palette.accentContainer.copy(alpha = 0.5f) else Color.Transparent,
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MetrolistElevatedSurface)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = track.title,
                    color = if (isCurrent) palette.accentContainer else Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.explicit) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text("E", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(
                text = metaText,
                color = MetrolistSubText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isPlaying) {
            EqualizerBars(color = palette.accentContainer)
        }
        Icon(
            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Like",
            tint = if (isLiked) Color(0xFFF43F5E) else MetrolistSubText,
            modifier = Modifier
                .size(21.dp)
                .clickable { onToggleLike() }
        )
        if (onPlayNext != null || onAddToQueue != null || onStartRadio != null || onDownload != null || onAddToPlaylist != null) {
            Box {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = MetrolistSubText,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable { showMenu = true }
                )
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(MetrolistElevatedSurface)
                ) {
                    onAddToQueue?.let { fn ->
                        DropdownMenuItem(
                            text = { Text("Add to Queue", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = palette.accentContainer) },
                            onClick = { showMenu = false; fn() }
                        )
                    }
                    onStartRadio?.let { fn ->
                        DropdownMenuItem(
                            text = { Text("Start Song Radio", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = palette.accentContainer) },
                            onClick = { showMenu = false; fn() }
                        )
                    }
                    onAddToPlaylist?.let { fn ->
                        DropdownMenuItem(
                            text = { Text("Add to Playlist", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Add, null, tint = Color.White) },
                            onClick = { showMenu = false; fn() }
                        )
                    }
                    onDownload?.let { fn ->
                        DropdownMenuItem(
                            text = { Text(if (isDownloaded) "Remove Download" else "Download Audio", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Download, null, tint = if (isDownloaded) Color(0xFF8DE0B2) else Color.White) },
                            onClick = { showMenu = false; fn() }
                        )
                    }
                    onToggleExclude?.let { fn ->
                        DropdownMenuItem(
                            text = { Text(if (isExcludedFromTaste) "Include in Taste" else "Exclude from Taste", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null, tint = MetrolistSubText) },
                            onClick = { showMenu = false; fn() }
                        )
                    }
                }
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
    val scope = rememberCoroutineScope()
    val palette = rememberMetrolistArtworkPalette(track.coverUrl)

    val targetProgress = if (controller.durationMs > 0L) {
        (controller.currentPosMs.toFloat() / controller.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val isTrackPlaying = controller.isPlaying

    var wavePhase by remember { mutableFloatStateOf(0f) }
    var displayProgress by remember(track.id) { mutableFloatStateOf(targetProgress) }
    var waveAmpFactor by remember { mutableFloatStateOf(if (isTrackPlaying) 1f else 0f) }

    LaunchedEffect(track.id, isTrackPlaying) {
        var lastNs = 0L
        while (isTrackPlaying || waveAmpFactor > 0.01f || abs(targetProgress - displayProgress) > 0.002f) {
            withFrameNanos { frameNs ->
                if (lastNs == 0L) lastNs = frameNs
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = frameNs

                val targetAmp = if (isTrackPlaying) 1f else 0f
                val ampStep = (dt * 8.5f).coerceIn(0f, 1f)
                waveAmpFactor += (targetAmp - waveAmpFactor) * ampStep

                val diff = targetProgress - displayProgress
                displayProgress = if (abs(diff) > 0.22f) {
                    targetProgress
                } else {
                    displayProgress + diff * (dt * 10f).coerceIn(0f, 1f)
                }

                if (isTrackPlaying || waveAmpFactor > 0.02f) {
                    wavePhase = (wavePhase + dt * 3.4f) % (2f * PI.toFloat())
                }
            }
        }
    }

    // Keep displayProgress synced smoothly even when paused & user scrubs
    LaunchedEffect(targetProgress, isTrackPlaying) {
        if (!isTrackPlaying) {
            displayProgress = targetProgress
        }
    }

    val wavyPath = remember { Path() }

    val playBtnCorner by animateDpAsState(
        targetValue = if (controller.isPlaying) 14.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 360f),
        label = "miniPlayRadius"
    )
    val swipeOffsetX = remember(track.id) { Animatable(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
            .shadow(16.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black, spotColor = palette.seedColor.copy(alpha = 0.25f))
            .clip(RoundedCornerShape(28.dp))
            .background(palette.miniPlayerContainer)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(28.dp))
            .pointerInput(track.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            val next = (swipeOffsetX.value + dragAmount * 0.68f).coerceIn(-160f, 160f)
                            swipeOffsetX.snapTo(next)
                        }
                    },
                    onDragEnd = {
                        val delta = swipeOffsetX.value
                        if (delta < -72f) {
                            controller.playNext()
                        } else if (delta > 72f) {
                            controller.playPrevious()
                        }
                        scope.launch {
                            swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            swipeOffsetX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                        }
                    }
                )
            }
            .clickable { onOpenSheet() }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(com.ariful.euthopiar.data.ArtworkUrlUtils.upgradeYtmArtworkUrl(track.coverUrl)).crossfade(true).build(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.gradientMid)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = track.title,
                        color = palette.miniPlayerText,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        text = track.artist.ifBlank { "Music" },
                        color = palette.miniPlayerSubText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Metrolist Prev | Accent Play/Pause | Next cluster
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.tonalContainer.copy(alpha = 0.85f))
                            .clickable { controller.playPrevious() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = palette.onTonalContent,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(playBtnCorner))
                            .background(palette.accentContainer)
                            .clickable { controller.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (controller.isBuffering) {
                            Material3ExpressiveLoader(
                                size = 20.dp,
                                color = palette.onAccentContent
                            )
                        } else {
                            Icon(
                                imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = palette.onAccentContent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.tonalContainer.copy(alpha = 0.85f))
                            .clickable { controller.playNext() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = palette.onTonalContent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Material 3 LinearProgressIndicator docked directly at bottom edge
            LinearProgressIndicator(
                progress = { displayProgress.coerceIn(0f, 1f) },
                color = palette.accentContainer,
                trackColor = palette.inactiveTrack.copy(alpha = 0.35f),
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
            )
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
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val palette = rememberMetrolistArtworkPalette(track.coverUrl)

    val liked = likedTracks.any { it.id == track.id }
    var activeModalView by remember(initialView) { mutableStateOf(initialView) } // player | lyrics | queue | quality
    var playerMediaTab by remember { mutableStateOf("audio") } // audio | video
    var isLyricsExpanded by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showLyricsMenu by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var trackNavDir by remember { mutableIntStateOf(1) }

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

    // Subtle Metrolist ambient gradient shift while playing
    val ambientTransition = rememberInfiniteTransition(label = "metrolistGradientShift")
    val gradientShift by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "gradientShift"
    )
    val dynamicGradientTop = if (controller.isPlaying) {
        palette.gradientTop.mixWith(palette.accentContainer, 0.08f * gradientShift)
    } else {
        palette.gradientTop
    }

    val artScale by animateFloatAsState(
        targetValue = if (controller.isPlaying) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 280f),
        label = "metrolistArtScale"
    )
    val heartScale by animateFloatAsState(
        targetValue = if (liked) 1.15f else 1f,
        animationSpec = spring(dampingRatio = 0.44f, stiffness = 440f),
        label = "metrolistHeartScale"
    )

    val lyricsData = controller.lyricsData
    val lyricsLines = lyricsData?.lines.orEmpty()
    val lyricsListState = rememberLazyListState()

    // Deferred lyric clock: NEVER read .longValue in MusicNowPlayingSheet root!
    // Only derivedStateOf(activeLineIdx) and active-word draw/graphicsLayer phases read it,
    // eliminating 99% of per-frame recompositions for locked 60/120fps animations.
    val lyricClockState = remember(track.id) {
        mutableLongStateOf((controller.currentPosMs + controller.lyricsSyncOffsetMs).coerceAtLeast(0L))
    }
    LaunchedEffect(track.id, controller.isPlaying, activeModalView, lyricsLines.size) {
        if (activeModalView == "lyrics" && lyricsLines.isNotEmpty() && controller.isPlaying) {
            while (true) {
                withFrameNanos {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val delta = (nowElapsed - controller.playbackSnapshotElapsedMs).coerceIn(0L, 2_500L)
                    val continuousPos = controller.playbackSnapshotPosMs + (delta * controller.playbackSpeed).toLong()
                    lyricClockState.longValue = (continuousPos + controller.lyricsSyncOffsetMs).coerceAtLeast(0L)
                }
            }
        } else {
            lyricClockState.longValue = (controller.currentPosMs + controller.lyricsSyncOffsetMs).coerceAtLeast(0L)
        }
    }

    LaunchedEffect(controller.currentPosMs, controller.lyricsSyncOffsetMs, controller.isPlaying) {
        if (!controller.isPlaying) {
            lyricClockState.longValue = (controller.currentPosMs + controller.lyricsSyncOffsetMs).coerceAtLeast(0L)
        }
    }

    val activeLineIdx by remember(lyricsLines) {
        derivedStateOf {
            if (lyricsLines.isEmpty()) -1
            else {
                val pos = lyricClockState.longValue + 120L
                lyricsLines.indexOfLast { pos >= it.timeMs }
            }
        }
    }

    val showIntroDots by remember(lyricsLines) {
        derivedStateOf {
            val firstStart = lyricsLines.firstOrNull()?.timeMs ?: return@derivedStateOf false
            firstStart > 1_800L && lyricClockState.longValue < firstStart - 450L
        }
    }

    var manualLyricsHoldUntilMs by remember(track.id) { mutableLongStateOf(0L) }
    var isProgrammaticLyricScroll by remember { mutableStateOf(false) }

    LaunchedEffect(lyricsListState.isScrollInProgress) {
        if (lyricsListState.isScrollInProgress && !isProgrammaticLyricScroll) {
            manualLyricsHoldUntilMs = SystemClock.elapsedRealtime() + 3_500L
        }
    }

    LaunchedEffect(activeLineIdx, activeModalView, lyricsLines.size) {
        if (activeModalView == "lyrics" && activeLineIdx >= 0 && lyricsLines.isNotEmpty()) {
            val nowMs = SystemClock.elapsedRealtime()
            if (nowMs >= manualLyricsHoldUntilMs) {
                isProgrammaticLyricScroll = true
                try {
                    val viewportH = lyricsListState.layoutInfo.viewportSize.height
                    val itemH = lyricsListState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == activeLineIdx }?.size ?: 96
                    val centerOffset = if (viewportH > 0) {
                        ((viewportH * 0.38f) - (itemH / 2f)).roundToInt().coerceAtLeast(0)
                    } else {
                        0
                    }
                    lyricsListState.animateScrollToItem(
                        index = activeLineIdx,
                        scrollOffset = -centerOffset
                    )
                } catch (_: Exception) {
                } finally {
                    isProgrammaticLyricScroll = false
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.gradientBottom,
        contentColor = Color.White,
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.96f)
                .background(
                    Brush.verticalGradient(
                        0f to dynamicGradientTop,
                        0.50f to palette.gradientMid,
                        1f to palette.gradientBottom
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Bar: Collapse/Back Circle | Connected Audio/Video Switcher Pill | Cast Circle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.tonalContainer)
                            .clickable {
                                when {
                                    activeModalView == "queue" || activeModalView == "quality" -> activeModalView = "player"
                                    activeModalView == "lyrics" && isLyricsExpanded -> isLyricsExpanded = false
                                    else -> onDismiss()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (activeModalView == "queue" || activeModalView == "quality") {
                                Icons.AutoMirrored.Rounded.ArrowBack
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = "Minimize",
                            tint = palette.onTonalContent,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Metrolist Connected 2-Segment Audio | Video Switcher
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.pillSwitchTrack)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val audioSelected = playerMediaTab == "audio"
                        val videoSelected = playerMediaTab == "video"

                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 36.dp)
                                .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 8.dp, bottomEnd = 8.dp))
                                .background(if (audioSelected) palette.accentContainer else Color.Transparent)
                                .clickable {
                                    playerMediaTab = "audio"
                                    if (activeModalView == "queue" || activeModalView == "quality") activeModalView = "player"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = "Audio Mode",
                                tint = if (audioSelected) palette.onAccentContent else palette.onTonalContent.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 36.dp)
                                .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 20.dp, bottomEnd = 20.dp))
                                .background(if (videoSelected) palette.accentContainer else Color.Transparent)
                                .clickable {
                                    playerMediaTab = "video"
                                    if (activeModalView == "queue" || activeModalView == "quality") activeModalView = "player"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SmartDisplay,
                                contentDescription = "Visual Mode",
                                tint = if (videoSelected) palette.onAccentContent else palette.onTonalContent.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (activeModalView == "quality") palette.accentContainer else palette.tonalContainer)
                            .clickable {
                                activeModalView = if (activeModalView == "quality") "player" else "quality"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cast,
                            contentDescription = "Audio Output",
                            tint = if (activeModalView == "quality") palette.onAccentContent else palette.onTonalContent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Main Content Area (Animated switch between Player | Inline Lyrics | Queue | Quality)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AnimatedContent(
                        targetState = activeModalView,
                        transitionSpec = {
                            (fadeIn(tween(240)) + scaleIn(tween(260), initialScale = 0.96f)) togetherWith
                                (fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f))
                        },
                        label = "metrolistViewSwitch"
                    ) { viewMode ->
                        when (viewMode) {
                            "queue" -> {
                                val modalQueue = if (controller.upNextTracks.isNotEmpty()) {
                                    (listOf(track) + controller.upNextTracks).distinctBy { it.id }
                                } else {
                                    controller.queue
                                }
                                val queueIdx = controller.queue.indexOfFirst { it.id == track.id }
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(palette.tonalContainer.copy(alpha = 0.65f))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "Up Next · ${if (controller.queue.isNotEmpty()) "${queueIdx + 1}/${controller.queue.size}" else "0/0"}",
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontFamily = FontFamily.Serif,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (controller.autoplayEnabled) "Metrolist Autoplay On" else "Autoplay Off",
                                                color = palette.miniPlayerSubText,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                        Switch(
                                            checked = controller.autoplayEnabled,
                                            onCheckedChange = { controller.toggleAutoplay() },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = palette.onAccentContent,
                                                checkedTrackColor = palette.accentContainer,
                                                uncheckedThumbColor = palette.miniPlayerSubText,
                                                uncheckedTrackColor = palette.inactiveTrack
                                            )
                                        )
                                    }

                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(bottom = 12.dp)
                                    ) {
                                        items(modalQueue, key = { "ml-q-${it.id}" }) { t ->
                                            val active = controller.currentTrack?.id == t.id
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(
                                                        if (active) palette.accentContainer.copy(alpha = 0.22f)
                                                        else palette.tonalContainer.copy(alpha = 0.52f)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (active) palette.accentContainer.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.05f),
                                                        RoundedCornerShape(16.dp)
                                                    )
                                                    .clickable { controller.playTrack(t, modalQueue) }
                                                    .padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(t.coverUrl).crossfade(true).build(),
                                                    contentDescription = t.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(palette.gradientMid)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = t.title,
                                                        color = if (active) palette.accentContainer else Color.White,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = t.artist,
                                                        color = palette.miniPlayerSubText,
                                                        fontSize = 11.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (active && controller.isPlaying) {
                                                    EqualizerBars(color = palette.accentContainer)
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Radio,
                                                        contentDescription = "Song Radio",
                                                        tint = palette.miniPlayerSubText,
                                                        modifier = Modifier
                                                            .size(18.dp)
                                                            .clickable { controller.startSongRadio(t) }
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Rounded.ArrowUpward,
                                                        contentDescription = "Move up",
                                                        tint = palette.accentContainer,
                                                        modifier = Modifier
                                                            .size(18.dp)
                                                            .clickable { controller.moveUpcomingUp(t.id) }
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Rounded.Delete,
                                                        contentDescription = "Remove",
                                                        tint = palette.miniPlayerSubText,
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

                            "quality" -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(22.dp))
                                            .background(palette.tonalContainer.copy(alpha = 0.72f))
                                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                                            .padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.accentContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = when (audioOutput.first) {
                                                        "bt" -> Icons.Rounded.Bluetooth
                                                        "wired" -> Icons.Rounded.Headphones
                                                        else -> Icons.Rounded.Speaker
                                                    },
                                                    contentDescription = null,
                                                    tint = palette.onAccentContent,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "Audio Output & Bitrate",
                                                    color = Color.White,
                                                    fontSize = 16.sp,
                                                    fontFamily = FontFamily.Serif,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = audioOutput.second,
                                                    color = palette.miniPlayerSubText,
                                                    fontSize = 12.5.sp
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf("LOW", "MED", "HIGH", "MAX").forEach { q ->
                                                val selected = controller.audioQuality == q
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(if (selected) palette.accentContainer else palette.inactiveTrack)
                                                        .clickable { controller.updateAudioQuality(q) }
                                                        .padding(vertical = 11.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = q,
                                                        color = if (selected) palette.onAccentContent else Color.White,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text("Metrolist Automix", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                                Text("Seamless endless queue after current list", color = palette.miniPlayerSubText, fontSize = 11.5.sp)
                                            }
                                            Switch(
                                                checked = controller.autoplayEnabled,
                                                onCheckedChange = { controller.toggleAutoplay() },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = palette.onAccentContent,
                                                    checkedTrackColor = palette.accentContainer
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            "lyrics" -> {
                                // Smooth 60/120fps Metrolist-style word-by-word lyrics (GPU draw-phase wipe, zero lag)
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        controller.lyricsLoading -> {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Material3ExpressiveLoader(
                                                    size = 32.dp,
                                                    color = palette.accentContainer
                                                )
                                                Text(
                                                    text = "Loading synced lyrics…",
                                                    color = palette.miniPlayerSubText,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }

                                        lyricsLines.isNotEmpty() -> {
                                            val activeWordAccent = remember(palette.accentContainer) {
                                                palette.accentContainer.mixWith(Color.White, 0.35f)
                                            }
                                            val glowColor = remember(palette.accentContainer) {
                                                palette.accentContainer.copy(alpha = 0.55f)
                                            }

                                            Column(modifier = Modifier.fillMaxSize()) {
                                                // Subtle provider badge row
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    val sourceLabel = buildString {
                                                        append(lyricsData?.provider?.takeIf { it.isNotBlank() } ?: "Synced")
                                                        if (lyricsData?.hasWordSync == true) append(" · Word Sync")
                                                    }
                                                    Text(
                                                        text = sourceLabel,
                                                        color = Color.White.copy(alpha = 0.50f),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "−0.2s",
                                                            color = Color.White.copy(alpha = 0.56f),
                                                            fontSize = 11.sp,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(Color.White.copy(alpha = 0.08f))
                                                                .clickable { controller.adjustLyricsSync(-200L) }
                                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                                        )
                                                        if (controller.lyricsSyncOffsetMs != 0L) {
                                                            Text(
                                                                text = "%+.1fs".format(controller.lyricsSyncOffsetMs / 1000f),
                                                                color = activeWordAccent,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .clickable { controller.resetLyricsSync() }
                                                                    .padding(horizontal = 4.dp, vertical = 3.dp)
                                                            )
                                                        }
                                                        Text(
                                                            text = "+0.2s",
                                                            color = Color.White.copy(alpha = 0.56f),
                                                            fontSize = 11.sp,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(Color.White.copy(alpha = 0.08f))
                                                                .clickable { controller.adjustLyricsSync(200L) }
                                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }

                                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                                    if (showIntroDots) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopCenter)
                                                                .padding(top = 18.dp)
                                                        ) {
                                                            MetrolistInterludeDots(
                                                                color = activeWordAccent,
                                                                isPlaying = controller.isPlaying
                                                            )
                                                        }
                                                    }

                                                    LazyColumn(
                                                        state = lyricsListState,
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentPadding = PaddingValues(top = 92.dp, bottom = 128.dp, start = 10.dp, end = 10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(26.dp)
                                                    ) {
                                                        itemsIndexed(lyricsLines, key = { idx, ln -> "${ln.timeMs}-$idx" }) { idx, line ->
                                                            val isActive = idx == activeLineIdx
                                                            val isPast = activeLineIdx >= 0 && idx < activeLineIdx
                                                            val dist = if (activeLineIdx >= 0) abs(idx - activeLineIdx) else 2
                                                            val lineAlpha by animateFloatAsState(
                                                                targetValue = when {
                                                                    isActive -> 1f
                                                                    dist == 1 -> if (isPast) 0.34f else 0.44f
                                                                    dist == 2 -> if (isPast) 0.22f else 0.28f
                                                                    else -> 0.16f
                                                                },
                                                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                                                label = "mlLyricAlpha"
                                                            )
                                                            val lineScale by animateFloatAsState(
                                                                targetValue = when {
                                                                    isActive -> if (line.isBackground) 0.96f else 1.04f
                                                                    dist == 1 -> 0.96f
                                                                    else -> 0.92f
                                                                },
                                                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
                                                                label = "mlLyricScale"
                                                            )

                                                            val nextLineTimeMs = remember(lyricsLines, idx, line) {
                                                                line.endTimeMs
                                                                    ?: lyricsLines.getOrNull(idx + 1)?.timeMs
                                                                    ?: (line.timeMs + 4_000L)
                                                            }
                                                            val timedWords = remember(line, nextLineTimeMs) {
                                                                buildTimedLyricTokens(line, nextLineTimeMs)
                                                            }

                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .graphicsLayer {
                                                                        scaleX = lineScale
                                                                        scaleY = lineScale
                                                                        alpha = lineAlpha
                                                                    }
                                                                    .clip(RoundedCornerShape(14.dp))
                                                                    .clickable {
                                                                        manualLyricsHoldUntilMs = 0L
                                                                        controller.seekTo((line.timeMs - controller.lyricsSyncOffsetMs).coerceAtLeast(0L))
                                                                    }
                                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                if (isActive && timedWords.isNotEmpty()) {
                                                                    MetrolistActiveWordLine(
                                                                        tokens = timedWords,
                                                                        posProvider = { lyricClockState.longValue },
                                                                        highlightColor = activeWordAccent,
                                                                        glowColor = glowColor,
                                                                        isBackground = line.isBackground
                                                                    )
                                                                } else {
                                                                    Text(
                                                                        text = line.text,
                                                                        color = if (isPast) Color.White.copy(alpha = 0.88f) else Color.White,
                                                                        fontSize = if (line.isBackground) 18.sp else 23.sp,
                                                                        fontFamily = FontFamily.SansSerif,
                                                                        fontStyle = if (line.isBackground) FontStyle.Italic else FontStyle.Normal,
                                                                        fontWeight = if (line.isBackground) FontWeight.SemiBold else FontWeight.Bold,
                                                                        lineHeight = if (line.isBackground) 25.sp else 31.sp,
                                                                        textAlign = TextAlign.Center
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }

                                                    // Lightweight edge fade scrims (replaces laggy full-list Offscreen DstIn layer)
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(54.dp)
                                                            .align(Alignment.TopCenter)
                                                            .background(
                                                                Brush.verticalGradient(
                                                                    0f to dynamicGradientTop.mixWith(palette.gradientMid, 0.25f),
                                                                    1f to Color.Transparent
                                                                )
                                                            )
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(64.dp)
                                                            .align(Alignment.BottomCenter)
                                                            .background(
                                                                Brush.verticalGradient(
                                                                    0f to Color.Transparent,
                                                                    1f to palette.gradientMid.mixWith(palette.gradientBottom, 0.45f)
                                                                )
                                                            )
                                                    )
                                                }
                                            }
                                        }

                                        else -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .verticalScroll(rememberScrollState())
                                                    .padding(horizontal = 14.dp, vertical = 20.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lyrics,
                                                    contentDescription = null,
                                                    tint = palette.accentContainer.copy(alpha = 0.72f),
                                                    modifier = Modifier.size(38.dp)
                                                )
                                                Spacer(modifier = Modifier.height(12.dp))
                                                Text(
                                                    text = lyricsData?.plainLyrics ?: "Lyrics are not available for this track yet.",
                                                    color = Color.White.copy(alpha = 0.84f),
                                                    fontSize = 18.sp,
                                                    fontFamily = FontFamily.SansSerif,
                                                    fontWeight = FontWeight.Medium,
                                                    lineHeight = 27.sp,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                // Main Metrolist Player Artwork + Track Header + Connected Share/Like Split Pill
                                val artDragX = remember(track.id) { Animatable(0f) }
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState()),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp)
                                            .widthIn(max = 336.dp)
                                            .aspectRatio(1f)
                                            .graphicsLayer {
                                                translationX = artDragX.value
                                                rotationZ = artDragX.value / 32f
                                                scaleX = artScale
                                                scaleY = artScale
                                            }
                                            .pointerInput(track.id) {
                                                detectHorizontalDragGestures(
                                                    onHorizontalDrag = { change, dragAmount ->
                                                        change.consume()
                                                        scope.launch {
                                                            artDragX.snapTo((artDragX.value + dragAmount * 0.82f).coerceIn(-240f, 240f))
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        val dx = artDragX.value
                                                        if (dx < -105f) {
                                                            trackNavDir = 1
                                                            controller.playNext()
                                                        } else if (dx > 105f) {
                                                            trackNavDir = -1
                                                            controller.playPrevious()
                                                        }
                                                        scope.launch {
                                                            artDragX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 380f))
                                                        }
                                                    },
                                                    onDragCancel = {
                                                        scope.launch {
                                                            artDragX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 380f))
                                                        }
                                                    }
                                                )
                                            }
                                            .shadow(
                                                elevation = 24.dp,
                                                shape = RoundedCornerShape(16.dp),
                                                spotColor = palette.seedColor.copy(alpha = 0.35f)
                                            )
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(palette.gradientMid),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AnimatedContent(
                                            targetState = track,
                                            transitionSpec = {
                                                (slideInHorizontally(tween(300)) { it * trackNavDir / 3 } +
                                                    scaleIn(tween(300), initialScale = 0.94f) +
                                                    fadeIn(tween(240))) togetherWith
                                                    (slideOutHorizontally(tween(210)) { -it * trackNavDir / 3 } +
                                                        scaleOut(tween(210), targetScale = 0.94f) +
                                                        fadeOut(tween(180)))
                                            },
                                            label = "metrolistArtwork"
                                        ) { t ->
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(t.coverUrl)
                                                        .size(1024, 1024)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = t.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (playerMediaTab == "video") {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(Color.Black.copy(alpha = 0.56f))
                                                            .padding(20.dp)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.align(Alignment.Center),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                                        ) {
                                                            MusicBeatVisualizer(
                                                                controller = controller,
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(68.dp)
                                                            )
                                                            Text(
                                                                text = if (t.isVideo) "YouTube Video Audio" else "Live Audio Visualizer",
                                                                color = palette.accentContainer,
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(22.dp))

                                    // Serif Track Title + Artist Left | Connected Share & Heart Group Right
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AnimatedContent(
                                            targetState = track,
                                            transitionSpec = {
                                                (slideInHorizontally(tween(240)) { it * trackNavDir / 3 } + fadeIn(tween(200))) togetherWith
                                                    (slideOutHorizontally(tween(170)) { -it * trackNavDir / 3 } + fadeOut(tween(150)))
                                            },
                                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                                            label = "metrolistTitleSlide"
                                        ) { t ->
                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = t.title,
                                                    color = Color.White,
                                                    fontSize = 23.sp,
                                                    fontFamily = FontFamily.Serif,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    modifier = Modifier.basicMarquee()
                                                )
                                                Text(
                                                    text = t.artist.ifBlank { "Music" },
                                                    color = palette.miniPlayerSubText,
                                                    fontSize = 15.sp,
                                                    fontFamily = FontFamily.Serif,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 50.dp, height = 44.dp)
                                                    .clip(RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp, topEnd = 6.dp, bottomEnd = 6.dp))
                                                    .background(palette.tonalContainer)
                                                    .clickable {
                                                        val shareText = formatShareSummary(track.title, track.artist, track.id)
                                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_SUBJECT, track.title)
                                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                                        }
                                                        runCatching {
                                                            context.startActivity(Intent.createChooser(sendIntent, "Share track"))
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Share,
                                                    contentDescription = "Share",
                                                    tint = palette.onTonalContent,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .size(width = 50.dp, height = 44.dp)
                                                    .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 22.dp, bottomEnd = 22.dp))
                                                    .background(if (liked) palette.accentContainer else palette.tonalContainer)
                                                    .clickable { onToggleLike(track) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                    contentDescription = "Favorite",
                                                    tint = if (liked) palette.onAccentContent else palette.onTonalContent,
                                                    modifier = Modifier
                                                        .size(21.dp)
                                                        .graphicsLayer {
                                                            scaleX = heartScale
                                                            scaleY = heartScale
                                                        }
                                                )
                                            }
                                        }
                                    }

                                    if (!controller.errorMessage.isNullOrBlank()) {
                                        Text(
                                            text = controller.errorMessage!!,
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(top = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact inline Lyrics Track Header directly above Scrubber (matches Screenshot 23-04-21-913)
                if (activeModalView == "lyrics") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.tonalContainer)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee()
                            )
                            Text(
                                text = track.artist.ifBlank { "Music" },
                                color = palette.miniPlayerSubText,
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Serif,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 40.dp)
                                    .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp))
                                    .background(palette.tonalContainer)
                                    .clickable { isLyricsExpanded = !isLyricsExpanded },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isLyricsExpanded) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                    contentDescription = "Expand Lyrics",
                                    tint = palette.onTonalContent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(width = 48.dp, height = 40.dp)
                                        .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp))
                                        .background(palette.tonalContainer)
                                        .clickable { showLyricsMenu = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = "Lyrics Options",
                                        tint = palette.onTonalContent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showLyricsMenu,
                                    onDismissRequest = { showLyricsMenu = false },
                                    modifier = Modifier.background(palette.tonalContainer)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Sync Earlier (-0.5s)", color = Color.White, fontSize = 13.sp) },
                                        onClick = {
                                            controller.adjustLyricsSync(-500L)
                                            showLyricsMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Reset Sync (${controller.lyricsSyncOffsetMs}ms)",
                                                color = palette.accentContainer,
                                                fontSize = 13.sp
                                            )
                                        },
                                        onClick = {
                                            controller.resetLyricsSync()
                                            showLyricsMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sync Later (+0.5s)", color = Color.White, fontSize = 13.sp) },
                                        onClick = {
                                            controller.adjustLyricsSync(500L)
                                            showLyricsMenu = false
                                        }
                                    )
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                    DropdownMenuItem(
                                        text = { Text("Copy Lyrics", color = Color.White, fontSize = 13.sp) },
                                        onClick = {
                                            val allLyrics = if (lyricsLines.isNotEmpty()) {
                                                lyricsLines.joinToString("\n") { it.text }
                                            } else {
                                                lyricsData?.plainLyrics.orEmpty()
                                            }
                                            if (allLyrics.isNotBlank()) {
                                                clipboardManager.setText(AnnotatedString(allLyrics))
                                                Toast.makeText(context, "Lyrics copied", Toast.LENGTH_SHORT).show()
                                            }
                                            showLyricsMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Controls Area (Scrubber + Morphing Prev/Pause/Next + Expressive 6-Icon Bar)
                if (activeModalView == "player" || activeModalView == "lyrics") {
                    Spacer(modifier = Modifier.height(12.dp))

                    MetrolistPillScrubber(
                        currentPosMs = controller.currentPosMs,
                        durationMs = controller.durationMs,
                        activeColor = palette.accentContainer,
                        trackColor = palette.inactiveTrack,
                        dotColor = palette.accentContainer.copy(alpha = 0.72f),
                        onSeekTo = { controller.seekTo(it) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatAudioMs(controller.currentPosMs),
                            color = palette.miniPlayerSubText,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = formatAudioMs(controller.durationMs, showPlaceholderWhenZero = true),
                            color = palette.miniPlayerSubText,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Expressive Dynamic-Weight Transport Row: Circle Prev | Morphing Pause/Play | Circle Next
                    val prevInteraction = remember { MutableInteractionSource() }
                    val playInteraction = remember { MutableInteractionSource() }
                    val nextInteraction = remember { MutableInteractionSource() }
                    val prevPressed by prevInteraction.collectIsPressedAsState()
                    val playPressed by playInteraction.collectIsPressedAsState()
                    val nextPressed by nextInteraction.collectIsPressedAsState()

                    val prevWeight by animateFloatAsState(
                        targetValue = if (prevPressed) 1.24f else 1f,
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                        label = "prevBtnWeight"
                    )
                    val playWeight by animateFloatAsState(
                        targetValue = if (playPressed) 2.20f else 1.88f,
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                        label = "playBtnWeight"
                    )
                    val nextWeight by animateFloatAsState(
                        targetValue = if (nextPressed) 1.24f else 1f,
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                        label = "nextBtnWeight"
                    )
                    val centerCorner by animateDpAsState(
                        targetValue = when {
                            playPressed -> 14.dp
                            controller.isPlaying -> 26.dp
                            else -> 44.dp
                        },
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = 360f),
                        label = "centerTransportCorner"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(prevWeight)
                                .height(68.dp)
                                .clip(RoundedCornerShape(34.dp))
                                .background(palette.tonalContainer)
                                .clickable(
                                    interactionSource = prevInteraction,
                                    indication = null
                                ) {
                                    trackNavDir = -1
                                    controller.playPrevious()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = palette.onTonalContent,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(playWeight)
                                .height(68.dp)
                                .clip(RoundedCornerShape(centerCorner))
                                .background(palette.accentContainer)
                                .clickable(
                                    interactionSource = playInteraction,
                                    indication = null
                                ) { controller.togglePlayPause() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (controller.isBuffering) {
                                Material3ExpressiveLoader(
                                    size = 24.dp,
                                    color = palette.onAccentContent
                                )
                            } else {
                                AnimatedContent(
                                    targetState = controller.isPlaying,
                                    transitionSpec = {
                                        (scaleIn(tween(180), initialScale = 0.75f) + fadeIn(tween(150))) togetherWith
                                            (scaleOut(tween(130), targetScale = 0.75f) + fadeOut(tween(120)))
                                    },
                                    label = "metrolistPlayMorph"
                                ) { playing ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (playing) "Pause" else "Play",
                                            tint = palette.onAccentContent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                        Text(
                                            text = if (playing) "Pause" else "Play",
                                            color = palette.onAccentContent,
                                            fontSize = 20.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(nextWeight)
                                .height(68.dp)
                                .clip(RoundedCornerShape(34.dp))
                                .background(palette.tonalContainer)
                                .clickable(
                                    interactionSource = nextInteraction,
                                    indication = null
                                ) {
                                    trackNavDir = 1
                                    controller.playNext()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = palette.onTonalContent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    // Expressive 6-Icon Bottom Action Bar (Queue | Sleep | Shuffle | Lyrics | Repeat | More)
                    if (!(activeModalView == "lyrics" && isLyricsExpanded)) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MetrolistMorphActionButton(
                                icon = Icons.Rounded.PlaylistPlay,
                                contentDescription = "Queue",
                                active = false,
                                palette = palette,
                                onClick = { activeModalView = "queue" }
                            )

                            MetrolistMorphActionButton(
                                icon = Icons.Rounded.Bedtime,
                                contentDescription = "Sleep Timer",
                                active = controller.isSleepTimerActive,
                                palette = palette,
                                onClick = { showSleepTimerDialog = true }
                            )

                            MetrolistMorphActionButton(
                                icon = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                active = controller.isShuffled,
                                palette = palette,
                                onClick = { controller.toggleShuffle() }
                            )

                            MetrolistMorphActionButton(
                                icon = Icons.Rounded.Lyrics,
                                contentDescription = "Lyrics",
                                active = activeModalView == "lyrics",
                                palette = palette,
                                onClick = {
                                    isLyricsExpanded = false
                                    activeModalView = if (activeModalView == "lyrics") "player" else "lyrics"
                                }
                            )

                            MetrolistMorphActionButton(
                                icon = if (controller.repeatMode == "one") Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                active = controller.repeatMode != "off",
                                palette = palette,
                                onClick = { controller.toggleRepeat() }
                            )

                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(palette.tonalContainer)
                                        .clickable { showMoreMenu = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "More Options",
                                        tint = palette.onTonalContent,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                    modifier = Modifier.background(palette.tonalContainer)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Autoplay: ${if (controller.autoplayEnabled) "On" else "Off"}", color = Color.White, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = palette.accentContainer) },
                                        onClick = {
                                            controller.toggleAutoplay()
                                            showMoreMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Start Song Radio", color = Color.White, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, tint = palette.accentContainer) },
                                        onClick = {
                                            controller.startSongRadio(track)
                                            showMoreMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            val timerText = when {
                                                controller.sleepAfterCurrentSong -> "Sleep Timer: End of track"
                                                controller.sleepTimerRemainingMs > 0L -> "Sleep Timer: ${formatSleepTimerShort(controller.sleepTimerRemainingMs)}"
                                                else -> "Sleep Timer: Off"
                                            }
                                            Text(timerText, color = Color.White, fontSize = 13.sp)
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.Bedtime, null, tint = palette.accentContainer) },
                                        onClick = {
                                            showMoreMenu = false
                                            showSleepTimerDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Audio Output & Bitrate", color = Color.White, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.Tune, null, tint = palette.accentContainer) },
                                        onClick = {
                                            showMoreMenu = false
                                            activeModalView = "quality"
                                        }
                                    )
                                    val excluded = track.id in controller.excludedTasteIds
                                    DropdownMenuItem(
                                        text = { Text(if (excluded) "Include in Taste Profile" else "Exclude from Taste Profile", color = Color.White, fontSize = 13.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null, tint = palette.miniPlayerSubText) },
                                        onClick = {
                                            controller.toggleExcludeFromTaste(track.id)
                                            showMoreMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            controller = controller,
            palette = palette,
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}

@Composable
private fun MetrolistMorphActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    palette: MetrolistArtworkPalette,
    onClick: () -> Unit
) {
    val cornerRadius by animateDpAsState(
        targetValue = if (active) 25.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
        label = "actionMorphCorner"
    )
    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (active) palette.accentContainer else palette.tonalContainer)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) palette.onAccentContent else palette.onTonalContent,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun SleepTimerDialog(
    controller: MusicPlayerController,
    palette: MetrolistArtworkPalette,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.tonalContainer,
        titleContentColor = Color.White,
        textContentColor = palette.onTonalContent,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Bedtime, null, tint = palette.accentContainer)
                Text(
                    text = "Sleep Timer",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (controller.isSleepTimerActive) {
                    Text(
                        text = if (controller.sleepAfterCurrentSong) {
                            "Playback will pause after this track ends."
                        } else {
                            "Remaining: ${formatSleepTimerShort(controller.sleepTimerRemainingMs)}"
                        },
                        color = palette.accentContainer,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Text(
                        text = "Automatically pause playback after a duration or at track end.",
                        color = palette.miniPlayerSubText,
                        fontSize = 12.5.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15, 30).forEach { mins ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.pillSwitchTrack)
                                .clickable {
                                    controller.startSleepTimer(mins)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${mins}m", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(45, 60).forEach { mins ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.pillSwitchTrack)
                                .clickable {
                                    controller.startSleepTimer(mins)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${mins}m", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.pillSwitchTrack)
                        .clickable {
                            controller.toggleSleepAfterCurrentSong()
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("End of current track", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = controller.sleepAfterCurrentSong,
                        onCheckedChange = {
                            controller.toggleSleepAfterCurrentSong()
                            onDismiss()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.onAccentContent,
                            checkedTrackColor = palette.accentContainer
                        )
                    )
                }
            }
        },
        confirmButton = {
            if (controller.isSleepTimerActive) {
                TextButton(
                    onClick = {
                        controller.cancelSleepTimer()
                        onDismiss()
                    }
                ) {
                    Text("Turn Off", color = palette.accentContainer, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.White)
            }
        }
    )
}

@Composable
private fun MetrolistPillScrubber(
    currentPosMs: Long,
    durationMs: Long,
    activeColor: Color,
    trackColor: Color,
    dotColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveFraction = if (durationMs > 0L) (currentPosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f) else 0f
    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    val displayFraction = draggingFraction ?: liveFraction

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0L) {
                        val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onSeekTo((ratio * safeDuration).toLong())
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        if (durationMs > 0L) {
                            val ratio = (start.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            draggingFraction = ratio
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (durationMs > 0L) {
                            val ratio = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            draggingFraction = ratio
                            onSeekTo((ratio * safeDuration).toLong())
                        }
                    },
                    onDragEnd = {
                        draggingFraction?.let { ratio ->
                            if (durationMs > 0L) onSeekTo((ratio * safeDuration).toLong())
                        }
                        draggingFraction = null
                    },
                    onDragCancel = {
                        draggingFraction = null
                    }
                )
            }
    ) {
        val trackHeight = 14.dp.toPx()
        val trackTop = (size.height - trackHeight) / 2f
        val trackCorner = 6.dp.toPx()
        val thumbW = 4.5.dp.toPx()
        val thumbH = size.height
        val thumbGap = 5.dp.toPx()
        val usableW = (size.width - thumbW).coerceAtLeast(1f)
        val thumbX = (usableW * displayFraction).coerceIn(0f, usableW)

        val activeRight = (thumbX - thumbGap).coerceAtLeast(0f)
        if (activeRight > 2f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(0f, trackTop),
                size = Size(activeRight, trackHeight),
                cornerRadius = CornerRadius(trackCorner, trackCorner)
            )
        }

        val inactiveLeft = (thumbX + thumbW + thumbGap).coerceAtMost(size.width)
        val inactiveWidth = (size.width - inactiveLeft).coerceAtLeast(0f)
        if (inactiveWidth > 2f) {
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(inactiveLeft, trackTop),
                size = Size(inactiveWidth, trackHeight),
                cornerRadius = CornerRadius(trackCorner, trackCorner)
            )
            if (inactiveWidth > 12.dp.toPx()) {
                drawCircle(
                    color = dotColor,
                    radius = 2.2.dp.toPx(),
                    center = Offset(size.width - 7.dp.toPx(), size.height / 2f)
                )
            }
        }

        drawRoundRect(
            color = activeColor,
            topLeft = Offset(thumbX, 0f),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
        )
    }
}

@Composable
private fun Material3MusicSearchScreen(
    query: String,
    committed: Boolean,
    activeFilter: String,
    isLoading: Boolean,
    isSuggestionsLoading: Boolean,
    suggestions: AvoRepository.MusicSearchSuggestions,
    recentSearches: List<String>,
    recentTracks: List<MusicTrack>,
    recommendedFallback: List<MusicTrack>,
    unifiedResults: UnifiedSearchResults,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloadedTracks: List<DownloadedMusicTrack>,
    excludedTasteIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSelectFilter: (String) -> Unit,
    onBack: () -> Unit,
    onClearQuery: () -> Unit,
    onClearRecent: () -> Unit,
    onOpenCurrentLyrics: () -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToQueue: (MusicTrack) -> Unit,
    onStartRadio: (MusicTrack) -> Unit,
    onToggleLike: (MusicTrack) -> Unit,
    onDownload: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit,
    onToggleExclude: (MusicTrack) -> Unit,
    onOpenAlbum: (MusicAlbum) -> Unit,
    onOpenArtist: (MusicArtist) -> Unit,
    onOpenPlaylist: (MusicPlaylist) -> Unit
) {
    val context = LocalContext.current
    val palette = rememberMetrolistArtworkPalette(currentTrack?.coverUrl)
    val bgSurface = Color.Black
    val barSurface = palette.tonalContainer.mixWith(Color(0xFF141418), 0.78f)
    val cardSurface = palette.tonalContainer.mixWith(Color(0xFF101014), 0.82f)
    val chipUnselectedBg = Color(0xFF141418)
    val textPrimary = Color(0xFFF4F3F8)
    val textSecondary = Color(0xFFA09DB2)
    val accentBg = palette.accentContainer
    val onAccentText = palette.onAccentContent
    val tonalBg = palette.tonalContainer
    val onTonalText = palette.onTonalContent
    val dividerColor = Color.White.copy(alpha = 0.08f)

    val filters = listOf("All", "Tracks", "Videos", "Albums", "Artists", "Playlists")
    val hasResults = unifiedResults.topResult != null ||
        unifiedResults.songs.isNotEmpty() ||
        unifiedResults.videos.isNotEmpty() ||
        unifiedResults.albums.isNotEmpty() ||
        unifiedResults.artists.isNotEmpty() ||
        unifiedResults.playlists.isNotEmpty()

    val focusRequester = remember { FocusRequester() }
    var isSearchFocused by remember { mutableStateOf(false) }
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(text = query, selection = TextRange(query.length)))
    }
    LaunchedEffect(query) {
        if (fieldValue.text != query) {
            fieldValue = TextFieldValue(text = query, selection = TextRange(query.length))
        }
    }
    LaunchedEffect(Unit) {
        if (!committed) {
            delay(80L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val isTypingFocused = isSearchFocused && !committed
    val barBorderColor by animateColorAsState(
        targetValue = if (isTypingFocused) accentBg.copy(alpha = 0.65f) else dividerColor,
        animationSpec = tween(220, easing = EuthopiarMotionTokens.EaseOutQuint),
        label = "searchBarBorderColor"
    )
    val barBorderWidth by animateDpAsState(
        targetValue = if (isTypingFocused) 1.5.dp else 1.dp,
        animationSpec = tween(200, easing = EuthopiarMotionTokens.EaseOutQuint),
        label = "searchBarBorderWidth"
    )
    val animatedBarSurface by animateColorAsState(
        targetValue = if (isTypingFocused) {
            palette.tonalContainer.mixWith(Color(0xFF1A1A22), 0.72f)
        } else {
            barSurface
        },
        animationSpec = tween(240, easing = EuthopiarMotionTokens.EaseOutQuint),
        label = "searchBarSurface"
    )
    val barScale by animateFloatAsState(
        targetValue = if (isTypingFocused) 1.012f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
        label = "searchBarScale"
    )
    val backIconTint by animateColorAsState(
        targetValue = if (isTypingFocused) accentBg else textPrimary,
        animationSpec = tween(200),
        label = "searchBackTint"
    )

    val searchStage = when {
        query.isBlank() -> "blank"
        !committed -> "suggestions"
        isLoading && !hasResults -> "loading"
        !hasResults -> "empty"
        else -> "results"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgSurface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Metrolist Dark Material You Pill Search Bar (animated focus lift, glow border, clear icon)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(52.dp)
                    .graphicsLayer {
                        scaleX = barScale
                        scaleY = barScale
                    }
                    .clip(RoundedCornerShape(50))
                    .background(animatedBarSurface)
                    .border(barBorderWidth, barBorderColor, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .then(rememberSpringTapModifier(onClick = onBack, scaleDown = 0.86f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = backIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                BasicTextField(
                    value = fieldValue,
                    onValueChange = { next ->
                        fieldValue = next
                        onQueryChange(next.text)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitQuery(fieldValue.text) }),
                    cursorBrush = SolidColor(accentBg),
                    textStyle = TextStyle(
                        color = textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = fieldValue.text.isEmpty(),
                                enter = fadeIn(tween(150)) + slideInHorizontally(tween(180)) { -12 },
                                exit = fadeOut(tween(100)) + slideOutHorizontally(tween(140)) { 12 }
                            ) {
                                Text(
                                    text = "Search songs, artists, albums...",
                                    color = textSecondary,
                                    fontSize = 15.5.sp
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { isSearchFocused = it.isFocused }
                )
                AnimatedVisibility(
                    visible = fieldValue.text.isNotEmpty(),
                    enter = fadeIn(tween(150)) + scaleIn(
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
                        initialScale = 0.45f
                    ),
                    exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.45f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .then(
                                rememberSpringTapModifier(
                                    onClick = {
                                        fieldValue = TextFieldValue("")
                                        onClearQuery()
                                        runCatching { focusRequester.requestFocus() }
                                    },
                                    scaleDown = 0.84f
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Show filter chips ONLY after user clicks a suggestion or submits search (smooth expand/collapse)
            AnimatedVisibility(
                visible = committed && query.isNotBlank(),
                enter = fadeIn(tween(220, easing = EuthopiarMotionTokens.EaseOutQuint)) +
                    expandVertically(
                        animationSpec = tween(260, easing = EuthopiarMotionTokens.EaseOutQuint),
                        expandFrom = Alignment.Top
                    ) +
                    slideInVertically(tween(240, easing = EuthopiarMotionTokens.EaseOutQuint)) { -it / 3 },
                exit = fadeOut(tween(150)) +
                    shrinkVertically(
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    ) +
                    slideOutVertically(tween(180)) { -it / 3 }
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(filters, key = { _, label -> label }) { chipIdx, label ->
                        val selected = activeFilter == label
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) accentBg else chipUnselectedBg,
                            animationSpec = tween(200, easing = EuthopiarMotionTokens.EaseOutQuint),
                            label = "chipBg-$label"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (selected) accentBg else dividerColor,
                            animationSpec = tween(200, easing = EuthopiarMotionTokens.EaseOutQuint),
                            label = "chipBorder-$label"
                        )
                        val chipBorderWidth by animateDpAsState(
                            targetValue = if (selected) 1.5.dp else 1.dp,
                            animationSpec = tween(180),
                            label = "chipBorderWidth-$label"
                        )
                        val chipTextColor by animateColorAsState(
                            targetValue = if (selected) onAccentText else textPrimary,
                            animationSpec = tween(180),
                            label = "chipText-$label"
                        )
                        Box(
                            modifier = Modifier
                                .gpuStaggeredEntrance(chipIdx, maxStagger = 6)
                                .clip(RoundedCornerShape(50))
                                .background(chipBg)
                                .border(
                                    width = chipBorderWidth,
                                    color = chipBorder,
                                    shape = RoundedCornerShape(50)
                                )
                                .then(
                                    rememberSpringTapModifier(
                                        onClick = { onSelectFilter(label) },
                                        scaleDown = 0.92f
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = label,
                                color = chipTextColor,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Smooth GPU-composited stage transitions: blank <-> suggestions <-> loading <-> empty <-> results
            AnimatedContent(
                targetState = searchStage,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val stageOrder = mapOf(
                        "blank" to 0,
                        "suggestions" to 1,
                        "loading" to 2,
                        "empty" to 3,
                        "results" to 4
                    )
                    val from = stageOrder[initialState] ?: 0
                    val to = stageOrder[targetState] ?: 0
                    val forward = to >= from
                    (fadeIn(tween(240, easing = EuthopiarMotionTokens.EaseOutQuint)) +
                        slideInVertically(tween(260, easing = EuthopiarMotionTokens.EaseOutQuint)) {
                            if (forward) it / 24 else -it / 24
                        } +
                        scaleIn(tween(240, easing = EuthopiarMotionTokens.EaseOutQuint), initialScale = 0.985f))
                        .togetherWith(
                            fadeOut(tween(150)) +
                                slideOutVertically(tween(190, easing = FastOutSlowInEasing)) {
                                    if (forward) -it / 30 else it / 30
                                }
                        )
                        .using(SizeTransform(clip = false))
                },
                label = "searchStageContent"
            ) { stage ->
                when (stage) {
                    "blank" -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 185.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                    if (recentTracks.isNotEmpty()) {
                        item(key = "m3FromRecentHeader") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "From recent searches",
                                    color = textPrimary,
                                    fontSize = 25.sp,
                                    lineHeight = 29.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium
                                )
                                if (recentSearches.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear recent",
                                        tint = textSecondary,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { onClearRecent() }
                                            .padding(4.dp)
                                    )
                                }
                            }
                        }
                        item(key = "m3FromRecentCarousel") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(recentTracks, key = { _, it -> "rec-track-${it.id}" }) { rIdx, track ->
                                    val isCurrent = currentTrack?.id == track.id
                                    Column(
                                        modifier = Modifier
                                            .width(132.dp)
                                            .gpuStaggeredEntrance(rIdx, maxStagger = 6)
                                            .clip(RoundedCornerShape(14.dp))
                                            .then(
                                                rememberSpringTapModifier(
                                                    onClick = { onPlayTrack(track, recentTracks) },
                                                    scaleDown = 0.95f
                                                )
                                            ),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(132.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(cardSurface)
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
                                                contentDescription = track.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            androidx.compose.animation.AnimatedVisibility(
                                                visible = isCurrent,
                                                modifier = Modifier.align(Alignment.BottomEnd),
                                                enter = fadeIn(tween(180)) + scaleIn(spring(0.65f, 450f), initialScale = 0.6f),
                                                exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.6f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(8.dp)
                                                        .clip(RoundedCornerShape(50))
                                                        .background(Color.Black.copy(alpha = 0.65f))
                                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                                ) {
                                                    EqualizerBars(color = accentBg)
                                                }
                                            }
                                        }
                                        Text(
                                            text = track.title,
                                            color = if (isCurrent) accentBg else textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = listOfNotNull(
                                            track.artist.takeIf { it.isNotBlank() },
                                            track.durationFormatted.takeIf { it.isNotBlank() && it != "0:00" }
                                                ?: track.subtitleMeta.takeIf { it.isNotBlank() }
                                        ).joinToString(" · ")
                                        if (meta.isNotBlank()) {
                                            Text(
                                                text = meta,
                                                color = textSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (recentSearches.isNotEmpty()) {
                        item(key = "m3RecentHeader") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                                    .gpuStaggeredEntrance(0),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent searches",
                                    color = textPrimary,
                                    fontSize = 24.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium
                                )
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .then(rememberSpringTapModifier(onClick = onClearRecent, scaleDown = 0.85f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search history",
                                        tint = textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        itemsIndexed(recentSearches, key = { _, it -> "rec-$it" }) { hIdx, recent ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .gpuStaggeredEntrance(hIdx + 1, maxStagger = 8)
                                    .then(
                                        rememberSpringTapModifier(
                                            onClick = { onSubmitQuery(recent) },
                                            scaleDown = 0.98f
                                        )
                                    )
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = recent,
                                    color = textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .then(
                                            rememberSpringTapModifier(
                                                onClick = {
                                                    onQueryChange(recent)
                                                    runCatching { focusRequester.requestFocus() }
                                                },
                                                scaleDown = 0.82f
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NorthWest,
                                        contentDescription = "Fill search",
                                        tint = textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (recommendedFallback.isNotEmpty()) {
                        item(key = "m3RecommendedEmptyHeader") {
                            Text(
                                text = "Recommended",
                                color = textPrimary,
                                fontSize = 22.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                                    .gpuStaggeredEntrance(0)
                            )
                        }
                        itemsIndexed(recommendedFallback, key = { _, it -> "rec-empty-${it.id}" }) { rIdx, track ->
                            M3RecommendedRow(
                                track = track,
                                highlightQuery = "",
                                isCurrent = currentTrack?.id == track.id,
                                cardBg = cardSurface,
                                thumbBg = barSurface,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                accentColor = accentBg,
                                modifier = Modifier.gpuStaggeredEntrance(rIdx + 1, maxStagger = 8),
                                onClick = { onPlayTrack(track, recommendedFallback) }
                            )
                        }
                    }
                    }

                    "suggestions" -> {
                        // Metrolist Typing Mode: show ONLY grouped Suggestions (no songs, no recommended, no filter chips)
                        val trimmedQ = query.trim()
                        val matchingHistory = recentSearches
                            .filter { it.contains(trimmedQ, ignoreCase = true) && !it.equals(trimmedQ, ignoreCase = true) }
                            .take(3)
                        val historySet = matchingHistory.map { it.lowercase() }.toSet()
                        val liveQueries = suggestions.queries
                            .filterNot { it.lowercase() in historySet || it.equals(trimmedQ, ignoreCase = true) }
                            .distinctBy { it.lowercase() }
                            .take(9)

                        val combinedSuggestions: List<Pair<String, Boolean>> = buildList {
                            matchingHistory.forEach { add(it to true) }
                            liveQueries.forEach { add(it to false) }
                            if (none { it.first.equals(trimmedQ, ignoreCase = true) }) {
                                add(trimmedQ to false)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 185.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                    item(key = "m3SuggestionsHeader") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Suggestions",
                                color = textPrimary,
                                fontSize = 23.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Medium
                            )
                            AnimatedVisibility(
                                visible = isSuggestionsLoading,
                                enter = fadeIn(tween(180)) + scaleIn(spring(0.68f, 450f), initialScale = 0.5f),
                                exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.5f)
                            ) {
                                Material3ExpressiveLoader(size = 18.dp, color = accentBg)
                            }
                        }
                    }

                    item(key = "m3SuggestionsBody") {
                        AnimatedContent(
                            targetState = isSuggestionsLoading && combinedSuggestions.size <= 1,
                            transitionSpec = {
                                (fadeIn(tween(220, easing = EuthopiarMotionTokens.EaseOutQuint)) +
                                    slideInVertically(tween(240, easing = EuthopiarMotionTokens.EaseOutQuint)) { it / 20 })
                                    .togetherWith(fadeOut(tween(130)))
                                    .using(SizeTransform(clip = false))
                            },
                            label = "suggestionsShimmerSwap"
                        ) { showShimmer ->
                            if (showShimmer) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.5.dp)
                                ) {
                                    repeat(5) { sIdx ->
                                        val topR = if (sIdx == 0) 20.dp else 6.dp
                                        val botR = if (sIdx == 4) 20.dp else 6.dp
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .gpuStaggeredEntrance(sIdx, maxStagger = 6)
                                                .clip(
                                                    RoundedCornerShape(
                                                        topStart = topR,
                                                        topEnd = topR,
                                                        bottomStart = botR,
                                                        bottomEnd = botR
                                                    )
                                                )
                                                .background(cardSurface)
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            ShimmerBox(
                                                modifier = Modifier.size(34.dp),
                                                shape = CircleShape
                                            )
                                            ShimmerBox(
                                                modifier = Modifier
                                                    .height(15.dp)
                                                    .fillMaxWidth(if (sIdx % 2 == 0) 0.58f else 0.42f),
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .animateContentSize(
                                            animationSpec = spring(
                                                dampingRatio = 0.84f,
                                                stiffness = 380f
                                            )
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(2.5.dp)
                                ) {
                                    combinedSuggestions.forEachIndexed { idx, (sug, isHistory) ->
                                        val topR = if (idx == 0) 20.dp else 6.dp
                                        val botR = if (idx == combinedSuggestions.lastIndex) 20.dp else 6.dp
                                        val isDirectQueryFallback = idx == combinedSuggestions.lastIndex &&
                                            combinedSuggestions.size > 1 &&
                                            sug.equals(trimmedQ, ignoreCase = true)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .gpuStaggeredEntrance(idx, maxStagger = 10)
                                                .clip(
                                                    RoundedCornerShape(
                                                        topStart = topR,
                                                        topEnd = topR,
                                                        bottomStart = botR,
                                                        bottomEnd = botR
                                                    )
                                                )
                                                .background(cardSurface)
                                                .then(
                                                    rememberSpringTapModifier(
                                                        onClick = { onSubmitQuery(sug) },
                                                        scaleDown = 0.985f
                                                    )
                                                )
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(barSurface),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isHistory) Icons.Rounded.History else Icons.Rounded.Search,
                                                    contentDescription = null,
                                                    tint = if (isHistory) accentBg else textSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Text(
                                                text = if (isDirectQueryFallback) {
                                                    AnnotatedString("Search \"$sug\"")
                                                } else {
                                                    MusicSearchEngine.highlightMatches(sug, query, accentBg)
                                                },
                                                color = if (isDirectQueryFallback) textSecondary else textPrimary,
                                                fontSize = 15.5.sp,
                                                fontWeight = if (isDirectQueryFallback) FontWeight.Medium else FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!isDirectQueryFallback) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(CircleShape)
                                                        .then(
                                                            rememberSpringTapModifier(
                                                                onClick = {
                                                                    fieldValue = TextFieldValue(
                                                                        text = sug,
                                                                        selection = TextRange(sug.length)
                                                                    )
                                                                    onQueryChange(sug)
                                                                    runCatching { focusRequester.requestFocus() }
                                                                },
                                                                scaleDown = 0.80f
                                                            )
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.NorthWest,
                                                        contentDescription = "Fill suggestion",
                                                        tint = textSecondary,
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                        }
                    }

                    "loading" -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "m3LoadingHeader") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 6.dp)
                                    .gpuStaggeredEntrance(0),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Material3ExpressiveLoader(size = 22.dp, color = accentBg)
                                Text(
                                    text = "Searching \"$query\"…",
                                    color = textSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        item(key = "m3LoadingTopCardSkeleton") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .gpuStaggeredEntrance(1)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(cardSurface)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    ShimmerBox(modifier = Modifier.size(84.dp), shape = RoundedCornerShape(14.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ShimmerBox(
                                            modifier = Modifier.height(18.dp).fillMaxWidth(0.75f),
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        ShimmerBox(
                                            modifier = Modifier.height(13.dp).fillMaxWidth(0.52f),
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ShimmerBox(
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(50)
                                    )
                                    ShimmerBox(
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(50)
                                    )
                                }
                            }
                        }
                        items(5, key = { "m3-skel-$it" }) { sIdx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .gpuStaggeredEntrance(sIdx + 2, maxStagger = 8)
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ShimmerBox(modifier = Modifier.size(54.dp), shape = RoundedCornerShape(10.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    ShimmerBox(
                                        modifier = Modifier.height(15.dp).fillMaxWidth(if (sIdx % 2 == 0) 0.68f else 0.54f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    ShimmerBox(
                                        modifier = Modifier.height(12.dp).fillMaxWidth(if (sIdx % 2 == 0) 0.42f else 0.36f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                }
                            }
                        }
                    }

                    "empty" -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .gpuStaggeredEntrance(0)
                                .clip(RoundedCornerShape(24.dp))
                                .background(cardSurface)
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(barSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = accentBg,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = "No results found",
                                color = textPrimary,
                                fontSize = 20.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "No matching tracks, videos, artists, or albums found for \"$query\".",
                                color = textSecondary,
                                fontSize = 13.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> AnimatedContent(
                        targetState = activeFilter,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val fromIdx = filters.indexOf(initialState).coerceAtLeast(0)
                            val toIdx = filters.indexOf(targetState).coerceAtLeast(0)
                            val forward = toIdx >= fromIdx
                            (fadeIn(tween(220, easing = EuthopiarMotionTokens.EaseOutQuint)) +
                                slideInHorizontally(tween(260, easing = EuthopiarMotionTokens.EaseOutQuint)) {
                                    if (forward) it / 10 else -it / 10
                                })
                                .togetherWith(
                                    fadeOut(tween(150)) +
                                        slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) {
                                            if (forward) -it / 12 else it / 12
                                        }
                                )
                                .using(SizeTransform(clip = false))
                        },
                        label = "searchFilterTabContent"
                    ) { currentFilter ->
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 185.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                    // Top results card (in All view) — exact Metrolist elevated card, Serif title, ⋮ menu, 50/50 pills
                    val top = unifiedResults.topResult
                    if (currentFilter == "All" && top != null) {
                        item(key = "m3TopResultHeader") {
                            Text(
                                text = "Top results",
                                color = textPrimary,
                                fontSize = 23.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .padding(horizontal = 18.dp, vertical = 4.dp)
                                    .gpuStaggeredEntrance(0)
                            )
                        }
                        item(key = "m3TopResultCard") {
                            var showTopMenu by remember(top) { mutableStateOf(false) }
                            val isTopSaved = when (top) {
                                is TopSearchResult.Song -> top.track.id in likedIds
                                else -> false
                            }
                            val (title, subtitle, imageUrl) = when (top) {
                                is TopSearchResult.Song -> Triple(
                                    top.track.title,
                                    listOfNotNull(if (top.track.isVideo) "Video" else "Track", top.track.artist, top.track.releaseYear.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    top.track.coverUrl
                                )
                                is TopSearchResult.Album -> Triple(
                                    top.album.title,
                                    listOfNotNull(top.album.albumType.ifBlank { "Album" }, top.album.artist, top.album.year.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    top.album.coverUrl
                                )
                                is TopSearchResult.Artist -> Triple(top.artist.name, "Artist", top.artist.imageUrl)
                                is TopSearchResult.Playlist -> Triple(top.playlist.title, "Playlist · ${top.playlist.creator}", top.playlist.coverUrl)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .gpuStaggeredEntrance(1)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(cardSurface)
                                    .then(
                                        rememberSpringTapModifier(
                                            onClick = {
                                                when (top) {
                                                    is TopSearchResult.Song -> onPlayTrack(top.track, unifiedResults.songs.ifEmpty { listOf(top.track) })
                                                    is TopSearchResult.Album -> onOpenAlbum(top.album)
                                                    is TopSearchResult.Artist -> onOpenArtist(top.artist)
                                                    is TopSearchResult.Playlist -> onOpenPlaylist(top.playlist)
                                                }
                                            },
                                            scaleDown = 0.985f
                                        )
                                    )
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(imageUrl).crossfade(true).build(),
                                        contentDescription = title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(if (top is TopSearchResult.Artist) CircleShape else RoundedCornerShape(14.dp))
                                            .background(barSurface)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = title,
                                            color = textPrimary,
                                            fontSize = 19.sp,
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = subtitle,
                                            color = textSecondary,
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "Top result options",
                                            tint = textSecondary,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .clickable { showTopMenu = true }
                                                .padding(4.dp)
                                        )
                                        DropdownMenu(
                                            expanded = showTopMenu,
                                            onDismissRequest = { showTopMenu = false },
                                            modifier = Modifier.background(cardSurface)
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Play", color = textPrimary, fontSize = 13.5.sp) },
                                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = accentBg) },
                                                onClick = {
                                                    showTopMenu = false
                                                    when (top) {
                                                        is TopSearchResult.Song -> onPlayTrack(top.track, unifiedResults.songs.ifEmpty { listOf(top.track) })
                                                        is TopSearchResult.Album -> onOpenAlbum(top.album)
                                                        is TopSearchResult.Artist -> onOpenArtist(top.artist)
                                                        is TopSearchResult.Playlist -> onOpenPlaylist(top.playlist)
                                                    }
                                                }
                                            )
                                            if (top is TopSearchResult.Song) {
                                                DropdownMenuItem(
                                                    text = { Text("Add to Queue", color = textPrimary, fontSize = 13.5.sp) },
                                                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = accentBg) },
                                                    onClick = { showTopMenu = false; onAddToQueue(top.track) }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Start Song Radio", color = textPrimary, fontSize = 13.5.sp) },
                                                    leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = accentBg) },
                                                    onClick = { showTopMenu = false; onStartRadio(top.track) }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Add to Playlist", color = textPrimary, fontSize = 13.5.sp) },
                                                    leadingIcon = { Icon(Icons.Rounded.Add, null, tint = textPrimary) },
                                                    onClick = { showTopMenu = false; onAddToPlaylist(top.track) }
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(accentBg)
                                            .then(
                                                rememberSpringTapModifier(
                                                    onClick = {
                                                        when (top) {
                                                            is TopSearchResult.Song -> onPlayTrack(top.track, unifiedResults.songs.ifEmpty { listOf(top.track) })
                                                            is TopSearchResult.Album -> onOpenAlbum(top.album)
                                                            is TopSearchResult.Artist -> onOpenArtist(top.artist)
                                                            is TopSearchResult.Playlist -> onOpenPlaylist(top.playlist)
                                                        }
                                                    },
                                                    scaleDown = 0.94f
                                                )
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = onAccentText, modifier = Modifier.size(19.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Play", color = onAccentText, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    val saveBtnBg by animateColorAsState(
                                        targetValue = if (isTopSaved) accentBg.copy(alpha = 0.24f) else tonalBg,
                                        animationSpec = tween(220),
                                        label = "topSaveBg"
                                    )
                                    val saveBtnFg by animateColorAsState(
                                        targetValue = if (isTopSaved) accentBg else onTonalText,
                                        animationSpec = tween(220),
                                        label = "topSaveFg"
                                    )
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(saveBtnBg)
                                            .then(
                                                rememberSpringTapModifier(
                                                    onClick = {
                                                        when (top) {
                                                            is TopSearchResult.Song -> onToggleLike(top.track)
                                                            is TopSearchResult.Album -> onOpenAlbum(top.album)
                                                            is TopSearchResult.Artist -> onOpenArtist(top.artist)
                                                            is TopSearchResult.Playlist -> onOpenPlaylist(top.playlist)
                                                        }
                                                    },
                                                    scaleDown = 0.94f
                                                )
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        AnimatedContent(
                                            targetState = isTopSaved,
                                            transitionSpec = {
                                                (fadeIn(tween(180)) + scaleIn(spring(0.62f, 460f), initialScale = 0.65f))
                                                    .togetherWith(fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.65f))
                                            },
                                            label = "topSaveMorph"
                                        ) { saved ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (saved) Icons.Rounded.Check else Icons.Rounded.PlaylistAdd,
                                                    contentDescription = null,
                                                    tint = saveBtnFg,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (saved) "Saved" else "Save",
                                                    color = saveBtnFg,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Tracks section
                    if ((currentFilter == "All" || currentFilter == "Tracks") && unifiedResults.songs.isNotEmpty()) {
                        item(key = "m3TracksHeading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                                    .gpuStaggeredEntrance(1),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Tracks",
                                    color = textPrimary,
                                    fontSize = 23.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium
                                )
                                if (currentFilter == "All" && unifiedResults.songs.size > 5) {
                                    Text(
                                        text = "More",
                                        color = textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .then(rememberSpringTapModifier(onClick = { onSelectFilter("Tracks") }, scaleDown = 0.9f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        val trackSlice = if (currentFilter == "All") unifiedResults.songs.take(5) else unifiedResults.songs
                        itemsIndexed(trackSlice, key = { _, it -> "m3-tr-${it.id}" }) { tIdx, track ->
                            val currentId = currentTrack?.id
                            M3SearchTrackRow(
                                track = track,
                                query = query,
                                isVideoThumb = false,
                                isCurrent = currentId == track.id,
                                isPlaying = currentId == track.id && isPlaying,
                                isLiked = track.id in likedIds,
                                isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                isExcluded = track.id in excludedTasteIds,
                                cardSurface = cardSurface,
                                thumbSurface = barSurface,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                accentColor = accentBg,
                                dividerColor = dividerColor,
                                modifier = Modifier.gpuStaggeredEntrance(tIdx + 2, maxStagger = 10),
                                onClick = { onPlayTrack(track, trackSlice) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onStartRadio = { onStartRadio(track) },
                                onToggleLike = { onToggleLike(track) },
                                onDownload = { onDownload(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onToggleExclude = { onToggleExclude(track) }
                            )
                        }
                    }

                    // Videos (16:9 wide thumbnails matching Metrolist)
                    if ((currentFilter == "All" || currentFilter == "Videos") && unifiedResults.videos.isNotEmpty()) {
                        item(key = "m3VideosHeading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                                    .gpuStaggeredEntrance(1),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Videos",
                                    color = textPrimary,
                                    fontSize = 23.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium
                                )
                                if (currentFilter == "All" && unifiedResults.videos.size > 4) {
                                    Text(
                                        text = "More",
                                        color = textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .then(rememberSpringTapModifier(onClick = { onSelectFilter("Videos") }, scaleDown = 0.9f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        val videoSlice = if (currentFilter == "All") unifiedResults.videos.take(4) else unifiedResults.videos
                        itemsIndexed(videoSlice, key = { _, it -> "m3-vid-${it.id}" }) { vIdx, track ->
                            val currentId = currentTrack?.id
                            M3SearchTrackRow(
                                track = track,
                                query = query,
                                isVideoThumb = true,
                                isCurrent = currentId == track.id,
                                isPlaying = currentId == track.id && isPlaying,
                                isLiked = track.id in likedIds,
                                isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                isExcluded = track.id in excludedTasteIds,
                                cardSurface = cardSurface,
                                thumbSurface = barSurface,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                accentColor = accentBg,
                                dividerColor = dividerColor,
                                modifier = Modifier.gpuStaggeredEntrance(vIdx + 2, maxStagger = 8),
                                onClick = { onPlayTrack(track, videoSlice) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onStartRadio = { onStartRadio(track) },
                                onToggleLike = { onToggleLike(track) },
                                onDownload = { onDownload(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onToggleExclude = { onToggleExclude(track) }
                            )
                        }
                    }

                    // Albums section
                    if ((currentFilter == "All" || currentFilter == "Albums") && unifiedResults.albums.isNotEmpty()) {
                        item(key = "m3AlbumsHeading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                                    .gpuStaggeredEntrance(1),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Albums",
                                    color = textPrimary,
                                    fontSize = 23.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium
                                )
                                if (currentFilter == "All" && unifiedResults.albums.size > 4) {
                                    Text(
                                        text = "More",
                                        color = textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .then(rememberSpringTapModifier(onClick = { onSelectFilter("Albums") }, scaleDown = 0.9f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        val albumSlice = if (currentFilter == "All") unifiedResults.albums.take(4) else unifiedResults.albums
                        itemsIndexed(albumSlice, key = { _, it -> "m3-alb-${it.id}" }) { aIdx, album ->
                            var showMenu by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .gpuStaggeredEntrance(aIdx + 2, maxStagger = 8)
                                    .then(rememberSpringTapModifier(onClick = { onOpenAlbum(album) }, scaleDown = 0.98f))
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(album.coverUrl).crossfade(true).build(),
                                    contentDescription = album.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(barSurface)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = album.title,
                                        color = textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = listOfNotNull(album.albumType.ifBlank { "Album" }, album.artist, album.year.takeIf { it.isNotBlank() }).joinToString(" · "),
                                        color = textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Album options",
                                        tint = textSecondary,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { showMenu = true }
                                            .padding(4.dp)
                                    )
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false },
                                        modifier = Modifier.background(cardSurface)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Open Album", color = textPrimary, fontSize = 13.5.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Album, null, tint = accentBg) },
                                            onClick = { showMenu = false; onOpenAlbum(album) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Artists section
                    if ((currentFilter == "All" || currentFilter == "Artists") && unifiedResults.artists.isNotEmpty()) {
                        item(key = "m3ArtistsHeading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                                    .gpuStaggeredEntrance(1),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Artists",
                                    color = textPrimary,
                                    fontSize = 23.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium
                                )
                                if (currentFilter == "All" && unifiedResults.artists.size > 4) {
                                    Text(
                                        text = "More",
                                        color = textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .then(rememberSpringTapModifier(onClick = { onSelectFilter("Artists") }, scaleDown = 0.9f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        val artistSlice = if (currentFilter == "All") unifiedResults.artists.take(4) else unifiedResults.artists
                        itemsIndexed(artistSlice, key = { _, it -> "m3-art-${it.id}" }) { arIdx, artist ->
                            var showMenu by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .gpuStaggeredEntrance(arIdx + 2, maxStagger = 8)
                                    .then(rememberSpringTapModifier(onClick = { onOpenArtist(artist) }, scaleDown = 0.98f))
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp).clip(CircleShape).background(barSurface)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        color = textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text("Artist", color = textSecondary, fontSize = 12.sp)
                                }
                                Box {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Artist options",
                                        tint = textSecondary,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { showMenu = true }
                                            .padding(4.dp)
                                    )
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false },
                                        modifier = Modifier.background(cardSurface)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Open Artist", color = textPrimary, fontSize = 13.5.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = accentBg) },
                                            onClick = { showMenu = false; onOpenArtist(artist) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Playlists section
                    if ((currentFilter == "All" || currentFilter == "Playlists") && unifiedResults.playlists.isNotEmpty()) {
                        item(key = "m3PlaylistsHeading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                                    .gpuStaggeredEntrance(1),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Playlists",
                                    color = textPrimary,
                                    fontSize = 23.sp,
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium
                                )
                                if (currentFilter == "All" && unifiedResults.playlists.size > 4) {
                                    Text(
                                        text = "More",
                                        color = textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .then(rememberSpringTapModifier(onClick = { onSelectFilter("Playlists") }, scaleDown = 0.9f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        val playlistSlice = if (currentFilter == "All") unifiedResults.playlists.take(4) else unifiedResults.playlists
                        itemsIndexed(playlistSlice, key = { _, it -> "m3-pl-${it.id}" }) { pIdx, playlist ->
                            var showMenu by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .gpuStaggeredEntrance(pIdx + 2, maxStagger = 8)
                                    .then(rememberSpringTapModifier(onClick = { onOpenPlaylist(playlist) }, scaleDown = 0.98f))
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(playlist.coverUrl).crossfade(true).build(),
                                    contentDescription = playlist.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(barSurface)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.title,
                                        color = textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${playlist.creator} · ${playlist.trackCount} tracks",
                                        color = textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Playlist options",
                                        tint = textSecondary,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { showMenu = true }
                                            .padding(4.dp)
                                    )
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false },
                                        modifier = Modifier.background(cardSurface)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Open Playlist", color = textPrimary, fontSize = 13.5.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, null, tint = accentBg) },
                                            onClick = { showMenu = false; onOpenPlaylist(playlist) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                        }
                    }
                }
            }
        }

        // Metrolist Floating Rounded-Square Lyrics Quick-Access FAB (animated spring pop)
        AnimatedVisibility(
            visible = currentTrack != null && query.isBlank(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = 92.dp),
            enter = fadeIn(tween(200)) + scaleIn(
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                initialScale = 0.65f
            ),
            exit = fadeOut(tween(140)) + scaleOut(tween(150), targetScale = 0.65f)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .shadow(8.dp, RoundedCornerShape(16.dp), clip = false)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tonalBg)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                    .then(rememberSpringTapModifier(onClick = onOpenCurrentLyrics, scaleDown = 0.90f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = "Open Lyrics",
                    tint = onTonalText,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun M3RecommendedRow(
    track: MusicTrack,
    highlightQuery: String,
    isCurrent: Boolean,
    cardBg: Color,
    thumbBg: Color,
    textPrimary: Color,
    textSecondary: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .then(rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(thumbBg)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (highlightQuery.isNotBlank()) {
                    MusicSearchEngine.highlightMatches(track.title, highlightQuery, accentColor)
                } else {
                    AnnotatedString(track.title)
                },
                color = if (isCurrent) accentColor else textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = buildList {
                add(if (track.isVideo) "Video" else "Track")
                if (track.artist.isNotBlank()) add(track.artist)
                if (track.subtitleMeta.isNotBlank()) add(track.subtitleMeta)
                else if (track.durationFormatted.isNotBlank() && track.durationFormatted != "0:00") add(track.durationFormatted)
            }.joinToString(" · ")
            Text(
                text = sub,
                color = textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun M3SearchTrackRow(
    track: MusicTrack,
    query: String,
    isVideoThumb: Boolean = false,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean,
    isExcluded: Boolean,
    cardSurface: Color,
    thumbSurface: Color,
    textPrimary: Color,
    textSecondary: Color,
    accentColor: Color,
    dividerColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onStartRadio: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleExclude: () -> Unit
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    val titleColor by animateColorAsState(
        targetValue = if (isCurrent) accentColor else textPrimary,
        animationSpec = tween(220),
        label = "searchTrackTitleColor"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f))
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(if (isVideoThumb) 84.dp else 54.dp)
                .height(if (isVideoThumb) 48.dp else 54.dp)
                .clip(RoundedCornerShape(if (isVideoThumb) 9.dp else 10.dp))
                .background(thumbSurface)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.title,
                color = titleColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (track.explicit) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "E",
                            color = textSecondary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                val sub = buildList {
                    if (track.isVideo) add("Video")
                    if (track.artist.isNotBlank()) add(track.artist)
                    if (track.subtitleMeta.isNotBlank()) add(track.subtitleMeta)
                    if (track.durationFormatted.isNotBlank() && track.durationFormatted != "0:00") add(track.durationFormatted)
                }.joinToString(" · ")
                Text(
                    text = sub,
                    color = textSecondary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = isPlaying,
            enter = fadeIn(tween(180)) + scaleIn(spring(0.65f, 460f), initialScale = 0.55f),
            exit = fadeOut(tween(130)) + scaleOut(tween(140), targetScale = 0.55f)
        ) {
            EqualizerBars(color = accentColor)
        }
        Box {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Track options",
                tint = textSecondary,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable { showMenu = true }
                    .padding(4.dp)
            )
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(cardSurface)
            ) {
                DropdownMenuItem(
                    text = { Text("Add to Queue", color = textPrimary, fontSize = 13.5.sp) },
                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = accentColor) },
                    onClick = { showMenu = false; onAddToQueue() }
                )
                DropdownMenuItem(
                    text = { Text("Start Song Radio", color = textPrimary, fontSize = 13.5.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = accentColor) },
                    onClick = { showMenu = false; onStartRadio() }
                )
                DropdownMenuItem(
                    text = { Text(if (isLiked) "Remove Like" else "Like Track", color = textPrimary, fontSize = 13.5.sp) },
                    leadingIcon = { Icon(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = Color(0xFFE11D48)) },
                    onClick = { showMenu = false; onToggleLike() }
                )
                DropdownMenuItem(
                    text = { Text("Add to Playlist", color = textPrimary, fontSize = 13.5.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Add, null, tint = textPrimary) },
                    onClick = { showMenu = false; onAddToPlaylist() }
                )
                DropdownMenuItem(
                    text = { Text(if (isDownloaded) "Remove Download" else "Download Audio", color = textPrimary, fontSize = 13.5.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Download, null, tint = textPrimary) },
                    onClick = { showMenu = false; onDownload() }
                )
                HorizontalDivider(color = dividerColor)
                DropdownMenuItem(
                    text = { Text(if (isExcluded) "Include in Taste" else "Exclude from Taste", color = textSecondary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null, tint = textSecondary) },
                    onClick = { showMenu = false; onToggleExclude() }
                )
            }
        }
    }
}

private fun formatAudioMs(ms: Long, showPlaceholderWhenZero: Boolean = false): String {
    if (ms <= 0L) return if (showPlaceholderWhenZero) "--:--" else "0:00"
    val totalSec = ms / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "$m:${s.toString().padStart(2, '0')}"
}

private data class TimedLyricToken(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val spaceBefore: Boolean
)

private fun buildTimedLyricTokens(
    line: SyncedLyricLine,
    nextLineTimeMs: Long
): List<TimedLyricToken> {
    if (line.words.isNotEmpty()) {
        return line.words.mapIndexed { idx, w ->
            val start = w.timeMs.coerceAtLeast(0L)
            val fallbackEnd = line.words.getOrNull(idx + 1)?.timeMs
                ?: max(nextLineTimeMs, start + 420L)
            val end = (w.endTimeMs ?: fallbackEnd).coerceAtLeast(start + 70L)
            TimedLyricToken(
                text = w.text,
                startMs = start,
                endMs = end,
                spaceBefore = if (idx == 0) false else w.spaceBefore
            )
        }
    }

    val rawWords = line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (rawWords.isEmpty()) return emptyList()
    val spanMs = (nextLineTimeMs - line.timeMs).coerceIn(550L, 9_000L)
    val usableMs = (spanMs * 0.90f).toLong().coerceAtLeast(420L)
    val weights = rawWords.map { w ->
        val pause = when (w.lastOrNull()) {
            ',', ';', ':' -> 1.2f
            '.', '!', '?' -> 1.8f
            else -> 0f
        }
        w.length.coerceAtLeast(1).toFloat() + pause
    }
    val totalWeight = weights.sum().coerceAtLeast(1f)
    var cursor = line.timeMs.toFloat()
    return rawWords.mapIndexed { idx, w ->
        val slice = (weights[idx] / totalWeight) * usableMs
        val start = cursor.toLong()
        cursor += slice
        val end = cursor.toLong().coerceAtLeast(start + 80L)
        TimedLyricToken(
            text = w,
            startMs = start,
            endMs = end,
            spaceBefore = idx > 0
        )
    }
}

private fun computeLyricWordProgress(posMs: Long, startMs: Long, endMs: Long): Float {
    val dur = (endMs - startMs).coerceAtLeast(60L)
    return ((posMs - startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
}

@Composable
private fun MetrolistActiveWordLine(
    tokens: List<TimedLyricToken>,
    posProvider: () -> Long,
    highlightColor: Color,
    glowColor: Color,
    isBackground: Boolean
) {
    val fontSize = if (isBackground) 18.sp else 24.sp
    val lineHeight = if (isBackground) 25.sp else 33.sp
    val fontStyle = if (isBackground) FontStyle.Italic else FontStyle.Normal
    val baseStyle = TextStyle(
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontFamily = FontFamily.SansSerif,
        fontStyle = fontStyle,
        fontWeight = if (isBackground) FontWeight.SemiBold else FontWeight.ExtraBold
    )
    val activeStyle = baseStyle.copy(
        color = highlightColor,
        shadow = Shadow(
            color = glowColor,
            offset = Offset.Zero,
            blurRadius = 14f
        )
    )
    val dimStyle = baseStyle.copy(color = Color.White.copy(alpha = 0.34f))

    // Group tokens that belong to the same syllable cluster so split words (e.g. "e" + "nough") never wrap apart.
    val clusters = remember(tokens) {
        buildList<List<TimedLyricToken>> {
            val current = mutableListOf<TimedLyricToken>()
            tokens.forEachIndexed { idx, token ->
                if (idx > 0 && token.spaceBefore && current.isNotEmpty()) {
                    add(current.toList())
                    current.clear()
                }
                current.add(token)
            }
            if (current.isNotEmpty()) add(current.toList())
        }
    }

    MetrolistCenteredWordFlow(
        wordSpacing = if (isBackground) 5.dp else 7.dp,
        lineSpacing = if (isBackground) 4.dp else 6.dp
    ) {
        clusters.forEach { cluster ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                cluster.forEach { token ->
                    MetrolistAnimatedWord(
                        text = token.text,
                        startMs = token.startMs,
                        endMs = token.endMs,
                        posProvider = posProvider,
                        dimStyle = dimStyle,
                        activeStyle = activeStyle
                    )
                }
            }
        }
    }
}

@Composable
private fun MetrolistAnimatedWord(
    text: String,
    startMs: Long,
    endMs: Long,
    posProvider: () -> Long,
    dimStyle: TextStyle,
    activeStyle: TextStyle
) {
    Box(
        modifier = Modifier.graphicsLayer {
            val p = computeLyricWordProgress(posProvider(), startMs, endMs)
            // Soft arch lift peaking mid-word (pure GPU transform, zero recomposition)
            val liftCurve = if (p > 0f && p < 1f) sin(p * PI).toFloat() else 0f
            translationY = -2.8.dp.toPx() * liftCurve
            val scale = 1f + (0.055f * liftCurve)
            scaleX = scale
            scaleY = scale
        }
    ) {
        Text(
            text = text,
            style = dimStyle,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = text,
            style = activeStyle,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .graphicsLayer {
                    val p = computeLyricWordProgress(posProvider(), startMs, endMs)
                    compositingStrategy = if (p > 0f && p < 1f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                    alpha = if (p <= 0f) 0f else 1f
                }
                .drawWithContent {
                    val p = computeLyricWordProgress(posProvider(), startMs, endMs)
                    if (p <= 0f) return@drawWithContent
                    if (p >= 0.999f) {
                        drawContent()
                        return@drawWithContent
                    }
                    drawContent()
                    val feather = 0.18f
                    val edgeStart = (p * (1f + feather) - feather).coerceIn(0f, 0.998f)
                    val edgeEnd = (edgeStart + feather).coerceIn(edgeStart + 0.001f, 1f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black,
                                edgeStart to Color.Black,
                                edgeEnd to Color.Transparent,
                                1f to Color.Transparent
                            )
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        )
    }
}

@Composable
private fun MetrolistCenteredWordFlow(
    wordSpacing: androidx.compose.ui.unit.Dp,
    lineSpacing: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val wordGapPx = wordSpacing.roundToPx()
        val lineGapPx = lineSpacing.roundToPx()
        val maxWidth = if (constraints.maxWidth == androidx.compose.ui.unit.Constraints.Infinity) {
            Int.MAX_VALUE
        } else {
            constraints.maxWidth
        }

        val itemConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val rows = mutableListOf<MutableList<Placeable>>()
        val rowWidths = mutableListOf<Int>()
        val rowHeights = mutableListOf<Int>()

        var currentRow = mutableListOf<Placeable>()
        var currentWidth = 0
        var currentHeight = 0

        measurables.forEach { measurable ->
            val placeable = measurable.measure(itemConstraints)
            val neededWidth = if (currentRow.isEmpty()) placeable.width else currentWidth + wordGapPx + placeable.width
            if (currentRow.isNotEmpty() && neededWidth > maxWidth) {
                rows.add(currentRow)
                rowWidths.add(currentWidth)
                rowHeights.add(currentHeight)
                currentRow = mutableListOf(placeable)
                currentWidth = placeable.width
                currentHeight = placeable.height
            } else {
                currentRow.add(placeable)
                currentWidth = neededWidth
                currentHeight = max(currentHeight, placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowWidths.add(currentWidth)
            rowHeights.add(currentHeight)
        }

        val totalWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            (rowWidths.maxOrNull() ?: 0).coerceIn(constraints.minWidth, maxWidth)
        }
        val totalHeight = (rowHeights.sum() + lineGapPx * (rows.size - 1).coerceAtLeast(0))
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(totalWidth, totalHeight) {
            var y = 0
            rows.forEachIndexed { rIdx, row ->
                val rWidth = rowWidths[rIdx]
                val rHeight = rowHeights[rIdx]
                var x = ((totalWidth - rWidth) / 2).coerceAtLeast(0)
                row.forEach { placeable ->
                    val yOffset = (rHeight - placeable.height) / 2
                    placeable.placeRelative(x, y + yOffset)
                    x += placeable.width + wordGapPx
                }
                y += rHeight + lineGapPx
            }
        }
    }
}

@Composable
private fun MetrolistInterludeDots(
    color: Color,
    isPlaying: Boolean
) {
    val transition = rememberInfiniteTransition(label = "mlInterlude")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mlInterludePhase"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            val wave = if (isPlaying) {
                ((sin((phase * 2f * PI - idx * 0.9f)).toFloat() + 1f) * 0.5f)
            } else {
                0.25f
            }
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        val s = 0.78f + wave * 0.34f
                        scaleX = s
                        scaleY = s
                        alpha = 0.28f + wave * 0.68f
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

