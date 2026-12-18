package com.tmwrath.evokb.keyboard

import android.view.MotionEvent.ACTION_CANCEL
import android.view.MotionEvent.ACTION_DOWN
import android.view.MotionEvent.ACTION_MOVE
import android.view.MotionEvent.ACTION_POINTER_DOWN
import android.view.MotionEvent.ACTION_POINTER_UP
import android.view.MotionEvent.ACTION_UP
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTouchIntentTest {
    @Test fun driftAtThreeKeyJunctionIsNotASwipeEvenWhenTotalTravelIsLong() {
        val intent = SwipeIntent(0f, 0f, 't', 40f, 8f)
        var path = 0f
        var lastX = 0f
        var lastY = 0f
        val letters = mutableSetOf('t')
        repeat(90) { i ->
            val x = listOf(0f, 5f, -4f)[i % 3]
            val y = listOf(0f, 3f, 5f)[i % 3]
            val letter = "tgy"[i % 3]
            intent.sample(x, y, letter)
            letters.add(letter)
            path += hypot(x - lastX, y - lastY)
            lastX = x
            lastY = y
        }
        assertTrue(path > 120f)
        assertFalse(intent.active)
        assertFalse(intent.canCapture(90, letters.size, 450L, path, 1f))
    }

    @Test fun intentUsesBothPhysicalSlopAndKeySize() {
        val small = SwipeIntent(100f, 200f, 'q', 10f, 12f)
        small.sample(118f, 200f, 'w')
        assertFalse(small.active)
        small.sample(124f, 200f, 'w')
        assertTrue(small.active)
        val large = SwipeIntent(100f, 200f, 'q', 60f, 8f)
        large.sample(130f, 200f, 'w')
        assertFalse(large.active)
        large.sample(180f, 200f, null)
        assertFalse(large.active)
    }

    @Test fun deliberateSwipeCanReturnToStartAndStillNeedsExistingCaptureEvidence() {
        val intent = SwipeIntent(0f, 0f, 'a', 40f, 8f)
        intent.sample(40f, 0f, 's')
        intent.sample(80f, 0f, 'd')
        intent.sample(0f, 0f, 'a')
        assertTrue(intent.canCapture(4, 3, 150L, 160f, 1f))
        assertFalse(intent.canCapture(4, 2, 150L, 160f, 1f))
        assertFalse(intent.canCapture(4, 3, 90L, 160f, 1f))
        assertFalse(intent.canCapture(4, 3, 150L, 160f, 2f))
    }

    private class Contacts {
        val router = KeyPointerRouter()
        val events = mutableListOf<Pair<Int, Int>>()
        fun send(action: Int, id: Int, rollover: Boolean = true) {
            router.route(action, id, rollover) { owner, routed -> events.add(owner to routed) }
        }
    }

    @Test fun rolledKeysFinishInDownOrderRegardlessOfLiftOrder() {
        for (oldLiftsFirst in listOf(true, false)) {
            val contacts = Contacts()
            with(contacts) {
                send(ACTION_DOWN, 7)
                send(ACTION_POINTER_DOWN, 2)
                assertTrue(router.overlapped)
                // The owner isn't index zero: MOVE's action index still refers to the old finger.
                send(ACTION_MOVE, 7)
                send(ACTION_POINTER_UP, if (oldLiftsFirst) 7 else 2)
                send(ACTION_MOVE, if (oldLiftsFirst) 2 else 7)
                send(ACTION_UP, if (oldLiftsFirst) 2 else 7)
                val beforeLift = listOf(7 to ACTION_DOWN, 7 to ACTION_UP, 2 to ACTION_DOWN, 2 to ACTION_MOVE)
                val extraMoves = if (oldLiftsFirst) listOf(2 to ACTION_MOVE) else emptyList()
                assertEquals(beforeLift + extraMoves + (2 to ACTION_UP), events)
                assertFalse(router.overlapped)
            }
        }
    }

    @Test fun cancelDoesNotBecomeATapOrPoisonTheNextSwipe() {
        with(Contacts()) {
            send(ACTION_DOWN, 3)
            send(ACTION_POINTER_DOWN, 9)
            send(ACTION_CANCEL, 3)
            send(ACTION_MOVE, 9)
            send(ACTION_DOWN, 9)
            assertFalse(router.overlapped)
            send(ACTION_UP, 9)
            assertEquals(listOf(3 to ACTION_DOWN, 3 to ACTION_UP, 9 to ACTION_DOWN,
                9 to ACTION_CANCEL, 9 to ACTION_DOWN, 9 to ACTION_UP), events)
        }
    }

    @Test fun secondaryFingerCannotTakeOverAPanelOrHold() {
        with(Contacts()) {
            send(ACTION_DOWN, 6)
            send(ACTION_POINTER_DOWN, 8, rollover = false)
            send(ACTION_MOVE, 8)
            send(ACTION_POINTER_UP, 6)
            send(ACTION_MOVE, 8)
            send(ACTION_UP, 8)
            assertEquals(listOf(6 to ACTION_DOWN, 6 to ACTION_MOVE, 6 to ACTION_UP), events)
        }
    }
}
