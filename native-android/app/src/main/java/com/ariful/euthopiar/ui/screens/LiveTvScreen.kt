package com.ariful.euthopiar.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsCricket
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.LiveChannel
import com.ariful.euthopiar.data.LiveEventItem
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class OrbStyle {
    SPORTS, NEWS, KIDS, INFOTAINMENT,
    FLAG_BANGLA, FLAG_INDIA, FLAG_USA, FLAG_SPAIN, FLAG_UK, FLAG_PAKISTAN,
    SONYLIV, VZY, FANCODE, SONY_IN, ZEE5_IND, JIO_TV_IN, JIO_TV_PLUS,
    TATAPLAY, VOOT_IN, TOFFEE, ZEE5_HD, AKASH_GO, PISHOW, WORLD_TV,
    FAVORITES, ALL, GENERIC
}

private data class LiveHubTile(
    val id: String,
    val label: String,
    val matchRegex: Regex,
    val orbStyle: OrbStyle,
    val badgeColor: Color = Color(0xFF1D4ED8),
    val customLogoUrl: String? = null
)

private val CURATED_CATEGORIES_TILES = listOf(
    LiveHubTile("Sports", "Sports", Regex("sport|cricket|football|soccer|fancode|espn|sky|tnt|star|willow|t sports", RegexOption.IGNORE_CASE), OrbStyle.SPORTS),
    LiveHubTile("News", "News", Regex("news|cnn|bbc|al jazeera|sky news|ndtv|somoy|jamuna|ekattor", RegexOption.IGNORE_CASE), OrbStyle.NEWS),
    LiveHubTile("Kids", "Kids", Regex("kids|cartoon|nick|disney|pogo|hungama|sonic|discovery kids|boomerang", RegexOption.IGNORE_CASE), OrbStyle.KIDS),
    LiveHubTile("Infotainment", "Infotainment", Regex("info|discovery|nat geo|history|animal|tlc|science|documentary", RegexOption.IGNORE_CASE), OrbStyle.INFOTAINMENT),
    LiveHubTile("Bangla", "Bangla", Regex("bangla|bd|tsports|t sports|gtv|somoy|atn|channel i|ntv|maasranga|independent|ekattor|jamuna", RegexOption.IGNORE_CASE), OrbStyle.FLAG_BANGLA),
    LiveHubTile("India", "India", Regex("india|hindi|bollywood|colors|star plus|sony|zee|dd |aaj tak|abp", RegexOption.IGNORE_CASE), OrbStyle.FLAG_INDIA),
    LiveHubTile("United States", "United States", Regex("usa|united states|\\bus\\b|espn|fox|cbs|nbc|abc|hbo|tnt|tbs|amc", RegexOption.IGNORE_CASE), OrbStyle.FLAG_USA),
    LiveHubTile("Spain", "Spain", Regex("spain|espa|la liga|movistar|dazn es|rtve", RegexOption.IGNORE_CASE), OrbStyle.FLAG_SPAIN),
    LiveHubTile("UK", "UK", Regex("\\buk\\b|united kingdom|british|bbc|itv|sky sports|tnt sports|channel 4", RegexOption.IGNORE_CASE), OrbStyle.FLAG_UK),
    LiveHubTile("Pakistan", "Pakistan", Regex("pakistan|pak|ptv|geo|ary|ten sports|hum|a sports", RegexOption.IGNORE_CASE), OrbStyle.FLAG_PAKISTAN),
    LiveHubTile("Favorites", "Favorites", Regex(".*", RegexOption.IGNORE_CASE), OrbStyle.FAVORITES),
    LiveHubTile("All", "All TV", Regex(".*", RegexOption.IGNORE_CASE), OrbStyle.ALL)
)

private val CURATED_NETWORK_TILES = listOf(
    LiveHubTile("SONYLIV", "SONYLIV", Regex("sonyliv|sony liv|sony\\s*ten", RegexOption.IGNORE_CASE), OrbStyle.SONYLIV),
    LiveHubTile("VZY", "VZY", Regex("\\bvzy\\b", RegexOption.IGNORE_CASE), OrbStyle.VZY),
    LiveHubTile("FANCODE", "FANCODE", Regex("fancode", RegexOption.IGNORE_CASE), OrbStyle.FANCODE),
    LiveHubTile("SONY (IN)", "SONY (IN)", Regex("sony", RegexOption.IGNORE_CASE), OrbStyle.SONY_IN),
    LiveHubTile("ZEE5 (IND)", "ZEE5 (IND)", Regex("zee5|zee", RegexOption.IGNORE_CASE), OrbStyle.ZEE5_IND),
    LiveHubTile("JIO TV (IN)", "JIO TV (IN)", Regex("jio\\s*tv(?!\\+)|jiocinema|jio", RegexOption.IGNORE_CASE), OrbStyle.JIO_TV_IN),
    LiveHubTile("JIO TV+", "JIO TV+", Regex("jio\\s*tv\\+|jiotv\\+", RegexOption.IGNORE_CASE), OrbStyle.JIO_TV_PLUS),
    LiveHubTile("TATAPLAY", "TATAPLAY", Regex("tataplay|tata\\s*play|tata\\s*sky", RegexOption.IGNORE_CASE), OrbStyle.TATAPLAY),
    LiveHubTile("VOOT (IN)", "VOOT (IN)", Regex("voot|colors", RegexOption.IGNORE_CASE), OrbStyle.VOOT_IN),
    LiveHubTile("TOFFEE", "TOFFEE", Regex("toffee", RegexOption.IGNORE_CASE), OrbStyle.TOFFEE),
    LiveHubTile("ZEE5 HD", "ZEE5 HD", Regex("zee5\\s*hd|zee", RegexOption.IGNORE_CASE), OrbStyle.ZEE5_HD),
    LiveHubTile("Akash Go", "Akash Go", Regex("akash|bangla", RegexOption.IGNORE_CASE), OrbStyle.AKASH_GO),
    LiveHubTile("PISHOW", "PISHOW", Regex("pishow|pi\\s*show", RegexOption.IGNORE_CASE), OrbStyle.PISHOW),
    LiveHubTile("WORLD TV", "WORLD TV", Regex("world\\s*tv|international|global", RegexOption.IGNORE_CASE), OrbStyle.WORLD_TV)
)

private data class EventSportFilter(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val EVENT_SPORT_FILTERS = listOf(
    EventSportFilter("All", "All Matches", Icons.Rounded.LiveTv),
    EventSportFilter("Cricket", "Cricket", Icons.Rounded.SportsCricket),
    EventSportFilter("Football", "Football", Icons.Rounded.SportsSoccer),
    EventSportFilter("Combat", "WWE & UFC", Icons.Rounded.SportsMma),
    EventSportFilter("Motorsport", "F1 & MotoGP", Icons.Rounded.SportsMotorsports),
    EventSportFilter("Basketball", "Basketball", Icons.Rounded.SportsBasketball),
    EventSportFilter("Sports", "All Sports", Icons.Rounded.Public)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveTvScreen(
    repository: AvoRepository,
    listState: LazyListState,
    favoriteChannelIds: Set<String>,
    onToggleFavoriteChannel: (String) -> Unit,
    onPlayLiveChannel: (LiveChannel) -> Unit
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var events by remember { mutableStateOf<List<LiveEventItem>>(emptyList()) }
    var categoryLogos by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf("events") } // "events" | "channels"
    var selectedCategoryTile by remember { mutableStateOf<LiveHubTile?>(null) }
    var selectedSportFilter by remember { mutableStateOf("All") }
    var selectedStatusFilter by remember { mutableStateOf("All") } // "All" | "live" | "upcoming" | "recent"
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var resolvingChannelId by remember { mutableStateOf<String?>(null) }
    var resolvingEventId by remember { mutableStateOf<String?>(null) }
    var pickerTitle by remember { mutableStateOf("") }
    var pickerSubtitle by remember { mutableStateOf("") }
    var pickerIsBroadcasterFallback by remember { mutableStateOf(false) }
    var pickerFeeds by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }

    // 1-second live clock for ticking elapsed timers & countdowns on match cards
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    fun loadAll(isManualRefresh: Boolean = false) {
        scope.launch {
            if (isManualRefresh) refreshing = true else loading = true
            try {
                val chList = repository.getLiveChannels()
                channels = chList
                categoryLogos = repository.getPlayFyCategoryLogos()
                events = repository.getLiveEvents(chList)
            } catch (_: Exception) {
            }
            loading = false
            refreshing = false
        }
    }

    LaunchedEffect(Unit) { loadAll(false) }

    fun openChannelPlayback(ch: LiveChannel, overrideTitle: String? = null) {
        val displayTitle = overrideTitle?.takeIf { it.isNotBlank() } ?: ch.name
        if (ch.streamUrl.startsWith("stremio-lazy://", ignoreCase = true) || ch.streamUrl.isBlank()) {
            if (resolvingChannelId != null) return
            scope.launch {
                resolvingChannelId = ch.id
                val streams = repository.resolveLiveStreams(ch.id)
                resolvingChannelId = null
                when {
                    streams.isEmpty() -> {
                        Toast.makeText(context, "Stream offline for $displayTitle. Try another feed.", Toast.LENGTH_SHORT).show()
                    }
                    streams.size == 1 -> {
                        onPlayLiveChannel(
                            streams.first().copy(
                                name = displayTitle,
                                logo = ch.logo ?: streams.first().logo
                            )
                        )
                    }
                    else -> {
                        pickerTitle = displayTitle
                        pickerSubtitle = "Select broadcast feed (${streams.size} available)"
                        pickerIsBroadcasterFallback = false
                        pickerFeeds = streams.map { s -> s.copy(logo = ch.logo ?: s.logo) }
                    }
                }
            }
        } else {
            onPlayLiveChannel(ch.copy(name = displayTitle))
        }
    }

    fun openEventPlayback(ev: LiveEventItem) {
        if (resolvingEventId != null || resolvingChannelId != null) return

        // Non-dedicated fallback (ESPN fixture with general sport broadcasters only):
        // Never auto-play a random broadcaster silently — open the channel chooser clearly labeled.
        if (!ev.hasDedicatedStream) {
            if (ev.channels.isNotEmpty()) {
                pickerTitle = ev.title
                pickerSubtitle = "No direct match feed · Choose a live ${ev.category} broadcaster"
                pickerIsBroadcasterFallback = true
                pickerFeeds = ev.channels
            } else {
                val msg = if (ev.status == "upcoming" && ev.startTimeMs > nowMs) {
                    "Starts in ${formatDurationShort(ev.startTimeMs - nowMs)} · Broadcast streams open near kick-off."
                } else {
                    "No broadcast feeds found for ${ev.title}."
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            return
        }

        // Dedicated PlayFy event requiring lazy stream resolution (/api/playfy/stream/tv/event:<id>.json)
        val hasDirectPlayableInList = ev.channels.any {
            it.streamUrl.isNotBlank() && !it.streamUrl.startsWith("stremio-lazy://", ignoreCase = true)
        }
        val chId = ev.channelId
        if (chId != null && chId.startsWith("event:", ignoreCase = true) && !hasDirectPlayableInList) {
            scope.launch {
                resolvingEventId = ev.id
                val streams = repository.resolveLiveStreams(chId)
                resolvingEventId = null
                when {
                    streams.size == 1 -> {
                        val s = streams.first()
                        onPlayLiveChannel(s.copy(name = ev.title, logo = ev.imageUrl ?: ev.teamAFlag ?: s.logo))
                    }
                    streams.size > 1 -> {
                        pickerTitle = ev.title
                        pickerSubtitle = "Verified match feeds (${streams.size} servers)"
                        pickerIsBroadcasterFallback = false
                        pickerFeeds = streams
                    }
                    ev.channels.isNotEmpty() -> {
                        if (ev.channels.size == 1) {
                            openChannelPlayback(ev.channels.first(), overrideTitle = ev.title)
                        } else {
                            pickerTitle = ev.title
                            pickerSubtitle = "Select match broadcast feed (${ev.channels.size} available)"
                            pickerIsBroadcasterFallback = false
                            pickerFeeds = ev.channels
                        }
                    }
                    else -> {
                        val msg = if (ev.status == "upcoming") {
                            "Match hasn't started yet · Broadcast streams open near kick-off."
                        } else {
                            "Broadcast feeds unavailable right now. Try Sports channels."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            return
        }

        if (ev.channels.size > 1) {
            pickerTitle = ev.title
            pickerSubtitle = "Select match broadcast feed (${ev.channels.size} available)"
            pickerIsBroadcasterFallback = false
            pickerFeeds = ev.channels
            return
        }

        val singleCh = ev.channels.firstOrNull()
        if (singleCh != null) {
            openChannelPlayback(singleCh, overrideTitle = ev.title)
            return
        }

        if (!chId.isNullOrBlank()) {
            scope.launch {
                resolvingEventId = ev.id
                val streams = repository.resolveLiveStreams(chId)
                resolvingEventId = null
                when {
                    streams.size == 1 -> onPlayLiveChannel(streams.first().copy(name = ev.title))
                    streams.size > 1 -> {
                        pickerTitle = ev.title
                        pickerSubtitle = "Select match broadcast feed (${streams.size} available)"
                        pickerIsBroadcasterFallback = false
                        pickerFeeds = streams
                    }
                    else -> {
                        val msg = if (ev.status == "upcoming") {
                            "Match hasn't started yet · Broadcast streams open near kick-off."
                        } else {
                            "Broadcast feeds unavailable right now. Check Sports channels."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            return
        }

        if (!ev.streamUrl.isNullOrBlank() && !ev.streamUrl.startsWith("stremio-lazy://", ignoreCase = true)) {
            onPlayLiveChannel(
                LiveChannel(
                    id = ev.id,
                    name = ev.title,
                    group = ev.category,
                    logo = ev.teamAFlag ?: ev.imageUrl,
                    streamUrl = ev.streamUrl,
                    playlistName = ev.league.ifBlank { "Live Sports" }
                )
            )
            return
        }

        Toast.makeText(
            context,
            if (ev.status == "upcoming") "Upcoming event — streams unlock at start time." else "No broadcast feeds found for this match.",
            Toast.LENGTH_SHORT
        ).show()
    }

    // Build merged category & network tiles dynamically attaching PlayFy logo URLs
    val categoryTiles = remember(categoryLogos) {
        CURATED_CATEGORIES_TILES.map { tile ->
            val apiLogo = categoryLogos[tile.id]
                ?: categoryLogos[tile.id.lowercase()]
                ?: categoryLogos[tile.label]
                ?: categoryLogos[tile.label.lowercase()]
            tile.copy(customLogoUrl = apiLogo)
        }
    }

    val networkTiles = remember(categoryLogos, channels) {
        val dynamicNames = channels
            .flatMap { listOf(it.group.trim(), it.playlistName.trim()) }
            .filter { it.isNotBlank() && it.length <= 22 && !it.equals("PlayFy Live", true) && !it.equals("CricFy Sports", true) }
            .distinctBy { it.lowercase() }

        val curatedWithLogos = CURATED_NETWORK_TILES.map { tile ->
            val apiLogo = categoryLogos[tile.id]
                ?: categoryLogos[tile.id.lowercase()]
                ?: categoryLogos.entries.firstOrNull { (k, _) ->
                    tile.matchRegex.containsMatchIn(k)
                }?.value
            tile.copy(customLogoUrl = apiLogo)
        }

        val extraTiles = dynamicNames.filter { name ->
            CURATED_CATEGORIES_TILES.none { it.label.equals(name, true) || it.id.equals(name, true) } &&
                CURATED_NETWORK_TILES.none { it.label.equals(name, true) || it.id.equals(name, true) }
        }.take(12).map { extra ->
            val apiLogo = categoryLogos[extra] ?: categoryLogos[extra.lowercase()]
            LiveHubTile(
                id = extra,
                label = extra,
                matchRegex = Regex(Regex.escape(extra), RegexOption.IGNORE_CASE),
                orbStyle = OrbStyle.GENERIC,
                badgeColor = Color(0xFF334155),
                customLogoUrl = apiLogo
            )
        }
        curatedWithLogos + extraTiles
    }

    // Filtered channels for search or tile drilldown
    val visibleChannels = remember(channels, selectedCategoryTile, searchQuery, favoriteChannelIds) {
        val q = searchQuery.trim()
        val base = when {
            q.isNotBlank() -> channels
            selectedCategoryTile == null -> emptyList()
            selectedCategoryTile!!.id == "Favorites" -> channels.filter { favoriteChannelIds.contains(it.id) }
            selectedCategoryTile!!.id == "All" -> channels
            else -> {
                val tile = selectedCategoryTile!!
                channels.filter { ch ->
                    ch.group.equals(tile.id, true) ||
                        ch.playlistName.equals(tile.id, true) ||
                        tile.matchRegex.containsMatchIn("${ch.name} ${ch.group} ${ch.playlistName}")
                }
            }
        }
        val raw = if (q.isBlank()) base
        else base.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.group.contains(q, ignoreCase = true) ||
                it.playlistName.contains(q, ignoreCase = true)
        }
        raw.distinctBy { "${it.id}|${it.streamUrl}" }
    }

    // Events matching sport tab + search
    val sportFilteredEvents = remember(events, selectedSportFilter, searchQuery) {
        val q = searchQuery.trim()
        events.filter { ev ->
            val sportOk = selectedSportFilter == "All" ||
                ev.category.equals(selectedSportFilter, true) ||
                ev.matchType.contains(selectedSportFilter, true) ||
                (selectedSportFilter == "Combat" && Regex("combat|wwe|ufc|nxt|mma|boxing", RegexOption.IGNORE_CASE).containsMatchIn("${ev.title} ${ev.league} ${ev.matchType}"))
            val searchOk = q.isBlank() ||
                ev.title.contains(q, true) ||
                ev.league.contains(q, true) ||
                ev.teamA.contains(q, true) ||
                ev.teamB.contains(q, true)
            sportOk && searchOk
        }
    }

    val liveCount = remember(sportFilteredEvents) { sportFilteredEvents.count { it.status == "live" } }
    val upcomingCount = remember(sportFilteredEvents) { sportFilteredEvents.count { it.status == "upcoming" } }
    val recentCount = remember(sportFilteredEvents) { sportFilteredEvents.count { it.status == "recent" } }

    val guideByChannel = remember(events, channels) {
        channels.mapNotNull { channel ->
            val programmes = events.filter { event ->
                event.channels.any { it.id == channel.id } ||
                    event.channelId.equals(channel.id, ignoreCase = true)
            }.sortedBy { it.startTimeMs }
            if (programmes.isEmpty()) null else channel to programmes
        }.sortedBy { it.first.name.lowercase() }
    }

    val displayedEvents = remember(sportFilteredEvents, selectedStatusFilter) {
        if (selectedStatusFilter == "All") sportFilteredEvents
        else sportFilteredEvents.filter { it.status == selectedStatusFilter }
    }

    val liveBadgePulse by rememberInfiniteTransition(label = "liveDotPulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06080F))
    ) {
        // Subtle ambient crimson/indigo top broadcast glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x30FF0E3A),
                            accent.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFFF0E3A).copy(alpha = 0.28f), accent.copy(alpha = 0.16f))
                                )
                            )
                            .border(1.dp, Color(0xFFFF2E55).copy(alpha = 0.50f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.LiveTv, "Live TV", tint = Color(0xFFFF4D6D), modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(
                            text = when (activeTab) { "events" -> "Live Sports & Events"; "guide" -> "Live TV Guide"; else -> "Live TV Channels" },
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!loading && liveCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF2E55).copy(alpha = liveBadgePulse))
                                )
                            }
                            Text(
                                text = if (loading) "Syncing live streams & schedules..."
                                else if (activeTab == "guide") "${guideByChannel.size} channels with scheduled events" else "$liveCount live now · ${events.size} events · ${channels.size} channels",
                                color = AvoColors.TextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (showSearch) accent else Color(0xFF101524))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                        .clickable {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                        "Search",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF101524))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                        .clickable { if (!refreshing) loadAll(true) },
                    contentAlignment = Alignment.Center
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Expandable Search Bar
        AnimatedVisibility(visible = showSearch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0E1322))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = AvoColors.TextMuted, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = when (activeTab) { "events" -> "Search match, team or tournament..."; "guide" -> "Search channel or programme..."; else -> "Search channel, network or country..." },
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 13.sp
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                        cursorBrush = SolidColor(Color(0xFFFF2E55)),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        "Clear",
                        tint = AvoColors.TextMuted,
                        modifier = Modifier.size(16.dp).clickable { searchQuery = "" }
                    )
                }
            }
        }

        // Primary Mode Switcher Pill: Live Events | TV Channels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .height(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0E1320))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                "events" to "Live Events",
                "guide" to "Guide",
                "channels" to "TV Channels"
            ).forEach { (key, label) ->
                val selected = activeTab == key
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) Brush.horizontalGradient(
                                listOf(Color(0xFFFF0E3A), Color(0xFFD90429))
                            ) else SolidColor(Color.Transparent)
                        )
                        .clickable {
                            activeTab = key
                            if (key == "events") selectedCategoryTile = null
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else AvoColors.TextMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        if (activeTab == "events") {
            // Sport / Match Type horizontal tabs
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(EVENT_SPORT_FILTERS, key = { it.id }) { sf ->
                    val selected = selectedSportFilter == sf.id
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0xFF1E293B) else Color(0xFF0C101B))
                            .border(
                                1.dp,
                                if (selected) Color(0xFFFF2E55).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { selectedSportFilter = sf.id }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            sf.icon,
                            contentDescription = sf.label,
                            tint = if (selected) Color(0xFFFF4D6D) else AvoColors.TextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = sf.label,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Status Filter Pills matching Screenshot 2: All (N), Live (N), Upcoming (N), Recent (N)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val statusItems = listOf(
                    Triple("All", "All (${sportFilteredEvents.size})", Color(0xFF38BDF8)),
                    Triple("live", "Live ($liveCount)", Color(0xFFEF4444)),
                    Triple("upcoming", "Upcoming ($upcomingCount)", Color(0xFF3B82F6)),
                    Triple("recent", "Recent ($recentCount)", Color(0xFF10B981))
                )
                items(statusItems, key = { it.first }) { (key, label, dotCol) ->
                    val selected = selectedStatusFilter == key
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0xFF151C2C) else Color(0xFF0A0E18))
                            .border(
                                1.dp,
                                if (selected) dotCol.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { selectedStatusFilter = key }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when (key) {
                            "All" -> Icon(Icons.Rounded.CheckCircleOutline, null, tint = if (selected) Color.White else AvoColors.TextMuted, modifier = Modifier.size(14.dp))
                            "live" -> Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(dotCol.copy(alpha = liveBadgePulse))
                            )
                            "upcoming" -> Icon(Icons.Rounded.Event, null, tint = dotCol, modifier = Modifier.size(14.dp))
                            else -> Icon(Icons.Rounded.Assignment, null, tint = dotCol, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = label,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Main Body
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
            label = "liveTvBody",
            modifier = Modifier.weight(1f)
        ) { mode ->
            if (loading && channels.isEmpty() && events.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 165.dp)
                ) {
                    items(5) {
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(162.dp), shape = RoundedCornerShape(18.dp))
                    }
                }
            } else if (mode == "events") {
                if (displayedEvents.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(Icons.Rounded.LiveTv, null, tint = AvoColors.TextMuted, modifier = Modifier.size(40.dp))
                            Text(
                                text = "No matches in this filter",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Try All Matches or browse Live Sports channels.",
                                color = AvoColors.TextMuted,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 165.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(displayedEvents, key = { idx, ev -> "${idx}-${ev.id}" }) { _, ev ->
                            LiveEventMatchCard(
                                event = ev,
                                nowMs = nowMs,
                                liveAlpha = liveBadgePulse,
                                resolving = resolvingEventId == ev.id,
                                onWatch = { openEventPlayback(ev) }
                            )
                        }
                    }
                }
            } else if (mode == "guide") {
                if (guideByChannel.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Event, null, tint = AvoColors.TextMuted, modifier = Modifier.size(42.dp))
                            Text("No channel EPG data available", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "The connected TV provider has not supplied channel programme schedules. Live match schedules remain available in Live Events.",
                                color = AvoColors.TextMuted,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 165.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(guideByChannel, key = { "epg-${it.first.id}" }) { (channel, programmes) ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF0E1422))
                                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(channel.logo).crossfade(true).build(),
                                        contentDescription = channel.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(9.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(channel.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${programmes.size} scheduled event(s)", color = AvoColors.TextMuted, fontSize = 11.sp)
                                    }
                                    Text("GUIDE", color = Color(0xFFC4B5FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                programmes.forEach { programme ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF151D2C))
                                            .clickable { openEventPlayback(programme) }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(formatClockTime(programme.startTimeMs), color = Color(0xFFC4B5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(programme.endTimeMs?.let { formatClockTime(it) } ?: programme.status.uppercase(), color = AvoColors.TextMuted, fontSize = 9.sp)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(programme.title, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(programme.league.ifBlank { programme.category }, color = AvoColors.TextMuted, fontSize = 10.5.sp, maxLines = 1)
                                        }
                                        if (programme.status == "live") {
                                            Text("LIVE", color = Color(0xFFFF526F), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                        } else {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // TV Channels Mode: Either Drilldown Channel List OR Screenshot 1 4-Column Orb Hub!
                val showChannelList = selectedCategoryTile != null || searchQuery.isNotBlank()
                if (!showChannelList) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 165.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = "Categories",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                            )
                        }
                        val catRows = categoryTiles.chunked(4)
                        items(catRows.size) { rowIdx ->
                            val rowItems = catRows[rowIdx]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { tile ->
                                    LiveOrbGridTile(
                                        tile = tile,
                                        modifier = Modifier.weight(1f),
                                        onClick = { selectedCategoryTile = tile }
                                    )
                                }
                                repeat((4 - rowItems.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Broadcast Networks",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                            )
                        }
                        val netRows = networkTiles.chunked(4)
                        items(netRows.size) { rowIdx ->
                            val rowItems = netRows[rowIdx]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { tile ->
                                    LiveOrbGridTile(
                                        tile = tile,
                                        modifier = Modifier.weight(1f),
                                        onClick = { selectedCategoryTile = tile }
                                    )
                                }
                                repeat((4 - rowItems.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (selectedCategoryTile != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF111726))
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                                        .clickable { selectedCategoryTile = null }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text("Categories", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LiveCategoryOrb(tile = selectedCategoryTile!!, sizeDp = 24)
                                    Text(
                                        text = "${selectedCategoryTile!!.label} (${visibleChannels.size})",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Quick horizontal orb switcher
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items((categoryTiles + networkTiles).distinctBy { it.id }, key = { "qs-${it.id}" }) { t ->
                                    val isCur = selectedCategoryTile?.id == t.id
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (isCur) Color(0xFF1F2937) else Color(0xFF0C101B))
                                            .border(
                                                1.dp,
                                                if (isCur) Color(0xFFFF2E55) else Color.White.copy(alpha = 0.08f),
                                                RoundedCornerShape(50)
                                            )
                                            .clickable { selectedCategoryTile = t }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LiveCategoryOrb(tile = t, sizeDp = 18)
                                        Text(t.label, color = if (isCur) Color.White else AvoColors.TextMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        if (visibleChannels.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Text("No channels found", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Tap Refresh above or try another category.",
                                        color = AvoColors.TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 165.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                itemsIndexed(visibleChannels, key = { idx, ch -> "${idx}-${ch.id}-${ch.group}" }) { _, ch ->
                                    LiveChannelCard(
                                        channel = ch,
                                        isFav = favoriteChannelIds.contains(ch.id),
                                        resolving = resolvingChannelId == ch.id,
                                        onToggleFav = { onToggleFavoriteChannel(ch.id) },
                                        onPlay = { openChannelPlayback(ch) }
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

    // Multi-Feed Stream Picker Sheet
    if (pickerFeeds.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { pickerFeeds = emptyList() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF0D111D),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = pickerTitle,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = pickerSubtitle.ifBlank { "Select broadcast feed (${pickerFeeds.size} available)" },
                    color = if (pickerIsBroadcasterFallback) Color(0xFFFBBF24) else AvoColors.TextMuted,
                    fontSize = 12.sp,
                    fontWeight = if (pickerIsBroadcasterFallback) FontWeight.SemiBold else FontWeight.Normal
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(pickerFeeds, key = { idx, feed -> "${idx}-${feed.id}-${feed.streamUrl}" }) { _, feed ->
                        val isResolvingThis = resolvingChannelId == feed.id
                        val isLazy = feed.streamUrl.startsWith("stremio-lazy://", ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(Color(0xFF151C2E), Color(0xFF111726)))
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                                .clickable(enabled = resolvingChannelId == null) {
                                    val chosen = feed
                                    val titleForPlayer = if (pickerIsBroadcasterFallback) {
                                        "${chosen.name} · $pickerTitle"
                                    } else {
                                        pickerTitle
                                    }
                                    pickerFeeds = emptyList()
                                    openChannelPlayback(chosen, overrideTitle = titleForPlayer)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF0E3A).copy(alpha = 0.18f))
                                    .border(1.dp, Color(0xFFFF2E55).copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isResolvingThis) {
                                    CircularProgressIndicator(color = Color(0xFFFF2E55), strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFFFF4D6D), modifier = Modifier.size(20.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(feed.name, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val feedCountLabel = if (isLazy) "Lazy resolve · Live stream" else "${feed.fallbackUrls.size + 1} auto-fallback streams"
                                Text(
                                    text = "${feed.playlistName} · $feedCountLabel",
                                    color = AvoColors.TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun LiveEventMatchCard(
    event: LiveEventItem,
    nowMs: Long,
    liveAlpha: Float,
    resolving: Boolean,
    onWatch: () -> Unit
) {
    val (tapMod, pressed) = rememberLiveTapState(onClick = onWatch, pressedScale = 0.985f)
    val isTeamMatch = event.teamA.isNotBlank() && event.teamB.isNotBlank()

    // Format live elapsed / remaining / upcoming countdown dynamically on 1-sec ticker
    val statusTimerText = remember(event.id, event.status, event.startTimeMs, event.endTimeMs, event.statusText, nowMs) {
        when (event.status) {
            "live" -> {
                val elapsedPart = if (event.startTimeMs in 1L..nowMs) {
                    formatHms(nowMs - event.startTimeMs)
                } else null
                val leftPart = if (event.endTimeMs != null && event.endTimeMs > nowMs) {
                    "${formatDurationShort(event.endTimeMs - nowMs)} left"
                } else null
                listOfNotNull("LIVE", elapsedPart, leftPart).joinToString(" · ")
            }
            "upcoming" -> {
                if (event.startTimeMs > nowMs) {
                    val diffStr = formatDurationShort(event.startTimeMs - nowMs)
                    val timeStr = formatClockTime(event.startTimeMs)
                    "UPCOMING · In $diffStr ($timeStr)"
                } else {
                    "UPCOMING · ${event.statusText}"
                }
            }
            else -> "RECENT · ${event.statusText.ifBlank { "ENDED" }}"
        }
    }

    val cardBorderColor = when (event.status) {
        "live" -> Color(0xFFFF2E55).copy(alpha = 0.28f)
        "upcoming" -> Color(0xFF3B82F6).copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.10f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(tapMod)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (pressed) SolidColor(Color(0xFF101626))
                else Brush.verticalGradient(listOf(Color(0xFF0E1422), Color(0xFF090D16)))
            )
            .border(1.dp, cardBorderColor, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Status & MatchType Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                val dotColor = when (event.status) {
                    "live" -> Color(0xFFFF2E55).copy(alpha = liveAlpha)
                    "upcoming" -> Color(0xFF3B82F6)
                    else -> Color(0xFF64748B)
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = statusTimerText,
                    color = if (event.status == "live") Color(0xFFF8FAFC) else Color(0xFFCBD5E1),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = event.matchType.ifBlank { event.category }.uppercase(),
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
            }
        }

        // Middle Matchup or Centered Single Event Entity
        if (isTeamMatch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Team A: Circular Flag + Name
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TeamCircularEmblem(
                        imageUrl = event.teamAFlag ?: event.imageUrl,
                        fallbackLabel = event.teamA,
                        sizeDp = 42
                    )
                    Text(
                        text = event.teamA,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // VS / Score / League Center
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = "vs",
                        color = Color(0xFF64748B),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (event.score.isNotBlank()) {
                        Text(
                            text = event.score,
                            color = Color(0xFF8DE084),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else if (event.league.isNotBlank() && !event.league.equals(event.category, true)) {
                        Text(
                            text = event.league,
                            color = Color(0xFF64748B),
                            fontSize = 9.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Team B: Name + Circular Flag
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = event.teamB,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 10.dp)
                    )
                    TeamCircularEmblem(
                        imageUrl = event.teamBFlag,
                        fallbackLabel = event.teamB,
                        sizeDp = 42
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                TeamCircularEmblem(
                    imageUrl = event.imageUrl ?: event.teamAFlag,
                    fallbackLabel = event.title,
                    sizeDp = 46,
                    darkRing = true
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = event.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (event.league.isNotBlank() && !event.league.equals(event.title, true)) {
                        Text(
                            text = event.league,
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Full-Width Crimson-Rose CTA Button matching Screenshot 2
        val ctaBrush = if (event.hasDedicatedStream || event.channels.isEmpty()) {
            Brush.horizontalGradient(listOf(Color(0xFFFF0E3A), Color(0xFFD90429)))
        } else {
            Brush.horizontalGradient(listOf(Color(0xFF9F1239), Color(0xFF881337)))
        }
        val ctaLabel = when {
            !event.hasDedicatedStream && event.channels.isNotEmpty() -> "Browse Sports Channels"
            isTeamMatch -> "Watch Match"
            else -> "Watch Event"
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(45.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ctaBrush)
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                .clickable(enabled = !resolving) { onWatch() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (resolving) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Loading Streams...", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = ctaLabel,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TeamCircularEmblem(
    imageUrl: String?,
    fallbackLabel: String,
    sizeDp: Int,
    darkRing: Boolean = false
) {
    val context = LocalContext.current
    val initials = remember(fallbackLabel) {
        fallbackLabel.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
            .ifBlank { "TV" }
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (darkRing) Color(0xFF101624) else Color.White)
            .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = if (darkRing) Color.White else Color(0xFF0F172A),
            fontSize = (sizeDp / 3).sp,
            fontWeight = FontWeight.ExtraBold
        )
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(imageUrl).crossfade(true).build(),
                contentDescription = fallbackLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
    }
}

@Composable
private fun LiveOrbGridTile(
    tile: LiveHubTile,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val (tapMod, pressed) = rememberLiveTapState(onClick = onClick, pressedScale = 0.94f)
    Column(
        modifier = modifier
            .then(tapMod)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (pressed) SolidColor(Color(0xFF151C2F))
                else Brush.verticalGradient(listOf(Color(0xFF0E1320), Color(0xFF090D16)))
            )
            .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        LiveCategoryOrb(tile = tile, sizeDp = 52)
        Text(
            text = tile.label,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LiveCategoryOrb(tile: LiveHubTile, sizeDp: Int) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(0xFF121826))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        // Authentic custom vector / flag / branded orbs matching Screenshot 1
        when (tile.orbStyle) {
            OrbStyle.FLAG_BANGLA -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Color(0xFF006A4E))
                drawCircle(
                    color = Color(0xFFF42A41),
                    radius = size.minDimension * 0.25f,
                    center = Offset(size.width * 0.48f, size.height * 0.5f)
                )
            }
            OrbStyle.FLAG_INDIA -> Canvas(modifier = Modifier.fillMaxSize()) {
                val h3 = size.height / 3f
                drawRect(Color(0xFFFF9933), topLeft = Offset.Zero, size = Size(size.width, h3))
                drawRect(Color.White, topLeft = Offset(0f, h3), size = Size(size.width, h3))
                drawRect(Color(0xFF138808), topLeft = Offset(0f, h3 * 2f), size = Size(size.width, h3))
                val r = h3 * 0.42f
                drawCircle(Color(0xFF000080), radius = r, style = Stroke(width = size.minDimension * 0.04f))
                drawCircle(Color(0xFF000080), radius = size.minDimension * 0.04f)
            }
            OrbStyle.FLAG_USA -> Canvas(modifier = Modifier.fillMaxSize()) {
                val stripes = 11
                val sh = size.height / stripes
                for (i in 0 until stripes) {
                    drawRect(
                        color = if (i % 2 == 0) Color(0xFFB22234) else Color.White,
                        topLeft = Offset(0f, i * sh),
                        size = Size(size.width, sh + 0.5f)
                    )
                }
                drawRect(Color(0xFF3C3B6E), topLeft = Offset.Zero, size = Size(size.width * 0.48f, size.height * 0.54f))
                for (row in 0..3) {
                    for (col in 0..3) {
                        drawCircle(
                            Color.White,
                            radius = size.minDimension * 0.025f,
                            center = Offset(size.width * (0.09f + col * 0.1f), size.height * (0.10f + row * 0.11f))
                        )
                    }
                }
            }
            OrbStyle.FLAG_SPAIN -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Color(0xFFAA151B), topLeft = Offset.Zero, size = Size(size.width, size.height * 0.27f))
                drawRect(Color(0xFFF1BF00), topLeft = Offset(0f, size.height * 0.27f), size = Size(size.width, size.height * 0.46f))
                drawRect(Color(0xFFAA151B), topLeft = Offset(0f, size.height * 0.73f), size = Size(size.width, size.height * 0.27f))
                drawCircle(Color(0xFFAA151B), radius = size.minDimension * 0.10f, center = Offset(size.width * 0.36f, size.height * 0.5f))
            }
            OrbStyle.FLAG_UK -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Color(0xFF012169))
                val w = size.width
                val h = size.height
                drawLine(Color.White, Offset.Zero, Offset(w, h), strokeWidth = w * 0.20f)
                drawLine(Color.White, Offset(w, 0f), Offset(0f, h), strokeWidth = w * 0.20f)
                drawLine(Color(0xFFC8102E), Offset.Zero, Offset(w, h), strokeWidth = w * 0.09f)
                drawLine(Color(0xFFC8102E), Offset(w, 0f), Offset(0f, h), strokeWidth = w * 0.09f)
                drawRect(Color.White, topLeft = Offset(w * 0.37f, 0f), size = Size(w * 0.26f, h))
                drawRect(Color.White, topLeft = Offset(0f, h * 0.37f), size = Size(w, h * 0.26f))
                drawRect(Color(0xFFC8102E), topLeft = Offset(w * 0.42f, 0f), size = Size(w * 0.16f, h))
                drawRect(Color(0xFFC8102E), topLeft = Offset(0f, h * 0.42f), size = Size(w, h * 0.16f))
            }
            OrbStyle.FLAG_PAKISTAN -> Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Color.White, topLeft = Offset.Zero, size = Size(size.width * 0.28f, size.height))
                drawRect(Color(0xFF01411C), topLeft = Offset(size.width * 0.28f, 0f), size = Size(size.width * 0.72f, size.height))
                drawCircle(Color.White, radius = size.minDimension * 0.22f, center = Offset(size.width * 0.62f, size.height * 0.50f))
                drawCircle(Color(0xFF01411C), radius = size.minDimension * 0.18f, center = Offset(size.width * 0.67f, size.height * 0.46f))
                drawCircle(Color.White, radius = size.minDimension * 0.055f, center = Offset(size.width * 0.72f, size.height * 0.38f))
            }
            OrbStyle.SPORTS -> Box(
                modifier = Modifier.fillMaxSize().background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.SportsSoccer, null, tint = Color(0xFF1E3A8A), modifier = Modifier.size((sizeDp * 0.42f).dp))
                    Text("SPORTS", color = Color(0xFF0F172A), fontSize = (sizeDp * 0.15f).sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            OrbStyle.NEWS -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFFFACC15)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Newspaper, null, tint = Color(0xFF111827), modifier = Modifier.size((sizeDp * 0.44f).dp))
                    Text("NEWS", color = Color(0xFF111827), fontSize = (sizeDp * 0.15f).sp, fontWeight = FontWeight.Black)
                }
            }
            OrbStyle.KIDS -> Box(
                modifier = Modifier.fillMaxSize().background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.ChildCare, null, tint = Color(0xFF7C3AED), modifier = Modifier.size((sizeDp * 0.42f).dp))
                    Text("Kids", color = Color(0xFF16A34A), fontSize = (sizeDp * 0.20f).sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            OrbStyle.INFOTAINMENT -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF38BDF8)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lightbulb, null, tint = Color(0xFFFEF08A), modifier = Modifier.size((sizeDp * 0.56f).dp))
            }
            OrbStyle.SONYLIV -> Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF1D4ED8), Color(0xFF9333EA), Color(0xFFF97316)))
                ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("SONY", color = Color.White, fontSize = (sizeDp * 0.17f).sp, fontWeight = FontWeight.ExtraBold)
                    Text("liv", color = Color(0xFFFEF08A), fontSize = (sizeDp * 0.22f).sp, fontWeight = FontWeight.Black)
                }
            }
            OrbStyle.VZY -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0D)),
                contentAlignment = Alignment.Center
            ) {
                Text("Vzy", color = Color(0xFFFACC15), fontSize = (sizeDp * 0.30f).sp, fontWeight = FontWeight.Black)
            }
            OrbStyle.FANCODE -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFFEA580C)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("FANCODE", color = Color.White, fontSize = (sizeDp * 0.13f).sp, fontWeight = FontWeight.Bold)
                    Text("FC", color = Color.White, fontSize = (sizeDp * 0.30f).sp, fontWeight = FontWeight.Black)
                }
            }
            OrbStyle.SONY_IN -> Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFFDC2626), Color(0xFF7C3AED)))
                ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("SONY", color = Color.White, fontSize = (sizeDp * 0.21f).sp, fontWeight = FontWeight.ExtraBold)
                    Text("CHANNEL", color = Color.White.copy(alpha = 0.85f), fontSize = (sizeDp * 0.11f).sp, fontWeight = FontWeight.Bold)
                }
            }
            OrbStyle.ZEE5_IND -> Box(
                modifier = Modifier.fillMaxSize().background(Color.White).border(3.dp, Color(0xFFEC4899), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("ZEE5", color = Color(0xFF0F172A), fontSize = (sizeDp * 0.20f).sp, fontWeight = FontWeight.Black)
            }
            OrbStyle.JIO_TV_IN -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFFDC2626)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.38f).dp))
                    Text("JioTV", color = Color.White, fontSize = (sizeDp * 0.17f).sp, fontWeight = FontWeight.Bold)
                }
            }
            OrbStyle.JIO_TV_PLUS -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF090A0F)),
                contentAlignment = Alignment.Center
            ) {
                Text("Jio tv+", color = Color.White, fontSize = (sizeDp * 0.19f).sp, fontWeight = FontWeight.ExtraBold)
            }
            OrbStyle.TATAPLAY -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF090A0F)),
                contentAlignment = Alignment.Center
            ) {
                Text("PL>Y", color = Color(0xFFEC4899), fontSize = (sizeDp * 0.23f).sp, fontWeight = FontWeight.Black)
            }
            OrbStyle.VOOT_IN -> Box(
                modifier = Modifier.fillMaxSize().background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Text("voot", color = Color(0xFF7C3AED), fontSize = (sizeDp * 0.28f).sp, fontWeight = FontWeight.Black)
            }
            OrbStyle.TOFFEE -> Box(
                modifier = Modifier.fillMaxSize().background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Text("TOFFEE", color = Color(0xFFDB2777), fontSize = (sizeDp * 0.18f).sp, fontWeight = FontWeight.Black)
            }
            OrbStyle.ZEE5_HD -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF1F1D2B)),
                contentAlignment = Alignment.Center
            ) {
                Text("Z5", color = Color.White, fontSize = (sizeDp * 0.30f).sp, fontWeight = FontWeight.Black)
            }
            OrbStyle.AKASH_GO -> Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFFE11D48), Color(0xFF0284C7)))
                ),
                contentAlignment = Alignment.Center
            ) {
                Text("GO", color = Color.White, fontSize = (sizeDp * 0.28f).sp, fontWeight = FontWeight.Black)
            }
            OrbStyle.PISHOW -> Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFFEA580C), Color(0xFFDC2626)))
                ),
                contentAlignment = Alignment.Center
            ) {
                Text("PiSHOW", color = Color.White, fontSize = (sizeDp * 0.17f).sp, fontWeight = FontWeight.ExtraBold)
            }
            OrbStyle.WORLD_TV -> Box(
                modifier = Modifier.fillMaxSize().background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Public, null, tint = Color(0xFF0284C7), modifier = Modifier.size((sizeDp * 0.56f).dp))
            }
            OrbStyle.FAVORITES -> Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF7F1D1D)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Favorite, null, tint = Color(0xFFEF4444), modifier = Modifier.size((sizeDp * 0.52f).dp))
            }
            OrbStyle.ALL, OrbStyle.GENERIC -> Box(
                modifier = Modifier.fillMaxSize().background(tile.badgeColor),
                contentAlignment = Alignment.Center
            ) {
                val init = tile.label.take(3).uppercase()
                Text(init, color = Color.White, fontSize = (sizeDp * 0.24f).sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Overlay PlayFy API category image when available
        if (!tile.customLogoUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(tile.customLogoUrl).crossfade(true).build(),
                contentDescription = tile.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
    }
}

@Composable
private fun LiveChannelCard(
    channel: LiveChannel,
    isFav: Boolean,
    resolving: Boolean,
    onToggleFav: () -> Unit,
    onPlay: () -> Unit
) {
    val context = LocalContext.current
    val (tapMod, pressed) = rememberLiveTapState(onClick = onPlay, pressedScale = 0.985f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(tapMod)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        if (pressed) Color(0xFF202A40) else Color(0xFF151D2E),
                        Color(0xFF0B101B)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
            .padding(horizontal = 13.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Color(0xFF1B263A))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.LiveTv, null, tint = AvoColors.TextMuted, modifier = Modifier.size(22.dp))
            if (!channel.logo.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(channel.logo).crossfade(true).build(),
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(5.dp).clip(RoundedCornerShape(10.dp))
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFFF315B).copy(alpha = 0.15f))
                        .border(1.dp, Color(0xFFFF5274).copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = channel.group.ifBlank { "Live TV" },
                        color = Color(0xFFFF8AA2),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                if (channel.fallbackUrls.isNotEmpty()) {
                    Text(
                        text = "${channel.fallbackUrls.size + 1} feeds",
                        color = Color(0xFF8DE084),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1A2334))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .clickable { onToggleFav() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (isFav) Color(0xFFFF2E55) else AvoColors.TextMuted,
                modifier = Modifier.size(17.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    Brush.linearGradient(listOf(Color(0xFFFF5274), Color(0xFFDC1747)))
                )
                .clickable(enabled = !resolving) { onPlay() },
            contentAlignment = Alignment.Center
        ) {
            if (resolving) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
                Icon(Icons.Rounded.PlayArrow, "Watch", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private fun formatHms(diffMs: Long): String {
    val totalSec = (diffMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
}

private fun formatDurationShort(diffMs: Long): String {
    val totalMin = (diffMs / 60_000L).coerceAtLeast(0L)
    val d = totalMin / (60L * 24L)
    val h = (totalMin % (60L * 24L)) / 60L
    val m = totalMin % 60L
    return when {
        d > 0L -> "${d}d ${h}h"
        h > 0L -> "${h}h ${m}m"
        else -> "${m}m"
    }
}

private fun formatClockTime(epochMs: Long): String {
    return try {
        val sdf = SimpleDateFormat("hh:mm a", Locale.US)
        sdf.format(Date(epochMs)).lowercase(Locale.US)
    } catch (_: Exception) {
        ""
    }
}

@Composable
private fun rememberLiveTapState(
    onClick: () -> Unit,
    pressedScale: Float = 0.94f
): Pair<Modifier, Boolean> {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "liveTapScale"
    )
    val modifier = Modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    return modifier to pressed
}
