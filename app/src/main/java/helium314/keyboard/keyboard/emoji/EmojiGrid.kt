// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import kotlin.math.abs

/**
 * Finds the emoji next to another one, for moving a selection with arrow keys.
 *
 * Works on screen positions only, so left and right are the directions on screen whatever the layout direction.
 * The emoji grid is laid out left to right in every layout direction (see [DynamicGridKeyboard]).
 */
object EmojiGrid {
    /** Position of an emoji, e.g. its top left corner. All pages of a category in one coordinate space. */
    data class Cell(val x: Int, val y: Int)

    enum class Direction { LEFT, RIGHT, UP, DOWN }

    private val readingOrder = compareBy<Cell>({ it.y }, { it.x })

    /**
     * @return the index in [cells] of the neighbour of `cells[from]`, or -1 if there is none in that direction.
     * Left and right follow the reading order, from the end of a row to the next one. Up and down go to the nearest
     * row, to the emoji closest to the same column.
     */
    fun neighbour(cells: List<Cell>, from: Int, direction: Direction): Int {
        val current = cells[from]
        val indices = cells.indices.filter { it != from }
        return when (direction) {
            Direction.RIGHT -> indices.filter { readingOrder.compare(cells[it], current) > 0 }
                .minWithOrNull { a, b -> readingOrder.compare(cells[a], cells[b]) }
            Direction.LEFT -> indices.filter { readingOrder.compare(cells[it], current) < 0 }
                .maxWithOrNull { a, b -> readingOrder.compare(cells[a], cells[b]) }
            Direction.UP, Direction.DOWN -> {
                val down = direction == Direction.DOWN
                val inDirection = indices.filter { if (down) cells[it].y > current.y else cells[it].y < current.y }
                val rowY = (if (down) inDirection.minOfOrNull { cells[it].y } else inDirection.maxOfOrNull { cells[it].y })
                inDirection.filter { cells[it].y == rowY }.minByOrNull { abs(cells[it].x - current.x) }
            }
        } ?: -1
    }
}
