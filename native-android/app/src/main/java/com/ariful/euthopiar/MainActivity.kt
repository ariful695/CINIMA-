package com.ariful.euthopiar

import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.layout.weight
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Night = Color(0xFF07090E)
private val Panel = Color(0xFF101422)
private val Muted = Color(0xFF9AA3B2)
private val Accent = Color(0xFFE50914)
private data class Tab(val label: String, val icon: ImageVector)
private val tabs = listOf(Tab("Home", Icons.Default.Home), Tab("Search", Icons.Default.Search), Tab("Movies", Icons.Default.Movie), Tab("TV", Icons.Default.Tv))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.rgb(7, 9, 14)
        window.navigationBarColor = AndroidColor.rgb(7, 9, 14)
        setContent { EuthopiarApp() }
    }
}

@Composable
private fun EuthopiarApp() {
    var selectedTab by remember { mutableStateOf("Home") }
    var selectedFilm by remember { mutableStateOf<Film?>(null) }
    var showPlayer by remember { mutableStateOf(false) }
    var selectedStream by remember { mutableStateOf<StreamSource?>(null) }
    BackHandler(enabled = showPlayer || selectedFilm != null) {
        if (showPlayer) showPlayer = false else selectedFilm = null
    }
    Surface(Modifier.fillMaxSize(), color = Night) {
        if (showPlayer && selectedStream != null) {
            NativePlayerScreen(selectedStream!!, onBack = { showPlayer = false })
        } else if (selectedFilm != null) {
            DetailsScreen(selectedFilm!!, onBack = { selectedFilm = null }, onPlay = { selectedStream = it; showPlayer = true })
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
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = Night, selectedTextColor = Color.White, indicatorColor = Color.White, unselectedIconColor = Muted, unselectedTextColor = Muted),
                            )
                        }
                    }
                },
            ) { padding ->
                when (selectedTab) {
                    "Search" -> SearchScreen(padding) { selectedFilm = it }
                    "Movies" -> CatalogScreen("Movies", "Movie", padding) { selectedFilm = it }
                    "TV" -> CatalogScreen("TV Series", "Series", padding) { selectedFilm = it }
                    else -> HomeScreen(padding) { selectedFilm = it }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(padding: PaddingValues, onSelect: (Film) -> Unit) {
    var trending by remember { mutableStateOf<List<Film>>(emptyList()) }
    var tv by remember { mutableStateOf<List<Film>>(emptyList()) }
    var top by remember { mutableStateOf<List<Film>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        loading = true
        try {
            val results = kotlinx.coroutines.coroutineScope {
                val a = launch { trending = CatalogApi.trending() }
                val b = launch { tv = CatalogApi.popularTv() }
                val c = launch { top = CatalogApi.topRatedMovies() }
                a.join(); b.join(); c.join()
            }
            if (trending.isEmpty()) trending = CatalogApi.trendingMovies()
        } catch (e: Exception) { error = e.message ?: "Unable to load catalog" }
        loading = false
    }
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        if (loading && trending.isEmpty()) item { LoadingBlock() }
        if (error.isNotBlank() && trending.isEmpty()) item { ErrorBlock(error) }
        if (trending.isNotEmpty()) item { Hero(trending.first(), onSelect) }
        if (trending.isNotEmpty()) item { FilmRow("Trending Today", trending, onSelect) }
        if (top.isNotEmpty()) item { FilmRow("Top Rated", top, onSelect) }
        if (tv.isNotEmpty()) item { FilmRow("Popular TV", tv, onSelect) }
        if (!loading && trending.isEmpty() && error.isBlank()) item { Text("No titles are available right now.", color = Muted, modifier = Modifier.padding(20.dp)) }
    }
}

@Composable
private fun Hero(film: Film, onSelect: (Film) -> Unit) {
    Box(Modifier.fillMaxWidth().height(440.dp)) {
        AsyncImage(film.backdrop.ifBlank { film.poster }, film.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22000000), Night.copy(alpha = .2f), Night))))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("EUTHOPIAR · FEATURED", color = Color.White.copy(alpha = .8f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text(film.title, color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(film.year, film.type, if (film.rating > 0) "★ ${"%.1f".format(film.rating)}" else "").filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 12.sp)
            Button(onClick = { onSelect(film) }, colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Explore title", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FilmRow(title: String, films: List<Film>, onSelect: (Film) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 18.dp)) { films.forEach { FilmPoster(it, onSelect) } }
    }
}

@Composable
private fun FilmPoster(film: Film, onSelect: (Film) -> Unit) {
    Column(Modifier.width(132.dp).clickable { onSelect(film) }, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        AsyncImage(film.poster, film.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp)).background(Panel))
        Text(film.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOf(film.year, film.type).filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun CatalogScreen(title: String, type: String, padding: PaddingValues, onSelect: (Film) -> Unit) {
    var films by remember(type) { mutableStateOf<List<Film>>(emptyList()) }
    var error by remember(type) { mutableStateOf("") }
    var loading by remember(type) { mutableStateOf(true) }
    LaunchedEffect(type) {
        try { films = CatalogApi.discover(type) } catch (e: Exception) { error = e.message ?: "Catalog unavailable" }
        loading = false
    }
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Text(title.uppercase(), color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp); Spacer(Modifier.height(6.dp)); Text("Discover your next favorite", color = Muted, fontSize = 13.sp) }
        if (loading) item { LoadingBlock() }
        if (error.isNotBlank() && films.isEmpty()) item { ErrorBlock(error) }
        items(films) { FilmPoster(it, onSelect) }
        if (!loading && films.isEmpty() && error.isBlank()) item { Text("No titles found.", color = Muted) }
    }
}

@Composable
private fun SearchScreen(padding: PaddingValues, onSelect: (Film) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Film>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var searchJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(query) {
        searchJob?.cancel()
        if (query.trim().isEmpty()) { results = emptyList(); loading = false; error = "" }
        else {
            delay(350)
            loading = true
            error = ""
            try { results = CatalogApi.search(query.trim()) } catch (e: Exception) { error = e.message ?: "Search failed" }
            loading = false
        }
    }
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 22.dp)) {
        Text("Find\nsomething.", color = Color.White, fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).padding(horizontal = 14.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, null, tint = Muted); Spacer(Modifier.width(10.dp))
            BasicTextField(query, { query = it }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp), modifier = Modifier.fillMaxWidth(), decorationBox = { inner -> if (query.isEmpty()) Text("Movies, series, anime", color = Muted, fontSize = 14.sp); inner() })
        }
        Spacer(Modifier.height(20.dp))
        when {
            loading -> LoadingBlock()
            error.isNotBlank() -> ErrorBlock(error)
            query.isBlank() -> Text("Search TMDB's live movie and series catalog.", color = Muted, fontSize = 13.sp)
            results.isEmpty() -> Text("No results found for ‘$query’. ", color = Muted, fontSize = 13.sp)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) { items(results) { FilmPoster(it, onSelect) } }
        }
    }
}

@Composable
private fun DetailsScreen(film: Film, onBack: () -> Unit, onPlay: (StreamSource) -> Unit) {
    var details by remember(film.id, film.type) { mutableStateOf(film) }
    var streams by remember(film.id, film.type) { mutableStateOf<List<StreamSource>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var streamsLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(film.id, film.type) {
        try { details = CatalogApi.details(film) } catch (e: Exception) { error = e.message ?: "Could not load details" }
        loading = false
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(380.dp)) {
                AsyncImage(details.backdrop.ifBlank { details.poster }, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Night))))
                Surface(Modifier.padding(start = 16.dp, top = 42.dp).size(42.dp).clickable { onBack() }, shape = CircleShape, color = Color.Black.copy(alpha = .65f)) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White) } }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(details.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text(listOf(details.year, details.type, if (details.rating > 0) "★ ${"%.1f".format(details.rating)}" else "").filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 12.sp)
                if (loading) CircularProgressIndicator(color = Accent, modifier = Modifier.size(24.dp))
                Text(details.overview.ifBlank { "No synopsis is available." }, color = Color(0xFFD2D6DF), fontSize = 14.sp, lineHeight = 21.sp)
                Button(onClick = {
                    streamsLoading = true; error = ""
                    // Source discovery is performed by the deployed backend; only returned stream candidates are shown.
                    kotlinx.coroutines.MainScope().launch {
                        try { streams = CatalogApi.streams(details); if (streams.isEmpty()) error = "No playable sources returned. Try again later." }
                        catch (e: Exception) { error = e.message ?: "Could not find streams" }
                        streamsLoading = false
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = Accent), shape = RoundedCornerShape(12.dp), enabled = !streamsLoading) {
                    if (streamsLoading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp)) else Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(6.dp)); Text(if (streamsLoading) "Finding sources…" else "Find streams", fontWeight = FontWeight.Bold)
                }
                if (error.isNotBlank()) Text(error, color = Color(0xFFFFB4AB), fontSize = 12.sp)
                streams.forEach { source ->
                    Surface(Modifier.fillMaxWidth().clickable { onPlay(source) }, color = Panel, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(14.dp)) { Text(source.label, color = Color.White, fontWeight = FontWeight.SemiBold); if (source.language.isNotBlank()) Text(source.language, color = Muted, fontSize = 11.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NativePlayerScreen(source: StreamSource, onBack: () -> Unit) {
    val context = LocalContext.current
    val player = remember(source.url) { ExoPlayer.Builder(context).build() }
    androidx.compose.runtime.DisposableEffect(player) { player.setMediaItem(MediaItem.fromUri(source.url)); player.prepare(); player.playWhenReady = true; onDispose { player.release() } }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ArrowBack, "Back", tint = Color.White, modifier = Modifier.clickable { onBack() }); Spacer(Modifier.width(14.dp)); Text(source.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = true } }, modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black), update = { it.player = player })
    }
}

@Composable
private fun LoadingBlock() { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) } }
@Composable
private fun ErrorBlock(message: String) { Text("Could not load: $message", color = Color(0xFFFFB4AB), fontSize = 12.sp, modifier = Modifier.padding(18.dp)) }
