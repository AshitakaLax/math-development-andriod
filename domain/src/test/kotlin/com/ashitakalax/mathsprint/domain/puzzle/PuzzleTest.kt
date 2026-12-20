package com.ashitakalax.mathsprint.domain.puzzle

import com.ashitakalax.mathsprint.domain.text.TextKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PuzzleTest {

    @Test
    fun `sliding puzzles are always solvable and never start solved`() {
        for (size in 3..5) repeat(50) { seed ->
            val p = SlidingPuzzle.generate(size, Random(seed))
            assertTrue(SlidingPuzzle.isSolvable(p.tiles, size))
            assertFalse(p.isSolved)
            assertEquals((0 until size * size).toList(), p.tiles.sorted())
        }
    }

    @Test
    fun `swapping two tiles makes a sliding puzzle unsolvable`() {
        for (size in 3..5) {
            val solved = SlidingPuzzle.solved(size).tiles
            assertTrue(SlidingPuzzle.isSolvable(solved, size))
            val swapped = solved.toMutableList().also { it[0] = 2; it[1] = 1 }
            assertFalse(SlidingPuzzle.isSolvable(swapped, size))
        }
    }

    @Test
    fun `tiles slide into the gap, several at once along a line`() {
        val solved = SlidingPuzzle.solved(3)
        assertFalse(solved.canMove(0))
        assertTrue(solved.canMove(6))
        assertEquals(2, solved.tilesMovedBy(6))
        val moved = solved.move(6)!!
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 0, 7, 8), moved.tiles)
        assertEquals(solved.tiles, moved.move(8)!!.tiles)
        assertNull(solved.move(0))
    }

    @Test
    fun `sudoku boards have exactly one solution`() {
        for (level in listOf(1, 5, 9, 11, 15, 19, 21, 25, 29)) {
            val puzzle = Sudoku.forLevel(level, PuzzleType.SUDOKU.randomFor(level))
            val shape = puzzle.shape
            assertEquals(1, Sudoku.countSolutions(puzzle.givens.toIntArray(), shape, 2))
            assertTrue(Sudoku.conflicts(puzzle.solution, shape).isEmpty())
            assertFalse(puzzle.solution.contains(0))
            puzzle.givens.forEachIndexed { cell, v -> if (v != 0) assertEquals(puzzle.solution[cell], v) }
        }
    }

    @Test
    fun `sudoku hints point at mistakes first, then explain a next step`() {
        val puzzle = Sudoku.generate(SudokuShape.KIDS, SudokuDifficulty.HARD, Random(3))
        val empty = puzzle.givens.indexOfFirst { it == 0 }
        val wrong = puzzle.givens.toMutableList().also { it[empty] = puzzle.solution[empty] % 4 + 1 }
        assertEquals(TextKey.HINT_SUDOKU_MISTAKE, Sudoku.hint(wrong, puzzle)!!.reason.key)

        var grid = puzzle.givens
        while (true) {
            val hint = Sudoku.hint(grid, puzzle) ?: break
            assertEquals(puzzle.solution[hint.cell], hint.value)
            grid = grid.toMutableList().also { it[hint.cell] = hint.value!! }
        }
        assertTrue(Sudoku.isComplete(grid, puzzle))
    }

    @Test
    fun `sudoku conflicts mark repeated numbers`() {
        val shape = SudokuShape.KIDS
        val grid = MutableList(16) { 0 }.also { it[0] = 1; it[3] = 1 }
        assertEquals(setOf(0, 3), Sudoku.conflicts(grid, shape))
        assertEquals(setOf(2, 3, 4), Sudoku.candidates(grid, shape, 1))
    }

    @Test
    fun `number pyramids can be worked out`() {
        for (level in 1..PuzzleType.LEVELS) {
            val p = NumberPyramid.forLevel(level, PuzzleType.PYRAMID.randomFor(level))
            assertTrue(NumberPyramid.solvable(p.base, p.values.keys - p.hidden))
            assertTrue(p.hidden.isNotEmpty())
            for (r in 1 until p.base) for (i in 0 until p.base - r) {
                assertEquals(
                    p.values.getValue(Brick(r, i)),
                    p.values.getValue(Brick(r - 1, i)) + p.values.getValue(Brick(r - 1, i + 1)),
                )
            }
        }
    }

    @Test
    fun `equation grids are true and can be worked out`() {
        for (level in 1..PuzzleType.LEVELS) {
            val g = EquationGrid.forLevel(level, PuzzleType.EQUATION_GRID.randomFor(level))
            EquationGrid.equations.forEachIndexed { i, (x, y, z) ->
                assertEquals(g.values[z], g.ops[i].apply(g.values.getValue(x), g.values.getValue(y)))
            }
            assertTrue(EquationGrid.solvable(g.values.keys - g.hidden, g.ops, g.values))
            assertTrue(g.isCorrect(g.values))
        }
    }

    @Test
    fun `missing operator rounds accept their solution`() {
        for (level in 1..PuzzleType.LEVELS) {
            MissingOperatorPuzzle.level(level, Random(level)).forEach { round ->
                assertTrue(round.isCorrect(round.solution))
            }
        }
    }

    @Test
    fun `target number rounds can be made, and checked`() {
        for (level in listOf(1, 10, 20, 30)) {
            TargetNumberPuzzle.level(level, Random(level)).forEach { round ->
                val expression = TargetNumberPuzzle.solve(round.tiles, round.target)
                assertNotNull("${round.tiles} → ${round.target}", expression)
                assertEquals(TargetCheck.Correct, TargetNumberPuzzle.check(expression!!, round))
            }
        }
        val round = TargetRound(listOf(2, 3, 4, 6), 24)
        assertEquals(TargetCheck.TileReused, TargetNumberPuzzle.check("(6 - 2) × (3 + 4) - 4", round))
        assertEquals(TargetCheck.Correct, TargetNumberPuzzle.check("6 × 4 × (3 − 2)", round))
        assertEquals(TargetCheck.UnknownNumber, TargetNumberPuzzle.check("5 × 4 + 4", round))
        assertTrue(TargetNumberPuzzle.check("6 × 4", round) is TargetCheck.Correct)
        assertTrue(TargetNumberPuzzle.check("6 + 4", round) is TargetCheck.WrongValue)
    }

    @Test
    fun `sequence rounds hide terms that follow the rule`() {
        for (level in 1..PuzzleType.LEVELS) {
            SequencePuzzle.level(level, Random(level)).forEach { round ->
                assertEquals(round.terms.count { it == null }, round.answers.size)
                assertTrue(round.answers.isNotEmpty())
            }
        }
    }

    @Test
    fun `bubble rounds always have something to pop`() {
        for (level in 1..PuzzleType.LEVELS) {
            val round = BubblePopPuzzle.level(level, Random(level))
            assertTrue(round.targets > 0)
            assertTrue(round.targets < round.numbers.size)
        }
    }

    @Test
    fun `memory boards pair every card`() {
        for (level in 1..PuzzleType.LEVELS) {
            val board = MemoryMatchPuzzle.level(level, Random(level))
            assertEquals(board.rows * board.columns, board.cards.size)
            board.cards.groupBy { it.pairId }.values.forEach { pair ->
                assertEquals(2, pair.size)
                assertEquals(1, pair.count { it.isExpression })
            }
        }
    }

    @Test
    fun `balance rounds balance`() {
        for (level in 1..PuzzleType.LEVELS) {
            BalancePuzzle.level(level, Random(level)).forEach { assertTrue(it.answer >= 0) }
        }
    }

    @Test
    fun `levels unlock three at a time ahead of the player`() {
        assertTrue(PuzzleType.isUnlocked(3, 0))
        assertFalse(PuzzleType.isUnlocked(4, 0))
        assertTrue(PuzzleType.isUnlocked(5, 4))
        assertEquals(3, roundStars(9, 10))
        assertEquals(2, roundStars(7, 10))
        assertEquals(1, roundStars(1, 10))
        assertEquals(3, parStars(10, 10))
        assertEquals(2, parStars(15, 10))
        assertEquals(1, parStars(25, 10))
    }
}
