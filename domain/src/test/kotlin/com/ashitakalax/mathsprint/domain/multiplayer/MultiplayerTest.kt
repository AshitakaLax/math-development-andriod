package com.ashitakalax.mathsprint.domain.multiplayer

import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.Topic
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class MultiplayerTest {

    private val settings = MatchSettings(listOf(Topic.ADDITION, Topic.MULTIPLICATION), Difficulty.ELEMENTARY, 10, seed = 2026)

    @Test
    fun `both players get the same questions from the seed`() {
        assertEquals(settings.questions().map { it.factKey }, settings.questions().map { it.factKey })
        assertEquals(10, settings.questions().size)
    }

    @Test
    fun `room codes look like M4TH-9X and survive retyping`() {
        repeat(100) { seed ->
            val code = RoomCode.generate(Random(seed))
            assertTrue(code.value, Regex("[A-Z2-9]{4}-[A-Z2-9]{2}").matches(code.value))
            assertEquals(code, RoomCode.parse(code.value.lowercase().replace("-", "")))
        }
        assertEquals(RoomCode("M4TH-9X"), RoomCode.parse("m4th9x"))
        assertNull(RoomCode.parse("M0TH-9X"))
        assertNull(RoomCode.parse("ABC"))
    }

    @Test
    fun `the loopback robot answers every question`() = runTest {
        val repo = LoopbackMultiplayerRepository(backgroundScope, Random(5))
        val me = MatchPlayer("me", "Me", 0)
        val board = MatchScoreboard("me")
        val collected = mutableListOf<MatchEvent>()
        val job = launch { repo.events.take(2 + settings.questionCount).toList(collected) }
        repo.createRoom(me, settings)
        advanceUntilIdle()
        job.join()
        collected.forEach(board::apply)
        assertTrue(collected[1] is MatchEvent.Started)
        assertEquals(settings.questionCount, board.answeredCount(repo.robot.id))
    }

    @Test
    fun `the robot carries on where it left off after coming back`() = runTest {
        val repo = LoopbackMultiplayerRepository(backgroundScope, Random(5))
        val board = MatchScoreboard("me")
        val job = launch { repo.events.collect(board::apply) }
        repo.createRoom(MatchPlayer("me", "Me", 0), settings)
        testScheduler.advanceTimeBy(6_000)
        val before = board.answeredCount(repo.robot.id)
        repo.simulateDisconnect(comesBack = true)
        // advanceUntilIdle() would stop at once: only background work is left.
        testScheduler.advanceTimeBy(60_000)
        testScheduler.runCurrent()
        assertNull(board.waitingFor)
        assertTrue(before in 1 until settings.questionCount)
        assertEquals(settings.questionCount, board.answeredCount(repo.robot.id))
        job.cancel()
    }

    @Test
    fun `a dropped player forfeits unless they come back`() = runTest {
        val repo = LoopbackMultiplayerRepository(backgroundScope, Random(5))
        repo.createRoom(MatchPlayer("me", "Me", 0), settings)
        val board = MatchScoreboard("me")
        repo.simulateDisconnect(comesBack = true)
        repo.simulateDisconnect(comesBack = false)
        repo.events.replayCache.forEach(board::apply)
        assertNotNull(board.forfeitedBy)
        assertNull(board.waitingFor)
    }

    @Test
    fun `answers count once, whatever order they arrive in`() {
        val board = MatchScoreboard("me")
        board.apply(MatchEvent.Answered(AnswerEvent("me", 1, true, 900)))
        board.apply(MatchEvent.Answered(AnswerEvent("me", 0, true, 800)))
        board.apply(MatchEvent.Answered(AnswerEvent("me", 1, true, 900)))
        assertEquals(2, board.localScore)
    }
}
