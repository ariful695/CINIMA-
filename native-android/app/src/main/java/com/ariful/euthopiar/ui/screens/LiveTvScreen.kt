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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsCricket
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.LiveChannel
import com.ariful.euthopiar.data.LiveEventItem
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.ResilientUrlImage
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val LIVE_PAGE_SIZE = 36

private enum class OrbStyle {
    SPORTS, CRICKET, FOOTBALL, NEWS, KIDS, INFOTAINMENT, ENTERTAINMENT, MOVIES, MUSIC,
    FLAG_BANGLA, FLAG_INDIA, FLAG_USA, FLAG_SPAIN, FLAG_UK, FLAG_PAKISTAN,
    SONYLIV, VZY, FANCODE, SONY_IN, ZEE5_IND, JIO_TV_IN, JIO_TV_PLUS,
    TATAPLAY, VOOT_IN, TOFFEE, ZEE5_HD, AKASH_GO, PISHOW, WORLD_TV,
    FAVORITES, ALL, GENERIC
}

private data class LiveHubTile(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val orbStyle: OrbStyle,
    val glowColor: Color,
    val count: Int = 0,
    val customLogoUrl: String? = null
)

private data class GroupedChannelEntry(
    val key: String,
    val displayName: String,
    val primary: LiveChannel,
    val feeds: List<LiveChannel>
)

private data class CatBucket(
    val label: String,
    var count: Int,
    var sampleLogo: String?
)

private data class CuratedCategorySpec(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val orbStyle: OrbStyle,
    val glowColor: Color
)

private val CURATED_CATEGORIES_SPEC = listOf(
    CuratedCategorySpec("All", "All Live", Icons.Rounded.Tv, OrbStyle.ALL, Color(0xFF3B82F6)),
    CuratedCategorySpec("Sports", "Sports", Icons.Rounded.Whatshot, OrbStyle.SPORTS, Color(0xFFE50914)),
    CuratedCategorySpec("Cricket", "Cricket", Icons.Rounded.SportsCricket, OrbStyle.CRICKET, Color(0xFF10B981)),
    CuratedCategorySpec("Football", "Football", Icons.Rounded.SportsSoccer, OrbStyle.FOOTBALL, Color(0xFF38BDF8)),
    CuratedCategorySpec("News", "News", Icons.Rounded.Newspaper, OrbStyle.NEWS, Color(0xFF06B6D4)),
    CuratedCategorySpec("Kids", "Kids", Icons.Rounded.ChildCare, OrbStyle.KIDS, Color(0xFF14B8A6)),
    CuratedCategorySpec("Infotainment", "Infotainment", Icons.Rounded.Lightbulb, OrbStyle.INFOTAINMENT, Color(0xFF6366F1)),
    CuratedCategorySpec("Entertainment", "Entertainment", Icons.Rounded.LiveTv, OrbStyle.ENTERTAINMENT, Color(0xFFA855F7)),
    CuratedCategorySpec("Movies", "Movies", Icons.Rounded.Movie, OrbStyle.MOVIES, Color(0xFF8B5CF6)),
    CuratedCategorySpec("Music", "Music", Icons.Rounded.MusicNote, OrbStyle.MUSIC, Color(0xFFEC4899)),
    CuratedCategorySpec("Bangla", "Bangla", Icons.Rounded.Public, OrbStyle.FLAG_BANGLA, Color(0xFF006A4E)),
    CuratedCategorySpec("India", "India", Icons.Rounded.Public, OrbStyle.FLAG_INDIA, Color(0xFFF97316)),
    CuratedCategorySpec("Pakistan", "Pakistan", Icons.Rounded.Public, OrbStyle.FLAG_PAKISTAN, Color(0xFF16A34A)),
    CuratedCategorySpec("UK", "UK", Icons.Rounded.Public, OrbStyle.FLAG_UK, Color(0xFF2563EB)),
    CuratedCategorySpec("USA", "United States", Icons.Rounded.Public, OrbStyle.FLAG_USA, Color(0xFF3B82F6)),
    CuratedCategorySpec("Favorites", "Favorites", Icons.Rounded.Favorite, OrbStyle.FAVORITES, Color(0xFFEF4444))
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
    EventSportFilter("Sports", "More Sports", Icons.Rounded.Public)
)

private fun sanitizeSourceDisplayName(raw: String?, fallback: String = "Live Broadcast"): String {
    val clean = raw?.trim().orEmpty()
    if (clean.isBlank()) return fallback
    return clean
        .replace(Regex("\\b(stremio|addon|iptv|m3u8?)\\b", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { fallback }
}

private fun cleanChannelBaseName(rawName: String): String {
    var base = rawName.trim()
    val quoteComma = base.lastIndexOf("\",")
    if (quoteComma >= 0 && quoteComma + 2 < base.length) {
        base = base.substring(quoteComma + 2).trim()
    }
    base = base.replace(Regex("^\\S{1,120}(?:%7C|%2F)[^,]{0,200},", RegexOption.IGNORE_CASE), "").trim()
    base = base
        .replace(Regex("[☰┃┆║★•]+"), " ")
        .replace(Regex("\\[[^\\]]*\\]"), " ")
        .replace(
            Regex(
                "\\((?:[^)]*\\b(?:1080p|720p|480p|360p|4k|uhd|fhd|hd|sd|hevc|h\\.?265|h\\.?264|backup|feed|alt|mirror|server|live|not\\s*24/7|geo-?blocked|opt|hls|dash)\\b[^)]*)\\)",
                RegexOption.IGNORE_CASE
            ),
            " "
        )
        .replace(
            Regex(
                "^(?:BD|IN|IND|PK|PAK|UK|US|USA|SL|NP|UAE|AU|SA|CA|SP|VIP|ENG|HIN|BNG|BEN|TAM|TEL)\\s*[:|\\-]\\s*",
                RegexOption.IGNORE_CASE
            ),
            ""
        )
        .replace(Regex("_\\d+$"), "")
        .replace(
            Regex(
                "\\b(4k|uhd|fhd|hd|sd|1080p|720p|480p|360p|hevc|h\\.?265|h\\.?264|backup|feed|alt|mirror|server|live)\\b",
                RegexOption.IGNORE_CASE
            ),
            " "
        )
        .replace(Regex("[^\\p{L}\\p{N}\\s]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return base
}

private fun scoreLiveSourceName(nameOrId: String): Int {
    val s = nameOrId.lowercase()
    return when {
        s.contains("prime x") -> 15
        s.contains("fancode") -> 120
        s.contains("sonyliv") || s.contains("crichd") -> 115
        s.contains("akash go") -> 114
        s.contains("ayna") || s.contains("sony bd") -> 112
        s.contains("zee5 hd") -> 110
        s.contains("waves ott") || s.contains("pluto tv") || s.contains("samsung") || s.contains("tubi tv") -> 108
        s.contains("tapmad") || s.contains("prime live") -> 105
        s.contains("bangla") || s.contains("india 2") || s.contains("pakistan") || s.contains("united states") -> 96
        s.contains("sky sports") || s.contains("free sports") -> 88
        s.contains("jiohotstar") || s.contains("jio cinema") || s.contains("jiotv+") -> 85
        s.contains("india tv") || s == "india" || s == "uk" -> 84
        s.contains("toffee") || s.contains("voot bd") -> 78
        s.contains("sun direct") || s.contains("dish tv") || s.contains("dangal") || s.contains("sun nxt") -> 75
        s.contains("sofast") || s.contains("distro") || s.contains("pishow") -> 70
        s.contains("world tv") -> 60
        else -> 50
    }
}

private fun getNormalizedSourceKey(ch: LiveChannel): String =
    ch.playlistName.ifBlank { "Live Source" }.trim().lowercase()

private fun scoreLiveFeedPriority(ch: LiveChannel): Int {
    var score = 0
    val urlLow = ch.streamUrl.lowercase()
    val isLazy = urlLow.startsWith("stremio-lazy://")
    if (!isLazy) score += 200
    score += scoreLiveSourceName(ch.playlistName)
    val nameLower = ch.name.lowercase()
    if (nameLower.contains("geo-blocked") || nameLower.contains("[geo")) score -= 120
    if (nameLower.contains("not 24/7")) score -= 40
    if (!urlLow.contains("remux=1")) score += 30
    // Tokenless dish.slivcdn.com URLs return Akamai 403 Access Denied without hdnea/token auth
    if (urlLow.contains("slivcdn.com") && !urlLow.contains("hdnea=") && !urlLow.contains("token=")) score -= 140
    // Bangladesh GP-EDGE Akash Go feeds return 403 outside GP network
    if (urlLow.contains("gpcdn.net") && urlLow.contains("/bpk-tv/")) score -= 60
    return score
}

private fun normalizeCatKey(raw: String): String =
    raw.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

private fun channelMatchesCategory(ch: LiveChannel, category: String, favoriteIds: Set<String>): Boolean {
    if (category == "All") return true
    if (category == "Favorites") return favoriteIds.contains(ch.id)
    val g = ch.group.lowercase()
    val n = ch.name.lowercase()
    val p = ch.playlistName.lowercase()
    val c = category.lowercase()
    val gNorm = normalizeCatKey(ch.group)
    val pNorm = normalizeCatKey(ch.playlistName)
    val cNorm = normalizeCatKey(category)
    if (g == c || (cNorm.isNotBlank() && (gNorm == cNorm || pNorm == cNorm))) return true
    val hay = "$g $n $p"

    val isCricketMatch = Regex(
        "\\b(cricket|t20|t10|odi|test match|ipl|bbl|wbbl|psl|cpl|ilt20|il\\s*t20|international league|sa20|bpl|lpl|mlc|wpl|vitality blast|super smash|caribbean premier league|pakistan super league|bangladesh premier league|lanka premier league|major league cricket|abu dhabi t10|ashes|ranji|hundred|willow|cric|pcb|bcci|icc|asia cup|world cup|ptv sports|a sports|ten cricket|star sports|sky sports cricket|fox cricket|super\\s*sport\\s*cricket|scorchers|hurricanes|warriorz|giants|vipers|mi emirates|knight riders|super kings|sunrisers|royals|capitals)\\b",
        RegexOption.IGNORE_CASE
    ).containsMatchIn(hay)

    val isFootballMatch = Regex(
        "\\b(football|soccer|futebol|premiere|epl|efl|premier league|championship|fa cup|carabao|ucl|champions league|europa|conference league|la liga|laliga|serie a|serie b|bundesliga|ligue 1|mls|saudi pro|scottish|celtic|rangers|juventus|inter milan|ac milan|napoli|bayern|dortmund|psg|arsenal|chelsea|liverpool|man city|man utd|manchester united|tottenham|newcastle|aston villa|fifa|uefa|mutv|lfctv|chelsea tv|real madrid|barca|barcelona|sportv|tnt ?sports?|sky sports (?:premier|football)|bein sports|copa)\\b",
        RegexOption.IGNORE_CASE
    ).containsMatchIn(hay)

    return when (c) {
        "cricket" -> isCricketMatch && !isFootballMatch
        "football" -> isFootballMatch && !isCricketMatch
        "sports" -> isCricketMatch || isFootballMatch || Regex(
            "\\b(sport|sports|esportes?|ten|sony|star|espn|fox sports|bein|f1|racing|wwe|ufc|nba|nfl|mlb|nhl|golf|tennis|dazn|tnt sports|sky sports|eurosport|red bull|fancode|crichd|tapmad|t sports)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "news" -> Regex(
            "\\b(news|not[ií]cias?|cnn|bbc|al jazeera|sky news|ndtv|aaj tak|republic|wion|bloomberg|cnbc|msnbc|abp|zee news|france 24|dw|fox news|euronews|reuters|somoy|jamuna|ekattor|dd news|sansad)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "infotainment" -> Regex(
            "\\b(discovery|nat geo|national geographic|history|animal planet|tlc|science|travel|bbc earth|sony bbc|infotainment|docu|knowledge|investigat|wildlife|planet)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "entertainment" -> Regex(
            "\\b(entertain|variedades?|abertos?|drama|comedy|lifestyle|general|geral|series|tv|colors|zeetv|zee tv|sony|sab|star plus|star jalsha|zee bangla|mtv|bravo|tlc|amc|usa network|fx|tnt|tbs|cbs|nbc|abc|fox|dangal)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "movies" -> Regex(
            "\\b(movie|movies|cinema|film|films|filmes?|hbo|star gold|set max|zee cinema|pictures|thriller|action|showtime|cinemax|starz|tcm|paramount|sony max|b4u movies|jio cinema)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "music" -> Regex(
            "\\b(music|mtv|9xm|vh1|b4u music|mastiii|zing|gaan|songs|hits|radio|fm|audio|beats|concert)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "kids" -> Regex(
            "\\b(kid|kids|infantil|crian[cç]as?|cartoon|desenhos?|anim|disney|nick|nickelodeon|pogo|cn|cartoon network|hungama|sonic|baby|pbs kids|boomerang|chutti)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "bangla" -> Regex(
            "\\b(bangla|bengali|kolkata|dhaka|bd|toffee|ayna|jagobd|bdix|voot bd|sony bd|zee bangla|star jalsha|colors bangla|somoy|jamuna|ekattor|independent|channel i|ntv|rtv|atn|gtv|maasranga|boishakhi|t sports|tsports|banglavision|desh tv|deepto)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "india" -> Regex(
            "\\b(india|hindi|desi|star|zee|sony|colors|sab|aaj tak|ndtv|republic|dd |doordarshan|waves|jio|sun|dangal|watcho|tata|fancode ind|sonyliv|voot|b4u|shemaroo|9xm)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "pakistan" -> Regex(
            "\\b(pakistan|pak|ptv|geo|ary|hum|samaa|express|tapmad|a sports|dunya|bol|92 news|abb takk|urdu)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "uk" -> Regex(
            "\\b(uk|united kingdom|british|bbc|itv|channel 4|channel 5|sky|e4|dave|bt sport|tnt sports|talksport|gb news)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        "usa" -> Regex(
            "\\b(usa|united states|us|american|nbc|cbs|abc|fox|espn|cnn|msnbc|cnbc|hbo|showtime|amc|tnt|tbs|fx|usa network|pluto|samsung tv|distro)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(hay)
        else -> g.contains(c)
    }
}

private fun resolveNetworkOrbStyle(name: String): Pair<OrbStyle, Color> {
    val low = name.lowercase()
    return when {
        low.contains("sonyliv") || low.contains("sony liv") -> OrbStyle.SONYLIV to Color(0xFF9333EA)
        low.contains("fancode") -> OrbStyle.FANCODE to Color(0xFFEA580C)
        low.contains("vzy") -> OrbStyle.VZY to Color(0xFFFACC15)
        low.contains("jio") && low.contains("+") -> OrbStyle.JIO_TV_PLUS to Color(0xFFDC2626)
        low.contains("jio") -> OrbStyle.JIO_TV_IN to Color(0xFFDC2626)
        low.contains("tataplay") || low.contains("tata") -> OrbStyle.TATAPLAY to Color(0xFFEC4899)
        low.contains("voot") -> OrbStyle.VOOT_IN to Color(0xFF7C3AED)
        low.contains("toffee") -> OrbStyle.TOFFEE to Color(0xFFDB2777)
        low.contains("zee5 hd") -> OrbStyle.ZEE5_HD to Color(0xFFEC4899)
        low.contains("zee") -> OrbStyle.ZEE5_IND to Color(0xFFEC4899)
        low.contains("akash") -> OrbStyle.AKASH_GO to Color(0xFF0284C7)
        low.contains("pishow") -> OrbStyle.PISHOW to Color(0xFFEA580C)
        low.contains("sony") -> OrbStyle.SONY_IN to Color(0xFFDC2626)
        low.contains("bangla") -> OrbStyle.FLAG_BANGLA to Color(0xFF006A4E)
        low.contains("india") -> OrbStyle.FLAG_INDIA to Color(0xFFF97316)
        low.contains("pakistan") -> OrbStyle.FLAG_PAKISTAN to Color(0xFF16A34A)
        low.contains("uk") -> OrbStyle.FLAG_UK to Color(0xFF2563EB)
        low.contains("usa") || low.contains("united states") -> OrbStyle.FLAG_USA to Color(0xFF3B82F6)
        low.contains("world") -> OrbStyle.WORLD_TV to Color(0xFF0284C7)
        else -> OrbStyle.GENERIC to Color(0xFF3B82F6)
    }
}

private fun resolvePreviewAccent(group: String, name: String): Pair<Color, Color> {
    val hay = "$group $name".lowercase()
    return when {
        Regex("\\b(cricket|ipl|psl|willow|cric)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
            Color(0x3D10B981) to Color(0x29F59E0B)
        Regex("\\b(football|soccer|epl|ucl|liga|serie|bundesliga)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
            Color(0x423B82F6) to Color(0x2610B981)
        Regex("\\b(sport|racing|f1|ufc|nba|nfl|espn|ten)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
            Color(0x3DE50914) to Color(0x24F97316)
        Regex("\\b(news|cnn|bbc|bloomberg|cnbc|ndtv)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
            Color(0x3806B6D4) to Color(0x243B82F6)
        Regex("\\b(movie|cinema|film|hbo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
            Color(0x3D8B5CF6) to Color(0x24E50914)
        Regex("\\b(kid|cartoon|disney|nick)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
            Color(0x3D14B8A6) to Color(0x24FACC15)
        else -> Color(0x333B82F6) to Color(0x1F94A3B8)
    }
}

private fun buildLogoCandidates(rawUrl: String?, serverBase: String): List<String> {
    val clean = rawUrl?.trim().orEmpty()
    if (clean.isBlank()) return emptyList()
    val lower = clean.lowercase()
    if (lower in setOf("null", "undefined", "none", "n/a", "false", "-") ||
        lower.contains("iconexperience.com") ||
        lower.contains("/unknown.png")
    ) {
        return emptyList()
    }
    val proxied = AvoRepository.tmdbImageProxyUrl(serverBase, clean)
    return buildList {
        if (clean.startsWith("http://", ignoreCase = true) && !proxied.isNullOrBlank()) {
            // Cleartext HTTP images fail on Android 9+ unless proxied over HTTPS first
            add(proxied)
            add(clean)
        } else {
            add(clean)
            if (!proxied.isNullOrBlank()) add(proxied)
        }
    }.distinct()
}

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
    val serverBase = remember(repository) { repository.baseUrl() }

    val initialChannels = remember(repository) { repository.getCachedLiveChannelsSnapshot().orEmpty() }
    val initialBaseEvents = remember(repository) { repository.getCachedLiveEventsSnapshot().orEmpty() }
    val initialMergedEvents = remember(initialBaseEvents, initialChannels) {
        if (initialBaseEvents.isEmpty() && initialChannels.isEmpty()) emptyList()
        else repository.mergeLiveEventsWithChannels(initialBaseEvents, initialChannels)
    }

    var channels by remember { mutableStateOf(initialChannels) }
    var events by remember { mutableStateOf(initialMergedEvents) }
    var categoryLogos by remember { mutableStateOf(repository.getPlayFyCategoryLogos()) }
    var playfyCategoriesOrdered by remember { mutableStateOf(repository.getPlayFyCategoriesOrdered()) }
    var loading by remember { mutableStateOf(initialMergedEvents.isEmpty() && initialChannels.isEmpty()) }
    var channelsLoading by remember { mutableStateOf(initialChannels.isEmpty()) }
    var refreshing by remember { mutableStateOf(false) }
    var activeLoadJob by remember { mutableStateOf<Job?>(null) }

    var activeTab by remember { mutableStateOf("events") } // "events" | "channels"
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var selectedNetworkId by remember { mutableStateOf<String?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var visibleCount by remember { mutableIntStateOf(LIVE_PAGE_SIZE) }

    var selectedSportFilter by remember { mutableStateOf("All") }
    var selectedStatusFilter by remember { mutableStateOf("All") } // "All" | "live" | "upcoming" | "recent"
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var resolvingChannelId by remember { mutableStateOf<String?>(null) }
    var resolvingEventId by remember { mutableStateOf<String?>(null) }
    var pickerTitle by remember { mutableStateOf("") }
    var pickerSubtitle by remember { mutableStateOf("") }
    var pickerFeeds by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var pickerPendingSiblings by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(selectedCategoryId, selectedNetworkId, searchQuery, favoritesOnly) {
        visibleCount = LIVE_PAGE_SIZE
    }

    fun loadAll(isManualRefresh: Boolean = false) {
        activeLoadJob?.cancel()
        activeLoadJob = scope.launch {
            if (isManualRefresh) {
                refreshing = true
            } else {
                if (events.isEmpty()) loading = true
                if (channels.isEmpty()) channelsLoading = true
            }
            try {
                // Fetch PlayFy events + all Live TV channels once in parallel
                val channelsDeferred = async { repository.getLiveChannels(forceRefresh = isManualRefresh) }
                val eventsDeferred = async { repository.getLiveEvents(emptyList(), forceRefresh = isManualRefresh) }

                val baseEvents = eventsDeferred.await()
                val logosNow = repository.getPlayFyCategoryLogos()
                if (logosNow.isNotEmpty()) categoryLogos = logosNow
                val orderedNow = repository.getPlayFyCategoriesOrdered()
                if (orderedNow.isNotEmpty()) playfyCategoriesOrdered = orderedNow

                events = if (channels.isNotEmpty()) {
                    repository.mergeLiveEventsWithChannels(baseEvents, channels)
                } else {
                    baseEvents
                }
                loading = false

                val chList = channelsDeferred.await()
                channels = chList
                categoryLogos = repository.getPlayFyCategoryLogos()
                playfyCategoriesOrdered = repository.getPlayFyCategoriesOrdered()
                events = repository.mergeLiveEventsWithChannels(baseEvents, chList)
            } catch (_: Exception) {
            } finally {
                loading = false
                channelsLoading = false
                refreshing = false
            }
        }
    }

    LaunchedEffect(Unit) { loadAll(false) }

    fun launchChannelWithFailover(
        primary: LiveChannel,
        siblingFeeds: List<LiveChannel> = emptyList(),
        overrideTitle: String? = null
    ) {
        val displayTitle = overrideTitle?.takeIf { it.isNotBlank() } ?: primary.name
        val directBackups = mutableListOf<Triple<String, Map<String, String>, Pair<String, com.ariful.euthopiar.data.LiveDrmConfig?>>>()
        val lazyBackups = mutableListOf<Triple<String, Map<String, String>, Pair<String, com.ariful.euthopiar.data.LiveDrmConfig?>>>()
        val seen = hashSetOf(primary.streamUrl)

        fun pushMirror(
            url: String,
            hdrs: Map<String, String>,
            fmt: String,
            drmCfg: com.ariful.euthopiar.data.LiveDrmConfig?,
            sourceLabel: String = ""
        ) {
            if (url.isBlank() || !seen.add(url)) return
            val enrichedHdrs = if (url.startsWith("stremio-lazy://", ignoreCase = true) && sourceLabel.isNotBlank()) {
                hdrs + ("X-Source-Label" to sourceLabel)
            } else hdrs
            val entry = Triple(url, enrichedHdrs, fmt to drmCfg)
            if (url.startsWith("stremio-lazy://", ignoreCase = true)) {
                if (lazyBackups.size < 8) lazyBackups.add(entry)
            } else {
                if (directBackups.size < 12) directBackups.add(entry)
            }
        }

        primary.fallbackUrls.forEachIndexed { idx, fUrl ->
            pushMirror(
                fUrl,
                primary.fallbackHeaders.getOrNull(idx) ?: primary.headers,
                primary.fallbackFormats.getOrNull(idx) ?: primary.format,
                primary.fallbackDrms.getOrNull(idx),
                primary.playlistName
            )
        }
        siblingFeeds.forEach { sib ->
            if (sib.streamUrl != primary.streamUrl) {
                pushMirror(sib.streamUrl, sib.headers, sib.format, sib.drm, sib.playlistName)
            }
            sib.fallbackUrls.forEachIndexed { idx, fUrl ->
                pushMirror(
                    fUrl,
                    sib.fallbackHeaders.getOrNull(idx) ?: sib.headers,
                    sib.fallbackFormats.getOrNull(idx) ?: sib.format,
                    sib.fallbackDrms.getOrNull(idx),
                    sib.playlistName
                )
            }
        }

        val allBackups = (directBackups + lazyBackups).take(16)
        onPlayLiveChannel(
            primary.copy(
                name = displayTitle,
                fallbackUrls = allBackups.map { it.first },
                fallbackHeaders = allBackups.map { it.second },
                fallbackFormats = allBackups.map { it.third.first },
                fallbackDrms = allBackups.map { it.third.second }
            )
        )
    }

    fun openChannelPlayback(
        ch: LiveChannel,
        overrideTitle: String? = null,
        siblingFeeds: List<LiveChannel> = emptyList()
    ) {
        val displayTitle = overrideTitle?.takeIf { it.isNotBlank() } ?: ch.name
        if (ch.streamUrl.startsWith("stremio-lazy://", ignoreCase = true) || ch.streamUrl.isBlank()) {
            if (resolvingChannelId != null || resolvingEventId != null) return
            scope.launch {
                resolvingChannelId = ch.id
                try {
                    val streams = repository.resolveLiveStreams(ch.id)
                    when {
                        streams.isEmpty() -> {
                            val nextDirect = siblingFeeds.firstOrNull {
                                it.streamUrl.isNotBlank() && !it.streamUrl.startsWith("stremio-lazy://", true)
                            }
                            if (nextDirect != null) {
                                launchChannelWithFailover(
                                    primary = nextDirect.copy(logo = ch.logo ?: nextDirect.logo),
                                    siblingFeeds = siblingFeeds.filter { it.streamUrl != nextDirect.streamUrl },
                                    overrideTitle = displayTitle
                                )
                            } else {
                                Toast.makeText(context, "Stream offline for $displayTitle. Try another feed.", Toast.LENGTH_SHORT).show()
                            }
                        }
                        streams.size == 1 -> {
                            launchChannelWithFailover(
                                primary = streams.first().copy(logo = ch.logo ?: streams.first().logo),
                                siblingFeeds = siblingFeeds,
                                overrideTitle = displayTitle
                            )
                        }
                        else -> {
                            pickerTitle = displayTitle
                            pickerSubtitle = "Select broadcast feed (${streams.size} available)"
                            pickerPendingSiblings = siblingFeeds
                            pickerFeeds = streams.map { s -> s.copy(logo = ch.logo ?: s.logo) }
                        }
                    }
                } finally {
                    resolvingChannelId = null
                }
            }
        } else {
            launchChannelWithFailover(
                primary = ch,
                siblingFeeds = siblingFeeds,
                overrideTitle = displayTitle
            )
        }
    }

    fun handlePlayGroup(entry: GroupedChannelEntry) {
        val allFeeds = (listOf(entry.primary) + entry.feeds.filter { it.id != entry.primary.id })
        val directFeeds = allFeeds.filter {
            it.streamUrl.isNotBlank() && !it.streamUrl.startsWith("stremio-lazy://", ignoreCase = true)
        }
        val lazyFeeds = allFeeds.filter {
            it.streamUrl.startsWith("stremio-lazy://", ignoreCase = true)
        }
        if (directFeeds.isNotEmpty()) {
            // Keep direct feeds first for instant start, AND preserve CricFy lazy mirrors at the tail for automatic failover!
            launchChannelWithFailover(
                primary = directFeeds.first(),
                siblingFeeds = directFeeds.drop(1) + lazyFeeds,
                overrideTitle = entry.displayName
            )
            return
        }
        if (allFeeds.size > 1) {
            pickerTitle = entry.displayName
            pickerSubtitle = "Select broadcast feed (${allFeeds.size} available)"
            pickerPendingSiblings = allFeeds
            pickerFeeds = allFeeds
        } else {
            openChannelPlayback(entry.primary, overrideTitle = entry.displayName)
        }
    }

    fun openEventPlayback(ev: LiveEventItem) {
        if (resolvingEventId != null || resolvingChannelId != null) return

        if (ev.status == "upcoming" && !ev.hasDedicatedStream && ev.channels.isEmpty()) {
            Toast.makeText(
                context,
                "Match hasn't started yet · Broadcast streams open near kick-off.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val hasDirectPlayableInList = ev.channels.any {
            it.streamUrl.isNotBlank() && !it.streamUrl.startsWith("stremio-lazy://", ignoreCase = true)
        }
        val chId = ev.channelId
        if (chId != null && chId.startsWith("event:", ignoreCase = true) && !hasDirectPlayableInList) {
            scope.launch {
                resolvingEventId = ev.id
                try {
                    val streams = repository.resolveLiveStreams(chId)
                    when {
                        streams.size == 1 -> {
                            val s = streams.first()
                            launchChannelWithFailover(
                                primary = s.copy(logo = ev.imageUrl ?: ev.teamAFlag ?: s.logo),
                                siblingFeeds = ev.channels,
                                overrideTitle = ev.title
                            )
                        }
                        streams.size > 1 -> {
                            pickerTitle = ev.title
                            pickerSubtitle = "Verified match feeds (${streams.size} servers)"
                            pickerPendingSiblings = ev.channels
                            pickerFeeds = streams
                        }
                        ev.channels.isNotEmpty() -> {
                            if (ev.channels.size == 1) {
                                openChannelPlayback(ev.channels.first(), overrideTitle = ev.title, siblingFeeds = ev.channels)
                            } else {
                                pickerTitle = ev.title
                                pickerSubtitle = "Select match broadcast feed (${ev.channels.size} available)"
                                pickerPendingSiblings = emptyList()
                                pickerFeeds = ev.channels
                            }
                        }
                        else -> {
                            val msg = if (ev.status == "upcoming") {
                                "Match hasn't started yet · Broadcast streams open near kick-off."
                            } else {
                                "Broadcast feeds unavailable right now."
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                } finally {
                    resolvingEventId = null
                }
            }
            return
        }

        if (ev.channels.size > 1) {
            pickerTitle = ev.title
            pickerSubtitle = "Select match broadcast feed (${ev.channels.size} available)"
            pickerPendingSiblings = emptyList()
            pickerFeeds = ev.channels
            return
        }

        val singleCh = ev.channels.firstOrNull()
        if (singleCh != null) {
            openChannelPlayback(singleCh, overrideTitle = ev.title, siblingFeeds = ev.channels)
            return
        }

        if (!chId.isNullOrBlank()) {
            scope.launch {
                resolvingEventId = ev.id
                try {
                    val streams = repository.resolveLiveStreams(chId)
                    when {
                        streams.size == 1 -> launchChannelWithFailover(streams.first(), overrideTitle = ev.title)
                        streams.size > 1 -> {
                            pickerTitle = ev.title
                            pickerSubtitle = "Select match broadcast feed (${streams.size} available)"
                            pickerPendingSiblings = emptyList()
                            pickerFeeds = streams
                        }
                        else -> {
                            val msg = if (ev.status == "upcoming") {
                                "Match hasn't started yet · Broadcast streams open near kick-off."
                            } else {
                                "Broadcast feeds unavailable right now."
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                } finally {
                    resolvingEventId = null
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

    fun resolveTileLogoUrl(id: String, label: String, networkKey: String? = null): String? {
        val k = id.trim().lowercase()
        val l = label.trim().lowercase()
        if (k == "all" || k == "favorites") return null
        val alnumId = k.replace(Regex("[^a-z0-9]+"), "")
        val alnumLabel = l.replace(Regex("[^a-z0-9]+"), "")
        val aliasCandidates = buildList {
            add(id.trim())
            add(k)
            add(l)
            if (alnumId.isNotBlank()) add(alnumId)
            if (alnumLabel.isNotBlank()) add(alnumLabel)
            when {
                k == "usa" || k == "united states" || k.contains("united states") -> {
                    add("united states"); add("unitedstates"); add("united states v2"); add("usa"); add("us")
                }
                k == "uk" || k.contains("sky sports") || k.contains("free sports") -> {
                    add("uk"); add("unitedkingdom"); add("british")
                }
                k == "bangla" || k.contains("bangla") || k.contains("jagobd") || k.contains("ayna") || k.contains("bdix") -> {
                    add("bangla"); add("bangladesh"); add("bd")
                }
                k == "india" || k == "india tv" || k == "india tv 2" || k == "india 2" -> {
                    add("india"); add("india 2"); add("india2")
                }
                k == "pakistan" || k.contains("pakistan") -> {
                    add("pakistan"); add("pak")
                }
                k.contains("fancode") -> {
                    add("fancode (ind)"); add("fancodeind"); add("fancode bd"); add("fancode np"); add("fancode sl")
                }
                k.contains("sonyliv") || k.contains("sony liv") -> {
                    add("sonyliv"); add("sony (ind)")
                }
                k.contains("sony") -> {
                    add("sony (ind)"); add("sonyind"); add("sonyliv")
                }
                k.contains("zee5 hd") || k.contains("zee5 live") || k.contains("zee5") -> {
                    add("zee5 hd"); add("zee5 (ind)"); add("zee5hd"); add("zee5ind")
                }
                k.contains("jiotv+") || k.contains("jio tv+") -> {
                    add("jio tv+ (ind)"); add("jiotvplusind"); add("jio tv (ind)")
                }
                k.contains("jio") || k.contains("hotstar") -> {
                    add("jio tv (ind)"); add("jio tv+ (ind)"); add("jiotvind")
                }
                k.contains("tata") -> {
                    add("tataplay (ind)"); add("tataplayind")
                }
                k.contains("voot") -> {
                    add("voot (ind)"); add("vootind")
                }
                k.contains("vzy") -> add("vzy")
                k.contains("toffee") -> add("toffee")
                k.contains("tapmad") -> {
                    add("tapmad pk"); add("tapmadpk")
                }
                k.contains("akash") -> {
                    add("akash go"); add("akashgo")
                }
                k.contains("pishow") -> add("pishow")
                k.contains("sun nxt") || k.contains("sun direct") -> {
                    add("sun nxt"); add("sunnxt")
                }
                k.contains("tubi") -> {
                    add("tubi tv"); add("tubitv")
                }
                k.contains("world tv") -> {
                    add("world tv"); add("worldtv")
                }
                k.contains("icc") || k == "cricket" || k == "sports" -> {
                    add("icc tv"); add("icctv"); add("fancode (ind)"); add("sonyliv")
                }
            }
        }
        for (key in aliasCandidates) {
            categoryLogos[key]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        categoryLogos.entries.firstOrNull { (catKey, url) ->
            val catAlnum = catKey.lowercase().replace(Regex("[^a-z0-9]+"), "")
            url.isNotBlank() && alnumLabel.isNotBlank() &&
                (catAlnum == alnumLabel || (alnumId.length >= 3 && catAlnum.contains(alnumId)))
        }?.value?.let { return it }

        if (!networkKey.isNullOrBlank()) {
            channels.firstOrNull { ch ->
                getNormalizedSourceKey(ch) == networkKey && buildLogoCandidates(ch.logo, serverBase).isNotEmpty()
            }?.logo?.let { return it }
        }
        return null
    }

    // Build dynamic Categories matching PlayFy order & logos + webapp LiveTvScreen.tsx
    val categoryTiles = remember(channels, categoryLogos, playfyCategoriesOrdered, favoriteChannelIds, serverBase) {
        if (channels.isEmpty()) {
            return@remember CURATED_CATEGORIES_SPEC.map { spec ->
                LiveHubTile(
                    id = spec.id,
                    label = spec.label,
                    icon = spec.icon,
                    orbStyle = spec.orbStyle,
                    glowColor = spec.glowColor,
                    count = 0,
                    customLogoUrl = resolveTileLogoUrl(spec.id, spec.label)
                )
            }
        }

        val buckets = linkedMapOf<String, CatBucket>()
        for (ch in channels) {
            val rawLabel = ch.group.ifBlank { ch.playlistName }.ifBlank { "General" }.trim()
            val key = normalizeCatKey(rawLabel).ifBlank { "general" }
            val validLogo = ch.logo?.takeIf { buildLogoCandidates(it, serverBase).isNotEmpty() }
            val existing = buckets[key]
            if (existing == null) {
                buckets[key] = CatBucket(rawLabel, 1, validLogo)
            } else {
                existing.count += 1
                if (existing.sampleLogo == null && validLogo != null) {
                    existing.sampleLogo = validLogo
                }
            }
        }

        val playfyOrder = hashMapOf<String, Int>()
        val playfyMetaMap = hashMapOf<String, AvoRepository.PlayFyCategoryMeta>()
        playfyCategoriesOrdered.forEachIndexed { idx, meta ->
            val mk = normalizeCatKey(meta.title)
            if (mk.isNotBlank()) {
                playfyOrder[mk] = idx
                playfyMetaMap[mk] = meta
            }
        }

        val dynamicTiles = buckets.entries
            .sortedWith(
                compareBy<Map.Entry<String, CatBucket>>(
                    { playfyOrder[it.key] ?: 500 },
                    { -it.value.count },
                    { it.value.label.lowercase() }
                )
            )
            .map { (key, info) ->
                val directMeta: AvoRepository.PlayFyCategoryMeta? =
                    playfyMetaMap[key] ?: playfyCategoriesOrdered.firstOrNull { m ->
                        val mk = normalizeCatKey(m.title)
                        mk.isNotBlank() && (mk.contains(key) || key.contains(mk))
                    }
                val directLogo = directMeta?.imageUrl?.takeIf { candidate ->
                    buildLogoCandidates(candidate, serverBase).isNotEmpty()
                }
                val logoUrl = directLogo
                    ?: resolveTileLogoUrl(info.label, info.label)
                    ?: info.sampleLogo
                val (orb, glow) = resolveNetworkOrbStyle(info.label)
                LiveHubTile(
                    id = info.label,
                    label = info.label,
                    icon = Icons.Rounded.Tv,
                    orbStyle = orb,
                    glowColor = glow,
                    count = info.count,
                    customLogoUrl = logoUrl
                )
            }

        val favCount = channels.count { favoriteChannelIds.contains(it.id) }
        val allTile = LiveHubTile(
            id = "All",
            label = "All Live",
            icon = Icons.Rounded.Tv,
            orbStyle = OrbStyle.ALL,
            glowColor = Color(0xFF3B82F6),
            count = channels.size,
            customLogoUrl = null
        )
        val favTile = if (favCount > 0) {
            LiveHubTile(
                id = "Favorites",
                label = "Favorites",
                icon = Icons.Rounded.Favorite,
                orbStyle = OrbStyle.FAVORITES,
                glowColor = Color(0xFFEF4444),
                count = favCount,
                customLogoUrl = null
            )
        } else null

        listOfNotNull(allTile, favTile) + dynamicTiles
    }

    // Build Broadcast Networks dynamically from loaded PlayFy/CricFy channels using authentic PlayFy & CricFy logos
    val networkTiles = remember(channels, categoryLogos) {
        val map = linkedMapOf<String, Pair<String, Int>>()
        for (ch in channels) {
            val key = getNormalizedSourceKey(ch)
            val display = sanitizeSourceDisplayName(ch.playlistName)
            val existing = map[key]
            if (existing == null) {
                map[key] = display to 1
            } else {
                map[key] = existing.first to (existing.second + 1)
            }
        }
        map.entries
            .sortedByDescending { scoreLiveSourceName(it.value.first) }
            .map { (key, info) ->
                val (display, count) = info
                val (orb, glow) = resolveNetworkOrbStyle(display)
                LiveHubTile(
                    id = key,
                    label = display,
                    icon = Icons.Rounded.Tv,
                    orbStyle = orb,
                    glowColor = glow,
                    count = count,
                    customLogoUrl = resolveTileLogoUrl(key, display, networkKey = key)
                )
            }
    }

    // Grouped channels for TV Channels drilldown / search
    val groupedChannels = remember(channels, selectedCategoryId, selectedNetworkId, searchQuery, favoritesOnly, favoriteChannelIds) {
        val q = searchQuery.trim().lowercase()
        val terms = if (q.isNotBlank()) q.split(Regex("\\s+")).filter { it.isNotBlank() } else emptyList()

        val filtered = channels.filter { ch ->
            if (selectedNetworkId != null && getNormalizedSourceKey(ch) != selectedNetworkId) return@filter false
            val matchesCat = if (terms.isNotEmpty() || selectedCategoryId == null || selectedCategoryId == "Favorites") {
                true
            } else {
                channelMatchesCategory(ch, selectedCategoryId!!, favoriteChannelIds)
            }
            if (!matchesCat) return@filter false
            if (terms.isEmpty()) return@filter true
            val searchable = "${ch.name} ${ch.group} ${ch.playlistName}".lowercase()
            terms.all { searchable.contains(it) }
        }

        val groupMap = linkedMapOf<String, MutableList<LiveChannel>>()
        for (ch in filtered) {
            val cleanName = cleanChannelBaseName(ch.name).ifBlank { ch.name.trim() }
            val key = cleanName.lowercase()
            val list = groupMap.getOrPut(key) { mutableListOf() }
            if (list.none { it.streamUrl.trim() == ch.streamUrl.trim() }) {
                list.add(ch)
            }
        }

        groupMap.entries.mapNotNull { (key, feeds) ->
            if (favoritesOnly && feeds.none { favoriteChannelIds.contains(it.id) }) return@mapNotNull null
            val sorted = feeds.sortedByDescending { scoreLiveFeedPriority(it) }
            val primary = sorted.first()
            GroupedChannelEntry(
                key = key,
                displayName = cleanChannelBaseName(primary.name).ifBlank { primary.name.trim() },
                primary = primary,
                feeds = sorted
            )
        }.sortedWith(
            compareByDescending<GroupedChannelEntry> { entry ->
                val nameLow = entry.primary.name.lowercase()
                when {
                    nameLow.contains("geo-blocked") || nameLow.contains("[geo") -> -1
                    scoreLiveSourceName(entry.primary.playlistName) >= 90 -> 2
                    else -> 1
                }
            }.thenByDescending { scoreLiveFeedPriority(it.primary) }
        )
    }

    val pagedGroups = remember(groupedChannels, visibleCount) {
        groupedChannels.take(visibleCount)
    }

    val spotlightEntry = remember(groupedChannels, favoriteChannelIds) {
        groupedChannels.firstOrNull {
            channelMatchesCategory(it.primary, "Cricket", favoriteChannelIds) ||
                channelMatchesCategory(it.primary, "Football", favoriteChannelIds)
        } ?: groupedChannels.firstOrNull()
    }

    // PlayFy + CricFy Events filtered by sport & search
    val sportFilteredEvents = remember(events, selectedSportFilter, searchQuery) {
        val q = searchQuery.trim()
        events.filter { ev ->
            val sportOk = when (selectedSportFilter) {
                "All" -> true
                "Sports" -> ev.category.equals("Sports", true) ||
                    ev.category !in setOf("Cricket", "Football", "Combat", "Motorsport", "Basketball")
                "Combat" -> ev.category.equals("Combat", true) ||
                    Regex("combat|wwe|ufc|nxt|mma|boxing", RegexOption.IGNORE_CASE).containsMatchIn("${ev.title} ${ev.league} ${ev.matchType}")
                else -> ev.category.equals(selectedSportFilter, true) ||
                    ev.matchType.contains(selectedSportFilter, true)
            }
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

    val activeHeaderTile = remember(selectedCategoryId, selectedNetworkId, categoryTiles, networkTiles, favoritesOnly) {
        when {
            favoritesOnly || selectedCategoryId == "Favorites" ->
                categoryTiles.firstOrNull { it.id == "Favorites" }
            selectedNetworkId != null ->
                networkTiles.firstOrNull { it.id == selectedNetworkId }
            selectedCategoryId != null ->
                categoryTiles.firstOrNull { it.id == selectedCategoryId }
            else -> null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06080F))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x2AE50914),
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
            // Compact Webapp-Matched Top Header: "Live TV" + Favorites / Search / Refresh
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
                    Text(
                        text = "Live TV",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (activeTab == "channels" && groupedChannels.isNotEmpty()) {
                        Text(
                            text = "${groupedChannels.size} ch",
                            color = AvoColors.TextMuted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (favoritesOnly) Color(0xFFE50914) else Color(0xFF101524))
                            .border(
                                1.dp,
                                if (favoritesOnly) Color(0xFFE50914) else Color.White.copy(alpha = 0.14f),
                                CircleShape
                            )
                            .clickable {
                                val next = !favoritesOnly
                                favoritesOnly = next
                                if (next) {
                                    activeTab = "channels"
                                    selectedCategoryId = "Favorites"
                                    selectedNetworkId = null
                                } else if (selectedCategoryId == "Favorites") {
                                    selectedCategoryId = null
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (favoritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorites",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (showSearch) Color.White.copy(alpha = 0.22f) else Color(0xFF101524))
                            .border(
                                1.dp,
                                if (showSearch) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f),
                                CircleShape
                            )
                            .clickable {
                                showSearch = !showSearch
                                if (!showSearch) searchQuery = ""
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF101524))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable { if (!refreshing) loadAll(true) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (refreshing) {
                            Material3ExpressiveLoader(size = 18.dp, color = Color.White)
                        } else {
                            Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // 2-Tab Mode Switcher matching Webapp: Live Events | TV Channels
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0E1422))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    Triple("events", "Live Events", Icons.Rounded.Radio),
                    Triple("channels", "TV Channels", Icons.Rounded.Tv)
                ).forEach { (key, label, icon) ->
                    val selected = activeTab == key
                    val pillBrush = when {
                        selected && key == "events" -> Brush.horizontalGradient(listOf(Color(0xFF3B82F6), Color(0xFF06B6D4)))
                        selected && key == "channels" -> Brush.horizontalGradient(listOf(Color(0xFFE50914), Color(0xFFE11D48)))
                        else -> SolidColor(Color.Transparent)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(pillBrush)
                            .clickable {
                                activeTab = key
                                if (key == "events") {
                                    selectedCategoryId = null
                                    selectedNetworkId = null
                                    favoritesOnly = false
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) Color.White else Color(0xFF94A3B8),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            color = if (selected) Color.White else Color(0xFFCBD5E1),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Expandable Search Bar
            AnimatedVisibility(visible = showSearch) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF101523))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (activeTab == "events") {
                                    "Search match, team, or tournament..."
                                } else {
                                    "Search channels, Cricket, Football, News..."
                                },
                                color = Color.White.copy(alpha = 0.42f),
                                fontSize = 13.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                            cursorBrush = SolidColor(Color(0xFF3B82F6)),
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

            if (activeTab == "events") {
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

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "liveTvBody",
                modifier = Modifier.weight(1f)
            ) { mode ->
                if (loading && channels.isEmpty() && events.isEmpty() && mode == "events") {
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
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(Icons.Rounded.LiveTv, null, tint = AvoColors.TextMuted, modifier = Modifier.size(40.dp))
                                Text(
                                    text = if (events.isEmpty()) "No matches loaded right now" else "No matches in this filter",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (events.isEmpty()) "Tap Retry to reload live sports or browse TV Channels." else "Try All Matches or switch to TV Channels.",
                                    color = AvoColors.TextMuted,
                                    fontSize = 12.5.sp,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (selectedSportFilter != "All" || selectedStatusFilter != "All" || searchQuery.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    selectedSportFilter = "All"
                                                    selectedStatusFilter = "All"
                                                    searchQuery = ""
                                                }
                                                .padding(horizontal = 14.dp, vertical = 9.dp)
                                        ) {
                                            Text("Reset Filters", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    if (events.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFE50914))
                                                .clickable { if (!refreshing) loadAll(true) }
                                                .padding(horizontal = 14.dp, vertical = 9.dp)
                                        ) {
                                            Text("Retry", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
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
                                    serverBase = serverBase,
                                    onWatch = { openEventPlayback(ev) }
                                )
                            }
                        }
                    }
                } else {
                    // TV Channels Tab — exact parity with Webapp LiveTvScreen.tsx (Hub + Drilldown)
                    val showChannelDrilldown = selectedCategoryId != null ||
                        selectedNetworkId != null ||
                        searchQuery.isNotBlank() ||
                        favoritesOnly

                    if (!showChannelDrilldown) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 165.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "catHubHeader") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Categories",
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(50))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${categoryTiles.size} collections",
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }

                            val catRows = categoryTiles.chunked(3)
                            items(catRows.size, key = { "catrow-$it" }) { rowIdx ->
                                val rowItems = catRows[rowIdx]
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { tile ->
                                        LiveHubGlassTile(
                                            tile = tile,
                                            isActive = selectedNetworkId == null && selectedCategoryId == tile.id && !favoritesOnly,
                                            showCount = channels.isNotEmpty(),
                                            serverBase = serverBase,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                selectedNetworkId = null
                                                selectedCategoryId = tile.id
                                                favoritesOnly = tile.id == "Favorites"
                                            }
                                        )
                                    }
                                    repeat((3 - rowItems.size).coerceAtLeast(0)) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }

                            item(key = "netHubHeader") {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Broadcast Networks",
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(50))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                networkTiles.isNotEmpty() -> "${networkTiles.size} live ${if (networkTiles.size == 1) "source" else "sources"}"
                                                channelsLoading -> "Loading..."
                                                else -> "0 sources"
                                            },
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }

                            if (channelsLoading && networkTiles.isEmpty()) {
                                items(3, key = { "netskel-$it" }) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        repeat(3) {
                                            ShimmerBox(
                                                modifier = Modifier.weight(1f).height(114.dp),
                                                shape = RoundedCornerShape(22.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                val netRows = networkTiles.chunked(3)
                                items(netRows.size, key = { "netrow-$it" }) { rowIdx ->
                                    val rowItems = netRows[rowIdx]
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { tile ->
                                            LiveHubGlassTile(
                                                tile = tile,
                                                isActive = selectedNetworkId == tile.id,
                                                showCount = true,
                                                serverBase = serverBase,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    selectedCategoryId = "All"
                                                    favoritesOnly = false
                                                    selectedNetworkId = tile.id
                                                }
                                            )
                                        }
                                        repeat((3 - rowItems.size).coerceAtLeast(0)) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Inside TV Channels Drilldown — matching LiveTvScreen.tsx lines 1019-1572
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 165.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (searchQuery.isBlank() && activeHeaderTile != null) {
                                item(key = "activeCategoryBar") {
                                    val subtitle = when {
                                        selectedNetworkId != null -> "Broadcast Network"
                                        selectedCategoryId == "All" -> "All Live Channels"
                                        else -> "Category"
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Color(0xFF0E1422))
                                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(Color.White.copy(alpha = 0.07f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
                                                    .clickable {
                                                        selectedCategoryId = null
                                                        selectedNetworkId = null
                                                        favoritesOnly = false
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                Text("Categories", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }

                                            LiveCategoryOrb(tile = activeHeaderTile, sizeDp = 34, serverBase = serverBase)

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = activeHeaderTile.label,
                                                    color = Color.White,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "$subtitle · ${groupedChannels.size} channels",
                                                    color = AvoColors.TextMuted,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        // Quick Horizontal Category Switcher matching webapp
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            items(categoryTiles, key = { "catpill-${it.id}" }) { cat ->
                                                val isSel = selectedNetworkId == null && selectedCategoryId == cat.id
                                                Row(
                                                    modifier = Modifier
                                                        .height(38.dp)
                                                        .clip(RoundedCornerShape(11.dp))
                                                        .background(if (isSel) Color(0xFFE50914) else Color.White.copy(alpha = 0.05f))
                                                        .border(
                                                            1.dp,
                                                            if (isSel) Color(0xFFE50914) else Color.White.copy(alpha = 0.10f),
                                                            RoundedCornerShape(11.dp)
                                                        )
                                                        .clickable {
                                                            selectedNetworkId = null
                                                            selectedCategoryId = cat.id
                                                            favoritesOnly = cat.id == "Favorites"
                                                        }
                                                        .padding(horizontal = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = cat.icon,
                                                        contentDescription = null,
                                                        tint = if (isSel) Color.White else AvoColors.TextMuted,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = cat.label,
                                                        color = if (isSel) Color.White else Color(0xFFCBD5E1),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Featured Broadcast Spotlight Banner (when viewing All Live without search/network/favorites)
                            if (spotlightEntry != null &&
                                selectedCategoryId == "All" &&
                                selectedNetworkId == null &&
                                searchQuery.isBlank() &&
                                !favoritesOnly
                            ) {
                                item(key = "spotlightBanner") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0x30E50914), Color(0x223B82F6), Color(0xEB0D121E))
                                                )
                                            )
                                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(modifier = Modifier.width(116.dp)) {
                                                ChannelPreviewThumbnail(
                                                    channel = spotlightEntry.primary,
                                                    serverBase = serverBase,
                                                    compact = true
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = "FEATURED BROADCAST · LIVE NOW",
                                                    color = Color(0xFFFB7185),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.7.sp
                                                )
                                                Text(
                                                    text = spotlightEntry.displayName,
                                                    color = Color.White,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val backupNote = if (spotlightEntry.feeds.size > 1) {
                                                    " · ${spotlightEntry.feeds.size} Backup Feeds"
                                                } else ""
                                                Text(
                                                    text = "${spotlightEntry.primary.group.ifBlank { "Live TV" }} · ${sanitizeSourceDisplayName(spotlightEntry.primary.playlistName)}$backupNote",
                                                    color = Color(0xFFCBD5E1),
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(Color(0xFFE50914))
                                                    .clickable { handlePlayGroup(spotlightEntry) },
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text("Watch Live", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(Color.White.copy(alpha = 0.08f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
                                                    .clickable {
                                                        selectedNetworkId = null
                                                        selectedCategoryId = "Cricket"
                                                    }
                                                    .padding(horizontal = 14.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("Cricket", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(Color.White.copy(alpha = 0.08f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
                                                    .clickable {
                                                        selectedNetworkId = null
                                                        selectedCategoryId = "Football"
                                                    }
                                                    .padding(horizontal = 14.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("Football", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }

                            if (channelsLoading && channels.isEmpty()) {
                                items(4, key = { "chskel-$it" }) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        repeat(2) {
                                            ShimmerBox(
                                                modifier = Modifier.weight(1f).height(166.dp),
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                        }
                                    }
                                }
                            } else if (pagedGroups.isEmpty()) {
                                item(key = "emptyChannelsState") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(Color(0xFF0E1422))
                                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                                            .padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Tv, null, tint = AvoColors.TextMuted, modifier = Modifier.size(34.dp))
                                        Text(
                                            text = if (favoritesOnly) "No favorite channels yet." else "No channels found here.",
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.White.copy(alpha = 0.08f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        favoritesOnly = false
                                                        selectedCategoryId = null
                                                        selectedNetworkId = null
                                                        searchQuery = ""
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                                            ) {
                                                Text("Back to Categories", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFFE50914))
                                                    .clickable {
                                                        favoritesOnly = false
                                                        selectedNetworkId = null
                                                        selectedCategoryId = "All"
                                                        searchQuery = ""
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                                            ) {
                                                Text("View All Channels", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            } else {
                                val cardRows = pagedGroups.chunked(2)
                                items(cardRows.size, key = { "chgrid-$it" }) { rowIdx ->
                                    val pair = cardRows[rowIdx]
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        pair.forEach { entry ->
                                            val matchingFavIds = entry.feeds
                                                .map { it.id }
                                                .distinct()
                                                .filter { favoriteChannelIds.contains(it) }
                                            val isFav = matchingFavIds.isNotEmpty()
                                            LiveChannelGridCard(
                                                entry = entry,
                                                isFav = isFav,
                                                resolving = resolvingChannelId == entry.primary.id,
                                                serverBase = serverBase,
                                                modifier = Modifier.weight(1f),
                                                onToggleFav = {
                                                    if (isFav) {
                                                        matchingFavIds.forEach { onToggleFavoriteChannel(it) }
                                                    } else {
                                                        onToggleFavoriteChannel(entry.primary.id)
                                                    }
                                                },
                                                onPlay = { handlePlayGroup(entry) }
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }

                                if (pagedGroups.size < groupedChannels.size) {
                                    item(key = "loadMoreChannels") {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF0E1422))
                                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                                    .clickable { visibleCount += LIVE_PAGE_SIZE }
                                                    .padding(horizontal = 24.dp, vertical = 11.dp)
                                            ) {
                                                Text(
                                                    text = "Load More (${groupedChannels.size - pagedGroups.size})",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold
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
                    color = AvoColors.TextMuted,
                    fontSize = 12.sp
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
                                    val pendingSiblings = pickerPendingSiblings
                                    val siblings = (pickerFeeds + pendingSiblings).filter { it.streamUrl != chosen.streamUrl }
                                    pickerFeeds = emptyList()
                                    pickerPendingSiblings = emptyList()
                                    openChannelPlayback(chosen, overrideTitle = pickerTitle, siblingFeeds = siblings)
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
                                    Material3ExpressiveLoader(size = 18.dp, color = Color(0xFFFF2E55))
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
}

@Composable
private fun LiveHubGlassTile(
    tile: LiveHubTile,
    isActive: Boolean,
    showCount: Boolean,
    serverBase: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val (tapMod, pressed) = rememberLiveTapState(onClick = onClick, pressedScale = 0.94f)
    Column(
        modifier = modifier
            .then(tapMod)
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (pressed || isActive) {
                    Brush.verticalGradient(listOf(tile.glowColor.copy(alpha = 0.24f), Color(0xFF0E1422)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF101625), Color(0xFF0A0F1A)))
                }
            )
            .border(
                1.dp,
                if (isActive) tile.glowColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.11f),
                RoundedCornerShape(22.dp)
            )
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LiveCategoryOrb(tile = tile, sizeDp = 54, serverBase = serverBase)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = tile.label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showCount) {
                Text(
                    text = "${tile.count} ch",
                    color = AvoColors.TextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun ChannelPreviewThumbnail(
    channel: LiveChannel,
    serverBase: String,
    compact: Boolean = false
) {
    val (glowPrimary, glowSecondary) = remember(channel.group, channel.name) {
        resolvePreviewAccent(channel.group, channel.name)
    }
    val logoCandidates = remember(channel.logo, serverBase) {
        buildLogoCandidates(channel.logo, serverBase)
    }
    val initials = remember(channel.name) {
        channel.name.trim().split(Regex("\\s+")).take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "TV" }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF060911))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(glowPrimary, Color.Transparent),
                    center = Offset(size.width * 0.8f, size.height * 0.2f),
                    radius = size.maxDimension * 0.8f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(glowSecondary, Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.85f),
                    radius = size.maxDimension * 0.7f
                )
            )
            val step = 22.dp.toPx()
            var x = step
            while (x < size.width) {
                drawLine(Color.White.copy(alpha = 0.04f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(Color.White.copy(alpha = 0.04f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }

        if (logoCandidates.isNotEmpty()) {
            ResilientUrlImage(
                urls = logoCandidates,
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (compact) 8.dp else 14.dp),
                fallbackContent = {
                    ChannelInitialsFallback(initials = initials, group = channel.group, compact = compact)
                }
            )
        } else {
            ChannelInitialsFallback(initials = initials, group = channel.group, compact = compact)
        }
    }
}

@Composable
private fun ChannelInitialsFallback(initials: String, group: String, compact: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 36.dp else 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color.White,
                fontSize = if (compact) 12.sp else 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (!compact) {
            Text(
                text = group.ifBlank { "Live TV" }.uppercase(),
                color = Color(0xFF94A3B8),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiveChannelGridCard(
    entry: GroupedChannelEntry,
    isFav: Boolean,
    resolving: Boolean,
    serverBase: String,
    modifier: Modifier = Modifier,
    onToggleFav: () -> Unit,
    onPlay: () -> Unit
) {
    val channel = entry.primary
    val (tapMod, pressed) = rememberLiveTapState(onClick = onPlay, pressedScale = 0.97f)
    Column(
        modifier = modifier
            .then(tapMod)
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) Color(0xFF161F34) else Color(0xD90F1524))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            ChannelPreviewThumbnail(channel = channel, serverBase = serverBase)

            // Favorite overlay button
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (isFav) Color(0xFFE50914) else Color.Black.copy(alpha = 0.72f))
                    .border(
                        1.dp,
                        if (isFav) Color(0xFFE50914) else Color.White.copy(alpha = 0.20f),
                        CircleShape
                    )
                    .clickable { onToggleFav() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }

            if (resolving) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE50914)),
                    contentAlignment = Alignment.Center
                ) {
                    Material3ExpressiveLoader(size = 16.dp, color = Color.White)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.displayName,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${channel.group.ifBlank { "Live TV" }} · ${sanitizeSourceDisplayName(channel.playlistName)}",
                color = AvoColors.TextMuted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.07f))
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF10B981))
                )
                Text(
                    text = "Ready",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (entry.feeds.size > 1) {
                Text(
                    text = "${entry.feeds.size} feeds",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace
                )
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
    serverBase: String,
    onWatch: () -> Unit
) {
    val (tapMod, pressed) = rememberLiveTapState(onClick = onWatch, pressedScale = 0.985f)
    val isTeamMatch = event.teamA.isNotBlank() && event.teamB.isNotBlank()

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

        if (isTeamMatch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TeamCircularEmblem(
                        imageUrl = event.teamAFlag ?: event.imageUrl,
                        fallbackLabel = event.teamA,
                        sizeDp = 42,
                        serverBase = serverBase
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
                        imageUrl = event.teamBFlag ?: event.imageUrl,
                        fallbackLabel = event.teamB,
                        sizeDp = 42,
                        serverBase = serverBase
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
                    serverBase = serverBase,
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

        val isUpcomingNoStream = event.status == "upcoming" && !event.hasDedicatedStream && event.channels.isEmpty()
        val ctaBrush = if (isUpcomingNoStream) {
            Brush.horizontalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF0284C7)))
        } else {
            Brush.horizontalGradient(listOf(Color(0xFFFF0E3A), Color(0xFFD90429)))
        }
        val ctaLabel = when {
            isUpcomingNoStream && event.startTimeMs > nowMs ->
                "Upcoming · Starts at ${formatClockTime(event.startTimeMs)}"
            isUpcomingNoStream -> "Scheduled · Streams Open Soon"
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
                Material3ExpressiveLoader(size = 20.dp, color = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Loading Streams...", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            } else {
                Icon(
                    imageVector = if (isUpcomingNoStream) Icons.Rounded.Event else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (isUpcomingNoStream) 18.dp else 20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = ctaLabel,
                    color = Color.White,
                    fontSize = if (isUpcomingNoStream) 13.sp else 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
    serverBase: String,
    darkRing: Boolean = false
) {
    val initials = remember(fallbackLabel) {
        fallbackLabel.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
            .ifBlank { "TV" }
    }
    val urls = remember(imageUrl, serverBase) { buildLogoCandidates(imageUrl, serverBase) }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (darkRing) Color(0xFF101624) else Color.White)
            .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (urls.isNotEmpty()) {
            ResilientUrlImage(
                urls = urls,
                contentDescription = fallbackLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                fallbackContent = {
                    Text(
                        text = initials,
                        color = if (darkRing) Color.White else Color(0xFF0F172A),
                        fontSize = (sizeDp / 3).sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            )
        } else {
            Text(
                text = initials,
                color = if (darkRing) Color.White else Color(0xFF0F172A),
                fontSize = (sizeDp / 3).sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun LiveCategoryOrbFallback(tile: LiveHubTile, sizeDp: Int) {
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
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFE50914), Color(0xFFB91C1C)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Whatshot, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.52f).dp))
        }
        OrbStyle.CRICKET -> Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF047857)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.SportsCricket, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.50f).dp))
        }
        OrbStyle.FOOTBALL -> Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF1D4ED8)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.SportsSoccer, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.50f).dp))
        }
        OrbStyle.NEWS -> Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFFFACC15)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Newspaper, null, tint = Color(0xFF111827), modifier = Modifier.size((sizeDp * 0.50f).dp))
        }
        OrbStyle.KIDS -> Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF14B8A6), Color(0xFF7C3AED)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.ChildCare, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.50f).dp))
        }
        OrbStyle.INFOTAINMENT -> Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF38BDF8)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Info, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.50f).dp))
        }
        OrbStyle.ENTERTAINMENT -> Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFA855F7), Color(0xFFEC4899)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.LiveTv, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.50f).dp))
        }
        OrbStyle.MOVIES -> Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFF4F46E5)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Movie, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.50f).dp))
        }
        OrbStyle.MUSIC -> Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFFDB2777)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.50f).dp))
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
            Text("FC", color = Color.White, fontSize = (sizeDp * 0.30f).sp, fontWeight = FontWeight.Black)
        }
        OrbStyle.SONY_IN -> Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFFDC2626), Color(0xFF7C3AED)))
            ),
            contentAlignment = Alignment.Center
        ) {
            Text("SONY", color = Color.White, fontSize = (sizeDp * 0.21f).sp, fontWeight = FontWeight.ExtraBold)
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
            Text("JioTV", color = Color.White, fontSize = (sizeDp * 0.20f).sp, fontWeight = FontWeight.Bold)
        }
        OrbStyle.JIO_TV_PLUS -> Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF090A0F)),
            contentAlignment = Alignment.Center
        ) {
            Text("Jio+", color = Color.White, fontSize = (sizeDp * 0.22f).sp, fontWeight = FontWeight.ExtraBold)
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
            Text("TOFFEE", color = Color(0xFFDB2777), fontSize = (sizeDp * 0.17f).sp, fontWeight = FontWeight.Black)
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
        OrbStyle.ALL -> Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Tv, null, tint = Color.White, modifier = Modifier.size((sizeDp * 0.50f).dp))
        }
        OrbStyle.GENERIC -> Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF1E293B)))),
            contentAlignment = Alignment.Center
        ) {
            val init = tile.label.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "TV" }
            Text(init, color = Color.White, fontSize = (sizeDp * 0.26f).sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun LiveCategoryOrb(tile: LiveHubTile, sizeDp: Int, serverBase: String) {
    val logoUrls = remember(tile.customLogoUrl, serverBase) { buildLogoCandidates(tile.customLogoUrl, serverBase) }
    val isFlagLogo = remember(tile.customLogoUrl) {
        tile.customLogoUrl.orEmpty().contains("flagcdn.com", ignoreCase = true)
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(0xFF0E1424))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (logoUrls.isNotEmpty()) {
            ResilientUrlImage(
                urls = logoUrls,
                contentDescription = tile.label,
                contentScale = if (isFlagLogo) ContentScale.Crop else ContentScale.Fit,
                shape = CircleShape,
                showShimmerWhileLoading = true,
                modifier = if (isFlagLogo) {
                    Modifier.fillMaxSize().clip(CircleShape)
                } else {
                    Modifier.fillMaxSize().padding((sizeDp * 0.14f).dp)
                },
                fallbackContent = {
                    LiveCategoryOrbFallback(tile = tile, sizeDp = sizeDp)
                }
            )
        } else {
            LiveCategoryOrbFallback(tile = tile, sizeDp = sizeDp)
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
        val sdf = SimpleDateFormat("d MMM · hh:mm a", Locale.US)
        sdf.format(Date(epochMs))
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
