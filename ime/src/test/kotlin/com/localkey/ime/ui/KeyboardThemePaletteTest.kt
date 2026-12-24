package com.localkey.ime.ui

import com.localkey.storage.ime.KeyboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardThemePaletteTest {

    @Test
    fun liquidGlassThemeIsTranslucentAndFlaggedAsGlass() {
        val glass = KeyboardThemePalette.forTheme(KeyboardTheme.LIQUID_GLASS)
        assertTrue(glass.isGlassTheme)
        assertTrue(glass.drawKeyBoxes)
        assertTrue(((glass.background ushr 24) and 0xFF) < 200)
        assertTrue(((glass.keyBg ushr 24) and 0xFF) < 100)

        val obsidian = KeyboardThemePalette.forTheme(KeyboardTheme.MATERIAL_OBSIDIAN)
        assertFalse(obsidian.isGlassTheme)
        assertEquals(255, (obsidian.background ushr 24) and 0xFF)
    }

    @Test
    fun parsesLiquidGlassThemeFromStoredId() {
        assertEquals(KeyboardTheme.LIQUID_GLASS, KeyboardTheme.fromId("liquid_glass"))
    }
}
