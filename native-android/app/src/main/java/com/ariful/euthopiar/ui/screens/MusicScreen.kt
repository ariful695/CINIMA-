package com.ariful.euthopiar.ui.screens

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
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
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
import com.ariful.euthopiar.data.FlixMusicDiscover
import com.ariful.euthopiar.data.MusicAlbum
import com.ariful.euthopiar.data.MusicArtist
import com.ariful.euthopiar.data.MusicTrack
import com.ariful.euthopiar.ui.components.EqualizerBars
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
    onToggleLike: (MusicTrack) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val context = LocalContext.current
    var musicSubView by remember { mutableStateOf("home") } // home | library | search
    var songs by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var serverRecent by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var albums by remember { mutableStateOf<List<MusicAlbum>>(emptyList()) }
    var artists by remember { mutableStateOf<List<MusicArtist>>(emptyList()) }
    var flixDiscover by remember { mutableStateOf(FlixMusicDiscover()) }
    var flixTab by remember { mutableStateOf("top") } // top | trending | audius | playlists
    var showAllAlbums by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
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

    LaunchedEffect(searchQuery, musicSubView) {
        if (musicSubView != "search") return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.isBlank()) {
            searchResults = emptyList()
            return@LaunchedEffect
        }
        delay(320L)
        loading = true
        searchResults = repository.searchMusic(q)
        loading = false
    }

    val heroTracks = remember(songs, flixDiscover) {
        (songs.ifEmpty { flixDiscover.topTracks }).take(6)
    }

    val recentlyPlayedList = remember(controller.recentTracks, serverRecent, songs) {
        (controller.recentTracks + serverRecent + songs).distinctBy { it.id }.take(12)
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
            if (musicSubView == "search") {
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
                if (loading && list.isEmpty()) {
                    items(5) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(64.dp)
                        )
                    }
                } else {
                    items(list, key = { "ms-${it.id}" }) { track ->
                        MusicTrackRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = likedTracks.any { it.id == track.id },
                            onClick = { controller.playTrack(track, list) },
                            onToggleLike = { onToggleLike(track) }
                        )
                    }
                }
            } else if (musicSubView == "library") {
                item(key = "libHeader") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Liked Songs",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${likedTracks.size} saved track${if (likedTracks.size == 1) "" else "s"}",
                                color = RhythmSubText,
                                fontSize = 12.sp
                            )
                        }
                        if (likedTracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(AvoColors.MusicLavender)
                                    .clickable { controller.playTrack(likedTracks.first(), likedTracks) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = AvoColors.MusicLavenderText, modifier = Modifier.size(16.dp))
                                Text("Play All", color = AvoColors.MusicLavenderText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (likedTracks.isEmpty()) {
                    item(key = "emptyLib") {
                        Text(
                            text = "Tap the heart icon on any track to build your Rhythm library.",
                            color = RhythmSubText,
                            fontSize = 13.5.sp,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    items(likedTracks, key = { "lib-${it.id}" }) { track ->
                        MusicTrackRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = true,
                            onClick = { controller.playTrack(track, likedTracks) },
                            onToggleLike = { onToggleLike(track) }
                        )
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
                                        musicSubView = "search"
                                        searchQuery = "${album.title} ${album.artist}"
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
                                            musicSubView = "search"
                                            searchQuery = artist.name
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
                                        MusicTrackRow(
                                            track = track,
                                            isCurrent = controller.currentTrack?.id == track.id,
                                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                                            isLiked = likedTracks.any { it.id == track.id },
                                            onClick = { controller.playTrack(track, flixTracks) },
                                            onToggleLike = { onToggleLike(track) }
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
                        MusicTrackRow(
                            track = track,
                            isCurrent = controller.currentTrack?.id == track.id,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = likedTracks.any { it.id == track.id },
                            onClick = { controller.playTrack(track, songs) },
                            onToggleLike = { onToggleLike(track) }
                        )
                    }
                }
            }
        }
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
                    Text("Up Next Queue (${controller.queue.size})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Icon(
                        Icons.Rounded.Close,
                        "Close",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp).clickable { showQueueSheet = false }
                    )
                }
                if (controller.queue.isEmpty()) {
                    Text("Your playback queue is empty.", color = RhythmSubText, fontSize = 13.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(controller.queue, key = { "q-${it.id}" }) { t ->
                            val active = controller.currentTrack?.id == t.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) Color(0xFF28213B) else RhythmCardBg)
                                    .clickable { controller.playTrack(t, controller.queue) }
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
                                    Text(t.title, color = if (active) RhythmLavenderSoft else Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artist, color = RhythmSubText, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (active && controller.isPlaying) {
                                    EqualizerBars(color = RhythmLavenderSoft)
                                } else {
                                    Icon(
                                        Icons.Rounded.Close,
                                        "Remove",
                                        tint = RhythmSubText,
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
private fun MusicTrackRow(
    track: MusicTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit
) {
    val context = LocalContext.current
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.97f)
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
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                text = "${track.artist} · ${track.durationFormatted}",
                color = RhythmSubText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Like",
            tint = if (isLiked) Color(0xFFF43F5E) else RhythmSubText,
            modifier = Modifier
                .size(22.dp)
                .clickable { onToggleLike() }
        )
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
fun MusicMiniPlayerBar(
    controller: MusicPlayerController,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = controller.currentTrack ?: return
    val context = LocalContext.current
    val progress = if (controller.durationMs > 0L) {
        (controller.currentPosMs.toFloat() / controller.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val btnRadius by animateDpAsState(
        targetValue = if (controller.isPlaying) 10.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 360f),
        label = "miniRadius"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xF7211D2D))
            .border(1.dp, Color(0x45DFD7FF), RoundedCornerShape(18.dp))
            .clickable { onOpenSheet() }
    ) {
        // Progress strip at top edge matching MusicMiniPlayer.tsx
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(Brush.horizontalGradient(listOf(AvoColors.MusicPurple, AvoColors.MusicLavender)))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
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
                    color = AvoColors.MusicLavender,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (controller.isPlaying) {
                EqualizerBars(color = RhythmLavenderSoft, modifier = Modifier.padding(end = 2.dp))
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(btnRadius))
                    .background(AvoColors.MusicPurple)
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
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = Color.White,
                modifier = Modifier
                    .size(26.dp)
                    .clickable { controller.playNext() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicNowPlayingSheet(
    controller: MusicPlayerController,
    likedTracks: List<MusicTrack>,
    onToggleLike: (MusicTrack) -> Unit,
    onDismiss: () -> Unit
) {
    val track = controller.currentTrack ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val liked = likedTracks.any { it.id == track.id }
    val scroll = rememberScrollState()
    var activeModalView by remember { mutableStateOf("player") } // player | lyrics | queue

    val artScale by animateFloatAsState(
        targetValue = if (controller.isPlaying) 1f else 0.93f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 260f),
        label = "peanutScale"
    )
    val playShapeRadius by animateDpAsState(
        targetValue = if (controller.isPlaying) 20.dp else 34.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 320f),
        label = "playCornerMorph"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14111D),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Close",
                    tint = Color.White,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable { onDismiss() }
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AvoColors.MusicCapsule)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf("player" to "Player", "lyrics" to "Lyrics", "queue" to "Queue").forEach { (id, lbl) ->
                        val active = activeModalView == id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) AvoColors.MusicPurple else Color.Transparent)
                                .clickable { activeModalView = id }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = lbl,
                                color = if (active) Color.White else RhythmSubText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Icon(
                    imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (liked) Color(0xFFF43F5E) else Color.White,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable { onToggleLike(track) }
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            if (activeModalView == "lyrics") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(track.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(track.artist, color = RhythmLavenderSoft, fontSize = 12.5.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = controller.lyrics ?: "No synced lyrics found for this track yet.",
                        color = if (controller.lyrics != null) Color(0xFFE2E8F0) else RhythmSubText,
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                }
            } else if (activeModalView == "queue") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    controller.queue.forEach { t ->
                        val active = controller.currentTrack?.id == t.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) Color(0xFF28213B) else RhythmCardBg)
                                .clickable { controller.playTrack(t, controller.queue) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(t.coverUrl).crossfade(true).build(),
                                contentDescription = t.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(42.dp).clip(ScallopCookieShape(10))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.title, color = if (active) RhythmLavenderSoft else Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.artist, color = RhythmSubText, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (active && controller.isPlaying) {
                                EqualizerBars(color = RhythmLavenderSoft)
                            }
                        }
                    }
                }
            } else {
                // Peanut Double-Stadium Cover Art with glow
                Box(
                    modifier = Modifier
                        .size(256.dp)
                        .graphicsLayer {
                            scaleX = artScale
                            scaleY = artScale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(240.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(AvoColors.MusicPurple.copy(alpha = 0.42f), Color.Transparent)
                                )
                            )
                    )
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(244.dp)
                            .clip(PeanutDoubleShape)
                            .background(AvoColors.MusicCapsule)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = track.artist,
                    color = AvoColors.MusicLavender,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )

                if (!controller.errorMessage.isNullOrBlank()) {
                    Text(controller.errorMessage!!, color = Color(0xFFFCA5A5), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }

                val total = controller.durationMs.coerceAtLeast(1L).toFloat()
                val pos = controller.currentPosMs.coerceIn(0L, controller.durationMs.coerceAtLeast(1L)).toFloat()
                Slider(
                    value = pos,
                    onValueChange = { controller.seekTo(it.toLong()) },
                    valueRange = 0f..total,
                    colors = SliderDefaults.colors(
                        thumbColor = AvoColors.MusicLavender,
                        activeTrackColor = AvoColors.MusicPurple,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.padding(top = 14.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatAudioMs(controller.currentPosMs), color = RhythmSubText, fontSize = 11.5.sp)
                    Text(formatAudioMs(controller.durationMs), color = RhythmSubText, fontSize = 11.5.sp)
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Scallop Action Controls Row: Shuffle · Scallop Prev · Morphing Play/Pause · Scallop Next · Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (controller.isShuffled) AvoColors.MusicLavender else RhythmSubText,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { controller.toggleShuffle() }
                    )

                    ScallopActionButton(
                        icon = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        rotateDirection = -1f,
                        onClick = { controller.playPrevious() }
                    )

                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .clip(RoundedCornerShape(playShapeRadius))
                            .background(AvoColors.MusicLavender)
                            .clickable { controller.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (controller.isBuffering) {
                            CircularProgressIndicator(
                                color = AvoColors.MusicLavenderText,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = AvoColors.MusicLavenderText,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    ScallopActionButton(
                        icon = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        rotateDirection = 1f,
                        onClick = { controller.playNext() }
                    )

                    Icon(
                        imageVector = if (controller.repeatMode == "one") Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (controller.repeatMode != "off") AvoColors.MusicLavender else RhythmSubText,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { controller.toggleRepeat() }
                    )
                }

                if (!controller.lyrics.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable { activeModalView = "lyrics" }
                            .padding(16.dp)
                    ) {
                        Text("Lyrics", color = AvoColors.MusicLavender, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(controller.lyrics!!, color = Color(0xFFE2E8F0), fontSize = 13.sp, lineHeight = 20.sp, maxLines = 10, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(modifier = Modifier.height(30.dp))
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
