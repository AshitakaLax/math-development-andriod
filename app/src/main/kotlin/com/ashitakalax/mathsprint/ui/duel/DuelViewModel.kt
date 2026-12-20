package com.ashitakalax.mathsprint.ui.duel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ashitakalax.mathsprint.data.audio.Sound
import com.ashitakalax.mathsprint.domain.generator.Distractors
import com.ashitakalax.mathsprint.domain.generator.GeneratorOptions
import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.sameValueAs
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.usecase.Clock
import com.ashitakalax.mathsprint.domain.usecase.RecordDuelUseCase
import com.ashitakalax.mathsprint.domain.usecase.RecordResult
import com.ashitakalax.mathsprint.ui.navigation.DuelRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.ashitakalax.mathsprint.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import javax.inject.Inject
import kotlin.random.Random

enum class DuelPhase { COUNTDOWN, PLAYING, FINISHED }

data class DuelPlayer(
    val question: Question? = null,
    val options: List<Answer> = emptyList(),
    val score: Int = 0,
    val correct: Int = 0,
    val wrong: Int = 0,
    /** Wall-clock time until which a wrong tap locks this player out. */
    val lockedUntil: Long = 0,
    /** The option tapped last and whether it was right, shown for a moment. */
    val lastTap: Answer? = null,
    val lastWasRight: Boolean = false,
)

data class DuelUiState(
    val phase: DuelPhase = DuelPhase.COUNTDOWN,
    val countdown: Int = 3,
    val players: List<DuelPlayer> = listOf(DuelPlayer(), DuelPlayer()),
    val target: Int = 10,
    val sprintSeconds: Int = 0,
    val endsAt: Long = 0,
    val faceToFace: Boolean = true,
    /** 0 or 1 for a winner, null for a draw. Only meaningful when finished. */
    val winner: Int? = null,
    val round: Int = 0,
    val record: RecordResult? = null,
) {
    /** -1 when player 1 is pulling all the way, +1 for player 2. */
    val tug: Float
        get() {
            val diff = players[1].score - players[0].score
            val span = if (sprintSeconds > 0) maxOf(8, players.maxOf { it.score }) else target
            return (diff.toFloat() / span).coerceIn(-1f, 1f)
        }
}

sealed interface DuelEvent {
    data class Play(val sound: Sound) : DuelEvent
    data class Answered(val player: Int, val right: Boolean) : DuelEvent
}

/**
 * Two players on one device. Each has their own questions (at their own level with the
 * handicap) and four answer buttons; a wrong tap locks that player out for a second, so
 * guessing doesn't pay. First to the target wins, or whoever has more when a sprint ends.
 */
@HiltViewModel
class DuelViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val settings: SettingsRepository,
    private val recordDuel: RecordDuelUseCase,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val route = savedState.toRoute<DuelRoute>()
    private val topics = route.topics.split(',').filter { it.isNotBlank() }.map(Topic::valueOf).ifEmpty { listOf(Topic.ADDITION) }
    private val difficulties = listOf(Difficulty.valueOf(route.difficultyOne), Difficulty.valueOf(route.difficultyTwo))
    private val random = Random.Default
    private var generators: List<MathProblemGenerator> = emptyList()
    private var startedAt = 0L
    private var clockJob: Job? = null

    private val _state = MutableStateFlow(DuelUiState(target = route.target, sprintSeconds = route.sprintSeconds, faceToFace = route.faceToFace))
    val state: StateFlow<DuelUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<DuelEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<DuelEvent> = _events.asSharedFlow()

    init {
        start()
    }

    /** Starts a new duel: fresh scores, new questions, and the 3-2-1-GO countdown. */
    fun start() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            val s = settings.settings.first()
            val options = GeneratorOptions(allowNegatives = false, divisionRemainders = false, maxTable = if (s.largeTables) 20 else 12)
            generators = List(2) { MathProblemGenerator(Random(random.nextLong()), options) }
            val round = _state.value.round + 1
            _state.value = DuelUiState(
                phase = DuelPhase.COUNTDOWN,
                countdown = 3,
                players = List(2) { nextQuestion(DuelPlayer(), it) },
                target = route.target,
                sprintSeconds = route.sprintSeconds,
                faceToFace = route.faceToFace,
                round = round,
            )
            for (n in 3 downTo 1) {
                _state.update { it.copy(countdown = n) }
                _events.tryEmit(DuelEvent.Play(Sound.TICK))
                delay(800)
            }
            _state.update { it.copy(countdown = 0) }
            _events.tryEmit(DuelEvent.Play(Sound.GO))
            delay(500)
            startedAt = clock.now()
            val endsAt = if (route.sprintSeconds > 0) startedAt + route.sprintSeconds * 1000L else 0L
            _state.update { it.copy(phase = DuelPhase.PLAYING, endsAt = endsAt) }
            if (endsAt > 0) {
                delay(endsAt - clock.now())
                finish()
            }
        }
    }

    private fun nextQuestion(player: DuelPlayer, index: Int): DuelPlayer {
        val q = generators[index].next(topics, difficulties[index])
        return player.copy(question = q, options = Distractors.choices(q, random), lastTap = null)
    }

    fun answer(index: Int, choice: Answer) {
        val s = _state.value
        if (s.phase != DuelPhase.PLAYING) return
        val player = s.players[index]
        val q = player.question ?: return
        val now = clock.now()
        if (now < player.lockedUntil) return
        val right = choice.sameValueAs(q.answer)
        val updated = if (right) {
            nextQuestion(player.copy(score = player.score + 1, correct = player.correct + 1), index).copy(lastTap = choice, lastWasRight = true)
        } else {
            player.copy(wrong = player.wrong + 1, lockedUntil = now + LOCKOUT_MS, lastTap = choice, lastWasRight = false)
        }
        _state.update { st -> st.copy(players = st.players.toMutableList().also { it[index] = updated }) }
        _events.tryEmit(DuelEvent.Answered(index, right))
        if (right && s.sprintSeconds == 0 && updated.score >= s.target) finish()
    }

    private fun finish() {
        val s = _state.value
        if (s.phase == DuelPhase.FINISHED) return
        clockJob?.cancel()
        val (one, two) = s.players
        val winner = when {
            one.score > two.score -> 0
            two.score > one.score -> 1
            else -> null
        }
        _state.update { it.copy(phase = DuelPhase.FINISHED, winner = winner) }
        _events.tryEmit(DuelEvent.Play(Sound.LEVEL_UP))
        appScope.launch {
            val profileId = settings.settings.first().activeProfileId ?: return@launch
            val result = recordDuel(profileId, one.correct, one.wrong, clock.now() - startedAt, won = winner == 0)
            _state.update { it.copy(record = result) }
        }
    }

    companion object {
        const val LOCKOUT_MS = 1_000L
    }
}
