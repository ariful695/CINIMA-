package com.ariful.euthopiar.ui.screens

import android.os.SystemClock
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
import androidx.compose.foundation.layout.Spacer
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

private val SmoothScrollEasing = CubicBezierEasing(0.32f, 0.0f, 0.16f, 1.0f)
private const val SMOOTH_SCROLL_DURATION_MS = 500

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

/**
 * Word/syllable-synced Jetpack Compose lyrics engine supporting all 6 animation modes
 * (APPLE, KARAOKE, GLOW, SLIDE, FADE, NONE), line-by-line fallback toggle,
 * CJK-safe `hasTrailingSpace` token spacing, true viewport centering,
 * transliteration line support, and uniform per-song timing offset.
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
    topEdgeColor: Color = Color(0xFF101014),
    bottomEdgeColor: Color = Color(0xFF0A0A0D),
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var manualHoldUntilMs by remember { mutableLongStateOf(0L) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    val scrollTargetIdx by remember(lyricsLines) {
        derivedStateOf {
            val presentationLeadMs = 150L
            lyricsLines.indexOfLast { clockPosMsProvider() + presentationLeadMs >= it.timeMs }
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            manualHoldUntilMs = SystemClock.elapsedRealtime() + 3_500L
        }
    }

    // True window centering: offset = (H_viewport / 2) - (H_activeItem / 2)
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
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTargetIdx }
            if (visibleItem != null) {
                val targetTop = (viewportH / 2f) - (visibleItem.size / 2f)
                val delta = visibleItem.offset - targetTop
                if (abs(delta) > 2f) {
                    listState.animateScrollBy(
                        value = delta,
                        animationSpec = tween(
                            durationMillis = SMOOTH_SCROLL_DURATION_MS,
                            easing = SmoothScrollEasing
                        )
                    )
                }
            } else {
                listState.scrollToItem(index = scrollTargetIdx, scrollOffset = 0)
                withFrameNanos { }
                val freshLayout = listState.layoutInfo
                val freshViewportH = freshLayout.viewportSize.height
                val freshItem = freshLayout.visibleItemsInfo.firstOrNull { it.index == scrollTargetIdx }
                if (freshItem != null && freshViewportH > 0) {
                    val targetTop = (freshViewportH / 2f) - (freshItem.size / 2f)
                    val delta = freshItem.offset - targetTop
                    if (abs(delta) > 2f) {
                        listState.animateScrollBy(
                            value = delta,
                            animationSpec = tween(
                                durationMillis = SMOOTH_SCROLL_DURATION_MS,
                                easing = SmoothScrollEasing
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

    val glowTint = remember(accentColor) {
        lerp(Color.White, accentColor, 0.34f)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Provider attribution + animation mode + line toggle + per-song timing offset bar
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
                val sourceLabel = lyricsData?.provider?.takeIf { it.isNotBlank() } ?: "Synced"
                val granBadge = when {
                    lyricsData?.granularity.equals("syllable", true) -> " · SYL"
                    lyricsData?.hasWordSync == true || lyricsData?.granularity.equals("word", true) -> " · WRD"
                    else -> ""
                }
                Text(
                    text = sourceLabel + granBadge,
                    color = Color.White.copy(alpha = 0.54f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
                if (onCycleAnimationMode != null) {
                    Text(
                        text = animationMode.label,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { onCycleAnimationMode() }
                            .padding(horizontal = 6.dp, vertical = 2.5.dp)
                    )
                }
                if (onToggleLineByLine != null) {
                    Text(
                        text = if (lineByLineOnly) "LINE" else "WORD",
                        color = if (lineByLineOnly) Color.Black else Color.White.copy(alpha = 0.78f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (lineByLineOnly) accentColor else Color.White.copy(alpha = 0.08f)
                            )
                            .clickable { onToggleLineByLine() }
                            .padding(horizontal = 6.dp, vertical = 2.5.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "−0.2s",
                    color = Color.White.copy(alpha = 0.58f),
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
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onAdjustSync(200L) }
                        .padding(horizontal = 6.dp, vertical = 2.5.dp)
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (showIntroDots) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = maxHeight * 0.22f)
                ) {
                    MetrolistInterludeDotsSmooth(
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
                    start = 20.dp,
                    end = 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp)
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
                        distanceFromActive = distanceFromActive,
                        animationMode = animationMode,
                        lineByLineOnly = lineByLineOnly,
                        glowTint = glowTint,
                        onClick = {
                            manualHoldUntilMs = 0L
                            onSeekToLine(line.timeMs)
                        }
                    )
                }
            }

            // Soft top & bottom gradient scrims (also prevents Android 10 layer flashing)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to topEdgeColor.copy(alpha = 0.94f),
                            1f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to bottomEdgeColor.copy(alpha = 0.95f)
                        )
                    )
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
    distanceFromActive: Int,
    animationMode: LyricsAnimationMode,
    lineByLineOnly: Boolean,
    glowTint: Color,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val isBg = line.isBackground

    val targetAlpha = when {
        isActive && !isBg -> 1.0f
        isActive -> 0.86f
        isBg -> 0.24f
        distanceFromActive == 1 -> 0.46f
        distanceFromActive == 2 -> 0.29f
        distanceFromActive == 3 -> 0.21f
        isPast -> 0.16f
        else -> 0.17f
    }

    val lineAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "lyricLineAlpha"
    )

    val lineScale by animateFloatAsState(
        targetValue = when {
            isActive && !isBg && animationMode == LyricsAnimationMode.APPLE -> 1.06f
            isActive && !isBg -> 1.035f
            isActive -> 1.02f
            distanceFromActive == 1 -> 0.96f
            else -> 0.93f
        },
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 220f),
        label = "lyricLineScale"
    )

    val liftTargetPx = with(density) {
        if (isActive && animationMode == LyricsAnimationMode.APPLE) (-3).dp.toPx() else 0f
    }
    val lineLiftPx by animateFloatAsState(
        targetValue = liftTargetPx,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 220f),
        label = "lyricLineLift"
    )

    val slideXTargetPx = with(density) {
        if (isActive && animationMode == LyricsAnimationMode.SLIDE) 4.dp.toPx() else 0f
    }
    val lineSlideXPx by animateFloatAsState(
        targetValue = slideXTargetPx,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "lyricLineSlide"
    )

    val glowStrength by animateFloatAsState(
        targetValue = when {
            !isActive || isBg -> 0f
            animationMode == LyricsAnimationMode.GLOW -> 0.56f
            animationMode == LyricsAnimationMode.APPLE -> 0.34f
            animationMode == LyricsAnimationMode.KARAOKE -> 0.24f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "lyricLineGlow"
    )

    val textColor by animateColorAsState(
        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.94f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "lyricLineColor"
    )

    val shadow = if (glowStrength > 0.01f) {
        Shadow(
            color = glowTint.copy(alpha = glowStrength),
            offset = Offset.Zero,
            blurRadius = with(density) {
                (if (animationMode == LyricsAnimationMode.GLOW) 18.dp else 13.dp).toPx()
            }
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
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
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
                    val p = ((adjMs - wStart).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

                    val tokenColor = when (animationMode) {
                        LyricsAnimationMode.FADE -> Color.White.copy(alpha = 0.34f + 0.66f * p)
                        LyricsAnimationMode.KARAOKE,
                        LyricsAnimationMode.GLOW,
                        LyricsAnimationMode.APPLE,
                        LyricsAnimationMode.SLIDE -> {
                            val blended = lerp(Color.White.copy(alpha = 0.36f), Color.White, p)
                            if (p in 0.05f..0.99f && animationMode == LyricsAnimationMode.GLOW) {
                                lerp(blended, glowTint, 0.25f)
                            } else {
                                blended
                            }
                        }
                        LyricsAnimationMode.NONE -> Color.White
                    }

                    val tokenShadow = when {
                        p > 0.08f && animationMode == LyricsAnimationMode.GLOW -> Shadow(
                            color = glowTint.copy(alpha = 0.62f * p),
                            offset = Offset.Zero,
                            blurRadius = with(density) { 18.dp.toPx() }
                        )
                        p > 0.12f && animationMode == LyricsAnimationMode.APPLE -> Shadow(
                            color = glowTint.copy(alpha = 0.38f * p),
                            offset = Offset.Zero,
                            blurRadius = with(density) { 12.dp.toPx() }
                        )
                        p > 0.20f && animationMode == LyricsAnimationMode.KARAOKE -> shadow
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
                    // Critical CJK fix (never insert forced spaces between non-spaced tokens)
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

        // Render romanization/transliteration cleanly below the original line with zero stacked glow
        val translit = line.transliteration?.takeIf { it.isNotBlank() }
        if (translit != null) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = translit,
                style = TextStyle(
                    color = Color.White.copy(alpha = if (isActive) 0.62f else 0.34f),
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
    val transition = rememberInfiniteTransition(label = "mlInterludeSmooth")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mlInterludePhaseSmooth"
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
