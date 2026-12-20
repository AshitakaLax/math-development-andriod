package com.ashitakalax.mathsprint.domain.model

/** The seven math topics. [factPrefix] starts every fact key of the topic, as in `MUL_7_8`. */
enum class Topic(val factPrefix: String, val emoji: String) {
    COUNTING("CNT", "🍎"),
    ADDITION("ADD", "➕"),
    SUBTRACTION("SUB", "➖"),
    MULTIPLICATION("MUL", "✖️"),
    DIVISION("DIV", "➗"),
    EXPONENTS("EXP", "²"),
    FRACTIONS("FRA", "½"),
}

/** Four tiers, from Kindergarten facts to multi-digit and decimal work. */
enum class Difficulty {
    BEGINNER,
    ELEMENTARY,
    INTERMEDIATE,
    ADVANCED;

    companion object {
        /** The tier a Play level belongs to. */
        fun forLevel(level: Int): Difficulty = entries[((level - 1) / PlayLevels.PER_TIER).coerceIn(0, entries.lastIndex)]

        /** The tier for level [level] of a track with [levels] levels, spread evenly. */
        fun spread(level: Int, levels: Int): Difficulty =
            entries[((level - 1) * entries.size / levels).coerceIn(0, entries.lastIndex)]
    }
}

/** The Play map of each topic: six levels to a tier, each a few questions longer than the last. */
object PlayLevels {
    const val PER_TIER = 6
    const val COUNT = PER_TIER * 4

    fun questionCount(level: Int): Int = 8 + (level - 1) % PER_TIER
}

enum class GameMode {
    LEARN,
    PLAY,
    PRACTICE,
    QUIZ,
    TEST,
    DUEL,
    DAILY,
    PUZZLE,
    ONLINE,
}

/**
 * How long each question may take. Relaxed has no timer at all. A timer never cuts a learner off
 * mid-answer: see [com.ashitakalax.mathsprint.domain.session.GameSessionEngine].
 */
enum class TimerMode(val secondsPerQuestion: Int?) {
    RELAXED(null),
    NORMAL(20),
    SPEED(8),
}

/** What suits each grade (0 = Kindergarten, 7 = teens and adults): the daily challenge and defaults. */
object GradePlan {
    fun difficulty(grade: Int): Difficulty = when {
        grade <= 1 -> Difficulty.BEGINNER
        grade <= 3 -> Difficulty.ELEMENTARY
        grade <= 5 -> Difficulty.INTERMEDIATE
        else -> Difficulty.ADVANCED
    }

    fun topics(grade: Int): List<Topic> = when {
        grade <= 0 -> listOf(Topic.COUNTING, Topic.ADDITION)
        grade == 1 -> listOf(Topic.COUNTING, Topic.ADDITION, Topic.SUBTRACTION)
        grade == 2 -> listOf(Topic.ADDITION, Topic.SUBTRACTION, Topic.MULTIPLICATION)
        grade == 3 -> listOf(Topic.ADDITION, Topic.SUBTRACTION, Topic.MULTIPLICATION, Topic.DIVISION)
        grade == 4 -> listOf(Topic.MULTIPLICATION, Topic.DIVISION, Topic.FRACTIONS)
        grade == 5 -> listOf(Topic.MULTIPLICATION, Topic.DIVISION, Topic.FRACTIONS, Topic.EXPONENTS)
        else -> Topic.entries.filter { it != Topic.COUNTING }
    }
}
