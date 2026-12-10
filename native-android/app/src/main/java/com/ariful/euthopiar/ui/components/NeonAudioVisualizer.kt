package com.ariful.euthopiar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ariful.euthopiar.ui.screens.MusicPlayerController
import kotlin.math.sqrt

/**
 * Compact mirrored spectrum. Bass starts at the centre and treble moves outward.
 * Every bar is driven by the player's captured FFT levels.
 */
@Composable
fun NeonAudioVisualizer(controller: MusicPlayerController, modifier: Modifier = Modifier) {
    val levels = controller.visualizerLevels
    val hasSignal = controller.isPlaying && controller.visualizerHasSignal

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val halfCount = 18
        val count = halfCount * 2
        val gap = (size.width * 0.012f).coerceAtLeast(1.1f)
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        val centerY = size.height * 0.5f
        val maxHalfHeight = size.height * 0.44f
        val active = Color(0xFF9BE88D)
        val inactive = Color(0xFF9BE88D).copy(alpha = 0.20f)

        // Fine centre guide, intentionally subtle.
        drawLine(
            color = active.copy(alpha = 0.10f),
            start = Offset(size.width * 0.5f, centerY - maxHalfHeight),
            end = Offset(size.width * 0.5f, centerY + maxHalfHeight),
            strokeWidth = 1.dp.toPx()
        )

        for (index in 0 until count) {
            val distanceFromCenter = if (index < halfCount) {
                halfCount - 1 - index
            } else {
                index - halfCount
            }
            // Low frequencies sit beside the centre; higher frequencies move outward.
            val sourcePosition = distanceFromCenter.toFloat() / (halfCount - 1)
            val source = sourcePosition * (levels.size - 1).coerceAtLeast(0)
            val lower = source.toInt().coerceIn(0, (levels.size - 1).coerceAtLeast(0))
            val upper = (lower + 1).coerceAtMost((levels.size - 1).coerceAtLeast(0))
            val blend = source - lower
            val raw = if (levels.isEmpty()) 0f else {
                levels[lower] * (1f - blend) + levels[upper] * blend
            }
            val energy = if (hasSignal) sqrt(raw.coerceIn(0f, 1f)) else 0f
            val halfHeight = if (hasSignal) {
                (1.5.dp.toPx() + energy * maxHalfHeight).coerceAtMost(maxHalfHeight)
            } else {
                1.2.dp.toPx()
            }
            val x = index * (barWidth + gap)

            drawRoundRect(
                color = if (hasSignal) active.copy(alpha = 0.88f) else inactive,
                topLeft = Offset(x, centerY - halfHeight),
                size = Size(barWidth, halfHeight * 2f),
                cornerRadius = CornerRadius(barWidth / 2f)
            )
        }
    }
}
