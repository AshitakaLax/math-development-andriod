package com.ashitakalax.mathsprint.ui.online

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.domain.generator.Distractors
import com.ashitakalax.mathsprint.domain.model.Answer
import com.ashitakalax.mathsprint.domain.model.GradePlan
import com.ashitakalax.mathsprint.domain.model.Question
import com.ashitakalax.mathsprint.domain.model.display
import com.ashitakalax.mathsprint.domain.model.sameValueAs
import com.ashitakalax.mathsprint.domain.multiplayer.AnswerEvent
import com.ashitakalax.mathsprint.domain.multiplayer.LoopbackMultiplayerRepository
import com.ashitakalax.mathsprint.domain.multiplayer.MatchEvent
import com.ashitakalax.mathsprint.domain.multiplayer.MatchPlayer
import com.ashitakalax.mathsprint.domain.multiplayer.MatchScoreboard
import com.ashitakalax.mathsprint.domain.multiplayer.MatchSettings
import com.ashitakalax.mathsprint.domain.multiplayer.RoomCode
import com.ashitakalax.mathsprint.domain.multiplayer.questions
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.usecase.Clock
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.AnswerText
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.ContentColumn
import com.ashitakalax.mathsprint.ui.components.Panel
import com.ashitakalax.mathsprint.ui.components.PromptView
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SecondaryButton
import com.ashitakalax.mathsprint.ui.components.SectionTitle
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.theme.LocalGameColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

enum class OnlinePhase { LOBBY, PLAYING, DONE }

enum class LobbyError { INVALID, NOT_FOUND }

data class OnlineUiState(
    val phase: OnlinePhase = OnlinePhase.LOBBY,
    val code: RoomCode? = null,
    val codeInput: String = "",
    val error: LobbyError? = null,
    val opponent: String = "",
    val questions: List<Question> = emptyList(),
    val index: Int = 0,
    val options: List<Answer> = emptyList(),
    val myScore: Int = 0,
    val theirScore: Int = 0,
    val theirAnswered: Int = 0,
    val waitingFor: String? = null,
    val forfeited: Boolean = false,
    val lastRight: Boolean? = null,
)

/**
 * Online play through [com.ashitakalax.mathsprint.domain.multiplayer.MultiplayerRepository].
 * The app ships the loopback version, so a match runs on the device against Robo and nothing
 * is sent anywhere; a real backend would slot in behind the same interface.
 */
@HiltViewModel
class OnlineViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val profiles: ProfileRepository,
    private val clock: Clock,
) : ViewModel() {
    private val random = Random.Default
    private var repo = LoopbackMultiplayerRepository(viewModelScope, random)
    private var board = MatchScoreboard(LOCAL_ID)
    private var events: Job? = null
    private var shownAt = 0L

    private val _state = MutableStateFlow(OnlineUiState())
    val state: StateFlow<OnlineUiState> = _state.asStateFlow()

    fun setCode(text: String) = _state.update { it.copy(codeInput = text.uppercase().take(8), error = null) }

    fun create() = begin { player, match -> _state.update { it.copy(code = repo.createRoom(player, match)) } }

    fun quickMatch() = begin { player, match -> repo.quickMatch(player, match) }

    fun join() {
        val code = RoomCode.parse(_state.value.codeInput)
        if (code == null) {
            _state.update { it.copy(error = LobbyError.INVALID) }
            return
        }
        viewModelScope.launch {
            val joined = repo.joinRoom(code, localPlayer())
            if (!joined) _state.update { it.copy(error = LobbyError.NOT_FOUND) }
        }
    }

    private suspend fun localPlayer(): MatchPlayer {
        val profile = settings.settings.first().activeProfileId?.let { profiles.get(it) }
        return MatchPlayer(LOCAL_ID, profile?.name ?: "", profile?.avatar?.ordinal ?: 0)
    }

    private fun begin(open: suspend (MatchPlayer, MatchSettings) -> Unit) {
        viewModelScope.launch {
            repo.leave()
            events?.cancel()
            repo = LoopbackMultiplayerRepository(viewModelScope, random)
            board = MatchScoreboard(LOCAL_ID)
            _state.value = OnlineUiState()
            val profile = settings.settings.first().activeProfileId?.let { profiles.get(it) }
            val grade = profile?.gradeLevel ?: 3
            val match = MatchSettings(GradePlan.topics(grade), GradePlan.difficulty(grade), QUESTIONS, seed = random.nextLong())
            events = viewModelScope.launch { repo.events.collect(::onEvent) }
            open(localPlayer(), match)
        }
    }

    private fun onEvent(event: MatchEvent) {
        board.apply(event)
        when (event) {
            is MatchEvent.Started -> {
                val questions = event.settings.questions()
                val opponent = event.players.firstOrNull { it.id != LOCAL_ID }?.name.orEmpty()
                shownAt = clock.now()
                _state.update {
                    it.copy(
                        phase = OnlinePhase.PLAYING,
                        opponent = opponent,
                        questions = questions,
                        index = 0,
                        options = Distractors.choices(questions[0], random),
                    )
                }
            }
            else -> Unit
        }
        val opponentId = repo.robot.id
        _state.update {
            it.copy(
                myScore = board.localScore,
                theirScore = board.score(opponentId),
                theirAnswered = board.answeredCount(opponentId),
                waitingFor = board.waitingFor?.let { _ -> it.opponent },
                forfeited = board.forfeitedBy == opponentId,
                phase = when {
                    it.phase == OnlinePhase.PLAYING && board.forfeitedBy != null -> OnlinePhase.DONE
                    it.phase == OnlinePhase.PLAYING && it.index >= it.questions.size && board.answeredCount(opponentId) >= it.questions.size -> OnlinePhase.DONE
                    else -> it.phase
                },
            )
        }
    }

    fun answer(choice: Answer) {
        val s = _state.value
        if (s.phase != OnlinePhase.PLAYING || s.index >= s.questions.size) return
        val q = s.questions[s.index]
        val right = choice.sameValueAs(q.answer)
        val next = s.index + 1
        _state.update {
            it.copy(
                index = next,
                lastRight = right,
                options = s.questions.getOrNull(next)?.let { nq -> Distractors.choices(nq, random) } ?: emptyList(),
            )
        }
        val elapsed = clock.now() - shownAt
        shownAt = clock.now()
        viewModelScope.launch { repo.sendAnswer(AnswerEvent(LOCAL_ID, s.index, right, elapsed)) }
    }

    /** Makes Robo drop out, to show what happens when a connection is lost: half the time it comes back. */
    fun dropOpponent() {
        viewModelScope.launch { repo.simulateDisconnect(comesBack = random.nextBoolean()) }
    }

    fun backToLobby() {
        viewModelScope.launch { repo.leave() }
        events?.cancel()
        _state.value = OnlineUiState()
    }

    override fun onCleared() {
        events?.cancel()
    }

    companion object {
        const val LOCAL_ID = "local"
        const val QUESTIONS = 10
    }
}

@Composable
fun OnlineScreen(onBack: () -> Unit, vm: OnlineViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    ScreenScaffold(stringResource(R.string.online_title), onBack) { padding ->
        ContentColumn(padding, Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(8.dp))
            Panel(Modifier.fillMaxWidth(), padding = 12.dp) {
                Text("🔒 " + stringResource(R.string.online_preview_note), style = MaterialTheme.typography.bodyMedium)
            }
            when (s.phase) {
                OnlinePhase.LOBBY -> Lobby(s, vm)
                OnlinePhase.PLAYING -> Match(s, vm)
                OnlinePhase.DONE -> Done(s, vm)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Lobby(s: OnlineUiState, vm: OnlineViewModel) {
    SectionTitle(stringResource(R.string.mode_online))
    BigButton(stringResource(R.string.online_quick), vm::quickMatch, Modifier.fillMaxWidth(), leading = "⚡")
    Spacer(Modifier.height(12.dp))
    SecondaryButton(stringResource(R.string.online_create), vm::create, Modifier.fillMaxWidth())
    SectionTitle(stringResource(R.string.online_join))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = s.codeInput,
            onValueChange = vm::setCode,
            modifier = Modifier.weight(1f),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.online_code_hint)) },
            isError = s.error != null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Go),
            textStyle = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.width(12.dp))
        BigButton(stringResource(R.string.online_join_button), vm::join, enabled = s.codeInput.isNotBlank())
    }
    when (s.error) {
        LobbyError.INVALID -> Text(stringResource(R.string.online_code_invalid), color = LocalGameColors.current.wrong)
        LobbyError.NOT_FOUND -> Text(stringResource(R.string.online_code_not_found), color = LocalGameColors.current.wrong)
        null -> Unit
    }
}

@Composable
private fun Scores(s: OnlineUiState) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.online_you), style = MaterialTheme.typography.titleMedium)
            Text("${s.myScore}", fontSize = 36.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text("🤖 " + s.opponent, style = MaterialTheme.typography.titleMedium)
            Text("${s.theirScore}", fontSize = 36.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.secondary)
            Text("${s.theirAnswered} / ${s.questions.size}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Match(s: OnlineUiState, vm: OnlineViewModel) {
    val feedback = LocalFeedback.current
    s.code?.let { Text(stringResource(R.string.online_room_code, it.value), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium) }
    Text(stringResource(R.string.online_opponent, s.opponent), style = MaterialTheme.typography.bodyLarge)
    Scores(s)
    s.waitingFor?.let {
        Panel(Modifier.fillMaxWidth(), padding = 12.dp) { Text("📡 " + stringResource(R.string.online_waiting, it)) }
        Spacer(Modifier.height(8.dp))
    }
    val q = s.questions.getOrNull(s.index)
    if (q != null) {
        Text(stringResource(R.string.question_of, s.index + 1, s.questions.size), style = MaterialTheme.typography.titleMedium)
        Text(q.instruction.asString(), style = MaterialTheme.typography.bodyLarge)
        Box(Modifier.fillMaxWidth().heightIn(min = 140.dp), contentAlignment = Alignment.Center) { PromptView(q.prompt, fontSize = 40.sp) }
        val game = LocalGameColors.current
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            s.options.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { option ->
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 72.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                .clickable(role = Role.Button) {
                                    val right = option.sameValueAs(q.answer)
                                    if (right) feedback.correct() else feedback.wrong()
                                    vm.answer(option)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (option is Answer.Option) {
                                Text(stringResource(if (option.index == 0) R.string.left_group else R.string.right_group), style = MaterialTheme.typography.titleMedium)
                            } else {
                                AnswerText(option.display(), 28.sp)
                            }
                        }
                    }
                }
            }
        }
        s.lastRight?.let {
            Text(
                stringResource(if (it) R.string.correct_title else R.string.wrong_title),
                Modifier.fillMaxWidth().padding(top = 8.dp),
                color = if (it) game.correct else game.wrong,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    } else {
        Text("⏳", fontSize = 48.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(16.dp))
    SecondaryButton("📡 " + stringResource(R.string.online_drop_robo), vm::dropOpponent, Modifier.fillMaxWidth(), enabled = s.waitingFor == null)
}

@Composable
private fun Done(s: OnlineUiState, vm: OnlineViewModel) {
    Scores(s)
    val text = when {
        s.forfeited -> stringResource(R.string.online_forfeit, s.opponent)
        s.myScore > s.theirScore -> stringResource(R.string.duel_wins, stringResource(R.string.online_you))
        s.myScore < s.theirScore -> stringResource(R.string.duel_wins, s.opponent)
        else -> stringResource(R.string.duel_draw)
    }
    Text(if (s.forfeited || s.myScore > s.theirScore) "🏆" else "🤝", fontSize = 64.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
    BigButton(stringResource(R.string.duel_rematch), vm::quickMatch, Modifier.fillMaxWidth(), leading = "🔁")
    Spacer(Modifier.height(8.dp))
    SecondaryButton(stringResource(R.string.back), vm::backToLobby, Modifier.fillMaxWidth())
}
