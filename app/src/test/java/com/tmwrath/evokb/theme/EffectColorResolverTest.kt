package com.tmwrath.evokb.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectColorResolverTest {

    private val custom = 0xFF3366CC.toInt()

    // ---- Default (null) path must reproduce the historical built-in literals exactly ----

    @Test
    fun nullThemeYieldsBuiltInDefaults() {
        val none: EffectColors? = null
        assertEquals(EffectColorResolver.BLOOD_BRIGHT, EffectColorResolver.bloodBright(none))
        assertEquals(EffectColorResolver.ARES_BRIGHT, EffectColorResolver.aresBright(none))
        assertEquals(EffectColorResolver.SIGNAL_LOSS_LEFT, EffectColorResolver.signalLossLeft(none))
        assertEquals(EffectColorResolver.SIGNAL_LOSS_RIGHT, EffectColorResolver.signalLossRight(none))
        assertEquals(EffectColorResolver.SIGNAL_LOSS_SLICE, EffectColorResolver.signalLossSlice(none))
    }

    @Test
    fun emptyEffectColorsYieldsBuiltInDefaults() {
        val none = EffectColors.NONE
        assertTrue(none.isEmpty)
        assertEquals(EffectColorResolver.BLOOD_BRIGHT, EffectColorResolver.bloodBright(none))
        assertEquals(EffectColorResolver.SIGNAL_LOSS_LEFT, EffectColorResolver.signalLossLeft(none))
    }

    @Test
    fun bloodStainDefaultsDependOnBackgroundBrightness() {
        assertEquals(EffectColorResolver.BLOOD_STAIN_DARK_BG, EffectColorResolver.bloodStain(EffectColors.NONE, darkBackground = true))
        assertEquals(EffectColorResolver.BLOOD_STAIN_LIGHT_BG, EffectColorResolver.bloodStain(EffectColors.NONE, darkBackground = false))
    }

    @Test
    fun livingDefaultsDependOnBackgroundBrightness() {
        assertEquals(EffectColorResolver.LIVING_DARK_BG, EffectColorResolver.living(EffectColors.NONE, darkBackground = true))
        assertEquals(EffectColorResolver.LIVING_LIGHT_BG, EffectColorResolver.living(EffectColors.NONE, darkBackground = false))
    }

    @Test
    fun encryptedDefaultsToFallbackTextColor() {
        val fallback = 0xFF222222.toInt()
        assertEquals(fallback, EffectColorResolver.encrypted(EffectColors.NONE, fallback))
    }

    // ---- Override path ----

    @Test
    fun customBloodOverridesBrightAndDerivesStain() {
        val ec = EffectColors(blood = custom)
        assertEquals(custom, EffectColorResolver.bloodBright(ec))
        // Custom stain is a darkened form of the chosen color, independent of background now.
        val stain = EffectColorResolver.bloodStain(ec, darkBackground = true)
        assertNotEquals(EffectColorResolver.BLOOD_STAIN_DARK_BG, stain)
        assertTrue("stain must be darker than the bright color", luminance(stain) < luminance(custom))
        assertEquals(0xFF, (stain ushr 24) and 0xFF) // alpha preserved
    }

    @Test
    fun customSignalLossLeftRightAreIndependent() {
        val left = 0xFF11FF22.toInt()
        val right = 0xFFEE0044.toInt()
        val ec = EffectColors(signalLossLeft = left, signalLossRight = right)
        assertEquals(left, EffectColorResolver.signalLossLeft(ec))
        assertEquals(right, EffectColorResolver.signalLossRight(ec))
        // Slice still falls back independently.
        assertEquals(EffectColorResolver.SIGNAL_LOSS_SLICE, EffectColorResolver.signalLossSlice(ec))
    }

    @Test
    fun customEncryptedOverridesFallback() {
        val ec = EffectColors(encrypted = custom)
        assertEquals(custom, EffectColorResolver.encrypted(ec, 0xFF000000.toInt()))
    }

    // ---- RGB Lyfe two-anchor cross-fade ----

    @Test
    fun rgbCustomActiveOnlyWhenBothAnchorsSet() {
        assertFalse(EffectColorResolver.rgbCustomActive(EffectColors.NONE))
        assertFalse(EffectColorResolver.rgbCustomActive(EffectColors(rgbColorA = custom)))
        assertFalse(EffectColorResolver.rgbCustomActive(EffectColors(rgbColorB = custom)))
        assertTrue(EffectColorResolver.rgbCustomActive(EffectColors(rgbColorA = custom, rgbColorB = 0xFF000000.toInt())))
    }

    @Test
    fun rgbCrossFadeHitsAnchorsAtTriangleExtremes() {
        val a = 0xFF000000.toInt()
        val b = 0xFFFFFFFF.toInt()
        val ec = EffectColors(rgbColorA = a, rgbColorB = b)
        // phase 0 -> triangle 0 -> color A
        assertEquals(a, EffectColorResolver.rgbCustomColor(ec, 0f))
        // phase 0.5 -> triangle 1 -> color B
        assertEquals(b, EffectColorResolver.rgbCustomColor(ec, 0.5f))
        // phase 1 wraps back to A
        assertEquals(a, EffectColorResolver.rgbCustomColor(ec, 1f))
    }

    // ---- Pure math ----

    @Test
    fun triangleWaveShape() {
        assertEquals(0f, EffectColorResolver.triangleWave(0f), 1e-6f)
        assertEquals(1f, EffectColorResolver.triangleWave(0.5f), 1e-6f)
        assertEquals(0f, EffectColorResolver.triangleWave(1f), 1e-6f)
        assertEquals(0.5f, EffectColorResolver.triangleWave(0.25f), 1e-6f)
    }

    @Test
    fun lerpArgbMidpoint() {
        val mid = EffectColorResolver.lerpArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f)
        assertEquals(127, (mid ushr 16) and 0xFF)
        assertEquals(0xFF, (mid ushr 24) and 0xFF)
    }

    @Test
    fun darkenPreservesAlphaAndLowersLuminance() {
        val d = EffectColorResolver.darken(0xFFFF1010.toInt(), 0.5f)
        assertEquals(0xFF, (d ushr 24) and 0xFF)
        assertEquals(127, (d ushr 16) and 0xFF)
    }

    private fun luminance(color: Int): Double {
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        return 0.299 * r + 0.587 * g + 0.114 * b
    }
}
