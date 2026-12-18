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
@Config(sdk = [35], qualifiers = "mdpi")
class EmojiRoutingTest {
    @Test fun searchNeverTypesIntoEditor() {
        val view = KeyboardView(RuntimeEnvironment.getApplication())
        val sent = mutableListOf<String>()
        view.keyListener = object : KeyboardView.KeyListener {
            override fun onKey(key: Char): Boolean { sent.add(key.toString()); return true }
            override fun onEmojiSelected(emoji: String) { sent.add(emoji) }
        }
        view.measure(MeasureSpec.makeMeasureSpec(420, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
        view.layout(0,0,view.measuredWidth,view.measuredHeight)
        val canvas = Canvas(Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888))
        fun field(name: String) = view.javaClass.getDeclaredField(name).apply { isAccessible = true }
        fun value(name: String) = field(name).get(view)
        fun targets(name: String = "emojiSearchTargets") = value(name) as Map<String,RectF>
        fun tap(r: RectF) {
            val t = SystemClock.uptimeMillis()
            for (a in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val ev = MotionEvent.obtain(t,t+a*30L,a,r.centerX(),r.centerY(),0)
                view.onTouchEvent(ev); ev.recycle()
            }
            view.draw(canvas)
        }
        fun key(k: String) = tap(targets().getValue(k))
        view.draw(canvas)
        field("emojiPanelOpen").setBoolean(view,true); view.invalidate(); view.draw(canvas)
        key("field"); key("delete"); key(" "); key("delete")
        for (ch in "heart") key(ch.toString())
        key("done")
        val editor = value("emojiEditor") as EmojiEditor
        org.junit.Assert.assertEquals("heart",editor.text)
        assertTrue(sent.isEmpty()); assertTrue("h" !in targets())
        val result = targets("emojiPanelRects").keys.first()
        repeat(2) { tap(targets("emojiPanelRects").getValue(result)) }
        org.junit.Assert.assertEquals(listOf(result,result),sent)
        key("field"); key("hide"); org.junit.Assert.assertEquals("heart",editor.text)
        key("clear"); assertTrue(editor.text.isEmpty())
        key("field"); key("a"); view.resetToLetters(); view.draw(canvas)
        assertTrue(editor.text.isEmpty()); assertTrue(targets().isEmpty())
        tap(view.getKeyBoundsSnapshot().getValue('b'))
        org.junit.Assert.assertEquals("b",sent.last().lowercase())
    }
}
