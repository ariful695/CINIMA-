package com.ariful.euthopiar.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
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
    background = Color(0xFF050508),
    surface = Color(0xFF0B0D14),
    card = Color(0xFF0F121B),
    tile = Color(0xFF141824),
    dock = Color(0xEB0B0D14),
    border = Color(0x26FFFFFF),
    borderStrong = Color(0x42FFFFFF),
    fill = Color(0x14FFFFFF),
    fillStrong = Color(0x24FFFFFF),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFA8B3C5),
    textMuted = Color(0xFF6B778C)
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

    // Metrolist Pure-Black OLED Music Palette
    val MusicCanvas = Color(0xFF000000)
    val MusicSurface = Color(0xFF0D0D10)
    val MusicCapsule = Color(0xFF16161A)
    val MusicPurple = Color(0xFFEAEAEF)
    val MusicLavender = Color(0xFFEAEAEF)
    val MusicLavenderText = Color(0xFF101013)
}

val LocalAccentColor = compositionLocalOf { AvoColors.RedAccent }

private val AvoTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.6).sp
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
    style: ThemeStyle = ThemeStyle.OBSIDIAN,
    content: @Composable () -> Unit
) {
    val palette = when (style) {
        ThemeStyle.OBSIDIAN -> AvoThemePalette(
            background = Color(0xFF050508),
            surface = Color(0xFF0B0D14),
            card = Color(0xFF0F121B),
            tile = Color(0xFF141824),
            dock = Color(0xEB0B0D14),
            border = Color(0x28FFFFFF),
            borderStrong = Color(0x46FFFFFF),
            fill = Color(0x14FFFFFF),
            fillStrong = Color(0x24FFFFFF),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFFA8B3C5),
            textMuted = Color(0xFF6B778C)
        )
        ThemeStyle.AMOLED -> AvoThemePalette(
            background = Color(0xFF000000),
            surface = Color(0xFF060609),
            card = Color(0xFF0A0A0F),
            tile = Color(0xFF101118),
            dock = Color(0xF0050508),
            border = Color(0x26FFFFFF),
            borderStrong = Color(0x44FFFFFF),
            fill = Color(0x12FFFFFF),
            fillStrong = Color(0x22FFFFFF),
            textPrimary = Color.White,
            textSecondary = Color(0xFFB4BAC6),
            textMuted = Color(0xFF727B8C)
        )
        ThemeStyle.GLASS -> AvoThemePalette(
            background = Color(0xFF070913),
            surface = Color(0xFF0E1324),
            card = Color(0xFF141A2E),
            tile = Color(0xFF1A223B),
            dock = Color(0xE60F1528),
            border = Color(0x3EFFFFFF),
            borderStrong = Color(0x62FFFFFF),
            fill = Color(0x1CFFFFFF),
            fillStrong = Color(0x30FFFFFF),
            textPrimary = Color(0xFFF8F7FF),
            textSecondary = Color(0xFFB9BFE0),
            textMuted = Color(0xFF7F88AD)
        )
        ThemeStyle.CINEMATIC -> AvoThemePalette(
            background = Color(0xFF070609),
            surface = Color(0xFF100E15),
            card = Color(0xFF16131D),
            tile = Color(0xFF1E1A28),
            dock = Color(0xEE0D0B12),
            border = Color(0x2CFFFFFF),
            borderStrong = Color(0x48FFFFFF),
            fill = Color(0x16FFFFFF),
            fillStrong = Color(0x26FFFFFF),
            textPrimary = Color(0xFFF7F4F2),
            textSecondary = Color(0xFFB8B0B2),
            textMuted = Color(0xFF81797D)
        )
    }
    val scheme = darkColorScheme(
        primary = accent.color,
        onPrimary = Color.White,
        secondary = if (style == ThemeStyle.GLASS) Color(0xFFA78BFA) else Color(0xFF38BDF8),
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.tile,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border
    )
    val shapes = when (style) {
        ThemeStyle.OBSIDIAN -> Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp)
        )
        ThemeStyle.AMOLED -> Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(20.dp)
        )
        ThemeStyle.GLASS -> Shapes(
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp)
        )
        ThemeStyle.CINEMATIC -> Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(22.dp)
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
        ThemeStyle.OBSIDIAN -> AvoTypography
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
