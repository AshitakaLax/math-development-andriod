package com.ashitakalax.mathsprint.domain.math

import kotlin.math.abs

/**
 * An exact fraction. It keeps the form it was given, so `2/4` stays `2/4` until [simplified] is
 * called: the game needs to know when a learner typed an unsimplified answer.
 *
 * The sign always lives in the numerator. Arithmetic returns simplified results and throws
 * [ArithmeticException] on overflow rather than wrapping around.
 */
class Fraction private constructor(val numerator: Long, val denominator: Long) : Comparable<Fraction> {

    val isWhole: Boolean get() = numerator % denominator == 0L
    val isSimplified: Boolean get() = gcd(abs(numerator), denominator) == 1L || numerator == 0L && denominator == 1L
    val isNegative: Boolean get() = numerator < 0
    val isProper: Boolean get() = abs(numerator) < denominator

    fun simplified(): Fraction {
        if (numerator == 0L) return ZERO
        val g = gcd(abs(numerator), denominator)
        return Fraction(numerator / g, denominator / g)
    }

    /** The whole part of a mixed number, rounded towards zero: `7/2` → 3. */
    val wholePart: Long get() = numerator / denominator

    /** The fraction left after the whole part, always non-negative: `-7/2` → `1/2`. */
    val fractionalPart: Fraction get() = Fraction(abs(numerator % denominator), denominator)

    operator fun plus(other: Fraction): Fraction = of(
        Math.addExact(Math.multiplyExact(numerator, other.denominator), Math.multiplyExact(other.numerator, denominator)),
        Math.multiplyExact(denominator, other.denominator),
    ).simplified()

    operator fun minus(other: Fraction): Fraction = this + (-other)

    operator fun times(other: Fraction): Fraction = of(
        Math.multiplyExact(numerator, other.numerator),
        Math.multiplyExact(denominator, other.denominator),
    ).simplified()

    operator fun div(other: Fraction): Fraction {
        if (other.numerator == 0L) throw ArithmeticException("Division by zero")
        return of(Math.multiplyExact(numerator, other.denominator), Math.multiplyExact(denominator, other.numerator)).simplified()
    }

    operator fun unaryMinus(): Fraction = Fraction(Math.negateExact(numerator), denominator)

    fun reciprocal(): Fraction = of(denominator, numerator)

    /** Raises to a whole power; a negative power gives the reciprocal. */
    fun pow(exponent: Int): Fraction {
        if (exponent < 0) return reciprocal().pow(-exponent)
        var result = ONE
        repeat(exponent) { result = result * this }
        return result
    }

    /** True when both fractions have the same value, however they are written: `1/2` and `2/4`. */
    fun valueEquals(other: Fraction): Boolean =
        Math.multiplyExact(numerator, other.denominator) == Math.multiplyExact(other.numerator, denominator)

    override fun compareTo(other: Fraction): Int =
        Math.multiplyExact(numerator, other.denominator).compareTo(Math.multiplyExact(other.numerator, denominator))

    fun toDouble(): Double = numerator.toDouble() / denominator

    /** `3/4`, or `5` for a whole number. */
    override fun toString(): String = if (denominator == 1L) numerator.toString() else "$numerator/$denominator"

    /** `1 1/2` for improper fractions, otherwise the same as [toString]. */
    fun toMixedString(): String {
        if (isWhole || isProper) return simplifiedIfWhole().toString()
        val sign = if (numerator < 0) "-" else ""
        val frac = fractionalPart
        return "$sign${abs(wholePart)} ${frac.numerator}/${frac.denominator}"
    }

    private fun simplifiedIfWhole(): Fraction = if (isWhole) of(numerator / denominator) else this

    override fun equals(other: Any?): Boolean =
        other is Fraction && other.numerator == numerator && other.denominator == denominator

    override fun hashCode(): Int = 31 * numerator.hashCode() + denominator.hashCode()

    companion object {
        val ZERO = Fraction(0, 1)
        val ONE = Fraction(1, 1)

        /** Builds `n/d` without simplifying. The sign moves to the numerator. */
        fun of(numerator: Long, denominator: Long = 1): Fraction {
            if (denominator == 0L) throw ArithmeticException("Denominator is zero")
            return if (denominator < 0) Fraction(Math.negateExact(numerator), Math.negateExact(denominator))
            else Fraction(numerator, denominator)
        }

        fun of(numerator: Int, denominator: Int = 1): Fraction = of(numerator.toLong(), denominator.toLong())

        /** A mixed number such as `1 1/2`; a negative [whole] makes the whole value negative. */
        fun mixed(whole: Long, numerator: Long, denominator: Long): Fraction {
            val magnitude = Math.addExact(Math.multiplyExact(abs(whole), denominator), numerator)
            return of(if (whole < 0) -magnitude else magnitude, denominator)
        }

        /** Parses `3/4`, `-3/4`, `1 1/2` or `5`. Returns null for anything else. */
        fun parse(text: String): Fraction? {
            val t = text.trim().replace('−', '-')
            if (t.isEmpty()) return null
            return try {
                val parts = t.split(Regex("\\s+"))
                when (parts.size) {
                    1 -> parseSimple(parts[0])
                    2 -> {
                        val whole = parts[0].toLong()
                        val frac = parseSimple(parts[1]) ?: return null
                        if (frac.numerator < 0) return null
                        mixed(whole, frac.numerator, frac.denominator)
                    }
                    else -> null
                }
            } catch (_: NumberFormatException) {
                null
            } catch (_: ArithmeticException) {
                null
            }
        }

        private fun parseSimple(text: String): Fraction? {
            val slash = text.indexOf('/')
            if (slash < 0) return of(text.toLong())
            val n = text.substring(0, slash).toLong()
            val d = text.substring(slash + 1).toLong()
            if (d <= 0) return null
            return of(n, d)
        }
    }
}

tailrec fun gcd(a: Long, b: Long): Long = if (b == 0L) abs(a) else gcd(b, a % b)

fun gcd(a: Int, b: Int): Int = gcd(a.toLong(), b.toLong()).toInt()

fun lcm(a: Long, b: Long): Long = if (a == 0L || b == 0L) 0 else abs(Math.multiplyExact(a / gcd(a, b), b))

fun lcm(a: Int, b: Int): Int = lcm(a.toLong(), b.toLong()).toInt()
