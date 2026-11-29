// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import helium314.keyboard.keyboard.emoji.EmojiGrid.Cell

/**
 * An emoji view for [EmojiKeyNavigation] without Android views: by default one category of 10 emoji in rows of 4, 4
 * and 2, see [strip] for the suggestion strip. The emoji in [withVariants] have 5 variants in one row.
 */
class FakeEmojiGrid(
    private val withVariants: Set<Int> = emptySet(),
    private val cells: List<Cell> = (0 until 10).map { Cell(x = it % 4 * 50, y = it / 4 * 60) },
) : EmojiKeyNavigation.Grid {
    var shown = true
    var category = 0
    var firstVisible = 0

    /** the last selection shown, -1 for none */
    var selected = -1
    val entered = mutableListOf<Int>()
    val categoryChanges = mutableListOf<Int>()
    var closeCount = 0

    var variantsShowing = false
    var selectedVariant = -1
    val enteredVariants = mutableListOf<Int>()

    var pendingLongPress: Runnable? = null
    var pendingLongPressDelay = 0L

    override fun isShown() = shown
    override fun currentCategory() = category
    override fun cells() = cells
    override fun firstVisibleCell() = firstVisible
    override fun select(cell: Int) { selected = cell }
    /** what entering an emoji does besides recording it */
    var onEnter: (Int) -> Unit = {}

    override fun enter(cell: Int) {
        entered += cell
        onEnter(cell)
    }
    override fun showCategory(offset: Int) {
        categoryChanges += offset
        category += offset
    }
    override fun close() {
        closeCount++
        shown = false
    }

    override fun openVariants(cell: Int): Int {
        if (cell !in withVariants) return -1
        variantsShowing = true
        selectedVariant = 0
        return 0
    }
    override fun variantCells() = (0 until 5).map { Cell(x = it * 40, y = 0) }
    override fun selectVariant(variant: Int) { selectedVariant = variant }
    /** what entering a variant does besides recording it */
    var onEnterVariant: (Int) -> Unit = {}

    override fun enterVariant(variant: Int) {
        enteredVariants += variant
        onEnterVariant(variant)
        variantsShowing = false
    }
    override fun closeVariants() { variantsShowing = false }
    override fun isShowingVariants() = variantsShowing

    override fun longPressTimeout() = 300L
    override fun postDelayed(action: Runnable, delayMillis: Long): Boolean {
        pendingLongPress = action
        pendingLongPressDelay = delayMillis
        return true
    }
    override fun removeCallbacks(action: Runnable): Boolean {
        if (pendingLongPress === action) pendingLongPress = null
        return true
    }

    /** the long press timeout passes */
    fun passLongPressTimeout() {
        val action = pendingLongPress ?: return
        pendingLongPress = null
        action.run()
    }

    companion object {
        /** The suggestion strip: [count] emoji in one row. */
        fun strip(count: Int, withVariants: Set<Int> = emptySet()) =
            FakeEmojiGrid(withVariants, (0 until count).map { Cell(x = it * 100, y = 0) })
    }
}
