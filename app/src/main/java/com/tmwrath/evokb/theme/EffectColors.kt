package com.tmwrath.evokb.theme

import org.json.JSONObject

/**
 * Per-theme custom colors for the animated key effects (Blood, Ares, Signal Loss, RGB Lyfe,
 * Encrypted, Living Keys).
 *
 * Every slot is nullable and defaults to `null`, meaning "use the effect's built-in color". A theme
 * that sets nothing here ([NONE]) therefore renders byte-for-byte identically to how it did before
 * custom effect colors existed — the resolver ([EffectColorResolver]) substitutes a slot only when
 * it is non-null. Colors are plain packed ARGB ints (the same representation as [KeyStyle] colors),
 * so this model is fully JVM-testable with no Android dependency.
 *
 * Coherent, minimal model per effect:
 * - Blood      -> [blood]           (the bright infection color; its dark "stain" is derived)
 * - Ares       -> [ares]            (the ripple / infection accent)
 * - Signal Loss-> [signalLossLeft], [signalLossRight], [signalLossSlice]  (chromatic split colors)
 * - RGB Lyfe   -> [rgbColorA], [rgbColorB]  (both set => cross-fade between them; else full rainbow)
 * - Encrypted  -> [encrypted]       (cipher-glyph text tint)
 * - Living Keys-> [living]          (the breathing ripple color)
 */
data class EffectColors(
    val blood: Int? = null,
    val ares: Int? = null,
    val signalLossLeft: Int? = null,
    val signalLossRight: Int? = null,
    val signalLossSlice: Int? = null,
    val rgbColorA: Int? = null,
    val rgbColorB: Int? = null,
    val encrypted: Int? = null,
    val living: Int? = null,
    val breathing: Int? = null
) {
    /** True when no slot is customized, so the theme should render with built-in effect colors. */
    val isEmpty: Boolean
        get() = blood == null && ares == null && signalLossLeft == null && signalLossRight == null &&
            signalLossSlice == null && rgbColorA == null && rgbColorB == null && encrypted == null &&
            living == null && breathing == null

    /**
     * Serializes only the customized (non-null) slots as packed-ARGB ints. An all-default value
     * yields an empty object, so themes that never touched effect colors carry no extra bytes and
     * stay backward compatible. Pure `org.json` — no Android dependency.
     */
    fun toJson(): JSONObject = JSONObject().apply {
        blood?.let { put(KEY_BLOOD, it) }
        ares?.let { put(KEY_ARES, it) }
        signalLossLeft?.let { put(KEY_SIGNAL_LEFT, it) }
        signalLossRight?.let { put(KEY_SIGNAL_RIGHT, it) }
        signalLossSlice?.let { put(KEY_SIGNAL_SLICE, it) }
        rgbColorA?.let { put(KEY_RGB_A, it) }
        rgbColorB?.let { put(KEY_RGB_B, it) }
        encrypted?.let { put(KEY_ENCRYPTED, it) }
        living?.let { put(KEY_LIVING, it) }
        breathing?.let { put(KEY_BREATHING, it) }
    }

    companion object {
        /** The "nothing customized" value: identical rendering to the pre-feature default. */
        val NONE = EffectColors()

        private const val KEY_BLOOD = "blood"
        private const val KEY_ARES = "ares"
        private const val KEY_SIGNAL_LEFT = "signalLossLeft"
        private const val KEY_SIGNAL_RIGHT = "signalLossRight"
        private const val KEY_SIGNAL_SLICE = "signalLossSlice"
        private const val KEY_RGB_A = "rgbColorA"
        private const val KEY_RGB_B = "rgbColorB"
        private const val KEY_ENCRYPTED = "encrypted"
        private const val KEY_BREATHING = "breathing"
        private const val KEY_LIVING = "living"

        /**
         * Parses effect colors from JSON. A null/absent object or any missing slot maps to `null`
         * (the built-in default), so older theme payloads decode to [NONE] and render unchanged.
         */
        fun fromJson(obj: JSONObject?): EffectColors {
            if (obj == null) return NONE
            fun slot(key: String): Int? = if (obj.has(key) && !obj.isNull(key)) obj.optInt(key) else null
            return EffectColors(
                blood = slot(KEY_BLOOD),
                ares = slot(KEY_ARES),
                signalLossLeft = slot(KEY_SIGNAL_LEFT),
                signalLossRight = slot(KEY_SIGNAL_RIGHT),
                signalLossSlice = slot(KEY_SIGNAL_SLICE),
                rgbColorA = slot(KEY_RGB_A),
                rgbColorB = slot(KEY_RGB_B),
                encrypted = slot(KEY_ENCRYPTED),
                living = slot(KEY_LIVING),
                breathing = slot(KEY_BREATHING)
            )
        }
    }
}
