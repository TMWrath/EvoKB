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
class PenumbraRenderTest {
    @Test fun softWhiteLightDarkCoreAndNoLingeringFrames() {
        val trail = PenumbraTrail()
        val image = Bitmap.createBitmap(400, 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        fun render(t: Long): Boolean {
            image.eraseColor(Color.BLACK)
            return trail.draw(canvas, t, 2f, 12f, 255)
        }
        fun light(y: Int) = Color.red(image.getPixel(100, y))
        trail.stroke(20f, 80f, 200f, 80f, 100L)
        trail.stroke(200f, 80f, 270f, 36f, 100L)
        trail.stroke(270f, 36f, 375f, 113f, 100L)
        assertTrue(render(100))
        assertTrue(light(80) < light(86) && light(86) > light(92) && light(92) > light(100))
        System.getenv("EVOKB_HALO_FRAME")?.let { path ->
            java.io.File(path).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val high = light(86)
        assertTrue(render(340) && light(86) < high)
        assertFalse(render(520))
        trail.stroke(10f, 80f, 230f, 80f, 550L)
        trail.clear()
        assertFalse(render(551))
    }
}
