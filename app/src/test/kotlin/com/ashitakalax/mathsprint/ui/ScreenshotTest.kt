package com.ashitakalax.mathsprint.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.ashitakalax.mathsprint.MainActivity
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.puzzle.PuzzleType
import com.ashitakalax.mathsprint.domain.session.TopicText
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.ui.game.CHOICE_TAG
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A tour of the app on a phone and a tablet. Each test starts from a fresh install, creates a
 * player and walks to its screens, so it also checks that every screen opens without crashing
 * and that its way back works. The pictures land in `app/build/screenshots`.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val tour by lazy { ScreenTour(compose) }

    private fun topic(topic: Topic) = tour.text(UiText.of(TopicText.name(topic)))

    /** Presses a key on the number pad; the same digit in the question is text, not a button. */
    private fun key(digit: String) {
        compose.onAllNodes(hasText(digit) and hasClickAction()).onFirst().performClick()
        tour.idle(300)
    }

    @Test
    fun homeAndMenus() = with(tour) {
        await(text(R.string.welcome_title))
        shot("01_welcome")
        onboard()
        shot("02_home")

        tap(R.string.nav_progress)
        shot("03_progress")
        back()
        tap(R.string.nav_badges)
        shot("04_badges")
        back()
        tap(R.string.nav_shop)
        shot("05_shop")
        back()
        tap(R.string.nav_settings)
        shot("06_settings")
        back()

        tap(R.string.mode_solver)
        tap("3 + 4 × (6 − 2)²")
        tap(R.string.solver_solve)
        shot("07_solver")
        back()
        tap(R.string.mode_tables)
        shot("08_tables")
        back()
        tap(R.string.mode_test)
        shot("09_test_builder")
        back()
        tap(R.string.mode_online)
        shot("10_online_lobby")
        tap(R.string.online_quick)
        idle(3_000)
        shot("11_online_match")
        back()

        tap(R.string.mode_learn)
        shot("12_topics")
        tap(topic(Topic.MULTIPLICATION))
        shot("13_learn_lessons")
        tap(R.string.flashcards)
        shot("14_flashcards")
        back()
        back()
        tap(R.string.mode_play)
        tap(topic(Topic.ADDITION))
        shot("15_level_map")
        back()
        back()
        assertTrue(exists(text(R.string.hello_name, "Sam")))
    }

    @Test
    fun quizToResults() = with(tour) {
        onboard()
        tap(R.string.mode_quiz)
        tap(topic(Topic.ADDITION))
        shot("20_setup")
        manualClock()
        tap(R.string.start)
        await(text(R.string.question_of, 1, 10))
        shot("21_quiz")
        var answered = 0
        while (!exists(text(R.string.play_again)) && answered < 30) {
            compose.onAllNodes(hasTestTag(CHOICE_TAG)).onFirst().performClick()
            idle(300)
            if (exists(text(R.string.got_it))) tap(R.string.got_it) else idle(2_000)
            answered++
        }
        assertTrue("the quiz never finished", exists(text(R.string.play_again)))
        shot("22_results")
    }

    @Test
    fun practiceWithTheKeypad() = with(tour) {
        onboard()
        tap(R.string.mode_practice)
        tap(topic(Topic.FRACTIONS))
        manualClock()
        tap(R.string.start)
        await(text(R.string.question_number, 1))
        shot("23_practice_fractions")

        // Practice never runs out of questions: ending it from the close button saves and shows the results.
        val choices = compose.onAllNodes(hasTestTag(CHOICE_TAG))
        if (choices.fetchSemanticsNodes().isNotEmpty()) {
            choices.onFirst().performClick()
            idle(300)
        } else {
            // 1/3 fills a fraction's boxes and is already in simplest form, so it is marked, not sent back.
            key("1")
            repeat(2) {
                if (exists(text(R.string.keypad_next_box))) {
                    tap(R.string.keypad_next_box)
                    key("3")
                }
            }
            tap(R.string.submit)
        }
        if (exists(text(R.string.got_it))) tap(R.string.got_it) else idle(2_000)
        tap(R.string.close)
        shot("24_end_practice")
        tap(R.string.end_practice)
        assertTrue("ending practice did not show the results", exists(text(R.string.play_again)))
    }

    @Test
    fun duelOnAPhone() = with(tour) {
        onboard()
        tap(R.string.mode_duel)
        shot("30_duel_setup")
        tap(R.string.start)
        idle(4_000)
        shot("31_duel_face_to_face")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun duelOnATablet() = with(tour) {
        onboard()
        shot("32_home_tablet")
        tap(R.string.mode_duel)
        tap(R.string.start)
        idle(4_000)
        shot("33_duel_side_by_side")
    }

    @Test
    fun everyPuzzleOpens() = with(tour) {
        onboard()
        tap(R.string.mode_puzzles)
        shot("40_puzzles")
        PuzzleType.entries.forEachIndexed { index, type ->
            tap(text(UiText(type.title)))
            if (index == 0) shot("41_puzzle_levels")
            // True or False runs a timer; with the clock running freely it would run out before the picture.
            manualClock()
            tap(text(R.string.level_number, 1) + ",", substring = true)
            shot("5${index / 10}${index % 10}_puzzle_${type.name.lowercase()}")
            back()
            autoClock()
            back()
        }
        assertTrue(exists(text(R.string.mode_puzzles)))
    }
}
