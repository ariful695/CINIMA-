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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.data.SubtitleTrack
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerPickerSheet(
    target: ServerPickerTarget,
    repository: AvoRepository,
    preferredQuality: String,
    onSelectStream: (StreamSource, List<StreamSource>, List<SubtitleTrack>) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sources by remember(target) { mutableStateOf<List<StreamSource>>(emptyList()) }
    var subtitles by remember(target) { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var isFastLoading by remember(target) { mutableStateOf(true) }
    var isFullScanning by remember(target) { mutableStateOf(true) }
    var selectedLanguage by remember(target) { mutableStateOf("All") }
    var activeTypeFilter by remember(target) { mutableStateOf("All") } // All | Instant | P2P | 1080p / 4K | Verified
    var refreshSeed by remember(target) { mutableIntStateOf(0) }

    LaunchedEffect(target, refreshSeed) {
        isFastLoading = true
        isFullScanning = true
        sources = emptyList()
        subtitles = emptyList()

        try {
            repository.resolveStreamsProgressive(target).collect { batch ->
                if (batch.sources.isNotEmpty() || batch.subtitles.isNotEmpty()) {
                    sources = sortSourcesByPreference(batch.sources, preferredQuality)
                    subtitles = batch.subtitles
                    isFastLoading = false
                }
            }
        } catch (_: Exception) {
        }
        isFastLoading = false
        isFullScanning = false
    }

    val languageCounts = remember(sources) {
        val counts = linkedMapOf<String, Int>()
        val tags = listOf("Hindi", "English", "Dual Audio", "Tamil", "Telugu", "Bengali", "Japanese", "Korean", "Original")
        tags.forEach { tag ->
            val count = sources.count { s ->
                when (tag) {
                    "Hindi" -> s.audioLanguage.contains("Hindi", true) || s.label.contains("Hindi", true)
                    "Dual Audio" -> s.audioLanguage.contains("Dual", true) || s.audioLanguage.contains("/", true) || s.label.contains("Dual Audio", true)
                    else -> s.audioLanguage.contains(tag, true)
                }
            }
            if (count > 0) counts[tag] = count
        }
        counts
    }

    val filteredSources = remember(sources, selectedLanguage, activeTypeFilter) {
        sources.filter { src ->
            val langOk = when (selectedLanguage) {
                "All" -> true
                "Hindi" -> src.audioLanguage.contains("Hindi", true) || src.label.contains("Hindi", true)
                "Dual Audio" -> src.audioLanguage.contains("Dual", true) || src.audioLanguage.contains("/", true) || src.label.contains("Dual Audio", true)
                else -> src.audioLanguage.contains(selectedLanguage, true)
            }
            val isP2P = src.isP2P || src.url.contains("/api/torrent/stream", true)
            val typeOk = when (activeTypeFilter) {
                "Instant" -> !isP2P
                "P2P" -> isP2P
                "1080p / 4K" -> src.quality.contains("1080", true) || src.quality.contains("4K", true) || src.quality.contains("2160", true)
                "Verified" -> src.isVerified
                else -> true
            }
            langOk && typeOk
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A0D16),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Website-Style Header with Poster + SELECT AUDIO & QUALITY Badge + Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val posterUrl = AvoRepository.tmdbImageUrl(target.item.posterPath, "w185")
                Box(
                    modifier = Modifier
                        .width(50.dp)
                        .height(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF151B2B))
                        .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(10.dp))
                ) {
                    if (!posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(posterUrl).crossfade(true).build(),
                            contentDescription = target.item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "SELECT AUDIO & QUALITY",
                        color = AvoColors.Emerald,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = target.item.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subLabel = if (target.item.mediaType == MediaType.TV) {
                        buildString {
                            append("Season ${target.seasonNumber ?: 1} · Episode ${target.episodeNumber ?: 1}")
                            if (!target.episodeTitle.isNullOrBlank()) append(" — ${target.episodeTitle}")
                        }
                    } else {
                        "${target.item.releaseDate.take(4).ifBlank { "Movie" }} · Tap any server to play"
                    }
                    Text(
                        text = subLabel,
                        color = AvoColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { refreshSeed++ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                }
            }

            // Dynamic Audio Language Filter Pills
            if (languageCounts.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    item(key = "lang-all") {
                        val active = selectedLanguage == "All"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Color(0xFF2563EB) else AvoColors.TileDark)
                                .border(1.dp, if (active) Color(0xFF60A5FA) else AvoColors.GlassBorder, RoundedCornerShape(50))
                                .clickable { selectedLanguage = "All" }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("All Audio (${sources.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    items(languageCounts.entries.toList(), key = { "lang-${it.key}" }) { (lang, count) ->
                        val active = selectedLanguage == lang
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Color(0xFF2563EB) else AvoColors.TileDark)
                                .border(1.dp, if (active) Color(0xFF60A5FA) else AvoColors.GlassBorder, RoundedCornerShape(50))
                                .clickable { selectedLanguage = lang }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("$lang ($count)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Stream Type & Quality Pills
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("All", "Instant", "P2P", "1080p / 4K", "Verified")) { filter ->
                    val active = activeTypeFilter == filter
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) Color.White else AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(10.dp))
                            .clickable { activeTypeFilter = filter }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = filter,
                            color = if (active) Color(0xFF020617) else Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Scan Progress & Subtitles Indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isFastLoading || isFullScanning) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (sources.isEmpty()) "Searching Hindi, Nuvio & Stremio servers..." else "Scanning extra & P2P indexers...",
                            color = AvoColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    } else {
                        Text(
                            text = "${filteredSources.size} server${if (filteredSources.size == 1) "" else "s"} ready",
                            color = AvoColors.Emerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (subtitles.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Subtitles, null, tint = AvoColors.TextSecondary, modifier = Modifier.size(14.dp))
                        Text(
                            text = "${subtitles.size} subs",
                            color = AvoColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            // Server List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                if (isFastLoading && sources.isEmpty()) {
                    items(4) {
                        ShimmerBox(modifier = Modifier.fillMaxWidth().height(72.dp))
                    }
                } else if (filteredSources.isEmpty() && !isFullScanning) {
                    item(key = "noServers") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(AvoColors.TileDark)
                                .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No matching streams found right now.",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Check Settings -> Providers to ensure Hindi & P2P providers are enabled.",
                                color = AvoColors.TextSecondary,
                                fontSize = 12.sp
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accent)
                                    .clickable {
                                        selectedLanguage = "All"
                                        activeTypeFilter = "All"
                                        refreshSeed++
                                    }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Text("Retry All Providers", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    items(filteredSources, key = { "${it.id}-${it.url}-${it.audioLanguage}" }) { src ->
                        ServerSourceCard(
                            source = src,
                            onClick = { onSelectStream(src, filteredSources.ifEmpty { sources }, subtitles) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSourceCard(
    source: StreamSource,
    onClick: () -> Unit
) {
    val accent = LocalAccentColor.current
    val tapMod = rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f)
    val isP2P = source.isP2P || source.url.contains("/api/torrent/stream", true)
    val qColor = when {
        source.quality.contains("4K", true) || source.quality.contains("2160", true) -> Color(0xFFF59E0B)
        source.quality.contains("1080", true) -> AvoColors.Emerald
        else -> Color(0xFF38BDF8)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(tapMod)
            .clip(RoundedCornerShape(15.dp))
            .background(AvoColors.TileDark)
            .border(
                1.dp,
                if (isP2P) Color(0x458B5CF6) else AvoColors.GlassBorder,
                RoundedCornerShape(15.dp)
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(qColor.copy(alpha = 0.16f))
                .border(1.dp, qColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = source.quality.uppercase().take(6),
                color = qColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = source.label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (source.isVerified) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Verified",
                        tint = AvoColors.Emerald,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Instant Direct vs P2P Torrent Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (isP2P) Color(0x288B5CF6) else Color(0x2210B981))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isP2P) Icons.Rounded.CloudDownload else Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = if (isP2P) Color(0xFFC4B5FD) else AvoColors.Emerald,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = if (isP2P) "P2P" else source.format.uppercase(),
                        color = if (isP2P) Color(0xFFC4B5FD) else AvoColors.Emerald,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Text(
                    text = source.providerName,
                    color = AvoColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (source.audioLanguage.isNotBlank() && source.audioLanguage != "Original") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Rounded.Language, null, tint = Color(0xFF93C5FD), modifier = Modifier.size(11.dp))
                        Text(source.audioLanguage, color = Color(0xFF93C5FD), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if ((source.seeders ?: 0) > 0) {
                    Text("${source.seeders} seeds", color = Color(0xFF86EFAC), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
                if (!source.sizeLabel.isNullOrBlank()) {
                    Text(source.sizeLabel, color = AvoColors.TextMuted, fontSize = 10.sp)
                }
            }
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.PlayArrow, "Play Stream", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

private fun sortSourcesByPreference(
    sources: List<StreamSource>,
    preferredQuality: String
): List<StreamSource> {
    return sources.sortedByDescending { src ->
        val isP2P = src.isP2P || src.url.contains("/api/torrent/stream", true)
        val isHls = src.format.equals("hls", true) || src.url.contains(".m3u8", true)
        val isRemux = src.url.contains("remux=1", true)
        val matchesPref = !preferredQuality.equals("Auto", true) && (
            src.quality.contains(preferredQuality, true) ||
                (preferredQuality == "4K" && src.quality.contains("2160", true))
            )
        (if (matchesPref) 300 else 0) +
            (if (!isP2P) 160 else 0) +
            (if (src.isVerified) 80 else 0) +
            (if (isHls) 50 else 0) +
            (if (isRemux) -25 else 0) +
            (if (src.audioLanguage.contains("Hindi", true)) 45 else 0) +
            (if (src.audioLanguage.contains("Dual", true) || src.audioLanguage.contains("/", true)) 15 else 0) +
            ((src.seeders ?: 0).coerceAtMost(200) / 8) +
            when {
                src.quality.contains("1080", true) -> 20
                src.quality.contains("4K", true) || src.quality.contains("2160", true) -> 18
                src.quality.contains("720", true) -> 12
                else -> 4
            }
    }
}
