package com.ashitakalax.mathsprint.domain.repository

import com.ashitakalax.mathsprint.domain.gamification.AppTheme
import com.ashitakalax.mathsprint.domain.gamification.Avatar
import com.ashitakalax.mathsprint.domain.gamification.Badge
import com.ashitakalax.mathsprint.domain.gamification.ProgressStats
import com.ashitakalax.mathsprint.domain.gamification.Streak
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.TimerMode
import com.ashitakalax.mathsprint.domain.practice.FactStat
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** A learner on this device: a name and an animal, no email or login. */
data class Profile(
    val id: Long,
    val name: String,
    val avatar: Avatar,
    val gradeLevel: Int,
    val diamonds: Int,
    val streak: Streak,
    val activeTheme: AppTheme,
    /** Hints bought with diamonds, used once a game's free hints run out. */
    val extraHints: Int = 0,
)

/** One finished game or puzzle, kept to chart progress over time. */
data class SessionRecord(
    val id: Long = 0,
    val profileId: Long,
    val mode: GameMode,
    /** A topic name, a puzzle type, or `MIXED`. */
    val topic: String,
    val difficulty: Difficulty,
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val durationMs: Long,
    val diamondsEarned: Int,
    val timestamp: Long,
    /** For duels: whether this profile's player won. */
    val won: Boolean? = null,
)

/** Progress on one level of a Play map or a puzzle. */
data class LevelProgress(
    val profileId: Long,
    /** A puzzle type, or `TOPIC_ADDITION` and so on for the Play maps. */
    val track: String,
    val level: Int,
    val completed: Boolean,
    val bestTimeMs: Long?,
    val bestMoves: Int?,
    val stars: Int,
)

data class BadgeUnlock(val badge: Badge, val unlockedAt: Long)

data class FactResult(val factKey: String, val correct: Boolean, val responseMs: Long, val at: Long)

enum class FontScale(val factor: Float) { NORMAL(1f), LARGE(1.15f), EXTRA_LARGE(1.3f) }

/** Device settings, kept in DataStore. */
data class AppSettings(
    val timerMode: TimerMode = TimerMode.NORMAL,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val ttsEnabled: Boolean = true,
    val highContrast: Boolean = false,
    val fontScale: FontScale = FontScale.NORMAL,
    val activeProfileId: Long? = null,
    val allowNegatives: Boolean = false,
    val divisionRemainders: Boolean = true,
    val acceptEquivalentFractions: Boolean = false,
    val largeTables: Boolean = false,
)

interface ProfileRepository {
    fun profiles(): Flow<List<Profile>>
    fun profile(id: Long): Flow<Profile?>
    suspend fun get(id: Long): Profile?
    suspend fun create(name: String, avatar: Avatar, gradeLevel: Int): Long
    suspend fun update(id: Long, name: String, avatar: Avatar, gradeLevel: Int)
    suspend fun delete(id: Long)
    suspend fun addDiamonds(id: Long, amount: Int)

    /** Takes [amount] diamonds if the profile has them. Returns false, and takes none, if not. */
    suspend fun spendDiamonds(id: Long, amount: Int): Boolean

    /** Counts today towards the daily streak and returns the streak after it. */
    suspend fun recordActivity(id: Long, today: LocalDate): Streak
    suspend fun setTheme(id: Long, theme: AppTheme)

    /** Buys [count] extra hints for [price] diamonds. False when the profile cannot afford them. */
    suspend fun buyHints(id: Long, count: Int, price: Int): Boolean

    /** Uses one bought hint. False when there are none left. */
    suspend fun useHint(id: Long): Boolean
}

interface ProgressRepository {
    suspend fun saveSession(record: SessionRecord): Long
    fun sessions(profileId: Long): Flow<List<SessionRecord>>
    fun sessions(profileId: Long, mode: GameMode): Flow<List<SessionRecord>>
    suspend fun factStats(profileId: Long, prefix: String): List<FactStat>
    fun factStatsFlow(profileId: Long, prefix: String): Flow<List<FactStat>>
    suspend fun recordFacts(profileId: Long, results: List<FactResult>)
    suspend fun stats(profileId: Long): ProgressStats
    suspend fun hasSession(profileId: Long, mode: GameMode, from: Long, until: Long): Boolean
}

interface LevelRepository {
    fun progress(profileId: Long, track: String): Flow<List<LevelProgress>>
    fun allProgress(profileId: Long): Flow<List<LevelProgress>>
    suspend fun get(profileId: Long, track: String, level: Int): LevelProgress?

    /** Keeps the best of the old and new result. */
    suspend fun record(progress: LevelProgress)
}

interface AchievementRepository {
    fun unlocked(profileId: Long): Flow<List<BadgeUnlock>>

    /** Unlocks the badges not yet unlocked and returns those. */
    suspend fun unlock(profileId: Long, badges: Set<Badge>, at: Long): List<Badge>
}

interface CosmeticRepository {
    fun owned(profileId: Long): Flow<Set<String>>

    /** Pays [price] diamonds for [itemId]. False when the profile cannot afford it. */
    suspend fun buy(profileId: Long, itemId: String, price: Int): Boolean
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
