package com.tmwrath.evokb.keyboard

import android.graphics.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlitchRenderTest {
    @Test fun splitColorsAnimateAndClear() {
        val line = GlitchTrail()
        val image = Bitmap.createBitmap(320, 140, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        fun frame(t: Long): IntArray {
            image.eraseColor(0)
            line.draw(canvas, t, 1f, 5f, Color.CYAN)
            return IntArray(320*140).also { image.getPixels(it,0,320,0,0,320,140) }
        }
        line.stroke(10f, 80f, 300f, 80f, 1f, 100L)
        val first = frame(100)
        assertTrue(first.any { it == 0xffff3b6b.toInt() })
        assertTrue(first.any { it == Color.CYAN })
        assertTrue((15..295).all { x -> (70..90).any { y -> first[y*320+x] != 0 } })
        assertFalse(first.contentEquals(frame(190)))
        assertTrue(frame(600).all { it == 0 })
        line.stroke(10f, 30f, 100f, 70f, 1f, 601L)
        line.clear()
        assertTrue(frame(602).all { it == 0 })
    }
}
