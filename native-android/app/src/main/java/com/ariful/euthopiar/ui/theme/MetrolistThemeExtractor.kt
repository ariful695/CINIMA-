package com.ariful.euthopiar.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Immutable
data class MetrolistArtworkPalette(
    val seedColor: Color = Color(0xFFDEDEE4),
    val gradientTop: Color = Color(0xFF1A1A1E),
    val gradientMid: Color = Color(0xFF070709),
    val gradientBottom: Color = Color(0xFF000000),
    val accentContainer: Color = Color(0xFFEBEBF0),
    val onAccentContent: Color = Color(0xFF101013),
    val tonalContainer: Color = Color(0xFF1E1E24),
    val onTonalContent: Color = Color(0xFFF6F5FA),
    val pillSwitchTrack: Color = Color(0xFF18181D),
    val inactiveTrack: Color = Color(0xFF33333A),
    val miniPlayerContainer: Color = Color(0xFF151519),
    val miniPlayerText: Color = Color(0xFFF8F8FC),
    val miniPlayerSubText: Color = Color(0xFFB5B5BF),
    val isMonochrome: Boolean = false
)

/**
 * Extracts dominant & vibrant tonal palettes from track artwork using Metrolist's
 * PlayerColorExtractor filtering rules (alpha gating, near-black/white exclusion,
 * skin-tone exclusion, and vibrancy-weighted cluster scoring).
 */
object MetrolistArtworkExtractor {
    private val cacheMutex = Mutex()
    private val cache = LinkedHashMap<String, MetrolistArtworkPalette>(36)

    suspend fun extractPalette(
        context: Context,
        artworkUrl: String?
    ): MetrolistArtworkPalette {
        val cleanUrl = com.ariful.euthopiar.data.ArtworkUrlUtils.upgradeYtmArtworkUrl(artworkUrl)
        if (cleanUrl.isBlank()) return MetrolistArtworkPalette()

        cacheMutex.withLock {
            cache.remove(cleanUrl)?.also {
                cache[cleanUrl] = it
                return it
            }
        }

        val bitmap = fetchSampleBitmap(context, cleanUrl) ?: return MetrolistArtworkPalette()
        val computed = withContext(Dispatchers.Default) {
            extractFromBitmap(bitmap)
        }

        cacheMutex.withLock {
            cache[cleanUrl] = computed
            while (cache.size > 32) {
                val eldest = cache.keys.firstOrNull() ?: break
                cache.remove(eldest)
            }
        }
        return computed
    }

    private suspend fun fetchSampleBitmap(context: Context, url: String): Bitmap? = runCatching {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(128, 128)
            .precision(Precision.EXACT)
            .allowHardware(false)
            .memoryCacheKey("metrolist-colors:$url")
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        drawableToBitmap(result.drawable)
    }.getOrNull()

    private fun drawableToBitmap(drawable: Drawable): Bitmap? {
        if (drawable is BitmapDrawable) {
            val bmp = drawable.bitmap
            if (bmp != null && !bmp.isRecycled) return bmp
        }
        val width = drawable.intrinsicWidth.coerceIn(1, 128)
        val height = drawable.intrinsicHeight.coerceIn(1, 128)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun extractFromBitmap(bitmap: Bitmap): MetrolistArtworkPalette {
        val totalPixels = bitmap.width.toDouble() * bitmap.height.toDouble()
        if (totalPixels <= 0.0) return MetrolistArtworkPalette()
        val scale = sqrt(10_000.0 / totalPixels).coerceAtMost(1.0)
        val source = if (scale < 0.99) {
            Bitmap.createScaledBitmap(
                bitmap,
                ceil(bitmap.width * scale).toInt().coerceAtLeast(1),
                ceil(bitmap.height * scale).toInt().coerceAtLeast(1),
                false
            )
        } else {
            bitmap
        }

        return try {
            val pixels = IntArray(source.width * source.height)
            source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
            paletteFromPixels(pixels)
        } finally {
            if (source !== bitmap) source.recycle()
        }
    }

    private fun paletteFromPixels(pixels: IntArray): MetrolistArtworkPalette {
        // 5-bit per channel quantization (32x32x32 buckets) accumulating exact color sums for accurate centroids.
        val counts = HashMap<Int, Int>(256)
        val sumR = HashMap<Int, Long>(256)
        val sumG = HashMap<Int, Long>(256)
        val sumB = HashMap<Int, Long>(256)
        var totalOpaque = 0
        var coloredCount = 0
        var totalChroma = 0.0

        for (argb in pixels) {
            val alpha = argb ushr 24
            if (alpha < 128) continue
            totalOpaque++
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val maxCh = maxOf(r, g, b)
            val minCh = minOf(r, g, b)
            val chroma = (maxCh - minCh) / 255.0
            totalChroma += chroma

            if (!isAllowedColor(argb)) continue
            coloredCount++
            val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            counts[key] = (counts[key] ?: 0) + 1
            sumR[key] = (sumR[key] ?: 0L) + r
            sumG[key] = (sumG[key] ?: 0L) + g
            sumB[key] = (sumB[key] ?: 0L) + b
        }

        val avgChroma = if (totalOpaque > 0) totalChroma / totalOpaque else 0.0
        val chromaticRatio = if (totalOpaque > 0) coloredCount.toFloat() / totalOpaque else 0f

        if (totalOpaque == 0 || coloredCount == 0 || chromaticRatio < 0.10f || avgChroma < 0.055 || counts.isEmpty()) {
            return monochromePalette()
        }

        // Convert top buckets into centroid ARGB colors
        val clusters = counts.entries
            .sortedByDescending { it.value }
            .take(24)
            .map { (key, count) ->
                val r = ((sumR[key] ?: 0L) / count).toInt().coerceIn(0, 255)
                val g = ((sumG[key] ?: 0L) / count).toInt().coerceIn(0, 255)
                val b = ((sumB[key] ?: 0L) / count).toInt().coerceIn(0, 255)
                val centroid = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                centroid to count
            }

        val dominantEntry = clusters.maxByOrNull { it.second } ?: return monochromePalette()
        val bestEntry = clusters.maxByOrNull { (argb, population) ->
            calculateColorWeight(argb, population, coloredCount)
        } ?: dominantEntry

        val dominantHsv = toHsv(Color(dominantEntry.first))
        val bestHsv = toHsv(Color(bestEntry.first))
        val maxSaturation = maxOf(dominantHsv[1], bestHsv[1])

        if (maxSaturation < 0.24f) {
            return monochromePalette()
        }

        val chosenHsv = if (bestHsv[1] > 0.24f && bestHsv[2] > 0.20f && bestHsv[2] < 0.94f) {
            bestHsv
        } else {
            dominantHsv
        }

        if (chosenHsv[1] < 0.20f) {
            return monochromePalette()
        }

        val hue = chosenHsv[0]
        val rawSat = chosenHsv[1]

        // Smooth non-linear saturation scaling without artificial floor (fixes reddish button on dark/gray cover)
        val satScale = if (rawSat < 0.35f) Math.pow((rawSat / 0.35f).toDouble(), 1.4).toFloat() else 1.0f
        val vibrantSat = (rawSat * 1.05f * satScale).coerceIn(0.16f, 0.82f)
        val bgSat = (rawSat * 0.72f * satScale).coerceIn(0.10f, 0.65f)

        // Primary expressive pill accent (Material 3 vibrant light-accent pills on pure-black player gradient)
        val accentContainer = Color.hsv(
            hue = hue,
            saturation = vibrantSat * 0.80f,
            value = 0.96f
        )
        val onAccent = if (accentContainer.luminance() > 0.36f) {
            Color.hsv(hue, vibrantSat * 0.65f, 0.11f)
        } else {
            Color(0xFFFDFCFE)
        }

        // Tonal containers (Prev/Next circles, Share pill, action buttons)
        val tonalContainer = Color.hsv(
            hue = hue,
            saturation = bgSat * 0.78f,
            value = 0.32f
        )
        val pillTrack = Color.hsv(
            hue = hue,
            saturation = bgSat * 0.68f,
            value = 0.24f
        )
        val inactiveTrack = Color.hsv(
            hue = hue,
            saturation = bgSat * 0.44f,
            value = 0.32f
        )

        // Artwork-tinted gradient backdrop melting cleanly into pure-black OLED (#000000)
        val gradientTop = Color.hsv(
            hue = hue,
            saturation = bgSat * 0.88f,
            value = 0.27f
        )
        val gradientMid = Color.hsv(
            hue = hue,
            saturation = bgSat * 0.60f,
            value = 0.09f
        )
        val gradientBottom = Color.Black

        val miniContainer = Color.hsv(
            hue = hue,
            saturation = bgSat * 0.66f,
            value = 0.19f
        )
        val miniSub = Color.hsv(
            hue = hue,
            saturation = bgSat * 0.26f,
            value = 0.82f
        )

        return MetrolistArtworkPalette(
            seedColor = Color(bestEntry.first),
            gradientTop = gradientTop,
            gradientMid = gradientMid,
            gradientBottom = gradientBottom,
            accentContainer = accentContainer,
            onAccentContent = onAccent,
            tonalContainer = tonalContainer,
            onTonalContent = Color(0xFFF7F7FB),
            pillSwitchTrack = pillTrack,
            inactiveTrack = inactiveTrack,
            miniPlayerContainer = miniContainer,
            miniPlayerText = Color.White,
            miniPlayerSubText = miniSub,
            isMonochrome = false
        )
    }

    private fun monochromePalette(): MetrolistArtworkPalette = MetrolistArtworkPalette(
        seedColor = Color(0xFFE0E0E6),
        gradientTop = Color(0xFF1E1E22),
        gradientMid = Color(0xFF0A0A0C),
        gradientBottom = Color.Black,
        accentContainer = Color(0xFFEAEAEF),
        onAccentContent = Color(0xFF101013),
        tonalContainer = Color(0xFF242429),
        onTonalContent = Color(0xFFF5F5F7),
        pillSwitchTrack = Color(0xFF1C1C20),
        inactiveTrack = Color(0xFF36363D),
        miniPlayerContainer = Color(0xFF161619),
        miniPlayerText = Color.White,
        miniPlayerSubText = Color(0xFFA4A4AF),
        isMonochrome = true
    )

    /** Allows genuine artwork colors while rejecting murky near-black noise or low-chroma muddy pixels. */
    private fun isAllowedColor(argb: Int): Boolean {
        val red = ((argb shr 16) and 0xFF) / 255f
        val green = ((argb shr 8) and 0xFF) / 255f
        val blue = (argb and 0xFF) / 255f
        val max = maxOf(red, green, blue)
        val min = minOf(red, green, blue)
        val chroma = max - min
        val valueSaturation = if (max == 0f) 0f else chroma / max
        val lightness = max * (1f - valueSaturation / 2f)
        if (lightness <= 0.14f || lightness >= 0.94f) return false
        if (chroma < 0.12f || valueSaturation < 0.22f) return false
        return true
    }

    private fun calculateColorWeight(argb: Int, population: Int, totalCount: Int): Float {
        val hsv = toHsv(Color(argb))
        val s = hsv[1]
        val v = hsv[2]
        val popFraction = if (totalCount > 0) population.toFloat() / totalCount else 0.5f
        val midLightBonus = if (v in 0.25f..0.92f) 1.35f else 0.85f
        val vividChroma = Math.pow(s.toDouble(), 1.35).toFloat() * Math.min(1f, v * 1.15f)
        return (popFraction * 0.48f + vividChroma * 0.52f) * midLightBonus * (0.4f + s * 1.4f)
    }

    private fun toHsv(color: Color): FloatArray {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        return hsv
    }
}

@Composable
fun rememberMetrolistArtworkPalette(coverUrl: String?): MetrolistArtworkPalette {
    val context = LocalContext.current
    var rawPalette by remember { mutableStateOf(MetrolistArtworkPalette()) }

    LaunchedEffect(coverUrl) {
        rawPalette = MetrolistArtworkExtractor.extractPalette(context, coverUrl)
    }

    val animSpec = tween<Color>(durationMillis = 520)
    val seedColor by animateColorAsState(rawPalette.seedColor, animSpec, label = "mlSeed")
    val gradientTop by animateColorAsState(rawPalette.gradientTop, animSpec, label = "mlGradTop")
    val gradientMid by animateColorAsState(rawPalette.gradientMid, animSpec, label = "mlGradMid")
    val gradientBottom by animateColorAsState(rawPalette.gradientBottom, animSpec, label = "mlGradBottom")
    val accentContainer by animateColorAsState(rawPalette.accentContainer, animSpec, label = "mlAccent")
    val onAccentContent by animateColorAsState(rawPalette.onAccentContent, animSpec, label = "mlOnAccent")
    val tonalContainer by animateColorAsState(rawPalette.tonalContainer, animSpec, label = "mlTonal")
    val onTonalContent by animateColorAsState(rawPalette.onTonalContent, animSpec, label = "mlOnTonal")
    val pillSwitchTrack by animateColorAsState(rawPalette.pillSwitchTrack, animSpec, label = "mlPillTrack")
    val inactiveTrack by animateColorAsState(rawPalette.inactiveTrack, animSpec, label = "mlInactive")
    val miniContainer by animateColorAsState(rawPalette.miniPlayerContainer, animSpec, label = "mlMiniBg")
    val miniText by animateColorAsState(rawPalette.miniPlayerText, animSpec, label = "mlMiniTxt")
    val miniSubText by animateColorAsState(rawPalette.miniPlayerSubText, animSpec, label = "mlMiniSub")

    return MetrolistArtworkPalette(
        seedColor = seedColor,
        gradientTop = gradientTop,
        gradientMid = gradientMid,
        gradientBottom = gradientBottom,
        accentContainer = accentContainer,
        onAccentContent = onAccentContent,
        tonalContainer = tonalContainer,
        onTonalContent = onTonalContent,
        pillSwitchTrack = pillSwitchTrack,
        inactiveTrack = inactiveTrack,
        miniPlayerContainer = miniContainer,
        miniPlayerText = miniText,
        miniPlayerSubText = miniSubText,
        isMonochrome = rawPalette.isMonochrome
    )
}

fun interpolateColor(start: Color, stop: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + t * (stop.red - start.red),
        green = start.green + t * (stop.green - start.green),
        blue = start.blue + t * (stop.blue - start.blue),
        alpha = start.alpha + t * (stop.alpha - start.alpha)
    )
}

fun formatSleepTimerShort(remainingMs: Long): String {
    val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
    val mins = (totalSec + 59L) / 60L
    val hours = mins / 60L
    val remMins = mins % 60L
    return if (hours > 0L) "${hours}h ${remMins}m" else "${mins}m"
}

fun formatShareSummary(title: String, artist: String, videoId: String): String {
    val safeArtist = artist.ifBlank { "Music" }
    val url = if (videoId.isNotBlank() && !videoId.startsWith("local_")) {
        "https://music.youtube.com/watch?v=$videoId"
    } else ""
    return listOfNotNull("$title — $safeArtist", url.takeIf { it.isNotBlank() }).joinToString("\n")
}

fun Color.mixWith(other: Color, ratio: Float): Color = interpolateColor(this, other, ratio)

fun Color.contrastSafeOnDark(): Color {
    return if (luminance() < 0.25f) Color(0xFFF6F5FA) else this
}
