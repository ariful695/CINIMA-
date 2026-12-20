package com.ariful.euthopiar.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ariful.euthopiar.downloads.DownloadDetector
import com.ariful.euthopiar.downloads.DownloadEngineSettings
import com.ariful.euthopiar.downloads.DownloadJob
import com.ariful.euthopiar.downloads.DownloadSourceType
import com.ariful.euthopiar.downloads.DownloadState
import com.ariful.euthopiar.downloads.DownloadVariant
import com.ariful.euthopiar.downloads.UniversalDownloadEngine
import com.ariful.euthopiar.downloads.VaultStorageStats
import com.ariful.euthopiar.downloads.formatByteSize
import com.ariful.euthopiar.downloads.formatDownloadSpeed
import com.ariful.euthopiar.downloads.formatEta
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import com.ariful.euthopiar.ui.components.rubberPageOverscroll
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class DownloadsTabFilter(val label: String) {
    ACTIVE("Active"),
    COMPLETED("Saved"),
    FAILED("Failed")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadsScreen(
    engine: UniversalDownloadEngine,
    listState: LazyListState
) {
    val context = LocalContext.current
    val accent = LocalAccentColor.current
    val jobs by engine.jobs.collectAsState()
    val settings by engine.settings.collectAsState()
    val storageStats by engine.storageStats.collectAsState()
    val speedHistory by engine.aggregateSpeedHistory.collectAsState()
    val pendingSharedUrl by engine.pendingSharedUrl.collectAsState()

    var selectedFilter by remember { mutableStateOf(DownloadsTabFilter.ACTIVE) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var choiceJobId by remember { mutableStateOf<String?>(null) }
    var prefillUrl by remember { mutableStateOf("") }
    val expandedIds = remember { mutableStateMapOf<String, Boolean>() }

    // Open Add Link sheet automatically when a URL is shared into AVOPLAY
    LaunchedEffect(pendingSharedUrl) {
        val shared = engine.consumePendingSharedUrl()
        if (!shared.isNullOrBlank()) {
            prefillUrl = shared
            showAddSheet = true
        }
    }

    val activeJobs = remember(jobs) { jobs.filter { it.state.isActive || it.state == DownloadState.PAUSED } }
    val completedJobs = remember(jobs) { jobs.filter { it.state == DownloadState.COMPLETED } }
    val failedJobs = remember(jobs) { jobs.filter { it.state == DownloadState.FAILED || it.state == DownloadState.CANCELED } }
    val displayedJobs = when (selectedFilter) {
        DownloadsTabFilter.ACTIVE -> activeJobs
        DownloadsTabFilter.COMPLETED -> completedJobs
        DownloadsTabFilter.FAILED -> failedJobs
    }
    val liveTotalSpeed = remember(activeJobs) { activeJobs.filter { it.state.isRunning }.sumOf { it.speedBps } }
    val totalWorkers = remember(activeJobs) { activeJobs.filter { it.state.isRunning }.sumOf { it.activeConnections } }

    val choiceJob = remember(jobs, choiceJobId) {
        choiceJobId?.let { cid -> jobs.firstOrNull { it.id == cid && it.state == DownloadState.AWAITING_CHOICE } }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A0C14), Color(0xFF06070B), Color(0xFF040407))
                )
            )
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .rubberPageOverscroll(),
            contentPadding = PaddingValues(top = 14.dp, bottom = 152.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header
            item(key = "dl_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Downloads",
                            color = Color.White,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.6).sp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = AvoColors.Emerald,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Private App Vault · Not phone storage",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .then(rememberSpringTapModifier(onClick = { showSettingsSheet = true }, scaleDown = 0.9f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = "Downloader settings", tint = Color.White, modifier = Modifier.size(19.dp))
                        }

                        Row(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(accent.copy(alpha = 0.92f), Color(0xFF4F46E5))
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .then(rememberSpringTapModifier(onClick = {
                                    prefillUrl = ""
                                    showAddSheet = true
                                }, scaleDown = 0.93f))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("Add Link", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Hero Expressive Wave Vault & Live Speed Card
            item(key = "dl_hero") {
                VaultHeroWaveCard(
                    stats = storageStats,
                    liveSpeedBps = liveTotalSpeed,
                    activeWorkers = totalWorkers,
                    speedHistory = speedHistory,
                    turboMode = settings.turboMode,
                    accent = accent,
                    onToggleTurbo = {
                        engine.updateSettings { it.copy(turboMode = !it.turboMode) }
                        Toast.makeText(
                            context,
                            if (!settings.turboMode) "Turbo Mode ON · Adaptive up to 24x connections" else "Standard Adaptive Mode ON",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onPauseAll = { engine.pauseAllActive() },
                    onResumeAll = { engine.resumeAllPaused() },
                    hasRunning = activeJobs.any { it.state.isRunning },
                    hasPaused = activeJobs.any { it.state == DownloadState.PAUSED }
                )
            }

            // Filter Pills
            item(key = "dl_tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DownloadsTabFilter.entries.forEach { tab ->
                        val count = when (tab) {
                            DownloadsTabFilter.ACTIVE -> activeJobs.size
                            DownloadsTabFilter.COMPLETED -> completedJobs.size
                            DownloadsTabFilter.FAILED -> failedJobs.size
                        }
                        val active = selectedFilter == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) Brush.horizontalGradient(
                                        listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.11f))
                                    ) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                )
                                .border(
                                    1.dp,
                                    if (active) Color.White.copy(alpha = 0.36f) else Color.Transparent,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedFilter = tab },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (count > 0) "${tab.label} ($count)" else tab.label,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.56f),
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Clear Failed shortcut
            if (selectedFilter == DownloadsTabFilter.FAILED && failedJobs.isNotEmpty()) {
                item(key = "dl_clear_failed") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x28EF4444))
                                .border(1.dp, Color(0x55F87171), RoundedCornerShape(10.dp))
                                .clickable { engine.clearFailedAndTemp() }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(15.dp))
                            Text("Clear Failed & Temp", color = Color(0xFFFCA5A5), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Empty State
            if (displayedJobs.isEmpty()) {
                item(key = "dl_empty") {
                    EmptyDownloadsVaultCard(
                        filter = selectedFilter,
                        accent = accent,
                        onAddClick = {
                            prefillUrl = ""
                            showAddSheet = true
                        }
                    )
                }
            } else {
                items(displayedJobs, key = { it.id }) { job ->
                    DownloadJobCard(
                        job = job,
                        accent = accent,
                        isExpanded = expandedIds[job.id] == true,
                        onToggleExpand = { expandedIds[job.id] = !(expandedIds[job.id] ?: false) },
                        onPause = { engine.pauseJob(job.id) },
                        onResume = { engine.resumeJob(job.id) },
                        onRetry = { engine.retryJob(job.id) },
                        onStopLive = { engine.stopAndSaveLiveRecording(job.id) },
                        onDelete = { engine.deleteJob(job.id) },
                        onPickQuality = { choiceJobId = job.id },
                        onToggleTurbo = { engine.toggleTurboForJob(job.id) },
                        onPlay = {
                            val ok = engine.playCompletedJob(context, job)
                            if (!ok) {
                                Toast.makeText(context, "File is no longer available in app vault.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }

    // Add Link Bottom Sheet
    if (showAddSheet) {
        AddDownloadLinkSheet(
            initialUrl = prefillUrl,
            defaultTurbo = settings.turboMode,
            accent = accent,
            onDismiss = { showAddSheet = false },
            onStartDownload = { url, title, headers, audioOnly, turbo ->
                engine.enqueueUrl(
                    url = url,
                    title = title,
                    headers = headers,
                    audioOnly = audioOnly,
                    turboMode = turbo
                )
                selectedFilter = DownloadsTabFilter.ACTIVE
                showAddSheet = false
                Toast.makeText(context, "Added to high-speed App Vault queue", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Quality / Variant Picker Sheet
    if (choiceJob != null) {
        VariantChoiceSheet(
            job = choiceJob,
            accent = accent,
            onDismiss = { choiceJobId = null },
            onSelect = { variant ->
                engine.selectVariant(choiceJob.id, variant.id)
                choiceJobId = null
            }
        )
    }

    // Downloader Settings Sheet
    if (showSettingsSheet) {
        DownloadSettingsSheet(
            settings = settings,
            accent = accent,
            onUpdate = { transform -> engine.updateSettings(transform) },
            onClearTemp = {
                engine.clearFailedAndTemp()
                Toast.makeText(context, "Cleared failed jobs & temp chunks", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// MATERIAL 3 EXPRESSIVE WAVE COMPONENTS
// ──────────────────────────────────────────────────────────────────────────────

@Composable
fun ExpressiveWavyLinearProgress(
    progress: Float,
    color: Color,
    trackColor: Color = Color.White.copy(alpha = 0.12f),
    isActive: Boolean = true,
    isIndeterminate: Boolean = false,
    strokeWidth: Dp = 4.dp,
    waveAmplitude: Dp = 3.2.dp,
    wavelength: Dp = 34.dp,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 220f),
        label = "wavy_prog"
    )
    val animatedAmp by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(360),
        label = "wavy_amp"
    )
    val infinite = rememberInfiniteTransition(label = "m3_wave_linear")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val indOffset by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ind_offset"
    )
    val wavePath = remember { Path() }

    Canvas(modifier = modifier.height(max(strokeWidth.value, strokeWidth.value + waveAmplitude.value * 2.4f).dp)) {
        val w = size.width
        val cy = size.height * 0.5f
        val strokePx = strokeWidth.toPx()
        val ampPx = waveAmplitude.toPx() * animatedAmp
        val wlPx = wavelength.toPx().coerceAtLeast(16f)

        val startPx: Float
        val endPx: Float
        if (isIndeterminate) {
            startPx = (indOffset * w).coerceIn(0f, w)
            endPx = ((indOffset + 0.36f) * w).coerceIn(0f, w)
        } else {
            startPx = 0f
            endPx = (animatedProgress * w).coerceIn(0f, w)
        }

        // Inactive rounded track ahead of the active wave
        if (endPx < w - strokePx) {
            val inactiveStart = if (endPx > 0f) endPx + strokePx * 1.4f else 0f
            if (inactiveStart < w) {
                drawLine(
                    color = trackColor,
                    start = Offset(inactiveStart, cy),
                    end = Offset(w, cy),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
        }
        // Inactive track behind indeterminate wave
        if (isIndeterminate && startPx > strokePx * 1.4f) {
            drawLine(
                color = trackColor,
                start = Offset(0f, cy),
                end = Offset(startPx - strokePx * 1.4f, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }

        // Expressive active sine wave path
        val span = endPx - startPx
        if (span > 2f) {
            wavePath.reset()
            val steps = (span / 3f).roundToInt().coerceIn(8, 180)
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                val x = startPx + span * t
                // Taper wave cleanly at start/end edges matching M3 Expressive guidelines
                val edgeTaper = sin(t * PI.toFloat()).coerceIn(0.08f, 1f)
                val y = cy + ampPx * edgeTaper * sin((x / wlPx) * (2f * PI.toFloat()) - phase)
                if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            drawPath(
                path = wavePath,
                color = color,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Luminous end beacon dot when actively downloading
            if (!isIndeterminate && endPx > strokePx && endPx < w) {
                drawCircle(
                    color = color.copy(alpha = 0.28f),
                    radius = strokePx * 1.6f,
                    center = Offset(endPx, cy)
                )
                drawCircle(
                    color = Color.White,
                    radius = strokePx * 0.55f,
                    center = Offset(endPx, cy)
                )
            }
        }
    }
}

@Composable
fun ExpressiveWavyCircularProgress(
    progress: Float,
    color: Color,
    trackColor: Color = Color.White.copy(alpha = 0.14f),
    isActive: Boolean = true,
    strokeWidth: Dp = 3.2.dp,
    waveAmplitude: Dp = 2.dp,
    lobeCount: Float = 8f,
    modifier: Modifier = Modifier,
    centerContent: @Composable () -> Unit
) {
    val animProg by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 190f),
        label = "circ_prog"
    )
    val animAmp by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(350),
        label = "circ_amp"
    )
    val infinite = rememberInfiniteTransition(label = "m3_wave_circ")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "circ_phase"
    )
    val wavyPath = remember { Path() }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val strokePx = strokeWidth.toPx()
            val maxAmp = waveAmplitude.toPx() * animAmp
            val radius = min(cx, cy) - strokePx - maxAmp - 1.dp.toPx()

            drawCircle(
                color = trackColor,
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = strokePx)
            )
            if (animProg > 0.006f) {
                wavyPath.reset()
                val totalAngle = animProg * 2f * PI.toFloat()
                val steps = (animProg * 110f).roundToInt().coerceIn(14, 110)
                val full = animProg >= 0.992f
                for (i in 0..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    val theta = -PI.toFloat() * 0.5f + t * totalAngle
                    val taper = if (full) 1f else sin(t * PI.toFloat()).coerceIn(0.18f, 1f)
                    val r = radius + maxAmp * taper * sin(lobeCount * theta - phase)
                    val px = cx + r * cos(theta)
                    val py = cy + r * sin(theta)
                    if (i == 0) wavyPath.moveTo(px, py) else wavyPath.lineTo(px, py)
                }
                drawPath(
                    path = wavyPath,
                    color = color,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
        centerContent()
    }
}

@Composable
private fun LiveSpeedWaveGraph(
    history: List<Long>,
    accent: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (history.size < 2 || w <= 0f || h <= 0f) return@Canvas
        val peak = max(history.maxOrNull() ?: 1L, 1024L * 128L).toFloat()
        val stepX = w / (history.size - 1).coerceAtLeast(1)

        linePath.reset()
        fillPath.reset()
        history.forEachIndexed { idx, v ->
            val x = idx * stepX
            val norm = (v.toFloat() / peak).coerceIn(0f, 1f)
            val y = h - norm * (h * 0.84f) - 2.dp.toPx()
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val prevNorm = (history[idx - 1].toFloat() / peak).coerceIn(0f, 1f)
                val prevY = h - prevNorm * (h * 0.84f) - 2.dp.toPx()
                val midX = (prevX + x) * 0.5f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        val activeColor = if (isActive) accent else Color.White.copy(alpha = 0.25f)
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(activeColor.copy(alpha = 0.34f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = activeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// HERO CARD
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun VaultHeroWaveCard(
    stats: VaultStorageStats,
    liveSpeedBps: Long,
    activeWorkers: Int,
    speedHistory: List<Long>,
    turboMode: Boolean,
    accent: Color,
    hasRunning: Boolean,
    hasPaused: Boolean,
    onToggleTurbo: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit
) {
    val usageFraction = if (stats.appTotalBytes > 0L) {
        (stats.vaultUsedBytes.toFloat() / stats.appTotalBytes.toFloat()).coerceIn(0.02f, 1f)
    } else 0.04f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF131624), Color(0xFF0C0D14), Color(0xFF090A10))
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.08f))
                ),
                RoundedCornerShape(24.dp)
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExpressiveWavyCircularProgress(
                progress = if (hasRunning) usageFraction.coerceAtLeast(0.18f) else usageFraction,
                color = if (turboMode) Color(0xFF38BDF8) else accent,
                isActive = hasRunning,
                strokeWidth = 3.5.dp,
                waveAmplitude = 2.4.dp,
                lobeCount = 9f,
                modifier = Modifier.size(72.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.07f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderSpecial,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (hasRunning) formatDownloadSpeed(liveSpeedBps) else formatByteSize(stats.vaultUsedBytes),
                    color = Color.White,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = if (hasRunning) {
                        "$activeWorkers parallel streams · ${stats.completedCount} saved in app"
                    } else {
                        "Used in app vault · ${formatByteSize(stats.appFreeBytes)} free"
                    },
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (turboMode) Color(0x2E38BDF8) else Color.White.copy(alpha = 0.08f))
                            .border(
                                1.dp,
                                if (turboMode) Color(0xAA38BDF8) else Color.White.copy(alpha = 0.16f),
                                RoundedCornerShape(50)
                            )
                            .clickable { onToggleTurbo() }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = if (turboMode) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (turboMode) "Turbo ON" else "Turbo",
                            color = if (turboMode) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (hasRunning) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable { onPauseAll() }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Pause, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Text("Pause All", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else if (hasPaused) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AvoColors.Emerald.copy(alpha = 0.22f))
                                .clickable { onResumeAll() }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = AvoColors.Emerald, modifier = Modifier.size(13.dp))
                            Text("Resume All", color = AvoColors.Emerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Animated Real-Time Throughput Wave Sparkline
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "LIVE THROUGHPUT",
                    color = Color.White.copy(alpha = 0.42f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                )
                val peak = speedHistory.maxOrNull() ?: 0L
                Text(
                    text = if (peak > 0L) "Peak ${formatDownloadSpeed(peak)}" else "Ready for max speed",
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            LiveSpeedWaveGraph(
                history = speedHistory,
                accent = if (turboMode) Color(0xFF38BDF8) else accent,
                isActive = hasRunning,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.03f))
            )
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// DOWNLOAD JOB CARD
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun DownloadJobCard(
    job: DownloadJob,
    accent: Color,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onStopLive: () -> Unit,
    onDelete: () -> Unit,
    onPickQuality: () -> Unit,
    onToggleTurbo: () -> Unit,
    onPlay: () -> Unit
) {
    val stateColor = when (job.state) {
        DownloadState.COMPLETED -> AvoColors.Emerald
        DownloadState.DOWNLOADING, DownloadState.POSTPROCESSING -> if (job.turboMode) Color(0xFF38BDF8) else accent
        DownloadState.AWAITING_CHOICE -> Color(0xFFF59E0B)
        DownloadState.FAILED -> Color(0xFFF87171)
        DownloadState.PAUSED -> Color.White.copy(alpha = 0.55f)
        else -> Color(0xFF818CF8)
    }
    val posterUrl = job.meta.posterPath?.takeIf { it.isNotBlank() }?.let {
        if (it.startsWith("http", true)) it else "https://image.tmdb.org/t/p/w185$it"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0D0E15))
            .border(
                1.dp,
                if (job.state.isRunning) stateColor.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.11f),
                RoundedCornerShape(20.dp)
            )
            .animateContentSize(animationSpec = tween(220))
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Thumbnail or protocol badge tile with M3 ring
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(stateColor.copy(alpha = 0.14f))
                    .border(1.dp, stateColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (posterUrl != null) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = job.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val icon = when (job.type) {
                        DownloadSourceType.ICY -> Icons.Rounded.Radio
                        DownloadSourceType.HLS, DownloadSourceType.DASH -> Icons.Rounded.GraphicEq
                        else -> if (job.isAudioOnly) Icons.Rounded.GraphicEq else Icons.Rounded.Movie
                    }
                    Icon(icon, contentDescription = null, tint = stateColor, modifier = Modifier.size(26.dp))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = job.title,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = job.type.label,
                        color = stateColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(stateColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Text(
                        text = job.containerExt.uppercase(),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (job.selectedVariantLabel.isNotBlank()) {
                        Text(
                            text = job.selectedVariantLabel,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 10.5.sp,
                            maxLines = 1
                        )
                    } else if (job.meta.quality.isNotBlank()) {
                        Text(
                            text = job.meta.quality,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 10.5.sp
                        )
                    }
                    if (job.turboMode) {
                        Icon(Icons.Rounded.Bolt, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                    }
                }
                Text(
                    text = when (job.state) {
                        DownloadState.COMPLETED -> "${formatByteSize(job.bytesTotal.coerceAtLeast(job.bytesDone))} · Saved inside app"
                        DownloadState.FAILED -> job.errorMessage.ifBlank { job.errorCode?.title ?: "Failed" }
                        DownloadState.AWAITING_CHOICE -> "${job.variants.size} qualities ready · Tap to choose"
                        else -> buildString {
                            append(job.state.label)
                            if (job.bytesDone > 0L || job.bytesTotal > 0L) {
                                append(" · ")
                                append(formatByteSize(job.bytesDone))
                                if (job.bytesTotal > 0L) append(" / ${formatByteSize(job.bytesTotal)}")
                            }
                            if (job.liveTrackTitle.isNotBlank()) append(" · ${job.liveTrackTitle}")
                        }
                    },
                    color = if (job.state == DownloadState.FAILED) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.58f),
                    fontSize = 11.5.sp,
                    maxLines = if (job.state == DownloadState.FAILED) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Expand details button
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable { onToggleExpand() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Details",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Material 3 Expressive Wavy Progress Bar
        if (job.state != DownloadState.COMPLETED && job.state != DownloadState.FAILED) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                ExpressiveWavyLinearProgress(
                    progress = job.progressFraction,
                    color = stateColor,
                    isActive = job.state.isRunning,
                    isIndeterminate = job.state == DownloadState.DETECTING ||
                        job.state == DownloadState.RESOLVING ||
                        job.state == DownloadState.POSTPROCESSING ||
                        (job.isLiveRecording && job.bytesTotal <= 0L),
                    strokeWidth = 4.dp,
                    waveAmplitude = 3.dp,
                    wavelength = 32.dp,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val leftText = when {
                        job.isLiveRecording -> "LIVE REC · ${formatDownloadSpeed(job.speedBps)}"
                        job.state.isRunning && job.speedBps > 0L -> "${formatDownloadSpeed(job.speedBps)} · ${job.activeConnections}x conn"
                        else -> job.activeLimitReason.ifBlank { job.state.label }
                    }
                    Text(leftText, color = stateColor.copy(alpha = 0.92f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

                    val rightText = when {
                        job.bytesTotal > 0L -> "${(job.progressFraction * 100f).roundToInt()}% · ETA ${formatEta(job.etaSec)}"
                        job.segmentsTotalCount > 0 -> "${job.segmentsDoneCount}/${job.segmentsTotalCount} segs"
                        else -> ""
                    }
                    if (rightText.isNotBlank()) {
                        Text(rightText, color = Color.White.copy(alpha = 0.56f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        // Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                job.state == DownloadState.AWAITING_CHOICE -> {
                    ActionPillButton(
                        label = "Select Quality",
                        icon = Icons.Rounded.VideoLibrary,
                        tint = Color(0xFFF59E0B),
                        filled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onPickQuality
                    )
                }
                job.state == DownloadState.COMPLETED -> {
                    ActionPillButton(
                        label = "Play in App",
                        icon = Icons.Rounded.PlayArrow,
                        tint = AvoColors.Emerald,
                        filled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onPlay
                    )
                }
                job.isLiveRecording && job.state.isRunning -> {
                    ActionPillButton(
                        label = "Stop & Save",
                        icon = Icons.Rounded.Stop,
                        tint = Color(0xFFFB7185),
                        filled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onStopLive
                    )
                }
                job.state.isRunning || job.state == DownloadState.QUEUED -> {
                    ActionPillButton(
                        label = "Pause",
                        icon = Icons.Rounded.Pause,
                        tint = Color.White,
                        filled = false,
                        modifier = Modifier.weight(1f),
                        onClick = onPause
                    )
                }
                job.state == DownloadState.PAUSED -> {
                    ActionPillButton(
                        label = "Resume",
                        icon = Icons.Rounded.PlayArrow,
                        tint = accent,
                        filled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onResume
                    )
                }
                job.state == DownloadState.FAILED -> {
                    ActionPillButton(
                        label = "Retry",
                        icon = Icons.Rounded.Refresh,
                        tint = Color(0xFF38BDF8),
                        filled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onRetry
                    )
                }
            }

            if (job.state != DownloadState.COMPLETED && job.state != DownloadState.FAILED && job.type == DownloadSourceType.DIRECT) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (job.turboMode) Color(0x2A38BDF8) else Color.White.copy(alpha = 0.06f))
                        .border(1.dp, if (job.turboMode) Color(0x7738BDF8) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(11.dp))
                        .clickable { onToggleTurbo() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Bolt,
                        contentDescription = "Toggle Turbo",
                        tint = if (job.turboMode) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0x1FEF4444))
                    .border(1.dp, Color(0x44F87171), RoundedCornerShape(11.dp))
                    .clickable { onDelete() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
            }
        }

        // Expandable Chunk / Speed / Vault Inspector
        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Limiter", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                    Text(job.activeLimitReason.ifBlank { "Optimal" }, color = Color.White.copy(alpha = 0.88f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Storage", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                    Text("App Private Vault (Internal)", color = AvoColors.Emerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                if (job.chunks.isNotEmpty()) {
                    Text("Chunk Lanes (${job.chunks.size})", color = Color.White.copy(alpha = 0.5f), fontSize = 10.5.sp)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        val total = max(1L, job.bytesTotal).toFloat()
                        job.chunks.forEach { chunk ->
                            val sx = (chunk.startByte.toFloat() / total) * size.width
                            val fw = (chunk.bytesDone.toFloat() / total) * size.width
                            if (fw > 0.5f) {
                                drawRoundRect(
                                    color = stateColor,
                                    topLeft = Offset(sx, 0f),
                                    size = Size(fw, size.height),
                                    cornerRadius = CornerRadius(3f, 3f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (filled) tint.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (filled) tint.copy(alpha = 0.52f) else Color.White.copy(alpha = 0.16f), RoundedCornerShape(11.dp))
            .then(rememberSpringTapModifier(onClick = onClick, scaleDown = 0.96f))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun EmptyDownloadsVaultCard(
    filter: DownloadsTabFilter,
    accent: Color,
    onAddClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF0A0B11))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(24.dp))
            .padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExpressiveWavyCircularProgress(
            progress = 1f,
            color = accent.copy(alpha = 0.55f),
            isActive = true,
            strokeWidth = 2.6.dp,
            waveAmplitude = 2.2.dp,
            lobeCount = 8f,
            modifier = Modifier.size(72.dp)
        ) {
            Icon(
                imageVector = when (filter) {
                    DownloadsTabFilter.COMPLETED -> Icons.Rounded.CheckCircle
                    DownloadsTabFilter.FAILED -> Icons.Rounded.ErrorOutline
                    DownloadsTabFilter.ACTIVE -> Icons.Rounded.Download
                },
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = when (filter) {
                DownloadsTabFilter.ACTIVE -> "No active downloads"
                DownloadsTabFilter.COMPLETED -> "Your private vault is empty"
                DownloadsTabFilter.FAILED -> "No failed downloads"
            },
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Paste any direct MP4/MKV, HLS (.m3u8), DASH (.mpd), or ICY audio URL. Everything saves securely inside the app — never in phone storage.",
            color = Color.White.copy(alpha = 0.52f),
            fontSize = 12.5.sp,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp
        )
        if (filter == DownloadsTabFilter.ACTIVE) {
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f))
                    .border(1.dp, accent.copy(alpha = 0.6f), CircleShape)
                    .then(rememberSpringTapModifier(onClick = onAddClick, scaleDown = 0.94f))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text("Add Download Link", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// ADD LINK MODAL SHEET
// ──────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDownloadLinkSheet(
    initialUrl: String,
    defaultTurbo: Boolean,
    accent: Color,
    onDismiss: () -> Unit,
    onStartDownload: (String, String, Map<String, String>, Boolean, Boolean) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var urlInput by remember { mutableStateOf(initialUrl) }
    var titleInput by remember { mutableStateOf("") }
    var refererInput by remember { mutableStateOf("") }
    var userAgentInput by remember { mutableStateOf("") }
    var cookieInput by remember { mutableStateOf("") }
    var showHeaders by remember { mutableStateOf(false) }
    var audioOnly by remember { mutableStateOf(false) }
    var turbo by remember { mutableStateOf(defaultTurbo) }

    val clipboardUrl = remember {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                ?.takeIf { it.startsWith("http", true) || it.startsWith("magnet:", true) }
        }.getOrNull()
    }
    val detectedType = remember(urlInput) { DownloadDetector.quickDetectHint(urlInput) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E1018)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Add Download Link", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Saves directly into AVOPLAY private storage", color = Color.White.copy(alpha = 0.52f), fontSize = 11.5.sp)
                }
                if (urlInput.isNotBlank() && detectedType != DownloadSourceType.UNKNOWN) {
                    Text(
                        text = detectedType.label,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!clipboardUrl.isNullOrBlank() && urlInput != clipboardUrl) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable { urlInput = clipboardUrl }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, tint = accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Paste clipboard: $clipboardUrl",
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            GlassTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = "https://... (.mp4, .mkv, .m3u8, .mpd, icy audio)",
                accent = accent
            )
            GlassTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                placeholder = "Optional title",
                accent = accent
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable { showHeaders = !showHeaders }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Custom Headers & Cookies (optional)", color = Color.White.copy(alpha = 0.78f), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                Icon(if (showHeaders) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Color.White.copy(alpha = 0.65f))
            }

            AnimatedVisibility(visible = showHeaders) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTextField(refererInput, { refererInput = it }, "Referer (optional)", accent)
                    GlassTextField(userAgentInput, { userAgentInput = it }, "User-Agent (optional)", accent)
                    GlassTextField(cookieInput, { cookieInput = it }, "Cookie (optional)", accent)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Bolt, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                    Column {
                        Text("Turbo Mode", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Up to 24 parallel streams + work stealing", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                    }
                }
                Switch(
                    checked = turbo,
                    onCheckedChange = { turbo = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF0284C7))
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Audio Only", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Save direct audio as M4A when supported", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                }
                Switch(
                    checked = audioOnly,
                    onCheckedChange = { audioOnly = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (urlInput.trim().isNotBlank()) Brush.horizontalGradient(listOf(accent, Color(0xFF4F46E5)))
                        else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.08f)))
                    )
                    .clickable(enabled = urlInput.trim().isNotBlank()) {
                        val hdrs = linkedMapOf<String, String>()
                        if (refererInput.isNotBlank()) hdrs["Referer"] = refererInput.trim()
                        if (userAgentInput.isNotBlank()) hdrs["User-Agent"] = userAgentInput.trim()
                        if (cookieInput.isNotBlank()) hdrs["Cookie"] = cookieInput.trim()
                        onStartDownload(urlInput.trim(), titleInput.trim(), hdrs, audioOnly, turbo)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Start High-Speed Download", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    accent: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = Color.White.copy(alpha = 0.36f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(accent),
            textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// QUALITY PICKER SHEET (HLS / DASH AWAITING_CHOICE)
// ──────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VariantChoiceSheet(
    job: DownloadJob,
    accent: Color,
    onDismiss: () -> Unit,
    onSelect: (DownloadVariant) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E1018)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Select Quality", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(job.title, color = Color.White.copy(alpha = 0.6f), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            job.variants.forEach { variant ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                        .clickable { onSelect(variant) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(variant.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        val meta = buildString {
                            if (variant.resolution.isNotBlank()) append(variant.resolution)
                            if (variant.bandwidthBps > 0L) {
                                if (isNotEmpty()) append(" · ")
                                append("${variant.bandwidthBps / 1000L} kbps")
                            }
                            if (variant.codecs.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(variant.codecs.take(18))
                            }
                        }
                        if (meta.isNotBlank()) Text(meta, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                    }
                    if (variant.sizeEstimateBytes > 0L) {
                        Text("~${formatByteSize(variant.sizeEstimateBytes)}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// DOWNLOADER SETTINGS SHEET
// ──────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DownloadSettingsSheet(
    settings: DownloadEngineSettings,
    accent: Color,
    onUpdate: ((DownloadEngineSettings) -> DownloadEngineSettings) -> Unit,
    onClearTemp: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E1018)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Download Engine Settings", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.clickable { onDismiss() })
            }

            SettingsSwitchRow("Wi-Fi Only", "Pause downloads on mobile data", settings.wifiOnly, accent) { v ->
                onUpdate { it.copy(wifiOnly = v) }
            }
            SettingsSwitchRow("Allow Metered Networks", "Permit downloads on metered connections", settings.allowMetered, accent) { v ->
                onUpdate { it.copy(allowMetered = v) }
            }
            SettingsSwitchRow("Turbo Mode (Max Speed)", "Adaptive up to 24x connections + aggressive work stealing", settings.turboMode, Color(0xFF38BDF8)) { v ->
                onUpdate { it.copy(turboMode = v) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Concurrent Downloads", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text("${settings.maxConcurrentJobs}", color = accent, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                }
                Slider(
                    value = settings.maxConcurrentJobs.toFloat(),
                    onValueChange = { v -> onUpdate { it.copy(maxConcurrentJobs = v.roundToInt().coerceIn(1, 4)) } },
                    valueRange = 1f..4f,
                    steps = 2,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Global Speed Limit", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                val presets = listOf(
                    0L to "Unlimited",
                    5L * 1024L * 1024L to "5 MB/s",
                    10L * 1024L * 1024L to "10 MB/s",
                    25L * 1024L * 1024L to "25 MB/s",
                    50L * 1024L * 1024L to "50 MB/s"
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (limit, lbl) ->
                        val active = settings.speedLimitBytesPerSec == limit
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                                .border(1.dp, if (active) accent else Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                                .clickable { onUpdate { it.copy(speedLimitBytesPerSec = limit) } }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(lbl, color = if (active) Color.White else Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x22EF4444))
                    .border(1.dp, Color(0x55F87171), RoundedCornerShape(12.dp))
                    .clickable { onClearTemp() },
                contentAlignment = Alignment.Center
            ) {
                Text("Clear Failed Jobs & Temp Files", color = Color(0xFFFCA5A5), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color.White.copy(alpha = 0.52f), fontSize = 11.5.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
        )
    }
}
