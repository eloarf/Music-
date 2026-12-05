package com.example.themes

object ThemePresets {

    // ---- THEME A: PLAYFUL (Pastel pink, lime, lavender, cream) ----
    val PlayfulBerryCream = AppThemeConfig(
        id = "playful_berry_cream",
        name = "Berry & Lime",
        family = ThemeFamily.PLAYFUL,
        isDark = false,
        primaryHex = 0xFFE94E8A,
        secondaryHex = 0xFF9CD926,
        accentHex = 0xFF8E6BFF,
        backgroundHex = 0xFFFFF8F2,
        surfaceHex = 0xFFFFFFFF,
        surfaceVariantHex = 0xFFFCE8F3,
        onPrimaryHex = 0xFFFFFFFF,
        onBackgroundHex = 0xFF28192A,
        onSurfaceHex = 0xFF28192A,
        displayFont = FontOption.FREDOKA,
        bodyFont = FontOption.PLUS_JAKARTA,
        cornerRadiusDp = 26f,
        densityScale = 1.08f,
        animationIntensity = 1.25f,
        nowPlayingStyle = NowPlayingStyle.VINYL_DISC,
        artworkPresentation = ArtworkPresentation.ROUNDED_CARD
    )

    val PlayfulMatchaCloud = AppThemeConfig(
        id = "playful_matcha_cloud",
        name = "Matcha Lavender",
        family = ThemeFamily.PLAYFUL,
        isDark = false,
        primaryHex = 0xFF6B4EFF,
        secondaryHex = 0xFFB8EA4C,
        accentHex = 0xFFFF7EB6,
        backgroundHex = 0xFFF6F8EC,
        surfaceHex = 0xFFFFFFFF,
        surfaceVariantHex = 0xFFEDE8FF,
        onPrimaryHex = 0xFFFFFFFF,
        onBackgroundHex = 0xFF1E221A,
        onSurfaceHex = 0xFF1E221A,
        displayFont = FontOption.FREDOKA,
        bodyFont = FontOption.PLUS_JAKARTA,
        cornerRadiusDp = 28f,
        densityScale = 1.1f,
        animationIntensity = 1.3f,
        nowPlayingStyle = NowPlayingStyle.MODERN_ART,
        artworkPresentation = ArtworkPresentation.CIRCLE_VINYL
    )

    val PlayfulNightPop = AppThemeConfig(
        id = "playful_night_pop",
        name = "Bubblegum Night",
        family = ThemeFamily.PLAYFUL,
        isDark = true,
        primaryHex = 0xFFFF79B0,
        secondaryHex = 0xFFC5F442,
        accentHex = 0xFFBFA6FF,
        backgroundHex = 0xFF1D1726,
        surfaceHex = 0xFF2A2136,
        surfaceVariantHex = 0xFF392B49,
        onPrimaryHex = 0xFF260918,
        onBackgroundHex = 0xFFFFF5FA,
        onSurfaceHex = 0xFFFFF5FA,
        displayFont = FontOption.FREDOKA,
        bodyFont = FontOption.PLUS_JAKARTA,
        cornerRadiusDp = 26f,
        densityScale = 1.05f,
        animationIntensity = 1.25f,
        nowPlayingStyle = NowPlayingStyle.VINYL_DISC,
        artworkPresentation = ArtworkPresentation.ROUNDED_CARD
    )

    // ---- THEME B: MINIMAL (Black, charcoal, white, muted accents) ----
    val MinimalObsidian = AppThemeConfig(
        id = "minimal_obsidian",
        name = "Obsidian Studio",
        family = ThemeFamily.MINIMAL,
        isDark = true,
        primaryHex = 0xFFF5F5F7,
        secondaryHex = 0xFFA1A1AA,
        accentHex = 0xFFD4A373,
        backgroundHex = 0xFF0A0A0C,
        surfaceHex = 0xFF141418,
        surfaceVariantHex = 0xFF202026,
        onPrimaryHex = 0xFF0A0A0C,
        onBackgroundHex = 0xFFF5F5F7,
        onSurfaceHex = 0xFFF5F5F7,
        displayFont = FontOption.INTER,
        bodyFont = FontOption.INTER,
        cornerRadiusDp = 12f,
        densityScale = 1.05f,
        animationIntensity = 0.7f,
        nowPlayingStyle = NowPlayingStyle.MODERN_ART,
        artworkPresentation = ArtworkPresentation.SHARP_EDITORIAL
    )

    val MinimalGalleryPaper = AppThemeConfig(
        id = "minimal_gallery_paper",
        name = "Gallery Paper",
        family = ThemeFamily.MINIMAL,
        isDark = false,
        primaryHex = 0xFF18181B,
        secondaryHex = 0xFF52525B,
        accentHex = 0xFF3F6212,
        backgroundHex = 0xFFFAFAFA,
        surfaceHex = 0xFFFFFFFF,
        surfaceVariantHex = 0xFFF0F0F2,
        onPrimaryHex = 0xFFFFFFFF,
        onBackgroundHex = 0xFF111113,
        onSurfaceHex = 0xFF111113,
        displayFont = FontOption.PLAYFAIR,
        bodyFont = FontOption.INTER,
        cornerRadiusDp = 10f,
        densityScale = 1.08f,
        animationIntensity = 0.65f,
        nowPlayingStyle = NowPlayingStyle.MODERN_ART,
        artworkPresentation = ArtworkPresentation.ROUNDED_CARD
    )

    val MinimalSlateMute = AppThemeConfig(
        id = "minimal_slate_mute",
        name = "Charcoal Mute",
        family = ThemeFamily.MINIMAL,
        isDark = true,
        primaryHex = 0xFFD4D4D8,
        secondaryHex = 0xFF71717A,
        accentHex = 0xFF93C5FD,
        backgroundHex = 0xFF18191C,
        surfaceHex = 0xFF222429,
        surfaceVariantHex = 0xFF2E3138,
        onPrimaryHex = 0xFF121316,
        onBackgroundHex = 0xFFECEEF2,
        onSurfaceHex = 0xFFECEEF2,
        displayFont = FontOption.INTER,
        bodyFont = FontOption.INTER,
        cornerRadiusDp = 14f,
        densityScale = 1.0f,
        animationIntensity = 0.75f,
        nowPlayingStyle = NowPlayingStyle.MODERN_ART,
        artworkPresentation = ArtworkPresentation.ROUNDED_CARD
    )

    // ---- THEME C: RETRO (Cassette & CD inspired, vintage palettes) ----
    val RetroWalkmanAmber = AppThemeConfig(
        id = "retro_walkman_amber",
        name = "Walkman 1984",
        family = ThemeFamily.RETRO,
        isDark = true,
        primaryHex = 0xFFFF8C32,
        secondaryHex = 0xFFE6C79C,
        accentHex = 0xFF4ECDC4,
        backgroundHex = 0xFF1A1512,
        surfaceHex = 0xFF27201B,
        surfaceVariantHex = 0xFF382E26,
        onPrimaryHex = 0xFF1A1008,
        onBackgroundHex = 0xFFF4EAD5,
        onSurfaceHex = 0xFFF4EAD5,
        displayFont = FontOption.SPACE_MONO,
        bodyFont = FontOption.SPACE_MONO,
        cornerRadiusDp = 8f,
        densityScale = 0.96f,
        animationIntensity = 1.0f,
        nowPlayingStyle = NowPlayingStyle.CASSETTE_DECK,
        artworkPresentation = ArtworkPresentation.TILTING_STACK
    )

    val RetroCreamDeck = AppThemeConfig(
        id = "retro_cream_deck",
        name = "Beige Hi-Fi",
        family = ThemeFamily.RETRO,
        isDark = false,
        primaryHex = 0xFFB8432F,
        secondaryHex = 0xFF4A6B5D,
        accentHex = 0xFFD99B26,
        backgroundHex = 0xFFF2EBDC,
        surfaceHex = 0xFFFAF5EA,
        surfaceVariantHex = 0xFFE5DAC4,
        onPrimaryHex = 0xFFFFFFFF,
        onBackgroundHex = 0xFF2B231D,
        onSurfaceHex = 0xFF2B231D,
        displayFont = FontOption.SPACE_MONO,
        bodyFont = FontOption.JETBRAINS_MONO,
        cornerRadiusDp = 6f,
        densityScale = 0.98f,
        animationIntensity = 0.95f,
        nowPlayingStyle = NowPlayingStyle.CASSETTE_DECK,
        artworkPresentation = ArtworkPresentation.TILTING_STACK
    )

    val RetroSilverCD = AppThemeConfig(
        id = "retro_silver_cd",
        name = "Chrome Discman",
        family = ThemeFamily.RETRO,
        isDark = true,
        primaryHex = 0xFF64DFDF,
        secondaryHex = 0xFF80FFDB,
        accentHex = 0xFFFFB703,
        backgroundHex = 0xFF121822,
        surfaceHex = 0xFF1B2432,
        surfaceVariantHex = 0xFF263245,
        onPrimaryHex = 0xFF0A141A,
        onBackgroundHex = 0xFFE2ECE9,
        onSurfaceHex = 0xFFE2ECE9,
        displayFont = FontOption.JETBRAINS_MONO,
        bodyFont = FontOption.SPACE_MONO,
        cornerRadiusDp = 10f,
        densityScale = 1.0f,
        animationIntensity = 1.0f,
        nowPlayingStyle = NowPlayingStyle.VINYL_DISC,
        artworkPresentation = ArtworkPresentation.CIRCLE_VINYL
    )

    // ---- THEME D: EXPERIMENTAL (Brutalist, editorial, asymmetric, vibrant) ----
    val ExperimentalAcidBrutalist = AppThemeConfig(
        id = "experimental_acid_brutalist",
        name = "Acid Zine",
        family = ThemeFamily.EXPERIMENTAL,
        isDark = true,
        primaryHex = 0xFFDFFF00,
        secondaryHex = 0xFFFF2A85,
        accentHex = 0xFF00F0FF,
        backgroundHex = 0xFF09090B,
        surfaceHex = 0xFF141418,
        surfaceVariantHex = 0xFF23232B,
        onPrimaryHex = 0xFF09090B,
        onBackgroundHex = 0xFFFAFAFA,
        onSurfaceHex = 0xFFFAFAFA,
        displayFont = FontOption.SYNE,
        bodyFont = FontOption.JETBRAINS_MONO,
        cornerRadiusDp = 2f,
        densityScale = 0.94f,
        animationIntensity = 1.4f,
        nowPlayingStyle = NowPlayingStyle.BRUTALIST_POSTER,
        artworkPresentation = ArtworkPresentation.SHARP_EDITORIAL
    )

    val ExperimentalBauhausPrint = AppThemeConfig(
        id = "experimental_bauhaus_print",
        name = "Bauhaus Print",
        family = ThemeFamily.EXPERIMENTAL,
        isDark = false,
        primaryHex = 0xFFE63946,
        secondaryHex = 0xFF1D3557,
        accentHex = 0xFFFFB703,
        backgroundHex = 0xFFF4F1EA,
        surfaceHex = 0xFFFFFFFF,
        surfaceVariantHex = 0xFFE7E2D8,
        onPrimaryHex = 0xFFFFFFFF,
        onBackgroundHex = 0xFF111111,
        onSurfaceHex = 0xFF111111,
        displayFont = FontOption.SYNE,
        bodyFont = FontOption.PLUS_JAKARTA,
        cornerRadiusDp = 0f,
        densityScale = 1.0f,
        animationIntensity = 1.35f,
        nowPlayingStyle = NowPlayingStyle.BRUTALIST_POSTER,
        artworkPresentation = ArtworkPresentation.SHARP_EDITORIAL
    )

    val ExperimentalUltraviolet = AppThemeConfig(
        id = "experimental_ultraviolet",
        name = "Ultraviolet Lab",
        family = ThemeFamily.EXPERIMENTAL,
        isDark = true,
        primaryHex = 0xFF7B2CBF,
        secondaryHex = 0xFF00F5D4,
        accentHex = 0xFFFEE440,
        backgroundHex = 0xFF0E071B,
        surfaceHex = 0xFF190E2E,
        surfaceVariantHex = 0xFF271745,
        onPrimaryHex = 0xFFFFFFFF,
        onBackgroundHex = 0xFFF8F7FF,
        onSurfaceHex = 0xFFF8F7FF,
        displayFont = FontOption.SYNE,
        bodyFont = FontOption.SPACE_MONO,
        cornerRadiusDp = 4f,
        densityScale = 0.96f,
        animationIntensity = 1.45f,
        nowPlayingStyle = NowPlayingStyle.BRUTALIST_POSTER,
        artworkPresentation = ArtworkPresentation.TILTING_STACK
    )

    val allBuiltIn: List<AppThemeConfig> = listOf(
        PlayfulBerryCream,
        PlayfulMatchaCloud,
        PlayfulNightPop,
        MinimalObsidian,
        MinimalGalleryPaper,
        MinimalSlateMute,
        RetroWalkmanAmber,
        RetroCreamDeck,
        RetroSilverCD,
        ExperimentalAcidBrutalist,
        ExperimentalBauhausPrint,
        ExperimentalUltraviolet
    )

    fun byFamily(family: ThemeFamily): List<AppThemeConfig> =
        allBuiltIn.filter { it.family == family }

    fun findBuiltIn(id: String): AppThemeConfig? =
        allBuiltIn.firstOrNull { it.id == id }
}
