package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.themes.FontOption
import com.example.themes.TextRole
import com.example.themes.TypographyConfig

object AppFontFamilies {
    val Fredoka = FontFamily(Font(R.font.fredoka, FontWeight.Normal))
    val PlusJakarta = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
    val Inter = FontFamily(Font(R.font.inter, FontWeight.Normal))
    val SpaceMono = FontFamily(Font(R.font.space_mono, FontWeight.Normal))
    val Syne = FontFamily(Font(R.font.syne, FontWeight.Normal))
    val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
    val Playfair = FontFamily(Font(R.font.playfair_display, FontWeight.Normal))
    val Caveat = FontFamily(Font(R.font.caveat, FontWeight.Normal))
    val Pacifico = FontFamily(Font(R.font.pacifico, FontWeight.Normal))
    val PressStart2p = FontFamily(Font(R.font.press_start_2p, FontWeight.Normal))
    val DmSerif = FontFamily(Font(R.font.dm_serif_display, FontWeight.Normal))
}

fun FontOption.toFontFamily(): FontFamily = when (this) {
    FontOption.FREDOKA -> AppFontFamilies.Fredoka
    FontOption.PLUS_JAKARTA -> AppFontFamilies.PlusJakarta
    FontOption.INTER -> AppFontFamilies.Inter
    FontOption.SPACE_MONO -> AppFontFamilies.SpaceMono
    FontOption.SYNE -> AppFontFamilies.Syne
    FontOption.JETBRAINS_MONO -> AppFontFamilies.JetBrainsMono
    FontOption.PLAYFAIR -> AppFontFamilies.Playfair
    FontOption.CAVEAT -> AppFontFamilies.Caveat
    FontOption.PACIFICO -> AppFontFamilies.Pacifico
    FontOption.PRESS_START_2P -> AppFontFamilies.PressStart2p
    FontOption.DM_SERIF -> AppFontFamilies.DmSerif
}

fun resolveRoleStyle(
    role: TextRole,
    baseStyle: TextStyle,
    fallbackFont: FontFamily,
    typographyConfig: TypographyConfig
): TextStyle {
    val roleSpec = typographyConfig.roles[role]
    val fontFamily = roleSpec?.font?.toFontFamily() ?: fallbackFont
    val scale = (roleSpec?.sizeScale ?: 1f).coerceIn(0.65f, 1.5f)
    val scaledSize = (baseStyle.fontSize.value * scale).sp
    val lineMult = (roleSpec?.lineHeightMultiplier ?: 1.25f).coerceIn(1.0f, 1.8f)
    val lineHeight = (scaledSize.value * lineMult).sp
    val weight = when ((roleSpec?.weightValue ?: (baseStyle.fontWeight?.weight ?: 500)).coerceIn(300, 900)) {
        in 0..349 -> FontWeight.Light
        in 350..449 -> FontWeight.Normal
        in 450..549 -> FontWeight.Medium
        in 550..649 -> FontWeight.SemiBold
        in 650..749 -> FontWeight.Bold
        else -> FontWeight.ExtraBold
    }
    val letterSpacing = roleSpec?.letterSpacingSp?.sp ?: baseStyle.letterSpacing
    val fontFeature = if (role == TextRole.NUMERIC && typographyConfig.tabularNumbers) "tnum" else null
    val fontStyle = if (roleSpec?.italic == true) FontStyle.Italic else FontStyle.Normal

    return baseStyle.copy(
        fontFamily = fontFamily,
        fontSize = scaledSize,
        lineHeight = lineHeight,
        fontWeight = weight,
        letterSpacing = letterSpacing,
        fontStyle = fontStyle,
        fontFeatureSettings = fontFeature
    )
}

fun buildTypography(
    display: FontFamily,
    body: FontFamily,
    typographyConfig: TypographyConfig = TypographyConfig()
): Typography {
    val heading = resolveRoleStyle(
        role = TextRole.HEADING,
        baseStyle = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.25).sp
        ),
        fallbackFont = display,
        typographyConfig = typographyConfig
    )
    val sectionHeading = resolveRoleStyle(
        role = TextRole.SECTION_HEADING,
        baseStyle = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 25.sp
        ),
        fallbackFont = display,
        typographyConfig = typographyConfig
    )
    val songTitle = resolveRoleStyle(
        role = TextRole.SONG_TITLE,
        baseStyle = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp
        ),
        fallbackFont = body,
        typographyConfig = typographyConfig
    )
    val artistName = resolveRoleStyle(
        role = TextRole.ARTIST_NAME,
        baseStyle = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            lineHeight = 19.sp
        ),
        fallbackFont = body,
        typographyConfig = typographyConfig
    )
    val bodyStyle = resolveRoleStyle(
        role = TextRole.BODY,
        baseStyle = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp
        ),
        fallbackFont = body,
        typographyConfig = typographyConfig
    )
    val metadata = resolveRoleStyle(
        role = TextRole.METADATA,
        baseStyle = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.3.sp
        ),
        fallbackFont = body,
        typographyConfig = typographyConfig
    )
    val controls = resolveRoleStyle(
        role = TextRole.CONTROLS_LABELS,
        baseStyle = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.2.sp
        ),
        fallbackFont = body,
        typographyConfig = typographyConfig
    )

    return Typography(
        displayLarge = heading.copy(
            fontSize = (heading.fontSize.value * 1.32f).sp,
            lineHeight = (heading.lineHeight.value * 1.28f).sp
        ),
        headlineLarge = heading,
        headlineMedium = sectionHeading.copy(
            fontSize = (sectionHeading.fontSize.value * 1.15f).sp,
            lineHeight = (sectionHeading.lineHeight.value * 1.15f).sp
        ),
        titleLarge = sectionHeading,
        titleMedium = songTitle,
        titleSmall = songTitle.copy(
            fontSize = (songTitle.fontSize.value * 0.88f).sp,
            lineHeight = (songTitle.lineHeight.value * 0.9f).sp
        ),
        bodyLarge = bodyStyle,
        bodyMedium = artistName,
        bodySmall = artistName.copy(
            fontSize = (artistName.fontSize.value * 0.9f).sp,
            lineHeight = (artistName.lineHeight.value * 0.86f).sp
        ),
        labelLarge = controls,
        labelMedium = metadata,
        labelSmall = metadata.copy(
            fontSize = (metadata.fontSize.value * 0.91f).sp,
            lineHeight = (metadata.lineHeight.value * 0.92f).sp
        )
    )
}
