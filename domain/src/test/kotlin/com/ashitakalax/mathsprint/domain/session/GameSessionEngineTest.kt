package com.ashitakalax.mathsprint.domain.session

import com.ashitakalax.mathsprint.domain.gamification.AchievementRules
import com.ashitakalax.mathsprint.domain.gamification.Badge
import com.ashitakalax.mathsprint.domain.gamification.DiamondRules
import com.ashitakalax.mathsprint.domain.gamification.ProgressStats
import com.ashitakalax.mathsprint.domain.gamification.Streak
import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.generator.Verdict
import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.practice.AdaptiveQuestionSource
import com.ashitakalax.mathsprint.domain.practice.FactStat
import com.ashitakalax.mathsprint.domain.practice.RandomQuestionSource
import com.ashitakalax.mathsprint.domain.practice.WeakSpotSelector
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.debugString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class GameSessionEngineTest {

    private fun engine(
        mode: GameMode,
        count: Int? = 10,
        topic: Topic = Topic.MULTIPLICATION,
        daily: Boolean = false,
        threeStars: Boolean = false,
    ) =
        GameSessionEngine(
            SessionConfig(
                mode,
                listOf(topic),
                Difficulty.ELEMENTARY,
                count,
                dailyBonusAvailable = daily,
                threeStarBonusAvailable = threeStars,
            ),
            RandomQuestionSource(MathProblemGenerator(Random(1)), listOf(topic), Difficulty.ELEMENTARY),
        )

    private fun wrongAnswer(answer: Answer): Answer = when (answer) {
        is Answer.Whole -> Answer.Whole(answer.value + 1)
        is Answer.Frac -> Answer.Frac(answer.value + Fraction.ONE)
        else -> Answer.Option(99)
    }

    private fun GameSessionEngine.answer(right: Boolean) {
        val outcome = submit(if (right) current.answer else wrongAnswer(current.answer), 1_000)
        assertEquals(if (right) Verdict.CORRECT else Verdict.WRONG, outcome.verdict)
        advance()
    }

    @Test
    fun `a new game starts from zero`() {
        val e = engine(GameMode.QUIZ)
        assertEquals(0, e.correct)
        assertEquals(0, e.wrong)
        assertEquals(0, e.streak)
        assertEquals(0, e.diamonds)
        assertEquals(1, e.questionNumber)
    }

    @Test
    fun `streak bonuses at three, five and ten in a row`() {
        val e = engine(GameMode.QUIZ, count = 20)
        val bonuses = List(10) {
            val outcome = e.submit(e.current.answer, 500)
            e.advance()
            outcome.streakBonus
        }
        assertEquals(listOf(0, 0, 2, 0, 5, 0, 0, 0, 0, 10), bonuses)
        assertEquals(10 * DiamondRules.PER_CORRECT + 17, e.diamonds)
        e.answer(right = false)
        assertEquals(0, e.streak)
        assertEquals(10, e.bestStreak)
    }

    @Test
    fun `a test gives no hints, no bonuses and no feedback`() {
        val e = engine(GameMode.TEST)
        assertFalse(e.useHint())
        repeat(5) { assertEquals(0, e.submit(e.current.answer, 500).streakBonus); e.advance() }
        assertFalse(e.config.immediateFeedback)
    }

    @Test
    fun `the session ends after its questions, and the summary scores it`() {
        val e = engine(GameMode.PLAY, threeStars = true)
        repeat(9) { e.answer(right = true) }
        assertFalse(e.isFinished)
        e.answer(right = false)
        assertTrue(e.isFinished)
        assertFalse(e.advance())
        val summary = e.summary(60_000)
        assertEquals(10, summary.total)
        assertEquals(90, summary.percent)
        assertEquals(3, summary.stars)
        assertEquals(DiamondRules.THREE_STAR_LEVEL, summary.bonusDiamonds)
        assertEquals(10, summary.review.size)
    }

    @Test
    fun `a level pays its three-star bonus only until it has three stars`() {
        val replay = engine(GameMode.PLAY, threeStars = false)
        repeat(10) { replay.answer(right = true) }
        val summary = replay.summary(1)
        assertEquals(3, summary.stars)
        assertEquals(0, summary.bonusDiamonds)
        assertEquals(summary.diamondsFromAnswers, summary.diamondsTotal)
    }

    @Test
    fun `practice weighs a missed fact up during the same game`() {
        val topics = listOf(Topic.MULTIPLICATION)
        val selector = WeakSpotSelector(emptyList(), Random(1))
        val source = AdaptiveQuestionSource(MathProblemGenerator(Random(1)), topics, Difficulty.ELEMENTARY, selector, clock = { 0L })
        val e = GameSessionEngine(SessionConfig(GameMode.PRACTICE, topics, Difficulty.ELEMENTARY, null), source)
        val missed = e.current.factKey
        val before = selector.weight(missed, 0)
        e.answer(right = false)
        assertEquals(1, selector.stat(missed).attempts)
        assertTrue(selector.weight(missed, 0) > before)
    }

    @Test
    fun `the daily challenge bonus is paid once a day`() {
        val first = engine(GameMode.DAILY, daily = true)
        repeat(10) { first.answer(right = true) }
        assertEquals(DiamondRules.DAILY_CHALLENGE, first.summary(1).bonusDiamonds)
        val again = engine(GameMode.DAILY, daily = false)
        repeat(10) { again.answer(right = true) }
        assertEquals(0, again.summary(1).bonusDiamonds)
    }

    @Test
    fun `an unsimplified fraction is sent back in practice but marked in a test`() {
        for (mode in listOf(GameMode.PRACTICE, GameMode.TEST)) {
            val e = engine(mode, count = 200, topic = Topic.FRACTIONS)
            while (!(e.current.requireSimplest && (e.current.answer as? Answer.Frac)?.value?.isWhole == false)) {
                e.submit(e.current.answer, 1)
                e.advance()
            }
            val right = (e.current.answer as Answer.Frac).value
            val doubled = Answer.Frac(Fraction.of(right.numerator * 2, right.denominator * 2))
            val outcome = e.submit(doubled, 1)
            assertEquals(Verdict.NOT_SIMPLIFIED, outcome.verdict)
            assertEquals(mode == GameMode.PRACTICE, outcome.retry)
        }
    }

    @Test
    fun `recommends the tables that were missed most`() {
        val e = engine(GameMode.TEST, count = 30)
        val misses = mutableListOf<String>()
        while (!e.isFinished) {
            val key = e.current.factKey
            val miss = key.split('_').drop(1).any { it == "7" || it == "8" }
            if (miss) misses += key
            e.submit(if (miss) wrongAnswer(e.current.answer) else e.current.answer, 1)
            e.advance()
        }
        val rec = e.summary(1).recommendation!!
        if (misses.isNotEmpty()) {
            assertTrue(rec.key == TextKey.REC_TABLES_TWO || rec.key == TextKey.REC_TABLE_ONE)
            assertTrue(rec.debugString(), rec.debugString().contains("7") || rec.debugString().contains("8"))
        }
        assertEquals(listOf(7, 8), Recommendations.tableFactors("MUL_7_8"))
        assertEquals(listOf(8), Recommendations.tableFactors("DIV_56_8"))
        assertEquals(emptyList<Int>(), Recommendations.tableFactors("ADD_3_4"))
    }

    @Test
    fun `a perfect run is praised and an empty one says nothing`() {
        val e = engine(GameMode.QUIZ)
        assertNull(e.summary(0).recommendation)
        while (!e.isFinished) e.answer(right = true)
        assertEquals(TextKey.REC_PERFECT, e.summary(1).recommendation!!.key)
    }

    @Test
    fun `daily streaks grow on consecutive days and reset after a gap`() {
        val day = LocalDate.of(2026, 3, 1)
        var s = Streak(0, 0, null).afterActivity(day)
        assertEquals(1, s.current)
        s = s.afterActivity(day)
        assertEquals(1, s.current)
        s = s.afterActivity(day.plusDays(1)).afterActivity(day.plusDays(2))
        assertEquals(3, s.current)
        assertEquals(3, s.shownOn(day.plusDays(3)))
        assertEquals(0, s.shownOn(day.plusDays(4)))
        s = s.afterActivity(day.plusDays(5))
        assertEquals(1, s.current)
        assertEquals(3, s.longest)
    }

    @Test
    fun `stars and badges`() {
        assertEquals(3, DiamondRules.stars(0.9))
        assertEquals(2, DiamondRules.stars(0.7))
        assertEquals(1, DiamondRules.stars(0.5))
        assertEquals(0, DiamondRules.stars(0.49))
        assertEquals(emptySet<Badge>(), AchievementRules.earned(ProgressStats()))
        val badges = AchievementRules.earned(ProgressStats(problemsSolved = 120, longestStreak = 7, duelWins = 10))
        assertEquals(setOf(Badge.FIRST_STEPS, Badge.HUNDRED_CLUB, Badge.STREAK_3, Badge.STREAK_7, Badge.DUEL_CHAMPION), badges)
    }

    @Test
    fun `weak facts weigh more than strong ones`() {
        val now = 10L * 86_400_000
        val selector = WeakSpotSelector(
            listOf(
                FactStat("MUL_7_8", attempts = 10, correct = 4, avgResponseMs = 9_000, lastPracticedAt = now),
                FactStat("MUL_2_3", attempts = 10, correct = 10, avgResponseMs = 1_500, lastPracticedAt = now),
            ),
            Random(1),
        )
        assertTrue(selector.weight("MUL_7_8", now) > selector.weight("NEW_FACT", now))
        assertTrue(selector.weight("NEW_FACT", now) > selector.weight("MUL_2_3", now))
        assertEquals(5, selector.stat("MUL_2_3").masteryLevel)
        assertEquals(1, selector.stat("MUL_7_8").masteryLevel)
    }
}
