package com.tmwrath.evokb.keyboard

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class LivingMotionTest {
    @Test fun driftNeverSnapsAndStaysLocal() {
        val m = LivingMotion()
        var y = 0f
        for (t in 0L..30000L step 16) {
            m.begin(t, 128f, 85f)
            if (t > 0) assertTrue(abs(m.y-y) < .06f)
            y = m.y
            assertTrue(abs(m.x)<1f && abs(y)<1.4f)
            m.begin(t, 166f, 85f)
            assertTrue(abs(m.y-y)<1f)
        }
    }
    @Test fun tapTravelsThenSettlesWithoutAFlash() {
        fun light(distance:Float, ms:Long):Float {
            val m=LivingMotion()
            m.begin(0L,0f,0f)
            repeat(6) { m.touch(distance,0f,ms) }
            return m.light
        }
        assertEquals(0f,light(0f,0),0f)
        assertTrue(light(0f,80)>0f)
        assertEquals(0f,light(45f,80),0f)
        assertTrue(light(45f,220)>0f)
        assertTrue(light(0f,140)<=1f)
        assertEquals(0f,light(150f,400),0f)
        assertEquals(0f,light(65f,LivingMotion.LIFETIME),0f)
    }
}
