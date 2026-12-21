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
