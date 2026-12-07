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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariful.euthopiar.data.AvoRepository
import com.ariful.euthopiar.data.MediaType
import com.ariful.euthopiar.data.ServerPickerTarget
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.data.SubtitleTrack
import com.ariful.euthopiar.ui.components.ShimmerBox
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sources by remember(target) { mutableStateOf<List<StreamSource>>(emptyList()) }
    var subtitles by remember(target) { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var isFastLoading by remember(target) { mutableStateOf(true) }
    var isFullScanning by remember(target) { mutableStateOf(true) }
    var activeFilter by remember(target) { mutableStateOf("All") }
    var refreshSeed by remember(target) { mutableIntStateOf(0) }

    LaunchedEffect(target, refreshSeed) {
        isFastLoading = true
        isFullScanning = true
        sources = emptyList()
        subtitles = emptyList()

        coroutineScope {
            val fastDef = async { repository.resolveStreams(target, laneFastOnly = true) }
            val fullDef = async { repository.resolveStreams(target, laneFastOnly = false) }

            val fastRes = fastDef.await()
            if (fastRes.sources.isNotEmpty() || fastRes.subtitles.isNotEmpty()) {
                sources = sortSourcesByPreference(fastRes.sources, preferredQuality)
                subtitles = fastRes.subtitles
            }
            isFastLoading = false

            val fullRes = fullDef.await()
            val mergedSources = (sources + fullRes.sources).distinctBy { it.url }
            val mergedSubs = (subtitles + fullRes.subtitles).distinctBy { it.url }
            sources = sortSourcesByPreference(mergedSources, preferredQuality)
            subtitles = mergedSubs
            isFullScanning = false
        }
    }

    val filteredSources = remember(sources, activeFilter) {
        when (activeFilter) {
            "HLS Direct" -> sources.filter { it.format.equals("hls", true) || it.url.contains(".m3u8", true) }
            "1080p / 4K" -> sources.filter {
                it.quality.contains("1080", true) || it.quality.contains("4K", true) || it.quality.contains("2160", true)
            }
            "Verified" -> sources.filter { it.isVerified }
            else -> sources
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0B0E16),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Title & Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.item.title,
                        color = Color.White,
                        fontSize = 18.sp,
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
                        "${target.item.releaseDate.take(4).ifBlank { "Feature Film" }} · Select Stream Server"
                    }
                    Text(
                        text = subLabel,
                        color = AvoColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { refreshSeed++ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Filter Pills
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "HLS Direct", "1080p / 4K", "Verified")) { filter ->
                    val active = activeFilter == filter
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) Color.White else AvoColors.TileDark)
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(50))
                            .clickable { activeFilter = filter }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = filter,
                            color = if (active) Color(0xFF020617) else Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Status / Subtitle Count Row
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
                            text = if (sources.isEmpty()) "Resolving fastest servers..." else "Scanning extra providers...",
                            color = AvoColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    } else {
                        Text(
                            text = "${filteredSources.size} stream${if (filteredSources.size == 1) "" else "s"} ready",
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
                    .heightIn(min = 180.dp, max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                if (isFastLoading && sources.isEmpty()) {
                    items(4) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(70.dp)
                        )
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
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accent)
                                    .clickable {
                                        activeFilter = "All"
                                        refreshSeed++
                                    }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) {
                                Text("Retry Providers", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    items(filteredSources, key = { "${it.id}-${it.url}" }) { src ->
                        ServerSourceCard(
                            source = src,
                            onClick = { onSelectStream(src, sources, subtitles) }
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
            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(15.dp))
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

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = source.label,
                    color = Color.White,
                    fontSize = 13.5.sp,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = source.providerName,
                    color = AvoColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = source.format.uppercase(),
                    color = Color(0xFFCBD5E1),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (source.audioLanguage.isNotBlank() && source.audioLanguage != "Original") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Rounded.Language, null, tint = AvoColors.TextMuted, modifier = Modifier.size(11.dp))
                        Text(source.audioLanguage, color = Color(0xFF93C5FD), fontSize = 10.5.sp)
                    }
                }
                if (!source.sizeLabel.isNullOrBlank()) {
                    Text(source.sizeLabel, color = AvoColors.TextMuted, fontSize = 10.5.sp)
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
    if (preferredQuality.equals("Auto", ignoreCase = true)) {
        return sources.sortedByDescending {
            (if (it.isVerified) 20 else 0) +
                (if (it.format.equals("hls", true) || it.url.contains(".m3u8", true)) 10 else 0) +
                when {
                    it.quality.contains("1080", true) -> 6
                    it.quality.contains("4K", true) || it.quality.contains("2160", true) -> 5
                    it.quality.contains("720", true) -> 4
                    else -> 1
                }
        }
    }
    return sources.sortedByDescending {
        val matchesPref = it.quality.contains(preferredQuality, ignoreCase = true) ||
            (preferredQuality == "4K" && it.quality.contains("2160", ignoreCase = true))
        (if (matchesPref) 100 else 0) + (if (it.isVerified) 20 else 0)
    }
}
