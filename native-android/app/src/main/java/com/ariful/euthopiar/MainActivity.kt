package com.ariful.euthopiar

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage

private val Night = Color(0xFF07090E)
private val Panel = Color(0xFF101422)
private val Muted = Color(0xFF9AA3B2)
private val Accent = Color(0xFFE50914)

private data class Film(
    val id: String,
    val title: String,
    val type: String,
    val year: String,
    val poster: String,
    val backdrop: String,
    val overview: String,
)

// Temporary visual fixtures let the native shell run before the backend catalog API is mapped.
private val previewFilms = listOf(
    Film("1311031", "Demon Slayer: Infinity Castle", "Movie", "2025", "https://image.tmdb.org/t/p/w500/fWVSwgjpT2D78VUh6X8UBd2rorW.jpg", "https://image.tmdb.org/t/p/w1280/1RgPyOhN4DRs225BGTlHJqCudII.jpg", "A new chapter in the Demon Slayer story."),
    Film("1003596", "Avengers: Doomsday", "Movie", "2026", "https://image.tmdb.org/t/p/w500/1zqWkLwC1zLBBBtIWzmkmWeMWnT.jpg", "https://image.tmdb.org/t/p/w1280/rObL4of4eFA8yWaN9pRFo9aOVNi.jpg", "Explore the latest cinematic releases and continue to the details screen."),
    Film("1399", "Game of Thrones", "Series", "2011", "https://image.tmdb.org/t/p/w500/1XS1ોટ?", "https://image.tmdb.org/t/p/w1280/2OMB0ynKlyIenMJWI2Dy9IWT4c.jpg", "A fantasy series of rival houses, shifting alliances, and a struggle for power."),
    Film("1396", "Breaking Bad", "Series", "2008", "https://image.tmdb.org/t/p/w500/ggFHVNu6YYI5L9pCfOacjizRGt.jpg", "https://image.tmdb.org/t/p/w1280/tsW2Aluwji93E8M99yoobw5OAN.jpg", "A chemistry teacher's life changes after a terminal diagnosis."),
    Film("76341", "The Rookie", "Series", "2018", "https://image.tmdb.org/t/p/w500/8A7eq6Wb6J6ZK9J5Z.jpg", "https://image.tmdb.org/t/p/w1280/1M6bU3sYy8nD4Vxqg.jpg", "A new beginning brings unexpected challenges."),
)

private data class Tab(val label: String, val icon: ImageVector)
private val tabs = listOf(
    Tab("Home", Icons.Default.Home),
    Tab("Search", Icons.Default.Search),
    Tab("Movies", Icons.Default.Movie),
    Tab("TV", Icons.Default.Tv),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7, 9, 14)
        window.navigationBarColor = android.graphics.Color.rgb(7, 9, 14)
        setContent { EuthopiarApp() }
    }
}

@Composable
private fun EuthopiarApp() {
    var selectedTab by remember { mutableStateOf("Home") }
    var selectedFilm by remember { mutableStateOf<Film?>(null) }
    var showPlayer by remember { mutableStateOf(false) }
    var streamUrl by remember { mutableStateOf("") }

    BackHandler(enabled = showPlayer || selectedFilm != null) {
        if (showPlayer) showPlayer = false else selectedFilm = null
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Night) {
        if (showPlayer) {
            NativePlayerScreen(
                url = streamUrl,
                onUrlChange = { streamUrl = it },
                onBack = { showPlayer = false },
            )
        } else if (selectedFilm != null) {
            DetailsScreen(
                film = selectedFilm!!,
                onBack = { selectedFilm = null },
                onPlay = { showPlayer = true },
            )
        } else {
            Scaffold(
                containerColor = Night,
                contentWindowInsets = WindowInsets.statusBars.union(WindowInsets.navigationBars),
                bottomBar = {
                    NavigationBar(containerColor = Color(0xFF0D1220), tonalElevation = 0.dp) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab.label,
                                onClick = { selectedTab = tab.label },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Night,
                                    selectedTextColor = Color.White,
                                    indicatorColor = Color.White,
                                    unselectedIconColor = Muted,
                                    unselectedTextColor = Muted,
                                ),
                            )
                        }
                    }
                },
            ) { padding ->
                when (selectedTab) {
                    "Search" -> SearchScreen(padding, onSelect = { selectedFilm = it })
                    "Movies" -> CatalogScreen("Movies", previewFilms.filter { it.type == "Movie" }, padding) { selectedFilm = it }
                    "TV" -> CatalogScreen("TV Series", previewFilms.filter { it.type == "Series" }, padding) { selectedFilm = it }
                    else -> HomeScreen(padding, onSelect = { selectedFilm = it })
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(padding: PaddingValues, onSelect: (Film) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item { Hero(film = previewFilms.first(), onSelect = onSelect) }
        item { FilmRow("Trending Now", previewFilms, onSelect) }
        item { FilmRow("Popular TV", previewFilms.filter { it.type == "Series" }, onSelect) }
        item {
            Text(
                "Native Android preview · catalog data hookup is the next step",
                color = Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        }
    }
}

@Composable
private fun Hero(film: Film, onSelect: (Film) -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().height(440.dp)) {
        AsyncImage(
            model = film.backdrop,
            contentDescription = film.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x22000000), Night.copy(alpha = 0.18f), Night))
            )
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("EUTHOPIAR  ·  FEATURED", color = Color.White.copy(alpha = .8f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text(film.title, color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold)
            Text("${film.year}  ·  ${film.type}  ·  Cinematic collection", color = Muted, fontSize = 12.sp)
            Button(
                onClick = { onSelect(film) },
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Explore title", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FilmRow(title: String, films: List<Film>, onSelect: (Film) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 18.dp)) {
            films.forEach { FilmPoster(it, onSelect) }
        }
    }
}

@Composable
private fun FilmPoster(film: Film, onSelect: (Film) -> Unit) {
    Column(
        modifier = Modifier.width(132.dp).clickable { onSelect(film) },
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        AsyncImage(
            model = film.poster,
            contentDescription = film.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp)).background(Panel),
        )
        Text(film.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${film.year}  ·  ${film.type}", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun CatalogScreen(title: String, films: List<Film>, padding: PaddingValues, onSelect: (Film) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(title.uppercase(), color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(6.dp))
            Text("Discover your next favorite", color = Muted, fontSize = 13.sp)
        }
        items(films) { FilmPoster(film = it, onSelect = onSelect) }
        item { Text("Preview titles only — live catalog integration is pending.", color = Muted, fontSize = 11.sp) }
    }
}

@Composable
private fun SearchScreen(padding: PaddingValues, onSelect: (Film) -> Unit) {
    var query by remember { mutableStateOf("") }
    val results = previewFilms.filter { it.title.contains(query, ignoreCase = true) }
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 22.dp)) {
        Text("Search", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).padding(horizontal = 14.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = Muted)
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = androidx.compose.ui כמ? 
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text("Search movies and series", color = Muted, fontSize = 14.sp)
                    inner()
                },
            )
        }
        Spacer(Modifier.height(20.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(results) { FilmPoster(it, onSelect) }
            if (results.isEmpty()) item { Text("No preview matches. Live search will be connected to the catalog API.", color = Muted, fontSize = 13.sp) }
        }
    }
}

@Composable
private fun DetailsScreen(film: Film, onBack: () -> Unit, onPlay: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(380.dp)) {
                AsyncImage(film.backdrop, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Night))))
                Surface(
                    modifier = Modifier.padding(start = 16.dp, top = 42.dp).size(42.dp).clickable { onBack() },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = .65f),
                ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White) } }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(film.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text("${film.year}  ·  ${film.type}  ·  TMDB ${film.id}", color = Muted, fontSize = 12.sp)
                Text(film.overview, color = Color(0xFFD2D6DF), fontSize = 14.sp, lineHeight = 21.sp)
                Button(onClick = onPlay, colors = ButtonDefaults.buttonColors(containerColor = Accent), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Open native player", fontWeight = FontWeight.Bold)
                }
                Text("To play a title, provide a stream URL from a source you are authorized to use.", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun NativePlayerScreen(url: String, onUrlChange: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var submittedUrl by remember { mutableStateOf("") }
    val player = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(player) {
        onDispose { player.release() }
    }
    DisposableEffect(submittedUrl) {
        if (submittedUrl.isNotBlank()) {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(submittedUrl.trim())))
            player.prepare()
            player.playWhenReady = true
        }
        onDispose { }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable { onBack() })
            Spacer(Modifier.width(14.dp))
            Text("EUTHOPIAR PLAYER", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        }
        AndroidView(
            factory = { viewContext -> PlayerView(viewContext).apply { this.player = player; useController = true } },
            modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black),
            update = { it.player = player },
        )
        Column(Modifier.fillMaxWidth().background(Panel).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Authorized stream URL", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            BasicTextField(
                value = url,
                onValueChange = onUrlChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth().background(Night, RoundedCornerShape(10.dp)).padding(13.dp),
                decorationBox = { inner ->
                    if (url.isEmpty()) Text("https://…/video.m3u8", color = Muted, fontSize = 13.sp)
                    inner()
                },
            )
            Button(
                onClick = { submittedUrl = url },
                enabled = url.startsWith("https://") || url.startsWith("http://"),
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
                shape = RoundedCornerShape(10.dp),
            ) { Text("Play stream") }
        }
    }
}
