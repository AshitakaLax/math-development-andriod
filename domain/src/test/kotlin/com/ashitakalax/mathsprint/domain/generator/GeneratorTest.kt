package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.sameValueAs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GeneratorTest {

    private fun questions(topic: Topic, difficulty: Difficulty, options: GeneratorOptions = GeneratorOptions(), n: Int = 400): List<Question> {
        val generator = MathProblemGenerator(Random(topic.ordinal * 31L + difficulty.ordinal), options)
        return List(n) { generator.next(topic, difficulty) }
    }

    private fun everyTopicAndTier(block: (Topic, Difficulty) -> Unit) {
        for (topic in Topic.entries) for (difficulty in Difficulty.entries) block(topic, difficulty)
    }

    @Test
    fun `never asks the same fact twice in a row`() = everyTopicAndTier { topic, difficulty ->
        questions(topic, difficulty).zipWithNext().forEach { (a, b) ->
            assertNotEquals("$topic $difficulty", a.factKey, b.factKey)
        }
    }

    @Test
    fun `a focused table walks every fact without repeating one`() {
        for (ordered in listOf(true, false)) {
            val qs = questions(Topic.MULTIPLICATION, Difficulty.BEGINNER, GeneratorOptions(focusTable = 7, focusOrdered = ordered), n = 60)
            qs.zipWithNext().forEach { (a, b) -> assertNotEquals(a.factKey, b.factKey) }
            assertEquals((1..12).map { 7L * it }.toSet(), qs.take(12).map { (it.answer as Answer.Whole).value }.toSet())
        }
        val ordered = questions(Topic.MULTIPLICATION, Difficulty.BEGINNER, GeneratorOptions(focusTable = 3, focusOrdered = true), n = 3)
        assertEquals(listOf(3L, 6L, 9L), ordered.map { (it.answer as Answer.Whole).value })
    }

    @Test
    fun `answers are never negative unless negatives are allowed`() = everyTopicAndTier { topic, difficulty ->
        questions(topic, difficulty).forEach { q ->
            assertFalse("$topic $difficulty ${q.factKey} ${q.answer}", isNegative(q.answer))
        }
    }

    @Test
    fun `advanced subtraction can go below zero when allowed`() {
        val qs = questions(Topic.SUBTRACTION, Difficulty.ADVANCED, GeneratorOptions(allowNegatives = true))
        assertTrue(qs.any { isNegative(it.answer) })
    }

    @Test
    fun `division is exact unless remainders are on`() {
        everyTopicAndTier { topic, difficulty ->
            if (topic != Topic.DIVISION) return@everyTopicAndTier
            questions(topic, difficulty).forEach { q ->
                assertFalse(q.answer is Answer.WithRemainder)
                val parts = q.factKey.split('_')
                if (parts[0] == "DIV") assertEquals(q.factKey, 0L, parts[1].toLong() % parts[2].toLong())
            }
        }
        val withRemainders = questions(Topic.DIVISION, Difficulty.ADVANCED, GeneratorOptions(divisionRemainders = true))
        val remainders = withRemainders.mapNotNull { it.answer as? Answer.WithRemainder }
        assertTrue(remainders.isNotEmpty())
        remainders.forEach { assertTrue(it.remainder > 0) }
    }

    @Test
    fun `never divides by zero`() = everyTopicAndTier { topic, difficulty ->
        questions(topic, difficulty).forEach { q ->
            val tokens = (q.prompt as? Prompt.Equation)?.tokens ?: return@forEach
            tokens.zipWithNext().forEach { (a, b) ->
                if (a is MathToken.Op && a.symbol == "÷") assertNotEquals(q.factKey, MathToken.Num("0"), b)
            }
            tokens.filterIsInstance<MathToken.Frac>().forEach { assertNotEquals(q.factKey, "0", it.denominator) }
        }
    }

    @Test
    fun `products match their facts`() = everyTopicAndTier { topic, difficulty ->
        if (topic != Topic.MULTIPLICATION) return@everyTopicAndTier
        questions(topic, difficulty).forEach { q ->
            val tokens = (q.prompt as Prompt.Equation).tokens
            if (MathToken.Blank in tokens) return@forEach
            val (a, b) = q.factKey.removePrefix("MUL_").split('_').map { it.toLong() }
            assertEquals(q.factKey, Answer.Whole(a * b), q.answer)
        }
    }

    @Test
    fun `fraction answers that must be simplest are simplest`() = everyTopicAndTier { topic, difficulty ->
        questions(topic, difficulty).filter { it.requireSimplest }.forEach { q ->
            val answer = q.answer
            if (answer is Answer.Frac) assertTrue(q.factKey, answer.value.isSimplified || answer.value.isWhole)
        }
    }

    @Test
    fun `multiple choice offers four believable, different options including the answer`() = everyTopicAndTier { topic, difficulty ->
        val random = Random(7)
        questions(topic, difficulty, n = 150).forEach { q ->
            val options = Distractors.choices(q, random)
            val label = "$topic $difficulty ${q.factKey} $options"
            if (q.fixedOptions == null) assertEquals(label, 4, options.size)
            assertEquals(label, 1, options.count { it.sameValueAs(q.answer) })
            options.forEachIndexed { i, a -> options.drop(i + 1).forEach { b -> assertFalse(label, a.sameValueAs(b)) } }
            if (!isNegative(q.answer)) assertTrue(label, options.none(::isNegative))
        }
    }

    @Test
    fun `fifty-fifty keeps the answer and one wrong option`() {
        val q = questions(Topic.MULTIPLICATION, Difficulty.ELEMENTARY, n = 1).single()
        val random = Random(3)
        val options = Distractors.choices(q, random)
        val left = Distractors.fiftyFifty(options, q.answer, random)
        assertEquals(2, left.size)
        assertTrue(left.any { it.sameValueAs(q.answer) })
    }

    @Test
    fun `the same seed gives the same questions`() {
        val a = MathProblemGenerator(Random(42))
        val b = MathProblemGenerator(Random(42))
        repeat(50) {
            assertEquals(a.next(Topic.entries, Difficulty.INTERMEDIATE).factKey, b.next(Topic.entries, Difficulty.INTERMEDIATE).factKey)
        }
    }

    private fun isNegative(answer: Answer): Boolean = when (answer) {
        is Answer.Whole -> answer.value < 0
        is Answer.Decimal -> answer.value.signum() < 0
        is Answer.Frac -> answer.value < Fraction.ZERO
        is Answer.WithRemainder -> answer.quotient < 0 || answer.remainder < 0
        is Answer.Option -> false
    }
}
