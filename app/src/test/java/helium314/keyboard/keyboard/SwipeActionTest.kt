// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import helium314.keyboard.keyboard.KeyboardActionListener.SwipeAction
import kotlin.test.Test
import kotlin.test.assertEquals

class SwipeActionTest {
    @Test fun oneShotActions() {
        val oneShot = SwipeAction.entries.filter { it.isOneShot }
        assertEquals(listOf(SwipeAction.NONE, SwipeAction.TOGGLE_NUMPAD, SwipeAction.TOGGLE_DPAD, SwipeAction.HIDE_KEYBOARD), oneShot)
    }
}
