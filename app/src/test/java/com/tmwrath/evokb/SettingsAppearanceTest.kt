package com.tmwrath.evokb

import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.widget.*
import androidx.core.graphics.ColorUtils
import com.tmwrath.evokb.theme.KeyboardTheme
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsAppearanceTest {
    private val app = RuntimeEnvironment.getApplication()
    @Test fun contrastAcrossColorsAndPhotoExtremes() {
        for (base in listOf(Color.BLACK,Color.WHITE,Color.RED,Color.GREEN,Color.BLUE,Color.GRAY,0xff46215e.toInt())) {
            for (photo in listOf(true,false)) {
                val p = SettingsPalette(base,photo)
                for (under in if (photo) listOf(Color.WHITE, Color.BLACK) else listOf(base)) {
                    val bg = ColorUtils.compositeColors(p.veil,under)
                    for (surface in listOf(bg, ColorUtils.compositeColors(p.card,bg), p.control)) {
                        for (ink in listOf(p.ink,p.secondary,p.accent)) assertTrue("$base $photo $surface $ink",ColorUtils.calculateContrast(ink,surface)>=4.5)
                    }
                }
            }
        }
    }
    @Test fun previewAndSwatchesStayIndependent() {
        val root = LinearLayout(app)
        val label = TextView(app).apply { setTextColor(Color.WHITE) }
        val swatch = TextView(app).apply { setBackgroundColor(Color.BLUE); setTextColor(Color.WHITE) }
        val keys = LinearLayout(app).apply { id = R.id.theme_symbol_key_grid }
        val key = Button(app).apply { setTextColor(Color.WHITE); setBackgroundColor(Color.MAGENTA) }
        keys.addView(key); root.addView(keys); root.addView(label); root.addView(swatch)
        val style = SettingsChrome()
        style.apply(root,SettingsPalette(Color.WHITE,false))
        assertEquals(Color.BLACK,label.currentTextColor)
        assertEquals(Color.WHITE,key.currentTextColor); assertEquals(Color.WHITE,swatch.currentTextColor)
        assertEquals(Color.MAGENTA,(key.background as ColorDrawable).color)
        style.apply(root,SettingsPalette(Color.BLACK,false))
        assertEquals(Color.WHITE,label.currentTextColor)
    }
    @Test fun realSettingsLayoutCanSwitchPalettesWithoutTintingPreview() {
        val ctx = androidx.appcompat.view.ContextThemeWrapper(app,R.style.Theme_DriftKey)
        val root = android.view.LayoutInflater.from(ctx).inflate(R.layout.activity_main,null) as android.view.ViewGroup
        val title = root.findViewById<android.view.View>(R.id.btn_hamburger).parent as android.view.ViewGroup
        val label = title.getChildAt(1) as TextView
        val preview = root.findViewById<android.view.View>(R.id.input_action_preview_keyboard)
        val before = preview.background
        val surface = title.parent as android.view.View
        val chrome = SettingsChrome()
        for (base in listOf(Color.WHITE,Color.BLACK,Color.YELLOW)) {
            val palette = SettingsPalette(base,false)
            chrome.apply(root,palette)
            assertEquals(palette.ink,label.currentTextColor)
            assertEquals(palette.card,(surface.background as GradientDrawable).color!!.defaultColor)
            assertSame(before,preview.background)
        }
    }
    @Test fun editorActionsUseTheirOwnSurfaceAndPreserveTheSample() {
        val host = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        host.setTheme(R.style.Theme_DriftKey)
        for (base in listOf(Color.RED,Color.WHITE,Color.BLACK)) {
            val p = SettingsPalette(base,false)
            val body = host.layoutInflater.inflate(R.layout.dialog_color_picker,null)
            val sample = body.findViewById<TextView>(R.id.color_picker_current_swatch)
            sample.setBackgroundColor(Color.BLUE)
            var saved = false
            val dialog = editorDialog(host,p,"Keyboard Background Color",body,android.R.string.ok) { saved=true }
            dialog.show()
            for (id in listOf(android.R.id.button1,android.R.id.button2,R.id.color_picker_clear_button,R.id.color_picker_hex_input)) {
                val view = dialog.findViewById<TextView>(id)
                val fill = (view.background as RippleDrawable).getDrawable(0) as GradientDrawable
                assertTrue(ColorUtils.calculateContrast(view.currentTextColor,fill.color!!.defaultColor)>=4.5)
            }
            assertEquals(Color.BLUE,(sample.background as ColorDrawable).color)
            dialog.findViewById<Button>(android.R.id.button2).performClick()
            assertFalse(saved)
            dialog.show()
            dialog.findViewById<Button>(android.R.id.button1).performClick()
            assertTrue(saved)
            assertFalse(dialog.isShowing)
        }
    }
    @Test fun imageEditorKeepsReadableActionsOutsideTheScrollingPreview() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val host = controller.get()
        val editor = MainActivity::class.java.getDeclaredField("themeEditorController").apply { isAccessible=true }.get(host)
        val draft = KeyboardTheme(keyboardBackgroundColor=Color.RED)
        ThemeEditorController::class.java.getDeclaredMethod("showBackgroundImageEditor",KeyboardTheme::class.java)
            .apply { isAccessible=true }.invoke(editor,draft)
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val panel = dialog.findViewById<FrameLayout>(android.R.id.content).getChildAt(0) as LinearLayout
        panel.measure(android.view.View.MeasureSpec.makeMeasureSpec(324,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(560,1073741824))
        panel.layout(0,0,324,560)
        val scroll = panel.getChildAt(1) as ScrollView
        assertTrue(scroll.height > 0 && scroll.getChildAt(0).height > scroll.height)
        val footer = panel.getChildAt(2)
        assertTrue(footer.bottom <= panel.height && footer.top >= scroll.bottom)
        for (id in listOf(android.R.id.button1,android.R.id.button2)) {
            val button = dialog.findViewById<Button>(id)
            val fill = (button.background as RippleDrawable).getDrawable(0) as GradientDrawable
            assertTrue(ColorUtils.calculateContrast(button.currentTextColor,fill.color!!.defaultColor)>=4.5)
            assertTrue(button.width > 0 && button.height >= 46)
        }
        dialog.cancel()
        controller.pause().stop().destroy()
    }
    @Test fun photoIsSoftenedAndMissingImageFallsBack() {
        val file = java.io.File(app.cacheDir,"settings-fixture.png")
        val image = Bitmap.createBitmap(400,800,Bitmap.Config.ARGB_8888)
        image.eraseColor(Color.BLACK)
        Canvas(image).drawRect(200f,0f,400f,800f,Paint().apply { color=Color.WHITE })
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
        val t = KeyboardTheme(keyboardBackgroundImageUri=Uri.fromFile(file).toString())
        val result = settingsPhoto(app,t,400,800)!!
        assertTrue((0 until result.width).any { Color.red(result.getPixel(it,result.height/2)) in 1..254 })
        assertEquals(Color.BLACK,result.getPixel(0,0)); assertEquals(Color.WHITE,result.getPixel(result.width-1,0))
        file.delete(); assertNull(settingsPhoto(app,t,400,800))
    }
}
