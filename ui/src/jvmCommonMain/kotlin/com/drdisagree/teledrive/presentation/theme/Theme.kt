package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import com.materialkolor.rememberDynamicColorScheme

/**
 * Dark modern, elegant, simple monochrome palette matching the Gallery welcome popup.
 */
private val GalleryElegantDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFD0D0D0),
    onSecondary = Color(0xFF111111),
    secondaryContainer = Color(0xFF232323),
    onSecondaryContainer = Color(0xFFF0F0F0),
    tertiary = Color(0xFFB5B5B5),
    onTertiary = Color(0xFF111111),
    tertiaryContainer = Color(0xFF202020),
    onTertiaryContainer = Color(0xFFE8E8E8),
    background = Color(0xFF0A0A0A),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFA0A0A0),
    surfaceTint = Color(0xFFFFFFFF),
    inverseSurface = Color(0xFFF5F5F5),
    inverseOnSurface = Color(0xFF111111),
    inversePrimary = Color(0xFF111111),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF2B2B2B),
    scrim = Color(0xD9000000),
    surfaceBright = Color(0xFF242424),
    surfaceDim = Color(0xFF050505),
    surfaceContainerLowest = Color(0xFF050505),
    surfaceContainerLow = Color(0xFF101010),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF242424),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF111111),
    errorContainer = Color(0xFF3A1A1A),
    onErrorContainer = Color(0xFFFFB4B4)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TeleDriveTheme(
    darkTheme: Boolean = systemDarkTheme(),
    themeColor: ThemeColor? = null,
    themeStyle: ThemeStyle = ThemeStyle.VIBRANT,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val useSystem = themeColor == null || themeColor == ThemeColor.AUTO
    val baseScheme = if (darkTheme) {
        GalleryElegantDarkScheme
    } else {
        (if (useSystem) platformColorScheme(false) else null)
            ?: rememberDynamicColorScheme(
                seedColor = (themeColor ?: ThemeColor.BLUE).seedColor,
                isDark = false,
                style = themeStyle.paletteStyle
            )
    }
    val colorScheme = if (darkTheme && pureBlack) baseScheme.toPureBlack() else baseScheme

    PlatformThemeSideEffects(darkTheme)

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = TeleDriveTypography,
        shapes = TeleDriveShapes,
        content = content
    )
}
