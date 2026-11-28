// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import android.view.KeyEvent
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

/** [EmojiKeyNavigation] on the inline emoji search results in the suggestion strip: 3 emoji in one row. */
@RunWith(RobolectricTestRunner::class)
class SuggestionStripEmojiKeysTest {
    private val strip = FakeEmojiGrid.strip(3, withVariants = setOf(1))
    private val navigation = EmojiKeyNavigation(strip, EmojiKeyNavigation.Surface.SUGGESTION_STRIP)

    private fun down(keyCode: Int, metaState: Int = 0, repeatCount: Int = 0) =
        navigation.onKeyDown(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, keyCode, repeatCount, metaState))
    private fun up(keyCode: Int, metaState: Int = 0) =
        navigation.onKeyUp(KeyEvent(0, 0, KeyEvent.ACTION_UP, keyCode, 0, metaState))
    private fun press(keyCode: Int, metaState: Int = 0): Boolean {
        val handledDown = down(keyCode, metaState)
        val handledUp = up(keyCode, metaState)
        assertEquals(handledDown, handledUp, "press and release of ${KeyEvent.keyCodeToString(keyCode)} handled alike")
        return handledDown
    }

    @Test fun downSelectsTheFirstEmoji() {
        assertEquals(true, press(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(0, strip.selected)
    }

    // left and right still move the text cursor, so :name can be edited
    @Test fun withoutASelectionOnlyDownIsTaken() {
        listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_TAB).forEach {
            assertEquals(false, press(it), KeyEvent.keyCodeToString(it))
        }
        assertEquals(-1, strip.selected)
    }

    @Test fun leftAndRightMoveAlongTheStripAndUpLeavesIt() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_DOWN).forEach {
            assertEquals(true, press(it), KeyEvent.keyCodeToString(it))
        }
        assertEquals(1, strip.selected)
        assertEquals(true, press(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(-1, strip.selected)
        // left acts on the text again
        assertEquals(false, press(KeyEvent.KEYCODE_DPAD_LEFT))
    }

    // and the typed :name stays as it is, the strip does not close
    @Test fun escapeLeavesTheSelection() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(true, press(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(-1, strip.selected)
        assertEquals(0, strip.closeCount)
        assertEquals(emptyList(), strip.entered)
    }

    @Test fun aLetterBackspaceOrSpaceDropsTheSelectionAndActsOnTheText() {
        listOf(KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_SPACE).forEach {
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            assertEquals(false, press(it), KeyEvent.keyCodeToString(it))
            assertEquals(-1, strip.selected, KeyEvent.keyCodeToString(it))
        }
    }

    // entering replaces the typed :name, the results are gone
    @Test fun enterEntersTheSelectedEmojiAndLeavesTheSelection() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(true, press(KeyEvent.KEYCODE_ENTER))
        assertEquals(listOf(1), strip.entered)
        assertEquals(-1, strip.selected)
        assertEquals(false, press(KeyEvent.KEYCODE_ENTER))
        assertEquals(listOf(1), strip.entered)
    }

    private fun holdEnter() {
        assertEquals(true, down(KeyEvent.KEYCODE_ENTER))
        strip.passLongPressTimeout()
        assertEquals(true, up(KeyEvent.KEYCODE_ENTER))
    }

    @Test fun aHeldEnterOpensTheVariantsEscapeClosesThemAndEnterPicksOne() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        holdEnter()
        assertEquals(true, strip.variantsShowing)
        assertEquals(emptyList(), strip.entered)
        assertEquals(true, press(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(false, strip.variantsShowing)
        assertEquals(1, strip.selected)

        holdEnter()
        assertEquals(true, press(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(1, strip.selectedVariant)
        assertEquals(true, press(KeyEvent.KEYCODE_ENTER))
        assertEquals(listOf(1), strip.enteredVariants)
        assertEquals(emptyList(), strip.entered)
        // the variant replaced the search
        assertEquals(-1, strip.selected)
        assertEquals(false, press(KeyEvent.KEYCODE_DPAD_LEFT))
    }

    // Shift and an arrow select text
    @Test fun shiftDownDoesNotEnterTheSelection() {
        assertEquals(false, press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON))
        assertEquals(-1, strip.selected)
    }

    // the strip has no categories
    @Test fun tabDropsTheSelectionAndActsOnTheText() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(false, press(KeyEvent.KEYCODE_TAB))
        assertEquals(-1, strip.selected)
        assertEquals(emptyList(), strip.categoryChanges)
    }
}
