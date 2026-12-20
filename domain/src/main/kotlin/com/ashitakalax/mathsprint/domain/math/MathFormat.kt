package com.ashitakalax.mathsprint.domain.math

import java.math.BigDecimal

/** The symbols the app shows. Minus is the real minus sign (U+2212), not a hyphen. */
object Symbols {
    const val PLUS = "+"
    const val MINUS = "−"
    const val TIMES = "×"
    const val DIVIDE = "÷"
    const val EQUALS = "="
    const val ROOT = "√"
    const val BLANK = "?"
}

object MathFormat {
    private val superscripts = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', '-' to '⁻',
    )

    /** A whole number with a real minus sign: `-5` → `−5`. */
    fun number(value: Long): String = if (value < 0) Symbols.MINUS + (-value) else value.toString()

    fun number(value: Int): String = number(value.toLong())

    /** A decimal without trailing zeros: `20.250` → `20.25`, `4.0` → `4`. */
    fun decimal(value: BigDecimal): String {
        val plain = value.stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString()
        return if (plain.startsWith("-")) Symbols.MINUS + plain.substring(1) else plain
    }

    fun fraction(value: Fraction): String {
        val s = value.toString()
        return if (s.startsWith("-")) Symbols.MINUS + s.substring(1) else s
    }

    fun mixed(value: Fraction): String {
        val s = value.toMixedString()
        return if (s.startsWith("-")) Symbols.MINUS + s.substring(1) else s
    }

    /** `3` → `³`, used for exponents written inline: `4²`. */
    fun superscript(value: Long): String = value.toString().map { superscripts[it] ?: it }.joinToString("")

    fun power(base: String, exponent: Long): String = base + superscript(exponent)
}
