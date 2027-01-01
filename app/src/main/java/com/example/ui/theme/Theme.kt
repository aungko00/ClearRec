package com.example.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ClearRecLightColorScheme = lightColorScheme(
    primary = StudioCrimsonLight,
    onPrimary = Color.White,
    primaryContainer = StudioCrimsonContainerLight,
    onPrimaryContainer = Color(0xFF6B0A17),
    secondary = StudioCyanLight,
    onSecondary = Color.White,
    secondaryContainer = StudioCyanContainerLight,
    onSecondaryContainer = Color(0xFF00324E),
    tertiary = StudioEmeraldLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF064E3B),
    background = StudioBgLight,
    onBackground = StudioOnSurfaceLight,
    surface = StudioSurfaceLight,
    onSurface = StudioOnSurfaceLight,
    surfaceVariant = StudioSurfaceVariantLight,
    onSurfaceVariant = StudioOnSurfaceMutedLight,
    outline = StudioBorderLight,
    outlineVariant = StudioBorderLight.copy(alpha = 0.72f),
    error = Color(0xFFDC2626),
    onError = Color.White,
    surfaceContainerLowest = StudioSurfaceLight,
    surfaceContainerLow = StudioBgLight,
    surfaceContainer = StudioSurfaceLight,
    surfaceContainerHigh = StudioSurfaceVariantLight,
    surfaceContainerHighest = Color(0xFFE0E6F0)
)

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
    tertiaryContainer = Color(0xFF123B2F),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = StudioBgDark,
    onBackground = StudioOnSurfaceDark,
    surface = StudioSurfaceDark,
    onSurface = StudioOnSurfaceDark,
    surfaceVariant = StudioSurfaceVariantDark,
    onSurfaceVariant = StudioOnSurfaceMutedDark,
    outline = StudioBorderDark,
    outlineVariant = StudioBorderDark.copy(alpha = 0.65f),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0000),
    surfaceContainerLowest = StudioBgDark,
    surfaceContainerLow = StudioSurfaceDark,
    surfaceContainer = StudioSurfaceDark,
    surfaceContainerHigh = StudioSurfaceVariantDark,
    surfaceContainerHighest = Color(0xFF273042)
)

private val ClearRecOceanColorScheme = lightColorScheme(
    primary = OceanPrimary,
    onPrimary = Color.White,
    primaryContainer = OceanPrimaryContainer,
    onPrimaryContainer = Color(0xFF082D69),
    secondary = OceanSecondary,
    onSecondary = Color.White,
    secondaryContainer = OceanSecondaryContainer,
    onSecondaryContainer = Color(0xFF003B5A),
    tertiary = OceanEmerald,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF115E59),
    background = OceanBg,
    onBackground = OceanOnSurface,
    surface = OceanSurface,
    onSurface = OceanOnSurface,
    surfaceVariant = OceanSurfaceVariant,
    onSurfaceVariant = OceanOnSurfaceMuted,
    outline = OceanBorder,
    outlineVariant = OceanBorder.copy(alpha = 0.72f),
    error = Color(0xFFC62828),
    onError = Color.White,
    surfaceContainerLowest = OceanSurface,
    surfaceContainerLow = OceanBg,
    surfaceContainer = OceanSurface,
    surfaceContainerHigh = OceanSurfaceVariant,
    surfaceContainerHighest = Color(0xFFD0E1F2)
)

private val ClearRecSageColorScheme = lightColorScheme(
    primary = SagePrimary,
    onPrimary = Color.White,
    primaryContainer = SagePrimaryContainer,
    onPrimaryContainer = Color(0xFF123726),
    secondary = SageSecondary,
    onSecondary = Color.White,
    secondaryContainer = SageSecondaryContainer,
    onSecondaryContainer = Color(0xFF144235),
    tertiary = SageEmerald,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1F2E3),
    onTertiaryContainer = Color(0xFF0D442E),
    background = SageBg,
    onBackground = SageOnSurface,
    surface = SageSurface,
    onSurface = SageOnSurface,
    surfaceVariant = SageSurfaceVariant,
    onSurfaceVariant = SageOnSurfaceMuted,
    outline = SageBorder,
    outlineVariant = SageBorder.copy(alpha = 0.75f),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    surfaceContainerLowest = SageSurface,
    surfaceContainerLow = SageBg,
    surfaceContainer = SageSurface,
    surfaceContainerHigh = SageSurfaceVariant,
    surfaceContainerHighest = Color(0xFFD4E2D7)
)

private val ClearRecMintColorScheme = lightColorScheme(
    primary = MintPrimary,
    onPrimary = Color.White,
    primaryContainer = MintPrimaryContainer,
    onPrimaryContainer = Color(0xFF003B21),
    secondary = MintSecondary,
    onSecondary = Color.White,
    secondaryContainer = MintSecondaryContainer,
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF002B1A),
    tertiaryContainer = Color(0xFFCCFBEF),
    onTertiaryContainer = Color(0xFF065F46),
    background = MintBg,
    onBackground = MintOnSurface,
    surface = MintSurface,
    onSurface = MintOnSurface,
    surfaceVariant = MintSurfaceVariant,
    onSurfaceVariant = MintOnSurfaceMuted,
    outline = MintBorder,
    outlineVariant = MintBorder.copy(alpha = 0.7f),
    error = Color(0xFFDC2626),
    onError = Color.White,
    surfaceContainerLowest = MintSurface,
    surfaceContainerLow = MintBg,
    surfaceContainer = MintSurface,
    surfaceContainerHigh = MintSurfaceVariant,
    surfaceContainerHighest = Color(0xFFC4F0DD)
)

private val ClearRecDarkMintColorScheme = darkColorScheme(
    primary = DarkMintPrimary,
    onPrimary = Color(0xFF002415),
    primaryContainer = DarkMintPrimaryContainer,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = DarkMintSecondary,
    onSecondary = Color(0xFF002617),
    secondaryContainer = DarkMintSecondaryContainer,
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = DarkMintEmerald,
    onTertiary = Color(0xFF002615),
    tertiaryContainer = Color(0xFF0C3E2B),
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = DarkMintBg,
    onBackground = DarkMintOnSurface,
    surface = DarkMintSurface,
    onSurface = DarkMintOnSurface,
    surfaceVariant = DarkMintSurfaceVariant,
    onSurfaceVariant = DarkMintOnSurfaceMuted,
    outline = DarkMintBorder,
    outlineVariant = DarkMintBorder.copy(alpha = 0.72f),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0000),
    surfaceContainerLowest = DarkMintBg,
    surfaceContainerLow = DarkMintSurface,
    surfaceContainer = DarkMintSurface,
    surfaceContainerHigh = DarkMintSurfaceVariant,
    surfaceContainerHighest = Color(0xFF1B332A)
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
        borderSubtle = StudioBorderLight,
        statusLive = StudioCrimsonLight,
        statusReady = StudioEmeraldLight,
        statusWarning = StudioAmberLight,
        isDark = false
    )
}

val ClearRecShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

enum class ThemeMode {
    LIGHT,
    DARK,
    OCEAN_BLUE,
    SOFT_SAGE,
    LIGHT_MINT,
    DARK_MINT;

    val isDarkTheme: Boolean
        get() = this == DARK || this == DARK_MINT

    val backgroundArgb: Int
        get() = when (this) {
            LIGHT -> StudioBgLight.toArgb()
            DARK -> StudioBgDark.toArgb()
            OCEAN_BLUE -> OceanBg.toArgb()
            SOFT_SAGE -> SageBg.toArgb()
            LIGHT_MINT -> MintBg.toArgb()
            DARK_MINT -> DarkMintBg.toArgb()
        }
}

@Composable
fun ClearRecTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val isDark = themeMode.isDarkTheme

    val colorScheme = when (themeMode) {
        ThemeMode.LIGHT -> ClearRecLightColorScheme
        ThemeMode.DARK -> ClearRecDarkColorScheme
        ThemeMode.OCEAN_BLUE -> ClearRecOceanColorScheme
        ThemeMode.SOFT_SAGE -> ClearRecSageColorScheme
        ThemeMode.LIGHT_MINT -> ClearRecMintColorScheme
        ThemeMode.DARK_MINT -> ClearRecDarkMintColorScheme
    }

    val extraColors = when (themeMode) {
        ThemeMode.LIGHT -> ClearRecExtraColors(
            borderSubtle = StudioBorderLight,
            statusLive = StudioCrimsonLight,
            statusReady = StudioEmeraldLight,
            statusWarning = StudioAmberLight,
            isDark = false
        )
        ThemeMode.DARK -> ClearRecExtraColors(
            borderSubtle = StudioBorderDark,
            statusLive = StudioCrimsonDark,
            statusReady = StudioEmeraldDark,
            statusWarning = StudioAmberDark,
            isDark = true
        )
        ThemeMode.OCEAN_BLUE -> ClearRecExtraColors(
            borderSubtle = OceanBorder,
            statusLive = Color(0xFFD62839),
            statusReady = OceanEmerald,
            statusWarning = OceanAmber,
            isDark = false
        )
        ThemeMode.SOFT_SAGE -> ClearRecExtraColors(
            borderSubtle = SageBorder,
            statusLive = Color(0xFFC0392B),
            statusReady = SageEmerald,
            statusWarning = SageAmber,
            isDark = false
        )
        ThemeMode.LIGHT_MINT -> ClearRecExtraColors(
            borderSubtle = MintBorder,
            statusLive = Color(0xFFE11D48),
            statusReady = MintEmerald,
            statusWarning = MintAmber,
            isDark = false
        )
        ThemeMode.DARK_MINT -> ClearRecExtraColors(
            borderSubtle = DarkMintBorder,
            statusLive = Color(0xFFFF4D6D),
            statusReady = DarkMintEmerald,
            statusWarning = DarkMintAmber,
            isDark = true
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.setBackgroundDrawable(ColorDrawable(themeMode.backgroundArgb))
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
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
