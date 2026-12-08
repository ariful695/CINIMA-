package com.ariful.euthopiar.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape\nimport androidx.compose.material3.MaterialTheme\nimport androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp\nimport androidx.compose.ui.unit.dp
import com.ariful.euthopiar.data.ThemeAccent\nimport com.ariful.euthopiar.data.ThemeStyle

object AvoColors {
    val VoidBlack = Color(0xFF050609)
    val BgDark = Color(0xFF07090E)
    val SurfaceDark = Color(0xFF0B0E16)
    val DockBg = Color(0xF50D1220)
    val CardDark = Color(0xFF111520)
    val TileDark = Color(0xFF101422)
    val TileHover = Color(0xFF161B2C)

    val GlassBorder = Color(0x24FFFFFF)
    val GlassBorderStrong = Color(0x38FFFFFF)
    val GlassFill = Color(0x14FFFFFF)
    val GlassFillStrong = Color(0x26FFFFFF)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val RedAccent = Color(0xFFE50914)
    val PurpleAccent = Color(0xFF8B5CF6)
    val BlueAccent = Color(0xFF3B82F6)

    val ImdbYellow = Color(0xFFF5C518)
    val Emerald = Color(0xFF34D399)

    // Rhythm Music Palette
    val MusicCanvas = Color(0xFF100E14)
    val MusicCapsule = Color(0xFF1C1A22)
    val MusicPurple = Color(0xFF5842B8)
    val MusicLavender = Color(0xFFDFD7FF)
    val MusicLavenderText = Color(0xFF1C1538)
}

val LocalAccentColor = compositionLocalOf { AvoColors.RedAccent }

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
    val isAmoled = style == ThemeStyle.AMOLED
    val background = when (style) {
        ThemeStyle.AMOLED -> Color.Black
        ThemeStyle.GLASS -> Color(0xFF10131D)
        ThemeStyle.CINEMATIC -> Color(0xFF080A10)
        ThemeStyle.MATERIAL3 -> AvoColors.BgDark
    }
    val surface = when (style) {
        ThemeStyle.AMOLED -> Color(0xFF080808)
        ThemeStyle.GLASS -> Color(0xFF191D2A)
        ThemeStyle.CINEMATIC -> Color(0xFF10131A)
        ThemeStyle.MATERIAL3 -> AvoColors.CardDark
    }
    val variant = when (style) {
        ThemeStyle.AMOLED -> Color(0xFF111111)
        ThemeStyle.GLASS -> Color(0xFF242A3A)
        ThemeStyle.CINEMATIC -> Color(0xFF191D27)
        ThemeStyle.MATERIAL3 -> AvoColors.TileDark
    }
    val scheme = darkColorScheme(
        primary = accent.color,
        onPrimary = Color.White,
        secondary = if (style == ThemeStyle.GLASS) Color(0xFFB8A7FF) else AvoColors.BlueAccent,
        background = background,
        onBackground = AvoColors.TextPrimary,
        surface = surface,
        onSurface = AvoColors.TextPrimary,
        surfaceVariant = variant,
        onSurfaceVariant = AvoColors.TextSecondary,
        outline = if (style == ThemeStyle.GLASS) Color(0x55FFFFFF) else AvoColors.GlassBorder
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

    CompositionLocalProvider(LocalAccentColor provides accent.color) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
