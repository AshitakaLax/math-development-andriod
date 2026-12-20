package com.ashitakalax.mathsprint.domain.practice

import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import kotlin.random.Random

/** How a learner has done on one fact, such as `MUL_7_8`. */
data class FactStat(
    val factKey: String,
    val attempts: Int,
    val correct: Int,
    val avgResponseMs: Long,
    val lastPracticedAt: Long,
) {
    val accuracy: Double get() = if (attempts == 0) 0.0 else correct.toDouble() / attempts
    val masteryLevel: Int get() = Mastery.level(attempts, correct, avgResponseMs)

    /** This stat with one more answer folded in. */
    fun plus(wasCorrect: Boolean, responseMs: Long, at: Long): FactStat {
        val n = attempts + 1
        return copy(
            attempts = n,
            correct = correct + if (wasCorrect) 1 else 0,
            avgResponseMs = (avgResponseMs * attempts + responseMs) / n,
            lastPracticedAt = at,
        )
    }

    companion object {
        fun empty(factKey: String) = FactStat(factKey, 0, 0, 0, 0)
    }
}

object Mastery {
    const val MAX_LEVEL = 5
    private const val FAST_MS = 4_000L

    /**
     * 0 = not tried, 1 = learning, 2 = getting there, 3 = good, 4 = strong, 5 = mastered.
     * Mastery needs both accuracy and enough attempts; the top level also needs speed.
     */
    fun level(attempts: Int, correct: Int, avgResponseMs: Long): Int {
        if (attempts == 0) return 0
        val accuracy = correct.toDouble() / attempts
        return when {
            attempts >= 8 && accuracy >= 0.95 && avgResponseMs in 1..FAST_MS -> 5
            attempts >= 5 && accuracy >= 0.9 -> 4
            accuracy >= 0.75 -> 3
            accuracy >= 0.5 -> 2
            else -> 1
        }
    }
}

/**
 * Picks the next practice question so that weak facts come up more often: facts with many
 * mistakes or slow answers weigh more, and facts not seen for a while weigh a little more.
 * New facts sit in the middle, so practice keeps introducing them.
 */
class WeakSpotSelector(initial: Collection<FactStat>, private val random: Random) {
    private val stats = initial.associateBy { it.factKey }.toMutableMap()

    fun stat(factKey: String): FactStat = stats[factKey] ?: FactStat.empty(factKey)

    fun weight(factKey: String, now: Long): Double {
        val s = stats[factKey] ?: return NEW_FACT_WEIGHT
        if (s.attempts == 0) return NEW_FACT_WEIGHT
        val errorRate = 1.0 - s.accuracy
        val slowness = ((s.avgResponseMs - 4_000).toDouble() / 6_000).coerceIn(0.0, 1.0)
        val daysAway = ((now - s.lastPracticedAt).toDouble() / DAY_MS).coerceIn(0.0, 7.0)
        val fewTries = if (s.attempts < 3) 0.5 else 0.0
        return 1.0 + 4.0 * errorRate + 1.5 * slowness + 0.1 * daysAway + fewTries
    }

    fun pick(candidates: List<Question>, now: Long): Question {
        require(candidates.isNotEmpty())
        val weights = candidates.map { weight(it.factKey, now) }
        var roll = random.nextDouble() * weights.sum()
        candidates.forEachIndexed { i, q ->
            roll -= weights[i]
            if (roll <= 0) return q
        }
        return candidates.last()
    }

    fun record(factKey: String, correct: Boolean, responseMs: Long, at: Long) {
        stats[factKey] = stat(factKey).plus(correct, responseMs, at)
    }

    private companion object {
        const val NEW_FACT_WEIGHT = 2.0
        const val DAY_MS = 86_400_000.0
    }
}

/** Where a session's questions come from. */
fun interface QuestionSource {
    fun next(): Question

    /** Told how each question went, so a source can adapt during the game. */
    fun record(question: Question, correct: Boolean, responseMs: Long) {}
}

/** Questions from [topics] at random. */
class RandomQuestionSource(
    private val generator: MathProblemGenerator,
    private val topics: List<Topic>,
    private val difficulty: Difficulty,
) : QuestionSource {
    override fun next(): Question = generator.next(topics, difficulty)
}

/** Questions from [topics], with weak facts weighted up by [selector]. */
class AdaptiveQuestionSource(
    private val generator: MathProblemGenerator,
    private val topics: List<Topic>,
    private val difficulty: Difficulty,
    private val selector: WeakSpotSelector,
    private val clock: () -> Long,
    private val poolSize: Int = 6,
) : QuestionSource {
    override fun next(): Question {
        if (generator.options.focusTable != null) return generator.next(topics, difficulty)
        val pool = List(poolSize) { generator.candidate(topics.random(rng), difficulty) }
            .filterNot { generator.isRecent(it.factKey, strict = true) }
            .ifEmpty { listOf(generator.next(topics, difficulty)) }
        val picked = selector.pick(pool, clock())
        generator.remember(picked.factKey)
        return picked
    }

    /** A missed fact weighs more at once, not only in the next session. */
    override fun record(question: Question, correct: Boolean, responseMs: Long) {
        selector.record(question.factKey, correct, responseMs, clock())
    }

    private val rng = Random(clock())
}
