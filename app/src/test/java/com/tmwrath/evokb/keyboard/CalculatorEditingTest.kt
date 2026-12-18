package com.tmwrath.evokb.keyboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View.MeasureSpec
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
class CalculatorEditingTest {
    @Test fun tapAndCorrectWithoutLosingSuffix() {
        val v = KeyboardView(RuntimeEnvironment.getApplication())
        v.measure(MeasureSpec.makeMeasureSpec(420,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(460,MeasureSpec.EXACTLY))
        v.layout(0,0,420,460)
        val canvas = Canvas(Bitmap.createBitmap(420,460,Bitmap.Config.ARGB_8888))
        v.openCalculatorPanel(); v.draw(canvas)
        fun get(name: String) = v.javaClass.getDeclaredField(name).apply { isAccessible=true }.get(v)
        fun press(x: Float,y: Float, end: Float = x) {
            for (action in listOf(0,2,1)) {
                val e=MotionEvent.obtain(0L,if(action==0) 0L else 50L,action,if(action==0) x else end,y,0)
                v.onTouchEvent(e);e.recycle()
            }
            v.draw(canvas)
        }
        fun key(name: String) {
            val r=(get("calculatorButtonRects") as Map<String,RectF>).getValue(name)
            press(r.centerX(),r.centerY())
        }
        fun type(s:String) = s.forEach { key(it.toString()) }
        fun expression() = get("calculatorExpression").toString()
        type("2+45"); press(20f,20f); key("⌫"); assertEquals("2+45",expression())
        key("1"); assertEquals("12+45",expression())
        val offsets = get("calculatorOffsets") as FloatArray
        press((get("calculatorOrigin") as Float)+offsets[4],20f)
        key("⌫");key("3"); assertEquals("12+35",expression()); assertEquals("47",get("calculatorResult"))
        press(419f,20f);key("0");assertEquals("12+350",expression())
        key("C");assertEquals("",expression());assertEquals("",get("calculatorResult"))
        val long = "1+".repeat(20)+"1";type(long)
        repeat(3) { press(20f,20f,399f) }
        press(4f,20f);key("2");assertEquals("2$long",expression())
    }
}
