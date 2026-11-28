// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import android.view.KeyEvent
import helium314.keyboard.keyboard.emoji.EmojiGrid.Cell
import helium314.keyboard.keyboard.emoji.EmojiGrid.Direction

/**
 * Lets a hardware keyboard use the emoji view: arrows move a selection through the emoji of the shown category,
 * Enter enters the selected emoji, a held Enter opens its variants, Tab and Shift+Tab change the category, and
 * Escape closes the variants, then the view.
 *
 * The keyboard window never takes input focus, so the selection is state of its own, drawn by the [Grid].
 * Only these keys are taken, and only without Ctrl, Alt or Meta; everything else, e.g. letters, goes on to the app.
 * The release of every taken key is taken too, also when the view closed in between.
 *
 * On the inline emoji search results in the suggestion strip ([Surface.SUGGESTION_STRIP]) the keys act on the text
 * until a plain Down selects the first emoji. Then Left and Right move along the strip, Enter and a held Enter work as
 * in the view, and Up or Escape leave the selection. Any other key drops the selection and goes on to the app.
 */
class EmojiKeyNavigation @JvmOverloads constructor(
    private val grid: Grid,
    private val surface: Surface = Surface.EMOJI_VIEW,
) {
    /** Where the emoji are. */
    enum class Surface {
        EMOJI_VIEW,
        /** The inline emoji search results in the suggestion strip. */
        SUGGESTION_STRIP,
    }

    /**
     * The emoji view, as seen by the navigation. Cells and variants are referred to by their index.
     * The suggestion strip has no categories and is not closed by the navigation, it needs no category methods.
     */
    interface Grid {
        fun isShown(): Boolean
        /** Identifies the shown category. A selection made in another category is not used. */
        fun currentCategory(): Int = 0
        /** Positions of the emoji of the shown category, all its pages. */
        fun cells(): List<Cell>
        /** The first emoji of the shown category that is on screen, or will be once the category is laid out. */
        fun firstVisibleCell(): Int
        /** Shows the selection on that emoji and scrolls it on screen, -1 removes the selection. */
        fun select(cell: Int)
        /** Enters the emoji, as a touch does. */
        fun enter(cell: Int)
        /** Shows the next (1) or previous (-1) category, wrapping around. */
        fun showCategory(offset: Int) = Unit
        /** Closes the emoji view. */
        fun close() = Unit
        /** Opens the variants of the emoji, as a long press does. @return the selected variant, -1 if it has none */
        fun openVariants(cell: Int): Int
        /** Positions of the variants that are showing. */
        fun variantCells(): List<Cell>
        fun selectVariant(variant: Int)
        /** Enters the variant, as a touch does, and closes the variants. */
        fun enterVariant(variant: Int)
        fun closeVariants()
        /** Whether the variants are still showing, touch can close them too. */
        fun isShowingVariants(): Boolean
        fun longPressTimeout(): Long
        fun postDelayed(action: Runnable, delayMillis: Long): Boolean
        fun removeCallbacks(action: Runnable): Boolean
    }

    private val keysDown = HashSet<Int>()
    private var category = -1
    private var selected = -1
    private var variant = -1
    /** Enter is down on the selected emoji, and has not opened its variants */
    private var enterPending = false
    /** Tab changed the category, its first visible emoji is known once it is shown */
    private var selectWhenShown = false
    private val longPress = Runnable { onLongPress() }

    /** Called when the pager settled on a category, its pages are laid out then. */
    fun onCategoryShown() {
        if (selectWhenShown) selectFirstVisible()
        selectWhenShown = false
    }

    /** Called when the view is shown. @param showSelection whether to show the selection right away */
    fun onViewStarted(showSelection: Boolean) {
        reset()
        if (showSelection) selectFirstVisible()
    }

    /** Called when the view is hidden. Keys that are down stay taken until they are released. */
    fun reset() {
        grid.removeCallbacks(longPress)
        enterPending = false
        selectWhenShown = false
        if (variant != -1) grid.closeVariants()
        variant = -1
        if (selected != -1) grid.select(-1)
        selected = -1
        category = -1
    }

    fun onKeyDown(event: KeyEvent): Boolean {
        // a new press: an earlier release of this key was lost, e.g. it went to another window
        if (event.repeatCount == 0) keysDown.remove(event.keyCode)
        if (!grid.isShown()) return false
        if (!isTaken(event)) {
            // in the strip the key changes the text, and so the search results
            if (surface == Surface.SUGGESTION_STRIP) reset()
            else if (isShowingVariants()) closeVariants()
            return false
        }
        keysDown.add(event.keyCode)
        val direction = direction(event.keyCode)
        if (event.repeatCount > 0 && direction == null) return true
        if (isShowingVariants()) {
            when {
                direction != null -> {
                    val next = EmojiGrid.neighbour(grid.variantCells(), variant, direction)
                    if (next != -1) {
                        variant = next
                        grid.selectVariant(next)
                    }
                }
                isEnter(event.keyCode) -> {
                    grid.enterVariant(variant)
                    variant = -1
                    if (surface == Surface.SUGGESTION_STRIP) reset() // the variant replaced the search
                }
                event.keyCode == KeyEvent.KEYCODE_ESCAPE -> closeVariants()
            }
            return true
        }
        if (surface == Surface.SUGGESTION_STRIP
            && (event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_ESCAPE)) {
            reset() // the strip is one row, up leaves it, and escape leaves it without closing anything
            return true
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_ESCAPE -> grid.close()
            KeyEvent.KEYCODE_TAB -> {
                grid.showCategory(if (event.isShiftPressed) -1 else 1)
                selectFirstVisible()
                selectWhenShown = true
            }
            else -> if (!hasSelection()) selectFirstVisible() // the first key only shows where the selection is
                else if (direction != null) {
                    val next = EmojiGrid.neighbour(grid.cells(), selected, direction)
                    if (next != -1) select(next)
                } else { // enter: on release, unless it is held for the variants
                    enterPending = true
                    grid.removeCallbacks(longPress)
                    grid.postDelayed(longPress, grid.longPressTimeout())
                }
        }
        return true
    }

    fun onKeyUp(event: KeyEvent): Boolean {
        if (!keysDown.remove(event.keyCode)) return false
        if (isEnter(event.keyCode)) {
            grid.removeCallbacks(longPress)
            if (enterPending) {
                enterPending = false
                if (hasSelection()) {
                    grid.enter(selected)
                    if (surface == Surface.SUGGESTION_STRIP) reset() // the emoji replaced the search
                }
            }
        }
        return true
    }

    private fun onLongPress() {
        if (!enterPending || !hasSelection()) return
        val shownVariant = grid.openVariants(selected)
        if (shownVariant == -1) return // no variants, the emoji is entered on release
        enterPending = false
        variant = shownVariant
    }

    private fun hasSelection() = selected != -1 && category == grid.currentCategory() && selected in grid.cells().indices

    private fun selectFirstVisible() {
        if (grid.cells().isEmpty()) return
        select(grid.firstVisibleCell())
    }

    private fun select(cell: Int) {
        enterPending = false
        selectWhenShown = false
        category = grid.currentCategory()
        selected = cell
        grid.select(cell)
    }

    private fun isShowingVariants(): Boolean {
        if (variant != -1 && !grid.isShowingVariants()) variant = -1
        return variant != -1
    }

    private fun closeVariants() {
        grid.closeVariants()
        variant = -1
    }

    private fun isTaken(event: KeyEvent): Boolean {
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        // in the strip a plain Down enters the selection, until then the other keys act on the text
        if (surface == Surface.SUGGESTION_STRIP && !hasSelection())
            return event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && !event.isShiftPressed
        return direction(event.keyCode) != null || isEnter(event.keyCode)
            || event.keyCode == KeyEvent.KEYCODE_TAB || event.keyCode == KeyEvent.KEYCODE_ESCAPE
    }

    private fun isEnter(keyCode: Int) = keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        || keyCode == KeyEvent.KEYCODE_DPAD_CENTER

    private fun direction(keyCode: Int) = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_LEFT -> Direction.LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> Direction.RIGHT
        KeyEvent.KEYCODE_DPAD_UP -> Direction.UP
        KeyEvent.KEYCODE_DPAD_DOWN -> Direction.DOWN
        else -> null
    }
}
