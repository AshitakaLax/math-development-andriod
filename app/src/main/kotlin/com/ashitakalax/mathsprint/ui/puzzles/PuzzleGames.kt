package com.ashitakalax.mathsprint.ui.puzzles

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ashitakalax.mathsprint.domain.puzzle.BalancePuzzle
import com.ashitakalax.mathsprint.domain.puzzle.BalanceRound
import com.ashitakalax.mathsprint.domain.puzzle.Brick
import com.ashitakalax.mathsprint.domain.puzzle.BubblePopPuzzle
import com.ashitakalax.mathsprint.domain.puzzle.BubbleRound
import com.ashitakalax.mathsprint.domain.puzzle.BubbleRule
import com.ashitakalax.mathsprint.domain.puzzle.EquationGrid
import com.ashitakalax.mathsprint.domain.puzzle.GridCell
import com.ashitakalax.mathsprint.domain.puzzle.MemoryBoard
import com.ashitakalax.mathsprint.domain.puzzle.MemoryMatchPuzzle
import com.ashitakalax.mathsprint.domain.puzzle.MissingOperatorPuzzle
import com.ashitakalax.mathsprint.domain.puzzle.NumberPyramid
import com.ashitakalax.mathsprint.domain.puzzle.Operation
import com.ashitakalax.mathsprint.domain.puzzle.OperatorRound
import com.ashitakalax.mathsprint.domain.puzzle.PuzzleType
import com.ashitakalax.mathsprint.domain.puzzle.SequencePuzzle
import com.ashitakalax.mathsprint.domain.puzzle.SequenceRound
import com.ashitakalax.mathsprint.domain.puzzle.SlidingPuzzle
import com.ashitakalax.mathsprint.domain.puzzle.Sudoku
import com.ashitakalax.mathsprint.domain.puzzle.SudokuPuzzle
import com.ashitakalax.mathsprint.domain.puzzle.TargetCheck
import com.ashitakalax.mathsprint.domain.puzzle.TargetNumberPuzzle
import com.ashitakalax.mathsprint.domain.puzzle.TargetRound
import com.ashitakalax.mathsprint.domain.puzzle.TrueFalsePuzzle
import com.ashitakalax.mathsprint.domain.puzzle.TrueFalseRound
import com.ashitakalax.mathsprint.domain.puzzle.parStars
import com.ashitakalax.mathsprint.domain.puzzle.roundStars
import com.ashitakalax.mathsprint.domain.text.UiText
import kotlin.random.Random

/** How a finished puzzle went, for the stars and the record. */
data class PuzzleOutcome(val stars: Int, val moves: Int?, val correct: Int, val total: Int)

/**
 * The state of one puzzle level, held by the view model so it survives a rotation. Each game
 * keeps its state in snapshot state, so the screen redraws when it changes, and calls [finish]
 * once when it is done.
 */
sealed class PuzzleGame(val type: PuzzleType, val level: Int) {
    var outcome by mutableStateOf<PuzzleOutcome?>(null)
        private set

    protected fun finish(outcome: PuzzleOutcome) {
        if (this.outcome == null) this.outcome = outcome
    }

    companion object {
        fun create(type: PuzzleType, level: Int): PuzzleGame {
            val random = type.randomFor(level)
            return when (type) {
                PuzzleType.SLIDING -> SlidingGame(level, random)
                PuzzleType.SUDOKU -> SudokuGame(level, random)
                PuzzleType.MISSING_OPERATOR -> OperatorGame(level, MissingOperatorPuzzle.level(level, random))
                PuzzleType.TRUE_FALSE -> TrueFalseGame(level, TrueFalsePuzzle.level(level, random))
                PuzzleType.MEMORY_MATCH -> MemoryGame(level, MemoryMatchPuzzle.level(level, random))
                PuzzleType.SEQUENCE -> SequenceGame(level, SequencePuzzle.level(level, random))
                PuzzleType.BALANCE -> BalanceGame(level, BalancePuzzle.level(level, random))
                PuzzleType.TARGET_NUMBER -> TargetGame(level, TargetNumberPuzzle.level(level, random))
                PuzzleType.BUBBLE_POP -> BubbleGame(level, BubblePopPuzzle.level(level, random))
                PuzzleType.PYRAMID -> PyramidGame(level, NumberPyramid.forLevel(level, random))
                PuzzleType.EQUATION_GRID -> GridGame(level, EquationGrid.forLevel(level, random))
            }
        }
    }
}

/** A game played in rounds, each right or wrong: the stars come from the share that were right. */
sealed class RoundGame(type: PuzzleType, level: Int, val rounds: Int) : PuzzleGame(type, level) {
    var round by mutableIntStateOf(0)
        protected set
    var correct by mutableIntStateOf(0)
        protected set

    /** Null while the round is being played; then whether it was answered right. */
    var result by mutableStateOf<Boolean?>(null)
        protected set

    protected fun mark(right: Boolean) {
        if (result != null) return
        result = right
        if (right) correct++
    }

    /** Moves on after a round's result has been shown, or finishes after the last round. */
    open fun next() {
        if (result == null) return
        if (round + 1 >= rounds) {
            finish(PuzzleOutcome(roundStars(correct, rounds), null, correct, rounds))
        } else {
            round++
            result = null
            startRound()
        }
    }

    protected open fun startRound() {}
}

// ---------------------------------------------------------------------------------------------

class SlidingGame(level: Int, random: Random) : PuzzleGame(PuzzleType.SLIDING, level) {
    val size = SlidingPuzzle.sizeForLevel(level)
    var puzzle by mutableStateOf(SlidingPuzzle.generate(size, random))
        private set
    var moves by mutableIntStateOf(0)
        private set

    /** Slides toward the gap; false when the tile can't move. */
    fun tap(index: Int): Boolean {
        val moved = puzzle.tilesMovedBy(index)
        val next = puzzle.move(index) ?: return false
        puzzle = next
        moves += moved
        if (next.isSolved) finish(PuzzleOutcome(parStars(moves, SlidingPuzzle.par(size)), moves, 1, 1))
        return true
    }
}

class SudokuGame(level: Int, random: Random) : PuzzleGame(PuzzleType.SUDOKU, level) {
    val puzzle: SudokuPuzzle = Sudoku.forLevel(level, random)
    val size = puzzle.shape.size
    var grid by mutableStateOf(puzzle.givens)
        private set
    var notes by mutableStateOf(List(puzzle.shape.cells) { emptySet<Int>() })
        private set
    var selected by mutableIntStateOf(puzzle.givens.indexOfFirst { it == 0 })
        private set
    var notesMode by mutableStateOf(false)
    var mistakes by mutableIntStateOf(0)
        private set
    var hints by mutableIntStateOf(0)
        private set
    var hint by mutableStateOf<UiText?>(null)
        private set
    private val history = ArrayDeque<Pair<List<Int>, List<Set<Int>>>>()

    val conflicts: Set<Int> get() = Sudoku.conflicts(grid, puzzle.shape)

    fun isGiven(cell: Int) = puzzle.givens[cell] != 0

    fun select(cell: Int) {
        selected = cell
    }

    /** Types [digit] (0 erases) in the selected cell, or toggles it as a note. False for a wrong digit. */
    fun enter(digit: Int): Boolean {
        val cell = selected
        if (cell < 0 || isGiven(cell)) return true
        history.addLast(grid to notes)
        if (history.size > 200) history.removeFirst()
        hint = null
        if (notesMode && digit != 0) {
            notes = notes.toMutableList().also { it[cell] = if (digit in it[cell]) it[cell] - digit else it[cell] + digit }
            return true
        }
        grid = grid.toMutableList().also { it[cell] = digit }
        if (digit != 0) {
            // The digit fills the cell, so it is no longer a note anywhere it now conflicts.
            val peers = puzzle.shape.peers(cell).toSet()
            notes = notes.mapIndexed { i, set -> if (i == cell) emptySet() else if (i in peers) set - digit else set }
        }
        val right = digit == 0 || digit == puzzle.solution[cell]
        if (!right) mistakes++
        if (Sudoku.isComplete(grid, puzzle)) {
            val par = if (size == 9) 3 else 1
            finish(PuzzleOutcome(parStars(mistakes + hints, par), mistakes + hints, 1, 1))
        }
        return right
    }

    fun undo() {
        val (g, n) = history.removeLastOrNull() ?: return
        grid = g
        notes = n
        hint = null
    }

    /** Explains the next step and fills in the cell when the reason gives a digit. */
    fun useHint() {
        val h = Sudoku.hint(grid, puzzle) ?: return
        hints++
        hint = h.reason
        selected = h.cell
        val value = h.value ?: return
        val notesWere = notesMode
        notesMode = false
        enter(value)
        notesMode = notesWere
        hint = h.reason
    }
}

class OperatorGame(level: Int, private val all: List<OperatorRound>) : RoundGame(PuzzleType.MISSING_OPERATOR, level, all.size) {
    val current: OperatorRound get() = all[round]
    var chosen by mutableStateOf(List<Operation?>(all[0].solution.size) { null })
        private set

    fun cycle(slot: Int) {
        if (result != null) return
        val now = chosen[slot]
        val next = Operation.entries[((now?.ordinal ?: -1) + 1) % Operation.entries.size]
        chosen = chosen.toMutableList().also { it[slot] = next }
    }

    val complete: Boolean get() = chosen.all { it != null }

    fun check(): Boolean {
        val ops = chosen.filterNotNull()
        val right = ops.size == chosen.size && current.isCorrect(ops)
        mark(right)
        return right
    }

    override fun startRound() {
        chosen = List(current.solution.size) { null }
    }
}

class TrueFalseGame(level: Int, private val all: List<TrueFalseRound>) : RoundGame(PuzzleType.TRUE_FALSE, level, all.size) {
    val current: TrueFalseRound get() = all[round]
    val secondsPerRound = TrueFalsePuzzle.secondsPerRound(level)

    fun answer(saysTrue: Boolean): Boolean {
        val right = saysTrue == current.isTrue
        mark(right)
        return right
    }

    fun timeOut() = mark(false)
}

class MemoryGame(level: Int, val board: MemoryBoard) : PuzzleGame(PuzzleType.MEMORY_MATCH, level) {
    var faceUp by mutableStateOf(emptyList<Int>())
        private set
    var matched by mutableStateOf(emptySet<Int>())
        private set
    var attempts by mutableIntStateOf(0)
        private set

    /** True while two unmatched cards are showing and waiting to turn back. */
    val waiting: Boolean get() = faceUp.size == 2

    /** Turns a card. Returns true for a match, false for a miss, null when nothing was decided. */
    fun flip(index: Int): Boolean? {
        if (waiting || index in matched || index in faceUp) return null
        faceUp = faceUp + index
        if (faceUp.size < 2) return null
        attempts++
        val (a, b) = faceUp
        if (board.cards[a].pairId != board.cards[b].pairId) return false
        matched = matched + a + b
        faceUp = emptyList()
        if (matched.size == board.cards.size) finish(PuzzleOutcome(parStars(attempts, board.par), attempts, board.pairs, attempts))
        return true
    }

    fun hideMiss() {
        if (waiting) faceUp = emptyList()
    }
}

class SequenceGame(level: Int, private val all: List<SequenceRound>) : RoundGame(PuzzleType.SEQUENCE, level, all.size) {
    val current: SequenceRound get() = all[round]
    var entries by mutableStateOf(List(all[0].answers.size) { "" })
        private set
    var focus by mutableIntStateOf(0)

    fun type(text: String) {
        if (result != null) return
        entries = entries.toMutableList().also { it[focus] = text }
    }

    val complete: Boolean get() = entries.all { it.isNotEmpty() && it != "-" }

    fun check(): Boolean {
        val right = entries.map { it.toLongOrNull() } == current.answers
        mark(right)
        return right
    }

    override fun startRound() {
        entries = List(current.answers.size) { "" }
        focus = 0
    }
}

class BalanceGame(level: Int, private val all: List<BalanceRound>) : RoundGame(PuzzleType.BALANCE, level, all.size) {
    val current: BalanceRound get() = all[round]
    var entry by mutableStateOf("")
    var lastGuess by mutableStateOf<Int?>(null)
        private set

    fun check(): Boolean {
        val guess = entry.toIntOrNull() ?: return false
        lastGuess = guess
        val right = guess == current.answer
        mark(right)
        return right
    }

    override fun startRound() {
        entry = ""
        lastGuess = null
    }
}

/** One piece of the expression a learner builds from tiles and operators. */
data class TargetPiece(val text: String, val tile: Int? = null)

class TargetGame(level: Int, private val all: List<TargetRound>) : RoundGame(PuzzleType.TARGET_NUMBER, level, all.size) {
    val current: TargetRound get() = all[round]
    var pieces by mutableStateOf(emptyList<TargetPiece>())
        private set
    var check by mutableStateOf<TargetCheck?>(null)
        private set
    var shownWay by mutableStateOf<String?>(null)
        private set

    val usedTiles: Set<Int> get() = pieces.mapNotNull { it.tile }.toSet()
    val expression: String get() = pieces.joinToString(" ") { it.text }

    fun add(piece: TargetPiece) {
        if (result != null || (piece.tile != null && piece.tile in usedTiles)) return
        pieces = pieces + piece
        check = null
    }

    fun delete() {
        if (result == null) pieces = pieces.dropLast(1)
        check = null
    }

    fun clear() {
        if (result == null) pieces = emptyList()
        check = null
    }

    fun submit(): TargetCheck {
        val outcome = TargetNumberPuzzle.check(expression, current)
        check = outcome
        if (outcome == TargetCheck.Correct) mark(true)
        return outcome
    }

    /** Shows one way to make the target, which gives up the round. */
    fun showWay() {
        shownWay = TargetNumberPuzzle.solve(current.tiles, current.target)
        mark(false)
    }

    override fun startRound() {
        pieces = emptyList()
        check = null
        shownWay = null
    }
}

class BubbleGame(level: Int, val bubbles: BubbleRound) : PuzzleGame(PuzzleType.BUBBLE_POP, level) {
    var popped by mutableStateOf(emptySet<Int>())
        private set
    var mistakes by mutableIntStateOf(0)
        private set

    /** With a "pairs to" rule, the first bubble of a pair waits here for its partner. */
    var held by mutableStateOf<Int?>(null)
        private set

    val left: Int get() = bubbles.targets - popped.size

    /** Pops bubble [index]. True for a good pop (or the first of a pair), false for a mistake. */
    fun pop(index: Int): Boolean {
        if (index in popped || outcome != null) return true
        val n = bubbles.numbers[index]
        val rule = bubbles.rule
        val right = if (rule is BubbleRule.PairsTo) {
            val first = held
            when {
                first == index -> {
                    held = null
                    return true
                }
                !rule.matches(n) -> false
                first == null -> {
                    held = index
                    return true
                }
                bubbles.numbers[first] + n == rule.sum -> {
                    popped = popped + first + index
                    held = null
                    true
                }
                else -> {
                    held = null
                    false
                }
            }
        } else {
            rule.matches(n).also { if (it) popped = popped + index }
        }
        if (!right) mistakes++
        if (left == 0) finish(PuzzleOutcome(parStars(mistakes, 1), null, bubbles.targets, bubbles.targets + mistakes))
        return right
    }
}

class PyramidGame(level: Int, val pyramid: NumberPyramid) : PuzzleGame(PuzzleType.PYRAMID, level) {
    var answers by mutableStateOf(emptyMap<Brick, String>())
        private set
    var selected by mutableStateOf(pyramid.hidden.minByOrNull { it.row * 100 + it.index })
    var mistakes by mutableIntStateOf(0)
        private set
    var wrong by mutableStateOf(emptySet<Brick>())
        private set

    fun type(text: String) {
        val brick = selected ?: return
        answers = answers + (brick to text)
        wrong = wrong - brick
    }

    val complete: Boolean get() = pyramid.hidden.all { !answers[it].isNullOrEmpty() }

    fun check(): Boolean {
        val values = answers.mapValues { it.value.toIntOrNull() ?: -1 }
        wrong = pyramid.hidden.filter { values[it] != pyramid.values[it] }.toSet()
        if (wrong.isEmpty()) {
            finish(PuzzleOutcome(parStars(mistakes, 1), mistakes, 1, 1))
            return true
        }
        mistakes++
        return false
    }
}

class GridGame(level: Int, val grid: EquationGrid) : PuzzleGame(PuzzleType.EQUATION_GRID, level) {
    var answers by mutableStateOf(emptyMap<GridCell, String>())
        private set
    var selected by mutableStateOf(grid.hidden.minOrNull())
    var mistakes by mutableIntStateOf(0)
        private set
    var wrong by mutableStateOf(emptySet<GridCell>())
        private set

    fun type(text: String) {
        val cell = selected ?: return
        answers = answers + (cell to text)
        wrong = wrong - cell
    }

    val complete: Boolean get() = grid.hidden.all { !answers[it].isNullOrEmpty() }

    fun check(): Boolean {
        val values = answers.mapValues { it.value.toIntOrNull() ?: -1 }
        wrong = grid.hidden.filter { values[it] != grid.values[it] }.toSet()
        if (wrong.isEmpty()) {
            finish(PuzzleOutcome(parStars(mistakes, 1), mistakes, 1, 1))
            return true
        }
        mistakes++
        return false
    }
}
