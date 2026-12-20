package com.ashitakalax.mathsprint.domain.generator

import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.CountItem
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.InputKind
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.Visual
import com.ashitakalax.mathsprint.domain.text.TextKey
import com.ashitakalax.mathsprint.domain.text.UiText
import kotlin.random.Random

/** Counting and early math (Pre-K and Kindergarten): pictures first, then sequences. */
internal class CountingGenerator(private val random: Random) {

    fun create(difficulty: Difficulty): Question = when (difficulty) {
        Difficulty.BEGINNER -> when (random.nextInt(3)) {
            0 -> count(1, 5)
            1 -> oneMoreOrLess(maxStart = 5, maxDelta = 1)
            else -> compare(maxCount = 6)
        }
        Difficulty.ELEMENTARY -> when (random.nextInt(4)) {
            0 -> count(3, 10)
            1 -> oneMoreOrLess(maxStart = 9, maxDelta = 2)
            2 -> compare(maxCount = 10)
            else -> missingInSequence(maxStart = 15, steps = listOf(1))
        }
        Difficulty.INTERMEDIATE -> when (random.nextInt(3)) {
            0 -> count(8, 20)
            1 -> missingInSequence(maxStart = 50, steps = listOf(1, -1))
            else -> missingInSequence(maxStart = 10, steps = listOf(2, 5, 10), multiplesOnly = true)
        }
        Difficulty.ADVANCED -> when (random.nextInt(3)) {
            0 -> missingInSequence(maxStart = 90, steps = listOf(1, -1, 10))
            1 -> missingInSequence(maxStart = 10, steps = listOf(2, 3, 4, 5, 10, 25), multiplesOnly = true)
            else -> missingInSequence(maxStart = 100, steps = listOf(-2, -5, -10), multiplesOnly = true)
        }
    }

    private fun item(): CountItem = random.pick(CountItem.entries)

    private fun count(min: Int, max: Int): Question {
        val item = item()
        val n = random.range(min, max)
        return Question(
            topic = Topic.COUNTING,
            difficulty = Difficulty.BEGINNER,
            factKey = "CNT_$n",
            instruction = UiText.of(TextKey.Q_HOW_MANY, itemName(item)),
            prompt = Prompt.CountObjects(item, n),
            answer = whole(n),
            inputKind = InputKind.WHOLE,
            nearMisses = wholes(n + 1L, n - 1L, n + 2L, n - 2L),
            hint = UiText.of(TextKey.HINT_COUNT_EACH),
            explanation = UiText.of(TextKey.EXPLAIN_COUNT, n, itemName(item)),
        )
    }

    private fun oneMoreOrLess(maxStart: Int, maxDelta: Int): Question {
        val item = item()
        val delta = random.range(1, maxDelta)
        val add = random.nextBoolean()
        val start = if (add) random.range(1, maxStart) else random.range(delta + 1, maxStart + 1)
        val result = if (add) start + delta else start - delta
        val instruction = if (add) UiText.of(TextKey.Q_ADD_MORE, delta, itemName(item))
        else UiText.of(TextKey.Q_TAKE_AWAY, delta, itemName(item))
        return Question(
            topic = Topic.COUNTING,
            difficulty = Difficulty.BEGINNER,
            factKey = "CNT_ML_${start}_${if (add) delta else -delta}",
            instruction = instruction,
            prompt = Prompt.ChangeObjects(item, start, if (add) delta else -delta),
            answer = whole(result),
            inputKind = InputKind.WHOLE,
            nearMisses = wholes(start.toLong(), result + 1L, result - 1L, start + 2L * delta.toLong() * (if (add) 1 else -1)),
            hint = if (add) UiText.of(TextKey.HINT_COUNT_ON, start, delta) else UiText.of(TextKey.HINT_COUNT_BACK, start, delta),
            explanation = UiText.of(TextKey.EXPLAIN_EQUATION, equation(start, if (add) "+" else "−", delta, "=", result)),
            visual = Visual.NumberLine(0, 10L.coerceAtLeast(start + delta.toLong()), start.toLong(), if (add) delta.toLong() else -delta.toLong()),
        )
    }

    private fun compare(maxCount: Int): Question {
        val item = item()
        val left = random.range(1, maxCount)
        var right = random.range(1, maxCount)
        while (right == left) right = random.range(1, maxCount)
        val askFewer = random.chance(30)
        val leftWins = if (askFewer) left < right else left > right
        val (big, small) = if (left > right) left to right else right to left
        return Question(
            topic = Topic.COUNTING,
            difficulty = Difficulty.BEGINNER,
            factKey = "CNT_CMP_${left}_$right",
            instruction = UiText.of(if (askFewer) TextKey.Q_WHICH_FEWER else TextKey.Q_WHICH_MORE, itemName(item)),
            prompt = Prompt.CompareGroups(item, left, right, askFewer),
            answer = Answer.Option(if (leftWins) 0 else 1),
            inputKind = InputKind.OPTION,
            nearMisses = emptyList(),
            hint = UiText.of(TextKey.HINT_COMPARE),
            explanation = UiText.of(TextKey.EXPLAIN_COMPARE, big, small),
            fixedOptions = listOf(Answer.Option(0), Answer.Option(1)),
        )
    }

    /**
     * A run of numbers with one gap. With [multiplesOnly] the run starts on a multiple of the
     * step, as skip counting does: 5, 10, 15…
     */
    private fun missingInSequence(maxStart: Int, steps: List<Int>, multiplesOnly: Boolean = false): Question {
        val step = random.pick(steps)
        val length = 5
        val start: Long = when {
            step < 0 -> {
                val minStart = -step.toLong() * (length - 1)
                val raw = random.range(minStart.toInt(), maxOf(minStart.toInt(), maxStart)).toLong()
                if (multiplesOnly) raw - raw % -step else raw
            }
            multiplesOnly -> step.toLong() * random.range(1, maxStart.coerceAtMost(10))
            else -> random.range(1, maxStart).toLong()
        }
        val terms = (0 until length).map { start + it * step.toLong() }
        val blank = random.range(1, length - 1)
        val shown = terms.mapIndexed { i, t -> if (i == blank) null else t }
        val answer = terms[blank]
        val instruction = when {
            kotlin.math.abs(step) == 1 -> UiText.of(TextKey.Q_MISSING_NUMBER)
            step > 0 -> UiText.of(TextKey.Q_SKIP_COUNT, step)
            else -> UiText.of(TextKey.Q_SKIP_COUNT_BACK, -step)
        }
        return Question(
            topic = Topic.COUNTING,
            difficulty = Difficulty.ELEMENTARY,
            factKey = "CNT_SEQ_${start}_${step}_$blank",
            instruction = instruction,
            prompt = Prompt.Sequence(shown),
            answer = whole(answer),
            inputKind = InputKind.WHOLE,
            nearMisses = wholes(answer + 1, answer - 1, answer + step, answer - step, answer + 10).filter { (it as Answer.Whole).value >= 0 },
            hint = if (step > 0) UiText.of(TextKey.HINT_SEQUENCE_UP, step) else UiText.of(TextKey.HINT_SEQUENCE_DOWN, -step),
            explanation = UiText.of(TextKey.EXPLAIN_SEQUENCE, terms.joinToString(", ")),
        )
    }

    companion object {
        fun itemName(item: CountItem): TextKey = when (item) {
            CountItem.APPLE -> TextKey.ITEM_APPLES
            CountItem.STAR -> TextKey.ITEM_STARS
            CountItem.CHICK -> TextKey.ITEM_CHICKS
            CountItem.BALLOON -> TextKey.ITEM_BALLOONS
            CountItem.BLOCK -> TextKey.ITEM_BLOCKS
            CountItem.FISH -> TextKey.ITEM_FISH
            CountItem.FLOWER -> TextKey.ITEM_FLOWERS
            CountItem.COOKIE -> TextKey.ITEM_COOKIES
        }
    }
}
