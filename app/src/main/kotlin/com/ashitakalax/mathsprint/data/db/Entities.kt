package com.ashitakalax.mathsprint.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A learner: a first name or nickname and an animal. Nothing else about them is stored. */
@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val avatarId: Int,
    val gradeLevel: Int,
    val diamonds: Int = 0,
    val extraHints: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    /** The last day with a finished activity, as days since 1970-01-01. */
    val lastActiveDay: Long? = null,
    val theme: String = "SUNNY",
    val createdAt: Long,
)

/** One finished game, test, duel or puzzle. Enums are stored by name. */
@Entity(
    tableName = "game_session",
    foreignKeys = [ForeignKey(UserProfile::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId", "mode", "timestamp")],
)
data class GameSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val mode: String,
    val topic: String,
    val difficulty: String,
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val durationMs: Long,
    val diamondsEarned: Int,
    val timestamp: Long,
    val won: Boolean? = null,
)

/** How well a learner knows one fact, such as `MUL_7_8`: the source of adaptive practice. */
@Entity(
    tableName = "fact_mastery",
    primaryKeys = ["profileId", "factKey"],
    foreignKeys = [ForeignKey(UserProfile::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class FactMastery(
    val profileId: Long,
    val factKey: String,
    val attempts: Int,
    val correct: Int,
    val avgResponseMs: Long,
    val lastPracticedAt: Long,
)

/** The best result on one level of a puzzle or of a topic's Play map (track `TOPIC_ADDITION`). */
@Entity(
    tableName = "puzzle_progress",
    primaryKeys = ["profileId", "track", "level"],
    foreignKeys = [ForeignKey(UserProfile::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class PuzzleProgress(
    val profileId: Long,
    val track: String,
    val level: Int,
    val completed: Boolean,
    val bestTimeMs: Long?,
    val bestMoves: Int?,
    val stars: Int,
)

@Entity(
    tableName = "achievement_unlock",
    primaryKeys = ["profileId", "badge"],
    foreignKeys = [ForeignKey(UserProfile::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class AchievementUnlock(val profileId: Long, val badge: String, val unlockedAt: Long)

/** A theme or avatar bought with diamonds: `theme:SPACE`, `avatar:DRAGON`. */
@Entity(
    tableName = "cosmetic_unlock",
    primaryKeys = ["profileId", "itemId"],
    foreignKeys = [ForeignKey(UserProfile::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
)
data class CosmeticUnlock(val profileId: Long, val itemId: String, val unlockedAt: Long)

/** The numbers behind the badges, read in one query. */
data class StatsRow(
    val problemsSolved: Int,
    val fractionsCorrect: Int,
    val perfectQuizzes: Int,
    val perfectTimesTableRuns: Int,
    val testsAced: Int,
    val playStars: Int,
    val sudokusSolved: Int,
    val bigSlidingSolved: Int,
    val puzzleTypesSolved: Int,
    val duelWins: Int,
    val dailyChallenges: Int,
    val diamondsEarned: Int,
)
