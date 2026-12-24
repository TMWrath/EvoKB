package com.tmwrath.evokb

import android.graphics.*
import android.view.View
import android.widget.TextView
import com.tmwrath.evokb.keyboard.KeyboardView
import com.tmwrath.evokb.theme.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w410dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeScopeTest {
    @Test fun breathingRoundTripAndTiming() {
        val original = KeyboardTheme(enabled = true, keyEffect = KeyboardTheme.EFFECT_BREATHING,
            breathingSpeed = 8, effectColors = EffectColors(breathing = Color.MAGENTA))
        val json = KeyboardThemeStore.themeToJson(original)
        val saved = KeyboardThemeStore.themeFromJson(json)
        assertEquals(original.keyEffect, saved.keyEffect)
        assertEquals(Color.MAGENTA, saved.effectColors.breathing)
        assertEquals(8, saved.breathingSpeed)
        assertEquals(10, KeyboardThemeStore.themeFromJson(json.put("breathingSpeed", 22)).breathingSpeed)
        json.remove("breathingSpeed")
        assertEquals(5, KeyboardThemeStore.themeFromJson(json).breathingSpeed)
        val pulse = com.tmwrath.evokb.keyboard.Breathing
        for (speed in 1..10) {
            val period = pulse.periodMs(speed)
            assertEquals(0f, pulse.level(period, speed), 0.001f)
            assertEquals(1f, pulse.level(period / 2, speed), 0.001f)
            if (speed > 1) assertTrue(period < pulse.periodMs(speed - 1))
        }
    }

    private val dark = KeyboardTheme(enabled = true, keyboardBackgroundColor = Color.BLACK, showKeyBackgrounds = false,
        globalKeyStyle = KeyStyle(fillColor = Color.TRANSPARENT, textColor = Color.WHITE))
    private fun calculator(theme: KeyboardTheme): List<Int> {
        val v = KeyboardView(RuntimeEnvironment.getApplication())
        v.keyboardTheme = theme
        v.openCalculatorPanel()
        v.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        v.layout(0,0,600,v.measuredHeight)
        val bitmap = Bitmap.createBitmap(600, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap))
        return (v.height/2 until v.height).flatMap { y -> (0 until 600).map { x -> bitmap.getPixel(x,y) } }
    }
    @Test fun floatingCalculatorHasReadableLabelsNotWhiteTiles() {
        val pixels = calculator(dark)
        assertTrue(pixels.count { it == Color.BLACK } > pixels.size * .75)
        assertTrue(pixels.count { it == Color.WHITE } > 30)
    }
    @Test fun scopedCalculatorFill() {
        val pixels = calculator(dark.copy(perKeyStyles = mapOf("panel.calculator" to KeyStyle(fillColor = Color.GREEN))))
        assertTrue(pixels.count { it == Color.GREEN } > pixels.size * .35)
    }
    @Test fun savedOverridesFollowMainIndependently() {
        val context = RuntimeEnvironment.getApplication() as android.content.Context
        val theme = dark.copy(perKeyStyles = mapOf(KeyThemeTokens.PANEL_SURFACE to KeyStyle(fillColor = Color.BLACK),
            KeyThemeTokens.PANEL_ACTION to KeyStyle(borderWidthDp = 2f),
            ThemeSection.NUMBERS.token to KeyStyle(textColor = Color.YELLOW))).splitPanels()
        val calc = ThemeSection.CALCULATOR.token
        val custom = theme.copy(globalKeyStyle = KeyStyle(textColor = Color.CYAN, fontFamily = "serif", fillColor = Color.BLUE),
            perKeyStyles = theme.perKeyStyles + (calc to theme.perKeyStyles.getValue(calc).copy(fillColor = Color.TRANSPARENT)))
        KeyboardThemeStore.save(context, custom)
        val restored = KeyboardThemeStore.load(context).splitPanels()
        assertEquals(Color.TRANSPARENT, restored.styleFor(calc).fillColor)
        assertEquals(Color.CYAN, restored.styleFor(calc).textColor)
        assertEquals(Color.BLUE, restored.styleFor(ThemeSection.NOTES.token).fillColor)
        assertEquals(Color.YELLOW, restored.styleFor(ThemeSection.NUMBERS.token).textColor)
        assertEquals("serif", restored.styleFor(ThemeSection.NUMBERS.token).fontFamily)
        assertEquals(2f, restored.styleFor(calc).borderWidthDp)
        assertEquals(Color.BLACK, restored.perKeyStyles[ThemeSection.CALCULATOR.background]?.fillColor)
        KeyboardThemeStore.reset(context)
    }
    @Test fun destinations() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = host.get()
        a.findViewById<View>(R.id.tab_theme).performClick()
        assertEquals("Main Keyboard", a.findViewById<TextView>(R.id.btn_theme_tab_basics).text.toString())
        for (id in listOf(R.id.btn_theme_tab_rows, R.id.btn_theme_tab_panels)) {
            a.findViewById<View>(id).performClick()
            assertEquals(View.GONE, a.findViewById<View>(R.id.theme_main_sections).visibility)
            val tabs = a.findViewById<android.widget.LinearLayout>(R.id.theme_scope_tabs)
            val scopes = ThemeSection.values().filter { it.panel == (id == R.id.btn_theme_tab_panels) }
            val offset = if (id == R.id.btn_theme_tab_panels) 1 else 0
            assertEquals(scopes.size + offset, tabs.childCount)
            scopes.forEachIndexed { i, scope ->
                tabs.getChildAt(i + offset).performClick()
                val card = a.findViewById<android.widget.LinearLayout>(R.id.theme_scope_content)
                assertEquals(scope.label, (card.getChildAt(0) as TextView).text.toString())
            }
        }
        a.findViewById<View>(R.id.btn_theme_tab_basics).performClick()
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.theme_main_sections).visibility)
        host.pause().stop().destroy()
    }
}
