// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HorizontalSwipeRecognizerTest {
    private class FakeTarget : HorizontalSwipeRecognizer.Target {
        var canStart = true
        var oneShot = false
        var acceptSteps = true
        val steps = mutableListOf<Int>()
        var ends = 0
        override fun canStartSwipe() = canStart
        override fun isOneShotSwipe() = oneShot
        override fun onSwipeSteps(steps: Int): Boolean {
            this.steps.add(steps)
            return acceptSteps
        }
        override fun onSwipeEnd() { ends++ }
    }

    private val target = FakeTarget()
    // touch slop 8, step 10, touch goes down at (100, 50)
    private val recognizer = HorizontalSwipeRecognizer(8f, 10f, target).apply { onDown(100f, 50f) }

    @Test fun moveWithinTouchSlopIsNoSwipe() {
        assertFalse(recognizer.onMove(108f, 50f))
        assertFalse(recognizer.onUp())
        assertEquals(emptyList(), target.steps)
        assertEquals(0, target.ends)
    }

    @Test fun moveBeyondTouchSlopIsSwipe() {
        assertTrue(recognizer.onMove(109f, 50f))
        assertTrue(recognizer.isSwiping)
    }

    @Test fun horizontalMustBeMoreThanTwiceVertical() {
        assertFalse(recognizer.onMove(120f, 60f)) // exactly twice
        assertTrue(recognizer.onMove(121f, 60f))
    }

    @Test fun mostlyVerticalMoveNeverBecomesSwipe() {
        assertFalse(recognizer.onMove(110f, 20f))
        assertFalse(recognizer.onMove(130f, 0f))
        assertEquals(emptyList(), target.steps)
    }

    @Test fun noSwipeWhenTargetDoesNotAllowIt() {
        target.canStart = false
        assertFalse(recognizer.onMove(140f, 50f))
        assertFalse(recognizer.onUp())
        assertEquals(emptyList(), target.steps)
    }

    @Test fun stepsAreCountedFromTheDownPosition() {
        recognizer.onMove(135f, 50f)
        assertEquals(listOf(3), target.steps)
    }

    @Test fun swipeToTheLeftGivesNegativeSteps() {
        recognizer.onMove(79f, 50f)
        assertEquals(listOf(-2), target.steps)
    }

    @Test fun remainderOfAStepCarriesOver() {
        recognizer.onMove(115f, 50f) // 1 step, 5 left over
        recognizer.onMove(124f, 50f) // 14 from the last step: 1 more
        recognizer.onMove(129f, 50f) // 19 from the last step: nothing new
        recognizer.onMove(130f, 50f)
        assertEquals(listOf(1, 1, 1), target.steps)
    }

    @Test fun refusedStepsStayPending() {
        target.acceptSteps = false
        recognizer.onMove(115f, 50f)
        target.acceptSteps = true
        recognizer.onMove(125f, 50f)
        recognizer.onMove(131f, 50f)
        assertEquals(listOf(1, 2, 1), target.steps)
    }

    @Test fun verticalMovementDuringSwipeKeepsSwiping() {
        recognizer.onMove(115f, 50f)
        assertTrue(recognizer.onMove(135f, 90f))
        assertEquals(listOf(1, 2), target.steps)
    }

    @Test fun oneShotSwipeFiresOnce() {
        target.oneShot = true
        recognizer.onMove(115f, 50f)
        recognizer.onMove(145f, 50f)
        recognizer.onMove(55f, 50f)
        assertTrue(recognizer.isSwiping)
        assertEquals(listOf(1), target.steps)
    }

    @Test fun upEndsTheSwipeOnce() {
        recognizer.onMove(115f, 50f)
        assertTrue(recognizer.onUp())
        assertFalse(recognizer.isSwiping)
        assertEquals(1, target.ends)
        assertFalse(recognizer.onUp())
        assertEquals(1, target.ends)
    }

    @Test fun newTouchStartsFresh() {
        target.oneShot = true
        recognizer.onMove(115f, 50f)
        recognizer.onUp()
        recognizer.onDown(200f, 50f)
        assertFalse(recognizer.onMove(205f, 50f))
        recognizer.onMove(189f, 50f)
        assertEquals(listOf(1, -1), target.steps)
    }
}
