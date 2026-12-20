package com.ashitakalax.mathsprint.domain.session

import com.ashitakalax.mathsprint.domain.gamification.DiamondRules
import com.ashitakalax.mathsprint.domain.generator.AnswerChecker
import com.ashitakalax.mathsprint.domain.generator.Verdict
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.TimerMode
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.practice.QuestionSource
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText

/** Everything that defines one game. */
data class SessionConfig(
    val mode: GameMode,
    val topics: List<Topic>,
    val difficulty: Difficulty,
    /** Null for endless practice. */
    val questionCount: Int?,
    val timerMode: TimerMode = TimerMode.RELAXED,
    /** For tests: the whole exam's time limit. */
    val totalTimeLimitMs: Long? = null,
    /** For Play: the level number, 1 and up. */
    val level: Int? = null,
    val acceptEquivalentFractions: Boolean = false,
    val freeHints: Int = 3,
    /** For the daily challenge: whether today's bonus is still to be won. */
    val dailyBonusAvailable: Boolean = false,
    /** For Play: whether the level has yet to earn three stars, which pays a bonus once. */
    val threeStarBonusAvailable: Boolean = false,
) {
    val hintsAllowed: Boolean get() = mode != GameMode.TEST
    val immediateFeedback: Boolean get() = mode != GameMode.TEST

    /** Play, Practice and the daily challenge let a learner fix an unsimplified fraction. */
    val retryUnsimplified: Boolean get() = mode == GameMode.PLAY || mode == GameMode.PRACTICE || mode == GameMode.DAILY

    val streakBonuses: Boolean get() = mode != GameMode.TEST
}

data class AnsweredQuestion(
    val question: Question,
    /** Null when time ran out before the learner started to answer. */
    val given: Answer?,
    val verdict: Verdict,
    val responseMs: Long,
    val hintUsed: Boolean,
    val timedOut: Boolean = false,
) {
    val isCorrect: Boolean get() = verdict == Verdict.CORRECT
}

data class SubmitOutcome(
    val verdict: Verdict,
    /** True when the learner should fix the answer (simplify it) and submit again. */
    val retry: Boolean,
    val diamondsAwarded: Int,
    val streakBonus: Int,
    val streak: Int,
    /** True when this answer was the session's last. */
    val finished: Boolean,
)

data class TopicScore(val topic: Topic, val correct: Int, val total: Int) {
    val percent: Int get() = if (total == 0) 0 else correct * 100 / total
}

data class SessionSummary(
    val config: SessionConfig,
    val total: Int,
    val correct: Int,
    val wrong: Int,
    val durationMs: Long,
    val diamondsFromAnswers: Int,
    val bonusDiamonds: Int,
    val stars: Int,
    val bestStreak: Int,
    val hintsUsed: Int,
    val review: List<AnsweredQuestion>,
    val topicScores: List<TopicScore>,
    val recommendation: UiText?,
) {
    val percent: Int get() = if (total == 0) 0 else correct * 100 / total
    val diamondsTotal: Int get() = diamondsFromAnswers + bonusDiamonds
    val passed: Boolean get() = stars > 0
}

/**
 * The rules of one game, without timers or screens: it hands out questions, marks answers, keeps
 * the score, streak and diamonds, and sums up at the end.
 *
 * A new engine starts from zero, and a game screen makes a new one for every game (and every
 * rematch), so one game's score can never show up on the next game's results.
 */
class GameSessionEngine(
    val config: SessionConfig,
    private val source: QuestionSource,
) {
    var current: Question = source.next()
        private set

    private val answered = mutableListOf<AnsweredQuestion>()
    val history: List<AnsweredQuestion> get() = answered

    var correct = 0
        private set
    var wrong = 0
        private set
    var streak = 0
        private set
    var bestStreak = 0
        private set
    var diamonds = 0
        private set
    var hintsUsed = 0
        private set
    private var hintOnCurrent = false

    /** True after an answer, until [advance] moves on. */
    var awaitingAdvance = false
        private set

    private var endedEarly = false

    val questionNumber: Int get() = answered.size + if (awaitingAdvance) 0 else 1

    val isFinished: Boolean
        get() = endedEarly || (config.questionCount != null && answered.size >= config.questionCount)

    val freeHintsLeft: Int get() = (config.freeHints - hintsUsed).coerceAtLeast(0)

    fun submit(given: Answer, responseMs: Long): SubmitOutcome {
        check(!awaitingAdvance && !isFinished) { "No question is waiting for an answer" }
        val verdict = AnswerChecker.check(current, given, config.acceptEquivalentFractions)
        if (verdict == Verdict.NOT_SIMPLIFIED && config.retryUnsimplified) {
            return SubmitOutcome(verdict, retry = true, diamondsAwarded = 0, streakBonus = 0, streak = streak, finished = false)
        }
        return record(AnsweredQuestion(current, given, verdict, responseMs, hintOnCurrent))
    }

    /** Time ran out before the learner started to answer: it counts as a miss. */
    fun timeOut(responseMs: Long): SubmitOutcome {
        check(!awaitingAdvance && !isFinished)
        return record(AnsweredQuestion(current, null, Verdict.WRONG, responseMs, hintOnCurrent, timedOut = true))
    }

    /** Takes a hint on the current question. Returns false when hints are not allowed. */
    fun useHint(): Boolean {
        if (!config.hintsAllowed || awaitingAdvance) return false
        if (!hintOnCurrent) hintsUsed++
        hintOnCurrent = true
        return true
    }

    /** Moves to the next question. Returns false when the session is over. */
    fun advance(): Boolean {
        if (isFinished) return false
        if (awaitingAdvance) {
            current = source.next()
            awaitingAdvance = false
            hintOnCurrent = false
        }
        return true
    }

    /** Ends the session now: the test's time ran out, or the learner finished practising. */
    fun finish() {
        endedEarly = true
    }

    private fun record(entry: AnsweredQuestion): SubmitOutcome {
        answered += entry
        source.record(entry.question, entry.isCorrect, entry.responseMs)
        var awarded = 0
        var bonus = 0
        if (entry.isCorrect) {
            correct++
            streak++
            bestStreak = maxOf(bestStreak, streak)
            awarded = DiamondRules.PER_CORRECT
            if (config.streakBonuses) bonus = DiamondRules.streakBonus(streak)
        } else {
            wrong++
            streak = 0
        }
        diamonds += awarded + bonus
        awaitingAdvance = true
        return SubmitOutcome(entry.verdict, retry = false, awarded, bonus, streak, finished = isFinished)
    }

    fun summary(durationMs: Long): SessionSummary {
        val total = answered.size
        val accuracy = if (total == 0) 0.0 else correct.toDouble() / total
        val stars = if (config.mode == GameMode.PLAY || config.mode == GameMode.DAILY) DiamondRules.stars(accuracy) else 0
        val bonus = when {
            config.mode == GameMode.PLAY && config.threeStarBonusAvailable && stars == 3 -> DiamondRules.THREE_STAR_LEVEL
            config.mode == GameMode.DAILY && config.dailyBonusAvailable && total > 0 && isFinished -> DiamondRules.DAILY_CHALLENGE
            else -> 0
        }
        val scores = answered.groupBy { it.question.topic }.map { (topic, list) ->
            TopicScore(topic, list.count { it.isCorrect }, list.size)
        }.sortedBy { it.topic.ordinal }
        return SessionSummary(
            config = config,
            total = total,
            correct = correct,
            wrong = wrong,
            durationMs = durationMs,
            diamondsFromAnswers = diamonds,
            bonusDiamonds = bonus,
            stars = stars,
            bestStreak = bestStreak,
            hintsUsed = hintsUsed,
            review = answered.toList(),
            topicScores = scores,
            recommendation = Recommendations.from(answered, scores),
        )
    }
}

/** What to practise next, from the session's mistakes. */
object Recommendations {
    fun from(review: List<AnsweredQuestion>, scores: List<TopicScore>): UiText? {
        if (review.isEmpty()) return null
        val misses = review.filterNot { it.isCorrect }
        if (misses.isEmpty()) return UiText.of(TextKey.REC_PERFECT)
        val factors = misses.flatMap { tableFactors(it.question.factKey) }
        if (factors.isNotEmpty()) {
            val top = factors.groupingBy { it }.eachCount().entries
                .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
                .take(2).map { it.key }.sorted()
            return if (top.size == 2) UiText.of(TextKey.REC_TABLES_TWO, top[0], top[1]) else UiText.of(TextKey.REC_TABLE_ONE, top[0])
        }
        val weakest = scores.filter { it.total > 0 }.minByOrNull { it.correct.toDouble() / it.total } ?: return null
        return UiText.of(TextKey.REC_TOPIC, TopicText.name(weakest.topic))
    }

    /** The times tables a missed fact belongs to: `MUL_7_8` → 7 and 8, `DIV_56_8` → 8. */
    fun tableFactors(factKey: String): List<Int> {
        val parts = factKey.split('_')
        val numbers = parts.drop(1).mapNotNull { it.toIntOrNull() }
        return when (parts.firstOrNull()) {
            "MUL" -> numbers.filter { it in 2..12 && it != 10 }.distinct()
            "DIV" -> numbers.drop(1).filter { it in 2..12 && it != 10 }
            else -> emptyList()
        }
    }
}

object TopicText {
    fun name(topic: Topic): TextKey = when (topic) {
        Topic.COUNTING -> TextKey.TOPIC_COUNTING
        Topic.ADDITION -> TextKey.TOPIC_ADDITION
        Topic.SUBTRACTION -> TextKey.TOPIC_SUBTRACTION
        Topic.MULTIPLICATION -> TextKey.TOPIC_MULTIPLICATION
        Topic.DIVISION -> TextKey.TOPIC_DIVISION
        Topic.EXPONENTS -> TextKey.TOPIC_EXPONENTS
        Topic.FRACTIONS -> TextKey.TOPIC_FRACTIONS
    }
}
