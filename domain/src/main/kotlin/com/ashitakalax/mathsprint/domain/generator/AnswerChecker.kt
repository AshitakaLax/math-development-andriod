package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.InputKind
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.asFractionOrNull
import java.math.BigDecimal

enum class Verdict {
    CORRECT,
    WRONG,

    /** The right value, but not in simplest form: `2/4` when `1/2` is expected. */
    NOT_SIMPLIFIED,
}

object AnswerChecker {

    /**
     * Marks [given] against the question. Equal values count, however they are written (`20.250`
     * for `20.25`, `15/4` for `3 3/4`), except that a question that asks for simplest form says
     * [Verdict.NOT_SIMPLIFIED] for an unsimplified fraction unless [acceptEquivalentFractions].
     */
    fun check(question: Question, given: Answer, acceptEquivalentFractions: Boolean = false): Verdict {
        val expected = question.answer
        if (expected is Answer.Option || expected is Answer.WithRemainder) {
            return if (given == expected) Verdict.CORRECT else Verdict.WRONG
        }
        val want = expected.asFractionOrNull() ?: return Verdict.WRONG
        val got = given.asFractionOrNull() ?: return Verdict.WRONG
        if (!want.valueEquals(got)) return Verdict.WRONG
        val unsimplified = given is Answer.Frac && given.value.denominator != 1L && !given.value.isSimplified
        return if (unsimplified && question.requireSimplest && !acceptEquivalentFractions) Verdict.NOT_SIMPLIFIED else Verdict.CORRECT
    }
}

/**
 * What the learner has typed, box by box. [whole] holds a plain number, the quotient of a
 * remainder answer, or the whole part of a mixed number.
 */
data class AnswerInput(
    val whole: String = "",
    val numerator: String = "",
    val denominator: String = "",
    val remainder: String = "",
    val negative: Boolean = false,
) {
    val isEmpty: Boolean get() = whole.isEmpty() && numerator.isEmpty() && denominator.isEmpty() && remainder.isEmpty()

    /** The answer the boxes hold for [kind], or null while they are incomplete. */
    fun toAnswer(kind: InputKind): Answer? = try {
        when (kind) {
            InputKind.WHOLE -> whole.takeIf { it.isNotEmpty() && it != "." }?.let {
                if (it.contains('.')) Answer.Decimal(signed(BigDecimal(it))) else Answer.Whole(signed(it.toLong()))
            }
            InputKind.DECIMAL -> whole.takeIf { it.isNotEmpty() && it != "." }?.let { Answer.Decimal(signed(BigDecimal(it))) }
            InputKind.FRACTION, InputKind.MIXED -> fraction()
            InputKind.REMAINDER -> if (whole.isEmpty()) null
            else Answer.WithRemainder(whole.toLong(), remainder.ifEmpty { "0" }.toLong())
            InputKind.OPTION -> null
        }
    } catch (_: NumberFormatException) {
        null
    } catch (_: ArithmeticException) {
        null
    }

    private fun fraction(): Answer? {
        if (numerator.isEmpty() && denominator.isEmpty()) {
            return whole.takeIf { it.isNotEmpty() }?.let { Answer.Whole(signed(it.toLong())) }
        }
        if (numerator.isEmpty() || denominator.isEmpty()) return null
        val d = denominator.toLong()
        if (d == 0L) return null
        val f = if (whole.isEmpty()) Fraction.of(numerator.toLong(), d) else Fraction.mixed(whole.toLong(), numerator.toLong(), d)
        return Answer.Frac(if (negative) -f else f, mixed = whole.isNotEmpty())
    }

    private fun signed(value: Long) = if (negative) -value else value
    private fun signed(value: BigDecimal): BigDecimal = if (negative) value.negate() else value
}
