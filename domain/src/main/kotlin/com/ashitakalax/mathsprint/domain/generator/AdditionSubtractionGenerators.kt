package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.InputKind
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.Visual
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import java.math.BigDecimal
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

internal class AdditionGenerator(private val random: Random) {

    fun create(difficulty: Difficulty): Question = when (difficulty) {
        Difficulty.BEGINNER -> {
            val a = random.range(0, 10)
            twoTerms(a.toLong(), random.range(0, 10 - a).toLong(), missingChance = 15)
        }
        Difficulty.ELEMENTARY -> if (random.chance(70)) {
            // Facts that bridge ten, such as 8 + 7.
            val a = random.range(2, 9)
            twoTerms(a.toLong(), random.range(max(2, 11 - a), 9).toLong(), missingChance = 25)
        } else {
            val a = random.range(10, 18)
            twoTerms(a.toLong(), random.range(1, 20 - a).toLong(), missingChance = 25)
        }
        Difficulty.INTERMEDIATE -> twoTerms(random.range(10, 99).toLong(), random.range(10, 99).toLong(), missingChance = 20)
        Difficulty.ADVANCED -> when (random.nextInt(3)) {
            0 -> twoTerms(random.range(100, 999).toLong(), random.range(100, 999).toLong(), missingChance = 10)
            1 -> threeTerms()
            else -> decimals()
        }
    }

    private fun twoTerms(a: Long, b: Long, missingChance: Int): Question {
        val sum = a + b
        val key = "ADD_${min(a, b)}_${max(a, b)}"
        val explanation = UiText.of(TextKey.EXPLAIN_EQUATION, equation(a, "+", b, "=", sum))
        if (random.chance(missingChance)) {
            val missingFirst = random.nextBoolean()
            val known = if (missingFirst) b else a
            val unknown = if (missingFirst) a else b
            val tokens = if (missingFirst) listOf(Tok.blank, Tok.plus, Tok.n(b), Tok.equals, Tok.n(sum))
            else listOf(Tok.n(a), Tok.plus, Tok.blank, Tok.equals, Tok.n(sum))
            return Question(
                topic = Topic.ADDITION, difficulty = Difficulty.BEGINNER, factKey = key,
                instruction = UiText.of(TextKey.Q_FIND_MISSING),
                prompt = Prompt.Equation(tokens),
                answer = whole(unknown),
                inputKind = InputKind.WHOLE,
                nearMisses = wholes(unknown + 1, unknown - 1, unknown + 2, unknown - 2, sum, unknown + 10),
                hint = UiText.of(TextKey.HINT_MISSING_ADDEND, sum, known),
                explanation = explanation,
            )
        }
        return Question(
            topic = Topic.ADDITION, difficulty = Difficulty.BEGINNER, factKey = key,
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.n(a), Tok.plus, Tok.n(b), Tok.equals, Tok.blank)),
            answer = whole(sum),
            inputKind = InputKind.WHOLE,
            nearMisses = additionMisses(a, b),
            hint = additionHint(a, b),
            explanation = explanation,
            visual = if (sum <= 20) Visual.NumberLine(0, max(10, sum), max(a, b), min(a, b)) else null,
        )
    }

    private fun threeTerms(): Question {
        val terms = List(3) { random.range(10, 50).toLong() }
        val sum = terms.sum()
        val firstTwo = terms[0] + terms[1]
        return Question(
            topic = Topic.ADDITION, difficulty = Difficulty.ADVANCED,
            factKey = "ADD3_" + terms.sorted().joinToString("_"),
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(
                listOf(Tok.n(terms[0]), Tok.plus, Tok.n(terms[1]), Tok.plus, Tok.n(terms[2]), Tok.equals, Tok.blank),
            ),
            answer = whole(sum),
            inputKind = InputKind.WHOLE,
            nearMisses = wholes(sum + 1, sum - 1, sum + 10, sum - 10, firstTwo + addWithoutCarry(0, terms[2]), sum + 2),
            hint = UiText.of(TextKey.HINT_ADD_THREE, terms[0], terms[1], firstTwo, terms[2]),
            explanation = UiText.of(TextKey.EXPLAIN_EQUATION, equation(terms[0], "+", terms[1], "+", terms[2], "=", sum)),
        )
    }

    private fun decimals(): Question {
        val a = BigDecimal.valueOf(random.range(10, 300).toLong(), 1)
        val b = if (random.nextBoolean()) BigDecimal.valueOf(random.range(100, 2000).toLong(), 2)
        else BigDecimal.valueOf(random.range(10, 300).toLong(), 1)
        val sum = a + b
        val misses = listOf("1", "-1", "0.1", "-0.1", "0.01", "10").map { Answer.Decimal(sum + BigDecimal(it)) }
        return Question(
            topic = Topic.ADDITION, difficulty = Difficulty.ADVANCED,
            factKey = "ADDD_${a.toPlainString()}_${b.toPlainString()}",
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.d(a), Tok.plus, Tok.d(b), Tok.equals, Tok.blank)),
            answer = Answer.Decimal(sum),
            inputKind = InputKind.DECIMAL,
            nearMisses = misses,
            hint = UiText.of(TextKey.HINT_DECIMAL_LINE_UP),
            explanation = UiText.of(TextKey.EXPLAIN_EQUATION, equation(a, "+", b, "=", sum)),
        )
    }

    companion object {
        fun additionMisses(a: Long, b: Long): List<Answer> {
            val s = a + b
            return wholes(listOfNotNull(s + 1, s - 1, s + 2, s - 2, s + 10, s - 10, swapDigits(s), addWithoutCarry(a, b)))
        }

        /** A hint that teaches a strategy for this sum instead of giving it away. */
        fun additionHint(a: Long, b: Long): UiText {
            val big = max(a, b)
            val small = min(a, b)
            return when {
                small == 0L -> UiText.of(TextKey.HINT_ADD_ZERO)
                a == b && a <= 10 -> UiText.of(TextKey.HINT_ADD_DOUBLE, a)
                big < 10 && a + b > 10 -> {
                    val need = 10 - big
                    UiText.of(TextKey.HINT_MAKE_TEN, big, small, need, small - need)
                }
                a + b <= 10 || (small < 10 && big % 10 + small < 10) -> UiText.of(TextKey.HINT_COUNT_ON, big, small)
                big < 100 -> {
                    val tensA = a / 10 * 10
                    val tensB = b / 10 * 10
                    val onesA = a % 10
                    val onesB = b % 10
                    UiText.of(TextKey.HINT_ADD_TENS_ONES, tensA, tensB, tensA + tensB, onesA, onesB, onesA + onesB)
                }
                else -> UiText.of(TextKey.HINT_ADD_COLUMNS)
            }
        }
    }
}

internal class SubtractionGenerator(private val random: Random, private val options: GeneratorOptions) {

    fun create(difficulty: Difficulty): Question = when (difficulty) {
        Difficulty.BEGINNER -> {
            val a = random.range(1, 10)
            twoTerms(a.toLong(), random.range(0, a).toLong(), missingChance = 15)
        }
        Difficulty.ELEMENTARY -> {
            val a = random.range(11, 20)
            val ones = a % 10
            val b = if (random.chance(70) && ones < 9) random.range(ones + 1, 9) else random.range(2, a - 1)
            twoTerms(a.toLong(), b.toLong(), missingChance = 25)
        }
        Difficulty.INTERMEDIATE -> {
            val a = random.range(30, 99)
            val onesA = a % 10
            val tensA = a / 10
            val b = if (random.chance(70) && onesA < 9) random.range(1, tensA - 1) * 10 + random.range(onesA + 1, 9)
            else random.range(11, a - 1)
            twoTerms(a.toLong(), b.toLong(), missingChance = 20)
        }
        Difficulty.ADVANCED -> when (random.nextInt(3)) {
            0 -> {
                val a = random.range(200, 999)
                twoTerms(a.toLong(), random.range(100, a - 1).toLong(), missingChance = 10)
            }
            1 -> decimals()
            else -> if (options.allowNegatives) {
                val a = random.range(0, 10)
                twoTerms(a.toLong(), random.range(a + 1, 20).toLong(), missingChance = 0)
            } else {
                val a = random.range(200, 999)
                twoTerms(a.toLong(), random.range(100, a - 1).toLong(), missingChance = 10)
            }
        }
    }

    private fun twoTerms(a: Long, b: Long, missingChance: Int): Question {
        val difference = a - b
        val key = "SUB_${a}_$b"
        val explanation = UiText.of(TextKey.EXPLAIN_EQUATION, equation(a, "−", b, "=", difference))
        if (difference >= 0 && random.chance(missingChance)) {
            val missingFirst = random.nextBoolean()
            val tokens: List<MathToken>
            val answer: Long
            val hint: UiText
            if (missingFirst) {
                tokens = listOf(Tok.blank, Tok.minus, Tok.n(b), Tok.equals, Tok.n(difference))
                answer = a
                hint = UiText.of(TextKey.HINT_MISSING_MINUEND, difference, b)
            } else {
                tokens = listOf(Tok.n(a), Tok.minus, Tok.blank, Tok.equals, Tok.n(difference))
                answer = b
                hint = UiText.of(TextKey.HINT_MISSING_SUBTRAHEND, a, difference)
            }
            return Question(
                topic = Topic.SUBTRACTION, difficulty = Difficulty.BEGINNER, factKey = key,
                instruction = UiText.of(TextKey.Q_FIND_MISSING),
                prompt = Prompt.Equation(tokens),
                answer = whole(answer),
                inputKind = InputKind.WHOLE,
                nearMisses = wholes(answer + 1, answer - 1, answer + 2, answer - 2, answer + 10, a + b),
                hint = hint,
                explanation = explanation,
            )
        }
        return Question(
            topic = Topic.SUBTRACTION, difficulty = Difficulty.BEGINNER, factKey = key,
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.n(a), Tok.minus, Tok.n(b), Tok.equals, Tok.blank)),
            answer = whole(difference),
            inputKind = InputKind.WHOLE,
            nearMisses = subtractionMisses(a, b),
            hint = subtractionHint(a, b),
            explanation = explanation,
            visual = if (a <= 20) Visual.NumberLine(min(0, difference), max(10, a), a, -b) else null,
        )
    }

    private fun decimals(): Question {
        val a = BigDecimal.valueOf(random.range(50, 300).toLong(), 1)
        val b = BigDecimal.valueOf(random.range(100, a.movePointRight(2).toInt() - 1).toLong(), 2)
        val difference = a - b
        val misses = listOf("1", "-1", "0.1", "-0.1", "0.01", "-0.01").map { Answer.Decimal(difference + BigDecimal(it)) }
        return Question(
            topic = Topic.SUBTRACTION, difficulty = Difficulty.ADVANCED,
            factKey = "SUBD_${a.toPlainString()}_${b.toPlainString()}",
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.d(a), Tok.minus, Tok.d(b), Tok.equals, Tok.blank)),
            answer = Answer.Decimal(difference),
            inputKind = InputKind.DECIMAL,
            nearMisses = misses,
            hint = UiText.of(TextKey.HINT_DECIMAL_LINE_UP_ZEROS),
            explanation = UiText.of(TextKey.EXPLAIN_EQUATION, equation(a, "−", b, "=", difference)),
        )
    }

    companion object {
        fun subtractionMisses(a: Long, b: Long): List<Answer> {
            val d = a - b
            if (d < 0) return wholes(-d, d + 1, d - 1, d + 2, d - 2, a + b)
            return wholes(listOfNotNull(d + 1, d - 1, d + 2, d - 2, d + 10, d - 10, subtractWithoutBorrow(a, b), swapDigits(d)))
        }

        fun subtractionHint(a: Long, b: Long): UiText {
            val d = a - b
            return when {
                b == 0L -> UiText.of(TextKey.HINT_SUB_ZERO)
                a == b -> UiText.of(TextKey.HINT_SUB_SAME)
                d < 0 -> UiText.of(TextKey.HINT_SUB_NEGATIVE, a, b)
                a <= 10 -> UiText.of(TextKey.HINT_COUNT_BACK, a, b)
                a <= 20 && b < 10 && b > a % 10 -> UiText.of(TextKey.HINT_SUB_BRIDGE_TEN, a, a % 10, b - a % 10)
                d <= 5 -> UiText.of(TextKey.HINT_COUNT_UP, b, a)
                a < 100 && b % 10 > a % 10 -> UiText.of(TextKey.HINT_SUB_BORROW, a % 10, b % 10, a % 10 + 10)
                a < 100 -> UiText.of(TextKey.HINT_SUB_TENS_ONES, a, b / 10 * 10, b % 10)
                else -> UiText.of(TextKey.HINT_SUB_COLUMNS)
            }
        }
    }
}
