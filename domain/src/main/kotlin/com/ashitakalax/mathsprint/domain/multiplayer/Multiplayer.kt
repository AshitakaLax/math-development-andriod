package com.ashitakalax.mathsprint.domain.multiplayer

import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * A room code such as `M4TH-9X`: six letters and digits, shown as four and two. Letters and
 * digits that look alike (O and 0, I and 1) are left out so a code read aloud is typed right.
 */
@JvmInline
value class RoomCode(val value: String) {
    override fun toString(): String = value

    companion object {
        const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        fun generate(random: Random): RoomCode {
            val chars = List(6) { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
            return RoomCode(chars.substring(0, 4) + "-" + chars.substring(4))
        }

        /** Accepts a code typed with or without the dash, in any case; null when it is not one. */
        fun parse(text: String): RoomCode? {
            val raw = text.uppercase().filter { it.isLetterOrDigit() }
            if (raw.length != 6 || raw.any { it !in ALPHABET }) return null
            return RoomCode(raw.substring(0, 4) + "-" + raw.substring(4))
        }
    }
}

data class MatchPlayer(val id: String, val name: String, val avatarId: Int)

/**
 * What both players agree on. The host picks the [seed]; each device builds the same questions
 * from it, so no question is ever sent over the network.
 */
data class MatchSettings(val topics: List<Topic>, val difficulty: Difficulty, val questionCount: Int, val seed: Long)

/** The questions of a match, the same on every device that has the settings. */
fun MatchSettings.questions(): List<Question> {
    val generator = MathProblemGenerator(Random(seed))
    return List(questionCount) { generator.next(topics, difficulty) }
}

/** What one answer sends: small enough for any connection. */
data class AnswerEvent(val playerId: String, val questionIndex: Int, val isCorrect: Boolean, val elapsedMs: Long)

sealed interface MatchEvent {
    data class PlayerJoined(val player: MatchPlayer) : MatchEvent
    data class Started(val settings: MatchSettings, val players: List<MatchPlayer>) : MatchEvent
    data class Answered(val answer: AnswerEvent) : MatchEvent

    /** The other player dropped out; they have [graceMs] to come back before forfeiting. */
    data class Disconnected(val playerId: String, val graceMs: Long) : MatchEvent
    data class Reconnected(val playerId: String) : MatchEvent
    data class Forfeited(val playerId: String) : MatchEvent
}

/**
 * Online play. A backend (a realtime database or a WebSocket server) implements this; the app
 * ships with [LoopbackMultiplayerRepository], which plays against a friendly robot on the device,
 * so the feature works and can be tested with no network at all.
 */
interface MultiplayerRepository {
    val events: SharedFlow<MatchEvent>

    /** Opens a private room and returns its code to share with a friend or a class. */
    suspend fun createRoom(host: MatchPlayer, settings: MatchSettings): RoomCode

    /** Joins a private room; false when there is no such room. */
    suspend fun joinRoom(code: RoomCode, player: MatchPlayer): Boolean

    /** Joins the next open game. */
    suspend fun quickMatch(player: MatchPlayer, settings: MatchSettings): RoomCode

    suspend fun sendAnswer(answer: AnswerEvent)

    suspend fun leave()
}

/**
 * Plays against "Robo" on the device. Robo answers each question after a pause and gets about
 * [accuracy] of them right. Robo can drop out and come back, to exercise the disconnect handling.
 */
class LoopbackMultiplayerRepository(
    private val scope: CoroutineScope,
    private val random: Random = Random.Default,
    private val accuracy: Double = 0.75,
    private val thinkMs: LongRange = 1_500L..4_500L,
) : MultiplayerRepository {

    private val _events = MutableSharedFlow<MatchEvent>(replay = 16, extraBufferCapacity = 64)
    override val events: SharedFlow<MatchEvent> = _events

    val robot = MatchPlayer(id = "robo", name = "Robo", avatarId = -1)
    private var robotJob: Job? = null
    private var robotNext = 0
    private var settings: MatchSettings? = null
    private var room: RoomCode? = null

    override suspend fun createRoom(host: MatchPlayer, settings: MatchSettings): RoomCode {
        val code = RoomCode.generate(random)
        room = code
        start(host, settings)
        return code
    }

    override suspend fun joinRoom(code: RoomCode, player: MatchPlayer): Boolean {
        if (code != room) return false
        _events.emit(MatchEvent.PlayerJoined(player))
        return true
    }

    override suspend fun quickMatch(player: MatchPlayer, settings: MatchSettings): RoomCode = createRoom(player, settings)

    private suspend fun start(host: MatchPlayer, settings: MatchSettings) {
        this.settings = settings
        _events.emit(MatchEvent.PlayerJoined(robot))
        _events.emit(MatchEvent.Started(settings, listOf(host, robot)))
        robotNext = 0
        runRobot(settings)
    }

    /** Robo answers the questions it has not answered yet, one after another. */
    private fun runRobot(settings: MatchSettings) {
        robotJob?.cancel()
        robotJob = scope.launch {
            for (index in robotNext until settings.questionCount) {
                val think = thinkMs.first + random.nextLong(thinkMs.last - thinkMs.first + 1)
                delay(think)
                _events.emit(MatchEvent.Answered(AnswerEvent(robot.id, index, random.nextDouble() < accuracy, think)))
                robotNext = index + 1
            }
        }
    }

    override suspend fun sendAnswer(answer: AnswerEvent) {
        _events.emit(MatchEvent.Answered(answer))
    }

    /**
     * Robo drops out, then either comes back halfway through the grace period and carries on
     * where it left off, or forfeits when the grace period ends.
     */
    suspend fun simulateDisconnect(comesBack: Boolean, graceMs: Long = 5_000) {
        robotJob?.cancel()
        _events.emit(MatchEvent.Disconnected(robot.id, graceMs))
        if (comesBack) {
            delay(graceMs / 2)
            _events.emit(MatchEvent.Reconnected(robot.id))
            settings?.let(::runRobot)
        } else {
            delay(graceMs)
            _events.emit(MatchEvent.Forfeited(robot.id))
        }
    }

    override suspend fun leave() {
        robotJob?.cancel()
        robotJob = null
        room = null
    }
}

/** Keeps the score of a match from the events, for both players, whatever order they arrive in. */
class MatchScoreboard(private val localPlayerId: String) {
    private val answered = mutableMapOf<Pair<String, Int>, AnswerEvent>()
    var forfeitedBy: String? = null
        private set
    var waitingFor: String? = null
        private set

    fun apply(event: MatchEvent) {
        when (event) {
            is MatchEvent.Answered -> answered.putIfAbsent(event.answer.playerId to event.answer.questionIndex, event.answer)
            is MatchEvent.Disconnected -> waitingFor = event.playerId
            is MatchEvent.Reconnected -> if (waitingFor == event.playerId) waitingFor = null
            is MatchEvent.Forfeited -> {
                forfeitedBy = event.playerId
                waitingFor = null
            }
            else -> Unit
        }
    }

    fun score(playerId: String): Int = answered.values.count { it.playerId == playerId && it.isCorrect }

    fun answeredCount(playerId: String): Int = answered.values.count { it.playerId == playerId }

    val localScore: Int get() = score(localPlayerId)
}
