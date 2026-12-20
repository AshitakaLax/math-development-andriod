package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.math.MathFormat
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.MathToken
import java.math.BigDecimal
import kotlin.random.Random

/** Settings that change what the generator may ask. */
data class GeneratorOptions(
    /** Advanced subtraction may go below zero, such as `4 − 9 = −5`. */
    val allowNegatives: Boolean = false,
    /** Advanced division asks for remainders, such as `17 ÷ 5 = 3 R 2`. */
    val divisionRemainders: Boolean = false,
    /** Practice one times or division table, such as the 7s. */
    val focusTable: Int? = null,
    /** With [focusTable]: go through the table in order instead of shuffled. */
    val focusOrdered: Boolean = false,
    /** The largest second factor for a focused table. */
    val maxTable: Int = 12,
)

internal fun Random.range(low: Int, high: Int): Int = if (high <= low) low else nextInt(low, high + 1)

internal fun Random.range(low: Long, high: Long): Long = if (high <= low) low else nextLong(low, high + 1)

internal fun Random.chance(percent: Int): Boolean = nextInt(100) < percent

internal fun <T> Random.pick(vararg items: T): T = items[nextInt(items.size)]

internal fun <T> Random.pick(items: List<T>): T = items[nextInt(items.size)]

/** Shorthand for building equation tokens. */
internal object Tok {
    fun n(value: Long): MathToken = MathToken.Num(MathFormat.number(value))
    fun n(value: Int): MathToken = n(value.toLong())
    fun d(value: BigDecimal): MathToken = MathToken.Num(MathFormat.decimal(value))
    fun f(value: Fraction): MathToken = MathToken.Frac(value.numerator.toString(), value.denominator.toString())
    fun mixed(value: Fraction): MathToken =
        if (value.isProper || value.isWhole) f(value)
        else value.fractionalPart.let { MathToken.Frac(it.numerator.toString(), it.denominator.toString(), value.wholePart.toString()) }
    fun pow(base: Int, exponent: Int): MathToken = MathToken.Power(base.toString(), exponent.toString())
    fun root(radicand: Int): MathToken = MathToken.Root(radicand.toString())

    val plus: MathToken = MathToken.Op(Symbols.PLUS)
    val minus: MathToken = MathToken.Op(Symbols.MINUS)
    val times: MathToken = MathToken.Op(Symbols.TIMES)
    val divide: MathToken = MathToken.Op(Symbols.DIVIDE)
    val equals: MathToken = MathToken.Op(Symbols.EQUALS)
    val blank: MathToken = MathToken.Blank
}

internal fun whole(value: Long): Answer = Answer.Whole(value)
internal fun whole(value: Int): Answer = Answer.Whole(value.toLong())
internal fun wholes(vararg values: Long): List<Answer> = values.map { Answer.Whole(it) }
internal fun wholes(values: List<Long>): List<Answer> = values.map { Answer.Whole(it) }

/** Reverses the digits of a two- or three-digit number: a common slip, such as 65 for 56. */
internal fun swapDigits(value: Long): Long? {
    if (value < 10) return null
    val reversed = value.toString().reversed().toLong()
    return if (reversed == value || reversed.toString().length != value.toString().length) null else reversed
}

/** Column addition that forgets every carry: 47 + 38 → 75. */
internal fun addWithoutCarry(a: Long, b: Long): Long {
    var x = a
    var y = b
    var place = 1L
    var result = 0L
    while (x > 0 || y > 0) {
        result += ((x % 10 + y % 10) % 10) * place
        x /= 10
        y /= 10
        place *= 10
    }
    return result
}

/** Column subtraction that takes the smaller digit from the larger in every column: 62 − 28 → 46. */
internal fun subtractWithoutBorrow(a: Long, b: Long): Long {
    var x = a
    var y = b
    var place = 1L
    var result = 0L
    while (x > 0 || y > 0) {
        result += kotlin.math.abs(x % 10 - y % 10) * place
        x /= 10
        y /= 10
        place *= 10
    }
    return result
}

/** A string of the form `a + b = c`, for explanations. */
internal fun equation(vararg parts: Any): String = parts.joinToString(" ") { part ->
    when (part) {
        is Long -> MathFormat.number(part)
        is Int -> MathFormat.number(part)
        is BigDecimal -> MathFormat.decimal(part)
        is Fraction -> MathFormat.fraction(part)
        else -> part.toString()
    }
}
