package com.ariful.euthopiar.ui.screens

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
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
import androidx.compose.ui.unit.Dp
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
import kotlin.math.max
import kotlin.math.sin

private val SmoothScrollEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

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

private fun smoothstep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Smooth frame-synced Compose lyrics view with critically eased viewport centering,
 * drag-safe auto-scroll hold, pulsing interlude dots, breathing glow halo,
 * 6 animation styles (Float, Karaoke, Glow, Slide, Fade, Classic),
 * CJK-safe token spacing, transliteration support, and per-song timing offset.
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

    // Keep scroll target tightly locked with the highlighted active line
    val scrollTargetIdx = if (activeLineIdx >= 0) {
        activeLineIdx.coerceAtMost((lyricsLines.size - 1).coerceAtLeast(0))
    } else if (lyricsLines.isNotEmpty()) {
        lyricsLines.indexOfLast { clockPosMsProvider() + 120L >= it.timeMs }.coerceAtLeast(0)
    } else {
        -1
    }

    // Track ONLY genuine user drags (never programmatic animateScrollBy calls)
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

    // Clear "Sync Lyrics" pill and re-center smoothly after user stops dragging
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

    suspend fun centerLineSmoothly(targetIdx: Int) {
        if (targetIdx !in lyricsLines.indices) return
        val layoutInfo = listState.layoutInfo
        val viewportH = layoutInfo.viewportSize.height
        if (viewportH <= 0) {
            listState.scrollToItem(targetIdx)
            return
        }
        val anchorY = viewportH * 0.36f
        val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
        if (visibleItem != null) {
            val itemCenterY = visibleItem.offset + (visibleItem.size / 2f)
            val deltaPx = itemCenterY - anchorY
            if (abs(deltaPx) > 2f) {
                listState.animateScrollBy(
                    value = deltaPx,
                    animationSpec = tween(durationMillis = 520, easing = SmoothScrollEasing)
                )
            }
        } else {
            val estimatedItemH = (viewportH * 0.09f).toInt()
            val desiredOffset = -(anchorY - estimatedItemH / 2f).toInt()
            listState.animateScrollToItem(
                index = targetIdx,
                scrollOffset = desiredOffset.coerceAtLeast(-(viewportH * 0.45f).toInt())
            )
            // Follow-up micro-settle once measured
            val settledInfo = listState.layoutInfo
            val settledItem = settledInfo.visibleItemsInfo.firstOrNull { it.index == targetIdx }
            if (settledItem != null) {
                val deltaPx = (settledItem.offset + settledItem.size / 2f) - (settledInfo.viewportSize.height * 0.36f)
                if (abs(deltaPx) > 4f) {
                    listState.animateScrollBy(
                        value = deltaPx,
                        animationSpec = tween(durationMillis = 280, easing = SmoothScrollEasing)
                    )
                }
            }
        }
    }

    // Re-center smoothly whenever the active line advances or manual hold expires
    LaunchedEffect(scrollTargetIdx, lyricsLines.size, userScrolledAway) {
        if (scrollTargetIdx < 0 || lyricsLines.isEmpty()) return@LaunchedEffect
        if (userScrolledAway || SystemClock.elapsedRealtime() < manualHoldUntilMs) return@LaunchedEffect
        try {
            centerLineSmoothly(scrollTargetIdx)
        } catch (_: CancellationException) {
            // Expected when a newer line takes over mid-glide
        } catch (_: Exception) {
        }
    }

    val glowTint = remember(accentColor) {
        lerp(Color.White, accentColor, 0.36f)
    }

    // Single gentle breathing pulse shared by the active line halo (zero per-row infinite allocs)
    val haloTransition = rememberInfiniteTransition(label = "lyricHaloPulse")
    val haloPulse by haloTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lyricHaloScale"
    )

    Column(modifier = modifier.fillMaxSize().background(Color.Black)) {
        // Clean sync badge + animation style + line toggle + timing offset bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cleanSyncBadgeLabel(lyricsData),
                    color = Color.White.copy(alpha = 0.58f),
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
                        color = if (lineByLineOnly) Color.Black else Color.White.copy(alpha = 0.80f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (lineByLineOnly) accentColor else Color.White.copy(alpha = 0.08f)
                            )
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
                    runCatching { centerLineSmoothly(scrollTargetIdx) }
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
            enter = fadeIn(tween(300)) + scaleIn(tween(300), initialScale = 0.85f),
            exit = fadeOut(tween(260)) + scaleOut(tween(260), targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = maxHeight * 0.22f)
        ) {
            MetrolistInterludeDotsSmooth(
                color = Color.White.copy(alpha = 0.86f),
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
                top = (maxHeight * 0.30f).coerceAtLeast(96.dp),
                bottom = (maxHeight * 0.52f).coerceAtLeast(180.dp),
                start = 24.dp,
                end = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            itemsIndexed(lyricsLines, key = { idx, ln -> "${ln.timeMs}-$idx" }) { idx, line ->
                val isActive = idx == activeLineIdx
                val isPast = activeLineIdx >= 0 && idx < activeLineIdx
                val distanceFromActive = if (activeLineIdx >= 0) abs(idx - activeLineIdx) else idx
                val nextLineTimeMs = lyricsLines.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4_000L)
                SyncedLyricRow(
                    line = line,
                    nextLineTimeMs = nextLineTimeMs,
                    clockPosMsProvider = clockPosMsProvider,
                    isActive = isActive,
                    isPast = isPast,
                    isPlaying = isPlaying,
                    distanceFromActive = distanceFromActive,
                    animationMode = animationMode,
                    lineByLineOnly = lineByLineOnly,
                    glowTint = glowTint,
                    haloPulse = haloPulse,
                    onClick = { onLineClick(line) }
                )
            }
        }

        // Soft AMOLED black top & bottom edge scrims so lines fade smoothly without cutting off
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(64.dp)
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
                .height(76.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to bottomEdgeColor.copy(alpha = 0.72f),
                        1f to bottomEdgeColor
                    )
                )
        )

        // Floating Sync Lyrics pill when user manually scrolls away
        AnimatedVisibility(
            visible = userScrolledAway && scrollTargetIdx >= 0,
            enter = fadeIn(tween(220)) + slideInVertically(tween(260, easing = SmoothScrollEasing)) { it / 2 },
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
    isPast: Boolean,
    isPlaying: Boolean,
    distanceFromActive: Int,
    animationMode: LyricsAnimationMode,
    lineByLineOnly: Boolean,
    glowTint: Color,
    haloPulse: Float,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val isBg = line.isBackground

    val targetAlpha = when {
        isActive && !isBg -> 1.0f
        isActive -> 0.88f
        isBg -> 0.24f
        distanceFromActive == 1 -> 0.48f
        distanceFromActive == 2 -> 0.28f
        distanceFromActive == 3 -> 0.19f
        isPast -> 0.14f
        else -> 0.15f
    }

    val lineAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 420, easing = SmoothScrollEasing),
        label = "lyricLineAlpha"
    )

    val lineScale by animateFloatAsState(
        targetValue = when {
            isActive && !isBg && animationMode == LyricsAnimationMode.APPLE -> 1.035f
            isActive && !isBg -> 1.02f
            isActive -> 1.01f
            distanceFromActive == 1 -> 0.97f
            distanceFromActive == 2 -> 0.94f
            else -> 0.92f
        },
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 220f),
        label = "lyricLineScale"
    )

    val liftTargetPx = with(density) {
        if (isActive && animationMode == LyricsAnimationMode.APPLE) (-2).dp.toPx() else 0f
    }
    val lineLiftPx by animateFloatAsState(
        targetValue = liftTargetPx,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 220f),
        label = "lyricLineLift"
    )

    val slideXTargetPx = with(density) {
        if (isActive && animationMode == LyricsAnimationMode.SLIDE) 2.dp.toPx() else 0f
    }
    val lineSlideXPx by animateFloatAsState(
        targetValue = slideXTargetPx,
        animationSpec = tween(durationMillis = 320, easing = SmoothScrollEasing),
        label = "lyricLineSlide"
    )

    val glowStrength by animateFloatAsState(
        targetValue = when {
            !isActive || isBg -> 0f
            animationMode == LyricsAnimationMode.GLOW -> 0.24f
            animationMode == LyricsAnimationMode.APPLE -> 0.16f
            animationMode == LyricsAnimationMode.KARAOKE -> 0.12f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "lyricLineGlow"
    )

    val textColor by animateColorAsState(
        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.94f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "lyricLineColor"
    )

    val baseBlurPx = with(density) {
        (if (animationMode == LyricsAnimationMode.GLOW) 6.dp else 4.dp).toPx()
    }
    val shadow = if (glowStrength > 0.01f) {
        Shadow(
            color = glowTint.copy(alpha = (glowStrength * (if (isPlaying) haloPulse else 1f)).coerceIn(0f, 0.45f)),
            offset = Offset.Zero,
            blurRadius = baseBlurPx * (if (isPlaying) haloPulse else 1f)
        )
    } else {
        null
    }

    val useWordSync = isActive && !lineByLineOnly && line.words.isNotEmpty()
    val displayText = remember(line.text, line.words) {
        line.text.ifBlank { formatWordsCjkSafe(line.words) }.trim()
    }

    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = lineAlpha
                scaleX = lineScale
                scaleY = lineScale
                translationY = lineLiftPx
                translationX = lineSlideXPx
                clip = false
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (useWordSync && animationMode != LyricsAnimationMode.NONE) {
            val adjMs = clockPosMsProvider()
            val annotated = buildAnnotatedString {
                line.words.forEachIndexed { idx, w ->
                    val wStart = w.timeMs
                    val wEnd = w.endTimeMs?.takeIf { it > wStart }
                        ?: line.words.getOrNull(idx + 1)?.timeMs?.takeIf { it > wStart }
                        ?: nextLineTimeMs.takeIf { it > wStart }
                        ?: (wStart + 420L)
                    val durationMs = max(1L, wEnd - wStart)
                    val rawP = ((adjMs - wStart).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    val p = smoothstep(rawP)

                    val tokenColor = when (animationMode) {
                        LyricsAnimationMode.FADE -> Color.White.copy(alpha = 0.34f + 0.66f * p)
                        LyricsAnimationMode.KARAOKE,
                        LyricsAnimationMode.GLOW,
                        LyricsAnimationMode.APPLE,
                        LyricsAnimationMode.SLIDE -> {
                            val blended = lerp(Color.White.copy(alpha = 0.36f), Color.White, p)
                            if (p in 0.05f..0.99f && animationMode == LyricsAnimationMode.GLOW) {
                                lerp(blended, glowTint, 0.16f * sin(rawP * PI).toFloat())
                            } else {
                                blended
                            }
                        }
                        LyricsAnimationMode.NONE -> Color.White
                    }

                    val tokenShadow = when {
                        p > 0.06f && animationMode == LyricsAnimationMode.GLOW -> Shadow(
                            color = glowTint.copy(alpha = (0.24f * p * haloPulse).coerceIn(0f, 0.40f)),
                            offset = Offset.Zero,
                            blurRadius = baseBlurPx * 0.9f
                        )
                        p > 0.10f && animationMode == LyricsAnimationMode.APPLE -> Shadow(
                            color = glowTint.copy(alpha = (0.16f * p).coerceIn(0f, 0.30f)),
                            offset = Offset.Zero,
                            blurRadius = baseBlurPx * 0.75f
                        )
                        p > 0.18f && animationMode == LyricsAnimationMode.KARAOKE -> shadow
                        else -> null
                    }

                    val start = length
                    append(w.text)
                    addStyle(
                        SpanStyle(
                            color = tokenColor,
                            fontWeight = if (p > 0.06f) FontWeight.ExtraBold else FontWeight.Bold,
                            shadow = tokenShadow
                        ),
                        start = start,
                        end = length
                    )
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
                    letterSpacing = (-0.25).sp
                ),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                text = displayText,
                style = TextStyle(
                    color = textColor,
                    fontSize = if (isBg) 19.sp else 26.sp,
                    lineHeight = if (isBg) 27.sp else 35.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = if (isActive) FontWeight.ExtraBold else if (isBg) FontWeight.Medium else FontWeight.Bold,
                    fontStyle = if (isBg) FontStyle.Italic else FontStyle.Normal,
                    textAlign = TextAlign.Center,
                    letterSpacing = if (isActive) (-0.3).sp else (-0.15).sp,
                    shadow = shadow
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
                    color = Color.White.copy(alpha = if (isActive) 0.64f else 0.34f),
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
