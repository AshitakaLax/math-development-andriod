package com.ashitakalax.mathsprint.domain.learn

import com.ashitakalax.mathsprint.domain.generator.GeneratorOptions
import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.math.Fraction
import com.ashitakalax.mathsprint.domain.math.Symbols
import com.ashitakalax.mathsprint.domain.model.CountItem
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.Visual
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import kotlin.random.Random

/** One page of a lesson: a title, a short explanation, a worked example and a picture. */
data class LessonCard(val title: TextKey, val body: TextKey, val example: List<MathToken>, val visual: Visual?)

object Lessons {
    private fun n(v: Int) = MathToken.Num(if (v < 0) Symbols.MINUS + (-v) else v.toString())
    private val plus = MathToken.Op(Symbols.PLUS)
    private val minus = MathToken.Op(Symbols.MINUS)
    private val times = MathToken.Op(Symbols.TIMES)
    private val divide = MathToken.Op(Symbols.DIVIDE)
    private val eq = MathToken.Op(Symbols.EQUALS)
    private fun f(n: Int, d: Int) = MathToken.Frac(n.toString(), d.toString())

    fun forTopic(topic: Topic): List<LessonCard> = when (topic) {
        Topic.COUNTING -> listOf(
            LessonCard(TextKey.LESSON_COUNT_TITLE, TextKey.LESSON_COUNT_BODY, listOf(n(5)), Visual.Objects(CountItem.APPLE, 5)),
            LessonCard(TextKey.LESSON_MORE_LESS_TITLE, TextKey.LESSON_MORE_LESS_BODY, listOf(n(5), plus, n(1), eq, n(6)), Visual.NumberLine(0, 10, 5, 1)),
            LessonCard(TextKey.LESSON_SKIP_TITLE, TextKey.LESSON_SKIP_BODY, listOf(n(2), n(4), n(6), n(8), n(10)), Visual.NumberLine(0, 10, 4, 2)),
        )
        Topic.ADDITION -> listOf(
            LessonCard(TextKey.LESSON_ADD_TITLE, TextKey.LESSON_ADD_BODY, listOf(n(3), plus, n(2), eq, n(5)), Visual.NumberLine(0, 10, 3, 2)),
            LessonCard(TextKey.LESSON_MAKE_TEN_TITLE, TextKey.LESSON_MAKE_TEN_BODY, listOf(n(8), plus, n(7), eq, n(15)), Visual.NumberLine(0, 20, 8, 7)),
            LessonCard(TextKey.LESSON_TENS_ONES_TITLE, TextKey.LESSON_TENS_ONES_BODY, listOf(n(34), plus, n(25), eq, n(59)), null),
            LessonCard(TextKey.LESSON_CARRY_TITLE, TextKey.LESSON_CARRY_BODY, listOf(n(47), plus, n(38), eq, n(85)), null),
        )
        Topic.SUBTRACTION -> listOf(
            LessonCard(TextKey.LESSON_SUB_TITLE, TextKey.LESSON_SUB_BODY, listOf(n(7), minus, n(3), eq, n(4)), Visual.NumberLine(0, 10, 7, -3)),
            LessonCard(TextKey.LESSON_COUNT_UP_TITLE, TextKey.LESSON_COUNT_UP_BODY, listOf(n(15), minus, n(8), eq, n(7)), Visual.NumberLine(0, 20, 15, -8)),
            LessonCard(TextKey.LESSON_BORROW_TITLE, TextKey.LESSON_BORROW_BODY, listOf(n(62), minus, n(28), eq, n(34)), null),
            LessonCard(TextKey.LESSON_NEGATIVE_TITLE, TextKey.LESSON_NEGATIVE_BODY, listOf(n(4), minus, n(9), eq, n(-5)), Visual.NumberLine(-6, 6, 4, -9)),
        )
        Topic.MULTIPLICATION -> listOf(
            LessonCard(TextKey.LESSON_GROUPS_TITLE, TextKey.LESSON_GROUPS_BODY, listOf(n(3), times, n(4), eq, n(12)), Visual.EqualGroups(3, 4)),
            LessonCard(TextKey.LESSON_ARRAY_TITLE, TextKey.LESSON_ARRAY_BODY, listOf(n(7), times, n(8), eq, n(56)), Visual.DotArray(7, 8)),
            LessonCard(TextKey.LESSON_TURN_TITLE, TextKey.LESSON_TURN_BODY, listOf(n(3), times, n(5), eq, n(5), times, n(3)), Visual.DotArray(3, 5)),
            LessonCard(TextKey.LESSON_TRICKS_TITLE, TextKey.LESSON_TRICKS_BODY, listOf(n(9), times, n(4), eq, n(36)), null),
        )
        Topic.DIVISION -> listOf(
            LessonCard(TextKey.LESSON_SHARE_TITLE, TextKey.LESSON_SHARE_BODY, listOf(n(12), divide, n(3), eq, n(4)), Visual.EqualGroups(3, 4)),
            LessonCard(TextKey.LESSON_UNDO_TITLE, TextKey.LESSON_UNDO_BODY, listOf(n(56), divide, n(8), eq, n(7)), Visual.DotArray(8, 7)),
            LessonCard(TextKey.LESSON_REMAINDER_TITLE, TextKey.LESSON_REMAINDER_BODY, listOf(n(17), divide, n(5), eq, MathToken.Num("3 R 2")), Visual.EqualGroups(5, 3, 2)),
        )
        Topic.EXPONENTS -> listOf(
            LessonCard(TextKey.LESSON_SQUARE_TITLE, TextKey.LESSON_SQUARE_BODY, listOf(MathToken.Power("3", "2"), eq, n(9)), Visual.Square(3)),
            LessonCard(TextKey.LESSON_CUBE_TITLE, TextKey.LESSON_CUBE_BODY, listOf(MathToken.Power("2", "3"), eq, n(8)), Visual.Square(2, cube = true)),
            LessonCard(TextKey.LESSON_ROOT_TITLE, TextKey.LESSON_ROOT_BODY, listOf(MathToken.Root("49"), eq, n(7)), Visual.Square(7)),
            LessonCard(
                TextKey.LESSON_ORDER_TITLE, TextKey.LESSON_ORDER_BODY,
                listOf(n(3), plus, n(4), times, MathToken.Power("2", "2"), eq, n(19)), null,
            ),
        )
        Topic.FRACTIONS -> listOf(
            LessonCard(TextKey.LESSON_PARTS_TITLE, TextKey.LESSON_PARTS_BODY, listOf(f(3, 4)), Visual.FractionBars(listOf(Fraction.of(3, 4)))),
            LessonCard(
                TextKey.LESSON_EQUIVALENT_TITLE, TextKey.LESSON_EQUIVALENT_BODY, listOf(f(1, 2), eq, f(2, 4), eq, f(4, 8)),
                Visual.FractionBars(listOf(Fraction.of(1, 2), Fraction.of(2, 4), Fraction.of(4, 8))),
            ),
            LessonCard(
                TextKey.LESSON_ADD_FRACTIONS_TITLE, TextKey.LESSON_ADD_FRACTIONS_BODY, listOf(f(1, 2), plus, f(1, 4), eq, f(3, 4)),
                Visual.FractionBars(listOf(Fraction.of(1, 2), Fraction.of(1, 4), Fraction.of(3, 4))),
            ),
            LessonCard(
                TextKey.LESSON_MIXED_TITLE, TextKey.LESSON_MIXED_BODY, listOf(MathToken.Frac("1", "2", "1"), eq, f(3, 2)),
                Visual.FractionBars(listOf(Fraction.ONE, Fraction.of(1, 2))),
            ),
        )
    }
}

/** A flashcard: tap to flip and see the answer and a memory trick. */
data class Flashcard(val question: Question, val trick: UiText)

object Flashcards {

    /**
     * A deck for a topic. With a focused table (the 7s) the deck walks that table, in order or
     * shuffled, and each card carries the table's trick.
     */
    fun deck(topic: Topic, difficulty: Difficulty, options: GeneratorOptions, random: Random, size: Int = 12): List<Flashcard> {
        val generator = MathProblemGenerator(random, options)
        val count = if (options.focusTable != null) options.maxTable else size
        return List(count) {
            val q = generator.next(topic, difficulty)
            Flashcard(q, trickFor(q))
        }
    }

    fun trickFor(question: Question): UiText {
        val parts = question.factKey.split('_')
        if (parts.firstOrNull() == "MUL" && parts.size == 3) {
            val a = parts[1].toIntOrNull()
            val b = parts[2].toIntOrNull()
            if (a != null && b != null) tableTrick(a, b)?.let { return it }
        }
        return question.hint
    }

    /** The best-known trick for a times-table fact, by its friendliest factor. */
    fun tableTrick(a: Int, b: Int): UiText? {
        fun other(of: Int) = if (a == of) b else a
        val has = { v: Int -> a == v || b == v }
        return when {
            has(9) && other(9) in 1..10 -> UiText.of(TextKey.TRICK_NINES_FINGERS, other(9))
            has(10) -> UiText.of(TextKey.TRICK_TENS)
            has(1) -> UiText.of(TextKey.TRICK_ONES)
            has(2) -> UiText.of(TextKey.TRICK_TWOS)
            has(5) -> UiText.of(TextKey.TRICK_FIVES)
            has(11) && other(11) <= 9 -> UiText.of(TextKey.TRICK_ELEVENS)
            has(4) -> UiText.of(TextKey.TRICK_FOURS)
            has(8) -> UiText.of(TextKey.TRICK_EIGHTS)
            has(12) -> UiText.of(TextKey.TRICK_TWELVES)
            has(3) -> UiText.of(TextKey.TRICK_THREES)
            has(6) -> UiText.of(TextKey.TRICK_SIXES)
            has(7) -> UiText.of(TextKey.TRICK_SEVENS)
            else -> null
        }
    }
}
