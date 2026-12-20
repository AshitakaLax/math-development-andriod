package com.ashitakalax.mathsprint.domain.model

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.math.MathFormat
import com.ashitakalax.mathsprint.domain.text.UiText
import java.math.BigDecimal

/** One generated question, with everything needed to show, check, hint and explain it. */
data class Question(
    val topic: Topic,
    val difficulty: Difficulty,
    /** Identifies the fact for mastery tracking, such as `MUL_7_8` (smaller factor first). */
    val factKey: String,
    val instruction: UiText,
    val prompt: Prompt,
    val answer: Answer,
    val inputKind: InputKind,
    /** Plausible wrong answers, from the mistakes learners really make; used for multiple choice. */
    val nearMisses: List<Answer>,
    val hint: UiText,
    val explanation: UiText,
    val visual: Visual? = null,
    /** When set, the only choices there are, such as "left group" and "right group". */
    val fixedOptions: List<Answer>? = null,
    /** An unsimplified fraction gets "Simplify your answer!" instead of a mark. */
    val requireSimplest: Boolean = false,
)

/** What kind of answer the learner gives, which decides the input boxes. */
enum class InputKind {
    WHOLE,
    DECIMAL,
    FRACTION,
    MIXED,
    REMAINDER,
    OPTION,
}

sealed interface Answer {
    data class Whole(val value: Long) : Answer

    /** A decimal, kept without trailing zeros so that equal values compare equal. */
    class Decimal(value: BigDecimal) : Answer {
        val value: BigDecimal = value.stripTrailingZeros()
        override fun equals(other: Any?) = other is Decimal && other.value.compareTo(value) == 0
        override fun hashCode() = value.toDouble().hashCode()
        override fun toString() = "Decimal(${value.toPlainString()})"
    }

    /** A fraction; [mixed] asks for it to be shown as a mixed number such as `3 3/4`. */
    data class Frac(val value: Fraction, val mixed: Boolean = false) : Answer

    data class WithRemainder(val quotient: Long, val remainder: Long) : Answer

    /** One of a question's fixed options, by position. */
    data class Option(val index: Int) : Answer
}

/** A plain-text form of an answer, for review lists, speech and tests. */
fun Answer.display(): String = when (this) {
    is Answer.Whole -> MathFormat.number(value)
    is Answer.Decimal -> MathFormat.decimal(value)
    is Answer.Frac -> if (mixed) MathFormat.mixed(value) else MathFormat.fraction(value)
    is Answer.WithRemainder -> "${MathFormat.number(quotient)} R ${MathFormat.number(remainder)}"
    is Answer.Option -> "#${index + 1}"
}

/** True when two answers have the same value, whatever form each is written in. */
fun Answer.sameValueAs(other: Answer): Boolean {
    val a = this.asFractionOrNull()
    val b = other.asFractionOrNull()
    if (a != null && b != null) return a.valueEquals(b)
    return this == other
}

internal fun Answer.asFractionOrNull(): Fraction? = when (this) {
    is Answer.Whole -> Fraction.of(value)
    is Answer.Frac -> value
    is Answer.Decimal -> decimalToFraction(value)
    else -> null
}

private fun decimalToFraction(value: BigDecimal): Fraction? = try {
    val scale = value.scale().coerceAtLeast(0)
    val unscaled = value.movePointRight(scale).longValueExact()
    Fraction.of(unscaled, BigDecimal.TEN.pow(scale).longValueExact())
} catch (_: ArithmeticException) {
    null
}

/** What the question shows. The UI draws each kind. */
sealed interface Prompt {
    /** An equation or expression, such as `7 × 8 = ?`. */
    data class Equation(val tokens: List<MathToken>) : Prompt

    /** "How many apples?" over a group of [count] objects. */
    data class CountObjects(val item: CountItem, val count: Int) : Prompt

    /** "One more / one less": a group of [start] objects that gains or loses [delta]. */
    data class ChangeObjects(val item: CountItem, val start: Int, val delta: Int) : Prompt

    /** Two groups side by side; the answer is the group with more (or fewer). */
    data class CompareGroups(val item: CountItem, val left: Int, val right: Int, val askFewer: Boolean) : Prompt

    /** A number sequence; a null term is the blank to fill. */
    data class Sequence(val terms: List<Long?>) : Prompt

    /** A shaded circle or bar: "What fraction is shaded?" */
    data class FractionPicture(val numerator: Int, val denominator: Int, val style: FractionStyle) : Prompt
}

enum class FractionStyle { PIE, BAR }

/** Objects for the counting questions. The emoji are all from Unicode 6–8, so API 24 draws them. */
enum class CountItem(val emoji: String) {
    APPLE("🍎"),
    STAR("⭐"),
    CHICK("🐤"),
    BALLOON("🎈"),
    BLOCK("🔷"),
    FISH("🐟"),
    FLOWER("🌸"),
    COOKIE("🍪"),
}

/** One piece of a written equation. A null part of a fraction is a blank box to fill. */
sealed interface MathToken {
    data class Num(val text: String) : MathToken
    data class Op(val symbol: String) : MathToken
    data class Frac(val numerator: String?, val denominator: String?, val whole: String? = null) : MathToken
    data class Power(val base: String, val exponent: String) : MathToken
    data class Root(val radicand: String) : MathToken
    data class Paren(val open: Boolean) : MathToken
    data class Symbol(val emoji: String) : MathToken
    data object Blank : MathToken
}

/** A picture that helps explain a question. */
sealed interface Visual {
    /** [rows] rows of [columns] dots: the picture of a multiplication. */
    data class DotArray(val rows: Int, val columns: Int) : Visual

    /** [groups] equal groups of [perGroup]: the picture of a division. */
    data class EqualGroups(val groups: Int, val perGroup: Int, val leftOver: Int = 0) : Visual

    /** A number line from [from] to [to] with a jump from [start] by [jump]. */
    data class NumberLine(val from: Long, val to: Long, val start: Long, val jump: Long) : Visual

    /** Fraction bars stacked to compare, such as 1/2 over 2/4. */
    data class FractionBars(val fractions: List<Fraction>) : Visual

    /** A [side] by [side] square of dots (or a cube), the picture of a power. */
    data class Square(val side: Int, val cube: Boolean = false) : Visual

    /** A row of [count] objects to count. */
    data class Objects(val item: CountItem, val count: Int) : Visual
}
