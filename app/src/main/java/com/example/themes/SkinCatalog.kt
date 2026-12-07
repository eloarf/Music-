package com.example.themes

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object SkinCatalog {

    val NeonPunk = AppThemeConfig(
        id = "skin_neon_punk",
        name = "Neon Punk",
        family = ThemeFamily.EXPERIMENTAL,
        isDark = true,
        primaryHex = 0xFFFF2A85, // Hot electric magenta
        secondaryHex = 0xFFDFFF00, // Acid volt
        accentHex = 0xFF00F0FF, // Electric cyan
        backgroundHex = 0xFF09080D,
        surfaceHex = 0xFF14121D,
        surfaceVariantHex = 0xFF211C30,
        onPrimaryHex = 0xFF09080D,
        onBackgroundHex = 0xFFFBFBFF,
        onSurfaceHex = 0xFFFBFBFF,
        secondaryContainerHex = 0xFF282038,
        cardBorderHex = 0xFFFF2A85,
        gradientStartHex = 0xFFFF2A85,
        gradientEndHex = 0xFF00F0FF,
        displayFont = FontOption.SYNE,
        bodyFont = FontOption.JETBRAINS_MONO,
        cornerRadiusDp = 4f,
        densityScale = 0.96f,
        animationIntensity = 1.35f,
        nowPlayingStyle = NowPlayingStyle.BRUTALIST_POSTER,
        artworkPresentation = ArtworkPresentation.SHARP_EDITORIAL,
        presetOriginId = "skin_neon_punk",
        playbackControlStyle = PlaybackControlStyle.BOLD_NEOBRUTAL,
        playlistCardStyle = PlaylistCardStyle.BOLD_POSTER,
        skinId = SkinId.NEON_PUNK,
        typographyConfig = TypographyConfig(
            tabularNumbers = true,
            uppercaseLabels = true,
            roles = mapOf(
                TextRole.HEADING to TextRoleStyle(FontOption.SYNE, 1.08f, 800, -0.5f, 1.12f),
                TextRole.SECTION_HEADING to TextRoleStyle(FontOption.SYNE, 1.02f, 700, 0.8f, 1.15f),
                TextRole.SONG_TITLE to TextRoleStyle(FontOption.SYNE, 1.0f, 700, 0f, 1.18f),
                TextRole.NUMERIC to TextRoleStyle(FontOption.JETBRAINS_MONO, 1.0f, 700, 0.5f, 1.1f),
                TextRole.METADATA to TextRoleStyle(FontOption.JETBRAINS_MONO, 0.95f, 600, 0.4f, 1.2f)
            )
        ),
        componentStyle = ComponentStyleConfig(
            cardVariant = CardVariant.BRUTAL_BORDER,
            buttonVariant = ButtonVariant.BRUTAL_OFFSET,
            sliderStyle = SliderStyle.BRUTAL_TRACK,
            switchStyle = SwitchStyle.MECHANICAL_SWITCH,
            navBarStyle = NavBarStyle.BRUTAL_STRIP,
            miniPlayerStyle = MiniPlayerStyle.BRUTAL_BAR,
            searchFieldStyle = SearchFieldStyle.BOXED_OUTLINE,
            borderWidthDp = 2f,
            cutCorners = true,
            asymmetricCorners = false
        ),
        motionConfig = MotionConfig(
            reducedMotion = false,
            vinylSpinEnabled = true,
            cassetteReelSpinEnabled = true,
            glowPulseEnabled = true,
            pressedBounceEnabled = true
        )
    )

    val AnalogCassette = AppThemeConfig(
        id = "skin_analog_cassette",
        name = "Analog Cassette Deck",
        family = ThemeFamily.RETRO,
        isDark = true,
        primaryHex = 0xFFFF8C32, // Amber VU glow
        secondaryHex = 0xFF4ECDC4, // Tape chrome teal
        accentHex = 0xFFFFCA3A, // Warm LED yellow
        backgroundHex = 0xFF171310, // Brushed anodized charcoal
        surfaceHex = 0xFF231D18, // Matte aluminum deck
        surfaceVariantHex = 0xFF312821, // Recessed tape well
        onPrimaryHex = 0xFF190E05,
        onBackgroundHex = 0xFFF4EAD5,
        onSurfaceHex = 0xFFF4EAD5,
        secondaryContainerHex = 0xFF392E26,
        cardBorderHex = 0xFF5C4B3D,
        gradientStartHex = 0xFF2C231D,
        gradientEndHex = 0xFF1A1511,
        displayFont = FontOption.SPACE_MONO,
        bodyFont = FontOption.JETBRAINS_MONO,
        cornerRadiusDp = 6f,
        densityScale = 0.98f,
        animationIntensity = 1.0f,
        nowPlayingStyle = NowPlayingStyle.CASSETTE_DECK,
        artworkPresentation = ArtworkPresentation.TILTING_STACK,
        presetOriginId = "skin_analog_cassette",
        playbackControlStyle = PlaybackControlStyle.RETRO_HARDWARE,
        playlistCardStyle = PlaylistCardStyle.COMPACT_ROW,
        skinId = SkinId.ANALOG_CASSETTE,
        typographyConfig = TypographyConfig(
            tabularNumbers = true,
            uppercaseLabels = true,
            roles = mapOf(
                TextRole.HEADING to TextRoleStyle(FontOption.SPACE_MONO, 1.0f, 700, 0.5f, 1.2f),
                TextRole.SECTION_HEADING to TextRoleStyle(FontOption.JETBRAINS_MONO, 0.96f, 700, 1.2f, 1.2f),
                TextRole.SONG_TITLE to TextRoleStyle(FontOption.SPACE_MONO, 0.98f, 600, 0f, 1.22f),
                TextRole.NUMERIC to TextRoleStyle(FontOption.JETBRAINS_MONO, 1.02f, 700, 0.6f, 1.1f),
                TextRole.CONTROLS_LABELS to TextRoleStyle(FontOption.SPACE_MONO, 0.94f, 700, 0.8f, 1.15f)
            )
        ),
        componentStyle = ComponentStyleConfig(
            cardVariant = CardVariant.HARDWARE_PANEL,
            buttonVariant = ButtonVariant.OUTLINED,
            sliderStyle = SliderStyle.SEGMENTED_LED,
            switchStyle = SwitchStyle.MECHANICAL_SWITCH,
            navBarStyle = NavBarStyle.HARDWARE_DECK,
            miniPlayerStyle = MiniPlayerStyle.TAPE_STRIP,
            searchFieldStyle = SearchFieldStyle.HARDWARE_RECESS,
            borderWidthDp = 1.5f,
            cutCorners = false,
            asymmetricCorners = false
        ),
        motionConfig = MotionConfig(
            reducedMotion = false,
            vinylSpinEnabled = true,
            cassetteReelSpinEnabled = true,
            glowPulseEnabled = false,
            pressedBounceEnabled = false
        )
    )

    val GrandBudapest = AppThemeConfig(
        id = "skin_grand_budapest",
        name = "Grand Budapest Concierge",
        family = ThemeFamily.MINIMAL,
        isDark = false,
        primaryHex = 0xFF8E244D, // Burgundy velvet
        secondaryHex = 0xFFC89B3C, // Brass bellboy gold
        accentHex = 0xFF3E7B6E, // Pastel lobby mint-teal
        backgroundHex = 0xFFFBF1EE, // Rose-cream plaster
        surfaceHex = 0xFFFFFBF9, // Warm ivory parchment
        surfaceVariantHex = 0xFFF4DFDC, // Powder pink trim
        onPrimaryHex = 0xFFFFFFFF,
        onBackgroundHex = 0xFF311B24,
        onSurfaceHex = 0xFF311B24,
        secondaryContainerHex = 0xFFEFE0D0,
        cardBorderHex = 0xFFC89B3C,
        gradientStartHex = 0xFFF6E2DE,
        gradientEndHex = 0xFFEDE4D8,
        displayFont = FontOption.DM_SERIF,
        bodyFont = FontOption.PLAYFAIR,
        cornerRadiusDp = 10f,
        densityScale = 1.06f,
        animationIntensity = 0.85f,
        nowPlayingStyle = NowPlayingStyle.MODERN_ART,
        artworkPresentation = ArtworkPresentation.ROUNDED_CARD,
        presetOriginId = "skin_grand_budapest",
        playbackControlStyle = PlaybackControlStyle.PILL,
        playlistCardStyle = PlaylistCardStyle.GALLERY_TILE,
        skinId = SkinId.GRAND_BUDAPEST,
        typographyConfig = TypographyConfig(
            tabularNumbers = false,
            uppercaseLabels = true,
            roles = mapOf(
                TextRole.HEADING to TextRoleStyle(FontOption.DM_SERIF, 1.06f, 700, 0.4f, 1.18f),
                TextRole.SECTION_HEADING to TextRoleStyle(FontOption.PLAYFAIR, 1.02f, 600, 1.4f, 1.25f),
                TextRole.SONG_TITLE to TextRoleStyle(FontOption.DM_SERIF, 1.0f, 600, 0.2f, 1.2f),
                TextRole.ARTIST_NAME to TextRoleStyle(FontOption.PLAYFAIR, 0.98f, 500, 0.2f, 1.25f, italic = true),
                TextRole.BODY to TextRoleStyle(FontOption.PLUS_JAKARTA, 1.0f, 400, 0.1f, 1.3f)
            )
        ),
        componentStyle = ComponentStyleConfig(
            cardVariant = CardVariant.DOUBLE_FRAME,
            buttonVariant = ButtonVariant.FILLED,
            sliderStyle = SliderStyle.CONTINUOUS,
            switchStyle = SwitchStyle.MATERIAL,
            navBarStyle = NavBarStyle.SYMMETRICAL_TABS,
            miniPlayerStyle = MiniPlayerStyle.FLOATING_CARD,
            searchFieldStyle = SearchFieldStyle.DOUBLE_RULE,
            borderWidthDp = 1.25f,
            cutCorners = false,
            asymmetricCorners = false
        ),
        motionConfig = MotionConfig(
            reducedMotion = false,
            vinylSpinEnabled = true,
            cassetteReelSpinEnabled = true,
            glowPulseEnabled = false,
            pressedBounceEnabled = true
        )
    )

    val MonochromeAfterhours = AppThemeConfig(
        id = "skin_monochrome_afterhours",
        name = "Monochrome Afterhours",
        family = ThemeFamily.MINIMAL,
        isDark = true,
        primaryHex = 0xFFF4F4F6, // Pure silver white
        secondaryHex = 0xFFA1A1AA, // Slate zinc
        accentHex = 0xFFD4A373, // Quiet champagne amber
        backgroundHex = 0xFF09090B, // Midnight gallery black
        surfaceHex = 0xFF121216, // Smoked glass
        surfaceVariantHex = 0xFF1C1C22,
        onPrimaryHex = 0xFF09090B,
        onBackgroundHex = 0xFFF4F4F6,
        onSurfaceHex = 0xFFF4F4F6,
        secondaryContainerHex = 0xFF1E1E24,
        cardBorderHex = 0xFF2D2D35,
        gradientStartHex = 0xFF16161B,
        gradientEndHex = 0xFF0B0B0E,
        displayFont = FontOption.INTER,
        bodyFont = FontOption.INTER,
        cornerRadiusDp = 12f,
        densityScale = 1.04f,
        animationIntensity = 0.72f,
        nowPlayingStyle = NowPlayingStyle.MINIMAL,
        artworkPresentation = ArtworkPresentation.SHARP_EDITORIAL,
        presetOriginId = "skin_monochrome_afterhours",
        playbackControlStyle = PlaybackControlStyle.COMPACT_MINIMAL,
        playlistCardStyle = PlaylistCardStyle.GALLERY_TILE,
        skinId = SkinId.MONOCHROME_AFTERHOURS,
        typographyConfig = TypographyConfig(
            tabularNumbers = true,
            uppercaseLabels = false,
            roles = mapOf(
                TextRole.HEADING to TextRoleStyle(FontOption.DM_SERIF, 1.04f, 600, -0.2f, 1.18f),
                TextRole.SECTION_HEADING to TextRoleStyle(FontOption.INTER, 0.98f, 600, 0.6f, 1.2f),
                TextRole.NUMERIC to TextRoleStyle(FontOption.JETBRAINS_MONO, 0.96f, 500, 0.3f, 1.15f)
            )
        ),
        componentStyle = ComponentStyleConfig(
            cardVariant = CardVariant.FLAT_HAIRLINE,
            buttonVariant = ButtonVariant.OUTLINED,
            sliderStyle = SliderStyle.CONTINUOUS,
            switchStyle = SwitchStyle.MATERIAL,
            navBarStyle = NavBarStyle.MINIMAL_LINE,
            miniPlayerStyle = MiniPlayerStyle.FLOATING_CARD,
            searchFieldStyle = SearchFieldStyle.BOXED_OUTLINE,
            borderWidthDp = 0.75f,
            cutCorners = false,
            asymmetricCorners = false
        ),
        motionConfig = MotionConfig(
            reducedMotion = false,
            vinylSpinEnabled = false,
            cassetteReelSpinEnabled = true,
            glowPulseEnabled = false,
            pressedBounceEnabled = false
        )
    )

    val Y2kDigital = AppThemeConfig(
        id = "skin_y2k_digital",
        name = "Y2K Digital Audio",
        family = ThemeFamily.RETRO,
        isDark = true,
        primaryHex = 0xFF3DF5FF, // Cyber aqua LCD
        secondaryHex = 0xFFB8C6DB, // Brushed silver chrome
        accentHex = 0xFF4D7CFE, // Cobalt blue LED
        backgroundHex = 0xFF0C1220, // Metallic sapphire void
        surfaceHex = 0xFF172238, // Glossy metallic panel
        surfaceVariantHex = 0xFF213152, // LCD blue bezel
        onPrimaryHex = 0xFF06131C,
        onBackgroundHex = 0xFFEAF6FF,
        onSurfaceHex = 0xFFEAF6FF,
        secondaryContainerHex = 0xFF263B63,
        cardBorderHex = 0xFF7AD7F0,
        gradientStartHex = 0xFF253759,
        gradientEndHex = 0xFF10192D,
        displayFont = FontOption.PRESS_START_2P,
        bodyFont = FontOption.JETBRAINS_MONO,
        cornerRadiusDp = 6f,
        densityScale = 0.98f,
        animationIntensity = 1.1f,
        nowPlayingStyle = NowPlayingStyle.ELECTRIC_PLAYGROUND,
        artworkPresentation = ArtworkPresentation.CIRCLE_VINYL,
        presetOriginId = "skin_y2k_digital",
        playbackControlStyle = PlaybackControlStyle.RETRO_HARDWARE,
        playlistCardStyle = PlaylistCardStyle.BOLD_POSTER,
        skinId = SkinId.Y2K_DIGITAL,
        typographyConfig = TypographyConfig(
            tabularNumbers = true,
            uppercaseLabels = true,
            roles = mapOf(
                TextRole.HEADING to TextRoleStyle(FontOption.PRESS_START_2P, 0.74f, 600, 0.4f, 1.35f),
                TextRole.SECTION_HEADING to TextRoleStyle(FontOption.JETBRAINS_MONO, 1.0f, 700, 1.1f, 1.2f),
                TextRole.SONG_TITLE to TextRoleStyle(FontOption.JETBRAINS_MONO, 1.0f, 700, 0f, 1.2f),
                TextRole.NUMERIC to TextRoleStyle(FontOption.PRESS_START_2P, 0.72f, 600, 0.4f, 1.2f),
                TextRole.METADATA to TextRoleStyle(FontOption.JETBRAINS_MONO, 0.92f, 500, 0.5f, 1.18f)
            )
        ),
        componentStyle = ComponentStyleConfig(
            cardVariant = CardVariant.CHROME_BEVEL,
            buttonVariant = ButtonVariant.BEVEL_CHROME,
            sliderStyle = SliderStyle.SEGMENTED_LED,
            switchStyle = SwitchStyle.PILL_GLOW,
            navBarStyle = NavBarStyle.HARDWARE_DECK,
            miniPlayerStyle = MiniPlayerStyle.CHROME_BAR,
            searchFieldStyle = SearchFieldStyle.HARDWARE_RECESS,
            borderWidthDp = 1.5f,
            cutCorners = true,
            asymmetricCorners = false
        ),
        motionConfig = MotionConfig(
            reducedMotion = false,
            vinylSpinEnabled = true,
            cassetteReelSpinEnabled = true,
            glowPulseEnabled = true,
            pressedBounceEnabled = true
        )
    )

    val PsychedelicArchive = AppThemeConfig(
        id = "skin_psychedelic_archive",
        name = "Psychedelic Archive",
        family = ThemeFamily.PLAYFUL,
        isDark = true,
        primaryHex = 0xFFFF8A3D, // Sunburst tangerine
        secondaryHex = 0xFFC77DFF, // Acid violet
        accentHex = 0xFF38E5B8, // Lava mint
        backgroundHex = 0xFF1A0D2E, // Velvet aubergine night
        surfaceHex = 0xFF281444, // Deep plum canvas
        surfaceVariantHex = 0xFF381D5E,
        onPrimaryHex = 0xFF230B00,
        onBackgroundHex = 0xFFFFF3E6,
        onSurfaceHex = 0xFFFFF3E6,
        secondaryContainerHex = 0xFF47236E,
        cardBorderHex = 0xFFC77DFF,
        gradientStartHex = 0xFF4A1B6D,
        gradientEndHex = 0xFF7B2848,
        displayFont = FontOption.PACIFICO,
        bodyFont = FontOption.PLUS_JAKARTA,
        cornerRadiusDp = 24f,
        densityScale = 1.08f,
        animationIntensity = 1.25f,
        nowPlayingStyle = NowPlayingStyle.VINYL_DISC,
        artworkPresentation = ArtworkPresentation.CIRCLE_VINYL,
        presetOriginId = "skin_psychedelic_archive",
        playbackControlStyle = PlaybackControlStyle.PILL,
        playlistCardStyle = PlaylistCardStyle.STANDARD_CARD,
        skinId = SkinId.PSYCHEDELIC_ARCHIVE,
        typographyConfig = TypographyConfig(
            tabularNumbers = false,
            uppercaseLabels = false,
            roles = mapOf(
                TextRole.HEADING to TextRoleStyle(FontOption.PACIFICO, 1.02f, 400, 0.2f, 1.28f),
                TextRole.SECTION_HEADING to TextRoleStyle(FontOption.SYNE, 1.0f, 700, 0.3f, 1.2f),
                TextRole.SONG_TITLE to TextRoleStyle(FontOption.PLUS_JAKARTA, 1.02f, 700, 0f, 1.22f),
                TextRole.ARTIST_NAME to TextRoleStyle(FontOption.CAVEAT, 1.15f, 600, 0.3f, 1.15f),
                TextRole.METADATA to TextRoleStyle(FontOption.PLUS_JAKARTA, 0.96f, 500, 0.2f, 1.2f)
            )
        ),
        componentStyle = ComponentStyleConfig(
            cardVariant = CardVariant.GRADIENT_GLOW,
            buttonVariant = ButtonVariant.PILL_SOFT,
            sliderStyle = SliderStyle.WAVE_BAR,
            switchStyle = SwitchStyle.PILL_GLOW,
            navBarStyle = NavBarStyle.FLOATING_DOCK,
            miniPlayerStyle = MiniPlayerStyle.GLOW_PILL,
            searchFieldStyle = SearchFieldStyle.PILL_SOFT,
            borderWidthDp = 1.25f,
            cutCorners = false,
            asymmetricCorners = true
        ),
        motionConfig = MotionConfig(
            reducedMotion = false,
            vinylSpinEnabled = true,
            cassetteReelSpinEnabled = true,
            glowPulseEnabled = true,
            pressedBounceEnabled = true
        )
    )

    val allSkins: List<AppThemeConfig> = listOf(
        NeonPunk,
        AnalogCassette,
        GrandBudapest,
        MonochromeAfterhours,
        Y2kDigital,
        PsychedelicArchive
    )

    fun bySkinId(skinId: SkinId): AppThemeConfig =
        allSkins.firstOrNull { it.skinId == skinId } ?: MonochromeAfterhours

    private val shareJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportThemeJson(config: AppThemeConfig): String = shareJson.encodeToString(config)

    fun importThemeJson(raw: String): Result<AppThemeConfig> = runCatching {
        val decoded = shareJson.decodeFromString<AppThemeConfig>(raw)
        require(decoded.name.isNotBlank()) { "Theme name cannot be blank" }
        decoded.copy(isBuiltIn = false)
    }
}
