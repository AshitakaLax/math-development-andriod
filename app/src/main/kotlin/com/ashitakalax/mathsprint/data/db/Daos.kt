package com.ashitakalax.mathsprint.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM user_profile ORDER BY createdAt")
    fun observeAll(): Flow<List<UserProfile>>

    @Query("SELECT * FROM user_profile WHERE id = :id")
    fun observe(id: Long): Flow<UserProfile?>

    @Query("SELECT * FROM user_profile WHERE id = :id")
    suspend fun get(id: Long): UserProfile?

    @Insert
    suspend fun insert(profile: UserProfile): Long

    @Update
    suspend fun update(profile: UserProfile)

    @Query("DELETE FROM user_profile WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE user_profile SET diamonds = diamonds + :amount WHERE id = :id")
    suspend fun addDiamonds(id: Long, amount: Int)

    /** Returns the number of rows changed: 0 when the profile has too few diamonds. */
    @Query("UPDATE user_profile SET diamonds = diamonds - :amount WHERE id = :id AND diamonds >= :amount")
    suspend fun spendDiamonds(id: Long, amount: Int): Int

    @Query("UPDATE user_profile SET extraHints = extraHints + :count WHERE id = :id")
    suspend fun addHints(id: Long, count: Int)

    @Query("UPDATE user_profile SET extraHints = extraHints - 1 WHERE id = :id AND extraHints > 0")
    suspend fun useHint(id: Long): Int

    @Query("UPDATE user_profile SET theme = :theme WHERE id = :id")
    suspend fun setTheme(id: Long, theme: String)

    @Query("UPDATE user_profile SET currentStreak = :current, longestStreak = :longest, lastActiveDay = :day WHERE id = :id")
    suspend fun setStreak(id: Long, current: Int, longest: Int, day: Long)
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: GameSession): Long

    @Query("SELECT * FROM game_session WHERE profileId = :profileId ORDER BY timestamp DESC")
    fun observe(profileId: Long): Flow<List<GameSession>>

    @Query("SELECT * FROM game_session WHERE profileId = :profileId AND mode = :mode ORDER BY timestamp DESC")
    fun observe(profileId: Long, mode: String): Flow<List<GameSession>>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM game_session WHERE profileId = :profileId AND mode = :mode " +
            "AND timestamp >= :from AND timestamp < :until)",
    )
    suspend fun exists(profileId: Long, mode: String, from: Long, until: Long): Boolean

    @Query(
        """
        SELECT
          (SELECT COALESCE(SUM(correctCount), 0) FROM game_session
             WHERE profileId = :p AND mode != 'PUZZLE') AS problemsSolved,
          (SELECT COALESCE(SUM(correct), 0) FROM fact_mastery
             WHERE profileId = :p AND factKey LIKE 'FRA%') AS fractionsCorrect,
          (SELECT COUNT(*) FROM game_session
             WHERE profileId = :p AND mode = 'QUIZ' AND totalQuestions >= 10
               AND correctCount = totalQuestions) AS perfectQuizzes,
          (SELECT COUNT(*) FROM game_session
             WHERE profileId = :p AND mode IN ('QUIZ', 'TEST') AND topic = 'MULTIPLICATION'
               AND difficulty IN ('INTERMEDIATE', 'ADVANCED') AND totalQuestions >= 20
               AND correctCount = totalQuestions) AS perfectTimesTableRuns,
          (SELECT COUNT(*) FROM game_session
             WHERE profileId = :p AND mode = 'TEST' AND totalQuestions >= 20
               AND correctCount * 10 >= totalQuestions * 9) AS testsAced,
          (SELECT COALESCE(SUM(stars), 0) FROM puzzle_progress
             WHERE profileId = :p AND track LIKE 'TOPIC%') AS playStars,
          (SELECT COUNT(*) FROM puzzle_progress
             WHERE profileId = :p AND track = 'SUDOKU' AND completed = 1) AS sudokusSolved,
          (SELECT COUNT(*) FROM puzzle_progress
             WHERE profileId = :p AND track = 'SLIDING' AND completed = 1 AND level > 10) AS bigSlidingSolved,
          (SELECT COUNT(DISTINCT track) FROM puzzle_progress
             WHERE profileId = :p AND completed = 1 AND track NOT LIKE 'TOPIC%') AS puzzleTypesSolved,
          (SELECT COUNT(*) FROM game_session
             WHERE profileId = :p AND mode = 'DUEL' AND won = 1) AS duelWins,
          (SELECT COUNT(DISTINCT timestamp / 86400000) FROM game_session
             WHERE profileId = :p AND mode = 'DAILY') AS dailyChallenges,
          (SELECT COALESCE(SUM(diamondsEarned), 0) FROM game_session
             WHERE profileId = :p) AS diamondsEarned
        """,
    )
    suspend fun stats(p: Long): StatsRow
}

@Dao
interface FactDao {
    @Query("SELECT * FROM fact_mastery WHERE profileId = :profileId AND factKey LIKE :prefix || '%'")
    suspend fun withPrefix(profileId: Long, prefix: String): List<FactMastery>

    @Query("SELECT * FROM fact_mastery WHERE profileId = :profileId AND factKey LIKE :prefix || '%'")
    fun observeWithPrefix(profileId: Long, prefix: String): Flow<List<FactMastery>>

    @Query("SELECT * FROM fact_mastery WHERE profileId = :profileId AND factKey IN (:keys)")
    suspend fun get(profileId: Long, keys: List<String>): List<FactMastery>

    @Upsert
    suspend fun upsert(facts: List<FactMastery>)
}

@Dao
interface LevelDao {
    @Query("SELECT * FROM puzzle_progress WHERE profileId = :profileId AND track = :track ORDER BY level")
    fun observe(profileId: Long, track: String): Flow<List<PuzzleProgress>>

    @Query("SELECT * FROM puzzle_progress WHERE profileId = :profileId")
    fun observeAll(profileId: Long): Flow<List<PuzzleProgress>>

    @Query("SELECT * FROM puzzle_progress WHERE profileId = :profileId AND track = :track AND level = :level")
    suspend fun get(profileId: Long, track: String, level: Int): PuzzleProgress?

    @Upsert
    suspend fun upsert(progress: PuzzleProgress)
}

@Dao
interface AchievementDao {
    @Query("SELECT * FROM achievement_unlock WHERE profileId = :profileId ORDER BY unlockedAt")
    fun observe(profileId: Long): Flow<List<AchievementUnlock>>

    /** Returns the row id of each insert, or -1 for a badge that was already unlocked. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(unlocks: List<AchievementUnlock>): List<Long>
}

@Dao
interface CosmeticDao {
    @Query("SELECT itemId FROM cosmetic_unlock WHERE profileId = :profileId")
    fun observe(profileId: Long): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM cosmetic_unlock WHERE profileId = :profileId AND itemId = :itemId)")
    suspend fun owns(profileId: Long, itemId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(unlock: CosmeticUnlock)
}
