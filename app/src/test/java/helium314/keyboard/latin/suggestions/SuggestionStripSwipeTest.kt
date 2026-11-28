// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions

import android.app.Activity
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.core.content.edit
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.ShadowLocaleManagerCompat
import helium314.keyboard.keyboard.KeyboardActionListener.SwipeAction
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Swipes on the real suggestion strip, in toolbar-only mode with a hardware keyboard. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "keysexposed-qwerty", shadows = [
    ShadowLocaleManagerCompat::class,
    ShadowInputMethodManager2::class,
    ShadowInputMethodService::class,
])
class SuggestionStripSwipeTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private lateinit var strip: SuggestionStripView
    private val step get() = latinIME.resources.getDimension(R.dimen.config_key_swipe_step)
    private val cursor get() = ShadowInputMethodService.cursor

    @BeforeTest fun setUp() {
        ShadowInputMethodService.reset()
        latinIME.prefs().edit {
            putBoolean(Settings.PREF_SHOW_ONLY_TOOLBAR_WITH_HARDWARE_KEYBOARD, true)
            putString(Settings.PREF_SPACE_HORIZONTAL_SWIPE, SwipeAction.MOVE_CURSOR.name)
        }
        // the input view is hosted in an activity, so it is attached to a window and laid out like on a device
        val inputView = latinIME.onCreateInputView()
        Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(inputView)
        latinIME.updateSuggestionStripView(inputView)
        strip = inputView.findViewById(R.id.suggestion_strip_view)
        setText("hello world")
    }

    @Test fun toolbarOnlyModeIsActive() {
        assertTrue(Settings.getInstance().readShowToolbarOnly())
        assertTrue(strip.isShown && strip.width > 8 * step)
    }

    @Test fun swipeLeftMovesCursorLeft() {
        swipe(fromX = strip.width * 0.75f, byX = -3.5f * step)
        assertEquals("hello world".length - 3, cursor)
    }

    @Test fun swipeRightMovesCursorRight() {
        setCursor(2)
        swipe(fromX = strip.width * 0.25f, byX = 4.5f * step)
        assertEquals(6, cursor)
    }

    @Test fun swipeDoesNothingWithoutToolbarOnlyMode() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_SHOW_ONLY_TOOLBAR_WITH_HARDWARE_KEYBOARD, false) }
        setText("hello world")
        swipe(fromX = strip.width * 0.75f, byX = -3.5f * step)
        assertEquals("hello world".length, cursor)
    }

    @Test fun swipeDoesNothingWhileToolbarIsExpanded() {
        strip.setToolbarVisibility(true)
        ShadowLooper.idleMainLooper()
        swipe(fromX = strip.width * 0.75f, byX = -3.5f * step)
        assertEquals("hello world".length, cursor)
    }

    // clipboard and inline autofill suggestions may scroll horizontally
    @Test fun swipeDoesNothingWhileExternalSuggestionIsShown() {
        strip.setExternalSuggestionView(TextView(latinIME), false)
        ShadowLooper.idleMainLooper()
        swipe(fromX = strip.width * 0.75f, byX = -3.5f * step)
        assertEquals("hello world".length, cursor)
    }

    @Test fun tapOnSuggestionStillPicksIt() {
        val (x, y) = showSuggestion("xylophone")
        touch(MotionEvent.ACTION_DOWN, x, y)
        touch(MotionEvent.ACTION_UP, x, y)
        ShadowLooper.idleMainLooper()
        assertTrue(ShadowInputMethodService.text.contains("xylophone"), ShadowInputMethodService.text)
    }

    @Test fun sidewaysSlideOnSuggestionStillPicksItWhenSettingIsNone() {
        latinIME.prefs().edit { putString(Settings.PREF_SPACE_HORIZONTAL_SWIPE, SwipeAction.NONE.name) }
        setText("hello world")
        slideOnSuggestion()
        assertTrue(ShadowInputMethodService.text.contains("xylophone"), ShadowInputMethodService.text)
    }

    // toggling the number pad changes the keyboard, which is hidden in toolbar-only mode, so the strip ignores it
    @Test fun sidewaysSlideOnSuggestionStillPicksItWhenSettingTogglesNumpad() {
        latinIME.prefs().edit { putString(Settings.PREF_SPACE_HORIZONTAL_SWIPE, SwipeAction.TOGGLE_NUMPAD.name) }
        setText("hello world")
        slideOnSuggestion()
        assertTrue(ShadowInputMethodService.text.contains("xylophone"), ShadowInputMethodService.text)
    }

    /** Slides sideways by 2.5 steps, staying inside the suggestion. */
    private fun slideOnSuggestion() {
        val (x, y) = showSuggestion("xylophone")
        touch(MotionEvent.ACTION_DOWN, x, y)
        for (i in 1..10) touch(MotionEvent.ACTION_MOVE, x + i * step / 4, y)
        touch(MotionEvent.ACTION_UP, x + 2.5f * step, y)
        ShadowLooper.idleMainLooper()
    }

    /** Shows [word] as the only suggestion. @return its center in strip coordinates */
    private fun showSuggestion(word: String): Pair<Float, Float> {
        val info = SuggestedWordInfo(word, "", 100, SuggestedWordInfo.KIND_CORRECTION, Dictionary.DICTIONARY_HARDCODED, 0, 0)
        strip.setSuggestions(SuggestedWords(arrayListOf(info), null, null, false, false, false, 0, 0), false)
        ShadowLooper.idleMainLooper()
        val wordView = findWordView(word)
        assertTrue(wordView.width > 4 * step)
        val location = IntArray(2).also { wordView.getLocationInWindow(it) }
        val stripLocation = IntArray(2).also { strip.getLocationInWindow(it) }
        return (location[0] - stripLocation[0] + wordView.width / 2f) to (location[1] - stripLocation[1] + wordView.height / 2f)
    }

    private fun findWordView(text: String): View {
        val found = ArrayList<View>()
        strip.findViewsWithText(found, text, View.FIND_VIEWS_WITH_TEXT)
        return found.single()
    }

    /** Swipes horizontally across the middle of the strip in moves of 1/4 step. */
    private fun swipe(fromX: Float, byX: Float) {
        val y = strip.height / 2f
        touch(MotionEvent.ACTION_DOWN, fromX, y)
        val moves = (abs(byX) / (step / 4)).toInt()
        for (i in 1..moves) touch(MotionEvent.ACTION_MOVE, fromX + byX * i / moves, y)
        touch(MotionEvent.ACTION_UP, fromX + byX, y)
        ShadowLooper.idleMainLooper()
    }

    private fun touch(action: Int, x: Float, y: Float) {
        val time = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(time, time, action, x, y, 0)
        strip.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun setText(text: String) {
        ShadowInputMethodService.text = text
        ShadowInputMethodService.selectionStart = text.length
        ShadowInputMethodService.selectionEnd = text.length
        startInput()
    }

    private fun setCursor(position: Int) {
        val oldStart = ShadowInputMethodService.selectionStart
        val oldEnd = ShadowInputMethodService.selectionEnd
        ShadowInputMethodService.selectionStart = position
        ShadowInputMethodService.selectionEnd = position
        latinIME.onUpdateSelection(oldStart, oldEnd, position, position, -1, -1)
        ShadowLooper.idleMainLooper()
    }

    private fun startInput() {
        val editorInfo = EditorInfo().apply {
            inputType = ShadowInputMethodService.currentInputType
            initialSelStart = ShadowInputMethodService.selectionStart
            initialSelEnd = ShadowInputMethodService.selectionEnd
        }
        latinIME.mHandler.onStartInput(editorInfo, false)
        latinIME.mHandler.onStartInputView(editorInfo, false)
        ShadowLooper.idleMainLooper()
    }
}
