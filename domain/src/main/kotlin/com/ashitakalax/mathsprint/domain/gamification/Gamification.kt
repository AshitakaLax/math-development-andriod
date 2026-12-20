package com.ashitakalax.mathsprint.domain.gamification

import com.ashitakalax.mathsprint.domain.text.TextKey
import java.time.LocalDate

/** Diamonds are earned by playing and learning, never bought. */
object DiamondRules {
    const val PER_CORRECT = 1
    const val THREE_STAR_LEVEL = 10
    const val DAILY_CHALLENGE = 25
    const val PUZZLE_SOLVED = 5
    const val PUZZLE_THREE_STARS = 10
    const val DUEL_WIN = 5
    const val EXTRA_HINT_PRICE = 5

    /** The bonus for reaching a streak: 3 in a row, 5 in a row, and every 10. */
    fun streakBonus(streak: Int): Int = when {
        streak == 3 -> 2
        streak == 5 -> 5
        streak > 0 && streak % 10 == 0 -> 10
        else -> 0
    }

    /** Three stars from 90 %, two from 70 %, one from 50 %; below that the level is not passed. */
    fun stars(accuracy: Double): Int = when {
        accuracy >= 0.9 -> 3
        accuracy >= 0.7 -> 2
        accuracy >= 0.5 -> 1
        else -> 0
    }
}

/** The daily streak: days in a row with at least one finished activity. */
data class Streak(val current: Int, val longest: Int, val lastActive: LocalDate?) {

    /** The streak after an activity [today]. A second activity on the same day changes nothing. */
    fun afterActivity(today: LocalDate): Streak {
        val next = when {
            lastActive == today -> current.coerceAtLeast(1)
            lastActive == today.minusDays(1) -> current + 1
            else -> 1
        }
        return Streak(next, maxOf(longest, next), today)
    }

    /** The streak to show on [today]: it lapses to 0 once a whole day has been missed. */
    fun shownOn(today: LocalDate): Int = when (lastActive) {
        null -> 0
        today, today.minusDays(1) -> current
        else -> 0
    }
}

enum class Badge(val emoji: String, val title: TextKey, val description: TextKey) {
    FIRST_STEPS("👣", TextKey.BADGE_FIRST_STEPS, TextKey.BADGE_FIRST_STEPS_DESC),
    HUNDRED_CLUB("💯", TextKey.BADGE_HUNDRED_CLUB, TextKey.BADGE_HUNDRED_CLUB_DESC),
    MATH_MARATHON("🏃", TextKey.BADGE_MATH_MARATHON, TextKey.BADGE_MATH_MARATHON_DESC),
    TIMES_TABLE_MASTER("✖️", TextKey.BADGE_TIMES_TABLE_MASTER, TextKey.BADGE_TIMES_TABLE_MASTER_DESC),
    PERFECT_QUIZ("🎯", TextKey.BADGE_PERFECT_QUIZ, TextKey.BADGE_PERFECT_QUIZ_DESC),
    TEST_ACE("🎓", TextKey.BADGE_TEST_ACE, TextKey.BADGE_TEST_ACE_DESC),
    FRACTION_FAN("🍕", TextKey.BADGE_FRACTION_FAN, TextKey.BADGE_FRACTION_FAN_DESC),
    STAR_COLLECTOR("⭐", TextKey.BADGE_STAR_COLLECTOR, TextKey.BADGE_STAR_COLLECTOR_DESC),
    PUZZLE_WIZARD("🎩", TextKey.BADGE_PUZZLE_WIZARD, TextKey.BADGE_PUZZLE_WIZARD_DESC),
    SLIDE_MASTER("🔢", TextKey.BADGE_SLIDE_MASTER, TextKey.BADGE_SLIDE_MASTER_DESC),
    PUZZLE_EXPLORER("🗺️", TextKey.BADGE_PUZZLE_EXPLORER, TextKey.BADGE_PUZZLE_EXPLORER_DESC),
    DUEL_CHAMPION("🏆", TextKey.BADGE_DUEL_CHAMPION, TextKey.BADGE_DUEL_CHAMPION_DESC),
    STREAK_3("🔥", TextKey.BADGE_STREAK_3, TextKey.BADGE_STREAK_3_DESC),
    STREAK_7("📅", TextKey.BADGE_STREAK_7, TextKey.BADGE_STREAK_7_DESC),
    STREAK_30("🌟", TextKey.BADGE_STREAK_30, TextKey.BADGE_STREAK_30_DESC),
    DAILY_DEVOTEE("☀️", TextKey.BADGE_DAILY_DEVOTEE, TextKey.BADGE_DAILY_DEVOTEE_DESC),
    DIAMOND_COLLECTOR("💎", TextKey.BADGE_DIAMOND_COLLECTOR, TextKey.BADGE_DIAMOND_COLLECTOR_DESC),
}

/** The totals the badges are judged on, gathered from the learner's history. */
data class ProgressStats(
    val problemsSolved: Int = 0,
    val fractionsCorrect: Int = 0,
    val perfectQuizzes: Int = 0,
    val perfectTimesTableRuns: Int = 0,
    val testsAced: Int = 0,
    val playStars: Int = 0,
    val sudokusSolved: Int = 0,
    val bigSlidingSolved: Int = 0,
    val puzzleTypesSolved: Int = 0,
    val duelWins: Int = 0,
    val longestStreak: Int = 0,
    val dailyChallenges: Int = 0,
    val diamondsEarned: Int = 0,
)

object AchievementRules {
    fun earned(stats: ProgressStats): Set<Badge> = buildSet {
        if (stats.problemsSolved >= 10) add(Badge.FIRST_STEPS)
        if (stats.problemsSolved >= 100) add(Badge.HUNDRED_CLUB)
        if (stats.problemsSolved >= 1000) add(Badge.MATH_MARATHON)
        if (stats.perfectTimesTableRuns >= 1) add(Badge.TIMES_TABLE_MASTER)
        if (stats.perfectQuizzes >= 1) add(Badge.PERFECT_QUIZ)
        if (stats.testsAced >= 1) add(Badge.TEST_ACE)
        if (stats.fractionsCorrect >= 50) add(Badge.FRACTION_FAN)
        if (stats.playStars >= 30) add(Badge.STAR_COLLECTOR)
        if (stats.sudokusSolved >= 5) add(Badge.PUZZLE_WIZARD)
        if (stats.bigSlidingSolved >= 1) add(Badge.SLIDE_MASTER)
        if (stats.puzzleTypesSolved >= 11) add(Badge.PUZZLE_EXPLORER)
        if (stats.duelWins >= 10) add(Badge.DUEL_CHAMPION)
        if (stats.longestStreak >= 3) add(Badge.STREAK_3)
        if (stats.longestStreak >= 7) add(Badge.STREAK_7)
        if (stats.longestStreak >= 30) add(Badge.STREAK_30)
        if (stats.dailyChallenges >= 7) add(Badge.DAILY_DEVOTEE)
        if (stats.diamondsEarned >= 500) add(Badge.DIAMOND_COLLECTOR)
    }
}

/** Colour themes. Each one is cosmetic: no math is ever locked behind diamonds. */
enum class AppTheme(val price: Int, val title: TextKey, val emoji: String) {
    SUNNY(0, TextKey.THEME_SUNNY, "🌞"),
    OCEAN(120, TextKey.THEME_OCEAN, "🌊"),
    FOREST(120, TextKey.THEME_FOREST, "🌲"),
    SPACE(150, TextKey.THEME_SPACE, "🚀"),
    CHALKBOARD(150, TextKey.THEME_CHALKBOARD, "📝"),
    NEON(200, TextKey.THEME_NEON, "⚡"),
}

/** Animal avatars. The first ones are free; the rest are earned with diamonds. */
enum class Avatar(val emoji: String, val price: Int) {
    CAT("🐱", 0), DOG("🐶", 0), BUNNY("🐰", 0), BEAR("🐻", 0), PANDA("🐼", 0), FROG("🐸", 0),
    CHICK("🐤", 0), PENGUIN("🐧", 0), MOUSE("🐭", 0), PIG("🐷", 0),
    KOALA("🐨", 30), HAMSTER("🐹", 30), MONKEY("🐵", 40), COW("🐮", 40), OCTOPUS("🐙", 50),
    TURTLE("🐢", 50), WHALE("🐳", 60), DOLPHIN("🐬", 60), TIGER("🐯", 80), LION("🦁", 80),
    BEE("🐝", 90), LADYBUG("🐞", 90), UNICORN("🦄", 150), DRAGON("🐉", 200);

    companion object {
        fun byId(id: Int): Avatar = entries.getOrElse(id) { CAT }
    }
}
