package com.ariful.euthopiar.ui.screens

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariful.euthopiar.data.MusicLyricsData
import com.ariful.euthopiar.data.SyncedLyricLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Smooth Apple-Music / Metrolist scroll physics anchored cleanly in the center of the viewport
private val MetrolistScrollEasing = CubicBezierEasing(0.41f, 0.0f, 0.12f, 0.99f)
private const val METROLIST_SCROLL_DURATION_MS = 500
private const val METROLIST_MIN_WORD_MS = 90L
private const val METROLIST_UNFOCUSED_ALPHA = 0.36f
private const val METROLIST_FINISH_SWEEP_MS = 220
private const val METROLIST_EXIT_FADE_MS = 320

// Gentle Apple Music word emphasis constants (smooth, zero jitter)
private const val APPLE_ELEVATION_EM = 0.042f
private const val APPLE_EMPHASIS_LIFT_EM = 0.045f
private const val APPLE_EMPHASIS_RISE_EM = 0.028f
private const val APPLE_EMPHASIS_SCALE_GAIN = 0.065f
private const val APPLE_EMPHASIS_MIN_WORD_MS = 950L
private const val APPLE_EMPHASIS_MAX_LEN = 8
private const val METROLIST_SPRING_ZETA = 0.78f
private const val METROLIST_SPRING_SETTLE_RATIO = 1.5f

private val ClearTextShadow = Shadow(color = Color.Transparent, offset = Offset.Zero, blurRadius = 0f)

private data class MetrolistWordTiming(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val spaceBefore: Boolean
)

private data class ClusterSubTiming(
    val startMs: Long,
    val endMs: Long,
    val fracStart: Float,
    val fracEnd: Float
)

private data class PreparedWordCluster(
    val text: String,
    val charStart: Int,
    val charEnd: Int,
    val lineIdx: Int,
    val baseX: Float,
    val baseY: Float,
    val subLayout: TextLayoutResult,
    val widthPx: Float,
    val startMs: Long,
    val endMs: Long,
    val isHeavy: Boolean,
    val glowMax: Float,
    val subTimings: List<ClusterSubTiming>
)

private data class PreparedLyricLineBase(
    val displayText: String,
    val timings: List<MetrolistWordTiming>,
    val fullLayout: TextLayoutResult,
    val lineCount: Int,
    val rowWidthPx: Int,
    val heightPx: Int
)

/**
 * Metrolist's lyric motion uses a damped, eased spring rather than a single
 * FastOutSlowIn rise. This is sampled directly from the frame clock so it
 * remains deterministic during seeks and does not accumulate animation drift.
 */
private fun metrolistSpringProgress(
    elapsedMs: Float,
    peakMs: Float,
    zeta: Float = METROLIST_SPRING_ZETA,
    settleRatio: Float = METROLIST_SPRING_SETTLE_RATIO
): Float {
    if (elapsedMs <= 0f) return 0f
    val peak = peakMs.coerceAtLeast(1f)
    val tail = peak * settleRatio
    val total = peak + tail
    if (elapsedMs >= total) return 1f

    val peakSec = peak / 1000f
    val omegaD = PI.toFloat() / peakSec
    val omega0 = omegaD / sqrt((1f - zeta * zeta).coerceAtLeast(0.01f))
    val decay = zeta * omega0
    val sampleSec = 1f / 120f
    var peakValue = 1f
    var sampleT = 0f
    while (sampleT <= peakSec) {
        peakValue = 1f - exp(-decay * sampleT) * (
            cos(omegaD * sampleT) + (decay / omegaD) * sin(omegaD * sampleT)
        )
        sampleT += sampleSec
    }

    return if (elapsedMs < peak) {
        val t = (elapsedMs / peak).coerceIn(0f, 1f)
        peakValue * FastOutSlowInEasing.transform(t)
    } else {
        val t = ((elapsedMs - peak) / tail).coerceIn(0f, 1f)
        1f + (peakValue - 1f) * 0.5f * (1f + cos(PI.toFloat() * t))
    }
}

private fun appleEmphasisGlowOpacity(fraction: Float): Float = when {
    fraction <= 0f || fraction >= 1f -> 0f
    fraction < 0.15f -> 0.8f * (fraction / 0.15f)
    fraction < 0.30f -> 0.8f + 0.2f * ((fraction - 0.15f) / 0.15f)
    fraction < 0.60f -> 1f - 0.7f * ((fraction - 0.30f) / 0.30f)
    else -> 0.3f * ((1f - fraction) / 0.40f)
}

private fun buildNormalizedTimings(
    line: SyncedLyricLine,
    nextLineTimeMs: Long
): Pair<String, List<MetrolistWordTiming>> {
    if (line.words.isEmpty()) {
        return line.text to emptyList()
    }
    val sb = StringBuilder()
    val out = ArrayList<MetrolistWordTiming>(line.words.size)
    line.words.forEachIndexed { idx, w ->
        val raw = w.text
        if (raw.isBlank()) return@forEachIndexed
        val spaceBefore = if (out.isEmpty()) false else w.spaceBefore
        if (spaceBefore && sb.isNotEmpty()) sb.append(' ')
        sb.append(raw)
        val start = w.timeMs.coerceAtLeast(0L)
        val nextStart = line.words.getOrNull(idx + 1)?.timeMs
        val fallbackEnd = nextStart ?: max(nextLineTimeMs, start + 420L)
        val rawEnd = w.endTimeMs ?: fallbackEnd
        val end = max(rawEnd, start + METROLIST_MIN_WORD_MS)
        out.add(
            MetrolistWordTiming(
                text = raw,
                startMs = start,
                endMs = end,
                spaceBefore = spaceBefore
            )
        )
    }
    val text = sb.toString().ifBlank { line.text }
    return text to out
}

/**
 * Measures fullLayout with Constraints(minWidth = safeWidth, maxWidth = safeWidth) so
 * TextAlign.Center reliably centers every lyric line symmetrically across the full row width.
 */
private fun prepareLyricLineBase(
    line: SyncedLyricLine,
    nextLineTimeMs: Long,
    style: TextStyle,
    maxWidthPx: Int,
    textMeasurer: TextMeasurer
): PreparedLyricLineBase {
    val (displayText, timings) = buildNormalizedTimings(line, nextLineTimeMs)
    val safeWidth = maxWidthPx.coerceAtLeast(40)
    val fullLayout = textMeasurer.measure(
        text = displayText,
        style = style,
        softWrap = true,
        constraints = Constraints(minWidth = safeWidth, maxWidth = safeWidth)
    )
    return PreparedLyricLineBase(
        displayText = displayText,
        timings = timings,
        fullLayout = fullLayout,
        lineCount = fullLayout.lineCount.coerceAtLeast(1),
        rowWidthPx = safeWidth,
        heightPx = fullLayout.size.height.coerceAtLeast(1)
    )
}

/**
 * Measures each word cluster cleanly using fullLayout's exact centered glyph X/Y coordinates
 * and stores normalized [0f..1f] syllable fractions in each word's OWN local coordinate space.
 * That guarantees accurate left-to-right wipes on centered and multi-line wrapped lyrics.
 */
private fun buildWordClusters(
    base: PreparedLyricLineBase,
    style: TextStyle,
    textMeasurer: TextMeasurer,
    allowEmphasis: Boolean
): List<PreparedWordCluster> {
    val timings = base.timings
    if (timings.isEmpty()) return emptyList()

    val displayText = base.displayText
    val fullLayout = base.fullLayout
    val lineCount = base.lineCount
    val centeredSubStyle = style.copy(textAlign = TextAlign.Start)

    data class RawCluster(
        val text: String,
        val charStart: Int,
        val charEnd: Int,
        val parts: List<Triple<MetrolistWordTiming, Int, Int>>
    )

    val rawClusters = mutableListOf<RawCluster>()
    var cursor = 0
    val currentParts = mutableListOf<Triple<MetrolistWordTiming, Int, Int>>()
    val currentSb = StringBuilder()
    var clusterStart = 0

    fun flushCluster() {
        if (currentParts.isNotEmpty()) {
            val end = currentParts.last().third
            rawClusters.add(
                RawCluster(
                    text = currentSb.toString(),
                    charStart = clusterStart,
                    charEnd = end,
                    parts = currentParts.toList()
                )
            )
            currentParts.clear()
            currentSb.clear()
        }
    }

    timings.forEachIndexed { idx, tok ->
        if (idx > 0 && tok.spaceBefore) {
            flushCluster()
            cursor += 1
        }
        val startOffset = cursor.coerceAtMost(displayText.length)
        val endOffset = (cursor + tok.text.length).coerceAtMost(displayText.length)
        if (currentParts.isEmpty()) clusterStart = startOffset
        currentSb.append(tok.text)
        currentParts.add(Triple(tok, startOffset, endOffset))
        cursor = endOffset
    }
    flushCluster()

    val clusters = ArrayList<PreparedWordCluster>(rawClusters.size)
    for (rc in rawClusters) {
        if (rc.text.isEmpty() || rc.charStart >= displayText.length) continue
        val safeCharStart = rc.charStart.coerceIn(0, displayText.length - 1)
        val lineIdx = fullLayout.getLineForOffset(safeCharStart).coerceIn(0, lineCount - 1)
        // Because fullLayout is measured with minWidth == maxWidth and TextAlign.Center,
        // getHorizontalPosition already returns the centered X position on that wrapped line.
        val rawStartX = fullLayout.getHorizontalPosition(safeCharStart, usePrimaryDirection = true)
        val safeCharEnd = rc.charEnd.coerceIn(safeCharStart + 1, displayText.length)
        val endLineIdx = fullLayout.getLineForOffset((safeCharEnd - 1).coerceAtLeast(safeCharStart)).coerceIn(0, lineCount - 1)
        val boxLeft = min(
            rawStartX,
            if (endLineIdx == lineIdx) fullLayout.getHorizontalPosition(safeCharEnd, usePrimaryDirection = true) else rawStartX
        )
        val baseX = boxLeft.coerceIn(0f, max(0f, base.rowWidthPx.toFloat() - 2f))
        val baseY = fullLayout.getLineTop(lineIdx)

        val subLayout = textMeasurer.measure(
            text = rc.text,
            style = centeredSubStyle,
            softWrap = false,
            maxLines = 1
        )
        val wordWidthPx = subLayout.size.width.toFloat().coerceAtLeast(1f)

        val wordStartMs = rc.parts.first().first.startMs
        val wordEndMs = rc.parts.last().first.endMs
        val wordDurMs = (wordEndMs - wordStartMs).coerceAtLeast(METROLIST_MIN_WORD_MS)
        val graphemeCount = rc.text.trim().let {
            if (it.isEmpty()) 0 else Character.codePointCount(it, 0, it.length)
        }
        val isHeavy = allowEmphasis &&
            graphemeCount in 1..APPLE_EMPHASIS_MAX_LEN &&
            wordDurMs >= APPLE_EMPHASIS_MIN_WORD_MS
        val durSec = (wordDurMs / 1000f).coerceAtLeast(0.001f)
        val glowMax = 0.42f * ((durSec - 0.95f) / 0.55f).coerceIn(0f, 1f)

        val subTimings = if (rc.parts.size <= 1) {
            listOf(
                ClusterSubTiming(
                    startMs = wordStartMs,
                    endMs = wordEndMs,
                    fracStart = 0f,
                    fracEnd = 1f
                )
            )
        } else {
            // Map timed parts to the rendered glyph width, not character count.
            // This keeps the wipe edge aligned for proportional fonts, punctuation,
            // accented characters, and scripts whose glyph widths vary significantly.
            val partWidths = rc.parts.map { (tok, _, _) ->
                textMeasurer.measure(
                    text = tok.text,
                    style = centeredSubStyle,
                    softWrap = false,
                    maxLines = 1
                ).size.width.toFloat().coerceAtLeast(0f)
            }
            val totalPartWidth = partWidths.sum().coerceAtLeast(1f)
            var widthAcc = 0f
            rc.parts.mapIndexed { pIdx, (tok, _, _) ->
                val fStart = (widthAcc / totalPartWidth).coerceIn(0f, 1f)
                widthAcc += partWidths[pIdx]
                val fEnd = if (pIdx == rc.parts.lastIndex) {
                    1f
                } else {
                    (widthAcc / totalPartWidth).coerceIn(fStart, 1f)
                }
                ClusterSubTiming(
                    startMs = tok.startMs,
                    endMs = tok.endMs,
                    fracStart = fStart,
                    fracEnd = fEnd
                )
            }
        }

        clusters.add(
            PreparedWordCluster(
                text = rc.text,
                charStart = rc.charStart,
                charEnd = rc.charEnd,
                lineIdx = lineIdx,
                baseX = baseX,
                baseY = baseY,
                subLayout = subLayout,
                widthPx = wordWidthPx,
                startMs = wordStartMs,
                endMs = wordEndMs,
                isHeavy = isHeavy,
                glowMax = glowMax,
                subTimings = subTimings
            )
        )
    }

    return clusters
}

/**
 * Computes [0f..1f] wipe progress strictly inside THIS word's local sub-timing span.
 * Completely independent of line wrapping or TextAlign.Center!
 */
private fun computeWordProgress(posMs: Long, cluster: PreparedWordCluster): Float {
    if (posMs <= cluster.startMs) return 0f
    if (posMs >= cluster.endMs) return 1f
    val subs = cluster.subTimings
    if (subs.isEmpty()) {
        val dur = (cluster.endMs - cluster.startMs).coerceAtLeast(METROLIST_MIN_WORD_MS)
        return ((posMs - cluster.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    }
    for (si in subs.indices) {
        val sub = subs[si]
        if (posMs <= sub.startMs) {
            return if (si > 0) subs[si - 1].fracEnd else 0f
        }
        if (posMs <= sub.endMs) {
            val dur = (sub.endMs - sub.startMs).coerceAtLeast(METROLIST_MIN_WORD_MS)
            val t = ((posMs - sub.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            return (sub.fracStart + (sub.fracEnd - sub.fracStart) * t).coerceIn(0f, 1f)
        }
    }
    return 1f
}

private fun computeOverallLineProgress(posMs: Long, clusters: List<PreparedWordCluster>): Float {
    if (clusters.isEmpty()) return 0f
    val first = clusters.first()
    val last = clusters.last()
    if (posMs <= first.startMs) return 0f
    if (posMs >= last.endMs) return 1f
    val total = clusters.size.toFloat()
    var sum = 0f
    for (c in clusters) {
        sum += computeWordProgress(posMs, c)
    }
    return (sum / total).coerceIn(0f, 1f)
}

@Composable
fun MetrolistLyricsView(
    lyricsData: MusicLyricsData?,
    lyricsLines: List<SyncedLyricLine>,
    clockPosMsProvider: () -> Long,
    activeLineIdx: Int,
    showIntroDots: Boolean,
    isPlaying: Boolean,
    accentColor: Color,
    syncOffsetMs: Long,
    onAdjustSync: (Long) -> Unit,
    onResetSync: () -> Unit,
    onSeekToLine: (Long) -> Unit,
    topEdgeColor: Color = Color(0xFF101014),
    bottomEdgeColor: Color = Color(0xFF0A0A0D),
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val textMeasurer = rememberTextMeasurer()
    var manualHoldUntilMs by remember { mutableLongStateOf(0L) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    val scrollTargetIdx by remember(lyricsLines) {
        derivedStateOf {
            // Let the list settle before the next timed word begins.
            val presentationLeadMs = 160L
            lyricsLines.indexOfLast { clockPosMsProvider() + presentationLeadMs >= it.timeMs }
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            manualHoldUntilMs = SystemClock.elapsedRealtime() + 3_500L
        }
    }

    // Keep the active lyric centered like Metrolist's 50% anchor.
    LaunchedEffect(scrollTargetIdx, lyricsLines.size) {
        if (scrollTargetIdx < 0 || lyricsLines.isEmpty()) return@LaunchedEffect
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs < manualHoldUntilMs) return@LaunchedEffect

        isProgrammaticScroll = true
        try {
            val layoutInfo = listState.layoutInfo
            val viewportH = layoutInfo.viewportSize.height
            if (viewportH <= 0) {
                listState.scrollToItem(scrollTargetIdx)
                return@LaunchedEffect
            }
            val anchorY = viewportH * 0.50f
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTargetIdx }
            if (visibleItem != null) {
                val targetTop = anchorY - (visibleItem.size / 2f)
                val delta = visibleItem.offset - targetTop
                if (abs(delta) > 2f) {
                    listState.animateScrollBy(
                        value = delta,
                        animationSpec = tween(
                            durationMillis = METROLIST_SCROLL_DURATION_MS,
                            easing = MetrolistScrollEasing
                        )
                    )
                }
            } else {
                listState.scrollToItem(index = scrollTargetIdx, scrollOffset = 0)
                withFrameNanos { }
                val freshLayout = listState.layoutInfo
                val freshAnchorY = freshLayout.viewportSize.height * 0.50f
                val freshItem = freshLayout.visibleItemsInfo.firstOrNull { it.index == scrollTargetIdx }
                if (freshItem != null) {
                    val targetTop = freshAnchorY - (freshItem.size / 2f)
                    val delta = freshItem.offset - targetTop
                    if (abs(delta) > 2f) {
                        listState.animateScrollBy(
                            value = delta,
                            animationSpec = tween(
                                durationMillis = METROLIST_SCROLL_DURATION_MS,
                                easing = MetrolistScrollEasing
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            isProgrammaticScroll = false
        }
    }

    val wordAccent = Color.White
    val glowTint = remember(accentColor) {
        lerp(Color.White, accentColor, 0.28f)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Centered / Balanced provider & sync offset bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val sourceLabel = buildString {
                append(lyricsData?.provider?.takeIf { it.isNotBlank() } ?: "Synced")
                if (lyricsData?.hasWordSync == true) append(" · Word Sync")
            }
            Text(
                text = sourceLabel,
                color = Color.White.copy(alpha = 0.48f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "−0.2s",
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onAdjustSync(-200L) }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                if (syncOffsetMs != 0L) {
                    Text(
                        text = "%+.1fs".format(syncOffsetMs / 1000f),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onResetSync() }
                            .padding(horizontal = 4.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "+0.2s",
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onAdjustSync(200L) }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val density = LocalDensity.current
            val horizontalPad = 18.dp
            val lineMaxWidthPx = remember(constraints.maxWidth, density) {
                with(density) { (constraints.maxWidth - (horizontalPad * 2).roundToPx()).coerceAtLeast(80) }
            }

            if (showIntroDots) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = maxHeight * 0.24f)
                ) {
                    MetrolistInterludeDotsV2(
                        color = Color.White.copy(alpha = 0.85f),
                        isPlaying = isPlaying
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(
                    top = maxHeight * 0.36f,
                    bottom = maxHeight * 0.44f,
                    start = horizontalPad,
                    end = horizontalPad
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                itemsIndexed(lyricsLines, key = { idx, ln -> "${ln.timeMs}-$idx" }) { idx, line ->
                    val isActive = idx == activeLineIdx
                    val nextLineTimeMs = remember(lyricsLines, idx, line) {
                        line.endTimeMs
                            ?: lyricsLines.getOrNull(idx + 1)?.timeMs
                            ?: (line.timeMs + 4_000L)
                    }
                    val distanceFromActive = if (activeLineIdx >= 0) abs(idx - activeLineIdx) else 0
                    val hasRealWordSync = lyricsData?.hasWordSync == true && line.words.isNotEmpty()
                    MetrolistLyricRow(
                        lineIdx = idx,
                        line = line,
                        nextLineTimeMs = nextLineTimeMs,
                        isActive = isActive,
                        isPast = activeLineIdx >= 0 && idx < activeLineIdx,
                        distanceFromActive = distanceFromActive,
                        hasRealWordSync = hasRealWordSync,
                        maxWidthPx = lineMaxWidthPx,
                        textMeasurer = textMeasurer,
                        clockPosMsProvider = clockPosMsProvider,
                        litColor = wordAccent,
                        glowTint = glowTint,
                        onClick = {
                            manualHoldUntilMs = 0L
                            onSeekToLine(line.timeMs)
                        }
                    )
                }
            }

            // Soft top & bottom fade scrims
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to topEdgeColor.copy(alpha = 0.90f),
                            1f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(42.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to bottomEdgeColor.copy(alpha = 0.92f)
                        )
                    )
            )
        }
    }
}

@Composable
private fun MetrolistLyricRow(
    lineIdx: Int,
    line: SyncedLyricLine,
    nextLineTimeMs: Long,
    isActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
    hasRealWordSync: Boolean,
    maxWidthPx: Int,
    textMeasurer: TextMeasurer,
    clockPosMsProvider: () -> Long,
    litColor: Color,
    glowTint: Color,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val isBg = line.isBackground
    // Centered lyric typography aligned cleanly in the middle across all lines
    val lyricStyle = remember(isBg) {
        TextStyle(
            fontSize = if (isBg) 19.sp else 26.sp,
            lineHeight = if (isBg) 26.sp else 35.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = if (isBg) FontWeight.SemiBold else FontWeight.Bold,
            fontStyle = if (isBg) FontStyle.Italic else FontStyle.Normal,
            textAlign = TextAlign.Center,
            letterSpacing = (-0.25).sp
        )
    }
    val fontSizePx = remember(lyricStyle, density) { with(density) { lyricStyle.fontSize.toPx() } }

    val preparedBase = remember(lineIdx, line, nextLineTimeMs, lyricStyle, maxWidthPx) {
        prepareLyricLineBase(
            line = line,
            nextLineTimeMs = nextLineTimeMs,
            style = lyricStyle,
            maxWidthPx = maxWidthPx,
            textMeasurer = textMeasurer
        )
    }

    val finishProgress = remember(lineIdx, line.timeMs) { Animatable(0f) }
    val exitColorFade = remember(lineIdx, line.timeMs) { Animatable(if (isActive) 0f else 1f) }
    var wasActiveOnce by remember(lineIdx, line.timeMs) { mutableStateOf(false) }
    val lastLineProgressRef = remember(lineIdx, line.timeMs) { FloatArray(1) }

    LaunchedEffect(isActive, hasRealWordSync) {
        if (!hasRealWordSync) {
            wasActiveOnce = false
            exitColorFade.snapTo(if (isActive) 0f else 1f)
            return@LaunchedEffect
        }
        if (isActive) {
            wasActiveOnce = true
            exitColorFade.snapTo(0f)
        } else if (wasActiveOnce) {
            val startP = lastLineProgressRef[0].coerceIn(0f, 1f)
            if (startP < 0.99f) {
                finishProgress.snapTo(startP)
                finishProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = METROLIST_FINISH_SWEEP_MS,
                        easing = FastOutSlowInEasing
                    )
                )
            } else {
                finishProgress.snapTo(1f)
            }
            exitColorFade.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = METROLIST_EXIT_FADE_MS,
                    easing = FastOutSlowInEasing
                )
            )
        } else {
            exitColorFade.snapTo(1f)
        }
    }

    val isFinishing by remember(lineIdx, line.timeMs) {
        derivedStateOf { hasRealWordSync && !isActive && wasActiveOnce && exitColorFade.value < 0.999f }
    }
    val useActiveWordCanvas = hasRealWordSync && (isActive || isFinishing)

    // Pre-compute word clusters once per prepared line so activation never stutters on layout measurement
    val clusters = remember(preparedBase, hasRealWordSync) {
        if (hasRealWordSync) {
            buildWordClusters(
                base = preparedBase,
                style = lyricStyle,
                textMeasurer = textMeasurer,
                allowEmphasis = !isBg
            )
        } else {
            emptyList()
        }
    }

    val lineAlpha by animateFloatAsState(
        targetValue = when {
            isActive -> 1.0f
            isBg -> 0.28f
            distanceFromActive <= 1 -> 0.48f
            distanceFromActive == 2 -> 0.32f
            isPast -> 0.24f
            else -> 0.22f
        },
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "mlLineAlpha"
    )
    val lineScale by animateFloatAsState(
        targetValue = when {
            isActive && !isBg -> 1.055f
            isActive -> 1.03f
            else -> 0.975f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "mlLineScale"
    )
    val liftTargetPx = with(density) { if (isActive) (-2.5).dp.toPx() else 0f }
    val lineLiftPx by animateFloatAsState(
        targetValue = liftTargetPx,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 340f),
        label = "mlLineLift"
    )

    val unlitColor = remember(litColor, isBg) {
        litColor.copy(alpha = if (isBg) 0.28f else METROLIST_UNFOCUSED_ALPHA)
    }
    val unlitBrush = remember(unlitColor) { SolidColor(unlitColor) }
    val litBrush = remember(litColor) { SolidColor(litColor) }
    val extraPadPx = with(density) { 10.dp.toPx() }
    val heightDp = with(density) { (preparedBase.heightPx + extraPadPx * 2f).toDp() }
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp)
        ) {
            if (!useActiveWordCanvas || clusters.isEmpty()) {
                val layoutW = preparedBase.fullLayout.size.width.toFloat().coerceAtLeast(1f)
                val layoutH = preparedBase.fullLayout.size.height.toFloat().coerceAtLeast(1f)
                val horizontalOffset = ((size.width - layoutW) * 0.5f).coerceAtLeast(0f)
                val posMs = clockPosMsProvider()
                val lineSpanMs = (nextLineTimeMs - line.timeMs).coerceAtLeast(400L).toFloat()
                val lineProgress = if (isActive) ((posMs - line.timeMs).toFloat() / lineSpanMs).coerceIn(0f, 1f) else 1f
                val pivot = Offset(size.width * 0.5f, size.height * 0.5f)
                withTransform({
                    translate(0f, lineLiftPx)
                    scale(lineScale, lineScale, pivot = pivot)
                }) {
                    if (isActive) {
                        drawText(
                            textLayoutResult = preparedBase.fullLayout,
                            color = glowTint.copy(alpha = 0.16f + 0.14f * lineProgress),
                            topLeft = Offset(horizontalOffset, extraPadPx + 1.5f)
                        )
                        val activeBrush = if (preparedBase.lineCount <= 1) {
                            val glyphLeft = horizontalOffset + preparedBase.fullLayout.getLineLeft(0)
                            val glyphRight = horizontalOffset + preparedBase.fullLayout.getLineRight(0)
                            val glyphWidth = (glyphRight - glyphLeft).coerceAtLeast(24f)
                            val feather = max(24f, glyphWidth * 0.20f)
                            val edgeX = glyphLeft - feather * 0.5f + (glyphWidth + feather) * lineProgress
                            Brush.linearGradient(
                                0.0f to litColor,
                                0.22f to litColor,
                                0.85f to litColor.copy(alpha = 0.36f),
                                1.0f to litColor.copy(alpha = 0.36f),
                                start = Offset(edgeX - feather * 0.5f, 0f),
                                end = Offset(edgeX + feather * 0.5f, 0f)
                            )
                        } else {
                            val feather = max(28f, layoutH * 0.26f)
                            val edgeY = extraPadPx - feather * 0.4f + (layoutH + feather * 0.8f) * lineProgress
                            Brush.verticalGradient(
                                0.0f to litColor,
                                0.25f to litColor,
                                0.85f to litColor.copy(alpha = 0.38f),
                                1.0f to litColor.copy(alpha = 0.38f),
                                startY = edgeY - feather * 0.5f,
                                endY = edgeY + feather * 0.5f
                            )
                        }
                        drawText(
                            textLayoutResult = preparedBase.fullLayout,
                            brush = activeBrush,
                            topLeft = Offset(horizontalOffset, extraPadPx),
                            shadow = ClearTextShadow
                        )
                    } else {
                        drawText(
                            textLayoutResult = preparedBase.fullLayout,
                            color = litColor.copy(alpha = lineAlpha),
                            topLeft = Offset(horizontalOffset, extraPadPx)
                        )
                    }
                }
                return@Canvas
            }

            val posMs = clockPosMsProvider()
            if (isActive) {
                lastLineProgressRef[0] = computeOverallLineProgress(posMs, clusters)
            }

            val fadeOut = exitColorFade.value.coerceIn(0f, 1f)
            val pastColor = if (fadeOut <= 0.001f) litColor else lerp(litColor, unlitColor, fadeOut)
            val pastBrush = if (fadeOut <= 0.001f) litBrush else SolidColor(pastColor)
            val elevAmount = fontSizePx * APPLE_ELEVATION_EM
            val releaseFactor = if (isActive) 1f else (1f - fadeOut)
            val layoutShiftX = ((size.width - preparedBase.rowWidthPx.toFloat()) * 0.5f).coerceAtLeast(0f)

            for (i in clusters.indices) {
                val c = clusters[i]
                val progress = if (isActive) {
                    computeWordProgress(posMs, c)
                } else {
                    max(computeWordProgress(posMs, c), finishProgress.value)
                }

                var scale = 1f
                var offsetY = 0f
                var heavyGlowAlpha = 0f

                if (c.isHeavy && posMs >= c.startMs) {
                    val responseSec = ((c.endMs - c.startMs) / 1000f).coerceIn(0.28f, 2.8f)
                    val spanMs = max(620f, responseSec * 1950f)
                    val frac = ((posMs - c.startMs).toFloat() / spanMs).coerceIn(0f, 1f)
                    heavyGlowAlpha = c.glowMax * appleEmphasisGlowOpacity(frac) * releaseFactor
                    val elapsedMs = (posMs - c.startMs).toFloat().coerceAtLeast(0f)
                    val liftSp = metrolistSpringProgress(
                        elapsedMs = elapsedMs,
                        peakMs = responseSec * 1000f,
                    )
                    val holdMs = (responseSec * 450f).coerceIn(150f, 900f)
                    val pulse = liftSp * (1f - metrolistSpringProgress(
                        elapsedMs = elapsedMs - holdMs,
                        peakMs = responseSec * 1000f,
                    ))
                    scale = 1f + APPLE_EMPHASIS_SCALE_GAIN * pulse * releaseFactor
                    offsetY = -(APPLE_EMPHASIS_LIFT_EM * fontSizePx * liftSp + APPLE_EMPHASIS_RISE_EM * fontSizePx * pulse) * releaseFactor
                } else if (posMs >= c.startMs) {
                    val rise = metrolistSpringProgress(
                        elapsedMs = (posMs - c.startMs).toFloat(),
                        peakMs = 280f,
                    )
                    offsetY = -elevAmount * rise * releaseFactor
                }

                val topLeft = Offset(c.baseX + layoutShiftX, c.baseY + extraPadPx + offsetY)
                val pivot = Offset(c.widthPx * 0.5f, c.subLayout.size.height * 0.55f)

                val drawWordBlock: androidx.compose.ui.graphics.drawscope.DrawScope.(Offset) -> Unit = { origin ->
                    if (heavyGlowAlpha > 0.025f) {
                        drawText(
                            textLayoutResult = c.subLayout,
                            topLeft = Offset(origin.x, origin.y + 1.5f),
                            color = glowTint.copy(alpha = (heavyGlowAlpha * 0.42f).coerceIn(0f, 0.36f)),
                            shadow = ClearTextShadow
                        )
                    }
                    when {
                        progress >= 0.995f -> {
                            drawText(
                                textLayoutResult = c.subLayout,
                                topLeft = origin,
                                brush = pastBrush,
                                shadow = ClearTextShadow
                            )
                        }
                        progress <= 0.005f -> {
                            drawText(
                                textLayoutResult = c.subLayout,
                                topLeft = origin,
                                brush = unlitBrush,
                                shadow = ClearTextShadow
                            )
                        }
                        else -> {
                            // Local word-space karaoke wipe: sweeps seamlessly from left edge to right edge
                            val featherPx = min(fontSizePx * 0.72f, max(10f, c.widthPx * 0.38f))
                            val sweepEdgeX = origin.x - featherPx * 0.5f + (c.widthPx + featherPx) * progress
                            val halfFeather = featherPx * 0.5f
                            val wipeBrush = Brush.linearGradient(
                                0.0f to pastColor,
                                0.15f to pastColor,
                                0.85f to unlitColor,
                                1.0f to unlitColor,
                                start = Offset(sweepEdgeX - halfFeather, 0f),
                                end = Offset(sweepEdgeX + halfFeather, 0f)
                            )
                            drawText(
                                textLayoutResult = c.subLayout,
                                topLeft = origin,
                                brush = wipeBrush,
                                shadow = ClearTextShadow
                            )
                        }
                    }
                }

                if (scale > 1.001f) {
                    withTransform({
                        translate(topLeft.x, topLeft.y)
                        scale(scale, scale, pivot = pivot)
                    }) {
                        drawWordBlock(Offset.Zero)
                    }
                } else {
                    drawWordBlock(topLeft)
                }
            }
        }
    }
}

@Composable
private fun MetrolistInterludeDotsV2(
    color: Color,
    isPlaying: Boolean
) {
    val transition = rememberInfiniteTransition(label = "mlInterludeV2")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mlInterludePhaseV2"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        val wave = if (isPlaying) {
                            ((sin((phaseState.value * 2f * PI - idx * 0.85f)).toFloat() + 1f) * 0.5f)
                        } else {
                            0.28f
                        }
                        val s = 0.78f + wave * 0.34f
                        scaleX = s
                        scaleY = s
                        alpha = 0.25f + wave * 0.70f
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
