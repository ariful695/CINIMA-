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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.ariful.euthopiar.BuildConfig
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.DefaultProviders
import com.ariful.euthopiar.data.DownloadedVideo
import com.ariful.euthopiar.data.MediaItem
import com.ariful.euthopiar.data.ProviderConfig
import com.ariful.euthopiar.data.ProviderHealthEntry
import com.ariful.euthopiar.data.ProviderKind
import com.ariful.euthopiar.data.ThemeAccent
import com.ariful.euthopiar.data.ThemeStyle
import com.ariful.euthopiar.data.WatchProgressItem
import com.ariful.euthopiar.ui.components.LandscapeContinueCard
import com.ariful.euthopiar.ui.components.Material3ExpressiveLoader
import com.ariful.euthopiar.ui.components.PosterMediaCard
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: AvoRepository,
    listState: LazyListState,
    currentAccent: ThemeAccent,
    onSelectAccent: (ThemeAccent) -> Unit,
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
    onCheckForUpdate: () -> Unit = {}
) {
    val accent = LocalAccentColor.current
    val settingsContext = LocalContext.current
    val settingPrefs = remember(settingsContext) { com.ariful.euthopiar.data.AppPreferences(settingsContext) }
    var trueBlack by remember { mutableStateOf(settingPrefs.getSettingBoolean("true_black", true)) }
    var reduceMotion by remember { mutableStateOf(settingPrefs.getSettingBoolean("reduce_motion", false)) }
    var smartFailover by remember { mutableStateOf(settingPrefs.getSettingBoolean("smart_failover", true)) }
    var autoSkipIntro by remember { mutableStateOf(settingPrefs.getSettingBoolean("auto_skip_intro", false)) }
    var seekSeconds by remember { mutableStateOf(settingPrefs.getSettingInt("seek_seconds", 10).coerceIn(5, 60)) }
    var subtitleSize by remember { mutableStateOf(settingPrefs.getSettingInt("subtitle_size", 18).coerceIn(12, 32)) }
    var downloadQuality by remember { mutableStateOf(settingPrefs.getDownloadQuality()) }
    var startupPrebufferSeconds by remember { mutableStateOf(settingPrefs.getStartupPrebufferSeconds()) }
    var playerLoadingAnimation by remember { mutableStateOf(settingPrefs.getPlayerLoadingAnimationEnabled()) }
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableStateOf("settings") } // settings | providers | mylist | history
    var settingsCategory by remember { mutableStateOf("Home") }
    var settingsSearch by remember { mutableStateOf("") }
    var serverInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var healthStatus by remember { mutableStateOf<String?>(null) }
    var customNameInput by remember { mutableStateOf("") }
    var customUrlInput by remember { mutableStateOf("") }
    var customKind by remember { mutableStateOf(ProviderKind.STREMIO) }
    var providerSearch by remember { mutableStateOf("") }
    var providerFilter by remember { mutableStateOf("All") }

    val allProviders = remember(customProviders) {
        DefaultProviders.NUVIO_REPOS + DefaultProviders.CLOUDSTREAM_REPOS + DefaultProviders.STREMIO_ADDONS + customProviders
    }
    val providerHealth = remember { mutableStateMapOf<String, ProviderHealthEntry>() }
    var isCheckingProviders by remember { mutableStateOf(false) }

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
            isCheckingProviders = false
        }
    }

    LaunchedEffect(subTab) {
        if (subTab == "providers" && providerHealth.isEmpty()) {
            runProvidersHealthCheck()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(if (trueBlack) Color.Black else AvoColors.BgDark)
            .rubberPageOverscroll(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "settingsHeader") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (subTab == "settings" && settingsCategory != "Home") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF111111)).border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(14.dp))
                                .clickable { settingsCategory = "Home"; settingsSearch = "" },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
                        Text(settingsCategory, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Text(
                        text = if (subTab == "settings") "Settings" else when (subTab) {
                            "providers" -> "Plugins & Scrapers"
                            "mylist" -> "My List"
                            else -> "Watch History"
                        },
                        color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }

                if (subTab == "settings" && settingsCategory == "Home") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)
                            .clip(RoundedCornerShape(18.dp)).background(Color(0xFF111111))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = AvoColors.TextSecondary, modifier = Modifier.size(19.dp))
                        BasicTextField(
                            value = settingsSearch,
                            onValueChange = { settingsSearch = it },
                            singleLine = true,
                            cursorBrush = SolidColor(Color.White),
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (settingsSearch.isEmpty()) Text("Search settings", color = AvoColors.TextMuted, fontSize = 14.sp)
                                inner()
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(54.dp).clip(CircleShape).background(Color(0xFF202020))
                                .border(1.dp, AvoColors.GlassBorderStrong, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text("A", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Cinephile", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("Local viewing profile", color = AvoColors.TextSecondary, fontSize = 12.sp)
                        }
                        Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF171717))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 9.dp)) {
                            Text("Standard", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    SettingsSectionLabel("GENERAL")
                    SettingsDestinationRow("Playback", "Quality, auto-skip, buffer and captions", "▶") { settingsCategory = "Playback" }
                    SettingsDestinationRow("Appearance", "Card scale, top 10 look, long-press sheets", "☷") { settingsCategory = "Appearance" }
                    SettingsSectionLabel("ECOSYSTEM & PLUGINS")
                    SettingsDestinationRow("Integrations", "Stream server and playback integrations", "↔") { settingsCategory = "Integrations" }
                    SettingsDestinationRow("Plugins & Scrapers", "Repositories, sources and live tester", "♧") { subTab = "providers" }
                    SettingsSectionLabel("ADVANCED")
                    SettingsDestinationRow("Storage & cache", "Cache, downloads and configuration", "▤") { settingsCategory = "Storage" }
                    SettingsSectionLabel("ABOUT")
                    SettingsDestinationRow("Application Updates", "Check for updates and release channel", "⇩") { settingsCategory = "Updates" }
                    SettingsDestinationRow("About Euthopiar", "Build info, licenses and project links", "ⓘ") { settingsCategory = "About" }
                }


            }
        }

        if (subTab == "settings" && settingsCategory == "Storage") {
            item(key = "storagePage") {
                val storageContext = LocalContext.current
                var cacheBytes by remember { mutableLongStateOf(storageContext.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) }
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("STORAGE", color = AvoColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text("App cache", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Temporary files: ${cacheBytes / (1024 * 1024)} MB", color = AvoColors.TextSecondary, fontSize = 13.sp)
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF171717)).border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(14.dp)).clickable {
                        storageContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                        cacheBytes = 0L
                    }.padding(15.dp), contentAlignment = Alignment.Center) {
                        Text("Clear app cache", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Downloaded media and app data are kept separate and will not be deleted by clearing cache.", color = AvoColors.TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("Offline downloads", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (downloadedVideos.isEmpty()) {
                        Text("No offline videos yet. Use the download icon beside a direct source to save one.", color = AvoColors.TextSecondary, fontSize = 13.sp)
                    } else {
                        downloadedVideos.forEach { video ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AvoColors.TileDark)
                                    .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(14.dp))
                                    .padding(13.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(video.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = if (video.mediaType == com.ariful.euthopiar.data.MediaType.TV) "S${video.seasonNumber ?: 1} · E${video.episodeNumber ?: 1} · ${video.quality}" else video.quality,
                                    color = AvoColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(LocalAccentColor.current)
                                            .clickable { onPlayDownloadedVideo(video) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("Play offline", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .clickable { onRemoveDownloadedVideo(video) }
                                            .padding(horizontal = 15.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("Delete", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (subTab == "settings" && settingsCategory == "About") {
            item(key = "aboutPage") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("EUTHOPIAR", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Native Android entertainment app", color = AvoColors.TextSecondary, fontSize = 13.sp)
                    Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = AvoColors.TextMuted, fontSize = 12.sp)
                    Text("Open-source components and third-party provider licenses remain subject to their respective terms.", color = AvoColors.TextMuted, fontSize = 12.sp)
                }
            }
        }

        if (subTab == "providers") {
            item(key = "providersHealthBanner") {
                val onlineCount = providerHealth.values.count { it.status == "online" }
                val degradedCount = providerHealth.values.count { it.status == "degraded" }
                val offlineCount = providerHealth.values.count { it.status == "offline" }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Stream Providers & Health", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                "${allProviders.size - disabledProviderIds.size} of ${allProviders.size} active",
                                color = AvoColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent)
                                .clickable { runProvidersHealthCheck() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isCheckingProviders) {
                                Material3ExpressiveLoader(size = 16.dp, color = Color.White)
                            } else {
                                Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                            Text(if (isCheckingProviders) "Checking..." else "Check Health", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthCountChip("Online: $onlineCount", AvoColors.Emerald, Modifier.weight(1f))
                        HealthCountChip("Slow: $degradedCount", Color(0xFFF59E0B), Modifier.weight(1f))
                        HealthCountChip("Offline: $offlineCount", Color(0xFFF87171), Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x2210B981))
                            .border(1.dp, AvoColors.Emerald.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .clickable { onEnableAllProviders() }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Translate, null, tint = AvoColors.Emerald, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Activate All Hindi, Bengali, English & Anime Providers",
                            color = AvoColors.Emerald,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            item(key = "addCustomProviderCard") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Install Custom Repo / Addon", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ProviderKind.STREMIO to "Stremio",
                            ProviderKind.NUVIO to "Nuvio",
                            ProviderKind.CLOUDSTREAM to "CloudStream"
                        ).forEach { (k, lbl) ->
                            val active = customKind == k
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) accent else Color.White.copy(alpha = 0.06f))
                                    .clickable { customKind = k }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF090D16))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (customNameInput.isEmpty()) {
                            Text("Name (e.g. Hindi / Bengali / English Addon)", color = AvoColors.TextMuted, fontSize = 12.5.sp)
                        }
                        BasicTextField(
                            value = customNameInput,
                            onValueChange = { customNameInput = it },
                            singleLine = true,
                            cursorBrush = SolidColor(accent),
                            textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF090D16))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (customUrlInput.isEmpty()) {
                            Text(
                                text = when (customKind) {
                                    ProviderKind.CLOUDSTREAM -> "Repo URL (https://.../repo.json or CS.json)"
                                    else -> "Manifest URL (https://.../manifest.json)"
                                },
                                color = AvoColors.TextMuted,
                                fontSize = 12.5.sp
                            )
                        }
                        BasicTextField(
                            value = customUrlInput,
                            onValueChange = { customUrlInput = it },
                            singleLine = true,
                            cursorBrush = SolidColor(accent),
                            textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent)
                            .clickable {
                                if (customUrlInput.trim().startsWith("http", ignoreCase = true)) {
                                    onAddCustomProvider(customNameInput, customUrlInput, customKind)
                                    customNameInput = ""
                                    customUrlInput = ""
                                }
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Install Provider", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item(key = "providerFilterBar") {
                val filterOptions = remember(allProviders) {
                    listOf(
                        "All" to allProviders.size,
                        "Nuvio" to DefaultProviders.NUVIO_REPOS.size,
                        "CloudStream" to DefaultProviders.CLOUDSTREAM_REPOS.size,
                        "Stremio" to DefaultProviders.STREMIO_ADDONS.size,
                        "Hindi & Bengali" to allProviders.count { it.category.equals("Hindi & Regional", true) || it.category.equals("Hindi & Bengali", true) },
                        "Anime" to allProviders.count { it.category.equals("Anime", true) },
                        "Live TV" to allProviders.count { it.category.contains("Live", true) || it.kind == ProviderKind.LIVE }
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0E1320))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = AvoColors.TextSecondary, modifier = Modifier.size(17.dp))
                        BasicTextField(
                            value = providerSearch,
                            onValueChange = { providerSearch = it },
                            singleLine = true,
                            cursorBrush = SolidColor(accent),
                            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (providerSearch.isEmpty()) {
                                    Text(
                                        "Filter ${allProviders.size} repos & addons (e.g. BanglaPlex, Vega, Torrentio)...",
                                        color = AvoColors.TextMuted,
                                        fontSize = 12.5.sp
                                    )
                                }
                                inner()
                            }
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filterOptions, key = { it.first }) { (label, count) ->
                            val active = providerFilter == label
                            val tapMod = rememberSpringTapModifier(onClick = { providerFilter = label }, scaleDown = 0.95f)
                            Box(
                                modifier = Modifier
                                    .then(tapMod)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (active) accent else AvoColors.TileDark)
                                    .border(
                                        1.dp,
                                        if (active) Color.White.copy(alpha = 0.45f) else AvoColors.GlassBorder,
                                        RoundedCornerShape(50)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "$label ($count)",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            val qTrim = providerSearch.trim().lowercase()
            fun matchesFilter(p: ProviderConfig): Boolean {
                val catOk = when (providerFilter) {
                    "All" -> true
                    "Nuvio" -> p.kind == ProviderKind.NUVIO
                    "CloudStream" -> p.kind == ProviderKind.CLOUDSTREAM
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

            val filteredCustom = customProviders.filter(::matchesFilter)
            val filteredNuvio = DefaultProviders.NUVIO_REPOS.filter(::matchesFilter)
            val filteredCloudStream = DefaultProviders.CLOUDSTREAM_REPOS.filter(::matchesFilter)
            val filteredStremio = DefaultProviders.STREMIO_ADDONS.filter(::matchesFilter)

            if (filteredCustom.isNotEmpty()) {
                item(key = "customGroupLabel") {
                    Text(
                        text = "Custom Installed Providers (${filteredCustom.size})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                items(filteredCustom, key = { it.id }) { p ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ProviderCard(
                            provider = p,
                            enabled = !disabledProviderIds.contains(p.id),
                            health = providerHealth[p.id],
                            onToggle = { enabled -> onToggleProvider(p.id, enabled) }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x26EF4444))
                                    .clickable { onRemoveCustomProvider(p.id) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(14.dp))
                                Text("Remove", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (filteredNuvio.isNotEmpty()) {
                item(key = "nuvioGroupLabel") {
                    Text(
                        text = "Nuvio Scraper Repositories (${filteredNuvio.size})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                items(filteredNuvio, key = { it.id }) { p ->
                    ProviderCard(
                        provider = p,
                        enabled = !disabledProviderIds.contains(p.id),
                        health = providerHealth[p.id],
                        onToggle = { enabled -> onToggleProvider(p.id, enabled) }
                    )
                }
            }

            if (filteredCloudStream.isNotEmpty()) {
                item(key = "cloudstreamGroupLabel") {
                    Text(
                        text = "CloudStream Hindi, Bengali & Anime Repos (${filteredCloudStream.size})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                items(filteredCloudStream, key = { it.id }) { p ->
                    ProviderCard(
                        provider = p,
                        enabled = !disabledProviderIds.contains(p.id),
                        health = providerHealth[p.id],
                        onToggle = { enabled -> onToggleProvider(p.id, enabled) }
                    )
                }
            }

            if (filteredStremio.isNotEmpty()) {
                item(key = "stremioGroupLabel") {
                    Text(
                        text = "Stremio, Anime & Live Addons (${filteredStremio.size})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                items(filteredStremio, key = { it.id }) { p ->
                    ProviderCard(
                        provider = p,
                        enabled = !disabledProviderIds.contains(p.id),
                        health = providerHealth[p.id],
                        onToggle = { enabled -> onToggleProvider(p.id, enabled) }
                    )
                }
            }

            if (filteredCustom.isEmpty() && filteredNuvio.isEmpty() && filteredCloudStream.isEmpty() && filteredStremio.isEmpty()) {
                item(key = "emptyProviderSearch") {
                    Text(
                        text = "No providers match your current search or filter.",
                        color = AvoColors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        } else if (subTab == "mylist") {
            if (watchlist.isEmpty()) {
                item(key = "emptyWl") {
                    Text(
                        text = "Your My List is empty. Tap the bookmark icon on any movie or series to save it.",
                        color = AvoColors.TextSecondary,
                        fontSize = 13.5.sp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                item(key = "wlRow") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(watchlist, key = { "wl-${it.mediaType.value}-${it.id}" }) { item ->
                            PosterMediaCard(
                                item = item,
                                isInWatchlist = true,
                                onCardClick = { onOpenDetails(item) },
                                onQuickPlay = { onQuickPlay(item) },
                                onToggleWatchlist = { onToggleWatchlist(item) }
                            )
                        }
                    }
                }
            }
        } else if (subTab == "history") {
            if (continueWatching.isEmpty()) {
                item(key = "emptyHist") {
                    Text(
                        text = "No watch history yet.",
                        color = AvoColors.TextSecondary,
                        fontSize = 13.5.sp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                item(key = "histActions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x28E50914))
                                .clickable { onClearHistory() }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                            Text("Clear All", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                item(key = "histList") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(continueWatching, key = { it.key }) { progress ->
                            LandscapeContinueCard(
                                progress = progress,
                                onResume = { onResumeProgress(progress) },
                                onRemove = { onRemoveProgress(progress.key) }
                            )
                        }
                    }
                }
            }
        } else {
            // Theme Accent Card
            if (settingsCategory == "Appearance" && (settingsSearch.isBlank() || "theme accent appearance color".contains(settingsSearch.trim(), ignoreCase = true))) {
            item(key = "themeCard") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, null, tint = accent, modifier = Modifier.size(19.dp))
                        Text("Theme Accent", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ThemeAccent.entries.forEach { entry ->
                            val selected = entry == currentAccent
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) entry.color.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
                                    .border(1.2.dp, if (selected) entry.color else AvoColors.GlassBorder, RoundedCornerShape(12.dp))
                                    .clickable { onSelectAccent(entry) }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(entry.color)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = entry.key.replaceFirstChar { it.uppercase() },
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
            }


            // App-wide UI theme styles: shape, typography and surface hierarchy.
            if (settingsCategory == "Appearance" && (settingsSearch.isBlank() || "app theme style appearance".contains(settingsSearch.trim(), ignoreCase = true))) {
            item(key = "themeStyleCard") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, null, tint = accent, modifier = Modifier.size(19.dp))
                        Text("App Theme Style", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("Changes component shapes, typography, surface depth and overall layout feel — not only the accent colour.",
                        color = AvoColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                    ThemeStyle.entries.forEach { style ->
                        val selected = currentThemeStyle == style
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(if (style == ThemeStyle.GLASS) 18.dp else 12.dp))
                                .background(if (selected) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.035f))
                                .border(1.dp, if (selected) accent else AvoColors.GlassBorder,
                                    RoundedCornerShape(if (style == ThemeStyle.GLASS) 18.dp else 12.dp))
                                .clickable { onSelectThemeStyle(style) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(if (style == ThemeStyle.GLASS) 12.dp else 7.dp))
                                    .background(when (style) {
                                        ThemeStyle.MATERIAL3 -> Color(0xFF5865A8)
                                        ThemeStyle.AMOLED -> Color.Black
                                        ThemeStyle.GLASS -> Color(0xFF6973A8)
                                        ThemeStyle.CINEMATIC -> Color(0xFF272B38)
                                    })
                                    .border(1.dp, Color.White.copy(alpha = 0.28f),
                                        RoundedCornerShape(if (style == ThemeStyle.GLASS) 12.dp else 7.dp))
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(style.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(style.description, color = AvoColors.TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
                            }
                            if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = accent, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
            }


            // Playback Quality & Buffer Card
            if (settingsCategory == "Playback" && (settingsSearch.isBlank() || "playback quality buffer video".contains(settingsSearch.trim(), ignoreCase = true))) {
            item(key = "playbackCard") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Speed, null, tint = accent, modifier = Modifier.size(19.dp))
                        Text("ExoPlayer Quality & Buffer", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Auto", "4K", "1080p", "720p").forEach { q ->
                            val active = preferredQuality == q
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) accent else Color.White.copy(alpha = 0.06f))
                                    .clickable { onSelectQuality(q) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(q, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text("Cache Buffer Size: ${bufferMb} MB", color = AvoColors.TextSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(25, 50, 75, 100).forEach { mb ->
                            val active = bufferMb == mb
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) Color.White else Color.White.copy(alpha = 0.06f))
                                    .clickable { onSelectBufferMb(mb) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${mb}MB",
                                    color = if (active) Color(0xFF020617) else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
            }


            // Stream Backend URL Configuration
            if (settingsCategory == "Integrations" && (settingsSearch.isBlank() || "stream aggregator server integrations".contains(settingsSearch.trim(), ignoreCase = true))) {
            item(key = "serverCard") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CloudDone, null, tint = AvoColors.Emerald, modifier = Modifier.size(19.dp))
                        Text("Stream Aggregator Server", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF090D16))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(12.dp))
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
                                .background(accent)
                                .clickable {
                                    onSaveServerUrl(serverInput)
                                    healthStatus = "Saved server URL"
                                }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Save Server", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.1f))
                                .clickable {
                                    scope.launch {
                                        healthStatus = "Testing..."
                                        val (ok, ms) = repository.testServerHealth(serverInput)
                                        healthStatus = if (ok) "Online (${ms}ms)" else "Unreachable"
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Test", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (!healthStatus.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = AvoColors.Emerald, modifier = Modifier.size(15.dp))
                            Text(healthStatus!!, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        }
                    }
                }
            }
            }


            // App Version & Manual Update Check
            if (settingsCategory == "Updates" && (settingsSearch.isBlank() || "app updates application update about".contains(settingsSearch.trim(), ignoreCase = true))) {
            item(key = "appUpdateCard") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AvoColors.TileDark)
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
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
                            Icon(Icons.Rounded.SystemUpdate, null, tint = accent, modifier = Modifier.size(19.dp))
                            Column {
                                Text("App Updates", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "AVOPLAY v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                    color = AvoColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .clickable(enabled = !isCheckingUpdate) { onCheckForUpdate() }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isCheckingUpdate) {
                            Material3ExpressiveLoader(
                                size = 18.dp,
                                color = Color(0xFF050609)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Checking for Updates...", color = Color(0xFF050609), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("Check for Updates", color = Color(0xFF050609), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            }


            // Functional controls mirrored from the supplied Appearance reference.
            if (subTab == "settings" && settingsCategory == "Appearance") {
                item(key = "referenceAppearanceControls") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(18.dp)).background(Color(0xFF090909))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("CARDS & MICRO-INTERACTIONS", color = AvoColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        PreferenceSwitchRow("Reduce motion", "Disables spring-style tap scaling in this settings interface", reduceMotion) {
                            reduceMotion = it; settingPrefs.setSettingBoolean("reduce_motion", it)
                        }
                        PreferenceSwitchRow("AMOLED true black", "Use pure #000000 surfaces to reduce display power on AMOLED screens", trueBlack) {
                            trueBlack = it; settingPrefs.setSettingBoolean("true_black", it); onSelectThemeStyle(if (it) ThemeStyle.AMOLED else ThemeStyle.CINEMATIC)
                        }
                    }
                }
            }

            // Playback controls use the same persisted preferences read by NativePlayerActivity.
            if (subTab == "settings" && settingsCategory == "Playback") {
                item(key = "referencePlaybackControls") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(18.dp)).background(Color(0xFF090909))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(18.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("CONTROLS & AUTOMATIONS", color = AvoColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        PreferenceSwitchRow("Smart stream failover", "Try the next compatible server when the current stream fails", smartFailover) {
                            smartFailover = it; settingPrefs.setSettingBoolean("smart_failover", it)
                        }
                        PreferenceSwitchRow("Auto-skip intro", "Show the skip-intro action during supported episodic playback", autoSkipIntro) {
                            autoSkipIntro = it; settingPrefs.setSettingBoolean("auto_skip_intro", it)
                        }
                        PreferenceStepperRow("Seek interval", "Double-tap forward / rewind interval", seekSeconds, "s", 5, 60, 5) {
                            seekSeconds = it; settingPrefs.setSettingInt("seek_seconds", it)
                        }
                        Text("PLAYER STARTUP", color = AvoColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.padding(top = 12.dp))
                        PreferenceStepperRow("Startup prebuffer", "Wait for a larger initial buffer before playing", startupPrebufferSeconds, "s", 2, 15, 1) {
                            startupPrebufferSeconds = it
                            settingPrefs.setStartupPrebufferSeconds(it)
                        }
                        PreferenceSwitchRow("Animated loading overlay", "Show the Euthopiar-style pulsing loading indicator while buffering", playerLoadingAnimation) {
                            playerLoadingAnimation = it
                            settingPrefs.setPlayerLoadingAnimationEnabled(it)
                        }
                        Text("OFFLINE DOWNLOADS", color = AvoColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.padding(top = 12.dp))
                        Text("Download quality", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                        Text("Choose the preferred quality when saving direct video sources for offline viewing", color = AvoColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 15.sp)
                        PreferenceChoiceRow(
                            options = listOf("Auto", "480p", "720p", "1080p"),
                            selected = downloadQuality,
                            onSelect = {
                                downloadQuality = it
                                settingPrefs.setDownloadQuality(it)
                            }
                        )
                        PreferenceChoiceRow(
                            options = listOf("360p", "4K"),
                            selected = downloadQuality,
                            onSelect = {
                                downloadQuality = it
                                settingPrefs.setDownloadQuality(it)
                            }
                        )
                        Text("SUBTITLES & CAPTIONS", color = AvoColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.padding(top = 12.dp))
                        PreferenceStepperRow("Caption font size", "Display scale for dialogue text", subtitleSize, "sp", 12, 32, 2) {
                            subtitleSize = it; settingPrefs.setSettingInt("subtitle_size", it)
                        }
                    }
                }
            }

        }
    }
}


@Composable
private fun PreferenceSwitchRow(title: String, description: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = AvoColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Switch(checked = checked, onCheckedChange = onChecked, colors = SwitchDefaults.colors(
            checkedThumbColor = Color(0xFF111111), checkedTrackColor = Color.White,
            uncheckedThumbColor = Color(0xFF999999), uncheckedTrackColor = Color(0xFF202020)
        ))
    }
}

@Composable
private fun PreferenceStepperRow(title: String, description: String, value: Int, suffix: String, min: Int, max: Int, step: Int, onValue: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = AvoColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Row(
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF111111))
                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("−", color = Color.White, fontSize = 18.sp, modifier = Modifier.clickable { onValue((value - step).coerceAtLeast(min)) })
            Text("$value$suffix", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("+", color = Color.White, fontSize = 18.sp, modifier = Modifier.clickable { onValue((value + step).coerceAtMost(max)) })
        }
    }
}


@Composable
private fun PreferenceChoiceRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val active = selected == option
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                    .background(if (active) Color.White else Color(0xFF111111))
                    .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(13.dp))
                    .clickable { onSelect(option) }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(option, color = if (active) Color.Black else Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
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
    onToggle: (Boolean) -> Unit
) {
    val accent = LocalAccentColor.current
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
        else -> AvoColors.TextMuted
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AvoColors.TileDark)
            .border(1.dp, if (enabled) AvoColors.GlassBorderStrong else AvoColors.GlassBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = provider.name,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(kindColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(provider.kind.label, color = kindColor, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("by ${provider.author}", color = AvoColors.TextMuted, fontSize = 11.sp)
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent,
                    uncheckedThumbColor = Color(0xFF94A3B8),
                    uncheckedTrackColor = Color(0xFF1E293B)
                )
            )
        }

        Text(
            text = provider.description,
            color = AvoColors.TextSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(statusText, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            if (provider.pluginCount > 1) {
                Text("${provider.pluginCount} plugins", color = AvoColors.TextMuted, fontSize = 11.sp)
            }
        }
    }
}

 
@Composable
private fun SettingsSectionLabel(label: String) {
    Text(label, color = AvoColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp))
}

@Composable
private fun SettingsDestinationRow(title: String, subtitle: String, iconText: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)
            .clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF151515))
            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
            Text(iconText, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = AvoColors.TextSecondary, fontSize = 12.sp)
        }
        Text("›", color = AvoColors.TextMuted, fontSize = 24.sp)
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(AvoColors.GlassBorder))
}
