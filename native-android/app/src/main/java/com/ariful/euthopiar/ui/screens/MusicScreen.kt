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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.ariful.euthopiar.data.MusicAlbum
import com.ariful.euthopiar.data.MusicArtist
import com.ariful.euthopiar.data.MusicTrack
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.theme.AvoColors
import kotlinx.coroutines.delay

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
    var albums by remember { mutableStateOf<List<MusicAlbum>>(emptyList()) }
    var artists by remember { mutableStateOf<List<MusicArtist>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        loading = true
        val data = repository.getMusicTrending()
        songs = data.songs
        albums = data.albums
        artists = data.artists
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AvoColors.MusicCanvas)
    ) {
        // Exact Rhythm Top Capsule Header (#1C1A22 + #5842B8 active pill + #DFD7FF Search Circle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF5100E14))
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple("home", "Home", Icons.Rounded.Home),
                        Triple("library", "Library", Icons.Rounded.LibraryMusic)
                    ).forEach { (id, label, icon) ->
                        val active = musicSubView == id
                        Row(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (active) AvoColors.MusicPurple else Color.Transparent)
                                .clickable { musicSubView = id }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(icon, null, tint = Color.White, modifier = Modifier.size(17.dp))
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (musicSubView == "search") AvoColors.MusicPurple else AvoColors.MusicLavender)
                        .clickable { musicSubView = "search" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search Music",
                        tint = if (musicSubView == "search") Color.White else AvoColors.MusicLavenderText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (controller.currentTrack != null) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF4B3D96))
                        .clickable { onOpenNowPlaying() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MusicNote, "Now Playing", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 175.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (musicSubView == "search") {
                item(key = "musicSearchBar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AvoColors.MusicCapsule)
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = AvoColors.TextSecondary)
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
                items(list, key = { "ms-${it.id}" }) { track ->
                    MusicTrackRow(
                        track = track,
                        isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                        isLiked = likedTracks.any { it.id == track.id },
                        onClick = { controller.playTrack(track, list) },
                        onToggleLike = { onToggleLike(track) }
                    )
                }
            } else if (musicSubView == "library") {
                item(key = "libHeader") {
                    Text(
                        text = "Liked Songs (${likedTracks.size})",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                if (likedTracks.isEmpty()) {
                    item(key = "emptyLib") {
                        Text(
                            text = "Tap the heart icon on any track to build your Rhythm library.",
                            color = AvoColors.TextSecondary,
                            fontSize = 13.5.sp,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    items(likedTracks, key = { "lib-${it.id}" }) { track ->
                        MusicTrackRow(
                            track = track,
                            isPlaying = controller.currentTrack?.id == track.id && controller.isPlaying,
                            isLiked = true,
                            onClick = { controller.playTrack(track, likedTracks) },
                            onToggleLike = { onToggleLike(track) }
                        )
                    }
                }
            } else {
                if (albums.isNotEmpty()) {
                    item(key = "albumsHeader") {
                        Text(
                            text = "Featured Albums",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    item(key = "albumsRow") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(albums, key = { it.id }) { album ->
                                Column(
                                    modifier = Modifier
                                        .width(136.dp)
                                        .clickable {
                                            musicSubView = "search"
                                            searchQuery = "${album.title} ${album.artist}"
                                        }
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
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = album.title,
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = album.artist,
                                        color = AvoColors.TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (artists.isNotEmpty()) {
                    item(key = "artistsRow") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Popular Artists",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(artists, key = { it.id }) { artist ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(84.dp)
                                            .clickable {
                                                musicSubView = "search"
                                                searchQuery = artist.name
                                            }
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(artist.imageUrl).crossfade(true).build(),
                                            contentDescription = artist.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(74.dp)
                                                .clip(CircleShape)
                                                .background(AvoColors.MusicCapsule)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = artist.name,
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "trendingSongsTitle") {
                    Text(
                        text = "Trending Songs",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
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
}

@Composable
private fun MusicTrackRow(
    track: MusicTrack,
    isPlaying: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit
) {
    val context = LocalContext.current
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(tapMod)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isPlaying) Color(0xFF28213B) else AvoColors.MusicCapsule)
            .border(
                1.dp,
                if (isPlaying) AvoColors.MusicPurple else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(14.dp)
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
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF100E14))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isPlaying) AvoColors.MusicLavender else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${track.artist} · ${track.durationFormatted}",
                color = AvoColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Like",
            tint = if (isLiked) Color(0xFFF43F5E) else AvoColors.TextSecondary,
            modifier = Modifier
                .size(22.dp)
                .clickable { onToggleLike() }
        )
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(AvoColors.MusicPurple),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xF5211D2D))
            .border(1.dp, Color(0x40DFD7FF), RoundedCornerShape(16.dp))
            .clickable { onOpenSheet() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
        )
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
        if (controller.isBuffering) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Icon(
                imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "Play/Pause",
                tint = Color.White,
                modifier = Modifier
                    .size(30.dp)
                    .clickable { controller.togglePlayPause() }
            )
        }
        Icon(
            imageVector = Icons.Rounded.SkipNext,
            contentDescription = "Next",
            tint = Color.White,
            modifier = Modifier
                .size(28.dp)
                .clickable { controller.playNext() }
        )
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
                .padding(horizontal = 24.dp, vertical = 12.dp),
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
                Text("NOW PLAYING", color = AvoColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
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
            AsyncImage(
                model = ImageRequest.Builder(context).data(track.coverUrl).crossfade(true).build(),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(240.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(AvoColors.MusicCapsule)
            )
            Spacer(modifier = Modifier.height(22.dp))
            Text(track.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
            Text(track.artist, color = AvoColors.MusicLavender, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))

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
                    thumbColor = Color.White,
                    activeTrackColor = AvoColors.MusicPurple,
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                ),
                modifier = Modifier.padding(top = 14.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = Color.White,
                    modifier = Modifier
                        .size(38.dp)
                        .clickable { controller.playPrevious() }
                )
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { controller.togglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    if (controller.isBuffering) {
                        CircularProgressIndicator(color = AvoColors.MusicPurple, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                    } else {
                        Icon(
                            imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF100E14),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier
                        .size(38.dp)
                        .clickable { controller.playNext() }
                )
            }

            if (!controller.lyrics.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(16.dp)
                ) {
                    Text("Lyrics", color = AvoColors.MusicLavender, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(controller.lyrics!!, color = Color(0xFFE2E8F0), fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}
