package com.ariful.euthopiar.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.core.content.ContextCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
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
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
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
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.LiveChannel
import com.ariful.euthopiar.data.LiveEventItem
import com.ariful.euthopiar.ui.components.CarouselRowHeader
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.ResilientUrlImage
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

private val SANITIZE_SOURCE_REGEX = Regex("\\b(stremio|addon|iptv|m3u8?)\\b", RegexOption.IGNORE_CASE)
private val MULTI_SPACE_REGEX = Regex("\\s+")
private val CLEAN_PREFIX_PIPE_REGEX = Regex("^\\S{1,120}(?:%7C|%2F)[^,]{0,200},", RegexOption.IGNORE_CASE)
private val CLEAN_SYMBOLS_REGEX = Regex("[☰┃┆║★•]+")
private val CLEAN_BRACKETS_REGEX = Regex("\\[[^\\]]*\\]")
private val CLEAN_PAREN_TAG_REGEX = Regex(
    "\\((?:[^)]*\\b(?:1080p|720p|480p|360p|4k|uhd|fhd|hd|sd|hevc|h\\.?265|h\\.?264|backup|feed|alt|mirror|server|live|not\\s*24/7|geo-?blocked|opt|hls|dash)\\b[^)]*)\\)",
    RegexOption.IGNORE_CASE
)
private val CLEAN_REGION_PREFIX_REGEX = Regex(
    "^(?:BD|IN|IND|PK|PAK|UK|US|USA|SL|NP|UAE|AU|SA|CA|SP|VIP|ENG|HIN|BNG|BEN|TAM|TEL)\\s*[:|\\-]\\s*",
    RegexOption.IGNORE_CASE
)
private val CLEAN_TRAILING_NUM_REGEX = Regex("_\\d+$")
private val CLEAN_QUALITY_WORDS_REGEX = Regex(
    "\\b(4k|uhd|fhd|hd|sd|1080p|720p|480p|360p|hevc|h\\.?265|h\\.?264|backup|feed|alt|mirror|server|live)\\b",
    RegexOption.IGNORE_CASE
)
private val CLEAN_NON_ALNUM_UNI_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")

private fun sanitizeSourceDisplayName(raw: String?, fallback: String = "Live Broadcast"): String {
    val clean = raw?.trim().orEmpty()
    if (clean.isBlank()) return fallback
    return clean
        .replace(SANITIZE_SOURCE_REGEX, "")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
        .ifBlank { fallback }
}

private fun cleanChannelBaseName(rawName: String): String {
    var base = rawName.trim()
    val quoteComma = base.lastIndexOf("\",")
    if (quoteComma >= 0 && quoteComma + 2 < base.length) {
        base = base.substring(quoteComma + 2).trim()
    }
    base = base.replace(CLEAN_PREFIX_PIPE_REGEX, "").trim()
    base = base
        .replace(CLEAN_SYMBOLS_REGEX, " ")
        .replace(CLEAN_BRACKETS_REGEX, " ")
        .replace(CLEAN_PAREN_TAG_REGEX, " ")
        .replace(CLEAN_REGION_PREFIX_REGEX, "")
        .replace(CLEAN_TRAILING_NUM_REGEX, "")
        .replace(CLEAN_QUALITY_WORDS_REGEX, " ")
        .replace(CLEAN_NON_ALNUM_UNI_REGEX, " ")
        .replace(MULTI_SPACE_REGEX, " ")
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

private fun resolveLiveLanguageLabel(ch: LiveChannel, fallbackContext: String = ""): String {
    return ch.language.trim().ifBlank {
        AvoRepository.detectLiveFeedLanguage(ch.name, ch.playlistName, ch.group, fallbackContext, ch.streamUrl)
    }
}

private fun rankLiveFeedsWithLanguage(
    feeds: List<LiveChannel>,
    selectedLangFilter: String,
    preferredAudioCodes: List<String>,
    eventTitle: String = ""
): List<LiveChannel> {
    return feeds.sortedWith(
        compareByDescending<LiveChannel> { ch ->
            val lang = resolveLiveLanguageLabel(ch, eventTitle)
            AvoRepository.scoreLiveFeedLanguageMatch(lang, selectedLangFilter, preferredAudioCodes) * 4 +
                scoreLiveFeedPriority(ch)
        }
    )
}

private fun resolveEventBroadcastLanguages(ev: LiveEventItem): List<String> {
    val found = linkedSetOf<String>()
    ev.channels.forEach { ch ->
        val lang = resolveLiveLanguageLabel(ch, ev.title)
        if (lang.isNotBlank()) found.add(lang)
    }
    if (found.isEmpty()) {
        val fallback = AvoRepository.detectLiveFeedLanguage(ev.title, ev.league, ev.matchType)
        if (fallback.isNotBlank()) found.add(fallback)
    }
    return found.toList()
}

private fun eventMatchesLanguageFilter(ev: LiveEventItem, filterLang: String): Boolean {
    if (filterLang.equals("All", true) || filterLang.isBlank()) return true
    val langs = resolveEventBroadcastLanguages(ev)
    if (langs.isEmpty()) return false
    val fLow = filterLang.trim().lowercase()
    return langs.any { l ->
        val lLow = l.lowercase()
        lLow == fLow ||
            lLow.contains(fLow) ||
            (lLow == "dual audio" && (fLow == "hindi" || fLow == "english")) ||
            (lLow.contains("hindi / english") && (fLow == "hindi" || fLow == "english"))
    }
}

private fun liveLanguageBadgeStyle(lang: String): Triple<Color, Color, Color> {
    val l = lang.lowercase()
    return when {
        l.contains("hindi") && !l.contains("english") ->
            Triple(Color(0x2BF97316), Color(0x70FB923C), Color(0xFFFDBA74))
        l.contains("bengali") || l.contains("bangla") ->
            Triple(Color(0x2B10B981), Color(0x7034D399), Color(0xFF6EE7B7))
        l.contains("dual") || l.contains("hindi / english") ->
            Triple(Color(0x2BA855F7), Color(0x70C084FC), Color(0xFFE9D5FF))
        l.contains("urdu") ->
            Triple(Color(0x2B22C55E), Color(0x704ADE80), Color(0xFF86EFAC))
        l.contains("english") ->
            Triple(Color(0x2B3B82F6), Color(0x7060A5FA), Color(0xFF93C5FD))
        l.contains("tamil") || l.contains("telugu") || l.contains("malayalam") || l.contains("kannada") ->
            Triple(Color(0x2BEC4899), Color(0x70F472B6), Color(0xFFF9A8D4))
        l.contains("arabic") ->
            Triple(Color(0x2BF59E0B), Color(0x70FBBF24), Color(0xFFFDE68A))
        l.contains("spanish") || l.contains("portuguese") || l.contains("french") ->
            Triple(Color(0x2B06B6D4), Color(0x7022D3EE), Color(0xFFA5F3FC))
        else ->
            Triple(Color(0x2294A3B8), Color(0x4494A3B8), Color(0xFFCBD5E1))
    }
}

private val CAT_NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
private val WHITESPACE_SPLIT_REGEX = Regex("\\s+")
private val COMBAT_EVENT_REGEX = Regex("combat|wwe|ufc|nxt|mma|boxing", RegexOption.IGNORE_CASE)
private val CAT_CRICKET_REGEX = Regex(
    "\\b(cricket|t20|t10|odi|test match|ipl|bbl|wbbl|psl|cpl|ilt20|il\\s*t20|international league|sa20|bpl|lpl|mlc|wpl|vitality blast|super smash|caribbean premier league|pakistan super league|bangladesh premier league|lanka premier league|major league cricket|abu dhabi t10|ashes|ranji|hundred|willow|cric|pcb|bcci|icc|asia cup|world cup|ptv sports|a sports|ten cricket|star sports|sky sports cricket|fox cricket|super\\s*sport\\s*cricket|scorchers|hurricanes|warriorz|giants|vipers|mi emirates|knight riders|super kings|sunrisers|royals|capitals)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_FOOTBALL_REGEX = Regex(
    "\\b(football|soccer|futebol|premiere|epl|efl|premier league|championship|fa cup|carabao|ucl|champions league|europa|conference league|la liga|laliga|serie a|serie b|bundesliga|ligue 1|mls|saudi pro|scottish|celtic|rangers|juventus|inter milan|ac milan|napoli|bayern|dortmund|psg|arsenal|chelsea|liverpool|man city|man utd|manchester united|tottenham|newcastle|aston villa|fifa|uefa|mutv|lfctv|chelsea tv|real madrid|barca|barcelona|sportv|tnt ?sports?|sky sports (?:premier|football)|bein sports|copa)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_SPORTS_REGEX = Regex(
    "\\b(sport|sports|esportes?|ten|sony|star|espn|fox sports|bein|f1|racing|wwe|ufc|nba|nfl|mlb|nhl|golf|tennis|dazn|tnt sports|sky sports|eurosport|red bull|fancode|crichd|tapmad|t sports)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_NEWS_REGEX = Regex(
    "\\b(news|not[ií]cias?|cnn|bbc|al jazeera|sky news|ndtv|aaj tak|republic|wion|bloomberg|cnbc|msnbc|abp|zee news|france 24|dw|fox news|euronews|reuters|somoy|jamuna|ekattor|dd news|sansad)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_INFOTAINMENT_REGEX = Regex(
    "\\b(discovery|nat geo|national geographic|history|animal planet|tlc|science|travel|bbc earth|sony bbc|infotainment|docu|knowledge|investigat|wildlife|planet)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_ENTERTAINMENT_REGEX = Regex(
    "\\b(entertain|variedades?|abertos?|drama|comedy|lifestyle|general|geral|series|tv|colors|zeetv|zee tv|sony|sab|star plus|star jalsha|zee bangla|mtv|bravo|tlc|amc|usa network|fx|tnt|tbs|cbs|nbc|abc|fox|dangal)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_MOVIES_REGEX = Regex(
    "\\b(movie|movies|cinema|film|films|filmes?|hbo|star gold|set max|zee cinema|pictures|thriller|action|showtime|cinemax|starz|tcm|paramount|sony max|b4u movies|jio cinema)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_MUSIC_REGEX = Regex(
    "\\b(music|mtv|9xm|vh1|b4u music|mastiii|zing|gaan|songs|hits|radio|fm|audio|beats|concert)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_KIDS_REGEX = Regex(
    "\\b(kid|kids|infantil|crian[cç]as?|cartoon|desenhos?|anim|disney|nick|nickelodeon|pogo|cn|cartoon network|hungama|sonic|baby|pbs kids|boomerang|chutti)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_BANGLA_REGEX = Regex(
    "\\b(bangla|bengali|kolkata|dhaka|bd|toffee|ayna|jagobd|bdix|voot bd|sony bd|zee bangla|star jalsha|colors bangla|somoy|jamuna|ekattor|independent|channel i|ntv|rtv|atn|gtv|maasranga|boishakhi|t sports|tsports|banglavision|desh tv|deepto)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_INDIA_REGEX = Regex(
    "\\b(india|hindi|desi|star|zee|sony|colors|sab|aaj tak|ndtv|republic|dd |doordarshan|waves|jio|sun|dangal|watcho|tata|fancode ind|sonyliv|voot|b4u|shemaroo|9xm)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_PAKISTAN_REGEX = Regex(
    "\\b(pakistan|pak|ptv|geo|ary|hum|samaa|express|tapmad|a sports|dunya|bol|92 news|abb takk|urdu)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_UK_REGEX = Regex(
    "\\b(uk|united kingdom|british|bbc|itv|channel 4|channel 5|sky|e4|dave|bt sport|tnt sports|talksport|gb news)\\b",
    RegexOption.IGNORE_CASE
)
private val CAT_USA_REGEX = Regex(
    "\\b(usa|united states|us|american|nbc|cbs|abc|fox|espn|cnn|msnbc|cnbc|hbo|showtime|amc|tnt|tbs|fx|usa network|pluto|samsung tv|distro)\\b",
    RegexOption.IGNORE_CASE
)

private fun normalizeCatKey(raw: String): String =
    raw.lowercase().replace(CAT_NON_ALNUM_REGEX, " ").trim()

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

    val isCricketMatch = lazy(LazyThreadSafetyMode.NONE) { CAT_CRICKET_REGEX.containsMatchIn(hay) }
    val isFootballMatch = lazy(LazyThreadSafetyMode.NONE) { CAT_FOOTBALL_REGEX.containsMatchIn(hay) }

    return when (c) {
        "cricket" -> isCricketMatch.value && !isFootballMatch.value
        "football" -> isFootballMatch.value && !isCricketMatch.value
        "sports" -> isCricketMatch.value || isFootballMatch.value || CAT_SPORTS_REGEX.containsMatchIn(hay)
        "news" -> CAT_NEWS_REGEX.containsMatchIn(hay)
        "infotainment" -> CAT_INFOTAINMENT_REGEX.containsMatchIn(hay)
        "entertainment" -> CAT_ENTERTAINMENT_REGEX.containsMatchIn(hay)
        "movies" -> CAT_MOVIES_REGEX.containsMatchIn(hay)
        "music" -> CAT_MUSIC_REGEX.containsMatchIn(hay)
        "kids" -> CAT_KIDS_REGEX.containsMatchIn(hay)
        "bangla" -> CAT_BANGLA_REGEX.containsMatchIn(hay)
        "india" -> CAT_INDIA_REGEX.containsMatchIn(hay)
        "pakistan" -> CAT_PAKISTAN_REGEX.containsMatchIn(hay)
        "uk" -> CAT_UK_REGEX.containsMatchIn(hay)
        "usa" -> CAT_USA_REGEX.containsMatchIn(hay)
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

private val PREVIEW_CRICKET_REGEX = Regex("\\b(cricket|ipl|psl|willow|cric)\\b", RegexOption.IGNORE_CASE)
private val PREVIEW_FOOTBALL_REGEX = Regex("\\b(football|soccer|epl|ucl|liga|serie|bundesliga)\\b", RegexOption.IGNORE_CASE)
private val PREVIEW_SPORTS_REGEX = Regex("\\b(sport|racing|f1|ufc|nba|nfl|espn|ten)\\b", RegexOption.IGNORE_CASE)
private val PREVIEW_NEWS_REGEX = Regex("\\b(news|cnn|bbc|bloomberg|cnbc|ndtv)\\b", RegexOption.IGNORE_CASE)
private val PREVIEW_MOVIE_REGEX = Regex("\\b(movie|cinema|film|hbo)\\b", RegexOption.IGNORE_CASE)
private val PREVIEW_KIDS_REGEX = Regex("\\b(kid|cartoon|disney|nick)\\b", RegexOption.IGNORE_CASE)

private fun resolvePreviewAccent(group: String, name: String): Pair<Color, Color> {
    val hay = "$group $name".lowercase()
    return when {
        PREVIEW_CRICKET_REGEX.containsMatchIn(hay) ->
            Color(0x3D10B981) to Color(0x29F59E0B)
        PREVIEW_FOOTBALL_REGEX.containsMatchIn(hay) ->
            Color(0x423B82F6) to Color(0x2610B981)
        PREVIEW_SPORTS_REGEX.containsMatchIn(hay) ->
            Color(0x3DE50914) to Color(0x24F97316)
        PREVIEW_NEWS_REGEX.containsMatchIn(hay) ->
            Color(0x3806B6D4) to Color(0x243B82F6)
        PREVIEW_MOVIE_REGEX.containsMatchIn(hay) ->
            Color(0x3D8B5CF6) to Color(0x24E50914)
        PREVIEW_KIDS_REGEX.containsMatchIn(hay) ->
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
    onPlayLiveChannel: (LiveChannel, LiveEventItem?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { AppPreferences(context) }
    val preferredAudioCodes = remember(prefs) { prefs.getPreferredAudioLanguages() }
    val serverBase = remember(repository) { repository.baseUrl() }

    val initialChannels = remember(repository) { repository.getCachedLiveChannelsSnapshot().orEmpty() }
    val initialBaseEvents = remember(repository) { repository.getCachedLiveEventsSnapshot().orEmpty() }

    var channels by remember { mutableStateOf(initialChannels) }
    var events by remember { mutableStateOf(initialBaseEvents) }
    var categoryLogos by remember { mutableStateOf(repository.getPlayFyCategoryLogos()) }
    var playfyCategoriesOrdered by remember { mutableStateOf(repository.getPlayFyCategoriesOrdered()) }
    var loading by remember { mutableStateOf(initialBaseEvents.isEmpty() && initialChannels.isEmpty()) }
    var channelsLoading by remember { mutableStateOf(initialChannels.isEmpty()) }
    var refreshing by remember { mutableStateOf(false) }
    var activeLoadJob by remember { mutableStateOf<Job?>(null) }

    var activeTab by remember { mutableStateOf("events") } // "events" | "channels"
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var selectedNetworkId by remember { mutableStateOf<String?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var visibleCount by remember { mutableIntStateOf(LIVE_PAGE_SIZE) }
    val channelsHubListState = rememberLazyListState()
    val channelsDrillListState = rememberLazyListState()

    var selectedSportFilter by remember { mutableStateOf("All") }
    var selectedStatusFilter by remember { mutableStateOf("All") } // "All" | "live" | "upcoming" | "recent"
    var selectedLanguageFilter by remember { mutableStateOf(prefs.getLiveMatchLanguage()) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var resolvingChannelId by remember { mutableStateOf<String?>(null) }
    var resolvingEventId by remember { mutableStateOf<String?>(null) }
    var remindedMatchIds by remember(prefs) { mutableStateOf(prefs.getRemindedMatchIds()) }
    var pendingReminderEvent by remember { mutableStateOf<LiveEventItem?>(null) }

    fun toggleMatchReminder(ev: LiveEventItem) {
        val alreadySet = ev.id in remindedMatchIds
        if (alreadySet) {
            com.ariful.euthopiar.notifications.MatchReminderReceiver.cancelReminder(context, ev.id)
            remindedMatchIds = prefs.removeRemindedMatchId(ev.id)
            Toast.makeText(context, "Kickoff reminder removed", Toast.LENGTH_SHORT).show()
        } else {
            val triggerAt = com.ariful.euthopiar.notifications.MatchReminderReceiver.scheduleReminder(context, ev)
            if (triggerAt != null) {
                remindedMatchIds = prefs.addRemindedMatchId(ev.id)
                val timeStr = formatClockTime(triggerAt)
                Toast.makeText(context, "Reminder set for $timeStr (10 min before start)", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Match starts too soon or has no start time", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val ev = pendingReminderEvent
        pendingReminderEvent = null
        if (granted && ev != null) {
            toggleMatchReminder(ev)
        } else if (!granted && ev != null) {
            Toast.makeText(context, "Enable notifications to receive kickoff alerts", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestToggleMatchReminder(ev: LiveEventItem) {
        if (ev.id in remindedMatchIds) {
            toggleMatchReminder(ev)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingReminderEvent = ev
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            toggleMatchReminder(ev)
        }
    }
    var pickerTitle by remember { mutableStateOf("") }
    var pickerSubtitle by remember { mutableStateOf("") }
    var pickerFeeds by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var pickerPendingSiblings by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }

    // Update timestamps every 30s instead of every 1s so scrolling cards stay silky smooth
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    // Offload initial cache merge off the main thread to eliminate frame-0 UI freeze
    LaunchedEffect(initialBaseEvents, initialChannels) {
        if (initialBaseEvents.isNotEmpty() || initialChannels.isNotEmpty()) {
            val merged = withContext(Dispatchers.Default) {
                repository.mergeLiveEventsWithChannels(initialBaseEvents, initialChannels)
            }
            events = merged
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
                // Fetch CricFy Live TV channels & sports match events in parallel
                val eventsDeferred = async { repository.getLiveEvents(emptyList(), forceRefresh = isManualRefresh) }
                val channelsDeferred = async { repository.getLiveChannels(forceRefresh = isManualRefresh) }

                var resolvedBaseEvents: List<LiveEventItem> = emptyList()
                var mergedChannelSnapshot: List<LiveChannel>? = null

                val baseEventsJob = launch {
                    val baseEvents = runCatching { eventsDeferred.await() }.getOrDefault(emptyList())
                    resolvedBaseEvents = baseEvents
                    if (baseEvents.isNotEmpty()) {
                        val chNow = channels
                        val quickMerged = if (chNow.isNotEmpty()) {
                            mergedChannelSnapshot = chNow
                            withContext(Dispatchers.Default) {
                                repository.mergeLiveEventsWithChannels(baseEvents, chNow)
                            }
                        } else {
                            baseEvents
                        }
                        events = if (quickMerged.isNotEmpty()) quickMerged else baseEvents
                        loading = false
                    }
                }

                val chList = runCatching { channelsDeferred.await() }.getOrDefault(emptyList())
                if (chList.isNotEmpty()) {
                    channels = chList
                    channelsLoading = false
                }
                baseEventsJob.join()
                val currentChannels = if (chList.isNotEmpty()) chList else channels
                val needsFinalMerge = (resolvedBaseEvents.isNotEmpty() || currentChannels.isNotEmpty()) &&
                    (mergedChannelSnapshot !== currentChannels || events.isEmpty())
                if (needsFinalMerge) {
                    val merged = withContext(Dispatchers.Default) {
                        repository.mergeLiveEventsWithChannels(resolvedBaseEvents, currentChannels)
                    }
                    if (merged.isNotEmpty()) {
                        events = merged
                    } else if (resolvedBaseEvents.isNotEmpty()) {
                        events = resolvedBaseEvents
                    }
                }
                val logosNow = repository.getPlayFyCategoryLogos()
                if (logosNow.isNotEmpty()) categoryLogos = logosNow
                val orderedNow = repository.getPlayFyCategoriesOrdered()
                if (orderedNow.isNotEmpty()) playfyCategoriesOrdered = orderedNow
            } catch (_: Exception) {
                if (events.isEmpty() && channels.isEmpty()) {
                    Toast.makeText(context, "Unable to load CricFy Live TV. Tap Retry.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                loading = false
                channelsLoading = false
                refreshing = false
            }
        }
    }

    LaunchedEffect(Unit) { loadAll(false) }

    var activeLaunchingEvent by remember { mutableStateOf<LiveEventItem?>(null) }

    fun launchChannelWithFailover(
        primary: LiveChannel,
        siblingFeeds: List<LiveChannel> = emptyList(),
        overrideTitle: String? = null,
        eventContext: LiveEventItem? = activeLaunchingEvent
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
            sourceLabel: String = "",
            feedLanguage: String = "",
            serverName: String = ""
        ) {
            if (url.isBlank() || !seen.add(url)) return
            var enrichedHdrs = hdrs
            val cleanSrv = serverName.trim()
            if (cleanSrv.isNotBlank() && !enrichedHdrs.containsKey("X-Server-Name")) {
                enrichedHdrs = enrichedHdrs + ("X-Server-Name" to cleanSrv)
            }
            if (url.startsWith("stremio-lazy://", ignoreCase = true) && sourceLabel.isNotBlank()) {
                enrichedHdrs = enrichedHdrs + ("X-Source-Label" to sourceLabel)
            }
            if (feedLanguage.isNotBlank()) {
                enrichedHdrs = enrichedHdrs + ("X-Feed-Language" to feedLanguage)
            }
            val entry = Triple(url, enrichedHdrs, fmt to drmCfg)
            if (url.startsWith("stremio-lazy://", ignoreCase = true)) {
                if (lazyBackups.size < 10) lazyBackups.add(entry)
            } else {
                if (directBackups.size < 24) directBackups.add(entry)
            }
        }

        val primaryLang = resolveLiveLanguageLabel(primary, displayTitle)
        primary.fallbackUrls.forEachIndexed { idx, fUrl ->
            pushMirror(
                fUrl,
                primary.fallbackHeaders.getOrNull(idx) ?: primary.headers,
                primary.fallbackFormats.getOrNull(idx) ?: primary.format,
                primary.fallbackDrms.getOrNull(idx),
                primary.playlistName,
                primaryLang,
                primary.name
            )
        }
        rankLiveFeedsWithLanguage(siblingFeeds, selectedLanguageFilter, preferredAudioCodes, displayTitle).forEach { sib ->
            val sibLang = resolveLiveLanguageLabel(sib, displayTitle)
            if (sib.streamUrl != primary.streamUrl) {
                pushMirror(sib.streamUrl, sib.headers, sib.format, sib.drm, sib.playlistName, sibLang, sib.name)
            }
            sib.fallbackUrls.forEachIndexed { idx, fUrl ->
                pushMirror(
                    fUrl,
                    sib.fallbackHeaders.getOrNull(idx) ?: sib.headers,
                    sib.fallbackFormats.getOrNull(idx) ?: sib.format,
                    sib.fallbackDrms.getOrNull(idx),
                    sib.playlistName,
                    sibLang,
                    sib.name
                )
            }
        }

        val allBackups = (directBackups + lazyBackups).take(24)
        val primaryHeadersWithServer = if (primary.name.isNotBlank() && !primary.headers.containsKey("X-Server-Name")) {
            primary.headers + ("X-Server-Name" to primary.name)
        } else {
            primary.headers
        }
        if (primary.streamUrl.isBlank()) {
            val promoted = allBackups.firstOrNull()
            if (promoted == null) {
                Toast.makeText(context, "No playable stream link for $displayTitle.", Toast.LENGTH_SHORT).show()
                return
            }
            val rest = allBackups.drop(1)
            val promotedServerName = promoted.second["X-Server-Name"]?.takeIf { it.isNotBlank() } ?: primary.name
            runCatching {
                onPlayLiveChannel(
                    primary.copy(
                        name = if (eventContext != null) promotedServerName else displayTitle,
                        streamUrl = promoted.first,
                        headers = promoted.second,
                        format = promoted.third.first,
                        drm = promoted.third.second,
                        fallbackUrls = rest.map { it.first },
                        fallbackHeaders = rest.map { it.second },
                        fallbackFormats = rest.map { it.third.first },
                        fallbackDrms = rest.map { it.third.second }
                    ),
                    eventContext
                )
            }.onFailure {
                Toast.makeText(context, "Unable to launch player for $displayTitle.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        runCatching {
            onPlayLiveChannel(
                primary.copy(
                    name = if (eventContext != null) primary.name else displayTitle,
                    headers = primaryHeadersWithServer,
                    fallbackUrls = allBackups.map { it.first },
                    fallbackHeaders = allBackups.map { it.second },
                    fallbackFormats = allBackups.map { it.third.first },
                    fallbackDrms = allBackups.map { it.third.second }
                ),
                eventContext
            )
        }.onFailure {
            Toast.makeText(context, "Unable to launch player for $displayTitle.", Toast.LENGTH_SHORT).show()
        }
    }

    fun openChannelPlayback(
        ch: LiveChannel,
        overrideTitle: String? = null,
        siblingFeeds: List<LiveChannel> = emptyList(),
        eventContext: LiveEventItem? = null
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
                                    overrideTitle = displayTitle,
                                    eventContext = eventContext
                                )
                            } else {
                                Toast.makeText(context, "Stream offline for $displayTitle. Try another feed.", Toast.LENGTH_SHORT).show()
                            }
                        }
                        streams.size == 1 || eventContext != null -> {
                            val primaryResolved = streams.first()
                            val combinedSiblings = (streams.drop(1) + siblingFeeds).distinctBy { it.streamUrl }
                            launchChannelWithFailover(
                                primary = primaryResolved.copy(logo = ch.logo ?: primaryResolved.logo),
                                siblingFeeds = combinedSiblings,
                                overrideTitle = displayTitle,
                                eventContext = eventContext
                            )
                        }
                        else -> {
                            pickerTitle = displayTitle
                            pickerSubtitle = "Select broadcast feed (${streams.size} available)"
                            pickerPendingSiblings = siblingFeeds
                            pickerFeeds = streams.map { s -> s.copy(logo = ch.logo ?: s.logo) }
                        }
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "Failed to load stream for $displayTitle. Try again.", Toast.LENGTH_SHORT).show()
                } finally {
                    resolvingChannelId = null
                }
            }
        } else {
            launchChannelWithFailover(
                primary = ch,
                siblingFeeds = siblingFeeds,
                overrideTitle = displayTitle,
                eventContext = eventContext
            )
        }
    }

    fun openGroupServerPicker(entry: GroupedChannelEntry) {
        val allFeeds = (listOf(entry.primary) + entry.feeds)
            .distinctBy { it.streamUrl.trim() }
        if (allFeeds.size <= 1) {
            openChannelPlayback(entry.primary, overrideTitle = entry.displayName)
            return
        }
        pickerTitle = entry.displayName
        pickerSubtitle = "Choose broadcast server (${allFeeds.size} mirrors available)"
        pickerPendingSiblings = allFeeds
        pickerFeeds = allFeeds
    }

    fun handlePlayGroup(entry: GroupedChannelEntry) {
        val allFeeds = (listOf(entry.primary) + entry.feeds)
            .distinctBy { it.streamUrl.trim() }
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
            openGroupServerPicker(entry)
        } else {
            openChannelPlayback(entry.primary, overrideTitle = entry.displayName)
        }
    }

    fun openEventPlayback(ev: LiveEventItem) {
        if (resolvingEventId != null || resolvingChannelId != null) return
        val effStatus = AvoRepository.resolveEffectiveLiveStatus(ev, nowMs)

        if (effStatus == "upcoming" && !ev.hasDedicatedStream && ev.channels.isEmpty()) {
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
        val isLazyCricfyEvent = chId != null && chId.startsWith("stremio-lazy://", ignoreCase = true)
        if (isLazyCricfyEvent && !hasDirectPlayableInList) {
            scope.launch {
                resolvingEventId = ev.id
                try {
                    val streams = rankLiveFeedsWithLanguage(
                        repository.resolveLiveStreams(chId),
                        selectedLanguageFilter,
                        preferredAudioCodes,
                        ev.title
                    )
                    val rankedEvChannels = rankLiveFeedsWithLanguage(
                        ev.channels,
                        selectedLanguageFilter,
                        preferredAudioCodes,
                        ev.title
                    )
                    val mergedFeeds = (streams + rankedEvChannels).distinctBy { it.streamUrl }
                    if (mergedFeeds.isNotEmpty()) {
                        val firstFeed = mergedFeeds.first()
                        launchChannelWithFailover(
                            primary = firstFeed.copy(logo = ev.imageUrl ?: ev.teamAFlag ?: firstFeed.logo),
                            siblingFeeds = mergedFeeds.drop(1),
                            overrideTitle = ev.title,
                            eventContext = ev
                        )
                    } else {
                        val msg = if (ev.status == "upcoming") {
                            "Match hasn't started yet · Broadcast streams open near kick-off."
                        } else {
                            "Broadcast feeds unavailable right now."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "Failed to load match feeds. Please try again.", Toast.LENGTH_SHORT).show()
                } finally {
                    resolvingEventId = null
                }
            }
            return
        }

        val rankedEvChannels = rankLiveFeedsWithLanguage(
            ev.channels,
            selectedLanguageFilter,
            preferredAudioCodes,
            ev.title
        )
        if (rankedEvChannels.isNotEmpty()) {
            val firstDirectOrAny = rankedEvChannels.firstOrNull {
                it.streamUrl.isNotBlank() && !it.streamUrl.startsWith("stremio-lazy://", ignoreCase = true)
            } ?: rankedEvChannels.first()
            val siblings = rankedEvChannels.filter { it !== firstDirectOrAny }
            if (firstDirectOrAny.streamUrl.startsWith("stremio-lazy://", ignoreCase = true) || firstDirectOrAny.streamUrl.isBlank()) {
                openChannelPlayback(
                    firstDirectOrAny,
                    overrideTitle = ev.title,
                    siblingFeeds = siblings,
                    eventContext = ev
                )
            } else {
                launchChannelWithFailover(
                    primary = firstDirectOrAny,
                    siblingFeeds = siblings,
                    overrideTitle = ev.title,
                    eventContext = ev
                )
            }
            return
        }

        if (!chId.isNullOrBlank()) {
            scope.launch {
                resolvingEventId = ev.id
                try {
                    val streams = rankLiveFeedsWithLanguage(
                        repository.resolveLiveStreams(chId),
                        selectedLanguageFilter,
                        preferredAudioCodes,
                        ev.title
                    )
                    if (streams.isNotEmpty()) {
                        val firstFeed = streams.first()
                        launchChannelWithFailover(
                            primary = firstFeed.copy(logo = ev.imageUrl ?: ev.teamAFlag ?: firstFeed.logo),
                            siblingFeeds = streams.drop(1),
                            overrideTitle = ev.title,
                            eventContext = ev
                        )
                    } else {
                        val msg = if (ev.status == "upcoming") {
                            "Match hasn't started yet · Broadcast streams open near kick-off."
                        } else {
                            "Broadcast feeds unavailable right now."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "Failed to load match feeds. Please try again.", Toast.LENGTH_SHORT).show()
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
                    name = ev.league.ifBlank { ev.title },
                    group = ev.category,
                    logo = ev.teamAFlag ?: ev.imageUrl,
                    streamUrl = ev.streamUrl,
                    playlistName = ev.league.ifBlank { "Live Sports" }
                ),
                ev
            )
            return
        }

        Toast.makeText(
            context,
            if (ev.status == "upcoming") "Upcoming event — streams unlock at start time." else "No broadcast feeds found for this match.",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun resolveTileLogoUrl(
        id: String,
        label: String,
        networkKey: String? = null,
        logosSnapshot: Map<String, String> = categoryLogos,
        channelsSnapshot: List<LiveChannel> = channels
    ): String? {
        val k = id.trim().lowercase()
        val l = label.trim().lowercase()
        if (k == "all" || k == "favorites") return null
        val alnumId = k.replace(CAT_NON_ALNUM_REGEX, "")
        val alnumLabel = l.replace(CAT_NON_ALNUM_REGEX, "")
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
            logosSnapshot[key]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        logosSnapshot.entries.firstOrNull { (catKey, url) ->
            val catAlnum = catKey.lowercase().replace(CAT_NON_ALNUM_REGEX, "")
            url.isNotBlank() && alnumLabel.isNotBlank() &&
                (catAlnum == alnumLabel || (alnumId.length >= 3 && catAlnum.contains(alnumId)))
        }?.value?.let { return it }

        if (!networkKey.isNullOrBlank()) {
            channelsSnapshot.firstOrNull { ch ->
                getNormalizedSourceKey(ch) == networkKey && buildLogoCandidates(ch.logo, serverBase).isNotEmpty()
            }?.logo?.let { return it }
        }
        return null
    }

    // Build dynamic Categories off the main thread to eliminate frame drops when opening Live TV
    var categoryTiles by remember {
        mutableStateOf(
            CURATED_CATEGORIES_SPEC.map { spec ->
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
        )
    }
    LaunchedEffect(channels, categoryLogos, playfyCategoriesOrdered, favoriteChannelIds, serverBase) {
        if (channels.isEmpty()) {
            categoryTiles = CURATED_CATEGORIES_SPEC.map { spec ->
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
            return@LaunchedEffect
        }
        val chSnapshot = channels
        val logosSnapshot = categoryLogos
        val favSnapshot = favoriteChannelIds
        val orderedSnapshot = playfyCategoriesOrdered
        val computed = withContext(Dispatchers.Default) {
            val logoCheckCache = hashMapOf<String, Boolean>()
            fun hasValidLogo(url: String?): Boolean {
                val u = url?.trim().orEmpty()
                if (u.isEmpty()) return false
                return logoCheckCache.getOrPut(u) { buildLogoCandidates(u, serverBase).isNotEmpty() }
            }

            val buckets = linkedMapOf<String, CatBucket>()
            var favCount = 0
            for (ch in chSnapshot) {
                if (favSnapshot.contains(ch.id)) favCount++
                val rawLabel = ch.group.ifBlank { ch.playlistName }.ifBlank { "General" }.trim()
                val key = normalizeCatKey(rawLabel).ifBlank { "general" }
                val existing = buckets[key]
                if (existing == null) {
                    val validLogo = ch.logo?.takeIf { hasValidLogo(it) }
                    buckets[key] = CatBucket(rawLabel, 1, validLogo)
                } else {
                    existing.count += 1
                    if (existing.sampleLogo == null && hasValidLogo(ch.logo)) {
                        existing.sampleLogo = ch.logo
                    }
                }
            }

            val playfyOrder = hashMapOf<String, Int>()
            val playfyMetaMap = hashMapOf<String, AvoRepository.PlayFyCategoryMeta>()
            orderedSnapshot.forEachIndexed { idx, meta ->
                val mk = normalizeCatKey(meta.title)
                if (mk.isNotBlank()) {
                    playfyOrder[mk] = idx
                    playfyMetaMap[mk] = meta
                }
            }

            val dynamicTiles = buckets.entries
                .filterNot { entry ->
                    val k = entry.key.lowercase()
                    val lbl = entry.value.label.trim().lowercase()
                    k == "all" || k == "all live" || k == "favorites" || k == "favorite" ||
                        lbl == "all" || lbl == "all live" || lbl == "favorites" || lbl == "favorite"
                }
                .sortedWith(
                    compareBy<Map.Entry<String, CatBucket>>(
                        { playfyOrder[it.key] ?: 500 },
                        { -it.value.count },
                        { it.value.label.lowercase() }
                    )
                )
                .distinctBy { it.value.label.trim().lowercase() }
                .map { (key, info) ->
                    val directMeta: AvoRepository.PlayFyCategoryMeta? =
                        playfyMetaMap[key] ?: orderedSnapshot.firstOrNull { m ->
                            val mk = normalizeCatKey(m.title)
                            mk.isNotBlank() && (mk.contains(key) || key.contains(mk))
                        }
                    val directLogo = directMeta?.imageUrl?.takeIf { hasValidLogo(it) }
                    val logoUrl = directLogo
                        ?: resolveTileLogoUrl(
                            info.label,
                            info.label,
                            logosSnapshot = logosSnapshot,
                            channelsSnapshot = chSnapshot
                        )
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

            val allTile = LiveHubTile(
                id = "All",
                label = "All Live",
                icon = Icons.Rounded.Tv,
                orbStyle = OrbStyle.ALL,
                glowColor = Color(0xFF3B82F6),
                count = chSnapshot.size,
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

            (listOfNotNull(allTile, favTile) + dynamicTiles).distinctBy { it.id.trim().lowercase() }
        }
        categoryTiles = computed
    }

    // Build Broadcast Networks off the main thread
    var networkTiles by remember { mutableStateOf<List<LiveHubTile>>(emptyList()) }
    LaunchedEffect(channels, categoryLogos) {
        val chSnapshot = channels
        val logosSnapshot = categoryLogos
        if (chSnapshot.isEmpty()) {
            networkTiles = emptyList()
            return@LaunchedEffect
        }
        val computed = withContext(Dispatchers.Default) {
            val map = linkedMapOf<String, Pair<String, Int>>()
            for (ch in chSnapshot) {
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
                        customLogoUrl = resolveTileLogoUrl(
                            key,
                            display,
                            networkKey = key,
                            logosSnapshot = logosSnapshot,
                            channelsSnapshot = chSnapshot
                        )
                    )
                }
        }
        networkTiles = computed
    }

    // Grouped channels computed off the main thread with O(1) HashSet dedup & cached base names
    var groupedChannels by remember { mutableStateOf<List<GroupedChannelEntry>>(emptyList()) }
    LaunchedEffect(channels, selectedCategoryId, selectedNetworkId, searchQuery, favoritesOnly, favoriteChannelIds) {
        val chSnapshot = channels
        if (chSnapshot.isEmpty()) {
            groupedChannels = emptyList()
            return@LaunchedEffect
        }
        val q = searchQuery.trim().lowercase()
        val activeCatId = selectedCategoryId
        val activeNetId = selectedNetworkId
        val favOnly = favoritesOnly
        val favSnapshot = favoriteChannelIds
        val computed = withContext(Dispatchers.Default) {
            val terms = if (q.isNotBlank()) q.split(WHITESPACE_SPLIT_REGEX).filter { it.isNotBlank() } else emptyList()
            val cleanNameCache = hashMapOf<String, String>()
            fun cachedCleanName(raw: String): String {
                val trimmed = raw.trim()
                return cleanNameCache.getOrPut(trimmed) { cleanChannelBaseName(trimmed).ifBlank { trimmed } }
            }

            // 1. O(N) global mirrors index with HashSet URL dedup
            val globalMirrorsMap = hashMapOf<String, MutableList<LiveChannel>>()
            val globalSeenUrls = hashMapOf<String, HashSet<String>>()
            for (ch in chSnapshot) {
                val key = cachedCleanName(ch.name).lowercase()
                if (key.isNotBlank()) {
                    val normUrl = ch.streamUrl.trim().lowercase()
                    val seenSet = globalSeenUrls.getOrPut(key) { HashSet() }
                    if (seenSet.add(normUrl)) {
                        globalMirrorsMap.getOrPut(key) { mutableListOf() }.add(ch)
                    }
                }
            }

            // 2. Single-pass filter + group with O(1) URL dedup
            val groupMap = linkedMapOf<String, MutableList<LiveChannel>>()
            val groupSeenUrls = hashMapOf<String, HashSet<String>>()
            for (ch in chSnapshot) {
                if (activeNetId != null && getNormalizedSourceKey(ch) != activeNetId) continue
                val matchesCat = if (terms.isNotEmpty() || activeCatId == null) {
                    true
                } else {
                    channelMatchesCategory(ch, activeCatId, favSnapshot)
                }
                if (!matchesCat) continue
                if (terms.isNotEmpty()) {
                    val searchable = "${ch.name} ${ch.group} ${ch.playlistName}".lowercase()
                    if (!terms.all { searchable.contains(it) }) continue
                }
                val key = cachedCleanName(ch.name).lowercase()
                val normUrl = ch.streamUrl.trim().lowercase()
                val seenSet = groupSeenUrls.getOrPut(key) { HashSet() }
                if (seenSet.add(normUrl)) {
                    groupMap.getOrPut(key) { mutableListOf() }.add(ch)
                }
            }

            groupMap.entries.mapNotNull { (key, localFeeds) ->
                if (favOnly && localFeeds.none { favSnapshot.contains(it.id) }) return@mapNotNull null
                val globalFeeds = globalMirrorsMap[key].orEmpty()
                val combinedSeen = HashSet<String>(localFeeds.size + globalFeeds.size)
                val combinedFeeds = ArrayList<LiveChannel>(localFeeds.size + globalFeeds.size)
                for (f in localFeeds) {
                    if (combinedSeen.add(f.streamUrl.trim().lowercase())) combinedFeeds.add(f)
                }
                for (f in globalFeeds) {
                    if (combinedSeen.add(f.streamUrl.trim().lowercase())) combinedFeeds.add(f)
                }
                val sorted = combinedFeeds.sortedByDescending { scoreLiveFeedPriority(it) }
                val primary = localFeeds.maxByOrNull { scoreLiveFeedPriority(it) } ?: sorted.first()
                val primaryUrlLow = primary.streamUrl.trim().lowercase()
                val reorderedFeeds = ArrayList<LiveChannel>(sorted.size)
                reorderedFeeds.add(primary)
                for (f in sorted) {
                    if (f.streamUrl.trim().lowercase() != primaryUrlLow) reorderedFeeds.add(f)
                }

                GroupedChannelEntry(
                    key = key,
                    displayName = cachedCleanName(primary.name),
                    primary = primary,
                    feeds = reorderedFeeds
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
        groupedChannels = computed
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

    // Re-evaluate event status against current clock so ended matches leave LIVE automatically
    val resolvedEvents = remember(events, nowMs) {
        events.map { ev ->
            val effective = AvoRepository.resolveEffectiveLiveStatus(ev, nowMs)
            if (effective == ev.status && (effective == "live") == ev.isLive) ev
            else ev.copy(
                status = effective,
                isLive = effective == "live",
                statusText = if (effective == "recent" && ev.status == "live") "ENDED" else ev.statusText
            )
        }
    }

    // PlayFy + CricFy Events filtered by sport, language & search
    val sportFilteredEvents = remember(resolvedEvents, selectedSportFilter, searchQuery) {
        val q = searchQuery.trim()
        resolvedEvents.filter { ev ->
            val sportOk = when (selectedSportFilter) {
                "All" -> true
                "Sports" -> ev.category.equals("Sports", true) ||
                    ev.category !in setOf("Cricket", "Football", "Combat", "Motorsport", "Basketball")
                "Combat" -> ev.category.equals("Combat", true) ||
                    COMBAT_EVENT_REGEX.containsMatchIn("${ev.title} ${ev.league} ${ev.matchType}")
                else -> ev.category.equals(selectedSportFilter, true) ||
                    ev.matchType.contains(selectedSportFilter, true)
            }
            val searchOk = q.isBlank() ||
                ev.title.contains(q, true) ||
                ev.league.contains(q, true) ||
                ev.teamA.contains(q, true) ||
                ev.teamB.contains(q, true) ||
                ev.channels.any { ch ->
                    ch.name.contains(q, true) ||
                        resolveLiveLanguageLabel(ch, ev.title).contains(q, true)
                }
            sportOk && searchOk
        }
    }

    // Keep all matches visible; language selection & badges live inside the Live section server picker
    val languageFilteredEvents = sportFilteredEvents

    val liveCount = remember(languageFilteredEvents) { languageFilteredEvents.count { it.status == "live" } }
    val upcomingCount = remember(languageFilteredEvents) { languageFilteredEvents.count { it.status == "upcoming" } }
    val recentCount = remember(languageFilteredEvents) { languageFilteredEvents.count { it.status == "recent" } }

    val displayedEvents = remember(languageFilteredEvents, selectedStatusFilter) {
        if (selectedStatusFilter == "All") languageFilteredEvents
        else languageFilteredEvents.filter { it.status == selectedStatusFilter }
    }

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
            .background(Color(0xFF05070E))
    ) {
        // Lightweight static frosted ambient backdrop (zero per-frame recomposition/redraw, bounds-safe)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.02f), Color.Transparent)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Frosted Glass Broadcast Header: Circular frosted '<' back orb or pulsing LIVE dot + Title + Count + Action Orbs
            val showChannelDrilldown = selectedCategoryId != null ||
                selectedNetworkId != null ||
                searchQuery.isNotBlank() ||
                favoritesOnly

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
                    if (showChannelDrilldown) {
                        val (topBackTap, _) = rememberLiveTapState(
                            onClick = {
                                selectedCategoryId = null
                                selectedNetworkId = null
                                favoritesOnly = false
                                searchQuery = ""
                                showSearch = false
                            },
                            pressedScale = 0.88f
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .then(topBackTap)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Sports Hub",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    } else {
                        // Isolated GPU-only pulsing live beacon (does not recompose parent)
                        Box(
                            modifier = Modifier.size(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                            )
                            PulsingLiveDot(color = Color(0xFFFF3B5C), sizeDp = 11)
                        }
                    }

                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (showChannelDrilldown) (activeHeaderTile?.label ?: "Channels") else "Live TV",
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.4).sp
                            )
                            AnimatedContent(
                                targetState = when {
                                    activeTab == "channels" && groupedChannels.isNotEmpty() -> "${groupedChannels.size} ch"
                                    activeTab == "events" && liveCount > 0 -> "$liveCount live"
                                    else -> ""
                                },
                                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                                label = "headerCountBadge"
                            ) { countLabel ->
                                if (countLabel.isNotBlank()) {
                                    val isLiveBadge = activeTab == "events"
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (isLiveBadge) Color(0x28FF2E55) else Color.White.copy(alpha = 0.08f)
                                            )
                                            .border(
                                                1.dp,
                                                if (isLiveBadge) Color(0x66FF2E55) else Color.White.copy(alpha = 0.14f),
                                                RoundedCornerShape(50)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 2.5.dp)
                                    ) {
                                        Text(
                                            text = countLabel.uppercase(),
                                            color = if (isLiveBadge) Color(0xFFFF7A93) else Color(0xFFCBD5E1),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val (favTap, _) = rememberLiveTapState(
                        onClick = {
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
                        pressedScale = 0.88f
                    )
                    val favBg by animateColorAsState(
                        targetValue = if (favoritesOnly) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.09f),
                        animationSpec = tween(220),
                        label = "favOrbBg"
                    )
                    val favBorder by animateColorAsState(
                        targetValue = if (favoritesOnly) Color.White.copy(alpha = 0.64f) else Color.White.copy(alpha = 0.18f),
                        animationSpec = tween(220),
                        label = "favOrbBorder"
                    )
                    Box(
                        modifier = Modifier
                            .size(39.dp)
                            .then(favTap)
                            .clip(CircleShape)
                            .background(favBg)
                            .border(1.dp, favBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (favoritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorites",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    val (searchTap, _) = rememberLiveTapState(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                        pressedScale = 0.88f
                    )
                    val searchBg by animateColorAsState(
                        targetValue = if (showSearch) Color(0xFF2563EB) else Color(0xCC111728),
                        animationSpec = tween(220),
                        label = "searchOrbBg"
                    )
                    Box(
                        modifier = Modifier
                            .size(39.dp)
                            .then(searchTap)
                            .clip(CircleShape)
                            .background(searchBg)
                            .border(
                                1.dp,
                                if (showSearch) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.16f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = showSearch,
                            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                            label = "searchIcon"
                        ) { open ->
                            Icon(
                                if (open) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    val (refreshTap, _) = rememberLiveTapState(
                        onClick = { if (!refreshing) loadAll(true) },
                        pressedScale = 0.88f
                    )
                    Box(
                        modifier = Modifier
                            .size(39.dp)
                            .then(refreshTap)
                            .clip(CircleShape)
                            .background(if (refreshing) Color(0xFF17223B) else Color(0xCC111728))
                            .border(
                                1.dp,
                                if (refreshing) Color(0xFF38BDF8).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        RefreshOrbIcon(refreshing = refreshing)
                    }
                }
            }

            // Frosted Glass 2-Tab Mode Switcher with Animated Color & Glow Transitions
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xE6101728), Color(0xE60B101C))
                        )
                    )
                    .border(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.06f))
                        ),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf(
                    Triple("events", "Live Events", Icons.Rounded.Radio),
                    Triple("channels", "TV Channels", Icons.Rounded.Tv)
                ).forEach { (key, label, icon) ->
                    val selected = activeTab == key
                    val (tabTap, _) = rememberLiveTapState(
                        onClick = {
                            activeTab = key
                            if (key == "events") {
                                selectedCategoryId = null
                                selectedNetworkId = null
                                favoritesOnly = false
                            }
                        },
                        pressedScale = 0.96f
                    )
                    val tabBgStart by animateColorAsState(
                        targetValue = if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent,
                        animationSpec = tween(260),
                        label = "tabBgStart"
                    )
                    val tabBgEnd by animateColorAsState(
                        targetValue = if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                        animationSpec = tween(260),
                        label = "tabBgEnd"
                    )
                    val tabBorderColor by animateColorAsState(
                        targetValue = if (selected) Color.White.copy(alpha = 0.56f) else Color.Transparent,
                        animationSpec = tween(240),
                        label = "tabBorder"
                    )
                    val tabTextColor by animateColorAsState(
                        targetValue = if (selected) Color.White else Color(0xFF94A3B8),
                        animationSpec = tween(200),
                        label = "tabText"
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(41.dp)
                            .then(tabTap)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.horizontalGradient(listOf(tabBgStart, tabBgEnd)))
                            .border(1.dp, tabBorderColor, RoundedCornerShape(10.dp)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tabTextColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            color = tabTextColor,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Smooth Expandable Glass Search Bar
            AnimatedVisibility(
                visible = showSearch,
                enter = fadeIn(tween(200)) + expandVertically(tween(240, easing = FastOutSlowInEasing)) + slideInVertically(tween(220)) { -it / 3 },
                exit = fadeOut(tween(150)) + shrinkVertically(tween(200)) + slideOutVertically(tween(180)) { -it / 3 }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .height(45.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xEB111829), Color(0xEB0C111E))
                            )
                        )
                        .border(
                            1.dp,
                            Brush.verticalGradient(
                                listOf(Color(0xFF38BDF8).copy(alpha = 0.40f), Color.White.copy(alpha = 0.12f))
                            ),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(9.dp))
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
                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            cursorBrush = SolidColor(Color(0xFF38BDF8)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable { searchQuery = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                "Clear",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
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
                        val (chipTap, _) = rememberLiveTapState(onClick = { selectedSportFilter = sf.id }, pressedScale = 0.94f)
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) Color(0xFF1F2A44) else Color(0xB80C101C),
                            animationSpec = tween(200),
                            label = "sportChipBg"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (selected) Color(0xFFFF2E55).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.10f),
                            animationSpec = tween(200),
                            label = "sportChipBorder"
                        )
                        Row(
                            modifier = Modifier
                                .then(chipTap)
                                .clip(RoundedCornerShape(12.dp))
                                .background(chipBg)
                                .border(1.dp, chipBorder, RoundedCornerShape(12.dp))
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
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                            )
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val statusItems = listOf(
                        Triple("All", "All (${languageFilteredEvents.size})", Color(0xFF38BDF8)),
                        Triple("live", "Live ($liveCount)", Color(0xFFEF4444)),
                        Triple("upcoming", "Upcoming ($upcomingCount)", Color(0xFF3B82F6)),
                        Triple("recent", "Recent ($recentCount)", Color(0xFF10B981))
                    )
                    items(statusItems, key = { it.first }) { (key, label, dotCol) ->
                        val selected = selectedStatusFilter == key
                        val (statusTap, _) = rememberLiveTapState(onClick = { selectedStatusFilter = key }, pressedScale = 0.94f)
                        val statusBg by animateColorAsState(
                            targetValue = if (selected) Color(0xFF161F34) else Color(0xB80A0E18),
                            animationSpec = tween(200),
                            label = "statusChipBg"
                        )
                        val statusBorder by animateColorAsState(
                            targetValue = if (selected) dotCol.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.13f),
                            animationSpec = tween(200),
                            label = "statusChipBorder"
                        )
                        Row(
                            modifier = Modifier
                                .then(statusTap)
                                .clip(RoundedCornerShape(12.dp))
                                .background(statusBg)
                                .border(1.dp, statusBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            when (key) {
                                "All" -> Icon(Icons.Rounded.CheckCircleOutline, null, tint = if (selected) dotCol else AvoColors.TextMuted, modifier = Modifier.size(14.dp))
                                "live" -> PulsingLiveDot(color = dotCol, sizeDp = 8)
                                "upcoming" -> Icon(Icons.Rounded.Event, null, tint = dotCol, modifier = Modifier.size(14.dp))
                                else -> Icon(Icons.Rounded.Assignment, null, tint = dotCol, modifier = Modifier.size(14.dp))
                            }
                            Text(
                                text = label,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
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
                                    if (selectedSportFilter != "All" || selectedStatusFilter != "All" || !selectedLanguageFilter.equals("All", true) || searchQuery.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.08f))
                                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    selectedSportFilter = "All"
                                                    selectedStatusFilter = "All"
                                                    selectedLanguageFilter = "All"
                                                    prefs.setLiveMatchLanguage("All")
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
                                                .background(Color.White.copy(alpha = 0.20f))
                                                .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(10.dp))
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
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Matches > Diagonal Split-Color Carousel at top
                            item(key = "eventsMatchesCarousel") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CarouselRowHeader(title = "Matches")
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        contentPadding = PaddingValues(horizontal = 2.dp)
                                    ) {
                                        itemsIndexed(displayedEvents.take(12), key = { idx, ev -> "ev-diag-$idx-${ev.id}" }) { _, ev ->
                                            DiagonalSplitMatchCard(
                                                event = ev,
                                                nowMs = nowMs,
                                                resolving = resolvingEventId == ev.id,
                                                serverBase = serverBase,
                                                onWatch = { openEventPlayback(ev) }
                                            )
                                        }
                                    }
                                }
                            }

                            val marqueeEvent = displayedEvents.firstOrNull { it.isLive } ?: displayedEvents.firstOrNull()
                            if (marqueeEvent != null) {
                                item(key = "marqueeEventSpotlight") {
                                    MlsCupFeaturedCard(
                                        event = marqueeEvent,
                                        nowMs = nowMs,
                                        resolving = resolvingEventId == marqueeEvent.id,
                                        serverBase = serverBase,
                                        onWatch = { openEventPlayback(marqueeEvent) }
                                    )
                                }
                            }

                            itemsIndexed(displayedEvents, key = { idx, ev -> "${idx}-${ev.id}" }) { idx, ev ->
                                Box(modifier = Modifier.liveStaggerEntrance(idx)) {
                                    LiveEventMatchCard(
                                        event = ev,
                                        nowMs = nowMs,
                                        resolving = resolvingEventId == ev.id,
                                        serverBase = serverBase,
                                        isReminded = ev.id in remindedMatchIds,
                                        onToggleReminder = { requestToggleMatchReminder(ev) },
                                        onWatch = { openEventPlayback(ev) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // TV Channels Tab — Full Apple TV Sports Hub transformation matching Screenshot 1
                    if (!showChannelDrilldown) {
                        LazyColumn(
                            state = channelsHubListState,
                            modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 165.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            // Section 1: Matches > Diagonal Split-Color Carousel (Screenshot 1)
                            if (events.isNotEmpty()) {
                                item(key = "matchesCarouselSection") {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        CarouselRowHeader(
                                            title = "Matches",
                                            onHeaderClick = { activeTab = "events" }
                                        )
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            contentPadding = PaddingValues(horizontal = 2.dp)
                                        ) {
                                            itemsIndexed(events.take(12), key = { idx, ev -> "hub-diag-$idx-${ev.id}" }) { _, ev ->
                                                DiagonalSplitMatchCard(
                                                    event = ev,
                                                    nowMs = nowMs,
                                                    resolving = resolvingEventId == ev.id,
                                                    serverBase = serverBase,
                                                    onWatch = { openEventPlayback(ev) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Section 2: All Clubs > Vibrant Colored Square Tiles Carousel (Screenshot 1)
                            item(key = "allClubsCarouselSection") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CarouselRowHeader(
                                        title = "All Clubs",
                                        subtitle = "Categories & Broadcast Networks",
                                        onHeaderClick = {
                                            selectedCategoryId = "All"
                                            selectedNetworkId = null
                                        }
                                    )
                                    val combinedHubTiles = remember(categoryTiles, networkTiles) {
                                        (categoryTiles.filterNot { it.id == "All" } + networkTiles).distinctBy { it.label.lowercase() }
                                    }
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(horizontal = 2.dp)
                                    ) {
                                        items(combinedHubTiles, key = { "club-${it.id}" }) { tile ->
                                            val isFavTile = tile.id == "Favorites" || favoriteChannelIds.contains(tile.id)
                                            AllClubsSquareTile(
                                                tile = tile,
                                                isActive = selectedCategoryId == tile.id || selectedNetworkId == tile.id,
                                                serverBase = serverBase,
                                                isFav = isFavTile,
                                                onToggleFav = {
                                                    if (tile.id == "Favorites") {
                                                        favoritesOnly = !favoritesOnly
                                                        selectedCategoryId = if (favoritesOnly) "Favorites" else null
                                                    }
                                                },
                                                onClick = {
                                                    if (networkTiles.any { it.id == tile.id }) {
                                                        selectedCategoryId = "All"
                                                        favoritesOnly = false
                                                        selectedNetworkId = tile.id
                                                    } else {
                                                        selectedNetworkId = null
                                                        selectedCategoryId = tile.id
                                                        favoritesOnly = tile.id == "Favorites"
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Section 3: MLS CUP Featured Spotlight Marquee Card (Screenshot 1)
                            val featuredEvent = remember(events) {
                                events.firstOrNull { it.isLive } ?: events.firstOrNull()
                            }
                            if (featuredEvent != null) {
                                item(key = "mlsCupMarqueeSpotlight") {
                                    MlsCupFeaturedCard(
                                        event = featuredEvent,
                                        nowMs = nowMs,
                                        resolving = resolvingEventId == featuredEvent.id,
                                        serverBase = serverBase,
                                        onWatch = { openEventPlayback(featuredEvent) }
                                    )
                                }
                            }

                            // Section 4: Live TV Channels Grid
                            item(key = "liveChannelsGridHeader") {
                                CarouselRowHeader(
                                    title = "Live Channels",
                                    subtitle = "${groupedChannels.size} channels available"
                                )
                            }

                            val cardRows = pagedGroups.chunked(2)
                            items(cardRows.size, key = { "mainchgrid-$it" }) { rowIdx ->
                                val pair = cardRows[rowIdx]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liveStaggerEntrance(rowIdx),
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
                                            onOpenServerPicker = { openGroupServerPicker(entry) },
                                            onPlay = { handlePlayGroup(entry) }
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }

                            if (pagedGroups.size < groupedChannels.size) {
                                item(key = "loadMoreMainChannels") {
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
                    } else {
                        // Inside TV Channels Drilldown — matching Screenshot 1 top-left '<' orb & category pills
                        LazyColumn(
                            state = channelsDrillListState,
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
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(activeHeaderTile.glowColor.copy(alpha = 0.16f), Color(0xEB0E1422))
                                                    )
                                                )
                                                .border(
                                                    1.dp,
                                                    Brush.horizontalGradient(
                                                        listOf(activeHeaderTile.glowColor.copy(alpha = 0.36f), Color.White.copy(alpha = 0.10f))
                                                    ),
                                                    RoundedCornerShape(16.dp)
                                                )
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            val (backTap, _) = rememberLiveTapState(
                                                onClick = {
                                                    selectedCategoryId = null
                                                    selectedNetworkId = null
                                                    favoritesOnly = false
                                                },
                                                pressedScale = 0.90f
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .then(backTap)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.16f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                    contentDescription = "Back",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(19.dp)
                                                )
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
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        // Quick Horizontal Category Switcher with animated color selection
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            itemsIndexed(categoryTiles, key = { idx, cat -> "catpill-$idx-${cat.id}" }) { _, cat ->
                                                val isSel = selectedNetworkId == null && selectedCategoryId == cat.id
                                                val (pillTap, _) = rememberLiveTapState(
                                                    onClick = {
                                                        selectedNetworkId = null
                                                        selectedCategoryId = cat.id
                                                        favoritesOnly = cat.id == "Favorites"
                                                    },
                                                    pressedScale = 0.93f
                                                )
                                                val pillBg by animateColorAsState(
                                                    targetValue = if (isSel) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                                                    animationSpec = tween(200),
                                                    label = "catPillBg"
                                                )
                                                val pillBorder by animateColorAsState(
                                                    targetValue = if (isSel) Color.White.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.12f),
                                                    animationSpec = tween(200),
                                                    label = "catPillBorder"
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .height(38.dp)
                                                        .then(pillTap)
                                                        .clip(RoundedCornerShape(11.dp))
                                                        .background(pillBg)
                                                        .border(1.dp, pillBorder, RoundedCornerShape(11.dp))
                                                        .padding(horizontal = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = cat.icon,
                                                        contentDescription = null,
                                                        tint = if (isSel) Color.White else cat.glowColor,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = cat.label,
                                                        color = if (isSel) Color.White else Color(0xFFCBD5E1),
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold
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
                                            .liveStaggerEntrance(0)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0x38E50914), Color(0x262563EB), Color(0xF00B101D))
                                                )
                                            )
                                            .border(
                                                1.dp,
                                                Brush.verticalGradient(
                                                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
                                                ),
                                                RoundedCornerShape(20.dp)
                                            )
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(modifier = Modifier.width(118.dp)) {
                                                ChannelPreviewThumbnail(
                                                    channel = spotlightEntry.primary,
                                                    serverBase = serverBase,
                                                    compact = true
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    PulsingLiveDot(color = Color(0xFFFF3B5C), sizeDp = 7)
                                                    Text(
                                                        text = "FEATURED BROADCAST · LIVE NOW",
                                                        color = Color(0xFFF1F5F9),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = 0.7.sp
                                                    )
                                                }
                                                Text(
                                                    text = spotlightEntry.displayName,
                                                    color = Color.White,
                                                    fontSize = 16.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 2,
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
                                            val (watchSpotTap, _) = rememberLiveTapState(
                                                onClick = { handlePlayGroup(spotlightEntry) },
                                                pressedScale = 0.96f
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(41.dp)
                                                    .then(watchSpotTap)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color.White.copy(alpha = 0.20f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.36f), RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text("Watch Live", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }

                                            if (spotlightEntry.feeds.size > 1) {
                                                val (spotSrvTap, _) = rememberLiveTapState(
                                                    onClick = { openGroupServerPicker(spotlightEntry) },
                                                    pressedScale = 0.94f
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .height(41.dp)
                                                        .then(spotSrvTap)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Color(0x2838BDF8))
                                                        .border(1.dp, Color(0x6638BDF8), RoundedCornerShape(12.dp))
                                                        .padding(horizontal = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Dns, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(14.dp))
                                                    Text("${spotlightEntry.feeds.size} Servers", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .height(41.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Color.White.copy(alpha = 0.08f))
                                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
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
                                                        .height(41.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Color.White.copy(alpha = 0.08f))
                                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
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
                                                    .background(Color.White.copy(alpha = 0.20f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(10.dp))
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
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liveStaggerEntrance(rowIdx),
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
                                                onOpenServerPicker = { openGroupServerPicker(entry) },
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

    // Enhanced Glassmorphic Multi-Feed Live TV Server Picker Sheet
    if (pickerFeeds.isNotEmpty()) {
        LiveTvServerPickerSheet(
            title = pickerTitle,
            subtitle = pickerSubtitle,
            feeds = pickerFeeds,
            initialLanguageFilter = selectedLanguageFilter,
            onSelectLanguageFilter = { nextLang ->
                selectedLanguageFilter = nextLang
                prefs.setLiveMatchLanguage(nextLang)
            },
            resolvingChannelId = resolvingChannelId,
            serverBase = serverBase,
            onDismiss = {
                pickerFeeds = emptyList()
                pickerPendingSiblings = emptyList()
            },
            onSelectFeed = { chosen ->
                val pendingSiblings = pickerPendingSiblings
                val siblings = (pickerFeeds + pendingSiblings).filter { it.streamUrl != chosen.streamUrl }
                pickerFeeds = emptyList()
                pickerPendingSiblings = emptyList()
                openChannelPlayback(chosen, overrideTitle = pickerTitle, siblingFeeds = siblings)
            }
        )
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveTvServerPickerSheet(
    title: String,
    subtitle: String,
    feeds: List<LiveChannel>,
    initialLanguageFilter: String = "All",
    onSelectLanguageFilter: (String) -> Unit = {},
    resolvingChannelId: String?,
    serverBase: String,
    onDismiss: () -> Unit,
    onSelectFeed: (LiveChannel) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val firstLogo = remember(feeds) { feeds.firstOrNull { !it.logo.isNullOrBlank() }?.logo }
    val logoCandidates = remember(firstLogo, serverBase) { buildLogoCandidates(firstLogo, serverBase) }
    val feedLanguages = remember(feeds, title) {
        feeds.map { resolveLiveLanguageLabel(it, title) }
            .filter { it.isNotBlank() && !it.equals("All", true) }
            .distinct()
    }
    var sheetLanguageFilter by remember(feeds, initialLanguageFilter) {
        mutableStateOf(
            if (!initialLanguageFilter.equals("All", true) &&
                feedLanguages.any { it.contains(initialLanguageFilter, true) }
            ) {
                initialLanguageFilter
            } else {
                "All"
            }
        )
    }
    val visibleFeeds = remember(feeds, sheetLanguageFilter, title) {
        if (sheetLanguageFilter.equals("All", true)) feeds
        else feeds.filter { ch ->
            val lang = resolveLiveLanguageLabel(ch, title)
            lang.contains(sheetLanguageFilter, true) ||
                (lang.equals("Dual Audio", true) &&
                    (sheetLanguageFilter.equals("Hindi", true) || sheetLanguageFilter.equals("English", true)))
        }.ifEmpty { feeds }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xEB0B0D12),
        contentColor = Color.White,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f))
            )
        }
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle neutral frosted glass top sheen inside the picker sheet
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.02f), Color.Transparent)
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row: Emblem + Title + Server Count + Glass Close Orb
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(listOf(Color(0xFF172036), Color(0xFF0F1524)))
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (logoCandidates.isNotEmpty()) {
                            ResilientUrlImage(
                                urls = logoCandidates,
                                contentDescription = title,
                                contentScale = ContentScale.Fit,
                                maxSizePx = 160,
                                modifier = Modifier.fillMaxSize().padding(6.dp),
                                fallbackContent = {
                                    Icon(Icons.Rounded.Dns, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(22.dp))
                                }
                            )
                        } else {
                            Icon(Icons.Rounded.Dns, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(22.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PulsingLiveDot(color = Color(0xFF10B981), sizeDp = 7)
                            Text(
                                text = subtitle.ifBlank { "Select broadcast feed (${feeds.size} servers)" },
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val (closeTap, _) = rememberLiveTapState(onClick = onDismiss, pressedScale = 0.88f)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .then(closeTap)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }

                // Auto-Failover Info Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0x1E10B981), Color(0x1838BDF8))
                            )
                        )
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Bolt, null, tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                    Text(
                        text = "Auto-failover enabled · Best broadcast servers ranked first",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (feedLanguages.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val langTabs = listOf("All") + feedLanguages
                        items(langTabs, key = { it }) { langOpt ->
                            val isSel = sheetLanguageFilter.equals(langOpt, true)
                            val (_, bBorder, bText) = if (langOpt == "All") {
                                Triple(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.56f), Color.White.copy(alpha = 0.86f))
                            } else {
                                liveLanguageBadgeStyle(langOpt)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.06f))
                                    .border(
                                        1.dp,
                                        if (isSel) bBorder else Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        sheetLanguageFilter = langOpt
                                        onSelectLanguageFilter(langOpt)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (langOpt == "All") {
                                    Icon(
                                        imageVector = Icons.Rounded.Translate,
                                        contentDescription = null,
                                        tint = if (isSel) Color.White else bText.copy(alpha = 0.72f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = if (langOpt == "All") "All Languages (${feeds.size})" else langOpt,
                                    color = if (isSel) Color.White else bText.copy(alpha = 0.90f),
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    itemsIndexed(visibleFeeds, key = { idx, feed -> "${idx}-${feed.id}-${feed.streamUrl}" }) { idx, feed ->
                        val isResolvingThis = resolvingChannelId == feed.id
                        val isLazy = feed.streamUrl.startsWith("stremio-lazy://", ignoreCase = true)
                        val isPrimaryBest = idx == 0
                        val formatTag = when {
                            feed.format.equals("dash", true) || feed.streamUrl.contains(".mpd", true) -> "DASH"
                            feed.format.equals("ts", true) || feed.streamUrl.contains(".ts", true) -> "MPEG-TS"
                            feed.format.equals("hls", true) || feed.streamUrl.contains("m3u8", true) -> "HLS"
                            isLazy -> "LIVE FEED"
                            else -> "STREAM"
                        }
                        val sourceName = sanitizeSourceDisplayName(feed.playlistName, "Broadcast")
                        val feedLanguage = resolveLiveLanguageLabel(feed, title).ifBlank { "Global" }
                        val (langBg, langBorder, langText) = liveLanguageBadgeStyle(feedLanguage)
                        val totalFallbacks = feed.fallbackUrls.size + 1
                        val (rowTap, pressed) = rememberLiveTapState(
                            onClick = { if (resolvingChannelId == null) onSelectFeed(feed) },
                            pressedScale = 0.975f
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liveStaggerEntrance(idx)
                                .then(rowTap)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    when {
                                        pressed -> Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.09f)))
                                        isPrimaryBest -> Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.07f)))
                                        else -> Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.03f)))
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        isPrimaryBest -> Color.White.copy(alpha = 0.50f)
                                        isResolvingThis -> Color.White.copy(alpha = 0.65f)
                                        else -> Color.White.copy(alpha = 0.14f)
                                    },
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(horizontal = 13.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Server Index / Play Orb
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isPrimaryBest) {
                                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.14f)))
                                        } else {
                                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.06f)))
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (isPrimaryBest) Color.White.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.22f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isResolvingThis) {
                                    Material3ExpressiveLoader(size = 18.dp, color = Color.White)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = feed.name,
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isPrimaryBest) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color.White.copy(alpha = 0.22f))
                                                .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                        ) {
                                            Text(
                                                text = "BEST",
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.5.sp
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    // Language badge shown strictly inside the Live TV Server Picker
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(langBg)
                                            .border(1.dp, langBorder, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Translate,
                                            contentDescription = null,
                                            tint = langText,
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Text(
                                            text = feedLanguage.uppercase(),
                                            color = langText,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.3.sp,
                                            maxLines = 1
                                        )
                                    }

                                    // Source pill
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.White.copy(alpha = 0.07f))
                                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = sourceName,
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Protocol / mode pill
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isLazy) Color(0x2238BDF8) else Color(0x2210B981))
                                            .border(
                                                1.dp,
                                                if (isLazy) Color(0x5538BDF8) else Color(0x5510B981),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isLazy) "$formatTag · Fast" else "$formatTag · ($totalFallbacks)",
                                            color = if (isLazy) Color(0xFF7DD3FC) else Color(0xFF6EE7B7),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // 4-Bar Animated Signal Strength Indicator
                            LiveSignalBars(
                                activeBars = when {
                                    isPrimaryBest -> 4
                                    !isLazy -> 3
                                    else -> 3
                                },
                                tint = if (isPrimaryBest) Color(0xFF34D399) else Color(0xFF38BDF8)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSignalBars(activeBars: Int, tint: Color) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        modifier = Modifier.padding(start = 2.dp)
    ) {
        val heights = listOf(6.dp, 9.dp, 12.dp, 15.dp)
        heights.forEachIndexed { idx, h ->
            val lit = idx < activeBars
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (lit) tint else Color.White.copy(alpha = 0.16f))
            )
        }
    }
}

@Composable
private fun Modifier.liveStaggerEntrance(index: Int): Modifier = this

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
                    Brush.verticalGradient(listOf(tile.glowColor.copy(alpha = 0.28f), Color(0xFF0E1422)))
                } else {
                    Brush.verticalGradient(listOf(tile.glowColor.copy(alpha = 0.09f), Color(0xFF0E1422), Color(0xFF080C16)))
                }
            )
            .border(
                1.dp,
                if (isActive || pressed) {
                    Brush.verticalGradient(listOf(tile.glowColor.copy(alpha = 0.75f), tile.glowColor.copy(alpha = 0.20f)))
                } else {
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.05f)))
                },
                RoundedCornerShape(22.dp)
            )
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(tile.glowColor.copy(alpha = 0.34f), Color.Transparent)
                        )
                    )
            )
            LiveCategoryOrb(tile = tile, sizeDp = 54, serverBase = serverBase)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = tile.label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showCount) {
                Text(
                    text = "${tile.count} ch",
                    color = Color(0xFF94A3B8),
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
        channel.name.trim().split(WHITESPACE_SPLIT_REGEX).take(2)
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
            .border(1.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(glowPrimary, Color.Transparent),
                    center = Offset(size.width * 0.8f, size.height * 0.2f),
                    radius = size.maxDimension * 0.85f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(glowSecondary, Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.85f),
                    radius = size.maxDimension * 0.75f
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
                maxSizePx = if (compact) 256 else 420,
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
                .background(Color.White.copy(alpha = 0.09f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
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
    onOpenServerPicker: () -> Unit,
    onPlay: () -> Unit
) {
    val channel = entry.primary
    val (tapMod, pressed) = rememberLiveTapState(onClick = onPlay, pressedScale = 0.965f)
    val favScale by animateFloatAsState(
        targetValue = if (isFav) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        label = "favHeartBounce"
    )

    Column(
        modifier = modifier
            .then(tapMod)
            .clip(RoundedCornerShape(17.dp))
            .background(
                if (pressed) {
                    Brush.verticalGradient(listOf(Color(0xFF1A233A), Color(0xFF101727)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xEB111829), Color(0xEB0A0F1A)))
                }
            )
            .border(
                1.dp,
                if (pressed) {
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f)))
                } else {
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f)))
                },
                RoundedCornerShape(17.dp)
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            ChannelPreviewThumbnail(channel = channel, serverBase = serverBase)

            // LIVE micro corner badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PulsingLiveDot(color = Color(0xFFFF3B5C), sizeDp = 6)
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
            }

            // Favorite overlay button with spring pop
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(30.dp)
                    .graphicsLayer {
                        scaleX = favScale
                        scaleY = favScale
                    }
                    .clip(CircleShape)
                    .background(if (isFav) Color.White.copy(alpha = 0.26f) else Color.Black.copy(alpha = 0.60f))
                    .border(
                        1.dp,
                        if (isFav) Color.White.copy(alpha = 0.66f) else Color.White.copy(alpha = 0.22f),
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
                        .background(Color.White.copy(alpha = 0.22f))
                        .border(1.dp, Color.White.copy(alpha = 0.52f), CircleShape),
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
                fontWeight = FontWeight.Bold,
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
                .background(Color.White.copy(alpha = 0.08f))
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
                    color = Color(0xFFA7F3D0),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (entry.feeds.size > 1) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0x2238BDF8))
                        .border(1.dp, Color(0x5538BDF8), RoundedCornerShape(7.dp))
                        .clickable { onOpenServerPicker() }
                        .padding(horizontal = 6.dp, vertical = 2.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${entry.feeds.size} feeds",
                        color = Color(0xFF7DD3FC),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Choose server",
                        tint = Color(0xFF7DD3FC),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RefreshOrbIcon(refreshing: Boolean) {
    if (refreshing) {
        val spinTransition = rememberInfiniteTransition(label = "refreshSpinTransition")
        val refreshSpin by spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing), RepeatMode.Restart),
            label = "refreshSpin"
        )
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Refresh",
            tint = Color(0xFF7DD3FC),
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = refreshSpin }
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Refresh",
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PulsingLiveDot(color: Color, sizeDp: Int = 8) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size((sizeDp * 0.45f).coerceAtLeast(2.5f).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.85f))
        )
    }
}

private fun resolveTeamColor(teamName: String, isTeamB: Boolean = false): Pair<Color, Color> {
    val paletteA = listOf(
        Pair(Color(0xFF8E1B2D), Color(0xFF6B1220)), // Crimson Red (like St. Louis)
        Pair(Color(0xFFE65100), Color(0xFFBF360C)), // Fiery Vermilion (like Cincinnati)
        Pair(Color(0xFFB71C1C), Color(0xFF7F0000)), // Rich Burgundy
        Pair(Color(0xFF7B1FA2), Color(0xFF4A148C)), // Royal Purple
        Pair(Color(0xFFD84315), Color(0xFF870000)), // Deep Orange
        Pair(Color(0xFFC2185B), Color(0xFF880E4F))  // Rose Fuchsia
    )
    val paletteB = listOf(
        Pair(Color(0xFF3083DB), Color(0xFF195594)), // Vibrant Sky Blue (like Charlotte)
        Pair(Color(0xFF1976D2), Color(0xFF0D47A1)), // Royal Blue
        Pair(Color(0xFF8D6E63), Color(0xFF4E342E)), // Bronze Amber
        Pair(Color(0xFF00897B), Color(0xFF004D40)), // Emerald Teal
        Pair(Color(0xFF3949AB), Color(0xFF1A237E)), // Indigo
        Pair(Color(0xFF32B34B), Color(0xFF1D8232))  // Austin Green
    )
    val hash = kotlin.math.abs(teamName.trim().lowercase().hashCode())
    return if (isTeamB) {
        paletteB[hash % paletteB.size]
    } else {
        paletteA[hash % paletteA.size]
    }
}

/**
 * Diagonal Split-Color Match Card matching Screenshot 1 (Matches > row)
 */
@Composable
private fun DiagonalSplitMatchCard(
    event: LiveEventItem,
    nowMs: Long,
    resolving: Boolean,
    serverBase: String,
    onWatch: () -> Unit
) {
    val (tapMod, _) = rememberLiveTapState(onClick = onWatch, pressedScale = 0.96f)
    val effectiveStatus = remember(event, nowMs) {
        AvoRepository.resolveEffectiveLiveStatus(event, nowMs)
    }
    val isLive = effectiveStatus == "live"
    val isTeamMatch = event.teamA.isNotBlank() && event.teamB.isNotBlank()

    val (colA1, colA2) = remember(event.teamA) {
        resolveTeamColor(event.teamA.ifBlank { event.title }, isTeamB = false)
    }
    val (colB1, colB2) = remember(event.teamB) {
        resolveTeamColor(event.teamB.ifBlank { event.league }, isTeamB = true)
    }

    val datePillText = remember(event.id, effectiveStatus, event.startTimeMs, nowMs) {
        when {
            isLive -> "LIVE NOW"
            event.startTimeMs > 0L -> {
                try {
                    SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(event.startTimeMs))
                } catch (_: Exception) {
                    "Upcoming"
                }
            }
            else -> "Live Match"
        }
    }

    val cardShape = RoundedCornerShape(20.dp)

    Box(
        modifier = Modifier
            .width(252.dp)
            .height(172.dp)
            .then(tapMod)
            .shadow(16.dp, cardShape, spotColor = Color.Black.copy(alpha = 0.85f))
            .clip(cardShape)
            .border(
                0.9.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                ),
                cardShape
            )
    ) {
        // Diagonal Split-Color Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            if (isTeamMatch) {
                val pathA = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.60f, 0f)
                    lineTo(w * 0.38f, h)
                    lineTo(0f, h)
                    close()
                }
                val pathB = Path().apply {
                    moveTo(w * 0.60f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h)
                    lineTo(w * 0.38f, h)
                    close()
                }
                drawPath(pathA, brush = Brush.verticalGradient(listOf(colA1, colA2)))
                drawPath(pathB, brush = Brush.verticalGradient(listOf(colB1, colB2)))
                // Diagonal sheen divider line
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(w * 0.60f, 0f),
                    end = Offset(w * 0.38f, h),
                    strokeWidth = 1.5f
                )
            } else {
                drawRect(
                    brush = Brush.linearGradient(
                        listOf(colA1, colB2)
                    )
                )
            }
        }

        // Top subtle dark gradient scrim for pill contrast
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                    )
                )
        )

        // Bottom dark gradient scrim for title readability
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
        )

        // Top Row: Date/LIVE Pill (top-left) + Source/Apple TV badge (top-right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = datePillText,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.44f))
                        .padding(horizontal = 6.dp, vertical = 2.5.dp)
                ) {
                    Text(
                        text = "tv",
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                if (event.channels.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${event.channels.size} SRV",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Center: Circular Team Emblems on their respective diagonal color halves
        if (isTeamMatch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(horizontal = 34.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TeamCircularEmblem(
                    imageUrl = event.teamAFlag ?: event.imageUrl,
                    fallbackLabel = event.teamA,
                    sizeDp = 52,
                    serverBase = serverBase,
                    liveHalo = isLive
                )
                TeamCircularEmblem(
                    imageUrl = event.teamBFlag ?: event.imageUrl,
                    fallbackLabel = event.teamB,
                    sizeDp = 52,
                    serverBase = serverBase,
                    liveHalo = isLive
                )
            }
        } else {
            Box(
                modifier = Modifier.align(Alignment.Center)
            ) {
                TeamCircularEmblem(
                    imageUrl = event.imageUrl ?: event.teamAFlag,
                    fallbackLabel = event.title,
                    sizeDp = 54,
                    serverBase = serverBase,
                    liveHalo = isLive
                )
            }
        }

        // Bottom: Bold Crisp Title (e.g. "St. Louis vs. Charlotte")
        val matchTitle = if (isTeamMatch) {
            "${event.teamA} vs. ${event.teamB}"
        } else {
            event.title
        }
        Text(
            text = matchTitle,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )

        if (resolving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Material3ExpressiveLoader(size = 28.dp, color = Color.White)
            }
        }
    }
}

/**
 * All Clubs Vibrant Colored Square Tile matching Screenshot 1 (All Clubs > row)
 */
@Composable
private fun AllClubsSquareTile(
    tile: LiveHubTile,
    isActive: Boolean,
    serverBase: String,
    onToggleFav: (() -> Unit)? = null,
    isFav: Boolean = false,
    onClick: () -> Unit
) {
    val (tapMod, pressed) = rememberLiveTapState(onClick = onClick, pressedScale = 0.94f)
    val tileShape = RoundedCornerShape(18.dp)
    val (col1, col2) = remember(tile.label, tile.glowColor) {
        val hash = kotlin.math.abs(tile.label.hashCode())
        val palette = listOf(
            Pair(Color(0xFF8E1B2D), Color(0xFF6B1220)), // Crimson Red (Atlanta)
            Pair(Color(0xFF32B34B), Color(0xFF1D8232)), // Vibrant Green (Austin)
            Pair(Color(0xFF3083DB), Color(0xFF195594)), // Vibrant Sky Blue (Charlotte)
            Pair(Color(0xFFE65100), Color(0xFFBF360C)), // Fiery Orange (Cincinnati)
            Pair(Color(0xFF8E24AA), Color(0xFF5E1273)), // Rich Purple
            Pair(Color(0xFF00897B), Color(0xFF004D40)), // Deep Teal
            Pair(Color(0xFF1E88E5), Color(0xFF0D47A1)), // Royal Blue
            Pair(Color(0xFFD81B60), Color(0xFF880E4F))  // Rose Fuchsia
        )
        palette[hash % palette.size]
    }

    Box(
        modifier = Modifier
            .size(width = 106.dp, height = 110.dp)
            .then(tapMod)
            .shadow(12.dp, tileShape, spotColor = Color.Black.copy(alpha = 0.85f))
            .clip(tileShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (pressed) col1.copy(alpha = 0.82f) else col1,
                        if (pressed) col2.copy(alpha = 0.82f) else col2
                    )
                )
            )
            .border(
                1.dp,
                if (isActive) Color.White else Color.White.copy(alpha = 0.22f),
                tileShape
            )
            .padding(8.dp)
    ) {
        // Top-left: hollow star outline (☆) matching Screenshot 1
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(24.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onToggleFav?.invoke() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.FavoriteBorder,
                contentDescription = "Star",
                tint = if (isFav) Color(0xFFFFD700) else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(15.dp)
            )
        }

        // Center: Category / Network emblem or orb
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 12.dp)
        ) {
            LiveCategoryOrb(tile = tile, sizeDp = 42, serverBase = serverBase)
        }

        // Bottom: centered crisp white label
        Text(
            text = tile.label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        )
    }
}

/**
 * Featured Spotlight Marquee Card matching MLS CUP Messi/Müller card in Screenshot 1
 */
@Composable
private fun MlsCupFeaturedCard(
    event: LiveEventItem,
    nowMs: Long,
    resolving: Boolean,
    serverBase: String,
    onWatch: () -> Unit
) {
    val (tapMod, _) = rememberLiveTapState(onClick = onWatch, pressedScale = 0.98f)
    val cardShape = RoundedCornerShape(22.dp)
    val effectiveStatus = remember(event, nowMs) {
        AvoRepository.resolveEffectiveLiveStatus(event, nowMs)
    }
    val isLive = effectiveStatus == "live"
    val isUpcoming = effectiveStatus == "upcoming"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(340.dp)
            .then(tapMod)
            .shadow(20.dp, cardShape, spotColor = Color.Black)
            .clip(cardShape)
            .background(Color(0xFF141419))
            .border(0.9.dp, Color.White.copy(alpha = 0.22f), cardShape)
    ) {
        // Rich background poster or dual-team artwork
        if (!event.imageUrl.isNullOrBlank()) {
            ResilientUrlImage(
                urls = listOfNotNull(event.imageUrl, event.teamAFlag, event.teamBFlag),
                contentDescription = event.title,
                contentScale = ContentScale.Crop,
                showShimmerWhileLoading = true,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Elegant gold/champagne ambient stadium backdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF4A3E26),
                                Color(0xFF261E14),
                                Color(0xFF0F0C08)
                            )
                        )
                    )
            )
            // Center dual emblems if team match
            if (event.teamA.isNotBlank() && event.teamB.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 40.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TeamCircularEmblem(event.teamAFlag, event.teamA, 84, serverBase, liveHalo = isLive)
                    Text("VS", color = Color.White.copy(alpha = 0.6f), fontSize = 18.sp, fontWeight = FontWeight.Black)
                    TeamCircularEmblem(event.teamBFlag, event.teamB, 84, serverBase, liveHalo = isLive)
                }
            }
        }

        // Multi-tier gradient overlay to ensure text is crystal clear
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.35f),
                        0.40f to Color.Transparent,
                        0.75f to Color.Black.copy(alpha = 0.75f),
                        1f to Color.Black.copy(alpha = 0.94f)
                    )
                )
        )

        // Top-left league emblem & header (like "🏆 MLS CUP")
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.50f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = (event.league.ifBlank { "MLS CUP" }).uppercase(),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
            }
        }

        // Bottom content
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Status pill ("Final" / "LIVE")
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isLive) Color(0xCCFF2E55) else Color.Black.copy(alpha = 0.58f))
                    .border(0.7.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (isLive) "LIVE NOW" else if (isUpcoming) "UPCOMING" else "Final",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Bold stacked typography
            Text(
                text = event.title.uppercase(),
                style = TextStyle(
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    lineHeight = 28.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.70f),
                        offset = Offset(0f, 3f),
                        blurRadius = 10f
                    )
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (event.score.isNotBlank()) {
                Text(
                    text = event.score,
                    color = Color(0xFFF1F5F9),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (resolving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Material3ExpressiveLoader(size = 32.dp, color = Color.White)
            }
        }
    }
}

@Composable
private fun LiveEventMatchCard(
    event: LiveEventItem,
    nowMs: Long,
    resolving: Boolean,
    serverBase: String,
    isReminded: Boolean = false,
    onToggleReminder: (() -> Unit)? = null,
    onWatch: () -> Unit
) {
    val (tapMod, pressed) = rememberLiveTapState(onClick = onWatch, pressedScale = 0.985f)
    val isTeamMatch = event.teamA.isNotBlank() && event.teamB.isNotBlank()
    val effectiveStatus = remember(event, nowMs) {
        AvoRepository.resolveEffectiveLiveStatus(event, nowMs)
    }
    val isLive = effectiveStatus == "live"

    val statusTimerText = remember(event.id, effectiveStatus, event.startTimeMs, event.endTimeMs, event.statusText, nowMs) {
        when (effectiveStatus) {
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

    val cardBorderBrush = when (effectiveStatus) {
        "live" -> Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.08f))
        )
        "upcoming" -> Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
        )
        else -> Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f))
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(tapMod)
            .clip(RoundedCornerShape(20.dp))
            .background(
                when {
                    pressed -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.07f)))
                    isLive -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color(0xCC0D1017), Color(0xD6080A0F)))
                    else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color(0xD6080A0F)))
                }
            )
            .border(1.dp, cardBorderBrush, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                val dotColor = when (effectiveStatus) {
                    "live" -> Color(0xFFFF3B5C)
                    "upcoming" -> Color(0xFF94A3B8)
                    else -> Color(0xFF64748B)
                }
                if (isLive) {
                    PulsingLiveDot(color = dotColor, sizeDp = 8)
                } else {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
                Text(
                    text = statusTimerText,
                    color = if (isLive) Color(0xFFF8FAFC) else Color(0xFFCBD5E1),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (event.channels.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.34f), RoundedCornerShape(7.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${event.channels.size} SRV",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = event.matchType.ifBlank { event.category }.uppercase(),
                        color = Color(0xFFCBD5E1),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                }
                if (effectiveStatus == "upcoming" && event.startTimeMs > nowMs && onToggleReminder != null) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isReminded) Color(0xFF3B82F6).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f))
                            .border(
                                1.dp,
                                if (isReminded) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.18f),
                                CircleShape
                            )
                            .clickable { onToggleReminder() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isReminded) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                            contentDescription = if (isReminded) "Remove match reminder" else "Remind me 10 min before kickoff",
                            tint = if (isReminded) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (isTeamMatch) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (event.league.isNotBlank() && !event.league.equals(event.category, true)) {
                    Text(
                        text = event.league,
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        TeamCircularEmblem(
                            imageUrl = event.teamAFlag ?: event.imageUrl,
                            fallbackLabel = event.teamA,
                            sizeDp = 46,
                            serverBase = serverBase,
                            liveHalo = isLive
                        )
                        Text(
                            text = event.teamA,
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .widthIn(min = 44.dp, max = 76.dp)
                            .padding(horizontal = 4.dp, vertical = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.09f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "VS",
                                color = Color(0xFFCBD5E1),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            )
                        }
                        if (event.score.isNotBlank()) {
                            Text(
                                text = event.score,
                                color = Color(0xFFE2E8F0),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        TeamCircularEmblem(
                            imageUrl = event.teamBFlag ?: event.imageUrl,
                            fallbackLabel = event.teamB,
                            sizeDp = 46,
                            serverBase = serverBase,
                            liveHalo = isLive
                        )
                        Text(
                            text = event.teamB,
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                TeamCircularEmblem(
                    imageUrl = event.imageUrl ?: event.teamAFlag,
                    fallbackLabel = event.title,
                    sizeDp = 48,
                    serverBase = serverBase,
                    darkRing = true,
                    liveHalo = isLive
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = event.title,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        lineHeight = 18.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (event.league.isNotBlank() && !event.league.equals(event.title, true)) {
                        Text(
                            text = event.league,
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val isUpcomingNoStream = effectiveStatus == "upcoming" && !event.hasDedicatedStream && event.channels.isEmpty()
        val ctaBg = if (isUpcomingNoStream) {
            Color.White.copy(alpha = 0.08f)
        } else {
            Color.White.copy(alpha = 0.18f)
        }
        val ctaBorder = if (isUpcomingNoStream) {
            Color.White.copy(alpha = 0.16f)
        } else {
            Color.White.copy(alpha = 0.34f)
        }
        val ctaLabel = when {
            isUpcomingNoStream && event.startTimeMs > nowMs ->
                "Upcoming · Starts at ${formatClockTime(event.startTimeMs)}"
            isUpcomingNoStream -> "Scheduled · Streams Open Soon"
            isTeamMatch -> "Watch Match"
            else -> "Watch Event"
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(45.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(ctaBg)
                .border(1.dp, ctaBorder, RoundedCornerShape(13.dp))
                .clickable(enabled = !resolving) { onWatch() },
            contentAlignment = Alignment.Center
        ) {
            Row(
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
}

@Composable
private fun TeamCircularEmblem(
    imageUrl: String?,
    fallbackLabel: String,
    sizeDp: Int,
    serverBase: String,
    darkRing: Boolean = false,
    liveHalo: Boolean = false
) {
    val initials = remember(fallbackLabel) {
        fallbackLabel.trim().split(WHITESPACE_SPLIT_REGEX).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
            .ifBlank { "TV" }
    }
    val urls = remember(imageUrl, serverBase) { buildLogoCandidates(imageUrl, serverBase) }
    val ringBorder = if (liveHalo) {
        SolidColor(Color.White.copy(alpha = 0.58f))
    } else {
        SolidColor(Color.White.copy(alpha = 0.22f))
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (darkRing) Color(0xFF101624) else Color.White)
            .border(if (liveHalo) 2.dp else 1.5.dp, ringBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (urls.isNotEmpty()) {
            ResilientUrlImage(
                urls = urls,
                contentDescription = fallbackLabel,
                contentScale = ContentScale.Crop,
                maxSizePx = (sizeDp * 3).coerceIn(96, 256),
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
            val init = tile.label.trim().split(WHITESPACE_SPLIT_REGEX).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "TV" }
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
                showShimmerWhileLoading = false,
                maxSizePx = (sizeDp * 3).coerceIn(96, 256),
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
