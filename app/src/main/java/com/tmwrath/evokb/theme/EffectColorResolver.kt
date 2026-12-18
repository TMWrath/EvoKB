package com.tmwrath.evokb.theme

/**
 * Pure resolution of the effective color for each animated key effect.
 *
 * Given a theme's [EffectColors] (possibly [EffectColors.NONE]) it returns a concrete packed-ARGB
 * color for each effect slot, falling back to the exact built-in constant when the slot is null.
 * Because the null path returns the historical literals unchanged, an un-customized theme renders
 * identically to before this feature existed.
 *
 * No Android dependency: colors are manipulated as packed ARGB ints so this is unit-testable on the
 * plain JVM. [KeyboardView] calls these helpers in place of its former hardcoded color literals.
 */
object EffectColorResolver {

    // Built-in defaults — these are the exact literals KeyboardView used before custom effect colors.
    const val BLOOD_BRIGHT = 0xFFFF1010.toInt()
    const val BLOOD_STAIN_DARK_BG = 0xFF270505.toInt()
    const val BLOOD_STAIN_LIGHT_BG = 0xFF350606.toInt()

    const val ARES_BRIGHT = 0xFFFF1010.toInt()

    const val SIGNAL_LOSS_LEFT = 0xFF00E5FF.toInt()
    const val SIGNAL_LOSS_RIGHT = 0xFFFF2FD6.toInt()
    const val SIGNAL_LOSS_SLICE = 0xFFFFFFFF.toInt()

    const val LIVING_DARK_BG = 0xFFE7F4FF.toInt()
    const val LIVING_LIGHT_BG = 0xFF1A6CFF.toInt()

    /** Fraction of the bright color kept when deriving a custom effect's dark "stain" shade. */
    private const val STAIN_FACTOR = 0.15f

    // ---- Blood ----

    /** The bright infection color that keys stain toward. */
    fun bloodBright(colors: EffectColors?): Int = colors?.blood ?: BLOOD_BRIGHT

    /** The faded/dead stain color a blooded key settles to; derived from a custom color when set. */
    fun bloodStain(colors: EffectColors?, darkBackground: Boolean): Int {
        val custom = colors?.blood ?: return if (darkBackground) BLOOD_STAIN_DARK_BG else BLOOD_STAIN_LIGHT_BG
        return darken(custom, STAIN_FACTOR)
    }

    // ---- Ares ----

    fun aresBright(colors: EffectColors?): Int = colors?.ares ?: ARES_BRIGHT

    fun aresStain(colors: EffectColors?, darkBackground: Boolean): Int {
        val custom = colors?.ares ?: return if (darkBackground) BLOOD_STAIN_DARK_BG else BLOOD_STAIN_LIGHT_BG
        return darken(custom, STAIN_FACTOR)
    }

    // ---- Signal Loss ----

    fun signalLossLeft(colors: EffectColors?): Int = colors?.signalLossLeft ?: SIGNAL_LOSS_LEFT
    fun signalLossRight(colors: EffectColors?): Int = colors?.signalLossRight ?: SIGNAL_LOSS_RIGHT
    fun signalLossSlice(colors: EffectColors?): Int = colors?.signalLossSlice ?: SIGNAL_LOSS_SLICE

    // ---- Living Keys ----

    fun living(colors: EffectColors?, darkBackground: Boolean): Int =
        colors?.living ?: if (darkBackground) LIVING_DARK_BG else LIVING_LIGHT_BG

    // ---- Encrypted ----

    /** Cipher-glyph tint, or [fallback] (the normal readable text color) when uncustomized. */
    fun encrypted(colors: EffectColors?, fallback: Int): Int = colors?.encrypted ?: fallback

    // ---- RGB Lyfe ----

    /** RGB Lyfe cross-fades between two custom anchors only when BOTH are set; else full rainbow. */
    fun rgbCustomActive(colors: EffectColors?): Boolean =
        colors?.rgbColorA != null && colors.rgbColorB != null

    /**
     * The custom RGB color at cycle phase [phase] in [0,1): a triangle-wave cross-fade between the
     * two anchors so the animation eases A -> B -> A. Callers must first check [rgbCustomActive].
     */
    fun rgbCustomColor(colors: EffectColors, phase: Float): Int {
        val a = colors.rgbColorA ?: return ARES_BRIGHT
        val b = colors.rgbColorB ?: return a
        return lerpArgb(a, b, triangleWave(phase))
    }

    // ---- Pure color math (exposed for testing) ----

    /** Multiplies the RGB channels by [factor] (alpha preserved). factor in [0,1] darkens. */
    fun darken(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0f, 1f)
        val a = (color ushr 24) and 0xFF
        val r = ((color ushr 16) and 0xFF) * f
        val g = ((color ushr 8) and 0xFF) * f
        val b = (color and 0xFF) * f
        return (a shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or
            (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
    }

    /** Linear per-channel interpolation between two ARGB colors; t in [0,1]. */
    fun lerpArgb(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            return (a + (b - a) * f).toInt().coerceIn(0, 255)
        }
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Triangle wave: 0->0, 0.5->1, 1->0, wrapping — a smooth there-and-back sweep. */
    fun triangleWave(phase: Float): Float {
        val p = phase - kotlin.math.floor(phase)
        return if (p < 0.5f) p * 2f else (1f - p) * 2f
    }
}
