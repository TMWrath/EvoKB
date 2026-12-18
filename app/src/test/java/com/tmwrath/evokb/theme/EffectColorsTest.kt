package com.tmwrath.evokb.theme

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectColorsTest {

    @Test
    fun defaultIsEmptyAndAllNull() {
        val c = EffectColors.NONE
        assertTrue(c.isEmpty)
        assertNull(c.blood)
        assertNull(c.signalLossLeft)
        assertNull(c.rgbColorA)
    }

    @Test
    fun roundTripPreservesEverySetSlot() {
        val original = EffectColors(
            blood = 0xFFAA0000.toInt(),
            ares = 0xFF00AA00.toInt(),
            signalLossLeft = 0xFF00E5FF.toInt(),
            signalLossRight = 0xFFFF2FD6.toInt(),
            signalLossSlice = 0xFFFFFFFF.toInt(),
            rgbColorA = 0xFF123456.toInt(),
            rgbColorB = 0xFF654321.toInt(),
            encrypted = 0xFF33FF99.toInt(),
            living = 0xFF1A6CFF.toInt()
        )
        val decoded = EffectColors.fromJson(original.toJson())
        assertEquals(original, decoded)
    }

    @Test
    fun onlyCustomizedSlotsAreSerialized() {
        val json = EffectColors(blood = 0xFFAA0000.toInt()).toJson()
        assertTrue(json.has("blood"))
        assertFalse(json.has("ares"))
        assertFalse(json.has("signalLossLeft"))
    }

    @Test
    fun emptyValueSerializesToEmptyObject() {
        assertEquals(0, EffectColors.NONE.toJson().length())
    }

    // ---- Backward-compat / default migration: legacy payloads have no effectColors ----

    @Test
    fun nullJsonMigratesToNone() {
        assertEquals(EffectColors.NONE, EffectColors.fromJson(null))
    }

    @Test
    fun emptyJsonMigratesToNone() {
        assertEquals(EffectColors.NONE, EffectColors.fromJson(JSONObject()))
    }

    @Test
    fun partialLegacyJsonKeepsAbsentSlotsNull() {
        val obj = JSONObject().put("blood", 0xFFAA0000.toInt())
        val decoded = EffectColors.fromJson(obj)
        assertEquals(0xFFAA0000.toInt(), decoded.blood)
        assertNull(decoded.ares)
        assertNull(decoded.living)
    }
}
