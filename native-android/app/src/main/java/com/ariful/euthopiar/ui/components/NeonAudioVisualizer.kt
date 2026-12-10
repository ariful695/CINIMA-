package com.ariful.euthopiar.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ariful.euthopiar.ui.screens.MusicPlayerController
import kotlin.math.sqrt

/**
 * Compact mirrored spectrum. Bass starts at the centre and treble moves outward.
 * Its accent is extracted from the current track artwork and softly cross-fades
 * whenever the playing track changes.
 */
@Composable
fun NeonAudioVisualizer(
    controller: MusicPlayerController,
    artworkUrl: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fallback = Color(0xFF9BE88D)
    var artworkAccent by remember { mutableStateOf(fallback) }

    LaunchedEffect(artworkUrl) {
        artworkAccent = fallback
        if (!artworkUrl.isNullOrBlank()) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .allowHardware(false)
                    .size(64)
                    .build()
                val result = context.imageLoader.execute(request)
                if (result is SuccessResult) {
                    val bitmap = result.drawable.toBitmap(64, 64, Bitmap.Config.ARGB_8888)
                    extractArtworkAccent(bitmap)
                } else {
                    fallback
                }
            }.onSuccess { artworkAccent = it }
                .onFailure { artworkAccent = fallback }
        }
    }

    val active by animateColorAsState(
        targetValue = artworkAccent,
        animationSpec = tween(durationMillis = 650),
        label = "artworkMatchedVisualizerColor"
    )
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
        val inactive = active.copy(alpha = 0.20f)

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
                color = if (hasSignal) active.copy(alpha = 0.92f) else inactive,
                topLeft = Offset(x, centerY - halfHeight),
                size = Size(barWidth, halfHeight * 2f),
                cornerRadius = CornerRadius(barWidth / 2f)
            )
        }
    }
}

/** Samples a tiny downscaled bitmap and favours vivid mid-tone artwork colours. */
private fun extractArtworkAccent(bitmap: Bitmap): Color {
    var red = 0.0
    var green = 0.0
    var blue = 0.0
    var totalWeight = 0.0

    val stepX = (bitmap.width / 24).coerceAtLeast(1)
    val stepY = (bitmap.height / 24).coerceAtLeast(1)
    for (y in 0 until bitmap.height step stepY) {
        for (x in 0 until bitmap.width step stepX) {
            val pixel = bitmap.getPixel(x, y)
            val alpha = AndroidColor.alpha(pixel) / 255f
            val r = AndroidColor.red(pixel) / 255f
            val g = AndroidColor.green(pixel) / 255f
            val b = AndroidColor.blue(pixel) / 255f
            val hsv = FloatArray(3)
            AndroidColor.RGBToHSV(
                AndroidColor.red(pixel),
                AndroidColor.green(pixel),
                AndroidColor.blue(pixel),
                hsv
            )
            if (alpha < 0.75f || hsv[1] < 0.20f || hsv[2] < 0.16f || hsv[2] > 0.96f) continue

            val weight = alpha * (0.35f + hsv[1] * 1.4f) * (0.55f + (1f - kotlin.math.abs(hsv[2] - 0.58f)))
            red += r * weight
            green += g * weight
            blue += b * weight
            totalWeight += weight
        }
    }

    if (totalWeight <= 0.0) return Color(0xFF9BE88D)
    val rr = (red / totalWeight).toFloat().coerceIn(0f, 1f)
    val gg = (green / totalWeight).toFloat().coerceIn(0f, 1f)
    val bb = (blue / totalWeight).toFloat().coerceIn(0f, 1f)
    val hsv = FloatArray(3)
    AndroidColor.RGBToHSV(
        (rr * 255).toInt(),
        (gg * 255).toInt(),
        (bb * 255).toInt(),
        hsv
    )
    hsv[1] = hsv[1].coerceIn(0.48f, 0.88f)
    hsv[2] = hsv[2].coerceIn(0.72f, 0.96f)
    return Color(AndroidColor.HSVToColor(hsv))
}
