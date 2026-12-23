package com.ariful.euthopiar.ui.screens

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariful.euthopiar.data.LyricWord
import com.ariful.euthopiar.data.LyricsAnimationMode
import com.ariful.euthopiar.data.MusicLyricsData
import com.ariful.euthopiar.data.SyncedLyricLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Exact constants & curves ported from MetrolistGroup/Metrolist (shared/src/commonMain/.../lyrics/)
private val LyPlusScrollEasing = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)
private const val LYRICS_ANCHOR_RATIO = 0.44f
private const val LYRICS_FORCED_SCROLL_MS = 500
private const val MAX_STAGGER_STEPS = 12
private const val LYRICS_DELAY_INCREMENT_MS = 38f
private const val SPRING_ZETA_DEFAULT = 0.72f
private const val MIN_WORD_ANIMATION_DURATION_MS = 100L
private const val LYRICS_PROGRESSIVE_BLUR_MAX_DP = 7.5f
private const val LINE_VISIBILITY_MS = 250

/**
 * Exact underdamped spring curve from Metrolist's LyricsScrollAnimation.kt (LyPlusSpring).
 * Follows LyPlusScrollEasing up to peakMs, then settles smoothly via cosine tail.
 */
private class LyPlusSpring(
    private val peakMs: Float,
    zeta: Float = SPRING_ZETA_DEFAULT,
    settleRatio: Float = 1.5f
) {
    private val tailMs = peakMs * settleRatio
    private val peakValue: Float
    val totalMs: Float = peakMs + tailMs

    init {
        val peakS = (peakMs / 1000.0).coerceAtLeast(0.01)
        val clampedZeta = zeta.coerceIn(0.3f, 0.97f).toDouble()
        val omegaD = PI / peakS
        val omega0 = omegaD / sqrt(1.0 - clampedZeta * clampedZeta)
        val decayRate = clampedZeta * omega0
        val dt = 1.0 / 120.0
        var pv = 1.0
        var t = 0.0
        while (t <= peakS) {
            pv = 1.0 - exp(-decayRate * t) * (cos(omegaD * t) + (decayRate / omegaD) * sin(omegaD * t))
            t += dt
        }
        peakValue = pv.toFloat()
    }

    fun value(tMs: Float): Float = when {
        tMs <= 0f -> 0f
        tMs >= totalMs -> 1f
        tMs < peakMs -> peakValue * LyPlusScrollEasing.transform(tMs / peakMs)
        else -> {
            val u = (tMs - peakMs) / tailMs
            1f + (peakValue - 1f) * 0.5f * (1f + cos(PI.toFloat() * u))
        }
    }
}

private val DefaultScrollSpring = LyPlusSpring(peakMs = 400f, zeta = SPRING_ZETA_DEFAULT)
private val DefaultScrollSpringEasing = Easing { f -> DefaultScrollSpring.value(f * DefaultScrollSpring.totalMs) }

/**
 * Exact critically damped emphasis spring from Metrolist's words/Apple.kt.
 */
private fun emphasisSpring(tSec: Float, responseSec: Float): Float {
    if (tSec <= 0f) return 0f
    val i = 2f * PI.toFloat() * tSec / maxOf(0.001f, responseSec)
    return 1f - (1f + i) * exp(-i)
}

/**
 * Exact 4-segment glow envelope from Metrolist's words/Apple.kt.
 */
private fun emphasisGlowOpacity(fraction: Float): Float = when {
    fraction <= 0f || fraction >= 1f -> 0f
    fraction < 0.15f -> 0.8f * fraction / 0.15f
    fraction < 0.30f -> 0.8f + 0.2f * (fraction - 0.15f) / 0.15f
    fraction < 0.60f -> 1f - 0.7f * (fraction - 0.30f) / 0.30f
    else -> 0.3f * (1f - fraction) / 0.40f
}

private fun isJoiningScript(text: String): Boolean =
    text.any { ch ->
        val code = ch.code
        code in 0x0600..0x06FF || // Arabic
            code in 0x0750..0x077F ||
            code in 0x08A0..0x08FF ||
            code in 0xFB50..0xFDFF ||
            code in 0xFE70..0xFEFF ||
            code in 0x0900..0x09FF || // Devanagari + Bengali
            code in 0x0A00..0x0DFF || // Other Indic scripts
            ch.category == CharCategory.NON_SPACING_MARK ||
            ch.category == CharCategory.COMBINING_SPACING_MARK ||
            ch.category == CharCategory.ENCLOSING_MARK ||
            ch == '\u200D' || ch == '\u200C'
    }

private fun shouldAppendTrailingSpace(words: List<LyricWord>, idx: Int): Boolean {
    if (idx >= words.lastIndex) return false
    val current = words[idx]
    val next = words[idx + 1]
    return current.hasTrailingSpace || next.spaceBefore
}

private fun formatWordsCjkSafe(words: List<LyricWord>): String = buildString {
    words.forEachIndexed { idx, w ->
        append(w.text)
        if (shouldAppendTrailingSpace(words, idx)) append(' ')
    }
}

private fun cleanSyncBadgeLabel(lyricsData: MusicLyricsData?): String {
    if (lyricsData == null) return "Synced"
    return when {
        lyricsData.granularity.equals("syllable", true) -> "Syllable"
        lyricsData.hasWordSync || lyricsData.granularity.equals("word", true) -> "Word Sync"
        lyricsData.granularity.equals("line", true) -> "Line Sync"
        lyricsData.synced -> "Synced"
        else -> "Lyrics"
    }
}

/**
 * Exact LineLook & LineLookState from Metrolist's Lines.kt.
 * Smoothly blends alpha, scale, and translationAlpha from any mid-flight state without snaps.
 */
private data class LineLook(
    val alpha: Float,
    val translationAlpha: Float,
    val focusedAlpha: Float,
    val visibility: Float,
    val scale: Float
)

@Stable
private class LineLookState(initial: LineLook) {
    private class Segment(
        val from: LineLook,
        val to: LineLook,
        val alphaMs: Int,
        val scaleMs: Int,
        val clock: Animatable<Float, AnimationVector1D>
    )

    private var segment by mutableStateOf(Segment(initial, initial, 1, 1, Animatable(0f)))

    private fun fraction(clockMs: Float, durationMs: Int): Float =
        FastOutSlowInEasing.transform((clockMs / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f))

    private fun Segment.mix(a: Float, b: Float, durationMs: Int): Float =
        if (a == b) b else a + (b - a) * fraction(clock.value, durationMs)

    val alpha: Float get() = segment.run { mix(from.alpha, to.alpha, alphaMs) }
    val translationAlpha: Float get() = segment.run { mix(from.translationAlpha, to.translationAlpha, alphaMs) }
    val focusedAlpha: Float get() = segment.run { mix(from.focusedAlpha, to.focusedAlpha, alphaMs) }
    val visibility: Float get() = segment.run { mix(from.visibility, to.visibility, LINE_VISIBILITY_MS) }
    val scale: Float get() = segment.run { mix(from.scale, to.scale, scaleMs) }

    private fun current(): LineLook = LineLook(alpha, translationAlpha, focusedAlpha, visibility, scale)

    suspend fun animateTo(target: LineLook, alphaMs: Int, scaleMs: Int) {
        if (segment.to == target) return
        val clock = Animatable(0f)
        segment = Segment(current(), target, alphaMs, scaleMs, clock)
        val total = max(max(alphaMs, scaleMs), LINE_VISIBILITY_MS)
        clock.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
    }
}

/**
 * Metrolist-exact Compose lyrics renderer:
 * - Pure AMOLED black background (Color.Black) with seamless edge scrims
 * - LyPlusScrollEasing (CubicBezier 0.41, 0, 0.12, 0.99) + staggered cascade wave scroll via LyPlusSpring
 * - Exact LineLook scale/alpha curve (1.0 / 0.97 / 0.93 / 0.90 / 0.85, unlitAlpha = 0.35f)
 * - Progressive vertical blur on distant lines (Android 12+, Unbounded edge treatment, zero clipping)
 * - Exact AppleWordAnimation critically damped emphasisSpring + 4-segment emphasisGlowOpacity envelope
 * - 60/120fps frame-synced smooth gradient sweep per character (joining-script safe for Hindi/Bengali/Arabic)
 * - Drag-safe auto-scroll hold with floating "Sync Lyrics" pill and pulsing interlude dots
 */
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
    animationMode: LyricsAnimationMode = LyricsAnimationMode.APPLE,
    lineByLineOnly: Boolean = false,
    onCycleAnimationMode: (() -> Unit)? = null,
    onToggleLineByLine: (() -> Unit)? = null,
    topEdgeColor: Color = Color.Black,
    bottomEdgeColor: Color = Color.Black,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var manualHoldUntilMs by remember { mutableLongStateOf(0L) }
    var userScrolledAway by remember { mutableStateOf(false) }

    // Track scroll direction & sequence for Metrolist's subtle cascade wave
    var previousScrollIdx by remember { mutableLongStateOf(-1L) }
    var scrollWaveDirectionDown by remember { mutableStateOf(true) }
    var scrollWaveSeq by remember { mutableLongStateOf(0L) }

    // Reset scroll position immediately when a new song's lyrics load so we never start scrolled down
    val lyricsIdentity = remember(lyricsLines) {
        "${lyricsLines.size}:${lyricsLines.firstOrNull()?.text.orEmpty()}:${lyricsLines.lastOrNull()?.timeMs ?: 0L}"
    }
    LaunchedEffect(lyricsIdentity) {
        previousScrollIdx = -1L
        scrollWaveSeq = 0L
        manualHoldUntilMs = 0L
        userScrolledAway = false
        if (lyricsLines.isNotEmpty() && activeLineIdx <= 0) {
            runCatching { listState.scrollToItem(0) }
        }
    }

    // Lock scroll target cleanly to the active line
    val scrollTargetIdx = if (activeLineIdx >= 0) {
        activeLineIdx.coerceAtMost((lyricsLines.size - 1).coerceAtLeast(0))
    } else if (lyricsLines.isNotEmpty()) {
        lyricsLines.indexOfLast { clockPosMsProvider() + 120L >= it.timeMs }.coerceAtLeast(0)
    } else {
        -1
    }

    // Detect ONLY real user drags (never programmatic animateScrollBy)
    LaunchedEffect(listState.interactionSource) {
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    manualHoldUntilMs = SystemClock.elapsedRealtime() + 3_500L
                    userScrolledAway = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    manualHoldUntilMs = SystemClock.elapsedRealtime() + 3_500L
                }
            }
        }
    }

    // Auto-resume synced scroll after user drag hold expires
    LaunchedEffect(manualHoldUntilMs) {
        val target = manualHoldUntilMs
        if (target <= 0L) {
            userScrolledAway = false
            return@LaunchedEffect
        }
        val waitMs = (target - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        if (waitMs > 0L) delay(waitMs)
        if (manualHoldUntilMs == target) {
            manualHoldUntilMs = 0L
            userScrolledAway = false
        }
    }

    suspend fun centerLineSmoothly(targetIdx: Int, emitWave: Boolean) {
        if (targetIdx !in lyricsLines.indices) return
        val layoutInfo = listState.layoutInfo
        val viewportH = layoutInfo.viewportSize.height
        if (viewportH <= 0) {
            listState.scrollToItem(targetIdx)
            return
        }
        val anchorScreenY = viewportH * LYRICS_ANCHOR_RATIO
        val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
        if (visibleItem != null) {
            val itemCenterScreenY =
                visibleItem.offset - layoutInfo.viewportStartOffset + (visibleItem.size / 2f)
            val deltaPx = itemCenterScreenY - anchorScreenY
            if (abs(deltaPx) > 1.5f) {
                if (emitWave && previousScrollIdx >= 0L && previousScrollIdx.toInt() != targetIdx) {
                    scrollWaveDirectionDown = targetIdx > previousScrollIdx.toInt()
                    scrollWaveSeq += 1L
                }
                previousScrollIdx = targetIdx.toLong()
                listState.animateScrollBy(
                    value = deltaPx,
                    animationSpec = tween(
                        durationMillis = LYRICS_FORCED_SCROLL_MS,
                        easing = LyPlusScrollEasing
                    )
                )
            }
        } else {
            previousScrollIdx = targetIdx.toLong()
            listState.animateScrollToItem(index = targetIdx, scrollOffset = 0)
            val settledInfo = listState.layoutInfo
            val settledViewportH = settledInfo.viewportSize.height
            val settledItem = settledInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
            if (settledItem != null && settledViewportH > 0) {
                val itemCenterScreenY =
                    settledItem.offset - settledInfo.viewportStartOffset + (settledItem.size / 2f)
                val deltaPx = itemCenterScreenY - (settledViewportH * LYRICS_ANCHOR_RATIO)
                if (abs(deltaPx) > 2f) {
                    listState.animateScrollBy(
                        value = deltaPx,
                        animationSpec = tween(durationMillis = 320, easing = LyPlusScrollEasing)
                    )
                }
            }
        }
    }

    LaunchedEffect(scrollTargetIdx, lyricsIdentity, userScrolledAway) {
        if (scrollTargetIdx < 0 || lyricsLines.isEmpty()) return@LaunchedEffect
        if (userScrolledAway || SystemClock.elapsedRealtime() < manualHoldUntilMs) return@LaunchedEffect
        try {
            centerLineSmoothly(scrollTargetIdx, emitWave = true)
        } catch (_: CancellationException) {
            // Normal when a newer line supersedes an active glide
        } catch (_: Exception) {
        }
    }

    val glowTint = remember(accentColor) {
        lerp(Color.White, accentColor, 0.34f)
    }

    // Shared breathing pulse for active line glow halo (zero per-row infinite allocs)
    val haloTransition = rememberInfiniteTransition(label = "metrolistHaloPulse")
    val haloPulse by haloTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "metrolistHaloScale"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Minimal sync badge + animation mode + line/word toggle + offset bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cleanSyncBadgeLabel(lyricsData),
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
                if (onCycleAnimationMode != null) {
                    Text(
                        text = animationMode.label,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { onCycleAnimationMode() }
                            .padding(horizontal = 7.dp, vertical = 2.5.dp)
                    )
                }
                if (onToggleLineByLine != null) {
                    Text(
                        text = if (lineByLineOnly) "LINE" else "WORD",
                        color = if (lineByLineOnly) Color.Black else Color.White.copy(alpha = 0.82f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (lineByLineOnly) accentColor else Color.White.copy(alpha = 0.08f))
                            .clickable { onToggleLineByLine() }
                            .padding(horizontal = 7.dp, vertical = 2.5.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "−0.2s",
                    color = Color.White.copy(alpha = 0.60f),
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onAdjustSync(-200L) }
                        .padding(horizontal = 6.dp, vertical = 2.5.dp)
                )
                if (syncOffsetMs != 0L) {
                    Text(
                        text = "%+.1fs".format(syncOffsetMs / 1000f),
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onResetSync() }
                            .padding(horizontal = 3.dp, vertical = 2.5.dp)
                    )
                }
                Text(
                    text = "+0.2s",
                    color = Color.White.copy(alpha = 0.60f),
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onAdjustSync(200L) }
                        .padding(horizontal = 6.dp, vertical = 2.5.dp)
                )
            }
        }

        LyricViewportSurface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            showIntroDots = showIntroDots,
            isPlaying = isPlaying,
            listState = listState,
            lyricsLines = lyricsLines,
            activeLineIdx = activeLineIdx,
            scrollWaveSeq = scrollWaveSeq,
            scrollWaveDirectionDown = scrollWaveDirectionDown,
            clockPosMsProvider = clockPosMsProvider,
            animationMode = animationMode,
            lineByLineOnly = lineByLineOnly,
            glowTint = glowTint,
            haloPulse = if (activeLineIdx >= 0 && isPlaying) haloPulse else 1f,
            topEdgeColor = topEdgeColor,
            bottomEdgeColor = bottomEdgeColor,
            accentColor = accentColor,
            userScrolledAway = userScrolledAway,
            scrollTargetIdx = scrollTargetIdx,
            onLineClick = { line ->
                manualHoldUntilMs = 0L
                userScrolledAway = false
                onSeekToLine(line.timeMs)
            },
            onSyncLyricsClick = {
                manualHoldUntilMs = 0L
                userScrolledAway = false
                coroutineScope.launch {
                    runCatching { centerLineSmoothly(scrollTargetIdx, emitWave = true) }
                }
            }
        )
    }
}

@Composable
private fun LyricViewportSurface(
    modifier: Modifier = Modifier,
    showIntroDots: Boolean,
    isPlaying: Boolean,
    listState: LazyListState,
    lyricsLines: List<SyncedLyricLine>,
    activeLineIdx: Int,
    scrollWaveSeq: Long,
    scrollWaveDirectionDown: Boolean,
    clockPosMsProvider: () -> Long,
    animationMode: LyricsAnimationMode,
    lineByLineOnly: Boolean,
    glowTint: Color,
    haloPulse: Float,
    topEdgeColor: Color,
    bottomEdgeColor: Color,
    accentColor: Color,
    userScrolledAway: Boolean,
    scrollTargetIdx: Int,
    onLineClick: (SyncedLyricLine) -> Unit,
    onSyncLyricsClick: () -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        AnimatedVisibility(
            visible = showIntroDots,
            enter = fadeIn(tween(300, easing = LyPlusScrollEasing)) + scaleIn(tween(300, easing = LyPlusScrollEasing), initialScale = 0.85f),
            exit = fadeOut(tween(260)) + scaleOut(tween(260), targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = maxHeight * 0.24f)
        ) {
            MetrolistInterludeDotsSmooth(
                color = Color.White.copy(alpha = 0.88f),
                isPlaying = isPlaying
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                top = (maxHeight * LYRICS_ANCHOR_RATIO).coerceAtLeast(96.dp),
                bottom = (maxHeight * (1f - LYRICS_ANCHOR_RATIO) + 72.dp).coerceAtLeast(240.dp),
                start = 24.dp,
                end = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            itemsIndexed(lyricsLines, key = { idx, ln -> "${ln.timeMs}-$idx" }) { idx, line ->
                val isActive = idx == activeLineIdx
                val signedDistance = if (activeLineIdx >= 0) idx - activeLineIdx else idx
                val distanceFromActive = abs(signedDistance)
                val nextLineTimeMs = lyricsLines.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4_000L)
                val staggerSteps = if (activeLineIdx >= 0) {
                    val raw = if (scrollWaveDirectionDown) {
                        if (idx <= activeLineIdx) 0 else idx - activeLineIdx
                    } else {
                        if (idx >= activeLineIdx) 0 else activeLineIdx - idx
                    }
                    raw.coerceIn(0, MAX_STAGGER_STEPS)
                } else {
                    0
                }
                val staggerDelayMs = (staggerSteps * LYRICS_DELAY_INCREMENT_MS).roundToInt()

                SyncedLyricRow(
                    line = line,
                    nextLineTimeMs = nextLineTimeMs,
                    clockPosMsProvider = clockPosMsProvider,
                    isActive = isActive,
                    isPlaying = isPlaying,
                    userScrolledAway = userScrolledAway,
                    distanceFromActive = distanceFromActive,
                    staggerSteps = staggerSteps,
                    staggerDelayMs = staggerDelayMs,
                    scrollWaveSeq = scrollWaveSeq,
                    scrollWaveDirectionDown = scrollWaveDirectionDown,
                    animationMode = animationMode,
                    lineByLineOnly = lineByLineOnly,
                    glowTint = glowTint,
                    haloPulse = haloPulse,
                    onClick = { onLineClick(line) }
                )
            }
        }

        // Seamless pure AMOLED black edge scrims (never slice text hard)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(68.dp)
                .background(
                    Brush.verticalGradient(
                        0f to topEdgeColor,
                        0.55f to topEdgeColor.copy(alpha = 0.72f),
                        1f to Color.Transparent
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(82.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to bottomEdgeColor.copy(alpha = 0.72f),
                        1f to bottomEdgeColor
                    )
                )
        )

        // Floating Sync Lyrics pill when user scrolls away manually
        AnimatedVisibility(
            visible = userScrolledAway && scrollTargetIdx >= 0,
            enter = fadeIn(tween(220)) + slideInVertically(tween(260, easing = LyPlusScrollEasing)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
        ) {
            Text(
                text = "Sync Lyrics",
                color = Color.Black,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor)
                    .clickable { onSyncLyricsClick() }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun SyncedLyricRow(
    line: SyncedLyricLine,
    nextLineTimeMs: Long,
    clockPosMsProvider: () -> Long,
    isActive: Boolean,
    isPlaying: Boolean,
    userScrolledAway: Boolean,
    distanceFromActive: Int,
    staggerSteps: Int,
    staggerDelayMs: Int,
    scrollWaveSeq: Long,
    scrollWaveDirectionDown: Boolean,
    animationMode: LyricsAnimationMode,
    lineByLineOnly: Boolean,
    glowTint: Color,
    haloPulse: Float,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val isBg = line.isBackground

    // Exact Metrolist LineLook targets from Lines.kt:892-926
    val unlitAlpha = when {
        userScrolledAway -> 0.62f
        isBg -> 0.24f
        distanceFromActive == 1 -> 0.38f
        distanceFromActive == 2 -> 0.28f
        distanceFromActive == 3 -> 0.22f
        else -> 0.17f
    }
    val targetAlpha = when {
        isActive && !isBg -> 1.0f
        isActive -> 0.86f
        else -> unlitAlpha
    }
    val targetScale = when {
        isActive && !isBg -> 1.0f
        isActive -> 0.99f
        userScrolledAway -> 0.96f
        distanceFromActive <= 1 -> 0.97f
        distanceFromActive <= 3 -> 0.93f
        distanceFromActive == 4 -> 0.90f
        else -> 0.85f
    }
    val targetTranslationAlpha = if (isActive) 0.56f else (unlitAlpha * 0.85f)
    val lineLookTarget = LineLook(
        alpha = targetAlpha,
        translationAlpha = targetTranslationAlpha,
        focusedAlpha = 0.35f,
        visibility = if (isActive || !isBg) 1f else 0.7f,
        scale = targetScale
    )
    val lineLook = remember(line.timeMs, line.text) { LineLookState(lineLookTarget) }
    val alphaDurationMs = 750 + staggerDelayMs
    val scaleDurationMs = 800 + staggerDelayMs * 2
    LaunchedEffect(lineLookTarget) {
        lineLook.animateTo(lineLookTarget, alphaDurationMs, scaleDurationMs)
    }

    // Subtle cascade follow-through tuned so it never fights animateScrollBy
    val waveOffsetPx = remember(line.timeMs, line.text) { Animatable(0f) }
    val waveAmplitudePx = with(density) { 4.dp.toPx() }
    LaunchedEffect(scrollWaveSeq) {
        if (scrollWaveSeq <= 0L) {
            waveOffsetPx.snapTo(0f)
            return@LaunchedEffect
        }
        if (userScrolledAway || staggerSteps <= 0 || distanceFromActive > 6) return@LaunchedEffect
        val dir = if (scrollWaveDirectionDown) 1f else -1f
        val startOffset = dir * (waveAmplitudePx * (staggerSteps.coerceAtMost(4) / 4f))
        waveOffsetPx.animateTo(
            targetValue = startOffset,
            animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)
        )
        waveOffsetPx.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = 420,
                delayMillis = (staggerDelayMs * 0.35f).roundToInt(),
                easing = LyPlusScrollEasing
            )
        )
    }

    // Active line lift & horizontal slide (Metrolist Apple mode uses subtle lift)
    val activeLiftAnim = remember(line.timeMs, line.text) {
        Animatable(if (isActive && animationMode == LyricsAnimationMode.APPLE) 1f else 0f)
    }
    LaunchedEffect(isActive, animationMode) {
        activeLiftAnim.animateTo(
            targetValue = if (isActive && animationMode == LyricsAnimationMode.APPLE) 1f else 0f,
            animationSpec = tween(durationMillis = 460, easing = LyPlusScrollEasing)
        )
    }
    val liftPx = with(density) { (-2.5f).dp.toPx() } * activeLiftAnim.value

    val slideXPx = with(density) {
        if (isActive && animationMode == LyricsAnimationMode.SLIDE) 3.dp.toPx() else 0f
    } * activeLiftAnim.value

    // Progressive vertical blur on Android 12+ capped smoothly for 60/120fps stability
    val blurRadiusDp = remember(isActive, distanceFromActive, userScrolledAway, isBg) {
        if (isActive || userScrolledAway || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            0.dp
        } else {
            when (distanceFromActive) {
                0 -> 0.dp
                1 -> 0.7.dp
                2 -> 1.6.dp
                3 -> 2.8.dp
                4 -> 4.0.dp
                else -> 4.8.dp
            }
        }
    }

    val useWordSync = isActive && !lineByLineOnly && line.words.isNotEmpty() && animationMode != LyricsAnimationMode.NONE
    val displayText = remember(line.text, line.words) {
        line.text.ifBlank { formatWordsCjkSafe(line.words) }.trim()
    }
    val joiningScript = remember(displayText) { isJoiningScript(displayText) }

    // Drive smooth 60/120fps word sweep strictly inside the ACTIVE line only
    var framePosMs by remember(line.timeMs, line.text) { mutableLongStateOf(clockPosMsProvider()) }
    LaunchedEffect(useWordSync, isPlaying) {
        if (!useWordSync) return@LaunchedEffect
        framePosMs = clockPosMsProvider()
        while (isPlaying) {
            withFrameNanos {
                framePosMs = clockPosMsProvider()
            }
        }
    }

    // Active word critically damped emphasis pulse for whole-line micro-breathe
    val wordPulseBoost = if (useWordSync && animationMode == LyricsAnimationMode.APPLE) {
        val activeWord = line.words.firstOrNull { w ->
            val end = w.endTimeMs?.takeIf { it > w.timeMs } ?: (w.timeMs + 420L)
            framePosMs in w.timeMs..end
        }
        if (activeWord != null) {
            val durSec = ((activeWord.endTimeMs ?: (activeWord.timeMs + 420L)) - activeWord.timeMs)
                .coerceAtLeast(MIN_WORD_ANIMATION_DURATION_MS) / 1000f
            val tSec = ((framePosMs - activeWord.timeMs) / 1000f).coerceAtLeast(0f)
            val sp = emphasisSpring(tSec, durSec.coerceAtMost(3f))
            val pulse = sp * (1f - emphasisSpring(tSec - (durSec * 0.45f), durSec.coerceAtMost(3f)))
            (pulse * 0.018f).coerceIn(0f, 0.022f)
        } else 0f
    } else 0f
    val currentScale = lineLook.scale + wordPulseBoost

    val baseGlowStrength = when {
        !isActive || isBg -> 0f
        animationMode == LyricsAnimationMode.GLOW -> 0.28f
        animationMode == LyricsAnimationMode.APPLE -> 0.20f
        animationMode == LyricsAnimationMode.KARAOKE -> 0.14f
        else -> 0f
    }
    val baseBlurPx = with(density) {
        (if (animationMode == LyricsAnimationMode.GLOW) 7.dp else 5.dp).toPx()
    }
    val lineShadow = if (baseGlowStrength > 0.01f) {
        Shadow(
            color = glowTint.copy(alpha = (baseGlowStrength * (if (isPlaying) haloPulse else 1f)).coerceIn(0f, 0.48f)),
            offset = Offset.Zero,
            blurRadius = baseBlurPx * (if (isPlaying) haloPulse else 1f)
        )
    } else null

    val interactionSource = remember { MutableInteractionSource() }
    val blurModifier = if (blurRadiusDp > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(blurRadiusDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(blurModifier)
            .graphicsLayer {
                alpha = lineLook.alpha.coerceIn(0f, 1f)
                scaleX = currentScale
                scaleY = currentScale
                translationY = waveOffsetPx.value + liftPx
                translationX = slideXPx
                transformOrigin = TransformOrigin(0.5f, 0.5f)
                clip = false
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (useWordSync) {
            val adjMs = framePosMs
            val annotated = buildAnnotatedString {
                line.words.forEachIndexed { idx, w ->
                    val wStart = w.timeMs
                    val rawEnd = w.endTimeMs?.takeIf { it > wStart }
                        ?: line.words.getOrNull(idx + 1)?.timeMs?.takeIf { it > wStart }
                        ?: nextLineTimeMs.takeIf { it > wStart }
                        ?: (wStart + 420L)
                    val durationMs = (rawEnd - wStart).coerceAtLeast(MIN_WORD_ANIMATION_DURATION_MS)
                    val wordFraction = ((adjMs - wStart).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    val glowEnv = emphasisGlowOpacity(wordFraction)
                    val litColor = Color.White
                    val unlitColor = Color.White.copy(alpha = 0.35f)

                    if (!joiningScript && animationMode == LyricsAnimationMode.APPLE && wordFraction > 0f && wordFraction < 1f) {
                        // Fluid left-to-right gradient sweep across each grapheme (Metrolist Apple mode)
                        val chars = w.text
                        val n = chars.length.coerceAtLeast(1)
                        val sweepWidth = 0.55f // soft feather matching gradientWidth ≈ fontSizePx
                        for (ci in 0 until n) {
                            val charPos = (ci + 0.5f) / n.toFloat()
                            val head = wordFraction * (1f + sweepWidth)
                            val localRaw = ((head - charPos) / sweepWidth).coerceIn(0f, 1f)
                            val localSp = emphasisSpring(localRaw * 0.45f, 0.22f).coerceIn(0f, 1f)
                            val charColor = lerp(unlitColor, litColor, localSp)
                            val charShadow = if (localSp > 0.12f) {
                                Shadow(
                                    color = glowTint.copy(alpha = (0.26f * glowEnv * localSp).coerceIn(0f, 0.42f)),
                                    offset = Offset.Zero,
                                    blurRadius = baseBlurPx * 0.9f
                                )
                            } else null
                            val start = length
                            append(chars[ci])
                            addStyle(
                                SpanStyle(
                                    color = charColor,
                                    fontWeight = if (localSp > 0.18f) FontWeight.ExtraBold else FontWeight.Bold,
                                    shadow = charShadow
                                ),
                                start = start,
                                end = length
                            )
                        }
                    } else {
                        // Joining-script safe (Hindi/Bengali/Arabic) & non-APPLE word modes
                        val springP = emphasisSpring(
                            tSec = ((adjMs - wStart) / 1000f).coerceAtLeast(0f),
                            responseSec = (durationMs / 1000f).coerceIn(0.12f, 2.2f)
                        ).coerceIn(0f, 1f)
                        val p = if (wordFraction <= 0f) 0f else if (wordFraction >= 1f) 1f else max(wordFraction, springP * 0.85f).coerceIn(0f, 1f)

                        val tokenColor = when (animationMode) {
                            LyricsAnimationMode.FADE -> Color.White.copy(alpha = 0.35f + 0.65f * p)
                            LyricsAnimationMode.GLOW -> {
                                val base = lerp(unlitColor, litColor, p)
                                if (glowEnv > 0.02f) lerp(base, glowTint, 0.22f * glowEnv) else base
                            }
                            else -> lerp(unlitColor, litColor, p)
                        }
                        val tokenShadow = when {
                            glowEnv > 0.02f && animationMode == LyricsAnimationMode.GLOW -> Shadow(
                                color = glowTint.copy(alpha = (0.30f * glowEnv * haloPulse).coerceIn(0f, 0.46f)),
                                offset = Offset.Zero,
                                blurRadius = baseBlurPx * 1.05f
                            )
                            p > 0.08f && animationMode == LyricsAnimationMode.APPLE -> Shadow(
                                color = glowTint.copy(alpha = (0.22f * (0.4f + 0.6f * glowEnv) * p).coerceIn(0f, 0.36f)),
                                offset = Offset.Zero,
                                blurRadius = baseBlurPx * 0.85f
                            )
                            p > 0.16f && animationMode == LyricsAnimationMode.KARAOKE -> lineShadow
                            else -> null
                        }
                        val start = length
                        append(w.text)
                        addStyle(
                            SpanStyle(
                                color = tokenColor,
                                fontWeight = if (p > 0.08f) FontWeight.ExtraBold else FontWeight.Bold,
                                shadow = tokenShadow
                            ),
                            start = start,
                            end = length
                        )
                    }

                    if (shouldAppendTrailingSpace(line.words, idx)) {
                        append(' ')
                    }
                }
            }
            Text(
                text = annotated,
                style = TextStyle(
                    fontSize = if (isBg) 19.sp else 26.sp,
                    lineHeight = if (isBg) 27.sp else 35.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontStyle = if (isBg) FontStyle.Italic else FontStyle.Normal,
                    textAlign = TextAlign.Center,
                    letterSpacing = if (joiningScript) 0.sp else (-0.25).sp
                ),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                text = displayText,
                style = TextStyle(
                    color = Color.White,
                    fontSize = if (isBg) 19.sp else 26.sp,
                    lineHeight = if (isBg) 27.sp else 35.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = if (isActive) FontWeight.ExtraBold else if (isBg) FontWeight.Medium else FontWeight.Bold,
                    fontStyle = if (isBg) FontStyle.Italic else FontStyle.Normal,
                    textAlign = TextAlign.Center,
                    letterSpacing = if (joiningScript) 0.sp else if (isActive) (-0.3).sp else (-0.15).sp,
                    shadow = lineShadow
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        val translit = line.transliteration?.takeIf { it.isNotBlank() }
        if (translit != null) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = translit,
                style = TextStyle(
                    color = Color.White.copy(alpha = lineLook.translationAlpha.coerceIn(0f, 1f)),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MetrolistInterludeDotsSmooth(
    color: Color,
    isPlaying: Boolean
) {
    val transition = rememberInfiniteTransition(label = "lyricInterludeSmooth")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "lyricInterludePhaseSmooth"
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
                        val s = 0.78f + wave * 0.36f
                        scaleX = s
                        scaleY = s
                        alpha = 0.25f + wave * 0.72f
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
