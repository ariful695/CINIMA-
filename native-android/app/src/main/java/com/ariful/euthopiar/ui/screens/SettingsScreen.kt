package com.ariful.euthopiar.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.ariful.euthopiar.BuildConfig
import com.ariful.euthopiar.R
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.AvoUserProfile
import com.ariful.euthopiar.data.DefaultProviders
import com.ariful.euthopiar.data.DownloadedVideo
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.ProviderConfig
import com.ariful.euthopiar.data.ProviderHealthEntry
import com.ariful.euthopiar.data.ProviderKind
import com.ariful.euthopiar.data.RepoPluginDisplayItem
import com.ariful.euthopiar.data.ThemeStyle
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.ui.components.EuthopiarMotionTokens
import com.ariful.euthopiar.ui.components.LandscapeContinueCard
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.PosterMediaCard
import com.ariful.euthopiar.ui.components.gpuStaggeredEntrance
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.launch
import java.io.File
import java.text.DecimalFormat

private enum class EuthopiarSettingsRoute(val title: String) {
    HOME("Settings"),
    PLAYBACK("Playback"),
    APPEARANCE("Appearance"),
    CATALOG_REGIONS("Catalog regions"),
    INTEGRATIONS("Integrations"),
    TV_COMPANION("AVOPLAY TV"),
    PLUGINS("Plugins & Scrapers"),
    MY_LIST("My List"),
    HISTORY("Watch History"),
    STORAGE("Storage & cache"),
    UPDATES("Application Updates"),
    ABOUT("About Euthopiar"),
    CRASH_LOGS("Crash Logs"),
    HIDDEN_VAULT("Private Vault")
}

private enum class EuthopiarAppLanguage(val tag: String, val nativeName: String, val englishName: String) {
    SYSTEM("", "System default", "Follow device language"),
    ENGLISH("en", "English", "English"),
    HINDI("hi", "हिन्दी", "Hindi"),
    SPANISH("es", "Español", "Spanish"),
    PORTUGUESE("pt-BR", "Português (Brasil)", "Portuguese (Brazil)"),
    ARABIC("ar", "العربية", "Arabic (RTL)"),
    FRENCH("fr", "Français", "French"),
    INDONESIAN("id", "Bahasa Indonesia", "Indonesian"),
    TURKISH("tr", "Türkçe", "Turkish");

    companion object {
        fun fromTag(tag: String?): EuthopiarAppLanguage {
            val clean = tag?.trim().orEmpty()
            return entries.firstOrNull { it.tag.equals(clean, true) } ?: SYSTEM
        }
    }
}

private data class RegionPresetItem(
    val id: String,
    val group: String,
    val name: String,
    val subtitle: String,
    val shortCode: String
)

private val EUTHOPIAR_REGION_PRESETS = listOf(
    RegionPresetItem("global", "Worldwide", "Global (Default)", "Worldwide trending movies & series", "GL"),
    RegionPresetItem("india_all", "India", "Pan-India (All)", "Hindi, Telugu, Tamil, Malayalam, Kannada & Bengali", "IN"),
    RegionPresetItem("north_india_hi", "India", "North India (Hindi / Punjabi)", "Bollywood, Hindi & Punjabi cinema", "HI"),
    RegionPresetItem("south_india_all", "India", "South India (All)", "Telugu, Tamil, Malayalam & Kannada cinema", "SI"),
    RegionPresetItem("south_india_te", "India", "Telugu (Tollywood)", "Telugu blockbusters & web series", "TE"),
    RegionPresetItem("south_india_ta", "India", "Tamil (Kollywood)", "Tamil cinema & web series", "TA"),
    RegionPresetItem("south_india_ml", "India", "Malayalam (Mollywood)", "Critically acclaimed Malayalam cinema", "ML"),
    RegionPresetItem("south_india_kn", "India", "Kannada (Sandalwood)", "Kannada blockbusters & series", "KN"),
    RegionPresetItem("kr", "East & Southeast Asia", "South Korea", "K-Dramas & Korean cinema", "KR"),
    RegionPresetItem("jp", "East & Southeast Asia", "Japan", "Japanese cinema, anime & live-action", "JP"),
    RegionPresetItem("zh", "East & Southeast Asia", "Chinese Cinema", "Mandarin, Cantonese & Hong Kong films", "ZH"),
    RegionPresetItem("th", "East & Southeast Asia", "Thailand", "Thai cinema, horror & drama", "TH"),
    RegionPresetItem("id", "East & Southeast Asia", "Indonesia", "Indonesian action & horror hits", "ID"),
    RegionPresetItem("us", "Americas & Middle East", "United States", "Hollywood & US network releases", "US"),
    RegionPresetItem("es_latam", "Americas & Middle East", "Latin America (Spanish)", "Mexican & Colombian releases", "LA"),
    RegionPresetItem("br", "Americas & Middle East", "Brazil", "Brazilian cinema & originals", "BR"),
    RegionPresetItem("ar", "Americas & Middle East", "Arabic & Middle East", "Egyptian, Levantine & Gulf releases", "AR"),
    RegionPresetItem("gb", "Europe & Turkey", "United Kingdom", "British cinema & television", "UK"),
    RegionPresetItem("es", "Europe & Turkey", "Spain", "Spanish cinema & drama series", "ES"),
    RegionPresetItem("fr", "Europe & Turkey", "France", "French cinema & arthouse", "FR"),
    RegionPresetItem("de", "Europe & Turkey", "Germany", "German cinema & prestige TV", "DE"),
    RegionPresetItem("it", "Europe & Turkey", "Italy", "Italian cinema & crime drama", "IT"),
    RegionPresetItem("nordic", "Europe & Turkey", "Nordic (Scandinavia)", "Swedish, Norwegian, Danish & Finnish", "NO"),
    RegionPresetItem("tr", "Europe & Turkey", "Turkey", "Turkish cinema & drama series", "TR")
)

private data class CaptionPresetItem(
    val id: String,
    val label: String,
    val sizeSp: Int,
    val colorKey: String,
    val font: String,
    val bold: Boolean,
    val edge: String,
    val bgStyle: String,
    val bgOpacity: Int,
    val anim: String
)

private val EUTHOPIAR_CAPTION_PRESETS = listOf(
    CaptionPresetItem("default", "Cinema", 18, "WHITE", "SANS", true, "DROP_SHADOW", "NONE", 60, "FADE"),
    CaptionPresetItem("netflix", "Netflix", 20, "YELLOW", "CONDENSED", true, "CRISP_OUTLINE", "NONE", 60, "FADE"),
    CaptionPresetItem("apple_glass", "Frosted Glass", 18, "WHITE", "SANS", false, "DROP_SHADOW", "GLASS_PILL", 58, "SLIDE_UP"),
    CaptionPresetItem("anime_crisp", "Anime Crisp", 20, "WHITE", "SANS", true, "CRISP_OUTLINE", "NONE", 60, "FADE"),
    CaptionPresetItem("high_contrast", "High Contrast", 22, "YELLOW", "SANS", true, "CRISP_OUTLINE", "SOLID_BOX", 88, "NONE")
)

private val EUTHOPIAR_SUBTITLE_COLORS = listOf(
    Triple("WHITE", "White", Color(0xFFFFFFFF)),
    Triple("WARM_CREAM", "Warm Cream", Color(0xFFFFF4D6)),
    Triple("YELLOW", "Yellow", Color(0xFFFACC15)),
    Triple("CYAN", "Cyan", Color(0xFF38BDF8)),
    Triple("GREEN", "Green", Color(0xFF4ADE80)),
    Triple("ROSE", "Rose", Color(0xFFFFB8CE))
)

private data class SettingsIndexItem(
    val id: String,
    val title: String,
    val description: String,
    val route: EuthopiarSettingsRoute,
    val icon: ImageVector,
    val keywords: String
)

private val SETTINGS_SEARCH_INDEX = listOf(
    SettingsIndexItem("quality", "Default Stream Quality", "Auto, 4K, 1080p, 720p or 480p", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.Speed, "resolution hd fhd video"),
    SettingsIndexItem("buffer", "Video Buffer Size", "25–100 MB ExoPlayer memory buffer", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.Speed, "prebuffer cache lag"),
    SettingsIndexItem("hw", "Hardware Video Acceleration", "GPU surface decoding for 4K & HEVC", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.Memory, "mediacodec decoder"),
    SettingsIndexItem("decoder", "Video Decoder Mode", "Auto, Hardware or Software decoder selection", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.Memory, "ffmpeg codec sw hw"),
    SettingsIndexItem("aspect", "Default Aspect Ratio", "Fit, Fill, Zoom, 16:9 or 4:3 player framing", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.AspectRatio, "stretch crop screen ratio"),
    SettingsIndexItem("failover", "Smart Stream Failover", "Auto-switch to backup servers", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.Refresh, "fallback error"),
    SettingsIndexItem("passthrough", "Audio Passthrough", "Direct Dolby & DTS output", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.Tune, "sound surround"),
    SettingsIndexItem("seek", "Seek Interval", "Double-tap forward & rewind step", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.PlayArrow, "skip jump seconds"),
    SettingsIndexItem("autoplay", "Auto-Play Next Episode", "Continue next chapter automatically", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.PlayArrow, "countdown binge"),
    SettingsIndexItem("skipintro", "Auto-Skip Intro & Outro", "Skip opening sequence and credits", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.PlayArrow, "opening theme"),
    SettingsIndexItem("captions", "Subtitles & Captions Studio", "Presets, font, color, edge, outline, glass pill, offset % & align", EuthopiarSettingsRoute.PLAYBACK, Icons.Outlined.Subtitles, "cc lyrics style"),
    SettingsIndexItem("lang", "App Language", "9 languages including Hindi, Arabic RTL & Spanish", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Language, "locale translate"),
    SettingsIndexItem("regions", "Catalog Regions", "Select up to 4 regional cinema catalogs", EuthopiarSettingsRoute.CATALOG_REGIONS, Icons.Outlined.Public, "india hollywood korea anime"),
    SettingsIndexItem("surface", "Glass & Surface Style", "Liquid Glass, AMOLED Glass, Frosted Glass, Deep Obsidian", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Palette, "glass surface dark theme"),
    SettingsIndexItem("scale", "Card Scale Size", "Large, Balanced or Compact posters", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Tune, "poster grid"),
    SettingsIndexItem("headerstyle", "Section Header Style", "Accent bar, Eyebrow or Rule line", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Tune, "typography title"),
    SettingsIndexItem("top10", "Top 10 Row Style", "Poster-tinted or Cinema outline", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Tune, "numerals rank"),
    SettingsIndexItem("glass", "Glass Material & Blur", "Liquid Glass or Frosted Glass blur", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Tune, "acrylic transparency"),
    SettingsIndexItem("navbar", "Navigation Bar Style", "Floating glass pill or edge-to-edge bar", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Tune, "bottom bar dock nav"),
    SettingsIndexItem("longpress", "Long-Press Sheet Style", "Glass menu or Trailer card", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Tune, "preview context"),
    SettingsIndexItem("extracontent", "Extended Catalog Content", "Show bonus international & niche shelves", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.AutoAwesome, "extra catalog discover"),
    SettingsIndexItem("motion", "Reduce Motion & AMOLED", "Disable tap scaling & pure #000000 black", EuthopiarSettingsRoute.APPEARANCE, Icons.Outlined.Palette, "oled animation battery"),
    SettingsIndexItem("server", "Stream Aggregator Server", "Configure backend URL and test latency", EuthopiarSettingsRoute.INTEGRATIONS, Icons.Outlined.CloudDone, "api backend host"),
    SettingsIndexItem("doh", "DNS-over-HTTPS Provider", "Cloudflare, Google, Quad9, AdGuard or Off", EuthopiarSettingsRoute.INTEGRATIONS, Icons.Outlined.Dns, "dns privacy isp bypass"),
    SettingsIndexItem("audiolang", "Preferred Audio Languages", "Priority track languages (Hindi, Bengali, English)", EuthopiarSettingsRoute.INTEGRATIONS, Icons.Outlined.Translate, "dub audio"),
    SettingsIndexItem("debrid", "Debrid Cloud Services", "Real-Debrid, AllDebrid & TorBox API keys", EuthopiarSettingsRoute.INTEGRATIONS, Icons.Outlined.Key, "cache debrid key"),
    SettingsIndexItem("cloudsync", "Cloud & Backup Sync Scopes", "Choose settings, watchlist, playback, playlists & addons", EuthopiarSettingsRoute.INTEGRATIONS, Icons.Outlined.CloudSync, "supabase sync backup"),
    SettingsIndexItem("simkl", "Simkl Watchlist & History", "Live scrobbling & Plan to Watch sync", EuthopiarSettingsRoute.INTEGRATIONS, Icons.Outlined.Cable, "anime sync"),
    SettingsIndexItem("trakt", "Trakt.tv Tracking", "Scrobbling, watchlist, resume & lists sync", EuthopiarSettingsRoute.INTEGRATIONS, Icons.Outlined.Cable, "history sync"),
    SettingsIndexItem("tvcompanion", "AVOPLAY TV Companion", "Pair & control playback on Android TV", EuthopiarSettingsRoute.TV_COMPANION, Icons.Outlined.Tv, "remote cast tv"),
    SettingsIndexItem("plugins", "Plugins & Scrapers", "Repositories, Stremio/Nuvio & health", EuthopiarSettingsRoute.PLUGINS, Icons.Outlined.Extension, "addons sources"),
    SettingsIndexItem("cache", "Clear Cache & Breakdown", "Artwork, player & HTTP cache files", EuthopiarSettingsRoute.STORAGE, Icons.Outlined.CleaningServices, "storage space free"),
    SettingsIndexItem("maxcache", "Maximum Cache Limit", "Cap automatic disk cache between 250 MB and 2 GB", EuthopiarSettingsRoute.STORAGE, Icons.Outlined.Storage, "quota limit size"),
    SettingsIndexItem("retention", "Automatic Cache Cleanup", "Prune stale video & poster cache files automatically", EuthopiarSettingsRoute.STORAGE, Icons.Outlined.Storage, "days auto delete"),
    SettingsIndexItem("downloads", "Downloads & Wi-Fi Only", "Download quality, folder & offline video list", EuthopiarSettingsRoute.STORAGE, Icons.Outlined.Download, "offline save"),
    SettingsIndexItem("downloaddir", "Download Directory", "Choose custom folder for offline video downloads", EuthopiarSettingsRoute.STORAGE, Icons.Outlined.FolderOpen, "path sdcard location"),
    SettingsIndexItem("backup", "Export & Import Configuration", "Backup settings, profiles & providers to JSON", EuthopiarSettingsRoute.STORAGE, Icons.Outlined.SettingsBackupRestore, "restore json"),
    SettingsIndexItem("updates", "Application Updates", "Check releases, auto-check & pre-release channel", EuthopiarSettingsRoute.UPDATES, Icons.Outlined.SystemUpdateAlt, "version apk updates"),
    SettingsIndexItem("walkthrough", "Replay Setup Walkthrough", "Reset the interactive onboarding walkthrough", EuthopiarSettingsRoute.UPDATES, Icons.Outlined.Replay, "onboarding guide tutorial"),
    SettingsIndexItem("about", "About AVOPLAY", "Build info, licenses & privacy architecture", EuthopiarSettingsRoute.ABOUT, Icons.Outlined.Info, "stack open source"),
    SettingsIndexItem("crashlogs", "Crash Logs", "View, copy & clear recent app crash stack traces", EuthopiarSettingsRoute.CRASH_LOGS, Icons.Outlined.BugReport, "debug error stack trace log")
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    repository: AvoRepository,
    listState: LazyListState,
    currentThemeStyle: ThemeStyle,
    onSelectThemeStyle: (ThemeStyle) -> Unit,
    serverUrl: String,
    onSaveServerUrl: (String) -> Unit,
    preferredQuality: String,
    onSelectQuality: (String) -> Unit,
    bufferMb: Int,
    onSelectBufferMb: (Int) -> Unit,
    disabledProviderIds: Set<String>,
    onToggleProvider: (String, Boolean) -> Unit,
    customProviders: List<ProviderConfig> = emptyList(),
    onEnableAllProviders: () -> Unit = {},
    onAddCustomProvider: (String, String, ProviderKind) -> Unit = { _, _, _ -> },
    onRemoveCustomProvider: (String) -> Unit = {},
    watchlist: List<MediaItem>,
    continueWatching: List<WatchProgressItem>,
    downloadedVideos: List<DownloadedVideo> = emptyList(),
    onPlayDownloadedVideo: (DownloadedVideo) -> Unit = {},
    onRemoveDownloadedVideo: (DownloadedVideo) -> Unit = {},
    onOpenDetails: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem) -> Unit,
    onToggleWatchlist: (MediaItem) -> Unit,
    onResumeProgress: (WatchProgressItem) -> Unit,
    onRemoveProgress: (String) -> Unit,
    onClearHistory: () -> Unit,
    isCheckingUpdate: Boolean = false,
    onCheckForUpdate: () -> Unit = {},
    onPauseBackgroundMusic: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val accent = LocalAccentColor.current
    val prefs = remember(context) { AppPreferences(context) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current

    var route by remember { mutableStateOf(EuthopiarSettingsRoute.HOME) }
    var searchQuery by remember { mutableStateOf("") }
    var isVaultUnlocked by remember { mutableStateOf(false) }
    var showVaultPasswordDialog by remember { mutableStateOf(false) }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastVersionTapAtMs by remember { mutableLongStateOf(0L) }

    fun openHiddenVaultPromptOrRoute() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (isVaultUnlocked) {
            route = EuthopiarSettingsRoute.HIDDEN_VAULT
        } else {
            showVaultPasswordDialog = true
        }
    }

    fun handleSecretVersionTap() {
        val now = System.currentTimeMillis()
        val nextCount = if (now - lastVersionTapAtMs <= 2_500L) versionTapCount + 1 else 1
        lastVersionTapAtMs = now
        if (nextCount >= 5) {
            versionTapCount = 0
            openHiddenVaultPromptOrRoute()
        } else {
            versionTapCount = nextCount
        }
    }

    // Profiles state
    var profiles by remember { mutableStateOf(prefs.getProfiles()) }
    var activeProfileId by remember { mutableStateOf(prefs.getActiveProfileId()) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.first()

    // Appearance settings state
    var trueBlack by remember { mutableStateOf(prefs.getSettingBoolean("true_black", true)) }
    var reduceMotion by remember { mutableStateOf(prefs.getSettingBoolean("reduce_motion", false)) }
    var uiBlurEnabled by remember { mutableStateOf(prefs.getSettingBoolean("ui_blur_enabled", true)) }
    var cardScaleMode by remember { mutableStateOf(prefs.getSettingString("card_scale_mode", "flagship")) }
    var sectionLabelStyle by remember { mutableStateOf(prefs.getSettingString("section_label_style", "accent_bar")) }
    var top10Style by remember { mutableStateOf(prefs.getSettingString("top10_style", "poster_tinted")) }
    var glassStyle by remember { mutableStateOf(prefs.getSettingString("glass_style", "liquid")) }
    var navbarStyle by remember { mutableStateOf(prefs.getSettingString("navbar_style", "floating")) }
    var longPressStyle by remember { mutableStateOf(prefs.getSettingString("long_press_style", "glass_menu")) }
    var extraContentEnabled by remember { mutableStateOf(prefs.getSettingBoolean("extra_content_enabled", false)) }
    var appLanguageTag by remember { mutableStateOf(prefs.getSettingString("app_language_tag", "")) }
    var catalogRegionsCsv by remember { mutableStateOf(prefs.getSettingString("catalog_regions", "global")) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showResetAppearanceDialog by remember { mutableStateOf(false) }

    // Playback settings state
    var hardwareAccel by remember { mutableStateOf(prefs.getSettingBoolean("hardware_accel", true)) }
    var playerDecoderMode by remember { mutableStateOf(prefs.getSettingString("player_decoder_mode", if (hardwareAccel) "AUTO" else "SOFTWARE")) }
    var playerAspectRatio by remember { mutableStateOf(prefs.getSettingString("player_aspect_ratio", "FIT")) }
    var smartFailover by remember { mutableStateOf(prefs.getSettingBoolean("smart_failover", true)) }
    var audioPassthrough by remember { mutableStateOf(prefs.getSettingBoolean("audio_passthrough", false)) }
    var startupPrebufferSeconds by remember { mutableIntStateOf(prefs.getStartupPrebufferSeconds()) }
    var playerLoadingAnimation by remember { mutableStateOf(prefs.getPlayerLoadingAnimationEnabled()) }
    var seekSeconds by remember { mutableIntStateOf(prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60)) }
    var autoPlayNext by remember { mutableStateOf(prefs.getSettingBoolean("auto_play_next", true)) }
    var autoDownloadNextEp by remember { mutableStateOf(prefs.getSettingBoolean("auto_download_next_ep", true)) }
    var autoDeleteWatchedDownloads by remember { mutableStateOf(prefs.getSettingBoolean("auto_delete_watched_downloads", true)) }
    var showServerHealthPanel by remember { mutableStateOf(false) }
    var serverHealthRows by remember { mutableStateOf(com.ariful.euthopiar.engine.StreamAcceleratorEngine.getTrackedHostHealthList()) }
    var nextEpisodeCountdown by remember { mutableIntStateOf(prefs.getSettingInt("next_episode_countdown", 8).coerceIn(3, 15)) }
    var autoSkipIntro by remember { mutableStateOf(prefs.getSettingBoolean("auto_skip_intro", false)) }
    var introDurationSec by remember { mutableIntStateOf(prefs.getSettingInt("intro_duration_sec", 85).coerceIn(15, 240)) }
    var outroDurationSec by remember { mutableIntStateOf(prefs.getSettingInt("outro_duration_sec", 30).coerceIn(10, 120)) }

    // Caption Studio state
    var subtitleSize by remember { mutableIntStateOf(prefs.getSettingInt("subtitle_size", 18).coerceIn(12, 32)) }
    var subtitleColor by remember { mutableStateOf(prefs.getSettingString("subtitle_color", "WHITE")) }
    var subtitleFont by remember { mutableStateOf(prefs.getSettingString("subtitle_font", "SANS")) }
    var subtitleBold by remember { mutableStateOf(prefs.getSettingBoolean("subtitle_bold", true)) }
    var subtitleOutline by remember { mutableStateOf(prefs.getSettingBoolean("subtitle_outline", true)) }
    var subtitleEdge by remember { mutableStateOf(prefs.getSettingString("subtitle_edge", "DROP_SHADOW")) }
    var subtitleBgEnabled by remember { mutableStateOf(prefs.getSettingBoolean("subtitle_background_enabled", false)) }
    var subtitleBgStyle by remember { mutableStateOf(prefs.getSettingString("subtitle_bg_style", "NONE")) }
    var subtitleBgOpacity by remember { mutableIntStateOf(prefs.getSettingInt("subtitle_bg_opacity", 60).coerceIn(15, 95)) }
    var subtitleAnim by remember { mutableStateOf(prefs.getSettingString("subtitle_animation", "FADE")) }
    var subtitleVPos by remember { mutableStateOf(prefs.getSettingString("subtitle_v_pos", "BOTTOM")) }
    var subtitleVOffsetPct by remember { mutableIntStateOf(prefs.getSettingInt("subtitle_vertical_offset_pct", 6).coerceIn(0, 25)) }
    var subtitleHAlign by remember { mutableStateOf(prefs.getSettingString("subtitle_h_align", "CENTER")) }
    var externalSubtitles by remember { mutableStateOf(prefs.getSettingBoolean("external_subtitles", true)) }
    var showResetPlaybackDialog by remember { mutableStateOf(false) }

    // Integrations state
    var serverInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var healthStatus by remember { mutableStateOf<String?>(null) }
    var dohProvider by remember { mutableStateOf(prefs.getSettingString("doh_provider", "CLOUDFLARE")) }
    var prefAudioLangs by remember { mutableStateOf(prefs.getPreferredAudioLanguages()) }
    var debridEnabled by remember { mutableStateOf(prefs.getSettingBoolean("debrid_enabled", false)) }
    var debridProvider by remember { mutableStateOf(prefs.getSettingString("debrid_provider", "Real-Debrid")) }
    var realDebridKey by remember { mutableStateOf(prefs.getSettingString("debrid_rd_key", "")) }
    var allDebridKey by remember { mutableStateOf(prefs.getSettingString("debrid_ad_key", "")) }
    var torBoxKey by remember { mutableStateOf(prefs.getSettingString("debrid_tb_key", "")) }
    var cloudSyncEnabled by remember { mutableStateOf(prefs.getSettingBoolean("cloud_sync_enabled", false)) }
    var syncSettings by remember { mutableStateOf(prefs.getSettingBoolean("cloud_sync_settings", true)) }
    var syncWatchlist by remember { mutableStateOf(prefs.getSettingBoolean("cloud_sync_watchlist", true)) }
    var syncPlayback by remember { mutableStateOf(prefs.getSettingBoolean("cloud_sync_playback", true)) }
    var syncPlaylists by remember { mutableStateOf(prefs.getSettingBoolean("cloud_sync_playlists", true)) }
    var syncAddons by remember { mutableStateOf(prefs.getSettingBoolean("cloud_sync_addons", true)) }
    var simklScrobble by remember { mutableStateOf(prefs.getSettingBoolean("simkl_scrobble", true)) }
    var simklPlanToWatch by remember { mutableStateOf(prefs.getSettingBoolean("simkl_plan_to_watch", true)) }
    var simklHistory by remember { mutableStateOf(prefs.getSettingBoolean("simkl_history", true)) }
    var traktScrobble by remember { mutableStateOf(prefs.getSettingBoolean("trakt_scrobble", true)) }
    var traktWatchlist by remember { mutableStateOf(prefs.getSettingBoolean("trakt_watchlist", true)) }
    var traktResume by remember { mutableStateOf(prefs.getSettingBoolean("trakt_resume", true)) }
    var traktHistory by remember { mutableStateOf(prefs.getSettingBoolean("trakt_history", true)) }
    var traktLists by remember { mutableStateOf(prefs.getSettingBoolean("trakt_lists", false)) }

    // Storage & Backup state
    var autoCacheCleanup by remember { mutableStateOf(prefs.getSettingBoolean("auto_cache_cleanup", true)) }
    var maxCacheLimitMb by remember { mutableIntStateOf(prefs.getSettingInt("max_cache_limit_mb", 1024).coerceIn(250, 4096)) }
    var cacheRetentionDays by remember { mutableIntStateOf(prefs.getSettingInt("cache_retention_days", 7)) }
    var ramCacheLimitMb by remember { mutableIntStateOf(prefs.getSettingInt("ram_cache_limit_mb", 0)) }
    var wifiOnlyDownloads by remember { mutableStateOf(prefs.getSettingBoolean("wifi_only_downloads", true)) }
    var customDownloadDir by remember { mutableStateOf(prefs.getSettingString("custom_download_dir", "")) }
    var downloadQuality by remember { mutableStateOf(prefs.getDownloadQuality()) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var backupDialogTitle by remember { mutableStateOf<String?>(null) }
    var backupDialogSummary by remember { mutableStateOf<AppPreferences.ConfigBackupSummary?>(null) }
    var backupDialogError by remember { mutableStateOf<String?>(null) }

    // Updates & About state
    var autoUpdateCheck by remember { mutableStateOf(prefs.getSettingBoolean("auto_update_check", true)) }
    var preReleaseUpdates by remember { mutableStateOf(prefs.getSettingBoolean("prerelease_updates", false)) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }

    // Providers state
    var customNameInput by remember { mutableStateOf("") }
    var customUrlInput by remember { mutableStateOf("") }
    var customKind by remember { mutableStateOf(ProviderKind.STREMIO) }
    var providerSearch by remember { mutableStateOf("") }
    var providerFilter by remember { mutableStateOf("All") }
    var hideDeadProviders by remember { mutableStateOf(prefs.getSettingBoolean("hide_dead_providers", true)) }
    var cachedOfflineIds by remember {
        mutableStateOf(
            prefs.getSettingString("cached_offline_provider_ids", "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        )
    }
    val allProviders = remember(customProviders) {
        DefaultProviders.NUVIO_REPOS + DefaultProviders.STREMIO_ADDONS + customProviders.filterNot { it.kind == ProviderKind.CLOUDSTREAM }
    }
    val totalScrapersCount = remember(allProviders) {
        allProviders.sumOf { maxOf(1, it.pluginCount) }
    }
    val activeScrapersCount = remember(allProviders, disabledProviderIds) {
        allProviders.filterNot { disabledProviderIds.contains(it.id) }.sumOf { maxOf(1, it.pluginCount) }
    }
    val providerHealth = remember { mutableStateMapOf<String, ProviderHealthEntry>() }
    var isCheckingProviders by remember { mutableStateOf(false) }
    var scraperHealthTick by remember { mutableIntStateOf(0) }
    val expandedRepoIds = remember { mutableStateMapOf<String, Boolean>() }
    val loadingRepoIds = remember { mutableStateMapOf<String, Boolean>() }
    val repoPluginsMap = remember { mutableStateMapOf<String, List<RepoPluginDisplayItem>>() }
    val toggleExpandRepo: (ProviderConfig) -> Unit = { provider ->
        val next = !(expandedRepoIds[provider.id] ?: false)
        expandedRepoIds[provider.id] = next
        if (next && repoPluginsMap[provider.id].isNullOrEmpty() && loadingRepoIds[provider.id] != true) {
            loadingRepoIds[provider.id] = true
            scope.launch {
                val items = runCatching { repository.fetchRepoPluginsForDisplay(provider) }.getOrDefault(emptyList())
                repoPluginsMap[provider.id] = items
                loadingRepoIds[provider.id] = false
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = prefs.exportConfigJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Configuration exported successfully", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                backupDialogTitle = "Export failed"
                backupDialogError = err.localizedMessage ?: "Unable to write backup file."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("File is empty or unreadable.")
                prefs.importConfigJson(text)
            }.onSuccess { summary ->
                profiles = prefs.getProfiles()
                activeProfileId = prefs.getActiveProfileId()
                trueBlack = prefs.getSettingBoolean("true_black", true)
                reduceMotion = prefs.getSettingBoolean("reduce_motion", false)
                uiBlurEnabled = prefs.getSettingBoolean("ui_blur_enabled", true)
                cardScaleMode = prefs.getSettingString("card_scale_mode", "flagship")
                sectionLabelStyle = prefs.getSettingString("section_label_style", "accent_bar")
                top10Style = prefs.getSettingString("top10_style", "poster_tinted")
                glassStyle = prefs.getSettingString("glass_style", "liquid")
                navbarStyle = prefs.getSettingString("navbar_style", "floating")
                longPressStyle = prefs.getSettingString("long_press_style", "glass_menu")
                extraContentEnabled = prefs.getSettingBoolean("extra_content_enabled", false)
                appLanguageTag = prefs.getSettingString("app_language_tag", "")
                catalogRegionsCsv = prefs.getSettingString("catalog_regions", "global")
                hardwareAccel = prefs.getSettingBoolean("hardware_accel", true)
                playerDecoderMode = prefs.getSettingString("player_decoder_mode", if (hardwareAccel) "AUTO" else "SOFTWARE")
                playerAspectRatio = prefs.getSettingString("player_aspect_ratio", "FIT")
                smartFailover = prefs.getSettingBoolean("smart_failover", true)
                audioPassthrough = prefs.getSettingBoolean("audio_passthrough", false)
                autoPlayNext = prefs.getSettingBoolean("auto_play_next", true)
                autoDownloadNextEp = prefs.getSettingBoolean("auto_download_next_ep", true)
                autoDeleteWatchedDownloads = prefs.getSettingBoolean("auto_delete_watched_downloads", true)
                serverHealthRows = com.ariful.euthopiar.engine.StreamAcceleratorEngine.getTrackedHostHealthList()
                autoSkipIntro = prefs.getSettingBoolean("auto_skip_intro", false)
                seekSeconds = prefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60)
                subtitleSize = prefs.getSettingInt("subtitle_size", 18).coerceIn(12, 32)
                subtitleColor = prefs.getSettingString("subtitle_color", "WHITE")
                subtitleFont = prefs.getSettingString("subtitle_font", "SANS")
                subtitleBold = prefs.getSettingBoolean("subtitle_bold", true)
                subtitleOutline = prefs.getSettingBoolean("subtitle_outline", true)
                subtitleEdge = prefs.getSettingString("subtitle_edge", "DROP_SHADOW")
                subtitleBgEnabled = prefs.getSettingBoolean("subtitle_background_enabled", false)
                subtitleBgStyle = prefs.getSettingString("subtitle_bg_style", "NONE")
                subtitleBgOpacity = prefs.getSettingInt("subtitle_bg_opacity", 60).coerceIn(15, 95)
                subtitleAnim = prefs.getSettingString("subtitle_animation", "FADE")
                subtitleVPos = prefs.getSettingString("subtitle_v_pos", "BOTTOM")
                subtitleVOffsetPct = prefs.getSettingInt("subtitle_vertical_offset_pct", 6).coerceIn(0, 25)
                subtitleHAlign = prefs.getSettingString("subtitle_h_align", "CENTER")
                dohProvider = prefs.getSettingString("doh_provider", "CLOUDFLARE")
                cloudSyncEnabled = prefs.getSettingBoolean("cloud_sync_enabled", false)
                syncSettings = prefs.getSettingBoolean("cloud_sync_settings", true)
                syncWatchlist = prefs.getSettingBoolean("cloud_sync_watchlist", true)
                syncPlayback = prefs.getSettingBoolean("cloud_sync_playback", true)
                syncPlaylists = prefs.getSettingBoolean("cloud_sync_playlists", true)
                syncAddons = prefs.getSettingBoolean("cloud_sync_addons", true)
                maxCacheLimitMb = prefs.getSettingInt("max_cache_limit_mb", 1024).coerceIn(250, 4096)
                customDownloadDir = prefs.getSettingString("custom_download_dir", "")
                downloadQuality = prefs.getDownloadQuality()
                backupDialogTitle = "Backup restored"
                backupDialogSummary = summary
                backupDialogError = null
            }.onFailure { err ->
                backupDialogTitle = "Restore failed"
                backupDialogSummary = null
                backupDialogError = err.localizedMessage ?: "Invalid JSON configuration file."
            }
        }
    }

    val downloadDirLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val saved = uri.toString()
            customDownloadDir = saved
            prefs.setSettingString("custom_download_dir", saved)
            Toast.makeText(context, "Download folder updated", Toast.LENGTH_SHORT).show()
        }
    }

    fun runProvidersHealthCheck() {
        if (isCheckingProviders) return
        scope.launch {
            isCheckingProviders = true
            allProviders.forEach { p ->
                providerHealth[p.id] = ProviderHealthEntry(key = p.id, status = "checking")
            }
            val res = repository.checkProvidersHealth(allProviders)
            res.forEach { (k, v) -> providerHealth[k] = v }
            allProviders.forEach { p ->
                if (providerHealth[p.id]?.status == "checking") {
                    providerHealth[p.id] = ProviderHealthEntry(key = p.id, status = "offline", detail = "No response")
                }
            }
            val newOfflineIds = providerHealth.entries
                .filter { it.value.status == "offline" }
                .map { it.key }
                .toSet()
            cachedOfflineIds = newOfflineIds
            prefs.setSettingString("cached_offline_provider_ids", newOfflineIds.joinToString(","))
            isCheckingProviders = false
        }
    }

    LaunchedEffect(route) {
        if (route == EuthopiarSettingsRoute.PLUGINS && providerHealth.isEmpty()) {
            runProvidersHealthCheck()
        }
    }

    BackHandler(enabled = route != EuthopiarSettingsRoute.HOME) {
        route = if (route == EuthopiarSettingsRoute.CATALOG_REGIONS) {
            EuthopiarSettingsRoute.APPEARANCE
        } else {
            EuthopiarSettingsRoute.HOME
        }
    }

    val bgColor by animateColorAsState(
        targetValue = if (trueBlack) Color.Black else AvoColors.BgDark,
        animationSpec = tween(260, easing = EuthopiarMotionTokens.EaseOutQuint),
        label = "settingsBg"
    )
    val surfaceCardColor = if (trueBlack) Color(0xFF0A0A0D) else AvoColors.TileDark
    val controlBgColor = if (trueBlack) Color(0xFF131318) else Color(0xFF141824)
    val hairlineColor = Color.White.copy(alpha = 0.09f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        AnimatedContent(
            targetState = route,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val forward = targetState != EuthopiarSettingsRoute.HOME &&
                    !(initialState == EuthopiarSettingsRoute.CATALOG_REGIONS && targetState == EuthopiarSettingsRoute.APPEARANCE)
                (fadeIn(tween(220, easing = EuthopiarMotionTokens.EaseOutQuint)) +
                    slideInHorizontally(tween(260, easing = EuthopiarMotionTokens.EaseOutQuint)) {
                        if (forward) it / 8 else -it / 10
                    })
                    .togetherWith(
                        fadeOut(tween(150)) +
                            slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) {
                                if (forward) -it / 12 else it / 10
                            }
                    )
                    .using(SizeTransform(clip = false))
            },
            label = "avoSettingsRoute"
        ) { currentRoute ->
            when (currentRoute) {
                EuthopiarSettingsRoute.HOME -> {
                    val qTrim = searchQuery.trim().lowercase()
                    val filteredEntries = remember(qTrim) {
                        if (qTrim.isBlank()) emptyList()
                        else SETTINGS_SEARCH_INDEX.filter {
                            it.title.lowercase().contains(qTrim) ||
                                it.description.lowercase().contains(qTrim) ||
                                it.keywords.lowercase().contains(qTrim)
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                        contentPadding = PaddingValues(bottom = 120.dp)
                    ) {
                        item(key = "homeTitle") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 20.dp)
                                    .padding(top = 18.dp, bottom = 14.dp)
                                    .gpuStaggeredEntrance(0),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(surfaceCardColor)
                                        .border(1.dp, hairlineColor, CircleShape)
                                        .then(rememberSpringTapModifier(onClick = onBack, scaleDown = 0.92f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = "Profile & Settings",
                                    color = Color.White.copy(alpha = 0.96f),
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.7).sp,
                                    modifier = Modifier
                                        .combinedClickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {},
                                            onLongClick = { openHiddenVaultPromptOrRoute() }
                                        )
                                )
                            }
                        }

                        item(key = "homeSearch") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 18.dp)
                                    .gpuStaggeredEntrance(1)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(surfaceCardColor)
                                    .border(1.dp, hairlineColor, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.Search, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(19.dp))
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(accent),
                                    textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        if (searchQuery.isEmpty()) {
                                            Text("Search settings", color = Color.White.copy(alpha = 0.42f), fontSize = 14.5.sp)
                                        }
                                        inner()
                                    }
                                )
                                AnimatedVisibility(
                                    visible = searchQuery.isNotEmpty(),
                                    enter = fadeIn(tween(140)) + scaleIn(spring(0.65f, 480f)),
                                    exit = fadeOut(tween(100)) + scaleOut(tween(100))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .clickable { searchQuery = "" },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Outlined.Close, "Clear", tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }

                        if (qTrim.isNotEmpty()) {
                            val showSecretSearchEntry = qTrim == HIDDEN_VAULT_PASSCODE
                            if (showSecretSearchEntry) {
                                item(key = "srch-secret-vault") {
                                    EuthopiarSettingsRow(
                                        title = if (isVaultUnlocked) "Private Vault" else "Restricted Access",
                                        subtitle = if (isVaultUnlocked) "Open hidden audio collection" else "Passcode required to unlock",
                                        icon = Icons.Outlined.Lock,
                                        accent = accent,
                                        tileBg = controlBgColor,
                                        modifier = Modifier.gpuStaggeredEntrance(0),
                                        onClick = {
                                            searchQuery = ""
                                            openHiddenVaultPromptOrRoute()
                                        }
                                    )
                                    EuthopiarHairline(hairlineColor)
                                }
                            }
                            if (filteredEntries.isEmpty() && !showSecretSearchEntry) {
                                item(key = "homeSearchEmpty") {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("No settings found", color = Color.White.copy(alpha = 0.9f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Try searching for captions, cache, language, debrid or plugins.", color = Color.White.copy(alpha = 0.48f), fontSize = 12.5.sp, textAlign = TextAlign.Center)
                                    }
                                }
                            } else {
                                itemsIndexed(filteredEntries, key = { _, e -> "srch-${e.id}" }) { idx, entry ->
                                    EuthopiarSettingsRow(
                                        title = entry.title,
                                        subtitle = "${entry.route.title} · ${entry.description}",
                                        icon = entry.icon,
                                        accent = accent,
                                        tileBg = controlBgColor,
                                        modifier = Modifier.gpuStaggeredEntrance(idx, maxStagger = 8),
                                        onClick = {
                                            searchQuery = ""
                                            route = entry.route
                                        }
                                    )
                                    EuthopiarHairline(hairlineColor)
                                }
                            }
                        } else {
                            item(key = "accountCard") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .gpuStaggeredEntrance(2)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(surfaceCardColor)
                                        .border(1.dp, hairlineColor, RoundedCornerShape(18.dp))
                                        .then(rememberSpringTapModifier(onClick = { showProfileSheet = true }, scaleDown = 0.975f))
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.45f), controlBgColor)))
                                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = activeProfile.name.firstOrNull()?.uppercase() ?: "E",
                                            color = Color.White,
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(activeProfile.name, color = Color.White.copy(alpha = 0.96f), fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                                        Text("${profiles.size} local profile${if (profiles.size == 1) "" else "s"} · Tap to manage", color = Color.White.copy(alpha = 0.54f), fontSize = 12.sp)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(controlBgColor)
                                            .border(1.dp, hairlineColor, RoundedCornerShape(50))
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Switch", color = Color.White.copy(alpha = 0.88f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            item(key = "grpGeneral") {
                                EuthopiarSectionLabel("GENERAL")
                                EuthopiarSettingsRow(
                                    title = "Playback",
                                    subtitle = "Quality, auto-skip, buffer & caption studio",
                                    icon = Icons.Outlined.PlayArrow,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(3),
                                    onClick = { route = EuthopiarSettingsRoute.PLAYBACK }
                                )
                                EuthopiarHairline(hairlineColor)
                                EuthopiarSettingsRow(
                                    title = "Appearance",
                                    subtitle = "Language, regions, card scale, glass & AMOLED",
                                    icon = Icons.Outlined.Tune,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(4),
                                    onClick = { route = EuthopiarSettingsRoute.APPEARANCE }
                                )
                            }

                            item(key = "grpEcosystem") {
                                EuthopiarSectionLabel("ECOSYSTEM & PLUGINS")
                                EuthopiarSettingsRow(
                                    title = "Integrations",
                                    subtitle = "Stream server, audio languages, Debrid, Trakt & Simkl",
                                    icon = Icons.Outlined.Cable,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(5),
                                    onClick = { route = EuthopiarSettingsRoute.INTEGRATIONS }
                                )
                                EuthopiarHairline(hairlineColor)
                                EuthopiarSettingsRow(
                                    title = "Plugins & Scrapers",
                                    subtitle = "${allProviders.size - disabledProviderIds.size}/${allProviders.size} addons · $activeScrapersCount/$totalScrapersCount scrapers active",
                                    icon = Icons.Outlined.Extension,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(6),
                                    onClick = { route = EuthopiarSettingsRoute.PLUGINS }
                                )
                                EuthopiarHairline(hairlineColor)
                                EuthopiarSettingsRow(
                                    title = "My List",
                                    subtitle = "${watchlist.size} saved movies & series",
                                    icon = Icons.Outlined.BookmarkBorder,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(7),
                                    onClick = { route = EuthopiarSettingsRoute.MY_LIST }
                                )
                                EuthopiarHairline(hairlineColor)
                                EuthopiarSettingsRow(
                                    title = "AVOPLAY TV",
                                    subtitle = "TV companion & remote pairing",
                                    icon = Icons.Outlined.Tv,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(8),
                                    onClick = { route = EuthopiarSettingsRoute.TV_COMPANION }
                                )
                                EuthopiarHairline(hairlineColor)
                                EuthopiarSettingsRow(
                                    title = "Watch History",
                                    subtitle = "${continueWatching.size} resume points recorded",
                                    icon = Icons.Outlined.History,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(8),
                                    onClick = { route = EuthopiarSettingsRoute.HISTORY }
                                )
                            }

                            item(key = "grpAdvanced") {
                                EuthopiarSectionLabel("ADVANCED")
                                EuthopiarSettingsRow(
                                    title = "Storage & cache",
                                    subtitle = "Cache breakdown, cleanup, downloads & JSON backup",
                                    icon = Icons.Outlined.Storage,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(8),
                                    onClick = { route = EuthopiarSettingsRoute.STORAGE }
                                )
                                if (isVaultUnlocked) {
                                    EuthopiarHairline(hairlineColor)
                                    EuthopiarSettingsRow(
                                        title = "Private Vault",
                                        subtitle = "${HIDDEN_VAULT_TRACKS.size} offline songs unlocked",
                                        icon = Icons.Outlined.Lock,
                                        accent = accent,
                                        tileBg = controlBgColor,
                                        modifier = Modifier.gpuStaggeredEntrance(8),
                                        onClick = { route = EuthopiarSettingsRoute.HIDDEN_VAULT }
                                    )
                                }
                            }

                            item(key = "grpAbout") {
                                EuthopiarSectionLabel("ABOUT")
                                EuthopiarSettingsRow(
                                    title = "Application Updates",
                                    subtitle = "Check releases, auto-check & pre-release channel",
                                    icon = Icons.Outlined.SystemUpdateAlt,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(8),
                                    onClick = { route = EuthopiarSettingsRoute.UPDATES }
                                )
                                EuthopiarHairline(hairlineColor)
                                EuthopiarSettingsRow(
                                    title = "About AVOPLAY",
                                    subtitle = "Build stack, licenses & privacy",
                                    icon = Icons.Outlined.Info,
                                    accent = accent,
                                    tileBg = controlBgColor,
                                    modifier = Modifier.gpuStaggeredEntrance(8),
                                    onClick = { route = EuthopiarSettingsRoute.ABOUT }
                                )
                            }

                            item(key = "versionFooter") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 24.dp, bottom = 8.dp)
                                        .combinedClickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { handleSecretVersionTap() },
                                            onLongClick = { openHiddenVaultPromptOrRoute() }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "AVOPLAY v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                        color = Color.White.copy(alpha = 0.42f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                EuthopiarSettingsRoute.PLAYBACK -> {
                    val captionColorObj = EUTHOPIAR_SUBTITLE_COLORS.firstOrNull { it.first.equals(subtitleColor, true) }?.third ?: Color.White
                    val matchedPreset = EUTHOPIAR_CAPTION_PRESETS.firstOrNull {
                        it.sizeSp == subtitleSize &&
                            it.colorKey.equals(subtitleColor, true) &&
                            it.font.equals(subtitleFont, true) &&
                            it.bold == subtitleBold &&
                            it.edge.equals(subtitleEdge, true) &&
                            it.bgStyle.equals(subtitleBgStyle, true) &&
                            it.anim.equals(subtitleAnim, true)
                    }
                    EuthopiarSubPageScaffold(
                        title = "Playback",
                        onBack = { route = EuthopiarSettingsRoute.HOME },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        // Animated Live Buffer & Quality Banner
                        val bufferFraction by animateFloatAsState(
                            targetValue = (bufferMb / 100f).coerceIn(0.15f, 1f),
                            animationSpec = tween(360, easing = EuthopiarMotionTokens.EaseOutQuint),
                            label = "bufferFill"
                        )
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(0)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (preferredQuality == "Auto") "Auto (Adaptive)" else "$preferredQuality HD",
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${bufferMb} MB buffer · ${startupPrebufferSeconds}s startup prebuffer",
                                        color = Color.White.copy(alpha = 0.56f),
                                        fontSize = 12.sp
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (hardwareAccel) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, if (hardwareAccel) accent.copy(alpha = 0.5f) else hairlineColor, RoundedCornerShape(50))
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (hardwareAccel) "HW Accel ON" else "SW Fallback",
                                        color = if (hardwareAccel) accent else Color.White.copy(alpha = 0.72f),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.08f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(bufferFraction)
                                        .clip(RoundedCornerShape(50))
                                        .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.75f), accent)))
                                )
                            }
                        }

                        EuthopiarSectionLabel("STREAMING & QUALITY", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(1)) {
                            Text("Default stream quality", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Preferred video resolution when playback begins", color = Color.White.copy(alpha = 0.52f), fontSize = 11.5.sp)
                            EuthopiarChoiceGrid(
                                options = listOf("Auto", "4K", "1080p", "720p", "480p", "360p"),
                                selected = preferredQuality,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = onSelectQuality
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Video buffer size: $bufferMb MB", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("25 MB", "50 MB", "75 MB", "100 MB"),
                                selected = "$bufferMb MB",
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { onSelectBufferMb(it.substringBefore(" ").toIntOrNull() ?: 50) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarStepperRow("Startup prebuffer", "1s = instant direct start (250ms), higher waits longer", startupPrebufferSeconds, "s", 1, 15, 1, controlBgColor, hairlineColor) {
                                startupPrebufferSeconds = it; prefs.setStartupPrebufferSeconds(it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Animated loading overlay", "Pulsing loading indicator while buffering", playerLoadingAnimation, accent) {
                                playerLoadingAnimation = it; prefs.setPlayerLoadingAnimationEnabled(it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Hardware video acceleration", "Enables GPU surface decoding for 4K & HEVC", hardwareAccel, accent) {
                                hardwareAccel = it
                                prefs.setSettingBoolean("hardware_accel", it)
                                val nextMode = if (it) "AUTO" else "SOFTWARE"
                                playerDecoderMode = nextMode
                                prefs.setSettingString("player_decoder_mode", nextMode)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Video decoder mode", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("AUTO", "HARDWARE", "SOFTWARE"),
                                labels = mapOf("AUTO" to "Auto", "HARDWARE" to "Hardware", "SOFTWARE" to "Software"),
                                selected = playerDecoderMode,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = {
                                    playerDecoderMode = it
                                    prefs.setSettingString("player_decoder_mode", it)
                                    val hw = it != "SOFTWARE"
                                    hardwareAccel = hw
                                    prefs.setSettingBoolean("hardware_accel", hw)
                                }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Default aspect ratio", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("FIT", "FILL", "ZOOM", "16:9", "4:3"),
                                selected = playerAspectRatio,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { playerAspectRatio = it; prefs.setSettingString("player_aspect_ratio", it) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Smart stream failover", "Switch to backup streams on stalls or dead links", smartFailover, accent) {
                                smartFailover = it; prefs.setSettingBoolean("smart_failover", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            val blockedHostsCount = serverHealthRows.count { it.isBlocked }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        serverHealthRows = com.ariful.euthopiar.engine.StreamAcceleratorEngine.getTrackedHostHealthList()
                                        showServerHealthPanel = !showServerHealthPanel
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Blocked & slow servers", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (blockedHostsCount > 0) {
                                            "$blockedHostsCount blocked · ${serverHealthRows.size} tracked hosts"
                                        } else {
                                            "${serverHealthRows.size} tracked hosts · all healthy"
                                        },
                                        color = if (blockedHostsCount > 0) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.62f),
                                        fontSize = 11.5.sp
                                    )
                                }
                                Text(
                                    text = if (showServerHealthPanel) "Hide" else "Manage",
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            AnimatedVisibility(visible = showServerHealthPanel, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                                    if (serverHealthRows.isEmpty()) {
                                        Text(
                                            text = "No blocked or tracked servers yet. Play a few streams to build live health data.",
                                            color = Color.White.copy(alpha = 0.56f),
                                            fontSize = 11.5.sp
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Tap Unblock to retry a host right away", color = Color.White.copy(alpha = 0.56f), fontSize = 11.sp)
                                            Text(
                                                text = "Reset All",
                                                color = Color(0xFFFCA5A5),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0x2AEF4444))
                                                    .clickable {
                                                        com.ariful.euthopiar.engine.StreamAcceleratorEngine.clearAllHostHealth()
                                                        serverHealthRows = emptyList()
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        serverHealthRows.take(20).forEach { row ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (row.isBlocked) Color(0x22EF4444) else Color.White.copy(alpha = 0.05f))
                                                    .border(
                                                        1.dp,
                                                        if (row.isBlocked) Color(0x55EF4444) else Color.White.copy(alpha = 0.08f),
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        text = row.host,
                                                        color = Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val meta = buildString {
                                                        if (row.isBlocked) {
                                                            append(if (row.cooldownRemainingSec > 0L) "Blocked (${row.cooldownRemainingSec}s)" else "Persistently dead")
                                                        } else {
                                                            append("Healthy")
                                                        }
                                                        append(" · ${row.successes} ok / ${row.failures} fail")
                                                        if (row.ewmaLatencyMs > 0L) append(" · ${row.ewmaLatencyMs}ms")
                                                    }
                                                    Text(
                                                        text = meta,
                                                        color = if (row.isBlocked) Color(0xFFFECACA) else Color.White.copy(alpha = 0.58f),
                                                        fontSize = 10.5.sp
                                                    )
                                                }
                                                Text(
                                                    text = if (row.isBlocked) "Unblock" else "Clear",
                                                    color = accent,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color.White.copy(alpha = 0.08f))
                                                        .clickable {
                                                            com.ariful.euthopiar.engine.StreamAcceleratorEngine.resetHostHealth(row.host)
                                                            serverHealthRows = com.ariful.euthopiar.engine.StreamAcceleratorEngine.getTrackedHostHealthList()
                                                        }
                                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Audio passthrough", "Send Dolby & DTS audio directly to receivers", audioPassthrough, accent) {
                                audioPassthrough = it; prefs.setSettingBoolean("audio_passthrough", it)
                            }
                        }

                        EuthopiarSectionLabel("CONTROLS & AUTOMATIONS", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(2)) {
                            Text("Seek interval", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Double-tap forward / rewind jump", color = Color.White.copy(alpha = 0.52f), fontSize = 11.5.sp)
                            EuthopiarChoiceGrid(
                                options = listOf("5s", "10s", "15s", "30s"),
                                selected = "${seekSeconds}s",
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = {
                                    val v = it.removeSuffix("s").toIntOrNull() ?: 10
                                    seekSeconds = v; prefs.setSettingInt("seek_seconds", v)
                                }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Auto-play next episode", "Plays the subsequent chapter automatically", autoPlayNext, accent) {
                                autoPlayNext = it; prefs.setSettingBoolean("auto_play_next", it)
                            }
                            AnimatedVisibility(visible = autoPlayNext, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                EuthopiarStepperRow("Next episode countdown", "Seconds before starting next episode", nextEpisodeCountdown, "s", 3, 15, 1, controlBgColor, hairlineColor) {
                                    nextEpisodeCountdown = it; prefs.setSettingInt("next_episode_countdown", it)
                                }
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Auto-download next episode", "Silently saves the next episode while watching for instant offline play", autoDownloadNextEp, accent) {
                                autoDownloadNextEp = it; prefs.setSettingBoolean("auto_download_next_ep", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Auto-delete watched episodes", "Removes completed offline episodes after watching 92%+", autoDeleteWatchedDownloads, accent) {
                                autoDeleteWatchedDownloads = it; prefs.setSettingBoolean("auto_delete_watched_downloads", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Auto-skip intro", "Shows/skips opening sequence on supported episodes", autoSkipIntro, accent) {
                                autoSkipIntro = it; prefs.setSettingBoolean("auto_skip_intro", it)
                            }
                            AnimatedVisibility(visible = autoSkipIntro, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                Column {
                                    EuthopiarStepperRow("Intro duration", "Seconds skipped on opening theme", introDurationSec, "s", 15, 240, 5, controlBgColor, hairlineColor) {
                                        introDurationSec = it; prefs.setSettingInt("intro_duration_sec", it)
                                    }
                                    EuthopiarStepperRow("Outro duration", "Seconds skipped at end credits", outroDurationSec, "s", 10, 120, 5, controlBgColor, hairlineColor) {
                                        outroDurationSec = it; prefs.setSettingInt("outro_duration_sec", it)
                                    }
                                }
                            }
                        }

                        EuthopiarSectionLabel("SUBTITLES & CAPTIONS STUDIO", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(3)) {
                            // Live Caption Preview Window
                            val previewAlign = when (subtitleVPos) {
                                "TOP" -> when (subtitleHAlign) {
                                    "START" -> Alignment.TopStart
                                    "END" -> Alignment.TopEnd
                                    else -> Alignment.TopCenter
                                }
                                "LOWER_THIRD" -> when (subtitleHAlign) {
                                    "START" -> Alignment.CenterStart
                                    "END" -> Alignment.CenterEnd
                                    else -> Alignment.Center
                                }
                                else -> when (subtitleHAlign) {
                                    "START" -> Alignment.BottomStart
                                    "END" -> Alignment.BottomEnd
                                    else -> Alignment.BottomCenter
                                }
                            }
                            val previewBg = when (subtitleBgStyle) {
                                "SOFT_PILL" -> Color(0xFF0A0A0E).copy(alpha = subtitleBgOpacity / 100f)
                                "GLASS_PILL" -> Color(0xFF1F2330).copy(alpha = (subtitleBgOpacity / 100f).coerceAtMost(0.8f))
                                "SOLID_BOX" -> Color.Black.copy(alpha = (subtitleBgOpacity / 100f).coerceAtLeast(0.65f))
                                else -> Color.Transparent
                            }
                            val previewFont = when (subtitleFont) {
                                "SERIF" -> FontFamily.Serif
                                "MONO" -> FontFamily.Monospace
                                else -> FontFamily.SansSerif
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF161A28), Color(0xFF0B0D14), Color(0xFF1C1626))
                                        )
                                    )
                                    .border(1.dp, hairlineColor, RoundedCornerShape(14.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "LIVE PREVIEW",
                                    color = Color.White.copy(alpha = 0.32f),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(previewAlign)
                                        .clip(RoundedCornerShape(if (subtitleBgStyle == "SOLID_BOX") 4.dp else 10.dp))
                                        .background(previewBg)
                                        .then(
                                            if (subtitleBgStyle == "GLASS_PILL") {
                                                Modifier.border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                            } else Modifier
                                        )
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "We never leave anyone behind.",
                                        color = captionColorObj,
                                        fontSize = (subtitleSize * 0.78f).sp,
                                        fontFamily = previewFont,
                                        fontWeight = if (subtitleBold) FontWeight.Bold else FontWeight.Normal,
                                        textAlign = when (subtitleHAlign) {
                                            "START" -> TextAlign.Start
                                            "END" -> TextAlign.End
                                            else -> TextAlign.Center
                                        }
                                    )
                                }
                            }

                            Text("Quick presets", color = Color.White.copy(alpha = 0.6f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(EUTHOPIAR_CAPTION_PRESETS, key = { it.id }) { preset ->
                                    val active = matchedPreset?.id == preset.id
                                    val bg by animateColorAsState(if (active) accent else controlBgColor, tween(180), label = "cpBg")
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(bg)
                                            .border(1.dp, if (active) accent else hairlineColor, RoundedCornerShape(50))
                                            .then(
                                                rememberSpringTapModifier(onClick = {
                                                    subtitleSize = preset.sizeSp; prefs.setSettingInt("subtitle_size", preset.sizeSp)
                                                    subtitleColor = preset.colorKey; prefs.setSettingString("subtitle_color", preset.colorKey)
                                                    subtitleFont = preset.font; prefs.setSettingString("subtitle_font", preset.font)
                                                    subtitleBold = preset.bold; prefs.setSettingBoolean("subtitle_bold", preset.bold)
                                                    subtitleEdge = preset.edge; prefs.setSettingString("subtitle_edge", preset.edge)
                                                    subtitleBgStyle = preset.bgStyle; prefs.setSettingString("subtitle_bg_style", preset.bgStyle)
                                                    subtitleBgOpacity = preset.bgOpacity; prefs.setSettingInt("subtitle_bg_opacity", preset.bgOpacity)
                                                    subtitleAnim = preset.anim; prefs.setSettingString("subtitle_animation", preset.anim)
                                                }, scaleDown = 0.93f)
                                            )
                                            .padding(horizontal = 13.dp, vertical = 7.dp)
                                    ) {
                                        Text(preset.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            EuthopiarStepperRow("Caption font size", "Display scale for dialogue text", subtitleSize, "sp", 12, 32, 2, controlBgColor, hairlineColor) {
                                subtitleSize = it; prefs.setSettingInt("subtitle_size", it)
                            }
                            Text("Caption font", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("SANS", "SERIF", "CONDENSED", "MONO"),
                                labels = mapOf("SANS" to "Sans", "SERIF" to "Serif", "CONDENSED" to "Cond.", "MONO" to "Mono"),
                                selected = subtitleFont,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { subtitleFont = it; prefs.setSettingString("subtitle_font", it) }
                            )
                            EuthopiarSwitchRow("Bold caption text", "Makes dialogue thicker and easier to scan", subtitleBold, accent) {
                                subtitleBold = it; prefs.setSettingBoolean("subtitle_bold", it)
                            }
                            EuthopiarSwitchRow("Caption outline", "Render crisp dark edge stroke around characters", subtitleOutline, accent) {
                                subtitleOutline = it; prefs.setSettingBoolean("subtitle_outline", it)
                            }
                            Text("Caption color", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                EUTHOPIAR_SUBTITLE_COLORS.forEach { (key, _, colorVal) ->
                                    val selected = subtitleColor.equals(key, true)
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(colorVal)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) accent else Color.White.copy(alpha = 0.25f),
                                                shape = CircleShape
                                            )
                                            .then(
                                                rememberSpringTapModifier(onClick = {
                                                    subtitleColor = key; prefs.setSettingString("subtitle_color", key)
                                                }, scaleDown = 0.85f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Outlined.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            Text("Text edge & outline", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("NONE", "DROP_SHADOW", "CRISP_OUTLINE", "SOFT_GLOW"),
                                labels = mapOf("NONE" to "None", "DROP_SHADOW" to "Shadow", "CRISP_OUTLINE" to "Outline", "SOFT_GLOW" to "Glow"),
                                selected = subtitleEdge,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = {
                                    subtitleEdge = it; prefs.setSettingString("subtitle_edge", it)
                                    val on = it != "NONE"
                                    subtitleOutline = on; prefs.setSettingBoolean("subtitle_outline", on)
                                }
                            )
                            EuthopiarSwitchRow("Caption background box", "Show dark backdrop behind dialogue lines", subtitleBgEnabled, accent) {
                                subtitleBgEnabled = it
                                prefs.setSettingBoolean("subtitle_background_enabled", it)
                                if (it && subtitleBgStyle == "NONE") {
                                    subtitleBgStyle = "SOFT_PILL"
                                    prefs.setSettingString("subtitle_bg_style", "SOFT_PILL")
                                } else if (!it && subtitleBgStyle != "NONE") {
                                    subtitleBgStyle = "NONE"
                                    prefs.setSettingString("subtitle_bg_style", "NONE")
                                }
                            }
                            Text("Caption background", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("NONE", "SOFT_PILL", "GLASS_PILL", "SOLID_BOX"),
                                labels = mapOf("NONE" to "None", "SOFT_PILL" to "Pill", "GLASS_PILL" to "Glass", "SOLID_BOX" to "Box"),
                                selected = subtitleBgStyle,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = {
                                    subtitleBgStyle = it; prefs.setSettingString("subtitle_bg_style", it)
                                    val enabled = it != "NONE"
                                    subtitleBgEnabled = enabled; prefs.setSettingBoolean("subtitle_background_enabled", enabled)
                                }
                            )
                            AnimatedVisibility(visible = subtitleBgStyle != "NONE", enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                Column {
                                    Text("Backdrop opacity: $subtitleBgOpacity%", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                                    Slider(
                                        value = subtitleBgOpacity.toFloat(),
                                        onValueChange = {
                                            val v = it.toInt().coerceIn(15, 95)
                                            subtitleBgOpacity = v; prefs.setSettingInt("subtitle_bg_opacity", v)
                                        },
                                        valueRange = 15f..95f,
                                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = controlBgColor)
                                    )
                                }
                            }
                            Text("Caption animation", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("NONE", "FADE", "SLIDE_UP", "SCALE_POP"),
                                labels = mapOf("NONE" to "Off", "FADE" to "Fade", "SLIDE_UP" to "Slide", "SCALE_POP" to "Pop"),
                                selected = subtitleAnim,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { subtitleAnim = it; prefs.setSettingString("subtitle_animation", it) }
                            )
                            Text("Position & alignment", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("TOP", "LOWER_THIRD", "BOTTOM"),
                                labels = mapOf("TOP" to "Top", "LOWER_THIRD" to "Lower 3rd", "BOTTOM" to "Bottom"),
                                selected = subtitleVPos,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { subtitleVPos = it; prefs.setSettingString("subtitle_v_pos", it) }
                            )
                            EuthopiarChoiceGrid(
                                options = listOf("START", "CENTER", "END"),
                                labels = mapOf("START" to "Left", "CENTER" to "Center", "END" to "Right"),
                                selected = subtitleHAlign,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { subtitleHAlign = it; prefs.setSettingString("subtitle_h_align", it) }
                            )
                            Text("Vertical offset: $subtitleVOffsetPct%", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                            Slider(
                                value = subtitleVOffsetPct.toFloat(),
                                onValueChange = {
                                    val v = it.toInt().coerceIn(0, 25)
                                    subtitleVOffsetPct = v; prefs.setSettingInt("subtitle_vertical_offset_pct", v)
                                },
                                valueRange = 0f..25f,
                                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = controlBgColor)
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("External online subtitles", "Auto-lookup OpenSubtitles & SubDL matching tracks", externalSubtitles, accent) {
                                externalSubtitles = it; prefs.setSettingBoolean("external_subtitles", it)
                            }
                        }

                        EuthopiarResetPill("Reset playback defaults", hairlineColor, surfaceCardColor) {
                            showResetPlaybackDialog = true
                        }
                    }
                }

                EuthopiarSettingsRoute.APPEARANCE -> {
                    val activeLang = EuthopiarAppLanguage.fromTag(appLanguageTag)
                    val selectedRegions = catalogRegionsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { listOf("global") }
                    val regionSummary = selectedRegions.mapNotNull { id -> EUTHOPIAR_REGION_PRESETS.firstOrNull { it.id == id }?.name }.let { names ->
                        when (names.size) {
                            0 -> "Global (Default)"
                            1 -> names[0]
                            2 -> "${names[0]} · ${names[1]}"
                            else -> "${names[0]} + ${names.size - 1}"
                        }
                    }

                    EuthopiarSubPageScaffold(
                        title = "Appearance",
                        onBack = { route = EuthopiarSettingsRoute.HOME },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        EuthopiarSectionLabel("LANGUAGE & CATALOG", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(0)) {
                            EuthopiarValueNavRow("App Language", activeLang.nativeName, Icons.Outlined.Language, controlBgColor) {
                                showLanguageDialog = true
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarValueNavRow("Catalog regions", regionSummary, Icons.Outlined.Public, controlBgColor) {
                                route = EuthopiarSettingsRoute.CATALOG_REGIONS
                            }
                        }

                        // Live Preview Card (mirrors Euthopiar AppearanceSettingsPage preview)
                        val posterScale by animateFloatAsState(
                            targetValue = when (cardScaleMode) {
                                "compact" -> 0.80f
                                "balanced" -> 0.90f
                                else -> 1.0f
                            },
                            animationSpec = spring(0.75f, 380f),
                            label = "posterPreviewScale"
                        )
                        EuthopiarSectionLabel("LIVE PREVIEW", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(1)) {
                            AnimatedContent(targetState = sectionLabelStyle, label = "headerStylePreview") { hs ->
                                when (hs) {
                                    "eyebrow" -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("CURATED FOR YOU", color = accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                                        Text("Trending Movies", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    }
                                    "rule_line" -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Trending Movies", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                                        Box(modifier = Modifier.weight(1f).height(1.dp).background(Color.White.copy(alpha = 0.16f)))
                                    }
                                    else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(modifier = Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(50)).background(accent))
                                        Text("Trending Movies", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                                listOf("01", "02", "03").forEachIndexed { i, num ->
                                    Box(
                                        modifier = Modifier
                                            .width((62 * posterScale).dp)
                                            .height((88 * posterScale).dp)
                                            .clip(RoundedCornerShape(if (glassStyle == "liquid") 14.dp else 9.dp))
                                            .background(
                                                Brush.verticalGradient(
                                                    when (i) {
                                                        0 -> listOf(Color(0x66F59E0B), controlBgColor)
                                                        1 -> listOf(Color(0x5538BDF8), controlBgColor)
                                                        else -> listOf(Color(0x55A855F7), controlBgColor)
                                                    }
                                                )
                                            )
                                            .border(1.dp, hairlineColor, RoundedCornerShape(if (glassStyle == "liquid") 14.dp else 9.dp))
                                            .padding(7.dp)
                                    ) {
                                        Text(
                                            text = num,
                                            color = when (i) {
                                                0 -> Color(0xFFFCD34D)
                                                1 -> Color(0xFF7DD3FC)
                                                else -> Color(0xFFD8B4FE)
                                            },
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.align(Alignment.BottomStart)
                                        )
                                    }
                                }
                            }
                        }

                        EuthopiarSectionLabel("GLASS & SURFACE", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(2)) {
                            Text("Glass Surface Style", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            ThemeStyle.entries.forEach { style ->
                                val selected = currentThemeStyle == style
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(if (selected) Color.White.copy(alpha = 0.16f) else controlBgColor)
                                        .border(1.dp, if (selected) Color.White.copy(alpha = 0.56f) else hairlineColor, RoundedCornerShape(13.dp))
                                        .then(
                                            rememberSpringTapModifier(onClick = {
                                                onSelectThemeStyle(style)
                                                if (style == ThemeStyle.AMOLED) {
                                                    trueBlack = true; prefs.setSettingBoolean("true_black", true)
                                                }
                                            }, scaleDown = 0.97f)
                                        )
                                        .padding(11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(when (style) {
                                                ThemeStyle.OBSIDIAN -> Color(0xFF1E222B)
                                                ThemeStyle.AMOLED -> Color.Black
                                                ThemeStyle.GLASS -> Color(0xFF333B49)
                                                ThemeStyle.CINEMATIC -> Color(0xFF16181F)
                                            })
                                            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(style.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(style.description, color = Color.White.copy(alpha = 0.56f), fontSize = 11.sp, lineHeight = 14.sp)
                                    }
                                    if (selected) Icon(Icons.Outlined.CheckCircle, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        EuthopiarSectionLabel("CARDS, GLASS & INTERACTIONS", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(3)) {
                            Text("Card scale size", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("flagship", "balanced", "compact"),
                                labels = mapOf("flagship" to "Large", "balanced" to "Balanced", "compact" to "Compact"),
                                selected = cardScaleMode,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { cardScaleMode = it; prefs.setSettingString("card_scale_mode", it) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Section header style", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("accent_bar", "eyebrow", "rule_line"),
                                labels = mapOf("accent_bar" to "Accent bar", "eyebrow" to "Eyebrow", "rule_line" to "Rule line"),
                                selected = sectionLabelStyle,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { sectionLabelStyle = it; prefs.setSettingString("section_label_style", it) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Top 10 row style", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("poster_tinted", "cinema_outline"),
                                labels = mapOf("poster_tinted" to "Poster-tinted", "cinema_outline" to "Cinema outline"),
                                selected = top10Style,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { top10Style = it; prefs.setSettingString("top10_style", it) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Glass material", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("liquid", "frosted"),
                                labels = mapOf("liquid" to "Liquid Glass", "frosted" to "Frosted Glass"),
                                selected = glassStyle,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { glassStyle = it; prefs.setSettingString("glass_style", it) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Navigation bar style", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("floating", "docked"),
                                labels = mapOf("floating" to "Floating pill", "docked" to "Edge-to-edge"),
                                selected = navbarStyle,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { navbarStyle = it; prefs.setSettingString("navbar_style", it) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Long-press sheet style", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("glass_menu", "trailer_card"),
                                labels = mapOf("glass_menu" to "Glass menu", "trailer_card" to "Trailer card"),
                                selected = longPressStyle,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { longPressStyle = it; prefs.setSettingString("long_press_style", it) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Extended catalog content", "Show extra international & niche discovery shelves", extraContentEnabled, accent) {
                                extraContentEnabled = it; prefs.setSettingBoolean("extra_content_enabled", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Reduce motion", "Disables spring tap scaling and staggered animations", reduceMotion, accent) {
                                reduceMotion = it; prefs.setSettingBoolean("reduce_motion", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Glass backdrop blur", "Enables translucent blur layers on supported devices", uiBlurEnabled, accent) {
                                uiBlurEnabled = it; prefs.setSettingBoolean("ui_blur_enabled", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("AMOLED true black", "Pure #000000 surfaces to save battery on OLED displays", trueBlack, accent) {
                                trueBlack = it
                                prefs.setSettingBoolean("true_black", it)
                                onSelectThemeStyle(if (it) ThemeStyle.AMOLED else ThemeStyle.CINEMATIC)
                            }
                        }

                        EuthopiarResetPill("Reset appearance defaults", hairlineColor, surfaceCardColor) {
                            showResetAppearanceDialog = true
                        }
                    }
                }

                EuthopiarSettingsRoute.CATALOG_REGIONS -> {
                    var regionQuery by remember { mutableStateOf("") }
                    val selectedList = catalogRegionsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { listOf("global") }
                    val filteredRegions = remember(regionQuery) {
                        val q = regionQuery.trim().lowercase()
                        if (q.isEmpty()) EUTHOPIAR_REGION_PRESETS
                        else EUTHOPIAR_REGION_PRESETS.filter {
                            it.name.lowercase().contains(q) || it.subtitle.lowercase().contains(q) || it.group.lowercase().contains(q)
                        }
                    }
                    val groupedRegions = remember(filteredRegions) { filteredRegions.groupBy { it.group } }

                    EuthopiarSubPageScaffold(
                        title = "Catalog regions",
                        onBack = { route = EuthopiarSettingsRoute.APPEARANCE },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        Text(
                            text = "Select up to 4 regions (${selectedList.size}/4 active) to prioritize regional movies & series.",
                            color = Color.White.copy(alpha = 0.56f),
                            fontSize = 12.5.sp
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(surfaceCardColor)
                                .border(1.dp, hairlineColor, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Search, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
                            BasicTextField(
                                value = regionQuery,
                                onValueChange = { regionQuery = it },
                                singleLine = true,
                                cursorBrush = SolidColor(accent),
                                textStyle = TextStyle(color = Color.White, fontSize = 13.5.sp),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    if (regionQuery.isEmpty()) Text("Search regions (e.g. India, Japan, Korea)...", color = Color.White.copy(alpha = 0.4f), fontSize = 13.sp)
                                    inner()
                                }
                            )
                        }

                        groupedRegions.forEach { (groupTitle, itemsList) ->
                            EuthopiarSectionLabel(groupTitle.uppercase(), horizontalPadding = 2.dp)
                            EuthopiarGlassCard(surfaceCardColor, hairlineColor) {
                                itemsList.forEachIndexed { idx, preset ->
                                    val isSelected = preset.id in selectedList
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                rememberSpringTapModifier(onClick = {
                                                    val next = if (isSelected) {
                                                        if (selectedList.size <= 1) selectedList else selectedList.filterNot { it == preset.id }
                                                    } else if (selectedList.size >= 4) {
                                                        Toast.makeText(context, "Up to 4 regions can be selected", Toast.LENGTH_SHORT).show()
                                                        selectedList
                                                    } else {
                                                        selectedList + preset.id
                                                    }
                                                    catalogRegionsCsv = next.joinToString(",")
                                                    prefs.setSettingString("catalog_regions", catalogRegionsCsv)
                                                }, scaleDown = 0.975f)
                                            )
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (isSelected) accent.copy(alpha = 0.2f) else controlBgColor)
                                                .border(1.dp, if (isSelected) accent else hairlineColor, RoundedCornerShape(9.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(preset.shortCode, color = if (isSelected) accent else Color.White.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(preset.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Text(preset.subtitle, color = Color.White.copy(alpha = 0.5f), fontSize = 11.5.sp)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) accent else Color.Transparent)
                                                .border(1.5.dp, if (isSelected) accent else Color.White.copy(alpha = 0.25f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    if (idx < itemsList.lastIndex) EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                                }
                            }
                        }
                    }
                }

                EuthopiarSettingsRoute.INTEGRATIONS -> {
                    EuthopiarSubPageScaffold(
                        title = "Integrations",
                        onBack = { route = EuthopiarSettingsRoute.HOME },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        EuthopiarSectionLabel("STREAM AGGREGATOR SERVER", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(0)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.CloudDone, null, tint = AvoColors.Emerald, modifier = Modifier.size(19.dp))
                                Text("Backend API URL", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(controlBgColor)
                                    .border(1.dp, hairlineColor, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                BasicTextField(
                                    value = serverInput,
                                    onValueChange = { serverInput = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(accent),
                                    textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.20f))
                                        .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(12.dp))
                                        .then(rememberSpringTapModifier(onClick = {
                                            val normalized = serverInput.trim().trimEnd('/').let {
                                                if (it.isNotBlank() && !it.startsWith("http://", true) && !it.startsWith("https://", true)) "https://$it" else it
                                            }
                                            serverInput = normalized
                                            onSaveServerUrl(normalized)
                                            healthStatus = "Saved server URL"
                                        }, scaleDown = 0.94f))
                                        .padding(vertical = 11.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text("Save Server", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(controlBgColor)
                                        .border(1.dp, hairlineColor, RoundedCornerShape(12.dp))
                                        .then(rememberSpringTapModifier(onClick = {
                                            scope.launch {
                                                val normalized = serverInput.trim().trimEnd('/').let {
                                                    if (it.isNotBlank() && !it.startsWith("http://", true) && !it.startsWith("https://", true)) "https://$it" else it
                                                }
                                                serverInput = normalized
                                                healthStatus = "Testing..."
                                                val (ok, ms) = repository.testServerHealth(normalized)
                                                healthStatus = if (ok) "Online (${ms}ms)" else "Unreachable"
                                            }
                                        }, scaleDown = 0.94f))
                                        .padding(horizontal = 18.dp, vertical = 11.dp),
                                    contentAlignment = Alignment.Center
                                ) { Text("Test", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                            }
                            val statusText = healthStatus
                            if (!statusText.isNullOrBlank()) {
                                val statusColor = if (statusText.startsWith("Unreachable")) Color(0xFFFF5E6A) else AvoColors.Emerald
                                Text(statusText, color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }

                        EuthopiarSectionLabel("PREFERRED AUDIO LANGUAGES", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(1)) {
                            Text("ExoPlayer prioritizes selected audio tracks when multiple dubs are available (up to 5).", color = Color.White.copy(alpha = 0.54f), fontSize = 11.5.sp)
                            val audioOptions = listOf("hi" to "Hindi", "bn" to "Bengali", "en" to "English", "ja" to "Japanese", "ta" to "Tamil", "te" to "Telugu", "ko" to "Korean")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                audioOptions.forEach { (code, name) ->
                                    val active = code in prefAudioLangs
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (active) Color.White.copy(alpha = 0.22f) else controlBgColor)
                                            .border(1.dp, if (active) Color.White.copy(alpha = 0.58f) else hairlineColor, RoundedCornerShape(50))
                                            .then(
                                                rememberSpringTapModifier(onClick = {
                                                    val next = if (active) {
                                                        prefAudioLangs.filterNot { it == code }
                                                    } else {
                                                        (prefAudioLangs + code).distinct().take(5)
                                                    }
                                                    prefAudioLangs = next
                                                    prefs.setPreferredAudioLanguages(next)
                                                }, scaleDown = 0.92f)
                                            )
                                            .padding(horizontal = 13.dp, vertical = 7.dp)
                                    ) {
                                        Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        EuthopiarSectionLabel("DEBRID CLOUD SERVICES", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(2)) {
                            EuthopiarSwitchRow("Enable Debrid services", "Stream high-bitrate torrents directly from cloud caches", debridEnabled, accent) {
                                debridEnabled = it; prefs.setSettingBoolean("debrid_enabled", it)
                            }
                            AnimatedVisibility(visible = debridEnabled, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Active Debrid provider", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    EuthopiarChoiceGrid(
                                        options = listOf("Real-Debrid", "AllDebrid", "TorBox"),
                                        selected = debridProvider,
                                        accent = accent,
                                        controlBg = controlBgColor,
                                        hairline = hairlineColor,
                                        onSelect = { debridProvider = it; prefs.setSettingString("debrid_provider", it) }
                                    )
                                    EuthopiarApiKeyInput("Real-Debrid API key", realDebridKey, controlBgColor, hairlineColor, accent,
                                        onPaste = { clipboard.getText()?.text?.trim()?.let { realDebridKey = it; prefs.setSettingString("debrid_rd_key", it) } },
                                        onChange = { realDebridKey = it; prefs.setSettingString("debrid_rd_key", it) }
                                    )
                                    EuthopiarApiKeyInput("AllDebrid API key", allDebridKey, controlBgColor, hairlineColor, accent,
                                        onPaste = { clipboard.getText()?.text?.trim()?.let { allDebridKey = it; prefs.setSettingString("debrid_ad_key", it) } },
                                        onChange = { allDebridKey = it; prefs.setSettingString("debrid_ad_key", it) }
                                    )
                                    EuthopiarApiKeyInput("TorBox API key", torBoxKey, controlBgColor, hairlineColor, accent,
                                        onPaste = { clipboard.getText()?.text?.trim()?.let { torBoxKey = it; prefs.setSettingString("debrid_tb_key", it) } },
                                        onChange = { torBoxKey = it; prefs.setSettingString("debrid_tb_key", it) }
                                    )
                                    var debridTestResult by remember { mutableStateOf<String?>(null) }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(controlBgColor)
                                            .border(1.dp, hairlineColor, RoundedCornerShape(12.dp))
                                            .then(
                                                rememberSpringTapModifier(onClick = {
                                                    val key = when (debridProvider) {
                                                        "AllDebrid" -> allDebridKey.trim()
                                                        "TorBox" -> torBoxKey.trim()
                                                        else -> realDebridKey.trim()
                                                    }
                                                    if (key.isEmpty()) {
                                                        debridTestResult = "Enter an API key for $debridProvider first."
                                                    } else {
                                                        debridTestResult = "Verifying $debridProvider key..."
                                                        scope.launch {
                                                            val msg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                                runCatching {
                                                                    val req = when (debridProvider) {
                                                                        "AllDebrid" -> okhttp3.Request.Builder()
                                                                            .url("https://api.alldebrid.com/v4/user?agent=AVOPLAY&apikey=${Uri.encode(key)}")
                                                                            .get().build()
                                                                        "TorBox" -> okhttp3.Request.Builder()
                                                                            .url("https://api.torbox.app/v1/api/user/me")
                                                                            .header("Authorization", "Bearer $key")
                                                                            .get().build()
                                                                        else -> okhttp3.Request.Builder()
                                                                            .url("https://api.real-debrid.com/rest/1.0/user")
                                                                            .header("Authorization", "Bearer $key")
                                                                            .get().build()
                                                                    }
                                                                    com.ariful.euthopiar.player.PlayerPlaybackNetworking.probeHttpClient
                                                                        .newCall(req).execute().use { res ->
                                                                            if (!res.isSuccessful) {
                                                                                "Failed (HTTP ${res.code}): Check your $debridProvider key"
                                                                            } else {
                                                                                val body = org.json.JSONObject(res.body?.string().orEmpty())
                                                                                when (debridProvider) {
                                                                                    "AllDebrid" -> {
                                                                                        val user = body.optJSONObject("data")?.optJSONObject("user")
                                                                                        val name = user?.optString("username").orEmpty().ifBlank { "Account" }
                                                                                        val prem = user?.optBoolean("isPremium", false) == true
                                                                                        "Connected: $name (${if (prem) "Premium" else "Free"})"
                                                                                    }
                                                                                    "TorBox" -> {
                                                                                        val data = body.optJSONObject("data")
                                                                                        val email = data?.optString("email").orEmpty().ifBlank { "Verified" }
                                                                                        "Connected: $email"
                                                                                    }
                                                                                    else -> {
                                                                                        val name = body.optString("username").ifBlank { "Account" }
                                                                                        val type = body.optString("type").ifBlank { "verified" }
                                                                                        "Connected: $name ($type)"
                                                                                    }
                                                                                }
                                                                            }
                                                                        }
                                                                }.getOrElse { e ->
                                                                    "Error: ${e.localizedMessage ?: "Network failure"}"
                                                                }
                                                            }
                                                            debridTestResult = msg
                                                        }
                                                    }
                                                }, scaleDown = 0.96f)
                                            )
                                            .padding(vertical = 11.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Verify $debridProvider Key", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    val debridResultText = debridTestResult
                                    if (!debridResultText.isNullOrBlank()) {
                                        Text(
                                            debridResultText,
                                            color = if (debridResultText.startsWith("Connected")) AvoColors.Emerald else Color(0xFFFCA5A5),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        EuthopiarSectionLabel("SIMKL WATCHLIST & HISTORY", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(3)) {
                            EuthopiarSwitchRow("Live scrobbling", "Mark episodes & movies watched at 80% playback", simklScrobble, accent) {
                                simklScrobble = it; prefs.setSettingBoolean("simkl_scrobble", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Plan to Watch", "Two-way sync between watchlist and Simkl", simklPlanToWatch, accent) {
                                simklPlanToWatch = it; prefs.setSettingBoolean("simkl_plan_to_watch", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Watch history", "Sync completed series, anime & movie records", simklHistory, accent) {
                                simklHistory = it; prefs.setSettingBoolean("simkl_history", it)
                            }
                        }

                        EuthopiarSectionLabel("TRAKT.TV TRACKING", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(4)) {
                            EuthopiarSwitchRow("Live scrobbling", "Send playback progress & mark watched automatically", traktScrobble, accent) {
                                traktScrobble = it; prefs.setSettingBoolean("trakt_scrobble", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Watchlist two-way sync", "Keep bookmarks synchronized with Trakt", traktWatchlist, accent) {
                                traktWatchlist = it; prefs.setSettingBoolean("trakt_watchlist", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Resume points sync", "Sync Continue Watching progress with Trakt", traktResume, accent) {
                                traktResume = it; prefs.setSettingBoolean("trakt_resume", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Watch history sync", "Sync completed history and badges", traktHistory, accent) {
                                traktHistory = it; prefs.setSettingBoolean("trakt_history", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Custom lists & playlists", "Sync personal Trakt lists as in-app playlists", traktLists, accent) {
                                traktLists = it; prefs.setSettingBoolean("trakt_lists", it)
                            }
                        }

                        EuthopiarSectionLabel("DNS-OVER-HTTPS (DOH)", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(5)) {
                            Text("Encrypted DNS provider", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Helps bypass ISP DNS blocks for scraper & subtitle requests", color = Color.White.copy(alpha = 0.52f), fontSize = 11.5.sp)
                            EuthopiarChoiceGrid(
                                options = listOf("OFF", "CLOUDFLARE", "GOOGLE", "QUAD9", "ADGUARD"),
                                labels = mapOf("OFF" to "Off", "CLOUDFLARE" to "Cloudflare", "GOOGLE" to "Google", "QUAD9" to "Quad9", "ADGUARD" to "AdGuard"),
                                selected = dohProvider,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = {
                                    dohProvider = it
                                    prefs.setSettingString("doh_provider", it)
                                    com.ariful.euthopiar.player.PlayerPlaybackNetworking.configureDohProvider(it)
                                    Toast.makeText(context, "DNS-over-HTTPS set to $it", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }

                        EuthopiarSectionLabel("CLOUD & BACKUP SYNC SCOPES", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(6)) {
                            EuthopiarSwitchRow("Enable cloud sync scopes", "Tracks which categories sync when cloud backup is connected", cloudSyncEnabled, accent) {
                                cloudSyncEnabled = it; prefs.setSettingBoolean("cloud_sync_enabled", it)
                            }
                            AnimatedVisibility(visible = cloudSyncEnabled, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                                    EuthopiarSwitchRow("Sync app settings", "Appearance, playback & Caption Studio presets", syncSettings, accent) {
                                        syncSettings = it; prefs.setSettingBoolean("cloud_sync_settings", it)
                                    }
                                    EuthopiarSwitchRow("Sync watchlist", "Saved movies, series & anime", syncWatchlist, accent) {
                                        syncWatchlist = it; prefs.setSettingBoolean("cloud_sync_watchlist", it)
                                    }
                                    EuthopiarSwitchRow("Sync playback progress", "Continue Watching & resume timestamps", syncPlayback, accent) {
                                        syncPlayback = it; prefs.setSettingBoolean("cloud_sync_playback", it)
                                    }
                                    EuthopiarSwitchRow("Sync playlists", "Custom music & media collections", syncPlaylists, accent) {
                                        syncPlaylists = it; prefs.setSettingBoolean("cloud_sync_playlists", it)
                                    }
                                    EuthopiarSwitchRow("Sync addons & repositories", "Installed scraper sources & toggle states", syncAddons, accent) {
                                        syncAddons = it; prefs.setSettingBoolean("cloud_sync_addons", it)
                                    }
                                }
                            }
                        }
                    }
                }

                EuthopiarSettingsRoute.TV_COMPANION -> {
                    EuthopiarSubPageScaffold(
                        title = "AVOPLAY TV",
                        onBack = { route = EuthopiarSettingsRoute.HOME },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(0)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Outlined.Tv, null, tint = accent, modifier = Modifier.size(24.dp)) }
                                Column(Modifier.weight(1f)) {
                                    Text("TV Companion & Remote", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text("Not paired · Connect on same Wi-Fi network", color = Color.White.copy(alpha = 0.54f), fontSize = 12.sp)
                                }
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text(
                                "Use this phone as a companion keyboard, remote control, and quick-cast launcher when running the Android TV companion app on the same local Wi-Fi.",
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                            EuthopiarActionRow(
                                title = "Scan for nearby TVs",
                                subtitle = "Looks for companion receivers on local Wi-Fi",
                                icon = Icons.Outlined.Refresh,
                                tileBg = controlBgColor,
                                onClick = { Toast.makeText(context, "No paired TV companion found on this network", Toast.LENGTH_SHORT).show() }
                            )
                        }
                    }
                }

                EuthopiarSettingsRoute.PLUGINS -> {
                    val onlineCount = providerHealth.values.count { it.status == "online" }
                    val degradedCount = providerHealth.values.count { it.status == "degraded" }
                    val offlineCount = providerHealth.values.count { it.status == "offline" }
                    val qTrim = providerSearch.trim().lowercase()
                    fun matchesFilter(p: ProviderConfig): Boolean {
                        val catOk = when (providerFilter) {
                            "All" -> true
                            "Nuvio" -> p.kind == ProviderKind.NUVIO
                            "Stremio" -> p.kind == ProviderKind.STREMIO
                            "Hindi & Bengali" -> p.category.equals("Hindi & Regional", true) || p.category.equals("Hindi & Bengali", true)
                            "Anime" -> p.category.equals("Anime", true)
                            "Live TV" -> p.category.contains("Live", true) || p.kind == ProviderKind.LIVE
                            else -> true
                        }
                        if (!catOk) return false
                        if (qTrim.isEmpty()) return true
                        return p.name.lowercase().contains(qTrim) ||
                            p.author.lowercase().contains(qTrim) ||
                            p.description.lowercase().contains(qTrim) ||
                            p.category.lowercase().contains(qTrim)
                    }
                    fun isOfflineProvider(p: ProviderConfig): Boolean {
                        val live = providerHealth[p.id]?.status
                        return if (live != null && live != "checking") live == "offline"
                        else cachedOfflineIds.contains(p.id)
                    }
                    val allMatchingCustom = customProviders.filterNot { it.kind == ProviderKind.CLOUDSTREAM }.filter(::matchesFilter)
                    val allMatchingNuvio = DefaultProviders.NUVIO_REPOS.filter(::matchesFilter)
                    val allMatchingStremio = DefaultProviders.STREMIO_ADDONS.filter(::matchesFilter)
                    val hiddenDeadCount = if (hideDeadProviders) {
                        (allMatchingCustom + allMatchingNuvio + allMatchingStremio).count(::isOfflineProvider)
                    } else 0
                    val filteredCustom = if (hideDeadProviders) allMatchingCustom.filterNot(::isOfflineProvider) else allMatchingCustom
                    val filteredNuvio = if (hideDeadProviders) allMatchingNuvio.filterNot(::isOfflineProvider) else allMatchingNuvio
                    val filteredStremio = if (hideDeadProviders) allMatchingStremio.filterNot(::isOfflineProvider) else allMatchingStremio

                    Column(modifier = Modifier.fillMaxSize()) {
                        EuthopiarSubPageTopBar("Plugins & Scrapers", { route = EuthopiarSettingsRoute.HOME }, controlBgColor, hairlineColor)
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                            contentPadding = PaddingValues(bottom = 120.dp, top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "providersHealthBanner") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(surfaceCardColor)
                                        .border(1.dp, hairlineColor, RoundedCornerShape(18.dp))
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Stream Providers & Health", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                                            Text(
                                                "${allProviders.size - disabledProviderIds.size} of ${allProviders.size} addons · $activeScrapersCount of $totalScrapersCount scrapers",
                                                color = Color.White.copy(alpha = 0.56f),
                                                fontSize = 12.sp
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.White.copy(alpha = 0.20f))
                                                .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(12.dp))
                                                .then(rememberSpringTapModifier(onClick = { runProvidersHealthCheck() }, scaleDown = 0.93f))
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (isCheckingProviders) Material3ExpressiveLoader(size = 15.dp, color = Color.White)
                                            else Icon(Icons.Outlined.Refresh, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                            Text(if (isCheckingProviders) "Checking..." else "Check Health", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        HealthCountChip("Online: $onlineCount", AvoColors.Emerald, Modifier.weight(1f))
                                        HealthCountChip("Slow: $degradedCount", Color(0xFFF59E0B), Modifier.weight(1f))
                                        HealthCountChip("Offline: $offlineCount", Color(0xFFF87171), Modifier.weight(1f))
                                    }
                                    val scraperHealth = remember(scraperHealthTick, isCheckingProviders, route) {
                                        AvoRepository.nuvioEngine().getScraperHealthSummary()
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.05f))
                                            .border(
                                                1.dp,
                                                if (scraperHealth.quarantinedCount > 0) Color(0x55F59E0B) else hairlineColor,
                                                RoundedCornerShape(14.dp)
                                            )
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "Auto-Quarantine Health",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "${scraperHealth.totalTracked} tracked · ${scraperHealth.healthyCount} healthy · ${scraperHealth.quarantinedCount} quarantined",
                                                    color = Color.White.copy(alpha = 0.58f),
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (scraperHealth.quarantinedCount > 0) Color(0x2CF59E0B)
                                                        else Color.White.copy(alpha = 0.10f)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (scraperHealth.quarantinedCount > 0) Color(0x88F59E0B)
                                                        else Color.White.copy(alpha = 0.22f),
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .then(
                                                        rememberSpringTapModifier(
                                                            onClick = {
                                                                val cleared = AvoRepository.nuvioEngine().resetAllQuarantines()
                                                                scraperHealthTick++
                                                                Toast.makeText(
                                                                    context,
                                                                    if (cleared > 0) "Reset $cleared quarantined scraper${if (cleared == 1) "" else "s"}"
                                                                    else "All scrapers are already active",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            },
                                                            scaleDown = 0.94f
                                                        )
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Replay,
                                                    null,
                                                    tint = if (scraperHealth.quarantinedCount > 0) Color(0xFFFCD34D) else Color.White.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    "Reset Quarantine",
                                                    color = if (scraperHealth.quarantinedCount > 0) Color(0xFFFCD34D) else Color.White.copy(alpha = 0.85f),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        if (scraperHealth.topQuarantined.isNotEmpty()) {
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                scraperHealth.topQuarantined.forEach { entry ->
                                                    Text(
                                                        text = "${entry.id} · ${entry.remainingMinutes}m",
                                                        color = Color(0xFFFCA5A5),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(Color(0x22EF4444))
                                                            .border(1.dp, Color(0x44F87171), RoundedCornerShape(8.dp))
                                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0x2210B981))
                                            .border(1.dp, AvoColors.Emerald.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                            .then(rememberSpringTapModifier(onClick = onEnableAllProviders, scaleDown = 0.96f))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Outlined.Translate, null, tint = AvoColors.Emerald, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Activate All Hindi, Bengali, English & Anime Providers", color = AvoColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    EuthopiarSwitchRow(
                                        title = "Auto-hide offline repos",
                                        subtitle = if (hiddenDeadCount > 0) "$hiddenDeadCount offline repo${if (hiddenDeadCount == 1) "" else "s"} hidden from list" else "Hides dead repos after health checks",
                                        checked = hideDeadProviders,
                                        accent = accent
                                    ) { enabled ->
                                        hideDeadProviders = enabled
                                        prefs.setSettingBoolean("hide_dead_providers", enabled)
                                    }
                                }
                            }

                            item(key = "addCustomProviderCard") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(surfaceCardColor)
                                        .border(1.dp, hairlineColor, RoundedCornerShape(18.dp))
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Install Custom Repo / Addon", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(ProviderKind.STREMIO to "Stremio", ProviderKind.NUVIO to "Nuvio").forEach { (k, lbl) ->
                                            val active = customKind == k
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (active) Color.White.copy(alpha = 0.22f) else controlBgColor)
                                                    .border(1.dp, if (active) Color.White.copy(alpha = 0.56f) else hairlineColor, RoundedCornerShape(10.dp))
                                                    .then(rememberSpringTapModifier(onClick = { customKind = k }, scaleDown = 0.94f))
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) { Text(lbl, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                    Box(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(controlBgColor).border(1.dp, hairlineColor, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        if (customNameInput.isEmpty()) Text("Name (e.g. Hindi / Bengali / English Addon)", color = Color.White.copy(alpha = 0.38f), fontSize = 12.5.sp)
                                        BasicTextField(value = customNameInput, onValueChange = { customNameInput = it }, singleLine = true, cursorBrush = SolidColor(accent), textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp), modifier = Modifier.fillMaxWidth())
                                    }
                                    Box(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(controlBgColor).border(1.dp, hairlineColor, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        if (customUrlInput.isEmpty()) Text("Manifest URL (https://.../manifest.json)", color = Color.White.copy(alpha = 0.38f), fontSize = 12.5.sp)
                                        BasicTextField(value = customUrlInput, onValueChange = { customUrlInput = it }, singleLine = true, cursorBrush = SolidColor(accent), textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp), modifier = Modifier.fillMaxWidth())
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.20f))
                                            .border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(10.dp))
                                            .then(rememberSpringTapModifier(onClick = {
                                                if (customUrlInput.trim().startsWith("http", ignoreCase = true)) {
                                                    onAddCustomProvider(customNameInput, customUrlInput, customKind)
                                                    customNameInput = ""; customUrlInput = ""
                                                }
                                            }, scaleDown = 0.96f))
                                            .padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Install Provider", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            item(key = "providerFilterBar") {
                                val filterOptions = remember(allProviders) {
                                    listOf(
                                        "All" to allProviders.size,
                                        "Nuvio" to DefaultProviders.NUVIO_REPOS.size,
                                        "Stremio" to DefaultProviders.STREMIO_ADDONS.size,
                                        "Hindi & Bengali" to allProviders.count { it.category.equals("Hindi & Regional", true) || it.category.equals("Hindi & Bengali", true) },
                                        "Anime" to allProviders.count { it.category.equals("Anime", true) },
                                        "Live TV" to allProviders.count { it.category.contains("Live", true) || it.kind == ProviderKind.LIVE }
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(surfaceCardColor).border(1.dp, hairlineColor, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Outlined.Search, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(17.dp))
                                        BasicTextField(
                                            value = providerSearch,
                                            onValueChange = { providerSearch = it },
                                            singleLine = true,
                                            cursorBrush = SolidColor(accent),
                                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                                            modifier = Modifier.weight(1f),
                                            decorationBox = { inner ->
                                                if (providerSearch.isEmpty()) Text("Filter ${allProviders.size} addons ($totalScrapersCount scrapers)...", color = Color.White.copy(alpha = 0.38f), fontSize = 12.5.sp)
                                                inner()
                                            }
                                        )
                                    }
                                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(filterOptions, key = { it.first }) { (label, count) ->
                                            val active = providerFilter == label
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(if (active) Color.White.copy(alpha = 0.22f) else surfaceCardColor)
                                                    .border(1.dp, if (active) Color.White.copy(alpha = 0.58f) else hairlineColor, RoundedCornerShape(50))
                                                    .then(rememberSpringTapModifier(onClick = { providerFilter = label }, scaleDown = 0.94f))
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) { Text("$label ($count)", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                }
                            }

                            if (filteredCustom.isNotEmpty()) {
                                item(key = "customGroupLabel") {
                                    Text("Custom Installed Providers (${filteredCustom.size})", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp))
                                }
                                items(filteredCustom.distinctBy { it.id }, key = { it.id }) { p ->
                                    val expandable = p.kind == ProviderKind.NUVIO
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        ProviderCard(
                                            provider = p,
                                            enabled = !disabledProviderIds.contains(p.id),
                                            health = providerHealth[p.id],
                                            isExpanded = expandedRepoIds[p.id] == true,
                                            isLoadingPlugins = loadingRepoIds[p.id] == true,
                                            plugins = repoPluginsMap[p.id].orEmpty(),
                                            onToggleExpand = if (expandable) ({ toggleExpandRepo(p) }) else null,
                                            onToggle = { enabled -> onToggleProvider(p.id, enabled) }
                                        )
                                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
                                            Row(
                                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x26EF4444)).clickable { onRemoveCustomProvider(p.id) }.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Outlined.Delete, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(14.dp))
                                                Text("Remove", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                            if (filteredNuvio.isNotEmpty()) {
                                item(key = "nuvioGroupLabel") {
                                    val nuvioScrapersTotal = filteredNuvio.sumOf { maxOf(1, it.pluginCount) }
                                    Text("Nuvio Scraper Repositories (${filteredNuvio.size} repos · $nuvioScrapersTotal scrapers)", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp))
                                }
                                items(filteredNuvio.distinctBy { it.id }, key = { it.id }) { p ->
                                    ProviderCard(
                                        provider = p,
                                        enabled = !disabledProviderIds.contains(p.id),
                                        health = providerHealth[p.id],
                                        isExpanded = expandedRepoIds[p.id] == true,
                                        isLoadingPlugins = loadingRepoIds[p.id] == true,
                                        plugins = repoPluginsMap[p.id].orEmpty(),
                                        onToggleExpand = { toggleExpandRepo(p) },
                                        onToggle = { enabled -> onToggleProvider(p.id, enabled) }
                                    )
                                }
                            }
                            if (filteredStremio.isNotEmpty()) {
                                item(key = "stGroupLabel") {
                                    Text("Stremio, Direct, Anime & Live Addons (${filteredStremio.size})", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp))
                                }
                                items(filteredStremio.distinctBy { it.id }, key = { it.id }) { p ->
                                    ProviderCard(
                                        provider = p,
                                        enabled = !disabledProviderIds.contains(p.id),
                                        health = providerHealth[p.id],
                                        onToggle = { enabled -> onToggleProvider(p.id, enabled) }
                                    )
                                }
                            }
                            if (filteredCustom.isEmpty() && filteredNuvio.isEmpty() && filteredStremio.isEmpty()) {
                                item(key = "emptyProv") {
                                    Text("No providers match your current search or filter.", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                                }
                            }
                        }
                    }
                }

                EuthopiarSettingsRoute.MY_LIST -> {
                    var wlFilter by remember { mutableStateOf("all") }
                    val dedupedWatchlist = remember(watchlist) {
                        watchlist.distinctBy { "${it.mediaType.value}-${it.id}" }
                    }
                    val filterFn: (MediaItem, String) -> Boolean = { item, f ->
                        when (f) {
                            "movie" -> item.mediaType == MediaType.MOVIE
                            "tv" -> item.mediaType == MediaType.TV && !AvoRepository.isLikelyAnimeTarget(item.genreIds, item.originalLanguage, item.title)
                            "anime" -> AvoRepository.isLikelyAnimeTarget(item.genreIds, item.originalLanguage, item.title)
                            else -> true
                        }
                    }
                    val filteredWatchlist = remember(dedupedWatchlist, wlFilter) {
                        dedupedWatchlist.filter { filterFn(it, wlFilter) }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        EuthopiarSubPageTopBar("My List (${dedupedWatchlist.size})", { route = EuthopiarSettingsRoute.HOME }, controlBgColor, hairlineColor)
                        if (dedupedWatchlist.isEmpty()) {
                            Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.TopCenter) {
                                Text("Your My List is empty. Tap the bookmark icon on any movie or series to save it.", color = Color.White.copy(alpha = 0.56f), fontSize = 13.5.sp, textAlign = TextAlign.Center)
                            }
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val tabs = listOf("all" to "All", "movie" to "Movies", "tv" to "Series", "anime" to "Anime")
                                items(tabs, key = { it.first }) { (id, label) ->
                                    val active = wlFilter == id
                                    val count = dedupedWatchlist.count { filterFn(it, id) }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (active) accent.copy(alpha = 0.34f) else controlBgColor)
                                            .border(1.dp, if (active) accent.copy(alpha = 0.78f) else hairlineColor, RoundedCornerShape(50))
                                            .clickable { wlFilter = id }
                                            .padding(horizontal = 13.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "$label ($count)",
                                            color = if (active) Color.White else Color.White.copy(alpha = 0.74f),
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            if (filteredWatchlist.isEmpty()) {
                                Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.TopCenter) {
                                    Text("No items in this category yet.", color = Color.White.copy(alpha = 0.56f), fontSize = 13.5.sp)
                                }
                            } else {
                                val rows = filteredWatchlist.chunked(3)
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize().rubberPageOverscroll(),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(rows.size, key = { "wlrow-$wlFilter-$it" }) { idx ->
                                        val rowItems = rows[idx]
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowItems.forEach { item ->
                                                Box(modifier = Modifier.weight(1f)) {
                                                    PosterMediaCard(
                                                        item = item,
                                                        isInWatchlist = true,
                                                        onCardClick = { onOpenDetails(item) },
                                                        onQuickPlay = { onQuickPlay(item) },
                                                        onToggleWatchlist = { onToggleWatchlist(item) }
                                                    )
                                                }
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                EuthopiarSettingsRoute.HISTORY -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        EuthopiarSubPageTopBar("Watch History", { route = EuthopiarSettingsRoute.HOME }, controlBgColor, hairlineColor)
                        if (continueWatching.isEmpty()) {
                            Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.TopCenter) {
                                Text("No watch history yet.", color = Color.White.copy(alpha = 0.56f), fontSize = 13.5.sp)
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x28E50914)).then(rememberSpringTapModifier(onClick = onClearHistory, scaleDown = 0.93f)).padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Outlined.DeleteSweep, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                                    Text("Clear All", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(continueWatching.distinctBy { it.key }, key = { it.key }) { progress ->
                                    LandscapeContinueCard(progress = progress, onResume = { onResumeProgress(progress) }, onRemove = { onRemoveProgress(progress.key) })
                                }
                            }
                        }
                    }
                }

                EuthopiarSettingsRoute.STORAGE -> {
                    var cacheRevision by remember { mutableIntStateOf(0) }
                    val imageCacheBytes = remember(cacheRevision) { folderSizeBytes(File(context.cacheDir, "image_cache")) }
                    val httpCacheBytes = remember(cacheRevision) {
                        val total = folderSizeBytes(context.cacheDir)
                        (total - imageCacheBytes).coerceAtLeast(0L) + folderSizeBytes(context.externalCacheDir)
                    }
                    val offlineMusicBytes = remember(cacheRevision) { folderSizeBytes(File(context.filesDir, "offline_music")) }
                    val totalBytes = (imageCacheBytes + httpCacheBytes).coerceAtLeast(0L)
                    val combinedBarTotal = (imageCacheBytes + httpCacheBytes + offlineMusicBytes).coerceAtLeast(1L)

                    EuthopiarSubPageScaffold(
                        title = "Storage & cache",
                        onBack = { route = EuthopiarSettingsRoute.HOME },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        EuthopiarSectionLabel("CACHE BREAKDOWN", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(0)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                                Column {
                                    Text("Temporary cache", color = Color.White.copy(alpha = 0.54f), fontSize = 12.sp)
                                    Text(formatBytes(totalBytes), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Text("App music: ${formatBytes(offlineMusicBytes)}", color = Color(0xFF34D399), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f))
                            ) {
                                val imgW = (imageCacheBytes.toFloat() / combinedBarTotal).coerceAtLeast(0.02f)
                                val httpW = (httpCacheBytes.toFloat() / combinedBarTotal).coerceAtLeast(0.02f)
                                val musW = (offlineMusicBytes.toFloat() / combinedBarTotal)
                                if (imageCacheBytes > 0L) Box(Modifier.fillMaxHeight().weight(imgW).background(accent))
                                if (httpCacheBytes > 0L) Box(Modifier.fillMaxHeight().weight(httpW).background(Color(0xFF38BDF8)))
                                if (offlineMusicBytes > 0L) Box(Modifier.fillMaxHeight().weight(musW.coerceAtLeast(0.01f)).background(Color(0xFF34D399)))
                            }
                            StorageLegendRow("Artwork & Posters", formatBytes(imageCacheBytes), accent)
                            StorageLegendRow("Video Buffers & HTTP Temp", formatBytes(httpCacheBytes), Color(0xFF38BDF8))
                            StorageLegendRow("Offline Music (app-private)", formatBytes(offlineMusicBytes), Color(0xFF34D399))
                        }

                        EuthopiarSectionLabel("CACHE MAINTENANCE", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(1)) {
                            EuthopiarSwitchRow("Automatic cache cleanup", "Prunes expired video & HTTP temp chunks while keeping posters fast", autoCacheCleanup, accent) {
                                autoCacheCleanup = it; prefs.setSettingBoolean("auto_cache_cleanup", it)
                            }
                            AnimatedVisibility(visible = autoCacheCleanup, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Auto-delete stale cache after", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    EuthopiarChoiceGrid(
                                        options = listOf("3", "7", "14", "30"),
                                        labels = mapOf("3" to "3 days", "7" to "7 days", "14" to "14 days", "30" to "30 days"),
                                        selected = cacheRetentionDays.toString(),
                                        accent = accent,
                                        controlBg = controlBgColor,
                                        hairline = hairlineColor,
                                        onSelect = {
                                            val d = it.toIntOrNull() ?: 7
                                            cacheRetentionDays = d
                                            prefs.setSettingInt("cache_retention_days", d)
                                            com.ariful.euthopiar.player.StreamingPlaybackCacheManager.runMaintenanceCleanup(context, autoCacheCleanup, d, maxCacheLimitMb)
                                        }
                                    )
                                }
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Maximum cache limit: ${if (maxCacheLimitMb >= 1000) "${DecimalFormat("0.0").format(maxCacheLimitMb / 1000.0)} GB" else "$maxCacheLimitMb MB"}", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("250", "500", "1024", "1536", "2048", "4096"),
                                labels = mapOf("250" to "250 MB", "500" to "500 MB", "1024" to "1 GB", "1536" to "1.5 GB", "2048" to "2 GB", "4096" to "4 GB"),
                                selected = maxCacheLimitMb.toString(),
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = {
                                    val m = (it.toIntOrNull() ?: 1024).coerceIn(250, 4096)
                                    maxCacheLimitMb = m
                                    prefs.setSettingInt("max_cache_limit_mb", m)
                                    com.ariful.euthopiar.player.StreamingPlaybackCacheManager.runMaintenanceCleanup(context, autoCacheCleanup, cacheRetentionDays, m)
                                }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            val ramUsedMb = (com.ariful.euthopiar.player.StreamingPlaybackCacheManager.getRamCacheUsedBytes() / (1024.0 * 1024.0))
                            val ramMaxMb = (com.ariful.euthopiar.player.StreamingPlaybackCacheManager.getRamCacheMaxBytes() / (1024 * 1024))
                            Text(
                                "RAM stream buffer limit: ${if (ramCacheLimitMb <= 0) "Auto (${ramMaxMb} MB)" else "$ramCacheLimitMb MB"} · Used ${DecimalFormat("0.0").format(ramUsedMb)} MB",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            EuthopiarChoiceGrid(
                                options = listOf("0", "12", "24", "36"),
                                labels = mapOf("0" to "Auto", "12" to "12 MB", "24" to "24 MB", "36" to "36 MB"),
                                selected = ramCacheLimitMb.toString(),
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = {
                                    val cap = it.toIntOrNull() ?: 0
                                    ramCacheLimitMb = cap
                                    prefs.setSettingInt("ram_cache_limit_mb", cap)
                                    com.ariful.euthopiar.player.StreamingPlaybackCacheManager.setRamCacheCapMb(cap)
                                }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x22EF4444))
                                    .border(1.dp, Color(0x55EF4444), RoundedCornerShape(14.dp))
                                    .then(rememberSpringTapModifier(onClick = { showClearCacheDialog = true }, scaleDown = 0.96f))
                                    .padding(vertical = 13.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.CleaningServices, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Clear all cache", color = Color(0xFFFCA5A5), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("Offline music and downloaded videos are stored separately and will not be deleted.", color = Color.White.copy(alpha = 0.45f), fontSize = 11.5.sp)
                        }

                        EuthopiarSectionLabel("DOWNLOADS & OFFLINE STORAGE", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(2)) {
                            EuthopiarSwitchRow("Download over Wi-Fi only", "Prevents large media downloads over cellular data", wifiOnlyDownloads, accent) {
                                wifiOnlyDownloads = it; prefs.setSettingBoolean("wifi_only_downloads", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarActionRow(
                                title = "Download directory",
                                subtitle = if (customDownloadDir.isBlank()) "App-private storage (Default)" else Uri.decode(customDownloadDir.substringAfterLast(':').ifBlank { customDownloadDir }),
                                icon = Icons.Outlined.FolderOpen,
                                tileBg = controlBgColor,
                                onClick = { runCatching { downloadDirLauncher.launch(null) } }
                            )
                            if (customDownloadDir.isNotBlank()) {
                                TextButton(onClick = {
                                    customDownloadDir = ""
                                    prefs.setSettingString("custom_download_dir", "")
                                    Toast.makeText(context, "Reset to app-private default folder", Toast.LENGTH_SHORT).show()
                                }) {
                                    Text("Reset to default app-private folder", color = accent, fontSize = 12.sp)
                                }
                            }
                            Text("Offline music tracks always stay inside app-private storage.", color = Color.White.copy(alpha = 0.45f), fontSize = 11.5.sp)
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Download quality", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            EuthopiarChoiceGrid(
                                options = listOf("Auto", "360p", "480p", "720p", "1080p", "4K"),
                                selected = downloadQuality,
                                accent = accent,
                                controlBg = controlBgColor,
                                hairline = hairlineColor,
                                onSelect = { downloadQuality = it; prefs.setDownloadQuality(it) }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            Text("Offline videos (${downloadedVideos.size})", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            if (downloadedVideos.isEmpty()) {
                                Text("No offline videos yet. Use the download icon beside a direct source to save one.", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                            } else {
                                downloadedVideos.forEach { video ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(controlBgColor)
                                            .border(1.dp, hairlineColor, RoundedCornerShape(13.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Text(video.title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(if (video.mediaType == MediaType.TV) "S${video.seasonNumber ?: 1} · E${video.episodeNumber ?: 1} · ${video.quality}" else video.quality, color = Color.White.copy(alpha = 0.54f), fontSize = 11.5.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.20f)).border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(10.dp)).then(rememberSpringTapModifier(onClick = { onPlayDownloadedVideo(video) }, scaleDown = 0.94f)).padding(vertical = 9.dp),
                                                contentAlignment = Alignment.Center
                                            ) { Text("Play offline", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                            Box(
                                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)).then(rememberSpringTapModifier(onClick = { onRemoveDownloadedVideo(video) }, scaleDown = 0.94f)).padding(horizontal = 14.dp, vertical = 9.dp),
                                                contentAlignment = Alignment.Center
                                            ) { Text("Delete", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                                        }
                                    }
                                }
                            }
                        }

                        EuthopiarSectionLabel("CONFIGURATION BACKUP", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(3)) {
                            EuthopiarActionRow(
                                title = "Export configuration",
                                subtitle = "Save preferences, profiles, providers & playlists to JSON",
                                icon = Icons.Outlined.FileUpload,
                                tileBg = controlBgColor,
                                onClick = { exportLauncher.launch("avoplay-backup.json") }
                            )
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarActionRow(
                                title = "Import configuration",
                                subtitle = "Restore settings, profiles & providers from a JSON backup",
                                icon = Icons.Outlined.FileDownload,
                                tileBg = controlBgColor,
                                onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        // Refresh button after clearing
                        if (cacheRevision > 0) {
                            Text("Cache recalculated.", color = AvoColors.Emerald, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                    // Allow clear cache dialog to bump cacheRevision
                    if (showClearCacheDialog) {
                        AlertDialog(
                            onDismissRequest = { showClearCacheDialog = false },
                            containerColor = Color(0xFF121217),
                            title = { Text("Clear all cache?", color = Color.White, fontWeight = FontWeight.Bold) },
                            text = { Text("This frees temporary artwork, video buffers, and HTTP files (${formatBytes(totalBytes)}). Your offline downloads stay untouched.", color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp) },
                            confirmButton = {
                                TextButton(onClick = {
                                    context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                                    context.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() }
                                    cacheRevision++
                                    showClearCacheDialog = false
                                    Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                                }) { Text("Clear", color = Color(0xFFF87171), fontWeight = FontWeight.Bold) }
                            },
                            dismissButton = {
                                TextButton(onClick = { showClearCacheDialog = false }) { Text("Cancel", color = Color.White.copy(alpha = 0.7f)) }
                            }
                        )
                    }
                }

                EuthopiarSettingsRoute.UPDATES -> {
                    EuthopiarSubPageScaffold(
                        title = "Application Updates",
                        onBack = { route = EuthopiarSettingsRoute.HOME },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(0)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.18f)).border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Outlined.SystemUpdateAlt, null, tint = accent, modifier = Modifier.size(24.dp)) }
                                Column {
                                    Text("AVOPLAY v${BuildConfig.VERSION_NAME}", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("Build ${BuildConfig.VERSION_CODE} · ${if (preReleaseUpdates) "Pre-release channel" else "Stable channel"}", color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(Color.White)
                                    .then(rememberSpringTapModifier(onClick = { if (!isCheckingUpdate) onCheckForUpdate() }, scaleDown = 0.96f))
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isCheckingUpdate) {
                                    Material3ExpressiveLoader(size = 18.dp, color = Color.Black)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Checking for Updates...", color = Color.Black, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Text("Check for Updates", color = Color.Black, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        EuthopiarSectionLabel("UPDATE PREFERENCES", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(1)) {
                            EuthopiarSwitchRow("Automatic Update Checks", "Check for new releases automatically on launch", autoUpdateCheck, accent) {
                                autoUpdateCheck = it; prefs.setSettingBoolean("auto_update_check", it)
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarSwitchRow("Receive Pre-Release Updates", "Include beta and release-candidate builds", preReleaseUpdates, accent) {
                                preReleaseUpdates = it; prefs.setSettingBoolean("prerelease_updates", it)
                            }
                        }

                        EuthopiarSectionLabel("SOURCE & RELEASES", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(2)) {
                            EuthopiarActionRow("Release Notes & Changelog", "View what changed in this build", Icons.Outlined.Description, controlBgColor) {
                                showChangelogDialog = true
                            }
                        }

                        EuthopiarSectionLabel("SETUP & ONBOARDING", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(3)) {
                            EuthopiarActionRow("Replay Setup Walkthrough", "Reset the interactive 3-step spotlight guide", Icons.Outlined.Replay, controlBgColor) {
                                prefs.setSettingInt("walkthrough_completed_version", 0)
                                Toast.makeText(context, "Switch tabs or relaunch to open the setup walkthrough", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }

                EuthopiarSettingsRoute.ABOUT -> {
                    EuthopiarSubPageScaffold(
                        title = "About AVOPLAY",
                        onBack = { route = EuthopiarSettingsRoute.HOME },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(0)) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.avoplay_logo),
                                    contentDescription = "AVOPLAY",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                )
                                Text("AVOPLAY", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)
                                Text(
                                    text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { handleSecretVersionTap() },
                                        onLongClick = { openHiddenVaultPromptOrRoute() }
                                    )
                                )
                                Text("Movies, series, anime, live TV & music.", color = Color.White.copy(alpha = 0.68f), fontSize = 12.5.sp, textAlign = TextAlign.Center)
                            }
                        }

                        EuthopiarSectionLabel("APPLICATION", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(1)) {
                            EuthopiarActionRow("Application Updates", "Check for newer releases & changelog", Icons.Outlined.SystemUpdateAlt, controlBgColor) {
                                route = EuthopiarSettingsRoute.UPDATES
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            val crashCountPreview = remember(route) {
                                runCatching {
                                    val hist = File(context.filesDir, com.ariful.euthopiar.AvoApplication.CRASH_LOGS_FILE)
                                    val last = File(context.filesDir, com.ariful.euthopiar.AvoApplication.LAST_CRASH_FILE)
                                    when {
                                        hist.exists() && hist.readText().isNotBlank() ->
                                            hist.readText().split(com.ariful.euthopiar.AvoApplication.CRASH_LOG_DELIMITER).count { it.isNotBlank() }
                                        last.exists() && last.readText().isNotBlank() -> 1
                                        else -> 0
                                    }
                                }.getOrDefault(0)
                            }
                            EuthopiarActionRow(
                                "Crash Logs",
                                if (crashCountPreview == 0) "No crashes recorded" else "$crashCountPreview saved crash report${if (crashCountPreview == 1) "" else "s"}",
                                Icons.Outlined.BugReport,
                                controlBgColor
                            ) {
                                route = EuthopiarSettingsRoute.CRASH_LOGS
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarActionRow("Open-Source Licenses", "ExoPlayer, Jetpack Compose, Material 3, Coil, OkHttp", Icons.Outlined.Description, controlBgColor) {
                                showLicensesDialog = true
                            }
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarActionRow("Privacy Architecture", "Zero-telemetry, local profiles & on-device keys", Icons.Outlined.Security, controlBgColor) {
                                showPrivacyDialog = true
                            }
                        }

                        EuthopiarSectionLabel("ENGINE & BUILD STACK", horizontalPadding = 2.dp)
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor, Modifier.gpuStaggeredEntrance(2)) {
                            EuthopiarInfoRow("Media Engine", "Media3 ExoPlayer v1.5.1 with hardware decoding & adaptive buffering")
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarInfoRow("UI Toolkit", "100% Kotlin Jetpack Compose Material 3 with GPU spring motion")
                            EuthopiarHairline(hairlineColor, horizontalPadding = 0.dp)
                            EuthopiarInfoRow("Target Platform", "Phone, Tablet & Foldable (Android 8.0+)")
                        }
                    }
                }

                EuthopiarSettingsRoute.CRASH_LOGS -> {
                    var crashRefreshTick by remember { mutableIntStateOf(0) }
                    val crashEntries = remember(crashRefreshTick) {
                        runCatching {
                            val hist = File(context.filesDir, com.ariful.euthopiar.AvoApplication.CRASH_LOGS_FILE)
                            val last = File(context.filesDir, com.ariful.euthopiar.AvoApplication.LAST_CRASH_FILE)
                            when {
                                hist.exists() && hist.readText().isNotBlank() ->
                                    hist.readText()
                                        .split(com.ariful.euthopiar.AvoApplication.CRASH_LOG_DELIMITER)
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                last.exists() && last.readText().isNotBlank() ->
                                    listOf(last.readText().trim())
                                else -> emptyList()
                            }
                        }.getOrDefault(emptyList())
                    }
                    EuthopiarSubPageScaffold(
                        title = "Crash Logs",
                        onBack = { route = EuthopiarSettingsRoute.ABOUT },
                        tileBg = controlBgColor,
                        hairline = hairlineColor
                    ) {
                        EuthopiarGlassCard(surfaceCardColor, hairlineColor) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (crashEntries.isEmpty()) "All clear — no crashes recorded"
                                    else "${crashEntries.size} saved crash report${if (crashEntries.size == 1) "" else "s"}",
                                    color = if (crashEntries.isEmpty()) AvoColors.Emerald else Color(0xFFFCA5A5),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Stored locally on this device only (last 5 crashes kept). Copy and share a trace when reporting a bug.",
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 12.sp
                                )
                                if (crashEntries.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(accent.copy(alpha = 0.24f))
                                                .border(1.dp, accent.copy(alpha = 0.58f), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    clipboard.setText(AnnotatedString(crashEntries.first()))
                                                    Toast.makeText(context, "Latest crash copied", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(vertical = 9.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Copy Latest", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.10f))
                                                .border(1.dp, hairlineColor, RoundedCornerShape(10.dp))
                                                .clickable {
                                                    clipboard.setText(AnnotatedString(crashEntries.joinToString("\n\n---\n\n")))
                                                    Toast.makeText(context, "All ${crashEntries.size} crashes copied", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(vertical = 9.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("Copy All", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0x28EF4444))
                                                .border(1.dp, Color(0x55F87171), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    runCatching { File(context.filesDir, com.ariful.euthopiar.AvoApplication.CRASH_LOGS_FILE).delete() }
                                                    runCatching { File(context.filesDir, com.ariful.euthopiar.AvoApplication.LAST_CRASH_FILE).delete() }
                                                    crashRefreshTick++
                                                    Toast.makeText(context, "Crash logs cleared", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Outlined.DeleteSweep, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }

                        crashEntries.forEachIndexed { idx, entry ->
                            EuthopiarSectionLabel("CRASH #${idx + 1}", horizontalPadding = 2.dp)
                            EuthopiarGlassCard(surfaceCardColor, hairlineColor) {
                                SelectionContainer {
                                    Text(
                                        text = entry,
                                        color = Color.White.copy(alpha = 0.86f),
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.5.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }

                EuthopiarSettingsRoute.HIDDEN_VAULT -> {
                    HiddenVaultSubPage(
                        accent = accent,
                        surfaceCardColor = surfaceCardColor,
                        controlBgColor = controlBgColor,
                        hairlineColor = hairlineColor,
                        onBack = { route = EuthopiarSettingsRoute.HOME },
                        onLockVault = {
                            isVaultUnlocked = false
                            route = EuthopiarSettingsRoute.HOME
                        },
                        onPauseBackgroundMusic = onPauseBackgroundMusic
                    )
                }
            }
        }
    }

    if (showVaultPasswordDialog) {
        HiddenVaultPasswordDialog(
            accent = accent,
            surfaceCardColor = surfaceCardColor,
            controlBgColor = controlBgColor,
            hairlineColor = hairlineColor,
            onDismiss = { showVaultPasswordDialog = false },
            onUnlocked = {
                showVaultPasswordDialog = false
                isVaultUnlocked = true
                route = EuthopiarSettingsRoute.HIDDEN_VAULT
            }
        )
    }

    // Manage Profiles Bottom Sheet
    if (showProfileSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF0E0E13),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Profiles", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("Each profile stores its own My List, history, playlists & downloads.", color = Color.White.copy(alpha = 0.54f), fontSize = 12.sp)
                profiles.forEach { p ->
                    val active = p.id == activeProfileId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) accent.copy(alpha = 0.16f) else Color(0xFF17171E))
                            .border(1.dp, if (active) accent else hairlineColor, RoundedCornerShape(14.dp))
                            .clickable {
                                prefs.setActiveProfile(p.id)
                                activeProfileId = p.id
                                showProfileSheet = false
                                Toast.makeText(context, "Switched to ${p.name}", Toast.LENGTH_SHORT).show()
                            }
                            .padding(13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(modifier = Modifier.size(36.dp).clip(CircleShape).background(if (active) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.1f)).border(1.dp, if (active) Color.White.copy(alpha = 0.56f) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                            Text(p.name.firstOrNull()?.uppercase() ?: "P", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Text(p.name, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (active) Icon(Icons.Outlined.CheckCircle, null, tint = accent, modifier = Modifier.size(19.dp))
                        if (profiles.size > 1 && p.id != "default") {
                            Icon(
                                Icons.Outlined.Delete, "Delete profile", tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(20.dp).clickable {
                                    profiles = prefs.deleteProfile(p.id)
                                    activeProfileId = prefs.getActiveProfileId()
                                }
                            )
                        }
                    }
                }
                if (profiles.size < 6) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF17171E)).border(1.dp, hairlineColor, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 11.dp)
                        ) {
                            if (newProfileName.isEmpty()) Text("New profile name...", color = Color.White.copy(alpha = 0.38f), fontSize = 13.sp)
                            BasicTextField(value = newProfileName, onValueChange = { newProfileName = it }, singleLine = true, cursorBrush = SolidColor(accent), textStyle = TextStyle(color = Color.White, fontSize = 13.sp), modifier = Modifier.fillMaxWidth())
                        }
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.20f)).border(1.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(12.dp)).clickable {
                                if (newProfileName.isNotBlank()) {
                                    profiles = prefs.addProfile(newProfileName)
                                    newProfileName = ""
                                }
                            }.padding(horizontal = 16.dp, vertical = 11.dp)
                        ) { Text("Add", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }

    // App Language Picker Dialog
    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = Color(0xFF121217),
            title = { Text("App Language", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EuthopiarAppLanguage.entries.forEach { lang ->
                        val selected = appLanguageTag.equals(lang.tag, true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.04f))
                                .border(1.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable {
                                    appLanguageTag = lang.tag
                                    prefs.setSettingString("app_language_tag", lang.tag)
                                    runCatching {
                                        val list = if (lang.tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                                        else LocaleListCompat.forLanguageTags(lang.tag)
                                        AppCompatDelegate.setApplicationLocales(list)
                                    }
                                    showLanguageDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(lang.nativeName, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(lang.englishName, color = Color.White.copy(alpha = 0.5f), fontSize = 11.5.sp)
                            }
                            if (selected) Icon(Icons.Outlined.Check, null, tint = accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text("Close", color = Color.White.copy(alpha = 0.8f)) }
            }
        )
    }

    if (showResetAppearanceDialog) {
        AlertDialog(
            onDismissRequest = { showResetAppearanceDialog = false },
            containerColor = Color(0xFF121217),
            title = { Text("Reset appearance defaults?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("Restores default card scale, section headers, Top 10 style, glass material, language, regions, and AMOLED settings.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    prefs.resetAppearanceDefaults()
                    trueBlack = false; reduceMotion = false; uiBlurEnabled = true
                    cardScaleMode = "flagship"; sectionLabelStyle = "accent_bar"
                    top10Style = "poster_tinted"; glassStyle = "liquid"; navbarStyle = "floating"
                    longPressStyle = "glass_menu"; extraContentEnabled = false
                    catalogRegionsCsv = "global"; appLanguageTag = ""
                    onSelectThemeStyle(ThemeStyle.OBSIDIAN)
                    showResetAppearanceDialog = false
                    Toast.makeText(context, "Appearance reset", Toast.LENGTH_SHORT).show()
                }) { Text("Reset", color = accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showResetAppearanceDialog = false }) { Text("Cancel", color = Color.White.copy(alpha = 0.7f)) } }
        )
    }

    if (showResetPlaybackDialog) {
        AlertDialog(
            onDismissRequest = { showResetPlaybackDialog = false },
            containerColor = Color(0xFF121217),
            title = { Text("Reset playback defaults?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("Restores stream quality, buffer, decoder mode, aspect ratio, seek interval, automation toggles, and Caption Studio styling to defaults.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    prefs.resetPlaybackDefaults()
                    onSelectQuality("Auto"); onSelectBufferMb(50)
                    startupPrebufferSeconds = 1; playerLoadingAnimation = true
                    hardwareAccel = true; playerDecoderMode = "AUTO"; playerAspectRatio = "FIT"
                    smartFailover = true; audioPassthrough = false
                    seekSeconds = 10; autoPlayNext = true; nextEpisodeCountdown = 8
                    autoSkipIntro = false; introDurationSec = 85; outroDurationSec = 30
                    subtitleSize = 18; subtitleColor = "WHITE"; subtitleFont = "SANS"; subtitleBold = true
                    subtitleOutline = true; subtitleEdge = "DROP_SHADOW"
                    subtitleBgEnabled = false; subtitleBgStyle = "NONE"; subtitleBgOpacity = 60
                    subtitleAnim = "FADE"; subtitleVPos = "BOTTOM"; subtitleVOffsetPct = 6
                    subtitleHAlign = "CENTER"; externalSubtitles = true
                    showResetPlaybackDialog = false
                    Toast.makeText(context, "Playback defaults restored", Toast.LENGTH_SHORT).show()
                }) { Text("Reset", color = accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showResetPlaybackDialog = false }) { Text("Cancel", color = Color.White.copy(alpha = 0.7f)) } }
        )
    }

    if (backupDialogTitle != null) {
        AlertDialog(
            onDismissRequest = { backupDialogTitle = null },
            containerColor = Color(0xFF121217),
            title = { Text(backupDialogTitle ?: "", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                val sum = backupDialogSummary
                if (sum != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Configuration imported successfully:", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                        Text("• Settings restored: ${sum.preferencesCount}", color = Color.White, fontSize = 12.5.sp)
                        Text("• Profiles: ${sum.profilesCount}", color = Color.White, fontSize = 12.5.sp)
                        Text("• Custom providers: ${sum.providersCount}", color = Color.White, fontSize = 12.5.sp)
                        Text("• Watchlist items: ${sum.watchlistCount}", color = Color.White, fontSize = 12.5.sp)
                        Text("• History items: ${sum.historyCount}", color = Color.White, fontSize = 12.5.sp)
                        Text("• Music playlists: ${sum.playlistsCount}", color = Color.White, fontSize = 12.5.sp)
                    }
                } else {
                    Text(backupDialogError ?: "Unknown error", color = Color(0xFFFCA5A5), fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton(onClick = { backupDialogTitle = null }) { Text("OK", color = accent, fontWeight = FontWeight.Bold) } }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            containerColor = Color(0xFF121217),
            title = { Text("Open-Source Licenses", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "AndroidX Media3 / ExoPlayer" to "Apache 2.0",
                        "Jetpack Compose & Material 3" to "Apache 2.0",
                        "Coil Image Loader" to "Apache 2.0",
                        "OkHttp" to "Apache 2.0",
                        "Kotlin Coroutines" to "Apache 2.0"
                    ).forEach { (lib, lic) ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(lib, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(lic, color = Color.White.copy(alpha = 0.5f), fontSize = 11.5.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("Close", color = accent, fontWeight = FontWeight.Bold) } }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = Color(0xFF121217),
            title = { Text("Privacy Architecture", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "All profiles, watchlists, history, custom provider URLs, Debrid keys, and downloaded music are stored privately on your device. No central analytics or telemetry logs are collected.",
                    color = Color.White.copy(alpha = 0.76f),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Got it", color = accent, fontWeight = FontWeight.Bold) } }
        )
    }

    if (showChangelogDialog) {
        AlertDialog(
            onDismissRequest = { showChangelogDialog = false },
            containerColor = Color(0xFF121217),
            title = { Text("Release Notes", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("• Redesigned Settings hub with live search & animated transitions", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                    Text("• Full Caption Studio with live preview & player wiring", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                    Text("• Catalog regions, App Language picker & Live Appearance preview", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                    Text("• Cache breakdown, cleanup & JSON configuration backup/restore", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                    Text("• Smooth Music Search & word-synced lyrics", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showChangelogDialog = false }) { Text("Close", color = accent, fontWeight = FontWeight.Bold) } }
        )
    }
}

@Composable
private fun EuthopiarSubPageTopBar(
    title: String,
    onBack: () -> Unit,
    tileBg: Color,
    hairline: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(tileBg)
                .border(1.dp, hairline, RoundedCornerShape(14.dp))
                .then(rememberSpringTapModifier(onClick = onBack, scaleDown = 0.88f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(21.dp))
        }
        Text(title, color = Color.White.copy(alpha = 0.96f), fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
    }
}

@Composable
private fun EuthopiarSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    tileBg: Color,
    hairline: Color,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        EuthopiarSubPageTopBar(title, onBack, tileBg, hairline)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 130.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun EuthopiarGlassCard(
    bg: Color,
    hairline: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(1.dp, hairline, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .animateContentSize(animationSpec = spring(dampingRatio = 0.84f, stiffness = 380f)),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun EuthopiarSectionLabel(label: String, horizontalPadding: androidx.compose.ui.unit.Dp = 20.dp) {
    Text(
        text = label,
        color = Color.White.copy(alpha = 0.45f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = 14.dp, bottom = 4.dp)
    )
}

@Composable
private fun EuthopiarHairline(color: Color, horizontalPadding: androidx.compose.ui.unit.Dp = 20.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = horizontalPadding),
        thickness = 0.8.dp,
        color = color
    )
}

@Composable
private fun EuthopiarSettingsRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    tileBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(rememberSpringTapModifier(onClick = onClick, scaleDown = 0.985f))
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(tileBg)
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(21.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White.copy(alpha = 0.96f), fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color.White.copy(alpha = 0.52f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = Color.White.copy(alpha = 0.36f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun EuthopiarValueNavRow(
    title: String,
    value: String,
    icon: ImageVector,
    tileBg: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f))
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(tileBg),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(19.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(value, color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = Color.White.copy(alpha = 0.38f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun EuthopiarActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tileBg: Color,
    onClick: () -> Unit
) {
    EuthopiarValueNavRow(title, subtitle, icon, tileBg, onClick)
}

@Composable
private fun EuthopiarInfoRow(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(vertical = 2.dp)) {
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun EuthopiarSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onChecked: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color.White.copy(alpha = 0.52f), fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color.White.copy(alpha = 0.34f),
                checkedBorderColor = Color.White.copy(alpha = 0.65f),
                uncheckedThumbColor = Color.White.copy(alpha = 0.58f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.09f),
                uncheckedBorderColor = Color.White.copy(alpha = 0.20f)
            )
        )
    }
}

@Composable
private fun EuthopiarStepperRow(
    title: String,
    subtitle: String,
    value: Int,
    suffix: String,
    min: Int,
    max: Int,
    step: Int,
    controlBg: Color,
    hairline: Color,
    onValue: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color.White.copy(alpha = 0.52f), fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(controlBg)
                .border(1.dp, hairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))
                    .then(rememberSpringTapModifier(onClick = { onValue((value - step).coerceAtLeast(min)) }, scaleDown = 0.84f)),
                contentAlignment = Alignment.Center
            ) { Text("−", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Text("$value$suffix", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))
                    .then(rememberSpringTapModifier(onClick = { onValue((value + step).coerceAtMost(max)) }, scaleDown = 0.84f)),
                contentAlignment = Alignment.Center
            ) { Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun EuthopiarChoiceGrid(
    options: List<String>,
    selected: String,
    accent: Color,
    controlBg: Color,
    hairline: Color,
    labels: Map<String, String> = emptyMap(),
    onSelect: (String) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        options.forEach { option ->
            val active = selected.equals(option, true)
            val bg by animateColorAsState(if (active) Color.White.copy(alpha = 0.22f) else controlBg, tween(180), label = "choiceBg-$option")
            val border by animateColorAsState(if (active) Color.White.copy(alpha = 0.62f) else hairline, tween(180), label = "choiceBorder-$option")
            val borderW by animateDpAsState(if (active) 1.5.dp else 1.dp, tween(160), label = "choiceW-$option")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(bg)
                    .border(borderW, border, RoundedCornerShape(11.dp))
                    .then(rememberSpringTapModifier(onClick = { onSelect(option) }, scaleDown = 0.93f))
                    .padding(vertical = 9.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labels[option] ?: option,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EuthopiarResetPill(label: String, hairline: Color, bg: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, hairline, RoundedCornerShape(50))
            .then(rememberSpringTapModifier(onClick = onClick, scaleDown = 0.96f))
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Refresh, null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EuthopiarApiKeyInput(
    label: String,
    value: String,
    controlBg: Color,
    hairline: Color,
    accent: Color,
    onPaste: () -> Unit,
    onChange: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(controlBg)
                .border(1.dp, hairline, RoundedCornerShape(11.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.Key, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(16.dp))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                cursorBrush = SolidColor(accent),
                textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (value.isEmpty()) Text("Paste API key", color = Color.White.copy(alpha = 0.35f), fontSize = 12.sp)
                    inner()
                }
            )
            Icon(
                Icons.Outlined.ContentPaste, "Paste", tint = accent,
                modifier = Modifier.size(18.dp).clickable { onPaste() }
            )
            Icon(
                if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                "Toggle visibility",
                tint = Color.White.copy(alpha = 0.58f),
                modifier = Modifier.size(18.dp).clickable { visible = !visible }
            )
        }
    }
}

@Composable
private fun StorageLegendRow(label: String, sizeLabel: String, dotColor: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Text(label, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(sizeLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun folderSizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val df = DecimalFormat("0.0")
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${df.format(kb)} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${df.format(mb)} MB"
    return "${df.format(mb / 1024.0)} GB"
}

@Composable
private fun HealthCountChip(label: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProviderCard(
    provider: ProviderConfig,
    enabled: Boolean,
    health: ProviderHealthEntry?,
    isExpanded: Boolean = false,
    isLoadingPlugins: Boolean = false,
    plugins: List<RepoPluginDisplayItem> = emptyList(),
    onToggleExpand: (() -> Unit)? = null,
    onToggle: (Boolean) -> Unit
) {
    val kindColor = when (provider.kind) {
        ProviderKind.NUVIO -> Color(0xFF818CF8)
        ProviderKind.STREMIO -> Color(0xFF34D399)
        ProviderKind.CLOUDSTREAM -> Color(0xFFF59E0B)
        ProviderKind.LIVE -> Color(0xFFFB7185)
    }
    val statusColor = when (health?.status) {
        "online" -> AvoColors.Emerald
        "degraded" -> Color(0xFFF59E0B)
        "checking" -> Color(0xFF38BDF8)
        "offline" -> Color(0xFFF87171)
        else -> Color.White.copy(alpha = 0.45f)
    }
    val statusText = when (health?.status) {
        "online" -> buildString {
            append("Online")
            if (health.latencyMs > 0) append(" · ${health.latencyMs}ms")
            if (health.detail.isNotBlank()) append(" · ${health.detail}")
        }
        "degraded" -> if (health.detail.isNotBlank()) "Slow · ${health.detail}" else "Degraded"
        "checking" -> "Checking..."
        "offline" -> if (health.detail.isNotBlank()) "Offline · ${health.detail}" else "Offline"
        else -> "Ready"
    }
    val noun = if (provider.kind == ProviderKind.NUVIO) "scrapers" else "plugins"
    val displayCount = if (plugins.isNotEmpty()) plugins.size else provider.pluginCount

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0A0A0D))
            .border(1.dp, if (enabled) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .animateContentSize(animationSpec = tween(220))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(provider.name, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(kindColor.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(provider.kind.label, color = kindColor, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("by ${provider.author}", color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Color.White.copy(alpha = 0.34f),
                    checkedBorderColor = Color.White.copy(alpha = 0.65f),
                    uncheckedThumbColor = Color.White.copy(alpha = 0.58f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.09f),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.20f)
                )
            )
        }
        Text(provider.description, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, lineHeight = 16.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                Text(statusText, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            if (onToggleExpand != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                        .clickable { onToggleExpand() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val expandLabel = if (displayCount > 1) "$displayCount $noun" else "View $noun"
                    Text(expandLabel, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Icon(
                        imageVector = if (isExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Hide $noun" else "View $noun",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            } else if (provider.pluginCount > 1) {
                Text("${provider.pluginCount} $noun", color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
            }
        }
        if (isExpanded && onToggleExpand != null) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.09f), thickness = 1.dp)
            when {
                isLoadingPlugins && plugins.isEmpty() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Material3ExpressiveLoader(size = 14.dp, color = kindColor)
                        Text("Loading ${provider.kind.label} $noun...", color = Color.White.copy(alpha = 0.65f), fontSize = 11.5.sp)
                    }
                }
                plugins.isEmpty() -> {
                    Text(
                        "Unable to fetch individual $noun list from this repository right now.",
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        plugins.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.name,
                                        color = Color.White.copy(alpha = if (item.enabled) 0.92f else 0.45f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaParts = (item.languages + item.types).distinct().take(4)
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            color = kindColor.copy(alpha = 0.85f),
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else if (item.description.isNotBlank()) {
                                        Text(
                                            text = item.description,
                                            color = Color.White.copy(alpha = 0.48f),
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (item.enabled) AvoColors.Emerald else Color(0xFFF87171))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
