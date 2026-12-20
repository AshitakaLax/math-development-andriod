package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.math.MathFormat
import com.ashitakalax.mathsprint.domain.math.gcd
import com.ashitakalax.mathsprint.domain.math.lcm
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.FractionStyle
import com.ashitakalax.mathsprint.domain.model.InputKind
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.Visual
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import kotlin.random.Random

internal class FractionGenerator(private val random: Random) {

    fun create(difficulty: Difficulty): Question = when (difficulty) {
        Difficulty.BEGINNER -> if (random.nextBoolean()) picture() else likeAdd()
        Difficulty.ELEMENTARY -> when (random.nextInt(10)) {
            in 0..3 -> equivalent()
            in 4..6 -> simplify()
            else -> likeSubtract()
        }
        Difficulty.INTERMEDIATE -> when (random.nextInt(4)) {
            0 -> unlikeAdd(related = random.chance(60))
            1 -> unlikeSubtract()
            2 -> multiply()
            else -> ofWhole()
        }
        Difficulty.ADVANCED -> when (random.nextInt(5)) {
            0, 1 -> mixedAdd()
            2 -> mixedSubtract()
            3 -> divide()
            else -> unlikeAdd(related = false)
        }
    }

    private fun picture(): Question {
        val d = random.range(2, 8)
        val n = random.range(1, d - 1)
        val f = Fraction.of(n, d)
        return Question(
            topic = Topic.FRACTIONS, difficulty = Difficulty.BEGINNER,
            factKey = "FRA_PIC_${n}_$d",
            instruction = UiText.of(TextKey.Q_WHAT_FRACTION_SHADED),
            prompt = Prompt.FractionPicture(n, d, if (random.nextBoolean()) FractionStyle.PIE else FractionStyle.BAR),
            answer = Answer.Frac(f),
            inputKind = InputKind.FRACTION,
            nearMisses = fracs(Fraction.of(d - n, d), Fraction.of(n, d + 1), Fraction.of(d, n.coerceAtLeast(1)), Fraction.of(n + 1, d)),
            hint = UiText.of(TextKey.HINT_FRACTION_PICTURE),
            explanation = UiText.of(TextKey.EXPLAIN_FRACTION_PICTURE, n, d),
        )
    }

    private fun likeAdd(): Question {
        var d: Int
        var n1: Int
        var n2: Int
        var tries = 0
        do {
            d = random.range(3, 10)
            n1 = random.range(1, d - 2)
            n2 = random.range(1, d - 1 - n1)
            tries++
        } while (gcd(n1 + n2, d) != 1 && tries < 20)
        return operation(Fraction.of(n1, d), Fraction.of(n2, d), Op.ADD, TextKey.HINT_FRACTION_LIKE_ADD, Difficulty.BEGINNER)
    }

    private fun likeSubtract(): Question {
        val d = random.range(3, 10)
        val n1 = random.range(2, d)
        val n2 = random.range(1, n1 - 1)
        return operation(Fraction.of(n1, d), Fraction.of(n2, d), Op.SUBTRACT, TextKey.HINT_FRACTION_LIKE_SUBTRACT, Difficulty.ELEMENTARY)
    }

    /** `2/3 = __/9` or `2/3 = 6/__`: the answer is a whole number. */
    private fun equivalent(): Question {
        val base = properSimplified(2, 6)
        val k = random.range(2, 5).toLong()
        val bigN = base.numerator * k
        val bigD = base.denominator * k
        val askTop = random.nextBoolean()
        val tokens = listOf(
            Tok.f(base), Tok.equals,
            if (askTop) MathToken.Frac(null, bigD.toString()) else MathToken.Frac(bigN.toString(), null),
        )
        val answer = if (askTop) bigN else bigD
        val hint = if (askTop) UiText.of(TextKey.HINT_FRACTION_EQUIVALENT_TOP, base.denominator, k, bigD)
        else UiText.of(TextKey.HINT_FRACTION_EQUIVALENT_BOTTOM, base.numerator, k, bigN)
        return Question(
            topic = Topic.FRACTIONS, difficulty = Difficulty.ELEMENTARY,
            factKey = "FRA_EQ_${base.numerator}_${base.denominator}_$k",
            instruction = UiText.of(TextKey.Q_EQUIVALENT),
            prompt = Prompt.Equation(tokens),
            answer = whole(answer),
            inputKind = InputKind.WHOLE,
            nearMisses = wholes(answer + 1, answer - 1, answer + k, answer - k, if (askTop) base.numerator + k else base.denominator + k),
            hint = hint,
            explanation = UiText.of(
                TextKey.EXPLAIN_EQUATION,
                "${MathFormat.fraction(base)} = ${base.numerator}×$k / ${base.denominator}×$k = $bigN/$bigD",
            ),
            visual = Visual.FractionBars(listOf(base, Fraction.of(bigN, bigD))),
        )
    }

    /** `6/8 = ?`: the answer must be in simplest form. */
    private fun simplify(): Question {
        val base = properSimplified(2, 6)
        val k = random.range(2, 5).toLong()
        val shown = Fraction.of(base.numerator * k, base.denominator * k)
        return Question(
            topic = Topic.FRACTIONS, difficulty = Difficulty.ELEMENTARY,
            factKey = "FRA_SIMP_${shown.numerator}_${shown.denominator}",
            instruction = UiText.of(TextKey.Q_SIMPLIFY),
            prompt = Prompt.Equation(listOf(Tok.f(shown), Tok.equals, Tok.blank)),
            answer = Answer.Frac(base),
            inputKind = InputKind.FRACTION,
            nearMisses = fracs(
                Fraction.of(base.numerator + 1, base.denominator), Fraction.of(base.numerator, base.denominator + 1),
                Fraction.of(shown.numerator - 1, shown.denominator - 1), Fraction.of(base.denominator, base.numerator),
            ),
            hint = UiText.of(TextKey.HINT_FRACTION_SIMPLIFY, shown.numerator, shown.denominator, gcd(shown.numerator, shown.denominator)),
            explanation = UiText.of(
                TextKey.EXPLAIN_FRACTION_SIMPLIFY,
                MathFormat.fraction(shown), gcd(shown.numerator, shown.denominator), MathFormat.fraction(base),
            ),
            visual = Visual.FractionBars(listOf(shown, base)),
            requireSimplest = true,
        )
    }

    private fun unlikeAdd(related: Boolean): Question {
        val (d1, d2) = denominators(related)
        val a = Fraction.of(random.range(1, d1 - 1), d1)
        val b = Fraction.of(random.range(1, d2 - 1), d2)
        return operation(a, b, Op.ADD, null, Difficulty.INTERMEDIATE)
    }

    private fun unlikeSubtract(): Question {
        var a: Fraction
        var b: Fraction
        do {
            val (d1, d2) = denominators(random.chance(60))
            a = Fraction.of(random.range(1, d1 - 1), d1)
            b = Fraction.of(random.range(1, d2 - 1), d2)
            if (a < b) a = b.also { b = a }
        } while (a.valueEquals(b))
        return operation(a, b, Op.SUBTRACT, null, Difficulty.INTERMEDIATE)
    }

    private fun multiply(): Question {
        val a = Fraction.of(random.range(1, 5), random.range(2, 6)).let { if (it.isProper) it else Fraction.of(1, 2) }
        val b = Fraction.of(random.range(1, 5), random.range(2, 6)).let { if (it.isProper) it else Fraction.of(3, 4) }
        return operation(a, b, Op.MULTIPLY, TextKey.HINT_FRACTION_MULTIPLY, Difficulty.INTERMEDIATE)
    }

    private fun divide(): Question {
        val a = properSimplified(2, 8)
        val b = properSimplified(2, 6)
        return operation(a, b, Op.DIVIDE, TextKey.HINT_FRACTION_DIVIDE, Difficulty.ADVANCED)
    }

    /** `1/2 × 8 = 4`: a unit or proper fraction of a whole number that comes out whole. */
    private fun ofWhole(): Question {
        val f = properSimplified(2, 5)
        val w = f.denominator * random.range(1, 5)
        val value = f.numerator * w / f.denominator
        return Question(
            topic = Topic.FRACTIONS, difficulty = Difficulty.INTERMEDIATE,
            factKey = "FRA_OF_${f.numerator}_${f.denominator}_$w",
            instruction = UiText.of(TextKey.Q_SOLVE),
            prompt = Prompt.Equation(listOf(Tok.f(f), Tok.times, Tok.n(w), Tok.equals, Tok.blank)),
            answer = whole(value),
            inputKind = InputKind.WHOLE,
            nearMisses = wholes(value + 1, value - 1, w / f.denominator, w * f.numerator, value + f.numerator),
            hint = UiText.of(TextKey.HINT_FRACTION_OF_WHOLE, f.denominator, w),
            explanation = UiText.of(TextKey.EXPLAIN_EQUATION, "${MathFormat.fraction(f)} × $w = ${f.numerator * w}/${f.denominator} = $value"),
        )
    }

    private fun mixedAdd(): Question {
        val d1 = random.range(2, 6)
        val d2 = d1 * random.range(1, 2)
        val a = Fraction.mixed(random.range(1, 4).toLong(), random.range(1, d1 - 1).toLong(), d1.toLong())
        val b = Fraction.mixed(random.range(1, 4).toLong(), random.range(1, d2 - 1).toLong(), d2.toLong())
        return operation(a, b, Op.ADD, TextKey.HINT_MIXED_ADD, Difficulty.ADVANCED, mixed = true)
    }

    private fun mixedSubtract(): Question {
        val d = random.range(2, 8)
        var a = Fraction.mixed(random.range(2, 5).toLong(), random.range(1, d - 1).toLong(), d.toLong())
        var b = Fraction.mixed(random.range(1, 3).toLong(), random.range(1, d - 1).toLong(), d.toLong())
        if (a < b) a = b.also { b = a }
        if (a.valueEquals(b)) a = a + Fraction.ONE
        return operation(a, b, Op.SUBTRACT, TextKey.HINT_MIXED_SUBTRACT, Difficulty.ADVANCED, mixed = true)
    }

    private enum class Op(val symbol: String, val key: String) {
        ADD("+", "ADD"), SUBTRACT("−", "SUB"), MULTIPLY("×", "MUL"), DIVIDE("÷", "DIV")
    }

    private fun operation(
        a: Fraction,
        b: Fraction,
        op: Op,
        hintKey: TextKey?,
        difficulty: Difficulty,
        mixed: Boolean = false,
    ): Question {
        val result = when (op) {
            Op.ADD -> a + b
            Op.SUBTRACT -> a - b
            Op.MULTIPLY -> a * b
            Op.DIVIDE -> a / b
        }
        val token = { f: Fraction -> if (mixed) Tok.mixed(f) else Tok.f(f) }
        val opToken = when (op) {
            Op.ADD -> Tok.plus
            Op.SUBTRACT -> Tok.minus
            Op.MULTIPLY -> Tok.times
            Op.DIVIDE -> Tok.divide
        }
        val showMixed = mixed || (!result.isProper && !result.isWhole)
        val lcd = lcm(a.denominator, b.denominator)
        val hint = when {
            hintKey != null -> UiText.of(hintKey)
            a.denominator == b.denominator -> UiText.of(
                if (op == Op.ADD) TextKey.HINT_FRACTION_LIKE_ADD else TextKey.HINT_FRACTION_LIKE_SUBTRACT,
            )
            else -> UiText.of(TextKey.HINT_FRACTION_COMMON, a.denominator, b.denominator, lcd)
        }
        val format = { f: Fraction -> if (mixed) MathFormat.mixed(f) else MathFormat.fraction(f) }
        val resultText = if (showMixed) MathFormat.mixed(result) else MathFormat.fraction(result)
        val working = when {
            (op == Op.ADD || op == Op.SUBTRACT) && a.denominator != b.denominator && !mixed -> {
                val an = a.numerator * (lcd / a.denominator)
                val bn = b.numerator * (lcd / b.denominator)
                val raw = if (op == Op.ADD) an + bn else an - bn
                "${format(a)} ${op.symbol} ${format(b)} = $an/$lcd ${op.symbol} $bn/$lcd = $raw/$lcd = $resultText"
            }
            else -> "${format(a)} ${op.symbol} ${format(b)} = $resultText"
        }
        val misses = buildList {
            // Adding across, the most common fraction mistake: 1/2 + 1/4 → 2/6.
            if (op == Op.ADD) add(Fraction.of(a.numerator + b.numerator, a.denominator + b.denominator))
            if (op == Op.SUBTRACT && a.denominator != b.denominator && a.denominator - b.denominator != 0L) {
                add(Fraction.of(a.numerator - b.numerator, kotlin.math.abs(a.denominator - b.denominator)))
            }
            if (op == Op.DIVIDE) add(Fraction.of(a.numerator * b.numerator, a.denominator * b.denominator))
            if (op == Op.MULTIPLY) add(Fraction.of(a.numerator * b.denominator, a.denominator * b.numerator))
            add(Fraction.of(result.numerator + 1, result.denominator))
            if (result.numerator > 1) add(Fraction.of(result.numerator - 1, result.denominator))
            add(Fraction.of(result.numerator, result.denominator + 1))
            if (result.numerator != 0L) add(Fraction.of(result.denominator, result.numerator))
        }
        return Question(
            topic = Topic.FRACTIONS, difficulty = difficulty,
            factKey = "FRA_${op.key}_${a.numerator}_${a.denominator}_${b.numerator}_${b.denominator}",
            instruction = UiText.of(TextKey.Q_SOLVE_SIMPLEST),
            prompt = Prompt.Equation(listOf(token(a), opToken, token(b), Tok.equals, Tok.blank)),
            answer = if (result.isWhole) whole(result.numerator / result.denominator) else Answer.Frac(result, mixed = showMixed),
            inputKind = when {
                result.isWhole -> InputKind.WHOLE
                showMixed -> InputKind.MIXED
                else -> InputKind.FRACTION
            },
            nearMisses = misses.filter { it.denominator > 0 && it.numerator >= 0 }.map { Answer.Frac(it.simplified(), mixed = showMixed) },
            hint = hint,
            explanation = UiText.of(TextKey.EXPLAIN_EQUATION, working),
            visual = if (!mixed && a.denominator <= 12 && b.denominator <= 12) Visual.FractionBars(listOf(a, b)) else null,
            requireSimplest = true,
        )
    }

    private fun denominators(related: Boolean): Pair<Long, Long> {
        if (related) {
            val d1 = random.range(2, 6)
            val d2 = d1 * random.range(2, 3)
            return if (random.nextBoolean()) d1.toLong() to d2.toLong() else d2.toLong() to d1.toLong()
        }
        val pairs = listOf(2 to 3, 3 to 4, 2 to 5, 3 to 5, 4 to 5, 2 to 7, 3 to 8, 5 to 6, 4 to 6, 6 to 8)
        val (x, y) = random.pick(pairs)
        return if (random.nextBoolean()) x.toLong() to y.toLong() else y.toLong() to x.toLong()
    }

    /** A proper fraction in simplest form with a denominator in the range. */
    private fun properSimplified(minDen: Int, maxDen: Int): Fraction {
        while (true) {
            val d = random.range(minDen, maxDen)
            val n = random.range(1, d - 1)
            if (gcd(n, d) == 1) return Fraction.of(n, d)
        }
    }

    private fun fracs(vararg values: Fraction): List<Answer> = values.map { Answer.Frac(it) }
}
