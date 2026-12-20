package com.ashitakalax.mathsprint.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/** Everything a profile earns and learns, on this device only. */
@Database(
    entities = [
        UserProfile::class,
        GameSession::class,
        FactMastery::class,
        PuzzleProgress::class,
        AchievementUnlock::class,
        CosmeticUnlock::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class MathSprintDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao
    abstract fun sessions(): SessionDao
    abstract fun facts(): FactDao
    abstract fun levels(): LevelDao
    abstract fun achievements(): AchievementDao
    abstract fun cosmetics(): CosmeticDao

    companion object {
        const val NAME = "mathsprint.db"
    }
}
