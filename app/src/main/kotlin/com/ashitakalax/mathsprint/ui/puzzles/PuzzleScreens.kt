package com.ashitakalax.mathsprint.ui.puzzles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ashitakalax.mathsprint.R
import com.ashitakalax.mathsprint.data.audio.Sound
import com.ashitakalax.mathsprint.domain.puzzle.PuzzleType
import com.ashitakalax.mathsprint.domain.repository.LevelProgress
import com.ashitakalax.mathsprint.domain.repository.LevelRepository
import com.ashitakalax.mathsprint.domain.repository.SettingsRepository
import com.ashitakalax.mathsprint.domain.text.UiText
import com.ashitakalax.mathsprint.domain.usecase.Clock
import com.ashitakalax.mathsprint.domain.usecase.RecordPuzzleUseCase
import com.ashitakalax.mathsprint.domain.usecase.RecordResult
import com.ashitakalax.mathsprint.ui.LocalFeedback
import com.ashitakalax.mathsprint.ui.components.BigButton
import com.ashitakalax.mathsprint.ui.components.Confetti
import com.ashitakalax.mathsprint.ui.components.ModeCard
import com.ashitakalax.mathsprint.ui.components.ScreenScaffold
import com.ashitakalax.mathsprint.ui.components.SecondaryButton
import com.ashitakalax.mathsprint.ui.components.StarRow
import com.ashitakalax.mathsprint.ui.components.popIn
import com.ashitakalax.mathsprint.ui.navigation.PuzzleLevelsRoute
import com.ashitakalax.mathsprint.ui.navigation.PuzzleRoute
import com.ashitakalax.mathsprint.ui.text.asString
import com.ashitakalax.mathsprint.ui.topics.LevelBubble
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.ashitakalax.mathsprint.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import javax.inject.Inject

/** The colour of each puzzle's card. */
fun puzzleColor(type: PuzzleType): Color = when (type) {
    PuzzleType.SLIDING -> Color(0xFF5B8DEF)
    PuzzleType.SUDOKU -> Color(0xFF7C5CE0)
    PuzzleType.MISSING_OPERATOR -> Color(0xFFFF8A3D)
    PuzzleType.TRUE_FALSE -> Color(0xFF2BB673)
    PuzzleType.MEMORY_MATCH -> Color(0xFFE0569B)
    PuzzleType.SEQUENCE -> Color(0xFF00A6B4)
    PuzzleType.BALANCE -> Color(0xFFB7791F)
    PuzzleType.TARGET_NUMBER -> Color(0xFFE5484D)
    PuzzleType.BUBBLE_POP -> Color(0xFF3AA0FF)
    PuzzleType.PYRAMID -> Color(0xFFD9A400)
    PuzzleType.EQUATION_GRID -> Color(0xFF4F9D69)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PuzzleProgressViewModel @Inject constructor(
    settings: SettingsRepository,
    levels: LevelRepository,
) : ViewModel() {
    /** Every puzzle level the active player has finished, by puzzle. */
    val progress: StateFlow<Map<PuzzleType, List<LevelProgress>>> = settings.settings.map { it.activeProfileId }
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else levels.allProgress(id) }
        .map { all -> PuzzleType.entries.associateWith { type -> all.filter { it.track == type.name && it.completed } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

@Composable
fun PuzzlesScreen(onType: (PuzzleType) -> Unit, onBack: () -> Unit, vm: PuzzleProgressViewModel = hiltViewModel()) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    ScreenScaffold(stringResource(R.string.puzzles_title), onBack) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(300.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(PuzzleType.entries) { type ->
                val done = progress[type].orEmpty()
                ModeCard(
                    type.emoji,
                    UiText(type.title).asString(),
                    UiText(type.description).asString(),
                    puzzleColor(type),
                    { onType(type) },
                    trailing = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("★ ${done.sumOf { it.stars }}", style = MaterialTheme.typography.titleMedium)
                            Text("${done.size}/${PuzzleType.LEVELS}", style = MaterialTheme.typography.bodySmall)
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun PuzzleLevelsScreen(type: PuzzleType, onLevel: (Int) -> Unit, onBack: () -> Unit, vm: PuzzleProgressViewModel = hiltViewModel()) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    val done = progress[type].orEmpty().associateBy { it.level }
    val highest = done.keys.maxOrNull() ?: 0
    val color = puzzleColor(type)
    ScreenScaffold(stringResource(R.string.puzzle_levels, UiText(type.title).asString()), onBack) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(88.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items((1..PuzzleType.LEVELS).toList()) { level ->
                val unlocked = PuzzleType.isUnlocked(level, highest)
                LevelBubble(level, unlocked, done[level]?.stars ?: 0, color) { onLevel(level) }
            }
        }
    }
}

data class PuzzleUiState(val saving: Boolean = false, val record: RecordResult? = null, val timeMs: Long = 0)

@HiltViewModel
class PuzzleViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val settings: SettingsRepository,
    private val recordPuzzle: RecordPuzzleUseCase,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val route = savedState.toRoute<PuzzleRoute>()
    val type: PuzzleType = PuzzleType.valueOf(route.type)
    val level: Int = route.level

    var game by mutableStateOf(PuzzleGame.create(type, level))
        private set
    private var startedAt = clock.now()

    private val _state = MutableStateFlow(PuzzleUiState())
    val state: StateFlow<PuzzleUiState> = _state.asStateFlow()

    init {
        watch()
    }

    private var watchJob: Job? = null

    private fun watch() {
        val current = game
        watchJob?.cancel()
        watchJob = viewModelScope.launch {
            val outcome = snapshotFlow { current.outcome }.filterNotNull().first()
            val time = clock.now() - startedAt
            _state.value = PuzzleUiState(saving = true, timeMs = time)
            // Saved in the app's scope, so leaving the screen at once doesn't lose the level.
            appScope.launch {
                val profileId = settings.settings.first().activeProfileId
                val result = profileId?.let { recordPuzzle(it, type, level, outcome.stars, time, outcome.moves, outcome.correct, outcome.total) }
                _state.value = PuzzleUiState(record = result, timeMs = time)
            }
        }
    }

    /** The same level again, from the start. */
    fun restart() {
        game = PuzzleGame.create(type, level)
        startedAt = clock.now()
        _state.value = PuzzleUiState()
        watch()
    }
}

@Composable
fun PuzzleScreen(onLevel: (PuzzleRoute) -> Unit, onBack: () -> Unit, vm: PuzzleViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val game = vm.game
    val feedback = LocalFeedback.current
    BackHandler(onBack = onBack)
    LaunchedEffect(game.outcome) { if (game.outcome != null) feedback.play(Sound.LEVEL_UP) }
    val title = UiText(vm.type.title).asString() + " · " + stringResource(R.string.level_number, vm.level)
    ScreenScaffold(title, onBack) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                    PuzzleBoard(game)
                }
            }
            val outcome = game.outcome
            if (outcome != null) {
                if (outcome.stars == 3) Confetti(Modifier.fillMaxSize(), seed = vm.level)
                SolvedPanel(
                    outcome,
                    state,
                    hasNext = vm.level < PuzzleType.LEVELS,
                    onNext = { onLevel(PuzzleRoute(vm.type.name, vm.level + 1)) },
                    onAgain = vm::restart,
                    onBack = onBack,
                )
            }
        }
    }
}

@Composable
private fun SolvedPanel(outcome: PuzzleOutcome, state: PuzzleUiState, hasNext: Boolean, onNext: () -> Unit, onAgain: () -> Unit, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .padding(24.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(24.dp)
                .popIn(outcome),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🧩", fontSize = 56.sp)
            Text(stringResource(R.string.puzzle_solved), style = MaterialTheme.typography.headlineMedium)
            StarRow(outcome.stars, Modifier.padding(vertical = 8.dp), size = 40.dp)
            if (outcome.total > 1) Text(stringResource(R.string.results_score, outcome.correct, outcome.total), style = MaterialTheme.typography.titleMedium)
            outcome.moves?.let { Text(stringResource(R.string.moves_count, it), style = MaterialTheme.typography.bodyLarge) }
            val seconds = (state.timeMs / 1000).toInt()
            Text(stringResource(R.string.results_time, stringResource(R.string.time_mm_ss, seconds / 60, seconds % 60)), style = MaterialTheme.typography.bodyLarge)
            state.record?.let { record ->
                if (record.diamonds > 0) Text("💎 " + pluralStringResource(R.plurals.results_diamonds, record.diamonds, record.diamonds), style = MaterialTheme.typography.titleMedium)
                record.newBadges.forEach { badge ->
                    Text(badge.emoji + " " + stringResource(R.string.results_new_badge, UiText(badge.title).asString()), textAlign = TextAlign.Center)
                }
            }
            Spacer(Modifier.height(16.dp))
            if (hasNext) {
                BigButton(stringResource(R.string.next_level), onNext, Modifier.fillMaxWidth(), enabled = !state.saving)
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(stringResource(R.string.play_again), onAgain, Modifier.weight(1f))
                SecondaryButton(stringResource(R.string.back), onBack, Modifier.weight(1f))
            }
        }
    }
}
