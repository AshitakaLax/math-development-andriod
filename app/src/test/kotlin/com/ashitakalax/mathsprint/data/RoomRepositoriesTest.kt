package com.ashitakalax.mathsprint.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ashitakalax.mathsprint.data.db.MathSprintDatabase
import com.ashitakalax.mathsprint.data.repository.CosmeticIds
import com.ashitakalax.mathsprint.data.repository.RoomAchievementRepository
import com.ashitakalax.mathsprint.data.repository.RoomCosmeticRepository
import com.ashitakalax.mathsprint.data.repository.RoomLevelRepository
import com.ashitakalax.mathsprint.data.repository.RoomProfileRepository
import com.ashitakalax.mathsprint.data.repository.RoomProgressRepository
import com.ashitakalax.mathsprint.domain.gamification.AppTheme
import com.ashitakalax.mathsprint.domain.gamification.Avatar
import com.ashitakalax.mathsprint.domain.gamification.Badge
import com.ashitakalax.mathsprint.domain.gamification.DiamondRules
import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.practice.RandomQuestionSource
import com.ashitakalax.mathsprint.domain.repository.FactResult
import com.ashitakalax.mathsprint.domain.repository.LevelProgress
import com.ashitakalax.mathsprint.domain.repository.SessionRecord
import com.ashitakalax.mathsprint.domain.session.GameSessionEngine
import com.ashitakalax.mathsprint.domain.session.SessionConfig
import com.ashitakalax.mathsprint.domain.session.SessionSummary
import com.ashitakalax.mathsprint.domain.usecase.CheckAchievementsUseCase
import com.ashitakalax.mathsprint.domain.usecase.Clock
import com.ashitakalax.mathsprint.domain.usecase.RecordSessionUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class RoomRepositoriesTest {
    private lateinit var db: MathSprintDatabase
    private val clock = object : Clock {
        override fun now() = 1_000_000L
        override fun today(): LocalDate = LocalDate.of(2026, 5, 1)
    }
    private lateinit var profiles: RoomProfileRepository
    private lateinit var progress: RoomProgressRepository
    private lateinit var levels: RoomLevelRepository
    private lateinit var achievements: RoomAchievementRepository
    private lateinit var cosmetics: RoomCosmeticRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MathSprintDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        profiles = RoomProfileRepository(db, clock)
        progress = RoomProgressRepository(db)
        levels = RoomLevelRepository(db)
        achievements = RoomAchievementRepository(db)
        cosmetics = RoomCosmeticRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `profiles earn and spend diamonds but never go below zero`() = runTest {
        val id = profiles.create("  Mia ", Avatar.PANDA, 2)
        val mia = profiles.get(id)!!
        assertEquals("Mia", mia.name)
        assertEquals(Avatar.PANDA, mia.avatar)
        profiles.addDiamonds(id, 30)
        assertTrue(profiles.spendDiamonds(id, 20))
        assertFalse(profiles.spendDiamonds(id, 20))
        assertEquals(10, profiles.get(id)!!.diamonds)
        assertTrue(profiles.buyHints(id, 2, 10))
        assertTrue(profiles.useHint(id))
        assertTrue(profiles.useHint(id))
        assertFalse(profiles.useHint(id))
    }

    @Test
    fun `the streak counts days in a row`() = runTest {
        val id = profiles.create("Leo", Avatar.CAT, 1)
        val day = LocalDate.of(2026, 5, 1)
        profiles.recordActivity(id, day)
        profiles.recordActivity(id, day.plusDays(1))
        val streak = profiles.recordActivity(id, day.plusDays(1))
        assertEquals(2, streak.current)
        assertEquals(2, profiles.get(id)!!.streak.longest)
    }

    @Test
    fun `facts accumulate their attempts`() = runTest {
        val id = profiles.create("Ada", Avatar.FROG, 3)
        progress.recordFacts(id, listOf(FactResult("MUL_7_8", false, 6_000, 1), FactResult("MUL_7_8", true, 2_000, 2)))
        progress.recordFacts(id, listOf(FactResult("MUL_7_8", true, 4_000, 3), FactResult("ADD_3_4", true, 1_000, 3)))
        val stat = progress.factStats(id, "MUL").single()
        assertEquals(3, stat.attempts)
        assertEquals(2, stat.correct)
        assertEquals(4_000, stat.avgResponseMs)
        assertEquals(3, stat.lastPracticedAt)
    }

    @Test
    fun `levels keep their best result`() = runTest {
        val id = profiles.create("Sam", Avatar.DOG, 4)
        levels.record(LevelProgress(id, "SLIDING", 12, true, 50_000, 120, 2))
        levels.record(LevelProgress(id, "SLIDING", 12, true, 70_000, 90, 1))
        val best = levels.get(id, "SLIDING", 12)!!
        assertEquals(50_000L, best.bestTimeMs)
        assertEquals(90, best.bestMoves)
        assertEquals(2, best.stars)
        assertNull(levels.get(id, "SLIDING", 13))
    }

    @Test
    fun `a Play level pays its three-star bonus once`() = runTest {
        val id = profiles.create("Ann", Avatar.PANDA, 3)
        val record = RecordSessionUseCase(profiles, progress, levels, CheckAchievementsUseCase(progress, profiles, achievements, clock), clock)
        val topics = listOf(Topic.ADDITION)
        suspend fun perfectRun(): SessionSummary {
            val config = SessionConfig(
                GameMode.PLAY,
                topics,
                Difficulty.BEGINNER,
                questionCount = 5,
                level = 1,
                threeStarBonusAvailable = record.threeStarBonusAvailable(id, topics, 1),
            )
            val engine = GameSessionEngine(config, RandomQuestionSource(MathProblemGenerator(Random(1)), topics, Difficulty.BEGINNER))
            while (!engine.isFinished) {
                engine.submit(engine.current.answer, 1_000)
                engine.advance()
            }
            return engine.summary(10_000).also { assertEquals(it.diamondsTotal, record(id, it).diamonds) }
        }
        assertEquals(DiamondRules.THREE_STAR_LEVEL, perfectRun().bonusDiamonds)
        assertFalse(record.threeStarBonusAvailable(id, topics, 1))
        assertEquals(0, perfectRun().bonusDiamonds)
        assertTrue(record.threeStarBonusAvailable(id, topics, 2))
        assertTrue(record.threeStarBonusAvailable(id, listOf(Topic.SUBTRACTION), 1))
    }

    @Test
    fun `badges unlock once`() = runTest {
        val id = profiles.create("Zoe", Avatar.BEAR, 5)
        assertEquals(listOf(Badge.FIRST_STEPS), achievements.unlock(id, setOf(Badge.FIRST_STEPS), 1))
        assertEquals(listOf(Badge.STREAK_3), achievements.unlock(id, setOf(Badge.FIRST_STEPS, Badge.STREAK_3), 2))
        assertEquals(2, achievements.unlocked(id).first().size)
    }

    @Test
    fun `stats behind the badges`() = runTest {
        val id = profiles.create("Kai", Avatar.PIG, 6)
        fun session(mode: GameMode, topic: String, total: Int, correct: Int, d: Difficulty = Difficulty.INTERMEDIATE, won: Boolean? = null) =
            SessionRecord(0, id, mode, topic, d, total, correct, total - correct, 1, 3, clock.now(), won)
        progress.saveSession(session(GameMode.QUIZ, "MULTIPLICATION", 20, 20))
        progress.saveSession(session(GameMode.TEST, "MIXED", 20, 18))
        progress.saveSession(session(GameMode.DUEL, "MIXED", 15, 10, won = true))
        progress.saveSession(session(GameMode.PUZZLE, "SUDOKU", 1, 1))
        levels.record(LevelProgress(id, "SUDOKU", 1, true, 1, null, 3))
        levels.record(LevelProgress(id, "SLIDING", 11, true, 1, 1, 3))
        levels.record(LevelProgress(id, "TOPIC_ADDITION", 1, true, 1, null, 3))
        progress.recordFacts(id, listOf(FactResult("FRA_ADD_1_2", true, 1, 1)))
        val stats = progress.stats(id)
        assertEquals(48, stats.problemsSolved)
        assertEquals(1, stats.fractionsCorrect)
        assertEquals(1, stats.perfectQuizzes)
        assertEquals(1, stats.perfectTimesTableRuns)
        assertEquals(1, stats.testsAced)
        assertEquals(3, stats.playStars)
        assertEquals(1, stats.sudokusSolved)
        assertEquals(1, stats.bigSlidingSolved)
        assertEquals(2, stats.puzzleTypesSolved)
        assertEquals(1, stats.duelWins)
        assertEquals(12, stats.diamondsEarned)
        assertTrue(progress.hasSession(id, GameMode.QUIZ, 0, Long.MAX_VALUE))
        assertFalse(progress.hasSession(id, GameMode.DAILY, 0, Long.MAX_VALUE))
    }

    @Test
    fun `cosmetics cost diamonds once`() = runTest {
        val id = profiles.create("Ivy", Avatar.CHICK, 2)
        val item = CosmeticIds.theme(AppTheme.SPACE)
        assertFalse(cosmetics.buy(id, item, AppTheme.SPACE.price))
        profiles.addDiamonds(id, 200)
        assertTrue(cosmetics.buy(id, item, AppTheme.SPACE.price))
        assertTrue(cosmetics.buy(id, item, AppTheme.SPACE.price))
        assertEquals(50, profiles.get(id)!!.diamonds)
        assertTrue(CosmeticIds.ownsTheme(cosmetics.owned(id).first(), AppTheme.SPACE))
    }

    @Test
    fun `deleting a profile removes everything it earned`() = runTest {
        val id = profiles.create("Tom", Avatar.MOUSE, 1)
        progress.recordFacts(id, listOf(FactResult("ADD_1_1", true, 1, 1)))
        profiles.delete(id)
        assertTrue(progress.factStats(id, "").isEmpty())
        assertNull(profiles.get(id))
    }
}
