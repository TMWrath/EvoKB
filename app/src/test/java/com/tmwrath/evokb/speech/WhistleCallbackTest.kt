package com.tmwrath.evokb.speech

import android.os.Looper
import android.webkit.WebView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class WhistleCallbackTest {
    @Test fun detachedWebViewBridgeUsesEngineHandlerAndDropsRetiredCallbacks() {
        val events = mutableListOf<String>()
        val engine = WhistleSpeechEngine(RuntimeEnvironment.getApplication(), object : SpeechEngine.Listener {
            override fun onResult(transcript: String) { events += transcript }
            override fun onError(code: Int) { events += "error:$code" }
        })
        // Exercise the registered JS interface, not a second implementation. Prepare the
        // offline page and open a session without starting AudioRecord on the host.
        val cls = engine.javaClass
        cls.getDeclaredMethod("prepare").apply { isAccessible = true }.invoke(engine)
        val view = cls.getDeclaredField("view").apply { isAccessible = true }.get(engine) as WebView
        val session = cls.getDeclaredField("session").apply { isAccessible = true }.get(engine) as LocalSpeechSession
        val bridge = shadowOf(view).getJavascriptInterface("EvoSpeech")
        val result = bridge.javaClass.getDeclaredMethod("result", Int::class.javaPrimitiveType, String::class.java)
            .apply { isAccessible = true }
        val failure = bridge.javaClass.getDeclaredMethod("failure", Int::class.javaPrimitiveType, String::class.java)
            .apply { isAccessible = true }
        try {
            val old = session.start()
            result.invoke(bridge, old, "retired")
            session.cancel()
            val current = session.start()
            failure.invoke(bridge, old, "OTHER")
            result.invoke(bridge, current, "fixture")
            result.invoke(bridge, current, "duplicate")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf("fixture"), events)
            val next = session.start()
            failure.invoke(bridge, next, "OTHER")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf("fixture", "error:5"), events)
        } finally {
            engine.cancel()
        }
    }
}
