package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import kotlin.random.Random

/**
 * Makes questions for every topic and tier.
 *
 * It never asks the same fact twice in a row, and avoids the last few facts when it can. Division
 * comes from multiplication pairs, so it never divides by zero and has whole answers unless
 * remainders are switched on. Beginner tiers never go below zero, and fraction answers are kept in
 * simplest form.
 *
 * The same [random] seed always gives the same questions, which is how two players in an online
 * match share a question list without sending it.
 */
class MathProblemGenerator(
    private val random: Random = Random.Default,
    val options: GeneratorOptions = GeneratorOptions(),
) {
    private val counting = CountingGenerator(random)
    private val addition = AdditionGenerator(random)
    private val subtraction = SubtractionGenerator(random, options)
    private val multiplication = MultiplicationGenerator(random, options)
    private val division = DivisionGenerator(random, options)
    private val exponents = ExponentGenerator(random)
    private val fractions = FractionGenerator(random)

    private val recent = ArrayDeque<String>()

    fun next(topic: Topic, difficulty: Difficulty): Question {
        var candidate = create(topic, difficulty)
        var tries = 0
        // A focused table walks its own order, and tiny pools (counting to 5) run out of new facts.
        val avoidRecent = options.focusTable == null
        while (avoidRecent && tries < MAX_TRIES && isRecent(candidate.factKey, strict = tries < MAX_TRIES / 2)) {
            candidate = create(topic, difficulty)
            tries++
        }
        remember(candidate.factKey)
        return candidate
    }

    /** One of [topics], chosen at random, at [difficulty]. */
    fun next(topics: List<Topic>, difficulty: Difficulty): Question = next(topics[random.nextInt(topics.size)], difficulty)

    /** A question that is not checked against the recent facts, for building candidate pools. */
    fun candidate(topic: Topic, difficulty: Difficulty): Question = create(topic, difficulty)

    fun remember(factKey: String) {
        recent.addLast(factKey)
        while (recent.size > RECENT_WINDOW) recent.removeFirst()
    }

    fun isRecent(factKey: String, strict: Boolean = false): Boolean =
        if (strict) factKey in recent else recent.lastOrNull() == factKey

    private fun create(topic: Topic, difficulty: Difficulty): Question {
        val question = when (topic) {
            Topic.COUNTING -> counting.create(difficulty)
            Topic.ADDITION -> addition.create(difficulty)
            Topic.SUBTRACTION -> subtraction.create(difficulty)
            Topic.MULTIPLICATION -> multiplication.create(difficulty)
            Topic.DIVISION -> division.create(difficulty)
            Topic.EXPONENTS -> exponents.create(difficulty)
            Topic.FRACTIONS -> fractions.create(difficulty)
        }
        return question.copy(difficulty = difficulty)
    }

    private companion object {
        const val RECENT_WINDOW = 4
        const val MAX_TRIES = 24
    }
}
