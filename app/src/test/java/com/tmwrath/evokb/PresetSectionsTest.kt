package com.tmwrath.evokb

import android.view.View
import android.widget.TextView
import android.widget.LinearLayout
import com.tmwrath.evokb.theme.KeyboardThemeStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w673dp-mdpi")
class PresetSectionsTest {
    @Test fun forestMatchesGalleryExport() {
        val source = org.json.JSONObject("""{"keyboardBackgroundColor": "#FF0A241B", "panelRowColor": "#FF0A241B", "keyHintColor": "#FFDCF2DD", "showKeyBackgrounds": true, "keyEffect": "none", "globalKeyStyle": {"fillColor": "#FF183D2D", "textColor": "#FFDCF2DD", "borderColor": "#FF44745B", "borderWidthDp": 1}}""")
        val preset = PresetCatalog.themePresets().single { it.name == "Forest" }
        val expected = KeyboardThemeStore.themeFromJson(source).copy(id = "forest", displayName = "Forest")
        assertEquals(expected, preset.theme)
        val app = RuntimeEnvironment.getApplication()
        val before = KeyboardPrefs.exportLayoutJson(app).toString()
        KeyboardThemeStore.save(app, preset.theme)
        assertEquals(expected, KeyboardThemeStore.load(app))
        assertEquals(before, KeyboardPrefs.exportLayoutJson(app).toString())
    }

    @Test fun legacySetupSplitsAndSurvivesSeparateEdits() {
        val app = RuntimeEnvironment.getApplication()
        val layouts = UserPresetStore.Kind.LAYOUT
        val themes = UserPresetStore.Kind.THEME
        val saved = app.getSharedPreferences("evokb_user_presets",0)
        val row = org.json.JSONObject().put("name","Night")
            .put("layout",KeyboardPrefs.exportLayoutJson(app).put("numberRowEnabled",true).put("fireTrail",true))
            .put("theme",KeyboardThemeStore.themeToJson(PresetCatalog.themePresets().first().theme))
        val legacy = org.json.JSONArray().put(row).toString()
        saved.edit().putString("presets",legacy).apply()
        fun items(k: UserPresetStore.Kind) = UserPresetStore.list(app,k)
        val layout = items(layouts).single()
        val theme = items(themes).single()
        assertFalse(layout.data.has("fireTrail"))
        assertFalse(theme.data.has("numberRowEnabled"))
        KeyboardPrefs.setNumberRowEnabled(app,false)
        UserPresetStore.apply(app,theme)
        assertTrue(KeyboardPrefs.fireTrail(app))
        assertFalse(KeyboardPrefs.isNumberRowEnabled(app))
        UserPresetStore.saveCurrent(app,"Night",themes)
        assertEquals("Night",items(layouts).single().name)
        val file = UserPresetStore.export(items(themes))
        assertEquals(0,UserPresetStore.import(app,file,layouts))
        UserPresetStore.delete(app,items(themes).single())
        assertTrue(items(themes).isEmpty())
        assertEquals(1,UserPresetStore.import(app,file,themes))
        UserPresetStore.apply(app,layout)
        assertTrue(KeyboardPrefs.isNumberRowEnabled(app))
        UserPresetStore.delete(app,layout)
        assertEquals(1,items(themes).size)
        assertEquals(legacy,saved.getString("presets",null))
    }
    @Test fun twoLevelsAndIndependentApply() {
        val host = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = host.get()
        fun tab(key: String): TextView {
            val id = a.resources.getIdentifier("btn_preset_tab_$key","id",a.packageName)
            assertNotEquals(key,0,id)
            return a.findViewById(id)
        }
        assertEquals("Layout",tab("layout").text.toString())
        assertEquals("Theme",tab("theme").text.toString())
        assertEquals("Built-in",tab("system").text.toString())
        assertEquals("User",tab("user").text.toString())
        val chrome = SettingsChrome()
        val section = a.findViewById<View>(R.id.section_presets)
        section.visibility = View.VISIBLE
        for (color in listOf(0xff391422.toInt(),0xfffff1e0.toInt())) {
            val palette = SettingsPalette(color,false)
            chrome.apply(section,palette)
            for (id in listOf("layout","system","theme","user")) {
                val tab = tab(id)
                assertEquals(-2,tab.layoutParams.width)
                if (id == "system" || id == "user") {
                    assertTrue(tab is android.widget.Button)
                    assertEquals(if (tab.isSelected) 1f else .72f,tab.alpha,0.001f)
                } else {
                    val fill = (tab.background as android.graphics.drawable.GradientDrawable).color!!.defaultColor
                    assertEquals(if (tab.isSelected) palette.control else 0,fill)
                }
                assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(tab.currentTextColor,palette.control) >= 4.5)
            }
        }
        val cards = a.findViewById<LinearLayout>(R.id.preset_card_list)
        assertTrue(cards.getChildAt(0).background is android.graphics.drawable.GradientDrawable)
        fun apply(index:Int) {
            val card = cards.getChildAt(index) as LinearLayout
            (card.getChildAt(card.childCount-1) as LinearLayout).getChildAt(0).performClick()
        }
        val forest = PresetCatalog.themePresets().single { it.name == "Forest" }.theme
        KeyboardThemeStore.save(a, forest)
        a.getSharedPreferences("driftkey_theme_prefs",0).edit().putBoolean("wrath_live_takeover",true).apply()
        KeyboardPrefs.setFireTrail(a,true)
        tab("layout").performClick()
        apply(0)
        assertEquals(forest, KeyboardThemeStore.load(a))
        assertTrue(KeyboardPrefs.fireTrail(a))
        tab("user").performClick()
        assertTrue(tab("user").isSelected)
        tab("theme").performClick()
        assertTrue(tab("system").isSelected)
        val layout = KeyboardPrefs.exportLayoutJson(a).toString()
        assertEquals(PresetCatalog.themePresets().size, cards.childCount)
        assertEquals(0, a.resources.getIdentifier("btn_wrath_live", "id", a.packageName))
        apply(0)
        assertEquals(PresetCatalog.themePresets().first().theme.id, KeyboardThemeStore.load(a).id)
        assertEquals(layout,KeyboardPrefs.exportLayoutJson(a).toString())
        tab("user").performClick()
        assertEquals("Save current theme",a.findViewById<TextView>(R.id.btn_save_user_preset).text.toString())
        tab("layout").performClick()
        assertTrue(tab("user").isSelected)
        assertEquals("Save current layout",a.findViewById<TextView>(R.id.btn_save_user_preset).text.toString())
        host.pause().stop().destroy()
    }
}