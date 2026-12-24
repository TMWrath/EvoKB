package com.tmwrath.evokb.keyboard

import android.graphics.*
import android.widget.*
import com.tmwrath.evokb.R
import com.tmwrath.evokb.theme.ThemeSection
import android.view.View.MeasureSpec
import com.tmwrath.evokb.KeyboardPrefs
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PanelMotionTest {
    @Test fun realPanelRevealsThroughDotsAndSettles() {
        val view = KeyboardView(RuntimeEnvironment.getApplication()).apply {
            panelAnimation = PanelAnimation.DOTS
            measure(MeasureSpec.makeMeasureSpec(673, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
            layout(0,0,measuredWidth,measuredHeight)
        }
        fun frame() = Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        val before = frame()
        view.openCalculatorPanel()
        assertTrue(before.sameAs(frame()))
        ShadowSystemClock.advanceBy(Duration.ofMillis(155))
        val mid = frame()
        ShadowSystemClock.advanceBy(Duration.ofMillis(500))
        val end = frame()
        assertFalse(before.sameAs(end))
        assertFalse(mid.sameAs(before))
        assertFalse(mid.sameAs(end))
        assertTrue(end.sameAs(frame()))
        view.resetToLetters()
        assertTrue(end.sameAs(frame()))
        ShadowSystemClock.advanceBy(Duration.ofMillis(185))
        assertFrameNear(mid,frame(),"dots")
        ShadowSystemClock.advanceBy(Duration.ofMillis(155))
        assertTrue(before.sameAs(frame()))
    }

    // Bitmap sampling vs. live glyph rasterization at fractional translations differs at edges.
    private fun assertFrameNear(a: Bitmap, b: Bitmap, label: String) {
        fun pixels(src: Bitmap) = IntArray(src.width*src.height).also {
            src.getPixels(it,0,src.width,0,0,src.width,src.height)
        }
        val left = pixels(a)
        val right = pixels(b)
        val error = left.indices.sumOf { kotlin.math.abs(Color.red(left[it])-Color.red(right[it])) }.toDouble()/left.size
        assertTrue("$label: $error", error < 1.5)
    }

    @Test fun returningToLettersRetracesEveryAnimation() {
        for (mode in PanelAnimation.values()) {
            val v = KeyboardView(RuntimeEnvironment.getApplication()).apply {
                panelAnimation = if (mode == PanelAnimation.OFF) PanelAnimation.DOTS else PanelAnimation.OFF
                keyboardTheme = keyboardTheme.copy(panelAnimations = mapOf(ThemeSection.CALCULATOR.token to mode.name))
                measure(MeasureSpec.makeMeasureSpec(672, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
                layout(0,0,measuredWidth,measuredHeight)
            }
            fun frame(ms: Long) = Bitmap.createBitmap(v.width,v.height,Bitmap.Config.ARGB_8888).also {
                ShadowSystemClock.advanceBy(Duration.ofMillis(ms))
                v.draw(Canvas(it))
            }
            val main = frame(0)
            val quarter = when (mode) {
                PanelAnimation.DOTS -> 85L
                PanelAnimation.GLITCH -> 140L
                PanelAnimation.PENUMBRA -> 127L
                else -> 60L
            }
            val middle = if (mode == PanelAnimation.PENUMBRA) 256L else 2*quarter
            v.openCalculatorPanel()
            frame(0)
            val early = frame(quarter)
            val late = frame(middle)
            val panel = frame(quarter)
            if (mode != PanelAnimation.OFF) assertFalse(early.sameAs(panel))
            v.resetToLetters()
            if (mode == PanelAnimation.OFF) assertTrue(main.sameAs(frame(0))) else {
                assertTrue("$mode start",panel.sameAs(frame(0)))
                val backward = frame(quarter)
                assertFrameNear(late, backward, "$mode late")
                assertFrameNear(early, frame(middle), "$mode early")
                assertTrue("$mode end",main.sameAs(frame(quarter)))
            }
        }
    }

    @Test fun glitchSplitsActualGlyphsInsteadOfPaintingStripEdges() {
        val src = Bitmap.createBitmap(160,80,Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.BLACK)
        Canvas(src).drawRect(78f,20f,82f,60f,Paint().apply { color = Color.WHITE })
        val dst = Bitmap.createBitmap(160,80,Bitmap.Config.ARGB_8888)
        PanelCompositor().render(Canvas(dst),src,160,80,1f,PanelAnimation.GLITCH,.18f) { it.drawColor(Color.BLACK) }
        val row = (65..95).map { dst.getPixel(it,40) }
        assertTrue(row.take(13).any { Color.green(it)>150 && Color.red(it)<80 && Color.blue(it)>160 })
        assertTrue(row.takeLast(13).any { Color.red(it)>160 && Color.blue(it)>130 && Color.green(it)<100 })
        assertTrue((0 until 160).all { dst.getPixel(it,5) == Color.BLACK })
    }

    @Test fun penumbraHasAnEclipseCoreAndWhiteHalo() {
        val mode = PanelAnimation.parse("PENUMBRA")
        assertEquals("PENUMBRA",mode.name)
        val src = Bitmap.createBitmap(320,160,Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.DKGRAY)
        val dst = Bitmap.createBitmap(320,160,Bitmap.Config.ARGB_8888)
        PanelCompositor().render(Canvas(dst),src,320,160,1f,mode,.5f) { it.drawColor(Color.GRAY) }
        assertEquals(Color.GRAY,dst.getPixel(160,80))
        assertEquals(Color.DKGRAY,dst.getPixel(0,0))
        val edge = (160 until 320).map { Color.red(dst.getPixel(it,80)) }
        assertTrue(edge.min() < 30 && edge.max() > 155)
        src.eraseColor(Color.WHITE)
        PanelCompositor().render(Canvas(dst),src,320,160,1f,mode,.5f) { it.drawColor(Color.WHITE) }
        val light = (160 until 320).map { Color.red(dst.getPixel(it,80)) }
        assertTrue("White themes need a soft shadow beyond the core",light.count { it in 100..238 } >= 12)
    }

    @Test fun directionsFadesAndDots() {
        val old = Bitmap.createBitmap(201,101,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val dest = Bitmap.createBitmap(201,101,Bitmap.Config.ARGB_8888)
        val c = Canvas(dest)
        val motion = PanelCompositor()
        fun draw(mode: PanelAnimation, t: Float = .5f) {
            dest.eraseColor(Color.TRANSPARENT)
            motion.render(c,old,201,101,1f,mode,t) { it.drawColor(Color.BLUE) }
        }
        for ((mode, point) in listOf(PanelAnimation.BOTTOM to (100 to 95),PanelAnimation.TOP to (100 to 5),
            PanelAnimation.LEFT to (5 to 50),PanelAnimation.RIGHT to (195 to 50))) {
            draw(mode)
            assertEquals(Color.BLUE,dest.getPixel(point.first,point.second))
            assertEquals(Color.RED,dest.getPixel(200-point.first,100-point.second))
        }
        draw(PanelAnimation.DOTS)
        assertEquals(Color.RED,dest.getPixel(0,0))
        assertEquals(Color.BLUE,dest.getPixel(25,25))
        draw(PanelAnimation.DOTS,.999f)
        assertTrue((0..200).all { x -> (0..100).all { y -> dest.getPixel(x,y) == Color.BLUE } })
        draw(PanelAnimation.FADE_IN)
        val fade = dest.getPixel(100,50)
        draw(PanelAnimation.FADE_OUT)
        assertNotEquals(fade,dest.getPixel(100,50))
    }

    @Test @Config(sdk = [35], qualifiers = "w410dp-mdpi")
    @GraphicsMode(GraphicsMode.Mode.LEGACY)
    fun settingsPickerChangesSelection() {
        val host = org.robolectric.Robolectric.buildActivity(com.tmwrath.evokb.MainActivity::class.java).setup()
        val ctx = host.get()
        ctx.findViewById<android.view.View>(R.id.tab_theme).performClick()
        ctx.findViewById<android.view.View>(R.id.btn_theme_tab_panels).performClick()
        val tabs = ctx.findViewById<LinearLayout>(R.id.theme_scope_tabs)
        val card = ctx.findViewById<LinearLayout>(R.id.theme_scope_content)
        fun picker() = card.findViewWithTag<TextView>("motion-selector")
        fun choose(label: String) {
            picker().performClick()
            val options = card.findViewWithTag<LinearLayout>("motion-options")
            assertTrue(options.isShown)
            (0 until options.childCount).map { options.getChildAt(it) as TextView }
                .first { it.text.toString() == label }.performClick()
            assertFalse(options.isShown)
        }
        assertEquals("Global", (tabs.getChildAt(0) as TextView).text.toString())
        assertTrue(picker().text.contains("Dots"))
        choose("Glitch")
        assertTrue(picker().text.contains("Glitch"))
        choose("Slide from left")
        for (i in 1 until tabs.childCount) {
            tabs.getChildAt(i).performClick()
            assertTrue(picker().text.contains("Use global"))
            assertTrue(picker().text.contains("Slide from left"))
            choose("Off")
            assertTrue(picker().text.contains("Off"))
        }
        tabs.getChildAt(0).performClick()
        choose("Penumbra")
        tabs.getChildAt(1).performClick()
        assertTrue(picker().text.contains("Off"))
        choose("Use global")
        assertTrue(picker().text.contains("Penumbra"))
        tabs.getChildAt(2).performClick()
        assertTrue(picker().text.contains("Off"))
        choose("Glitch")
        val store = com.tmwrath.evokb.theme.KeyboardThemeStore
        val saved = store.themeFromJson(store.exportJson(ctx)).panelAnimations
        assertEquals("PENUMBRA",saved["global"])
        assertNull(saved[ThemeSection.SYMBOLS.token])
        assertEquals("GLITCH",saved[ThemeSection.EMOJI.token])
        host.pause().stop().destroy()
    }

    @Test fun preferenceRoundTripAndReset() {
        val ctx = RuntimeEnvironment.getApplication()
        for (mode in PanelAnimation.values()) {
            KeyboardPrefs.setPanelAnimation(ctx,mode)
            val json = KeyboardPrefs.exportLayoutJson(ctx)
            KeyboardPrefs.resetLayout(ctx)
            assertEquals(PanelAnimation.DOTS,KeyboardPrefs.getPanelAnimation(ctx))
            KeyboardPrefs.importLayoutJson(ctx,json)
            assertEquals(mode,KeyboardPrefs.getPanelAnimation(ctx))
        }
        assertEquals(PanelAnimation.DOTS,PanelAnimation.parse("bogus"))
    }
}
