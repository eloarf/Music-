package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.themes.AppThemeConfig
import com.example.themes.ArtworkPresentation
import com.example.themes.ButtonVariant
import com.example.themes.ComponentStyleConfig
import com.example.themes.MotionConfig
import com.example.themes.PlaybackControlStyle
import com.example.themes.PlaylistCardStyle
import com.example.themes.SkinId
import com.example.themes.TextRole
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets
import com.example.themes.TypographyConfig

@Immutable
data class PersonalThemeTokens(
    val config: AppThemeConfig,
    val skinId: SkinId,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val secondaryContainer: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val onPrimary: Color,
    val onBackground: Color,
    val onSurface: Color,
    val mutedText: Color,
    val cardShape: Shape,
    val buttonShape: Shape,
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
    val typographyConfig: TypographyConfig,
    val componentStyle: ComponentStyleConfig,
    val motionConfig: MotionConfig,
    val playbackControlStyle: PlaybackControlStyle,
    val playlistCardStyle: PlaylistCardStyle,
    val numericTextStyle: TextStyle,
    val metadataTextStyle: TextStyle,
    val songTitleTextStyle: TextStyle,
    val artistTextStyle: TextStyle,
    val sectionHeaderTextStyle: TextStyle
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
    val secondaryContainer = Color((config.secondaryContainerHex ?: config.surfaceVariantHex).toInt())
    val gradientStart = Color((config.gradientStartHex ?: config.primaryHex).toInt())
    val gradientEnd = Color((config.gradientEndHex ?: config.accentHex).toInt())
    val onPrimary = Color(config.onPrimaryHex.toInt())
    val onBackground = Color(config.onBackgroundHex.toInt())
    val onSurface = Color(config.onSurfaceHex.toInt())
    val mutedText = onSurface.copy(alpha = 0.68f)

    val radius = config.cornerRadiusDp.coerceIn(0f, 36f)
    val comp = config.componentStyle
    val cardShape: Shape = when {
        comp.cutCorners -> CutCornerShape(radius.coerceAtMost(14f).dp)
        comp.asymmetricCorners -> RoundedCornerShape(
            topStart = radius.dp,
            topEnd = (radius * 0.4f).coerceAtLeast(6f).dp,
            bottomEnd = radius.dp,
            bottomStart = (radius * 0.4f).coerceAtLeast(6f).dp
        )
        else -> RoundedCornerShape(radius.dp)
    }
    val buttonShape: Shape = when {
        comp.buttonVariant == ButtonVariant.BRUTAL_OFFSET -> CutCornerShape(2.dp)
        comp.buttonVariant == ButtonVariant.BEVEL_CHROME -> RoundedCornerShape(4.dp)
        comp.buttonVariant == ButtonVariant.PILL_SOFT -> RoundedCornerShape(50)
        comp.cutCorners -> CutCornerShape((radius * 0.7f).coerceIn(2f, 10f).dp)
        else -> RoundedCornerShape((radius * 0.85f).coerceAtLeast(4f).dp)
    }
    val pillShape: Shape = when {
        comp.cutCorners -> CutCornerShape((radius * 0.55f).coerceIn(2f, 8f).dp)
        config.family == ThemeFamily.EXPERIMENTAL -> RoundedCornerShape((radius * 0.4f).coerceAtLeast(0f).dp)
        config.family == ThemeFamily.RETRO -> RoundedCornerShape((radius * 0.7f).coerceAtLeast(4f).dp)
        else -> RoundedCornerShape(50)
    }
    val artworkShape: Shape = when (config.artworkPresentation) {
        ArtworkPresentation.CIRCLE_VINYL -> CircleShape
        ArtworkPresentation.SHARP_EDITORIAL -> if (comp.cutCorners) CutCornerShape(4.dp) else RoundedCornerShape(2.dp)
        ArtworkPresentation.TILTING_STACK -> RoundedCornerShape((radius * 0.65f).coerceAtLeast(4f).dp)
        ArtworkPresentation.ROUNDED_CARD -> RoundedCornerShape(radius.coerceAtLeast(8f).dp)
    }

    val borderWidth = if (comp.borderWidthDp >= 0f) {
        comp.borderWidthDp.dp
    } else {
        when (config.family) {
            ThemeFamily.EXPERIMENTAL -> 2.dp
            ThemeFamily.RETRO -> 1.5.dp
            ThemeFamily.MINIMAL -> 0.75.dp
            ThemeFamily.PLAYFUL -> 0.dp
        }
    }
    val borderColor = config.cardBorderHex?.let { Color(it.toInt()) } ?: when (config.family) {
        ThemeFamily.EXPERIMENTAL -> primary.copy(alpha = 0.75f)
        ThemeFamily.RETRO -> secondary.copy(alpha = 0.45f)
        ThemeFamily.MINIMAL -> onSurface.copy(alpha = 0.14f)
        ThemeFamily.PLAYFUL -> secondary.copy(alpha = 0.25f)
    }
    val elevation = when (config.skinId) {
        SkinId.PSYCHEDELIC_ARCHIVE -> 4.dp
        SkinId.GRAND_BUDAPEST -> 2.dp
        SkinId.Y2K_DIGITAL -> 2.dp
        SkinId.ANALOG_CASSETTE -> 1.dp
        SkinId.MONOCHROME_AFTERHOURS -> 0.dp
        SkinId.NEON_PUNK -> 0.dp
    }

    val density = config.densityScale.coerceIn(0.8f, 1.35f)
    val motion = config.motionConfig
    val animDur = if (motion.reducedMotion) {
        60
    } else {
        (300f / config.animationIntensity.coerceIn(0.4f, 1.8f)).toInt().coerceIn(120, 520)
    }

    val displayFontFamily = config.displayFont.toFontFamily()
    val bodyFontFamily = config.bodyFont.toFontFamily()

    val numericStyle = resolveRoleStyle(
        role = TextRole.NUMERIC,
        baseStyle = TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 18.sp
        ),
        fallbackFont = bodyFontFamily,
        typographyConfig = config.typographyConfig
    )
    val metadataStyle = resolveRoleStyle(
        role = TextRole.METADATA,
        baseStyle = TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.3.sp
        ),
        fallbackFont = bodyFontFamily,
        typographyConfig = config.typographyConfig
    )
    val songTitleStyle = resolveRoleStyle(
        role = TextRole.SONG_TITLE,
        baseStyle = TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.5.sp,
            lineHeight = 21.sp
        ),
        fallbackFont = bodyFontFamily,
        typographyConfig = config.typographyConfig
    )
    val artistStyle = resolveRoleStyle(
        role = TextRole.ARTIST_NAME,
        baseStyle = TextStyle(
            fontFamily = bodyFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.5.sp,
            lineHeight = 17.sp
        ),
        fallbackFont = bodyFontFamily,
        typographyConfig = config.typographyConfig
    )
    val sectionHeaderStyle = resolveRoleStyle(
        role = TextRole.SECTION_HEADING,
        baseStyle = TextStyle(
            fontFamily = displayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.5.sp,
            lineHeight = 24.sp
        ),
        fallbackFont = displayFontFamily,
        typographyConfig = config.typographyConfig
    )

    return PersonalThemeTokens(
        config = config,
        skinId = config.skinId,
        primary = primary,
        secondary = secondary,
        accent = accent,
        background = background,
        surface = surface,
        surfaceVariant = surfaceVariant,
        secondaryContainer = secondaryContainer,
        gradientStart = gradientStart,
        gradientEnd = gradientEnd,
        onPrimary = onPrimary,
        onBackground = onBackground,
        onSurface = onSurface,
        mutedText = mutedText,
        cardShape = cardShape,
        buttonShape = buttonShape,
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
        displayFontFamily = displayFontFamily,
        bodyFontFamily = bodyFontFamily,
        typographyConfig = config.typographyConfig,
        componentStyle = comp,
        motionConfig = motion,
        playbackControlStyle = config.playbackControlStyle,
        playlistCardStyle = config.playlistCardStyle,
        numericTextStyle = numericStyle,
        metadataTextStyle = metadataStyle,
        songTitleTextStyle = songTitleStyle,
        artistTextStyle = artistStyle,
        sectionHeaderTextStyle = sectionHeaderStyle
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
                secondaryContainer = tokens.secondaryContainer,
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
                secondaryContainer = tokens.secondaryContainer,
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
    val cut = themeConfig.componentStyle.cutCorners
    val shapes = remember(radius, cut) {
        if (cut) {
            Shapes(
                extraSmall = CutCornerShape((radius * 0.35f).coerceAtLeast(2f).dp),
                small = CutCornerShape((radius * 0.6f).coerceAtLeast(2f).dp),
                medium = CutCornerShape(radius.coerceAtMost(14f).dp),
                large = CutCornerShape((radius * 1.15f).coerceAtMost(18f).dp),
                extraLarge = CutCornerShape((radius * 1.3f).coerceAtMost(20f).dp)
            )
        } else {
            Shapes(
                extraSmall = RoundedCornerShape((radius * 0.35f).dp),
                small = RoundedCornerShape((radius * 0.6f).dp),
                medium = RoundedCornerShape(radius.dp),
                large = RoundedCornerShape((radius * 1.25f).coerceAtMost(36f).dp),
                extraLarge = RoundedCornerShape((radius * 1.5f).coerceAtMost(40f).dp)
            )
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !themeConfig.isDark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !themeConfig.isDark
        }
    }

    val typography = remember(tokens.displayFontFamily, tokens.bodyFontFamily, tokens.typographyConfig) {
        buildTypography(tokens.displayFontFamily, tokens.bodyFontFamily, tokens.typographyConfig)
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
