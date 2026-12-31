package com.tmwrath.evokb

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import com.tmwrath.evokb.keyboard.KeyboardView
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.io.IOException
import java.time.Duration
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

/** A disposable editor connection; the platform binding is supplied here, not the IME's key/worker/tap logic. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StandaloneSuggestionStripTest {
    private lateinit var ime: DriftKeyIME
    private lateinit var view: KeyboardView
    private lateinit var field: EditText
    private lateinit var worker: ExecutorService
    private val info = EditorInfo()

    @Before fun bind() {
        ime = Robolectric.buildService(DriftKeyIME::class.java).get()
        field = EditText(ime).apply { inputType = 0x224001; isFocusableInTouchMode = true; requestFocus() }
        val connection = requireNotNull(field.onCreateInputConnection(info))
        info.inputType = 0x224001
        ReflectionHelpers.setField(ime, "mInputEditorInfo", info)
        ReflectionHelpers.setField(ime, "mStartedInputConnection", connection)
        ReflectionHelpers.setField(ime, "mInputConnection", connection)
        KeyboardPrefs.setSuggestionBarEnabled(ime, true) // Sandbox only; production default and phone untouched.
        view = KeyboardView(ime).apply {
            keyListener = ime
            suggestionBarEnabled = true
            measure(MeasureSpec.makeMeasureSpec(880, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
            layout(0, 0, measuredWidth, measuredHeight)
        }
        ReflectionHelpers.setField(ime, "keyboardView", view)
        ReflectionHelpers.setField(ime, "suggestionViewActive", true)
        worker = ReflectionHelpers.getField(ime, "suggestionExecutor")
    }

    @Test fun spaceUndoDoesNotTeachEitherSpelling() {
        KeyboardPrefs.setAutocorrectEnabled(ime, true)
        KeyboardPrefs.setSentenceCapitalizationEnabled(ime, false)
        ReflectionHelpers.setField(ime, "inputContextValid", true)
        for (key in "teh ") ime.onKey(key)
        assertEquals("the ", field.text.toString())
        ime.onFixLastCorrectionRequested()
        assertEquals("teh", field.text.toString().trim())
        assertTrue(KeyboardPrefs.getLearnedUserWords(ime).isEmpty())
    }

    @Test fun pauseAndResetAreIsolatedFromExplicitWords() {
        KeyboardPrefs.addCustomDictionaryEntry(ime, "EvoKB")
        UserPhraseStore.addEntry(ime, "My phrase")
        KeyboardPrefs.recordLearnedUserWord(ime, "something")
        KeyboardPrefs.savePersonalLearning(ime, PersonalLearningEngine.recordRejection(
            PersonalLearningEngine.LearningData(), "teh", "the"))
        KeyboardPrefs.setAdaptiveLearning(ime, false)
        KeyboardPrefs.recordLearnedUserWord(ime, "mistake")
        assertTrue(KeyboardPrefs.getLearnedUserWords(ime).isEmpty())
        assertTrue(KeyboardPrefs.getPersonalLearning(ime).rejected.isEmpty())
        assertEquals(mapOf("something" to 1), KeyboardPrefs.storedWords(ime))
        KeyboardPrefs.resetAdaptiveLearning(ime)
        assertFalse(KeyboardPrefs.adaptiveLearning(ime))
        KeyboardPrefs.setAdaptiveLearning(ime, true)
        assertTrue(KeyboardPrefs.getLearnedUserWords(ime).isEmpty())
        assertTrue(KeyboardPrefs.getPersonalLearning(ime).rejected.isEmpty())
        assertTrue(KeyboardPrefs.getCustomDictionaryEntries(ime).any { it.equals("EvoKB", true) })
        assertTrue("My phrase" in UserPhraseStore.getEntries(ime))
    }

    @After fun close() { worker.shutdownNow() }

    private fun tap(p: PointF) {
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(now, now, action, p.x, p.y, 0)
            try { assertTrue(view.dispatchTouchEvent(event)) } finally { event.recycle() }
        }
    }

    private fun typeAndDraw(word: String = "juat"): Map<String, PointF> {
        for (key in word) tap(requireNotNull(view.getKeyVisualCenter(key)))
        assertEquals(word, field.text.toString())
        return finishRow()
    }

    private fun finishRow(): Map<String, PointF> {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        worker.submit {}.get(30, TimeUnit.SECONDS)
        shadowOf(Looper.getMainLooper()).idle()
        val drawn = linkedMapOf<String, PointF>()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(object : Canvas(bitmap) {
            override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
                super.drawText(text, x, y, paint)
                if (text in view.suggestions) drawn[text] = PointF(x, y)
            }
        })
        return drawn
    }

    @Test fun repeatedImplicitTypoStillOffersTappableSpelling() {
        repeat(4) { KeyboardPrefs.recordLearnedUserWord(ime, "juat") }
        ReflectionHelpers.setField(ime, "learnedUserWords", KeyboardPrefs.getLearnedUserWords(ime))
        assertTrue("missing production assets", "english_suggestions.txt" in ime.assets.list("").orEmpty())
        val drawn = typeAndDraw()
        assertEquals("drawn=${drawn.keys}; strip=${view.suggestions}", "just", drawn.keys.firstOrNull())
        tap(drawn.getValue("just"))
        assertEquals("just", field.text.toString()) // Proofread edit, not a completion with a space.
    }

    @Test fun coldLexiconFailureStillOffersTappableSpelling() {
        ReflectionHelpers.setField(ime, "proofreadSuggestionBridge\$delegate", lazy { throw IOException("fixture") })
        val drawn = typeAndDraw()
        assertEquals("drawn=${drawn.keys}; strip=${view.suggestions}", "just", drawn.keys.firstOrNull())
        tap(drawn.getValue("just"))
        assertEquals("just", field.text.toString())
    }

    @Test fun explicitDictionaryEditsTakeEffectEvenAfterTheTrieIsWarm() {
        assertTrue("just" in typeAndDraw())
        fun reloadDictionary(): Set<String> {
            ReflectionHelpers.callInstanceMethod<Unit>(ime, "applyKeyboardPrefs")
            ReflectionHelpers.callInstanceMethod<Unit>(ime, "refreshSuggestionBar")
            return finishRow().keys
        }
        KeyboardPrefs.addCustomDictionaryEntry(ime, "JUAT")
        assertEquals(setOf("Juat"), reloadDictionary()) // Capitalization only; spelling is protected.
        KeyboardPrefs.setCustomDictionaryEntries(ime, emptyList())
        UserPhraseStore.addEntry(ime, "Juat")
        assertEquals(setOf("Juat"), reloadDictionary())
        UserPhraseStore.removeEntry(ime, "Juat")
        assertTrue("just" in reloadDictionary())
    }

    @Test fun rejectedCorrectionIsNotResurrectedDuringColdFailure() {
        ReflectionHelpers.setField(ime, "proofreadSuggestionBridge\$delegate", lazy { throw IOException("fixture") })
        val rejected = PersonalLearningEngine.recordRejection(PersonalLearningEngine.LearningData(), "juat", "just")
        ReflectionHelpers.setField(ime, "personalLearningData", rejected)
        assertFalse("just" in typeAndDraw())
    }

    @Test fun ordinaryTrustedWordStillSuppressesFuzzySpelling() {
        ReflectionHelpers.setField(ime, "learnedUserWords", mapOf("juxtt" to 8))
        assertEquals(setOf("Juxtt"), typeAndDraw("juxtt").keys)
    }

    @Test fun noLearningFlagOnSameInputTypePreventsWorkerFromReadingTheEditor() {
        info.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        var opened = false
        ReflectionHelpers.setField(ime, "proofreadSuggestionBridge\$delegate", lazy { opened = true; error("private") })
        assertTrue(typeAndDraw().isEmpty())
        assertFalse(opened)
    }
}
