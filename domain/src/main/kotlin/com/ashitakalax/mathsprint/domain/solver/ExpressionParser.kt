package com.ashitakalax.mathsprint.domain.solver

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.math.MathFormat
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.domain.text.TextKey
import java.math.BigDecimal

/** A parse or arithmetic problem, explained in words the learner can act on. */
class SolverException(val reason: TextKey, vararg val args: Any) : Exception(reason.name)

enum class BinaryOp { ADD, SUBTRACT, MULTIPLY, DIVIDE, POWER }

/** The expression tree. Parentheses stay in the tree so the steps can show and remove them. */
sealed interface Node

/**
 * A number. [fractionLiteral] marks one written with the fraction bar, such as `3/4`; [decimal]
 * one written with a decimal point.
 */
data class NumNode(
    val value: Fraction,
    val fractionLiteral: Boolean = false,
    val decimal: Boolean = false,
    val approximate: Boolean = false,
) : Node

data class VarNode(val name: String = "x") : Node
data class BinNode(val op: BinaryOp, val left: Node, val right: Node, val implicit: Boolean = false) : Node
data class NegNode(val child: Node) : Node
data class SqrtNode(val child: Node) : Node
data class ParenNode(val child: Node) : Node

/** A parsed input: an expression, or an equation with a left and right side. */
data class ParsedInput(val left: Node, val right: Node?) {
    val usesDecimals: Boolean get() = anyNode { it is NumNode && it.decimal }
    val hasVariable: Boolean get() = anyNode { it is VarNode }

    private fun anyNode(test: (Node) -> Boolean): Boolean = left.any(test) || (right?.any(test) ?: false)
}

fun Node.any(test: (Node) -> Boolean): Boolean = test(this) || when (this) {
    is BinNode -> left.any(test) || right.any(test)
    is NegNode -> child.any(test)
    is SqrtNode -> child.any(test)
    is ParenNode -> child.any(test)
    else -> false
}

/**
 * Reads what the math keypad types: digits, `.`, `+ − × ÷`, `( )`, `^` with `²` and `³`, `√`, the
 * fraction bar `/`, `x` and `=`. Hyphens, `*` and `:` are accepted for people with a keyboard.
 *
 * A fraction bar between two plain numbers makes one fraction (`1/3`), so `1/3 + 1/4` is solved
 * as fraction addition; anywhere else it divides.
 */
object ExpressionParser {

    fun parse(input: String): ParsedInput {
        val tokens = tokenize(input)
        if (tokens.isEmpty()) throw SolverException(TextKey.SOLVER_ERR_EMPTY)
        val parser = Parser(tokens)
        val left = parser.expression()
        var right: Node? = null
        if (parser.peek() is Token.Equals) {
            parser.next()
            right = parser.expression()
        }
        when (parser.peek()) {
            null -> Unit
            Token.Close -> throw SolverException(TextKey.SOLVER_ERR_PARENTHESES)
            else -> throw SolverException(TextKey.SOLVER_ERR_SYNTAX)
        }
        return ParsedInput(left, right)
    }

    private sealed interface Token {
        data class Number(val text: String) : Token
        data class Operator(val op: BinaryOp) : Token
        data object Minus : Token
        data object FractionBar : Token
        data object Open : Token
        data object Close : Token
        data object Root : Token
        data object X : Token
        data object Equals : Token
        data class Superscript(val exponent: Int) : Token
    }

    private fun tokenize(input: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    while (i < input.length && (input[i].isDigit() || input[i] == '.')) i++
                    val text = input.substring(start, i)
                    if (text.count { it == '.' } > 1 || text == ".") throw SolverException(TextKey.SOLVER_ERR_SYNTAX)
                    tokens += Token.Number(text)
                }
                c == '+' -> { tokens += Token.Operator(BinaryOp.ADD); i++ }
                c == '-' || c == '−' || c == '–' -> { tokens += Token.Minus; i++ }
                c == '×' || c == '*' || c == '·' -> { tokens += Token.Operator(BinaryOp.MULTIPLY); i++ }
                c == '÷' || c == ':' -> { tokens += Token.Operator(BinaryOp.DIVIDE); i++ }
                c == '/' || c == '⁄' -> { tokens += Token.FractionBar; i++ }
                c == '^' -> { tokens += Token.Operator(BinaryOp.POWER); i++ }
                c == '²' -> { tokens += Token.Superscript(2); i++ }
                c == '³' -> { tokens += Token.Superscript(3); i++ }
                c == '(' || c == '[' -> { tokens += Token.Open; i++ }
                c == ')' || c == ']' -> { tokens += Token.Close; i++ }
                c == '√' -> { tokens += Token.Root; i++ }
                c == 'x' || c == 'X' -> { tokens += Token.X; i++ }
                c == '=' -> { tokens += Token.Equals; i++ }
                else -> throw SolverException(TextKey.SOLVER_ERR_CHARACTER, c.toString())
            }
        }
        return tokens
    }

    private class Parser(private val tokens: List<Token>) {
        private var pos = 0

        fun peek(): Token? = tokens.getOrNull(pos)
        fun next(): Token = tokens.getOrNull(pos++) ?: throw SolverException(TextKey.SOLVER_ERR_SYNTAX)

        // expression := term (('+' | '−') term)*
        fun expression(): Node {
            var node = term()
            while (true) {
                node = when (peek()) {
                    is Token.Operator -> if ((peek() as Token.Operator).op == BinaryOp.ADD) {
                        next(); BinNode(BinaryOp.ADD, node, term())
                    } else return node
                    Token.Minus -> { next(); BinNode(BinaryOp.SUBTRACT, node, term()) }
                    else -> return node
                }
            }
        }

        // term := factor (('×' | '÷' | '/') factor | implicit factor)*
        fun term(): Node {
            var node = factor()
            while (true) {
                val t = peek()
                node = when {
                    t is Token.Operator && (t.op == BinaryOp.MULTIPLY || t.op == BinaryOp.DIVIDE) -> {
                        next(); BinNode(t.op, node, factor())
                    }
                    t == Token.FractionBar -> { next(); BinNode(BinaryOp.DIVIDE, node, factor()) }
                    // 2x, 3(x + 1), 2√9, (1 + 2)(3 + 4)
                    t == Token.X || t == Token.Open || t == Token.Root || (t is Token.Number && node !is NumNode) ->
                        BinNode(BinaryOp.MULTIPLY, node, factor(), implicit = true)
                    else -> return node
                }
            }
        }

        // factor := '−' factor | power
        fun factor(): Node {
            if (peek() == Token.Minus) {
                next()
                val inner = factor()
                return if (inner is NumNode) inner.copy(value = -inner.value) else NegNode(inner)
            }
            return power()
        }

        // power := postfix ('^' factor)?
        fun power(): Node {
            val base = postfix()
            val t = peek()
            if (t is Token.Operator && t.op == BinaryOp.POWER) {
                next()
                return BinNode(BinaryOp.POWER, base, factor())
            }
            return base
        }

        // postfix := primary ('²' | '³')*
        fun postfix(): Node {
            var node = primary()
            while (true) {
                val t = peek() as? Token.Superscript ?: return node
                next()
                node = BinNode(BinaryOp.POWER, node, NumNode(Fraction.of(t.exponent.toLong())))
            }
        }

        fun primary(): Node = when (val t = next()) {
            is Token.Number -> {
                val first = number(t.text)
                val bar = peek() == Token.FractionBar && tokens.getOrNull(pos + 1) is Token.Number
                if (bar && !first.decimal) {
                    val denominatorText = (tokens[pos + 1] as Token.Number).text
                    if (denominatorText.contains('.')) {
                        first
                    } else {
                        pos += 2
                        val denominator = denominatorText.toLong()
                        if (denominator == 0L) throw SolverException(TextKey.SOLVER_ERR_DIVIDE_BY_ZERO)
                        NumNode(Fraction.of(first.value.numerator, denominator), fractionLiteral = true)
                    }
                } else {
                    first
                }
            }
            Token.X -> VarNode()
            Token.Open -> {
                val inner = expression()
                if (peek() != Token.Close) throw SolverException(TextKey.SOLVER_ERR_PARENTHESES)
                next()
                ParenNode(inner)
            }
            Token.Root -> SqrtNode(postfixAfterRoot())
            else -> throw SolverException(TextKey.SOLVER_ERR_SYNTAX)
        }

        /** `√49`, `√(16 + 9)`; a square after the root applies to the root: `√9²` is `(√9)²`. */
        private fun postfixAfterRoot(): Node = primary()

        private fun number(text: String): NumNode = try {
            if (text.contains('.')) {
                val d = BigDecimal(text)
                val scale = d.scale().coerceAtLeast(0)
                if (scale > 6) throw SolverException(TextKey.SOLVER_ERR_TOO_BIG)
                NumNode(
                    Fraction.of(d.movePointRight(scale).longValueExact(), BigDecimal.TEN.pow(scale).longValueExact()),
                    decimal = true,
                )
            } else {
                if (text.length > 12) throw SolverException(TextKey.SOLVER_ERR_TOO_BIG)
                NumNode(Fraction.of(text.toLong()))
            }
        } catch (_: NumberFormatException) {
            throw SolverException(TextKey.SOLVER_ERR_SYNTAX)
        } catch (_: ArithmeticException) {
            throw SolverException(TextKey.SOLVER_ERR_TOO_BIG)
        }
    }
}

/**
 * Writes a tree back out with the app's symbols: `3 + 4 × (6 − 2)²`, `2x + 5`, `√49`.
 * In [decimalMode] values that end are shown as decimals rather than fractions.
 */
class ExpressionPrinter(private val decimalMode: Boolean) {

    fun print(node: Node): String = when (node) {
        is NumNode -> value(node)
        is VarNode -> node.name
        is NegNode -> Symbols.MINUS + wrapIfCompound(node.child)
        is SqrtNode -> Symbols.ROOT + wrapIfCompound(node.child)
        is ParenNode -> "(" + print(node.child) + ")"
        is BinNode -> when (node.op) {
            BinaryOp.ADD -> "${print(node.left)} ${Symbols.PLUS} ${print(node.right)}"
            BinaryOp.SUBTRACT -> "${print(node.left)} ${Symbols.MINUS} ${print(node.right)}"
            BinaryOp.MULTIPLY -> if (node.implicit && node.left is NumNode && node.right !is NumNode) {
                print(node.left) + print(node.right)
            } else {
                "${print(node.left)} ${Symbols.TIMES} ${print(node.right)}"
            }
            BinaryOp.DIVIDE -> "${print(node.left)} ${Symbols.DIVIDE} ${print(node.right)}"
            BinaryOp.POWER -> {
                val exponent = node.right
                val base = wrapIfCompound(node.left)
                if (exponent is NumNode && exponent.value.isWhole && exponent.value.numerator in 0..99) {
                    base + MathFormat.superscript(exponent.value.numerator)
                } else {
                    "$base^${wrapIfCompound(exponent)}"
                }
            }
        }
    }

    fun value(node: NumNode): String {
        val v = node.value
        if (node.fractionLiteral) return MathFormat.fraction(v)
        return number(v, node.approximate)
    }

    /** A value as the solver shows it; a rounded value is always shown as a decimal. */
    fun number(v: Fraction, approximate: Boolean = false): String {
        if (v.denominator == 1L) return MathFormat.number(v.numerator)
        if (decimalMode || approximate) decimalOf(v)?.let { return MathFormat.decimal(it) }
        return MathFormat.fraction(v.simplified())
    }

    private fun wrapIfCompound(node: Node): String = when (node) {
        is BinNode, is NegNode -> "(" + print(node) + ")"
        is NumNode -> if (node.value.isNegative || (node.fractionLiteral && !node.value.isWhole)) "(" + print(node) + ")" else print(node)
        else -> print(node)
    }

    companion object {
        /** The exact decimal of a fraction whose denominator has only 2s and 5s, else null. */
        fun decimalOf(v: Fraction): BigDecimal? {
            val s = v.simplified()
            var d = s.denominator
            while (d % 2 == 0L) d /= 2
            while (d % 5 == 0L) d /= 5
            if (d != 1L) return null
            return BigDecimal(s.numerator).divide(BigDecimal(s.denominator))
        }
    }
}
