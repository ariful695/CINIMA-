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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariful.euthopiar.data.MusicLyricsData
import com.ariful.euthopiar.data.SyncedLyricLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// Classic smooth Metrolist scroll curve anchored cleanly at viewport center
private val MetrolistSmoothScrollEasing = CubicBezierEasing(0.32f, 0.0f, 0.16f, 1.0f)
private const val METROLIST_SCROLL_DURATION_MS = 520

/**
 * Classic smooth Metrolist lyrics view: silky line-by-line fade, gentle scale spring,
 * subtle luminous active glow, and smooth centered auto-scroll (no word-to-word wipes).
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
    topEdgeColor: Color = Color(0xFF101014),
    bottomEdgeColor: Color = Color(0xFF0A0A0D),
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var manualHoldUntilMs by remember { mutableLongStateOf(0L) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    val scrollTargetIdx by remember(lyricsLines) {
        derivedStateOf {
            // Slight lead so the upcoming line glides smoothly into center right as vocals start
            val presentationLeadMs = 180L
            lyricsLines.indexOfLast { clockPosMsProvider() + presentationLeadMs >= it.timeMs }
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            manualHoldUntilMs = SystemClock.elapsedRealtime() + 3_500L
        }
    }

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
            val anchorY = viewportH * 0.46f
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == scrollTargetIdx }
            if (visibleItem != null) {
                val targetTop = anchorY - (visibleItem.size / 2f)
                val delta = visibleItem.offset - targetTop
                if (abs(delta) > 2f) {
                    listState.animateScrollBy(
                        value = delta,
                        animationSpec = tween(
                            durationMillis = METROLIST_SCROLL_DURATION_MS,
                            easing = MetrolistSmoothScrollEasing
                        )
                    )
                }
            } else {
                listState.scrollToItem(index = scrollTargetIdx, scrollOffset = 0)
                withFrameNanos { }
                val freshLayout = listState.layoutInfo
                val freshAnchorY = freshLayout.viewportSize.height * 0.46f
                val freshItem = freshLayout.visibleItemsInfo.firstOrNull { it.index == scrollTargetIdx }
                if (freshItem != null) {
                    val targetTop = freshAnchorY - (freshItem.size / 2f)
                    val delta = freshItem.offset - targetTop
                    if (abs(delta) > 2f) {
                        listState.animateScrollBy(
                            value = delta,
                            animationSpec = tween(
                                durationMillis = METROLIST_SCROLL_DURATION_MS,
                                easing = MetrolistSmoothScrollEasing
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
        lerp(Color.White, accentColor, 0.32f)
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
            val sourceLabel = lyricsData?.provider?.takeIf { it.isNotBlank() } ?: "Synced"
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
                    top = maxHeight * 0.34f,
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
                    MetrolistSmoothLyricRow(
                        line = line,
                        isActive = isActive,
                        isPast = isPast,
                        distanceFromActive = distanceFromActive,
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
                    .height(42.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to topEdgeColor.copy(alpha = 0.92f),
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
                            1f to bottomEdgeColor.copy(alpha = 0.94f)
                        )
                    )
            )
        }
    }
}

@Composable
private fun MetrolistSmoothLyricRow(
    line: SyncedLyricLine,
    isActive: Boolean,
    isPast: Boolean,
    distanceFromActive: Int,
    glowTint: Color,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val isBg = line.isBackground

    val targetAlpha = when {
        isActive && !isBg -> 1.0f
        isActive -> 0.85f
        isBg -> 0.24f
        distanceFromActive == 1 -> 0.46f
        distanceFromActive == 2 -> 0.29f
        distanceFromActive == 3 -> 0.21f
        isPast -> 0.16f
        else -> 0.17f
    }

    val lineAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "smoothLyricAlpha"
    )

    val lineScale by animateFloatAsState(
        targetValue = when {
            isActive && !isBg -> 1.06f
            isActive -> 1.02f
            distanceFromActive == 1 -> 0.96f
            else -> 0.93f
        },
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 210f),
        label = "smoothLyricScale"
    )

    val liftTargetPx = with(density) { if (isActive) (-3).dp.toPx() else 0f }
    val lineLiftPx by animateFloatAsState(
        targetValue = liftTargetPx,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 220f),
        label = "smoothLyricLift"
    )

    val glowStrength by animateFloatAsState(
        targetValue = if (isActive && !isBg) 0.36f else 0f,
        animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
        label = "smoothLyricGlow"
    )

    val textColor by animateColorAsState(
        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.94f),
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "smoothLyricColor"
    )

    val shadow = if (glowStrength > 0.01f) {
        Shadow(
            color = glowTint.copy(alpha = glowStrength),
            offset = Offset.Zero,
            blurRadius = with(density) { 14.dp.toPx() }
        )
    } else {
        null
    }

    val displayText = remember(line.text, line.words) {
        line.text.ifBlank {
            line.words.joinToString("") { w ->
                (if (w.spaceBefore) " " else "") + w.text
            }.trim()
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = lineAlpha
                scaleX = lineScale
                scaleY = lineScale
                translationY = lineLiftPx
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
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
