// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions

import kotlin.math.abs

/**
 * Turns the moves of one touch into horizontal swipe steps, like the horizontal space bar swipe.
 *
 * A touch becomes a swipe once it moved more than [touchSlop] sideways, more than twice as far sideways as vertically,
 * and the [target] allows it. From then on every [stepWidth] of horizontal movement, counted from where the touch went
 * down, is a step. Steps the target refuses stay pending, and the remainder of a step carries over to the next move.
 */
class HorizontalSwipeRecognizer(private val touchSlop: Float, private val stepWidth: Float, private val target: Target) {

    interface Target {
        /** Whether a touch may become a swipe now. */
        fun canStartSwipe(): Boolean
        /** Whether only the first step of a swipe is performed. */
        fun isOneShotSwipe(): Boolean
        /** Performs [steps] steps, negative to the left. @return whether they were performed */
        fun onSwipeSteps(steps: Int): Boolean
        fun onSwipeEnd()
    }

    var isSwiping = false
        private set

    private var downX = 0f
    private var downY = 0f
    private var stepStartX = 0f
    private var oneShotDone = false

    fun onDown(x: Float, y: Float) {
        downX = x
        downY = y
        stepStartX = x
        isSwiping = false
        oneShotDone = false
    }

    /** @return whether the touch is a swipe (now) */
    fun onMove(x: Float, y: Float): Boolean {
        if (!isSwiping) {
            val dx = abs(x - downX)
            if (dx <= touchSlop || dx <= MIN_HORIZONTAL_TO_VERTICAL_RATIO * abs(y - downY) || !target.canStartSwipe())
                return false
            isSwiping = true
        }
        if (oneShotDone) return true
        val steps = ((x - stepStartX) / stepWidth).toInt()
        if (steps == 0) return true
        if (target.onSwipeSteps(steps))
            stepStartX += steps * stepWidth
        oneShotDone = target.isOneShotSwipe()
        return true
    }

    /** Ends the touch, also for a cancelled touch. @return whether the touch was a swipe */
    fun onUp(): Boolean {
        if (!isSwiping) return false
        isSwiping = false
        target.onSwipeEnd()
        return true
    }

    companion object {
        /** A touch only becomes a swipe while it moved more than this many times as far sideways as vertically. */
        private const val MIN_HORIZONTAL_TO_VERTICAL_RATIO = 2
    }
}
