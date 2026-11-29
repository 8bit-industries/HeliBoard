// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import helium314.keyboard.keyboard.emoji.EmojiGrid.Cell
import helium314.keyboard.keyboard.emoji.EmojiGrid.Direction
import kotlin.test.Test
import kotlin.test.assertEquals

class EmojiGridTest {
    // 4 columns, 10 emoji: rows of 4, 4 and 2
    //  0  1  2  3
    //  4  5  6  7
    //  8  9
    private val cells = (0 until 10).map { Cell(x = it % 4 * 50, y = it / 4 * 60) }

    private fun next(from: Int, direction: Direction) = EmojiGrid.neighbour(cells, from, direction)

    @Test fun leftAndRightStayInTheRow() {
        assertEquals(6, next(5, Direction.RIGHT))
        assertEquals(4, next(5, Direction.LEFT))
    }

    @Test fun rightAtTheEndOfARowGoesToTheStartOfTheNextRow() {
        assertEquals(4, next(3, Direction.RIGHT))
        assertEquals(3, next(4, Direction.LEFT))
    }

    @Test fun upAndDownKeepTheColumn() {
        assertEquals(6, next(2, Direction.DOWN))
        assertEquals(1, next(5, Direction.UP))
    }

    @Test fun downIntoAShorterLastRowGoesToTheNearestEmoji() {
        assertEquals(9, next(6, Direction.DOWN))
        assertEquals(9, next(7, Direction.DOWN))
        assertEquals(8, next(4, Direction.DOWN))
    }

    @Test fun upFromTheShorterLastRowKeepsTheColumn() {
        assertEquals(5, next(9, Direction.UP))
    }

    @Test fun nothingBeyondTheEdges() {
        assertEquals(-1, next(9, Direction.RIGHT)) // the last emoji of the category
        assertEquals(-1, next(0, Direction.LEFT))
        assertEquals(-1, next(2, Direction.UP))
        assertEquals(-1, next(8, Direction.DOWN))
    }

    // pages of a category follow each other, and so do their rows
    @Test fun downFromTheLastRowOfAPageGoesToTheFirstRowOfTheNextPage() {
        val twoPages = listOf(Cell(0, 0), Cell(50, 0), Cell(0, 60), Cell(50, 60)) + // page 1
            listOf(Cell(0, 120), Cell(50, 120)) // page 2, its rows are below the rows of page 1
        assertEquals(5, EmojiGrid.neighbour(twoPages, 3, Direction.DOWN))
        assertEquals(4, EmojiGrid.neighbour(twoPages, 3, Direction.RIGHT))
    }

    @Test fun cellsDoNotNeedToBeInReadingOrder() {
        val shuffled = listOf(Cell(50, 0), Cell(0, 60), Cell(0, 0))
        assertEquals(0, EmojiGrid.neighbour(shuffled, 2, Direction.RIGHT))
        assertEquals(1, EmojiGrid.neighbour(shuffled, 0, Direction.RIGHT))
    }
}
