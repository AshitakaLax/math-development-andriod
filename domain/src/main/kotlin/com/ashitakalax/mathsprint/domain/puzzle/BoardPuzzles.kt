package com.ashitakalax.mathsprint.domain.puzzle

import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import kotlin.random.Random

// ---------------------------------------------------------------------------------------------
// Number pyramid: each brick is the sum of the two bricks under it.

/** A brick's position: [row] 0 is the bottom, and [index] counts from the left. */
data class Brick(val row: Int, val index: Int)

data class NumberPyramid(val base: Int, val values: Map<Brick, Int>, val hidden: Set<Brick>) {
    val rows: Int get() = base

    fun bricksInRow(row: Int): Int = base - row

    fun isCorrect(answers: Map<Brick, Int>): Boolean = hidden.all { answers[it] == values[it] }

    companion object {
        fun baseForLevel(level: Int): Int = when {
            level <= 10 -> 3
            level <= 20 -> 4
            else -> 5
        }

        fun forLevel(level: Int, random: Random): NumberPyramid {
            val base = baseForLevel(level)
            val maxBase = when {
                level <= 5 -> 5
                level <= 10 -> 10
                level <= 20 -> 6 + level / 2
                else -> 4 + level / 3
            }
            val values = mutableMapOf<Brick, Int>()
            for (i in 0 until base) values[Brick(0, i)] = 1 + random.nextInt(maxBase)
            for (r in 1 until base) for (i in 0 until base - r) {
                values[Brick(r, i)] = values.getValue(Brick(r - 1, i)) + values.getValue(Brick(r - 1, i + 1))
            }
            val target = when (base) {
                3 -> if (level <= 5) 2 else 3
                4 -> if (level <= 15) 4 else 6
                else -> if (level <= 25) 7 else 9
            }
            // Bottom bricks can only be hidden from level 6, where working backwards begins.
            val candidates = values.keys.filter { level > 5 || it.row > 0 }.shuffled(random)
            val hidden = mutableSetOf<Brick>()
            for (brick in candidates) {
                if (hidden.size >= target) break
                hidden += brick
                if (!solvable(base, values.keys - hidden)) hidden -= brick
            }
            return NumberPyramid(base, values, hidden)
        }

        /** True when the known bricks determine every other brick, one sum or difference at a time. */
        fun solvable(base: Int, known: Set<Brick>): Boolean {
            val k = known.toMutableSet()
            var changed = true
            while (changed) {
                changed = false
                for (r in 1 until base) for (i in 0 until base - r) {
                    val top = Brick(r, i)
                    val left = Brick(r - 1, i)
                    val right = Brick(r - 1, i + 1)
                    val count = listOf(top, left, right).count { it in k }
                    if (count == 2) {
                        k += listOf(top, left, right)
                        changed = true
                    }
                }
            }
            return k.size == base * (base + 1) / 2
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Equation grid: two row equations and two column equations that cross.
//
//     a  op1  b  =  c
//    op3     op4
//     d  op2  e  =  f
//     =       =
//     g       h

enum class GridCell { A, B, C, D, E, F, G, H }

data class EquationGrid(
    val values: Map<GridCell, Int>,
    /** row 1, row 2, column 1, column 2 */
    val ops: List<Operation>,
    val hidden: Set<GridCell>,
) {
    fun isCorrect(answers: Map<GridCell, Int>): Boolean = hidden.all { answers[it] == values[it] }

    companion object {
        /** Each equation as (left, right, result) cells, with the operation index into [ops]. */
        val equations: List<Triple<GridCell, GridCell, GridCell>> = listOf(
            Triple(GridCell.A, GridCell.B, GridCell.C),
            Triple(GridCell.D, GridCell.E, GridCell.F),
            Triple(GridCell.A, GridCell.D, GridCell.G),
            Triple(GridCell.B, GridCell.E, GridCell.H),
        )

        fun forLevel(level: Int, random: Random): EquationGrid {
            val ops = when {
                level <= 10 -> listOf(Operation.PLUS, Operation.MINUS)
                level <= 20 -> listOf(Operation.PLUS, Operation.MINUS, Operation.TIMES)
                else -> Operation.entries
            }
            val maxValue = 5 + level
            val hiddenCount = when {
                level <= 10 -> 2
                level <= 20 -> 3
                else -> 4
            }
            repeat(2_000) {
                val chosen = List(4) { ops.random(random) }
                val v = mutableMapOf(
                    GridCell.A to 1 + random.nextInt(maxValue),
                    GridCell.B to 1 + random.nextInt(maxValue),
                    GridCell.D to 1 + random.nextInt(maxValue),
                    GridCell.E to 1 + random.nextInt(maxValue),
                )
                var ok = true
                equations.forEachIndexed { i, (x, y, z) ->
                    val r = chosen[i].apply(v.getValue(x), v.getValue(y))
                    if (r == null || r > 150) ok = false else v[z] = r
                }
                if (!ok) return@repeat
                val hidden = mutableSetOf<GridCell>()
                for (cell in GridCell.entries.shuffled(random)) {
                    if (hidden.size >= hiddenCount) break
                    hidden += cell
                    if (!solvable(GridCell.entries.toSet() - hidden, chosen, v)) hidden -= cell
                }
                if (hidden.size == hiddenCount) return EquationGrid(v, chosen, hidden)
            }
            error("No equation grid found for level $level")
        }

        /** True when the known cells fill every other cell, one equation at a time. */
        fun solvable(known: Set<GridCell>, ops: List<Operation>, values: Map<GridCell, Int>): Boolean {
            val k = known.toMutableSet()
            var changed = true
            while (changed) {
                changed = false
                equations.forEachIndexed { i, (x, y, z) ->
                    val missing = listOf(x, y, z).filter { it !in k }
                    if (missing.size == 1 && canWorkOut(missing[0], x, y, z, ops[i], values)) {
                        k += missing[0]
                        changed = true
                    }
                }
            }
            return k.size == GridCell.entries.size
        }

        /** Whether one missing cell can be worked out from the other two without guessing. */
        private fun canWorkOut(
            missing: GridCell,
            x: GridCell,
            y: GridCell,
            z: GridCell,
            op: Operation,
            v: Map<GridCell, Int>,
        ): Boolean = when (missing) {
            z -> true
            // x op y = z: x is z − y, z + y, z ÷ y or z × y; a zero makes × and ÷ ambiguous.
            x -> !(op == Operation.TIMES && v.getValue(y) == 0)
            else -> !(op == Operation.TIMES && v.getValue(x) == 0) && !(op == Operation.DIVIDE && v.getValue(z) == 0)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Bubble pop: pop only the bubbles that match the rule.

sealed interface BubbleRule {
    fun matches(n: Int): Boolean
    val text: UiText

    data class MultiplesOf(val k: Int) : BubbleRule {
        override fun matches(n: Int) = n % k == 0
        override val text get() = UiText.of(TextKey.BUBBLE_MULTIPLES, k)
    }

    data object Even : BubbleRule {
        override fun matches(n: Int) = n % 2 == 0
        override val text get() = UiText.of(TextKey.BUBBLE_EVEN)
    }

    data object Odd : BubbleRule {
        override fun matches(n: Int) = n % 2 == 1
        override val text get() = UiText.of(TextKey.BUBBLE_ODD)
    }

    data class GreaterThan(val limit: Int) : BubbleRule {
        override fun matches(n: Int) = n > limit
        override val text get() = UiText.of(TextKey.BUBBLE_GREATER, limit)
    }

    data class FactorsOf(val n: Int) : BubbleRule {
        override fun matches(n: Int) = n > 0 && this.n % n == 0
        override val text get() = UiText.of(TextKey.BUBBLE_FACTORS, n)
    }

    data object Primes : BubbleRule {
        override fun matches(n: Int) = n >= 2 && (2..kotlin.math.sqrt(n.toDouble()).toInt()).none { n % it == 0 }
        override val text get() = UiText.of(TextKey.BUBBLE_PRIMES)
    }

    /** Pop two bubbles that add up to [sum]: a pop, then its partner. */
    data class PairsTo(val sum: Int) : BubbleRule {
        override fun matches(n: Int) = n in 0..sum
        override val text get() = UiText.of(TextKey.BUBBLE_PAIRS, sum)
    }
}

data class BubbleRound(val rule: BubbleRule, val numbers: List<Int>) {
    /** How many good pops there are. For pairs, loners are larger than the sum, so they never count. */
    val targets: Int get() = numbers.count { rule.matches(it) }
}

object BubblePopPuzzle {
    const val BUBBLES = 18

    fun ruleFor(level: Int, random: Random): BubbleRule = when {
        level <= 5 -> if (random.nextBoolean()) BubbleRule.Even else BubbleRule.Odd
        level <= 10 -> if (random.nextBoolean()) BubbleRule.GreaterThan(5 + random.nextInt(10)) else BubbleRule.MultiplesOf(listOf(2, 5, 10).random(random))
        level <= 15 -> BubbleRule.MultiplesOf(listOf(3, 4, 6).random(random))
        level <= 20 -> BubbleRule.PairsTo(10)
        level <= 25 -> if (random.nextBoolean()) BubbleRule.FactorsOf(listOf(24, 36, 48).random(random)) else BubbleRule.MultiplesOf(listOf(7, 8, 9).random(random))
        else -> if (random.nextBoolean()) BubbleRule.Primes else BubbleRule.PairsTo(20)
    }

    fun level(level: Int, random: Random): BubbleRound {
        val rule = ruleFor(level, random)
        val numbers = when (rule) {
            is BubbleRule.PairsTo -> buildList {
                repeat(BUBBLES / 2 - 2) {
                    val a = random.nextInt(1, rule.sum)
                    add(a)
                    add(rule.sum - a)
                }
                // Loners: bigger than the sum, so no partner can exist.
                repeat(4) { add(rule.sum + 1 + random.nextInt(9)) }
            }
            else -> {
                val max = when {
                    level <= 5 -> 20
                    level <= 15 -> 50
                    else -> 100
                }
                val good = (1..max).filter { rule.matches(it) }.shuffled(random).take(BUBBLES * 2 / 5)
                val bad = (1..max).filterNot { rule.matches(it) }.shuffled(random).take(BUBBLES - good.size)
                good + bad
            }
        }
        return BubbleRound(rule, numbers.shuffled(random))
    }
}
