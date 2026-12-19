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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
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
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

// Exact Metrolist scroll physics from LyricsScrollAnimation.kt
private val MetrolistScrollEasing = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)
private const val METROLIST_SCROLL_DURATION_MS = 500
private const val METROLIST_MIN_WORD_MS = 100L
private const val METROLIST_UNFOCUSED_ALPHA = 0.35f
private const val METROLIST_FINISH_SWEEP_MS = 250
private const val METROLIST_EXIT_FADE_MS = 380

// Exact Metrolist Apple word-level emphasis constants from Apple.kt
private const val APPLE_ELEVATION_EM = 0.05f
private const val APPLE_EMPHASIS_LIFT_EM = 0.05f
private const val APPLE_EMPHASIS_RISE_EM = 0.032f
private const val APPLE_EMPHASIS_SCALE_GAIN = 0.075f
private const val APPLE_EMPHASIS_MIN_WORD_MS = 1_000L
private const val APPLE_EMPHASIS_MAX_LEN = 7

private val TransparentWhite = Color.White.copy(alpha = 0f)
private val TransparentWhiteBrush = SolidColor(TransparentWhite)
private val ClearTextShadow = Shadow(color = Color.Transparent, offset = Offset.Zero, blurRadius = 0f)

private data class MetrolistWordTiming(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val spaceBefore: Boolean
)

private data class PreparedWordCluster(
    val text: String,
    val charStart: Int,
    val charEnd: Int,
    val lineIdx: Int,
    val localStartX: Float,
    val localEndX: Float,
    val baseX: Float,
    val baseY: Float,
    val subLayout: TextLayoutResult,
    val startMs: Long,
    val endMs: Long,
    val isHeavy: Boolean,
    val intensity: Float,
    val glowMax: Float,
    val subTimings: List<ClusterSubTiming>
)

private data class ClusterSubTiming(
    val startMs: Long,
    val endMs: Long,
    val localStartX: Float,
    val localEndX: Float
)

private data class PreparedLyricLineLayout(
    val displayText: String,
    val fullLayout: TextLayoutResult,
    val lineCount: Int,
    val lineLefts: FloatArray,
    val lineStarts: FloatArray,
    val lineWidths: FloatArray,
    val totalLineWidth: Float,
    val clusters: List<PreparedWordCluster>,
    val rowWidthPx: Int,
    val heightPx: Int
)

/**
 * Critically damped spring curve matching Metrolist Apple.kt:
 *   f(t) = 1 - (1 + i) * exp(-i), where i = 2*pi*t / responseSec
 */
private fun appleEmphasisSpring(tSec: Float, responseSec: Float): Float {
    if (tSec <= 0f) return 0f
    val i = (2f * PI.toFloat() * tSec) / max(0.001f, responseSec)
    return 1f - (1f + i) * exp(-i)
}

/**
 * Soft bloom glow envelope matching Metrolist Apple.kt emphasisGlowOpacity()
 */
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
    if (line.words.isNotEmpty()) {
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

    // Line-synced LRC fallback: distribute evenly across the line duration by character weight
    val rawWords = line.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (rawWords.isEmpty()) return line.text to emptyList()
    val spanMs = (nextLineTimeMs - line.timeMs).coerceIn(600L, 9_000L)
    val usableMs = (spanMs * 0.92f).toLong().coerceAtLeast(450L)
    val weights = rawWords.map { w ->
        val pause = when (w.lastOrNull()) {
            ',', ';', ':' -> 1.1f
            '.', '!', '?' -> 1.6f
            else -> 0f
        }
        w.length.coerceAtLeast(1).toFloat() + pause
    }
    val totalWeight = weights.sum().coerceAtLeast(1f)
    var cursor = line.timeMs.toFloat()
    val out = rawWords.mapIndexed { idx, w ->
        val slice = (weights[idx] / totalWeight) * usableMs
        val start = cursor.toLong()
        cursor += slice
        val end = max(cursor.toLong(), start + METROLIST_MIN_WORD_MS)
        MetrolistWordTiming(
            text = w,
            startMs = start,
            endMs = end,
            spaceBefore = idx > 0
        )
    }
    return rawWords.joinToString(" ") to out
}

/**
 * Measures the EXACT same TextLayoutResult used for both inactive and active rendering,
 * guaranteeing zero font-weight shift, zero size jump, and zero line-wrap reflow.
 * Multi-syllable tokens with `spaceBefore == false` are grouped into one drawn cluster
 * so ligatures (Bengali/Hindi/Arabic) and kerning remain 100% intact.
 */
private fun prepareLyricLineLayout(
    line: SyncedLyricLine,
    nextLineTimeMs: Long,
    style: TextStyle,
    maxWidthPx: Int,
    textMeasurer: TextMeasurer,
    allowEmphasis: Boolean
): PreparedLyricLineLayout {
    val (displayText, timings) = buildNormalizedTimings(line, nextLineTimeMs)
    val safeWidth = maxWidthPx.coerceAtLeast(40)
    val fullLayout = textMeasurer.measure(
        text = displayText,
        style = style,
        softWrap = true,
        constraints = Constraints(maxWidth = safeWidth)
    )
    val lineCount = fullLayout.lineCount.coerceAtLeast(1)
    val lineLefts = FloatArray(lineCount)
    val lineStarts = FloatArray(lineCount)
    val lineWidths = FloatArray(lineCount)
    var runningStart = 0f
    for (li in 0 until lineCount) {
        val left = fullLayout.getLineLeft(li)
        val right = fullLayout.getLineRight(li)
        val w = (right - left).coerceAtLeast(1f)
        lineLefts[li] = left
        lineStarts[li] = runningStart
        lineWidths[li] = w
        runningStart += w
    }

    // Group syllable tokens belonging to the same word (spaceBefore == false)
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
            cursor += 1 // single space separator inserted by buildNormalizedTimings
        }
        val startOffset = cursor.coerceAtMost(displayText.length)
        val endOffset = (cursor + tok.text.length).coerceAtMost(displayText.length)
        if (currentParts.isEmpty()) clusterStart = startOffset
        currentSb.append(tok.text)
        currentParts.add(Triple(tok, startOffset, endOffset))
        cursor = endOffset
    }
    flushCluster()

    fun globalXForOffset(offset: Int): Float {
        if (displayText.isEmpty()) return 0f
        val safeOff = offset.coerceIn(0, displayText.length)
        val lineIdx = if (safeOff >= displayText.length) {
            lineCount - 1
        } else {
            fullLayout.getLineForOffset(safeOff).coerceIn(0, lineCount - 1)
        }
        val xInLine = if (safeOff >= displayText.length) {
            fullLayout.getLineRight(lineIdx)
        } else {
            fullLayout.getHorizontalPosition(safeOff, usePrimaryDirection = true)
        }
        return lineStarts[lineIdx] + (xInLine - lineLefts[lineIdx]).coerceIn(0f, lineWidths[lineIdx])
    }

    val clusters = ArrayList<PreparedWordCluster>(rawClusters.size)
    for (rc in rawClusters) {
        if (rc.text.isEmpty() || rc.charStart >= displayText.length) continue
        val lineIdx = fullLayout.getLineForOffset(rc.charStart.coerceIn(0, displayText.length - 1))
            .coerceIn(0, lineCount - 1)
        val baseX = fullLayout.getHorizontalPosition(rc.charStart, usePrimaryDirection = true)
        val baseY = fullLayout.getLineTop(lineIdx)
        val subLayout = textMeasurer.measure(
            text = rc.text,
            style = style,
            softWrap = false,
            maxLines = 1
        )
        val localStartX = lineStarts[lineIdx] + (baseX - lineLefts[lineIdx]).coerceIn(0f, lineWidths[lineIdx])
        val localEndX = (localStartX + subLayout.size.width.toFloat()).coerceAtMost(lineStarts[lineIdx] + lineWidths[lineIdx] + 2f)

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
        val intensity = (durSec - 1f).coerceIn(0f, 1f)
        val glowMax = 0.48f * ((durSec - 1f) / 0.5f).coerceIn(0f, 1f)

        val subTimings = rc.parts.map { (tok, sOff, eOff) ->
            val sx = if (rc.parts.size == 1) localStartX else globalXForOffset(sOff).coerceIn(localStartX, localEndX)
            val ex = if (rc.parts.size == 1) localEndX else max(sx + 1f, globalXForOffset(eOff).coerceIn(sx, localEndX))
            ClusterSubTiming(
                startMs = tok.startMs,
                endMs = tok.endMs,
                localStartX = sx,
                localEndX = ex
            )
        }

        clusters.add(
            PreparedWordCluster(
                text = rc.text,
                charStart = rc.charStart,
                charEnd = rc.charEnd,
                lineIdx = lineIdx,
                localStartX = localStartX,
                localEndX = max(localStartX + 1f, localEndX),
                baseX = baseX,
                baseY = baseY,
                subLayout = subLayout,
                startMs = wordStartMs,
                endMs = wordEndMs,
                isHeavy = isHeavy,
                intensity = intensity,
                glowMax = glowMax,
                subTimings = subTimings
            )
        )
    }

    return PreparedLyricLineLayout(
        displayText = displayText,
        fullLayout = fullLayout,
        lineCount = lineCount,
        lineLefts = lineLefts,
        lineStarts = lineStarts,
        lineWidths = lineWidths,
        totalLineWidth = runningStart.coerceAtLeast(1f),
        clusters = clusters,
        rowWidthPx = safeWidth,
        heightPx = fullLayout.size.height.coerceAtLeast(1)
    )
}

/**
 * Computes continuous global pixel wiper position `curGX` across the line
 * strictly from word/syllable timestamps — mirrors Metrolist `syllableWipePosition()`.
 */
private fun computeLineWiperX(
    posMs: Long,
    prepared: PreparedLyricLineLayout
): Float {
    val clusters = prepared.clusters
    if (clusters.isEmpty()) return 0f
    val firstStart = clusters.first().startMs
    if (posMs <= firstStart) return 0f
    val last = clusters.last()
    if (posMs >= last.endMs) return prepared.totalLineWidth

    for (ci in clusters.indices) {
        val cluster = clusters[ci]
        val subs = cluster.subTimings
        for (si in subs.indices) {
            val sub = subs[si]
            if (posMs < sub.startMs) {
                return if (si > 0) subs[si - 1].localEndX else if (ci > 0) clusters[ci - 1].localEndX else 0f
            }
            if (posMs <= sub.endMs) {
                val dur = (sub.endMs - sub.startMs).coerceAtLeast(METROLIST_MIN_WORD_MS)
                val progress = ((posMs - sub.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                return sub.localStartX + (sub.localEndX - sub.localStartX) * progress
            }
        }
        val nextStart = clusters.getOrNull(ci + 1)?.startMs
        if (nextStart != null && posMs < nextStart) {
            return cluster.localEndX
        }
    }
    return prepared.totalLineWidth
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
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val textMeasurer = rememberTextMeasurer()
    var manualHoldUntilMs by remember { mutableLongStateOf(0L) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            manualHoldUntilMs = SystemClock.elapsedRealtime() + 3_500L
        }
    }

    // Metrolist exact scroll behavior: anchor active line at 35% of viewport height
    // with CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f) over 500ms.
    LaunchedEffect(activeLineIdx, lyricsLines.size) {
        if (activeLineIdx < 0 || lyricsLines.isEmpty()) return@LaunchedEffect
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs < manualHoldUntilMs) return@LaunchedEffect

        isProgrammaticScroll = true
        try {
            val layoutInfo = listState.layoutInfo
            val viewportH = layoutInfo.viewportSize.height
            if (viewportH <= 0) {
                listState.scrollToItem(activeLineIdx)
                return@LaunchedEffect
            }
            val anchorY = (viewportH * 0.35f)
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeLineIdx }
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
                val targetOffset = -(anchorY - 48f).roundToInt().coerceAtLeast(0)
                listState.animateScrollToItem(index = activeLineIdx, scrollOffset = targetOffset)
            }
        } catch (_: Exception) {
        } finally {
            isProgrammaticScroll = false
        }
    }

    val wordAccent = remember(accentColor) {
        Color.White
    }
    val glowTint = remember(accentColor) {
        lerp(Color.White, accentColor, 0.25f)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Minimal provider & sync offset bar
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
                color = Color.White.copy(alpha = 0.45f),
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

        // Single GPU Offscreen viewport fading edge mask (real Metrolist style:
        // lets dynamic artwork gradient shine cleanly underneath top & bottom fades!)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.12f to Color.Black,
                            0.84f to Color.Black,
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
            val density = LocalDensity.current
            val horizontalPad = 14.dp
            val lineMaxWidthPx = remember(constraints.maxWidth, density) {
                with(density) { (constraints.maxWidth - (horizontalPad * 2).roundToPx()).coerceAtLeast(80) }
            }

            if (showIntroDots) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = horizontalPad + 4.dp, top = 26.dp)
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
                contentPadding = PaddingValues(
                    top = maxHeight * 0.28f,
                    bottom = maxHeight * 0.52f,
                    start = horizontalPad,
                    end = horizontalPad
                ),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                itemsIndexed(lyricsLines, key = { idx, ln -> "${ln.timeMs}-$idx" }) { idx, line ->
                    val isActive = idx == activeLineIdx
                    val nextLineTimeMs = remember(lyricsLines, idx, line) {
                        line.endTimeMs
                            ?: lyricsLines.getOrNull(idx + 1)?.timeMs
                            ?: (line.timeMs + 4_000L)
                    }
                    val hasRealWordSync = lyricsData?.hasWordSync == true && line.words.isNotEmpty()
                    val rowMaxWidthPx = if (line.isBackground) {
                        (lineMaxWidthPx - with(density) { 12.dp.roundToPx() }).coerceAtLeast(80)
                    } else {
                        lineMaxWidthPx
                    }
                    MetrolistLyricRow(
                        line = line,
                        nextLineTimeMs = nextLineTimeMs,
                        isActive = isActive,
                        isPast = activeLineIdx >= 0 && idx < activeLineIdx,
                        hasRealWordSync = hasRealWordSync,
                        maxWidthPx = rowMaxWidthPx,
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
        }
    }
}

@Composable
private fun MetrolistLyricRow(
    line: SyncedLyricLine,
    nextLineTimeMs: Long,
    isActive: Boolean,
    isPast: Boolean,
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
    // Exact SAME TextStyle across active/past/upcoming — zero jump, zero reflow!
    val lyricStyle = remember(isBg) {
        TextStyle(
            fontSize = if (isBg) 20.sp else 27.sp,
            lineHeight = if (isBg) 27.sp else 35.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = if (isBg) FontWeight.SemiBold else FontWeight.Bold,
            fontStyle = if (isBg) FontStyle.Italic else FontStyle.Normal,
            textAlign = TextAlign.Start,
            letterSpacing = (-0.3).sp
        )
    }
    val fontSizePx = remember(lyricStyle, density) { with(density) { lyricStyle.fontSize.toPx() } }
    // Real Metrolist Apple.kt feather width: exactly 1.0 * fontSizePx in pixels (identical across short & long words!)
    val gradientWidthPx = fontSizePx * 1.0f
    val halfGradPx = gradientWidthPx * 0.5f

    val prepared = remember(line, nextLineTimeMs, lyricStyle, maxWidthPx, hasRealWordSync) {
        prepareLyricLineLayout(
            line = line,
            nextLineTimeMs = nextLineTimeMs,
            style = lyricStyle,
            maxWidthPx = maxWidthPx,
            textMeasurer = textMeasurer,
            allowEmphasis = hasRealWordSync && !isBg
        )
    }

    // Track whether this line just finished so the wiper smoothly completes to lineEndX
    // and fades lit -> unlit instead of snapping instantly off!
    val finishWipeX = remember(line.timeMs) { Animatable(0f) }
    val exitColorFade = remember(line.timeMs) { Animatable(if (isActive) 0f else 1f) }
    var wasActiveOnce by remember(line.timeMs) { mutableStateOf(false) }
    val lastActiveXRef = remember(line.timeMs) { FloatArray(1) }

    LaunchedEffect(isActive) {
        if (isActive) {
            wasActiveOnce = true
            exitColorFade.snapTo(0f)
        } else if (wasActiveOnce) {
            val startX = lastActiveXRef[0].coerceIn(0f, prepared.totalLineWidth)
            if (startX in 1f..(prepared.totalLineWidth - 1f)) {
                finishWipeX.snapTo(startX)
                finishWipeX.animateTo(
                    targetValue = prepared.totalLineWidth,
                    animationSpec = tween(
                        durationMillis = METROLIST_FINISH_SWEEP_MS,
                        easing = LinearEasing
                    )
                )
            } else {
                finishWipeX.snapTo(prepared.totalLineWidth)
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

    val isFinishing by remember(isActive) {
        derivedStateOf { !isActive && wasActiveOnce && exitColorFade.value < 0.999f }
    }
    val useActiveCanvas = isActive || isFinishing

    // Gentle Metrolist scale transition (no bouncy hop)
    val lineScale by animateFloatAsState(
        targetValue = if (isActive) 1.0f else 0.965f,
        animationSpec = tween(durationMillis = 360, easing = MetrolistScrollEasing),
        label = "mlLineScale"
    )
    val inactiveAlpha by animateFloatAsState(
        targetValue = if (isBg) 0.28f else if (isPast) 0.30f else METROLIST_UNFOCUSED_ALPHA,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "mlInactiveAlpha"
    )

    val unlitColor = remember(litColor, isBg) {
        litColor.copy(alpha = if (isBg) 0.28f else METROLIST_UNFOCUSED_ALPHA)
    }
    val extraPadPx = with(density) { 8.dp.toPx() }
    val heightDp = with(density) { (prepared.heightPx + extraPadPx * 2f).toDp() }
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isBg) 12.dp else 0.dp)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0.5f)
                scaleX = lineScale
                scaleY = lineScale
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp)
        ) {
            if (!useActiveCanvas || prepared.clusters.isEmpty()) {
                // Ultra-fast single drawText pass for inactive lines (zero gradient overhead!)
                drawText(
                    textLayoutResult = prepared.fullLayout,
                    color = litColor.copy(alpha = if (isActive) 1f else inactiveAlpha),
                    topLeft = Offset(0f, extraPadPx)
                )
                return@Canvas
            }

            val posMs = clockPosMsProvider()
            val curGX = if (isActive) {
                computeLineWiperX(posMs, prepared).also { lastActiveXRef[0] = it }
            } else {
                finishWipeX.value
            }

            val fadeOut = exitColorFade.value.coerceIn(0f, 1f)
            val pastColor = if (fadeOut <= 0f) litColor else lerp(litColor, unlitColor, fadeOut)
            val pastBrush = SolidColor(pastColor)
            val unlitBrush = SolidColor(unlitColor)
            val elevAmount = fontSizePx * APPLE_ELEVATION_EM
            val releaseFactor = if (isActive) 1f else (1f - fadeOut)

            val clusters = prepared.clusters
            // Pass 1: subtle soft glow ONLY for long emphasized words mid-hold (matching Apple.kt)
            for (i in clusters.indices) {
                val c = clusters[i]
                if (!c.isHeavy || posMs < c.startMs) continue
                val responseSec = ((c.endMs - c.startMs) / 1000f).coerceIn(0.25f, 3f)
                val spanMs = max(600f, responseSec * 2000f)
                val frac = ((posMs - c.startMs).toFloat() / spanMs).coerceIn(0f, 1f)
                val glowAlpha = c.glowMax * appleEmphasisGlowOpacity(frac) * releaseFactor
                if (glowAlpha <= 0.01f) continue

                val elapsedSec = ((posMs - c.startMs).toFloat() / 1000f).coerceAtLeast(0f)
                val liftSp = appleEmphasisSpring(elapsedSec, responseSec)
                val holdSec = (responseSec * 0.45f).coerceIn(0.15f, 0.9f)
                val pulse = liftSp * (1f - appleEmphasisSpring(elapsedSec - holdSec, responseSec))
                val scale = 1f + APPLE_EMPHASIS_SCALE_GAIN * pulse * releaseFactor
                val liftY = -(APPLE_EMPHASIS_LIFT_EM * fontSizePx * liftSp + APPLE_EMPHASIS_RISE_EM * fontSizePx * pulse) * releaseFactor
                val topLeft = Offset(c.baseX, c.baseY + extraPadPx + liftY)
                val pivot = Offset(c.subLayout.size.width * 0.5f, c.subLayout.size.height * 0.55f)
                val glowShadow = Shadow(
                    color = glowTint.copy(alpha = glowAlpha.coerceIn(0f, 0.72f)),
                    offset = Offset.Zero,
                    blurRadius = fontSizePx * 0.42f
                )
                withTransform({
                    translate(topLeft.x, topLeft.y)
                    if (scale != 1f) scale(scale, scale, pivot = pivot)
                }) {
                    drawText(
                        textLayoutResult = c.subLayout,
                        topLeft = Offset.Zero,
                        brush = TransparentWhiteBrush,
                        shadow = glowShadow
                    )
                }
            }

            // Pass 2: single-pass continuous gradient sweep across every word cluster
            // (exact Metrolist Apple.kt formula — NO double-Text, NO BlendMode.DstIn per word!)
            for (i in clusters.indices) {
                val c = clusters[i]
                var scale = 1f
                var offsetY = 0f

                if (c.isHeavy && posMs >= c.startMs) {
                    val responseSec = ((c.endMs - c.startMs) / 1000f).coerceIn(0.25f, 3f)
                    val elapsedSec = ((posMs - c.startMs).toFloat() / 1000f).coerceAtLeast(0f)
                    val liftSp = appleEmphasisSpring(elapsedSec, responseSec)
                    val holdSec = (responseSec * 0.45f).coerceIn(0.15f, 0.9f)
                    val pulse = liftSp * (1f - appleEmphasisSpring(elapsedSec - holdSec, responseSec))
                    scale = 1f + APPLE_EMPHASIS_SCALE_GAIN * pulse * releaseFactor
                    offsetY = -(APPLE_EMPHASIS_LIFT_EM * fontSizePx * liftSp + APPLE_EMPHASIS_RISE_EM * fontSizePx * pulse) * releaseFactor
                } else if (posMs >= c.startMs) {
                    // Subtle upward float (0.05em ~1.3dp) eased smoothly over 380ms, then settles cleanly at line exit
                    val riseT = ((posMs - c.startMs).toFloat() / 380f).coerceIn(0f, 1f)
                    val easedRise = FastOutSlowInEasing.transform(riseT)
                    offsetY = -elevAmount * easedRise * releaseFactor
                }

                val topLeft = Offset(c.baseX, c.baseY + extraPadPx + offsetY)
                val pivot = Offset(c.subLayout.size.width * 0.5f, c.subLayout.size.height * 0.55f)

                val drawWordBlock: androidx.compose.ui.graphics.drawscope.DrawScope.(Offset) -> Unit = { origin ->
                    when {
                        curGX >= c.localEndX + halfGradPx -> {
                            drawText(
                                textLayoutResult = c.subLayout,
                                topLeft = origin,
                                brush = pastBrush,
                                shadow = ClearTextShadow
                            )
                        }
                        curGX <= c.localStartX - halfGradPx -> {
                            drawText(
                                textLayoutResult = c.subLayout,
                                topLeft = origin,
                                brush = unlitBrush,
                                shadow = ClearTextShadow
                            )
                        }
                        else -> {
                            // Soft constant-pixel feather band (identical to Metrolist Apple.kt drawWipeText!)
                            val bandStart: Float
                            val bandEnd: Float
                            if (curGX < halfGradPx) {
                                val growProgress = (curGX / max(1f, halfGradPx)).coerceIn(0f, 1f)
                                val growWidth = max(0.5f, gradientWidthPx * growProgress)
                                bandStart = origin.x - c.localStartX
                                bandEnd = origin.x + growWidth - c.localStartX
                            } else {
                                val relX = curGX - c.localStartX
                                bandStart = origin.x + relX - halfGradPx
                                bandEnd = origin.x + relX + halfGradPx
                            }
                            val wipeBrush = Brush.linearGradient(
                                0.0f to pastColor,
                                0.1f to pastColor,
                                0.9f to unlitColor,
                                1.0f to unlitColor,
                                start = Offset(bandStart, 0f),
                                end = Offset(max(bandStart + 0.5f, bandEnd), 0f)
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

                if (scale != 1f) {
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
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mlInterludePhaseV2"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            val wave = if (isPlaying) {
                ((sin((phase * 2f * PI - idx * 0.85f)).toFloat() + 1f) * 0.5f)
            } else {
                0.28f
            }
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .graphicsLayer {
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
