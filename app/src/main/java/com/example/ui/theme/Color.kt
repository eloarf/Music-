package com.example.ui.theme

import androidx.compose.ui.graphics.Color

object ThemeColorSwatches {
    val primaries: List<Long> = listOf(
        0xFFE94E8A, // Berry Pink
        0xFF6B4EFF, // Electric Lavender
        0xFF9CD926, // Playful Lime
        0xFFF5F5F7, // Pure Chalk
        0xFF18181B, // Obsidian Ink
        0xFFFF8C32, // Walkman Amber
        0xFFB8432F, // Retro Brick
        0xFF64DFDF, // Chrome Cyan
        0xFFDFFF00, // Acid Volt
        0xFFE63946, // Bauhaus Crimson
        0xFF7B2CBF, // Ultraviolet
        0xFF3A86FF  // Cobalt Pulse
    )

    val backgrounds: List<Long> = listOf(
        0xFF0A0A0C, // Deep Obsidian
        0xFF18191C, // Charcoal
        0xFF1A1512, // Vintage Walnut
        0xFF121822, // Midnight Chrome
        0xFF1D1726, // Plum Night
        0xFF0E071B, // Dark Lab
        0xFFFFF8F2, // Warm Cream
        0xFFF6F8EC, // Matcha Paper
        0xFFFAFAFA, // Gallery White
        0xFFF2EBDC, // Retro Beige
        0xFFF4F1EA  // Editorial Off-White
    )

    val surfaces: List<Long> = listOf(
        0xFF141418,
        0xFF222429,
        0xFF27201B,
        0xFF1B2432,
        0xFF2A2136,
        0xFF190E2E,
        0xFFFFFFFF,
        0xFFFAF5EA,
        0xFFFCE8F3,
        0xFFEDE8FF
    )

    fun colorFromLong(hex: Long): Color = Color(hex.toInt())

    fun contrastTextFor(bgHex: Long): Long {
        val c = Color(bgHex.toInt())
        val luminance = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
        return if (luminance > 0.56f) 0xFF141418L else 0xFFF8F8FAL
    }
}
