package com.example

import com.example.core.FormatUtils
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun formatDuration_formatsMinutesAndHoursCorrectly() {
        assertEquals("0:05", FormatUtils.formatDuration(5_000L))
        assertEquals("3:30", FormatUtils.formatDuration(210_000L))
        assertEquals("1:01:05", FormatUtils.formatDuration(3_665_000L))
    }

    @Test
    fun themePresets_coverAllFourFamilies() {
        ThemeFamily.entries.forEach { family ->
            val presets = ThemePresets.byFamily(family)
            assertTrue("Expected at least 3 presets for $family", presets.size >= 3)
        }
    }
}
