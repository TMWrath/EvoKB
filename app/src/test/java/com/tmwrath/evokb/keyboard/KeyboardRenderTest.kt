package com.tmwrath.evokb.keyboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View.MeasureSpec
import com.tmwrath.evokb.theme.KeyboardTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyboardRenderTest {
    @Test fun transcriptionReplacesOnlySpaceLabelAndRestoresIt() {
        for (marquee in listOf(false, true)) {
            val view = board(marquee).apply {
                spacebarCustomTextEnabled = true
                spacebarCustomText = "Normal"
            }
            val bounds = view.getKeyBoundsSnapshot()
            val space = bounds.getValue(' ')
            val letter = bounds.getValue('g')
            val normal = draw(view, 160)
            view.speechListening = true
            val recording = draw(view, 160)
            view.speechListening = false
            view.speechProcessing = true
            val busy = draw(view, 160)
            assertTrue(!busy.cropPixels(space).contentEquals(normal.cropPixels(space)))
            assertTrue(!busy.cropPixels(space).contentEquals(recording.cropPixels(space)))
            assertArrayEquals(normal.cropPixels(letter), busy.cropPixels(letter))
            SystemClock.sleep(350L)
            assertTrue(!busy.cropPixels(space).contentEquals(draw(view, 160).cropPixels(space)))
            view.speechProcessing = false
            assertArrayEquals(normal.cropPixels(space), draw(view, 160).cropPixels(space))
        }
    }

    private fun board(marquee: Boolean = false) = KeyboardView(RuntimeEnvironment.getApplication()).apply {
        showScrollingTextRow = marquee
        gestureTypingEnabled = false
        measure(MeasureSpec.makeMeasureSpec(600, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun draw(view: KeyboardView, dpi: Int): Bitmap =
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).apply {
            density = dpi
            view.draw(Canvas(this))
        }

    private fun Bitmap.cropPixels(rect: RectF): IntArray {
        val w = rect.width().toInt()
        val h = rect.height().toInt()
        return IntArray(w * h).also { getPixels(it, 0, w, rect.left.toInt(), rect.top.toInt(), w, h) }
    }

    private fun assertDensityIndependent(marquee: Boolean) {
        val view = board(marquee)
        val key = view.getKeyBoundsSnapshot().getValue('g')
        val dpi = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).density
        val expected = draw(view, dpi).cropPixels(key)
        assertTrue("reference must contain a glyph", expected.distinct().size > 2)
        // Same view and cache pixels, different nonzero destination density. Ignore the moving marquee.
        assertArrayEquals(expected, draw(view, dpi * 2).cropPixels(key))
    }

    @Test fun livingKeysIgnoreStrokesButPreserveBoundsAndRestoreTheme() {
        val view = board()
        val before = view.getKeyBoundsSnapshot()
        val key = before.getValue('g')
        val dpi = view.resources.displayMetrics.densityDpi
        val stock = view.keyboardTheme
        val lined = stock.copy(enabled = true, globalKeyStyle = stock.globalKeyStyle.copy(
            borderColor = Color.MAGENTA, borderWidthDp = 3f))
        view.keyboardTheme = lined
        val baseline = draw(view, dpi).cropPixels(key)
        assertTrue(baseline.any { it == Color.MAGENTA })
        view.keyboardTheme = lined.copy(keyEffect = KeyboardTheme.EFFECT_LIVING_KEYS)
        val idle = draw(view, dpi).cropPixels(key)
        assertTrue(idle.none { it == Color.MAGENTA })
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, key.centerX(), key.centerY(), 0)
            try { view.onTouchEvent(event) } finally { event.recycle() }
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(150))
        val touched = draw(view, dpi).cropPixels(key)
        assertTrue(touched.none { it == Color.MAGENTA })
        assertTrue(!idle.contentEquals(touched))
        assertTrue(before == view.getKeyBoundsSnapshot())
        view.keyboardTheme = lined
        assertArrayEquals(baseline, draw(view, dpi).cropPixels(key))
    }

    @Test fun videoDoesNotExpandKeyboardToWindowHeight() {
        val keys = board()
        val host = VideoHost(keys.context)
        host.addView(keys, -1, -2)
        val width = MeasureSpec.makeMeasureSpec(1080, MeasureSpec.EXACTLY)
        val height = MeasureSpec.makeMeasureSpec(2205, MeasureSpec.AT_MOST)
        host.measure(width, height)
        val expected = host.measuredHeight
        assertTrue(expected in 1..2204)
        val video = android.view.TextureView(keys.context)
        host.addView(video, 0, android.widget.FrameLayout.LayoutParams(-1, -1))
        host.measure(width, height)
        host.layout(0, 0, 1080, host.measuredHeight)
        org.junit.Assert.assertEquals(expected, host.height)
        org.junit.Assert.assertEquals(keys.height, video.height)
        org.junit.Assert.assertEquals(keys.width, video.width)
    }

    @Test fun penumbraLightsOnlyTappedLetterThenFades() {
        val v = board()
        v.keyboardTheme = v.keyboardTheme.copy(enabled = true, keyEffect = "penumbra_keys")
        val keys = v.getKeyBoundsSnapshot()
        val g = keys.getValue('g')
        val dpi = v.resources.displayMetrics.densityDpi
        val before = draw(v, dpi)
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, g.centerX(), g.centerY(), 0)
            try { v.onTouchEvent(event) } finally { event.recycle() }
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(100))
        val lit = draw(v, dpi)
        assertTrue(!before.cropPixels(g).contentEquals(lit.cropPixels(g)))
        assertArrayEquals(before.cropPixels(keys.getValue('a')), lit.cropPixels(keys.getValue('a')))
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(700))
        assertArrayEquals(before.cropPixels(g), draw(v, dpi).cropPixels(g))
    }

    @Test fun glitchSwipeRendersOnKeyboardAndClearsAfterLift() {
        val view = board().apply {
            gestureTypingEnabled = true
            gestureTrailEnabled = true
            glitchTrail = true
            gestureTrailOpacity = 100
            gestureTrailColor = Color.CYAN
        }
        val keys = view.getKeyBoundsSnapshot()
        val word = "glitch"
        val start = SystemClock.uptimeMillis()
        var hot = 0
        for (frame in 0..54) {
            if (frame <= 40) {
                val i = minOf(frame / 8, word.length - 2)
                val a = keys.getValue(word[i])
                val b = keys.getValue(word[i+1])
                val f = (frame - i * 8) / 8f
                val action = when (frame) {
                    0 -> MotionEvent.ACTION_DOWN
                    40 -> MotionEvent.ACTION_UP
                    else -> MotionEvent.ACTION_MOVE
                }
                val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action,
                    a.centerX()*(1-f)+b.centerX()*f, a.centerY()*(1-f)+b.centerY()*f, 0)
                try { view.onTouchEvent(event) } finally { event.recycle() }
            }
            val image = draw(view, 160)
            val pixels = image.cropPixels(RectF(0f,0f,image.width.toFloat(),image.height.toFloat()))
            val pink = pixels.count { it == GlitchTrail.PINK }
            if (frame in 2..39 && pink > 10) hot++
            if (frame == 54) assertTrue(pink == 0)
            System.getenv("EVOKB_GLITCH_FRAMES")?.let { dir ->
                java.io.File(dir, "glitch%03d.png".format(frame)).outputStream().use {
                    image.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(32))
        }
        assertTrue("Visible split during swipe: $hot frames", hot > 25)
    }

    @Test fun stockGridIsOneToOneAcrossCanvasDensities() = assertDensityIndependent(false)

    @Test fun marqueeGridIsOneToOneAcrossCanvasDensities() = assertDensityIndependent(true)

    @Test fun switchingFromExplicitTextColorAresToStockLeavesNoHalo() {
        val view = board()
        val key = view.getKeyBoundsSnapshot().getValue('g')
        val dpi = view.resources.displayMetrics.densityDpi
        val stock = view.keyboardTheme
        val expected = draw(view, dpi).cropPixels(key)
        view.keyboardTheme = stock.copy(keyEffect = KeyboardTheme.EFFECT_ARES_KEYS,
            globalKeyStyle = stock.globalKeyStyle.copy(textColor = Color.BLACK))
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, key.centerX(), key.centerY(), 0)
            try { view.onTouchEvent(event) } finally { event.recycle() }
        }
        val active = draw(view, dpi).cropPixels(key)
        assertTrue("Ares must actually light up the test key", active.any { Color.red(it) > Color.green(it) + 20 })
        view.keyboardTheme = stock
        assertArrayEquals(expected, draw(view, dpi).cropPixels(key))
    }
}
