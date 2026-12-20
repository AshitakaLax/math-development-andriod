package com.ashitakalax.mathsprint.ui

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.ui.text.resolve
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Drives the real app through its screens the way a person would, by the text on them, and saves
 * a picture of each one to `app/build/screenshots`. There is no emulator in CI, so these pictures
 * are how a change to a screen gets looked at.
 */
class ScreenTour(private val compose: AndroidComposeTestRule<*, *>) {
    private val resources get() = compose.activity.resources

    fun text(@StringRes id: Int, vararg args: Any): String = resources.getString(id, *args)

    fun text(ui: UiText): String = resources.resolve(ui)

    private fun matcher(label: String, substring: Boolean): SemanticsMatcher =
        hasText(label, substring = substring) or hasContentDescription(label, substring = substring)

    /** Lets timers, delays and animations run for [ms] of app time. */
    fun idle(ms: Long = 0) {
        if (ms > 0) {
            compose.mainClock.advanceTimeBy(ms)
            ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)
        }
        compose.waitForIdle()
    }

    /** Waits for [label] to appear: the database and settings load on background threads. */
    fun await(label: String, substring: Boolean = false, timeoutMs: Long = 10_000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!exists(label, substring)) {
            check(System.currentTimeMillis() < deadline) { "\"$label\" never appeared" }
            Thread.sleep(50)
            // With the clock stopped, nothing recomposes unless a frame goes by.
            idle(if (compose.mainClock.autoAdvance) 0 else FRAME_MS)
        }
    }

    fun exists(label: String, substring: Boolean = false): Boolean =
        compose.onAllNodes(matcher(label, substring)).fetchSemanticsNodes().isNotEmpty()

    /** Finds [label], scrolling the screen's list or column to it if it is off screen. */
    fun find(label: String, substring: Boolean = false): SemanticsNodeInteraction {
        val m = matcher(label, substring)
        if (compose.onAllNodes(m).fetchSemanticsNodes().isEmpty()) {
            val scrollers = compose.onAllNodes(hasScrollAction())
            if (scrollers.fetchSemanticsNodes().isNotEmpty()) scrollers.onFirst().performScrollToNode(m)
        }
        val node = compose.onAllNodes(m).onFirst()
        runCatching { node.performScrollTo() }
        return node
    }

    fun tap(label: String, substring: Boolean = false) {
        find(label, substring).performClick()
        idle(if (compose.mainClock.autoAdvance) 0 else STEP_MS)
    }

    /**
     * Stops the test clock from running on its own. A game's timer bar redraws every frame, so
     * with the clock running freely Compose never goes idle; from here on [idle] moves time.
     */
    fun manualClock() {
        compose.mainClock.autoAdvance = false
    }

    /** Lets the test clock run on its own again, which lazy lists need to scroll. */
    fun autoClock() {
        compose.mainClock.autoAdvance = true
        idle()
    }

    fun tap(@StringRes id: Int) = tap(text(id))

    fun back() = tap(R.string.back)

    fun type(value: String) {
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput(value)
        idle()
    }

    /** Saves what is on screen now as `name.png`, once the database reads it started have landed. */
    fun shot(name: String) {
        repeat(3) {
            // Room and DataStore answer on their own threads, in real time.
            Thread.sleep(100)
            idle()
        }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Creates the first player, which is where a fresh install starts, and waits for Home. */
    fun onboard(name: String = "Sam") {
        await(text(R.string.welcome_title))
        type(name)
        tap(R.string.save)
        await(text(R.string.hello_name, name))
    }

    private companion object {
        /** Longer than a screen change (Navigation fades for 700 ms), so the next tap lands on the new screen. */
        const val STEP_MS = 1_500L

        const val FRAME_MS = 16L
    }
}
