package com.ashitakalax.mathsprint.domain.puzzle

import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import kotlin.random.Random

/** A Sudoku shape: 4×4 with 2×2 boxes, 6×6 with 2×3 boxes, or 9×9 with 3×3 boxes. */
data class SudokuShape(val size: Int, val boxRows: Int, val boxCols: Int) {
    val cells: Int get() = size * size
    fun row(cell: Int) = cell / size
    fun col(cell: Int) = cell % size
    fun box(cell: Int) = (row(cell) / boxRows) * (size / boxCols) + col(cell) / boxCols

    fun rowCells(r: Int) = (0 until size).map { r * size + it }
    fun colCells(c: Int) = (0 until size).map { it * size + c }
    fun boxCells(b: Int): List<Int> {
        val top = (b / (size / boxCols)) * boxRows
        val left = (b % (size / boxCols)) * boxCols
        return (0 until boxRows).flatMap { r -> (0 until boxCols).map { c -> (top + r) * size + left + c } }
    }

    private val peerTable: Array<IntArray> by lazy {
        Array(cells) { cell ->
            ((rowCells(row(cell)) + colCells(col(cell)) + boxCells(box(cell))).toSet() - cell).toIntArray()
        }
    }

    /** Every cell that shares a row, column or box with [cell]. */
    fun peers(cell: Int): IntArray = peerTable[cell]

    companion object {
        val KIDS = SudokuShape(4, 2, 2)
        val MEDIUM = SudokuShape(6, 2, 3)
        val CLASSIC = SudokuShape(9, 3, 3)
    }
}

enum class SudokuDifficulty { EASY, MEDIUM, HARD }

/** A puzzle: the given digits (0 for an empty cell) and the one solution they lead to. */
data class SudokuPuzzle(val shape: SudokuShape, val givens: List<Int>, val solution: List<Int>, val difficulty: SudokuDifficulty)

/** A hint: where to look, the digit (unless it points out a mistake), and why. */
data class SudokuHint(val cell: Int, val value: Int?, val reason: UiText)

object Sudoku {

    fun shapeForLevel(level: Int): SudokuShape = when {
        level <= 10 -> SudokuShape.KIDS
        level <= 20 -> SudokuShape.MEDIUM
        else -> SudokuShape.CLASSIC
    }

    fun difficultyForLevel(level: Int): SudokuDifficulty = when ((level - 1) % 10) {
        in 0..3 -> SudokuDifficulty.EASY
        in 4..6 -> SudokuDifficulty.MEDIUM
        else -> SudokuDifficulty.HARD
    }

    fun forLevel(level: Int, random: Random): SudokuPuzzle = generate(shapeForLevel(level), difficultyForLevel(level), random)

    private fun targetClues(shape: SudokuShape, difficulty: SudokuDifficulty): Int = when (shape.size) {
        4 -> when (difficulty) { SudokuDifficulty.EASY -> 10; SudokuDifficulty.MEDIUM -> 8; SudokuDifficulty.HARD -> 6 }
        6 -> when (difficulty) { SudokuDifficulty.EASY -> 22; SudokuDifficulty.MEDIUM -> 18; SudokuDifficulty.HARD -> 14 }
        else -> when (difficulty) { SudokuDifficulty.EASY -> 40; SudokuDifficulty.MEDIUM -> 32; SudokuDifficulty.HARD -> 28 }
    }

    /** Fills a grid at random, then empties cells one by one while the solution stays unique. */
    fun generate(shape: SudokuShape, difficulty: SudokuDifficulty, random: Random): SudokuPuzzle {
        val solution = IntArray(shape.cells)
        check(fill(solution, shape, random))
        val grid = solution.copyOf()
        val target = targetClues(shape, difficulty)
        var clues = shape.cells
        for (cell in (0 until shape.cells).shuffled(random)) {
            if (clues <= target) break
            val keep = grid[cell]
            grid[cell] = 0
            if (countSolutions(grid.copyOf(), shape, 2) == 1) clues-- else grid[cell] = keep
        }
        return SudokuPuzzle(shape, grid.toList(), solution.toList(), difficulty)
    }

    fun candidates(grid: List<Int>, shape: SudokuShape, cell: Int): Set<Int> {
        if (grid[cell] != 0) return emptySet()
        val used = shape.peers(cell).map { grid[it] }.toSet()
        return (1..shape.size).filterNot { it in used }.toSet()
    }

    /** Cells whose digit also appears elsewhere in their row, column or box. */
    fun conflicts(grid: List<Int>, shape: SudokuShape): Set<Int> = (0 until shape.cells).filter { cell ->
        val v = grid[cell]
        v != 0 && shape.peers(cell).any { grid[it] == v }
    }.toSet()

    fun isComplete(grid: List<Int>, puzzle: SudokuPuzzle): Boolean = grid == puzzle.solution

    /**
     * A hint that explains itself. A wrong digit is pointed out first. Then, from the easiest
     * reason to the hardest: the last empty cell of a row, column or box; a cell where only one
     * digit fits; a digit with only one place left in a row, column or box. Failing those, the
     * cell with the fewest options is filled in.
     */
    fun hint(grid: List<Int>, puzzle: SudokuPuzzle): SudokuHint? {
        val shape = puzzle.shape
        grid.indices.firstOrNull { grid[it] != 0 && grid[it] != puzzle.solution[it] }?.let {
            return SudokuHint(it, null, UiText.of(TextKey.HINT_SUDOKU_MISTAKE, shape.row(it) + 1, shape.col(it) + 1))
        }
        val empty = grid.indices.filter { grid[it] == 0 }
        if (empty.isEmpty()) return null

        for (r in 0 until shape.size) {
            val holes = shape.rowCells(r).filter { grid[it] == 0 }
            if (holes.size == 1) return lastInUnit(holes[0], puzzle, TextKey.HINT_SUDOKU_ROW_LAST, r)
        }
        for (c in 0 until shape.size) {
            val holes = shape.colCells(c).filter { grid[it] == 0 }
            if (holes.size == 1) return lastInUnit(holes[0], puzzle, TextKey.HINT_SUDOKU_COL_LAST, c)
        }
        for (b in 0 until shape.size) {
            val holes = shape.boxCells(b).filter { grid[it] == 0 }
            if (holes.size == 1) return lastInUnit(holes[0], puzzle, TextKey.HINT_SUDOKU_BOX_LAST, b)
        }
        for (cell in empty) {
            val options = candidates(grid, shape, cell)
            if (options.size == 1) {
                val v = options.first()
                return SudokuHint(cell, v, UiText.of(TextKey.HINT_SUDOKU_ONLY_FIT, v, shape.row(cell) + 1, shape.col(cell) + 1))
            }
        }
        val units = listOf(
            TextKey.HINT_SUDOKU_ROW_ONLY_PLACE to (0 until shape.size).map { shape.rowCells(it) },
            TextKey.HINT_SUDOKU_COL_ONLY_PLACE to (0 until shape.size).map { shape.colCells(it) },
            TextKey.HINT_SUDOKU_BOX_ONLY_PLACE to (0 until shape.size).map { shape.boxCells(it) },
        )
        for ((key, groups) in units) {
            groups.forEachIndexed { index, cells ->
                for (v in 1..shape.size) {
                    if (cells.any { grid[it] == v }) continue
                    val places = cells.filter { grid[it] == 0 && v in candidates(grid, shape, it) }
                    if (places.size == 1) return SudokuHint(places[0], v, UiText.of(key, v, index + 1))
                }
            }
        }
        val cell = empty.minBy { candidates(grid, shape, it).size }
        return SudokuHint(cell, puzzle.solution[cell], UiText.of(TextKey.HINT_SUDOKU_REVEAL, puzzle.solution[cell]))
    }

    private fun lastInUnit(cell: Int, puzzle: SudokuPuzzle, key: TextKey, unit: Int): SudokuHint {
        val v = puzzle.solution[cell]
        return SudokuHint(cell, v, UiText.of(key, v, unit + 1))
    }

    private fun fill(grid: IntArray, shape: SudokuShape, random: Random): Boolean {
        val cell = grid.indexOfFirst { it == 0 }
        if (cell < 0) return true
        for (v in (1..shape.size).shuffled(random)) {
            if (shape.peers(cell).none { grid[it] == v }) {
                grid[cell] = v
                if (fill(grid, shape, random)) return true
                grid[cell] = 0
            }
        }
        return false
    }

    /** Counts solutions up to [limit], trying the most constrained empty cell first. */
    fun countSolutions(grid: IntArray, shape: SudokuShape, limit: Int): Int {
        var best = -1
        var bestOptions: List<Int> = emptyList()
        for (cell in grid.indices) {
            if (grid[cell] != 0) continue
            val used = shape.peers(cell).map { grid[it] }.toSet()
            val options = (1..shape.size).filterNot { it in used }
            if (options.isEmpty()) return 0
            if (best < 0 || options.size < bestOptions.size) {
                best = cell
                bestOptions = options
                if (options.size == 1) break
            }
        }
        if (best < 0) return 1
        var count = 0
        for (v in bestOptions) {
            grid[best] = v
            count += countSolutions(grid, shape, limit - count)
            grid[best] = 0
            if (count >= limit) break
        }
        return count
    }
}
