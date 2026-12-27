package com.huanchengfly.tieba.post

import androidx.compose.ui.graphics.Color
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedColors
import com.huanchengfly.tieba.post.ui.common.theme.compose.clearDynamicTonalPaletteCache
import com.huanchengfly.tieba.post.ui.common.theme.compose.clearThemeColorsCache
import com.huanchengfly.tieba.post.ui.common.theme.compose.getColorScheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.isDynamicTonalPaletteCached
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

class ThemeOptimizationTest {

    @Before
    fun setUp() {
        clearThemeColorsCache()
    }

    @After
    fun tearDown() {
        clearThemeColorsCache()
    }

    @Test
    fun testDynamicTonalPaletteCacheClear() {
        clearDynamicTonalPaletteCache()
        assertFalse(isDynamicTonalPaletteCached())
    }

    @Test
    fun testMaterialColorSchemeCacheMemoization() {
        val testColors = ExtendedColors(
            theme = "test_custom_theme",
            isNightMode = false,
            primary = Color(0xFF1E88E5),
            onPrimary = Color.White,
            accent = Color(0xFFFF4081),
            onAccent = Color.White,
            background = Color(0xFFF5F5F5),
            text = Color(0xFF212121),
            card = Color.White,
            chip = Color(0xFFEEEEEE),
            onChip = Color(0xFF424242),
        )

        // 1. First lookup builds the Material 3 ColorScheme
        val scheme1 = getColorScheme(darkTheme = false, extendedColors = testColors)
        assertNotNull(scheme1)
        assertEquals(testColors.accent, scheme1.primary)
        assertEquals(testColors.primary, scheme1.secondary)
        assertEquals(testColors.background, scheme1.background)
        assertEquals(testColors.card, scheme1.surface)

        // 2. Second lookup must return the EXACT cached singleton from materialColorsCache
        val scheme2 = getColorScheme(darkTheme = false, extendedColors = testColors)
        assertSame(scheme1, scheme2)

        // 3. Dark theme lookup produces a distinct cached dark ColorScheme
        val darkScheme1 = getColorScheme(darkTheme = true, extendedColors = testColors)
        assertNotNull(darkScheme1)
        assertNotEquals(scheme1, darkScheme1)
        assertNotEquals(scheme1.error, darkScheme1.error)

        val darkScheme2 = getColorScheme(darkTheme = true, extendedColors = testColors)
        assertSame(darkScheme1, darkScheme2)

        // 4. Cache clear invalidates
        clearThemeColorsCache()
        val schemeAfterClear = getColorScheme(darkTheme = false, extendedColors = testColors)
        assertNotNull(schemeAfterClear)
    }

    @Test
    fun testAppThemeDelegateClearCacheSafety() {
        // Verify cache clear execution runs safely across all internal stores
        AppThemeDelegate.clearCache()
        assertFalse(isDynamicTonalPaletteCached())
    }
}
