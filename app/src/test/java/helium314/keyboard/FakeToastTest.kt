// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard

import android.graphics.Matrix
import android.graphics.RectF
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.CursorAnchorInfo
import android.view.inputmethod.EditorBoundsInfo
import android.view.inputmethod.EditorInfo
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
import kotlin.test.assertTrue

/** The in-keyboard messages shown by [KeyboardSwitcher.showToast] on Android 13 and later. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [
    ShadowInputMethodService::class,
    ShadowLooper::class,
])
class FakeToastTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private val keyboardSwitcher = KeyboardSwitcher.getInstance()
    private var inputView = keyboardSwitcher.onCreateInputView(latinIME, true) as ViewGroup

    init {
        keyboardSwitcher.reloadMainKeyboard()
        // KeyboardSwitcher is a singleton and keeps the field position of the previous test across input views
        keyboardSwitcher.onCursorAnchorInfo(null)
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

    @Test fun withoutAFieldPositionTheStackStartsAboveTheKeyboard() {
        layOut()
        keyboardSwitcher.showToast("first", true)
        layOut()
        assertTrue(keyboardFrame.height > 0, "keyboard frame is not laid out")
        assertEquals(keyboardFrame.top - dp(12), stackBottom())
    }

    @Test fun theStackFollowsAReportedField() {
        layOut()
        latinIME.onUpdateCursorAnchorInfo(fieldAt(top = 1500f))
        keyboardSwitcher.showToast("first", true)
        layOut()
        assertEquals(1500 - dp(12), stackBottom())
    }

    @Test fun aFieldTooFarUpFallsBackToAboveTheKeyboard() {
        layOut()
        // 1600 px of 2400 from the bottom, above 60 %
        latinIME.onUpdateCursorAnchorInfo(fieldAt(top = 800f))
        keyboardSwitcher.showToast("first", true)
        layOut()
        assertEquals(keyboardFrame.top - dp(12), stackBottom())
    }

    @Test fun withOnlyTheCursorReportedTheFieldStartsAboveTheCursorLine() {
        layOut()
        latinIME.onUpdateCursorAnchorInfo(CursorAnchorInfo.Builder()
            .setMatrix(Matrix())
            .setInsertionMarkerLocation(10f, 1600f, 1640f, 1650f, 0)
            .build())
        keyboardSwitcher.showToast("first", true)
        layOut()
        assertEquals(1600 - dp(12) - dp(12), stackBottom())
    }

    @Test fun aReportArrivingWhileAMessageShowsMovesTheStack() {
        layOut()
        keyboardSwitcher.showToast("first", true)
        layOut()
        latinIME.onUpdateCursorAnchorInfo(fieldAt(top = 1500f))
        assertEquals(1500 - dp(12), stackBottom())
    }

    @Test fun aNewTextFieldInvalidatesTheOldPosition() {
        layOut()
        latinIME.onUpdateCursorAnchorInfo(fieldAt(top = 1500f))
        keyboardSwitcher.showToast("first", true)
        layOut()
        latinIME.onStartInput(EditorInfo(), false)
        assertEquals(keyboardFrame.top - dp(12), stackBottom())
    }

    @Test fun aNewInputViewWhileAMessageShowsKeepsTheFieldPosition() {
        layOut()
        latinIME.onUpdateCursorAnchorInfo(fieldAt(top = 1500f))
        keyboardSwitcher.showToast("old", true)
        // as on a theme change or rotation
        inputView = keyboardSwitcher.onCreateInputView(latinIME, true) as ViewGroup
        keyboardSwitcher.reloadMainKeyboard()
        layOut()
        keyboardSwitcher.showToast("new", true)
        layOut()
        assertEquals(listOf("new"), shownTexts())
        assertEquals(1500 - dp(12), stackBottom())
        idle(4000)
        assertEquals(emptyList(), shownTexts())
    }

    private fun fieldAt(top: Float) = CursorAnchorInfo.Builder()
        .setMatrix(Matrix())
        .setEditorBoundsInfo(EditorBoundsInfo.Builder().setEditorBounds(RectF(0f, top, WIDTH.toFloat(), top + 100f)).build())
        .build()

    private val keyboardFrame get() = inputView.findViewById<View>(R.id.main_keyboard_frame)

    /** Where the lowest message ends, in input view coordinates. */
    private fun stackBottom() = stack.bottom + stack.translationY.toInt()

    private fun dp(value: Int) = (value * inputView.resources.displayMetrics.density).toInt()

    /** Lays out the input view as a full screen keyboard window, there is no window in these tests. */
    private fun layOut() {
        inputView.measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY)
        )
        inputView.layout(0, 0, WIDTH, HEIGHT)
    }

    private fun idle(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    companion object {
        private const val WIDTH = 1080
        private const val HEIGHT = 2400
    }
}
