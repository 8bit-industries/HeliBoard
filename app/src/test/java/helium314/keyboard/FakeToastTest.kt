// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard

import android.os.Looper
import android.view.ViewGroup
import android.widget.TextView
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals

/** The in-keyboard messages shown by [KeyboardSwitcher.showToast] on Android 13 and later. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [
    ShadowInputMethodService::class,
    ShadowLooper::class,
])
class FakeToastTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private val keyboardSwitcher = KeyboardSwitcher.getInstance()
    private val inputView = keyboardSwitcher.onCreateInputView(latinIME, true) as ViewGroup

    init {
        keyboardSwitcher.reloadMainKeyboard()
    }

    private val stack get() = inputView.findViewById<ViewGroup>(R.id.fake_toast_stack)

    private fun shownTexts() = (0 until stack.childCount).map { (stack.getChildAt(it) as TextView).text.toString() }

    @Test fun twoMessagesGiveTwoViewsNewerBelowOlder() {
        keyboardSwitcher.showToast("first", true)
        keyboardSwitcher.showToast("second", true)
        assertEquals(listOf("first", "second"), shownTexts())
    }

    @Test fun aFourthMessageRemovesTheOldest() {
        keyboardSwitcher.showToast("first", true)
        keyboardSwitcher.showToast("second", true)
        keyboardSwitcher.showToast("third", true)
        keyboardSwitcher.showToast("fourth", true)
        assertEquals(listOf("second", "third", "fourth"), shownTexts())
    }

    @Test fun aMessageDisappearsAfterItsOwnTimeAndTheOthersStay() {
        keyboardSwitcher.showToast("brief", true) // 2 s
        idle(1000)
        keyboardSwitcher.showToast("long", false) // 3.5 s
        idle(1500)
        assertEquals(listOf("long"), shownTexts())
        idle(1500)
        assertEquals(listOf("long"), shownTexts())
        idle(1000)
        assertEquals(emptyList(), shownTexts())
    }

    private fun idle(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
}
