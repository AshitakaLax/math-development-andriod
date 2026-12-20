package com.ashitakalax.mathsprint.domain.solver

import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.debugString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MathSolverTest {

    private fun solve(input: String): Solution = when (val result = MathSolver.solve(input)) {
        is SolveResult.Success -> result.solution
        is SolveResult.Failure -> fail("$input failed: ${result.reason.debugString()}") as Nothing
    }

    private fun failure(input: String): TextKey = when (val result = MathSolver.solve(input)) {
        is SolveResult.Success -> fail("$input solved as ${result.solution.answer.debugString()}") as Nothing
        is SolveResult.Failure -> result.reason.key
    }

    private fun Solution.details(): List<String> = steps.map { it.detail.debugString() }

    @Test
    fun `column addition carries`() {
        val s = solve("47+38")
        assertEquals(SolveMethod.COLUMN_ADDITION, s.method)
        assertEquals("ANSWER_PLAIN(85)", s.answer.debugString())
        assertEquals(
            listOf(
                "STEP_JOIN(STEP_ADD_COLUMN(COL_ONES, 7 + 8 = 15), STEP_WRITE_CARRY(5, 1, COL_TENS))",
                "STEP_JOIN(STEP_ADD_COLUMN_CARRY(COL_TENS, 4 + 3 + 1 = 8), STEP_WRITE(8))",
            ),
            s.details(),
        )
    }

    @Test
    fun `column subtraction borrows`() {
        val s = solve("62 − 28")
        assertEquals(SolveMethod.COLUMN_SUBTRACTION, s.method)
        assertEquals("ANSWER_PLAIN(34)", s.answer.debugString())
        assertEquals("STEP_SUB_BORROW(COL_ONES, 2, 8, UNIT_TEN, 6, 5, 12 − 8 = 4)", s.details()[0])
        assertEquals("STEP_SUB_COLUMN(COL_TENS, 5 − 2 = 3)", s.details()[1])
    }

    @Test
    fun `borrowing across a zero`() {
        val s = solve("504-268")
        assertEquals("ANSWER_PLAIN(236)", s.answer.debugString())
        assertEquals("STEP_SUB_BORROW_CHAIN(COL_ONES, 4, 8, COL_TENS, UNIT_HUNDRED, 5, 4, 14 − 8 = 6)", s.details()[0])
        assertEquals("STEP_SUB_COLUMN(COL_TENS, 9 − 6 = 3)", s.details()[1])
        assertEquals("STEP_SUB_COLUMN(COL_HUNDREDS, 4 − 2 = 2)", s.details()[2])
    }

    @Test
    fun `order of operations`() {
        val s = solve("3 + 4 × (6 − 2)²")
        assertEquals(SolveMethod.ORDER_OF_OPERATIONS, s.method)
        assertEquals("ANSWER_PLAIN(67)", s.answer.debugString())
        assertEquals(
            listOf(TextKey.STEP_TITLE_PARENTHESES, TextKey.STEP_TITLE_EXPONENTS, TextKey.STEP_TITLE_MULTIPLY, TextKey.STEP_TITLE_ADD),
            s.steps.map { it.title.key },
        )
    }

    @Test
    fun `long division`() {
        val s = solve("156 ÷ 12")
        assertEquals(SolveMethod.LONG_DIVISION, s.method)
        assertEquals("ANSWER_REMAINDER(13, 0)", s.answer.debugString())
        assertTrue(s.details().first().startsWith("STEP_DIV_GOES_INTO_ONE(12, 15, 1, 12, 3)"))
        assertEquals("STEP_DIV_BRING_DOWN(6, 36)", s.details()[1])
        assertEquals("STEP_DIV_GOES_INTO(12, 36, 3, 36, 0)", s.details()[2])
        assertEquals("ANSWER_REMAINDER(3, 2)", solve("17 ÷ 5").answer.debugString())
    }

    @Test
    fun `fractions with a common denominator`() {
        val s = solve("1/3 + 1/4")
        assertEquals(SolveMethod.FRACTIONS, s.method)
        assertEquals("ANSWER_PLAIN(7/12)", s.answer.debugString())
        assertEquals("STEP_FRAC_LCD(3, 4, 12)", s.details()[0])
    }

    @Test
    fun `fraction results are simplified`() {
        val s = solve("1/4 + 1/4")
        assertEquals("ANSWER_PLAIN(1/2)", s.answer.debugString())
        assertTrue(s.details().any { it.startsWith("STEP_FRAC_SIMPLIFY(2") })
        assertEquals("ANSWER_PLAIN(4/3)", solve("2/3 ÷ 1/2").answer.debugString())
    }

    @Test
    fun `linear equations`() {
        val s = solve("2x + 5 = 13")
        assertEquals(SolveMethod.LINEAR_EQUATION, s.method)
        assertEquals("ANSWER_X_EQUALS(4)", s.answer.debugString())
        assertEquals(listOf("STEP_ALG_SUBTRACT(5, 2x = 8)", "STEP_ALG_DIVIDE(2, x = 4)"), s.details())
        assertEquals("ANSWER_X_EQUALS(-3)".replace("-", "−"), solve("x + 7 = 4").answer.debugString())
        assertEquals("ANSWER_X_EQUALS(6)", solve("3(x - 2) = 12").answer.debugString())
        assertEquals("ANSWER_X_EQUALS(2)", solve("5x = 3x + 4").answer.debugString())
    }

    @Test
    fun `equations with every number or none`() {
        assertEquals(TextKey.ANSWER_ALL_NUMBERS, solve("x + 1 = 1 + x").answer.key)
        assertEquals(TextKey.ANSWER_NO_SOLUTION, solve("x + 1 = x + 2").answer.key)
    }

    @Test
    fun `checks number sentences`() {
        assertEquals(TextKey.ANSWER_TRUE, solve("3 × 4 = 12").answer.key)
        assertEquals(TextKey.ANSWER_FALSE, solve("3 × 4 = 13").answer.key)
    }

    @Test
    fun `square roots`() {
        assertEquals("ANSWER_PLAIN(7)", solve("√49").answer.debugString())
        val approx = solve("√2")
        assertTrue(approx.approximate)
        assertEquals("ANSWER_PLAIN(1.4142)", approx.answer.debugString())
    }

    @Test
    fun `explains what it cannot solve`() {
        assertEquals(TextKey.SOLVER_ERR_EMPTY, failure("  "))
        assertEquals(TextKey.SOLVER_ERR_DIVIDE_BY_ZERO, failure("5 ÷ 0"))
        assertEquals(TextKey.SOLVER_ERR_PARENTHESES, failure("(3 + 4"))
        assertEquals(TextKey.SOLVER_ERR_PARENTHESES, failure("3 + 4)"))
        assertEquals(TextKey.SOLVER_ERR_CHARACTER, failure("3 & 4"))
        assertEquals(TextKey.SOLVER_ERR_NOT_LINEAR, failure("x² = 4"))
        assertEquals(TextKey.SOLVER_ERR_NEEDS_EQUATION, failure("2x + 5"))
        assertEquals(TextKey.SOLVER_ERR_SYNTAX, failure("3 +"))
    }
}
