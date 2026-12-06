package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.themes.AppThemeConfig
import com.example.themes.ArtworkPresentation
import com.example.themes.PlaybackControlStyle
import com.example.themes.PlaylistCardStyle
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets

@Immutable
data class PersonalThemeTokens(
    val config: AppThemeConfig,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onPrimary: Color,
    val onBackground: Color,
    val onSurface: Color,
    val mutedText: Color,
    val cardShape: Shape,
    val pillShape: Shape,
    val artworkShape: Shape,
    val cardBorderWidth: Dp,
    val cardBorderColor: Color,
    val cardElevation: Dp,
    val screenPadding: Dp,
    val sectionSpacing: Dp,
    val cardPadding: Dp,
    val itemSpacing: Dp,
    val animDurationMs: Int,
    val displayFontFamily: FontFamily,
    val bodyFontFamily: FontFamily,
    val playbackControlStyle: PlaybackControlStyle,
    val playlistCardStyle: PlaylistCardStyle
)

val LocalPersonalThemeTokens = staticCompositionLocalOf {
    buildThemeTokens(ThemePresets.MinimalObsidian)
}

fun buildThemeTokens(config: AppThemeConfig): PersonalThemeTokens {
    val primary = Color(config.primaryHex.toInt())
    val secondary = Color(config.secondaryHex.toInt())
    val accent = Color(config.accentHex.toInt())
    val background = Color(config.backgroundHex.toInt())
    val surface = Color(config.surfaceHex.toInt())
    val surfaceVariant = Color(config.surfaceVariantHex.toInt())
    val onPrimary = Color(config.onPrimaryHex.toInt())
    val onBackground = Color(config.onBackgroundHex.toInt())
    val onSurface = Color(config.onSurfaceHex.toInt())
    val mutedText = onSurface.copy(alpha = 0.66f)

    val radius = config.cornerRadiusDp.coerceIn(0f, 36f)
    val cardShape = RoundedCornerShape(radius.dp)
    val pillShape = when (config.family) {
        ThemeFamily.EXPERIMENTAL -> RoundedCornerShape((radius * 0.4f).coerceAtLeast(0f).dp)
        ThemeFamily.RETRO -> RoundedCornerShape((radius * 0.7f).coerceAtLeast(4f).dp)
        else -> RoundedCornerShape(50)
    }
    val artworkShape: Shape = when (config.artworkPresentation) {
        ArtworkPresentation.CIRCLE_VINYL -> CircleShape
        ArtworkPresentation.SHARP_EDITORIAL -> RoundedCornerShape(2.dp)
        ArtworkPresentation.TILTING_STACK -> RoundedCornerShape((radius * 0.65f).coerceAtLeast(4f).dp)
        ArtworkPresentation.ROUNDED_CARD -> RoundedCornerShape(radius.coerceAtLeast(8f).dp)
    }

    val borderWidth = when (config.family) {
        ThemeFamily.EXPERIMENTAL -> 2.dp
        ThemeFamily.RETRO -> 1.5.dp
        ThemeFamily.MINIMAL -> 0.75.dp
        ThemeFamily.PLAYFUL -> 0.dp
    }
    val borderColor = when (config.family) {
        ThemeFamily.EXPERIMENTAL -> primary.copy(alpha = 0.75f)
        ThemeFamily.RETRO -> secondary.copy(alpha = 0.45f)
        ThemeFamily.MINIMAL -> onSurface.copy(alpha = 0.12f)
        ThemeFamily.PLAYFUL -> Color.Transparent
    }
    val elevation = when (config.family) {
        ThemeFamily.PLAYFUL -> 3.dp
        ThemeFamily.MINIMAL -> 0.dp
        ThemeFamily.RETRO -> 2.dp
        ThemeFamily.EXPERIMENTAL -> 0.dp
    }

    val density = config.densityScale.coerceIn(0.8f, 1.35f)
    val animDur = (300f / config.animationIntensity.coerceIn(0.4f, 1.8f)).toInt().coerceIn(140, 520)

    return PersonalThemeTokens(
        config = config,
        primary = primary,
        secondary = secondary,
        accent = accent,
        background = background,
        surface = surface,
        surfaceVariant = surfaceVariant,
        onPrimary = onPrimary,
        onBackground = onBackground,
        onSurface = onSurface,
        mutedText = mutedText,
        cardShape = cardShape,
        pillShape = pillShape,
        artworkShape = artworkShape,
        cardBorderWidth = borderWidth,
        cardBorderColor = borderColor,
        cardElevation = elevation,
        screenPadding = (16f * density).dp,
        sectionSpacing = (20f * density).dp,
        cardPadding = (14f * density).dp,
        itemSpacing = (10f * density).dp,
        animDurationMs = animDur,
        displayFontFamily = config.displayFont.toFontFamily(),
        bodyFontFamily = config.bodyFont.toFontFamily(),
        playbackControlStyle = config.playbackControlStyle,
        playlistCardStyle = config.playlistCardStyle
    )
}

@Composable
fun PersonalMusicTheme(
    themeConfig: AppThemeConfig = ThemePresets.MinimalObsidian,
    content: @Composable () -> Unit
) {
    val tokens = remember(themeConfig) { buildThemeTokens(themeConfig) }
    val colorScheme = remember(tokens, themeConfig.isDark) {
        if (themeConfig.isDark) {
            darkColorScheme(
                primary = tokens.primary,
                onPrimary = tokens.onPrimary,
                primaryContainer = tokens.surfaceVariant,
                onPrimaryContainer = tokens.onSurface,
                secondary = tokens.secondary,
                onSecondary = tokens.onPrimary,
                secondaryContainer = tokens.surfaceVariant,
                onSecondaryContainer = tokens.onSurface,
                tertiary = tokens.accent,
                onTertiary = tokens.onPrimary,
                background = tokens.background,
                onBackground = tokens.onBackground,
                surface = tokens.surface,
                onSurface = tokens.onSurface,
                surfaceVariant = tokens.surfaceVariant,
                onSurfaceVariant = tokens.mutedText,
                outline = tokens.cardBorderColor.takeIf { it != Color.Transparent }
                    ?: tokens.onSurface.copy(alpha = 0.18f)
            )
        } else {
            lightColorScheme(
                primary = tokens.primary,
                onPrimary = tokens.onPrimary,
                primaryContainer = tokens.surfaceVariant,
                onPrimaryContainer = tokens.onSurface,
                secondary = tokens.secondary,
                onSecondary = tokens.onBackground,
                secondaryContainer = tokens.surfaceVariant,
                onSecondaryContainer = tokens.onSurface,
                tertiary = tokens.accent,
                onTertiary = tokens.onPrimary,
                background = tokens.background,
                onBackground = tokens.onBackground,
                surface = tokens.surface,
                onSurface = tokens.onSurface,
                surfaceVariant = tokens.surfaceVariant,
                onSurfaceVariant = tokens.mutedText,
                outline = tokens.cardBorderColor.takeIf { it != Color.Transparent }
                    ?: tokens.onSurface.copy(alpha = 0.18f)
            )
        }
    }

    val radius = themeConfig.cornerRadiusDp.coerceIn(0f, 36f)
    val shapes = remember(radius) {
        Shapes(
            extraSmall = RoundedCornerShape((radius * 0.35f).dp),
            small = RoundedCornerShape((radius * 0.6f).dp),
            medium = RoundedCornerShape(radius.dp),
            large = RoundedCornerShape((radius * 1.25f).coerceAtMost(36f).dp),
            extraLarge = RoundedCornerShape((radius * 1.5f).coerceAtMost(40f).dp)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !themeConfig.isDark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !themeConfig.isDark
        }
    }

    val typography = remember(tokens.displayFontFamily, tokens.bodyFontFamily) {
        buildTypography(tokens.displayFontFamily, tokens.bodyFontFamily)
    }

    CompositionLocalProvider(LocalPersonalThemeTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
