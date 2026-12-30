package com.ariful.euthopiar.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ariful.euthopiar.data.StreamSource
import com.ariful.euthopiar.downloads.DownloadVariant
import com.ariful.euthopiar.downloads.formatByteSize
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class DownloadQualityCandidate(
    val id: String,
    val label: String,
    val qualityTag: String,
    val detail: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val selectedVariantId: String? = null,
    val selectedVariantLabel: String = "",
    val sizeBytes: Long = -1L,
    val qualityRank: Int = 0,
    val isRecommended: Boolean = false
)

fun isDownloadableHttpUrl(url: String, isP2P: Boolean = false): Boolean {
    val clean = url.trim()
    if (clean.isBlank()) return false
    if (clean.contains("/embed", true)) return false
    if (clean.contains("youtube.com/watch", true)) return false
    if (Regex("fyvio\\.[^/]+\\.qzz\\.io|songoku\\.qzz\\.io", RegexOption.IGNORE_CASE).containsMatchIn(clean)) return false
    if (clean.startsWith("inbuilt-torrent://", true) || clean.startsWith("magnet:", true)) return true
    if (clean.contains("/api/torrent/stream", true)) return true
    if (isP2P) return false
    return clean.startsWith("http://", true) || clean.startsWith("https://", true)
}

fun inferQualityRankFromText(text: String): Int {
    val lower = text.lowercase()
    return when {
        "2160" in lower || "4k" in lower || "uhd" in lower -> 2160
        "1440" in lower || "2k" in lower || "qhd" in lower -> 1440
        "1080" in lower || "fhd" in lower || "full hd" in lower -> 1080
        "720" in lower || "hd" in lower -> 720
        "540" in lower -> 540
        "480" in lower || "sd" in lower -> 480
        "360" in lower -> 360
        "240" in lower -> 240
        else -> 0
    }
}

fun qualityLabelForRank(rank: Int, fallback: String = "Best Available"): String = when {
    rank >= 2160 -> "4K UHD · 2160p"
    rank >= 1440 -> "2K QHD · 1440p"
    rank >= 1080 -> "1080p Full HD"
    rank >= 720 -> "720p HD"
    rank >= 540 -> "540p"
    rank >= 480 -> "480p SD"
    rank >= 360 -> "360p"
    rank >= 240 -> "240p"
    else -> fallback.ifBlank { "Best Available" }
}

fun buildCandidatesFromVariants(
    baseUrl: String,
    headers: Map<String, String>,
    variants: List<DownloadVariant>,
    sourceLabel: String = ""
): List<DownloadQualityCandidate> {
    if (variants.isEmpty()) return emptyList()
    val sorted = variants.sortedWith(
        compareByDescending<DownloadVariant> { inferQualityRankFromText("${it.resolution} ${it.label}") }
            .thenByDescending { it.bandwidthBps }
    )
    return sorted.mapIndexed { idx, v ->
        val rank = inferQualityRankFromText("${v.resolution} ${v.label}")
        val displayLabel = qualityLabelForRank(rank, v.label.ifBlank { "Stream ${idx + 1}" })
        val bitrate = if (v.bandwidthBps > 0L) {
            val mbps = v.bandwidthBps / 1_000_000.0
            if (mbps >= 1.0) String.format(java.util.Locale.US, "%.1f Mbps", mbps)
            else "${(v.bandwidthBps / 1000L).coerceAtLeast(1L)} kbps"
        } else ""
        val details = listOfNotNull(
            sourceLabel.takeIf { it.isNotBlank() },
            v.resolution.takeIf { it.isNotBlank() && it !in displayLabel },
            bitrate.takeIf { it.isNotBlank() },
            v.language.takeIf { it.isNotBlank() },
            v.codecs.takeIf { it.isNotBlank() }?.substringBefore(".")?.uppercase()
        ).joinToString(" · ")
        DownloadQualityCandidate(
            id = "var_${v.id}_$idx",
            label = displayLabel,
            qualityTag = if (rank > 0) "${rank}p" else v.label.take(8).ifBlank { "AUTO" },
            detail = details.ifBlank { "Adaptive stream" },
            url = baseUrl,
            headers = headers,
            selectedVariantId = v.id,
            selectedVariantLabel = v.label.ifBlank { displayLabel },
            sizeBytes = v.sizeEstimateBytes,
            qualityRank = rank,
            isRecommended = idx == 0
        )
    }
}

fun buildCandidatesFromStreamSources(sources: List<StreamSource>): List<DownloadQualityCandidate> {
    val allValid = sources
        .filter { isDownloadableHttpUrl(it.url, it.isP2P) }
        .distinctBy { it.url.substringBefore('#').trim() }
    if (allValid.isEmpty()) return emptyList()
    val healthyOnly = allValid.filter { src ->
        val isP2pSrc = src.isP2P ||
            src.url.startsWith("inbuilt-torrent://", true) ||
            src.url.startsWith("magnet:", true) ||
            src.url.contains("/api/torrent/stream", true)
        src.isReachable != false &&
            (isP2pSrc || !com.ariful.euthopiar.engine.StreamAcceleratorEngine.isHostPersistentlyUnhealthy(src.url))
    }
    val valid = healthyOnly.ifEmpty { allValid }
    val ranked = valid.mapIndexed { idx, src ->
        val isP2pSrc = src.isP2P ||
            src.url.startsWith("inbuilt-torrent://", true) ||
            src.url.startsWith("magnet:", true) ||
            src.url.contains("/api/torrent/stream", true)
        val rank = inferQualityRankFromText("${src.quality} ${src.label} ${src.url}")
        val tag = when {
            rank >= 2160 -> "4K"
            rank >= 1440 -> "2K"
            rank >= 1080 -> "1080p"
            rank >= 720 -> "720p"
            rank >= 480 -> "480p"
            rank >= 360 -> "360p"
            else -> src.quality.ifBlank { if (isP2pSrc) "P2P" else "AUTO" }
        }
        val title = qualityLabelForRank(rank, src.quality.ifBlank { src.label.ifBlank { "Mirror ${idx + 1}" } })
        val p2pTag = if (isP2pSrc) {
            val s = src.seeders ?: 0
            if (s > 0) "P2P · $s seeds" else "P2P"
        } else {
            null
        }
        val detail = listOfNotNull(
            src.providerName.takeIf { it.isNotBlank() } ?: src.label.takeIf { it.isNotBlank() },
            src.audioLanguage.takeIf { it.isNotBlank() && !it.equals("Original", true) },
            src.sizeLabel?.takeIf { it.isNotBlank() },
            p2pTag ?: src.format.uppercase().takeIf { it.isNotBlank() },
            src.responseMs?.takeIf { it > 0L }?.let { "${it}ms" }
        ).joinToString(" · ")
        val isRemux = src.url.contains("remux=1", true)
        val healthPenalty = com.ariful.euthopiar.engine.StreamAcceleratorEngine.computeFastStartPenalty(src).coerceAtMost(4_000)
        val directPriority = (if (!isP2pSrc) 1 else 0) * 10000 +
            (if (!isRemux) 1 else 0) * 2000 +
            (if (src.isReachable == true) 1 else 0) * 1200 +
            (if (src.isVerified) 1 else 0) * 500 +
            (if (isP2pSrc) (src.seeders ?: 0).coerceAtMost(500) * 4 else 0) +
            rank - healthPenalty
        directPriority to DownloadQualityCandidate(
            id = "src_${idx}_${src.url.hashCode()}",
            label = title,
            qualityTag = tag,
            detail = detail.ifBlank { if (isP2pSrc) "App Vault P2P stream" else "Direct app-vault stream" },
            url = src.url.trim(),
            headers = src.headers,
            selectedVariantId = "__auto_best__",
            selectedVariantLabel = title,
            sizeBytes = -1L,
            qualityRank = rank
        )
    }.sortedWith(compareByDescending<Pair<Int, DownloadQualityCandidate>> { it.first }.thenBy { it.second.label })
        .map { it.second }

    return ranked.mapIndexed { idx, c ->
        c.copy(isRecommended = idx == 0)
    }
}

@Composable
fun DownloadQualityPickerOverlay(
    visible: Boolean,
    title: String,
    subtitle: String = "",
    posterPath: String? = null,
    candidates: List<DownloadQualityCandidate>,
    isLoading: Boolean = false,
    statusText: String = "",
    errorMessage: String? = null,
    defaultTurbo: Boolean = false,
    isLandscapeCompact: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmDownload: (DownloadQualityCandidate, Boolean) -> Unit
) {
    val accent = LocalAccentColor.current
    var selectedId by remember(candidates, visible) {
        mutableStateOf(candidates.firstOrNull { it.isRecommended }?.id ?: candidates.firstOrNull()?.id)
    }
    var turboEnabled by remember(visible, defaultTurbo) { mutableStateOf(defaultTurbo) }
    val selectedCandidate = remember(candidates, selectedId) {
        candidates.firstOrNull { it.id == selectedId } ?: candidates.firstOrNull()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dimmed animated backdrop
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isLandscapeCompact) 0.56f else 0.66f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Spring animated sheet / modal card
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
                initialOffsetY = { if (isLandscapeCompact) it / 4 else it }
            ) + scaleIn(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
                initialScale = 0.94f
            ) + fadeIn(tween(200)),
            exit = slideOutVertically(
                animationSpec = tween(190),
                targetOffsetY = { if (isLandscapeCompact) it / 5 else it }
            ) + scaleOut(
                animationSpec = tween(170),
                targetScale = 0.96f
            ) + fadeOut(tween(160)),
            modifier = Modifier
                .align(if (isLandscapeCompact) Alignment.Center else Alignment.BottomCenter)
                .then(
                    if (isLandscapeCompact) Modifier.padding(horizontal = 24.dp, vertical = 16.dp).widthIn(max = 500.dp)
                    else Modifier.fillMaxWidth()
                )
        ) {
            val shape = if (isLandscapeCompact) RoundedCornerShape(26.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF141724), Color(0xFF0C0E16))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                    .then(if (!isLandscapeCompact) Modifier.navigationBarsPadding() else Modifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(horizontal = 20.dp, vertical = if (isLandscapeCompact) 16.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isLandscapeCompact) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                    )
                }

                // Header with media preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val posterUrl = remember(posterPath) {
                        when {
                            posterPath.isNullOrBlank() -> null
                            posterPath.startsWith("http", true) -> posterPath
                            posterPath.startsWith("/") -> "https://image.tmdb.org/t/p/w185$posterPath"
                            else -> null
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = if (isLandscapeCompact) 54.dp else 60.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (posterUrl != null) {
                            AsyncImage(
                                model = posterUrl,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.HighQuality, null, tint = accent, modifier = Modifier.size(22.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Choose Download Quality",
                            color = Color.White,
                            fontSize = if (isLandscapeCompact) 15.5.sp else 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(title, subtitle).filter { it.isNotBlank() }.joinToString(" · "),
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = Color(0xFF34D399), modifier = Modifier.size(11.dp))
                            Text(
                                text = "Saves privately inside app · Not phone storage",
                                color = Color(0xFF6EE7B7),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .then(rememberSpringTapModifier(onClick = onDismiss, scaleDown = 0.9f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(17.dp))
                    }
                }

                // Body: Loading / Empty Error / Quality List
                if (isLoading && candidates.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (isLandscapeCompact) 18.dp else 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DownloadQualityWavySpinner(
                            color = accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = statusText.ifBlank { "Finding available qualities..." },
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else if (candidates.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x22EF4444))
                            .border(1.dp, Color(0x44F87171), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(24.dp))
                        Text(
                            text = errorMessage?.ifBlank { null } ?: "No downloadable quality was found for this title right now.",
                            color = Color(0xFFFECACA),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    if (isLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            DownloadQualityWavySpinner(color = accent, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = statusText.ifBlank { "Checking for higher qualities..." },
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (isLandscapeCompact) 180.dp else 290.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(candidates, key = { _, item -> item.id }) { index, item ->
                            StaggeredQualityOptionRow(
                                item = item,
                                index = index,
                                selected = selectedCandidate?.id == item.id,
                                accent = accent,
                                onClick = { selectedId = item.id }
                            )
                        }
                    }

                    // Turbo Mode row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF38BDF8).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Bolt, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                            }
                            Column {
                                Text("Turbo Speed Mode", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                Text("Parallel multi-chunk acceleration", color = Color.White.copy(alpha = 0.52f), fontSize = 10.5.sp)
                            }
                        }
                        Switch(
                            checked = turboEnabled,
                            onCheckedChange = { turboEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF0284C7),
                                uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                                uncheckedTrackColor = Color.White.copy(alpha = 0.14f)
                            )
                        )
                    }

                    // Primary Download CTA
                    val enabled = selectedCandidate != null
                    val confirmTap = rememberSpringTapModifier(
                        onClick = {
                            selectedCandidate?.let { onConfirmDownload(it, turboEnabled) }
                        },
                        scaleDown = 0.97f
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(
                                if (enabled) Brush.horizontalGradient(listOf(accent, Color(0xFF4F46E5)))
                                else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = 0.08f)))
                            )
                            .border(1.dp, Color.White.copy(alpha = if (enabled) 0.30f else 0.10f), RoundedCornerShape(15.dp))
                            .then(if (enabled) confirmTap else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Download, null, tint = Color.White, modifier = Modifier.size(19.dp))
                            Text(
                                text = selectedCandidate?.let { "Download ${it.qualityTag}" } ?: "Select Quality",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaggeredQualityOptionRow(
    item: DownloadQualityCandidate,
    index: Int,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val enterAnim = remember(item.id) { Animatable(0f) }
    LaunchedEffect(item.id) {
        delay((index.coerceAtMost(8) * 38L))
        enterAnim.animateTo(1f, animationSpec = spring(dampingRatio = 0.80f, stiffness = 380f))
    }

    val bgColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f),
        animationSpec = tween(180),
        label = "dlQualBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.11f),
        animationSpec = tween(180),
        label = "dlQualBorder"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = enterAnim.value
                translationY = (1f - enterAnim.value) * 26f
            }
            .clip(RoundedCornerShape(15.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(15.dp))
            .then(rememberSpringTapModifier(onClick = onClick, scaleDown = 0.98f))
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(if (selected) accent else Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 9.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = item.qualityTag,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = item.label,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.isRecommended) {
                    Text(
                        text = "BEST",
                        color = Color(0xFF34D399),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0x2834D399))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            val meta = listOfNotNull(
                item.detail.takeIf { it.isNotBlank() },
                item.sizeBytes.takeIf { it > 0L }?.let { "~${formatByteSize(it)}" }
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (selected) {
            Icon(Icons.Rounded.CheckCircle, null, tint = accent, modifier = Modifier.size(22.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            )
        }
    }
}

@Composable
private fun DownloadQualityWavySpinner(
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: androidx.compose.ui.unit.Dp = 3.dp
) {
    val transition = rememberInfiniteTransition(label = "dlQualWavy")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "dlQualWavyPhase"
    )
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = (minOf(size.width, size.height) / 2f) - strokeWidth.toPx() * 1.4f
        val amp = strokeWidth.toPx() * 0.65f
        val path = Path()
        val steps = 72
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps) * (2f * PI).toFloat()
            val r = baseR + amp * sin(8f * theta + phase)
            val x = cx + r * cos(theta - phase * 0.4f)
            val y = cy + r * sin(theta - phase * 0.4f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(
            path = path,
            color = color.copy(alpha = 0.22f),
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(color.copy(alpha = 0.1f), color, Color.White.copy(alpha = 0.9f), color.copy(alpha = 0.1f)),
                center = Offset(cx, cy)
            ),
            radius = baseR,
            style = Stroke(width = strokeWidth.toPx() * 0.85f, cap = StrokeCap.Round)
        )
    }
}
