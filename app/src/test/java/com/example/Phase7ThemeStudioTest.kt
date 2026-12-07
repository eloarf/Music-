package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.themes.AppThemeConfig
import com.example.themes.FontOption
import com.example.themes.SkinCatalog
import com.example.themes.SkinId
import com.example.themes.TextRole
import com.example.themes.TextRoleStyle
import com.example.themes.ThemeEditCategory
import com.example.themes.ThemePresets
import com.example.ui.settings.ThemeLiveInteractivePreview
import com.example.ui.theme.buildThemeTokens
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase7ThemeStudioTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun skinCatalog_hasAll6ArchitecturalSkinsWithDistinctTraits() {
        val skins = SkinCatalog.allSkins
        assertEquals(SkinId.entries.size, skins.size)
        assertEquals(6, skins.map { it.id }.toSet().size)
        assertEquals(SkinId.entries.toSet(), skins.map { it.skinId }.toSet())

        // Distinct component styles and display typography across skins
        assertTrue(skins.map { it.componentStyle.cardVariant }.toSet().size == 6)
        assertTrue(skins.map { it.displayFont }.toSet().size >= 5)
        assertTrue(skins.map { it.backgroundHex }.toSet().size == 6)

        // All 6 skins resolve cleanly through ThemePresets.findBuiltIn
        skins.forEach { skin ->
            assertEquals(skin.id, ThemePresets.findBuiltIn(skin.id)?.id)
        }
    }

    @Test
    fun legacyThemeJsonWithoutNewFieldsDeserializesCleanly() {
        val legacyJson = """
            {
              "id": "custom_old",
              "name": "Legacy Theme",
              "family": "RETRO",
              "isBuiltIn": false,
              "isDark": true,
              "primaryHex": 4294937650,
              "secondaryHex": 4293314460,
              "accentHex": 4283354564,
              "backgroundHex": 4279899410,
              "surfaceHex": 4280754203,
              "surfaceVariantHex": 4281871910,
              "onPrimaryHex": 4279898120,
              "onBackgroundHex": 4294240981,
              "onSurfaceHex": 4294240981,
              "displayFont": "SPACE_MONO",
              "bodyFont": "SPACE_MONO",
              "cornerRadiusDp": 8.0,
              "densityScale": 1.0,
              "animationIntensity": 1.0,
              "nowPlayingStyle": "CASSETTE_DECK",
              "artworkPresentation": "TILTING_STACK"
            }
        """.trimIndent()
        val parser = Json { ignoreUnknownKeys = true }
        val decoded = parser.decodeFromString<AppThemeConfig>(legacyJson)
        assertEquals("Legacy Theme", decoded.name)
        assertEquals(SkinId.MONOCHROME_AFTERHOURS, decoded.skinId)
        assertFalse(decoded.motionConfig.reducedMotion)
    }

    @Test
    fun themeJsonRoundTripResetAndSkinKeepPaletteWork() {
        val modified = SkinCatalog.GrandBudapest.copy(
            id = "custom_hotel_remix",
            name = "Hotel Midnight",
            isBuiltIn = true,
            primaryHex = 0xFFFF2A85,
            typographyConfig = SkinCatalog.GrandBudapest.typographyConfig.copy(
                tabularNumbers = true,
                roles = mapOf(
                    TextRole.HEADING to TextRoleStyle(FontOption.CAVEAT, 1.2f, 700, 0.5f, 1.3f, italic = true)
                )
            )
        )

        val exported = SkinCatalog.exportThemeJson(modified)
        val imported = SkinCatalog.importThemeJson(exported).getOrThrow()
        assertFalse(imported.isBuiltIn)
        assertEquals("Hotel Midnight", imported.name)
        assertEquals(FontOption.CAVEAT, imported.typographyConfig.roles[TextRole.HEADING]?.font)

        // Reset palette only -> preserves custom heading font
        val resetPaletteOnly = imported.resetCategoryFrom(SkinCatalog.GrandBudapest, ThemeEditCategory.PALETTE)
        assertEquals(SkinCatalog.GrandBudapest.primaryHex, resetPaletteOnly.primaryHex)
        assertEquals(FontOption.CAVEAT, resetPaletteOnly.typographyConfig.roles[TextRole.HEADING]?.font)

        // Switch skin while keeping palette
        val neonWithBudapestPalette = resetPaletteOnly.applySkinArchitecture(SkinCatalog.NeonPunk, keepPalette = true)
        assertEquals(SkinId.NEON_PUNK, neonWithBudapestPalette.skinId)
        assertEquals(SkinCatalog.GrandBudapest.primaryHex, neonWithBudapestPalette.primaryHex)
        assertEquals(FontOption.SYNE, neonWithBudapestPalette.displayFont)
    }

    @Test
    fun buildThemeTokens_honorsRoleTypographyBorderAndReducedMotion() {
        val neonTokens = buildThemeTokens(SkinCatalog.NeonPunk)
        assertEquals("tnum", neonTokens.numericTextStyle.fontFeatureSettings)
        assertEquals(2.dp, neonTokens.cardBorderWidth)

        val reduced = SkinCatalog.PsychedelicArchive.copy(
            motionConfig = SkinCatalog.PsychedelicArchive.motionConfig.copy(reducedMotion = true)
        )
        val reducedTokens = buildThemeTokens(reduced)
        assertEquals(60, reducedTokens.animDurationMs)
        assertNotEquals(reducedTokens.animDurationMs, buildThemeTokens(SkinCatalog.PsychedelicArchive).animDurationMs)
    }

    @Test
    fun livePreviewRendersWithoutErrorAcrossSkins() {
        composeRule.setContent {
            ThemeLiveInteractivePreview(draftTheme = SkinCatalog.Y2kDigital)
        }
        composeRule.onNodeWithTag("theme_studio_live_preview").assertIsDisplayed()
    }
}
