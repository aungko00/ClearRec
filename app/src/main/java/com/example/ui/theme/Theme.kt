package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ClearRecDarkColorScheme = darkColorScheme(
    primary = StudioCrimsonDark,
    onPrimary = Color.White,
    primaryContainer = StudioCrimsonContainerDark,
    onPrimaryContainer = Color(0xFFFFD8DC),
    secondary = StudioCyanDark,
    onSecondary = Color(0xFF002026),
    secondaryContainer = StudioCyanContainerDark,
    onSecondaryContainer = Color(0xFFBDF2FC),
    tertiary = StudioEmeraldDark,
    onTertiary = Color(0xFF002B1C),
    background = StudioBgDark,
    onBackground = StudioOnSurfaceDark,
    surface = StudioSurfaceDark,
    onSurface = StudioOnSurfaceDark,
    surfaceVariant = StudioSurfaceVariantDark,
    onSurfaceVariant = StudioOnSurfaceMutedDark,
    outline = StudioBorderDark,
    outlineVariant = StudioBorderDark.copy(alpha = 0.6f),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0000),
    surfaceContainerLowest = StudioBgDark,
    surfaceContainerLow = StudioSurfaceDark,
    surfaceContainer = StudioSurfaceDark,
    surfaceContainerHigh = StudioSurfaceVariantDark,
    surfaceContainerHighest = Color(0xFF262C3A)
)

private val ClearRecLightColorScheme = lightColorScheme(
    primary = StudioCrimsonLight,
    onPrimary = Color.White,
    primaryContainer = StudioCrimsonContainerLight,
    onPrimaryContainer = Color(0xFF660815),
    secondary = StudioCyanLight,
    onSecondary = Color.White,
    secondaryContainer = StudioCyanContainerLight,
    onSecondaryContainer = Color(0xFF003642),
    tertiary = StudioEmeraldLight,
    onTertiary = Color.White,
    background = StudioBgLight,
    onBackground = StudioOnSurfaceLight,
    surface = StudioSurfaceLight,
    onSurface = StudioOnSurfaceLight,
    surfaceVariant = StudioSurfaceVariantLight,
    onSurfaceVariant = StudioOnSurfaceMutedLight,
    outline = StudioBorderLight,
    outlineVariant = StudioBorderLight.copy(alpha = 0.7f),
    error = Color(0xFFDC2626),
    onError = Color.White,
    surfaceContainerLowest = StudioSurfaceLight,
    surfaceContainerLow = StudioBgLight,
    surfaceContainer = StudioSurfaceLight,
    surfaceContainerHigh = StudioSurfaceVariantLight,
    surfaceContainerHighest = Color(0xFFE3E7EE)
)

data class ClearRecExtraColors(
    val borderSubtle: Color,
    val statusLive: Color,
    val statusReady: Color,
    val statusWarning: Color,
    val isDark: Boolean
)

val LocalClearRecColors = staticCompositionLocalOf {
    ClearRecExtraColors(
        borderSubtle = StudioBorderDark,
        statusLive = StudioCrimsonDark,
        statusReady = StudioEmeraldDark,
        statusWarning = StudioAmberDark,
        isDark = true
    )
}

val ClearRecShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Composable
fun ClearRecTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) ClearRecDarkColorScheme else ClearRecLightColorScheme
    val extraColors = if (darkTheme) {
        ClearRecExtraColors(
            borderSubtle = StudioBorderDark,
            statusLive = StudioCrimsonDark,
            statusReady = StudioEmeraldDark,
            statusWarning = StudioAmberDark,
            isDark = true
        )
    } else {
        ClearRecExtraColors(
            borderSubtle = StudioBorderLight,
            statusLive = StudioCrimsonLight,
            statusReady = StudioEmeraldLight,
            statusWarning = StudioAmberLight,
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalClearRecColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ClearRecTypography,
            shapes = ClearRecShapes,
            content = content
        )
    }
}
