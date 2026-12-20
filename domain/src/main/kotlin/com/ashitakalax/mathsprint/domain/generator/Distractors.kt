package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.sameValueAs
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.random.Random

/**
 * Builds multiple-choice options. The wrong ones come from the question's near misses, the
 * mistakes learners really make, and must look believable: close to the answer, never negative
 * when the answer is not, and never another way of writing the right answer.
 */
object Distractors {

    fun choices(question: Question, random: Random, count: Int = 4): List<Answer> {
        question.fixedOptions?.let { return it }
        val answer = question.answer
        val wrong = mutableListOf<Answer>()
        fun offer(candidate: Answer) {
            if (wrong.size >= count - 1) return
            if (!isPlausible(candidate, answer)) return
            if (candidate.sameValueAs(answer) || wrong.any { it.sameValueAs(candidate) }) return
            wrong += candidate
        }
        question.nearMisses.shuffled(random).forEach(::offer)
        fallback(answer).forEach(::offer)
        val options = (wrong + answer).toMutableList()
        options.shuffle(random)
        return options
    }

    /** Removes two wrong options: the 50/50 hint. Returns the options that stay, in order. */
    fun fiftyFifty(options: List<Answer>, answer: Answer, random: Random): List<Answer> {
        val wrong = options.filterNot { it.sameValueAs(answer) }.shuffled(random)
        val removed = wrong.take((options.size - 2).coerceAtLeast(0)).toSet()
        return options.filterNot { it in removed }
    }

    internal fun isPlausible(candidate: Answer, answer: Answer): Boolean = when {
        candidate is Answer.Whole && answer is Answer.Whole -> {
            val a = answer.value
            val c = candidate.value
            (c >= 0 || a < 0) && abs(c - a) <= maxOf(10L, abs(a) * 6 / 10 + 2)
        }
        candidate is Answer.Decimal && answer is Answer.Decimal ->
            (candidate.value.signum() >= 0 || answer.value.signum() < 0) &&
                (candidate.value - answer.value).abs() <= answer.value.abs().max(BigDecimal.TEN)
        candidate is Answer.Frac && answer is Answer.Frac -> candidate.value.denominator <= 100 && !candidate.value.isNegative
        candidate is Answer.WithRemainder && answer is Answer.WithRemainder -> candidate.quotient >= 0 && candidate.remainder >= 0
        else -> candidate::class == answer::class
    }

    /** Near neighbours used when a question has too few near misses of its own. */
    private fun fallback(answer: Answer): List<Answer> = when (answer) {
        is Answer.Whole -> {
            val a = answer.value
            listOf(1L, -1L, 2L, -2L, 3L, -3L, 10L, -10L, 4L, 5L).map { Answer.Whole(a + it) }
        }
        is Answer.Decimal -> listOf("0.1", "-0.1", "1", "-1", "0.5", "-0.5", "0.01").map { Answer.Decimal(answer.value + BigDecimal(it)) }
        is Answer.Frac -> {
            val f = answer.value
            listOf(
                Fraction.of(f.numerator + 1, f.denominator), Fraction.of(f.numerator + 1, f.denominator + 1),
                Fraction.of(f.numerator, f.denominator + 2), Fraction.of(f.numerator + 2, f.denominator),
                Fraction.of(f.numerator * 2 + 1, f.denominator * 2),
            ).map { Answer.Frac(it.simplified(), answer.mixed) }
        }
        is Answer.WithRemainder -> listOf(
            Answer.WithRemainder(answer.quotient + 1, answer.remainder),
            Answer.WithRemainder(answer.quotient, answer.remainder + 1),
            Answer.WithRemainder(answer.quotient + 1, answer.remainder + 1),
            Answer.WithRemainder((answer.quotient - 1).coerceAtLeast(0), answer.remainder),
        )
        is Answer.Option -> emptyList()
    }
}
