package com.ashitakalax.mathsprint.domain.solver

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.math.MathFormat
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.domain.math.gcd
import com.ashitakalax.mathsprint.domain.math.lcm
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.sqrt

/** One numbered step: a short [title], what to do, and the expression it leaves, if any. */
data class SolutionStep(val title: UiText, val detail: UiText, val expression: String? = null)

enum class SolveMethod {
    COLUMN_ADDITION,
    COLUMN_SUBTRACTION,
    LONG_MULTIPLICATION,
    LONG_DIVISION,
    FRACTIONS,
    ORDER_OF_OPERATIONS,
    LINEAR_EQUATION,
    CHECK_EQUATION,
    NUMBER,
}

data class Solution(
    /** The problem as the app writes it: `3 + 4 × (6 − 2)²`. */
    val problem: String,
    val answer: UiText,
    val steps: List<SolutionStep>,
    val method: SolveMethod,
    /** True when a square root was not exact and the answer is rounded. */
    val approximate: Boolean = false,
)

sealed interface SolveResult {
    data class Success(val solution: Solution) : SolveResult
    data class Failure(val reason: UiText) : SolveResult
}

/**
 * The offline homework helper. It reads an expression or a one-variable equation and explains
 * the working the way a teacher writes it on the board: columns with carrying and borrowing,
 * long division, common denominators, the order of operations, and balancing an equation.
 * It is deterministic and needs no network.
 */
object MathSolver {

    fun solve(input: String): SolveResult = try {
        SolveResult.Success(solveOrThrow(input))
    } catch (e: SolverException) {
        SolveResult.Failure(UiText.of(e.reason, *e.args))
    } catch (_: ArithmeticException) {
        SolveResult.Failure(UiText.of(TextKey.SOLVER_ERR_TOO_BIG))
    } catch (_: StackOverflowError) {
        SolveResult.Failure(UiText.of(TextKey.SOLVER_ERR_TOO_BIG))
    }

    private fun solveOrThrow(input: String): Solution {
        val parsed = ExpressionParser.parse(input)
        val printer = ExpressionPrinter(parsed.usesDecimals)
        val right = parsed.right
        if (right != null) {
            return if (parsed.hasVariable) LinearEquations.solve(parsed.left, right, printer)
            else checkEquation(parsed.left, right, printer)
        }
        if (parsed.hasVariable) throw SolverException(TextKey.SOLVER_ERR_NEEDS_EQUATION)
        val node = parsed.left
        if (node is BinNode) {
            val a = plainWhole(node.left)
            val b = plainWhole(node.right)
            if (a != null && b != null) {
                when {
                    node.op == BinaryOp.ADD && maxOf(a, b) >= 10 -> return ColumnMethods.addition(a, b, printer.print(node))
                    node.op == BinaryOp.SUBTRACT && a >= b && a >= 10 -> return ColumnMethods.subtraction(a, b, printer.print(node))
                    node.op == BinaryOp.MULTIPLY && maxOf(a, b) >= 10 && minOf(a, b) > 0 ->
                        return ColumnMethods.multiplication(a, b, printer.print(node))
                    node.op == BinaryOp.DIVIDE && b == 0L -> throw SolverException(TextKey.SOLVER_ERR_DIVIDE_BY_ZERO)
                    node.op == BinaryOp.DIVIDE && a >= 10 -> return ColumnMethods.division(a, b, printer.print(node))
                }
            }
            if (node.op != BinaryOp.POWER && isFractionOperand(node.left) && isFractionOperand(node.right) &&
                (isFractionLiteral(node.left) || isFractionLiteral(node.right))
            ) {
                return FractionSteps.solve(node, printer)
            }
        }
        if (node is NumNode) return number(node, printer)
        return OrderOfOperations.solve(node, printer)
    }

    private fun plainWhole(node: Node): Long? =
        (node as? NumNode)?.takeIf { !it.fractionLiteral && !it.decimal && it.value.isWhole && !it.value.isNegative }
            ?.value?.numerator

    private fun isFractionOperand(node: Node): Boolean = node is NumNode && !node.decimal
    private fun isFractionLiteral(node: Node): Boolean = node is NumNode && node.fractionLiteral && !node.value.isWhole

    private fun number(node: NumNode, printer: ExpressionPrinter): Solution {
        val v = node.value
        val steps = mutableListOf<SolutionStep>()
        if (node.fractionLiteral && !v.isSimplified && v.numerator != 0L) {
            steps += FractionSteps.simplifyStep(v)
        }
        if (steps.isEmpty()) {
            steps += SolutionStep(UiText.of(TextKey.STEP_TITLE_DONE), UiText.of(TextKey.SOLVER_NOTE_ALREADY_NUMBER))
        }
        return Solution(printer.print(node), UiText.of(TextKey.ANSWER_PLAIN, printer.number(v.simplified())), steps, SolveMethod.NUMBER)
    }

    private fun checkEquation(left: Node, right: Node, printer: ExpressionPrinter): Solution {
        val l = Evaluator.evaluate(left)
        val r = Evaluator.evaluate(right)
        val step = SolutionStep(
            UiText.of(TextKey.STEP_TITLE_CHECK),
            UiText.of(TextKey.STEP_CHECK_SIDES, "${printer.print(left)} = ${printer.number(l.value, l.approximate)}", "${printer.print(right)} = ${printer.number(r.value, r.approximate)}"),
        )
        val answer = if (l.value.valueEquals(r.value)) TextKey.ANSWER_TRUE else TextKey.ANSWER_FALSE
        return Solution(
            "${printer.print(left)} = ${printer.print(right)}", UiText.of(answer), listOf(step),
            SolveMethod.CHECK_EQUATION, l.approximate || r.approximate,
        )
    }
}

/** A computed value, and whether a square root on the way had to be rounded. */
internal data class Value(val value: Fraction, val approximate: Boolean = false)

internal object Evaluator {
    private const val MAX_EXPONENT = 62

    fun evaluate(node: Node): Value = when (node) {
        is NumNode -> Value(node.value, node.approximate)
        is ParenNode -> evaluate(node.child)
        is NegNode -> evaluate(node.child).let { Value(-it.value, it.approximate) }
        is SqrtNode -> sqrtOf(evaluate(node.child))
        is VarNode -> throw SolverException(TextKey.SOLVER_ERR_NEEDS_EQUATION)
        is BinNode -> {
            val l = evaluate(node.left)
            val r = evaluate(node.right)
            Value(apply(node.op, l.value, r.value), l.approximate || r.approximate)
        }
    }

    fun apply(op: BinaryOp, l: Fraction, r: Fraction): Fraction = when (op) {
        BinaryOp.ADD -> l + r
        BinaryOp.SUBTRACT -> l - r
        BinaryOp.MULTIPLY -> l * r
        BinaryOp.DIVIDE -> {
            if (r.numerator == 0L) throw SolverException(TextKey.SOLVER_ERR_DIVIDE_BY_ZERO)
            l / r
        }
        BinaryOp.POWER -> {
            if (!r.isWhole) throw SolverException(TextKey.SOLVER_ERR_EXPONENT)
            val e = r.simplified().numerator
            if (abs(e) > MAX_EXPONENT) throw SolverException(TextKey.SOLVER_ERR_TOO_BIG)
            if (l.numerator == 0L && e < 0) throw SolverException(TextKey.SOLVER_ERR_DIVIDE_BY_ZERO)
            l.pow(e.toInt())
        }
    }

    /** An exact root when the fraction is a perfect square, else one rounded to 4 decimal places. */
    fun sqrtOf(v: Value): Value {
        val f = v.value.simplified()
        if (f.isNegative) throw SolverException(TextKey.SOLVER_ERR_NEGATIVE_ROOT)
        val n = exactRoot(f.numerator)
        val d = exactRoot(f.denominator)
        if (n != null && d != null) return Value(Fraction.of(n, d), v.approximate)
        val rounded = BigDecimal(sqrt(f.toDouble())).setScale(4, RoundingMode.HALF_UP)
        return Value(Fraction.of(rounded.movePointRight(4).toLong(), 10_000), approximate = true)
    }

    private fun exactRoot(n: Long): Long? {
        val r = sqrt(n.toDouble()).toLong()
        return (maxOf(0, r - 1)..r + 1).firstOrNull { it * it == n }
    }
}

/** Column addition and subtraction, long multiplication and long division, digit by digit. */
internal object ColumnMethods {

    fun addition(a: Long, b: Long, problem: String): Solution {
        val da = digits(a)
        val db = digits(b)
        val columns = maxOf(da.size, db.size)
        val steps = mutableListOf<SolutionStep>()
        var carry = 0
        for (i in 0 until columns) {
            val parts = listOfNotNull(da.getOrNull(i), db.getOrNull(i)) + if (carry > 0) listOf(carry) else emptyList()
            val sum = parts.sum()
            val last = i == columns - 1
            val first = when {
                parts.size == 1 -> UiText.of(TextKey.STEP_ADD_COLUMN_SINGLE, column(i), parts[0])
                carry > 0 -> UiText.of(TextKey.STEP_ADD_COLUMN_CARRY, column(i), parts.joinToString(" + ") + " = " + sum)
                else -> UiText.of(TextKey.STEP_ADD_COLUMN, column(i), parts.joinToString(" + ") + " = " + sum)
            }
            val second = when {
                parts.size == 1 -> null
                sum >= 10 && !last -> UiText.of(TextKey.STEP_WRITE_CARRY, sum % 10, sum / 10, column(i + 1))
                else -> UiText.of(TextKey.STEP_WRITE, if (last) sum else sum % 10)
            }
            steps += SolutionStep(UiText.of(TextKey.STEP_TITLE_COLUMN, column(i)), join(first, second))
            carry = if (last) 0 else sum / 10
        }
        return Solution(problem, UiText.of(TextKey.ANSWER_PLAIN, MathFormat.number(a + b)), steps, SolveMethod.COLUMN_ADDITION)
    }

    fun subtraction(a: Long, b: Long, problem: String): Solution {
        val top = digits(a).toMutableList()
        val bottom = digits(b)
        val steps = mutableListOf<SolutionStep>()
        for (i in top.indices) {
            val y = bottom.getOrNull(i) ?: 0
            if (i >= bottom.size && i == top.lastIndex && top[i] == 0) break
            val detail = if (top[i] >= y) {
                if (i >= bottom.size) UiText.of(TextKey.STEP_SUB_COLUMN_SINGLE, column(i), top[i])
                else UiText.of(TextKey.STEP_SUB_COLUMN, column(i), "${top[i]} − $y = ${top[i] - y}")
            } else {
                var lender = i + 1
                while (top[lender] == 0) lender++
                val lenderBefore = top[lender]
                top[lender] -= 1
                for (k in i + 1 until lender) top[k] = 9
                val before = top[i]
                top[i] += 10
                val working = "${top[i]} − $y = ${top[i] - y}"
                if (lender == i + 1) {
                    UiText.of(TextKey.STEP_SUB_BORROW, column(i), before, y, unit(lender), lenderBefore, lenderBefore - 1, working)
                } else {
                    UiText.of(TextKey.STEP_SUB_BORROW_CHAIN, column(i), before, y, column(i + 1), unit(lender), lenderBefore, lenderBefore - 1, working)
                }
            }
            steps += SolutionStep(UiText.of(TextKey.STEP_TITLE_COLUMN, column(i)), detail)
        }
        return Solution(problem, UiText.of(TextKey.ANSWER_PLAIN, MathFormat.number(a - b)), steps, SolveMethod.COLUMN_SUBTRACTION)
    }

    fun multiplication(a: Long, b: Long, problem: String): Solution {
        // Multiply by the factor with fewer digits, as on paper: 24 × 7, or 16 × 15 by 15.
        val (big, small) = if (digits(b).size <= digits(a).size) a to b else b to a
        val steps = mutableListOf<SolutionStep>()
        if (small < 10) {
            val db = digits(big)
            var carry = 0L
            for (i in db.indices) {
                val d = db[i].toLong()
                val product = d * small
                val total = product + carry
                val last = i == db.lastIndex
                val first = if (carry == 0L) UiText.of(TextKey.STEP_MUL_DIGIT, column(i), d, small, product)
                else UiText.of(TextKey.STEP_MUL_DIGIT_CARRY, column(i), d, small, product, carry, total)
                val second = if (total >= 10 && !last) UiText.of(TextKey.STEP_WRITE_CARRY, total % 10, total / 10, column(i + 1))
                else UiText.of(TextKey.STEP_WRITE, if (last) total else total % 10)
                steps += SolutionStep(UiText.of(TextKey.STEP_TITLE_COLUMN, column(i)), join(first, second))
                carry = if (last) 0 else total / 10
            }
        } else {
            val partials = mutableListOf<Long>()
            digits(small).forEachIndexed { place, d ->
                if (d == 0) return@forEachIndexed
                val factor = d * pow10(place)
                val partial = big * factor
                partials += partial
                steps += SolutionStep(
                    UiText.of(TextKey.STEP_TITLE_PARTIAL),
                    UiText.of(TextKey.STEP_MUL_PARTIAL, MathFormat.number(big), MathFormat.number(factor), MathFormat.number(partial)),
                )
            }
            if (partials.size > 1) {
                steps += SolutionStep(
                    UiText.of(TextKey.STEP_TITLE_ADD),
                    UiText.of(TextKey.STEP_ADD_PARTIALS, partials.joinToString(" + ") { MathFormat.number(it) } + " = " + MathFormat.number(big * small)),
                )
            }
        }
        return Solution(problem, UiText.of(TextKey.ANSWER_PLAIN, MathFormat.number(a * b)), steps, SolveMethod.LONG_MULTIPLICATION)
    }

    fun division(a: Long, b: Long, problem: String): Solution {
        val ds = a.toString().map { it - '0' }
        val steps = mutableListOf<SolutionStep>()
        var index = 1
        var current = ds[0].toLong()
        while (current < b && index < ds.size) {
            current = current * 10 + ds[index]
            index++
        }
        if (current < b) {
            steps += SolutionStep(UiText.of(TextKey.STEP_TITLE_DIVIDE), UiText.of(TextKey.STEP_DIV_TOO_SMALL, b, a))
        } else {
            while (true) {
                val q = current / b
                val product = q * b
                val rest = current - product
                steps += SolutionStep(
                    UiText.of(TextKey.STEP_TITLE_DIVIDE),
                    UiText.of(if (q == 1L) TextKey.STEP_DIV_GOES_INTO_ONE else TextKey.STEP_DIV_GOES_INTO, b, current, q, product, rest),
                )
                if (index >= ds.size) break
                val digit = ds[index]
                index++
                current = rest * 10 + digit
                steps += SolutionStep(UiText.of(TextKey.STEP_TITLE_BRING_DOWN), UiText.of(TextKey.STEP_DIV_BRING_DOWN, digit, current))
            }
        }
        return Solution(
            problem,
            UiText.of(TextKey.ANSWER_REMAINDER, MathFormat.number(a / b), MathFormat.number(a % b)),
            steps,
            SolveMethod.LONG_DIVISION,
        )
    }

    /** Digits, ones first. */
    fun digits(n: Long): List<Int> = n.toString().reversed().map { it - '0' }

    private fun pow10(n: Int): Long {
        var r = 1L
        repeat(n) { r *= 10 }
        return r
    }

    private fun join(first: UiText, second: UiText?): UiText =
        if (second == null) first else UiText.of(TextKey.STEP_JOIN, first, second)

    fun column(index: Int): UiText = when (index) {
        0 -> UiText.of(TextKey.COL_ONES)
        1 -> UiText.of(TextKey.COL_TENS)
        2 -> UiText.of(TextKey.COL_HUNDREDS)
        3 -> UiText.of(TextKey.COL_THOUSANDS)
        4 -> UiText.of(TextKey.COL_TEN_THOUSANDS)
        5 -> UiText.of(TextKey.COL_HUNDRED_THOUSANDS)
        6 -> UiText.of(TextKey.COL_MILLIONS)
        else -> UiText.of(TextKey.COL_NTH, index + 1)
    }

    /** The value of one unit in a column, for "borrow 1 ten". */
    private fun unit(index: Int): UiText = when (index) {
        1 -> UiText.of(TextKey.UNIT_TEN)
        2 -> UiText.of(TextKey.UNIT_HUNDRED)
        3 -> UiText.of(TextKey.UNIT_THOUSAND)
        4 -> UiText.of(TextKey.UNIT_TEN_THOUSAND)
        5 -> UiText.of(TextKey.UNIT_HUNDRED_THOUSAND)
        6 -> UiText.of(TextKey.UNIT_MILLION)
        else -> UiText.of(TextKey.UNIT_PLACE, index + 1)
    }
}

/** Adding, subtracting, multiplying and dividing two fractions, with the common denominator shown. */
internal object FractionSteps {

    fun solve(node: BinNode, printer: ExpressionPrinter): Solution {
        val a = (node.left as NumNode).value
        val b = (node.right as NumNode).value
        val steps = mutableListOf<SolutionStep>()
        val raw: Fraction = when (node.op) {
            BinaryOp.ADD, BinaryOp.SUBTRACT -> addOrSubtract(a, b, node.op == BinaryOp.ADD, steps)
            BinaryOp.MULTIPLY -> multiply(a, b, steps)
            BinaryOp.DIVIDE -> {
                if (b.numerator == 0L) throw SolverException(TextKey.SOLVER_ERR_DIVIDE_BY_ZERO)
                val flipped = b.reciprocal()
                steps += SolutionStep(
                    UiText.of(TextKey.STEP_TITLE_FLIP),
                    UiText.of(TextKey.STEP_FRAC_FLIP, f(a), f(b), f(flipped)),
                )
                multiply(a, flipped, steps)
            }
            BinaryOp.POWER -> throw SolverException(TextKey.SOLVER_ERR_SYNTAX)
        }
        val result = raw.simplified()
        if (raw.numerator != 0L && raw.denominator != 1L) {
            steps += if (!raw.isSimplified) simplifyStep(raw)
            else SolutionStep(UiText.of(TextKey.STEP_TITLE_SIMPLIFY), UiText.of(TextKey.STEP_FRAC_ALREADY_SIMPLE, abs(raw.numerator), raw.denominator))
        }
        if (!result.isProper && !result.isWhole) {
            steps += SolutionStep(UiText.of(TextKey.STEP_TITLE_MIXED), UiText.of(TextKey.STEP_FRAC_MIXED, "${f(result)} = ${MathFormat.mixed(result)}"))
        }
        return Solution(printer.print(node), UiText.of(TextKey.ANSWER_PLAIN, f(result)), steps, SolveMethod.FRACTIONS)
    }

    fun simplifyStep(raw: Fraction): SolutionStep {
        val g = gcd(abs(raw.numerator), raw.denominator)
        return SolutionStep(
            UiText.of(TextKey.STEP_TITLE_SIMPLIFY),
            UiText.of(TextKey.STEP_FRAC_SIMPLIFY, g, "${f(raw)} = ${f(raw.simplified())}"),
        )
    }

    private fun addOrSubtract(a: Fraction, b: Fraction, add: Boolean, steps: MutableList<SolutionStep>): Fraction {
        val sign = if (add) Symbols.PLUS else Symbols.MINUS
        if (a.denominator == b.denominator) {
            val n = if (add) a.numerator + b.numerator else a.numerator - b.numerator
            val raw = Fraction.of(n, a.denominator)
            steps += SolutionStep(
                UiText.of(if (add) TextKey.STEP_TITLE_ADD_NUMERATORS else TextKey.STEP_TITLE_SUBTRACT_NUMERATORS),
                UiText.of(
                    if (add) TextKey.STEP_FRAC_SAME_DEN_ADD else TextKey.STEP_FRAC_SAME_DEN_SUBTRACT,
                    a.denominator, "(${num(a.numerator)} $sign ${num(b.numerator)})/${a.denominator} = ${f(raw)}",
                ),
            )
            return raw
        }
        val d = lcm(a.denominator, b.denominator)
        steps += SolutionStep(UiText.of(TextKey.STEP_TITLE_LCD), UiText.of(TextKey.STEP_FRAC_LCD, a.denominator, b.denominator, d))
        val an = a.numerator * (d / a.denominator)
        val bn = b.numerator * (d / b.denominator)
        steps += SolutionStep(
            UiText.of(TextKey.STEP_TITLE_CONVERT),
            UiText.of(TextKey.STEP_FRAC_CONVERT, "${f(a)} = ${num(an)}/$d", "${f(b)} = ${num(bn)}/$d"),
        )
        val n = if (add) an + bn else an - bn
        val raw = Fraction.of(n, d)
        steps += SolutionStep(
            UiText.of(if (add) TextKey.STEP_TITLE_ADD_NUMERATORS else TextKey.STEP_TITLE_SUBTRACT_NUMERATORS),
            UiText.of(if (add) TextKey.STEP_FRAC_ADD_NUMERATORS else TextKey.STEP_FRAC_SUBTRACT_NUMERATORS, "(${num(an)} $sign ${num(bn)})/$d = ${f(raw)}"),
        )
        return raw
    }

    private fun multiply(a: Fraction, b: Fraction, steps: MutableList<SolutionStep>): Fraction {
        val raw = Fraction.of(a.numerator * b.numerator, a.denominator * b.denominator)
        steps += SolutionStep(
            UiText.of(TextKey.STEP_TITLE_MULTIPLY),
            UiText.of(
                TextKey.STEP_FRAC_MULTIPLY,
                "${f(a)} × ${f(b)} = (${num(a.numerator)} × ${num(b.numerator)})/(${a.denominator} × ${b.denominator}) = ${f(raw)}",
            ),
        )
        return raw
    }

    private fun f(v: Fraction): String = MathFormat.fraction(v)
    private fun num(v: Long): String = MathFormat.number(v)
}

/**
 * The order of operations, one operation per step: parentheses first, then powers and roots,
 * then multiplication and division from left to right, then addition and subtraction.
 */
internal object OrderOfOperations {
    private const val MAX_STEPS = 60

    private class Reduction(val node: Node, val category: TextKey, val working: String, val approximate: Boolean)

    fun solve(start: Node, printer: ExpressionPrinter): Solution {
        val steps = mutableListOf<SolutionStep>()
        var node = normalize(start)
        var approximate = false
        while (!isValue(node)) {
            if (steps.size >= MAX_STEPS) throw SolverException(TextKey.SOLVER_ERR_TOO_BIG)
            val r = step(node, printer) ?: throw SolverException(TextKey.SOLVER_ERR_SYNTAX)
            node = normalize(r.node)
            approximate = approximate || r.approximate
            steps += SolutionStep(
                UiText.of(r.category),
                UiText.of(TextKey.STEP_CALC, r.working),
                if (isValue(node)) null else printer.print(node),
            )
        }
        val value = valueOf(node)
        return Solution(
            printer.print(start),
            UiText.of(TextKey.ANSWER_PLAIN, printer.number(value.value, approximate || value.approximate)),
            steps,
            SolveMethod.ORDER_OF_OPERATIONS,
            approximate || value.approximate,
        )
    }

    private fun isValue(node: Node): Boolean =
        node is NumNode || (node is ParenNode && node.child is NumNode)

    private fun valueOf(node: Node): NumNode = if (node is NumNode) node else (node as ParenNode).child as NumNode

    /** Drops parentheses around a plain number and folds a minus sign into a number. */
    private fun normalize(node: Node): Node = when (node) {
        is ParenNode -> {
            val child = normalize(node.child)
            when {
                child is NumNode && !child.value.isNegative -> child
                child is ParenNode -> child
                else -> ParenNode(child)
            }
        }
        is NegNode -> {
            val child = normalize(node.child)
            if (isValue(child)) valueOf(child).let { it.copy(value = -it.value, fractionLiteral = false) } else NegNode(child)
        }
        is SqrtNode -> SqrtNode(normalize(node.child))
        is BinNode -> node.copy(left = normalize(node.left), right = normalize(node.right))
        else -> node
    }

    private fun step(node: Node, printer: ExpressionPrinter): Reduction? =
        parentheses(node, printer)
            ?: reduceFirst(node, printer) { it is SqrtNode && isValue(it.child) || it is BinNode && it.op == BinaryOp.POWER && bothValues(it) }
            ?: reduceFirst(node, printer) { it is BinNode && (it.op == BinaryOp.MULTIPLY || it.op == BinaryOp.DIVIDE) && bothValues(it) }
            ?: reduceFirst(node, printer) { it is BinNode && (it.op == BinaryOp.ADD || it.op == BinaryOp.SUBTRACT) && bothValues(it) }
            ?: reduceFirst(node, printer) { it is NegNode && isValue(it.child) }

    private fun bothValues(node: BinNode) = isValue(node.left) && isValue(node.right)

    /** Works inside the leftmost parentheses that still hold an operation. */
    private fun parentheses(node: Node, printer: ExpressionPrinter): Reduction? = when (node) {
        is ParenNode -> if (isValue(node.child)) null else {
            val inner = parentheses(node.child, printer) ?: step(node.child, printer)
            inner?.let { Reduction(ParenNode(it.node), TextKey.STEP_TITLE_PARENTHESES, it.working, it.approximate) }
        }
        is BinNode -> parentheses(node.left, printer)?.let { Reduction(node.copy(left = it.node), it.category, it.working, it.approximate) }
            ?: parentheses(node.right, printer)?.let { Reduction(node.copy(right = it.node), it.category, it.working, it.approximate) }
        is NegNode -> parentheses(node.child, printer)?.let { Reduction(NegNode(it.node), it.category, it.working, it.approximate) }
        is SqrtNode -> parentheses(node.child, printer)?.let { Reduction(SqrtNode(it.node), it.category, it.working, it.approximate) }
        else -> null
    }

    /** Evaluates the leftmost node that [matches], searching the left side of each operation first. */
    private fun reduceFirst(node: Node, printer: ExpressionPrinter, matches: (Node) -> Boolean): Reduction? {
        when (node) {
            is BinNode -> {
                reduceFirst(node.left, printer, matches)?.let { return Reduction(node.copy(left = it.node), it.category, it.working, it.approximate) }
                if (matches(node)) return evaluate(node, printer)
                reduceFirst(node.right, printer, matches)?.let { return Reduction(node.copy(right = it.node), it.category, it.working, it.approximate) }
            }
            is ParenNode -> reduceFirst(node.child, printer, matches)?.let { return Reduction(ParenNode(it.node), it.category, it.working, it.approximate) }
            is SqrtNode -> {
                if (matches(node)) return evaluate(node, printer)
                reduceFirst(node.child, printer, matches)?.let { return Reduction(SqrtNode(it.node), it.category, it.working, it.approximate) }
            }
            is NegNode -> {
                if (matches(node)) return evaluate(node, printer)
                reduceFirst(node.child, printer, matches)?.let { return Reduction(NegNode(it.node), it.category, it.working, it.approximate) }
            }
            else -> Unit
        }
        return null
    }

    private fun evaluate(node: Node, printer: ExpressionPrinter): Reduction {
        val result = Evaluator.evaluate(node)
        val category = when {
            node is SqrtNode -> TextKey.STEP_TITLE_ROOTS
            node is NegNode -> TextKey.STEP_TITLE_SUBTRACT
            node is BinNode -> when (node.op) {
                BinaryOp.ADD -> TextKey.STEP_TITLE_ADD
                BinaryOp.SUBTRACT -> TextKey.STEP_TITLE_SUBTRACT
                BinaryOp.MULTIPLY -> TextKey.STEP_TITLE_MULTIPLY
                BinaryOp.DIVIDE -> TextKey.STEP_TITLE_DIVIDE
                BinaryOp.POWER -> TextKey.STEP_TITLE_EXPONENTS
            }
            else -> TextKey.STEP_TITLE_CALCULATE
        }
        val equals = if (result.approximate) " ≈ " else " = "
        val working = printer.print(node) + equals + printer.number(result.value, result.approximate)
        return Reduction(NumNode(result.value, approximate = result.approximate), category, working, result.approximate)
    }
}

/** Solving `ax + b = cx + d` by doing the same thing to both sides. */
internal object LinearEquations {

    /** a·x + b */
    private data class Linear(val a: Fraction, val b: Fraction) {
        operator fun plus(o: Linear) = Linear(a + o.a, b + o.b)
        operator fun minus(o: Linear) = Linear(a - o.a, b - o.b)
        operator fun unaryMinus() = Linear(-a, -b)
        fun times(k: Fraction) = Linear(a * k, b * k)
        val constant: Boolean get() = a.numerator == 0L
    }

    fun solve(left: Node, right: Node, printer: ExpressionPrinter): Solution {
        val problem = "${printer.print(left)} = ${printer.print(right)}"
        var l = linear(left)
        var r = linear(right)
        val steps = mutableListOf<SolutionStep>()
        fun eq() = "${format(l, printer)} = ${format(r, printer)}"
        fun add(title: TextKey, detail: UiText) {
            steps += SolutionStep(UiText.of(title), detail)
        }

        if (eq() != problem) add(TextKey.STEP_TITLE_SIMPLIFY, UiText.of(TextKey.STEP_ALG_SIMPLIFY, eq()))
        if (l.constant && !r.constant) {
            l = r.also { r = l }
            add(TextKey.STEP_TITLE_SWAP, UiText.of(TextKey.STEP_ALG_SWAP, eq()))
        }
        if (!r.constant) {
            val term = coefficient(r.a.let { if (it.isNegative) -it else it }, printer) + "x"
            val wasPositive = !r.a.isNegative
            l = Linear(l.a - r.a, l.b)
            r = Linear(Fraction.ZERO, r.b)
            add(
                TextKey.STEP_TITLE_BALANCE,
                UiText.of(if (wasPositive) TextKey.STEP_ALG_SUBTRACT else TextKey.STEP_ALG_ADD, term, eq()),
            )
        }
        if (l.constant) {
            val all = l.b.valueEquals(r.b)
            return Solution(problem, UiText.of(if (all) TextKey.ANSWER_ALL_NUMBERS else TextKey.ANSWER_NO_SOLUTION), steps, SolveMethod.LINEAR_EQUATION)
        }
        if (l.b.numerator != 0L) {
            val positive = !l.b.isNegative
            val amount = printer.number(if (positive) l.b else -l.b)
            r = Linear(Fraction.ZERO, r.b - l.b)
            l = Linear(l.a, Fraction.ZERO)
            add(TextKey.STEP_TITLE_BALANCE, UiText.of(if (positive) TextKey.STEP_ALG_SUBTRACT else TextKey.STEP_ALG_ADD, amount, eq()))
        }
        if (!l.a.valueEquals(Fraction.ONE)) {
            val divisor = l.a
            r = Linear(Fraction.ZERO, r.b / divisor)
            l = Linear(Fraction.ONE, Fraction.ZERO)
            if (divisor.valueEquals(-Fraction.ONE)) {
                add(TextKey.STEP_TITLE_BALANCE, UiText.of(TextKey.STEP_ALG_NEGATE, eq()))
            } else {
                add(TextKey.STEP_TITLE_BALANCE, UiText.of(TextKey.STEP_ALG_DIVIDE, printer.number(divisor), eq()))
            }
        }
        return Solution(problem, UiText.of(TextKey.ANSWER_X_EQUALS, printer.number(r.b.simplified())), steps, SolveMethod.LINEAR_EQUATION)
    }

    private fun linear(node: Node): Linear = when (node) {
        is NumNode -> Linear(Fraction.ZERO, node.value)
        is VarNode -> Linear(Fraction.ONE, Fraction.ZERO)
        is ParenNode -> linear(node.child)
        is NegNode -> -linear(node.child)
        is SqrtNode -> {
            val inner = linear(node.child)
            if (!inner.constant) throw SolverException(TextKey.SOLVER_ERR_NOT_LINEAR)
            Linear(Fraction.ZERO, Evaluator.sqrtOf(Value(inner.b)).value)
        }
        is BinNode -> {
            val l = linear(node.left)
            val r = linear(node.right)
            when (node.op) {
                BinaryOp.ADD -> l + r
                BinaryOp.SUBTRACT -> l - r
                BinaryOp.MULTIPLY -> when {
                    l.constant -> r.times(l.b)
                    r.constant -> l.times(r.b)
                    else -> throw SolverException(TextKey.SOLVER_ERR_NOT_LINEAR)
                }
                BinaryOp.DIVIDE -> {
                    if (!r.constant) throw SolverException(TextKey.SOLVER_ERR_NOT_LINEAR)
                    if (r.b.numerator == 0L) throw SolverException(TextKey.SOLVER_ERR_DIVIDE_BY_ZERO)
                    l.times(r.b.reciprocal())
                }
                BinaryOp.POWER -> {
                    if (!l.constant || !r.constant) throw SolverException(TextKey.SOLVER_ERR_NOT_LINEAR)
                    Linear(Fraction.ZERO, Evaluator.apply(BinaryOp.POWER, l.b, r.b))
                }
            }
        }
    }

    private fun format(v: Linear, printer: ExpressionPrinter): String {
        if (v.constant) return printer.number(v.b)
        val x = when {
            v.a.valueEquals(Fraction.ONE) -> "x"
            v.a.valueEquals(-Fraction.ONE) -> Symbols.MINUS + "x"
            else -> coefficient(v.a, printer) + "x"
        }
        return when {
            v.b.numerator == 0L -> x
            v.b.isNegative -> "$x ${Symbols.MINUS} ${printer.number(-v.b)}"
            else -> "$x ${Symbols.PLUS} ${printer.number(v.b)}"
        }
    }

    private fun coefficient(a: Fraction, printer: ExpressionPrinter): String {
        val s = a.simplified()
        if (s.valueEquals(Fraction.ONE)) return ""
        return if (s.isWhole) printer.number(s) else "(${printer.number(s)})"
    }
}
