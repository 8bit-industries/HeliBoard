// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import android.view.KeyEvent
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

// the fake grid: 10 emoji in rows of 4, 4 and 2
@RunWith(RobolectricTestRunner::class)
class EmojiKeyNavigationTest {
    private val grid = FakeEmojiGrid(withVariants = setOf(1))
    private val navigation = EmojiKeyNavigation(grid)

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

    @Test fun theFirstArrowShowsTheSelectionOnTheFirstVisibleEmoji() {
        grid.firstVisible = 4
        assertEquals(true, press(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(4, grid.selected)
    }

    @Test fun arrowsMoveTheSelection() {
        navigation.onViewStarted(showSelection = true)
        assertEquals(0, grid.selected)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(2, grid.selected)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(6, grid.selected)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(1, grid.selected)
    }

    @Test fun aHeldArrowKeepsMoving() {
        navigation.onViewStarted(showSelection = true)
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        down(KeyEvent.KEYCODE_DPAD_RIGHT, repeatCount = 1)
        down(KeyEvent.KEYCODE_DPAD_RIGHT, repeatCount = 2)
        assertEquals(true, up(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(3, grid.selected)
    }

    @Test fun atTheLastEmojiRightDoesNothing() {
        navigation.onViewStarted(showSelection = true)
        repeat(12) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        assertEquals(9, grid.selected)
    }

    @Test fun withoutAShownSelectionTheViewOpensWithout() {
        navigation.onViewStarted(showSelection = false)
        assertEquals(-1, grid.selected)
    }

    @Test fun aShortEnterEntersTheSelectedEmojiOnRelease() {
        navigation.onViewStarted(showSelection = true)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(true, down(KeyEvent.KEYCODE_ENTER))
        assertEquals(emptyList(), grid.entered)
        assertEquals(true, up(KeyEvent.KEYCODE_ENTER))
        assertEquals(listOf(1), grid.entered)
        assertEquals(null, grid.pendingLongPress)
    }

    @Test fun enterWithoutASelectionOnlyShowsIt() {
        assertEquals(true, press(KeyEvent.KEYCODE_ENTER))
        assertEquals(0, grid.selected)
        assertEquals(emptyList(), grid.entered)
    }

    @Test fun aHeldEnterOpensTheVariantsAndArrowsAndEnterPickOne() {
        navigation.onViewStarted(showSelection = true)
        press(KeyEvent.KEYCODE_DPAD_RIGHT) // emoji 1 has variants
        down(KeyEvent.KEYCODE_ENTER)
        assertEquals(grid.longPressTimeout(), grid.pendingLongPressDelay)
        grid.passLongPressTimeout()
        down(KeyEvent.KEYCODE_ENTER, repeatCount = 1)
        assertEquals(true, up(KeyEvent.KEYCODE_ENTER))
        assertEquals(true, grid.variantsShowing)
        assertEquals(emptyList(), grid.entered) // the release that ends the hold enters nothing

        assertEquals(true, press(KeyEvent.KEYCODE_DPAD_RIGHT))
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(1, grid.selectedVariant)
        assertEquals(1, grid.selected) // the selection in the grid stays
        assertEquals(true, press(KeyEvent.KEYCODE_ENTER))
        assertEquals(listOf(1), grid.enteredVariants)
        assertEquals(emptyList(), grid.entered)

        press(KeyEvent.KEYCODE_ENTER) // back in the grid
        assertEquals(listOf(1), grid.entered)
    }

    @Test fun aHeldEnterOnAnEmojiWithoutVariantsEntersIt() {
        navigation.onViewStarted(showSelection = true)
        down(KeyEvent.KEYCODE_ENTER)
        grid.passLongPressTimeout()
        up(KeyEvent.KEYCODE_ENTER)
        assertEquals(listOf(0), grid.entered)
    }

    @Test fun tabAndShiftTabChangeTheCategory() {
        grid.firstVisible = 2
        assertEquals(true, press(KeyEvent.KEYCODE_TAB))
        assertEquals(listOf(1), grid.categoryChanges)
        assertEquals(2, grid.selected)
        assertEquals(true, press(KeyEvent.KEYCODE_TAB, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON))
        assertEquals(listOf(1, -1), grid.categoryChanges)
    }

    // the new category is laid out only once the pager settled, then its first visible emoji is known
    @Test fun afterTabTheSelectionMovesToTheFirstVisibleEmojiOnceTheCategoryIsShown() {
        press(KeyEvent.KEYCODE_TAB)
        assertEquals(0, grid.selected)
        grid.firstVisible = 4
        navigation.onCategoryShown()
        assertEquals(4, grid.selected)
        grid.firstVisible = 8
        navigation.onCategoryShown() // e.g. swiped by touch: the selection stays
        assertEquals(4, grid.selected)
    }

    @Test fun aSelectionMovedBeforeTheCategoryIsShownStays() {
        press(KeyEvent.KEYCODE_TAB)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        grid.firstVisible = 4
        navigation.onCategoryShown()
        assertEquals(1, grid.selected)
    }

    // e.g. the release went to another window
    @Test fun aLostReleaseDoesNotSwallowALaterRelease() {
        down(KeyEvent.KEYCODE_DPAD_RIGHT)
        grid.shown = false
        assertEquals(false, down(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(false, up(KeyEvent.KEYCODE_DPAD_RIGHT))
    }

    @Test fun aHeldTabChangesTheCategoryOnce() {
        down(KeyEvent.KEYCODE_TAB)
        down(KeyEvent.KEYCODE_TAB, repeatCount = 1)
        up(KeyEvent.KEYCODE_TAB)
        assertEquals(listOf(1), grid.categoryChanges)
    }

    @Test fun aCategoryChangedByTouchStartsTheSelectionAgain() {
        navigation.onViewStarted(showSelection = true)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        grid.category = 3
        grid.firstVisible = 8
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(8, grid.selected)
    }

    @Test fun escapeClosesTheVariantsThenTheView() {
        navigation.onViewStarted(showSelection = true)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        down(KeyEvent.KEYCODE_ENTER)
        grid.passLongPressTimeout()
        up(KeyEvent.KEYCODE_ENTER)
        assertEquals(true, press(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(false, grid.variantsShowing)
        assertEquals(0, grid.closeCount)
        assertEquals(true, press(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(1, grid.closeCount)
    }

    // the view is closed on the press, its release must not reach the app on its own
    @Test fun theReleaseOfAKeyThatClosedTheViewIsTaken() {
        assertEquals(true, down(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(false, grid.shown)
        assertEquals(true, up(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(false, down(KeyEvent.KEYCODE_DPAD_RIGHT))
    }

    @Test fun lettersAndShortcutsAreNotTaken() {
        assertEquals(false, press(KeyEvent.KEYCODE_A))
        assertEquals(false, press(KeyEvent.KEYCODE_SPACE))
        assertEquals(false, press(KeyEvent.KEYCODE_BACK))
        assertEquals(false, press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON))
        assertEquals(false, press(KeyEvent.KEYCODE_TAB, KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON))
        assertEquals(-1, grid.selected)
    }

    @Test fun aLetterClosesTheVariantsAndTypes() {
        navigation.onViewStarted(showSelection = true)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        down(KeyEvent.KEYCODE_ENTER)
        grid.passLongPressTimeout()
        up(KeyEvent.KEYCODE_ENTER)
        assertEquals(false, press(KeyEvent.KEYCODE_A))
        assertEquals(false, grid.variantsShowing)
    }

    @Test fun aHiddenViewTakesNothing() {
        grid.shown = false
        listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ESCAPE)
            .forEach { assertEquals(false, press(it)) }
    }
}
