package com.ashitakalax.mathsprint.domain.puzzle

import kotlin.random.Random

/**
 * The 15-puzzle and its 3×3 and 5×5 cousins. Tiles are numbered 1 and up; 0 is the gap. The goal
 * is 1, 2, 3… in reading order with the gap in the bottom-right corner.
 *
 * Half of all shuffles cannot be solved, so every board is checked with the inversion-parity rule
 * before it is shown.
 */
class SlidingPuzzle(val size: Int, val tiles: List<Int>) {

    init {
        require(tiles.size == size * size)
    }

    val blankIndex: Int get() = tiles.indexOf(0)
    val isSolved: Boolean get() = tiles == solved(size).tiles

    /** A tile can move when it shares a row or column with the gap. */
    fun canMove(index: Int): Boolean {
        if (index !in tiles.indices || index == blankIndex) return false
        return row(index) == row(blankIndex) || col(index) == col(blankIndex)
    }

    /** Slides the tile at [index], and any tiles between it and the gap, one step towards the gap. */
    fun move(index: Int): SlidingPuzzle? {
        if (!canMove(index)) return null
        val next = tiles.toMutableList()
        var blank = blankIndex
        val step = when {
            row(index) == row(blank) -> if (index < blank) -1 else 1
            else -> if (index < blank) -size else size
        }
        while (blank != index) {
            val neighbour = blank + step
            next[blank] = next[neighbour]
            next[neighbour] = 0
            blank = neighbour
        }
        return SlidingPuzzle(size, next)
    }

    /** How many tiles would move if [index] were tapped. */
    fun tilesMovedBy(index: Int): Int {
        if (!canMove(index)) return 0
        val blank = blankIndex
        return if (row(index) == row(blank)) kotlin.math.abs(col(index) - col(blank)) else kotlin.math.abs(row(index) - row(blank))
    }

    private fun row(index: Int) = index / size
    private fun col(index: Int) = index % size

    companion object {
        fun sizeForLevel(level: Int): Int = when {
            level <= 10 -> 3
            level <= 25 -> 4
            else -> 5
        }

        /** The number of moves that earns three stars. */
        fun par(size: Int): Int = when (size) {
            3 -> 60
            4 -> 220
            else -> 480
        }

        fun solved(size: Int): SlidingPuzzle = SlidingPuzzle(size, (1 until size * size).toList() + 0)

        /** A shuffled board that is guaranteed solvable and not already solved. */
        fun generate(size: Int, random: Random): SlidingPuzzle {
            while (true) {
                val tiles = (0 until size * size).shuffled(random).toMutableList()
                if (!isSolvable(tiles, size)) {
                    // Swapping two numbered tiles flips the parity, which makes the board solvable.
                    val a = tiles.indexOfFirst { it != 0 }
                    val b = tiles.indexOfLast { it != 0 }
                    tiles[a] = tiles[b].also { tiles[b] = tiles[a] }
                }
                val puzzle = SlidingPuzzle(size, tiles)
                check(isSolvable(tiles, size))
                if (!puzzle.isSolved) return puzzle
            }
        }

        /**
         * The parity rule. Count inversions: pairs of numbered tiles that are in the wrong order.
         * On an odd-width board the count must be even. On an even-width board, the gap's row
         * counted from the bottom (1 = bottom row) matters too: an even row needs an odd count
         * and an odd row an even count.
         */
        fun isSolvable(tiles: List<Int>, size: Int): Boolean {
            val numbers = tiles.filter { it != 0 }
            var inversions = 0
            for (i in numbers.indices) for (j in i + 1 until numbers.size) if (numbers[i] > numbers[j]) inversions++
            if (size % 2 == 1) return inversions % 2 == 0
            val blankRowFromBottom = size - tiles.indexOf(0) / size
            return if (blankRowFromBottom % 2 == 0) inversions % 2 == 1 else inversions % 2 == 0
        }
    }
}
