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
    val textMuted: Color,
    val glowPrimary: Color = Color(0xFF7C3AED),
    val glowSecondary: Color = Color(0xFF22D3EE)
)

private val DefaultAvoPalette = AvoThemePalette(
    background = Color(0xFF06070A),
    surface = Color(0xC20E1117),
    card = Color(0xB3141821),
    tile = Color(0x9E1B202C),
    dock = Color(0xCC0C0F16),
    border = Color(0x34FFFFFF),
    borderStrong = Color(0x5CFFFFFF),
    fill = Color(0x16FFFFFF),
    fillStrong = Color(0x2AFFFFFF),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFB4BCCB),
    textMuted = Color(0xFF7B8598),
    glowPrimary = Color(0xFF7C3AED),
    glowSecondary = Color(0xFF22D3EE)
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

    val GlassWhite = Color(0xFFF1F5F9)
    val GlassFrost = Color(0x33FFFFFF)
    val GlassHighlight = Color(0x66FFFFFF)
    val AmbientViolet = Color(0xFF8B5CF6)
    val AmbientCyan = Color(0xFF22D3EE)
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

// Pure neutral frosted silver-white glass token (no red/purple/blue theme color coupling)
val LocalAccentColor = compositionLocalOf { AvoColors.GlassWhite }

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
    style: ThemeStyle = ThemeStyle.OBSIDIAN,
    content: @Composable () -> Unit
) {
    val palette = when (style) {
        ThemeStyle.OBSIDIAN -> AvoThemePalette(
            background = Color(0xFF06070A),
            surface = Color(0xC20E1117),
            card = Color(0xB3141821),
            tile = Color(0x9E1B202C),
            dock = Color(0xCC0C0F16),
            border = Color(0x30FFFFFF),
            borderStrong = Color(0x52FFFFFF),
            fill = Color(0x18FFFFFF),
            fillStrong = Color(0x2BFFFFFF),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFFB4BCCB),
            textMuted = Color(0xFF7B8598)
        )
        ThemeStyle.AMOLED -> AvoThemePalette(
            background = Color(0xFF000000),
            surface = Color(0xB80A0A0D),
            card = Color(0xB3101116),
            tile = Color(0x99161820),
            dock = Color(0xD9070709),
            border = Color(0x2CFFFFFF),
            borderStrong = Color(0x4EFFFFFF),
            fill = Color(0x14FFFFFF),
            fillStrong = Color(0x26FFFFFF),
            textPrimary = Color.White,
            textSecondary = Color(0xFFB8BFC9),
            textMuted = Color(0xFF7A8292)
        )
        ThemeStyle.GLASS -> AvoThemePalette(
            background = Color(0xFF080A0E),
            surface = Color(0xA6161B24),
            card = Color(0x991C222E),
            tile = Color(0x8C232A38),
            dock = Color(0xB8141922),
            border = Color(0x44FFFFFF),
            borderStrong = Color(0x6CFFFFFF),
            fill = Color(0x20FFFFFF),
            fillStrong = Color(0x36FFFFFF),
            textPrimary = Color(0xFFFAFAFC),
            textSecondary = Color(0xFFC2C9D6),
            textMuted = Color(0xFF8790A1)
        )
        ThemeStyle.CINEMATIC -> AvoThemePalette(
            background = Color(0xFF050507),
            surface = Color(0xCC0D0E12),
            card = Color(0xBD12141A),
            tile = Color(0xA8181B23),
            dock = Color(0xD60A0B0F),
            border = Color(0x2CFFFFFF),
            borderStrong = Color(0x4AFFFFFF),
            fill = Color(0x16FFFFFF),
            fillStrong = Color(0x28FFFFFF),
            textPrimary = Color(0xFFF6F7F9),
            textSecondary = Color(0xFFB0B7C3),
            textMuted = Color(0xFF767E8D)
        )
    }
    val scheme = darkColorScheme(
        primary = AvoColors.GlassWhite,
        onPrimary = Color(0xFF080A0F),
        secondary = Color(0xFFCBD5E1),
        onSecondary = Color(0xFF080A0F),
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
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(26.dp)
        )
        ThemeStyle.AMOLED -> Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(22.dp)
        )
        ThemeStyle.GLASS -> Shapes(
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp)
        )
        ThemeStyle.CINEMATIC -> Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp)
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
        LocalAccentColor provides AvoColors.GlassWhite,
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
