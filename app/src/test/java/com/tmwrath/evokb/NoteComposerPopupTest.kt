package com.tmwrath.evokb

import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteComposerPopupTest {
    @Test fun tapBothFieldsIncludingBlankSpaceAndEditInPlace() {
        val context = RuntimeEnvironment.getApplication()
        var saved = "" to ""
        val popup = NoteComposerPopup(context, View(context), { t,b -> saved = t to b }, {})
        fun view(name: String) = popup.javaClass.getDeclaredField(name).apply { isAccessible=true }.get(popup) as TextView
        val title = view("titleView")
        val body = view("bodyView")
        fun tap(v: TextView, offset: Int? = null) {
            val exact = View.MeasureSpec.EXACTLY
            v.measure(View.MeasureSpec.makeMeasureSpec(360,exact),View.MeasureSpec.makeMeasureSpec(100,exact))
            v.layout(0,0,360,100)
            val x = if (offset == null) 310f else v.totalPaddingLeft + v.layout.getPrimaryHorizontal(offset)
            val y = if (offset == null) 85f else v.totalPaddingTop + 5f
            for (action in listOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP)) {
                val e = MotionEvent.obtain(0,action*40L,action,x,y,0)
                v.dispatchTouchEvent(e);e.recycle()
            }
            assertFalse(v.isFocused)
        }
        popup.appendString("Ttle")
        tap(body); popup.appendString("Ac"); popup.newline(); popup.appendString("😀"); popup.backspace()
        tap(title,1); popup.append('i')
        tap(body,1); popup.append('b')
        popup.javaClass.getDeclaredMethod("saveAndClose").apply { isAccessible=true }.invoke(popup)
        assertEquals("Title" to "Abc\n", saved)
    }
}
