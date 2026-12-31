package com.tmwrath.evokb.speech

import com.tmwrath.evokb.KeyboardPrefs
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.json.JSONArray
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class AcousticProfileTest {
    @Test fun repeatedTakesCannotCrowdOutTheThreeRs() {
        val ctx = RuntimeEnvironment.getApplication()
        KeyboardPrefs.setTrainerEnabled(ctx, true)
        val labels = listOf("reading", "writing", "arithmetic", "Reading, writing and arithmetic.") +
            List(26) { "room" } + List(22) { "test phrase " + ('a' + it) }
        labels.forEachIndexed { index, label ->
            val f = java.io.File(RhotacismTrainingStore.sampleDir(ctx), "take$index.m4a")
            f.writeBytes(byteArrayOf(1))
            RhotacismTrainingStore.saveSample(ctx, f, label)
        }
        val selected = AcousticProfile.inputs(ctx).map { it.first }
        assertEquals(24, selected.size)
        assertTrue(selected.containsAll(listOf("reading", "writing", "arithmetic", "room")))
        assertEquals(24, selected.distinct().size)
        assertEquals(labels.size, RhotacismTrainingStore.sampleCount(ctx))
        RhotacismTrainingStore.clearSamples(ctx)
    }

    @Test fun recordingsAreOptInRevocableAndNotStaticHints() {
        val ctx = RuntimeEnvironment.getApplication()
        KeyboardPrefs.setTrainerEnabled(ctx, true)
        val file = RhotacismTrainingStore.newSampleFile(ctx).apply { writeBytes(byteArrayOf(1)) }
        RhotacismTrainingStore.saveSample(ctx, file, "River.")
        val refs = JSONArray().put(JSONArray().put("river").put(JSONArray(List(160) { 30 }))).toString()
        val inputs = AcousticProfile.inputs(ctx)
        assertEquals("river", inputs.single().first)
        assertEquals(1, AcousticProfile.save(ctx, inputs, refs))
        val payload = JSONObject(AcousticProfile.payload(ctx))
        assertEquals(1, payload.getJSONArray("refs").length())
        assertEquals(0, payload.getJSONArray("hints").length())
        KeyboardPrefs.setTrainerEnabled(ctx, false)
        assertEquals("[]", AcousticProfile.payload(ctx))
        KeyboardPrefs.setTrainerEnabled(ctx, true)
        assertEquals(1, AcousticProfile.count(ctx))
        RhotacismTrainingStore.deleteSample(ctx, 0)
        assertEquals(0, AcousticProfile.count(ctx))
        assertEquals(0, AcousticProfile.save(ctx, inputs, refs))
    }
}
