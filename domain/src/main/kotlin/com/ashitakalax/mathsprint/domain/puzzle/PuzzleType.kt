package com.ashitakalax.mathsprint.domain.puzzle

import com.ashitakalax.mathsprint.domain.text.TextKey
import kotlin.random.Random

/**
 * The mini-games. Each has [LEVELS] levels that grow in size or difficulty; a level is built from
 * a fixed seed, so level 7 is the same puzzle every time it is played.
 */
enum class PuzzleType(val emoji: String, val title: TextKey, val description: TextKey) {
    SLIDING("🔢", TextKey.PUZZLE_SLIDING, TextKey.PUZZLE_SLIDING_DESC),
    SUDOKU("🔲", TextKey.PUZZLE_SUDOKU, TextKey.PUZZLE_SUDOKU_DESC),
    MISSING_OPERATOR("➕", TextKey.PUZZLE_MISSING_OPERATOR, TextKey.PUZZLE_MISSING_OPERATOR_DESC),
    TRUE_FALSE("✅", TextKey.PUZZLE_TRUE_FALSE, TextKey.PUZZLE_TRUE_FALSE_DESC),
    MEMORY_MATCH("🃏", TextKey.PUZZLE_MEMORY_MATCH, TextKey.PUZZLE_MEMORY_MATCH_DESC),
    SEQUENCE("🔍", TextKey.PUZZLE_SEQUENCE, TextKey.PUZZLE_SEQUENCE_DESC),
    BALANCE("⚖️", TextKey.PUZZLE_BALANCE, TextKey.PUZZLE_BALANCE_DESC),
    TARGET_NUMBER("🎯", TextKey.PUZZLE_TARGET_NUMBER, TextKey.PUZZLE_TARGET_NUMBER_DESC),
    BUBBLE_POP("🔵", TextKey.PUZZLE_BUBBLE_POP, TextKey.PUZZLE_BUBBLE_POP_DESC),
    PYRAMID("🔺", TextKey.PUZZLE_PYRAMID, TextKey.PUZZLE_PYRAMID_DESC),
    EQUATION_GRID("🔣", TextKey.PUZZLE_EQUATION_GRID, TextKey.PUZZLE_EQUATION_GRID_DESC);

    /** The random source that builds [level]: the same level is always the same puzzle. */
    fun randomFor(level: Int): Random = Random(ordinal * 100_003L + level * 7_919L)

    companion object {
        const val LEVELS = 30

        /** Levels open one after another; the first three are always open. */
        fun isUnlocked(level: Int, highestCompleted: Int): Boolean = level <= maxOf(3, highestCompleted + 1)
    }
}

/** Stars for games played in rounds: three for 90 %, two for 70 %, one for any finish. */
fun roundStars(correct: Int, total: Int): Int {
    if (total == 0) return 0
    val accuracy = correct.toDouble() / total
    return when {
        accuracy >= 0.9 -> 3
        accuracy >= 0.7 -> 2
        else -> 1
    }
}

/** Stars for board puzzles: by mistakes, hints or moves against a par. */
fun parStars(used: Int, par: Int): Int = when {
    used <= par -> 3
    used <= par * 2 -> 2
    else -> 1
}
