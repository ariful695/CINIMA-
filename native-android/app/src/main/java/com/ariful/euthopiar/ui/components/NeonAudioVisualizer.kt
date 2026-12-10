package com.ariful.euthopiar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ariful.euthopiar.ui.screens.MusicPlayerController
import kotlin.math.sqrt

/** Minimal AVOPLAY spectrum driven only by captured player FFT data. */
@Composable
fun NeonAudioVisualizer(controller: MusicPlayerController, modifier: Modifier = Modifier) {
    val levels = controller.visualizerLevels
    val hasSignal = controller.isPlaying && controller.visualizerHasSignal

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val count = 40
        val gap = (size.width * 0.009f).coerceAtLeast(1.2f)
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
        val centerY = size.height * 0.5f
        val maxHalfHeight = size.height * 0.43f
        val barBrush = Brush.horizontalGradient(
            listOf(
                Color(0xFF477B35),
                Color(0xFF8DE084),
                Color(0xFFD7E56C),
                Color(0xFF8DE084),
                Color(0xFF477B35)
            )
        )

        drawLine(
            color = Color(0xFF8DE084).copy(alpha = 0.13f),
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = 1.dp.toPx()
        )

        for (index in 0 until count) {
            val position = index.toFloat() / (count - 1)
            val sourcePosition = position * (levels.size - 1).coerceAtLeast(0)
            val lower = sourcePosition.toInt().coerceIn(0, (levels.size - 1).coerceAtLeast(0))
            val upper = (lower + 1).coerceAtMost((levels.size - 1).coerceAtLeast(0))
            val blend = sourcePosition - lower
            val raw = if (levels.isEmpty()) 0f else {
                levels[lower] * (1f - blend) + levels[upper] * blend
            }
            val energy = if (hasSignal) sqrt(raw.coerceIn(0f, 1f)) else 0f
            val halfHeight = if (hasSignal) {
                (2.dp.toPx() + energy * maxHalfHeight).coerceAtMost(maxHalfHeight)
            } else 1.2.dp.toPx()
            val x = index * (barWidth + gap)

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, centerY - halfHeight),
                size = Size(barWidth, halfHeight * 2f),
                cornerRadius = CornerRadius(barWidth / 2f),
                alpha = if (hasSignal) 0.96f else 0.28f
            )
        }
    }
}
