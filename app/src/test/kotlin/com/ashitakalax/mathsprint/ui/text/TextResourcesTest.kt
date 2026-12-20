package com.ashitakalax.mathsprint.ui.text

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.ashitakalax.mathsprint.domain.gamification.AppTheme
import com.ashitakalax.mathsprint.domain.gamification.Badge
import com.ashitakalax.mathsprint.domain.generator.GeneratorOptions
import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.generator.Verdict
import com.ashitakalax.mathsprint.domain.learn.Flashcards
import com.ashitakalax.mathsprint.domain.learn.Lessons
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.puzzle.BubblePopPuzzle
import com.ashitakalax.mathsprint.domain.puzzle.PuzzleType
import com.ashitakalax.mathsprint.domain.puzzle.SequencePuzzle
import com.ashitakalax.mathsprint.domain.puzzle.Sudoku
import com.ashitakalax.mathsprint.domain.session.AnsweredQuestion
import com.ashitakalax.mathsprint.domain.session.Recommendations
import com.ashitakalax.mathsprint.domain.session.TopicScore
import com.ashitakalax.mathsprint.domain.session.TopicText
import com.ashitakalax.mathsprint.domain.solver.MathSolver
import com.ashitakalax.mathsprint.domain.solver.SolveResult
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiArg
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.domain.text.debugString
import com.ashitakalax.mathsprint.ui.solver.SolverViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

/**
 * Every piece of text the domain produces must have a string resource with exactly as many
 * placeholders as it has arguments: too few arguments crash `getString`, and too many leave a
 * number out of a hint. The texts come from running the generators, the solver and the puzzles,
 * so a key that is added without its resource, or with the wrong placeholders, fails here.
 */
@RunWith(RobolectricTestRunner::class)
class TextResourcesTest {
    private val resources: Resources = ApplicationProvider.getApplicationContext<android.content.Context>().resources
    private val placeholder = Regex("""%(\d+)\$[sd]""")
    private val unnumbered = Regex("""%[sd]""")

    @Test
    fun everyKeyHasANonEmptyString() {
        for (key in TextKey.entries) {
            val raw = resources.getString(key.stringRes())
            assertTrue("$key is empty", raw.isNotBlank())
            assertFalse("$key uses unnumbered placeholders: $raw", unnumbered.containsMatchIn(raw))
        }
    }

    @Test
    fun generatedQuestionsResolve() {
        val variants = listOf(GeneratorOptions(), GeneratorOptions(allowNegatives = true, divisionRemainders = true))
        val texts = buildList {
            for (options in variants) for (topic in Topic.entries) for (difficulty in Difficulty.entries) {
                val generator = MathProblemGenerator(Random(topic.ordinal * 31 + difficulty.ordinal), options)
                repeat(150) {
                    val q = generator.next(topic, difficulty)
                    add(q.instruction)
                    add(q.hint)
                    add(q.explanation)
                    add(Flashcards.trickFor(q))
                }
            }
            for (a in 1..20) for (b in 1..20) Flashcards.tableTrick(a, b)?.let(::add)
        }
        checkAll(texts)
    }

    @Test
    fun solverStepsAndErrorsResolve() {
        val inputs = SolverViewModel.EXAMPLES + listOf(
            "1234 + 9876", "1000 − 1", "5003 − 2847", "999 × 99", "7 × 8", "1000 ÷ 7", "84 ÷ 4", "3 ÷ 5",
            "2/3 ÷ 4/5", "3/4 − 1/4", "5/6 × 3/10", "7/4 + 1/4", "2.5 + 1.25", "√16", "√2", "2^10",
            "3x − 7 = 2x + 5", "x/2 = 5", "4(x + 1) = 20", "x = x", "x + 1 = x", "2 + 2 = 4", "3 = 4", "42",
            "", "2 +", "(3 + 4", "3 + 4)", "5 ÷ 0", "1/0", "x × x = 4", "abc", "2 ^ 200", "99999999999 × 99999999999",
            "√(−4)", "2..3", "x + y = 3",
        )
        val texts = buildList {
            for (input in inputs) {
                when (val result = MathSolver.solve(input)) {
                    is SolveResult.Failure -> add(result.reason)
                    is SolveResult.Success -> {
                        add(result.solution.answer)
                        result.solution.steps.forEach { add(it.title); add(it.detail) }
                    }
                }
            }
        }
        checkAll(texts)
    }

    @Test
    fun puzzleTextsResolve() {
        val texts = buildList {
            for (level in 1..PuzzleType.LEVELS) {
                add(BubblePopPuzzle.level(level, PuzzleType.BUBBLE_POP.randomFor(level)).rule.text)
                SequencePuzzle.level(level, PuzzleType.SEQUENCE.randomFor(level)).forEach { add(it.rule) }
            }
            for (level in listOf(1, 5, 11, 15, 21, 28)) {
                val puzzle = Sudoku.forLevel(level, PuzzleType.SUDOKU.randomFor(level))
                val grid = puzzle.givens.toMutableList()
                // A wrong digit first, then hints until the grid is full.
                val empty = grid.indexOf(0)
                grid[empty] = puzzle.solution[empty] % puzzle.shape.size + 1
                Sudoku.hint(grid, puzzle)?.let { add(it.reason) }
                grid[empty] = 0
                while (true) {
                    val hint = Sudoku.hint(grid, puzzle) ?: break
                    add(hint.reason)
                    grid[hint.cell] = hint.value ?: puzzle.solution[hint.cell]
                }
            }
        }
        checkAll(texts)
    }

    @Test
    fun catalogueTextsResolve() {
        val texts = buildList {
            Topic.entries.forEach { topic ->
                add(UiText.of(TopicText.name(topic)))
                Lessons.forTopic(topic).forEach { add(UiText(it.title)); add(UiText(it.body)) }
            }
            Badge.entries.forEach { add(UiText(it.title)); add(UiText(it.description)) }
            AppTheme.entries.forEach { add(UiText(it.title)) }
            PuzzleType.entries.forEach { add(UiText(it.title)); add(UiText(it.description)) }
        }
        checkAll(texts)
    }

    @Test
    fun recommendationsResolve() {
        val generator = MathProblemGenerator(Random(5))
        fun answered(topic: Topic, count: Int, verdict: Verdict) = List(count) {
            AnsweredQuestion(generator.next(topic, Difficulty.ELEMENTARY), null, verdict, 1_000, hintUsed = false)
        }
        fun missed(topic: Topic, count: Int) = answered(topic, count, Verdict.WRONG)
        val cases = listOf(
            answered(Topic.ADDITION, 3, Verdict.CORRECT),
            missed(Topic.MULTIPLICATION, 1),
            missed(Topic.MULTIPLICATION, 6),
            missed(Topic.FRACTIONS, 3) + missed(Topic.ADDITION, 1),
        )
        val texts = cases.mapNotNull { review ->
            val scores = review.groupBy { it.question.topic }.map { (topic, items) -> TopicScore(topic, 0, items.size) }
            Recommendations.from(review, scores)
        }
        assertEquals(cases.size, texts.size)
        checkAll(texts)
    }

    private fun checkAll(texts: List<UiText>) {
        assertTrue("no texts were produced", texts.isNotEmpty())
        texts.forEach(::check)
    }

    /** Checks [text] and every text nested in it, then resolves the whole thing. */
    private fun check(text: UiText) {
        val raw = resources.getString(text.key.stringRes())
        val highest = placeholder.findAll(raw).maxOfOrNull { it.groupValues[1].toInt() } ?: 0
        assertEquals("${text.debugString()} against \"$raw\"", highest, text.args.size)
        text.args.filterIsInstance<UiArg.Nested>().forEach { check(it.text) }
        val shown = resources.resolve(text)
        assertFalse("${text.debugString()} left a placeholder: $shown", placeholder.containsMatchIn(shown))
    }
}
