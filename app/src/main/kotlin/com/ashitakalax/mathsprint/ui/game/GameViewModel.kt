package com.ashitakalax.mathsprint.ui.game

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ashitakalax.mathsprint.domain.generator.Distractors
import com.ashitakalax.mathsprint.domain.generator.GeneratorOptions
import com.ashitakalax.mathsprint.domain.generator.MathProblemGenerator
import com.ashitakalax.mathsprint.domain.generator.Verdict
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.model.InputKind
import com.ashitakalax.mathsprint.domain.model.MathToken
import com.ashitakalax.mathsprint.domain.model.Prompt
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.TimerMode
import com.ashitakalax.mathsprint.domain.model.Topic
import com.ashitakalax.mathsprint.domain.model.PlayLevels
import com.ashitakalax.mathsprint.domain.model.sameValueAs
import com.ashitakalax.mathsprint.domain.practice.AdaptiveQuestionSource
import com.ashitakalax.mathsprint.domain.practice.RandomQuestionSource
import com.ashitakalax.mathsprint.domain.practice.WeakSpotSelector
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.ProgressRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.session.GameSessionEngine
import com.ashitakalax.mathsprint.domain.session.SessionConfig
import com.ashitakalax.mathsprint.domain.session.SessionSummary
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.domain.usecase.Clock
import com.ashitakalax.mathsprint.domain.usecase.DailyChallengeUseCase
import com.ashitakalax.mathsprint.domain.usecase.RecordResult
import com.ashitakalax.mathsprint.domain.usecase.RecordSessionUseCase
import com.ashitakalax.mathsprint.ui.components.Entry
import com.ashitakalax.mathsprint.ui.components.InputBox
import com.ashitakalax.mathsprint.ui.components.Key
import com.ashitakalax.mathsprint.ui.navigation.GameRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.ashitakalax.mathsprint.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import javax.inject.Inject
import kotlin.random.Random

/** How the current question is answered. */
enum class AnswerFormat { KEYPAD, CHOICE, TRUE_FALSE, TILES }

/** What the learner sees after answering. */
data class AnswerFeedback(
    val verdict: Verdict,
    val timedOut: Boolean,
    val answer: Answer,
    val explanation: UiText,
    val streak: Int,
    val streakBonus: Int,
)

/** A per-question timer: [limitMs] from [startedAt] (elapsed realtime). */
data class QuestionTimer(val limitMs: Long, val startedAt: Long, val overtime: Boolean = false)

data class GameUiState(
    val loading: Boolean = true,
    val mode: GameMode = GameMode.PRACTICE,
    val topics: List<Topic> = emptyList(),
    val difficulty: Difficulty = Difficulty.BEGINNER,
    val level: Int? = null,
    val question: Question? = null,
    val number: Int = 1,
    val total: Int? = null,
    val format: AnswerFormat = AnswerFormat.KEYPAD,
    val entry: Entry = Entry(),
    val options: List<Answer> = emptyList(),
    val removedOptions: Set<Int> = emptySet(),
    val shownAnswer: Answer? = null,
    val feedback: AnswerFeedback? = null,
    val simplifyPrompt: Answer? = null,
    val correct: Int = 0,
    val streak: Int = 0,
    val diamonds: Int = 0,
    val hint: UiText? = null,
    val freeHintsLeft: Int = 0,
    val extraHints: Int = 0,
    val hintsAllowed: Boolean = true,
    val showVisual: Boolean = false,
    val timer: QuestionTimer? = null,
    val testDeadline: Long? = null,
    val summary: SessionSummary? = null,
    val record: RecordResult? = null,
    val timeRanOut: Boolean = false,
    val acceptEquivalent: Boolean = false,
) {
    val finished: Boolean get() = summary != null
    val hintAvailable: Boolean get() = hintsAllowed && (freeHintsLeft > 0 || extraHints > 0)
}

sealed interface GameEvent {
    data object Correct : GameEvent
    data object Wrong : GameEvent
    data object Simplify : GameEvent
    data class Bonus(val amount: Int) : GameEvent
    data class Finished(val celebrate: Boolean) : GameEvent
    data object NoHints : GameEvent
}

@HiltViewModel
class GameViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val settings: SettingsRepository,
    private val profiles: ProfileRepository,
    private val progress: ProgressRepository,
    private val recordSession: RecordSessionUseCase,
    private val daily: DailyChallengeUseCase,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    private val route = savedState.toRoute<GameRoute>()
    private val mode = GameMode.valueOf(route.mode)
    private val topics = route.topics.split(',').filter { it.isNotBlank() }.map { Topic.valueOf(it) }
    private val difficulty = Difficulty.valueOf(route.difficulty)

    private val _state = MutableStateFlow(GameUiState(mode = mode, topics = topics, difficulty = difficulty, level = route.level.takeIf { it > 0 }))
    val state: StateFlow<GameUiState> = _state
    private val _events = MutableSharedFlow<GameEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<GameEvent> = _events

    private lateinit var engine: GameSessionEngine
    private var random: Random = Random.Default
    private var profileId: Long = -1
    private var questionStartedAt = 0L
    private var sessionStartedAt = 0L
    private var timerJob: Job? = null
    private var deadlineJob: Job? = null
    private var advanceJob: Job? = null
    private var timerMode = TimerMode.RELAXED
    private var recorded = false

    init {
        viewModelScope.launch { start() }
    }

    /** Starts a new game: every score, streak and counter back to zero. */
    fun restart() {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        timerJob?.cancel()
        deadlineJob?.cancel()
        advanceJob?.cancel()
        recorded = false
        val s = settings.settings.first()
        profileId = s.activeProfileId ?: -1
        timerMode = if (mode == GameMode.TEST) TimerMode.RELAXED else s.timerMode
        val options = GeneratorOptions(
            allowNegatives = s.allowNegatives,
            divisionRemainders = s.divisionRemainders && difficulty == Difficulty.ADVANCED,
            focusTable = route.focusTable.takeIf { it > 0 },
            focusOrdered = route.ordered,
            maxTable = if (s.largeTables) 20 else 12,
        )
        random = if (mode == GameMode.DAILY) Random(daily.seed() * 31 + profileId) else Random.Default
        val generator = MathProblemGenerator(random, options)
        val source = if (mode == GameMode.PRACTICE) {
            val stats = topics.flatMap { progress.factStats(profileId, it.factPrefix) }
            AdaptiveQuestionSource(generator, topics, difficulty, WeakSpotSelector(stats, random), clock::now)
        } else {
            RandomQuestionSource(generator, topics, difficulty)
        }
        val count = when (mode) {
            GameMode.PRACTICE -> null
            GameMode.PLAY -> route.count.takeIf { it > 0 } ?: PlayLevels.questionCount(route.level)
            GameMode.DAILY -> 10
            else -> route.count.takeIf { it > 0 } ?: 10
        }
        val config = SessionConfig(
            mode = mode,
            topics = topics,
            difficulty = difficulty,
            questionCount = count,
            timerMode = timerMode,
            totalTimeLimitMs = route.timeLimitSeconds.takeIf { it > 0 }?.let { it * 1_000L },
            level = route.level.takeIf { it > 0 },
            acceptEquivalentFractions = s.acceptEquivalentFractions,
            dailyBonusAvailable = mode == GameMode.DAILY && profileId >= 0 && daily.bonusAvailable(profileId),
            threeStarBonusAvailable = mode == GameMode.PLAY && route.level > 0 &&
                recordSession.threeStarBonusAvailable(profileId, topics, route.level),
        )
        engine = GameSessionEngine(config, source)
        val profile = profiles.get(profileId)
        sessionStartedAt = SystemClock.elapsedRealtime()
        _state.value = GameUiState(
            loading = false,
            mode = mode,
            topics = topics,
            difficulty = difficulty,
            level = config.level,
            total = count,
            hintsAllowed = config.hintsAllowed,
            freeHintsLeft = engine.freeHintsLeft,
            extraHints = profile?.extraHints ?: 0,
            testDeadline = config.totalTimeLimitMs?.let { sessionStartedAt + it },
            acceptEquivalent = s.acceptEquivalentFractions,
        )
        config.totalTimeLimitMs?.let { limit ->
            deadlineJob = viewModelScope.launch {
                delay(limit)
                _state.update { it.copy(timeRanOut = true) }
                engine.finish()
                finish()
            }
        }
        present()
    }

    /** Shows the engine's current question, choosing how it is answered. */
    private fun present() {
        val q = engine.current
        val format = formatFor(q, engine.questionNumber)
        val options = when (format) {
            AnswerFormat.CHOICE, AnswerFormat.TILES -> Distractors.choices(q, random)
            else -> emptyList()
        }
        val shown = if (format == AnswerFormat.TRUE_FALSE) {
            if (random.nextBoolean()) q.answer else Distractors.choices(q, random).firstOrNull { !it.sameValueAs(q.answer) } ?: q.answer
        } else {
            null
        }
        questionStartedAt = SystemClock.elapsedRealtime()
        val limit = timerMode.secondsPerQuestion?.let { seconds ->
            val scale = if (difficulty == Difficulty.BEGINNER) 1.5 else 1.0
            (seconds * 1_000 * scale).toLong()
        }
        _state.update {
            it.copy(
                question = q,
                number = engine.questionNumber,
                format = format,
                entry = Entry.start(q.inputKind),
                options = options,
                removedOptions = emptySet(),
                shownAnswer = shown,
                feedback = null,
                simplifyPrompt = null,
                hint = null,
                showVisual = q.visual != null && difficulty == Difficulty.BEGINNER && mode != GameMode.TEST,
                timer = limit?.let { l -> QuestionTimer(l, questionStartedAt) },
                correct = engine.correct,
                streak = engine.streak,
                diamonds = engine.diamonds,
                freeHintsLeft = engine.freeHintsLeft,
            )
        }
        timerJob?.cancel()
        if (limit != null) {
            timerJob = viewModelScope.launch {
                delay(limit)
                onTimeUp()
            }
        }
    }

    private fun formatFor(q: Question, number: Int): AnswerFormat {
        if (q.inputKind == InputKind.OPTION) return AnswerFormat.CHOICE
        val oneBlank = when (val p = q.prompt) {
            is Prompt.Equation -> p.tokens.count { it == MathToken.Blank } == 1
            is Prompt.Sequence -> p.terms.count { it == null } == 1
            else -> false
        }
        val canChoose = q.answer !is Answer.WithRemainder
        return when (mode) {
            GameMode.QUIZ -> if (canChoose) AnswerFormat.CHOICE else AnswerFormat.KEYPAD
            GameMode.TEST, GameMode.PRACTICE -> AnswerFormat.KEYPAD
            else -> {
                // Play and the daily challenge mix the formats; the youngest learners type less.
                val r = Random(number * 7919 + q.factKey.hashCode())
                val roll = r.nextInt(100)
                val keypadShare = if (difficulty == Difficulty.BEGINNER) 20 else 40
                when {
                    roll < keypadShare || !canChoose -> AnswerFormat.KEYPAD
                    roll < keypadShare + 25 -> AnswerFormat.CHOICE
                    roll < keypadShare + 45 && oneBlank -> AnswerFormat.TILES
                    oneBlank && q.prompt is Prompt.Equation -> AnswerFormat.TRUE_FALSE
                    else -> AnswerFormat.CHOICE
                }
            }
        }
    }

    private fun elapsed() = SystemClock.elapsedRealtime() - questionStartedAt

    private fun onTimeUp() {
        val s = _state.value
        if (s.feedback != null || s.finished) return
        // Never cut a learner off mid-answer: once they have started typing, the timer waits.
        if (s.format == AnswerFormat.KEYPAD && !s.entry.input.isEmpty) {
            _state.update { it.copy(timer = it.timer?.copy(overtime = true)) }
            return
        }
        val outcome = engine.timeOut(elapsed())
        showOutcome(outcome.verdict, timedOut = true, streakBonus = 0)
    }

    fun onKey(key: Key) {
        val s = _state.value
        val q = s.question ?: return
        if (s.feedback != null) return
        _state.update { it.copy(entry = it.entry.press(key, q.inputKind), simplifyPrompt = null) }
    }

    fun onFocusBox(box: InputBox) = _state.update { it.copy(entry = it.entry.copy(focus = box)) }

    fun submitEntry() {
        val s = _state.value
        val q = s.question ?: return
        val answer = s.entry.input.toAnswer(q.inputKind) ?: return
        submit(answer)
    }

    fun choose(option: Answer) = submit(option)

    /** True/false: the learner says whether the shown answer is right. */
    fun judge(saysTrue: Boolean) {
        val s = _state.value
        val q = s.question ?: return
        val shown = s.shownAnswer ?: return
        val isTrue = shown.sameValueAs(q.answer)
        submit(if (saysTrue == isTrue) q.answer else if (saysTrue) shown else FALSE_WHEN_TRUE)
    }

    private fun submit(answer: Answer) {
        val s = _state.value
        if (s.feedback != null || s.finished || engine.awaitingAdvance) return
        val outcome = engine.submit(answer, elapsed())
        if (outcome.retry) {
            _state.update { it.copy(simplifyPrompt = answer) }
            _events.tryEmit(GameEvent.Simplify)
            return
        }
        timerJob?.cancel()
        showOutcome(outcome.verdict, timedOut = false, streakBonus = outcome.streakBonus)
    }

    private fun showOutcome(verdict: Verdict, timedOut: Boolean, streakBonus: Int) {
        val q = engine.current
        if (!engine.config.immediateFeedback) {
            // A test shows nothing until the end, and plays no sound or buzz that would give it away.
            next()
            return
        }
        _events.tryEmit(if (verdict == Verdict.CORRECT) GameEvent.Correct else GameEvent.Wrong)
        if (streakBonus > 0) _events.tryEmit(GameEvent.Bonus(streakBonus))
        _state.update {
            it.copy(
                feedback = AnswerFeedback(verdict, timedOut, q.answer, q.explanation, engine.streak, streakBonus),
                correct = engine.correct,
                streak = engine.streak,
                diamonds = engine.diamonds,
                timer = null,
            )
        }
        if (verdict == Verdict.CORRECT) {
            advanceJob = viewModelScope.launch {
                delay(AUTO_ADVANCE_MS)
                next()
            }
        }
    }

    /** Moves on after feedback, or to the results when the game is over. */
    fun next() {
        advanceJob?.cancel()
        if (_state.value.finished) return
        if (engine.advance() && !engine.isFinished) present() else finish()
    }

    fun endPractice() {
        engine.finish()
        finish()
    }

    private fun finish() {
        if (recorded) return
        recorded = true
        timerJob?.cancel()
        deadlineJob?.cancel()
        advanceJob?.cancel()
        val summary = engine.summary(SystemClock.elapsedRealtime() - sessionStartedAt)
        _state.update { it.copy(summary = summary, feedback = null, timer = null) }
        // Saved in the app's scope, so leaving the results at once doesn't lose the game.
        appScope.launch {
            val result = if (profileId >= 0) recordSession(profileId, summary) else null
            _state.update { it.copy(record = result) }
            _events.emit(GameEvent.Finished(celebrate = summary.stars >= 2 || summary.percent >= 80))
        }
    }

    fun useHint() {
        val s = _state.value
        val q = s.question ?: return
        if (!s.hintsAllowed || s.feedback != null) return
        if (s.hint != null) return
        if (engine.freeHintsLeft > 0) {
            engine.useHint()
            _state.update { it.copy(hint = q.hint, freeHintsLeft = engine.freeHintsLeft) }
            return
        }
        viewModelScope.launch {
            if (profileId >= 0 && profiles.useHint(profileId)) {
                engine.useHint()
                _state.update { it.copy(hint = q.hint, extraHints = (it.extraHints - 1).coerceAtLeast(0)) }
            } else {
                _events.emit(GameEvent.NoHints)
            }
        }
    }

    /** Removes two wrong options. It counts as a hint. */
    fun fiftyFifty() {
        val s = _state.value
        val q = s.question ?: return
        if (s.format != AnswerFormat.CHOICE || s.removedOptions.isNotEmpty() || s.options.size < 4) return
        val apply = {
            val keep = Distractors.fiftyFifty(s.options, q.answer, random)
            _state.update { st -> st.copy(removedOptions = st.options.indices.filter { st.options[it] !in keep }.toSet(), freeHintsLeft = engine.freeHintsLeft) }
        }
        if (engine.freeHintsLeft > 0) {
            engine.useHint()
            apply()
            return
        }
        viewModelScope.launch {
            if (profileId >= 0 && profiles.useHint(profileId)) {
                engine.useHint()
                apply()
                _state.update { it.copy(extraHints = (it.extraHints - 1).coerceAtLeast(0)) }
            } else {
                _events.emit(GameEvent.NoHints)
            }
        }
    }

    fun toggleVisual() = _state.update { it.copy(showVisual = !it.showVisual) }

    companion object {
        const val AUTO_ADVANCE_MS = 1_100L

        /** What a "false" press is recorded as when the statement was true. */
        val FALSE_WHEN_TRUE: Answer = Answer.Option(-1)
    }
}
