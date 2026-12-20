package com.ashitakalax.mathsprint.domain.usecase

import com.ashitakalax.mathsprint.domain.gamification.AchievementRules
import com.ashitakalax.mathsprint.domain.gamification.Badge
import com.ashitakalax.mathsprint.domain.gamification.DiamondRules
import com.ashitakalax.mathsprint.domain.gamification.Streak
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.puzzle.PuzzleType
import com.ashitakalax.mathsprint.domain.repository.AchievementRepository
import com.ashitakalax.mathsprint.domain.repository.FactResult
import com.ashitakalax.mathsprint.domain.repository.LevelProgress
import com.ashitakalax.mathsprint.domain.repository.LevelRepository
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.ProgressRepository
import com.ashitakalax.mathsprint.domain.repository.SessionRecord
import com.ashitakalax.mathsprint.domain.session.SessionSummary
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** The time and today's date, replaceable in tests. */
interface Clock {
    fun now(): Long
    fun today(): LocalDate
}

class SystemClock @Inject constructor() : Clock {
    override fun now(): Long = System.currentTimeMillis()
    override fun today(): LocalDate = LocalDate.now()
}

/** What a finished activity earned, for the results screen. */
data class RecordResult(val diamonds: Int, val streak: Streak?, val newBadges: List<Badge>, val firstClear: Boolean = false)

/** The Play map's level track for a topic list, such as `TOPIC_ADDITION`. */
fun topicTrack(topicName: String): String = "TOPIC_$topicName"

/** The topic a game is saved under: its one topic, or `MIXED`. */
private fun sessionTopic(topics: List<Topic>): String = topics.singleOrNull()?.name ?: "MIXED"

class CheckAchievementsUseCase @Inject constructor(
    private val progress: ProgressRepository,
    private val profiles: ProfileRepository,
    private val achievements: AchievementRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(profileId: Long): List<Badge> {
        val profile = profiles.get(profileId) ?: return emptyList()
        val stats = progress.stats(profileId).copy(longestStreak = profile.streak.longest)
        return achievements.unlock(profileId, AchievementRules.earned(stats), clock.now())
    }
}

/**
 * Saves a finished game: the session, each fact's result for mastery, the diamonds, the daily
 * streak, the Play level, and any badges it unlocked.
 */
class RecordSessionUseCase @Inject constructor(
    private val profiles: ProfileRepository,
    private val progress: ProgressRepository,
    private val levels: LevelRepository,
    private val checkAchievements: CheckAchievementsUseCase,
    private val clock: Clock,
) {
    /** Whether a Play level can still pay its three-star bonus: only the first run to earn three stars does. */
    suspend fun threeStarBonusAvailable(profileId: Long, topics: List<Topic>, level: Int): Boolean =
        (levels.get(profileId, topicTrack(sessionTopic(topics)), level)?.stars ?: 0) < 3

    suspend operator fun invoke(profileId: Long, summary: SessionSummary): RecordResult {
        val config = summary.config
        val now = clock.now()
        if (summary.total == 0) return RecordResult(0, null, emptyList())
        val topic = sessionTopic(config.topics)
        progress.saveSession(
            SessionRecord(
                profileId = profileId,
                mode = config.mode,
                topic = topic,
                difficulty = config.difficulty,
                totalQuestions = summary.total,
                correctCount = summary.correct,
                wrongCount = summary.wrong,
                durationMs = summary.durationMs,
                diamondsEarned = summary.diamondsTotal,
                timestamp = now,
            ),
        )
        progress.recordFacts(
            profileId,
            summary.review.map { FactResult(it.question.factKey, it.isCorrect, it.responseMs, now) },
        )
        if (summary.diamondsTotal > 0) profiles.addDiamonds(profileId, summary.diamondsTotal)
        var firstClear = false
        val level = config.level
        if (config.mode == GameMode.PLAY && level != null && summary.passed) {
            val track = topicTrack(topic)
            firstClear = levels.get(profileId, track, level)?.completed != true
            levels.record(LevelProgress(profileId, track, level, true, summary.durationMs, null, summary.stars))
        }
        val streak = profiles.recordActivity(profileId, clock.today())
        return RecordResult(summary.diamondsTotal, streak, checkAchievements(profileId), firstClear)
    }
}

/** Saves a solved puzzle level: best time and moves, stars, diamonds for a first clear and for three stars. */
class RecordPuzzleUseCase @Inject constructor(
    private val profiles: ProfileRepository,
    private val progress: ProgressRepository,
    private val levels: LevelRepository,
    private val checkAchievements: CheckAchievementsUseCase,
    private val clock: Clock,
) {
    suspend operator fun invoke(
        profileId: Long,
        type: PuzzleType,
        level: Int,
        stars: Int,
        timeMs: Long,
        moves: Int?,
        correct: Int = 1,
        total: Int = 1,
    ): RecordResult {
        val before = levels.get(profileId, type.name, level)
        var diamonds = 0
        if (before?.completed != true) diamonds += DiamondRules.PUZZLE_SOLVED
        if (stars == 3 && (before?.stars ?: 0) < 3) diamonds += DiamondRules.PUZZLE_THREE_STARS
        levels.record(LevelProgress(profileId, type.name, level, true, timeMs, moves, stars))
        progress.saveSession(
            SessionRecord(
                profileId = profileId,
                mode = GameMode.PUZZLE,
                topic = type.name,
                difficulty = Difficulty.spread(level, PuzzleType.LEVELS),
                totalQuestions = total,
                correctCount = correct,
                wrongCount = total - correct,
                durationMs = timeMs,
                diamondsEarned = diamonds,
                timestamp = clock.now(),
            ),
        )
        if (diamonds > 0) profiles.addDiamonds(profileId, diamonds)
        val streak = profiles.recordActivity(profileId, clock.today())
        return RecordResult(diamonds, streak, checkAchievements(profileId), before?.completed != true)
    }
}

/** Saves a local duel for the profile that played at the bottom of the screen: its right and wrong answers. */
class RecordDuelUseCase @Inject constructor(
    private val profiles: ProfileRepository,
    private val progress: ProgressRepository,
    private val checkAchievements: CheckAchievementsUseCase,
    private val clock: Clock,
) {
    suspend operator fun invoke(profileId: Long, correct: Int, wrong: Int, durationMs: Long, won: Boolean): RecordResult {
        val diamonds = if (won) DiamondRules.DUEL_WIN else 0
        progress.saveSession(
            SessionRecord(
                profileId = profileId,
                mode = GameMode.DUEL,
                topic = "MIXED",
                difficulty = Difficulty.ELEMENTARY,
                totalQuestions = correct + wrong,
                correctCount = correct,
                wrongCount = wrong,
                durationMs = durationMs,
                diamondsEarned = diamonds,
                timestamp = clock.now(),
                won = won,
            ),
        )
        if (diamonds > 0) profiles.addDiamonds(profileId, diamonds)
        val streak = profiles.recordActivity(profileId, clock.today())
        return RecordResult(diamonds, streak, checkAchievements(profileId))
    }
}

/** Whether today's daily challenge bonus is still to be won. */
class DailyChallengeUseCase @Inject constructor(
    private val progress: ProgressRepository,
    private val clock: Clock,
) {
    suspend fun bonusAvailable(profileId: Long): Boolean {
        val today = clock.today()
        val zone = ZoneId.systemDefault()
        val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return !progress.hasSession(profileId, GameMode.DAILY, from, until)
    }

    /** The seed for today's questions: everyone on the device gets the same set today. */
    fun seed(): Long = clock.today().toEpochDay()
}
