package com.quranmushaf.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.quranmushaf.designsystem.resources.Res
import com.quranmushaf.designsystem.resources.mushaf_uthmani
import org.jetbrains.compose.resources.Font

private val EmeraldLightScheme = lightColorScheme(
    primary = Color(0xFF0F6B5B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA7F3DF),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF8C5E14),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE0B2),
    onSecondaryContainer = Color(0xFF2C1800),
    background = Color(0xFFF6F2E9),
    onBackground = Color(0xFF191C1B),
    surface = Color(0xFFFFFBF2),
    onSurface = Color(0xFF191C1B),
    surfaceContainer = Color(0xFFEFE9DC),
)

private val EmeraldDarkScheme = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF00372F),
    primaryContainer = Color(0xFF0D4F43),
    onPrimaryContainer = Color(0xFFA7F3DF),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF3E2600),
    secondaryContainer = Color(0xFF5C3B00),
    onSecondaryContainer = Color(0xFFFFE0B2),
    background = Color(0xFF0D1311),
    onBackground = Color(0xFFE7EAE8),
    surface = Color(0xFF121816),
    onSurface = Color(0xFFE7EAE8),
    surfaceContainer = Color(0xFF1A2320),
)

private val ExpressiveShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

val LocalMushafFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Serif }

@Composable
fun MushafTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorSchemeOverride: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
    val scheme = colorSchemeOverride ?: if (darkTheme) EmeraldDarkScheme else EmeraldLightScheme
    val tajweedColors = if (darkTheme) TajweedPaletteDefaults.Dark else TajweedPaletteDefaults.Light
    val mushafFont = FontFamily(Font(Res.font.mushaf_uthmani))

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalTajweedColors provides tajweedColors,
        LocalMushafFontFamily provides mushafFont,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = ExpressiveShapes,
            content = content,
        )
    }
}
