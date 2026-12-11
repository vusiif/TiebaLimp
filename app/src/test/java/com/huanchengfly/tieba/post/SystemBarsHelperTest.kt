package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.ui.utils.SystemBarsHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBarsHelperTest {

    @Test
    fun testRelativeLuminanceBounds() {
        assertEquals(0f, SystemBarsHelper.relativeLuminance(0xFF000000.toInt()), 0.0001f)
        assertEquals(1f, SystemBarsHelper.relativeLuminance(0xFFFFFFFF.toInt()), 0.0001f)
        // Alpha channel is ignored when evaluating RGB luminance
        assertEquals(
            SystemBarsHelper.relativeLuminance(0xFFFFFFFF.toInt()),
            SystemBarsHelper.relativeLuminance(0x00FFFFFF),
            0.0001f
        )
    }

    @Test
    fun testIsLightColorClassification() {
        assertTrue(SystemBarsHelper.isLightColor(0xFFFFFFFF.toInt())) // White
        assertTrue(SystemBarsHelper.isLightColor(0xFFF5F5F5.toInt())) // Light gray
        assertTrue(SystemBarsHelper.isLightColor(0xFFFFFF00.toInt())) // Yellow (high luminance)
        assertFalse(SystemBarsHelper.isLightColor(0xFF000000.toInt())) // Pure black OLED
        assertFalse(SystemBarsHelper.isLightColor(0xFF121212.toInt())) // Dark surface
        assertFalse(SystemBarsHelper.isLightColor(0xFF1E88E5.toInt())) // Tieba blue
    }

    @Test
    fun testResolveBarColorPreservesColorWhenSupportedOrLightIcons() {
        val white = 0xFFFFFFFF.toInt()
        val transparent = 0x00000000

        // Supported platform: keep original color unchanged
        assertEquals(
            white,
            SystemBarsHelper.resolveBarColor(white, darkIcons = true, darkIconsSupported = true)
        )
        assertEquals(
            transparent,
            SystemBarsHelper.resolveBarColor(transparent, darkIcons = true, darkIconsSupported = true)
        )

        // Light icons requested on unsupported platform: no scrim needed
        assertEquals(
            transparent,
            SystemBarsHelper.resolveBarColor(transparent, darkIcons = false, darkIconsSupported = false)
        )
    }

    @Test
    fun testResolveBarColorAppliesBlackScrimWhenDarkIconsUnsupported() {
        // Transparent + 0.3f black scrim -> alpha = round(0.3 * 255) = 77 (0x4D), RGB = 0
        val scrimmedTransparent = SystemBarsHelper.resolveBarColor(
            color = 0x00000000,
            darkIcons = true,
            darkIconsSupported = false
        )
        assertEquals(0x4D000000, scrimmedTransparent)

        // Opaque white + 0.3f black scrim -> opaque gray ~0.7 * 255 = 179 (0xB3)
        val scrimmedWhite = SystemBarsHelper.compositeBlackScrim(0xFFFFFFFF.toInt())
        val alpha = (scrimmedWhite ushr 24) and 0xFF
        val red = (scrimmedWhite shr 16) and 0xFF
        val green = (scrimmedWhite shr 8) and 0xFF
        val blue = scrimmedWhite and 0xFF
        assertEquals(255, alpha)
        assertEquals(179, red)
        assertEquals(179, green)
        assertEquals(179, blue)
    }
}
