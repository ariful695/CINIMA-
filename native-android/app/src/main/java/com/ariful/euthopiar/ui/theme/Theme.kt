package com.ariful.euthopiar.ui.theme

import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.ariful.euthopiar.data.ThemeAccent
import com.ariful.euthopiar.data.ThemeStyle

data class AvoThemePalette(
    val background: Color,
    val surface: Color,
    val card: Color,
    val tile: Color,
    val dock: Color,
    val border: Color,
    val borderStrong: Color,
    val fill: Color,
    val fillStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

private val DefaultAvoPalette = AvoThemePalette(
    background = Color(0xFF050609), surface = Color(0xFF0B0E16),
    card = Color(0xFF111520), tile = Color(0xFF101422), dock = Color(0xF50D1220),
    border = Color(0x24FFFFFF), borderStrong = Color(0x38FFFFFF),
    fill = Color(0x14FFFFFF), fillStrong = Color(0x26FFFFFF),
    textPrimary = Color(0xFFF1F5F9), textSecondary = Color(0xFF94A3B8), textMuted = Color(0xFF64748B)
)
val LocalAvoThemePalette = compositionLocalOf { DefaultAvoPalette }

object AvoColors {
    val VoidBlack: Color @Composable get() = LocalAvoThemePalette.current.background
    val BgDark: Color @Composable get() = LocalAvoThemePalette.current.background
    val SurfaceDark: Color @Composable get() = LocalAvoThemePalette.current.surface
    val DockBg: Color @Composable get() = LocalAvoThemePalette.current.dock
    val CardDark: Color @Composable get() = LocalAvoThemePalette.current.card
    val TileDark: Color @Composable get() = LocalAvoThemePalette.current.tile
    val TileHover: Color @Composable get() = LocalAvoThemePalette.current.tile
    val GlassBorder: Color @Composable get() = LocalAvoThemePalette.current.border
    val GlassBorderStrong: Color @Composable get() = LocalAvoThemePalette.current.borderStrong
    val GlassFill: Color @Composable get() = LocalAvoThemePalette.current.fill
    val GlassFillStrong: Color @Composable get() = LocalAvoThemePalette.current.fillStrong
    val TextPrimary: Color @Composable get() = LocalAvoThemePalette.current.textPrimary
    val TextSecondary: Color @Composable get() = LocalAvoThemePalette.current.textSecondary
    val TextMuted: Color @Composable get() = LocalAvoThemePalette.current.textMuted

    val RedAccent = Color(0xFFE50914)
    val PurpleAccent = Color(0xFF8B5CF6)
    val BlueAccent = Color(0xFF3B82F6)

    val ImdbYellow = Color(0xFFF5C518)
    val Emerald = Color(0xFF34D399)

    // Music surfaces and accents inherit the active AVOPLAY theme.
    val MusicCanvas: Color @Composable get() = LocalAvoThemePalette.current.background
    val MusicCapsule: Color @Composable get() = LocalAvoThemePalette.current.surface
    val MusicPurple: Color @Composable get() = LocalAccentColor.current
    val MusicLavender: Color @Composable get() = LocalAvoThemePalette.current.tile
    val MusicLavenderText: Color @Composable get() = LocalAvoThemePalette.current.textPrimary
}

val LocalAccentColor = compositionLocalOf { AvoColors.RedAccent }

/**
 * Generates an authentic Material 3 / Material You tonal light ColorScheme.
 * Uses Android 12+ system dynamic wallpaper palette when available and no custom artwork
 * override is requested; otherwise derives harmonic Material 3 tonal surfaces from [seedColor].
 */
@Composable
fun rememberMaterialYouSearchColorScheme(
    seedColor: Color? = null,
    preferSystemDynamic: Boolean = true,
): ColorScheme {
    val context: Context = LocalContext.current
    val fallbackSeed = seedColor ?: LocalAccentColor.current
    return remember(context, fallbackSeed, preferSystemDynamic) {
        if (preferSystemDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicLightColorScheme(context)
        } else {
            deriveMaterialYouLightScheme(fallbackSeed)
        }
    }
}

fun deriveMaterialYouLightScheme(seed: Color): ColorScheme {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(seed.toArgb(), hsv)
    val hue = hsv[0]
    val hasChroma = hsv[1] >= 0.08f
    val satScale = if (hasChroma) hsv[1].coerceIn(0.32f, 0.78f) else 0.14f

    fun tone(h: Float, s: Float, v: Float): Color =
        Color(AndroidColor.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))

    val primary = tone(hue, satScale.coerceAtLeast(0.45f), 0.48f)
    val primaryContainer = tone(hue, (satScale * 0.42f).coerceIn(0.14f, 0.34f), 0.96f)
    val onPrimaryContainer = tone(hue, (satScale * 0.85f).coerceIn(0.28f, 0.90f), 0.20f)
    val secondaryContainer = tone(hue, (satScale * 0.28f).coerceIn(0.10f, 0.26f), 0.93f)
    val onSecondaryContainer = tone(hue, (satScale * 0.50f).coerceIn(0.16f, 0.60f), 0.24f)

    val background = tone(hue, if (hasChroma) 0.025f else 0.01f, 0.992f)
    val surface = background
    val surfaceLowest = Color.White
    val surfaceLow = tone(hue, if (hasChroma) 0.045f else 0.015f, 0.968f)
    val surfaceContainer = tone(hue, if (hasChroma) 0.065f else 0.022f, 0.948f)
    val surfaceHigh = tone(hue, if (hasChroma) 0.085f else 0.030f, 0.924f)
    val surfaceHighest = tone(hue, if (hasChroma) 0.105f else 0.040f, 0.896f)

    val onSurface = tone(hue, if (hasChroma) 0.14f else 0.05f, 0.13f)
    val onSurfaceVariant = tone(hue, if (hasChroma) 0.18f else 0.06f, 0.36f)
    val outline = tone(hue, if (hasChroma) 0.14f else 0.05f, 0.52f)
    val outlineVariant = tone(hue, if (hasChroma) 0.14f else 0.04f, 0.80f)

    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = tone(hue, satScale * 0.48f, 0.42f),
        onSecondary = Color.White,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tone((hue + 35f), satScale * 0.52f, 0.45f),
        onTertiary = Color.White,
        tertiaryContainer = tone((hue + 35f), 0.26f, 0.94f),
        onTertiaryContainer = tone((hue + 35f), 0.72f, 0.22f),
        background = background,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = surfaceLowest,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        outline = outline,
        outlineVariant = outlineVariant,
    )
}

private val AvoTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun AvoPlayTheme(
    accent: ThemeAccent = ThemeAccent.RED,
    style: ThemeStyle = ThemeStyle.MATERIAL3,
    content: @Composable () -> Unit
) {
    val background = when (style) {
        ThemeStyle.AMOLED -> Color.Black
        ThemeStyle.GLASS -> Color(0xFF10131D)
        ThemeStyle.CINEMATIC -> Color(0xFF080A10)
        ThemeStyle.MATERIAL3 -> Color(0xFF101218)
    }
    val surface = when (style) {
        ThemeStyle.AMOLED -> Color(0xFF080808)
        ThemeStyle.GLASS -> Color(0xFF191D2A)
        ThemeStyle.CINEMATIC -> Color(0xFF10131A)
        ThemeStyle.MATERIAL3 -> Color(0xFF191D26)
    }
    val variant = when (style) {
        ThemeStyle.AMOLED -> Color(0xFF111111)
        ThemeStyle.GLASS -> Color(0xFF242A3A)
        ThemeStyle.CINEMATIC -> Color(0xFF191D27)
        ThemeStyle.MATERIAL3 -> Color(0xFF292F3B)
    }
    val palette = when (style) {
        ThemeStyle.MATERIAL3 -> AvoThemePalette(
            background = Color(0xFF101218), surface = Color(0xFF191D26), card = Color(0xFF202631),
            tile = Color(0xFF292F3B), dock = Color(0xF51A202B), border = Color(0x30FFFFFF),
            borderStrong = Color(0x48FFFFFF), fill = Color(0x18FFFFFF), fillStrong = Color(0x2AFFFFFF),
            textPrimary = Color(0xFFF5F5FA), textSecondary = Color(0xFFB4BAC8), textMuted = Color(0xFF858D9D)
        )
        ThemeStyle.AMOLED -> AvoThemePalette(
            background = Color.Black, surface = Color(0xFF050505), card = Color(0xFF080808),
            tile = Color(0xFF111111), dock = Color(0xF5000000), border = Color(0x26FFFFFF),
            borderStrong = Color(0x40FFFFFF), fill = Color(0x12FFFFFF), fillStrong = Color(0x22FFFFFF),
            textPrimary = Color.White, textSecondary = Color(0xFFB0B0B0), textMuted = Color(0xFF777777)
        )
        ThemeStyle.GLASS -> AvoThemePalette(
            background = Color(0xFF10131D), surface = Color(0xFF191D2A), card = Color(0xFF22283A),
            tile = Color(0xFF2A3146), dock = Color(0xE51A2030), border = Color(0x55FFFFFF),
            borderStrong = Color(0x70FFFFFF), fill = Color(0x20FFFFFF), fillStrong = Color(0x32FFFFFF),
            textPrimary = Color(0xFFF7F5FF), textSecondary = Color(0xFFC0BED0), textMuted = Color(0xFF9290A5)
        )
        ThemeStyle.CINEMATIC -> AvoThemePalette(
            background = Color(0xFF080A10), surface = Color(0xFF10131A), card = Color(0xFF171C26),
            tile = Color(0xFF202633), dock = Color(0xF50C1018), border = Color(0x30FFFFFF),
            borderStrong = Color(0x48FFFFFF), fill = Color(0x16FFFFFF), fillStrong = Color(0x28FFFFFF),
            textPrimary = Color(0xFFF4F3F0), textSecondary = Color(0xFFB5B4B2), textMuted = Color(0xFF858585)
        )
    }
    val scheme = darkColorScheme(
        primary = accent.color,
        onPrimary = Color.White,
        secondary = if (style == ThemeStyle.GLASS) Color(0xFFB8A7FF) else AvoColors.BlueAccent,
        background = background,
        onBackground = palette.textPrimary,
        surface = surface,
        onSurface = palette.textPrimary,
        surfaceVariant = variant,
        onSurfaceVariant = palette.textSecondary,
        outline = if (style == ThemeStyle.GLASS) Color(0x55FFFFFF) else palette.border
    )
    val shapes = when (style) {
        ThemeStyle.MATERIAL3 -> Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)
        )
        ThemeStyle.AMOLED -> Shapes(
            small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp)
        )
        ThemeStyle.GLASS -> Shapes(
            small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(24.dp), large = RoundedCornerShape(32.dp)
        )
        ThemeStyle.CINEMATIC -> Shapes(
            small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(20.dp)
        )
    }
    val typography = when (style) {
        ThemeStyle.GLASS -> AvoTypography.copy(
            headlineLarge = AvoTypography.headlineLarge.copy(fontSize = 30.sp, lineHeight = 36.sp),
            titleMedium = AvoTypography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp)
        )
        ThemeStyle.CINEMATIC -> AvoTypography.copy(
            headlineLarge = AvoTypography.headlineLarge.copy(fontSize = 30.sp, letterSpacing = (-0.8).sp),
            headlineMedium = AvoTypography.headlineMedium.copy(fontSize = 22.sp)
        )
        ThemeStyle.AMOLED -> AvoTypography.copy(
            bodyMedium = AvoTypography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp)
        )
        ThemeStyle.MATERIAL3 -> AvoTypography
    }

    CompositionLocalProvider(
        LocalAccentColor provides accent.color,
        LocalAvoThemePalette provides palette
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
