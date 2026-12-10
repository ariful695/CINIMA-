package com.ariful.euthopiar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ariful.euthopiar.ui.screens.MusicPlayerController
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight Compose-native FFT visualizer for the AVOPLAY now-playing sheet.
 * It consumes the player's real Visualizer FFT bands; it does not generate fake audio.
 */
@Composable
fun NeonAudioVisualizer(
    controller: MusicPlayerController,
    modifier: Modifier = Modifier
) {
    val levels = controller.visualizerLevels
    val playing = controller.isPlaying && controller.visualizerHasSignal
    val bass = if (playing) controller.visualizerBassEnergy.coerceIn(0f, 1f) else 0f
    val phase = controller.visualizerPhase

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val colors = listOf(
            Color(0xFF00F2FE),
            Color(0xFF4FACFE),
            Color(0xFF9D50BB),
            Color(0xFFFF007F),
            Color(0xFFFF8C42),
            Color(0xFFFFD166)
        )
        val neon = Brush.horizontalGradient(colors)
        val centerY = size.height * 0.5f
        val maxBarHeight = size.height * 0.43f

        // Two restrained FFT-reactive ribbons sit behind the spectrum bars.
        fun ribbon(frequency: Float, amplitude: Float, phaseShift: Float): Path {
            val path = Path()
            val points = 72
            for (point in 0..points) {
                val progress = point.toFloat() / points
                val envelope = sin(progress * PI).toFloat()
                val x = progress * size.width
                val y = centerY + sin(progress * PI.toFloat() * 2f * frequency + phase + phaseShift) *
                    amplitude * envelope
                if (point == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            return path
        }

        val ribbonAmplitude = (2.5f + bass * 8f).dp.toPx()
        drawPath(
            path = ribbon(2.2f, ribbonAmplitude, 0f),
            brush = neon,
            alpha = 0.34f,
            style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = ribbon(3.1f, ribbonAmplitude * 0.72f, 1.1f),
            brush = neon,
            alpha = 0.20f,
            style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round)
        )

        val count = 36
        val gap = size.width * 0.012f
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.5f)
        val corner = CornerRadius(barWidth * 0.48f)
        val idleHeight = 0.035f

        for (index in 0 until count) {
            val position = if (count <= 1) 0f else index.toFloat() / (count - 1)
            val sourcePosition = position * (levels.size - 1).coerceAtLeast(0)
            val lower = sourcePosition.toInt().coerceIn(0, (levels.size - 1).coerceAtLeast(0))
            val upper = (lower + 1).coerceAtMost((levels.size - 1).coerceAtLeast(0))
            val fraction = sourcePosition - lower
            val sourceLevel = if (levels.isEmpty()) idleHeight else {
                levels[lower] * (1f - fraction) + levels[upper] * fraction
            }
            val level = if (playing) sqrt(sourceLevel.coerceIn(0f, 1f)) else idleHeight
            val halfHeight = (maxBarHeight * (0.08f + level * 0.92f)).coerceAtLeast(2.dp.toPx())
            val x = index * (barWidth + gap)
            val rect = androidx.compose.ui.geometry.Offset(x, centerY - halfHeight).let {
                androidx.compose.ui.geometry.Rect(it.x, it.y, it.x + barWidth, centerY + halfHeight)
            }

            // A faint wider pass gives a neon halo without expensive blur layers.
            drawRoundRect(
                brush = neon,
                topLeft = Offset(rect.left - 0.7f, rect.top - 0.7f),
                size = Size(rect.width + 1.4f, rect.height + 1.4f),
                cornerRadius = corner,
                alpha = 0.13f
            )
            drawRoundRect(
                brush = neon,
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height),
                cornerRadius = corner,
                alpha = if (playing) 0.92f else 0.30f
            )
        }
    }
}
