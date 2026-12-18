package com.tmwrath.evokb.keyboard

import android.graphics.PointF
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, qualifiers = "mdpi")
class KeyboardViewMotionTest {
    private lateinit var view: KeyboardView
    private val callbacks = mutableListOf<String>()
    private var clock = 1L
    private var downTime = 1L

    @Before fun setUp() {
        view = KeyboardView(RuntimeEnvironment.getApplication())
        view.keyListener = object : KeyboardView.KeyListener {
            override fun onKey(key: Char) = callbacks.add("key:$key")
        }
        view.onGestureCapture = { callbacks.add("swipe:${it.lettersVisited.joinToString("")}") }
        view.gestureTypingEnabled = true
        view.holdLettersForSymbolsEnabled = false
        view.boardSymbolGesturesEnabled = false
        view.layout(0, 0, 1000, 540)
    }

    private fun center(k: Char) = requireNotNull(view.getKeyVisualCenter(k))
    private fun motion(action: Int, vararg contacts: Pair<Int, PointF>, delta: Long = 20, flags: Int = 0,
                       batch: MotionEvent.() -> Unit = {}) {
        clock += delta
        if (action == ACTION_DOWN) downTime = clock
        val ids = Array(contacts.size) { i -> PointerProperties().apply {
            id = contacts[i].first
            toolType = TOOL_TYPE_FINGER
        } }
        val coords = Array(contacts.size) { i -> PointerCoords().apply {
            x = contacts[i].second.x
            y = contacts[i].second.y
            pressure = 1f
            size = 1f
        } }
        val event = MotionEvent.obtain(downTime, clock, action, ids.size, ids, coords, 0, 0, 1f, 1f,
            0, 0, InputDevice.SOURCE_TOUCHSCREEN, flags)
        try {
            event.batch()
            assertTrue(view.dispatchTouchEvent(event))
        } finally {
            event.recycle()
        }
    }

    private fun one(action: Int, k: Char, delta: Long = 20) = motion(action, 7 to center(k), delta = delta)

    @Test fun tapAndNeighborLiftCommitOnlyDownKeys() {
        one(ACTION_DOWN, 'a')
        one(ACTION_UP, 'a')
        one(ACTION_DOWN, 's')
        assertEquals(listOf("key:a"), callbacks)
        one(ACTION_UP, 'd')
        assertEquals(listOf("key:a", "key:s"), callbacks)
    }

    @Test fun accumulatedJitterAcrossThreeKeysStillCommitsFirstKey() {
        val bounds = view.getKeyBoundsSnapshot()
        val t = bounds.getValue('t')
        val y = bounds.getValue('y')
        val g = bounds.getValue('g')
        val first = PointF(t.right - 1, t.bottom - 1)
        val second = PointF(y.left + 1, y.bottom - 1)
        val third = PointF((first.x + second.x) / 2, g.top + 1)
        assertTrue(g.contains(third.x, third.y))
        motion(ACTION_DOWN, 7 to first)
        repeat(20) {
            for (point in listOf(second, third, first)) motion(ACTION_MOVE, 7 to point, delta = 3)
        }
        motion(ACTION_UP, 7 to third)
        assertEquals(listOf("key:t"), callbacks)
    }

    @Test fun deliberateSwipeReturnsToStartWithoutCommittingTap() {
        one(ACTION_DOWN, 's')
        one(ACTION_MOVE, 'd', 80)
        one(ACTION_MOVE, 'f', 80)
        one(ACTION_UP, 's')
        assertEquals(listOf("swipe:sdfs"), callbacks)
    }

    @Test fun canceledSwipeIsSilentAndNextSwipeUsesBatchedMoveHistory() {
        one(ACTION_DOWN, 'a')
        one(ACTION_MOVE, 's', 80)
        one(ACTION_MOVE, 'd', 80)
        one(ACTION_CANCEL, 'd')
        assertTrue(callbacks.isEmpty())
        one(ACTION_DOWN, 's')
        motion(ACTION_MOVE, 7 to center('d'), delta = 80) {
            clock += 80
            val f = center('f')
            addBatch(clock, f.x, f.y, 1f, 1f, 0)
            assertEquals(1, historySize)
        }
        one(ACTION_UP, 's')
        assertEquals(listOf("swipe:sdfs"), callbacks)
    }

    private fun rollover(oldFirst: Boolean) {
        one(ACTION_DOWN, 'e')
        motion(ACTION_POINTER_DOWN or (1 shl ACTION_POINTER_INDEX_SHIFT), 7 to center('e'), 2 to center('o'))
        motion(ACTION_MOVE, 7 to center('r'), 2 to center('p'))
        val lift = if (oldFirst) 0 else 1
        motion(ACTION_POINTER_UP or (lift shl ACTION_POINTER_INDEX_SHIFT), 7 to center('r'), 2 to center('p'))
        motion(ACTION_UP, if (oldFirst) 2 to center('p') else 7 to center('r'))
        assertEquals(listOf("key:e", "key:o"), callbacks)
    }

    @Test fun rolloverOldFingerLiftsFirst() = rollover(true)
    @Test fun rolloverNewFingerLiftsFirst() = rollover(false)

    @Test fun flaggedUpDoesNotCommitTheCanceledTouch() {
        one(ACTION_DOWN, 'a')
        motion(ACTION_UP, 7 to center('a'), flags = FLAG_CANCELED)
        assertTrue(callbacks.isEmpty())
    }

    @Test fun gestureOffCommitsOnceOnDown() {
        view.gestureTypingEnabled = false
        one(ACTION_DOWN, 'k')
        assertEquals(listOf("key:k"), callbacks)
        one(ACTION_UP, 'k')
        assertEquals(listOf("key:k"), callbacks)
    }
}
