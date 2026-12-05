package com.example.themes

import kotlinx.serialization.Serializable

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
enum class FontOption(val displayName: String, val description: String) {
    FREDOKA("Fredoka", "Rounded & bubbly display"),
    PLUS_JAKARTA("Plus Jakarta Sans", "Warm geometric sans"),
    INTER("Inter", "Crisp minimal clarity"),
    SPACE_MONO("Space Mono", "Vintage cassette mono"),
    SYNE("Syne", "Avant-garde brutalist"),
    JETBRAINS_MONO("JetBrains Mono", "Technical precision"),
    PLAYFAIR("Playfair Display", "Editorial serif")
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
    val playlistCardStyle: PlaylistCardStyle = PlaylistCardStyle.STANDARD_CARD
)
