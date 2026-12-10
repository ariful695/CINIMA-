package com.ariful.euthopiar.ui.screens

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.FlixMusicDiscover
import com.ariful.euthopiar.data.MusicAlbum
import com.ariful.euthopiar.data.MusicArtist
import com.ariful.euthopiar.data.MusicTrack
import com.ariful.euthopiar.data.MusicPlaylist
import com.ariful.euthopiar.data.DownloadedMusicTrack
import com.ariful.euthopiar.music.autoplay.Origin
import kotlin.math.PI
import kotlin.math.sin
import com.ariful.euthopiar.ui.components.EqualizerBars
import com.ariful.euthopiar.ui.components.NeonAudioVisualizer
import com.ariful.euthopiar.ui.components.PeanutDoubleShape
import com.ariful.euthopiar.ui.components.ScallopActionButton
import com.ariful.euthopiar.ui.components.ScallopCookieShape
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.elasticLogoRubber
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val RhythmCardBg = Color(0xFF1D1B22)
private val RhythmSubText = Color(0xFFA79FC0)
private val RhythmLavenderSoft = Color(0xFFC9BEFF)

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
    onRemoveDownload: (DownloadedMusicTrack) -> Unit,
    onPlayDownloaded: (DownloadedMusicTrack, List<MusicTrack>) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (String, MusicTrack) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val context = LocalContext.current
    var musicSubView by remember { mutableStateOf("home") } // home | library | search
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

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var searchAlbums by remember { mutableStateOf<List<MusicAlbum>>(emptyList()) }
    var searchArtists by remember { mutableStateOf<List<MusicArtist>>(emptyList()) }
    var searchPlaylists by remember { mutableStateOf<List<MusicPlaylist>>(emptyList()) }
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

    LaunchedEffect(searchQuery, musicSubView) {
        if (musicSubView != "search") return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.isBlank()) {
            searchResults = emptyList()
            searchAlbums = emptyList()
            searchArtists = emptyList()
            searchPlaylists = emptyList()
            return@LaunchedEffect
        }
        delay(320L)
        loading = true
        val result = repository.searchMusicCatalog(q)
        searchResults = result.songs
        searchAlbums = result.albums
        searchArtists = result.artists
        searchPlaylists = result.playlists
        loading = false
    }

    LaunchedEffect(detailQuery, musicSubView) {
        if (musicSubView != "detail") return@LaunchedEffect
        val query = detailQuery.trim()
        if (query.isBlank()) {
            detailTracks = emptyList()
            return@LaunchedEffect
        }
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

    LaunchedEffect(songs, serverRecent, smartMixTracks, flixDiscover, searchResults, detailTracks) {
        val discovered = (
            songs +
                serverRecent +
                smartMixTracks +
                flixDiscover.topTracks +
                flixDiscover.trendingTracks +
                flixDiscover.audiusTracks +
                flixDiscover.playlists.flatMap { it.tracks } +
                searchResults +
                detailTracks
            ).distinctBy { it.id }
        if (discovered.isNotEmpty()) {
            controller.ingestCatalogTracks(discovered)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.MusicCanvas)
    ) {
        // Exact Rhythm Top Capsule Header matching Screenshot & MusicHomeScreen.tsx
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF5100E14))
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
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
                        .background(Color(0xFF24212B)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.PlaylistPlay,
                        "Queue",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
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
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .rubberPageOverscroll(),
            contentPadding = PaddingValues(bottom = 175.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (musicSubView == "detail") {
                item(key = "musicDetailHeader") {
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
                                    .clickable { musicSubView = "home" }
                            )
                            Text(
                                text = "Music details",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(RhythmCardBg)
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
                                    color = RhythmLavenderSoft,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (detailTracks.isNotEmpty()) {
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
                    items(detailTracks, key = { "detail-${it.id}" }) { track ->
                        val disliked = controller.isTrackDisliked(track.id)
                        MusicTrackRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = likedTracks.any { it.id == track.id },
                            isDisliked = disliked,
                            onClick = { controller.playTrack(track, detailTracks) },
                            onToggleLike = { onToggleLike(track) },
                            isDownloaded = downloadedTracks.any { it.track.id == track.id },
                            onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                            onAddToPlaylist = { trackToAddToPlaylist = track },
                            onPlayNext = { controller.playNextTrack(track) },
                            onAddToQueue = { controller.enqueueTrack(track) },
                            onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                        )
                    }
                }
            } else if (musicSubView == "search") {
                item(key = "musicSearchBar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(AvoColors.MusicCapsule)
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = RhythmSubText)
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            cursorBrush = SolidColor(AvoColors.MusicLavender),
                            textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                            decorationBox = { inner ->
                                if (searchQuery.isEmpty()) {
                                    Text("Search songs, artists, albums...", color = AvoColors.TextMuted, fontSize = 14.sp)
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

                val list = if (searchQuery.isNotBlank()) searchResults else songs
                if (loading && list.isEmpty() && searchAlbums.isEmpty() && searchArtists.isEmpty() && searchPlaylists.isEmpty()) {
                    items(5) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(64.dp)
                        )
                    }
                } else {
                    if (list.isNotEmpty()) {
                        item(key = "searchSongsHeading") {
                            Text(
                                "Songs · ${list.size}",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
                            )
                        }
                    }
                    items(list, key = { "ms-${it.id}" }) { track ->
                        val disliked = controller.isTrackDisliked(track.id)
                        MusicTrackRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = likedTracks.any { it.id == track.id },
                            isDisliked = disliked,
                            onClick = { controller.playTrack(track) },
                            onToggleLike = { onToggleLike(track) },
                            isDownloaded = downloadedTracks.any { it.track.id == track.id },
                            onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                            onAddToPlaylist = { trackToAddToPlaylist = track },
                            onPlayNext = { controller.playNextTrack(track) },
                            onAddToQueue = { controller.enqueueTrack(track) },
                            onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                        )
                    }
                    if (searchPlaylists.isNotEmpty()) {
                        item(key = "searchPlaylistsHeading") {
                            Text(
                                "Playlists · ${searchPlaylists.size}",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp)
                            )
                        }
                        items(searchPlaylists, key = { "search-playlist-${it.id}" }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        detailTitle = playlist.title
                                        detailSubtitle = "${playlist.creator} · ${playlist.trackCount} tracks"
                                        detailImageUrl = playlist.coverUrl
                                        detailPlaylistId = playlist.id
                                        detailQuery = ""
                                        detailTracks = emptyList()
                                        musicSubView = "detail"
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(playlist.coverUrl).crossfade(true).build(),
                                    contentDescription = playlist.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(playlist.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text("${playlist.creator} · ${playlist.trackCount} tracks", color = RhythmSubText, fontSize = 11.sp, maxLines = 1)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = RhythmSubText)
                            }
                        }
                    }
                    if (searchArtists.isNotEmpty()) {
                        item(key = "searchArtistsHeading") {
                            Text(
                                "Artists · ${searchArtists.size}",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp)
                            )
                        }
                        items(searchArtists, key = { "search-artist-${it.id}" }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        detailPlaylistId = null
                                        detailTitle = artist.name
                                        detailSubtitle = "Artist"
                                        detailImageUrl = artist.imageUrl
                                        detailQuery = artist.name
                                        musicSubView = "detail"
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp).clip(CircleShape)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artist.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text("Artist", color = RhythmSubText, fontSize = 11.sp)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = RhythmSubText)
                            }
                        }
                    }
                    if (searchAlbums.isNotEmpty()) {
                        item(key = "searchAlbumsHeading") {
                            Text(
                                "Albums · ${searchAlbums.size}",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp)
                            )
                        }
                        items(searchAlbums, key = { "search-album-${it.id}" }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        detailPlaylistId = null
                                        detailTitle = album.title
                                        detailSubtitle = album.artist
                                        detailImageUrl = album.coverUrl
                                        detailQuery = "${album.title} ${album.artist}".trim()
                                        musicSubView = "detail"
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(album.coverUrl).crossfade(true).build(),
                                    contentDescription = album.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(album.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(album.artist.ifBlank { "Album" }, color = RhythmSubText, fontSize = 11.sp, maxLines = 1)
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = RhythmSubText)
                            }
                        }
                    }
                    if (!loading && list.isEmpty() && searchAlbums.isEmpty() && searchArtists.isEmpty() && searchPlaylists.isEmpty() && searchQuery.isNotBlank()) {
                        item(key = "searchEmptyState") {
                            Text(
                                "No songs, artists or albums found.",
                                color = RhythmSubText,
                                fontSize = 13.sp,
                                modifier = Modifier.fillMaxWidth().padding(24.dp)
                            )
                        }
                    }
                }
            } else if (musicSubView == "library") {
                item(key = "libraryHeader") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("Your Library", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Your music, saved your way", color = RhythmSubText, fontSize = 12.sp)
                            }
                            if (libraryFilter == "playlists" && selectedPlaylistId == null) {
                                Icon(Icons.Rounded.Add, contentDescription = "Create playlist", tint = AvoColors.MusicLavender, modifier = Modifier.size(28.dp).clickable { showCreatePlaylist = true })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("liked" to "Liked", "downloads" to "Downloads", "playlists" to "Playlists").forEach { (key, label) ->
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(50))
                                        .background(if (libraryFilter == key) AvoColors.MusicLavender else Color.White.copy(alpha = 0.07f))
                                        .clickable { libraryFilter = key; selectedPlaylistId = null }
                                        .padding(horizontal = 15.dp, vertical = 9.dp)
                                ) {
                                    Text(label, color = if (libraryFilter == key) AvoColors.MusicLavenderText else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                when (libraryFilter) {
                    "liked" -> {
                        item(key = "likedSummary") {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${likedTracks.size} liked songs", color = RhythmSubText, fontSize = 12.sp)
                                if (likedTracks.isNotEmpty()) Text("PLAY ALL", color = AvoColors.MusicLavender, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { controller.playTrack(likedTracks.first(), likedTracks) }.padding(6.dp))
                            }
                        }
                        if (likedTracks.isEmpty()) item(key = "emptyLiked") {
                            Text("Tap the heart on any song to save it here.", color = RhythmSubText, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        } else items(likedTracks, key = { "liked-${it.id}" }) { track ->
                            val disliked = controller.isTrackDisliked(track.id)
                            MusicTrackRow(
                                track = track, isCurrent = controller.currentTrack?.id == track.id,
                                isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying, isLiked = true,
                                isDisliked = disliked,
                                isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                onClick = { controller.playTrack(track, likedTracks) }, onToggleLike = { onToggleLike(track) },
                                onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                onAddToPlaylist = { trackToAddToPlaylist = track },
                                onPlayNext = { controller.playNextTrack(track) },
                                onAddToQueue = { controller.enqueueTrack(track) },
                                onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                            )
                        }
                    }
                    "downloads" -> {
                        item(key = "downloadsSummary") {
                            Text("${downloadedTracks.size} saved downloads · available offline after completion", color = RhythmSubText, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp))
                        }
                        if (downloadedTracks.isEmpty()) item(key = "emptyDownloads") {
                            Text("Your downloaded songs will appear here. Tap the download icon beside any song.", color = RhythmSubText, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        } else items(downloadedTracks, key = { "download-${it.track.id}" }) { saved ->
                            val disliked = controller.isTrackDisliked(saved.track.id)
                            MusicTrackRow(
                                track = saved.track, isCurrent = controller.currentTrack?.id == saved.track.id,
                                isPlaying = controller.currentTrack?.id == saved.track.id && controller.isPlaying,
                                isLiked = likedTracks.any { it.id == saved.track.id }, isDownloaded = true,
                                isDisliked = disliked,
                                onClick = { onPlayDownloaded(saved, downloadedTracks.map { it.track }) },
                                onToggleLike = { onToggleLike(saved.track) }, onDownload = { onRemoveDownload(saved) },
                                onAddToPlaylist = { trackToAddToPlaylist = saved.track },
                                onPlayNext = { controller.playNextTrack(saved.track) },
                                onAddToQueue = { controller.enqueueTrack(saved.track) },
                                onDislike = { if (disliked) controller.undislikeTrack(saved.track.id) else controller.dislikeTrack(saved.track) }
                            )
                        }
                    }
                    "playlists" -> {
                        val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
                        if (selectedPlaylist != null) {
                            item(key = "playlistDetailHeader") {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable { selectedPlaylistId = null }.padding(end = 12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(selectedPlaylist.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                        Text("${selectedPlaylist.tracks.size} songs", color = RhythmSubText, fontSize = 11.sp)
                                    }
                                    Text("PLAY", color = AvoColors.MusicLavender, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                        selectedPlaylist.tracks.firstOrNull()?.let { controller.playTrack(it, selectedPlaylist.tracks) }
                                    })
                                }
                            }
                            if (selectedPlaylist.tracks.isEmpty()) item(key = "emptyPlaylist") {
                                Text("This playlist is empty. Add songs using the + button beside a track.", color = RhythmSubText, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                            } else items(selectedPlaylist.tracks, key = { "playlist-${selectedPlaylist.id}-${it.id}" }) { track ->
                                val disliked = controller.isTrackDisliked(track.id)
                                MusicTrackRow(
                                    track = track, isCurrent = controller.currentTrack?.id == track.id,
                                    isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                    isLiked = likedTracks.any { it.id == track.id }, isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                    isDisliked = disliked,
                                    onClick = { controller.playTrack(track, selectedPlaylist.tracks) }, onToggleLike = { onToggleLike(track) },
                                    onDownload = { onDownloadTrack(track) }, onAddToPlaylist = { trackToAddToPlaylist = track },
                                    onPlayNext = { controller.playNextTrack(track) },
                                    onAddToQueue = { controller.enqueueTrack(track) },
                                    onDislike = { if (disliked) controller.undislikeTrack(track.id) else controller.dislikeTrack(track) }
                                )
                            }
                        } else if (playlists.isEmpty()) item(key = "emptyPlaylists") {
                            Text("Create your first playlist and organize your favourite music.", color = RhythmSubText, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        } else items(playlists, key = { "saved-playlist-${it.id}" }) { playlist ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
                                    .clip(RoundedCornerShape(16.dp)).background(RhythmCardBg)
                                    .clickable { selectedPlaylistId = playlist.id }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(model = playlist.coverUrl.ifBlank { playlist.tracks.firstOrNull()?.coverUrl }, contentDescription = playlist.title,
                                    contentScale = ContentScale.Crop, modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(AvoColors.MusicCanvas))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(playlist.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text("${playlist.tracks.size} songs · Created by you", color = RhythmSubText, fontSize = 11.sp)
                                }
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = RhythmSubText, modifier = Modifier.size(20.dp).clickable { onDeletePlaylist(playlist.id) })
                            }
                        }
                    }
                }
            } else {
                // 1. Edge-to-Edge Faded Hero Spotlight Banner (with matching Hero Loading state!)
                item(key = "rhythmHero") {
                    RhythmHeroSpotlightBanner(
                        tracks = heroTracks,
                        isLoading = loading && heroTracks.isEmpty(),
                        onPlayTrack = { t -> controller.playTrack(t, songs.ifEmpty { heroTracks }) }
                    )
                }

                // 2. Recently Played ("Continue your musical journey" + Play / Shuffle + Scalloped Cards)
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

                                    if (smartMixTracks.isNotEmpty()) {
                                        val mixTap = rememberSpringTapModifier(
                                            onClick = { controller.playShuffled(smartMixTracks) },
                                            scaleDown = 0.9f
                                        )
                                        Row(
                                            modifier = Modifier
                                                .height(38.dp)
                                                .then(mixTap)
                                                .clip(RoundedCornerShape(50))
                                                .background(Color(0xFF342A54))
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(Icons.Rounded.GraphicEq, null, tint = RhythmLavenderSoft, modifier = Modifier.size(16.dp))
                                            Text("Your Mix", color = RhythmLavenderSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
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
                                items(recentlyPlayedList, key = { "rp-${it.id}" }) { track ->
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
                                            .background(if (isCurrent) Color(0xFF282238) else RhythmCardBg)
                                            .border(
                                                1.dp,
                                                if (isCurrent) AvoColors.MusicPurple else Color.White.copy(alpha = 0.06f),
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
                                                model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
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
                                            EqualizerBars(color = RhythmLavenderSoft, modifier = Modifier.padding(end = 4.dp))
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

                // 3. Featured Albums — Exact 2-column Grid of 6 Cards with Explore >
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
                                    color = RhythmLavenderSoft,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    null,
                                    tint = RhythmLavenderSoft,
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
                                    onClick = {
                                        detailTitle = album.title
                                        detailSubtitle = album.artist
                                        detailImageUrl = album.coverUrl
                                        detailQuery = "${album.title} ${album.artist}"
                                        detailTracks = emptyList()
                                        musicSubView = "detail"
                                    },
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
                                        text = album.artist,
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
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(artists, key = { it.id }) { artist ->
                                    val artistTap = rememberSpringTapModifier(
                                        onClick = {
                                            detailTitle = artist.name
                                            detailSubtitle = "Artist"
                                            detailImageUrl = artist.imageUrl
                                            detailQuery = artist.name
                                            detailTracks = emptyList()
                                            musicSubView = "detail"
                                        },
                                        scaleDown = 0.94f
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(86.dp)
                                            .then(artistTap)
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                            contentDescription = artist.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(78.dp)
                                                .clip(ScallopCookieShape(lobes = 12))
                                                .background(RhythmCardBg)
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

                // 5. Flix-Music Showcase (Global Top / Trending Mix / Audius Direct / Playlists)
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
                                            .background(if (active) AvoColors.MusicPurple else RhythmCardBg)
                                            .border(
                                                1.dp,
                                                if (active) AvoColors.MusicLavender.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.08f),
                                                RoundedCornerShape(50)
                                            )
                                            .clickable { flixTab = id }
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

                            if (flixTab == "playlists") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(flixDiscover.playlists, key = { "pl-${it.id}" }) { pl ->
                                        Column(
                                            modifier = Modifier
                                                .width(142.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(RhythmCardBg)
                                                .clickable {
                                                    musicSubView = "search"
                                                    searchQuery = pl.title
                                                }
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
                                            onClick = { controller.playTrack(track, flixTracks) },
                                            onToggleLike = { onToggleLike(track) },
                                            isDownloaded = downloadedTracks.any { it.track.id == track.id },
                                            onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                                            onAddToPlaylist = { trackToAddToPlaylist = track },
                                            onPlayNext = { controller.playNextTrack(track) },
                                            onAddToQueue = { controller.enqueueTrack(track) },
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
                    items(songs, key = { it.id }) { track ->
                        val disliked = controller.isTrackDisliked(track.id)
                        MusicTrackRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = likedTracks.any { it.id == track.id },
                            isDisliked = disliked,
                            onClick = { controller.playTrack(track, songs) },
                            onToggleLike = { onToggleLike(track) },
                            isDownloaded = downloadedTracks.any { it.track.id == track.id },
                            onDownload = { downloadedTracks.firstOrNull { it.track.id == track.id }?.let(onRemoveDownload) ?: onDownloadTrack(track) },
                            onAddToPlaylist = { trackToAddToPlaylist = track },
                            onPlayNext = { controller.playNextTrack(track) },
                            onAddToQueue = { controller.enqueueTrack(track) },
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
            containerColor = Color(0xFF15121D),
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
                    Text(
                        text = "Up Next Queue (${controller.queueEntries.size})",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Icon(
                        Icons.Rounded.Close,
                        "Close",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp).clickable { showQueueSheet = false }
                    )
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
            containerColor = Color(0xFF15121D),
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
                            Icon(Icons.Rounded.GraphicEq, null, tint = RhythmLavenderSoft)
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
                .height(360.dp)
                .background(AvoColors.MusicCanvas)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(
                                AvoColors.MusicPurple.copy(alpha = 0.26f),
                                Color(0xFF181422),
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
                        tint = RhythmLavenderSoft,
                        modifier = Modifier
                            .size(34.dp)
                            .graphicsLayer { rotationZ = spinAngle }
                    )
                }
                Text("Loading Rhythm...", color = RhythmLavenderSoft, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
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
            .height(360.dp)
            .background(AvoColors.MusicCanvas)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val slide = tracks[page]
            AsyncImage(
                model = ImageRequest.Builder(context).data(slide.coverUrl).crossfade(320).build(),
                contentDescription = slide.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top, bottom, and left edge-to-edge fading scrims matching the screenshot
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(90.dp)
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
                            Color(0x88100E14),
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
                        listOf(AvoColors.MusicCanvas.copy(alpha = 0.65f), Color.Transparent)
                    )
                )
        )

        // Subtle Rhythm label watermark in top-left just like screenshot
        Text(
            text = "Rhythm",
            color = Color.White.copy(alpha = 0.22f),
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 18.dp, vertical = 10.dp)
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
                        color = Color(0xFFDCD6EE),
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
                        active -> Color(0xFFDFD7FF)
                        entry.origin == Origin.USER_QUEUE -> Color(0xFF8DE084)
                        entry.origin == Origin.AUTOPLAY -> RhythmLavenderSoft
                        else -> RhythmSubText
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) Color(0xFF28213B) else RhythmCardBg)
                            .border(
                                1.dp,
                                if (active) Color(0xFF5842B8).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.05f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { controller.playQueueEntry(entry) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(t.coverUrl).crossfade(true).build(),
                            contentDescription = t.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(ScallopCookieShape(10))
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
                                        color = RhythmLavenderSoft.copy(alpha = 0.85f),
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
                            EqualizerBars(color = RhythmLavenderSoft)
                        } else if (!active) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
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
    onDownload: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onDislike: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.97f)
    var showRowMenu by remember { mutableStateOf(false) }
    val hasMenuActions = onAddToPlaylist != null || onPlayNext != null || onAddToQueue != null || onDislike != null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(tapMod)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) Color(0xFF28213B) else RhythmCardBg)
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
        AsyncImage(
            model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(50.dp)
                .clip(ScallopCookieShape(lobes = 10))
                .background(AvoColors.MusicCanvas)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) RhythmLavenderSoft else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isDisliked) "${track.artist} · Hidden from autoplay" else "${track.artist} · ${track.durationFormatted}",
                color = if (isDisliked) Color(0xFFFCA5A5) else RhythmSubText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
                    modifier = Modifier.background(Color(0xFF221F2A))
                ) {
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text("Play Next", color = Color.White, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, null, tint = Color(0xFFC9BEFF)) },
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
    val progress = if (controller.durationMs > 0L) {
        (controller.currentPosMs.toFloat() / controller.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val btnRadius by animateDpAsState(
        targetValue = if (controller.isPlaying) 12.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 360f),
        label = "miniRadius"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xF51D1B22))
            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
            .clickable { onOpenSheet() }
    ) {
        // Progress strip at top edge matching MusicMiniPlayer.tsx
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(Color.White.copy(alpha = 0.1f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF5842B8), Color(0xFFC9BEFF), Color(0xFFDFD7FF))))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(ScallopCookieShape(lobes = 10))
                    .background(AvoColors.MusicCanvas),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onOpenLyrics() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Subtitles,
                    contentDescription = "Lyrics",
                    tint = Color(0xFFCBD5E1),
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onOpenQueue() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlaylistPlay,
                    contentDescription = "Queue",
                    tint = Color(0xFFCBD5E1),
                    modifier = Modifier.size(21.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(btnRadius))
                    .background(Color(0xFF5842B8))
                    .clickable { controller.togglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                if (controller.isBuffering) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { controller.playNext() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White,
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
    // The playback service/audio session may become available after this sheet opens.
    // Retry attaching until real waveform callbacks arrive; this is invisible to the UI.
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

    // Track skip direction (+1 next / -1 prev) for directional slide+scale animations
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

    val artScale by animateFloatAsState(
        targetValue = if (controller.isPlaying) 1f else 0.93f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 260f),
        label = "peanutScale"
    )
    val playShapeRadius by animateDpAsState(
        targetValue = if (controller.isPlaying) 22.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 340f),
        label = "playCornerMorph"
    )
    val ambientTransition = rememberInfiniteTransition(label = "ambientPlayerGlow")
    val glowPulseAlpha by ambientTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
        label = "glowPulseAlpha"
    )
    val glowPulseScale by ambientTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
        label = "glowPulseScale"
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF100E14),
        contentColor = Color.White,
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x3D8C7148), Color(0x265842B8), Color(0xFF100E14)),
                        radius = 960f
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Header matching MusicPlayerModal.tsx
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF24212B))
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
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.07f))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = when (activeModalView) {
                                    "queue" -> "PLAYBACK QUEUE"
                                    "quality" -> "AUDIO OUTPUT & QUALITY"
                                    else -> "RHYTHM STUDIO"
                                },
                                color = Color(0xFFC9BEFF),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                        Text(
                            text = track.album.ifBlank { track.title },
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF24212B))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                .clickable {
                                    activeModalView = if (activeModalView == "quality") "player" else "quality"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Info, "Audio Info", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(20.dp))
                        }

                        Box {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF24212B))
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .clickable { showMoreMenu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.MoreVert, "More", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                modifier = Modifier.background(Color(0xFF221F2A))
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

                Spacer(modifier = Modifier.height(8.dp))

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
                            .background(Color(0xFF1D1B22))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Streaming Audio Bitrate", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Select preferred Rhythm audio bitrate & output", color = RhythmSubText, fontSize = 12.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("LOW", "MED", "HIGH", "MAX").forEach { q ->
                                val selected = controller.audioQuality == q
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) Color(0xFF5842B8) else Color(0xFF2B2734))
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
                    // Animated asymmetric artwork only — no visualizer or playback UI changes.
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
                    // FFT-derived bass energy triggers a distinct spring hit on each beat.
                    // The artwork is the only visible audio-reactive element.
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
                            .fillMaxWidth()
                            .heightIn(min = 208.dp, max = 274.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(width = 218.dp, height = 238.dp)
                                .graphicsLayer {
                                    scaleX = 1f + artworkGlow * 0.035f
                                    scaleY = 1f + artworkGlow * 0.035f
                                    alpha = artworkGlow
                                }
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            Color(0x887C5CFF),
                                            Color(0x443F70D8),
                                            Color.Transparent
                                        )
                                    ),
                                    CircleShape
                                )
                        )

                        Box(
                            modifier = Modifier
                                .size(width = 218.dp, height = 238.dp)
                                .graphicsLayer {
                                    // A short spring pulse follows bass/transient peaks from the
                                    // currently playing audio session.
                                    translationY = artworkPhase * 2.5.dp.toPx() - beatBounce * (2.2f + bassResponse * 1.2f).dp.toPx()
                                    rotationZ = artworkPhase * 0.65f + beatBounce * (0.28f + bassResponse * 0.12f)
                                    val breathing = (if (controller.isPlaying) 1f + artworkGlow * 0.018f else 1f) +
                                        bassResponse * 0.006f + beatBounce * (0.014f + bassResponse * 0.008f)
                                    scaleX = breathing
                                    scaleY = breathing
                                }
                                .shadow(26.dp, artworkShape, spotColor = Color(0x887C5CFF))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFFE4DCFF),
                                            Color(0xFF8D72F0),
                                            Color(0xFF435D9B),
                                            Color(0xFFB7A4FF)
                                        )
                                    ),
                                    artworkShape
                                )
                                .border(1.2.dp, Color.White.copy(alpha = 0.58f), artworkShape)
                                .padding(5.dp)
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
                                        .background(Color(0xFF171522))
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(t.coverUrl)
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
                                                        Color.White.copy(alpha = 0.20f),
                                                        Color.Transparent,
                                                        Color.Black.copy(alpha = 0.25f)
                                                    )
                                                )
                                            )
                                    )
                                    Box(
                                        Modifier
                                            .align(Alignment.TopStart)
                                            .padding(12.dp)
                                            .size(width = 34.dp, height = 5.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.72f))
                                    )
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(12.dp)
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xAA171522))
                                            .border(1.dp, Color.White.copy(alpha = 0.48f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Album,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.92f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Small floating accent, deliberately decorative and not audio-reactive.
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-38).dp, y = 28.dp)
                                .size(11.dp)
                                .graphicsLayer { translationY = -artworkPhase * 7.dp.toPx() }
                                .background(Color(0xFFD7CCFF), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .offset(x = 42.dp, y = (-24).dp)
                                .size(7.dp)
                                .graphicsLayer { translationY = artworkPhase * 5.dp.toPx() }
                                .background(Color(0xFF8DE084), CircleShape)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    NeonAudioVisualizer(
                        controller = controller,
                        artworkUrl = track.coverUrl,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Title + Artist Left, Lyrics & Like Rounded Square Buttons Right (exact layout + slide meta + heart burst)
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
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = t.artist,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 14.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                Row(
                                    modifier = Modifier.padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (t.language.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(Color(0xFF2A243D))
                                                .border(1.dp, Color(0x33C9BEFF), RoundedCornerShape(50))
                                                .padding(horizontal = 9.dp, vertical = 3.dp)
                                        ) {
                                            Text(t.language, color = Color(0xFFC9BEFF), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    if (t.releaseYear.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .padding(horizontal = 9.dp, vertical = 3.dp)
                                        ) {
                                            Text(t.releaseYear, color = Color.White.copy(alpha = 0.80f), fontSize = 10.5.sp)
                                        }
                                    }
                                    if (controller.currentQueueOrigin == Origin.AUTOPLAY) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(Color(0xFF2C2147))
                                                .border(1.dp, Color(0x4DC9BEFF), RoundedCornerShape(50))
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = Color(0xFFC9BEFF),
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "Autoplay",
                                                color = Color(0xFFDFD7FF),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                if (controller.currentQueueOrigin == Origin.AUTOPLAY && controller.currentAutoplayReasons.isNotEmpty()) {
                                    Text(
                                        text = controller.currentAutoplayReasons.joinToString(" · "),
                                        color = Color(0xFFC9BEFF).copy(alpha = 0.88f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF23202A))
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .clickable { activeModalView = "lyrics" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Subtitles, "Lyrics", tint = Color(0xFFDFD7FF), modifier = Modifier.size(20.dp))
                            }

                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (liked) Color(0xFF331B26) else Color(0xFF23202A))
                                    .border(
                                        1.dp,
                                        if (liked) Color(0x66F43F5E) else Color.White.copy(alpha = 0.08f),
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
                                    tint = if (liked) Color(0xFFF43F5E) else Color.White.copy(alpha = 0.85f),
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
                        Text(controller.errorMessage!!, color = Color(0xFFFCA5A5), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Elevated Control Deck Card (#1D1B22) — Exact Layout + Luminous Beautification
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF221F29), Color(0xFF1A1721))
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(28.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top Deck Row: Wide Morphing Purple Play/Pause Pill/RoundedRect + Scallop Next Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(66.dp)
                                    .clip(RoundedCornerShape(playShapeRadius))
                                    .background(
                                        Brush.horizontalGradient(
                                            if (controller.isPlaying) {
                                                listOf(Color(0xFF6B52D8), Color(0xFF533DB2))
                                            } else {
                                                listOf(Color(0xFF5E46C4), Color(0xFF4B37A3))
                                            }
                                        )
                                    )
                                    .border(1.dp, Color(0x44DFD7FF), RoundedCornerShape(playShapeRadius))
                                    .clickable { controller.togglePlayPause() },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (controller.isBuffering) {
                                    CircularProgressIndicator(
                                        color = Color(0xFFDFD7FF),
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Loading", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    AnimatedContent(
                                        targetState = controller.isPlaying,
                                        transitionSpec = {
                                            (scaleIn(tween(180), initialScale = 0.7f) + fadeIn(tween(150))) togetherWith
                                                (scaleOut(tween(140), targetScale = 0.7f) + fadeOut(tween(120)))
                                        },
                                        label = "playIconTextMorph"
                                    ) { playing ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = "Play/Pause",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (playing) "Pause" else "Play",
                                                color = Color.White,
                                                fontSize = 19.sp,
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
                                containerColor = Color(0xFF34303D),
                                iconTint = Color.White
                            )
                        }

                        // Bottom Deck Row: Scallop Prev Button + Progress Scrubber
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                                containerColor = Color(0xFF34303D),
                                iconTint = Color.White
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                val total = controller.durationMs.coerceAtLeast(1L).toFloat()
                                val pos = controller.currentPosMs.coerceIn(0L, controller.durationMs.coerceAtLeast(1L)).toFloat()
                                Slider(
                                    value = pos,
                                    onValueChange = { controller.seekTo(it.toLong()) },
                                    valueRange = 0f..total,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color(0xFFC9BEFF),
                                        activeTrackColor = Color(0xFFC9BEFF),
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    )
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(formatAudioMs(controller.currentPosMs), color = RhythmSubText, fontSize = 11.sp)
                                    Text(formatAudioMs(controller.durationMs), color = RhythmSubText, fontSize = 11.sp)
                                }
                            }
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
                                .background(if (audioOutput.third) Color(0xFF233320) else Color(0xFF1D1B22))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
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
                                color = if (audioOutput.third) Color(0xFFCFF8C9) else Color.White.copy(alpha = 0.88f),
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
                                .background(Color(0xFF1D1B22))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                                .clickable { activeModalView = "queue" }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(Icons.Rounded.PlaylistPlay, null, tint = Color(0xFFC9BEFF), modifier = Modifier.size(18.dp))
                            Text(
                                text = "Queue ${if (controller.queue.isNotEmpty()) "${qIdx + 1}/${controller.queue.size}" else "0/0"}",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    // Full-Screen Material Emerald Lyrics Studio exact like MusicLyricsModal.tsx (even more beautiful)
    if (activeModalView == "lyrics") {
        Dialog(
            onDismissRequest = { activeModalView = "player" },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            MusicLyricsOverlay(
                controller = controller,
                audioOutput = audioOutput,
                onBackToPlayer = { activeModalView = "player" },
                onOpenQuality = { activeModalView = "quality" },
                onOpenQueue = { activeModalView = "queue" }
            )
        }
    }
}

@Composable
private fun MusicLyricsOverlay(
    controller: MusicPlayerController,
    audioOutput: Triple<String, String, Boolean>,
    onBackToPlayer: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenQueue: () -> Unit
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
            try {
                lyricsListState.animateScrollToItem(
                    index = (activeLineIdx - 2).coerceAtLeast(0),
                    scrollOffset = 0
                )
            } catch (_: Exception) {
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101211))
            .systemBarsPadding()
    ) {
        // Preserve the full-screen layout while tightening fixed controls on short displays.
        val compactLyricsLayout = maxHeight < 760.dp
        // Flower-Clipped Background Cover Silhouette + Radial Emerald-Dark Vignette
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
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
                                Color(0x228DE084),
                                Color(0xB8101211),
                                Color(0xFA101211)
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
                            .background(Color(0xFF242725))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                            .clickable { onBackToPlayer() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Player", tint = Color.White, modifier = Modifier.size(21.dp))
                    }
                    Text(
                        text = "Lyrics",
                            color = Color.White,
                            fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 112.dp)) {
                        Text(
                            text = "Now Playing",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = track.album.ifBlank { track.title },
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 40.dp else 44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF3A7D25))
                            .border(1.dp, Color(0x668DE084), CircleShape)
                            .clickable {
                                onBackToPlayer()
                                onOpenQuality()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Info, "Audio Details", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Centered Synced Karaoke Lyrics Flow
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = if (compactLyricsLayout) 4.dp else 8.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    controller.lyricsLoading -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = Color(0xFF8DE084), strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                            Text("Loading lyrics...", color = Color.White.copy(alpha = 0.65f), fontSize = 12.5.sp)
                        }
                    }

                    lines.isNotEmpty() -> {
                        LazyColumn(
                            state = lyricsListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = if (compactLyricsLayout) 16.dp else 52.dp, horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(if (compactLyricsLayout) 9.dp else 20.dp)
                        ) {
                            itemsIndexed(lines, key = { idx, ln -> "${ln.timeMs}-$idx" }) { idx, line ->
                                val isActive = idx == activeLineIdx
                                val isNear = activeLineIdx >= 0 && kotlin.math.abs(idx - activeLineIdx) == 1
                                val lineAlpha by animateFloatAsState(
                                    targetValue = when {
                                        isActive -> 1f
                                        isNear -> 0.56f
                                        else -> 0.36f
                                    },
                                    animationSpec = tween(220),
                                    label = "lyricAlpha"
                                )
                                val lineScale by animateFloatAsState(
                                    targetValue = if (isActive) 1.05f else 1f,
                                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 320f),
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
                                        }
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                        )
                                        .border(
                                            width = 0.dp,
                                            color = Color.Transparent,
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .clickable { controller.seekTo(line.timeMs.coerceAtLeast(0L)) }
                                        .padding(vertical = if (isActive) 12.dp else 4.dp, horizontal = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = styledLine,
                                        color = Color.White,
                                        fontSize = if (isActive) { if (compactLyricsLayout) 20.sp else 22.5.sp } else 18.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                        lineHeight = if (isActive) { if (compactLyricsLayout) 26.sp else 30.sp } else 24.sp,
                                        textAlign = TextAlign.Center
                                    )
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
                            Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFF8DE084).copy(alpha = 0.65f), modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = lyricsData?.plainLyrics ?: "Lyrics are not available for this track yet.",
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 16.5.sp,
                                lineHeight = 26.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Bottom Material Emerald Controls Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (compactLyricsLayout) 2.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactLyricsLayout) 6.dp else 14.dp)
            ) {
                WavyEmeraldProgressBar(
                    isPlaying = controller.isPlaying,
                    currentPosMs = controller.currentPosMs,
                    durationMs = controller.durationMs,
                    onSeekTo = { controller.seekTo(it) }
                )

                // 5-Button Playback Dock (#1C1E1C, 32dp radius)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(32.dp))
                        .background(Color(0xFF1C1E1C))
                        .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(32.dp))
                        .padding(if (compactLyricsLayout) 7.dp else 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Lime #D7E56C Previous
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 48.dp else 54.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFD7E56C))
                            .clickable { controller.playPrevious() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color(0xFF14170C), modifier = Modifier.size(26.dp))
                    }

                    // 2. #282B28 -10s Rewind
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 44.dp else 48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF282B28))
                            .clickable {
                                rewTapCount++
                                controller.skipBy(-10_000L)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10s",
                            tint = Color.White,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer { rotationZ = rewAngle }
                        )
                    }

                    // 3. Morphing #8DE084 Play/Pause
                    Box(
                        modifier = Modifier
                            .width(if (compactLyricsLayout) 72.dp else 84.dp)
                            .height(if (compactLyricsLayout) 48.dp else 54.dp)
                            .clip(RoundedCornerShape(emeraldPlayRadius))
                            .background(Color(0xFF8DE084))
                            .clickable { controller.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = controller.isPlaying,
                            transitionSpec = {
                                (scaleIn(tween(160), initialScale = 0.6f) + fadeIn(tween(140))) togetherWith
                                    (scaleOut(tween(130), targetScale = 0.6f) + fadeOut(tween(110)))
                            },
                            label = "emeraldPlayIcon"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = Color(0xFF0D1A0B),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // 4. #282B28 +10s Forward
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 44.dp else 48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF282B28))
                            .clickable {
                                fwdTapCount++
                                controller.skipBy(10_000L)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10s",
                            tint = Color.White,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer { rotationZ = fwdAngle }
                        )
                    }

                    // 5. Lime #D7E56C Next
                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 48.dp else 54.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFD7E56C))
                            .clickable { controller.playNext() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SkipNext, "Next", tint = Color(0xFF14170C), modifier = Modifier.size(26.dp))
                    }
                }

                // Secondary Row: Shuffle | Bright #ECEEE9 Close Lyrics | Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(if (compactLyricsLayout) 36.dp else 42.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (controller.isShuffled) Color(0xFF2C4B24) else Color(0xFF232623))
                            .border(
                                1.dp,
                                if (controller.isShuffled) Color(0x668DE084) else Color.Transparent,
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
                            tint = if (controller.isShuffled) Color(0xFFB7F2AC) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Shuffle",
                            color = if (controller.isShuffled) Color(0xFFB7F2AC) else Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.width(if (compactLyricsLayout) 8.dp else 14.dp))

                    Box(
                        modifier = Modifier
                            .size(if (compactLyricsLayout) 44.dp else 48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFECEEE9))
                            .clickable { onBackToPlayer() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Subtitles, "Close Lyrics", tint = Color(0xFF121411), modifier = Modifier.size(21.dp))
                    }

                    Spacer(modifier = Modifier.width(if (compactLyricsLayout) 8.dp else 14.dp))

                    val repActive = controller.repeatMode != "off"
                    Row(
                        modifier = Modifier
                            .height(if (compactLyricsLayout) 36.dp else 42.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (repActive) Color(0xFF2C4B24) else Color(0xFF232623))
                            .border(
                                1.dp,
                                if (repActive) Color(0x668DE084) else Color.Transparent,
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
                            tint = if (repActive) Color(0xFFB7F2AC) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = repeatAngle }
                        )
                        Text(
                            text = if (controller.repeatMode == "one") "Repeat 1" else "Repeat",
                            color = if (repActive) Color(0xFFB7F2AC) else Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Bottom 2 Deep-Green (#2C621D) Action Pills: Audio Output & Queue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF2C621D))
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
                                    .background(Color(0xFFA5EB9B)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (audioOutput.first) {
                                        "bt" -> Icons.Rounded.Bluetooth
                                        "wired" -> Icons.Rounded.Headphones
                                        else -> Icons.Rounded.Speaker
                                    },
                                    contentDescription = null,
                                    tint = Color(0xFF11240C),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = audioOutput.second,
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (audioOutput.third) "Connected" else "${controller.audioQuality} kbps Master",
                                    color = Color(0xFFCFF8C9),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                    }

                    val qIdx = controller.queue.indexOfFirst { it.id == track.id }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF2C621D))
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
                                    .background(Color(0xFFA5EB9B)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlaylistPlay, null, tint = Color(0xFF11240C), modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Queue", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(
                                    text = if (controller.queue.isNotEmpty()) "${qIdx + 1} of ${controller.queue.size}" else "Empty",
                                    color = Color(0xFFCFF8C9),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WavyEmeraldProgressBar(
    isPlaying: Boolean,
    currentPosMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (currentPosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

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
                .background(Color(0xFF1C3D17))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = formatAudioMs(currentPosMs),
                color = Color(0xFF9BE88D),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }

        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onSeekTo((ratio * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val ratio = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onSeekTo((ratio * safeDuration).toLong())
                    }
                }
        ) {
            val w = size.width
            val cy = size.height / 2f
            val thumbX = (w * fraction).coerceIn(0f, w)

            // Remaining inactive track (#3C403D)
            if (thumbX < w) {
                drawLine(
                    color = Color(0xFF3C403D),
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
                        color = Color(0xFF8DE084),
                        style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // Glowing #8DE084 Thumb dot
            drawCircle(
                color = Color(0x558DE084),
                radius = 10.dp.toPx(),
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = Color(0xFF8DE084),
                radius = 7.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1C3D17))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = formatAudioMs(durationMs),
                color = Color(0xFF9BE88D),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

private fun formatAudioMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "$m:${s.toString().padStart(2, '0')}"
}
