package com.tmwrath.evokb.speech

import com.tmwrath.evokb.KeyboardPrefs
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class TrainerIntegrationTest {
    @Test fun optInAndResetKeepTrainingPrivateAndReversible() {
        val ctx = RuntimeEnvironment.getApplication()
        RhotacismCorrections.add(ctx, "wiver", "river")
        val file = RhotacismTrainingStore.newSampleFile(ctx).apply { writeBytes(byteArrayOf(1)) }
        RhotacismTrainingStore.saveSample(ctx, file, "Green green grass.")
        assertEquals("vewy wiver", SpeechPostProcessor.process(ctx, "vewy wiver"))
        assertTrue(TrainerHints.read(ctx).isEmpty())
        KeyboardPrefs.setTrainerEnabled(ctx, true)
        assertEquals("very river", SpeechPostProcessor.process(ctx, "vewy wiver"))
        assertEquals(listOf("river", "green", "grass"), TrainerHints.read(ctx))
        KeyboardPrefs.resetInput(ctx)
        assertTrue(TrainerHints.read(ctx).isEmpty())
        assertEquals(1, RhotacismTrainingStore.sampleCount(ctx))
        KeyboardPrefs.setTrainerEnabled(ctx, true)
        RhotacismTrainingStore.deleteSample(ctx, 0)
        assertEquals(listOf("river"), TrainerHints.read(ctx))
    }
}
