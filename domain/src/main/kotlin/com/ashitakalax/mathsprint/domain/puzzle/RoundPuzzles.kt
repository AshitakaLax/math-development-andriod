package com.ashitakalax.mathsprint.domain.puzzle

import com.ashitakalax.mathsprint.domain.generator.Distractors
import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.math.MathFormat
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.solver.BinNode
import com.ashitakalax.mathsprint.domain.solver.ExpressionParser
import com.ashitakalax.mathsprint.domain.solver.NegNode
import com.ashitakalax.mathsprint.domain.solver.Node
import com.ashitakalax.mathsprint.domain.solver.NumNode
import com.ashitakalax.mathsprint.domain.solver.ParenNode
import com.ashitakalax.mathsprint.domain.solver.SolverException
import com.ashitakalax.mathsprint.domain.solver.SqrtNode
import com.ashitakalax.mathsprint.domain.solver.VarNode
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import kotlin.random.Random

/** The four operations as the puzzles use them, on whole numbers only. */
enum class Operation(val symbol: String) {
    PLUS(Symbols.PLUS), MINUS(Symbols.MINUS), TIMES(Symbols.TIMES), DIVIDE(Symbols.DIVIDE);

    /** The result, or null when it would not be a whole number of zero or more. */
    fun apply(a: Int, b: Int): Int? = when (this) {
        PLUS -> a + b
        MINUS -> (a - b).takeIf { it >= 0 }
        TIMES -> a * b
        DIVIDE -> if (b != 0 && a % b == 0) a / b else null
    }
}

// ---------------------------------------------------------------------------------------------
// Missing operator: 8 __ 4 = 32, (4 __ 3) __ 2 = 14

data class OperatorRound(val numbers: List<Int>, val result: Int, val solution: List<Operation>) {
    val grouped: Boolean get() = numbers.size == 3

    /** Any choice of operators that makes the equation true is right, not only the one generated. */
    fun isCorrect(chosen: List<Operation>): Boolean {
        if (chosen.size != solution.size) return false
        var value: Int? = numbers[0]
        chosen.forEachIndexed { i, op -> value = value?.let { op.apply(it, numbers[i + 1]) } }
        return value == result
    }
}

object MissingOperatorPuzzle {
    const val ROUNDS = 8

    fun level(level: Int, random: Random): List<OperatorRound> = List(ROUNDS) { round(level, random) }

    private fun round(level: Int, random: Random): OperatorRound {
        val ops = when {
            level <= 5 -> listOf(Operation.PLUS, Operation.MINUS)
            level <= 10 -> Operation.entries
            level <= 20 -> listOf(Operation.PLUS, Operation.MINUS, Operation.TIMES)
            else -> Operation.entries
        }
        val count = if (level <= 10) 1 else 2
        val max = 5 + level
        while (true) {
            val chosen = List(count) { ops.random(random) }
            val numbers = mutableListOf(1 + random.nextInt(max))
            var value: Int? = numbers[0]
            for (op in chosen) {
                val current = value ?: break
                val b = if (op == Operation.DIVIDE) {
                    // Only divisors that leave a whole number; a prime dividend has none, so retry.
                    (2..9).filter { current % it == 0 }.randomOrNull(random)
                } else {
                    1 + random.nextInt(if (op == Operation.TIMES) 9 else max)
                }
                if (b == null) {
                    value = null
                    break
                }
                numbers += b
                value = op.apply(current, b)
            }
            val v = value ?: continue
            if (v > 200) continue
            return OperatorRound(numbers, v, chosen)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// True or false: 6 × 7 = 42 (true), 9 + 5 = 13 (false)

data class TrueFalseRound(val tokens: List<MathToken>, val isTrue: Boolean, val correctAnswer: String)

object TrueFalsePuzzle {
    const val ROUNDS = 12

    /** Seconds to answer each statement: shorter as levels rise, never below three. */
    fun secondsPerRound(level: Int): Int = (7 - level / 6).coerceAtLeast(3)

    fun topicsFor(level: Int): Pair<List<Topic>, Difficulty> = when {
        level <= 5 -> listOf(Topic.ADDITION, Topic.SUBTRACTION) to Difficulty.BEGINNER
        level <= 10 -> listOf(Topic.ADDITION, Topic.SUBTRACTION, Topic.MULTIPLICATION) to Difficulty.ELEMENTARY
        level <= 15 -> listOf(Topic.MULTIPLICATION, Topic.DIVISION) to Difficulty.INTERMEDIATE
        level <= 20 -> listOf(Topic.EXPONENTS, Topic.MULTIPLICATION) to Difficulty.ELEMENTARY
        level <= 25 -> listOf(Topic.FRACTIONS) to Difficulty.BEGINNER
        else -> Topic.entries.filter { it != Topic.COUNTING } to Difficulty.INTERMEDIATE
    }

    fun level(level: Int, random: Random): List<TrueFalseRound> {
        val generator = MathProblemGenerator(random)
        val (topics, difficulty) = topicsFor(level)
        return List(ROUNDS) { round(generator, topics, difficulty, random) }
    }

    private fun round(generator: MathProblemGenerator, topics: List<Topic>, difficulty: Difficulty, random: Random): TrueFalseRound {
        while (true) {
            val q = generator.next(topics, difficulty)
            val tokens = (q.prompt as? Prompt.Equation)?.tokens ?: continue
            if (tokens.count { it == MathToken.Blank } != 1) continue
            if (q.answer is Answer.Option || q.answer is Answer.WithRemainder) continue
            val makeTrue = random.nextBoolean()
            val shown = if (makeTrue) q.answer else Distractors.choices(q, random).firstOrNull { it != q.answer } ?: continue
            val filled = tokens.map { if (it == MathToken.Blank) answerToken(shown) else it }
            return TrueFalseRound(filled, makeTrue, display(q.answer))
        }
    }

    fun answerToken(answer: Answer): MathToken = when (answer) {
        is Answer.Frac -> {
            val f = answer.value
            if (answer.mixed && !f.isProper) MathToken.Frac(f.fractionalPart.numerator.toString(), f.denominator.toString(), f.wholePart.toString())
            else MathToken.Frac(f.numerator.toString(), f.denominator.toString())
        }
        else -> MathToken.Num(display(answer))
    }

    private fun display(answer: Answer): String = when (answer) {
        is Answer.Whole -> MathFormat.number(answer.value)
        is Answer.Decimal -> MathFormat.decimal(answer.value)
        is Answer.Frac -> if (answer.mixed) MathFormat.mixed(answer.value) else MathFormat.fraction(answer.value)
        else -> ""
    }
}

// ---------------------------------------------------------------------------------------------
// Equation memory match: [7 × 6] ↔ [42]

data class MemoryCard(val id: Int, val pairId: Int, val tokens: List<MathToken>, val isExpression: Boolean)

data class MemoryBoard(val rows: Int, val columns: Int, val cards: List<MemoryCard>) {
    val pairs: Int get() = cards.size / 2

    /** Fewer flips than this earns three stars. */
    val par: Int get() = pairs * 2
}

object MemoryMatchPuzzle {
    fun layoutFor(level: Int): Pair<Int, Int> = when {
        level <= 10 -> 3 to 4
        level <= 20 -> 4 to 4
        else -> 4 to 6
    }

    private fun topicsFor(level: Int): Pair<List<Topic>, Difficulty> = when {
        level <= 4 -> listOf(Topic.ADDITION) to Difficulty.BEGINNER
        level <= 10 -> listOf(Topic.ADDITION, Topic.SUBTRACTION, Topic.MULTIPLICATION) to Difficulty.ELEMENTARY
        level <= 15 -> listOf(Topic.MULTIPLICATION, Topic.DIVISION) to Difficulty.ELEMENTARY
        level <= 20 -> listOf(Topic.MULTIPLICATION, Topic.DIVISION, Topic.EXPONENTS) to Difficulty.ELEMENTARY
        else -> listOf(Topic.MULTIPLICATION, Topic.DIVISION, Topic.EXPONENTS, Topic.ADDITION) to Difficulty.INTERMEDIATE
    }

    fun level(level: Int, random: Random): MemoryBoard {
        val (rows, columns) = layoutFor(level)
        val pairs = rows * columns / 2
        val generator = MathProblemGenerator(random)
        val (topics, difficulty) = topicsFor(level)
        val chosen = mutableListOf<Question>()
        var tries = 0
        while (chosen.size < pairs && tries < 500) {
            tries++
            val q = generator.next(topics, difficulty)
            val tokens = (q.prompt as? Prompt.Equation)?.tokens ?: continue
            if (tokens.lastOrNull() != MathToken.Blank || tokens.size < 3) continue
            if (q.answer !is Answer.Whole) continue
            if (chosen.any { it.answer == q.answer }) continue
            chosen += q
        }
        val cards = chosen.flatMapIndexed { pair, q ->
            val tokens = (q.prompt as Prompt.Equation).tokens
            listOf(
                MemoryCard(pair * 2, pair, tokens.dropLast(2), isExpression = true),
                MemoryCard(pair * 2 + 1, pair, listOf(TrueFalsePuzzle.answerToken(q.answer)), isExpression = false),
            )
        }.shuffled(random)
        return MemoryBoard(rows, columns, cards)
    }
}

// ---------------------------------------------------------------------------------------------
// Number sequence detective: 3, 6, 12, 24, __ → 48 (×2)

data class SequenceRound(val terms: List<Long?>, val answers: List<Long>, val rule: UiText)

object SequencePuzzle {
    const val ROUNDS = 6

    fun level(level: Int, random: Random): List<SequenceRound> = List(ROUNDS) { round(level, random) }

    private fun round(level: Int, random: Random): SequenceRound {
        val kind = when {
            level <= 6 -> 0
            level <= 12 -> random.nextInt(2)
            level <= 18 -> 2 + random.nextInt(2)
            level <= 24 -> 4 + random.nextInt(3)
            else -> random.nextInt(9)
        }
        val (terms, rule) = when (kind) {
            0 -> {
                val step = 1 + random.nextInt(if (level <= 3) 3 else 9)
                val start = random.nextInt(1, 20).toLong()
                List(6) { start + it * step } to UiText.of(TextKey.RULE_ADD, step)
            }
            1 -> {
                val step = 2 + random.nextInt(9)
                val start = (step * 5 + random.nextInt(1, 50)).toLong()
                List(6) { start - it * step } to UiText.of(TextKey.RULE_SUBTRACT, step)
            }
            2 -> {
                val factor = 2 + random.nextInt(2)
                val start = random.nextInt(1, 5).toLong()
                List(6) { i -> start * pow(factor, i) } to UiText.of(TextKey.RULE_MULTIPLY, factor)
            }
            3 -> {
                val start = random.nextInt(1, 6)
                List(6) { ((start + it) * (start + it)).toLong() } to UiText.of(TextKey.RULE_SQUARES)
            }
            4 -> {
                val seq = mutableListOf(1L, 1L)
                val skip = random.nextInt(0, 3)
                while (seq.size < 8 + skip) seq += seq[seq.size - 1] + seq[seq.size - 2]
                seq.drop(skip).take(7) to UiText.of(TextKey.RULE_FIBONACCI)
            }
            5 -> {
                val start = random.nextInt(1, 4)
                List(6) { ((start + it) * (start + it) * (start + it)).toLong() } to UiText.of(TextKey.RULE_CUBES)
            }
            6 -> List(7) { n -> ((n + 1L) * (n + 2L)) / 2 } to UiText.of(TextKey.RULE_TRIANGULAR)
            7 -> {
                val a = 1 + random.nextInt(5)
                val b = 1 + random.nextInt(9)
                val start = random.nextInt(1, 10).toLong()
                val seq = mutableListOf(start)
                while (seq.size < 7) seq += seq.last() + if (seq.size % 2 == 1) a else b
                seq to UiText.of(TextKey.RULE_ALTERNATING, a, b)
            }
            else -> {
                val start = random.nextInt(1, 4).toLong()
                val seq = mutableListOf(start)
                while (seq.size < 6) seq += seq.last() * 2 + 1
                seq to UiText.of(TextKey.RULE_DOUBLE_PLUS_ONE)
            }
        }
        val blanks = if (level > 24 && random.nextBoolean()) {
            listOf(terms.size - 3, terms.size - 1)
        } else if (level > 12 && random.nextBoolean()) {
            listOf(2 + random.nextInt(terms.size - 3))
        } else {
            listOf(terms.lastIndex)
        }
        return SequenceRound(terms.mapIndexed { i, t -> if (i in blanks) null else t }, blanks.map { terms[it] }, rule)
    }

    private fun pow(base: Int, exponent: Int): Long {
        var r = 1L
        repeat(exponent) { r *= base }
        return r
    }
}

// ---------------------------------------------------------------------------------------------
// Balance scale: 5 + 7 | 4 + ? → 8, and 🍎 + 🍎 + 3 | 11 → 4

data class BalanceRound(val left: List<MathToken>, val right: List<MathToken>, val symbol: String, val answer: Int, val total: Int)

object BalancePuzzle {
    const val ROUNDS = 6
    private val fruits = listOf("🍎", "🍌", "🍓", "🍐", "🍊")

    fun level(level: Int, random: Random): List<BalanceRound> = List(ROUNDS) { round(level, random) }

    private fun num(n: Int): MathToken = MathToken.Num(n.toString())
    private val plus = MathToken.Op(Symbols.PLUS)
    private val minus = MathToken.Op(Symbols.MINUS)
    private val times = MathToken.Op(Symbols.TIMES)

    private fun round(level: Int, random: Random): BalanceRound {
        val scale = 5 + level
        val fruit = fruits.random(random)
        val x = MathToken.Symbol(fruit)
        return when {
            level <= 8 -> {
                val a = 1 + random.nextInt(scale)
                val b = 1 + random.nextInt(scale)
                val c = 1 + random.nextInt(a + b - 1)
                BalanceRound(listOf(num(a), plus, num(b)), listOf(num(c), plus, MathToken.Blank), "?", a + b - c, a + b)
            }
            level <= 16 -> {
                val value = 1 + random.nextInt(scale)
                val k = random.nextInt(1, 10)
                val copies = 1 + random.nextInt(2)
                val left = List(copies) { x }.flatMap { listOf(it, plus) } + num(k)
                BalanceRound(left, listOf(num(copies * value + k)), fruit, value, copies * value + k)
            }
            level <= 24 -> {
                val value = 1 + random.nextInt(9)
                val k = 2 + random.nextInt(8)
                if (random.nextBoolean()) {
                    BalanceRound(listOf(num(k), times, x), listOf(num(k * value)), fruit, value, k * value)
                } else {
                    val m = random.nextInt(1, 15)
                    BalanceRound(listOf(x, times, num(k), plus, num(m)), listOf(num(k * value + m)), fruit, value, k * value + m)
                }
            }
            else -> {
                val value = 2 + random.nextInt(12)
                val k = 1 + random.nextInt(value)
                val total = 3 * value - k
                val a = 1 + random.nextInt(total - 1)
                BalanceRound(
                    listOf(x, plus, x, plus, x, minus, num(k)),
                    listOf(num(a), plus, num(total - a)), fruit, value, total,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Target number: make 24 from [2, 3, 4, 6]

data class TargetRound(val tiles: List<Int>, val target: Int)

sealed interface TargetCheck {
    data object Correct : TargetCheck
    data class WrongValue(val value: String) : TargetCheck
    data object UnknownNumber : TargetCheck
    data object TileReused : TargetCheck
    data object Invalid : TargetCheck
}

object TargetNumberPuzzle {
    const val ROUNDS = 5

    fun tileCount(level: Int): Int = when {
        level <= 10 -> 3
        level <= 20 -> 4
        else -> 5
    }

    fun level(level: Int, random: Random): List<TargetRound> = List(ROUNDS) { round(level, random) }

    private fun round(level: Int, random: Random): TargetRound {
        val count = tileCount(level)
        val maxTile = if (level <= 10) 9 else 12
        while (true) {
            val tiles = List(count) { 1 + random.nextInt(maxTile) }
            // Build a target from the tiles so a solution exists, then make sure the solver finds it.
            var value = tiles[0]
            val ops = if (level <= 5) listOf(Operation.PLUS, Operation.MINUS) else Operation.entries
            for (i in 1 until count) {
                val next = ops.shuffled(random).firstNotNullOfOrNull { it.apply(value, tiles[i]) } ?: continue
                value = next
            }
            if (value < 2 || value > 120 || value in tiles) continue
            if (solve(tiles, value) != null) return TargetRound(tiles.shuffled(random), value)
        }
    }

    /** A way to make [target] from some of [tiles], each used at most once, or null if none. */
    fun solve(tiles: List<Int>, target: Int): String? {
        data class Item(val value: Int, val text: String, val atomic: Boolean)
        fun wrap(item: Item) = if (item.atomic) item.text else "(${item.text})"
        fun search(items: List<Item>): String? {
            items.firstOrNull { it.value == target }?.let { return it.text }
            if (items.size < 2) return null
            for (i in items.indices) for (j in items.indices) {
                if (i == j) continue
                val a = items[i]
                val b = items[j]
                val rest = items.filterIndexed { k, _ -> k != i && k != j }
                for (op in Operation.entries) {
                    if ((op == Operation.PLUS || op == Operation.TIMES) && i > j) continue
                    val v = op.apply(a.value, b.value) ?: continue
                    if (v > 1000) continue
                    search(rest + Item(v, "${wrap(a)} ${op.symbol} ${wrap(b)}", false))?.let { return it }
                }
            }
            return null
        }
        return search(tiles.map { Item(it, it.toString(), true) })
    }

    /** Checks a learner's expression: only the tiles, each at most once, and equal to the target. */
    fun check(expression: String, round: TargetRound): TargetCheck {
        val parsed = try {
            ExpressionParser.parse(expression)
        } catch (_: SolverException) {
            return TargetCheck.Invalid
        }
        if (parsed.right != null || parsed.hasVariable) return TargetCheck.Invalid
        val used = mutableListOf<Int>()
        fun collect(node: Node): Boolean = when (node) {
            is NumNode -> if (node.fractionLiteral || node.decimal || !node.value.isWhole) false else { used += node.value.numerator.toInt(); true }
            is BinNode -> collect(node.left) && collect(node.right)
            is ParenNode -> collect(node.child)
            is NegNode -> false
            is SqrtNode -> false
            is VarNode -> false
        }
        if (!collect(parsed.left)) return TargetCheck.Invalid
        val available = round.tiles.groupingBy { it }.eachCount().toMutableMap()
        for (n in used) {
            val left = available[n] ?: return TargetCheck.UnknownNumber
            if (left == 0) return TargetCheck.TileReused
            available[n] = left - 1
        }
        val value = try {
            evaluate(parsed.left)
        } catch (_: ArithmeticException) {
            return TargetCheck.Invalid
        } catch (_: SolverException) {
            return TargetCheck.Invalid
        }
        return if (value.valueEquals(Fraction.of(round.target.toLong()))) TargetCheck.Correct
        else TargetCheck.WrongValue(MathFormat.fraction(value.simplified()))
    }

    private fun evaluate(node: Node): Fraction = when (node) {
        is NumNode -> node.value
        is ParenNode -> evaluate(node.child)
        is BinNode -> {
            val l = evaluate(node.left)
            val r = evaluate(node.right)
            when (node.op) {
                com.ashitakalax.mathsprint.domain.solver.BinaryOp.ADD -> l + r
                com.ashitakalax.mathsprint.domain.solver.BinaryOp.SUBTRACT -> l - r
                com.ashitakalax.mathsprint.domain.solver.BinaryOp.MULTIPLY -> l * r
                com.ashitakalax.mathsprint.domain.solver.BinaryOp.DIVIDE -> l / r
                com.ashitakalax.mathsprint.domain.solver.BinaryOp.POWER -> throw SolverException(TextKey.SOLVER_ERR_SYNTAX)
            }
        }
        else -> throw SolverException(TextKey.SOLVER_ERR_SYNTAX)
    }
}
