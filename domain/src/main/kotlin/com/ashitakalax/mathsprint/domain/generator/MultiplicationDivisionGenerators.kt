package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.InputKind
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.Visual
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Walks a focused table (the 7s, say) in order, or deals it shuffled without repeats until every
 * fact has come up once.
 */
internal class TableWalker(private val random: Random, private val options: GeneratorOptions) {
    private var position = 0
    private var deck = ArrayDeque<Int>()

    fun next(): Int {
        val max = options.maxTable.coerceAtLeast(1)
        if (options.focusOrdered) {
            position = position % max + 1
            return position
        }
        if (deck.isEmpty()) {
            deck = ArrayDeque((1..max).shuffled(random))
            // A new deck must not start with the fact the last one ended on.
            if (max > 1 && deck.first() == position) deck.addLast(deck.removeFirst())
        }
        position = deck.removeFirst()
        return position
    }
}

internal class MultiplicationGenerator(private val random: Random, private val options: GeneratorOptions) {
    private val walker = TableWalker(random, options)

    fun create(difficulty: Difficulty): Question {
        val table = options.focusTable
        if (table != null) return product(table.toLong(), walker.next().toLong(), missingChance = 0, swap = false)
        return when (difficulty) {
            Difficulty.BEGINNER -> product(random.pick(1L, 2L, 5L, 10L), random.range(1, 10).toLong(), missingChance = 15)
            Difficulty.ELEMENTARY -> if (random.chance(80)) {
                product(random.range(2, 9).toLong(), random.range(2, 9).toLong(), missingChance = 25)
            } else {
                product(random.range(1, 10).toLong(), random.range(1, 10).toLong(), missingChance = 25)
            }
            Difficulty.INTERMEDIATE -> if (random.chance(60)) {
                val a = random.range(2, 12)
                val b = if (a < 6) random.range(6, 12) else random.range(2, 12)
                product(a.toLong(), b.toLong(), missingChance = 25)
            } else {
                product(random.range(2, 9) * 10L, random.range(2, 9).toLong(), missingChance = 0)
            }
            Difficulty.ADVANCED -> if (random.nextBoolean()) {
                product(random.range(12, 99).toLong(), random.range(3, 9).toLong(), missingChance = 0)
            } else {
                product(random.range(11, 25).toLong(), random.range(11, 25).toLong(), missingChance = 0)
            }
        }
    }

    private fun product(first: Long, second: Long, missingChance: Int, swap: Boolean = true): Question {
        val (a, b) = if (swap && random.nextBoolean()) second to first else first to second
        val p = a * b
        val key = "MUL_${min(a, b)}_${max(a, b)}"
        val visual = if (a in 1..12 && b in 1..12) Visual.DotArray(a.toInt(), b.toInt()) else null
        val explanation = UiText.of(TextKey.EXPLAIN_EQUATION, equation(a, "×", b, "=", p))
        if (random.chance(missingChance) && a > 0 && b > 0) {
            val missingFirst = random.nextBoolean()
            val known = if (missingFirst) b else a
            val unknown = if (missingFirst) a else b
            val tokens = if (missingFirst) listOf(Tok.blank, Tok.times, Tok.n(b), Tok.equals, Tok.n(p))
            else listOf(Tok.n(a), Tok.times, Tok.blank, Tok.equals, Tok.n(p))
            return Question(
                topic = Topic.MULTIPLICATION, difficulty = Difficulty.BEGINNER, factKey = key,
                instruction = UiText.of(TextKey.Q_FIND_MISSING),
                prompt = Prompt.Equation(tokens),
                answer = whole(unknown),
                inputKind = InputKind.WHOLE,
                nearMisses = wholes(unknown + 1, unknown - 1, unknown + 2, unknown - 2, p - known),
                hint = UiText.of(TextKey.HINT_MISSING_FACTOR, known, p),
                explanation = explanation,
                visual = visual,
            )
        }
        return Question(
            topic = Topic.MULTIPLICATION, difficulty = Difficulty.BEGINNER, factKey = key,
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.n(a), Tok.times, Tok.n(b), Tok.equals, Tok.blank)),
            answer = whole(p),
            inputKind = InputKind.WHOLE,
            nearMisses = multiplicationMisses(a, b),
            hint = multiplicationHint(a, b),
            explanation = explanation,
            visual = visual,
        )
    }

    companion object {
        /** Neighbouring facts first: for 7 × 8 = 56 that gives 48, 63, 49 and 64, never 999. */
        fun multiplicationMisses(a: Long, b: Long): List<Answer> {
            val p = a * b
            return wholes(
                listOfNotNull(
                    (a - 1) * b, a * (b - 1), (a + 1) * b, a * (b + 1), p + 1, p - 1, p + 10, p - 10,
                    swapDigits(p), if (a + b != p) a + b else null,
                ),
            )
        }

        /** A memory trick for the fact, picked by the factor that has the friendliest one. */
        fun multiplicationHint(a: Long, b: Long): UiText {
            fun other(of: Long) = if (a == of) b else a
            fun has(value: Long) = a == value || b == value
            return when {
                has(0) -> UiText.of(TextKey.HINT_MUL_ZERO)
                has(1) -> UiText.of(TextKey.HINT_MUL_ONE)
                has(10) -> UiText.of(TextKey.HINT_MUL_TEN, other(10))
                a <= 12 && b <= 12 -> when {
                    has(2) -> UiText.of(TextKey.HINT_MUL_TWO, other(2))
                    has(5) -> UiText.of(TextKey.HINT_MUL_FIVE, other(5), other(5) * 10)
                    has(9) -> UiText.of(TextKey.HINT_MUL_NINE, other(9), other(9) * 10)
                    has(4) -> UiText.of(TextKey.HINT_MUL_FOUR, other(4), other(4) * 2)
                    has(11) && other(11) <= 9 -> UiText.of(TextKey.HINT_MUL_ELEVEN, other(11))
                    has(12) -> UiText.of(TextKey.HINT_MUL_TWELVE, other(12), other(12) * 10, other(12) * 2)
                    b % 2 == 0L || a % 2 == 0L -> {
                        val even = if (b % 2 == 0L) b else a
                        val odd = if (even == b) a else b
                        UiText.of(TextKey.HINT_MUL_SPLIT_HALF, odd, even, even / 2, odd * (even / 2))
                    }
                    else -> UiText.of(TextKey.HINT_MUL_ONE_LESS, a, b, b - 1, a * (b - 1))
                }
                a % 10 == 0L && b < 10 || b % 10 == 0L && a < 10 -> {
                    val tens = if (a % 10 == 0L) a else b
                    val single = other(tens)
                    UiText.of(TextKey.HINT_MUL_TENS, tens / 10, single, tens / 10 * single)
                }
                min(a, b) < 10 -> {
                    val big = max(a, b)
                    val small = min(a, b)
                    val tens = big / 10 * 10
                    val ones = big % 10
                    UiText.of(TextKey.HINT_MUL_SPLIT_TENS, big, small, tens, ones, tens * small, ones * small)
                }
                else -> {
                    val tens = b / 10 * 10
                    val ones = b % 10
                    UiText.of(TextKey.HINT_MUL_PARTIAL, a, b, tens, ones, a * tens, a * ones)
                }
            }
        }
    }
}

internal class DivisionGenerator(private val random: Random, private val options: GeneratorOptions) {
    private val walker = TableWalker(random, options)

    fun create(difficulty: Difficulty): Question {
        val table = options.focusTable
        if (table != null) return exact(table.toLong(), walker.next().toLong(), missingChance = 0)
        return when (difficulty) {
            Difficulty.BEGINNER -> exact(random.pick(1L, 2L, 5L, 10L), random.range(1, 10).toLong(), missingChance = 15)
            Difficulty.ELEMENTARY -> {
                val divisor = if (random.chance(80)) random.range(2, 9) else random.range(1, 10)
                exact(divisor.toLong(), random.range(1, 10).toLong(), missingChance = 20)
            }
            Difficulty.INTERMEDIATE -> exact(random.range(2, 12).toLong(), random.range(2, 12).toLong(), missingChance = 20)
            Difficulty.ADVANCED -> if (options.divisionRemainders && random.chance(70)) {
                withRemainder()
            } else {
                exact(random.range(2, 9).toLong(), random.range(12, 99).toLong(), missingChance = 0)
            }
        }
    }

    /** Built from a multiplication pair, so the answer is always a whole number. */
    private fun exact(divisor: Long, quotient: Long, missingChance: Int): Question {
        val dividend = divisor * quotient
        val key = "DIV_${dividend}_$divisor"
        val explanation = UiText.of(TextKey.EXPLAIN_DIVISION, divisor, quotient, dividend)
        val visual = if (dividend <= 60) Visual.EqualGroups(divisor.toInt(), quotient.toInt()) else null
        if (random.chance(missingChance)) {
            val missingDividend = random.nextBoolean()
            val tokens = if (missingDividend) listOf(Tok.blank, Tok.divide, Tok.n(divisor), Tok.equals, Tok.n(quotient))
            else listOf(Tok.n(dividend), Tok.divide, Tok.blank, Tok.equals, Tok.n(quotient))
            val answer = if (missingDividend) dividend else divisor
            return Question(
                topic = Topic.DIVISION, difficulty = Difficulty.BEGINNER, factKey = key,
                instruction = UiText.of(TextKey.Q_FIND_MISSING),
                prompt = Prompt.Equation(tokens),
                answer = whole(answer),
                inputKind = InputKind.WHOLE,
                nearMisses = if (missingDividend) wholes(dividend + divisor, dividend - divisor, divisor + quotient, dividend + 1)
                else wholes(divisor + 1, divisor - 1, quotient, divisor + 2),
                hint = if (missingDividend) UiText.of(TextKey.HINT_MISSING_DIVIDEND, divisor, quotient)
                else UiText.of(TextKey.HINT_MISSING_DIVISOR, quotient, dividend),
                explanation = explanation,
                visual = visual,
            )
        }
        val hint = if (dividend >= 100 && divisor < 10) UiText.of(TextKey.HINT_DIV_LONG)
        else UiText.of(TextKey.HINT_DIV_ASK, divisor, dividend)
        return Question(
            topic = Topic.DIVISION, difficulty = Difficulty.BEGINNER, factKey = key,
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.n(dividend), Tok.divide, Tok.n(divisor), Tok.equals, Tok.blank)),
            answer = whole(quotient),
            inputKind = InputKind.WHOLE,
            nearMisses = wholes(listOfNotNull(quotient + 1, quotient - 1, quotient + 2, quotient - 2, if (divisor != quotient) divisor else null, quotient + 10)),
            hint = hint,
            explanation = explanation,
            visual = visual,
        )
    }

    private fun withRemainder(): Question {
        val divisor = random.range(2, 9).toLong()
        val quotient = random.range(2, 12).toLong()
        val remainder = random.range(1, divisor.toInt() - 1).toLong()
        val dividend = divisor * quotient + remainder
        val product = divisor * quotient
        val misses = buildList {
            add(Answer.WithRemainder(quotient + 1, remainder))
            add(Answer.WithRemainder(quotient - 1, remainder))
            add(Answer.WithRemainder(quotient, remainder + 1))
            if (remainder > 1) add(Answer.WithRemainder(quotient, remainder - 1))
            if (divisor - remainder != remainder) add(Answer.WithRemainder(quotient, divisor - remainder))
        }
        return Question(
            topic = Topic.DIVISION, difficulty = Difficulty.ADVANCED,
            factKey = "DIVR_${dividend}_$divisor",
            instruction = UiText.of(TextKey.Q_SOLVE_REMAINDER),
            prompt = Prompt.Equation(listOf(Tok.n(dividend), Tok.divide, Tok.n(divisor), Tok.equals, Tok.blank)),
            answer = Answer.WithRemainder(quotient, remainder),
            inputKind = InputKind.REMAINDER,
            nearMisses = misses,
            hint = UiText.of(TextKey.HINT_DIV_REMAINDER, divisor, dividend),
            explanation = UiText.of(TextKey.EXPLAIN_REMAINDER, divisor, quotient, product, dividend, remainder),
            visual = if (dividend <= 60) Visual.EqualGroups(divisor.toInt(), quotient.toInt(), remainder.toInt()) else null,
        )
    }
}

internal class ExponentGenerator(private val random: Random) {

    fun create(difficulty: Difficulty): Question = when (difficulty) {
        Difficulty.BEGINNER -> square(random.range(1, 10))
        Difficulty.ELEMENTARY -> when (random.nextInt(10)) {
            in 0..3 -> square(random.range(1, 12))
            in 4..6 -> cube(random.range(1, 5))
            else -> root(random.range(1, 10))
        }
        Difficulty.INTERMEDIATE -> when (random.nextInt(4)) {
            0 -> generalPower()
            1 -> root(random.range(1, 15))
            2 -> square(random.range(1, 15))
            else -> cube(random.range(1, 6))
        }
        Difficulty.ADVANCED -> mixed()
    }

    private fun square(b: Int): Question = power(b, 2)

    private fun cube(b: Int): Question = power(b, 3)

    private fun generalPower(): Question {
        val (base, exponent) = random.pick(
            listOf(
                2 to random.range(0, 10), 3 to random.range(0, 5), 10 to random.range(0, 6),
                5 to random.range(0, 4), 4 to random.range(0, 4), random.range(2, 9) to 0, random.range(2, 20) to 1,
            ),
        )
        return power(base, exponent)
    }

    private fun power(base: Int, exponent: Int): Question {
        val value = pow(base.toLong(), exponent)
        val hint = when (exponent) {
            0 -> UiText.of(TextKey.HINT_POWER_ZERO)
            1 -> UiText.of(TextKey.HINT_POWER_ONE)
            2 -> UiText.of(TextKey.HINT_SQUARE, base)
            3 -> UiText.of(TextKey.HINT_CUBE, base)
            else -> UiText.of(TextKey.HINT_POWER, base, exponent)
        }
        val expanded = if (exponent in 2..5) List(exponent) { base }.joinToString(" × ") + " = " else ""
        val misses = wholes(
            listOfNotNull(
                base.toLong() * exponent, pow(base.toLong() + 1, exponent), pow(base.toLong() - 1, exponent),
                value + 1, value - 1, pow(base.toLong(), exponent + 1), if (exponent > 0) pow(base.toLong(), exponent - 1) else null,
            ),
        )
        return Question(
            topic = Topic.EXPONENTS, difficulty = Difficulty.BEGINNER,
            factKey = "EXP_${base}_$exponent",
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.pow(base, exponent), Tok.equals, Tok.blank)),
            answer = whole(value),
            inputKind = InputKind.WHOLE,
            nearMisses = misses,
            hint = hint,
            explanation = UiText.of(TextKey.EXPLAIN_EQUATION, "$base${superscript(exponent)} = $expanded$value"),
            visual = when {
                exponent == 2 && base in 1..10 -> Visual.Square(base)
                exponent == 3 && base in 1..5 -> Visual.Square(base, cube = true)
                else -> null
            },
        )
    }

    private fun root(k: Int): Question {
        val n = k * k
        return Question(
            topic = Topic.EXPONENTS, difficulty = Difficulty.BEGINNER,
            factKey = "ROOT_$n",
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.root(n), Tok.equals, Tok.blank)),
            answer = whole(k),
            inputKind = InputKind.WHOLE,
            nearMisses = wholes(listOfNotNull(k + 1L, k - 1L, k + 2L, if (n % 2 == 0 && n / 2 != k) n / 2L else null, k * 2L)),
            hint = UiText.of(TextKey.HINT_ROOT, n),
            explanation = UiText.of(TextKey.EXPLAIN_ROOT, n, k),
            visual = if (k in 1..10) Visual.Square(k) else null,
        )
    }

    /** Order of operations with powers and roots: `3² + 4²`, `√64 × 3`, `2³ + √9`. */
    private fun mixed(): Question {
        val hint = UiText.of(TextKey.HINT_MIXED_ORDER)
        return when (random.nextInt(3)) {
            0 -> {
                val a = random.range(1, 9)
                val b = random.range(1, 9)
                val value = a * a + b * b
                mixedQuestion(
                    "EXPMIX_SQ_${min(a, b)}_${max(a, b)}",
                    listOf(Tok.pow(a, 2), Tok.plus, Tok.pow(b, 2), Tok.equals, Tok.blank),
                    value, wholes(listOf((a + b) * (a + b), 2L * (a + b), value + 1L, value - 1L).map { it.toLong() }), hint,
                    "$a² + $b² = ${a * a} + ${b * b} = $value",
                )
            }
            1 -> {
                val k = random.range(2, 12)
                val m = random.range(2, 9)
                val value = k * m
                mixedQuestion(
                    "EXPMIX_RT_${k}_$m",
                    listOf(Tok.root(k * k), Tok.times, Tok.n(m), Tok.equals, Tok.blank),
                    value, wholes(listOf(k * k * m, value + m, value - m, value + 1).map { it.toLong() }), hint,
                    "√${k * k} × $m = $k × $m = $value",
                )
            }
            else -> {
                val a = random.range(1, 5)
                val k = random.range(1, 10)
                val value = a * a * a + k
                mixedQuestion(
                    "EXPMIX_CR_${a}_$k",
                    listOf(Tok.pow(a, 3), Tok.plus, Tok.root(k * k), Tok.equals, Tok.blank),
                    value, wholes(listOf(3 * a + k, a * a * a + k * k, value + 1, value - 1).map { it.toLong() }), hint,
                    "$a³ + √${k * k} = ${a * a * a} + $k = $value",
                )
            }
        }
    }

    private fun mixedQuestion(
        key: String,
        tokens: List<com.ashitakalax.mathsprint.domain.model.MathToken>,
        value: Int,
        misses: List<Answer>,
        hint: UiText,
        working: String,
    ) = Question(
        topic = Topic.EXPONENTS, difficulty = Difficulty.ADVANCED, factKey = key,
        instruction = UiText.of(TextKey.Q_SOLVE),
        prompt = Prompt.Equation(tokens),
        answer = whole(value),
        inputKind = InputKind.WHOLE,
        nearMisses = misses,
        hint = hint,
        explanation = UiText.of(TextKey.EXPLAIN_EQUATION, working),
    )

    private fun superscript(exponent: Int) = com.ashitakalax.mathsprint.domain.math.MathFormat.superscript(exponent.toLong())

    companion object {
        fun pow(base: Long, exponent: Int): Long {
            var result = 1L
            repeat(exponent) { result = Math.multiplyExact(result, base) }
            return result
        }
    }
}
