package com.example.themes

import kotlinx.serialization.Serializable

@Serializable
enum class SkinId(
    val displayName: String,
    val subtitle: String,
    val badge: String
) {
    NEON_PUNK(
        displayName = "Neon Punk",
        subtitle = "Sharp street-poster energy, thick neon frames & high-voltage display",
        badge = "ZINE / CYBER"
    ),
    ANALOG_CASSETTE(
        displayName = "Analog Cassette Deck",
        subtitle = "Mechanical hi-fi hardware panel, LED meters & tape deck precision",
        badge = "HI-FI / 1984"
    ),
    GRAND_BUDAPEST(
        displayName = "Grand Budapest Concierge",
        subtitle = "Symmetrical pastel velvet, double brass borders & boutique serif elegance",
        badge = "HOTEL / DECO"
    ),
    MONOCHROME_AFTERHOURS(
        displayName = "Monochrome Afterhours",
        subtitle = "Architectural obsidian contrast, razor-thin rules & gallery calm",
        badge = "NOCTURNAL"
    ),
    Y2K_DIGITAL(
        displayName = "Y2K Digital Audio",
        subtitle = "2000s chrome cyber-deck, LCD pixel readouts & glossy bevel trims",
        badge = "LCD / 2001"
    ),
    PSYCHEDELIC_ARCHIVE(
        displayName = "Psychedelic Archive",
        subtitle = "70s concert poster organic curves, groovy lettering & warm glow washes",
        badge = "GROOVE / 1972"
    )
}

@Serializable
enum class ThemeFamily(
    val displayName: String,
    val tagline: String
) {
    PLAYFUL("Playful", "Bubblegum pastels, rounded cards, friendly bounce"),
    MINIMAL("Minimal", "Pure contrast, gallery spacing, crisp artwork"),
    RETRO("Retro", "Cassette decks, warm analog tones, mono type"),
    EXPERIMENTAL("Experimental", "Brutalist asymmetry, bold display, high-voltage color")
}

@Serializable
enum class NowPlayingStyle(val label: String) {
    MODERN_ART("Modern Art Card"),
    CASSETTE_DECK("Cassette Deck"),
    VINYL_DISC("Spinning Vinyl"),
    BRUTALIST_POSTER("Brutalist Poster"),
    ELECTRIC_PLAYGROUND("Electric Playground"),
    MINIMAL("Minimal Clean"),
    IMMERSIVE_ARTWORK("Immersive Artwork")
}

@Serializable
enum class ArtworkPresentation(val label: String) {
    ROUNDED_CARD("Rounded Card"),
    CIRCLE_VINYL("Circular Disc"),
    SHARP_EDITORIAL("Sharp Editorial"),
    TILTING_STACK("Layered Frame")
}

@Serializable
enum class PlaybackControlStyle(val label: String) {
    PILL("Soft Pill"),
    COMPACT_MINIMAL("Clean Minimal"),
    BOLD_NEOBRUTAL("Bold Frame"),
    RETRO_HARDWARE("Retro Deck")
}

@Serializable
enum class PlaylistCardStyle(val label: String) {
    STANDARD_CARD("Standard Card"),
    BOLD_POSTER("Bold Poster"),
    COMPACT_ROW("Compact Strip"),
    GALLERY_TILE("Gallery Frame")
}

@Serializable
enum class CardVariant(val label: String) {
    SOFT_ELEVATED("Soft Elevated"),
    FLAT_HAIRLINE("Flat Hairline"),
    BRUTAL_BORDER("Brutal Poster"),
    DOUBLE_FRAME("Double Frame"),
    CHROME_BEVEL("Chrome Bevel"),
    HARDWARE_PANEL("Hardware Panel"),
    GRADIENT_GLOW("Gradient Glow")
}

@Serializable
enum class ButtonVariant(val label: String) {
    FILLED("Filled"),
    OUTLINED("Outlined"),
    BRUTAL_OFFSET("Brutal Stamp"),
    BEVEL_CHROME("Bevel Chrome"),
    PILL_SOFT("Soft Pill")
}

@Serializable
enum class SliderStyle(val label: String) {
    CONTINUOUS("Smooth"),
    SEGMENTED_LED("LED Meter"),
    WAVE_BAR("Organic Bar"),
    BRUTAL_TRACK("Block Track")
}

@Serializable
enum class SwitchStyle(val label: String) {
    MATERIAL("Standard Toggle"),
    MECHANICAL_SWITCH("Mechanical Switch"),
    PILL_GLOW("Glow Pill")
}

@Serializable
enum class NavBarStyle(val label: String) {
    FLOATING_DOCK("Floating Dock"),
    HARDWARE_DECK("Hardware Strip"),
    MINIMAL_LINE("Minimal Hairline"),
    BRUTAL_STRIP("Poster Strip"),
    SYMMETRICAL_TABS("Concierge Tabs")
}

@Serializable
enum class MiniPlayerStyle(val label: String) {
    FLOATING_CARD("Floating Card"),
    TAPE_STRIP("Tape Deck Strip"),
    CHROME_BAR("Chrome LCD Bar"),
    BRUTAL_BAR("Poster Bar"),
    GLOW_PILL("Glow Pill")
}

@Serializable
enum class SearchFieldStyle(val label: String) {
    PILL_SOFT("Soft Pill"),
    BOXED_OUTLINE("Boxed Outline"),
    HARDWARE_RECESS("Hardware Slot"),
    DOUBLE_RULE("Double Rule")
}

@Serializable
enum class FontOption(val displayName: String, val description: String) {
    FREDOKA("Fredoka", "Rounded & bubbly display"),
    PLUS_JAKARTA("Plus Jakarta Sans", "Warm geometric sans"),
    INTER("Inter", "Crisp minimal clarity"),
    SPACE_MONO("Space Mono", "Vintage cassette mono"),
    SYNE("Syne", "Avant-garde brutalist"),
    JETBRAINS_MONO("JetBrains Mono", "Technical precision"),
    PLAYFAIR("Playfair Display", "Editorial serif"),
    CAVEAT("Caveat", "Handwritten marker script"),
    PACIFICO("Pacifico", "70s groovy brush script"),
    PRESS_START_2P("Press Start 2P", "Retro Y2K pixel LCD"),
    DM_SERIF("DM Serif Display", "Concierge marquee serif")
}

@Serializable
enum class TextRole(val label: String) {
    HEADING("Main Headings"),
    SECTION_HEADING("Section Headers"),
    SONG_TITLE("Song Titles"),
    ARTIST_NAME("Artist Names"),
    BODY("Body Copy"),
    METADATA("Metadata & Badges"),
    NUMERIC("Timers & Counters"),
    CONTROLS_LABELS("Buttons & Nav")
}

@Serializable
data class TextRoleStyle(
    val font: FontOption? = null,
    val sizeScale: Float = 1.0f,
    val weightValue: Int = 500,
    val letterSpacingSp: Float = 0f,
    val lineHeightMultiplier: Float = 1.25f,
    val italic: Boolean = false
)

@Serializable
data class TypographyConfig(
    val roles: Map<TextRole, TextRoleStyle> = emptyMap(),
    val tabularNumbers: Boolean = false,
    val uppercaseLabels: Boolean = false
)

@Serializable
data class ComponentStyleConfig(
    val cardVariant: CardVariant = CardVariant.FLAT_HAIRLINE,
    val buttonVariant: ButtonVariant = ButtonVariant.FILLED,
    val sliderStyle: SliderStyle = SliderStyle.CONTINUOUS,
    val switchStyle: SwitchStyle = SwitchStyle.MATERIAL,
    val navBarStyle: NavBarStyle = NavBarStyle.MINIMAL_LINE,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.FLOATING_CARD,
    val searchFieldStyle: SearchFieldStyle = SearchFieldStyle.BOXED_OUTLINE,
    val borderWidthDp: Float = 1f,
    val cutCorners: Boolean = false,
    val asymmetricCorners: Boolean = false
)

@Serializable
data class MotionConfig(
    val reducedMotion: Boolean = false,
    val vinylSpinEnabled: Boolean = true,
    val cassetteReelSpinEnabled: Boolean = true,
    val glowPulseEnabled: Boolean = false,
    val pressedBounceEnabled: Boolean = true
)

enum class ThemeEditCategory {
    PALETTE,
    TYPOGRAPHY,
    COMPONENTS,
    MOTION,
    ALL
}

@Serializable
data class AppThemeConfig(
    val id: String,
    val name: String,
    val family: ThemeFamily,
    val isBuiltIn: Boolean = true,
    val isDark: Boolean,
    val primaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val surfaceVariantHex: Long,
    val onPrimaryHex: Long,
    val onBackgroundHex: Long,
    val onSurfaceHex: Long,
    val displayFont: FontOption,
    val bodyFont: FontOption,
    val cornerRadiusDp: Float,
    val densityScale: Float,
    val animationIntensity: Float,
    val nowPlayingStyle: NowPlayingStyle,
    val artworkPresentation: ArtworkPresentation,
    val presetOriginId: String? = null,
    val playbackControlStyle: PlaybackControlStyle = PlaybackControlStyle.PILL,
    val playlistCardStyle: PlaylistCardStyle = PlaylistCardStyle.STANDARD_CARD,
    val skinId: SkinId = SkinId.MONOCHROME_AFTERHOURS,
    val secondaryContainerHex: Long? = null,
    val cardBorderHex: Long? = null,
    val gradientStartHex: Long? = null,
    val gradientEndHex: Long? = null,
    val typographyConfig: TypographyConfig = TypographyConfig(),
    val componentStyle: ComponentStyleConfig = ComponentStyleConfig(),
    val motionConfig: MotionConfig = MotionConfig()
) {
    fun resetCategoryFrom(base: AppThemeConfig, category: ThemeEditCategory): AppThemeConfig = when (category) {
        ThemeEditCategory.PALETTE -> copy(
            isDark = base.isDark,
            primaryHex = base.primaryHex,
            secondaryHex = base.secondaryHex,
            accentHex = base.accentHex,
            backgroundHex = base.backgroundHex,
            surfaceHex = base.surfaceHex,
            surfaceVariantHex = base.surfaceVariantHex,
            onPrimaryHex = base.onPrimaryHex,
            onBackgroundHex = base.onBackgroundHex,
            onSurfaceHex = base.onSurfaceHex,
            secondaryContainerHex = base.secondaryContainerHex,
            cardBorderHex = base.cardBorderHex,
            gradientStartHex = base.gradientStartHex,
            gradientEndHex = base.gradientEndHex
        )
        ThemeEditCategory.TYPOGRAPHY -> copy(
            displayFont = base.displayFont,
            bodyFont = base.bodyFont,
            typographyConfig = base.typographyConfig
        )
        ThemeEditCategory.COMPONENTS -> copy(
            cornerRadiusDp = base.cornerRadiusDp,
            densityScale = base.densityScale,
            nowPlayingStyle = base.nowPlayingStyle,
            artworkPresentation = base.artworkPresentation,
            playbackControlStyle = base.playbackControlStyle,
            playlistCardStyle = base.playlistCardStyle,
            componentStyle = base.componentStyle
        )
        ThemeEditCategory.MOTION -> copy(
            animationIntensity = base.animationIntensity,
            motionConfig = base.motionConfig
        )
        ThemeEditCategory.ALL -> base.copy(
            id = id,
            name = name,
            isBuiltIn = isBuiltIn,
            presetOriginId = base.id
        )
    }

    fun applySkinArchitecture(skinPreset: AppThemeConfig, keepPalette: Boolean): AppThemeConfig {
        val next = copy(
            skinId = skinPreset.skinId,
            family = skinPreset.family,
            displayFont = skinPreset.displayFont,
            bodyFont = skinPreset.bodyFont,
            cornerRadiusDp = skinPreset.cornerRadiusDp,
            densityScale = skinPreset.densityScale,
            animationIntensity = skinPreset.animationIntensity,
            nowPlayingStyle = skinPreset.nowPlayingStyle,
            artworkPresentation = skinPreset.artworkPresentation,
            playbackControlStyle = skinPreset.playbackControlStyle,
            playlistCardStyle = skinPreset.playlistCardStyle,
            typographyConfig = skinPreset.typographyConfig,
            componentStyle = skinPreset.componentStyle,
            motionConfig = skinPreset.motionConfig,
            presetOriginId = skinPreset.id
        )
        return if (keepPalette) next else next.resetCategoryFrom(skinPreset, ThemeEditCategory.PALETTE)
    }
}
